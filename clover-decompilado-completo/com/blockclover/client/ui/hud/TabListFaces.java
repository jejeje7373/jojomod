package com.blockclover.client.ui.hud;

import com.blockclover.BlockClover;
import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CharacterStyle;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.CloverLookComposer;
import com.blockclover.appearance.CloverPng;
import com.blockclover.appearance.PlayerPortraitKey;
import com.blockclover.appearance.PlayerPortraitRasterizer;
import com.blockclover.client.appearance.AppearanceTextures;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.appearance.ClientPlayerPortraits;
import com.blockclover.client.appearance.PortraitHistory;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

final class TabListFaces {
   private static final int CELL_PX = 48;
   private static final int GRID = 20;
   private static final int ATLAS_PX = 960;
   private static final int ATLAS_SLOTS = 400;
   private static final int MAX_INFLIGHT = 4;
   private static final int MAX_UPLOADS_PER_FRAME = 4;
   private static final int MAX_CACHED_PNGS = 48;
   @Nullable
   private static DynamicTexture atlasTexture;
   @Nullable
   private static Identifier atlasId;
   private static int atlasSequence;
   private static final List<Identifier> RETIRED_TEXTURES = new ArrayList<>();
   @Nullable
   private static ByteBuffer cellScratch;
   private static int dimColour;
   private static final LinkedHashMap<PortraitHistory.CacheKey, TabListFaces.Slot> SLOTS = new LinkedHashMap<>(64, 0.75F, true);
   private static final PortraitHistory<TabListFaces.Slot> HISTORY = new PortraitHistory<>(SLOTS, slot -> slot.real, 400);
   private static final Map<PortraitHistory.CacheKey, TabListFaces.Pending> PENDING = new HashMap<>();
   private static final Map<String, CloverPng.Image> PNG_CACHE = new ConcurrentHashMap<>();
   private static final Map<String, JsonObject> JSON_CACHE = new ConcurrentHashMap<>();
   @Nullable
   private static volatile CharacterStyle cachedStyle;
   private static int nextFreeSlot;
   private static volatile int generation;
   private static int renderFrame = 1;
   private static int drainedFrame;
   private static int uploadsThisFrame;
   private static int scheduled;
   private static int uploaded;
   private static int placeholders;

   private TabListFaces() {
   }

   static TabListLayer.FaceStats stats() {
      return new TabListLayer.FaceStats(SLOTS.size(), scheduled, uploaded, PENDING.size(), placeholders);
   }

   static void register(IEventBus modBus) {
      modBus.addListener(event -> event.addListener(BlockClover.id("tab_list_faces"), (ResourceManagerReloadListener)manager -> clear()));
      NeoForge.EVENT_BUS.addListener(event -> clear());
      NeoForge.EVENT_BUS.addListener(event -> onFrameStart());
   }

   private static void onFrameStart() {
      renderFrame++;
      uploadsThisFrame = 0;
      if (!RETIRED_TEXTURES.isEmpty()) {
         TextureManager manager = Minecraft.getInstance().getTextureManager();

         for (Identifier old : RETIRED_TEXTURES) {
            manager.release(old);
         }

         RETIRED_TEXTURES.clear();
      }
   }

   static void draw(GuiGraphicsExtractor g, @Nullable UUID playerId, @Nullable PlayerPortraitKey overrideKey, int x, int y, int size, int texel, boolean dim) {
      if (size > 0) {
         drainCompleted();
         int targetPx = Math.clamp((long)(size * Math.max(1, texel)), 8, 48);
         PlayerPortraitKey look = overrideKey != null && overrideKey.isValid()
            ? overrideKey
            : (playerId != null ? ClientPlayerPortraits.keyOf(playerId) : PlayerPortraitKey.defaultKey());
         if (look == null || !look.isValid()) {
            look = PlayerPortraitKey.defaultKey();
         }

         PortraitHistory.CacheKey key = new PortraitHistory.CacheKey(look, targetPx);
         TabListFaces.Slot slot = HISTORY.select(playerId, key, ensureSlot(key, playerId));
         if (slot == null || !slot.real) {
            placeholders++;
         }

         if (slot != null && atlasId != null) {
            slot.usedFrame = renderFrame;
            int u = slot.index % 20 * 48;
            int v = slot.index / 20 * 48;
            g.blit(RenderPipelines.GUI_TEXTURED, atlasId, x, y, u, v, size, size, slot.px, slot.px, 960, 960, -1);
         } else {
            g.fill(x, y, x + size, y + size, -15068143);
            int pad = Math.max(1, size / 4);
            g.fill(x + pad, y + pad, x + size - pad, y + size - pad, -1525612);
         }

         if (dim) {
            g.fill(x, y, x + size, y + size, dimColour());
         }
      }
   }

