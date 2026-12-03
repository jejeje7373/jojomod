package net.arna.jcraft.api;

import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public record AttackData(
   Vec3 kbVec,
   int stunTicks,
   int stunLevel,
   boolean overrideStun,
   float damage,
   boolean lift,
   int blockStun,
   DamageSource source,
   Entity attacker,
   CommonHitPropertyComponent.HitAnimation hitAnimation,
   MoveUsage moveUsage,
   boolean canBackstab,
   boolean unblockable,
   boolean cancelMoves
) {
   public AttackData() {
      this(Vec3.ZERO, 0, 1, false, 0.0F, false, 0, null, null, CommonHitPropertyComponent.HitAnimation.MID, null, false, false);
   }

   public AttackData(
      Vec3 kbVec,
      int stunTicks,
      int stunLevel,
      boolean overrideStun,
      float damage,
      boolean lift,
      int blockStun,
      DamageSource source,
      Entity attacker,
      CommonHitPropertyComponent.HitAnimation hitAnimation,
      MoveUsage moveUsage,
      boolean canBackstab,
      boolean unblockable
   ) {
      this(kbVec, stunTicks, stunLevel, overrideStun, damage, lift, blockStun, source, attacker, hitAnimation, moveUsage, canBackstab, unblockable, true);
   }

   public AttackData withKbVec(Vec3 kbVec) {
      return this.kbVec == kbVec
         ? this
         : new AttackData(
            kbVec,
            this.stunTicks,
            this.stunLevel,
            this.overrideStun,
            this.damage,
            this.lift,
            this.blockStun,
            this.source,
            this.attacker,
            this.hitAnimation,
            this.moveUsage,
            this.canBackstab,
            this.unblockable,
            this.cancelMoves
         );
   }

   public AttackData withStunTicks(int stunTicks) {
      return this.stunTicks == stunTicks
         ? this
         : new AttackData(
            this.kbVec,
            stunTicks,
            this.stunLevel,
            this.overrideStun,
            this.damage,
            this.lift,
            this.blockStun,
            this.source,
            this.attacker,
            this.hitAnimation,
            this.moveUsage,
            this.canBackstab,
            this.unblockable,
            this.cancelMoves
         );
   }

   public AttackData withStunLevel(int stunLevel) {
      return this.stunLevel == stunLevel
         ? this
         : new AttackData(
            this.kbVec,
            this.stunTicks,
            stunLevel,
            this.overrideStun,
            this.damage,
            this.lift,
            this.blockStun,
            this.source,
            this.attacker,
            this.hitAnimation,
            this.moveUsage,
            this.canBackstab,
            this.unblockable,
            this.cancelMoves
         );
   }

   public AttackData withOverrideStun(boolean overrideStun) {
      return this.overrideStun == overrideStun
         ? this
         : new AttackData(
            this.kbVec,
            this.stunTicks,
            this.stunLevel,
            overrideStun,
            this.damage,
            this.lift,
            this.blockStun,
            this.source,
            this.attacker,
            this.hitAnimation,
            this.moveUsage,
            this.canBackstab,
            this.unblockable,
            this.cancelMoves
         );
   }

   public AttackData withDamage(float damage) {
      return this.damage == damage
         ? this
         : new AttackData(
            this.kbVec,
            this.stunTicks,
            this.stunLevel,
            this.overrideStun,
            damage,
            this.lift,
            this.blockStun,
            this.source,
            this.attacker,
            this.hitAnimation,
            this.moveUsage,
            this.canBackstab,
            this.unblockable,
            this.cancelMoves
         );
   }

   public AttackData withLift(boolean lift) {
      return this.lift == lift
         ? this
         : new AttackData(
            this.kbVec,
            this.stunTicks,
            this.stunLevel,
            this.overrideStun,
            this.damage,
            lift,
            this.blockStun,
            this.source,
            this.attacker,
            this.hitAnimation,
            this.moveUsage,
            this.canBackstab,
            this.unblockable,
            this.cancelMoves
         );
   }

   public AttackData withBlockStun(int blockStun) {
      return this.blockStun == blockStun
         ? this
         : new AttackData(
            this.kbVec,
            this.stunTicks,
            this.stunLevel,
            this.overrideStun,
            this.damage,
            this.lift,
            blockStun,
            this.source,
            this.attacker,
            this.hitAnimation,
            this.moveUsage,
            this.canBackstab,
            this.unblockable,
            this.cancelMoves
         );
   }

   public AttackData withSource(DamageSource source) {
      return this.source == source
         ? this
         : new AttackData(
            this.kbVec,
            this.stunTicks,
            this.stunLevel,
            this.overrideStun,
            this.damage,
            this.lift,
            this.blockStun,
            source,
            this.attacker,
            this.hitAnimation,
            this.moveUsage,
            this.canBackstab,
            this.unblockable,
            this.cancelMoves
         );
   }

   public AttackData withAttacker(Entity attacker) {
      return this.attacker == attacker
         ? this
         : new AttackData(
            this.kbVec,
            this.stunTicks,
            this.stunLevel,
            this.overrideStun,
            this.damage,
            this.lift,
            this.blockStun,
            this.source,
            attacker,
            this.hitAnimation,
            this.moveUsage,
            this.canBackstab,
            this.unblockable,
            this.cancelMoves
         );
   }

   public AttackData withHitAnimation(CommonHitPropertyComponent.HitAnimation hitAnimation) {
      return this.hitAnimation == hitAnimation
         ? this
         : new AttackData(
            this.kbVec,
            this.stunTicks,
            this.stunLevel,
            this.overrideStun,
            this.damage,
            this.lift,
            this.blockStun,
            this.source,
            this.attacker,
            hitAnimation,
            this.moveUsage,
            this.canBackstab,
            this.unblockable,
            this.cancelMoves
         );
   }

   public AttackData withMoveUsage(MoveUsage moveUsage) {
      return this.moveUsage == moveUsage
         ? this
         : new AttackData(
            this.kbVec,
            this.stunTicks,
            this.stunLevel,
            this.overrideStun,
            this.damage,
            this.lift,
            this.blockStun,
            this.source,
            this.attacker,
            this.hitAnimation,
            moveUsage,
            this.canBackstab,
            this.unblockable,
            this.cancelMoves
         );
   }

   public AttackData withCanBackstab(boolean canBackstab) {
      return this.canBackstab == canBackstab
         ? this
         : new AttackData(
            this.kbVec,
            this.stunTicks,
            this.stunLevel,
            this.overrideStun,
            this.damage,
            this.lift,
            this.blockStun,
            this.source,
            this.attacker,
            this.hitAnimation,
            this.moveUsage,
            canBackstab,
            this.unblockable,
            this.cancelMoves
         );
   }

   public AttackData withUnblockable(boolean unblockable) {
      return this.unblockable == unblockable
         ? this
         : new AttackData(
            this.kbVec,
            this.stunTicks,
            this.stunLevel,
            this.overrideStun,
            this.damage,
            this.lift,
            this.blockStun,
            this.source,
            this.attacker,
            this.hitAnimation,
            this.moveUsage,
            this.canBackstab,
            unblockable,
            this.cancelMoves
         );
   }

   public AttackData withCancelMoves(boolean cancelMoves) {
      return this.cancelMoves == cancelMoves
         ? this
         : new AttackData(
            this.kbVec,
            this.stunTicks,
            this.stunLevel,
            this.overrideStun,
            this.damage,
            this.lift,
            this.blockStun,
            this.source,
            this.attacker,
            this.hitAnimation,
            this.moveUsage,
            this.canBackstab,
            this.unblockable,
            cancelMoves
         );
   }
}
