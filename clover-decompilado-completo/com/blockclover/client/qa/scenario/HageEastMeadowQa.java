package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.worldgen.HageWorldData;
import com.blockclover.worldgen.HageWorldgen;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;

final class HageEastMeadowQa {
   private HageEastMeadowQa() {
   }

   static void check(Minecraft mc, ClientAudit.Script script, String side, int z0, int z1, int islandX, int islandZ, int expectedFans) {
      HageWorldData terrain = HageWorldgen.baked().join().data;
      int fans = 0;
      int atlasFans = 0;
      int grasses = 0;
      int missing = 0;
      int grain = 0;

      for (int z = z0; z <= z1; z++) {
         for (int x = -336; x <= -306; x++) {
            BlockPos soil = new BlockPos(x, terrain.top(terrain.index(x, z)), z);
            BlockState state = mc.level.getBlockState(soil);
            List<BakedQuad> quads = HageSurfaceQa.quads(mc, soil, Direction.UP, true);
            if (state.isAir() || quads.isEmpty()) {
               missing++;
            }

            if (quads.stream().anyMatch(q -> q.materialInfo().sprite().contents().name().getPath().startsWith("block/hage_world/grain_"))) {
               grain++;
            }

            BlockPos above = soil.above();
            Identifier plant = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(above).getBlock());
            if (plant.getNamespace().equals("blockclover") && (plant.getPath().equals("hage_meadow_grass") || plant.getPath().startsWith("hage_meadow_grass_"))
               )
             {
               fans++;
               if (HageSurfaceQa.quads(mc, above, null, true)
                  .stream()
                  .anyMatch(q -> q.materialInfo().sprite().contents().name().getPath().startsWith("block/hage_world/blades_"))) {
                  atlasFans++;
               }
            }

            if (BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().contains("grass")) {
               grasses++;
            }
         }
      }

      HageQa.result(
         script,
         side + "_meadow_coverage",
         fans == expectedFans && atlasFans == fans,
         fans
            + " native blade clumps across 713 columns with "
            + atlasFans
            + " animated blade models, "
            + expectedFans
            + " authored clumps and "
            + grasses
            + " grass surfaces"
      );
      HageQa.result(
         script, side + "_meadow_exposed_ground", missing == 0, missing + " missing ground faces, " + grain + " custom grain faces across 713 columns"
      );
      BlockPos island = new BlockPos(islandX, terrain.top(terrain.index(islandX, islandZ)), islandZ);
      Identifier key = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(island).getBlock());
      HageQa.result(
         script,
         side + "_dirt_island_rejoins_field",
         key.getNamespace().equals("blockclover") && key.getPath().contains("grass"),
         island.toShortString() + " " + key
      );
      if (side.equals("north")) {
         checkBand(mc, script, side, -13, -337, -325, -319);
         checkBand(mc, script, side, -7, -335, -327, -319);
      } else {
         checkBand(mc, script, side, 31, -333, -329, -296);
         checkBand(mc, script, side, 43, -300, -299, -298);
      }
   }

   private static void checkBand(Minecraft mc, ClientAudit.Script script, String side, int z, int west, int inside, int east) {
      HageWorldData terrain = HageWorldgen.baked().join().data;
      int[] positions = new int[]{west - 1, west, inside, east, east + 1};
      BakedQuad[] tops = new BakedQuad[positions.length];
      int grains = 0;

      for (int i = 0; i < positions.length; i++) {
         int x = positions[i];
         BlockPos pos = new BlockPos(x, terrain.top(terrain.index(x, z)), z);
         List<BakedQuad> faces = HageSurfaceQa.quads(mc, pos, Direction.UP, true);
         if (!faces.isEmpty()) {
            tops[i] = faces.getFirst();
            if (tops[i].materialInfo().sprite().contents().name().getPath().startsWith("block/hage_world/grain_")) {
               grains++;
            }
         }
      }

      HageQa.result(
         script,
         side + "_former_tint_boundary_z" + z,
         grains == 5 && sharedEdge(tops[0], tops[1]) && sharedEdge(tops[3], tops[4]),
         grains + "/5 authored grain samples, paired boundary colors " + sharedEdge(tops[0], tops[1]) + " west / " + sharedEdge(tops[3], tops[4]) + " east"
      );
   }

   private static boolean sharedEdge(BakedQuad west, BakedQuad east) {
      if (west != null && east != null) {
         int[] a = HageSurfaceQa.cornerColours(west);
         int[] b = HageSurfaceQa.cornerColours(east);
         return a[1] == b[0] && a[3] == b[2];
      } else {
         return false;
      }
   }
}
