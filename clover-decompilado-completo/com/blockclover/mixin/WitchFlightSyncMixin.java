package com.blockclover.mixin;

import com.blockclover.npc.CloverPerson;
import com.blockclover.worldevent.WitchFlightSyncRules;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({ServerEntity.class})
abstract class WitchFlightSyncMixin {
   @Shadow
   @Final
   private Entity entity;
   @Shadow
   private byte lastSentYHeadRot;
   @Shadow
   private Vec3 lastSentMovement;

   @Unique
   private boolean blockclover$isMountedWitch() {
      return this.entity instanceof CloverPerson person && WitchFlightSyncRules.suppressHeadAndMotion(person.witchMounted());
   }

   @ModifyExpressionValue(
      method = {"sendChanges"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getYHeadRot()F"
      )},
      require = 1
   )
   private float blockclover$suppressMountedWitchHeadRot(float headRot) {
      return WitchFlightSyncRules.headRotForSync(this.blockclover$isMountedWitch(), headRot, this.lastSentYHeadRot);
   }

   @ModifyExpressionValue(
      method = {"sendChanges"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;"
      )},
      require = 1
   )
   private Vec3 blockclover$suppressMountedWitchDeltaMotion(Vec3 movement) {
      return WitchFlightSyncRules.movementForSync(this.blockclover$isMountedWitch(), movement, this.lastSentMovement);
   }

   @ModifyExpressionValue(
      method = {"sendChanges"},
      at = {@At(
         value = "FIELD",
         target = "Lnet/minecraft/world/entity/Entity;hurtMarked:Z",
         opcode = 180
      )},
      require = 1
   )
   private boolean blockclover$suppressMountedWitchHurtMotion(boolean hurtMarked) {
      if (hurtMarked && !WitchFlightSyncRules.shouldSendHurtMotion(this.blockclover$isMountedWitch(), true)) {
         this.entity.hurtMarked = false;
         return false;
      } else {
         return hurtMarked;
      }
   }
}
