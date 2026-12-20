package com.jojo.mod.client.effect;

import com.lowdragmc.lowdraglib.utils.GradientColor;
import com.lowdragmc.photon.client.fx.FX;
import com.lowdragmc.photon.client.fx.FXEffect;
import com.lowdragmc.photon.client.fx.FXRuntime;
import com.lowdragmc.photon.client.gameobject.IFXObject;
import com.lowdragmc.photon.client.gameobject.emitter.beam.BeamConfig;
import com.lowdragmc.photon.client.gameobject.emitter.beam.BeamEmitter;
import com.lowdragmc.photon.client.gameobject.emitter.data.EmissionSetting.Burst;
import com.lowdragmc.photon.client.gameobject.emitter.data.LightOverLifetimeSetting;
import com.lowdragmc.photon.client.gameobject.emitter.data.RendererSetting.Layer;
import com.lowdragmc.photon.client.gameobject.emitter.data.material.CustomShaderMaterial;
import com.lowdragmc.photon.client.gameobject.emitter.data.material.TextureMaterial;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.NumberFunction;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.NumberFunction3;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.RandomConstant;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.color.Gradient;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.curve.Curve;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.curve.ECBCurves;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Circle;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Dot;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Sphere;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleConfig;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleConfig.Space;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleEmitter;
import com.lowdragmc.photon.client.gameobject.emitter.trail.TrailConfig;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.Logger;

public final class TimeStopShatterPhotonVfx {
   private static final Logger LOGGER = LogUtils.getLogger();
   private static Boolean photonLoaded = null;
   private static boolean loggedError = false;

   private TimeStopShatterPhotonVfx() {
   }

   public static boolean isAvailable() {
      if (photonLoaded == null) {
         try {
            Class.forName("com.lowdragmc.photon.client.fx.FXEffect", false, TimeStopShatterPhotonVfx.class.getClassLoader());
            photonLoaded = Boolean.TRUE;
         } catch (Throwable t) {
            photonLoaded = Boolean.FALSE;
         }
      }

      return photonLoaded;
   }

   public static void trigger(ClientLevel level, Vec3 worldImpactCenter, boolean includeCameraWeb) {
      if (isAvailable() && level != null && worldImpactCenter != null) {
         try {
            PhotonBridge.trigger(level, worldImpactCenter, includeCameraWeb);
         } catch (Throwable t) {
            logOnce("trigger", t);
         }
      }
   }

   public static void stopCameraWeb() {
      if (isAvailable()) {
         try {
            PhotonBridge.stopCameraWeb();
         } catch (Throwable t) {
            logOnce("stopCameraWeb", t);
         }
      }
   }

   public static void clearAll() {
      if (isAvailable()) {
         try {
            PhotonBridge.clearAll();
         } catch (Throwable t) {
            logOnce("clearAll", t);
         }
      }
   }

   private static void logOnce(String action, Throwable t) {
      if (!loggedError) {
         loggedError = true;
         LOGGER.warn("TimeStopShatterPhotonVfx failed during {}", action, t);
      }
   }

   private static final class PhotonBridge {
      private static final ResourceLocation PHOTON_CIRCLE = new ResourceLocation("photon", "circle");
      private static final ResourceLocation PHOTON_LASER_TEX = new ResourceLocation("photon", "textures/particle/laser.png");
      private static final ResourceLocation PHOTON_RING_TEX = new ResourceLocation("photon", "textures/particle/ring.png");
      private static final float CAMERA_PLANE_DISTANCE = 0.85F;
      private static final int SHATTER_DURATION_TICKS = 26;
      private static final int EFFECT_MAX_LIFE_TICKS = 28;

      private static FX cameraWebFx;
      private static FX worldBurstFx;
      private static CameraPlaneShatterEffect activeCameraWeb;
      private static final List<WorldBurstShatterEffect> ACTIVE_WORLD_BURSTS = new ArrayList<>();

      private record FractureSegment(
         float x0,
         float y0,
         float x1,
         float y1,
         float width,
         int delayTicks,
         int depth,
         boolean primaryTrunk
      ) {
      }

      private static Gradient createWhiteCoreGradient() {
         Gradient gradient = new Gradient();
         GradientColor gc = gradient.getGradientColor();
         gc.getRP().clear();
         gc.getGP().clear();
         gc.getBP().clear();
         gc.getAP().clear();
         gc.addRGB(0.0F, 1.0F, 0.99F, 0.86F);
         gc.addRGB(0.45F, 1.0F, 0.85F, 0.26F);
         gc.addRGB(0.80F, 0.96F, 0.64F, 0.10F);
         gc.addRGB(1.0F, 0.78F, 0.44F, 0.05F);
         gc.addAlpha(0.0F, 1.0F);
         gc.addAlpha(0.68F, 0.96F);
         gc.addAlpha(0.88F, 0.58F);
         gc.addAlpha(1.0F, 0.0F);
         return gradient;
      }

      private static Gradient createInkVoidGradient() {
         Gradient gradient = new Gradient();
         GradientColor gc = gradient.getGradientColor();
         gc.getRP().clear();
         gc.getGP().clear();
         gc.getBP().clear();
         gc.getAP().clear();
         gc.addRGB(0.0F, 0.015F, 0.012F, 0.02F);
         gc.addRGB(0.60F, 0.025F, 0.020F, 0.03F);
         gc.addRGB(1.0F, 0.04F, 0.032F, 0.05F);
         gc.addAlpha(0.0F, 0.95F);
         gc.addAlpha(0.65F, 0.90F);
         gc.addAlpha(0.86F, 0.55F);
         gc.addAlpha(1.0F, 0.0F);
         return gradient;
      }

      private static Gradient createSilverSparkGradient() {
         Gradient gradient = new Gradient();
         GradientColor gc = gradient.getGradientColor();
         gc.getRP().clear();
         gc.getGP().clear();
         gc.getBP().clear();
         gc.getAP().clear();
         gc.addRGB(0.0F, 1.0F, 0.98F, 0.82F);
         gc.addRGB(0.40F, 1.0F, 0.82F, 0.22F);
         gc.addRGB(0.78F, 0.92F, 0.58F, 0.08F);
         gc.addRGB(1.0F, 0.72F, 0.36F, 0.04F);
         gc.addAlpha(0.0F, 1.0F);
         gc.addAlpha(0.55F, 0.90F);
         gc.addAlpha(1.0F, 0.0F);
         return gradient;
      }

      private static void setFullBrightLights(LightOverLifetimeSetting lights) {
         lights.setEnable(true);
         lights.setSkyLight(NumberFunction.constant(15));
         lights.setBlockLight(NumberFunction.constant(15));
      }

