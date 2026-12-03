package net.arna.jcraft.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.client.JClientConfig;
import net.arna.jcraft.client.renderer.features.ArmoredMoveFeatureRenderer;
import net.arna.jcraft.client.renderer.features.HamonParticlesFeatureRenderer;
import net.arna.jcraft.client.renderer.features.StuckKnivesFeatureRenderer;
import net.arna.jcraft.client.rendering.AlphaFadeBufferSource;
import net.arna.jcraft.client.rendering.MihAfterimageTrail;
import net.arna.jcraft.client.util.PlayerCloneClientPlayerEntity;
import net.arna.jcraft.common.entity.stand.MadeInHeavenEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({LivingEntityRenderer.class})
public abstract class LivingEntityRendererMixin<T extends LivingEntity, M extends EntityModel<T>> extends EntityRenderer<T> implements RenderLayerParent<T, M> {
   @Shadow
   protected M model;
   @Shadow
   @Final
   protected List<RenderLayer<T, M>> layers;
   @Unique
   private boolean jcraft$renderingAfterimage = false;
   @Unique
   private static final int MIH_AFTERIMAGE_MAX_COPIES = 8;
   @Unique
   private static final double MIH_AFTERIMAGE_SPREAD = 0.85;
   @Unique
   private static final float MIH_AFTERIMAGE_BASE_ALPHA = 0.55F;

   protected LivingEntityRendererMixin(Context ctx) {
      super(ctx);
   }

   @Inject(
      at = {@At("RETURN")},
      method = {"<init>"}
   )
   private void addFeatureRenderers(Context ctx, EntityModel<?> model, float shadowRadius, CallbackInfo ci) {
      if (model instanceof AgeableListModel) {
         this.addLayer(new StuckKnivesFeatureRenderer(ctx, (LivingEntityRenderer)(Object)this));
         this.addLayer(new HamonParticlesFeatureRenderer(ctx, (LivingEntityRenderer)(Object)this));
      }

      if (model != null) {
         this.addLayer(new ArmoredMoveFeatureRenderer<>(ctx, (LivingEntityRenderer<T, M>)(Object)this));
      }
   }

   @Inject(
      method = {"shouldShowName(Lnet/minecraft/world/entity/LivingEntity;)Z"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void doNotRenderCloneLabel(T livingEntity, CallbackInfoReturnable<Boolean> cir) {
      if (livingEntity instanceof PlayerCloneClientPlayerEntity || this.jcraft$renderingAfterimage) {
         cir.setReturnValue(false);
      }
   }

   @Inject(
      method = {"render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"},
      at = {@At("HEAD")}
   )
   private void jcraft$renderAfterimages(
      T entity, float entityYaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int light, CallbackInfo ci
   ) {
      if (!this.jcraft$renderingAfterimage) {
         if (!entity.isInvisible() && JUtils.getStand(entity) instanceof MadeInHeavenEntity mih && !JClientConfig.getInstance().isDisableMihAfterimages()) {
            float intensity = mih.getRampIntensity();
            MihAfterimageTrail trail = MihAfterimageTrail.get(entity, 10);
            boolean newSample = trail.sample(entity.tickCount, entity.position());
            int copies = Mth.ceil(intensity * 8.0F);
            if (copies > 0) {
               Vec3 current = entity.getPosition(partialTicks);
               if (newSample) {
                  Level level = entity.level();
                  RandomSource random = entity.getRandom();
                  jcraft$spawnSpeedParticles(level, random, entity.getBoundingBox());
                  Vec3 tickPos = entity.position();

                  for (int k = 1; k <= copies; k++) {
                     Vec3 sample = trail.at(k);
                     if (sample != null) {
                        double ox = (sample.x - tickPos.x) * 0.85;
                        double oy = (sample.y - tickPos.y) * 0.85;
                        double oz = (sample.z - tickPos.z) * 0.85;
                        jcraft$spawnSpeedParticles(level, random, entity.getBoundingBox().move(ox, oy, oz));
                     }
                  }
               }

               this.jcraft$renderingAfterimage = true;

               for (int kx = copies; kx >= 1; kx--) {
                  Vec3 older = trail.at(kx + 1);
                  Vec3 newer = trail.at(kx);
                  if (older != null && newer != null) {
                     double t = (double)partialTicks;
                     double dx = (older.x + (newer.x - older.x) * t - current.x) * 0.85;
                     double dy = (older.y + (newer.y - older.y) * t - current.y) * 0.85;
                     double dz = (older.z + (newer.z - older.z) * t - current.z) * 0.85;
                     float fade = 0.55F * (float)(copies - kx + 1) / (float)copies;
                     int alpha = Mth.clamp((int)(fade * 255.0F), 0, 255);
                     poseStack.pushPose();
                     poseStack.translate(dx, dy, dz);
                     ((LivingEntityRenderer)(Object)this).render(entity, entityYaw, partialTicks, poseStack, new AlphaFadeBufferSource(buffer, alpha), light);
                     poseStack.popPose();
                  }
               }

               this.jcraft$renderingAfterimage = false;
            }
         }
      }
   }

   @Unique
   private static void jcraft$spawnSpeedParticles(Level level, RandomSource random, AABB box) {
      for (int i = 0; (double)i < box.getSize(); i++) {
         level.addParticle(
            (ParticleOptions)JParticleTypeRegistry.SPEED_PARTICLE.get(),
            random.nextDouble() * box.getXsize() + box.minX,
            random.nextDouble() * box.getYsize() + box.minY,
            random.nextDouble() * box.getZsize() + box.minZ,
            0.0,
            0.0,
            0.0
         );
      }
   }

   @Shadow
   protected abstract float getBob(T var1, float var2);

   @Shadow
   protected abstract boolean addLayer(RenderLayer<T, M> var1);
}
