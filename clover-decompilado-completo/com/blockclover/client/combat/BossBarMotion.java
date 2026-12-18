package com.blockclover.client.combat;

final class BossBarMotion {
   private double health;
   private double maximum;
   private double before;
   private double hitAt;
   private int phase = -1;
   private double phaseAt = Double.NEGATIVE_INFINITY;

   void openAfterHit(double now, double shareBefore, double max) {
      this.health = Math.clamp(shareBefore, 0.0, 1.0);
      this.maximum = max;
      this.before = this.health;
      this.hitAt = now;
   }

   void update(double now, double current, double max, int begun) {
      double next = Math.clamp(current / Math.max(1.0, max), 0.0, 1.0);
      if (this.maximum != max || next > this.health) {
         this.before = next;
      } else if (next < this.health) {
         this.before = this.chip(now);
         this.hitAt = now;
      }

      this.health = next;
      this.maximum = max;
      if (this.phase >= 0 && begun > this.phase) {
         this.phaseAt = now;
      }

      if (begun < this.phase) {
         this.phaseAt = Double.NEGATIVE_INFINITY;
      }

      this.phase = begun;
   }

   double health() {
      return this.health;
   }

   double chip(double now) {
      return BossBarPaint.chipAt(this.health, this.before, now - this.hitAt);
   }

   int pulse(double now) {
      return BossBarPaint.phaseLight(now - this.phaseAt);
   }
}
