package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverBlocks;
import com.blockclover.worldgen.HageBaked;
import com.blockclover.worldgen.HageWorldgen;
import com.blockclover.worldgen.SquadCapitalBuildsUpgrade;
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
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public final class SquadBuildsUpgradeScenario implements ClientQaScenario {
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
      return "Promoted 9 Squad Headquarters + custom tree variants + sculpted Clover Royal Capital trees: visual parity, culling gates & SCU1 save upgrades";
   }

   @Override
   public long timeoutSeconds() {
      return 1200L;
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
      visitLook(script, "dawn_front", new Vec3(3722.0, 146.0, -3270.0), new Vec3(3722.0, 141.0, -3322.0), 62, 12, 1.8F);
      script.capture("squad_golden_dawn_front", game, 1.0F);
      visitLook(script, "dawn_conifers", new Vec3(3768.0, 134.0, -3296.0), new Vec3(3754.0, 131.0, -3316.0), 62, 10, 1.5F);
      script.capture("squad_golden_dawn_trees", game, 1.0F);
      this.cullingGate(script, "dawn_trees", 3768.0, -3296.0, 8, 1.5F);
      script.action("verify_squad_builds_upgrade", game, 1.2F, (mc, s) -> HageQa.onServer(mc, player -> {
         checkSquadUpgradeDelta(s, HageQa.hage(player));
         return null;
      }));
      visitLook(script, "rose_front", new Vec3(4540.0, 136.0, 1044.0), new Vec3(4537.0, 134.0, 1018.0), 62, 10, 1.8F);
      script.capture("squad_blue_rose_front", game, 1.0F);
      visitLook(script, "rose_winter_garden", new Vec3(4602.5, 125.6, 982.5), new Vec3(4610.0, 128.0, 996.0), 68, 10, 1.5F);
      script.capture("squad_blue_rose_winter_garden", game, 1.0F);
      visitLook(script, "peacock_pergola_sakura", new Vec3(3886.0, 99.0, 1564.0), new Vec3(3897.0, 95.5, 1534.0), 64, 12, 1.8F);
      script.capture("squad_coral_peacock_sakura", game, 1.0F);
      visitLook(script, "peacock_pergola", new Vec3(3874.5, 97.5, 1550.0), new Vec3(3874.5, 97.0, 1506.0), 64, 10, 1.5F);
      script.capture("squad_coral_peacock_pergola", game, 1.0F);
      this.cullingGate(script, "peacock_pergola", 3874.5, 1550.0, 8, 1.5F);
      visitLook(script, "eagles_trees", new Vec3(4726.0, 192.5, -692.0), new Vec3(4742.0, 191.0, -714.0), 62, 10, 1.8F);
      script.capture("squad_silver_eagles_trees", game, 1.0F);
      visitLook(script, "lion_front", new Vec3(4054.0, 134.0, 836.0), new Vec3(4061.0, 131.0, 796.0), 62, 10, 1.8F);
      script.capture("squad_crimson_lion_trees", game, 1.0F);
      visitLook(script, "bulls_front", new Vec3(2446.0, 93.0, 1252.0), new Vec3(2442.0, 93.0, 1226.0), 62, 10, 1.8F);
      script.capture("squad_black_bulls_front", game, 1.0F);
      visitLook(script, "bulls_hall", new Vec3(2442.5, 89.0, 1223.5), new Vec3(2442.5, 93.0, 1205.0), 70, 10, 1.5F);
      script.capture("squad_black_bulls_hall", game, 1.0F);
      visitLook(script, "orca_trees", new Vec3(4834.0, 111.5, -2016.0), new Vec3(4846.0, 109.5, -2042.0), 62, 10, 1.8F);
      script.capture("squad_purple_orca_trees", game, 1.0F);
      visitLook(script, "deer_trees", new Vec3(2954.0, 101.0, 2242.0), new Vec3(2966.0, 99.0, 2216.0), 62, 10, 1.8F);
      script.capture("squad_aqua_deer_trees", game, 1.0F);
      visitLook(script, "capital_boulevard", new Vec3(4386.0, 439.0, -149.0), new Vec3(4540.0, 444.0, -149.0), 66, 14, 2.2F);
      script.capture("capital_royal_boulevard_trees", game, 1.2F);
      visitLook(script, "capital_forecourt", new Vec3(4480.0, 434.0, -149.0), new Vec3(4510.0, 436.0, -182.0), 64, 12, 1.8F);
      script.capture("capital_forecourt_conifers", game, 1.0F);
      this.cullingGate(script, "capital_forecourt", 4480.0, -149.0, 10, 1.5F);
      script.action("verify_capital_trees_upgrade", game, 1.2F, (mc, s) -> HageQa.onServer(mc, player -> {
         checkCapitalTreesUpgradeDelta(s, HageQa.hage(player));
         return null;
      }));
      script.action("cleanup", game, 2.2F, (mc, s) -> {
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
      script.done(game, 3.2F);
   }

   private static void checkSquadUpgradeDelta(ClientAudit.Script s, ServerLevel level) {
      BlockPos treeRoot = new BlockPos(3755, 128, -3312);
      BlockPos playerBlock = new BlockPos(3756, 129, -3312);
      ChunkPos cp = ChunkPos.containing(treeRoot);
      LevelChunk detached = new LevelChunk(level, cp);
      detached.setData(CloverAttachments.CONTINENT_TERRAIN_V1, true);
      detached.setData(CloverAttachments.SQUAD_HEADQUARTERS_V1, true);
      setChunkState(detached, treeRoot, Blocks.SPRUCE_LOG.defaultBlockState());
      setChunkState(detached, playerBlock, Blocks.EMERALD_BLOCK.defaultBlockState());
      int first = SquadCapitalBuildsUpgrade.SQUAD_BUILDS.apply(detached);
      int second = SquadCapitalBuildsUpgrade.SQUAD_BUILDS.apply(detached);
      boolean ok = first > 0
         && second == 0
         && detached.getBlockState(treeRoot).is((Block)CloverBlocks.BY_ID.get("squad_gold_spruce_wood").get())
         && detached.getBlockState(playerBlock).is(Blocks.EMERALD_BLOCK);
      HageQa.result(
         s,
         "squad_builds_v1_detached_upgrade_preserves_player_edit",
         ok,
         "first=" + first + ", second=" + second + ", root=" + detached.getBlockState(treeRoot) + ", player=" + detached.getBlockState(playerBlock)
      );
   }

   private static void checkCapitalTreesUpgradeDelta(ClientAudit.Script s, ServerLevel level) {
      BlockPos treeRoot = new BlockPos(4507, 432, -180);
      BlockPos playerBlock = new BlockPos(4508, 432, -180);
      ChunkPos cp = ChunkPos.containing(treeRoot);
      LevelChunk detached = new LevelChunk(level, cp);
      detached.setData(CloverAttachments.CONTINENT_TERRAIN_V1, true);
      detached.setData(CloverAttachments.ROYAL_CAPITAL_V1, true);
      setChunkState(detached, treeRoot, ((Block)CloverBlocks.BY_ID.get("capital_surface_hage_oak_core").get()).defaultBlockState());
      setChunkState(detached, playerBlock, Blocks.EMERALD_BLOCK.defaultBlockState());
      int first = SquadCapitalBuildsUpgrade.CAPITAL_TREES.apply(detached);
      int second = SquadCapitalBuildsUpgrade.CAPITAL_TREES.apply(detached);
      boolean ok = first > 0
         && second == 0
         && detached.getBlockState(treeRoot).is((Block)CloverBlocks.BY_ID.get("squad_gold_spruce_wood").get())
         && detached.getBlockState(playerBlock).is(Blocks.EMERALD_BLOCK);
      HageQa.result(
         s,
         "capital_trees_v1_detached_upgrade_preserves_player_edit",
         ok,
         "first=" + first + ", second=" + second + ", root=" + detached.getBlockState(treeRoot) + ", player=" + detached.getBlockState(playerBlock)
      );
   }

   private static void setChunkState(LevelChunk chunk, BlockPos pos, BlockState state) {
      chunk.getSection(chunk.getSectionIndex(pos.getY())).setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state, false);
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
      script.action("culling_" + name, game, 0.9F, (mc, s) -> {
         mc.smartCull = true;
         mc.options.cloudStatus().set(this.savedClouds);
         compareCulling(s, name);
      });
   }

   private static void compareCulling(ClientAudit.Script s, String view) throws IOException {
      Path dir = s.output().resolve("screenshots");

      try (
         InputStream ia = Files.newInputStream(dir.resolve("cull_on_" + view + ".png"));
         InputStream ib = Files.newInputStream(dir.resolve("cull_off_" + view + ".png"));
      ) {
         NativeImage on = NativeImage.read(ia);

         try {
            NativeImage off = NativeImage.read(ib);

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
            } catch (Throwable var24) {
               if (off != null) {
                  try {
                     off.close();
                  } catch (Throwable var23) {
                     var24.addSuppressed(var23);
                  }
               }

               throw var24;
            }

            if (off != null) {
               off.close();
            }
         } catch (Throwable var25) {
            if (on != null) {
               try {
                  on.close();
               } catch (Throwable var22) {
                  var25.addSuppressed(var22);
               }
            }

            throw var25;
         }

         if (on != null) {
            on.close();
         }
      }
   }

   private static void look(Minecraft mc, Vec3 eye, Vec3 target, GameType mode) throws Exception {
      double dx = target.x - eye.x;
      double dy = target.y - eye.y;
      double dz = target.z - eye.z;
      float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
      float pitch = (float)Math.toDegrees(-Math.atan2(dy, Math.hypot(dx, dz)));
      HageQa.teleport(mc, eye.x, eye.y - 1.62F, eye.z, yaw, pitch, mode);
   }
}
