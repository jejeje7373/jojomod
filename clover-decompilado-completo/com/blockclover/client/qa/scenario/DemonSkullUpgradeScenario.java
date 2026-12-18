package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.registry.CloverBlocks;
import com.blockclover.worldgen.HageBaked;
import com.blockclover.worldgen.HageLayoutUpgrade;
import com.blockclover.worldgen.HageWorldgen;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.lwjgl.glfw.GLFW;

public final class DemonSkullUpgradeScenario implements ClientQaScenario {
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
      return "Promoted Hage Demon Skull & Ribcage: sculpted slopes, teeth, centered Wizard King, broken horns/ribs, custom foliage & HGL2 save upgrade";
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
      visitLook(script, "skull_front", new Vec3(-225.0, 138.0, 21.0), new Vec3(-395.0, 138.0, 21.0), 62, 16, 1.8F);
      script.capture("demon_skull_front_wide", game, 1.0F);
      this.cullingGate(script, "skull_front", -225.0, 21.0, 10, 1.5F);
      visitLook(script, "cranium_teeth", new Vec3(-310.0, 96.0, 16.0), new Vec3(-365.0, 88.0, 16.0), 64, 12, 1.5F);
      script.capture("demon_skull_cranium_teeth", game, 1.0F);
      visitLook(script, "wizard_king", new Vec3(-382.0, 215.0, 24.0), new Vec3(-401.0, 212.0, 22.0), 50, 12, 1.5F);
      script.action("verify_wizard_king_and_skull_upgrade", game, 1.0F, (mc, s) -> {
         checkCenteredWizardKing(mc, s);
         HageQa.onServer(mc, player -> {
            checkSkullCrownUpgradeDelta(s, HageQa.hage(player));
            return null;
         });
      });
      script.capture("demon_skull_wizard_king_centered", game, 1.4F);
      visitLook(script, "broken_horn", new Vec3(-355.0, 222.0, 145.0), new Vec3(-420.0, 202.0, 92.0), 58, 12, 1.5F);
      script.capture("demon_skull_broken_horn", game, 1.0F);
      visitLook(script, "inside_mouth", new Vec3(-420.0, 59.5, 10.5), new Vec3(-358.0, 74.0, 10.5), 68, 12, 1.5F);
      script.action("verify_mouth_passage_and_vines", game, 1.0F, this::checkMouthPassageAndVines);
      script.capture("demon_skull_inside_mouth", game, 1.4F);
      visitLook(script, "ribcage_arches", new Vec3(-585.0, 152.0, 105.0), new Vec3(-685.0, 112.0, 12.0), 62, 16, 1.5F);
      script.action("verify_ribcage_upgrade", game, 1.0F, (mc, s) -> HageQa.onServer(mc, player -> {
         checkRibcageUpgradeDelta(s, HageQa.hage(player));
         return null;
      }));
      script.capture("demon_ribcage_arches", game, 1.4F);
      this.cullingGate(script, "ribcage_arches", -585.0, 105.0, 10, 1.8F);
      visitLook(script, "ribcage_spine", new Vec3(-696.5, 58.0, 7.5), new Vec3(-618.5, 92.0, 15.5), 68, 12, 1.5F);
      script.capture("demon_ribcage_spine_walk", game, 1.0F);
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

