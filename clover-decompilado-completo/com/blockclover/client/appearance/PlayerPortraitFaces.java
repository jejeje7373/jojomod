package com.blockclover.client.appearance;

import com.blockclover.BlockClover;
import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CharacterStyle;
import com.blockclover.appearance.CloverLookComposer;
import com.blockclover.appearance.CloverPng;
import com.blockclover.appearance.PlayerPortraitKey;
import com.blockclover.appearance.PlayerPortraitRasterizer;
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

public final class PlayerPortraitFaces {
   public static final int PORTRAIT_PX = 32;
   private static final int CELL_PX = 64;
   private static final int GRID = 16;
   private static final int ATLAS_PX = 1024;
   private static final int ATLAS_SLOTS = 256;
   private static final int MAX_INFLIGHT = 4;
   private static final int MAX_UPLOADS_PER_FRAME = 2;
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
   private static final LinkedHashMap<PortraitHistory.CacheKey, PlayerPortraitFaces.Slot> SLOTS = new LinkedHashMap<>(32, 0.75F, true);
   private static final PortraitHistory<PlayerPortraitFaces.Slot> HISTORY = new PortraitHistory<>(SLOTS, slot -> slot.real, 256);
   private static final Map<PortraitHistory.CacheKey, PlayerPortraitFaces.Pending> PENDING = new HashMap<>();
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
   private static int placeholders;

   private PlayerPortraitFaces() {
   }

   public static int buildsSinceClear() {
      return scheduled;
   }

   public static int placeholdersSinceClear() {
      return placeholders;
   }

