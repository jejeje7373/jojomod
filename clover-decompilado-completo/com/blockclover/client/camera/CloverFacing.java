package com.blockclover.client.camera;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.quest.site.DrillProp;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.renderstate.AvatarRenderStateModifier;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent.Post;
import org.jspecify.annotations.Nullable;

public final class CloverFacing {
   private static final double ENGAGE_RANGE = 6.0;
   private static final double KEEP_RANGE = 5.0;
   private static final float KEEP_TURN = 15.0F;
   private static final float WALK_TURN = 50.0F;
   private static final float WALK_HEAD = 75.0F;
   private static final float SIDE = 45.0F;
   private static final float SIDE_MAX = 145.0F;
   private static final int SIDE_TICKS = 4;
   private static final float HEAD_RATE = 0.6F;
   private static final float BODY_RATE = 0.45F;
   private static final float MAX_TURN = 30.0F;
   private static boolean live;
   private static int lastTick;
   private static int viewStartTick;
   private static int sideTicks;
   private static int sideHold;
   @Nullable
   private static float[] sideAim;
   private static int focusId = -1;
   private static float focusYaw;
   private static float focusPitch;
   @Nullable
   private static Vec3 focus;
   private static float head;
   private static float body;
   private static float pitch;
   private static float pitchO;
   private static float aimWeight;
   private static float oldAimWeight;
   private static boolean bodyTarget;
   private static float bodyGoal;
   private static float sampledLook;

   private CloverFacing() {
   }

   static void register(IEventBus modBus) {
      NeoForge.EVENT_BUS.addListener(CloverFacing::tick);
      modBus.addListener(event -> event.registerAvatarEntityModifier(new AvatarRenderStateModifier() {
         public <T extends Avatar & ClientAvatarEntity> void accept(T avatar, AvatarRenderState state) {
            if (CloverFacing.live && avatar == Minecraft.getInstance().player) {
               state.xRot = Mth.lerp(state.partialTick, CloverFacing.pitchO, CloverFacing.pitch);
            }
         }
      }));
   }

   static void reset() {
      live = false;
      focusId = -1;
      focus = null;
      sideHold = 0;
      sideTicks = 0;
      sideAim = null;
      oldAimWeight = 0.0F;
      aimWeight = 0.0F;
      bodyTarget = false;
   }

   @Nullable
   static Vec3 focus() {
      return focus;
   }

   @Nullable
   static Vec3 focus(LocalPlayer player) {
      return visibleChest(player, keptEntity(player));
   }

   @Nullable
   private static Entity keptEntity(LocalPlayer player) {
      Entity kept = focusId < 0 ? null : player.level().getEntity(focusId);
      Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
      Vec3 eye = player.getEyePosition();
      return kept != null
            && kept.isAlive()
            && CloverFollowCamera.owns(camera)
            && !(Math.abs(Mth.wrapDegrees(player.getYRot() - focusYaw)) > 15.0F)
            && !(Math.abs(player.getXRot() - focusPitch) > 15.0F)
            && CloverCameraMath.keepsFacing(
               kept.getX() - eye.x,
               kept.getY() + kept.getBbHeight() - eye.y,
               kept.getZ() - eye.z,
               camera.position().x - eye.x,
               camera.position().y - eye.y,
               camera.position().z - eye.z,
               camera.yRot(),
               camera.xRot(),
               kept.getBbWidth() * 0.5
            )
         ? kept
         : null;
   }

   private static boolean isFocusEntity(@Nullable Entity entity) {
      return entity instanceof LivingEntity || entity instanceof DrillProp prop && prop.kind() == DrillProp.Kind.DUMMY;
   }

   static void onConfirmedMeleeHit(LocalPlayer player, int targetId) {
      if (targetId >= 0 && focusId != targetId) {
         Entity victim = player.level().getEntity(targetId);
         if (isFocusEntity(victim) && victim.isAlive() && victim.getBoundingBox().getCenter().distanceToSqr(player.getEyePosition()) <= 25.0) {
            focusId = targetId;
            focusYaw = player.getYRot();
            focusPitch = player.getXRot();
            focus = visibleChest(player, keptEntity(player));
         } else {
            focusId = -1;
            focus = null;
         }
      }
   }

