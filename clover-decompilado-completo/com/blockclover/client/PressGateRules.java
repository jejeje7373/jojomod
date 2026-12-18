package com.blockclover.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class PressGateRules<M, K> {
   public static final int RELEASE = 0;
   public static final int PRESS = 1;
   public static final int REPEAT = 2;
   private final Set<K> down = new HashSet<>();
   private final Map<M, K> spent = (Map<M, K>)(new HashMap<>());

   public void input(K key, int action) {
      if (action == 0) {
         this.down.remove(key);
      } else {
         this.down.add(key);
         if (action == 1) {
            this.spent.values().removeIf(key::equals);
         }
      }
   }

   public boolean accept(M mapping, K key, boolean pressed) {
      K was = this.spent.get(mapping);
      if (was != null && !was.equals(key)) {
         this.spent.remove(mapping);
         was = null;
      }

      if (pressed && was == null) {
         if (this.down.contains(key)) {
            this.spent.put(mapping, key);
         }

         return true;
      } else {
         return false;
      }
   }
}
