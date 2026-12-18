package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.IdentityHashMap;
import org.jspecify.annotations.Nullable;

public final class MimosaFlowerfieldVisualMotion implements CloverMoveMotion {
   private static final double TAU = Math.PI * 2;
   private static final double STEP = 1.0;
   private static final double GROW = 3.0;
   private static final double WILT = 6.0;
   private static final double OPEN_LIP = 1.0;
   public static final double FADE = 6.0;
   private static final double JITTER = 0.25;
   private static final int POOL = 4;
   private static final int SITE = 7;
   private static final double[][] DEMO_STEERS = new double[][]{{0.0, -2.6, 0.42}, {12.0, 2.9, 0.74}, {27.0, 0.0, 1.0}};
   private static final double DEMO_NEAR = 1.8;
   private static final ThreadLocal<MimosaFlowerfieldVisualMotion.Scratch> LOCAL = ThreadLocal.withInitial(MimosaFlowerfieldVisualMotion.Scratch::new);

   private static MimosaFlowerfieldVisualMotion.SiteParams siteParams(MimosaFlowerfieldVisualMotion.Scratch sc, CloverMoveMotion.Context c) {
      Object key = c.params().json();
      if (key != sc.lastSiteKey) {
         MimosaFlowerfieldVisualMotion.SiteParams sp = sc.siteParams.get(key);
         if (sp == null) {
            sc.siteParams.put(key, sp = MimosaFlowerfieldVisualMotion.SiteParams.of(c));
         }

         sc.lastSite = sp;
         sc.lastSiteKey = key;
      }

      return sc.lastSite;
   }

   private static MimosaFlowerfieldVisualMotion.Scratch scratch(CloverMoveMotion.Context c) {
      if (c.env() instanceof MimosaFlowerfieldVisualMotion.Stage stage) {
         MimosaFlowerfieldVisualMotion.Scratch s = stage.fieldScratch();
         if (s != null) {
            return s;
         }
      }

      return LOCAL.get();
   }

   private static double number(CloverMoveMotion.Context c, String key) {
      return c.params().num(key, 0.0);
   }

   private static double sat(double v) {
      return StrictMath.min(1.0, StrictMath.max(0.0, v));
   }

   private static double smooth(double v) {
      double t = sat(v);
      return t * t * (3.0 - 2.0 * t);
   }

   private static double frac(double v) {
      return v - StrictMath.floor(v);
   }

   private static double ageAt(double local, CloverMoveMotion.Context c) {
      double age = c.start() + local - c.beat("release");
      double tick = StrictMath.round(age);
      return StrictMath.abs(age - tick) < 1.0E-6 ? tick : age;
   }

   private static double demoArrive(double dist, double maxSpeed, double accel) {
      for (int n = 0; n * accel < maxSpeed; n++) {
         double v = dist / (n + 1) + accel * n / 2.0;
         if (v < (n + 1) * accel) {
            return StrictMath.min(maxSpeed, v);
         }
      }

      return maxSpeed;
   }

   private static double[] demoCentres(MimosaFlowerfieldVisualMotion.Scratch sc, double[] target, double maxSpeed, double accel, int duration) {
      double length = StrictMath.sqrt(target[0] * target[0] + target[2] * target[2]);
      String key = target[0] + "," + target[2] + "," + maxSpeed + "," + accel + "," + duration;
      if (key.equals(sc.demoKey)) {
         return sc.demoPath;
      } else {
         double fx = length > 1.0E-8 ? target[0] / length : 0.0;
         double fz = length > 1.0E-8 ? target[2] / length : -1.0;
         double sweep = length <= 1.8 ? 0.0 : StrictMath.min(1.0, length / 8.0);
         double[] path = new double[2 * (duration + 2)];
         double x = 0.0;
         double z = 0.0;
         double vx = 0.0;
         double vz = 0.0;

         for (int tick = 0; tick <= duration + 1; tick++) {
            path[2 * tick] = x;
            path[2 * tick + 1] = z;
            double[] steer = DEMO_STEERS[0];

            for (double[] row : DEMO_STEERS) {
               if (tick >= row[0]) {
                  steer = row;
               }
            }

            double along = sweep != 0.0 ? length * steer[2] : length;
            double side = sweep * steer[1];
            double dx = fx * along + fz * side - x;
            double dz = fz * along - fx * side - z;
            double d = StrictMath.sqrt(dx * dx + dz * dz);
            double want = d < 1.0E-9 ? 0.0 : demoArrive(d, maxSpeed, accel);
            double ax = (d < 1.0E-9 ? 0.0 : dx / d * want) - vx;
            double az = (d < 1.0E-9 ? 0.0 : dz / d * want) - vz;
            double a = StrictMath.sqrt(ax * ax + az * az);
            if (a > accel) {
               ax *= accel / a;
               az *= accel / a;
            }

            vx += ax;
            vz += az;
            x += vx;
            z += vz;
         }

         sc.demoKey = key;
         sc.demoPath = path;
         return path;
      }
   }

