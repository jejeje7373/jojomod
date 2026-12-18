package com.blockclover.magic;

import com.blockclover.skill.SkillBuild;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public final class CloverYunoKit {
   public static final String TORNADO = "yuno_towering_tornado";
   public static final String HAWK = "yuno_swift_white_hawk";
   public static final String SHOWER = "yuno_wind_blades_shower";
   public static final String SPIRIT = "yuno_spirit_dive";
   public static final String CRESCENT = "yuno_crescent_kamaitachi";
   public static final List<String> PAGES = List.of("yuno_towering_tornado", "yuno_crescent_kamaitachi", "yuno_swift_white_hawk", "yuno_wind_blades_shower");
   private static final CloverYunoKit.Kit KIT = load();

   private CloverYunoKit() {
   }

   private static CloverYunoKit.Kit load() {
      try {
         CloverYunoKit.Kit var2;
         try (
            InputStream in = Objects.requireNonNull(CloverYunoKit.class.getResourceAsStream("/data/blockclover/combat/yuno_kit.json"));
            InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
         ) {
            var2 = (CloverYunoKit.Kit)new Gson().fromJson(reader, CloverYunoKit.Kit.class);
         }

         return var2;
      } catch (IOException var8) {
         throw new UncheckedIOException(var8);
      }
   }

   public static double speed(String move, double age) {
      CloverYunoKit.Page page = KIT.moves.get(move);
      if (page != null) {
         for (CloverYunoKit.Window w : page.motion) {
            if (age >= w.from && age < w.to) {
               return w.factor;
            }
         }
      }

      return "yuno_crescent_kamaitachi".equals(move) && age >= 10.0 && age < 29.0 ? 0.5 : 1.0;
   }

   public static double speed(String move, double age, @Nullable SkillBuild build) {
      double base = speed(move, age);
      return build != null && !build.isEmpty() ? YunoSkillRules.castSpeed(move, age, YunoSkillRules.Resolved.of(build), base) : base;
   }

   public static double speed(String move, double age, YunoSkillRules.Resolved resolved) {
      if (resolved.isEmpty()) {
         return speed(move, age);
      } else {
         double base = movement(move, age, resolved).factor();
         return YunoSkillRules.castSpeed(move, age, resolved, base);
      }
   }

   public static boolean jumpLocked(String move, double age, YunoSkillRules.Resolved resolved) {
      return !movement(move, age, resolved).jump();
   }

   public static boolean sprintLocked(String move, double age, YunoSkillRules.Resolved resolved) {
      return !movement(move, age, resolved).sprint();
   }

   private static YunoSkillRules.BaseMovement movement(String move, double age, YunoSkillRules.Resolved resolved) {
      double factor = speed(move, age);
      YunoSkillRules.BaseMovement rule = factor >= 1.0
         ? YunoSkillRules.BaseMovement.FREE
         : new YunoSkillRules.BaseMovement(factor == 0.0 ? "rooted" : "walk", factor, false, false);
      return YunoSkillRules.effectiveBaseMovement(move, (int)Math.floor(age), true, new YunoSkillRules.CastState(), resolved, rule);
   }

   static List<? extends CloverCastMobility.Window> motion(String move) {
      return KIT.moves.get(move).motion();
   }

   public static boolean isPage(String move) {
      return PAGES.contains(move);
   }

   public static double hawkLift(double age) {
      return CloverUnrealMove.liftAt(CloverYunoKit.Hawk.LIFT, age);
   }

   private static final class Hawk {
      static final CloverUnrealMove.Keys LIFT = loadLift();

      private static CloverUnrealMove.Keys loadLift() {
         try {
            return Objects.requireNonNull(CloverMoveDef.load("yuno_swift_white_hawk").unreal().lift());
         } catch (IOException var1) {
            throw new UncheckedIOException(var1);
         }
      }
   }

   private record Kit(Map<String, CloverYunoKit.Page> moves) {
   }

   private record Page(int end, List<CloverYunoKit.Window> motion) {
   }

   private record Window(int from, int to, double factor) implements CloverCastMobility.Window {
   }
}
