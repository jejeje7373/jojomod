package com.blockclover.client.appearance;

import com.blockclover.BlockClover;
import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CharacterStyle;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceCompose;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.CloverLookComposer;
import com.blockclover.appearance.CloverPng;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Util;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import org.jspecify.annotations.Nullable;

public final class AppearanceTextures {
   public static final int MAX_LOOKS = 64;
   public static final int MAX_IMAGES = 24;
   private static final Map<String, CharacterStyle> STYLES = new HashMap<>();
   private static final Map<AppearanceTextures.LookKey, AppearanceTextures.ComposedLook> LOOKS = new LinkedHashMap<>(16, 0.75F, true);
   private static final Map<String, CloverLookComposer.Texture> TEXTURES = new HashMap<>();
   private static final Map<String, CompletableFuture<CloverLookComposer.Texture>> PENDING = new HashMap<>();
   private static final Map<AppearanceTextures.LookKey, AppearanceTextures.PendingLook> PENDING_LOOKS = new HashMap<>();
   private static final Map<String, CloverPng.Image> IMAGES = new ConcurrentHashMap<>();
   private static final Map<String, JsonObject> JSON = new ConcurrentHashMap<>();
   private static final List<Consumer<Set<String>>> RELEASE_LISTENERS = new ArrayList<>();
   private static int generation;
   private static int composedSinceClear;
   private static int sharedSinceClear;

   private AppearanceTextures() {
   }

   @Nullable
   public static CharacterStyle loadedStyle(String variant) {
      return STYLES.get(variant);
   }

   public static int generation() {
      return generation;
   }

   public static boolean hasTexture(String key) {
      return TEXTURES.containsKey(key);
   }

   public static void addReleaseListener(Consumer<Set<String>> listener) {
      RELEASE_LISTENERS.add(listener);
   }

   public static AppearanceTextures.ComposedLook look(CloverAppearance appearance) {
      return look(AppearanceCatalog.get().defaultVariant(), appearance);
   }

   public static AppearanceTextures.ComposedLook look(String variant, CloverAppearance appearance) {
      CloverAppearance effective = CloverAppearanceRules.effective(appearance);
      if (appearance.shopCut()) {
         effective = effective.withShopCut();
      }

      AppearanceTextures.LookKey lookKey = new AppearanceTextures.LookKey(variant, effective);
      AppearanceTextures.ComposedLook cached = LOOKS.get(lookKey);
      if (cached != null) {
         return cached;
      } else {
         CharacterStyle style;
         try {
            style = style(variant);
         } catch (RuntimeException | IOException var13) {
            return styleError(variant, effective, var13);
         }

         Map<String, String> record = effective.choices();
         List<CloverLookComposer.Texture> textures = new ArrayList<>();
         List<String> keys = new ArrayList<>();

         for (CharacterStyle.TextureDef def : style.textures(record, effective.shopCut())) {
            String key = CloverLookComposer.key(style, def, record);
            CloverLookComposer.Texture texture = TEXTURES.get(key);
            if (texture == null) {
               texture = CloverLookComposer.compose(style, def, record, source(variant));
               keep(variant, def.id(), key, texture);
            } else {
               sharedSinceClear++;
            }

            textures.add(texture);
            keys.add(key);
         }

         return store(lookKey, textures, keys);
      }
   }

   @Nullable
   public static AppearanceTextures.ComposedLook request(String variant, CloverAppearance effective) {
      AppearanceTextures.LookKey lookKey = new AppearanceTextures.LookKey(variant, effective);
      AppearanceTextures.ComposedLook cached = LOOKS.get(lookKey);
      if (cached != null) {
         return cached;
      } else {
         AppearanceTextures.PendingLook pending = PENDING_LOOKS.get(lookKey);
         if (pending == null) {
            CharacterStyle style;
            try {
               style = style(variant);
            } catch (RuntimeException | IOException var9) {
               return styleError(variant, effective, var9);
            }

            pending = start(variant, style, effective);
            PENDING_LOOKS.put(lookKey, pending);
         }

         if (!pending.done()) {
            return null;
         } else {
            PENDING_LOOKS.remove(lookKey);
            if (pending.generation() != generation) {
               return null;
            } else {
               List<CloverLookComposer.Texture> textures = new ArrayList<>();

               for (int i = 0; i < pending.keys().size(); i++) {
                  String key = pending.keys().get(i);
                  CloverLookComposer.Texture texture = TEXTURES.get(key);
                  if (texture == null) {
                     texture = finished(variant, pending.style(), key, pending.futures().get(i));
                     keep(variant, idOf(key), key, texture);
                  } else {
                     sharedSinceClear++;
                  }

                  PENDING.remove(key);
                  textures.add(texture);
               }

               return store(lookKey, textures, pending.keys());
            }
         }
      }
   }

