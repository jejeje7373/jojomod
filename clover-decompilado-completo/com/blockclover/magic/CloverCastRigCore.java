package com.blockclover.magic;

import com.blockclover.combat.CombatRules;
import com.blockclover.magic.motion.LotusSmokeMotion;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import org.joml.Matrix4d;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

public final class CloverCastRigCore {
   private static final double DEG = Math.PI / 180.0;
   private static final int TPS = 20;
   private static final double LEAD = 0.6;
   private static final double BLEND = 0.1;
   private static final double[] IDENTITY = new double[]{1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0};
   private static final double[] ROOT = new double[]{0.0625, 0.0, 0.0, 0.0, 0.0, 0.0625, 0.0, 0.0, 0.0, 0.0, 0.0625, 0.0, 0.0, 0.0, 0.0, 1.0};
   private static final Map<String, String> ANCHOR_NAMES = Map.of(
      "right_hand", "rightHand", "left_hand", "leftHand", "head", "head", "eye", "eye", "chest", "chest", "right_leg", "rightLeg", "left_leg", "leftLeg"
   );
   private static final Map<String, CloverCastTable.Anchor> LEG_ANCHORS = Map.of(
      "rightLeg",
      new CloverCastTable.Anchor("bipedRightLeg", new double[]{2.0, 12.0, 0.0}),
      "leftLeg",
      new CloverCastTable.Anchor("bipedLeftLeg", new double[]{-2.0, 12.0, 0.0})
   );
   private static final Map<String, double[]> TARGET_POINTS = Map.of(
      "target_feet", new double[]{0.0, 0.0, 0.0}, "target_chest", new double[]{0.0, 19.2, 0.0}, "target_head", new double[]{0.0, 28.0, 0.0}
   );
   private static final Map<String, double[]> CASTER_PIVOTS = Map.of(
      "biped",
      new double[]{0.0, 0.0, 0.0},
      "bipedHead",
      new double[]{0.0, 24.0, 0.0},
      "bipedBody",
      new double[]{0.0, 24.0, 0.0},
      "bipedRightArm",
      new double[]{5.0, 22.0, 0.0},
      "bipedLeftArm",
      new double[]{-5.0, 22.0, 0.0},
      "bipedRightLeg",
      new double[]{2.0, 12.0, 0.0},
      "bipedLeftLeg",
      new double[]{-2.0, 12.0, 0.0}
   );
   private static final double[] FP_PALM = new double[]{1.0, -10.0, 0.0};
   private static final double[] FP_OFF_PALM = new double[]{-1.0, -10.0, 0.0};
   private static final String[] OPEN_SCALED = new String[]{"cover_front", "spine"};
   private static final double FULL_OPEN = 180.0;
   public static final double AIM_CHEST = 1.2;
   public static final double AIM_FACE = 0.3;
   private final Map<String, CloverCastTable.Anchor> anchors;
   private final double poseStart;
   private final double end;
   private final double impact;
   private final double summon;
   private final double release;
   private final double dissipate;
   private final boolean targetReacts;
   @Nullable
   private final JsonObject fpArm;
   private final CloverClipCore.Clip castClip;
   private final Map<String, CloverCastRigCore.GeoBone> book;
   private final Map<String, CloverClipCore.Clip> bookClips;
   private final double[] bookEntryAt;
   private final String[] bookEntryClip;
   private final Map<String, CloverClipCore.BonePose>[] bookPrevAt;
   private final Map<String, CloverClipCore.BonePose>[] bookZeroAt;
   private final CloverCastTable.Follow follow;
   private final double bobAmp;
   private final double bobPeriod;
   private final double open;
   private final double placeScale;
   @Nullable
   private CloverBookPlacement placement;
   @Nullable
   private CloverSwordAbility sword;
   @Nullable
   private CloverClipCore.Clip leftFlank;
   @Nullable
   private CloverUnrealMove.Spec unreal;
   private boolean liveWalk;
   private boolean liveCart;
   private boolean firstPersonArm;
   private double vehicleStart;
   @Nullable
   private CloverUnrealMove.Timeline takes;
   @Nullable
   private CloverUnrealMove.Timeline leftTakes;
   private boolean aimPoint;
   private boolean upper;
   private boolean bothCastingArms;
   private double interruptFrom = Double.NaN;
   private static final Map<String, CloverCastRigCore> CACHE = new HashMap<>();
   private static final float[] SIN = new float[65536];
   private static final double[] ZERO3;
   private static final double[] ONE3;
   public static final double AIM_ARM_MAX = Math.PI * 2.0 / 9.0;
   private static final double TORSO_TURN_MAX = Math.PI / 4;

   public static CloverCastRigCore.Target target(boolean point, double[] aim) {
      return point
         ? new CloverCastRigCore.Target(aim[0], 0.3 - aim[2], aim[1] - 1.2)
         : new CloverCastRigCore.Target(0.0, Math.hypot(aim[0], aim[2]), Math.max(0.0, aim[1] - 1.2));
   }

   public static synchronized CloverCastRigCore forMove(String moveId) {
      CloverCastRigCore rig = CACHE.get(moveId);
      if (rig == null) {
         try {
            rig = load(moveId);
         } catch (IOException var3) {
            throw new UncheckedIOException(var3);
         }

         CACHE.put(moveId, rig);
      }

      return rig;
   }

   private static CloverCastRigCore load(String moveId) throws IOException {
      return load(moveId, CloverClipCore.CLASSPATH);
   }

   public static CloverCastRigCore load(String moveId, CloverClipCore.Source source) throws IOException {
      return load(moveId, source, false);
   }

