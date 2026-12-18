package com.blockclover.client.ui.paint;

import com.blockclover.appearance.CloverPng;
import com.blockclover.loot.TrinketCompare;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

public final class TradePage {
   public static final String K = "blockclover.screen.trade.";
   public static final int CONTENT_X = 318;
   public static final int CONTENT_W = 500;
   public static final int FOOTER_Y = 424;
   public static final int COL_W = 246;
   public static final int COL_GAP = 8;
   public static final int TOP = 49;
   public static final int BOX_Y = 62;
   public static final int BOX_H = 306;
   public static final int ROW_H = 19;
   public static final int TILE_W = 118;
   public static final int TILE_H = 36;
   public static final int YULE_H = 16;
   public static final int STATUS_Y = 372;
   public static final int STATUS_H = 20;
   public static final int BTN_Y = 398;
   public static final int BTN_H = 22;
   public static final int LIST_ROW = 25;
   public static final int LIST_FOOT = 418;
   public static final double MARK_HOLD = 8.0;
   public static final int[] SLOT_CANCEL = new int[]{0, 80};
   public static final int[] SLOT_ADD = new int[]{84, 162};
   public static final int[] SLOT_LOCK = new int[]{374, 126};
   public static final int[] SLOT_ACCEPT = new int[]{250, 120};
   public static final int[] SLOT_CHANGE = new int[]{84, 100};
   public static final double HOLD_PRESS = 0.5;
   public static final double HOLD_LOCK = 1.0;
   public static final double EXPIRED_HOLD = 1.5;
   public static final double CANCEL_ARM = 4.0;
   public static final double ARM_SECONDS = 1.0;
   private static final String[] SHUT_LOCK = new String[]{
      "..kkkkk..", ".kk...kk.", ".k.....k.", ".k.....k.", "kkkkkkkkk", "kdddddddk", "kdddkdddk", "kdddkdddk", "kdddddddk", "kkkkkkkkk"
   };
   private static final String[] OPEN_LOCK = new String[]{
      "....kkkk.", "...kllllk", "...klkklk", "...kk..kk", "kkkkkkk..", "klllllk..", "klbkblk..", "kbbkbbk..", "kbbbbdk..", "kkkkkkk.."
   };
   private static final String[] LENS = new String[]{".kkk...", "klllk..", "kl..lk.", "kl..lk.", ".kllk..", "..kklk.", "....klk", ".....k."};
   private static final String[] COIN = new String[]{
      "..kkkkk..", ".khlllbk.", "kllbkblbk", "klbbkbbbk", "klbkkkbdk", "klbbkbbdk", "kbbbkbddk", ".kbddddk.", "..kkkkk.."
   };
   private static final Pattern STEP_ID = Pattern.compile("^trade\\.(pick\\.f|yule)\\.(plus|minus)(\\.|$)");
   private static final Pattern PICK_ROW_ID = Pattern.compile("^trade\\.pick\\.[tf]\\.");
   private static final Pattern SENTENCE_BREAK = Pattern.compile("\\. ");
   private static final Map<String, int[]> FOOD_ICONS = new HashMap<>();

   private TradePage() {
   }

   public static Map<String, TradePage.Mark> trackMarks(
      Map<String, TradePage.Mark> marks, TradePage.OfferSnap before, TradePage.OfferSnap after, double seen, boolean sticky, boolean theirs
   ) {
      Map<String, TradePage.Mark> next = new LinkedHashMap<>(marks);
      Set<String> tIds = new LinkedHashSet<>(before.trinkets());
      tIds.addAll(after.trinkets());

      for (String id : tIds) {
         long was = before.trinkets().contains(id) ? 1L : 0L;
         long now = after.trinkets().contains(id) ? 1L : 0L;
         noteMark(next, "t:" + id, was, now, seen, sticky, theirs);
      }

      Set<String> fIds = new LinkedHashSet<>(before.food().keySet());
      fIds.addAll(after.food().keySet());

      for (String item : fIds) {
         long was = before.food().getOrDefault(item, 0).intValue();
         long now = after.food().getOrDefault(item, 0).intValue();
         noteMark(next, "f:" + item, was, now, seen, sticky, theirs);
      }

      noteMark(next, "y", before.yule(), after.yule(), seen, sticky, theirs);
      if (theirs && next.values().stream().anyMatch(TradePage.Mark::lost)) {
         for (Entry<String, TradePage.Mark> e : next.entrySet()) {
            TradePage.Mark m = e.getValue();
            if (!m.sticky()) {
               e.setValue(new TradePage.Mark(m.was(), m.top(), m.lost(), m.at(), true));
            }
         }
      }

      return next;
   }

   private static void noteMark(Map<String, TradePage.Mark> next, String key, long was, long now, double seen, boolean sticky, boolean theirs) {
      if (was != now) {
         TradePage.Mark old = next.get(key);
         long from = old != null ? old.was() : was;
         long top = theirs ? Math.max(old != null ? old.top() : was, now) : from;
         if (now == from && now == top) {
            next.remove(key);
         } else {
            next.put(key, new TradePage.Mark(from, top, now < top, seen, sticky || old != null && old.sticky()));
         }
      }
   }

   public static Map<String, TradePage.Mark> expireMarks(Map<String, TradePage.Mark> marks, double seen, double hold) {
      Map<String, TradePage.Mark> out = new LinkedHashMap<>();

      for (Entry<String, TradePage.Mark> e : marks.entrySet()) {
         TradePage.Mark m = e.getValue();
         if (m.sticky() || seen - m.at() < hold) {
            out.put(e.getKey(), m);
         }
      }

      return out;
   }

   public static TradePage.SideView sideRows(
      TradePage.OfferSnap offer, Map<String, TradePage.Mark> marks, double seen, TradePage.Lookup look, boolean showYule, boolean locked, boolean accepted
   ) {
      List<TradePage.TrinketRow> gone = new ArrayList<>();

      for (Entry<String, TradePage.Mark> e : marks.entrySet()) {
         String k = e.getKey();
         if (k.startsWith("t:") && !offer.trinkets().contains(k.substring(2))) {
            String id = k.substring(2);
            TradePage.PieceMeta p = look.piece(id);
            gone.add(
               new TradePage.TrinketRow(
                  k,
                  id,
                  p.base(),
                  p.rarity(),
                  p.name(),
                  p.rarityName(),
                  p.order(),
                  TradePage.MarkKind.REMOVED,
                  null,
                  seen - e.getValue().at() < 8.0,
                  null,
                  false,
                  null
               )
            );
         }
      }

      List<TradePage.TrinketRow> trinkets = new ArrayList<>();

      for (String id : offer.trinkets()) {
         TradePage.PieceMeta p = look.piece(id);
         TradePage.Mark m = marks.get("t:" + id);
         if (m == null) {
            trinkets.add(
               new TradePage.TrinketRow(
                  "t:" + id, id, p.base(), p.rarity(), p.name(), p.rarityName(), p.order(), TradePage.MarkKind.NONE, null, false, null, false, null
               )
            );
         } else {
            int twin = -1;

            for (int i = 0; i < gone.size(); i++) {
               if (gone.get(i).base().equals(p.base())) {
                  twin = i;
                  break;
               }
            }

            TradePage.TrinketRow old = twin < 0 ? null : gone.remove(twin);
            if (old != null && old.order() == p.order()) {
               trinkets.add(
                  new TradePage.TrinketRow(
                     "t:" + id, id, p.base(), p.rarity(), p.name(), p.rarityName(), p.order(), TradePage.MarkKind.NONE, null, false, null, false, null
                  )
               );
            } else {
               TradePage.MarkKind kind = old == null ? TradePage.MarkKind.ADDED : (p.order() < old.order() ? TradePage.MarkKind.DOWN : TradePage.MarkKind.UP);
               trinkets.add(
                  new TradePage.TrinketRow(
                     "t:" + id,
                     id,
                     p.base(),
                     p.rarity(),
                     p.name(),
                     p.rarityName(),
                     p.order(),
                     kind,
                     old != null ? old.rarityName() : null,
                     seen - m.at() < 8.0,
                     null,
                     false,
                     null
                  )
               );
            }
         }
      }

      List<TradePage.FoodRow> food = new ArrayList<>();

      for (Entry<String, Integer> f : offer.food().entrySet()) {
         String item = f.getKey();
         int count = f.getValue();
         TradePage.FoodMeta fm = look.food(item);
         TradePage.Mark m = marks.get("f:" + item);
         if (m == null) {
            food.add(
               new TradePage.FoodRow("f:" + item, item, fm.name(), count, fm.hunger(), fm.saturation(), fm.healing(), TradePage.MarkKind.NONE, 0, false, 0, 0)
            );
         } else {
            TradePage.MarkKind kind = m.lost() ? TradePage.MarkKind.DOWN : (m.was() == 0L ? TradePage.MarkKind.ADDED : TradePage.MarkKind.UP);
            int was = (int)(m.lost() ? m.top() : m.was());
            food.add(
               new TradePage.FoodRow("f:" + item, item, fm.name(), count, fm.hunger(), fm.saturation(), fm.healing(), kind, was, seen - m.at() < 8.0, 0, 0)
            );
         }
      }

      List<TradePage.FoodRow> eaten = new ArrayList<>();

      for (Entry<String, TradePage.Mark> ex : marks.entrySet()) {
         String k = ex.getKey();
         if (k.startsWith("f:") && !offer.food().containsKey(k.substring(2))) {
            String item = k.substring(2);
            TradePage.FoodMeta fm = look.food(item);
            TradePage.Mark m = ex.getValue();
            eaten.add(
               new TradePage.FoodRow(
                  k, item, fm.name(), 0, fm.hunger(), fm.saturation(), fm.healing(), TradePage.MarkKind.REMOVED, (int)m.top(), seen - m.at() < 8.0, 0, 0
               )
            );
         }
      }

      int room = Math.max(0, 8 - trinkets.size());
      List<TradePage.TrinketRow> over = new ArrayList<>(gone.subList(Math.min(room, gone.size()), gone.size()));
      List<TradePage.TrinketRow> shared = new ArrayList<>(trinkets.size() + Math.min(room, gone.size()));

      for (TradePage.TrinketRow row : trinkets) {
         if (row.mark() == TradePage.MarkKind.ADDED && !over.isEmpty()) {
            shared.add(row.withOut(over.removeFirst()));
         } else {
            shared.add(row);
         }
      }

      shared.addAll(gone.subList(0, Math.min(room, gone.size())));
      int foodRoom = Math.max(0, 6 - food.size());
      List<TradePage.FoodRow> allFood = new ArrayList<>(food);
      allFood.addAll(eaten.subList(0, Math.min(foodRoom, eaten.size())));
      List<TradePage.FoodRow> foodOut = List.copyOf(eaten.subList(Math.min(foodRoom, eaten.size()), eaten.size()));
      TradePage.YuleRow yule = null;
      if (showYule) {
         TradePage.Mark y = marks.get("y");
         yule = y == null
            ? new TradePage.YuleRow(offer.yule(), TradePage.MarkKind.NONE, 0L, false)
            : new TradePage.YuleRow(offer.yule(), y.lost() ? TradePage.MarkKind.DOWN : TradePage.MarkKind.UP, y.lost() ? y.top() : y.was(), seen - y.at() < 8.0);
      }

      return new TradePage.SideView(List.copyOf(shared), List.copyOf(allFood), foodOut, gone.size(), eaten.size(), yule, locked, accepted);
   }

   public static String grouped(long n) {
      String s = Long.toString(Math.abs(n));
      StringBuilder out = new StringBuilder(s.length() + s.length() / 3);
      if (n < 0L) {
         out.append('-');
      }

      int lead = s.length() % 3;

      for (int i = 0; i < s.length(); i++) {
         if (i > 0 && (i - lead) % 3 == 0) {
            out.append(',');
         }

         out.append(s.charAt(i));
      }

      return out.toString();
   }

   public static List<TradePage.PlayerRow> filterPlayers(List<TradePage.PlayerRow> players, String search) {
      String q = search.trim().toLowerCase(Locale.ROOT);
      if (q.isEmpty()) {
         return players;
      } else {
         List<TradePage.PlayerRow> out = new ArrayList<>();

         for (TradePage.PlayerRow p : players) {
            if (p.name().toLowerCase(Locale.ROOT).contains(q)) {
               out.add(p);
            }
         }

         return out;
      }
   }

