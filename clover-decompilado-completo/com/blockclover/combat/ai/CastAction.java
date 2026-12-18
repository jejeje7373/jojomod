package com.blockclover.combat.ai;

import com.blockclover.combat.CombatTable;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.hideout.HideoutScrollRules;
import com.blockclover.magic.CloverGrimoires;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class CastAction extends Action {
   private final boolean feet;
   private final double yaw;
   private final double pitch;
   private final double beside;
   @Nullable
   private final FightBody other;
   private final int lock;
   private int hold;
   private boolean cast;
   private long castStart;
   @Nullable
   private Vec3 locked;

   private CastAction(KitBrain brain, FighterDef.Option option, @Nullable FightBody other) {
      super(brain, option);
      this.other = other;
      this.feet = option.num("feet", 0.0) > 0.0;
      double error = brain.error(option);
      this.yaw = brain.gaussian() * error;
      this.pitch = this.feet ? 0.0 : brain.gaussian() * error * 0.5;
      this.lock = (int)option.num("lock", 0.0);
      Vec3 aimPos = brain.humanoid() ? brain.trackPos() : brain.seen().pos();
      Vec3 v = brain.humanoid() ? brain.trackVelocity() : brain.seen().velocity();
      Vec3 across = FootworkRules.across(aimPos, this.body.pos(), 1);
      double side = v.x * across.x + v.z * across.z;
      this.beside = option.num("beside", 0.0) * (Math.abs(side) < 0.05 ? (brain.arena.random().nextBoolean() ? 1.0 : -1.0) : Math.signum(side));
   }

   @Nullable
   static Action of(KitBrain brain, FighterDef.Option option) {
      String at = option.text("at", "");
      FightBody other = at.isEmpty() ? null : brain.nearest(option.max(), b -> b.kit().equals(at) && brain.arena.canHarm(brain.body, b));
      return !at.isEmpty() && other == null ? null : new CastAction(brain, option, other);
   }

   static int launchOf(String move) {
      CloverGrimoires.Move page = CloverGrimoires.move(move);
      CombatTable.Thrown thrown = CombatTable.get().thrown().get(move);
      return page != null ? page.launchTick() : (thrown != null ? thrown.launch() : 0);
   }

   private Vec3 aim() {
      if (this.locked != null) {
         return this.locked;
      } else if (this.other != null) {
         return this.other.pos().add(0.0, this.feet ? 0.0 : 1.0, 0.0);
      } else if (this.brain.humanoid()) {
         Vec3 live = this.brain.trackPos().add(0.0, this.feet ? 0.0 : 1.0, 0.0);
         FightBody.Cast c = this.body.cast();
         boolean manaBolt = this.option.move().equals("hage_three_leaf_mana_bolt");
         boolean crescent = this.option.move().equals("yuno_crescent_kamaitachi");
         boolean groundTell = CombatTable.get().groundTells().contains(this.option.move());
         Vec3 led;
         if (HideoutScrollRules.aimLock(this.body.kit(), this.option.move(), -1) >= 0) {
            led = this.brain.lead(this.option, this.body.eye(), live, 0.0, this.option.lead().at(this.brain.level(), 10.0));
         } else if (manaBolt) {
            double untilImpact = c != null
               ? Math.max(0.0, (double)(c.impact() - this.brain.arena.now()))
               : Math.max(0.0, (double)(this.windup - this.phaseTick())) + this.option.num("lands", 4.0);
            double cap = this.option.lead().at(this.brain.level(), 10.5);
            double leadTicks = Math.min(cap, untilImpact * 0.78);
            led = this.brain.lead(this.option, this.body.eye(), live, 0.0, leadTicks);
            Vec3 dir = led.subtract(this.body.eye());
            double dist = dir.length();
            double reach = Math.min(16.0, Math.max(dist + 2.5, this.option.max()));
            if (dist > 0.5 && dist < reach) {
               led = this.body.eye().add(dir.scale(reach / dist));
            }
         } else if (crescent) {
            double cap = this.option.lead().at(this.brain.level(), 3.0);
            double untilImpact = c != null
               ? Math.max(0.0, (double)(c.impact() - this.brain.arena.now()))
               : Math.max(0.0, (double)(this.windup - this.phaseTick())) + this.option.num("lands", 7.0);
            led = this.brain.lead(this.option, this.body.eye(), live, 0.0, Math.min(cap, untilImpact * 0.35));
            Vec3 horiz = new Vec3(led.x - this.body.pos().x, 0.0, led.z - this.body.pos().z);
            double hDist = horiz.length();
            double range = 14.0;
            if (hDist > 0.25 && hDist < range) {
               double scale = range / hDist;
               double dy = Math.clamp(led.y - (this.body.pos().y + 1.15), -2.0, 2.0);
               led = new Vec3(this.body.pos().x + horiz.x * scale, this.body.pos().y + 1.15 + dy, this.body.pos().z + horiz.z * scale);
            }
         } else if (groundTell && c != null && this.brain.arena.now() >= c.launch()) {
            led = live;
         } else if (groundTell && c != null) {
            double untilImpact = Math.max(0.0, (double)(c.impact() - this.brain.arena.now())) + 1.0;
            double leadTicks = Math.min(10.5, untilImpact * 0.68);
            led = this.brain.lead(this.option, this.body.eye(), live, 0.0, leadTicks);
         } else {
            double untilLaunch = c == null ? 0.0 : Math.max(0.0, (double)(c.launch() - this.brain.arena.now()));
            led = this.brain.lead(this.option, this.body.eye(), live, this.option.num("speed", 1.0), untilLaunch + 1.0);
         }

         return AimRules.off(this.body.eye(), led.add(FootworkRules.across(live, this.body.pos(), 1).scale(this.beside)), this.yaw, this.pitch);
      } else {
         Vec3 at = this.brain.seen().pos().add(0.0, this.feet ? 0.0 : 1.0, 0.0);
         return AimRules.off(
            this.body.eye(),
            this.brain
               .lead(this.option, this.body.eye(), at, this.option.num("speed", 1.0))
               .add(FootworkRules.across(at, this.body.pos(), 1).scale(this.beside)),
            this.yaw,
            this.pitch
         );
      }
   }

   @Override
   protected boolean begin() {
      if (this.option.windups().isEmpty()) {
         this.hold = (int)this.option.num("hold", 0.0);
         if (this.hold > 0) {
            this.windup = this.hold + Math.max(1, (int)this.option.num("lands", 1.0));
            if (this.option.shape() != null && this.option.shape().show()) {
               this.body.tell(this.option.shape().at(this.body.pos(), this.body.yaw()), this.windup);
            }
         }
      } else {
         this.hold = Math.max(0, this.windup - this.prep - launchOf(this.option.move()));
      }

      return this.hold > 0 || this.start(0);
   }

   private boolean start(int t) {
      if (!this.body.startCast(this.option.move(), this::aim)) {
         return false;
      } else {
         this.cast = true;
         this.castStart = this.brain.arena.now();
         FightBody.Cast c = this.body.cast();
         this.windup = t + (c == null ? 0 : (int)Math.max(0L, c.launch() - this.brain.arena.now()));
         long release = c == null ? 0L : this.releaseTick(c);
         this.active = c == null ? 0 : (int)Math.max(0L, release - c.launch());
         return true;
      }
   }

   private long releaseTick(FightBody.Cast c) {
      return CombatTable.get().groundTells().contains(this.option.move())
         ? this.castStart
            + CombatTable.get()
               .groundRelease(this.option.move(), (int)(c.launch() - this.castStart), (int)(c.impact() - this.castStart), (int)(c.end() - this.castStart))
         : c.end();
   }

   @Override
   protected void windup(int t) {
      this.body.halt();
      if (this.lock > 0 && this.locked == null && t >= this.windup - this.lock) {
         this.locked = this.aim();
         int ticks = this.windup - t + (int)this.option.num("lands", 0.0);
         if (this.option.num("tell", 0.0) > 0.0) {
            double ahead = this.option.num("ahead", 0.0);
            Vec3 at = ahead > 0.0 ? this.body.pos().add(FootworkRules.flat(this.locked.subtract(this.body.pos())).scale(ahead)) : this.locked;
            this.body
               .tell(
                  TellShape.circle(new Vec3(at.x, (this.other != null ? this.other.pos() : this.brain.seen().pos()).y, at.z), this.option.num("tell", 0.0)),
                  ticks
               );
         } else if (this.option.shape() != null && this.option.shape().show()) {
            this.body.tell(this.option.shape().at(this.body.pos(), FootworkRules.yaw(this.body.pos(), this.locked)), ticks);
         }
      }

      if (this.locked == null) {
         this.faceTarget();
      } else {
         this.body.face(FootworkRules.yaw(this.body.pos(), this.locked), 30.0);
      }

      if (!this.cast && t >= this.hold && !this.start(t)) {
         this.windup = t + 1;
      }
   }

   @Override
   protected void launch() {
      if (this.cast) {
         this.brain.castCommitted(this.option.id());
      }
   }

   boolean windingUpCast() {
      return this.cast && this.phase() == Action.Phase.WINDUP;
   }

   boolean accepted() {
      return this.cast;
   }

   @Override
   protected void recover() {
      if (this.cast) {
         this.brain.bigSpellRecovered(this.option.move(), this.option.recovery());
      }
   }

   @Override
   protected boolean active(int t) {
      this.body.halt();
      if (this.locked == null) {
         this.faceTarget();
      } else {
         this.body.face(FootworkRules.yaw(this.body.pos(), this.locked), 30.0);
      }

      return false;
   }

   @Override
   protected void end(boolean interrupted) {
      if (interrupted && this.cast) {
         this.body.cancelCast();
      }
   }
}
