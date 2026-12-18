package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.ContinentalOverhaulUpgrade;
import com.blockclover.worldgen.ContinentalTerrain;
import com.blockclover.worldgen.ContinentalWondersData;
import com.blockclover.worldgen.HageBaked;
import com.blockclover.worldgen.HageWorldgen;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public final class ContinentalOverhaulScenario implements ClientQaScenario {
   private static final float EYE = 1.62F;
   private static final int CULL_PIXEL_DIFF = 48;
   private static final int CULL_TILE_PIXELS = 32;
   private static final int CULL_TILES_ALLOWED = 6;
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
      return "Continental Terrain Overhaul: 17 custom blocks, frozen Spade lakes, dramatic relief, 25 unique 1-of-1 wonders, Hage lock & save upgrade";
   }

   @Override
   public long timeoutSeconds() {
      return 1200L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      int[] clear = new int[]{0};
      script.waitFor("screens_closed", ClientAudit.AnyScreen.class, 0.5F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         clear[0] = mc.gui.screen() == null ? clear[0] + 1 : 0;
         return clear[0] >= 10;
      });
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
                  HageQa.result(
                     s,
                     "wonders_25_loaded",
                     baked != null && baked.wonders.wonders().size() == 25,
                     baked == null ? "baked null" : "wonders=" + baked.wonders.wonders().size() + ", chunks=" + baked.wonders.chunkCount()
                  );
                  checkSaveMigration(s, HageQa.hage(player));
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
      visitWonder(script, "01_heart_karst_pillars", "heart_karst_pillar_forest", -112.0, 62.0, 118.0, 0.0, 26.0, 0.0, 60, 14, "noon");
      script.capture("01_heart_karst_pillars", game, 1.0F);
      visitWonder(script, "02_heart_polnfrume_aqueduct", "heart_polnfrume_hanging_aqueduct", -150.0, 74.0, 128.0, 0.0, 18.0, 0.0, 62, 16, "noon");
      script.action("verify_polnfrume_aqueduct", game, 0.8F, (mc, s) -> HageQa.onServer(mc, player -> {
         ServerLevel level = HageQa.hage(player);
         HageBaked baked = HageWorldgen.baked().getNow(null);
         ContinentalWondersData.Wonder w = baked.wonders.find("heart_polnfrume_hanging_aqueduct");
         boolean placed = false;

         for (int y = w.minY(); y <= w.maxY() && !placed; y++) {
            if (!level.getBlockState(new BlockPos(w.x(), y, w.z())).isAir()) {
               placed = true;
            }
         }

         HageQa.result(s, "polnfrume_aqueduct_blocks_placed", placed && w.maxX() - w.minX() >= 250, "placed=" + placed + ", spanX=" + (w.maxX() - w.minX()));
         return null;
      }));
      script.capture("02_heart_polnfrume_aqueduct", game, 1.2F);
      visitWonder(script, "03_heart_world_tree", "heart_great_spirit_world_tree", 108.0, 66.0, 108.0, 0.0, 36.0, 0.0, 62, 14, "noon");
      script.capture("03_heart_world_tree", game, 1.0F);
      visitWonder(script, "04_diamond_geode_foundry", "diamond_sunken_geode_foundry", 90.0, 52.0, 92.0, 0.0, 22.0, 0.0, 60, 12, "noon");
      script.capture("04_diamond_geode_foundry", game, 1.0F);
      this.cullingGate(script, "diamond_geode", 830.0, -6748.0, 11, 1.2F);
      visitWonder(script, "05_diamond_crystal_spine", "diamond_shattered_crystal_spine", 104.0, 68.0, 108.0, 0.0, 24.0, 0.0, 62, 14, "noon");
      script.capture("05_diamond_crystal_spine", game, 1.0F);
      visitWonder(script, "06_spade_leviathan_frozen_lake", "spade_glacial_leviathan_ribs", 96.0, 46.0, 98.0, 0.0, 14.0, 0.0, 62, 14, "noon");
      script.action(
         "verify_spade_frozen_lake",
         game,
         0.8F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel level = HageQa.hage(player);
               HageBaked baked = HageWorldgen.baked().getNow(null);
               ContinentalTerrain.Column iceCol = baked.continent.sample(-5350, -1850);
               BlockState top = level.getBlockState(new BlockPos(-5350, iceCol.height(), -1850));
               String id = BuiltInRegistries.BLOCK.getKey(top.getBlock()).toString();
               boolean isIce = id.equals("blockclover:spade_glacier_ice") || id.equals("minecraft:packed_ice") || id.equals("minecraft:blue_ice");
               HageQa.result(
                  s, "spade_high_cirque_tarn_solid_ice", iceCol.water() == -1 && isIce, "y=" + iceCol.height() + ", water=" + iceCol.water() + ", top=" + id
               );
               return null;
            }
         )
      );
      script.capture("06_spade_leviathan_frozen_lake", game, 1.2F);
      visitWonder(script, "07_spade_frostfang_cathedral", "spade_frostfang_cathedral", 98.0, 56.0, 108.0, 0.0, 24.0, 0.0, 62, 12, "noon");
      script.capture("07_spade_frostfang_cathedral", game, 1.0F);
      this.cullingGate(script, "spade_cathedral", -7342.0, 3628.0, 11, 1.2F);
      visitWonder(script, "08_clover_yultim_hotspring", "clover_yultim_hotspring_sanctuary", 92.0, 56.0, -78.0, 0.0, 14.0, 0.0, 62, 14, "noon");
      script.capture("08_clover_yultim_hotspring", game, 1.0F);
      visitWonder(script, "09_clover_border_keep_bridge", "clover_border_watch_keep_bridge", 96.0, 44.0, 96.0, 0.0, 14.0, 0.0, 60, 14, "noon");
      script.capture("09_clover_border_keep_bridge", game, 1.0F);
      visitWonder(script, "10_neutral_gravito_citadel", "neutral_gravito_inverted_citadel", 102.0, 58.0, 102.0, 0.0, 28.0, 0.0, 62, 14, "noon");
      script.capture("10_neutral_gravito_citadel", game, 1.0F);
      visitWonder(script, "11_neutral_fallen_sword", "neutral_colossal_fallen_sword", -104.0, 68.0, 102.0, 0.0, 32.0, 0.0, 62, 14, "noon");
      script.capture("11_neutral_fallen_sword", game, 1.0F);
      visitLook(script, "12_hage_protected", new Vec3(48.5, 105.0, 66.0), new Vec3(80.5, 76.0, 50.0), 60, 12, "noon", 1.2F);
      script.action(
         "verify_hage_untouched",
         game,
         0.8F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel level = HageQa.hage(player);
               String ground = BuiltInRegistries.BLOCK.getKey(level.getBlockState(new BlockPos(61, 72, 37)).getBlock()).toString();
               String stove = BuiltInRegistries.BLOCK.getKey(level.getBlockState(new BlockPos(74, 73, 47)).getBlock()).toString();
               HageQa.result(
                  s,
                  "hage_churchyard_untouched",
                  ground.equals("blockclover:hage_village_earth") && stove.equals("blockclover:hage_yard_stove"),
                  "ground=" + ground + ", stove=" + stove
               );
               return null;
            }
         )
      );
      script.capture("12_hage_protected", game, 1.2F);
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

   private static void visitWonder(
      ClientAudit.Script script,
      String label,
      String wonderId,
      double dx,
      double dy,
      double dz,
      double tx,
      double ty,
      double tz,
      int fov,
      int rd,
      String timeSpec
   ) {
      Class<?> game = ClientAudit.InGame.class;
      Predicate<Minecraft>[] settledRef = new Predicate[1];
      script.action("go_" + label, game, 1.2F, (mc, s) -> {
         HageBaked baked = HageWorldgen.baked().getNow(null);
         ContinentalWondersData.Wonder w = baked.wonders.find(wonderId);
         if (w == null) {
            throw new IllegalStateException("Unknown wonder: " + wonderId);
         } else {
            double eyeX = w.x() + dx;
            double eyeZ = w.z() + dz;
            ContinentalTerrain.Column groundAtEye = baked.continent.sample((int)Math.floor(eyeX), (int)Math.floor(eyeZ));
            double safeEyeY = Math.max(w.y() + dy, Math.max(groundAtEye.height(), groundAtEye.water()) + 28.0);
            Vec3 eye = new Vec3(eyeX, safeEyeY, eyeZ);
            Vec3 target = new Vec3(w.x() + tx, w.y() + ty, w.z() + tz);
            settledRef[0] = HageQa.settled(eye.x, eye.z, Math.min(11, Math.max(4, rd - 1)));
            ClientAudit.Script.runCommand(mc, "time set " + timeSpec);
            mc.options.fov().set(fov);
            mc.options.renderDistance().set(rd);
            mc.options.cloudStatus().set(CloudStatus.OFF);
            mc.options.broadcastOptions();
            look(mc, eye, target, GameType.SPECTATOR);
         }
      });
      script.waitFor("loaded_" + label, ClientAudit.AnyScreen.class, 1.6F, 120.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.gui.screen() != null ? false : settledRef[0] != null && settledRef[0].test(mc);
      });
   }

   private static void visitLook(ClientAudit.Script script, String label, Vec3 eye, Vec3 target, int fov, int rd, String timeSpec, float startAt) {
      Class<?> game = ClientAudit.InGame.class;
      script.action("go_" + label, game, startAt, (mc, s) -> {
         ClientAudit.Script.runCommand(mc, "time set " + timeSpec);
         mc.options.fov().set(fov);
         mc.options.renderDistance().set(rd);
         mc.options.cloudStatus().set(CloudStatus.OFF);
         mc.options.broadcastOptions();
         look(mc, eye, target, GameType.SPECTATOR);
      });
      Predicate<Minecraft> settled = HageQa.settled(eye.x, eye.z, Math.min(8, Math.max(4, rd - 2)));
      script.waitFor("loaded_" + label, ClientAudit.AnyScreen.class, startAt + 0.4F, 120.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.gui.screen() != null ? false : settled.test(mc);
      });
   }

   private static void checkSaveMigration(ClientAudit.Script s, ServerLevel level) {
      HageBaked baked = HageWorldgen.baked().getNow(null);
      ContinentalWondersData.Wonder geode = baked.wonders.find("diamond_sunken_geode_foundry");
      BlockPos anchor = new BlockPos(geode.x(), geode.y() + 4, geode.z());
      BlockPos playerPos = new BlockPos(geode.x(), geode.maxY() + 3, geode.z());
      ChunkPos cp = ChunkPos.containing(anchor);
      LevelChunk detached = new LevelChunk(level, cp);
      baked.fillBeforeWonders(
         cp.x(),
         cp.z(),
         detached.getMinY(),
         detached.getMaxY(),
         (lx, y, lz, st) -> detached.getSection(detached.getSectionIndex(y)).setBlockState(lx, y & 15, lz, st, false)
      );
      detached.setData(CloverAttachments.CONTINENT_TERRAIN_V1, true);
      setChunkState(detached, playerPos, Blocks.EMERALD_BLOCK.defaultBlockState());
      int first = ContinentalOverhaulUpgrade.apply(detached);
      int second = ContinentalOverhaulUpgrade.apply(detached);
      BlockState playerAfter = detached.getBlockState(playerPos);
      boolean ok = first > 100 && second == 0 && ContinentalOverhaulUpgrade.isApplied(detached) && playerAfter.is(Blocks.EMERALD_BLOCK);
      HageQa.result(s, "continent_overhaul_v1_detached_save_migration", ok, "first=" + first + ", second=" + second + ", player=" + playerAfter);
   }

   private static void setChunkState(LevelChunk chunk, BlockPos pos, BlockState state) {
      LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(pos.getY()));
      section.setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state, false);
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
               diff[0] <= 6,
               String.format(Locale.ROOT, "%d of %d tiles differ with occlusion culling off (allowed %d)", diff[0], diff[1], 6)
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
}
