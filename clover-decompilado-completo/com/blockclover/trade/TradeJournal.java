package com.blockclover.trade;

import com.blockclover.BlockClover;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

class TradeJournal {
   private static final Codec<List<TradeDeal>> CODEC = TradeDeal.CODEC.listOf();
   private final Path file;
   private volatile List<TradeDeal> pending = List.of();
   private volatile boolean broken;

   TradeJournal(Path file) {
      this.file = file;

      try {
         this.pending = List.copyOf(this.read());
      } catch (Exception var3) {
         this.broken = true;
         BlockClover.LOGGER
            .error(
               "Trading is closed: the trade journal {} can't be read. Restore it from a backup, or move it away to give up its unfinished trades.", file, var3
            );
      }
   }

   List<TradeDeal> pending() {
      return this.pending;
   }

   Set<String> ids() {
      return this.pending.stream().map(TradeDeal::id).collect(Collectors.toUnmodifiableSet());
   }

   boolean broken() {
      return this.broken;
   }

   synchronized boolean add(TradeDeal deal) {
      if (this.broken) {
         return false;
      } else {
         List<TradeDeal> current = this.pending;
         if (current.stream().anyMatch(d -> d.id().equals(deal.id()))) {
            return true;
         } else {
            List<TradeDeal> next = new ArrayList<>(current);
            next.add(deal);

            try {
               this.write(next);
            } catch (Exception var7) {
               BlockClover.LOGGER.error("Trade {}: the journal write failed", deal.id(), var7);

               try {
                  if (this.read().stream().noneMatch(d -> d.id().equals(deal.id()))) {
                     return false;
                  }
               } catch (Exception var6) {
                  this.broken = true;
                  BlockClover.LOGGER.error("Trading is closed: the trade journal {} can't be read back", this.file, var6);
                  return false;
               }
            }

            this.pending = List.copyOf(next);
            return true;
         }
      }
   }

   synchronized void remove(String id) {
      if (!this.broken) {
         List<TradeDeal> current = this.pending;
         List<TradeDeal> next = current.stream().filter(d -> !d.id().equals(id)).toList();
         if (next.size() != current.size()) {
            try {
               this.write(next);
               this.pending = next;
            } catch (Exception var5) {
               BlockClover.LOGGER.warn("Trade {}: the finished journal entry could not be removed yet", id, var5);
            }
         }
      }
   }

   List<TradeDeal> read() throws IOException {
      return !Files.exists(this.file)
         ? List.of()
         : (List)CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(this.file))).getOrThrow(IOException::new);
   }

   void write(List<TradeDeal> deals) throws IOException {
      byte[] text = ((JsonElement)CODEC.encodeStart(JsonOps.INSTANCE, deals).getOrThrow(IOException::new)).toString().getBytes(StandardCharsets.UTF_8);
      Files.createDirectories(this.file.getParent());
      Path beside = this.file.resolveSibling(this.file.getFileName() + ".tmp");

      try (FileChannel out = FileChannel.open(beside, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
         ByteBuffer left = ByteBuffer.wrap(text);

         while (left.hasRemaining()) {
            out.write(left);
         }

         out.force(true);
      }

      Files.move(beside, this.file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      flushFolder(this.file.getParent());
   }

   static void flushFolder(Path folder) {
      try (FileChannel dir = FileChannel.open(folder, StandardOpenOption.READ)) {
         dir.force(true);
      } catch (IOException var6) {
      }
   }
}
