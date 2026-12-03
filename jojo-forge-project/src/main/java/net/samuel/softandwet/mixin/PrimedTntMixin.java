package net.samuel.softandwet.mixin;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.phys.Vec3;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;
import net.samuel.softandwet.util.FrictionlessSource;
import net.samuel.softandwet.util.PlunderedTnt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({PrimedTnt.class})
public abstract class PrimedTntMixin implements PlunderedTnt, FrictionlessSource {
   @Unique
   private UUID saw$frictionSource;
   @Unique
   private int saw$frictionTicks;
   @Unique
   private Vec3 saw$previousMotion = Vec3.ZERO;

   @Override
   public UUID saw$getFrictionSource() {
      return this.saw$frictionSource;
   }

   @Override
   public void saw$setFrictionSource(UUID source) {
      this.saw$frictionSource = source;
   }

   @Override
   public void saw$removeFriction(int ticks) {
      this.saw$frictionTicks = ticks;
   }

   @Inject(
      method = {"tick"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void saw$pauseCapturedTnt(CallbackInfo ci) {
      PrimedTnt tnt = (PrimedTnt)(Object)this;
      if (SoftAndWetBubbleEntity.isCollectCaptured(tnt)) {
         tnt.setDeltaMovement(Vec3.ZERO);
         ci.cancel();
      } else {
         this.saw$previousMotion = tnt.getDeltaMovement();
      }
   }

   @Inject(
      method = {"tick"},
      at = {@At("TAIL")}
   )
   private void saw$slideTnt(CallbackInfo ci) {
      if (this.saw$frictionTicks > 0) {
         this.saw$frictionTicks--;
         PrimedTnt tnt = (PrimedTnt)(Object)this;
         Vec3 motion = tnt.getDeltaMovement();
         double speed = motion.horizontalDistance();
         double desired = Math.min(0.6, tnt.horizontalCollision ? speed : Math.max(speed, this.saw$previousMotion.horizontalDistance()));
         Vec3 direction = speed > 1.0E-5 ? motion : this.saw$previousMotion;
         double length = direction.horizontalDistance();
         if (length > 1.0E-5) {
            tnt.setDeltaMovement(direction.x / length * desired, motion.y, direction.z / length * desired);
            tnt.hurtMarked = true;
         }
      }
   }

   @Inject(
      method = {"addAdditionalSaveData"},
      at = {@At("TAIL")}
   )
   private void saw$saveFriction(CompoundTag tag, CallbackInfo ci) {
      tag.putInt("SawFrictionTicks", this.saw$frictionTicks);
      if (this.saw$frictionSource != null) {
         tag.putUUID("jcraft_saw:friction_source", this.saw$frictionSource);
      }
   }

   @Inject(
      method = {"readAdditionalSaveData"},
      at = {@At("TAIL")}
   )
   private void saw$loadFriction(CompoundTag tag, CallbackInfo ci) {
      this.saw$frictionTicks = Math.max(0, tag.getInt("SawFrictionTicks"));
      this.saw$frictionSource = tag.hasUUID("jcraft_saw:friction_source") ? tag.getUUID("jcraft_saw:friction_source") : null;
   }
}
