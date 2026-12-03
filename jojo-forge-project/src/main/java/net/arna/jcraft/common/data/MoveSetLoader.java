package net.arna.jcraft.common.data;

import com.google.common.collect.Multimap;
import com.google.common.collect.MultimapBuilder;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.JsonOps;
import java.io.BufferedReader;
import java.io.IOException;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier;
import net.minecraft.util.profiling.ProfilerFiller;

public class MoveSetLoader {
   private static final Map<ResourceLocation, Map<String, Collection<Pair<ResourceLocation, JsonObject>>>> PENDING_MOVE_SET_DATA = new HashMap<>();

   public static void attemptLoad(MoveSet<?, ?> moveSet) {
      ResourceLocation typeLoc = moveSet.getTypeId();
      String moveSetName = moveSet.getName();
      Map<String, Collection<Pair<ResourceLocation, JsonObject>>> typeMoveSets = PENDING_MOVE_SET_DATA.getOrDefault(typeLoc, Collections.emptyMap());
      if (typeMoveSets.containsKey(moveSetName)) {
         JCraft.LOGGER
            .warn(
               "Moveset '{}' for attacker {} was not instantiated until after data was loaded. This is deprecated behaviour. Please ensure all moveset instances have been instantiated by the time data is loaded.",
               moveSetName,
               typeLoc
            );
         moveSet.load(JsonOps.INSTANCE, typeMoveSets.get(moveSetName), null);
         typeMoveSets.remove(moveSetName);
         if (typeMoveSets.isEmpty()) {
            PENDING_MOVE_SET_DATA.remove(typeLoc);
         }
      }
   }

   public static CompletableFuture<Void> onReload(
      PreparationBarrier preparationBarrier,
      ResourceManager resourceManager,
      ProfilerFiller preparationsProfiler,
      ProfilerFiller reloadProfiler,
      Executor backgroundExecutor,
      Executor gameExecutor
   ) {
      return CompletableFuture.<Map<ResourceLocation, Multimap<String, Pair<ResourceLocation, JsonObject>>>>supplyAsync(
            () -> loadFiles(resourceManager), backgroundExecutor
         )
         .<Map>thenCompose(preparationBarrier::wait)
         .thenAcceptAsync(data -> loadMoveSets((Map<ResourceLocation, Multimap<String, Pair<ResourceLocation, JsonObject>>>)data, gameExecutor));
   }

   private static Map<ResourceLocation, Multimap<String, Pair<ResourceLocation, JsonObject>>> loadFiles(ResourceManager resourceManager) {
      Map<ResourceLocation, Resource> resources = resourceManager.listResources(
         "movesets", rl -> rl.getPath().split("/").length >= 4 && rl.getPath().endsWith(".json")
      );
      Gson gson = new Gson();
      Map<ResourceLocation, Multimap<String, Pair<ResourceLocation, JsonObject>>> moveSets = new HashMap<>();

      for (Entry<ResourceLocation, Resource> entry : resources.entrySet()) {
         String[] parts = entry.getKey().getPath().split("/");
         ResourceLocation typeLoc = entry.getKey().withPath(parts[2]);
         String moveSetName = parts[3];
         Multimap<String, Pair<ResourceLocation, JsonObject>> map = moveSets.computeIfAbsent(
            typeLoc, s -> MultimapBuilder.hashKeys(2).arrayListValues().build()
         );

         try (BufferedReader reader = entry.getValue().openAsReader()) {
            JsonObject obj = (JsonObject)gson.fromJson(reader, JsonObject.class);
            map.put(moveSetName, Pair.of(entry.getKey(), obj));
         } catch (IOException var15) {
            JCraft.LOGGER.error("Failed to load move {} for move set {} of type {}", entry.getKey(), moveSetName, typeLoc, var15);
         }
      }

      return moveSets;
   }

   private static void loadMoveSets(Map<ResourceLocation, Multimap<String, Pair<ResourceLocation, JsonObject>>> moveSets, Executor gameExecutor) {
      PENDING_MOVE_SET_DATA.clear();

      for (Entry<ResourceLocation, Multimap<String, Pair<ResourceLocation, JsonObject>>> typeEntry : moveSets.entrySet()) {
         ResourceLocation typeLoc = typeEntry.getKey();
         Multimap<String, Pair<ResourceLocation, JsonObject>> sets = typeEntry.getValue();

         for (Entry<String, Collection<Pair<ResourceLocation, JsonObject>>> moveSetEntry : sets.asMap().entrySet()) {
            String moveSetName = moveSetEntry.getKey();
            MoveSet<?, ?> moveSet = MoveSetManager.get(typeLoc, moveSetName);
            if (moveSet == null) {
               PENDING_MOVE_SET_DATA.computeIfAbsent(typeLoc, k -> new HashMap<>()).put(moveSetName, moveSetEntry.getValue());
            } else {
               moveSet.load(JsonOps.INSTANCE, moveSetEntry.getValue(), gameExecutor);
            }
         }
      }
   }
}
