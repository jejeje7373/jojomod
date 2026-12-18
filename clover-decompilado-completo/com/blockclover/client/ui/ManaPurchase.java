package com.blockclover.client.ui;

import com.blockclover.client.economy.ClientShop;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiIcons;
import com.blockclover.client.ui.paint.ManaEssenceIcon;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.sound.StatSheetSounds;
import com.blockclover.economy.ShopPayloads;
import com.blockclover.network.RerollActionPayload;
import com.blockclover.rerolls.RerollRules;
import com.blockclover.rerolls.RerollStore;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Util;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

public final class ManaPurchase {
   private static final String PREFIX = "blockclover.screen.stats.";
   private static final String CONFIRM = "store.confirm";
   private static final String OPEN = "store.open";
   private static final String CANCEL = "store.cancel";
   private final Screen parent;
   @Nullable
   private String displayed;
   @Nullable
   private String item;
   private long opened;
   private long sent;

   public ManaPurchase(Screen parent) {
      this.parent = parent;
   }

   public static long balance() {
      ShopPayloads.State shop = ClientShop.state();
      return shop == null ? -1L : shop.wallet().premium();
   }

   public void show(String id) {
      if (!this.open() && RerollStore.price(id) > 0) {
         if (balance() < 0L) {
            ClientShop.request();
         }

         this.item = id;
         this.displayed = null;
         this.opened = Util.getMillis();
         this.sent = 0L;
         StatSheetSounds.play("click");
      }
   }

   public boolean open() {
      return this.item != null;
   }

   @Nullable
   public ManaPurchase.Panel view() {
      return this.item == null ? null : new ManaPurchase.Panel(this.item, RerollStore.price(this.item), balance(), this.sent != 0L);
   }

   public void click(@Nullable String control) {
      if (this.item != null && this.sent == 0L) {
         if ("store.cancel".equals(control)) {
            this.item = null;
            StatSheetSounds.play("click");
         } else if ("store.open".equals(control)) {
            StatSheetSounds.play("click");
            StoreLink.open(this.parent);
         } else if ("store.confirm".equals(control)
            && "store.confirm".equals(this.displayed)
            && Util.getMillis() - this.opened >= 350L
            && balance() >= RerollStore.price(this.item)) {
            this.sent = Util.getMillis();
            ClientPacketDistributor.sendToServer(
               new RerollActionPayload(RerollRules.Action.BUY.ordinal(), RerollStore.price(this.item), this.item), new CustomPacketPayload[0]
            );
         }
      }
   }

   public void key(boolean cancel, boolean enter) {
      if (cancel) {
         this.click("store.cancel");
      } else if (enter && Util.getMillis() - this.opened >= 350L) {
         this.click(this.displayed);
      }
   }

   public boolean timedOut() {
      if (this.item != null && this.sent != 0L && Util.getMillis() - this.sent >= 8000L) {
         this.item = null;
         ClientShop.request();
         StatSheetSounds.play("refused");
         return true;
      } else {
         return false;
      }
   }

   @Nullable
   public String answer(String result) {
      if (this.item != null && this.sent != 0L) {
         String id = this.item;
         this.item = null;
         boolean ok = "ok".equals(result);
         StatSheetSounds.play(ok ? "saved" : "refused");
         return ok
            ? I18n.get("blockclover.screen.stats.reroll.purchased", new Object[]{title(id), number(RerollStore.price(id))})
            : I18n.get("blockclover.screen.stats.reroll." + result, new Object[0]);
      } else {
         return null;
      }
   }

   private static String title(String id) {
      return I18n.get("blockclover.shop.item." + id, new Object[0]);
   }

   private static String number(long n) {
      return n < 0L ? words("loading") : String.format(Locale.US, "%,d", n);
   }

   private static String words(String id, Object... args) {
      return I18n.get("blockclover.screen.stats.inv." + id, args);
   }

