package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverBlocks;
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
import net.minecraft.core.Direction.Axis;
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
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public final class RouteBuildsUpgradeScenario implements ClientQaScenario {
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
      return "Hage-to-Kikka route, mountain dungeons, and Hage farm upgrade: visual parity views, Survival farm gate toggle, culling gates, and route_builds_v1 save upgrade";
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
      visitLook(script, "farm_gate", new Vec3(-201.5, 74.5, -57.2), new Vec3(-204.0, 73.2, -51.5), 62, 12, 1.5F);
      script.capture("route_farm_gate_closed", game, 1.2F);
      this.cullingGate(script, "farm_gate", -201.5, -57.2, 10, 1.8F);
      script.action("farm_gate_survival_open", game, 1.6F, (mc, s) -> HageQa.onServer(mc, player -> {
         ServerLevel level = HageQa.hage(player);
         player.setGameMode(GameType.SURVIVAL);
         testFarmGateToggle(s, level, player, new BlockPos(-204, 72, -54), true);
         player.setGameMode(GameType.SPECTATOR);
         return null;
      }));
      script.waitFor("farm_gate_open_settled", game, 2.0F, 30.0F, HageQa.settled(-201.5, -57.2, 6));
      script.capture("route_farm_gate_open", game, 1.0F);
      script.action("farm_gate_survival_close_and_upgrade", game, 1.6F, (mc, s) -> HageQa.onServer(mc, player -> {
         ServerLevel level = HageQa.hage(player);
         player.setGameMode(GameType.SURVIVAL);
         testFarmGateToggle(s, level, player, new BlockPos(-204, 72, -54), false);
         player.setGameMode(GameType.SPECTATOR);
         checkFarmUpgradeDelta(s, level);
         return null;
      }));
      visitLook(script, "farm_cart", new Vec3(-200.0, 73.5, -24.5), new Vec3(-204.0, 72.2, -19.5), 60, 12, 2.0F);
      script.capture("route_farm_cart", game, 1.0F);
      visitLook(script, "farm_scarecrow", new Vec3(-212.5, 74.5, 34.5), new Vec3(-217.0, 74.2, 36.0), 58, 12, 1.8F);
      script.capture("route_farm_scarecrow", game, 1.0F);
      visitLook(script, "stranded_cart", new Vec3(1196.0, 90.0, -10.5), new Vec3(1189.0, 89.2, -13.0), 58, 12, 2.0F);
      script.capture("route_stranded_cart", game, 1.0F);
      visitLook(script, "mill_waterwheel", new Vec3(1430.0, 101.8, 86.5), new Vec3(1429.0, 97.5, 93.0), 68, 14, 2.0F);
      script.capture("route_mill_waterwheel", game, 1.0F);
      this.cullingGate(script, "mill_waterwheel", 1430.0, 86.5, 10, 1.8F);
      script.action("mill_upgrade_delta", game, 1.6F, (mc, s) -> HageQa.onServer(mc, player -> {
         checkMillUpgradeDelta(s, HageQa.hage(player));
         return null;
      }));
      visitLook(script, "mill_portal", new Vec3(1404.0, 96.2, 103.5), new Vec3(1413.0, 96.5, 103.5), 60, 12, 2.0F);
      script.capture("route_mill_portal", game, 1.0F);
      visitLook(script, "mill_hamlet", new Vec3(1388.0, 97.0, 92.0), new Vec3(1381.0, 95.5, 85.0), 64, 12, 1.8F);
      script.capture("route_mill_hamlet", game, 1.0F);
      visitLook(script, "watchfort", new Vec3(1972.0, 137.0, 109.0), new Vec3(1981.0, 136.5, 97.0), 64, 14, 2.0F);
      script.capture("route_watchfort", game, 1.0F);
      visitLook(script, "caravan_rest", new Vec3(1998.0, 138.0, 71.0), new Vec3(1998.0, 137.5, 62.0), 64, 14, 1.8F);
      script.capture("route_caravan_rest", game, 1.0F);
      visitLook(script, "underpass", new Vec3(1778.0, 113.5, 167.0), new Vec3(1766.0, 114.0, 167.0), 64, 12, 2.0F);
      script.capture("route_underpass", game, 1.0F);
      visitLook(script, "kikka_pass", new Vec3(2687.0, 123.0, -352.0), new Vec3(2703.0, 122.5, -351.0), 64, 12, 2.0F);
      script.capture("route_kikka_pass", game, 1.0F);
      visitLook(script, "copper_hoist", new Vec3(1335.5, 112.5, -60.0), new Vec3(1330.0, 115.0, -65.0), 68, 12, 2.0F);
      script.capture("route_copper_hoist", game, 1.0F);
      visitLook(script, "copper_roots", new Vec3(1356.0, 113.0, -83.0), new Vec3(1352.0, 114.5, -96.0), 68, 12, 1.8F);
      script.capture("route_copper_roots", game, 1.0F);
      visitLook(script, "palevault_gate", new Vec3(2084.5, 114.5, 97.5), new Vec3(2084.5, 116.5, 107.0), 64, 14, 2.0F);
      script.capture("route_palevault_gate", game, 1.0F);
      visitLook(script, "palevault_wheel", new Vec3(2089.5, 115.0, 174.5), new Vec3(2089.5, 117.0, 185.0), 68, 12, 2.0F);
      script.capture("route_palevault_wheel", game, 1.0F);
      this.cullingGate(script, "palevault_wheel", 2089.5, 174.5, 8, 1.8F);
      script.action("restore", game, 2.2F, (mc, s) -> {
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
      script.done(game, 3.2F);
   }

   private static void visitLook(ClientAudit.Script script, String name, Vec3 eye, Vec3 target, int fov, int rd, float startAt) {
      double dx = target.x - eye.x;
      double dy = target.y - eye.y;
      double dz = target.z - eye.z;
      float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
      float pitch = (float)Math.toDegrees(-Math.atan2(dy, Math.hypot(dx, dz)));
      Class<?> game = ClientAudit.InGame.class;
      script.action("go_" + name, game, startAt, (mc, s) -> {
         ClientAudit.Script.runCommand(mc, "time set noon");
         mc.options.fov().set(fov);
         mc.options.renderDistance().set(rd);
         mc.options.broadcastOptions();
         HageQa.teleport(mc, eye.x, eye.y - 1.62F, eye.z, yaw, pitch, GameType.SPECTATOR);
      });
      script.waitFor("loaded_" + name, game, startAt + 0.4F, 90.0F, HageQa.settled(eye.x, eye.z, Math.max(4, rd - 2)));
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

   private static void testFarmGateToggle(ClientAudit.Script s, ServerLevel level, ServerPlayer player, BlockPos pos, boolean wantOpen) {
      Block entry = (Block)CloverBlocks.BY_ID.get("hage_field_entry").get();
      InteractionResult result = player.gameMode
         .useItemOn(player, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
      BlockState st = level.getBlockState(pos);
      boolean openMatches = st.is(entry) && (Boolean)st.getValue(FenceGateBlock.OPEN) == wantOpen;
      boolean colMatches = st.getCollisionShape(level, pos).isEmpty() == wantOpen;
      HageQa.result(
         s,
         wantOpen ? "farm_gate_opens_in_survival" : "farm_gate_closes_in_survival",
         openMatches && colMatches,
         "state=" + st + ", collisionEmpty=" + st.getCollisionShape(level, pos).isEmpty() + " (" + result + ")"
      );
   }

   private static void checkFarmUpgradeDelta(ClientAudit.Script s, ServerLevel level) {
      BlockPos gatePos = new BlockPos(-204, 72, -54);
      BlockPos editedPos = new BlockPos(-205, 72, -54);
      ChunkPos cp = new ChunkPos(gatePos.getX() >> 4, gatePos.getZ() >> 4);
      LevelChunk detached = new LevelChunk(level, cp);
      BlockState oldGate = (BlockState)((BlockState)((BlockState)((BlockState)Blocks.SPRUCE_FENCE_GATE
                  .defaultBlockState()
                  .setValue(FenceGateBlock.FACING, Direction.NORTH))
               .setValue(FenceGateBlock.IN_WALL, false))
            .setValue(FenceGateBlock.OPEN, false))
         .setValue(FenceGateBlock.POWERED, false);
      writeCell(detached, gatePos, oldGate);
      writeCell(detached, editedPos, Blocks.DIAMOND_BLOCK.defaultBlockState());
      int changes = HageLayoutUpgrade.ROUTE_BUILDS.apply(detached);
      BlockState upgraded = detached.getBlockState(gatePos);
      boolean upgradedOk = changes > 0
         && upgraded.is((Block)CloverBlocks.BY_ID.get("hage_field_entry").get())
         && upgraded.getValue(FenceGateBlock.FACING) == Direction.NORTH
         && !(Boolean)upgraded.getValue(FenceGateBlock.OPEN);
      boolean keptEdit = detached.getBlockState(editedPos).is(Blocks.DIAMOND_BLOCK);
      writeCell(detached, gatePos, Blocks.GOLD_BLOCK.defaultBlockState());
      int secondPass = HageLayoutUpgrade.ROUTE_BUILDS.apply(detached);
      LevelChunk live = level.getChunkSource().getChunkNow(cp.x(), cp.z());
      boolean liveMarked = live != null && Boolean.TRUE.equals(live.getExistingDataOrNull(CloverAttachments.HAGE_ROUTE_BUILDS_V1));
      HageQa.result(
         s,
         "route_builds_v1_farm_detached_upgrade",
         upgradedOk && keptEdit && secondPass == 0 && detached.getBlockState(gatePos).is(Blocks.GOLD_BLOCK) && liveMarked,
         "changes=" + changes + ", upgraded=" + upgraded + ", editKept=" + keptEdit + ", secondPass=" + secondPass + ", liveMarked=" + liveMarked
      );
   }

   private static void checkMillUpgradeDelta(ClientAudit.Script s, ServerLevel level) {
      BlockPos hubPos = new BlockPos(1429, 97, 93);
      ChunkPos cp = new ChunkPos(hubPos.getX() >> 4, hubPos.getZ() >> 4);
      LevelChunk detached = new LevelChunk(level, cp);
      detached.setData(CloverAttachments.HAGE_EAST_BAKED, true);
      writeCell(detached, hubPos, (BlockState)Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Axis.Z));
      int changes = HageLayoutUpgrade.ROUTE_BUILDS.apply(detached);
      BlockState upgraded = detached.getBlockState(hubPos);
      boolean ok = changes > 0 && upgraded.is((Block)CloverBlocks.BY_ID.get("route_waterwheel").get());
      HageQa.result(s, "route_builds_v1_mill_detached_upgrade", ok, "changes=" + changes + ", upgraded=" + upgraded);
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