   private static AppearanceTextures.PendingLook start(String variant, CharacterStyle style, CloverAppearance effective) {
      Map<String, String> record = effective.choices();
      List<String> keys = new ArrayList<>();
      List<CompletableFuture<CloverLookComposer.Texture>> futures = new ArrayList<>();
      int startedFor = generation;

      for (CharacterStyle.TextureDef def : style.textures(record, effective.shopCut())) {
         String key = CloverLookComposer.key(style, def, record);
         CloverLookComposer.Texture done = TEXTURES.get(key);
         CompletableFuture<CloverLookComposer.Texture> future;
         if (done != null) {
            future = CompletableFuture.completedFuture(done);
         } else {
            future = PENDING.get(key);
            if (future == null) {
               CloverLookComposer.Source source = source(variant);
               future = CompletableFuture.supplyAsync(() -> CloverLookComposer.compose(style, def, record, source), Util.backgroundExecutor());
               PENDING.put(key, future);
            }
         }

         keys.add(key);
         futures.add(future);
      }

      return new AppearanceTextures.PendingLook(startedFor, style, keys, futures);
   }

   private static CloverLookComposer.Texture finished(String variant, CharacterStyle style, String key, CompletableFuture<CloverLookComposer.Texture> future) {
      try {
         return future.join();
      } catch (RuntimeException var6) {
         int size = 64 * style.density();
         return new CloverLookComposer.Texture(idOf(key), "?", size, size, CloverAppearanceCompose.errorPattern(size, size), List.of(variant + ": " + var6));
      }
   }

   private static String idOf(String key) {
      String[] parts = key.split("[|]", 3);
      return parts.length > 1 ? parts[1] : key;
   }

   private static void keep(String variant, String id, String key, CloverLookComposer.Texture texture) {
      TEXTURES.put(key, texture);
      composedSinceClear++;
      if (texture.failed()) {
         BlockClover.LOGGER.error("Appearance: {} {} failed: {}", new Object[]{variant, id, texture.errors()});
      }
   }

   private static AppearanceTextures.ComposedLook store(AppearanceTextures.LookKey lookKey, List<CloverLookComposer.Texture> textures, List<String> keys) {
      List<String> errors = new ArrayList<>();

      for (CloverLookComposer.Texture texture : textures) {
         errors.addAll(texture.errors());
      }

      AppearanceTextures.ComposedLook look = new AppearanceTextures.ComposedLook(lookKey.variant(), lookKey.appearance(), textures, keys, errors);
      LOOKS.put(lookKey, look);
      evict();
      return look;
   }

   private static AppearanceTextures.ComposedLook styleError(String variant, CloverAppearance effective, Exception exception) {
      String error = "style " + variant + ": " + exception.getMessage();
      BlockClover.LOGGER.error("Appearance: {}", error);
      return new AppearanceTextures.ComposedLook(variant, effective, List.of(), List.of(), List.of(error));
   }

   private static void evict() {
      Iterator<AppearanceTextures.LookKey> eldest = LOOKS.keySet().iterator();

      while (LOOKS.size() > 64 && eldest.hasNext()) {
         eldest.next();
         eldest.remove();
      }

      Set<String> used = new HashSet<>();

      for (AppearanceTextures.ComposedLook look : LOOKS.values()) {
         used.addAll(look.keys());
      }

      for (AppearanceTextures.PendingLook pending : PENDING_LOOKS.values()) {
         used.addAll(pending.keys());
      }

      Set<String> released = new HashSet<>(TEXTURES.keySet());
      released.removeAll(used);
      if (!released.isEmpty()) {
         TEXTURES.keySet().removeAll(released);
         notifyReleased(released);
      }
   }

   private static void notifyReleased(Set<String> keys) {
      for (Consumer<Set<String>> listener : RELEASE_LISTENERS) {
         try {
            listener.accept(keys);
         } catch (RuntimeException var4) {
            BlockClover.LOGGER.error("Appearance: a texture release listener failed", var4);
         }
      }
   }

   public static void clear() {
      Set<String> released = new HashSet<>(TEXTURES.keySet());
      generation++;
      STYLES.clear();
      LOOKS.clear();
      TEXTURES.clear();
      PENDING.clear();
      PENDING_LOOKS.clear();
      IMAGES.clear();
      JSON.clear();
      composedSinceClear = 0;
      sharedSinceClear = 0;
      notifyReleased(released);
   }

