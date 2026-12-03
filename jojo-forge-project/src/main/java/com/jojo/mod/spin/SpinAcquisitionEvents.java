package com.jojo.mod.spin;

import com.jojo.mod.registry.ModItems;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE
)
public final class SpinAcquisitionEvents {
   private SpinAcquisitionEvents() {
   }

   @SubscribeEvent
   public static void onLootTableLoad(LootTableLoadEvent event) {
      if (BuiltInLootTables.DESERT_PYRAMID.equals(event.getName()) && event.getTable().getPool("jojo_gyro_lesson_note") == null) {
         event.getTable()
            .addPool(
               LootPool.lootPool()
                  .name("jojo_gyro_lesson_note")
                  .setRolls(ConstantValue.exactly(1.0F))
                  .when(LootItemRandomChanceCondition.randomChance(0.35F))
                  .add(LootItem.lootTableItem((ItemLike)ModItems.SPIN_LESSON_NOTE.get()))
                  .build()
            );
      }
   }
}
