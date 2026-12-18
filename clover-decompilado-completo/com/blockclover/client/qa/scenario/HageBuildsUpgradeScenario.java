package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverBlocks;
import com.blockclover.registry.CloverWideDoorBlock;
import com.blockclover.worldgen.HageLayoutUpgrade;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.CloudStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public final class HageBuildsUpgradeScenario implements ClientQaScenario {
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
      return "Hage Village build upgrade: visual parity views, Survival wide-door toggle, culling gate, churchyard invariants, tower_brick preservation, and builds_v1 save upgrade";
   }

   @Override
   public long timeoutSeconds() {
      return 900L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      script.action("setup", game, 1.0F, (mc, s) -> {
         this.savedWidth = mc.getWindow().getScreenWidth();
         this.savedHeight = mc.getWindow().getScreenHeight();
         this.savedFov = (Integer)mc.options.fov().get();
         this.savedRd = (Integer)mc.options.renderDistance().get();
         this.savedFovEffect = (Double)mc.options.fovEffectScale().get();
         this.savedClouds = (CloudStatus)mc.options.cloudStatus().get();
         HageQa.onServer(mc, player -> {
            this.savedLevel = player.level().dimension();
            this.savedPos = player.position();
            this.savedMode = player.gameMode();
            return null;
         });
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1600, 900);
         mc.options.fovEffectScale().set(0.0);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      script.command("clear_weather", game, 1.1F, "weather clear");
      visitAngle(script, "church_spawn", 61.5, 74.62, 37.5, -90.0F, -24.15F, 70, 14, 1.5F);
      script.capture("builds_church_spawn", game, 1.2F);
      this.cullingGate(script, "church_spawn", 61.5, 37.5, 12, 1.8F);
      visitLook(script, "church_portal", new Vec3(61.0, 76.2, 37.5), new Vec3(69.0, 76.2, 37.5), 62, 12, 1.2F);
      script.capture("builds_church_portal_closed", game, 1.0F);
      visitLook(script, "church_arch_oblique_north", new Vec3(60.5, 74.62, 30.5), new Vec3(68.5, 76.5, 37.5), 62, 12, 1.0F);
      script.capture("builds_church_arch_oblique_north", game, 1.0F);
      visitLook(script, "church_arch_oblique_south", new Vec3(60.5, 74.62, 44.5), new Vec3(68.5, 76.5, 37.5), 62, 12, 1.0F);
      script.capture("builds_church_arch_oblique_south", game, 1.0F);
      visitLook(script, "church_arch_distance", new Vec3(48.0, 74.62, 37.5), new Vec3(68.5, 76.8, 37.5), 56, 12, 1.0F);
      script.capture("builds_church_arch_distance", game, 1.0F);
      visitLook(script, "church_arch_interior", new Vec3(75.5, 75.62, 37.5), new Vec3(68.0, 76.8, 37.5), 64, 12, 1.0F);
      script.capture("builds_church_arch_interior", game, 1.0F);
      visitLook(script, "church_portal_reframe", new Vec3(61.0, 76.2, 37.5), new Vec3(69.0, 76.2, 37.5), 62, 12, 1.0F);
      script.action("church_wide_door_open", game, 1.8F, (mc, s) -> HageQa.onServer(mc, player -> {
         ServerLevel level = HageQa.hage(player);
         player.setGameMode(GameType.SURVIVAL);
         testWideDoorToggle(s, level, player, "church", new BlockPos(68, 74, 37), Direction.WEST, 0, true);
         player.setGameMode(GameType.SPECTATOR);
         return null;
      }));
      script.waitFor("church_door_open_settled", game, 2.2F, 30.0F, HageQa.settled(61.0, 37.5, 6));
      script.capture("builds_church_portal_open", game, 1.0F);
      script.action("church_wide_door_close", game, 1.8F, (mc, s) -> HageQa.onServer(mc, player -> {
         ServerLevel level = HageQa.hage(player);
         player.setGameMode(GameType.SURVIVAL);
         testWideDoorClose(s, level, player, "church", new BlockPos(68, 74, 38), new BlockPos(68, 74, 37), Direction.WEST, 0);
         player.setGameMode(GameType.SPECTATOR);
         return null;
      }));
      visitAngle(script, "church_side", 40.5, 76.82, 64.5, -127.23F, -3.86F, 60, 14, 2.2F);
      script.capture("builds_church_side", game, 1.0F);
      visitLook(script, "orphanage_veranda", new Vec3(64.5, 76.0, 68.0), new Vec3(77.0, 76.3, 67.5), 62, 12, 1.8F);
      script.capture("builds_orphanage_veranda", game, 1.0F);
      script.action("churchyard_and_upgrade", game, 1.8F, (mc, s) -> HageQa.onServer(mc, player -> {
         ServerLevel level = HageQa.hage(player);
         checkChurchyardInvariants(s, level);
         checkBuildsUpgradeDelta(s, level);
         return null;
      }));
      visitLook(script, "village_well", new Vec3(6.0, 75.5, 6.0), new Vec3(0.5, 74.5, 0.5), 58, 12, 2.2F);
      script.capture("builds_village_well", game, 1.0F);
      visitLook(script, "cottage_front", new Vec3(-31.5, 76.0, 6.5), new Vec3(-31.5, 75.0, -7.0), 62, 12, 1.8F);
      script.capture("builds_cottage_front", game, 1.0F);
      this.cullingGate(script, "cottage_front", -31.5, 6.5, 10, 1.8F);
      visitLook(script, "two_storey", new Vec3(-56.0, 77.5, 11.5), new Vec3(-63.5, 77.0, -4.5), 62, 12, 1.2F);
      script.capture("builds_two_storey", game, 1.0F);
      visitLook(script, "farmhouse_porch", new Vec3(-6.0, 76.0, 117.5), new Vec3(9.0, 76.0, 117.5), 62, 12, 1.8F);
      script.capture("builds_farmhouse_porch", game, 1.0F);
      visitLook(script, "barn_front", new Vec3(-205.5, 76.5, 61.5), new Vec3(-196.0, 76.5, 61.5), 62, 12, 1.8F);
      script.capture("builds_barn_closed", game, 1.0F);
      script.action("barn_wide_door_open", game, 1.8F, (mc, s) -> HageQa.onServer(mc, player -> {
         ServerLevel level = HageQa.hage(player);
         player.setGameMode(GameType.SURVIVAL);
         testWideDoorToggle(s, level, player, "barn", new BlockPos(-197, 74, 61), Direction.WEST, 6, true);
         player.setGameMode(GameType.SPECTATOR);
         return null;
      }));
      script.waitFor("barn_door_open_settled", game, 2.2F, 30.0F, HageQa.settled(-205.5, 61.5, 6));
      script.capture("builds_barn_open", game, 1.0F);
      script.action("barn_wide_door_close", game, 1.8F, (mc, s) -> HageQa.onServer(mc, player -> {
         ServerLevel level = HageQa.hage(player);
         player.setGameMode(GameType.SURVIVAL);
         testWideDoorClose(s, level, player, "barn", new BlockPos(-197, 75, 60), new BlockPos(-197, 74, 61), Direction.WEST, 6);
         player.setGameMode(GameType.SPECTATOR);
         return null;
      }));
      visitAngle(script, "tower_lane", 174.0, 108.62, -199.5, 90.0F, 0.54F, 66, 14, 2.2F);
      script.capture("builds_tower_lane", game, 1.0F);
      script.action(
         "tower_masonry_check",
         game,
         1.8F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel level = HageQa.hage(player);
               BlockState eave = level.getBlockState(new BlockPos(119, 127, -210));
               HageQa.result(
                  s,
                  "lane_turret_cone_custom",
                  eave.is((Block)CloverBlocks.BY_ID.get("hage_tower_detail").get()),
                  "West gate turret cone at (119,127,-210): " + eave
               );
               int towerBrickCount = 0;
               Block towerBrick = (Block)CloverBlocks.BY_ID.get("tower_brick").get();

               for (int x = 195; x <= 245; x++) {
                  for (int z = -225; z <= -175; z++) {
                     if (level.getBlockState(new BlockPos(x, 120, z)).is(towerBrick)) {
                        towerBrickCount++;
                     }
                  }
               }

               HageQa.result(
                  s,
                  "tower_preserves_original_brick",
                  towerBrickCount > 20,
                  towerBrickCount + " original blockclover:tower_brick blocks found on Grimoire Tower at y=120"
               );
               return null;
            }
         )
      );
      visitAngle(script, "tower_caps", 140.0, 128.0, -200.0, 90.0F, -6.0F, 62, 12, 2.2F);
      script.capture("builds_tower_caps", game, 1.0F);
      visitAngle(script, "tower_overview", 137.5, 138.0, -114.5, -135.0F, -8.52F, 55, 22, 1.8F);
      script.capture("builds_tower_overview", game, 1.5F);
      script.action("restore", game, 2.5F, (mc, s) -> {
         mc.smartCull = true;
         mc.options.cloudStatus().set(this.savedClouds);
         ClientAudit.Script.runCommand(mc, "time set noon");
         HageQa.onServer(mc, player -> {
            ServerLevel back = player.level().getServer().getLevel(this.savedLevel);
            player.setGameMode(this.savedMode);
            return player.teleportTo(back, this.savedPos.x, this.savedPos.y, this.savedPos.z, Set.of(), 0.0F, 0.0F, true);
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
      script.done(game, 3.5F);
   }

   private static void visitLook(ClientAudit.Script script, String name, Vec3 eye, Vec3 target, int fov, int rd, float startAt) {
      double dx = target.x - eye.x;
      double dy = target.y - eye.y;
      double dz = target.z - eye.z;
      float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
      float pitch = (float)Math.toDegrees(-Math.atan2(dy, Math.hypot(dx, dz)));
      visitAngle(script, name, eye.x, eye.y, eye.z, yaw, pitch, fov, rd, startAt);
   }

   private static void visitAngle(ClientAudit.Script script, String name, double x, double y, double z, float yaw, float pitch, int fov, int rd, float startAt) {
      Class<?> game = ClientAudit.InGame.class;
      script.action("go_" + name, game, startAt, (mc, s) -> {
         ClientAudit.Script.runCommand(mc, "time set noon");
         mc.options.fov().set(fov);
         mc.options.renderDistance().set(rd);
         mc.options.broadcastOptions();
         HageQa.teleport(mc, x, y - 1.62F, z, yaw, pitch, GameType.SPECTATOR);
      });
      script.waitFor("loaded_" + name, game, startAt + 0.4F, 90.0F, HageQa.settled(x, z, Math.max(4, rd - 2)));
   }

   private void cullingGate(ClientAudit.Script script, String view, double x, double z, int radius, float startAt) {
      Class<?> game = ClientAudit.InGame.class;
      script.action("clouds_off_" + view, game, startAt, (mc, s) -> mc.options.cloudStatus().set(CloudStatus.OFF));
      script.capture("cull_on_" + view, game, startAt + 0.4F);
      script.action("cull_off_" + view, game, startAt + 1.0F, (mc, s) -> mc.smartCull = false);
      script.waitFor("cull_off_settled_" + view, game, startAt + 1.2F, 60.0F, HageQa.settled(x, z, radius));
      script.capture("cull_off_" + view, game, 0.4F);
      script.action("culling_" + view, game, 0.9F, (mc, s) -> {
         mc.smartCull = true;
         mc.options.cloudStatus().set(this.savedClouds);
         compareCulling(s, view);
      });
   }

   private static void testWideDoorToggle(
      ClientAudit.Script s, ServerLevel level, ServerPlayer player, String tag, BlockPos midBot, Direction facing, int styleBase, boolean wantOpen
   ) {
      CloverWideDoorBlock door = (CloverWideDoorBlock)CloverBlocks.BY_ID.get("hage_wide_entry").get();
      Direction leftDir = facing.getClockWise();
      InteractionResult result = player.gameMode
         .useItemOn(player, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(midBot), facing, midBot, false));
      int matching = 0;

      for (int r = 0; r <= 1; r++) {
         for (int c = 0; c <= 2; c++) {
            BlockPos cell = midBot.above(r).relative(leftDir, 1 - c);
            BlockState st = level.getBlockState(cell);
            if (st.is(door)
               && st.getValue(HorizontalDirectionalBlock.FACING) == facing
               && (Integer)st.getValue(door.sectionProperty()) == styleBase + r * 3 + c
               && (Boolean)st.getValue(CloverWideDoorBlock.OPEN) == wantOpen) {
               matching++;
            }
         }
      }

      boolean midClear = level.getBlockState(midBot).getCollisionShape(level, midBot).isEmpty()
         && level.getBlockState(midBot.above()).getCollisionShape(level, midBot.above()).isEmpty();
      boolean jambsSolid = !level.getBlockState(midBot.relative(leftDir, 1)).getCollisionShape(level, midBot.relative(leftDir, 1)).isEmpty()
         && !level.getBlockState(midBot.relative(leftDir, -1)).getCollisionShape(level, midBot.relative(leftDir, -1)).isEmpty();
      HageQa.result(
         s,
         tag + "_wide_door_opens_in_survival",
         matching == 6 && midClear && jambsSolid,
         matching + "/6 cells open=" + wantOpen + ", midClear=" + midClear + ", jambsSolid=" + jambsSolid + " (" + result + ")"
      );
   }

   private static void testWideDoorClose(
      ClientAudit.Script s, ServerLevel level, ServerPlayer player, String tag, BlockPos clickCell, BlockPos midBot, Direction facing, int styleBase
   ) {
      CloverWideDoorBlock door = (CloverWideDoorBlock)CloverBlocks.BY_ID.get("hage_wide_entry").get();
      Direction leftDir = facing.getClockWise();
      InteractionResult result = player.gameMode
         .useItemOn(player, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(clickCell), facing, clickCell, false));
      int closed = 0;

      for (int r = 0; r <= 1; r++) {
         for (int c = 0; c <= 2; c++) {
            BlockPos cell = midBot.above(r).relative(leftDir, 1 - c);
            BlockState st = level.getBlockState(cell);
            if (st.is(door) && (Integer)st.getValue(door.sectionProperty()) == styleBase + r * 3 + c && !(Boolean)st.getValue(CloverWideDoorBlock.OPEN)) {
               closed++;
            }
         }
      }

      boolean midBlocked = !level.getBlockState(midBot).getCollisionShape(level, midBot).isEmpty();
      HageQa.result(
         s,
         tag + "_wide_door_closes_from_outer_cell",
         closed == 6 && midBlocked,
         closed + "/6 cells closed after clicking " + clickCell.toShortString() + ", midBlocked=" + midBlocked + " (" + result + ")"
      );
   }

   private static void checkChurchyardInvariants(ClientAudit.Script s, ServerLevel level) {
      int clear = 0;

      for (int z = 47; z <= 59; z++) {
         BlockPos floor = new BlockPos(81, 72, z);
         if (!level.getBlockState(floor).getCollisionShape(level, floor).isEmpty()
            && level.getBlockState(floor.above()).getCollisionShape(level, floor.above()).isEmpty()
            && level.getBlockState(floor.above(2)).getCollisionShape(level, floor.above(2)).isEmpty()) {
            clear++;
         }
      }

      String chapelFoot = BuiltInRegistries.BLOCK.getKey(level.getBlockState(new BlockPos(81, 73, 46)).getBlock()).getPath();
      String hearthWall = BuiltInRegistries.BLOCK.getKey(level.getBlockState(new BlockPos(81, 73, 60)).getBlock()).getPath();
      String stove = BuiltInRegistries.BLOCK.getKey(level.getBlockState(new BlockPos(74, 73, 47)).getBlock()).getPath();
      boolean gateOk = level.getBlockState(new BlockPos(58, 73, 37)).is(Blocks.DARK_OAK_FENCE_GATE);
      boolean orphanFront = level.getBlockState(new BlockPos(76, 73, 68)).is(Blocks.DARK_OAK_DOOR);
      boolean orphanRear = level.getBlockState(new BlockPos(86, 73, 69)).is(Blocks.SPRUCE_DOOR);
      HageQa.result(
         s,
         "churchyard_invariants",
         clear == 13
            && chapelFoot.contains("fieldstone")
            && hearthWall.equals("church_brick")
            && stove.equals("hage_yard_stove")
            && gateOk
            && orphanFront
            && orphanRear,
         clear
            + "/13 open cols, foot="
            + chapelFoot
            + ", hearth="
            + hearthWall
            + ", stove="
            + stove
            + ", gate="
            + gateOk
            + ", orphanDoors="
            + orphanFront
            + "/"
            + orphanRear
      );
   }

   private static void checkBuildsUpgradeDelta(ClientAudit.Script s, ServerLevel level) {
      BlockPos portalMid = new BlockPos(68, 74, 37);
      BlockPos editedCell = new BlockPos(68, 74, 38);
      ChunkPos cp = new ChunkPos(portalMid.getX() >> 4, portalMid.getZ() >> 4);
      LevelChunk detached = new LevelChunk(level, cp);
      BlockState oldDoor = (BlockState)((BlockState)((BlockState)((BlockState)((BlockState)Blocks.DARK_OAK_DOOR
                     .defaultBlockState()
                     .setValue(DoorBlock.FACING, Direction.WEST))
                  .setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER))
               .setValue(DoorBlock.HINGE, DoorHingeSide.LEFT))
            .setValue(DoorBlock.OPEN, false))
         .setValue(DoorBlock.POWERED, false);
      writeCell(detached, portalMid, oldDoor);
      writeCell(detached, editedCell, Blocks.DIAMOND_BLOCK.defaultBlockState());
      int changes = HageLayoutUpgrade.HAGE_BUILDS.apply(detached);
      CloverWideDoorBlock wideDoor = (CloverWideDoorBlock)CloverBlocks.BY_ID.get("hage_wide_entry").get();
      BlockState upgraded = detached.getBlockState(portalMid);
      boolean upgradedOk = changes > 0
         && upgraded.is(wideDoor)
         && upgraded.getValue(HorizontalDirectionalBlock.FACING) == Direction.WEST
         && !(Boolean)upgraded.getValue(CloverWideDoorBlock.OPEN)
         && (Integer)upgraded.getValue(wideDoor.sectionProperty()) == 1;
      boolean preservedEdit = detached.getBlockState(editedCell).is(Blocks.DIAMOND_BLOCK);
      writeCell(detached, portalMid, Blocks.GOLD_BLOCK.defaultBlockState());
      int secondPass = HageLayoutUpgrade.HAGE_BUILDS.apply(detached);
      LevelChunk live = level.getChunkSource().getChunkNow(cp.x(), cp.z());
      boolean liveMarked = live != null && Boolean.TRUE.equals(live.getExistingDataOrNull(CloverAttachments.HAGE_BUILDS_V1));
      HageQa.result(
         s,
         "builds_v1_detached_upgrade",
         upgradedOk && preservedEdit && secondPass == 0 && detached.getBlockState(portalMid).is(Blocks.GOLD_BLOCK) && liveMarked,
         "changes=" + changes + ", upgraded=" + upgraded + ", editKept=" + preservedEdit + ", secondPass=" + secondPass + ", liveMarked=" + liveMarked
      );
   }

   private static void writeCell(LevelChunk chunk, BlockPos pos, BlockState state) {
      chunk.getSection(chunk.getSectionIndex(pos.getY())).setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state);
   }

   private static void compareCulling(ClientAudit.Script s, String view) throws IOException {
      Path dir = s.output().resolve("screenshots");
      NativeImage on = readImage(dir.resolve("cull_on_" + view + ".png"));

      try {
         NativeImage off = readImage(dir.resolve("cull_off_" + view + ".png"));

         try {
            int w = Math.min(on.getWidth(), off.getWidth());
            int h = Math.min(on.getHeight(), off.getHeight());
            int tiles = 0;
            int firstX = -1;
            int firstY = -1;

            for (int ty = 0; ty + 8 <= h; ty += 8) {
               for (int tx = 0; tx + 8 <= w; tx += 8) {
                  int differing = 0;

                  for (int y = ty; y < ty + 8; y++) {
                     for (int x = tx; x < tx + 8; x++) {
                        int a = on.getPixel(x, y);
                        int b = off.getPixel(x, y);

                        for (int shift = 0; shift < 24; shift += 8) {
                           if (Math.abs((a >> shift & 0xFF) - (b >> shift & 0xFF)) > 48) {
                              differing++;
                              break;
                           }
                        }
                     }
                  }

                  if (differing >= 32 && tiles++ == 0) {
                     firstX = tx;
                     firstY = ty;
                  }
               }
            }

            HageQa.result(
               s,
               "culling_" + view,
               tiles <= 4,
               String.format(
                  Locale.ROOT,
                  "%d of %d tiles differ with occlusion culling off (allowed %d)%s",
                  tiles,
                  w / 8 * (h / 8),
                  4,
                  tiles == 0 ? "" : ", first at pixel " + firstX + "," + firstY
               )
            );
         } catch (Throwable var20) {
            if (off != null) {
               try {
                  off.close();
               } catch (Throwable var19) {
                  var20.addSuppressed(var19);
               }
            }

            throw var20;
         }

         if (off != null) {
            off.close();
         }
      } catch (Throwable var21) {
         if (on != null) {
            try {
               on.close();
            } catch (Throwable var18) {
               var21.addSuppressed(var18);
            }
         }

         throw var21;
      }

      if (on != null) {
         on.close();
      }
   }

   private static NativeImage readImage(Path png) throws IOException {
      NativeImage var2;
      try (InputStream in = Files.newInputStream(png)) {
         var2 = NativeImage.read(in);
      }

      return var2;
   }
}
