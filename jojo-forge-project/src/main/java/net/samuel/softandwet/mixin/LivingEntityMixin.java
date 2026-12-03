package net.samuel.softandwet.mixin;

import java.util.UUID;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;
import net.samuel.softandwet.registry.SoftAndWetRegistries;
import net.samuel.softandwet.util.FrictionlessSource;
import net.samuel.softandwet.util.PlunderTargets;
import net.samuel.softandwet.util.SpinSoftAndWetSwapHandler;
import net.samuel.softandwet.util.StandEvolutionRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({LivingEntity.class})
public abstract class LivingEntityMixin implements FrictionlessSource {
   @Unique
   private UUID saw$frictionSource;
   @Unique
   private double saw$previousSpeed;
   @Unique
   private Vec3 saw$previousMotion = Vec3.ZERO;
   @Unique
   private boolean saw$evolveAfterEating;

   @Override
   public UUID saw$getFrictionSource() {
      return this.saw$frictionSource;
   }

   @Override
   public void saw$setFrictionSource(UUID source) {
      this.saw$frictionSource = source;
   }

   @Inject(
      method = {"addAdditionalSaveData"},
      at = {@At("TAIL")}
   )
   private void saw$saveFrictionSource(CompoundTag tag, CallbackInfo ci) {
      if (this.saw$frictionSource != null) {
         tag.putUUID("jcraft_saw:friction_source", this.saw$frictionSource);
      }
   }

   @Inject(
      method = {"readAdditionalSaveData"},
      at = {@At("TAIL")}
   )
   private void saw$loadFrictionSource(CompoundTag tag, CallbackInfo ci) {
      this.saw$frictionSource = tag.hasUUID("jcraft_saw:friction_source") ? tag.getUUID("jcraft_saw:friction_source") : null;
   }

   @Inject(
      method = {"completeUsingItem"},
      at = {@At("HEAD")}
   )
   private void saw$checkLocacaca(CallbackInfo ci) {
      LivingEntity entity = (LivingEntity)(Object)this;
      this.saw$evolveAfterEating = false;
      if (entity instanceof ServerPlayer player && !player.getUseItem().isEmpty()) {
         StandType type = JComponentPlatformUtils.getStandComponent(player).getType();
         this.saw$evolveAfterEating = type != null
            && StandEvolutionRules.fruitEvolves(BuiltInRegistries.ITEM.getKey(player.getUseItem().getItem()).toString(), type.getId().toString());
      }
   }

   @Inject(
      method = {"completeUsingItem"},
      at = {@At("TAIL")}
   )
   private void saw$evolveAfterLocacaca(CallbackInfo ci) {
      if (this.saw$evolveAfterEating && (Object)this instanceof ServerPlayer player) {
         this.saw$evolveAfterEating = false;
         SpinSoftAndWetSwapHandler.evolveFromFruit(player);
      }
   }

   @Inject(
      method = {"travel"},
      at = {@At("HEAD")}
   )
   private void saw$rememberMomentum(Vec3 input, CallbackInfo ci) {
      this.saw$previousMotion = ((LivingEntity)(Object)this).getDeltaMovement();
      this.saw$previousSpeed = this.saw$previousMotion.horizontalDistance();
   }

   @Inject(
      method = {"travel"},
      at = {@At("TAIL")}
   )
   private void saw$limitGlideSpeed(Vec3 input, CallbackInfo ci) {
      LivingEntity entity = (LivingEntity)(Object)this;
      MobEffectInstance effect = entity.getEffect((MobEffect)SoftAndWetRegistries.FRICTIONLESS.get());
      if (effect != null && !entity.isInWater() && !entity.isInLava() && !SoftAndWetBubbleEntity.isCollectCaptured(entity)) {
         Vec3 motion = entity.getDeltaMovement();
         double speed = motion.horizontalDistance();
         double limit = effect.getAmplifier() == 1 ? 0.7124999999999999 : (PlunderTargets.isMount(entity) ? 0.96 : 0.6);
         double desired = Math.min(limit, entity.horizontalCollision ? speed : Math.max(speed, this.saw$previousSpeed));
         if (speed > 1.0E-5 && desired != speed) {
            double factor = desired / speed;
            entity.setDeltaMovement(motion.x * factor, motion.y, motion.z * factor);
         } else if (speed <= 1.0E-5 && desired > 1.0E-5) {
            double factor = desired / this.saw$previousSpeed;
            entity.setDeltaMovement(this.saw$previousMotion.x * factor, motion.y, this.saw$previousMotion.z * factor);
         }
      }
   }

   @Inject(
      method = {"causeFallDamage"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void saw$safeLanding(float distance, float multiplier, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
      LivingEntity entity = (LivingEntity)(Object)this;
      if (entity.hasEffect((MobEffect)SoftAndWetRegistries.SAFE_LANDING.get())) {
         entity.fallDistance = 0.0F;
         cir.setReturnValue(false);
      }
   }

   @Inject(
      method = {"hurt"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void saw$damageCollectBubble(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
      if (SoftAndWetBubbleEntity.absorbCapturedDamage((LivingEntity)(Object)this, source, amount)) {
         cir.setReturnValue(false);
      }
   }
}
