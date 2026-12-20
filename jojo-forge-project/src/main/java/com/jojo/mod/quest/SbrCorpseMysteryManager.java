package com.jojo.mod.quest;

import com.jojo.mod.item.SaintsCorpsePartItem;
import com.jojo.mod.mob.DioBossEntity;
import com.jojo.mod.mob.HumanStandUserEntity;
import com.jojo.mod.network.S2COpenNpcDialoguePacket;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.spin.SpinData;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Component.Serializer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Misiones de investigacion repartidas por los 4 puntos de control de la Steel Ball Run
 * para descubrir la verdadera identidad del Cadaver Santo.
 */
public final class SbrCorpseMysteryManager {
   public static final String KEY_CORPSE_STAGE = "corpse_mystery_stage"; // 0..8
   public static final String KEY_CORPSE_VILLAGERS = "corpse_villagers_talked";
   public static final String KEY_CORPSE_CP1_KILLS = "corpse_cp1_kills";
   public static final String KEY_CORPSE_CP2_KILLS = "corpse_cp2_kills";

   private SbrCorpseMysteryManager() {
   }

   public static int getStage(ServerPlayer player) {
      return NpcQuestManager.getQuestData(player).getInt(KEY_CORPSE_STAGE);
   }

   public static void onCheckpointReached(ServerPlayer player, int cpIndex) {
      if (player == null) {
         return;
      }
      int stage = getStage(player);
      if (cpIndex == 1 && stage < 2) {
         player.sendSystemMessage(
            Component.literal("✦ [Cadáver Santo — Pista 2] Rumores en el Campamento: habla con Gyro o tus acompañantes sobre el poder dorado del oeste.")
               .withStyle(ChatFormatting.LIGHT_PURPLE)
         );
      } else if (cpIndex == 2 && stage < 4) {
         player.sendSystemMessage(
            Component.literal("✦ [Cadáver Santo — Pista 3] Llegaste a la Palma del Diablo: investiga las cicatrices sagradas y las reliquias del desierto.")
               .withStyle(ChatFormatting.LIGHT_PURPLE)
         );
      } else if (cpIndex >= 3 && stage < 8) {
         player.sendSystemMessage(
            Component.literal("✦ [Cadáver Santo — Pista Final] En la Meta se ocultan las respuestas definitivas sobre el dueño del Cadáver Santo.")
               .withStyle(ChatFormatting.GOLD)
         );
      }
   }

   public static void onEnemyKilled(ServerPlayer player, LivingEntity dead) {
      if (player == null || dead == null) {
         return;
      }
      boolean isValid = dead instanceof Monster
         || dead instanceof DioBossEntity
         || (dead instanceof HumanStandUserEntity h && h.isSbrHunter());
      if (!isValid) {
         return;
      }

      CompoundTag q = NpcQuestManager.getQuestData(player);
      int stage = q.getInt(KEY_CORPSE_STAGE);
      if (stage == 3) {
         int k = Math.min(2, q.getInt(KEY_CORPSE_CP1_KILLS) + 1);
         q.putInt(KEY_CORPSE_CP1_KILLS, k);
         if (k < 2) {
            player.displayClientMessage(Component.literal("Cadáver Santo (Pista 2): " + k + "/2 saqueadores derrotados.").withStyle(ChatFormatting.LIGHT_PURPLE), true);
         } else {
            player.sendSystemMessage(Component.literal("✦ Pista 2 lista: habla con un acompañante o con Gyro sobre el Cadáver Santo.").withStyle(ChatFormatting.GOLD));
         }
      } else if (stage == 5) {
         int delta = (dead instanceof HumanStandUserEntity || dead instanceof DioBossEntity) ? 3 : 1;
         int k = Math.min(3, q.getInt(KEY_CORPSE_CP2_KILLS) + delta);
         q.putInt(KEY_CORPSE_CP2_KILLS, k);
         if (k < 3) {
            player.displayClientMessage(Component.literal("Cadáver Santo (Pista 3): " + k + "/3 guardianes del desierto.").withStyle(ChatFormatting.LIGHT_PURPLE), true);
         } else {
            player.sendSystemMessage(Component.literal("✦ Pista 3 lista: ¡descubriste los estigmas del Santo! Habla con un acompañante o con Gyro.").withStyle(ChatFormatting.GOLD));
         }
      }
   }

