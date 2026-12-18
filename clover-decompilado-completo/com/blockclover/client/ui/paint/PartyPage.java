package com.blockclover.client.ui.paint;

import com.blockclover.party.PartyPayloads;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import org.jspecify.annotations.Nullable;

public final class PartyPage {
   private static final String K = "blockclover.screen.stats.party.";
   public static final int INVITE_SECONDS = 60;
   private static final int NAME_MAX = 16;
   private static final int ROW = 22;
   private static final int STEP = 24;
   private static final int LIST_X = 318;
   private static final int LIST_W = 262;
   private static final int SIDE_X = 588;
   private static final int SIDE_W = 230;
   static final int LIST = 0;
   static final int SEATS = 1;
   static final int INVITES = 2;
   static final int BLOCKED = 3;
   private static final String[] CROWN = new String[]{"l..h..l", "bl.b.lb", "bbbbbbb", "ddddddd"};
   private static final String[] LENS = new String[]{".bbb...", "b...b..", "b...b..", "b...b..", ".bbb...", "....bb.", ".....bb"};
   private final CloverTexelSurface s;
   private final StatSheetLayout.Lang L;
   private final StatSheetPaint.Pal P;
   private final PartyPage.Ui ui;
   private final PartyPage.View v;
   private final String hover;
   private final List<StatSheetLayout.Region> regions;
   private final int col;

   @Nullable
   private static PartyPage.Invite inviteOf(PartyPage.View v, String id) {
      return v.invites.stream().filter(i -> i.id().equals(id)).findFirst().orElse(null);
   }

   @Nullable
   private static String inviteBar(PartyPage.View v) {
      if (v.inParty() && !v.isLeader()) {
         return "help_member";
      } else if (v.members.size() >= v.size) {
         return "help_full";
      } else {
         return v.invites.stream().filter(i -> !i.incoming()).count() >= 6L ? "help_out" : null;
      }
   }

   private static PartyPage.Status status(PartyPage.View v, PartyPage.Row row) {
      if (v.blocked.stream().anyMatch(b -> b.id().equals(row.id()))) {
         return PartyPage.Status.BLOCKED;
      } else if (v.members.stream().anyMatch(m -> m.id().equals(row.id()))) {
         return PartyPage.Status.YOURS;
      } else {
         PartyPage.Invite inv = inviteOf(v, row.id());
         if (inv != null) {
            return inv.incoming() ? PartyPage.Status.INVITING : PartyPage.Status.INVITED;
         } else {
            return row.party() > 0 ? PartyPage.Status.PARTY : PartyPage.Status.FREE;
         }
      }
   }

   @Nullable
   private static PartyPayloads.Action action(PartyPage.View v, PartyPage.Row row) {
      return switch (status(v, row)) {
         case FREE -> inviteBar(v) == null ? PartyPayloads.Action.INVITE : null;
         case PARTY, YOURS -> null;
         case INVITED -> PartyPayloads.Action.CANCEL;
         case INVITING -> PartyPayloads.Action.ACCEPT;
         case BLOCKED -> PartyPayloads.Action.UNBLOCK;
      };
   }

   private static List<PartyPage.Row> shownRoster(PartyPage.View v, String query) {
      String q = query.toLowerCase(Locale.ROOT);
      return v.roster
         .stream()
         .filter(r -> r.name().toLowerCase(Locale.ROOT).contains(q))
         .sorted(Comparator.comparing(r -> r.name().toLowerCase(Locale.ROOT)))
         .toList();
   }

   @Nullable
   static PartyPage.Seat pickedSeat(PartyPage.Ui ui, PartyPage.View v) {
      return v.members
         .stream()
         .filter(m -> m.id().equals(ui.pick[1]))
         .findFirst()
         .orElseGet(() -> v.members.stream().filter(m -> !m.id().equals(v.self)).findFirst().orElse(null));
   }

   @Nullable
   static PartyPage.Seat pickedMember(PartyPage.Ui ui, PartyPage.View v) {
      PartyPage.Seat m = pickedSeat(ui, v);
      return m != null && !m.id().equals(v.self) ? m : null;
   }

   private static List<String> picks(PartyPage.Ui ui, PartyPage.View v, int col) {
      return switch (col) {
         case 1 -> v.members.stream().map(PartyPage.Seat::id).toList();
         case 2 -> v.invites.stream().map(PartyPage.Invite::key).toList();
         default -> shownRoster(v, ui.query).stream().map(PartyPage.Row::id).toList();
      };
   }

