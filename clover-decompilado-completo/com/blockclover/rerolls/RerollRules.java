package com.blockclover.rerolls;

import com.blockclover.ceremony.GrimoirePoolRules;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class RerollRules {
   public static final int MAX_SLOTS = 6;
   public static final int BAG_START_SLOTS = 1;
   public static final int MAX_COUNT = 999;
   public static final int NOT_HELD = -2;
   public static final int HELD_EQUIPPED = -1;

   private RerollRules() {
   }

   static boolean allowedInWorld(boolean privateWorld, RerollRules.Action action, String product) {
      return switch (action) {
         case ROLL_GRIMOIRE, ACCEPT, STORE, DENY -> !privateWorld;
         case ROLL_RACE, ROLL_STATUS, BAG_EQUIP, BAG_DISCARD -> true;
         case BUY -> !privateWorld || !"grimoire_reroll".equals(product);
         case CHOOSE_GRIMOIRE -> privateWorld;
      };
   }

   @Nullable
   static RerollRules.Outcome chooseGrimoire(RerollState s, String equipped, String book) {
      if (!equipped.isEmpty() && GrimoirePoolRules.entry(book) != null) {
         if (book.equals(s.pending())) {
            s = new RerollState(s.grimoire(), s.race(), s.status(), s.bag(), s.slots(), s.stored(), "");
         }

         if (book.equals(equipped)) {
            return new RerollRules.Outcome(s, null);
         } else {
            int slot = s.stored().indexOf(book);
            return slot < 0 ? new RerollRules.Outcome(s, book) : bagEquip(s, slot, equipped);
         }
      } else {
         return null;
      }
   }

   public static int count(RerollState s, RerollRules.Kind kind) {
      return switch (kind) {
         case GRIMOIRE -> s.grimoire();
         case RACE -> s.race();
         case STATUS -> s.status();
      };
   }

   public static RerollState give(RerollState s, RerollRules.Kind kind, int n) {
      int next = Math.clamp((long)count(s, kind) + n, 0, 999);
      return new RerollState(
         kind == RerollRules.Kind.GRIMOIRE ? next : s.grimoire(),
         kind == RerollRules.Kind.RACE ? next : s.race(),
         kind == RerollRules.Kind.STATUS ? next : s.status(),
         s.bag(),
         s.slots(),
         s.stored(),
         s.pending()
      );
   }

   public static RerollRules.Result canRoll(RerollState s, RerollRules.Kind kind, boolean hasBook) {
      if (kind == RerollRules.Kind.GRIMOIRE && !s.pending().isEmpty()) {
         return RerollRules.Result.PENDING;
      } else if (count(s, kind) <= 0) {
         return RerollRules.Result.NONE_LEFT;
      } else {
         return kind == RerollRules.Kind.GRIMOIRE && !hasBook ? RerollRules.Result.NO_BOOK : RerollRules.Result.OK;
      }
   }

   public static int heldAt(RerollState s, String equipped, String book) {
      if (book.isEmpty()) {
         return -2;
      } else if (book.equals(equipped)) {
         return -1;
      } else {
         int slot = s.stored().indexOf(book);
         return slot >= 0 ? slot : -2;
      }
   }

   public static RerollRules.GrimoireRoll rollGrimoire(RerollState s, String equipped, String book) {
      int held = heldAt(s, equipped, book);
      RerollState next = new RerollState(s.grimoire() - 1, s.race(), s.status(), s.bag(), s.slots(), s.stored(), held == -2 ? book : "");
      return new RerollRules.GrimoireRoll(next, held);
   }

   public static int freeSlot(List<String> stored) {
      return stored.indexOf("");
   }

   public static int used(List<String> stored) {
      return (int)stored.stream().filter(id -> !id.isEmpty()).count();
   }

   @Nullable
   public static RerollRules.Outcome decide(RerollState s, RerollRules.Action action) {
      return decide(s, action, -1, "");
   }

   @Nullable
   public static RerollRules.Outcome decide(RerollState s, RerollRules.Action action, int slot, String expect) {
      String book = s.pending();
      if (book.isEmpty()) {
         return null;
      } else {
         List<String> stored = s.stored();
         String equip = null;
         switch (action) {
            case ACCEPT:
               equip = book;
               break;
            case STORE:
               if (!s.bag() || slot < 0 || slot >= stored.size() || !stored.get(slot).equals(expect)) {
                  return null;
               }

               stored = with(stored, slot, book);
            case DENY:
               break;
            default:
               return null;
         }

         return new RerollRules.Outcome(new RerollState(s.grimoire(), s.race(), s.status(), s.bag(), s.slots(), stored, ""), equip);
      }
   }

   @Nullable
   public static RerollRules.Outcome bagEquip(RerollState s, int slot, String equipped) {
      if (slot >= 0 && slot < s.stored().size() && !s.stored().get(slot).isEmpty()) {
         String book = s.stored().get(slot);
         return new RerollRules.Outcome(
            new RerollState(s.grimoire(), s.race(), s.status(), s.bag(), s.slots(), with(s.stored(), slot, equipped), s.pending()), book
         );
      } else {
         return null;
      }
   }

   @Nullable
   public static RerollState discard(RerollState s, int slot) {
      return slot >= 0 && slot < s.stored().size() && !s.stored().get(slot).isEmpty()
         ? new RerollState(s.grimoire(), s.race(), s.status(), s.bag(), s.slots(), with(s.stored(), slot, ""), s.pending())
         : null;
   }

   public static RerollState withBag(RerollState s, boolean owned) {
      return owned == s.bag() ? s : new RerollState(s.grimoire(), s.race(), s.status(), owned, owned ? 1 : 0, s.stored(), s.pending());
   }

   public static RerollState withSlots(RerollState s, int slots) {
      int n = Math.clamp((long)slots, 0, 6);
      return new RerollState(s.grimoire(), s.race(), s.status(), s.bag() || n > 0, n, s.stored(), s.pending());
   }

   public static List<String> replaceFirst(List<String> books, String id) {
      List<String> next = new ArrayList<>(books);
      if (!next.isEmpty()) {
         next.removeFirst();
      }

      next.remove(id);
      next.addFirst(id);
      return next;
   }

   private static List<String> with(List<String> stored, int slot, String id) {
      List<String> next = new ArrayList<>(stored);
      next.set(slot, id);
      return next;
   }

   public static enum Action {
      ROLL_GRIMOIRE,
      ROLL_RACE,
      ROLL_STATUS,
      ACCEPT,
      STORE,
      DENY,
      BAG_EQUIP,
      BAG_DISCARD,
      BUY,
      CHOOSE_GRIMOIRE;

      @Nullable
      public static RerollRules.Action byId(int id) {
         return id >= 0 && id < values().length ? values()[id] : null;
      }
   }

   public record GrimoireRoll(RerollState state, int held) {
   }

   public static enum Kind {
      GRIMOIRE,
      RACE,
      STATUS;
   }

   public record Outcome(RerollState state, @Nullable String equip) {
   }

   public static enum Result {
      OK,
      NONE_LEFT,
      PENDING,
      NO_PENDING,
      NO_BOOK,
      NO_SLOT,
      EMPTY_SLOT,
      BUSY,
      DUPLICATE,
      INSUFFICIENT,
      PRICE_CHANGED,
      LIMIT,
      BAG_REQUIRED;
   }
}
