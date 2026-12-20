package com.jojo.mod.dialogue.trees;

import com.jojo.mod.cinematic.RaceCinematicManager;
import com.jojo.mod.dialogue.DialogueActionResult;
import com.jojo.mod.dialogue.DialogueCondition;
import com.jojo.mod.dialogue.DialogueContext;
import com.jojo.mod.dialogue.DialogueOption;
import com.jojo.mod.mob.FukoEntity;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.YefriEntity;
import com.jojo.mod.mob.YefriSupport;
import com.jojo.mod.quest.CompanionAffinityManager;
import com.jojo.mod.quest.NpcQuestManager;
import com.jojo.mod.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Shared built-in gameplay option injectors and dynamic status text resolvers used by both
 * JSON-driven dialogue trees and compiled Java fallback trees.
 */
public final class DialogueBuiltinInjectors {
   private DialogueBuiltinInjectors() {
   }

   public static List<DialogueOption> resolve(String injectorId, DialogueContext ctx) {
      if (injectorId == null || ctx == null) {
         return List.of();
      }
      List<DialogueOption> out = new ArrayList<>();
      switch (injectorId) {
         case "yefri_root_gameplay" -> appendYefriRootGameplay(ctx, out);
         case "yefri_quests_options" -> appendYefriQuestsOptions(ctx, out);
         case "yefri_personality_options" ->
            DialogueTreeRegistry.addPersonalityChatOptions(ctx, CompanionAffinityManager.Companion.YEFRI, "yefri_personality", out);
         case "fuko_root_gameplay" -> appendFukoRootGameplay(ctx, out);
         case "fuko_quests_options" -> appendFukoQuestsOptions(ctx, out);
         case "fuko_personality_options" ->
            DialogueTreeRegistry.addPersonalityChatOptions(ctx, CompanionAffinityManager.Companion.FUKO, "fuko_personality", out);
         case "silas_root_gameplay" -> appendSilasRootGameplay(ctx, out);
         case "silas_personality_options" ->
            DialogueTreeRegistry.addPersonalityChatOptions(ctx, CompanionAffinityManager.Companion.SILAS, "silas_personality", out);
         default -> {
         }
      }
      return out;
   }

   public static String resolveDynamicText(String key, DialogueContext ctx) {
      if (key == null || ctx == null) {
         return "";
      }
      return switch (key) {
         case "yefri_quests_text" -> resolveYefriQuestsText(ctx);
         case "yefri_personality_text" -> resolvePersonalityText(ctx, CompanionAffinityManager.Companion.YEFRI);
         case "fuko_quests_text" -> resolveFukoQuestsText(ctx);
         case "fuko_personality_text" -> resolvePersonalityText(ctx, CompanionAffinityManager.Companion.FUKO);
         case "silas_root_text" -> resolveSilasRootText(ctx);
         case "silas_personality_text" -> resolvePersonalityText(ctx, CompanionAffinityManager.Companion.SILAS);
         default -> "";
      };
   }

   private static String resolvePersonalityText(DialogueContext ctx, CompanionAffinityManager.Companion comp) {
      CompanionAffinityManager.ChatTopic topic =
         CompanionAffinityManager.topicsFor(comp)[CompanionAffinityManager.getTopicIndex(ctx.player(), comp)];
      return topic.prompt();
   }

   // =========================================================================
   // YEFRI
   // =========================================================================

   public static void appendYefriRootGameplay(DialogueContext ctx, List<DialogueOption> opts) {
      if (ctx.npc() instanceof YefriEntity yefri) {
         boolean following = yefri.allyFollowing && ctx.player().getUUID().equals(yefri.allyUuid);
         opts.add(
            DialogueOption.builder("yefri_follow", following ? "Orden: Esperar aquí" : "Orden: Acompañarme en la carrera")
               .style(DialogueOption.STYLE_NORMAL)
               .next("root")
               .action(c -> {
                  if (c.npc() instanceof YefriEntity y) {
                     y.allyUuid = c.player().getUUID();
                     y.allyFollowing = !y.allyFollowing;
                     return DialogueActionResult.message(
                        y.allyFollowing
                           ? "«¡Daleee! Voy detrás de ti con Soft & Wet cubriendo cada punto de control, {player}.»"
                           : "«Aquí espero chill vigilando la zona, avísame cuando arranquemos.»"
                     );
                  }
                  return DialogueActionResult.none();
               })
               .build()
         );
      }

      if (NpcQuestManager.countItem(ctx.player().getInventory(), ModItems.BEER.get()) > 0) {
         opts.add(
            DialogueOption.builder("yefri_beer", "Invitarle una Cerveza (¡Peligro!)")
               .style(DialogueOption.STYLE_DANGER)
               .action(c -> {
                  if (c.npc() instanceof YefriEntity y) {
                     for (int i = 0; i < c.player().getInventory().getContainerSize(); i++) {
                        ItemStack st = c.player().getInventory().getItem(i);
                        if (!st.isEmpty() && st.is(ModItems.BEER.get())) {
                           YefriSupport.onGivenBeer(y, c.player(), st);
                           return DialogueActionResult.closeSilent();
                        }
                     }
                  }
                  return DialogueActionResult.message("«No tienes cerveza encima.»");
               })
               .build()
         );
      }
   }

