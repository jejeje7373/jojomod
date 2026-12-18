package com.blockclover.trade;

import com.blockclover.BlockClover;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import net.minecraft.util.Util;

final class TradeLog {
   private final Path folder;
   private CompletableFuture<Void> tail = CompletableFuture.completedFuture(null);

   TradeLog(Path folder) {
      this.folder = folder;
   }

   void write(TradeDeal deal) {
      ZonedDateTime at = Instant.ofEpochMilli(deal.time()).atZone(ZoneId.systemDefault());
      Path file = this.folder.resolve(at.toLocalDate() + ".log");
      String line = line(deal, at) + "\n";
      this.tail = this.tail.thenRunAsync(() -> {
         try {
            Files.createDirectories(this.folder);
            Files.writeString(file, line, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
         } catch (IOException var4x) {
            BlockClover.LOGGER.warn("Trade log line not written: {}", line.strip(), var4x);
         }
      }, Util.ioPool());
   }

   void close() {
      try {
         this.tail.get(5L, TimeUnit.SECONDS);
      } catch (Exception var2) {
         BlockClover.LOGGER.warn("Trade log: lines were still waiting at the stop", var2);
      }
   }

   static String line(TradeDeal deal, ZonedDateTime at) {
      return at.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME) + " trade " + deal.id() + " | " + half(deal.a()) + " | " + half(deal.b());
   }

   private static String half(TradeDeal.Half h) {
      String gives = h.trinkets().stream().map(o -> o.rarity() + " " + o.base() + " (" + o.id() + ")").collect(Collectors.joining(", "));
      String food = h.food().stream().map(f -> f.count() + "x " + f.item()).collect(Collectors.joining(", "));
      String all = gives + (!gives.isEmpty() && !food.isEmpty() ? ", " : "") + food;
      return h.name().replaceAll("[\\p{Cntrl}|]", "?") + " (" + h.player() + ") gives " + (all.isEmpty() ? "nothing" : all);
   }
}
