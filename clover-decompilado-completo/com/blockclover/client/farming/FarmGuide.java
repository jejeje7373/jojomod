package com.blockclover.client.farming;

import com.blockclover.farming.FarmSites;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class FarmGuide {
   private static final List<FarmGuide.Field> FIELDS = new ArrayList<>();
   private static final FarmWalkSurface SURFACE;
   private static List<Vec3> route;
   private static int index;
   private static boolean following;
   private static Vec3 lastPlan;

   private FarmGuide() {
   }

   public static List<Vec3> walkingPath(Vec3 from, Vec3 to) {
      return SURFACE.between(from, to);
   }

   @Nullable
   static FarmSites.Row row(Vec3 feet) {
      FarmGuide.Field inside = null;

      for (FarmGuide.Field f : FIELDS) {
         if (f.contains(feet, 0)) {
            inside = f;
            break;
         }
      }

      FarmSites.Row closest = null;
      double best = Double.POSITIVE_INFINITY;

      for (FarmSites.Row r : FarmSites.rows()) {
         if ((inside == null || r.site().equals(inside.id))
            && (inside != null || !FIELDS.stream().noneMatch(fx -> fx.id.equals(r.site()) && fx.contains(feet, 3)))) {
            double d = r.work().get(1).distanceToSqr(feet);
            if (d < best && Math.abs(r.work().get(1).y - feet.y) < 12.0) {
               closest = r;
               best = d;
            }
         }
      }

      return closest;
   }

   static boolean active() {
      return following;
   }

   static boolean hasPath() {
      return !route.isEmpty();
   }

   static void stop() {
      following = false;
      route = List.of();
      index = 0;
   }

   static void start(Vec3 feet) {
      following = true;
      lastPlan = feet;
      route = SURFACE.route(feet, FarmSites.STAND);
      index = 0;
   }

   static void update(Vec3 feet) {
      if (active()) {
         if (feet.distanceToSqr(FarmSites.STAND) < 5.0) {
            stop();
         } else if (!hasPath()) {
            if (lastPlan.distanceToSqr(feet) > 49.0) {
               start(feet);
            }
         } else {
            double distance;
            for (distance = feet.distanceToSqr(route.get(index)); index + 1 < route.size(); index++) {
               double ahead = feet.distanceToSqr(route.get(index + 1));
               if (ahead >= distance) {
                  break;
               }

               distance = ahead;
            }

            if (distance > 49.0 && lastPlan.distanceToSqr(feet) > 49.0) {
               lastPlan = feet;
               List<Vec3> alternate = SURFACE.route(feet, FarmSites.STAND);
               if (!alternate.isEmpty()) {
                  route = alternate;
                  index = 0;
               }
            }
         }
      }
   }

   static int remaining(Vec3 pos) {
      return (int)Math.ceil(route.get(index).distanceTo(pos)) + route.size() - index - 1;
   }

   static Vec3 mark(Vec3 feet) {
      if (!hasPath()) {
         return FarmSites.STAND;
      } else {
         Vec3 nearest = route.get(index);
         if (index == route.size() - 1) {
            return nearest;
         } else {
            Vec3 ahead = route.get(index + 1);
            int i = index + 1;
            double dx = ahead.x - nearest.x;
            double dz = ahead.z - nearest.z;

            while (i < Math.min(route.size() - 1, index + 3) && route.get(i + 1).x - route.get(i).x == dx && route.get(i + 1).z - route.get(i).z == dz) {
               i++;
            }

            return route.get(i);
         }
      }
   }

   static {
      try (InputStreamReader reader = new InputStreamReader(
            Objects.requireNonNull(FarmGuide.class.getResourceAsStream("/assets/blockclover/farming/stove_routes.json")), StandardCharsets.UTF_8
         )) {
         JsonObject data = JsonParser.parseReader(reader).getAsJsonObject();

         for (JsonElement element : data.getAsJsonArray("fields")) {
            JsonObject f = element.getAsJsonObject();
            FIELDS.add(
               new FarmGuide.Field(f.get("id").getAsString(), f.get("x0").getAsInt(), f.get("z0").getAsInt(), f.get("x1").getAsInt(), f.get("z1").getAsInt())
            );
         }

         SURFACE = new FarmWalkSurface(data);
      } catch (Exception var7) {
         throw new IllegalStateException("Could not read the Hage walking routes", var7);
      }

      route = List.of();
      lastPlan = Vec3.ZERO;
   }

   private record Field(String id, int x0, int z0, int x1, int z1) {
      boolean contains(Vec3 pos, int margin) {
         return pos.x >= this.x0 - margin && pos.x < this.x1 + 1 + margin && pos.z >= this.z0 - margin && pos.z < this.z1 + 1 + margin;
      }
   }
}
