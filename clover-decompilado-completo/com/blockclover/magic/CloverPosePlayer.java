package com.blockclover.magic;

import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class CloverPosePlayer {
   public static final double MOVE_FROM = 0.8;
   public static final double IDLE_BELOW = 0.4;
   public static final double RUN_FROM = 4.9645;
   public static final double RUN_BELOW = 4.317;
   public static final double RATE_MIN = 0.5;
   public static final double RATE_MAX = 1.6;
   private static final double BLEND = 2.0;
   @Nullable
   private String source;
   private double switchedAt;
   private double lastTime = Double.NaN;
   private double phase;
   @Nullable
   private Map<String, CloverClipCore.BonePose> from;
   @Nullable
   private Map<String, CloverClipCore.BonePose> last;
   private CloverPosePlayer.Gait gait = CloverPosePlayer.Gait.IDLE;

   public static CloverPosePlayer.Gait pick(CloverPosePlayer.Gait current, double speed) {
      boolean moving = current == CloverPosePlayer.Gait.IDLE ? speed > 0.8 : speed > 0.4;
      if (!moving) {
         return CloverPosePlayer.Gait.IDLE;
      } else {
         return speed >= (current == CloverPosePlayer.Gait.RUN ? 4.317 : 4.9645) ? CloverPosePlayer.Gait.RUN : CloverPosePlayer.Gait.WALK;
      }
   }

   public static double rate(double clipSpeed, double speed) {
      return clipSpeed > 0.0 ? Math.max(0.5, Math.min(1.6, speed / clipSpeed)) : 1.0;
   }

   public CloverPosePlayer.Gait gait() {
      return this.gait;
   }

   public CloverPosePlayer.Gait updateGait(double speed) {
      this.gait = pick(this.gait, speed);
      return this.gait;
   }

   public double phase() {
      return this.phase;
   }

   @Nullable
   public String source() {
      return this.source;
   }

   public Map<String, CloverClipCore.BonePose> locomotion(CloverClipCore.BodyClip clip, double now, double rate) {
      double dt = this.advance(now);
      if (!clip.id().equals(this.source)) {
         this.switchTo(clip.id(), now);
         this.phase = 0.0;
      }

      double since = now - this.switchedAt;
      this.phase = this.phase + Math.min(dt, Math.max(0.0, since - 2.0)) * rate;
      if (clip.length() > 0) {
         this.phase = this.phase % clip.length();
      }

      return this.emit(clip.sampleTick(this.phase), since);
   }

   public Map<String, CloverClipCore.BonePose> cast(String key, CloverClipCore.Clip clip, double clipSeconds, double now) {
      this.advance(now);
      if (!key.equals(this.source)) {
         this.switchTo(key, now);
      }

      return this.emit(clip.sample(Math.max(0.0, clipSeconds)), now - this.switchedAt);
   }

   public Map<String, CloverClipCore.BonePose> posed(String key, Map<String, CloverClipCore.BonePose> pose, double now) {
      this.advance(now);
      if (!key.equals(this.source)) {
         this.switchTo(key, now);
      }

      return this.emit(pose, now - this.switchedAt);
   }

   public void drew(Map<String, CloverClipCore.BonePose> pose) {
      this.last = pose;
   }

   private double advance(double now) {
      double dt = Double.isNaN(this.lastTime) ? 0.0 : Math.max(0.0, Math.min(20.0, now - this.lastTime));
      if (Double.isNaN(this.lastTime) || now > this.lastTime) {
         this.lastTime = now;
      }

      return dt;
   }

   private void switchTo(String id, double now) {
      this.from = this.last;
      this.source = id;
      this.switchedAt = now;
   }

   private Map<String, CloverClipCore.BonePose> emit(Map<String, CloverClipCore.BonePose> target, double since) {
      Map<String, CloverClipCore.BonePose> out = CloverClipCore.blend(this.from, target, since);
      this.last = out;
      return out;
   }

   public static enum Gait {
      IDLE,
      WALK,
      RUN;
   }
}
