package com.blockclover.appearance;

import com.blockclover.economy.OutfitShop;
import com.blockclover.economy.Wallet;
import com.blockclover.encounter.FightTracking;
import com.blockclover.network.AppearanceSyncPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.squad.PlayerSquad;
import com.blockclover.squad.Squads;
import com.blockclover.stats.CloverRaceRoll;
import com.blockclover.stats.CloverStats;
import java.util.List;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

public final class CloverAppearances {
   private CloverAppearances() {
   }

   public static CloverAppearance stored(Player player) {
      return storedLook(player);
   }

   private static CloverAppearance storedLook(Entity subject) {
      CloverAppearance look = (CloverAppearance)subject.getExistingDataOrNull(CloverAttachments.PLAYER_APPEARANCE);
      return look != null && !look.equals(CloverAppearance.UNSET) ? look : CloverAppearanceRules.defaults();
   }

   public static CloverAppearance effective(Player player) {
      return CloverAppearanceRules.effective(stored(player));
   }

   public static CloverAppearanceRules.Result choose(ServerPlayer player, List<CloverAppearanceRules.Choice> choices) {
      CloverAppearanceRules.Result result = CloverAppearanceRules.check(choices);
      if (result == CloverAppearanceRules.Result.OK) {
         set(player, CloverAppearanceRules.apply(stored(player), choices));
      }

      return result;
   }

   public static Customization.Answer customize(ServerPlayer player, List<CloverAppearanceRules.Choice> picks) {
      int stage = CloverRaceRoll.stage(player);
      if (stage != -1 && stage != 3) {
         return Customization.Answer.REFUSED_LOCKED;
      } else {
         String mode = stage == 3 ? "edit" : "start";
         Customization offered = Customization.get();
         Customization.Answer answer = offered.verify(mode, stored(player), picks, OutfitShop.get().wearable(Wallet.state(player).owned()));
         if (answer == Customization.Answer.OK) {
            set(player, offered.apply(mode, stored(player), picks));
            if (mode.equals("start")) {
               CloverRaceRoll.customized(player);
            }
         }

         return answer;
      }
   }

   public static void reset(ServerPlayer player) {
      CloverAppearance previous = stored(player);
      player.removeData(CloverAttachments.PLAYER_APPEARANCE);
      if (!previous.equals(CloverAppearanceRules.defaults())) {
         raceChanged(player);
      }
   }

   public static boolean set(ServerPlayer player, CloverAppearance look) {
      if (look.equals(player.getExistingDataOrNull(CloverAttachments.PLAYER_APPEARANCE))) {
         return false;
      } else {
         boolean changed = !look.equals(stored(player));
         player.setData(CloverAttachments.PLAYER_APPEARANCE, look);
         if (changed) {
            raceChanged(player);
         }

         return changed;
      }
   }

   public static void setLook(Avatar avatar, CloverAppearance look) {
      if (avatar instanceof ServerPlayer player) {
         set(player, look);
      } else if (!avatar.hasData(CloverAttachments.PLAYER_APPEARANCE) || !look.equals(avatar.getData(CloverAttachments.PLAYER_APPEARANCE))) {
         avatar.setData(CloverAttachments.PLAYER_APPEARANCE, look);
         PacketDistributor.sendToPlayersTrackingEntity(avatar, sync(avatar), new CustomPacketPayload[0]);
      }
   }

   public static CloverAppearance rolled(int seed) {
      return CloverAppearance.of(1, CloverAppearanceRules.roll(AppearanceCatalog.get().fields(), seed));
   }

   public static void sendTo(ServerPlayer receiver, Entity subject) {
      PacketDistributor.sendToPlayer(receiver, sync(subject), new CustomPacketPayload[0]);
   }

   public static boolean hasLook(Entity entity) {
      return entity instanceof Player || entity instanceof Avatar && entity.hasData(CloverAttachments.PLAYER_APPEARANCE);
   }

   public static void raceChanged(ServerPlayer player) {
      FightTracking.appearanceChanged(player);
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, sync(player), new CustomPacketPayload[0]);
      PlayerPortraits.syncIfChanged(player);
   }

   private static AppearanceSyncPayload sync(Entity subject) {
      String race = subject instanceof Player player ? CloverStats.stats(player).race() : null;
      PlayerSquad squad = subject instanceof Player playerx ? Squads.get(playerx) : PlayerSquad.NONE;
      return new AppearanceSyncPayload(subject.getUUID(), storedLook(subject), race != null && race.length() <= 32 ? race : "", squad.squad(), squad.showRobe());
   }

   public static boolean tryRequest(ServerPlayer player) {
      return ((CloverAppearances.RequestLimit)player.getData(CloverAttachments.APPEARANCE_LIMIT)).allow(player.level().getServer().getTickCount());
   }

   public static final class RequestLimit {
      private long lastTick = Long.MIN_VALUE;
      private boolean busySent;

      public boolean allow(long now) {
         if (CloverAppearanceRules.rateLimited(this.lastTick, now)) {
            return false;
         } else {
            this.lastTick = now;
            this.busySent = false;
            return true;
         }
      }

      public boolean shouldSendBusy() {
         if (this.busySent) {
            return false;
         } else {
            this.busySent = true;
            return true;
         }
      }

      public void markBusySent() {
         this.busySent = true;
      }
   }
}
