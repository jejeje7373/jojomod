package com.blockclover.relic.spell;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;

public final class MirrorMasqueradeRules {
   public static final String MOVE = "scroll_mirror_masquerade";
   public static final int EMERGE = 12;
   public static final int FLASH = 16;
   public static final int UNTARGETABLE_TICKS = 10;
   public static final int COPIES_START = 18;
   public static final int PANE_BURST = 23;
   public static final int DURATION = 120;
   public static final int COPIES_END = 138;
   public static final int SHATTER_DEMO = 72;
   public static final int SHATTER_TICKS = 7;
   public static final int END = 152;
   public static final int COPY_COUNT = 3;
   public static final double MAX_RADIUS = 4.0;
   public static final double PORTAL_RADIUS = 2.45;
   public static final double SUB_STEP = 0.35;
   public static final double MAX_STEP_UP = 1.05;
   public static final double MAX_DROP = 2.0;
   public static final double[] COPY_ANGLES = new double[]{1.94, -2.16, 2.71};
   public static final double[] PORTAL_RADII = new double[]{2.94, 2.95, 3.24};
   public static final double[] PORTAL_YAWS = new double[]{52.0, -56.0, 50.0};
   public static final double STEP_BEHIND = -0.42;
   public static final double STEP_CLEAR = 0.88;
   public static final int[][] MIRROR_SIGNS = new int[][]{{-1, 1}, {1, -1}, {-1, -1}};
   private static final double[] SPAWN_FRACS = new double[]{1.0, 0.72, 0.45, 0.2};
   public static final MirrorMasqueradeRules.World OPEN_WORLD = new MirrorMasqueradeRules.World() {
      @Override
      public boolean loaded(double x, double z) {
         return true;
      }

      @Override
      public boolean free(double x, double y, double z) {
         return true;
      }

      @Override
      public Double floor(double x, double z, double y) {
         return 0.0;
      }

      @Override
      public boolean wet(double x, double y, double z) {
         return false;
      }
   };

   private MirrorMasqueradeRules() {
   }

   public static MirrorMasqueradeRules.Timeline timeline(int startTick) {
      return timeline(startTick, MirrorMasqueradeRules.Params.DEFAULT);
   }

   public static MirrorMasqueradeRules.Timeline timeline(int startTick, MirrorMasqueradeRules.Params p) {
      return new MirrorMasqueradeRules.Timeline(
         startTick,
         startTick + p.emerge(),
         startTick + p.flash(),
         startTick + p.flash() + p.untargetableTicks(),
         startTick + p.copiesStart(),
         startTick + p.copiesStart() + p.duration()
      );
   }

   public static boolean isCasterUntargetable(MirrorMasqueradeRules.CastState state, int tick) {
      return state != null && state.active && tick >= state.tl.flash() && tick < state.tl.untargetableEnd();
   }

   public static double[] clampOffset(double dx, double dz, double maxR) {
      double d = Math.hypot(dx, dz);
      if (!(d <= maxR) && !(d < 1.0E-9)) {
         double s = maxR / d;
         return new double[]{dx * s, dz * s};
      } else {
         return new double[]{dx, dz};
      }
   }

   private static double[] rotateYaw(double lx, double lz, double yawRad) {
      double cs = Math.cos(yawRad);
      double sn = Math.sin(yawRad);
      return new double[]{cs * lx - sn * lz, sn * lx + cs * lz};
   }

   private static double[] probeSafePos(double x, double z, double refY, MirrorMasqueradeRules.World world, MirrorMasqueradeRules.Params p) {
      if (!world.loaded(x, z)) {
         return null;
      } else {
         Double floorY = world.floor(x, z, refY + p.maxStepUp());
         if (floorY == null) {
            return null;
         } else if (refY - floorY > p.maxDrop() || floorY - refY > p.maxStepUp()) {
            return null;
         } else if (world.wet(x, floorY, z)) {
            return null;
         } else {
            return !world.free(x, floorY, z) ? null : new double[]{x, floorY, z};
         }
      }
   }

