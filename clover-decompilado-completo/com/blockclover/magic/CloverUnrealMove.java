package com.blockclover.magic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CloverUnrealMove {
   private static final Logger LOGGER = LoggerFactory.getLogger(CloverUnrealMove.class);
   private static final double TPS = 20.0;
   private static final Set<String> LOGGED_SWORD_ERRORS = ConcurrentHashMap.newKeySet();
   private static final Map<String, CloverUnrealMove.Sword> LAST_GOOD_SWORD_BY_TAKE = new ConcurrentHashMap<>();
   @Nullable
   private static volatile CloverUnrealMove.Sword lastGoodSword;
   private static volatile boolean strictSwordHold = detectTestEnvironment();
   public static final List<String> BONES = List.of(
      "biped",
      "bipedBody",
      "bipedHead",
      "bipedRightArm",
      "bipedRightForearm",
      "bipedLeftArm",
      "bipedLeftForearm",
      "bipedRightLeg",
      "bipedRightShin",
      "bipedLeftLeg",
      "bipedLeftShin"
   );
   private static final int[] PARENTS = new int[]{-1, 0, 0, 0, 3, 0, 5, 0, 7, 0, 9};
   private static final double[][] PIVOTS = new double[][]{
      {0.0, 0.0, 0.0},
      {0.0, 24.0, 0.0},
      {0.0, 24.0, 0.0},
      {5.0, 22.0, 0.0},
      {6.0, 18.0, 0.0},
      {-5.0, 22.0, 0.0},
      {-6.0, 18.0, 0.0},
      {2.0, 12.0, 0.0},
      {2.0, 6.0, 0.0},
      {-2.0, 12.0, 0.0},
      {-2.0, 6.0, 0.0}
   };
   private static final int ROOT = 0;
   private static final int RIGHT_ARM = 3;
   private static final int LEFT_ARM = 5;
   private static final int RIGHT_LEG = 7;
   private static final int LEFT_LEG = 9;
   private static final double[] GRIP = new double[]{0.0, -4.7, 0.0};
   private static final double[] SOLE = new double[]{0.0, -6.0, 0.0};
   private static final double[] HIP = new double[]{0.0, 12.0, 0.0};
   private static final Map<String, CloverUnrealMove.Point> POINTS = Map.of(
      "right_hand",
      new CloverUnrealMove.Point(4, 6.0, 12.0, 0.0),
      "left_hand",
      new CloverUnrealMove.Point(6, -6.0, 12.0, 0.0),
      "head",
      new CloverUnrealMove.Point(2, 0.0, 28.0, 0.0),
      "right_upper_arm",
      new CloverUnrealMove.Point(3, 6.0, 18.0, 0.0),
      "left_upper_arm",
      new CloverUnrealMove.Point(5, -6.0, 18.0, 0.0),
      "chest",
      new CloverUnrealMove.Point(1, 0.0, 19.0, -2.0),
      "right_leg",
      new CloverUnrealMove.Point(8, 2.0, 12.0, 0.0),
      "left_leg",
      new CloverUnrealMove.Point(10, -2.0, 12.0, 0.0),
      "right_thigh",
      new CloverUnrealMove.Point(7, 2.0, 6.0, 0.0),
      "left_thigh",
      new CloverUnrealMove.Point(9, -2.0, 6.0, 0.0)
   );

   private static boolean detectTestEnvironment() {
      String explicit = System.getProperty("blockclover.strictUnrealSword");
      if (explicit != null) {
         return Boolean.parseBoolean(explicit);
      } else if (System.getProperty("blockclover.projectDir") != null) {
         return true;
      } else {
         try {
            Class.forName("org.junit.jupiter.api.Test", false, CloverUnrealMove.class.getClassLoader());
            return true;
         } catch (ClassNotFoundException var2) {
            return false;
         }
      }
   }

   public static boolean strictSwordHold() {
      return strictSwordHold;
   }

   public static void setStrictSwordHold(boolean strict) {
      strictSwordHold = strict;
   }

   public static Set<String> loggedSwordErrors() {
      return Set.copyOf(LOGGED_SWORD_ERRORS);
   }

   public static void resetSwordFallbacksForTest() {
      LOGGED_SWORD_ERRORS.clear();
      LAST_GOOD_SWORD_BY_TAKE.clear();
      lastGoodSword = null;
   }

   private static boolean isFinite(double[] values) {
      for (double v : values) {
         if (!Double.isFinite(v)) {
            return false;
         }
      }

      return true;
   }

   private static CloverUnrealMove.Sword rememberGoodSword(String takeId, CloverUnrealMove.Sword sword) {
      if (isFinite(sword.q) && isFinite(sword.p) && Double.isFinite(sword.station)) {
         LAST_GOOD_SWORD_BY_TAKE.put(takeId, sword);
         lastGoodSword = sword;
      }

      return sword;
   }

   @Nullable
   private static CloverUnrealMove.Sword fallbackSword(String takeId) {
      CloverUnrealMove.Sword perTake = LAST_GOOD_SWORD_BY_TAKE.get(takeId);
      return perTake != null ? perTake : lastGoodSword;
   }

   @Nullable
   public static CloverUnrealMove.Point socket(String name) {
      return POINTS.get(name);
   }

   public static double liftAt(@Nullable CloverUnrealMove.Keys rows, double k) {
      if (rows == null) {
         return 0.0;
      } else {
         int n = rows.segment(k);
         double from = rows.values[n][0];
         if (n != rows.ticks.length - 1 && !(k <= rows.ticks[n])) {
            double x = (k - rows.ticks[n]) / (rows.ticks[n + 1] - rows.ticks[n]);
            String ease = rows.eases[n + 1] == null ? "" : rows.eases[n + 1];

            double w = switch (ease) {
               case "linear" -> x;
               case "in" -> x * x;
               case "out" -> x * (2.0 - x);
               default -> x * x * (3.0 - 2.0 * x);
            };
            return from + (rows.values[n + 1][0] - from) * w;
         } else {
            return from;
         }
      }
   }

   private CloverUnrealMove() {
   }

   public static double takeSeconds(String id) {
      return CloverUnrealMove.Take.of(id).duration;
   }

   public static double takeFps(String id) {
      CloverUnrealMove.Take take = CloverUnrealMove.Take.of(id);
      return (take.t.length - 1) / take.duration;
   }

   public static CloverUnrealMove.Pose fighterPose(String id, double seconds) {
      CloverUnrealMove.Pose pose = new CloverUnrealMove.Pose(CloverUnrealMove.Take.of(id), seconds, null, null);
      pose.removeAuthoredWalk();
      return pose;
   }

   public static CloverUnrealMove.Pose loopedPose(String id, double seconds) {
      CloverUnrealMove.Take data = CloverUnrealMove.Take.of(id);
      return new CloverUnrealMove.Pose(data, seconds % data.duration, null, null);
   }

   @Nullable
   public static CloverUnrealMove.Spec parse(JsonObject move) {
      if (move.has("unreal") && move.get("unreal").isJsonObject()) {
         JsonObject u = move.getAsJsonObject("unreal");
         double at = num(u, "at", 0.0);
         double[] travel = range(u, "travel");
         double[] sword = range(u, "sword");
         require(at >= 0.0, "unreal.at must be a move tick >= 0");
         require(travel == null || travel[0] >= 0.0, "unreal.travel starts at a move tick >= 0");
         require(u.has("clips"), "unreal needs clips");
         CloverUnrealMove.Keys lift = u.has("lift") ? keys(u.get("lift"), 1) : null;
         CloverUnrealMove.Keys fpClearance = u.has("fpClearance") ? keys(u.get("fpClearance"), 3) : null;
         return new CloverUnrealMove.Spec(
            clips(u.getAsJsonArray("clips")),
            u.has("left") ? clips(u.getAsJsonArray("left")) : null,
            at,
            travel,
            sword,
            u.has("reach") ? reach(u.getAsJsonObject("reach")) : null,
            lift,
            !u.has("aimAtTarget") || u.get("aimAtTarget").getAsBoolean(),
            fpClearance
         );
      } else {
         return null;
      }
   }

   private static List<CloverUnrealMove.Clip> clips(JsonArray rows) {
      require(!rows.isEmpty(), "unreal clips must not be empty");
      List<CloverUnrealMove.Clip> out = new ArrayList<>();

      for (JsonElement e : rows) {
         JsonObject c = e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
         String id = e.isJsonObject() ? c.get("id").getAsString() : e.getAsString();
         double from = num(c, "from", 0.0);
         double to = num(c, "to", Double.NaN);
         double rate = num(c, "rate", 1.0);
         double loop = num(c, "loop", 1.0);
         require(
            id.matches("(ue|mv)_[a-z0-9_]+") && from >= 0.0 && !(to <= from) && rate > 0.0 && loop >= 1.0 && loop == Math.rint(loop), "bad unreal take " + e
         );
         out.add(new CloverUnrealMove.Clip(id, from, to, (int)loop, rate, c.has("pin") && c.get("pin").getAsBoolean()));
      }

      return List.copyOf(out);
   }

   private static CloverUnrealMove.Reach reach(JsonObject r) {
      List<CloverUnrealMove.Arm> arms = new ArrayList<>();
      if (r.has("arms")) {
         for (JsonElement e : r.getAsJsonArray("arms")) {
            JsonObject a = e.getAsJsonObject();
            boolean left = a.has("arm") && a.get("arm").getAsString().equals("left");
            JsonObject anchor = a.get("to").isJsonObject() ? a.getAsJsonObject("to") : null;
            arms.add(
               new CloverUnrealMove.Arm(
                  left,
                  keys(a.get("keys"), 1),
                  anchor == null ? keys(a.get("to"), 3) : null,
                  anchor == null ? null : anchor.get("anchor").getAsString(),
                  anchor != null && anchor.has("offset") ? CloverMoveDef.numbers(anchor.getAsJsonArray("offset")) : new double[3],
                  unit(a.has("pole") ? CloverMoveDef.numbers(a.getAsJsonArray("pole")) : new double[]{left ? -0.5 : 0.5, -1.0, 0.35})
               )
            );
         }
      }

      CloverUnrealMove.Blade blade = null;
      if (r.has("blade")) {
         JsonObject b = r.getAsJsonObject("blade");
         JsonArray face = b.has("face") ? b.getAsJsonArray("face") : null;
         CloverUnrealMove.Keys faces = face != null && face.get(0).isJsonArray()
            ? keys(face, 3)
            : new CloverUnrealMove.Keys(
               new double[]{0.0}, new double[][]{face == null ? new double[]{1.0, 0.0, 0.0} : CloverMoveDef.numbers(face)}, new String[1]
            );
         blade = new CloverUnrealMove.Blade(keys(b.get("keys"), 1), keys(b.get("aim"), 3), faces);
      }

      CloverUnrealMove.Keys leftFoot = null;
      CloverUnrealMove.Keys rightFoot = null;
      if (r.has("feet") && r.get("feet").isJsonObject()) {
         JsonObject f = r.getAsJsonObject("feet");
         if (f.has("left")) {
            leftFoot = keys(f.get("left"), 3);
         }

         if (f.has("right")) {
            rightFoot = keys(f.get("right"), 3);
         }
      }

      return new CloverUnrealMove.Reach(
         List.copyOf(arms),
         blade,
         r.has("lean") ? keys(r.get("lean"), 1) : null,
         r.has("turn") ? keys(r.get("turn"), 1) : null,
         r.has("hips") ? keys(r.get("hips"), 3) : null,
         leftFoot,
         rightFoot
      );
   }

   private static CloverUnrealMove.Keys keys(JsonElement e, int width) {
      JsonArray rows = e.getAsJsonArray();
      require(!rows.isEmpty(), "unreal keys must not be empty");
      double[] ticks = new double[rows.size()];
      double[][] values = new double[ticks.length][];
      String[] eases = new String[ticks.length];

      for (int i = 0; i < ticks.length; i++) {
         JsonArray k = rows.get(i).getAsJsonArray();
         ticks[i] = k.get(0).getAsDouble();
         values[i] = k.get(1).isJsonArray() ? CloverMoveDef.numbers(k.get(1).getAsJsonArray()) : new double[]{k.get(1).getAsDouble()};
         eases[i] = k.size() > 2 ? k.get(2).getAsString() : null;
         require(values[i].length == width && (i == 0 || ticks[i] > ticks[i - 1]), "bad unreal key " + k);
      }

      return new CloverUnrealMove.Keys(ticks, values, eases);
   }

   @Nullable
   private static double[] range(JsonObject o, String key) {
      if (!o.has(key)) {
         return null;
      } else {
         double[] v = CloverMoveDef.numbers(o.getAsJsonArray(key));
         require(v.length == 2 && v[1] > v[0], "unreal." + key + " is [from, to] in move ticks");
         return v;
      }
   }

   private static double num(JsonObject o, String key, double fallback) {
      return o.has(key) ? o.get(key).getAsDouble() : fallback;
   }

   private static void require(boolean ok, String message) {
      if (!ok) {
         throw new IllegalArgumentException(message);
      }
   }

   private static boolean nonZero(@Nullable double[] v) {
      return v != null && (v[0] != 0.0 || v[1] != 0.0 || v[2] != 0.0);
   }

   @Nullable
   private static CloverUnrealMove.Fix reachAt(@Nullable CloverUnrealMove.Reach reach, double k, @Nullable CloverUnrealMove.Anchors anchors, double pitch) {
      if (reach == null) {
         return pitch == 0.0 ? null : new CloverUnrealMove.Fix(0.0, 0.0, null, null, null, List.of(), 0.0, null, null, pitch);
      } else {
         List<CloverUnrealMove.Goal> arms = new ArrayList<>();

         for (CloverUnrealMove.Arm arm : reach.arms()) {
            double weight = arm.weight().at(k)[0];
            double[] at = new double[3];
            if (arm.to() != null) {
               at = arm.to().at(k);
            } else if (weight != 0.0) {
               CloverMoveCore.Frame f = Objects.requireNonNull(anchors, "anchors").anchor(arm.anchor(), k);

               for (int n = 0; n < 3; n++) {
                  at[n] = f.at()[n] + f.right()[n] * arm.offset()[0] + f.up()[n] * arm.offset()[1] + f.forward()[n] * arm.offset()[2];
               }
            }

            arms.add(new CloverUnrealMove.Goal(arm.left(), weight, scale(at, 16.0), arm.pole()));
         }

         CloverUnrealMove.Blade blade = reach.blade();
         return new CloverUnrealMove.Fix(
            reach.lean() == null ? 0.0 : reach.lean().at(k)[0] * Math.PI / 180.0,
            reach.turn() == null ? 0.0 : reach.turn().at(k)[0] * Math.PI / 180.0,
            reach.hips() == null ? null : scale(reach.hips().at(k), 16.0),
            reach.leftFoot() == null ? null : scale(reach.leftFoot().at(k), 16.0),
            reach.rightFoot() == null ? null : scale(reach.rightFoot().at(k), 16.0),
            arms,
            blade == null ? 0.0 : blade.weight().at(k)[0],
            blade == null ? null : blade.aim().at(k),
            blade == null ? null : blade.face().at(k),
            pitch
         );
      }
   }

   private static CloverMoveCore.Frame frameOf(double[] q, double[] p) {
      return new CloverMoveCore.Frame(
         scale(p, 0.0625), rotate(q, new double[]{1.0, 0.0, 0.0}), rotate(q, new double[]{0.0, 1.0, 0.0}), rotate(q, new double[]{0.0, 0.0, -1.0})
      );
   }

   private static void rotateInto(double[] q, double[] v, double[] out) {
      double vx = v[0];
      double vy = v[1];
      double vz = v[2];
      double qx = q[0];
      double qy = q[1];
      double qz = q[2];
      double qw = q[3];
      double tx = 2.0 * (qy * vz - qz * vy);
      double ty = 2.0 * (qz * vx - qx * vz);
      double tz = 2.0 * (qx * vy - qy * vx);
      out[0] = vx + qw * tx + qy * tz - qz * ty;
      out[1] = vy + qw * ty + qz * tx - qx * tz;
      out[2] = vz + qw * tz + qx * ty - qy * tx;
   }

   private static void multiplyInto(double[] a, double[] b, double[] out) {
      double ax = a[0];
      double ay = a[1];
      double az = a[2];
      double aw = a[3];
      double bx = b[0];
      double by = b[1];
      double bz = b[2];
      double bw = b[3];
      out[0] = aw * bx + ax * bw + ay * bz - az * by;
      out[1] = aw * by - ax * bz + ay * bw + az * bx;
      out[2] = aw * bz + ax * by - ay * bx + az * bw;
      out[3] = aw * bw - ax * bx - ay * by - az * bz;
   }

   private static void slerpInto(double[] a, double[] b, double t, double[] out) {
      double d = a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3];
      double s = d < 0.0 ? -1.0 : 1.0;
      double angle = Math.acos(Math.min(1.0, Math.abs(d)));
      double sin = Math.sin(angle);
      double ka = sin < 1.0E-6 ? 1.0 - t : Math.sin((1.0 - t) * angle) / sin;
      double kb = s * (sin < 1.0E-6 ? t : Math.sin(t * angle) / sin);
      double x = a[0] * ka + b[0] * kb;
      double y = a[1] * ka + b[1] * kb;
      double z = a[2] * ka + b[2] * kb;
      double w = a[3] * ka + b[3] * kb;
      double n = Math.sqrt(x * x + y * y + z * z + w * w);
      out[0] = x / n;
      out[1] = y / n;
      out[2] = z / n;
      out[3] = w / n;
   }

   static double[] rotate(double[] q, double[] v) {
      double[] out = new double[3];
      rotateInto(q, v, out);
      return out;
   }

   static double[] multiply(double[] a, double[] b) {
      double[] out = new double[4];
      multiplyInto(a, b, out);
      return out;
   }

   static double[] slerp(double[] a, double[] b, double t) {
      double[] out = new double[4];
      slerpInto(a, b, t, out);
      return out;
   }

   static double[] mix(double[] a, double[] b, double t) {
      double[] out = new double[a.length];

      for (int n = 0; n < out.length; n++) {
         out[n] = a[n] + (b[n] - a[n]) * t;
      }

      return out;
   }

   static double[] sum(double[] a, double[] b, double k) {
      return new double[]{a[0] + k * b[0], a[1] + k * b[1], a[2] + k * b[2]};
   }

   static double[] scale(double[] v, double k) {
      return new double[]{v[0] * k, v[1] * k, v[2] * k};
   }

   static double dot(double[] a, double[] b) {
      return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
   }

   private static double length(double[] v) {
      double s = 0.0;

      for (double x : v) {
         s += x * x;
      }

      return Math.sqrt(s);
   }

   static double[] unit(double[] v) {
      double n = length(v);
      double[] out = (double[])v.clone();

      for (int k = 0; k < out.length; k++) {
         out[k] /= n;
      }

      return out;
   }

   static double[] conj(double[] q) {
      return new double[]{-q[0], -q[1], -q[2], q[3]};
   }

   private static double[] cross(double[] a, double[] b) {
      return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
   }

   static double[] between(double[] a, double[] b) {
      double[] u = unit(a);
      double[] v = unit(b);
      double c = dot(u, v);
      double[] axis = c < -0.99999 ? unit(cross(u, Math.abs(u[0]) < 0.9 ? new double[]{1.0, 0.0, 0.0} : new double[]{0.0, 1.0, 0.0})) : cross(u, v);
      return c < -0.99999 ? new double[]{axis[0], axis[1], axis[2], 0.0} : unit(new double[]{axis[0], axis[1], axis[2], 1.0 + c});
   }

   private static double[] frameQuat(double[] aim, double[] face) {
      double[] z = scale(unit(aim), -1.0);
      double[] x = unit(sum(face, z, -dot(face, z)));
      double[] y = cross(z, x);
      double t = x[0] + y[1] + z[2];
      return unit(
         t > 0.0
            ? new double[]{y[2] - z[1], z[0] - x[2], x[1] - y[0], 1.0 + t}
            : (
               x[0] > y[1] && x[0] > z[2]
                  ? new double[]{1.0 + x[0] - y[1] - z[2], y[0] + x[1], z[0] + x[2], y[2] - z[1]}
                  : (
                     y[1] > z[2]
                        ? new double[]{y[0] + x[1], 1.0 + y[1] - x[0] - z[2], z[1] + y[2], z[0] - x[2]}
                        : new double[]{z[0] + x[2], z[1] + y[2], 1.0 + z[2] - x[0] - y[1], x[1] - y[0]}
                  )
            )
      );
   }

   @FunctionalInterface
   public interface Anchors {
      CloverMoveCore.Frame anchor(String var1, double var2);
   }

   public record Arm(boolean left, CloverUnrealMove.Keys weight, @Nullable CloverUnrealMove.Keys to, @Nullable String anchor, double[] offset, double[] pole) {
   }

   public record At(CloverUnrealMove.Take data, double seconds) {
   }

   public record Blade(CloverUnrealMove.Keys weight, CloverUnrealMove.Keys aim, CloverUnrealMove.Keys face) {
   }

   public record BlendKey(CloverUnrealMove.At held, CloverUnrealMove.At cast, double weight) {
   }

   public static final class Bone {
      double[] q;
      double[] p;
      double[] lq;
      double[] lp;
      private final double[] pivot;

      private Bone(double[] parentQ, double[] parentP, double[] lq, double[] lp, double[] pivot) {
         this.q = CloverUnrealMove.multiply(parentQ, lq);
         this.p = CloverUnrealMove.sum(CloverUnrealMove.rotate(parentQ, lp), parentP, 1.0);
         this.lq = lq;
         this.lp = lp;
         this.pivot = pivot;
      }

      private Bone(double[] q, double[] p, double[] lq, double[] lp, double[] pivot, boolean direct) {
         this.q = q;
         this.p = p;
         this.lq = lq;
         this.lp = lp;
         this.pivot = pivot;
      }

      public double[] q() {
         return this.q;
      }

      public double[] p() {
         return this.p;
      }

      public double[] localQ() {
         return this.lq;
      }

      public double[] localP() {
         return this.lp;
      }
   }

   public record Clip(String id, double from, double to, int loop, double rate, boolean pin) {
   }

   public record Crossfade(CloverUnrealMove.BlendKey a, CloverUnrealMove.BlendKey b, double weight) {
   }

   private record Fix(
      double lean,
      double turn,
      @Nullable double[] hips,
      @Nullable double[] leftFoot,
      @Nullable double[] rightFoot,
      List<CloverUnrealMove.Goal> arms,
      double bladeWeight,
      @Nullable double[] aim,
      @Nullable double[] face,
      double pitch
   ) {
   }

   private record Goal(boolean left, double weight, double[] target, double[] pole) {
   }

   public record Keys(double[] ticks, double[][] values, String[] eases) {
      double[] at(double k) {
         int n = this.segment(k);
         double[] a = this.values[n];
         if (n != this.values.length - 1 && !(k <= this.ticks[n])) {
            double x = (k - this.ticks[n]) / (this.ticks[n + 1] - this.ticks[n]);
            return CloverUnrealMove.mix(a, this.values[n + 1], !"linear".equals(this.eases[n + 1]) && a.length <= 1 ? x * x * (3.0 - 2.0 * x) : x);
         } else {
            return a;
         }
      }

      private int segment(double k) {
         int n = 0;

         while (n < this.ticks.length - 1 && this.ticks[n + 1] <= k) {
            n++;
         }

         return n;
      }
   }

   private static final class Part {
      final CloverUnrealMove.Take data;
      final double from;
      final double to;
      final double tick;
      final double rate;
      @Nullable
      double[] home;
      @Nullable
      double[] r0;
      @Nullable
      double[] r1;

      Part(CloverUnrealMove.Take data, double from, double to, double tick, double rate) {
         this.data = data;
         this.from = from;
         this.to = to;
         this.tick = tick;
         this.rate = rate;
      }
   }

   public record Point(int bone, double x, double y, double z) {
   }

   public static final class Pose {
      private final CloverUnrealMove.Take data;
      private final double seconds;
      private final int i;
      private final double alpha;
      @Nullable
      private final CloverUnrealMove.Fix fix;
      @Nullable
      private final double[] lean;
      private final CloverUnrealMove.Bone[] bones = new CloverUnrealMove.Bone[CloverUnrealMove.BONES.size()];

      Pose(CloverUnrealMove.Take data, double seconds, @Nullable double[] shift, @Nullable CloverUnrealMove.Fix fix) {
         this.data = data;
         this.seconds = seconds;
         this.fix = fix;
         int at = 0;

         while (at < data.t.length - 2 && data.t[at + 1] <= seconds + 1.0E-8) {
            at++;
         }

         this.i = at;
         this.alpha = Math.clamp((seconds - data.t[this.i]) / (data.t[this.i + 1] - data.t[this.i]), 0.0, 1.0);
         double[] tip = fix != null && fix.lean != 0.0 ? new double[]{Math.sin(-fix.lean / 2.0), 0.0, 0.0, Math.cos(fix.lean / 2.0)} : null;
         double[] twist = fix != null && fix.turn != 0.0 ? new double[]{0.0, Math.sin(fix.turn / 2.0), 0.0, Math.cos(fix.turn / 2.0)} : null;
         this.lean = tip != null && twist != null ? CloverUnrealMove.multiply(twist, tip) : (tip != null ? tip : twist);
         double[] conjLean = this.lean != null ? CloverUnrealMove.conj(this.lean) : null;
         double[] pitch = fix != null && fix.pitch != 0.0 ? new double[]{Math.sin(fix.pitch / 2.0), 0.0, 0.0, Math.cos(fix.pitch / 2.0)} : null;
         double[] hips = fix == null || fix.hips == null || fix.hips[0] == 0.0 && fix.hips[1] == 0.0 && fix.hips[2] == 0.0 ? null : fix.hips;
         double[] tmp3 = this.lean != null ? new double[3] : null;
         double[] tmp4 = this.lean == null && pitch == null ? null : new double[4];
         double[][][] dp = data.p;
         double[][][] dr = data.r;

         for (int n = 0; n < this.bones.length; n++) {
            boolean root = n == 0;
            CloverUnrealMove.Bone parent = root ? null : this.bones[CloverUnrealMove.PARENTS[n]];
            double[] p0 = dp[this.i][n];
            double[] p1 = dp[this.i + 1][n];
            double[] piv = CloverUnrealMove.PIVOTS[n];
            double[] lp = new double[]{
               p0[0] + (p1[0] - p0[0]) * this.alpha + piv[0], p0[1] + (p1[1] - p0[1]) * this.alpha + piv[1], p0[2] + (p1[2] - p0[2]) * this.alpha + piv[2]
            };
            if (!root) {
               double[] pp = CloverUnrealMove.PIVOTS[CloverUnrealMove.PARENTS[n]];
               lp[0] -= pp[0];
               lp[1] -= pp[1];
               lp[2] -= pp[2];
            }

            if (root && data.floor != null) {
               double phase = Math.min((double)(data.floor.length - 1), (this.i + this.alpha) * data.substeps);
               int j = (int)Math.floor(phase);
               lp[1] += data.floor[j] + (data.floor[Math.min(j + 1, data.floor.length - 1)] - data.floor[j]) * (phase - j);
            }

            if (root && shift != null) {
               lp[0] += shift[0];
               lp[1] += shift[1];
               lp[2] += shift[2];
            }

            if (root && hips != null) {
               lp[0] += hips[0];
               lp[1] += hips[1];
               lp[2] += hips[2];
            }

            double[] lq = new double[4];
            CloverUnrealMove.slerpInto(dr[this.i][n], dr[this.i + 1][n], this.alpha, lq);
            if (this.lean != null && root) {
               CloverUnrealMove.rotateInto(this.lean, CloverUnrealMove.HIP, tmp3);
               tmp3[0] = CloverUnrealMove.HIP[0] - tmp3[0];
               tmp3[1] = CloverUnrealMove.HIP[1] - tmp3[1];
               tmp3[2] = CloverUnrealMove.HIP[2] - tmp3[2];
               CloverUnrealMove.rotateInto(lq, tmp3, tmp3);
               lp[0] += tmp3[0];
               lp[1] += tmp3[1];
               lp[2] += tmp3[2];
               CloverUnrealMove.multiplyInto(lq, this.lean, tmp4);
               lq[0] = tmp4[0];
               lq[1] = tmp4[1];
               lq[2] = tmp4[2];
               lq[3] = tmp4[3];
            }

            if (conjLean != null && (n == 7 || n == 9)) {
               CloverUnrealMove.multiplyInto(conjLean, lq, tmp4);
               lq[0] = tmp4[0];
               lq[1] = tmp4[1];
               lq[2] = tmp4[2];
               lq[3] = tmp4[3];
               tmp3[0] = lp[0] - CloverUnrealMove.HIP[0];
               tmp3[1] = lp[1] - CloverUnrealMove.HIP[1];
               tmp3[2] = lp[2] - CloverUnrealMove.HIP[2];
               CloverUnrealMove.rotateInto(conjLean, tmp3, lp);
               lp[0] += CloverUnrealMove.HIP[0];
               lp[1] += CloverUnrealMove.HIP[1];
               lp[2] += CloverUnrealMove.HIP[2];
            }

            if (pitch != null && (n == 3 || n == 5)) {
               CloverUnrealMove.multiplyInto(pitch, lq, tmp4);
               lq[0] = tmp4[0];
               lq[1] = tmp4[1];
               lq[2] = tmp4[2];
               lq[3] = tmp4[3];
            }

            double[] q = new double[4];
            double[] p = new double[3];
            if (root) {
               q[0] = lq[0];
               q[1] = lq[1];
               q[2] = lq[2];
               q[3] = lq[3];
               p[0] = lp[0];
               p[1] = lp[1];
               p[2] = lp[2];
            } else {
               CloverUnrealMove.multiplyInto(parent.q, lq, q);
               CloverUnrealMove.rotateInto(parent.q, lp, p);
               p[0] += parent.p[0];
               p[1] += parent.p[1];
               p[2] += parent.p[2];
            }

            this.bones[n] = new CloverUnrealMove.Bone(q, p, lq, lp, piv, true);
         }

         if (fix != null) {
            for (int armIdx = 0; armIdx < 2; armIdx++) {
               int upper = armIdx == 0 ? 3 : 5;

               for (CloverUnrealMove.Goal goal : fix.arms) {
                  if (goal.left == (upper == 5)) {
                     solveArm(goal, this.bones[upper], this.bones[upper + 1], CloverUnrealMove.GRIP);
                     break;
                  }
               }
            }

            boolean stepped = CloverUnrealMove.nonZero(fix.leftFoot) || CloverUnrealMove.nonZero(fix.rightFoot);
            if (hips != null || stepped) {
               double[] hipShift = hips != null ? hips : new double[]{0.0, 0.0, 0.0};

               for (int legIdx = 0; legIdx < 2; legIdx++) {
                  int thigh = legIdx == 0 ? 7 : 9;
                  CloverUnrealMove.Bone upper = this.bones[thigh];
                  CloverUnrealMove.Bone shin = this.bones[thigh + 1];
                  double[] footShift = thigh == 9 ? fix.leftFoot : fix.rightFoot;
                  double[] target = CloverUnrealMove.sum(
                     CloverUnrealMove.sum(shin.p, CloverUnrealMove.rotate(shin.q, CloverUnrealMove.SOLE), 1.0), hipShift, -1.0
                  );
                  if (footShift != null) {
                     target = CloverUnrealMove.sum(target, footShift, 1.0);
                  }

                  double[] pole = CloverUnrealMove.unit(CloverUnrealMove.sum(shin.p, upper.p, -1.0));
                  solveArm(new CloverUnrealMove.Goal(thigh == 9, 1.0, target, pole), upper, shin, CloverUnrealMove.SOLE);
               }
            }
         }
      }

      private static void solveArm(CloverUnrealMove.Goal r, CloverUnrealMove.Bone upper, CloverUnrealMove.Bone fore, double[] endSocket) {
         double[] reach = CloverUnrealMove.sum(fore.p, upper.p, -1.0);
         double[] rootQ = CloverUnrealMove.multiply(upper.q, CloverUnrealMove.conj(upper.lq));
         double l1 = CloverUnrealMove.length(reach);
         double l2 = CloverUnrealMove.length(endSocket);
         double[] to = CloverUnrealMove.sum(
            CloverUnrealMove.mix(CloverUnrealMove.sum(fore.p, CloverUnrealMove.rotate(fore.q, endSocket), 1.0), r.target, r.weight), upper.p, -1.0
         );
         double far = CloverUnrealMove.length(to);
         double d = Math.max(Math.abs(l1 - l2) + 0.01, Math.min(l1 + l2 - 0.01, far));
         double[] dir = CloverUnrealMove.scale(to, 1.0 / far);
         double[] hint = CloverUnrealMove.mix(reach, CloverUnrealMove.scale(r.pole, l1), r.weight);
         double along = (l1 * l1 + d * d - l2 * l2) / (2.0 * d);
         double[] perp = CloverUnrealMove.sum(hint, dir, -CloverUnrealMove.dot(hint, dir));
         double perpLen = CloverUnrealMove.length(perp);
         double[] bend = perpLen > 1.0E-8 ? CloverUnrealMove.scale(perp, 1.0 / perpLen) : new double[]{0.0, 0.0, 0.0};
         double[] elbow = CloverUnrealMove.sum(CloverUnrealMove.scale(dir, along), bend, Math.sqrt(Math.max(0.0, l1 * l1 - along * along)));
         double[] turn = CloverUnrealMove.between(reach, elbow);
         double[] foreQ = CloverUnrealMove.multiply(turn, fore.q);
         upper.q = CloverUnrealMove.multiply(turn, upper.q);
         upper.lq = CloverUnrealMove.multiply(CloverUnrealMove.conj(rootQ), upper.q);
         fore.p = CloverUnrealMove.sum(upper.p, elbow, 1.0);
         fore.q = CloverUnrealMove.multiply(
            CloverUnrealMove.between(CloverUnrealMove.rotate(foreQ, endSocket), CloverUnrealMove.sum(CloverUnrealMove.scale(dir, d), elbow, -1.0)), foreQ
         );
         fore.lq = CloverUnrealMove.multiply(CloverUnrealMove.conj(upper.q), fore.q);
      }

      public CloverUnrealMove.Take take() {
         return this.data;
      }

      public double seconds() {
         return this.seconds;
      }

      @Nullable
      public CloverUnrealMove.Crossfade torsoBlend() {
         return this.data.blend == null ? null : new CloverUnrealMove.Crossfade(this.data.blend[this.i], this.data.blend[this.i + 1], this.alpha);
      }

      public void walkingLegs(CloverUnrealMove.Pose stride, double weight) {
         for (int thigh : new int[]{7, 9}) {
            this.applyLeg(thigh == 7, stride.bones[thigh].q, stride.bones[thigh + 1].lq, weight);
         }
      }

      public void recoilLegs(CloverUnrealMove.Pose stride, double weight) {
         double w = Math.clamp(weight, 0.0, 1.0);
         if (!(w <= 0.0)) {
            double dy = (stride.bones[0].lp[1] - this.bones[0].lp[1]) * w;
            if (dy != 0.0) {
               this.bones[0].lp[1] = this.bones[0].lp[1] + dy;

               for (CloverUnrealMove.Bone bone : this.bones) {
                  bone.p[1] = bone.p[1] + dy;
               }
            }

            CloverUnrealMove.Bone root = this.bones[0];

            for (int thigh : new int[]{7, 9}) {
               CloverUnrealMove.Bone upper = this.bones[thigh];
               CloverUnrealMove.Bone shin = this.bones[thigh + 1];
               CloverUnrealMove.Bone sUpper = stride.bones[thigh];
               CloverUnrealMove.Bone sShin = stride.bones[thigh + 1];
               double[] hipQ = w == 1.0 ? (double[])sUpper.lq.clone() : CloverUnrealMove.slerp(upper.lq, sUpper.lq, w);
               double[] kneeQ = w == 1.0 ? (double[])sShin.lq.clone() : CloverUnrealMove.slerp(shin.lq, sShin.lq, w);
               upper = this.bones[thigh] = new CloverUnrealMove.Bone(root.q, root.p, hipQ, upper.lp, upper.pivot);
               this.bones[thigh + 1] = new CloverUnrealMove.Bone(upper.q, upper.p, kneeQ, shin.lp, shin.pivot);
            }
         }
      }

      void applyLeg(boolean right, double[] modelThigh, double[] localShin, double weight) {
         int index = right ? 7 : 9;
         CloverUnrealMove.Bone root = this.bones[0];
         CloverUnrealMove.Bone upper = this.bones[index];
         CloverUnrealMove.Bone shin = this.bones[index + 1];
         double[] hipQ = CloverUnrealMove.slerp(upper.lq, CloverUnrealMove.multiply(CloverUnrealMove.conj(root.q), modelThigh), weight);
         upper = this.bones[index] = new CloverUnrealMove.Bone(root.q, root.p, hipQ, upper.lp, upper.pivot);
         this.bones[index + 1] = new CloverUnrealMove.Bone(upper.q, upper.p, CloverUnrealMove.slerp(shin.lq, localShin, weight), shin.lp, shin.pivot);
      }

      public CloverUnrealMove.Bone bone(String name) {
         return this.bones[CloverUnrealMove.BONES.indexOf(name)];
      }

      public double[] offset(int bone) {
         double[] out = CloverUnrealMove.sum(this.bones[bone].lp, CloverUnrealMove.PIVOTS[bone], -1.0);
         return bone == 0 ? out : CloverUnrealMove.sum(out, CloverUnrealMove.PIVOTS[CloverUnrealMove.PARENTS[bone]], 1.0);
      }

      public void subtractTravel(double x, double y, double z) {
         double[] root = this.bones[0].lp;
         root[0] -= x;
         root[1] -= y;
         root[2] -= z;

         for (CloverUnrealMove.Bone bone : this.bones) {
            bone.p[0] = bone.p[0] - x;
            bone.p[1] = bone.p[1] - y;
            bone.p[2] = bone.p[2] - z;
         }
      }

      public void removeAuthoredWalk() {
         double[] root = this.bones[0].lp;
         double[] rest = this.data.p[0][0];
         this.subtractTravel(root[0] - rest[0], 0.0, root[2] - rest[2]);
      }

      @Nullable
      public CloverUnrealMove.Sword sword() {
         CloverUnrealMove.Prop prop = this.data.prop;
         if (prop != null) {
            CloverUnrealMove.Bone hand = this.bones[prop.hand];
            double[] offset = CloverUnrealMove.mix(prop.offsets[this.i], prop.offsets[this.i + 1], this.alpha);
            return CloverUnrealMove.rememberGoodSword(
               this.data.id,
               new CloverUnrealMove.Sword(
                  CloverUnrealMove.multiply(hand.q, CloverUnrealMove.slerp(prop.rotations[this.i], prop.rotations[this.i + 1], this.alpha)),
                  CloverUnrealMove.sum(CloverUnrealMove.rotate(hand.q, offset), hand.p, 1.0),
                  0.0
               )
            );
         } else {
            CloverUnrealMove.Weapon weapon = this.data.weapon;
            if (weapon == null) {
               return null;
            } else {
               double hold = weapon.holds[this.i] + (weapon.holds[this.i + 1] - weapon.holds[this.i]) * this.alpha;
               double aimed = this.fix == null ? 0.0 : this.fix.bladeWeight;
               if (!(hold < 1.0) || !(aimed < 1.0)) {
                  return CloverUnrealMove.rememberGoodSword(this.data.id, this.computeWeaponSword(weapon, aimed));
               } else if (CloverUnrealMove.strictSwordHold) {
                  throw new IllegalStateException(
                     "unreal take " + this.data.id + ": the sword leaves the hand at " + this.seconds + " s (a move needs it held)"
                  );
               } else {
                  if (CloverUnrealMove.LOGGED_SWORD_ERRORS.add(this.data.id)) {
                     CloverUnrealMove.LOGGER
                        .error(
                           "Unreal take '{}' releases the sword at {} s (hold={}, aimed={}); falling back to last good sword pose instead of crashing",
                           new Object[]{
                              this.data.id,
                              String.format(Locale.ROOT, "%.3f", this.seconds),
                              String.format(Locale.ROOT, "%.3f", hold),
                              String.format(Locale.ROOT, "%.3f", aimed)
                           }
                        );
                  }

                  CloverUnrealMove.Sword fallback = CloverUnrealMove.fallbackSword(this.data.id);
                  return fallback != null ? fallback : this.computeWeaponSword(weapon, aimed);
               }
            }
         }
      }

      private CloverUnrealMove.Sword computeWeaponSword(CloverUnrealMove.Weapon weapon, double aimed) {
         CloverUnrealMove.Bone hand = this.bones[weapon.hand];
         CloverUnrealMove.Bone root = this.bones[0];
         double[] q = CloverUnrealMove.slerp(weapon.rotations[this.i], weapon.rotations[this.i + 1], this.alpha);
         if (this.lean != null) {
            q = CloverUnrealMove.multiply(CloverUnrealMove.multiply(CloverUnrealMove.multiply(root.q, this.lean), CloverUnrealMove.conj(root.q)), q);
         }

         if (aimed != 0.0) {
            q = CloverUnrealMove.slerp(q, CloverUnrealMove.frameQuat(this.fix.aim, this.fix.face), aimed);
         }

         double station = (weapon.stations[this.i] + (weapon.stations[this.i + 1] - weapon.stations[this.i]) * this.alpha) * (1.0 - aimed);
         return new CloverUnrealMove.Sword(
            q,
            CloverUnrealMove.sum(
               CloverUnrealMove.sum(CloverUnrealMove.rotate(hand.q, weapon.grip), hand.p, 1.0),
               CloverUnrealMove.rotate(q, new double[]{0.0, 0.0, station}),
               -1.0
            ),
            station
         );
      }

      public static boolean hasAnchor(String name) {
         return name.equals("sword") || CloverUnrealMove.POINTS.containsKey(name);
      }

      public CloverMoveCore.Frame anchor(String name) {
         if (name.equals("sword")) {
            CloverUnrealMove.Sword sword = this.sword();
            if (sword == null) {
               if (CloverUnrealMove.strictSwordHold) {
                  throw new IllegalStateException("anchor sword: take " + this.data.id + " has no weapon track");
               } else {
                  if (CloverUnrealMove.LOGGED_SWORD_ERRORS.add("no_weapon:" + this.data.id)) {
                     CloverUnrealMove.LOGGER
                        .error(
                           "Unreal take '{}' has no weapon track for anchor 'sword' at {} s; falling back to last good sword pose instead of crashing",
                           this.data.id,
                           String.format(Locale.ROOT, "%.3f", this.seconds)
                        );
                  }

                  CloverUnrealMove.Sword fallback = CloverUnrealMove.fallbackSword(this.data.id);
                  return fallback != null ? fallback.frame() : this.anchor("right_hand");
               }
            } else {
               return sword.frame();
            }
         } else {
            CloverUnrealMove.Point point = CloverUnrealMove.POINTS.get(name);
            CloverUnrealMove.Bone b = this.bones[point.bone];
            return CloverUnrealMove.frameOf(
               b.q, CloverUnrealMove.sum(CloverUnrealMove.rotate(b.q, CloverUnrealMove.sum(new double[]{point.x, point.y, point.z}, b.pivot, -1.0)), b.p, 1.0)
            );
         }
      }
   }

   private record Prop(int hand, double[][] rotations, double[][] offsets) {
   }

   public record Reach(
      List<CloverUnrealMove.Arm> arms,
      @Nullable CloverUnrealMove.Blade blade,
      @Nullable CloverUnrealMove.Keys lean,
      @Nullable CloverUnrealMove.Keys turn,
      @Nullable CloverUnrealMove.Keys hips,
      @Nullable CloverUnrealMove.Keys leftFoot,
      @Nullable CloverUnrealMove.Keys rightFoot
   ) {
      public Reach(
         List<CloverUnrealMove.Arm> arms,
         @Nullable CloverUnrealMove.Blade blade,
         @Nullable CloverUnrealMove.Keys lean,
         @Nullable CloverUnrealMove.Keys turn,
         @Nullable CloverUnrealMove.Keys hips
      ) {
         this(arms, blade, lean, turn, hips, null, null);
      }

      public Reach(List<CloverUnrealMove.Arm> arms, @Nullable CloverUnrealMove.Blade blade, @Nullable CloverUnrealMove.Keys lean) {
         this(arms, blade, lean, null, null, null, null);
      }
   }

   public record Sample(CloverUnrealMove.At at, double weight) {
   }

   public record Spec(
      List<CloverUnrealMove.Clip> clips,
      @Nullable List<CloverUnrealMove.Clip> left,
      double at,
      @Nullable double[] travel,
      @Nullable double[] sword,
      @Nullable CloverUnrealMove.Reach reach,
      @Nullable CloverUnrealMove.Keys lift,
      boolean aimAtTarget,
      @Nullable CloverUnrealMove.Keys fpClearance
   ) {
      public Spec(
         List<CloverUnrealMove.Clip> clips,
         @Nullable List<CloverUnrealMove.Clip> left,
         double at,
         @Nullable double[] travel,
         @Nullable double[] sword,
         @Nullable CloverUnrealMove.Reach reach,
         @Nullable CloverUnrealMove.Keys lift,
         boolean aimAtTarget
      ) {
         this(clips, left, at, travel, sword, reach, lift, aimAtTarget, null);
      }

      public Spec(
         List<CloverUnrealMove.Clip> clips,
         @Nullable List<CloverUnrealMove.Clip> left,
         double at,
         @Nullable double[] travel,
         @Nullable double[] sword,
         @Nullable CloverUnrealMove.Reach reach,
         @Nullable CloverUnrealMove.Keys lift
      ) {
         this(clips, left, at, travel, sword, reach, lift, true, null);
      }

      public CloverUnrealMove.Spec forSide(int side) {
         return side < 0 && this.left != null
            ? new CloverUnrealMove.Spec(this.left, this.left, this.at, this.travel, this.sword, this.reach, this.lift, this.aimAtTarget, this.fpClearance)
            : this;
      }

      public double[] fpClearanceAt(double k) {
         if (this.fpClearance == null) {
            return new double[]{0.0, 0.0, 0.0};
         } else {
            int n = this.fpClearance.segment(k);
            double[] a = this.fpClearance.values[n];
            if (n != this.fpClearance.values.length - 1 && !(k <= this.fpClearance.ticks[n])) {
               double x = (k - this.fpClearance.ticks[n]) / (this.fpClearance.ticks[n + 1] - this.fpClearance.ticks[n]);
               return CloverUnrealMove.mix(a, this.fpClearance.values[n + 1], x * x * (3.0 - 2.0 * x));
            } else {
               return (double[])a.clone();
            }
         }
      }

      public boolean swordShown(double k) {
         return this.sword == null || k >= this.sword[0] && k < this.sword[1];
      }
   }

   public record Sword(double[] q, double[] p, double station) {
      public CloverMoveCore.Frame frame() {
         return CloverUnrealMove.frameOf(this.q, this.p);
      }
   }

   public static final class Take {
      private static final Map<String, CloverUnrealMove.Take> TAKES = new ConcurrentHashMap<>();
      final String id;
      final double duration;
      final double[] t;
      final double[][][] r;
      final double[][][] p;
      final int substeps;
      @Nullable
      final double[] floor;
      @Nullable
      final CloverUnrealMove.Weapon weapon;
      @Nullable
      final CloverUnrealMove.Prop prop;
      @Nullable
      private final CloverUnrealMove.BlendKey[] blend;

      private Take(JsonObject data) {
         this.blend = null;
         this.id = data.get("id").getAsString();
         this.duration = data.get("duration").getAsDouble();
         List<String> names = data.getAsJsonArray("bones").asList().stream().<String>map(JsonElement::getAsString).toList();
         JsonArray frames = data.getAsJsonArray("frames");
         this.t = new double[frames.size()];
         this.r = new double[this.t.length][CloverUnrealMove.BONES.size()][];
         this.p = new double[this.t.length][CloverUnrealMove.BONES.size()][];

         for (int i = 0; i < this.t.length; i++) {
            JsonObject f = frames.get(i).getAsJsonObject();
            this.t[i] = f.get("t").getAsDouble();

            for (int b = 0; b < CloverUnrealMove.BONES.size(); b++) {
               int k = names.indexOf(CloverUnrealMove.BONES.get(b));
               if (k < 0) {
                  throw new IllegalArgumentException("unreal take " + this.id + " has no bone " + CloverUnrealMove.BONES.get(b));
               }

               this.r[i][b] = CloverMoveDef.numbers(f.getAsJsonArray("r").get(k).getAsJsonArray());
               this.p[i][b] = CloverMoveDef.numbers(f.getAsJsonArray("p").get(k).getAsJsonArray());
            }
         }

         JsonObject offsets = data.has("floorOffsets") ? data.getAsJsonObject("floorOffsets") : null;
         this.substeps = offsets == null ? 0 : offsets.get("substeps").getAsInt();
         this.floor = offsets == null ? null : CloverMoveDef.numbers(offsets.getAsJsonArray("values"));
         JsonObject shaft = data.getAsJsonObject("prop");
         if (shaft == null) {
            this.prop = null;
         } else {
            JsonArray keys = shaft.getAsJsonArray("frames");
            CloverUnrealMove.require(keys.size() == this.t.length, "prop and body frame counts differ for " + this.id);
            int hand = CloverUnrealMove.BONES.indexOf("biped" + shaft.get("driver").getAsString() + "Forearm");
            CloverUnrealMove.require(hand >= 0, "unknown prop hand in " + this.id);
            double[][] rotations = new double[this.t.length][];
            double[][] positions = new double[this.t.length][];

            for (int i = 0; i < this.t.length; i++) {
               JsonObject key = keys.get(i).getAsJsonObject();
               rotations[i] = CloverMoveDef.numbers(key.getAsJsonArray("q"));
               positions[i] = CloverMoveDef.numbers(key.getAsJsonArray("p"));
            }

            this.prop = new CloverUnrealMove.Prop(hand, rotations, positions);
         }

         JsonObject w = data.has("weapon") && data.get("weapon").isJsonObject() ? data.getAsJsonObject("weapon") : null;
         if (w == null) {
            this.weapon = null;
         } else {
            double[][] rotations = w.getAsJsonArray("rotations").asList().stream().map(q -> CloverMoveDef.numbers(q.getAsJsonArray())).toArray(double[][]::new);
            this.weapon = new CloverUnrealMove.Weapon(
               CloverUnrealMove.BONES.indexOf("biped" + w.get("driver").getAsString() + "Forearm"),
               CloverMoveDef.numbers(w.getAsJsonArray("grip")),
               rotations,
               CloverMoveDef.numbers(w.getAsJsonArray("driverStations")),
               CloverMoveDef.numbers(w.getAsJsonArray("holdWeights"))
            );
         }
      }

      Take(CloverUnrealMove.BlendKey[] keys) {
         this.blend = keys;
         this.id = keys[0].cast().data.id;
         this.t = new double[keys.length];
         this.r = new double[this.t.length][CloverUnrealMove.BONES.size()][];
         this.p = new double[this.t.length][CloverUnrealMove.BONES.size()][];
         this.duration = (this.t.length - 1) / 60.0;
         this.floor = null;
         this.substeps = 0;
         this.prop = null;
         this.weapon = null;

         for (int i = 0; i < this.t.length; i++) {
            CloverUnrealMove.BlendKey key = keys[i];
            CloverUnrealMove.Pose source = new CloverUnrealMove.Pose(key.held.data, key.held.seconds, null, null);
            CloverUnrealMove.Pose dest = new CloverUnrealMove.Pose(key.cast.data, key.cast.seconds, null, null);
            this.t[i] = i / 60.0;

            for (int b = 0; b < CloverUnrealMove.BONES.size(); b++) {
               this.p[i][b] = CloverUnrealMove.mix(source.offset(b), dest.offset(b), key.weight);
               this.r[i][b] = CloverUnrealMove.slerp(source.bones[b].lq, dest.bones[b].lq, key.weight);
            }
         }
      }

      public String id() {
         return this.id;
      }

      public boolean hasWeaponTrack() {
         return this.weapon != null;
      }

      public static CloverUnrealMove.Take of(String id) {
         return TAKES.computeIfAbsent(
            id,
            name -> {
               String path = "/assets/blockclover/animations/unreal/" + name + ".json";

               try {
                  CloverUnrealMove.Take t$;
                  try (InputStreamReader reader = new InputStreamReader(
                        Objects.requireNonNull(CloverUnrealMove.class.getResourceAsStream(path), path), StandardCharsets.UTF_8
                     )) {
                     t$ = new CloverUnrealMove.Take(JsonParser.parseReader(reader).getAsJsonObject());
                  }

                  return t$;
               } catch (IOException var7) {
                  throw new UncheckedIOException(path, var7);
               }
            }
         );
      }
   }

   public static final class Timeline {
      private final CloverUnrealMove.Spec spec;
      private final List<CloverUnrealMove.Part> parts = new ArrayList<>();
      private final double end;
      @Nullable
      private final double[] a;
      @Nullable
      private final double[] b;
      private final boolean aims;

      public Timeline(CloverUnrealMove.Spec spec) {
         this.spec = spec;
         double tick = spec.at();
         boolean armed = false;

         for (CloverUnrealMove.Clip c : spec.clips()) {
            CloverUnrealMove.Take data = CloverUnrealMove.Take.of(c.id());
            double to = Math.min(Double.isNaN(c.to()) ? data.duration : c.to(), data.duration);
            CloverUnrealMove.require(to > c.from(), "unreal take " + c.id() + ": from " + c.from() + " s is past its " + data.duration + " s");
            armed |= data.weapon != null || data.prop != null;

            for (int n = 0; n < c.loop(); n++) {
               CloverUnrealMove.Part part = new CloverUnrealMove.Part(data, c.from(), to, tick, c.rate());
               if (c.pin()) {
                  part.home = root(data, 0.0);
                  part.r0 = root(data, part.from);
                  part.r1 = root(data, to);
               }

               this.parts.add(part);
               tick += (to - c.from()) * 20.0 / c.rate();
            }
         }

         this.end = tick;
         this.aims = spec.aimAtTarget() && !armed;
         this.a = spec.travel() == null ? null : root(this.parts.getFirst().data, this.parts.getFirst().from);
         this.b = spec.travel() == null ? null : root(this.parts.getLast().data, this.parts.getLast().to);
      }

      private static double[] root(CloverUnrealMove.Take data, double seconds) {
         double[] p = new CloverUnrealMove.Pose(data, seconds, null, null).bone("biped").p;
         return new double[]{p[0], 0.0, p[2]};
      }

      private CloverUnrealMove.Part partAt(double k) {
         CloverUnrealMove.Part part = this.parts.getFirst();

         for (CloverUnrealMove.Part p : this.parts) {
            if (k >= p.tick) {
               part = p;
            }
         }

         return part;
      }

      public CloverUnrealMove.Spec spec() {
         return this.spec;
      }

      public double start() {
         return this.spec.at();
      }

      public double end() {
         return this.end;
      }

      public boolean aims() {
         return this.aims;
      }

      public double lift(double k) {
         return CloverUnrealMove.liftAt(this.spec.lift(), k);
      }

      public double[] shift(double k) {
         CloverUnrealMove.Part p = this.partAt(k);
         double[] out = new double[3];
         if (p.home != null) {
            double w = Math.clamp((k - p.tick) * p.rate / 20.0 / (p.to - p.from), 0.0, 1.0);

            for (int n = 0; n < 3; n++) {
               out[n] = p.home[n] - p.r0[n] - (p.r1[n] - p.r0[n]) * w;
            }
         }

         if (this.spec.lift() != null) {
            out[1] += this.lift(k) * 16.0;
         }

         if (this.a == null) {
            return out;
         } else {
            double x = Math.clamp((k - this.spec.travel()[0]) / (this.spec.travel()[1] - this.spec.travel()[0]), 0.0, 1.0);
            double s = x * x * (3.0 - 2.0 * x);

            for (int n = 0; n < 3; n++) {
               out[n] += (this.a[n] - this.b[n]) * s;
            }

            return out;
         }
      }

      public CloverUnrealMove.At at(double k) {
         CloverUnrealMove.Part part = this.partAt(k);
         return new CloverUnrealMove.At(part.data, Math.min(part.to, Math.max(part.from, part.from + (k - part.tick) / 20.0 * part.rate)));
      }

      public double tickOf(String id, double seconds, int n) {
         List<CloverUnrealMove.Part> takes = this.parts.stream().filter(p -> p.data.id.equals(id)).toList();
         List<CloverUnrealMove.Part> holding = takes.stream().filter(p -> seconds >= p.from - 1.0E-6 && seconds <= p.to + 1.0E-6).toList();
         List<CloverUnrealMove.Part> found = holding.isEmpty() ? takes : holding;
         CloverUnrealMove.require(n < found.size(), "unreal take " + id + " is not in the sequence");
         CloverUnrealMove.Part part = found.get(n);
         return part.tick + (seconds - part.from) * 20.0 / part.rate;
      }

      public CloverUnrealMove.Pose pose(double tick, @Nullable CloverUnrealMove.Anchors anchors, double pitch) {
         return this.pose(tick, anchors, pitch, null);
      }

      public CloverUnrealMove.Pose pose(double tick, @Nullable CloverUnrealMove.Anchors anchors, double pitch, @Nullable CloverUnrealMove.Sample sample) {
         CloverUnrealMove.At at = sample == null ? this.at(tick) : sample.at();
         double weight = sample == null ? 1.0 : sample.weight();
         CloverUnrealMove.Fix fix = CloverUnrealMove.reachAt(this.spec.reach(), tick, anchors, this.aims ? pitch * weight : 0.0);
         if (fix != null && weight < 1.0) {
            List<CloverUnrealMove.Goal> arms = fix.arms.stream().map(g -> new CloverUnrealMove.Goal(g.left, g.weight * weight, g.target, g.pole)).toList();
            double[] hips = fix.hips == null ? null : CloverUnrealMove.scale(fix.hips, weight);
            double[] lf = fix.leftFoot == null ? null : CloverUnrealMove.scale(fix.leftFoot, weight);
            double[] rf = fix.rightFoot == null ? null : CloverUnrealMove.scale(fix.rightFoot, weight);
            fix = new CloverUnrealMove.Fix(fix.lean * weight, fix.turn * weight, hips, lf, rf, arms, fix.bladeWeight * weight, fix.aim, fix.face, fix.pitch);
         }

         return new CloverUnrealMove.Pose(at.data, at.seconds, this.shift(tick), fix);
      }
   }

   private record Weapon(int hand, double[] grip, double[][] rotations, double[] stations, double[] holds) {
   }
}
