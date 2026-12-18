package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.HageSkullUpgrade;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import javax.imageio.ImageIO;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.lwjgl.glfw.GLFW;

public final class HageDemonSkullScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final List<HageDemonSkullScenario.View> VIEWS = List.of(
      new HageDemonSkullScenario.View("skull_face", new Vec3(-205.5, 119.0, 25.5), new Vec3(-355.0, 145.0, 20.5), 65),
      new HageDemonSkullScenario.View("skull_mouth", new Vec3(-418.51, 56.63, 10.48), new Vec3(-394.34, 70.51, 21.57), 67),
      new HageDemonSkullScenario.View("skull_king", new Vec3(-390.8, 210.4, 16.6), new Vec3(-400.02, 212.49, 23.94), 38),
      new HageDemonSkullScenario.View("skull_king_portrait", new Vec3(-397.38, 214.97, 22.2), new Vec3(-401.0, 215.3, 22.0), 30),
      new HageDemonSkullScenario.View("skull_rib_walk", new Vec3(-696.5, 56.62, 7.5), new Vec3(-618.5, 87.62, 15.5), 69),
      new HageDemonSkullScenario.View("skull_rib_canopy", new Vec3(-730.0, 235.0, 120.0), new Vec3(-691.0, 112.0, 10.0), 55)
   );
   private static final List<HageDemonSkullScenario.View> TERRAIN_VIEWS = List.of(
      new HageDemonSkullScenario.View("south_shoulder", new Vec3(-343.5, 68.62, 54.5), new Vec3(-370.0, 70.0, 61.0), 72),
      new HageDemonSkullScenario.View("north_shoulder", new Vec3(-342.5, 68.62, -29.5), new Vec3(-370.0, 70.0, -39.0), 72),
      new HageDemonSkullScenario.View("south_bank_overlook", new Vec3(-339.5, 74.62, 64.5), new Vec3(-357.0, 67.0, 55.0), 62),
      new HageDemonSkullScenario.View("mouth_threshold", new Vec3(-347.5, 68.62, 10.5), new Vec3(-386.0, 64.0, 10.5), 76),
      new HageDemonSkullScenario.View("entrance_grass", new Vec3(-351.5, 68.62, 55.5), new Vec3(-355.8, 66.5, 50.3), 65),
      new HageDemonSkullScenario.View("meadow_reference", new Vec3(-39.5, 73.62, 125.5), new Vec3(-42.5, 72.0, 121.5), 65),
      new HageDemonSkullScenario.View("road_reference", new Vec3(-13.5, 74.62, 6.5), new Vec3(-16.5, 72.0, 5.5), 65)
   );
   private final List<HageDemonSkullScenario.View> views;
   private static final List<HageDemonSkullScenario.View> EAST_MEADOW_VIEWS = List.of(
      new HageDemonSkullScenario.View("east_road_night", new Vec3(-340.0, 68.62, 12.0), new Vec3(-312.0, 68.62, 12.0), 90),
      new HageDemonSkullScenario.View("east_road_day", new Vec3(-340.0, 68.62, 12.0), new Vec3(-312.0, 68.62, 12.0), 90),
      new HageDemonSkullScenario.View("north_meadow", new Vec3(-328.0, 67.62, 7.0), new Vec3(-319.0, 66.0, -3.0), 70),
      new HageDemonSkullScenario.View("south_meadow", new Vec3(-328.0, 67.62, 22.0), new Vec3(-317.0, 66.0, 35.0), 70),
      new HageDemonSkullScenario.View("meadow_reference", new Vec3(-39.5, 73.62, 125.5), new Vec3(-42.5, 72.0, 121.5), 65)
   );
   private ResourceKey<Level> origin;
   private Vec3 position;
   private GameType mode;
   private float yaw;
   private float pitch;
   private CameraType camera;
   private int fov;
   private int distance;
   private double fovEffect;
   private boolean hudHidden;
   private long portraitStarted;
   private int width;
   private int height;

   public HageDemonSkullScenario() {
      this(VIEWS);
   }

   private HageDemonSkullScenario(List<HageDemonSkullScenario.View> views) {
      this.views = views;
   }

   public static ClientQaScenario mouthAndRoots() {
      return new HageDemonSkullScenario(
         List.of(
            new HageDemonSkullScenario.View("mouth_interior", new Vec3(-432.0, 56.62, 10.5), new Vec3(-355.0, 89.0, 10.5), 70),
            new HageDemonSkullScenario.View("trunk_foot", new Vec3(-696.6, 57.1, 30.4), new Vec3(-700.3, 55.3, 30.4), 70),
            new HageDemonSkullScenario.View("root_joint", new Vec3(-701.3, 56.55, 22.45), new Vec3(-702.4, 55.25, 22.45), 70)
         )
      );
   }

   public static ClientQaScenario mouthTerrain() {
      return new HageDemonSkullScenario(TERRAIN_VIEWS);
   }

   public static ClientQaScenario eastMeadow() {
      return new HageDemonSkullScenario(EAST_MEADOW_VIEWS);
   }

   @Override
   public String description() {
      return "Demon Skull mouth, rib woodland and petrified First Wizard King in Hage";
   }

   @Override
   public long timeoutSeconds() {
      return 900L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.action("remember_settings", GAME, 0.5F, (mc, s) -> {
         HageQa.onServer(mc, player -> {
            this.origin = player.level().dimension();
            this.position = player.position();
            this.mode = player.gameMode();
            this.yaw = player.getYRot();
            this.pitch = player.getXRot();
            return null;
         });
         this.camera = mc.options.getCameraType();
         this.fov = (Integer)mc.options.fov().get();
         this.fovEffect = (Double)mc.options.fovEffectScale().get();
         this.distance = (Integer)mc.options.renderDistance().get();
         this.hudHidden = mc.gui.hud.isHidden();
         if (this.views == EAST_MEADOW_VIEWS) {
            this.width = mc.getWindow().getScreenWidth();
            this.height = mc.getWindow().getScreenHeight();
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1600, 592);
         }

         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.fovEffectScale().set(0.0);
         if (!this.hudHidden) {
            mc.gui.hud.toggle();
         }
      });

      for (HageDemonSkullScenario.View view : this.views) {
         script.action(
            "visit_" + view.name,
            GAME,
            0.5F,
            (mc, s) -> {
               mc.options.fov().set(view.fov);
               int chunks = view.name.equals("skull_face") ? 16 : 12;
               if ((Integer)mc.options.renderDistance().get() != chunks) {
                  mc.options.renderDistance().set(chunks);
                  mc.options.broadcastOptions();
               }

               Vec3 d = view.look.subtract(view.eye);
               boolean shoulder = view.name.startsWith("east_road_");
               mc.options.setCameraType(shoulder ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
               HageQa.teleport(
                  mc,
                  view.eye.x,
                  view.eye.y - 1.62,
                  view.eye.z,
                  (float)Math.toDegrees(Math.atan2(-d.x, d.z)),
                  (float)(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()))),
                  shoulder ? GameType.CREATIVE : GameType.SPECTATOR
               );
               ClientAudit.Script.runCommand(mc, view.name.equals("east_road_night") ? "time set midnight" : "time set noon");
               ClientAudit.Script.runCommand(mc, "weather clear");
            }
         );
         Predicate<Minecraft> settled = HageQa.settled(view.eye.x, view.eye.z, 6);
         script.waitFor(
            "rendered_" + view.name,
            GAME,
            0.5F,
            120.0F,
            mc -> settled.test(mc)
               && (!view.name.equals("skull_face") || mc.level.getChunkSource().hasChunk(-27, 8) && mc.level.getChunkSource().hasChunk(-27, -7))
         );
         if (view.name.startsWith("east_road_")) {
            script.action("face_" + view.name, GAME, 0.2F, (mc, s) -> {
               mc.player.setYRot(-90.0F);
               mc.player.setXRot(0.0F);
               mc.player.yRotO = -90.0F;
               mc.player.xRotO = 0.0F;
            });
            script.action(
               "sightline_" + view.name,
               GAME,
               1.0F,
               (mc, s) -> {
                  Camera eye = mc.gameRenderer.mainCamera();
                  HageQa.result(
                     s,
                     view.name + "_faces_hage",
                     Math.abs(Mth.wrapDegrees(eye.yRot() + 90.0F)) < 1.0F && Math.abs(eye.xRot() - 23.0F) < 1.0F,
                     "render camera yaw " + eye.yRot() + ", pitch " + eye.xRot() + ", position " + eye.position()
                  );
               }
            );
         }

         script.action(
            "inspect_" + view.name,
            GAME,
            0.5F,
            (mc, s) -> {
               if (this.views == TERRAIN_VIEWS) {
                  BlockPos eye = BlockPos.containing(view.eye);
                  double top = groundTop(mc, eye.getX(), eye.getZ());
                  HageQa.result(
                     s,
                     view.name + "_camera_on_ground",
                     Math.abs(view.eye.y - 1.62 - top) < 0.01,
                     "camera feet at " + (view.eye.y - 1.62) + ", supporting surface at " + top
                  );
               }

               String s0$ = view.name;
               switch (s0$) {
                  case "east_road_day":
                     HageQa.result(
                        s,
                        "forecourt_upgrade_preserves_edits_and_mining",
                        HageQa.onServer(mc, player -> HageForecourtUpgradeQa.check(HageQa.hage(player))),
                        "four persisted skull versions, both soils, short grass, player occupancy, mined soil and repeat loads"
                     );
                     BlockPos road = new BlockPos(-331, 65, 12);
                     HageQa.result(
                        s,
                        "east_road_keeps_village_earth",
                        block(mc, road).equals("blockclover:hage_village_earth") && mc.level.getBlockState(road.above()).isAir(),
                        road.toShortString() + " " + block(mc, road)
                     );
                     break;
                  case "north_meadow":
                     HageEastMeadowQa.check(mc, s, "north", -14, 8, -326, -1, 268);
                     break;
                  case "south_meadow":
                     HageEastMeadowQa.check(mc, s, "south", 23, 45, -324, 34, 256);
                     break;
                  case "entrance_grass":
                     BlockPos formerSeam = new BlockPos(-353, 66, 53);
                     HageQa.result(
                        s,
                        "continuous_turf_at_former_stamp",
                        block(mc, formerSeam).equals("blockclover:hage_soft_shade_grass") && block(mc, formerSeam).equals(block(mc, formerSeam.east())),
                        block(mc, formerSeam) + " to " + block(mc, formerSeam.east())
                     );
                     HageSurfaceQa.checkGroundEdge(mc, s, "shaded_grass_transition", new BlockPos(-358, 66, 60), 0);
                     HageSurfaceQa.checkGroundEdge(mc, s, "grass_under_the_fang", new BlockPos(-357, 66, 46), 0);
                     HageSurfaceQa.checkEntranceTufts(mc, s);
                     break;
                  case "meadow_reference":
                     HageSurfaceQa.checkGroundEdge(mc, s, "meadow_tones", new BlockPos(-43, 71, 121), 0);
                     break;
                  case "road_reference":
                     HageSurfaceQa.checkGroundEdge(mc, s, "road_verge", new BlockPos(-17, 71, 5), 0);
                     break;
                  case "south_shoulder":
                     checkShoulder(mc, s, "south", new BlockPos(-366, 73, 60), new BlockPos(-360, 71, 60), -369, 56, 66);
                     break;
                  case "north_shoulder":
                     checkShoulder(mc, s, "north", new BlockPos(-371, 78, -36), new BlockPos(-360, 72, -36), -371, -25, -42);
                     break;
                  case "mouth_threshold":
                     checkThreshold(mc, s);
                     checkPassage(mc, s);
                     HageQa.result(
                        s,
                        "terrain_migration_preserves_all_save_histories",
                        HageQa.onServer(mc, player -> checkLegacy(HageQa.hage(player))),
                        "detached pre-skull, first-skull and revised-mouth saves preserve prior player edits"
                     );
                     break;
                  case "mouth_interior":
                     for (BlockPos pos : List.of(new BlockPos(-377, 97, 10), new BlockPos(-382, 77, -35), new BlockPos(-382, 70, 60))) {
                        HageQa.result(
                           s, "removed_mouth_support_z" + pos.getZ(), mc.level.getBlockState(pos).isAir(), pos.toShortString() + " contains " + block(mc, pos)
                        );
                     }

                     for (BlockPos pos : List.of(new BlockPos(-359, 68, -25), new BlockPos(-355, 78, 10), new BlockPos(-360, 66, 45))) {
                        String tooth = block(mc, pos);
                        HageQa.result(
                           s,
                           "retained_tooth_z" + pos.getZ(),
                           tooth.equals("blockclover:demon_tooth_enamel") || tooth.equals("blockclover:demon_horn"),
                           pos.toShortString() + " contains " + tooth
                        );
                     }

                     checkPassage(mc, s);
                     HageQa.result(
                        s,
                        "saved_skull_upgrade",
                        HageQa.onServer(mc, player -> checkLegacy(HageQa.hage(player))),
                        "updated natural blocks and retained player edits across skull revisions"
                     );
                     break;
                  case "trunk_foot":
                     checkRootGround(mc, s, new BlockPos(-701, 55, 30));
                     break;
                  case "root_joint":
                     checkRootGround(mc, s, new BlockPos(-703, 55, 22));
                     break;
                  case "skull_face":
                     BlockHitResult hit = mc.level.clip(new ClipContext(view.eye, view.look, Block.OUTLINE, Fluid.NONE, mc.player));
                     String surface = block(mc, hit.getBlockPos());
                     HageQa.result(
                        s,
                        "clear_exterior_skull_sightline",
                        hit.getType() == Type.BLOCK
                           && surface.startsWith("blockclover:demon_bone")
                           && mc.level.getBlockState(BlockPos.containing(view.eye)).isAir(),
                        "first surface toward the brow: " + surface + " at " + hit.getBlockPos().toShortString()
                     );
                     break;
                  case "skull_mouth":
                     checkPassage(mc, s);
                     break;
                  case "skull_king":
                     checkStatue(mc, s);
                     boolean migrated = HageQa.onServer(mc, player -> checkLegacy(HageQa.hage(player)));
                     HageQa.result(
                        s, "legacy_skull_chunk_preserves_edits", migrated, "released air replaced by horn, player block and subsequent mining preserved"
                     );
                     break;
                  case "skull_king_portrait":
                     this.portraitStarted = System.currentTimeMillis();
                     break;
                  case "skull_rib_walk":
                     checkForest(mc, s);
               }
            }
         );
         script.capture(view.name, GAME, 0.5F);
         if (view.name.equals("skull_king_portrait")) {
            Path frame = script.output().resolve("screenshots/skull_king_portrait.png");
            script.waitFor("portrait_saved", GAME, 0.5F, 20.0F, mc -> Files.isRegularFile(frame) && frame.toFile().lastModified() >= this.portraitStarted);
            script.action("carving_on_screen", GAME, 0.5F, (mc, s) -> checkPortrait(mc, s));
         }
      }

      script.action(
         "restore",
         GAME,
         0.5F,
         (mc, s) -> {
            HageQa.onServer(
               mc,
               player -> {
                  player.setGameMode(this.mode);
                  return player.teleportTo(
                     player.level().getServer().getLevel(this.origin), this.position.x, this.position.y, this.position.z, Set.of(), this.yaw, this.pitch, true
                  );
               }
            );
            mc.options.setCameraType(this.camera);
            if (this.views == EAST_MEADOW_VIEWS) {
               GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.width, this.height);
            }

            mc.options.fov().set(this.fov);
            mc.options.fovEffectScale().set(this.fovEffect);
            mc.options.renderDistance().set(this.distance);
            mc.options.broadcastOptions();
            if (mc.gui.hud.isHidden() != this.hudHidden) {
               mc.gui.hud.toggle();
            }
         }
      );
      script.done(GAME, 1.0F);
   }

   private static String block(Minecraft mc, BlockPos pos) {
      return BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(pos).getBlock()).toString();
   }

   private static void checkShoulder(Minecraft mc, ClientAudit.Script script, String side, BlockPos first, BlockPos second, int x, int innerZ, int outerZ) {
      boolean open = mc.level.getBlockState(first).isAir() && mc.level.getBlockState(second).isAir();
      HageQa.result(
         script, "open_" + side + "_bank", open, first.toShortString() + " " + block(mc, first) + ", " + second.toShortString() + " " + block(mc, second)
      );
      int outward = Integer.signum(outerZ - innerZ);
      double inside = groundTop(mc, x, innerZ, true);
      double previous = inside;
      double largestStep = 0.0;

      for (int z = innerZ + outward; z != outerZ + outward; z += outward) {
         double top = groundTop(mc, x, z, true);
         largestStep = Math.max(largestStep, Math.abs(top - previous));
         previous = top;
      }

      HageQa.result(
         script,
         side + "_bank_grade",
         inside >= 54.0 && previous - inside >= 3.0 && largestStep <= 1.0,
         "support at " + inside + " rising to " + previous + ", steepest adjacent step " + largestStep
      );
   }

   private static void checkThreshold(Minecraft mc, ClientAudit.Script script) {
      int level = 0;
      double largestStep = 0.0;

      for (int z = -41; z <= 61; z++) {
         double inside = groundTop(mc, -349, z);
         double outside = groundTop(mc, -348, z);
         if (inside >= 54.0 && outside >= 54.0 && inside == outside) {
            level++;
         }

         largestStep = Math.max(largestStep, Math.abs(inside - outside));
      }

      HageQa.result(
         script,
         "continuous_threshold_across_opening",
         level == 103,
         level + "/103 level surface pairs, " + (103 - level) + " risers, largest " + largestStep + " blocks"
      );
   }

   private static double groundTop(Minecraft mc, int x, int z) {
      return groundTop(mc, x, z, false);
   }

   private static double groundTop(Minecraft mc, int x, int z, boolean soilProfile) {
      double top = 53.0;

      for (int y = 53; y < 110; y++) {
         BlockPos pos = new BlockPos(x, y, z);
         if (soilProfile) {
            String id = block(mc, pos);
            if (id.startsWith("blockclover:demon_bone") && !id.equals("blockclover:demon_bone_litter") || id.startsWith("blockclover:demon_horn")) {
               break;
            }
         }

         VoxelShape shape = mc.level.getBlockState(pos).getCollisionShape(mc.level, pos);
         if (shape.isEmpty() || shape.max(Axis.Y) < 0.5) {
            break;
         }

         top = y + shape.max(Axis.Y);
         if (top < y + 1) {
            break;
         }
      }

      return top;
   }

   private static void checkRootGround(Minecraft mc, ClientAudit.Script script, BlockPos ridge) {
      BlockPos soil = ridge.below();
      BlockState ridgeState = mc.level.getBlockState(ridge);
      BlockState soilState = mc.level.getBlockState(soil);
      HageQa.result(
         script,
         "visible_soil_z" + ridge.getZ(),
         block(mc, ridge).equals("blockclover:demon_oak_ridge")
            && !soilState.isAir()
            && net.minecraft.world.level.block.Block.shouldRenderFace(mc.level, soil, soilState, ridgeState, Direction.UP),
         block(mc, soil) + " beneath " + ridgeState + " at " + ridge.toShortString()
      );
   }

   private static void checkPassage(Minecraft mc, ClientAudit.Script script) {
      for (int z : new int[]{-26, 40}) {
         int clear = 0;

         for (int x = -391; x <= -388; x++) {
            for (int y = 60; y <= 81; y++) {
               BlockPos pos = new BlockPos(x, y, z);
               if (mc.level.getBlockState(pos).getCollisionShape(mc.level, pos).isEmpty()) {
                  clear++;
               }
            }
         }

         HageQa.result(script, "open_mouth_flank_" + z, clear == 88, clear + "/88 clear");
      }

      double previous = 67.0;
      int walkable = 0;

      for (int x = -349; x >= -517; x--) {
         double top = 0.0;

         for (int yx = 54; yx <= 67; yx++) {
            BlockPos pos = new BlockPos(x, yx, 10);
            VoxelShape shape = mc.level.getBlockState(pos).getCollisionShape(mc.level, pos);
            if (!shape.isEmpty()) {
               top = yx + shape.max(Axis.Y);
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

      HageQa.result(script, "continuous_mouth_to_neck", walkable == 169, walkable + "/169 supported columns with headroom");
   }

   private static void checkStatue(Minecraft mc, ClientAudit.Script script) {
      BitSet sections = new BitSet();
      int count = 0;
      int missingModel = 0;
      int wrongFacing = 0;

      for (BlockPos pos : BlockPos.betweenClosed(-403, 208, 19, -399, 217, 24)) {
         if (block(mc, pos).equals("blockclover:first_wizard_king")) {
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
         "placed_facing_king_sections",
         count == 41 && sections.nextClearBit(3) == 44 && !sections.get(0) && !sections.get(1) && !sections.get(2) && wrongFacing == 0 && missingModel == 0,
         count + " blocks, " + sections.cardinality() + " sections, " + wrongFacing + " wrong turns, " + missingModel + " missing carved sheets"
      );
   }

   private static void checkPortrait(Minecraft mc, ClientAudit.Script script) throws IOException {
      BufferedImage image = ImageIO.read(script.output().resolve("screenshots/skull_king_portrait.png").toFile());
      Vec3 ndc = mc.gameRenderer.projectPointToScreen(new Vec3(-400.7, 215.4, 22.0));
      int cx = (int)((1.0 + ndc.x) * image.getWidth() / 2.0);
      int cy = (int)((1.0 - ndc.y) * image.getHeight() / 2.0);
      int carved = 0;

      for (int y = cy - 4; y <= cy + 4; y++) {
         for (int x = cx - 4; x <= cx + 4; x++) {
            if (x >= 0 && x < image.getWidth() && y >= 0 && y < image.getHeight()) {
               int rgb = image.getRGB(x, y);
               int red = rgb >> 16 & 0xFF;
               int blue = rgb & 0xFF;
               if (red > blue + 5) {
                  carved++;
               }
            }
         }
      }

      HageQa.result(script, "portrait_face_reaches_framebuffer", carved >= 60, carved + "/81 warm stone pixels at the projected face (" + cx + ", " + cy + ")");
   }

   private static boolean checkLegacy(ServerLevel level) {
      BlockPos natural = new BlockPos(-432, 215, 115);
      BlockPos edited = natural.east();
      LevelChunk sample = new LevelChunk(level, ChunkPos.containing(natural));
      LevelChunkSection section = sample.getSection(sample.getSectionIndex(edited.getY()));
      section.setBlockState(edited.getX() & 15, edited.getY() & 15, edited.getZ() & 15, Blocks.DIAMOND_BLOCK.defaultBlockState());
      if (HageSkullUpgrade.apply(sample) > 0
         && BuiltInRegistries.BLOCK.getKey(sample.getBlockState(natural).getBlock()).toString().equals("blockclover:demon_horn")
         && sample.getBlockState(edited).is(Blocks.DIAMOND_BLOCK)
         && Boolean.TRUE.equals(sample.getExistingDataOrNull(CloverAttachments.HAGE_DEMON_SKULL_V1))) {
         section.setBlockState(natural.getX() & 15, natural.getY() & 15, natural.getZ() & 15, Blocks.AIR.defaultBlockState());
         LevelChunk crownChunk = level.getChunkSource().getChunkNow(-26, 1);
         return HageSkullUpgrade.apply(sample) == 0
            && sample.getBlockState(natural).isAir()
            && crownChunk != null
            && Boolean.TRUE.equals(crownChunk.getExistingDataOrNull(CloverAttachments.HAGE_DEMON_SKULL_V1))
            && checkMouthUpgrade(level, true)
            && checkMouthUpgrade(level, false)
            && checkEntranceUpgrade(level, 0)
            && checkEntranceUpgrade(level, 1)
            && checkEntranceUpgrade(level, 2);
      } else {
         return false;
      }
   }

   private static boolean checkMouthUpgrade(ServerLevel level, boolean firstSkullInstalled) {
      BlockPos roof = new BlockPos(-377, 97, 10);
      BlockPos edited = roof.east();
      LevelChunk chunk = new LevelChunk(level, ChunkPos.containing(roof));
      LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(roof.getY()));
      BlockState oldRoof = ((net.minecraft.world.level.block.Block)BuiltInRegistries.BLOCK.getOptional(BlockClover.id("demon_bone_worn_light")).orElseThrow())
         .defaultBlockState();
      BlockState playerBlock = firstSkullInstalled ? Blocks.DIAMOND_BLOCK.defaultBlockState() : oldRoof;
      if (firstSkullInstalled) {
         chunk.setData(CloverAttachments.HAGE_DEMON_SKULL_V1, true);
         section.setBlockState(roof.getX() & 15, roof.getY() & 15, roof.getZ() & 15, oldRoof);
      }

      section.setBlockState(edited.getX() & 15, edited.getY() & 15, edited.getZ() & 15, playerBlock);
      chunk.setLightCorrect(true);
      if (HageSkullUpgrade.apply(chunk) > 0
         && chunk.getBlockState(roof).isAir()
         && chunk.getBlockState(edited) == playerBlock
         && !chunk.isLightCorrect()
         && Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.HAGE_DEMON_SKULL_V2))) {
         section.setBlockState(roof.getX() & 15, roof.getY() & 15, roof.getZ() & 15, oldRoof);
         return HageSkullUpgrade.apply(chunk) == 0 && chunk.getBlockState(roof) == oldRoof;
      } else {
         return false;
      }
   }

   private static boolean checkEntranceUpgrade(ServerLevel level, int installedVersion) {
      BlockPos bank = new BlockPos(-379, 71, -38);
      BlockPos edited = bank.east();
      LevelChunk chunk = new LevelChunk(level, ChunkPos.containing(bank));
      LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(bank.getY()));
      if (installedVersion >= 1) {
         chunk.setData(CloverAttachments.HAGE_DEMON_SKULL_V1, true);
      }

      if (installedVersion >= 2) {
         chunk.setData(CloverAttachments.HAGE_DEMON_SKULL_V2, true);
      }
      net.minecraft.world.level.block.Block original = switch (installedVersion) {
         case 0 -> Blocks.ROOTED_DIRT;
         case 1 -> Blocks.AIR;
         default -> Blocks.MOSS_BLOCK;
      };
      net.minecraft.world.level.block.Block playerBlock = installedVersion == 2 ? Blocks.DIAMOND_BLOCK : Blocks.MOSS_BLOCK;
      section.setBlockState(bank.getX() & 15, bank.getY() & 15, bank.getZ() & 15, original.defaultBlockState());
      section.setBlockState(edited.getX() & 15, edited.getY() & 15, edited.getZ() & 15, playerBlock.defaultBlockState());
      chunk.setLightCorrect(true);
      if (HageSkullUpgrade.apply(chunk) > 0
         && chunk.getBlockState(bank).isAir()
         && chunk.getBlockState(edited).is(playerBlock)
         && !chunk.isLightCorrect()
         && Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.HAGE_DEMON_SKULL_V3))) {
         section.setBlockState(bank.getX() & 15, bank.getY() & 15, bank.getZ() & 15, Blocks.MOSS_BLOCK.defaultBlockState());
         return HageSkullUpgrade.apply(chunk) == 0 && chunk.getBlockState(bank).is(Blocks.MOSS_BLOCK);
      } else {
         return false;
      }
   }

   private static void checkForest(Minecraft mc, ClientAudit.Script script) {
      int timber = 0;
      int leaves = 0;

      for (BlockPos pos : BlockPos.betweenClosed(-707, 68, 42, -705, 68, 44)) {
         if (block(mc, pos).startsWith("blockclover:demon_oak_")) {
            timber++;
         }
      }

      BlockPos ridge = new BlockPos(-705, 70, 24);
      List<BakedQuad> bark = HageSurfaceQa.quads(mc, ridge, null, true);
      int endGrain = 0;
      int backing = 0;

      for (Direction direction : Direction.values()) {
         for (BakedQuad quad : HageSurfaceQa.quads(mc, ridge, direction, true)) {
            String sprite = quad.materialInfo().sprite().contents().name().getPath();
            if (direction.getAxis() == Axis.Y && sprite.equals("block/hage_oak_endgrain")) {
               endGrain++;
            }

            if (direction.getAxis() != Axis.Y && sprite.equals("block/hage_oak_bark")) {
               backing++;
            }
         }
      }

      HageQa.result(
         script,
         "three_dimensional_bole",
         timber == 9 && block(mc, ridge).equals("blockclover:demon_oak_ridge") && bark.size() == 16 && endGrain == 2 && backing == 3,
         timber + "/9 trunk blocks, " + bark.size() + "/16 exposed faces, " + endGrain + "/2 backing caps, " + backing + "/3 side faces"
      );

      for (BlockPos posx : BlockPos.betweenClosed(-705, 150, 5, -695, 157, 13)) {
         if (block(mc, posx).equals("blockclover:hage_oak_crown")) {
            leaves++;
         }
      }

      List<BakedQuad> spray = HageSurfaceQa.quads(mc, new BlockPos(-700, 152, 9), null, true);
      HageQa.result(
         script,
         "oak_canopy_over_spine",
         leaves >= 3 && spray.stream().anyMatch(q -> q.materialInfo().sprite().contents().name().getPath().startsWith("block/hage_oak_")),
         leaves + " crown blocks overhead, " + spray.size() + " leaf-spray faces"
      );
      int clearAbove = 0;

      for (BlockPos tip : List.of(new BlockPos(-764, 130, 24), new BlockPos(-727, 145, -7), new BlockPos(-687, 156, 29), new BlockPos(-607, 166, 34))) {
         if (block(mc, tip).startsWith("blockclover:demon_bone") && mc.level.canSeeSky(tip.above())) {
            clearAbove++;
         }
      }

      HageQa.result(script, "ribs_break_tree_cover", clearAbove == 4, clearAbove + "/4 exposed tips open to the sky");
   }

   private record View(String name, Vec3 eye, Vec3 look, int fov) {
   }
}
