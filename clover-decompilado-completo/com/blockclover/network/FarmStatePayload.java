package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmCatalog;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record FarmStatePayload(
   List<FarmBasket.Slot> slots,
   int visits,
   String screen,
   String recipe,
   int cookStep,
   String offerItem,
   String partner,
   boolean incoming,
   long revision,
   String notice
) implements CustomPacketPayload {
   public static final Type<FarmStatePayload> TYPE = new Type(BlockClover.id("farm_state"));
   public static final StreamCodec<FriendlyByteBuf, FarmStatePayload> STREAM_CODEC = CustomPacketPayload.codec(FarmStatePayload::write, FarmStatePayload::read);

   public FarmStatePayload(
      List<FarmBasket.Slot> slots,
      int visits,
      String screen,
      String recipe,
      int cookStep,
      String offerItem,
      String partner,
      boolean incoming,
      long revision,
      String notice
   ) {
      slots = List.copyOf(slots);
      this.slots = slots;
      this.visits = visits;
      this.screen = screen;
      this.recipe = recipe;
      this.cookStep = cookStep;
      this.offerItem = offerItem;
      this.partner = partner;
      this.incoming = incoming;
      this.revision = revision;
      this.notice = notice;
   }

   public FarmBasket asBasket() {
      return new FarmBasket(1, this.slots, this.visits);
   }

   public List<String> basket() {
      return this.asBasket().portions();
   }

   public int totalPortions() {
      int total = 0;

      for (FarmBasket.Slot s : this.slots) {
         total += s.count();
      }

      return total;
   }

   public int countOf(String id) {
      int total = 0;

      for (FarmBasket.Slot s : this.slots) {
         if (s.item().equals(id)) {
            total += s.count();
         }
      }

      return total;
   }

   public int roomFor(String id) {
      return this.asBasket().roomFor(id);
   }

   public boolean isFull() {
      return this.asBasket().isFull();
   }

   private static FarmStatePayload read(FriendlyByteBuf buf) {
      int count = buf.readVarInt();
      if (count >= 0 && count <= FarmCatalog.CAPACITY) {
         List<FarmBasket.Slot> slots = new ArrayList<>(count);
         int ingredients = 0;
         int i = 0;

         while (i < count) {
            String item = buf.readUtf(48);
            FarmCatalog.Item definition = FarmCatalog.items().get(item);
            if (definition == null) {
               throw new IllegalArgumentException("Unknown basket item");
            }

            if (definition.ingredient()) {
               ingredients++;
            }

            if (ingredients <= FarmCatalog.SECTION_SLOTS && i + 1 - ingredients <= FarmCatalog.SECTION_SLOTS) {
               int stack = buf.readVarInt();
               if (stack >= 1 && stack <= FarmCatalog.MAX_STACK) {
                  slots.add(new FarmBasket.Slot(item, stack));
                  i++;
                  continue;
               }

               throw new IllegalArgumentException("Invalid basket stack count");
            }

            throw new IllegalArgumentException("Invalid basket section size");
         }

         return new FarmStatePayload(
            slots,
            buf.readVarInt(),
            buf.readUtf(16),
            buf.readUtf(48),
            buf.readVarInt(),
            buf.readUtf(48),
            buf.readUtf(64),
            buf.readBoolean(),
            buf.readVarLong(),
            buf.readUtf(48)
         );
      } else {
         throw new IllegalArgumentException("Invalid basket size");
      }
   }

   private void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.slots.size());

      for (FarmBasket.Slot s : this.slots) {
         buf.writeUtf(s.item(), 48);
         buf.writeVarInt(s.count());
      }

      buf.writeVarInt(this.visits);
      buf.writeUtf(this.screen, 16);
      buf.writeUtf(this.recipe, 48);
      buf.writeVarInt(this.cookStep);
      buf.writeUtf(this.offerItem, 48);
      buf.writeUtf(this.partner, 64);
      buf.writeBoolean(this.incoming);
      buf.writeVarLong(this.revision);
      buf.writeUtf(this.notice, 48);
   }

   public Type<FarmStatePayload> type() {
      return TYPE;
   }
}