   static int focusCol(PartyPage.Ui ui, PartyPage.View v) {
      if (ui.col != 0 && picks(ui, v, ui.col).isEmpty()) {
         ui.col = 0;
      }

      if (ui.col == 2) {
         List<String> all = picks(ui, v, 2);
         if (ui.pick[2] == null || !all.contains(ui.pick[2])) {
            ui.pick[2] = all.get(Math.min(ui.inviteAt, all.size() - 1));
         }

         ui.inviteAt = all.indexOf(ui.pick[2]);
      }

      return ui.col;
   }

   private static String clip(String name, int room) {
      String n = name;

      while (n.length() > 1 && CloverTexelSurface.measure(n.equals(name) ? n : n + "..", "text", null, 1) > room) {
         n = n.substring(0, n.length() - 1);
      }

      return n.equals(name) ? n : n + "..";
   }

   public static void paintCrown(CloverTexelSurface s, int x, int y, StatSheetPaint.Pal P) {
      s.sprite(x, y, CROWN, P.gold.palette(null));
   }

   public static void paintFaceFrame(CloverTexelSurface s, int x, int y, StatSheetPaint.Pal P) {
      s.rect(x, y, 18, 18, P.ink);
      s.rect(x + 1, y + 1, 16, 16, P.band);
   }

   private PartyPage(
      CloverTexelSurface s, StatSheetLayout.Lang L, StatSheetPaint.Pal P, PartyPage.State state, @Nullable String hover, List<StatSheetLayout.Region> regions
   ) {
      this.s = s;
      this.L = L;
      this.P = P;
      this.ui = state.ui;
      this.v = state.view;
      this.hover = hover == null ? "" : hover;
      this.regions = regions;
      this.col = focusCol(this.ui, this.v);
   }

   private String say(String key, Object... args) {
      return this.L.tr("blockclover.screen.stats.party." + key, args);
   }

   private int txt(String text, int x, int y, int colour) {
      return this.s.type(text, x, y, CloverTexelSurface.Text.of("text").colour(colour).shadow(this.P.textShadow));
   }

   private int micro(String text, int x, int y, int colour) {
      return this.s.type(text, x, y, CloverTexelSurface.Text.of("micro").colour(colour).tracking(1));
   }

   private int microRight(String text, int x, int y, int colour) {
      return this.s.type(text, x, y, CloverTexelSurface.Text.of("micro").colour(colour).tracking(1).align(CloverTexelSurface.Align.RIGHT));
   }

   private void region(String id, int x, int y, int w, int h) {
      this.regions.add(new StatSheetLayout.Region(id, x, y, w, h));
   }

   private void face(String id, int x, int y, boolean dim) {
      paintFaceFrame(this.s, x, y, this.P);
      this.ui.faces.add(new PartyPage.Face(id, x, y, dim));
   }

   private void rowBody(int x, int y, int w, boolean on, boolean hov, boolean focus) {
      StatSheetPaint.band(this.s, x, y, w, 22, this.P, on && focus);
      if (hov) {
         this.s.rect(x + 1, y + 2, w - 2, 18, this.P.rowHover);
      }

      if (on) {
         this.s.rect(x + 1, y + 3, 2, 16, this.P.gold.l());
      }
   }

   private void btn(String id, String label, int x, int y, int w, String kind, int h) {
      boolean hov = this.hover.equals(id);
      String state = !hov ? kind : (kind.equals("primary") ? "primaryHover" : (kind.equals("idle") ? "hover" : kind));
      StatSheetPaint.button(this.s, x, y, w, h, this.P, state, this.say(label), "micro");
      if (!kind.equals("off")) {
         this.region(id, x, y, w, h);
      }
   }

   private <T> void list(int key, int x, int y, int w, int n, List<T> items, PartyPage.RowPainter<T> row) {
      int h = n * 24 - 2;
      List<ScrollRail.Row> rows = new ArrayList<>(items.size());

      for (int i = 0; i < items.size(); i++) {
         rows.add(new ScrollRail.Row(y + i * 24, 22));
      }

      ScrollRail rail = new ScrollRail(x + w - 3, y, h, rows);
      int first = this.ui.first[key] = rail.clamp(this.ui.first[key]);
      this.ui.zones.add(new PartyPage.Zone(key, x, y, w, h, rail));
      int rw = rail.thumb(first) != null ? w - 5 : w;

      for (int i = first; i < rail.end(first); i++) {
         row.paint(items.get(i), x, rows.get(i).top() - rail.shift(first), rw);
      }

      rail.paint(this.s, this.P, first);
   }

