package com.blockclover.client.qa.scenario;

import com.blockclover.client.economy.ClientShop;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.RerollActionPayload;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollRules;
import com.blockclover.rerolls.RerollStore;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class GrimoireDedicatedScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final List<String> TIERS = List.of("common", "uncommon", "rare", "epic", "legendary", "mythical");

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public String description() {
      return "Dedicated E menu, paid grimoire rerolls and rejection of private choices";
   }

   @Override
   public void build(ClientAudit.Script s) {
      boolean buyer = "B".equals(System.getProperty("blockclover.qa.role"));
      int count = buyer ? 0 : 1;
      int price = RerollStore.price("grimoire_reroll");
      String role = buyer ? "B_" : "A_";
      s.waitFor("title", ANY, 0.0F, 120.0F, mc -> mc.gui.screen() instanceof TitleScreen && mc.gui.overlay() == null);
      s.action("connect", ANY, 0.0F, (mc, log) -> {
         String host = System.getProperty("blockclover.qa.server");
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
         ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(host), new ServerData("Grimoire QA", host, Type.OTHER), false, null);
      });
      s.waitFor(
         "dedicated_book_synced",
         ANY,
         0.0F,
         120.0F,
         mc -> {
            if (mc.level != null
               && mc.player != null
               && mc.player.tickCount >= 260
               && mc.player.isAlive()
               && mc.getSingleplayerServer() == null
               && stock(mc, count, price)) {
               if (mc.gui.screen() != null) {
                  mc.gui.screen().onClose();
               }

               return mc.gui.screen() == null;
            } else {
               return false;
            }
         }
      );
      GrimoireBagScenario.openSheet(s, "dedicated");
      SheetInputQa.number(s, "inventory", 0.4F, "inventory");
      s.waitFor("reroll_inventory", SHEET, 0.2F, 8.0F, mc -> inventory(mc, count));
      s.capture(role + "dedicated_inventory", SHEET, 0.4F);
      s.action(
         "request_private_choice",
         SHEET,
         0.6F,
         (mc, log) -> ClientPacketDistributor.sendToServer(
            new RerollActionPayload(RerollRules.Action.CHOOSE_GRIMOIRE.ordinal(), -1, "magna"), new CustomPacketPayload[0]
         )
      );
      s.waitFor("private_choice_refused", SHEET, 0.0F, 8.0F, mc -> {
         CloverStatSheetScreen sheet = (CloverStatSheetScreen)mc.gui.screen();
         return Boolean.FALSE.equals(sheet.saved()) && Component.translatable("blockclover.screen.stats.reroll.busy").getString().equals(sheet.noticeText());
      });
      s.check("no_book_or_balance_change", SHEET, 0.2F, mc -> inventory(mc, count) && stock(mc, count, price));
      if (buyer) {
         s.action("open_purchase", SHEET, 0.5F, (mc, log) -> GrimoireBagScenario.click(mc, "store.grimoire_reroll"));
         s.waitFor("confirm_shown", SHEET, 0.1F, 5.0F, mc -> GrimoireBagScenario.has(mc, "store.confirm") && !GrimoireBagScenario.has(mc, "store.open"));
         s.capture("B_dedicated_purchase", SHEET, 0.4F);
         s.action("buy_token", SHEET, 0.7F, (mc, log) -> GrimoireBagScenario.click(mc, "store.confirm"));
         s.waitFor("one_reroll_exact_price", SHEET, 0.0F, 8.0F, mc -> inventory(mc, 1) && stock(mc, 1, 0));
         s.capture("B_dedicated_bought", SHEET, 0.4F);
      }

      SheetInputQa.number(s, "grimoire", 0.7F, "grimoire");
      s.action("bag", SHEET, 1.0F, (mc, log) -> {
         if (GrimoireBagScenario.has(mc, "act.grim_bag")) {
            GrimoireBagScenario.click(mc, "act.grim_bag");
         }
      });
      s.waitFor(
         "six_odds_and_reroll",
         SHEET,
         1.2F,
         8.0F,
         mc -> GrimoireBagScenario.has(mc, "act.roll_grimoire")
            && GrimoireBagScenario.has(mc, "store.bag")
            && noPicker(mc)
            && TIERS.stream().allMatch(t -> GrimoireBagScenario.has(mc, "grimtier." + t))
      );
      s.capture(role + "dedicated_odds", SHEET, 0.4F);
      GrimoireBagScenario.closeSheet(s, "dedicated", 0.7F);
      s.done(ClientAudit.InGame.class, 0.2F);
   }

   private static boolean stock(Minecraft mc, int tokens, int balance) {
      return CloverPlayerGrimoire.of(mc.player).books().equals(List.of("sekke"))
         && CloverRerolls.of(mc.player).grimoire() == tokens
         && ClientShop.state() != null
         && ClientShop.state().wallet().premium() == balance;
   }

   private static boolean noPicker(Minecraft mc) {
      return !GrimoireBagScenario.has(mc, "act.choose_grimoire")
         && ((CloverStatSheetScreen)mc.gui.screen()).paintedRegions().stream().noneMatch(r -> r.id().startsWith("choose."));
   }

   private static boolean inventory(Minecraft mc, int count) {
      return GrimoireBagScenario.has(mc, "store.grimoire_reroll")
         && GrimoireBagScenario.has(mc, "act.roll_grimoire") == count > 0
         && GrimoireBagScenario.has(mc, "act.roll_race")
         && GrimoireBagScenario.has(mc, "act.roll_status")
         && GrimoireBagScenario.has(mc, "store.bag")
         && noPicker(mc);
   }
}
