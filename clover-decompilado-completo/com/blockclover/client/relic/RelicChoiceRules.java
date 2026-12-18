package com.blockclover.client.relic;

import com.blockclover.client.ui.paint.StatSheetLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntSupplier;
import org.jspecify.annotations.Nullable;

public final class RelicChoiceRules {
   public static final double OPEN_S = 2.8;
   public static final double SCROLL_OPEN_S = 0.5;
   public static final double ASK_GUARD_S = 0.7;
   public static final double TAKEN_S = 3.2;
   public static final List<String> GRIMOIRES = List.of("asta", "yuno", "mimosa", "noelle", "sekke", "lotus", "mars", "magna", "heath", "luck", "revchi");
   private static final Map<String, int[]> LEVELS_FIXTURE = Map.of(
      "vault_three_vows", new int[]{9, 10}, "hideout_cinder_kiln", new int[]{8, 9}, "hideout_hollow_belfry", new int[]{8, 9}
   );
   public static IntSupplier partyMax = () -> 4;

   private RelicChoiceRules() {
   }

   @Nullable
   public static RelicChoiceRules.Place place(@Nullable String id) {
      if (id == null) {
         return null;
      } else {
         RelicCatalog cat = RelicCatalog.get();
         List<String> offers = new ArrayList<>();

         for (RelicCatalog.Tome t : cat.tomes) {
            if (id.equals(sourcePlace(t.source(), "dungeon:"))) {
               offers.add(t.id());
            }
         }

         boolean tome = !offers.isEmpty();
         if (!tome) {
            for (RelicCatalog.Scroll s : cat.scrolls) {
               if (id.equals(sourcePlace(s.source(), "hideout:"))) {
                  offers.add(s.id());
               }
            }
         }

         if (offers.isEmpty()) {
            return null;
         } else {
            int[] levels = LEVELS_FIXTURE.getOrDefault(id, new int[]{0, 0});
            return new RelicChoiceRules.Place(id, tome, levels[0], levels[1], partyMax.getAsInt(), List.copyOf(offers));
         }
      }
   }

   @Nullable
   private static String sourcePlace(@Nullable String source, String prefix) {
      return source != null && source.startsWith(prefix) ? source.substring(prefix.length()) : null;
   }

   public static int tomeCardX(int sheetW, int cardW, int cardGap, int n, int i, boolean taken, double since) {
      int base = (int)Math.round((sheetW - (n * cardW + (n - 1) * cardGap)) / 2.0) + i * (cardW + cardGap);
      if (!taken) {
         return base;
      } else {
         int centre = (int)Math.round((sheetW - cardW) / 2.0);
         double g = Math.max(0.0, Math.min(1.0, (since - 0.5) / 0.4));
         return (int)Math.round(base + (centre - base) * g * g * (3.0 - 2.0 * g));
      }
   }

   public static boolean showTomeCard(boolean taken, boolean selected, double since) {
      return !taken || selected || since <= 0.5;
   }

   public static List<String> tomeOffer(List<String> options, Set<String> owned, int pickOfferCount) {
      List<String> out = new ArrayList<>();

      for (String id : options) {
         if (!owned.contains(id) && out.size() < pickOfferCount) {
            out.add(id);
         }
      }

      return List.copyOf(out);
   }

   public static int pickIndex(List<String> options, String id) {
      return options.indexOf(id);
   }

   public static String timeLeft(long ms, StatSheetLayout.Lang L, boolean shortForm) {
      long s = Math.max(0L, (long)Math.ceil(ms / 1000.0));
      long h = s / 3600L;
      long m = s % 3600L / 60L;
      long sec = s % 60L;
      String k = "blockclover.relic.time.";
      if (shortForm) {
         return h > 0L ? L.tr(k + "short_h", h) : (m > 0L ? L.tr(k + "short_min", m) : L.tr(k + "short_s", sec));
      } else {
         return h > 0L ? L.tr(k + "h_min", h, p2(m)) : (m > 0L ? L.tr(k + "min_s", m, p2(sec)) : L.tr(k + "s", sec));
      }
   }

   private static String p2(long n) {
      return String.format(Locale.ROOT, "%02d", n);
   }

   public static RelicChoiceRules.LockWords lockWords(@Nullable RelicChoiceRules.Lock lock, long now, StatSheetLayout.Lang L) {
      long left = lock != null ? lock.untilEpochMs() - now : 0L;
      if (left <= 0L) {
         return new RelicChoiceRules.LockWords(false, 0L, L.tr("blockclover.relic.lock.ready"));
      } else {
         String reason = L.tr("blockclover.relic.lock.reason." + (lock.death() ? "death" : "win"));
         return new RelicChoiceRules.LockWords(true, left, L.tr("blockclover.relic.lock.line", timeLeft(left, L, false), reason));
      }
   }

   public static String gateLine(List<RelicChoiceRules.Member> members, long now, StatSheetLayout.Lang L) {
      String k = "blockclover.relic.gate.";
      List<String> held = new ArrayList<>();
      int free = 0;
      boolean meLocked = false;

      for (RelicChoiceRules.Member m : members) {
         if (lockWords(m.lock(), now, L).locked()) {
            held.add(m.name());
            if (m.you()) {
               meLocked = true;
            }
         } else {
            free++;
         }
      }

      if (meLocked) {
         return L.tr(k + (free > 0 ? "you_locked" : "none_enter"));
      } else if (!held.isEmpty()) {
         String who = held.size() > 1 ? L.tr(k + "and", String.join(", ", held.subList(0, held.size() - 1)), held.get(held.size() - 1)) : held.get(0);
         return L.tr(k + "some_enter", free, members.size(), who);
      } else {
         return L.tr(k + (members.size() == 1 ? "solo_enter" : "all_enter"), members.size());
      }
   }

