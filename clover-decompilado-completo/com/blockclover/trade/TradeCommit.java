package com.blockclover.trade;

import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

final class TradeCommit {
   private TradeCommit() {
   }

   static boolean prepare(TradeDeal deal, TradeJournal journal, BooleanSupplier saveA, BooleanSupplier saveB) {
      return !journal.broken() && saveA.getAsBoolean() && saveB.getAsBoolean() ? journal.add(deal) : false;
   }

   static void apply(TradeDeal deal, TradeJournal journal, TradeCommit.Vault vault) {
      Set<String> pending = journal.ids();

      for (UUID player : new UUID[]{deal.a().player(), deal.b().player()}) {
         if (vault.online(player)) {
            TradeDeal.Holder was = vault.get(player);
            TradeDeal.Holder next = deal.apply(player, was, pending);
            if (next != was) {
               vault.set(player, next);
            }
         }
      }
   }

   static boolean finish(TradeDeal deal, TradeJournal journal, BooleanSupplier saveA, BooleanSupplier saveB) {
      boolean savedA = saveA.getAsBoolean();
      boolean savedB = saveB.getAsBoolean();
      if (savedA && savedB) {
         journal.remove(deal.id());
         return true;
      } else {
         return false;
      }
   }

   static boolean commit(TradeDeal deal, TradeJournal journal, TradeCommit.Vault vault) {
      UUID a = deal.a().player();
      UUID b = deal.b().player();
      if (!prepare(deal, journal, () -> vault.save(a), () -> vault.save(b))) {
         return false;
      } else {
         apply(deal, journal, vault);
         finish(deal, journal, () -> vault.save(a), () -> vault.save(b));
         return true;
      }
   }

   static boolean replay(UUID player, TradeJournal journal, TradeCommit.Vault vault) {
      boolean changed = false;

      for (TradeDeal deal : journal.pending()) {
         if (deal.involves(player)) {
            TradeDeal.Holder was = vault.get(player);
            TradeDeal.Holder next = deal.apply(player, was, journal.ids());
            if (next != was) {
               vault.set(player, next);
               changed = true;
            }
         }
      }

      return changed;
   }

   static boolean settleDisk(TradeJournal journal, BiPredicate<UUID, String> ensureSaved, Predicate<UUID> wasOnline) {
      boolean done = true;

      for (TradeDeal deal : journal.pending()) {
         boolean both = true;

         for (UUID player : new UUID[]{deal.a().player(), deal.b().player()}) {
            boolean saved = ensureSaved.test(player, deal.id());
            both &= saved;
            done &= saved || !wasOnline.test(player);
         }

         if (both) {
            journal.remove(deal.id());
         }
      }

      return done;
   }

   static boolean settle(TradeJournal journal, TradeCommit.Vault vault) {
      for (TradeDeal deal : journal.pending()) {
         for (UUID player : new UUID[]{deal.a().player(), deal.b().player()}) {
            if (vault.online(player)) {
               replay(player, journal, vault);
            }
         }
      }

      return settleDisk(journal, (playerx, id) -> vault.savedHas(playerx, id) || vault.online(playerx) && vault.save(playerx), vault::online);
   }

   interface Vault {
      TradeDeal.Holder get(UUID var1);

      void set(UUID var1, TradeDeal.Holder var2);

      boolean save(UUID var1);

      boolean savedHas(UUID var1, String var2);

      boolean online(UUID var1);
   }
}
