package com.blockclover.client.qa.scenario;

import com.blockclover.client.economy.ClientShop;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.client.ui.relic.RelicChoiceScreen;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.economy.ShopService;
import com.blockclover.economy.Wallet;
import com.blockclover.economy.WalletState;
import com.blockclover.loot.WorldEventRewards;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollState;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

public final class RerollStoreScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final Class<?> EDIT = CustomizeScreen.class;
   private static final long START = 5850L;
   private static final WalletState FUNDED = new WalletState(5850L, 0L, List.of(), List.of(), List.of());
   private RerollStoreScenario.Stock saved;
   private GameType savedMode;
   private boolean savedInvulnerable;
   private WorldEventRewards.Receipt reserved;
   private RerollStoreScenario.Stock before;
   private int revision;
   private int nextBuyTick;
   private int answers;
   private Screen parent;
   private String outfit;

   @Override
   public String description() {
      return "E menu Mana Essence purchases, receipts, rerolls and slots, and zero-balance store links in Inventory and Outfits";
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
      script.action("fund_test_wallet", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.saved = RerollStoreScenario.Stock.server(p);
         this.savedMode = p.gameMode();
         this.savedInvulnerable = p.isInvulnerable();
         if (p.isSpectator()) {
            p.setGameMode(GameType.SURVIVAL);
         }

         p.setInvulnerable(true);
         this.reserved = (WorldEventRewards.Receipt)p.getExistingDataOrNull(CloverAttachments.EVENT_REWARD_RECEIPT);
         if (this.reserved != null) {
            p.setData(CloverAttachments.EVENT_REWARD_RECEIPT, new WorldEventRewards.Receipt(this.reserved.received(), 0, 0, 0));
         }

         new RerollStoreScenario.Stock(FUNDED, RerollState.NONE).apply(p);
         return null;
      }));
      script.waitForTicks(
         "wallet_synced",
         GAME,
         0.0F,
         80,
         10.0F,
         mc -> ClientShop.state() != null
            && ClientShop.state().wallet().equals(FUNDED)
            && CloverRerolls.of(mc.player).equals(RerollState.NONE)
            && !mc.player.isSpectator()
      );
      GrimoireBagScenario.openSheet(script, "store");
      SheetInputQa.number(script, "inventory_key", 0.4F, "inventory");
      script.waitFor(
         "store_open",
         SHEET,
         0.2F,
         5.0F,
         mc -> ((CloverStatSheetScreen)mc.gui.screen()).tab().equals("inventory")
            && GrimoireBagScenario.has(mc, "store.grimoire_reroll")
            && GrimoireBagScenario.has(mc, "store.race_reroll")
            && GrimoireBagScenario.has(mc, "store.status_reroll")
            && GrimoireBagScenario.has(mc, "store.open")
            && GrimoireBagScenario.has(mc, "store.bag")
            && !GrimoireBagScenario.has(mc, "store.slot")
      );
      script.action("clear_pointer", SHEET, 0.0F, (mc, log) -> mc.gui.screen().mouseMoved(-1.0, -1.0));
      script.capture("store", SHEET, 0.35F);
      this.purchase(script, "grimoire_reroll", 500, new RerollState(1, 0, 0, false, 0, List.of(), ""));
      this.purchase(script, "race_reroll", 800, new RerollState(1, 1, 0, false, 0, List.of(), ""));
      this.purchase(script, "status_reroll", 650, new RerollState(1, 1, 1, false, 0, List.of(), ""));
      this.purchase(script, "bag", 2700, new RerollState(1, 1, 1, true, 1, List.of(""), ""));
      this.purchase(script, "slot", 1200, new RerollState(1, 1, 1, true, 2, List.of("", ""), ""));
      script.check(
         "stock_actions",
         SHEET,
         0.3F,
         mc -> GrimoireBagScenario.has(mc, "act.roll_grimoire")
            && GrimoireBagScenario.has(mc, "act.roll_race")
            && GrimoireBagScenario.has(mc, "act.roll_status")
            && GrimoireBagScenario.has(mc, "store.slot")
      );
      script.capture("purchases", SHEET, 0.45F);
      script.waitForTicks(
         "short_ready",
         SHEET,
         0.0F,
         80,
         10.0F,
         mc -> mc.getSingleplayerServer().getTickCount() >= this.nextBuyTick
            && ClientShop.state().wallet().premium() == 0L
            && GrimoireBagScenario.has(mc, "store.grimoire_reroll")
      );
      script.action("short_open", SHEET, 0.0F, (mc, log) -> {
         this.before = HageQa.onServer(mc, RerollStoreScenario.Stock::server);
         this.revision = ClientShop.stateVersion();
         this.answers = ClientShop.answerVersion();
         GrimoireBagScenario.click(mc, "store.grimoire_reroll");
      });
      this.declineLink(
         script,
         "short",
         SHEET,
         mc -> GrimoireBagScenario.has(mc, "store.open")
            && GrimoireBagScenario.has(mc, "store.cancel")
            && !GrimoireBagScenario.has(mc, "store.confirm")
            && !GrimoireBagScenario.has(mc, "store.grimoire_reroll"),
         mc -> GrimoireBagScenario.click(mc, "store.open")
      );
      script.action("cancel_short_dialog", SHEET, 0.25F, (mc, log) -> GrimoireBagScenario.click(mc, "store.cancel"));
      script.waitFor(
         "short_closed", SHEET, 0.0F, 5.0F, mc -> GrimoireBagScenario.has(mc, "store.grimoire_reroll") && !GrimoireBagScenario.has(mc, "store.cancel")
      );
      script.action(
         "short_cancelled",
         SHEET,
         0.25F,
         (mc, log) -> HageQa.result(
            log, "cancel_no_purchase", this.unchanged(mc) && ClientShop.stateVersion() == this.revision, "no charge, receipt or purchase response"
         )
      );
      script.action("open_outfits", SHEET, 0.0F, (mc, log) -> {
         ClientShop.setVisitedDayOverride(ClientShop.currentUtcDay());
         GrimoireBagScenario.click(mc, "outfits");
      });
      script.waitFor(
         "offers_ready",
         EDIT,
         0.0F,
         20.0F,
         mc -> mc.gui.screen() instanceof CustomizeScreen screen
            && screen.drawn()
            && screen.view().inShop()
            && !screen.view().busy()
            && !ClientShop.state().offers().isEmpty()
            && screen.view().regions().stream().anyMatch(r -> r.id().equals("offer." + ClientShop.state().offers().getFirst().id()))
      );
      script.action("try_outfit", EDIT, 0.0F, (mc, log) -> {
         this.outfit = ClientShop.state().offers().getFirst().id();
         CustomizeScenario.click(mc, "offer." + this.outfit);
      });
      this.declineLink(
         script,
         "outfit_short",
         EDIT,
         mc -> mc.gui.screen() instanceof CustomizeScreen screen
            && screen.drawn()
            && this.outfit.equals(screen.view().shopSelected())
            && !screen.view().busy()
            && screen.view().regions().stream().anyMatch(r -> r.id().equals("shop.store"))
            && screen.view().regions().stream().noneMatch(r -> r.id().equals("shop.buy") || r.id().equals("shop.yes")),
         mc -> CustomizeScenario.click(mc, "shop.store")
      );
      script.key("close_outfits", EDIT, 0.0F, 256);
      script.waitFor("inventory_resumed", SHEET, 0.2F, 5.0F, mc -> GrimoireBagScenario.has(mc, "store.grimoire_reroll"));
      GrimoireBagScenario.closeSheet(script, "store", 0.6F);
      script.action("restore", GAME, 0.0F, (mc, log) -> this.restore(mc));
      script.waitForTicks(
         "restored",
         GAME,
         0.0F,
         80,
         10.0F,
         mc -> ClientShop.state().wallet().premium() == this.saved.wallet().premium() && CloverRerolls.of(mc.player).equals(this.saved.rolls())
      );
      script.action(
         "verify_restore",
         GAME,
         0.0F,
         (mc, log) -> HageQa.result(
            log, "saved_stock_restored", this.saved.equals(HageQa.onServer(mc, RerollStoreScenario.Stock::server)), "wallet, history and rerolls"
         )
      );
      script.done(GAME, 0.1F);
   }

   private void declineLink(ClientAudit.Script script, String tag, Class<?> screen, Predicate<Minecraft> ready, Consumer<Minecraft> open) {
      script.waitFor(tag + "_shown", screen, 0.0F, 20.0F, ready);
      script.action(tag + "_clear_hover", screen, 0.0F, (mc, log) -> mc.gui.screen().mouseMoved(-1.0, -1.0));
      script.capture(tag + "_confirm", screen, 0.5F);
      script.action(tag + "_click", screen, 0.6F, (mc, log) -> {
         this.parent = mc.gui.screen();
         open.accept(mc);
         if (!(mc.gui.screen() instanceof ConfirmLinkScreen)) {
            throw new IllegalStateException(tag + " did not open a link prompt");
         }
      });
      script.action(
         tag + "_url",
         ConfirmLinkScreen.class,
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
      script.capture(tag + "_store_prompt", ConfirmLinkScreen.class, 0.3F);
      script.key(tag + "_decline", ConfirmLinkScreen.class, 0.0F, 256);
      script.waitFor(tag + "_resumed", screen, 0.2F, 20.0F, mc -> mc.gui.screen() == this.parent && ready.test(mc));
      script.action(
         tag + "_unchanged",
         screen,
         0.2F,
         (mc, log) -> HageQa.result(
            log, tag + "_no_purchase", this.unchanged(mc), "zero balance, five receipts, same rerolls, slots, wardrobe and purchase answers"
         )
      );
   }

   private boolean unchanged(Minecraft mc) throws Exception {
      return this.before.wallet().premium() == 0L
         && this.before.wallet().history().size() == 5
         && this.before.equals(HageQa.onServer(mc, RerollStoreScenario.Stock::server))
         && synced(mc, this.before)
         && ClientShop.answerVersion() == this.answers;
   }

   private void purchase(ClientAudit.Script script, String id, int price, RerollState expected) {
      script.waitForTicks(
         id + "_ready",
         SHEET,
         0.0F,
         80,
         10.0F,
         mc -> mc.getSingleplayerServer().getTickCount() >= this.nextBuyTick && GrimoireBagScenario.has(mc, "store." + id)
      );
      script.action(id + "_open", SHEET, 0.0F, (mc, log) -> {
         this.before = HageQa.onServer(mc, RerollStoreScenario.Stock::server);
         GrimoireBagScenario.click(mc, "store." + id);
      });
      script.waitFor(id + "_dialog", SHEET, 0.0F, 4.0F, mc -> GrimoireBagScenario.has(mc, "store.confirm") && !GrimoireBagScenario.has(mc, "store.open"));
      script.action(
         id + "_no_early_charge",
         SHEET,
         0.55F,
         (mc, log) -> {
            this.revision = ClientShop.stateVersion();
            HageQa.result(
               log,
               id + "_awaiting_confirmation",
               this.before.equals(HageQa.onServer(mc, RerollStoreScenario.Stock::server)) && synced(mc, this.before),
               "balance=" + this.before.wallet().premium()
            );
         }
      );
      if (id.equals("grimoire_reroll")) {
         script.capture(id + "_confirm", SHEET, 0.6F);
      }

      if (id.equals("race_reroll")) {
         script.key(id + "_enter", SHEET, 0.7F, 257);
      } else {
         script.action(id + "_buy", SHEET, 0.7F, (mc, log) -> GrimoireBagScenario.click(mc, "store.confirm"));
      }

      script.waitForTicks(
         id + "_synced",
         SHEET,
         0.0F,
         80,
         10.0F,
         mc -> ClientShop.stateVersion() > this.revision
            && !GrimoireBagScenario.has(mc, "store.confirm")
            && ClientShop.state().wallet().premium() == this.before.wallet().premium() - price
            && CloverRerolls.of(mc.player).equals(expected)
      );
      script.action(
         id + "_receipt",
         SHEET,
         0.0F,
         (mc, log) -> {
            RerollStoreScenario.Stock after = HageQa.onServer(mc, p -> {
               this.nextBuyTick = p.level().getServer().getTickCount() + 10;
               return RerollStoreScenario.Stock.server(p);
            });
            WalletState wallet = after.wallet();
            WalletState.Entry receipt = wallet.history().getLast();
            HageQa.result(
               log,
               id + "_charged_once",
               synced(mc, after)
                  && expected.equals(after.rolls())
                  && wallet.premium() == this.before.wallet().premium() - price
                  && wallet.owned().isEmpty()
                  && wallet.history().size() == this.before.wallet().history().size() + 1
                  && receipt.kind().equals("purchase")
                  && receipt.subject().equals(id)
                  && receipt.amount() == -price,
               "price=" + price + " balance=" + wallet.premium() + " stock=" + after.rolls()
            );
         }
      );
   }

   private static boolean synced(Minecraft mc, RerollStoreScenario.Stock server) {
      return server.wallet().equals(ClientShop.state().wallet()) && server.rolls().equals(CloverRerolls.of(mc.player));
   }

   private void restore(Minecraft mc) throws Exception {
      ClientShop.setVisitedDayOverride(null);
      HageQa.onServer(mc, p -> {
         if (p.gameMode() != this.savedMode) {
            p.setGameMode(this.savedMode);
         }

         p.setInvulnerable(this.savedInvulnerable);
         if (this.reserved != null) {
            p.setData(CloverAttachments.EVENT_REWARD_RECEIPT, this.reserved);
         }

         this.saved.apply(p);
         return null;
      });
      this.savedMode = null;
   }

   @Override
   public void cleanup(Minecraft mc) {
      ClientShop.setVisitedDayOverride(null);
      if (this.savedMode != null && mc.getSingleplayerServer() != null) {
         try {
            this.restore(mc);
         } catch (Exception var3) {
            throw new IllegalStateException("Could not restore the QA player and wallet", var3);
         }
      }
   }

   private record Stock(WalletState wallet, RerollState rolls) {
      static RerollStoreScenario.Stock server(ServerPlayer p) {
         return new RerollStoreScenario.Stock(Wallet.state(p), CloverRerolls.of(p));
      }

      void apply(ServerPlayer p) {
         p.setData(CloverAttachments.WALLET, this.wallet);
         p.setData(CloverAttachments.REROLLS, this.rolls);
         ShopService.sendState(p);
      }
   }
}