   @Nullable
   private static Vec3 visibleChest(LocalPlayer player, @Nullable Entity kept) {
      if (kept == null) {
         return null;
      } else {
         Vec3 eye = player.getEyePosition();
         Vec3 chest = kept.position().add(0.0, kept.getBbHeight() * 0.6, 0.0);
         double dx = chest.x - eye.x;
         double dz = chest.z - eye.z;
         boolean visible = kept instanceof DrillProp prop ? prop.visibleFrom(player) : player.hasLineOfSight(kept);
         return dx * dx + dz * dz > 0.16 && visible ? chest : null;
      }
   }

   @Nullable
   public static CloverFacing.Aim swordAim(AbstractClientPlayer player, float partial) {
      if (player instanceof RemotePlayer) {
         return CloverFacing.Aim.tracked(player.yHeadRotO, player.yHeadRot, player.xRotO, player.getXRot(), player.yBodyRotO, player.yBodyRot, partial);
      } else if (live && CloverShoulderCamera.applies(player)) {
         float weight = Mth.lerp(partial, oldAimWeight, aimWeight);
         float skyPitch = Mth.lerp(partial, player.xRotO, player.getXRot());
         return new CloverFacing.Aim(
            Mth.rotLerp(partial, player.yHeadRotO, head),
            Mth.lerp(weight, skyPitch, Mth.lerp(partial, pitchO, pitch)),
            Mth.rotLerp(partial, player.yBodyRotO, body),
            weight
         );
      } else {
         return null;
      }
   }

   public static float swordBodyYaw(AbstractClientPlayer player, float fallback) {
      if (live && bodyTarget && CloverShoulderCamera.applies(player)) {
         return Math.abs(Mth.wrapDegrees(player.getYRot() - sampledLook)) > 15.0F ? fallback : fallback + aimWeight * Mth.wrapDegrees(bodyGoal - fallback);
      } else {
         return fallback;
      }
   }

   public static ComboOneMotion.Pose swordHead(AbstractClientPlayer player, float partial, float bodyYaw, ComboOneMotion.Pose pose, float recoveryWeight) {
      CloverFacing.Aim aim = swordAim(player, partial);
      if (aim == null) {
         return pose;
      } else {
         float viewWeight = player instanceof LocalPlayer ? shoulderEntryWeight(player.tickCount - viewStartTick, partial) : 1.0F;
         return pose.aimHead(Mth.wrapDegrees(aim.headYaw - bodyYaw), aim.pitch, aim.weight, recoveryWeight * viewWeight);
      }
   }

   static float shoulderEntryWeight(int ticks, float partial) {
      return Math.clamp((ticks + partial) / 4.0F, 0.0F, 1.0F);
   }

   private static void updateFocus(LocalPlayer player, @Nullable Vec3 target) {
      focus = null;
      Entity on = target == null ? null : CloverShoulderAim.targetEntity();
      if (on == null) {
         Entity kept = keptEntity(player);
         if (kept == null) {
            focusId = -1;
         } else {
            focus = visibleChest(player, kept);
         }
      } else {
         focusId = isFocusEntity(on) && target.distanceToSqr(player.getEyePosition()) <= 25.0 ? on.getId() : -1;
         focusYaw = player.getYRot();
         focusPitch = player.getXRot();
      }
   }

