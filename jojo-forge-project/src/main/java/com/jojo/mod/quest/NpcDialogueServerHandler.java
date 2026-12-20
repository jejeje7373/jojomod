package com.jojo.mod.quest;

import com.jojo.mod.cinematic.RaceCinematicManager;
import com.jojo.mod.dialogue.DialogueSessionManager;
import com.jojo.mod.mob.FukoEntity;
import com.jojo.mod.mob.FukoSupport;
import com.jojo.mod.mob.GyroZeppeliEntity;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.HabitantRole;
import com.jojo.mod.mob.StandMobSupport;
import com.jojo.mod.mob.YefriEntity;
import com.jojo.mod.mob.YefriSupport;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.network.S2COpenNpcDialoguePacket;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.spin.SpinData;
import com.jojo.mod.spin.SpinManager;
import com.jojo.mod.stand.StandManager;
import java.util.ArrayList;
import java.util.List;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class NpcDialogueServerHandler {
   private NpcDialogueServerHandler() {
   }

   // =========================================================================
   // ROUTER DE OPCIONES C2S
   // =========================================================================

   public static void handleChoice(ServerPlayer player, int entityId, String optionId) {
      if (player == null || optionId == null) {
         return;
      }
      Entity entity = player.serverLevel().getEntity(entityId);
      if (entity == null || !entity.isAlive() || entity.distanceToSqr(player) > 100.0) {
         ModNetwork.sendOpenNpcDialogue(player, S2COpenNpcDialoguePacket.close());
         return;
      }

      if (entity instanceof HabitantEntity hab) {
         if (hab.isSecretEnemy()) {
            handleSilasChoice(player, hab, optionId);
         } else {
            handleHabitantChoice(player, hab, optionId);
         }
      } else if (entity instanceof GyroZeppeliEntity gyro) {
         handleGyroChoice(player, gyro, optionId);
      } else if (entity instanceof FukoEntity fuko) {
         handleFukoChoice(player, fuko, optionId);
      } else if (entity instanceof YefriEntity yefri) {
         handleYefriChoice(player, yefri, optionId);
      }
   }

   // =========================================================================
   // HABITANTES NORMALES
   // =========================================================================

   public static void openHabitantDialogue(ServerPlayer player, HabitantEntity hab) {
      DialogueSessionManager.openDialogue(player, hab);
   }

   private static String buildHabitantGreeting(ServerPlayer player, HabitantEntity hab) {
      long dayTime = player.serverLevel().getDayTime() % 24000L;
      boolean night = dayTime >= 12500L && dayTime <= 23500L;
      if (night && hab.getRole() == HabitantRole.GUARD) {
         return "«Mantengo la guardia junto a las farolas. Hay atacantes rondando los caminos de la Steel Ball Run.»";
      }
      if (com.jojo.mod.entity.ai.sensor.NpcEnvironmentSensor.hasVisibleRain(player.serverLevel(), hab.blockPosition())) {
         return "«Con esta lluvia el camino se vuelve traicionero para los caballos. Ten cuidado al galopar.»";
      }
      return switch (hab.getRole()) {
         case RANCHER -> "«¡Bienvenido, viajero! Cuidamos los pastos y corrales para que los jinetes descansen bien.»";
         case BLACKSMITH -> "«Forjo herraduras y refuerzos desde el alba. Un caballo bien herrado gana etapas.»";
         case GUARD -> "«Todo en orden por estas calles, aunque no le quito el ojo de encima a los forasteros.»";
         case MERCHANT -> "«Tengo provisiones frescas de la frontera. Si necesitas pan o manzanas para la ruta, dime.»";
         case INNKEEPER -> "«La posada tiene camas calientes. Si vienes de la carrera, descansa antes de seguir.»";
         case MUSICIAN -> "«Una buena melodía levanta el ánimo de cualquiera antes de cruzar el desierto.»";
         case HERBALIST -> "«Preparo infusiones y cataplasmas con hierbas del valle. Nadie sigue herido bajo mi techo.»";
         default -> "«¡Qué espectáculo ver pasar la Steel Ball Run por nuestra aldea! ¿En qué puedo ayudarte?»";
      };
   }

   private static void openHabitantDialogueWithText(ServerPlayer player, HabitantEntity hab, String body) {
      List<S2COpenNpcDialoguePacket.Option> opts = new ArrayList<>();
      opts.add(new S2COpenNpcDialoguePacket.Option("hab_rumor", "Preguntar por la aldea y la carrera", S2COpenNpcDialoguePacket.STYLE_NORMAL));
      opts.add(new S2COpenNpcDialoguePacket.Option("hab_corpse_clue", "Preguntar sobre el Cadáver Santo", S2COpenNpcDialoguePacket.STYLE_QUEST));
      opts.add(new S2COpenNpcDialoguePacket.Option("hab_silas", "¿Conoces a Silas?", S2COpenNpcDialoguePacket.STYLE_NORMAL));

      boolean playerHasStand = StandManager.getStandType(player).isPresent() || StandMobSupport.hasJCraftStand(player);
      if (hab.hasStand() && playerHasStand) {
         opts.add(new S2COpenNpcDialoguePacket.Option("hab_stand", "Hablar sobre vuestros Stands", S2COpenNpcDialoguePacket.STYLE_QUEST));
      }

      if (hab.getRole() == HabitantRole.MERCHANT) {
         opts.add(new S2COpenNpcDialoguePacket.Option("hab_buy_bread", "Comprar 4 Panes (2 Esmeraldas)", S2COpenNpcDialoguePacket.STYLE_QUEST));
      } else if (hab.getRole() == HabitantRole.HERBALIST) {
         opts.add(new S2COpenNpcDialoguePacket.Option("hab_heal", "Curar heridas (1 Esmeralda)", S2COpenNpcDialoguePacket.STYLE_QUEST));
      } else if (hab.getRole() == HabitantRole.MUSICIAN) {
         opts.add(new S2COpenNpcDialoguePacket.Option("hab_music", "Escuchar canción motivadora (Velocidad)", S2COpenNpcDialoguePacket.STYLE_QUEST));
      }

      opts.add(new S2COpenNpcDialoguePacket.Option("close", "Despedirse", S2COpenNpcDialoguePacket.STYLE_CLOSE));

      String badge = hab.hasStand() && playerHasStand ? "Usuario de Stand" : hab.getRole().displayTitle();
      int badgeColor = hab.hasStand() && playerHasStand ? 0xFFE5B84B : 0xFF8FB8D8;

      ModNetwork.sendOpenNpcDialogue(
         player,
         new S2COpenNpcDialoguePacket(
            hab.getId(),
            hab.getDialogueHeaderName(),
            hab.getRole().displayTitle(),
            badge,
            badgeColor,
            body,
            opts
         )
      );
   }

   private static void handleHabitantChoice(ServerPlayer player, HabitantEntity hab, String optionId) {
      switch (optionId) {
         case "hab_rumor" -> openHabitantDialogueWithText(
            player,
            hab,
            "«Esta etapa pasa directo por nuestro bulevar. Si descansas en una de nuestras camas, recuperarás fuerzas antes de partir hacia el Campamento Wild West y la Palma del Diablo.»"
         );
         case "hab_corpse_clue" -> openHabitantDialogueWithText(
            player,
            hab,
            SbrCorpseMysteryManager.handleHabitantClue(player)
         );
         case "hab_silas" -> {
            int stage = NpcQuestManager.getQuestData(player).getInt(NpcQuestManager.KEY_SILAS_STAGE);
            String text = stage >= 7
               ? "«¡No puedo creer que Silas nos engañara todo este tiempo! Gracias por detenerlo.»"
               : "«Silas llegó hace unas semanas diciendo ser un simple viajero. Es muy educado, pero a veces se queda mirando la entrada con una sonrisa fría...»";
            openHabitantDialogueWithText(player, hab, text);
         }
         case "hab_stand" -> openHabitantDialogueWithText(
            player,
            hab,
            "«Mantén la voz baja... sí, yo también desperté un Stand hace tiempo. No busco problemas, solo protejo a mis vecinos si aparecen monstruos o cazadores de la SBR.»"
         );
         case "hab_buy_bread" -> {
            if (NpcQuestManager.consumeItem(player.getInventory(), Items.EMERALD, 2)) {
               NpcQuestManager.giveItem(player, new ItemStack(Items.BREAD, 4));
               player.serverLevel().playSound(null, hab.getX(), hab.getY(), hab.getZ(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.0F);
               openHabitantDialogueWithText(player, hab, "«¡Trato hecho! Aquí tienes 4 panes recién horneados para el viaje.»");
            } else {
               openHabitantDialogueWithText(player, hab, "«Necesitas 2 Esmeraldas para llevarte los 4 panes, amigo.»");
            }
         }
         case "hab_heal" -> {
            if (NpcQuestManager.consumeItem(player.getInventory(), Items.EMERALD, 1)) {
               player.heal(10.0F);
               player.getFoodData().eat(6, 0.5F);
               player.serverLevel().sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.2, player.getZ(), 8, 0.35, 0.4, 0.35, 0.02);
               openHabitantDialogueWithText(player, hab, "«Listo, estas hierbas restaurarán tus fuerzas. Cuídate ahí fuera.»");
            } else {
               openHabitantDialogueWithText(player, hab, "«Tráeme 1 Esmeralda para cubrir los ungüentos y te curaré enseguida.»");
            }
         }
         case "hab_music" -> {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 1200, 0));
            player.serverLevel().playSound(null, hab.getX(), hab.getY(), hab.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.NEUTRAL, 1.2F, 1.15F);
            player.serverLevel().sendParticles(ParticleTypes.NOTE, hab.getX(), hab.getY() + 2.0, hab.getZ(), 6, 0.4, 0.3, 0.4, 0.05);
            openHabitantDialogueWithText(player, hab, "«¡Que este ritmo acompañe tu galope por toda la etapa!»");
         }
         default -> ModNetwork.sendOpenNpcDialogue(player, S2COpenNpcDialoguePacket.close());
      }
   }

   // =========================================================================
   // SILAS VANCE — ENEMIGO SECRETO (4 QUESTS DE CONFIANZA -> TRAICION)
   // =========================================================================

   private static void openSilasDialogue(ServerPlayer player, HabitantEntity silas, String customBody) {
      openSilasDialogue(player, silas, customBody, false);
   }

   private static void openSilasDialogue(ServerPlayer player, HabitantEntity silas, String customBody, boolean personalityChatMode) {
      CompoundTag q = NpcQuestManager.getQuestData(player);
      int stage = q.getInt(NpcQuestManager.KEY_SILAS_STAGE);
      int kills = q.getInt(NpcQuestManager.KEY_SILAS_KILLS);
      int joy = stage < 7 ? CompanionAffinityManager.getScore(player, CompanionAffinityManager.Companion.SILAS) : -1;
      String joyLabel = joy >= 0 ? CompanionAffinityManager.moodLabel(joy) : "";

      String body = customBody;
      List<S2COpenNpcDialoguePacket.Option> opts = new ArrayList<>();
      String badge;
      int badgeColor;

      if (personalityChatMode && stage < 7) {
         badge = "Conversación";
         badgeColor = CompanionAffinityManager.moodColor(joy);
         CompanionAffinityManager.ChatTopic topic = CompanionAffinityManager.topicsFor(CompanionAffinityManager.Companion.SILAS)
            [CompanionAffinityManager.getTopicIndex(player, CompanionAffinityManager.Companion.SILAS)];
         if (body == null) {
            body = topic.prompt();
         }
         CompanionAffinityManager.buildPersonalityDialogueOptions(player, CompanionAffinityManager.Companion.SILAS, opts);
         opts.add(new S2COpenNpcDialoguePacket.Option("silas_back", "Volver al menú", S2COpenNpcDialoguePacket.STYLE_NORMAL));
         ModNetwork.sendOpenNpcDialogue(
            player,
            new S2COpenNpcDialoguePacket(silas.getId(), "Silas Vance", "Habitante Misterioso", badge, badgeColor, body, opts, joy, joyLabel)
         );
         return;
      }

      switch (stage) {
         case 0 -> {
            badge = "Confianza: 0%";
            badgeColor = 0xFFD4A44C;
            if (body == null) {
               body = "«Ah, tú eres el corredor que vi entrar al pueblo... Qué gran porte. Me llamo Silas. Me gustaría ayudarte en esta peligrosa carrera, pero primero necesito asegurarme de que podemos ayudarnos mutuamente.»";
            }
            opts.add(new S2COpenNpcDialoguePacket.Option("silas_q1_accept", "Aceptar encargo 1: Suministros (6 Panes)", S2COpenNpcDialoguePacket.STYLE_QUEST));
         }
         case 1 -> {
            badge = "Confianza: 15%";
            badgeColor = 0xFFD4A44C;
            int bread = NpcQuestManager.countItem(player.getInventory(), Items.BREAD);
            if (body == null) {
               body = "«¿Conseguiste los 6 panes para el puesto de descanso? (" + bread + "/6). Así podré ganarme el aprecio de toda la aldea.»";
            }
            opts.add(new S2COpenNpcDialoguePacket.Option("silas_q1_turnin", "Entregar 6 Panes (" + bread + "/6)", S2COpenNpcDialoguePacket.STYLE_QUEST));
         }
         case 2 -> {
            badge = "Confianza: 33%";
            badgeColor = 0xFF88D47E;
            if (body == null) {
               body = "«Excelente trabajo con los suministros. Ya empiezo a considerarte un aliado valioso. Pero por la noche merodean monstruos cerca del camino... ¿Podrías despejar la zona?»";
            }
            opts.add(new S2COpenNpcDialoguePacket.Option("silas_q2_accept", "Aceptar encargo 2: Limpiar afueras (5 monstruos)", S2COpenNpcDialoguePacket.STYLE_QUEST));
         }
         case 3 -> {
            badge = "Confianza: 50%";
            badgeColor = 0xFF88D47E;
            if (body == null) {
               body = "«¿Cómo va la patrulla? Llevas " + kills + "/5 enemigos derrotados. Cuando termines, sabré que eres alguien digno de mi secreto.»";
            }
            if (kills >= 5) {
               opts.add(new S2COpenNpcDialoguePacket.Option("silas_q2_turnin", "Informar victoria (5/5)", S2COpenNpcDialoguePacket.STYLE_QUEST));
            }
         }
         case 4 -> {
            badge = "Confianza: 66%";
            badgeColor = 0xFF64C8E8;
            if (body == null) {
               body = "«Impresionante... Me alegra haber encontrado a alguien tan capaz. Tengo un último trato comercial antes de entregarte un artefacto muy especial para la carrera: necesito 8 Lingotes de Oro.»";
            }
            opts.add(new S2COpenNpcDialoguePacket.Option("silas_q3_accept", "Aceptar encargo 3: El Encargo del Sendero (8 Oro)", S2COpenNpcDialoguePacket.STYLE_QUEST));
         }
         case 5 -> {
            badge = "Confianza: 85%";
            badgeColor = 0xFF64C8E8;
            int gold = NpcQuestManager.countItem(player.getInventory(), Items.GOLD_INGOT);
            if (body == null) {
               body = "«¿Trajiste los 8 Lingotes de Oro? (" + gold + "/8). Con eso sellaremos nuestra alianza definitiva.»";
            }
            opts.add(new S2COpenNpcDialoguePacket.Option("silas_q3_turnin", "Entregar 8 Lingotes de Oro (" + gold + "/8)", S2COpenNpcDialoguePacket.STYLE_QUEST));
         }
         case 6 -> {
            badge = "Confianza: 100%";
            badgeColor = 0xFFE5534B;
            if (body == null) {
               body = "«Heh... Por fin confías plenamente en mí, ¿verdad? Acércate un poco más... tengo un regalo muy especial guardado solo para corredores ingenuos como tú.»";
            }
            opts.add(new S2COpenNpcDialoguePacket.Option("silas_q4_betray", "Acercarse a recibir el «regalo» de Silas", S2COpenNpcDialoguePacket.STYLE_DANGER));
         }
         default -> {
            badge = "Misión Finalizada";
            badgeColor = 0xFF999999;
            if (body == null) {
               body = "«...»";
            }
         }
      }

      if (stage < 7) {
         CompanionAffinityManager.appendCheckpointQuestOption(player, CompanionAffinityManager.Companion.SILAS, opts);
         SbrCorpseMysteryManager.appendCorpseQuestOption(player, opts);
         opts.add(new S2COpenNpcDialoguePacket.Option("silas_personality_chat", "Conversar y elegir respuesta (Alegría)", S2COpenNpcDialoguePacket.STYLE_NORMAL));
         opts.add(new S2COpenNpcDialoguePacket.Option(
            "silas_toggle_follow",
            silas.companionFollowing && player.getUUID().equals(silas.companionOwnerUuid) ? "Orden: Esperar aquí" : "Orden: Acompañarme en la carrera",
            S2COpenNpcDialoguePacket.STYLE_NORMAL
         ));
      } else {
         opts.add(new S2COpenNpcDialoguePacket.Option("silas_chat", "Conversar sobre la Steel Ball Run", S2COpenNpcDialoguePacket.STYLE_NORMAL));
      }
      opts.add(new S2COpenNpcDialoguePacket.Option("close", "Alejarse", S2COpenNpcDialoguePacket.STYLE_CLOSE));

      ModNetwork.sendOpenNpcDialogue(
         player,
         new S2COpenNpcDialoguePacket(
            silas.getId(),
            "Silas Vance",
            "Habitante Misterioso",
            badge,
            badgeColor,
            body,
            opts,
            joy,
            joyLabel
         )
      );
   }

   private static void handleSilasChoice(ServerPlayer player, HabitantEntity silas, String optionId) {
      CompoundTag q = NpcQuestManager.getQuestData(player);
      int stage = q.getInt(NpcQuestManager.KEY_SILAS_STAGE);
      switch (optionId) {
         case "silas_q1_accept" -> {
            if (stage == 0) {
               q.putInt(NpcQuestManager.KEY_SILAS_STAGE, 1);
               openSilasDialogue(player, silas, "«Perfecto. Tráeme 6 Panes para ayudar a los vecinos y recordaré tu generosidad.»");
            }
         }
         case "silas_q1_turnin" -> {
            if (stage == 1 && NpcQuestManager.consumeItem(player.getInventory(), Items.BREAD, 6)) {
               q.putInt(NpcQuestManager.KEY_SILAS_STAGE, 2);
               NpcQuestManager.giveItem(player, new ItemStack(Items.EMERALD, 5));
               NpcQuestManager.giveItem(player, new ItemStack(ModItems.HERBAL_TEA.get(), 1));
               player.serverLevel().playSound(null, silas.getX(), silas.getY(), silas.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.9F, 1.1F);
               openSilasDialogue(player, silas, "«¡Magnífico! Toma estas 5 Esmeraldas y un Té de Hierbas. Ya somos casi amigos. Habla conmigo cuando quieras el siguiente favor.»");
            } else {
               openSilasDialogue(player, silas, "«Aún te faltan los 6 Panes, amigo. No tengo prisa.»");
            }
         }
         case "silas_q2_accept" -> {
            if (stage == 2) {
               q.putInt(NpcQuestManager.KEY_SILAS_STAGE, 3);
               q.putInt(NpcQuestManager.KEY_SILAS_KILLS, 0);
               openSilasDialogue(player, silas, "«Derrota a 5 monstruos o bandidos hostiles y vuelve conmigo. Así todos en la aldea sabrán de lo que eres capaz.»");
            }
         }
         case "silas_q2_turnin" -> {
            if (stage == 3 && q.getInt(NpcQuestManager.KEY_SILAS_KILLS) >= 5) {
               q.putInt(NpcQuestManager.KEY_SILAS_STAGE, 4);
               NpcQuestManager.giveItem(player, new ItemStack(Items.EMERALD, 8));
               NpcQuestManager.giveItem(player, new ItemStack(Items.GOLDEN_APPLE, 3));
               player.serverLevel().playSound(null, silas.getX(), silas.getY(), silas.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 1.0F, 1.05F);
               openSilasDialogue(player, silas, "«Realmente tienes madera de campeón... Aquí tienes 8 Esmeraldas y 3 Manzanas Doradas. Solo queda un último favor antes de mostrarte quién soy de verdad.»");
            }
         }
         case "silas_q3_accept" -> {
            if (stage == 4) {
               q.putInt(NpcQuestManager.KEY_SILAS_STAGE, 5);
               openSilasDialogue(player, silas, "«Tráeme 8 Lingotes de Oro. Es un precio pequeño comparado con el secreto que te aguarda.»");
            }
         }
         case "silas_q3_turnin" -> {
            if (stage == 5 && NpcQuestManager.consumeItem(player.getInventory(), Items.GOLD_INGOT, 8)) {
               q.putInt(NpcQuestManager.KEY_SILAS_STAGE, 6);
               player.serverLevel().playSound(null, silas.getX(), silas.getY(), silas.getZ(), SoundEvents.AMBIENT_CAVE.value(), SoundSource.HOSTILE, 0.9F, 0.85F);
               openSilasDialogue(player, silas, "«Je... Qué fácil fue ganarme tu confianza. Vuelve a hablar conmigo ahora mismo si quieres reclamar mi regalo final.»");
            } else {
               openSilasDialogue(player, silas, "«Aún no tienes los 8 Lingotes de Oro.»");
            }
         }
         case "silas_q4_betray" -> {
            q.putInt(NpcQuestManager.KEY_SILAS_STAGE, 7);
            ModNetwork.sendOpenNpcDialogue(player, S2COpenNpcDialoguePacket.close());
            RaceCinematicManager.startSilasBetrayalCinematic(player, silas);
         }
         case "silas_personality_chat" -> openSilasDialogue(player, silas, null, true);
         case "silas_ans_0", "silas_ans_1", "silas_ans_2" -> {
            int ans = optionId.endsWith("0") ? 0 : (optionId.endsWith("1") ? 1 : 2);
            openSilasDialogue(player, silas, CompanionAffinityManager.handlePersonalityAnswer(player, CompanionAffinityManager.Companion.SILAS, silas, ans));
         }
         case "silas_back" -> openSilasDialogue(player, silas, null, false);
         case "silas_cpq" -> openSilasDialogue(player, silas, CompanionAffinityManager.handleCheckpointQuestChoice(player, CompanionAffinityManager.Companion.SILAS, silas));
         case "corpse_quest" -> openSilasDialogue(player, silas, SbrCorpseMysteryManager.handleCorpseQuestChoice(player));
         case "silas_toggle_follow" -> {
            silas.companionOwnerUuid = player.getUUID();
            silas.companionFollowing = !silas.companionFollowing;
            openSilasDialogue(
               player,
               silas,
               silas.companionFollowing
                  ? "«De acuerdo, cabalgaré a tu lado por los puntos de control... será interesante observar qué descubrimos.»"
                  : "«Esperaré aquí analizando los movimientos de los demás corredores.»"
            );
         }
         case "silas_chat" -> openSilasDialogue(
            player,
            silas,
            stage < 6
               ? "«Todos en esta aldea aplauden a los corredores... pero nadie sobrevive al trayecto si baja la guardia ante una cara amable.»"
               : "«¿De verdad creíste que un asesino enviado a cazar corredores se conformaría con vivir aquí?»"
         );
         default -> ModNetwork.sendOpenNpcDialogue(player, S2COpenNpcDialoguePacket.close());
      }
   }

   // =========================================================================
   // GYRO ZEPPELI (CINEMATICA AL CONOCERLO + 2 QUESTS + INTERACCIONES)
   // =========================================================================

   public static void openGyroDialogue(ServerPlayer player, GyroZeppeliEntity gyro) {
      if (!RaceCinematicManager.isSceneCompleted(player.serverLevel(), player, RaceCinematicManager.SceneType.GYRO_MEET)) {
         RaceCinematicManager.startGyroMeetCinematic(player, gyro);
         return;
      }
      openGyroMenu(player, gyro, null);
   }

   private static void openGyroMenu(ServerPlayer player, GyroZeppeliEntity gyro, String customBody) {
      CompoundTag sbr = NpcQuestManager.getSbrData(player);
      CompoundTag q = NpcQuestManager.getQuestData(player);
      boolean q1Started = sbr.getBoolean("gyro_quest_started");
      int q1Hits = sbr.getInt("gyro_bow_hits");
      boolean q1Done = NpcQuestManager.hasGyroQ1Done(player);
      int q2State = q.getInt(NpcQuestManager.KEY_GYRO_Q2_STATE);
      int q2Prog = q.getInt(NpcQuestManager.KEY_GYRO_Q2_PROGRESS);

      String body = customBody;
      List<S2COpenNpcDialoguePacket.Option> opts = new ArrayList<>();
      String badge;
      int badgeColor;

      if (!q1Done) {
         badge = q1Started ? "Prueba 1: " + q1Hits + "/10" : "Misión 1 Disponible";
         badgeColor = 0xFF7AD96E;
         if (!q1Started) {
            if (body == null) {
               body = "«¡Nyo-ho! ¿Quieres aprender el Spin de la familia Zeppeli y despertar a Tusk? Primero demuéstrame tu puntería con el arco.»";
            }
            opts.add(new S2COpenNpcDialoguePacket.Option("gyro_q1_accept", "Aceptar Misión 1: Prueba de Puntería (10 flechas)", S2COpenNpcDialoguePacket.STYLE_QUEST));
         } else if (q1Hits < 10) {
            if (body == null) {
               body = "«Aún no terminas mi prueba. Llevas " + q1Hits + "/10 mobs acertados con arco y flecha.»";
            }
         } else {
            if (body == null) {
               body = "«¡Nyo-ho-ho! Excelente puntería, alcanzaste los 10 impactos. ¿Listo para recibir mi Gyro's Lesson Note?»";
            }
            opts.add(new S2COpenNpcDialoguePacket.Option("gyro_q1_turnin", "Recibir Gyro's Lesson Note", S2COpenNpcDialoguePacket.STYLE_QUEST));
         }
      } else if (q2State < 2) {
         badge = q2State == 0 ? "Misión 2 Disponible" : "Rotación: " + q2Prog + "/5";
         badgeColor = 0xFFE5B84B;
         if (q2State == 0) {
            if (body == null) {
               body = "«Ya tienes mis apuntes, pero el verdadero Spin se aprende en combate real. ¡Acierta 5 golpes con la Steel Ball o derrota 5 enemigos!»";
            }
            opts.add(new S2COpenNpcDialoguePacket.Option("gyro_q2_accept", "Aceptar Misión 2: Dominio de la Rotación (5)", S2COpenNpcDialoguePacket.STYLE_QUEST));
         } else if (q2Prog < 5) {
            if (body == null) {
               body = "«Sigue practicando la rotación áurea: llevas " + q2Prog + "/5 golpes con Steel Ball o enemigos derrotados.»";
            }
         } else {
            if (body == null) {
               body = "«¡Bellísimo! Dominaste el giro perfecto. Reclama tu recompensa, socio.»";
            }
            opts.add(new S2COpenNpcDialoguePacket.Option("gyro_q2_turnin", "Completar Misión 2 (Recompensa)", S2COpenNpcDialoguePacket.STYLE_QUEST));
         }
      } else {
         badge = "Maestro del Spin";
         badgeColor = 0xFF7AD96E;
         if (body == null) {
            body = "«¡Nyo-ho! Sigue las lecciones de mi nota junto a tu caballo para dominar la Rotación Áurea Infinita.»";
         }
      }

      if (q1Done && (!SpinData.isSpinUser(player) || NpcQuestManager.countItem(player.getInventory(), ModItems.SPIN_LESSON_NOTE.get()) == 0)) {
         opts.add(new S2COpenNpcDialoguePacket.Option("gyro_reclaim_note", "Recuperar Gyro's Lesson Note", S2COpenNpcDialoguePacket.STYLE_NORMAL));
      }
      SbrCorpseMysteryManager.appendCorpseQuestOption(player, opts);
      opts.add(new S2COpenNpcDialoguePacket.Option("gyro_pizza", "Cantar «Pizza Mozzarella» (Impulso Spin)", S2COpenNpcDialoguePacket.STYLE_NORMAL));
      opts.add(new S2COpenNpcDialoguePacket.Option("gyro_tips", "Consejos sobre el Spin y la Palma del Diablo", S2COpenNpcDialoguePacket.STYLE_NORMAL));
      opts.add(new S2COpenNpcDialoguePacket.Option("close", "Volver a la carrera", S2COpenNpcDialoguePacket.STYLE_CLOSE));

      ModNetwork.sendOpenNpcDialogue(
         player,
         new S2COpenNpcDialoguePacket(gyro.getId(), "Gyro Zeppeli", "Maestro del Spin", badge, badgeColor, body, opts)
      );
   }

   private static void handleGyroChoice(ServerPlayer player, GyroZeppeliEntity gyro, String optionId) {
      CompoundTag sbr = NpcQuestManager.getSbrData(player);
      CompoundTag q = NpcQuestManager.getQuestData(player);
      switch (optionId) {
         case "gyro_q1_accept" -> {
            sbr.putBoolean("gyro_quest_started", true);
            sbr.putInt("gyro_bow_hits", 0);
            player.serverLevel().playSound(null, gyro.getX(), gyro.getY(), gyro.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 1.0F, 1.0F);
            openGyroMenu(player, gyro, "«Dispara con un arco y flecha a 10 mobs y vuelve a verme. ¡Que tu pulso no tiemble!»");
         }
         case "gyro_q1_turnin" -> {
            if (sbr.getInt("gyro_bow_hits") >= 10) {
               sbr.putBoolean("gyro_note_given", true);
               NpcQuestManager.giveItem(player, new ItemStack(ModItems.SPIN_LESSON_NOTE.get()));
               player.serverLevel().playSound(null, gyro.getX(), gyro.getY(), gyro.getZ(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0F, 1.0F);
               openGyroMenu(player, gyro, "«¡Aquí tienes mi Gyro's Lesson Note! Ábrela para aprender el Spin, recibir tu caballo compañero y despertar a Tusk.»");
            }
         }
         case "gyro_q2_accept" -> {
            q.putInt(NpcQuestManager.KEY_GYRO_Q2_STATE, 1);
            q.putInt(NpcQuestManager.KEY_GYRO_Q2_PROGRESS, 0);
            openGyroMenu(player, gyro, "«¡Acierta 5 lanzamientos de Steel Ball a enemigos o derrota 5 monstruos y regresa!»");
         }
         case "gyro_q2_turnin" -> {
            if (q.getInt(NpcQuestManager.KEY_GYRO_Q2_STATE) == 1 && q.getInt(NpcQuestManager.KEY_GYRO_Q2_PROGRESS) >= 5) {
               q.putInt(NpcQuestManager.KEY_GYRO_Q2_STATE, 2);
               NpcQuestManager.giveItem(player, new ItemStack(ModItems.STEEL_BALL.get()));
               NpcQuestManager.giveItem(player, new ItemStack(Items.EMERALD, 10));
               NpcQuestManager.giveItem(player, new ItemStack(ModItems.HERBAL_TEA.get(), 2));
               player.serverLevel().playSound(null, gyro.getX(), gyro.getY(), gyro.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.1F);
               openGyroMenu(player, gyro, "«¡Nyo-ho-ho! Toma otra Steel Ball, 10 Esmeraldas y 2 Tés de Hierbas. Recuerda: en el desierto yace la Palma del Diablo con reliquias del Cadáver Santo.»");
            }
         }
         case "gyro_reclaim_note" -> {
            NpcQuestManager.giveItem(player, new ItemStack(ModItems.SPIN_LESSON_NOTE.get()));
            if (SpinData.hasStartedBook(player) || SpinData.isSpinUser(player)) {
               SpinManager.ensureCompanionHorse(player);
            }
            openGyroMenu(player, gyro, "«Aquí tienes otra copia de mis apuntes. ¡No la pierdas esta vez!»");
         }
         case "gyro_pizza" -> {
            long now = player.serverLevel().getGameTime();
            long until = q.getLong(NpcQuestManager.KEY_GYRO_BUFF_CD);
            if (now < until) {
               openGyroMenu(player, gyro, "«¡Pizza Mozzarella, rella rella rella~! Descansa un poco antes de entrenar de nuevo.»");
            } else {
               q.putLong(NpcQuestManager.KEY_GYRO_BUFF_CD, now + 6000L);
               player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 2400, 0));
               player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 2400, 0));
               player.serverLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER, gyro.getX(), gyro.getY() + 1.5, gyro.getZ(), 10, 0.4, 0.5, 0.4, 0.02);
               openGyroMenu(player, gyro, "«¡Pizza Mozzarella, rella rella~! Eso seguro será un éxito en Europa. ¡Siente el ritmo del Spin!»");
            }
         }
         case "corpse_quest" -> openGyroMenu(player, gyro, SbrCorpseMysteryManager.handleCorpseQuestChoice(player));
         case "gyro_tips" -> openGyroMenu(
            player,
            gyro,
            "«Lección 1: gira la Steel Ball hasta que el anillo dorado sea estable. Lección 2: controla los músculos del caballo con C. Lección 4: busca la proporción áurea en girasoles y caracolas Nautilus.»"
         );
         default -> ModNetwork.sendOpenNpcDialogue(player, S2COpenNpcDialoguePacket.close());
      }
   }

   // =========================================================================
   // FUKO (2 QUESTS + CURACION + SEGUIR/ESPERAR)
   // =========================================================================

   public static void openFukoDialogue(ServerPlayer player, FukoEntity fuko) {
      DialogueSessionManager.openDialogue(player, fuko);
   }

   private static void openFukoMenu(ServerPlayer player, FukoEntity fuko, String customBody) {
      openFukoMenu(player, fuko, customBody, false);
   }

   private static void openFukoMenu(ServerPlayer player, FukoEntity fuko, String customBody, boolean personalityChatMode) {
      CompoundTag q = NpcQuestManager.getQuestData(player);
      int q1 = q.getInt(NpcQuestManager.KEY_FUKO_Q1_STATE);
      int q2 = q.getInt(NpcQuestManager.KEY_FUKO_Q2_STATE);
      int q2Kills = q.getInt(NpcQuestManager.KEY_FUKO_Q2_KILLS);
      boolean isAlly = player.getUUID().equals(fuko.allyUuid);
      int joy = CompanionAffinityManager.getScore(player, CompanionAffinityManager.Companion.FUKO);
      String joyLabel = CompanionAffinityManager.moodLabel(joy);

      List<S2COpenNpcDialoguePacket.Option> opts = new ArrayList<>();
      String body = customBody;
      String badge;
      int badgeColor;

      if (personalityChatMode) {
         badge = "Conversación";
         badgeColor = CompanionAffinityManager.moodColor(joy);
         CompanionAffinityManager.ChatTopic topic = CompanionAffinityManager.topicsFor(CompanionAffinityManager.Companion.FUKO)
            [CompanionAffinityManager.getTopicIndex(player, CompanionAffinityManager.Companion.FUKO)];
         if (body == null) {
            body = topic.prompt();
         }
         CompanionAffinityManager.buildPersonalityDialogueOptions(player, CompanionAffinityManager.Companion.FUKO, opts);
         opts.add(new S2COpenNpcDialoguePacket.Option("fuko_back", "Volver al menú", S2COpenNpcDialoguePacket.STYLE_NORMAL));
         ModNetwork.sendOpenNpcDialogue(
            player,
            new S2COpenNpcDialoguePacket(fuko.getId(), "Fuko", "Usuaria de Gold Experience", badge, badgeColor, body, opts, joy, joyLabel)
         );
         return;
      }

      if (q1 < 2) {
         badge = q1 == 0 ? "Misión 1 Disponible" : "Semillas de Vida";
         badgeColor = 0xFFE5829D;
         if (q1 == 0) {
            if (body == null) {
               body = "«¡Hola! Soy Fuko y mi Stand es Gold Experience. Si me ayudas a reunir flores rojas y polvo de hueso para hacer florecer la aldea, me uniré a ti en tu viaje.»";
            }
            opts.add(new S2COpenNpcDialoguePacket.Option("fuko_q1_accept", "Aceptar Misión 1: Semillas de Vida (5 Flores Rojas + 4 Polvo Hueso)", S2COpenNpcDialoguePacket.STYLE_QUEST));
         } else {
            int flowers = NpcQuestManager.countRedFlowers(player.getInventory());
            int bone = NpcQuestManager.countItem(player.getInventory(), Items.BONE_MEAL);
            if (body == null) {
               body = "«¿Conseguiste las 5 Flores Rojas (" + flowers + "/5) y los 4 de Polvo de Hueso (" + bone + "/4)?»";
            }
            opts.add(new S2COpenNpcDialoguePacket.Option("fuko_q1_turnin", "Entregar flores y polvo de hueso", S2COpenNpcDialoguePacket.STYLE_QUEST));
         }
      } else if (q2 < 2) {
         badge = q2 == 0 ? "Misión 2 Disponible" : "Proteger Vida: " + q2Kills + "/6";
         badgeColor = 0xFF7AD96E;
         if (q2 == 0) {
            if (body == null) {
               body = "«¡Gracias por ser tan amable! Si derrotamos juntos a 6 enemigos peligrosos, mi Gold Experience podrá canalizar curación avanzada para ti.»";
            }
            opts.add(new S2COpenNpcDialoguePacket.Option("fuko_q2_accept", "Aceptar Misión 2: Proteger la Vida (6 enemigos)", S2COpenNpcDialoguePacket.STYLE_QUEST));
         } else if (q2Kills < 6) {
            if (body == null) {
               body = "«Sigue protegiendo la vida del camino: llevas " + q2Kills + "/6 enemigos derrotados.»";
            }
         } else {
            if (body == null) {
               body = "«¡Lo lograste! Mi Gold Experience ahora brilla con mucha más energía vital.»";
            }
            opts.add(new S2COpenNpcDialoguePacket.Option("fuko_q2_turnin", "Completar Misión 2 (Mejora Gold Experience)", S2COpenNpcDialoguePacket.STYLE_QUEST));
         }
      } else {
         badge = isAlly ? "Aliada Mejorada" : "Gold Experience";
         badgeColor = 0xFF7AD96E;
         if (body == null) {
            body = "«Mi Gold Experience siempre estará listo para crear vida y protegerte durante la Steel Ball Run.»";
         }
      }

      CompanionAffinityManager.appendCheckpointQuestOption(player, CompanionAffinityManager.Companion.FUKO, opts);
      SbrCorpseMysteryManager.appendCorpseQuestOption(player, opts);
      if (isAlly) {
         opts.add(new S2COpenNpcDialoguePacket.Option(
            "fuko_toggle_follow",
            fuko.allyFollowing ? "Orden: Esperar aquí" : "Orden: Seguirme",
            S2COpenNpcDialoguePacket.STYLE_NORMAL
         ));
         opts.add(new S2COpenNpcDialoguePacket.Option("fuko_heal_now", "Pedir curación de Gold Experience", S2COpenNpcDialoguePacket.STYLE_QUEST));
      } else {
         opts.add(new S2COpenNpcDialoguePacket.Option("fuko_ally_flower", "Unirse con 1 Flor Roja rápida", S2COpenNpcDialoguePacket.STYLE_NORMAL));
      }
      opts.add(new S2COpenNpcDialoguePacket.Option("fuko_personality_chat", "Conversar y elegir respuesta (Alegría)", S2COpenNpcDialoguePacket.STYLE_NORMAL));
      opts.add(new S2COpenNpcDialoguePacket.Option("close", "Despedirse", S2COpenNpcDialoguePacket.STYLE_CLOSE));

      ModNetwork.sendOpenNpcDialogue(
         player,
         new S2COpenNpcDialoguePacket(fuko.getId(), "Fuko", "Usuaria de Gold Experience", badge, badgeColor, body, opts, joy, joyLabel)
      );
   }

   private static void handleFukoChoice(ServerPlayer player, FukoEntity fuko, String optionId) {
      CompoundTag q = NpcQuestManager.getQuestData(player);
      switch (optionId) {
         case "fuko_q1_accept" -> {
            q.putInt(NpcQuestManager.KEY_FUKO_Q1_STATE, 1);
            openFukoMenu(player, fuko, "«Tráeme 5 Flores Rojas (Amapola, Tulipán Rojo o Rosal) y 4 de Polvo de Hueso.»");
         }
         case "fuko_q1_turnin" -> {
            if (q.getInt(NpcQuestManager.KEY_FUKO_Q1_STATE) == 1
               && NpcQuestManager.countRedFlowers(player.getInventory()) >= 5
               && NpcQuestManager.countItem(player.getInventory(), Items.BONE_MEAL) >= 4) {
               NpcQuestManager.consumeRedFlowers(player.getInventory(), 5);
               NpcQuestManager.consumeItem(player.getInventory(), Items.BONE_MEAL, 4);
               q.putInt(NpcQuestManager.KEY_FUKO_Q1_STATE, 2);
               if (fuko.allyUuid == null) {
                  fuko.allyUuid = player.getUUID();
                  fuko.allyFollowing = true;
               }
               AttributeInstance maxHp = fuko.getAttribute(Attributes.MAX_HEALTH);
               if (maxHp != null && maxHp.getBaseValue() < 80.0) {
                  maxHp.setBaseValue(80.0);
               }
               fuko.setHealth(fuko.getMaxHealth());
               player.heal(player.getMaxHealth());
               NpcQuestManager.giveItem(player, new ItemStack(ModItems.HERBAL_TEA.get(), 2));
               NpcQuestManager.giveItem(player, new ItemStack(Items.EMERALD, 6));
               player.serverLevel().sendParticles(ParticleTypes.HEART, fuko.getX(), fuko.getY() + 1.2, fuko.getZ(), 14, 0.4, 0.5, 0.4, 0.02);
               openFukoMenu(player, fuko, "«¡Qué hermosas flores! Ahora soy tu aliada oficial con Gold Experience y recibes 2 Tés de Hierbas y 6 Esmeraldas.»");
            } else {
               openFukoMenu(player, fuko, "«Todavía te faltan algunas Flores Rojas o Polvo de Hueso.»");
            }
         }
         case "fuko_q2_accept" -> {
            q.putInt(NpcQuestManager.KEY_FUKO_Q2_STATE, 1);
            q.putInt(NpcQuestManager.KEY_FUKO_Q2_KILLS, 0);
            openFukoMenu(player, fuko, "«Derrota 6 monstruos o atacantes de la SBR y mejoraré mi poder curativo para protegerte mejor.»");
         }
         case "fuko_q2_turnin" -> {
            if (q.getInt(NpcQuestManager.KEY_FUKO_Q2_STATE) == 1 && q.getInt(NpcQuestManager.KEY_FUKO_Q2_KILLS) >= 6) {
               q.putInt(NpcQuestManager.KEY_FUKO_Q2_STATE, 2);
               NpcQuestManager.giveItem(player, new ItemStack(Items.GOLDEN_APPLE, 3));
               NpcQuestManager.giveItem(player, new ItemStack(Items.EMERALD, 12));
               player.serverLevel().playSound(null, fuko.getX(), fuko.getY(), fuko.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.1F);
               openFukoMenu(player, fuko, "«¡Increíble! Ahora mi Gold Experience cura el doble y otorga Regeneración II cuando estés herido.»");
            }
         }
         case "fuko_toggle_follow" -> {
            if (player.getUUID().equals(fuko.allyUuid)) {
               fuko.allyFollowing = !fuko.allyFollowing;
               fuko.setTarget(null);
               if (!fuko.allyFollowing) {
                  fuko.getNavigation().stop();
                  StandEntity stand = JUtils.getStand(fuko);
                  if (stand != null) {
                     stand.desummon();
                  }
               }
               openFukoMenu(player, fuko, fuko.allyFollowing ? "«¡De acuerdo, te seguiré de cerca!»" : "«Esperaré aquí vigilando el área.»");
            }
         }
         case "fuko_heal_now" -> {
            long now = player.serverLevel().getGameTime();
            long until = q.getLong(NpcQuestManager.KEY_FUKO_HEAL_CD);
            if (now < until) {
               openFukoMenu(player, fuko, "«Gold Experience aún está recargando energía vital. Espera unos segundos.»");
            } else {
               q.putLong(NpcQuestManager.KEY_FUKO_HEAL_CD, now + 600L);
               boolean highJoy = CompanionAffinityManager.getScore(player, CompanionAffinityManager.Companion.FUKO) >= 75;
               float healAmt = (NpcQuestManager.hasFukoEnhancedHeal(player) ? 10.0F : 6.0F) + (highJoy ? 4.0F : 0.0F);
               player.heal(healAmt);
               player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, highJoy ? 180 : 120, NpcQuestManager.hasFukoEnhancedHeal(player) ? 1 : 0));
               if (highJoy) {
                  player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 300, 0));
               }
               SoundEvent geHeal = JSoundRegistry.GE_HEAL.get();
               if (geHeal != null) {
                  player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), geHeal, SoundSource.NEUTRAL, 0.9F, 1.0F);
               }
               player.serverLevel().sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.2, player.getZ(), 10, 0.4, 0.4, 0.4, 0.02);
               openFukoMenu(player, fuko, "«¡Gold Experience! Siente cómo la vida fluye de nuevo por tus heridas.»");
            }
         }
         case "fuko_ally_flower" -> {
            if (fuko.allyUuid == null && NpcQuestManager.consumeRedFlowers(player.getInventory(), 1)) {
               fuko.allyUuid = player.getUUID();
               fuko.allyFollowing = true;
               fuko.setTarget(null);
               fuko.setPersistenceRequired();
               player.serverLevel().sendParticles(ParticleTypes.HEART, fuko.getX(), fuko.getY() + 1.2, fuko.getZ(), 10, 0.4, 0.5, 0.4, 0.02);
               openFukoMenu(player, fuko, "«¡Gracias por la flor roja! Cuenta conmigo y con mi Gold Experience.»");
            } else {
               openFukoMenu(player, fuko, "«Necesitas al menos 1 Flor Roja en tu inventario para esto.»");
            }
         }
         case "fuko_personality_chat" -> openFukoMenu(player, fuko, null, true);
         case "fuko_ans_0", "fuko_ans_1", "fuko_ans_2" -> {
            int ans = optionId.endsWith("0") ? 0 : (optionId.endsWith("1") ? 1 : 2);
            openFukoMenu(player, fuko, CompanionAffinityManager.handlePersonalityAnswer(player, CompanionAffinityManager.Companion.FUKO, fuko, ans));
         }
         case "fuko_back" -> openFukoMenu(player, fuko, null, false);
         case "fuko_cpq" -> openFukoMenu(player, fuko, CompanionAffinityManager.handleCheckpointQuestChoice(player, CompanionAffinityManager.Companion.FUKO, fuko));
         case "corpse_quest" -> openFukoMenu(player, fuko, SbrCorpseMysteryManager.handleCorpseQuestChoice(player));
         case "fuko_chat" -> openFukoMenu(
            player,
            fuko,
            "«Steven Steel parece nervioso por la cantidad de corredores misteriosos este año. Cuídate mucho cuando llegues a la aldea del trayecto.»"
         );
         default -> ModNetwork.sendOpenNpcDialogue(player, S2COpenNpcDialoguePacket.close());
      }
   }

   // =========================================================================
   // YEFRI ("JEFRI") — 2 QUESTS + BENDICION DE BURBUJAS + CERVEZA + ALEGRIA
   // =========================================================================

   public static void openYefriDialogue(ServerPlayer player, YefriEntity yefri) {
      DialogueSessionManager.openDialogue(player, yefri);
   }

   private static void openYefriMenu(ServerPlayer player, YefriEntity yefri, String customBody) {
      openYefriMenu(player, yefri, customBody, false);
   }

   private static void openYefriMenu(ServerPlayer player, YefriEntity yefri, String customBody, boolean personalityChatMode) {
      CompoundTag q = NpcQuestManager.getQuestData(player);
      int q1 = q.getInt(NpcQuestManager.KEY_YEFRI_Q1_STATE);
      int q2 = q.getInt(NpcQuestManager.KEY_YEFRI_Q2_STATE);
      int q2Kills = q.getInt(NpcQuestManager.KEY_YEFRI_Q2_KILLS);
      int joy = CompanionAffinityManager.getScore(player, CompanionAffinityManager.Companion.YEFRI);
      String joyLabel = CompanionAffinityManager.moodLabel(joy);

      List<S2COpenNpcDialoguePacket.Option> opts = new ArrayList<>();
      String body = customBody;
      String badge;
      int badgeColor;

      if (personalityChatMode) {
         badge = "Conversación";
         badgeColor = CompanionAffinityManager.moodColor(joy);
         CompanionAffinityManager.ChatTopic topic = CompanionAffinityManager.topicsFor(CompanionAffinityManager.Companion.YEFRI)
            [CompanionAffinityManager.getTopicIndex(player, CompanionAffinityManager.Companion.YEFRI)];
         if (body == null) {
            body = topic.prompt();
         }
         CompanionAffinityManager.buildPersonalityDialogueOptions(player, CompanionAffinityManager.Companion.YEFRI, opts);
         opts.add(new S2COpenNpcDialoguePacket.Option("yefri_back", "Volver al menú", S2COpenNpcDialoguePacket.STYLE_NORMAL));
         ModNetwork.sendOpenNpcDialogue(
            player,
            new S2COpenNpcDialoguePacket(yefri.getId(), "Yefri (Jefri)", "Usuario de Soft & Wet", badge, badgeColor, body, opts, joy, joyLabel)
         );
         return;
      }

      if (q1 < 2) {
         badge = q1 == 0 ? "Misión 1 Disponible" : "Sed del Desierto";
         badgeColor = 0xFF5FC2E8;
         if (q1 == 0) {
            if (body == null) {
               body = "«¿Qué tal, corredor? Soy Yefri. Este calor del desierto me deja seco... Si me consigues ingredientes para preparar cerveza fresca, te invito unas botellas.»";
            }
            opts.add(new S2COpenNpcDialoguePacket.Option("yefri_q1_accept", "Aceptar Misión 1: Sed del Desierto (3 Trigo, 2 Azúcar, 1 Botella)", S2COpenNpcDialoguePacket.STYLE_QUEST));
         } else {
            int w = NpcQuestManager.countItem(player.getInventory(), Items.WHEAT);
            int s = NpcQuestManager.countItem(player.getInventory(), Items.SUGAR);
            int b = NpcQuestManager.countItem(player.getInventory(), Items.GLASS_BOTTLE);
            if (body == null) {
               body = "«¿Trajiste 3 Trigo (" + w + "/3), 2 Azúcar (" + s + "/2) y 1 Botella (" + b + "/1)?»";
            }
            opts.add(new S2COpenNpcDialoguePacket.Option("yefri_q1_turnin", "Entregar ingredientes", S2COpenNpcDialoguePacket.STYLE_QUEST));
         }
      } else if (q2 < 2) {
         badge = q2 == 0 ? "Misión 2 Disponible" : "Burbujas: " + q2Kills + "/5";
         badgeColor = 0xFF5FC2E8;
         if (q2 == 0) {
            if (body == null) {
               body = "«Ya veo que sabes moverte. Demuéstrame si aguantas una pelea real: derrota 5 monstruos o 1 usuario de Stand enemigo y te daré la bendición de Soft & Wet.»";
            }
            opts.add(new S2COpenNpcDialoguePacket.Option("yefri_q2_accept", "Aceptar Misión 2: Prueba de Burbujas (5 enemigos o 1 Stand)", S2COpenNpcDialoguePacket.STYLE_QUEST));
         } else if (q2Kills < 5) {
            if (body == null) {
               body = "«Te faltan combates todavía: llevas " + q2Kills + "/5.»";
            }
         } else {
            if (body == null) {
               body = "«¡Brutal! Ahora sí me caes bien. Reclama tu recompensa de Soft & Wet.»";
            }
            opts.add(new S2COpenNpcDialoguePacket.Option("yefri_q2_turnin", "Completar Misión 2 (Desbloquear Bendición)", S2COpenNpcDialoguePacket.STYLE_QUEST));
         }
      } else {
         badge = "Aliado Soft & Wet";
         badgeColor = 0xFF5FC2E8;
         if (body == null) {
            body = "«Todo tranquilo por el pueblo... aunque si me das una cerveza en la mano ya sabes cómo me pongo, jajaja.»";
         }
         opts.add(new S2COpenNpcDialoguePacket.Option("yefri_blessing", "Pedir Bendición de Burbujas Soft & Wet", S2COpenNpcDialoguePacket.STYLE_QUEST));
      }

      CompanionAffinityManager.appendCheckpointQuestOption(player, CompanionAffinityManager.Companion.YEFRI, opts);
      SbrCorpseMysteryManager.appendCorpseQuestOption(player, opts);
      opts.add(new S2COpenNpcDialoguePacket.Option(
         "yefri_toggle_follow",
         yefri.allyFollowing && player.getUUID().equals(yefri.allyUuid) ? "Orden: Esperar aquí" : "Orden: Acompañarme en la carrera",
         S2COpenNpcDialoguePacket.STYLE_NORMAL
      ));
      opts.add(new S2COpenNpcDialoguePacket.Option("yefri_personality_chat", "Conversar y elegir respuesta (Alegría)", S2COpenNpcDialoguePacket.STYLE_NORMAL));
      if (NpcQuestManager.countItem(player.getInventory(), ModItems.BEER.get()) > 0) {
         opts.add(new S2COpenNpcDialoguePacket.Option("yefri_give_beer", "Invitarle una Cerveza (¡Cuidado!)", S2COpenNpcDialoguePacket.STYLE_DANGER));
      }
      opts.add(new S2COpenNpcDialoguePacket.Option("close", "Despedirse", S2COpenNpcDialoguePacket.STYLE_CLOSE));

      ModNetwork.sendOpenNpcDialogue(
         player,
         new S2COpenNpcDialoguePacket(yefri.getId(), "Yefri (Jefri)", "Usuario de Soft & Wet", badge, badgeColor, body, opts, joy, joyLabel)
      );
   }

   private static void handleYefriChoice(ServerPlayer player, YefriEntity yefri, String optionId) {
      CompoundTag q = NpcQuestManager.getQuestData(player);
      switch (optionId) {
         case "yefri_q1_accept" -> {
            q.putInt(NpcQuestManager.KEY_YEFRI_Q1_STATE, 1);
            openYefriMenu(player, yefri, "«Consigue 3 de Trigo, 2 de Azúcar y 1 Botella de Vidrio. ¡Sin eso no hay fiesta!»");
         }
         case "yefri_q1_turnin" -> {
            if (q.getInt(NpcQuestManager.KEY_YEFRI_Q1_STATE) == 1
               && NpcQuestManager.countItem(player.getInventory(), Items.WHEAT) >= 3
               && NpcQuestManager.countItem(player.getInventory(), Items.SUGAR) >= 2
               && NpcQuestManager.countItem(player.getInventory(), Items.GLASS_BOTTLE) >= 1) {
               NpcQuestManager.consumeItem(player.getInventory(), Items.WHEAT, 3);
               NpcQuestManager.consumeItem(player.getInventory(), Items.SUGAR, 2);
               NpcQuestManager.consumeItem(player.getInventory(), Items.GLASS_BOTTLE, 1);
               q.putInt(NpcQuestManager.KEY_YEFRI_Q1_STATE, 2);
               NpcQuestManager.giveItem(player, new ItemStack(ModItems.BEER.get(), 2));
               NpcQuestManager.giveItem(player, new ItemStack(Items.EMERALD, 6));
               player.serverLevel().playSound(null, yefri.getX(), yefri.getY(), yefri.getZ(), SoundEvents.GENERIC_DRINK, SoundSource.NEUTRAL, 1.0F, 1.0F);
               openYefriMenu(player, yefri, "«¡Esooo! Toma 2 Cervezas bien frías y 6 Esmeraldas. Pero ojo con dármelas si no quieres pelear contra Soft & Wet.»");
            } else {
               openYefriMenu(player, yefri, "«Aún te faltan ingredientes: necesito 3 Trigo, 2 Azúcar y 1 Botella.»");
            }
         }
         case "yefri_q2_accept" -> {
            q.putInt(NpcQuestManager.KEY_YEFRI_Q2_STATE, 1);
            q.putInt(NpcQuestManager.KEY_YEFRI_Q2_KILLS, 0);
            openYefriMenu(player, yefri, "«Derrota 5 monstruos o 1 usuario de Stand enemigo y regresa conmigo.»");
         }
         case "yefri_q2_turnin" -> {
            if (q.getInt(NpcQuestManager.KEY_YEFRI_Q2_STATE) == 1 && q.getInt(NpcQuestManager.KEY_YEFRI_Q2_KILLS) >= 5) {
               q.putInt(NpcQuestManager.KEY_YEFRI_Q2_STATE, 2);
               NpcQuestManager.giveItem(player, new ItemStack(Items.EMERALD, 12));
               NpcQuestManager.giveItem(player, new ItemStack(ModItems.HERBAL_TEA.get(), 1));
               player.serverLevel().playSound(null, yefri.getX(), yefri.getY(), yefri.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.05F);
               openYefriMenu(player, yefri, "«¡Crack total! Toma 12 Esmeraldas y un Té. Ya puedes pedirme la Bendición de Burbujas cuando quieras.»");
            }
         }
         case "yefri_blessing" -> {
            long now = player.serverLevel().getGameTime();
            long until = q.getLong(NpcQuestManager.KEY_YEFRI_BUFF_CD);
            if (now < until) {
               openYefriMenu(player, yefri, "«Mis burbujas están recargándose, vuelve en un rato.»");
            } else {
               q.putLong(NpcQuestManager.KEY_YEFRI_BUFF_CD, now + 6000L);
               boolean highJoy = CompanionAffinityManager.getScore(player, CompanionAffinityManager.Companion.YEFRI) >= 75;
               int dur = highJoy ? 3600 : 2400;
               player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, dur, highJoy ? 2 : 1));
               player.addEffect(new MobEffectInstance(MobEffects.JUMP, dur, 1));
               player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, dur, 1));
               player.serverLevel().sendParticles(ParticleTypes.BUBBLE_POP, player.getX(), player.getY() + 1.1, player.getZ(), 18, 0.5, 0.6, 0.5, 0.04);
               openYefriMenu(player, yefri, "«¡Soft & Wet! Toma estas burbujas protectoras para correr más rápido que el viento.»");
            }
         }
         case "yefri_give_beer" -> {
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
               ItemStack st = player.getInventory().getItem(i);
               if (!st.isEmpty() && st.is(ModItems.BEER.get())) {
                  ModNetwork.sendOpenNpcDialogue(player, S2COpenNpcDialoguePacket.close());
                  YefriSupport.onGivenBeer(yefri, player, st);
                  return;
               }
            }
            openYefriMenu(player, yefri, "«No tienes cerveza encima.»");
         }
         case "yefri_personality_chat" -> openYefriMenu(player, yefri, null, true);
         case "yefri_ans_0", "yefri_ans_1", "yefri_ans_2" -> {
            int ans = optionId.endsWith("0") ? 0 : (optionId.endsWith("1") ? 1 : 2);
            openYefriMenu(player, yefri, CompanionAffinityManager.handlePersonalityAnswer(player, CompanionAffinityManager.Companion.YEFRI, yefri, ans));
         }
         case "yefri_back" -> openYefriMenu(player, yefri, null, false);
         case "yefri_cpq" -> openYefriMenu(player, yefri, CompanionAffinityManager.handleCheckpointQuestChoice(player, CompanionAffinityManager.Companion.YEFRI, yefri));
         case "corpse_quest" -> openYefriMenu(player, yefri, SbrCorpseMysteryManager.handleCorpseQuestChoice(player));
         case "yefri_toggle_follow" -> {
            yefri.allyUuid = player.getUUID();
            yefri.allyFollowing = !yefri.allyFollowing;
            openYefriMenu(
               player,
               yefri,
               yefri.allyFollowing
                  ? "«¡Daleee! Voy detrás de ti con Soft & Wet cubriendo cada punto de control.»"
                  : "«Aquí espero chill vigilando la zona, avísame cuando arranquemos.»"
            );
         }
         case "yefri_chat" -> openYefriMenu(
            player,
            yefri,
            "«Las burbujas de Soft & Wet pueden robar fricción, sonido o energía... Mejor úsalas a tu favor si vas rumbo al Campfire Wild West.»"
         );
         default -> ModNetwork.sendOpenNpcDialogue(player, S2COpenNpcDialoguePacket.close());
      }
   }
}
