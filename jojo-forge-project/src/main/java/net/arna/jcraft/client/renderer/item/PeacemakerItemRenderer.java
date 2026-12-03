package net.arna.jcraft.client.renderer.item;

import java.util.Set;
import java.util.UUID;
import mod.azure.azurelib.model.AzBakedModel;
import mod.azure.azurelib.model.AzBone;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import mod.azure.azurelib.render.item.AzItemRenderer;
import mod.azure.azurelib.render.item.AzItemRendererConfig;
import mod.azure.azurelib.render.item.AzItemRendererPipeline;
import mod.azure.azurelib.render.item.AzItemRendererPipelineContext;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.tracer.MuzzleTracker;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

public class PeacemakerItemRenderer extends AzItemRenderer {
   private static final ResourceLocation MODEL = JCraft.id("geo/peacemaker.geo.json");
   private static final ResourceLocation TEXTURE = JCraft.id("textures/item/peacemaker/peacemaker.png");
   private static final ResourceLocation EFFECTS_TEXTURE = JCraft.id("textures/item/peacemaker/effects.png");
   private static final RenderType EFFECTS_RENDER_TYPE = RenderType.entityTranslucentEmissive(EFFECTS_TEXTURE);
   private static final Set<String> EFFECT_BONES = Set.of("fire", "pressure");

   public PeacemakerItemRenderer() {
      super(
         AzItemRendererConfig.builder(MODEL, TEXTURE)
            .useNewOffset(true)
            .setAnimatorProvider(PeacemakerAnimator::new)
            .enableAnimationOnlyInContexts(
               ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
               new ItemDisplayContext[]{
                  ItemDisplayContext.FIRST_PERSON_LEFT_HAND, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, ItemDisplayContext.THIRD_PERSON_LEFT_HAND
               }
            )
            .setBoneTextureOverrideProvider(PeacemakerItemRenderer::effectTexture)
            .setBoneRenderTypeOverrideProvider(PeacemakerItemRenderer::effectRenderType)
            .build()
      );
   }

   protected AzItemRendererPipeline createPipeline(AzItemRendererConfig config) {
      return new AzItemRendererPipeline(config, this) {
         public void preRender(AzRendererPipelineContext<UUID, ItemStack> context, boolean isReRender) {
            super.preRender(context, isReRender);
            PeacemakerItemRenderer.this.hideMuzzleFlashWhenNotFiring(context);
         }

         public void postRender(AzRendererPipelineContext<UUID, ItemStack> context, boolean isReRender) {
            super.postRender(context, isReRender);
            PeacemakerItemRenderer.this.recordMuzzle(context, this.modelRenderTranslations);
         }
      };
   }

   private void recordMuzzle(AzRendererPipelineContext<UUID, ItemStack> context, Matrix4f modelRenderTranslations) {
      if (context instanceof AzItemRendererPipelineContext itemContext) {
         ItemDisplayContext displayContext = itemContext.getTransformType();
         if (displayContext == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND || displayContext == ItemDisplayContext.FIRST_PERSON_LEFT_HAND) {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player != null) {
               AzBakedModel model = context.bakedModel();
               if (model != null) {
                  boolean rightContext = displayContext == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
                  boolean rightMainArm = minecraft.player.getMainArm() == HumanoidArm.RIGHT;
                  InteractionHand hand = rightContext == rightMainArm ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
                  model.getBone("effects")
                     .ifPresent(
                        bone -> {
                           Vector4f pivot = new Vector4f(bone.getPivotX() / 16.0F, bone.getPivotY() / 16.0F, bone.getPivotZ() / 16.0F, 1.0F);
                           modelRenderTranslations.transform(pivot);
                           Camera camera = minecraft.gameRenderer.getMainCamera();
                           Vec3 cameraPos = camera.getPosition();
                           Vec3 look = minecraft.player.getLookAngle();
                           Vector3f upVector = camera.getUpVector();
                           Vec3 up = new Vec3((double)upVector.x, (double)upVector.y, (double)upVector.z);
                           Vec3 right = look.cross(up);
                           Vec3 muzzle = cameraPos.add(right.scale((double)pivot.x))
                              .add(up.scale((double)pivot.y))
                              .subtract(look.scale((double)pivot.z));
                           MuzzleTracker.record(minecraft.player.getUUID(), hand, muzzle);
                        }
                     );
               }
            }
         }
      }
   }

   private void hideMuzzleFlashWhenNotFiring(AzRendererPipelineContext<UUID, ItemStack> context) {
      AzBakedModel model = context.bakedModel();
      if (model != null) {
         boolean var10000;
         label15: {
            if (this.getAnimator() instanceof PeacemakerAnimator animator && animator.isFireEffectVisible()) {
               var10000 = true;
               break label15;
            }

            var10000 = false;
         }

         boolean firing = var10000;
         model.getBone("effects").ifPresent(bone -> {
            bone.setHidden(!firing);
            bone.setChildrenHidden(!firing);
         });
      }
   }

   private static ResourceLocation effectTexture(AzBone bone) {
      return EFFECT_BONES.contains(bone.getName()) ? EFFECTS_TEXTURE : null;
   }

   private static RenderType effectRenderType(AzBone bone) {
      return EFFECT_BONES.contains(bone.getName()) ? EFFECTS_RENDER_TYPE : null;
   }
}
