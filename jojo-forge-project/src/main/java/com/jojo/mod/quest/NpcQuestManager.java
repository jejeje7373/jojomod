package com.jojo.mod.quest;

import com.jojo.mod.entity.projectile.SteelBallProjectile;
import com.jojo.mod.mob.DioBossEntity;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.HumanStandUserEntity;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.spin.SpinData;
import net.arna.jcraft.api.stand.StandEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(modid = "jojo", bus = Bus.FORGE)
public final class NpcQuestManager {
   public static final String NBT_QUESTS = "jojo_npc_quests";
   private static final String NBT_SBR = "jojo_sbr";

   // Silas (4-quest sidequest: 0=none, 1=q1 active, 2=q1 done, 3=q2 active, 4=q2 done, 5=q3 active, 6=q3 done(ready betrayal), 7=betrayed/combat, 8=completed)
   public static final String KEY_SILAS_STAGE = "silas_stage";
   public static final String KEY_SILAS_KILLS = "silas_kills";

   // Gyro Q2 (Q1 uses jojo_sbr keys gyro_quest_started / gyro_bow_hits / gyro_note_given)
   public static final String KEY_GYRO_Q2_STATE = "gyro_q2_state"; // 0=none, 1=active, 2=done
   public static final String KEY_GYRO_Q2_PROGRESS = "gyro_q2_progress";
   public static final String KEY_GYRO_BUFF_CD = "gyro_buff_until";

   // Fuko Q1 & Q2
   public static final String KEY_FUKO_Q1_STATE = "fuko_q1_state"; // 0=none, 1=active, 2=done
   public static final String KEY_FUKO_Q2_STATE = "fuko_q2_state"; // 0=none, 1=active, 2=done
   public static final String KEY_FUKO_Q2_KILLS = "fuko_q2_kills";
   public static final String KEY_FUKO_HEAL_CD = "fuko_heal_until";

   // Yefri Q1 & Q2
   public static final String KEY_YEFRI_Q1_STATE = "yefri_q1_state"; // 0=none, 1=active, 2=done
   public static final String KEY_YEFRI_Q2_STATE = "yefri_q2_state"; // 0=none, 1=active, 2=done
   public static final String KEY_YEFRI_Q2_KILLS = "yefri_q2_kills";
   public static final String KEY_YEFRI_BUFF_CD = "yefri_buff_until";

   private NpcQuestManager() {
   }

   public static CompoundTag getQuestData(Player player) {
      CompoundTag root = player.getPersistentData();
      if (!root.contains(NBT_QUESTS, 10)) {
         root.put(NBT_QUESTS, new CompoundTag());
      }
      return root.getCompound(NBT_QUESTS);
   }

   public static CompoundTag getSbrData(Player player) {
      CompoundTag root = player.getPersistentData();
      if (!root.contains(NBT_SBR, 10)) {
         root.put(NBT_SBR, new CompoundTag());
      }
      return root.getCompound(NBT_SBR);
   }

   public static boolean hasFukoEnhancedHeal(Player player) {
      return player != null && getQuestData(player).getInt(KEY_FUKO_Q2_STATE) >= 2;
   }

   public static boolean hasGyroQ1Done(Player player) {
      return getSbrData(player).getBoolean("gyro_note_given") || SpinData.isSpinUser(player);
   }

   @SubscribeEvent
   public static void onPlayerClone(PlayerEvent.Clone event) {
      CompoundTag oldRoot = event.getOriginal().getPersistentData();
      CompoundTag newRoot = event.getEntity().getPersistentData();
      if (oldRoot.contains(NBT_QUESTS, 10)) {
         newRoot.put(NBT_QUESTS, oldRoot.getCompound(NBT_QUESTS).copy());
      }
      if (oldRoot.contains(NBT_SBR, 10)) {
         newRoot.put(NBT_SBR, oldRoot.getCompound(NBT_SBR).copy());
      }
   }

   @SubscribeEvent
   public static void onSteelBallHit(LivingHurtEvent event) {
      LivingEntity victim = event.getEntity();
      if (victim.level().isClientSide() || victim instanceof StandEntity) {
         return;
      }
      if (victim instanceof HabitantEntity h && !h.isBetrayed()) {
         return;
      }
      if (event.getSource().getDirectEntity() instanceof SteelBallProjectile
         && event.getSource().getEntity() instanceof ServerPlayer player) {
         CompoundTag q = getQuestData(player);
         if (q.getInt(KEY_GYRO_Q2_STATE) == 1) {
            int p = Math.min(5, q.getInt(KEY_GYRO_Q2_PROGRESS) + 1);
            q.putInt(KEY_GYRO_Q2_PROGRESS, p);
            if (p < 5) {
               player.displayClientMessage(Component.literal("Gyro (Rotación): " + p + "/5 impactos o enemigos.").withStyle(ChatFormatting.AQUA), true);
            } else {
               player.sendSystemMessage(Component.literal("Gyro Zeppeli: ¡Nyo-ho! Completaste el dominio de la rotación. Vuelve conmigo.").withStyle(ChatFormatting.GOLD));
            }
         }
      }
   }

   @SubscribeEvent
   public static void onEntityKilled(LivingDeathEvent event) {
      LivingEntity dead = event.getEntity();
      if (!(dead.level() instanceof ServerLevel level) || dead instanceof StandEntity) {
         return;
      }
      if (!(event.getSource().getEntity() instanceof ServerPlayer player)) {
         return;
      }

      if (dead instanceof HabitantEntity hab && hab.isSecretEnemy() && hab.isBetrayed()) {
         CompoundTag q = getQuestData(player);
         if (q.getInt(KEY_SILAS_STAGE) < 8) {
            q.putInt(KEY_SILAS_STAGE, 8);
            player.giveExperiencePoints(300);
            giveItem(player, new ItemStack(Items.EMERALD, 16));
            giveItem(player, new ItemStack(ModItems.HERBAL_TEA.get(), 2));
            giveItem(player, new ItemStack(ModItems.STAND_ARROW.get(), 1));
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.2F, 1.0F);
            player.sendSystemMessage(
               Component.literal("★ ¡Misión secundaria de Silas completada! Derrotaste al asesino oculto y obtuviste su Flecha Stand y recompensas.")
                  .withStyle(ChatFormatting.GOLD)
            );
         }
         return;
      }

