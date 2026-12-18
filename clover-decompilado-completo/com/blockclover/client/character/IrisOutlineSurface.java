package com.blockclover.client.character;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.opengl.FrameBufferCache;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.MethodHandles.Lookup;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Set;
import org.jspecify.annotations.Nullable;

final class IrisOutlineSurface {
   private static final FrameBufferCache BORROWED = new FrameBufferCache();
   private final Object pipeline;
   private final MethodHandle colorTarget;
   private final MethodHandle flipped;
   private final MethodHandle main;
   private final MethodHandle alternate;
   private final MethodHandle width;
   private final MethodHandle height;
   private final MethodHandle format;
   @Nullable
   private GpuTextureView view;
   @Nullable
   private IrisOutlineSurface.BorrowedTexture texture;

   IrisOutlineSurface(Object pipeline) throws ReflectiveOperationException {
      this.pipeline = pipeline;
      Class<?> type = pipeline.getClass();
      Field field = type.getDeclaredField("renderTargets");
      field.setAccessible(true);
      Object targets = field.get(pipeline);
      Lookup lookup = MethodHandles.publicLookup();
      Method getMethod = targets.getClass().getMethod("get", int.class);
      Class<?> target = getMethod.getReturnType();
      this.colorTarget = lookup.unreflect(getMethod).bindTo(targets).asType(MethodType.methodType(Object.class, int.class));
      this.flipped = lookup.unreflect(type.getMethod("getFlippedAfterTranslucent")).bindTo(pipeline).asType(MethodType.methodType(Set.class));
      this.main = lookup.unreflect(target.getMethod("getMainTexture")).asType(MethodType.methodType(int.class, Object.class));
      this.alternate = lookup.unreflect(target.getMethod("getAltTexture")).asType(MethodType.methodType(int.class, Object.class));
      this.width = lookup.unreflect(target.getMethod("getWidth")).asType(MethodType.methodType(int.class, Object.class));
      this.height = lookup.unreflect(target.getMethod("getHeight")).asType(MethodType.methodType(int.class, Object.class));
      this.format = lookup.unreflect(target.getMethod("getInternalFormat")).asType(MethodType.methodType(Enum.class, Object.class));
   }

   boolean belongsTo(Object other) {
      return other == this.pipeline;
   }

   @Nullable
   GpuTextureView current(int w, int h) throws ReflectiveOperationException {
      try {
         Object scene = (Object)this.colorTarget.invokeExact((int)0);
         if (scene != null && (int)this.width.invokeExact((Object)scene) == w && (int)this.height.invokeExact((Object)scene) == h) {
            String useAlternate = (Enum)this.format.invokeExact((Object)scene).name();

            GpuFormat gpuFormat = switch (useAlternate) {
               case "R11F_G11F_B10F" -> GpuFormat.RG11B10_FLOAT;
               case "RGBA16F" -> GpuFormat.RGBA16_FLOAT;
               case "RGBA8", "RGBA" -> GpuFormat.RGBA8_UNORM;
               default -> null;
            };
            if (gpuFormat == null) {
               return null;
            } else {
               boolean useAlternate = (Set)this.flipped.invokeExact().contains(0);
               int id = useAlternate ? (int)this.alternate.invokeExact((Object)scene) : (int)this.main.invokeExact((Object)scene);
               if (this.texture == null
                  || this.texture.glId() != id
                  || this.texture.getWidth(0) != w
                  || this.texture.getHeight(0) != h
                  || this.texture.getFormat() != gpuFormat) {
                  this.close();
                  this.texture = new IrisOutlineSurface.BorrowedTexture(id, w, h, gpuFormat);
                  this.view = RenderSystem.getDevice().createTextureView(this.texture);
               }

               return this.view;
            }
         } else {
            return null;
         }
      } catch (RuntimeException | Error | ReflectiveOperationException var7) {
         throw var7;
      } catch (Throwable var8) {
         throw new RuntimeException(var8);
      }
   }

   void close() {
      if (this.view != null) {
         this.view.close();
      }

      this.view = null;
      this.texture = null;
   }

   private static final class BorrowedTexture extends GlTexture {
      BorrowedTexture(int id, int w, int h, GpuFormat format) {
         super(12, "Iris composite scene colour", format, w, h, 1, 1, id, IrisOutlineSurface.BORROWED);
      }

      public void close() {
      }
   }
}
