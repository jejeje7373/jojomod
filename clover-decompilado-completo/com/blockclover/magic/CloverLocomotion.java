package com.blockclover.magic;

import java.util.Map;

public final class CloverLocomotion {
   private final Map<String, CloverClipCore.BodyClip> clips;
   private static final double FLOOR_EPSILON = 0.00390625;
   private String clip = "idle";
   private double phase;
   private double rate = 1.0;
   private double previousBrace;
   private double brace;
   private double descent;
   private boolean initialized;
   private boolean wasGrounded;
   private boolean reverse;
   private boolean leftGround;
   private boolean jumped;
   private CloverPosePlayer.Gait gait = CloverPosePlayer.Gait.IDLE;

   public CloverLocomotion(Map<String, CloverClipCore.BodyClip> clips) {
      this.clips = clips;
   }

   public CloverPosePlayer.Gait gait() {
      return this.gait;
   }

   public void tick(CloverLocomotion.Motion m) {
      if (this.initialized) {
         this.phase = this.clips.get(this.clip).tickAt(this.phase + this.rate);
      }

      this.gait = CloverPosePlayer.pick(this.gait, m.speed());
      this.previousBrace = this.brace;
      this.brace = 0.0;
      if (!m.grounded() || this.initialized && !this.wasGrounded) {
         this.descent = this.descent + Math.max(0.0, -m.rise());
      }

      if (!m.grounded()) {
         this.leftGround = this.leftGround | this.wasGrounded;
         boolean takingOff = m.jumped() || m.remote() && this.leftGround && !this.jumped && this.descent <= 0.00390625 && m.rise() > 0.06;
         if (takingOff) {
            this.jumped = true;
            this.start("jump", this.clips.get("jump").lastPlantTick());
         } else if (this.clip.equals("jump") ? m.rise() <= 0.0 : this.descent > 0.00390625 || Math.abs(m.rise()) > 0.00390625) {
            this.select("fall");
            this.brace = m.brace();
         }
      } else {
         if (!this.initialized || this.wasGrounded || !this.jumped && !(this.descent > 0.00390625)) {
            if (!this.clip.equals("land") || this.phase >= this.clips.get("land").length()) {
               this.ground(m);
            }
         } else {
            this.start("land", 0.0);
         }

         this.descent = 0.0;
         this.jumped = false;
         this.leftGround = false;
      }

      this.initialized = true;
      this.wasGrounded = m.grounded();
   }

   private void ground(CloverLocomotion.Motion m) {
      int lower = this.clips.get("crouch_entry").length();
      if (m.crouching()) {
         if (this.clip.equals("crouch_entry") && this.phase < lower) {
            this.reverse = false;
            this.rate = 1.0;
         } else if (!this.clip.equals("crouch_entry") && !this.clip.equals("crouch") && !this.clip.equals("crouch_walk") && this.initialized) {
            this.start("crouch_entry", 0.0);
         } else {
            boolean moving = m.speed() > (this.clip.equals("crouch_walk") ? 0.12 : 0.26);
            this.select(moving ? "crouch_walk" : "crouch");
            if (moving) {
               this.rate = Math.min(3.0, m.speed() / this.clips.get(this.clip).speed());
            }
         }
      } else if (this.clip.equals("crouch") || this.clip.equals("crouch_walk") || this.clip.equals("crouch_entry") && this.phase > 0.0) {
         if (!this.clip.equals("crouch_entry")) {
            this.start("crouch_entry", lower);
         }

         this.reverse = true;
         this.rate = -1.0;
      } else {
         this.select(switch (this.gait) {
            case IDLE -> "idle";
            case WALK -> "walk";
            case RUN -> "run";
         });
         this.rate = CloverPosePlayer.rate(this.clips.get(this.clip).speed(), m.speed());
      }
   }

   private void select(String id) {
      if (!this.clip.equals(id)) {
         this.start(id, 0.0);
      }
   }

   private void start(String id, double tick) {
      this.clip = id;
      this.phase = tick;
      this.rate = 1.0;
      this.reverse = false;
   }

   public CloverLocomotion.Frame frame(double partial) {
      double subTick = Math.clamp(partial, 0.0, 1.0);
      return new CloverLocomotion.Frame(
         this.clip,
         this.clips.get(this.clip).tickAt(this.phase + subTick * this.rate),
         this.reverse,
         this.clip.equals("fall") ? this.previousBrace + (this.brace - this.previousBrace) * subTick : 0.0
      );
   }

   public record Frame(String clip, double tick, boolean reverse, double landingBlend) {
   }

   public record Motion(boolean grounded, boolean crouching, boolean jumped, boolean remote, double rise, double speed, double brace) {
   }
}
