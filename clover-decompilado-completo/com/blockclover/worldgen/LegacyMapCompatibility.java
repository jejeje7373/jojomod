package com.blockclover.worldgen;

import com.blockclover.registry.CloverAttachments;
import java.util.Set;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.jspecify.annotations.Nullable;

public final class LegacyMapCompatibility {
   private LegacyMapCompatibility() {
   }

   public static void markPhysicalGeneration(HageBaked baked, ChunkAccess chunk) {
      chunk.setData(CloverAttachments.CONTINENT_TERRAIN_V1, true);
      HeadquartersUpgrade.markGenerated(baked, chunk);
      CloverCapitalUpgrade.markGenerated(baked, chunk);
      CloverFirstDungeonUpgrade.markGenerated(baked, chunk);
      SaussyVillageUpgrade.markGenerated(baked, chunk);
      ContinentalOverhaulUpgrade.markGenerated(baked, chunk);
      if (HageWorld.inEasternExtension(chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ())) {
         chunk.setData(CloverAttachments.HAGE_EAST_BAKED, true);
      }
   }

   @Nullable
   public static String blockReason(Set<String> historical, ChunkAccess chunk) {
      ChunkPos pos = chunk.getPos();
      int cx = pos.x();
      int cz = pos.z();
      boolean continent = Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.CONTINENT_TERRAIN_V1));
      if (!continent) {
         if (!HageWorld.inRegion(pos.getMinBlockX(), pos.getMinBlockZ())) {
            return "occupied or unidentified terrain predates the continent";
         }

         if ((cx < -48 || cx >= 48)
            && !Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.HAGE_EAST_BAKED))
            && !Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.HAGE_DEMON_SKULL_V1))) {
            return "extension has no official generation receipt or pristine-void witness";
         }
      }

      HageBaked baked = HageWorldgen.baked().getNow(null);
      if (baked == null) {
         return "waiting for the historical terrain index";
      } else if (!continent && !historical.contains("blockclover:continent_terrain_v1") && baked.changesOldChunk(cx, cz)) {
         return "missing continental terrain predecessor";
      } else if (!historical.contains("blockclover:squad_headquarters_v1")
         && baked.headquarters.chunk(cx, cz) != null
         && !Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.SQUAD_HEADQUARTERS_V1))) {
         return "missing headquarters terrain predecessor";
      } else if (!historical.contains("blockclover:royal_capital_v1")
         && baked.affectsCapitalChunk(cx, cz)
         && !Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.ROYAL_CAPITAL_V1))) {
         return "missing capital terrain predecessor";
      } else if (!historical.contains("blockclover:first_dungeon_v1") && baked.firstDungeon.affectsChunk(cx, cz) && !CloverFirstDungeonUpgrade.isApplied(chunk)
         )
       {
         return "missing frontier dungeon predecessor";
      } else if (!historical.contains("blockclover:saussy_village_v1") && baked.saussy.affectsChunk(cx, cz) && !SaussyVillageUpgrade.isApplied(chunk)) {
         return "missing Saussy terrain predecessor";
      } else {
         return !historical.contains("blockclover:continent_overhaul_v1")
               && baked.wonders.affectsChunk(cx, cz)
               && !ContinentalOverhaulUpgrade.isProtectedOrBuilt(baked, cx, cz)
               && !ContinentalOverhaulUpgrade.isApplied(chunk)
            ? "missing continental wonder predecessor"
            : null;
      }
   }
}
