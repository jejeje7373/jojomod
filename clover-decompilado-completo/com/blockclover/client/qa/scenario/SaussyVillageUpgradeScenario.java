package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverBlocks;
import com.blockclover.worldgen.HageBaked;
import com.blockclover.worldgen.HageWorldgen;
import com.blockclover.worldgen.SaussyVillageUpgrade;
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
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public final class SaussyVillageUpgradeScenario implements ClientQaScenario {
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
      return "Promoted Saussy Village & Bridge: curved ravine bridge, Clover gate piers, sunset chapel & belfry, pitched cottages, custom oaks & save upgrade";
   }

   @Override
   public long timeoutSeconds() {
      return 900L;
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
      visitLook(script, "ravine_bridge", new Vec3(995.0, 99.0, 2340.0), new Vec3(950.0, 88.0, 2389.0), 58, 14, "noon", 1.8F);
      script.capture("saussy_ravine_bridge", game, 1.0F);
      this.cullingGate(script, "ravine_bridge", 995.0, 2340.0, 8, 1.5F);
      visitLook(script, "bridge_gate", new Vec3(957.0, 90.5, 2359.0), new Vec3(947.0, 90.0, 2396.0), 54, 12, "noon", 1.5F);
      script.action("verify_bridge_and_gate", game, 1.0F, (mc, s) -> {
         this.checkBridgeAndGate(mc, s);
         HageQa.onServer(mc, player -> {
            checkSaussySaveMigration(s, HageQa.hage(player));
            return null;
         });
      });
      script.capture("saussy_bridge_gate", game, 1.4F);
      visitLook(script, "bridge_arches", new Vec3(1002.0, 77.0, 2368.0), new Vec3(956.0, 78.0, 2372.0), 58, 12, "noon", 1.5F);
      script.capture("saussy_bridge_arches", game, 1.0F);
      visitLook(script, "chapel_sunset", new Vec3(950.0, 95.0, 2438.0), new Vec3(950.0, 94.0, 2469.0), 52, 12, "12350", 1.5F);
      script.action("verify_chapel_and_belfry", game, 1.0F, this::checkChapelAndBelfry);
      script.capture("saussy_chapel_sunset", game, 1.4F);
      visitLook(script, "village_square", new Vec3(973.0, 96.0, 2406.0), new Vec3(947.0, 89.0, 2450.0), 60, 12, "noon", 1.5F);
      script.action("verify_square_and_custom_trees", game, 1.0F, this::checkSquareAndTrees);
      script.capture("saussy_village_square", game, 1.4F);
      this.cullingGate(script, "village_square", 973.0, 2406.0, 8, 1.6F);
      visitLook(script, "cottage_lane", new Vec3(906.0, 93.0, 2448.0), new Vec3(926.0, 89.5, 2425.0), 56, 12, "12550", 1.5F);
      script.capture("saussy_cottage_lane", game, 1.0F);
      visitLook(script, "aerial_full", new Vec3(1042.0, 174.0, 2314.0), new Vec3(948.0, 86.0, 2418.0), 54, 16, "noon", 1.5F);
      script.capture("saussy_aerial_full", game, 1.4F);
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

   private void checkBridgeAndGate(Minecraft mc, ClientAudit.Script s) {
      Block gateCraft = (Block)CloverBlocks.BY_ID.get("saussy_gate_craft").get();
      IntegerProperty gateSec = (IntegerProperty)gateCraft.getStateDefinition().getProperty("section");
      int medallions = 0;

      for (int gx : new int[]{941, 953}) {
         BlockState st = mc.level.getBlockState(new BlockPos(gx, 95, 2395));
         if (st.is(gateCraft) && (Integer)st.getValue(gateSec) == 1 && st.getValue(HorizontalDirectionalBlock.FACING) == Direction.NORTH) {
            medallions++;
         }
      }

      HageQa.result(s, "north_gate_clover_medallions", medallions == 2, medallions + "/2 Clover medallions");
      boolean solidPiers = !mc.level.getBlockState(new BlockPos(943, 88, 2395)).isAir() && !mc.level.getBlockState(new BlockPos(951, 88, 2395)).isAir();
      boolean archKeystone = mc.level.getBlockState(new BlockPos(947, 91, 2396)).is(gateCraft);
      HageQa.result(s, "north_gate_solid_piers_and_arch", solidPiers && archKeystone, "solidPiers=" + solidPiers + ", archKeystone=" + archKeystone);
      Block setts = (Block)CloverBlocks.BY_ID.get("saussy_bridge_setts").get();
      boolean deckOk = mc.level.getBlockState(new BlockPos(947, 85, 2395)).is(setts);
      int deckObstructions = 0;
      int deckChecked = 0;

      for (int z = 2386; z <= 2394; z++) {
         for (int x = 945; x <= 949; x++) {
            int deckY = -1;

            for (int y = 88; y >= 85; y--) {
               if (mc.level.getBlockState(new BlockPos(x, y, z)).is(setts)) {
                  deckY = y;
                  break;
               }
            }

            if (deckY >= 0) {
               deckChecked++;
               if (!mc.level.getBlockState(new BlockPos(x, deckY + 1, z)).isAir() || !mc.level.getBlockState(new BlockPos(x, deckY + 2, z)).isAir()) {
                  deckObstructions++;
               }
            }
         }
      }

      boolean riverWater = false;

      for (int x = 945; x <= 972 && !riverWater; x++) {
         for (int z = 2358; z <= 2382 && !riverWater; z++) {
            for (int yx = 61; yx <= 69; yx++) {
               if (mc.level.getBlockState(new BlockPos(x, yx, z)).is(Blocks.WATER)) {
                  riverWater = true;
                  break;
               }
            }
         }
      }

      HageQa.result(
         s,
         "curved_bridge_deck_and_ravine_river",
         deckOk && riverWater && deckChecked >= 35 && deckObstructions == 0,
         "deckOk=" + deckOk + ", riverWater=" + riverWater + ", deckChecked=" + deckChecked + ", deckObstructions=" + deckObstructions
      );
   }

   private void checkChapelAndBelfry(Minecraft mc, ClientAudit.Script s) {
      Block chapelCraft = (Block)CloverBlocks.BY_ID.get("saussy_chapel_craft").get();
      Block belfrySpire = (Block)CloverBlocks.BY_ID.get("saussy_belfry_spire").get();
      IntegerProperty chapelSec = (IntegerProperty)chapelCraft.getStateDefinition().getProperty("section");
      IntegerProperty belfrySec = (IntegerProperty)belfrySpire.getStateDefinition().getProperty("section");
      BlockState rosette = mc.level.getBlockState(new BlockPos(947, 97, 2468));
      BlockState lancet = mc.level.getBlockState(new BlockPos(947, 99, 2468));
      BlockState gableFinial = mc.level.getBlockState(new BlockPos(947, 101, 2468));
      BlockState belfryFinial = mc.level.getBlockState(new BlockPos(954, 102, 2470));
      boolean ok = rosette.is(chapelCraft)
         && (Integer)rosette.getValue(chapelSec) == 0
         && lancet.is(chapelCraft)
         && (Integer)lancet.getValue(chapelSec) == 1
         && gableFinial.is(chapelCraft)
         && (Integer)gableFinial.getValue(chapelSec) == 5
         && belfryFinial.is(belfrySpire)
         && (Integer)belfryFinial.getValue(belfrySec) == 7;
      HageQa.result(
         s,
         "chapel_rosette_lancet_and_dual_finials",
         ok,
         "rosette=" + rosette + ", lancet=" + lancet + ", gableFinial=" + gableFinial + ", belfryFinial=" + belfryFinial
      );
   }

   private void checkSquareAndTrees(Minecraft mc, ClientAudit.Script s) {
      int clear = 0;

      for (int z = 2430; z <= 2458; z++) {
         for (int x = 929; x <= 965; x++) {
            boolean open = !mc.level.getBlockState(new BlockPos(x, 85, z)).isAir();

            for (int dy = 1; dy <= 4 && open; dy++) {
               if (!mc.level.getBlockState(new BlockPos(x, 85 + dy, z)).isAir()) {
                  open = false;
               }
            }

            if (open) {
               clear++;
            }
         }
      }

      HageQa.result(s, "clear_fight_square_1073", clear == 1073, clear + "/1073 clear square cells");
      Set<Block> forbidden = Set.of(Blocks.OAK_LEAVES, Blocks.DARK_OAK_LEAVES, Blocks.SPRUCE_LEAVES, Blocks.BIRCH_LEAVES, Blocks.OAK_FENCE, Blocks.OAK_LOG);
      int badTrees = 0;
      int customTrees = 0;
      Block oakCrown = (Block)CloverBlocks.BY_ID.get("saussy_oak_crown").get();
      Block bareTree = (Block)CloverBlocks.BY_ID.get("saussy_bare_tree").get();

      for (int z = 2396; z <= 2496; z++) {
         for (int x = 885; x <= 1009; x++) {
            for (int y = 85; y <= 104; y++) {
               Block b = mc.level.getBlockState(new BlockPos(x, y, z)).getBlock();
               if (forbidden.contains(b)) {
                  badTrees++;
               }

               if (b == oakCrown || b == bareTree) {
                  customTrees++;
               }
            }
         }
      }

      HageQa.result(
         s, "saussy_custom_trees_zero_vanilla", badTrees == 0 && customTrees > 40, "badVanillaTrees=" + badTrees + ", customSaussyTreeBlocks=" + customTrees
      );
   }

   private static void checkSaussySaveMigration(ClientAudit.Script s, ServerLevel level) {
      HageBaked baked = HageWorldgen.baked().getNow(null);
      BlockPos gateCenter = new BlockPos(947, 85, 2395);
      BlockPos playerPos = new BlockPos(947, 87, 2395);
      ChunkPos cp = ChunkPos.containing(gateCenter);
      LevelChunk detached = new LevelChunk(level, cp);
      baked.fillBeforeSaussy(
         cp.x(),
         cp.z(),
         detached.getMinY(),
         detached.getMaxY(),
         (lx, y, lz, st) -> detached.getSection(detached.getSectionIndex(y)).setBlockState(lx, y & 15, lz, st, false)
      );
      detached.setData(CloverAttachments.CONTINENT_TERRAIN_V1, true);
      setChunkState(detached, playerPos, Blocks.EMERALD_BLOCK.defaultBlockState());
      int first = SaussyVillageUpgrade.apply(detached);
      int second = SaussyVillageUpgrade.apply(detached);
      BlockState deckAfter = detached.getBlockState(gateCenter);
      BlockState playerAfter = detached.getBlockState(playerPos);
      boolean ok = first > 100
         && second == 0
         && SaussyVillageUpgrade.isApplied(detached)
         && deckAfter.is((Block)CloverBlocks.BY_ID.get("saussy_bridge_setts").get())
         && playerAfter.is(Blocks.EMERALD_BLOCK);
      HageQa.result(s, "saussy_v1_detached_save_migration", ok, "first=" + first + ", second=" + second + ", deck=" + deckAfter + ", player=" + playerAfter);
   }

   private static String blockId(Minecraft mc, BlockPos pos) {
      return BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(pos).getBlock()).toString();
   }

   private static void setChunkState(LevelChunk chunk, BlockPos pos, BlockState state) {
      LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(pos.getY()));
      section.setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state, false);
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
}
