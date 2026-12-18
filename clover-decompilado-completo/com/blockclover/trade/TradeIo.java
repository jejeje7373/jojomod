package com.blockclover.trade;

import com.blockclover.BlockClover;
import com.blockclover.farming.FarmBasket;
import com.blockclover.loot.RoadTrinkets;
import com.mojang.serialization.MapCodec;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.util.ProblemReporter.ScopedCollector;
import net.minecraft.world.level.storage.TagValueOutput;
import org.jspecify.annotations.Nullable;

public final class TradeIo {
   private static final int LOCK_STRIPES = 256;
   private static final ReentrantLock[] FILE_LOCKS = new ReentrantLock[256];
   private static final ConcurrentHashMap<UUID, AtomicLong> SAVE_EPOCHS = new ConcurrentHashMap<>();
   private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "blockclover-trade-io");
      t.setDaemon(true);
      return t;
   });

   TradeIo() {
   }

   public static void beginVanillaSave(UUID player) {
      fileLock(player).lock();
      AtomicLong counter = SAVE_EPOCHS.get(player);
      if (counter != null) {
         counter.incrementAndGet();
      }
   }

   public static void endVanillaSave(UUID player) {
      ReentrantLock lock = fileLock(player);
      if (lock.isHeldByCurrentThread()) {
         lock.unlock();
      }
   }

   public static void beginVanillaLoad(UUID player) {
      fileLock(player).lock();
   }

   public static void endVanillaLoad(UUID player) {
      ReentrantLock lock = fileLock(player);
      if (lock.isHeldByCurrentThread()) {
         lock.unlock();
      }
   }

   static long epoch(UUID player) {
      return epochCounter(player).get();
   }

   static void pruneEpochs(Predicate<UUID> keep) {
      SAVE_EPOCHS.keySet().removeIf(id -> !keep.test(id));
   }

   static void clearCoordination() {
      SAVE_EPOCHS.clear();
   }

   private static ReentrantLock fileLock(UUID player) {
      return FILE_LOCKS[Math.floorMod(player.hashCode(), 256)];
   }

   private static AtomicLong epochCounter(UUID player) {
      return SAVE_EPOCHS.computeIfAbsent(player, k -> new AtomicLong());
   }

   static TradeIo.Snapshot capture(ServerPlayer p, TradeDeal.Holder expected) {
      long capturedEpoch = epoch(p.getUUID());
      ScopedCollector reporter = new ScopedCollector(p.problemPath(), BlockClover.LOGGER);

      TradeIo.Snapshot var6;
      try {
         TagValueOutput output = TagValueOutput.createWithContext(reporter, p.registryAccess());
         p.saveWithoutId(output);
         var6 = new TradeIo.Snapshot(p.getUUID(), output.buildResult().copy(), capturedEpoch, expected);
      } catch (Throwable var8) {
         try {
            reporter.close();
         } catch (Throwable var7) {
            var8.addSuppressed(var7);
         }

         throw var8;
      }

      reporter.close();
      return var6;
   }

   static boolean saveSnapshot(Path playerDir, UUID id, CompoundTag tag, long capturedEpoch, Predicate<TradeDeal.Holder> verify) {
      return saveSnapshot(playerDir, id, tag, capturedEpoch, verify, () -> true);
   }

   static boolean saveSnapshot(Path playerDir, UUID id, CompoundTag tag, long capturedEpoch, Predicate<TradeDeal.Holder> verify, BooleanSupplier stillValid) {
      Path tmp = null;

      boolean var58;
      try {
         if (!stillValid.getAsBoolean()) {
            return false;
         }

         Files.createDirectories(playerDir);
         tmp = Files.createTempFile(playerDir, id + "-trade-", ".dat");
         NbtIo.writeCompressed(tag, tmp);

         try (FileChannel ch = FileChannel.open(tmp, StandardOpenOption.WRITE)) {
            ch.force(true);
         }

         if (!stillValid.getAsBoolean()) {
            return false;
         }

         TradeDeal.Holder written = readHolder(tmp);
         if (written == null || !verify.test(written)) {
            BlockClover.LOGGER.error("Trade save readback mismatch for {}", id);
            return false;
         }

         Path real = playerDir.resolve(id + ".dat");
         Path old = playerDir.resolve(id + ".dat_old");
         ReentrantLock lock = fileLock(id);
         lock.lock();

         try {
            if (!stillValid.getAsBoolean()) {
               return false;
            }

            if (epoch(id) == capturedEpoch) {
               Util.safeReplaceFile(real, tmp, old);
               tmp = null;
               TradeJournal.flushFolder(playerDir);
               return true;
            }

            TradeDeal.Holder newer = readHolder(real);
            if (newer == null || !verify.test(newer)) {
               BlockClover.LOGGER.warn("Trade save superseded by incompatible vanilla save for {}", id);
               return false;
            }

            try (FileChannel ch = FileChannel.open(real, StandardOpenOption.WRITE)) {
               ch.force(true);
            }

            TradeJournal.flushFolder(playerDir);
            var58 = true;
         } finally {
            lock.unlock();
         }
      } catch (Exception var49) {
         BlockClover.LOGGER.error("Trade player file save failed for {}", id, var49);
         return false;
      } finally {
         if (tmp != null) {
            try {
               Files.deleteIfExists(tmp);
            } catch (IOException var43) {
            }
         }
      }

      return var58;
   }

   static boolean savedHas(Path playerDir, UUID id, String tradeId) {
      ReentrantLock lock = fileLock(id);
      lock.lock();

      boolean var5;
      try {
         TradeDeal.Holder saved = readHolder(playerDir.resolve(id + ".dat"));
         var5 = saved != null && saved.state().applied().contains(tradeId);
      } finally {
         lock.unlock();
      }

      return var5;
   }

   @Nullable
   static TradeDeal.Holder readHolder(Path file) {
      if (!Files.isRegularFile(file)) {
         return null;
      } else {
         try {
            CompoundTag saved = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("neoforge:attachments");
            return new TradeDeal.Holder(
               part(saved, "road_trinkets", RoadTrinkets.Collection.CODEC, RoadTrinkets.Collection.EMPTY),
               part(saved, "farm_basket", FarmBasket.CODEC, FarmBasket.EMPTY),
               part(saved, "trade_state", TradeState.CODEC, TradeState.EMPTY)
            );
         } catch (Exception var2) {
            return null;
         }
      }
   }

   private static <T> T part(CompoundTag saved, String key, MapCodec<T> codec, T none) {
      Tag tag = saved.get(BlockClover.id(key).toString());
      return (T)(tag == null ? none : codec.codec().parse(NbtOps.INSTANCE, tag).getOrThrow());
   }

   void execute(Runnable task) {
      try {
         this.executor.execute(task);
      } catch (RejectedExecutionException var3) {
         BlockClover.LOGGER.warn("Trade IO task rejected during shutdown", var3);
         task.run();
      }
   }

   void drain() {
      try {
         this.executor.submit(() -> {}).get(5L, TimeUnit.SECONDS);
      } catch (Exception var2) {
         BlockClover.LOGGER.warn("Trade IO drain did not finish cleanly", var2);
      }
   }

   void close() {
      this.executor.shutdown();

      try {
         if (!this.executor.awaitTermination(5L, TimeUnit.SECONDS)) {
            BlockClover.LOGGER.warn("Trade IO thread did not terminate within 5 s");
         }
      } catch (InterruptedException var2) {
         Thread.currentThread().interrupt();
      }
   }

   static {
      for (int i = 0; i < 256; i++) {
         FILE_LOCKS[i] = new ReentrantLock();
      }
   }

   record Snapshot(UUID player, CompoundTag tag, long epoch, TradeDeal.Holder expected) {
   }
}
