package com.blockclover.combat.ai;

import com.blockclover.combat.TellShape;
import net.minecraft.world.phys.Vec3;

final class Blow extends Action {
   private static final int SET = 4;
   private TellShape shape;
   private int blow;
   private int due;
   private Vec3 leapTo;

   Blow(KitBrain brain, FighterDef.Option option) {
      super(brain, option);
      this.active = option.beats().stream().mapToInt(Integer::intValue).sum();
   }

   @Override
   protected void windup(int t) {
      this.body.halt();
      boolean shown = this.option.shape() != null && this.option.shape().show();
      if (t < this.prep || !shown && t < this.windup - 4) {
         this.faceTarget();
         if (!shown && this.option.num("press", 0.0) > 0.0 && FootworkRules.distance(this.body.pos(), this.brain.seen().pos()) > 1.4) {
            this.body.moveTo(this.brain.seen().pos(), this.option.num("press", 0.0));
         }
      }

      if (t == this.prep && shown) {
         this.leapTo = this.option.text("at", "self").equals("target") ? this.brain.seen().pos() : null;
         this.shape = this.option.shape().at(this.leapTo != null ? this.leapTo : this.body.pos(), this.body.yaw());
         this.body.tell(this.shape, this.windup - this.prep);
      }

      int hop = (int)this.option.num("hopAt", 11.0);
      if (this.leapTo != null && t >= this.windup - hop) {
         this.body
            .drive(
               FootworkRules.flat(this.leapTo.subtract(this.body.pos()))
                  .scale(FootworkRules.distance(this.body.pos(), this.leapTo) / Math.max(1, this.windup - t))
            );
      }

      if (this.option.num("up", 0.0) > 0.0 && t == this.windup - (int)this.option.num("hopAt", 11.0)) {
         this.body.jump(this.option.num("up", 0.0));
      }
   }

   @Override
   protected void launch() {
      if (this.option.num("gait", 0.0) > 0.0) {
         this.body.stopAction();
      }

      this.strike();
   }

   @Override
   protected boolean active(int t) {
      this.body.halt();
      if (t < this.due - 4) {
         this.faceTarget();
      }

      if (t + 1 >= this.due) {
         this.strike();
      }

      return false;
   }

   private void strike() {
      if (this.option.shape() != null) {
         TellShape at = this.shape != null ? this.shape : this.option.shape().at(this.body.pos(), this.body.yaw());
         this.shape = null;

         for (FightBody v : this.brain.withinReach(this.body.pos(), this.option.shape().reach() + 2.0)) {
            this.landed = this.landed | (at.hits(v.box()) && this.brain.hit(v, this.option));
         }
      }

      if (this.blow < this.option.beats().size()) {
         this.due = this.due + this.option.beats().get(this.blow++);
      } else {
         this.due = Integer.MAX_VALUE;
      }
   }
}
