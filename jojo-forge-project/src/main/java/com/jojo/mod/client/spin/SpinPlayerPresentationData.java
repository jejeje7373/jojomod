package com.jojo.mod.client.spin;

import com.jojo.mod.client.stand.TuskClientData;
import com.jojo.mod.network.S2CSpinPlayerPresentationPacket;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class SpinPlayerPresentationData {
   private static final Map<UUID, SpinPlayerPresentationData.State> PLAYERS = new HashMap<>();

   private SpinPlayerPresentationData() {
   }

   public static void update(S2CSpinPlayerPresentationPacket packet) {
      if (packet != null && packet.playerUuid() != null) {
         PLAYERS.put(
            packet.playerUuid(),
            new SpinPlayerPresentationData.State(
               packet.spinUser(), clampGauge(packet.spinGauge()), packet.spinVisualGauge(), packet.tuskOwned(), packet.activeRightArm()
            )
         );
      }
   }

   public static boolean isSpinUser(Player player) {
      if (player == null) {
         return false;
      } else if (isLocalPlayer(player)) {
         return SpinClientData.isSpinUser();
      } else {
         SpinPlayerPresentationData.State state = PLAYERS.get(player.getUUID());
         return state != null && state.spinUser;
      }
   }

   public static int getSpinGauge(Player player) {
      if (player == null) {
         return 0;
      } else if (isLocalPlayer(player)) {
         return clampGauge(SpinClientData.getSpinGauge());
      } else {
         SpinPlayerPresentationData.State state = PLAYERS.get(player.getUUID());
         return state == null ? 0 : state.spinGauge;
      }
   }

   public static int getSpinVisualGauge(Player player) {
      if (player == null) {
         return 0;
      } else if (isLocalPlayer(player)) {
         return clampGauge(SpinClientData.getSpinVisualGauge());
      } else {
         SpinPlayerPresentationData.State state = PLAYERS.get(player.getUUID());
         return state == null ? 0 : clampGauge(state.spinVisualGauge & 32767);
      }
   }

   public static boolean isTuskOwned(Player player) {
      if (player == null) {
         return false;
      } else if (isLocalPlayer(player)) {
         return TuskClientData.isOwned();
      } else {
         SpinPlayerPresentationData.State state = PLAYERS.get(player.getUUID());
         return state != null && state.tuskOwned;
      }
   }

   public static boolean isActiveRightArm(Player player) {
      if (player == null) {
         return true;
      } else if (isLocalPlayer(player)) {
         return TuskClientData.isActiveRightArm();
      } else {
         SpinPlayerPresentationData.State state = PLAYERS.get(player.getUUID());
         return state == null || state.activeRightArm;
      }
   }

   @SubscribeEvent
   public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
      if (event.getLevel().isClientSide()) {
         Entity var2 = event.getEntity();
         if (var2 instanceof Player) {
            Player player = (Player)var2;
            PLAYERS.remove(player.getUUID());
            return;
         }
      }
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      PLAYERS.clear();
   }

   private static boolean isLocalPlayer(Player player) {
      return Minecraft.getInstance().player == player;
   }

   private static int clampGauge(int gauge) {
      return Math.max(0, Math.min(1000, gauge));
   }

   public static int getRightNails(Player var0) {
      if (var0 == null) {
         return 0;
      } else if (isLocalPlayer(var0)) {
         return TuskClientData.getRightNails();
      } else {
         SpinPlayerPresentationData.State var1 = PLAYERS.get(var0.getUUID());
         return var1 == null ? 5 : var1.spinVisualGauge >>> 16 & 15;
      }
   }

   public static int getLeftNails(Player var0) {
      if (var0 == null) {
         return 0;
      } else if (isLocalPlayer(var0)) {
         return TuskClientData.getLeftNails();
      } else {
         SpinPlayerPresentationData.State var1 = PLAYERS.get(var0.getUUID());
         return var1 == null ? 5 : var1.spinVisualGauge >>> 20 & 15;
      }
   }

   private static record State(boolean spinUser, int spinGauge, int spinVisualGauge, boolean tuskOwned, boolean activeRightArm) {
   }
}