   public static boolean hasAnyCorpseRelic(ServerPlayer player) {
      if (SpinData.isCorpseRightArmAbsorbed(player) || SpinData.isCorpseLeftArmBound(player)) {
         return true;
      }
      for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
         ItemStack st = player.getInventory().getItem(i);
         if (!st.isEmpty() && st.getItem() instanceof SaintsCorpsePartItem) {
            return true;
         }
      }
      return false;
   }

   public static String handleHabitantClue(ServerPlayer player) {
      CompoundTag q = NpcQuestManager.getQuestData(player);
      int stage = q.getInt(KEY_CORPSE_STAGE);
      if (stage == 0 || stage == 1) {
         if (stage == 0) {
            q.putInt(KEY_CORPSE_STAGE, 1);
         }
         int talked = Math.min(2, q.getInt(KEY_CORPSE_VILLAGERS) + 1);
         q.putInt(KEY_CORPSE_VILLAGERS, talked);
         if (talked < 2) {
            return "«Dicen en voz baja que esta carrera no busca solo dinero... sino partes incorruptibles de un antiguo viajero sagrado que caminó hace 1.900 años. (" + talked + "/2 testimonios)»";
         }
         q.putInt(KEY_CORPSE_STAGE, 2);
         player.giveExperiencePoints(80);
         NpcQuestManager.giveItem(player, new ItemStack(Items.EMERALD, 5));
         player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0F, 1.15F);
         return "«¡Eso lo confirma todo! Hace casi dos milenios un hombre santo cruzó estas tierras y su cuerpo jamás se descompuso. Primera Pista del Cadáver Santo descubierta (+5 Esmeraldas).»";
      }
      if (stage < 4) {
         return "«La gente murmura que las piezas del Cadáver brillan más cerca del Campamento Wild West.»";
      }
      if (stage < 8) {
         return "«Se habla de heridas en manos y costado... Sigue reuniendo las pistas en los puntos de control de la carrera.»";
      }
      return "«Así que el misterio por fin salió a la luz... El Cadáver pertenece al mismísimo Santo de hace dos mil años.»";
   }

   public static void appendCorpseQuestOption(ServerPlayer player, List<S2COpenNpcDialoguePacket.Option> opts) {
      CompoundTag q = NpcQuestManager.getQuestData(player);
      int stage = q.getInt(KEY_CORPSE_STAGE);
      switch (stage) {
         case 0 -> opts.add(new S2COpenNpcDialoguePacket.Option("corpse_quest", "Cadáver Santo [Pista 1]: Iniciar investigación", S2COpenNpcDialoguePacket.STYLE_QUEST));
         case 1 -> opts.add(new S2COpenNpcDialoguePacket.Option("corpse_quest", "Cadáver Santo [Pista 1]: Testimonios (" + q.getInt(KEY_CORPSE_VILLAGERS) + "/2)", S2COpenNpcDialoguePacket.STYLE_QUEST));
         case 2 -> opts.add(new S2COpenNpcDialoguePacket.Option("corpse_quest", "Cadáver Santo [Pista 2]: Seguir rastro en Campamento", S2COpenNpcDialoguePacket.STYLE_QUEST));
         case 3 -> opts.add(new S2COpenNpcDialoguePacket.Option("corpse_quest", "Cadáver Santo [Pista 2]: Entregar 4 Pepitas Oro + 2 bajas", S2COpenNpcDialoguePacket.STYLE_QUEST));
         case 4 -> opts.add(new S2COpenNpcDialoguePacket.Option("corpse_quest", "Cadáver Santo [Pista 3]: Investigar Palma del Diablo", S2COpenNpcDialoguePacket.STYLE_QUEST));
         case 5 -> opts.add(new S2COpenNpcDialoguePacket.Option("corpse_quest", "Cadáver Santo [Pista 3]: Analizar estigmas sagrados", S2COpenNpcDialoguePacket.STYLE_QUEST));
         case 6, 7 -> opts.add(new S2COpenNpcDialoguePacket.Option("corpse_quest", "Cadáver Santo [Pista 4]: Descubrir identidad", S2COpenNpcDialoguePacket.STYLE_QUEST));
         default -> opts.add(new S2COpenNpcDialoguePacket.Option("corpse_quest", "Archivo del Cadáver Santo (Completado)", S2COpenNpcDialoguePacket.STYLE_NORMAL));
      }
   }

   public static String handleCorpseQuestChoice(ServerPlayer player) {
      CompoundTag q = NpcQuestManager.getQuestData(player);
      int stage = q.getInt(KEY_CORPSE_STAGE);
      CompoundTag sbr = NpcQuestManager.getSbrData(player);
      int cpIndex = sbr.getInt("cp_index");
      boolean stageDone = sbr.getBoolean("stage1_done");

      return switch (stage) {
         case 0 -> {
            q.putInt(KEY_CORPSE_STAGE, 1);
            yield "«¿Tú también sospechas por qué existe realmente la Steel Ball Run? Pregunta a 2 Habitantes de las aldeas sobre el Cadáver Santo para descubrir su primera pista.»";
         }
         case 1 -> "«Llevas " + q.getInt(KEY_CORPSE_VILLAGERS) + "/2 testimonios de Habitantes sobre el viajero incorruptible.»";
         case 2 -> {
            q.putInt(KEY_CORPSE_STAGE, 3);
            yield "«Pista 2 (Campamento Wild West): Consigue 4 Pepitas de Oro y derrota a 2 enemigos que buscan los restos en el desierto.»";
         }
         case 3 -> {
            int nuggets = NpcQuestManager.countItem(player.getInventory(), Items.GOLD_NUGGET);
            int kills = q.getInt(KEY_CORPSE_CP1_KILLS);
            if (nuggets >= 4 && kills >= 2) {
               NpcQuestManager.consumeItem(player.getInventory(), Items.GOLD_NUGGET, 4);
               q.putInt(KEY_CORPSE_STAGE, 4);
               player.giveExperiencePoints(120);
               NpcQuestManager.giveItem(player, new ItemStack(Items.EMERALD, 8));
               NpcQuestManager.giveItem(player, new ItemStack(ModItems.HERBAL_TEA.get(), 1));
               player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.15F);
               yield "«✦ Pista 2 desbloqueada: la arena del campamento vibra con la misma proporción áurea del Spin. Las partes del Cadáver despiertan Stands milagrosos. (+8 Esmeraldas, Té)»";
            }
            yield "«Pista 2 en curso: Pepitas de Oro (" + nuggets + "/4), enemigos derrotados (" + kills + "/2).»";
         }
         case 4 -> {
            q.putInt(KEY_CORPSE_STAGE, 5);
            yield "«Pista 3 (Punta / Palma del Diablo): Derrota 3 enemigos del desierto (o 1 Usuario Stand) o muéstrame una Parte del Cadáver Santo para examinar sus marcas.»";
         }
         case 5 -> {
            int kills = q.getInt(KEY_CORPSE_CP2_KILLS);
            boolean hasRelic = hasAnyCorpseRelic(player);
            if (kills >= 3 || hasRelic) {
               q.putInt(KEY_CORPSE_STAGE, 6);
               player.giveExperiencePoints(160);
               NpcQuestManager.giveItem(player, new ItemStack(Items.EMERALD, 10));
               NpcQuestManager.giveItem(player, new ItemStack(Items.GOLDEN_APPLE, 2));
               player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.1F);
               yield "«✦ Pista 3 desbloqueada: las cicatrices en manos, pies y costado coinciden exactamente con los estigmas sagrados... La Palma del Diablo se desplaza para proteger su cuerpo.»";
            }
            yield "«Pista 3 en curso: llevas " + kills + "/3 guardianes derrotados (o porta una Parte del Cadáver Santo).»";
         }
         case 6, 7 -> {
            if (!stageDone && cpIndex < 3) {
               yield "«Solo falta una última deducción: avanza hasta la Meta (Punto 4/4) o completa la etapa para revelar quién es realmente el Cadáver Santo.»";
            }
            revealTrueIdentity(player, true);
            yield "«✦ ¡MISTERIO RESUELTO! Todo coincide: los 1.900 años sin corromperse, los estigmas sagrados y los milagros del Spin... ¡El Cadáver Santo pertenece al Santo venerado de la historia!»";
         }
         default -> "«Identidad revelada: el Cadáver Santo pertenece al Santo incorruptible de hace dos mil años, cuyo poder elige a quienes cruzan la Steel Ball Run.»";
      };
   }

   public static void revealTrueIdentity(ServerPlayer player, boolean giveItemReward) {
      if (player == null) {
         return;
      }
      CompoundTag q = NpcQuestManager.getQuestData(player);
      if (q.getInt(KEY_CORPSE_STAGE) >= 8) {
         return;
      }
      q.putInt(KEY_CORPSE_STAGE, 8);
      player.giveExperiencePoints(400);
      NpcQuestManager.giveItem(player, new ItemStack(Items.EMERALD, 16));
      NpcQuestManager.giveItem(player, new ItemStack(ModItems.HERBAL_TEA.get(), 2));
      NpcQuestManager.giveItem(player, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 1));
      if (giveItemReward) {
         ItemStack lore = new ItemStack(Items.PAPER, 1);
         lore.setHoverName(Component.literal("Archivo: La Verdad del Cadáver Santo").withStyle(ChatFormatting.GOLD));
         CompoundTag disp = lore.getOrCreateTagElement("display");
         ListTag lines = new ListTag();
         lines.add(StringTag.valueOf(Serializer.toJson(Component.literal("Identidad: El Santo incorruptible de hace 1.900 años.").withStyle(ChatFormatting.LIGHT_PURPLE))));
         lines.add(StringTag.valueOf(Serializer.toJson(Component.literal("Sus restos otorgan Stands y resuenan con el Spin Áureo.").withStyle(ChatFormatting.GRAY))));
         disp.put("Lore", lines);
         NpcQuestManager.giveItem(player, lore);
      }
      player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.3F, 1.0F);
      player.sendSystemMessage(
         Component.literal("★ [IDENTIDAD DEL CADÁVER SANTO REVELADA] Todas las pistas apuntan al Santo de hace 1.900 años cuyos restos guían la Steel Ball Run.")
            .withStyle(ChatFormatting.GOLD)
      );
   }
}
