package net.arna.jcraft.common.data;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.DataResult.PartialResult;
import dev.architectury.registry.registries.Registrar;
import java.io.BufferedReader;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.api.spec.SpecData;
import net.arna.jcraft.api.stand.StandData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier;
import net.minecraft.util.profiling.ProfilerFiller;

public class AttackerDataLoader {
   private static final Map<ResourceLocation, StandData> STAND_DATA = new HashMap<>();
   private static final Map<ResourceLocation, SpecData> SPEC_DATA = new HashMap<>();
   private static boolean dirty = false;

   public static StandData getStandData(ResourceLocation id) {
      return STAND_DATA.getOrDefault(id, StandData.EMPTY);
   }

   public static SpecData getSpecData(ResourceLocation id) {
      return SPEC_DATA.getOrDefault(id, SpecData.EMPTY);
   }

   public static CompletableFuture<Void> onReload(
      PreparationBarrier preparationBarrier,
      ResourceManager resourceManager,
      ProfilerFiller preparationsProfiler,
      ProfilerFiller reloadProfiler,
      Executor backgroundExecutor,
      Executor gameExecutor
   ) {
      return CompletableFuture.<Map<String, Map<ResourceLocation, JsonObject>>>supplyAsync(() -> loadDataFiles(resourceManager), backgroundExecutor)
         .<Map<String, Map<ResourceLocation, JsonObject>>>thenCompose(preparationBarrier::wait)
         .thenAcceptAsync(AttackerDataLoader::loadAllData);
   }

   private static Map<String, Map<ResourceLocation, JsonObject>> loadDataFiles(ResourceManager resourceManager) {
      Map<ResourceLocation, Resource> standResources = resourceManager.listResources("stands", rl -> rl.getPath().endsWith(".json"));
      Map<ResourceLocation, Resource> specResources = resourceManager.listResources("specs", rl -> rl.getPath().endsWith(".json"));
      Map<ResourceLocation, Resource> resources = new HashMap<>(standResources);
      resources.putAll(specResources);
      Gson gson = new Gson();
      Map<String, Map<ResourceLocation, JsonObject>> data = new HashMap<>();

      for (Entry<ResourceLocation, Resource> entry : resources.entrySet()) {
         ResourceLocation location = entry.getKey().withPath(path -> path.substring(path.indexOf(47) + 1, path.length() - ".json".length()));
         String kind = entry.getKey().getPath().split("/")[0];

         try (BufferedReader reader = entry.getValue().openAsReader()) {
            JsonObject obj = (JsonObject)gson.fromJson(reader, JsonObject.class);
            data.computeIfAbsent(kind, s -> new HashMap<>()).put(location, obj);
         } catch (IOException var15) {
            JCraft.LOGGER.error("Failed to load data for {} {}", "stands".equals(kind) ? "stand" : "spec", location, var15);
         }
      }

      return data;
   }

   private static void loadAllData(Map<String, Map<ResourceLocation, JsonObject>> data) {
      loadData(data.get("stands"), StandData.CODEC, JRegistries.STAND_TYPE_REGISTRY, STAND_DATA, "stand", StandData.EMPTY);
      loadData(data.get("specs"), SpecData.CODEC, JRegistries.SPEC_TYPE_REGISTRY, SPEC_DATA, "spec", SpecData.EMPTY);
      dirty = true;
   }

   private static <T> void loadData(
      Map<ResourceLocation, JsonObject> data, Codec<T> codec, Registrar<?> registry, Map<ResourceLocation, T> map, String kind, T fallback
   ) {
      if (data != null && !data.isEmpty()) {
         for (Entry<ResourceLocation, JsonObject> entry : data.entrySet()) {
            ResourceLocation id = entry.getKey();
            JsonObject json = entry.getValue();
            DataResult<T> res = codec.parse(JsonOps.INSTANCE, json);
            if (res.result().isEmpty()) {
               JCraft.LOGGER.error("Failed to parse {} data for {} {}: {}", kind, kind, id, res.error().map(PartialResult::message).orElse(null));
            } else {
               map.put(id, (T)res.result().get());
            }
         }

         for (ResourceLocation id : registry.getIds()) {
            if (!id.equals(JCraft.id("none")) && !map.containsKey(id)) {
               JCraft.LOGGER.warn("No {} data found for {} type {}. Using default data.", kind, kind, id);
               map.put(id, fallback);
            }
         }
      }
   }

