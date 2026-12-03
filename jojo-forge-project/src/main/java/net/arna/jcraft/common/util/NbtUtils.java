package net.arna.jcraft.common.util;

import lombok.NonNull;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.phys.Vec3;

public final class NbtUtils {
   public static void put(@NonNull CompoundTag compoundTag, @NonNull String key, @NonNull Vec3 vec) {
      if (compoundTag == null) {
         throw new NullPointerException("compoundTag is marked non-null but is null");
      } else if (key == null) {
         throw new NullPointerException("key is marked non-null but is null");
      } else if (vec == null) {
         throw new NullPointerException("vec is marked non-null but is null");
      } else {
         ListTag listTag = new ListTag();
         listTag.add(DoubleTag.valueOf(vec.x()));
         listTag.add(DoubleTag.valueOf(vec.y()));
         listTag.add(DoubleTag.valueOf(vec.z()));
         compoundTag.put(key, listTag);
      }
   }

   public static Vec3 getVec3(@NonNull CompoundTag compoundTag, @NonNull String key) {
      if (compoundTag == null) {
         throw new NullPointerException("compoundTag is marked non-null but is null");
      } else if (key == null) {
         throw new NullPointerException("key is marked non-null but is null");
      } else {
         ListTag listTag = compoundTag.getList(key, 6);
         return new Vec3(listTag.getDouble(0), listTag.getDouble(1), listTag.getDouble(2));
      }
   }

   public static void put(@NonNull CompoundTag compoundTag, @NonNull String key, @NonNull Vec3i vec) {
      if (compoundTag == null) {
         throw new NullPointerException("compoundTag is marked non-null but is null");
      } else if (key == null) {
         throw new NullPointerException("key is marked non-null but is null");
      } else if (vec == null) {
         throw new NullPointerException("vec is marked non-null but is null");
      } else {
         ListTag listTag = new ListTag();
         listTag.add(IntTag.valueOf(vec.getX()));
         listTag.add(IntTag.valueOf(vec.getY()));
         listTag.add(IntTag.valueOf(vec.getZ()));
         compoundTag.put(key, listTag);
      }
   }

   public static Vec3i getVec3i(@NonNull CompoundTag compoundTag, @NonNull String key) {
      if (compoundTag == null) {
         throw new NullPointerException("compoundTag is marked non-null but is null");
      } else if (key == null) {
         throw new NullPointerException("key is marked non-null but is null");
      } else {
         ListTag listTag = compoundTag.getList(key, 3);
         return new Vec3i(listTag.getInt(0), listTag.getInt(1), listTag.getInt(2));
      }
   }

   private NbtUtils() {
      throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
   }
}
