package com.jojo.mod.registry;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.MOD
)
public final class ModEntityAttributes {
   private ModEntityAttributes() {
   }

   @SubscribeEvent
   public static void onCreateAttributes(EntityAttributeCreationEvent event) {
      event.put(
         (EntityType)ModEntities.THE_WORLD_STAND.get(),
         Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 1.0).add(Attributes.MOVEMENT_SPEED, 0.0).add(Attributes.FOLLOW_RANGE, 64.0).build()
      );
      event.put(
         (EntityType)ModEntities.TUSK_STAND.get(),
         Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 1.0).add(Attributes.MOVEMENT_SPEED, 0.0).add(Attributes.FOLLOW_RANGE, 64.0).build()
      );
   }
}
