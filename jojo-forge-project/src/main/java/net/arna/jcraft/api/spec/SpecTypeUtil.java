package net.arna.jcraft.api.spec;

import dev.architectury.registry.registries.RegistrySupplier;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import javax.annotation.Nullable;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.api.registry.JSpecTypeRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

public final class SpecTypeUtil {
   public static boolean isNone(SpecType type) {
      return type == JSpecTypeRegistry.VAMPIRE.get() ? true : type == null || type == JSpecTypeRegistry.NONE.get();
   }

   public static SpecType getRandom(RandomSource random) {
      List<SpecType> types = streamAllRegular().toList();
      return types.get(random.nextInt(types.size()));
   }

   public static Stream<SpecType> streamAll() {
      return StreamSupport.stream(JRegistries.SPEC_TYPE_REGISTRY.spliterator(), false);
   }

   public static Stream<SpecType> streamAllRegular() {
      return streamAll().filter(type -> type == JSpecTypeRegistry.VAMPIRE.get() ? false : type != JSpecTypeRegistry.NONE.get());
   }

   @Nullable
   public static SpecType readFromNBT(CompoundTag nbt, String key) {
      if (nbt.contains(key, 3)) {
         int ordinal = nbt.getInt(key);
         return Optional.ofNullable((RegistrySupplier<SpecType>)JSpecTypeRegistry.LEGACY_ORDINALS.get(ordinal)).map(Supplier::get).orElse(null);
      } else if (nbt.contains(key, 8)) {
         String id = nbt.getString(key);
         return (SpecType)JRegistries.SPEC_TYPE_REGISTRY.get(new ResourceLocation(id));
      } else {
         return null;
      }
   }

   private SpecTypeUtil() {
      throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
   }
}
