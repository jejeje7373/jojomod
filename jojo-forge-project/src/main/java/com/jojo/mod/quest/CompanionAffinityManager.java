package com.jojo.mod.quest;

import com.jojo.mod.mob.DioBossEntity;
import com.jojo.mod.mob.FukoEntity;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.HumanStandUserEntity;
import com.jojo.mod.mob.YefriEntity;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.network.S2COpenNpcDialoguePacket;
import com.jojo.mod.registry.ModItems;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * Gestiona el medidor de alegria/afinidad basado en personalidad para los NPC acompanantes
 * (Fuko, Yefri, Silas antes de traicionar), misiones por punto de control y comentarios en vivo.
 */
public final class CompanionAffinityManager {
   public enum Companion {
      FUKO("fuko", "Fuko"),
      YEFRI("yefri", "Yefri (Jefri)"),
      SILAS("silas", "Silas Vance");

      public final String id;
      public final String displayName;

      Companion(String id, String displayName) {
         this.id = id;
         this.displayName = displayName;
      }
   }

   public record ChatTopic(
      String prompt,
      String optGoodLabel,
      String reactGood,
      String optNeutralLabel,
      String reactNeutral,
      String optBadLabel,
      String reactBad
   ) {
   }

   private static final int DEFAULT_SCORE = 50;

   private static final ChatTopic[] FUKO_TOPICS = new ChatTopic[]{
      new ChatTopic(
         "«A veces me preocupa que tanta ambición haga daño a los caballos y aldeanos de la ruta... ¿Qué piensas tú?»",
         "Protegeré la vida de todos, sin importar el premio.",
         "«¡Sabía que tenías un corazón enorme! Gold Experience también se alegra mucho.»",
         "Haré lo que pueda sin bajar el ritmo de carrera.",
         "«Es comprensible... al menos no olvidemos el respeto por el camino.»",
         "Solo importa llegar primero; lo demás estorba.",
         "«... Qué frialdad. No me gusta escuchar eso.»"
      ),
      new ChatTopic(
         "«Cuando Gold Experience crea flores en el desierto, siento esperanza incluso bajo la tormenta.»",
         "Esa luz tuya es lo que mantiene vivo al equipo.",
         "«¡Qué palabras tan cálidas! Me das muchísimas fuerzas.»",
         "Es una habilidad muy útil para sobrevivir.",
         "«Sí, intento aprovecharla lo mejor que puedo.»",
         "Perder el tiempo con flores no gana carreras.",
         "«¡Oye! La vida nunca es una pérdida de tiempo.»"
      ),
      new ChatTopic(
         "«¿Crees que Silas oculta algo detrás de esa sonrisa tan amable?»",
         "Mantengamos la guardia alta y cuidemos a los inocentes.",
         "«Pienso igual. Contigo al lado me siento mucho más tranquila.»",
         "Solo el tiempo mostrará sus verdaderas intenciones.",
         "«Tienes razón, observaremos con calma.»",
         "Me da igual mientras pague bien.",
         "«¿De verdad solo ves esmeraldas en la gente?»"
      )
   };