      private static List<FractureSegment> buildFractureTree() {
         List<FractureSegment> segments = new ArrayList<>(180);
         Random random = new Random(0x4A010A4L);

         // 0. Pre-crack center burst (delay 0, 12 segments)
         for (int i = 0; i < 12; i++) {
            double ang = (double)i * (Math.PI * 2.0 / 12.0) + (random.nextDouble() - 0.5) * 0.24;
            float r0 = 0.05F + random.nextFloat() * 0.05F;
            float r1 = r0 + 0.16F + random.nextFloat() * 0.11F;
            float x0 = (float)Math.cos(ang) * r0;
            float y0 = (float)Math.sin(ang) * r0 * 0.78F;
            float x1 = (float)Math.cos(ang + (random.nextDouble() - 0.5) * 0.14) * r1;
            float y1 = (float)Math.sin(ang + (random.nextDouble() - 0.5) * 0.14) * r1 * 0.78F;
            segments.add(new FractureSegment(x0, y0, x1, y1, 0.0080F, 0, 0, false));
         }

         // Wave 1: ALL 12 crooked primary trunks evenly covering full 360 degrees (5 segments each = 60 segments)
         final int trunkCount = 12;
         final int trunkSteps = 5;
         float[][] nodeX = new float[trunkCount][trunkSteps + 1];
         float[][] nodeY = new float[trunkCount][trunkSteps + 1];
         int[][] nodeDelay = new int[trunkCount][trunkSteps + 1];
         double[][] nodeAng = new double[trunkCount][trunkSteps + 1];

         for (int t = 0; t < trunkCount; t++) {
            double ang = Math.toRadians((double)t * (360.0 / (double)trunkCount) + (random.nextDouble() - 0.5) * 14.0);
            float cx = (float)Math.cos(ang) * 0.05F;
            float cy = (float)Math.sin(ang) * 0.04F;
            float zigSign = t % 2 == 0 ? 1.0F : -1.0F;
            nodeX[t][0] = cx;
            nodeY[t][0] = cy;
            nodeDelay[t][0] = 1;
            nodeAng[t][0] = ang;

            for (int step = 0; step < trunkSteps; step++) {
               float len = (0.30F + random.nextFloat() * 0.14F) * (step == 0 ? 0.78F : 1.0F);
               double bend = Math.toRadians((12.0 + random.nextDouble() * 16.0) * zigSign);
               double segAng = ang + bend;
               float nx = cx + (float)Math.cos(segAng) * len;
               float ny = cy + (float)Math.sin(segAng) * len * 0.72F;
               float w = 0.0145F - (float)step * 0.0018F;
               int delay = 1 + (step / 2);
               segments.add(new FractureSegment(cx, cy, nx, ny, Math.max(0.0070F, w), delay, 0, true));

               nodeX[t][step + 1] = nx;
               nodeY[t][step + 1] = ny;
               nodeDelay[t][step + 1] = delay;
               nodeAng[t][step + 1] = segAng;

               ang = segAng;
               cx = nx;
               cy = ny;
               zigSign = -zigSign;
            }
         }

         // Wave 2: Three full-360 concentric spiderweb shatter rings connecting trunks (steps 1, 2, 4 -> 36 segments)
         int[] ringSteps = new int[]{1, 2, 4};
         float[] ringWidths = new float[]{0.0080F, 0.0068F, 0.0055F};
         for (int r = 0; r < ringSteps.length; r++) {
            int s = ringSteps[r];
            for (int t = 0; t < trunkCount; t++) {
               int next = (t + 1) % trunkCount;
               int delay = Math.min(5, Math.max(nodeDelay[t][s], nodeDelay[next][s]) + 1);
               segments.add(new FractureSegment(
                  nodeX[t][s], nodeY[t][s],
                  nodeX[next][s], nodeY[next][s],
                  ringWidths[r], delay, 1, false
               ));
            }
         }

         // Wave 3: Balanced secondary forks across ALL 12 trunks (2 forks x 2 steps = 48 segments)
         for (int t = 0; t < trunkCount; t++) {
            int[] branchSteps = new int[]{2, 3};
            for (int b = 0; b < branchSteps.length; b++) {
               int s = branchSteps[b];
               float bx = nodeX[t][s];
               float by = nodeY[t][s];
               double side = ((t + b) % 2 == 0) ? 1.0 : -1.0;
               double branchAng = nodeAng[t][s] + side * Math.toRadians(28.0 + random.nextDouble() * 24.0);
               addBranch(segments, random, bx, by, branchAng, nodeDelay[t][s] + 1, 1, 2);
            }
         }

         return segments;
      }

      private static void addBranch(
         List<FractureSegment> out,
         Random random,
         float startX,
         float startY,
         double startAngle,
         int startDelay,
         int depth,
         int steps
      ) {
         float cx = startX;
         float cy = startY;
         double ang = startAngle;
         float zig = random.nextBoolean() ? 1.0F : -1.0F;

         for (int s = 0; s < steps; s++) {
            float len = depth == 1 ? 0.18F + random.nextFloat() * 0.10F : 0.11F + random.nextFloat() * 0.075F;
            double segAng = ang + zig * Math.toRadians(14.0 + random.nextDouble() * 22.0);
            float nx = cx + (float)Math.cos(segAng) * len;
            float ny = cy + (float)Math.sin(segAng) * len * 0.74F;
            float w = depth == 1 ? (0.0075F - (float)s * 0.0015F) : (0.0045F - (float)s * 0.0008F);
            int delay = Math.min(6, startDelay + s);
            out.add(new FractureSegment(cx, cy, nx, ny, Math.max(0.0035F, w), delay, depth, false));

            ang = segAng;
            cx = nx;
            cy = ny;
            zig = -zig;
         }
      }

      private static void configureAdditiveBeam(
         BeamEmitter beam,
         float width,
         int delayTicks,
         Gradient color,
         int bloomColor,
         float endX,
         float endY,
         float endZ
      ) {
         BeamConfig cfg = beam.getConfig();
         cfg.setDuration(SHATTER_DURATION_TICKS);
         cfg.setLooping(false);
         cfg.setStartDelay(delayTicks);
         cfg.getEnd().set(endX, endY, endZ);
         cfg.setWidth(NumberFunction.constant(width));
         cfg.setEmitRate(NumberFunction.constant(0.0F));
         cfg.setColor(color);
         cfg.getMaterial().setMaterial(new TextureMaterial(PHOTON_LASER_TEX));
         cfg.getMaterial().setCull(false);
         cfg.getMaterial().setDepthTest(false);
         cfg.getMaterial().setDepthMask(false);
         cfg.getMaterial().getBlendMode().setSrcColorFactor(SourceFactor.SRC_ALPHA);
         cfg.getMaterial().getBlendMode().setDstColorFactor(DestFactor.ONE);
         cfg.getRenderer().setLayer(Layer.Translucent);
         cfg.getRenderer().getCull().setEnable(false);
         cfg.getRenderer().setBloomEffect(true);
         cfg.getRenderer().setBloomColor(bloomColor);
      }

      private static void configureInkBeam(
         BeamEmitter beam,
         float width,
         int delayTicks,
         Gradient color,
         float endX,
         float endY,
         float endZ
      ) {
         BeamConfig cfg = beam.getConfig();
         cfg.setDuration(SHATTER_DURATION_TICKS);
         cfg.setLooping(false);
         cfg.setStartDelay(delayTicks);
         cfg.getEnd().set(endX, endY, endZ);
         cfg.setWidth(NumberFunction.constant(width));
         cfg.setEmitRate(NumberFunction.constant(0.0F));
         cfg.setColor(color);
         cfg.getMaterial().setMaterial(new TextureMaterial(PHOTON_LASER_TEX));
         cfg.getMaterial().setCull(false);
         cfg.getMaterial().setDepthTest(false);
         cfg.getMaterial().setDepthMask(false);
         cfg.getMaterial().getBlendMode().setSrcColorFactor(SourceFactor.SRC_ALPHA);
         cfg.getMaterial().getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
         cfg.getRenderer().setLayer(Layer.Translucent);
         cfg.getRenderer().getCull().setEnable(false);
         cfg.getRenderer().setBloomEffect(false);
         setFullBrightLights(cfg.getLights());
      }

      private static void addInstantBurst(ParticleConfig cfg, int count) {
         cfg.emission.setEmissionRate(NumberFunction.constant(0.0F));
         Burst burst = new Burst();
         burst.time = 0;
         burst.setCount(NumberFunction.constant(count));
         burst.cycles = 1;
         burst.interval = 1;
         burst.probability = 1.0F;
         cfg.emission.getBursts().add(burst);
      }