   private static double fieldEnd(double age, CloverMoveMotion.Context c) {
      double duration = number(c, "duration");
      if (c.env() instanceof MimosaFlowerfieldVisualMotion.Stage stage) {
         double early = stage.earlyEndAge();
         if (Double.isFinite(early) && age >= early) {
            return StrictMath.min(early, duration);
         }
      }

      return duration;
   }

   private static boolean centreInto(MimosaFlowerfieldVisualMotion.Scratch sc, double age, CloverMoveMotion.Context c, double[] out, int at) {
      double duration = number(c, "duration");
      if (!(age < 0.0) && !(age >= duration)) {
         if (c.env() instanceof MimosaFlowerfieldVisualMotion.Stage stage) {
            return stage.fieldCenterInto(age, out, at);
         } else {
            int n = (int)StrictMath.floor(age + 1.0E-6);
            double part = StrictMath.max(0.0, age - n);
            double[] path = demoCentres(sc, c.anchor("target_feet", c.beat("release")), number(c, "maxSpeed"), number(c, "accel"), (int)duration);
            out[at] = path[2 * n] + (path[2 * n + 2] - path[2 * n]) * part;
            out[at + 1] = 0.0;
            out[at + 2] = path[2 * n + 1] + (path[2 * n + 3] - path[2 * n + 1]) * part;
            return true;
         }
      } else {
         return false;
      }
   }

   private static double[] castHeading(CloverMoveMotion.Context c) {
      if (c.env() instanceof MimosaFlowerfieldVisualMotion.Stage stage) {
         double[] h = stage.fieldHeading();
         if (h != null && h.length >= 3) {
            double len = StrictMath.sqrt(h[0] * h[0] + h[2] * h[2]);
            if (len > 1.0E-6) {
               return new double[]{h[0] / len, 0.0, h[2] / len};
            }
         }
      }

      double[] t = c.anchor("target_feet", c.beat("release"));
      double len = StrictMath.sqrt(t[0] * t[0] + t[2] * t[2]);
      return len > 1.0E-6 ? new double[]{t[0] / len, 0.0, t[2] / len} : new double[]{0.0, 0.0, -1.0};
   }

   private static boolean castPose(MimosaFlowerfieldVisualMotion.Scratch sc, double age, CloverMoveMotion.Context c) {
      boolean memo = c.env() instanceof MimosaFlowerfieldVisualMotion.Stage;
      if (memo && sc.poseFrame == sc.frameCounter && sc.poseAge == age) {
         return sc.poseOk;
      } else {
         sc.poseFrame = memo ? sc.frameCounter : -1L;
         sc.poseAge = age;
         sc.poseOk = centreInto(sc, age, c, sc.poseCenter, 0);
         if (sc.poseOk) {
            sc.poseDir = castHeading(c);
         }

         return sc.poseOk;
      }
   }

   private static double[] place(MimosaFlowerfieldVisualMotion.Scratch sc, double across, double above, double ahead) {
      double cx = sc.poseCenter[0];
      double cy = sc.poseCenter[1];
      double cz = sc.poseCenter[2];
      double dx = sc.poseDir[0];
      double dz = sc.poseDir[2];
      return new double[]{cx - dz * across + dx * ahead, cy + above, cz + dx * across + dz * ahead};
   }

