package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverCameraMath;
import com.blockclover.client.camera.CloverFollowCamera;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;

public final class SteepCameraScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int[] PITCHES = new int[]{45, 60, 70, 85};
   private static final double X = 620.5;
   private static final double Y = -60.0;
   private static final double Z = 620.5;
   private static final double MAX_STEP = 0.25;
   private static final double STEPS_MAX = 0.4;
   private boolean sweeping;
   private Vec3 lastCamera;
   private double maxStep;
   private String worstAt = "";

   @Override
   public String description() {
      return "Shoulder camera looking steeply up: the arm swings off the floor, the crosshair clears the player, no jumps";
   }

   @Override
   public void build(ClientAudit.Script script) {
      int[] clear = new int[]{0};
      script.waitFor("screens_closed", ClientAudit.AnyScreen.class, 0.5F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         clear[0] = mc.gui.screen() == null ? clear[0] + 1 : 0;
         return clear[0] >= 40;
      });
      script.command("flat_world", GAME, 0.2F, "execute in minecraft:overworld run tp @a 620.5 -60 620.5 0 0");
      script.waitFor("in_flat_world", GAME, 0.6F, 20.0F, mc -> mc.level.dimension() == Level.OVERWORLD && mc.player.getX() > 600.0);
      script.command("noon", GAME, 0.2F, "time set noon");
      script.action("stage", GAME, 0.5F, (mc, s) -> {
         CloverClientConfig.saveFraming(CloverClientConfig.Framing.DEFAULTS);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         NeoForge.EVENT_BUS.addListener(Post.class, e -> this.sample(Minecraft.getInstance()));
         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            ServerLevel level = p.level();

            for (BlockPos pos : BlockPos.betweenClosed(614, -60, 614, 626, -54, 626)) {
               level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }

            return p.teleportTo(level, 620.5, -60.0, 620.5, Set.of(), 0.0F, 0.0F, true);
         });
      });

      for (int pitch : PITCHES) {
         String name = "open_" + pitch;
         script.action(name + "_look", GAME, 0.3F, (mc, s) -> look(mc, -pitch));
         script.action(name + "_check", GAME, 1.4F, (mc, s) -> this.measure(mc, s, name, true));
         script.capture(name, GAME, 0.1F);
      }

      script.action("sweep_start", GAME, 0.3F, (mc, s) -> {
         look(mc, -20.0F);
         this.maxStep = 0.0;
         this.lastCamera = null;
      });

      for (int i = 0; i <= 69; i++) {
         float pitch = -20.0F - i;
         script.action("sweep_" + i, GAME, i == 0 ? 0.8F : 0.05F, (mc, s) -> {
            this.sweeping = true;
            look(mc, pitch);
         });
      }

      script.action(
         "sweep_check",
         GAME,
         0.3F,
         (mc, s) -> {
            this.sweeping = false;
            HageQa.result(
               s,
               "sweep_no_jump",
               this.maxStep > 0.0 && this.maxStep < 0.25,
               String.format(Locale.ROOT, "largest camera move in one frame %.3f blocks (limit %.2f)", this.maxStep, 0.25)
            );
         }
      );
      script.action("steps_build", GAME, 0.3F, (mc, s) -> {
         HageQa.onServer(mc, p -> {
            ServerLevel level = p.level();
            int fx = (int)Math.floor(620.5);
            int fy = -60;
            int fz = (int)Math.floor(620.5);

            for (int dx = -2; dx <= 2; dx++) {
               for (int dz = 2; dz <= 3; dz++) {
                  level.setBlock(new BlockPos(fx + dx, fy, fz + dz), Blocks.STONE_SLAB.defaultBlockState(), 3);
               }

               for (int dz = 4; dz <= 5; dz++) {
                  level.setBlock(new BlockPos(fx + dx, fy, fz + dz), Blocks.STONE.defaultBlockState(), 3);
               }

               for (int dz = 6; dz <= 7; dz++) {
                  level.setBlock(new BlockPos(fx + dx, fy, fz + dz), Blocks.STONE_SLAB.defaultBlockState(), 3);
               }
            }

            return p.teleportTo(level, 620.5, -60.0, 619.5, Set.of(), 0.0F, -70.0F, true);
         });
         look(mc, -70.0F);
      });
      double[] baseline = new double[]{0.0};
      this.walk(script, "steps_level", -10.0F, baseline);
      this.walk(script, "steps_steep", -70.0F, null);
      script.action(
         "steps_check",
         GAME,
         0.1F,
         (mc, s) -> {
            double walked = mc.player.getZ() - 619.5;
            HageQa.result(
               s,
               "steps_no_jump",
               walked > 8.0 && this.maxStep > 0.0 && this.maxStep < 0.4 && this.maxStep <= baseline[0] + 0.05,
               String.format(
                  Locale.ROOT,
                  "walked %.1f blocks up a slab and a block and down again: largest camera move in one frame %.3f at 70 up, %.3f looking level (limit: level + 0.05, under %.2f); worst at %s",
                  walked,
                  this.maxStep,
                  baseline[0],
                  0.4,
                  this.worstAt
               )
            );
         }
      );
      script.action("steps_back", GAME, 0.3F, (mc, s) -> HageQa.onServer(mc, p -> p.teleportTo(p.level(), 620.5, -60.0, 620.5, Set.of(), 0.0F, 0.0F, true)));
      script.action("ceiling_build", GAME, 0.3F, (mc, s) -> {
         build(mc, true);
         look(mc, -70.0F);
      });
      script.waitFor("ceiling_seen", GAME, 0.1F, 25.0F, mc -> seen(mc, true));
      script.action("ceiling_check", GAME, 1.5F, (mc, s) -> this.measure(mc, s, "low_ceiling_70", false));
      script.capture("low_ceiling_70", GAME, 0.1F);
      script.action("wall_build", GAME, 0.3F, (mc, s) -> {
         build(mc, false);
         look(mc, -70.0F);
      });
      script.waitFor("wall_seen", GAME, 0.1F, 25.0F, mc -> seen(mc, false));
      script.action("wall_check", GAME, 1.5F, (mc, s) -> this.measure(mc, s, "wall_behind_70", false));
      script.capture("wall_behind_70", GAME, 0.1F);
      script.action("tidy", GAME, 0.3F, (mc, s) -> {
         look(mc, 0.0F);
         HageQa.onServer(mc, p -> {
            ServerLevel level = p.level();

            for (BlockPos pos : BlockPos.betweenClosed(614, -60, 614, 626, -54, 626)) {
               level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }

            return null;
         });
      });
      script.done(GAME, 0.5F);
   }

   private static double ground(double z) {
      double rel = z - Math.floor(620.5);
      return -60.0 + (rel >= 4.0 && rel < 6.0 ? 1.0 : (rel >= 2.0 && rel < 8.0 ? 0.5 : 0.0));
   }

   private void walk(ClientAudit.Script script, String name, float pitch, double[] into) {
      script.action(name + "_start", GAME, 0.3F, (mc, s) -> {
         mc.player.setPos(620.5, ground(619.5), 619.5);
         look(mc, pitch);
      });
      script.action(name + "_record", GAME, 1.0F, (mc, s) -> {
         this.maxStep = 0.0;
         this.lastCamera = null;
         this.sweeping = true;
      });

      for (int i = 0; i <= 50; i++) {
         double z = 619.5 + 0.2 * i;
         script.action(name + "_" + i, GAME, 0.05F, (mc, s) -> {
            mc.player.setPos(620.5, ground(z), z);
            look(mc, pitch);
         });
      }

      script.action(name + "_end", GAME, 0.4F, (mc, s) -> {
         this.sweeping = false;
         if (into != null) {
            into[0] = this.maxStep;
         }
      });
   }

   private static void look(Minecraft mc, float pitch) {
      mc.player.setYRot(0.0F);
      mc.player.yRotO = 0.0F;
      mc.player.setXRot(pitch);
      mc.player.xRotO = pitch;
   }

   private static void build(Minecraft mc, boolean ceiling) throws Exception {
      HageQa.onServer(mc, p -> {
         ServerLevel level = p.level();

         for (BlockPos pos : BlockPos.betweenClosed(614, -60, 614, 626, -54, 626)) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
         }

         int fx = (int)Math.floor(620.5);
         int fy = -60;
         int fz = (int)Math.floor(620.5);

         for (int dx = -5; dx <= 5; dx++) {
            for (int dy = 0; dy <= 4; dy++) {
               level.setBlock(new BlockPos(fx + dx, fy + dy, fz - 2), Blocks.STONE.defaultBlockState(), 3);
            }

            if (ceiling) {
               for (int dz = -2; dz <= 5; dz++) {
                  level.setBlock(new BlockPos(fx + dx, fy + 3, fz + dz), Blocks.STONE.defaultBlockState(), 3);
               }
            }
         }

         return null;
      });
   }

   private static boolean seen(Minecraft mc, boolean ceiling) {
      int fx = (int)Math.floor(620.5);
      int fy = -60;
      int fz = (int)Math.floor(620.5);
      boolean wall = !mc.level.getBlockState(new BlockPos(fx, fy + 1, fz - 2)).isAir();
      boolean roof = !mc.level.getBlockState(new BlockPos(fx, fy + 3, fz + 1)).isAir();
      return wall && roof == ceiling;
   }

   private void measure(Minecraft mc, ClientAudit.Script s, String name, boolean open) {
      Camera camera = mc.gameRenderer.mainCamera();
      Vec3 cam = camera.position();
      Vec3 eye = mc.player.getEyePosition();
      Vec3 look = Vec3.directionFromRotation(camera.xRot(), camera.yRot());
      AABB body = mc.player.getBoundingBox().inflate(0.1);
      boolean coversCrosshair = body.contains(cam) || body.clip(cam, cam.add(look.scale(8.0))).isPresent();
      double overFloor = cam.y - mc.player.getY();
      boolean free = mc.level.getBlockState(BlockPos.containing(cam)).getCollisionShape(mc.level, BlockPos.containing(cam), CollisionContext.empty()).isEmpty();
      float wantPitch = CloverCameraMath.lensPitch(
         CloverCameraMath.cameraPitch(mc.player.getXRot(), CloverClientConfig.cameraTilt()), CloverClientConfig.cameraHeight()
      );
      boolean lookFree = Math.abs(Mth.wrapDegrees(camera.yRot() - mc.player.getYRot())) < 0.5F && Math.abs(camera.xRot() - wantPitch) < 0.5F;
      Vec3 target = CloverShoulderAim.target(mc.player, 1.0F);
      double aimOff = target == null ? Double.NaN : Math.toDegrees(Math.acos(Math.clamp(target.subtract(cam).normalize().dot(look), -1.0, 1.0)));
      boolean aimOk = target == null || aimOff < 0.5;
      String detail = String.format(
         Locale.ROOT,
         "camera %.2f from the eye, %.2f over the feet, crosshair %s the player, free %s, view pitch %.1f (expected %.1f), aim %.2f deg off the crosshair ray",
         cam.distanceTo(eye),
         overFloor,
         coversCrosshair ? "HITS" : "clears",
         free,
         camera.xRot(),
         wantPitch,
         aimOff
      );
      boolean ok = free && lookFree && aimOk && (!open || !coversCrosshair && overFloor > 0.15);
      HageQa.result(s, name, ok, detail);
   }

   private void sample(Minecraft mc) {
      if (this.sweeping && mc.player != null) {
         Vec3 cam = mc.gameRenderer.mainCamera().position();
         if (this.lastCamera != null && cam.distanceTo(this.lastCamera) > this.maxStep) {
            this.maxStep = cam.distanceTo(this.lastCamera);
            double[] st = CloverFollowCamera.state();
            this.worstAt = String.format(
               Locale.ROOT,
               "feet z %.2f y %.2f, camera %s -> %s, boom %.2f slide %.2f pivot lag %.2f",
               mc.player.getZ() - Math.floor(620.5),
               mc.player.getY() - -60.0,
               this.lastCamera.subtract(mc.player.position()),
               cam.subtract(mc.player.position()),
               st[0],
               st[1],
               st[2]
            );
         }

         this.lastCamera = cam;
      }
   }
}
