package com.blockclover.client.trade;

import com.blockclover.client.CloverPressGate;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.party.ClientParties;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.paint.ScrollRail;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.TradePage;
import com.blockclover.client.ui.sound.StatSheetSounds;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmCatalog;
import com.blockclover.loot.LootPopupRules;
import com.blockclover.loot.LootRules;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.loot.TrinketCompare;
import com.blockclover.network.FarmStatePayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.StatusLabelRules;
import com.blockclover.trade.TradePayloads;
import com.blockclover.trade.TradeRules;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

public final class TradeTab {
   private static final Pattern FOOD_FOCUS = Pattern.compile("^trade\\.(?:mine\\.f|pick\\.f(?:\\.minus|\\.plus)?)\\.(.+)$");
   private static final Pattern PICK_STEP = Pattern.compile("^(trade\\.pick\\.f)\\.(plus|minus)\\.");
   @Nullable
   private static UUID trackedTradeId;
   private static Map<String, TradePage.Mark> marksMine = new LinkedHashMap<>();
   private static Map<String, TradePage.Mark> marksTheirs = new LinkedHashMap<>();
   private static double seenSeconds;
   private static long lastSeenTickMs;
   private static boolean everLocked;
   private static long lockedAtMs;
   private static boolean unseenOutcome;
   @Nullable
   private static TradePage.SideView doneMine;
   @Nullable
   private static TradePage.SideView doneTheirs;
   private static String donePartner = "";
   private static final Map<UUID, TradeTab.TrackedRequest> trackedIncoming = new LinkedHashMap<>();
   private static final Map<UUID, Boolean> answered = new HashMap<>();
   private static final Map<String, Integer> pendingFood = new LinkedHashMap<>();
   private static int pendingFoodVersion = -1;
   private static int confirmGen;
   private static long serverChangeSeq;
   private static long partnerChangeSeq;
   private String search = "";
   private boolean searchFocus;
   private int playersFirst;
   private int incomingFirst;
   @Nullable
   private String pickerTab;
   private int pickerFirst;
   private boolean leave;
   private double cancelArmAt = Double.NEGATIVE_INFINITY;
   @Nullable
   private String yuleEdit;
   @Nullable
   private String focus;
   @Nullable
   private double[] focusAt;
   private boolean focusSeek;
   private TradePage.Guard guard = TradePage.newGuard();
   private boolean ownChange;
   private long observedServerSeq;
   private long observedPartnerSeq;
   @Nullable
   private TradePage.Mode lastMode;
   @Nullable
   private TradePage.Phase lastPhase;
   private int seenConfirmGen;
   private long confirmSeenAtMs;
   private double typedAt;
   private double menuAt;
   private List<TradePage.RegionInfo> regions;
   @Nullable
   private String dragRail;
   private int dragGrab;
   private boolean closingViaLeave;
   @Nullable
   private TradePage.View qaOverride;
   @Nullable
   private TradePage.View lastView;
   private static final StatSheetLayout.Lang LANG = (key, args) -> Component.translatable(key, args).getString();

   public TradeTab() {
      this.observedServerSeq = serverChangeSeq;
      this.observedPartnerSeq = partnerChangeSeq;
      this.seenConfirmGen = confirmGen;
      this.typedAt = Double.NEGATIVE_INFINITY;
      this.menuAt = Double.NEGATIVE_INFINITY;
      this.regions = List.of();
   }

   static void onRequestsUpdated(List<TradePayloads.RequestView> live) {
      Set<UUID> liveIncoming = new HashSet<>();

      for (TradePayloads.RequestView r : live) {
         if (r.incoming()) {
            liveIncoming.add(r.player());
         }
      }

      answered.keySet().retainAll(liveIncoming);
   }

   static void onTradeChanged(@Nullable TradePayloads.TradeView before, @Nullable TradePayloads.TradeView now) {
      long ms = Util.getMillis();
      if (now == null) {
         trackedTradeId = null;
         pendingFood.clear();
         pendingFoodVersion = -1;
         if (before != null) {
            confirmGen++;
            partnerChangeSeq++;
            serverChangeSeq++;
         }
      } else if (trackedTradeId != null && trackedTradeId.equals(now.id())) {
         if (before != null) {
            settleLock(before, ms);
            TradePage.OfferSnap bm = snap(before.mine());
            TradePage.OfferSnap am = snap(now.mine());
            TradePage.OfferSnap bt = snap(before.theirs());
            TradePage.OfferSnap at = snap(now.theirs());
            if (!bm.equals(am)) {
               marksMine = TradePage.trackMarks(marksMine, bm, am, seenSeconds, everLocked, false);
            }

            if (!bt.equals(at)) {
               marksTheirs = TradePage.trackMarks(marksTheirs, bt, at, seenSeconds, everLocked, true);
            }

            if (!before.mine().locked() && now.mine().locked()) {
               lockedAtMs = ms;
            }

            if (!now.mine().locked()) {
               lockedAtMs = 0L;
            }

            if (before.confirm() != now.confirm()) {
               confirmGen++;
            }

            settleLock(now, ms);
            boolean theirsSame = bt.equals(at)
               && before.theirs().locked() == now.theirs().locked()
               && before.theirs().accepted() == now.theirs().accepted()
               && before.confirm() == now.confirm();
            if (!theirsSame) {
               partnerChangeSeq++;
               serverChangeSeq++;
            } else if (before.version() != now.version()) {
               serverChangeSeq++;
            }

            if (!now.confirm() && !now.mine().locked() && bt.equals(at)) {
               flushPendingFood(now);
            } else {
               pendingFood.clear();
               pendingFoodVersion = -1;
            }
         }
      } else {
         trackedTradeId = now.id();
         marksMine = new LinkedHashMap<>();
         marksTheirs = new LinkedHashMap<>();
         seenSeconds = 0.0;
         lastSeenTickMs = ms;
         everLocked = false;
         lockedAtMs = now.mine().locked() ? ms : 0L;
         unseenOutcome = false;
         doneMine = null;
         doneTheirs = null;
         donePartner = now.theirs().name();
         trackedIncoming.clear();
         answered.clear();
         pendingFood.clear();
         pendingFoodVersion = -1;
         confirmGen++;
         partnerChangeSeq++;
         serverChangeSeq++;
      }
   }

