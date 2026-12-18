package com.blockclover.combat;

import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.CloverUnrealMove;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class ComboOneMotion {
   public static final double DURATION_SECONDS = 4.166666666666667;
   public static final int DURATION_TICKS = 84;
   public static final String CLIP = "ue_great_sword_s2_combo_attack_01_all";
   public static final String EAT_CLIP = "ue_npc_take_drink_1";
   private static final String RESOURCE_DIR = "/assets/blockclover/animations/unreal/";
   private static final String PART = "ue_great_sword_s2_combo_attack_01_";
   private static final ComboOneMotion.Joint[] ROOT_CHILDREN = new ComboOneMotion.Joint[]{
      ComboOneMotion.Joint.BODY,
      ComboOneMotion.Joint.HEAD,
      ComboOneMotion.Joint.RIGHT_ARM,
      ComboOneMotion.Joint.LEFT_ARM,
      ComboOneMotion.Joint.RIGHT_LEG,
      ComboOneMotion.Joint.LEFT_LEG
   };
   private static final ComboOneMotion.Clip DATA = read("ue_great_sword_s2_combo_attack_01_all", 251);
   private static final ComboOneMotion.Clip[] SINGLE_CUTS = new ComboOneMotion.Clip[]{
      read("ue_great_sword_s2_combo_attack_01_01", 131), read("ue_great_sword_s2_combo_attack_01_02", 126), read("ue_great_sword_s2_combo_attack_01_03", 83)
   };
   private static final JsonObject GAME = json("greatsword_game");
   private static final JsonObject MELEE = json("melee_game");
   private static final Quaternionf NO_BLADE = new Quaternionf();
   private static final Vector3f NO_SOCKET = new Vector3f();
   private static final Vector3f[] SWORD_HULL = GAME.getAsJsonArray("swordHull")
      .asList()
      .stream()
      .map(v -> vector(v.getAsJsonArray()))
      .toArray(Vector3f[]::new);
   private static final int[] PART_START = new int[]{0, 35, 80};

   private ComboOneMotion() {
   }

   public static void preload() {
      if (ComboOneMotion.MeleeAttacks.clips.size() != 5 + MELEE.getAsJsonObject("fighter").size()) {
         throw new IllegalStateException("Missing melee attack travel");
      }
   }

   private static JsonObject json(String name) {
      String path = "/assets/blockclover/animations/unreal/" + name + ".json";

      try {
         JsonObject var3;
         try (InputStreamReader reader = new InputStreamReader(
               Objects.requireNonNull(ComboOneMotion.class.getResourceAsStream(path), path), StandardCharsets.UTF_8
            )) {
            var3 = JsonParser.parseReader(reader).getAsJsonObject();
         }

         return var3;
      } catch (IOException var7) {
         throw new IllegalStateException(path, var7);
      }
   }

   public static int fighterContactFrame(String id) {
      return Objects.requireNonNull(MELEE.getAsJsonObject("fighter").getAsJsonObject(id), id).get("contact").getAsInt();
   }

   public static int attackFrames(String id) {
      ComboOneMotion.Clip clip = Objects.requireNonNull(ComboOneMotion.MeleeAttacks.clips.get(id), id).clip;
      return (int)Math.round(clip.times[clip.times.length - 1] * 60.0);
   }

   private static ComboOneMotion.Movement movement(String id, JsonObject tracks) {
      return movement(id, read(id, 0), Objects.requireNonNull(tracks.getAsJsonObject(id), id));
   }

   private static ComboOneMotion.Movement movement(String id, ComboOneMotion.Clip clip, JsonObject track) {
      JsonArray xz = track.getAsJsonArray("xz");
      JsonArray vertical = track.getAsJsonArray("y");
      JsonArray yaw = track.getAsJsonArray("yaw");
      int count = clip.times.length;
      if ((xz == null || xz.size() == count) && (yaw == null || yaw.size() == count) && (vertical == null || vertical.size() == count)) {
         float[] x = new float[count];
         float[] z = new float[count];
         float[] heading = new float[count];
         float[] y = vertical == null ? null : new float[count];
         double stride = 0.0;

         for (int i = 0; i < count; i++) {
            if (xz != null) {
               JsonArray point = xz.get(i).getAsJsonArray();
               x[i] = point.get(0).getAsFloat();
               z[i] = point.get(1).getAsFloat();
               if (i > 0) {
                  stride += Math.hypot(x[i] - x[i - 1], z[i] - z[i - 1]) / 16.0;
               }
            }

            if (yaw != null) {
               heading[i] = yaw.get(i).getAsFloat();
            }

            if (y != null) {
               y[i] = vertical.get(i).getAsFloat();
            }
         }

         ComboOneMotion.Movement motion = new ComboOneMotion.Movement(clip, x, z, y, heading, stride, loopRotations(id, clip), null);
         if (id.matches("ue_great_sword_s2_walk(_combat)?_loop_b_[lr]_90")) {
            ComboOneMotion.Pose opening = sample(clip, 0.0, false, motion, false);
            ComboOneMotion.Pose closing = sample(clip, clip.times[count - 1], false, motion, false);
            return new ComboOneMotion.Movement(clip, x, z, y, heading, stride, new ComboOneMotion.LoopRotation[0], new ComboOneMotion.Windup(opening, closing));
         } else {
            return motion;
         }
      } else {
         throw new IllegalArgumentException("Root and body clocks differ: " + id);
      }
   }

   public static Vector3f locomotionTravel(String id, double seconds, Vector3f result) {
      ComboOneMotion.Movement attack = Objects.requireNonNull(ComboOneMotion.MeleeAttacks.clips.get(id), id);
      ComboOneMotion.Interval key = interval(attack.clip, seconds);
      return result.set(at(attack.travelX, key) - attack.travelX[0], 0.0F, at(attack.travelZ, key) - attack.travelZ[0]);
   }

   public static void preloadLocomotion() {
      if (!ComboOneMotion.Locomotion.clips.isEmpty() && !ComboOneMotion.MoveTakes.clips.isEmpty()) {
         takeClip("ue_npc_take_drink_1");
         CloverLuckKit.Combos luck = CloverLuckKit.DATA.combos();
         Stream.of(luck.gloves(), luck.boots(), luck.both(), List.of(luck.sprint()))
            .flatMap(Collection::stream)
            .map(CloverLuckKit.ComboStep::clip)
            .filter(Objects::nonNull)
            .forEach(ComboOneMotion::takeClip);
      } else {
         throw new IllegalStateException("Missing Demon-Slayer movement takes");
      }
   }

   public static double locomotionDuration(String id) {
      ComboOneMotion.Clip clip = ComboOneMotion.Locomotion.clips.get(id).clip;
      return clip.times[clip.times.length - 1];
   }

   public static String meleeTake(String role) {
      return Objects.requireNonNull(MELEE.getAsJsonObject("aliases").get(role), role).getAsString();
   }

   public static ComboOneMotion.DodgeTake dodgeTake(int strafe, int forward) {
      return ComboOneMotion.Dodges.BY_INPUT[3 * (Integer.signum(forward) + 1) + Integer.signum(strafe) + 1];
   }

   public static double locomotionStride(String id) {
      return ComboOneMotion.Locomotion.clips.get(id).stride;
   }

   public static float locomotionHeading(String id, double seconds) {
      ComboOneMotion.Movement motion = Objects.requireNonNull(ComboOneMotion.Locomotion.clips.get(id), id);
      return at(motion.heading, interval(motion.clip, seconds));
   }

   public static ComboOneMotion.Pose sampleLocomotion(String id, double seconds) {
      return sampleLocomotion(id, seconds, false);
   }

   public static ComboOneMotion.Pose sampleLocomotion(String id, double seconds, boolean looping) {
      ComboOneMotion.Movement motion = ComboOneMotion.MeleeAttacks.clips.get(id);
      if (motion == null) {
         motion = Objects.requireNonNull(ComboOneMotion.Locomotion.clips.get(id), id);
      }

      return sample(motion.clip, seconds, false, motion, looping);
   }

   private static ComboOneMotion.LoopRotation[] loopRotations(String id, ComboOneMotion.Clip clip) {
      ArrayList<ComboOneMotion.LoopRotation> rotations = new ArrayList<>();
      if (id.contains("_loop") || id.endsWith("s2_idle") || id.endsWith("s2_idle_combat")) {
         ComboOneMotion.Transform[] first = clip.keys[0].bones;
         ComboOneMotion.Transform[] last = clip.keys[clip.keys.length - 1].bones;
         double same = Math.cos(Math.toRadians(0.1) / 2.0);

         for (int i = 0; i < first.length; i++) {
            if (Math.abs(last[i].q.dot(first[i].q)) < same) {
               rotations.add(new ComboOneMotion.LoopRotation(i, last[i].q.difference(first[i].q, new Quaternionf())));
            }
         }
      }

      return rotations.toArray(ComboOneMotion.LoopRotation[]::new);
   }

   private static float at(float[] values, ComboOneMotion.Interval key) {
      return values[key.i] + key.t * (values[key.j] - values[key.i]);
   }

   private static Vector3f vector(JsonArray v) {
      return new Vector3f(v.get(0).getAsFloat(), v.get(1).getAsFloat(), v.get(2).getAsFloat());
   }

   private static Quaternionf rotation(JsonArray q) {
      return new Quaternionf(q.get(0).getAsFloat(), q.get(1).getAsFloat(), q.get(2).getAsFloat(), q.get(3).getAsFloat()).normalize();
   }

   private static ComboOneMotion.Transform[] transforms(JsonArray turns, JsonArray points, int[] order) {
      ComboOneMotion.Transform[] result = new ComboOneMotion.Transform[order.length];

      for (int i = 0; i < order.length; i++) {
         int j = order[i];
         result[i] = new ComboOneMotion.Transform(rotation(turns.get(j).getAsJsonArray()), vector(points.get(j).getAsJsonArray()));
      }

      return result;
   }

   private static ComboOneMotion.Clip read(String id, int frameCount) {
      String resource = "/assets/blockclover/animations/unreal/" + id + ".json";

      try {
         ComboOneMotion.Clip var36;
         try (InputStreamReader reader = new InputStreamReader(
               Objects.requireNonNull(ComboOneMotion.class.getResourceAsStream(resource), resource), StandardCharsets.UTF_8
            )) {
            JsonObject data = JsonParser.parseReader(reader).getAsJsonObject();
            JsonArray frames = data.getAsJsonArray("frames");
            JsonObject torso = data.getAsJsonObject("torso");
            JsonObject weapon = data.getAsJsonObject("weapon");
            JsonObject floor = data.getAsJsonObject("floorOffsets");
            int[] order = new int[ComboOneMotion.Joint.values().length];
            List<String> names = data.getAsJsonArray("bones").asList().stream().map(ex -> ex.getAsString()).toList();

            for (ComboOneMotion.Joint joint : ComboOneMotion.Joint.values()) {
               int idx = names.indexOf(joint.name);
               if (idx < 0) {
                  throw new IllegalArgumentException("Missing " + joint.name);
               }

               order[joint.ordinal()] = idx;
            }

            int count = torso.getAsJsonArray("joints").size();
            float[] heights = new float[count];
            int[] spineOrder = new int[count];

            for (int i = 0; i < count; i++) {
               spineOrder[i] = i;
               heights[i] = torso.getAsJsonArray("joints").get(i).getAsJsonObject().get("y").getAsFloat();
            }

            double[] times = new double[frames.size()];
            ComboOneMotion.Key[] keys = new ComboOneMotion.Key[frames.size()];

            for (int i = 0; i < keys.length; i++) {
               JsonObject body = frames.get(i).getAsJsonObject();
               JsonObject back = torso.getAsJsonArray("frames").get(i).getAsJsonObject();
               times[i] = body.get("t").getAsDouble();
               keys[i] = new ComboOneMotion.Key(
                  transforms(body.getAsJsonArray("r"), body.getAsJsonArray("p"), order),
                  transforms(back.getAsJsonArray("q"), back.getAsJsonArray("p"), spineOrder),
                  weapon == null ? NO_BLADE : rotation(weapon.getAsJsonArray("rotations").get(i).getAsJsonArray()),
                  weapon == null ? 0.0F : weapon.getAsJsonArray("driverStations").get(i).getAsFloat(),
                  weapon == null ? NO_SOCKET : vector(weapon.getAsJsonArray("freeOrigins").get(i).getAsJsonArray()),
                  weapon == null ? 0.0F : weapon.getAsJsonArray("holdWeights").get(i).getAsFloat()
               );
               if (frameCount > 0 && keys[i].held != 1.0F) {
                  throw new IllegalArgumentException("Combo 1 must retain its right-hand grip");
               }
            }

            int subdivision = floor.get("substeps").getAsInt();
            JsonArray values = floor.getAsJsonArray("values");
            float[] lift = new float[values.size()];

            for (int ix = 0; ix < lift.length; ix++) {
               lift[ix] = values.get(ix).getAsFloat();
            }

            if (!id.equals(data.get("id").getAsString())
               || id.startsWith("ue_great_sword_") && weapon == null
               || weapon != null && !"Right".equals(weapon.get("driver").getAsString())
               || count < 2
               || frameCount > 0 && (count != 7 || keys.length != frameCount)
               || Math.abs(times[keys.length - 1] - (keys.length - 1) / data.get("fps").getAsDouble()) > 1.0E-5
               || lift.length != (keys.length - 1) * subdivision + 1) {
               throw new IllegalArgumentException("Unexpected player rig or clock in " + id);
            }

            if (frameCount == 0 && !Arrays.equals(heights, DATA.heights)) {
               for (int ix = 0; ix < keys.length; ix++) {
                  ComboOneMotion.Key k = keys[ix];
                  ComboOneMotion.Transform[] mapped = new ComboOneMotion.Transform[DATA.heights.length];

                  for (int j = 0; j < mapped.length; j++) {
                     mapped[j] = spineAt(k.spine, heights, DATA.heights[j]);
                  }

                  keys[ix] = new ComboOneMotion.Key(k.bones, mapped, k.sword, k.station, k.free, k.held);
               }

               heights = DATA.heights;
            }

            var36 = new ComboOneMotion.Clip(times, keys, heights, lift, subdivision, weapon == null ? NO_SOCKET : vector(weapon.getAsJsonArray("grip")));
         }

         return var36;
      } catch (IOException var25) {
         throw new IllegalStateException("Reading " + resource, var25);
      }
   }

   private static ComboOneMotion.Transform spineAt(ComboOneMotion.Transform[] joints, float[] heights, float height) {
      int i = 0;

      while (i < heights.length - 2 && height > heights[i + 1]) {
         i++;
      }

      float weight = Math.clamp((height - heights[i]) / (heights[i + 1] - heights[i]), 0.0F, 1.0F);
      ComboOneMotion.Transform a = joints[i];
      ComboOneMotion.Transform b = joints[i + 1];
      Vector3f lo = new Vector3f(0.0F, height - heights[i], 0.0F).rotate(a.q).add(a.p);
      Vector3f hi = new Vector3f(0.0F, height - heights[i + 1], 0.0F).rotate(b.q).add(b.p);
      return new ComboOneMotion.Transform(a.q.slerp(b.q, weight, new Quaternionf()), lo.lerp(hi, weight));
   }

   public static float[] spineHeights() {
      return (float[])DATA.heights.clone();
   }

   private static ComboOneMotion.Transform[] interpolate(ComboOneMotion.Transform[] a, ComboOneMotion.Transform[] b, float t) {
      ComboOneMotion.Transform[] result = new ComboOneMotion.Transform[a.length];

      for (int i = 0; i < result.length; i++) {
         result[i] = a[i].interpolate(b[i], t);
      }

      return result;
   }

   private static ComboOneMotion.Interval interval(ComboOneMotion.Clip clip, double seconds) {
      double time = Math.clamp(seconds, 0.0, clip.times[clip.times.length - 1]);
      int at = Arrays.binarySearch(clip.times, time);
      int i = at >= 0 ? at : Math.max(0, -at - 2);
      int j = Math.min(i + 1, clip.keys.length - 1);
      float t = i == j ? 0.0F : (float)((time - clip.times[i]) / (clip.times[j] - clip.times[i]));
      return new ComboOneMotion.Interval(i, j, t);
   }

   public static Vector3f travel(double seconds, Vector3f result) {
      root(DATA, seconds, result).sub(DATA.keys[0].bones[ComboOneMotion.Joint.ROOT.ordinal()].p).mul(0.0625F);
      result.y = 0.0F;
      return result;
   }

   private static Vector3f root(ComboOneMotion.Clip clip, double seconds, Vector3f result) {
      ComboOneMotion.Interval key = interval(clip, seconds);
      int root = ComboOneMotion.Joint.ROOT.ordinal();
      return clip.keys[key.i].bones[root].p.lerp(clip.keys[key.j].bones[root].p, key.t, result);
   }

   public static Vector3f strikeTravel(int strike, double localSeconds, Vector3f result) {
      ComboOneChain.Phase phase = ComboOneChain.phaseAt(strike, localSeconds);
      double start = ComboOneChain.startFrame(strike) / 60.0;
      Vector3f base = new Vector3f();
      root(DATA, phase.sourceSeconds(), result).sub(root(DATA, start, base));
      if (strike < SINGLE_CUTS.length && phase.recoverySeconds() > 0.0) {
         ComboOneMotion.Clip cut = SINGLE_CUTS[strike];
         double fork = (ComboOneChain.chainFrame(strike) - PART_START[strike]) / 60.0;
         result.add(root(cut, fork + phase.recoverySeconds(), base));
         result.sub(root(cut, fork, base));
      }

      result.mul(0.0625F);
      result.y = 0.0F;
      return result;
   }

   public static ComboOneMotion.Pose sample(double seconds) {
      return sample(DATA, seconds, false);
   }

   public static ComboOneMotion.Pose sampleInPlace(double seconds) {
      return sample(DATA, seconds, true);
   }

   public static ComboOneMotion.Pose sampleInPlace(ComboOneChain.Phase phase) {
      ComboOneMotion.Pose current = strikePose(phase);
      if (phase.previousStrike() >= 0 && !(phase.blendWeight() >= 1.0)) {
         ComboOneChain.Phase previous = ComboOneChain.phaseAt(phase.previousStrike(), phase.previousLocalSeconds());
         return blend(strikePose(previous), current, (float)phase.blendWeight());
      } else {
         return current;
      }
   }

   private static ComboOneMotion.Pose strikePose(ComboOneChain.Phase phase) {
      int strike = phase.strike();
      double release = phase.recoverySeconds();
      if (!(release <= 0.0) && strike != 4) {
         double fork = ComboOneChain.chainFrame(strike) / 60.0;
         ComboOneMotion.Pose recovered;
         double transition;
         if (strike < SINGLE_CUTS.length) {
            recovered = sample(SINGLE_CUTS[strike], fork - PART_START[strike] / 60.0 + release, true);
            transition = 0.12;
         } else {
            recovered = sampleInPlace(2.9 + release);
            transition = 0.3;
         }

         if (release >= transition) {
            return recovered;
         } else {
            float t = (float)(release / transition);
            return blend(sampleInPlace(fork), recovered, t * t * (3.0F - 2.0F * t));
         }
      } else {
         return sampleInPlace(phase.sourceSeconds());
      }
   }

   public static ComboOneMotion.Pose writable() {
      ComboOneMotion.Transform[] bones = new ComboOneMotion.Transform[ComboOneMotion.Joint.values().length];

      for (int i = 0; i < bones.length; i++) {
         bones[i] = new ComboOneMotion.Transform(new Quaternionf(), new Vector3f());
      }

      ComboOneMotion.Transform[] spine = new ComboOneMotion.Transform[DATA.heights.length];

      for (int i = 0; i < spine.length; i++) {
         spine[i] = new ComboOneMotion.Transform(new Quaternionf(), new Vector3f());
      }

      ComboOneMotion.Pose pose = new ComboOneMotion.Pose(bones, spine, DATA.heights, new Quaternionf(), 0.0F, NO_SOCKET);
      pose.swordShown = false;
      return pose;
   }

   public static ComboOneMotion.Pose crouch(double seconds) {
      ComboOneMotion.Clip clip = takeClip("ue_crouch_loop");
      ComboOneMotion.Pose pose = sample(clip, seconds % clip.times[clip.times.length - 1], false);
      pose.swordShown = false;
      return pose;
   }

   public static ComboOneMotion.Pose sampleTake(String id, double seconds) {
      ComboOneMotion.Clip clip = takeClip(id);
      ComboOneMotion.Pose pose = sample(clip, seconds, false);
      pose.swordShown = false;
      return pose;
   }

   public static double takeDuration(String id) {
      ComboOneMotion.Clip clip = takeClip(id);
      return clip.times[clip.times.length - 1];
   }

   public static ComboOneMotion.Pose sampleTakeInPlace(String id, double seconds) {
      ComboOneMotion.Clip clip = takeClip(id);
      ComboOneMotion.Pose pose = sample(clip, seconds, false);
      Vector3f root = pose.bones[ComboOneMotion.Joint.ROOT.ordinal()].p;
      root.x = 0.0F;
      root.z = 0.0F;
      pose.swordShown = false;
      return pose;
   }

   public static ComboOneMotion.Pose sampleFighterTake(String id, double seconds) {
      ComboOneMotion.Clip clip = takeClip(id);
      ComboOneMotion.Pose pose = sample(clip, seconds, false, null, false, true);
      pose.swordShown = false;
      return pose;
   }

   public static ComboOneMotion.Pose overlayEating(
      ComboOneMotion.Pose base, ComboOneMotion.Pose eatClip, boolean leftHand, boolean drink, EatingPoseRules.Sample sample
   ) {
      float weight = sample.weight();
      if (weight <= 0.001F) {
         return base;
      } else {
         ComboOneMotion.Transform[] bones = (ComboOneMotion.Transform[])base.bones.clone();
         float side = leftHand ? -1.0F : 1.0F;
         ComboOneMotion.Joint upper = leftHand ? ComboOneMotion.Joint.LEFT_ARM : ComboOneMotion.Joint.RIGHT_ARM;
         ComboOneMotion.Joint lower = leftHand ? ComboOneMotion.Joint.LEFT_FOREARM : ComboOneMotion.Joint.RIGHT_FOREARM;
         Quaternionf eatUpperQ = new Quaternionf(eatClip.bones[ComboOneMotion.Joint.RIGHT_ARM.ordinal()].q);
         Quaternionf eatForearmQ = new Quaternionf(eatClip.bones[ComboOneMotion.Joint.RIGHT_FOREARM.ordinal()].q);
         Vector3f eatForearmP = new Vector3f(eatClip.bones[ComboOneMotion.Joint.RIGHT_FOREARM.ordinal()].p);
         if (leftHand) {
            eatUpperQ.set(eatUpperQ.x, -eatUpperQ.y, -eatUpperQ.z, eatUpperQ.w).normalize();
            eatForearmQ.set(eatForearmQ.x, -eatForearmQ.y, -eatForearmQ.z, eatForearmQ.w).normalize();
            eatForearmP.x = -eatForearmP.x;
         }

         Vector3f upperP = new Vector3f(base.bones[upper.ordinal()].p);
         Quaternionf goalUpperQ = new Quaternionf(eatUpperQ);
         Quaternionf goalForearmQ = new Quaternionf(eatForearmQ);
         if (sample.mouthWeight() > 0.001F) {
            Vector3f sh = new Vector3f(upper.pivot).add(upperP);
            Vector3f elLocal = new Vector3f(lower.pivot).sub(upper.pivot).add(eatForearmP);
            Vector3f el = new Vector3f(elLocal).rotate(eatUpperQ).add(sh);
            Vector3f palmFromEl = new Vector3f(side * 6.0F, 12.0F, 0.0F).sub(lower.pivot);
            Quaternionf forearmWorld = new Quaternionf(eatUpperQ).mul(eatForearmQ);
            Vector3f palm = new Vector3f(palmFromEl).rotate(forearmWorld).add(el);
            ComboOneMotion.Transform head = base.bones[ComboOneMotion.Joint.HEAD.ordinal()];
            Vector3f target = EatingPoseRules.mouthTarget(leftHand, drink, sample.bitePulse(), new Vector3f());
            target.sub(ComboOneMotion.Joint.HEAD.pivot).rotate(head.q).add(ComboOneMotion.Joint.HEAD.pivot).add(head.p);
            Vector3f axis = target.sub(sh, new Vector3f());
            float dist = axis.length();
            float uLen = el.distance(sh);
            float lLen = palm.distance(el);
            if (dist > 1.0E-4F && uLen > 1.0E-4F && lLen > 1.0E-4F) {
               axis.div(dist);
               float maxReach = (uLen + lLen) * 0.94F;
               float minReach = Math.abs(uLen - lLen) + 0.25F;
               float clamped = Math.clamp(dist, minReach, maxReach);
               Vector3f clampedTarget = new Vector3f(sh).fma(clamped, axis);
               float along = (uLen * uLen + clamped * clamped - lLen * lLen) / (2.0F * clamped);
               Vector3f uePole = el.sub(sh, new Vector3f()).normalize();
               Vector3f natPole = new Vector3f(side * 0.45F, -1.0F, -0.3F).normalize();
               Vector3f pole = uePole.mul(0.55F).fma(0.45F, natPole);
               if (pole.lengthSquared() < 1.0E-6F) {
                  pole.set(side * 0.5F, -1.0F, 0.0F);
               }

               pole.normalize();
               Vector3f bend = new Vector3f(pole).fma(-pole.dot(axis), axis);
               if (bend.lengthSquared() < 1.0E-6F) {
                  bend.set(side * 0.5F, -1.0F, 0.0F).fma(-axis.y, axis);
               }

               if (bend.lengthSquared() > 1.0E-6F) {
                  bend.normalize();
                  Vector3f nextElbow = new Vector3f(sh).fma(along, axis).fma((float)Math.sqrt(Math.max(0.0F, uLen * uLen - along * along)), bend);
                  Quaternionf swingUpper = new Quaternionf().rotationTo(el.sub(sh, new Vector3f()), nextElbow.sub(sh, new Vector3f()));
                  Quaternionf ikUpperQ = swingUpper.mul(eatUpperQ, new Quaternionf()).normalize();
                  Vector3f forearmAxis = palm.sub(el, new Vector3f()).rotate(swingUpper);
                  Quaternionf swingForearm = new Quaternionf().rotationTo(forearmAxis, clampedTarget.sub(nextElbow, new Vector3f()));
                  Quaternionf ikForearmWorld = swingForearm.mul(ikUpperQ, new Quaternionf()).mul(eatForearmQ).normalize();
                  Quaternionf ikForearmQ = ikUpperQ.conjugate(new Quaternionf()).mul(ikForearmWorld).normalize();
                  goalUpperQ.slerp(ikUpperQ, sample.mouthWeight());
                  goalForearmQ.slerp(ikForearmQ, sample.mouthWeight());
               }
            }
         }

         if (Math.abs(sample.forearmRollRadians()) > 1.0E-4F) {
            goalForearmQ.mul(new Quaternionf().rotationY(-side * sample.forearmRollRadians())).normalize();
         }

         ComboOneMotion.Transform baseUpper = base.bones[upper.ordinal()];
         ComboOneMotion.Transform baseLower = base.bones[lower.ordinal()];
         bones[upper.ordinal()] = new ComboOneMotion.Transform(baseUpper.q.slerp(goalUpperQ, weight, new Quaternionf()), upperP);
         bones[lower.ordinal()] = new ComboOneMotion.Transform(
            baseLower.q.slerp(goalForearmQ, weight, new Quaternionf()), baseLower.p.lerp(eatForearmP, weight, new Vector3f())
         );
         if (Math.abs(sample.headPitchRadians()) > 1.0E-4F) {
            ComboOneMotion.Transform baseHead = base.bones[ComboOneMotion.Joint.HEAD.ordinal()];
            Quaternionf pitchedHead = new Quaternionf(baseHead.q).mul(new Quaternionf().rotationX(sample.headPitchRadians())).normalize();
            bones[ComboOneMotion.Joint.HEAD.ordinal()] = new ComboOneMotion.Transform(pitchedHead, baseHead.p);
         }

         ComboOneMotion.Pose result = new ComboOneMotion.Pose(bones, base.spine, base.heights, base.blade, base.station, NO_SOCKET);
         result.held = base.held;
         result.weaponTrack = base.weaponTrack;
         result.swordShown = base.swordShown;
         result.rootMarker = base.rootMarker;
         result.socket.set(base.socket);
         return result;
      }
   }

   public static ComboOneMotion.Pose crouchStride(ComboOneMotion.Pose crouch, ComboOneMotion.Pose gait, float weight) {
      if (weight <= 0.0F) {
         return crouch;
      } else {
         for (ComboOneMotion.Joint hip : new ComboOneMotion.Joint[]{ComboOneMotion.Joint.RIGHT_LEG, ComboOneMotion.Joint.LEFT_LEG}) {
            ComboOneMotion.Joint knee = hip == ComboOneMotion.Joint.RIGHT_LEG ? ComboOneMotion.Joint.RIGHT_SHIN : ComboOneMotion.Joint.LEFT_SHIN;
            Vector3f hipPoint = new Vector3f(hip.pivot);
            Vector3f kneePoint = new Vector3f(knee.pivot);
            Vector3f sole = new Vector3f(hip.pivot.x, 0.0F, 0.0F);
            Vector3f target = new Vector3f(sole);
            Vector3f normal = new Vector3f();
            crouch.transform(hip.name, hipPoint, normal);
            crouch.transform(knee.name, kneePoint, normal);
            crouch.transform(knee.name, sole, normal);
            gait.transform(knee.name, target, normal);
            target = sole.lerp(target, weight, new Vector3f());
            Vector3f axis = target.sub(hipPoint, new Vector3f());
            float distance = axis.length();
            float upper = hipPoint.distance(kneePoint);
            float lower = kneePoint.distance(sole);
            if (!(distance < 0.001F) && !(upper < 0.001F) && !(lower < 0.001F)) {
               axis.div(distance);
               distance = Math.clamp(distance, Math.abs(upper - lower) + 0.001F, upper + lower - 0.001F);
               target.set(hipPoint).fma(distance, axis);
               float along = (upper * upper + distance * distance - lower * lower) / (2.0F * distance);
               Vector3f kneeAxis = kneePoint.sub(hipPoint, new Vector3f());
               Vector3f bend = new Vector3f(kneeAxis).fma(-kneeAxis.dot(axis), axis);
               if (bend.lengthSquared() < 1.0E-6F) {
                  bend.set(0.0F, 0.0F, -1.0F).fma(axis.z, axis);
               }

               if (!(bend.lengthSquared() < 1.0E-6F)) {
                  Vector3f nextKnee = new Vector3f(hipPoint)
                     .fma(along, axis)
                     .fma((float)Math.sqrt(Math.max(0.0F, upper * upper - along * along)), bend.normalize());
                  Quaternionf swing = new Quaternionf().rotationTo(kneeAxis, nextKnee.sub(hipPoint, new Vector3f()));
                  Quaternionf root = crouch.bones[ComboOneMotion.Joint.ROOT.ordinal()].q;
                  Quaternionf thigh = crouch.bones[hip.ordinal()].q;
                  Quaternionf thighWorld = swing.mul(root.mul(thigh, new Quaternionf()), new Quaternionf());
                  Vector3f shinAxis = sole.sub(kneePoint, new Vector3f()).rotate(swing);
                  Quaternionf shinSwing = new Quaternionf().rotationTo(shinAxis, target.sub(nextKnee));
                  Quaternionf shin = crouch.bones[knee.ordinal()].q;
                  Quaternionf shinWorld = shinSwing.mul(thighWorld, new Quaternionf()).mul(shin);
                  root.conjugate(new Quaternionf()).mul(thighWorld, thigh);
                  thighWorld.conjugate().mul(shinWorld, shin);
               }
            }
         }

         return crouch;
      }
   }

   public static void aimGrip(ComboOneMotion.Pose pose, boolean right, Quaternionf actionRotation) {
      ComboOneMotion.Joint upper = right ? ComboOneMotion.Joint.RIGHT_ARM : ComboOneMotion.Joint.LEFT_ARM;
      ComboOneMotion.Joint elbow = right ? ComboOneMotion.Joint.RIGHT_FOREARM : ComboOneMotion.Joint.LEFT_FOREARM;
      ComboOneMotion.Transform forearm = pose.bones[elbow.ordinal()];
      float side = right ? 1.0F : -1.0F;
      Vector3f end = new Vector3f(0.0F, -6.0F, 0.0F).rotate(forearm.q).add(forearm.p).add(side, -4.0F, 0.0F);
      Quaternionf aim = pose.bones[ComboOneMotion.Joint.ROOT.ordinal()].q.conjugate(new Quaternionf()).mul(actionRotation);
      pose.bones[upper.ordinal()].q.set(aim).mul(new Quaternionf().rotationTo(end, new Vector3f(side, -10.0F, 0.0F)));
   }

   public static ComboOneMotion.Pose take(CloverUnrealMove.Pose posed, boolean swordShown) {
      return take(posed, swordShown, 0.0F);
   }

   public static ComboOneMotion.Pose take(CloverUnrealMove.Pose posed, boolean swordShown, float travelledPixels) {
      ComboOneMotion.Clip clip = takeClip(posed.take().id());
      ComboOneMotion.Interval key = interval(clip, posed.seconds());
      ComboOneMotion.Transform[] bones = new ComboOneMotion.Transform[ComboOneMotion.Joint.values().length];

      for (ComboOneMotion.Joint joint : ComboOneMotion.Joint.values()) {
         double[] q = posed.bone(joint.name).localQ();
         double[] p = posed.offset(joint.ordinal());
         float z = (float)p[2] + (joint == ComboOneMotion.Joint.ROOT ? travelledPixels : 0.0F);
         bones[joint.ordinal()] = new ComboOneMotion.Transform(new Quaternionf(q[0], q[1], q[2], q[3]), new Vector3f((float)p[0], (float)p[1], z));
      }

      CloverUnrealMove.Crossfade blend = posed.torsoBlend();
      ComboOneMotion.Transform[] spine = blend == null
         ? interpolate(clip.keys[key.i].spine, clip.keys[key.j].spine, key.t)
         : interpolate(blendedSpine(blend.a()), blendedSpine(blend.b()), (float)blend.weight());
      CloverUnrealMove.Sword sword = posed.sword();
      ComboOneMotion.Pose pose;
      if (sword == null) {
         pose = new ComboOneMotion.Pose(bones, spine, clip.heights, NO_BLADE, 0.0F, NO_SOCKET);
         pose.held = 0.0F;
      } else {
         double[] q = sword.q();
         double[] p = sword.p();
         pose = new ComboOneMotion.Pose(bones, spine, clip.heights, new Quaternionf(q[0], q[1], q[2], q[3]), (float)sword.station(), clip.grip);
         pose.socket.set((float)p[0], (float)p[1], (float)p[2] + travelledPixels);
         pose.weaponTrack = true;
      }

      pose.swordShown = swordShown && posed.take().hasWeaponTrack();
      return pose;
   }

   private static ComboOneMotion.Clip takeClip(String id) {
      ComboOneMotion.Movement movement = ComboOneMotion.Locomotion.clips.get(id);
      return movement != null ? movement.clip : ComboOneMotion.MoveTakes.clips.computeIfAbsent(id, name -> read(name, 0));
   }

   private static ComboOneMotion.Transform[] blendedSpine(CloverUnrealMove.BlendKey frame) {
      return interpolate(takeSpine(frame.held()), takeSpine(frame.cast()), (float)frame.weight());
   }

   private static ComboOneMotion.Transform[] takeSpine(CloverUnrealMove.At at) {
      ComboOneMotion.Clip clip = takeClip(at.data().id());
      ComboOneMotion.Interval key = interval(clip, at.seconds());
      return interpolate(clip.keys[key.i].spine, clip.keys[key.j].spine, key.t);
   }

   public static ComboOneMotion.Pose walkingCast(ComboOneMotion.Pose cast, ComboOneMotion.Pose gait, float weight, float gaitYawMinusCastYaw) {
      if (weight <= 0.0F) {
         return cast;
      } else {
         gait = rebaseYaw(gait, gaitYawMinusCastYaw);
         ComboOneMotion.Transform castRoot = cast.bones[ComboOneMotion.Joint.ROOT.ordinal()];
         ComboOneMotion.Transform gaitRoot = gait.bones[ComboOneMotion.Joint.ROOT.ordinal()];
         Quaternionf inverse = castRoot.q.conjugate(new Quaternionf());
         Quaternionf rotation = inverse.mul(gaitRoot.q, new Quaternionf());
         Vector3f origin = gaitRoot.p.sub(castRoot.p, new Vector3f()).rotate(inverse);
         ComboOneMotion.Transform[] bones = (ComboOneMotion.Transform[])cast.bones.clone();

         for (ComboOneMotion.Joint joint : new ComboOneMotion.Joint[]{ComboOneMotion.Joint.RIGHT_LEG, ComboOneMotion.Joint.LEFT_LEG}) {
            ComboOneMotion.Joint lower = joint == ComboOneMotion.Joint.RIGHT_LEG ? ComboOneMotion.Joint.RIGHT_SHIN : ComboOneMotion.Joint.LEFT_SHIN;
            int n = joint.ordinal();
            ComboOneMotion.Transform g = gait.bones[n];
            Vector3f socket = g.p.add(joint.pivot, new Vector3f()).rotate(rotation).add(origin).sub(joint.pivot);
            bones[n] = bones[n].interpolate(new ComboOneMotion.Transform(rotation.mul(g.q, new Quaternionf()), socket), weight);
            bones[lower.ordinal()] = bones[lower.ordinal()].interpolate(gait.bones[lower.ordinal()], weight);
         }

         ComboOneMotion.Transform[] spine = (ComboOneMotion.Transform[])cast.spine.clone();

         for (int n = 0; n < spine.length; n++) {
            float influence = weight * Math.clamp((19.0F - cast.heights[n]) / 7.0F, 0.0F, 1.0F);
            if (influence == 0.0F) {
               break;
            }

            ComboOneMotion.Transform g = gait.spine[n];
            Vector3f at = rotation.transform(g.p, new Vector3f()).add(origin);
            spine[n] = spine[n].interpolate(new ComboOneMotion.Transform(rotation.mul(g.q, new Quaternionf()), at), influence);
         }

         ComboOneMotion.Pose result = new ComboOneMotion.Pose(bones, spine, cast.heights, cast.blade, cast.station, NO_SOCKET);
         result.held = cast.held;
         result.weaponTrack = cast.weaponTrack;
         result.swordShown = cast.swordShown;
         result.rootMarker = cast.rootMarker;
         result.socket.set(cast.socket);
         return result;
      }
   }

   public static ComboOneMotion.Pose crossBound(ComboOneMotion.Pose idle, float weight) {
      ComboOneMotion.Transform[] bones = (ComboOneMotion.Transform[])idle.bones.clone();

      for (ComboOneMotion.Joint joint : new ComboOneMotion.Joint[]{
         ComboOneMotion.Joint.RIGHT_ARM,
         ComboOneMotion.Joint.LEFT_ARM,
         ComboOneMotion.Joint.RIGHT_FOREARM,
         ComboOneMotion.Joint.LEFT_FOREARM,
         ComboOneMotion.Joint.RIGHT_LEG,
         ComboOneMotion.Joint.LEFT_LEG,
         ComboOneMotion.Joint.RIGHT_SHIN,
         ComboOneMotion.Joint.LEFT_SHIN
      }) {
         float roll = switch (joint) {
            case RIGHT_ARM -> 2.25F;
            default -> 0.0F;
            case LEFT_ARM -> -2.25F;
            case RIGHT_LEG -> 0.39F;
            case LEFT_LEG -> -0.39F;
         };
         ComboOneMotion.Transform base = bones[joint.ordinal()];
         bones[joint.ordinal()] = new ComboOneMotion.Transform(base.q.slerp(new Quaternionf().rotationZ(roll), weight, new Quaternionf()), base.p);
      }

      ComboOneMotion.Pose result = new ComboOneMotion.Pose(bones, idle.spine, idle.heights, NO_BLADE, 0.0F, NO_SOCKET);
      result.held = 0.0F;
      result.swordShown = false;
      return result;
   }

   public static ComboOneMotion.Pose blend(ComboOneMotion.Pose a, ComboOneMotion.Pose b, float t) {
      if (t <= 0.0F) {
         return a;
      } else if (t >= 1.0F) {
         return b;
      } else {
         ComboOneMotion.Pose pose = new ComboOneMotion.Pose(
            interpolate(a.bones, b.bones, t),
            interpolate(a.spine, b.spine, t),
            DATA.heights,
            a.blade.slerp(b.blade, t, new Quaternionf()),
            a.station + (b.station - a.station) * t,
            DATA.grip
         );
         pose.held = a.held + (b.held - a.held) * t;
         pose.weaponTrack = a.weaponTrack && b.weaponTrack;
         pose.swordShown = b.swordShown;
         if (a.held < 1.0F || b.held < 1.0F) {
            a.socket.lerp(b.socket, t, pose.socket);
         }

         if (a.rootMarker != a.bones[ComboOneMotion.Joint.ROOT.ordinal()].q || b.rootMarker != b.bones[ComboOneMotion.Joint.ROOT.ordinal()].q) {
            pose.rootMarker = a.rootMarker.slerp(b.rootMarker, t, new Quaternionf());
         }

         return pose;
      }
   }

   public static ComboOneMotion.Pose layeredBlend(ComboOneMotion.Pose a, ComboOneMotion.Pose b, float legs, float upper, ComboOneMotion.Arcs arcs) {
      if (legs <= 0.0F && upper <= 0.0F) {
         return a;
      } else if (legs >= 1.0F && upper >= 1.0F) {
         return b;
      } else {
         ComboOneMotion.Transform[] bones = new ComboOneMotion.Transform[a.bones.length];

         for (ComboOneMotion.Joint joint : ComboOneMotion.Joint.values()) {
            boolean lower = switch (joint) {
               case ROOT, RIGHT_LEG, RIGHT_SHIN, LEFT_LEG, LEFT_SHIN -> true;
               default -> false;
            };
            int i = joint.ordinal();
            float w = lower ? legs : upper;
            bones[i] = new ComboOneMotion.Transform(arc(a.bones[i].q, b.bones[i].q, w, arcs, i), a.bones[i].p.lerp(b.bones[i].p, w, new Vector3f()));
         }

         ComboOneMotion.Transform[] spine = new ComboOneMotion.Transform[a.spine.length];

         for (int n = 0; n < spine.length; n++) {
            float w = legs + (upper - legs) * Math.clamp((DATA.heights[n] - 12.0F) / 8.0F, 0.0F, 1.0F);
            spine[n] = new ComboOneMotion.Transform(
               arc(a.spine[n].q, b.spine[n].q, w, arcs, bones.length + n), a.spine[n].p.lerp(b.spine[n].p, w, new Vector3f())
            );
         }

         int last = bones.length + spine.length;
         ComboOneMotion.Pose pose = new ComboOneMotion.Pose(
            bones, spine, DATA.heights, arc(a.blade, b.blade, upper, arcs, last), a.station + (b.station - a.station) * upper, DATA.grip
         );
         pose.held = a.held + (b.held - a.held) * upper;
         pose.weaponTrack = a.weaponTrack && b.weaponTrack;
         pose.swordShown = b.swordShown;
         if (a.held < 1.0F || b.held < 1.0F) {
            a.socket.lerp(b.socket, upper, pose.socket);
         }

         if (a.rootMarker != a.bones[ComboOneMotion.Joint.ROOT.ordinal()].q || b.rootMarker != b.bones[ComboOneMotion.Joint.ROOT.ordinal()].q) {
            pose.rootMarker = arc(a.rootMarker, b.rootMarker, legs, arcs, last + 1);
         }

         return pose;
      }
   }

   public static ComboOneMotion.Arcs arcMemory() {
      return new ComboOneMotion.Arcs(ComboOneMotion.Joint.values().length + DATA.heights.length + 2);
   }

   private static Quaternionf power(Quaternionf q, float s) {
      double half = Math.acos(Math.clamp(q.w, -1.0F, 1.0F));
      double sin = Math.sin(half);
      if (Math.abs(sin) < 1.0E-6) {
         return new Quaternionf();
      } else {
         double k = Math.sin(s * half) / sin;
         return new Quaternionf((float)(q.x * k), (float)(q.y * k), (float)(q.z * k), (float)Math.cos(s * half));
      }
   }

   private static Quaternionf arc(Quaternionf strike, Quaternionf gait, float t, ComboOneMotion.Arcs arcs, int slot) {
      if (arcs.cut[slot] == null) {
         arcs.cut[slot] = new Quaternionf(strike);
         Quaternionf offset = new Quaternionf(gait).conjugate().mul(strike);
         if (offset.w < 0.0F) {
            offset.set(-offset.x, -offset.y, -offset.z, -offset.w);
         }

         arcs.offset[slot] = offset;
      }

      Quaternionf motion = new Quaternionf(arcs.cut[slot]).conjugate().mul(strike);
      Quaternionf previous = arcs.motion[slot];
      if (previous == null ? motion.w < 0.0F : previous.dot(motion) < 0.0F) {
         motion.set(-motion.x, -motion.y, -motion.z, -motion.w);
      }

      arcs.motion[slot] = motion;
      float r = 1.0F - t;
      return new Quaternionf(gait).mul(power(arcs.offset[slot], r)).mul(power(motion, r)).normalize();
   }

   public static ComboOneMotion.Pose rebaseYaw(ComboOneMotion.Pose source, float oldBodyMinusNewBodyDegrees) {
      if (oldBodyMinusNewBodyDegrees == 0.0F) {
         return source;
      } else {
         double halfAngle = Math.toRadians(-oldBodyMinusNewBodyDegrees) * 0.5;
         Quaternionf yaw = new Quaternionf(0.0F, (float)Math.sin(halfAngle), 0.0F, (float)Math.cos(halfAngle));
         ComboOneMotion.Transform[] bones = (ComboOneMotion.Transform[])source.bones.clone();
         int i = ComboOneMotion.Joint.ROOT.ordinal();
         ComboOneMotion.Transform root = bones[i];
         bones[i] = new ComboOneMotion.Transform(root.q, yaw.transform(root.p, new Vector3f()));
         Quaternionf jointYaw = root.q.conjugate(new Quaternionf()).mul(yaw).mul(root.q);

         for (ComboOneMotion.Joint joint : ROOT_CHILDREN) {
            ComboOneMotion.Transform old = source.bones[joint.ordinal()];
            Vector3f offset = new Vector3f(joint.pivot).add(old.p).rotate(jointYaw).sub(joint.pivot);
            bones[joint.ordinal()] = new ComboOneMotion.Transform(jointYaw.mul(old.q, new Quaternionf()), offset);
         }

         ComboOneMotion.Transform[] spine = new ComboOneMotion.Transform[source.spine.length];

         for (int j = 0; j < spine.length; j++) {
            ComboOneMotion.Transform old = source.spine[j];
            spine[j] = new ComboOneMotion.Transform(jointYaw.mul(old.q, new Quaternionf()), jointYaw.transform(old.p, new Vector3f()));
         }

         ComboOneMotion.Pose pose = new ComboOneMotion.Pose(bones, spine, source.heights, yaw.mul(source.blade, new Quaternionf()), source.station, DATA.grip);
         pose.rootMarker = yaw.mul(source.rootMarker, new Quaternionf());
         pose.held = source.held;
         pose.weaponTrack = source.weaponTrack;
         pose.swordShown = source.swordShown;
         yaw.transform(source.socket, pose.socket);
         return pose;
      }
   }

   private static ComboOneMotion.Pose sample(ComboOneMotion.Clip clip, double seconds, boolean inPlace) {
      return sample(clip, seconds, inPlace, null, false, false);
   }

   private static ComboOneMotion.Pose sample(
      ComboOneMotion.Clip clip, double seconds, boolean inPlace, @Nullable ComboOneMotion.Movement motion, boolean looping
   ) {
      return sample(clip, seconds, inPlace, motion, looping, false);
   }

   private static ComboOneMotion.Pose sample(
      ComboOneMotion.Clip clip, double seconds, boolean inPlace, @Nullable ComboOneMotion.Movement motion, boolean looping, boolean zeroOwnWalk
   ) {
      ComboOneMotion.Interval key = interval(clip, seconds);
      int i = key.i;
      int j = key.j;
      float t = key.t;
      ComboOneMotion.Key a = clip.keys[i];
      ComboOneMotion.Key b = clip.keys[j];
      ComboOneMotion.Transform[] bones = interpolate(a.bones, b.bones, t);
      float seamWeight = 0.0F;
      if (looping && motion != null && (motion.seam.length != 0 || motion.poseSeam != null)) {
         double remaining = clip.times[clip.times.length - 1] - seconds;
         if (remaining < 0.1) {
            float u = (float)Math.clamp(1.0 - remaining / 0.1, 0.0, 1.0);
            seamWeight = u * u * (3.0F - 2.0F * u);

            for (ComboOneMotion.LoopRotation seam : motion.seam) {
               bones[seam.joint].q.mul(new Quaternionf().slerp(seam.correction, seamWeight));
            }
         }
      }

      if (inPlace) {
         Vector3f start = DATA.keys[0].bones[ComboOneMotion.Joint.ROOT.ordinal()].p;
         Vector3f root = bones[ComboOneMotion.Joint.ROOT.ordinal()].p;
         root.x = start.x;
         root.z = start.z;
      } else if (zeroOwnWalk) {
         Vector3f start = clip.keys[0].bones[ComboOneMotion.Joint.ROOT.ordinal()].p;
         Vector3f root = bones[ComboOneMotion.Joint.ROOT.ordinal()].p;
         root.x = start.x;
         root.z = start.z;
      } else if (motion != null) {
         Vector3f root = bones[ComboOneMotion.Joint.ROOT.ordinal()].p;
         root.x = root.x - at(motion.travelX, key);
         root.z = root.z - at(motion.travelZ, key);
         if (motion.travelY != null) {
            root.y = root.y - at(motion.travelY, key);
         }
      }

      double floorKey = Math.min((double)(clip.floor.length - 1), ((double)i + t) * clip.substeps);
      int k = (int)floorKey;
      float nextLift = clip.floor[Math.min(k + 1, clip.floor.length - 1)];
      Vector3f var10000 = bones[ComboOneMotion.Joint.ROOT.ordinal()].p;
      var10000.y = var10000.y + (clip.floor[k] + (nextLift - clip.floor[k]) * (float)(floorKey - k));
      ComboOneMotion.Pose pose = new ComboOneMotion.Pose(
         bones,
         interpolate(a.spine, b.spine, t),
         clip.heights,
         a.sword.slerp(b.sword, t, new Quaternionf()),
         a.station + t * (b.station - a.station),
         clip.grip
      );
      pose.held = a.held + (b.held - a.held) * t;
      pose.weaponTrack = clip.grip != NO_SOCKET;
      if (pose.held < 1.0F && clip.grip != NO_SOCKET) {
         pose.mountReleasedSword(a.free.lerp(b.free, t, new Vector3f()));
      }

      return seamWeight > 0.0F && motion != null && motion.poseSeam != null ? motion.poseSeam.sample(pose, 1.0F - seamWeight) : pose;
   }

   public static final class Arcs {
      private final Quaternionf[] cut;
      private final Quaternionf[] offset;
      private final Quaternionf[] motion;

      private Arcs(int slots) {
         this.cut = new Quaternionf[slots];
         this.offset = new Quaternionf[slots];
         this.motion = new Quaternionf[slots];
      }
   }

   private record Clip(double[] times, ComboOneMotion.Key[] keys, float[] heights, float[] floor, int substeps, Vector3f grip) {
   }

   public record DodgeTake(String clip, int startFrame, int landFrame, int endFrame, int soundDelayTicks) {
      public double seconds(double ageTicks) {
         return this.startFrame / 60.0 + ageTicks / 20.0;
      }

      private ComboOneMotion.Movement movement() {
         return ComboOneMotion.Locomotion.dodgeRoots.getOrDefault(this.clip, ComboOneMotion.Locomotion.clips.get(this.clip));
      }

      public ComboOneMotion.Pose pose(double seconds) {
         ComboOneMotion.Movement movement = this.movement();
         return ComboOneMotion.sample(movement.clip, seconds, false, movement, false);
      }

      public double travelFraction(double seconds) {
         ComboOneMotion.Movement movement = this.movement();
         ComboOneMotion.Interval start = ComboOneMotion.interval(movement.clip, this.startFrame / 60.0);
         ComboOneMotion.Interval now = ComboOneMotion.interval(movement.clip, seconds);
         float[] x = movement.travelX;
         float[] z = movement.travelZ;
         float sx = ComboOneMotion.at(x, start);
         float sz = ComboOneMotion.at(z, start);
         float dx = x[x.length - 1] - sx;
         float dz = z[z.length - 1] - sz;
         return Math.clamp(((ComboOneMotion.at(x, now) - sx) * dx + (ComboOneMotion.at(z, now) - sz) * dz) / (dx * dx + dz * dz), 0.0F, 1.0F);
      }
   }

   private static final class Dodges {
      private static final ComboOneMotion.DodgeTake[] BY_INPUT = load();

      private static ComboOneMotion.DodgeTake[] load() {
         String[] names = new String[]{"back_l_45", "back", "back_r_45", "l", "r", "r", "front_l_45", "front", "front_r_45"};
         ComboOneMotion.DodgeTake[] result = new ComboOneMotion.DodgeTake[names.length];
         JsonObject dodges = ComboOneMotion.MELEE.getAsJsonObject("dodge");

         for (int i = 0; i < names.length; i++) {
            JsonObject take = dodges.getAsJsonObject(names[i]);
            result[i] = new ComboOneMotion.DodgeTake(
               take.get("clip").getAsString(),
               take.get("startFrame").getAsInt(),
               take.get("landFrame").getAsInt(),
               take.get("endFrame").getAsInt(),
               take.get("soundDelayTicks").getAsInt()
            );
         }

         return result;
      }
   }

   private record Interval(int i, int j, float t) {
   }

   private static enum Joint {
      ROOT("biped", 0.0F, 0.0F),
      BODY("bipedBody", 0.0F, 24.0F),
      HEAD("bipedHead", 0.0F, 24.0F),
      RIGHT_ARM("bipedRightArm", 5.0F, 22.0F),
      RIGHT_FOREARM("bipedRightForearm", 6.0F, 18.0F),
      LEFT_ARM("bipedLeftArm", -5.0F, 22.0F),
      LEFT_FOREARM("bipedLeftForearm", -6.0F, 18.0F),
      RIGHT_LEG("bipedRightLeg", 2.0F, 12.0F),
      RIGHT_SHIN("bipedRightShin", 2.0F, 6.0F),
      LEFT_LEG("bipedLeftLeg", -2.0F, 12.0F),
      LEFT_SHIN("bipedLeftShin", -2.0F, 6.0F);

      final String name;
      final Vector3f pivot;

      private Joint(String name, float x, float y) {
         this.name = name;
         this.pivot = new Vector3f(x, y, 0.0F);
      }
   }

   private record Key(ComboOneMotion.Transform[] bones, ComboOneMotion.Transform[] spine, Quaternionf sword, float station, Vector3f free, float held) {
   }

   private static final class Locomotion {
      static final Map<String, ComboOneMotion.Movement> clips = new HashMap<>();
      static final Map<String, ComboOneMotion.Movement> dodgeRoots = new HashMap<>();

      private static void load(JsonObject manifest, JsonObject tracks) {
         for (JsonElement entry : manifest.getAsJsonArray("locomotion")) {
            String id = entry.getAsString();
            ComboOneMotion.Movement motion = ComboOneMotion.movement(id, tracks);
            clips.put(id, motion);
            JsonObject dodge = tracks.getAsJsonObject(id).getAsJsonObject("dodge");
            if (dodge != null) {
               dodgeRoots.put(id, ComboOneMotion.movement(id, motion.clip, dodge));
            }
         }
      }

      static {
         load(ComboOneMotion.GAME, ComboOneMotion.json("greatsword_locomotion_roots"));
         load(ComboOneMotion.MELEE, ComboOneMotion.json("melee_locomotion_roots"));
         clips.putAll(ComboOneMotion.MeleeAttacks.clips);
      }
   }

   private record LoopRotation(int joint, Quaternionf correction) {
   }

   private static final class MeleeAttacks {
      static final Map<String, ComboOneMotion.Movement> clips = new HashMap<>();

      static {
         JsonObject tracks = ComboOneMotion.json("melee_locomotion_roots");

         for (String id : ComboOneMotion.MELEE.getAsJsonObject("combo").keySet()) {
            clips.put(id, ComboOneMotion.movement(id, tracks));
         }

         for (JsonElement entry : ComboOneMotion.json("normal_m1_chain").getAsJsonArray("steps")) {
            JsonObject step = entry.getAsJsonObject();
            String id = step.get("id").getAsString();
            clips.put(id, ComboOneMotion.movement(id, ComboOneMotion.read(id, 0), step.getAsJsonObject("root")));
         }

         for (String id : ComboOneMotion.MELEE.getAsJsonObject("fighter").keySet()) {
            clips.put(id, ComboOneMotion.movement(id, tracks));
         }
      }
   }

   private static final class MoveTakes {
      static final Map<String, ComboOneMotion.Clip> clips = new ConcurrentHashMap<>();

      static {
         for (String id : ComboOneMotion.GAME.getAsJsonObject("moves").keySet()) {
            if (!ComboOneMotion.Locomotion.clips.containsKey(id)) {
               clips.put(id, ComboOneMotion.read(id, 0));
            }
         }
      }
   }

   private record Movement(
      ComboOneMotion.Clip clip,
      float[] travelX,
      float[] travelZ,
      float[] travelY,
      float[] heading,
      double stride,
      ComboOneMotion.LoopRotation[] seam,
      @Nullable ComboOneMotion.Windup poseSeam
   ) {
   }

   public static final class Pose {
      private final ComboOneMotion.Transform[] bones;
      private final ComboOneMotion.Transform[] spine;
      private final float[] heights;
      private final Quaternionf blade;
      private final float station;
      private final Vector3f socket;
      private Quaternionf rootMarker;
      private float held = 1.0F;
      private boolean weaponTrack;
      private boolean swordShown = true;
      private static final ThreadLocal<ComboOneMotion.Pose.Scratch> SCRATCH = ThreadLocal.withInitial(ComboOneMotion.Pose.Scratch::new);

      public float weaponHoldWeight() {
         return this.held;
      }

      public boolean hasWeaponTrack() {
         return this.weaponTrack;
      }

      public boolean swordShown() {
         return this.swordShown;
      }

      private Pose(ComboOneMotion.Pose source, Quaternionf head) {
         this.bones = (ComboOneMotion.Transform[])source.bones.clone();
         this.bones[ComboOneMotion.Joint.HEAD.ordinal()] = new ComboOneMotion.Transform(head, source.bones[ComboOneMotion.Joint.HEAD.ordinal()].p);
         this.spine = source.spine;
         this.heights = source.heights;
         this.blade = source.blade;
         this.station = source.station;
         this.socket = source.socket;
         this.held = source.held;
         this.weaponTrack = source.weaponTrack;
         this.swordShown = source.swordShown;
         this.rootMarker = source.rootMarker;
      }

      private static Quaternionf lookBasis(float yaw, float pitch) {
         double x = -0.5 * pitch;
         double y = -0.5 * yaw;
         double sx = Math.sin(x);
         double cx = Math.cos(x);
         double sy = Math.sin(y);
         double cy = Math.cos(y);
         return new Quaternionf((float)(sx * cy), (float)(cx * sy), (float)(-sx * sy), (float)(cx * cy));
      }

      public ComboOneMotion.Pose aimHead(float relativeYaw, float pitch, float targetWeight, float recoveryWeight) {
         if (!(recoveryWeight <= 0.0F) && (targetWeight != 0.0F || !(Math.abs(pitch) < 0.001F))) {
            Quaternionf root = this.bones[ComboOneMotion.Joint.ROOT.ordinal()].q;
            Quaternionf head = root.mul(this.bones[ComboOneMotion.Joint.HEAD.ordinal()].q, new Quaternionf());
            Vector3f forward = head.transform(new Vector3f(0.0F, 0.0F, -1.0F));
            float yaw = (float)Math.atan2(forward.x, -forward.z);
            float inclination = (float)Math.atan2(-forward.y, Math.hypot(forward.x, forward.z));
            float delta = (float)Math.IEEEremainder(Math.toRadians(relativeYaw) - yaw, Math.PI * 2);
            float wantedYaw = yaw + recoveryWeight * targetWeight * delta;
            float wantedPitch = Math.clamp(
               inclination + recoveryWeight * ((float)Math.toRadians(pitch) - targetWeight * inclination), (float) (-Math.PI / 2), (float) (Math.PI / 2)
            );
            Quaternionf nativeBasis = lookBasis(yaw, inclination);
            Quaternionf roll = nativeBasis.difference(head, new Quaternionf());
            roll.set(0.0F, 0.0F, roll.z, roll.w).normalize();
            Quaternionf goal = lookBasis(wantedYaw, wantedPitch).mul(roll);
            return new ComboOneMotion.Pose(this, root.conjugate(new Quaternionf()).mul(goal));
         } else {
            return this;
         }
      }

      public ComboOneMotion.Pose stepFeet(Vector3f left, Vector3f right) {
         ComboOneMotion.Pose out = new ComboOneMotion.Pose(this, this.bones[ComboOneMotion.Joint.HEAD.ordinal()].q);
         out.stepLeg(ComboOneMotion.Joint.LEFT_LEG, ComboOneMotion.Joint.LEFT_SHIN, left);
         out.stepLeg(ComboOneMotion.Joint.RIGHT_LEG, ComboOneMotion.Joint.RIGHT_SHIN, right);
         return out;
      }

      private void stepLeg(ComboOneMotion.Joint upper, ComboOneMotion.Joint lower, Vector3f shift) {
         if (!(shift.lengthSquared() < 1.0E-6F)) {
            ComboOneMotion.Transform leg = this.bones[upper.ordinal()];
            ComboOneMotion.Transform shin = this.bones[lower.ordinal()];
            Vector3f hip = new Vector3f(upper.pivot).add(leg.p);
            Vector3f knee = new Vector3f(lower.pivot).add(shin.p).sub(upper.pivot).rotate(leg.q).add(hip);
            Vector3f sole = new Vector3f(0.0F, -lower.pivot.y, 0.0F).rotate(shin.q).add(lower.pivot).add(shin.p).sub(upper.pivot).rotate(leg.q).add(hip);
            Vector3f local = this.bones[ComboOneMotion.Joint.ROOT.ordinal()].q.transformInverse(new Vector3f(shift));
            double[] solved = SwordContactRules.stepLeg(
               new double[]{hip.x, hip.y, hip.z},
               new double[]{knee.x, knee.y, knee.z},
               new double[]{sole.x, sole.y, sole.z},
               new double[]{local.x, local.y, local.z}
            );
            Vector3f thigh = new Vector3f((float)solved[0], (float)solved[1], (float)solved[2]).sub(hip);
            Vector3f calf = new Vector3f((float)(solved[3] - solved[0]), (float)(solved[4] - solved[1]), (float)(solved[5] - solved[2]));
            Quaternionf turn = new Quaternionf().rotationTo(knee.sub(hip, new Vector3f()), thigh);
            Quaternionf legQ = turn.mul(leg.q, new Quaternionf());
            Quaternionf bend = new Quaternionf().rotationTo(turn.transform(sole.sub(knee, new Vector3f())), calf);
            this.bones[upper.ordinal()] = new ComboOneMotion.Transform(legQ, leg.p);
            this.bones[lower.ordinal()] = new ComboOneMotion.Transform(legQ.conjugate(new Quaternionf()).mul(bend).mul(legQ).mul(shin.q), shin.p);
         }
      }

      private Pose(ComboOneMotion.Transform[] bones, ComboOneMotion.Transform[] spine, float[] heights, Quaternionf blade, float station, Vector3f grip) {
         this.bones = bones;
         this.spine = spine;
         this.heights = heights;
         this.blade = blade;
         this.station = station;
         this.rootMarker = bones[ComboOneMotion.Joint.ROOT.ordinal()].q;
         this.socket = this.gripSocket(grip);
      }

      private Vector3f gripSocket(Vector3f grip) {
         Vector3f origin = new Vector3f(grip).add(ComboOneMotion.Joint.RIGHT_FOREARM.pivot);
         this.transform("bipedRightForearm", origin, new Vector3f());
         return origin.sub(this.blade.transform(new Vector3f(0.0F, 0.0F, this.station)));
      }

      private Vector3f freeOffset() {
         return this.held >= 1.0F ? new Vector3f() : this.socket.sub(this.gripSocket(ComboOneMotion.DATA.grip), new Vector3f());
      }

      private static float smoothstep(float x, float lower, float upper) {
         float t = Math.clamp((x - lower) / (upper - lower), 0.0F, 1.0F);
         return t * t * (3.0F - 2.0F * t);
      }

      private void mountReleasedSword(Vector3f free) {
         Quaternionf inverseTorso = this.bones[ComboOneMotion.Joint.BODY.ordinal()].q.conjugate(new Quaternionf());
         Vector3f local = new Vector3f(free).sub(0.0F, 12.0F, 0.0F).rotate(inverseTorso);
         Vector3f up = new Vector3f(0.0F, 0.0F, -1.0F).rotate(this.blade).rotate(inverseTorso);
         float carry = (1.0F - smoothstep(local.distance(2.7F, 11.4F, 1.0F), 3.5F, 8.5F)) * smoothstep(-up.y, 0.3F, 0.8F);
         Vector3f root = this.bones[ComboOneMotion.Joint.ROOT.ordinal()].p;
         if (carry > 0.0F) {
            local.y += 12.0F;
            local.z = Math.max(local.z, 4.0F);
            this.torso(local, new Vector3f());
            free.lerp(local, carry);
            this.blade.transformInverse(up.set(0.0F, 1.0F, 0.0F));
            float low = Float.POSITIVE_INFINITY;

            for (Vector3f vertex : ComboOneMotion.SWORD_HULL) {
               low = Math.min(low, vertex.dot(up));
            }

            free.y = free.y + Math.max(0.0F, 0.22F - free.y - root.y - low) * carry;
         }

         this.socket.lerp(free.add(root), 1.0F - this.held);
      }

      private void rigid(ComboOneMotion.Joint joint, Vector3f point, Vector3f normal) {
         ComboOneMotion.Transform transform = this.bones[joint.ordinal()];
         point.sub(joint.pivot).rotate(transform.q).add(joint.pivot).add(transform.p);
         normal.rotate(transform.q);
      }

      private void limb(ComboOneMotion.Joint upper, ComboOneMotion.Joint lower, boolean distal, Vector3f point, Vector3f normal) {
         float w = distal ? 1.0F : Math.clamp((lower.pivot.y + 2.0F - point.y) * 0.25F, 0.0F, 1.0F);
         if (w > 0.0F) {
            ComboOneMotion.Transform child = this.bones[lower.ordinal()];
            Quaternionf q = w == 1.0F ? child.q : SCRATCH.get().rotation.identity().slerp(child.q, w);
            point.sub(lower.pivot).rotate(q).add(lower.pivot).fma(w, child.p);
            normal.rotate(q);
         }

         this.rigid(upper, point, normal);
      }

      private void spinePoint(int j, Vector3f point, Vector3f normal) {
         point.y = point.y - this.heights[j];
         point.rotate(this.spine[j].q).add(this.spine[j].p);
         normal.rotate(this.spine[j].q);
      }

      private void torso(Vector3f point, Vector3f normal) {
         int j = 0;

         while (j < this.heights.length - 2 && point.y > this.heights[j + 1]) {
            j++;
         }

         float w = Math.clamp((point.y - this.heights[j]) / (this.heights[j + 1] - this.heights[j]), 0.0F, 1.0F);
         ComboOneMotion.Pose.Scratch work = SCRATCH.get();
         work.point.set(point);
         work.normal.set(normal);
         this.spinePoint(j, point, normal);
         this.spinePoint(j + 1, work.point, work.normal);
         point.lerp(work.point, w);
         normal.lerp(work.normal, w);
         if (normal.lengthSquared() > 0.0F) {
            normal.normalize();
         }
      }

      public void transform(String bone, Vector3f point, Vector3f normal) {
         switch (bone) {
            case "bipedBody":
               this.torso(point, normal);
               break;
            case "bipedHead":
            case "bipedHeadwear":
               this.rigid(ComboOneMotion.Joint.HEAD, point, normal);
               break;
            case "bipedRightArm":
            case "bipedRightForearm":
               this.limb(ComboOneMotion.Joint.RIGHT_ARM, ComboOneMotion.Joint.RIGHT_FOREARM, bone.equals("bipedRightForearm"), point, normal);
               break;
            case "bipedLeftArm":
            case "bipedLeftForearm":
               this.limb(ComboOneMotion.Joint.LEFT_ARM, ComboOneMotion.Joint.LEFT_FOREARM, bone.equals("bipedLeftForearm"), point, normal);
               break;
            case "bipedRightLeg":
            case "bipedRightShin":
               this.limb(ComboOneMotion.Joint.RIGHT_LEG, ComboOneMotion.Joint.RIGHT_SHIN, bone.equals("bipedRightShin"), point, normal);
               break;
            case "bipedLeftLeg":
            case "bipedLeftShin":
               this.limb(ComboOneMotion.Joint.LEFT_LEG, ComboOneMotion.Joint.LEFT_SHIN, bone.equals("bipedLeftShin"), point, normal);
               break;
            case "biped":
               point.rotate(this.rootMarker).add(this.bones[ComboOneMotion.Joint.ROOT.ordinal()].p);
               normal.rotate(this.rootMarker);
               return;
            default:
               throw new IllegalArgumentException("Unknown Combo 1 bone " + bone);
         }

         this.rigid(ComboOneMotion.Joint.ROOT, point, normal);
      }

      public Matrix4f boneMatrix(String bone, float y, Matrix4f out) {
         ComboOneMotion.Pose.Scratch work = SCRATCH.get();
         switch (bone) {
            case "bipedBody":
               int j = 0;

               while (j < this.heights.length - 2 && y > this.heights[j + 1]) {
                  j++;
               }

               float w = Math.clamp((y - this.heights[j]) / (this.heights[j + 1] - this.heights[j]), 0.0F, 1.0F);
               this.spineMatrix(j, out).lerp(this.spineMatrix(j + 1, work.matrix), w);
               break;
            case "bipedHead":
            case "bipedHeadwear":
               this.rigidMatrix(ComboOneMotion.Joint.HEAD, out);
               break;
            case "bipedRightArm":
            case "bipedRightForearm":
               this.limbMatrix(ComboOneMotion.Joint.RIGHT_ARM, ComboOneMotion.Joint.RIGHT_FOREARM, bone.equals("bipedRightForearm"), y, out);
               break;
            case "bipedLeftArm":
            case "bipedLeftForearm":
               this.limbMatrix(ComboOneMotion.Joint.LEFT_ARM, ComboOneMotion.Joint.LEFT_FOREARM, bone.equals("bipedLeftForearm"), y, out);
               break;
            case "bipedRightLeg":
            case "bipedRightShin":
               this.limbMatrix(ComboOneMotion.Joint.RIGHT_LEG, ComboOneMotion.Joint.RIGHT_SHIN, bone.equals("bipedRightShin"), y, out);
               break;
            case "bipedLeftLeg":
            case "bipedLeftShin":
               this.limbMatrix(ComboOneMotion.Joint.LEFT_LEG, ComboOneMotion.Joint.LEFT_SHIN, bone.equals("bipedLeftShin"), y, out);
               break;
            case "biped":
               return out.translation(this.bones[ComboOneMotion.Joint.ROOT.ordinal()].p).rotate(this.rootMarker);
            default:
               throw new IllegalArgumentException("Unknown Combo 1 bone " + bone);
         }

         return this.rigidMatrix(ComboOneMotion.Joint.ROOT, work.matrix).mul(out, out);
      }

      public Matrix4f bodyAttachmentMatrix(Matrix4f out) {
         this.rigidMatrix(ComboOneMotion.Joint.BODY, out);
         return this.rigidMatrix(ComboOneMotion.Joint.ROOT, SCRATCH.get().matrix).mul(out, out);
      }

      public float skinKey(String bone, float y) {
         return switch (bone) {
            case "bipedBody" -> {
               int j = 0;

               while (j < this.heights.length - 2 && y > this.heights[j + 1]) {
                  j++;
               }

               yield j + Math.clamp((y - this.heights[j]) / (this.heights[j + 1] - this.heights[j]), 0.0F, 1.0F);
            }
            case "bipedRightArm" -> Math.clamp((ComboOneMotion.Joint.RIGHT_FOREARM.pivot.y + 2.0F - y) * 0.25F, 0.0F, 1.0F);
            case "bipedLeftArm" -> Math.clamp((ComboOneMotion.Joint.LEFT_FOREARM.pivot.y + 2.0F - y) * 0.25F, 0.0F, 1.0F);
            case "bipedRightLeg" -> Math.clamp((ComboOneMotion.Joint.RIGHT_SHIN.pivot.y + 2.0F - y) * 0.25F, 0.0F, 1.0F);
            case "bipedLeftLeg" -> Math.clamp((ComboOneMotion.Joint.LEFT_SHIN.pivot.y + 2.0F - y) * 0.25F, 0.0F, 1.0F);
            default -> 0.0F;
         };
      }

      private Matrix4f rigidMatrix(ComboOneMotion.Joint joint, Matrix4f out) {
         ComboOneMotion.Transform transform = this.bones[joint.ordinal()];
         return out.translation(joint.pivot).translate(transform.p).rotate(transform.q).translate(-joint.pivot.x, -joint.pivot.y, -joint.pivot.z);
      }

      private Matrix4f spineMatrix(int j, Matrix4f out) {
         return out.translation(this.spine[j].p).rotate(this.spine[j].q).translate(0.0F, -this.heights[j], 0.0F);
      }

      private void limbMatrix(ComboOneMotion.Joint upper, ComboOneMotion.Joint lower, boolean distal, float y, Matrix4f out) {
         float w = distal ? 1.0F : Math.clamp((lower.pivot.y + 2.0F - y) * 0.25F, 0.0F, 1.0F);
         out.identity();
         if (w > 0.0F) {
            ComboOneMotion.Transform child = this.bones[lower.ordinal()];
            Quaternionf q = w == 1.0F ? child.q : SCRATCH.get().rotation.identity().slerp(child.q, w);
            out.translation(lower.pivot)
               .translate(child.p.x * w, child.p.y * w, child.p.z * w)
               .rotate(q)
               .translate(-lower.pivot.x, -lower.pivot.y, -lower.pivot.z);
         }

         this.rigidMatrix(upper, SCRATCH.get().matrix).mul(out, out);
      }

      public Quaternionf boneRotation(int bone) {
         return this.bones[bone].q;
      }

      public Vector3f boneOffset(int bone) {
         return this.bones[bone].p;
      }

      public Quaternionf spineRotation(int station) {
         return this.spine[station].q;
      }

      public Vector3f spineOffset(int station) {
         return this.spine[station].p;
      }

      public void setBlend(ComboOneMotion.Pose from, ComboOneMotion.Pose to, float t) {
         for (int i = 0; i < this.bones.length; i++) {
            from.bones[i].q.slerp(to.bones[i].q, t, this.bones[i].q);
            from.bones[i].p.lerp(to.bones[i].p, t, this.bones[i].p);
         }

         for (int i = 0; i < this.spine.length; i++) {
            from.spine[i].q.slerp(to.spine[i].q, t, this.spine[i].q);
            from.spine[i].p.lerp(to.spine[i].p, t, this.spine[i].p);
         }
      }

      public void sword(Vector3f point, Vector3f normal) {
         point.rotate(this.blade).add(this.socket);
         normal.rotate(this.blade);
      }

      public Vector3f lowestSteel() {
         Vector3f localUp = this.blade.transformInverse(new Vector3f(0.0F, 1.0F, 0.0F));
         Vector3f bottom = null;
         float low = Float.POSITIVE_INFINITY;

         for (Vector3f vertex : ComboOneMotion.SWORD_HULL) {
            if (!(vertex.z > -3.625F)) {
               float y = localUp.dot(vertex);
               if (y < low) {
                  low = y;
                  bottom = vertex;
               }
            }
         }

         return this.blade.transform(new Vector3f(Objects.requireNonNull(bottom))).add(this.socket);
      }

      public Matrix4f swordMatrix(Matrix4f result) {
         return result.translation(this.socket).rotate(this.blade);
      }

      private static final class Scratch {
         final Vector3f point = new Vector3f();
         final Vector3f normal = new Vector3f();
         final Quaternionf rotation = new Quaternionf();
         final Matrix4f matrix = new Matrix4f();
      }
   }

   private record Transform(Quaternionf q, Vector3f p) {
      ComboOneMotion.Transform interpolate(ComboOneMotion.Transform end, float t) {
         return new ComboOneMotion.Transform(this.q.slerp(end.q, t, new Quaternionf()), this.p.lerp(end.p, t, new Vector3f()));
      }
   }

   public static final class Windup {
      private final ComboOneMotion.Pose outgoing;
      private final ComboOneMotion.Transform[] bones;
      private final ComboOneMotion.Transform[] spine;
      private final Quaternionf rootMarker;
      private final Quaternionf blade;
      private final Vector3f freeOffset;
      private final float station;
      private final float held;

      public Windup(ComboOneMotion.Pose outgoingInAttackBasis, ComboOneMotion.Pose nativeAtCut) {
         this.outgoing = outgoingInAttackBasis;
         this.bones = differences(nativeAtCut.bones, this.outgoing.bones);
         this.spine = differences(nativeAtCut.spine, this.outgoing.spine);
         this.rootMarker = nativeAtCut.rootMarker.difference(this.outgoing.rootMarker, new Quaternionf());
         this.blade = nativeAtCut.blade.difference(this.outgoing.blade, new Quaternionf());
         this.station = this.outgoing.station - nativeAtCut.station;
         this.held = this.outgoing.held - nativeAtCut.held;
         this.freeOffset = this.outgoing.freeOffset().sub(nativeAtCut.freeOffset());
      }

      private static ComboOneMotion.Transform[] differences(ComboOneMotion.Transform[] nativeAtCut, ComboOneMotion.Transform[] from) {
         ComboOneMotion.Transform[] offsets = new ComboOneMotion.Transform[from.length];

         for (int i = 0; i < offsets.length; i++) {
            offsets[i] = new ComboOneMotion.Transform(
               nativeAtCut[i].q.difference(from[i].q, new Quaternionf()), from[i].p.sub(nativeAtCut[i].p, new Vector3f())
            );
         }

         return offsets;
      }

      private static Quaternionf apply(Quaternionf current, Quaternionf offset, float remaining) {
         return new Quaternionf().slerp(offset, remaining).premul(current);
      }

      private static ComboOneMotion.Transform[] apply(ComboOneMotion.Transform[] current, ComboOneMotion.Transform[] offsets, float remaining) {
         ComboOneMotion.Transform[] result = new ComboOneMotion.Transform[current.length];

         for (int i = 0; i < result.length; i++) {
            result[i] = new ComboOneMotion.Transform(apply(current[i].q, offsets[i].q, remaining), new Vector3f(current[i].p).fma(remaining, offsets[i].p));
         }

         return result;
      }

      public ComboOneMotion.Pose sample(ComboOneMotion.Pose nativeNow, float nativeWeight) {
         if (nativeWeight <= 0.0F) {
            return this.outgoing;
         } else if (nativeWeight >= 1.0F) {
            return nativeNow;
         } else {
            float remaining = 1.0F - nativeWeight;
            ComboOneMotion.Pose pose = new ComboOneMotion.Pose(
               apply(nativeNow.bones, this.bones, remaining),
               apply(nativeNow.spine, this.spine, remaining),
               nativeNow.heights,
               apply(nativeNow.blade, this.blade, remaining),
               nativeNow.station + remaining * this.station,
               ComboOneMotion.DATA.grip
            );
            pose.rootMarker = apply(nativeNow.rootMarker, this.rootMarker, remaining);
            pose.held = Math.clamp(nativeNow.held + remaining * this.held, 0.0F, 1.0F);
            pose.weaponTrack = this.outgoing.weaponTrack && nativeNow.weaponTrack;
            pose.swordShown = nativeNow.swordShown;
            if (nativeNow.held < 1.0F) {
               pose.socket.add(nativeNow.freeOffset());
            }

            pose.socket.fma(remaining, this.freeOffset);
            return pose;
         }
      }
   }
}
