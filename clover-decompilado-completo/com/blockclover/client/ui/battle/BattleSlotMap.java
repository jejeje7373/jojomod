package com.blockclover.client.ui.battle;

import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillSlotRules;
import java.util.List;
import java.util.function.Predicate;

public final class BattleSlotMap {
   private BattleSlotMap() {
   }

   public static List<SkillSlotRules.Slot> slots(String book, SkillBuild build, Predicate<String> pageOpen) {
      return SkillSlotRules.slots(book, build, pageOpen);
   }

   public static boolean isSelectable(SkillSlotRules.Slot slot) {
      return !slot.open() ? false : slot.kind() == SkillSlotRules.Kind.PAGE && slot.pageIndex() >= 0 || slot.kind() == SkillSlotRules.Kind.TREE;
   }

   public static int wheelPick(List<SkillSlotRules.Slot> slots, int currentSlot, int wheel) {
      if (slots != null && !slots.isEmpty() && wheel != 0) {
         int n = Math.min(slots.size(), 9);
         int start = currentSlot >= 0 && currentSlot < n ? currentSlot : 0;
         int step = -Integer.signum(wheel);
         int at = start;

         for (int i = 0; i < n; i++) {
            at = Math.floorMod(at + step, n);
            if (isSelectable(slots.get(at))) {
               return at;
            }
         }

         return -1;
      } else {
         return -1;
      }
   }

   public static int repairSlot(List<SkillSlotRules.Slot> slots, int currentSlot) {
      if (slots != null && !slots.isEmpty()) {
         int n = Math.min(slots.size(), 9);
         if (currentSlot >= 0 && currentSlot < n && isSelectable(slots.get(currentSlot))) {
            return currentSlot;
         } else {
            for (int i = 0; i < n; i++) {
               if (isSelectable(slots.get(i))) {
                  return i;
               }
            }

            return -1;
         }
      } else {
         return -1;
      }
   }

   public static int slotOfPage(List<SkillSlotRules.Slot> slots, int pageIndex) {
      if (slots != null && pageIndex >= 0) {
         for (SkillSlotRules.Slot s : slots) {
            if (s.kind() == SkillSlotRules.Kind.PAGE && s.pageIndex() == pageIndex) {
               return s.slot();
            }
         }

         return -1;
      } else {
         return -1;
      }
   }

   public static int treeSlotMask(List<SkillSlotRules.Slot> slots) {
      int mask = 0;
      if (slots == null) {
         return 0;
      } else {
         for (SkillSlotRules.Slot s : slots) {
            if (s.kind() == SkillSlotRules.Kind.TREE && s.open() && s.slot() >= 0 && s.slot() < 9) {
               mask |= 1 << s.slot();
            }
         }

         return mask;
      }
   }
}