   public static void writeToBuffer(FriendlyByteBuf buf) {
      List<Entry<ResourceLocation, CompoundTag>> standData = STAND_DATA.entrySet()
         .stream()
         .map(entryx -> Map.entry((ResourceLocation)entryx.getKey(), StandData.CODEC.encodeStart(NbtOps.INSTANCE, (StandData)entryx.getValue())))
         .peek(e -> {
            if (e.getValue().error().isPresent()) {
               JCraft.LOGGER.error("Failed to encode StandData for {}: {}", e.getKey(), ((PartialResult)e.getValue().error().get()).message());
            }
         })
         .filter(e -> e.getValue().result().isPresent())
         .map(e -> Map.entry((ResourceLocation)e.getKey(), (CompoundTag)e.getValue().result().get()))
         .toList();
      List<Entry<ResourceLocation, CompoundTag>> specData = SPEC_DATA.entrySet()
         .stream()
         .map(entryx -> Map.entry((ResourceLocation)entryx.getKey(), SpecData.CODEC.encodeStart(NbtOps.INSTANCE, (SpecData)entryx.getValue())))
         .peek(e -> {
            if (e.getValue().error().isPresent()) {
               JCraft.LOGGER.error("Failed to encode SpecData for {}: {}", e.getKey(), ((PartialResult)e.getValue().error().get()).message());
            }
         })
         .filter(e -> e.getValue().result().isPresent())
         .map(e -> Map.entry((ResourceLocation)e.getKey(), (CompoundTag)e.getValue().result().get()))
         .toList();
      buf.writeVarInt(standData.size());

      for (Entry<ResourceLocation, CompoundTag> entry : standData) {
         buf.writeResourceLocation(entry.getKey());
         buf.writeNbt(entry.getValue());
      }

      buf.writeVarInt(specData.size());

      for (Entry<ResourceLocation, CompoundTag> entry : specData) {
         buf.writeResourceLocation(entry.getKey());
         buf.writeNbt(entry.getValue());
      }
   }

   public static void readFromBuffer(FriendlyByteBuf buf) {
      int standDataSize = buf.readVarInt();

      for (int i = 0; i < standDataSize; i++) {
         ResourceLocation id = buf.readResourceLocation();
         CompoundTag data = buf.readNbt();
         DataResult<StandData> result = StandData.CODEC.parse(NbtOps.INSTANCE, data);
         if (result.error().isPresent()) {
            JCraft.LOGGER.error("Failed to decode StandData for {}: {}", id, ((PartialResult)result.error().get()).message());
         } else {
            STAND_DATA.put(id, (StandData)result.result().get());
         }
      }

      int specDataSize = buf.readVarInt();

      for (int ix = 0; ix < specDataSize; ix++) {
         ResourceLocation id = buf.readResourceLocation();
         CompoundTag data = buf.readNbt();
         DataResult<SpecData> result = SpecData.CODEC.parse(NbtOps.INSTANCE, data);
         if (result.error().isPresent()) {
            JCraft.LOGGER.error("Failed to decode SpecData for {}: {}", id, ((PartialResult)result.error().get()).message());
         } else {
            SPEC_DATA.put(id, (SpecData)result.result().get());
         }
      }
   }

   public static boolean isDirty() {
      return dirty;
   }

   public static void setDirty(boolean dirty) {
      AttackerDataLoader.dirty = dirty;
   }
}