      private static synchronized FX getOrCreateCameraWebFx() {
         if (cameraWebFx != null) {
            return cameraWebFx;
         }

         FX fx = new FX();
         fx.setFxLocation(new ResourceLocation("jojo", "time_stop_shatter_anime_web_gold"));
         List<IFXObject> objects = fx.getMainFX().objects();
         objects.clear();

         Gradient whiteCoreGradient = createWhiteCoreGradient();
         Gradient inkVoidGradient = createInkVoidGradient();
         Gradient silverSparkGradient = createSilverSparkGradient();

         // 1. Monochrome void-ink fissure backing + blazing pure-white Unreal Bloom crack cores
         List<FractureSegment> tree = buildFractureTree();
         for (int i = 0; i < tree.size(); i++) {
            FractureSegment seg = tree.get(i);
            float dx = seg.x1() - seg.x0();
            float dy = seg.y1() - seg.y0();

            if (seg.primaryTrunk() || seg.depth() <= 1) {
               BeamEmitter ink = new BeamEmitter();
               ink.setName("crack_ink_" + i);
               ink.transform().localPosition(new Vector3f(seg.x0(), seg.y0(), -0.004F));
               float inkMul = seg.primaryTrunk() ? 1.80F : 1.45F;
               configureInkBeam(ink, seg.width() * inkMul, seg.delayTicks(), inkVoidGradient, dx, dy, 0.0F);
               objects.add(ink);
            }

            BeamEmitter core = new BeamEmitter();
            core.setName("crack_core_" + i);
            core.transform().localPosition(new Vector3f(seg.x0(), seg.y0(), 0.0F));
            configureAdditiveBeam(core, seg.width(), seg.delayTicks(), whiteCoreGradient, 0xFFFFD866, dx, dy, 0.0F);
            objects.add(core);
         }

         // 2. Central blinding pure-white core flash
         ParticleEmitter coreFlash = new ParticleEmitter();
         coreFlash.setName("shatter_core_flash");
         ParticleConfig flashCfg = coreFlash.config;
         flashCfg.setDuration(12);
         flashCfg.setLooping(false);
         flashCfg.setStartDelay(NumberFunction.constant(1));
         flashCfg.setSimulationSpace(Space.Local);
         flashCfg.setStartLifetime(NumberFunction.constant(9));
         flashCfg.setStartSpeed(NumberFunction.constant(0.0F));
         flashCfg.setStartSize(new NumberFunction3(0.78F, 0.78F, 0.78F));
         flashCfg.setMaxParticles(4);
         addInstantBurst(flashCfg, 1);
         flashCfg.shape.setShape(new Dot());
         flashCfg.sizeOverLifetime.setEnable(true);
         Curve flashCurve = new Curve(0.0F, 1.35F, 0.0F, 1.35F, 1.0F, "", "");
         flashCurve.setCurves(new ECBCurves(0.0F, 0.45F, 0.12F, 1.0F, 0.45F, 0.58F, 1.0F, 0.10F));
         flashCfg.sizeOverLifetime.setSize(new NumberFunction3(flashCurve, flashCurve.copy(), flashCurve.copy()));
         flashCfg.colorOverLifetime.setEnable(true);
         flashCfg.colorOverLifetime.setColor(silverSparkGradient);
         flashCfg.material.setMaterial(new CustomShaderMaterial(PHOTON_CIRCLE));
         flashCfg.material.setCull(false);
         flashCfg.material.setDepthTest(false);
         flashCfg.material.setDepthMask(false);
         flashCfg.material.getBlendMode().setSrcColorFactor(SourceFactor.SRC_ALPHA);
         flashCfg.material.getBlendMode().setDstColorFactor(DestFactor.ONE);
         flashCfg.renderer.setLayer(Layer.Translucent);
         flashCfg.renderer.getCull().setEnable(false);
         flashCfg.renderer.setBloomEffect(true);
         flashCfg.renderer.setBloomColor(0xFFFFD866);
         objects.add(coreFlash);

         // 3A. Expanding pure-white impact shockwave ring
         ParticleEmitter shockRingWhite = new ParticleEmitter();
         shockRingWhite.setName("shatter_shock_ring_white");
         ParticleConfig whiteRingCfg = shockRingWhite.config;
         whiteRingCfg.setDuration(14);
         whiteRingCfg.setLooping(false);
         whiteRingCfg.setStartDelay(NumberFunction.constant(1));
         whiteRingCfg.setSimulationSpace(Space.Local);
         whiteRingCfg.setStartLifetime(NumberFunction.constant(11));
         whiteRingCfg.setStartSpeed(NumberFunction.constant(0.0F));
         whiteRingCfg.setStartSize(new NumberFunction3(0.38F, 0.38F, 0.38F));
         whiteRingCfg.setMaxParticles(4);
         addInstantBurst(whiteRingCfg, 1);
         whiteRingCfg.shape.setShape(new Dot());
         whiteRingCfg.sizeOverLifetime.setEnable(true);
         Curve whiteRingCurve = new Curve(0.0F, 10.0F, 0.0F, 10.0F, 1.0F, "", "");
         whiteRingCurve.setCurves(new ECBCurves(0.0F, 0.05F, 0.12F, 0.65F, 0.45F, 0.94F, 1.0F, 1.0F));
         whiteRingCfg.sizeOverLifetime.setSize(new NumberFunction3(whiteRingCurve, whiteRingCurve.copy(), whiteRingCurve.copy()));
         whiteRingCfg.colorOverLifetime.setEnable(true);
         whiteRingCfg.colorOverLifetime.setColor(silverSparkGradient);
         whiteRingCfg.material.setMaterial(new TextureMaterial(PHOTON_RING_TEX));
         whiteRingCfg.material.setCull(false);
         whiteRingCfg.material.setDepthTest(false);
         whiteRingCfg.material.setDepthMask(false);
         whiteRingCfg.material.getBlendMode().setSrcColorFactor(SourceFactor.SRC_ALPHA);
         whiteRingCfg.material.getBlendMode().setDstColorFactor(DestFactor.ONE);
         whiteRingCfg.renderer.setLayer(Layer.Translucent);
         whiteRingCfg.renderer.getCull().setEnable(false);
         whiteRingCfg.renderer.setBloomEffect(true);
         whiteRingCfg.renderer.setBloomColor(0xFFFFD866);
         objects.add(shockRingWhite);

         // 3B. Trailing dark-ink pressure ripple right behind the white shockwave
         ParticleEmitter shockRingInk = new ParticleEmitter();
         shockRingInk.setName("shatter_shock_ring_ink");
         ParticleConfig inkRingCfg = shockRingInk.config;
         inkRingCfg.setDuration(14);
         inkRingCfg.setLooping(false);
         inkRingCfg.setStartDelay(NumberFunction.constant(2));
         inkRingCfg.setSimulationSpace(Space.Local);
         inkRingCfg.setStartLifetime(NumberFunction.constant(11));
         inkRingCfg.setStartSpeed(NumberFunction.constant(0.0F));
         inkRingCfg.setStartSize(new NumberFunction3(0.30F, 0.30F, 0.30F));
         inkRingCfg.setMaxParticles(4);
         addInstantBurst(inkRingCfg, 1);
         inkRingCfg.shape.setShape(new Dot());
         inkRingCfg.sizeOverLifetime.setEnable(true);
         Curve inkRingCurve = new Curve(0.0F, 9.2F, 0.0F, 9.2F, 1.0F, "", "");
         inkRingCurve.setCurves(new ECBCurves(0.0F, 0.05F, 0.14F, 0.62F, 0.48F, 0.92F, 1.0F, 1.0F));
         inkRingCfg.sizeOverLifetime.setSize(new NumberFunction3(inkRingCurve, inkRingCurve.copy(), inkRingCurve.copy()));
         inkRingCfg.colorOverLifetime.setEnable(true);
         inkRingCfg.colorOverLifetime.setColor(inkVoidGradient);
         inkRingCfg.material.setMaterial(new TextureMaterial(PHOTON_RING_TEX));
         inkRingCfg.material.setCull(false);
         inkRingCfg.material.setDepthTest(false);
         inkRingCfg.material.setDepthMask(false);
         inkRingCfg.material.getBlendMode().setSrcColorFactor(SourceFactor.SRC_ALPHA);
         inkRingCfg.material.getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
         inkRingCfg.renderer.setLayer(Layer.Translucent);
         inkRingCfg.renderer.getCull().setEnable(false);
         inkRingCfg.renderer.setBloomEffect(false);
         setFullBrightLights(inkRingCfg.lights);
         objects.add(shockRingInk);

         // 4A. Jagged white crack sparks with Perlin noise + glowing white trails
         ParticleEmitter whiteSparks = new ParticleEmitter();
         whiteSparks.setName("shatter_white_sparks");
         ParticleConfig whiteSparkCfg = whiteSparks.config;
         whiteSparkCfg.setDuration(16);
         whiteSparkCfg.setLooping(false);
         whiteSparkCfg.setStartDelay(NumberFunction.constant(1));
         whiteSparkCfg.setSimulationSpace(Space.Local);
         whiteSparkCfg.setStartLifetime(new RandomConstant(7, 14, false));
         whiteSparkCfg.setStartSpeed(new RandomConstant(4.8F, 10.5F, true));
         whiteSparkCfg.setStartSize(new NumberFunction3(0.020F, 0.020F, 0.020F));
         whiteSparkCfg.setMaxParticles(96);
         addInstantBurst(whiteSparkCfg, 56);
         Circle whiteSparkCircle = new Circle();
         whiteSparkCircle.setRadius(0.08F);
         whiteSparkCircle.setRadiusThickness(0.35F);
         whiteSparkCircle.setArc(360.0F);
         whiteSparkCfg.shape.setShape(whiteSparkCircle);
         whiteSparkCfg.shape.setRotation(new NumberFunction3(90.0F, 0.0F, 0.0F));
         whiteSparkCfg.noise.setEnable(true);
         whiteSparkCfg.noise.setFrequency(2.8F);
         whiteSparkCfg.noise.setPosition(new NumberFunction3(0.75F, 0.75F, 0.06F));
         whiteSparkCfg.colorOverLifetime.setEnable(true);
         whiteSparkCfg.colorOverLifetime.setColor(silverSparkGradient);
         whiteSparkCfg.material.setMaterial(new CustomShaderMaterial(PHOTON_CIRCLE));
         whiteSparkCfg.material.setCull(false);
         whiteSparkCfg.material.setDepthTest(false);
         whiteSparkCfg.material.setDepthMask(false);
         whiteSparkCfg.material.getBlendMode().setSrcColorFactor(SourceFactor.SRC_ALPHA);
         whiteSparkCfg.material.getBlendMode().setDstColorFactor(DestFactor.ONE);
         whiteSparkCfg.renderer.setLayer(Layer.Translucent);
         whiteSparkCfg.renderer.getCull().setEnable(false);
         whiteSparkCfg.renderer.setBloomEffect(true);
         whiteSparkCfg.renderer.setBloomColor(0xFFFFC840);
         whiteSparkCfg.trails.setEnable(true);
         whiteSparkCfg.trails.setRatio(1.0F);
         whiteSparkCfg.trails.setLifetime(NumberFunction.constant(0.45F));
         whiteSparkCfg.trails.setDieWithParticles(false);
         whiteSparkCfg.trails.setSizeAffectsWidth(false);
         whiteSparkCfg.trails.setInheritParticleColor(true);
         TrailConfig whiteTrail = whiteSparkCfg.trails.config;
         whiteTrail.setTime(8);
         whiteTrail.setMinVertexDistance(0.015F);
         whiteTrail.setWidthOverTrail(NumberFunction.constant(0.012F));
         whiteTrail.material.setMaterial(new TextureMaterial(PHOTON_LASER_TEX));
         whiteTrail.material.setCull(false);
         whiteTrail.material.setDepthTest(false);
         whiteTrail.material.setDepthMask(false);
         whiteTrail.material.getBlendMode().setSrcColorFactor(SourceFactor.SRC_ALPHA);
         whiteTrail.material.getBlendMode().setDstColorFactor(DestFactor.ONE);
         whiteTrail.renderer.setLayer(Layer.Translucent);
         whiteTrail.renderer.getCull().setEnable(false);
         whiteTrail.renderer.setBloomEffect(true);
         whiteTrail.renderer.setBloomColor(0xFFFFD866);
         objects.add(whiteSparks);

         // 4B. Obsidian ink-black turbulent sparks + void trails for stark JoJo contrast
         ParticleEmitter inkSparks = new ParticleEmitter();
         inkSparks.setName("shatter_ink_sparks");
         ParticleConfig inkSparkCfg = inkSparks.config;
         inkSparkCfg.setDuration(16);
         inkSparkCfg.setLooping(false);
         inkSparkCfg.setStartDelay(NumberFunction.constant(1));
         inkSparkCfg.setSimulationSpace(Space.Local);
         inkSparkCfg.setStartLifetime(new RandomConstant(7, 14, false));
         inkSparkCfg.setStartSpeed(new RandomConstant(4.5F, 9.8F, true));
         inkSparkCfg.setStartSize(new NumberFunction3(0.022F, 0.022F, 0.022F));
         inkSparkCfg.setMaxParticles(64);
         addInstantBurst(inkSparkCfg, 36);
         Circle inkSparkCircle = new Circle();
         inkSparkCircle.setRadius(0.10F);
         inkSparkCircle.setRadiusThickness(0.45F);
         inkSparkCircle.setArc(360.0F);
         inkSparkCfg.shape.setShape(inkSparkCircle);
         inkSparkCfg.shape.setRotation(new NumberFunction3(90.0F, 0.0F, 0.0F));
         inkSparkCfg.noise.setEnable(true);
         inkSparkCfg.noise.setFrequency(2.5F);
         inkSparkCfg.noise.setPosition(new NumberFunction3(0.70F, 0.70F, 0.06F));
         inkSparkCfg.colorOverLifetime.setEnable(true);
         inkSparkCfg.colorOverLifetime.setColor(inkVoidGradient);
         inkSparkCfg.material.setMaterial(new CustomShaderMaterial(PHOTON_CIRCLE));
         inkSparkCfg.material.setCull(false);
         inkSparkCfg.material.setDepthTest(false);
         inkSparkCfg.material.setDepthMask(false);
         inkSparkCfg.material.getBlendMode().setSrcColorFactor(SourceFactor.SRC_ALPHA);
         inkSparkCfg.material.getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
         inkSparkCfg.renderer.setLayer(Layer.Translucent);
         inkSparkCfg.renderer.getCull().setEnable(false);
         inkSparkCfg.renderer.setBloomEffect(false);
         setFullBrightLights(inkSparkCfg.lights);
         inkSparkCfg.trails.setEnable(true);
         inkSparkCfg.trails.setRatio(1.0F);
         inkSparkCfg.trails.setLifetime(NumberFunction.constant(0.42F));
         inkSparkCfg.trails.setDieWithParticles(false);
         inkSparkCfg.trails.setSizeAffectsWidth(false);
         inkSparkCfg.trails.setInheritParticleColor(true);
         TrailConfig inkTrail = inkSparkCfg.trails.config;
         inkTrail.setTime(7);
         inkTrail.setMinVertexDistance(0.015F);
         inkTrail.setWidthOverTrail(NumberFunction.constant(0.011F));
         inkTrail.material.setMaterial(new TextureMaterial(PHOTON_LASER_TEX));
         inkTrail.material.setCull(false);
         inkTrail.material.setDepthTest(false);
         inkTrail.material.setDepthMask(false);
         inkTrail.material.getBlendMode().setSrcColorFactor(SourceFactor.SRC_ALPHA);
         inkTrail.material.getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
         inkTrail.renderer.setLayer(Layer.Translucent);
         inkTrail.renderer.getCull().setEnable(false);
         inkTrail.renderer.setBloomEffect(false);
         setFullBrightLights(inkTrail.lights);
         objects.add(inkSparks);

         // 5. Drifting white/silver crystalline dust across the fracture web
         ParticleEmitter motes = new ParticleEmitter();
         motes.setName("shatter_white_motes");
         ParticleConfig moteCfg = motes.config;
         moteCfg.setDuration(19);
         moteCfg.setLooping(false);
         moteCfg.setStartDelay(NumberFunction.constant(2));
         moteCfg.setSimulationSpace(Space.Local);
         moteCfg.setStartLifetime(new RandomConstant(11, 18, false));
         moteCfg.setStartSpeed(new RandomConstant(0.55F, 1.75F, true));
         moteCfg.setStartSize(new NumberFunction3(0.036F, 0.036F, 0.036F));
         moteCfg.setMaxParticles(72);
         addInstantBurst(moteCfg, 44);
         Circle moteCircle = new Circle();
         moteCircle.setRadius(1.25F);
         moteCircle.setRadiusThickness(0.92F);
         moteCircle.setArc(360.0F);
         moteCfg.shape.setShape(moteCircle);
         moteCfg.shape.setRotation(new NumberFunction3(90.0F, 0.0F, 0.0F));
         moteCfg.colorOverLifetime.setEnable(true);
         moteCfg.colorOverLifetime.setColor(silverSparkGradient);
         moteCfg.material.setMaterial(new CustomShaderMaterial(PHOTON_CIRCLE));
         moteCfg.material.setCull(false);
         moteCfg.material.setDepthTest(false);
         moteCfg.material.setDepthMask(false);
         moteCfg.material.getBlendMode().setSrcColorFactor(SourceFactor.SRC_ALPHA);
         moteCfg.material.getBlendMode().setDstColorFactor(DestFactor.ONE);
         moteCfg.renderer.setLayer(Layer.Translucent);
         moteCfg.renderer.getCull().setEnable(false);
         moteCfg.renderer.setBloomEffect(true);
         moteCfg.renderer.setBloomColor(0xFFFFD866);
         objects.add(motes);

         cameraWebFx = fx;
         return cameraWebFx;
      }

