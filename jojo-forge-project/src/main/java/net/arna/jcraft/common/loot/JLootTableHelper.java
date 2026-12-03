package net.arna.jcraft.common.loot;

import com.google.common.collect.Multimap;
import com.google.common.collect.MultimapBuilder;
import java.util.function.Consumer;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.common.enchantments.CinderellasKissEnchantment;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable.Builder;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.BinomialDistributionGenerator;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;

public class JLootTableHelper {
   public static final Multimap<ResourceLocation, Consumer<Builder>> modifications = MultimapBuilder.hashKeys().linkedHashSetValues().build();

   public static void registerLootTables() {
      registerModification(
         JLootTableHelper::addMaskPool,
         new ResourceLocation("chests/abandoned_mineshaft"),
         new ResourceLocation("chests/buried_treasure"),
         new ResourceLocation("chests/end_city_treasure"),
         new ResourceLocation("chests/pillager_outpost"),
         new ResourceLocation("chests/simple_dungeon"),
         new ResourceLocation("chests/spawn_bonus_chest"),
         new ResourceLocation("chests/stronghold_library"),
         new ResourceLocation("chests/woodland_mansion")
      );
   }

   public static void registerModification(Consumer<Builder> modifier, ResourceLocation... lootTables) {
      for (ResourceLocation lootTable : lootTables) {
         modifications.put(lootTable, modifier);
      }
   }

   private static void addMaskPool(Builder builder) {
      builder.withPool(
         LootPool.lootPool()
            .add(
               LootItem.lootTableItem((ItemLike)JItemRegistry.CINDERELLA_MASK.get())
                  .setWeight(1)
                  .apply(
                     new net.minecraft.world.level.storage.loot.functions.SetEnchantmentsFunction.Builder()
                        .withEnchantment(CinderellasKissEnchantment.INSTANCE, BinomialDistributionGenerator.binomial(3, 0.4F))
                  )
            )
            .add(
               LootItem.lootTableItem(Items.BOOK)
                  .setWeight(2)
                  .apply(
                     new net.minecraft.world.level.storage.loot.functions.SetEnchantmentsFunction.Builder()
                        .withEnchantment(CinderellasKissEnchantment.INSTANCE, ConstantValue.exactly(1.0F))
                  )
                  .apply(
                     new net.minecraft.world.level.storage.loot.functions.SetEnchantmentsFunction.Builder(true)
                        .withEnchantment(CinderellasKissEnchantment.INSTANCE, BinomialDistributionGenerator.binomial(2, 0.25F))
                  )
            )
            .when(LootItemRandomChanceCondition.randomChance(0.08F))
      );
      builder.withPool(
         LootPool.lootPool().add(LootItem.lootTableItem((ItemLike)JItemRegistry.STONE_MASK.get())).when(LootItemRandomChanceCondition.randomChance(0.04F))
      );
   }
}
