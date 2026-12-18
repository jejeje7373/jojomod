package com.blockclover.client.magic.vfx;

import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.network.CloverHeathEventPayload;
import com.google.gson.JsonObject;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntToDoubleFunction;
import net.minecraft.world.phys.Vec3;

final class HeathFuneralFlight implements CloverMoveMotion {
   private static final double[][] ROOT = new double[][]{
      {-0.32, 1.42, -0.1},
      {0.32, 1.37, -0.12},
      {-0.29, 0.81, -0.15},
      {0.3, 0.94, 0.1},
      {-0.18, 1.52, 0.13},
      {0.18, 1.5, 0.16},
      {-0.27, 0.75, 0.15},
      {0.23, 1.15, -0.24}
   };
   private static final double[][] AXIS = new double[][]{
      {-0.7, 0.58, -0.5},
      {0.7, 0.46, -0.55},
      {-0.7, 0.27, -0.66},
      {0.85, 0.44, 0.28},
      {-0.3, 0.83, 0.47},
      {0.24, 0.89, 0.4},
      {-0.71, 0.18, 0.67},
      {0.29, 0.39, -0.87}
   };
   private static final Vec3[] DIRECTIONS = Arrays.stream(AXIS).map(HeathFuneralFlight::vector).map(Vec3::normalize).toArray(Vec3[]::new);
   private final double release;
   private final double stagger;
   private final double flight;
   private final double maxDamage;
   private final int stun;
   private final long start;
   private List<CloverHeathEventPayload> events = List.of();
   private final HeathFuneralFlight.Shot[] shots = new HeathFuneralFlight.Shot[8];
   private int count;
   private boolean failed;
   private Map<CloverHeathEventPayload, Vec3> aggressors = Map.of();
   IntToDoubleFunction cancelled = i -> Double.NaN;

   private static Vec3 vector(double[] a) {
      return new Vec3(a[0], a[1], a[2]);
   }

   HeathFuneralFlight(JsonObject spec, long start) {
      this.start = start;
      this.release = spec.get("release").getAsDouble();
      this.stagger = spec.get("stagger").getAsDouble();
      this.flight = spec.get("flight").getAsDouble();
      this.stun = spec.get("stunTicks").getAsInt();
      this.maxDamage = spec.get("threshold").getAsDouble() + (spec.get("max").getAsInt() - 2) * spec.get("step").getAsDouble();
   }

   private static double clamp(double v) {
      return Math.clamp(v, 0.0, 1.0);
   }

   private static double smooth(double v) {
      double u = clamp(v);
      return u * u * (3.0 - 2.0 * u);
   }

   private static double scale(double charge) {
      return 0.74 + 0.26 * clamp(charge);
   }

   private static Vec3 socket(int i, double charge) {
      return vector(ROOT[i]).add(DIRECTIONS[i].scale(0.17 + 0.45 * clamp(charge)));
   }

   private static double formingSize(int i, double charge) {
      return scale(charge) * smooth(i < 2 ? (charge * 8.0 - 0.025) / 1.75 : charge * 8.0 - i);
   }

   private double launch(int i) {
      return this.release + this.stagger * i;
   }

   private double impact(int i) {
      return this.launch(i) + this.flight;
   }

   void update(List<CloverHeathEventPayload> history, Function<Vec3, Vec3> local, Map<CloverHeathEventPayload, Vec3> aggressors) {
      this.events = history;
      this.aggressors = aggressors;
      Arrays.fill(this.shots, null);
      this.count = 0;
      this.failed = false;

      for (CloverHeathEventPayload e : history) {
         int i = e.step();
         if (e.event().equals("release")) {
            this.count = Math.clamp((long)((int)e.value()), 0, 8);
         }

         if (e.event().equals("backlash")) {
            this.failed = true;
         }

         if (i >= 0 && i < 8) {
            if (e.event().equals("launch")) {
               this.shots[i] = curve(i, e.targetId(), local.apply(e.pos()), this.charge(this.release));
            }

            if (e.event().equals("impact") && this.shots[i] != null) {
               HeathFuneralFlight.Shot s = this.shots[i];
               this.shots[i] = new HeathFuneralFlight.Shot(s.target, s.a, s.b, s.c, s.d, s.sweep, s.arrival, local.apply(e.pos()));
            }
         }
      }
   }

