package com.blockclover.client.light;

import com.blockclover.BlockClover;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.opengl.FrameBufferCache;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.MethodHandles.Lookup;
import net.neoforged.fml.ModList;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;

final class IrisDhDepthSurface {
   private static final FrameBufferCache BORROWED = new FrameBufferCache();
   private static boolean resolved;
   private static boolean unavailable;
   @Nullable
   private static MethodHandle getPipelineManager;
   @Nullable
   private static MethodHandle getPipelineNullable;
   @Nullable
   private static Class<?> irisPipelineClass;
   @Nullable
   private static MethodHandle getDhCompat;
   @Nullable
   private static MethodHandle dhHasRenderingEnabled;
   @Nullable
   private static MethodHandle dhGetDepthTex;
   @Nullable
   private IrisDhDepthSurface.BorrowedDepthTexture texture;
   @Nullable
   private GpuTextureView view;
   private int cachedExpectedWidth = -1;
   private int cachedExpectedHeight = -1;

   @Nullable
   GpuTextureView current(int expectedWidth, int expectedHeight) {
      if (!resolve()) {
         return null;
      } else {
         try {
            if (!(boolean)dhHasRenderingEnabled.invokeExact()) {
               return null;
            } else {
               Object manager = (Object)getPipelineManager.invoke();
               if (manager == null) {
                  return null;
               } else {
                  Object pipeline = (Object)getPipelineNullable.invoke((Object)manager);
                  if (pipeline != null && irisPipelineClass.isInstance(pipeline)) {
                     Object dhCompat = (Object)getDhCompat.invoke((Object)pipeline);
                     if (dhCompat == null) {
                        return null;
                     } else {
                        int glId = (int)dhGetDepthTex.invoke((Object)dhCompat);
                        if (glId <= 0) {
                           return null;
                        } else if (this.texture != null
                           && this.view != null
                           && this.texture.glId() == glId
                           && this.cachedExpectedWidth == expectedWidth
                           && this.cachedExpectedHeight == expectedHeight) {
                           return this.view;
                        } else {
                           int prevBinding = GL11.glGetInteger(32873);

                           int w;
                           int h;
                           int internalFormat;
                           try {
                              GL11.glBindTexture(3553, glId);
                              w = GL11.glGetTexLevelParameteri(3553, 0, 4096);
                              h = GL11.glGetTexLevelParameteri(3553, 0, 4097);
                              internalFormat = GL11.glGetTexLevelParameteri(3553, 0, 4099);
                           } finally {
                              GL11.glBindTexture(3553, prevBinding);
                           }

                           if (w > 0 && h > 0) {
                              GpuFormat gpuFormat = mapDepthFormat(internalFormat);
                              if (gpuFormat == null) {
                                 return null;
                              } else {
                                 if (this.texture == null
                                    || this.texture.glId() != glId
                                    || this.texture.getWidth(0) != w
                                    || this.texture.getHeight(0) != h
                                    || this.texture.getFormat() != gpuFormat) {
                                    this.close();
                                    this.texture = new IrisDhDepthSurface.BorrowedDepthTexture(glId, w, h, gpuFormat);
                                    this.view = RenderSystem.getDevice().createTextureView(this.texture);
                                 }

                                 this.cachedExpectedWidth = expectedWidth;
                                 this.cachedExpectedHeight = expectedHeight;
                                 return this.view;
                              }
                           } else {
                              return null;
                           }
                        }
                     }
                  } else {
                     return null;
                  }
               }
            }
         } catch (Throwable var15) {
            if (!unavailable) {
               unavailable = true;
               BlockClover.LOGGER.warn("Adaptive Sight: Distant Horizons depth mask unavailable; falling back to MC depth only", var15);
            }

            this.close();
            return null;
         }
      }
   }

   @Nullable
   private static GpuFormat mapDepthFormat(int glInternalFormat) {
      return switch (glInternalFormat) {
         case 6402, 33190, 33191, 35056 -> GpuFormat.D24_UNORM_S8_UINT;
         case 33189 -> GpuFormat.D16_UNORM;
         case 36012 -> GpuFormat.D32_FLOAT;
         case 36013 -> GpuFormat.D32_FLOAT_S8_UINT;
         default -> null;
      };
   }

   private static boolean resolve() {
      if (unavailable) {
         return false;
      } else if (resolved) {
         return true;
      } else {
         resolved = true;
         if (!ModList.get().isLoaded("iris")) {
            unavailable = true;
            return false;
         } else {
            try {
               Lookup lookup = MethodHandles.publicLookup();
               Class<?> irisClass = Class.forName("net.irisshaders.iris.Iris");
               Class<?> managerClass = Class.forName("net.irisshaders.iris.pipeline.PipelineManager");
               irisPipelineClass = Class.forName("net.irisshaders.iris.pipeline.IrisRenderingPipeline");
               Class<?> dhCompatClass = Class.forName("net.irisshaders.iris.compat.dh.DHCompat");
               getPipelineManager = lookup.unreflect(irisClass.getMethod("getPipelineManager"));
               getPipelineNullable = lookup.unreflect(managerClass.getMethod("getPipelineNullable"));
               getDhCompat = lookup.unreflect(irisPipelineClass.getMethod("getDHCompat"));
               dhHasRenderingEnabled = lookup.findStatic(dhCompatClass, "hasRenderingEnabled", MethodType.methodType(boolean.class));
               dhGetDepthTex = lookup.unreflect(dhCompatClass.getMethod("getDepthTex"));
               return true;
            } catch (Throwable var4) {
               unavailable = true;
               BlockClover.LOGGER.info("Adaptive Sight: Iris/DH depth bridge not active ({}); using MC depth only", var4.getClass().getSimpleName());
               return false;
            }
         }
      }
   }

   void close() {
      if (this.view != null) {
         GpuTextureView oldView = this.view;
         RenderSystem.queueFencedTask(oldView::close);
      }

      this.view = null;
      this.texture = null;
   }

   private static final class BorrowedDepthTexture extends GlTexture {
      BorrowedDepthTexture(int id, int w, int h, GpuFormat format) {
         super(4, "Iris DH depth (borrowed)", format, w, h, 1, 1, id, IrisDhDepthSurface.BORROWED);
      }

      public void close() {
      }
   }
}