   private static void flushPendingFood(TradePayloads.TradeView now) {
      if (!pendingFood.isEmpty() && now.version() != pendingFoodVersion) {
         Map<String, Integer> actual = new HashMap<>();

         for (TradeRules.Food f : now.mine().food()) {
            actual.put(f.item(), f.count());
         }

         Iterator<Entry<String, Integer>> it = pendingFood.entrySet().iterator();

         while (it.hasNext()) {
            Entry<String, Integer> e = it.next();
            int cur = actual.getOrDefault(e.getKey(), 0);
            if (cur != e.getValue()) {
               pendingFoodVersion = now.version();
               ClientTrades.act(TradePayloads.Action.SET_FOOD, e.getKey(), e.getValue().intValue());
               return;
            }

            it.remove();
         }

         pendingFoodVersion = -1;
      }
   }

   static void onNotice(TradePayloads.NoticePayload p) {
      String var1 = p.kind();
      switch (var1) {
         case "done":
            pendingFood.clear();
            pendingFoodVersion = -1;
            TradePayloads.TradeView last = ClientTrades.lastTrade();
            if (last != null) {
               TradePage.Lookup look = lookup();
               doneMine = TradePage.sideRows(snap(last.mine()), Map.of(), 0.0, look, false, true, true);
               doneTheirs = TradePage.sideRows(snap(last.theirs()), Map.of(), 0.0, look, false, true, true);
               donePartner = !p.name().isEmpty() ? p.name() : last.theirs().name();
            } else {
               donePartner = p.name();
            }

            unseenOutcome = true;
            if (Minecraft.getInstance().gui.screen() instanceof CloverStatSheetScreen) {
               StatSheetSounds.play("saved");
            }
            break;
         case "cancel":
            pendingFood.clear();
            pendingFoodVersion = -1;
            unseenOutcome = true;
            if (Minecraft.getInstance().gui.screen() instanceof CloverStatSheetScreen) {
               StatSheetSounds.play("refused");
            }
            break;
         case "error": {
            pendingFood.clear();
            pendingFoodVersion = -1;
            answered.values().removeIf(Boolean::booleanValue);
            String msg = p.name().isEmpty() ? LANG.tr(p.key()) : LANG.tr(p.key(), p.name());
            CloverStatSheetScreen.refused(msg);
            break;
         }
         case "notice": {
            if (p.key().endsWith(".asks_you") && Minecraft.getInstance().gui.screen() instanceof CloverStatSheetScreen sc && "trade".equals(sc.tab())) {
               return;
            }

            String msg = p.name().isEmpty() ? LANG.tr(p.key()) : LANG.tr(p.key(), p.name());
            boolean ok = !p.key().endsWith(".denied") && !p.key().endsWith(".expired");
            CloverStatSheetScreen.tradeNotice(msg, ok);
         }
      }
   }

   static void onLogout() {
      trackedTradeId = null;
      marksMine = new LinkedHashMap<>();
      marksTheirs = new LinkedHashMap<>();
      seenSeconds = 0.0;
      lastSeenTickMs = 0L;
      everLocked = false;
      lockedAtMs = 0L;
      unseenOutcome = false;
      doneMine = null;
      doneTheirs = null;
      donePartner = "";
      trackedIncoming.clear();
      answered.clear();
      pendingFood.clear();
      pendingFoodVersion = -1;
      confirmGen++;
      partnerChangeSeq++;
      serverChangeSeq++;
   }

   private static void settleLock(@Nullable TradePayloads.TradeView trade, long nowMs) {
      if (trade != null && trade.mine().locked() && lockedAtMs > 0L) {
         if (TradePage.lockSeen(trade.confirm(), (nowMs - lockedAtMs) / 1000.0)) {
            marksMine = new LinkedHashMap<>();
            marksTheirs = new LinkedHashMap<>();
            everLocked = true;
         }
      }
   }

   private static TradePage.OfferSnap snap(TradePayloads.SideView side) {
      List<String> trinkets = new ArrayList<>(side.trinkets().size());

      for (RoadTrinkets.Owned o : side.trinkets()) {
         trinkets.add(o.id());
      }

      Map<String, Integer> food = new LinkedHashMap<>();

      for (TradeRules.Food f : side.food()) {
         food.put(f.item(), f.count());
      }

      return new TradePage.OfferSnap(List.copyOf(trinkets), food, side.yule());
   }

   private static double nowSeconds() {
      return Util.getMillis() / 1000.0;
   }

   public boolean openTrade() {
      return this.qaOverride != null ? this.qaOverride.mode() == TradePage.Mode.TRADE : ClientTrades.trade() != null;
   }

   public boolean shouldSendMenuClose() {
      return ClientTrades.trade() != null && !this.closingViaLeave;
   }

   public boolean leaveOpen() {
      return this.leave && this.openTrade();
   }

   public void clearLeave() {
      if (this.leave) {
         this.leave = false;
         this.dropFocus();
      }
   }

   public boolean typing() {
      return this.searchFocus && !this.openTrade() && ClientTrades.outcome() == null || this.yuleEdit != null && this.openTrade();
   }

   public void setQaView(@Nullable TradePage.View view) {
      this.qaOverride = view;
   }

   @Nullable
   public String focusedRegion() {
      return this.focus;
   }

   @Nullable
   public TradePage.View lastView() {
      return this.lastView;
   }

   public List<TradePage.RegionInfo> regions() {
      return this.regions;
   }

