package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.encounter.FightGroups;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmCatalog;
import com.blockclover.loot.LootRules;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.party.Parties;
import com.blockclover.party.PartyPayloads;
import com.blockclover.party.PartyService;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.trade.TradePayloads;
import com.blockclover.trade.TradeService;
import com.blockclover.trade.TradeState;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.handling.IPayloadContext;

final class TradeServerAudit {
   private static final int SPREAD = 300;
   private static final List<String> FOODS = List.copyOf(FarmCatalog.items().keySet());
   private static final RoadTrinkets.Owned ROAD = new RoadTrinkets.Owned("road:washout", "bell_bangle", "uncommon", false, "washout");
   private static final RoadTrinkets.Owned RING = new RoadTrinkets.Owned("qa-ring", "chapel_bell_ring", "common", false, "qa");
   private static final RoadTrinkets.Owned WORN = new RoadTrinkets.Owned("qa-worn", "ox_hide_cuff", "common", false, "qa");
   private static final RoadTrinkets.Owned BOUND = new RoadTrinkets.Owned("qa-bound", "quartz_ring", "common", true, "qa");
   private static final RoadTrinkets.Owned CUFF = new RoadTrinkets.Owned("qa-cuff", "ox_hide_cuff", "rare", false, "qa");
   private static final RoadTrinkets.Owned BAND = new RoadTrinkets.Owned("qa-band", "ember_band", "uncommon", false, "qa");
   private static final RoadTrinkets.Owned CHARM = new RoadTrinkets.Owned("qa-charm", "chapel_bell_ring", "rare", false, "qa");
   private static final Map<String, Object> checks = new LinkedHashMap<>();
   private static final List<TradeServerAudit.Step> script = new ArrayList<>();
   private static GroupScalingPeers peers;
   private static ServerPlayer a;
   private static ServerPlayer b;
   private static ServerPlayer c;
   private static ServerPlayer d;
   private static Mob arenaBoss;
   private static boolean arenaBossAdded;
   private static long dCombatBeforeArena;
   private static long dCombatAfterClear;
   private static Map<String, Integer> baselineTotal;
   private static int tick;
   private static int at;
   private static boolean failed;
   private static TradePayloads.TradeView seen;
   private static TradePayloads.TradeView seenCd;