   private void emptyBox(int x, int y, int w, String head, String line) {
      StatSheetPaint.band(this.s, x, y, w, 76, this.P, true);
      this.s.type(this.say(head), x + 12, y + 11, CloverTexelSurface.Text.of("display").colour(this.P.head).tracking(1).shadow(this.P.ink));
      List<String> lines = StatSheetPaint.wrapWords(line, "text", w - 24, null);

      for (int i = 0; i < lines.size(); i++) {
         this.txt(lines.get(i), x + 12, y + 34 + i * 11, this.P.textDim);
      }
   }

   private void rosterRow(PartyPage.Row r, int x, int y, int w) {
      PartyPage.Status st = status(this.v, r);
      PartyPayloads.Action action = action(this.v, r);
      boolean hov = this.hover.equals("party.row." + r.id()) || this.hover.equals("party.act." + r.id()) || this.hover.equals("party.block." + r.id());
      boolean on = r.id().equals(this.ui.pick[0]);
      this.rowBody(x, y, w, on, hov, this.col == 0);
      this.region("party.row." + r.id(), x, y, w, 22);
      this.face(r.id(), x + 5, y + 2, st == PartyPage.Status.BLOCKED);
      this.txt(r.name(), x + 28, y + 4, !on && !hov ? this.P.text : this.P.hi);
      int lw = this.micro(this.say("level", r.level()), x + 28, y + 14, this.P.textMute);
      PartyPage.Invite inv = inviteOf(this.v, r.id());

      String text = switch (st) {
         case FREE -> this.say("free");
         case PARTY -> this.say("in_party", r.party(), this.v.size);
         case YOURS -> this.say("yours");
         case INVITED -> this.say("invited", Objects.requireNonNull(inv).seconds());
         case INVITING -> this.say("inviting", Objects.requireNonNull(inv).seconds());
         case BLOCKED -> this.say("is_blocked");
      };

      this.micro(text, x + 28 + lw + 6, y + 14, switch (st) {
         case FREE -> action != null ? this.P.up : this.P.textDim;
         case PARTY -> this.P.textDim;
         case YOURS, INVITING -> this.P.head;
         case INVITED -> this.P.hi;
         case BLOCKED -> this.P.down;
      });
      int bx = x + w - 56;
      if (action != null) {
         this.btn("party.act." + r.id(), action.name().toLowerCase(Locale.ROOT), bx, y + 4, 52, action == PartyPayloads.Action.ACCEPT ? "primary" : "idle", 14);
      }

      if ((hov || on) && st != PartyPage.Status.BLOCKED && st != PartyPage.Status.YOURS) {
         this.btn("party.block." + r.id(), "block", bx - 43, y + 4, 40, "idle", 14);
      }
   }

   private void seatRow(@Nullable PartyPage.Seat m, int x, int y, int w) {
      if (m == null) {
         StatSheetPaint.band(this.s, x, y, w, 22, this.P, false);

         for (int k = 0; k < 18; k += 2) {
            for (int[] c : new int[][]{{k, 0}, {17 - k, 17}, {0, 17 - k}, {17, k}}) {
               this.s.px(x + 5 + c[0], y + 2 + c[1], this.P.goldDim.d());
            }
         }

         this.micro(this.say("seat"), x + 28, y + 9, this.P.textMute);
      } else {
         boolean lead = m.id().equals(this.v.leader);
         boolean focus = this.col == 1;
         String id = "party.seat." + m.id();
         PartyPage.Seat picked = pickedSeat(this.ui, this.v);
         boolean on = (focus || this.v.isLeader()) && m.equals(picked);
         boolean hov = this.hover.equals(id);
         this.rowBody(x, y, w, on, hov, focus);
         this.region(id, x, y, w, 22);
         this.face(m.id(), x + 5, y + 2, !m.online());
         if (lead) {
            paintCrown(this.s, x + 28, y + 5, this.P);
         }

         this.txt(m.name(), x + (lead ? 38 : 28), y + 4, !on && !hov ? this.P.text : this.P.hi);
         int lw = !m.online()
            ? this.micro(this.say("offline"), x + 28, y + 14, this.P.down)
            : (m.level() == null ? -6 : this.micro(this.say("level", m.level()), x + 28, y + 14, this.P.textMute));
         this.micro(this.say(lead ? "leader" : "member"), x + 28 + lw + 6, y + 14, lead ? this.P.head : this.P.textDim);
         if (m.id().equals(this.v.self)) {
            this.microRight(this.say("you"), x + w - 6, y + 9, this.P.hi);
         }
      }
   }

