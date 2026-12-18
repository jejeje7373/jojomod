package com.blockclover.client.character;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CharacterTexturePacking;
import com.blockclover.appearance.CloverLookComposer;
import com.blockclover.appearance.CloverPng;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.rendertype.RenderSetup.OutlineProperty;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

final class CharacterGpuTextures {
   private static final Map<String, CharacterGpuTextures.Gpu> BY_KEY = new HashMap<>();
   private static final List<CharacterGpuTextures.Gpu> RETIRED = new ArrayList<>();
   private static final Map<String, List<String>> DERIVED_SOURCES = new HashMap<>();
   private static final Set<GpuTextureView> VIEWS = Collections.newSetFromMap(new IdentityHashMap<>());
   private static final Deque<Integer> FREE = new ArrayDeque<>();
   private static int nextSlot;
   private static long bytes;
   private static long packedBytes;
   private static int packedCount;

   private CharacterGpuTextures() {
   }

   static CharacterGpuTextures.Gpu get(String key, CloverLookComposer.Texture texture) {
      CharacterGpuTextures.Gpu gpu = BY_KEY.get(key);
      return gpu != null ? gpu : register(key, texture.id(), nativeImage(texture.width(), texture.height(), texture.argb()), 0, false);
   }

   static CharacterGpuTextures.Gpu derived(String source, String suffix, CloverLookComposer.Texture texture) {
      String key = source + "|" + suffix;
      CharacterGpuTextures.Gpu gpu = get(key, texture);
      DERIVED_SOURCES.put(key, List.of(source));
      return gpu;
   }

   static List<CharacterGpuTextures.Gpu> levels(String key, CloverLookComposer.Texture texture) {
      List<CharacterGpuTextures.Gpu> levels = new ArrayList<>();
      levels.add(get(key, texture));

      for (int i = 0; i < texture.mips().size(); i++) {
         String mipKey = key + "|mip" + (i + 1);
         CharacterGpuTextures.Gpu gpu = BY_KEY.get(mipKey);
         if (gpu == null) {
            CloverPng.Image mip = texture.mips().get(i);
            gpu = register(mipKey, texture.id(), nativeImage(mip.width(), mip.height(), mip.argb()), 0, false);
            DERIVED_SOURCES.put(mipKey, List.of(key));
         }

         levels.add(gpu);
      }

      return List.copyOf(levels);
   }

   private static NativeImage nativeImage(int width, int height, int[] argb) {
      NativeImage image = new NativeImage(width, height, false);

      try {
         for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
               image.setPixel(x, y, argb[y * width + x]);
            }
         }

