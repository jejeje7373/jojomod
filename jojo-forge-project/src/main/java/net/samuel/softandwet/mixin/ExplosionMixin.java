package net.samuel.softandwet.mixin;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({Explosion.class})
public abstract class ExplosionMixin {
   @Redirect(
      method = {"explode"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"
      )
   )
   private boolean saw$applyBubbleExplosionDamage(Entity target, DamageSource source, float damage) {
      if (((Explosion)(Object)this).getDirectSourceEntity() instanceof SoftAndWetBubbleEntity bubble
         && (bubble.isUltimateWeaponized() || bubble.getMode() == SoftAndWetBubbleEntity.Mode.TRAP)) {
         return bubble.damageExplosionTarget(target);
      }

      return target.hurt(source, damage);
   }
}