   public static String resolveYefriQuestsText(DialogueContext ctx) {
      CompoundTag q = NpcQuestManager.getQuestData(ctx.player());
      int q1 = q.getInt(NpcQuestManager.KEY_YEFRI_Q1_STATE);
      int q2 = q.getInt(NpcQuestManager.KEY_YEFRI_Q2_STATE);
      int q2Kills = q.getInt(NpcQuestManager.KEY_YEFRI_Q2_KILLS);
      if (q1 < 2) {
         if (q1 == 0) {
            return "«Este calor del desierto me deja seco, {player}... Si me consigues ingredientes para preparar cerveza fresca, te invito unas botellas.»";
         }
         int w = NpcQuestManager.countItem(ctx.player().getInventory(), Items.WHEAT);
         int s = NpcQuestManager.countItem(ctx.player().getInventory(), Items.SUGAR);
         int b = NpcQuestManager.countItem(ctx.player().getInventory(), Items.GLASS_BOTTLE);
         return "«¿Trajiste 3 Trigo (" + w + "/3), 2 Azúcar (" + s + "/2) y 1 Botella (" + b + "/1)?»";
      }
      if (q2 < 2) {
         if (q2 == 0) {
            return "«Ya veo que sabes moverte. Derrota 5 monstruos o 1 usuario de Stand enemigo y te daré la bendición de Soft & Wet.»";
         }
         if (q2Kills < 5) {
            return "«Te faltan combates todavía: llevas " + q2Kills + "/5.»";
         }
         return "«¡Brutal! Ahora sí me caes bien. Reclama tu recompensa de Soft & Wet.»";
      }
      return "«Todo listo, socio. Pídeme la Bendición de Burbujas o avancemos con los encargos de los puntos de control.»";
   }

