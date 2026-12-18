package com.blockclover.client.ui;

import com.blockclover.BlockClover;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.ARGB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

@EventBusSubscriber(
   modid = "blockclover",
   value = {Dist.CLIENT}
)
public final class CloverUiTexture {
   private static final List<CloverUiTexture> LIVE = new ArrayList<>();
   private static final List<Identifier> RETIRED = new ArrayList<>();
   @Nullable
   private static ByteBuffer subRectScratch;
   private static int subRectCapacity;
   private final String key;
   private static int generation;
   @Nullable
   private DynamicTexture texture;
   @Nullable
   private Identifier id;
   @Nullable
   private int[] uploaded;
   private int width;
   private int height;
   private int uploads;

   public CloverUiTexture(String key) {
      this.key = key;
      LIVE.add(this);
   }

   public boolean upload(CloverTexelSurface surface) {
      if (surface.w > 0 && surface.h > 0) {
         if (this.texture != null && (surface.w != this.width || surface.h != this.height)) {
            this.retire();
         }

         int[] data = surface.data;
         if (this.texture == null) {
            this.width = surface.w;
            this.height = surface.h;
            Identifier next = BlockClover.id("ui/" + this.key + (generation == 0 ? "" : "_" + generation));
            generation++;
            this.texture = new DynamicTexture(next.toString(), this.width, this.height, false);
            Minecraft.getInstance().getTextureManager().register(next, this.texture);
            this.id = next;
            NativeImage pixels = this.texture.getPixels();
            IntBuffer dst = pixels.getPixelBytes().order(ByteOrder.nativeOrder()).asIntBuffer();
            int i = 0;

            for (int n = data.length; i < n; i++) {
               dst.put(i, ARGB.toABGR(data[i]));
            }

            this.texture.upload();
            if (this.uploaded == null || this.uploaded.length != data.length) {
               this.uploaded = new int[data.length];
            }

            System.arraycopy(data, 0, this.uploaded, 0, data.length);
            this.uploads++;
            return true;
         } else {
            int[] prev = this.uploaded;
            int w = this.width;
            int h = this.height;
            int minX = w;
            int minY = -1;
            int maxX = -1;
            int maxY = -1;
            int y = 0;

            for (int row = 0; y < h; row += w) {
               int first = Arrays.mismatch(data, row, row + w, prev, row, row + w);
               if (first >= 0) {
                  if (minY < 0) {
                     minY = y;
                  }

                  maxY = y;
                  if (first < minX) {
                     minX = first;
                  }

                  int x = w - 1;

                  while (x > maxX && data[row + x] == prev[row + x]) {
                     x--;
                  }

                  if (x > maxX) {
                     maxX = x;
                  }
               }

               y++;
            }

            if (maxY < 0) {
               return false;
            } else {
               y = maxX - minX + 1;
               int dh = maxY - minY + 1;
               NativeImage pixels = this.texture.getPixels();
               IntBuffer dst = pixels.getPixelBytes().order(ByteOrder.nativeOrder()).asIntBuffer();
               if (y == w && dh == h) {
                  System.arraycopy(data, 0, prev, 0, data.length);
                  int i = 0;

                  for (int n = data.length; i < n; i++) {
                     dst.put(i, ARGB.toABGR(data[i]));
                  }

                  this.texture.upload();
               } else {
                  int bytes = y * dh * 4;
                  if (subRectScratch == null || subRectCapacity < bytes) {
                     if (subRectScratch != null) {
                        MemoryUtil.memFree(subRectScratch);
                     }

                     subRectCapacity = Math.max(bytes, subRectCapacity * 2);
                     subRectScratch = MemoryUtil.memAlloc(subRectCapacity);
                  }

                  subRectScratch.clear().limit(bytes);
                  IntBuffer sub = subRectScratch.order(ByteOrder.nativeOrder()).asIntBuffer();

                  for (int yx = minY; yx <= maxY; yx++) {
                     int row = yx * w;
                     System.arraycopy(data, row + minX, prev, row + minX, y);

                     for (int x = minX; x <= maxX; x++) {
                        int abgr = ARGB.toABGR(data[row + x]);
                        dst.put(row + x, abgr);
                        sub.put(abgr);
                     }
                  }

                  try {
                     RenderSystem.getDevice().createCommandEncoder().writeToTexture(this.texture.getTexture(), subRectScratch, 0, 0, minX, minY, y, dh);
                  } catch (RuntimeException var20) {
                     this.texture.upload();
                  }
               }

               this.uploads++;
               return true;
            }
         }
      } else {
         return false;
      }
   }

   @Nullable
   public Identifier id() {
      return this.id;
   }

   public static int totalUploads() {
      int n = 0;

      for (CloverUiTexture t : LIVE) {
         n += t.uploads;
      }

      return n;
   }

   public void draw(GuiGraphicsExtractor g, int x, int y) {
      this.draw(g, x, y, 0, 0, this.width, this.height, -1);
   }

   public void draw(GuiGraphicsExtractor g, int x, int y, int u, int v, int w, int h, int tint) {
      if (this.id != null && this.texture != null && this.texture.getTextureView() != null && !this.texture.getTextureView().isClosed()) {
         g.blit(RenderPipelines.GUI_TEXTURED, this.id, x, y, u, v, w, h, this.width, this.height, tint);
      }
   }

   public void retire() {
      if (this.id != null) {
         RETIRED.add(this.id);
      }

      this.id = null;
      this.texture = null;
      this.uploaded = null;
   }

   public void dispose() {
      this.retire();
      LIVE.remove(this);
   }

   private static void retireAll() {
      for (CloverUiTexture t : LIVE) {
         t.retire();
      }

      if (subRectScratch != null) {
         MemoryUtil.memFree(subRectScratch);
         subRectScratch = null;
         subRectCapacity = 0;
      }
   }

   @SubscribeEvent
   static void onFramePre(Pre event) {
      if (!RETIRED.isEmpty()) {
         TextureManager manager = Minecraft.getInstance().getTextureManager();

         for (Identifier old : RETIRED) {
            manager.release(old);
         }

         RETIRED.clear();
      }
   }

   @SubscribeEvent
   static void onLoggingOut(LoggingOut event) {
      retireAll();
   }

   @SubscribeEvent
   static void onReloadListeners(AddClientReloadListenersEvent event) {
      event.addListener(BlockClover.id("ui_textures"), (ResourceManagerReloadListener)manager -> retireAll());
   }
}
