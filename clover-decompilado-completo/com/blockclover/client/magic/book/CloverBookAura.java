package com.blockclover.client.magic.book;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverCastTable;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DynamicUniformStorage;
import net.minecraft.client.renderer.DynamicUniformStorage.DynamicUniform;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

public final class CloverBookAura {
   private static final int MAX_LEAVES = 8;
   private static final int UNIFORM_BYTES = 1504;
   private static final Matrix4fc IDENTITY = new Matrix4f();
   private static final Vector3f DOMAIN_MIN = new Vector3f(-0.55F, -1.0F, -0.5F);
   private static final Vector3f DOMAIN_MAX = new Vector3f(1.55F, 1.15F, 0.5F);
   private static final RenderPipeline PIPELINE = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/book_aura"))
      .withVertexShader("core/screenquad")
      .withFragmentShader(BlockClover.id("core/book_aura"))
      .withBindGroupLayout(BindGroupLayout.builder().withSampler("SceneDepth").withUniform("CloverBookAura", UniformType.UNIFORM_BUFFER).build())
      .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA), GpuFormat.RGBA8_UNORM, 7))
      .withCull(false)
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .build();
   private static final RenderPipeline EDGES = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/book_edges"))
      .withVertexShader(BlockClover.id("core/book_edges"))
      .withFragmentShader(BlockClover.id("core/book_edges"))
      .withBindGroupLayout(BindGroupLayout.builder().withUniform("CloverBookAura", UniformType.UNIFORM_BUFFER).build())
      .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, 7))
      .withDepthStencilState(DepthStencilState.DEFAULT)
      .withCull(false)
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .build();
   private static final Map<Integer, CloverBookAuraPose> pending = new HashMap<>();
   private static final Map<Integer, CloverBookAuraPose> drawn = new HashMap<>();
   @Nullable
   private static Matrix4fc drawnClip;
   private static final Vector3f rayEye = new Vector3f();
   private static final boolean AUDITING = Boolean.getBoolean("blockclover.clientAudit");
   @Nullable
   private static CloverBookAura.PixelProbe pixelProbe;
   @Nullable
   private static DynamicUniformStorage<CloverBookAura.Frame> uniforms;
   private static boolean disabled;

   private CloverBookAura() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(AddClientReloadListenersEvent.class, event -> event.addListener(BlockClover.id("grimoire_print"), new CloverBookTextures()));
      modBus.addListener(RegisterRenderPipelinesEvent.class, event -> {
         event.registerPipeline(PIPELINE);
         event.registerPipeline(EDGES);
         CloverBookInk.register(event);
      });
      modBus.addListener(
         AddClientReloadListenersEvent.class, event -> event.addListener(BlockClover.id("book_aura"), (ResourceManagerReloadListener)manager -> close())
      );
      NeoForge.EVENT_BUS.addListener(CloverBookAura::render);
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, event -> close());
      NeoForge.EVENT_BUS.addListener(Unload.class, event -> {
         if (event.getLevel().isClientSide()) {
            close();
         }
      });
   }

   public static void submit(CloverBookAuraPose pose) {
      if (!disabled) {
         pending.put(pose.entityId(), pose);
      }
   }

   @Nullable
   public static CloverBookAuraPose lastDrawn(int entityId) {
      return drawn.get(entityId);
   }

   @Nullable
   public static Matrix4fc lastClip(int entityId) {
      return drawn.containsKey(entityId) ? drawnClip : null;
   }

   @Nullable
   public static Vector3fc lastRayEye(int entityId) {
      return drawn.containsKey(entityId) ? rayEye : null;
   }

   public static void probePixels(int holderId, Runnable before, Runnable after) {
      if (AUDITING) {
         pixelProbe = new CloverBookAura.PixelProbe(holderId, before, after);
      }
   }

   private static void close() {
      pending.clear();
      drawn.clear();
      drawnClip = null;
      pixelProbe = null;
      disabled = false;
      CloverBookInk.close();
      if (uniforms != null) {
         uniforms.close();
         uniforms = null;
      }
   }

   private static void render(AfterLevel event) {
      drawn.clear();
      if (!pending.isEmpty()) {
         try {
            RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            GpuTextureView depth = target.getDepthTextureView();
            GpuTextureView color = target.getColorTextureView();
            if (depth == null || color == null) {
               return;
            }

            GpuDevice device = RenderSystem.getDevice();
            Matrix4f clip = new Matrix4f(CloverBookViewProjection.worldProjection()).mul(event.getModelViewMatrix());
            Matrix4f inverseClip = new Matrix4f(clip).invert();
            rayEye.set(inverseClip.m20(), inverseClip.m21(), inverseClip.m22()).div(inverseClip.m23());
            ArrayList<CloverBookAura.Frame> books = new ArrayList<>(pending.size());

            for (CloverBookAuraPose pose : pending.values()) {
               CloverBookAura.Frame frame = frame(pose, clip, inverseClip, target.width, target.height, device.getDeviceInfo().isZZeroToOne());
               if (frame != null) {
                  books.add(frame);
               }
            }

            if (!books.isEmpty()) {
               drawnClip = clip;
               books.sort(Comparator.comparingDouble(CloverBookAura.Frame::distanceSquared).reversed());
               CloverBookAura.PixelProbe probe = null;
               if (pixelProbe != null) {
                  for (CloverBookAura.Frame book : books) {
                     if (book.pose.entityId() == pixelProbe.holderId()) {
                        probe = pixelProbe;
                        pixelProbe = null;
                        probe.before().run();
                        break;
                     }
                  }
               }

               CloverBookInk.draw(target, clip, books.stream().map(CloverBookAura.Frame::pose).filter(p -> p.ink().vertices() > 0).toList());
               if (uniforms == null) {
                  uniforms = new DynamicUniformStorage("Clover casting books", 1504, 2);
               }

               GpuBufferSlice[] slices = uniforms.writeUniforms(books.toArray(CloverBookAura.Frame[]::new));
               GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
               CommandEncoder encoder = device.createCommandEncoder();
               RenderPass edges = encoder.createRenderPass(() -> "Clover grimoire edge lights", color, Optional.empty(), depth, OptionalDouble.empty());

               try {
                  edges.setPipeline(EDGES);

                  for (int i = 0; i < books.size(); i++) {
                     int strokes = books.get(i).pose.foilOnly() ? 0 : CloverBookAuraRules.strokes(books.get(i).element);
                     if (strokes != 0) {
                        edges.setUniform("CloverBookAura", slices[i]);
                        edges.draw(240, strokes, 0, 0);
                     }
                  }
               } catch (Throwable var35) {
                  if (edges != null) {
                     try {
                        edges.close();
                     } catch (Throwable var32) {
                        var35.addSuppressed(var32);
                     }
                  }

                  throw var35;
               }

               if (edges != null) {
                  edges.close();
               }

               try {
                  edges = encoder.createRenderPass(() -> "Clover casting book auras", color, Optional.empty());

                  try {
                     edges.setPipeline(PIPELINE);
                     edges.bindTexture("SceneDepth", depth, nearest);

                     for (int ix = 0; ix < books.size(); ix++) {
                        CloverBookAura.Frame f = books.get(ix);
                        drawn.put(f.pose.entityId(), f.pose);
                        if (f.element >= 0 && !f.pose.foilOnly()) {
                           edges.enableScissor(f.bounds.x, f.bounds.y, f.bounds.width, f.bounds.height);
                           edges.setUniform("CloverBookAura", slices[ix]);
                           edges.draw(3, 1, 0, 0);
                        }
                     }
                  } catch (Throwable var33) {
                     if (edges != null) {
                        try {
                           edges.close();
                        } catch (Throwable var31) {
                           var33.addSuppressed(var31);
                        }
                     }

                     throw var33;
                  }

                  if (edges != null) {
                     edges.close();
                  }
               } finally {
                  uniforms.endFrame();
               }

               if (probe != null) {
                  probe.after().run();
               }

               return;
            }
         } catch (RuntimeException var36) {
            close();
            disabled = true;
            BlockClover.LOGGER.error("Casting book aura failed to draw; it will retry on resource or world reload", var36);
            return;
         } finally {
            pending.clear();
         }
      }
   }

   @Nullable
   private static CloverBookAura.Frame frame(CloverBookAuraPose pose, Matrix4fc clip, Matrix4fc inverseClip, int width, int height, boolean zeroToOne) {
      List<List<Vector3f>> surfaces = pose.surfaces();
      int element = CloverBookAuraRules.index(pose.element());
      if ((element >= 0 || pose.element().equals("chain")) && surfaces.size() >= 2 && pose.strength() > 0.0F) {
         float heightWorld = surfaces.getFirst().getFirst().distance((Vector3fc)surfaces.getFirst().get(3));
         if (!(heightWorld > 1.0E-4F)) {
            return null;
         } else {
            CloverBookAura.ProjectionBounds book = new CloverBookAura.ProjectionBounds(clip);
            CloverBookAura.ProjectionBounds air = new CloverBookAura.ProjectionBounds(clip);
            ArrayList<Matrix4f> planes = new ArrayList<>(surfaces.size());
            ArrayList<Matrix4f> bases = new ArrayList<>(surfaces.size());
            Vector3f leafMin = new Vector3f(Float.POSITIVE_INFINITY);
            Vector3f leafMax = new Vector3f(Float.NEGATIVE_INFINITY);
            Vector3f backNormal = null;

            for (int i = 0; i < Math.min(surfaces.size(), 10); i++) {
               List<Vector3f> corners = surfaces.get(i);
               Vector3f top = corners.getFirst();
               Vector3f foot = corners.get(3);
               Vector3f origin = new Vector3f(top).lerp(foot, 0.5F);
               Vector3f right = new Vector3f((Vector3fc)corners.get(1)).sub(top);
               Vector3f up = new Vector3f(top).sub(foot);
               Vector3f normal = right.cross(up, new Vector3f());
               if (normal.lengthSquared() < 1.0E-12F) {
                  if (i < 2) {
                     return null;
                  }
               } else {
                  normal.normalize(up.length());
                  if (i < 2) {
                     if (normal.dot(new Vector3f((Vector3fc)surfaces.get(1 - i).get(1)).sub(origin)) < 0.0F) {
                        normal.negate();
                     }

                     if (i == 0) {
                        backNormal = normal;
                     }
                  } else if (normal.dot(backNormal) < 0.0F) {
                     normal.negate();
                  }

                  Matrix4f basis = new Matrix4f()
                     .set(right.x, right.y, right.z, 0.0F, up.x, up.y, up.z, 0.0F, normal.x, normal.y, normal.z, 0.0F, origin.x, origin.y, origin.z, 1.0F);

                  for (Vector3f point : corners) {
                     book.include(point);
                     if (i >= 2) {
                        leafMin.min(point);
                        leafMax.max(point);
                     }
                  }

                  if (i < 2) {
                     air.includeBox(DOMAIN_MIN, DOMAIN_MAX, basis);
                  }

                  bases.add(new Matrix4f(basis));
                  planes.add(basis.invert());
               }
            }

            if (planes.size() > 2) {
               float padding = 0.42F * heightWorld;
               leafMin.sub(padding, padding, padding);
               leafMax.add(padding, padding, padding);
               air.includeBox(leafMin, leafMax, IDENTITY);
            } else {
               leafMin.zero();
               leafMax.zero();
            }

            CloverBookAura.Rect bounds = air.pixels(width, height, 2);
            if (bounds.width > 0 && bounds.height > 0) {
               CloverBookAura.Rect ink = book.pixels(width, height, 0);
               float span = Math.max(ink.width, ink.height);
               float k = Math.clamp((span - 22.0F) / 83.0F, 0.0F, 1.0F);
               float gain = 1.0F + 0.45F * (1.0F - k * k * (3.0F - 2.0F * k));
               return new CloverBookAura.Frame(
                  pose,
                  clip,
                  inverseClip,
                  planes,
                  bases,
                  leafMin,
                  leafMax,
                  1.0F / heightWorld,
                  span,
                  gain,
                  element,
                  width,
                  height,
                  zeroToOne,
                  bounds,
                  (double)surfaces.getFirst().getFirst().lengthSquared()
               );
            } else {
               return null;
            }
         }
      } else {
         return null;
      }
   }

   private record Frame(
      CloverBookAuraPose pose,
      Matrix4fc clip,
      Matrix4fc inverseClip,
      List<Matrix4f> planes,
      List<Matrix4f> bases,
      Vector3f leafMin,
      Vector3f leafMax,
      float invHeight,
      float span,
      float distanceGain,
      int element,
      int width,
      int height,
      boolean zeroToOne,
      CloverBookAura.Rect bounds,
      double distanceSquared
   ) implements DynamicUniform {
      public void write(ByteBuffer destination) {
         Std140Builder data = Std140Builder.intoBuffer(destination).putMat4f(this.clip).putMat4f(this.inverseClip);

         for (int i = 0; i < 10; i++) {
            data.putMat4f(i < this.planes.size() ? (Matrix4fc)this.planes.get(i) : CloverBookAura.IDENTITY);
         }

         data.putVec4(this.leafMin.x, this.leafMin.y, this.leafMin.z, this.zeroToOne ? 1.0F : 0.0F);
         data.putVec4(this.leafMax.x, this.leafMax.y, this.leafMax.z, this.span);
         data.putVec4(this.pose.tick(), this.element, this.pose.strength(), this.invHeight);
         data.putVec4(this.distanceGain, this.planes.size() - 2, this.width, this.height);
         if ("wind".equals(this.pose.element())) {
            Map<String, Double> beats = this.pose.edgeBeats();
            if (beats == null) {
               beats = CloverCastTable.get().cast("yuno_wind_blades_shower").beats();
            }

            data.putVec4(beats.get("glow").floatValue(), beats.get("travel").floatValue(), this.pose.chargeTick(), 0.0F);
         } else {
            data.putVec4(0.0F, 0.0F, 0.0F, 0.0F);
         }

         data.putVec4(CloverBookAura.rayEye.x, CloverBookAura.rayEye.y, CloverBookAura.rayEye.z, 1.0F);

         for (int i = 0; i < 10; i++) {
            data.putMat4f(i < this.bases.size() ? (Matrix4fc)this.bases.get(i) : CloverBookAura.IDENTITY);
         }
      }
   }

   private record PixelProbe(int holderId, Runnable before, Runnable after) {
   }

   private static final class ProjectionBounds {
      final Matrix4fc clip;
      final Vector4f projected = new Vector4f();
      float left = Float.POSITIVE_INFINITY;
      float bottom = Float.POSITIVE_INFINITY;
      float right = Float.NEGATIVE_INFINITY;
      float top = Float.NEGATIVE_INFINITY;
      boolean inFront;
      boolean crossesEye;

      ProjectionBounds(Matrix4fc clip) {
         this.clip = clip;
      }

      void include(Vector3f p) {
         this.clip.transform(this.projected.set(p, 1.0F));
         if (this.projected.w < 0.05F) {
            this.crossesEye = true;
         } else {
            this.inFront = true;
            float x = this.projected.x / this.projected.w;
            float y = this.projected.y / this.projected.w;
            this.left = Math.min(this.left, x);
            this.right = Math.max(this.right, x);
            this.bottom = Math.min(this.bottom, y);
            this.top = Math.max(this.top, y);
         }
      }

      void includeBox(Vector3f min, Vector3f max, Matrix4fc basis) {
         Vector3f p = new Vector3f();

         for (int corner = 0; corner < 8; corner++) {
            p.set((corner & 1) == 0 ? min.x : max.x, (corner & 2) == 0 ? min.y : max.y, (corner & 4) == 0 ? min.z : max.z);
            this.include(basis.transformPosition(p));
         }
      }

      CloverBookAura.Rect pixels(int width, int height, int pad) {
         if (!this.inFront) {
            return new CloverBookAura.Rect(0, 0, 0, 0);
         } else if (this.crossesEye) {
            return new CloverBookAura.Rect(0, 0, width, height);
         } else {
            int x = Math.clamp((long)((int)Math.floor((this.left + 1.0F) * 0.5 * width) - pad), 0, width);
            int y = Math.clamp((long)((int)Math.floor((this.bottom + 1.0F) * 0.5 * height) - pad), 0, height);
            int endX = Math.clamp((long)((int)Math.ceil((this.right + 1.0F) * 0.5 * width) + pad), 0, width);
            int endY = Math.clamp((long)((int)Math.ceil((this.top + 1.0F) * 0.5 * height) + pad), 0, height);
            return new CloverBookAura.Rect(x, y, endX - x, endY - y);
         }
      }
   }

   private record Rect(int x, int y, int width, int height) {
   }
}
