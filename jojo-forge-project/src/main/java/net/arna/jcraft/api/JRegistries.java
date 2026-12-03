package net.arna.jcraft.api;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import dev.architectury.registry.registries.Registrar;
import dev.architectury.registry.registries.RegistrarManager;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.core.MoveAction;
import net.arna.jcraft.api.attack.core.MoveActionType;
import net.arna.jcraft.api.attack.core.MoveCondition;
import net.arna.jcraft.api.attack.core.MoveConditionType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.spec.SpecType;
import net.arna.jcraft.api.splatter.SplatterFactory;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.util.TriConsumer;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

public final class JRegistries {
   private static final RegistrarManager MANAGER = RegistrarManager.get("jcraft");
   public static final Registrar<StandType> STAND_TYPE_REGISTRY = MANAGER.builder(JCraft.id("stand_type"), new StandType[0]).syncToClients().build();
   public static final Registrar<SpecType> SPEC_TYPE_REGISTRY = MANAGER.builder(JCraft.id("spec_type"), new SpecType[0]).syncToClients().build();
   public static final Registrar<MoveType<?>> MOVE_TYPE_REGISTRY = (Registrar<MoveType<?>>)(Registrar<?>)MANAGER.builder(JCraft.id("move_type"), new MoveType[0])
      .syncToClients()
      .build();
   public static final Registrar<MoveConditionType<?>> MOVE_CONDITION_TYPE_REGISTRY = (Registrar<MoveConditionType<?>>)(Registrar<?>)MANAGER.builder(
         JCraft.id("move_condition_type"), new MoveConditionType[0]
      )
      .syncToClients()
      .build();
   public static final Registrar<MoveActionType<?>> MOVE_ACTION_TYPE_REGISTRY = (Registrar<MoveActionType<?>>)(Registrar<?>)MANAGER.builder(
         JCraft.id("move_action_type"), new MoveActionType[0]
      )
      .syncToClients()
      .build();
   public static final Registrar<TriConsumer<ResourceLocation, Entity, CompoundTag>> EXTRACTOR_REGISTRY = (Registrar<TriConsumer<ResourceLocation, Entity, CompoundTag>>)(Registrar<?>)MANAGER.builder(
         JCraft.id("extractor"), new TriConsumer[0]
      )
      .syncToClients()
      .build();
   public static final Registrar<TriConsumer<ResourceLocation, Entity, CompoundTag>> INJECTOR_REGISTRY = (Registrar<TriConsumer<ResourceLocation, Entity, CompoundTag>>)(Registrar<?>)MANAGER.builder(
         JCraft.id("injector"), new TriConsumer[0]
      )
      .syncToClients()
      .build();
   public static final Registrar<SplatterFactory> SPLATTER_TYPE_REGISTRY = MANAGER.builder(JCraft.id("splatter_type"), new SplatterFactory[0])
      .syncToClients()
      .build();
   public static final ResourceKey<Registry<StandType>> STAND_TYPE_REGISTRY_KEY = createKey(STAND_TYPE_REGISTRY);
   public static final ResourceKey<Registry<SpecType>> SPEC_TYPE_REGISTRY_KEY = createKey(SPEC_TYPE_REGISTRY);
   public static final ResourceKey<Registry<MoveType<?>>> MOVE_TYPE_REGISTRY_KEY = createKey(MOVE_TYPE_REGISTRY);
   public static final ResourceKey<Registry<MoveConditionType<?>>> MOVE_CONDITION_TYPE_REGISTRY_KEY = createKey(MOVE_CONDITION_TYPE_REGISTRY);
   public static final ResourceKey<Registry<MoveActionType<?>>> MOVE_ACTION_TYPE_REGISTRY_KEY = createKey(MOVE_ACTION_TYPE_REGISTRY);
   public static final ResourceKey<Registry<TriConsumer<ResourceLocation, Entity, CompoundTag>>> EXTRACTOR_REGISTRY_KEY = createKey(EXTRACTOR_REGISTRY);
   public static final ResourceKey<Registry<TriConsumer<ResourceLocation, Entity, CompoundTag>>> INJECTOR_REGISTRY_KEY = createKey(INJECTOR_REGISTRY);
   public static final ResourceKey<Registry<SplatterFactory>> SPLATTER_TYPE_REGISTRY_KEY = createKey(SPLATTER_TYPE_REGISTRY);
   public static final Codec<StandType> STAND_TYPE_CODEC = createCodec(STAND_TYPE_REGISTRY);
   public static final Codec<SpecType> SPEC_TYPE_CODEC = createCodec(SPEC_TYPE_REGISTRY);
   public static final Codec<MoveType<?>> MOVE_TYPE_CODEC = createCodec(MOVE_TYPE_REGISTRY);
   public static final Codec<AbstractMove<?, ?>> MOVE_CODEC = MOVE_TYPE_CODEC.dispatch("type", AbstractMove::getMoveType, MoveType::getCodec);
   public static final Codec<MoveConditionType<?>> MOVE_CONDITION_TYPE_CODEC = createCodec(MOVE_CONDITION_TYPE_REGISTRY);
   public static final Codec<MoveCondition<?, ?>> MOVE_CONDITION_CODEC = MOVE_CONDITION_TYPE_CODEC.dispatch(
      "type", MoveCondition::getType, MoveConditionType::getCodec
   );
   public static final Codec<MoveActionType<?>> MOVE_ACTION_TYPE_CODEC = createCodec(MOVE_ACTION_TYPE_REGISTRY);
   public static final Codec<MoveAction<?, ?>> MOVE_ACTION_CODEC = MOVE_ACTION_TYPE_CODEC.dispatch("type", MoveAction::getType, MoveActionType::getCodec);
   public static final Codec<TriConsumer<ResourceLocation, Entity, CompoundTag>> EXTRACTOR_CODEC = createCodec(EXTRACTOR_REGISTRY);
   public static final Codec<TriConsumer<ResourceLocation, Entity, CompoundTag>> INJECTOR_CODEC = createCodec(INJECTOR_REGISTRY);
   public static final Codec<SplatterFactory> SPLATTER_TYPE_CODEC = createCodec(SPLATTER_TYPE_REGISTRY);

