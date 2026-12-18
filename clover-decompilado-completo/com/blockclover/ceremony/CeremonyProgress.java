package com.blockclover.ceremony;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.function.Supplier;

public record CeremonyProgress(int schema, boolean spoken, int leaf, boolean received, boolean deliveryPending, String book, boolean departed) {
   public static final int SCHEMA = 2;
   public static final String LEGACY_THREE_LEAF = "hage_three_leaf";
   public static final CeremonyProgress NEW = new CeremonyProgress(2, false, 0, false, false, "");
   public static final MapCodec<CeremonyProgress> CODEC = RecordCodecBuilder.mapCodec(
      instance -> instance.group(
            Codec.INT.optionalFieldOf("schema", 1).forGetter(CeremonyProgress::schema),
            Codec.BOOL.optionalFieldOf("spoken", false).forGetter(CeremonyProgress::spoken),
            Codec.INT.optionalFieldOf("leaf", 0).forGetter(CeremonyProgress::leaf),
            Codec.BOOL.optionalFieldOf("received", false).forGetter(CeremonyProgress::received),
            Codec.BOOL.optionalFieldOf("delivery_pending", false).forGetter(CeremonyProgress::deliveryPending),
            Codec.STRING.optionalFieldOf("book", "").forGetter(CeremonyProgress::book),
            Codec.BOOL.optionalFieldOf("departed", false).forGetter(CeremonyProgress::departed)
         )
         .apply(instance, CeremonyProgress::new)
   );

   public CeremonyProgress(int schema, boolean spoken, int leaf, boolean received, boolean deliveryPending, String book) {
      this(schema, spoken, leaf, received, deliveryPending, book, false);
   }

   public CeremonyProgress(int schema, boolean spoken, int leaf, boolean received) {
      this(schema, spoken, leaf, received, false, "");
   }

   public static boolean validLeaf(int leaf) {
      return leaf >= 3 && leaf <= 5;
   }

   public boolean supported() {
      return this.schema == 1 || this.schema == 2;
   }

   public boolean canDeliver() {
      return this.schema == 2 && this.received && this.deliveryPending && validLeaf(this.leaf) && !this.book.isEmpty();
   }

   public CeremonyProgress converse() {
      return new CeremonyProgress(this.schema, true, this.leaf, this.received, this.deliveryPending, this.book, this.departed);
   }

   public CeremonyProgress reserve(GrimoirePoolRules.Entry result) {
      return !validLeaf(this.leaf) && !this.received ? new CeremonyProgress(this.schema, this.spoken, result.leaf(), false, false, result.id()) : this;
   }

   public CeremonyProgress reserveAward(GrimoirePoolRules.Entry result) {
      return this.received ? this : new CeremonyProgress(this.schema, this.spoken, result.leaf(), false, false, result.id());
   }

   public CeremonyProgress receive(boolean delivered) {
      return validLeaf(this.leaf) && !this.book.isEmpty() && !this.received
         ? new CeremonyProgress(this.schema, this.spoken, this.leaf, true, !delivered, this.book)
         : this;
   }

   public CeremonyProgress delivered() {
      return new CeremonyProgress(this.schema, this.spoken, this.leaf, this.received, false, this.book, this.departed);
   }

   public CeremonyProgress leaveTower() {
      return this.schema == 2 && this.received && !this.departed
         ? new CeremonyProgress(this.schema, this.spoken, this.leaf, true, this.deliveryPending, this.book, true)
         : this;
   }

   public CeremonyProgress migrate(Supplier<GrimoirePoolRules.Entry> threeLeaf) {
      if (this.schema != 1) {
         return this;
      } else {
         String id = !validLeaf(this.leaf)
            ? ""
            : (this.leaf == 5 ? "asta" : (this.leaf == 4 ? "yuno" : (this.received && !this.deliveryPending ? "hage_three_leaf" : threeLeaf.get().id())));
         return new CeremonyProgress(2, this.spoken, this.leaf, this.received, this.deliveryPending, id);
      }
   }

   public String item() {
      GrimoirePoolRules.Entry entry = GrimoirePoolRules.entry(this.book);
      if (entry != null) {
         return entry.item();
      } else if ("hage_three_leaf".equals(this.book)) {
         return "hage_three_leaf_grimoire";
      } else {
         throw new IllegalStateException("No grimoire saved for " + this);
      }
   }

   public static String item(int leaf) {
      return switch (leaf) {
         case 4 -> "yuno_grimoire";
         case 5 -> "asta_grimoire";
         default -> throw new IllegalArgumentException("Several or no grimoires have " + leaf + " leaves");
      };
   }
}
