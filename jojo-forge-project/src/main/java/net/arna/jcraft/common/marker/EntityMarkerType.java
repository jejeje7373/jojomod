package net.arna.jcraft.common.marker;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import lombok.NonNull;
import net.arna.jcraft.common.util.TriConsumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.NotNull;

public class EntityMarkerType implements MarkerSavePredicate<UUID, Entity>, MarkerLoadPredicate<EntityMarker>, MarkerType<UUID, Entity, EntityMarker> {
   @NonNull
   protected final MarkerSavePredicate<UUID, Entity> savePredicate;
   @NonNull
   protected final MarkerLoadPredicate<EntityMarker> loadPredicate;
   @NonNull
   protected final Set<ResourceLocation> ids = new HashSet<>();
   @NonNull
   protected final EntityDataHandler dataHandler;

   public EntityMarkerType(
      @NonNull Predicate<Entity> savePredicate,
      @NonNull MarkerLoadPredicate<EntityMarker> loadPredicate,
      @NonNull Collection<ResourceLocation> ids,
      @NonNull EntityDataHandler dataHandler
   ) {
      this((id, entity) -> savePredicate.test(entity), loadPredicate, ids, dataHandler);
      if (savePredicate == null) {
         throw new NullPointerException("savePredicate is marked non-null but is null");
      } else if (loadPredicate == null) {
         throw new NullPointerException("loadPredicate is marked non-null but is null");
      } else if (ids == null) {
         throw new NullPointerException("ids is marked non-null but is null");
      } else if (dataHandler == null) {
         throw new NullPointerException("dataHandler is marked non-null but is null");
      }
   }

   public EntityMarkerType(
      @NonNull MarkerSavePredicate<UUID, Entity> savePredicate,
      @NonNull MarkerLoadPredicate<EntityMarker> loadPredicate,
      @NonNull Collection<ResourceLocation> ids,
      @NonNull EntityDataHandler dataHandler
   ) {
      if (savePredicate == null) {
         throw new NullPointerException("savePredicate is marked non-null but is null");
      } else if (loadPredicate == null) {
         throw new NullPointerException("loadPredicate is marked non-null but is null");
      } else if (ids == null) {
         throw new NullPointerException("ids is marked non-null but is null");
      } else if (dataHandler == null) {
         throw new NullPointerException("dataHandler is marked non-null but is null");
      } else {
         this.savePredicate = savePredicate;
         this.loadPredicate = loadPredicate;
         this.ids.addAll(ids);
         this.dataHandler = dataHandler;
      }
   }

   public Set<ResourceLocation> getIds() {
      return Collections.unmodifiableSet(this.ids);
   }

   public Set<ResourceLocation> getOrderedIds() {
      List<ResourceLocation> orderedIds = new ArrayList<>(this.ids);
      Collections.sort(orderedIds);
      return new LinkedHashSet<>(orderedIds);
   }

   public boolean shouldSave(@NonNull UUID id, @NonNull Entity object) {
      if (id == null) {
         throw new NullPointerException("id is marked non-null but is null");
      } else if (object == null) {
         throw new NullPointerException("object is marked non-null but is null");
      } else {
         return this.savePredicate.shouldSave(id, object);
      }
   }

   public boolean shouldLoad(@NonNull EntityMarker marker, @NonNull ServerLevel level) {
      if (marker == null) {
         throw new NullPointerException("marker is marked non-null but is null");
      } else if (level == null) {
         throw new NullPointerException("level is marked non-null but is null");
      } else {
         return this.loadPredicate.shouldLoad(marker, level);
      }
   }

   @NotNull
   public EntityMarker save(@NonNull UUID id, @NonNull Entity object) {
      if (id == null) {
         throw new NullPointerException("id is marked non-null but is null");
      } else if (object == null) {
         throw new NullPointerException("object is marked non-null but is null");
      } else {
         CompoundTag compoundTag = new CompoundTag();

         for (ResourceLocation loc : this.ids) {
            if (this.dataHandler.predicate().test(loc, object)) {
               this.dataHandler.extractor().accept(loc, object, compoundTag);
            }
         }

         return new EntityMarker(id, compoundTag);
      }
   }

   @NonNull
   public Optional<Pair<UUID, Entity>> load(@NonNull EntityMarker marker, @NonNull ServerLevel level) {
      if (marker == null) {
         throw new NullPointerException("marker is marked non-null but is null");
      } else if (level == null) {
         throw new NullPointerException("level is marked non-null but is null");
      } else {
         CompoundTag compoundTag = marker.state();
         Entity entity = level.getEntity(marker.id());
         if (entity == null) {
            return Optional.empty();
         } else {
            for (ResourceLocation loc : this.ids) {
               if (this.dataHandler.predicate().test(loc, entity)) {
                  this.dataHandler.injector().accept(loc, entity, compoundTag);
               }
            }

            return Optional.of(Pair.of(marker.id(), entity));
         }
      }
   }

   @NonNull
   public EntityMarkerType and(@NonNull MarkerSavePredicate<UUID, Entity> other) {
      if (other == null) {
         throw new NullPointerException("other is marked non-null but is null");
      } else {
         return new EntityMarkerType(this.savePredicate.and(other), this.loadPredicate, this.ids, this.dataHandler);
      }
   }

   @NonNull
   public EntityMarkerType or(@NonNull MarkerSavePredicate<UUID, Entity> other) {
      if (other == null) {
         throw new NullPointerException("other is marked non-null but is null");
      } else {
         return new EntityMarkerType(this.savePredicate.or(other), this.loadPredicate, this.ids, this.dataHandler);
      }
   }

   @NonNull
   public EntityMarkerType negateSave() {
      return new EntityMarkerType(this.savePredicate.negateSave(), this.loadPredicate, this.ids, this.dataHandler);
   }

   @NotNull
   public static EntityMarkerType defaultType(
      @NotNull Set<ResourceLocation> rewindIds,
      @NotNull TriConsumer<ResourceLocation, Entity, CompoundTag> extractor,
      @NotNull TriConsumer<ResourceLocation, Entity, CompoundTag> injector
   ) {
      return new EntityMarkerType(entity -> true, Predicates.DEFAULT_LOAD, rewindIds, new EntityDataHandler(Predicates.fromSet(rewindIds), extractor, injector));
   }

   @NonNull
   public MarkerSavePredicate<UUID, Entity> getSavePredicate() {
      return this.savePredicate;
   }

   @NonNull
   public MarkerLoadPredicate<EntityMarker> getLoadPredicate() {
      return this.loadPredicate;
   }

   @NonNull
   public EntityDataHandler getDataHandler() {
      return this.dataHandler;
   }
}