   private void inviteRow(PartyPage.Invite i, int x, int y, int w) {
      String key = i.key();
      boolean on = key.equals(this.ui.pick[2]) && this.col == 2;
      boolean hov = this.hover.startsWith("party.inv.") && this.hover.endsWith("." + key);
      this.rowBody(x, y, w, on, hov, on);
      this.region("party.inv.pick." + key, x, y, w, 22);
      this.face(i.id(), x + 5, y + 2, false);
      this.txt(i.name(), x + 28, y + 4, !on && !hov ? this.P.text : this.P.hi);
      int tw = this.micro(this.say(i.incoming() ? "in" : "out"), x + 28, y + 14, i.incoming() ? this.P.head : this.P.textDim);
      boolean low = i.left() <= 15.0;
      StatSheetPaint.bar(this.s, x + 28 + tw + 5, y + 14, 56, 5, i.left() / 60.0, low ? this.P.bad : this.P.xp, this.P, 0, 1, false, 0.0, null);
      this.micro(this.say("left", i.seconds()), x + 28 + tw + 65, y + 14, low ? this.P.down : this.P.textDim);
      if (i.incoming()) {
         this.btn("party.inv.accept." + key, "accept", x + w - 86, y + 4, 46, "primary", 14);
         this.btn("party.inv.deny." + key, "deny", x + w - 38, y + 4, 34, "idle", 14);
      } else {
         this.btn("party.inv.cancel." + key, "cancel", x + w - 50, y + 4, 46, "idle", 14);
      }
   }

   private void blockedRow(PartyPage.Blocked b, int x, int y, int w) {
      this.rowBody(x, y, w, false, false, false);
      this.face(b.id(), x + 5, y + 2, true);
      this.txt(b.name(), x + 28, y + 8, this.P.textDim);
      this.btn("party.unblock." + b.id(), "unblock", x + w - 56, y + 4, 52, "idle", 14);
   }

   public static void paint(
      CloverTexelSurface s, StatSheetLayout.Lang L, StatSheetPaint.Pal P, PartyPage.State state, @Nullable String hover, List<StatSheetLayout.Region> regions
   ) {
      PartyPage.Ui ui = state.ui;
      ui.zones.clear();
      ui.faces.clear();
      if (!state.view.inParty()) {
         ui.confirm = null;
      }

      new PartyPage(s, L, P, state, hover, regions).paint(state.caret);
   }