   public TradePage.State state(boolean open, @Nullable String hover, boolean notice) {
      long ms = Util.getMillis();
      double t = Math.floor(ms / 125.0) / 8.0;
      if (this.qaOverride != null) {
         TradePage.View q = this.qaOverride;
         TradePage.View v = new TradePage.View(
            t,
            open ? hover : null,
            this.focus != null ? this.focus : q.focus(),
            q.mode(),
            notice || q.notice(),
            q.unseen(),
            q.search(),
            q.searchFocus(),
            q.players(),
            q.playersFirst(),
            q.incoming(),
            q.incomingFirst(),
            q.outgoing(),
            q.askBlocked(),
            q.requestSeconds(),
            q.nearRange(),
            q.partyRange(),
            q.phase(),
            q.partnerName(),
            q.mine(),
            q.theirs(),
            q.picker(),
            q.cooldown(),
            q.changeBy(),
            q.yuleHeld(),
            q.yuleEdit(),
            q.reopened(),
            q.roomShort(),
            q.armed(),
            q.acceptCleared(),
            q.theyUnlocked(),
            this.leave || q.leave(),
            q.cancelArm(),
            q.cancel()
         );
         this.lastView = v;
         return new TradePage.State(v, TradePage.tradeBadge(v), this::compareFor, this::onPainted);
      } else {
         TradePayloads.TradeView trade = ClientTrades.trade();
         TradePayloads.NoticePayload outcome = ClientTrades.outcome();
         if (open && trade == null && outcome == null) {
            ClientTrades.refreshNearby();
         }

         if (trade != null) {
            settleLock(trade, ms);
            if (open && this.pickerTab == null) {
               if (lastSeenTickMs > 0L) {
                  seenSeconds = seenSeconds + Math.min(0.25, (ms - lastSeenTickMs) / 1000.0);
               }

               lastSeenTickMs = ms;
               marksMine = TradePage.expireMarks(marksMine, seenSeconds, 8.0);
               marksTheirs = TradePage.expireMarks(marksTheirs, seenSeconds, 8.0);
            } else {
               lastSeenTickMs = ms;
            }

            if (trade.confirm() || trade.mine().locked()) {
               this.pickerTab = null;
               this.yuleEdit = null;
            }
         } else {
            this.leave = false;
            this.pickerTab = null;
            this.yuleEdit = null;
            this.cancelArmAt = Double.NEGATIVE_INFINITY;
            if (open && outcome != null) {
               unseenOutcome = false;
            }
         }

         if (confirmGen != this.seenConfirmGen) {
            this.seenConfirmGen = confirmGen;
            this.confirmSeenAtMs = 0L;
            this.dropFocus();
         }

         if (!open || trade == null || !trade.confirm()) {
            this.confirmSeenAtMs = 0L;
         } else if (this.confirmSeenAtMs == 0L) {
            this.confirmSeenAtMs = ms;
         }

         TradePage.Mode curMode = trade != null
            ? TradePage.Mode.TRADE
            : (
               outcome != null && "done".equals(outcome.kind()) && doneMine != null && doneTheirs != null
                  ? TradePage.Mode.DONE
                  : (outcome != null && "cancel".equals(outcome.kind()) ? TradePage.Mode.CANCELLED : TradePage.Mode.IDLE)
            );
         TradePage.Phase curPhase = trade != null
            ? (trade.confirm() ? TradePage.Phase.CONFIRM : TradePage.Phase.OFFER)
            : (curMode == TradePage.Mode.DONE ? TradePage.Phase.DONE : TradePage.Phase.OFFER);
         if (this.lastMode != null && curMode != this.lastMode || curMode == TradePage.Mode.TRADE && this.lastPhase != null && curPhase != this.lastPhase) {
            this.dropFocus();
         }

         this.lastMode = curMode;
         this.lastPhase = curPhase;
         TradePage.View v = this.buildView(t, ms, open ? hover : null, notice, trade, outcome);
         this.lastView = v;
         return new TradePage.State(v, TradePage.tradeBadge(v), this::compareFor, this::onPainted);
      }
   }

   private void onPainted(List<TradePage.RegionInfo> painted) {
      this.regions = painted;
      double now = nowSeconds();
      boolean partnerChanged = this.observedPartnerSeq != partnerChangeSeq;
      this.observedPartnerSeq = partnerChangeSeq;
      boolean serverChanged = this.observedServerSeq != serverChangeSeq;
      this.observedServerSeq = serverChangeSeq;
      boolean own = !partnerChanged && (this.ownChange || serverChanged);
      TradePage.Guard was = this.guard;
      String prevFocus = this.focus;
      this.guard = TradePage.notePage(was, painted, own, now);
      this.settleFocus();
      if (this.guard != was && !own && prevFocus != null && !prevFocus.equals(this.focus)) {
         this.guard = this.guard.withLostAt(now);
      }

      this.ownChange = false;
   }