   static void register(IEventBus modBus) {
      modBus.addListener(event -> event.addListener(BlockClover.id("player_portrait_faces"), (ResourceManagerReloadListener)manager -> clear()));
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

   private static int dimColour() {
      int c = dimColour;
      if (c == 0) {
         c = -1728053248 | StatSheetLayout.pal().band & 16777215;
         dimColour = c;
      }

      return c;
   }

   public static void draw(GuiGraphicsExtractor g, UUID playerId, int x, int y, int size, boolean dim) {
      draw(g, playerId, keyOf(playerId), x, y, size, dim);
   }

   public static void drawKey(GuiGraphicsExtractor g, @Nullable PlayerPortraitKey portraitKey, int x, int y, int size, boolean dim) {
      draw(g, null, portraitKey, x, y, size, dim);
   }

   private static void draw(GuiGraphicsExtractor g, @Nullable UUID playerId, @Nullable PlayerPortraitKey portraitKey, int x, int y, int size, boolean dim) {
      if (size > 0) {
         drainCompleted();
         int targetPx = targetPx(g, size);
         PlayerPortraitKey look = portraitKey != null && portraitKey.isValid() ? portraitKey : PlayerPortraitKey.defaultKey();
         PortraitHistory.CacheKey key = new PortraitHistory.CacheKey(look, targetPx);
         PlayerPortraitFaces.Slot slot = HISTORY.select(playerId, key, ensureSlot(key, playerId));
         if (slot == null || !slot.real) {
            placeholders++;
         }

         if (slot != null && atlasId != null) {
            slot.usedFrame = renderFrame;
            int u = slot.index % 16 * 64;
            int v = slot.index / 16 * 64;
            g.blit(RenderPipelines.GUI_TEXTURED, atlasId, x, y, u, v, size, size, slot.px, slot.px, 1024, 1024, -1);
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

   public static PlayerPortraitKey keyOf(UUID playerId) {
      return ClientPlayerPortraits.keyOf(playerId);
   }

   public static boolean ready(@Nullable PlayerPortraitKey portraitKey) {
      if (portraitKey == null) {
         return false;
      } else {
         for (Entry<PortraitHistory.CacheKey, PlayerPortraitFaces.Slot> e : SLOTS.entrySet()) {
            if (e.getKey().look().equals(portraitKey) && e.getValue().real) {
               return true;
            }
         }

         return false;
      }
   }

   public static boolean ready(@Nullable PlayerPortraitKey portraitKey, int px) {
      if (portraitKey == null) {
         return false;
      } else {
         PlayerPortraitFaces.Slot slot = SLOTS.get(new PortraitHistory.CacheKey(portraitKey, Math.clamp((long)px, 8, 64)));
         return slot != null && slot.real;
      }
   }

   public static void clear() {
      generation++;
      SLOTS.clear();
      HISTORY.clear();
      PENDING.clear();
      PNG_CACHE.clear();
      JSON_CACHE.clear();
      cachedStyle = null;
      nextFreeSlot = 0;
      placeholders = 0;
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

   private static int targetPx(GuiGraphicsExtractor g, int size) {
      Minecraft mc = Minecraft.getInstance();
      float scaleX = Math.abs(g.pose().m00());
      int gs = Math.max(1, mc.getWindow().getGuiScale());
      int raw = Math.round(size * (scaleX > 1.0E-4F ? scaleX : 1.0F) * gs);
      return Math.clamp((long)raw, 8, 64);
   }

   private static void drainCompleted() {
      if (!PENDING.isEmpty() && drainedFrame != renderFrame) {
         drainedFrame = renderFrame;
         int curGen = generation;
         Iterator<Entry<PortraitHistory.CacheKey, PlayerPortraitFaces.Pending>> it = PENDING.entrySet().iterator();

         while (it.hasNext()) {
            Entry<PortraitHistory.CacheKey, PlayerPortraitFaces.Pending> entry = it.next();
            PlayerPortraitFaces.Pending pending = entry.getValue();
            if (pending.future.isDone()) {
               PortraitHistory.CacheKey key = entry.getKey();
               PlayerPortraitFaces.Slot slot = SLOTS.get(key);
               if (pending.generation != curGen || slot == null) {
                  it.remove();
               } else if (uploadsThisFrame < 2) {
                  it.remove();

                  try {
                     int[] pixels = pending.future.join();
                     if (pixels != null && pixels.length == key.px() * key.px()) {
                        uploadCell(slot.index, pixels, key.px());
                        slot.real = true;
                        uploadsThisFrame++;
                     }

                     slot.failed = !slot.real;
                  } catch (RuntimeException var7) {
                     BlockClover.LOGGER.warn("Player portrait rasterize failed for key {}: {}", key, var7.getMessage());
                     slot.failed = true;
                  }
               }
            }
         }
      }
   }

   @Nullable
   private static PlayerPortraitFaces.Slot ensureSlot(PortraitHistory.CacheKey key, @Nullable UUID playerId) {
      PlayerPortraitFaces.Slot slot = SLOTS.get(key);
      if (slot != null) {
         if (!slot.real && !slot.failed) {
            schedule(key);
         }

         return slot;
      } else {
         int index = -1;
         if (nextFreeSlot < 256) {
            index = nextFreeSlot++;
         } else {
            PortraitHistory.CacheKey last = HISTORY.last(playerId);
            Iterator<Entry<PortraitHistory.CacheKey, PlayerPortraitFaces.Slot>> it = SLOTS.entrySet().iterator();

            while (it.hasNext()) {
               Entry<PortraitHistory.CacheKey, PlayerPortraitFaces.Slot> candidate = it.next();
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
            slot = new PlayerPortraitFaces.Slot(index, key.px(), renderFrame);
            SLOTS.put(key, slot);
            uploadCell(index, PlayerPortraitRasterizer.placeholder(key.look(), key.px()), key.px());
            schedule(key);
            return slot;
         }
      }
   }

   private static void ensureAtlas() {
      if (atlasTexture == null || atlasId == null) {
         Identifier next = BlockClover.id("ui/player_portraits" + (atlasSequence == 0 ? "" : "_" + atlasSequence));
         atlasSequence++;
         DynamicTexture tex = new DynamicTexture(next.toString(), 1024, 1024, false);
         NativeImage img = tex.getPixels();
         IntBuffer dst = img.getPixelBytes().order(ByteOrder.nativeOrder()).asIntBuffer();
         int i = 0;

         for (int n = 1048576; i < n; i++) {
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
         int sx = index % 16 * 64;
         int sy = index / 16 * 64;
         int bytes = px * px * 4;
         if (cellScratch == null) {
            cellScratch = MemoryUtil.memAlloc(16384);
         }

         cellScratch.clear().limit(bytes);
         IntBuffer sub = cellScratch.order(ByteOrder.nativeOrder()).asIntBuffer();
         NativeImage img = tex.getPixels();
         IntBuffer dst = img.getPixelBytes().order(ByteOrder.nativeOrder()).asIntBuffer();

         for (int y = 0; y < px; y++) {
            int srcRow = y * px;
            int dstRow = (sy + y) * 1024 + sx;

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
         PENDING.put(key, new PlayerPortraitFaces.Pending(gen, future));
         scheduled++;
      }
   }

   private static int[] rasterizeOffThread(ResourceManager resources, String variant, PlayerPortraitKey key, int px, int gen) {
      try {
         CloverLookComposer.Source source = resourceSource(resources, variant, gen);
         CharacterStyle style = cachedStyle;
         if (style == null) {
            style = CharacterStyle.parse(source.json("style.json"));
            if (gen == generation) {
               cachedStyle = style;
            }
         }

         return PlayerPortraitRasterizer.rasterize(style, ClientAppearances.playerOutfit(PlayerPortraitKey.unpack(key)), source, px);
      } catch (RuntimeException | IOException var7) {
         BlockClover.LOGGER.warn("Player portrait assets failed for {}: {}", variant, var7.getMessage());
         return null;
      }
   }

   private static CloverLookComposer.Source resourceSource(final ResourceManager resources, final String variant, final int gen) {
      return new CloverLookComposer.Source() {
         @Override
         public CloverPng.Image png(String path) throws IOException {
            String cacheKey = variant + "/" + path;
            CloverPng.Image img = PlayerPortraitFaces.PNG_CACHE.get(cacheKey);
            if (img == null) {
               img = CloverPng.decode(AppearanceTextures.readBytes(resources, variant, path));
               if (gen == PlayerPortraitFaces.generation) {
                  if (PlayerPortraitFaces.PNG_CACHE.size() >= 48) {
                     PlayerPortraitFaces.PNG_CACHE.clear();
                  }

                  PlayerPortraitFaces.PNG_CACHE.put(cacheKey, img);
               }
            }

            return img;
         }

         @Override
         public JsonObject json(String path) throws IOException {
            String cacheKey = variant + "/" + path;
            JsonObject obj = PlayerPortraitFaces.JSON_CACHE.get(cacheKey);
            if (obj == null) {
               obj = JsonParser.parseString(new String(AppearanceTextures.readBytes(resources, variant, path), StandardCharsets.UTF_8)).getAsJsonObject();
               if (gen == PlayerPortraitFaces.generation) {
                  PlayerPortraitFaces.JSON_CACHE.put(cacheKey, obj);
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
