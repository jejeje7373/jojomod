package net.arna.jcraft.common.marker;

import lombok.NonNull;
import net.minecraft.server.level.ServerLevel;

@FunctionalInterface
public interface MarkerLoadPredicate<M extends Marker<?, ?>> {
   boolean shouldLoad(@NonNull M var1, @NonNull ServerLevel var2);

   @NonNull
   default MarkerLoadPredicate<M> and(@NonNull MarkerLoadPredicate<M> other) {
      if (other == null) {
         throw new NullPointerException("other is marked non-null but is null");
      } else {
         return (marker, level) -> this.shouldLoad(marker, level) && other.shouldLoad(marker, level);
      }
   }

   @NonNull
   default MarkerLoadPredicate<M> or(@NonNull MarkerLoadPredicate<M> other) {
      if (other == null) {
         throw new NullPointerException("other is marked non-null but is null");
      } else {
         return (marker, level) -> this.shouldLoad(marker, level) || other.shouldLoad(marker, level);
      }
   }

   @NonNull
   default MarkerLoadPredicate<M> negateLoad() {
      return (marker, level) -> !this.shouldLoad(marker, level);
   }
}
