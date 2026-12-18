package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.magic.unlock.ClientUnlocks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.paint.GrimoireBagData;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.roll.GrimoireRollScreen;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollState;
import com.blockclover.stats.CloverStats;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import org.lwjgl.glfw.GLFW;

public final class GrimoireBagScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final Class<?> REVEAL = GrimoireRollScreen.class;
   private static final int[][] SIZES = new int[][]{{1920, 1080}, {1280, 720}};
   private RerollState savedRerolls;
   private CloverPlayerGrimoire savedBooks;
   private RoadTrinkets.Collection savedGear;
   private int savedWidth;
   private int savedHeight;
   private String rolled = "";
   private GrimoireBagScenario.Saved beforeRelog;
   private Difficulty savedDifficulty = Difficulty.NORMAL;
   private static final List<String> TIERS = List.of("common", "uncommon", "rare", "epic", "legendary", "mythical");
   private static final double[] TIER_ODDS = new double[]{0.8, 0.1, 0.05, 0.03, 0.015, 0.005};
   private static final List<String> TIER_LEAVES = List.of("3", "3", "3", "3", "4", "5");
   private static final String NAME = "blockclover.screen.grimoire.rarity.";

   @Override
   public String description() {
      return "E menu: tab shortcuts, Grimoire Bag and Reroll Inventory, a stored and an accepted Grimoire reroll";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      script.action("respawn_if_needed", ANY, 0.0F, (mc, s) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      script.action("peaceful", GAME, 0.5F, (mc, s) -> HageQa.onServer(mc, p -> {
         this.savedDifficulty = p.level().getServer().getWorldData().getDifficulty();
         p.level().getServer().setDifficulty(Difficulty.PEACEFUL, true);
         return null;
      }));
      script.command("clear_mobs", GAME, 0.5F, "kill @e[type=!minecraft:player]");
      script.command("stage", GAME, 0.6F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 10");
      script.command("survival", GAME, 0.7F, "gamemode survival @a");
      script.action("fresh_player", GAME, 1.0F, (mc, s) -> {
         this.savedWidth = mc.getWindow().getScreenWidth();
         this.savedHeight = mc.getWindow().getScreenHeight();
         HageQa.onServer(mc, p -> {
            p.resetFallDistance();
            p.setHealth(p.getMaxHealth());
            CloverStats.rollIfNeeded(p);
            this.savedRerolls = CloverRerolls.of(p);
            this.savedBooks = CloverPlayerGrimoire.of(p);
            this.savedGear = (RoadTrinkets.Collection)p.getData(CloverAttachments.ROAD_TRINKETS);
            p.getInventory().clearContent();
            CloverRerolls.set(p, RerollState.NONE);
            p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            p.setData(CloverAttachments.ROAD_TRINKETS, RoadTrinkets.Collection.EMPTY);
            CloverPages.refresh(p);
            return null;
         });
      });
      script.waitFor(
         "fresh_synced",
         GAME,
         0.2F,
         5.0F,
         mc -> CloverPlayerGrimoire.equipped(mc.player) == null
            && mc.player.getInventory().isEmpty()
            && ClientUnlocks.locks(mc.player).book().isEmpty()
            && CloverRerolls.of(mc.player).equals(RerollState.NONE)
            && RoadTrinkets.of(mc.player).receipts().isEmpty()
      );

      for (int[] size : SIZES) {
         String tag = size[0] + "x" + size[1];
         script.action(tag + "_window", GAME, 0.1F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), size[0], size[1]));
         script.waitFor(tag + "_sized", GAME, 0.1F, 5.0F, mc -> mc.getWindow().getWidth() == size[0] && mc.getWindow().getHeight() == size[1]);
         openSheet(script, tag);
         script.action(tag + "_click_equipment", SHEET, 0.5F, (mc, s) -> click(mc, "tab.equipment"));
         script.check(tag + "_equipment_open", SHEET, 0.7F, mc -> tab(mc).equals("equipment"));
         script.capture(tag + "_equipment_empty", SHEET, 0.9F);
         SheetInputQa.number(script, tag + "_inventory_key", 1.2F, "inventory");
         script.check(
            tag + "_inventory_zero",
            SHEET,
            1.5F,
            mc -> tab(mc).equals("inventory")
               && counts(mc, 0)
               && has(mc, "store.grimoire_reroll")
               && has(mc, "store.race_reroll")
               && has(mc, "store.status_reroll")
         );
         script.capture(tag + "_inventory_fresh", SHEET, 1.7F);
         SheetInputQa.number(script, tag + "_grimoire_key", 2.0F, "grimoire");
         script.check(tag + "_grimoire_no_bag", SHEET, 2.3F, mc -> tab(mc).equals("grimoire") && has(mc, "store.bag") && !has(mc, "bagslot.0") && shows(mc, ""));
         script.action(
            tag + "_odds_card_labels",
            SHEET,
            2.4F,
            (mc, s) -> {
               List<String> displayed = GrimoireBagData.tiers()
                  .stream()
                  .filter(tier -> has(mc, "grimtier." + tier.id()))
                  .map(
                     tier -> Component.translatable("blockclover.screen.grimoire.rarity." + tier.id()).getString()
                        + " "
                        + Component.translatable("blockclover.screen.stats.grim.leaf", new Object[]{GrimoireBagData.tierLeaves(tier)}).getString()
                  )
                  .toList();
               List<String> expected = List.of("Common 3-LEAF", "Uncommon 3-LEAF", "Rare 3-LEAF", "Epic 3-LEAF", "Legendary 4-LEAF", "Mythical 5-LEAF");
               HageQa.result(s, tag + "_six_translated_odds_cards", displayed.equals(expected), displayed.toString());
            }
         );
         script.capture(tag + "_grimoire_fresh", SHEET, 2.5F);
         script.key(tag + "_tab_1", SHEET, 2.8F, 258);
         script.check(tag + "_tab_to_inventory", SHEET, 3.0F, mc -> tab(mc).equals("inventory"));
         script.key(tag + "_tab_2", SHEET, 3.1F, 258);
         script.check(tag + "_tab_to_equipment", SHEET, 3.3F, mc -> tab(mc).equals("equipment"));
         SheetInputQa.number(script, tag + "_last_tab", 3.4F, "trade");
         script.key(tag + "_tab_3", SHEET, 3.5F, 258);
         script.check(tag + "_tab_wraps_to_status", SHEET, 3.6F, mc -> tab(mc).equals("status"));
         closeSheet(script, tag, 3.8F);
      }

      script.action("established_window", GAME, 0.1F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080));
      script.waitFor("established_sized", GAME, 0.1F, 5.0F, mc -> mc.getWindow().getWidth() == 1920 && mc.getWindow().getHeight() == 1080);
      script.action("give_magna", GAME, 0.2F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("magna")));
         CloverPages.refresh(p);
         return null;
      }));
      script.command("give_rerolls", GAME, 0.4F, "clover rerolls give grimoire @a 2");
      script.command("give_bag", GAME, 0.5F, "clover rerolls bag @a true");
      script.waitFor(
         "established",
         GAME,
         0.2F,
         5.0F,
         mc -> CloverRerolls.of(mc.player).grimoire() == 2
            && CloverRerolls.of(mc.player).bag()
            && CloverRerolls.of(mc.player).slots() == 1
            && equipped(mc).equals("magna")
      );
      openSheet(script, "established");
      SheetInputQa.number(script, "established_inventory_key", 0.5F, "inventory");
      script.check("established_inventory", SHEET, 0.8F, mc -> has(mc, "act.roll_grimoire") && has(mc, "store.race_reroll"));
      script.capture("established_inventory", SHEET, 1.0F);
      SheetInputQa.number(script, "established_grimoire_key", 1.3F, "grimoire");
      script.action("bag_section", SHEET, 1.5F, (mc, s) -> bagSection(mc));
      script.waitFor(
         "established_bag", SHEET, 1.8F, 5.0F, mc -> has(mc, "bagslot.0") && has(mc, "store.slot") && has(mc, "act.roll_grimoire") && shows(mc, "magna")
      );
      script.capture("established_grimoire", SHEET, 2.0F);
      script.action("tiers_odds_cards", SHEET, 0.1F, (mc, s) -> oddsCards(mc, s));
      script.action("tiers_established_book", SHEET, 0.1F, (mc, s) -> tierOf(s, "established_magna", sheet(mc).drawnBook(), "epic", 3));
      script.action("roll_1", SHEET, 2.3F, (mc, s) -> {
         GrimoireRerollScreenScenario.next(mc, "sekke");
         click(mc, "act.roll_grimoire");
      });
      script.waitFor("roll_1_deciding", ANY, 0.0F, 25.0F, mc -> GrimoireRollScreen.deciding() && !CloverRerolls.of(mc.player).pending().isEmpty());
      script.action("roll_1_seen", REVEAL, 0.3F, (mc, s) -> {
         this.rolled = CloverRerolls.of(mc.player).pending();
         s.log("roll 1: " + this.rolled);
      });
      script.check("roll_1_spent", REVEAL, 0.4F, mc -> CloverRerolls.of(mc.player).grimoire() == 1 && equipped(mc).equals("magna"));
      script.capture("roll_1_decision", REVEAL, 0.6F);
      script.key("roll_1_store", REVEAL, 0.9F, 50);
      script.waitFor(
         "roll_1_stored",
         REVEAL,
         0.0F,
         8.0F,
         mc -> GrimoireRollScreen.resultReady()
            && CloverRerolls.of(mc.player).pending().isEmpty()
            && CloverRerolls.of(mc.player).stored().equals(List.of(this.rolled))
      );
      closeRoll(script, "roll_1");
      script.check("roll_1_kept_magna", GAME, 0.2F, mc -> equipped(mc).equals("magna") && ClientUnlocks.locks(mc.player).book().equals("magna"));
      openSheet(script, "swap");
      SheetInputQa.number(script, "swap_grimoire_key", 0.4F, "grimoire");
      script.action("swap_bag_section", SHEET, 0.6F, (mc, s) -> bagSection(mc));
      script.action("swap_select", SHEET, 0.9F, (mc, s) -> click(mc, "bagslot.0"));
      script.capture("swap_selected", SHEET, 1.2F);
      script.action("swap_equip", SHEET, 1.4F, (mc, s) -> click(mc, "act.bag_equip"));
      script.waitFor(
         "swapped",
         SHEET,
         0.0F,
         5.0F,
         mc -> equipped(mc).equals(this.rolled)
            && CloverRerolls.of(mc.player).stored().equals(List.of("magna"))
            && ClientUnlocks.locks(mc.player).book().equals(this.rolled)
            && shows(mc, this.rolled)
      );
      script.capture("swapped", SHEET, 0.4F);
      script.action("tiers_swapped_book", SHEET, 0.1F, (mc, s) -> tierOf(s, "swapped_roll", this.rolled, "common", 3));
      script.action("roll_2", SHEET, 0.7F, (mc, s) -> {
         GrimoireRerollScreenScenario.next(mc, "yuno");
         click(mc, "act.roll_grimoire");
      });
      script.waitFor("roll_2_deciding", ANY, 0.0F, 25.0F, mc -> GrimoireRollScreen.deciding() && !CloverRerolls.of(mc.player).pending().isEmpty());
      script.action("roll_2_seen", REVEAL, 0.3F, (mc, s) -> {
         this.rolled = CloverRerolls.of(mc.player).pending();
         s.log("roll 2: " + this.rolled);
         tierOf(s, "second_roll", this.rolled, "legendary", 4);
      });
      script.capture("roll_2_decision", REVEAL, 0.5F);
      script.key("roll_2_accept", REVEAL, 0.8F, 49);
      script.waitFor(
         "roll_2_accepted",
         REVEAL,
         0.0F,
         8.0F,
         mc -> GrimoireRollScreen.resultReady()
            && CloverRerolls.of(mc.player).pending().isEmpty()
            && CloverRerolls.of(mc.player).grimoire() == 0
            && equipped(mc).equals(this.rolled)
            && CloverRerolls.of(mc.player).stored().equals(List.of("magna"))
      );
      closeRoll(script, "roll_2");
      GrimoireNewBookScenario.settle(script, "roll_2");
      script.waitFor("roll_2_pages", GAME, 0.0F, 5.0F, mc -> ClientUnlocks.locks(mc.player).book().equals(this.rolled));
      openSheet(script, "after");
      SheetInputQa.number(script, "after_grimoire_key", 0.4F, "grimoire");
      script.check("after_buy_rerolls", SHEET, 0.7F, mc -> has(mc, "store.grimoire_reroll"));
      script.capture("after_accept", SHEET, 0.9F);
      closeSheet(script, "after", 1.2F);
      script.action("tiers_give_asta", GAME, 0.3F, (mc, s) -> HageQa.onServer(mc, p -> {
         RerollState r = CloverRerolls.of(p);
         CloverRerolls.set(p, new RerollState(r.grimoire(), r.race(), r.status(), true, 2, List.of("magna", "noelle"), ""));
         p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("asta")));
         CloverPages.refresh(p);
         return null;
      }));
      script.waitFor(
         "tiers_asta_synced", GAME, 0.2F, 5.0F, mc -> equipped(mc).equals("asta") && CloverRerolls.of(mc.player).stored().equals(List.of("magna", "noelle"))
      );
      openSheet(script, "tiers");
      SheetInputQa.number(script, "tiers_grimoire_key", 0.4F, "grimoire");
      script.action("tiers_bag_section", SHEET, 0.6F, (mc, s) -> bagSection(mc));
      script.waitFor("tiers_bag_shown", SHEET, 0.9F, 5.0F, mc -> has(mc, "bagslot.1") && has(mc, "grimtier.mythical") && shows(mc, "asta"));
      script.action("tiers_asta", SHEET, 0.1F, (mc, s) -> tierOf(s, "asta", sheet(mc).drawnBook(), "mythical", 5));
      script.capture("tiers_asta_odds", SHEET, 0.3F);
      script.action("tiers_select_epic", SHEET, 0.5F, (mc, s) -> click(mc, "bagslot.1"));
      script.action("tiers_noelle", SHEET, 0.3F, (mc, s) -> tierOf(s, "bag_noelle", "noelle", "epic", 3));
      script.capture("tiers_epic_selected", SHEET, 0.5F);
      closeSheet(script, "tiers", 0.8F);
      script.action("tiers_legacy_book", GAME, 0.1F, (mc, s) -> tierOf(s, "legacy_hage_three_leaf", "hage_three_leaf", "common", 3));
      script.action("record_before_relog", GAME, 0.5F, (mc, s) -> {
         this.beforeRelog = snapshot(mc);
         s.log("before relog: " + this.beforeRelog);
      });
      script.action("relog_out", GAME, 0.8F, (mc, s) -> mc.disconnectFromWorld(Component.empty()));
      script.waitFor("relog_title", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      script.action(
         "relog_in", ANY, 1.0F, (mc, s) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      script.waitFor("relog_back_in", GAME, 0.5F, 120.0F, mc -> mc.player != null && mc.getSingleplayerServer() != null);
      script.waitFor("relog_synced", GAME, 1.0F, 10.0F, mc -> snapshot(mc).equals(this.beforeRelog));
      script.action("relog_logged", GAME, 0.1F, (mc, s) -> s.log("after relog: " + snapshot(mc)));
      openSheet(script, "relog");
      SheetInputQa.number(script, "relog_grimoire_key", 0.4F, "grimoire");
      script.action("relog_bag_section", SHEET, 0.6F, (mc, s) -> bagSection(mc));
      script.waitFor("relog_bag_shown", SHEET, 0.9F, 5.0F, mc -> tab(mc).equals("grimoire") && has(mc, "bagslot.0") && shows(mc, "asta"));
      script.capture("relog_grimoire", SHEET, 1.1F);
      script.action("tiers_after_relog", SHEET, 0.1F, (mc, s) -> tierOf(s, "relog_asta", sheet(mc).drawnBook(), "mythical", 5));
      SheetInputQa.number(script, "relog_inventory_key", 1.4F, "inventory");
      script.check("relog_inventory_shown", SHEET, 1.7F, mc -> tab(mc).equals("inventory"));
      script.capture("relog_inventory", SHEET, 1.9F);
      closeSheet(script, "relog", 2.2F);
      script.action("notice_window", GAME, 0.1F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720));
      script.waitFor("notice_sized", GAME, 0.1F, 5.0F, mc -> mc.getWindow().getWidth() == 1280 && mc.getWindow().getHeight() == 720);
      openSheet(script, "swap_back");
      SheetInputQa.number(script, "swap_back_grimoire_key", 0.4F, "grimoire");
      script.action("swap_back_bag_section", SHEET, 0.6F, (mc, s) -> bagSection(mc));
      script.action("swap_back_select", SHEET, 0.9F, (mc, s) -> click(mc, "bagslot.0"));
      script.action("swap_back_equip", SHEET, 1.1F, (mc, s) -> click(mc, "act.bag_equip"));
      script.waitFor("swapped_back", SHEET, 0.0F, 5.0F, mc -> equipped(mc).equals("magna") && shows(mc, "magna"));
      script.capture("swapped_1280x720", SHEET, 0.4F);
      closeSheet(script, "swap_back", 0.8F);
      script.action("restore", GAME, 0.3F, (mc, s) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight);
         HageQa.onServer(mc, p -> {
            CloverRerolls.set(p, this.savedRerolls);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
            p.setData(CloverAttachments.ROAD_TRINKETS, this.savedGear);
            CloverPages.refresh(p);
            p.level().getServer().setDifficulty(this.savedDifficulty, true);
            return null;
         });
      });
      script.done(ANY, 1.0F);
   }

   static void captureTierCards(ClientAudit.Script script) {
      openSheet(script, "weights");
      SheetInputQa.number(script, "weights_grimoire", 0.4F, "grimoire");
      script.action("weights_bag", SHEET, 0.7F, (mc, s) -> bagSection(mc));
      script.waitFor("weights_ready", SHEET, 0.9F, 5.0F, mc -> has(mc, "grimtier.uncommon"));
      script.action("weights_match", SHEET, 0.2F, (mc, s) -> {
         sheet(mc).mouseMoved(0.0, 0.0);
         oddsCards(mc, s);
      });
      script.capture("six_tiers", SHEET, 0.6F);
      closeSheet(script, "weights", 0.9F);
   }

   static void openSheet(ClientAudit.Script script, String tag) {
      script.action(tag + "_tap_e", GAME, 0.3F, (mc, s) -> ClientAudit.Script.tapKey(mc, 69));
      script.waitFor(tag + "_sheet_open", SHEET, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
   }

   private static void closeRoll(ClientAudit.Script script, String tag) {
      script.key(tag + "_done", REVEAL, 0.1F, 256);
      script.waitFor(tag + "_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null && !GrimoireRollScreen.showing());
   }

   static void closeSheet(ClientAudit.Script script, String tag, float at) {
      script.key(tag + "_close", SHEET, at, 256);
      script.waitFor(tag + "_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null);
   }

   private static GrimoireBagScenario.Saved snapshot(Minecraft mc) {
      RerollState r = CloverRerolls.of(mc.player);
      return new GrimoireBagScenario.Saved(
         r.grimoire(), r.race(), r.status(), r.bag(), r.slots(), List.copyOf(r.stored()), equipped(mc), ClientUnlocks.locks(mc.player).book()
      );
   }

   private static void oddsCards(Minecraft mc, ClientAudit.Script s) {
      List<GrimoireBagData.Tier> tiers = GrimoireBagData.tiers();
      boolean ok = tiers.stream().map(GrimoireBagData.Tier::id).toList().equals(TIERS);
      StringBuilder detail = new StringBuilder();
      double sum = 0.0;

      for (int i = 0; ok && i < tiers.size(); i++) {
         GrimoireBagData.Tier t = tiers.get(i);
         double pool = GrimoirePoolRules.tierChance(t.id(), CloverCeremony.rarityWeights());
         ok = has(mc, "grimtier." + t.id())
            && Math.abs(pool - t.odds()) < 1.0E-12
            && Math.abs(t.odds() - TIER_ODDS[i]) < 5.0E-6
            && GrimoireBagData.tierLeaves(t).equals(TIER_LEAVES.get(i))
            && Language.getInstance().has("blockclover.screen.grimoire.rarity." + t.id());
         sum += t.odds();
         detail.append(t.id())
            .append(' ')
            .append(String.format(Locale.ROOT, "%.4f", t.odds()))
            .append(' ')
            .append(GrimoireBagData.tierLeaves(t))
            .append("-leaf ")
            .append(t.books())
            .append("; ");
      }

      HageQa.result(s, "six_odds_cards_match_pool", ok && Math.abs(sum - 1.0) < 1.0E-9, detail.toString());
   }

   static void tierOf(ClientAudit.Script s, String name, String book, String tier, int leaves) {
      String id = GrimoireBagData.rarity(book);
      boolean ok = TIERS.contains(id)
         && (tier == null || id.equals(tier))
         && (leaves == 0 || GrimoireBagData.leaves(book) == leaves)
         && Language.getInstance().has("blockclover.screen.grimoire.rarity." + id)
         && GrimoireBagData.tones(id) != null
         && GrimoireBagData.tiers().stream().anyMatch(t -> t.id().equals(id) && t.tones().equals(GrimoireBagData.tones(id)));
      HageQa.result(
         s,
         "tier_" + name,
         ok,
         book
            + " -> "
            + id
            + " ("
            + Language.getInstance().getOrDefault("blockclover.screen.grimoire.rarity." + id)
            + ", "
            + GrimoireBagData.leaves(book)
            + "-leaf)"
      );
   }

   private static CloverStatSheetScreen sheet(Minecraft mc) {
      return (CloverStatSheetScreen)mc.gui.screen();
   }

   private static String tab(Minecraft mc) {
      return mc.gui.screen() instanceof CloverStatSheetScreen sheet ? sheet.tab() : "";
   }

   static boolean has(Minecraft mc, String id) {
      return mc.gui.screen() instanceof CloverStatSheetScreen sheet && sheet.paintedRegions().stream().anyMatch(r -> r.id().equals(id));
   }

   private static boolean counts(Minecraft mc, int n) {
      RerollState s = CloverRerolls.of(mc.player);
      return s.grimoire() == n && s.race() == n && s.status() == n && !s.bag();
   }

   private static boolean shows(Minecraft mc, String book) {
      return mc.gui.screen() instanceof CloverStatSheetScreen sheet && sheet.drawnBook().equals(book);
   }

   private static String equipped(Minecraft mc) {
      CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(mc.player);
      return book == null ? "" : book.id();
   }

   private static void bagSection(Minecraft mc) {
      if (has(mc, "act.grim_bag")) {
         click(mc, "act.grim_bag");
      }
   }

   static void click(Minecraft mc, String id) {
      CloverStatSheetScreen sheet = sheet(mc);
      StatSheetLayout.Region r = sheet.paintedRegions()
         .stream()
         .filter(xx -> xx.id().equals(id))
         .findFirst()
         .orElseThrow(() -> new IllegalStateException("no region " + id + " on " + sheet.tab()));
      int[] d = sheet.drawn();
      double gs = mc.getWindow().getGuiScale();
      double x = (d[0] + (r.x() + r.w() / 2.0) * d[2]) / gs;
      double y = (d[1] + (r.y() + r.h() / 2.0) * d[2]) / gs;
      sheet.mouseMoved(x, y);
      sheet.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)), false);
   }

   private record Saved(int grimoire, int race, int status, boolean bag, int slots, List<String> stored, String equipped, String pageBook) {
   }
}
