package net.samuel.softandwet.util;

import dev.architectury.event.events.common.TickEvent;
import dev.architectury.networking.NetworkManager;
import io.netty.buffer.Unpooled;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.samuel.softandwet.common.BubbleKind;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;
import net.samuel.softandwet.common.stand.SoftAndWetStandEntity;
import net.samuel.softandwet.registry.SoftAndWetRegistries;

public final class PlunderPlayerState {
   private static final Map<UUID, PlunderPlayerState.PendingCast> PENDING = new HashMap<>();

   private PlunderPlayerState() {
   }

   public static void init() {
      TickEvent.SERVER_POST.register(PlunderPlayerState::tick);
   }

   public static BubbleKind selected(LivingEntity player) {
      return player instanceof PlunderPlayerData data ? BubbleKind.byId(data.saw$getBubbleKind()) : BubbleKind.UTILITY;
   }

   public static void remember(ServerPlayer player, BubbleKind kind) {
      ((PlunderPlayerData)player).saw$setBubbleKind(kind.ordinal());
      sync(player);
   }

   public static void select(ServerPlayer player, BubbleKind kind) {
      if (SpinSoftAndWetSwapHandler.isSoftAndWetType(JComponentPlatformUtils.getStandComponent(player).getType())) {
         if (JUtils.getStand(player) instanceof SoftAndWetStandEntity stand) {
            stand.selectBubbleKind(kind);
         } else {
            remember(player, kind);
         }
      }
   }

   public static void sync(ServerPlayer player) {
      FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
      buffer.writeVarInt(selected(player).ordinal());
      NetworkManager.sendToPlayer(player, SoftAndWetNetworking.S2C_PLUNDER_SELECTION, buffer);
      ((PlunderPlayerData)player).saw$setSelectionSynced(true);
   }

   public static boolean handlesUnSummoned(ServerPlayer player) {
      return ((PlunderPlayerData)player).saw$useWithoutStand()
         && JUtils.getStand(player) == null
         && SpinSoftAndWetSwapHandler.isSoftAndWetType(JComponentPlatformUtils.getStandComponent(player).getType());
   }

   public static boolean castWithoutStand(ServerPlayer player) {
      if (handlesUnSummoned(player)
         && player.isAlive()
         && !player.isSpectator()
         && !player.hasEffect((MobEffect)JStatusRegistry.DAZED.get())
         && !JUtils.isAffectedByTimeStop(player)) {
         CommonCooldownsComponent cooldowns = JComponentPlatformUtils.getCooldowns(player);
         CooldownType cooldown = MoveClass.SPECIAL1.getDefaultCooldownType();
         if (cooldowns.getCooldown(cooldown) > 0) {
            return false;
         } else if (selected(player) == BubbleKind.COLLECT && !SoftAndWetBubbleEntity.hasCollectCapacity(player)) {
            return false;
         } else {
            cooldowns.setCooldown(cooldown, 80);
            boolean goBeyond = JComponentPlatformUtils.getStandComponent(player).getType() == SoftAndWetRegistries.SOFT_AND_WET_GO_BEYOND.get();
            PENDING.put(
               player.getUUID(),
               new PlunderPlayerState.PendingCast(
                  player.level().getGameTime() + 4L, player.level().dimension().location().toString(), selected(player), goBeyond
               )
            );
            SoftAndWetNetworking.playPlayerAnimation(player, "saw.pl", 20);
            PositionalSounds.play(player, goBeyond ? SoftAndWetRegistries.GUIDED_BUBBLE_SOUND : SoftAndWetRegistries.PLUNDER_SOUND);
            return true;
         }
      } else {
         return false;
      }
   }

   public static void cancelPending(ServerPlayer player) {
      PENDING.remove(player.getUUID());
   }

   private static void tick(MinecraftServer server) {
      for (ServerPlayer player : server.getPlayerList().getPlayers()) {
         if (!((PlunderPlayerData)player).saw$selectionSynced()) {
            sync(player);
         }

         PlunderPlayerState.PendingCast cast = PENDING.get(player.getUUID());
         if (cast != null && player.level().getGameTime() >= cast.at()) {
            PENDING.remove(player.getUUID());
            if (player.isAlive()
               && player.level().dimension().location().toString().equals(cast.dimension())
               && SpinSoftAndWetSwapHandler.isSoftAndWetType(JComponentPlatformUtils.getStandComponent(player).getType())
               && JComponentPlatformUtils.getStandComponent(player).getType() == SoftAndWetRegistries.SOFT_AND_WET_GO_BEYOND.get() == cast.goBeyond()
               && !player.hasEffect((MobEffect)JStatusRegistry.DAZED.get())) {
               SoftAndWetStandEntity actor = new SoftAndWetStandEntity(
                  cast.goBeyond() ? (StandType)SoftAndWetRegistries.SOFT_AND_WET_GO_BEYOND.get() : (StandType)SoftAndWetRegistries.SOFT_AND_WET.get(),
                  player.level()
               );
               actor.setUser(player);
               actor.setSelectedBubbleKind(cast.kind());
               if (cast.goBeyond()) {
                  actor.fireGuidedBubble(player);
               } else {
                  actor.performPlunder(player);
               }
            }
         }
      }

      PENDING.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
   }

   private static record PendingCast(long at, String dimension, BubbleKind kind, boolean goBeyond) {
   }
}
