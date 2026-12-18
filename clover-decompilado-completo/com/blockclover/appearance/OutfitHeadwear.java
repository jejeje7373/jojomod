package com.blockclover.appearance;

import com.google.gson.JsonObject;
import org.jspecify.annotations.Nullable;

public final class OutfitHeadwear {
   private OutfitHeadwear() {
   }

   @Nullable
   public static OutfitHeadwear.Entry forOutfit(String outfit) {
      return Customization.get().headwear().get(outfit);
   }

   public static CloverAppearance wear(CloverAppearance look, String outfit, boolean show) {
      OutfitHeadwear.Entry piece = forOutfit(outfit);
      return look.with("outfit", outfit).with("headpiece", show && piece != null ? piece.id() : "none");
   }

   public static String displayedMark(CloverAppearance look, String mark) {
      OutfitHeadwear.Entry piece = forOutfit(look.outfit());
      boolean covered = piece != null
         && piece.id().equals(look.headpiece())
         && (mark.startsWith("witch_hat_") || !piece.open() && mark.startsWith("devil_horns_"));
      return covered ? "none" : mark;
   }

   public record Entry(String id, String label, boolean open, double top) {
      static OutfitHeadwear.Entry read(JsonObject value) {
         return new OutfitHeadwear.Entry(
            value.get("id").getAsString(),
            value.get("label").getAsString(),
            value.has("open") && value.get("open").getAsBoolean(),
            value.has("top") ? value.get("top").getAsDouble() : 0.0
         );
      }
   }
}
