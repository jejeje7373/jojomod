package com.blockclover.client.combat;

import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.PlayerClimbRules;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.Plane;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class ClientClimbPose {
   private static final JsonObject CONFIG = config();
   private static final String CLIP = CONFIG.get("clip").getAsString();
   private static final String HANG = CONFIG.get("idle").getAsString();
   private static final double CYCLE = CONFIG.get("cyclePx").getAsDouble();
   private static final double FACE = CONFIG.get("facePx").getAsDouble();
   private static final double MAX_SHIFT = CONFIG.get("maxShiftPx").getAsDouble();
   private static final double BLEND = CONFIG.get("blendSeconds").getAsDouble();
   private static final double STILL = CONFIG.get("stillBlocksPerTick").getAsDouble();
   private static final float HEAD_TURN = 50.0F;
   private static final float HEAD_GAP = 0.25F;
   private static final Map<AbstractClientPlayer, ClientClimbPose.State> STATES = new WeakHashMap<>();

   private ClientClimbPose() {
   }

   private static JsonObject config() {
      String path = "/assets/blockclover/animations/unreal/climb.json";

      try {
         JsonObject var2;
         try (InputStreamReader reader = new InputStreamReader(
               Objects.requireNonNull(ClientClimbPose.class.getResourceAsStream(path), path), StandardCharsets.UTF_8
            )) {
            var2 = JsonParser.parseReader(reader).getAsJsonObject();
         }

         return var2;
      } catch (IOException var6) {
         throw new IllegalStateException(path, var6);
      }
   }

   @Nullable
   public static ClientSwordLocomotion.Frame apply(AbstractClientPlayer player, float partial, @Nullable ClientSwordLocomotion.Frame ground) {
      ClientClimbPose.State s = update(player);
      float w = PlayerClimbRules.smooth(Mth.lerp(partial, s.climbO, s.climb));
      if (w <= 0.0F) {
         return ground;
      } else {
         double y = Mth.lerp(partial, player.yo, player.getY());
         double now = (double)player.level().getGameTime() + partial;
         double seconds = PlayerClimbRules.phaseSeconds(y, CYCLE, ComboOneMotion.takeDuration(CLIP));
         ComboOneMotion.Pose climb = ComboOneMotion.blend(
            ComboOneMotion.sampleTake(CLIP, seconds),
            ComboOneMotion.sampleTake(HANG, now / 20.0 % ComboOneMotion.takeDuration(HANG)),
            PlayerClimbRules.smooth(Mth.lerp(partial, s.hangO, s.hang))
         );
         Vector3f var10000 = climb.boneOffset(0);
         var10000.z = var10000.z - (float)s.shift;
         float faceYaw = Float.isNaN(s.yaw) ? Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot) : s.yaw;
         float view = Mth.rotLerp(partial, player.yRotO, player.getYRot());
         float pitch = Mth.lerp(partial, player.xRotO, player.getXRot());
         climb = aimHead(climb, Math.clamp(Mth.wrapDegrees(view - faceYaw), -50.0F, 50.0F), pitch, Float.isNaN(s.yaw) ? Float.NaN : (float)s.plane);
         if (ground == null) {
            String idle = ComboOneMotion.meleeTake("idle");
            ground = new ClientSwordLocomotion.Frame(
               idle,
               now / 20.0 % ComboOneMotion.locomotionDuration(idle),
               player.yBodyRot,
               ComboOneMotion.sampleLocomotion(idle, now / 20.0 % ComboOneMotion.locomotionDuration(idle), true)
            );
         }

         float yaw = w >= 1.0F ? faceYaw : Mth.rotLerp(w, ground.bodyYaw(), faceYaw);
         ComboOneMotion.Pose pose = ComboOneMotion.blend(
            ComboOneMotion.rebaseYaw(ground.pose(), Mth.wrapDegrees(ground.bodyYaw() - yaw)),
            ComboOneMotion.rebaseYaw(climb, Mth.wrapDegrees(faceYaw - yaw)),
            w
         );
         return new ClientSwordLocomotion.Frame(w >= 0.5F ? CLIP : ground.clipId(), seconds, yaw, pose);
      }
   }

   private static ComboOneMotion.Pose aimHead(ComboOneMotion.Pose take, float yaw, float pitch, float plane) {
      ComboOneMotion.Pose aimed = take.aimHead(yaw, pitch, 1.0F, 1.0F);
      if (!Float.isNaN(plane) && !(headClearance(aimed, plane) >= 0.25F)) {
         Vector3f forward = new Vector3f(0.0F, 0.0F, -1.0F);
         take.transform("bipedHead", new Vector3f(0.0F, 24.0F, 0.0F), forward);
         float takeYaw = (float)Math.toDegrees(Math.atan2(forward.x, -forward.z));
         float takePitch = (float)Math.toDegrees(Math.atan2(-forward.y, Math.hypot(forward.x, forward.z)));
         float lowPitch = Math.min(pitch, takePitch);
         if (headClearance(take.aimHead(yaw, lowPitch, 1.0F, 1.0F), plane) < 0.25F) {
            pitch = lowPitch;
            float lo = 0.0F;
            float hi = 1.0F;

            for (int i = 0; i < 8; i++) {
               float mid = (lo + hi) / 2.0F;
               if (headClearance(take.aimHead(Mth.lerp(mid, takeYaw, yaw), pitch, 1.0F, 1.0F), plane) >= 0.25F) {
                  lo = mid;
               } else {
                  hi = mid;
               }
            }

            return take.aimHead(Mth.lerp(lo, takeYaw, yaw), pitch, 1.0F, 1.0F);
         } else {
            float lo = 0.0F;
            float hi = 1.0F;

            for (int ix = 0; ix < 8; ix++) {
               float mid = (lo + hi) / 2.0F;
               if (headClearance(take.aimHead(yaw, Mth.lerp(mid, lowPitch, pitch), 1.0F, 1.0F), plane) >= 0.25F) {
                  lo = mid;
               } else {
                  hi = mid;
               }
            }

            return take.aimHead(yaw, Mth.lerp(lo, lowPitch, pitch), 1.0F, 1.0F);
         }
      } else {
         return aimed;
      }
   }

   private static float headClearance(ComboOneMotion.Pose pose, float plane) {
      float z = Float.MAX_VALUE;
      Vector3f point = new Vector3f();
      Vector3f normal = new Vector3f();

      for (int x = -4; x <= 4; x += 8) {
         for (int y = 24; y <= 32; y += 8) {
            for (int w = -4; w <= 4; w += 8) {
               pose.transform("bipedHead", point.set(x, y, w), normal.set(0.0F, 0.0F, -1.0F));
               z = Math.min(z, point.z);
            }
         }
      }

      return z + plane;
   }

   public static boolean isClimbClip(String clipId) {
      return CLIP.equals(clipId);
   }

   @Nullable
   public static float[] observed(AbstractClientPlayer player, float partial) {
      ClientClimbPose.State s = STATES.get(player);
      if (s != null && (!(s.climb <= 0.0F) || !(s.climbO <= 0.0F))) {
         double y = Mth.lerp(partial, player.yo, player.getY());
         return new float[]{
            PlayerClimbRules.smooth(Mth.lerp(partial, s.climbO, s.climb)),
            PlayerClimbRules.smooth(Mth.lerp(partial, s.hangO, s.hang)),
            (float)PlayerClimbRules.phaseSeconds(y, CYCLE, ComboOneMotion.takeDuration(CLIP)),
            Float.isNaN(s.yaw) ? player.yBodyRot : s.yaw,
            (float)s.shift
         };
      } else {
         return null;
      }
   }

   private static ClientClimbPose.State update(AbstractClientPlayer player) {
      ClientClimbPose.State s = STATES.computeIfAbsent(player, p -> new ClientClimbPose.State());
      long now = player.level().getGameTime();
      if (s.tick == now) {
         return s;
      } else {
         double dy = player.getY() - player.yo;
         boolean on = player.isAlive()
            && !player.isSpectator()
            && !player.isPassenger()
            && !player.getAbilities().flying
            && !player.isFallFlying()
            && PlayerClimbRules.climbing(player.onClimbable(), player.onGround(), dy);
         if (s.tick != Long.MIN_VALUE && now - s.tick <= 20L && now >= s.tick) {
            for (long t = s.tick; t < now; t++) {
               s.climbO = s.climb;
               s.hangO = s.hang;
               s.climb = PlayerClimbRules.step(s.climb, on, BLEND);
               s.hang = PlayerClimbRules.step(s.hang, Math.abs(dy) < STILL, BLEND);
            }
         } else {
            s.climbO = s.climb = on ? 1.0F : 0.0F;
            s.hangO = s.hang = Math.abs(dy) < STILL ? 1.0F : 0.0F;
         }

         s.tick = now;
         if (on) {
            face(player, s);
         } else if (s.climb <= 0.0F && s.climbO <= 0.0F) {
            s.yaw = Float.NaN;
         }

         return s;
      }
   }

   private static void face(AbstractClientPlayer player, ClientClimbPose.State s) {
      BlockPos pos = player.getLastClimbablePos().orElse(player.blockPosition());
      BlockState state = player.level().getBlockState(pos);
      Direction wall = null;
      if (state.hasProperty(LadderBlock.FACING)) {
         wall = ((Direction)state.getValue(LadderBlock.FACING)).getOpposite();
      } else if (state.getBlock() instanceof VineBlock) {
         float best = Float.MAX_VALUE;

         for (Direction dir : Plane.HORIZONTAL) {
            float off = Math.abs(Mth.wrapDegrees(dir.toYRot() - player.getYRot()));
            if ((Boolean)state.getValue(VineBlock.getPropertyForFace(dir)) && off < best) {
               best = off;
               wall = dir;
            }
         }
      }

      if (wall == null) {
         s.yaw = Float.NaN;
         s.shift = 0.0;
      } else {
         boolean x = wall.getAxis() == Axis.X;
         int sign = wall.getAxisDirection().getStep();
         double plane = (x ? pos.getX() : pos.getZ()) + 0.5 + sign * 0.45;
         double distance = (plane - (x ? player.getX() : player.getZ())) * sign;
         s.yaw = wall.toYRot();
         s.shift = PlayerClimbRules.faceShift(distance * 16.0, FACE, MAX_SHIFT);
         s.plane = distance * 16.0;
      }
   }

   private static final class State {
      long tick = Long.MIN_VALUE;
      float climbO;
      float climb;
      float hangO;
      float hang;
      float yaw;
      double shift;
      double plane;
   }
}