   private void paint(boolean caret) {
      int x = 318;
      int w = 262;
      List<PartyPage.Row> rows = shownRoster(this.v, this.ui.query);
      boolean solo = this.v.roster.isEmpty();
      boolean query = !this.ui.query.isEmpty();
      StatSheetPaint.rule(
         this.s,
         x + 2,
         50,
         w - 4,
         this.say("online"),
         this.P,
         query ? this.say("of", rows.size(), this.v.roster.size()) : this.say("count", this.v.roster.size()),
         null
      );
      StatSheetPaint.well(this.s, x, 63, w, 15, this.P, this.P.well);
      if (this.ui.focus) {
         this.s.hline(x, 63, w, this.P.gold.b());
         this.s.hline(x, 77, w, this.P.gold.d());
         this.s.vline(x, 63, 15, this.P.gold.b());
         this.s.vline(x + w - 1, 63, 15, this.P.gold.d());
      }

      this.s.sprite(x + 5, 67, LENS, Map.of('b', this.ui.focus ? this.P.gold.l() : this.P.goldDim.l()));
      int qw = 0;
      if (query) {
         qw = this.txt(this.ui.query, x + 17, 67, this.P.hi) + 1;
      } else {
         this.micro(this.say("search"), x + 17, 68, this.P.textMute);
      }

      if (caret) {
         this.s.vline(x + 17 + qw, 66, 9, this.P.hi);
      }

      if (query) {
         int cw = this.microRight(this.say("clear"), x + w - 5, 68, this.P.textMute);
         StatSheetPaint.keycap(this.s, x + w - 5 - cw - 4 - 21, 66, "ESC", this.P);
      } else if (!this.ui.focus && !solo) {
         StatSheetPaint.keycap(this.s, x + w - 14, 66, "/", this.P);
      }

      if (!solo) {
         this.region("party.search", x, 63, w, 15);
      }

      if (solo) {
         this.emptyBox(x, 82, w, "solo_head", this.say("solo"));
      } else if (rows.isEmpty()) {
         this.emptyBox(x, 82, w, "no_match_head", this.say("no_match", this.ui.query));
      } else {
         this.list(0, x, 82, w, 14, rows, this::rosterRow);
      }

      int sx = 588;
      int sw = 230;
      int n = this.v.members.size();
      StatSheetPaint.rule(
         this.s, sx + 2, 50, sw - 4, this.say("party"), this.P, this.say(n >= this.v.size ? "full" : "seats", n, this.v.size), n > 0 ? this.P.head : null
      );
      if (n == 0) {
         this.emptyBox(sx, 63, sw, "no_party_head", this.say("no_party"));
      } else {
         List<PartyPage.Seat> seats = new ArrayList<>(this.v.members);
         seats.addAll(Collections.nCopies(Math.max(0, this.v.size - n), null));
         this.list(1, sx, 63, sw, 4, seats, this::seatRow);
         this.paintButtons(sx, 161, sw);
      }

      int in = (int)this.v.invites.stream().filter(PartyPage.Invite::incoming).count();
      StatSheetPaint.rule(
         this.s,
         sx + 2,
         184,
         sw - 4,
         this.say("invites"),
         this.P,
         this.v.invites.isEmpty() ? null : this.say("in_out", in, this.v.invites.size() - in),
         in > 0 ? this.P.head : null
      );
      if (!this.v.invites.isEmpty()) {
         this.list(2, sx, 197, sw, 4, this.v.invites, this::inviteRow);
      } else {
         this.s.type(this.say("no_invites"), sx + 4, 201, CloverTexelSurface.Text.of("text").colour(this.P.textMute));
      }

      StatSheetPaint.rule(
         this.s, sx + 2, 299, sw - 4, this.say("blocked"), this.P, this.v.blocked.isEmpty() ? null : String.valueOf(this.v.blocked.size()), null
      );
      if (!this.v.blocked.isEmpty()) {
         this.list(3, sx, 312, sw, 4, this.v.blocked, this::blockedRow);
      } else {
         this.s.type(this.say("no_blocked"), sx + 4, 316, CloverTexelSurface.Text.of("text").colour(this.P.textMute));
      }
   }

   private void paintButtons(int sx, int y, int sw) {
      PartyPage.Confirm ask = this.ui.confirm;
      if (ask != null) {
         StatSheetPaint.band(this.s, sx, y - 2, sw, 19, this.P, true);
         String text = "ask_" + ask.action().name().toLowerCase(Locale.ROOT);
         String who = this.v.members.stream().filter(k -> k.id().equals(ask.id())).findFirst().map(PartyPage.Seat::name).orElse("");
         this.txt(this.say(text, clip(who, sw - 66 - CloverTexelSurface.measure(this.say(text, ""), "text", null, 1))), sx + 6, y + 4, this.P.hi);
         this.btn("party.yes", "yes", sx + sw - 57, y, 29, "primary", 15);
         this.btn("party.no", "no", sx + sw - 26, y, 26, "idle", 15);
      } else if (this.v.isLeader()) {
         String onPick = pickedMember(this.ui, this.v) != null ? "idle" : "off";
         this.btn("party.kick", "kick", sx, y, 40, onPick, 15);
         this.btn("party.promote", "promote", sx + 44, y, 76, onPick, 15);
         this.btn("party.leave", "leave", sx + 124, y, 46, "idle", 15);
         this.btn("party.disband", "disband", sx + 174, y, 56, "idle", 15);
      } else {
         this.btn("party.leave", "leave", sx + sw - 60, y, 60, "idle", 15);
      }
   }

   public static String help(StatSheetLayout.Lang L, PartyPage.State state, String hover) {
      if (state.notice) {
         return "";
      } else {
         PartyPage.Ui ui = state.ui;
         if (ui.confirm != null) {
            return L.tr("blockclover.screen.stats.party.help_confirm");
         } else {
            PartyPage.View v = state.view;
            PartyPage.Seat m = pickedMember(ui, v);
            if (ui.focus) {
               return L.tr("blockclover.screen.stats.party.help_search");
            } else if (hover.startsWith("party.block.")) {
               return L.tr("blockclover.screen.stats.party.help_block");
            } else if (m != null && hover.equals("party.kick")) {
               return L.tr("blockclover.screen.stats.party.help_kick", m.name());
            } else if (m != null && hover.equals("party.promote")) {
               return L.tr("blockclover.screen.stats.party.help_promote", m.name());
            } else if (v.roster.isEmpty()) {
               return L.tr("blockclover.screen.stats.party.solo");
            } else {
               int col = focusCol(ui, v);
               if (col == 1 && m == null) {
                  return L.tr("blockclover.screen.stats.party." + (v.isLeader() ? "help_self_lead" : "help_self"));
               } else if (col == 1 && v.isLeader()) {
                  return L.tr("blockclover.screen.stats.party.help_seats");
               } else if (col == 2) {
                  return L.tr("blockclover.screen.stats.party.help_invites");
               } else {
                  String bar = inviteBar(v);
                  return L.tr("blockclover.screen.stats.party." + (bar != null ? bar : "help_list"), 6);
               }
            }
         }
      }
   }

