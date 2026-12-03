package net.arna.jcraft.client.rendering;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture.Type;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.arna.jcraft.client.util.PlayerCloneClientPlayerEntity;
import net.arna.jcraft.common.entity.PlayerCloneEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;

public final class CloneSkinTracker {
   private static final Map<PlayerCloneEntity, Map<Type, ResourceLocation>> skinCache = new WeakHashMap<>();
   private static final Map<PlayerCloneEntity, String> modelCache = new WeakHashMap<>();
   private static final Map<PlayerCloneEntity, PlayerCloneClientPlayerEntity> playerCache = new WeakHashMap<>();
   private static final Set<PlayerCloneEntity> loading = Collections.newSetFromMap(new WeakHashMap<>());

   public static ResourceLocation getSkinFor(PlayerCloneEntity clone, Type type) {
      if (!skinCache.containsKey(clone)) {
         load(clone);
      }

      ResourceLocation skin = skinCache.getOrDefault(clone, Collections.emptyMap()).get(type);
      return skin == null && type == Type.SKIN ? DefaultPlayerSkin.getDefaultSkin(clone.getMasterId()) : skin;
   }

   public static String getModelFor(PlayerCloneEntity clone) {
      if (!skinCache.containsKey(clone)) {
         load(clone);
      }

      return modelCache.getOrDefault(clone, clone.getMasterId() == null ? "default" : DefaultPlayerSkin.getSkinModelName(clone.getMasterId()));
   }

   public static PlayerCloneClientPlayerEntity toPlayer(PlayerCloneEntity clone) {
      if (clone.getGameProfile() == null) {
         return null;
      } else {
         PlayerCloneClientPlayerEntity clonePlayer = playerCache.computeIfAbsent(clone, PlayerCloneClientPlayerEntity::new);
         clonePlayer.updateData();
         return clonePlayer;
      }
   }

   private static void load(PlayerCloneEntity clone) {
      GameProfile profile = clone.getGameProfile();
      if (profile != null) {
         synchronized (loading) {
            if (loading.contains(clone)) {
               return;
            }

            loading.add(clone);
         }

         Minecraft.getInstance().getSkinManager().registerSkins(profile, (type, id, texture) -> {
            skinCache.computeIfAbsent(clone, c -> new HashMap<>()).put(type, id);
            synchronized (loading) {
               loading.remove(clone);
            }

            String model;
            if (type == Type.SKIN && (model = texture.getMetadata("model")) != null) {
               modelCache.put(clone, model);
            }
         }, true);
      }
   }

   private CloneSkinTracker() {
      throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
   }
}
