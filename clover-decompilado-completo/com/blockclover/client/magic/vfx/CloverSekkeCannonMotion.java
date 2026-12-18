package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.network.CloverSekkeEventPayload;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import net.minecraft.world.phys.Vec3;

final class CloverSekkeCannonMotion {
   private static final CloverSekkeCannonMotion.Lobes ART = load();

   private static CloverSekkeCannonMotion.Lobes load() {
      InputStream stream = CloverSekkeCannonMotion.class.getResourceAsStream("/assets/blockclover/vfx_models/moves/sekke_magnum_cannonball/landing_lobes.json");

      try {
         CloverSekkeCannonMotion.Lobes var2;
         try (InputStreamReader r = new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8)) {
            var2 = (CloverSekkeCannonMotion.Lobes)new Gson().fromJson(r, CloverSekkeCannonMotion.Lobes.class);
         }

         return var2;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   private CloverSekkeCannonMotion() {
   }

   static boolean isLanding(CloverMoveDef.Layer l) {
      String id = l.id();
      return id.startsWith("sekcbshot_hit")
         || id.startsWith("sekcbshot_ground")
         || id.startsWith("sekcbshot_debris")
         || id.startsWith("sekcbmiss_")
         || id.startsWith("dent_")
         || id.equals("sekcbshot_shards")
         || id.equals("sekcbshot_hang")
         || id.equals("sekcbshot_bits")
         || id.equals("sekcbshot_crown")
         || id.equals("hit_flash");
   }

   static boolean terminal(CloverSekkeEventPayload e) {
      return e.event().equals("body") || e.event().equals("ground");
   }

   static boolean serves(CloverMoveDef.Layer layer, CloverSekkeEventPayload e) {
      boolean body = e.event().equals("body");
      String id = layer.id();
      if (id.equals("hit_flash")) {
         return e.index() == 7;
      } else if (!body || !id.startsWith("sekcbshot_ground") && !id.startsWith("sekcbmiss_")) {
         if (body || !id.startsWith("sekcbshot_hit") && !id.startsWith("sekcbshot_debris")) {
            CloverMoveDef.Params p = layer.params();
            if (!p.json().has("shots")) {
               return true;
            } else {
               for (JsonElement shot : p.json().getAsJsonArray("shots").get((int)p.num("k", 0.0)).getAsJsonArray()) {
                  if (shot.getAsInt() == e.index()) {
                     return true;
                  }
               }

               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   static int nominal(CloverSekkeEventPayload e) {
      CloverSekkeCannonMotion.Shot s = ART.VOLLEY[e.index()];
      return 46 + (e.event().equals("body") ? s.hit() : s.land());
   }

   private static int age(CloverSekkeEventPayload e) {
      return (int)(e.tick() - e.start());
   }

   private static double[] xyz(Vec3 v) {
      return new double[]{v.x, v.y, v.z};
   }

   private static Vec3 local(CloverCastRig rig, Vec3 world) {
      double[] a = rig.toLab(world);
      return new Vec3(a[0], a[1], a[2]);
   }

   static Vec3 projectile(int shot, double tick, List<CloverSekkeEventPayload> events) {
      CloverSekkeEventPayload plan = null;

      for (CloverSekkeEventPayload e : events) {
         if (e.index() == shot && !(age(e) > tick + 1.0E-7)) {
            if (terminal(e)) {
               return null;
            }

            if (e.event().equals("fire") || e.event().equals("steer")) {
               plan = e;
            }
         }
      }

      if (plan != null && !plan.path().isEmpty()) {
         double t = Math.clamp(tick - age(plan), 0.0, plan.path().size() - 1.0);
         int k = (int)t;
         return plan.path().get(k).lerp(plan.path().get(Math.min(k + 1, plan.path().size() - 1)), t - k);
      } else {
         return null;
      }
   }

   static double[] flight(String fn, double tick, CloverMoveMotion.Context ctx, CloverCastRig rig, List<CloverSekkeEventPayload> events) {
      boolean ball = fn.equals("shot") || fn.equals("wake");
      int n = ball ? (int)ctx.params().num("k", 0.0) : fn.charAt(fn.length() - 1) - '0';
      int k = (int)Math.ceil(tick - 1.0E-6);
      Vec3 p = projectile(n, ball ? tick : k, events);
      if (p == null) {
         return null;
      } else {
         CloverSekkeEventPayload fire = events.stream().filter(e -> e.index() == n && e.event().equals("fire")).findFirst().orElse(null);
         if (fire == null) {
            return null;
         } else if (ball) {
            return fn.equals("wake") && p.distanceTo(fire.pos()) < 1.1 ? null : rig.toLab(p);
         } else {
            boolean ride = fn.startsWith("ride");
            boolean peel = fn.startsWith("peel");
            double keep = ride ? 1.0 : (peel ? (n % 2 == 1 ? 0.45 : 0.55) : 0.14);
            int m = (int)Math.round((k - tick) * 8192.0);
            if (m == 0) {
               return xyz(local(rig, p).scale(keep));
            } else {
               double t = Math.max((double)age(fire), tick);
               Vec3 center = projectile(n, t, events);
               if (center == null) {
                  return null;
               } else {
                  Vec3 earlier = projectile(n, Math.max((double)age(fire), t - 0.05), events);
                  Vec3 direction = earlier != null && !(earlier.distanceToSqr(center) < 1.0E-10) ? center.subtract(earlier).normalize() : fire.direction();
                  Vec3 d = local(rig, center.add(direction)).subtract(local(rig, center)).normalize();
                  Vec3 x = new Vec3(-d.z, 0.0, d.x).normalize();
                  Vec3 y = x.cross(d);
                  int seed = k * 64 + (ride ? 44 : (peel ? 28 : 36)) + n;
                  double a = (Math.PI * 2) * CloverMoveCore.hash01(m, seed, 1);
                  double h = CloverMoveCore.hash01(m, seed, 2);
                  double c = ride ? 1.0 - 2.0 * h : 0.15 + 0.85 * h;
                  double radius = ride ? 0.34 : (peel ? 0.32 : 0.3);
                  double q = Math.sqrt(1.0 - c * c) * radius;
                  return xyz(local(rig, center).add(x.scale(Math.cos(a) * q)).add(y.scale(Math.sin(a) * q)).subtract(d.scale(c * radius)));
               }
            }
         }
      }
   }

   record Landing(CloverSekkeEventPayload event, Vec3 at, Vec3 feet, Vec3 way, Vec3 d, Vec3 x, Vec3 y, double speed) {
      static CloverSekkeCannonMotion.Landing of(CloverSekkeEventPayload e, CloverCastRig rig, List<CloverSekkeEventPayload> list) {
         Vec3 at = CloverSekkeCannonMotion.local(rig, e.pos());
         Vec3 way = CloverSekkeCannonMotion.local(rig, e.pos().add(e.direction())).subtract(at).normalize();
         double y = rig.groundY(at.x, at.z, at.y);
         Vec3 feet = new Vec3(at.x, Double.isFinite(y) ? y : at.y, at.z);
         Vec3 d = e.event().equals("body") ? way : new Vec3(way.x, 0.0, way.z).normalize();
         if (d.lengthSqr() < 1.0E-8) {
            d = new Vec3(0.0, 0.0, -1.0);
         }

         Vec3 x = new Vec3(-d.z, 0.0, d.x).normalize();
         Vec3 before = CloverSekkeCannonMotion.projectile(e.index(), CloverSekkeCannonMotion.age(e) - 1, list);
         double speed = before == null ? 1.0 : Math.clamp(before.distanceTo(e.pos()), 0.15, 2.5);
         return new CloverSekkeCannonMotion.Landing(e, at, feet, way, d, x, x.cross(d), speed);
      }

      double[] path(String fn, double tick, CloverMoveMotion.Context ctx) {
         int n = this.event.index();
         int when = CloverSekkeCannonMotion.nominal(this.event);
         boolean body = this.event.event().equals("body");
         if (!ctx.params().json().has("life") || !(tick < when) && !(tick >= when + ctx.params().num("life", 0.0))) {
            switch (fn) {
               case "hitAt":
               case "lastEnd":
                  return CloverSekkeCannonMotion.xyz(this.at);
               case "hitFeet":
               case "missAt":
                  return CloverSekkeCannonMotion.xyz(this.feet);
               case "endFeet":
                  return CloverSekkeCannonMotion.xyz(this.feet.add(0.0, 0.02 + 0.004 * n, 0.0));
               case "hitDir":
               case "missDir":
                  return CloverSekkeCannonMotion.xyz(this.way);
               case "hitYaw":
               case "missYaw":
               case "endYaw":
                  return new double[]{this.d.x, 0.0, this.d.z};
               default:
                  int firstDigit = fn.length() - 1;

                  while (firstDigit >= 0 && Character.isDigit(fn.charAt(firstDigit))) {
                     firstDigit--;
                  }

                  if (firstDigit == fn.length() - 1) {
                     return null;
                  } else {
                     int j = Integer.parseInt(fn.substring(firstDigit + 1));
                     String kind = fn.substring(0, firstDigit + 1);
                     boolean ring = kind.equals("miss") || kind.equals("end");
                     int birth = ring ? when : (body && n == 7 ? when + 1 : when);
                     int k = ring ? (int)Math.floor(tick + 1.0E-9) : (int)Math.ceil(tick - 1.0E-6);
                     int relative = birth - 46;
                     int count = 0;
                     int slot = -1;

                     for (int i = 0; i < CloverSekkeCannonMotion.ART.VOLLEY.length; i++) {
                        CloverSekkeCannonMotion.Shot shot = CloverSekkeCannonMotion.ART.VOLLEY[i];
                        if (shot.hit() == relative || shot.land() == relative) {
                           if (i == n) {
                              slot = count;
                           }

                           count++;
                        }
                     }

                     if (slot < 0 || j % count != slot) {
                        return null;
                     } else if (ring) {
                        return k == birth ? CloverSekkeCannonMotion.xyz(this.feet) : null;
                     } else if (k == birth - 1 && Math.abs(tick - k) < 1.0E-6) {
                        return new double[3];
                     } else if (k != birth) {
                        return null;
                     } else {
                        boolean low = false;
                        int salt;
                        double[][] table;
                        int anchors;
                        switch (kind) {
                           case "fan":
                              table = body ? CloverSekkeCannonMotion.ART.FAN : CloverSekkeCannonMotion.ART.M_FAN;
                              anchors = 18;
                              salt = 52;
                              break;
                           case "hang":
                              table = body ? CloverSekkeCannonMotion.ART.HANG : CloverSekkeCannonMotion.ART.M_HANG;
                              anchors = 12;
                              salt = 72;
                              break;
                           case "skip":
                              table = body ? CloverSekkeCannonMotion.ART.SKIP : CloverSekkeCannonMotion.ART.M_SKIP;
                              anchors = 12;
                              salt = 86;
                              low = true;
                              break;
                           case "puff":
                              if (body) {
                                 return null;
                              }

                              table = CloverSekkeCannonMotion.ART.M_DUST;
                              anchors = 9;
                              salt = 98;
                              low = true;
                              break;
                           default:
                              return null;
                        }

                        int q = j / count;
                        double[] row = table[((int)Math.floor(q * Math.max(1.0, (double)(table.length * count) / anchors)) + n) % table.length];
                        double flat = this.way.horizontalDistance();
                        Vec3 direction = this.x
                           .scale((n % 2 == 1 ? -1 : 1) * row[0])
                           .add(this.y.scale(row[1] * (body ? 1.0 : 1.8 - 0.8 * flat)))
                           .add(this.d.scale(row[2] * (body ? 1.0 : flat + (1.0 - flat) * (q % 2 == 1 ? -1 : 1))))
                           .normalize();
                        double velocity = row[3] * CloverSekkeCannonMotion.ART.BIG[n] * (body ? 1.0 : Math.min(1.4, 0.75 + 0.5 * this.speed));
                        int m = (int)Math.round((k - tick) * 8192.0);
                        int seed = k * 64 + salt + j;
                        if (m == 0) {
                           return CloverSekkeCannonMotion.xyz(direction.scale(velocity));
                        } else {
                           double far = 0.12 + 0.9 * velocity * CloverMoveCore.hash01(m, seed, 1);
                           double a = (Math.PI * 2) * CloverMoveCore.hash01(m, seed, 3);
                           double c = 2.0 * CloverMoveCore.hash01(m, seed, 2) - 1.0;
                           double radial = Math.sqrt(1.0 - c * c);
                           double r = 0.05 + 0.35 * far * CloverMoveCore.hash01(m, seed, 4);
                           Vec3 p = (!low && body ? this.at : this.feet.add(0.0, 0.08, 0.0))
                              .add(direction.scale(far))
                              .add(radial * Math.cos(a) * r, c * r, radial * Math.sin(a) * r);
                           return new double[]{p.x, Math.max(this.feet.y + 0.05, p.y), p.z};
                        }
                     }
                  }
            }
         } else {
            return null;
         }
      }
   }

   private record Lobes(
      double[][] FAN,
      double[][] HANG,
      double[][] SKIP,
      double[][] M_FAN,
      double[][] M_SKIP,
      double[][] M_HANG,
      double[][] M_DUST,
      double[] BIG,
      CloverSekkeCannonMotion.Shot[] VOLLEY
   ) {
   }

   private record Shot(int hit, int land) {
   }
}