      boolean isEnemy = dead instanceof Monster
         || dead instanceof DioBossEntity
         || (dead instanceof HumanStandUserEntity h && h.isSbrHunter());
      if (!isEnemy) {
         return;
      }

      SbrCorpseMysteryManager.onEnemyKilled(player, dead);
      CompanionAffinityManager.onEnemyKilled(player, dead);

      CompoundTag q = getQuestData(player);
      if (q.getInt(KEY_SILAS_STAGE) == 3) {
         int kills = Math.min(5, q.getInt(KEY_SILAS_KILLS) + 1);
         q.putInt(KEY_SILAS_KILLS, kills);
         if (kills < 5) {
            player.displayClientMessage(Component.literal("Silas (Misión 2): " + kills + "/5 monstruos derrotados.").withStyle(ChatFormatting.YELLOW), true);
         } else {
            player.sendSystemMessage(Component.literal("Silas: Limpiaste las afueras como prometiste. Vuelve a hablar conmigo.").withStyle(ChatFormatting.GOLD));
         }
      }

      if (q.getInt(KEY_GYRO_Q2_STATE) == 1) {
         int prog = Math.min(5, q.getInt(KEY_GYRO_Q2_PROGRESS) + 1);
         q.putInt(KEY_GYRO_Q2_PROGRESS, prog);
         if (prog < 5) {
            player.displayClientMessage(Component.literal("Gyro (Rotación): " + prog + "/5.").withStyle(ChatFormatting.AQUA), true);
         } else {
            player.sendSystemMessage(Component.literal("Gyro Zeppeli: ¡Bien hecho! Regresa conmigo para tu recompensa.").withStyle(ChatFormatting.GOLD));
         }
      }

      if (q.getInt(KEY_FUKO_Q2_STATE) == 1) {
         int fk = Math.min(6, q.getInt(KEY_FUKO_Q2_KILLS) + 1);
         q.putInt(KEY_FUKO_Q2_KILLS, fk);
         if (fk < 6) {
            player.displayClientMessage(Component.literal("Fuko (Proteger la Vida): " + fk + "/6 enemigos.").withStyle(ChatFormatting.GREEN), true);
         } else {
            player.sendSystemMessage(Component.literal("Fuko: ¡Protegiste la vida alrededor! Habla conmigo para mejorar mi Gold Experience.").withStyle(ChatFormatting.GOLD));
         }
      }

      if (q.getInt(KEY_YEFRI_Q2_STATE) == 1) {
         int delta = (dead instanceof HumanStandUserEntity || dead instanceof DioBossEntity) ? 5 : 1;
         int yk = Math.min(5, q.getInt(KEY_YEFRI_Q2_KILLS) + delta);
         q.putInt(KEY_YEFRI_Q2_KILLS, yk);
         if (yk < 5) {
            player.displayClientMessage(Component.literal("Yefri (Prueba de Burbujas): " + yk + "/5.").withStyle(ChatFormatting.AQUA), true);
         } else {
            player.sendSystemMessage(Component.literal("Yefri: ¡Ja! Eso estuvo bueno. Vuelve a hablar conmigo.").withStyle(ChatFormatting.GOLD));
         }
      }
   }

   public static void giveItem(ServerPlayer player, ItemStack stack) {
      if (stack.isEmpty()) {
         return;
      }
      if (!player.getInventory().add(stack)) {
         player.drop(stack, false);
      }
   }

   public static int countItem(Inventory inv, Item item) {
      int total = 0;
      for (int i = 0; i < inv.getContainerSize(); i++) {
         ItemStack st = inv.getItem(i);
         if (!st.isEmpty() && st.is(item)) {
            total += st.getCount();
         }
      }
      return total;
   }

   public static boolean consumeItem(Inventory inv, Item item, int amount) {
      if (countItem(inv, item) < amount) {
         return false;
      }
      int rem = amount;
      for (int i = 0; i < inv.getContainerSize() && rem > 0; i++) {
         ItemStack st = inv.getItem(i);
         if (!st.isEmpty() && st.is(item)) {
            int take = Math.min(rem, st.getCount());
            st.shrink(take);
            rem -= take;
         }
      }
      return true;
   }

   public static int countRedFlowers(Inventory inv) {
      int total = 0;
      for (int i = 0; i < inv.getContainerSize(); i++) {
         ItemStack st = inv.getItem(i);
         if (!st.isEmpty() && isRedFlowerItem(st.getItem())) {
            total += st.getCount();
         }
      }
      return total;
   }

   public static boolean consumeRedFlowers(Inventory inv, int amount) {
      if (countRedFlowers(inv) < amount) {
         return false;
      }
      int rem = amount;
      for (int i = 0; i < inv.getContainerSize() && rem > 0; i++) {
         ItemStack st = inv.getItem(i);
         if (!st.isEmpty() && isRedFlowerItem(st.getItem())) {
            int take = Math.min(rem, st.getCount());
            st.shrink(take);
            rem -= take;
         }
      }
      return true;
   }

   public static boolean isRedFlowerItem(Item item) {
      return item == Items.POPPY || item == Items.RED_TULIP || item == Items.ROSE_BUSH;
   }
}