   private static void checkCenteredWizardKing(Minecraft mc, ClientAudit.Script script) {
      BitSet sections = new BitSet();
      int count = 0;
      int missingModel = 0;
      int wrongFacing = 0;

      for (BlockPos pos : BlockPos.betweenClosed(-403, 208, 19, -399, 217, 24)) {
         if (blockId(mc, pos).equals("blockclover:first_wizard_king")) {
            BlockState state = mc.level.getBlockState(pos);
            Property<? extends Comparable<?>> section = state.getBlock().getStateDefinition().getProperty("section");
            count++;
            if (section != null && state.getValue(section) instanceof Integer index) {
               sections.set(index);
            }

            if (state.getValue(BlockStateProperties.HORIZONTAL_FACING) != Direction.WEST) {
               wrongFacing++;
            }

            List<BakedQuad> quads = HageSurfaceQa.quads(mc, pos, null, true);
            if (quads.isEmpty()
               || quads.stream().anyMatch(q -> !q.materialInfo().sprite().contents().name().getPath().startsWith("block/first_wizard_king_sheet_"))) {
               missingModel++;
            }
         }
      }

      HageQa.result(
         script,
         "centered_wizard_king_41_sections",
         count == 41 && sections.nextClearBit(3) == 44 && !sections.get(0) && !sections.get(1) && !sections.get(2) && wrongFacing == 0 && missingModel == 0,
         count + " blocks, " + sections.cardinality() + " sections, wrongFacing=" + wrongFacing + ", missingModel=" + missingModel
      );
      int solidUnder = 0;
      List<BlockPos> footSupport = List.of(
         new BlockPos(-402, 209, 21), new BlockPos(-401, 209, 21), new BlockPos(-400, 209, 21), new BlockPos(-401, 209, 20), new BlockPos(-401, 209, 22)
      );

      for (BlockPos posx : footSupport) {
         if (blockId(mc, posx).equals("blockclover:demon_bone")) {
            solidUnder++;
         }
      }

      HageQa.result(
         script, "solid_bone_under_wizard_king", solidUnder == footSupport.size(), solidUnder + "/" + footSupport.size() + " solid demon_bone cells at y=209"
      );
      int oldPitSolid = 0;
      List<BlockPos> oldPit = List.of(new BlockPos(-402, 209, 30), new BlockPos(-402, 209, 29), new BlockPos(-401, 209, 29));

      for (BlockPos posxx : oldPit) {
         if (blockId(mc, posxx).equals("blockclover:demon_bone")) {
            oldPitSolid++;
         }
      }

      boolean oldBodyGone = mc.level.getBlockState(new BlockPos(-401, 211, 29)).isAir();
      HageQa.result(
         script,
         "old_statue_pit_repaired",
         oldPitSolid == oldPit.size() && oldBodyGone,
         oldPitSolid + "/" + oldPit.size() + " old pit cells restored to demon_bone, oldBodyGone=" + oldBodyGone
      );
   }

   private void checkMouthPassageAndVines(Minecraft mc, ClientAudit.Script script) {
      Block vine = (Block)CloverBlocks.BY_ID.get("demon_vine_drape").get();
      boolean vineWalkthrough = vine.defaultBlockState().getCollisionShape(mc.level, BlockPos.ZERO).isEmpty()
         && !vine.defaultBlockState().getShape(mc.level, BlockPos.ZERO).isEmpty();
      HageQa.result(script, "demon_vine_drape_walkthrough", vineWalkthrough, "empty collision + non-empty selection shape");
      double previous = 67.0;
      int walkable = 0;

      for (int x = -349; x >= -517; x--) {
         double top = 0.0;

         for (int y = 54; y <= 67; y++) {
            BlockPos pos = new BlockPos(x, y, 10);
            VoxelShape shape = mc.level.getBlockState(pos).getCollisionShape(mc.level, pos);
            if (!shape.isEmpty()) {
               top = y + shape.max(Axis.Y);
            }
         }

         BlockPos feet = BlockPos.containing(x, Math.ceil(top), 10.0);
         if (top > 0.0
            && Math.abs(top - previous) <= 0.51
            && mc.level.getBlockState(feet).getCollisionShape(mc.level, feet).isEmpty()
            && mc.level.getBlockState(feet.above()).getCollisionShape(mc.level, feet.above()).isEmpty()) {
            walkable++;
         }

         previous = top;
      }

      HageQa.result(script, "continuous_mouth_to_neck_169", walkable == 169, walkable + "/169 supported walkable columns with headroom");
   }

