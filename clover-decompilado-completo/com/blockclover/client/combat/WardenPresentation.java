package com.blockclover.client.combat;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.FighterPhase;
import com.blockclover.npc.CloverPerson;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextKey;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class WardenPresentation {
   private static final double TAU = Math.PI * 2;
   private static final double HOVER_PERIOD = 4.0;
   private static final double GLIDE_PERIOD = 1.6;
   public static final float BASE_HOVER = 0.26F;
   private static final float[][] PHASE_RGB = new float[][]{{0.56F, 0.85F, 1.0F}, {1.0F, 0.73F, 0.28F}, {0.92F, 0.3F, 0.24F}};
   private static final String[][] RUNE_GLYPHS = new String[][]{
      {"..#..", ".###.", "#.#.#", ".###.", "..#.."},
      {"#####", "..#..", ".###.", "..#..", "#####"},
      {".#.#.", ".###.", "..#..", ".###.", ".#.#."},
      {"..#..", ".#.#.", "#...#", ".#.#.", "..#.."}
   };
   private static final float[] SPINE_HEIGHTS = ComboOneMotion.spineHeights();
   private static final ContextKey<WardenPresentation.State> STATE = new ContextKey(BlockClover.id("vault_warden_state"));
   private static final Map<CloverPerson, ComboOneMotion.Pose> POSES = new WeakHashMap<>();
   private static final Identifier MOTE_TEX = BlockClover.id("warden_rune_motes");
   private static final Identifier GLOW_TEX = BlockClover.id("warden_mask_glow");
   private static boolean texturesReady;
   private static long propFrames;
   private static final int BODY = 1;
   private static final int HEAD = 2;
   private static final int RIGHT_ARM = 3;
   private static final int RIGHT_FOREARM = 4;
   private static final int LEFT_ARM = 5;
   private static final int LEFT_FOREARM = 6;
   private static final int RIGHT_LEG = 7;
   private static final int RIGHT_SHIN = 8;
   private static final int LEFT_LEG = 9;
   private static final int LEFT_SHIN = 10;

   private WardenPresentation() {
   }

   public static long propFrames() {
      return propFrames;
   }

   public static boolean isWarden(CloverPerson person) {
      return "vault_warden".equals(person.look()) || "warden".equals(person.appearance().outfit());
   }

   public static boolean isWardenLook(@Nullable CloverAppearance appearance) {
      return appearance != null && ("warden".equals(appearance.outfit()) || "warden_mask".equals(appearance.headpiece()));
   }

   public static float hoverLift(CloverPerson person, float partialTick) {
      double seconds = ((double)person.level().getGameTime() + partialTick) / 20.0;
      return hoverLift(seconds);
   }

   public static float hoverLift(double seconds) {
      return 0.26F + 0.04F * (float)Math.sin((Math.PI * 2) * seconds / 4.0);
   }

   public static int phaseScriptArgb(AvatarRenderState state) {
      WardenPresentation.State st = (WardenPresentation.State)state.getRenderData(STATE);
      int phaseIdx = st != null ? st.phaseIndex() : 0;
      double t = st != null ? st.seconds() : state.ageInTicks / 20.0;
      return phaseColorArgb(phaseIdx, t);
   }

   public static int phaseColorArgb(int phaseIndex, double seconds) {
      float[] rgb = PHASE_RGB[Math.clamp((long)phaseIndex, 0, PHASE_RGB.length - 1)];
      float pulse = 0.85F + 0.15F * (float)Math.sin((Math.PI * 2) * seconds / 2.2);
      float mult = 0.95F + 0.15F * pulse;
      int r = Math.clamp((long)Math.round(rgb[0] * mult * 255.0F), 0, 255);
      int g = Math.clamp((long)Math.round(rgb[1] * mult * 255.0F), 0, 255);
      int b = Math.clamp((long)Math.round(rgb[2] * mult * 255.0F), 0, 255);
      return 0xFF000000 | r << 16 | g << 8 | b;
   }

   public static void extract(CloverPerson person, AvatarRenderState state) {
      if (isWarden(person)) {
         double now = (double)person.level().getGameTime() + state.partialTick;
         double seconds = now / 20.0;
         FighterPhase phase = FighterPhase.of(person);
         int phaseIndex = phase == null ? 0 : Math.clamp((long)phase.index(), 0, 3);
         boolean glide = person.getDeltaMovement().horizontalDistanceSqr() > 6.0E-4 || state.walkAnimationSpeed > 0.06F;
         float lift = hoverLift(seconds);
         state.setRenderData(STATE, new WardenPresentation.State(seconds, phaseIndex, lift, glide));
         boolean casting = ClientCasts.active(person.getId(), person.level().getGameTime()) != null;
         CloverPlayerAnimations.PoseFrame keyed = (CloverPlayerAnimations.PoseFrame)state.getRenderData(CloverPlayerAnimations.POSE);
         if (!casting && (keyed == null || !keyed.cast())) {
            ComboOneMotion.Pose pose = POSES.computeIfAbsent(person, ignored -> ComboOneMotion.writable());
            poseHover(pose, seconds, glide, state.yRot, state.xRot);
            CharacterRenderer.poseArticulated(state, pose, glide ? "ue_npc_warden_glide" : "ue_npc_warden_idle");
         }
      }
   }

   private static void poseHover(ComboOneMotion.Pose pose, double t, boolean glide, float headYawDeg, float headPitchDeg) {
      for (int i = 0; i < SPINE_HEIGHTS.length; i++) {
         pose.spineOffset(i).set(0.0F, SPINE_HEIGHTS[i], 0.0F);
      }

      pose.boneRotation(0).identity();
      pose.boneOffset(0).set(0.0F, 0.0F, 0.0F);
      double w = (Math.PI * 2) * t / 4.0;
      float bodyX = glide ? 0.1F : 0.0F;
      float headX = (glide ? 0.0F : 0.09F + 0.015F * (float)Math.sin(w - 0.5)) + Mth.clamp(headPitchDeg, -35.0F, 35.0F) * (float) (Math.PI / 180.0) * 0.55F;
      float headY = Mth.clamp(headYawDeg, -45.0F, 45.0F) * (float) (Math.PI / 180.0) * 0.65F;
      float rArmX = -0.24F + 0.02F * (float)Math.sin(w - 0.8);
      float rArmZ = 0.15F + 0.015F * (float)Math.sin(w - 0.4);
      float lArmX = -0.24F + 0.02F * (float)Math.sin(w - 1.0);
      float lArmZ = -0.15F - 0.015F * (float)Math.sin(w - 0.6);
      float swing = glide ? 0.3F * (float)Math.sin((Math.PI * 2) * t / 1.6) : 0.0F;
      float rLegX = glide ? 0.1F + swing : 0.05F + 0.02F * (float)Math.sin(w - 1.1);
      float lLegX = glide ? 0.1F - swing : -0.06F + 0.02F * (float)Math.sin(w - 1.4);
      float rShinX = glide ? 0.25F + 0.2F * Math.max(0.0F, swing) : 0.06F;
      float lShinX = glide ? 0.25F + 0.2F * Math.max(0.0F, -swing) : 0.12F;
      setVanillaRot(pose, 1, bodyX, 0.0F, 0.0F);
      setVanillaRot(pose, 2, headX, headY, 0.0F);
      setVanillaRot(pose, 3, rArmX, 0.0F, rArmZ);
      setVanillaRot(pose, 4, -0.5F, 0.0F, 0.0F);
      setVanillaRot(pose, 5, lArmX, 0.0F, lArmZ);
      setVanillaRot(pose, 6, -0.5F, 0.0F, 0.0F);
      setVanillaRot(pose, 7, rLegX, 0.0F, 0.03F);
      setVanillaRot(pose, 8, rShinX, 0.0F, 0.0F);
      setVanillaRot(pose, 9, lLegX, 0.0F, -0.03F);
      setVanillaRot(pose, 10, lShinX, 0.0F, 0.0F);
   }

   private static void setVanillaRot(ComboOneMotion.Pose pose, int joint, float xRot, float yRot, float zRot) {
      pose.boneRotation(joint).rotationZYX(zRot, -yRot, -xRot);
      pose.boneOffset(joint).set(0.0F, 0.0F, 0.0F);
   }

   public static void props(
      AvatarRenderState state, ComboOneMotion.Pose pose, PoseStack stack, SubmitNodeCollector collector, CameraRenderState camera, int overlay
   ) {
      WardenPresentation.State st = (WardenPresentation.State)state.getRenderData(STATE);
      if (st != null && !CharacterOutline.renderingShadowPass() && !CharacterRenderer.portrait(state)) {
         ensureTextures();
         propFrames++;
         double t = st.seconds();
         float[] phaseRgb = PHASE_RGB[Math.clamp((long)st.phaseIndex(), 0, PHASE_RGB.length - 1)];
         Vector3f camRight = new Vector3f(1.0F, 0.0F, 0.0F).rotate(camera.orientation);
         Vector3f camUp = new Vector3f(0.0F, 1.0F, 0.0F).rotate(camera.orientation);
         Matrix3f invRot = new Matrix3f(stack.last().pose()).invert();
         Vector3f localRight = invRot.transform(new Vector3f(camRight)).normalize();
         Vector3f localUp = invRot.transform(new Vector3f(camUp)).normalize();
         Vector3f headGlow = new Vector3f(0.0F, 28.2F, -5.5F);
         pose.boneMatrix("bipedHead", 24.0F, new Matrix4f()).transformPosition(headGlow).mul(0.0625F);
         float glowPulse = 0.8F + 0.2F * (float)Math.sin((Math.PI * 2) * t / 2.6);
         int glowAlpha = Math.clamp((long)Math.round(0.46F * glowPulse * 255.0F), 0, 255);
         int glowArgb = glowAlpha << 24 | 16761432;
         float glowHalf = 0.28F;
         OrderedSubmitNodeCollector ordered = collector.order(2);
         ordered.submitCustomGeometry(
            stack,
            RenderTypes.entityTranslucent(GLOW_TEX),
            (matPose, buf) -> emitBillboard(
               buf, matPose, headGlow.x, headGlow.y, headGlow.z, localRight, localUp, glowHalf, 0.0F, 0.0F, 1.0F, 1.0F, glowArgb, overlay
            )
         );
         float invScale = 0.6666667F;
         ordered.submitCustomGeometry(
            stack,
            RenderTypes.entityTranslucent(MOTE_TEX),
            (matPose, buf) -> {
               Vector3f rVec = new Vector3f();
               Vector3f uVec = new Vector3f();

               for (int i = 0; i < 14; i++) {
                  double baseAngle = i / 14.0 * (Math.PI * 2);
                  double speed = (i % 2 == 0 ? 1.0 : -1.0) * (0.28 + i % 4 * 0.06);
                  double a = baseAngle + t * speed;
                  float radius = (0.92F + i % 4 * 0.16F) * 0.6666667F;
                  float baseY = (0.45F + i / 13.0F * 2.45F) * 0.6666667F;
                  float bob = (0.1F + i % 3 * 0.05F) * 0.6666667F;
                  float mx = (float)Math.cos(a) * radius;
                  float my = baseY + (float)Math.sin(t * 1.1 + baseAngle) * bob;
                  float mz = (float)Math.sin(a) * radius;
                  float half = (0.075F + i % 3 * 0.022F) * 0.6666667F;
                  float spin = (float)(t * speed * 0.9);
                  float cs = (float)Math.cos(spin);
                  float sn = (float)Math.sin(spin);
                  rVec.set(localRight).mul(cs).fma(sn, localUp);
                  uVec.set(localUp).mul(cs).fma(-sn, localRight);
                  float alphaF = 0.85F * (0.7F + 0.3F * (float)Math.sin(t * 2.0 + baseAngle));
                  int alpha = Math.clamp((long)Math.round(alphaF * 255.0F), 0, 255);
                  int rgb = i % 3 == 0
                     ? Math.clamp((long)Math.round(phaseRgb[0] * 255.0F), 0, 255) << 16
                        | Math.clamp((long)Math.round(phaseRgb[1] * 255.0F), 0, 255) << 8
                        | Math.clamp((long)Math.round(phaseRgb[2] * 255.0F), 0, 255)
                     : 16770206;
                  int argb = alpha << 24 | rgb;
                  int glyph = i % RUNE_GLYPHS.length;
                  float u0 = glyph * 0.25F;
                  float u1 = u0 + 0.25F;
                  emitBillboard(buf, matPose, mx, my, mz, rVec, uVec, half, u0, 0.0F, u1, 1.0F, argb, overlay);
               }
            }
         );
      }
   }

   private static void emitBillboard(
      VertexConsumer buf,
      Pose pose,
      float cx,
      float cy,
      float cz,
      Vector3f right,
      Vector3f up,
      float half,
      float u0,
      float v0,
      float u1,
      float v1,
      int argb,
      int overlay
   ) {
      float rx = right.x * half;
      float ry = right.y * half;
      float rz = right.z * half;
      float ux = up.x * half;
      float uy = up.y * half;
      float uz = up.z * half;
      int light = 15728880;
      buf.addVertex(pose, cx - rx - ux, cy - ry - uy, cz - rz - uz)
         .setUv(u0, v1)
         .setColor(argb)
         .setOverlay(overlay)
         .setLight(light)
         .setNormal(pose, 0.0F, 1.0F, 0.0F);
      buf.addVertex(pose, cx + rx - ux, cy + ry - uy, cz + rz - uz)
         .setUv(u1, v1)
         .setColor(argb)
         .setOverlay(overlay)
         .setLight(light)
         .setNormal(pose, 0.0F, 1.0F, 0.0F);
      buf.addVertex(pose, cx + rx + ux, cy + ry + uy, cz + rz + uz)
         .setUv(u1, v0)
         .setColor(argb)
         .setOverlay(overlay)
         .setLight(light)
         .setNormal(pose, 0.0F, 1.0F, 0.0F);
      buf.addVertex(pose, cx - rx + ux, cy - ry + uy, cz - rz + uz)
         .setUv(u0, v0)
         .setColor(argb)
         .setOverlay(overlay)
         .setLight(light)
         .setNormal(pose, 0.0F, 1.0F, 0.0F);
   }

   public static void logout() {
      POSES.clear();
      if (texturesReady) {
         texturesReady = false;
         TextureManager tm = Minecraft.getInstance().getTextureManager();
         tm.release(MOTE_TEX);
         tm.release(GLOW_TEX);
      }
   }

   private static void ensureTextures() {
      if (!texturesReady) {
         texturesReady = true;
         TextureManager tm = Minecraft.getInstance().getTextureManager();
         tm.register(MOTE_TEX, new WardenPresentation.ProceduralTexture("warden_rune_motes", buildMoteAtlas(), FilterMode.NEAREST));
         tm.register(GLOW_TEX, new WardenPresentation.ProceduralTexture("warden_mask_glow", buildRadialGlow(), FilterMode.LINEAR));
      }
   }

   private static NativeImage buildMoteAtlas() {
      NativeImage img = new NativeImage(64, 16, true);

      for (int g = 0; g < RUNE_GLYPHS.length; g++) {
         int ox = g * 16;

         for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
               double d = Math.hypot(x + 0.5 - 8.0, y + 0.5 - 8.0) / 8.0;
               if (d < 1.0) {
                  int a = Math.clamp((long)((int)Math.round((1.0 - d) * (1.0 - d) * 115.0)), 0, 255);
                  img.setPixel(ox + x, y, a << 24 | 16768120);
               }
            }
         }

         String[] rows = RUNE_GLYPHS[g];

         for (int r = 0; r < 5; r++) {
            for (int c = 0; c < 5; c++) {
               if (rows[r].charAt(c) == '#') {
                  for (int dy = 0; dy < 2; dy++) {
                     for (int dx = 0; dx < 2; dx++) {
                        img.setPixel(ox + 3 + c * 2 + dx, 3 + r * 2 + dy, -2872);
                     }
                  }
               }
            }
         }
      }

      return img;
   }

   private static NativeImage buildRadialGlow() {
      NativeImage img = new NativeImage(32, 32, true);

      for (int y = 0; y < 32; y++) {
         for (int x = 0; x < 32; x++) {
            double d = Math.hypot(x + 0.5 - 16.0, y + 0.5 - 16.0) / 16.0;
            if (d < 1.0) {
               double falloff = (1.0 - d) * (1.0 - d);
               int a = Math.clamp((long)((int)Math.round(falloff * 255.0)), 0, 255);
               img.setPixel(x, y, a << 24 | 16777215);
            }
         }
      }

      return img;
   }

   private static final class ProceduralTexture extends AbstractTexture {
      ProceduralTexture(String label, NativeImage image, FilterMode filter) {
         try {
            GpuDevice device = RenderSystem.getDevice();
            this.texture = device.createTexture(label, 5, GpuFormat.RGBA8_UNORM, image.getWidth(), image.getHeight(), 1, 1);
            this.sampler = RenderSystem.getSamplerCache().getClampToEdge(filter);
            this.textureView = device.createTextureView(this.texture);
            device.createCommandEncoder().writeToTexture(this.texture, image);
         } catch (RuntimeException var8) {
            this.releaseTextures();
            throw var8;
         } finally {
            image.close();
         }
      }
   }

   public record State(double seconds, int phaseIndex, float lift, boolean glide) {
   }
}
