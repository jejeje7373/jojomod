package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.RoadTrinketScreen;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.paint.RoadEquipmentPage;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.TrinketTip;
import com.blockclover.loot.LootPopupRules;
import com.blockclover.loot.LootRules;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.loot.TrinketCompare;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.StatRules;
import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import org.lwjgl.glfw.GLFW;

public final class EquipmentEntryScenario implements ClientQaScenario {
   private static final Class<?> WORLD = ClientAudit.InGame.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final String BANGLE = "bell_bangle";
   private static final String RING = "warden_iron_ring";
   private static final RoadTrinkets.Collection EXISTING = new RoadTrinkets.Collection(
      Map.of("west_portal", "warden_iron_ring", "earlier_bracelet", "bell_bangle", "repeat_bracelet", "bell_bangle", "empty_roll", ""),
      Map.of("ring", "warden_iron_ring")
   );
   private static final String PLAIT = "wheat_plait_band";
   private static final String BELL = "chapel_bell_ring";
   private static final List<RoadTrinkets.Owned> COPIES = List.of(
      new RoadTrinkets.Owned("qa-plait-c1", "wheat_plait_band", "common", false, "qa"),
      new RoadTrinkets.Owned("qa-plait-c2", "wheat_plait_band", "common", false, "qa"),
      new RoadTrinkets.Owned("qa-plait-u", "wheat_plait_band", "uncommon", false, "qa"),
      new RoadTrinkets.Owned("qa-bell", "chapel_bell_ring", "common", false, "qa")
   );
   private RoadTrinkets.Collection previous;
   private CloverPlayerGrimoire previousBook;
   private PlayerStats previousStats;
   private GameType previousMode;
   private float previousHealth;
   private double baselineSpeed;
   private String award;
   private int[] window;
   private static final StatSheetLayout.Lang LANG = (key, args) -> Component.translatable(key, args).getString();