   private static final ChatTopic[] YEFRI_TOPICS = new ChatTopic[]{
      new ChatTopic(
         "«¡Oye socio! En el próximo tramo voy a soltar las burbujas de Soft & Wet a máxima velocidad, ¿le entras?»",
         "¡Obvio! ¡Nadie nos alcanza cuando vamos al límite!",
         "«¡ESOOO! ¡Así se habla, campeón! ¡Me subiste el ánimo al cien!»",
         "Veamos cómo está el terreno antes de acelerar.",
         "«Bueno, tampoco es mala idea mirar las piedras.»",
         "Eso suena imprudente y ridículo.",
         "«Pfff, qué aburrido eres a veces, mano...»"
      ),
      new ChatTopic(
         "«Dicen que Diego Brando y Gyro no sueltan el primer lugar ni dormidos. ¿Qué opinas de esos rivales?»",
         "¡Perfecto! Ganarle a los mejores hará épica la carrera.",
         "«¡Jajaja, esa sonrisa de batalla me encanta! ¡Vamos con todo!»",
         "Son fuertes, habrá que medir bien la energía.",
         "«Sí, esos tipos no regalan nada.»",
         "Mejor ni competir, nos van a aplastar.",
         "«¿Cómo que no competir?! ¡Qué bajón me diste!»"
      ),
      new ChatTopic(
         "«Si nos sobra una botella fría en la meta, brindamos por los puntos de control que superamos, ¿va?»",
         "¡Trato hecho! Pero sin perder el control de tus burbujas, jaja.",
         "«¡Jajaja! ¡Trato cerrado, socio! Cuentas con Soft & Wet.»",
         "Primero crucemos la meta enteros.",
         "«Va, primero el trabajo duro.»",
         "Tu vicio solo trae problemas.",
         "«Tch... ya empezaste con los sermones.»"
      )
   };

   private static final ChatTopic[] SILAS_TOPICS = new ChatTopic[]{
      new ChatTopic(
         "«Entre nosotros... quien descubra primero el secreto del Cadáver Santo no necesitará premios de carrera.»",
         "La información y el poder bien usados lo deciden todo.",
         "«Heh... Hablas como alguien que realmente comprende este mundo.»",
         "Por ahora solo investigo qué ocurre en la ruta.",
         "«La discreción también tiene su mérito.»",
         "Deberíamos entregar todo sin pedir nada a cambio.",
         "«Qué respuesta tan ingenua... así no durarás mucho.»"
      ),
      new ChatTopic(
         "«¿Qué prefieres frente a un rival poderoso: esperar un descuido o jugar limpio hasta el final?»",
         "Leer sus debilidades y golpear justo en silencio.",
         "«Excelente criterio. Pocos entienden el valor de la astucia.»",
         "Depende de qué tan peligroso sea el enemigo.",
         "«Supongo que sabes adaptarte.»",
         "Siempre de frente, sin secretos ni trucos.",
         "«Eso suena a discurso de perdedor ingenuo.»"
      ),
      new ChatTopic(
         "«Esta alianza nuestra... prefiero que quede entre tú y yo, lejos de oídos curiosos.»",
         "De acuerdo. La confianza privada vale más que el ruido.",
         "«Perfecto... Sabía que eras más listo que los demás corredores.»",
         "Mientras todos cooperen en la carrera, está bien.",
         "«Hmph. Aceptable.»",
         "No hay nada que ocultar si actuamos bien.",
         "«Demasiada inocencia para una carrera tan sucia.»"
      )
   };

   private CompanionAffinityManager() {
   }

   public static int getScore(ServerPlayer player, Companion comp) {
      CompoundTag q = NpcQuestManager.getQuestData(player);
      String key = "aff_" + comp.id;
      if (!q.contains(key)) {
         q.putInt(key, DEFAULT_SCORE);
      }
      return Mth.clamp(q.getInt(key), 0, 100);
   }

   public static int addScore(ServerPlayer player, Companion comp, int delta) {
      int cur = getScore(player, comp);
      int next = Mth.clamp(cur + delta, 0, 100);
      NpcQuestManager.getQuestData(player).putInt("aff_" + comp.id, next);
      return next;
   }

   public static String moodLabel(int score) {
      if (score < 20) {
         return "Molesto";
      } else if (score < 40) {
         return "Distante";
      } else if (score < 60) {
         return "Neutral";
      } else if (score < 80) {
         return "Alegre";
      } else {
         return "¡Gran Vínculo!";
      }
   }

   public static int moodColor(int score) {
      if (score < 20) {
         return 0xFFE05252;
      } else if (score < 40) {
         return 0xFFE69148;
      } else if (score < 60) {
         return 0xFFD4B85A;
      } else if (score < 80) {
         return 0xFF6CD67A;
      } else {
         return 0xFF5CE1FF;
      }
   }

