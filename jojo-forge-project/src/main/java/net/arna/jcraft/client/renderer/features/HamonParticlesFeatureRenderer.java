package net.arna.jcraft.client.renderer.features;

import com.google.common.collect.Streams;
import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.ints.Int2IntArrayMap;
import java.util.List;
import java.util.stream.Stream;
import net.arna.jcraft.api.component.living.CommonHamonComponent;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.client.particle.AuraArcParticle;
import net.arna.jcraft.client.particle.AuraBlobParticle;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.mixin.client.AnimalModelAccessor;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.ModelPart.Cube;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;

public class HamonParticlesFeatureRenderer<T extends LivingEntity, M extends AgeableListModel<T>> extends RenderLayer<T, M> {
   private static final Vector3f HAMON_COLOR = new Vector3f(0.8F, 0.4F, 0.2F);
   private static final Int2IntArrayMap lastTickCounts = new Int2IntArrayMap();

   public HamonParticlesFeatureRenderer(Context context, LivingEntityRenderer<T, M> entityRenderer) {
      super(entityRenderer);
   }

   protected int getHamonCharge(T entity) {
      CommonHamonComponent hamon = JComponentPlatformUtils.getHamon(entity);
      return !hamon.isHamonizeReady() ? 0 : Mth.ceil(hamon.getHamonCharge() / 5.0F);
   }

   public static void prepareHamonAura() {
      prepareHamonAura(null);
   }

   public static void prepareHamonAura(LivingEntity livingEntity) {
      if (livingEntity != null) {
         HAMON_COLOR.y = 0.5F + livingEntity.getRandom().nextFloat() * 0.3F;
      }

      AuraArcParticle.Factory.parent = livingEntity;
      AuraArcParticle.Factory.color = HAMON_COLOR;
      AuraBlobParticle.Factory.parent = livingEntity;
      AuraBlobParticle.Factory.color = HAMON_COLOR;
   }

   public void render(
      @NotNull PoseStack matrixStack,
      @NotNull MultiBufferSource vertexConsumerProvider,
      int packedLight,
      T livingEntity,
      float limbSwing,
      float limbSwingAmount,
      float partialTick,
      float ageInTicks,
      float netHeadYaw,
      float headPitch
   ) {
      int id = livingEntity.getId();
      if (livingEntity.tickCount != lastTickCounts.get(id)) {
         lastTickCounts.put(id, livingEntity.tickCount);
         int m = this.getHamonCharge(livingEntity);
         if (m > 0 && !livingEntity.isSpectator()) {
            RandomSource random = livingEntity.getRandom();
            AnimalModelAccessor accessor = (AnimalModelAccessor)this.getParentModel();
            List<ModelPart> parts = Stream.<ModelPart>concat(Streams.stream(accessor.callHeadParts()), Streams.stream(accessor.callBodyParts())).toList();
            Level level = livingEntity.level();
            Vec3 gravity = Vec3.atLowerCornerOf(GravityChangerAPI.getGravityDirection(livingEntity).getNormal()).scale(livingEntity.getBoundingBox().getYsize());
            prepareHamonAura(livingEntity);

            for (int n = 0; n < m; n++) {
               ModelPart part = parts.get(random.nextInt(parts.size()));
               if (!part.isEmpty()) {
                  Cube cube = part.getRandomCube(random);
                  float px = Mth.lerp(random.nextFloat(), cube.minX / 16.0F, cube.maxX / 16.0F);
                  float py = Mth.lerp(random.nextFloat(), cube.minY / 16.0F, cube.maxY / 16.0F);
                  float pz = Mth.lerp(random.nextFloat(), cube.minZ / 16.0F, cube.maxZ / 16.0F);
                  Vector3f local = new Vector3f(px, py, pz);
                  local.rotateX(part.xRot);
                  local.rotateY(part.yRot);
                  local.rotateZ(part.zRot);
                  float partX = part.x / 16.0F;
                  float partY = part.y / 16.0F;
                  float partZ = part.z / 16.0F;
                  local.add(partX, partY, partZ);
                  float yaw = livingEntity.yBodyRot;
                  double cosYaw = Math.cos(Math.toRadians((double)yaw));
                  double sinYaw = Math.sin(Math.toRadians((double)yaw));
                  double worldX = (double)local.x() * cosYaw - (double)local.z() * sinYaw;
                  double worldZ = (double)local.x() * sinYaw + (double)local.z() * cosYaw;
                  double worldY = (double)local.y();
                  double finalX = livingEntity.getX() - worldX;
                  double finalY = livingEntity.getY() - worldY;
                  double finalZ = livingEntity.getZ() - worldZ;
                  level.addParticle(
                     JUtils.chooseRandom(
                        random,
                        (SimpleParticleType)JParticleTypeRegistry.AURA_ARC.get(),
                        (SimpleParticleType)JParticleTypeRegistry.AURA_BLOB.get(),
                        (SimpleParticleType)JParticleTypeRegistry.HAMON_SPARK.get(),
                        ParticleTypes.ELECTRIC_SPARK
                     ),
                     finalX - gravity.x(),
                     finalY - gravity.y(),
                     finalZ - gravity.z(),
                     0.0,
                     0.0,
                     0.0
                  );
               }
            }
         }
      }
   }
}
