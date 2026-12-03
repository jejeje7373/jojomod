package net.arna.jcraft.client.renderer.item;

import java.util.UUID;
import mod.azure.azurelib.animation.controller.AzAnimationController;
import mod.azure.azurelib.animation.controller.AzAnimationControllerContainer;
import mod.azure.azurelib.animation.dispatch.AzDispatchSide;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.impl.AzItemAnimator;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import mod.azure.azurelib.animation.primitive.AzBakedAnimation;
import mod.azure.azurelib.animation.primitive.AzQueuedAnimation;
import net.arna.jcraft.JCraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public class PeacemakerAnimator extends AzItemAnimator {
   private static final ResourceLocation ANIMATION = JCraft.id("animations/peacemaker.animation.json");
   private AzAnimationController<ItemStack> baseController;
   private AzAnimationController<ItemStack> fireController;
   private UUID lastStackId;
   private long lastSequence;
   private boolean sequenceInitialized;

   public void registerControllers(AzAnimationControllerContainer<ItemStack> container) {
      this.baseController = AzAnimationController.builder(this, "base_controller").build();
      container.add(this.baseController, new AzAnimationController[0]);
      this.fireController = AzAnimationController.builder(this, "fire_controller").build();
      container.add(this.fireController, new AzAnimationController[0]);
   }

   public ResourceLocation getAnimationLocation(ItemStack stack) {
      return ANIMATION;
   }

   public void setCustomAnimations(ItemStack stack, float partialTicks) {
      if (this.baseController != null) {
         CompoundTag data = stack.getTag();
         if (data != null) {
            UUID stackId = stackId(data);
            long sequence = data.getLong("AnimationSequence");
            if (this.sequenceInitialized && (stackId == null || stackId.equals(this.lastStackId))) {
               if (sequence != this.lastSequence) {
                  this.lastSequence = sequence;
                  String animation = data.getString("Animation");
                  if (!animation.isEmpty()) {
                     this.dispatch(AzCommand.create("base_controller", animation, AzPlayBehaviors.HOLD_ON_LAST_FRAME));
                  }
               }
            } else {
               this.sequenceInitialized = true;
               this.lastStackId = stackId;
               this.lastSequence = sequence;
            }
         }
      }
   }

   private void dispatch(AzCommand command) {
      command.actions().forEach(action -> action.handle(AzDispatchSide.CLIENT, this));
   }

   public boolean isFireEffectVisible() {
      AzQueuedAnimation queuedAnim = this.fireController.currentAnimation();
      if (queuedAnim == null) {
         return false;
      } else {
         AzBakedAnimation anim = queuedAnim.animation();
         return !this.fireController.stateMachine().isPlaying() ? false : "fire".equals(anim.name());
      }
   }

   private static UUID stackId(CompoundTag data) {
      return data.hasUUID("az_id") ? data.getUUID("az_id") : null;
   }
}