   private TradePage.View buildView(
      double t, long ms, @Nullable String hover, boolean notice, @Nullable TradePayloads.TradeView trade, @Nullable TradePayloads.NoticePayload outcome
   ) {
      int reqSecs = 30;
      if (trade != null) {
         TradePage.Lookup look = lookup();
         TradePage.SideView mine = TradePage.sideRows(snap(trade.mine()), marksMine, seenSeconds, look, false, trade.mine().locked(), trade.mine().accepted());
         TradePage.SideView theirs = TradePage.sideRows(
            snap(trade.theirs()), marksTheirs, seenSeconds, look, false, trade.theirs().locked(), trade.theirs().accepted()
         );
         TradePage.PickerView picker = this.pickerTab != null && !trade.confirm() && !trade.mine().locked() ? this.buildPicker(trade, look) : null;
         int cooldown = (int)Math.ceil(ClientTrades.cooldownTicks() / 20.0);
         boolean armed = trade.confirm() && this.confirmSeenAtMs > 0L && ms - this.confirmSeenAtMs >= 1000L;
         boolean cancelArm = nowSeconds() - this.cancelArmAt >= 0.0 && nowSeconds() - this.cancelArmAt < 4.0;
         return new TradePage.View(
            t,
            hover,
            this.focus,
            TradePage.Mode.TRADE,
            notice,
            false,
            "",
            false,
            List.of(),
            0,
            List.of(),
            0,
            null,
            false,
            reqSecs,
            24,
            96,
            trade.confirm() ? TradePage.Phase.CONFIRM : TradePage.Phase.OFFER,
            trade.theirs().name(),
            mine,
            theirs,
            picker,
            cooldown,
            ClientTrades.changeBy(),
            null,
            this.yuleEdit,
            ClientTrades.reopened(),
            trade.roomShort(),
            armed,
            ClientTrades.acceptCleared(),
            ClientTrades.theyUnlocked(),
            this.leave,
            cancelArm,
            null
         );
      } else if (outcome != null && "done".equals(outcome.kind()) && doneMine != null && doneTheirs != null) {
         return new TradePage.View(
            t,
            hover,
            this.focus,
            TradePage.Mode.DONE,
            notice,
            unseenOutcome,
            "",
            false,
            List.of(),
            0,
            List.of(),
            0,
            null,
            false,
            reqSecs,
            24,
            96,
            TradePage.Phase.DONE,
            donePartner,
            doneMine,
            doneTheirs,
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
      } else if (outcome != null && "cancel".equals(outcome.kind())) {
         String reason = ClientTrades.cancelReason(outcome);
         List<Object> args = cancelArgs(reason, outcome.name());
         return new TradePage.View(
            t,
            hover,
            this.focus,
            TradePage.Mode.CANCELLED,
            notice,
            unseenOutcome,
            "",
            false,
            List.of(),
            0,
            List.of(),
            0,
            null,
            false,
            reqSecs,
            24,
            96,
            TradePage.Phase.OFFER,
            outcome.name(),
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
            new TradePage.CancelInfo(reason, args)
         );
      } else {
         List<TradePayloads.RequestView> liveReqs = ClientTrades.requests();
         TradePage.Outgoing outgoing = null;
         TradePayloads.RequestView outgoingReq = null;
         Map<UUID, TradePayloads.RequestView> liveIn = new LinkedHashMap<>();

         for (TradePayloads.RequestView r : liveReqs) {
            if (r.incoming()) {
               liveIn.put(r.player(), r);
            } else {
               outgoingReq = r;
               outgoing = new TradePage.Outgoing(r.player().toString(), Math.max(0, (int)Math.ceil(r.ticksLeft() / 20.0)));
            }
         }

         answered.keySet().retainAll(liveIn.keySet());

         for (Entry<UUID, TradePayloads.RequestView> e : liveIn.entrySet()) {
            if (!answered.containsKey(e.getKey())) {
               trackedIncoming.put(e.getKey(), new TradeTab.TrackedRequest(e.getValue(), 0L));
            }
         }

         List<TradePage.IncomingRow> incoming = new ArrayList<>();
         Iterator<Entry<UUID, TradeTab.TrackedRequest>> it = trackedIncoming.entrySet().iterator();

         while (it.hasNext()) {
            Entry<UUID, TradeTab.TrackedRequest> ex = it.next();
            if (answered.containsKey(ex.getKey())) {
               it.remove();
            } else {
               TradePayloads.RequestView live = liveIn.get(ex.getKey());
               if (live != null) {
                  incoming.add(
                     new TradePage.IncomingRow(
                        live.player().toString(),
                        live.name(),
                        labelWord(live.label()),
                        live.party(),
                        Math.max(0, (int)Math.ceil(live.ticksLeft() / 20.0)),
                        false
                     )
                  );
               } else {
                  long expAt = ex.getValue().expiredAtMs();
                  TradePayloads.RequestView old = ex.getValue().row();
                  if (expAt == 0L) {
                     if (old.ticksLeft() > 20) {
                        it.remove();
                        continue;
                     }

                     expAt = ms;
                     ex.setValue(new TradeTab.TrackedRequest(old, ms));
                  }

                  if (ms - expAt >= 1500L) {
                     it.remove();
                  } else {
                     incoming.add(new TradePage.IncomingRow(old.player().toString(), old.name(), labelWord(old.label()), old.party(), 0, true));
                  }
               }
            }
         }

         List<TradePage.PlayerRow> players = new ArrayList<>();
         boolean sawOutgoing = false;

         for (TradePayloads.NearbyRow rx : ClientTrades.nearby()) {
            if (outgoingReq != null && rx.player().equals(outgoingReq.player())) {
               sawOutgoing = true;
            }

            players.add(new TradePage.PlayerRow(rx.player().toString(), rx.name(), labelWord(rx.label()), rx.party(), rx.distance(), !rx.free()));
         }

         if (outgoingReq != null && !sawOutgoing) {
            players.add(
               new TradePage.PlayerRow(outgoingReq.player().toString(), outgoingReq.name(), labelWord(outgoingReq.label()), outgoingReq.party(), 0, false)
            );
         }

         return new TradePage.View(
            t,
            hover,
            this.focus,
            TradePage.Mode.IDLE,
            notice,
            false,
            this.search,
            this.searchFocus,
            List.copyOf(players),
            this.playersFirst,
            List.copyOf(incoming),
            this.incomingFirst,
            outgoing,
            ClientTrades.askBlocked(),
            reqSecs,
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
   }

   private TradePage.PickerView buildPicker(TradePayloads.TradeView trade, TradePage.Lookup look) {
      LocalPlayer player = Minecraft.getInstance().player;
      List<String> offeredTrinkets = new ArrayList<>();

      for (RoadTrinkets.Owned o : trade.mine().trinkets()) {
         offeredTrinkets.add(o.id());
      }

      Map<String, Integer> offeredFood = new HashMap<>();

      for (TradeRules.Food f : trade.mine().food()) {
         offeredFood.put(f.item(), f.count());
      }

      List<TradePage.TrinketRow> trinkets = new ArrayList<>();
      if (player != null) {
         RoadTrinkets.Collection col = RoadTrinkets.of(player);
         LootRules.Data data = LootRules.data();
         List<RoadTrinkets.Owned> sorted = new ArrayList<>(col.pieces());
         sorted.sort(Comparator.comparingInt(o -> isBlocked(col, data, o) != null ? 1 : 0));

         for (RoadTrinkets.Owned o : sorted) {
            TradePage.PieceMeta meta = metaOf(o);
            String blocked = isBlocked(col, data, o);
            trinkets.add(
               new TradePage.TrinketRow(
                  "t:" + o.id(),
                  o.id(),
                  meta.base(),
                  meta.rarity(),
                  meta.name(),
                  meta.rarityName(),
                  meta.order(),
                  TradePage.MarkKind.NONE,
                  null,
                  false,
                  null,
                  offeredTrinkets.contains(o.id()),
                  blocked
               )
            );
         }
      }

      List<TradePage.FoodRow> food = new ArrayList<>();
      Map<String, Integer> held = heldBasket(player);

      for (Entry<String, Integer> e : held.entrySet()) {
         String item = e.getKey();
         int count = e.getValue();
         if (count > 0) {
            TradePage.FoodMeta fm = look.food(item);
            food.add(
               new TradePage.FoodRow(
                  "f:" + item,
                  item,
                  fm.name(),
                  count,
                  fm.hunger(),
                  fm.saturation(),
                  fm.healing(),
                  TradePage.MarkKind.NONE,
                  0,
                  false,
                  count,
                  offeredFood.getOrDefault(item, 0)
               )
            );
         }
      }

      return new TradePage.PickerView(this.pickerTab != null ? this.pickerTab : "trinkets", this.pickerFirst, List.copyOf(trinkets), List.copyOf(food));
   }

   @Nullable
   private static String isBlocked(RoadTrinkets.Collection col, LootRules.Data data, RoadTrinkets.Owned o) {
      if (col.worn().containsValue(o.id())) {
         return "worn";
      } else {
         LootRules.Base base = LootRules.findBase(data, o.base());
         return !o.bound() && (base == null || !base.isBound()) ? null : "bound";
      }
   }

   private static Map<String, Integer> heldBasket(@Nullable LocalPlayer player) {
      Map<String, Integer> out = new LinkedHashMap<>();
      FarmStatePayload fsp = ClientFarming.state();
      FarmBasket basket = fsp != null ? fsp.asBasket() : (player != null ? (FarmBasket)player.getData(CloverAttachments.FARM_BASKET) : FarmBasket.EMPTY);

      for (FarmBasket.Slot slot : basket.slots()) {
         out.merge(slot.item(), slot.count(), Integer::sum);
      }

      return out;
   }

   private static List<Object> cancelArgs(String reason, String name) {
      return switch (reason) {
         case "range" -> {
            boolean party = ClientParties.named().stream().anyMatch(m -> m.name().equals(name));
            yield List.of(name, party ? 128 : 32);
         }
         case "them", "them_left", "disconnect", "death_them", "dimension_them", "combat_them", "cutscene_them", "task_them", "idle" -> List.of(name);
         default -> List.of();
      };
   }

   private static String labelWord(String id) {
      return id != null && !id.isEmpty() ? StatusLabelRules.word(id) : "";
   }

   private static TradePage.Lookup lookup() {
      return new TradePage.Lookup() {
         @Override
         public TradePage.PieceMeta piece(String id) {
            RoadTrinkets.Owned o = ClientTrades.piece(id);
            if (o == null && Minecraft.getInstance().player != null) {
               o = RoadTrinkets.of(Minecraft.getInstance().player).piece(id);
            }

            return o != null ? TradeTab.metaOf(o) : new TradePage.PieceMeta("quartz_ring", "common", id, TradeTab.LANG.tr("blockclover.loot.rarity.common"), 0);
         }

         @Override
         public TradePage.FoodMeta food(String item) {
            FarmCatalog.Item def = FarmCatalog.items().get(item);
            String name = TradeTab.LANG.tr("farming.blockclover.item." + item + ".name");
            return def == null ? new TradePage.FoodMeta(name, 0, 0.0F, 0.0F) : new TradePage.FoodMeta(name, def.hunger(), def.saturation(), def.healing());
         }
      };
   }

   private static TradePage.PieceMeta metaOf(RoadTrinkets.Owned o) {
      LootRules.Data data = LootRules.data();
      String name = LANG.tr(LootPopupRules.nameKey(data, o.base()));
      String rarityName = LANG.tr("blockclover.loot.rarity." + o.rarity());
      int order = Math.max(0, LootRules.rarityOrder(data, o.rarity()));
      return new TradePage.PieceMeta(o.base(), o.rarity(), name, rarityName, order);
   }

   @Nullable
   private TrinketCompare.Compare compareFor(TradePage.TrinketRow row, boolean withWorn) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player == null) {
         return null;
      } else {
         LootRules.Data data = LootRules.data();
         if (LootRules.findBase(data, row.base()) == null) {
            return null;
         } else {
            List<LootPopupRules.Item> worn = new ArrayList<>();
            if (withWorn) {
               RoadTrinkets.Collection col = RoadTrinkets.of(player);

               for (String slot : RoadTrinkets.SLOTS) {
                  RoadTrinkets.Owned o = col.piece(col.worn().get(slot));
                  if (o != null) {
                     worn.add(new LootPopupRules.Item(o.id(), o.base(), o.rarity()));
                  }
               }
            }

            TrinketCompare.Compare model = TrinketCompare.compare(
               data, LANG::tr, RoadTrinkets.wearer(player), worn, new LootPopupRules.Item(row.id(), row.base(), row.rarity())
            );
            return withWorn ? model : new TrinketCompare.Compare(model.state(), model.card(), null, List.of(), null, model.wornTag(), model.swapTitle());
         }
      }
   }

   public boolean mouseClick(int x, int y, Runnable onLeaveClose) {
      TradePage.RegionInfo hit = TradePage.regionAt(this.regions, x, y);
      String id = hit != null ? hit.id() : null;
      if (id != null && id.startsWith("trade.rail.")) {
         this.grabRail(id, y);
         return true;
      } else if (!this.leave || id != null && id.startsWith("trade.leave.")) {
         if (!this.allowPress(id, hit, x, y, false, false, false)) {
            return true;
         } else if (id != null && id.startsWith("trade.")) {
            this.dispatchClick(id, false, onLeaveClose);
            return true;
         } else {
            if (this.searchFocus || this.focus != null) {
               this.ownChange = true;
            }

            this.searchFocus = false;
            this.dropFocus();
            return false;
         }
      } else {
         return true;
      }
   }

   private void grabRail(String id, int py) {
      this.dragRail = id.substring("trade.rail.".length());
      ScrollRail rail = this.currentRail(this.dragRail);
      if (rail == null) {
         this.dragRail = null;
      } else {
         int first = "in".equals(this.dragRail) ? this.incomingFirst : ("players".equals(this.dragRail) ? this.playersFirst : this.pickerFirst);
         int[] thumb = rail.thumb(first);
         int localY = py - rail.y();
         this.dragGrab = thumb != null && localY >= thumb[0] && localY < thumb[0] + thumb[1] ? localY - thumb[0] : (thumb != null ? thumb[1] / 2 : 0);
         this.drag(py);
      }
   }

   public boolean drag(int py) {
      if (this.dragRail == null) {
         return false;
      } else {
         ScrollRail rail = this.currentRail(this.dragRail);
         if (rail == null) {
            return false;
         } else {
            int next = rail.firstAt(py, this.dragGrab);
            if ("in".equals(this.dragRail)) {
               this.incomingFirst = next;
            } else if ("players".equals(this.dragRail)) {
               this.playersFirst = next;
            } else {
               this.pickerFirst = next;
            }

            this.guard = TradePage.walked(this.guard);
            this.ownChange = true;
            return true;
         }
      }
   }

   public void letGo() {
      this.dragRail = null;
   }

   @Nullable
   private ScrollRail currentRail(String which) {
      TradePage.View v = this.buildView(0.0, Util.getMillis(), null, false, ClientTrades.trade(), ClientTrades.outcome());
      if ("in".equals(which) && v.mode() == TradePage.Mode.IDLE) {
         return TradePage.idleLayout(v, 318, 500).inRail();
      } else if ("players".equals(which) && v.mode() == TradePage.Mode.IDLE) {
         return TradePage.idleLayout(v, 318, 500).rail();
      } else {
         return "pick".equals(which) && v.picker() != null ? TradePage.pickerRail(v, 318) : null;
      }
   }

   public boolean wheel(int x, int y, int dir) {
      TradePage.View v = this.buildView(0.0, Util.getMillis(), null, false, ClientTrades.trade(), ClientTrades.outcome());
      if (v.mode() != TradePage.Mode.IDLE) {
         if (v.picker() != null && "trinkets".equals(v.picker().tab()) && x < 564) {
            this.pickerFirst = TradePage.pickerRail(v, 318).clamp(this.pickerFirst + dir);
            this.guard = TradePage.walked(this.guard);
            this.ownChange = true;
            return true;
         } else {
            return false;
         }
      } else {
         TradePage.IdleLayout D = TradePage.idleLayout(v, 318, 500);
         if (!v.incoming().isEmpty() && y < D.playersY()) {
            this.incomingFirst = D.inRail().clamp(this.incomingFirst + dir);
         } else {
            this.playersFirst = D.rail().clamp(this.playersFirst + dir);
         }

         this.guard = TradePage.walked(this.guard);
         this.ownChange = true;
         return true;
      }
   }

   public boolean swallowRecentTyping(KeyEvent event) {
      if (!this.typing() && !event.hasControlDown() && !event.hasAltDown()) {
         double now = nowSeconds();
         if (now - this.typedAt >= 0.5) {
            return false;
         } else {
            int code = event.key();
            boolean wordKey = code >= 65 && code <= 90 || code >= 48 && code <= 57 || code == 32 || code == 45 || code == 259;
            if (!wordKey) {
               return false;
            } else {
               this.typedAt = now;
               return true;
            }
         }
      } else {
         return false;
      }
   }

   public boolean recentEsc(KeyEvent event) {
      if (!event.isEscape()) {
         return false;
      } else {
         double now = nowSeconds();
         if (now - this.menuAt < 0.5) {
            this.menuAt = now;
            return true;
         } else {
            return false;
         }
      }
   }

   public boolean interceptMenuClose(boolean escape, boolean onTradeTab, boolean repeat, Runnable switchToTrade) {
      if (!this.openTrade()) {
         return false;
      } else {
         double now = nowSeconds();
         if (!(now - this.menuAt < 0.5) && !repeat) {
            this.menuAt = now;
            this.ownChange = true;
            if (this.leave) {
               this.stay();
               return true;
            } else if (escape && onTradeTab && this.pickerTab != null) {
               this.pickerTab = null;
               if (this.focus != null) {
                  this.focus = "trade.add";
               }

               StatSheetSounds.play("click");
               return true;
            } else {
               switchToTrade.run();
               this.askLeave();
               StatSheetSounds.play("click");
               return true;
            }
         } else {
            this.menuAt = now;
            return true;
         }
      }
   }

   public boolean key(KeyEvent event, boolean menuKey, Runnable onLeaveClose) {
      if (!event.hasControlDown() && !event.hasAltDown()) {
         boolean repeat = CloverPressGate.repeating(event);
         double now = nowSeconds();
         int code = event.key();
         if (this.openTrade() && this.leave) {
            if (menuKey) {
               if (!(now - this.menuAt < 0.5) && !repeat) {
                  this.menuAt = now;
                  this.ownChange = true;
                  this.stay();
                  StatSheetSounds.play("click");
                  return true;
               } else {
                  this.menuAt = now;
                  return true;
               }
            } else {
               return this.focusKey(code, repeat, onLeaveClose);
            }
         } else if (!this.searchFocus || this.openTrade() || ClientTrades.outcome() != null) {
            return this.focusKey(code, repeat, onLeaveClose);
         } else if (code == 264) {
            this.searchFocus = false;
            this.ownChange = true;
            return this.focusKey(code, repeat, onLeaveClose);
         } else if (code == 256 || code == 257 || code == 335) {
            this.typedAt = Double.NEGATIVE_INFINITY;
            if (code == 256) {
               this.menuAt = now;
            }

            this.searchFocus = false;
            this.ownChange = true;
            return true;
         } else if (code == 259) {
            this.typedAt = now;
            if (!this.search.isEmpty()) {
               this.search = this.search.substring(0, this.search.length() - 1);
               this.ownChange = true;
            }

            this.playersFirst = 0;
            return true;
         } else {
            return code != 258;
         }
      } else {
         return false;
      }
   }

   public boolean typed(CharacterEvent event) {
      double now = nowSeconds();
      String ch = event.codepointAsString();
      if (!this.typing() && now - this.typedAt < 0.5 && ch.length() == 1) {
         this.typedAt = now;
         return true;
      } else if (this.searchFocus && !this.openTrade() && ClientTrades.outcome() == null) {
         this.typedAt = now;
         if (ch.length() == 1 && ch.matches("[A-Za-z0-9_]") && this.search.length() < 16) {
            this.search = this.search + ch;
            this.playersFirst = 0;
            this.ownChange = true;
         }

         return true;
      } else {
         return false;
      }
   }

   private boolean focusKey(int code, boolean repeat, Runnable onLeaveClose) {
      String dir = switch (code) {
         case 262 -> "right";
         case 263 -> "left";
         case 264 -> "down";
         case 265 -> "up";
         default -> null;
      };
      if (dir != null) {
         String next = TradePage.moveFocus(this.regions, this.focus, dir);
         this.cancelArmAt = Double.NEGATIVE_INFINITY;
         this.guard = TradePage.walked(this.guard);
         boolean atBar = this.isBar(this.focus);
         boolean nextBar = this.isBar(next);
         boolean end = this.focus != null && ("up".equals(dir) || "down".equals(dir)) && (next == null || nextBar && !atBar);
         int beforeScroll = this.playersFirst * 10000 + this.incomingFirst * 100 + this.pickerFirst;
         if (end
            && this.focusAt != null
            && this.wheel((int)this.focusAt[0], (int)this.focusAt[1], "up".equals(dir) ? -1 : 1)
            && this.playersFirst * 10000 + this.incomingFirst * 100 + this.pickerFirst != beforeScroll) {
            this.focusSeek = true;
            this.ownChange = true;
            StatSheetSounds.play("click");
         } else if (next != null) {
            this.focus = next;
            this.ownChange = true;
            StatSheetSounds.play("click");
         }

         return true;
      } else if (this.focus == null) {
         return false;
      } else if (code == 257 || code == 335 || code == 32) {
         Matcher m = FOOD_FOCUS.matcher(this.focus);
         if (m.matches() && this.focus.equals("trade.pick.f." + m.group(1))) {
            return this.stepFocusedFood(1, repeat);
         } else {
            if (this.allowPress(this.focus, this.findRegion(this.focus), 0, 0, true, repeat, false)) {
               this.dispatchClick(this.focus, true, onLeaveClose);
            }

            return true;
         }
      } else if (code == 259 || code == 45 || code == 333) {
         Matcher m = FOOD_FOCUS.matcher(this.focus);
         if (m.matches()) {
            return this.stepFocusedFood(-1, repeat);
         } else {
            String target = this.focus.startsWith("trade.req.") ? "trade.req.deny." + this.focus.substring(this.focus.lastIndexOf(46) + 1) : this.focus;
            boolean removable = this.focus.startsWith("trade.mine.t.")
               || this.focus.startsWith("trade.req.")
               || "trade.ask.withdraw".equals(this.focus)
               || this.focus.startsWith("trade.pick.t.") && this.isOfferedTrinket(this.focus.substring("trade.pick.t.".length()));
            if (removable && this.allowPress(target, this.findRegion(target), 0, 0, true, repeat, false)) {
               this.dispatchClick(target, true, onLeaveClose);
            }

            return true;
         }
      } else {
         return code != 61 && code != 334 ? false : this.stepFocusedFood(1, repeat);
      }
   }

   private boolean stepFocusedFood(int delta, boolean repeat) {
      if (this.focus == null) {
         return false;
      } else {
         Matcher m = FOOD_FOCUS.matcher(this.focus);
         if (!m.matches()) {
            return false;
         } else if (!this.canEdit()) {
            return true;
         } else if (!this.allowPress(this.focus, this.findRegion(this.focus), 0, 0, true, repeat, true)) {
            return true;
         } else {
            String item = m.group(1);
            this.cancelArmAt = Double.NEGATIVE_INFINITY;
            this.queueFoodStep(item, delta);
            return true;
         }
      }
   }

   private void queueFoodStep(String item, int delta) {
      TradePayloads.TradeView trade = ClientTrades.trade();
      if (trade != null && !trade.confirm() && !trade.mine().locked()) {
         int heldMax = heldBasket(Minecraft.getInstance().player).getOrDefault(item, 0);
         int base = pendingFood.getOrDefault(item, this.offeredFoodCount(item));
         int target = Math.max(0, Math.min(heldMax, base + delta));
         if (target != base) {
            pendingFood.put(item, target);
            if (pendingFoodVersion != trade.version()) {
               pendingFoodVersion = trade.version();
               ClientTrades.act(TradePayloads.Action.SET_FOOD, item, target);
            }

            StatSheetSounds.play("click");
         }
      }
   }

   private boolean allowPress(@Nullable String id, @Nullable TradePage.RegionInfo info, int x, int y, boolean keys, boolean held, boolean step) {
      int px = keys ? (info != null ? info.rect().x() + info.rect().w() / 2 : (this.focusAt != null ? (int)this.focusAt[0] : -1)) : x;
      int py = keys ? (info != null ? info.rect().y() + info.rect().h() / 2 : (this.focusAt != null ? (int)this.focusAt[1] : -1)) : y;
      TradePage.PressOutcome res = TradePage.takePress(this.guard, new TradePage.Press(id, info, px, py, keys, held, step), nowSeconds());
      this.guard = res.guard();
      if (!res.allowed()) {
         this.ownChange = false;
         if ("moved".equals(res.why())) {
            CloverStatSheetScreen.refused(LANG.tr("blockclover.screen.trade." + (this.openTrade() ? "error.stale" : "error.list_moved")));
         }

         return false;
      } else {
         return true;
      }
   }

   private void dispatchClick(String id, boolean byKey, Runnable onLeaveClose) {
      this.typedAt = Double.NEGATIVE_INFINITY;
      boolean wantSearch = "trade.search".equals(id);
      if (this.searchFocus != wantSearch) {
         this.searchFocus = wantSearch;
         this.ownChange = true;
      }

      if (!byKey && this.focus != null) {
         this.dropFocus();
         this.ownChange = true;
      }

      if (!"trade.cancel".equals(id) && this.cancelArmAt != Double.NEGATIVE_INFINITY) {
         this.cancelArmAt = Double.NEGATIVE_INFINITY;
         this.ownChange = true;
      }

      if (!"trade.yule.amount".equals(id) && this.yuleEdit != null) {
         this.yuleEdit = null;
         this.ownChange = true;
      }

      if ("trade.leave.stay".equals(id)) {
         this.ownChange = true;
         this.stay();
         StatSheetSounds.play("click");
      } else if ("trade.leave.go".equals(id)) {
         this.ownChange = true;
         this.leave = false;
         this.closingViaLeave = true;
         this.dropFocus();
         ClientTrades.menuClosed();
         onLeaveClose.run();
      } else if ("trade.ask.withdraw".equals(id)) {
         ClientTrades.request(TradePayloads.Action.WITHDRAW, null);
         StatSheetSounds.play("click");
      } else if (id.startsWith("trade.ask.")) {
         UUID target = parseUuid(id.substring("trade.ask.".length()));
         if (target != null) {
            ClientTrades.request(TradePayloads.Action.REQUEST, target);
            StatSheetSounds.play("click");
         }
      } else if (id.startsWith("trade.req.accept.")) {
         UUID target = parseUuid(id.substring("trade.req.accept.".length()));
         if (target != null) {
            this.ownChange = true;
            answered.put(target, Boolean.TRUE);
            trackedIncoming.remove(target);
            CloverStatSheetScreen.clearTradeNotice();
            ClientTrades.request(TradePayloads.Action.ACCEPT_REQUEST, target);
            StatSheetSounds.play("click");
         }
      } else if (id.startsWith("trade.req.deny.")) {
         UUID target = parseUuid(id.substring("trade.req.deny.".length()));
         if (target != null) {
            this.ownChange = true;
            answered.put(target, Boolean.FALSE);
            trackedIncoming.remove(target);
            CloverStatSheetScreen.clearTradeNotice();
            ClientTrades.request(TradePayloads.Action.DENY_REQUEST, target);
            StatSheetSounds.play("click");
         }
      } else if ("trade.cancel".equals(id)) {
         this.ownChange = true;
         double now = nowSeconds();
         if (now - this.cancelArmAt >= 0.0 && now - this.cancelArmAt < 4.0) {
            this.cancelArmAt = Double.NEGATIVE_INFINITY;
            ClientTrades.act(TradePayloads.Action.CANCEL, "", 0L);
            StatSheetSounds.play("refused");
         } else {
            this.cancelArmAt = now;
            StatSheetSounds.play("click");
         }
      } else if ("trade.close".equals(id)) {
         this.ownChange = true;
         ClientTrades.dismiss();
         doneMine = null;
         doneTheirs = null;
         unseenOutcome = false;
         this.dropFocus();
         StatSheetSounds.play("click");
      } else if ("trade.add".equals(id)) {
         this.ownChange = true;
         if (this.pickerTab != null) {
            this.pickerTab = null;
         } else {
            this.pickerTab = "trinkets";
            this.pickerFirst = 0;
            if (byKey) {
               this.focusSeek = true;
               this.focusAt = null;
            }
         }

         StatSheetSounds.play("click");
      } else if (id.startsWith("trade.pick.tab.")) {
         this.ownChange = true;
         this.pickerTab = id.substring("trade.pick.tab.".length());
         this.pickerFirst = 0;
         StatSheetSounds.play("click");
      } else if (id.startsWith("trade.pick.t.")) {
         String pieceId = id.substring("trade.pick.t.".length());
         ClientTrades.act(this.isOfferedTrinket(pieceId) ? TradePayloads.Action.REMOVE_TRINKET : TradePayloads.Action.ADD_TRINKET, pieceId, 0L);
         StatSheetSounds.play("click");
      } else if (id.startsWith("trade.pick.f.plus.") || id.startsWith("trade.pick.f.minus.")) {
         boolean up = id.startsWith("trade.pick.f.plus.");
         String item = id.substring((up ? "trade.pick.f.plus." : "trade.pick.f.minus.").length());
         this.queueFoodStep(item, up ? 1 : -1);
      } else if (id.startsWith("trade.mine.t.") && this.canEdit()) {
         String pieceId = id.substring("trade.mine.t.".length());
         if (this.isOfferedTrinket(pieceId)) {
            ClientTrades.act(TradePayloads.Action.REMOVE_TRINKET, pieceId, 0L);
            StatSheetSounds.play("click");
         }
      } else if (id.startsWith("trade.mine.f.") && this.canEdit()) {
         String item = id.substring("trade.mine.f.".length());
         if (heldBasket(Minecraft.getInstance().player).getOrDefault(item, 0) > 0) {
            this.ownChange = true;
            this.pickerTab = "food";
            this.pickerFirst = 0;
            if (byKey) {
               this.focus = "trade.pick.f." + item;
            }

            StatSheetSounds.play("click");
         }
      } else if ("trade.lock".equals(id)) {
         ClientTrades.act(TradePayloads.Action.LOCK, "", 0L);
         StatSheetSounds.play("click");
      } else if ("trade.unlock".equals(id)) {
         ClientTrades.act(TradePayloads.Action.UNLOCK, "", 0L);
         StatSheetSounds.play("click");
      } else if ("trade.accept".equals(id)) {
         TradePayloads.TradeView trade = ClientTrades.trade();
         if (trade != null && trade.confirm() && this.confirmSeenAtMs > 0L && Util.getMillis() - this.confirmSeenAtMs >= 1000L) {
            ClientTrades.act(TradePayloads.Action.ACCEPT, "", 0L);
            StatSheetSounds.play("click");
         }
      }
   }

   private void askLeave() {
      this.leave = true;
      this.pickerTab = null;
      this.yuleEdit = null;
      this.cancelArmAt = Double.NEGATIVE_INFINITY;
      this.focus = "trade.leave.stay";
      this.focusAt = null;
   }

   private void stay() {
      this.leave = false;
      this.dropFocus();
   }

   private void dropFocus() {
      this.focus = null;
      this.focusAt = null;
   }

   private void settleFocus() {
      if (this.focus != null) {
         List<TradePage.RegionInfo> regs = new ArrayList<>();
         TradePage.RegionInfo now = null;

         for (TradePage.RegionInfo r : this.regions) {
            if (r.focusable()) {
               regs.add(r);
               if (!this.focusSeek && r.id().equals(this.focus)) {
                  now = r;
               }
            }
         }

         this.focusSeek = false;
         if (now != null) {
            this.focusAt = centre(now.rect());
         } else {
            if (this.focus != null) {
               String rowId = PICK_STEP.matcher(this.focus).replaceFirst("$1.");

               for (TradePage.RegionInfo rx : regs) {
                  if (rx.id().equals(rowId)) {
                     this.focus = rx.id();
                     this.focusAt = centre(rx.rect());
                     return;
                  }
               }
            }

            if (regs.isEmpty()) {
               this.focus = null;
            } else if (this.focusAt == null) {
               this.focus = TradePage.moveFocus(this.regions, null, "down");
               TradePage.RegionInfo f = this.findRegion(this.focus);
               this.focusAt = f != null ? centre(f.rect()) : null;
            } else {
               TradePage.RegionInfo best = regs.getFirst();
               double bestDist = Double.POSITIVE_INFINITY;

               for (TradePage.RegionInfo rxx : regs) {
                  double[] c = centre(rxx.rect());
                  double d = Math.abs(c[0] - this.focusAt[0]) + Math.abs(c[1] - this.focusAt[1]);
                  if (d < bestDist) {
                     bestDist = d;
                     best = rxx;
                  }
               }

               this.focus = best.id();
               this.focusAt = centre(best.rect());
            }
         }
      }
   }

   private static double[] centre(StatSheetLayout.Region r) {
      return new double[]{r.x() + r.w() / 2.0, r.y() + r.h() / 2.0};
   }

   @Nullable
   private TradePage.RegionInfo findRegion(@Nullable String id) {
      if (id == null) {
         return null;
      } else {
         for (TradePage.RegionInfo r : this.regions) {
            if (r.id().equals(id)) {
               return r;
            }
         }

         return null;
      }
   }

   private boolean isBar(@Nullable String id) {
      TradePage.RegionInfo r = this.findRegion(id);
      return r != null && r.bar();
   }

   private boolean canEdit() {
      TradePayloads.TradeView trade = ClientTrades.trade();
      return trade != null && !trade.confirm() && !trade.mine().locked();
   }

   private boolean isOfferedTrinket(String id) {
      TradePayloads.TradeView trade = ClientTrades.trade();
      if (trade == null) {
         return false;
      } else {
         for (RoadTrinkets.Owned o : trade.mine().trinkets()) {
            if (o.id().equals(id)) {
               return true;
            }
         }

         return false;
      }
   }

   private int offeredFoodCount(String item) {
      TradePayloads.TradeView trade = ClientTrades.trade();
      if (trade == null) {
         return 0;
      } else {
         for (TradeRules.Food f : trade.mine().food()) {
            if (f.item().equals(item)) {
               return f.count();
            }
         }

         return 0;
      }
   }

   @Nullable
   private static UUID parseUuid(String s) {
      try {
         return UUID.fromString(s);
      } catch (IllegalArgumentException var2) {
         return null;
      }
   }

   private record TrackedRequest(TradePayloads.RequestView row, long expiredAtMs) {
   }
}