   public List<StatSheetLayout.Region> paint(CloverTexelSurface s, ManaPurchase.Panel m, @Nullable String hover, boolean overRoll) {
      StatSheetPaint.Pal p = StatSheetLayout.pal();
      s.clearClip();
      if (overRoll) {
         s.tint(0, 0, s.w, s.h, 525828, 0.72);
      } else {
         Arrays.fill(s.data, -1207433724);
      }

      int w = 396;
      int h = 176;
      int x = (s.w - w) / 2;
      int y = (s.h - h) / 2;
      int ix = x + 16;
      int iw = w - 32;
      StatSheetPaint.dropShadow(s, x, y, w, h, p, 4);
      StatSheetPaint.panel(s, x, y, w, h, p, "page", null, false, 67, 3, false);
      StatSheetPaint.cornerCap(s, x, y, "tl", p, 12);
      StatSheetPaint.cornerCap(s, x + w - 1, y, "tr", p, 12);
      StatSheetPaint.cornerCap(s, x, y + h - 1, "bl", p, 12);
      StatSheetPaint.cornerCap(s, x + w - 1, y + h - 1, "br", p, 12);
      StatSheetPaint.medallion(s, ix + 15, y + 28, 13, p, p.medal);
      String left = m.id();

      String icon = switch (left) {
         case "bag" -> "bag";
         case "slot" -> "slotPlus";
         case "race_reroll" -> "rerollRace";
         case "status_reroll" -> "rerollStatus";
         default -> "rerollGrim";
      };
      s.sprite(ix + 7, y + 20, CloverUiIcons.get("bag", icon), Map.of('h', p.gold.hOrL(), 'l', p.gold.l(), 'b', p.gold.b(), 'd', p.gold.d()));
      s.type(title(m.id()).toUpperCase(Locale.ROOT), ix + 38, y + 16, CloverTexelSurface.Text.of("display").colour(p.gold.hOrL()).tracking(2).shadow(p.ink));
      ManaEssenceIcon.draw(s, ix + 38, y + 26, 15);
      s.type(
         I18n.get("blockclover.screen.stats.bag.currency", new Object[0]), ix + 56, y + 32, CloverTexelSurface.Text.of("micro").colour(p.textDim).tracking(1)
      );
      s.type(words("desc." + m.id()), ix, y + 52, CloverTexelSurface.Text.of("text").colour(p.textDim).maxWidth(iw));
      StatSheetPaint.well(s, ix, y + 70, iw, 39, p, p.well);
      long left = m.balance() - m.price();
      boolean loading = m.balance() < 0L;
      boolean shortfall = left < 0L && !loading;
      String[] labels = new String[]{"balance", "price", shortfall ? "short" : "remaining"};
      long[] amounts = new long[]{m.balance(), m.price(), loading ? -1L : Math.abs(left)};

      for (int i = 0; i < 3; i++) {
         int mid = ix + 60 + i * 122;
         s.type(words(labels[i]), mid, y + 76, CloverTexelSurface.Text.of("micro").align(CloverTexelSurface.Align.CENTRE).tracking(1).colour(p.textDim));
         s.type(
            number(amounts[i]),
            mid,
            y + 89,
            CloverTexelSurface.Text.of("display")
               .align(CloverTexelSurface.Align.CENTRE)
               .maxWidth(112)
               .colour(i < 2 ? p.gold.hOrL() : (shortfall ? p.down : p.up))
         );
      }

      int by = y + 119;
      String next = !m.waiting() && !loading ? (shortfall ? "store.open" : "store.confirm") : null;
      if ("store.open".equals(this.displayed) && "store.confirm".equals(next)) {
         this.opened = Util.getMillis();
      }

      this.displayed = next;
      String label = m.waiting()
         ? words("wait")
         : (loading ? words("loading") : (shortfall ? I18n.get("blockclover.store.open", new Object[0]) : words("buy", number(m.price()))));
      StatSheetPaint.button(s, ix, by, 202, 26, p, this.displayed == null ? "off" : (this.displayed.equals(hover) ? "primaryHover" : "primary"), label, "micro");
      StatSheetPaint.button(s, ix + 210, by, iw - 210, 26, p, m.waiting() ? "off" : ("store.cancel".equals(hover) ? "hover" : "idle"), words("cancel"), "micro");
      if (m.waiting()) {
         return List.of();
      } else {
         s.type(
            words(loading ? "back" : (shortfall ? "store_keys" : "keys")),
            x + w / 2,
            y + 155,
            CloverTexelSurface.Text.of("micro").colour(p.textMute).align(CloverTexelSurface.Align.CENTRE).tracking(1)
         );
         StatSheetLayout.Region cancel = new StatSheetLayout.Region("store.cancel", ix + 210, by, iw - 210, 26);
         return this.displayed == null ? List.of(cancel) : List.of(new StatSheetLayout.Region(this.displayed, ix, by, 202, 26), cancel);
      }
   }

   public record Panel(String id, int price, long balance, boolean waiting) {
   }
}
