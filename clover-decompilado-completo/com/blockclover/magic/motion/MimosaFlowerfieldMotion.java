package com.blockclover.magic.motion;

import com.blockclover.aim.SpellClip;
import com.blockclover.magic.CloverMimosaKit;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.jspecify.annotations.Nullable;

public final class MimosaFlowerfieldMotion {
   private static final double EPS = 1.0E-9;
   public static final double CORRECTION_BLEND_TICKS = 4.0;

   private MimosaFlowerfieldMotion() {
   }

   public static int encodeHeading(Vec3 dir) {
      return (int)Math.round(Math.toDegrees(Math.atan2(dir.x, dir.z)) * 10000.0);
   }

   public static Vec3 direction(int encodedHeading) {
      double angle = Math.toRadians(encodedHeading / 10000.0);
      return new Vec3(Math.sin(angle), 0.0, Math.cos(angle));
   }

   public static double maxTravel() {
      return CloverMimosaKit.page("mimosa_flowerbud_shot").range();
   }

   public static Vec3 horizontalHeading(Vec3 origin, Vec3 aim) {
      return horizontalHeading(origin, aim, new Vec3(0.0, 0.0, -1.0));
   }

   public static Vec3 horizontalHeading(Vec3 origin, Vec3 aim, Vec3 fallback) {
      double x = aim.x - origin.x;
      double z = aim.z - origin.z;
      if (Math.sqrt(x * x + z * z) < 1.0E-9) {
         x = fallback.x;
         z = fallback.z;
      }

      double length = Math.sqrt(x * x + z * z);
      return length < 1.0E-9 ? new Vec3(0.0, 0.0, -1.0) : new Vec3(x / length, 0.0, z / length);
   }

   public static Vec3 lookPoint(Vec3 feet, Vec3 look) {
      CloverMimosaKit.Page page = CloverMimosaKit.page("mimosa_flowerbud_shot");
      Vec3 d = horizontalHeading(Vec3.ZERO, look);
      return new Vec3(feet.x + d.x * page.range(), feet.y, feet.z + d.z * page.range());
   }

   public static Vec3 clampSteer(Vec3 point, Vec3 feet) {
      CloverMimosaKit.Page page = CloverMimosaKit.page("mimosa_flowerbud_shot");
      double x = point.x - feet.x;
      double z = point.z - feet.z;
      double d = Math.sqrt(x * x + z * z);
      if (d <= page.range()) {
         return point;
      } else {
         double k = page.range() / d;
         return new Vec3(feet.x + x * k, point.y, feet.z + z * k);
      }
   }

   public static Vec3 resolveSteerPoint(Vec3 feet, Vec3 dir, boolean hitSurface, @Nullable Vec3 groundBelow) {
      Vec3 raw = hitSurface && groundBelow != null ? groundBelow : lookPoint(feet, dir);
      return clampSteer(raw, feet);
   }

   public static Vec3 resolveSteer(Level level, @Nullable Entity caster, @Nullable Vec3 aim, Vec3 eye, Vec3 feet, Vec3 fallbackLook) {
      if (aim == null) {
         return clampSteer(lookPoint(feet, fallbackLook), feet);
      } else {
         Vec3 toAim = aim.subtract(eye);
         double distSq = toAim.lengthSqr();
         Vec3 dir = distSq > 1.0E-18 ? toAim.scale(1.0 / Math.sqrt(distSq)) : fallbackLook;
         if (distSq > 4096.0) {
            return clampSteer(lookPoint(feet, dir), feet);
         } else {
            boolean hitSurface;
            if (caster instanceof Player) {
               boolean hitBlock = SpellClip.clip(level, aim.subtract(dir.scale(0.15)), aim.add(dir.scale(0.15)), caster).getType() == Type.BLOCK;
               boolean hitEntity = !hitBlock
                  && !level.getEntities(caster, new AABB(aim, aim).inflate(0.35), e -> !e.isSpectator() && e.isPickable() && e.isAlive()).isEmpty();
               hitSurface = hitBlock || hitEntity;
            } else {
               hitSurface = true;
            }

            Vec3 groundBelow = hitSurface ? groundUnder(level, aim) : null;
            return resolveSteerPoint(feet, dir, hitSurface, groundBelow);
         }
      }
   }