      private static synchronized FX getOrCreateWorldBurstFx() {
         if (worldBurstFx != null) {
            return worldBurstFx;
         }

         FX fx = new FX();
         fx.setFxLocation(new ResourceLocation("jojo", "time_stop_shatter_world_dome_gold"));
         List<IFXObject> objects = fx.getMainFX().objects();
         objects.clear();

         Gradient whiteCoreGradient = createWhiteCoreGradient();
         Gradient silverSparkGradient = createSilverSparkGradient();
         Gradient inkVoidGradient = createInkVoidGradient();

         // 0. True 3D spherical dome fracture web around DIO in world space (depth-tested)
         List<WorldFractureSegment> domeSegments = buildWorldDomeFractureTree(2.05F);
         for (int i = 0; i < domeSegments.size(); i++) {
            WorldFractureSegment seg = domeSegments.get(i);
            float dx = seg.x1() - seg.x0();
            float dy = seg.y1() - seg.y0();
            float dz = seg.z1() - seg.z0();

            if (seg.primaryTrunk() || seg.depth() <= 1) {
               BeamEmitter ink = new BeamEmitter();
               ink.setName("world_dome_ink_" + i);
               ink.transform().localPosition(new Vector3f(seg.x0(), seg.y0(), seg.z0()));
               configureWorldInkBeam(ink, seg.width() * (seg.primaryTrunk() ? 1.85F : 1.45F), seg.delayTicks(), inkVoidGradient, dx, dy, dz);
               objects.add(ink);
            }

            BeamEmitter core = new BeamEmitter();
            core.setName("world_dome_core_" + i);
            core.transform().localPosition(new Vector3f(seg.x0(), seg.y0(), seg.z0()));
            configureWorldAdditiveBeam(core, seg.width(), seg.delayTicks(), whiteCoreGradient, 0xFFFFD866, dx, dy, dz);
            objects.add(core);
         }

         // 1A. 3D pure-white plasma fracture sparks bursting outward from DIO
         ParticleEmitter worldSparks = new ParticleEmitter();
         worldSparks.setName("world_shatter_sparks");
         ParticleConfig sparkCfg = worldSparks.config;
         sparkCfg.setDuration(18);
         sparkCfg.setLooping(false);
         sparkCfg.setSimulationSpace(Space.World);
         sparkCfg.setStartLifetime(new RandomConstant(8, 16, false));
         sparkCfg.setStartSpeed(new RandomConstant(7.0F, 15.0F, true));
         sparkCfg.setStartSize(new NumberFunction3(0.12F, 0.12F, 0.12F));
         sparkCfg.setMaxParticles(96);
         addInstantBurst(sparkCfg, 56);
         Sphere sphere = new Sphere();
         sphere.setRadius(0.32F);
         sphere.setRadiusThickness(0.45F);
         sphere.setArc(360.0F);
         sparkCfg.shape.setShape(sphere);
         sparkCfg.noise.setEnable(true);
         sparkCfg.noise.setFrequency(1.8F);
         sparkCfg.noise.setPosition(new NumberFunction3(0.75F, 0.75F, 0.75F));
         sparkCfg.colorOverLifetime.setEnable(true);
         sparkCfg.colorOverLifetime.setColor(silverSparkGradient);
         sparkCfg.material.setMaterial(new CustomShaderMaterial(PHOTON_CIRCLE));
         sparkCfg.material.setCull(false);
         sparkCfg.material.setDepthTest(true);
         sparkCfg.material.setDepthMask(false);
         sparkCfg.material.getBlendMode().setSrcColorFactor(SourceFactor.SRC_ALPHA);
         sparkCfg.material.getBlendMode().setDstColorFactor(DestFactor.ONE);
         sparkCfg.renderer.setLayer(Layer.Translucent);
         sparkCfg.renderer.getCull().setEnable(false);
         sparkCfg.renderer.setBloomEffect(true);
         sparkCfg.renderer.setBloomColor(0xFFFFD866);
         sparkCfg.trails.setEnable(true);
         sparkCfg.trails.setRatio(1.0F);
         sparkCfg.trails.setLifetime(NumberFunction.constant(0.5F));
         sparkCfg.trails.setDieWithParticles(false);
         sparkCfg.trails.setSizeAffectsWidth(false);
         sparkCfg.trails.setInheritParticleColor(true);
         TrailConfig trailCfg = sparkCfg.trails.config;
         trailCfg.setTime(9);
         trailCfg.setMinVertexDistance(0.04F);
         trailCfg.setWidthOverTrail(NumberFunction.constant(0.10F));
         trailCfg.material.setMaterial(new TextureMaterial(PHOTON_LASER_TEX));
         trailCfg.material.setCull(false);
         trailCfg.material.setDepthTest(true);
         trailCfg.material.setDepthMask(false);
         trailCfg.material.getBlendMode().setSrcColorFactor(SourceFactor.SRC_ALPHA);
         trailCfg.material.getBlendMode().setDstColorFactor(DestFactor.ONE);
         trailCfg.renderer.setLayer(Layer.Translucent);
         trailCfg.renderer.getCull().setEnable(false);
         trailCfg.renderer.setBloomEffect(true);
         trailCfg.renderer.setBloomColor(0xFFFFB820);
         objects.add(worldSparks);

         // 1B. 3D obsidian ink sparks tearing outward around DIO
         ParticleEmitter worldInkSparks = new ParticleEmitter();
         worldInkSparks.setName("world_shatter_ink_sparks");
         ParticleConfig inkSparkCfg = worldInkSparks.config;
         inkSparkCfg.setDuration(18);
         inkSparkCfg.setLooping(false);
         inkSparkCfg.setSimulationSpace(Space.World);
         inkSparkCfg.setStartLifetime(new RandomConstant(8, 15, false));
         inkSparkCfg.setStartSpeed(new RandomConstant(6.0F, 13.5F, true));
         inkSparkCfg.setStartSize(new NumberFunction3(0.14F, 0.14F, 0.14F));
         inkSparkCfg.setMaxParticles(48);
         addInstantBurst(inkSparkCfg, 32);
         Sphere inkSphere = new Sphere();
         inkSphere.setRadius(0.35F);
         inkSphere.setRadiusThickness(0.50F);
         inkSphere.setArc(360.0F);
         inkSparkCfg.shape.setShape(inkSphere);
         inkSparkCfg.noise.setEnable(true);
         inkSparkCfg.noise.setFrequency(1.6F);
         inkSparkCfg.noise.setPosition(new NumberFunction3(0.70F, 0.70F, 0.70F));
         inkSparkCfg.colorOverLifetime.setEnable(true);
         inkSparkCfg.colorOverLifetime.setColor(inkVoidGradient);
         inkSparkCfg.material.setMaterial(new CustomShaderMaterial(PHOTON_CIRCLE));
         inkSparkCfg.material.setCull(false);
         inkSparkCfg.material.setDepthTest(true);
         inkSparkCfg.material.setDepthMask(false);
         inkSparkCfg.material.getBlendMode().setSrcColorFactor(SourceFactor.SRC_ALPHA);
         inkSparkCfg.material.getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
         inkSparkCfg.renderer.setLayer(Layer.Translucent);
         inkSparkCfg.renderer.getCull().setEnable(false);
         inkSparkCfg.renderer.setBloomEffect(false);
         setFullBrightLights(inkSparkCfg.lights);
         inkSparkCfg.trails.setEnable(true);
         inkSparkCfg.trails.setRatio(1.0F);
         inkSparkCfg.trails.setLifetime(NumberFunction.constant(0.45F));
         inkSparkCfg.trails.setDieWithParticles(false);
         inkSparkCfg.trails.setSizeAffectsWidth(false);
         inkSparkCfg.trails.setInheritParticleColor(true);
         TrailConfig inkTrailCfg = inkSparkCfg.trails.config;
         inkTrailCfg.setTime(8);
         inkTrailCfg.setMinVertexDistance(0.04F);
         inkTrailCfg.setWidthOverTrail(NumberFunction.constant(0.095F));
         inkTrailCfg.material.setMaterial(new TextureMaterial(PHOTON_LASER_TEX));
         inkTrailCfg.material.setCull(false);
         inkTrailCfg.material.setDepthTest(true);
         inkTrailCfg.material.setDepthMask(false);
         inkTrailCfg.material.getBlendMode().setSrcColorFactor(SourceFactor.SRC_ALPHA);
         inkTrailCfg.material.getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
         inkTrailCfg.renderer.setLayer(Layer.Translucent);
         inkTrailCfg.renderer.getCull().setEnable(false);
         inkTrailCfg.renderer.setBloomEffect(false);
         setFullBrightLights(inkTrailCfg.lights);
         objects.add(worldInkSparks);

         // 2A. Central 3D white shockwave ring at DIO
         ParticleEmitter worldRing = new ParticleEmitter();
         worldRing.setName("world_shatter_ring");
         ParticleConfig ringCfg = worldRing.config;
         ringCfg.setDuration(14);
         ringCfg.setLooping(false);
         ringCfg.setSimulationSpace(Space.Local);
         ringCfg.setStartLifetime(NumberFunction.constant(11));
         ringCfg.setStartSpeed(NumberFunction.constant(0.0F));
         ringCfg.setStartSize(new NumberFunction3(0.95F, 0.95F, 0.95F));
         ringCfg.setMaxParticles(4);
         addInstantBurst(ringCfg, 1);
         ringCfg.shape.setShape(new Dot());
         ringCfg.sizeOverLifetime.setEnable(true);
         Curve worldRingCurve = new Curve(0.0F, 9.5F, 0.0F, 9.5F, 1.0F, "", "");
         worldRingCurve.setCurves(new ECBCurves(0.0F, 0.12F, 0.12F, 0.65F, 0.45F, 0.94F, 1.0F, 1.0F));
         ringCfg.sizeOverLifetime.setSize(new NumberFunction3(worldRingCurve, worldRingCurve.copy(), worldRingCurve.copy()));
         ringCfg.colorOverLifetime.setEnable(true);
         ringCfg.colorOverLifetime.setColor(silverSparkGradient);
         ringCfg.material.setMaterial(new TextureMaterial(PHOTON_RING_TEX));
         ringCfg.material.setCull(false);
         ringCfg.material.setDepthTest(true);
         ringCfg.material.setDepthMask(false);
         ringCfg.material.getBlendMode().setSrcColorFactor(SourceFactor.SRC_ALPHA);
         ringCfg.material.getBlendMode().setDstColorFactor(DestFactor.ONE);
         ringCfg.renderer.setLayer(Layer.Translucent);
         ringCfg.renderer.getCull().setEnable(false);
         ringCfg.renderer.setBloomEffect(true);
         ringCfg.renderer.setBloomColor(0xFFFFD866);
         objects.add(worldRing);

         // 2B. Trailing 3D dark-ink void ring at DIO
         ParticleEmitter worldInkRing = new ParticleEmitter();
         worldInkRing.setName("world_shatter_ink_ring");
         ParticleConfig inkRingCfg = worldInkRing.config;
         inkRingCfg.setDuration(14);
         inkRingCfg.setLooping(false);
         inkRingCfg.setStartDelay(NumberFunction.constant(1));
         inkRingCfg.setSimulationSpace(Space.Local);
         inkRingCfg.setStartLifetime(NumberFunction.constant(11));
         inkRingCfg.setStartSpeed(NumberFunction.constant(0.0F));
         inkRingCfg.setStartSize(new NumberFunction3(0.75F, 0.75F, 0.75F));
         inkRingCfg.setMaxParticles(4);
         addInstantBurst(inkRingCfg, 1);
         inkRingCfg.shape.setShape(new Dot());
         inkRingCfg.sizeOverLifetime.setEnable(true);
         Curve worldInkRingCurve = new Curve(0.0F, 8.6F, 0.0F, 8.6F, 1.0F, "", "");
         worldInkRingCurve.setCurves(new ECBCurves(0.0F, 0.10F, 0.14F, 0.62F, 0.48F, 0.92F, 1.0F, 1.0F));
         inkRingCfg.sizeOverLifetime.setSize(new NumberFunction3(worldInkRingCurve, worldInkRingCurve.copy(), worldInkRingCurve.copy()));
         inkRingCfg.colorOverLifetime.setEnable(true);
         inkRingCfg.colorOverLifetime.setColor(inkVoidGradient);
         inkRingCfg.material.setMaterial(new TextureMaterial(PHOTON_RING_TEX));
         inkRingCfg.material.setCull(false);
         inkRingCfg.material.setDepthTest(true);
         inkRingCfg.material.setDepthMask(false);
         inkRingCfg.material.getBlendMode().setSrcColorFactor(SourceFactor.SRC_ALPHA);
         inkRingCfg.material.getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
         inkRingCfg.renderer.setLayer(Layer.Translucent);
         inkRingCfg.renderer.getCull().setEnable(false);
         inkRingCfg.renderer.setBloomEffect(false);
         setFullBrightLights(inkRingCfg.lights);
         objects.add(worldInkRing);

         // 3. Central 3D pure-white core flash at DIO
         ParticleEmitter worldCore = new ParticleEmitter();
         worldCore.setName("world_shatter_core");
         ParticleConfig coreCfg = worldCore.config;
         coreCfg.setDuration(12);
         coreCfg.setLooping(false);
         coreCfg.setSimulationSpace(Space.Local);
         coreCfg.setStartLifetime(NumberFunction.constant(9));
         coreCfg.setStartSpeed(NumberFunction.constant(0.0F));
         coreCfg.setStartSize(new NumberFunction3(2.20F, 2.20F, 2.20F));
         coreCfg.setMaxParticles(4);
         addInstantBurst(coreCfg, 1);
         coreCfg.shape.setShape(new Dot());
         coreCfg.sizeOverLifetime.setEnable(true);
         Curve worldCoreCurve = new Curve(0.0F, 2.6F, 0.0F, 2.6F, 1.0F, "", "");
         worldCoreCurve.setCurves(new ECBCurves(0.0F, 0.40F, 0.12F, 1.0F, 0.45F, 0.50F, 1.0F, 0.05F));
         coreCfg.sizeOverLifetime.setSize(new NumberFunction3(worldCoreCurve, worldCoreCurve.copy(), worldCoreCurve.copy()));
         coreCfg.colorOverLifetime.setEnable(true);
         coreCfg.colorOverLifetime.setColor(silverSparkGradient);
         coreCfg.material.setMaterial(new CustomShaderMaterial(PHOTON_CIRCLE));
         coreCfg.material.setCull(false);
         coreCfg.material.setDepthTest(true);
         coreCfg.material.setDepthMask(false);
         coreCfg.material.getBlendMode().setSrcColorFactor(SourceFactor.SRC_ALPHA);
         coreCfg.material.getBlendMode().setDstColorFactor(DestFactor.ONE);
         coreCfg.renderer.setLayer(Layer.Translucent);
         coreCfg.renderer.getCull().setEnable(false);
         coreCfg.renderer.setBloomEffect(true);
         coreCfg.renderer.setBloomColor(0xFFFFD866);
         objects.add(worldCore);

         worldBurstFx = fx;
         return worldBurstFx;
      }

