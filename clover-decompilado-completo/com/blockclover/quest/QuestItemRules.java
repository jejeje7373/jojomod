package com.blockclover.quest;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

public final class QuestItemRules {
   private QuestItemRules() {
   }

   public static <T> List<Integer> stashSlots(List<T> slots, Predicate<T> questItem, boolean keepInventory) {
      List<Integer> out = new ArrayList<>();
      if (keepInventory) {
         return out;
      } else {
         for (int i = 0; i < slots.size(); i++) {
            if (questItem.test(slots.get(i))) {
               out.add(i);
            }
         }

         return out;
      }
   }

   public static <T> List<T> giveBack(List<T> stash, Predicate<T> give) {
      List<T> left = new ArrayList<>();

      for (T stack : stash) {
         if (!give.test(stack)) {
            left.add(stack);
         }
      }

      return left;
   }
}