   public static void click(PartyPage.Ui ui, PartyPage.View v, String id, BiConsumer<PartyPayloads.Action, String> send) {
      String[] p = id.split("\\.");
      String target = p[p.length - 1];
      PartyPage.Confirm ask = ui.confirm;
      ui.focus = id.equals("party.search");
      ui.confirm = null;
      String var7 = p[1];
      switch (var7) {
         case "search":
            ui.col = 0;
            break;
         case "row":
            ui.col = 0;
            ui.pick[0] = target;
            break;
         case "act":
            ui.col = 0;
            ui.pick[0] = target;
            PartyPage.Row row = v.row(target);
            PartyPayloads.Action action = row == null ? null : action(v, row);
            if (action != null) {
               send.accept(action, target);
            }
            break;
         case "block":
            ui.col = 0;
            send.accept(PartyPayloads.Action.BLOCK, target);
            break;
         case "unblock":
            send.accept(PartyPayloads.Action.UNBLOCK, target);
            break;
         case "seat":
            ui.col = 1;
            ui.pick[1] = target;
            break;
         case "inv":
            ui.col = 2;
            ui.pick[2] = p[3] + "." + target;
            String var11 = p[2];
            switch (var11) {
               case "accept":
                  send.accept(PartyPayloads.Action.ACCEPT, target);
                  return;
               case "deny":
                  send.accept(PartyPayloads.Action.DECLINE, target);
                  return;
               case "cancel":
                  send.accept(PartyPayloads.Action.CANCEL, target);
                  return;
               default:
                  return;
            }
         case "kick":
         case "promote":
            PartyPage.Seat m = pickedMember(ui, v);
            if (m != null) {
               ui.confirm = new PartyPage.Confirm(p[1].equals("kick") ? PartyPayloads.Action.KICK : PartyPayloads.Action.PROMOTE, m.id());
            }
            break;
         case "leave":
            ui.confirm = new PartyPage.Confirm(PartyPayloads.Action.LEAVE, v.self);
            break;
         case "disband":
            ui.confirm = new PartyPage.Confirm(PartyPayloads.Action.DISBAND, v.self);
            break;
         case "yes":
            if (ask != null) {
               send.accept(ask.action(), ask.id());
            }
      }
   }

   private static void search(PartyPage.Ui ui, PartyPage.View v, String query) {
      ui.query = query;
      ui.first[0] = 0;
      List<PartyPage.Row> rows = query.isEmpty() ? List.of() : shownRoster(v, query);
      ui.pick[0] = rows.isEmpty() ? null : rows.getFirst().id();
   }