   public static MirrorMasqueradeRules.CastState createCast(MirrorMasqueradeRules.Body caster, double yawRad, int startTick, MirrorMasqueradeRules.World world) {
      return createCast(caster, yawRad, startTick, world, MirrorMasqueradeRules.Params.DEFAULT);
   }

   public static MirrorMasqueradeRules.CastState createCast(
      MirrorMasqueradeRules.Body caster, double yawRad, int startTick, MirrorMasqueradeRules.World world, MirrorMasqueradeRules.Params p
   ) {
      MirrorMasqueradeRules.Timeline tl = timeline(startTick, p);
      List<MirrorMasqueradeRules.CopyState> copies = new ArrayList<>(p.copyCount());

      for (int i = 0; i < p.copyCount(); i++) {
         double ang = COPY_ANGLES[i % COPY_ANGLES.length];
         double[] d0 = rotateYaw(Math.sin(ang) * p.portalRadius(), Math.cos(ang) * p.portalRadius(), yawRad);
         double[] placed = null;

         for (double frac : SPAWN_FRACS) {
            placed = probeSafePos(caster.pos()[0] + d0[0] * frac, caster.pos()[2] + d0[1] * frac, caster.pos()[1], world, p);
            if (placed != null) {
               break;
            }
         }

         if (placed == null) {
            placed = new double[]{caster.pos()[0], caster.pos()[1], caster.pos()[2]};
         }

         int[] sign = MIRROR_SIGNS[i % MIRROR_SIGNS.length];
         copies.add(new MirrorMasqueradeRules.CopyState(caster.id() + "_mirror_" + i, i, placed, yawRad, new int[]{sign[0], sign[1]}));
      }

      return new MirrorMasqueradeRules.CastState(caster.id(), caster.team(), tl, new double[]{caster.pos()[0], caster.pos()[1], caster.pos()[2]}, copies);
   }

   private static double[] moveCopySafe(
      MirrorMasqueradeRules.CopyState copy,
      double targetX,
      double targetZ,
      double[] casterPos,
      MirrorMasqueradeRules.World world,
      MirrorMasqueradeRules.Params p
   ) {
      double[] clamped = clampOffset(targetX - casterPos[0], targetZ - casterPos[2], p.maxRadius());
      double goalX = casterPos[0] + clamped[0];
      double goalZ = casterPos[2] + clamped[1];
      double[] cur = copy.pos;
      double totalDx = goalX - cur[0];
      double totalDz = goalZ - cur[2];
      double dist = Math.hypot(totalDx, totalDz);
      if (dist < 1.0E-6) {
         return cur;
      } else {
         int steps = Math.max(1, (int)Math.ceil(dist / p.subStep()));

         for (int s = 1; s <= steps; s++) {
            double nx = cur[0] + totalDx / steps;
            double nz = cur[2] + totalDz / steps;
            double[] next = probeSafePos(nx, nz, cur[1], world, p);
            if (next == null) {
               double[] sx = probeSafePos(nx, cur[2], cur[1], world, p);
               if (sx != null) {
                  cur = sx;
               } else {
                  double[] sz = probeSafePos(cur[0], nz, cur[1], world, p);
                  if (sz == null) {
                     break;
                  }

                  cur = sz;
               }
            } else {
               cur = next;
            }
         }

         double leashDist = Math.hypot(cur[0] - casterPos[0], cur[2] - casterPos[2]);
         if (leashDist > p.maxRadius() + 1.0E-6) {
            double[] lc = clampOffset(cur[0] - casterPos[0], cur[2] - casterPos[2], p.maxRadius());
            double[] pulled = probeSafePos(casterPos[0] + lc[0], casterPos[2] + lc[1], casterPos[1], world, p);
            cur = pulled != null ? pulled : new double[]{casterPos[0], casterPos[1], casterPos[2]};
         }

         return cur;
      }
   }