   private static int trail(MimosaFlowerfieldVisualMotion.Scratch sc, double age, CloverMoveMotion.Context c) {
      boolean memo = c.env() instanceof MimosaFlowerfieldVisualMotion.Stage;
      if (memo && sc.trailFrame == sc.frameCounter && sc.trailAge == age) {
         return sc.trailCount;
      } else {
         double duration = number(c, "duration");
         double end = fieldEnd(age, c);
         boolean early = end < duration;
         if (early && age >= end + 6.0) {
            sc.trailFrame = memo ? sc.frameCounter : -1L;
            sc.trailAge = age;
            sc.siteStamp++;
            sc.trailCount = 0;
            sc.trailFade = 0.0;
            return 0;
         } else {
            double live = early ? StrictMath.min(age, end) : age;
            int whole = (int)StrictMath.floor(live / 1.0);
            int count = StrictMath.max(0, whole + (live > whole * 1.0 ? 2 : 1));
            if (sc.trailData.length < 4 * count) {
               sc.trailData = new double[4 * count];
            }

            int n = 0;
            double holdCap = early ? (memo ? end : StrictMath.max(0.0, end - 1.0)) : duration - 1.0E-6;

            for (int m = 0; m < count; m++) {
               double at = m <= whole ? m * 1.0 : live;
               double sample = early ? StrictMath.min(at, holdCap) : at;
               if (centreInto(sc, sample, c, sc.trailData, 4 * n + 1)) {
                  sc.trailData[4 * n++] = at;
               }
            }

            sc.trailFrame = memo ? sc.frameCounter : -1L;
            sc.trailAge = age;
            sc.siteStamp++;
            sc.trailCount = n > 0 && sc.trailData[4 * n - 4] == live ? n : 0;
            sc.trailFade = early ? smooth((end + 6.0 - age) / 6.0) : 1.0;
            return sc.trailCount;
         }
      }
   }

   private static void coverSpan(double[] out, double ux, double uz, double vx, double vz, double r0, double dr) {
      double a = vx * vx + vz * vz - dr * dr;
      double b = 2.0 * (ux * vx + uz * vz - r0 * dr);
      double c = ux * ux + uz * uz - r0 * r0;
      double lo = 1.0;
      double hi = 1.0;
      if (StrictMath.abs(a) < 1.0E-12) {
         if (StrictMath.abs(b) < 1.0E-12) {
            if (c <= 0.0) {
               lo = 0.0;
            }
         } else {
            double s = sat(-c / b);
            if (b <= 0.0) {
               lo = s;
               hi = 1.0;
            } else if (c <= 0.0) {
               lo = 0.0;
               hi = s;
            }
         }
      } else {
         double disc = b * b - 4.0 * a * c;
         if (disc < 0.0) {
            if (a < 0.0) {
               lo = 0.0;
            }
         } else {
            double root = StrictMath.sqrt(disc);
            double s1 = (-b - root) / (2.0 * a);
            double s2 = (-b + root) / (2.0 * a);
            double l = StrictMath.min(s1, s2);
            double h = StrictMath.max(s1, s2);
            if (a > 0.0) {
               if (!(l >= 1.0) && !(h <= 0.0)) {
                  lo = sat(l);
                  hi = sat(h);
               }
            } else if (h <= 0.0 || l >= 1.0) {
               lo = 0.0;
            } else if (l > 0.0) {
               lo = 0.0;
               hi = l;
            } else {
               lo = StrictMath.min(1.0, h);
               hi = 1.0;
            }
         }
      }

      out[0] = lo;
      out[1] = hi;
   }

