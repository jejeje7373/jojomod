package net.arna.jcraft.api.stand;

import dev.architectury.registry.registries.RegistrySupplier;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import javax.annotation.Nullable;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.common.data.AttackerDataLoader;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameRules;

public final class StandTypeUtil {
   public static boolean isNone(StandType type) {
      return type != JStandTypeRegistry.THE_WORLD.get()
            && type != JStandTypeRegistry.SHADOW_THE_WORLD.get()
            && type != JStandTypeRegistry.THE_WORLD_OVER_HEAVEN.get()
         ? type == null || type == JStandTypeRegistry.NONE.get()
         : true;
   }

   public static Stream<StandType> streamAll() {
      return StreamSupport.stream(JRegistries.STAND_TYPE_REGISTRY.spliterator(), false);
   }

   public static Stream<StandType> streamAllObtainable() {
      return streamAll()
         .filter(
            type -> type != JStandTypeRegistry.THE_WORLD.get()
                     && type != JStandTypeRegistry.SHADOW_THE_WORLD.get()
                     && type != JStandTypeRegistry.THE_WORLD_OVER_HEAVEN.get()
                  ? type.getData().isObtainable()
                  : false
         );
   }

   public static Stream<StandType> streamAllRegular() {
      return streamAllObtainable().filter(type -> !type.getData().isEvolution());
   }

   public static Stream<StandType> streamAllEvolutions() {
      return streamAllObtainable().filter(type -> type.getData().isEvolution());
   }

   public static Stream<EntityType<? extends StandEntity<?, ?>>> streamEntityTypes() {
      return streamAll().map(StandType::getEntityType);
   }

   public static StandType getRandomRegular(RandomSource random) {
      List<StandType> types = streamAllObtainable().filter(type -> !type.getData().isEvolution()).toList();
      return types.get(random.nextInt(types.size()));
   }

   public static StandType getRandom(RandomSource random) {
      List<StandType> types = streamAllObtainable().toList();
      return types.get(random.nextInt(types.size()));
   }

   @Nullable
   public static StandType readFromNBT(CompoundTag nbt, String key) {
      if (nbt.contains(key, 3)) {
         int ordinal = nbt.getInt(key);
         return Optional.ofNullable((RegistrySupplier<StandType>)JStandTypeRegistry.LEGACY_ORDINALS.get(ordinal)).map(Supplier::get).orElse(null);
      } else if (nbt.contains(key, 8)) {
         String id = nbt.getString(key);
         return id.isEmpty() ? null : (StandType)JRegistries.STAND_TYPE_REGISTRY.get(new ResourceLocation(id));
      } else {
         return null;
      }
   }

   public static StandData getStandData(ResourceLocation id) {
      return AttackerDataLoader.getStandData(id);
   }

   public static StandType generateStandTypeForMob(GameRules gameRules) {
      RandomSource random = RandomSource.create();
      return gameRules.getBoolean(JCraft.ALLOW_MOB_EVOLVED_STANDS) ? getRandom(random) : getRandomRegular(random);
   }

   private StandTypeUtil() {
      throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
   }
}