   private static void checkSkullCrownUpgradeDelta(ClientAudit.Script s, ServerLevel level) {
      BlockPos oldPitPos = new BlockPos(-401, 209, 29);
      BlockPos oldBodyPos = new BlockPos(-401, 211, 29);
      BlockPos newFeetPos = new BlockPos(-401, 210, 21);
      BlockPos playerPos = new BlockPos(-402, 209, 30);
      Block king = (Block)CloverBlocks.BY_ID.get("first_wizard_king").get();
      IntegerProperty section = (IntegerProperty)king.getStateDefinition().getProperty("section");
      BlockState oldPitState = (BlockState)((BlockState)king.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.WEST))
         .setValue(section, 2);
      BlockState oldBodyState = (BlockState)((BlockState)king.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.WEST))
         .setValue(section, 10);
      BlockState expectedNewFeet = (BlockState)((BlockState)king.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.WEST))
         .setValue(section, 6);
      BlockState demonBone = ((Block)CloverBlocks.BY_ID.get("demon_bone").get()).defaultBlockState();
      LevelChunk detached = new LevelChunk(level, ChunkPos.containing(oldPitPos));
      setChunkState(detached, oldPitPos, oldPitState);
      setChunkState(detached, oldBodyPos, oldBodyState);
      setChunkState(detached, newFeetPos, Blocks.AIR.defaultBlockState());
      setChunkState(detached, playerPos, Blocks.DIAMOND_BLOCK.defaultBlockState());
      int first = HageLayoutUpgrade.DEMON_SKULL_UPGRADE.apply(detached);
      int second = HageLayoutUpgrade.DEMON_SKULL_UPGRADE.apply(detached);
      BlockState pitAfter = detached.getBlockState(oldPitPos);
      BlockState bodyAfter = detached.getBlockState(oldBodyPos);
      BlockState feetAfter = detached.getBlockState(newFeetPos);
      BlockState playerAfter = detached.getBlockState(playerPos);
      boolean ok = first >= 3
         && second == 0
         && pitAfter.equals(demonBone)
         && bodyAfter.isAir()
         && feetAfter.equals(expectedNewFeet)
         && playerAfter.is(Blocks.DIAMOND_BLOCK);
      HageQa.result(
         s,
         "demon_skull_v1_detached_crown_upgrade",
         ok,
         "first=" + first + ", second=" + second + ", pit=" + pitAfter + ", body=" + bodyAfter + ", newFeet=" + feetAfter + ", player=" + playerAfter
      );
   }

   private static void checkRibcageUpgradeDelta(ClientAudit.Script s, ServerLevel level) {
      BlockPos mossPos = new BlockPos(-881, 64, 5);
      BlockPos playerPos = new BlockPos(-882, 65, 5);
      BlockState expectedTurf = ((Block)CloverBlocks.BY_ID.get("demon_moss_turf").get()).defaultBlockState();
      LevelChunk detached = new LevelChunk(level, ChunkPos.containing(mossPos));
      setChunkState(detached, mossPos, Blocks.MOSS_BLOCK.defaultBlockState());
      setChunkState(detached, playerPos, Blocks.DIAMOND_BLOCK.defaultBlockState());
      int first = HageLayoutUpgrade.DEMON_SKULL_UPGRADE.apply(detached);
      int second = HageLayoutUpgrade.DEMON_SKULL_UPGRADE.apply(detached);
      BlockState mossAfter = detached.getBlockState(mossPos);
      BlockState playerAfter = detached.getBlockState(playerPos);
      boolean ok = first >= 1 && second == 0 && mossAfter.equals(expectedTurf) && playerAfter.is(Blocks.DIAMOND_BLOCK);
      HageQa.result(
         s, "demon_skull_v1_detached_ribcage_upgrade", ok, "first=" + first + ", second=" + second + ", moss=" + mossAfter + ", player=" + playerAfter
      );
   }

   private static String blockId(Minecraft mc, BlockPos pos) {
      return BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(pos).getBlock()).toString();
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
      Predicate<Minecraft> settled = HageQa.settled(eye.x, eye.z, Math.min(8, Math.max(4, rd - 2)));
      script.waitFor("loaded_" + label, ClientAudit.AnyScreen.class, startAt + 0.4F, 120.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         if (mc.gui.screen() != null) {
            return false;
         } else if (!settled.test(mc)) {
            return false;
         } else {
            return !label.equals("skull_front") ? true : mc.level.getChunkSource().hasChunk(-27, 8) && mc.level.getChunkSource().hasChunk(-27, -7);
         }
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
