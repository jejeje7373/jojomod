package com.blockclover.mixin;

import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterClaim;
import com.blockclover.encounter.FightClaim;
import com.blockclover.encounter.FightVisibility;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
   value = {AttachmentHolder.class},
   remap = false
)
abstract class FightAttachmentLookupMixin implements FightVisibility.ClaimField, Combat.FighterLookup {
   @Unique
   @Nullable
   private FightVisibility.Claim blockclover$effectiveClaim;
   @Unique
   @Nullable
   private FighterClaim blockclover$fighterClaim;
   @Unique
   private int blockclover$claimKind;
   @Unique
   private long blockclover$rosterMask;

   @Override
   public FighterClaim blockclover$fighter(LivingEntity entity) {
      if (this.blockclover$fighterClaim == null) {
         this.blockclover$fighterClaim = Combat.readFighter(entity);
      }

      return this.blockclover$fighterClaim;
   }

   @Override
   public FightVisibility.Claim blockclover$claim(Entity entity) {
      FightVisibility.Claim claim = this.blockclover$effectiveClaim;
      if (claim == null) {
         claim = FightVisibility.readClaim(entity);
         this.blockclover$claimKind = claim.kind();
         this.blockclover$rosterMask = claim.rosterMask();
         this.blockclover$effectiveClaim = claim;
      }

      return claim;
   }

   @Override
   public int blockclover$claimKind(Entity entity) {
      if (this.blockclover$effectiveClaim == null) {
         this.blockclover$claim(entity);
      }

      return this.blockclover$claimKind;
   }

   @Override
   public long blockclover$rosterMask(Entity entity) {
      if (this.blockclover$effectiveClaim == null) {
         this.blockclover$claim(entity);
      }

      return this.blockclover$rosterMask;
   }

   @Override
   public void blockclover$invalidateClaim() {
      this.blockclover$effectiveClaim = null;
      this.blockclover$fighterClaim = null;
   }

   @ModifyArg(
      method = {"getData", "setData"},
      at = @At(
         value = "INVOKE",
         target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"
      ),
      index = 1
   )
   private Object blockclover$insertClaim(Object value) {
      if (value instanceof FighterClaim) {
         this.blockclover$invalidateClaim();
      } else if (value instanceof FightClaim) {
         this.blockclover$effectiveClaim = null;
      }

      return value;
   }

   @ModifyExpressionValue(
      method = {"removeData"},
      at = {@At(
         value = "INVOKE",
         target = "Ljava/util/Map;remove(Ljava/lang/Object;)Ljava/lang/Object;"
      )}
   )
   private Object blockclover$removeClaim(Object value) {
      if (value instanceof FighterClaim) {
         this.blockclover$invalidateClaim();
      } else if (value instanceof FightClaim) {
         this.blockclover$effectiveClaim = null;
      }

      return value;
   }

   @Inject(
      method = {"deserializeAttachments"},
      at = {@At("RETURN")}
   )
   private void blockclover$restoredLookup(CallbackInfo ci) {
      this.blockclover$invalidateClaim();
   }
}
