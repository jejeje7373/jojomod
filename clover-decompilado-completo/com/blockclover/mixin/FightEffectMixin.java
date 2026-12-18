package com.blockclover.mixin;

import com.blockclover.encounter.FightGroups;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({LivingEntity.class})
abstract class FightEffectMixin {
   @Inject(
      method = {"addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$separateEffects(MobEffectInstance effect, @Nullable Entity source, CallbackInfoReturnable<Boolean> ci) {
      if (source != null && !FightGroups.canInteract(source, (LivingEntity)this)) {
         ci.setReturnValue(false);
      }
   }
}
