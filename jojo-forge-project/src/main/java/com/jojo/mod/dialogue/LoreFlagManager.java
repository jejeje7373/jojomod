package com.jojo.mod.dialogue;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

/**
 * Persistent narrative lore flag storage supporting both per-player progression flags
 * (persisted across death/respawn) and world-wide flags (prefixed with "world:").
 */
@EventBusSubscriber(modid = "jojo", bus = Bus.FORGE)
public final class LoreFlagManager {
   public static final String NBT_LORE_FLAGS = "jojo_lore_flags";
   public static final String WORLD_PREFIX = "world:";

   private LoreFlagManager() {
   }

   public static boolean isWorldFlag(@Nullable String flag) {
      return flag != null && flag.startsWith(WORLD_PREFIX);
   }

   public static boolean hasFlag(@Nullable ServerPlayer player, @Nullable String flag) {
      if (player == null || flag == null || flag.isEmpty()) {
         return false;
      }
      if (isWorldFlag(flag)) {
         return WorldLoreFlagsSavedData.get(player.serverLevel()).has(flag);
      }
      return readPlayerFlags(player).contains(flag);
   }

   public static boolean setFlag(@Nullable ServerPlayer player, @Nullable String flag) {
      if (player == null || flag == null || flag.isEmpty()) {
         return false;
      }
      if (isWorldFlag(flag)) {
         return WorldLoreFlagsSavedData.get(player.serverLevel()).add(flag);
      }
      Set<String> flags = readPlayerFlags(player);
      if (flags.add(flag)) {
         writePlayerFlags(player, flags);
         return true;
      }
      return false;
   }

   public static boolean removeFlag(@Nullable ServerPlayer player, @Nullable String flag) {
      if (player == null || flag == null || flag.isEmpty()) {
         return false;
      }
      if (isWorldFlag(flag)) {
         return WorldLoreFlagsSavedData.get(player.serverLevel()).remove(flag);
      }
      Set<String> flags = readPlayerFlags(player);
      if (flags.remove(flag)) {
         writePlayerFlags(player, flags);
         return true;
      }
      return false;
   }

   public static Set<String> getUnlockedPlayerFlags(@Nullable Player player) {
      if (player == null) {
         return Collections.emptySet();
      }
      return Collections.unmodifiableSet(readPlayerFlags(player));
   }

   public static Set<String> getUnlockedWorldFlags(@Nullable ServerLevel level) {
      if (level == null) {
         return Collections.emptySet();
      }
      return Collections.unmodifiableSet(new LinkedHashSet<>(WorldLoreFlagsSavedData.get(level).flags));
   }

   private static Set<String> readPlayerFlags(Player player) {
      Set<String> set = new LinkedHashSet<>();
      CompoundTag root = player.getPersistentData();
      if (root.contains(NBT_LORE_FLAGS, Tag.TAG_LIST)) {
         ListTag list = root.getList(NBT_LORE_FLAGS, Tag.TAG_STRING);
         for (int i = 0; i < list.size(); i++) {
            String value = list.getString(i);
            if (!value.isEmpty()) {
               set.add(value);
            }
         }
      }
      return set;
   }

   private static void writePlayerFlags(Player player, Set<String> flags) {
      ListTag list = new ListTag();
      for (String flag : flags) {
         if (flag != null && !flag.isEmpty()) {
            list.add(StringTag.valueOf(flag));
         }
      }
      player.getPersistentData().put(NBT_LORE_FLAGS, list);
   }

   @SubscribeEvent
   public static void onPlayerClone(PlayerEvent.Clone event) {
      CompoundTag oldRoot = event.getOriginal().getPersistentData();
      CompoundTag newRoot = event.getEntity().getPersistentData();
      if (oldRoot.contains(NBT_LORE_FLAGS, Tag.TAG_LIST)) {
         newRoot.put(NBT_LORE_FLAGS, oldRoot.getList(NBT_LORE_FLAGS, Tag.TAG_STRING).copy());
      }
   }

   public static final class WorldLoreFlagsSavedData extends SavedData {
      private static final String DATA_NAME = "jojo_world_lore_flags";
      private static final String KEY_FLAGS = "Flags";
      private final Set<String> flags = new LinkedHashSet<>();

      public WorldLoreFlagsSavedData() {
      }

      public static WorldLoreFlagsSavedData get(ServerLevel level) {
         ServerLevel overworld = level.getServer().overworld();
         return overworld.getDataStorage().computeIfAbsent(WorldLoreFlagsSavedData::load, WorldLoreFlagsSavedData::new, DATA_NAME);
      }

      private static WorldLoreFlagsSavedData load(CompoundTag tag) {
         WorldLoreFlagsSavedData data = new WorldLoreFlagsSavedData();
         if (tag.contains(KEY_FLAGS, Tag.TAG_LIST)) {
            ListTag list = tag.getList(KEY_FLAGS, Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
               String val = list.getString(i);
               if (!val.isEmpty()) {
                  data.flags.add(val);
               }
            }
         }
         return data;
      }

      @Override
      public CompoundTag save(CompoundTag tag) {
         ListTag list = new ListTag();
         for (String f : this.flags) {
            list.add(StringTag.valueOf(f));
         }
         tag.put(KEY_FLAGS, list);
         return tag;
      }

      public boolean has(String flag) {
         return this.flags.contains(flag);
      }

      public boolean add(String flag) {
         if (this.flags.add(flag)) {
            this.setDirty();
            return true;
         }
         return false;
      }

      public boolean remove(String flag) {
         if (this.flags.remove(flag)) {
            this.setDirty();
            return true;
         }
         return false;
      }
   }
}
