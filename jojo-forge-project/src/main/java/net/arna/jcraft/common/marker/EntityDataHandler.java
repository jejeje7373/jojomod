package net.arna.jcraft.common.marker;

import java.util.function.BiPredicate;
import lombok.NonNull;
import net.arna.jcraft.common.util.TriConsumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

public record EntityDataHandler(
   @NonNull BiPredicate<ResourceLocation, Entity> predicate,
   @NonNull TriConsumer<ResourceLocation, Entity, CompoundTag> extractor,
   @NonNull TriConsumer<ResourceLocation, Entity, CompoundTag> injector
) {
   public EntityDataHandler(
      @NonNull BiPredicate<ResourceLocation, Entity> predicate,
      @NonNull TriConsumer<ResourceLocation, Entity, CompoundTag> extractor,
      @NonNull TriConsumer<ResourceLocation, Entity, CompoundTag> injector
   ) {
      if (predicate == null) {
         throw new NullPointerException("predicate is marked non-null but is null");
      } else if (extractor == null) {
         throw new NullPointerException("extractor is marked non-null but is null");
      } else if (injector == null) {
         throw new NullPointerException("injector is marked non-null but is null");
      } else {
         this.predicate = predicate;
         this.extractor = extractor;
         this.injector = injector;
      }
   }
}
