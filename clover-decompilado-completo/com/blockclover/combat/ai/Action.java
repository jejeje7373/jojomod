package com.blockclover.combat.ai;

import org.jspecify.annotations.Nullable;

public abstract class Action {
   public final FighterDef.Option option;
   protected final KitBrain brain;
   protected final FighterBody body;
   protected final int prep;
   private final int recoveryTicks;
   private final int plantRecovery;
   protected int windup;
   protected int active;
   protected final int chosen;
   protected boolean landed;
   static final int TELL_WAIT = 40;
   private int t;
   private int wait;
   private int waitedForTell;
   private Action.Phase phase = Action.Phase.WINDUP;
   private boolean begun;
   boolean dropped;

   protected Action(KitBrain brain, FighterDef.Option option) {
      this.brain = brain;
      this.body = brain.body;
      this.option = option;
      double k = brain.windupFactor();
      this.prep = (int)Math.round(option.prep() * k);
      FighterDef.PlantedOpening opening = option.plantedOpening();
      if (opening != null && brain.level() >= opening.fromLevel()) {
         this.recoveryTicks = Math.max(option.recovery(), opening.recoveryTicks());
         this.plantRecovery = opening.plantTicks();
      } else {
         this.recoveryTicks = option.recovery();
         this.plantRecovery = 0;
      }

      this.chosen = brain.windupVariant(option);
      this.windup = this.prep + (int)Math.round(this.chosen * k);
      this.active = option.active();
   }

   final Action after(int delay) {
      this.wait = delay;
      return this;
   }

   final boolean tick() {
      if (this.wait-- > 0) {
         this.brain.flowStep(0.7, this.option.turn());
         return false;
      } else {
         if (!this.begun) {
            if (!this.brain.mayTell(this.option)) {
               this.brain.flowStep(0.5, this.option.turn());
               this.dropped = ++this.waitedForTell > 40;
               return this.dropped;
            }

            this.begun = true;
            if (!this.begin()) {
               return true;
            }

            this.body.actionBeat(this.option, Action.Beat.BEGIN, this.windup);
            if (this.option.armour() == FighterDef.Armour.WINDUP || this.option.armour() == FighterDef.Armour.ALL) {
               this.body.hyperArmour(this.windup + 1);
            }
         }

         if (this.phase == Action.Phase.WINDUP) {
            if (this.t < this.windup) {
               if (this.t == (int)Math.round(this.option.clipAt() * this.brain.windupFactor())) {
                  this.clip();
               }

               if (this.t == this.prep && this.option.armour() == FighterDef.Armour.LOCKED) {
                  this.body.hyperArmour(this.windup - this.prep + 1);
               }

               this.windup(this.t++);
               return false;
            }

            this.enter(Action.Phase.ACTIVE);
            this.body.actionBeat(this.option, Action.Beat.LAUNCH, this.windup);
            this.launch();
            if (this.option.armour() == FighterDef.Armour.ACTIVE
               || this.option.armour() == FighterDef.Armour.LOCKED
               || this.option.armour() == FighterDef.Armour.ALL) {
               this.body.hyperArmour(this.active + 1);
            } else if (this.option.armour() == FighterDef.Armour.WINDUP) {
               this.body.hyperArmour(0);
            }
         }

         if (this.phase == Action.Phase.ACTIVE) {
            if (this.t < this.active && !this.active(this.t++)) {
               return false;
            }

            this.unarm();
            this.body.actionBeat(this.option, Action.Beat.FINISH, this.windup);
            Action next = this.followUp();
            if (next != null) {
               this.end(false);
               this.brain.follow(this, next);
               return false;
            }

            this.enter(Action.Phase.RECOVERY);
            if (this.recoveryTicks > 0) {
               this.body.open(this.recoveryTicks);
            }

            this.recover();
         }

         int rec = this.recoveryTicks;
         int blendAt = this.brain.humanoid() ? (rec <= 6 ? Math.min(2, rec) : Math.min(4, rec / 3)) : (rec <= 8 ? Math.min(2, rec) : rec * 2 / 3);
         if (this.t < Math.max(blendAt, this.plantRecovery)) {
            this.body.halt();
            this.faceTarget();
         } else {
            this.brain.recoveryFlow(this.brain.humanoid() ? 0.85 : 0.55, Math.max(this.brain.humanoid() ? 20.0 : 16.0, this.option.turn()));
         }

         return this.t++ >= rec;
      }
   }

   private void enter(Action.Phase next) {
      this.phase = next;
      this.t = 0;
   }

   private void unarm() {
      if (this.option.armour() != FighterDef.Armour.NONE) {
         this.body.hyperArmour(0);
      }
   }

   final void cut() {
      if (this.begun) {
         this.body.actionBeat(this.option, Action.Beat.INTERRUPT, this.windup);
      }

      if (this.phase != Action.Phase.RECOVERY) {
         this.unarm();
      }

      this.end(true);
   }

   public Action.Phase phase() {
      return this.phase;
   }

   public int phaseTick() {
      return this.t;
   }

   public int windupTicks() {
      return this.windup - this.prep;
   }

   protected void clip() {
      if (!this.option.clip().isEmpty()) {
         this.body.playAction(this.option.clip(), this.option.root());
         this.body.actionBeat(this.option, Action.Beat.CLIP, this.windup);
      }
   }

   protected final void faceTarget() {
      this.body.face(FootworkRules.yaw(this.body.pos(), this.brain.trackPos()), this.option.turn());
   }

   protected boolean begin() {
      return true;
   }

   protected void windup(int t) {
      this.body.halt();
      this.faceTarget();
   }

   protected void launch() {
   }

   protected boolean active(int t) {
      return false;
   }

   @Nullable
   protected Action followUp() {
      return this.brain.chain(this, this.landed ? "onHit" : "onMiss", this.landed ? this.option.onHit() : this.option.onMiss());
   }

   protected boolean canCounterInterrupt() {
      return this.phase == Action.Phase.RECOVERY && this.t >= Math.max(this.plantRecovery, Math.min(4, this.recoveryTicks / 3));
   }

   protected boolean attacks() {
      return this.option.token() != FighterDef.Token.NONE;
   }

   protected void recover() {
   }

   protected void end(boolean interrupted) {
   }

   public static enum Beat {
      BEGIN,
      CLIP,
      LAUNCH,
      FINISH,
      INTERRUPT;
   }

   public static enum Phase {
      WINDUP,
      ACTIVE,
      RECOVERY;
   }
}
