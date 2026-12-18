package com.blockclover.ceremony;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class CeremonySite {
   private static final JsonObject DATA = load();
   private static final Vec3 ORIGIN = point(DATA.get("origin"));
   private static final int TURNS = DATA.get("turns").getAsInt();
   public static final Vec3 DOOR = toWorld(point(DATA.get("door")));
   public static final Vec3 TALKER = toWorld(point(DATA.get("talker")));
   public static final Vec3 MARK = toWorld(point(DATA.get("mark")));
   public static final int CANDIDATE_TICKS = DATA.get("candidateTicks").getAsInt();
   public static final int ANTICIPATION_TICKS = DATA.get("anticipationTicks").getAsInt();

   private CeremonySite() {
   }

   private static JsonObject load() {
      try {
         JsonObject var2;
         try (
            InputStream in = Objects.requireNonNull(CeremonySite.class.getResourceAsStream("/blockclover/ceremony/hage_progression.json"));
            InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
         ) {
            var2 = JsonParser.parseReader(reader).getAsJsonObject();
         }

         return var2;
      } catch (IOException var8) {
         throw new UncheckedIOException(var8);
      }
   }

   private static Vec3 point(JsonElement element) {
      JsonArray xyz = element.getAsJsonArray();
      return new Vec3(xyz.get(0).getAsDouble(), xyz.get(1).getAsDouble(), xyz.get(2).getAsDouble());
   }

   public static int receiptTicks(int leaf) {
      return outcome(leaf).get("receipt").getAsInt();
   }

   public static int durationTicks(int leaf) {
      return outcome(leaf).get("end").getAsInt();
   }

   private static JsonObject outcome(int leaf) {
      if (!CeremonyProgress.validLeaf(leaf)) {
         throw new IllegalArgumentException("Invalid ceremony outcome " + leaf);
      } else {
         return DATA.getAsJsonObject("outcomes").getAsJsonObject(Integer.toString(leaf));
      }
   }

   private static Vec3 rotate(Vec3 v, int turns) {
      return switch (turns & 3) {
         case 1 -> new Vec3(-v.z, v.y, v.x);
         case 2 -> new Vec3(-v.x, v.y, -v.z);
         case 3 -> new Vec3(v.z, v.y, -v.x);
         default -> v;
      };
   }

   public static Vec3 worldDirection(Vec3 localDirection) {
      return rotate(localDirection, TURNS);
   }

   public static Vec3 localDirection(Vec3 worldDirection) {
      return rotate(worldDirection, -TURNS);
   }

   public static Vec3 toWorld(Vec3 local) {
      return ORIGIN.add(worldDirection(local));
   }

   public static Vec3 toLocal(Vec3 world) {
      return localDirection(world.subtract(ORIGIN));
   }

   public static double localYaw(float worldYaw) {
      return Math.toRadians(Mth.wrapDegrees(180 + 90 * TURNS - worldYaw));
   }

   public static boolean inHall(Vec3 world) {
      Vec3 p = toLocal(world);
      if (!(p.y < 2.5) && !(p.y > 98.0)) {
         double dx = p.x - 23.5;
         double dz = p.z - 23.5;
         return dx * dx + dz * dz < 400.0 || Math.abs(dx) < 3.0 && dz >= 18.0 && dz <= 25.5 && p.y < 8.0;
      } else {
         return false;
      }
   }

   public static boolean insideCeremonyDoors(Vec3 world) {
      return inHall(world) && toLocal(world).z < toLocal(DOOR).z + 1.0;
   }

   public static boolean near(Vec3 feet, Vec3 mark, double radius) {
      double dx = feet.x - mark.x;
      double dz = feet.z - mark.z;
      return Math.abs(feet.y - mark.y) <= 0.65 && dx * dx + dz * dz <= radius * radius;
   }
}