   public static TradePage.Guard newGuard() {
      return new TradePage.Guard(Double.NEGATIVE_INFINITY, null, null, false, null, null, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY);
   }

   public static boolean lockSeen(boolean confirm, double lockedFor) {
      return confirm || lockedFor >= 1.0;
   }

   private static boolean holds(StatSheetLayout.Region r, int x, int y) {
      return x >= r.x() && y >= r.y() && x < r.x() + r.w() && y < r.y() + r.h();
   }

   @Nullable
   public static TradePage.RegionInfo regionAt(List<TradePage.RegionInfo> regions, int x, int y) {
      for (int i = regions.size() - 1; i >= 0; i--) {
         TradePage.RegionInfo r = regions.get(i);
         if (holds(r.rect(), x, y)) {
            return r;
         }
      }

      return null;
   }

   private static boolean isStep(@Nullable String id) {
      return id != null && STEP_ID.matcher(id).find();
   }

   public static TradePage.PressOutcome takePress(TradePage.Guard guard, TradePage.Press press, double now) {
      boolean step = press.step() || isStep(press.id());
      boolean same = press.id() != null && press.id().equals(guard.id());
      boolean recent = now - guard.at() < 0.5;
      boolean free = step && same || press.info() != null && "text".equals(press.info().cursor()) && !press.keys();
      boolean again = press.held()
         ? !step || !same
         : recent && !free && (guard.rect() != null && holds(guard.rect(), press.x(), press.y()) || press.keys() && guard.keys());
      if (again) {
         TradePage.Guard next = recent
            ? new TradePage.Guard(now, guard.id(), guard.rect(), guard.keys(), guard.page(), guard.old(), guard.movedAt(), guard.lostAt())
            : guard;
         return new TradePage.PressOutcome("again", next);
      } else {
         boolean movedRecent = !press.keys() && guard.old() != null && now - guard.movedAt() < 0.5;
         TradePage.RegionInfo before = movedRecent ? regionAt(guard.old(), press.x(), press.y()) : null;
         boolean reqMoved = movedRecent && press.id() != null && press.id().startsWith("trade.req.") && (before == null || !press.id().equals(before.id()));
         if ((before == null || !"pointer".equals(before.cursor()) || before.id().equals(press.id()))
            && !reqMoved
            && (!press.keys() || !(now - guard.lostAt() < 0.5))) {
            TradePage.Guard next = press.id() != null
               ? new TradePage.Guard(
                  now, press.id(), press.info() != null ? press.info().rect() : null, press.keys(), guard.page(), guard.old(), guard.movedAt(), guard.lostAt()
               )
               : guard;
            return new TradePage.PressOutcome(null, next);
         } else {
            return new TradePage.PressOutcome("moved", guard);
         }
      }
   }

   public static TradePage.Guard notePage(TradePage.Guard guard, List<TradePage.RegionInfo> regions, boolean own, double now) {
      List<TradePage.RegionInfo> page = guard.page();
      if (page != null && page.size() == regions.size()) {
         boolean same = true;

         for (int i = 0; i < page.size(); i++) {
            StatSheetLayout.Region a = page.get(i).rect();
            StatSheetLayout.Region b = regions.get(i).rect();
            if (!a.id().equals(b.id()) || a.x() != b.x() || a.y() != b.y()) {
               same = false;
               break;
            }
         }

         if (same) {
            return guard;
         }
      }

      return !own && page != null
         ? new TradePage.Guard(guard.at(), guard.id(), guard.rect(), guard.keys(), regions, page, now, guard.lostAt())
         : new TradePage.Guard(guard.at(), guard.id(), guard.rect(), guard.keys(), regions, null, guard.movedAt(), guard.lostAt());
   }

   public static TradePage.Guard walked(TradePage.Guard guard) {
      return new TradePage.Guard(guard.at(), guard.id(), null, false, guard.page(), guard.old(), guard.movedAt(), Double.NEGATIVE_INFINITY);
   }

   @Nullable
   public static String moveFocus(List<TradePage.RegionInfo> regions, @Nullable String from, String dir) {
      List<TradePage.RegionInfo> can = new ArrayList<>();
      TradePage.RegionInfo at = null;

      for (TradePage.RegionInfo r : regions) {
         if (r.focusable()) {
            can.add(r);
            if (r.id().equals(from)) {
               at = r;
            }
         }
      }

      if (can.isEmpty()) {
         return null;
      } else if (at == null) {
         for (TradePage.RegionInfo rx : can) {
            if (PICK_ROW_ID.matcher(rx.id()).find()) {
               return rx.id();
            }
         }

         for (TradePage.RegionInfo rxx : can) {
            if ("trade.add".equals(rxx.id())) {
               return rxx.id();
            }
         }

         for (TradePage.RegionInfo rxxx : can) {
            if (!"trade.cancel".equals(rxxx.id())) {
               return rxxx.id();
            }
         }

         return can.getFirst().id();
      } else {
         int dx = "left".equals(dir) ? -1 : ("right".equals(dir) ? 1 : 0);
         int dy = "up".equals(dir) ? -1 : ("down".equals(dir) ? 1 : 0);
         double ax = at.rect().x() + at.rect().w() / 2.0;
         double ay = at.rect().y() + at.rect().h() / 2.0;
         List<TradePage.RegionInfo> bar = new ArrayList<>();
         List<TradePage.RegionInfo> rows = new ArrayList<>();

         for (TradePage.RegionInfo rxxxx : can) {
            if (rxxxx.bar()) {
               bar.add(rxxxx);
            } else {
               rows.add(rxxxx);
            }
         }

         bar.sort((a, b) -> {
            int la = "trade.cancel".equals(a.id()) ? 1 : 0;
            int lb = "trade.cancel".equals(b.id()) ? 1 : 0;
            return la != lb ? Integer.compare(la, lb) : Integer.compare(a.rect().x(), b.rect().x());
         });
         if (bar.isEmpty()) {
            return nearest(can, at, ax, ay, dx, dy);
         } else {
            List<TradePage.RegionInfo> column = new ArrayList<>();

            for (TradePage.RegionInfo rxxxxx : rows) {
               if (rxxxxx.col() == at.col()) {
                  column.add(rxxxxx);
               }
            }

            if (dx != 0) {
               if (at.bar()) {
                  return null;
               } else {
                  List<TradePage.RegionInfo> sameHeight = new ArrayList<>();

                  for (TradePage.RegionInfo rxxxxxx : column) {
                     if (rxxxxxx.rect().y() < at.rect().y() + at.rect().h() && at.rect().y() < rxxxxxx.rect().y() + rxxxxxx.rect().h()) {
                        sameHeight.add(rxxxxxx);
                     }
                  }

                  String beside = nearest(sameHeight, at, ax, ay, dx, dy);
                  if (beside == null && at.col() == (dx > 0 ? 0 : 1)) {
                     TradePage.RegionInfo best = null;
                     double bestScore = Double.POSITIVE_INFINITY;

                     for (TradePage.RegionInfo rxxxxxxx : rows) {
                        if (rxxxxxxx.col() != at.col()) {
                           double bx = rxxxxxxx.rect().x() + rxxxxxxx.rect().w() / 2.0;
                           double by = rxxxxxxx.rect().y() + rxxxxxxx.rect().h() / 2.0;
                           double score = Math.abs(by - ay) * 1000.0 + Math.abs(bx - ax);
                           if (score < bestScore) {
                              bestScore = score;
                              best = rxxxxxxx;
                           }
                        }
                     }

                     return best != null ? best.id() : null;
                  } else {
                     return beside;
                  }
               }
            } else if (at.bar()) {
               int idx = bar.indexOf(at);
               if (dy > 0) {
                  return idx + 1 < bar.size() ? bar.get(idx + 1).id() : null;
               } else {
                  String upCol = nearest(column, at, ax, ay, dx, dy);
                  if (upCol != null) {
                     return upCol;
                  } else {
                     return idx - 1 >= 0 ? bar.get(idx - 1).id() : null;
                  }
               }
            } else {
               String next = nearest(column, at, ax, ay, dx, dy);
               if (next == null && dy >= 0) {
                  List<TradePage.RegionInfo> acts = new ArrayList<>();

                  for (TradePage.RegionInfo rxxxxxxxx : bar) {
                     if (!"trade.cancel".equals(rxxxxxxxx.id())) {
                        acts.add(rxxxxxxxx);
                     }
                  }

                  for (TradePage.RegionInfo rxxxxxxxxx : acts) {
                     if (rxxxxxxxxx.col() == at.col()) {
                        return rxxxxxxxxx.id();
                     }
                  }

                  return !acts.isEmpty() ? acts.getFirst().id() : bar.getFirst().id();
               } else {
                  return next;
               }
            }
         }
      }
   }

   @Nullable
   private static String nearest(List<TradePage.RegionInfo> pool, TradePage.RegionInfo at, double ax, double ay, int dx, int dy) {
      TradePage.RegionInfo best = null;
      double bestScore = Double.POSITIVE_INFINITY;

      for (TradePage.RegionInfo r : pool) {
         if (r != at) {
            double bx = r.rect().x() + r.rect().w() / 2.0;
            double by = r.rect().y() + r.rect().h() / 2.0;
            double along = (bx - ax) * dx + (by - ay) * dy;
            double across = Math.abs((bx - ax) * dy) + Math.abs((by - ay) * dx);
            if (!(along < 1.0)) {
               double score = along + across * 3.0;
               if (score < bestScore) {
                  bestScore = score;
                  best = r;
               }
            }
         }
      }

      return best != null ? best.id() : null;
   }

   public static boolean isEmpty(@Nullable TradePage.SideView side) {
      if (side == null) {
         return true;
      } else {
         for (TradePage.TrinketRow r : side.trinkets()) {
            if (r.mark() != TradePage.MarkKind.REMOVED) {
               return false;
            }
         }

         for (TradePage.FoodRow f : side.food()) {
            if (f.mark() != TradePage.MarkKind.REMOVED) {
               return false;
            }
         }

         return side.yule() == null || side.yule().amount() <= 0L;
      }
   }

   public static boolean isMarked(@Nullable TradePage.SideView side) {
      if (side == null) {
         return false;
      } else if (side.removedTrinkets() + side.removedFood() > 0) {
         return true;
      } else {
         for (TradePage.TrinketRow r : side.trinkets()) {
            if (r.mark() != TradePage.MarkKind.NONE) {
               return true;
            }
         }

         for (TradePage.FoodRow f : side.food()) {
            if (f.mark() != TradePage.MarkKind.NONE) {
               return true;
            }
         }

         return side.yule() != null && side.yule().mark() != TradePage.MarkKind.NONE;
      }
   }

   public static boolean mustCheck(TradePage.View v) {
      return v.mine() != null && !v.mine().locked() && isMarked(v.theirs());
   }

