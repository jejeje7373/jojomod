package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.NoelleSkillRules;
import com.blockclover.skill.SkillCueState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class NoelleWaterballMotion implements CloverMoveMotion {
   private static Vec3 vec(double[] a) {
      return new Vec3(a[0], a[1], a[2]);
   }

   private static Vec3 target(CloverMoveMotion.Context c) {
      return vec(c.anchor("target", c.beat("impact")));
   }

   private static Vec3 right(Vec3 forward) {
      return new Vec3(-forward.z, 0.0, forward.x).normalize();
   }

   private static double[] coords(Vec3 p) {
      return p == null ? null : new double[]{p.x, p.y, p.z};
   }

   private static double[] cueDir(@Nullable SkillCueState cue) {
      if (cue == null) {
         return new double[]{0.0, 0.0, 1.0};
      } else {
         double rad = Math.toRadians(cue.yaw());
         return new double[]{-Math.sin(rad), 0.0, Math.cos(rad)};
      }
   }

   private static double cueDuration(@Nullable SkillCueState cue, CloverMoveMotion.Context c) {
      return cue != null && cue.ticks() > 0 ? cue.ticks() : Math.max(1.0, c.end() - c.start());
   }

   private static double[] incidentDirection(@Nullable SkillCueState cue, CloverMoveMotion.Context c) {
      if (cue != null && cue.data().containsKey("pursuer")) {
         double[] pursuer = c.env().trackedFeet((int)cue.number("pursuer", -1.0));
         double[] ally = c.env().trackedFeet(cue.id());
         if (pursuer != null && ally != null) {
            return NoelleSkillRules.bearing(pursuer[0], pursuer[2], ally[0], ally[2]);
         }
      }

      return cueDir(cue);
   }

   private static double[] cueBasePos(@Nullable SkillCueState cue, double tick, CloverMoveMotion.Context c) {
      return cue != null && "true".equalsIgnoreCase(cue.text("fixed", ""))
         ? new double[]{cue.pos().x, cue.pos().y, cue.pos().z}
         : c.anchor("target_feet", tick);
   }

   private static NoelleWaterballMotion.Sight sight(CloverMoveMotion.Context c) {
      Vec3 eye = vec(c.anchor("eye", c.beat("travel")));
      Vec3 forward = target(c).subtract(eye).normalize();
      Vec3 right = right(forward);
      return new NoelleWaterballMotion.Sight(eye, forward, right, right.cross(forward).scale(-1.0));
   }

   private static Vec3 held(CloverMoveMotion.Context c, double tick) {
      CloverMoveCore.Frame r = c.frame("hand", tick);
      CloverMoveCore.Frame l = c.frame("offhand", tick);
      Vec3 mid = vec(r.at()).add(vec(l.at())).scale(0.5);
      Vec3 p = mid.subtract(vec(r.up()).add(vec(l.up())).normalize().scale(0.6));
      if (!c.env().firstPerson()) {
         return p;
      } else {
         NoelleWaterballMotion.Sight s = sight(c);
         return p.add(s.right.scale(1.2)).add(s.down.scale(0.3)).add(s.forward.scale(0.5));
      }
   }

   private static Vec3 end(CloverMoveMotion.Context c, Vec3 a, double skin) {
      Vec3 d = target(c).subtract(a);
      return a.add(d.normalize().scale(Math.max(0.0, d.length() - skin)));
   }

   private static double ease(double f) {
      double x = Math.clamp(f, 0.0, 1.0);
      return x * x * (3.0 - 2.0 * x);
   }

   private static Vec3 flight(CloverMoveMotion.Context c, double u) {
      Vec3 a = held(c, c.beat("travel"));
      if (c.env().firstPerson()) {
         NoelleWaterballMotion.Sight s = sight(c);
         Vec3 offset = a.subtract(s.eye);
         double fa = offset.dot(s.forward);
         double fb = end(c, s.eye, 1.0).subtract(s.eye).dot(s.forward);
         double k = u < 0.75 ? 1.0 : 1.0 - Math.pow((u - 0.75) / 0.25, 4.0);
         double startSide = offset.dot(s.right);
         double side = (startSide + (1.7 - startSide) * ease(u / 0.3)) * k;
         double down = offset.dot(s.down) * (1.0 - ease(u / 0.5)) * k;
         return s.eye.add(s.forward.scale(fa + (fb - fa) * u)).add(s.right.scale(side)).add(s.down.scale(down));
      } else {
         Vec3 b = end(c, a, 1.0);
         Vec3 d = b.subtract(a);
         double flat = d.horizontalDistance();
         if (flat == 0.0) {
            flat = 1.0;
         }

         double lob = Math.min(0.6, 0.045 * flat) * Math.sin(Math.PI * u);
         double swing = Math.min(0.6, 0.05 * flat) * Math.sin((Math.PI * 2) * u) * (1.0 - u) * (1.0 - u) * 2.0;
         return a.add(d.scale(u)).add(-d.z / flat * swing, lob, d.x / flat * swing);
      }
   }

   private static double effectiveImpact(CloverMoveMotion.Context c) {
      double travel = c.beat("travel");
      double impact = c.beat("impact");
      return travel + (impact - travel) / NoelleSkillRules.waterballSpeedMultiplier(c.skills());
   }

   private static double u(CloverMoveMotion.Context c, double tick) {
      double travel = c.beat("travel");
      return (tick - travel) / (effectiveImpact(c) - travel);
   }

   private static Vec3 skin(CloverMoveMotion.Context c, double tick, double angle, double out, double behind) {
      double age = tick - c.beat("travel");
      if (!(age < 0.5) && !(tick > effectiveImpact(c))) {
         double u = u(c, tick);
         double swell = Math.clamp(age / 3.0, 0.0, 1.0);
         double radius = 1.1 * (1.0 - 0.5 * (1.0 - swell) * (1.0 - swell));
         Vec3 p = flight(c, u);
         Vec3 forward = p.subtract(flight(c, u - 0.02)).normalize();
         Vec3 right = right(forward);
         Vec3 up = right.cross(forward);
         return p.add(right.scale(radius * out * Math.cos(angle))).add(up.scale(radius * out * Math.sin(angle))).subtract(forward.scale(radius * behind));
      } else {
         return null;
      }
   }

   private static double floor(CloverMoveMotion.Context c, Vec3 p) {
      return c.env().groundY(p.x, p.z, c.anchor("target_feet", c.beat("impact"))[1]);
   }

   private static Vec3 gob(CloverMoveMotion.Context c, double tick) {
      int k = (int)c.params().num("k", 0.0);
      double travel = c.beat("travel");
      double impact = effectiveImpact(c);
      double at = travel + 1.5 + 1.6 * k;
      double age = tick - at;
      if (!(age < 0.0) && !(at >= impact)) {
         double u = u(c, at);
         Vec3 p = flight(c, u);
         Vec3 speed = p.subtract(flight(c, u - 0.02)).scale(0.3 / (0.02 * (impact - travel)));
         Vec3 out = p.add(speed.add(k % 2 == 1 ? 0.03 : -0.03, 0.04, 0.0).scale(age)).add(0.0, -0.0225 * age * age, 0.0);
         return out.y < floor(c, out) ? null : out;
      } else {
         return null;
      }
   }

   private static Vec3 groundPoint(CloverMoveMotion.Context c) {
      Vec3 p = end(c, held(c, c.beat("travel")), 0.45);
      double ground = floor(c, p);
      double feet = c.anchor("target_feet", c.beat("impact"))[1];
      return Double.isFinite(ground) && !(feet - ground > 0.75) ? new Vec3(p.x, ground, p.z) : null;
   }

   @Nullable
   private static double[] sharpSprayPoint(CloverMoveMotion.Context c, boolean onGround) {
      SkillCueState cue = c.kitInstance();
      if (cue == null) {
         return onGround ? coords(groundPoint(c)) : coords(end(c, held(c, c.beat("travel")), 0.45));
      } else {
         double[] dir = cueDir(cue);
         double x = cue.pos().x + dir[0] * 0.45;
         double z = cue.pos().z + dir[2] * 0.45;
         if (!onGround) {
            return new double[]{x, cue.pos().y + 1.2, z};
         } else {
            double ground = c.env().groundY(x, z, cue.pos().y);
            return Double.isFinite(ground) && !(cue.pos().y - ground > 0.75) ? new double[]{x, ground, z} : null;
         }
      }
   }

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      double tick = c.start() + t;
      double travel = c.beat("travel");
      double impact = effectiveImpact(c);
      if (fn.startsWith("shed")) {
         int i = Integer.parseInt(fn.substring(4));
         double sample = tick - i % 3 / 3.0;
         return coords(skin(c, sample, (Math.PI * 2) * (i / 3) / 4.0 + 0.33 * (sample - travel), 0.84, 0.8));
      } else if (fn.startsWith("back")) {
         return coords(skin(c, tick - Integer.parseInt(fn.substring(4)) / 4.0, 0.0, 0.0, 0.6));
      } else {
         boolean focused = NoelleSkillRules.active(c.skills(), "sharp_centre");
         SkillCueState cue = c.kitInstance();

         return switch (fn) {
            case "ball" -> coords(tick <= travel ? held(c, tick) : flight(c, Math.min(1.0, u(c, tick))));
            case "launch" -> {
               Vec3 a = held(c, travel);
               yield coords(a.add(end(c, a, 1.0).subtract(a).normalize().scale(0.01 * t)));
            }
            case "hit" -> coords(tick < impact ? null : end(c, held(c, travel), 0.45));
            case "unfocusedHit" -> focused ? null : coords(tick < impact ? null : end(c, held(c, travel), 0.45));
            case "sharpSprayHit" -> sharpSprayPoint(c, false);
            case "gob" -> coords(gob(c, tick));
            case "ground" -> coords(groundPoint(c));
            case "unfocusedGround" -> focused ? null : coords(groundPoint(c));
            case "sharpSprayGround" -> sharpSprayPoint(c, true);
            case "streak" -> {
               Vec3 p = skin(c, tick - 7.0, 0.0, 0.0, 0.0);
               if (p == null) {
                  yield null;
               } else {
                  double ground = floor(c, p);
                  yield !Double.isFinite(ground) ? null : coords(new Vec3(p.x, ground, p.z));
               }
            }
            case "skillPoint" -> {
               double[] pos = cueBasePos(cue, tick, c);
               double[] dir = cueDir(cue);
               double[] pt = NoelleSkillRules.skillPoint(pos, dir, c.params().num("forward", 0.0), c.params().num("right", 0.0), c.params().num("height", 0.0));
               if (cue != null && ("drench_crown".equals(cue.kind()) || "purify".equals(cue.kind()))) {
                  double ground = c.env().groundY(pt[0], pt[2], pos[1] - 0.1);
                  if (Double.isFinite(ground)) {
                     pt[1] = ground + c.params().num("height", 0.0);
                  }
               }

               yield pt;
            }
            case "skillFacing" -> cue != null ? incidentDirection(cue, c) : new double[]{0.0, 0.0, -1.0};
            default -> throw new IllegalArgumentException("Unknown Noelle Waterball path " + fn);
         };
      }
   }

   @Override
   public double scale(String fn, double t, CloverMoveMotion.Context c) {
      SkillCueState cue = c.kitInstance();
      double duration = cueDuration(cue, c);
      double tail = c.params().num("tailTicks", 6.0);
      String kind = cue == null ? null : cue.kind();

      return switch (fn) {
         case "skillTailScale" -> NoelleSkillRules.skillTailScale(t, duration, tail);
         case "precisionRingScale" -> NoelleSkillRules.precisionRingScale(t, duration, tail, kind);
         case "precisionCoreScale" -> NoelleSkillRules.precisionCoreScale(kind);
         case "drenchRingScale" -> {
            double authored = c.params().num("ringRadius", 0.0);
            yield NoelleSkillRules.drenchRingScale(cue != null ? cue.number("radius", authored) : authored, authored);
         }
         default -> throw new IllegalArgumentException("Unknown Noelle Waterball scale " + fn);
      };
   }

   private record Sight(Vec3 eye, Vec3 forward, Vec3 right, Vec3 down) {
   }
}
