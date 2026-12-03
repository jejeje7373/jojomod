package com.jojo.mod.vampire.skill;

import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

public interface VampireSkill {
   VampireSkillSlot slot();

   default int cooldownTicks() {
      return 0;
   }

   default boolean cooldownStartsWhenSkillEnds() {
      return false;
   }

   default int activeTicks() {
      return 0;
   }

   default int inputLockTicks() {
      return 0;
   }

   default boolean canStart(VampireSkillContext context) {
      return true;
   }

   default boolean blocksInputWhileActive(VampireSkillContext context) {
      return true;
   }

   default boolean onOwnerAttack(VampireSkillContext context, LivingAttackEvent event) {
      return false;
   }

   default boolean onOwnerHurt(VampireSkillContext context, LivingHurtEvent event) {
      return false;
   }

   void start(VampireSkillContext var1);

   default void tick(VampireSkillContext context, int elapsedTicks) {
   }

   default boolean isFinished(VampireSkillContext context, int elapsedTicks) {
      return this.activeTicks() <= 0 || elapsedTicks >= this.activeTicks();
   }

   default void stop(VampireSkillContext context, VampireSkill.StopReason reason) {
   }

   public static enum StopReason {
      FINISHED,
      INTERRUPTED,
      CLEARED;
   }
}
