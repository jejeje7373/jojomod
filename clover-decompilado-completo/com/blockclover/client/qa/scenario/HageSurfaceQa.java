package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.registry.CloverBlocks;
import com.blockclover.worldgen.HageWorldData;
import com.blockclover.worldgen.HageWorldgen;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

final class HageSurfaceQa {
   private HageSurfaceQa() {
   }

   static void check(String view, Minecraft mc, ClientAudit.Script script) {
      if (view.equals("golden_meadow")) {
         BlockPos turf = new BlockPos(-40, 71, 125);
         checkFan(mc, script, turf.above(), 4);
         List<BakedQuad> up = quads(mc, turf, Direction.UP, true);
         boolean gradient = up.stream()
            .anyMatch(
               qx -> qx.materialInfo().sprite().contents().name().getPath().startsWith("block/hage_world/grain_")
                  && qx.bakedColors().color(0) != qx.bakedColors().color(2)
            );
         HageQa.result(script, "native_meadow_blend", gradient, "per-vertex turf exposure at " + turf.toShortString());
      } else if (view.equals("pasture_edge")) {
         checkFan(mc, script, new BlockPos(-30, 72, 133), 0);
         checkFan(mc, script, new BlockPos(-29, 72, 132), 3);
      } else if (view.equals("overgrown_meadow")) {
         HageWorldData data = HageWorldgen.baked().join().data;
         int planted = 0;
         int tall = 0;
         Block seedHeads = (Block)CloverBlocks.BY_ID.get("hage_meadow_grass_tall").get();

         for (int x = -36; x <= -22; x++) {
            for (int z = 115; z <= 129; z++) {
               BlockState plant = mc.level.getBlockState(new BlockPos(x, data.top(data.index(x, z)) + 1, z));
               if (!plant.isAir()) {
                  planted++;
               }

               if (plant.is(seedHeads)) {
                  tall++;
               }
            }
         }

         HageQa.result(
            script, "overgrown_pasture_coverage", planted == 225 && tall == 220, planted + " planted, " + tall + " tall clumps in the 15 by 15 pasture core"
         );
      } else if (view.equals("village_dirt")) {
         Block earth = (Block)CloverBlocks.BY_ID.get("hage_village_earth").get();
         HashSet<String> grains = new HashSet<>();
         boolean blended = false;
         HageWorldData data = HageWorldgen.baked().join().data;

         for (int x = -18; x <= 18; x++) {
            for (int z = -13; z <= 13; z++) {
               BlockPos pos = new BlockPos(x, data.top(data.index(x, z)), z);
               if (mc.level.getBlockState(pos).is(earth)) {
                  for (BakedQuad q : quads(mc, pos, Direction.UP, true)) {
                     String name = q.materialInfo().sprite().contents().name().getPath();
                     blended |= name.startsWith("block/hage_world/grain_");
                     grains.add(name.replace("block/hage_world/grain_", "block/"));
                  }
               }
            }
         }

         HageQa.result(
            script,
            "native_village_earth_grains",
            blended && grains.size() == 6 && grains.stream().allMatch(namex -> namex.startsWith("block/hage_village_earth_top")),
            grains.toString()
         );
      } else if (view.equals("tower_ascent")) {
         checkTowerStairs(mc, script);
      } else if (view.equals("church_tree_west")) {
         HageTreeMeshQa.checkLaundryTree(mc, script);
      } else if (view.equals("meadow_oak")) {
         HageTreeMeshQa.checkCrown(mc, script);
      } else if (view.equals("lane_join")) {
         BlockPos pos = new BlockPos(179, 106, -202);
         List<BakedQuad> paved = quads(mc, pos, Direction.UP, true);
         List<BakedQuad> original = quads(mc, pos, Direction.UP, false);
         boolean worn = !paved.isEmpty() && !original.isEmpty() && hasContact(paved.getFirst(), original.getFirst());
         HageQa.result(script, "native_paver_contact", worn, "soil edge and intact brick bond at " + pos.toShortString());
      }
   }

