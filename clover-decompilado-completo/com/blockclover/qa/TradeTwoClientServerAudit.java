package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.loot.LootRules;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.trade.TradeService;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class TradeTwoClientServerAudit {
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "coord"));
   private static final Path RESTART = DIR.resolve("restart.json");
   private static final List<String> ROLES = List.of("A", "B");
   private static final int PAD_Y = 150;
   private static final RoadTrinkets.Owned A_EMBER = new RoadTrinkets.Owned("qa2-a-ember", "ember_band", "rare", false, "qa");
   private static final RoadTrinkets.Owned A_QUARTZ = new RoadTrinkets.Owned("qa2-a-quartz", "quartz_ring", "epic", false, "qa");
   private static final RoadTrinkets.Owned A_WORN = new RoadTrinkets.Owned("qa2-a-worn", "chapel_bell_ring", "uncommon", false, "qa");
   private static final RoadTrinkets.Owned B_IRON = new RoadTrinkets.Owned("qa2-b-iron", "iron_hearth_ring", "rare", false, "qa");
   private static final RoadTrinkets.Owned B_LEG = new RoadTrinkets.Owned("qa2-b-leg", "gale_waystone_ring", "legendary", false, "qa");
   private static final RoadTrinkets.Owned B_COM = new RoadTrinkets.Owned("qa2-b-com", "gale_waystone_ring", "common", false, "qa");
   private static final RoadTrinkets.Owned B_CLOVER = new RoadTrinkets.Owned("qa2-b-clover", "commoners_lucky_clover", "rare", false, "qa");
   private static final List<TradeTwoClientServerAudit.Step> STEPS = new ArrayList<>();
   private static final Map<String, Object> checks = new LinkedHashMap<>();
   private static final Map<String, UUID> ids = new HashMap<>();
   private static Map<String, Integer> baselineTotal = new TreeMap<>();
   private static MinecraftServer server;
   private static int at = -1;
   private static int since;
   private static boolean finished;
   private static String disconnectAfterOutcome = "";

   private TradeTwoClientServerAudit() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         server = e.getServer();
         buildPad();
         boolean second = Files.exists(RESTART);
         if (second) {
            Map<?, ?> saved = readJson(RESTART);
            ((Map)saved.get("ids")).forEach((k, v) -> ids.put(k, UUID.fromString((String)v)));
            ((Map)saved.get("checks")).forEach((k, v) -> checks.put(k, v));
            baselineTotal = new TreeMap<>();
            ((Map)saved.get("baseline")).forEach((k, v) -> baselineTotal.put(k, ((Number)v).intValue()));
         }

         writeText(DIR.resolve(second ? "ready2" : "ready"), "ok");
         script(second);
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerLoggedInEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            String var4 = p.getPlainTextName();
            if ("TradeQaA".equals(var4) || "TradeQaB".equals(var4)) {
               boolean isA = "TradeQaA".equals(var4);
               if (!CloverStats.rollDone(p)) {
                  CloverStats.set(p, PlayerStats.UNROLLED.withRoll("human", isA ? "noble" : "royal"));
               }

               p.setData(CloverAttachments.HAGE_PLACED, true);
               p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
               p.setGameMode(GameType.SURVIVAL);
               p.setInvulnerable(true);
               p.teleportTo(server.overworld(), isA ? 0.5 : 3.5, 151.0, 0.5, Set.of(), 0.0F, 0.0F, true);
               server.overworld().getChunkSource().chunkMap.move(p);
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         if (!finished && !STEPS.isEmpty()) {
            try {
               tick();
            } catch (RuntimeException var2) {
               BlockClover.LOGGER.error("Trading two-client QA failed", var2);
               checks.put("exception", "FAIL " + var2);
               finish();
            }
         }
      });
   }

   private static void buildPad() {
      ServerLevel level = server.overworld();

      for (int x = -4; x <= 48; x++) {
         for (int z = -3; z <= 3; z++) {
            level.setBlockAndUpdate(new BlockPos(x, 150, z), Blocks.STONE.defaultBlockState());
         }
      }
   }

   private static void tick() {
      if (at < 0) {
         at = 0;
         begin();
      }

      TradeTwoClientServerAudit.Step s = STEPS.get(at);
      since++;
      boolean ok = since >= s.min && s.ok.getAsBoolean();
      if (ok || since >= s.max) {
         String detail = ok ? "pass" : "FAIL A=" + view("A") + " B=" + view("B");
         checks.put(s.name, detail);
         BlockClover.LOGGER.info("Trading QA {}: {} after {} ticks", new Object[]{s.name, ok ? "pass" : detail, since});
         if (++at == STEPS.size()) {
            finish();
         } else if (!finished) {
            begin();
         }
      }
   }

   private static void begin() {
      since = 0;
      STEPS.get(at).act.run();
   }

   private static void script(boolean second) {
      STEPS.clear();
      step("two_clients_join" + (second ? "_after_restart" : ""), 40, 4000, () -> ROLES.forEach(r -> cmd(r, "connect")), () -> {
         for (String r : ROLES) {
            ServerPlayer p = player(r);
            if (p == null || !bool(view(r), "connected")) {
               return false;
            }

            ids.put(r, p.getUUID());
            p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
         }

         return true;
      });
      if (!second) {
         buildBoot1();
      } else {
         buildBoot2();
      }
   }

   private static void buildBoot1() {
      step(
         "seed_holdings_and_open_trade",
         10,
         400,
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            a.setData(
               CloverAttachments.ROAD_TRINKETS,
               new RoadTrinkets.Collection(
                  Map.of(), Map.of("ring", A_WORN.id()), List.of(A_EMBER, A_QUARTZ, A_WORN), LootRules.Counters.ZERO, Map.of(), List.of()
               )
            );
            a.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, List.of("stewed_tatoes", "stewed_tatoes", "moguro_juice")));
            CloverFarming.basketChanged(a);
            b.setData(
               CloverAttachments.ROAD_TRINKETS,
               new RoadTrinkets.Collection(Map.of(), Map.of(), List.of(B_IRON, B_LEG, B_COM, B_CLOVER), LootRules.Counters.ZERO, Map.of(), List.of())
            );
            b.setData(
               CloverAttachments.FARM_BASKET,
               FarmBasket.packed(0, List.of("hearth_flatbread", "hearth_flatbread", "hearth_flatbread", "moguro_juice", "moguro_juice"))
            );
            CloverFarming.basketChanged(b);
            baselineTotal = totalAll();
            cmd("A", "open_trade");
            cmd("B", "open_trade");
         },
         () -> "trade".equals(str(view("A"), "screen"))
            && "trade".equals(str(view("B"), "screen"))
            && hasRegion("A", "trade.ask." + ids.get("B"))
            && hasRegion("B", "trade.search")
            && list(view("A"), "trinkets").contains(A_EMBER.id())
            && list(view("B"), "trinkets").contains(B_IRON.id())
      );
      step("a_requests_b", 5, 200, () -> cmd("A", "click trade.ask." + ids.get("B")), () -> hasRegion("B", "trade.req.accept." + ids.get("A")));
      captureStep("B", "clientB_01_request_in");
      settle("a_requests_b_settle");
      step(
         "b_accepts_request",
         5,
         200,
         () -> cmd("B", "click trade.req.accept." + ids.get("A")),
         () -> "TRADE".equals(str(view("A"), "mode")) && "TRADE".equals(str(view("B"), "mode")) && hasRegion("A", "trade.add") && hasRegion("B", "trade.add")
      );
      settle("b_accepts_request_settle");
      step("both_open_picker", 15, 200, () -> {
         cmd("A", "click trade.add");
         cmd("B", "click trade.add");
      }, () -> hasRegion("A", "trade.pick.t." + A_EMBER.id()) && hasRegion("B", "trade.pick.t." + B_IRON.id()));
      step(
         "a_adds_ember",
         5,
         200,
         () -> cmd("A", "click trade.pick.t." + A_EMBER.id()),
         () -> offeredCount("A") == 1 && hasRegion("B", "trade.theirs.t." + A_EMBER.id())
      );
      step(
         "b_adds_iron",
         5,
         200,
         () -> cmd("B", "click trade.pick.t." + B_IRON.id()),
         () -> offeredCount("B") == 1 && hasRegion("A", "trade.theirs.t." + B_IRON.id())
      );
      step(
         "b_adds_legendary",
         5,
         200,
         () -> cmd("B", "click trade.pick.t." + B_LEG.id()),
         () -> offeredCount("B") == 2 && hasRegion("A", "trade.theirs.t." + B_LEG.id())
      );
      step(
         "b_adds_clover",
         5,
         200,
         () -> cmd("B", "click trade.pick.t." + B_CLOVER.id()),
         () -> offeredCount("B") == 3 && hasRegion("A", "trade.theirs.t." + B_CLOVER.id())
      );
      step("both_switch_to_food_picker", 5, 200, () -> {
         cmd("A", "click trade.pick.tab.food");
         cmd("B", "click trade.pick.tab.food");
      }, () -> hasRegion("A", "trade.pick.f.plus.stewed_tatoes") && hasRegion("B", "trade.pick.f.plus.hearth_flatbread"));
      step(
         "a_adds_food",
         5,
         200,
         () -> cmd("A", "click_times trade.pick.f.plus.stewed_tatoes 2"),
         () -> offeredFood("A", "stewed_tatoes") == 2 && hasRegion("B", "trade.theirs.f.stewed_tatoes")
      );
      step(
         "b_adds_food",
         5,
         200,
         () -> cmd("B", "click_times trade.pick.f.plus.hearth_flatbread 3"),
         () -> offeredFood("B", "hearth_flatbread") == 3 && hasRegion("A", "trade.theirs.f.hearth_flatbread")
      );
      step("both_close_picker", 15, 200, () -> {
         cmd("A", "click trade.add");
         cmd("B", "click trade.add");
      }, () -> !hasRegion("A", "trade.pick.tab.food") && !hasRegion("B", "trade.pick.tab.food"));
      step("wait_cooldown_before_a_lock", 5, 200, () -> {}, () -> num(view("A"), "cooldown") == 0 && hasRegion("A", "trade.lock"));
      settle("before_a_lock_settle");
      step("a_locks_first", 5, 200, () -> cmd("A", "click trade.lock"), () -> bool(view("A"), "mineLocked") && bool(view("B"), "theirsLocked"));
      step("a_lock_seen_1s", 24, 30, () -> {}, () -> bool(view("A"), "mineLocked"));
      step("b_removes_clover", 14, 200, () -> cmd("B", "click trade.mine.t." + B_CLOVER.id()), () -> offeredCount("B") == 2 && !bool(view("A"), "mineLocked"));
      step("b_removes_legendary", 14, 200, () -> cmd("B", "click trade.mine.t." + B_LEG.id()), () -> offeredCount("B") == 1);
      step("b_opens_picker_for_common", 15, 200, () -> cmd("B", "click trade.add"), () -> hasRegion("B", "trade.pick.t." + B_COM.id()));
      step("b_adds_common_twin", 5, 200, () -> cmd("B", "click trade.pick.t." + B_COM.id()), () -> offeredCount("B") == 2);
      step("b_switches_food_to_shrink", 5, 200, () -> cmd("B", "click trade.pick.tab.food"), () -> hasRegion("B", "trade.pick.f.minus.hearth_flatbread"));
      step("b_shrinks_food_to_1", 5, 200, () -> cmd("B", "click_times trade.pick.f.minus.hearth_flatbread 2"), () -> offeredFood("B", "hearth_flatbread") == 1);
      step(
         "a_sees_downgrade_marks_and_lock_blocked",
         3,
         120,
         () -> {},
         () -> {
            Map<?, ?> va = view("A");
            return !bool(va, "mineLocked")
               && num(va, "cooldown") > 0
               && !hasRegion("A", "trade.lock")
               && list(va, "marksDown").contains(B_COM.id() + ":Legendary")
               && list(va, "marksRemoved").contains(B_CLOVER.id())
               && list(va, "foodDown").contains("hearth_flatbread:3")
               && bool(va, "mustCheck");
         }
      );
      step("b_closes_picker_after_downgrade", 15, 200, () -> cmd("B", "click trade.add"), () -> !hasRegion("B", "trade.pick.tab.food"));
      step(
         "wait_cooldown_after_downgrade",
         5,
         200,
         () -> {},
         () -> num(view("A"), "cooldown") == 0
            && hasRegion("A", "trade.lock")
            && num(view("B"), "cooldown") == 0
            && hasRegion("B", "trade.lock")
            && bool(view("A"), "mustCheck")
      );
      captureStep("A", "clientA_01_marked_offer");
      captureStep("B", "clientB_02_offer_after_downgrade");
      settle("after_downgrade_lock_settle");
      step("a_locks_for_final_check", 5, 200, () -> cmd("A", "click trade.lock"), () -> bool(view("A"), "mineLocked") && bool(view("B"), "theirsLocked"));
      step(
         "b_locks_for_final_check",
         5,
         200,
         () -> cmd("B", "click trade.lock"),
         () -> "CONFIRM".equals(str(view("A"), "phase"))
            && "CONFIRM".equals(str(view("B"), "phase"))
            && bool(view("A"), "armed")
            && bool(view("B"), "armed")
            && hasRegion("A", "trade.accept")
            && hasRegion("B", "trade.accept")
      );
      captureStep("A", "clientA_02_final_check");
      captureStep("B", "clientB_03_final_check");
      step("a_accepts_trade1", 15, 200, () -> cmd("A", "click trade.accept"), () -> bool(view("A"), "mineAccepted") && bool(view("B"), "theirsAccepted"));
      step(
         "b_accepts_trade1_and_commits",
         5,
         300,
         () -> cmd("B", "click trade.accept"),
         () -> "DONE".equals(str(view("A"), "mode"))
            && "DONE".equals(str(view("B"), "mode"))
            && hasRegion("A", "trade.close")
            && hasRegion("B", "trade.close")
            && !TradeService.hasPendingCommits()
            && journal().equals("[]")
            && holdsSwapped1()
            && totalAll().equals(baselineTotal)
      );
      captureStep("A", "clientA_03_done");
      captureStep("B", "clientB_04_done");
      step("stop_server_for_restart", 10, 60, () -> {
         Map<String, Object> saved = new LinkedHashMap<>();
         Map<String, String> idStr = new LinkedHashMap<>();
         ids.forEach((k, v) -> idStr.put(k, v.toString()));
         saved.put("ids", idStr);
         saved.put("baseline", baselineTotal);
         saved.put("checks", checks);
         writeText(RESTART, new GsonBuilder().setPrettyPrinting().create().toJson(saved));
         boolean boot1Ok = checks.values().stream().noneMatch(v -> String.valueOf(v).startsWith("FAIL"));
         writeReport(boot1Ok ? "passed" : "failed");
         finished = true;
         server.halt(false);
      }, () -> true);
   }

   private static void buildBoot2() {
      step(
         "restart_preserves_swapped_holdings",
         15,
         200,
         () -> {
            cmd("A", "open_trade");
            cmd("B", "open_trade");
         },
         () -> holdsSwapped1()
            && totalAll().equals(baselineTotal)
            && journal().equals("[]")
            && "trade".equals(str(view("A"), "screen"))
            && "trade".equals(str(view("B"), "screen"))
            && hasRegion("A", "trade.ask." + ids.get("B"))
            && list(view("A"), "trinkets").contains(B_IRON.id())
            && list(view("A"), "trinkets").contains(B_COM.id())
            && !list(view("A"), "trinkets").contains(A_EMBER.id())
            && list(view("B"), "trinkets").contains(A_EMBER.id())
      );
      openConfirmTrade("pre_dc", B_IRON.id(), "hearth_flatbread", A_EMBER.id(), "stewed_tatoes");
      step("pre_dc_a_accepts", 15, 200, () -> cmd("A", "click trade.accept"), () -> bool(view("A"), "mineAccepted") && bool(view("B"), "theirsAccepted"));
      step(
         "pre_dc_b_disconnects_before_accept",
         5,
         200,
         () -> cmd("B", "disconnect"),
         () -> player("B") == null
            && "CANCELLED".equals(str(view("A"), "mode"))
            && "disconnect".equals(str(view("A"), "outcomeReason"))
            && hasRegion("A", "trade.close")
      );
      settle("pre_dc_close_settle");
      step("pre_dc_b_reconnects_and_conserved", 15, 2000, () -> {
         cmd("A", "click trade.close");
         cmd("B", "connect");
      }, () -> player("B") != null && bool(view("B"), "connected") && holdsSwapped1() && totalAll().equals(baselineTotal) && journal().equals("[]"));
      step(
         "pre_dc_reopen_b",
         10,
         200,
         () -> cmd("B", "open_trade"),
         () -> "trade".equals(str(view("B"), "screen")) && hasRegion("A", "trade.ask." + ids.get("B"))
      );
      openConfirmTrade("post_dc", B_IRON.id(), "hearth_flatbread", A_EMBER.id(), "stewed_tatoes");
      step(
         "post_dc_a_accepts",
         15,
         200,
         () -> cmd("A", "click trade.accept"),
         () -> bool(view("A"), "mineAccepted") && bool(view("B"), "theirsAccepted") && hasRegion("B", "trade.accept")
      );
      step(
         "post_dc_b_accepts_and_disconnects",
         5,
         300,
         () -> cmd("B", "accept_and_disconnect"),
         () -> player("B") == null
            && !TradeService.hasPendingCommits()
            && ("DONE".equals(str(view("A"), "mode")) || "CANCELLED".equals(str(view("A"), "mode")))
      );
      step("post_dc_b_reconnects_and_atomic_conserved", 15, 2000, () -> cmd("B", "connect"), () -> {
         if (player("B") == null || !bool(view("B"), "connected")) {
            return false;
         } else if (!TradeService.hasPendingCommits() && journal().equals("[]")) {
            boolean conserved = totalAll().equals(baselineTotal);
            boolean committedBoth = holdsBackToOriginal();
            boolean abortedBoth = holdsSwapped1();
            if (conserved && (committedBoth || abortedBoth)) {
               disconnectAfterOutcome = committedBoth ? "committed_atomically" : "aborted_atomically";
               checks.put("disconnect_after_accept_outcome", disconnectAfterOutcome);
               return true;
            } else {
               return false;
            }
         } else {
            return false;
         }
      });
      step(
         "post_dc_wait_cooldown_and_reset_ui",
         15,
         500,
         () -> {
            cmd("A", "click trade.close");
            cmd("B", "open_trade");
         },
         () -> "trade".equals(str(view("A"), "screen"))
            && "trade".equals(str(view("B"), "screen"))
            && "IDLE".equals(str(view("A"), "mode"))
            && "IDLE".equals(str(view("B"), "mode"))
            && TradeService.requestRefusal(player("A"), ids.get("B")) == null
            && hasRegion("A", "trade.ask." + ids.get("B"))
      );
      step("leave_a_requests_b", 5, 200, () -> cmd("A", "click trade.ask." + ids.get("B")), () -> hasRegion("B", "trade.req.accept." + ids.get("A")));
      settle("leave_req_settle");
      step(
         "leave_b_accepts",
         5,
         200,
         () -> cmd("B", "click trade.req.accept." + ids.get("A")),
         () -> "TRADE".equals(str(view("A"), "mode")) && "TRADE".equals(str(view("B"), "mode")) && hasRegion("A", "trade.add")
      );
      settle("leave_open_settle");
      step("leave_a_adds_quartz", 15, 200, () -> cmd("A", "click trade.add"), () -> hasRegion("A", "trade.pick.t." + A_QUARTZ.id()));
      step("leave_a_offers_quartz", 5, 200, () -> cmd("A", "click trade.pick.t." + A_QUARTZ.id()), () -> offeredCount("A") == 1);
      step("leave_a_closes_picker", 15, 200, () -> cmd("A", "click trade.add"), () -> !hasRegion("A", "trade.pick.tab.trinkets"));
      step("leave_a_presses_esc", 15, 200, () -> cmd("A", "key_esc"), () -> bool(view("A"), "leaveOpen") && hasRegion("A", "trade.leave.go"));
      step(
         "leave_a_clicks_leave",
         15,
         200,
         () -> cmd("A", "click trade.leave.go"),
         () -> "none".equals(str(view("A"), "screen"))
            && "CANCELLED".equals(str(view("A"), "mode"))
            && "CANCELLED".equals(str(view("B"), "mode"))
            && "menu".equals(str(view("B"), "outcomeReason"))
            && hasRegion("B", "trade.close")
            && RoadTrinkets.of(player("A")).piece(A_QUARTZ.id()) != null
            && totalAll().equals(baselineTotal)
      );
      captureStep("B", "clientB_05_partner_left_cancel");
      step("leave_reset_ui", 5, 200, () -> {
         cmd("B", "click trade.close");
         cmd("A", "open_trade");
      }, () -> "trade".equals(str(view("A"), "screen")) && hasRegion("A", "trade.close") && "IDLE".equals(str(view("B"), "mode")));
      settle("leave_a_close_settle");
      step(
         "leave_a_dismiss_cancelled",
         5,
         200,
         () -> cmd("A", "click trade.close"),
         () -> "IDLE".equals(str(view("A"), "mode")) && hasRegion("A", "trade.ask." + ids.get("B"))
      );
      step("range_a_requests_b", 5, 200, () -> cmd("A", "click trade.ask." + ids.get("B")), () -> hasRegion("B", "trade.req.accept." + ids.get("A")));
      settle("range_req_settle");
      step(
         "range_b_accepts",
         5,
         200,
         () -> cmd("B", "click trade.req.accept." + ids.get("A")),
         () -> "TRADE".equals(str(view("A"), "mode")) && "TRADE".equals(str(view("B"), "mode")) && hasRegion("B", "trade.add")
      );
      settle("range_open_settle");
      step("range_b_opens_picker", 15, 200, () -> cmd("B", "click trade.add"), () -> hasRegion("B", "trade.pick.t." + B_CLOVER.id()));
      step("range_b_offers_clover", 5, 200, () -> cmd("B", "click trade.pick.t." + B_CLOVER.id()), () -> offeredCount("B") == 1);
      step(
         "range_b_walks_out_of_range",
         10,
         200,
         () -> {
            ServerPlayer b = player("B");
            b.teleportTo(server.overworld(), 44.5, 151.0, 0.5, Set.of(), 0.0F, 0.0F, true);
            server.overworld().getChunkSource().chunkMap.move(b);
         },
         () -> "CANCELLED".equals(str(view("A"), "mode"))
            && "range".equals(str(view("A"), "outcomeReason"))
            && "CANCELLED".equals(str(view("B"), "mode"))
            && "range".equals(str(view("B"), "outcomeReason"))
            && RoadTrinkets.of(player("B")).piece(B_CLOVER.id()) != null
            && totalAll().equals(baselineTotal)
            && journal().equals("[]")
      );
   }

   private static void openConfirmTrade(String tag, String aPiece, String aFood, String bPiece, String bFood) {
      step(tag + "_request", 5, 200, () -> cmd("A", "click trade.ask." + ids.get("B")), () -> hasRegion("B", "trade.req.accept." + ids.get("A")));
      settle(tag + "_req_settle");
      step(
         tag + "_accept_req",
         5,
         200,
         () -> cmd("B", "click trade.req.accept." + ids.get("A")),
         () -> "TRADE".equals(str(view("A"), "mode")) && "TRADE".equals(str(view("B"), "mode")) && hasRegion("A", "trade.add") && hasRegion("B", "trade.add")
      );
      settle(tag + "_open_settle");
      step(tag + "_open_pickers", 5, 200, () -> {
         cmd("A", "click trade.add");
         cmd("B", "click trade.add");
      }, () -> hasRegion("A", "trade.pick.t." + aPiece) && hasRegion("B", "trade.pick.t." + bPiece));
      step(
         tag + "_a_add_trinket",
         5,
         200,
         () -> cmd("A", "click trade.pick.t." + aPiece),
         () -> offeredCount("A") == 1 && hasRegion("B", "trade.theirs.t." + aPiece)
      );
      step(
         tag + "_b_add_trinket",
         5,
         200,
         () -> cmd("B", "click trade.pick.t." + bPiece),
         () -> offeredCount("B") == 1 && hasRegion("A", "trade.theirs.t." + bPiece)
      );
      step(tag + "_food_tabs", 5, 200, () -> {
         cmd("A", "click trade.pick.tab.food");
         cmd("B", "click trade.pick.tab.food");
      }, () -> hasRegion("A", "trade.pick.f.plus." + aFood) && hasRegion("B", "trade.pick.f.plus." + bFood));
      step(
         tag + "_a_add_food",
         5,
         200,
         () -> cmd("A", "click_times trade.pick.f.plus." + aFood + " 1"),
         () -> offeredFood("A", aFood) == 1 && hasRegion("B", "trade.theirs.f." + aFood)
      );
      step(
         tag + "_b_add_food",
         5,
         200,
         () -> cmd("B", "click_times trade.pick.f.plus." + bFood + " 1"),
         () -> offeredFood("B", bFood) == 1 && hasRegion("A", "trade.theirs.f." + bFood)
      );
      step(tag + "_close_pickers", 5, 200, () -> {
         cmd("A", "click trade.add");
         cmd("B", "click trade.add");
      }, () -> !hasRegion("A", "trade.pick.tab.food") && !hasRegion("B", "trade.pick.tab.food"));
      step(
         tag + "_wait_cooldown",
         5,
         200,
         () -> {},
         () -> num(view("A"), "cooldown") == 0 && hasRegion("A", "trade.lock") && num(view("B"), "cooldown") == 0 && hasRegion("B", "trade.lock")
      );
      settle(tag + "_lock_settle");
      step(tag + "_a_lock", 5, 200, () -> cmd("A", "click trade.lock"), () -> bool(view("A"), "mineLocked") && bool(view("B"), "theirsLocked"));
      step(
         tag + "_b_lock",
         5,
         200,
         () -> cmd("B", "click trade.lock"),
         () -> "CONFIRM".equals(str(view("A"), "phase"))
            && "CONFIRM".equals(str(view("B"), "phase"))
            && bool(view("A"), "armed")
            && bool(view("B"), "armed")
            && hasRegion("A", "trade.accept")
            && hasRegion("B", "trade.accept")
      );
   }

   private static void settle(String name) {
      step(name, 14, 20, () -> {}, () -> true);
   }

   private static void captureStep(String role, String name) {
      step("capture_" + name, 5, 200, () -> cmd(role, "capture " + name), () -> list(view(role), "captures").contains(name));
   }

   private static void step(String name, int min, int max, Runnable act, BooleanSupplier ok) {
      STEPS.add(new TradeTwoClientServerAudit.Step(name, min, max, act, ok));
   }

   private static boolean holdsSwapped1() {
      ServerPlayer a = player("A");
      ServerPlayer b = player("B");
      if (a != null && b != null) {
         RoadTrinkets.Collection ga = RoadTrinkets.of(a);
         RoadTrinkets.Collection gb = RoadTrinkets.of(b);
         FarmBasket ba = (FarmBasket)a.getData(CloverAttachments.FARM_BASKET);
         FarmBasket bb = (FarmBasket)b.getData(CloverAttachments.FARM_BASKET);
         return ga.piece(B_IRON.id()) != null
            && ga.piece(B_COM.id()) != null
            && ga.piece(A_QUARTZ.id()) != null
            && A_WORN.id().equals(ga.worn().get("ring"))
            && ga.piece(A_EMBER.id()) == null
            && ga.pieces().size() == 4
            && ba.countOf("hearth_flatbread") == 1
            && ba.countOf("moguro_juice") == 1
            && ba.countOf("stewed_tatoes") == 0
            && gb.piece(A_EMBER.id()) != null
            && gb.piece(B_LEG.id()) != null
            && gb.piece(B_CLOVER.id()) != null
            && gb.piece(B_IRON.id()) == null
            && gb.piece(B_COM.id()) == null
            && gb.pieces().size() == 3
            && bb.countOf("stewed_tatoes") == 2
            && bb.countOf("hearth_flatbread") == 2
            && bb.countOf("moguro_juice") == 2;
      } else {
         return false;
      }
   }

   private static boolean holdsBackToOriginal() {
      ServerPlayer a = player("A");
      ServerPlayer b = player("B");
      if (a != null && b != null) {
         RoadTrinkets.Collection ga = RoadTrinkets.of(a);
         RoadTrinkets.Collection gb = RoadTrinkets.of(b);
         FarmBasket ba = (FarmBasket)a.getData(CloverAttachments.FARM_BASKET);
         FarmBasket bb = (FarmBasket)b.getData(CloverAttachments.FARM_BASKET);
         return ga.piece(A_EMBER.id()) != null
            && ga.piece(B_COM.id()) != null
            && ga.piece(A_QUARTZ.id()) != null
            && A_WORN.id().equals(ga.worn().get("ring"))
            && ga.piece(B_IRON.id()) == null
            && ga.pieces().size() == 4
            && ba.countOf("stewed_tatoes") == 1
            && ba.countOf("moguro_juice") == 1
            && ba.countOf("hearth_flatbread") == 0
            && gb.piece(B_IRON.id()) != null
            && gb.piece(B_LEG.id()) != null
            && gb.piece(B_CLOVER.id()) != null
            && gb.piece(A_EMBER.id()) == null
            && gb.pieces().size() == 3
            && bb.countOf("stewed_tatoes") == 1
            && bb.countOf("hearth_flatbread") == 3
            && bb.countOf("moguro_juice") == 2;
      } else {
         return false;
      }
   }

   private static Map<String, Integer> totalAll() {
      Map<String, Integer> out = new TreeMap<>();

      for (String role : ROLES) {
         ServerPlayer p = player(role);
         if (p != null) {
            Set<String> seenIds = new HashSet<>();

            for (RoadTrinkets.Owned o : RoadTrinkets.of(p).pieces()) {
               if (!seenIds.add(o.id())) {
                  out.merge("DUPLICATE:" + o.id(), 1, Integer::sum);
               }

               out.merge(o.id() + "/" + o.base() + "/" + o.rarity() + "/" + o.bound(), 1, Integer::sum);
            }

            ((FarmBasket)p.getData(CloverAttachments.FARM_BASKET)).portions().forEach(item -> out.merge("food:" + item, 1, Integer::sum));
            TradeService.state(p).owed().forEach(f -> out.merge("food:" + f.item(), f.count(), Integer::sum));
         }
      }

      return out;
   }

   private static int offeredCount(String role) {
      ServerPlayer p = player(role);
      return p == null ? 0 : TradeService.view(p).trade().map(t -> t.mine().trinkets().size()).orElse(0);
   }

   private static int offeredFood(String role, String item) {
      ServerPlayer p = player(role);
      return p == null
         ? 0
         : TradeService.view(p).trade().map(t -> t.mine().food().stream().filter(f -> f.item().equals(item)).mapToInt(f -> f.count()).sum()).orElse(0);
   }

   private static ServerPlayer player(String role) {
      return server.getPlayerList().getPlayerByName("TradeQa" + role);
   }

   private static String journal() {
      Path f = server.getWorldPath(LevelResource.ROOT).resolve("blockclover/trades/journal.json");
      if (!Files.exists(f)) {
         return "[]";
      } else {
         try {
            return Files.readString(f).trim();
         } catch (IOException var2) {
            throw new UncheckedIOException(var2);
         }
      }
   }

   private static void cmd(String role, String line) {
      try {
         Files.writeString(DIR.resolve("cmd_" + role + ".txt"), line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static Map<?, ?> view(String role) {
      Path f = DIR.resolve("view_" + role + ".json");
      if (!Files.exists(f)) {
         return Map.of();
      } else {
         try {
            return readJson(f);
         } catch (RuntimeException var3) {
            return Map.of();
         }
      }
   }

   private static Map<?, ?> readJson(Path f) {
      try {
         Map<?, ?> m = (Map<?, ?>)new Gson().fromJson(Files.readString(f), Map.class);
         return m == null ? Map.of() : m;
      } catch (IOException var2) {
         throw new UncheckedIOException(var2);
      }
   }

   private static String str(Map<?, ?> m, String key) {
      Object v = m.get(key);
      return v == null ? "" : String.valueOf(v);
   }

   private static boolean bool(Map<?, ?> m, String key) {
      return Boolean.TRUE.equals(m.get(key));
   }

   private static int num(Map<?, ?> m, String key) {
      return m.get(key) instanceof Number n ? n.intValue() : 0;
   }

   private static List<String> list(Map<?, ?> m, String key) {
      if (!(m.get(key) instanceof List<?> raw)) {
         return List.of();
      } else {
         ArrayList var6 = new ArrayList(raw.size());

         for (Object o : raw) {
            var6.add(String.valueOf(o));
         }

         return var6;
      }
   }

   private static boolean hasRegion(String role, String id) {
      return list(view(role), "regions").contains(id);
   }

   private static void writeText(Path file, String text) {
      try {
         Files.createDirectories(file.getParent());
         Files.writeString(file, text);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static void finish() {
      finished = true;
      boolean passed = checks.values().stream().noneMatch(v -> String.valueOf(v).startsWith("FAIL"));
      writeReport(passed ? "passed" : "failed");
      writeText(DIR.resolve("done"), passed ? "passed" : "failed");
      server.halt(false);
   }

   private static void writeReport(String status) {
      long count = checks.values().stream().filter("pass"::equals).count();
      Map<String, Object> report = new LinkedHashMap<>();
      report.put("status", status);
      report.put("passed", count);
      report.put("disconnect_after_accept_outcome", disconnectAfterOutcome);
      report.put("checks", checks);
      Path out = Path.of(System.getProperty("blockclover.serverAuditOutput", "server-audit.json"));
      writeText(out, new GsonBuilder().setPrettyPrinting().create().toJson(report));
   }

   private record Step(String name, int min, int max, Runnable act, BooleanSupplier ok) {
   }
}
