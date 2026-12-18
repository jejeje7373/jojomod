package com.blockclover.client.qa.scenario;

import com.blockclover.client.economy.ClientShop;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.client.ui.relic.RelicChoiceScreen;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.economy.Wallet;
import com.blockclover.economy.WalletState;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollState;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;

public final class StoreLinksScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final Class<?> EDIT = CustomizeScreen.class;
   private static final Class<?> PROMPT = ConfirmLinkScreen.class;
   private StoreLinksScenario.Stock server;
   private StoreLinksScenario.Stock client;
   private int answers;
   private Screen parent;

   @Override
   public String description() {
      return "Mana Essence store URL, cancellation and unchanged wallet and rerolls in Inventory and Outfits";
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("arrival", ClientAudit.AnyScreen.class, 0.0F, 35.0F, mc -> {
         Screen screen = mc.gui.screen();
         if (screen instanceof DeathScreen) {
            return true;
         } else {
            if (screen instanceof RelicChoiceScreen || screen instanceof QuestMonthScreen) {
               screen.onClose();
            }

            return screen == null && mc.player != null && mc.player.isAlive() && mc.player.tickCount >= 20;
         }
      });
      script.waitFor("wallet_synced", GAME, 0.0F, 10.0F, mc -> ClientShop.state() != null);
      script.action("snapshot", GAME, 0.0F, (mc, log) -> {
         ClientShop.setVisitedDayOverride(ClientShop.currentUtcDay());
         this.server = StoreLinksScenario.Stock.server(mc);
         this.client = StoreLinksScenario.Stock.client(mc);
         this.answers = ClientShop.answerVersion();
      });
      GrimoireBagScenario.openSheet(script, "links");
      script.action("inventory_tab", SHEET, 0.4F, (mc, log) -> GrimoireBagScenario.click(mc, "tab.inventory"));
      this.verifyLink(
         script,
         "inventory",
         SHEET,
         mc -> mc.gui.screen() instanceof CloverStatSheetScreen sheet
            && "inventory".equals(sheet.tab())
            && GrimoireBagScenario.has(mc, "store.open")
            && !GrimoireBagScenario.has(mc, "store.confirm"),
         mc -> GrimoireBagScenario.click(mc, "store.open")
      );
      script.action("outfits_button", SHEET, 0.0F, (mc, log) -> GrimoireBagScenario.click(mc, "outfits"));
      this.verifyLink(script, "outfits", EDIT, mc -> outfits(mc, "shop"), mc -> CustomizeScenario.click(mc, "shop.web"));
      script.action("wardrobe_button", EDIT, 0.0F, (mc, log) -> CustomizeScenario.click(mc, "view.wardrobe"));
      this.verifyLink(script, "wardrobe", EDIT, mc -> outfits(mc, "wardrobe"), mc -> CustomizeScenario.click(mc, "shop.web"));
      script.action("daily_button", EDIT, 0.0F, (mc, log) -> CustomizeScenario.click(mc, "view.shop"));
      script.waitFor("daily_restored", EDIT, 0.2F, 15.0F, mc -> outfits(mc, "shop"));
      script.key("close_outfits", EDIT, 0.0F, 256);
      script.waitFor("inventory_restored", SHEET, 0.2F, 5.0F, mc -> GrimoireBagScenario.has(mc, "store.open"));
      GrimoireBagScenario.closeSheet(script, "links", 0.2F);
      script.done(GAME, 0.2F);
   }

   private static boolean outfits(Minecraft mc, String page) {
      return mc.gui.screen() instanceof CustomizeScreen screen
         && screen.drawn()
         && screen.view().inShop()
         && page.equals(screen.view().shopView())
         && !screen.view().busy()
         && screen.view().regions().stream().anyMatch(r -> r.id().equals("shop.web"));
   }

   private void verifyLink(ClientAudit.Script script, String tag, Class<?> screen, Predicate<Minecraft> ready, Consumer<Minecraft> click) {
      script.waitFor(tag + "_ready", screen, 0.2F, 20.0F, ready);
      script.action(tag + "_clear_hover", screen, 0.0F, (mc, log) -> mc.gui.screen().mouseMoved(-1.0, -1.0));
      script.capture(tag + "_store_button", screen, 0.3F);
      script.action(tag + "_click", screen, 0.0F, (mc, log) -> {
         this.parent = mc.gui.screen();
         click.accept(mc);
         if (!(mc.gui.screen() instanceof ConfirmLinkScreen)) {
            throw new IllegalStateException(tag + " did not open a link prompt");
         }
      });
      script.action(
         tag + "_url",
         PROMPT,
         0.2F,
         (mc, log) -> {
            String url = mc.gui
               .screen()
               .children()
               .stream()
               .filter(widget -> widget instanceof MultiLineTextWidget text && text.visible)
               .map(widget -> ((MultiLineTextWidget)widget).getMessage().getString())
               .findFirst()
               .orElseThrow();
            HageQa.result(log, tag + "_destination", CloverServerConfig.storeUrl().equals(url), url);
         }
      );
      script.capture(tag + "_store_prompt", PROMPT, 0.3F);
      script.key(tag + "_decline", PROMPT, 0.0F, 256);
      script.waitFor(tag + "_resumed", screen, 0.2F, 20.0F, mc -> mc.gui.screen() == this.parent && ready.test(mc));
      script.action(
         tag + "_unchanged",
         screen,
         0.0F,
         (mc, log) -> HageQa.result(
            log,
            tag + "_no_purchase",
            this.server.equals(StoreLinksScenario.Stock.server(mc))
               && this.client.equals(StoreLinksScenario.Stock.client(mc))
               && ClientShop.answerVersion() == this.answers,
            "wallet, receipts, rerolls, pending book and purchase answers"
         )
      );
   }

   @Override
   public void cleanup(Minecraft mc) {
      ClientShop.setVisitedDayOverride(null);
   }

   private record Stock(WalletState wallet, RerollState rolls) {
      static StoreLinksScenario.Stock server(Minecraft mc) throws Exception {
         return HageQa.onServer(mc, player -> new StoreLinksScenario.Stock(Wallet.state(player), CloverRerolls.of(player)));
      }

      static StoreLinksScenario.Stock client(Minecraft mc) {
         return new StoreLinksScenario.Stock(ClientShop.state().wallet(), CloverRerolls.of(mc.player));
      }
   }
}