   private static void checkFan(Minecraft mc, ClientAudit.Script script, BlockPos pos, int species) {
      List<BakedQuad> grass = quads(mc, pos, null, true);
      List<BakedQuad> source = quads(mc, pos, null, false);
      boolean animated = false;
      if (!grass.isEmpty() && grass.size() == source.size()) {
         BakedQuad q = grass.getFirst();
         TextureAtlasSprite sprite = q.materialInfo().sprite();
         animated = sprite.contents().name().getPath().equals("block/hage_world/blades_" + species)
            && sprite.contents().isAnimated()
            && movesWithFixedRoots(q)
            && !q.position0().equals(source.getFirst().position0());
      }

      HageQa.result(script, "native_meadow_fan_" + species, animated, grass.size() + " transformed fan faces at " + pos.toShortString());
   }

   private static void checkTowerStairs(Minecraft mc, ClientAudit.Script script) {
      Block stairs = (Block)CloverBlocks.BY_ID.get("tower_brick_stairs").get();
      HageWorldData data = HageWorldgen.baked().join().data;
      int total = 0;
      int bad = 0;
      int[] rows = new int[29];

      for (int x = 36; x <= 92; x++) {
         for (int z = -187; z <= -78; z++) {
            int floor = data.top(data.index(x, z));
            BlockPos pos = new BlockPos(x, floor + 1, z);
            BlockState state = mc.level.getBlockState(pos);
            if (state.is(stairs)) {
               total++;
               if (floor >= 77 && floor < 106) {
                  rows[floor - 77]++;
               }

               Direction face = (Direction)state.getValue(BlockStateProperties.HORIZONTAL_FACING);
               BlockPos upper = pos.relative(face);
               BlockPos lower = pos.relative(face.getOpposite());
               if (face != Direction.NORTH && face != Direction.EAST
                  || !mc.level.getBlockState(upper).isFaceSturdy(mc.level, upper, Direction.UP)
                  || !mc.level.getBlockState(lower.below()).isFaceSturdy(mc.level, lower.below(), Direction.UP)
                  || !mc.level.getBlockState(lower).getCollisionShape(mc.level, lower).isEmpty()
                  || !mc.level.getBlockState(upper.above()).getCollisionShape(mc.level, upper.above()).isEmpty()) {
                  bad++;
               }
            }
         }
      }

      int rises = 0;

      for (int width : rows) {
         if (width >= 3) {
            rises++;
         }
      }

      HageQa.result(
         script,
         "tower_stair_landings",
         total == 137 && rises == 29 && bad == 0,
         total + " stairs, " + rises + " full-width rises, " + bad + " broken or obstructed landings"
      );
   }

   static List<BakedQuad> quads(Minecraft mc, BlockPos pos, @Nullable Direction side, boolean placed) {
      BlockState state = mc.level.getBlockState(pos);
      BlockStateModel model = mc.getModelManager().getBlockStateModelSet().get(state);
      ArrayList<BlockStateModelPart> parts = new ArrayList<>();
      model.collectParts((BlockAndTintGetter)(placed ? mc.level : BlockAndTintGetter.EMPTY), pos, state, RandomSource.create(state.getSeed(pos)), parts);
      return parts.stream().flatMap(part -> part.getQuads(side).stream()).toList();
   }

   static void checkEntranceTufts(Minecraft mc, ClientAudit.Script script) {
      HageWorldData data = HageWorldgen.baked().join().data;
      Block grass = (Block)CloverBlocks.BY_ID.get("hage_meadow_grass_low").get();
      int tufts = 0;

      for (int x = -363; x <= -341; x++) {
         for (int z = 43; z <= 62; z++) {
            BlockPos pos = new BlockPos(x, data.top(data.index(x, z)) + 1, z);
            if (mc.level.getBlockState(pos).is(grass)) {
               tufts++;
            }
         }
      }

      BlockPos sample = new BlockPos(-356, 67, 60);
      boolean tintedBlade = mc.level.getBlockState(sample).is(grass)
         && quads(mc, sample, null, true).stream().anyMatch(q -> q.materialInfo().sprite().contents().name().getPath().startsWith("block/hage_world/blades_"));
      HageQa.result(
         script,
         "entrance_meadow_tufts",
         tufts >= 92 && tintedBlade,
         tufts + "/460 columns carry low meadow grass, native blade atlas at " + sample.toShortString() + ": " + tintedBlade
      );
   }

