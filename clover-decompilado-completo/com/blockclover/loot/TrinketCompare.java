package com.blockclover.loot;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public final class TrinketCompare {
   private static final String L = "blockclover.loot.";
   private static final Set<String> LESS = Set.of("manaCostCut", "cooldownCut", "wardMelee", "wardMagic", "ward");
   private static final String HIDDEN = "hexSeconds";

   private TrinketCompare() {
   }

   public static String effectLine(LootPopupRules.Lang lang, LootRules.Row e) {
      String pct = LootPopupRules.number(e.pct());
      if (e.row().equals("focus") && "all".equals(e.element())) {
         return lang.tr("blockclover.loot.effect.focus_all", pct);
      } else if (e.row().equals("focus") && "anti_magic".equals(e.element())) {
         return lang.tr("blockclover.loot.effect.focus_anti_magic", pct);
      } else {
         return e.element() != null
            ? lang.tr("blockclover.loot.effect." + e.row(), pct, lang.tr("blockclover.loot.element." + e.element()))
            : lang.tr("blockclover.loot.effect." + e.row(), pct);
      }
   }

   private static LootRules.Base base(LootRules.Data d, String id) {
      return Objects.requireNonNull(LootRules.findBase(d, id), id);
   }

   public static TrinketCompare.Card describe(LootRules.Data d, LootPopupRules.Lang lang, LootRules.Wearer player, LootPopupRules.Item piece) {
      LootRules.Base base = base(d, piece.base());
      String rarity = piece.rarity();
      boolean fits = LootRules.canWear(d, base, player);
      List<String> effects = new ArrayList<>();

      for (LootRules.Row e : LootRules.value(d, base, rarity)) {
         if (!e.row().equals("hexSeconds")) {
            effects.add(effectLine(lang, e));
         }
      }

      if (base.perk() != null) {
         effects.add(
            lang.tr("blockclover.loot.effect.perk", lang.tr("blockclover.loot.perk." + base.perk() + ".name"), lang.tr("blockclover.loot.perk." + base.perk()))
         );
      }

      String fit = base.race() != null
         ? lang.tr("blockclover.loot." + (fits ? "fit.race" : "fit.race_only"), lang.tr("blockclover.loot.race_plural." + base.race()))
         : (
            base.element() != null
               ? lang.tr("blockclover.loot." + (fits ? "fit.element" : "fit.element_needs"), lang.tr("blockclover.loot.element." + base.element()))
               : lang.tr("blockclover.loot.fit.anyone")
         );
      return new TrinketCompare.Card(
         piece.id(),
         base.id(),
         rarity,
         lang.tr(LootPopupRules.nameKey(d, base.id())),
         lang.tr("blockclover.loot.rarity." + rarity),
         base.slot(),
         lang.tr("blockclover.loot.slot." + base.slot()),
         fits,
         base.race() != null || base.element() != null,
         fit,
         List.copyOf(effects)
      );
   }

   public static TrinketCompare.Compare compare(
      LootRules.Data d, LootPopupRules.Lang lang, LootRules.Wearer player, List<LootPopupRules.Item> worn, LootPopupRules.Item piece
   ) {
      TrinketCompare.Card card = describe(d, lang, player, piece);
      LootRules.Base base = base(d, piece.base());
      LootPopupRules.Item inSlot = null;

      for (LootPopupRules.Item w : worn) {
         if (base(d, w.base()).slot().equals(base.slot())) {
            inSlot = w;
            break;
         }
      }

      TrinketCompare.State state = inSlot != null && inSlot.id().equals(piece.id())
         ? TrinketCompare.State.WORN
         : (!card.fits() ? TrinketCompare.State.UNFIT : (inSlot == null ? TrinketCompare.State.EMPTY : TrinketCompare.State.SWAP));
      List<TrinketCompare.Delta> deltas = new ArrayList<>();
      if (state == TrinketCompare.State.SWAP) {
         LootRules.Base other = base(d, inSlot.base());
         List<LootRules.Worn> nowSet = new ArrayList<>();
         List<LootRules.Worn> thenSet = new ArrayList<>();

         for (LootPopupRules.Item wx : worn) {
            nowSet.add(new LootRules.Worn(wx.base(), wx.rarity()));
            if (wx != inSlot) {
               thenSet.add(new LootRules.Worn(wx.base(), wx.rarity()));
            }
         }

         thenSet.add(new LootRules.Worn(card.base(), card.rarity()));
         LootRules.Gear now = LootRules.gearRows(d, nowSet, player, false, false);
         LootRules.Gear then = LootRules.gearRows(d, thenSet, player, false, false);
         Set<String> keys = new LinkedHashSet<>();

         for (LootRules.Effect e : base.effects()) {
            keys.add(LootPopupRules.rowKey(e.row(), e.element()));
         }

         for (LootRules.Effect e : other.effects()) {
            keys.add(LootPopupRules.rowKey(e.row(), e.element()));
         }

         List<TrinketCompare.Delta> losses = new ArrayList<>();

         for (String key : keys) {
            double change = LootPopupRules.rowValue(then, key, player) - LootPopupRules.rowValue(now, key, player);
            if (!key.equals("hexSeconds") && change != 0.0) {
               String size = LootPopupRules.number(Math.abs(change));
               int colon = key.indexOf(58);
               String text = LESS.contains(colon < 0 ? key : key.substring(0, colon))
                  ? lang.tr("blockclover.loot." + (change > 0.0 ? "compare.less" : "compare.more"), size)
                  : (change > 0.0 ? "+" : "-") + size + "%";
               (change > 0.0 ? deltas : losses).add(new TrinketCompare.Delta(key, LootPopupRules.rowLabel(key, lang), text, change > 0.0));
            }
         }

         if (!Objects.equals(base.perk(), other.perk())) {
            if (base.perk() != null) {
               deltas.add(
                  new TrinketCompare.Delta(
                     "perk:" + base.perk(), lang.tr("blockclover.loot.perk." + base.perk() + ".name"), lang.tr("blockclover.loot.compare.gained"), true
                  )
               );
            }

            if (other.perk() != null) {
               losses.add(
                  new TrinketCompare.Delta(
                     "perk:" + other.perk(), lang.tr("blockclover.loot.perk." + other.perk() + ".name"), lang.tr("blockclover.loot.compare.lost"), false
                  )
               );
            }
         }

         deltas.addAll(losses);
      }

      String note = state == TrinketCompare.State.EMPTY
         ? lang.tr("blockclover.loot.compare.empty")
         : (
            state == TrinketCompare.State.UNFIT
               ? lang.tr("blockclover.loot.compare.unfit")
               : (state == TrinketCompare.State.SWAP && deltas.isEmpty() ? lang.tr("blockclover.loot.compare.same") : null)
         );
      return new TrinketCompare.Compare(
         state,
         card,
         state == TrinketCompare.State.SWAP ? describe(d, lang, player, inSlot) : null,
         List.copyOf(deltas),
         note,
         lang.tr("blockclover.loot.compare.worn"),
         lang.tr("blockclover.loot.compare.swap")
      );
   }

   public record Card(
      String id,
      String base,
      String rarity,
      String name,
      String tierName,
      String slot,
      String slotName,
      boolean fits,
      boolean restricted,
      String fit,
      List<String> effects
   ) {
   }

   public record Compare(
      TrinketCompare.State state,
      TrinketCompare.Card card,
      @Nullable TrinketCompare.Card worn,
      List<TrinketCompare.Delta> deltas,
      @Nullable String note,
      String wornTag,
      String swapTitle
   ) {
   }

   public record Delta(String key, String label, String text, boolean gain) {
   }

   public static enum State {
      WORN,
      UNFIT,
      EMPTY,
      SWAP;
   }
}