   public static MirrorMasqueradeRules.StepResult stepCast(
      MirrorMasqueradeRules.CastState state, double[] casterPos, double casterYawRad, int tick, MirrorMasqueradeRules.World world
   ) {
      return stepCast(state, casterPos, casterYawRad, tick, world, MirrorMasqueradeRules.Params.DEFAULT);
   }

   public static MirrorMasqueradeRules.StepResult stepCast(
      MirrorMasqueradeRules.CastState state,
      double[] casterPos,
      double casterYawRad,
      int tick,
      MirrorMasqueradeRules.World world,
      MirrorMasqueradeRules.Params p
   ) {
      List<MirrorMasqueradeRules.ShatterEvent> events = new ArrayList<>();
      if (state != null && state.active) {
         if (tick >= state.tl.copiesEnd()) {
            for (MirrorMasqueradeRules.CopyState c : state.copies) {
               if (c.alive) {
                  c.alive = false;
                  c.shatteredAt = tick;
                  events.add(new MirrorMasqueradeRules.ShatterEvent("expired", c.id, new double[]{c.pos[0], c.pos[1], c.pos[2]}));
               }
            }

            state.active = false;
            return new MirrorMasqueradeRules.StepResult(events);
         } else {
            double dx = casterPos[0] - state.lastCasterPos[0];
            double dz = casterPos[2] - state.lastCasterPos[2];
            state.lastCasterPos = new double[]{casterPos[0], casterPos[1], casterPos[2]};
            if (tick < state.tl.copiesStart()) {
               return new MirrorMasqueradeRules.StepResult(events);
            } else {
               double cs = Math.cos(-casterYawRad);
               double sn = Math.sin(-casterYawRad);
               double localX = cs * dx - sn * dz;
               double localZ = sn * dx + cs * dz;

               for (MirrorMasqueradeRules.CopyState cx : state.copies) {
                  if (cx.alive) {
                     double[] wd = rotateYaw(localX * cx.mirrorSign[0], localZ * cx.mirrorSign[1], casterYawRad);
                     cx.pos = moveCopySafe(cx, cx.pos[0] + wd[0], cx.pos[2] + wd[1], casterPos, world, p);
                     cx.yaw = casterYawRad;
                  }
               }

               return new MirrorMasqueradeRules.StepResult(events);
            }
         }
      } else {
         return new MirrorMasqueradeRules.StepResult(events);
      }
   }

   public static MirrorMasqueradeRules.HitResult hitCopy(MirrorMasqueradeRules.CastState state, String copyId, int tick) {
      if (state != null && state.active) {
         MirrorMasqueradeRules.CopyState target = null;

         for (MirrorMasqueradeRules.CopyState c : state.copies) {
            if (c.id.equals(copyId)) {
               target = c;
               break;
            }
         }

         if (target != null && target.alive) {
            target.alive = false;
            target.shatteredAt = tick;
            boolean anyLeft = false;

            for (MirrorMasqueradeRules.CopyState cx : state.copies) {
               if (cx.alive) {
                  anyLeft = true;
                  break;
               }
            }

            if (!anyLeft && tick >= state.tl.untargetableEnd()) {
               state.active = false;
            }

            return new MirrorMasqueradeRules.HitResult(true, target.id, new double[]{target.pos[0], target.pos[1], target.pos[2]}, 0.0F, 0.0F);
         } else {
            return MirrorMasqueradeRules.HitResult.MISS;
         }
      } else {
         return MirrorMasqueradeRules.HitResult.MISS;
      }
   }

