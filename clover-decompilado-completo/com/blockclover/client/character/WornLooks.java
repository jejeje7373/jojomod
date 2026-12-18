package com.blockclover.client.character;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

final class WornLooks<T> {
   private final Int2ObjectOpenHashMap<T> worn = new Int2ObjectOpenHashMap();
   private final Object2IntOpenHashMap<String> owners = new Object2IntOpenHashMap();
   private final Set<String> deferred = new HashSet<>();
   private final Set<String> pending = new HashSet<>();
   private final Function<T, List<String>> sources;
   private boolean changed;

   WornLooks(Function<T, List<String>> sources) {
      this.sources = sources;
   }

   @Nullable
   T current(int actor) {
      return (T)this.worn.get(actor);
   }

   @Nullable
   T resolve(int actor, @Nullable T ready) {
      T current = (T)this.worn.get(actor);
      if (ready != null && ready != current) {
         for (String key : this.sources.apply(ready)) {
            this.owners.addTo(key, 1);
         }

         this.worn.put(actor, ready);
         this.changed = true;
         if (current != null) {
            this.drop(current);
         }

         return ready;
      } else {
         return current;
      }
   }

   void leave(int actor) {
      T old = (T)this.worn.remove(actor);
      if (old != null) {
         this.drop(old);
      }
   }

   private void drop(T old) {
      this.changed = true;

      for (String key : this.sources.apply(old)) {
         if (this.owners.addTo(key, -1) == 1) {
            this.owners.removeInt(key);
            if (this.deferred.remove(key)) {
               this.pending.add(key);
            }
         }
      }
   }

   void evicted(Set<String> keys) {
      this.pending.addAll(keys);
   }

   Set<String> releases(Predicate<String> cached) {
      if (this.pending.isEmpty()) {
         return Set.of();
      } else {
         Set<String> result = new HashSet<>();

         for (String key : this.pending) {
            if (!cached.test(key)) {
               if (this.owners.containsKey(key)) {
                  this.deferred.add(key);
               } else {
                  result.add(key);
               }
            }
         }

         this.pending.clear();
         return result;
      }
   }

   Collection<T> values() {
      return this.worn.values();
   }

   boolean takeChanged() {
      boolean result = this.changed;
      this.changed = false;
      return result;
   }

   void reloaded() {
      this.changed = true;
      this.deferred.clear();
      this.pending.clear();
   }

   void clear() {
      this.reloaded();
      this.worn.clear();
      this.owners.clear();
   }
}
