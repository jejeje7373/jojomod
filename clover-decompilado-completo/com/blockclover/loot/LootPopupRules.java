package com.blockclover.loot;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public final class LootPopupRules {
   private LootPopupRules() {
   }

   public static String nameKey(LootRules.Data d, String base) {
      return d.road().stream().anyMatch(b -> b.id().equals(base)) ? "blockclover.gear." + base : "blockclover.loot.base." + base;
   }

   public static String rowKey(String row, @Nullable String element) {
      if (row.equals("focus") && "anti_magic".equals(element)) {
         return "meleeDamage";
      } else {
         return element != null ? row + ":" + element : row;
      }
   }

   public static String rowLabel(String key, LootPopupRules.Lang lang) {
      int colon = key.indexOf(58);
      if (colon < 0) {
         return lang.tr("blockclover.loot.row." + key);
      } else {
         String row = key.substring(0, colon);
         String element = key.substring(colon + 1);
         if (element.equals("all")) {
            return lang.tr("blockclover.loot.row.focus_all");
         } else {
            String name = lang.tr("blockclover.loot.element." + element);
            return lang.tr(row.equals("ward") ? "blockclover.loot.row.ward" : "blockclover.loot.row.focus", name);
         }
      }
   }

   public static double rowValue(LootRules.Gear gear, String key, LootRules.Wearer player) {
      int colon = key.indexOf(58);
      String row = colon < 0 ? key : key.substring(0, colon);
      String element = colon < 0 ? null : key.substring(colon + 1);
      if (row.equals("ward")) {
         return gear.ward().getOrDefault(element, 0.0);
      } else if (row.equals("focus")) {
         String e = "all".equals(element) ? (player.elements().isEmpty() ? null : player.elements().getFirst()) : element;
         return e == null ? 0.0 : gear.focus().getOrDefault(e, 0.0);
      } else {
         return gear.row(row);
      }
   }

   public static String number(double v) {
      return v == Math.rint(v) ? Long.toString((long)v) : Double.toString(v);
   }

   private static LootRules.Base base(LootRules.Data d, String id) {
      return Objects.requireNonNull(LootRules.findBase(d, id), id);
   }

   public static LootPopupRules.Card describe(
      LootRules.Data d,
      LootRules.Wearer player,
      String pool,
      List<LootPopupRules.Item> worn,
      List<LootPopupRules.Item> owned,
      LootPopupRules.Item piece,
      LootPopupRules.Lang lang
   ) {
      LootRules.Base base = base(d, piece.base());
      String tier = piece.rarity();
      boolean fits = LootRules.canWear(d, base, player);
      LootPopupRules.Item inSlot = null;

      for (LootPopupRules.Item w : worn) {
         if (base(d, w.base()).slot().equals(base.slot())) {
            inSlot = w;
            break;
         }
      }

      boolean isWorn = inSlot != null && inSlot.id().equals(piece.id());
      LootPopupRules.Item had = null;

      for (LootPopupRules.Item o : owned) {
         if (o.base().equals(piece.base()) && (had == null || LootRules.rarityOrder(d, o.rarity()) > LootRules.rarityOrder(d, had.rarity()))) {
            had = o;
         }
      }

      boolean upgrade = had != null && LootRules.rarityOrder(d, tier) > LootRules.rarityOrder(d, had.rarity());
      boolean noBetter = inSlot != null && inSlot.base().equals(piece.base()) && LootRules.rarityOrder(d, tier) <= LootRules.rarityOrder(d, inSlot.rarity());
      String fit;
      if (base.race() != null) {
         String plural = lang.tr("blockclover.loot.race_plural." + base.race());
         fit = lang.tr(fits ? "blockclover.loot.fit.race" : "blockclover.loot.fit.race_only", plural);
      } else if (base.element() != null) {
         String element = lang.tr("blockclover.loot.element." + base.element());
         fit = lang.tr(fits ? "blockclover.loot.fit.element" : "blockclover.loot.fit.element_needs", element);
      } else {
         fit = lang.tr("blockclover.loot.fit.any");
      }

      LootPopupRules.Action action = isWorn
         ? LootPopupRules.Action.WORN
         : (!fits ? LootPopupRules.Action.KEEP : (noBetter ? LootPopupRules.Action.AS_GOOD : LootPopupRules.Action.EQUIP));
      LootPopupRules.Tag tag = upgrade ? LootPopupRules.Tag.UPGRADE : (had != null && !isWorn ? LootPopupRules.Tag.DUPLICATE : null);
      String meta = lang.tr("blockclover.loot.slot." + base.slot())
         + "  /  "
         + lang.tr(base.isBound() ? "blockclover.loot.bound" : "blockclover.loot.pool." + pool);
      return new LootPopupRules.Card(
         piece,
         base,
         tier,
         lang.tr(nameKey(d, piece.base())),
         lang.tr("blockclover.loot.rarity." + tier),
         fits,
         fit,
         action,
         lang.tr(action.key),
         lang.tr(base.isBound() ? "blockclover.loot.plate.keepsake" : "blockclover.loot.popup.title"),
         meta,
         tag,
         tag == null ? null : lang.tr(tag.key)
      );
   }

   public static enum Action {
      EQUIP("blockclover.loot.popup.equip", LootPopupRules.Tone.UP),
      WORN("blockclover.loot.action.worn", LootPopupRules.Tone.UP),
      KEEP("blockclover.loot.action.keep", LootPopupRules.Tone.MUTE),
      AS_GOOD("blockclover.loot.action.as_good", LootPopupRules.Tone.MUTE);

      public final String key;
      public final LootPopupRules.Tone tone;

      private Action(String key, LootPopupRules.Tone tone) {
         this.key = key;
         this.tone = tone;
      }
   }

   public record Card(
      LootPopupRules.Item piece,
      LootRules.Base base,
      String tier,
      String name,
      String tierName,
      boolean fits,
      String fit,
      LootPopupRules.Action action,
      String actionText,
      String plate,
      String meta,
      @Nullable LootPopupRules.Tag tag,
      @Nullable String tagText
   ) {
   }

   public record Item(String id, String base, String rarity) {
   }

   @FunctionalInterface
   public interface Lang {
      String tr(String var1, Object... var2);
   }

   public static enum Tag {
      UPGRADE("blockclover.loot.tag.upgrade"),
      DUPLICATE("blockclover.loot.tag.duplicate");

      public final String key;

      private Tag(String key) {
         this.key = key;
      }
   }

   public static enum Tone {
      UP,
      MUTE;
   }
}
