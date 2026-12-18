package com.blockclover.combat.magic;

import java.util.List;

public record BanditRoll(String element, List<String> spells, String cover) {
   public static final BanditRoll NONE = new BanditRoll("", List.of(), "");

   public BanditRoll(String element, List<String> spells, String cover) {
      spells = List.copyOf(spells);
      this.element = element;
      this.spells = spells;
      this.cover = cover;
   }

   public boolean present() {
      return !this.element.isEmpty();
   }

   public String label() {
      return this.present() ? this.element + ": " + String.join(", ", this.spells) : "";
   }
}
