package net.arna.jcraft.api.stand;

import java.util.function.Supplier;
import net.arna.jcraft.api.IAttackerType;
import net.arna.jcraft.common.data.AttackerDataLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

public class StandType implements IAttackerType {
   private final ResourceLocation id;
   private final Supplier<? extends EntityType<? extends StandEntity<?, ?>>> entityType;

   public EntityType<? extends StandEntity<?, ?>> getEntityType() {
      return (EntityType<? extends StandEntity<?, ?>>)this.entityType.get();
   }

   public StandData getData() {
      return AttackerDataLoader.getStandData(this.getId());
   }

   public StandEntity<?, ?> createEntity(Level level) {
      return (StandEntity<?, ?>)this.getEntityType().create(level);
   }

   @Override
   public final String kind() {
      return "stand";
   }

   @Override
   public String toString() {
      return "StandType(id=" + this.getId() + ", entityType=" + this.getEntityType() + ")";
   }

   @Override
   public ResourceLocation getId() {
      return this.id;
   }

   private StandType(ResourceLocation id, Supplier<? extends EntityType<? extends StandEntity<?, ?>>> entityType) {
      this.id = id;
      this.entityType = entityType;
   }

   public static StandType of(ResourceLocation id, Supplier<? extends EntityType<? extends StandEntity<?, ?>>> entityType) {
      return new StandType(id, entityType);
   }
}