   private static HeathFuneralFlight.Shot curve(int i, int target, Vec3 feet, double charge) {
      Vec3 a = socket(i, charge);
      Vec3 axis = DIRECTIONS[i];
      Vec3 yaw = new Vec3(a.x - feet.x, 0.0, a.z - feet.z).normalize();
      double side = 0.12 * Math.sin(2.4 * i);
      Vec3 tip = feet.add(0.19 * yaw.x + side * yaw.z, 1.16 + 0.18 * Math.cos(2.4 * i), 0.19 * yaw.z - side * yaw.x);
      Vec3 delta = tip.subtract(a);
      double distance = delta.length();
      Vec3 arrival = delta.add(0.0, -2.25 * Math.min(2.5, 0.65 + 0.18 * distance), 0.0).normalize();
      Vec3 d = tip.subtract(arrival.scale(0.875 * scale(charge)));
      Vec3 toward = new Vec3(feet.x, 0.0, feet.z).normalize();
      Vec3 right = new Vec3(-toward.z, 0.0, toward.x);
      Vec3 sweep = right.scale((a.dot(right) >= 0.0 ? 1 : -1) * 1.65 * Math.max(0.0, 0.33 - axis.dot(toward)));
      return new HeathFuneralFlight.Shot(
         target,
         a,
         a.add(axis.scale(Math.min(2.15, 0.56 + 0.16 * distance))),
         d.subtract(arrival.scale(Math.max(0.32, 0.34 * distance))),
         d,
         sweep,
         arrival,
         null
      );
   }

   private double charge(double t) {
      double damage = 0.0;

      for (CloverHeathEventPayload e : this.events) {
         if (e.event().equals("charge") && e.tick() - this.start <= t) {
            damage = e.value();
         }
      }

      return clamp(damage / this.maxDamage);
   }

   private double forming(double t) {
      if (t >= this.release) {
         return this.charge(t);
      } else {
         double previous = this.charge(t - 3.0);
         double c = previous;
         double last = -1.0;

         for (CloverHeathEventPayload e : this.events) {
            double at = e.tick() - this.start;
            if (e.event().equals("charge") && !(at <= t - 3.0) && !(at > t) && at != last) {
               double value = this.charge(at);
               c += (value - previous) * smooth((t - at) / Math.max(0.001, Math.min(3.0, this.release - at)));
               previous = value;
               last = at;
            }
         }

         return clamp(c);
      }
   }

   private double pile(double t, double onset, double power, double peelStart, double peelEnd) {
      double size = 1.0 - Math.pow(1.0 - clamp((this.forming(t) - onset) / (1.0 - onset)), power);
      if (t < this.release) {
         return size;
      } else {
         double duration = this.count > 0 ? this.stagger * (this.count - 1) + 3.0 : 4.0;
         return size * (1.0 - smooth(((t - this.release) / duration - peelStart) / (peelEnd - peelStart)));
      }
   }

   private double swirlSize(double t) {
      return (0.8 + 1.03 * this.forming(t)) * (0.82 + 0.18 * smooth((t - 10.0) / 3.0)) * (1.0 - smooth((t - this.release) / 4.5));
   }