      private record WorldFractureSegment(
         float x0,
         float y0,
         float z0,
         float x1,
         float y1,
         float z1,
         float width,
         int delayTicks,
         int depth,
         boolean primaryTrunk
      ) {
      }

      private static List<WorldFractureSegment> buildWorldDomeFractureTree(float domeRadius) {
         List<WorldFractureSegment> out = new ArrayList<>(140);
         Random random = new Random(0x4A010B8L);
         final int trunkCount = 14;
         final int steps = 4;
         float[][] vx = new float[trunkCount][steps + 1];
         float[][] vy = new float[trunkCount][steps + 1];
         float[][] vz = new float[trunkCount][steps + 1];

         for (int t = 0; t < trunkCount; t++) {
            double theta = (double)t * (Math.PI * 2.0 / (double)trunkCount) + (random.nextDouble() - 0.5) * 0.18;
            double phiStart = -0.35 + (double)(t % 3 - 1) * 0.28;
            double dPhi = (0.30 + random.nextDouble() * 0.25) * (t % 2 == 0 ? 1.0 : -1.0);
            vx[t][0] = (float)(Math.cos(theta) * Math.cos(phiStart) * (double)domeRadius);
            vy[t][0] = (float)(Math.sin(phiStart) * (double)domeRadius);
            vz[t][0] = (float)(Math.sin(theta) * Math.cos(phiStart) * (double)domeRadius);

            for (int s = 0; s < steps; s++) {
               double nextTheta = theta + (double)(s % 2 == 0 ? 1 : -1) * (0.20 + random.nextDouble() * 0.22);
               double nextPhi = Math.max(-1.05, Math.min(1.22, phiStart + dPhi * ((double)(s + 1) / (double)steps)));
               float rStep = domeRadius + (float)s * 0.16F;
               float nx = (float)(Math.cos(nextTheta) * Math.cos(nextPhi) * (double)rStep);
               float ny = (float)(Math.sin(nextPhi) * (double)rStep);
               float nz = (float)(Math.sin(nextTheta) * Math.cos(nextPhi) * (double)rStep);
               float width = Math.max(0.018F, 0.038F - (float)s * 0.005F);
               int delay = 1 + (s / 2);
               out.add(new WorldFractureSegment(vx[t][s], vy[t][s], vz[t][s], nx, ny, nz, width, delay, 0, true));

               vx[t][s + 1] = nx;
               vy[t][s + 1] = ny;
               vz[t][s + 1] = nz;
               theta = nextTheta;

               if (s >= 1) {
                  double branchTheta = nextTheta + (random.nextBoolean() ? 0.34 : -0.34);
                  double branchPhi = Math.max(-1.10, Math.min(1.25, nextPhi + (random.nextDouble() - 0.5) * 0.42));
                  float br = rStep + 0.22F;
                  float bx = (float)(Math.cos(branchTheta) * Math.cos(branchPhi) * (double)br);
                  float by = (float)(Math.sin(branchPhi) * (double)br);
                  float bz = (float)(Math.sin(branchTheta) * Math.cos(branchPhi) * (double)br);
                  out.add(new WorldFractureSegment(nx, ny, nz, bx, by, bz, 0.016F, Math.min(5, delay + 1), 1, false));
               }
            }
         }

         for (int t = 0; t < trunkCount; t++) {
            int nextT = (t + 1) % trunkCount;
            for (int ring = 1; ring <= 3; ring++) {
               out.add(new WorldFractureSegment(vx[t][ring], vy[t][ring], vz[t][ring], vx[nextT][ring], vy[nextT][ring], vz[nextT][ring], 0.014F, ring, 2, false));
            }
         }

         return out;
      }