   public static boolean key(PartyPage.Ui ui, PartyPage.View v, String k, boolean repeat, BiConsumer<PartyPayloads.Action, String> send) {
      boolean erase = k.equals("Backspace") && !ui.focus;
      boolean enter = k.equals("Enter");
      boolean escape = k.equals("Escape");
      if ((enter || erase) && repeat) {
         return true;
      } else if (ui.confirm != null) {
         if (enter) {
            click(ui, v, "party.yes", send);
         } else if (escape || erase) {
            ui.confirm = null;
         }

         return enter || escape || erase;
      } else {
         int col = focusCol(ui, v);
         List<String> ids = picks(ui, v, col);
         PartyPage.Seat seat = col == 1 ? pickedSeat(ui, v) : null;
         String cur = col != 1 ? ui.pick[col] : (seat == null ? null : seat.id());
         int at = cur == null ? -1 : ids.indexOf(cur);
         if (!k.equals("ArrowUp") && !k.equals("ArrowDown")) {
            if (!k.equals("ArrowLeft") && !k.equals("ArrowRight")) {
               boolean delete = k.equals("Delete") && !ui.focus && !repeat;
               if (!enter && !erase && !delete) {
                  if (!ui.focus) {
                     if (escape && !ui.query.isEmpty()) {
                        search(ui, v, "");
                        return true;
                     } else {
                        if (k.equals("/") && !v.roster.isEmpty()) {
                           ui.focus = true;
                           ui.col = 0;
                        }

                        return k.equals("/");
                     }
                  } else if (k.equals("Tab")) {
                     return false;
                  } else {
                     if (escape) {
                        if (ui.query.isEmpty()) {
                           ui.focus = false;
                        } else {
                           search(ui, v, "");
                        }
                     } else if (k.equals("Backspace")) {
                        if (!ui.query.isEmpty()) {
                           search(ui, v, ui.query.substring(0, ui.query.length() - 1));
                        }
                     } else if (k.matches("[A-Za-z0-9_]") && ui.query.length() < 16) {
                        search(ui, v, ui.query + k);
                     }

                     return true;
                  }
               } else {
                  if (cur != null && at >= 0) {
                     act(ui, v, col, cur, enter, delete, send);
                  }

                  return true;
               }
            } else {
               List<Integer> cols = new ArrayList<>(List.of(0));
               if (v.inParty()) {
                  cols.add(1);
               }

               if (!v.invites.isEmpty()) {
                  cols.add(2);
               }

               ui.col = cols.get(Math.max(0, Math.min(cols.size() - 1, cols.indexOf(col) + (k.equals("ArrowLeft") ? -1 : 1))));
               ui.focus = false;
               return true;
            }
         } else if (ids.isEmpty()) {
            return true;
         } else {
            int next = at < 0 ? 0 : Math.max(0, Math.min(ids.size() - 1, at + (k.equals("ArrowUp") ? -1 : 1)));
            ui.pick[col] = ids.get(next);

            for (PartyPage.Zone z : ui.zones) {
               if (z.key() == col) {
                  ui.first[col] = z.rail().reveal(ui.first[col], next);
               }
            }

            return true;
         }
      }
   }

   private static void act(PartyPage.Ui ui, PartyPage.View v, int col, String cur, boolean enter, boolean delete, BiConsumer<PartyPayloads.Action, String> send) {
      if (col == 1) {
         String button = cur.equals(v.self)
            ? (enter ? null : (delete ? "party.disband" : "party.leave"))
            : (enter ? "party.promote" : (delete ? null : "party.kick"));
         if (button != null && (v.isLeader() || button.equals("party.leave"))) {
            click(ui, v, button, send);
         }
      } else {
         String id = cur;
         PartyPayloads.Action action;
         if (col == 2) {
            id = cur.substring(cur.indexOf(46) + 1);
            action = delete
               ? null
               : (cur.startsWith("out.") ? (enter ? null : PartyPayloads.Action.CANCEL) : (enter ? PartyPayloads.Action.ACCEPT : PartyPayloads.Action.DECLINE));
         } else {
            PartyPage.Row row = Objects.requireNonNull(v.row(cur));
            PartyPage.Status st = status(v, row);
            action = enter
               ? action(v, row)
               : (
                  delete
                     ? (st != PartyPage.Status.BLOCKED && st != PartyPage.Status.YOURS ? PartyPayloads.Action.BLOCK : null)
                     : (st == PartyPage.Status.INVITED ? PartyPayloads.Action.CANCEL : (st == PartyPage.Status.INVITING ? PartyPayloads.Action.DECLINE : null))
               );
         }

         if (action != null) {
            send.accept(action, id);
         }
      }
   }

   @Nullable
   private static PartyPage.Zone zoneAt(PartyPage.Ui ui, int x, int y) {
      for (PartyPage.Zone z : ui.zones) {
         if (x >= z.x() && x < z.x() + z.w() && y >= z.y() && y < z.y() + z.h()) {
            return z;
         }
      }

      return null;
   }

   public static boolean wheel(PartyPage.Ui ui, int x, int y, int dir) {
      PartyPage.Zone z = zoneAt(ui, x, y);
      if (z != null) {
         ui.first[z.key()] = z.rail().clamp(ui.first[z.key()] + dir);
      }

      return z != null;
   }

   public static boolean grab(PartyPage.Ui ui, int x, int y) {
      PartyPage.Zone z = zoneAt(ui, x, y);
      int[] t = z == null ? null : z.rail().thumb(ui.first[z.key()]);
      if (t != null && x >= z.rail().x() - 2) {
         boolean on = y >= z.y() + t[0] && y < z.y() + t[0] + t[1];
         ui.drag = new PartyPage.Drag(z.key(), on ? y - z.y() - t[0] : t[1] >> 1);
         return drag(ui, y);
      } else {
         return false;
      }
   }

