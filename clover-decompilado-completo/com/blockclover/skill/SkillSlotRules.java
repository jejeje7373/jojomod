package com.blockclover.skill;

import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.magic.GrimoireUnlockRules;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

public final class SkillSlotRules {
   public static final int BAR_SLOTS = 9;
   public static final String HILT_BASH = "asta_hilt_check";
   public static final String FLAME_DASH = "magna_cinder_step";
   public static final String RIME_WARD = "heath_rime_dial";
   public static final String RANSOM = "revchi_loose_end";
   public static final Map<String, Integer> RESERVED_CANON_SLOTS = Map.ofEntries(
      Map.entry("asta", 4),
      Map.entry("yuno", 4),
      Map.entry("noelle", 3),
      Map.entry("magna", 5),
      Map.entry("mimosa", 5),
      Map.entry("sekke", 4),
      Map.entry("heath", 6),
      Map.entry("lotus", 4),
      Map.entry("mars", 4),
      Map.entry("luck", 5),
      Map.entry("revchi", 2)
   );
   private static final Set<String> UNNUMBERED_MODES = Set.of("yuno_spirit_dive", "mimosa_princess_healing_flower_robe", "mars_heavy_armored_titan");

   private SkillSlotRules() {
   }

   @Nullable
   public static String requiresMode(@Nullable String moveId) {
      return "asta_hilt_check".equals(moveId) ? "asta_demon_slayer_sword" : null;
   }

   public static List<SkillSlotRules.Slot> slots(String book, SkillBuild build, Predicate<String> pageOpen) {
      List<String> canonIds = canonNumberedMoves(book);
      int reservedCount = Math.max(canonIds.size(), RESERVED_CANON_SLOTS.getOrDefault(book, canonIds.size()));
      return slots(book, canonIds, reservedCount, build, pageOpen);
   }

   public static List<SkillSlotRules.Slot> slots(
      String book, List<String> canonNumberedMoves, int reservedCanonSlots, SkillBuild build, Predicate<String> pageOpen
   ) {
      List<SkillSlotRules.Slot> out = new ArrayList<>(9);
      boolean modeOnBar = GrimoireUnlockRules.MODE_SLOT.contains(book);
      int canonCount = Math.min(9, Math.max(canonNumberedMoves.size(), reservedCanonSlots));

      for (int i = 0; i < canonCount; i++) {
         if (i < canonNumberedMoves.size()) {
            String moveId = canonNumberedMoves.get(i);
            int pageIndex = modeOnBar ? (i == 0 ? -1 : i - 1) : i;
            String reqMode = modeOnBar && i > 0 ? "asta_demon_slayer_sword" : null;
            out.add(new SkillSlotRules.Slot(i, SkillSlotRules.Kind.PAGE, moveId, null, pageIndex, pageOpen.test(moveId), reqMode));
         } else {
            String placeholder = "asta".equals(book) && i == 3 ? "asta_demon_dweller" : null;
            out.add(new SkillSlotRules.Slot(i, SkillSlotRules.Kind.RESERVED, placeholder, null, -1, false, null));
         }
      }

      SkillTreeDef.Tree tree = SkillTrees.get(book);
      if (tree != null && build != null && book.equals(build.book())) {
         for (SkillTreeDef.Node node : tree.nodes()) {
            if (out.size() >= 9) {
               break;
            }

            if (node.isActiveMove() && build.active(node.id())) {
               String moveId = node.activeMoveId(book);
               out.add(new SkillSlotRules.Slot(out.size(), SkillSlotRules.Kind.TREE, moveId, node.id(), -1, true, requiresMode(moveId)));
            }
         }
      }

      while (out.size() < 9) {
         out.add(new SkillSlotRules.Slot(out.size(), SkillSlotRules.Kind.FREE, null, null, -1, false, null));
      }

      return List.copyOf(out);
   }

   public static List<String> canonNumberedMoves(String book) {
      boolean modeOnBar = GrimoireUnlockRules.MODE_SLOT.contains(book);
      List<String> path = GrimoirePathRules.paths().getOrDefault(book, List.of());
      List<String> out = new ArrayList<>();

      for (String move : path) {
         if (modeOnBar || !UNNUMBERED_MODES.contains(move)) {
            out.add(move);
         }
      }

      return List.copyOf(out);
   }

   public static int slotOfTreeMove(String book, SkillBuild build, String moveId) {
      for (SkillSlotRules.Slot slot : slots(book, build, id -> true)) {
         if (slot.kind() == SkillSlotRules.Kind.TREE && moveId.equals(slot.moveId())) {
            return slot.slot();
         }
      }

      return -1;
   }

   @Nullable
   public static String treeMoveAt(String book, SkillBuild build, int slot) {
      if (slot >= 0 && slot < 9) {
         SkillSlotRules.Slot entry = slots(book, build, id -> true).get(slot);
         return entry.kind() == SkillSlotRules.Kind.TREE ? entry.moveId() : null;
      } else {
         return null;
      }
   }

   public static List<String> activeMoves(String book, SkillBuild build) {
      SkillTreeDef.Tree tree = SkillTrees.get(book);
      if (tree != null && build != null && book.equals(build.book())) {
         List<String> out = new ArrayList<>();

         for (SkillTreeDef.Node n : tree.nodes()) {
            if (n.isActiveMove() && build.active(n.id())) {
               String moveId = n.activeMoveId(book);
               if (moveId != null) {
                  out.add(moveId);
               }
            }
         }

         return List.copyOf(out);
      } else {
         return List.of();
      }
   }

   public static int nextSelectableSlot(List<SkillSlotRules.Slot> slots, int currentSlot, int delta, boolean modeActive) {
      if (!slots.isEmpty() && delta != 0) {
         int step = delta > 0 ? 1 : -1;
         int n = slots.size();
         int start = currentSlot >= 0 && currentSlot < n ? currentSlot : (step > 0 ? -1 : n);

         for (int offset = 1; offset <= n; offset++) {
            int idx = Math.floorMod(start + step * offset, n);
            if (slots.get(idx).selectable(modeActive)) {
               return idx;
            }
         }

         return -1;
      } else {
         return repairSelection(slots, currentSlot, modeActive);
      }
   }

   public static int repairSelection(List<SkillSlotRules.Slot> slots, int currentSlot, boolean modeActive) {
      if (currentSlot >= 0 && currentSlot < slots.size() && slots.get(currentSlot).selectable(modeActive)) {
         return currentSlot;
      } else {
         for (SkillSlotRules.Slot slot : slots) {
            if (slot.selectable(modeActive)) {
               return slot.slot();
            }
         }

         return -1;
      }
   }

   public static enum Kind {
      PAGE,
      RESERVED,
      TREE,
      FREE;
   }

   public record Slot(
      int slot, SkillSlotRules.Kind kind, @Nullable String moveId, @Nullable String nodeId, int pageIndex, boolean open, @Nullable String requiresMode
   ) {
      public boolean selectable(boolean modeActive) {
         if (!this.open) {
            return false;
         } else {
            return switch (this.kind) {
               case PAGE -> this.requiresMode == null || modeActive || this.moveId != null && this.moveId.equals(this.requiresMode);
               case RESERVED, FREE -> false;
               case TREE -> this.requiresMode == null || modeActive;
            };
         }
      }
   }
}