      private static void configureWorldAdditiveBeam(
         BeamEmitter beam, float width, int delayTicks, Gradient color, int bloomColor, float endX, float endY, float endZ
      ) {
         BeamConfig cfg = beam.getConfig();
         cfg.setDuration(SHATTER_DURATION_TICKS);
         cfg.setLooping(false);
         cfg.setStartDelay(delayTicks);
         cfg.getEnd().set(endX, endY, endZ);
         cfg.setWidth(NumberFunction.constant(width));
         cfg.setEmitRate(NumberFunction.constant(0.0F));
         cfg.setColor(color);
         cfg.getMaterial().setMaterial(new TextureMaterial(PHOTON_LASER_TEX));
         cfg.getMaterial().setCull(false);
         cfg.getMaterial().setDepthTest(true);
         cfg.getMaterial().setDepthMask(false);
         cfg.getMaterial().getBlendMode().setSrcColorFactor(SourceFactor.SRC_ALPHA);
         cfg.getMaterial().getBlendMode().setDstColorFactor(DestFactor.ONE);
         cfg.getRenderer().setLayer(Layer.Translucent);
         cfg.getRenderer().getCull().setEnable(false);
         cfg.getRenderer().setBloomEffect(true);
         cfg.getRenderer().setBloomColor(bloomColor);
      }