   @Override
   public String description() {
      return "Ordinary E to Equipment before and after a Road trinket hand-in";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("fresh_level_one_without_a_book_or_any_receipt", WORLD, 0.4F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.previous = RoadTrinkets.of(p);
         this.previousBook = CloverPlayerGrimoire.of(p);
         this.previousStats = CloverStats.stats(p);
         this.previousHealth = p.getHealth();
         this.previousMode = p.gameMode();
         p.setGameMode(GameType.SURVIVAL);
         p.setData(CloverAttachments.ROAD_TRINKETS, RoadTrinkets.Collection.EMPTY);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, CloverPlayerGrimoire.NONE);
         CloverStats.set(p, PlayerStats.UNROLLED.withRoll("human", "commoner"));
         this.baselineSpeed = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
         return null;
      }));
      s.waitFor(
         "fresh_player_synced",
         WORLD,
         0.0F,
         12.0F,
         mc -> RoadTrinkets.of(mc.player).equals(RoadTrinkets.Collection.EMPTY)
            && CloverPlayerGrimoire.owned(mc.player) == null
            && CloverStats.stats(mc.player).level() == 1
      );
      openWithE(s, "fresh");
      s.capture("fresh_e_status_before_any_reward", SHEET, 0.2F);
      click(s, "open_equipment_from_visible_rail", "tab.equipment");
      s.waitFor(
         "empty_collection_and_four_clickable_slots",
         SHEET,
         0.0F,
         8.0F,
         mc -> {
            RoadEquipmentPage page = page(mc);
            return page != null
               && page.foundCount() == 0
               && page.equippedCount() == 0
               && page.owned().isEmpty()
               && page.choice().isEmpty()
               && !hasRegion(mc, "gear.apply")
               && RoadTrinkets.SLOTS.stream().allMatch(slot -> hasRegion(mc, "gear.slot." + slot));
         }
      );
      s.capture("ordinary_e_equipment_before_first_reward", SHEET, 0.2F);
      click(s, "empty_necklace_slot_by_pointer", "gear.slot.necklace");
      s.waitFor("empty_necklace_selected", SHEET, 0.0F, 5.0F, mc -> page(mc).slot().equals("necklace"));
      s.key("keyboard_move_one_slot", SHEET, 0.0F, 262);
      s.waitFor("empty_bracelet_selected", SHEET, 0.0F, 5.0F, mc -> page(mc).slot().equals("bracelet"));
      s.key("leave_empty_page_with_e", SHEET, 0.0F, 69);
      s.action("load_existing_collection_with_its_saved_slot", WORLD, 0.2F, (mc, audit) -> HageQa.onServer(mc, p -> {
         Codec<RoadTrinkets.Collection> codec = RoadTrinkets.Collection.CODEC.codec();
         JsonElement saved = (JsonElement)codec.encodeStart(JsonOps.INSTANCE, EXISTING).getOrThrow();
         p.setData(CloverAttachments.ROAD_TRINKETS, (RoadTrinkets.Collection)codec.parse(JsonOps.INSTANCE, saved).getOrThrow());
         CloverStats.apply(p);
         return null;
      }));
      s.waitFor("saved_collection_synced", WORLD, 0.0F, 10.0F, mc -> RoadTrinkets.of(mc.player).equals(EXISTING));
      openWithE(s, "returning");
      s.action("keyboard_cycle_to_equipment", SHEET, 0.0F, (mc, audit) -> {
         for (int i = 0; i < 10 && !sheet(mc).tab().equals("equipment"); i++) {
            ClientAudit.Script.press(mc, 258);
         }
      });
      s.waitFor("saved_items_counted_once", SHEET, 0.0F, 8.0F, mc -> page(mc) != null && page(mc).foundCount() == 2 && page(mc).equippedCount() == 1);
      click(s, "show_owned_rings", "gear.slot.ring");
      s.waitFor(
         "saved_ring_in_compatible_list",
         SHEET,
         0.0F,
         5.0F,
         mc -> page(mc).owned().equals(List.of("warden_iron_ring")) && hasRegion(mc, "gear.item.warden_iron_ring") && !hasRegion(mc, "gear.item.bell_bangle")
      );
      click(s, "show_owned_bracelets", "gear.slot.bracelet");
      s.waitFor("saved_bracelet_in_compatible_list", SHEET, 0.0F, 5.0F, mc -> page(mc).owned().equals(List.of("bell_bangle")));
      s.key("equip_bangle_from_keyboard", SHEET, 0.0F, 257);
      s.waitFor(
         "bangle_and_ring_equipped",
         SHEET,
         0.0F,
         10.0F,
         mc -> page(mc).equippedCount() == 2 && "bell_bangle".equals(RoadTrinkets.of(mc.player).wornBase("bracelet"))
      );
      s.action(
         "verify_bangle_speed_and_ring_health",
         SHEET,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               double speed = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
               double health = p.getMaxHealth();
               StatRules.Derived base = StatRules.derive(CloverStats.table(), CloverStats.stats(p));
               HageQa.result(
                  audit,
                  "authoritative_speed_and_health",
                  near(speed, this.baselineSpeed * 1.06) && near(health, base.health() * 1.06),
                  "speed " + speed + ", max health " + health
               );
               return null;
            }
         )
      );
      s.capture("existing_collection_equipped_from_normal_e", SHEET, 0.25F);
      s.key("close_with_bangle_equipped", SHEET, 0.0F, 69);
      s.action("receive_real_carter_award", WORLD, 0.25F, (mc, audit) -> this.award = HageQa.onServer(mc, p -> RoadTrinkets.grant(p, "washout")));
      s.waitFor(
         "actual_hand_in_popup_matches_owner_receipt",
         ClientAudit.AnyScreen.class,
         0.0F,
         10.0F,
         mc -> mc.gui.screen() instanceof RoadTrinketScreen receipt
            && receipt.pieceId().equals(this.award)
            && this.award.equals(RoadTrinkets.of(mc.player).receipts().get("washout"))
      );
      s.capture("carter_receipt_before_swap", RoadTrinketScreen.class, 0.25F);
      s.key("enter_on_view_equipment", RoadTrinketScreen.class, 0.0F, 257);
      s.waitFor(
         "new_variant_selected_without_equipping",
         SHEET,
         0.0F,
         10.0F,
         mc -> page(mc) != null
            && page(mc).owned().size() == 2
            && page(mc).foundCount() == 3
            && this.award.equals(page(mc).choice())
            && "bell_bangle".equals(page(mc).collection().wornBase("bracelet"))
      );
      s.capture("receipt_selected_second_compatible_piece", SHEET, 0.2F);
      s.key("select_previous_owned_piece", SHEET, 0.0F, 265);
      s.waitFor("keyboard_selected_existing_bangle", SHEET, 0.0F, 5.0F, mc -> "bell_bangle".equals(page(mc).choice()));
      s.action("pick_earned_variant_with_pointer", SHEET, 0.0F, (mc, audit) -> click(mc, "gear.item." + this.award));
      s.waitFor("pointer_selected_earned_variant", SHEET, 0.0F, 5.0F, mc -> this.award.equals(page(mc).choice()));
      click(s, "swap_in_earned_variant", "gear.apply");
      s.waitFor(
         "swap_keeps_two_slots_equipped",
         SHEET,
         0.0F,
         12.0F,
         mc -> this.award.equals(page(mc).collection().wornBase("bracelet"))
            && page(mc).equippedCount() == 2
            && "warden_iron_ring".equals(page(mc).collection().wornBase("ring"))
      );
      s.action(
         "verify_old_speed_removed_and_new_bonus_applied",
         SHEET,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               StatRules.Derived stats = CloverStats.derived(p);
               StatRules.Derived base = StatRules.derive(CloverStats.table(), CloverStats.stats(p));
               double speed = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
               String s0$ = this.award;

               boolean active = switch (s0$) {
                  case "copper_cuff" -> near(stats.meleeDamage(), base.meleeDamage() + 0.05);
                  case "braided_cord" -> near(stats.regenActive(), base.regenActive() * 1.15);
                  default -> false;
               };
               HageQa.result(
                  audit,
                  "swap_replaced_only_the_bracelet_effect",
                  active && near(speed, this.baselineSpeed),
                  this.award + ", speed " + speed + ", melee " + stats.meleeDamage() + ", regen " + stats.regenActive()
               );
               return null;
            }
         )
      );
      click(s, "open_collection_view", "gear.view.collection");
      s.waitFor(
         "collection_marks_both_worn",
         SHEET,
         0.0F,
         6.0F,
         mc -> sheet(mc).equipmentView().equals("collection")
            && "warden_iron_ring".equals(page(mc).collection().wornBase("ring"))
            && "ring".equals(page(mc).wornSlot("warden_iron_ring"))
            && "bracelet".equals(page(mc).wornSlot(this.award))
            && page(mc).wornSlot("bell_bangle") == null
      );
      s.capture("collection_worn_seals", SHEET, 0.25F);
      click(s, "collection_select_unworn_bangle", "gear.cell.bell_bangle");
      s.waitFor("collection_bangle_selected", SHEET, 0.0F, 5.0F, mc -> "bell_bangle".equals(sheet(mc).collectionBase()));
      click(s, "collection_swap_in_bangle", "gear.col.equip");
      s.waitFor(
         "collection_seal_moves_to_bangle",
         SHEET,
         0.0F,
         10.0F,
         mc -> "bracelet".equals(page(mc).wornSlot("bell_bangle"))
            && page(mc).wornSlot(this.award) == null
            && "ring".equals(page(mc).wornSlot("warden_iron_ring"))
      );
      s.capture("collection_worn_seals_after_swap", SHEET, 0.25F);
      s.action("collection_select_award_again", SHEET, 0.15F, (mc, audit) -> click(mc, "gear.cell." + this.award));
      s.waitFor("collection_award_selected", SHEET, 0.0F, 5.0F, mc -> this.award.equals(sheet(mc).collectionBase()));
      click(s, "collection_swap_award_back", "gear.col.equip");
      s.waitFor("collection_award_worn_again", SHEET, 0.0F, 10.0F, mc -> "bracelet".equals(page(mc).wornSlot(this.award)));
      s.action("remember_window", SHEET, 0.0F, (mc, audit) -> this.window = new int[]{mc.getWindow().getWidth(), mc.getWindow().getHeight()});
      s.action("hover_unworn_bangle_cell", SHEET, 0.15F, (mc, audit) -> hover(mc, "gear.cell.bell_bangle"));
      s.waitFor("bangle_cell_hovered", SHEET, 0.0F, 5.0F, mc -> "gear.cell.bell_bangle".equals(sheet(mc).hovered()));
      s.action(
         "compare_rows_equal_the_shared_rules",
         SHEET,
         0.0F,
         (mc, audit) -> {
            TrinketCompare.Compare got = page(mc).compare(LANG, "bell_bangle");
            RoadTrinkets.Collection gear = RoadTrinkets.of(mc.player);
            List<LootPopupRules.Item> worn = RoadTrinkets.SLOTS
               .stream()
               .map(slot -> gear.piece(gear.worn().get(slot)))
               .filter(Objects::nonNull)
               .map(o -> new LootPopupRules.Item(o.id(), o.base(), o.rarity()))
               .toList();
            RoadTrinkets.Owned own = gear.best("bell_bangle");
            TrinketCompare.Compare want = TrinketCompare.compare(
               LootRules.data(), LANG::tr, RoadTrinkets.wearer(mc.player), worn, new LootPopupRules.Item(own.id(), own.base(), own.rarity())
            );
            String lost = this.award.equals("copper_cuff") ? "meleeDamage" : "activeRegen";
            boolean rows = got != null
               && got.state() == TrinketCompare.State.SWAP
               && got.worn() != null
               && got.worn().base().equals(this.award)
               && got.deltas().size() == 2
               && got.deltas().get(0).key().equals("movementSpeed")
               && got.deltas().get(0).gain()
               && got.deltas().get(0).text().equals("+6%")
               && got.deltas().get(1).key().equals(lost)
               && !got.deltas().get(1).gain();
            HageQa.result(audit, "hover_compare_matches_trinket_compare", rows && want.equals(got), String.valueOf(got));
         }
      );

      for (int[] size : new int[][]{{1920, 1080}, {1280, 720}, {854, 480}}) {
         String tag = size[0] + "x" + size[1];
         viewport(s, tag, size[0], size[1]);
         s.action("hover_bangle_cell_" + tag, SHEET, 0.2F, (mc, audit) -> hover(mc, "gear.cell.bell_bangle"));
         s.capture("compare_swap_gain_and_loss_" + tag, SHEET, 0.3F);
         s.action("hover_worn_ring_cell_" + tag, SHEET, 0.1F, (mc, audit) -> hover(mc, "gear.cell.warden_iron_ring"));
         s.waitFor(
            "worn_ring_card_" + tag,
            SHEET,
            0.0F,
            5.0F,
            mc -> {
               TrinketCompare.Compare c = page(mc).compare(LANG, "warden_iron_ring");
               return c != null
                  && c.state() == TrinketCompare.State.WORN
                  && c.worn() == null
                  && c.deltas().isEmpty()
                  && "ring".equals(page(mc).wornSlot("warden_iron_ring"))
                  && "bracelet".equals(page(mc).wornSlot(this.award));
            }
         );
         s.capture("hover_worn_piece_and_seals_" + tag, SHEET, 0.3F);
      }

      s.key("keys_move_the_collection_selection", SHEET, 0.1F, 262);
      s.waitFor("keys_show_the_selected_cells_cards", SHEET, 0.0F, 5.0F, mc -> ("gear.cell." + sheet(mc).collectionBase()).equals(sheet(mc).hovered()));
      s.capture("collection_keys_854x480", SHEET, 0.3F);
      click(s, "back_to_loadout_view", "gear.view.loadout");
      click(s, "loadout_bracelets", "gear.slot.bracelet");
      s.action("hover_bangle_row", SHEET, 0.15F, (mc, audit) -> hover(mc, "gear.item.bell_bangle"));
      s.waitFor("docked_cards_follow_the_hovered_row", SHEET, 0.0F, 5.0F, mc -> "gear.item.bell_bangle".equals(page(mc).hover()));
      s.capture("loadout_docked_compare_854x480", SHEET, 0.3F);
      viewport(s, "loadout_1280x720", 1280, 720);
      s.action("hover_bangle_row_1280", SHEET, 0.2F, (mc, audit) -> hover(mc, "gear.item.bell_bangle"));
      s.capture("loadout_docked_compare_1280x720", SHEET, 0.3F);
      s.key("empty_the_bracelet_slot", SHEET, 0.1F, 259);
      s.waitFor(
         "empty_slot_gains_everything",
         SHEET,
         0.0F,
         8.0F,
         mc -> {
            TrinketCompare.Compare c = page(mc).compare(LANG, "bell_bangle");
            return !page(mc).collection().worn().containsKey("bracelet")
               && c != null
               && c.state() == TrinketCompare.State.EMPTY
               && c.deltas().isEmpty()
               && c.note() != null
               && c.worn() == null;
         }
      );

      for (int[] size : new int[][]{{1920, 1080}, {1280, 720}, {854, 480}}) {
         String tag = size[0] + "x" + size[1];
         viewport(s, "empty_" + tag, size[0], size[1]);
         s.action("hover_bangle_row_empty_" + tag, SHEET, 0.2F, (mc, audit) -> hover(mc, "gear.item.bell_bangle"));
         s.capture("empty_slot_" + tag, SHEET, 0.3F);
      }

      s.action("restore_window", SHEET, 0.0F, (mc, audit) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.window[0], this.window[1]));
      s.waitFor("window_restored", SHEET, 0.0F, 8.0F, mc -> mc.getWindow().getWidth() == this.window[0] && mc.getWindow().getHeight() == this.window[1]);
      s.action("pick_award_row_again", SHEET, 0.15F, (mc, audit) -> click(mc, "gear.item." + this.award));
      s.key("wear_the_award_again", SHEET, 0.1F, 257);
      s.waitFor("award_worn_before_closing", SHEET, 0.0F, 10.0F, mc -> this.award.equals(page(mc).collection().wornBase("bracelet")));
      s.key("close_after_swapping", SHEET, 0.0F, 69);
      openWithE(s, "after_swap");
      click(s, "reopen_equipment_from_tab", "tab.equipment");
      s.waitFor("equipment_page_reopened", SHEET, 0.0F, 6.0F, mc -> page(mc) != null);
      click(s, "inspect_worn_bracelet", "gear.slot.bracelet");
      s.waitFor(
         "reopen_selects_the_worn_variant",
         SHEET,
         0.0F,
         8.0F,
         mc -> this.award.equals(page(mc).choice()) && page(mc).foundCount() == 3 && page(mc).equippedCount() == 2
      );
      s.capture("ordinary_e_reopened_after_swap", SHEET, 0.2F);
      s.key("remove_active_bracelet_by_keyboard", SHEET, 0.0F, 259);
      s.waitFor(
         "removal_keeps_both_owned_bracelets",
         SHEET,
         0.0F,
         8.0F,
         mc -> page(mc).equippedCount() == 1 && page(mc).owned().size() == 2 && !page(mc).collection().worn().containsKey("bracelet")
      );
      s.key("finish_in_world", SHEET, 0.0F, 69);
      s.action("own_copies_of_two_bases", WORLD, 0.2F, (mc, audit) -> HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.ROAD_TRINKETS, new RoadTrinkets.Collection(Map.of(), Map.of(), COPIES, LootRules.Counters.ZERO, Map.of(), List.of()));
         return null;
      }));
      s.waitFor("copies_synced", WORLD, 0.0F, 10.0F, mc -> RoadTrinkets.of(mc.player).pieces().size() == 4);
      openWithE(s, "copies");
      click(s, "copies_equipment_tab", "tab.equipment");
      click(s, "copies_collection_view", "gear.view.collection");
      click(s, "copies_select_plait", "gear.cell.wheat_plait_band");
      s.waitFor(
         "copies_listed_per_rarity",
         SHEET,
         0.0F,
         6.0F,
         mc -> "wheat_plait_band".equals(sheet(mc).collectionBase())
            && page(mc).count("wheat_plait_band") == 3
            && page(mc)
               .copies(LANG, "wheat_plait_band")
               .equals(List.of(new TrinketTip.Copy("common", "Common 2"), new TrinketTip.Copy("uncommon", "Uncommon 1")))
            && page(mc).copies(LANG, "chapel_bell_ring").isEmpty()
            && "qa-plait-u".equals(page(mc).equipTarget("wheat_plait_band"))
      );
      viewport(s, "copies_1280x720", 1280, 720);
      s.action("copies_hover_plait", SHEET, 0.2F, (mc, audit) -> hover(mc, "gear.cell.wheat_plait_band"));
      s.capture("copies_badge_and_rarity_list_1280x720", SHEET, 0.3F);
      s.action("copies_restore_window", SHEET, 0.0F, (mc, audit) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.window[0], this.window[1]));
      s.waitFor("copies_window_restored", SHEET, 0.0F, 8.0F, mc -> mc.getWindow().getWidth() == this.window[0] && mc.getWindow().getHeight() == this.window[1]);
      s.key("copies_close", SHEET, 0.0F, 69);
      this.fullCollection(s);
      s.action("restore_qa_player", WORLD, 0.3F, (mc, audit) -> HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.ROAD_TRINKETS, this.previous);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.previousBook);
         CloverStats.set(p, this.previousStats);
         p.setHealth(this.previousHealth);
         p.setGameMode(this.previousMode);
         return null;
      }));
   }

   private void fullCollection(ClientAudit.Script s) {
      List<LootRules.Base> bases = LootRules.allBases(LootRules.data());
      String ring = "warden_iron_ring";
      List<String> bracelets = bases.stream().filter(b -> b.slot().equals("bracelet")).map(LootRules.Base::id).sorted().toList();
      String firstB = bracelets.getFirst();
      String lastB = bracelets.getLast();
      s.action(
         "own_every_base_at_three_rarities",
         WORLD,
         0.2F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               List<RoadTrinkets.Owned> all = new ArrayList<>();

               for (LootRules.Base b : bases) {
                  String[] tiers = new String[]{"common", "common", "uncommon", "uncommon", "rare"};

                  for (int i = 0; i < tiers.length; i++) {
                     all.add(new RoadTrinkets.Owned("qa-full-" + b.id() + "-" + i, b.id(), tiers[i], false, "qa"));
                  }
               }

               p.setData(
                  CloverAttachments.ROAD_TRINKETS,
                  new RoadTrinkets.Collection(Map.of(), Map.of("ring", "qa-full-" + ring + "-4"), all, LootRules.Counters.ZERO, Map.of(), List.of())
               );
               return null;
            }
         )
      );
      s.waitFor("full_collection_synced", WORLD, 0.0F, 10.0F, mc -> RoadTrinkets.of(mc.player).pieces().size() == bases.size() * 5);
      openWithE(s, "full");
      click(s, "full_equipment_tab", "tab.equipment");
      click(s, "full_collection_view", "gear.view.collection");
      String lastCell = "gear.cell." + RoadEquipmentPage.cells().getLast().base();
      s.waitFor(
         "full_grid_every_cell_whole_inside_the_frame",
         SHEET,
         0.0F,
         6.0F,
         mc -> sheet(mc).equipmentView().equals("collection")
            && RoadEquipmentPage.cells()
               .stream()
               .allMatch(c -> sheet(mc).paintedRegions().stream().anyMatch(r -> r.id().equals("gear.cell." + c.base()) && r.y() >= 84 && r.y() + r.h() <= 373))
            && !hasRegion(mc, "gear.rail.col")
      );
      s.action("full_wheel_down_on_the_grid", SHEET, 0.1F, (mc, audit) -> wheel(mc, lastCell, -1, 5));
      s.action("full_last_cell_hovered", SHEET, 0.15F, (mc, audit) -> hover(mc, lastCell));
      s.waitFor("full_last_cell_visible_and_hittable", SHEET, 0.0F, 5.0F, mc -> lastCell.equals(sheet(mc).hovered()));

      for (int[] size : new int[][]{{854, 480}, {1920, 1080}}) {
         String tag = size[0] + "x" + size[1];
         viewport(s, "full_grid_" + tag, size[0], size[1]);
         s.action("full_hover_last_cell_" + tag, SHEET, 0.2F, (mc, audit) -> hover(mc, lastCell));
         s.capture("full_grid_last_cell_cards_" + tag, SHEET, 0.3F);
      }

      click(s, "full_loadout_view", "gear.view.loadout");
      click(s, "full_bracelets", "gear.slot.bracelet");
      s.waitFor(
         "full_bracelets_eight_rows_and_a_rail",
         SHEET,
         0.0F,
         6.0F,
         mc -> page(mc).owned().size() == bracelets.size()
            && sheet(mc).paintedRegions().stream().filter(r -> r.id().startsWith("gear.item.")).count() == 8L
            && hasRegion(mc, "gear.rail.own")
            && hasRegion(mc, "gear.item." + firstB)
            && !hasRegion(mc, "gear.item." + lastB)
      );
      s.capture("full_bracelets_top_1920x1080", SHEET, 0.3F);
      s.action("full_wheel_to_the_bottom", SHEET, 0.1F, (mc, audit) -> wheel(mc, "gear.item." + firstB, -1, 20));
      s.action("full_hover_last_bracelet", SHEET, 0.15F, (mc, audit) -> hover(mc, "gear.item." + lastB));
      s.waitFor(
         "full_wheel_shows_the_last_row_hittable",
         SHEET,
         0.0F,
         5.0F,
         mc -> ("gear.item." + lastB).equals(sheet(mc).hovered()) && !hasRegion(mc, "gear.item." + firstB)
      );
      s.action("full_wheel_back_to_the_top", SHEET, 0.1F, (mc, audit) -> wheel(mc, "gear.item." + lastB, 1, 20));
      s.waitFor("full_wheel_up_shows_the_first_row", SHEET, 0.0F, 5.0F, mc -> hasRegion(mc, "gear.item." + firstB) && !hasRegion(mc, "gear.item." + lastB));
      s.key("full_key_up_wraps_to_the_last", SHEET, 0.1F, 265);
      s.waitFor("full_keys_scroll_the_selection_into_view", SHEET, 0.0F, 5.0F, mc -> lastB.equals(page(mc).choice()) && hasRegion(mc, "gear.item." + lastB));
      s.key("full_key_down_wraps_to_the_first", SHEET, 0.1F, 264);
      s.waitFor("full_keys_scroll_back_up", SHEET, 0.0F, 5.0F, mc -> firstB.equals(page(mc).choice()) && hasRegion(mc, "gear.item." + firstB));
      s.action("full_drag_the_thumb_to_the_bottom", SHEET, 0.1F, (mc, audit) -> {
         StatSheetLayout.Region rail = sheet(mc).paintedRegions().stream().filter(r -> r.id().equals("gear.rail.own")).findFirst().orElseThrow();
         double[] top = gui(mc, rail.x() + rail.w() / 2.0, rail.y() + 2);
         double[] bottom = gui(mc, rail.x() + rail.w() / 2.0, rail.y() + rail.h() + 40);
         MouseButtonInfo button = new MouseButtonInfo(0, 0);
         sheet(mc).mouseClicked(new MouseButtonEvent(top[0], top[1], button), false);
         sheet(mc).mouseDragged(new MouseButtonEvent(bottom[0], (top[1] + bottom[1]) / 2.0, button), 0.0, 0.0);
         sheet(mc).mouseDragged(new MouseButtonEvent(bottom[0], bottom[1], button), 0.0, 0.0);
         sheet(mc).mouseReleased(new MouseButtonEvent(bottom[0], bottom[1], button));
      });
      s.waitFor(
         "full_drag_shows_the_last_row",
         SHEET,
         0.0F,
         5.0F,
         mc -> hasRegion(mc, "gear.item." + lastB) && !hasRegion(mc, "gear.item." + firstB) && firstB.equals(page(mc).choice())
      );
      s.action("full_hover_last_bracelet_after_drag", SHEET, 0.15F, (mc, audit) -> hover(mc, "gear.item." + lastB));
      s.capture("full_bracelets_dragged_to_the_bottom_1920x1080", SHEET, 0.3F);
      viewport(s, "full_bracelets_854x480", 854, 480);
      s.action("full_hover_last_bracelet_854", SHEET, 0.2F, (mc, audit) -> hover(mc, "gear.item." + lastB));
      s.capture("full_bracelets_dragged_to_the_bottom_854x480", SHEET, 0.3F);
      s.action("full_restore_window", SHEET, 0.0F, (mc, audit) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.window[0], this.window[1]));
      s.waitFor("full_window_restored", SHEET, 0.0F, 8.0F, mc -> mc.getWindow().getWidth() == this.window[0] && mc.getWindow().getHeight() == this.window[1]);
      s.key("full_close", SHEET, 0.0F, 69);
   }

   private static double[] gui(Minecraft mc, double tx, double ty) {
      int[] origin = sheet(mc).drawn();
      double scale = mc.getWindow().getGuiScale();
      return new double[]{(origin[0] + tx * origin[2]) / scale, (origin[1] + ty * origin[2]) / scale};
   }

   private static void wheel(Minecraft mc, String id, int dir, int notches) {
      double[] at = hover(mc, id);

      for (int i = 0; i < notches; i++) {
         sheet(mc).mouseScrolled(at[0], at[1], 0.0, dir);
      }
   }

   static void openWithE(ClientAudit.Script s, String step) {
      s.action(step + "_press_e_in_world", WORLD, 0.2F, (mc, audit) -> ClientAudit.Script.tapKey(mc, 69));
      s.waitFor(step + "_normal_sheet_shows_equipment_tab", SHEET, 0.0F, 10.0F, mc -> sheet(mc).tab().equals("status") && hasRegion(mc, "tab.equipment"));
   }

   private static CloverStatSheetScreen sheet(Minecraft mc) {
      return (CloverStatSheetScreen)mc.gui.screen();
   }

   private static RoadEquipmentPage page(Minecraft mc) {
      return sheet(mc).tab().equals("equipment") ? sheet(mc).equipmentPage() : null;
   }

   static boolean hasRegion(Minecraft mc, String id) {
      return sheet(mc).paintedRegions().stream().anyMatch(region -> region.id().equals(id));
   }

   static void click(ClientAudit.Script s, String step, String id) {
      s.action(step, SHEET, 0.15F, (mc, audit) -> click(mc, id));
   }

   private static void click(Minecraft mc, String id) {
      double[] at = hover(mc, id);
      sheet(mc).mouseClicked(new MouseButtonEvent(at[0], at[1], new MouseButtonInfo(0, 0)), false);
   }

   private static double[] hover(Minecraft mc, String id) {
      CloverStatSheetScreen screen = sheet(mc);
      StatSheetLayout.Region target = screen.paintedRegions().stream().filter(region -> region.id().equals(id)).findFirst().orElseThrow();
      int[] origin = screen.drawn();
      double scale = mc.getWindow().getGuiScale();
      double x = (origin[0] + (target.x() + target.w() / 2.0) * origin[2]) / scale;
      double y = (origin[1] + (target.y() + target.h() / 2.0) * origin[2]) / scale;
      screen.mouseMoved(x, y);
      return new double[]{x, y};
   }

   private static void viewport(ClientAudit.Script s, String label, int w, int h) {
      s.action(label + "_viewport", SHEET, 0.0F, (mc, audit) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h));
      s.waitFor(label + "_viewport_ready", SHEET, 0.0F, 8.0F, mc -> mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h);
   }

   private static boolean near(double a, double b) {
      return Math.abs(a - b) < 1.0E-4;
   }
}