   public static MirrorMasqueradeRules.TargetPick chooseNpcTarget(
      MirrorMasqueradeRules.CastState state, MirrorMasqueradeRules.Body caster, int tick, double roll
   ) {
      if (caster != null && caster.alive()) {
         List<MirrorMasqueradeRules.TargetPick> pool = new ArrayList<>();
         if (!isCasterUntargetable(state, tick)) {
            pool.add(new MirrorMasqueradeRules.TargetPick(MirrorMasqueradeRules.TargetKind.CASTER, caster.id(), caster.pos()));
         }

         if (state != null && state.active && tick >= state.tl.copiesStart()) {
            for (MirrorMasqueradeRules.CopyState c : state.copies) {
               if (c.alive) {
                  pool.add(new MirrorMasqueradeRules.TargetPick(MirrorMasqueradeRules.TargetKind.COPY, c.id, c.pos));
               }
            }
         }

         if (pool.isEmpty()) {
            return null;
         } else {
            double u = Math.max(0.0, Math.min(0.999999999, roll));
            return pool.get((int)Math.floor(u * pool.size()));
         }
      } else {
         return null;
      }
   }

   public static Object warning() {
      return null;
   }

   public static double glassOutlineAlpha(double[] viewerPos, double[] copyPos, double closeRange) {
      double d = Math.hypot(viewerPos[0] - copyPos[0], viewerPos[2] - copyPos[2]);
      return d >= closeRange ? 0.0 : Math.max(0.0, Math.min(1.0, 1.0 - d / closeRange));
   }

   public static double glassOutlineAlpha(double[] viewerPos, double[] copyPos) {
      return glassOutlineAlpha(viewerPos, copyPos, 5.0);
   }

   private static double sstep(double a, double b, double x) {
      double t = Math.max(0.0, Math.min(1.0, (x - a) / (b - a)));
      return t * t * (3.0 - 2.0 * t);
   }

   public static double[] portalPosAt(int k) {
      double ang = COPY_ANGLES[k];
      double r = PORTAL_RADII[k];
      return new double[]{Math.sin(ang) * r, 0.0, Math.cos(ang) * r};
   }

   public static double[] portalNormalAt(int k) {
      double rad = PORTAL_YAWS[k] * Math.PI / 180.0;
      return new double[]{-Math.sin(rad), 0.0, -Math.cos(rad)};
   }

   public static double[] copyOffsetAt(int k, double castTick) {
      int dead = k == 1 ? 72 : 138;
      if (!(castTick < 18.0) && !(castTick > dead + 7)) {
         double t = Math.min(castTick, (double)dead);
         double[] pp = portalPosAt(k);
         double[] pn = portalNormalAt(k);
         if (t <= 23.0) {
            double u = sstep(18.0, 22.5, t);
            double dist = -0.42 + 1.3 * u;
            return new double[]{pp[0] + pn[0] * dist, 0.0, pp[2] + pn[2] * dist};
         } else {
            double emergedX = pp[0] + pn[0] * 0.88;
            double emergedZ = pp[2] + pn[2] * 0.88;
            double walkAge = t - 23.0;
            double blend = sstep(0.0, 14.0, walkAge);
            double[] fanX = new double[]{0.45, -0.58, 0.3};
            double[] fanZ = new double[]{-0.65, -0.4, -0.15};
            double[] latAmp = new double[]{0.48, -0.48, 0.35};
            double[] fwdAmp = new double[]{0.3, 0.28, -0.22};
            double wx = emergedX + (fanX[k] + latAmp[k] * Math.sin(walkAge * 0.068 + k * 1.15)) * blend;
            double wz = emergedZ + (fanZ[k] + fwdAmp[k] * Math.sin(walkAge * 0.052 + k * 0.85)) * blend;
            double[] xz = clampOffset(wx, wz, 3.92);
            return new double[]{xz[0], 0.0, xz[1]};
         }
      } else {
         return null;
      }
   }

   public record Body(String id, double[] pos, String team, boolean alive) {
      public Body(String id, double[] pos) {
         this(id, pos, null, true);
      }

      public Body(String id, double[] pos, String team) {
         this(id, pos, team, true);
      }
   }

   public static final class CastState {
      public final String casterId;
      public final String team;
      public final MirrorMasqueradeRules.Timeline tl;
      public boolean active;
      public double[] lastCasterPos;
      public final List<MirrorMasqueradeRules.CopyState> copies;

