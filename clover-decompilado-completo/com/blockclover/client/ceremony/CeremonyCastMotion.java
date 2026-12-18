package com.blockclover.client.ceremony;

import com.blockclover.client.character.SceneNpcMotion;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

final class CeremonyCastMotion {
   final CeremonyCastMotion.Sheet sheet;

   CeremonyCastMotion(CeremonyVisualData.Files files) throws IOException {
      InputStreamReader reader = new InputStreamReader(files.open("cast_cues.json"), StandardCharsets.UTF_8);

      try {
         this.sheet = (CeremonyCastMotion.Sheet)new Gson().fromJson(reader, CeremonyCastMotion.Sheet.class);
      } catch (Throwable var6) {
         try {
            reader.close();
         } catch (Throwable var5) {
            var6.addSuppressed(var5);
         }

         throw var6;
      }

      reader.close();
      if (this.sheet.roles.length != 25) {
         throw new IOException("Invalid Hage cast size");
      }
   }

   static double ramp(double t, double lo, double hi) {
      double u = Math.clamp((t - lo) / (hi - lo), 0.0, 1.0);
      return u * u * (3.0 - 2.0 * u);
   }

   CeremonyCastMotion.Cue cue(int index, CeremonyCastMotion.Phase phase, int leaf, double shot, double castClock, double conversation) {
      CeremonyCastMotion.Role role = this.sheet.roles[index];
      boolean film = phase == CeremonyCastMotion.Phase.FILM;
      boolean finished = phase == CeremonyCastMotion.Phase.COMPLETE;
      double head = !film && phase != CeremonyCastMotion.Phase.ANTICIPATION ? 0.78 : 0.18;
      double weight = 1.0;
      if (index == 1) {
         head = 1.0;
         weight = 0.6;
      } else {
         if (phase == CeremonyCastMotion.Phase.CONVERSATION && index == 2) {
            head = 0.22;
         }

         if (film || finished) {
            double catchAt = index == 0 ? this.sheet.approaches[leaf - 3] : role.arrival;
            weight *= finished ? 0.0 : 1.0 - ramp(shot, catchAt - 1.8, catchAt - 1.0);
         }
      }

      double since = Double.NaN;
      if (film && index == 1) {
         since = shot - this.sheet.invitation + 0.2;
      }

      if (phase == CeremonyCastMotion.Phase.CONVERSATION && index == 2) {
         since = conversation - 0.38;
      }

      if ("candidate_7".equals(role.role)) {
         if (film) {
            since = shot - this.sheet.gallery - 1.4;
         } else if (phase == CeremonyCastMotion.Phase.WALK || phase == CeremonyCastMotion.Phase.CONVERSATION) {
            since = castClock - 2.15;
         }
      }

      if (Double.isFinite(since)) {
         double duration = SceneNpcMotion.duration(role.gesture);
         if (since >= 0.0 && since < duration) {
            return new CeremonyCastMotion.Cue(role.gesture, since, (float)(ramp(since, 0.0, 0.38) * (1.0 - ramp(since, duration - 0.48, duration))), 1.0F);
         }

         weight *= since < 0.0 ? 1.0 - ramp(since, -0.38, 0.0) : ramp(since, duration, duration + 0.38);
      }

      return new CeremonyCastMotion.Cue(role.idle, (castClock + role.offset) % SceneNpcMotion.duration(role.idle), (float)weight, (float)head);
   }

   static float[][] base(float[] angles, int index, double clock) {
      float[][] pose = new float[11][3];
      int[] bones = new int[]{2, 1, 3, 5, 7, 9};

      for (int i = 0; i < bones.length; i++) {
         System.arraycopy(angles, 3 * i, pose[bones[i]], 0, 3);
      }

      double time = clock + index * 2.21;

      for (int side = 0; side < 2; side++) {
         int arm = 3 + 2 * side;
         int leg = 7 + 2 * side;
         double offset = side * 1.8;
         double elbow = 0.38 + 0.055 * Math.sin(time * 0.84 + offset);
         double knee = 0.14 + 0.032 * Math.cos(time * 0.68 + offset);
         pose[arm][0] = pose[arm][0] + (float)Math.atan2(6.0 * Math.sin(elbow), 4.0 + 6.0 * Math.cos(elbow));
         pose[leg][0] = pose[leg][0] - (float)(knee * 0.5);
         pose[arm + 1][0] = (float)(-elbow);
         pose[leg + 1][0] = (float)knee;
      }

      return pose;
   }

   record Cue(String id, double seconds, float weight, float headWeight) {
   }

   static enum Phase {
      WALK,
      CONVERSATION,
      ANTICIPATION,
      FILM,
      COMPLETE;
   }

   record Role(String role, String idle, String gesture, double offset, double arrival) {
   }

   record Sheet(CeremonyCastMotion.Role[] roles, double gallery, double invitation, double[] approaches) {
   }
}