      private static void configureWorldInkBeam(
         BeamEmitter beam, float width, int delayTicks, Gradient color, float endX, float endY, float endZ
      ) {
         BeamConfig cfg = beam.getConfig();
         cfg.setDuration(SHATTER_DURATION_TICKS);
         cfg.setLooping(false);
         cfg.setStartDelay(delayTicks);
         cfg.getEnd().set(endX, endY, endZ);
         cfg.setWidth(NumberFunction.constant(width));
         cfg.setEmitRate(NumberFunction.constant(0.0F));
         cfg.setColor(color);
         cfg.getMaterial().setMaterial(new TextureMaterial(PHOTON_LASER_TEX));
         cfg.getMaterial().setCull(false);
         cfg.getMaterial().setDepthTest(true);
         cfg.getMaterial().setDepthMask(false);
         cfg.getMaterial().getBlendMode().setSrcColorFactor(SourceFactor.SRC_ALPHA);
         cfg.getMaterial().getBlendMode().setDstColorFactor(DestFactor.ONE_MINUS_SRC_ALPHA);
         cfg.getRenderer().setLayer(Layer.Translucent);
         cfg.getRenderer().getCull().setEnable(false);
         cfg.getRenderer().setBloomEffect(false);
         setFullBrightLights(cfg.getLights());
      }

