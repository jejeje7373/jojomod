package net.arna.jcraft.client.rendering;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.DataResult.PartialResult;
import java.io.BufferedReader;
import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.pose.ModelType;
import net.arna.jcraft.api.pose.PoseModifiers;
import net.arna.jcraft.api.pose.modifier.IPoseModifier;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.client.command.JPoseCommand;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.LivingEntity;

public class StandUserPoseLoader {
   private static final Map<ResourceLocation, Map<ModelType<?>, IPoseModifier>> POSES = new HashMap<>();

   public static IPoseModifier getPose(ModelType<?> type, LivingEntity entity) {
      if (entity.getFirstPassenger() instanceof StandEntity<?, ?> stand) {
         return getPose(type, stand.getUserPose());
      } else {
         return JPoseCommand.hasPose(type) ? JPoseCommand.getPose() : IPoseModifier.EMPTY;
      }
   }

   public static IPoseModifier getPose(ModelType<?> type, ResourceLocation id) {
      IPoseModifier pose = POSES.getOrDefault(id, Collections.emptyMap()).get(type);
      if (pose == null) {
         return JPoseCommand.hasPose(type) ? JPoseCommand.getPose() : IPoseModifier.EMPTY;
      } else {
         return pose;
      }
   }

   public static CompletableFuture<Void> onReload(
      PreparationBarrier preparationBarrier,
      ResourceManager resourceManager,
      ProfilerFiller profilerFiller,
      ProfilerFiller profilerFiller1,
      Executor executor,
      Executor executor1
   ) {
      return CompletableFuture.<Map<ResourceLocation, JsonObject>>supplyAsync(() -> loadPoses(resourceManager))
         .<Map<ResourceLocation, JsonObject>>thenCompose(preparationBarrier::wait)
         .thenAcceptAsync(StandUserPoseLoader::parsePoses);
   }

   private static Map<ResourceLocation, JsonObject> loadPoses(ResourceManager resourceManager) {
      Gson gson = new Gson();
      Map<ResourceLocation, JsonObject> poseJsons = new HashMap<>();
      Map<ResourceLocation, Resource> resources = resourceManager.listResources(
         "poses", loc -> loc.getPath().endsWith(".json") && loc.getPath().split("/").length == 3
      );

      for (Entry<ResourceLocation, Resource> entry : resources.entrySet()) {
         try (BufferedReader reader = entry.getValue().openAsReader()) {
            JsonObject obj = (JsonObject)gson.fromJson(reader, JsonObject.class);
            poseJsons.put(entry.getKey(), obj);
         } catch (IOException var11) {
            JCraft.LOGGER.error("Failed to load pose {}", entry.getKey(), var11);
         }
      }

      return poseJsons;
   }

   private static void parsePoses(Map<ResourceLocation, JsonObject> poseJsons) {
      POSES.clear();

      for (Entry<ResourceLocation, JsonObject> entry : poseJsons.entrySet()) {
         ResourceLocation id = entry.getKey();
         JsonObject obj = entry.getValue();
         ResourceLocation standType = id.withPath(path -> path.split("/")[1]);
         String typeName = id.getPath().substring(id.getPath().lastIndexOf(47) + 1, id.getPath().length() - 5);
         ModelType<?> modelType = ModelType.fromName(typeName);
         if (modelType == null) {
            JCraft.LOGGER.error("Unknown model type {} for pose {}", typeName, id);
         } else {
            DataResult<IPoseModifier> res = PoseModifiers.CODEC.parse(JsonOps.INSTANCE, obj);
            if (res.error().isPresent()) {
               JCraft.LOGGER.error("Failed to parse pose {}: {}", id, ((PartialResult)res.error().get()).message());
            } else {
               IPoseModifier pose = (IPoseModifier)res.result().get();
               POSES.computeIfAbsent(standType, t -> new HashMap<>()).put(modelType, pose);
            }
         }
      }
   }
}