   public static void appendYefriQuestsOptions(DialogueContext ctx, List<DialogueOption> opts) {
      CompoundTag q = NpcQuestManager.getQuestData(ctx.player());
      int q1 = q.getInt(NpcQuestManager.KEY_YEFRI_Q1_STATE);
      int q2 = q.getInt(NpcQuestManager.KEY_YEFRI_Q2_STATE);
      int q2Kills = q.getInt(NpcQuestManager.KEY_YEFRI_Q2_KILLS);

      if (q1 == 0) {
         opts.add(
            DialogueOption.builder("yefri_q1_accept", "Aceptar Misión 1: Sed del Desierto (3 Trigo, 2 Azúcar, 1 Botella)")
               .style(DialogueOption.STYLE_QUEST)
               .next("yefri_quests")
               .action(c -> {
                  NpcQuestManager.getQuestData(c.player()).putInt(NpcQuestManager.KEY_YEFRI_Q1_STATE, 1);
                  return DialogueActionResult.message("«Consigue 3 de Trigo, 2 de Azúcar y 1 Botella de Vidrio. ¡Sin eso no hay fiesta!»");
               })
               .build()
         );
      } else if (q1 == 1) {
         opts.add(
            DialogueOption.builder("yefri_q1_turnin", "Entregar ingredientes de Sed del Desierto")
               .style(DialogueOption.STYLE_QUEST)
               .next("yefri_quests")
               .action(c -> {
                  if (NpcQuestManager.countItem(c.player().getInventory(), Items.WHEAT) >= 3
                     && NpcQuestManager.countItem(c.player().getInventory(), Items.SUGAR) >= 2
                     && NpcQuestManager.countItem(c.player().getInventory(), Items.GLASS_BOTTLE) >= 1) {
                     NpcQuestManager.consumeItem(c.player().getInventory(), Items.WHEAT, 3);
                     NpcQuestManager.consumeItem(c.player().getInventory(), Items.SUGAR, 2);
                     NpcQuestManager.consumeItem(c.player().getInventory(), Items.GLASS_BOTTLE, 1);
                     NpcQuestManager.getQuestData(c.player()).putInt(NpcQuestManager.KEY_YEFRI_Q1_STATE, 2);
                     NpcQuestManager.giveItem(c.player(), new ItemStack(ModItems.BEER.get(), 2));
                     NpcQuestManager.giveItem(c.player(), new ItemStack(Items.EMERALD, 6));
                     c.npc().modifyReputation(c.player().getUUID(), 12);
                     c.level().playSound(null, c.npc().getX(), c.npc().getY(), c.npc().getZ(), SoundEvents.GENERIC_DRINK, SoundSource.NEUTRAL, 1.0F, 1.0F);
                     return DialogueActionResult.message("«¡Esooo! Toma 2 Cervezas bien frías y 6 Esmeraldas. Pero ojo con dármelas si no quieres pelear contra Soft & Wet.»");
                  }
                  return DialogueActionResult.message("«Aún te faltan ingredientes: necesito 3 Trigo, 2 Azúcar y 1 Botella.»");
               })
               .build()
         );
      } else if (q2 == 0) {
         opts.add(
            DialogueOption.builder("yefri_q2_accept", "Aceptar Misión 2: Prueba de Burbujas (5 enemigos o 1 Stand)")
               .style(DialogueOption.STYLE_QUEST)
               .next("yefri_quests")
               .action(c -> {
                  CompoundTag qt = NpcQuestManager.getQuestData(c.player());
                  qt.putInt(NpcQuestManager.KEY_YEFRI_Q2_STATE, 1);
                  qt.putInt(NpcQuestManager.KEY_YEFRI_Q2_KILLS, 0);
                  return DialogueActionResult.message("«Derrota 5 monstruos o 1 usuario de Stand enemigo y regresa conmigo.»");
               })
               .build()
         );
      } else if (q2 == 1 && q2Kills >= 5) {
         opts.add(
            DialogueOption.builder("yefri_q2_turnin", "Completar Misión 2 (Desbloquear Bendición)")
               .style(DialogueOption.STYLE_QUEST)
               .next("yefri_quests")
               .action(c -> {
                  NpcQuestManager.getQuestData(c.player()).putInt(NpcQuestManager.KEY_YEFRI_Q2_STATE, 2);
                  NpcQuestManager.giveItem(c.player(), new ItemStack(Items.EMERALD, 12));
                  NpcQuestManager.giveItem(c.player(), new ItemStack(ModItems.HERBAL_TEA.get(), 1));
                  c.npc().modifyReputation(c.player().getUUID(), 15);
                  c.level().playSound(null, c.npc().getX(), c.npc().getY(), c.npc().getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.05F);
                  return DialogueActionResult.message("«¡Crack total! Toma 12 Esmeraldas y un Té. Ya puedes pedirme la Bendición de Burbujas cuando quieras.»");
               })
               .build()
         );
      } else if (q2 >= 2) {
         opts.add(
            DialogueOption.builder("yefri_blessing", "Pedir Bendición de Burbujas Soft & Wet")
               .style(DialogueOption.STYLE_QUEST)
               .next("yefri_quests")
               .action(c -> {
                  CompoundTag qt = NpcQuestManager.getQuestData(c.player());
                  long now = c.level().getGameTime();
                  long until = qt.getLong(NpcQuestManager.KEY_YEFRI_BUFF_CD);
                  if (now < until) {
                     return DialogueActionResult.message("«Mis burbujas están recargándose, vuelve en un rato.»");
                  }
                  qt.putLong(NpcQuestManager.KEY_YEFRI_BUFF_CD, now + 6000L);
                  boolean highJoy = CompanionAffinityManager.getScore(c.player(), CompanionAffinityManager.Companion.YEFRI) >= 75 || c.reputation() >= 40;
                  int dur = highJoy ? 3600 : 2400;
                  c.player().addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, dur, highJoy ? 2 : 1));
                  c.player().addEffect(new MobEffectInstance(MobEffects.JUMP, dur, 1));
                  c.player().addEffect(new MobEffectInstance(MobEffects.ABSORPTION, dur, 1));
                  c.level().sendParticles(ParticleTypes.BUBBLE_POP, c.player().getX(), c.player().getY() + 1.1, c.player().getZ(), 18, 0.5, 0.6, 0.5, 0.04);
                  return DialogueActionResult.message("«¡Soft & Wet! Toma estas burbujas protectoras para correr más rápido que el viento.»");
               })
               .build()
         );
      }

      DialogueTreeRegistry.addCheckpointQuestOption(ctx, CompanionAffinityManager.Companion.YEFRI, "yefri_quests", opts);
      DialogueTreeRegistry.addCorpseMysteryOption(ctx, "yefri_quests", opts);
   }

   // =========================================================================
   // FUKO
   // =========================================================================

   public static void appendFukoRootGameplay(DialogueContext ctx, List<DialogueOption> opts) {
      FukoEntity fuko = ctx.npc() instanceof FukoEntity f ? f : null;
      boolean isAlly = fuko != null && ctx.player().getUUID().equals(fuko.allyUuid);
      if (isAlly) {
         opts.add(
            DialogueOption.builder("fuko_follow", fuko.allyFollowing ? "Orden: Esperar aquí" : "Orden: Seguirme")
               .style(DialogueOption.STYLE_NORMAL)
               .next("root")
               .action(c -> {
                  if (c.npc() instanceof FukoEntity f && c.player().getUUID().equals(f.allyUuid)) {
                     f.allyFollowing = !f.allyFollowing;
                     f.setTarget(null);
                     if (!f.allyFollowing) {
                        f.getNavigation().stop();
                        StandEntity stand = JUtils.getStand(f);
                        if (stand != null) {
                           stand.desummon();
                        }
                     }
                     return DialogueActionResult.message(
                        f.allyFollowing ? "«¡De acuerdo, {player}, te seguiré de cerca!»" : "«Esperaré aquí vigilando el área con atención.»"
                     );
                  }
                  return DialogueActionResult.none();
               })
               .build()
         );
      } else if (fuko != null && fuko.allyUuid == null) {
         opts.add(
            DialogueOption.builder("fuko_ally_flower", "Unirse con 1 Flor Roja rápida")
               .style(DialogueOption.STYLE_FRIENDLY)
               .condition(DialogueCondition.hasRedFlowers(1))
               .next("root")
               .action(c -> {
                  if (c.npc() instanceof FukoEntity f && f.allyUuid == null && NpcQuestManager.consumeRedFlowers(c.player().getInventory(), 1)) {
                     f.allyUuid = c.player().getUUID();
                     f.allyFollowing = true;
                     f.setTarget(null);
                     f.setPersistenceRequired();
                     f.modifyReputation(c.player().getUUID(), 15);
                     c.level().sendParticles(ParticleTypes.HEART, f.getX(), f.getY() + 1.2, f.getZ(), 10, 0.4, 0.5, 0.4, 0.02);
                     return DialogueActionResult.message("«¡Gracias por la flor roja, {player}! Cuenta conmigo y con mi Gold Experience.»");
                  }
                  return DialogueActionResult.message("«Necesitas al menos 1 Flor Roja (Amapola, Tulipán Rojo o Rosal) en tu inventario.»");
               })
               .build()
         );
      }
   }

   public static String resolveFukoQuestsText(DialogueContext ctx) {
      CompoundTag q = NpcQuestManager.getQuestData(ctx.player());
      int q1 = q.getInt(NpcQuestManager.KEY_FUKO_Q1_STATE);
      int q2 = q.getInt(NpcQuestManager.KEY_FUKO_Q2_STATE);
      int q2Kills = q.getInt(NpcQuestManager.KEY_FUKO_Q2_KILLS);
      if (q1 < 2) {
         if (q1 == 0) {
            return "«Si me ayudas a reunir flores rojas y polvo de hueso para hacer florecer la aldea, me uniré a ti en tu viaje, {player}.»";
         }
         int flowers = NpcQuestManager.countRedFlowers(ctx.player().getInventory());
         int bone = NpcQuestManager.countItem(ctx.player().getInventory(), Items.BONE_MEAL);
         return "«¿Conseguiste las 5 Flores Rojas (" + flowers + "/5) y los 4 de Polvo de Hueso (" + bone + "/4)?»";
      }
      if (q2 < 2) {
         if (q2 == 0) {
            return "«¡Gracias por ser tan amable! Si derrotamos juntos a 6 enemigos peligrosos, mi Gold Experience podrá canalizar curación avanzada para ti.»";
         }
         if (q2Kills < 6) {
            return "«Sigue protegiendo la vida del camino: llevas " + q2Kills + "/6 enemigos derrotados.»";
         }
         return "«¡Lo lograste! Mi Gold Experience ahora brilla con mucha más energía vital.»";
      }
      return "«Mi Gold Experience siempre estará listo para curarte y protegerte durante la Steel Ball Run.»";
   }

   public static void appendFukoQuestsOptions(DialogueContext ctx, List<DialogueOption> opts) {
      CompoundTag q = NpcQuestManager.getQuestData(ctx.player());
      int q1 = q.getInt(NpcQuestManager.KEY_FUKO_Q1_STATE);
      int q2 = q.getInt(NpcQuestManager.KEY_FUKO_Q2_STATE);
      int q2Kills = q.getInt(NpcQuestManager.KEY_FUKO_Q2_KILLS);
      boolean isAlly = ctx.npc() instanceof FukoEntity f && ctx.player().getUUID().equals(f.allyUuid);

      if (q1 == 0) {
         opts.add(
            DialogueOption.builder("fuko_q1_accept", "Aceptar Misión 1: Semillas de Vida (5 Flores Rojas + 4 Polvo Hueso)")
               .style(DialogueOption.STYLE_QUEST)
               .next("fuko_quests")
               .action(c -> {
                  NpcQuestManager.getQuestData(c.player()).putInt(NpcQuestManager.KEY_FUKO_Q1_STATE, 1);
                  return DialogueActionResult.message("«Tráeme 5 Flores Rojas (Amapola, Tulipán Rojo o Rosal) y 4 de Polvo de Hueso.»");
               })
               .build()
         );
      } else if (q1 == 1) {
         opts.add(
            DialogueOption.builder("fuko_q1_turnin", "Entregar flores y polvo de hueso")
               .style(DialogueOption.STYLE_QUEST)
               .next("fuko_quests")
               .action(c -> {
                  if (NpcQuestManager.countRedFlowers(c.player().getInventory()) >= 5
                     && NpcQuestManager.countItem(c.player().getInventory(), Items.BONE_MEAL) >= 4) {
                     NpcQuestManager.consumeRedFlowers(c.player().getInventory(), 5);
                     NpcQuestManager.consumeItem(c.player().getInventory(), Items.BONE_MEAL, 4);
                     NpcQuestManager.getQuestData(c.player()).putInt(NpcQuestManager.KEY_FUKO_Q1_STATE, 2);
                     if (c.npc() instanceof FukoEntity f) {
                        if (f.allyUuid == null) {
                           f.allyUuid = c.player().getUUID();
                           f.allyFollowing = true;
                        }
                        AttributeInstance maxHp = f.getAttribute(Attributes.MAX_HEALTH);
                        if (maxHp != null && maxHp.getBaseValue() < 80.0) {
                           maxHp.setBaseValue(80.0);
                        }
                        f.setHealth(f.getMaxHealth());
                        f.modifyReputation(c.player().getUUID(), 15);
                     }
                     c.player().heal(c.player().getMaxHealth());
                     NpcQuestManager.giveItem(c.player(), new ItemStack(ModItems.HERBAL_TEA.get(), 2));
                     NpcQuestManager.giveItem(c.player(), new ItemStack(Items.EMERALD, 6));
                     c.level().sendParticles(ParticleTypes.HEART, c.npc().getX(), c.npc().getY() + 1.2, c.npc().getZ(), 14, 0.4, 0.5, 0.4, 0.02);
                     return DialogueActionResult.message("«¡Qué hermosas flores! Ahora soy tu aliada oficial con Gold Experience y recibes 2 Tés de Hierbas y 6 Esmeraldas.»");
                  }
                  return DialogueActionResult.message("«Todavía te faltan algunas Flores Rojas o Polvo de Hueso.»");
               })
               .build()
         );
      } else if (q2 == 0) {
         opts.add(
            DialogueOption.builder("fuko_q2_accept", "Aceptar Misión 2: Proteger la Vida (6 enemigos)")
               .style(DialogueOption.STYLE_QUEST)
               .next("fuko_quests")
               .action(c -> {
                  CompoundTag qt = NpcQuestManager.getQuestData(c.player());
                  qt.putInt(NpcQuestManager.KEY_FUKO_Q2_STATE, 1);
                  qt.putInt(NpcQuestManager.KEY_FUKO_Q2_KILLS, 0);
                  return DialogueActionResult.message("«Derrota 6 monstruos o atacantes de la SBR y mejoraré mi poder curativo para protegerte mejor.»");
               })
               .build()
         );
      } else if (q2 == 1 && q2Kills >= 6) {
         opts.add(
            DialogueOption.builder("fuko_q2_turnin", "Completar Misión 2 (Mejora Gold Experience)")
               .style(DialogueOption.STYLE_QUEST)
               .next("fuko_quests")
               .action(c -> {
                  NpcQuestManager.getQuestData(c.player()).putInt(NpcQuestManager.KEY_FUKO_Q2_STATE, 2);
                  NpcQuestManager.giveItem(c.player(), new ItemStack(Items.GOLDEN_APPLE, 3));
                  NpcQuestManager.giveItem(c.player(), new ItemStack(Items.EMERALD, 12));
                  c.npc().modifyReputation(c.player().getUUID(), 15);
                  c.level().playSound(null, c.npc().getX(), c.npc().getY(), c.npc().getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.1F);
                  return DialogueActionResult.message("«¡Increíble! Ahora mi Gold Experience cura el doble y otorga Regeneración II cuando estés herido.»");
               })
               .build()
         );
      }

      if (isAlly) {
         opts.add(
            DialogueOption.builder("fuko_heal_now", "Pedir curación de Gold Experience")
               .style(DialogueOption.STYLE_QUEST)
               .next("fuko_quests")
               .action(c -> {
                  CompoundTag qt = NpcQuestManager.getQuestData(c.player());
                  long now = c.level().getGameTime();
                  long until = qt.getLong(NpcQuestManager.KEY_FUKO_HEAL_CD);
                  if (now < until) {
                     return DialogueActionResult.message("«Gold Experience aún está recargando energía vital. Espera unos segundos.»");
                  }
                  qt.putLong(NpcQuestManager.KEY_FUKO_HEAL_CD, now + 600L);
                  boolean highJoy = CompanionAffinityManager.getScore(c.player(), CompanionAffinityManager.Companion.FUKO) >= 75 || c.reputation() >= 35;
                  float healAmt = (NpcQuestManager.hasFukoEnhancedHeal(c.player()) ? 10.0F : 6.0F) + (highJoy ? 4.0F : 0.0F);
                  c.player().heal(healAmt);
                  c.player().addEffect(new MobEffectInstance(MobEffects.REGENERATION, highJoy ? 180 : 120, NpcQuestManager.hasFukoEnhancedHeal(c.player()) ? 1 : 0));
                  if (highJoy) {
                     c.player().addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 300, 0));
                  }
                  SoundEvent geHeal = JSoundRegistry.GE_HEAL.get();
                  if (geHeal != null) {
                     c.level().playSound(null, c.player().getX(), c.player().getY(), c.player().getZ(), geHeal, SoundSource.NEUTRAL, 0.9F, 1.0F);
                  }
                  c.level().sendParticles(ParticleTypes.HEART, c.player().getX(), c.player().getY() + 1.2, c.player().getZ(), 10, 0.4, 0.4, 0.4, 0.02);
                  return DialogueActionResult.message("«¡Gold Experience! Siente cómo la vida fluye de nuevo por tus heridas, {player}.»");
               })
               .build()
         );
      }

      DialogueTreeRegistry.addCheckpointQuestOption(ctx, CompanionAffinityManager.Companion.FUKO, "fuko_quests", opts);
      DialogueTreeRegistry.addCorpseMysteryOption(ctx, "fuko_quests", opts);
   }

   // =========================================================================
   // SILAS
   // =========================================================================

   public static String resolveSilasRootText(DialogueContext ctx) {
      CompoundTag q = NpcQuestManager.getQuestData(ctx.player());
      int stage = q.getInt(NpcQuestManager.KEY_SILAS_STAGE);
      int kills = q.getInt(NpcQuestManager.KEY_SILAS_KILLS);

      if (ctx.reputation() <= -25) {
         return "«Qué torpe eres al mostrar tanta hostilidad, {player}. Será mejor que hables solo si tienes un trato útil.»";
      }

      return switch (stage) {
         case 0 -> "«Ah, tú eres {player}, el corredor que vi entrar al pueblo... Qué gran porte. Me llamo Silas. Me gustaría ayudarte en esta peligrosa carrera, pero primero veamos si podemos colaborar.»";
         case 1 -> {
            int bread = NpcQuestManager.countItem(ctx.player().getInventory(), Items.BREAD);
            yield "«¿Conseguiste los 6 panes para el puesto de descanso? (" + bread + "/6). Así me ganaré el aprecio de toda la aldea.»";
         }
         case 2 -> "«Excelente trabajo con los suministros, {player}. Ya empiezo a considerarte un aliado valioso. Pero por la noche merodean monstruos cerca del camino... ¿Podrías despejar la zona?»";
         case 3 -> "«¿Cómo va la patrulla? Llevas " + kills + "/5 enemigos derrotados. Cuando termines, sabré que eres alguien digno de mi secreto.»";
         case 4 -> "«Impresionante, {player}... Tengo un último trato comercial antes de entregarte un artefacto muy especial para la carrera: necesito 8 Lingotes de Oro.»";
         case 5 -> {
            int gold = NpcQuestManager.countItem(ctx.player().getInventory(), Items.GOLD_INGOT);
            yield "«¿Trajiste los 8 Lingotes de Oro? (" + gold + "/8). Con eso sellaremos nuestra alianza definitiva.»";
         }
         case 6 -> "«Heh... Por fin confías plenamente en mí, ¿verdad, {player}? Acércate un poco más... tengo un regalo muy especial guardado solo para corredores como tú.»";
         default -> "«...»";
      };
   }

   public static void appendSilasRootGameplay(DialogueContext ctx, List<DialogueOption> opts) {
      CompoundTag q = NpcQuestManager.getQuestData(ctx.player());
      int stage = q.getInt(NpcQuestManager.KEY_SILAS_STAGE);
      int kills = q.getInt(NpcQuestManager.KEY_SILAS_KILLS);
      HabitantEntity silas = ctx.npc() instanceof HabitantEntity h ? h : null;

      appendSilasStageQuestOption(ctx, stage, kills, opts);

      if (stage < 7) {
         DialogueTreeRegistry.addCheckpointQuestOption(ctx, CompanionAffinityManager.Companion.SILAS, "root", opts);
         DialogueTreeRegistry.addCorpseMysteryOption(ctx, "root", opts);

         if (silas != null) {
            boolean following = silas.companionFollowing && ctx.player().getUUID().equals(silas.companionOwnerUuid);
            opts.add(
               DialogueOption.builder("silas_toggle_follow", following ? "Orden: Esperar aquí" : "Orden: Acompañarme en la carrera")
                  .style(DialogueOption.STYLE_NORMAL)
                  .next("root")
                  .action(c -> {
                     if (c.npc() instanceof HabitantEntity s) {
                        s.companionOwnerUuid = c.player().getUUID();
                        s.companionFollowing = !s.companionFollowing;
                        return DialogueActionResult.message(
                           s.companionFollowing
                              ? "«De acuerdo, {player}. Cabalgaré a tu lado por los puntos de control... será interesante ver qué descubrimos.»"
                              : "«Esperaré aquí analizando los movimientos de los demás corredores.»"
                        );
                     }
                     return DialogueActionResult.none();
                  })
                  .build()
            );
         }
      } else {
         opts.add(
            DialogueOption.builder("silas_chat_post", "Conversar sobre la Steel Ball Run")
               .style(DialogueOption.STYLE_NORMAL)
               .next("root")
               .action(c -> DialogueActionResult.message("«¿De verdad creíste que un asesino enviado a cazar corredores se conformaría con vivir aquí?»"))
               .build()
         );
      }
   }

   private static void appendSilasStageQuestOption(DialogueContext ctx, int stage, int kills, List<DialogueOption> opts) {
      switch (stage) {
         case 0 -> opts.add(
            DialogueOption.builder("silas_q1_accept", "Aceptar encargo 1: Suministros (6 Panes)")
               .style(DialogueOption.STYLE_QUEST)
               .next("root")
               .action(c -> {
                  NpcQuestManager.getQuestData(c.player()).putInt(NpcQuestManager.KEY_SILAS_STAGE, 1);
                  return DialogueActionResult.message("«Perfecto. Tráeme 6 Panes para ayudar a los vecinos y recordaré tu generosidad.»");
               })
               .build()
         );
         case 1 -> {
            int bread = NpcQuestManager.countItem(ctx.player().getInventory(), Items.BREAD);
            opts.add(
               DialogueOption.builder("silas_q1_turnin", "Entregar 6 Panes (" + bread + "/6)")
                  .style(DialogueOption.STYLE_QUEST)
                  .next("root")
                  .action(c -> {
                     if (NpcQuestManager.consumeItem(c.player().getInventory(), Items.BREAD, 6)) {
                        NpcQuestManager.getQuestData(c.player()).putInt(NpcQuestManager.KEY_SILAS_STAGE, 2);
                        NpcQuestManager.giveItem(c.player(), new ItemStack(Items.EMERALD, 5));
                        NpcQuestManager.giveItem(c.player(), new ItemStack(ModItems.HERBAL_TEA.get(), 1));
                        c.npc().modifyReputation(c.player().getUUID(), 10);
                        c.level().playSound(null, c.npc().getX(), c.npc().getY(), c.npc().getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.9F, 1.1F);
                        return DialogueActionResult.message("«¡Magnífico! Toma estas 5 Esmeraldas y un Té de Hierbas. Ya somos casi amigos.»");
                     }
                     return DialogueActionResult.message("«Aún te faltan los 6 Panes, amigo. No tengo prisa.»");
                  })
                  .build()
            );
         }
         case 2 -> opts.add(
            DialogueOption.builder("silas_q2_accept", "Aceptar encargo 2: Limpiar afueras (5 monstruos)")
               .style(DialogueOption.STYLE_QUEST)
               .next("root")
               .action(c -> {
                  CompoundTag q = NpcQuestManager.getQuestData(c.player());
                  q.putInt(NpcQuestManager.KEY_SILAS_STAGE, 3);
                  q.putInt(NpcQuestManager.KEY_SILAS_KILLS, 0);
                  return DialogueActionResult.message("«Derrota a 5 monstruos o bandidos hostiles y vuelve conmigo.»");
               })
               .build()
         );
         case 3 -> {
            if (kills >= 5) {
               opts.add(
                  DialogueOption.builder("silas_q2_turnin", "Informar victoria (5/5)")
                     .style(DialogueOption.STYLE_QUEST)
                     .next("root")
                     .action(c -> {
                        NpcQuestManager.getQuestData(c.player()).putInt(NpcQuestManager.KEY_SILAS_STAGE, 4);
                        NpcQuestManager.giveItem(c.player(), new ItemStack(Items.EMERALD, 8));
                        NpcQuestManager.giveItem(c.player(), new ItemStack(Items.GOLDEN_APPLE, 3));
                        c.npc().modifyReputation(c.player().getUUID(), 12);
                        c.level().playSound(null, c.npc().getX(), c.npc().getY(), c.npc().getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 1.0F, 1.05F);
                        return DialogueActionResult.message("«Realmente tienes madera de campeón... Toma 8 Esmeraldas y 3 Manzanas Doradas. Solo queda un último favor.»");
                     })
                     .build()
               );
            }
         }
         case 4 -> opts.add(
            DialogueOption.builder("silas_q3_accept", "Aceptar encargo 3: El Encargo del Sendero (8 Oro)")
               .style(DialogueOption.STYLE_QUEST)
               .next("root")
               .action(c -> {
                  NpcQuestManager.getQuestData(c.player()).putInt(NpcQuestManager.KEY_SILAS_STAGE, 5);
                  return DialogueActionResult.message("«Tráeme 8 Lingotes de Oro. Es un precio pequeño comparado con el secreto que te aguarda.»");
               })
               .build()
         );
         case 5 -> {
            int gold = NpcQuestManager.countItem(ctx.player().getInventory(), Items.GOLD_INGOT);
            opts.add(
               DialogueOption.builder("silas_q3_turnin", "Entregar 8 Lingotes de Oro (" + gold + "/8)")
                  .style(DialogueOption.STYLE_QUEST)
                  .next("root")
                  .action(c -> {
                     if (NpcQuestManager.consumeItem(c.player().getInventory(), Items.GOLD_INGOT, 8)) {
                        NpcQuestManager.getQuestData(c.player()).putInt(NpcQuestManager.KEY_SILAS_STAGE, 6);
                        c.npc().modifyReputation(c.player().getUUID(), 12);
                        c.level().playSound(null, c.npc().getX(), c.npc().getY(), c.npc().getZ(), SoundEvents.AMBIENT_CAVE.value(), SoundSource.HOSTILE, 0.9F, 0.85F);
                        return DialogueActionResult.message("«Je... Qué fácil fue ganarme tu confianza. Reclama mi regalo final cuando quieras.»");
                     }
                     return DialogueActionResult.message("«Aún no tienes los 8 Lingotes de Oro.»");
                  })
                  .build()
            );
         }
         case 6 -> opts.add(
            DialogueOption.builder("silas_q4_betray", "Acercarse a recibir el «regalo» de Silas")
               .style(DialogueOption.STYLE_DANGER)
               .action(c -> {
                  NpcQuestManager.getQuestData(c.player()).putInt(NpcQuestManager.KEY_SILAS_STAGE, 7);
                  if (c.npc() instanceof HabitantEntity silas) {
                     RaceCinematicManager.startSilasBetrayalCinematic(c.player(), silas);
                  }
                  return DialogueActionResult.closeSilent();
               })
               .build()
         );
         default -> {
         }
      }
   }
}