   private static int site(MimosaFlowerfieldVisualMotion.Scratch sc, double t, CloverMoveMotion.Context c) {
      double age = ageAt(t, c);
      int count = trail(sc, age, c);
      if (count == 0) {
         return -1;
      } else {
         MimosaFlowerfieldVisualMotion.SiteParams sp = siteParams(sc, c);
         int k = sp.k();
         int slots = sp.slots();
         int o = 7 * (sp.first() + k);
         if (sc.sites.length < 7 * slots) {
            sc.sites = new double[7 * slots];
         }

         if (sc.sites[o] == sc.siteStamp) {
            return sc.sites[o + 4] > 0.0 ? o : -1;
         } else {
            double[] data = sc.trailData;
            int last = 4 * count - 4;
            double now = data[last];
            double bx = data[1];
            double bz = data[3];
            if (count > 1) {
               double before = StrictMath.max(0.0, now - 6.0);
               int m = StrictMath.min(count - 2, (int)StrictMath.floor(before / 1.0)) * 4;
               double part = (before - data[m]) / (data[m + 4] - data[m]);
               bx = data[m + 1] + (data[m + 5] - data[m + 1]) * part;
               bz = data[m + 3] + (data[m + 7] - data[m + 3]) * part;
            }

            double at0 = sp.at0();
            double at1 = sp.at1();
            double cell = sp.cell();
            double turn = sp.turn();
            double lip = sp.lip();
            int seed = sp.seed();
            double rx = (data[last + 1] + bx) / 2.0 - at0;
            double rz = (data[last + 3] + bz) / 2.0 - at1;
            double co = StrictMath.cos(turn);
            double si = StrictMath.sin(turn);
            int a = k % 4;
            int b = k / 4;
            int i = a + 4 * (int)CloverMoveCore.jsRound(((co * rx + si * rz) / cell - 0.5 - a) / 4.0);
            int j = b + 4 * (int)CloverMoveCore.jsRound(((co * rz - si * rx) / cell - 0.5 - b) / 4.0);
            double lx = (i + 0.5 + 0.25 * (2.0 * CloverMoveCore.hash01(i, j, seed) - 1.0)) * cell;
            double lz = (j + 0.5 + 0.25 * (2.0 * CloverMoveCore.hash01(i, j, seed + 1) - 1.0)) * cell;
            double x = at0 + co * lx - si * lz;
            double z = at1 + si * lx + co * lz;
            double grow = (0.8 + 0.4 * CloverMoveCore.hash01(i, j, seed + 2)) / 3.0;
            double open = 0.0;
            double y = data[2];
            double r0 = 0.0;

            for (int q = 0; q <= last; q += 4) {
               double r = lip * sat(data[q] / 1.0);
               if (q > 0) {
                  double dt = data[q] - data[q - 4];
                  coverSpan(sc.span, data[q - 3] - x, data[q - 1] - z, data[q + 1] - data[q - 3], data[q + 3] - data[q - 1], r0, r - r0);
                  double s0 = sc.span[0];
                  double s1 = sc.span[1];
                  open = StrictMath.max(0.0, open - s0 * dt / 6.0);
                  if (open <= 0.0 && s1 > s0) {
                     y = data[q - 2] + (data[q + 2] - data[q - 2]) * s0;
                  }

                  open = StrictMath.min(1.0, open + (s1 - s0) * dt * grow);
                  open = StrictMath.max(0.0, open - (1.0 - s1) * dt / 6.0);
               }

               r0 = r;
            }

            sc.sites[o] = sc.siteStamp;
            sc.sites[o + 1] = x;
            sc.sites[o + 2] = y;
            sc.sites[o + 3] = z;
            sc.sites[o + 4] = open;
            sc.sites[o + 5] = i;
            sc.sites[o + 6] = j;
            return open > 0.0 ? o : -1;
         }
      }
   }

   private static double sprout(MimosaFlowerfieldVisualMotion.Scratch sc, int o, CloverMoveMotion.Context c) {
      int i = (int)sc.sites[o + 5];
      int j = (int)sc.sites[o + 6];
      int seed = siteParams(sc, c).seed();
      double late = 0.15 * CloverMoveCore.hash01(i, j, seed + 3);
      return smooth((sc.sites[o + 4] - late) / (1.0 - late));
   }

