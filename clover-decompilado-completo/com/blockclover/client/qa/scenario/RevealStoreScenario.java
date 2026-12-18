package com.blockclover.client.qa.scenario;

import com.blockclover.client.economy.ClientShop;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.relic.RelicChoiceScreen;
import com.blockclover.client.ui.roll.GrimoireRollScreen;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.economy.ShopService;
import com.blockclover.economy.Wallet;
import com.blockclover.economy.WalletState;
import com.blockclover.loot.WorldEventRewards;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollState;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import org.lwjgl.glfw.GLFW;

public final class RevealStoreScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final Class<?> ROLL = GrimoireRollScreen.class;
   private static final Class<?> LINK = ConfirmLinkScreen.class;
   private static final RerollState START = new RerollState(2, 0, 0, false, 0, List.of(), "");
   private RevealStoreScenario.Saved saved;
   private Screen reveal;

   @Override
   public String description() {
      return "Reroll through E, open both store links, apply live website orders and buy bag and slot on the same pending book";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("arrival", ANY, 0.0F, 35.0F, mc -> {
         Screen screen = mc.gui.screen();
         if (screen instanceof DeathScreen && mc.player != null) {
            mc.player.respawn();
         }

         if (screen instanceof RelicChoiceScreen || screen instanceof QuestMonthScreen) {
            screen.onClose();
         }

         return screen == null && mc.player != null && mc.player.isAlive() && mc.player.tickCount >= 20;
      });
      s.action(
         "empty_wallet_two_tokens",
         GAME,
         0.0F,
         (mc, log) -> {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
            HageQa.onServer(
               mc,
               p -> {
                  this.saved = new RevealStoreScenario.Saved(
                     CloverPlayerGrimoire.of(p),
                     CloverRerolls.of(p),
                     Wallet.state(p),
                     p.getMainHandItem().copy(),
                     p.gameMode(),
                     p.isInvulnerable(),
                     (WorldEventRewards.Receipt)p.getExistingDataOrNull(CloverAttachments.EVENT_REWARD_RECEIPT)
                  );
                  if (this.saved.reserved() != null) {
                     p.setData(CloverAttachments.EVENT_REWARD_RECEIPT, new WorldEventRewards.Receipt(this.saved.reserved().received(), 0, 0, 0));
                  }

                  if (p.isSpectator()) {
                     p.setGameMode(GameType.SURVIVAL);
                  }

                  p.setInvulnerable(true);
                  if (this.saved.hand().getItem() instanceof CloverGrimoireItem) {
                     p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                  }

                  p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("sekke")));
                  p.setData(CloverAttachments.REROLLS, START);
                  p.setData(CloverAttachments.WALLET, WalletState.EMPTY);
                  ShopService.sendState(p);
                  return null;
               }
            );
         }
      );
      s.waitFor("stock_synced", GAME, 0.0F, 10.0F, mc -> stock(mc, START, 0));
      this.purchase(s, "bag", "luck", 2700, 0);
      this.purchase(s, "slot", "yuno", 1200, 1);
      s.action("restore", GAME, 0.2F, (mc, log) -> this.restore(mc));
      s.done(GAME, 0.3F);
   }

   private void purchase(ClientAudit.Script s, String item, String book, int price, int slot) {
      boolean bag = slot == 0;
      String buy = "roll.buy_" + item;
      String target = "roll.slot." + slot;
      RerollState pending = new RerollState(1 - slot, 0, 0, !bag, slot, bag ? List.of() : List.of("luck"), book);
      RerollState bought = new RerollState(1 - slot, 0, 0, true, slot + 1, pending.stored(), book);
      RerollState stored = new RerollState(1 - slot, 0, 0, true, slot + 1, bag ? List.of(book) : List.of("luck", book), "");
      GrimoireBagScenario.openSheet(s, item);
      SheetInputQa.number(s, item + "_inventory", 0.4F, "inventory");
      s.waitFor(item + "_reroll_ready", SHEET, 0.2F, 6.0F, mc -> GrimoireBagScenario.has(mc, "act.roll_grimoire"));
      s.action(item + "_roll", SHEET, 0.2F, (mc, log) -> {
         GrimoireRerollScreenScenario.next(mc, book);
         GrimoireBagScenario.click(mc, "act.roll_grimoire");
      });
      s.waitFor(item + "_started", ANY, 0.0F, 8.0F, mc -> GrimoireRollScreen.showing() && stock(mc, pending, 0));
      s.action(item + "_skip_intro", ROLL, 0.1F, (mc, log) -> {
         if (!GrimoireRollScreen.deciding()) {
            ClientAudit.Script.press(mc, 256);
         }
      });
      s.waitFor(item + "_offered", ROLL, 0.5F, 8.0F, mc -> offered(mc, pending) && shown(buy));
      if (bag) {
         s.action("close_without_deciding", ROLL, 0.1F, (mc, log) -> mc.gui.setScreen(null));
      } else {
         s.action("save_pending", ROLL, 0.1F, (mc, log) -> mc.disconnectFromWorld(Component.empty()));
         s.waitFor("offline", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
         s.action(
            "rejoin", ANY, 1.0F, (mc, log) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
         );
      }

      s.waitFor(item + "_same_offer", ANY, 0.0F, 100.0F, mc -> offered(mc, pending) && shown(buy));
      s.capture(item + "_offer", ROLL, 0.5F);
      s.action(item + "_buy", ROLL, 0.6F, (mc, log) -> {
         this.reveal = mc.gui.screen();
         press(mc, buy);
      });
      s.waitFor(item + "_short", ROLL, 0.0F, 5.0F, mc -> shown("store.open") && !shown("store.confirm") && stock(mc, pending, 0));
      s.capture(item + "_short", ROLL, 0.4F);
      s.action(item + "_open_store", ROLL, 0.6F, (mc, log) -> press(mc, "store.open"));
      s.action(
         item + "_destination",
         LINK,
         0.2F,
         (mc, log) -> {
            String url = mc.gui
               .screen()
               .children()
               .stream()
               .filter(w -> w instanceof MultiLineTextWidget text && text.visible)
               .map(w -> ((MultiLineTextWidget)w).getMessage().getString())
               .findFirst()
               .orElseThrow();
            HageQa.result(
               log,
               item + "_link_no_charge",
               CloverServerConfig.storeUrl().equals(url) && stock(mc, pending, 0) && GrimoireRollScreen.due(),
               url + " pending=" + book
            );
         }
      );
      s.capture(item + "_link", LINK, 0.3F);
      if (bag) {
         grant(s, LINK, item, price, pending);
      }

      s.key(item + "_decline_link", LINK, 0.4F, 256);
      s.waitFor(item + "_resumed", ROLL, 0.1F, 6.0F, mc -> mc.gui.screen() == this.reveal && shown(bag ? "store.confirm" : "store.open"));
      if (!bag) {
         grant(s, ROLL, item, price, pending);
      }

      s.waitFor(
         item + "_affordable",
         ROLL,
         0.0F,
         6.0F,
         mc -> mc.gui.screen() == this.reveal && shown("store.confirm") && !shown("store.open") && stock(mc, pending, price)
      );
      s.capture(item + "_funded", ROLL, 0.5F);
      s.action(item + "_confirm", ROLL, 0.6F, (mc, log) -> press(mc, "store.confirm"));
      s.waitFor(
         item + "_owned_offer_intact", ROLL, 0.0F, 8.0F, mc -> stock(mc, bought, 0) && (shown("roll.store") || shown(target)) && mc.gui.screen() == this.reveal
      );
      s.capture(item + "_purchased", ROLL, 0.3F);
      s.action(item + "_store", ROLL, 0.4F, (mc, log) -> {
         if (shown("roll.store")) {
            press(mc, "roll.store");
         }
      });
      s.waitFor(item + "_open_slot", ROLL, 0.0F, 5.0F, mc -> shown(target) && stock(mc, bought, 0));
      s.action(item + "_pick", ROLL, 0.3F, (mc, log) -> press(mc, target));
      s.waitFor(
         item + "_stored", ROLL, 0.0F, 8.0F, mc -> "store".equals(GrimoireRollScreen.resultShown()) && GrimoireRollScreen.resultReady() && stock(mc, stored, 0)
      );
      s.capture(item + "_stored", ROLL, 0.4F);
      s.action(
         item + "_authoritative",
         ROLL,
         0.5F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               WalletState wallet = Wallet.state(p);
               List<WalletState.Entry> charges = wallet.history().stream().filter(e -> e.kind().equals("purchase")).toList();
               HageQa.result(
                  log,
                  item + "_saved_once",
                  CloverPlayerGrimoire.is(p, "sekke")
                     && stored.equals(CloverRerolls.of(p))
                     && wallet.premium() == 0L
                     && charges.size() == slot + 1
                     && charges.getLast().subject().equals(item)
                     && charges.getLast().amount() == -price,
                  "equipped=sekke stock=" + CloverRerolls.of(p) + " charges=" + charges
               );
               return null;
            }
         )
      );
      s.key(item + "_done", ROLL, 0.6F, 256);
      s.waitFor(item + "_closed", GAME, 0.0F, 6.0F, mc -> !GrimoireRollScreen.due() && !GrimoireRollScreen.showing());
   }

   private static void grant(ClientAudit.Script s, Class<?> screen, String item, int price, RerollState pending) {
      s.action(
         item + "_store_command",
         screen,
         0.4F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               MinecraftServer server = p.level().getServer();
               String command = "clover store essence " + p.getUUID() + " " + price + " reveal-" + UUID.randomUUID();

               try {
                  CommandSourceStack source = server.createCommandSourceStack().withSuppressedOutput();
                  int result = server.getCommands().getDispatcher().execute(command, source);
                  HageQa.result(
                     log,
                     item + "_order",
                     result == 1 && Wallet.state(p).premium() == price && pending.equals(CloverRerolls.of(p)),
                     command + " pending=" + pending.pending()
                  );
                  return null;
               } catch (CommandSyntaxException var9) {
                  throw new IllegalStateException(command, var9);
               }
            }
         )
      );
      s.waitFor(item + "_live_credit", screen, 0.0F, 8.0F, mc -> stock(mc, pending, price));
   }

   private static boolean offered(Minecraft mc, RerollState pending) {
      return GrimoireRollScreen.deciding() && pending.pending().equals(GrimoireRollScreen.plan().resultId()) && stock(mc, pending, 0);
   }

   private static boolean stock(Minecraft mc, RerollState expected, int balance) {
      return mc.player != null
         && CloverPlayerGrimoire.is(mc.player, "sekke")
         && expected.equals(CloverRerolls.of(mc.player))
         && ClientShop.state() != null
         && ClientShop.state().wallet().premium() == balance;
   }

   private static boolean shown(String id) {
      return GrimoireRollScreen.regionPoint(id) != null;
   }

   private static void press(Minecraft mc, String id) {
      double[] at = GrimoireRollScreen.regionPoint(id);
      if (at == null) {
         throw new IllegalStateException("Missing " + id);
      } else {
         MouseButtonEvent event = new MouseButtonEvent(at[0], at[1], new MouseButtonInfo(0, 0));
         Screen screen = mc.gui.screen();
         screen.mouseMoved(at[0], at[1]);
         screen.mouseClicked(event, false);
         screen.mouseReleased(event);
      }
   }

   private void restore(Minecraft mc) throws Exception {
      HageQa.onServer(mc, p -> {
         CloverRerolls.qaNextRoll(null);
         p.setData(CloverAttachments.REROLLS, this.saved.rolls());
         p.setData(CloverAttachments.WALLET, this.saved.wallet());
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.saved.books());
         if (this.saved.reserved() != null) {
            p.setData(CloverAttachments.EVENT_REWARD_RECEIPT, this.saved.reserved());
         }

         if (this.saved.hand().getItem() instanceof CloverGrimoireItem) {
            p.setItemInHand(InteractionHand.MAIN_HAND, this.saved.hand());
         }

         if (this.saved.mode() != p.gameMode()) {
            p.setGameMode(this.saved.mode());
         }

         p.setInvulnerable(this.saved.invulnerable());
         ShopService.sendState(p);
         return null;
      });
      this.saved = null;
   }

   @Override
   public void cleanup(Minecraft mc) {
      if (this.saved != null && mc.getSingleplayerServer() != null) {
         try {
            this.restore(mc);
         } catch (Exception var3) {
            throw new IllegalStateException("Failed to restore the QA player", var3);
         }
      }
   }

   private record Saved(
      CloverPlayerGrimoire books,
      RerollState rolls,
      WalletState wallet,
      ItemStack hand,
      GameType mode,
      boolean invulnerable,
      WorldEventRewards.Receipt reserved
   ) {
   }
}