   public static TradePage.StatusLine statusLine(TradePage.View v, StatSheetLayout.Lang L) {
      String name = v.partnerName();
      TradePage.SideView me = v.mine();
      TradePage.SideView them = v.theirs();
      if (v.mode() == TradePage.Mode.DONE) {
         return new TradePage.StatusLine(tr(L, "status.done", name), "gold", null);
      } else {
         List<TradePage.FoodRow> out = v.phase() == TradePage.Phase.OFFER && them != null ? them.foodOut() : List.of();
         if (!out.isEmpty()) {
            StringBuilder joined = new StringBuilder();

            for (int i = 0; i < out.size(); i++) {
               if (i > 0) {
                  joined.append(", ");
               }

               joined.append(out.get(i).name()).append(' ').append(tr(L, "food.count", out.get(i).was()));
            }

            return new TradePage.StatusLine(tr(L, "status.food_out", name, joined.toString()), "out", null);
         } else if (v.roomShort() > 0 && v.cooldown() == 0) {
            return new TradePage.StatusLine(tr(L, "status.no_room", v.roomShort()), "warn", null);
         } else if (v.acceptCleared() != null && v.phase() == TradePage.Phase.OFFER) {
            return new TradePage.StatusLine(tr(L, "status.cleared." + v.acceptCleared(), name), "warn", null);
         } else if (v.roomShort() > 0) {
            return new TradePage.StatusLine(tr(L, "status.no_room", v.roomShort()), "warn", null);
         } else if (v.phase() == TradePage.Phase.CONFIRM) {
            if (v.acceptCleared() != null && me != null && !me.accepted()) {
               return new TradePage.StatusLine(tr(L, "status.relocked", name), "warn", null);
            } else {
               boolean meAcc = me != null && me.accepted();
               boolean themAcc = them != null && them.accepted();
               String key = meAcc ? "status.accepted" : (themAcc ? "status.they_accepted" : "status.confirm");
               return new TradePage.StatusLine(tr(L, key, name), "gold", !meAcc && !themAcc ? tr(L, "status.with", name) : null);
            }
         } else if (v.reopened() != null) {
            return new TradePage.StatusLine(tr(L, "status.reopened." + v.reopened(), name), "warn", null);
         } else if (v.theyUnlocked()) {
            return new TradePage.StatusLine(tr(L, "status.they_unlocked", name), "warn", null);
         } else if (mustCheck(v)) {
            return new TradePage.StatusLine(
               tr(L, "status.their_change", name), "warn", v.cooldown() > 0 ? tr(L, "status.their_change.wait", v.cooldown()) : null
            );
         } else if (v.cooldown() > 0 && "me".equals(v.changeBy()) && !isEmpty(me)) {
            return new TradePage.StatusLine(tr(L, "status.my_change", v.cooldown()), "plain", null);
         } else if (me != null && me.locked()) {
            return new TradePage.StatusLine(tr(L, "status.wait_lock", name), "gold", null);
         } else {
            return them != null && them.locked()
               ? new TradePage.StatusLine(tr(L, "status.they_locked", name), "gold", null)
               : new TradePage.StatusLine(tr(L, isEmpty(me) && isEmpty(them) ? "status.empty" : "status.start"), "plain", null);
         }
      }
   }

   public static String tradeHelp(TradePage.View v, StatSheetLayout.Lang L) {
      String h = v.hover() != null ? v.hover() : (v.focus() != null ? v.focus() : "");
      boolean open = v.mode() == TradePage.Mode.TRADE;
      if (v.notice()) {
         return "";
      } else if (open && v.leave()) {
         return tr(L, "help.leave");
      } else if (open && v.cancelArm()) {
         return tr(L, "help.cancel_again");
      } else if (open && v.yuleEdit() != null) {
         return tr(L, "help.yule");
      } else if (open && "trade.cancel".equals(h)) {
         return tr(L, "help.cancel");
      } else if (open && v.phase() == TradePage.Phase.OFFER && "trade.lock".equals(h)) {
         return tr(L, mustCheck(v) ? "help.lock_check" : "help.lock");
      } else if (open && v.phase() == TradePage.Phase.CONFIRM && "trade.accept".equals(h)) {
         return tr(L, "help.accept");
      } else if (open && v.phase() == TradePage.Phase.OFFER && v.roomShort() > 0 && v.theirs() != null && !v.theirs().foodOut().isEmpty()) {
         return tr(L, "status.no_room", v.roomShort());
      } else {
         boolean food = v.picker() != null && "food".equals(v.picker().tab());
         if (v.focus() != null && open) {
            boolean editable = v.phase() == TradePage.Phase.OFFER && v.mine() != null && !v.mine().locked() && (v.picker() == null || food);
            return tr(L, editable ? "help.keys" : "help.keys.still");
         } else if (v.focus() != null) {
            boolean hasActiveIn = v.incoming().stream().anyMatch(r -> !r.expired());
            return tr(L, v.mode() != TradePage.Mode.IDLE || !hasActiveIn && v.outgoing() == null ? "help.keys.plain" : "help.keys.list");
         } else if (v.mode() == TradePage.Mode.IDLE) {
            if (h.startsWith("trade.row.")) {
               String pid = h.substring("trade.row.".length());

               for (TradePage.PlayerRow p : v.players()) {
                  if (p.busy() && p.id().equals(pid)) {
                     return tr(L, "help.busy", p.name());
                  }
               }
            }

            return v.players().isEmpty() ? "" : tr(L, v.askBlocked() ? "help.limit" : (v.outgoing() != null ? "help.asked" : "help.idle"));
         } else if (!open) {
            return "";
         } else if (v.phase() == TradePage.Phase.CONFIRM) {
            return tr(L, "help.confirm");
         } else if (v.picker() != null) {
            boolean any = food ? !v.picker().food().isEmpty() : !v.picker().trinkets().isEmpty();
            return any ? tr(L, food ? "help.picker_food" : "help.picker") : "";
         } else {
            return tr(L, v.mine() != null && v.mine().locked() ? "help.locked" : (isEmpty(v.mine()) ? "help.offer_empty" : "help.offer"));
         }
      }
   }

   public static TradePage.Badge tradeBadge(TradePage.View v) {
      if (v.mode() == TradePage.Mode.IDLE) {
         return v.incoming().stream().anyMatch(r -> !r.expired()) ? TradePage.Badge.REQUEST : TradePage.Badge.NONE;
      } else if (v.mode() != TradePage.Mode.TRADE) {
         if (!v.unseen()) {
            return TradePage.Badge.NONE;
         } else {
            return v.mode() == TradePage.Mode.DONE ? TradePage.Badge.OPEN : TradePage.Badge.CHANGED;
         }
      } else {
         return v.acceptCleared() == null && !v.theyUnlocked() && !mustCheck(v) ? TradePage.Badge.OPEN : TradePage.Badge.CHANGED;
      }
   }

   public static TradePage.IdleLayout idleLayout(TradePage.View v, int x, int w) {
      int shownIn = Math.min(3, v.incoming().size());
      int inY = 63;
      int playersY = !v.incoming().isEmpty() ? inY + shownIn * 25 + 7 : 49;
      int listY = playersY + 34;
      int listH = Math.floorDiv(418 - listY, 25) * 25;
      TradePage.PlayerRow asked = null;
      if (v.outgoing() != null) {
         for (TradePage.PlayerRow p : v.players()) {
            if (p.id().equals(v.outgoing().id())) {
               asked = p;
               break;
            }
         }
      }

      List<TradePage.PlayerRow> filtered = filterPlayers(v.players(), v.search());
      List<TradePage.PlayerRow> players = new ArrayList<>(filtered.size() + 1);
      if (asked != null) {
         players.add(asked);
      }

      for (TradePage.PlayerRow px : filtered) {
         if (px != asked) {
            players.add(px);
         }
      }

      List<ScrollRail.Row> inRows = new ArrayList<>(v.incoming().size());

      for (int i = 0; i < v.incoming().size(); i++) {
         inRows.add(new ScrollRail.Row(inY + i * 25, 25));
      }

      List<ScrollRail.Row> pRows = new ArrayList<>(players.size());

      for (int i = 0; i < players.size(); i++) {
         pRows.add(new ScrollRail.Row(listY + i * 25, 25));
      }

      return new TradePage.IdleLayout(
         inY,
         playersY,
         listY,
         listH,
         List.copyOf(players),
         new ScrollRail(x + w - 3, inY, shownIn * 25, inRows),
         new ScrollRail(x + w - 3, listY, listH, pRows)
      );
   }

   public static ScrollRail pickerRail(TradePage.View v, int x) {
      int ly = 86;
      List<TradePage.TrinketRow> list = v.picker() != null ? v.picker().trinkets() : List.of();
      List<ScrollRail.Row> rows = new ArrayList<>(list.size());

      for (int i = 0; i < list.size(); i++) {
         rows.add(new ScrollRail.Row(ly + i * 19, 19));
      }

      return new ScrollRail(x + 246 - 7, ly, 278, rows);
   }

   public static void paint(CloverTexelSurface s, StatSheetLayout.Lang L, StatSheetPaint.Pal P, @Nullable String hover, List<StatSheetLayout.Region> regions) {
      StatSheetPaint.rule(s, 320, 50, 496, L.tr("blockclover.screen.stats.trade.head"), P, null, null);
      s.type(
         L.tr("blockclover.screen.stats.trade.empty"),
         568,
         220,
         CloverTexelSurface.Text.of("text").align(CloverTexelSurface.Align.CENTRE).colour(P.textMute).shadow(null)
      );
   }

   public static List<TradePage.RegionInfo> paint(
      CloverTexelSurface s, TradePage.View view, StatSheetLayout.Lang L, StatSheetPaint.Pal P, List<StatSheetLayout.Region> outRegions
   ) {
      boolean ask = view.mode() == TradePage.Mode.TRADE && view.leave();
      String effHover = view.hover() != null ? view.hover() : view.focus();
      int x1 = 318;
      int x2 = 572;
      boolean columns = view.mode() == TradePage.Mode.TRADE || view.mode() == TradePage.Mode.DONE;
      List<TradePage.RegionInfo> rich = new ArrayList<>();
      TradePage.RegionSink activeSink = (id, x, y, w, h, cursor, tip, focusable, bar) -> {
         TradePage.TipSpec placedTip = tip == null
            ? null
            : new TradePage.TipSpec(tip.trinket(), tip.trinketRow(), tip.worn(), tip.foodRow(), tip.foodCount(), id.startsWith("trade.theirs."), x1, x2);
         int col = columns && !ask ? (x + w / 2 < x2 - 8 ? 0 : 1) : 0;
         StatSheetLayout.Region rect = new StatSheetLayout.Region(id, x, y, w, h);
         rich.add(new TradePage.RegionInfo(rect, cursor, placedTip, focusable, col, bar));
         outRegions.add(rect);
      };
      TradePage.RegionSink pageSink = ask ? (id, x, y, w, h, cursor, tip, focusable, bar) -> {} : activeSink;
      String pageHover = ask ? null : effHover;
      TradePage.Painter p = new TradePage.Painter(s, L, P, view, x1, 500);
      if (view.mode() == TradePage.Mode.IDLE) {
         p.idle(pageHover, pageSink);
      } else if (view.mode() == TradePage.Mode.CANCELLED) {
         p.cancelled(pageHover, pageSink);
      } else {
         boolean done = view.mode() == TradePage.Mode.DONE;
         boolean fin = done || view.phase() == TradePage.Phase.CONFIRM;
         String tMine = tr(L, done ? "offer.gave" : (fin ? "offer.give" : "offer.mine"));
         String tTheirs = done ? tr(L, "offer.got") : (fin ? tr(L, "offer.get") : view.partnerName());
         if (view.picker() != null && !fin) {
            p.picker(x1, pageHover, pageSink);
         } else if (view.mine() != null) {
            p.column(view.mine(), x1, tMine, "mine", !fin && !view.mine().locked(), done, pageHover, pageSink);
         }

         if (view.theirs() != null) {
            p.column(view.theirs(), x2, tTheirs, "theirs", false, done, pageHover, pageSink);
         }

         p.statusStrip();
         p.bottomRow(pageHover, pageSink);
         if (ask) {
            p.leavePrompt(effHover, activeSink);
         }
      }

      String helpText = tradeHelp(view, L);
      if (!helpText.isEmpty()) {
         List<String> help = evenLines(helpText, 300);

         for (int i = 0; i < Math.min(2, help.size()); i++) {
            s.type(help.get(i), 322, 430 + i * 10, CloverTexelSurface.Text.of("text").colour(P.textDim));
         }
      }

      if (view.focus() != null) {
         for (TradePage.RegionInfo r : rich) {
            if (r.id().equals(view.focus())) {
               focusMark(s, P, r.rect());
               break;
            }
         }
      }

      return List.copyOf(rich);
   }

