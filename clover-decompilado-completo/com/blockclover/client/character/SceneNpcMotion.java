package com.blockclover.client.character;

import com.blockclover.combat.ComboOneMotion;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class SceneNpcMotion {
   private static final String FOLDER = "/assets/blockclover/animations/unreal/";
   private static final String[] NAMES = new String[]{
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
   };
   private static final int[] PARENT = new int[]{-1, 0, 0, 0, 3, 0, 5, 0, 7, 0, 9};
   private static final float[] X = new float[]{0.0F, 0.0F, 0.0F, 5.0F, 6.0F, -5.0F, -6.0F, 2.0F, 2.0F, -2.0F, -2.0F};
   private static final float[] Y = new float[]{0.0F, 24.0F, 24.0F, 22.0F, 18.0F, 22.0F, 18.0F, 12.0F, 6.0F, 12.0F, 6.0F};
   private static final float[] SPINE = new float[]{12.0F, 14.173083F, 18.035671F, 20.703663F, 24.0F};
   private static final Gson GSON = new Gson();
   private static final Map<String, SceneNpcMotion.Clip> TAKES = load();
   private static final float[] RIG_SPINE = ComboOneMotion.spineHeights();
   private static final Quaternionf[] SQ = new Quaternionf[]{new Quaternionf(), new Quaternionf(), new Quaternionf()};
   private static final Vector3f[] SP = new Vector3f[]{new Vector3f(), new Vector3f(), new Vector3f()};

   private SceneNpcMotion() {
   }

   private static <V> V read(String id, Class<V> type) {
      String file = "/assets/blockclover/animations/unreal/" + id + ".json";

      try {
         Object var4;
         try (InputStreamReader in = new InputStreamReader(Objects.requireNonNull(SceneNpcMotion.class.getResourceAsStream(file), file), StandardCharsets.UTF_8)) {
            var4 = GSON.fromJson(in, type);
         }

         return (V)var4;
      } catch (IOException var8) {
         throw new IllegalStateException("Reading " + file, var8);
      }
   }

   private static Map<String, SceneNpcMotion.Clip> load() {
      HashMap<String, SceneNpcMotion.Clip> clips = new HashMap<>();

      for (String id : read("generic_npc_game", SceneNpcMotion.Roles.class).cutscenes.keySet()) {
         SceneNpcMotion.Source data = read(id, SceneNpcMotion.Source.class);
         if (!id.equals(data.id)
            || !Arrays.equals((Object[])data.bones, (Object[])NAMES)
            || data.torso.joints.length != SPINE.length
            || data.frames.length < 2
            || data.torso.frames.length != data.frames.length
            || data.floorOffsets.values.length != 1 + data.floorOffsets.substeps * (data.frames.length - 1)) {
            throw new IllegalStateException("Unexpected Generic NPC skeleton or clock in " + id);
         }

         for (int i = 0; i < SPINE.length; i++) {
            if (Math.abs(data.torso.joints[i].y - SPINE[i]) > 1.0E-4F) {
               throw new IllegalStateException("Spine height in " + id);
            }
         }

         double[] times = Arrays.stream(data.frames).mapToDouble(SceneNpcMotion.JointFrame::t).toArray();
         clips.put(id, new SceneNpcMotion.Clip(data, times));
      }

      return Map.copyOf(clips);
   }

   public static void preload() {
   }

   public static double duration(String id) {
      return TAKES.get(id).data.duration;
   }

   public static float[] spineHeights() {
      return (float[])SPINE.clone();
   }

   private static Quaternionf rotation(Quaternionf result, float[] q) {
      return result.set(q[0], q[1], q[2], q[3]).normalize();
   }

   private static Quaternionf directed(Quaternionf result, float[] angles) {
      return result.rotationZYX(angles[2], -angles[1], -angles[0]);
   }

   public static Matrix4f[] palette(@Nullable String id, double seconds, float weight, float headWeight, float[][] base) {
      Matrix4f[] result = new Matrix4f[NAMES.length + SPINE.length];

      for (int i = 0; i < result.length; i++) {
         result[i] = new Matrix4f();
      }

      fillPalette(result, id, seconds, weight, headWeight, base);
      return result;
   }

   public static boolean has(String id) {
      return TAKES.containsKey(id);
   }

   public static Matrix4f[] playerPalette(ComboOneMotion.Pose pose) {
      Matrix4f[] result = new Matrix4f[NAMES.length + SPINE.length];

      for (int i = 0; i < NAMES.length; i++) {
         result[i] = pose.boneMatrix(NAMES[i], Y[i] - (i != 4 && i != 6 && i != 8 && i != 10 ? 0 : 4), new Matrix4f());
      }

      for (int i = 0; i < SPINE.length; i++) {
         result[NAMES.length + i] = pose.boneMatrix("bipedBody", SPINE[i], new Matrix4f());
      }

      return result;
   }

   public static void sampleInto(String id, double seconds, ComboOneMotion.Pose out) {
      SceneNpcMotion.Clip clip = Objects.requireNonNull(TAKES.get(id), id);
      double time = Math.clamp(seconds, 0.0, clip.times[clip.times.length - 1]);
      int found = Arrays.binarySearch(clip.times, time);
      int a = found < 0 ? -found - 2 : found;
      int b = Math.min(a + 1, clip.times.length - 1);
      float alpha = a == b ? 0.0F : (float)((time - clip.times[a]) / (clip.times[b] - clip.times[a]));
      SceneNpcMotion.Floor floor = clip.data.floorOffsets;
      float phase = Math.min((a + alpha) * floor.substeps, (float)(floor.values.length - 1));
      int f = (int)phase;
      float lift = floor.values[f] + (phase - f) * (floor.values[Math.min(f + 1, floor.values.length - 1)] - floor.values[f]);
      SceneNpcMotion.JointFrame first = clip.data.frames[a];
      SceneNpcMotion.JointFrame last = clip.data.frames[b];

      for (int i = 0; i < NAMES.length; i++) {
         out.boneOffset(i).set(first.p[i]).lerp(SP[0].set(last.p[i]), alpha);
         rotation(out.boneRotation(i), first.r[i]).slerp(rotation(SQ[0], last.r[i]), alpha);
      }

      out.boneOffset(0).y += lift;
      SceneNpcMotion.SpineFrame from = clip.data.torso.frames[a];
      SceneNpcMotion.SpineFrame to = clip.data.torso.frames[b];

      for (int s = 0; s < RIG_SPINE.length; s++) {
         float h = RIG_SPINE[s];
         int j = 0;

         while (j < SPINE.length - 2 && h > SPINE[j + 1]) {
            j++;
         }

         float w = Math.clamp((h - SPINE[j]) / (SPINE[j + 1] - SPINE[j]), 0.0F, 1.0F);

         for (int k = 0; k < 2; k++) {
            int station = j + k;
            rotation(SQ[k], from.q[station]).slerp(rotation(SQ[2], to.q[station]), alpha);
            SP[2].set(from.p[station]).lerp(SP[1].set(to.p[station]), alpha);
            SP[k].set(0.0F, h - SPINE[station], 0.0F).rotate(SQ[k]).add(SP[2]);
         }

         SQ[0].slerp(SQ[1], w, out.spineRotation(s));
         SP[0].lerp(SP[1], w, out.spineOffset(s));
      }
   }

   public static void fillPalette(Matrix4f[] result, @Nullable String id, double seconds, float weight, float headWeight, float[][] base) {
      SceneNpcMotion.Clip clip = id != null && !(weight <= 0.0F) ? Objects.requireNonNull(TAKES.get(id), id) : null;
      weight = clip == null ? 0.0F : Math.clamp(weight, 0.0F, 1.0F);
      int a = 0;
      int b = 0;
      float alpha = 0.0F;
      float lift = 0.0F;
      if (clip != null) {
         double time = Math.clamp(seconds, 0.0, clip.times[clip.times.length - 1]);
         int found = Arrays.binarySearch(clip.times, time);
         a = found < 0 ? -found - 2 : found;
         b = Math.min(a + 1, clip.times.length - 1);
         alpha = a == b ? 0.0F : (float)((time - clip.times[a]) / (clip.times[b] - clip.times[a]));
         SceneNpcMotion.Floor floor = clip.data.floorOffsets;
         float phase = Math.min((a + alpha) * floor.substeps, (float)(floor.values.length - 1));
         int f = (int)phase;
         lift = floor.values[f] + (phase - f) * (floor.values[Math.min(f + 1, floor.values.length - 1)] - floor.values[f]);
      }

      Quaternionf q = new Quaternionf();
      Quaternionf end = new Quaternionf();
      Vector3f p = new Vector3f();
      Vector3f next = new Vector3f();

      for (int i = 0; i < NAMES.length; i++) {
         Matrix4f transform = i == 0 ? result[i].identity() : result[i].set(result[PARENT[i]]);
         float mix = i == 2 ? weight * headWeight : weight;
         if (clip != null && mix > 0.0F) {
            SceneNpcMotion.JointFrame first = clip.data.frames[a];
            SceneNpcMotion.JointFrame last = clip.data.frames[b];
            p.set(first.p[i]).lerp(next.set(last.p[i]), alpha);
            if (i == 0) {
               p.y += lift;
            }

            p.mul(mix);
            rotation(q, first.r[i]).slerp(rotation(end, last.r[i]), alpha);
            if (mix < 1.0F) {
               q.slerp(directed(end, base[i]), 1.0F - mix);
            }
         } else {
            p.zero();
            directed(q, base[i]);
         }

         transform.translate(X[i] + p.x, Y[i] + p.y, p.z).rotate(q).translate(-X[i], -Y[i], 0.0F);
      }

      Quaternionf body = directed(new Quaternionf(), base[1]);

      for (int i = 0; i < SPINE.length; i++) {
         Matrix4f transform = result[NAMES.length + i];
         if (clip == null) {
            transform.set(result[1]);
         } else {
            SceneNpcMotion.SpineFrame firstx = clip.data.torso.frames[a];
            SceneNpcMotion.SpineFrame lastx = clip.data.torso.frames[b];
            p.set(firstx.p[i]).lerp(next.set(lastx.p[i]), alpha);
            rotation(q, firstx.q[i]).slerp(rotation(end, lastx.q[i]), alpha);
            if (weight < 1.0F) {
               next.set(0.0F, SPINE[i] - Y[1], 0.0F).rotate(body).add(0.0F, Y[1], 0.0F);
               p.lerp(next, 1.0F - weight);
               q.slerp(body, 1.0F - weight);
            }

            transform.set(result[0]).translate(p).rotate(q).translate(0.0F, -SPINE[i], 0.0F);
         }
      }
   }

   private record Clip(SceneNpcMotion.Source data, double[] times) {
   }

   private record Floor(int substeps, float[] values) {
   }

   private record JointFrame(double t, float[][] p, float[][] r) {
   }

   private record Roles(Map<String, String> cutscenes) {
   }

   private record Source(
      String id, double duration, String[] bones, SceneNpcMotion.JointFrame[] frames, SceneNpcMotion.Torso torso, SceneNpcMotion.Floor floorOffsets
   ) {
   }

   private record SpineFrame(float[][] p, float[][] q) {
   }

   private record Station(float y) {
   }

   private record Torso(SceneNpcMotion.Station[] joints, SceneNpcMotion.SpineFrame[] frames) {
   }
}