   static void clear() {
      generation++;
      SLOTS.clear();
      HISTORY.clear();
      PENDING.clear();
      PNG_CACHE.clear();
      JSON_CACHE.clear();
      cachedStyle = null;
      nextFreeSlot = 0;
      placeholders = 0;
      uploaded = 0;
      scheduled = 0;
      drainedFrame = 0;
      uploadsThisFrame = 0;
      if (atlasId != null) {
         RETIRED_TEXTURES.add(atlasId);
         atlasId = null;
         atlasTexture = null;
      }

      if (cellScratch != null) {
         MemoryUtil.memFree(cellScratch);
         cellScratch = null;
      }
   }

   static int[] cropHead(int[] bustArgb, int bustPx, int size, boolean tall) {
      int[] crop = TabListRules.headCrop(tall);
      double u = bustPx / 32.0;
      double cx = crop[0] * u;
      double cy = crop[1] * u;
      double cs = crop[2] * u;
      double k = cs / size;
      int[] out = new int[size * size];

      for (int j = 0; j < size; j++) {
         double y0 = cy + j * k;
         double y1 = y0 + k;
         int sy0 = Math.max(0, (int)Math.floor(y0));
         int sy1 = Math.min(bustPx, (int)Math.ceil(y1));

         for (int i = 0; i < size; i++) {
            double x0 = cx + i * k;
            double x1 = x0 + k;
            int sx0 = Math.max(0, (int)Math.floor(x0));
            int sx1 = Math.min(bustPx, (int)Math.ceil(x1));
            double r = 0.0;
            double g = 0.0;
            double b = 0.0;
            double n = 0.0;

            for (int sy = sy0; sy < sy1; sy++) {
               double wy = Math.min(y1, (double)(sy + 1)) - Math.max(y0, (double)sy);
               int rowOff = sy * bustPx;

               for (int sx = sx0; sx < sx1; sx++) {
                  double a = (Math.min(x1, (double)(sx + 1)) - Math.max(x0, (double)sx)) * wy;
                  int argb = bustArgb[rowOff + sx];
                  r += (argb >> 16 & 0xFF) * a;
                  g += (argb >> 8 & 0xFF) * a;
                  b += (argb & 0xFF) * a;
                  n += a;
               }
            }

            if (n > 0.0) {
               int ri = Math.clamp(Math.round(r / n), 0, 255);
               int gi = Math.clamp(Math.round(g / n), 0, 255);
               int bi = Math.clamp(Math.round(b / n), 0, 255);
               out[j * size + i] = 0xFF000000 | ri << 16 | gi << 8 | bi;
            } else {
               out[j * size + i] = 0xFF000000 | StatSheetLayout.pal().band & 16777215;
            }
         }
      }

      return out;
   }

   private static int dimColour() {
      int c = dimColour;
      if (c == 0) {
         c = -1728053248 | StatSheetLayout.pal().band & 16777215;
         dimColour = c;
      }

      return c;
   }