         return image;
      } catch (RuntimeException var6) {
         image.close();
         throw var6;
      }
   }

   static CharacterGpuTextures.Gpu getPacked(String key, List<String> sourceKeys, List<CloverLookComposer.Texture> layers, CharacterTexturePacking.Page page) {
      CharacterGpuTextures.Gpu gpu = BY_KEY.get(key);
      if (gpu != null) {
         return gpu;
      } else {
         NativeImage image = new NativeImage(page.width(), page.height(), true);

         try {
            page.pack(layers, image::setPixel);
         } catch (RuntimeException var7) {
            image.close();
            throw var7;
         }

         CharacterGpuTextures.Gpu packed = register(key, "packed", image, layers.size(), true);
         DERIVED_SOURCES.put(key, List.copyOf(sourceKeys));
         return packed;
      }
   }

   private static CharacterGpuTextures.Gpu register(String key, String label, NativeImage image, int layerTypes, boolean packed) {
      int slot = FREE.isEmpty() ? nextSlot++ : FREE.pop();
      Identifier id = BlockClover.id("character_texture/" + slot);
      long size = 4L * image.getWidth() * image.getHeight();
      CharacterGpuTextures.CharacterTexture texture = new CharacterGpuTextures.CharacterTexture(id + " " + label, image);
      Minecraft.getInstance().getTextureManager().register(id, texture);
      RenderType[] translucent = new RenderType[layerTypes];

      for (int i = 0; i < layerTypes; i++) {
         translucent[i] = RenderType.create(
            "entity_translucent_cull_item_target",
            RenderSetup.builder(RenderPipelines.ENTITY_TRANSLUCENT_CULL)
               .withTexture("Sampler0", id)
               .setOutputTarget(OutputTarget.ITEM_ENTITY_TARGET)
               .useLightmap()
               .useOverlay()
               .affectsCrumbling()
               .sortOnUpload()
               .setOutline(OutlineProperty.AFFECTS_OUTLINE)
               .createRenderSetup()
         );
      }

      CharacterGpuTextures.Gpu gpu = new CharacterGpuTextures.Gpu(
         id,
         texture.getTextureView(),
         RenderTypes.entityCutoutCull(id),
         RenderTypes.entityTranslucentCullItemTarget(id),
         RenderTypes.outline(id),
         CharacterOutline.depthType(id),
         List.of(translucent),
         size,
         packed
      );
      BY_KEY.put(key, gpu);
      VIEWS.add(gpu.view());
      bytes += size;
      if (packed) {
         packedBytes += size;
         packedCount++;
      }

      return gpu;
   }

   static void release(Collection<String> keys) {
      Set<String> drop = new HashSet<>(keys);

      for (Entry<String, List<String>> entry : DERIVED_SOURCES.entrySet()) {
         for (String source : entry.getValue()) {
            if (keys.contains(source)) {
               drop.add(entry.getKey());
               break;
            }
         }
      }

      for (String key : drop) {
         CharacterGpuTextures.Gpu gpu = BY_KEY.remove(key);
         if (gpu != null) {
            dispose(gpu);
         }

         DERIVED_SOURCES.remove(key);
      }
   }

   private static void dispose(CharacterGpuTextures.Gpu gpu) {
      Minecraft.getInstance().getTextureManager().release(gpu.id());
      VIEWS.remove(gpu.view());
      bytes = bytes - gpu.bytes();
      if (gpu.packed()) {
         packedBytes = packedBytes - gpu.bytes();
         packedCount--;
      }

      FREE.push(Integer.parseInt(gpu.id().getPath().substring(gpu.id().getPath().lastIndexOf(47) + 1)));
   }

   static void retireAll() {
      RETIRED.addAll(BY_KEY.values());
      BY_KEY.clear();
      DERIVED_SOURCES.clear();
   }

   static void collectRetired(Collection<CharacterRenderer.CharacterLook> worn) {
      if (!RETIRED.isEmpty()) {
         Set<CharacterGpuTextures.Gpu> live = Collections.newSetFromMap(new IdentityHashMap<>());

         for (CharacterRenderer.CharacterLook look : worn) {
            for (CharacterRenderer.Layer layer : look.layers()) {
               live.add(layer.gpu());
               live.addAll(layer.levels());
               if (layer.scriptGlow() != null) {
                  live.add(layer.scriptGlow());
               }
            }
         }

         RETIRED.removeIf(gpu -> {
            if (live.contains(gpu)) {
               return false;
            } else {
               dispose(gpu);
               return true;
            }
         });
      }
   }

   static boolean isCharacterTexture(GpuTextureView view) {
      return VIEWS.contains(view);
   }

   static int count() {
      return BY_KEY.size() + RETIRED.size();
   }

   static long bytes() {
      return bytes;
   }

   static long packedBytes() {
      return packedBytes;
   }

   static int packedCount() {
      return packedCount;
   }

   private static final class CharacterTexture extends AbstractTexture {
      CharacterTexture(String label, NativeImage image) {
         try {
            GpuDevice device = RenderSystem.getDevice();
            this.texture = device.createTexture(label, 5, GpuFormat.RGBA8_UNORM, image.getWidth(), image.getHeight(), 1, 1);
            this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            this.textureView = device.createTextureView(this.texture);
            device.createCommandEncoder().writeToTexture(this.texture, image);
         } catch (RuntimeException var7) {
            this.releaseTextures();
            throw var7;
         } finally {
            image.close();
         }
      }
   }

   record Gpu(
      Identifier id,
      GpuTextureView view,
      RenderType cutout,
      RenderType translucent,
      RenderType outline,
      RenderType depth,
      List<RenderType> layerTranslucent,
      long bytes,
      boolean packed
   ) {
   }
}