   public static CloverCastRigCore load(String moveId, CloverClipCore.Source source, boolean crouch) throws IOException {
      CloverCastTable table = CloverCastTable.get();
      JsonObject move = source.read("/assets/blockclover/moves/" + moveId + ".json");
      if (crouch) {
         JsonObject variant = move.getAsJsonObject("crouch");
         if (variant == null) {
            throw new IOException("Missing crouch cast for " + moveId);
         }

         for (String field : List.of("unreal", "fpArm")) {
            if (variant.has(field)) {
               move.add(field, variant.get(field));
            }
         }
      }

      JsonObject cast = move.getAsJsonObject("cast");
      String castId = cast.get("id").getAsString();
      CloverCastTable.CastRow row = table.cast(castId);
      if (row == null) {
         throw new IOException("move " + moveId + ": cast " + castId + " is not in grimoire/casts.json");
      } else {
         row = merged(row, cast);
         CloverClipCore.Clip clip = CloverClipCore.parseAnimations(
               source.read("/assets/blockclover/geckolib/animations/moves/" + moveId + "/caster.animation.json")
            )
            .get("cast_" + castId);
         if (clip == null) {
            throw new IOException("move " + moveId + ": caster.animation.json has no cast_" + castId);
         } else {
            String grimoire = row.grimoire();
            JsonObject geo = source.read("/assets/blockclover/geckolib/models/grimoire/" + grimoire + ".geo.json");
            Map<String, CloverClipCore.Clip> bookClips = CloverClipCore.parseAnimations(
               source.read("/assets/blockclover/geckolib/animations/grimoire/" + grimoire + ".animation.json")
            );
            JsonObject fpArm = move.has("fpArm") && move.get("fpArm").isJsonObject()
               ? move.getAsJsonObject("fpArm")
               : (cast.has("fpArm") && cast.get("fpArm").isJsonObject() ? cast.getAsJsonObject("fpArm") : null);
            String start = cast.getAsJsonObject("pose").get("start").getAsString();
            CloverCastRigCore rig = new CloverCastRigCore(table, row, row.beat(start), fpArm, clip, geo, bookClips);
            rig.placement = CloverBookPlacement.of(table, row, cast.getAsJsonObject("book"));
            rig.sword = CloverSwordAbility.parse(cast);
            rig.aimPoint = is(move, "aim", "point");
            rig.upper = is(move, "layer", "upper") || CloverHeathKit.isPage(moveId);
            rig.bothCastingArms = is(move, "upperArms", "both");
            if (move.has("recovery") && move.getAsJsonObject("recovery").has("interruptFrom")) {
               rig.interruptFrom = CombatRules.time(move.getAsJsonObject("recovery").get("interruptFrom").getAsString(), row.beats());
            }

            rig.unreal = CloverUnrealMove.parse(move);
            JsonObject track = move.getAsJsonObject("unreal");
            rig.firstPersonArm = track != null && track.has("firstPersonArm") && track.get("firstPersonArm").getAsBoolean();
            rig.liveWalk = track != null && track.has("followRoot") && track.get("followRoot").getAsBoolean();
            rig.liveCart = move.has("casterRide") && moveId.equals("lotus_bustling_lazy_vehicle");
            rig.vehicleStart = rig.liveCart ? row.beat("travel") : 0.0;
            if (rig.sword != null && rig.sword.flank() && rig.unreal == null) {
               rig.leftFlank = CloverClipCore.parseAnimations(
                     source.read("/assets/blockclover/geckolib/animations/moves/" + moveId + "/caster_left.animation.json")
                  )
                  .get("cast_" + castId);
            }

            return rig;
         }
      }
   }

   static CloverCastTable.CastRow merged(CloverCastTable.CastRow row, JsonObject cast) {
      Map<String, Double> beats = row.beats();
      if (cast.has("beats") && cast.get("beats").isJsonObject()) {
         beats = new LinkedHashMap<>();

         for (Entry<String, JsonElement> e : cast.getAsJsonObject("beats").entrySet()) {
            beats.put(e.getKey(), e.getValue().getAsDouble());
         }
      }

      JsonObject book = cast.has("book") && cast.get("book").isJsonObject() ? cast.getAsJsonObject("book") : new JsonObject();
      String placement = book.has("placement") ? book.get("placement").getAsString() : row.placement();
      String from = book.has("from") ? book.get("from").getAsString() : row.bookFrom();
      return new CloverCastTable.CastRow(
         row.id(), row.label(), row.look(), row.grimoire(), row.targetDistance(), beats, row.lingerTicks(), placement, from, row.targetReacts()
      );
   }

   CloverCastRigCore(
      CloverCastTable table,
      CloverCastTable.CastRow row,
      double poseStart,
      @Nullable JsonObject fpArm,
      CloverClipCore.Clip castClip,
      JsonObject bookGeo,
      Map<String, CloverClipCore.Clip> bookClips
   ) {
      this.anchors = table.anchors();
      this.poseStart = poseStart;
      this.end = row.beat("end");
      this.impact = row.beat("impact");
      this.summon = row.beat("summon");
      this.release = row.beat("release");
      this.dissipate = row.beat("dissipate");
      this.targetReacts = row.targetReacts();
      this.fpArm = fpArm;
      this.castClip = castClip;
      this.book = geoRig(bookGeo);
      this.bookClips = bookClips;
      this.bookEntryAt = new double[]{
         Double.NEGATIVE_INFINITY, row.beat("flip") / 20.0, row.beat("glow") / 20.0, row.beat("dissipate") / 20.0, this.end / 20.0
      };
      this.bookEntryClip = new String[]{"open", "flip", "cast", "close", "open"};
      Map<String, CloverClipCore.BonePose>[] zeroAt = new Map[this.bookEntryClip.length];

      for (int i = 0; i < this.bookEntryClip.length; i++) {
         CloverClipCore.Clip c = bookClips.get(this.bookEntryClip[i]);
         zeroAt[i] = c == null ? Map.of() : c.sample(0.0);
      }

      this.bookZeroAt = zeroAt;
      Map<String, CloverClipCore.BonePose>[] prevAt = new Map[this.bookEntryClip.length];
      this.bookPrevAt = prevAt;

      for (int i = 1; i < this.bookEntryClip.length; i++) {
         prevAt[i] = this.bookAtIndex(i - 1, this.bookEntryAt[i]);
      }

      this.follow = table.follow();
      JsonObject place = table.placements().get(row.placement() != null && table.placements().containsKey(row.placement()) ? row.placement() : "float_front");
      JsonObject bob = place.has("bob") && place.get("bob").isJsonObject() ? place.getAsJsonObject("bob") : null;
      this.bobAmp = bob == null ? 0.0 : bob.get("amp").getAsDouble();
      this.bobPeriod = bob == null ? 0.0 : bob.get("periodTicks").getAsDouble();
      this.open = place.has("open") ? place.get("open").getAsDouble() : 180.0;
      this.placeScale = place.has("scale") ? place.get("scale").getAsDouble() : 1.0;
   }

   static boolean is(@Nullable JsonObject move, String key, String value) {
      return move != null && move.has(key) && move.get(key).isJsonPrimitive() && value.equals(move.get(key).getAsString());
   }