   public static ChatTopic[] topicsFor(Companion comp) {
      return switch (comp) {
         case FUKO -> FUKO_TOPICS;
         case YEFRI -> YEFRI_TOPICS;
         case SILAS -> SILAS_TOPICS;
      };
   }

   public static int getTopicIndex(ServerPlayer player, Companion comp) {
      CompoundTag q = NpcQuestManager.getQuestData(player);
      ChatTopic[] list = topicsFor(comp);
      return Math.floorMod(q.getInt("aff_topic_" + comp.id), list.length);
   }

   public static boolean canChangeMoodWithChat(ServerPlayer player, Companion comp) {
      long now = player.serverLevel().getGameTime();
      long until = NpcQuestManager.getQuestData(player).getLong("aff_cd_" + comp.id);
      return now >= until;
   }

   public static void buildPersonalityDialogueOptions(
      ServerPlayer player, Companion comp, List<S2COpenNpcDialoguePacket.Option> opts
   ) {
      ChatTopic topic = topicsFor(comp)[getTopicIndex(player, comp)];
      String p = comp.id;
      opts.add(new S2COpenNpcDialoguePacket.Option(p + "_ans_0", topic.optGoodLabel(), S2COpenNpcDialoguePacket.STYLE_QUEST));
      opts.add(new S2COpenNpcDialoguePacket.Option(p + "_ans_1", topic.optNeutralLabel(), S2COpenNpcDialoguePacket.STYLE_NORMAL));
      opts.add(new S2COpenNpcDialoguePacket.Option(p + "_ans_2", topic.optBadLabel(), S2COpenNpcDialoguePacket.STYLE_DANGER));
   }

