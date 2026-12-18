package com.blockclover.client.ui.paint;

import java.util.List;

public record GrimoireBagView(
   int grimoireRerolls,
   int raceRerolls,
   int statusRerolls,
   boolean bagOwned,
   int slots,
   List<String> stored,
   String pending,
   int selected,
   int confirmDiscard,
   String section,
   long balance,
   boolean solo
) {
   public static final GrimoireBagView EMPTY = new GrimoireBagView(0, 0, 0, false, 0, List.of(), "", -1, -1, "pages");

   public GrimoireBagView(
      int grimoireRerolls,
      int raceRerolls,
      int statusRerolls,
      boolean bagOwned,
      int slots,
      List<String> stored,
      String pending,
      int selected,
      int confirmDiscard,
      String section
   ) {
      this(grimoireRerolls, raceRerolls, statusRerolls, bagOwned, slots, stored, pending, selected, confirmDiscard, section, -1L, false);
   }

   public GrimoireBagView(
      int grimoireRerolls,
      int raceRerolls,
      int statusRerolls,
      boolean bagOwned,
      int slots,
      List<String> stored,
      String pending,
      int selected,
      int confirmDiscard,
      String section,
      long balance,
      boolean solo
   ) {
      stored = List.copyOf(stored);
      this.grimoireRerolls = grimoireRerolls;
      this.raceRerolls = raceRerolls;
      this.statusRerolls = statusRerolls;
      this.bagOwned = bagOwned;
      this.slots = slots;
      this.stored = stored;
      this.pending = pending;
      this.selected = selected;
      this.confirmDiscard = confirmDiscard;
      this.section = section;
      this.balance = balance;
      this.solo = solo;
   }
}
