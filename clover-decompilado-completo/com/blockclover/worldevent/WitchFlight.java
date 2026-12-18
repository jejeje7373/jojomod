package com.blockclover.worldevent;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

public final class WitchFlight {
   private static final WitchFlight.Rules RULES = load();
   public static final double ASH_RADIUS = RULES.ashRadius;
   public static final double THREAD_RADIUS = RULES.threadRadius;
   public static final int ASH_WINDUP = RULES.ashWindup;
   public static final int THREAD_WINDUP = RULES.threadWindup;
   public static final int RAKE_WINDUP = RULES.rakeWindup;
   public static final int RESUME = 8;

   private WitchFlight() {
   }

   static int landEnd() {
      return RULES.landEnd;
   }

   private static WitchFlight.Rules load() {
      try {
         WitchFlight.Rules var1;
         try (InputStreamReader reader = new InputStreamReader(
               Objects.requireNonNull(WitchFlight.class.getResourceAsStream("/assets/blockclover/world_event/witch_raid.json")), StandardCharsets.UTF_8
            )) {
            var1 = (WitchFlight.Rules)new Gson().fromJson(reader, WitchFlight.Rules.class);
         }

         return var1;
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }
   }

   public static boolean ashVolley(int lane, int age) {
      return age >= 0 && age % RULES.cycleTicks == Math.floorMod(RULES.ashStart + Math.floorDiv(lane, 2) * 23, RULES.cycleTicks);
   }

   public static boolean threadSnap(int lane, int age) {
      return age >= 0 && age < RULES.landEnd && age % RULES.cycleTicks == Math.floorMod(RULES.threadStart + Math.floorDiv(lane, 2) * 23, RULES.cycleTicks);
   }

   public static double age(double now, long start, long holdStart, int holdTicks) {
      if (holdStart >= 0L && !(now <= holdStart)) {
         double held = holdStart - start;
         double resumed = now - holdStart - holdTicks;
         if (resumed <= 0.0) {
            return held;
         } else if (resumed >= 8.0) {
            return held + resumed - 4.0;
         } else {
            double u = resumed / 8.0;
            return held + 8.0 * (u * u * u - u * u * u * u / 2.0);
         }
      } else {
         return now - start;
      }
   }

   public static WitchFlight.Sample sample(int lane, double age) {
      WitchFlight.Position now = position(lane, age);
      double t = lane % 2 != 0 ? Math.min(age, (double)RULES.landEnd) : age;
      WitchFlight.Position previous = position(lane, t - 0.1);
      float yaw = (float)Math.toDegrees(Math.atan2(previous.x - now.x, now.z - previous.z));
      return new WitchFlight.Sample(now.x, now.altitude, now.z, yaw, (float)now.bank, now.mounted, now.landing);
   }

   private static WitchFlight.Position position(int lane, double age) {
      double seed = lane * 2.39996323;
      boolean lands = lane % 2 != 0;
      double landing = lands ? smooth((age - RULES.landStart) / (RULES.landEnd - RULES.landStart)) : 0.0;
      double t = lands ? Math.min(age, (double)RULES.landEnd) : age;
      double phase = t * 2.0 * Math.PI / (151 + Math.abs(lane % 5) * 8) + seed;
      double radius = 6.8 + 2.8 * Math.sin(phase * 0.54 + seed) + Math.sin(phase * 1.41);
      double dive = smooth((Math.cos(phase * 1.1 + seed) - 0.1) / 0.77);
      return new WitchFlight.Position(
         Math.cos(phase) * radius,
         Math.sin(phase) * (7.8 + 2.0 * Math.cos(phase * 0.68 + seed)),
         (0.65 + (1.0 - dive) * (3.6 + 0.7 * Math.cos(phase * 0.77))) * (1.0 - landing),
         (12.0 * Math.cos(phase * 0.83) + 11.0 * Math.sin(phase * 1.6)) * (1.0 - landing),
         !lands || age < RULES.landEnd,
         landing
      );
   }

   private static double smooth(double u) {
      double v = Math.clamp(u, 0.0, 1.0);
      return v * v * (3.0 - 2.0 * v);
   }

   private record Position(double x, double z, double altitude, double bank, boolean mounted, double landing) {
   }

   private record Rules(
      int cycleTicks,
      int ashStart,
      int ashWindup,
      double ashRadius,
      int threadStart,
      int threadWindup,
      double threadRadius,
      int rakeWindup,
      int landStart,
      int landEnd
   ) {
   }

   public record Sample(double x, double altitude, double z, float yaw, float bank, boolean mounted, double landing) {
   }
}