   public boolean aimPoint() {
      return this.aimPoint;
   }

   public boolean upper() {
      return this.upper;
   }

   public double interruptFrom() {
      return this.interruptFrom;
   }

   public CloverClipCore.Clip castClip() {
      return this.castClip;
   }

   public double poseStart() {
      return this.poseStart;
   }

   public double end() {
      return this.end;
   }

   public double beatForExit(boolean landing) {
      return landing ? this.impact : this.dissipate;
   }

   @Nullable
   public CloverSwordAbility sword() {
      return this.sword;
   }

   @Nullable
   public JsonObject fpArm() {
      return this.fpArm;
   }

   public boolean hasFpOffArm() {
      if (this.fpArm != null && this.fpArm.has("off") && this.fpArm.get("off").isJsonObject()) {
         JsonElement keys = this.fpArm.getAsJsonObject("off").get("keys");
         return keys != null && keys.isJsonArray() && !keys.getAsJsonArray().isEmpty();
      } else {
         return false;
      }
   }

   static double[] mul(double[] a, double[] b) {
      double[] o = new double[16];

      for (int c = 0; c < 4; c++) {
         for (int r = 0; r < 4; r++) {
            o[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3];
         }
      }

      return o;
   }

   static double[] trs(double[] t, double[] euler, double[] s) {
      double x = euler[0];
      double y = euler[1];
      double z = euler[2];
      double cx = StrictMath.cos(x);
      double sx = StrictMath.sin(x);
      double cy = StrictMath.cos(y);
      double sy = StrictMath.sin(y);
      double cz = StrictMath.cos(z);
      double sz = StrictMath.sin(z);
      double[] right = new double[]{cz * cy, sz * cy, -sy};
      double[] up = new double[]{cz * sy * sx - sz * cx, sz * sy * sx + cz * cx, cy * sx};
      double[] back = new double[]{cz * sy * cx + sz * sx, sz * sy * cx - cz * sx, cy * cx};
      return new double[]{
         right[0] * s[0],
         right[1] * s[0],
         right[2] * s[0],
         0.0,
         up[0] * s[1],
         up[1] * s[1],
         up[2] * s[1],
         0.0,
         back[0] * s[2],
         back[1] * s[2],
         back[2] * s[2],
         0.0,
         t[0],
         t[1],
         t[2],
         1.0
      };
   }

   private static double[] trs(double[] t, double[] euler) {
      return trs(t, euler, new double[]{1.0, 1.0, 1.0});
   }

   static double[] apply(double[] m, double[] p) {
      return new double[]{
         m[0] * p[0] + m[4] * p[1] + m[8] * p[2] + m[12], m[1] * p[0] + m[5] * p[1] + m[9] * p[2] + m[13], m[2] * p[0] + m[6] * p[1] + m[10] * p[2] + m[14]
      };
   }

   private static double[] unit(double[] v) {
      double l = CloverMoveCore.hypot(v[0], v[1], v[2]);
      if (l == 0.0) {
         l = 1.0;
      }

      return new double[]{v[0] / l, v[1] / l, v[2] / l};
   }

   private static CloverMoveCore.Frame frameOf(double[] m, double[] at) {
      return new CloverMoveCore.Frame(at, unit(new double[]{m[0], m[1], m[2]}), unit(new double[]{m[4], m[5], m[6]}), unit(new double[]{-m[8], -m[9], -m[10]}));
   }

   public static double[] fpArmMatrix(CloverClipCore.ArmPose motion) {
      double[] p = motion.pos();
      double[] r = motion.rot();
      double[][] chain = new double[][]{
         trs(new double[]{0.64000005 + p[0], -0.6 + p[1], -0.71999997 + p[2]}, new double[]{0.0, Math.PI / 4, 0.0}),
         trs(new double[]{-1.0, 3.6, 3.5}, new double[]{0.0, 0.0, Math.PI * 2.0 / 3.0}),
         trs(new double[]{0.0, 0.0, 0.0}, new double[]{Math.PI * 10.0 / 9.0, 0.0, 0.0}),
         trs(new double[]{0.0, 0.0, 0.0}, new double[]{0.0, -Math.PI * 3.0 / 4.0, 0.0}),
         trs(new double[]{5.6, 0.0, 0.0}, new double[]{0.0, 0.0, 0.0}),
         trs(new double[]{-0.3125, 0.125, 0.0}, new double[]{r[0] * (Math.PI / 180.0), r[1] * (Math.PI / 180.0), 0.1 + r[2] * (Math.PI / 180.0)}),
         {-0.0625, 0.0, 0.0, 0.0, 0.0, -0.0625, 0.0, 0.0, 0.0, 0.0, 0.0625, 0.0, 0.0, 0.0, 0.0, 1.0}
      };
      double[] m = chain[0];

      for (int i = 1; i < chain.length; i++) {
         m = mul(m, chain[i]);
      }

      return m;
   }

   public static double[] fpOffArmMatrix(CloverClipCore.ArmPose motion) {
      double[] m = fpArmMatrix(motion);

      for (int i = 0; i < 16; i++) {
         if (i % 4 == 0 != i < 4) {
            m[i] = -m[i];
         }
      }

      return m;
   }

