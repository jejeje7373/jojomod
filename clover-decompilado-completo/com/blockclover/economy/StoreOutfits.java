package com.blockclover.economy;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.appearance.Customization;
import com.blockclover.appearance.OutfitHeadwear;
import net.minecraft.server.level.ServerPlayer;

final class StoreOutfits {
   private StoreOutfits() {
   }

   static void removed(ServerPlayer player, String outfitId) {
      CloverAppearance look = CloverAppearances.stored(player);
      CloverAppearance next = afterRemoval(look, outfitId, Wallet.state(player));
      if (!next.equals(look)) {
         CloverAppearances.set(player, next);
      }
   }

   static CloverAppearance afterRemoval(CloverAppearance look, String outfitId, WalletState wallet) {
      if (!look.outfit().equals(outfitId)) {
         return look;
      } else {
         Customization options = Customization.get();
         if (!options.fields().get("outfit").options().contains(outfitId)
            && !OutfitShop.get().wearable(wallet.owned()).contains(new CloverAppearanceRules.Choice("outfit", outfitId))) {
            CloverAppearance next = look.with("outfit", options.startingLook().outfit());
            OutfitHeadwear.Entry piece = OutfitHeadwear.forOutfit(outfitId);
            return piece != null && piece.id().equals(look.headpiece()) ? next.with("headpiece", "none") : next;
         } else {
            return look;
         }
      }
   }
}
