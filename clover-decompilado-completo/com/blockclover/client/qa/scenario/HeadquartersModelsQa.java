package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

final class HeadquartersModelsQa {
   private static final Map<String, Map<String, HeadquartersModelsQa.Spec>> VARIANTS = specimens();

   private HeadquartersModelsQa() {
   }

   private static Map<String, Map<String, HeadquartersModelsQa.Spec>> specimens() {
      try {
         Map var1;
         try (InputStreamReader source = new InputStreamReader(
               Objects.requireNonNull(HeadquartersModelsQa.class.getResourceAsStream("/data/blockclover/qa/headquarters_variant_probes.json")),
               StandardCharsets.UTF_8
            )) {
            var1 = (Map)new Gson().fromJson(source, new TypeToken<Map<String, Map<String, HeadquartersModelsQa.Spec>>>() {});
         }

         return var1;
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }
   }

   static void variants(Minecraft mc, ClientAudit.Script script, String site) {
      for (Entry<String, HeadquartersModelsQa.Spec> pair : VARIANTS.get(site).entrySet()) {
         HeadquartersModelsQa.Spec s = pair.getValue();
         BlockPos pos = new BlockPos(s.pos[0], s.pos[1], s.pos[2]);
         BlockState state = mc.level.getBlockState(pos);
         long nativeSeed = state.getSeed(pos);
         long labSeed = pair.getKey().equals("vanilla") ? 107038380838084L : Mth.getSeed(s.local[0], s.local[1], s.local[2]);
         List<Long> placed = faces(mc, mc.level, pos, state, nativeSeed);
         List<Long> lab = faces(mc, BlockAndTintGetter.EMPTY, pos, state, labSeed);
         List<Long> ordinary = faces(mc, BlockAndTintGetter.EMPTY, pos, state, nativeSeed);
         BlockPos above = pos.atY(350);
         List<Long> clearPlaced = faces(mc, mc.level, above, state, state.getSeed(above));
         List<Long> clearOrdinary = faces(mc, BlockAndTintGetter.EMPTY, above, state, state.getSeed(above));
         HageQa.result(
            script,
            site + "_" + pair.getKey() + "_weighted_model",
            BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals(s.state)
               && !lab.isEmpty()
               && !lab.equals(ordinary)
               && placed.equals(lab)
               && clearPlaced.equals(clearOrdinary),
            pos.toShortString()
               + ", authored variant "
               + s.selected
               + ", native/world/target face hashes "
               + placed.hashCode()
               + "/"
               + ordinary.hashCode()
               + "/"
               + lab.hashCode()
         );
      }
   }

   private static List<Long> faces(Minecraft mc, BlockAndTintGetter view, BlockPos p, BlockState state, long seed) {
      BlockStateModel model = mc.getModelManager().getBlockStateModelSet().get(state);
      ArrayList<BlockStateModelPart> parts = new ArrayList<>();
      model.collectParts(view, p, state, RandomSource.create(seed), parts);
      List<Long> result = new ArrayList<>();

      for (Direction face : List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN)) {
         for (BlockStateModelPart part : parts) {
            for (BakedQuad q : part.getQuads(face)) {
               result.add((long)q.materialInfo().sprite().contents().name().hashCode());

               for (int k = 0; k < 4; k++) {
                  result.add(q.packedUV(k));
                  result.add((long)q.position(k).hashCode());
               }
            }
         }
      }

      return result;
   }

   static void grounds(Minecraft mc, ClientAudit.Script script, int[] origin) {
      HashSet<String> uvAreas = new HashSet<>();
      int[][] probes = new int[][]{{2484, 84, 1203}, {2483, 84, 1202}, {2439, 84, 1230}, {2403, 84, 1208}, {2427, 84, 1184}};
      String[] expected = new String[]{"bulls_forest_track", "bulls_leaf_mould", "bulls_buried_paver", "bulls_forest_track", "pass_flagstone"};

      for (int i = 0; i < probes.length; i++) {
         int[] xyz = probes[i];
         BlockPos p = new BlockPos(xyz[0], xyz[1], xyz[2]);
         List<BakedQuad> placed = HageSurfaceQa.quads(mc, p, Direction.UP, true);
         List<BakedQuad> inventory = HageSurfaceQa.quads(mc, p, Direction.UP, false);
         List<BakedQuad> side = HageSurfaceQa.quads(mc, p, Direction.EAST, true);
         BlockState state = mc.level.getBlockState(p);
         long sideSeed = i == 3 ? state.getSeed(p) : Mth.getSeed(p.getX() - origin[0], p.getY() - origin[1], p.getZ() - origin[2]);
         List<BakedQuad> baseSide = originalFace(mc, p, state, sideSeed, Direction.EAST);
         boolean ok = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(p).getBlock()).getPath().equals(expected[i])
            && !placed.isEmpty()
            && !inventory.isEmpty()
            && !side.isEmpty()
            && !baseSide.isEmpty();
         String description = "No native top or side";
         if (ok) {
            BakedQuad top = placed.getFirst();
            String sprite = top.materialInfo().sprite().contents().name().toString();
            String original = inventory.getFirst().materialInfo().sprite().contents().name().toString();
            boolean tile = sprite.startsWith("blockclover:block/squad_ground/tile_");
            List<BakedQuad> preservedTop = originalFace(mc, p, state, sideSeed, Direction.UP);
            ok = (
                  i == 4
                     ? !preservedTop.isEmpty() && top.materialInfo().sprite() == preservedTop.getFirst().materialInfo().sprite()
                     : tile && !sprite.equals(original)
               )
               && side.equals(baseSide);
            if (i < 4) {
               boolean colored = false;

               for (int v = 0; v < 4; v++) {
                  colored |= top.bakedColors().color(v) != -1;
               }

               ok &= colored == (i == 3);
            }

            if (i != 4) {
               uvAreas.add(sprite + "/" + top.packedUV(0) + "/" + top.packedUV(2));
            }

            description = p.toShortString() + " top=" + sprite + ", unplaced=" + original;
         }

         HageQa.result(script, "headquarters_ground_model_" + i, ok, description);
      }

      HageQa.result(script, "distinct_survey_and_buried_paver_tiles", uvAreas.size() == 4, uvAreas.toString());
   }

   private static List<BakedQuad> originalFace(Minecraft mc, BlockPos pos, BlockState state, long seed, Direction side) {
      BlockStateModel model = mc.getModelManager().getBlockStateModelSet().get(state);
      ArrayList<BlockStateModelPart> parts = new ArrayList<>();
      model.collectParts(BlockAndTintGetter.EMPTY, pos, state, RandomSource.create(seed), parts);
      return parts.stream().flatMap(part -> part.getQuads(side).stream()).toList();
   }

   private record Spec(int[] pos, int[] local, String state, int selected) {
   }
}
