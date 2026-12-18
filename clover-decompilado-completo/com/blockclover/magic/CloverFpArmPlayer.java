package com.blockclover.magic;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jspecify.annotations.Nullable;

public final class CloverFpArmPlayer {
   public static final double BOB = 0.3;
   public static final CloverClipCore.ArmPose REST = new CloverClipCore.ArmPose(new double[]{0.0, 0.0, 0.0}, new double[]{0.0, 0.0, 0.0});
   @Nullable
   private String source;
   private double switchedAt;
   @Nullable
   private CloverFpArmPlayer.Arms from;
   @Nullable
   private CloverFpArmPlayer.Arms last;

   public static CloverFpArmPlayer.Mode mode(boolean swinging, boolean plain, boolean emptyOrGrimoire) {
      if (!swinging && plain) {
         return emptyOrGrimoire ? CloverFpArmPlayer.Mode.FULL : CloverFpArmPlayer.Mode.BOB;
      } else {
         return CloverFpArmPlayer.Mode.VANILLA;
      }
   }

   public static boolean hasKeys(@Nullable JsonObject fpArm, boolean off) {
      if (fpArm == null) {
         return false;
      } else {
         JsonObject row = fpArm;
         if (off) {
            if (!fpArm.has("off") || !fpArm.get("off").isJsonObject()) {
               return false;
            }

            row = fpArm.getAsJsonObject("off");
         }

         JsonElement keys = row.get("keys");
         return keys != null && keys.isJsonArray() && !keys.getAsJsonArray().isEmpty();
      }
   }

   public static CloverFpArmPlayer.Arms clipArms(CloverClipCore.BodyClip clip, double phase, double mainWeight, boolean offAllowed) {
      return clipArms(clip, phase, mainWeight, offAllowed, false);
   }

   public static CloverFpArmPlayer.Arms clipArms(CloverClipCore.BodyClip clip, double phase, double mainWeight, boolean offAllowed, boolean leftMain) {
      JsonObject fp = clip.fpArm();
      double tick = clip.tickAt(phase);
      CloverClipCore.ArmPose main = scale(CloverClipCore.fpArmAt(fp, tick, leftMain), mainWeight);
      return new CloverFpArmPlayer.Arms(main, offAllowed && hasKeys(fp, !leftMain) ? CloverClipCore.fpArmAt(fp, tick, !leftMain) : null);
   }

   public static CloverClipCore.ArmPose scale(CloverClipCore.ArmPose a, double w) {
      return lerp(REST, a, w);
   }

   public static CloverClipCore.ArmPose lerp(CloverClipCore.ArmPose a, CloverClipCore.ArmPose b, double k) {
      double[] rot = new double[3];
      double[] pos = new double[3];

      for (int i = 0; i < 3; i++) {
         rot[i] = a.rot()[i] + (b.rot()[i] - a.rot()[i]) * k;
         pos[i] = a.pos()[i] + (b.pos()[i] - a.pos()[i]) * k;
      }

      return new CloverClipCore.ArmPose(rot, pos);
   }

   public static boolean atRest(CloverClipCore.ArmPose a) {
      for (int i = 0; i < 3; i++) {
         if (a.rot()[i] != 0.0 || a.pos()[i] != 0.0) {
            return false;
         }
      }

      return true;
   }

   @Nullable
   public String source() {
      return this.source;
   }

   public CloverFpArmPlayer.Arms play(String key, CloverFpArmPlayer.Arms target, double now) {
      if (!key.equals(this.source)) {
         this.from = this.last;
         this.source = key;
         this.switchedAt = now;
      }

      double k = (now - this.switchedAt) / 2.0;
      CloverFpArmPlayer.Arms out = target;
      if (this.from != null && k < 1.0) {
         k = Math.max(0.0, k);
         CloverClipCore.ArmPose fromOff = this.from.off() == null ? REST : this.from.off();
         out = new CloverFpArmPlayer.Arms(lerp(this.from.main(), target.main(), k), target.off() == null ? null : lerp(fromOff, target.off(), k));
      }

      this.last = out;
      return out;
   }

   public record Arms(CloverClipCore.ArmPose main, @Nullable CloverClipCore.ArmPose off) {
      public static final CloverFpArmPlayer.Arms REST_ARMS = new CloverFpArmPlayer.Arms(CloverFpArmPlayer.REST, null);
   }

   public static enum Mode {
      VANILLA,
      FULL,
      BOB;
   }
}
