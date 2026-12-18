package com.blockclover.release;

import com.blockclover.BlockClover;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class ReleaseGate {
   private static final Map<UUID, ReleaseSyncPayload> SENT = new HashMap<>();
   private static final Map<UUID, Integer> LAST_NOTICE = new HashMap<>();
   private static ReleaseGate.Policy policy = ReleaseGate.Policy.of(ReleaseRoadmap.DEFAULT, "hage");
   private static boolean qaTraveler;

   private ReleaseGate() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(event -> event.addListener(BlockClover.id("release_roadmap"), new ReleaseLoader()));
      NeoForge.EVENT_BUS.addListener(event -> {
         String setting = CloverServerConfig.releaseStage();
         if (!policy.setting.equals(setting)) {
            policy = ReleaseGate.Policy.of(policy.roadmap, setting);
            event.getServer().getPlayerList().getPlayers().forEach(player -> sync(player, false));
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> join(event));
      NeoForge.EVENT_BUS.addListener(event -> join(event));
      NeoForge.EVENT_BUS.addListener(event -> join(event));
      NeoForge.EVENT_BUS.addListener(event -> {
         SENT.remove(event.getEntity().getUUID());
         LAST_NOTICE.remove(event.getEntity().getUUID());
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getEntity() instanceof ServerPlayer player && (player.tickCount + player.getId()) % 10 == 0) {
            sync(player, false);
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         SENT.clear();
         LAST_NOTICE.clear();
         policy = ReleaseGate.Policy.of(ReleaseRoadmap.DEFAULT, "hage");
         qaTraveler = false;
      });
      ReleaseBoundary.register();
   }

   static void install(ReleaseRoadmap data) {
      policy = ReleaseGate.Policy.of(data, CloverServerConfig.releaseStage());
   }

   private static void join(PlayerEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         sync(player, true);
      }
   }

   private static void sync(ServerPlayer player, boolean force) {
      ReleaseSyncPayload view = view(player);
      ReleaseSyncPayload previous = SENT.get(player.getUUID());
      if (force || previous != view) {
         SENT.put(player.getUUID(), view);
         PacketDistributor.sendToPlayer(player, view, new CustomPacketPayload[0]);
         if (!force && previous != null) {
            QuestService.releaseChanged(player);
         }
      }
   }

   public static void qaAsTraveler(boolean enabled) {
      if (FMLEnvironment.isProduction()) {
         throw new IllegalStateException("Development only");
      } else {
         qaTraveler = enabled;
      }
   }

   public static boolean bypass(ServerPlayer player) {
      return !FMLEnvironment.isProduction() ? !qaTraveler : player.level().getServer().getPlayerList().isOp(player.nameAndId());
   }

   public static ReleaseSyncPayload view(ServerPlayer player) {
      return bypass(player) ? policy.staff : policy.open;
   }

   public static int current(ServerPlayer player) {
      return view(player).stage();
   }

   public static int required(String questId) {
      return policy.roadmap.required(questId);
   }

   public static String gateKey(int currentStage) {
      List<ReleaseRoadmap.Stage> stages = policy.roadmap.stages();
      return stages.get(Math.clamp((long)currentStage, 1, stages.size()) - 1).notice();
   }

   public static boolean released(double x, double z) {
      return !FMLEnvironment.isProduction() && !qaTraveler || ReleaseRoadmap.contains(policy.open.areas(), x, z);
   }

   public static boolean allows(ServerPlayer player, double x, double z) {
      return released(x, z) || bypass(player);
   }

   public static boolean allows(ServerPlayer player, double west, double north, double east, double south) {
      return ReleaseRoadmap.covers(policy.open.areas(), west, north, east, south) || bypass(player);
   }

   public static void notice(ServerPlayer player) {
      int now = player.level().getServer().getTickCount();
      Integer last = LAST_NOTICE.get(player.getUUID());
      if (last == null || now - last >= 100) {
         LAST_NOTICE.put(player.getUUID(), now);
         String key = gateKey(policy.open.stage());
         QuestState.Notice notice = new QuestState.Notice("release_gate", key, null, null, null, null, 0L, 0);
         PacketDistributor.sendToPlayer(player, new QuestNoticesPayload(List.of(notice)), new CustomPacketPayload[0]);
      }
   }

   private record Policy(ReleaseRoadmap roadmap, String setting, ReleaseSyncPayload open, ReleaseSyncPayload staff) {
      static ReleaseGate.Policy of(ReleaseRoadmap data, String setting) {
         int stage = data.resolve(setting);
         if (!data.stages().get(stage - 1).id().equals(setting)) {
            BlockClover.LOGGER.warn("Unknown release.stage '{}', keeping only Hage open", setting);
         }

         return new ReleaseGate.Policy(
            data, setting, new ReleaseSyncPayload(stage, data.areas(stage)), new ReleaseSyncPayload(Integer.MAX_VALUE, data.areas(Integer.MAX_VALUE))
         );
      }
   }
}