   public static MimosaFlowerfieldMotion.State startField(Vec3 origin, @Nullable Vec3 steerPoint, Vec3 look) {
      Vec3 lookDir = horizontalHeading(Vec3.ZERO, look);
      Vec3 dir = steerPoint != null ? horizontalHeading(origin, steerPoint, lookDir) : lookDir;
      return new MimosaFlowerfieldMotion.State(origin, Vec3.ZERO, dir, steerPoint);
   }

   static double arriveSpeed(double dist, double maxSpeed, double accel) {
      for (int n = 0; n * accel < maxSpeed; n++) {
         double v = dist / (n + 1) + accel * n / 2.0;
         if (v < (n + 1) * accel) {
            return Math.min(maxSpeed, v);
         }
      }

      return maxSpeed;
   }

   static boolean walkable(@Nullable Double h, double y) {
      return h != null && Double.isFinite(h) && h - y <= 1.000000001 && y - h <= 2.000000001;
   }

   public static MimosaFlowerfieldMotion.State steerStep(
      MimosaFlowerfieldMotion.State field, @Nullable Vec3 steerPoint, MimosaFlowerfieldMotion.GroundAt groundAt
   ) {
      CloverMimosaKit.Page page = CloverMimosaKit.page("mimosa_flowerbud_shot");
      return steerStep(field, steerPoint, groundAt, page.maxSpeed(), page.accel());
   }

   public static MimosaFlowerfieldMotion.State steerStep(
      MimosaFlowerfieldMotion.State field, @Nullable Vec3 steerPoint, MimosaFlowerfieldMotion.GroundAt groundAt, double maxSpeed, double accel
   ) {
      Vec3 target = steerPoint != null ? steerPoint : field.target();
      double vx = field.vel().x;
      double vz = field.vel().z;
      if (target != null) {
         double tx = target.x - field.point().x;
         double tz = target.z - field.point().z;
         double dist = Math.sqrt(tx * tx + tz * tz);
         double want = dist < 1.0E-9 ? 0.0 : arriveSpeed(dist, maxSpeed, accel);
         double wx = dist < 1.0E-9 ? 0.0 : tx / dist * want;
         double wz = dist < 1.0E-9 ? 0.0 : tz / dist * want;
         double dx = wx - vx;
         double dz = wz - vz;
         double dv = Math.sqrt(dx * dx + dz * dz);
         if (dv > accel) {
            dx *= accel / dv;
            dz *= accel / dv;
         }

         vx += dx;
         vz += dz;
      }

      double x = field.point().x;
      double y = field.point().y;
      double z = field.point().z;
      Double both = groundAt.height(x + vx, z + vz, y);
      Vec3 point;
      if (walkable(both, y)) {
         point = new Vec3(x + vx, both, z + vz);
      } else {
         boolean xFirst = Math.abs(vx) >= Math.abs(vz);
         Double firstH = xFirst
            ? (Math.abs(vx) > 1.0E-9 ? groundAt.height(x + vx, z, y) : null)
            : (Math.abs(vz) > 1.0E-9 ? groundAt.height(x, z + vz, y) : null);
         if (walkable(firstH, y)) {
            if (xFirst) {
               point = new Vec3(x + vx, firstH, z);
               vz = 0.0;
            } else {
               point = new Vec3(x, firstH, z + vz);
               vx = 0.0;
            }
         } else {
            Double secondH = xFirst
               ? (Math.abs(vz) > 1.0E-9 ? groundAt.height(x, z + vz, y) : null)
               : (Math.abs(vx) > 1.0E-9 ? groundAt.height(x + vx, z, y) : null);
            if (walkable(secondH, y)) {
               if (xFirst) {
                  point = new Vec3(x, secondH, z + vz);
                  vx = 0.0;
               } else {
                  point = new Vec3(x + vx, secondH, z);
                  vz = 0.0;
               }
            } else {
               point = new Vec3(x, y, z);
               vx = 0.0;
               vz = 0.0;
            }
         }
      }

      double speed = Math.sqrt(vx * vx + vz * vz);
      Vec3 dir = speed > 1.0E-9 ? new Vec3(vx / speed, 0.0, vz / speed) : field.dir();
      return new MimosaFlowerfieldMotion.State(point, new Vec3(vx, 0.0, vz), dir, target);
   }

