package net.samuel.softandwet.common.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.samuel.softandwet.common.BubbleKind;
import net.samuel.softandwet.registry.SoftAndWetRegistries;

public final class BubbleTrapEntity extends SoftAndWetBubbleEntity {
   public BubbleTrapEntity(EntityType<? extends BubbleTrapEntity> type, Level level) {
      super(type, level);
   }

   public BubbleTrapEntity(Level level, LivingEntity owner) {
      super(
         (EntityType<? extends SoftAndWetBubbleEntity>)SoftAndWetRegistries.BUBBLE_TRAP_ENTITY.get(),
         level,
         owner,
         BubbleKind.UTILITY,
         SoftAndWetBubbleEntity.Mode.CAPTURED,
         60
      );
   }
}
