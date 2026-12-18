package com.blockclover.release;

import com.blockclover.BlockClover;
import com.blockclover.worldgen.HageWorld;
import java.io.BufferedReader;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jspecify.annotations.Nullable;

final class ReleaseLoader extends SimplePreparableReloadListener<ReleaseRoadmap> {
   @Nullable
   protected ReleaseRoadmap prepare(ResourceManager resources, ProfilerFiller profiler) {
      try {
         ReleaseRoadmap var9;
         try (BufferedReader input = resources.openAsReader(BlockClover.id("release/roadmap.json"))) {
            ReleaseRoadmap roadmap = ReleaseRoadmap.read(input);
            double x = HageWorld.SPAWN_X + 0.5;
            double z = HageWorld.SPAWN_Z + 0.5;
            if (!ReleaseRoadmap.covers(roadmap.areas(1), x - 10.0, z - 10.0, x + 10.0, z + 10.0)) {
               throw new IllegalArgumentException("Hage must include ten blocks around the church spawn");
            }

            var9 = roadmap;
         }

         return var9;
      } catch (Exception var12) {
         BlockClover.LOGGER.error("Release roadmap rejected, retaining the last valid stage data", var12);
         return null;
      }
   }

   protected void apply(@Nullable ReleaseRoadmap data, ResourceManager resources, ProfilerFiller profiler) {
      if (data != null) {
         ReleaseGate.install(data);
      }
   }
}
