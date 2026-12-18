package com.blockclover.magic;

import java.util.function.IntFunction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CloverMarsGeometry {
   private static final CloverMarsGeometry.Data D = CloverMarsKit.resource("mars_contacts", CloverMarsGeometry.Data.class);
   public static final double AIR_PULL_RADIUS = 0.85;
   public static final double HALO_PIVOT_Y = 1.35;
   public static final double HALO_PITCH_MIN = Math.toRadians(-35.0);
   public static final double HALO_PITCH_MAX = Math.toRadians(75.0);
   public static final double HALO_LIFT = 0.55;
   public static final double LANE_LINE = 16.0;
   public static final double LANE_SPACING = 0.35;
   public static final double AIR_TELL_DY = 0.65;
   private static final int[] FORM = new int[]{0, 2, 7, 9, 8, 3, 1, 5, 6, 4};
   private static final int FORM_GAP = 2;
   private static final int FORM_LEN = 9;
   private static final int FORM_LEAD = 4;
   private static final int STAGGER = 1;
   private static final int GRIND = 3;
   private static final double BITE = 0.18;
   private static final double TAU = Math.PI * 2;
   private static final double DEG = Math.PI / 180.0;
   private static final int DUST_PARTS = 9;
   private static final int DUST_LIFE = 24;
   private static final double DUST_DRAG = 0.12;
   private static final double DUST_FALL = 0.011;
   private static final double SETTLE_HEIGHT = 0.2;
   private static final double SETTLE_SLIDE = 0.7;

   private CloverMarsGeometry() {
   }

   public static void preload() {
   }

   public static Vec3 world(Vec3 origin, float yaw, Vec3 p) {
      double a = Math.toRadians(yaw);
      double c = Math.cos(a);
      double s = Math.sin(a);
      return origin.add(-p.x * c + p.z * s, p.y, -p.x * s - p.z * c);
   }

   public static Vec3 local(Vec3 origin, float yaw, Vec3 p) {
      Vec3 v = p.subtract(origin);
      double a = Math.toRadians(yaw);
      double c = Math.cos(a);
      double s = Math.sin(a);
      return new Vec3(-v.x * c - v.z * s, v.y, v.x * s - v.z * c);
   }

   private static Vec3 v(double[] row) {
      return new Vec3(row[0], row[1], row[2]);
   }

   private static double ramp(double x) {
      double u = Math.clamp(x, 0.0, 1.0);
      return u * u * (3.0 - 2.0 * u);
   }

   private static Vec3 unit(Vec3 v) {
      double l = v.length();
      return l > 1.0E-9 ? v.scale(1.0 / l) : new Vec3(0.0, 0.0, -1.0);
   }

   private static int formIndex(int i) {
      for (int k = 0; k < FORM.length; k++) {
         if (FORM[k] == i) {
            return k;
         }
      }

      return 0;
   }

   private static int orderIndex(int i) {
      for (int k = 0; k < D.order.length; k++) {
         if (D.order[k] == i) {
            return k;
         }
      }

      return 0;
   }

   public static Vec3 titanCenter(int step) {
      return v(D.titanHits[step]);
   }

   public static double titanRadius(int step) {
      return D.titanHits[step][3];
   }

   public static double stride() {
      return D.stride;
   }

   public static int puppetTarget(int i) {
      return D.targets[i];
   }

   public static int puppetHit(int i) {
      return CloverMarsKit.page("mars_talos_puppet_cluster").beat("impact") + D.lag[i];
   }

   public static Vec3 fallbackSpot(Vec3 aim, int i) {
      double[] p = D.spots[D.targets[i]];
      return aim.add(p[0], 0.0, p[1]);
   }

   public static double bladeRadius() {
      return D.bladeRadius;
   }

   public static double hitRadius() {
      return D.hitRadius;
   }

   public static int bladeCount() {
      return D.order.length;
   }

   public static Vec3 aimed3d(Vec3 origin, Vec3 point, double maxRange) {
      double dx = point.x - origin.x;
      double dy = point.y - origin.y;
      double dz = point.z - origin.z;
      double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
      double u = Math.min(1.0, maxRange / (d > 0.0 ? d : 1.0));
      return new Vec3(origin.x + dx * u, origin.y + dy * u, origin.z + dz * u);
   }

   public static Vec3 track(Vec3 origin, float yaw, Vec3 previous, Vec3 wanted, double range, double turn) {
      Vec3 was = local(origin, yaw, previous);
      Vec3 to = local(origin, yaw, wanted);
      double l0 = was.length();
      double l1 = to.length();
      double r = Math.min(range, l1);
      Vec3 u0 = l0 > 0.05 ? was.scale(1.0 / l0) : new Vec3(0.0, 0.0, -1.0);
      Vec3 u1 = l1 > 0.05 ? to.scale(1.0 / l1) : u0;
      double dot = Math.clamp(u0.dot(u1), -1.0, 1.0);
      double ang = Math.acos(dot);
      double limit = Math.toRadians(turn);
      Vec3 dir;
      if (ang <= limit || ang < 1.0E-7) {
         dir = u1;
      } else if (dot < -0.99999) {
         Vec3 ref = Math.abs(u0.y) < 0.9 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
         Vec3 p = u0.cross(ref);
         double pl = p.length();
         Vec3 perp = pl > 1.0E-9 ? p.scale(1.0 / pl) : new Vec3(1.0, 0.0, 0.0);
         dir = u0.scale(Math.cos(limit)).add(perp.scale(Math.sin(limit)));
      } else {
         double s = Math.sin(ang);
         double a = Math.sin(ang - limit) / s;
         double b = Math.sin(limit) / s;
         dir = u0.scale(a).add(u1.scale(b));
      }

      return world(origin, yaw, dir.scale(r));
   }

   @Nullable
   public static Vec3 bodyEntry(Vec3 from, Vec3 to, AABB body, double radius) {
      AABB box = body.inflate(radius);
      return box.contains(from) ? from : (Vec3)box.clip(from, to).orElse(null);
   }

   @Nullable
   public static Vec3 bladeEntry(Vec3 from, Vec3 to, AABB body) {
      return bodyEntry(from, to, body, D.bladeRadius);
   }

   public static double segDistSq(Vec3 p, Vec3 q, Vec3 pt) {
      double dx = q.x - p.x;
      double dy = q.y - p.y;
      double dz = q.z - p.z;
      double l2 = dx * dx + dy * dy + dz * dz;
      double t = l2 > 1.0E-9 ? Math.clamp(((pt.x - p.x) * dx + (pt.y - p.y) * dy + (pt.z - p.z) * dz) / l2, 0.0, 1.0) : 0.0;
      double rx = p.x + dx * t - pt.x;
      double ry = p.y + dy * t - pt.y;
      double rz = p.z + dz * t - pt.z;
      return rx * rx + ry * ry + rz * rz;
   }

   public static CloverMarsGeometry.AimFrame aimFrame(Vec3 c) {
      double rx = c.x;
      double ry = c.y - 1.0;
      double rz = c.z;
      double d3 = Math.sqrt(rx * rx + ry * ry + rz * rz);
      Vec3 h = d3 > 1.0E-6 ? new Vec3(rx / d3, ry / d3, rz / d3) : new Vec3(0.0, 0.0, -1.0);
      double hf = Math.hypot(h.x, h.z);
      Vec3 r = hf > 1.0E-4 ? new Vec3(-h.z / hf, 0.0, h.x / hf) : new Vec3(1.0, 0.0, 0.0);
      Vec3 u = new Vec3(r.y * h.z - r.z * h.y, r.z * h.x - r.x * h.z, r.x * h.y - r.y * h.x);
      double pitch = Math.asin(Math.clamp(h.y, -1.0, 1.0));
      return new CloverMarsGeometry.AimFrame(h, r, u, pitch, d3);
   }

   public static double aimPitch(Vec3 localFeet) {
      return aimFrame(localFeet.add(0.0, 1.0, 0.0)).pitch();
   }

   private static CloverMarsGeometry.BladeSetup harpeSetup(int bladeIdx, Vec3 feet) {
      Vec3 c = feet.add(0.0, 1.0, 0.0);
      CloverMarsGeometry.AimFrame frame = aimFrame(c);
      double[] slot = D.slots[bladeIdx];
      double[] offset = D.aim[bladeIdx];
      double ox = slot[0];
      double oz = -slot[2];
      double or = Math.hypot(ox, oz);
      Vec3 o0 = new Vec3(ox / or, 0.0, oz / or);
      double hp = Math.clamp(frame.pitch, HALO_PITCH_MIN, HALO_PITCH_MAX);
      Vec3 p;
      Vec3 o;
      if (Math.abs(hp) < 1.0E-7) {
         p = new Vec3(slot[0], slot[1], -slot[2]);
         o = o0;
      } else {
         double cp = Math.cos(hp);
         double sp = Math.sin(hp);
         double lift = 0.55 * Math.abs(sp);
         double qx = slot[0];
         double qy = slot[1] - 1.35;
         double qz = -slot[2];
         p = new Vec3(qx, 1.35 + lift + qy * cp - qz * sp, qy * sp + qz * cp);
         o = new Vec3(o0.x, -o0.z * sp, o0.z * cp);
      }

      Vec3 target = c.add(frame.r.scale(offset[0])).add(frame.u.scale(offset[1]));
      double f = Math.min(1.0, target.distanceTo(p) / 8.0);
      Vec3 dir = unit(target.subtract(p));
      Vec3 c1 = p.add(dir.scale(f));
      Vec3 c2 = p.add(frame.h.scale(3.0 * f)).add(o);
      CloverMarsKit.Page page = CloverMarsKit.page("mars_harpe");
      int launch = page.commit() + 1 * orderIndex(bladeIdx);
      int hit = launch + page.beat("impact") - page.commit();
      return new CloverMarsGeometry.BladeSetup(p, target, frame.h, o, c1, c2, launch, hit);
   }

   private static Vec3 hoverAt(int bladeIdx, double k, CloverMarsGeometry.BladeSetup b) {
      CloverMarsKit.Page page = CloverMarsKit.page("mars_harpe");
      int formTick = page.beat("glow") + 4 + 2 * formIndex(bladeIdx);
      double e = ramp((k - formTick) / 8.0) * ramp((b.launch - k) / 5.0);
      double br = 0.09 * e * Math.sin((Math.PI * 2) * k / 61.0 + 1.7 * bladeIdx);
      return new Vec3(b.p.x + b.o.x * br, b.p.y + 0.11 * e * Math.sin((Math.PI * 2) * k / (27.0 + 3.0 * (bladeIdx % 4)) + 2.4 * bladeIdx), b.p.z + b.o.z * br);
   }

   public static Vec3 harpe(int step, double age, Vec3 feet) {
      int i = D.order[step];
      CloverMarsGeometry.BladeSetup b = harpeSetup(i, feet);
      double u = Math.clamp((age - b.launch) / (b.hit - b.launch), 0.0, 1.0);
      return cubic(b.p, b.c1, b.c2, b.t, u);
   }

   public static Vec3 harpeBlade(int bladeIdx, double k, Vec3 feet) {
      CloverMarsGeometry.BladeSetup b = harpeSetup(bladeIdx, feet);
      if (k <= b.launch) {
         return hoverAt(bladeIdx, k, b);
      } else if (k >= b.hit) {
         double g = Math.min(3.0, k - b.hit) / 3.0;
         double s = 0.18 * g * (2.0 - g);
         Vec3 d = unit(b.t.subtract(b.c2));
         return new Vec3(b.t.x + d.x * s, b.t.y + d.y * s + 0.03 * Math.sin(Math.PI * g) * Math.sin(7.0 * k + bladeIdx), b.t.z + d.z * s);
      } else {
         double e = (k - b.launch) / (b.hit - b.launch);
         return cubic(b.p, b.c1, b.c2, b.t, e);
      }
   }

   public static Vec3 harpeHeading(int bladeIdx, double k, Vec3 feet) {
      CloverMarsGeometry.BladeSetup b = harpeSetup(bladeIdx, feet);
      if (k > b.launch) {
         double e = Math.min(1.0, (k - b.launch) / (b.hit - b.launch));
         double n = 1.0 - e;
         double w0 = n * n;
         double w1 = 2.0 * n * e;
         double w2 = e * e;
         return b.c1.subtract(b.p).scale(w0).add(b.c2.subtract(b.c1).scale(w1)).add(b.t.subtract(b.c2).scale(w2));
      } else {
         CloverMarsKit.Page page = CloverMarsKit.page("mars_harpe");
         int formTick = page.beat("glow") + 4 + 2 * formIndex(bladeIdx);
         Vec3 p = hoverAt(bladeIdx, k, b);
         Vec3 d = unit(b.t.subtract(p));
         double a = k - formTick;
         double q = (k + 5.0 * bladeIdx) % 16.0;
         double lock = ramp((b.launch - k) / 5.0);
         double yaw = lock
            * (Math.PI / 180.0)
            * (
               (bladeIdx % 2 != 0 ? 4.0 : -4.0) * Math.exp(-a / 5.0) * Math.cos(0.7 * a)
                  + 2.5 * Math.sin((Math.PI * 2) * k / (34.0 + 2.0 * bladeIdx) + 2.1 * bladeIdx)
                  + 2.0 * Math.exp(-q / 2.5) * Math.sin(1.3 * q)
            );
         double co = Math.cos(yaw);
         double si = Math.sin(yaw);
         return new Vec3(
            d.x * co + d.z * si, d.y + lock * (Math.PI / 180.0) * 1.8 * Math.sin((Math.PI * 2) * k / (29.0 + bladeIdx) + 0.9 * bladeIdx), d.z * co - d.x * si
         );
      }
   }

   @Nullable
   public static Vec3 harpeForming(double k, Vec3 feet) {
      CloverMarsKit.Page page = CloverMarsKit.page("mars_harpe");
      int glow = page.beat("glow");
      int n = (int)Math.floor((k - glow - 4.0) / 2.0);
      return n >= 0 && n < FORM.length && !(k > glow + 4 + 2 * n + 9) ? harpeBlade(FORM[n], k, feet) : null;
   }

   @Nullable
   public static Vec3 harpeOnBlade(double k, double r, int salt, Vec3 feet) {
      CloverMarsKit.Page page = CloverMarsKit.page("mars_harpe");
      int glow = page.beat("glow");
      int travel = page.commit();
      int q = (int)Math.floor(8.0 * k);
      int[] up = new int[D.slots.length];
      int upLen = 0;

      for (int i = 0; i < D.slots.length; i++) {
         int ft = glow + 4 + 2 * formIndex(i);
         int lt = travel + 1 * orderIndex(i);
         if (k >= ft + 4 && k <= lt) {
            up[upLen++] = i;
         }
      }

      if (upLen == 0) {
         return null;
      } else {
         int ix = up[(int)Math.floor(CloverMoveCore.hash01(q, salt, 1) * upLen)];
         CloverMarsGeometry.BladeSetup b = harpeSetup(ix, feet);
         Vec3 p = hoverAt(ix, k, b);
         Vec3 d = unit(b.t.subtract(p));
         double s = 2.3 * (CloverMoveCore.hash01(q, salt, 2) - 0.5);
         return new Vec3(
            p.x + d.x * s + r * (2.0 * CloverMoveCore.hash01(q, salt, 3) - 1.0),
            p.y + d.y * s + r * (2.0 * CloverMoveCore.hash01(q, salt, 4) - 1.0),
            p.z + d.z * s + r * (2.0 * CloverMoveCore.hash01(q, salt, 5) - 1.0)
         );
      }
   }

   @Nullable
   public static double[] harpeVolleyLaneStart(Vec3 feet) {
      Vec3 c = feet.add(0.0, 1.0, 0.0);
      if (Math.abs(c.y - 1.0) <= 0.65) {
         return null;
      } else {
         Vec3 origin = new Vec3(0.0, 1.35, 0.0);
         Vec3 d = c.subtract(origin);
         double dist = d.length();
         if (dist <= 2.6) {
            return null;
         } else {
            Vec3 u = d.scale(1.0 / dist);
            Vec3 start = origin.add(u.scale(Math.min(2.0, dist * 0.25)));
            Vec3 stop = c.subtract(u.scale(Math.min(D.hitRadius * 0.88, dist * 0.35)));
            return stop.distanceTo(start) <= 0.4 ? null : new double[]{start.x, start.y, start.z};
         }
      }
   }

   public static CloverMoveMotion.Span harpeVolleyLaneSpan(Vec3 feet) {
      Vec3 c = feet.add(0.0, 1.0, 0.0);
      if (Math.abs(c.y - 1.0) <= 0.65) {
         return new CloverMoveMotion.Span(new double[]{0.0, 0.0, 0.0}, new double[]{0.0, 0.0, -16.0}, 0.0);
      } else {
         Vec3 origin = new Vec3(0.0, 1.35, 0.0);
         Vec3 d = c.subtract(origin);
         double dist = d.length();
         if (dist <= 2.6) {
            return new CloverMoveMotion.Span(new double[]{0.0, 0.0, 0.0}, new double[]{0.0, 0.0, -16.0}, 0.0);
         } else {
            Vec3 u = d.scale(1.0 / dist);
            Vec3 start = origin.add(u.scale(Math.min(2.0, dist * 0.25)));
            Vec3 stop = c.subtract(u.scale(Math.min(D.hitRadius * 0.88, dist * 0.35)));
            Vec3 span = stop.subtract(start);
            double len = span.length();
            if (len <= 0.4) {
               return new CloverMoveMotion.Span(new double[]{0.0, 0.0, 0.0}, new double[]{0.0, 0.0, -16.0}, 0.0);
            } else {
               double shown = Math.min(16.0, len);
               Vec3 dir = span.scale(1.0 / len);
               return new CloverMoveMotion.Span(new double[]{0.0, 0.0, 0.0}, new double[]{dir.x * shown, dir.y * shown, dir.z * shown}, shown / 16.0);
            }
         }
      }
   }

   public static CloverMarsGeometry.HarpePitch harpePosePitch(double pitchRad, double tick) {
      double p = Math.clamp(Double.isFinite(pitchRad) ? pitchRad : 0.0, -1.4835298641951802, 1.4835298641951802);
      if (Math.abs(p) < 1.0E-4) {
         return new CloverMarsGeometry.HarpePitch(0.0, 0.0, 0.0, 0.0, 0.0);
      } else {
         CloverMarsKit.Page page = CloverMarsKit.page("mars_harpe");
         int glow = page.beat("glow");
         int release = page.beat("release");
         int travel = page.commit();
         int dissipate = page.beat("dissipate");
         int end = page.beat("end");
         double fadeOut = 1.0 - ramp((tick - dissipate) / Math.max(1, end - dissipate));
         double armFade = 1.0 - ramp((tick - (dissipate - 6)) / Math.max(1, end - (dissipate - 6)));
         double build = ramp((tick - glow) / Math.max(1, release - glow));
         double a = p * build * fadeOut;
         double spine = Math.clamp(a * 0.3, -Math.PI / 10, 0.3839724354387525);
         double wantArm = Math.clamp(p * build * armFade - spine, -0.9075712110370514, 0.9599310885968813);
         double windPeak = ramp((tick - (release - 2)) / 4.0) * (1.0 - ramp((tick - (travel - 1)) / 3.0));
         double rightArm = wantArm > 0.0 ? wantArm * (1.0 - 0.65 * windPeak) : wantArm;
         double leftShare = 1.0 - 0.55 * ramp((tick - release) / 6.0);
         double leftArm = Math.clamp(wantArm * leftShare, -0.7330382858376184, Math.PI / 4);
         double head = Math.clamp(p, -0.9599310885968813, 1.2217304763960306) * ramp(tick / 6.0) * fadeOut - spine;
         double book = Math.clamp(p, -1.1344640137963142, 1.2217304763960306) * 0.72 * ramp(tick / 8.0) * fadeOut;
         return new CloverMarsGeometry.HarpePitch(spine, rightArm, leftArm, head, book);
      }
   }

   public static double harpeFirstPersonBookPitch(double pitchRad, double tick) {
      double p = Math.clamp(Double.isFinite(pitchRad) ? pitchRad : 0.0, -Math.PI * 4.0 / 9.0, Math.PI * 4.0 / 9.0);
      if (Math.abs(p) < 1.0E-4) {
         return 0.0;
      } else {
         CloverMarsKit.Page page = CloverMarsKit.page("mars_harpe");
         int dissipate = page.beat("dissipate");
         int end = page.beat("end");
         double fadeOut = 1.0 - ramp((tick - dissipate) / Math.max(1, end - dissipate));
         return p * ramp(tick / 8.0) * fadeOut;
      }
   }

   private static Vec3 harpeLane(CloverMarsGeometry.BladeSetup b) {
      return unit(new Vec3(b.t.x - b.c2.x, 0.2 * (b.t.y - b.c2.y), b.t.z - b.c2.z));
   }

   private static Vec3 dustLateral(Vec3 d) {
      double h = Math.hypot(d.x, d.z);
      return h > 1.0E-4 ? new Vec3(-d.z / h, 0.0, d.x / h) : new Vec3(1.0, 0.0, 0.0);
   }

   private static CloverMarsGeometry.DustPart dustPart(int bladeIdx, int j, Vec3 d) {
      double u = 4 * j % 9 / 8.0;
      double big = bladeIdx == D.order[D.order.length - 1] ? 1.3 : 1.0;
      double f = big * (0.08 + 0.5 * Math.pow(u, 1.6));
      double w = big * 0.04 + 0.3 * f;
      double a = 2.4 * j + 1.9 * bladeIdx;
      Vec3 s = dustLateral(d);
      double x = w * Math.cos(a);
      double y = w * Math.sin(a) + 0.04;
      return new CloverMarsGeometry.DustPart(u, d.x * f + s.x * x, d.y * f + y, d.z * f + s.z * x);
   }

   private static Vec3 dustCurl(int bladeIdx, int j, double age, Vec3 d, double u) {
      Vec3 s = dustLateral(d);
      double c = (0.1 + 0.25 * u) * ramp(age / 12.0) * Math.sin((Math.PI * 2) * age / (19.0 + 2.0 * j) + 1.9 * bladeIdx + 1.3 * j);
      return new Vec3(s.x * c, 0.0, s.z * c);
   }

   public static Vec3 harpeShed(int bladeIdx, int partIdx, double k, Vec3 feet) {
      CloverMarsGeometry.BladeSetup b = harpeSetup(bladeIdx, feet);
      double a = k - b.hit - 3.0;
      Vec3 d = harpeLane(b);
      CloverMarsGeometry.DustPart dp = dustPart(bladeIdx, partIdx, d);
      Vec3 c = a > 0.0 ? dustCurl(bladeIdx, partIdx, a, d, dp.u) : Vec3.ZERO;
      double s = a > 0.0 ? 0.0 : a;
      return new Vec3(b.t.x + dp.vx * s + c.x, b.t.y + dp.vy * s + c.y, b.t.z + dp.vz * s + c.z);
   }

   @Nullable
   public static Vec3 harpeGlitter(double k, IntFunction<Vec3> aimByBlade, CloverMarsGeometry.FloorSampler floorAt) {
      CloverMarsKit.Page page = CloverMarsKit.page("mars_harpe");
      int impact = page.beat("impact");
      int endBlade = D.order[D.order.length - 1];
      int q = (int)Math.floor(8.0 * k);
      int[] up = new int[D.order.length + 2];
      int upLen = 0;
      boolean hasEnd = false;

      for (int n = 0; n < D.order.length; n++) {
         double a = k - impact - n - 3.0;
         if (a >= 0.0 && a <= 20.0) {
            int bi = D.order[n];
            up[upLen++] = bi;
            if (bi == endBlade) {
               hasEnd = true;
            }
         }
      }

      if (upLen == 0) {
         return null;
      } else {
         if (hasEnd) {
            up[upLen++] = endBlade;
            up[upLen++] = endBlade;
         }

         int i = up[(int)Math.floor(CloverMoveCore.hash01(q, 9, 1) * upLen)];
         int j = (int)Math.floor(9.0 * CloverMoveCore.hash01(q, 9, 5));
         CloverMarsGeometry.BladeSetup b = harpeSetup(i, aimByBlade.apply(i));
         double a = k - b.hit - 3.0;
         Vec3 d = harpeLane(b);
         CloverMarsGeometry.DustPart dp = dustPart(i, j, d);
         Vec3 c = dustCurl(i, j, a, d, dp.u);
         double px = b.t.x;
         double py = b.t.y;
         double pz = b.t.z;
         double vx = dp.vx;
         double vy = dp.vy;
         double vz = dp.vz;
         int steps = (int)Math.floor(a);

         for (int nx = 0; nx < steps; nx++) {
            double prevY = py;
            vy -= 0.011;
            px += vx;
            py += vy;
            pz += vz;
            double gy = floorAt.groundY(px, pz, prevY);
            if (Double.isFinite(gy) && py < gy + 0.2) {
               py = gy + 0.2;
               vy = 0.0;
               vx *= 0.7;
               vz *= 0.7;
            }

            vx *= 0.88;
            vy *= 0.88;
            vz *= 0.88;
         }

         double r = 0.3 + 0.03 * Math.min(a, 10.0);
         double ox = px + c.x + r * (2.0 * CloverMoveCore.hash01(q, 9, 2) - 1.0);
         double oy = py + r * (2.0 * CloverMoveCore.hash01(q, 9, 3) - 1.0);
         double oz = pz + c.z + r * (2.0 * CloverMoveCore.hash01(q, 9, 4) - 1.0);
         double gy = floorAt.groundY(ox, oz, py);
         if (Double.isFinite(gy) && oy < gy + 0.2) {
            oy = gy + 0.2;
         }

         return new Vec3(ox, oy, oz);
      }
   }

   private static Vec3 cubic(Vec3 a, Vec3 b, Vec3 c, Vec3 d, double t) {
      double n = 1.0 - t;
      return a.scale(n * n * n).add(b.scale(3.0 * n * n * t)).add(c.scale(3.0 * n * t * t)).add(d.scale(t * t * t));
   }

   private static Vec3 route(Vec3 start, Vec3 stop, Vec3 dir, double handle, double u) {
      return cubic(start, start.add(0.0, 0.0, -handle), stop.subtract(dir.scale(handle)), stop, u);
   }

   public static CloverMarsGeometry.Puppet puppet(int i, Vec3 feet) {
      double[] slot = D.puppetSlots[i];
      Vec3 start = new Vec3(slot[0], 0.0, slot[1]);
      double dx = feet.x - start.x;
      double dz = feet.z - start.z;
      double len = Math.hypot(dx, dz);
      double a = Math.toRadians(D.side[i]);
      Vec3 dir = len > 1.0E-6
         ? new Vec3((dx * Math.cos(a) + dz * Math.sin(a)) / len, 0.0, (dz * Math.cos(a) - dx * Math.sin(a)) / len)
         : new Vec3(0.0, 0.0, -1.0);
      double[] h = CloverMarsKit.page("mars_talos_puppet_cluster").fists()[i];
      Vec3 hand = new Vec3(-dir.z * h[0] - dir.x * h[2], h[1], dir.x * h[0] - dir.z * h[2]);
      double near = 0.3 / Math.max(Math.abs(dir.x), Math.abs(dir.z)) + 0.035;
      Vec3 stop = feet.subtract(dir.scale(near)).subtract(hand).multiply(1.0, 0.0, 1.0);
      double handle = 0.36 * stop.distanceTo(start);
      double duration = puppetHit(i) - D.windup[i] / 3.0 - CloverMarsKit.page("mars_talos_puppet_cluster").commit() - D.runLag[i];
      double[] arc = new double[97];
      Vec3 prev = start;

      for (int j = 1; j <= 96; j++) {
         Vec3 p = route(start, stop, dir, handle, j / 96.0);
         arc[j] = arc[j - 1] + p.distanceTo(prev);
         prev = p;
      }

      double length = arc[96];
      double budget = 0.17608453125000004 * (duration - 1.5);
      double scale = length > 0.0 ? Math.min(1.0, budget / length) : 1.0;

      for (int j = 1; j <= 96; j++) {
         arc[j] = length > 0.0 ? arc[j] / length : 0.0;
      }

      stop = start.lerp(stop, scale);
      return new CloverMarsGeometry.Puppet(i, start, stop, dir, stop.add(hand), handle * scale, duration, arc);
   }

   public static Vec3 swordShift(Vec3 localAim) {
      double far = Math.max(0.0, D.swordReach - Math.hypot(localAim.x, localAim.z));
      Vec3 edge = new Vec3(D.axis[0], 0.0, D.axis[2]).normalize();
      return new Vec3(localAim.x + far * edge.x, localAim.y > D.swordDrop ? localAim.y : 0.0, localAim.z + D.swordReach + far * edge.z);
   }

   public static boolean swordHits(int step, Vec3 origin, float yaw, Vec3 localAim, AABB target) {
      Vec3 shift = swordShift(localAim);
      Vec3 center = local(origin, yaw, target.getCenter());
      double margin = 0.14;
      double hx = target.getXsize() * 0.5 + margin;
      double hy = target.getYsize() * 0.5 + margin;
      double hz = target.getZsize() * 0.5 + margin;
      double angle = Math.abs(hx - hz) < 1.0E-6 ? 0.0 : Math.toRadians(yaw);
      double cos = Math.cos(angle);
      double sin = Math.sin(angle);

      for (double[] frame : D.samples[step]) {
         double localX = frame[0] + shift.x * frame[9] - center.x;
         double localZ = frame[2] + shift.z * frame[9] - center.z;
         double x = localX * cos - localZ * sin;
         double y = frame[1] + shift.y * frame[10] - center.y;
         double z = localX * sin + localZ * cos;
         double bladeX = frame[3] * cos - frame[5] * sin;
         double bladeZ = frame[3] * sin + frame[5] * cos;
         double spineX = frame[6] * cos - frame[8] * sin;
         double spineZ = frame[6] * sin + frame[8] * cos;
         double mid = -(x * bladeX + y * frame[4] + z * bladeZ);
         double half = Math.abs(bladeX) * hx + Math.abs(frame[4]) * hy + Math.abs(bladeZ) * hz + 1.0E-5;
         int lo = 0;
         int hi = D.cells.length;

         while (lo < hi) {
            int j = lo + hi >>> 1;
            if (D.cells[j][0] < mid - half) {
               lo = j + 1;
            } else {
               hi = j;
            }
         }

         for (int j = lo; j < D.cells.length && D.cells[j][0] <= mid + half; j++) {
            double[] cell = D.cells[j];
            double along = cell[0];
            double across = cell[1];
            if (Math.abs(y + frame[4] * along + frame[7] * across) <= hy
               && Math.abs(x + bladeX * along + spineX * across) <= hx
               && Math.abs(z + bladeZ * along + spineZ * across) <= hz) {
               return true;
            }
         }
      }

      return false;
   }

   public record AimFrame(Vec3 h, Vec3 r, Vec3 u, double pitch, double dist) {
   }

   private record BladeSetup(Vec3 p, Vec3 t, Vec3 h, Vec3 o, Vec3 c1, Vec3 c2, int launch, int hit) {
   }

   private record Data(
      double[][] slots,
      int[] order,
      double[][] aim,
      double bladeRadius,
      double hitRadius,
      double[][] puppetSlots,
      double[][] spots,
      int[] targets,
      double[] side,
      int[] lag,
      int[] runLag,
      int[] windup,
      double[][] titanHits,
      double stride,
      double swordReach,
      double swordDrop,
      double[] axis,
      double[][] cells,
      double[][][] samples
   ) {
   }

   private record DustPart(double u, double vx, double vy, double vz) {
   }

   @FunctionalInterface
   public interface FloorSampler {
      double groundY(double var1, double var3, double var5);
   }

   public record HarpePitch(double spine, double rightArm, double leftArm, double head, double book) {
   }

   public record Puppet(int index, Vec3 start, Vec3 stop, Vec3 direction, Vec3 fist, double handle, double duration, double[] arc) {
      private double parameter(double age) {
         double t = Math.clamp(age - CloverMarsKit.page("mars_talos_puppet_cluster").commit() - CloverMarsGeometry.D.runLag[this.index], 0.0, this.duration);
         double u = t <= 1.5
            ? 0.5 * t * t / (1.5 * (this.duration - 1.5))
            : (
               t >= this.duration - 1.5
                  ? 1.0 - 0.5 * (this.duration - t) * (this.duration - t) / (1.5 * (this.duration - 1.5))
                  : (t - 0.75) / (this.duration - 1.5)
            );
         int n = 1;

         while (n < 96 && this.arc[n] < u) {
            n++;
         }

         return (n - 1 + (u - this.arc[n - 1]) / Math.max(1.0E-9, this.arc[n] - this.arc[n - 1])) / 96.0;
      }

      public Vec3 position(double age) {
         return CloverMarsGeometry.route(this.start, this.stop, this.direction, this.handle, this.parameter(age));
      }

      public Vec3 facing(double age) {
         double u = this.parameter(age);
         double n = 1.0 - u;
         return u >= 1.0
            ? this.direction
            : new Vec3(
               2.0 * u * n * (this.stop.x - this.direction.x * this.handle - this.start.x) + u * u * this.direction.x * this.handle,
               0.0,
               -n * n * this.handle
                  + 2.0 * u * n * (this.stop.z - this.direction.z * this.handle - this.start.z + this.handle)
                  + u * u * this.direction.z * this.handle
            );
      }
   }
}