   @Nullable
   public static Vec3 steerAt(List<MimosaFlowerfieldMotion.Steer> steers, int age) {
      Vec3 point = null;

      for (MimosaFlowerfieldMotion.Steer s : steers) {
         if (s.tick() > age) {
            break;
         }

         point = s.point();
      }

      return point;
   }

   public static void insertSteer(List<MimosaFlowerfieldMotion.Steer> steers, int tick, Vec3 point) {
      int i = steers.size();

      while (i > 0 && steers.get(i - 1).tick() > tick) {
         i--;
      }

      if (i > 0 && steers.get(i - 1).tick() == tick) {
         steers.set(i - 1, new MimosaFlowerfieldMotion.Steer(tick, point));
      } else {
         steers.add(i, new MimosaFlowerfieldMotion.Steer(tick, point));
      }
   }

   public static MimosaFlowerfieldMotion.State fieldPath(
      Vec3 origin, Vec3 heading, List<MimosaFlowerfieldMotion.Steer> steers, int age, MimosaFlowerfieldMotion.GroundAt groundAt
   ) {
      int next = 0;
      Vec3 point = null;

      while (next < steers.size() && steers.get(next).tick() <= 0) {
         point = steers.get(next++).point();
      }

      MimosaFlowerfieldMotion.State field = startField(origin, point, heading);

      for (int a = 1; a <= age; a++) {
         while (next < steers.size() && steers.get(next).tick() <= a) {
            point = steers.get(next++).point();
         }

         field = steerStep(field, point, groundAt);
      }

      return field;
   }

   public static void advanceStates(
      List<MimosaFlowerfieldMotion.State> states,
      Vec3 origin,
      Vec3 heading,
      List<MimosaFlowerfieldMotion.Steer> steers,
      int maxAge,
      MimosaFlowerfieldMotion.GroundAt groundAt
   ) {
      int clamped = Math.max(0, maxAge);
      if (states.isEmpty()) {
         states.add(startField(origin, steerAt(steers, 0), heading));
      }

      int startAge = states.size();
      if (startAge <= clamped) {
         int next = 0;
         Vec3 point = null;

         while (next < steers.size() && steers.get(next).tick() < startAge) {
            point = steers.get(next++).point();
         }

         MimosaFlowerfieldMotion.State field = states.get(startAge - 1);

         for (int a = startAge; a <= clamped; a++) {
            while (next < steers.size() && steers.get(next).tick() <= a) {
               point = steers.get(next++).point();
            }

            field = steerStep(field, point, groundAt);
            states.add(field);
         }
      }
   }

   public static int firstDiffAge(List<MimosaFlowerfieldMotion.Steer> a, List<MimosaFlowerfieldMotion.Steer> b) {
      int n = Math.min(a.size(), b.size());

      for (int i = 0; i < n; i++) {
         if (a.get(i).tick() != b.get(i).tick() || a.get(i).point().distanceToSqr(b.get(i).point()) > 1.0E-8) {
            return Math.min(a.get(i).tick(), b.get(i).tick());
         }
      }

      if (a.size() < b.size()) {
         return b.get(n).tick();
      } else {
         return b.size() < a.size() ? a.get(n).tick() : Integer.MAX_VALUE;
      }
   }

   public static void rewind(List<MimosaFlowerfieldMotion.State> states, int age) {
      if (age <= 0) {
         states.clear();
      } else if (states.size() > age) {
         states.subList(age, states.size()).clear();
      }
   }

   public static List<Vec3> fieldPathSteps(
      Vec3 origin, Vec3 heading, List<MimosaFlowerfieldMotion.Steer> steers, int maxAge, MimosaFlowerfieldMotion.GroundAt groundAt
   ) {
      List<MimosaFlowerfieldMotion.State> states = new ArrayList<>(Math.max(1, maxAge + 1));
      advanceStates(states, origin, heading, steers, maxAge, groundAt);
      List<Vec3> out = new ArrayList<>(states.size());

      for (MimosaFlowerfieldMotion.State s : states) {
         out.add(s.point());
      }

      return out;
   }