   public static String handlePersonalityAnswer(ServerPlayer player, Companion comp, Mob speakerMob, int choiceIdx) {
      ChatTopic[] list = topicsFor(comp);
      int idx = getTopicIndex(player, comp);
      ChatTopic topic = list[idx];
      CompoundTag q = NpcQuestManager.getQuestData(player);
      boolean cdReady = canChangeMoodWithChat(player, comp);

      int rawDelta = choiceIdx == 0 ? 12 : (choiceIdx == 1 ? 3 : -10);
      String reaction = choiceIdx == 0 ? topic.reactGood() : (choiceIdx == 1 ? topic.reactNeutral() : topic.reactBad());

      if (cdReady) {
         int next = addScore(player, comp, rawDelta);
         q.putLong("aff_cd_" + comp.id, player.serverLevel().getGameTime() + 200L);
         q.putInt("aff_topic_" + comp.id, (idx + 1) % list.length);
         if (rawDelta > 0) {
            player.serverLevel().sendParticles(ParticleTypes.HEART, speakerMob.getX(), speakerMob.getY() + 1.5, speakerMob.getZ(), rawDelta >= 10 ? 10 : 4, 0.35, 0.35, 0.35, 0.02);
            player.serverLevel().playSound(null, speakerMob.getX(), speakerMob.getY(), speakerMob.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.NEUTRAL, 0.9F, 1.2F);
         } else {
            player.serverLevel().sendParticles(ParticleTypes.ANGRY_VILLAGER, speakerMob.getX(), speakerMob.getY() + 1.5, speakerMob.getZ(), 6, 0.35, 0.35, 0.35, 0.02);
            player.serverLevel().playSound(null, speakerMob.getX(), speakerMob.getY(), speakerMob.getZ(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 0.9F);
         }
         return reaction + " [Alegría " + (rawDelta >= 0 ? "+" + rawDelta : rawDelta) + " -> " + next + "%: " + moodLabel(next) + "]";
      } else {
         return reaction + " (Acabas de conversar; el medidor volverá a cambiar en unos segundos).";
      }
   }

   // =========================================================================
   // MISIONES POR PUNTO DE CONTROL (FUKO, YEFRI Y SILAS)
   // =========================================================================

   private static String cpStateKey(Companion comp, int cp) {
      return "cpq_" + comp.id + "_" + cp + "_state"; // 0=none, 1=active, 2=done
   }

   private static String cpProgKey(Companion comp, int cp) {
      return "cpq_" + comp.id + "_" + cp + "_prog";
   }

   public static int currentRaceCp(ServerPlayer player) {
      return Mth.clamp(NpcQuestManager.getSbrData(player).getInt("cp_index"), 0, 3);
   }

   public static void appendCheckpointQuestOption(
      ServerPlayer player, Companion comp, List<S2COpenNpcDialoguePacket.Option> opts
   ) {
      int cp = currentRaceCp(player);
      int st = NpcQuestManager.getQuestData(player).getInt(cpStateKey(comp, cp));
      int prog = NpcQuestManager.getQuestData(player).getInt(cpProgKey(comp, cp));
      String cpTag = "PC " + (cp + 1);
      if (st == 0) {
         opts.add(new S2COpenNpcDialoguePacket.Option(comp.id + "_cpq", "Misión " + cpTag + ": " + cpQuestTitle(comp, cp), S2COpenNpcDialoguePacket.STYLE_QUEST));
      } else if (st == 1) {
         String progressHint = cp == 2 && comp == Companion.FUKO || (cp == 1 && comp == Companion.YEFRI) || (cp == 3 && comp == Companion.YEFRI) || (cp == 2 && comp == Companion.SILAS)
            ? " (" + prog + "/" + cpKillTarget(comp, cp) + ")"
            : " (Entregar)";
         opts.add(new S2COpenNpcDialoguePacket.Option(comp.id + "_cpq", "Misión " + cpTag + progressHint, S2COpenNpcDialoguePacket.STYLE_QUEST));
      } else {
         opts.add(new S2COpenNpcDialoguePacket.Option(comp.id + "_cpq", "Misión " + cpTag + " completada", S2COpenNpcDialoguePacket.STYLE_NORMAL));
      }
   }

   private static String cpQuestTitle(Companion comp, int cp) {
      return switch (comp) {
         case FUKO -> switch (cp) {
            case 0 -> "Fruta fresca (3 Manzanas)";
            case 1 -> "Fogata tibia (4 Carbón + 2 Pan)";
            case 2 -> "Purificar el desierto (3 enemigos)";
            default -> "Última reserva (2 Oro)";
         };
         case YEFRI -> switch (cp) {
            case 0 -> "Forraje de galope (4 Trigo + 2 Zanahorias)";
            case 1 -> "Romper el bloqueo (3 enemigos)";
            case 2 -> "Chispa en la arena (3 Arena + 2 Azúcar)";
            default -> "Sprint final (4 enemigos o 1 Stand)";
         };
         case SILAS -> switch (cp) {
            case 0 -> "Bitácora de ruta (2 Papel + 3 Pan)";
            case 1 -> "Suministros metálicos (4 Hierro)";
            case 2 -> "Barrer la Palma (3 enemigos)";
            default -> "Inversión final (4 Lingotes de Oro)";
         };
      };
   }

   private static int cpKillTarget(Companion comp, int cp) {
      if (comp == Companion.YEFRI && cp == 3) {
         return 4;
      }
      return 3;
   }

   public static String handleCheckpointQuestChoice(ServerPlayer player, Companion comp, Mob speakerMob) {
      int cp = currentRaceCp(player);
      CompoundTag q = NpcQuestManager.getQuestData(player);
      String sk = cpStateKey(comp, cp);
      String pk = cpProgKey(comp, cp);
      int st = q.getInt(sk);
      int prog = q.getInt(pk);

      if (st >= 2) {
         return "«Ya completamos mi encargo del Punto de Control " + (cp + 1) + ". ¡Avancemos al siguiente tramo de la carrera!»";
      }
      if (st == 0) {
         q.putInt(sk, 1);
         q.putInt(pk, 0);
         return "«Encargo del Punto de Control " + (cp + 1) + " activado (" + cpQuestTitle(comp, cp) + "). ¡Completemos esto y te ayudaré con gusto!»";
      }

      boolean ready = false;
      String statusMsg = "";
      switch (comp) {
         case FUKO -> {
            switch (cp) {
               case 0 -> {
                  int apples = NpcQuestManager.countItem(player.getInventory(), Items.APPLE);
                  if (apples >= 3) {
                     NpcQuestManager.consumeItem(player.getInventory(), Items.APPLE, 3);
                     ready = true;
                  } else {
                     statusMsg = "«Necesito 3 Manzanas para recuperar fuerzas en la aldea (" + apples + "/3).»";
                  }
               }
               case 1 -> {
                  int coal = NpcQuestManager.countItem(player.getInventory(), Items.COAL);
                  int bread = NpcQuestManager.countItem(player.getInventory(), Items.BREAD);
                  if (coal >= 4 && bread >= 2) {
                     NpcQuestManager.consumeItem(player.getInventory(), Items.COAL, 4);
                     NpcQuestManager.consumeItem(player.getInventory(), Items.BREAD, 2);
                     ready = true;
                  } else {
                     statusMsg = "«Me faltan 4 de Carbón (" + coal + "/4) y 2 Panes (" + bread + "/2) para el campamento.»";
                  }
               }
               case 2 -> {
                  if (prog >= 3) {
                     ready = true;
                  } else {
                     statusMsg = "«Derrota " + prog + "/3 monstruos o cazadores cerca de la Palma del Diablo.»";
                  }
               }
               default -> {
                  int gold = NpcQuestManager.countItem(player.getInventory(), Items.GOLD_INGOT);
                  if (gold >= 2) {
                     NpcQuestManager.consumeItem(player.getInventory(), Items.GOLD_INGOT, 2);
                     ready = true;
                  } else {
                     statusMsg = "«Tráeme 2 Lingotes de Oro (" + gold + "/2) para potenciar nuestras curaciones hacia la meta.»";
                  }
               }
            }
         }
         case YEFRI -> {
            switch (cp) {
               case 0 -> {
                  int w = NpcQuestManager.countItem(player.getInventory(), Items.WHEAT);
                  int c = NpcQuestManager.countItem(player.getInventory(), Items.CARROT);
                  if (w >= 4 && c >= 2) {
                     NpcQuestManager.consumeItem(player.getInventory(), Items.WHEAT, 4);
                     NpcQuestManager.consumeItem(player.getInventory(), Items.CARROT, 2);
                     ready = true;
                  } else {
                     statusMsg = "«Faltan 4 Trigo (" + w + "/4) y 2 Zanahorias (" + c + "/2) para los caballos.»";
                  }
               }
               case 1 -> {
                  if (prog >= 3) {
                     ready = true;
                  } else {
                     statusMsg = "«Aún faltan enemigos por limpiar junto al campamento (" + prog + "/3).»";
                  }
               }
               case 2 -> {
                  int sand = NpcQuestManager.countItem(player.getInventory(), Blocks.SAND.asItem());
                  int sugar = NpcQuestManager.countItem(player.getInventory(), Items.SUGAR);
                  if (sand >= 3 && sugar >= 2) {
                     NpcQuestManager.consumeItem(player.getInventory(), Blocks.SAND.asItem(), 3);
                     NpcQuestManager.consumeItem(player.getInventory(), Items.SUGAR, 2);
                     ready = true;
                  } else {
                     statusMsg = "«Consigue 3 bloques de Arena (" + sand + "/3) y 2 de Azúcar (" + sugar + "/2).»";
                  }
               }
               default -> {
                  if (prog >= 4) {
                     ready = true;
                  } else {
                     statusMsg = "«Derrota 4 enemigos o 1 Usuario Stand camino a la meta (" + prog + "/4).»";
                  }
               }
            }
         }
         case SILAS -> {
            switch (cp) {
               case 0 -> {
                  int p = NpcQuestManager.countItem(player.getInventory(), Items.PAPER);
                  int b = NpcQuestManager.countItem(player.getInventory(), Items.BREAD);
                  if (p >= 2 && b >= 3) {
                     NpcQuestManager.consumeItem(player.getInventory(), Items.PAPER, 2);
                     NpcQuestManager.consumeItem(player.getInventory(), Items.BREAD, 3);
                     ready = true;
                  } else {
                     statusMsg = "«Necesito 2 de Papel (" + p + "/2) y 3 Panes (" + b + "/3) para anotar la ruta.»";
                  }
               }
               case 1 -> {
                  int iron = NpcQuestManager.countItem(player.getInventory(), Items.IRON_INGOT);
                  if (iron >= 4) {
                     NpcQuestManager.consumeItem(player.getInventory(), Items.IRON_INGOT, 4);
                     ready = true;
                  } else {
                     statusMsg = "«Faltan 4 Lingotes de Hierro (" + iron + "/4) para herraduras nuevas.»";
                  }
               }
               case 2 -> {
                  if (prog >= 3) {
                     ready = true;
                  } else {
                     statusMsg = "«Despeja 3 amenazas de la Palma del Diablo (" + prog + "/3).»";
                  }
               }
               default -> {
                  int gold = NpcQuestManager.countItem(player.getInventory(), Items.GOLD_INGOT);
                  if (gold >= 4) {
                     NpcQuestManager.consumeItem(player.getInventory(), Items.GOLD_INGOT, 4);
                     ready = true;
                  } else {
                     statusMsg = "«Necesito 4 Lingotes de Oro (" + gold + "/4) para cerrar nuestros preparativos de meta.»";
                  }
               }
            }
         }
      }

      if (!ready) {
         return statusMsg;
      }

      q.putInt(sk, 2);
      int nextScore = addScore(player, comp, 15);
      player.giveExperiencePoints(110);
      NpcQuestManager.giveItem(player, new ItemStack(Items.EMERALD, 6 + cp * 2));
      if (comp == Companion.FUKO) {
         player.heal(10.0F);
         NpcQuestManager.giveItem(player, new ItemStack(ModItems.HERBAL_TEA.get(), 1));
      } else if (comp == Companion.YEFRI) {
         NpcQuestManager.giveItem(player, new ItemStack(Items.GOLDEN_CARROT, 3));
      } else {
         NpcQuestManager.giveItem(player, new ItemStack(Items.EXPERIENCE_BOTTLE, 4));
      }
      player.serverLevel().sendParticles(ParticleTypes.HEART, speakerMob.getX(), speakerMob.getY() + 1.6, speakerMob.getZ(), 10, 0.35, 0.35, 0.35, 0.02);
      player.serverLevel().playSound(null, speakerMob.getX(), speakerMob.getY(), speakerMob.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.15F);
      return "«¡Misión de Punto de Control " + (cp + 1) + " completada! ¡Alegría +15 -> " + nextScore + "% (" + moodLabel(nextScore) + ") y recompensa entregada!»";
   }

   public static void onEnemyKilled(ServerPlayer player, LivingEntity dead) {
      if (player == null || dead == null) {
         return;
      }
      boolean valid = dead instanceof Monster || dead instanceof DioBossEntity || (dead instanceof HumanStandUserEntity h && h.isSbrHunter());
      if (!valid) {
         return;
      }
      CompoundTag q = NpcQuestManager.getQuestData(player);
      int cp = currentRaceCp(player);

      if (cp == 2 && q.getInt(cpStateKey(Companion.FUKO, 2)) == 1) {
         int p = Math.min(3, q.getInt(cpProgKey(Companion.FUKO, 2)) + 1);
         q.putInt(cpProgKey(Companion.FUKO, 2), p);
         player.displayClientMessage(Component.literal("Fuko (PC 3): " + p + "/3 amenazas eliminadas.").withStyle(ChatFormatting.GREEN), true);
      }
      if (cp == 1 && q.getInt(cpStateKey(Companion.YEFRI, 1)) == 1) {
         int p = Math.min(3, q.getInt(cpProgKey(Companion.YEFRI, 1)) + 1);
         q.putInt(cpProgKey(Companion.YEFRI, 1), p);
         player.displayClientMessage(Component.literal("Yefri (PC 2): " + p + "/3 enemigos eliminados.").withStyle(ChatFormatting.AQUA), true);
      }
      if (cp == 3 && q.getInt(cpStateKey(Companion.YEFRI, 3)) == 1) {
         int delta = (dead instanceof HumanStandUserEntity || dead instanceof DioBossEntity) ? 4 : 1;
         int p = Math.min(4, q.getInt(cpProgKey(Companion.YEFRI, 3)) + delta);
         q.putInt(cpProgKey(Companion.YEFRI, 3), p);
         player.displayClientMessage(Component.literal("Yefri (PC 4): " + p + "/4 enemigos derrotados.").withStyle(ChatFormatting.AQUA), true);
      }
      if (cp == 2 && q.getInt(cpStateKey(Companion.SILAS, 2)) == 1) {
         int p = Math.min(3, q.getInt(cpProgKey(Companion.SILAS, 2)) + 1);
         q.putInt(cpProgKey(Companion.SILAS, 2), p);
         player.displayClientMessage(Component.literal("Silas (PC 3): " + p + "/3 amenazas barridas.").withStyle(ChatFormatting.YELLOW), true);
      }
   }

   // =========================================================================
   // COMENTARIOS EN VIVO DURANTE LA CARRERA
   // =========================================================================

   public static void tickCompanionRaceCommentary(ServerPlayer player, int cpIndex, int playerRank, boolean checkpointChanged) {
      if (player == null || player.level().isClientSide()) {
         return;
      }
      CompoundTag sbr = NpcQuestManager.getSbrData(player);
      long now = player.serverLevel().getGameTime();
      long last = sbr.getLong("last_commentary_tick");
      if (!checkpointChanged && now - last < 560L) {
         return;
      }

      ServerLevel level = player.serverLevel();
      AABB box = player.getBoundingBox().inflate(48.0);
      List<FukoEntity> fukos = level.getEntitiesOfClass(FukoEntity.class, box, LivingEntity::isAlive);
      List<YefriEntity> yefris = level.getEntitiesOfClass(YefriEntity.class, box, y -> y.isAlive() && !y.isViolent());
      List<HabitantEntity> silasList = level.getEntitiesOfClass(HabitantEntity.class, box, h -> h.isAlive() && h.isSecretEnemy() && !h.isBetrayed());

      Mob chosen = null;
      Companion comp = null;
      if (!fukos.isEmpty() && ((now / 10L) % 3L == 0 || yefris.isEmpty() && silasList.isEmpty())) {
         chosen = fukos.get(0);
         comp = Companion.FUKO;
      } else if (!yefris.isEmpty() && ((now / 10L) % 3L == 1 || silasList.isEmpty())) {
         chosen = yefris.get(0);
         comp = Companion.YEFRI;
      } else if (!silasList.isEmpty()) {
         chosen = silasList.get(0);
         comp = Companion.SILAS;
      }

      if (chosen == null || comp == null) {
         return;
      }

      sbr.putLong("last_commentary_tick", now);
      int joy = getScore(player, comp);
      String line = buildRaceCommentLine(comp, cpIndex, playerRank, joy, checkpointChanged);
      ModNetwork.sendNpcSpeech(chosen, comp.displayName, line, 95);
      player.sendSystemMessage(
         Component.literal(comp.displayName + ": ").withStyle(comp == Companion.FUKO ? ChatFormatting.GREEN : (comp == Companion.YEFRI ? ChatFormatting.AQUA : ChatFormatting.GOLD))
            .append(Component.literal(line).withStyle(ChatFormatting.WHITE))
      );
   }

   private static String buildRaceCommentLine(Companion comp, int cpIndex, int rank, int joy, boolean arrived) {
      boolean happy = joy >= 65;
      boolean cold = joy < 35;
      return switch (comp) {
         case FUKO -> {
            if (arrived) {
               yield happy
                  ? "«¡Superamos el punto de control juntos! ¡Gold Experience siente nuestra buena energía!»"
                  : "«Llegamos al punto de control. No te olvides de revisar si hay pistas del Cadáver Santo.»";
            }
            if (cold) {
               yield "«Sigo avanzando contigo, aunque ojalá cuidaras más la vida en el camino...»";
            }
            yield switch (cpIndex) {
               case 0 -> "«¡El viento huele a aldea y gente animando! ¡Sigamos galopando sin herir a nadie!»";
               case 1 -> rank == 1 ? "«¡Vamos en cabeza hacia el campamento! ¡Mantén ese ritmo constante!»" : "«Diego y Gyro aceleraron adelante, pero confío en ti.»";
               case 2 -> "«Qué extraño calor emana de la Palma del Diablo... Dicen que aquí yace algo sagrado.»";
               default -> "«¡La Meta está cada vez más cerca! ¡Dalo todo en el tramo final!»";
            };
         }
         case YEFRI -> {
            if (arrived) {
               yield happy
                  ? "«¡BOOOOM! ¡Otro punto de control reventado! ¡Nadie frena a este dúo!»"
                  : "«Bien, un tramo menos. ¿Viste si alguien hablaba del Cadáver Santo?»";
            }
            if (cold) {
               yield "«Qué tenso vas... Bueno, corre como quieras, yo sigo a mi ritmo.»";
            }
            yield switch (cpIndex) {
               case 0 -> "«¡Jajaja, esto apenas calienta los cascos! ¡Aceleremos al máximo hacia la aldea!»";
               case 1 -> rank == 1 ? "«¡NÚMERO UNO! ¡Mira cómo muerden el polvo los demás corredores!»" : "«¡Ese dinosaurio y Gyro corren duro! ¡Hay que pasarlos con Soft & Wet!»";
               case 2 -> "«¡Cuidado con la Palma del Diablo! La arena se mueve rara por culpa de esas reliquias.»";
               default -> "«¡ULTIMA RECTA! ¡Si apretamos ahora, cruzamos la meta como leyendas!»";
            };
         }
         case SILAS -> {
            if (arrived) {
               yield happy
                  ? "«Impresionante precisión al llegar aquí... Cada pista del Cadáver nos acerca a la cima.»"
                  : "«Punto alcanzado. No desperdicies tiempo mirando atrás.»";
            }
            if (cold) {
               yield "«Hmph... Qué curioso que creas poder ignorar el poder oculto de esta carrera.»";
            }
            yield switch (cpIndex) {
               case 0 -> "«La aldea está llena de rumores sobre un Cadáver Santo... presta atención a los habitantes.»";
               case 1 -> rank == 1 ? "«Ir de primero atrae miradas peligrosas y cazadores de Stand. Mantente alerta.»" : "«Alcanzaremos al líder en el momento justo; sigue mi consejo.»";
               case 2 -> "«La Palma del Diablo siempre protege las reliquias del Santo... qué tesoro aguarda en la meta.»";
               default -> "«¡Ya casi tocamos la Meta! Pronto descubrirás quién merece el triunfo...»";
            };
         }
      };
   }
}
