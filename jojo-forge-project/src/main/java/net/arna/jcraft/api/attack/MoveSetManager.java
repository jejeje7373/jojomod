package net.arna.jcraft.api.attack;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableMap.Builder;
import dev.architectury.registry.registries.RegistrySupplier;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.arna.jcraft.api.IAttackerType;
import net.arna.jcraft.common.attack.core.MoveSetImpl;
import net.arna.jcraft.common.data.MoveSetLoader;
import net.minecraft.resources.ResourceLocation;

public class MoveSetManager {
   private static final Map<ResourceLocation, Map<String, MoveSet<?, ?>>> MOVE_SETS = new HashMap<>();

   private MoveSetManager() {
   }

   public static Map<ResourceLocation, Map<String, MoveSet<?, ?>>> getMoveSets() {
      return MOVE_SETS.entrySet()
         .stream()
         .map(e -> Map.entry(e.getKey(), Collections.unmodifiableMap(e.getValue())))
         .<Builder>collect(ImmutableMap::builder, Builder::put, (b1, b2) -> b1.putAll(b2.build()))
         .build();
   }

   public static boolean hasMoveSets(IAttackerType type) {
      return !MOVE_SETS.getOrDefault(type.getId(), Collections.emptyMap()).isEmpty();
   }

   public static <A extends IAttacker<? extends A, S>, S extends Enum<S>> Map<String, MoveSet<A, S>> get(IAttackerType type) {
      return get(type.getId());
   }

   public static <A extends IAttacker<? extends A, S>, S extends Enum<S>> Map<String, MoveSet<A, S>> get(ResourceLocation typeLoc) {
      return (Map<String, MoveSet<A, S>>)(Map<?, ?>)ImmutableMap.copyOf(MOVE_SETS.getOrDefault(typeLoc, Collections.emptyMap()));
   }

   public static <A extends IAttacker<? extends A, S>, S extends Enum<S>> MoveSet<A, S> get(IAttackerType type, String name) {
      return get(type.getId(), name);
   }

   public static <A extends IAttacker<? extends A, S>, S extends Enum<S>> MoveSet<A, S> get(ResourceLocation typeLoc, String name) {
      return (MoveSet<A, S>)MOVE_SETS.getOrDefault(typeLoc, Collections.emptyMap()).get(name);
   }

   @Deprecated
   public static <A extends IAttacker<? extends A, S>, S extends Enum<S>> MoveSet<A, S> create(
      RegistrySupplier<? extends IAttackerType> type, Consumer<MoveMap<A, S>> register, Class<S> stateClass
   ) {
      return create(type, "default", register, stateClass);
   }

   public static <A extends IAttacker<? extends A, S>, S extends Enum<S>> MoveSet<A, S> create(
      RegistrySupplier<? extends IAttackerType> type, Consumer<MoveMap<A, S>> register, Class<A> attackerClass, Class<S> stateClass
   ) {
      return create(type, "default", register, attackerClass, stateClass);
   }

   @Deprecated
   public static <A extends IAttacker<? extends A, S>, S extends Enum<S>> MoveSet<A, S> create(
      RegistrySupplier<? extends IAttackerType> type, String name, Consumer<MoveMap<A, S>> register, Class<S> stateClass
   ) {
      return create(type, name, register, null, stateClass);
   }

   public static <A extends IAttacker<? extends A, S>, S extends Enum<S>> MoveSet<A, S> create(
      RegistrySupplier<? extends IAttackerType> type, String name, Consumer<MoveMap<A, S>> register, Class<A> attackerClass, Class<S> stateClass
   ) {
      if (MOVE_SETS.getOrDefault(type.getId(), Collections.emptyMap()).containsKey(name)) {
         throw new IllegalArgumentException("Move set " + name + " for type " + type.getId() + "already exists");
      } else {
         MoveSet<A, S> moveSet = new MoveSetImpl<>(type, name, register, attackerClass, stateClass);
         MOVE_SETS.computeIfAbsent(type.getId(), k -> new HashMap<>()).put(name, moveSet);
         MoveSetLoader.attemptLoad(moveSet);
         return moveSet;
      }
   }
}