   @Nullable
   public static int[] paintTip(
      CloverTexelSurface o,
      @Nullable String at,
      StatSheetPaint.Pal P,
      StatSheetLayout.Lang L,
      TradePage.CompareFn compare,
      List<TradePage.RegionInfo> regions,
      int sheetW,
      int sheetH
   ) {
      if (at == null) {
         return null;
      } else {
         TradePage.RegionInfo reg = null;

         for (TradePage.RegionInfo r : regions) {
            if (r.id().equals(at)) {
               reg = r;
               break;
            }
         }

         if (reg != null && reg.tip() != null) {
            TradePage.TipSpec tip = reg.tip();
            TrinketCompare.Compare model = tip.trinket() && tip.trinketRow() != null ? compare.compare(tip.trinketRow(), tip.worn()) : null;
            List<StatSheetPaint.Row> rows = new ArrayList<>();
            int foodW = 0;
            String foodName = "";
            if (model == null && tip.foodRow() != null) {
               TradePage.FoodRow fr = tip.foodRow();
               foodName = fr.name();
               rows.add(new StatSheetPaint.Row(tr(L, "tip.portions"), String.valueOf(tip.foodCount())));
               rows.add(new StatSheetPaint.Row(tr(L, "tip.hunger"), "+" + fr.hunger()));
               rows.add(new StatSheetPaint.Row(tr(L, "tip.saturation"), "+" + fmtNum(fr.saturation())));
               if (fr.healing() > 0.0F) {
                  rows.add(new StatSheetPaint.Row(tr(L, "tip.healing"), "+" + fmtNum(fr.healing())));
               }

               foodW = Math.max(150, CloverTexelSurface.measure(foodName, "text", null, 1) + 28);

               for (StatSheetPaint.Row row : rows) {
                  int rw = CloverTexelSurface.measure(row.label(), "text", null, 1)
                     + CloverTexelSurface.measure(row.value() != null ? row.value() : "", "text", null, 1)
                     + 18;
                  if (rw > foodW) {
                     foodW = rw;
                  }
               }
            } else if (model == null) {
               return null;
            }

            TrinketTip.Layout lay = model != null ? TrinketTip.layout(model, Math.min(420, tip.x2() - 12), false) : null;
            int lw = lay != null ? lay.w() : foodW;
            int lh = lay != null ? lay.h() : StatSheetPaint.tooltipHeight(rows.size(), 0);
            int x = tip.x2() - 4 - lw;
            int y = Math.max(8, Math.min(reg.rect().y(), 370 - lh));
            boolean blocked = !tip.theirs() || x < 8 || y + lh > 370 || coversAnyNonTip(regions, x, y, lw, lh);
            if (blocked) {
               lay = model != null ? TrinketTip.layout(model, Math.min(420, tip.x1() - 12), false) : null;
               lw = lay != null ? lay.w() : foodW;
               lh = lay != null ? lay.h() : StatSheetPaint.tooltipHeight(rows.size(), 0);
               x = Math.max(8, tip.x1() - 4 - lw);
               y = Math.max(8, Math.min(reg.rect().y(), sheetH - 8 - lh));
            }

            if (model != null && lay != null) {
               TrinketTip.paint(o, P, model, lay, x, y);
            } else {
               StatSheetPaint.tooltip(o, x, y, foodName, rows, P, lw, null);
            }

            return new int[]{x, y, lw, lh};
         } else {
            return null;
         }
      }
   }

   private static boolean coversAnyNonTip(List<TradePage.RegionInfo> regions, int x, int y, int w, int h) {
      for (TradePage.RegionInfo r : regions) {
         if (r.tip() == null) {
            StatSheetLayout.Region rr = r.rect();
            if (rr.x() < x + w && x < rr.x() + rr.w() && rr.y() < y + h && y < rr.y() + rr.h()) {
               return true;
            }
         }
      }

      return false;
   }

   private static String fmtNum(float v) {
      int i = Math.round(v);
      return Math.abs(v - i) < 0.005F ? Integer.toString(i) : String.format(Locale.ROOT, "%.1f", v);
   }

   public static List<String> evenLines(String text, int box) {
      List<String> lines = StatSheetPaint.wrapWords(text, "text", box, null);
      if (lines.size() < 2) {
         return lines;
      } else {
         Matcher m = SENTENCE_BREAK.matcher(text);
         List<String> bestCut = null;
         int bestSkew = Integer.MAX_VALUE;

         while (m.find()) {
            String a = text.substring(0, m.start() + 1);
            String b = text.substring(m.start() + 2);
            int wa = CloverTexelSurface.measure(a, "text", null, 1);
            int wb = CloverTexelSurface.measure(b, "text", null, 1);
            if (wa <= box && wb <= box) {
               int skew = Math.abs(wa - wb);
               if (skew < bestSkew) {
                  bestSkew = skew;
                  bestCut = List.of(a, b);
               }
            }
         }

         if (bestCut != null) {
            return bestCut;
         } else {
            for (int w = box - 4; lines.size() == 2 && w > box / 2; w -= 4) {
               List<String> tighter = StatSheetPaint.wrapWords(text, "text", w, null);
               if (tighter.size() != 2) {
                  break;
               }

               lines = tighter;
            }

            return lines;
         }
      }
   }

   private static void focusMark(CloverTexelSurface s, StatSheetPaint.Pal P, StatSheetLayout.Region r) {
      int x0 = r.x() - 2;
      int y0 = r.y() - 2;
      int x1 = r.x() + r.w() + 1;
      int y1 = r.y() + r.h() + 1;
      int c = P.gold.hOrL();
      int[][] cs = new int[][]{{x0, y0, 1, 1}, {x1, y0, -1, 1}, {x0, y1, 1, -1}, {x1, y1, -1, -1}};

      for (int[] corner : cs) {
         int cx = corner[0];
         int cy = corner[1];
         int dx = corner[2];
         int dy = corner[3];

         for (int k = 0; k < 5; k++) {
            s.px(cx + dx * k, cy, c);
            s.px(cx, cy + dy * k, c);
         }

         s.px(cx + dx, cy + dy, P.ink);
      }
   }

   public static void foodIcon(CloverTexelSurface s, String item, int x, int y) {
      int[] pixels = FOOD_ICONS.computeIfAbsent(item, k -> {
         try {
            int[] var14;
            try (InputStream in = TradePage.class.getResourceAsStream("/assets/blockclover/textures/item/farming/" + k + ".png")) {
               if (in == null) {
                  return new int[0];
               }

               CloverPng.Image img = CloverPng.decode(in.readAllBytes());
               int w = img.width();
               int h = img.height();
               int[] raw = img.argb();
               if (w == 32 && h == 32) {
                  return raw;
               }

               int[] scaled = new int[1024];

               for (int jx = 0; jx < 32; jx++) {
                  for (int ix = 0; ix < 32; ix++) {
                     scaled[jx * 32 + ix] = raw[jx * h / 32 * w + ix * w / 32];
                  }
               }

               var14 = scaled;
            }

            return var14;
         } catch (IOException var11) {
            return new int[0];
         }
      });
      if (pixels.length == 1024) {
         for (int j = 0; j < 32; j++) {
            for (int i = 0; i < 32; i++) {
               int c = pixels[j * 32 + i];
               if (c >>> 24 != 0) {
                  s.px(x + i, y + j, c & 16777215);
               }
            }
         }
      }
   }

   private static void trinketIcon(CloverTexelSurface s, String base, int x, int y) {
      try {
         RoadEquipmentPage.icon(s, base, x, y, 1, false, 0);
      } catch (RuntimeException var5) {
      }
   }

   public static String tr(StatSheetLayout.Lang L, String shortKey, Object... args) {
      return L.tr("blockclover.screen.trade." + shortKey, args);
   }

   public static enum Badge {
      NONE,
      REQUEST,
      OPEN,
      CHANGED;
   }

   public record CancelInfo(String reason, List<Object> args) {
   }

   @FunctionalInterface
   public interface CompareFn {
      @Nullable
      TrinketCompare.Compare compare(TradePage.TrinketRow var1, boolean var2);
   }

   public record FoodMeta(String name, int hunger, float saturation, float healing) {
   }

   public record FoodRow(
      String key,
      String item,
      String name,
      int count,
      int hunger,
      float saturation,
      float healing,
      TradePage.MarkKind mark,
      int was,
      boolean fresh,
      int held,
      int offered
   ) {
   }

   public record Guard(
      double at,
      @Nullable String id,
      @Nullable StatSheetLayout.Region rect,
      boolean keys,
      @Nullable List<TradePage.RegionInfo> page,
      @Nullable List<TradePage.RegionInfo> old,
      double movedAt,
      double lostAt
   ) {
      public TradePage.Guard withLostAt(double lost) {
         return new TradePage.Guard(this.at, this.id, this.rect, this.keys, this.page, this.old, this.movedAt, lost);
      }
   }

   public record IdleLayout(int inY, int playersY, int listY, int listH, List<TradePage.PlayerRow> players, ScrollRail inRail, ScrollRail rail) {
   }

   public record IncomingRow(String id, String name, String label, boolean party, int seconds, boolean expired) {
   }

   public interface Lookup {
      TradePage.PieceMeta piece(String var1);

      TradePage.FoodMeta food(String var1);
   }

   public record Mark(long was, long top, boolean lost, double at, boolean sticky) {
   }

   public static enum MarkKind {
      NONE,
      ADDED,
      REMOVED,
      UP,
      DOWN;
   }

   public static enum Mode {
      IDLE,
      TRADE,
      DONE,
      CANCELLED;
   }

   public record OfferSnap(List<String> trinkets, Map<String, Integer> food, long yule) {
   }

   public record Outgoing(String id, int seconds) {
   }

   private record Painter(CloverTexelSurface s, StatSheetLayout.Lang L, StatSheetPaint.Pal P, TradePage.View v, int x0, int w0) {
      private static CloverUiThemes.Tones warnGold(StatSheetPaint.Pal P) {
         return StatSheetPaint.tones(CloverTexelSurface.shade(P.down, -0.4), P.down, CloverTexelSurface.shade(P.down, 0.3));
      }

      private int markTone(TradePage.MarkKind mark) {
         return mark != TradePage.MarkKind.ADDED && mark != TradePage.MarkKind.UP ? this.P.down : this.P.up;
      }

      private int markInk(TradePage.MarkKind mark) {
         return CloverTexelSurface.shade(this.markTone(mark), 0.55);
      }

      private void markWash(TradePage.MarkKind mark, boolean fresh, int x, int y, int w, int h) {
         if (mark != TradePage.MarkKind.NONE) {
            int c = this.markTone(mark);
            boolean lit = fresh && (int)Math.floor(this.v.t() * 4.0) % 2 == 0;
            this.s.tint(x, y, w, h, CloverTexelSurface.shade(c, -0.35), lit ? 0.62 : 0.42);
            this.s.rect(x, y, 2, h, lit ? CloverTexelSurface.shade(c, 0.4) : c);
         }
      }

      private static int width(String text, String face) {
         String str = "text".equals(face) ? text : text.toUpperCase(Locale.ROOT);
         return CloverTexelSurface.measure(str, face, "micro".equals(face) ? 1 : null, 1);
      }

      private int putText(String text, int x, int y, int colour, CloverTexelSurface.Align align, @Nullable Integer shadow) {
         return StatSheetPaint.type(this.s, text, x, y, CloverTexelSurface.Text.of("text").colour(colour).align(align).shadow(shadow));
      }

      private int putMicro(String text, int x, int y, int colour, CloverTexelSurface.Align align) {
         return StatSheetPaint.type(this.s, text.toUpperCase(Locale.ROOT), x, y, CloverTexelSurface.Text.of("micro").tracking(1).colour(colour).align(align));
      }

      private int putDisplay(String text, int x, int y, int colour, CloverTexelSurface.Align align, @Nullable Integer shadow, @Nullable Integer tracking) {
         return StatSheetPaint.type(
            this.s, text.toUpperCase(Locale.ROOT), x, y, CloverTexelSurface.Text.of("display").colour(colour).align(align).shadow(shadow).tracking(tracking)
         );
      }

