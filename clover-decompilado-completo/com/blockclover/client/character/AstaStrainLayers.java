package com.blockclover.client.character;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverGeoMesh;
import com.blockclover.appearance.CloverLookComposer;
import com.blockclover.client.appearance.AppearanceTextures;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import org.jspecify.annotations.Nullable;

final class AstaStrainLayers {
   private static final Map<String, CompletableFuture<AstaStrainLayers.Prepared>> PENDING = new HashMap<>();
   private static final Map<String, AstaStrainLayers.Models> READY = new HashMap<>();
   private static final Set<String> FAILED = new HashSet<>();

   private AstaStrainLayers() {
   }

   @Nullable
   static AstaStrainLayers.Models get(CharacterRenderer.CharacterLook look, String variant, CharacterRenderer.Layer source) {
      if (!source.id().equals("body") && !source.id().equals("outfit")) {
         return null;
      } else {
         String key = source.key();
         AstaStrainLayers.Models ready = READY.get(key);
         if (ready == null && !FAILED.contains(key)) {
            CompletableFuture<AstaStrainLayers.Prepared> future = PENDING.get(key);
            if (future == null) {
               AppearanceTextures.ComposedLook composed = AppearanceTextures.request(variant, look.appearance());
               if (composed == null) {
                  return null;
               } else {
                  int i = composed.keys().indexOf(key);
                  if (i < 0) {
                     return null;
                  } else {
                     CloverLookComposer.Texture texture = composed.textures().get(i);
                     PENDING.put(key, CompletableFuture.supplyAsync(() -> prepare(variant, texture)));
                     return null;
                  }
               }
            } else if (!future.isDone()) {
               return null;
            } else {
               PENDING.remove(key);

               try {
                  AstaStrainLayers.Prepared p = future.join();
                  ready = new AstaStrainLayers.Models(p.ordinary, p.swollen, CharacterGpuTextures.derived(key, "asta_strain", p.atlas));
                  READY.put(key, ready);
                  return ready;
               } catch (CompletionException var9) {
                  FAILED.add(key);
                  BlockClover.LOGGER.error("Preparing Demon-Slayer strained appearance {}", key, var9);
                  return null;
               }
            }
         } else {
            return ready;
         }
      }
   }

   private static AstaStrainLayers.Prepared prepare(String variant, CloverLookComposer.Texture texture) {
      try {
         CloverGeoMesh.Mesh mesh = CloverGeoMesh.build(AppearanceTextures.readJson(variant, texture.geo()));
         AstaStrainSurface.Baked baked = AstaStrainSurface.bake(mesh, texture);
         return new AstaStrainLayers.Prepared(
            new ComboOneModel(List.of(baked.rest())), new ComboOneModel(baked.affected(), texture.id().equals("body")), baked.atlas()
         );
      } catch (IOException var4) {
         throw new UncheckedIOException(var4);
      }
   }

   static boolean pending(String key) {
      return PENDING.containsKey(key);
   }

   static void release(Set<String> keys) {
      READY.keySet().removeAll(keys);
      FAILED.removeAll(keys);
      PENDING.keySet().removeAll(keys);
   }

   static void clear() {
      READY.clear();
      FAILED.clear();
      PENDING.clear();
   }

   static void logout() {
      CharacterGpuTextures.release(READY.keySet().stream().map(key -> key + "|asta_strain").toList());
      clear();
   }

   record Models(ComboOneModel ordinary, ComboOneModel swollen, CharacterGpuTextures.Gpu pigment) {
   }

   private record Prepared(ComboOneModel ordinary, ComboOneModel swollen, CloverLookComposer.Texture atlas) {
   }
}