   public static boolean canEnter(List<RelicChoiceRules.Member> members, long now, StatSheetLayout.Lang L) {
      return canEnter(members, now, L, null);
   }

   public static boolean canEnter(List<RelicChoiceRules.Member> members, long now, StatSheetLayout.Lang L, @Nullable String refusal) {
      if (refusal != null && !refusal.isEmpty()) {
         return false;
      } else {
         for (RelicChoiceRules.Member m : members) {
            if (m.you() && lockWords(m.lock(), now, L).locked()) {
               return false;
            }
         }

         return true;
      }
   }

   public static double[] lecternBox(double ax, double ay, double az) {
      return new double[]{ax - 1.0, ay - 2.11, az - 1.25, ax + 1.0, ay + 1.15, az + 0.65};
   }

   public static double rayBoxHit(double ox, double oy, double oz, double dx, double dy, double dz, double maxDist, double[] box) {
      double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
      if (!(len < 1.0E-9) && !(maxDist < 0.0) && box.length >= 6) {
         double[] o = new double[]{ox, oy, oz};
         double[] d = new double[]{dx / len, dy / len, dz / len};
         double tMin = Double.NEGATIVE_INFINITY;
         double tMax = Double.POSITIVE_INFINITY;

         for (int k = 0; k < 3; k++) {
            if (Math.abs(d[k]) < 1.0E-9) {
               if (o[k] < box[k] || o[k] > box[k + 3]) {
                  return -1.0;
               }
            } else {
               double t0 = (box[k] - o[k]) / d[k];
               double t1 = (box[k + 3] - o[k]) / d[k];
               if (t0 > t1) {
                  double tmp = t0;
                  t0 = t1;
                  t1 = tmp;
               }

               tMin = Math.max(tMin, t0);
               tMax = Math.min(tMax, t1);
               if (tMax < tMin) {
                  return -1.0;
               }
            }
         }

         return !(tMax < 0.0) && !(tMin > maxDist) ? Math.max(0.0, tMin) : -1.0;
      } else {
         return -1.0;
      }
   }

   public static final class Choice {
      public final boolean tome;
      public RelicChoiceRules.Stage stage = RelicChoiceRules.Stage.OPEN;
      public double clock;
      public double openAt;
      public double takenAt;
      @Nullable
      public String sel;
      @Nullable
      public String took;
      public double ask = -1.0;

      public Choice(boolean tome) {
         this.tome = tome;
      }

      public boolean asking() {
         return this.ask >= 0.0;
      }

      public boolean opened() {
         return this.stage == RelicChoiceRules.Stage.OPEN && this.clock - this.openAt >= (this.tome ? 2.8 : 0.5);
      }

      public boolean live() {
         return this.opened() && !this.asking();
      }

      public boolean askReady() {
         return this.asking() && this.ask >= 0.7;
      }

      public void tick(double dt) {
         double d = Math.min(0.1, Math.max(0.0, dt));
         this.clock += d;
         if (this.asking()) {
            this.ask += d;
         }

         if (this.stage == RelicChoiceRules.Stage.TAKEN && this.clock - this.takenAt > 3.2) {
            this.stage = RelicChoiceRules.Stage.CLOSED;
         }
      }

      public RelicChoiceRules.Effect act(@Nullable String id) {
         if (id == null) {
            return RelicChoiceRules.Effect.NONE;
         } else if (id.equals("close")) {
            this.stage = RelicChoiceRules.Stage.CLOSED;
            this.ask = -1.0;
            return RelicChoiceRules.Effect.CLOSE;
         } else {
            if (!id.startsWith("card.") && !id.startsWith("turn.")) {
               if (id.equals("take")) {
                  if (this.sel != null && this.opened() && !this.asking()) {
                     this.ask = 0.0;
                  }
               } else if (id.equals("ask.no")) {
                  this.ask = -1.0;
               } else if (id.equals("ask.wait")) {
                  if (this.asking()) {
                     this.ask = 0.0;
                  }
               } else if (id.equals("ask.yes") && this.askReady() && this.opened() && this.took == null) {
                  this.stage = RelicChoiceRules.Stage.TAKEN;
                  this.takenAt = this.clock;
                  this.took = this.sel;
                  this.ask = -1.0;
                  return RelicChoiceRules.Effect.TAKE;
               }
            } else if (this.stage == RelicChoiceRules.Stage.OPEN && !this.asking()) {
               this.sel = id.substring(5);
            }

            return RelicChoiceRules.Effect.NONE;
         }
      }

      public RelicChoiceRules.Effect escape() {
         return this.act(this.asking() ? "ask.no" : "close");
      }

      public RelicChoiceRules.Effect enter() {
         return this.act(this.asking() ? "ask.yes" : "take");
      }
   }

   public static enum Effect {
      NONE,
      TAKE,
      CLOSE;
   }

   public record Lock(long untilEpochMs, boolean death) {
   }

   public record LockWords(boolean locked, long left, String line) {
   }

   public record Member(String name, String book, @Nullable RelicChoiceRules.Lock lock, boolean you) {
   }

   public record Place(String id, boolean tome, int levelMin, int levelMax, int partyMax, List<String> offers) {
      public String name() {
         return "relic.blockclover.dungeon." + this.id;
      }
   }

   public static enum Stage {
      OPEN,
      TAKEN,
      CLOSED;
   }
}