      private void button(String id, int x, int y, int w, int h, String label, String kind, boolean bar, @Nullable String hover, TradePage.RegionSink sink) {
         boolean off = "off".equals(kind);
         boolean hov = !off && id.equals(hover);
         boolean warn = "warn".equals(kind);
         String paintState = off
            ? "off"
            : ("primary".equals(kind) ? (hov ? "primaryHover" : "primary") : ("on".equals(kind) ? "on" : (hov ? "hover" : "idle")));
         StatSheetPaint.button(this.s, x, y, w, h, this.P, paintState, warn ? "" : label, "micro");
         if (warn) {
            this.s.tint(x + 1, y + 1, w - 2, h - 2, this.P.down, hov ? 0.62 : 0.5);
            StatSheetPaint.type(
               this.s,
               label.toUpperCase(Locale.ROOT),
               x + w / 2.0,
               y + Math.floorDiv(h - CloverTexelSurface.capOf("micro", 1), 2),
               CloverTexelSurface.Text.of("micro").tracking(1).align(CloverTexelSurface.Align.CENTRE).colour(this.P.bright).shadow(this.P.ink)
            );
         }

         if ("check".equals(kind)) {
            StatSheetPaint.rim(this.s, x, y, w, h, this.P, 1, warnGold(this.P), true);
         }

         if (!off) {
            sink.add(id, x, y, w, h, "pointer", null, true, bar);
         }
      }

      private void signButton(String id, int x, int y, int size, boolean more, boolean off, @Nullable String hover, TradePage.RegionSink sink) {
         this.button(id, x, y, size, size, "", off ? "off" : "idle", false, hover, sink);
         int cx = x + (size >> 1);
         int cy = y + (size >> 1);
         int c = off ? this.P.textMute : this.P.hi;
         this.s.hline(cx - 2, cy, 5, c);
         if (more) {
            this.s.vline(cx, cy - 2, 5, c);
         }
      }

      private int rule(int x, int y, int w, String label, @Nullable String right, @Nullable Integer rightColour) {
         return StatSheetPaint.rule(this.s, x, y, w, label, this.P, right != null ? right.toUpperCase(Locale.ROOT) : null, rightColour);
      }

      private void frame(int x, int y, int size, CloverUiThemes.Tones t) {
         this.s.rect(x, y, size, size, t.d());
         this.s.hline(x, y, size, t.b());
         this.s.hline(x, y + size - 1, size, t.b());
         this.s.vline(x, y, size, t.b());
         this.s.vline(x + size - 1, y, size, t.b());
      }

      private void trinketRow(
         TradePage.TrinketRow row,
         int x,
         int y,
         int w,
         String prefix,
         boolean take,
         boolean pick,
         boolean worn,
         @Nullable String hover,
         TradePage.RegionSink sink
      ) {
         String id = prefix + row.id();
         boolean hov = id.equals(hover);
         CloverUiThemes.Tones t = RoadEquipmentPage.tones(row.rarity());
         if (t == null) {
            t = this.P.goldDim;
         }

         boolean gone = row.mark() == TradePage.MarkKind.REMOVED;
         boolean dim = pick && row.blocked() != null;
         sink.add(
            id, x, y, w, 18, (take || pick) && !gone && !dim ? "pointer" : null, new TradePage.TipSpec(true, row, worn, null, 0, false, 0, 0), true, false
         );
         if (hov) {
            this.s.rect(x, y, w, 18, this.P.rowHover);
         }

         this.markWash(row.mark(), row.fresh(), x, y, w, 18);
         this.frame(x + 3, y, 18, t);
         TradePage.trinketIcon(this.s, row.base(), x + 4, y + 1);
         if (gone || dim) {
            this.s.tint(x + 3, y, 18, 18, this.P.band, 0.6);
         }

         if (row.out() != null) {
            TradePage.TrinketRow g = row.out();
            int ink = this.markInk(TradePage.MarkKind.REMOVED);
            int right = x + w - 4;
            boolean lit = g.fresh() && (int)Math.floor(this.v.t() * 4.0) % 2 == 0;
            this.s.tint(x + 22, y + 9, w - 22, 9, CloverTexelSurface.shade(this.P.down, -0.35), lit ? 0.75 : 0.6);
            String newLabel = TradePage.tr(this.L, "mark.new");
            this.putText(row.name(), x + 25, y + 1, hov ? this.P.hi : this.P.text, CloverTexelSurface.Align.LEFT, this.P.textShadow);
            this.putMicro(newLabel, right, y + 2, this.markInk(TradePage.MarkKind.ADDED), CloverTexelSurface.Align.RIGHT);
            this.putMicro(row.rarityName(), right - width(newLabel, "micro") - 6, y + 2, t.l(), CloverTexelSurface.Align.RIGHT);
            this.putMicro(TradePage.tr(this.L, "mark.out", g.name()), x + 25, y + 11, ink, CloverTexelSurface.Align.LEFT);
            this.putMicro(g.rarityName(), right, y + 11, ink, CloverTexelSurface.Align.RIGHT);
         } else {
            boolean showTake = take && hov && row.mark() == TradePage.MarkKind.NONE;
            String tag;
            int tagColour;
            if (gone) {
               tag = TradePage.tr(this.L, "mark.removed");
               tagColour = this.markInk(TradePage.MarkKind.REMOVED);
            } else if (row.mark() == TradePage.MarkKind.ADDED) {
               tag = TradePage.tr(this.L, "mark.new");
               tagColour = this.markInk(TradePage.MarkKind.ADDED);
            } else if (row.mark() != TradePage.MarkKind.NONE) {
               tag = TradePage.tr(this.L, "mark.was", row.was() != null ? row.was() : "");
               tagColour = this.markInk(row.mark());
            } else if (showTake) {
               tag = TradePage.tr(this.L, "row.take_out");
               tagColour = this.P.down;
            } else if (pick && row.blocked() != null) {
               tag = TradePage.tr(this.L, "picker." + row.blocked());
               tagColour = this.P.textMute;
            } else if (pick && row.offered()) {
               tag = TradePage.tr(this.L, "picker.in_offer");
               tagColour = this.P.gold.l();
            } else {
               tag = null;
               tagColour = this.P.textMute;
            }

            boolean seal = pick && row.offered();
            int right = x + w - 4 - (seal ? 12 : 0);
            int rw = Math.max(width(row.rarityName(), "micro"), tag != null ? width(tag, "micro") : 0);
            boolean arrow = row.mark() == TradePage.MarkKind.UP || row.mark() == TradePage.MarkKind.DOWN;
            int nameColour = gone ? this.markInk(TradePage.MarkKind.REMOVED) : (dim ? this.P.textMute : (hov ? this.P.hi : this.P.text));
            this.putText(row.name(), x + 25, y + 5, nameColour, CloverTexelSurface.Align.LEFT, this.P.textShadow);
            if (gone) {
               this.s.hline(x + 24, y + 8, width(row.name(), "text") + 2, this.markInk(TradePage.MarkKind.REMOVED));
            }

            this.putMicro(row.rarityName(), right, y + (tag != null ? 3 : 6), gone ? this.P.textDim : t.l(), CloverTexelSurface.Align.RIGHT);
            if (tag != null) {
               this.putMicro(tag, right, y + 10, tagColour, CloverTexelSurface.Align.RIGHT);
            }

            if (arrow) {
               TrinketTip.mark(this.s, right - rw - 10, y + 6, row.mark() == TradePage.MarkKind.UP, this.P);
            }

            if (seal) {
               WornSeal.paint(this.s, x + w - 13, y + 5, this.P);
            }
         }
      }

      private void foodTile(TradePage.FoodRow row, int x, int y, String id, boolean take, @Nullable String hover, TradePage.RegionSink sink) {
         int w = 118;
         int h = 35;
         boolean hov = id.equals(hover);
         boolean gone = row.mark() == TradePage.MarkKind.REMOVED;
         sink.add(id, x, y, w, h, take && !gone ? "pointer" : null, new TradePage.TipSpec(false, null, false, row, row.count(), false, 0, 0), true, false);
         this.s.rect(x, y, w, h, hov ? this.P.rowHover : CloverTexelSurface.mix(this.P.band, this.P.page.l(), 0.45));
         this.s.hline(x, y, w, this.P.ink);
         this.markWash(row.mark(), row.fresh(), x, y, w, h);
         TradePage.foodIcon(this.s, row.item(), x + 2, y + 2);
         if (gone) {
            this.s.tint(x + 2, y + 2, 32, 32, this.P.band, 0.6);
         }

         List<String> lines = StatSheetPaint.wrapWords(row.name(), "text", w - 38, null);

         for (int i = 0; i < Math.min(2, lines.size()); i++) {
            String line = lines.get(i);
            this.putText(
               line,
               x + 36,
               y + 3 + i * 9,
               gone ? this.markInk(TradePage.MarkKind.REMOVED) : (hov ? this.P.hi : this.P.text),
               CloverTexelSurface.Align.LEFT,
               this.P.textShadow
            );
            if (gone) {
               this.s.hline(x + 35, y + 6 + i * 9, width(line, "text") + 2, this.markInk(TradePage.MarkKind.REMOVED));
            }
         }

         int cy = y + 24;
         if (gone) {
            this.putMicro(TradePage.tr(this.L, "mark.removed"), x + 36, cy + 3, this.markInk(TradePage.MarkKind.REMOVED), CloverTexelSurface.Align.LEFT);
         } else {
            int cw = this.putDisplay(
               TradePage.tr(this.L, "food.count", row.count()),
               x + 36,
               cy,
               row.mark() != TradePage.MarkKind.NONE ? this.P.bright : this.P.hi,
               CloverTexelSurface.Align.LEFT,
               this.P.ink,
               null
            );
            if (row.mark() == TradePage.MarkKind.ADDED) {
               this.putMicro(TradePage.tr(this.L, "mark.new"), x + 41 + cw, cy + 3, this.markInk(TradePage.MarkKind.ADDED), CloverTexelSurface.Align.LEFT);
            } else if (row.mark() != TradePage.MarkKind.NONE) {
               TrinketTip.mark(this.s, x + 40 + cw, cy + 1, row.mark() == TradePage.MarkKind.UP, this.P);
               this.putMicro(
                  TradePage.tr(this.L, "mark.was", TradePage.tr(this.L, "food.count", row.was())),
                  x + 50 + cw,
                  cy + 3,
                  this.markInk(row.mark()),
                  CloverTexelSurface.Align.LEFT
               );
            }
         }
      }

      private void yuleRow(@Nullable TradePage.YuleRow yule, int x, int y, int w, boolean stepper, @Nullable String hover, TradePage.RegionSink sink) {
         if (yule != null) {
            int h = 16;
            boolean typing = stepper && this.v.yuleEdit() != null;
            this.s.hline(x, y - 1, w, this.P.goldDim.d());
            this.markWash(yule.mark(), yule.fresh(), x, y, w, h);
            this.s
               .sprite(
                  x + 4,
                  y + 4,
                  TradePage.COIN,
                  Map.of('k', this.P.ink, 'd', this.P.gold.d(), 'b', this.P.gold.b(), 'l', this.P.gold.l(), 'h', this.P.gold.hOrL())
               );
            int lw = this.putMicro(TradePage.tr(this.L, "yule"), x + 17, y + 6, this.P.head, CloverTexelSurface.Align.LEFT);
            int right = x + w - 3;
            int left;
            if (stepper && this.v.yuleHeld() != null) {
               this.signButton("trade.yule.plus", right - 14, y + 1, 14, true, yule.amount() >= this.v.yuleHeld(), hover, sink);
               this.signButton("trade.yule.minus", right - 30, y + 1, 14, false, yule.amount() <= 0L, hover, sink);
               right -= 33;
               int fw = 70;
               int fx = right - fw;
               boolean lit = typing || "trade.yule.amount".equals(hover);
               StatSheetPaint.well(this.s, fx, y + 1, fw, 14, this.P, this.P.well);
               if (lit) {
                  StatSheetPaint.rim(this.s, fx, y + 1, fw, 14, this.P, 1, this.P.gold, true);
               }

               sink.add("trade.yule.amount", fx, y + 1, fw, 14, "text", null, true, false);
               String shown = typing
                  ? (this.v.yuleEdit().isEmpty() ? "" : TradePage.grouped(Long.parseLong(this.v.yuleEdit())))
                  : TradePage.grouped(yule.amount());
               this.putDisplay(
                  shown, right - 6, y + 4, !typing && yule.amount() <= 0L ? this.P.textMute : this.P.hi, CloverTexelSurface.Align.RIGHT, this.P.ink, null
               );
               if (typing && (int)Math.floor(this.v.t() * 2.0) % 2 == 0) {
                  this.s.vline(right - 4, y + 3, 10, this.P.gold.l());
               }

               left = fx - 6;
            } else {
               int dw = this.putDisplay(
                  TradePage.grouped(yule.amount()),
                  right - 2,
                  y + 4,
                  yule.mark() != TradePage.MarkKind.NONE ? this.P.bright : (yule.amount() > 0L ? this.P.hi : this.P.textMute),
                  CloverTexelSurface.Align.RIGHT,
                  this.P.ink,
                  null
               );
               left = right - 12 - dw;
            }

            if (yule.mark() != TradePage.MarkKind.NONE) {
               String text = TradePage.tr(this.L, "mark.was", TradePage.grouped(yule.was()));
               this.putText(text, left, y + 5, this.markInk(yule.mark()), CloverTexelSurface.Align.RIGHT, this.P.textShadow);
               TrinketTip.mark(this.s, left - width(text, "text") - 10, y + 5, yule.mark() == TradePage.MarkKind.UP, this.P);
            } else if (stepper && this.v.yuleHeld() != null) {
               this.putMicro(
                  TradePage.tr(this.L, "yule.held", TradePage.grouped(this.v.yuleHeld())), x + 23 + lw, y + 6, this.P.textMute, CloverTexelSurface.Align.LEFT
               );
            }
         }
      }

