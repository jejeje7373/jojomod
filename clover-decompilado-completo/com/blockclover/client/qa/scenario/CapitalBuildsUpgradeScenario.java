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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.lwjgl.glfw.GLFW;

public final class CapitalBuildsUpgradeScenario implements ClientQaScenario {
   private static final float EYE = 1.62F;
   private static final BlockPos MARKET_TOUCH = new BlockPos(2941, 126, -97);
   private static final BlockPos MARKET_LINTEL = new BlockPos(2941, 129, -97);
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
      return "Kikka, hidden Black Market, Exam Arena & Clover Royal Capital upgrade: visual parity, touch-to-open secret bazaar, culling gates & capital_builds_v1 save upgrade";
   }

   @Override
   public long timeoutSeconds() {
      return 1000L;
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
      visitLook(script, "kikka_hage_gate", new Vec3(2778.0, 123.8, -146.5), new Vec3(2802.0, 128.5, -146.5), 62, 12, 1.5F);
      script.capture("capital_kikka_hage_gate", game, 1.2F);
      visitLook(script, "kikka_high_street", new Vec3(2965.0, 127.0, -146.5), new Vec3(3002.0, 134.0, -157.0), 62, 12, 1.8F);
      script.capture("capital_kikka_high_street", game, 1.0F);
      this.cullingGate(script, "kikka_street", 2965.0, -146.5, 8, 1.8F);
      visitLook(script, "kikka_turret", new Vec3(3244.0, 136.5, -241.0), new Vec3(3266.0, 136.0, -251.0), 58, 12, 1.8F);
      script.capture("capital_kikka_turret", game, 1.0F);
      visitLook(script, "public_market", new Vec3(2907.4, 126.62, -119.75), new Vec3(2936.0, 127.2, -120.0), 66, 10, 1.8F);
      script.capture("capital_kikka_public_market", game, 1.0F);
      visitLook(script, "bm_closed", new Vec3(2941.5, 126.62, -100.5), new Vec3(2941.5, 126.5, -97.0), 62, 10, 1.8F);
      script.capture("capital_black_market_closed", game, 1.0F);
      script.action("bm_stand_outside", game, 1.4F, (mc, s) -> {
         mc.options.fov().set(66);
         look(mc, new Vec3(2941.5, 126.62, -98.5), Vec3.atCenterOf(MARKET_TOUCH), GameType.SURVIVAL);
      });
      script.waitFor(
         "bm_ready_to_touch",
         game,
         1.6F,
         20.0F,
         mc -> mc.player != null && mc.player.onGround() && Math.abs(mc.player.getZ() + 98.5) < 0.2 && panelState(mc.level, false)
      );
      script.action("bm_touch_secret_brick", game, 1.8F, (mc, s) -> {
         HitResult hit = mc.player.pick(4.0, 1.0F, false);
         boolean aimed = hit instanceof BlockHitResult bhr && hit.getType() == Type.BLOCK && bhr.getBlockPos().equals(MARKET_TOUCH);
         HageQa.result(s, "black_market_aimed_at_secret_brick", aimed, "hit=" + hit.getLocation());
         if (aimed) {
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, (BlockHitResult)hit);
         }
      });
      script.waitFor("bm_panel_opened", game, 2.0F, 12.0F, mc -> panelState(mc.level, true));
      script.action("bm_verify_panel_and_lintel", game, 2.2F, (mc, s) -> {
         boolean ok = HageQa.onServer(mc, player -> {
            ServerLevel hage = HageQa.hage(player);
            return panelState(hage, true) && blockId(hage, MARKET_LINTEL).equals("kikka_alley_brick");
         });
         HageQa.result(s, "black_market_secret_wall_opens_in_survival", ok, "12 panel cells air & permanent lintel=" + blockId(mc.level, MARKET_LINTEL));
      });
      script.capture("capital_black_market_open", game, 2.5F);
      visitLook(script, "bm_upper", new Vec3(2937.5, 126.4, -84.0), new Vec3(2917.0, 123.0, -82.5), 70, 10, 1.8F);
      script.waitFor("bm_auto_closed_behind_player", game, 2.2F, 15.0F, mc -> panelState(mc.level, false));
      script.action(
         "bm_verify_hidden_room_and_upgrade",
         game,
         2.4F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel level = HageQa.hage(player);
               String coffer = blockId(level, new BlockPos(2920, 123, -80));
               String broom = blockId(level, new BlockPos(2922, 123, -80));
               String rug = blockId(level, new BlockPos(2920, 123, -79));
               String lantern = blockId(level, new BlockPos(2920, 124, -79));
               int light = level.getBrightness(LightLayer.BLOCK, new BlockPos(2921, 123, -81));
               boolean roomOk = coffer.equals("kikka_blackmarket_wares")
                  && broom.equals("kikka_blackmarket_wares")
                  && rug.equals("kikka_bazaar_rug")
                  && lantern.equals("kikka_market_craft")
                  && light >= 10;
               HageQa.result(
                  s,
                  "black_market_hidden_room_upgraded_and_lit",
                  roomOk,
                  "coffer=" + coffer + ", broom=" + broom + ", rug=" + rug + ", lantern=" + lantern + ", light=" + light
               );
               checkBlackMarketUpgradeDelta(s, level);
               return null;
            }
         )
      );
      script.capture("capital_black_market_upper", game, 1.0F);
      visitLook(script, "bm_room", new Vec3(2916.0, 123.62, -82.3), new Vec3(2941.5, 125.8, -82.6), 72, 10, 1.8F);
      script.capture("capital_black_market_room", game, 1.0F);
      this.cullingGate(script, "black_market", 2916.0, -82.3, 6, 1.8F);
      visitLook(script, "arena_gate", new Vec3(3090.0, 128.5, -146.5), new Vec3(3116.0, 132.5, -146.5), 62, 12, 1.8F);
      script.capture("capital_arena_gate_banner", game, 1.0F);
      visitLook(script, "arena_clover", new Vec3(3146.0, 168.0, -146.5), new Vec3(3185.0, 124.0, -146.5), 64, 14, 2.0F);
      script.action("arena_clover_upgrade_delta", game, 2.2F, (mc, s) -> HageQa.onServer(mc, player -> {
         checkArenaCloverUpgradeDelta(s, HageQa.hage(player));
         return null;
      }));
      script.capture("capital_arena_floor_clover", game, 1.0F);
      this.cullingGate(script, "arena_clover", 3146.0, -146.5, 10, 1.8F);
      visitLook(script, "arena_thrones", new Vec3(3229.0, 137.5, -138.0), new Vec3(3236.0, 137.0, -147.0), 56, 10, 1.8F);
      script.capture("capital_arena_captains_thrones", game, 1.0F);
      visitLook(script, "royal_wards", new Vec3(4082.0, 453.0, 5.0), new Vec3(3920.0, 334.0, -128.0), 68, 18, 2.0F);
      script.capture("capital_royal_wards", game, 1.2F);
      visitLook(script, "clover_castle", new Vec3(4405.0, 476.0, -151.0), new Vec3(4630.0, 505.0, -149.0), 72, 22, 2.0F);
      script.waitFor(
         "castle_spires_loaded",
         game,
         2.4F,
         120.0F,
         mc -> mc.level != null && !mc.level.getBlockState(new BlockPos(4619, 642, -205)).isAir() && mc.levelRenderer.hasRenderedAllSections()
      );
      script.capture("capital_clover_castle", game, 1.2F);
      visitLook(script, "throne_hall", new Vec3(4576.0, 437.5, -149.0), new Vec3(4612.0, 444.0, -149.0), 68, 10, 1.8F);
      script.capture("capital_throne_hall", game, 1.0F);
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
      Class<?> game = ClientAudit.InGame.class;
      script.action("go_" + name, game, startAt, (mc, s) -> {
         ClientAudit.Script.runCommand(mc, "time set noon");
         mc.options.fov().set(fov);
         mc.options.renderDistance().set(rd);
         mc.options.broadcastOptions();
         look(mc, eye, target, GameType.SPECTATOR);
      });
      script.waitFor("loaded_" + name, game, startAt + 0.4F, 120.0F, HageQa.settled(eye.x, eye.z, Math.min(10, Math.max(4, rd - 2))));
   }

   private static void look(Minecraft mc, Vec3 eye, Vec3 target, GameType mode) throws Exception {
      double dx = target.x - eye.x;
      double dy = target.y - eye.y;
      double dz = target.z - eye.z;
      float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
      float pitch = (float)Math.toDegrees(-Math.atan2(dy, Math.hypot(dx, dz)));
      HageQa.teleport(mc, eye.x, eye.y - 1.62F, eye.z, yaw, pitch, mode);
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

   private static boolean panelState(Level level, boolean wantOpen) {
      for (int x = 2940; x <= 2942; x++) {
         for (int y = 125; y <= 128; y++) {
            BlockPos pos = new BlockPos(x, y, -97);
            boolean open = level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
            if (wantOpen ? !open : !blockId(level, pos).equals("kikka_alley_brick")) {
               return false;
            }
         }
      }

      return true;
   }

   private static String blockId(Level level, BlockPos pos) {
      return BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath();
   }

   private static void checkBlackMarketUpgradeDelta(ClientAudit.Script s, ServerLevel level) {
      BlockPos lanternPos = new BlockPos(2920, 124, -79);
      BlockPos editedPos = new BlockPos(2920, 123, -80);
      ChunkPos cp = new ChunkPos(lanternPos.getX() >> 4, lanternPos.getZ() >> 4);
      LevelChunk detached = new LevelChunk(level, cp);
      detached.setData(CloverAttachments.HAGE_EAST_BAKED, true);
      writeCell(detached, lanternPos, (BlockState)Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
      writeCell(detached, editedPos, Blocks.DIAMOND_BLOCK.defaultBlockState());
      int changes = HageLayoutUpgrade.CAPITAL_BUILDS.apply(detached);
      BlockState upgraded = detached.getBlockState(lanternPos);
      boolean upgradedOk = changes > 0 && upgraded.is((Block)CloverBlocks.BY_ID.get("kikka_market_craft").get());
      boolean keptEdit = detached.getBlockState(editedPos).is(Blocks.DIAMOND_BLOCK);
      writeCell(detached, lanternPos, Blocks.GOLD_BLOCK.defaultBlockState());
      int secondPass = HageLayoutUpgrade.CAPITAL_BUILDS.apply(detached);
      LevelChunk live = level.getChunkSource().getChunkNow(cp.x(), cp.z());
      boolean liveMarked = live != null && Boolean.TRUE.equals(live.getExistingDataOrNull(CloverAttachments.HAGE_CAPITAL_BUILDS_V1));
      HageQa.result(
         s,
         "capital_builds_v1_black_market_detached_upgrade",
         upgradedOk && keptEdit && secondPass == 0 && detached.getBlockState(lanternPos).is(Blocks.GOLD_BLOCK) && liveMarked,
         "changes=" + changes + ", upgraded=" + upgraded + ", editKept=" + keptEdit + ", secondPass=" + secondPass + ", liveMarked=" + liveMarked
      );
   }

   private static void checkArenaCloverUpgradeDelta(ClientAudit.Script s, ServerLevel level) {
      BlockPos centerPos = new BlockPos(3183, 124, -147);
      BlockPos editedPos = new BlockPos(3184, 124, -147);
      ChunkPos cp = new ChunkPos(centerPos.getX() >> 4, centerPos.getZ() >> 4);
      LevelChunk detached = new LevelChunk(level, cp);
      detached.setData(CloverAttachments.HAGE_EAST_BAKED, true);
      BlockState oldPaver = ((Block)CloverBlocks.BY_ID.get("kikka_arena_paver_bed_buff").get()).defaultBlockState();
      writeCell(detached, centerPos, oldPaver);
      writeCell(detached, editedPos, Blocks.EMERALD_BLOCK.defaultBlockState());
      int changes = HageLayoutUpgrade.CAPITAL_BUILDS.apply(detached);
      BlockState upgraded = detached.getBlockState(centerPos);
      boolean upgradedOk = changes > 0 && upgraded.is((Block)CloverBlocks.BY_ID.get("capital_gilded_gold").get());
      boolean keptEdit = detached.getBlockState(editedPos).is(Blocks.EMERALD_BLOCK);
      int secondPass = HageLayoutUpgrade.CAPITAL_BUILDS.apply(detached);
      HageQa.result(
         s,
         "capital_builds_v1_arena_clover_detached_upgrade",
         upgradedOk && keptEdit && secondPass == 0,
         "changes=" + changes + ", upgraded=" + upgraded + ", editKept=" + keptEdit + ", secondPass=" + secondPass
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