   public static boolean drag(PartyPage.Ui ui, int y) {
      PartyPage.Drag d = ui.drag;
      if (d == null) {
         return false;
      } else {
         for (PartyPage.Zone z : ui.zones) {
            if (z.key() == d.key()) {
               ui.first[d.key()] = z.rail().firstAt(y, d.grab());
            }
         }

         return true;
      }
   }

   public static void letGo(PartyPage.Ui ui) {
      ui.drag = null;
   }

   public record Blocked(String id, String name) {
   }

   record Confirm(PartyPayloads.Action action, String id) {
   }

   private record Drag(int key, int grab) {
   }

   public record Face(String id, int x, int y, boolean dim) {
   }

   public record Invite(String id, String name, boolean incoming, double left) {
      String key() {
         return (this.incoming ? "in." : "out.") + this.id;
      }

      public int seconds() {
         return (int)Math.ceil(this.left);
      }
   }

   public record Row(String id, String name, int level, int party) {
   }

   private interface RowPainter<T> {
      void paint(T var1, int var2, int var3, int var4);
   }

   public record Seat(String id, String name, boolean online, @Nullable Integer level) {
   }

   public record State(PartyPage.Ui ui, PartyPage.View view, boolean caret, boolean notice) {
      public Object look(boolean open) {
         if (!open) {
            return this.view.badge();
         } else {
            PartyPage.View still = new PartyPage.View(
               this.view.self,
               this.view.roster,
               this.view.members,
               this.view.leader,
               this.view
                  .invites
                  .stream()
                  .map(i -> new PartyPage.Invite(i.id(), i.name(), i.incoming(), i.seconds() * 100 + Math.round(54.0 * i.left() / 60.0)))
                  .toList(),
               this.view.blocked,
               this.view.size
            );
            return Arrays.asList(still, this.ui.query, this.ui.focus, this.ui.picked(), Arrays.stream(this.ui.first).boxed().toList(), this.caret, this.notice);
         }
      }
   }

   private static enum Status {
      FREE,
      PARTY,
      YOURS,
      INVITED,
      INVITING,
      BLOCKED;
   }

   public static final class Ui {
      String query = "";
      boolean focus;
      int col = 0;
      final String[] pick = new String[3];
      private int inviteAt;
      final int[] first = new int[4];
      @Nullable
      PartyPage.Confirm confirm;
      private final List<PartyPage.Zone> zones = new ArrayList<>();
      private final List<PartyPage.Face> faces = new ArrayList<>();
      @Nullable
      private PartyPage.Drag drag;

      public List<PartyPage.Face> faces() {
         return this.faces;
      }

      public boolean focused() {
         return this.focus;
      }

      public String query() {
         return this.query;
      }

      public List<?> picked() {
         return Arrays.asList(this.col, Arrays.asList((String[])this.pick.clone()), this.confirm);
      }
   }

   public record View(
      String self,
      List<PartyPage.Row> roster,
      List<PartyPage.Seat> members,
      @Nullable String leader,
      List<PartyPage.Invite> invites,
      List<PartyPage.Blocked> blocked,
      int size
   ) {
      public View(
         String self,
         List<PartyPage.Row> roster,
         List<PartyPage.Seat> members,
         @Nullable String leader,
         List<PartyPage.Invite> invites,
         List<PartyPage.Blocked> blocked,
         int size
      ) {
         boolean party = !members.isEmpty();
         invites = invites.stream().filter(i -> i.left() > 0.0 && (!i.incoming() || !party)).sorted(Comparator.comparing(i -> !i.incoming())).toList();
         this.self = self;
         this.roster = roster;
         this.members = members;
         this.leader = leader;
         this.invites = invites;
         this.blocked = blocked;
         this.size = size;
      }

      boolean inParty() {
         return !this.members.isEmpty();
      }

      boolean isLeader() {
         return this.self.equals(this.leader);
      }

      boolean badge() {
         return this.invites.stream().anyMatch(PartyPage.Invite::incoming);
      }

      @Nullable
      private PartyPage.Row row(String id) {
         return this.roster.stream().filter(r -> r.id().equals(id)).findFirst().orElse(null);
      }
   }

   private record Zone(int key, int x, int y, int w, int h, ScrollRail rail) {
   }
}
