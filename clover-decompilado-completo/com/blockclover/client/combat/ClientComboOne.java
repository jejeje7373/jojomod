package com.blockclover.client.combat;

import com.blockclover.client.magic.ClientModes;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.magic.CloverUnrealSword;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientComboOne {
   @Nullable
   private static LocalPlayer owner;
   @Nullable
   private static LocalPlayer equipmentOwner;
   private static int equipmentSlot = -1;
   private static int equipmentEpoch;
   private static CloverUnrealSword.Start last = CloverUnrealSword.Start.NONE;
   @Nullable
   private static CloverUnrealSword.Travel prediction;

   private ClientComboOne() {
   }

   public static double seconds(int entityId, float partialTick) {
      ComboOneChain.Phase phase = phase(entityId, partialTick);
      return phase == null ? -1.0 : phase.sourceSeconds();
   }

   @Nullable
   public static ComboOneChain.Phase phase(int entityId, float partialTick) {
      ClientLevel level = Minecraft.getInstance().level;
      return level != null && level.getEntity(entityId) instanceof Player player ? phase(player, (double)level.getGameTime() + partialTick) : null;
   }

   public static int equipmentEpoch(LocalPlayer player) {
      int slot = player.isAlive() && !player.isSpectator() && ClientModes.swordOwnsAttackInput(player) ? player.getInventory().getSelectedSlot() : -1;
      if (equipmentOwner != player || equipmentSlot != slot) {
         equipmentOwner = player;
         equipmentSlot = slot;
         equipmentEpoch++;
      }

      return equipmentEpoch;
   }

   public static CloverUnrealSword.Start start(Player player) {
      CloverUnrealSword.Start state = CloverUnrealSword.start(player);
      return player instanceof LocalPlayer local ? state.forEquipment(equipmentEpoch(local)) : state;
   }

   @Nullable
   public static ComboOneChain.Phase phase(Player player, double gameTick) {
      return CloverUnrealSword.held(player) && player.isAlive() && !player.isSpectator() ? displayed(player, gameTick).phase(gameTick) : null;
   }

   public static CloverUnrealSword.Start displayed(Player player, double now) {
      CloverUnrealSword.Start start = start(player);
      if (start.queued() && now >= start.handoffTick()) {
         return start.bufferedAt(player);
      } else {
         return start.released() ? CloverUnrealSword.Start.NONE : start;
      }
   }

   public static float startYaw(int entityId) {
      ClientLevel level = Minecraft.getInstance().level;
      return level != null && level.getEntity(entityId) instanceof Player player ? start(player).yaw() : 0.0F;
   }

   public static float bodyYaw(int entityId, float partialTick) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && level.getEntity(entityId) instanceof Player player) {
         double var6 = (double)level.getGameTime() + partialTick;
         return displayed(player, var6).bodyYaw(var6);
      } else {
         return 0.0F;
      }
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(ClientComboOne::tick);
   }

   private static void tick(Post event) {
      Minecraft mc = Minecraft.getInstance();
      if (!mc.isPaused()) {
         LocalPlayer player = mc.player;
         CloverUnrealSword.Start start = player == null ? CloverUnrealSword.Start.NONE : start(player);
         if (player != null && player.isAlive() && CloverUnrealSword.held(player) && start.tick() >= 0L) {
            long targetTick = player.level().getGameTime() + 1L;
            if (!start.released()) {
               boolean awaitingConfirmation = start.queued()
                  && targetTick >= start.handoffTick()
                  && last.strikeTick() == start.handoffTick()
                  && last.strike() == ComboOneChain.next(start.strike())
                  && last.equipmentEpoch() == start.equipmentEpoch()
                  && last.strained() == start.queuedStrained();
               boolean newOrigin = Math.abs(last.x() - start.x()) > 1.0E-5 || Math.abs(last.z() - start.z()) > 1.0E-5;
               if (owner == player && prediction != null && (awaitingConfirmation || last.sameStroke(start) && !newOrigin)) {
                  if (!awaitingConfirmation) {
                     last = start;
                  }
               } else {
                  owner = player;
                  last = start;
                  prediction = new CloverUnrealSword.Travel(player, start);
                  player.move(MoverType.SELF, new Vec3(start.x() - player.getX(), 0.0, start.z() - player.getZ()));
               }

               if (!awaitingConfirmation && start.queued() && targetTick >= start.handoffTick()) {
                  prediction.advanceToHandoff();
                  last = start.bufferedAt(player);
                  prediction = new CloverUnrealSword.Travel(player, last);
               }

               prediction.advance(targetTick);
            } else if (start.queued() && targetTick >= start.handoffTick()) {
               if (last.strikeTick() != start.handoffTick() || owner != player) {
                  owner = player;
                  last = start.bufferedAt(player);
                  prediction = new CloverUnrealSword.Travel(player, last);
               }

               prediction.advance(targetTick);
            }
         } else {
            owner = null;
            prediction = null;
            last = CloverUnrealSword.Start.NONE;
            if (player == null) {
               equipmentOwner = null;
            }
         }
      }
   }
}
