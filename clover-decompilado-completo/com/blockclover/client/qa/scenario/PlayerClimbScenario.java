package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.ClientClimbPose;
import com.blockclover.client.combat.ClientMeleeLocomotion;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.ComboOneMotion;
import java.util.Locale;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class PlayerClimbScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final float FIST_DEPTH = 2.0F;
   private static final int LADDER_X = 10;
   private static final int VINE_X = 14;
   private static final int Y = -60;
   private static final int FACE_Z = -2;
   private static final double PLANE = -1.95;
   @Nullable
   private ArmorStand sideCamera;
   private int ticks;
   private int climbTicks;
   private int hangTicks;
   private static final double HEAD_TURN = 51.0;
   private double worstHeadYaw;
   private double worstHeadClear = Double.MAX_VALUE;
   private String worstHeadAt = "";
   private double worstHand;
   private double worstBody;
   private double firstSeconds = -1.0;
   private double lastSeconds = -1.0;
   private double minY = Double.MAX_VALUE;
   private double maxY = -Double.MAX_VALUE;
   private String worstAt = "";
   private String lastClip = "";

   @Override
   public String description() {
      return "Climbing: ladder up, hang and down, then vines, on the climb takes with hands on the face";
   }

   @Override
   public long timeoutSeconds() {
      return 200L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.command("flat_world", GAME, 0.3F, "execute in minecraft:overworld run tp @a 0.5 -60 0.5");
      script.waitFor("in_flat_world", GAME, 0.5F, 20.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      script.command("quiet", GAME, 0.4F, "gamerule send_command_feedback false");
      script.command("clear", GAME, 0.5F, "fill 7 -60 -6 18 -50 3 air");
      script.command("wall", GAME, 0.6F, "fill 8 -60 -3 16 -52 -3 stone");
      script.command("ladder", GAME, 0.7F, "fill 10 -60 -2 10 -53 -2 ladder[facing=south]");
      script.command("vines", GAME, 0.8F, "fill 14 -60 -2 14 -53 -2 vine[north=true]");
      script.command("hands_empty", GAME, 0.9F, "item replace entity @a weapon.mainhand with air");
      script.command("mode", GAME, 1.0F, "gamemode adventure @a");
      script.command("to_ladder", GAME, 1.1F, "execute in minecraft:overworld run tp @a 10.5 -60 -1.4 180 -10");
      script.action("third_person", GAME, 1.2F, (mc, s) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
      script.waitFor("at_ladder", GAME, 1.4F, 20.0F, mc -> mc.player.onGround() && Math.abs(mc.player.getX() - 10.5) < 0.3);
      script.action("up_key", GAME, 0.5F, (mc, s) -> ClientAudit.Script.keyEvent(mc, mc.options.keyUp.getKey().getValue(), true));
      script.capture("climb_ladder_third_person", GAME, 1.0F);
      script.waitForTicks("climbing_mid", GAME, 0.0F, 60, 5.0F, mc -> this.sample(mc, script, 10) && mc.player.getY() > -58.5);
      script.action("mid_side", GAME, 0.0F, (mc, s) -> this.sideCamera(mc));
      script.capture("climb_ladder_side_mid", GAME, 0.05F);
      script.action("mid_first", GAME, 0.0F, (mc, s) -> firstPerson(mc));
      script.capture("climb_ladder_first_mid", GAME, 0.1F);
      script.action("mid_back", GAME, 0.0F, (mc, s) -> thirdPerson(mc, -10.0F));
      script.waitForTicks("climbed_up", GAME, 0.0F, 80, 20.0F, mc -> this.sample(mc, script, 10) && mc.player.getY() > -55.8);
      script.action("hang", GAME, 0.0F, (mc, s) -> {
         ClientAudit.Script.keyEvent(mc, mc.options.keyUp.getKey().getValue(), false);
         ClientAudit.Script.keyEvent(mc, mc.options.keyShift.getKey().getValue(), true);
         this.report(s, "up");
      });
      script.waitForTicks("hanging", GAME, 0.0F, 30, 10.0F, mc -> this.sample(mc, script, 10) && this.hangTicks > 14);
      script.action("look_aside", GAME, 0.0F, (mc, s) -> look(mc, 260.0F, 60.0F));
      script.waitForTicks("looking_aside", GAME, 0.0F, 10, 5.0F, mc -> this.sample(mc, script, 10));
      script.action("look_aside_left", GAME, 0.0F, (mc, s) -> look(mc, 100.0F, 40.0F));
      script.waitForTicks("looking_aside_left", GAME, 0.0F, 10, 5.0F, mc -> this.sample(mc, script, 10));
      script.action("look_back", GAME, 0.0F, (mc, s) -> look(mc, 180.0F, -10.0F));
      script.waitForTicks("looked_back", GAME, 0.0F, 5, 5.0F, mc -> this.sample(mc, script, 10));
      script.action(
         "hang_check",
         GAME,
         0.0F,
         (mc, s) -> {
            float[] seen = ClientClimbPose.observed(mc.player, 1.0F);
            HageQa.result(
               s,
               "hang_blended",
               seen != null && seen[0] > 0.99F && seen[1] > 0.99F,
               "climb/hang weights " + (seen == null ? "none" : seen[0] + "/" + seen[1]) + ", dy " + (mc.player.getY() - mc.player.yo)
            );
            this.sideCamera(mc);
         }
      );
      script.capture("climb_ladder_side", GAME, 0.3F);
      script.action("first_person", GAME, 0.5F, (mc, s) -> firstPerson(mc));
      script.capture("climb_ladder_first_person", GAME, 0.9F);
      script.action("down", GAME, 1.1F, (mc, s) -> {
         thirdPerson(mc, 10.0F);
         ClientAudit.Script.keyEvent(mc, mc.options.keyShift.getKey().getValue(), false);
         this.reset();
      });
      script.waitForTicks("climbed_down", GAME, 0.0F, 80, 20.0F, mc -> this.sample(mc, script, 10) && mc.player.onGround());
      script.action("down_check", GAME, 0.0F, (mc, s) -> this.report(s, "down"));
      script.waitForTicks("dismounted", GAME, 0.0F, 20, 5.0F, mc -> ClientClimbPose.observed(mc.player, 1.0F) == null);
      script.command("to_vines", GAME, 0.2F, "execute in minecraft:overworld run tp @a 14.5 -60 -1.7 180 -10");
      script.waitFor("at_vines", GAME, 0.4F, 20.0F, mc -> mc.player.onGround() && Math.abs(mc.player.getX() - 14.5) < 0.3);
      script.action("vine_up", GAME, 0.3F, (mc, s) -> {
         this.reset();
         ClientAudit.Script.keyEvent(mc, mc.options.keyUp.getKey().getValue(), true);
      });
      script.capture("climb_vines_third_person", GAME, 1.0F);
      script.waitForTicks("vines_climbed", GAME, 0.0F, 80, 20.0F, mc -> this.sample(mc, script, 14) && mc.player.getY() > -56.8);
      script.action(
         "vine_check",
         GAME,
         0.0F,
         (mc, s) -> {
            ClientAudit.Script.keyEvent(mc, mc.options.keyUp.getKey().getValue(), false);
            this.report(s, "vines");
            HageQa.result(
               s,
               "head_turn_clamped",
               !this.worstHeadAt.isEmpty() && this.worstHeadYaw <= 51.0,
               String.format(Locale.ROOT, "worst drawn head yaw %.1f deg off the face (at most %.0f; %s)", this.worstHeadYaw, 51.0, this.worstHeadAt)
            );
            HageQa.result(
               s,
               "head_clear_of_face",
               !this.worstHeadAt.isEmpty() && this.worstHeadClear >= 0.0,
               String.format(Locale.ROOT, "nearest drawn head corner %.2f px in front of the rung plane (%s)", this.worstHeadClear, this.worstHeadAt)
            );
         }
      );
      script.action("restore", GAME, 0.5F, (mc, s) -> {
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
      });
      script.command("home", GAME, 0.6F, "execute in minecraft:overworld run tp @a 0.5 -60 0.5");
      script.done(GAME, 1.2F);
   }

   @Override
   public void cleanup(Minecraft mc) {
      if (mc.player != null) {
         try {
            ClientAudit.Script.keyEvent(mc, mc.options.keyUp.getKey().getValue(), false);
            ClientAudit.Script.keyEvent(mc, mc.options.keyShift.getKey().getValue(), false);
         } catch (ReflectiveOperationException var3) {
         }

         mc.setCameraEntity(mc.player);
         CloverClientConfig.clearFramingPreview();
         mc.player.connection.sendCommand("gamerule send_command_feedback true");
      }
   }

   private static void firstPerson(Minecraft mc) {
      mc.setCameraEntity(mc.player);
      CloverClientConfig.previewFraming(CloverClientConfig.savedFraming());
      mc.options.setCameraType(CameraType.FIRST_PERSON);
      mc.player.setXRot(-25.0F);
   }

   private static void look(Minecraft mc, float yaw, float pitch) {
      mc.player.setYRot(yaw);
      mc.player.yRotO = yaw;
      mc.player.setXRot(pitch);
      mc.player.xRotO = pitch;
   }

   private static void thirdPerson(Minecraft mc, float pitch) {
      mc.setCameraEntity(mc.player);
      CloverClientConfig.clearFramingPreview();
      mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      mc.player.setXRot(pitch);
   }

   private void reset() {
      this.ticks = this.climbTicks = this.hangTicks = 0;
      this.worstHand = this.worstBody = 0.0;
      this.firstSeconds = this.lastSeconds = -1.0;
      this.minY = Double.MAX_VALUE;
      this.maxY = -Double.MAX_VALUE;
   }

   private boolean sample(Minecraft mc, ClientAudit.Script script, int column) {
      LocalPlayer player = mc.player;
      ClientSwordLocomotion.Frame frame = ClientMeleeLocomotion.ordinaryFrame(player, 1.0F);
      float[] seen = ClientClimbPose.observed(player, 1.0F);
      this.ticks++;
      if (seen != null && frame != null && !(seen[0] < 0.99F)) {
         this.lastClip = frame.clipId();
         if (!frame.clipId().startsWith("mv_player_climb")) {
            return true;
         } else {
            if (seen[1] > 0.99F) {
               this.hangTicks++;
            } else {
               this.climbTicks++;
            }

            if (this.firstSeconds < 0.0) {
               this.firstSeconds = seen[2];
            }

            this.lastSeconds = seen[2];
            this.minY = Math.min(this.minY, player.getY());
            this.maxY = Math.max(this.maxY, player.getY());
            double centre = player.getZ() - -1.95;
            ComboOneMotion.Pose pose = frame.pose();

            for (String arm : new String[]{"bipedRightForearm", "bipedLeftForearm"}) {
               float side = arm.contains("Right") ? 6.0F : -6.0F;
               Vector3f fist = new Vector3f(side, 13.3F, 0.0F);
               pose.transform(arm, fist, new Vector3f());
               double off = Math.abs(centre + (fist.z - 2.0F) / 16.0F);
               if (seen[0] > 0.99F && seen[1] < 0.01F && fist.y > 16.0F && off > this.worstHand) {
                  this.worstHand = off;
                  this.worstAt = String.format(Locale.ROOT, "%s at %.3f s, player %.3f from the face, fist z %.2f px", arm, seen[2], centre, fist.z);
               }
            }

            Vector3f pelvis = new Vector3f(0.0F, 12.0F, -2.0F);
            pose.transform("bipedBody", pelvis, new Vector3f());
            this.worstBody = Math.max(this.worstBody, centre + pelvis.z / 16.0F);
            Vector3f facing = new Vector3f(0.0F, 0.0F, -1.0F);
            pose.transform("bipedHead", new Vector3f(0.0F, 24.0F, 0.0F), facing);
            double headYaw = Math.abs(Mth.wrapDegrees(Math.toDegrees(Math.atan2(facing.x, -facing.z)) + frame.bodyYaw() - seen[3]));
            double headZ = Double.MAX_VALUE;

            for (int x = -4; x <= 4; x += 8) {
               for (int y = 24; y <= 32; y += 8) {
                  for (int w = -4; w <= 4; w += 8) {
                     Vector3f corner = new Vector3f(x, y, w);
                     pose.transform("bipedHead", corner, new Vector3f());
                     headZ = Math.min(headZ, (double)corner.z);
                  }
               }
            }

            double headClear = centre * 16.0 + headZ;
            if (headYaw > this.worstHeadYaw || headClear < this.worstHeadClear) {
               this.worstHeadAt = String.format(
                  Locale.ROOT,
                  "x%d view %.0f/%.0f, head yaw %.1f, clear %.2f px",
                  column,
                  Mth.wrapDegrees(player.getYRot() - seen[3]),
                  player.getXRot(),
                  headYaw,
                  headClear
               );
            }

            this.worstHeadYaw = Math.max(this.worstHeadYaw, headYaw);
            this.worstHeadClear = Math.min(this.worstHeadClear, headClear);
            if (this.ticks % 5 == 0) {
               script.log(
                  String.format(
                     Locale.ROOT,
                     "climb x%d y %.3f clip %s at %.3f s climb %.2f hang %.2f yaw %.0f shift %.2f",
                     column,
                     player.getY(),
                     frame.clipId(),
                     seen[2],
                     seen[0],
                     seen[1],
                     seen[3],
                     seen[4]
                  )
               );
            }

            return true;
         }
      } else {
         return true;
      }
   }

   private void report(ClientAudit.Script s, String leg) {
      HageQa.result(
         s,
         leg + "_climb_clip_active",
         this.climbTicks + this.hangTicks > 10,
         String.format(
            Locale.ROOT,
            "%d climb + %d hang ticks of %d sampled, last clip %s, take %.3f -> %.3f s, y %.2f -> %.2f",
            this.climbTicks,
            this.hangTicks,
            this.ticks,
            this.lastClip,
            this.firstSeconds,
            this.lastSeconds,
            this.minY,
            this.maxY
         )
      );
      HageQa.result(
         s, leg + "_fists_on_face", this.worstHand < 0.1, String.format(Locale.ROOT, "worst fist %.3f blocks off the face (%s)", this.worstHand, this.worstAt)
      );
      HageQa.result(s, leg + "_body_near_face", this.worstBody <= 0.3, String.format(Locale.ROOT, "worst hip front %.3f blocks from the face", this.worstBody));
   }

   private void sideCamera(Minecraft mc) {
      if (this.sideCamera == null) {
         this.sideCamera = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
      }

      Vec3 eye = mc.player.position().add(2.2, 1.2, 0.1);
      this.sideCamera.snapTo(eye.x, eye.y - this.sideCamera.getEyeHeight(), eye.z, 90.0F, 5.0F);
      this.sideCamera.setYHeadRot(90.0F);
      mc.setCameraEntity(this.sideCamera);
   }
}
