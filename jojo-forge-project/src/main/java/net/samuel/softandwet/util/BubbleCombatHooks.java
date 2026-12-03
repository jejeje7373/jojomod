package net.samuel.softandwet.util;

import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.common.util.IJCraftComboTracker;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;

public final class BubbleCombatHooks {
   private BubbleCombatHooks() {
   }

   public static boolean protectCollect(LivingEntity target, DamageSource source, float damage) {
      return target != null && SoftAndWetBubbleEntity.absorbCapturedDamage(JUtils.getUserIfStand(target), source, damage);
   }

   public static float damageScaling(IJCraftComboTracker tracker, DamageSource source) {
      return source.is(BubbleDamageSources.WEAPONIZED) ? 1.0F : tracker.jcraft$getDamageScaling();
   }

   public static float armorDamage(float damage, float armor, float toughness, DamageSource source) {
      return !source.is(BubbleDamageSources.WEAPONIZED) && !source.is(BubbleDamageSources.BUBBLE)
         ? JUtils.getDamageThroughArmor(damage, armor, toughness)
         : damage;
   }

   public static void applyCappedDamage(float damage, DamageSource source, LivingEntity target) {
      if (source.getDirectEntity() instanceof SoftAndWetBubbleEntity bubble) {
         damage = bubble.limitBarricadeDamage(target, damage);
      }

      Attacks.applyAbsorptionAndStats(damage, source, target);
   }
}
