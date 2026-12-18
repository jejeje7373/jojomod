package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;
import net.minecraft.world.phys.Vec3;

final class HeathHailMotion {
   private HeathHailMotion() {
   }

   static Vec3 point(String fn, double tick, CloverMoveMotion.Context c, Vec3 feet) {
      boolean air = fn.startsWith("air");
      boolean wake = fn.startsWith("wake");
      int i = !air && !wake ? (int)c.params().num("i", 0.0) : Integer.parseInt(fn.substring(air ? 3 : 4));
      double form = c.beat("release") + 7.0 + 1.1 * i;
      double wave = 0.6 * (i * 5 % 14);
      double go = c.beat("travel") + wave;
      double land = c.beat("impact") + wave;
      if ((!air || !(tick < form - 7.0) && !(tick >= form + 2.0)) && (!fn.equals("hail") || !(tick < form))) {
         double u = (tick - go) / Math.max(1.0, land - go) - 0.25;
         if (!wake || !(u < 0.0) && !(u > 1.0)) {
            double az = 0.5 + i * 2.39996;
            double el = Math.toRadians(20.0 + 38.0 * HeathIceMotion.fract(i * 0.61803));
            double ca = Math.cos(az);
            double sa = Math.sin(az);
            double r = Math.min(7.6, Math.max(3.0, c.targetDistance() - 1.5)) * (0.86 + 0.14 * HeathIceMotion.fract(i * 0.37));
            double stick = 1.15 + 0.75 * HeathIceMotion.fract(i * 0.29);
            double tip = i % 3 == 2 ? 1.45 : 2.6;
            Vec3 hang = feet.add(r * Math.cos(el) * ca, 1.5 + r * Math.sin(el), r * Math.cos(el) * sa);
            Vec3 g = feet.add(stick * ca, 0.0, stick * sa);
            g = new Vec3(g.x, c.env().groundY(g.x, g.z, g.y), g.z);
            Vec3 d = g.subtract(hang).normalize();
            Vec3 rest = g.subtract(d.scale(tip - 0.45));
            Vec3 back = hang.subtract(d.scale(0.45));
            if (air) {
               return hang.add(d.scale((tip - 0.7) / 2.0 - 0.55));
            } else {
               double phase = HeathIceMotion.fract(i * 0.61803);
               if (wake) {
                  double a = (Math.PI * 2) * ((1.3 + 0.6 * HeathIceMotion.fract(i * 0.53)) * u + phase);
                  double curl = 0.13 * Math.sin(Math.PI * u);
                  double side = curl * Math.cos(a);
                  return back.lerp(rest, u).add(-sa * side, curl * Math.sin(a), ca * side);
               } else {
                  double q = HeathIceMotion.clamp((go - tick) / 2.5);
                  double w = HeathIceMotion.clamp((tick - form) / 3.0) * q;
                  double period = 7.0 + 2.0 * HeathIceMotion.fract(i * 0.47);
                  if (fn.equals("tilt")) {
                     if (!(tick < form) && !(tick >= go)) {
                        double b = (Math.PI * 2) * (tick / (1.3 * period) + 5.0 * phase);
                        return d.add(0.08 * w * Math.sin(b), 0.05 * w * Math.sin(1.3 * b + 2.0), 0.08 * w * Math.cos(b));
                     } else {
                        return d;
                     }
                  } else if (tick <= go) {
                     double k = 0.55 * (1.0 - (tick - form) / Math.max(1.0, go - form)) + 0.45 * Math.sin((Math.PI / 2) * (1.0 - q));
                     double a = (Math.PI * 2) * (tick / period + phase);
                     double bob = 0.32 * w * (Math.sin(a) + 0.25 * Math.sin(2.0 * a + 1.0));
                     double drift = 0.09 * w * Math.sin((Math.PI * 2) * (tick / (1.6 * period) + 3.0 * phase));
                     return hang.subtract(d.scale(k)).add(-sa * drift, bob, ca * drift);
                  } else {
                     double flight = HeathIceMotion.clamp((tick - go) / Math.max(1.0, land - go));
                     return back.lerp(rest, flight * flight);
                  }
               }
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }
}
