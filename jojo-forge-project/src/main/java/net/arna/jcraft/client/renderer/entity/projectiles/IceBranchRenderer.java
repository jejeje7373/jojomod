package net.arna.jcraft.client.renderer.entity.projectiles;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import lombok.NonNull;
import mod.azure.azurelib.render.AzLayerRenderer;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import mod.azure.azurelib.render.entity.AzEntityRendererConfig;
import mod.azure.azurelib.render.entity.AzEntityRendererPipeline;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.renderer.BaseModelRenderer;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.projectile.IceBranchProjectile;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class IceBranchRenderer extends AbstractEntityRenderer<IceBranchProjectile> {
   protected static final List<ResourceLocation> VARIANTS = IntStream.range(0, 3)
      .mapToObj(i -> JCraft.id("textures/entity/ice_branch/ice_branch_" + i + ".png"))
      .toList();
   public static final String ID = "ice_branch";

   public IceBranchRenderer(@NonNull Context context) {
      super(
         AzEntityRendererConfig.<IceBranchProjectile>builder(
               entity -> JCraft.id("geo/%s.geo.json".formatted("ice_branch")), entity -> VARIANTS.get(entity.getId() % 3)
            )
            .setAnimatorProvider(() -> new AbstractEntityRenderer.EntityAnimator<>("ice_branch"))
            .setRenderEntry(contextPipeline -> {
               IceBranchProjectile animatable = (IceBranchProjectile)contextPipeline.animatable();
               IceBranchProjectile.SPAWN.sendForEntity(animatable);
               return contextPipeline;
            })
            .setModelRenderer((pc, layer) -> new BaseModelRenderer<IceBranchProjectile>((AzEntityRendererPipeline)pc, layer) {
                  @Override
                  protected void midRender(@NonNull AzRendererPipelineContext<UUID, IceBranchProjectile> pc) {
                     if (pc == null) {
                        throw new NullPointerException("pc is marked non-null but is null");
                     } else {
                        PoseStack poseStack = pc.poseStack();
                        IceBranchProjectile animatable = (IceBranchProjectile)pc.animatable();
                        float partialTick = pc.partialTick();
                        poseStack.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTick, animatable.yRotO, animatable.getYRot()) + 90.0F));
                        poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partialTick, animatable.xRotO, animatable.getXRot())));
                     }
                  }
               })
            .build(),
         context
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }
}