   private TradeServerAudit() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(ServerAboutToStartEvent.class, e -> interrupted(e.getServer()));
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         try {
            if (script.isEmpty()) {
               write(e.getServer());
            }

            if (peers != null) {
               peers.tick();
            }

            TradeServerAudit.Step cur = script.get(at);
            tick++;
            if (tick < cur.delay) {
               return;
            }

            if (!cur.ready.getAsBoolean() && tick < cur.delay + cur.maxWait) {
               return;
            }

            tick = 0;
            cur.act.run();
            if (++at == script.size()) {
               finish(e.getServer());
            }
         } catch (RuntimeException var2) {
            check("no_exception: " + var2, false);
            BlockClover.LOGGER.error("Trade QA", var2);
            finish(e.getServer());
         }
      });
   }

   private static UUID peer(int n) {
      return new UUID(4849338130719986003L, n);
   }

   private static Path trades(MinecraftServer server) {
      return server.getWorldPath(LevelResource.ROOT).resolve("blockclover/trades");
   }

   private static void interrupted(MinecraftServer server) {
      StringBuilder food = new StringBuilder();

      for (int i = 0; i < 6; i++) {
         food.append(i == 0 ? "" : ",").append("{\"item\":\"").append(FOODS.get(i == 5 ? 0 : 1)).append("\",\"count\":").append(i == 5 ? 6 : 3).append('}');
      }

      String half = "{\"player\":\"%s\",\"name\":\"%s\",\"trinkets\":[%s],\"food\":[%s]}";
      String entry = "[{\"id\":\"qa-crash\",\"time\":0,\"a\":"
         + half.formatted(peer(1), "CloverScale1", "{\"id\":\"qa-replayed\",\"base\":\"quartz_ring\",\"rarity\":\"rare\",\"source\":\"qa\"}", "")
         + ",\"b\":"
         + half.formatted(peer(2), "CloverScale2", "", food)
         + "}]";

      try {
         Files.createDirectories(trades(server));
         Files.writeString(trades(server).resolve("journal.json"), entry);
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }
   }

   private static void write(MinecraftServer server) {
      then(40, () -> {
         ServerLevel level = server.overworld();

         for (int x = -4; x <= 64; x++) {
            for (int z = -3; z <= 3; z++) {
               level.setBlockAndUpdate(new BlockPos(300 + x, 150, 300 + z), Blocks.STONE.defaultBlockState());
            }
         }

         peers = GroupScalingPeers.open(level, 4);
         List<ServerPlayer> all = peers.players();
         a = all.get(0);
         b = all.get(1);
         c = all.get(2);
         d = all.get(3);
         check("replayed_at_login", RoadTrinkets.of(b).piece("qa-replayed") != null && RoadTrinkets.of(a).piece("qa-replayed") == null);
         check("basket_filled", basket(a).totalPortions() == 18);
         check("the_rest_is_owed", saved(a).contains("owed"));

         for (ServerPlayer p : all) {
            p.setGameMode(GameType.CREATIVE);
            p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
            p.teleportTo(level, 300.5 + all.indexOf(p) * 2, 151.0, 300.5, Set.of(), 0.0F, 0.0F, true);
            level.getChunkSource().chunkMap.move(p);
         }
      });
      thenWhen(40, 120, () -> !TradeService.hasPendingCommits() && journal(server).equals("[]"), () -> {
         List<Entity> stray = new ArrayList<>();

         for (Entity e : server.overworld().getAllEntities()) {
            if (!(e instanceof ServerPlayer)) {
               if (e instanceof Mob m) {
                  m.setTarget(null);
               }

               FightGroups.endBoss(e);
               stray.add(e);
            }
         }

         stray.forEach(Entity::discard);

         for (ServerPlayer p : List.of(a, b, c, d)) {
            p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
         }

         check("journal_struck_out", journal(server).equals("[]"));
         check("both_files_hold_the_replay", file(server, a).contains("qa-crash") && file(server, b).contains("qa-crash"));
         a.setData(CloverAttachments.FARM_BASKET, FarmBasket.EMPTY);
      });
      then(
         25,
         () -> {
            check("owed_food_delivered", basket(a).countOf(FOODS.get(0)) == 3 && basket(a).totalPortions() == 3 && !saved(a).contains("item"));
            give(a, Map.of("bracelet", "qa-worn"), ROAD, RING, WORN, BOUND);
            give(b, Map.of(), ROAD, CUFF);
            give(c, Map.of(), BAND);
            give(d, Map.of(), CHARM);
            a.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, List.of(FOODS.get(0), FOODS.get(0), FOODS.get(0))));
            b.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, List.of(FOODS.get(1), FOODS.get(1))));
            c.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, List.of(FOODS.get(2), FOODS.get(2))));
            d.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, List.of(FOODS.get(3), FOODS.get(3))));
            baselineTotal = totalAll();
            ask(a, TradePayloads.Action.REQUEST, b);
            boolean hadReq = TradeService.view(b).requests().size() == 1;
            partyAct(a, PartyPayloads.Action.BLOCK, b.getUUID());
            boolean blockedDropped = Parties.isBlocked(a.getUUID(), b.getUUID())
               && TradeService.view(b).requests().isEmpty()
               && TradeService.view(a).requests().isEmpty();
            ask(b, TradePayloads.Action.ACCEPT_REQUEST, a);
            boolean acceptRejected = trade(a) == null && trade(b) == null;
            ask(b, TradePayloads.Action.REQUEST, a);
            boolean hiddenFromBlocker = TradeService.view(a).requests().isEmpty();
            ask(a, TradePayloads.Action.ACCEPT_REQUEST, b);
            boolean reverseRejected = trade(a) == null && trade(b) == null;
            check("block_drops_pending_and_rejects_accept", hadReq && blockedDropped && acceptRejected && hiddenFromBlocker && reverseRejected);
            TradeService.receive(b, TradePayloads.ActionPayload.request(TradePayloads.Action.WITHDRAW, null));
            partyAct(a, PartyPayloads.Action.UNBLOCK, b.getUUID());
            boolean allThreeVisible = TradeService.nearbyRows(a).size() == 3;
            c.setGameMode(GameType.SPECTATOR);
            boolean specHidden = TradeService.nearbyRows(a).size() == 2 && TradeService.nearbyRows(a).stream().noneMatch(r -> r.player().equals(c.getUUID()));
            boolean specOracleClosed = "too_far".equals(TradeService.requestRefusal(a, c.getUUID()));
            ask(a, TradePayloads.Action.REQUEST, c);
            boolean specNoReq = TradeService.view(a).requests().isEmpty();
            check("spectator_hidden_and_no_proximity_oracle", allThreeVisible && specHidden && specOracleClosed && specNoReq);
            c.setGameMode(GameType.CREATIVE);
            dCombatBeforeArena = (Long)d.getData(CloverAttachments.STAT_COMBAT_UNTIL);
            arenaBoss = Objects.requireNonNull((Pig)EntityTypes.PIG.create(server.overworld(), EntitySpawnReason.COMMAND));
            arenaBoss.setNoAi(true);
            arenaBoss.setInvulnerable(true);
            arenaBoss.setPersistenceRequired();
            arenaBoss.snapTo(310.5, 151.0, 300.5, 0.0F, 0.0F);
            FightGroups.claimBoss(arenaBoss, d);
            arenaBossAdded = server.overworld().addFreshEntity(arenaBoss);
         }
      );
      then(
         5,
         () -> {
            boolean inArena = FightGroups.inPrivateArena(d) && !FightGroups.canReceive(a, d);
            boolean arenaHidden = TradeService.nearbyRows(a).size() == 2 && TradeService.nearbyRows(a).stream().noneMatch(r -> r.player().equals(d.getUUID()));
            String refAD = TradeService.requestRefusal(a, d.getUUID());
            String refDA = TradeService.requestRefusal(d, a.getUUID());
            boolean arenaOracleClosed = "too_far".equals(refAD);
            boolean arenaCannotStart = "you_combat".equals(refDA);
            ask(a, TradePayloads.Action.REQUEST, d);
            ask(d, TradePayloads.Action.REQUEST, a);
            boolean arenaOk = inArena
               && arenaHidden
               && arenaOracleClosed
               && arenaCannotStart
               && TradeService.view(a).requests().isEmpty()
               && TradeService.view(d).requests().isEmpty();
            if (!arenaOk) {
               checks.put(
                  "diag_arena",
                  "added="
                     + arenaBossAdded
                     + " inPrivateD="
                     + FightGroups.inPrivateArena(d)
                     + " canReceiveAD="
                     + FightGroups.canReceive(a, d)
                     + " nearbyA="
                     + TradeService.nearbyRows(a).size()
                     + " refAD="
                     + refAD
                     + " refDA="
                     + refDA
                     + " reqA="
                     + TradeService.view(a).requests().size()
                     + " reqD="
                     + TradeService.view(d).requests().size()
                     + " dPos="
                     + d.position()
                     + " bossAlive="
                     + (arenaBoss != null && arenaBoss.isAlive())
                     + " bossReason="
                     + (arenaBoss == null ? "null" : arenaBoss.getRemovalReason())
                     + " bossHp="
                     + (arenaBoss == null ? -1.0F : arenaBoss.getHealth())
                     + " dUntilBefore="
                     + dCombatBeforeArena
                     + " dUntilNow="
                     + d.getData(CloverAttachments.STAT_COMBAT_UNTIL)
                     + " clock="
                     + CloverStats.worldClock(d)
               );
            }

            check("private_arena_isolated_from_trading", arenaOk);
            if (arenaBoss != null) {
               FightGroups.endBoss(arenaBoss);
               arenaBoss.discard();
               arenaBoss = null;
            }
         }
      );
      then(5, () -> {
         d.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
         dCombatAfterClear = (Long)d.getData(CloverAttachments.STAT_COMBAT_UNTIL);
         check("private_arena_cleared", !FightGroups.inPrivateArena(d) && !CloverStats.recentCombat(d) && TradeService.nearbyRows(a).size() == 3);
         ask(a, TradePayloads.Action.REQUEST, a);
         check("self_request_refused", TradeService.view(a).requests().isEmpty());
         ask(a, TradePayloads.Action.REQUEST, b);
         ask(c, TradePayloads.Action.REQUEST, a);
         check("request_shown", TradeService.view(b).requests().size() == 1 && TradeService.view(a).requests().size() == 2);
         ask(c, TradePayloads.Action.ACCEPT_REQUEST, a);
         check("only_the_one_asked_accepts", trade(c) == null && trade(a) == null);
         ask(b, TradePayloads.Action.ACCEPT_REQUEST, a);
         check("trade_open_for_both", trade(a) != null && trade(b) != null && trade(a).id().equals(trade(b).id()));
         ask(a, TradePayloads.Action.ACCEPT_REQUEST, c);
         ask(c, TradePayloads.Action.REQUEST, b);
         check("one_trade_each", trade(c) == null && TradeService.view(c).requests().isEmpty());
         TradeService.receive(a, new TradePayloads.ActionPayload(-1, trade(a).id(), 1, "", 0L));
         TradeService.receive(a, new TradePayloads.ActionPayload(999, trade(a).id(), 1, "", 0L));
         TradeService.receive(a, new TradePayloads.ActionPayload(TradePayloads.Action.ACCEPT.ordinal(), UUID.randomUUID(), 1, "", 0L));
         check("forged_action_and_unknown_trade_ignored", trade(a) != null && trade(a).version() == 1);
      });
      then(
         5,
         () -> {
            act(a, TradePayloads.Action.ADD_TRINKET, "qa-worn", 0L);
            act(a, TradePayloads.Action.ADD_TRINKET, "qa-bound", 0L);
            act(a, TradePayloads.Action.ADD_TRINKET, "qa-cuff", 0L);
            act(a, TradePayloads.Action.ADD_TRINKET, "no-such-trinket", 0L);
            act(a, TradePayloads.Action.SET_FOOD, FOODS.get(0), Long.MAX_VALUE);
            act(a, TradePayloads.Action.SET_FOOD, FOODS.get(0), 4294967297L);
            act(a, TradePayloads.Action.SET_FOOD, FOODS.get(0), -3L);
            act(a, TradePayloads.Action.SET_FOOD, FOODS.get(0), Long.MIN_VALUE);
            act(a, TradePayloads.Action.SET_YULE, "", 100L);
            act(a, TradePayloads.Action.SET_YULE, "", 5000000000L);
            act(a, TradePayloads.Action.ACCEPT, "", 0L);
            check(
               "forged_offers_refused",
               trade(a).version() == 1 && trade(a).mine().trinkets().isEmpty() && trade(a).mine().food().isEmpty() && !trade(a).mine().accepted()
            );
            act(a, TradePayloads.Action.ADD_TRINKET, "road:washout", 0L);
            act(a, TradePayloads.Action.ADD_TRINKET, "qa-ring", 0L);
            act(a, TradePayloads.Action.ADD_TRINKET, "qa-ring", 0L);
            act(a, TradePayloads.Action.SET_FOOD, FOODS.get(0), 2L);
            act(b, TradePayloads.Action.ADD_TRINKET, "qa-cuff", 0L);
            act(b, TradePayloads.Action.SET_FOOD, FOODS.get(1), 2L);
            check("offers_shown", trade(b).theirs().trinkets().equals(List.of(ROAD, RING)) && trade(a).theirs().food().size() == 1);
            act(a, TradePayloads.Action.LOCK, "", 0L);
            check("cooldown_holds_the_lock", !trade(a).mine().locked());
         }
      );
      then(61, () -> {
         FarmBasket savedB = basket(b);
         FarmBasket fullB = FarmBasket.EMPTY.withAdded(FOODS.get(1), 3).basket();

         for (int i = 0; i < 5; i++) {
            fullB = fullB.withAdded(FOODS.get(2 + i % 2), 3).basket();
         }

         b.setData(CloverAttachments.FARM_BASKET, fullB);
         act(a, TradePayloads.Action.LOCK, "", 0L);
         act(b, TradePayloads.Action.LOCK, "", 0L);
         boolean fullRefused = trade(a).mine().locked() && !trade(b).mine().locked() && !trade(b).confirm();
         b.setData(CloverAttachments.FARM_BASKET, savedB);
         act(b, TradePayloads.Action.LOCK, "", 0L);
         check("full_basket_refuses_confirm_then_room_allows", fullRefused && trade(a).confirm() && trade(b).confirm());
         seen = trade(b);
         act(a, TradePayloads.Action.ACCEPT, "", 0L);
         RoadTrinkets.equip(a, "ring", "qa-ring");
         check("offered_ring_put_on", "qa-ring".equals(RoadTrinkets.of(a).worn().get("ring")));
      });
      then(
         6,
         () -> {
            check("wearing_an_offered_piece_reopens", !trade(b).confirm() && !trade(b).mine().locked() && trade(b).theirs().trinkets().equals(List.of(ROAD)));
            check(
               "each_side_is_told_who",
               trade(a).undone().equals(new TradePayloads.Undone("changed", TradePayloads.Who.YOU, true))
                  && trade(b).undone().equals(new TradePayloads.Undone("changed", TradePayloads.Who.PARTNER, false))
            );
            TradeService.receive(b, TradePayloads.ActionPayload.trade(TradePayloads.Action.ACCEPT, seen, "", 0L));
            check("stale_accept_refused", trade(b) != null && !trade(b).mine().accepted());
            RoadTrinkets.equip(a, "ring", "");
            act(a, TradePayloads.Action.ADD_TRINKET, "qa-ring", 0L);
            a.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, List.of(FOODS.get(0))));
         }
      );
      then(
         6,
         () -> {
            boolean foodReconciled = trade(a).mine().food().size() == 1 && trade(a).mine().food().getFirst().count() == 1;
            a.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, List.of(FOODS.get(0), FOODS.get(0), FOODS.get(0))));
            act(a, TradePayloads.Action.SET_FOOD, FOODS.get(0), 2L);
            check("mid_trade_food_shrink_reconciles", foodReconciled && trade(a).mine().food().getFirst().count() == 2);
            String refCD = TradeService.requestRefusal(c, d.getUUID());
            String refDC = TradeService.requestRefusal(d, c.getUUID());
            ask(c, TradePayloads.Action.REQUEST, d);
            int dReqAfter = TradeService.view(d).requests().size();
            ask(d, TradePayloads.Action.ACCEPT_REQUEST, c);
            if (trade(c) == null || trade(d) == null) {
               checks.put(
                  "diag_pair2",
                  "refCD="
                     + refCD
                     + " refDC="
                     + refDC
                     + " dReqAfter="
                     + dReqAfter
                     + " cReq="
                     + TradeService.view(c).requests().size()
                     + " dCombat="
                     + CloverStats.recentCombat(d)
                     + " dArena="
                     + FightGroups.inPrivateArena(d)
                     + " dUntilAfterClear="
                     + dCombatAfterClear
                     + " dUntilNow="
                     + d.getData(CloverAttachments.STAT_COMBAT_UNTIL)
                     + " clock="
                     + CloverStats.worldClock(d)
                     + " distCD="
                     + c.distanceTo(d)
                     + " cGm="
                     + c.gameMode()
                     + " dGm="
                     + d.gameMode()
               );
            }

            act(c, TradePayloads.Action.ADD_TRINKET, "qa-band", 0L);
            act(c, TradePayloads.Action.SET_FOOD, FOODS.get(2), 1L);
            act(d, TradePayloads.Action.ADD_TRINKET, "qa-charm", 0L);
            act(d, TradePayloads.Action.SET_FOOD, FOODS.get(3), 1L);
            check("pair2_ready", trade(c) != null && trade(d) != null && trade(c).mine().trinkets().size() == 1);
         }
      );
      then(
         61,
         () -> {
            act(a, TradePayloads.Action.LOCK, "", 0L);
            act(b, TradePayloads.Action.LOCK, "", 0L);
            act(a, TradePayloads.Action.ACCEPT, "", 0L);
            act(b, TradePayloads.Action.UNLOCK, "", 0L);
            check(
               "an_unlock_clears_the_accept",
               trade(a).undone().equals(new TradePayloads.Undone("unlocked", TradePayloads.Who.PARTNER, true)) && !trade(a).mine().accepted()
            );
            act(b, TradePayloads.Action.LOCK, "", 0L);
            act(a, TradePayloads.Action.ACCEPT, "", 0L);
            check("one_accept_moves_nothing", RoadTrinkets.of(b).piece("qa-ring") == null && trade(b).theirs().accepted());
            act(c, TradePayloads.Action.LOCK, "", 0L);
            act(d, TradePayloads.Action.LOCK, "", 0L);
            act(c, TradePayloads.Action.ACCEPT, "", 0L);
            check("pair2_confirm", trade(c).confirm() && trade(d).theirs().accepted());
            seen = trade(b);
            seenCd = trade(d);
            long started = System.nanoTime();
            act(b, TradePayloads.Action.ACCEPT, "", 0L);
            act(d, TradePayloads.Action.ACCEPT, "", 0L);
            double commitMs = (System.nanoTime() - started) / 1000000.0;
            checks.put("commit_ms", commitMs);
            check("off_thread_commit_fast", commitMs < 50.0);
            check("global_per_tick_cap_defers_pair2", TradeService.isCommitting(a.getUUID()) && trade(c) != null && !TradeService.isCommitting(c.getUUID()));
            RoadTrinkets.equip(a, "ring", "qa-ring");
            act(a, TradePayloads.Action.CANCEL, "", 0L);
            check("committing_blocks_equip_and_cancel", !"qa-ring".equals(RoadTrinkets.of(a).worn().get("ring")));
         }
      );
      thenWhen(
         2,
         160,
         () -> !TradeService.hasPendingCommits() && trade(a) == null && trade(c) == null,
         () -> {
            traded("live");
            boolean pair2Done = RoadTrinkets.of(c).piece("qa-charm") != null
               && RoadTrinkets.of(c).piece("qa-band") == null
               && RoadTrinkets.of(d).piece("qa-band") != null
               && RoadTrinkets.of(d).piece("qa-charm") == null
               && basket(c).countOf(FOODS.get(2)) == 1
               && basket(c).countOf(FOODS.get(3)) == 1
               && basket(d).countOf(FOODS.get(2)) == 1
               && basket(d).countOf(FOODS.get(3)) == 1;
            check("pair2_committed_next_tick", pair2Done);
            check("trades_closed", trade(a) == null && trade(b) == null && trade(c) == null && trade(d) == null);
            check("journal_empty", journal(server).equals("[]"));
            check(
               "files_hold_both_trades",
               file(server, a).contains(seen.id().toString())
                  && file(server, b).contains(seen.id().toString())
                  && file(server, b).contains("qa-ring")
                  && !file(server, a).contains("qa-ring")
                  && file(server, c).contains(seenCd.id().toString())
                  && file(server, d).contains(seenCd.id().toString())
            );
            TradeService.receive(b, TradePayloads.ActionPayload.trade(TradePayloads.Action.ACCEPT, seen, "", 0L));
            TradeService.receive(d, TradePayloads.ActionPayload.trade(TradePayloads.Action.ACCEPT, seenCd, "", 0L));
            traded("after_a_replayed_accept");
            check("conserved_after_commits", baselineTotal.equals(totalAll()));
            boolean onCooldown = "trade_cooldown".equals(TradeService.requestRefusal(a, b.getUUID()));
            ask(a, TradePayloads.Action.REQUEST, b);
            check("post_commit_cooldown_blocks_spam", onCooldown && TradeService.view(a).requests().isEmpty());
         }
      );
      then(
         40,
         () -> {
            String logText = log(server);
            check(
               "log_lines_written",
               logText.contains(seen.id().toString())
                  && logText.contains("(qa-cuff)")
                  && logText.contains(seenCd.id().toString())
                  && logText.contains("(qa-charm)")
            );
         }
      );
      then(275, () -> {
         check("cooldown_cleared", TradeService.requestRefusal(a, c.getUUID()) == null);
         ask(a, TradePayloads.Action.REQUEST, c);
         ask(c, TradePayloads.Action.ACCEPT_REQUEST, a);
         check("next_trade", trade(c) != null);
         c.teleportTo(server.overworld(), 345.5, 151.0, 300.5, Set.of(), 0.0F, 0.0F, true);
         server.overworld().getChunkSource().chunkMap.move(c);
      });
      then(6, () -> {
         check("cancelled_by_distance", trade(a) == null && trade(c) == null);
         ask(b, TradePayloads.Action.REQUEST, a);
         ask(a, TradePayloads.Action.ACCEPT_REQUEST, b);
         act(a, TradePayloads.Action.CLOSE_MENU, "", 0L);
         check("cancelled_by_closing_the_menu", trade(a) == null && trade(b) == null);
         ask(b, TradePayloads.Action.REQUEST, a);
         ask(a, TradePayloads.Action.ACCEPT_REQUEST, b);
         CloverStats.recordCombat(b);
      });
      then(6, () -> {
         check("cancelled_by_combat", trade(a) == null && trade(b) == null);
         c.teleportTo(server.overworld(), 304.5, 151.0, 300.5, Set.of(), 0.0F, 0.0F, true);
         server.overworld().getChunkSource().chunkMap.move(c);
         ask(c, TradePayloads.Action.REQUEST, d);
         ask(d, TradePayloads.Action.ACCEPT_REQUEST, c);
         ServerLevel nether = server.getLevel(Level.NETHER);
         if (nether != null) {
            d.teleportTo(nether, 0.5, 80.0, 0.5, Set.of(), 0.0F, 0.0F, true);
         } else {
            act(d, TradePayloads.Action.CANCEL, "", 0L);
         }
      });
      then(
         6,
         () -> {
            check("cancelled_by_dimension", trade(c) == null && trade(d) == null);
            b.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
            ask(a, TradePayloads.Action.REQUEST, b);
            ask(b, TradePayloads.Action.ACCEPT_REQUEST, a);
            act(a, TradePayloads.Action.ADD_TRINKET, "qa-cuff", 0L);
            act(a, TradePayloads.Action.SET_FOOD, FOODS.get(1), 1L);
            act(b, TradePayloads.Action.ADD_TRINKET, "qa-ring", 0L);
            act(b, TradePayloads.Action.SET_FOOD, FOODS.get(0), 1L);
            check(
               "death_commit_trade_open",
               trade(a) != null && trade(b) != null && trade(a).mine().trinkets().size() == 1 && trade(b).mine().trinkets().size() == 1
            );
         }
      );
      then(61, () -> {
         act(a, TradePayloads.Action.LOCK, "", 0L);
         act(b, TradePayloads.Action.LOCK, "", 0L);
         act(a, TradePayloads.Action.ACCEPT, "", 0L);
         act(b, TradePayloads.Action.ACCEPT, "", 0L);
         boolean committingWhenKilled = TradeService.isCommitting(a.getUUID());
         a.setGameMode(GameType.SURVIVAL);
         a.setHealth(0.0F);
         a.remove(RemovalReason.KILLED);
         check("death_screen_simulated_mid_commit", committingWhenKilled && a.isRemoved() && a.isDeadOrDying());
      });
      thenWhen(
         3,
         120,
         () -> !TradeService.hasPendingCommits() && trade(a) == null && trade(b) == null,
         () -> {
            boolean appliedDead = RoadTrinkets.of(a).piece("qa-ring") != null
               && RoadTrinkets.of(a).piece("qa-cuff") == null
               && RoadTrinkets.of(b).piece("qa-cuff") != null
               && RoadTrinkets.of(b).piece("qa-ring") == null
               && baselineTotal.equals(totalAll());
            check("dead_screen_apply_moved_items_no_dupe", appliedDead);
            check("dead_screen_journal_waits_for_respawn", !journal(server).equals("[]"));
            a = server.getPlayerList().respawn(a, false, RemovalReason.KILLED);
            a.setGameMode(GameType.CREATIVE);
            a.teleportTo(server.overworld(), 300.5, 151.0, 300.5, Set.of(), 0.0F, 0.0F, true);
            server.overworld().getChunkSource().chunkMap.move(a);
         }
      );
      thenWhen(
         5,
         160,
         () -> !TradeService.hasPendingCommits() && journal(server).equals("[]"),
         () -> {
            boolean settledRespawn = a.isAlive()
               && !a.isRemoved()
               && RoadTrinkets.of(a).piece("qa-ring") != null
               && RoadTrinkets.of(a).piece("qa-cuff") == null
               && journal(server).equals("[]")
               && file(server, a).contains("qa-ring")
               && !file(server, a).contains("qa-cuff")
               && baselineTotal.equals(totalAll());
            check("respawn_kept_post_trade_and_settled", settledRespawn);
            d.teleportTo(server.overworld(), 306.5, 151.0, 300.5, Set.of(), 0.0F, 0.0F, true);
            server.overworld().getChunkSource().chunkMap.move(d);
            ask(c, TradePayloads.Action.REQUEST, d);
            ask(d, TradePayloads.Action.ACCEPT_REQUEST, c);
            act(c, TradePayloads.Action.ADD_TRINKET, "qa-charm", 0L);
            check("last_trade", trade(c) != null && trade(c).mine().trinkets().size() == 1);
            check("still_connected", !a.hasDisconnected() && !b.hasDisconnected() && !c.hasDisconnected() && !d.hasDisconnected());
            peers.close();
            peers = null;
            check("leaving_cancels_and_keeps", trade(c) == null && RoadTrinkets.of(c).piece("qa-charm") != null);
            check("conserved_at_end", baselineTotal.equals(totalAll()));
         }
      );
   }

   private static void traded(String when) {
      RoadTrinkets.Collection mine = RoadTrinkets.of(a);
      RoadTrinkets.Collection theirs = RoadTrinkets.of(b);
      check(
         when + "_pieces",
         mine.piece("qa-cuff") != null
            && mine.piece("qa-ring") == null
            && mine.piece("road:washout") == null
            && mine.pieces().size() == 3
            && "qa-worn".equals(mine.worn().get("bracelet"))
            && theirs.piece("qa-ring") != null
            && theirs.piece("road:washout") != null
            && theirs.pieces().stream().filter(o -> o.base().equals("bell_bangle")).count() == 2L
            && theirs.pieces().size() == 3
      );
      check(
         when + "_food",
         basket(a).countOf(FOODS.get(0)) == 1
            && basket(a).countOf(FOODS.get(1)) == 2
            && basket(b).countOf(FOODS.get(0)) == 2
            && basket(b).countOf(FOODS.get(1)) == 0
      );
   }

   private static Map<String, Integer> totalAll() {
      Map<String, Integer> out = new TreeMap<>();

      for (ServerPlayer p : List.of(a, b, c, d)) {
         Set<String> seenIds = new HashSet<>();

         for (RoadTrinkets.Owned o : RoadTrinkets.of(p).pieces()) {
            if (!seenIds.add(o.id())) {
               out.merge("DUPLICATE_ID:" + o.id(), 1, Integer::sum);
            }

            String key = o.source().equals("washout") ? "washout/" + o.base() + "/" + o.rarity() : o.id() + "/" + o.base() + "/" + o.rarity() + "/" + o.bound();
            out.merge(key, 1, Integer::sum);
         }

         basket(p).portions().forEach(item -> out.merge("food:" + item, 1, Integer::sum));
         TradeService.state(p).owed().forEach(f -> out.merge("food:" + f.item(), f.count(), Integer::sum));
      }

      return out;
   }

   private static void partyAct(ServerPlayer p, PartyPayloads.Action action, UUID target) {
      IPayloadContext ctx = (IPayloadContext)Proxy.newProxyInstance(
         IPayloadContext.class.getClassLoader(), new Class[]{IPayloadContext.class}, (proxy, method, args) -> method.getName().equals("player") ? p : null
      );
      PartyService.handle(new PartyPayloads.ActionPayload(action.ordinal(), target), ctx);
   }

   private static void then(int delay, Runnable act) {
      script.add(new TradeServerAudit.Step(delay, 0, () -> true, act));
   }

   private static void thenWhen(int delay, int maxWait, BooleanSupplier ready, Runnable act) {
      script.add(new TradeServerAudit.Step(delay, maxWait, ready, act));
   }

   private static void give(ServerPlayer p, Map<String, String> worn, RoadTrinkets.Owned... pieces) {
      p.setData(CloverAttachments.ROAD_TRINKETS, new RoadTrinkets.Collection(Map.of(), worn, List.of(pieces), LootRules.Counters.ZERO, Map.of(), List.of()));
   }

   private static FarmBasket basket(ServerPlayer p) {
      return (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
   }

   private static TradePayloads.TradeView trade(ServerPlayer p) {
      return TradeService.view(p).trade().orElse(null);
   }

   private static void ask(ServerPlayer p, TradePayloads.Action action, ServerPlayer other) {
      TradeService.receive(p, TradePayloads.ActionPayload.request(action, other.getUUID()));
   }

   private static void act(ServerPlayer p, TradePayloads.Action action, String item, long amount) {
      TradeService.receive(p, TradePayloads.ActionPayload.trade(action, trade(p), item, amount));
   }

   private static String saved(ServerPlayer p) {
      return ((JsonElement)TradeState.CODEC.codec().encodeStart(JsonOps.INSTANCE, TradeService.state(p)).getOrThrow()).toString();
   }

   private static String file(MinecraftServer server, ServerPlayer p) {
      try {
         return NbtIo.readCompressed(server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(p.getStringUUID() + ".dat"), NbtAccounter.unlimitedHeap())
            .getCompoundOrEmpty("neoforge:attachments")
            .toString();
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static String journal(MinecraftServer server) {
      try {
         return Files.readString(trades(server).resolve("journal.json"));
      } catch (IOException var2) {
         throw new UncheckedIOException(var2);
      }
   }

   private static String log(MinecraftServer server) {
      try {
         return Files.readString(trades(server).resolve(LocalDate.now() + ".log"));
      } catch (IOException var2) {
         return "";
      }
   }

   private static void check(String name, boolean passed) {
      checks.put(name, passed);
      failed |= !passed;
   }

   private static void finish(MinecraftServer server) {
      if (arenaBoss != null) {
         FightGroups.endBoss(arenaBoss);
         arenaBoss.discard();
         arenaBoss = null;
      }

      Map<String, Object> report = new LinkedHashMap<>();
      report.put("status", failed ? "failed" : "passed");
      report.put("checks", checks);

      try {
         Path out = Path.of(System.getProperty("blockclover.serverAuditOutput"));
         Files.createDirectories(out.getParent());
         Files.writeString(out, new GsonBuilder().setPrettyPrinting().create().toJson(report));
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }

      at = 0;
      script.clear();
      then(Integer.MAX_VALUE, () -> {});
      server.halt(false);
   }

   private record Step(int delay, int maxWait, BooleanSupplier ready, Runnable act) {
   }
}
