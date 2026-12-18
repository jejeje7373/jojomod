package com.blockclover.combat;

import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public final class FootstepSurfaceRules {
   public static final List<String> SURFACE_KEYS = List.of(
      "grass_run1", "grass_run2", "grass_run3", "grass_run4", "dirt1", "dirt2", "dirt3", "dirt4", "dirt_run1", "dirt_run2", "dirt_run3", "dirt_run4"
   );
   private static final int VARIANTS = 4;
   private static final Set<String> GRASS_STEP_PATHS = Set.of(
      "block.grass.step",
      "block.wet_grass.step",
      "block.moss.step",
      "block.moss_carpet.step",
      "block.azalea.step",
      "block.azalea_leaves.step",
      "block.flowering_azalea.step",
      "block.cherry_leaves.step",
      "block.cherry_sapling.step",
      "block.leaf_litter.step",
      "block.pink_petals.step",
      "block.vine.step",
      "block.cave_vines.step",
      "block.weeping_vines.step",
      "block.big_dripleaf.step",
      "block.small_dripleaf.step",
      "block.spore_blossom.step",
      "block.nether_sprouts.step",
      "block.roots.step",
      "block.hanging_roots.step",
      "block.fungus.step",
      "block.wart_block.step"
   );

   private FootstepSurfaceRules() {
   }

   public static FootstepSurfaceRules.Surface classify(@Nullable String stepSoundPath) {
      return stepSoundPath != null && GRASS_STEP_PATHS.contains(stepSoundPath) ? FootstepSurfaceRules.Surface.GRASS : FootstepSurfaceRules.Surface.DIRT;
   }

   public static String recordingKey(FootstepSurfaceRules.Surface surface, boolean running, int stepIndex) {
      int slot = Math.floorMod(stepIndex, 4) + 1;

      return switch (surface) {
         case GRASS -> (running ? "grass_run" : "grass") + slot;
         case DIRT -> (running ? "dirt_run" : "dirt") + slot;
      };
   }

   public static int stepIndex(@Nullable String recording) {
      if (recording != null && !recording.isEmpty()) {
         char last = recording.charAt(recording.length() - 1);
         return last >= 49 && last <= 52 ? last - 49 : 0;
      } else {
         return 0;
      }
   }

   public static String eventPath(String recordingKey, boolean owner) {
      String family = recordingKey.startsWith("grass") && !recordingKey.startsWith("grass_run") ? "greatsword/" : "footstep/";
      return family + (owner ? "player/" : "") + recordingKey;
   }

   public static enum Surface {
      GRASS,
      DIRT;
   }
}