   public static boolean inside(Vec3 center, Vec3 feet) {
      CloverMimosaKit.Page page = CloverMimosaKit.page("mimosa_flowerbud_shot");
      double dx = feet.x - center.x;
      double dz = feet.z - center.z;
      return Math.abs(feet.y - center.y) <= page.heightTolerance() && Math.sqrt(dx * dx + dz * dz) <= page.radius() + 1.0E-9;
   }

   @Nullable
   public static Double groundHeight(Level level, double x, double z, double fromY) {
      Vec3 at = new Vec3(x, fromY, z);
      if (!level.isLoaded(BlockPos.containing(at))) {
         return null;
      } else {
         BlockHitResult hit = SpellClip.ground(level, at.add(0.0, 1.5, 0.0), at.subtract(0.0, 2.001, 0.0));
         return hit.getType() == Type.BLOCK && !hit.isInside() && hit.getDirection() == Direction.UP && level.getFluidState(hit.getBlockPos()).isEmpty()
            ? hit.getLocation().y
            : Double.NEGATIVE_INFINITY;
      }
   }

   @Nullable
   public static Vec3 ground(Level level, Vec3 at) {
      Double y = groundHeight(level, at.x, at.z, at.y);
      return y != null && Double.isFinite(y) ? new Vec3(at.x, y, at.z) : null;
   }

   @Nullable
   public static Vec3 groundUnder(Level level, Vec3 pos) {
      if (!level.isLoaded(BlockPos.containing(pos))) {
         return null;
      } else {
         BlockHitResult hit = SpellClip.ground(level, pos.add(0.0, 0.05, 0.0), pos.subtract(0.0, 24.0, 0.0));
         return hit.getType() == Type.BLOCK && level.getFluidState(hit.getBlockPos()).isEmpty() ? hit.getLocation() : null;
      }
   }

   public record CorrectionBlend(Vec3 offset, double startAge, int fromAge) {
      public static final MimosaFlowerfieldMotion.CorrectionBlend NONE = new MimosaFlowerfieldMotion.CorrectionBlend(Vec3.ZERO, Double.NEGATIVE_INFINITY, 0);

      public static MimosaFlowerfieldMotion.CorrectionBlend begin(Vec3 previousDrawn, Vec3 nextRaw, double frameAge, int earliestChangeAge) {
         Vec3 diff = previousDrawn.subtract(nextRaw);
         return diff.horizontalDistanceSqr() <= 1.0E-8 && Math.abs(diff.y) <= 1.0E-8
            ? NONE
            : new MimosaFlowerfieldMotion.CorrectionBlend(diff, frameAge, Math.max(0, earliestChangeAge));
      }

      public Vec3 apply(Vec3 raw, double sampleAge, double frameAge) {
         double w = this.weight(sampleAge, frameAge);
         return w > 0.0 ? raw.add(this.offset.scale(w)) : raw;
      }

      public double weight(double sampleAge, double frameAge) {
         double elapsed = frameAge - this.startAge;
         if (!(elapsed < 0.0) && !(elapsed >= 4.0) && (!(this.offset.horizontalDistanceSqr() <= 1.0E-10) || !(Math.abs(this.offset.y) <= 1.0E-10))) {
            double u = Math.clamp(elapsed / 4.0, 0.0, 1.0);
            double temporal = 1.0 - u * u * (3.0 - 2.0 * u);
            double rampStart = Math.min((double)this.fromAge, this.startAge - 1.0);
            double span = Math.max(1.0E-6, this.startAge - rampStart);
            double spatial = this.startAge <= 1.0E-6 ? 1.0 : Math.clamp((sampleAge - rampStart) / span, 0.0, 1.0);
            double w = temporal * spatial;
            return w > 1.0E-9 ? w : 0.0;
         } else {
            return 0.0;
         }
      }
   }

   @FunctionalInterface
   public interface GroundAt {
      @Nullable
      Double height(double var1, double var3, double var5);
   }

   public record State(Vec3 point, Vec3 vel, Vec3 dir, @Nullable Vec3 target) {
   }

   public record Steer(int tick, Vec3 point) {
   }
}
