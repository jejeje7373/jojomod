package com.blockclover.cutscene;

import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestEvents;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.worldgen.HageWorld;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

public final class HageOverlookCutscene {
   public static final String WATCHED_FLAG = "prelude.overlook.watched";
   public static final String SCENE = "skull_reveal";
   public static final String QUEST = "prelude/apr_water";
   public static final String STEP = "skull";
   private static final String LEGACY_RETURN_TAG = "blockclover_overlook_return";
   private static final String LEGACY_PINNED_TAG = "blockclover_overlook_pinned";
   private static final double OVERLOOK_TRIGGER_RANGE = 20.0;
   private static final int REOFFER_DELAY_TICKS = 60;
   private static final Map<UUID, Long> REOFFER = new HashMap<>();
   private static boolean registered;

   private HageOverlookCutscene() {
   }

   public static void register() {
      if (!registered) {
         registered = true;
         SceneCamera.register();
         QuestEvents.onChanged((player, state) -> {
            if (!active(player) && !state.flags.getOrDefault("prelude.overlook.watched", false)) {
               if (stepCurrent(player) && nearOverlook(player)) {
                  start(player, false, false);
               }
            }
         });
         SceneCamera.onEnd((player, scene, reason, preview) -> {
            if ("skull_reveal".equals(scene) && !preview && reason == SceneCamera.Reason.FINISH) {
               QuestState state = QuestService.state(player);
               if (state != null && !state.flags.getOrDefault("prelude.overlook.watched", false)) {
                  state.flags.put("prelude.overlook.watched", true);
                  QuestService.saveSiteState(player);
               }
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer p) {
               recoverLegacyTags(p);
               SceneMarker stale = SceneCamera.loginCheck(p);
               if (stale != null && "skull_reveal".equals(stale.scene()) && "prelude/apr_water#skull".equals(stale.questStep())) {
                  REOFFER.put(p.getUUID(), p.level().getGameTime() + 60L);
               }
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> REOFFER.remove(e.getEntity().getUUID()));
         NeoForge.EVENT_BUS.addListener(e -> reoffer(e.getServer()));
         NeoForge.EVENT_BUS.addListener(e -> REOFFER.clear());
      }
   }

   public static boolean active(ServerPlayer player) {
      return SceneCamera.active(player);
   }

   public static boolean active(UUID playerId) {
      return SceneCamera.active(playerId);
   }

   public static boolean stepCurrent(ServerPlayer player) {
      QuestState state = QuestService.state(player);
      QuestData data = QuestLoader.data();
      if (state != null && data != null && QuestRules.isActive(state, "prelude/apr_water")) {
         QuestData.Step step = QuestRules.currentStep(data, state, "prelude/apr_water");
         return step != null && "skull".equals(step.id);
      } else {
         return false;
      }
   }

   public static boolean nearOverlook(ServerPlayer player) {
      if (player.level().dimension() != HageWorld.LEVEL) {
         return false;
      } else {
         Vec3 overlook = SiteGround.place(player.level(), "overlook");
         Vec3 center = overlook != null ? overlook : HageOverlookCutsceneData.scene("skull_reveal").origin;
         return center.subtract(player.position()).horizontalDistance() <= 20.0;
      }
   }

   public static boolean start(ServerPlayer player, boolean preview) {
      return start(player, preview, preview || watched(player));
   }

   private static boolean watched(ServerPlayer player) {
      QuestState state = QuestService.state(player);
      return state != null && state.flags.getOrDefault("prelude.overlook.watched", false);
   }

   public static boolean start(ServerPlayer player, boolean preview, boolean skippable) {
      if (player.level().dimension() != HageWorld.LEVEL) {
         return false;
      } else {
         return !CloverCeremony.storyActive(player) && !RevchiAmbushCutscene.active(player)
            ? SceneCamera.start(
               player,
               "skull_reveal",
               preview || skippable,
               preview,
               preview ? "" : "prelude/apr_water#skull",
               preview ? p -> true : (skippable ? HageOverlookCutscene::nearOverlook : p -> !watched(p) && nearOverlook(p))
            )
            : false;
      }
   }

   public static boolean cancel(ServerPlayer player) {
      return SceneCamera.skip(player);
   }

   public static boolean stopCommand(ServerPlayer player) {
      return SceneCamera.end(player, SceneCamera.Reason.COMMAND);
   }

   private static void reoffer(MinecraftServer server) {
      if (!REOFFER.isEmpty()) {
         for (Entry<UUID, Long> entry : List.copyOf(REOFFER.entrySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(entry.getKey());
            if (p == null) {
               REOFFER.remove(entry.getKey());
            } else if (p.level().getGameTime() >= entry.getValue()) {
               REOFFER.remove(entry.getKey());
               QuestState state = QuestService.state(p);
               boolean watched = state != null && state.flags.getOrDefault("prelude.overlook.watched", false);
               if (!watched && !active(p) && stepCurrent(p) && nearOverlook(p)) {
                  start(p, false, false);
               }
            }
         }
      }
   }

   private static void recoverLegacyTags(ServerPlayer player) {
      if (player.getPersistentData().getBooleanOr("blockclover_overlook_pinned", false)) {
         player.getPersistentData().remove("blockclover_overlook_pinned");
         player.setNoGravity(false);
      }

      if (player.getPersistentData().contains("blockclover_overlook_return")) {
         CompoundTag tag = player.getPersistentData().getCompoundOrEmpty("blockclover_overlook_return");
         player.getPersistentData().remove("blockclover_overlook_return");
         player.setNoGravity(false);
         player.setInvisible(false);
         player.setInvulnerable(false);
         ServerLevel hage = player.level().getServer().getLevel(HageWorld.LEVEL);
         if (hage != null && tag.contains("x")) {
            player.teleportTo(
               hage,
               tag.getDoubleOr("x", HageOverlookCutsceneData.get().origin.x),
               tag.getDoubleOr("y", HageOverlookCutsceneData.get().origin.y),
               tag.getDoubleOr("z", HageOverlookCutsceneData.get().origin.z),
               Set.of(),
               tag.getFloatOr("yaw", 90.0F),
               tag.getFloatOr("pitch", 0.0F),
               true
            );
         }
      }
   }
}
