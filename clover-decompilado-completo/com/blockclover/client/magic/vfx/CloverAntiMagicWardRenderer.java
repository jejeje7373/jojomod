package com.blockclover.client.magic.vfx;

import com.blockclover.BlockClover;
import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.blockclover.magic.CloverAntiMagicRules;
import com.blockclover.magic.CloverAntiMagicStrain;
import com.blockclover.magic.CloverUnrealSword;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.DynamicUniformStorage;
import net.minecraft.client.renderer.DynamicUniformStorage.DynamicUniform;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

public final class CloverAntiMagicWardRenderer {
   private static final ColorTargetState COLOR = new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, 7);
   private static final VertexFormat FORMAT = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("UV0", GpuFormat.RG32_FLOAT)
      .addAttribute("Shade", GpuFormat.R32_FLOAT)
      .build();
   private static final RenderPipeline PIPELINE = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/anti_magic_ward"))
      .withVertexShader(BlockClover.id("core/anti_magic_ward"))
      .withFragmentShader(BlockClover.id("core/anti_magic_ward"))
      .withBindGroupLayout(BindGroupLayout.builder().withUniform("AntiMagicWard", UniformType.UNIFORM_BUFFER).build())
      .withVertexBinding(0, FORMAT)
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .withColorTargetState(COLOR)
      .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
      .withCull(false)
      .build();
   @Nullable
   private static GpuBuffer meshBuffer;
   private static int meshVertices;
   private static double arcLength;
   @Nullable
   private static DynamicUniformStorage<CloverAntiMagicWardRenderer.WardUniform> uniforms;
   private static final List<CloverAntiMagicWardRenderer.WardUniform> DRAWS = new ArrayList<>();
   private static boolean disabled;
   private static int lastDrawn;

   private CloverAntiMagicWardRenderer() {
   }

   static void register(RegisterRenderPipelinesEvent event) {
      event.registerPipeline(PIPELINE);
   }

   public static int lastDrawn() {
      return lastDrawn;
   }

   static void render(AfterLevel event) {
      lastDrawn = 0;
      DRAWS.clear();
      if (!disabled && !CloverMoveVfxRenderer.suppressed()) {
         CloverAntiMagicRules.Ward ward = CloverAntiMagicRules.ward();
         if (ward != null) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
               try {
                  double partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
                  long gameTime = mc.level.getGameTime();
                  double now = gameTime + partial;
                  Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
                  Matrix4f baseProj = new Matrix4f(CloverBookViewProjection.worldProjection()).mul(event.getModelViewMatrix());
                  double spanTicks = ward.beforeTicks() + ward.afterTicks() + 1.0;

                  for (AbstractClientPlayer player : mc.level.players()) {
                     if (player.isAlive()
                        && !player.isSpectator()
                        && !player.isInvisible()
                        && CloverUnrealSword.held(player)
                        && CloverAntiMagicStrain.state(player).burnoutTicks(gameTime) <= 0L) {
                        CloverUnrealSword.Start start = ClientComboOne.displayed(player, now);
                        if (start.strike() >= 0 && !start.runAttack()) {
                           long contactTick = CloverUnrealSword.contactTickOf(start);
                           double since = now - contactTick;
                           if (!(since < -ward.beforeTicks()) && !(since > ward.afterTicks() + 1.0)) {
                              double age = since + ward.beforeTicks();
                              float grow = (float)Math.min(1.0, (age + 0.25) / 1.25);
                              float keep = (float)Math.min(1.0, (spanTicks - age) / 3.0);
                              if (!(keep <= 0.01F)) {
                                 ensureMesh(ward);
                                 float glint = (float)(arcLength * (1.0 - age / spanTicks));
                                 float beat = (float)Math.floor(now / 2.0);
                                 Vec3 feet = player.getPosition((float)partial);
                                 float yaw = start.bodyYaw(now);
                                 float scale = player.getScale();
                                 Matrix4f clip = new Matrix4f(baseProj)
                                    .translate((float)(feet.x - camera.x), (float)(feet.y - camera.y), (float)(feet.z - camera.z))
                                    .rotateY((float)Math.toRadians(180.0 - yaw))
                                    .scale(scale);
                                 DRAWS.add(new CloverAntiMagicWardRenderer.WardUniform(clip, grow, keep, glint, beat));
                              }
                           }
                        }
                     }
                  }

                  if (!DRAWS.isEmpty() && meshBuffer != null && meshVertices > 0) {
                     submit(mc);
                  }
               } catch (RuntimeException var30) {
                  clear();
                  disabled = true;
                  BlockClover.LOGGER.error("Anti-magic ward renderer failed", var30);
               }
            }
         }
      }
   }

   private static void submit(Minecraft mc) {
      RenderTarget target = mc.gameRenderer.mainRenderTarget();
      if (target.getDepthTextureView() != null && target.getColorTextureView() != null) {
         if (uniforms == null) {
            uniforms = new DynamicUniformStorage("Anti-magic ward uniforms", 80, 16);
         }

         GpuBufferSlice[] slices = uniforms.writeUniforms(DRAWS.toArray(CloverAntiMagicWardRenderer.WardUniform[]::new));
         CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();

         try {
            RenderPass pass = encoder.createRenderPass(
               () -> "Anti-magic ward", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty()
            );

            try {
               pass.setPipeline(PIPELINE);
               pass.setVertexBuffer(0, meshBuffer.slice());

               for (int i = 0; i < DRAWS.size(); i++) {
                  pass.setUniform("AntiMagicWard", slices[i]);
                  pass.draw(meshVertices, 1, 0, 0);
               }
            } catch (Throwable var12) {
               if (pass != null) {
                  try {
                     pass.close();
                  } catch (Throwable var11) {
                     var12.addSuppressed(var11);
                  }
               }

               throw var12;
            }

            if (pass != null) {
               pass.close();
            }

            lastDrawn = DRAWS.size();
         } finally {
            uniforms.endFrame();
         }
      }
   }

   private static void ensureMesh(CloverAntiMagicRules.Ward zone) {
      if (meshBuffer == null) {
         CloverAntiMagicWardRenderer.Builder b = new CloverAntiMagicWardRenderer.Builder();
         double width = 0.68;
         double rise = 0.14;
         double height = 0.52;
         double ridge = 0.64;
         int steps = 36;
         double halfDeg = zone.angle() * 0.5;
         int[][] lens = new int[][]{{0, 1, 1}, {1, 2, 1}, {3, 2, 0}, {0, 3, 0}};
         double[][] lensV = new double[][]{{0.0, ridge}, {ridge, 1.0}, {ridge, 1.0}, {0.0, ridge}};
         arcLength = buildArc(
            b,
            zone.reach(),
            -halfDeg,
            halfDeg,
            steps,
            (angle, kx) -> {
               double taper = Math.max(0.04, Math.pow(Math.sin(Math.PI * kx), 0.6));
               double rimR = zone.reach() + 0.08 * Math.sin(kx * Math.PI * 9.0) * taper;
               double tooth = 0.24 * Math.sin(kx * Math.PI * 7.0) + 0.14 * Math.sin(kx * Math.PI * 13.0 + 0.7) + 0.08 * Math.cos(kx * Math.PI * 19.0);
               double w = Math.max(0.09, width * taper * (1.0 + tooth));
               double yx = height + 0.08 * Math.sin(kx * Math.PI * 3.5 - 0.3) * taper;
               double[][] pts = new double[][]{
                  at(angle, rimR, yx),
                  at(angle, rimR - ridge * w, yx + rise * taper),
                  at(angle, rimR - w, yx - 0.04 * taper),
                  at(angle, rimR - ridge * w, yx - rise * taper)
               };
               return new CloverAntiMagicWardRenderer.Ring(pts, lens, lensV, w);
            }
         );
         double[][] wisps = new double[][]{
            {zone.reach() * 0.84, zone.reach() * 0.93, -halfDeg * 0.88, -halfDeg * 0.12, 0.22, 0.44, 0.26},
            {zone.reach() * 0.9, zone.reach() * 0.78, -halfDeg * 0.2, halfDeg * 0.55, 0.36, 0.2, 0.24},
            {zone.reach() * 0.76, zone.reach() * 0.88, halfDeg * 0.25, halfDeg * 0.92, 0.26, 0.42, 0.22},
            {zone.shell() * 0.94, zone.shell() * 1.06, -zone.shellAngle() * 0.46, -zone.shellAngle() * 0.08, 0.18, 0.32, 0.18},
            {zone.shell() * 1.05, zone.shell() * 0.92, zone.shellAngle() * 0.06, zone.shellAngle() * 0.46, 0.3, 0.16, 0.18}
         };
         int[][] wispFace = new int[][]{{0, 1, 2}};
         double[][] wispV = new double[][]{{0.0, 1.0}};

         for (double[] s : wisps) {
            buildArc(b, (s[0] + s[1]) * 0.5, s[2], s[3], 14, (angle, kx) -> {
               double taper = Math.max(0.02, Math.pow(Math.sin(Math.PI * kx), 0.7));
               double rxx = s[0] + (s[1] - s[0]) * kx + 0.05 * Math.sin(kx * Math.PI * 5.0);
               double yx = s[4] + (s[5] - s[4]) * kx;
               double w = Math.max(0.03, s[6] * taper * (0.85 + 0.3 * Math.sin(kx * Math.PI * 7.0)));
               double[][] pts = new double[][]{at(angle, rxx, yx), at(angle, rxx - w, yx - 0.05)};
               return new CloverAntiMagicWardRenderer.Ring(pts, wispFace, wispV, w);
            });
         }

         double shardHalf = Math.toRadians(zone.angle() * 0.46);

         for (int i = 0; i < 10; i++) {
            double k = (i + 0.5) / 10.0;
            double a = -shardHalf + 2.0 * shardHalf * k;
            double r = zone.reach() - 0.26 - i % 3 * 0.14;
            double y = 0.32 + i * 7 % 5 * 0.07;
            double[] c = at(a, r, y);
            double tx = Math.cos(a) * 0.18;
            double tz = Math.sin(a) * 0.18;
            double rx = Math.sin(a) * 0.045;
            double rz = -Math.cos(a) * 0.045;
            double[] p0 = new double[]{c[0] - tx, c[1] - 0.02, c[2] - tz};
            double[] p1 = new double[]{c[0] + rx, c[1] + 0.05, c[2] + rz};
            double[] p2 = new double[]{c[0] + tx, c[1] + 0.03, c[2] + tz};
            double[] p3 = new double[]{c[0] - rx, c[1] - 0.03, c[2] - rz};
            float shade = i % 3 == 0 ? 4.0F : 3.0F;
            b.quad(p0, p1, p2, p3, 0.0, 0.0, 0.0, 0.0, shade);
         }

         meshVertices = b.vertexCount;
         ByteBuffer bytes = MemoryUtil.memAlloc(b.size * 4).order(ByteOrder.nativeOrder());

         try {
            bytes.asFloatBuffer().put(b.data, 0, b.size);
            meshBuffer = RenderSystem.getDevice().createBuffer(() -> "Anti-magic ward mesh", 32, bytes);
         } finally {
            MemoryUtil.memFree(bytes);
         }
      }
   }

   private static double[] at(double angle, double r, double y) {
      return new double[]{Math.sin(angle) * r, y, -Math.cos(angle) * r};
   }

   private static double buildArc(
      CloverAntiMagicWardRenderer.Builder b, double radius, double startDeg, double endDeg, int steps, CloverAntiMagicWardRenderer.RingFn fn
   ) {
      double a0 = Math.toRadians(startDeg);
      double a1 = Math.toRadians(endDeg);
      double span = Math.abs(a1 - a0) * radius;
      CloverAntiMagicWardRenderer.Ring before = fn.at(a0, 0.0);

      for (int i = 1; i <= steps; i++) {
         double k = (double)i / steps;
         CloverAntiMagicWardRenderer.Ring next = fn.at(a0 + (a1 - a0) * k, k);
         double u0 = (k - 1.0 / steps) * span;
         double u1 = k * span;

         for (int f = 0; f < before.faces.length; f++) {
            int[] face = before.faces[f];
            double[] vv = before.vs[f];
            b.quad(before.pts[face[0]], next.pts[face[0]], next.pts[face[1]], before.pts[face[1]], u0, u1, vv[0] * before.w, vv[1] * before.w, face[2]);
         }

         before = next;
      }

      return span;
   }

   static void clear() {
      DRAWS.clear();
      lastDrawn = 0;
      disabled = false;
      if (meshBuffer != null) {
         meshBuffer.close();
         meshBuffer = null;
      }

      meshVertices = 0;
      if (uniforms != null) {
         uniforms.close();
         uniforms = null;
      }
   }

   private static final class Builder {
      private float[] data = new float[3072];
      private int size;
      private int vertexCount;

      void vert(double[] p, double u, double v, float shade) {
         if (this.size + 6 > this.data.length) {
            this.data = Arrays.copyOf(this.data, this.data.length * 2);
         }

         this.data[this.size++] = (float)p[0];
         this.data[this.size++] = (float)p[1];
         this.data[this.size++] = (float)p[2];
         this.data[this.size++] = (float)u;
         this.data[this.size++] = (float)v;
         this.data[this.size++] = shade;
         this.vertexCount++;
      }

      void quad(double[] a, double[] b, double[] c, double[] d, double u0, double u1, double v0, double v1, float shade) {
         this.vert(a, u0, v0, shade);
         this.vert(b, u1, v0, shade);
         this.vert(c, u1, v1, shade);
         this.vert(a, u0, v0, shade);
         this.vert(c, u1, v1, shade);
         this.vert(d, u0, v1, shade);
      }
   }

   private record Ring(double[][] pts, int[][] faces, double[][] vs, double w) {
   }

   @FunctionalInterface
   private interface RingFn {
      CloverAntiMagicWardRenderer.Ring at(double var1, double var3);
   }

   private record WardUniform(Matrix4f clip, float grow, float keep, float glint, float beat) implements DynamicUniform {
      public void write(ByteBuffer bytes) {
         Std140Builder.intoBuffer(bytes).putMat4f(this.clip).putVec4(new Vector4f(this.grow, this.keep, this.glint, this.beat));
      }
   }
}