   public static AppearanceTextures.Stats stats() {
      long bytes = 0L;

      for (CloverLookComposer.Texture texture : TEXTURES.values()) {
         bytes += texture.bytes();
      }

      return new AppearanceTextures.Stats(LOOKS.size(), TEXTURES.size(), bytes, IMAGES.size(), PENDING.size(), composedSinceClear, sharedSinceClear);
   }

   static void registerReloadListener(AddClientReloadListenersEvent event) {
      event.addListener(BlockClover.id("appearance_textures"), (ResourceManagerReloadListener)manager -> clear());
   }

   private static CharacterStyle style(String variant) throws IOException {
      CharacterStyle style = STYLES.get(variant);
      if (style == null) {
         if (!AppearanceCatalog.get().variants().contains(variant)) {
            throw new IOException("not an exported variant (catalog: " + AppearanceCatalog.get().variants() + ")");
         }

         style = CharacterStyle.parse(readJson(variant, "style.json"));
         STYLES.put(variant, style);
      }

      return style;
   }

   private static CloverLookComposer.Source source(final String variant) {
      return new CloverLookComposer.Source() {
         @Override
         public CloverPng.Image png(String path) throws IOException {
            String key = variant + "/" + path;
            CloverPng.Image image = AppearanceTextures.IMAGES.get(key);
            if (image == null) {
               image = CloverPng.decode(AppearanceTextures.read(variant, path));
               if (AppearanceTextures.IMAGES.size() >= 24) {
                  AppearanceTextures.IMAGES.clear();
               }

               AppearanceTextures.IMAGES.put(key, image);
            }

            return image;
         }

         @Override
         public JsonObject json(String path) throws IOException {
            return AppearanceTextures.readJson(variant, path);
         }
      };
   }

   public static JsonObject readJson(String variant, String path) throws IOException {
      String key = variant + "/" + path;
      JsonObject json = JSON.get(key);
      if (json == null) {
         json = JsonParser.parseString(new String(read(variant, path), StandardCharsets.UTF_8)).getAsJsonObject();
         JSON.put(key, json);
      }

      return json;
   }

   public static Identifier resourceId(String variant, String path) {
      return BlockClover.id(path.startsWith("shop/") ? path : "character/" + variant + "/" + path);
   }

   private static byte[] read(String variant, String path) throws IOException {
      return readBytes(Minecraft.getInstance().getResourceManager(), variant, path);
   }

   public static byte[] readBytes(ResourceManager resources, String variant, String path) throws IOException {
      Identifier id = resourceId(variant, path);
      Optional<Resource> resource = resources.getResource(id);
      if (resource.isPresent()) {
         byte[] var13;
         try (InputStream in = resource.get().open()) {
            var13 = in.readAllBytes();
         }

         return var13;
      } else if ((variant.equals("d4_atelier_lod1_256") || variant.equals("d4_atelier_lod2_128"))
         && !path.startsWith("shop/")
         && (path.endsWith(".geo.json") || path.endsWith(".png"))) {
         try (InputStream in = AppearanceTextures.class.getResourceAsStream("/assets/blockclover/character/d4_atelier/" + path)) {
            if (in != null) {
               return in.readAllBytes();
            } else {
               throw new IOException("missing resource " + id);
            }
         }
      } else {
         throw new IOException("missing resource " + id);
      }
   }

   public record ComposedLook(String variant, CloverAppearance appearance, List<CloverLookComposer.Texture> textures, List<String> keys, List<String> errors) {
      public ComposedLook(String variant, CloverAppearance appearance, List<CloverLookComposer.Texture> textures, List<String> keys, List<String> errors) {
         textures = List.copyOf(textures);
         keys = List.copyOf(keys);
         errors = List.copyOf(errors);
         this.variant = variant;
         this.appearance = appearance;
         this.textures = textures;
         this.keys = keys;
         this.errors = errors;
      }

      @Nullable
      public CloverLookComposer.Texture body() {
         return this.texture("body");
      }

      @Nullable
      public CloverLookComposer.Texture texture(String id) {
         for (CloverLookComposer.Texture texture : this.textures) {
            if (texture.id().equals(id)) {
               return texture;
            }
         }

         return null;
      }

      public boolean failed() {
         return !this.errors.isEmpty();
      }
   }

   private record LookKey(String variant, CloverAppearance appearance) {
   }

   private record PendingLook(int generation, CharacterStyle style, List<String> keys, List<CompletableFuture<CloverLookComposer.Texture>> futures) {
      boolean done() {
         for (CompletableFuture<CloverLookComposer.Texture> future : this.futures) {
            if (!future.isDone()) {
               return false;
            }
         }

         return true;
      }
   }

   public record Stats(int looks, int textures, long textureBytes, int images, int pending, int composedSinceClear, int sharedSinceClear) {
   }
}