      public CastState(String casterId, String team, MirrorMasqueradeRules.Timeline tl, double[] lastCasterPos, List<MirrorMasqueradeRules.CopyState> copies) {
         this.casterId = casterId;
         this.team = team;
         this.tl = tl;
         this.active = true;
         this.lastCasterPos = lastCasterPos;
         this.copies = copies;
      }
   }

   public static final class CopyState {
      public final String id;
      public final int index;
      public boolean alive;
      public double[] pos;
      public double yaw;
      public final int[] mirrorSign;
      public Integer shatteredAt;

      public CopyState(String id, int index, double[] pos, double yaw, int[] mirrorSign) {
         this.id = id;
         this.index = index;
         this.alive = true;
         this.pos = pos;
         this.yaw = yaw;
         this.mirrorSign = mirrorSign;
         this.shatteredAt = null;
      }
   }

   public record HitResult(boolean shattered, String copyId, double[] pos, float damageToCaster, float reflectedDamage) {
      public static final MirrorMasqueradeRules.HitResult MISS = new MirrorMasqueradeRules.HitResult(false, null, null, 0.0F, 0.0F);
   }

   public record Params(
      int emerge,
      int flash,
      int untargetableTicks,
      int copiesStart,
      int paneBurst,
      int duration,
      int copyCount,
      double maxRadius,
      double portalRadius,
      double subStep,
      double maxStepUp,
      double maxDrop
   ) {
      public static final MirrorMasqueradeRules.Params DEFAULT = new MirrorMasqueradeRules.Params(12, 16, 10, 18, 23, 120, 3, 4.0, 2.45, 0.35, 1.05, 2.0);
      public static final Codec<MirrorMasqueradeRules.Params> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.INT.fieldOf("emerge").forGetter(MirrorMasqueradeRules.Params::emerge),
               Codec.INT.fieldOf("flash").forGetter(MirrorMasqueradeRules.Params::flash),
               Codec.INT.fieldOf("untargetableTicks").forGetter(MirrorMasqueradeRules.Params::untargetableTicks),
               Codec.INT.fieldOf("copiesStart").forGetter(MirrorMasqueradeRules.Params::copiesStart),
               Codec.INT.fieldOf("paneBurst").forGetter(MirrorMasqueradeRules.Params::paneBurst),
               Codec.INT.fieldOf("duration").forGetter(MirrorMasqueradeRules.Params::duration),
               Codec.INT.fieldOf("copyCount").forGetter(MirrorMasqueradeRules.Params::copyCount),
               Codec.DOUBLE.fieldOf("maxRadius").forGetter(MirrorMasqueradeRules.Params::maxRadius),
               Codec.DOUBLE.fieldOf("portalRadius").forGetter(MirrorMasqueradeRules.Params::portalRadius),
               Codec.DOUBLE.fieldOf("subStep").forGetter(MirrorMasqueradeRules.Params::subStep),
               Codec.DOUBLE.fieldOf("maxStepUp").forGetter(MirrorMasqueradeRules.Params::maxStepUp),
               Codec.DOUBLE.fieldOf("maxDrop").forGetter(MirrorMasqueradeRules.Params::maxDrop)
            )
            .apply(i, MirrorMasqueradeRules.Params::new)
      );
   }

   public record ShatterEvent(String reason, String copyId, double[] pos) {
   }

   public record StepResult(List<MirrorMasqueradeRules.ShatterEvent> events) {
   }

   public static enum TargetKind {
      CASTER,
      COPY;
   }

   public record TargetPick(MirrorMasqueradeRules.TargetKind kind, String id, double[] pos) {
   }

   public record Timeline(int start, int release, int flash, int untargetableEnd, int copiesStart, int copiesEnd) {
   }

   public interface World {
      boolean loaded(double var1, double var3);

      boolean free(double var1, double var3, double var5);

      Double floor(double var1, double var3, double var5);

      boolean wet(double var1, double var3, double var5);
   }
}
