package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.HageLayoutUpgrade;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

final class HageCapitalLayoutQa {
   private static final Class<?> GAME = ClientAudit.InGame.class;

   private HageCapitalLayoutQa() {
   }

   static void churchyard(ClientAudit.Script script) {
      KikkaCityScenario.visit(script, "churchyard", new Vec3(48.5, 107.0, 66.0), new Vec3(80.5, 76.0, 50.0), 54, 5);
      script.action(
         "inspect_churchyard",
         GAME,
         0.0F,
         (mc, s) -> {
            Level level = mc.level;
            int clear = 0;

            for (int z = 47; z <= 59; z++) {
               if (standing(level, 81, z)) {
                  clear++;
               }
            }

            boolean walls = id(level, 81, 73, 46).contains("fieldstone") && id(level, 81, 73, 60).equals("church_brick");
            HageQa.result(
               s,
               "thirteen_block_churchyard",
               clear == 13 && walls,
               clear + "/13 open ground columns from the stone chapel footing to the orphanage hearth wall"
            );
            HageQa.result(
               s,
               "stove_and_shared_gate",
               id(level, 74, 73, 47).equals("hage_yard_stove") && level.getBlockState(new BlockPos(58, 73, 37)).is(Blocks.DARK_OAK_FENCE_GATE),
               "The cooking grate and the church gate remain at the released positions"
            );
            boolean front = walk(level, 59, 37, 63, 37)
               && walk(level, 63, 37, 63, 68)
               && walk(level, 63, 68, 75, 68)
               && level.getBlockState(new BlockPos(76, 73, 68)).is(Blocks.DARK_OAK_DOOR);
            boolean rear = walk(level, 104, 63, 104, 59)
               && walk(level, 104, 59, 89, 59)
               && walk(level, 89, 59, 89, 69)
               && walk(level, 89, 69, 87, 69)
               && level.getBlockState(new BlockPos(86, 73, 69)).is(Blocks.SPRUCE_DOOR);
            HageQa.result(s, "porch_and_laundry_walks", front && rear, "Front walk " + front + ", laundry walk " + rear);
         }
      );
      script.capture("hage_wider_churchyard", GAME, 1.0F);
      script.action("upgrade_released_layout", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, player -> {
         savedChunks(s, HageQa.hage(player));
         return null;
      }));
   }

   static void sideWalls(ClientAudit.Script script) {
      for (int side : new int[]{-1, 1}) {
         String name = side < 0 ? "north" : "south";
         int curveZ = -147 + side * 372;
         KikkaCityScenario.visit(script, "outer_arc_" + name, new Vec3(2783.5, 162.0, curveZ + side * 18), new Vec3(2835.5, 124.0, curveZ - side * 65), 64, 4);
         script.action("native_arc_" + name, GAME, 0.0F, (mc, s) -> {
            int solid = 0;

            for (int across = 346; across <= 392; across++) {
               int x = (int)Math.round(4606.0 - Math.sqrt(3326976.0 - across * across));
               if (ashlar(mc.level, x, 125, -147 + side * across)) {
                  solid++;
               }
            }

            HageQa.result(s, "capital_arc_" + name, solid == 47, solid + "/47 columns of ashlar across two bays");
         });
         script.capture("kikka_lower_arc_" + name, GAME, 1.0F);
         int tipX = side < 0 ? 2883 : 3015;
         int tipZ = side < 0 ? -746 : 745;
         int rockY = side < 0 ? 219 : 233;
         int stoneY = side < 0 ? 143 : 145;
         KikkaCityScenario.visit(
            script, "ridge_" + name, new Vec3(tipX - 24.5, rockY + 25, tipZ - side * 28), new Vec3(tipX + 0.5, rockY - 5, tipZ + 0.5), 62, 4
         );
         script.action(
            "buried_tip_" + name,
            GAME,
            0.0F,
            (mc, s) -> {
               int cover = 0;

               for (int y = stoneY + 12; y <= rockY; y++) {
                  BlockPos pos = new BlockPos(tipX, y, tipZ);
                  if (!mc.level.getBlockState(pos).getCollisionShape(mc.level, pos).isEmpty()) {
                     cover++;
                  }
               }

               HageQa.result(
                  s,
                  "ridge_cover_" + name,
                  ashlar(mc.level, tipX, stoneY, tipZ) && cover == rockY - stoneY - 11 && !ashlar(mc.level, tipX, rockY, tipZ),
                  cover + " rock blocks above the coping, surface Y " + rockY
               );
            }
         );
         int formerZ = -147 + side * 390;
         KikkaCityScenario.visit(script, "arena_curtain_" + name, new Vec3(3328.0, 211.0, formerZ + side * 28), new Vec3(3364.0, 194.0, formerZ), 64, 4);
         script.action(
            "open_terrace_" + name,
            GAME,
            0.0F,
            (mc, s) -> {
               int removed = 0;

               for (int x = 3345; x <= 3358; x++) {
                  int z = formerZ - side * (int)Math.round(3.0 * (3364 - x) / 19.0);
                  if (!ashlar(mc.level, x, 191, z)) {
                     removed++;
                  }
               }

               HageQa.result(
                  s,
                  "separate_arena_curtain_" + name,
                  removed == 14 && ashlar(mc.level, 3364, 191, formerZ),
                  removed + "/14 former side-wall columns clear; white arena wall at " + formerZ
               );
            }
         );
      }

      script.capture("kikka_open_terrace", GAME, 1.0F);
   }

   private static boolean standing(Level level, int x, int z) {
      BlockPos floor = new BlockPos(x, 72, z);
      return !level.getBlockState(floor).getCollisionShape(level, floor).isEmpty()
         && level.getBlockState(floor.above()).getCollisionShape(level, floor.above()).isEmpty()
         && level.getBlockState(floor.above(2)).getCollisionShape(level, floor.above(2)).isEmpty();
   }

   private static boolean walk(Level level, int startX, int startZ, int endX, int endZ) {
      int dx = Integer.signum(endX - startX);
      int dz = Integer.signum(endZ - startZ);
      int length = Math.abs(endX - startX) + Math.abs(endZ - startZ);

      for (int i = 0; i <= length; i++) {
         if (!standing(level, startX + i * dx, startZ + i * dz)) {
            return false;
         }
      }

      return true;
   }

   private static String id(Level level, int x, int y, int z) {
      return BuiltInRegistries.BLOCK.getKey(level.getBlockState(new BlockPos(x, y, z)).getBlock()).getPath();
   }

   private static boolean ashlar(Level level, int x, int y, int z) {
      return id(level, x, y, z).equals("kikka_white_court_ashlar");
   }

   private static void savedChunks(ClientAudit.Script script, ServerLevel level) {
      BlockPos chimney = new BlockPos(81, 74, 50);
      LevelChunk house = new LevelChunk(level, new ChunkPos(chimney.getX() >> 4, chimney.getZ() >> 4));
      Block brick = (Block)BuiltInRegistries.BLOCK.getOptional(BlockClover.id("church_brick")).orElseThrow();
      write(house, chimney, brick.defaultBlockState());
      BlockPos edited = chimney.south(10).east();
      write(house, edited, Blocks.DIAMOND_BLOCK.defaultBlockState());
      BlockPos store = new BlockPos(85, 73, 52);
      BlockState barrel = (BlockState)Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP);
      write(house, store, barrel);
      BarrelBlockEntity inventory = new BarrelBlockEntity(store, barrel);
      inventory.setItem(0, new ItemStack(Items.SUGAR, 3));
      house.setBlockEntity(inventory);
      int houseChanges = HageLayoutUpgrade.TOWN.apply(house);
      HageQa.result(
         script,
         "saved_orphanage_relocated",
         houseChanges > 0
            && house.getBlockState(chimney).isAir()
            && house.getBlockState(chimney.south(10)).is(brick)
            && house.getBlockState(edited).is(Blocks.DIAMOND_BLOCK),
         "Original chimney cleared, moved chimney filled, custom block preserved; " + houseChanges + " replacements"
      );
      HageQa.result(
         script,
         "saved_orphanage_keeps_inventory",
         house.getBlockEntity(store) == inventory
            && house.getBlockState(store) == barrel
            && inventory.getItem(0).is(Items.SUGAR)
            && inventory.getItem(0).getCount() == 3,
         "Player’s three sugar remain in the released orphanage barrel"
      );
      write(house, chimney, brick.defaultBlockState());
      LevelChunk live = level.getChunkSource().getChunkNow(chimney.getX() >> 4, chimney.getZ() >> 4);
      HageQa.result(
         script,
         "saved_layout_runs_once",
         HageLayoutUpgrade.TOWN.apply(house) == 0
            && house.getBlockState(chimney).is(brick)
            && live != null
            && Boolean.TRUE.equals(live.getExistingDataOrNull(CloverAttachments.HAGE_TOWN_LAYOUT_V1)),
         "Rebuilt chimney preserved on re-entry; current church chunk has the release marker"
      );
      BlockPos formerReturn = new BlockPos(3348, 191, -534);
      LevelChunk oldSide = new LevelChunk(level, new ChunkPos(formerReturn.getX() >> 4, formerReturn.getZ() >> 4));
      Block ashlar = (Block)BuiltInRegistries.BLOCK.getOptional(BlockClover.id("kikka_white_court_ashlar")).orElseThrow();
      write(oldSide, formerReturn, ashlar.defaultBlockState());
      write(oldSide, formerReturn.above(), Blocks.GOLD_BLOCK.defaultBlockState());
      boolean ungenerated = HageLayoutUpgrade.TOWN.apply(oldSide) == 0 && oldSide.getBlockState(formerReturn).is(ashlar);
      oldSide.setData(CloverAttachments.HAGE_EAST_BAKED, true);
      HageQa.result(
         script,
         "saved_kikka_return_removed",
         ungenerated
            && HageLayoutUpgrade.TOWN.apply(oldSide) > 0
            && oldSide.getBlockState(formerReturn).isAir()
            && oldSide.getBlockState(formerReturn.above()).is(Blocks.GOLD_BLOCK)
            && HageLayoutUpgrade.TOWN.apply(oldSide) == 0,
         "Only previously generated city chunks qualify; former masonry cleared, adjacent player block retained"
      );
   }

   private static void write(LevelChunk chunk, BlockPos pos, BlockState state) {
      chunk.getSection(chunk.getSectionIndex(pos.getY())).setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state);
   }
}