   @Override
   public double scale(String fn, double localTick, CloverMoveMotion.Context context) {
      double t = localTick + context.start();

      return switch (fn) {
         case "funeralSwirlSize" -> this.swirlSize(t);
         case "coatScale" -> this.pile(t, 0.0, 2.1, 0.12, 0.91);
         case "skirtScale" -> this.pile(t, 0.025, 2.4, 0.27, 1.0);
         case "crownScale" -> this.pile(t, 0.17, 2.0, 0.05, 0.77);
         case "raysScale" -> this.pile(t, 0.32, 2.0, 0.0, 0.63);
         case "storedScale" -> formingSize((int)context.params().num("i", 0.0), this.forming(t));
         case "returningScale" -> scale(this.charge(t));
         case "failedBraceScale" -> this.failed && t >= this.release && t < this.release + this.stun
            ? smooth((t - this.release + 0.4) / 3.5) * smooth((context.end() - t) / 4.0)
            : 0.0;
         default -> CloverMoveMotion.super.scale(fn, localTick, context);
      };
   }

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      Vec3 p = this.point(fn, t + c.start(), c);
      return p == null ? null : new double[]{p.x, p.y, p.z};
   }

   private Vec3 point(String fn, double t, CloverMoveMotion.Context c) {
      int i = (int)c.params().num("i", 0.0);
      if (fn.equals("storedDirection")) {
         return DIRECTIONS[i];
      } else if (fn.equals("storedCrystal")) {
         double growth = this.forming(t);
         return (t < this.release || i < this.count && t < this.launch(i)) && formingSize(i, growth) > 0.001 ? socket(i, growth) : null;
      } else if (fn.startsWith("windTip")) {
         if (!(t < c.beat("release")) && !(t >= this.release + 3.0)) {
            int stream = Integer.parseInt(fn.substring(7));

            double phase = switch (stream) {
               case 1 -> 2.15;
               case 2 -> 4.1;
               default -> 0.0;
            };

            double r = switch (stream) {
               case 1 -> 0.92;
               case 2 -> 1.12;
               default -> 1.07;
            };
            double angle = phase - Math.toRadians(13.5 * (t - c.beat("release")));

            double h = switch (stream) {
               case 1 -> -0.28;
               case 2 -> -0.03;
               default -> 0.34;
            };
            double size = this.swirlSize(t);
            return new Vec3(r * Math.cos(angle) * size, 0.98 + (h + 0.18 * Math.sin(phase + 0.2)) * size, r * Math.sin(angle) * size);
         } else {
            return null;
         }
      } else if (fn.equals("failureFoot")) {
         return this.failed && t >= this.release && t < this.release + this.stun ? new Vec3(0.0, 0.15, 0.0) : null;
      } else if (fn.equals("caughtRime")) {
         if (t >= this.release) {
            return null;
         } else {
            for (int z = this.events.size() - 1; z >= 0; z--) {
               CloverHeathEventPayload e = this.events.get(z);
               double age = t - (e.tick() - this.start);
               if (e.event().equals("charge") && age >= 0.0 && age <= 2.1) {
                  Vec3 d = this.aggressors.get(e);
                  if (d == null) {
                     return null;
                  }

                  return d.scale(0.45).add(0.0, 1.21, 0.0);
               }
            }

            return null;
         }
      } else {
         if (fn.startsWith("volley")) {
            i = Integer.parseInt(fn.substring(6));
         }

         HeathFuneralFlight.Shot s = this.shots[i];
         if (s != null && !(t < this.launch(i)) && !(t >= this.cancelled.applyAsDouble(i))) {
            double age = t - this.launch(i);
            double u = age / this.flight;
            if (fn.equals("impactVapour")) {
               double elapsed = t - this.impact(i);
               if (s.contact != null && !(elapsed < 0.0) && !(elapsed >= 24.0)) {
                  for (int j = 0; j < i; j++) {
                     if (this.shots[j] != null
                        && this.shots[j].target == s.target
                        && this.shots[j].contact != null
                        && this.shots[j].contact.subtract(s.contact).horizontalDistance() < 1.25) {
                        return null;
                     }
                  }

                  double floor = c.env().groundY(s.contact.x, s.contact.z, s.contact.y);
                  return new Vec3(s.contact.x, Math.max(floor, s.contact.y - 0.085 * elapsed - 0.035 * elapsed * elapsed), s.contact.z);
               } else {
                  return null;
               }
            } else if (fn.startsWith("volley")) {
               if (c.params().json().has("contact") && c.params().json().get("contact").getAsBoolean()) {
                  return age >= this.flight && age < this.flight + 1.0 ? s.contact : null;
               } else if (u >= 1.0) {
                  return null;
               } else {
                  Vec3 p = s.at(u, false);
                  Vec3 dir = s.at(u, true);
                  Vec3 right = new Vec3(-dir.z, 0.0, dir.x).normalize();
                  Vec3 up = dir.cross(right);
                  double angle = 0.98 * age + i * 2.4 + c.params().num("ring", 0.0);
                  double width = 0.09 + 0.11 * Math.sin(Math.PI * u);
                  return p.subtract(dir.scale(0.22)).add(right.scale(width * Math.cos(angle))).add(up.scale(width * Math.sin(angle)));
               }
            } else {
               boolean tangent = fn.equals("returningDirection");
               if (!(u >= 1.0)) {
                  return s.at(u, tangent);
               } else {
                  return s.contact != null && age < this.flight + 10.0 ? (tangent ? s.arrival : s.d) : null;
               }
            }
         } else {
            return null;
         }
      }
   }

   private record Shot(int target, Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 sweep, Vec3 arrival, Vec3 contact) {
      Vec3 at(double u, boolean tangent) {
         double v = 1.0 - u;
         return tangent
            ? this.b
               .subtract(this.a)
               .scale(3.0 * v * v)
               .add(this.c.subtract(this.b).scale(6.0 * v * u))
               .add(this.d.subtract(this.c).scale(3.0 * u * u))
               .add(this.sweep.scale(32.0 * u * v * (1.0 - 2.0 * u)))
               .normalize()
            : this.a
               .scale(v * v * v)
               .add(this.b.scale(3.0 * v * v * u))
               .add(this.c.scale(3.0 * v * u * u))
               .add(this.d.scale(u * u * u))
               .add(this.sweep.scale(16.0 * u * u * v * v));
      }
   }
}
