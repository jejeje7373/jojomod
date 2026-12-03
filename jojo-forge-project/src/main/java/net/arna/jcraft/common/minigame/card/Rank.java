package net.arna.jcraft.common.minigame.card;

import java.util.Comparator;

public enum Rank {
   AS,
   TWO,
   THREE,
   FOUR,
   FIVE,
   SIX,
   SEVEN,
   EIGHT,
   NINE,
   TEN,
   JACK,
   QUEEN,
   KING;

   public int pokerValue() {
      return this == AS ? 13 : this.ordinal();
   }

   public static Comparator<Card> createComparator(boolean asHighest) {
      return !asHighest ? Comparator.comparing(Card::rank) : Comparator.comparing(card -> card.rank() == AS ? 13 : card.rank().ordinal());
   }
}
