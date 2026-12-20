package com.jojo.mod.client.spin;

import com.jojo.mod.entity.projectile.SteelBallProjectile;
import com.lowdragmc.lowdraglib.utils.GradientColor;
import com.lowdragmc.photon.client.fx.EntityEffect;
import com.lowdragmc.photon.client.fx.FX;
import com.lowdragmc.photon.client.fx.FXRuntime;
import com.lowdragmc.photon.client.fx.EntityEffect.AutoRotate;
import com.lowdragmc.photon.client.gameobject.emitter.data.RendererSetting.Layer;
import com.lowdragmc.photon.client.gameobject.emitter.data.VelocityOverLifetimeSetting.OrbitalMode;
import com.lowdragmc.photon.client.gameobject.emitter.data.material.CustomShaderMaterial;
import com.lowdragmc.photon.client.gameobject.emitter.data.material.TextureMaterial;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.NumberFunction;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.NumberFunction3;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.color.Gradient;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Cone;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleConfig;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleEmitter;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleConfig.Space;
import com.lowdragmc.photon.client.gameobject.emitter.trail.TrailConfig;
import com.lowdragmc.photon.client.gameobject.emitter.trail.TrailEmitter;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.RenderType.CompositeState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class SteelBallPhotonVfx extends RenderType {
   private static Boolean photonLoaded = null;
   private static RenderType goldenVortexRenderType = null;

   private SteelBallPhotonVfx(String var1, VertexFormat var2, Mode var3, int var4, boolean var5, boolean var6, Runnable var7, Runnable var8) {
      super(var1, var2, var3, var4, var5, var6, var7, var8);
   }

   public static RenderType getGoldenVortexRenderType() {
      if (goldenVortexRenderType == null) {
         CompositeState var0 = CompositeState.builder()
            .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
            .setCullState(NO_CULL)
            .setDepthTestState(LEQUAL_DEPTH_TEST)
            .setWriteMaskState(COLOR_WRITE)
            .createCompositeState(false);
         goldenVortexRenderType = RenderType.create("jojo_golden_spin_vortex", DefaultVertexFormat.POSITION_COLOR, Mode.QUADS, 32768, false, false, var0);
      }

      return goldenVortexRenderType;
   }

   private static boolean isPhotonAvailable() {
      if (photonLoaded == null) {
         try {
            Class.forName("com.lowdragmc.photon.client.fx.EntityEffect", false, SteelBallPhotonVfx.class.getClassLoader());
            photonLoaded = Boolean.TRUE;
         } catch (Throwable var1) {
            photonLoaded = Boolean.FALSE;
         }
      }

      return photonLoaded;
   }

   public static void updateProjectileEffect(SteelBallProjectile var0, float var1) {
      if (isPhotonAvailable() && var0 != null) {
         try {
            SteelBallPhotonVfx.PhotonBridge.update(var0, var1);
         } catch (Throwable var3) {
         }
      }
   }

   public static void stopProjectileEffect(SteelBallProjectile var0) {
      if (isPhotonAvailable() && var0 != null) {
         try {
            SteelBallPhotonVfx.PhotonBridge.stop(var0);
         } catch (Throwable var2) {
         }
      }
   }

   public static final class PhotonBridge {
      private static final ResourceLocation FX_LOCATION = new ResourceLocation("jojo", "steel_ball_tornado_gold");
      private static FX tornadoFx;

      private static synchronized FX getOrCreateTornadoFx() {
         if (tornadoFx != null) {
            return tornadoFx;
         } else {
            FX var0 = new FX();
            var0.setFxLocation(FX_LOCATION);
            List var1 = var0.getMainFX().objects();
            var1.clear();
            Gradient var2 = new Gradient();
            GradientColor var3 = var2.getGradientColor();
            var3.getRP().clear();
            var3.getGP().clear();
            var3.getBP().clear();
            var3.getAP().clear();
            var3.addRGB(0.0F, 1.0F, 0.86F, 0.22F);
            var3.addRGB(0.45F, 0.98F, 0.78F, 0.14F);
            var3.addRGB(1.0F, 0.88F, 0.62F, 0.08F);
            var3.addAlpha(0.0F, 0.62F);
            var3.addAlpha(0.65F, 0.42F);
            var3.addAlpha(1.0F, 0.0F);
            ParticleEmitter var4 = new ParticleEmitter();
            var4.setName("vortex_golden_coils");
            ParticleConfig var5 = var4.config;
            var5.setDuration(200);
            var5.setLooping(true);
            var5.setSimulationSpace(Space.Local);
            var5.setStartLifetime(NumberFunction.constant(14));
            var5.setStartSpeed(NumberFunction.constant(3.4F));
            var5.setStartSize(new NumberFunction3(0.025F, 0.025F, 0.025F));
            var5.setMaxParticles(400);
            var5.emission.setEmissionRate(NumberFunction.constant(5.0F));
            Cone var6 = new Cone();
            var6.setRadius(0.035F);
            var6.setAngle(9.5F);
            var6.setRadiusThickness(0.25F);
            var6.setArc(360.0F);
            var5.shape.setShape(var6);
            var5.velocityOverLifetime.setEnable(true);
            var5.velocityOverLifetime.setOrbitalMode(OrbitalMode.AngularVelocity);
            var5.velocityOverLifetime.setOrbital(new NumberFunction3(0.0F, 32.0F, 0.0F));
            var5.colorOverLifetime.setEnable(true);
            var5.colorOverLifetime.setColor(var2);
            var5.material.setMaterial(new CustomShaderMaterial(new ResourceLocation("photon", "circle")));
            var5.material.setCull(false);
            var5.material.setDepthMask(false);
            var5.material.getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
            var5.renderer.setLayer(Layer.Translucent);
            var5.renderer.setBloomEffect(false);
            var5.trails.setEnable(true);
            var5.trails.setRatio(1.0F);
            var5.trails.setLifetime(NumberFunction.constant(0.55F));
            var5.trails.setDieWithParticles(false);
            var5.trails.setSizeAffectsWidth(true);
            var5.trails.setInheritParticleColor(true);
            TrailConfig var7 = var5.trails.config;
            var7.setTime(10);
            var7.setMinVertexDistance(0.02F);
            var7.setWidthOverTrail(NumberFunction.constant(0.045F));
            var7.material.setMaterial(new CustomShaderMaterial(new ResourceLocation("photon", "circle")));
            var7.material.setCull(false);
            var7.material.setDepthMask(false);
            var7.material.getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
            var7.renderer.setLayer(Layer.Translucent);
            var7.renderer.setBloomEffect(false);
            var1.add(var4);
            ParticleEmitter var8 = new ParticleEmitter();
            var8.setName("vortex_golden_sparks");
            ParticleConfig var9 = var8.config;
            var9.setDuration(200);
            var9.setLooping(true);
            var9.setSimulationSpace(Space.Local);
            var9.setStartLifetime(NumberFunction.constant(15));
            var9.setStartSpeed(NumberFunction.constant(3.2F));
            var9.setStartSize(new NumberFunction3(0.022F, 0.022F, 0.022F));
            var9.setMaxParticles(240);
            var9.emission.setEmissionRate(NumberFunction.constant(3.0F));
            Cone var10 = new Cone();
            var10.setRadius(0.06F);
            var10.setAngle(12.5F);
            var10.setRadiusThickness(0.1F);
            var10.setArc(360.0F);
            var9.shape.setShape(var10);
            var9.velocityOverLifetime.setEnable(true);
            var9.velocityOverLifetime.setOrbitalMode(OrbitalMode.AngularVelocity);
            var9.velocityOverLifetime.setOrbital(new NumberFunction3(0.0F, 26.0F, 0.0F));
            var9.colorOverLifetime.setEnable(true);
            var9.colorOverLifetime.setColor(var2);
            var9.material.setMaterial(new CustomShaderMaterial(new ResourceLocation("photon", "circle")));
            var9.material.setCull(false);
            var9.material.setDepthMask(false);
            var9.material.getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
            var9.renderer.setLayer(Layer.Translucent);
            var9.renderer.setBloomEffect(false);
            var9.trails.setEnable(false);
            var1.add(var8);
            TrailEmitter var11 = new TrailEmitter();
            var11.setName("vortex_golden_core_trail");
            TrailConfig var12 = var11.config;
            var12.setDuration(200);
            var12.setLooping(true);
            var12.setTime(12);
            var12.setMinVertexDistance(0.03F);
            var12.setWidthOverTrail(NumberFunction.constant(0.04F));
            var12.setColorOverTrail(var2);
            var12.material.setMaterial(new TextureMaterial(new ResourceLocation("photon", "textures/particle/laser.png")));
            var12.material.setCull(false);
            var12.material.setDepthMask(false);
            var12.material.getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
            var12.renderer.setLayer(Layer.Translucent);
            var12.renderer.setBloomEffect(false);
            var1.add(var11);
            tornadoFx = var0;
            return tornadoFx;
         }
      }

      private static Quaternionf computeBackDirQuaternion(Vec3 var0) {
         Vec3 var1 = var0.normalize().scale(-1.0);
         float var2 = (float)var1.x;
         float var3 = (float)var1.y;
         float var4 = (float)var1.z;
         if (var3 < -0.9999F) {
            return new Quaternionf(1.0F, 0.0F, 0.0F, 0.0F);
         } else {
            float var5 = (float)Math.sqrt((double)((1.0F + var3) * 2.0F));
            float var6 = 1.0F / var5;
            return new Quaternionf(var4 * var6, 0.0F, -var2 * var6, var5 * 0.5F);
         }
      }

      public static void update(SteelBallProjectile var0, float var1) {
         if (var0.tickCount >= 1) {
            Vec3 var2 = var0.getDeltaMovement();
            if (var2 != null && !(var2.lengthSqr() < 0.001)) {
               Quaternionf var3 = computeBackDirQuaternion(var2);
               FX var4 = getOrCreateTornadoFx();
               List var5 = (List)EntityEffect.CACHE.get(var0);
               EntityEffect var6 = null;
               if (var5 != null) {
                  for (int var7 = 0; var7 < var5.size(); var7++) {
                     EntityEffect var8 = (EntityEffect)var5.get(var7);
                     if (var8 != null && var8.getFx() == var4) {
                        FXRuntime var9 = var8.getRuntime();
                        if (var9 != null && var9.isAlive()) {
                           var6 = var8;
                           break;
                        }
                     }
                  }
               }

               if (var6 == null) {
                  var6 = new EntityEffect(var4, var0.level(), var0, AutoRotate.NONE);
                  var6.setOffset(new Vector3f(0.0F, 0.125F, 0.0F));
                  var6.setRotation(var3);
                  var6.start();
               } else {
                  var6.setRotation(var3);
                  FXRuntime var11 = var6.getRuntime();
                  if (var11 != null && var11.getRoot() != null) {
                     var11.getRoot().updateRotation(var3);
                  }
               }
            }
         }
      }

      public static void stop(SteelBallProjectile var0) {
         List var1 = (List)EntityEffect.CACHE.get(var0);
         if (var1 != null && !var1.isEmpty()) {
            for (int var2 = var1.size() - 1; var2 >= 0; var2--) {
               EntityEffect var3 = (EntityEffect)var1.get(var2);
               if (var3 != null && var3.getFx() == tornadoFx) {
                  FXRuntime var4 = var3.getRuntime();
                  if (var4 != null && var4.isAlive()) {
                     var4.destroy(false);
                  }

                  var1.remove(var2);
               }
            }
         }
      }
   }
}
