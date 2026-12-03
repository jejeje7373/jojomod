package net.arna.jcraft.client.renderer.entity.projectiles;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.UUID;
import lombok.NonNull;
import mod.azure.azurelib.render.AzLayerRenderer;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import mod.azure.azurelib.render.entity.AzEntityRendererPipeline;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.renderer.BaseModelRenderer;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.projectile.LargeIcicleProjectile;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class LargeIcicleRenderer extends ProjectileRenderer<LargeIcicleProjectile> {
   public static final String ID = "large_icicle";
   private static final RenderType RENDER_TYPE = RenderType.entityTranslucent(JCraft.id("textures/entity/projectiles/%s.png".formatted("large_icicle")));

   public LargeIcicleRenderer(@NonNull Context context) {
      super(context, () -> new AbstractEntityRenderer.EntityAnimator("large_icicle"), b -> b.setRenderType(RENDER_TYPE).setRenderEntry(contextPipeline -> {
            LargeIcicleProjectile animatable = (LargeIcicleProjectile)contextPipeline.animatable();
            if (animatable.isInstant()) {
               LargeIcicleProjectile.FIRE_INSTANT.sendForEntity(animatable);
            } else {
               LargeIcicleProjectile.FIRE.sendForEntity(animatable);
            }

            return contextPipeline;
         }).setModelRenderer((pc, layer) -> new BaseModelRenderer<LargeIcicleProjectile>((AzEntityRendererPipeline)pc, layer) {
               @Override
               protected void midRender(@NonNull AzRendererPipelineContext<UUID, LargeIcicleProjectile> pc) {
                  if (pc == null) {
                     throw new NullPointerException("pc is marked non-null but is null");
                  } else {
                     PoseStack poseStack = pc.poseStack();
                     LargeIcicleProjectile animatable = (LargeIcicleProjectile)pc.animatable();
                     float partialTick = pc.partialTick();
                     poseStack.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTick, animatable.yRotO, animatable.getYRot()) - 90.0F));
                     poseStack.mulPose(Axis.ZN.rotationDegrees(Mth.lerp(partialTick, animatable.xRotO, animatable.getXRot())));
                     float scale = animatable.getScale();
                     poseStack.scale(scale, scale, scale);
                  }
               }
            }), "large_icicle");
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }
}
