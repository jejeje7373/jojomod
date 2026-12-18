package com.blockclover.client.trade;

import com.blockclover.loot.RoadTrinkets;
import com.blockclover.trade.TradePayloads;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Util;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientTrades {
   private static List<TradePayloads.RequestView> requests = List.of();
   private static int askWait;
   @Nullable
   private static TradePayloads.TradeView trade;
   @Nullable
   private static TradePayloads.TradeView last;
   private static final Map<String, RoadTrinkets.Owned> known = new HashMap<>();
   private static long stateAt;
   private static List<TradePayloads.NearbyRow> nearby = List.of();
   private static long nearbyAsked;
   @Nullable
   private static TradePayloads.NoticePayload notice;
   private static long noticeAt;
   @Nullable
   private static TradePayloads.NoticePayload outcome;
   public static BiConsumer<TradePayloads.TradeView, TradePayloads.TradeView> changed = (before, now) -> {};
   public static Consumer<List<TradePayloads.RequestView>> requestsUpdated = reqs -> {};
   public static Consumer<TradePayloads.NoticePayload> noticed = p -> {};
   public static Runnable loggedOut = () -> {};

   private ClientTrades() {
   }

   public static void register(IEventBus modBus) {
      changed = TradeTab::onTradeChanged;
      requestsUpdated = TradeTab::onRequestsUpdated;
      noticed = TradeTab::onNotice;
      loggedOut = TradeTab::onLogout;
      modBus.addListener(e -> {
         e.register(TradePayloads.StatePayload.TYPE, (p, ctx) -> state(p));
         e.register(TradePayloads.NearbyPayload.TYPE, (p, ctx) -> nearby = p.rows());
         e.register(TradePayloads.NoticePayload.TYPE, (p, ctx) -> {
            notice = p;
            noticeAt = Util.getMillis();
            if (p.kind().equals("done") || p.kind().equals("cancel")) {
               outcome = p;
            }

            noticed.accept(p);
         });
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         state(new TradePayloads.StatePayload(List.of(), 0, Optional.empty()));
         nearby = List.of();
         notice = null;
         outcome = null;
         last = null;
         known.clear();
         loggedOut.run();
      });
   }

   private static void state(TradePayloads.StatePayload p) {
      TradePayloads.TradeView before = trade;
      requests = p.requests();
      askWait = p.askWaitTicks();
      trade = p.trade().orElse(null);
      stateAt = Util.getMillis();
      if (trade != null) {
         if (last == null || !last.id().equals(trade.id())) {
            known.clear();
            outcome = null;
         }

         last = trade;

         for (RoadTrinkets.Owned o : trade.mine().trinkets()) {
            known.put(o.id(), o);
         }

         for (RoadTrinkets.Owned o : trade.theirs().trinkets()) {
            known.put(o.id(), o);
         }
      }

      requestsUpdated.accept(requests);
      changed.accept(before, trade);
   }

   @Nullable
   public static TradePayloads.TradeView trade() {
      return trade;
   }

   @Nullable
   public static TradePayloads.TradeView lastTrade() {
      return last;
   }

   @Nullable
   public static RoadTrinkets.Owned piece(String id) {
      return known.get(id);
   }

   @Nullable
   public static TradePayloads.NoticePayload outcome() {
      return outcome;
   }

   public static void dismiss() {
      outcome = null;
   }

   public static String cancelReason(TradePayloads.NoticePayload cancel) {
      String who = cancel.who() == TradePayloads.Who.YOU ? "you" : "them";
      String var2 = cancel.reason();

      return switch (var2) {
         case "cancel" -> who;
         case "menu" -> who + "_left";
         case "death", "dimension", "combat", "cutscene", "task" -> cancel.reason() + "_" + who;
         default -> cancel.reason();
      };
   }

   @Nullable
   public static String changeBy() {
      TradePayloads.Undone u = undone("changed");
      return u == null ? null : (u.who() == TradePayloads.Who.YOU ? "me" : "them");
   }

   @Nullable
   public static String reopened() {
      TradePayloads.Undone u = undone("no_room");
      return u == null ? null : (u.who() == TradePayloads.Who.YOU ? "you" : "them");
   }

   @Nullable
   public static String acceptCleared() {
      if (trade != null && trade.undone().acceptCleared() && trade.undone().who() == TradePayloads.Who.PARTNER) {
         String what = trade.undone().what();
         return !what.equals("changed") && !what.equals("unlocked") ? null : what;
      } else {
         return null;
      }
   }

   public static boolean theyUnlocked() {
      return trade != null
         && !trade.confirm()
         && trade.mine().locked()
         && !trade.theirs().locked()
         && trade.undone().what().equals("unlocked")
         && trade.undone().who() == TradePayloads.Who.PARTNER
         && !trade.undone().acceptCleared();
   }

   @Nullable
   private static TradePayloads.Undone undone(String what) {
      return trade != null && trade.undone().what().equals(what) ? trade.undone() : null;
   }

   public static List<TradePayloads.RequestView> requests() {
      int gone = ticksSinceState();
      return requests.stream()
         .filter(r -> r.ticksLeft() > gone)
         .map(r -> new TradePayloads.RequestView(r.player(), r.name(), r.label(), r.party(), r.incoming(), r.ticksLeft() - gone))
         .toList();
   }

   public static boolean askBlocked() {
      return askWait > ticksSinceState();
   }

   public static int cooldownTicks() {
      return trade == null ? 0 : Math.max(0, trade.cooldownTicks() - ticksSinceState());
   }

   private static int ticksSinceState() {
      return (int)((Util.getMillis() - stateAt) / 50L);
   }

   public static List<TradePayloads.NearbyRow> nearby() {
      return nearby;
   }

   @Nullable
   public static TradePayloads.NoticePayload notice() {
      return notice;
   }

   public static long noticeAt() {
      return noticeAt;
   }

   public static void refreshNearby() {
      if (Util.getMillis() - nearbyAsked >= 2000L) {
         nearbyAsked = Util.getMillis();
         send(TradePayloads.ActionPayload.request(TradePayloads.Action.NEARBY, null));
      }
   }

   public static void request(TradePayloads.Action action, @Nullable UUID player) {
      send(TradePayloads.ActionPayload.request(action, player));
   }

   public static void act(TradePayloads.Action action, String item, long amount) {
      if (trade != null) {
         send(TradePayloads.ActionPayload.trade(action, trade, item, amount));
      }
   }

   public static void menuClosed() {
      act(TradePayloads.Action.CLOSE_MENU, "", 0L);
   }

   private static void send(TradePayloads.ActionPayload payload) {
      if (Minecraft.getInstance().getConnection() != null) {
         ClientPacketDistributor.sendToServer(payload, new CustomPacketPayload[0]);
      }
   }
}