   public static void init() {
   }

   public static <T> Codec<T> createCodec(Registrar<T> registrar) {
      return ResourceLocation.CODEC.flatXmap(rl -> {
         T t = (T)registrar.get(rl);
         return t == null ? DataResult.error(() -> "Could not find " + registrar.key().location() + " with ID: " + rl) : DataResult.success(t);
      }, t -> {
         ResourceLocation rl = registrar.getId(t);
         return rl == null ? DataResult.error(() -> "Could not find ID for " + registrar.key().location() + ": " + t) : DataResult.success(rl);
      });
   }

   private static <T> ResourceKey<Registry<T>> createKey(Registrar<T> registrar) {
      return ResourceKey.createRegistryKey(registrar.key().location());
   }

   @Nullable
   public static <T> T parseRegistryEntry(Registrar<T> registry, StringReader reader, Predicate<T> filter) {
      int i = reader.getCursor();

      while (reader.canRead() && ResourceLocation.isAllowedInResourceLocation(reader.peek())) {
         reader.skip();
      }

      String string = reader.getString().substring(i, reader.getCursor());
      String namespace = "jcraft";
      String path = string;
      if (string.contains(":")) {
         String[] parts = string.split(":", 2);
         namespace = parts[0];
         path = parts[1];
      }

      ResourceLocation id = new ResourceLocation(namespace, path);
      T t = (T)registry.get(id);
      if (t != null && filter.test(t)) {
         return t;
      } else {
         reader.setCursor(i);
         return null;
      }
   }

   public static <T> CompletableFuture<Suggestions> listSuggestions(Registrar<T> registry, SuggestionsBuilder builder, Predicate<T> filter) {
      String input = builder.getRemainingLowerCase();
      registry.entrySet()
         .stream()
         .filter(entry -> filter.test((T)entry.getValue()))
         .map(Entry::getKey)
         .<ResourceLocation>map(ResourceKey::location)
         .filter(id -> "jcraft".equals(id.getNamespace()) && id.getPath().startsWith(input) || id.toString().startsWith(input))
         .map(ResourceLocation::toString)
         .forEach(builder::suggest);
      return builder.buildFuture();
   }

   private JRegistries() {
      throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
   }
}