   private static void drainCompleted() {
      if (!PENDING.isEmpty() && drainedFrame != renderFrame) {
         drainedFrame = renderFrame;
         int curGen = generation;
         Iterator<Entry<PortraitHistory.CacheKey, TabListFaces.Pending>> it = PENDING.entrySet().iterator();

         while (it.hasNext()) {
            Entry<PortraitHistory.CacheKey, TabListFaces.Pending> entry = it.next();
            TabListFaces.Pending pending = entry.getValue();
            if (pending.future.isDone()) {
               PortraitHistory.CacheKey key = entry.getKey();
               TabListFaces.Slot slot = SLOTS.get(key);
               if (pending.generation != curGen || slot == null) {
                  it.remove();
               } else if (uploadsThisFrame < 4) {
                  it.remove();

                  try {
                     int[] pixels = pending.future.join();
                     if (pixels != null && pixels.length == key.px() * key.px()) {
                        uploadCell(slot.index, pixels, key.px());
                        uploadsThisFrame++;
                        uploaded++;
                        slot.real = true;
                     }

                     slot.failed = !slot.real;
                  } catch (RuntimeException var7) {
                     BlockClover.LOGGER.warn("Tab face rasterize failed for key {}: {}", key, var7.getMessage());
                     slot.failed = true;
                  }
               }
            }
         }
      }
   }

   @Nullable
   private static TabListFaces.Slot ensureSlot(PortraitHistory.CacheKey key, @Nullable UUID playerId) {
      TabListFaces.Slot slot = SLOTS.get(key);
      if (slot != null) {
         if (!slot.real && !slot.failed) {
            schedule(key);
         }

         return slot;
      } else {
         int index = -1;
         if (nextFreeSlot < 400) {
            index = nextFreeSlot++;
         } else {
            PortraitHistory.CacheKey last = HISTORY.last(playerId);
            Iterator<Entry<PortraitHistory.CacheKey, TabListFaces.Slot>> it = SLOTS.entrySet().iterator();

            while (it.hasNext()) {
               Entry<PortraitHistory.CacheKey, TabListFaces.Slot> candidate = it.next();
               if (candidate.getValue().usedFrame != renderFrame && !candidate.getKey().equals(last)) {
                  index = candidate.getValue().index;
                  it.remove();
                  PENDING.remove(candidate.getKey());
                  break;
               }
            }
         }

         if (index < 0) {
            return null;
         } else {
            slot = new TabListFaces.Slot(index, key.px(), renderFrame);
            SLOTS.put(key, slot);
            int[] ph = cropHead(PlayerPortraitRasterizer.placeholder(key.look(), 32), 32, key.px(), false);
            uploadCell(index, ph, key.px());
            schedule(key);
            return slot;
         }
      }
   }

   private static void ensureAtlas() {
      if (atlasTexture == null || atlasId == null) {
         Identifier next = BlockClover.id("ui/tab_list_faces" + (atlasSequence == 0 ? "" : "_" + atlasSequence));
         atlasSequence++;
         DynamicTexture tex = new DynamicTexture(next.toString(), 960, 960, false);
         NativeImage img = tex.getPixels();
         IntBuffer dst = img.getPixelBytes().order(ByteOrder.nativeOrder()).asIntBuffer();
         int i = 0;

         for (int n = 921600; i < n; i++) {
            dst.put(i, 0);
         }

         tex.upload();
         Minecraft.getInstance().getTextureManager().register(next, tex);
         atlasTexture = tex;
         atlasId = next;
      }
   }

   private static void uploadCell(int index, int[] argb, int px) {
      ensureAtlas();
      DynamicTexture tex = atlasTexture;
      if (tex != null) {
         int sx = index % 20 * 48;
         int sy = index / 20 * 48;
         int bytes = px * px * 4;
         if (cellScratch == null) {
            cellScratch = MemoryUtil.memAlloc(9216);
         }

         cellScratch.clear().limit(bytes);
         IntBuffer sub = cellScratch.order(ByteOrder.nativeOrder()).asIntBuffer();
         NativeImage img = tex.getPixels();
         IntBuffer dst = img.getPixelBytes().order(ByteOrder.nativeOrder()).asIntBuffer();

         for (int y = 0; y < px; y++) {
            int srcRow = y * px;
            int dstRow = (sy + y) * 960 + sx;

            for (int x = 0; x < px; x++) {
               int abgr = ARGB.toABGR(argb[srcRow + x]);
               dst.put(dstRow + x, abgr);
               sub.put(abgr);
            }
         }

         try {
            RenderSystem.getDevice().createCommandEncoder().writeToTexture(tex.getTexture(), cellScratch, 0, 0, sx, sy, px, px);
         } catch (RuntimeException var15) {
            tex.upload();
         }
      }
   }

