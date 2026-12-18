package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.SiteGround;
import com.mojang.blaze3d.pipeline.RenderTarget;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.joml.Vector4f;

final class YardGuideFrames {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Vec3 RACK = new Vec3(137.425, 75.85, 62.5);
   private static final BlockPos OUTER_POST = new BlockPos(137, 75, 58);

   private YardGuideFrames() {
   }

   static void fixed(ClientAudit.Script s, String label) {
      face(s, label, new Vec3(138.9, 76.4, 46.9));
      capture(s, label, DrillProp.Kind.TARGET, -1, false);
   }

   static void behindShoulder(ClientAudit.Script s, String label) {
      face(s, label, new Vec3(138.9, 76.4, 50.5));
      capture(s, label, DrillProp.Kind.TARGET, -1, false);
   }

   static void swinging(ClientAudit.Script s) {
      face(s, "swing_readable_from_lane", RACK);
      capture(s, "yard_swing_phase_8", DrillProp.Kind.SWING, 8, false);
      capture(s, "yard_swing_phase_40", DrillProp.Kind.SWING, 40, false);
      s.action("measure_previous_southern_approach", GAME, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         Vec3 lane = SiteGround.anchor("yard", "swing_stand");
         return p.teleportTo(p.level(), 137.5, lane.y, 69.6, Set.of(), 180.0F, 0.0F, true);
      }));
      face(s, "inspect_south_sightline", RACK);
      s.action("record_south_sightline", GAME, 0.2F, (mc, log) -> log.log(sightlines(mc)));
      s.action("stand_in_the_aisle_before_the_north_upright", GAME, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         Vec3 lane = SiteGround.anchor("yard", "swing_stand");
         return p.teleportTo(p.level(), 138.85, lane.y, 56.8, Set.of(), 0.0F, 0.0F, true);
      }));
      Vec3 lowRack = RACK.add(0.0, -0.85, 0.0);
      face(s, "look_back_through_the_rack_post", lowRack);
      int[] attempts = new int[]{0};
      int[] aiming = new int[]{0};
      s.waitFor("existing_post_between_camera_and_all_three_faces", GAME, 0.25F, 18.0F, mc -> {
         Vec3 eye = mc.gameRenderer.mainCamera().position();
         if (postShieldsAll(mc)) {
            s.log("rack post control " + sightlines(mc));
            return true;
         } else {
            ShoulderAimScenario.aimAt(mc, lowRack, aiming);
            if (++attempts[0] % 12 != 1) {
               return false;
            } else {
               s.log("rack post approach " + sightlines(mc));
               double desiredEyeX = RACK.x + (OUTER_POST.getX() + 0.5 - RACK.x) * (eye.z - RACK.z) / (OUTER_POST.getZ() + 0.5 - RACK.z);
               double shift = Math.clamp(desiredEyeX - eye.x, -0.75, 0.75);
               float yaw = mc.player.getYRot();
               float pitch = mc.player.getXRot();

               try {
                  HageQa.onServer(mc, p -> p.teleportTo(p.level(), p.getX() + shift, p.getY(), p.getZ(), Set.of(), yaw, pitch, true));
                  return false;
               } catch (Exception var13) {
                  throw new IllegalStateException("Could not move to the blocked sightline", var13);
               }
            }
         }
      });
      capture(s, "yard_rack_behind_outer_post", DrillProp.Kind.SWING, -1, true);
      s.action("return_to_open_swinging_lane", GAME, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         Vec3 lane = SiteGround.anchor("yard", "swing_stand");
         return p.teleportTo(p.level(), lane.x, lane.y, lane.z, Set.of(), -90.0F, 0.0F, true);
      }));
      face(s, "clear_post_view", RACK);
      capture(s, "yard_rack_clear_again", DrillProp.Kind.SWING, -1, false);
   }

   private static void face(ClientAudit.Script s, String label, Vec3 aim) {
      int[] steady = new int[]{0};
      s.waitFor(label + "_compose", GAME, 0.2F, 12.0F, mc -> ShoulderAimScenario.aimAt(mc, aim, steady));
   }

   private static boolean postShieldsAll(Minecraft mc) {
      int shielded = 0;

      for (Entity entity : mc.level.entitiesForRendering()) {
         if (entity instanceof DrillProp prop && prop.kind() == DrillProp.Kind.SWING) {
            Vec3 tip = prop.hittableFace(mc.level.getGameTime()).add(0.0, 0.1, 0.0);
            BlockHitResult hit = mc.level.clip(new ClipContext(mc.gameRenderer.mainCamera().position(), tip, Block.OUTLINE, Fluid.NONE, prop));
            if (hit.getType() == Type.BLOCK && hit.getBlockPos().getX() == OUTER_POST.getX() && hit.getBlockPos().getZ() == OUTER_POST.getZ()) {
               shielded++;
            }
         }
      }

      return shielded == 3;
   }

   private static String sightlines(Minecraft mc) {
      Vec3 eye = mc.gameRenderer.mainCamera().position();
      StringBuilder rays = new StringBuilder("player=").append(mc.player.position()).append(" eye=").append(eye);

      for (Entity entity : mc.level.entitiesForRendering()) {
         if (entity instanceof DrillProp prop && prop.kind() == DrillProp.Kind.SWING) {
            Vec3 tip = prop.hittableFace(mc.level.getGameTime()).add(0.0, 0.1, 0.0);
            BlockHitResult hit = mc.level.clip(new ClipContext(eye, tip, Block.OUTLINE, Fluid.NONE, prop));
            rays.append(" spot=").append(prop.spot()).append(":").append(hit.getType()).append('@').append(hit.getLocation());
            if (hit.getType() == Type.BLOCK) {
               rays.append('/').append(mc.level.getBlockState(hit.getBlockPos()));
            }
         }
      }

      return rays.toString();
   }

   static void capture(ClientAudit.Script s, String label, DrillProp.Kind bank, int phase, boolean blocked) {
      s.waitFor(
         label,
         GAME,
         0.25F,
         12.0F,
         mc -> {
            long tick = mc.level.getGameTime();
            int now = (int)Math.floorMod(tick, 64L);
            if ((phase < 0 || Math.floorMod(now - phase, 64) <= 2) && (!blocked || postShieldsAll(mc))) {
               RenderTarget target = mc.gameRenderer.mainRenderTarget();
               Vec3 eye = mc.gameRenderer.mainCamera().position();
               StringBuilder tips = new StringBuilder();
               Vector4f clip = new Vector4f();
               double t = (float)tick + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);

               for (Entity entity : mc.level.entitiesForRendering()) {
                  if (entity instanceof DrillProp prop && prop.kind() == bank) {
                     Vec3 tip = prop.markAnchor(t);
                     if (QuestHud.worldToClip(tip.x, tip.y, tip.z, clip) && !(clip.w <= 0.0F)) {
                        BlockHitResult hit = mc.level.clip(new ClipContext(eye, tip, Block.OUTLINE, Fluid.NONE, prop));
                        double x = (1.0F + clip.x / clip.w) * 0.5 * target.width;
                        double y = (1.0F - clip.y / clip.w) * 0.5 * target.height;
                        tips.append(" spot=")
                           .append(prop.spot())
                           .append("/id=")
                           .append(prop.getId())
                           .append(" px=(")
                           .append(Math.round(x))
                           .append(',')
                           .append(Math.round(y))
                           .append(')')
                           .append(" firstBlock=")
                           .append(hit.getType() == Type.MISS ? "clear" : hit.getBlockPos());
                     }
                  }
               }

               s.log(label + " phase=" + now + " time=" + t + " eye=" + eye + " personal=" + QuestClientModel.view().yardFaces() + tips);
               Screenshot.grab(s.output().toFile(), label + ".png", target, 1, ignored -> {});
               return true;
            } else {
               return false;
            }
         }
      );
   }
}
