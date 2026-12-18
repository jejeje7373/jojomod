package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.HageCopperFloorUpgrade;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

public final class HageCopperFloorScenario {
   private HageCopperFloorScenario() {
   }

   public static void addSteps(ClientAudit.Script script) {
      Class<ClientAudit.InGame> game = ClientAudit.InGame.class;
      Vec3 eye = new Vec3(1363.5, 123.7, -90.5);
      Vec3 towards = new Vec3(1359.0, 109.7, -77.0).subtract(eye);
      script.action("copper_floor_visit", game, 1.0F, (mc, s) -> {
         mc.options.fov().set(76);
         float yaw = (float)Math.toDegrees(Math.atan2(-towards.x, towards.z));
         float pitch = (float)(-Math.toDegrees(Math.atan2(towards.y, towards.horizontalDistance())));
         HageQa.teleport(mc, eye.x, eye.y - 1.62, eye.z, yaw, pitch, GameType.SPECTATOR);
      });
      script.waitFor("copper_floor_settled", game, 0.5F, 90.0F, HageQa.settled(eye.x, eye.z, 6));
      script.capture("copperroot_floor", game, 0.5F);
      script.action("copper_floor_persistence", game, 0.0F, HageCopperFloorScenario::inspect);
   }

   private static void inspect(Minecraft mc, ClientAudit.Script script) throws Exception {
      String resource = "/data/blockclover/hage/upgrades/copperroot_floor_v1.json";
      List<BlockPos> points = new ArrayList<>();
      List<Block> expected = new ArrayList<>();

      try (InputStreamReader reader = new InputStreamReader(
            Objects.requireNonNull(HageCopperFloorScenario.class.getResourceAsStream(resource)), StandardCharsets.UTF_8
         )) {
         JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
         JsonArray palette = json.getAsJsonArray("palette");

         for (JsonElement cell : json.getAsJsonArray("cells")) {
            JsonArray row = cell.getAsJsonArray();
            points.add(new BlockPos(row.get(0).getAsInt(), row.get(1).getAsInt(), row.get(2).getAsInt()));
            expected.add((Block)BuiltInRegistries.BLOCK.getOptional(Identifier.parse(palette.get(row.get(4).getAsInt()).getAsString())).orElseThrow());
         }
      }

      int var13 = 0;

      for (int var14 = 0; var14 < points.size(); var14++) {
         if (mc.level.getBlockState(points.get(var14)).is(expected.get(var14))) {
            var13++;
         }
      }

      HageQa.result(
         script,
         "copper_floor_visible",
         points.size() == 1371 && var13 == points.size(),
         var13 + "/" + points.size() + " corrected floor blocks in client chunks"
      );
      int[] counts = HageQa.onServer(mc, player -> {
         ServerLevel level = HageQa.hage(player);
         HashSet<Long> marked = new HashSet<>();
         int matches = 0;

         for (int i = 0; i < points.size(); i++) {
            BlockPos pos = points.get(i);
            LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk != null && chunk.getBlockState(pos).is(expected.get(i))) {
               matches++;
               if (Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.COPPERROOT_FLOOR_V1))) {
                  marked.add(chunk.getPos().pack());
               }
            }
         }

         return new int[]{matches, marked.size(), protectsEdits(level) ? 1 : 0};
      });
      HageQa.result(
         script, "copper_floor_saved", counts[0] == points.size() && counts[1] == 20, counts[0] + " matching cells across " + counts[1] + " marked chunks"
      );
      HageQa.result(script, "copper_floor_player_edits", counts[2] == 1, "isolated old floor, player replacement, excavation, foundation, placed block, replay");
   }

   private static boolean protectsEdits(ServerLevel level) {
      BlockPos usable = new BlockPos(1352, 109, -82);
      LevelChunk sample = new LevelChunk(level, new ChunkPos(usable.getX() >> 4, usable.getZ() >> 4));
      Block support = (Block)BuiltInRegistries.BLOCK.getOptional(BlockClover.id("pass_limestone")).orElseThrow();
      Block scree = (Block)BuiltInRegistries.BLOCK.getOptional(BlockClover.id("ochre_scree")).orElseThrow();
      BlockPos replaced = usable.east();
      BlockPos mined = usable.east(2);
      BlockPos foundation = usable.east(3);
      BlockPos decorated = usable.south();

      for (BlockPos pos : List.of(usable, replaced, mined, foundation, decorated)) {
         write(sample, pos, pos.equals(decorated) ? Blocks.ANDESITE : Blocks.TUFF);
         write(sample, pos.below(), support);
      }

      write(sample, replaced, Blocks.GOLD_BLOCK);
      write(sample, mined, Blocks.AIR);
      write(sample, foundation.below(), Blocks.OAK_PLANKS);
      write(sample, decorated.above(), Blocks.CRAFTING_TABLE);
      sample.setData(CloverAttachments.HAGE_EAST_BAKED, true);
      if (HageCopperFloorUpgrade.apply(sample) == 1
         && sample.getBlockState(usable).is(scree)
         && sample.getBlockState(replaced).is(Blocks.GOLD_BLOCK)
         && sample.getBlockState(mined).isAir()
         && sample.getBlockState(foundation).is(Blocks.TUFF)
         && sample.getBlockState(decorated).is(Blocks.ANDESITE)) {
         write(sample, usable, Blocks.TUFF);
         return HageCopperFloorUpgrade.apply(sample) == 0 && sample.getBlockState(usable).is(Blocks.TUFF);
      } else {
         return false;
      }
   }

   private static void write(LevelChunk chunk, BlockPos pos, Block block) {
      chunk.getSection(chunk.getSectionIndex(pos.getY())).setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, block.defaultBlockState());
   }
}
