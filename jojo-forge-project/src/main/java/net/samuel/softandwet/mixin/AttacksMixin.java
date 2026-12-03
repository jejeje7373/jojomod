package net.samuel.softandwet.mixin;

import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.MoveUsage;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.common.util.IJCraftComboTracker;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.samuel.softandwet.util.BubbleCombatHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
   value = {Attacks.class},
   remap = false
)
public interface AttacksMixin {
   @Inject(
      method = {"baseDamageLogic"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private static void saw$protectCollectOccupant(
      LivingEntity victim,
      Vec3 knockback,
      int stun,
      int stunLevel,
      boolean overrideStun,
      float damage,
      boolean lift,
      int blockStun,
      DamageSource source,
      Entity attacker,
      CommonHitPropertyComponent.HitAnimation animation,
      MoveUsage usage,
      boolean backstab,
      boolean unblockable,
      boolean cancelAttack,
      CallbackInfo ci
   ) {
      if (BubbleCombatHooks.protectCollect(victim, source, damage)) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"applyAbsorptionAndStats"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private static void saw$protectDirectDamage(float damage, DamageSource source, LivingEntity target, CallbackInfo ci) {
      if (BubbleCombatHooks.protectCollect(target, source, damage)) {
         ci.cancel();
      }
   }

   @Redirect(
      method = {"damage"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/arna/jcraft/common/util/IJCraftComboTracker;jcraft$getDamageScaling()F"
      )
   )
   private static float saw$constantWeaponizedDamage(IJCraftComboTracker tracker, Entity attacker, float damage, DamageSource source, LivingEntity target) {
      return BubbleCombatHooks.damageScaling(tracker, source);
   }

   @Redirect(
      method = {"damage"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/arna/jcraft/common/util/JUtils;getDamageThroughArmor(FFF)F"
      )
   )
   private static float saw$weaponizedIgnoresArmor(
      float damage, float armor, float toughness, Entity attacker, float originalDamage, DamageSource source, LivingEntity target
   ) {
      return BubbleCombatHooks.armorDamage(damage, armor, toughness, source);
   }

   @Redirect(
      method = {"damage"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/arna/jcraft/api/Attacks;applyAbsorptionAndStats"
      )
   )
   private static void saw$capBarricadeDamage(float damage, DamageSource source, LivingEntity target) {
      BubbleCombatHooks.applyCappedDamage(damage, source, target);
   }
}
