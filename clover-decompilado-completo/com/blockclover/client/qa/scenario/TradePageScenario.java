package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.trade.ClientTrades;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.TradePage;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.loot.LootRules;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.qa.TradeQaPeer;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.trade.TradePayloads;
import com.blockclover.trade.TradeService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.lwjgl.glfw.GLFW;

public final class TradePageScenario implements ClientQaScenario {
   private static final Class<?> WORLD = ClientAudit.InGame.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final UUID P1_ID = UUID.fromString("00000000-0000-4000-8000-000000007a01");
   private static final UUID P2_ID = UUID.fromString("00000000-0000-4000-8000-000000007a02");
   private int[] window;
   private RoadTrinkets.Collection previousGear;
   private FarmBasket previousBasket;
   private PlayerStats previousStats;
   private GameType previousMode;
   private boolean previousInvulnerable;
   private TradeQaPeer partner1;
   private TradeQaPeer partner2;
   private double[] savedAcceptSpot;

   @Override
   public String description() {
      return "E-menu TRADE page painter parity + live TradeService partner pass (G1, L1, L2, O1, O2, Leave, full trade)";
   }

   @Override
   public long timeoutSeconds() {
      return 200L;
   }

   @Override
   public void cleanup(Minecraft mc) {
      if (mc.gui.screen() instanceof CloverStatSheetScreen sheet) {
         sheet.trade().setQaView(null);
      }

      this.closePeers(mc);
      if (this.window != null) {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.window[0], this.window[1]);
         mc.options.guiScale().set(this.window[2]);
      }
   }

   private void closePeers(Minecraft mc) {
      if (this.partner1 != null || this.partner2 != null) {
         try {
            HageQa.onServer(mc, p -> {
               if (this.partner1 != null) {
                  this.partner1.close();
                  this.partner1 = null;
               }

               if (this.partner2 != null) {
                  this.partner2.close();
                  this.partner2 = null;
               }

               return null;
            });
         } catch (Exception var3) {
            this.partner1 = null;
            this.partner2 = null;
         }
      }
   }

   private static boolean serverCheck(Minecraft mc, Predicate<ServerPlayer> pred) {
      try {
         return Boolean.TRUE.equals(HageQa.onServer(mc, pred::test));
      } catch (Exception var3) {
         throw new RuntimeException(var3);
      }
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action(
         "prepare_player_for_trade_ui",
         WORLD,
         0.4F,
         (mc, audit) -> {
            this.window = new int[]{mc.getWindow().getWidth(), mc.getWindow().getHeight(), (Integer)mc.options.guiScale().get()};
            HageQa.onServer(
               mc,
               p -> {
                  this.previousGear = RoadTrinkets.of(p);
                  this.previousBasket = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
                  this.previousStats = CloverStats.stats(p);
                  this.previousMode = p.gameMode();
                  this.previousInvulnerable = p.isInvulnerable();
                  p.setGameMode(GameType.SURVIVAL);
                  p.setInvulnerable(true);
                  p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
                  CloverStats.set(p, PlayerStats.UNROLLED.withRoll("human", "noble"));
                  p.setData(
                     CloverAttachments.ROAD_TRINKETS,
                     new RoadTrinkets.Collection(
                        Map.of(),
                        Map.of("ring", "qa-worn-ring"),
                        List.of(
                           new RoadTrinkets.Owned("qa-worn-ring", "chapel_bell_ring", "uncommon", false, "qa"),
                           new RoadTrinkets.Owned("qa-my-ember", "ember_band", "rare", false, "qa"),
                           new RoadTrinkets.Owned("qa-my-quartz", "quartz_ring", "epic", false, "qa")
                        ),
                        LootRules.Counters.ZERO,
                        Map.of(),
                        List.of()
                     )
                  );
                  p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, List.of("stewed_tatoes", "stewed_tatoes", "moguro_juice")));
                  CloverFarming.basketChanged(p);
                  return null;
               }
            );
         }
      );
      s.waitFor("player_synced", WORLD, 0.0F, 10.0F, mc -> RoadTrinkets.of(mc.player).piece("qa-my-ember") != null);
      resize(s, WORLD, "scale2", 1280, 720, 2);
      s.action("open_sheet", WORLD, 0.3F, (mc, audit) -> ClientAudit.Script.tapKey(mc, 69));
      s.waitFor("sheet_open", SHEET, 0.0F, 8.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
      s.action("switch_to_trade_tab", SHEET, 0.25F, (mc, audit) -> sheet(mc).setTab("trade"));
      s.waitFor("trade_tab_idle_painted", SHEET, 0.0F, 5.0F, mc -> "trade".equals(sheet(mc).tab()) && has(mc, "trade.search"));
      s.capture("trade_idle_empty_1280x720_gui2", SHEET, 0.25F);
      s.action("stage_idle_requests", SHEET, 0.25F, (mc, audit) -> sheet(mc).trade().setQaView(idleRequestsView()));
      s.waitFor(
         "expired_row_has_no_buttons",
         SHEET,
         0.0F,
         5.0F,
         mc -> has(mc, "trade.req.accept.p9") && !has(mc, "trade.req.accept.p3") && !has(mc, "trade.req.deny.p3") && has(mc, "trade.ask.withdraw")
      );
      s.capture("trade_idle_requests_1280x720_gui2", SHEET, 0.25F);
      s.action("stage_offer_downgrade", SHEET, 0.25F, (mc, audit) -> sheet(mc).trade().setQaView(downgradeView()));
      s.waitFor("downgrade_regions_painted", SHEET, 0.0F, 5.0F, mc -> has(mc, "trade.theirs.t.t13") && has(mc, "trade.lock"));
      s.action("hover_partner_trinket", SHEET, 0.25F, (mc, audit) -> hoverRegion(mc, "trade.theirs.t.t13"));
      s.waitFor("partner_compare_tooltip_painted", SHEET, 0.0F, 5.0F, mc -> sheet(mc).topInk() > 0);
      s.capture("trade_offer_downgrade_tip_1280x720_gui2", SHEET, 0.25F);
      s.action("stage_m1_roomshort", SHEET, 0.25F, (mc, audit) -> {
         hoverNone(mc);
         sheet(mc).trade().setQaView(roomShortAfterClearedView());
      });
      s.waitFor("lock_disabled_on_no_room", SHEET, 0.0F, 5.0F, mc -> !has(mc, "trade.lock") && has(mc, "trade.add"));
      s.capture("trade_m1_roomshort_1280x720_gui2", SHEET, 0.25F);
      s.action("stage_l2_food_out", SHEET, 0.25F, (mc, audit) -> sheet(mc).trade().setQaView(roomShortFoodOutView()));
      s.waitFor("l2_food_out_painted", SHEET, 0.0F, 5.0F, mc -> !has(mc, "trade.lock") && has(mc, "trade.add"));
      s.capture("trade_l2_food_out_1280x720_gui2", SHEET, 0.25F);
      s.action("stage_o1_confirm_relocked", SHEET, 0.25F, (mc, audit) -> sheet(mc).trade().setQaView(confirmRelockedView()));
      s.waitFor("accept_button_painted", SHEET, 0.0F, 5.0F, mc -> has(mc, "trade.accept") && has(mc, "trade.unlock"));
      s.capture("trade_confirm_relocked_1280x720_gui2", SHEET, 0.25F);
      s.action("stage_picker", SHEET, 0.25F, (mc, audit) -> sheet(mc).trade().setQaView(pickerView()));
      s.waitFor("picker_painted", SHEET, 0.0F, 5.0F, mc -> has(mc, "trade.pick.tab.trinkets") && has(mc, "trade.pick.t.m1"));
      s.capture("trade_picker_1280x720_gui2", SHEET, 0.25F);
      s.action("switch_to_status_during_trade", SHEET, 0.25F, (mc, audit) -> {
         sheet(mc).trade().setQaView(downgradeView());
         sheet(mc).setTab("status");
      });
      s.waitFor("on_status_tab_with_trade_open", SHEET, 0.0F, 5.0F, mc -> "status".equals(sheet(mc).tab()) && sheet(mc).trade().openTrade());
      s.capture("trade_other_tab_pip_1280x720_gui2", SHEET, 0.25F);
      s.key("esc_asks_leave", SHEET, 0.3F, 256);
      s.waitFor(
         "leave_prompt_opened_on_trade_tab",
         SHEET,
         0.0F,
         5.0F,
         mc -> "trade".equals(sheet(mc).tab())
            && sheet(mc).trade().leaveOpen()
            && "trade.leave.stay".equals(sheet(mc).trade().focusedRegion())
            && has(mc, "trade.leave.stay")
            && has(mc, "trade.leave.go")
      );
      s.capture("trade_leave_prompt_1280x720_gui2", SHEET, 0.25F);
      s.action("dismiss_leave_for_scale_check", SHEET, 0.25F, (mc, audit) -> {
         sheet(mc).trade().clearLeave();
         sheet(mc).trade().setQaView(downgradeView());
      });
      resize(s, SHEET, "scale3", 1920, 1080, 3);
      s.capture("trade_offer_downgrade_1920x1080_gui3", SHEET, 0.25F);
      s.action("stage_done_and_cancel", SHEET, 0.25F, (mc, audit) -> sheet(mc).trade().setQaView(doneView()));
      s.waitFor("done_painted", SHEET, 0.0F, 5.0F, mc -> has(mc, "trade.close"));
      s.capture("trade_done_1920x1080_gui3", SHEET, 0.25F);
      s.action("stage_cancelled", SHEET, 0.25F, (mc, audit) -> sheet(mc).trade().setQaView(cancelledView()));
      s.waitFor("cancelled_painted", SHEET, 0.0F, 5.0F, mc -> has(mc, "trade.close"));
      s.capture("trade_cancelled_1920x1080_gui3", SHEET, 0.25F);
      resize(s, SHEET, "live_scale2", 1280, 720, 2);
      s.action(
         "start_live_partners",
         SHEET,
         0.3F,
         (mc, audit) -> {
            sheet(mc).trade().setQaView(null);
            ClientTrades.dismiss();
            HageQa.onServer(
               mc,
               p -> {
                  this.partner1 = TradeQaPeer.spawn(p, P1_ID, "Noelle_QA", "royal", 3.0);
                  this.partner2 = TradeQaPeer.spawn(p, P2_ID, "Sekke_QA", "commoner", -3.0);
                  ServerPlayer p1 = this.partner1.player();
                  p1.setData(
                     CloverAttachments.ROAD_TRINKETS,
                     new RoadTrinkets.Collection(
                        Map.of(),
                        Map.of(),
                        List.of(
                           new RoadTrinkets.Owned("qa-p1-iron", "iron_hearth_ring", "rare", false, "qa"),
                           new RoadTrinkets.Owned("qa-p1-leg", "gale_waystone_ring", "legendary", false, "qa"),
                           new RoadTrinkets.Owned("qa-p1-com", "gale_waystone_ring", "common", false, "qa"),
                           new RoadTrinkets.Owned("qa-p1-clover", "commoners_lucky_clover", "rare", false, "qa")
                        ),
                        LootRules.Counters.ZERO,
                        Map.of(),
                        List.of()
                     )
                  );
                  p1.setData(
                     CloverAttachments.FARM_BASKET,
                     FarmBasket.packed(0, List.of("hearth_flatbread", "hearth_flatbread", "hearth_flatbread", "moguro_juice", "moguro_juice"))
                  );
                  TradeService.receive(p1, TradePayloads.ActionPayload.request(TradePayloads.Action.REQUEST, p.getUUID()));
                  return null;
               }
            );
         }
      );
      s.waitFor("live_g1_request_visible", SHEET, 0.0F, 10.0F, mc -> has(mc, "trade.req.deny." + P1_ID) && has(mc, "trade.req.accept." + P1_ID));
      s.action("live_g1_click_deny", SHEET, 0.6F, (mc, audit) -> clickRegion(mc, "trade.req.deny." + P1_ID));
      s.check("live_g1_denied_not_expired_immediate", SHEET, 0.2F, mc -> {
         TradePage.View v = liveView(mc);
         return v.mode() == TradePage.Mode.IDLE && v.incoming().isEmpty() && !has(mc, "trade.req.accept." + P1_ID);
      });
      s.check("live_g1_denied_not_expired_after_reply", SHEET, 0.8F, mc -> {
         TradePage.View v = liveView(mc);
         return v.mode() == TradePage.Mode.IDLE && v.incoming().isEmpty() && ClientTrades.requests().isEmpty();
      });
      s.capture("trade_live_idle_after_deny_1280x720_gui2", SHEET, 0.25F);
      s.action("live_o2_p2_requests", SHEET, 0.3F, (mc, audit) -> HageQa.onServer(mc, p -> {
         TradeService.receive(this.partner2.player(), TradePayloads.ActionPayload.request(TradePayloads.Action.REQUEST, p.getUUID()));
         return null;
      }));
      s.waitFor("live_o2_p2_visible", SHEET, 0.0F, 10.0F, mc -> has(mc, "trade.req.accept." + P2_ID));
      s.action("live_o2_record_spot_and_queue_p1", SHEET, 12.0F, (mc, audit) -> {
         this.savedAcceptSpot = regionCentre(mc, "trade.req.accept." + P2_ID);
         HageQa.onServer(mc, p -> {
            TradeService.receive(this.partner1.player(), TradePayloads.ActionPayload.request(TradePayloads.Action.REQUEST, p.getUUID()));
            return null;
         });
      });
      s.waitFor("live_o2_both_requests_visible", SHEET, 0.0F, 10.0F, mc -> has(mc, "trade.req.accept." + P1_ID) && has(mc, "trade.req.accept." + P2_ID));
      s.waitFor(
         "live_o2_p2_expired_dim_hold",
         SHEET,
         0.0F,
         35.0F,
         mc -> {
            TradePage.View v = liveView(mc);
            return v.incoming().size() == 2
               && v.incoming().get(0).id().equals(P2_ID.toString())
               && v.incoming().get(0).expired()
               && v.incoming().get(1).id().equals(P1_ID.toString())
               && !v.incoming().get(1).expired()
               && !has(mc, "trade.req.accept." + P2_ID)
               && has(mc, "trade.req.accept." + P1_ID);
         }
      );
      s.capture("trade_live_expired_hold_1280x720_gui2", SHEET, 0.1F);
      s.waitFor(
         "live_l1_list_closed_up",
         SHEET,
         0.0F,
         6.0F,
         mc -> {
            TradePage.View v = liveView(mc);
            return v.incoming().size() == 1 && v.incoming().get(0).id().equals(P1_ID.toString())
               ? sheet(mc)
                  .paintedRegions()
                  .stream()
                  .anyMatch(r -> r.id().equals("trade.req.accept." + P1_ID) && Math.abs(regionCentre(mc, r.id())[1] - this.savedAcceptSpot[1]) < 2.0)
               : false;
         }
      );
      s.action("live_l1_immediate_click_old_spot", SHEET, 0.05F, (mc, audit) -> clickAt(mc, this.savedAcceptSpot));
      s.check("live_l1_blocked_late_click", SHEET, 0.2F, mc -> ClientTrades.trade() == null && has(mc, "trade.req.accept." + P1_ID));
      s.action("live_l1_accept_p1_after_guard", SHEET, 0.6F, (mc, audit) -> clickAt(mc, this.savedAcceptSpot));
      s.waitFor("live_trade_opened_for_leave", SHEET, 0.0F, 10.0F, mc -> ClientTrades.trade() != null && has(mc, "trade.add") && has(mc, "trade.cancel"));
      s.action("live_leave_switch_to_status", SHEET, 0.25F, (mc, audit) -> sheet(mc).setTab("status"));
      s.waitFor(
         "live_leave_pip_open",
         SHEET,
         0.0F,
         5.0F,
         mc -> "status".equals(sheet(mc).tab()) && sheet(mc).trade().state(false, null, false).badge() == TradePage.Badge.OPEN
      );
      s.key("live_leave_press_esc", SHEET, 0.6F, 256);
      s.waitFor("live_leave_prompt_up", SHEET, 0.0F, 5.0F, mc -> "trade".equals(sheet(mc).tab()) && sheet(mc).trade().leaveOpen() && has(mc, "trade.leave.go"));
      s.action("live_leave_confirm_go", SHEET, 0.65F, (mc, audit) -> clickRegion(mc, "trade.leave.go"));
      s.waitFor(
         "live_leave_closed_and_cancelled",
         WORLD,
         0.0F,
         10.0F,
         mc -> mc.gui.screen() == null
            && ClientTrades.trade() == null
            && ClientTrades.outcome() != null
            && "cancel".equals(ClientTrades.outcome().kind())
            && "menu".equals(ClientTrades.outcome().reason())
      );
      s.check("live_leave_cancelled_on_server", WORLD, 0.2F, mc -> serverCheck(mc, p -> TradeService.view(this.partner1.player()).trade().isEmpty()));
      s.action("live_reopen_sheet", WORLD, 0.3F, (mc, audit) -> ClientAudit.Script.tapKey(mc, 69));
      s.waitFor("live_sheet_reopened", SHEET, 0.0F, 8.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
      s.action("live_select_trade_tab", SHEET, 0.25F, (mc, audit) -> sheet(mc).setTab("trade"));
      s.waitFor("live_cancelled_screen_shown", SHEET, 0.0F, 5.0F, mc -> has(mc, "trade.close"));
      s.action("live_dismiss_cancelled", SHEET, 0.6F, (mc, audit) -> clickRegion(mc, "trade.close"));
      s.waitFor("live_back_to_idle", SHEET, 0.0F, 5.0F, mc -> has(mc, "trade.search") && ClientTrades.outcome() == null);
      s.action("live_full_p1_requests", SHEET, 0.25F, (mc, audit) -> HageQa.onServer(mc, p -> {
         TradeService.receive(this.partner1.player(), TradePayloads.ActionPayload.request(TradePayloads.Action.REQUEST, p.getUUID()));
         return null;
      }));
      s.waitFor("live_full_request_shown", SHEET, 0.0F, 10.0F, mc -> has(mc, "trade.req.accept." + P1_ID));
      s.action("live_full_accept_request", SHEET, 0.65F, (mc, audit) -> clickRegion(mc, "trade.req.accept." + P1_ID));
      s.waitFor("live_full_trade_open", SHEET, 0.0F, 10.0F, mc -> ClientTrades.trade() != null && has(mc, "trade.add"));
      s.action("live_full_open_picker", SHEET, 0.6F, (mc, audit) -> clickRegion(mc, "trade.add"));
      s.waitFor("live_full_picker_trinkets", SHEET, 0.0F, 5.0F, mc -> has(mc, "trade.pick.t.qa-my-ember"));
      s.action("live_full_pick_ember", SHEET, 0.25F, (mc, audit) -> clickRegion(mc, "trade.pick.t.qa-my-ember"));
      s.waitFor(
         "live_full_ember_offered",
         SHEET,
         0.0F,
         5.0F,
         mc -> ClientTrades.trade() != null && ClientTrades.trade().mine().trinkets().stream().anyMatch(o -> o.id().equals("qa-my-ember"))
      );
      s.action("live_full_pick_food_tab", SHEET, 0.25F, (mc, audit) -> clickRegion(mc, "trade.pick.tab.food"));
      s.waitFor("live_full_picker_food", SHEET, 0.0F, 5.0F, mc -> has(mc, "trade.pick.f.plus.stewed_tatoes"));
      s.action("live_full_add_stewed_twice", SHEET, 0.25F, (mc, audit) -> {
         clickRegion(mc, "trade.pick.f.plus.stewed_tatoes");
         clickRegion(mc, "trade.pick.f.plus.stewed_tatoes");
      });
      s.waitFor(
         "live_full_stewed_offered",
         SHEET,
         0.0F,
         5.0F,
         mc -> ClientTrades.trade() != null && ClientTrades.trade().mine().food().stream().anyMatch(f -> f.item().equals("stewed_tatoes") && f.count() == 2)
      );
      s.action("live_full_close_picker", SHEET, 0.6F, (mc, audit) -> clickRegion(mc, "trade.add"));
      s.waitFor("live_full_picker_closed", SHEET, 0.0F, 5.0F, mc -> !has(mc, "trade.pick.tab.food"));
      s.action("live_full_p1_offers", SHEET, 0.2F, (mc, audit) -> HageQa.onServer(mc, p -> {
         ServerPlayer p1 = this.partner1.player();
         partnerAct(p1, TradePayloads.Action.ADD_TRINKET, "qa-p1-iron", 0L);
         partnerAct(p1, TradePayloads.Action.ADD_TRINKET, "qa-p1-leg", 0L);
         partnerAct(p1, TradePayloads.Action.ADD_TRINKET, "qa-p1-clover", 0L);
         partnerAct(p1, TradePayloads.Action.SET_FOOD, "hearth_flatbread", 3L);
         return null;
      }));
      s.waitFor(
         "live_full_cooldown_active",
         SHEET,
         0.0F,
         10.0F,
         mc -> ClientTrades.trade() != null
            && ClientTrades.trade().theirs().trinkets().size() == 3
            && ClientTrades.cooldownTicks() > 0
            && !has(mc, "trade.lock")
      );
      s.waitFor("live_full_cooldown_done", SHEET, 0.0F, 8.0F, mc -> ClientTrades.cooldownTicks() == 0 && has(mc, "trade.lock"));
      s.action("live_full_lock_first", SHEET, 0.6F, (mc, audit) -> clickRegion(mc, "trade.lock"));
      s.waitFor("live_full_locked_me", SHEET, 0.0F, 5.0F, mc -> ClientTrades.trade() != null && ClientTrades.trade().mine().locked());
      s.action("live_full_p1_downgrade", SHEET, 1.15F, (mc, audit) -> HageQa.onServer(mc, p -> {
         ServerPlayer p1 = this.partner1.player();
         partnerAct(p1, TradePayloads.Action.REMOVE_TRINKET, "qa-p1-leg", 0L);
         partnerAct(p1, TradePayloads.Action.ADD_TRINKET, "qa-p1-com", 0L);
         partnerAct(p1, TradePayloads.Action.REMOVE_TRINKET, "qa-p1-clover", 0L);
         partnerAct(p1, TradePayloads.Action.SET_FOOD, "hearth_flatbread", 1L);
         return null;
      }));
      s.waitFor("live_full_downgrade_marks_and_cooldown", SHEET, 0.0F, 10.0F, mc -> {
         TradePage.View v = liveView(mc);
         if (v.mode() == TradePage.Mode.TRADE && !v.mine().locked() && v.cooldown() > 0) {
            boolean hasDown = v.theirs().trinkets().stream().anyMatch(r -> r.mark() == TradePage.MarkKind.DOWN && "Legendary".equals(r.was()));
            boolean hasRemoved = v.theirs().trinkets().stream().anyMatch(r -> r.mark() == TradePage.MarkKind.REMOVED);
            boolean hasFoodDown = v.theirs().food().stream().anyMatch(f -> f.mark() == TradePage.MarkKind.DOWN && f.was() == 3);
            return hasDown && hasRemoved && hasFoodDown;
         } else {
            return false;
         }
      });
      s.waitFor("live_full_downgrade_cooldown_done", SHEET, 0.0F, 8.0F, mc -> ClientTrades.cooldownTicks() == 0 && has(mc, "trade.lock"));
      s.capture("trade_live_marked_offer_1280x720_gui2", SHEET, 0.25F);
      s.action("live_full_double_click_lock", SHEET, 0.6F, (mc, audit) -> {
         double[] spot = regionCentre(mc, "trade.lock");
         clickAt(mc, spot);
         clickAt(mc, spot);
      });
      s.check("live_full_double_click_stayed_locked", SHEET, 0.35F, mc -> ClientTrades.trade() != null && ClientTrades.trade().mine().locked());
      s.action("live_full_p1_locks", SHEET, 0.2F, (mc, audit) -> HageQa.onServer(mc, p -> {
         partnerAct(this.partner1.player(), TradePayloads.Action.LOCK, "", 0L);
         return null;
      }));
      s.waitFor(
         "live_full_confirm_asleep",
         SHEET,
         0.0F,
         10.0F,
         mc -> ClientTrades.trade() != null && ClientTrades.trade().confirm() && sheet(mc).trade().focusedRegion() == null && !has(mc, "trade.accept")
      );
      s.waitFor("live_full_confirm_armed", SHEET, 0.0F, 5.0F, mc -> has(mc, "trade.accept"));
      s.capture("trade_live_final_check_1280x720_gui2", SHEET, 0.2F);
      s.action("live_full_click_accept", SHEET, 0.6F, (mc, audit) -> clickRegion(mc, "trade.accept"));
      s.waitFor("live_full_accepted_me", SHEET, 0.0F, 5.0F, mc -> ClientTrades.trade() != null && ClientTrades.trade().mine().accepted());
      s.action("live_full_p1_accepts", SHEET, 0.2F, (mc, audit) -> HageQa.onServer(mc, p -> {
         partnerAct(this.partner1.player(), TradePayloads.Action.ACCEPT, "", 0L);
         return null;
      }));
      s.waitFor(
         "live_full_done_and_transferred",
         SHEET,
         0.0F,
         15.0F,
         mc -> ClientTrades.trade() == null
            && ClientTrades.outcome() != null
            && "done".equals(ClientTrades.outcome().kind())
            && has(mc, "trade.close")
            && RoadTrinkets.of(mc.player).piece("qa-p1-iron") != null
            && RoadTrinkets.of(mc.player).piece("qa-p1-com") != null
            && RoadTrinkets.of(mc.player).piece("qa-my-ember") == null
      );
      s.check(
         "live_full_server_partner_received_items",
         SHEET,
         0.1F,
         mc -> serverCheck(
            mc,
            p -> {
               ServerPlayer p1 = this.partner1.player();
               FarmBasket p1Basket = (FarmBasket)p1.getData(CloverAttachments.FARM_BASKET);
               return RoadTrinkets.of(p1).piece("qa-my-ember") != null
                  && RoadTrinkets.of(p1).piece("qa-p1-iron") == null
                  && RoadTrinkets.of(p1).piece("qa-p1-com") == null
                  && p1Basket.countOf("stewed_tatoes") == 2;
            }
         )
      );
      s.capture("trade_live_done_1280x720_gui2", SHEET, 0.25F);
      s.action("restore_player_and_close", SHEET, 0.25F, (mc, audit) -> {
         sheet(mc).trade().setQaView(null);
         ClientTrades.dismiss();
         mc.gui.setScreen(null);
         this.closePeers(mc);
         HageQa.onServer(mc, p -> {
            if (this.previousGear != null) {
               p.setData(CloverAttachments.ROAD_TRINKETS, this.previousGear);
            }

            if (this.previousBasket != null) {
               p.setData(CloverAttachments.FARM_BASKET, this.previousBasket);
               CloverFarming.basketChanged(p);
            }

            if (this.previousStats != null) {
               CloverStats.set(p, this.previousStats);
            }

            if (this.previousMode != null) {
               p.setGameMode(this.previousMode);
            }

            p.setInvulnerable(this.previousInvulnerable);
            return null;
         });
      });
   }

   private static void partnerAct(ServerPlayer partner, TradePayloads.Action action, String item, long amount) {
      TradePayloads.TradeView view = TradeService.view(partner).trade().orElseThrow();
      TradeService.receive(partner, TradePayloads.ActionPayload.trade(action, view, item, amount));
   }

   private static void resize(ClientAudit.Script s, Class<?> screen, String tag, int w, int h, int scale) {
      s.action("resize_" + tag, screen, 0.0F, (mc, audit) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h);
         mc.options.guiScale().set(scale);
      });
      s.waitFor("resized_" + tag, screen, 0.0F, 8.0F, mc -> mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h);
   }

   private static CloverStatSheetScreen sheet(Minecraft mc) {
      return (CloverStatSheetScreen)mc.gui.screen();
   }

   private static TradePage.View liveView(Minecraft mc) {
      return sheet(mc).trade().state(true, null, false).view();
   }

   private static boolean has(Minecraft mc, String id) {
      return sheet(mc).paintedRegions().stream().anyMatch(r -> r.id().equals(id));
   }

   private static double[] regionCentre(Minecraft mc, String id) {
      StatSheetLayout.Region r = sheet(mc).paintedRegions().stream().filter(x -> x.id().equals(id)).findFirst().orElseThrow();
      int[] o = sheet(mc).drawn();
      double scale = mc.getWindow().getGuiScale();
      double gx = (o[0] + (r.x() + r.w() / 2.0) * o[2]) / scale;
      double gy = (o[1] + (r.y() + r.h() / 2.0) * o[2]) / scale;
      return new double[]{gx, gy};
   }

   private static void hoverRegion(Minecraft mc, String id) {
      double[] pt = regionCentre(mc, id);
      sheet(mc).mouseMoved(pt[0], pt[1]);
   }

   private static void clickRegion(Minecraft mc, String id) {
      clickAt(mc, regionCentre(mc, id));
   }

   private static void clickAt(Minecraft mc, double[] pt) {
      CloverStatSheetScreen s = sheet(mc);
      s.mouseMoved(pt[0], pt[1]);
      MouseButtonEvent ev = new MouseButtonEvent(pt[0], pt[1], new MouseButtonInfo(0, 0));
      s.mouseClicked(ev, false);
      if (mc.gui.screen() == s) {
         s.mouseReleased(ev);
      }
   }

   private static void hoverNone(Minecraft mc) {
      sheet(mc).mouseMoved(0.0, 0.0);
   }

   private static TradePage.View idleRequestsView() {
      return new TradePage.View(
         10.0,
         null,
         null,
         TradePage.Mode.IDLE,
         false,
         false,
         "",
         false,
         List.of(
            new TradePage.PlayerRow("p1", "Noelle_Silva_001", "Royal", true, 6, false),
            new TradePage.PlayerRow("p2", "Sekke_Bronzazza", "Noble", false, 9, false),
            new TradePage.PlayerRow("p6", "Klaus_Lunettes", "Noble", false, 17, true)
         ),
         0,
         List.of(
            new TradePage.IncomingRow("p3", "Magna_Swing", "Peasant", false, 0, true), new TradePage.IncomingRow("p9", "Vanessa", "Witch", true, 18, false)
         ),
         0,
         new TradePage.Outgoing("p2", 22),
         false,
         30,
         24,
         96,
         TradePage.Phase.OFFER,
         "",
         null,
         null,
         null,
         0,
         null,
         null,
         null,
         null,
         0,
         false,
         null,
         false,
         false,
         false,
         null
      );
   }

   private static TradePage.SideView sampleMine(boolean locked, boolean accepted) {
      return new TradePage.SideView(
         List.of(
            new TradePage.TrinketRow("t:m1", "m1", "ember_band", "rare", "Ember Band", "Rare", 2, TradePage.MarkKind.NONE, null, false, null, false, null),
            new TradePage.TrinketRow("t:m3", "m3", "quartz_ring", "epic", "Quartz Ring", "Epic", 3, TradePage.MarkKind.NONE, null, false, null, false, null)
         ),
         List.of(
            new TradePage.FoodRow("f:stewed_tatoes", "stewed_tatoes", "Stewed tatoes", 2, 7, 6.0F, 0.0F, TradePage.MarkKind.NONE, 0, false, 3, 2),
            new TradePage.FoodRow("f:moguro_juice", "moguro_juice", "Moguro Leaf Juice", 1, 2, 1.5F, 3.0F, TradePage.MarkKind.NONE, 0, false, 2, 1)
         ),
         List.of(),
         0,
         0,
         null,
         locked,
         accepted
      );
   }

   private static TradePage.SideView sampleTheirs(boolean locked, boolean accepted) {
      return new TradePage.SideView(
         List.of(
            new TradePage.TrinketRow(
               "t:t1", "t1", "iron_hearth_ring", "rare", "Iron Hearth Ring", "Rare", 2, TradePage.MarkKind.NONE, null, false, null, false, null
            ),
            new TradePage.TrinketRow(
               "t:t12",
               "t12",
               "gale_waystone_ring",
               "legendary",
               "Gale-Carved Waystone Ring",
               "Legendary",
               4,
               TradePage.MarkKind.NONE,
               null,
               false,
               null,
               false,
               null
            )
         ),
         List.of(
            new TradePage.FoodRow("f:hearth_flatbread", "hearth_flatbread", "Hearth flatbread", 3, 6, 4.5F, 0.0F, TradePage.MarkKind.NONE, 0, false, 3, 3),
            new TradePage.FoodRow("f:moguro_juice", "moguro_juice", "Moguro Leaf Juice", 2, 2, 1.5F, 3.0F, TradePage.MarkKind.NONE, 0, false, 3, 2)
         ),
         List.of(),
         0,
         0,
         null,
         locked,
         accepted
      );
   }

   private static TradePage.View downgradeView() {
      TradePage.SideView theirs = new TradePage.SideView(
         List.of(
            new TradePage.TrinketRow(
               "t:t1", "t1", "iron_hearth_ring", "rare", "Iron Hearth Ring", "Rare", 2, TradePage.MarkKind.NONE, null, false, null, false, null
            ),
            new TradePage.TrinketRow(
               "t:t13",
               "t13",
               "gale_waystone_ring",
               "common",
               "Gale-Carved Waystone Ring",
               "Common",
               0,
               TradePage.MarkKind.DOWN,
               "Legendary",
               true,
               null,
               false,
               null
            ),
            new TradePage.TrinketRow(
               "t:t7", "t7", "bronze_rivet_ring", "common", "Bronze Rivet Ring", "Common", 0, TradePage.MarkKind.ADDED, null, true, null, false, null
            ),
            new TradePage.TrinketRow(
               "t:t5", "t5", "commoners_lucky_clover", "rare", "Kingdom Lucky Clover", "Rare", 2, TradePage.MarkKind.REMOVED, null, true, null, false, null
            )
         ),
         List.of(
            new TradePage.FoodRow("f:hearth_flatbread", "hearth_flatbread", "Hearth flatbread", 1, 6, 4.5F, 0.0F, TradePage.MarkKind.DOWN, 3, true, 3, 1),
            new TradePage.FoodRow("f:moguro_juice", "moguro_juice", "Moguro Leaf Juice", 2, 2, 1.5F, 3.0F, TradePage.MarkKind.NONE, 0, false, 3, 2)
         ),
         List.of(),
         1,
         0,
         null,
         false,
         false
      );
      return new TradePage.View(
         10.0,
         null,
         null,
         TradePage.Mode.TRADE,
         false,
         false,
         "",
         false,
         List.of(),
         0,
         List.of(),
         0,
         null,
         false,
         30,
         24,
         96,
         TradePage.Phase.OFFER,
         "Noelle_Silva_001",
         sampleMine(false, false),
         theirs,
         null,
         0,
         "them",
         null,
         null,
         null,
         0,
         false,
         null,
         false,
         false,
         false,
         null
      );
   }

   private static TradePage.View roomShortAfterClearedView() {
      TradePage.SideView theirs = new TradePage.SideView(
         List.of(
            new TradePage.TrinketRow(
               "t:t1", "t1", "iron_hearth_ring", "rare", "Iron Hearth Ring", "Rare", 2, TradePage.MarkKind.NONE, null, false, null, false, null
            )
         ),
         List.of(
            new TradePage.FoodRow("f:hearth_flatbread", "hearth_flatbread", "Hearth flatbread", 3, 6, 4.5F, 0.0F, TradePage.MarkKind.ADDED, 0, false, 3, 3),
            new TradePage.FoodRow("f:moguro_juice", "moguro_juice", "Moguro Leaf Juice", 2, 2, 1.5F, 3.0F, TradePage.MarkKind.ADDED, 0, false, 3, 2)
         ),
         List.of(),
         0,
         0,
         null,
         false,
         false
      );
      return new TradePage.View(
         10.0,
         null,
         null,
         TradePage.Mode.TRADE,
         false,
         false,
         "",
         false,
         List.of(),
         0,
         List.of(),
         0,
         null,
         false,
         30,
         24,
         96,
         TradePage.Phase.OFFER,
         "Noelle_Silva_001",
         sampleMine(false, false),
         theirs,
         null,
         0,
         "them",
         null,
         null,
         null,
         5,
         false,
         "changed",
         false,
         false,
         false,
         null
      );
   }

   private static TradePage.View roomShortFoodOutView() {
      TradePage.SideView theirs = new TradePage.SideView(
         List.of(
            new TradePage.TrinketRow(
               "t:t1", "t1", "iron_hearth_ring", "rare", "Iron Hearth Ring", "Rare", 2, TradePage.MarkKind.NONE, null, false, null, false, null
            )
         ),
         List.of(
            new TradePage.FoodRow("f:hearth_flatbread", "hearth_flatbread", "Hearth flatbread", 3, 6, 4.5F, 0.0F, TradePage.MarkKind.NONE, 0, false, 3, 3),
            new TradePage.FoodRow("f:moguro_juice", "moguro_juice", "Moguro Leaf Juice", 3, 2, 1.5F, 3.0F, TradePage.MarkKind.NONE, 0, false, 3, 3),
            new TradePage.FoodRow("f:stewed_tatoes", "stewed_tatoes", "Stewed tatoes", 3, 7, 6.0F, 0.0F, TradePage.MarkKind.NONE, 0, false, 3, 3),
            new TradePage.FoodRow("f:boiled_tatoes", "boiled_tatoes", "Boiled tatoes", 3, 4, 3.0F, 0.0F, TradePage.MarkKind.NONE, 0, false, 3, 3),
            new TradePage.FoodRow("f:tato_tempura", "tato_tempura", "Tato tempura", 3, 5, 4.0F, 0.0F, TradePage.MarkKind.NONE, 0, false, 3, 3),
            new TradePage.FoodRow("f:carrot", "carrot", "Garden carrot", 3, 3, 2.0F, 0.0F, TradePage.MarkKind.ADDED, 0, true, 3, 3)
         ),
         List.of(new TradePage.FoodRow("f:wheat", "wheat", "Wheat sheaf", 0, 1, 1.0F, 0.0F, TradePage.MarkKind.REMOVED, 3, true, 0, 0)),
         0,
         1,
         null,
         false,
         false
      );
      return new TradePage.View(
         10.0,
         null,
         null,
         TradePage.Mode.TRADE,
         false,
         false,
         "",
         false,
         List.of(),
         0,
         List.of(),
         0,
         null,
         false,
         30,
         24,
         96,
         TradePage.Phase.OFFER,
         "Noelle_Silva_001",
         sampleMine(false, false),
         theirs,
         null,
         0,
         "them",
         null,
         null,
         null,
         5,
         false,
         null,
         false,
         false,
         false,
         null
      );
   }

   private static TradePage.View confirmRelockedView() {
      TradePage.SideView theirs = new TradePage.SideView(
         List.of(
            new TradePage.TrinketRow(
               "t:t1", "t1", "iron_hearth_ring", "rare", "Iron Hearth Ring", "Rare", 2, TradePage.MarkKind.NONE, null, false, null, false, null
            )
         ),
         List.of(new TradePage.FoodRow("f:hearth_flatbread", "hearth_flatbread", "Hearth flatbread", 3, 6, 4.5F, 0.0F, TradePage.MarkKind.NONE, 0, false, 3, 3)),
         List.of(),
         0,
         0,
         null,
         true,
         false
      );
      return new TradePage.View(
         10.0,
         null,
         null,
         TradePage.Mode.TRADE,
         false,
         false,
         "",
         false,
         List.of(),
         0,
         List.of(),
         0,
         null,
         false,
         30,
         24,
         96,
         TradePage.Phase.CONFIRM,
         "Noelle_Silva_001",
         sampleMine(true, false),
         theirs,
         null,
         0,
         null,
         null,
         null,
         null,
         0,
         true,
         "unlocked",
         false,
         false,
         false,
         null
      );
   }

   private static TradePage.View pickerView() {
      List<TradePage.TrinketRow> pick = List.of(
         new TradePage.TrinketRow("t:m1", "m1", "ember_band", "rare", "Ember Band", "Rare", 2, TradePage.MarkKind.NONE, null, false, null, true, null),
         new TradePage.TrinketRow(
            "t:m2", "m2", "gale_feather_charm", "legendary", "Gale Feather Charm", "Legendary", 4, TradePage.MarkKind.NONE, null, false, null, false, null
         ),
         new TradePage.TrinketRow(
            "t:m16", "m16", "copper_cuff", "uncommon", "Copper Cuff", "Uncommon", 1, TradePage.MarkKind.NONE, null, false, null, false, "worn"
         ),
         new TradePage.TrinketRow(
            "t:m18", "m18", "broken_chain_ring", "uncommon", "Broken Chain Ring", "Uncommon", 1, TradePage.MarkKind.NONE, null, false, null, false, "bound"
         )
      );
      return new TradePage.View(
         10.0,
         null,
         null,
         TradePage.Mode.TRADE,
         false,
         false,
         "",
         false,
         List.of(),
         0,
         List.of(),
         0,
         null,
         false,
         30,
         24,
         96,
         TradePage.Phase.OFFER,
         "Noelle_Silva_001",
         sampleMine(false, false),
         sampleTheirs(false, false),
         new TradePage.PickerView("trinkets", 0, pick, List.of()),
         0,
         null,
         null,
         null,
         null,
         0,
         false,
         null,
         false,
         false,
         false,
         null
      );
   }

   private static TradePage.View doneView() {
      return new TradePage.View(
         10.0,
         null,
         null,
         TradePage.Mode.DONE,
         false,
         false,
         "",
         false,
         List.of(),
         0,
         List.of(),
         0,
         null,
         false,
         30,
         24,
         96,
         TradePage.Phase.DONE,
         "Noelle_Silva_001",
         sampleMine(true, true),
         sampleTheirs(true, true),
         null,
         0,
         null,
         null,
         null,
         null,
         0,
         false,
         null,
         false,
         false,
         false,
         null
      );
   }

   private static TradePage.View cancelledView() {
      return new TradePage.View(
         10.0,
         null,
         null,
         TradePage.Mode.CANCELLED,
         false,
         false,
         "",
         false,
         List.of(),
         0,
         List.of(),
         0,
         null,
         false,
         30,
         24,
         96,
         TradePage.Phase.OFFER,
         "Noelle_Silva_001",
         null,
         null,
         null,
         0,
         null,
         null,
         null,
         null,
         0,
         false,
         null,
         false,
         false,
         false,
         new TradePage.CancelInfo("them_left", List.of("Noelle_Silva_001"))
      );
   }
}
