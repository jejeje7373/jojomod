package com.blockclover.client.magic.book;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverGrimoires;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Transparency;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.MipmapGenerator;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

public final class CloverBookTextures extends SimplePreparableReloadListener<Map<Identifier, NativeImage[]>> {
   CloverBookTextures() {
   }

   public static Identifier color(String book) {
      return BlockClover.id("textures/grimoire/" + book + ".png");
   }

   public static Identifier foil(String book) {
      return BlockClover.id("textures/grimoire/" + book + "_glow.png");
   }

   protected Map<Identifier, NativeImage[]> prepare(ResourceManager manager, ProfilerFiller profiler) {
      HashMap<Identifier, NativeImage[]> maps = new HashMap<>();
      ArrayList<CloverGrimoires.Book> books = new ArrayList<>(CloverGrimoires.books());
      books.addAll(CloverGrimoires.npcBooks());

      for (CloverGrimoires.Book book : books) {
         loadPrint(manager, maps, color(book.id()), Integer.MAX_VALUE);
         loadPrint(manager, maps, foil(book.id()), Integer.MAX_VALUE);
      }

      loadPrint(manager, maps, NpcBookBatch.ATLAS, 4);
      return maps;
   }

   private static void loadPrint(ResourceManager manager, Map<Identifier, NativeImage[]> maps, Identifier id, int maxMip) {
      Optional<Resource> resource = manager.getResource(id);
      if (!resource.isEmpty()) {
         try (InputStream stream = resource.get().open()) {
            NativeImage image = NativeImage.read(stream);
            int levels = Math.min(maxMip, Integer.numberOfTrailingZeros(image.getWidth() | image.getHeight()));
            maps.put(id, MipmapGenerator.generateMipLevels(id, new NativeImage[]{image}, levels, MipmapStrategy.MEAN, 0.0F, Transparency.TRANSPARENT));
         } catch (IOException var10) {
            BlockClover.LOGGER.warn("Cannot read grimoire print {}", id, var10);
         }
      }
   }

   protected void apply(Map<Identifier, NativeImage[]> maps, ResourceManager manager, ProfilerFiller profiler) {
      TextureManager textures = Minecraft.getInstance().getTextureManager();

      try {
         maps.forEach((id, levels) -> textures.register(id, new CloverBookTextures.Print(id, levels)));
      } finally {
         maps.values().forEach(levels -> {
            for (NativeImage level : levels) {
               level.close();
            }
         });
      }
   }

   private static final class Print extends AbstractTexture {
      Print(Identifier id, NativeImage[] levels) {
         GpuDevice device = RenderSystem.getDevice();
         NativeImage first = levels[0];
         this.texture = device.createTexture(id::toString, 5, GpuFormat.RGBA8_UNORM, first.getWidth(), first.getHeight(), 1, levels.length);
         CommandEncoder encoder = device.createCommandEncoder();

         for (int i = 0; i < levels.length; i++) {
            encoder.writeToTexture(this.texture, levels[i], i, 0, 0, 0);
         }

         this.textureView = device.createTextureView(this.texture);
         this.sampler = RenderSystem.getSamplerCache()
            .getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.NEAREST, true);
      }
   }
}
