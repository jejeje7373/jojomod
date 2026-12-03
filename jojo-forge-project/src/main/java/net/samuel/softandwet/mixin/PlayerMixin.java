package net.samuel.softandwet.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;
import net.samuel.softandwet.util.PlunderPlayerData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Player.class})
public abstract class PlayerMixin implements PlunderPlayerData {
   @Unique
   private int saw$bubbleKind;
   @Unique
   private boolean saw$useWithoutStand;
   @Unique
   private boolean saw$selectionSynced;

   @Override
   public int saw$getBubbleKind() {
      return this.saw$bubbleKind;
   }

   @Override
   public void saw$setBubbleKind(int kind) {
      this.saw$bubbleKind = kind;
   }

   @Override
   public boolean saw$useWithoutStand() {
      return this.saw$useWithoutStand;
   }

   @Override
   public void saw$setUseWithoutStand(boolean enabled) {
      this.saw$useWithoutStand = enabled;
   }

   @Override
   public boolean saw$selectionSynced() {
      return this.saw$selectionSynced;
   }

   @Override
   public void saw$setSelectionSynced(boolean synced) {
      this.saw$selectionSynced = synced;
   }

   @Inject(
      method = {"addAdditionalSaveData"},
      at = {@At("TAIL")}
   )
   private void saw$saveSelection(CompoundTag tag, CallbackInfo ci) {
      tag.putInt("jcraft_saw:plunder_kind", this.saw$bubbleKind);
   }

   @Inject(
      method = {"readAdditionalSaveData"},
      at = {@At("TAIL")}
   )
   private void saw$loadSelection(CompoundTag tag, CallbackInfo ci) {
      this.saw$bubbleKind = tag.getInt("jcraft_saw:plunder_kind");
      this.saw$selectionSynced = false;
   }

   @Inject(
      method = {"attack"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void saw$preventCapturedAttack(Entity target, CallbackInfo ci) {
      if (SoftAndWetBubbleEntity.isCollectCaptured((Player)(Object)this)) {
         ci.cancel();
      }
   }
}
