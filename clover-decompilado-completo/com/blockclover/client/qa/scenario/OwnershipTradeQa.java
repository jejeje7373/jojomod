package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.appearance.Customization;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.economy.Wallet;
import com.blockclover.economy.WalletState;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmCatalog;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.relic.RelicState;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollState;
import com.blockclover.trade.TradePayloads;
import com.blockclover.trade.TradeRules;
import com.blockclover.trade.TradeService;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

final class OwnershipTradeQa {
   private OwnershipTradeQa() {
   }

   static void check(ServerPlayer owner, ServerPlayer other, ClientAudit.Script audit) throws Exception {
      WalletState otherWallet = Wallet.state(other);
      CloverAppearance otherLook = CloverAppearances.stored(other);
      RerollState otherRolls = CloverRerolls.of(other);
      CloverAppearanceRules.Choice outfit = new CloverAppearanceRules.Choice("outfit", "vanessa_black_bulls");
      CloverAppearanceRules.Choice hat = new CloverAppearanceRules.Choice("headpiece", "vanessa_hat");
      WalletState wallet = new WalletState(2100L, 0L, List.of(outfit.option()), List.of(), List.of());
      Wallet.set(owner, wallet);
      Customization.Answer worn = CloverAppearances.customize(owner, List.of(outfit, hat));
      CloverAppearance look = CloverAppearances.stored(owner);
      Customization.Answer refusedOutfit = CloverAppearances.customize(other, List.of(outfit));
      Customization.Answer refusedHat = CloverAppearances.customize(other, List.of(hat));
      HageQa.result(
         audit,
         "paid_wardrobe_owner_only",
         worn == Customization.Answer.OK
            && look.outfit().equals(outfit.option())
            && look.headpiece().equals(hat.option())
            && refusedOutfit != Customization.Answer.OK
            && refusedHat != Customization.Answer.OK
            && otherLook.equals(CloverAppearances.stored(other)),
         "owner=" + worn + " other outfit=" + refusedOutfit + " hat=" + refusedHat
      );
      CloverGrimoires.Book bound = CloverPlayerGrimoire.owned(owner);
      String stored = bound != null && bound.id().equals("sekke") ? "magna" : "sekke";
      RerollState rolls = new RerollState(2, 3, 4, true, 2, List.of(stored, ""), "");
      CloverRerolls.set(owner, rolls);
      ArrayList<String> ids = new ArrayList<>(List.of("grimoire_reroll", "race_reroll", "status_reroll", "bag", "slot", stored, outfit.option(), hat.option()));
      if (bound != null) {
         ids.add(bound.id());
      }

      RelicState relic = (RelicState)owner.getData(CloverAttachments.RELIC);
      relic.counts().keySet().stream().filter(id -> id.startsWith("scroll_")).findFirst().ifPresent(ids::add);
      relic.ownedTomes().keySet().stream().findFirst().ifPresent(ids::add);
      RoadTrinkets.Owned ring = new RoadTrinkets.Owned("qa-ring", "chapel_bell_ring", "common", false, "qa");
      String crop = FarmCatalog.items().keySet().iterator().next();
      RoadTrinkets.Collection trinkets = RoadTrinkets.of(owner);
      FarmBasket basket = (FarmBasket)owner.getData(CloverAttachments.FARM_BASKET);

      try {
         owner.setData(CloverAttachments.ROAD_TRINKETS, trinkets.plus(ring));
         owner.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, List.of(crop)));
         String refusal = TradeService.requestRefusal(owner, other.getUUID());
         HageQa.result(audit, "ownership_trade_available", refusal == null, "refusal=" + refusal);
         TradeService.receive(owner, TradePayloads.ActionPayload.request(TradePayloads.Action.REQUEST, other.getUUID()));
         TradeService.receive(other, TradePayloads.ActionPayload.request(TradePayloads.Action.ACCEPT_REQUEST, owner.getUUID()));
         TradePayloads.TradeView start = TradeService.view(owner).trade().orElseThrow();

         for (String id : ids) {
            TradeService.receive(owner, TradePayloads.ActionPayload.trade(TradePayloads.Action.ADD_TRINKET, start, id, 0L));
         }

         for (String id : List.of(stored, "grimoire_reroll", outfit.option())) {
            TradeService.receive(owner, TradePayloads.ActionPayload.trade(TradePayloads.Action.SET_FOOD, start, id, 1L));
         }

         TradeService.receive(owner, TradePayloads.ActionPayload.trade(TradePayloads.Action.SET_YULE, start, "", 1L));
         TradePayloads.TradeView denied = TradeService.view(owner).trade().orElseThrow();
         HageQa.result(
            audit,
            "paid_trade_refused",
            Wallet.premium(owner) > 0L
               && Wallet.yule(owner) == 0L
               && denied.version() == start.version()
               && denied.mine().trinkets().isEmpty()
               && denied.mine().food().isEmpty()
               && denied.mine().yule() == 0L
               && denied.mine().equals(TradeService.view(other).trade().orElseThrow().theirs()),
            "excluded=" + ids + " Mana Essence=" + Wallet.premium(owner) + " offered=" + denied.mine()
         );
         TradeService.receive(owner, TradePayloads.ActionPayload.trade(TradePayloads.Action.ADD_TRINKET, denied, ring.id(), 0L));
         TradePayloads.TradeView first = TradeService.view(owner).trade().orElseThrow();
         TradeService.receive(owner, TradePayloads.ActionPayload.trade(TradePayloads.Action.SET_FOOD, first, crop, 1L));
         TradePayloads.SideView offered = TradeService.view(other).trade().orElseThrow().theirs();
         HageQa.result(
            audit,
            "ordinary_trade_allowed",
            offered.trinkets().equals(List.of(ring)) && offered.food().equals(List.of(new TradeRules.Food(crop, 1))) && offered.yule() == 0L,
            "partner sees=" + offered
         );
      } finally {
         TradeService.view(other)
            .trade()
            .ifPresent(trade -> TradeService.receive(other, TradePayloads.ActionPayload.trade(TradePayloads.Action.CANCEL, trade, "", 0L)));
         owner.setData(CloverAttachments.ROAD_TRINKETS, trinkets);
         owner.setData(CloverAttachments.FARM_BASKET, basket);
      }

      HageQa.result(
         audit,
         "paid_trade_cancelled",
         TradeService.view(owner).trade().isEmpty()
            && TradeService.view(other).trade().isEmpty()
            && wallet.equals(Wallet.state(owner))
            && look.equals(CloverAppearances.stored(owner))
            && rolls.equals(CloverRerolls.of(owner))
            && otherWallet.equals(Wallet.state(other))
            && otherLook.equals(CloverAppearances.stored(other))
            && otherRolls.equals(CloverRerolls.of(other)),
         "cancelled, owner rerolls and bag=" + CloverRerolls.of(owner)
      );
   }
}