   private static void schedule(PortraitHistory.CacheKey key) {
      if (!PENDING.containsKey(key) && PENDING.size() < 4) {
         Minecraft mc = Minecraft.getInstance();
         ResourceManager resources = mc.getResourceManager();
         String variant = AppearanceCatalog.get().defaultVariant();
         int gen = generation;
         CompletableFuture<int[]> future = CompletableFuture.supplyAsync(
            () -> rasterizeOffThread(resources, variant, key.look(), key.px(), gen), Util.backgroundExecutor()
         );
         PENDING.put(key, new TabListFaces.Pending(gen, future));
         scheduled++;
      }
   }

   private static int[] rasterizeOffThread(ResourceManager resources, String variant, PlayerPortraitKey key, int targetPx, int gen) {
      try {
         CloverLookComposer.Source source = resourceSource(resources, variant, gen);
         CharacterStyle style = cachedStyle;
         if (style == null) {
            style = CharacterStyle.parse(source.json("style.json"));
            if (gen == generation) {
               cachedStyle = style;
            }
         }

         CloverAppearance appearance = PlayerPortraitKey.unpack(key);
         CloverAppearance effective = CloverAppearanceRules.effective(appearance);
         boolean tall = PlayerPortraitRasterizer.hasTallHeadwear(effective.choices());
         int bustPx = targetPx <= 16 ? 32 : (targetPx <= 32 ? 48 : 64);
         int[] bust = PlayerPortraitRasterizer.rasterize(style, ClientAppearances.playerOutfit(appearance), source, bustPx);
         return cropHead(bust, bustPx, targetPx, tall);
      } catch (RuntimeException | IOException var12) {
         BlockClover.LOGGER.warn("Tab face assets failed for {}: {}", variant, var12.getMessage());
         return null;
      }
   }

   private static CloverLookComposer.Source resourceSource(final ResourceManager resources, final String variant, final int gen) {
      return new CloverLookComposer.Source() {
         @Override
         public CloverPng.Image png(String path) throws IOException {
            String cacheKey = variant + "/" + path;
            CloverPng.Image img = TabListFaces.PNG_CACHE.get(cacheKey);
            if (img == null) {
               img = CloverPng.decode(AppearanceTextures.readBytes(resources, variant, path));
               if (gen == TabListFaces.generation) {
                  if (TabListFaces.PNG_CACHE.size() >= 48) {
                     TabListFaces.PNG_CACHE.clear();
                  }

                  TabListFaces.PNG_CACHE.put(cacheKey, img);
               }
            }

            return img;
         }

         @Override
         public JsonObject json(String path) throws IOException {
            String cacheKey = variant + "/" + path;
            JsonObject obj = TabListFaces.JSON_CACHE.get(cacheKey);
            if (obj == null) {
               obj = JsonParser.parseString(new String(AppearanceTextures.readBytes(resources, variant, path), StandardCharsets.UTF_8)).getAsJsonObject();
               if (gen == TabListFaces.generation) {
                  TabListFaces.JSON_CACHE.put(cacheKey, obj);
               }
            }

            return obj;
         }
      };
   }

   private record Pending(int generation, CompletableFuture<int[]> future) {
   }

   private static final class Slot {
      final int index;
      final int px;
      boolean real;
      boolean failed;
      int usedFrame;

      Slot(int index, int px, int usedFrame) {
         this.index = index;
         this.px = px;
         this.usedFrame = usedFrame;
      }
   }
}
