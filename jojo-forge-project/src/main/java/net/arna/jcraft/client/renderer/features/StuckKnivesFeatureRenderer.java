package net.arna.jcraft.client.renderer.features;

import com.google.common.collect.Streams;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import java.util.stream.Stream;
import net.arna.jcraft.common.entity.projectile.KnifeProjectile;
import net.arna.jcraft.mixin.client.AnimalModelAccessor;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.ModelPart.Cube;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public class StuckKnivesFeatureRenderer<T extends LivingEntity, M extends AgeableListModel<T>> extends RenderLayer<T, M> {
   private final EntityRenderDispatcher dispatcher;

   public StuckKnivesFeatureRenderer(Context context, LivingEntityRenderer<T, M> entityRenderer) {
      super(entityRenderer);
      this.dispatcher = context.getEntityRenderDispatcher();
   }

   protected int getObjectCount(T entity) {
      return JComponentPlatformUtils.getMiscData(entity).getStuckKnifeCount();
   }

   protected void renderObject(
      PoseStack matrices, MultiBufferSource vertexConsumers, int light, Entity entity, float directionX, float directionY, float directionZ, float tickDelta
   ) {
      float f = Mth.sqrt(directionX * directionX + directionZ * directionZ);
      KnifeProjectile knife = new KnifeProjectile(entity.level());
      knife.setPosRaw(entity.getX(), entity.getY(), entity.getZ());
      knife.setYRot((float)(Math.atan2((double)directionX, (double)directionZ) * 57.2957763671875));
      knife.setXRot((float)(Math.atan2((double)directionY, (double)f) * 57.2957763671875));
      knife.yRotO = knife.getYRot();
      knife.xRotO = knife.getXRot();
      this.dispatcher.render(knife, 0.0, 0.0, 0.0, 0.0F, tickDelta, matrices, vertexConsumers, light);
   }

   public void render(
      PoseStack matrixStack, MultiBufferSource vertexConsumerProvider, int i, T livingEntity, float f, float g, float h, float j, float k, float l
   ) {
      int m = this.getObjectCount(livingEntity);
      if (m > 0) {
         RandomSource random = RandomSource.create((long)livingEntity.getId());
         AnimalModelAccessor accessor = (AnimalModelAccessor)this.getParentModel();
         List<ModelPart> parts = Stream.<ModelPart>concat(Streams.stream(accessor.callHeadParts()), Streams.stream(accessor.callBodyParts())).toList();

         for (int n = 0; n < m; n++) {
            matrixStack.pushPose();
            ModelPart part = parts.get(random.nextInt(parts.size()));
            if (!part.isEmpty()) {
               Cube cuboid = part.getRandomCube(random);
               part.translateAndRotate(matrixStack);
               float o = random.nextFloat();
               float p = random.nextFloat();
               float q = random.nextFloat();
               float r = Mth.lerp(o, cuboid.minX, cuboid.maxX) / 16.0F;
               float s = Mth.lerp(p, cuboid.minY, cuboid.maxY) / 16.0F;
               float t = Mth.lerp(q, cuboid.minZ, cuboid.maxZ) / 16.0F;
               matrixStack.translate(r, s, t);
               o = -1.0F * (o * 2.0F - 1.0F);
               p = -1.0F * (p * 2.0F - 1.0F);
               q = -1.0F * (q * 2.0F - 1.0F);
               this.renderObject(matrixStack, vertexConsumerProvider, i, livingEntity, o, p, q, h);
            }

            matrixStack.popPose();
         }
      }
   }
}
