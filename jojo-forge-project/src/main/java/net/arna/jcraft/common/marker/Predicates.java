package net.arna.jcraft.common.marker;

import java.util.Collection;
import java.util.function.BiPredicate;
import lombok.NonNull;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

public interface Predicates {
   MarkerLoadPredicate<EntityMarker> DEFAULT_LOAD = (entityMarker, serverLevel) -> {
      Entity entity = serverLevel.getEntity(entityMarker.id());
      return entity != null && entity.isAlive() && (!(entity instanceof ServerPlayer player) || !player.isSpectator() && !player.isCreative());
   };

   static BiPredicate<ResourceLocation, Entity> fromSet(@NonNull Collection<ResourceLocation> ids) {
      if (ids == null) {
         throw new NullPointerException("ids is marked non-null but is null");
      } else {
         return (id, entity) -> ids.contains(id);
      }
   }
}
