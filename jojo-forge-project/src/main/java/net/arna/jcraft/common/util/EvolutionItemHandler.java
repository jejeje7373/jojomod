package net.arna.jcraft.common.util;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.Multimap;
import com.google.common.collect.MultimapBuilder;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.DataResult.PartialResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.architectury.event.CompoundEventResult;
import dev.architectury.event.events.common.InteractionEvent;
import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.registry.JStatRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.saveddata.ExclusiveStandsData;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public class EvolutionItemHandler {
   private static final Multimap<Item, EvolutionItemHandler.Evolution> evolutions = MultimapBuilder.hashKeys().arrayListValues().build();

   public static void init() {
   }

   public static List<EvolutionItemHandler.Evolution> getEvolutions() {
      return ImmutableList.copyOf(evolutions.values());
   }

   private static CompoundEventResult<ItemStack> onItemUse(Player player, InteractionHand hand) {
      if (player.level().isClientSide()) {
         return CompoundEventResult.pass();
      } else {
         ItemStack handStack = player.getItemInHand(hand);
         Item item = handStack.getItem();
         ExclusiveStandsData exclusiveStands = JCraft.getExclusiveStandsData();
         if (!EvolutionItemHandler.evolutions.containsKey(item)) {
            return CompoundEventResult.pass();
         } else {
            Collection<EvolutionItemHandler.Evolution> evolutions = EvolutionItemHandler.evolutions.get(item);
            CommonStandComponent standData = JComponentPlatformUtils.getStandComponent(player);
            StandType current = standData.getType();
            EvolutionItemHandler.Evolution fallback = evolutions.stream()
               .filter(e -> e.predicate().matches(handStack) && e.stand() == null)
               .findFirst()
               .orElse(null);
            EvolutionItemHandler.Evolution evolution = fallback;
            if (current != null) {
               evolution = evolutions.stream().filter(e -> e.predicate().matches(handStack) && e.stand() == current).findFirst().orElse(fallback);
            }

            if (evolution == null) {
               return CompoundEventResult.pass();
            } else if (exclusiveStands.isStandUsed(evolution.target())) {
               return CompoundEventResult.pass();
            } else {
               if (!player.isCreative()) {
                  handStack.shrink(1);
               }

               standData.setTypeAndSkin(evolution.target(), standData.getSkin(), false);
               player.awardStat((ResourceLocation)JStatRegistry.STAND_EVOLVED.get());
               StandEntity<?, ?> stand = standData.getStand();
               if (stand != null) {
                  stand.desummon();
               }

               JCraft.summon(player.level(), player);
               return CompoundEventResult.interruptTrue(handStack);
            }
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
      return CompletableFuture.<Collection<EvolutionItemHandler.Evolution>>supplyAsync(() -> readEvolutions(resourceManager), backgroundExecutor)
         .<Collection<EvolutionItemHandler.Evolution>>thenCompose(preparationBarrier::wait)
         .thenAccept(evs -> evs.forEach(e -> evolutions.put(e.item(), e)));
   }

   private static Collection<EvolutionItemHandler.Evolution> readEvolutions(ResourceManager resourceManager) {
      Map<ResourceLocation, Resource> evolutionFiles = resourceManager.listResources("evolutions", rl -> rl.getPath().endsWith(".json"));
      Gson gson = new Gson();
      List<EvolutionItemHandler.Evolution> evolutions = new ArrayList<>();

      for (Entry<ResourceLocation, Resource> entry : evolutionFiles.entrySet()) {
         JsonObject obj;
         try (BufferedReader reader = entry.getValue().openAsReader()) {
            obj = (JsonObject)gson.fromJson(reader, JsonObject.class);
         } catch (IOException var12) {
            JCraft.LOGGER.error("Failed to read evolutions from {}", entry.getKey(), var12);
            continue;
         }

         Either<EvolutionItemHandler.Evolution, PartialResult<EvolutionItemHandler.Evolution>> res = EvolutionItemHandler.Evolution.CODEC
            .parse(JsonOps.INSTANCE, obj)
            .get();
         res.ifLeft(evolutions::add);
         res.ifRight(err -> JCraft.LOGGER.error("Failed to parse evolutions from {}: {}", entry.getKey(), err.message()));
      }

      return evolutions;
   }

   static {
      InteractionEvent.RIGHT_CLICK_ITEM.register(EvolutionItemHandler::onItemUse);
   }

   public static record Evolution(Item item, ItemPredicate predicate, @Nullable StandType stand, StandType target) {
      public static final Codec<EvolutionItemHandler.Evolution> CODEC = RecordCodecBuilder.create(
         instance -> instance.group(
                  BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(EvolutionItemHandler.Evolution::item),
                  JCodecUtils.ITEM_PREDICATE_CODEC.optionalFieldOf("predicate", ItemPredicate.ANY).forGetter(EvolutionItemHandler.Evolution::predicate),
                  JRegistries.STAND_TYPE_CODEC.optionalFieldOf("stand").forGetter(e -> Optional.ofNullable(e.stand())),
                  JRegistries.STAND_TYPE_CODEC.fieldOf("target").forGetter(EvolutionItemHandler.Evolution::target)
               )
               .apply(instance, EvolutionItemHandler.Evolution::new)
      );

      public Evolution(Item item, @Nullable StandType stand, StandType target) {
         this(item, ItemPredicate.ANY, stand, target);
      }

      private Evolution(Item item, ItemPredicate predicate, Optional<StandType> stand, StandType target) {
         this(item, predicate, stand.orElse(null), target);
      }
   }
}
