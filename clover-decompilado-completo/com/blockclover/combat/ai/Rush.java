package com.blockclover.combat.ai;

import com.blockclover.combat.TellShape;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class Rush extends Action {
   private final Set<UUID> struck = new HashSet<>();
   private final double speed;
   private float yaw;
   private double length;
   private Vec3 from;
   private Vec3 last;
   private boolean crashed;

   Rush(KitBrain brain, FighterDef.Option option) {
      super(brain, option);
      this.speed = option.num("speed", 0.4);
   }

   @Override
   protected void windup(int t) {
      this.body.halt();
      if (t < this.prep) {
         this.faceTarget();
      } else {
         if (t == this.prep) {
            this.lock();
         }

         this.body.face(this.yaw, 30.0);
      }
   }

   private void lock() {
      Vec3 pos = this.body.pos();
      boolean humanoid = this.brain.humanoid();
      Vec3 base = !(this.option.num("track", 0.0) > 0.0) && !humanoid ? this.brain.seen().pos() : this.brain.trackPos();
      Vec3 vel = humanoid ? this.brain.trackVelocity() : this.brain.seen().velocity();
      double ahead = this.option.num("ahead", 0.0) + (humanoid ? Math.min(8.0, (this.windup - this.prep) * 0.55) : 0.0);
      Vec3 aim = this.brain.aim(this.option, pos, base.add(vel.multiply(1.0, 0.0, 1.0).scale(ahead)), this.speed);
      this.yaw = FootworkRules.yaw(pos, aim);
      this.length = FootworkRules.rushLength(FootworkRules.distance(pos, aim), this.option.num("past", 2.0), this.option.shape().length());
      Vec3 dir = FootworkRules.direction(this.yaw);

      for (double d = 1.0; d < this.length + 0.5; d++) {
         if (this.brain.arena.hazard(this.body, pos.add(dir.scale(d)))) {
            this.length = Math.max(0.0, d - 1.5);
            break;
         }
      }

      this.active = (int)Math.ceil(this.length / this.speed) + 4;
      if (this.option.shape().show()) {
         this.body.tell(TellShape.line(pos, this.yaw, this.length, this.option.shape().radius()), this.windup - this.prep);
      }
   }

   @Override
   protected void launch() {
      if (this.from == null && this.windup == this.prep) {
         this.lock();
      }

      if (this.option.num("gait", 0.0) > 0.0) {
         this.body.stopAction();
      }

      if (this.option.num("up", 0.0) > 0.0) {
         this.body.jump(this.option.num("up", 0.0));
      }

      if (!this.option.combo().isEmpty()) {
         this.body.playCombo(this.option.combo(), 0, 0.0);
      }

      this.from = this.last = this.body.pos();
   }

   @Override
   protected void end(boolean interrupted) {
      if (interrupted && !this.option.combo().isEmpty()) {
         this.body.stopCombo();
      }
   }

   @Override
   protected boolean active(int t) {
      Vec3 pos = this.body.pos();
      double gone = FootworkRules.distance(this.from, pos);
      double step = FootworkRules.distance(this.last, pos);
      TellShape line = TellShape.line(this.last, pos, this.option.shape().radius());

      for (FightBody v : this.brain.withinReach(pos, this.option.shape().radius() + this.speed + 1.5)) {
         if (!this.struck.contains(v.id()) && line.hits(v.box()) && this.brain.hit(v, this.option)) {
            this.struck.add(v.id());
            this.landed = true;
         }
      }

      this.last = pos;
      if (t > 1 && this.body.blocked() && step < this.speed * 0.35) {
         this.crashed = true;
         return true;
      } else if (gone >= this.length - 0.05) {
         return true;
      } else {
         this.body.halt();
         this.body.face(this.yaw, 30.0);
         this.body.drive(FootworkRules.direction(this.yaw).scale(Math.min(this.speed, this.length - gone)));
         return false;
      }
   }

   @Nullable
   @Override
   protected Action followUp() {
      this.body.drive(Vec3.ZERO);
      return this.crashed ? null : super.followUp();
   }

   @Override
   protected void recover() {
      int crash = (int)this.option.num("crash", 0.0);
      if (this.crashed && crash > 0) {
         this.body.open(crash + this.option.recovery());
         this.body.stun(crash);
      }
   }
}