   static void checkGroundEdge(Minecraft mc, ClientAudit.Script script, String name, BlockPos west, int eastRise) {
      BlockPos east = west.east().above(eastRise);
      List<BakedQuad> left = quads(mc, west, Direction.UP, true);
      List<BakedQuad> right = quads(mc, east, Direction.UP, true);
      if (!left.isEmpty() && !right.isEmpty()) {
         BakedQuad a = left.getFirst();
         BakedQuad b = right.getFirst();
         int[] ac = cornerColours(a);
         int[] bc = cornerColours(b);
         String grainA = a.materialInfo().sprite().contents().name().getPath();
         String grainB = b.materialInfo().sprite().contents().name().getPath();
         boolean mixed = Arrays.stream(ac).distinct().count() > 1L || Arrays.stream(bc).distinct().count() > 1L;
         HageQa.result(
            script,
            name,
            grainA.startsWith("block/hage_world/grain_")
               && grainB.startsWith("block/hage_world/grain_")
               && !mc.level.getBlockState(west).is(mc.level.getBlockState(east).getBlock())
               && mixed
               && ac[1] == bc[0]
               && ac[3] == bc[2],
            west.toShortString() + " " + grainA + " " + rgb(ac) + " to " + east.toShortString() + " " + grainB + " " + rgb(bc)
         );
      } else {
         script.fail(name + " missing surface at " + west + " or " + east);
      }
   }

   static int[] cornerColours(BakedQuad quad) {
      int[] colours = new int[4];

      for (int i = 0; i < 4; i++) {
         Vector3fc p = quad.position(i);
         colours[(p.x() > 0.5F ? 1 : 0) + (p.z() > 0.5F ? 2 : 0)] = quad.bakedColors().color(i);
      }

      return colours;
   }

   private static String rgb(int[] colours) {
      return Arrays.stream(colours).mapToObj(c -> String.format("#%06x", c & 16777215)).toList().toString();
   }

   private static int origin(BakedQuad quad, boolean horizontal) {
      TextureAtlasSprite sprite = quad.materialInfo().sprite();
      float value = Float.POSITIVE_INFINITY;

      for (int k = 0; k < 4; k++) {
         value = Math.min(value, horizontal ? UVPair.unpackU(quad.packedUV(k)) : UVPair.unpackV(quad.packedUV(k)));
      }

      return horizontal
         ? Math.round(sprite.contents().width() * (value - sprite.getU0()) / (sprite.getU1() - sprite.getU0()))
         : Math.round(sprite.contents().height() * (value - sprite.getV0()) / (sprite.getV1() - sprite.getV0()));
   }

   private static int visiblePixel(TextureAtlasSprite sprite, int frame, int x, int y) {
      int rgba = sprite.getPixelRGBA(frame, x, y);
      return rgba >>> 24 == 0 ? 0 : rgba;
   }

   private static boolean movesWithFixedRoots(BakedQuad q) {
      TextureAtlasSprite sprite = q.materialInfo().sprite();
      int ox = origin(q, true);
      int oy = origin(q, false);
      int changed = 0;

      for (int x = 0; x < 16; x++) {
         if (visiblePixel(sprite, 0, ox + x, oy + 15) != visiblePixel(sprite, 7, ox + x, oy + 15)) {
            return false;
         }

         for (int y = 0; y < 12; y++) {
            if (visiblePixel(sprite, 0, ox + x, oy + y) != visiblePixel(sprite, 7, ox + x, oy + y)) {
               changed++;
            }
         }
      }

      return changed > 0;
   }

   private static boolean hasContact(BakedQuad q, BakedQuad original) {
      TextureAtlasSprite sprite = q.materialInfo().sprite();
      if (!sprite.contents().name().getPath().startsWith("block/hage_world/paver_")) {
         return false;
      } else {
         int ox = origin(q, true);
         int oy = origin(q, false);
         int changed = 0;
         int same = 0;
         TextureAtlasSprite brick = original.materialInfo().sprite();

         for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
               if (sprite.getPixelRGBA(0, ox + x, oy + y) == brick.getPixelRGBA(0, x, y)) {
                  same++;
               } else {
                  changed++;
               }
            }
         }

         return same >= 64 && changed >= 16;
      }
   }
}
