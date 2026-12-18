package com.blockclover.farming;

import com.blockclover.network.FarmMotionPayload;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public final class FarmVisit {
   @Nullable
   FarmSites.Row row;
   String screen = "";
   @Nullable
   KitchenService.KitchenSession cook;
   int step;
   int rotation;
   int reserve;
   int kept;
   String keptCrop = "";
   long started = -1L;
   long mealEnd = -1L;
   long lastUse = -1L;
   long revision;
   @Nullable
   FarmMotionPayload briefMotion;
   @Nullable
   FarmVisit.Offer offer;
   long window = -1L;
   long fullNotice = -1L;
   int requests;
   boolean heating;

   boolean acceptsRequest(long now) {
      if (this.window < 0L || now - this.window >= 20L || now < this.window) {
         this.window = now;
         this.requests = 0;
      }

      return ++this.requests <= 15;
   }

   boolean active() {
      return this.row != null || this.screen.equals("stove") || this.cook != null || this.offer != null || this.briefMotion != null;
   }

   boolean tellFull(long now) {
      if (this.fullNotice >= 0L && now >= this.fullNotice && now - this.fullNotice < 100L) {
         return false;
      } else {
         this.fullNotice = now;
         return true;
      }
   }

   void leaveRow() {
      this.row = null;
      this.reserve = 0;
      this.kept = 0;
      this.keptCrop = "";
      this.step = 0;
      this.started = -1L;
   }

   record Offer(UUID giver, UUID receiver, int slot, String item) {
   }
}
