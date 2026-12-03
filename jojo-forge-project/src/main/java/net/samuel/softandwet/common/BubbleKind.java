package net.samuel.softandwet.common;

import java.util.Locale;
import net.minecraft.network.chat.Component;

public enum BubbleKind {
   UTILITY("saw_bubble_utility", "White Bubble", -1),
   REMOVE("saw_bubble_remove", "Remove", -10311425),
   COLLECT("saw_bubble_collect", "Collect", -9444486),
   WEAPONIZED("saw_bubble_weaponized", "Weaponized", -43434);

   private final String serializedName;
   private final String displayName;
   private final int color;

   private BubbleKind(String serializedName, String displayName, int color) {
      this.serializedName = serializedName;
      this.displayName = displayName;
      this.color = color;
   }

   public String serializedName() {
      return this.serializedName;
   }

   public Component displayName() {
      return Component.translatable("softandwet.plunder." + this.name().toLowerCase(Locale.ROOT), new Object[]{this.displayName});
   }

   public int color() {
      return this.color;
   }

   public BubbleKind next() {
      BubbleKind[] values = values();
      return values[(this.ordinal() + 1) % values.length];
   }

   public BubbleKind previous() {
      BubbleKind[] values = values();
      return values[(this.ordinal() + values.length - 1) % values.length];
   }

   public static BubbleKind byId(int id) {
      BubbleKind[] values = values();
      return id >= 0 && id < values.length ? values[id] : UTILITY;
   }
}