   private static void tick(Post event) {
      if (event.getEntity() instanceof LocalPlayer player && player == Minecraft.getInstance().player) {
         if (!CloverShoulderCamera.applies(player) || !player.isAlive() || player.isFallFlying() || player.isVisuallySwimming() || player.isSpectator()) {
            reset();
         } else if (CloverFollowCamera.previewing()) {
            if (live) {
               player.yHeadRot = head;
               player.yBodyRot = body;
               pitchO = pitch;
            }
         } else {
            if (!live || player.tickCount != lastTick + 1) {
               reset();
               live = true;
               viewStartTick = player.tickCount;
               head = player.yHeadRotO;
               body = player.yBodyRotO;
               pitch = player.xRotO;
            }

            lastTick = player.tickCount;
            Vec3 target = CloverShoulderAim.frameTarget(player, 1.0F);
            boolean sceneTarget = CloverShoulderAim.frameHit();
            updateFocus(player, target);
            if (focus != null) {
               target = focus;
               sceneTarget = true;
            } else if (CloverShoulderAim.targetEntity() == null) {
               Vec3 beside = CloverShoulderAim.blockBehind(player);
               if (beside != null) {
                  target = beside;
                  sceneTarget = true;
               }
            }

            float[] aim = target == null ? new float[]{player.getYRot(), player.getXRot()} : CloverAimMath.rotation(target.subtract(player.getEyePosition()));
            boolean onBody = focus != null || CloverShoulderAim.targetEntity() != null;
            float side = onBody ? 0.0F : Math.abs(Mth.wrapDegrees(aim[0] - player.getYRot()));
            sideTicks = side > 45.0F ? sideTicks + 1 : 0;
            double dx = player.getX() - player.xo;
            double dz = player.getZ() - player.zo;
            boolean moving = dx * dx + dz * dz > 0.0025;
            boolean turned = side <= 145.0F && sideTicks >= 4;
            if (turned) {
               sideAim = aim;
               sideHold = 4;
            } else if (!onBody && moving && sideAim != null && sideHold-- > 0) {
               aim = sideAim;
               sceneTarget = true;
            } else if (side > 45.0F) {
               aim = new float[]{player.getYRot(), player.getXRot()};
               sceneTarget = false;
            }

            if (!turned && sideHold <= 0) {
               sideAim = null;
            }

            pitchO = pitch;
            pitch = pitch + (aim[1] - pitch) * 0.6F;
            head = head + Mth.clamp(CloverCameraMath.turn(head, aim[0], 0.6F) - head, -30.0F, 30.0F);
            boolean engaged = player.attackAnim > 0.0F || target != null && onBody && target.distanceToSqr(player.getEyePosition()) <= 36.0;
            Input keys = player.input.keyPresses;
            boolean traveling = moving || keys.forward() || keys.backward() || keys.left() || keys.right();
            bodyTarget = sceneTarget
               && target != null
               && (!traveling || engaged)
               && (onBody || side >= 4.0F || target.distanceToSqr(player.getEyePosition()) <= 36.0);
            sampledLook = player.getYRot();
            bodyGoal = aim[0];
            oldAimWeight = aimWeight;
            aimWeight = Mth.approach(aimWeight, sceneTarget ? 1.0F : 0.0F, 0.33333334F);
            body = moving && !engaged ? player.yBodyRot : body + Mth.clamp(CloverCameraMath.turn(body, aim[0], 0.45F) - body, -30.0F, 30.0F);
            float off = Mth.wrapDegrees(head - body);
            if (moving && !engaged && !onBody) {
               if (Math.abs(off) > 75.0F) {
                  head = body + Math.signum(off) * 75.0F;
               }
            } else if (Math.abs(off) > 50.0F) {
               body = body + (off - Math.signum(off) * 50.0F);
            }

            player.yHeadRot = head = player.yHeadRotO + Mth.wrapDegrees(head - player.yHeadRotO);
            player.yBodyRot = body = player.yBodyRotO + Mth.wrapDegrees(body - player.yBodyRotO);
         }
      }
   }

   public record Aim(float headYaw, float pitch, float bodyYaw, float weight) {
      static CloverFacing.Aim tracked(float headBefore, float headNow, float pitchBefore, float pitchNow, float bodyBefore, float bodyNow, float partial) {
         return new CloverFacing.Aim(
            Mth.rotLerp(partial, headBefore, headNow), Mth.lerp(partial, pitchBefore, pitchNow), Mth.rotLerp(partial, bodyBefore, bodyNow), 1.0F
         );
      }
   }
}