      private static void pruneDeadWorldBursts() {
         Iterator<WorldBurstShatterEffect> it = ACTIVE_WORLD_BURSTS.iterator();
         while (it.hasNext()) {
            WorldBurstShatterEffect effect = it.next();
            if (effect == null || effect.getRuntime() == null || !effect.getRuntime().isAlive()) {
               it.remove();
            }
         }
      }

      public static void trigger(ClientLevel level, Vec3 worldImpactCenter, boolean includeCameraWeb) {
         pruneDeadWorldBursts();

         WorldBurstShatterEffect worldEffect = new WorldBurstShatterEffect(
            getOrCreateWorldBurstFx(),
            level,
            new Vector3f((float)worldImpactCenter.x, (float)worldImpactCenter.y, (float)worldImpactCenter.z),
            EFFECT_MAX_LIFE_TICKS
         );
         worldEffect.start();
         ACTIVE_WORLD_BURSTS.add(worldEffect);
         stopCameraWeb();
      }

      public static void stopCameraWeb() {
         if (activeCameraWeb != null) {
            FXRuntime runtime = activeCameraWeb.getRuntime();
            if (runtime != null && runtime.isAlive()) {
               runtime.destroy(false);
            }
            activeCameraWeb = null;
         }
      }

      public static void clearAll() {
         stopCameraWeb();
         Iterator<WorldBurstShatterEffect> it = ACTIVE_WORLD_BURSTS.iterator();
         while (it.hasNext()) {
            WorldBurstShatterEffect effect = it.next();
            if (effect != null && effect.getRuntime() != null && effect.getRuntime().isAlive()) {
               effect.getRuntime().destroy(false);
            }
            it.remove();
         }
      }

      private static final class CameraPlaneShatterEffect extends FXEffect {
         private final Vector3f anchorPos = new Vector3f();
         private final Quaternionf anchorRot = new Quaternionf();
         private final int maxLifeTicks;
         private int ageTicks = 0;

         CameraPlaneShatterEffect(FX fx, Level level, int maxLifeTicks) {
            super(fx, level);
            this.maxLifeTicks = maxLifeTicks;
            updateCameraTransform();
         }

         private void updateCameraTransform() {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.gameRenderer == null) {
               return;
            }
            Camera camera = mc.gameRenderer.getMainCamera();
            if (camera == null) {
               return;
            }
            Vec3 camPos = camera.getPosition();
            Vector3f look = new Vector3f(camera.getLookVector());
            if (look.lengthSquared() < 1.0E-5F) {
               look.set(0.0F, 0.0F, 1.0F);
            } else {
               look.normalize();
            }

            Vector3f up = new Vector3f(camera.getUpVector());
            if (up.lengthSquared() < 1.0E-5F) {
               up.set(0.0F, 1.0F, 0.0F);
            } else {
               up.normalize();
            }

            Vector3f right = new Vector3f(look).cross(up);
            if (right.lengthSquared() < 1.0E-5F) {
               right.set(1.0F, 0.0F, 0.0F);
            } else {
               right.normalize();
            }

            Vector3f orthoUp = new Vector3f(right).cross(look).normalize();
            Vector3f back = new Vector3f(look).negate();
            Matrix3f basis = new Matrix3f(right, orthoUp, back);
            this.anchorRot.setFromNormalized(basis);
            this.anchorPos.set(
               (float)camPos.x + look.x * CAMERA_PLANE_DISTANCE,
               (float)camPos.y + look.y * CAMERA_PLANE_DISTANCE,
               (float)camPos.z + look.z * CAMERA_PLANE_DISTANCE
            );
         }

         @Override
         public void updateFXObjectTick(IFXObject object) {
            if (this.runtime != null && object == this.runtime.getRoot()) {
               this.ageTicks++;
               if (this.ageTicks > this.maxLifeTicks) {
                  this.runtime.destroy(false);
               }
            }
         }

         @Override
         public void updateFXObjectFrame(IFXObject object, float partialTick) {
            if (this.runtime != null && object == this.runtime.getRoot()) {
               IFXObject root = this.runtime.getRoot();
               if (root != null) {
                  updateCameraTransform();
                  root.updatePos(this.anchorPos);
                  root.updateRotation(this.anchorRot);
               }
            }
         }

         @Override
         public void start() {
            this.runtime = this.fx.createRuntime();
            if (this.runtime == null) {
               return;
            }
            IFXObject root = this.runtime.getRoot();
            if (root == null) {
               this.runtime.destroy(false);
               return;
            }
            updateCameraTransform();
            root.updatePos(this.anchorPos);
            root.updateRotation(this.anchorRot);
            root.updateScale(this.scale);
            this.runtime.emmit(this);
         }
      }

      private static final class WorldBurstShatterEffect extends FXEffect {
         private final Vector3f worldPos = new Vector3f();
         private final int maxLifeTicks;
         private int ageTicks = 0;

         WorldBurstShatterEffect(FX fx, Level level, Vector3f worldPos, int maxLifeTicks) {
            super(fx, level);
            this.worldPos.set(worldPos);
            this.maxLifeTicks = maxLifeTicks;
         }

         @Override
         public void updateFXObjectTick(IFXObject object) {
            if (this.runtime != null && object == this.runtime.getRoot()) {
               this.ageTicks++;
               if (this.ageTicks > this.maxLifeTicks) {
                  this.runtime.destroy(false);
               }
            }
         }

         @Override
         public void updateFXObjectFrame(IFXObject object, float partialTick) {
            if (this.runtime != null && object == this.runtime.getRoot()) {
               IFXObject root = this.runtime.getRoot();
               if (root != null) {
                  root.updatePos(this.worldPos);
               }
            }
         }

         @Override
         public void start() {
            this.runtime = this.fx.createRuntime();
            if (this.runtime == null) {
               return;
            }
            IFXObject root = this.runtime.getRoot();
            if (root == null) {
               this.runtime.destroy(false);
               return;
            }
            root.updatePos(this.worldPos);
            root.updateRotation(this.rotation);
            root.updateScale(this.scale);
            this.runtime.emmit(this);
         }
      }
   }
}
