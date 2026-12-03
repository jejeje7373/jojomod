package net.arna.jcraft.common.marker;

import lombok.NonNull;

@FunctionalInterface
public interface MarkerSavePredicate<I, T> {
   MarkerSavePredicate<?, ?> ALL = (id, object) -> true;
   MarkerSavePredicate<?, ?> NONE = (id, object) -> false;

   boolean shouldSave(@NonNull I var1, @NonNull T var2);

   @NonNull
   default MarkerSavePredicate<I, T> and(@NonNull MarkerSavePredicate<I, T> other) {
      if (other == null) {
         throw new NullPointerException("other is marked non-null but is null");
      } else {
         return (id, object) -> this.shouldSave(id, object) && other.shouldSave(id, object);
      }
   }

   @NonNull
   default MarkerSavePredicate<I, T> or(@NonNull MarkerSavePredicate<I, T> other) {
      if (other == null) {
         throw new NullPointerException("other is marked non-null but is null");
      } else {
         return (id, object) -> this.shouldSave(id, object) || other.shouldSave(id, object);
      }
   }

   @NonNull
   default MarkerSavePredicate<I, T> negateSave() {
      return (id, object) -> !this.shouldSave(id, object);
   }

   static <J, U> MarkerSavePredicate<J, U> all() {
      return (MarkerSavePredicate<J, U>)ALL;
   }

   static <J, U> MarkerSavePredicate<J, U> none() {
      return (MarkerSavePredicate<J, U>)NONE;
   }
}
