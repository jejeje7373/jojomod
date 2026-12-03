package net.arna.jcraft.client.renderer.entity.layer;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import lombok.NonNull;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.entity.stand.ShadowTheWorldEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class STWGlowLayer extends AbstractRenderLayer<ShadowTheWorldEntity> {
   private static final List<ResourceLocation> SKINS = IntStream.range(0, 4)
      .mapToObj(i -> JCraft.id("textures/entity/stands/shadow_the_world/shade_" + i + ".png"))
      .toList();

   @Override
   public void render(@NonNull AzRendererPipelineContext<UUID, ShadowTheWorldEntity> pc) {
      if (pc == null) {
         throw new NullPointerException("pc is marked non-null but is null");
      } else {
         ShadowTheWorldEntity stw = (ShadowTheWorldEntity)pc.animatable();
         RenderType cameo = RenderType.entityTranslucentEmissive(SKINS.get(stw.getSkin()));
         PoseStack poseStack = pc.poseStack();
         poseStack.pushPose();
         float tick = ((float)stw.tickCount + pc.partialTick()) * 3.1415F / 10.0F;
         float mod = 0.015F;
         float x = Mth.sin(tick) * 0.015F;
         float y = Mth.cos(tick) * 0.015F;
         float z = Mth.cos(tick) * 0.015F;
         pc.setRenderType(cameo);
         pc.setVertexConsumer(pc.multiBufferSource().getBuffer(cameo));
         setDefaultGlow(pc);
         poseStack.translate(x, y, z);
         pc.rendererPipeline().reRender(pc);
         poseStack.translate(-x * 2.0F, -y * 2.0F, -z * 2.0F);
         pc.rendererPipeline().reRender(pc);
         poseStack.popPose();
      }
   }
}
