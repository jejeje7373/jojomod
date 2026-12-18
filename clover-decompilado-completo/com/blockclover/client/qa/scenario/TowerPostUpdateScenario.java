package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.worldgen.HageLandmarks;
import com.blockclover.worldgen.HageWorld;
import com.blockclover.worldgen.map.CloverMapUpdates;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent.Load;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class TowerPostUpdateScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final float EYE = 1.62F;
   private static final String RELEASE_27_HEAD = "7feda22d1d4834b4bf224d2bd25df9fa9b876010d1a453f3901bdde7d90416ce";
   private static final Vec3 PAIR_EYE = new Vec3(182.0, 111.0, -200.0);
   private static final Vec3 PAIR_LOOK = new Vec3(193.0, 108.0, -200.0);
   private static final Vec3 CLOSE_EYE = new Vec3(184.5, 108.4, -198.2);
   private static final Vec3 CLOSE_LOOK = new Vec3(189.0, 108.0, -195.6);
   private static final BlockPos TOWER_POST = new BlockPos(187, 107, -196);
   private static final BlockPos TOWER_ADJACENT_BUILD = new BlockPos(177, 107, -195);
   private static final BlockPos PLAYER_CONFLICT_CELL = new BlockPos(-257, 69, 2);
   private static final BlockPos PLAYER_ADJACENT_CELL = new BlockPos(-256, 69, 2);
   private static final BlockPos SIBLING_UPDATED_CELL = new BlockPos(-265, 68, 3);
   private static final List<int[]> TEST_CHUNKS = List.of(
      new int[]{11, -13}, new int[]{12, -13}, new int[]{-17, 0}, new int[]{-2, 0}, new int[]{-2, 4}, new int[]{5, 0}
   );
   private ResourceKey<Level> savedLevel = Level.OVERWORLD;
   private Vec3 savedPos = Vec3.ZERO;
   private GameType savedMode = GameType.CREATIVE;
   private CameraType savedCamera = CameraType.FIRST_PERSON;
   private int savedFov = 70;
   private boolean savedHudHidden;

   @Override
   public String description() {
      return "Release 27 -> 28 automatic map update for Grimoire Tower forecourt post, Hage fences, player-build protection, and spawn anchors";
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.action("teleport_and_stage_release27", GAME, 1.0F, (mc, s) -> {
         this.savedFov = (Integer)mc.options.fov().get();
         this.savedCamera = mc.options.getCameraType();
         this.savedHudHidden = mc.gui.hud.isHidden();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, player -> {
            this.savedLevel = player.level().dimension();
            this.savedPos = player.position();
            this.savedMode = player.gameMode();
            return null;
         });
         ClientAudit.Script.runCommand(mc, "time set noon");
         ClientAudit.Script.runCommand(mc, "weather clear");
         mc.options.fov().set(68);
         mc.options.broadcastOptions();
         teleportEye(mc, PAIR_EYE, PAIR_LOOK);
      });
      Predicate<Minecraft> initialSettled = HageQa.settled(PAIR_EYE.x, PAIR_EYE.z, 3);
      script.waitFor("initial_forecourt_loaded", GAME, 1.0F, 120.0F, initialSettled);
      script.action(
         "rewind_chunks_to_release27",
         GAME,
         0.5F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel hage = HageQa.hage(player);
               AttachmentType<String> revType = (AttachmentType<String>)NeoForgeRegistries.ATTACHMENT_TYPES.getValue(BlockClover.id("map_revision"));

               for (int[] c : TEST_CHUNKS) {
                  hage.setChunkForced(c[0], c[1], true);
                  LevelChunk chunk = hage.getChunk(c[0], c[1]);
                  chunk.setData(revType, "7feda22d1d4834b4bf224d2bd25df9fa9b876010d1a453f3901bdde7d90416ce");

                  for (String key : List.of("map_cursor", "map_edits", "map_conflicts", "map_rooms_inspected")) {
                     AttachmentType<?> att = (AttachmentType<?>)NeoForgeRegistries.ATTACHMENT_TYPES.getValue(BlockClover.id(key));
                     if (att != null) {
                        chunk.removeData(att);
                     }
                  }
               }

               hage.setBlock(new BlockPos(185, 107, -193), Blocks.AIR.defaultBlockState(), 2);
               BlockState trapWest = (BlockState)((BlockState)((BlockState)((BlockState)((BlockState)Blocks.SPRUCE_TRAPDOOR
                              .defaultBlockState()
                              .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST))
                           .setValue(BlockStateProperties.HALF, Half.BOTTOM))
                        .setValue(BlockStateProperties.OPEN, true))
                     .setValue(BlockStateProperties.POWERED, false))
                  .setValue(BlockStateProperties.WATERLOGGED, false);
               BlockState trapEast = (BlockState)trapWest.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
               BlockState stairSouth = (BlockState)((BlockState)((BlockState)((BlockState)Blocks.SPRUCE_STAIRS
                           .defaultBlockState()
                           .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH))
                        .setValue(BlockStateProperties.HALF, Half.BOTTOM))
                     .setValue(BlockStateProperties.STAIRS_SHAPE, StairsShape.STRAIGHT))
                  .setValue(BlockStateProperties.WATERLOGGED, false);
               hage.setBlock(new BlockPos(187, 107, -196), trapWest, 2);
               hage.setBlock(new BlockPos(188, 107, -196), stairSouth, 2);
               hage.setBlock(new BlockPos(189, 107, -196), stairSouth, 2);
               hage.setBlock(new BlockPos(190, 107, -196), trapEast, 2);
               hage.setBlock(new BlockPos(191, 107, -196), Blocks.AIR.defaultBlockState(), 2);
               hage.setBlock(new BlockPos(192, 107, -196), Blocks.AIR.defaultBlockState(), 2);
               Block railing = (Block)BuiltInRegistries.BLOCK.getValue(BlockClover.id("hage_field_railing"));
               hage.setBlock(new BlockPos(-27, 72, 0), fence(railing, false, false, false, false), 2);
               hage.setBlock(new BlockPos(-25, 73, 66), fence(railing, false, false, true, false), 2);
               hage.setBlock(new BlockPos(-24, 73, 66), Blocks.AIR.defaultBlockState(), 2);
               hage.setBlock(new BlockPos(-23, 73, 66), fence(railing, true, false, false, false), 2);
               hage.setBlock(new BlockPos(87, 78, 1), fence(railing, true, false, false, true), 2);
               hage.setBlock(SIBLING_UPDATED_CELL, fence(railing, true, false, false, true), 2);
               hage.setBlock(TOWER_ADJACENT_BUILD, Blocks.OAK_PLANKS.defaultBlockState(), 2);
               hage.setBlock(PLAYER_CONFLICT_CELL, Blocks.GOLD_BLOCK.defaultBlockState(), 2);
               hage.setBlock(PLAYER_ADJACENT_CELL, Blocks.OAK_PLANKS.defaultBlockState(), 2);
               HageQa.result(
                  s,
                  "staged_release27_broken_post",
                  blockId(hage.getBlockState(TOWER_POST)).equals("minecraft:spruce_trapdoor"),
                  "staged (187,107,-196)=" + hage.getBlockState(TOWER_POST)
               );
               return null;
            }
         )
      );
      script.capture("tower_forecourt_before_ingame", GAME, 1.5F);
      script.action("trigger_automatic_release28_migration", GAME, 0.5F, (mc, s) -> {
         HageQa.teleport(mc, 120.0, 118.0, -200.0, -90.0F, 0.0F, GameType.SPECTATOR);
         HageQa.onServer(mc, player -> {
            ServerLevel hage = HageQa.hage(player);

            for (int[] c : TEST_CHUNKS) {
               LevelChunk chunk = hage.getChunk(c[0], c[1]);
               NeoForge.EVENT_BUS.post(new Load(chunk, false));
            }

            return null;
         });
      });
      script.waitFor("auto_update_complete", GAME, 1.0F, 60.0F, mc -> {
         try {
            return Boolean.TRUE.equals(HageQa.onServer(mc, player -> {
               ServerLevel hage = HageQa.hage(player);
               CloverMapUpdates.Metrics m = CloverMapUpdates.metrics(hage);
               return m.pending() == 0 && m.changed() >= 12L && blockId(hage.getBlockState(TOWER_POST)).equals("blockclover:tower_rubble_wall");
            }));
         } catch (Exception var2x) {
            return false;
         }
      });
      script.action("return_to_pair_view", GAME, 0.5F, (mc, s) -> {
         mc.options.fov().set(68);
         mc.options.broadcastOptions();
         teleportEye(mc, PAIR_EYE, PAIR_LOOK);
      });
      Predicate<Minecraft> afterPairSettled = HageQa.settled(PAIR_EYE.x, PAIR_EYE.z, 3);
      script.waitFor("after_pair_settled", GAME, 1.0F, 60.0F, afterPairSettled);
      script.capture("tower_forecourt_after_ingame", GAME, 1.0F);
      script.action("move_to_close_view", GAME, 0.5F, (mc, s) -> {
         mc.options.fov().set(54);
         mc.options.broadcastOptions();
         teleportEye(mc, CLOSE_EYE, CLOSE_LOOK);
      });
      Predicate<Minecraft> closeSettled = HageQa.settled(CLOSE_EYE.x, CLOSE_EYE.z, 2);
      script.waitFor("close_view_settled", GAME, 1.0F, 60.0F, closeSettled);
      script.capture("tower_south_bench_after_ingame", GAME, 1.0F);
      script.action(
         "verify_all_updates_and_protection",
         GAME,
         0.5F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel hage = HageQa.hage(player);
               CloverMapUpdates.Metrics metrics = CloverMapUpdates.metrics(hage);
               HageQa.result(
                  s, "map_updates_migrated_cleanly", metrics.failed() == 0 && metrics.changed() >= 11L && metrics.conflicts() >= 1L, "metrics=" + metrics
               );
               checkId(s, hage, new BlockPos(187, 107, -196), "blockclover:tower_rubble_wall");
               checkId(s, hage, new BlockPos(187, 108, -196), "blockclover:tower_rubble_wall");
               checkId(s, hage, new BlockPos(187, 109, -196), "minecraft:lantern");
               checkId(s, hage, new BlockPos(188, 107, -196), "minecraft:air");
               checkIdFacing(s, hage, new BlockPos(189, 107, -196), "minecraft:spruce_trapdoor", "west");
               checkIdFacing(s, hage, new BlockPos(190, 107, -196), "minecraft:spruce_stairs", "south");
               checkIdFacing(s, hage, new BlockPos(191, 107, -196), "minecraft:spruce_stairs", "south");
               checkIdFacing(s, hage, new BlockPos(192, 107, -196), "minecraft:spruce_trapdoor", "east");
               checkId(s, hage, new BlockPos(193, 107, -196), "blockclover:tower_rubble_wall");
               checkId(s, hage, new BlockPos(187, 107, -204), "blockclover:tower_rubble_wall");
               checkId(s, hage, new BlockPos(188, 107, -204), "minecraft:air");
               checkId(s, hage, new BlockPos(189, 107, -204), "minecraft:spruce_trapdoor");
               checkId(s, hage, new BlockPos(190, 107, -204), "minecraft:spruce_stairs");
               checkId(s, hage, new BlockPos(191, 107, -204), "minecraft:spruce_stairs");
               checkId(s, hage, new BlockPos(192, 107, -204), "minecraft:spruce_trapdoor");
               checkId(s, hage, TOWER_ADJACENT_BUILD, "minecraft:oak_planks");
               checkId(s, hage, PLAYER_CONFLICT_CELL, "minecraft:gold_block");
               checkId(s, hage, PLAYER_ADJACENT_CELL, "minecraft:oak_planks");
               checkFenceArms(s, hage, SIBLING_UPDATED_CELL, true, false, false, false);
               checkId(s, hage, new BlockPos(-27, 72, 0), "minecraft:air");
               checkFenceArms(s, hage, new BlockPos(-25, 73, 66), true, false, true, false);
               checkFenceArms(s, hage, new BlockPos(-24, 73, 66), true, false, false, true);
               checkFenceArms(s, hage, new BlockPos(-23, 73, 66), false, false, false, true);
               checkFenceArms(s, hage, new BlockPos(87, 78, 1), true, false, false, false);
               BlockPos spawn = HageLandmarks.CURRENT.spawn();
               HageQa.result(
                  s,
                  "spawn_anchor_unaffected",
                  spawn.equals(new BlockPos(61, 73, 37))
                     && HageWorld.SPAWN_X == 61
                     && HageWorld.SPAWN_Y == 73
                     && HageWorld.SPAWN_Z == 37
                     && !HageLandmarks.CURRENT.bunks().isEmpty(),
                  "spawn=" + spawn + " bunks=" + HageLandmarks.CURRENT.bunks().size()
               );

               for (int[] c : TEST_CHUNKS) {
                  hage.setChunkForced(c[0], c[1], false);
               }

               return null;
            }
         )
      );
      script.action("restore", GAME, 1.0F, (mc, s) -> {
         HageQa.onServer(mc, player -> {
            ServerLevel back = player.level().getServer().getLevel(this.savedLevel);
            player.setGameMode(this.savedMode);
            return player.teleportTo(back, this.savedPos.x, this.savedPos.y, this.savedPos.z, Set.of(), 0.0F, 0.0F, true);
         });
         mc.options.setCameraType(this.savedCamera);
         mc.options.fov().set(this.savedFov);
         mc.options.broadcastOptions();
         if (mc.gui.hud.isHidden() != this.savedHudHidden) {
            mc.gui.hud.toggle();
         }
      });
      script.done(GAME, 1.0F);
   }

   private static BlockState fence(Block railing, boolean east, boolean north, boolean south, boolean west) {
      return (BlockState)((BlockState)((BlockState)((BlockState)((BlockState)railing.defaultBlockState().setValue(BlockStateProperties.EAST, east))
                  .setValue(BlockStateProperties.NORTH, north))
               .setValue(BlockStateProperties.SOUTH, south))
            .setValue(BlockStateProperties.WEST, west))
         .setValue(BlockStateProperties.WATERLOGGED, false);
   }

   private static void teleportEye(Minecraft mc, Vec3 eye, Vec3 look) throws Exception {
      Vec3 d = look.subtract(eye);
      float yaw = (float)Math.toDegrees(Math.atan2(-d.x, d.z));
      float pitch = (float)(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
      HageQa.teleport(mc, eye.x, eye.y - 1.62F, eye.z, yaw, pitch, GameType.SPECTATOR);
   }

   private static String blockId(BlockState state) {
      return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
   }

   private static void checkId(ClientAudit.Script s, ServerLevel level, BlockPos pos, String expected) {
      BlockState state = level.getBlockState(pos);
      HageQa.result(s, expected + " at " + pos.toShortString(), blockId(state).equals(expected), state.toString());
   }

   private static void checkIdFacing(ClientAudit.Script s, ServerLevel level, BlockPos pos, String expected, String facing) {
      BlockState state = level.getBlockState(pos);
      boolean ok = blockId(state).equals(expected)
         && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
         && facing.equals(((Direction)state.getValue(BlockStateProperties.HORIZONTAL_FACING)).getSerializedName());
      HageQa.result(s, expected + "[" + facing + "] at " + pos.toShortString(), ok, state.toString());
   }

   private static void checkFenceArms(ClientAudit.Script s, ServerLevel level, BlockPos pos, boolean east, boolean north, boolean south, boolean west) {
      BlockState state = level.getBlockState(pos);
      boolean ok = blockId(state).equals("blockclover:hage_field_railing")
         && (Boolean)state.getValue(BlockStateProperties.EAST) == east
         && (Boolean)state.getValue(BlockStateProperties.NORTH) == north
         && (Boolean)state.getValue(BlockStateProperties.SOUTH) == south
         && (Boolean)state.getValue(BlockStateProperties.WEST) == west;
      HageQa.result(s, "hage_field_railing arms at " + pos.toShortString(), ok, state.toString());
   }
}