      private int lockBand(int x, int w, String title, String word) {
         int y = 45;
         int h = 62 - y;
         CloverUiThemes.Tones g = this.P.gold;
         this.s.rect(x + 1, y, w - 2, h + 1, this.P.ink);
         this.s.rect(x + 2, y + 1, w - 4, h, CloverTexelSurface.mix(g.b(), g.d(), 0.25));
         this.s.hline(x + 2, y + 1, w - 4, g.l());
         this.s.hline(x + 2, y + h - 1, w - 4, g.d());
         this.s.sprite(x + 6, y + 3, TradePage.SHUT_LOCK, Map.of('k', this.P.ink, 'd', g.d()));
         int tw = this.s.type(title.toUpperCase(Locale.ROOT), x + 20, y + 5, CloverTexelSurface.Text.of("text").tracking(2).colour(this.P.ink));
         StatSheetPaint.type(
            this.s,
            word.toUpperCase(Locale.ROOT),
            x + w - 7,
            y + 6,
            CloverTexelSurface.Text.of("micro").tracking(1).align(CloverTexelSurface.Align.RIGHT).colour(this.P.ink)
         );
         return x + 20 + tw;
      }

      private void column(
         TradePage.SideView side, int x, String title, String whose, boolean take, boolean done, @Nullable String hover, TradePage.RegionSink sink
      ) {
         int w = 246;
         int y0 = 62;
         String lockState = side.accepted() ? "accepted" : (side.locked() ? "locked" : "open");
         boolean banded = !done && side.locked();
         int end = banded
            ? this.lockBand(x, w, title, TradePage.tr(this.L, "lock." + lockState))
            : this.rule(x + 2, 49, w - (done ? 4 : 17), title, done ? null : TradePage.tr(this.L, "lock." + lockState), this.P.textMute);
         if (done || this.v.phase() == TradePage.Phase.CONFIRM) {
            if (banded) {
               this.s.rect(end + 3, 47, 11, 11, this.P.ink);
            }

            TrinketTip.mark(this.s, end + 5, 49, "theirs".equals(whose), this.P);
         }

         if (!done && !side.locked()) {
            this.s
               .sprite(x + w - 11, 46, TradePage.OPEN_LOCK, Map.of('k', this.P.ink, 'l', this.P.goldDim.l(), 'b', this.P.goldDim.b(), 'd', this.P.goldDim.d()));
         }

         StatSheetPaint.band(this.s, x, y0, w, 306, this.P, false);
         if (side.locked()) {
            this.s.tint(x + 1, y0 + 1, w - 2, 304, this.P.gold.b(), 0.07);
         }

         if (side.locked()) {
            StatSheetPaint.rim(this.s, x, y0, w, 306, this.P, 2, this.P.gold, false);
         } else {
            StatSheetPaint.rim(this.s, x, y0, w, 306, this.P, 2, this.P.goldDim, true);
         }

         int ix = x + 4;
         int iw = w - 8;
         String pre = "trade." + whose + ".";
         int tCount = 0;

         for (TradePage.TrinketRow r : side.trinkets()) {
            if (r.mark() != TradePage.MarkKind.REMOVED) {
               tCount++;
            }
         }

         this.sectionHead(ix, iw, TradePage.tr(this.L, "section.trinkets"), tCount, 8, side.removedTrinkets(), y0 + 5);

         for (int i = 0; i < side.trinkets().size(); i++) {
            int ry = y0 + 13 + i * 19;
            this.trinketRow(side.trinkets().get(i), ix, ry, iw, pre + "t.", take, false, "theirs".equals(whose), hover, sink);
         }

         boolean open = !done && this.v.phase() != TradePage.Phase.CONFIRM;
         if (open) {
            int slotCol = CloverTexelSurface.mix(this.P.band, this.P.goldDim.d(), 0.55);

            for (int i = side.trinkets().size(); i < 8; i++) {
               int ry = y0 + 13 + i * 19;
               this.s.hline(ix + 3, ry, 18, slotCol);
               this.s.hline(ix + 3, ry + 17, 18, slotCol);
               this.s.vline(ix + 3, ry, 18, slotCol);
               this.s.vline(ix + 20, ry, 18, slotCol);
            }
         }

         if (side.trinkets().isEmpty()) {
            this.noneText(x + w / 2, y0 + 13 + 76 - 6, !done && this.v.phase() != TradePage.Phase.CONFIRM && !side.locked() ? whose : "final");
         }

         int fy = y0 + 13 + 152 + 4;
         this.s.hline(ix, fy - 3, iw, this.P.goldDim.d());
         int fCount = 0;

         for (TradePage.FoodRow f : side.food()) {
            if (f.mark() != TradePage.MarkKind.REMOVED) {
               fCount++;
            }
         }

         this.sectionHead(ix, iw, TradePage.tr(this.L, "section.food"), fCount, 6, side.removedFood(), fy);

         for (int i = 0; i < side.food().size(); i++) {
            TradePage.FoodRow fx = side.food().get(i);
            int tx = ix + i % 2 * 120;
            int ty = fy + 8 + i / 2 * 36;
            this.foodTile(fx, tx, ty, pre + "f." + fx.item(), take, hover, sink);
         }

         if (open) {
            int emptyTile = CloverTexelSurface.mix(this.P.band, this.P.page.l(), 0.14);

            for (int i = side.food().size(); i < 6; i++) {
               this.s.rect(ix + i % 2 * 120, fy + 8 + i / 2 * 36, 118, 35, emptyTile);
            }
         }

         if (side.food().isEmpty()) {
            this.noneText(x + w / 2, fy + 8 + 36 + 12, !done && this.v.phase() != TradePage.Phase.CONFIRM && !side.locked() ? whose : "final");
         }

         this.yuleRow(side.yule(), ix, fy + 8 + 108 + 1, iw, take && this.v.yuleHeld() != null, hover, sink);
      }

      private void sectionHead(int ix, int iw, String label, int n, int limit, int removed, int hy) {
         this.putMicro(label, ix + 2, hy, this.P.head, CloverTexelSurface.Align.LEFT);
         int cw = this.putMicro(TradePage.tr(this.L, "section.count", n, limit), ix + iw - 2, hy, this.P.textDim, CloverTexelSurface.Align.RIGHT);
         if (removed > 0) {
            this.putMicro(TradePage.tr(this.L, "section.removed", removed), ix + iw - 9 - cw, hy, this.P.down, CloverTexelSurface.Align.RIGHT);
         }
      }

      private void noneText(int cx, int cy, String suffix) {
         this.putText(TradePage.tr(this.L, "section.none." + suffix), cx, cy, this.P.textMute, CloverTexelSurface.Align.CENTRE, null);
      }

      private void picker(int x, @Nullable String hover, TradePage.RegionSink sink) {
         TradePage.PickerView p = this.v.picker();
         if (p != null) {
            int w = 246;
            int y0 = 62;
            boolean food = "food".equals(p.tab());
            int offered = 0;
            if (food) {
               for (TradePage.FoodRow f : p.food()) {
                  if (f.offered() > 0) {
                     offered++;
                  }
               }
            } else {
               for (TradePage.TrinketRow r : p.trinkets()) {
                  if (r.offered()) {
                     offered++;
                  }
               }
            }

            this.rule(x + 2, 49, w - 4, TradePage.tr(this.L, "picker.title"), TradePage.tr(this.L, "picker.offered", offered, food ? 6 : 8), this.P.head);
            StatSheetPaint.band(this.s, x, y0, w, 306, this.P, false);
            StatSheetPaint.rim(this.s, x, y0, w, 306, this.P, 2, this.P.leaf, true);
            int tradable = 0;

            for (TradePage.TrinketRow rx : p.trinkets()) {
               if (rx.blocked() == null) {
                  tradable++;
               }
            }

            this.button(
               "trade.pick.tab.trinkets",
               x + 4,
               y0 + 4,
               118,
               15,
               TradePage.tr(this.L, "picker.tab.trinkets", tradable),
               !food ? "on" : "idle",
               false,
               hover,
               sink
            );
            this.button(
               "trade.pick.tab.food",
               x + 4 + 120,
               y0 + 4,
               118,
               15,
               TradePage.tr(this.L, "picker.tab.food", p.food().size()),
               food ? "on" : "idle",
               false,
               hover,
               sink
            );
            int ly = y0 + 24;
            int ix = x + 4;
            int iw = w - 14;
            if (!food) {
               if (p.trinkets().isEmpty()) {
                  this.putText(TradePage.tr(this.L, "picker.empty.trinkets"), x + w / 2, ly + 40, this.P.textMute, CloverTexelSurface.Align.CENTRE, null);
               }

               ScrollRail rail = TradePage.pickerRail(this.v, x);
               int first = rail.clamp(p.first());
               int end = rail.end(first);

               for (int idx = first; idx < end; idx++) {
                  TradePage.TrinketRow row = p.trinkets().get(idx);
                  int ry = ly + (idx - first) * 19;
                  if (row.offered()) {
                     this.s.tint(ix, ry, iw, 18, this.P.gold.b(), 0.14);
                     this.s.rect(ix, ry, 2, 18, this.P.gold.l());
                  }

                  this.trinketRow(row, ix, ry, iw, "trade.pick.t.", false, true, false, hover, sink);
               }

               if (rail.thumb(first) != null) {
                  rail.paint(this.s, this.P, first);
                  sink.add("trade.rail.pick", rail.x() - 2, rail.y(), 7, rail.h(), "pointer", null, false, false);
               }
            } else {
               if (p.food().isEmpty()) {
                  this.putText(TradePage.tr(this.L, "picker.empty.food"), x + w / 2, ly + 40, this.P.textMute, CloverTexelSurface.Align.CENTRE, null);
               }

               for (int i = 0; i < p.food().size(); i++) {
                  TradePage.FoodRow fx = p.food().get(i);
                  int ry = ly + i * 40;
                  boolean on = fx.offered() > 0;
                  int fw = iw + 6;
                  String rid = "trade.pick.f." + fx.item();
                  this.s.rect(ix, ry, fw, 38, rid.equals(hover) ? this.P.rowHover : CloverTexelSurface.mix(this.P.band, this.P.page.l(), 0.45));
                  this.s.hline(ix, ry, fw, this.P.ink);
                  if (on) {
                     this.s.tint(ix, ry, fw, 38, this.P.gold.b(), 0.1);
                     this.s.rect(ix, ry, 2, 38, this.P.gold.l());
                  }

                  sink.add(rid, ix, ry, fw, 38, null, new TradePage.TipSpec(false, null, false, fx, fx.offered(), false, 0, 0), true, false);
                  TradePage.foodIcon(this.s, fx.item(), ix + 4, ry + 3);
                  List<String> lines = StatSheetPaint.wrapWords(fx.name(), "text", fw - 110, null);
                  int shownLines = Math.min(2, lines.size());

                  for (int k = 0; k < shownLines; k++) {
                     this.putText(
                        lines.get(k),
                        ix + 40,
                        ry + (shownLines > 1 ? 4 : 9) + k * 9,
                        on ? this.P.hi : this.P.text,
                        CloverTexelSurface.Align.LEFT,
                        this.P.textShadow
                     );
                  }

                  this.putMicro(TradePage.tr(this.L, "food.held", fx.held()), ix + 40, ry + 27, this.P.textMute, CloverTexelSurface.Align.LEFT);
                  int bx = ix + fw - 66;
                  this.signButton("trade.pick.f.minus." + fx.item(), bx, ry + 11, 17, false, fx.offered() <= 0, hover, sink);
                  this.putDisplay(
                     Integer.toString(fx.offered()), bx + 32, ry + 15, on ? this.P.hi : this.P.textMute, CloverTexelSurface.Align.CENTRE, this.P.ink, null
                  );
                  this.signButton("trade.pick.f.plus." + fx.item(), bx + 47, ry + 11, 17, true, fx.offered() >= fx.held() || !on && offered >= 6, hover, sink);
               }
            }
         }
      }