   static double[] viewMatrix(CloverCastRigCore.View v) {
      double[] f = unit(new double[]{v.fwdX(), v.fwdY(), v.fwdZ()});
      double[] r = unit(new double[]{f[1] * 0.0 - f[2] * 1.0, f[2] * 0.0 - f[0] * 0.0, f[0] * 1.0 - f[1] * 0.0});
      double[] u = new double[]{r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0]};
      return new double[]{r[0], r[1], r[2], 0.0, u[0], u[1], u[2], 0.0, -f[0], -f[1], -f[2], 0.0, v.eyeX(), v.eyeY(), v.eyeZ(), 1.0};
   }

   private static double mthSin(double x) {
      return SIN[(int)(((long)(x * 10430.378350470453) % 65536L + 65536L) % 65536L)];
   }

   private static double mthCos(double x) {
      return SIN[(int)(((long)(x * 10430.378350470453 + 16384.0) % 65536L + 65536L) % 65536L)];
   }

   static Map<String, CloverClipCore.BonePose> idlePose(double t) {
      double age = t * 20.0;
      double bobZ = mthCos(age * 0.09) * 0.05 + 0.05;
      double bobX = mthSin(age * 0.067) * 0.05;
      Map<String, CloverClipCore.BonePose> pose = new LinkedHashMap<>();
      pose.put("bipedHead", rot(0.0, 0.0, 0.0));
      pose.put("bipedBody", rot(0.0, 0.0, 0.0));
      pose.put("bipedRightArm", rot(bobX, 0.0, bobZ));
      pose.put("bipedLeftArm", rot(-bobX, 0.0, -bobZ));
      pose.put("bipedRightLeg", rot(0.0, 0.005, 0.005));
      pose.put("bipedLeftLeg", rot(0.0, -0.005, -0.005));
      return pose;
   }

   private static CloverClipCore.BonePose rot(double vx, double vy, double vz) {
      return new CloverClipCore.BonePose(new double[]{-vx, -vy, vz}, null, null);
   }

   private static Map<String, CloverClipCore.BonePose> blendPoses(Map<String, CloverClipCore.BonePose> from, Map<String, CloverClipCore.BonePose> to, double k) {
      if (!(k >= 1.0) && from != null) {
         if (k <= 0.0) {
            return from;
         } else {
            Map<String, CloverClipCore.BonePose> out = new LinkedHashMap<>((from.size() + to.size()) * 2);

            for (Entry<String, CloverClipCore.BonePose> e : from.entrySet()) {
               String name = e.getKey();
               CloverClipCore.BonePose a = e.getValue();
               CloverClipCore.BonePose b = to.get(name);
               out.put(
                  name,
                  new CloverClipCore.BonePose(
                     lerp(a == null ? null : a.rot(), b == null ? null : b.rot(), ZERO3, k),
                     lerp(a == null ? null : a.pos(), b == null ? null : b.pos(), ZERO3, k),
                     lerp(a == null ? null : a.scale(), b == null ? null : b.scale(), ONE3, k)
                  )
               );
            }

            for (Entry<String, CloverClipCore.BonePose> e : to.entrySet()) {
               String name = e.getKey();
               if (!from.containsKey(name)) {
                  CloverClipCore.BonePose b = e.getValue();
                  out.put(
                     name,
                     new CloverClipCore.BonePose(
                        lerp(null, b == null ? null : b.rot(), ZERO3, k),
                        lerp(null, b == null ? null : b.pos(), ZERO3, k),
                        lerp(null, b == null ? null : b.scale(), ONE3, k)
                     )
                  );
               }
            }

            return out;
         }
      } else {
         return to;
      }
   }

   private static double[] lerp(double[] a, double[] b, double[] rest, double k) {
      if (a == null && b == null) {
         return rest;
      } else {
         double[] x = a == null ? rest : a;
         double[] y = b == null ? rest : b;
         return new double[]{x[0] + (y[0] - x[0]) * k, x[1] + (y[1] - x[1]) * k, x[2] + (y[2] - x[2]) * k};
      }
   }

   private double casterAt(int i) {
      return i == 0 ? -0.1 : (i == 1 ? 0.6 + this.poseStart / 20.0 : 0.6 + this.end / 20.0);
   }

   private Map<String, CloverClipCore.BonePose> casterSample(int i, double s) {
      return i == 1 ? this.castClip.sample(s) : (i == 0 ? idlePose(s) : idlePose(s + 0.6 + this.end / 20.0 + 0.1));
   }

   public static double aimPitch(double targetDistance, double targetHeight, double feetY) {
      double h = targetHeight - feetY;
      return h == 0.0 ? 0.0 : Math.max(-Math.PI * 2.0 / 9.0, Math.min(Math.PI * 2.0 / 9.0, StrictMath.atan2(h, targetDistance)));
   }

   public double aimWeight(double tick) {
      return this.sword != null ? 0.0 : ramp(tick, this.summon, this.release) * (1.0 - ramp(tick, this.dissipate, this.end));
   }

   static double ramp(double tick, double a, double b) {
      if (!(b > a)) {
         return tick >= a ? 1.0 : 0.0;
      } else {
         double k = Math.min(1.0, Math.max(0.0, (tick - a) / (b - a)));
         return k * k * (3.0 - 2.0 * k);
      }
   }

   public Map<String, CloverClipCore.BonePose> aimArms(Map<String, CloverClipCore.BonePose> pose, double tick, double pitch) {
      double a = pitch != 0.0 ? pitch * this.aimWeight(tick) : 0.0;
      if (a == 0.0) {
         return pose;
      } else {
         Map<String, CloverClipCore.BonePose> out = new LinkedHashMap<>(pose);

         for (String bone : new String[]{"bipedRightArm", "bipedLeftArm"}) {
            CloverClipCore.BonePose p = out.get(bone);
            double[] r = p != null && p.rot() != null ? p.rot() : new double[]{0.0, 0.0, 0.0};
            out.put(bone, new CloverClipCore.BonePose(new double[]{r[0] + a, r[1], r[2]}, p == null ? null : p.pos(), p == null ? null : p.scale()));
         }

         return out;
      }
   }

   public Map<String, CloverClipCore.BonePose> layered(Map<String, CloverClipCore.BonePose> cast, double tick, CloverCastRigCore.Layer layer) {
      if (layer.weight() <= 0.0) {
         return cast;
      } else {
         Map<String, CloverClipCore.BonePose> base = layer.base();
         Map<String, CloverClipCore.BonePose> moving = new LinkedHashMap<>(base);
         double k = ramp(tick, this.poseStart, this.release) * (1.0 - ramp(tick, this.dissipate, this.end));
         double yaw = rot(cast, "bipedBody")[1] + rot(cast, "biped")[1] - layer.turn();
         double[] torso = rot(base, "bipedBody");
         double[] turned = new double[]{torso[0], torso[1] + k * Math.max(-Math.PI / 4, Math.min(Math.PI / 4, 0.6 * yaw)), torso[2]};
         CloverClipCore.BonePose body = base.get("bipedBody");
         moving.put("bipedBody", new CloverClipCore.BonePose(turned, body == null ? null : body.pos(), body == null ? null : body.scale()));
         Quaterniond baseToCast = quat(rot(base, "biped")).conjugate().rotateY(-layer.turn()).mul(quat(rot(cast, "biped")));

         for (int side = -1; side <= 1; side += 2) {
            String bone = side > 0 ? "bipedRightArm" : "bipedLeftArm";
            CloverClipCore.BonePose arm = base.get(bone);
            Vector3d a = quat(torso).transform(new Vector3d(5 * side, -2.0, 0.0));
            Vector3d b = quat(turned).transform(new Vector3d(5 * side, -2.0, 0.0));
            double[] p = arm != null && arm.pos() != null ? arm.pos() : new double[3];
            double[] armRotation = rot(base, bone);
            if (side > 0 || this.bothCastingArms) {
               armRotation = mix(armRotation, baseToCast.mul(quat(rot(cast, bone)), new Quaterniond()), k);
            }

            moving.put(
               bone,
               new CloverClipCore.BonePose(armRotation, new double[]{p[0] + b.x - a.x, p[1] + b.y - a.y, p[2] + b.z - a.z}, arm == null ? null : arm.scale())
            );
         }

         if (layer.weight() >= 1.0) {
            return moving;
         } else {
            Map<String, CloverClipCore.BonePose> out = new LinkedHashMap<>(CloverClipCore.blend(cast, moving, layer.weight() * 2.0));

            for (String bone : new String[]{"bipedRightArm", "bipedLeftArm"}) {
               CloverClipCore.BonePose arm = out.get(bone);
               out.put(bone, new CloverClipCore.BonePose(mix(rot(cast, bone), quat(rot(moving, bone)), layer.weight()), arm.pos(), arm.scale()));
            }

            return out;
         }
      }
   }

   private static double[] rot(Map<String, CloverClipCore.BonePose> pose, String bone) {
      CloverClipCore.BonePose p = pose.get(bone);
      return p != null && p.rot() != null ? p.rot() : new double[3];
   }

   private static Quaterniond quat(double[] rot) {
      return new Quaterniond().rotationZYX(rot[2], rot[1], rot[0]);
   }

   private static double[] mix(double[] from, Quaterniond to, double k) {
      Vector3d e = quat(from).slerp(to, k).getEulerAnglesZYX(new Vector3d());
      return new double[]{e.x, e.y, e.z};
   }

   public boolean hasTakes() {
      return this.unreal != null;
   }

   @Nullable
   public synchronized CloverUnrealMove.Timeline takes(int side) {
      if (this.unreal == null) {
         return null;
      } else if (side < 0 && this.unreal.left() != null) {
         return this.leftTakes == null ? (this.leftTakes = new CloverUnrealMove.Timeline(this.unreal.forSide(side))) : this.leftTakes;
      } else {
         return this.takes == null ? (this.takes = new CloverUnrealMove.Timeline(this.unreal)) : this.takes;
      }
   }

   @Nullable
   public CloverUnrealMove.Pose takePose(double tick, CloverCastRigCore.Situation sit) {
      return this.takePose(tick, sit, null);
   }

   @Nullable
   public CloverUnrealMove.Pose takePose(double tick, CloverCastRigCore.Situation sit, @Nullable CloverUnrealMove.Sample sample) {
      CloverUnrealMove.Timeline timeline = this.takes(sit.side());
      if (timeline == null) {
         return null;
      } else {
         CloverUnrealMove.Pose pose = timeline.pose(
            tick,
            (anchor, k) -> this.frameAt(anchor, k, unposed(sit)),
            timeline.aims() ? aimPitch(sit.targetDistance(), sit.targetHeight(), sit.feetY()) * this.aimWeight(tick) : 0.0,
            sample
         );
         if (this.liveWalk) {
            pose.removeAuthoredWalk();
         }

         if (this.liveCart) {
            double[] seat = LotusSmokeMotion.cartAt(tick, this.vehicleStart, this.impact, CloverLotusKit.page("lotus_bustling_lazy_vehicle").distance());
            pose.subtractTravel(seat[0] * 16.0, seat[1] * 16.0, seat[2] * 16.0);
         }

         return pose;
      }
   }

   private static CloverCastRigCore.Situation unposed(CloverCastRigCore.Situation sit) {
      return new CloverCastRigCore.Situation(
         sit.targetDistance(), sit.targetHeight() - sit.feetY(), 0.0, null, sit.bookYaw(), sit.startTick(), sit.side(), sit.targetX(), sit.layer()
      );
   }

   public Map<String, CloverClipCore.BonePose> casterPose(double tick) {
      return this.casterPose(tick, 1);
   }

   public CloverClipCore.Clip castClip(int side) {
      return side < 0 && this.leftFlank != null ? this.leftFlank : this.castClip;
   }

   public Map<String, CloverClipCore.BonePose> casterPose(double tick, int side) {
      if (this.sword != null) {
         CloverClipCore.Clip clip = this.castClip(side);
         return clip.sample(Math.min(clip.length, Math.max(0.0, (tick - this.poseStart) / 20.0 - 0.1)));
      } else {
         double t = 0.6 + tick / 20.0;
         int i = 0;

         for (int k = 0; k < 3; k++) {
            if (this.casterAt(k) <= t) {
               i = k;
            }
         }

         return this.casterAtIndex(i, t);
      }
   }

   private Map<String, CloverClipCore.BonePose> casterAtIndex(int i, double t) {
      double since = t - this.casterAt(i);
      if (i > 0 && since < 0.1) {
         Map<String, CloverClipCore.BonePose> prev = this.casterAtIndex(i - 1, this.casterAt(i));
         return blendPoses(prev, this.casterSample(i, 0.0), Math.max(0.0, since) / 0.1);
      } else {
         double s = Math.max(0.0, t - this.casterAt(i) - 0.1);
         if (i == 1) {
            s = Math.min(s, this.castClip.length);
         }

         return this.casterSample(i, s);
      }
   }

   private static double[] casterBone(Map<String, CloverClipCore.BonePose> pose, String name) {
      double[] root = local(CASTER_PIVOTS.get("biped"), new double[]{0.0, 0.0, 0.0}, new double[]{0.0, 0.0, 0.0}, pose.get("biped"));
      return name.equals("biped") ? root : mul(root, local(CASTER_PIVOTS.get(name), CASTER_PIVOTS.get("biped"), new double[]{0.0, 0.0, 0.0}, pose.get(name)));
   }

   private static double[] local(double[] pivot, double[] parentPivot, double[] restRot, @Nullable CloverClipCore.BonePose p) {
      double[] pos = p != null && p.pos() != null ? p.pos() : new double[]{0.0, 0.0, 0.0};
      double[] r = p != null && p.rot() != null ? p.rot() : new double[]{0.0, 0.0, 0.0};
      double[] s = p != null && p.scale() != null ? p.scale() : new double[]{1.0, 1.0, 1.0};
      return trs(
         new double[]{pivot[0] - parentPivot[0] + pos[0], pivot[1] - parentPivot[1] + pos[1], pivot[2] - parentPivot[2] + pos[2]},
         new double[]{restRot[0] + r[0], restRot[1] + r[1], restRot[2] + r[2]},
         new double[]{s[0] == 0.0 ? 1.0E-4 : s[0], s[1] == 0.0 ? 1.0E-4 : s[1], s[2] == 0.0 ? 1.0E-4 : s[2]}
      );
   }

   public CloverMoveCore.Frame frame(String name, double tick, CloverCastRigCore.Situation sit) {
      double[] travel = this.sword == null ? null : this.sword.travel(tick, sit.targetDistance(), sit.side());
      CloverMoveCore.Frame f = this.frameAt(name, tick, sit);
      if (travel != null && !name.startsWith("target_") && (this.unreal != null || sit.view() == null || !name.endsWith("_hand"))) {
         if (this.sword.flank()) {
            double angle = this.sword.bodyYaw(tick, sit.side());
            double c = Math.cos(angle);
            double s = Math.sin(angle);

            for (double[] v : new double[][]{f.at(), f.right(), f.up(), f.forward()}) {
               double x = v[0];
               double z = v[2];
               v[0] = c * x + s * z;
               v[2] = -s * x + c * z;
            }
         }

         for (int i = 0; i < 3; i++) {
            f.at()[i] += travel[i];
         }
      }

      return f;
   }

   private CloverMoveCore.Frame frameAt(String name, double tick, CloverCastRigCore.Situation sit) {
      if (name.equals("book")) {
         return this.bookFrame(tick, sit);
      } else {
         double[] tp = TARGET_POINTS.get(name);
         if (tp != null) {
            double since = tick - this.impact;
            double k = since / 3.0;
            double bump = this.targetReacts && since > 0.0 ? k * StrictMath.exp(1.0 - k) : 0.0;
            double push = 0.15 * bump;
            double lean = 0.25 * bump;
            double[] m = mul(
               trs(new double[]{sit.targetX(), sit.targetHeight(), -sit.targetDistance() - push}, new double[]{0.0, Math.PI, 0.0}),
               trs(new double[]{0.0, 0.0, 0.0}, new double[]{lean, 0.0, 0.0})
            );
            return frameOf(m, apply(m, new double[]{tp[0] / 16.0, tp[1] / 16.0, tp[2] / 16.0}));
         } else if (this.unreal == null
            || !CloverUnrealMove.Pose.hasAnchor(name)
            || this.firstPersonArm && sit.view() != null && (name.equals("right_hand") || name.equals("left_hand") && this.hasFpOffArm())) {
            String id = ANCHOR_NAMES.get(name);
            if (id == null) {
               throw new IllegalArgumentException(
                  "anchor " + name + ": one of book, right_hand, left_hand, head, eye, chest, target_feet, target_chest, target_head"
               );
            } else {
               CloverCastRigCore.View view = sit.view();
               if (name.equals("right_hand") && view != null) {
                  return fpHand(view, this.fpArm, tick, false);
               } else if (name.equals("left_hand") && view != null && this.hasFpOffArm()) {
                  return fpHand(view, this.fpArm, tick, true);
               } else {
                  CloverCastTable.Anchor a = LEG_ANCHORS.containsKey(id) ? LEG_ANCHORS.get(id) : this.anchors.get(id);
                  Map<String, CloverClipCore.BonePose> pose = this.aimArms(
                     this.casterPose(tick, sit.side()), tick, aimPitch(sit.targetDistance(), sit.targetHeight(), sit.feetY())
                  );
                  CloverCastRigCore.Layer layer = sit.layer();
                  CloverMoveCore.Frame f = casterFrame(a, layer == null ? pose : this.layered(pose, tick, layer));
                  if (layer != null) {
                     double c = Math.cos(layer.turn());
                     double s = Math.sin(layer.turn());

                     for (double[] v : new double[][]{f.at(), f.right(), f.up(), f.forward()}) {
                        double x = v[0];
                        double z = v[2];
                        v[0] = c * x + s * z;
                        v[2] = -s * x + c * z;
                     }
                  }

                  f.at()[1] += sit.feetY();
                  return f;
               }
            }
         } else {
            CloverMoveCore.Frame f = this.takePose(tick, sit).anchor(name);
            f.at()[1] += sit.feetY();
            return f;
         }
      }
   }

   static CloverMoveCore.Frame casterFrame(Map<String, CloverCastTable.Anchor> anchors, String name, Map<String, CloverClipCore.BonePose> pose) {
      return casterFrame(anchors.get(ANCHOR_NAMES.get(name)), pose);
   }

   public boolean firstPersonArm() {
      return this.firstPersonArm;
   }

   static CloverMoveCore.Frame fpHand(CloverCastRigCore.View view, JsonObject fpArm, double tick, boolean off) {
      CloverClipCore.ArmPose arm = CloverClipCore.fpArmAt(fpArm, tick, off);
      double[] m = mul(viewMatrix(view), off ? fpOffArmMatrix(arm) : fpArmMatrix(arm));
      return frameOf(m, apply(m, off ? FP_OFF_PALM : FP_PALM));
   }

   private static CloverMoveCore.Frame casterFrame(CloverCastTable.Anchor a, Map<String, CloverClipCore.BonePose> pose) {
      CloverMoveCore.Frame f;
      if (a.bone() == null) {
         f = frameOf(IDENTITY, new double[]{a.at()[0] / 16.0, a.at()[1] / 16.0, a.at()[2] / 16.0});
      } else {
         double[] pivot = CASTER_PIVOTS.get(a.bone());
         double[] m = mul(ROOT, casterBone(pose, a.bone()));
         f = frameOf(m, apply(m, new double[]{a.at()[0] - pivot[0], a.at()[1] - pivot[1], a.at()[2] - pivot[2]}));
      }

      return f;
   }

   private static Map<String, CloverCastRigCore.GeoBone> geoRig(JsonObject geo) {
      JsonObject g = geo.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
      Map<String, CloverCastRigCore.GeoBone> bones = new LinkedHashMap<>();

      for (JsonElement e : g.getAsJsonArray("bones")) {
         JsonObject b = e.getAsJsonObject();
         double[] p = b.has("pivot") ? CloverMoveDef.numbers(b.getAsJsonArray("pivot")) : new double[]{0.0, 0.0, 0.0};
         double[] r = b.has("rotation") ? CloverMoveDef.numbers(b.getAsJsonArray("rotation")) : new double[]{0.0, 0.0, 0.0};
         double boneInflate = b.has("inflate") ? b.get("inflate").getAsDouble() : 0.0;
         List<double[][]> boxes = new ArrayList<>();
         if (b.has("cubes")) {
            for (JsonElement ce : b.getAsJsonArray("cubes")) {
               JsonObject c = ce.getAsJsonObject();
               double[] o = c.has("origin") ? CloverMoveDef.numbers(c.getAsJsonArray("origin")) : new double[]{0.0, 0.0, 0.0};
               double[] s = c.has("size") ? CloverMoveDef.numbers(c.getAsJsonArray("size")) : new double[]{0.0, 0.0, 0.0};
               double inf = c.has("inflate") ? c.get("inflate").getAsDouble() : boneInflate;
               boxes.add(new double[][]{{-(o[0] + s[0]) - inf, -o[0] + inf}, {o[1] - inf, o[1] + s[1] + inf}, {o[2] - inf, o[2] + s[2] + inf}});
            }
         }

         String name = b.get("name").getAsString();
         bones.put(
            name,
            new CloverCastRigCore.GeoBone(
               name,
               b.has("parent") && !b.get("parent").isJsonNull() ? b.get("parent").getAsString() : null,
               new double[]{-p[0], p[1], p[2]},
               new double[]{-r[0] * (Math.PI / 180.0), -r[1] * (Math.PI / 180.0), r[2] * (Math.PI / 180.0)},
               boxes
            )
         );
      }

      return bones;
   }

   private double[] bookBone(Map<String, CloverClipCore.BonePose> pose, String name, Map<String, double[]> memo) {
      double[] cached = memo.get(name);
      if (cached != null) {
         return cached;
      } else {
         CloverCastRigCore.GeoBone b = this.book.get(name);
         if (b == null) {
            throw new IllegalArgumentException("no bone " + name);
         } else {
            CloverCastRigCore.GeoBone parent = b.parent() != null ? this.book.get(b.parent()) : null;
            double[] l = local(b.pivot(), parent != null ? parent.pivot() : new double[]{0.0, 0.0, 0.0}, b.restRot(), pose.get(name));
            double[] m = parent != null ? mul(this.bookBone(pose, parent.name(), memo), l) : l;
            memo.put(name, m);
            return m;
         }
      }
   }

   Map<String, CloverClipCore.BonePose> bookPose(double tick, double startTick) {
      double t = tick / 20.0;
      int i = 0;

      for (int k = 0; k < this.bookEntryAt.length; k++) {
         if (this.bookEntryAt[k] <= t) {
            i = k;
         }
      }

      Map<String, CloverClipCore.BonePose> over = this.bookAtIndex(i, t);
      Map<String, CloverClipCore.BonePose> out = new LinkedHashMap<>();
      CloverClipCore.Clip fi = this.bookClips.get("float_idle");
      if (fi != null && fi.length > 0.0) {
         double s = (startTick + tick) / 20.0 % fi.length;
         out.putAll(fi.sample(s < 0.0 ? s + fi.length : s));
      }

      for (Entry<String, CloverClipCore.BonePose> e : over.entrySet()) {
         CloverClipCore.BonePose u = out.get(e.getKey());
         CloverClipCore.BonePose o = e.getValue();
         out.put(
            e.getKey(),
            u == null
               ? o
               : new CloverClipCore.BonePose(
                  o.rot() != null ? o.rot() : u.rot(), o.pos() != null ? o.pos() : u.pos(), o.scale() != null ? o.scale() : u.scale()
               )
         );
      }

      double kx = this.open / 180.0;
      if (kx != 1.0) {
         for (String name : OPEN_SCALED) {
            CloverClipCore.BonePose p = out.get(name);
            if (p != null && p.rot() != null) {
               out.put(name, new CloverClipCore.BonePose(new double[]{p.rot()[0], p.rot()[1] * kx, p.rot()[2]}, p.pos(), p.scale()));
            }
         }
      }

      return out;
   }

   private Map<String, CloverClipCore.BonePose> bookAtIndex(int i, double t) {
      CloverClipCore.Clip clip = this.bookClips.get(this.bookEntryClip[i]);
      double since = t - this.bookEntryAt[i];
      if (i > 0 && since < 0.1) {
         Map<String, CloverClipCore.BonePose> prev = this.bookPrevAt[i] != null ? this.bookPrevAt[i] : this.bookAtIndex(i - 1, this.bookEntryAt[i]);
         return blendPoses(prev, this.bookZeroAt[i], Math.max(0.0, since) / 0.1);
      } else if (clip == null) {
         return Map.of();
      } else {
         double s = Math.max(0.0, since - 0.1);
         s = this.bookEntryClip[i].equals("flip") && clip.length > 0.0 ? s % clip.length : Math.min(s, clip.length);
         return clip.sample(s);
      }
   }

   double[] bookHolder(double tick, CloverCastRigCore.Situation sit) {
      CloverBookFollow.Rest rest = CloverBookFollow.restOf(this.follow, 1, sit.view() != null);
      double yaw = sit.bookYaw();
      double c = StrictMath.cos(yaw);
      double s = StrictMath.sin(yaw);
      double[] at = rest.at();
      double[] pos = new double[]{at[0] * c + at[2] * s, sit.feetY() + at[1], -at[0] * s + at[2] * c};
      double bob = this.bobPeriod > 0.0 ? this.bobAmp * StrictMath.sin((Math.PI * 2) * (sit.startTick() + tick) / this.bobPeriod) : 0.0;
      double[] r = rest.rot();
      double[] rested = mul(
         trs(new double[]{pos[0], pos[1] + bob, pos[2]}, new double[]{0.0, yaw, 0.0}),
         trs(
            new double[]{0.0, 0.0, 0.0},
            new double[]{r[0] * (Math.PI / 180.0), r[1] * (Math.PI / 180.0), r[2] * (Math.PI / 180.0)},
            new double[]{this.placeScale, this.placeScale, this.placeScale}
         )
      );
      if (this.placement == null) {
         return rested;
      } else {
         boolean fp = sit.view() != null;
         return blend(rested, this.placement.matrix(tick, fp, fp ? sit.bookYaw() : 0.0, sit.feetY()), this.placement.weight(tick));
      }
   }

   private static double[] blend(double[] a, double[] b, double w) {
      if (w <= 0.0) {
         return a;
      } else if (w >= 1.0) {
         return b;
      } else {
         Matrix4d ma = new Matrix4d().set(a);
         Matrix4d mb = new Matrix4d().set(b);
         Vector3d at = ma.getTranslation(new Vector3d()).lerp(mb.getTranslation(new Vector3d()), w);
         Vector3d scale = ma.getScale(new Vector3d()).lerp(mb.getScale(new Vector3d()), w);
         Quaterniond q = ma.getUnnormalizedRotation(new Quaterniond()).slerp(mb.getUnnormalizedRotation(new Quaterniond()), w);
         return new Matrix4d().translationRotateScale(at, q, scale).get(new double[16]);
      }
   }

   private CloverMoveCore.Frame bookFrame(double tick, CloverCastRigCore.Situation sit) {
      double[] m = mul(mul(this.bookHolder(tick, sit), ROOT), this.bookBone(this.bookPose(tick, sit.startTick()), "grimoire", new HashMap<>()));
      return frameOf(m, new double[]{m[12], m[13], m[14]});
   }

   public double[][] bookRim(double tick, CloverCastRigCore.Situation sit) {
      Map<String, CloverClipCore.BonePose> pose = this.bookPose(tick, sit.startTick());
      Map<String, double[]> memo = new HashMap<>();
      double[] world = mul(this.bookHolder(tick, sit), ROOT);
      double[][] back = this.corners("cover_back", pose, memo, world);
      double[][] front = this.corners("cover_front", pose, memo, world);
      if (back != null && front != null) {
         double[][] loop = new double[][]{back[0], back[1], back[2], back[3], front[3], front[2], front[1], front[0]};
         double perimeter = 0.0;

         for (int i = 0; i < loop.length; i++) {
            double[] a = loop[i];
            double[] c = loop[(i + 1) % loop.length];
            perimeter += CloverMoveCore.hypot(c[0] - a[0], c[1] - a[1], c[2] - a[2]);
         }

         double st = Math.max(0.125, perimeter / 64.0);
         List<double[]> points = new ArrayList<>();

         for (int i = 0; i < loop.length; i++) {
            double[] a = loop[i];
            double[] c = loop[(i + 1) % loop.length];
            double len = CloverMoveCore.hypot(c[0] - a[0], c[1] - a[1], c[2] - a[2]);
            int n = Math.max(1, (int)Math.ceil(len / st - 1.0E-9));

            for (int k = 0; k < n && points.size() < 64; k++) {
               points.add(new double[]{a[0] + (c[0] - a[0]) * k / n, a[1] + (c[1] - a[1]) * k / n, a[2] + (c[2] - a[2]) * k / n});
            }
         }

         return points.toArray(new double[0][]);
      } else {
         return new double[0][];
      }
   }

   private double[][] corners(String name, Map<String, CloverClipCore.BonePose> pose, Map<String, double[]> memo, double[] world) {
      CloverCastRigCore.GeoBone bone = this.book.get(name);
      if (bone != null && !bone.boxes().isEmpty()) {
         double x0 = Double.POSITIVE_INFINITY;
         double x1 = Double.NEGATIVE_INFINITY;
         double y0 = Double.POSITIVE_INFINITY;
         double y1 = Double.NEGATIVE_INFINITY;
         double z0 = Double.POSITIVE_INFINITY;
         double z1 = Double.NEGATIVE_INFINITY;

         for (double[][] b : bone.boxes()) {
            x0 = Math.min(x0, b[0][0]);
            x1 = Math.max(x1, b[0][1]);
            y0 = Math.min(y0, b[1][0]);
            y1 = Math.max(y1, b[1][1]);
            z0 = Math.min(z0, b[2][0]);
            z1 = Math.max(z1, b[2][1]);
         }

         double zm = (z0 + z1) / 2.0;
         double hinge = Math.abs(x0) < Math.abs(x1) ? x0 : x1;
         double fore = hinge == x0 ? x1 : x0;
         double[] m = mul(world, this.bookBone(pose, name, memo));
         double[] p = bone.pivot();
         double[][] xy = new double[][]{{hinge, y1}, {fore, y1}, {fore, y0}, {hinge, y0}};
         double[][] out = new double[4][];

         for (int i = 0; i < 4; i++) {
            out[i] = apply(m, new double[]{xy[i][0] - p[0], xy[i][1] - p[1], zm - p[2]});
         }

         return out;
      } else {
         return null;
      }
   }

   static {
      for (int i = 0; i < SIN.length; i++) {
         SIN[i] = (float)StrictMath.sin(i * Math.PI * 2.0 / 65536.0);
      }

      ZERO3 = new double[]{0.0, 0.0, 0.0};
      ONE3 = new double[]{1.0, 1.0, 1.0};
   }

   private record GeoBone(String name, @Nullable String parent, double[] pivot, double[] restRot, List<double[][]> boxes) {
   }

   public record Layer(Map<String, CloverClipCore.BonePose> base, double weight, double turn) {
   }

   public record Situation(
      double targetDistance,
      double targetHeight,
      double feetY,
      @Nullable CloverCastRigCore.View view,
      double bookYaw,
      double startTick,
      int side,
      double targetX,
      @Nullable CloverCastRigCore.Layer layer
   ) {
      public Situation(
         double targetDistance, double targetHeight, double feetY, @Nullable CloverCastRigCore.View view, double bookYaw, double startTick, int side
      ) {
         this(targetDistance, targetHeight, feetY, view, bookYaw, startTick, side, 0.0, null);
      }

      public Situation(double targetDistance, double targetHeight, double feetY, @Nullable CloverCastRigCore.View view, double bookYaw, double startTick) {
         this(targetDistance, targetHeight, feetY, view, bookYaw, startTick, 1);
      }

      public Situation(double targetDistance, double feetY, @Nullable CloverCastRigCore.View view, double bookYaw, double startTick) {
         this(targetDistance, 0.0, feetY, view, bookYaw, startTick);
      }
   }

   public record Target(double x, double distance, double height) {
   }

   public record View(double eyeX, double eyeY, double eyeZ, double fwdX, double fwdY, double fwdZ) {
   }
}
