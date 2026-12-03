package net.samuel.softandwet.common.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.samuel.softandwet.common.BubbleKind;
import net.samuel.softandwet.registry.SoftAndWetRegistries;

public final class HeldCollectBubbleEntity extends SoftAndWetBubbleEntity {
   public HeldCollectBubbleEntity(EntityType<? extends HeldCollectBubbleEntity> type, Level level) {
      super(type, level);
   }

   public HeldCollectBubbleEntity(Level level, LivingEntity owner) {
      super(
         (EntityType<? extends SoftAndWetBubbleEntity>)SoftAndWetRegistries.BUBBLE_COLLECT_HELD_ENTITY.get(),
         level,
         owner,
         BubbleKind.COLLECT,
         SoftAndWetBubbleEntity.Mode.ITEM_RETURN,
         2147483647
      );
   }
}
