package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverBlocks;
import com.blockclover.worldgen.HageBaked;
import com.blockclover.worldgen.HageLayoutUpgrade;
import com.blockclover.worldgen.HageWorldgen;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.lwjgl.glfw.GLFW;

public final class HagePathsUpgradeScenario implements ClientQaScenario {
   private static final float EYE = 1.62F;
   private static final int CULL_PIXEL_DIFF = 48;
   private static final int CULL_TILE_PIXELS = 32;
   private static final int CULL_TILES_ALLOWED = 4;
   private int savedFov = 70;
   private CloudStatus savedClouds = CloudStatus.FANCY;
   private int savedRd = 12;
   private double savedFovEffect = 1.0;
   private int savedWidth = 1280;
   private int savedHeight = 720;
   private ResourceKey<Level> savedLevel = Level.OVERWORLD;
   private Vec3 savedPos = Vec3.ZERO;
   private GameType savedMode = GameType.CREATIVE;

   @Override
   public String description() {
      return "Promoted Hage Paths & Village Flow: open Orphanage/Yard gates, connected fields, wide cart mouths, pastoral fences & HGL2 save upgrade";
   }

   @Override
   public long timeoutSeconds() {
      return 900L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      script.action(
         "setup",
         game,
         1.0F,
         (mc, s) -> {
            this.savedWidth = mc.getWindow().getScreenWidth();
            this.savedHeight = mc.getWindow().getScreenHeight();
            this.savedFov = (Integer)mc.options.fov().get();
            this.savedRd = (Integer)mc.options.renderDistance().get();
            this.savedFovEffect = (Double)mc.options.fovEffectScale().get();
            this.savedClouds = (CloudStatus)mc.options.cloudStatus().get();
            HageQa.onServer(
               mc,
               player -> {
                  this.savedLevel = player.level().dimension();
                  this.savedPos = player.position();
                  this.savedMode = player.gameMode();
                  HageBaked baked = HageWorldgen.baked().getNow(null);
                  HageQa.result(
                     s, "baked_zero_unresolved_states", baked != null && baked.misses.isEmpty(), baked == null ? "baked null" : "unresolved=" + baked.misses
                  );
                  return null;
               }
            );
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1600, 900);
            mc.options.fovEffectScale().set(0.0);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            if (!mc.gui.hud.isHidden()) {
               mc.gui.hud.toggle();
            }
         }
      );
      script.command("clear_weather", game, 1.1F, "weather clear");
      visitLook(script, "orphanage_south", new Vec3(73.5, 84.0, 97.0), new Vec3(72.0, 74.0, 72.0), 66, 12, 1.8F);
      script.capture("hage_paths_orphanage_south_gate", game, 1.0F);
      this.cullingGate(script, "orphanage_south", 73.5, 97.0, 8, 1.5F);
      script.action("verify_hage_paths_upgrade", game, 1.2F, (mc, s) -> HageQa.onServer(mc, player -> {
         checkHagePathsUpgradeDelta(s, HageQa.hage(player));
         return null;
      }));
      visitLook(script, "south_fields", new Vec3(18.0, 85.0, 144.0), new Vec3(16.0, 73.0, 174.0), 66, 12, 1.5F);
      script.capture("hage_paths_south_fields", game, 1.0F);
      this.cullingGate(script, "south_fields", 18.0, 144.0, 8, 1.5F);
      visitLook(script, "church_square", new Vec3(45.0, 84.0, 38.0), new Vec3(32.0, 74.0, 0.0), 66, 12, 1.5F);
      script.capture("hage_paths_church_square", game, 1.0F);
      visitLook(script, "training_yard", new Vec3(132.0, 89.0, 84.0), new Vec3(122.0, 73.0, 44.0), 66, 12, 1.5F);
      script.capture("hage_paths_training_yard", game, 1.0F);
      script.action("verify_yard_path", game, 1.2F, (mc, s) -> HageQa.onServer(mc, player -> {
         ServerLevel hage = HageQa.hage(player);
         checkYardPathUpgradeDelta(s, hage);
         checkLiveYardWalkwaysAndAnchors(s, hage);
         return null;
      }));
      visitLook(script, "yard_path_north_out", new Vec3(125.5, 74.62000000476837, 47.0), new Vec3(126.2, 76.2, 27.0), 66, 12, 1.0F);
      script.capture("hage_yard_path_north_out", game, 1.0F);
      visitLook(script, "yard_path_north_in", new Vec3(126.0, 77.62000000476837, 32.0), new Vec3(125.5, 73.8, 52.0), 66, 12, 1.0F);
      script.capture("hage_yard_path_north_in", game, 1.0F);
      visitLook(script, "yard_path_north_side", new Vec3(132.5, 77.62000000476837, 37.5), new Vec3(125.0, 74.2, 41.5), 66, 12, 1.0F);
      script.capture("hage_yard_path_north_side", game, 1.0F);
      visitLook(script, "yard_path_south_out", new Vec3(125.5, 74.62000000476837, 64.0), new Vec3(125.0, 74.3, 74.0), 66, 12, 1.0F);
      script.capture("hage_yard_path_south_out", game, 1.0F);
      visitLook(script, "yard_path_south_in", new Vec3(125.0, 75.62000000476837, 71.5), new Vec3(125.5, 73.6, 62.0), 66, 12, 1.0F);
      script.capture("hage_yard_path_south_in", game, 1.0F);
      visitLook(script, "sw_lane_fsv", new Vec3(-54.0, 86.0, 52.0), new Vec3(-94.0, 73.0, 72.0), 66, 12, 1.5F);
      script.capture("hage_paths_sw_lane_fsv", game, 1.0F);
      visitLook(script, "farmstead_fs3", new Vec3(-168.0, 90.0, 102.0), new Vec3(-168.0, 72.0, 158.0), 66, 12, 1.5F);
      script.capture("hage_paths_farmstead_fs3", game, 1.0F);
      visitLook(script, "west_road", new Vec3(-216.0, 86.0, 26.0), new Vec3(-254.0, 71.0, -6.0), 66, 12, 1.5F);
      script.capture("hage_paths_west_road", game, 1.0F);
      script.action("cleanup", game, 2.0F, (mc, s) -> {
         mc.smartCull = true;
         mc.options.cloudStatus().set(this.savedClouds);
         ClientAudit.Script.runCommand(mc, "time set noon");
         HageQa.onServer(mc, player -> {
            ServerLevel lvl = player.level().getServer().getLevel(this.savedLevel);
            if (lvl != null) {
               player.teleportTo(lvl, this.savedPos.x, this.savedPos.y, this.savedPos.z, Set.of(), 0.0F, 0.0F, true);
            }

            player.setGameMode(this.savedMode);
            return null;
         });
         mc.options.fov().set(this.savedFov);
         mc.options.renderDistance().set(this.savedRd);
         mc.options.broadcastOptions();
         mc.options.fovEffectScale().set(this.savedFovEffect);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight);
      });
      script.done(game, 3.0F);
   }

   private static void checkHagePathsUpgradeDelta(ClientAudit.Script s, ServerLevel level) {
      BlockPos groundPos = new BlockPos(72, 72, 78);
      BlockPos playerBlock = new BlockPos(71, 72, 78);
      ChunkPos cp = ChunkPos.containing(groundPos);
      LevelChunk detached = new LevelChunk(level, cp);
      BlockState preGrass = ((Block)CloverBlocks.BY_ID.get("hage_soft_sun_grass").get()).defaultBlockState();
      BlockState expectedEarth = ((Block)CloverBlocks.BY_ID.get("hage_village_earth").get()).defaultBlockState();
      setChunkState(detached, groundPos, preGrass);
      setChunkState(detached, playerBlock, Blocks.EMERALD_BLOCK.defaultBlockState());
      int first = HageLayoutUpgrade.HAGE_PATHS.apply(detached);
      int second = HageLayoutUpgrade.HAGE_PATHS.apply(detached);
      BlockState groundAfter = detached.getBlockState(groundPos);
      BlockState playerAfter = detached.getBlockState(playerBlock);
      boolean ok = first >= 1 && second == 0 && groundAfter.equals(expectedEarth) && playerAfter.is(Blocks.EMERALD_BLOCK);
      HageQa.result(
         s,
         "hage_paths_v1_detached_upgrade_preserves_player_edit",
         ok,
         "first=" + first + ", second=" + second + ", ground=" + groundAfter + ", player=" + playerAfter
      );
   }

   private static void checkYardPathUpgradeDelta(ClientAudit.Script s, ServerLevel level) {
      BlockState hageDirt = ((Block)CloverBlocks.BY_ID.get("hage_dirt").get()).defaultBlockState();
      BlockState hageGrass = ((Block)CloverBlocks.BY_ID.get("hage_grass_block").get()).defaultBlockState();
      BlockState villageEarth = ((Block)CloverBlocks.BY_ID.get("hage_village_earth").get()).defaultBlockState();
      BlockState villageEarthSlab = ((Block)CloverBlocks.BY_ID.get("hage_village_earth_slab").get()).defaultBlockState();
      BlockState hageRoad = ((Block)CloverBlocks.BY_ID.get("hage_road").get()).defaultBlockState();
      BlockState vergeGrass = ((Block)CloverBlocks.BY_ID.get("hage_verge_grass").get()).defaultBlockState();
      LevelChunk northChunk = new LevelChunk(level, new ChunkPos(7, 2));
      BlockPos gate72 = new BlockPos(125, 72, 44);
      BlockPos gate73 = new BlockPos(125, 73, 44);
      BlockPos gate74 = new BlockPos(125, 74, 44);
      BlockPos gate75 = new BlockPos(125, 75, 44);
      BlockPos step73 = new BlockPos(125, 73, 43);
      BlockPos step74 = new BlockPos(125, 74, 43);
      BlockPos step75 = new BlockPos(125, 75, 43);
      BlockPos playerBlock = new BlockPos(126, 73, 44);
      setChunkState(northChunk, gate72, hageDirt);
      setChunkState(northChunk, gate73, hageDirt);
      setChunkState(northChunk, gate74, hageDirt);
      setChunkState(northChunk, gate75, hageGrass);
      setChunkState(northChunk, step73, hageDirt);
      setChunkState(northChunk, step74, hageDirt);
      setChunkState(northChunk, step75, villageEarth);
      setChunkState(northChunk, playerBlock, Blocks.EMERALD_BLOCK.defaultBlockState());
      int firstNorth = HageLayoutUpgrade.HAGE_YARD_PATH.apply(northChunk);
      int secondNorth = HageLayoutUpgrade.HAGE_YARD_PATH.apply(northChunk);
      boolean northOk = firstNorth >= 7
         && secondNorth == 0
         && northChunk.getBlockState(gate72).equals(villageEarth)
         && northChunk.getBlockState(gate73).isAir()
         && northChunk.getBlockState(gate74).isAir()
         && northChunk.getBlockState(gate75).isAir()
         && northChunk.getBlockState(step73).equals(villageEarthSlab)
         && northChunk.getBlockState(step74).isAir()
         && northChunk.getBlockState(step75).isAir()
         && northChunk.getBlockState(playerBlock).is(Blocks.EMERALD_BLOCK);
      HageQa.result(
         s,
         "yard_path_v1_north_detached_upgrade_preserves_player_edit",
         northOk,
         "first="
            + firstNorth
            + ", second="
            + secondNorth
            + ", gate72="
            + northChunk.getBlockState(gate72)
            + ", gate75="
            + northChunk.getBlockState(gate75)
            + ", step73="
            + northChunk.getBlockState(step73)
            + ", player="
            + northChunk.getBlockState(playerBlock)
      );
      LevelChunk southChunk = new LevelChunk(level, new ChunkPos(7, 4));
      BlockPos southLip = new BlockPos(125, 73, 67);
      BlockPos southStep = new BlockPos(125, 73, 68);
      setChunkState(southChunk, southLip, hageRoad);
      setChunkState(southChunk, southStep, vergeGrass);
      int firstSouth = HageLayoutUpgrade.HAGE_YARD_PATH.apply(southChunk);
      int secondSouth = HageLayoutUpgrade.HAGE_YARD_PATH.apply(southChunk);
      boolean southOk = firstSouth >= 2
         && secondSouth == 0
         && southChunk.getBlockState(southLip).isAir()
         && southChunk.getBlockState(southStep).equals(villageEarthSlab);
      HageQa.result(
         s,
         "yard_path_v1_south_detached_upgrade",
         southOk,
         "first=" + firstSouth + ", second=" + secondSouth + ", lip=" + southChunk.getBlockState(southLip) + ", step=" + southChunk.getBlockState(southStep)
      );
   }

   private static void checkLiveYardWalkwaysAndAnchors(ClientAudit.Script s, ServerLevel level) {
      LevelChunk northLive = level.getChunk(7, 2);
      LevelChunk southLive = level.getChunk(7, 4);
      boolean northMarked = Boolean.TRUE.equals(northLive.getExistingDataOrNull(CloverAttachments.HAGE_YARD_PATH_V1));
      boolean southMarked = Boolean.TRUE.equals(southLive.getExistingDataOrNull(CloverAttachments.HAGE_YARD_PATH_V1));
      HageQa.result(s, "yard_path_live_chunks_marked", northMarked && southMarked, "chunk(7,2)=" + northMarked + ", chunk(7,4)=" + southMarked);
      HagePathsUpgradeScenario.WalkStats northOut = walkSegment(level, 125.5, 46.5, 126.0, 21.5, 50);
      HagePathsUpgradeScenario.WalkStats northIn = walkSegment(level, 126.0, 21.5, 125.5, 46.5, 50);
      boolean northWalkOk = northOut.blocked == 0
         && northIn.blocked == 0
         && northOut.maxStepUp <= 0.601
         && northIn.maxStepUp <= 0.601
         && Math.abs(northOut.startY - 73.0) < 0.05
         && Math.abs(northOut.endY - 77.0) < 0.05;
      HageQa.result(
         s,
         "yard_path_north_bidirectional_walk",
         northWalkOk,
         String.format(
            Locale.ROOT,
            "out(start=%.2f,end=%.2f,maxStep=%.2f,blocked=%d) in(start=%.2f,end=%.2f,maxStep=%.2f,blocked=%d)",
            northOut.startY,
            northOut.endY,
            northOut.maxStepUp,
            northOut.blocked,
            northIn.startY,
            northIn.endY,
            northIn.maxStepUp,
            northIn.blocked
         )
      );
      HagePathsUpgradeScenario.WalkStats southOut = walkSegment(level, 125.5, 65.5, 125.0, 70.5, 10);
      HagePathsUpgradeScenario.WalkStats southIn = walkSegment(level, 125.0, 70.5, 125.5, 65.5, 10);
      boolean southWalkOk = southOut.blocked == 0
         && southIn.blocked == 0
         && southOut.maxStepUp <= 0.601
         && southIn.maxStepUp <= 0.601
         && Math.abs(southOut.startY - 73.0) < 0.05
         && Math.abs(southOut.endY - 74.0) < 0.05;
      HageQa.result(
         s,
         "yard_path_south_bidirectional_walk",
         southWalkOk,
         String.format(
            Locale.ROOT,
            "out(start=%.2f,end=%.2f,maxStep=%.2f,blocked=%d) in(start=%.2f,end=%.2f,maxStep=%.2f,blocked=%d)",
            southOut.startY,
            southOut.endY,
            southOut.maxStepUp,
            southOut.blocked,
            southIn.startY,
            southIn.endY,
            southIn.maxStepUp,
            southIn.blocked
         )
      );
      double maxWestDiff = 0.0;
      double maxEastDiff = 0.0;
      int worstZ = -1;

      for (int z = 22; z <= 44; z++) {
         double c = columnGroundY(level, 125, z);
         double w = Math.abs(columnGroundY(level, 123, z) - c);
         double e = Math.abs(columnGroundY(level, 128, z) - c);
         if (w > maxWestDiff || e > maxEastDiff) {
            worstZ = z;
         }

         maxWestDiff = Math.max(maxWestDiff, w);
         maxEastDiff = Math.max(maxEastDiff, e);
      }

      for (int z = 67; z <= 70; z++) {
         double c = columnGroundY(level, 125, z);
         double w = Math.abs(columnGroundY(level, 123, z) - c);
         double e = Math.abs(columnGroundY(level, 128, z) - c);
         if (w > maxWestDiff || e > maxEastDiff) {
            worstZ = z;
         }

         maxWestDiff = Math.max(maxWestDiff, w);
         maxEastDiff = Math.max(maxEastDiff, e);
      }

      boolean edgesOk = maxWestDiff <= 1.01 && maxEastDiff <= 1.01;
      HageQa.result(
         s, "yard_path_edge_blend", edgesOk, String.format(Locale.ROOT, "maxWestDiff=%.2f, maxEastDiff=%.2f (worstZ=%d)", maxWestDiff, maxEastDiff, worstZ)
      );
      StringBuilder issues = new StringBuilder();

      for (int[] t : new int[][]{{134, 74, 47}, {136, 74, 53}, {139, 75, 48}, {139, 74, 50}, {139, 75, 52}}) {
         BlockState st = level.getBlockState(new BlockPos(t[0], t[1], t[2]));
         if (!st.is(Blocks.TARGET)) {
            issues.append("target@").append(t[0]).append(',').append(t[1]).append(',').append(t[2]).append('=').append(st).append(';');
         }
      }

      for (int[] c : new int[][]{{137, 76, 60}, {137, 76, 62}, {137, 76, 64}}) {
         String id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(new BlockPos(c[0], c[1], c[2])).getBlock()).toString();
         if (!"minecraft:iron_chain".equals(id)) {
            issues.append("chain@").append(c[0]).append(',').append(c[1]).append(',').append(c[2]).append('=').append(id).append(';');
         }
      }

      if (!level.getBlockState(new BlockPos(137, 75, 65)).isAir()) {
         issues.append("old_post@137,75,65;");
      }

      if (!level.getBlockState(new BlockPos(137, 75, 66)).is(Blocks.SPRUCE_LOG)) {
         issues.append("new_post@137,75,66;");
      }

      if (!level.getBlockState(new BlockPos(115, 73, 64)).is(Blocks.SPRUCE_LOG)) {
         issues.append("log_pile_w;");
      }

      if (!level.getBlockState(new BlockPos(118, 73, 65)).is(Blocks.SPRUCE_LOG)) {
         issues.append("log_pile_e;");
      }

      if (!level.getBlockState(new BlockPos(142, 73, 56)).is(Blocks.SPRUCE_SLAB)) {
         issues.append("log_rack_n;");
      }

      if (!level.getBlockState(new BlockPos(142, 73, 57)).is(Blocks.SPRUCE_SLAB)) {
         issues.append("log_rack_s;");
      }

      for (int[] l : new int[][]{{124, 75, 45}, {127, 75, 45}, {124, 75, 66}, {127, 75, 66}}) {
         if (!level.getBlockState(new BlockPos(l[0], l[1], l[2])).is(Blocks.LANTERN)) {
            issues.append("lantern@").append(l[0]).append(',').append(l[1]).append(',').append(l[2]).append(';');
         }
      }

      for (int[] spot : new int[][]{
         {123, 73, 57}, {119, 73, 47}, {125, 73, 59}, {118, 73, 60}, {120, 73, 64}, {131, 73, 56}, {141, 73, 56}, {125, 73, 46}, {126, 76, 32}, {126, 77, 21}
      }) {
         BlockPos below = new BlockPos(spot[0], spot[1] - 1, spot[2]);
         if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()) {
            issues.append("no_ground@").append(spot[0]).append(',').append(spot[1]).append(',').append(spot[2]).append(';');
         }

         AABB box = new AABB(spot[0] + 0.22, spot[1] + 0.02, spot[2] + 0.22, spot[0] + 0.78, spot[1] + 1.8, spot[2] + 0.78);
         if (!level.noCollision(box)) {
            issues.append("blocked@").append(spot[0]).append(',').append(spot[1]).append(',').append(spot[2]).append(';');
         }
      }

      HageQa.result(
         s,
         "yard_path_preserved_targets_apparatus_anchors",
         issues.isEmpty(),
         issues.isEmpty() ? "all targets, chains, logs, rack, lanterns, Nash & race waypoints intact" : issues.toString()
      );
   }

   private static HagePathsUpgradeScenario.WalkStats walkSegment(ServerLevel level, double x0, double z0, double x1, double z1, int steps) {
      double prevY = Double.NaN;
      double startY = Double.NaN;
      double endY = Double.NaN;
      double maxStepUp = 0.0;
      int blocked = 0;

      for (int i = 0; i <= steps; i++) {
         double t = (double)i / steps;
         double x = x0 + (x1 - x0) * t;
         double z = z0 + (z1 - z0) * t;
         double floorY = footprintFloorY(level, x, z);
         if (Double.isNaN(startY)) {
            startY = floorY;
         }

         endY = floorY;
         if (!Double.isNaN(prevY)) {
            maxStepUp = Math.max(maxStepUp, floorY - prevY);
         }

         AABB playerBox = new AABB(x - 0.28, floorY + 0.02, z - 0.28, x + 0.28, floorY + 1.8, z + 0.28);
         if (floorY < 68.0 || !level.noCollision(playerBox)) {
            blocked++;
         }

         prevY = floorY;
      }

      return new HagePathsUpgradeScenario.WalkStats(startY, endY, maxStepUp, blocked);
   }

   private static double footprintFloorY(ServerLevel level, double x, double z) {
      int minX = (int)Math.floor(x - 0.28);
      int maxX = (int)Math.floor(x + 0.28);
      int minZ = (int)Math.floor(z - 0.28);
      int maxZ = (int)Math.floor(z + 0.28);
      double top = Double.NEGATIVE_INFINITY;

      for (int bx = minX; bx <= maxX; bx++) {
         for (int bz = minZ; bz <= maxZ; bz++) {
            top = Math.max(top, columnGroundY(level, bx, bz));
         }
      }

      return top;
   }

   private static double columnGroundY(ServerLevel level, int x, int z) {
      double top = Double.NEGATIVE_INFINITY;

      for (int y = 68; y <= 82; y++) {
         BlockPos pos = new BlockPos(x, y, z);
         VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
         if (!shape.isEmpty()) {
            top = Math.max(top, y + shape.max(Axis.Y));
         }
      }

      return top;
   }

   private static void setChunkState(LevelChunk chunk, BlockPos pos, BlockState state) {
      LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(pos.getY()));
      section.setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state, false);
   }

   private static void visitLook(ClientAudit.Script script, String label, Vec3 eye, Vec3 target, int fov, int rd, float startAt) {
      Class<?> game = ClientAudit.InGame.class;
      script.action("go_" + label, game, startAt, (mc, s) -> {
         ClientAudit.Script.runCommand(mc, "time set noon");
         mc.options.fov().set(fov);
         mc.options.renderDistance().set(rd);
         mc.options.cloudStatus().set(CloudStatus.OFF);
         mc.options.broadcastOptions();
         look(mc, eye, target, GameType.SPECTATOR);
      });
      script.waitFor("loaded_" + label, game, startAt + 0.4F, 120.0F, HageQa.settled(eye.x, eye.z, Math.min(10, Math.max(4, rd - 2))));
   }

   private void cullingGate(ClientAudit.Script script, String name, double x, double z, int radius, float startAt) {
      Class<?> game = ClientAudit.InGame.class;
      script.action("clouds_off_" + name, game, startAt, (mc, s) -> mc.options.cloudStatus().set(CloudStatus.OFF));
      script.capture("cull_on_" + name, game, startAt + 0.4F);
      script.action("cull_off_" + name, game, startAt + 1.0F, (mc, s) -> mc.smartCull = false);
      script.waitFor("cull_off_settled_" + name, game, startAt + 1.2F, 60.0F, HageQa.settled(x, z, radius));
      script.capture("cull_off_" + name, game, 0.4F);
      script.action(
         "culling_" + name,
         game,
         0.9F,
         (mc, s) -> {
            mc.smartCull = true;
            mc.options.cloudStatus().set(this.savedClouds);
            Path dir = s.output().resolve("screenshots");
            int[] diff = diffTiles(dir.resolve("cull_on_" + name + ".png"), dir.resolve("cull_off_" + name + ".png"));
            HageQa.result(
               s,
               "culling_" + name,
               diff[0] <= 4,
               String.format(Locale.ROOT, "%d of %d tiles differ with occlusion culling off (allowed %d)", diff[0], diff[1], 4)
            );
         }
      );
   }

   private static void look(Minecraft mc, Vec3 eye, Vec3 target, GameType mode) throws Exception {
      double dx = target.x - eye.x;
      double dy = target.y - eye.y;
      double dz = target.z - eye.z;
      float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
      float pitch = (float)Math.toDegrees(-Math.atan2(dy, Math.hypot(dx, dz)));
      HageQa.teleport(mc, eye.x, eye.y - 1.62F, eye.z, yaw, pitch, mode);
   }

   private static int[] diffTiles(Path a, Path b) {
      try {
         int[] var28;
         try (
            InputStream ia = Files.newInputStream(a);
            InputStream ib = Files.newInputStream(b);
         ) {
            NativeImage na = NativeImage.read(ia);

            try {
               NativeImage nb = NativeImage.read(ib);

               try {
                  int cols = Math.min(na.getWidth(), nb.getWidth()) / 8;
                  int rows = Math.min(na.getHeight(), nb.getHeight()) / 8;
                  int bad = 0;

                  for (int r = 0; r < rows; r++) {
                     for (int c = 0; c < cols; c++) {
                        int changed = 0;

                        for (int y = r * 8; y < r * 8 + 8; y++) {
                           for (int x = c * 8; x < c * 8 + 8; x++) {
                              int pa = na.getPixel(x, y);
                              int pb = nb.getPixel(x, y);
                              int dr = Math.abs((pa >> 16 & 0xFF) - (pb >> 16 & 0xFF));
                              int dg = Math.abs((pa >> 8 & 0xFF) - (pb >> 8 & 0xFF));
                              int db = Math.abs((pa & 0xFF) - (pb & 0xFF));
                              if (dr + dg + db > 48) {
                                 changed++;
                              }
                           }
                        }

                        if (changed >= 32) {
                           bad++;
                        }
                     }
                  }

                  var28 = new int[]{bad, cols * rows};
               } catch (Throwable var23) {
                  if (nb != null) {
                     try {
                        nb.close();
                     } catch (Throwable var22) {
                        var23.addSuppressed(var22);
                     }
                  }

                  throw var23;
               }

               if (nb != null) {
                  nb.close();
               }
            } catch (Throwable var24) {
               if (na != null) {
                  try {
                     na.close();
                  } catch (Throwable var21) {
                     var24.addSuppressed(var21);
                  }
               }

               throw var24;
            }

            if (na != null) {
               na.close();
            }
         }

         return var28;
      } catch (IOException var27) {
         throw new IllegalStateException("Cannot compare culling screenshots", var27);
      }
   }

   private record WalkStats(double startY, double endY, double maxStepUp, int blocked) {
   }
}
