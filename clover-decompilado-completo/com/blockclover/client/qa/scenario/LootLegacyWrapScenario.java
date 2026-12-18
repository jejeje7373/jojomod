package com.blockclover.client.qa.scenario;

import com.blockclover.client.loot.LootRevealScreen;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.loot.TrinketTrade;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.stats.CloverStats;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import org.jspecify.annotations.Nullable;

public final class LootLegacyWrapScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final RoadTrinkets.Owned OWNED = new RoadTrinkets.Owned("qa-legacy-owned", "chapel_bell_ring", "uncommon", false, "qa");
   private static final RoadTrinkets.Owned HAND = new RoadTrinkets.Owned("qa-legacy-hand", "wheat_plait_band", "common", false, "qa");
   private static final RoadTrinkets.Owned TAMPER = new RoadTrinkets.Owned("qa-legacy-tamper", "ox_hide_cuff", "common", false, "qa");
   private static final RoadTrinkets.Owned OFFHAND = new RoadTrinkets.Owned("qa-legacy-offhand", "quartz_ring", "common", false, "qa");
   private static final RoadTrinkets.Owned HEAD = new RoadTrinkets.Owned("qa-legacy-head", "ember_band", "uncommon", false, "qa");
   private static final RoadTrinkets.Owned HOTBAR = new RoadTrinkets.Owned("qa-legacy-hotbar", "ox_hide_cuff", "uncommon", false, "qa");
   private static final RoadTrinkets.Owned MAIN = new RoadTrinkets.Owned("qa-legacy-main", "chapel_bell_ring", "common", false, "qa");
   private static final List<RoadTrinkets.Owned> ON_LOGIN = List.of(OFFHAND, HEAD, HOTBAR, MAIN);
   private RoadTrinkets.Collection original;
   @Nullable
   private GameType mode;

   @Override
   public String description() {
      return "Wrap removed: no wrap in COLLECTION; legacy wrapped items return on right-click and on relog (offhand too); tampered refused";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("stage", GAME, 0.5F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.original = RoadTrinkets.of(p);
         this.mode = p.gameMode();
         p.setGameMode(GameType.SURVIVAL);
         clearWrapped(p);
         p.setData(CloverAttachments.ROAD_TRINKETS, RoadTrinkets.Collection.EMPTY.plus(OWNED));
         return null;
      }));
      s.waitFor("collection_synced", GAME, 0.0F, 8.0F, mc -> RoadTrinkets.of(mc.player).pieces().size() == 1);
      s.action("press_e", GAME, 0.2F, (mc, a) -> ClientAudit.Script.tapKey(mc, 69));
      s.waitFor("sheet_open", SHEET, 0.0F, 10.0F, mc -> has(mc, "tab.equipment"));
      click(s, "open_equipment", "tab.equipment");
      s.waitFor("equipment_open", SHEET, 0.0F, 8.0F, mc -> sheet(mc).equipmentPage() != null);
      click(s, "open_collection", "gear.view.collection");
      s.waitFor("collection_open", SHEET, 0.0F, 6.0F, mc -> sheet(mc).equipmentView().equals("collection") && has(mc, "gear.cell." + OWNED.base()));
      click(s, "select_owned_piece", "gear.cell." + OWNED.base());
      s.waitFor("owned_piece_selected", SHEET, 0.0F, 5.0F, mc -> OWNED.base().equals(sheet(mc).collectionBase()));
      s.capture("collection_without_wrap", SHEET, 0.3F);
      s.action(
         "no_wrap_region",
         SHEET,
         0.1F,
         (mc, a) -> {
            List<String> ids = sheet(mc).paintedRegions().stream().map(r -> r.id()).toList();
            HageQa.result(
               a,
               "collection_has_no_wrap",
               ids.stream().noneMatch(id -> id.contains("wrap")) && ids.contains("gear.cell." + OWNED.base()),
               ids.size() + " regions, wrap ids " + ids.stream().filter(id -> id.contains("wrap")).toList()
            );
         }
      );
      s.action("close_sheet", SHEET, 0.1F, (mc, a) -> mc.gui.setScreen(null));
      s.action("give_legacy_in_hand", GAME, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.setItemInHand(InteractionHand.MAIN_HAND, TrinketTrade.legacyItem(p.level().getServer(), HAND));
         return null;
      }));
      s.waitFor("legacy_in_hand", GAME, 0.0F, 6.0F, mc -> mc.player.getMainHandItem().is((Item)CloverItems.WRAPPED_TRINKET.get()));
      s.action("right_click_legacy", GAME, 0.2F, (mc, a) -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
      s.waitFor("reveal_shows_returned_piece", LootRevealScreen.class, 0.0F, 6.0F, mc -> true);
      s.capture("right_click_reveal", LootRevealScreen.class, 0.4F);
      s.action(
         "right_click_returned",
         ANY,
         0.1F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               HageQa.result(
                  a,
                  "right_click_returns_piece",
                  RoadTrinkets.of(p).piece(HAND.id()) != null && wrapped(p) == 0 && !TrinketTrade.ledger(p.level().getServer()).inFlight(HAND.id()),
                  "pieces " + RoadTrinkets.of(p).pieces()
               );
               return null;
            }
         )
      );
      s.action("close_reveal", ANY, 0.1F, (mc, a) -> mc.gui.setScreen(null));
      s.action("give_tampered_in_hand", GAME, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> {
         ItemStack item = TrinketTrade.legacyItem(p.level().getServer(), TAMPER);
         RoadTrinkets.Owned edited = new RoadTrinkets.Owned(TAMPER.id(), TAMPER.base(), "rare", false, TAMPER.source());
         CustomData.update(DataComponents.CUSTOM_DATA, item, tag -> tag.store("blockclover_trinket", RoadTrinkets.Owned.CODEC, edited));
         p.setItemInHand(InteractionHand.MAIN_HAND, item);
         return null;
      }));
      s.waitFor("tampered_in_hand", GAME, 0.0F, 6.0F, mc -> mc.player.getMainHandItem().is((Item)CloverItems.WRAPPED_TRINKET.get()));
      s.action("right_click_tampered", GAME, 0.2F, (mc, a) -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
      s.action(
         "tampered_and_unsealed_refused",
         GAME,
         1.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               ItemStack held = p.getMainHandItem();
               HageQa.result(
                  a,
                  "tampered_refused",
                  held.is((Item)CloverItems.WRAPPED_TRINKET.get()) && held.getCount() == 1 && RoadTrinkets.of(p).piece(TAMPER.id()) == null,
                  "held " + held + ", pieces " + RoadTrinkets.of(p).pieces().size()
               );
               ItemStack minted = new ItemStack((ItemLike)CloverItems.WRAPPED_TRINKET.get());
               CustomData.update(
                  DataComponents.CUSTOM_DATA,
                  minted,
                  tag -> tag.store(
                     "blockclover_trinket", RoadTrinkets.Owned.CODEC, new RoadTrinkets.Owned("qa-legacy-minted", "chapel_bell_ring", "rare", false, "qa")
                  )
               );
               boolean ok = TrinketTrade.unwrap(p, minted);
               HageQa.result(a, "unsealed_refused", !ok && minted.getCount() == 1 && RoadTrinkets.of(p).piece("qa-legacy-minted") == null, "accepted " + ok);
               return null;
            }
         )
      );
      s.action("stage_login_items", GAME, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> {
         MinecraftServer server = p.level().getServer();
         p.setItemInHand(InteractionHand.OFF_HAND, TrinketTrade.legacyItem(server, OFFHAND));
         p.setItemSlot(EquipmentSlot.HEAD, TrinketTrade.legacyItem(server, HEAD));
         p.getInventory().setItem(5, TrinketTrade.legacyItem(server, HOTBAR));
         ItemStack main = TrinketTrade.legacyItem(server, MAIN);
         p.getInventory().setItem(20, main);
         p.getInventory().setItem(21, main.copy());
         return wrapped(p);
      }));
      s.waitFor(
         "login_items_synced",
         GAME,
         0.0F,
         6.0F,
         mc -> mc.player.getOffhandItem().is((Item)CloverItems.WRAPPED_TRINKET.get())
            && mc.player.getItemBySlot(EquipmentSlot.HEAD).is((Item)CloverItems.WRAPPED_TRINKET.get())
      );
      s.action("relog_out", GAME, 0.3F, (mc, a) -> mc.disconnectFromWorld(Component.empty()));
      s.waitFor("relog_title", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      s.action(
         "relog_in", ANY, 1.0F, (mc, a) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      s.waitFor("relog_back_in", ANY, 0.5F, 120.0F, mc -> mc.player != null && mc.getSingleplayerServer() != null);
      s.waitFor("relog_in_game", GAME, 0.0F, 30.0F, mc -> mc.gui.screen() == null);
      s.capture("relog_returned_notice", GAME, 0.8F);
      s.action(
         "relog_returned",
         GAME,
         0.1F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               RoadTrinkets.Collection c = RoadTrinkets.of(p);
               TrinketTrade.Ledger ledger = TrinketTrade.ledger(p.level().getServer());
               boolean all = ON_LOGIN.stream().allMatch(o -> c.piece(o.id()) != null && !ledger.inFlight(o.id()));
               HageQa.result(
                  a,
                  "login_returns_every_slot",
                  all
                     && !p.getOffhandItem().is((Item)CloverItems.WRAPPED_TRINKET.get())
                     && !p.getItemBySlot(EquipmentSlot.HEAD).is((Item)CloverItems.WRAPPED_TRINKET.get())
                     && p.getInventory().getItem(5).isEmpty()
                     && p.getInventory().getItem(20).isEmpty(),
                  "pieces " + c.pieces().stream().map(RoadTrinkets.Owned::id).toList()
               );
               HageQa.result(
                  a,
                  "login_once_per_id_and_tampered_stays",
                  wrapped(p) == 2
                     && p.getInventory().getItem(21).is((Item)CloverItems.WRAPPED_TRINKET.get())
                     && p.getMainHandItem().is((Item)CloverItems.WRAPPED_TRINKET.get())
                     && c.piece(TAMPER.id()) == null
                     && c.pieces().size() == 2 + ON_LOGIN.size(),
                  "wrapped left " + wrapped(p)
               );
               return null;
            }
         )
      );
      s.action("restore", GAME, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> {
         clearWrapped(p);
         p.setData(CloverAttachments.ROAD_TRINKETS, this.original);
         if (this.mode != null) {
            p.setGameMode(this.mode);
         }

         CloverStats.apply(p);
         return null;
      }));
      s.done(GAME, 0.5F);
   }

   private static void clearWrapped(ServerPlayer p) {
      p.getInventory().clearOrCountMatchingItems(st -> st.is((Item)CloverItems.WRAPPED_TRINKET.get()), -1, p.inventoryMenu.getCraftSlots());
   }

   private static int wrapped(ServerPlayer p) {
      int n = 0;

      for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
         if (p.getInventory().getItem(i).is((Item)CloverItems.WRAPPED_TRINKET.get())) {
            n += p.getInventory().getItem(i).getCount();
         }
      }

      return n;
   }

   private static CloverStatSheetScreen sheet(Minecraft mc) {
      return (CloverStatSheetScreen)mc.gui.screen();
   }

   private static boolean has(Minecraft mc, String id) {
      return mc.gui.screen() instanceof CloverStatSheetScreen sheet && sheet.paintedRegions().stream().anyMatch(r -> r.id().equals(id));
   }

   private static void click(ClientAudit.Script s, String step, String id) {
      s.action(step, SHEET, 0.15F, (mc, a) -> {
         CloverStatSheetScreen screen = sheet(mc);
         StatSheetLayout.Region target = screen.paintedRegions().stream().filter(r -> r.id().equals(id)).findFirst().orElseThrow();
         int[] origin = screen.drawn();
         double scale = mc.getWindow().getGuiScale();
         double x = (origin[0] + (target.x() + target.w() / 2.0) * origin[2]) / scale;
         double y = (origin[1] + (target.y() + target.h() / 2.0) * origin[2]) / scale;
         screen.mouseMoved(x, y);
         screen.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)), false);
      });
   }
}
