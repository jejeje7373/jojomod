package com.blockclover.combat.ai;

import com.blockclover.combat.TellShape;
import com.blockclover.magic.CloverComboDef;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

final class ComboAction extends Action {
   private final List<CloverComboDef.Step> steps;
   private final Set<UUID> struckStep = new HashSet<>();
   private int step;
   private int startAt;
   @Nullable
   private TellShape shape;
   private boolean hit;
   private final boolean fixedCone;
   private boolean holdingCone;
   private double travel = 1.0;
   private static final double CLOSE = 0.9;
   private static final int SWEEP_AFTER = 1;

   private ComboAction(KitBrain brain, FighterDef.Option option, CloverComboDef combo) {
      super(brain, option);
      this.fixedCone = option.flag("fixedCone") && option.shape().show();
      this.steps = combo.steps().subList(0, Math.clamp((long)((int)option.num("steps", 99.0)), 1, combo.steps().size()));
      this.startAt = -this.hitTick(0);
      this.windup = Math.max(this.windup, this.prep + this.hitTick(0));
      int last = this.startAt;

      for (int i = 1; i < this.steps.size(); i++) {
         last += this.steps.get(i - 1).chain();
      }

      this.active = last + this.hitTick(this.steps.size() - 1) + 1 + 1;
   }

   @Nullable
   static Action of(KitBrain brain, FighterDef.Option option) {
      CloverComboDef combo = CloverComboDef.get(option.combo());
      return combo != null && option.shape() != null ? new ComboAction(brain, option, combo) : null;
   }

   private int hitTick(int step) {
      return this.steps.get(step).hits()[0];
   }

   @Override
   protected void windup(int t) {
      if (t < this.prep) {
         this.faceTarget();
         double stepSpeed = this.option.num("stepSpeed", this.brain.walkSpeed()) * this.brain.speedFactor();
         if (FootworkRules.distance(this.body.pos(), this.brain.trackPos()) > 1.4) {
            this.body.moveTo(this.brain.arenaDestination(this.brain.trackPos()), stepSpeed);
         } else {
            this.body.halt();
         }
      } else if (!this.option.shape().show() && t <= this.windup - this.hitTick(0)) {
         this.body.halt();
         this.faceTarget();
      } else {
         this.body.halt();
      }

      if (t == this.prep) {
         this.faceTarget();
         this.travel = this.room();
         this.tell(this.windup - this.prep);
      }

      if (this.fixedCone && this.shape != null) {
         this.body.face(this.shape.yaw(), this.option.turn());
      }

      if (t == this.windup - this.hitTick(0)) {
         if (!this.option.shape().show()) {
            this.faceTarget();
            this.travel = this.room();
         }

         this.struckStep.clear();
         this.body.playCombo(this.option.combo(), 0, this.travel);
      }
   }

   @Override
   protected boolean active(int t) {
      int hitAt = this.startAt + this.hitTick(this.step);
      if (this.fixedCone && t <= hitAt && this.shape != null) {
         this.body.face(this.shape.yaw(), this.option.turn());
      }

      if (t >= Math.max(0, this.fixedCone ? hitAt : hitAt - 1) && t <= hitAt + 1) {
         TellShape at = this.shape != null ? this.shape : this.shape();

         for (FightBody v : this.brain.withinReach(this.body.pos(), this.option.shape().reach() + 2.0)) {
            if (!this.struckStep.contains(v.id()) && at.hits(v.box()) && this.brain.hit(v, this.option, this.step, this.step + 1 == this.steps.size())) {
               this.struckStep.add(v.id());
               this.hit = true;
               this.landed = true;
            }
         }
      }

      boolean hasNext = this.step + 1 < this.steps.size();
      int chainAt = this.startAt + this.steps.get(this.step).chain();
      if (hasNext && t > hitAt + 1 && t < chainAt) {
         if (this.fixedCone) {
            this.body.halt();
            return false;
         } else {
            this.faceTarget();
            if (FootworkRules.distance(this.body.pos(), this.brain.trackPos()) > 1.9) {
               this.body.moveTo(this.brain.arenaDestination(this.brain.trackPos()), this.brain.runSpeed() * 0.72);
            } else {
               this.body.halt();
            }

            return false;
         }
      } else if (hasNext && t == chainAt) {
         if (!this.hit && this.option.num("stop", 0.0) > 0.0) {
            return true;
         } else {
            this.body.halt();
            if (!this.fixedCone) {
               this.faceTarget();
            }

            this.step++;
            this.startAt = t;
            this.hit = false;
            this.struckStep.clear();
            this.travel = this.room();
            this.body.playCombo(this.option.combo(), this.step, this.travel);
            if (!this.fixedCone) {
               this.tell(this.hitTick(this.step));
            }

            return false;
         }
      } else {
         this.body.halt();
         if (!hasNext && t > hitAt + 1) {
            this.faceTarget();
         }

         return false;
      }
   }

   private double room() {
      double full = this.steps.get(this.step).rootTravel();
      double gap = FootworkRules.distance(this.body.pos(), this.brain.trackPos()) - 0.9;
      return full <= 0.0 ? 1.0 : Math.clamp(gap / full, 0.0, 1.0);
   }

   private void tell(int ticks) {
      if (this.option.shape().show()) {
         if (this.fixedCone) {
            this.shape = this.shape(this.brain.meleeLockYaw());
            this.holdingCone = true;
            this.body.tell(this.shape, ticks, this.active);
            return;
         }

         TellShape at = this.shape();
         this.shape = new TellShape(
            at.kind(),
            at.origin().add(FootworkRules.direction(this.body.yaw()).scale(this.steps.get(this.step).rootTravel() * this.travel * 0.25)),
            at.yaw(),
            at.length(),
            at.radius(),
            at.halfAngle()
         );
         this.body.tell(this.shape, ticks);
      }
   }

   private TellShape shape() {
      return this.shape(this.body.yaw());
   }

   private TellShape shape(float yaw) {
      FighterDef.Shape s = this.option.shape();
      double angle = this.option.json().has("angles") ? this.option.json().getAsJsonArray("angles").get(this.step).getAsDouble() : s.angle();
      return new FighterDef.Shape(s.kind(), s.length(), s.radius(), angle, s.show()).at(this.body.pos(), yaw);
   }

   @Override
   protected void recover() {
      this.clearCone();
   }

   private void clearCone() {
      if (this.holdingCone) {
         this.body.dropTell();
         this.holdingCone = false;
      }
   }

   @Override
   protected void end(boolean interrupted) {
      this.clearCone();
      if (interrupted) {
         this.body.stopCombo();
      }
   }
}