   private static double[] lift(MimosaFlowerfieldVisualMotion.Scratch sc, double age, CloverMoveMotion.Context c) {
      double k = number(c, "k");
      double strand = number(c, "strand");
      double duration = number(c, "duration");
      double seed = frac((k + 1.0) * 0.618034 + strand * 0.381);
      double period = 17.5 + 2.8 * seed + strand * 0.85;
      double delay = ((int)k * 7 % 16 + strand / 3.0) / 16.0 * period;
      if (age < delay) {
         return null;
      } else {
         double launch = delay + StrictMath.floor((age - delay) / period) * period;
         double end = fieldEnd(age, c);
         if (launch >= end) {
            return null;
         } else if (end < duration && age >= end + 6.0) {
            return null;
         } else {
            sc.liftOut[0] = seed;
            sc.liftOut[1] = (age - launch) / period;
            return sc.liftOut;
         }
      }
   }

   private static double petalAngle(double age, double seed, double phase, CloverMoveMotion.Context c) {
      return number(c, "strand") * (Math.PI * 2) / 3.0
         + age * 0.087
         + phase * (Math.PI * 2) * (0.64 + 0.13 * seed)
         + 0.42 * (seed - 0.5)
         + 0.12 * StrictMath.sin(phase * (Math.PI * 2) + age * 0.07);
   }

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      if (fn.equals("fallingShoulderPetal")) {
         double landed = smooth(t / c.params().num("land", 6.0));
         double sway = StrictMath.sin((Math.PI * 2) * landed) * (1.0 - landed);
         return MimosaPlantMotion.atRecipientEye(c, c.start() + t, 0.56 + 0.18 * landed + 0.075 * sway, 0.14 - 0.46 * landed, 1.18);
      } else if (fn.equals("stridePetal")) {
         double side = c.params().num("side", 1.0);
         double phase = c.params().num("phase", 0.0);
         double beat = frac((t + phase) / 8.0);
         return MimosaPlantMotion.atRecipientEye(
            c, c.start() + t, side * (0.61 + 0.37 * beat), -0.3 - 0.31 * beat + 0.06 * StrictMath.sin(Math.PI * beat), 1.19 - 0.21 * beat
         );
      } else {
         MimosaFlowerfieldVisualMotion.Scratch sc = scratch(c);
         switch (fn) {
            case "siteRoot":
               int o = site(sc, t, c);
               if (o < 0) {
                  return null;
               } else {
                  double x = sc.sites[o + 1];
                  double y = sc.sites[o + 2];
                  double z = sc.sites[o + 3];
                  if (c.env() instanceof MimosaFlowerfieldVisualMotion.Stage stage) {
                     double s = stage.soil(x, z, y);
                     if (!Double.isFinite(s)) {
                        return null;
                     }

                     y = s;
                  }

                  return new double[]{x, y + siteParams(sc, c).rootHeight(), z};
               }
            case "siteFacing":
               int o = site(sc, t, c);
               if (o < 0) {
                  return new double[]{0.0, 0.0, -1.0};
               }

               MimosaFlowerfieldVisualMotion.SiteParams sp = siteParams(sc, c);
               int i = (int)sc.sites[o + 5];
               int j = (int)sc.sites[o + 6];
               int seed = sp.seed();
               double yaw = (Math.PI * 2) * CloverMoveCore.hash01(i, j, seed + 5);
               double lean = sp.lean() * (1.0 - sprout(sc, o, c));
               return new double[]{-StrictMath.sin(yaw) * StrictMath.cos(lean), StrictMath.sin(lean), -StrictMath.cos(yaw) * StrictMath.cos(lean)};
            case "flurry":
               double time = ageAt(t, c);
               double durationx = number(c, "duration");
               double radiusx = number(c, "radius");
               double end = fieldEnd(time, c);
               boolean early = end < durationx;
               if (time >= (early ? end + 6.0 : durationx + number(c, "linger"))) {
                  return null;
               } else {
                  boolean liveStage = c.env() instanceof MimosaFlowerfieldVisualMotion.Stage;
                  double holdCap = early ? (liveStage ? end : StrictMath.max(0.0, end - 1.0)) : durationx - 0.001;
                  double agex = StrictMath.min(time, holdCap);
                  double tail = early ? StrictMath.max(0.0, time - end) : time - agex;
                  if (!castPose(sc, agex, c)) {
                     return null;
                  }

                  double i;
                  if (c.params().json().has("indexes") && c.params().json().get("indexes").isJsonArray()) {
                     JsonArray arr = c.params().json().getAsJsonArray("indexes");
                     int idx = Math.clamp((long)((int)number(c, "k")), 0, arr.size() - 1);
                     i = arr.get(idx).getAsDouble();
                  } else {
                     i = number(c, "index");
                  }

                  double band = i % 3.0;
                  double along = frac(i * 0.618034);
                  double theta = band * (Math.PI * 2) / 3.0 + along * 3.85 + agex * (0.07 + 0.004 * band) + 0.16 * StrictMath.sin(agex * 0.113 + i);
                  double r = radiusx * (0.24 + 0.68 * along + 0.055 * StrictMath.sin(agex * 0.14 + i * 0.73));
                  double crest = 0.5 + 0.5 * StrictMath.sin(theta * 1.82 + along * 3.0 - agex * 0.038);
                  double y = 0.12 + 0.19 * along + 0.65 * crest * crest + 0.13 * StrictMath.sin(agex * 0.24 + i);
                  return place(
                     sc,
                     r * StrictMath.cos(theta) - tail * r * 0.073 * StrictMath.sin(theta),
                     StrictMath.max(0.06, y + tail * (0.046 - 0.011 * tail)),
                     r * StrictMath.sin(theta) + tail * (r * 0.073 * StrictMath.cos(theta) + 0.08)
                  );
               }
            case "risingPetal":
               double age = ageAt(t, c);
               double duration = number(c, "duration");
               double radius = number(c, "radius");
               double[] l = lift(sc, age, c);
               if (l == null) {
                  return null;
               } else {
                  double end = fieldEnd(age, c);
                  boolean liveStage = c.env() instanceof MimosaFlowerfieldVisualMotion.Stage;
                  double poseAge = end < duration
                     ? (liveStage ? StrictMath.min(age, end) : StrictMath.max(0.0, StrictMath.min(age, end - 1.0)))
                     : StrictMath.min(age, duration - 0.001);
                  if (!castPose(sc, poseAge, c)) {
                     return null;
                  }

                  double seed = l[0];
                  double phase = l[1];
                  double a = petalAngle(age, seed, phase, c);
                  double h = StrictMath.sin(phase * Math.PI * 0.6);
                  double height = 0.15 + (4.22 + 0.69 * seed) * h;
                  double width = radius * (0.38 + 0.18 * seed + 0.25 * h + 0.09 * StrictMath.sin(phase * (Math.PI * 2)));
                  return place(
                     sc,
                     width * StrictMath.cos(a) + 0.28 * h * StrictMath.sin(age * 0.083),
                     height,
                     width * StrictMath.sin(a) - 0.45 * h + 0.065 * StrictMath.max(0.0, age - end)
                  );
               }
            case "petalFacing":
               double age = ageAt(t, c);
               double[] l = lift(sc, age, c);
               if (l == null) {
                  return new double[]{0.0, 1.0, 0.0};
               }

               double seed = l[0];
               double phase = l[1];
               double dir = petalAngle(age, seed, phase, c) + seed * 1.7;
               return new double[]{StrictMath.cos(dir), 0.38 + 0.54 * StrictMath.sin(age * 0.22 + seed * (Math.PI * 2)), StrictMath.sin(dir)};
            default:
               throw new IllegalArgumentException("Unknown Flowerfield path " + fn);
         }
      }
   }

   @Override
   public double scale(String fn, double t, CloverMoveMotion.Context c) {
      MimosaFlowerfieldVisualMotion.Scratch sc = scratch(c);

      return switch (fn) {
         case "siteScale" -> {
            int o = site(sc, t, c);
            if (o < 0) {
               yield 0.0;
            } else {
               MimosaFlowerfieldVisualMotion.SiteParams sp = siteParams(sc, c);
               int i = (int)sc.sites[o + 5];
               int j = (int)sc.sites[o + 6];
               int seed = sp.seed();
               double vary = sp.vary();
               double duration = number(c, "duration");
               yield sprout(sc, o, c)
                  * (1.0 - vary + 2.0 * vary * CloverMoveCore.hash01(i, j, seed + 4))
                  * smooth((duration - ageAt(t, c)) / 2.6)
                  * sc.trailFade;
            }
         }
         case "petalScale" -> {
            double age = ageAt(t, c);
            double duration = number(c, "duration");
            double[] l = lift(sc, age, c);
            if (l == null) {
               yield 0.0;
            } else {
               double seed = l[0];
               double phase = l[1];
               double end = fieldEnd(age, c);
               double fadeOut = end < duration ? smooth((end + 6.0 - age) / 6.0) : smooth((c.beat("end") - c.beat("release") - age) / 5.0);
               yield (0.82 + 0.47 * seed) * smooth(phase / 0.09) * smooth((1.0 - phase) / 0.18) * fadeOut;
            }
         }
         default -> throw new IllegalArgumentException("Unknown Flowerfield scale " + fn);
      };
   }

   public static final class Scratch {
      final double[] poseCenter = new double[3];
      double[] poseDir = new double[]{0.0, 0.0, -1.0};
      double poseAge = Double.NaN;
      long poseFrame = -1L;
      boolean poseOk;
      double[] trailData = new double[288];
      double trailAge = Double.NaN;
      long trailFrame = -1L;
      int trailCount;
      double trailFade = 1.0;
      long siteStamp;
      final double[] span = new double[2];
      double[] sites = new double[0];
      final double[] liftOut = new double[2];
      final IdentityHashMap<Object, MimosaFlowerfieldVisualMotion.SiteParams> siteParams = new IdentityHashMap<>();
      @Nullable
      Object lastSiteKey;
      @Nullable
      MimosaFlowerfieldVisualMotion.SiteParams lastSite;
      String demoKey = "";
      double[] demoPath = new double[0];
      long frameCounter;

      public void beginFrame() {
         this.frameCounter++;
      }
   }

   record SiteParams(
      int first, int k, int slots, int seed, double at0, double at1, double cell, double turn, double lip, double rootHeight, double lean, double vary
   ) {
      static MimosaFlowerfieldVisualMotion.SiteParams of(CloverMoveMotion.Context c) {
         JsonObject json = c.params().json();
         JsonArray at = json.getAsJsonArray("at");
         double height = MimosaFlowerfieldVisualMotion.number(c, "height");
         if (json.has("floor") && json.get("floor").getAsBoolean()) {
            height += (MimosaFlowerfieldVisualMotion.number(c, "first") + MimosaFlowerfieldVisualMotion.number(c, "k")) * 4.0E-4;
         }

         return new MimosaFlowerfieldVisualMotion.SiteParams(
            (int)MimosaFlowerfieldVisualMotion.number(c, "first"),
            (int)MimosaFlowerfieldVisualMotion.number(c, "k"),
            (int)MimosaFlowerfieldVisualMotion.number(c, "slots"),
            (int)MimosaFlowerfieldVisualMotion.number(c, "seed"),
            at.get(0).getAsDouble(),
            at.get(1).getAsDouble(),
            MimosaFlowerfieldVisualMotion.number(c, "cell"),
            MimosaFlowerfieldVisualMotion.number(c, "turn"),
            MimosaFlowerfieldVisualMotion.number(c, "lip"),
            height,
            MimosaFlowerfieldVisualMotion.number(c, "lean"),
            MimosaFlowerfieldVisualMotion.number(c, "vary")
         );
      }
   }

   public interface Stage {
      @Nullable
      double[] fieldCenter(double var1);

      default boolean fieldCenterInto(double age, double[] out, int at) {
         double[] p = this.fieldCenter(age);
         if (p == null) {
            return false;
         } else {
            out[at] = p[0];
            out[at + 1] = p[1];
            out[at + 2] = p[2];
            return true;
         }
      }

      double[] fieldHeading();

      default double earlyEndAge() {
         return Double.NaN;
      }

      double soil(double var1, double var3, double var5);

      @Nullable
      default MimosaFlowerfieldVisualMotion.Scratch fieldScratch() {
         return null;
      }
   }
}
