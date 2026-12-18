package com.blockclover.magic;

import com.blockclover.aim.CloverMeleeFocus;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.DodgeLog;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.combat.MeleeFooting;
import com.blockclover.combat.SwordContactRules;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CloverMeleeApproach {
   private static final double FIST_ADVANCE_CAP = 1.15;
   private static final double FIST_FINISHER_ADVANCE_CAP = 1.45;
   private static final double FIST_ENGAGE_GAP = 1.65;
   private static final double FIST_FINISHER_ENGAGE_GAP = 2.0;
   private final int targetId;
   private final boolean sword;
   private final int strike;
   private final double gap;
   private final float heading;
   private final long pressTick;
   private final double rate;
   private double previousFrame;
   private double openingRetreat;
   private double closingSpent;
   private double pressX;
   private double pressZ;
   private double foePressX;
   private double foePressZ;
   private double pressDist;
   private double chaseSpent;
   private double lastOpened;
   private double pace;
   private boolean closingAllowed;
   private long checked = Long.MIN_VALUE;
   private long paceTick = Long.MIN_VALUE;
   @Nullable
   private Entity target;

   CloverMeleeApproach(int targetId, boolean sword, int strike, float heading) {
      this(targetId, sword, strike, heading, Long.MAX_VALUE, 1.0);
   }

   CloverMeleeApproach(int targetId, boolean sword, int strike, float heading, long pressTick, double rate) {
      this.rate = rate;
      this.gap = sword ? MeleeFooting.swordGap(strike) : MeleeFooting.fistGap(strike);
      this.strike = strike;
      this.targetId = targetId;
      this.sword = sword;
      this.heading = heading;
      this.pressTick = pressTick;
   }

   Vec3 step(Player player, Vec3 delta, double sourceFrame) {
      if (this.targetId < 0) {
         return delta;
      } else {
         double from = this.previousFrame;
         this.previousFrame = sourceFrame;
         long now = player.level().getGameTime();
         if (this.checked != now) {
            this.checked = now;
            this.target = CloverMeleeTarget.continueTarget(player, this.targetId, this.sword);
         }

         if (this.target == null) {
            return delta;
         } else {
            AABB feet = player.getBoundingBox();
            AABB foe = this.target.getBoundingBox();
            double clearance = this.gap * player.getScale();
            if (from == 0.0) {
               this.openingRetreat = MeleeFooting.backstep(feet, foe, clearance, 0.9 * player.getScale(), this.heading).length();
               double engageGap = (this.strike == 4 ? 2.0 : 1.65) * player.getScale();
               this.closingAllowed = !this.sword && this.target instanceof LivingEntity && MeleeFooting.horizontalGap(feet, foe) <= engageGap;
               this.pressX = feet.getCenter().x;
               this.pressZ = feet.getCenter().z;
               this.foePressX = foe.getCenter().x;
               this.foePressZ = foe.getCenter().z;
               this.pressDist = Math.hypot(this.foePressX - this.pressX, this.foePressZ - this.pressZ);
            }

            Vec3 step = this.sword
               ? MeleeFooting.swordTravel(feet, foe, delta, this.strike, player.getScale())
               : MeleeFooting.stopAtContact(feet, foe, delta, clearance);
            if (this.sword && this.strike == 0) {
               step = step.add(this.chase(player, feet.move(step), foe, delta, sourceFrame, sourceFrame - from));
            }

            if (this.openingRetreat > 0.0) {
               double progress = MeleeFooting.windupWeight(sourceFrame);
               double budget = this.openingRetreat * (progress - MeleeFooting.windupWeight(from));
               if (progress == 1.0) {
                  this.openingRetreat = 0.0;
               }

               return budget <= 0.0 ? step : step.add(MeleeFooting.backstep(feet.move(step), foe, clearance, budget, this.heading));
            } else {
               if (this.closingAllowed) {
                  double contact = MeleeComboChain.contactFrame(this.strike);
                  if (sourceFrame <= contact) {
                     double cap = (this.strike == 4 ? 1.45 : 1.15) * player.getScale();
                     double remainingCap = Math.max(0.0, cap - this.closingSpent);
                     if (remainingCap > 0.0) {
                        AABB afterStep = feet.move(step);
                        double needed = MeleeFooting.advanceToRange(afterStep, foe, clearance, remainingCap).length();
                        if (needed > 0.0) {
                           double u0 = MeleeFooting.advanceWeight(from, contact);
                           double u1 = MeleeFooting.advanceWeight(sourceFrame, contact);
                           double slice = needed * Math.min(1.0, (u1 - u0) / Math.max(1.0E-6, 1.0 - u0));
                           Vec3 lunge = MeleeFooting.advanceToRange(afterStep, foe, clearance, Math.min(remainingCap, slice));
                           this.closingSpent = this.closingSpent + lunge.length();
                           step = step.add(lunge);
                        }
                     }
                  }
               }

               return step;
            }
         }
      }
   }

   private Vec3 chase(Player player, AABB after, AABB foe, Vec3 authored, double sourceFrame, double frames) {
      if (this.pressDist != 0.0 && !DodgeLog.since(this.target, this.pressTick - 1L)) {
         double dx = foe.getCenter().x - after.getCenter().x;
         double dz = foe.getCenter().z - after.getCenter().z;
         double opened = Math.hypot(foe.getCenter().x - this.pressX, foe.getCenter().z - this.pressZ) - this.pressDist;
         double contact = ComboOneChain.contactFrame(0) - ComboOneChain.startFrame(0);
         if (this.paceTick != this.checked) {
            this.pace = opened - this.lastOpened;
            this.lastOpened = opened;
            this.paceTick = this.checked;
         }

         double fled = SwordContactRules.chaseFled(
            opened, Math.hypot(foe.getCenter().x - this.foePressX, foe.getCenter().z - this.foePressZ), this.pace, (contact - sourceFrame) / (3.0 * this.rate)
         );
         double extra = SwordContactRules.chase(
            this.strike,
            sourceFrame,
            contact,
            authored.horizontalDistance(),
            fled,
            MeleeFooting.horizontalGap(after, foe),
            this.gap,
            this.chaseSpent,
            player.getScale(),
            frames / (3.0 * this.rate)
         );
         double d = Math.hypot(dx, dz);
         if (!(extra <= 0.0) && !(d < 1.0E-6)) {
            this.chaseSpent += extra;
            return new Vec3(dx / d * extra, 0.0, dz / d * extra);
         } else {
            return Vec3.ZERO;
         }
      } else {
         return Vec3.ZERO;
      }
   }

   private static Vec3 limit(Player player, @Nullable Entity target, Vec3 delta, double gap) {
      return target == null ? delta : MeleeFooting.limit(player.getBoundingBox(), target.getBoundingBox(), delta, gap * player.getScale());
   }

   public static Vec3 recovery(Player player, Vec3 delta) {
      if (delta.horizontalDistanceSqr() == 0.0) {
         return delta;
      } else {
         long now = player.level().getGameTime();
         MeleeComboChain.State fist = CloverMeleeCombo.state(player);
         if (!fist.released() || !fist.active(now) || fist.queued() && now * 3L >= fist.handoffFrame()) {
            CloverUnrealSword.Start stroke = CloverUnrealSword.start(player);
            if (stroke.released()
               && stroke.strike() >= 0
               && now < stroke.strikeTick() + stroke.durationTicks()
               && (!stroke.queued() || now < stroke.handoffTick())) {
               int targetId = CloverMeleeFocus.activeContactTarget(player, true, stroke.strikeTick(), stroke.targetId());
               return limit(player, CloverMeleeTarget.continueTarget(player, targetId, true), delta, MeleeFooting.swordGap(stroke.strike()));
            } else {
               return delta;
            }
         } else {
            int targetId = CloverMeleeFocus.activeContactTarget(player, false, fist.startFrame(), fist.targetId());
            return limit(player, CloverMeleeTarget.continueTarget(player, targetId, false), delta, MeleeFooting.fistGap(fist.step()));
         }
      }
   }
}