      private void statusStrip() {
         int x = this.x0;
         int w = this.w0;
         int y = 372;
         TradePage.StatusLine line = TradePage.statusLine(this.v, this.L);
         boolean warn = "warn".equals(line.tone()) || "out".equals(line.tone());
         boolean lit = warn && this.v.cooldown() > 0 && (int)Math.floor(this.v.t() * 4.0) % 2 == 0;
         StatSheetPaint.band(this.s, x, y, w, 20, this.P, false);
         if (warn) {
            this.s.tint(x + 1, y + 1, w - 2, 18, this.P.down, lit ? 0.34 : 0.18);
         }

         StatSheetPaint.rim(this.s, x, y, w, 20, this.P, 2, warn ? warnGold(this.P) : ("gold".equals(line.tone()) ? this.P.gold : this.P.goldDim), true);
         if ("out".equals(line.tone())) {
            List<String> lines = StatSheetPaint.wrapWords(line.text().toUpperCase(Locale.ROOT), "micro", w - 16, 1);
            int n = Math.min(2, lines.size());

            for (int i = 0; i < n; i++) {
               this.putMicro(lines.get(i), x + 8, y + (n > 1 ? 3 : 7) + i * 7, this.P.bright, CloverTexelSurface.Align.LEFT);
            }
         } else {
            this.putText(
               line.text(),
               x + 9,
               y + 6,
               warn ? this.P.bright : ("gold".equals(line.tone()) ? this.P.hi : this.P.textDim),
               CloverTexelSurface.Align.LEFT,
               this.P.textShadow
            );
            if (line.right() != null) {
               this.putMicro(line.right(), x + w - 9, y + 8, this.P.bright, CloverTexelSurface.Align.RIGHT);
            }
         }
      }

      private void bottomRow(@Nullable String hover, TradePage.RegionSink sink) {
         int y = 398;
         int h = 22;
         if (this.v.mode() == TradePage.Mode.DONE) {
            this.button(
               "trade.close", this.x0 + TradePage.SLOT_ADD[0], y, TradePage.SLOT_ADD[1], h, TradePage.tr(this.L, "button.close"), "idle", true, hover, sink
            );
         } else {
            this.button(
               "trade.cancel",
               this.x0 + TradePage.SLOT_CANCEL[0],
               y,
               TradePage.SLOT_CANCEL[1],
               h,
               TradePage.tr(this.L, this.v.cancelArm() ? "button.cancel_again" : "button.cancel"),
               this.v.cancelArm() ? "warn" : "idle",
               true,
               hover,
               sink
            );
            TradePage.SideView me = this.v.mine();
            if (this.v.phase() == TradePage.Phase.CONFIRM) {
               this.button(
                  "trade.unlock",
                  this.x0 + TradePage.SLOT_CHANGE[0],
                  y,
                  TradePage.SLOT_CHANGE[1],
                  h,
                  TradePage.tr(this.L, "button.change"),
                  "idle",
                  true,
                  hover,
                  sink
               );
               int ax = this.x0 + TradePage.SLOT_ACCEPT[0];
               int aw = TradePage.SLOT_ACCEPT[1];
               if (me != null && me.accepted()) {
                  StatSheetPaint.band(this.s, ax, y, aw, h, this.P, false);
                  StatSheetPaint.rim(this.s, ax, y, aw, h, this.P, 2, this.P.gold, true);
                  WornSeal.paint(this.s, ax + 9, y + 6, this.P);
                  this.putMicro(TradePage.tr(this.L, "button.accepted"), ax + 24, y + 9, this.P.gold.l(), CloverTexelSurface.Align.LEFT);
               } else {
                  this.button(
                     "trade.accept",
                     ax,
                     y,
                     aw,
                     h,
                     TradePage.tr(this.L, this.v.roomShort() > 0 ? "button.no_room" : "button.accept_trade"),
                     this.v.armed() && this.v.roomShort() == 0 ? "primary" : "off",
                     true,
                     hover,
                     sink
                  );
               }
            } else {
               boolean locked = me != null && me.locked();
               this.button(
                  "trade.add",
                  this.x0 + TradePage.SLOT_ADD[0],
                  y,
                  TradePage.SLOT_ADD[1],
                  h,
                  TradePage.tr(this.L, this.v.picker() != null ? "button.done_adding" : "button.add"),
                  locked ? "off" : "idle",
                  true,
                  hover,
                  sink
               );
               int lx = this.x0 + TradePage.SLOT_LOCK[0];
               int lw = TradePage.SLOT_LOCK[1];
               if (locked) {
                  this.button("trade.unlock", lx, y, lw, h, TradePage.tr(this.L, "button.unlock"), "idle", true, hover, sink);
               } else if (this.v.cooldown() > 0) {
                  this.button("trade.lock", lx, y, lw, h, TradePage.tr(this.L, "button.wait", this.v.cooldown()), "off", true, hover, sink);
               } else {
                  boolean noRoom = this.v.roomShort() > 0;
                  boolean empty = !noRoom && TradePage.isEmpty(me) && TradePage.isEmpty(this.v.theirs());
                  boolean off = noRoom || empty;
                  boolean look = !off && TradePage.mustCheck(this.v);
                  String label = noRoom ? "button.no_room" : (empty ? "button.nothing" : (look ? "button.lock_check" : "button.lock"));
                  this.button("trade.lock", lx, y, lw, h, TradePage.tr(this.L, label), off ? "off" : (look ? "check" : "primary"), true, hover, sink);
               }
            }
         }
      }

      private void leavePrompt(@Nullable String hover, TradePage.RegionSink sink) {
         int bw = 250;
         int bh = 100;
         int bx = this.x0 + (this.w0 - bw) / 2;
         int by = 150;
         this.s.tint(this.x0 - 2, 43, this.w0 + 4, 380, this.P.ink, 0.6);
         StatSheetPaint.dropShadow(this.s, bx, by, bw, bh, this.P, 3);
         StatSheetPaint.band(this.s, bx, by, bw, bh, this.P, true);
         StatSheetPaint.rim(this.s, bx, by, bw, bh, this.P, 2, warnGold(this.P), true);
         this.putDisplay(TradePage.tr(this.L, "leave.title"), this.x0 + this.w0 / 2, by + 16, this.P.head, CloverTexelSurface.Align.CENTRE, this.P.ink, 1);
         this.putText(TradePage.tr(this.L, "leave.body"), this.x0 + this.w0 / 2, by + 40, this.P.bright, CloverTexelSurface.Align.CENTRE, this.P.textShadow);
         this.button("trade.leave.stay", bx + 16, by + bh - 36, 106, 22, TradePage.tr(this.L, "button.stay"), "primary", false, hover, sink);
         this.button("trade.leave.go", bx + bw - 122, by + bh - 36, 106, 22, TradePage.tr(this.L, "button.leave"), "idle", false, hover, sink);
      }

      private void person(String name, String label, boolean party, int x, int y, boolean lit) {
         int cx = x + this.putText(name, x, y, lit ? this.P.hi : this.P.text, CloverTexelSurface.Align.LEFT, this.P.textShadow) + 8;
         if (!label.isEmpty()) {
            cx += this.putMicro(label, cx, y + 1, this.P.textDim, CloverTexelSurface.Align.LEFT) + 8;
         }

         if (party) {
            StatSheetPaint.cloverBullet(this.s, cx, y + 1, this.P);
            this.putMicro(TradePage.tr(this.L, "row.party"), cx + 10, y + 1, this.P.leaf.hOrL(), CloverTexelSurface.Align.LEFT);
         }
      }

      private void timer(String text, int right, int y, int seconds, int of) {
         boolean low = seconds <= 5;
         this.putMicro(text, right, y, low ? this.P.down : this.P.head, CloverTexelSurface.Align.RIGHT);
         this.s.rect(right - 40, y + 8, 40, 2, this.P.track);
         int fw = Math.max(1, (int)Math.round(40.0 * Math.min(1.0, (double)seconds / Math.max(1, of))));
         this.s.rect(right - 40, y + 8, fw, 2, low ? this.P.down : this.P.gold.b());
      }

      private void idle(@Nullable String hover, TradePage.RegionSink sink) {
         TradePage.IdleLayout D = TradePage.idleLayout(this.v, this.x0, this.w0);
         int rw = this.w0 - 6;
         if (!this.v.incoming().isEmpty()) {
            int active = 0;

            for (TradePage.IncomingRow r : this.v.incoming()) {
               if (!r.expired()) {
                  active++;
               }
            }

            this.rule(this.x0 + 2, 49, this.w0 - 4, TradePage.tr(this.L, "requests"), TradePage.tr(this.L, "requests.count", active), this.P.head);
            int first = D.inRail().clamp(this.v.incomingFirst());
            int end = D.inRail().end(first);

            for (int idx = first; idx < end; idx++) {
               TradePage.IncomingRow rx = this.v.incoming().get(idx);
               int ry = D.inY() + (idx - first) * 25;
               StatSheetPaint.band(this.s, this.x0, ry, rw, 23, this.P, !rx.expired());
               if (rx.expired()) {
                  this.s.tint(this.x0 + 1, ry + 1, rw - 2, 21, this.P.ink, 0.35);
                  this.person(rx.name(), rx.label(), rx.party(), this.x0 + 9, ry + 8, false);
                  this.putMicro(TradePage.tr(this.L, "row.expired"), this.x0 + rw - 9, ry + 9, this.P.textMute, CloverTexelSurface.Align.RIGHT);
               } else {
                  this.person(rx.name(), rx.label(), rx.party(), this.x0 + 9, ry + 8, true);
                  this.button("trade.req.deny." + rx.id(), this.x0 + rw - 54, ry + 3, 50, 17, TradePage.tr(this.L, "button.deny"), "idle", false, hover, sink);
                  this.button(
                     "trade.req.accept." + rx.id(), this.x0 + rw - 118, ry + 3, 60, 17, TradePage.tr(this.L, "button.accept"), "primary", false, hover, sink
                  );
                  this.timer(TradePage.tr(this.L, "request.seconds", rx.seconds()), this.x0 + rw - 126, ry + 6, rx.seconds(), this.v.requestSeconds());
               }
            }

            if (D.inRail().thumb(first) != null) {
               D.inRail().paint(this.s, this.P, first);
               sink.add("trade.rail.in", D.inRail().x() - 2, D.inRail().y(), 7, D.inRail().h(), "pointer", null, false, false);
            }
         }

         this.rule(
            this.x0 + 2,
            D.playersY(),
            this.w0 - 4,
            TradePage.tr(this.L, "players"),
            TradePage.tr(this.L, "players.count", this.v.players().size()),
            this.P.head
         );
         int sy = D.playersY() + 13;
         StatSheetPaint.well(this.s, this.x0, sy, 190, 15, this.P, this.P.well);
         if (this.v.searchFocus()) {
            StatSheetPaint.rim(this.s, this.x0, sy, 190, 15, this.P, 1, this.P.gold, true);
         }

         this.s.sprite(this.x0 + 5, sy + 4, TradePage.LENS, Map.of('k', this.P.ink, 'l', this.v.searchFocus() ? this.P.gold.l() : this.P.goldDim.l()));
         int tw = !this.v.search().isEmpty() ? this.putText(this.v.search(), this.x0 + 17, sy + 4, this.P.hi, CloverTexelSurface.Align.LEFT, null) : 0;
         if (this.v.search().isEmpty() && !this.v.searchFocus()) {
            this.putText(TradePage.tr(this.L, "search.hint"), this.x0 + 17, sy + 4, this.P.textMute, CloverTexelSurface.Align.LEFT, null);
         }

         if (this.v.searchFocus() && (int)Math.floor(this.v.t() * 2.0) % 2 == 0) {
            this.s.vline(this.x0 + 18 + tw, sy + 3, 9, this.P.gold.l());
         }

         sink.add("trade.search", this.x0, sy, 190, 15, "text", null, true, false);
         this.putMicro(
            TradePage.tr(this.L, "range", this.v.nearRange(), this.v.partyRange()),
            this.x0 + this.w0 - 2,
            sy + 5,
            this.P.textMute,
            CloverTexelSurface.Align.RIGHT
         );
         if (D.players().isEmpty()) {
            String title = this.v.players().isEmpty() ? TradePage.tr(this.L, "empty.title") : null;
            StatSheetPaint.band(this.s, this.x0, D.listY(), this.w0, 96, this.P, true);
            if (title != null) {
               this.putDisplay(title, this.x0 + 16, D.listY() + 16, this.P.head, CloverTexelSurface.Align.LEFT, this.P.ink, 1);
            }

            String body = title != null
               ? TradePage.tr(this.L, "empty.body", this.v.nearRange(), this.v.partyRange())
               : TradePage.tr(this.L, "search.none", this.v.search());
            List<String> lines = StatSheetPaint.wrapWords(body, "text", this.w0 - 42, null);

            for (int i = 0; i < lines.size(); i++) {
               this.putText(lines.get(i), this.x0 + 16, D.listY() + (title != null ? 39 : 20) + i * 12, this.P.textDim, CloverTexelSurface.Align.LEFT, null);
            }
         } else {
            int first = D.rail().clamp(this.v.playersFirst());
            int end = D.rail().end(first);

            for (int idxx = first; idxx < end; idxx++) {
               TradePage.PlayerRow p = D.players().get(idxx);
               int ry = D.listY() + (idxx - first) * 25;
               boolean asked = this.v.outgoing() != null && this.v.outgoing().id().equals(p.id());
               String rid = "trade.row." + p.id();
               boolean hov = rid.equals(hover) || ("trade.ask." + p.id()).equals(hover);
               StatSheetPaint.band(this.s, this.x0, ry, rw, 23, this.P, asked);
               if (hov && !asked) {
                  this.s.rect(this.x0 + 1, ry + 2, rw - 2, 19, this.P.rowHover);
               }

               sink.add(rid, this.x0, ry, rw, 23, null, null, false, false);
               this.person(p.name(), p.label(), p.party(), this.x0 + 9, ry + 8, asked || hov);
               if (asked) {
                  this.button("trade.ask.withdraw", this.x0 + rw - 66, ry + 3, 62, 17, TradePage.tr(this.L, "button.withdraw"), "idle", false, hover, sink);
                  this.timer(
                     TradePage.tr(this.L, "row.asked", this.v.outgoing().seconds()),
                     this.x0 + rw - 74,
                     ry + 6,
                     this.v.outgoing().seconds(),
                     this.v.requestSeconds()
                  );
               } else {
                  String btnState = !p.busy() && this.v.outgoing() == null && !this.v.askBlocked() ? (hov ? "primary" : "idle") : "off";
                  this.button("trade.ask." + p.id(), this.x0 + rw - 66, ry + 3, 62, 17, TradePage.tr(this.L, "button.request"), btnState, false, hover, sink);
                  this.putMicro(
                     p.busy() ? TradePage.tr(this.L, "row.busy") : TradePage.tr(this.L, "row.blocks", p.distance()),
                     this.x0 + rw - 74,
                     ry + 9,
                     p.busy() ? this.P.head : this.P.textMute,
                     CloverTexelSurface.Align.RIGHT
                  );
               }
            }

            if (D.rail().thumb(first) != null) {
               D.rail().paint(this.s, this.P, first);
               sink.add("trade.rail.players", D.rail().x() - 2, D.rail().y(), 7, D.rail().h(), "pointer", null, false, false);
            }
         }
      }

      private void cancelled(@Nullable String hover, TradePage.RegionSink sink) {
         int bx = this.x0 + 50;
         int bw = this.w0 - 100;
         int by = 118;
         int bh = 136;
         StatSheetPaint.band(this.s, bx, by, bw, bh, this.P, true);
         StatSheetPaint.rim(this.s, bx, by, bw, bh, this.P, 2, warnGold(this.P), true);
         this.putDisplay(TradePage.tr(this.L, "cancel.title"), this.x0 + this.w0 / 2, by + 20, this.P.head, CloverTexelSurface.Align.CENTRE, this.P.ink, 1);
         TradePage.CancelInfo c = this.v.cancel();
         String reasonLine = c != null ? TradePage.tr(this.L, "cancel." + c.reason(), c.args().toArray()) : TradePage.tr(this.L, "cancel.nothing");
         List<String> why = StatSheetPaint.wrapWords(reasonLine, "text", bw - 40, null);
         List<String> nothing = StatSheetPaint.wrapWords(TradePage.tr(this.L, "cancel.nothing"), "text", bw - 40, null);
         int total = why.size() + nothing.size();

         for (int i = 0; i < total; i++) {
            String line = i < why.size() ? why.get(i) : nothing.get(i - why.size());
            this.putText(
               line,
               this.x0 + this.w0 / 2,
               by + 48 + i * 13,
               i < why.size() ? this.P.bright : this.P.textDim,
               CloverTexelSurface.Align.CENTRE,
               this.P.textShadow
            );
         }

         this.button("trade.close", this.x0 + (this.w0 - 140) / 2, by + bh - 34, 140, 22, TradePage.tr(this.L, "button.close"), "idle", false, hover, sink);
      }
   }

   public static enum Phase {
      OFFER,
      CONFIRM,
      DONE;
   }

   public record PickerView(String tab, int first, List<TradePage.TrinketRow> trinkets, List<TradePage.FoodRow> food) {
   }

   public record PieceMeta(String base, String rarity, String name, String rarityName, int order) {
   }

   public record PlayerRow(String id, String name, String label, boolean party, int distance, boolean busy) {
   }

   public record Press(@Nullable String id, @Nullable TradePage.RegionInfo info, int x, int y, boolean keys, boolean held, boolean step) {
   }

   public record PressOutcome(@Nullable String why, TradePage.Guard guard) {
      public boolean allowed() {
         return this.why == null;
      }
   }

   public record RegionInfo(StatSheetLayout.Region rect, @Nullable String cursor, @Nullable TradePage.TipSpec tip, boolean focusable, int col, boolean bar) {
      public String id() {
         return this.rect.id();
      }
   }

   @FunctionalInterface
   private interface RegionSink {
      void add(String var1, int var2, int var3, int var4, int var5, @Nullable String var6, @Nullable TradePage.TipSpec var7, boolean var8, boolean var9);
   }

   public record SideView(
      List<TradePage.TrinketRow> trinkets,
      List<TradePage.FoodRow> food,
      List<TradePage.FoodRow> foodOut,
      int removedTrinkets,
      int removedFood,
      @Nullable TradePage.YuleRow yule,
      boolean locked,
      boolean accepted
   ) {
   }

   public record State(TradePage.View view, TradePage.Badge badge, TradePage.CompareFn compare, Consumer<List<TradePage.RegionInfo>> onPaint) {
      public Object look(boolean open) {
         int blink = (int)Math.floor(this.view.t() * 4.0) % 2;
         if (!open) {
            return this.badge;
         } else {
            int caret = (int)Math.floor(this.view.t() * 2.0) % 2;
            TradePage.View still = new TradePage.View(
               0.0,
               this.view.hover(),
               this.view.focus(),
               this.view.mode(),
               this.view.notice(),
               this.view.unseen(),
               this.view.search(),
               this.view.searchFocus(),
               this.view.players(),
               this.view.playersFirst(),
               this.view.incoming(),
               this.view.incomingFirst(),
               this.view.outgoing(),
               this.view.askBlocked(),
               this.view.requestSeconds(),
               this.view.nearRange(),
               this.view.partyRange(),
               this.view.phase(),
               this.view.partnerName(),
               this.view.mine(),
               this.view.theirs(),
               this.view.picker(),
               this.view.cooldown(),
               this.view.changeBy(),
               this.view.yuleHeld(),
               this.view.yuleEdit(),
               this.view.reopened(),
               this.view.roomShort(),
               this.view.armed(),
               this.view.acceptCleared(),
               this.view.theyUnlocked(),
               this.view.leave(),
               this.view.cancelArm(),
               this.view.cancel()
            );
            boolean blinks = this.view.mode() == TradePage.Mode.TRADE
               && (hasFreshMark(this.view.mine()) || hasFreshMark(this.view.theirs()) || this.view.cooldown() > 0 || this.badge == TradePage.Badge.CHANGED);
            boolean carets = this.view.mode() == TradePage.Mode.IDLE && this.view.searchFocus()
               || this.view.mode() == TradePage.Mode.TRADE && this.view.yuleEdit() != null;
            return Arrays.asList(still, this.badge, blinks ? blink : 0, carets ? caret : 0);
         }
      }

      private static boolean hasFreshMark(@Nullable TradePage.SideView side) {
         if (side == null) {
            return false;
         } else {
            for (TradePage.TrinketRow r : side.trinkets()) {
               if (r.fresh() || r.out() != null && r.out().fresh()) {
                  return true;
               }
            }

            for (TradePage.FoodRow f : side.food()) {
               if (f.fresh()) {
                  return true;
               }
            }

            return side.yule() != null && side.yule().fresh();
         }
      }
   }

   public record StatusLine(String text, String tone, @Nullable String right) {
   }

   public record TipSpec(
      boolean trinket,
      @Nullable TradePage.TrinketRow trinketRow,
      boolean worn,
      @Nullable TradePage.FoodRow foodRow,
      int foodCount,
      boolean theirs,
      int x1,
      int x2
   ) {
   }

   public record TrinketRow(
      String key,
      String id,
      String base,
      String rarity,
      String name,
      String rarityName,
      int order,
      TradePage.MarkKind mark,
      @Nullable String was,
      boolean fresh,
      @Nullable TradePage.TrinketRow out,
      boolean offered,
      @Nullable String blocked
   ) {
      public TradePage.TrinketRow withOut(@Nullable TradePage.TrinketRow removed) {
         return new TradePage.TrinketRow(
            this.key,
            this.id,
            this.base,
            this.rarity,
            this.name,
            this.rarityName,
            this.order,
            this.mark,
            this.was,
            this.fresh,
            removed,
            this.offered,
            this.blocked
         );
      }
   }

   public record View(
      double t,
      @Nullable String hover,
      @Nullable String focus,
      TradePage.Mode mode,
      boolean notice,
      boolean unseen,
      String search,
      boolean searchFocus,
      List<TradePage.PlayerRow> players,
      int playersFirst,
      List<TradePage.IncomingRow> incoming,
      int incomingFirst,
      @Nullable TradePage.Outgoing outgoing,
      boolean askBlocked,
      int requestSeconds,
      int nearRange,
      int partyRange,
      TradePage.Phase phase,
      String partnerName,
      @Nullable TradePage.SideView mine,
      @Nullable TradePage.SideView theirs,
      @Nullable TradePage.PickerView picker,
      int cooldown,
      @Nullable String changeBy,
      @Nullable Long yuleHeld,
      @Nullable String yuleEdit,
      @Nullable String reopened,
      int roomShort,
      boolean armed,
      @Nullable String acceptCleared,
      boolean theyUnlocked,
      boolean leave,
      boolean cancelArm,
      @Nullable TradePage.CancelInfo cancel
   ) {
   }

   public record YuleRow(long amount, TradePage.MarkKind mark, long was, boolean fresh) {
   }
}
