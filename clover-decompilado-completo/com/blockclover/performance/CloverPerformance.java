package com.blockclover.performance;

import com.blockclover.BlockClover;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;

public final class CloverPerformance {
   static final int MINUTES = 15;
   static final long SECOND = 1000000000L;
   static final int MAX_RETAINED_TICKS = 36000;
   private static final ThreadPoolExecutor WRITER = new ThreadPoolExecutor(
      0, 1, 2L, TimeUnit.SECONDS, new ArrayBlockingQueue<>(3), Thread.ofPlatform().name("Clover performance reports").factory()
   );
   private static CloverPerformance.Session active;
   private static boolean hasToggled;
   private static long lastToggleNanos;

   private CloverPerformance() {
   }

   public static void register() {
      LocatorOptimization.register();
      NeoForge.EVENT_BUS.addListener(event -> {
         if (active != null && active.server == event.getServer()) {
            stop(null, 15);
         }

         hasToggled = false;
         lastToggleNanos = 0L;
      });
   }

   public static LiteralArgumentBuilder<CommandSourceStack> command() {
      LiteralArgumentBuilder<CommandSourceStack> root = (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)Commands.literal("perf")
            .requires(Commands.hasPermission(Commands.LEVEL_ADMINS)))
         .then(
            ((LiteralArgumentBuilder)Commands.literal("on").executes(ctx -> start((CommandSourceStack)ctx.getSource(), 0)))
               .then(
                  Commands.argument("minutes", IntegerArgumentType.integer(1, 15))
                     .executes(ctx -> start((CommandSourceStack)ctx.getSource(), IntegerArgumentType.getInteger(ctx, "minutes")))
               )
         );

      for (String action : List.of("off", "report")) {
         boolean stop = action.equals("off");
         root.then(
            ((LiteralArgumentBuilder)Commands.literal(action).executes(ctx -> finish((CommandSourceStack)ctx.getSource(), stop, 15)))
               .then(
                  Commands.argument("minutes", IntegerArgumentType.integer(1, 15))
                     .executes(ctx -> finish((CommandSourceStack)ctx.getSource(), stop, IntegerArgumentType.getInteger(ctx, "minutes")))
               )
         );
      }

      return root;
   }

   static boolean toggleAllowed(long nowNanos, boolean hasPrior, long priorNanos) {
      return !hasPrior || nowNanos - priorNanos >= 1000000000L;
   }

   static int trimWindows(ArrayDeque<CloverPerformance.Window> windows, int retainedTicks, long cutoffNanos, int maxWindows, int maxRetainedTicks) {
      while (
         !windows.isEmpty()
            && (windows.size() > maxWindows || windows.getFirst().end() < cutoffNanos || windows.size() > 1 && retainedTicks > maxRetainedTicks)
      ) {
         retainedTicks -= windows.removeFirst().ticks().size();
      }

      return Math.max(0, retainedTicks);
   }

   private static int start(CommandSourceStack source, int minutes) {
      if (active != null) {
         return message(source, "already", false);
      } else {
         long now = System.nanoTime();
         if (!toggleAllowed(now, hasToggled, lastToggleNanos)) {
            return message(source, "busy", false);
         } else if (WRITER.getQueue().remainingCapacity() == 0) {
            return message(source, "busy", false);
         } else {
            MinecraftServer server = source.getServer();
            PerfTraffic.start(server);
            hasToggled = true;
            lastToggleNanos = now;
            active = new CloverPerformance.Session(server, minutes);
            active.sampler.start();
            return minutes == 0 ? message(source, "on", true) : message(source, "timed", true, minutes);
         }
      }
   }

   private static int finish(CommandSourceStack source, boolean stop, int minutes) {
      if (active == null) {
         return message(source, "inactive", false);
      } else if (stop) {
         long now = System.nanoTime();
         if (source != null && !toggleAllowed(now, hasToggled, lastToggleNanos)) {
            return message(source, "busy", false);
         } else {
            if (source != null) {
               hasToggled = true;
               lastToggleNanos = now;
            }

            return stop(source, minutes);
         }
      } else if (WRITER.getQueue().remainingCapacity() >= 2 && System.nanoTime() - active.lastRequest >= 1000000000L) {
         active.lastRequest = System.nanoTime();
         active.seal(PerfTraffic.drain(), active.lastRequest);
         return active.write(source, minutes);
      } else {
         return message(source, "busy", false);
      }
   }

   private static int stop(CommandSourceStack source, int minutes) {
      CloverPerformance.Session session = active;
      active = null;
      session.closed = true;
      session.sampler.interrupt();
      session.seal(PerfTraffic.stop(), System.nanoTime());
      return session.write(source, minutes);
   }

   private static int message(CommandSourceStack source, String key, boolean ok, Object... args) {
      if (source != null) {
         MutableComponent text = Component.translatable("blockclover.command.perf." + key, args);
         if (ok) {
            source.sendSuccess(() -> text, true);
         } else {
            source.sendFailure(text);
         }
      }

      return ok ? 1 : 0;
   }

   public static void beginTick() {
      CloverPerformance.Session s = active;
      if (s != null) {
         s.tickPendingRequests = 0L;
         s.startNanos = System.nanoTime();
      }
   }

   public static void endTick() {
      CloverPerformance.Session s = active;
      if (s != null && s.startNanos != 0L) {
         s.end(System.nanoTime());
      }
   }

   public static void chunkRequest(CompletableFuture<?> future) {
      CloverPerformance.Session s = active;
      if (s != null) {
         s.chunkRequests++;
         if (!future.isDone()) {
            s.pendingChunks++;
            if (s.startNanos != 0L) {
               s.tickPendingRequests++;
            }
         }
      }
   }

   private static final class Session {
      final MinecraftServer server;
      final Thread serverThread;
      final Thread sampler;
      final Path directory;
      final ArrayDeque<CloverPerformance.Window> windows = new ArrayDeque<>();
      List<CloverPerformance.Tick> ticks = new ArrayList<>();
      volatile boolean closed;
      volatile long startNanos;
      long bucketStart = System.nanoTime();
      final long durationNanos;
      final long captureStart = this.bucketStart;
      long lastRequest = this.bucketStart - 1000000000L;
      long lastAutomatic = this.bucketStart;
      long number;
      int retainedTicks;
      long chunkRequests;
      long pendingChunks;
      long tickPendingRequests;
      int[] counts;
      String site;
      Map<TickSample, Integer> sites = new HashMap<>();

      Session(MinecraftServer server, int minutes) {
         this.server = server;
         this.serverThread = server.getRunningThread();
         this.directory = server.getServerDirectory().resolve("logs/blockclover-perf");
         this.durationNanos = minutes * 60 * 1000000000L;
         this.sampler = Thread.ofPlatform().daemon().name("Clover server tick sampler").unstarted(this::sample);
      }

      void sample() {
         while (!this.closed) {
            LockSupport.parkNanos(ThreadLocalRandom.current().nextLong(4000000L, 8000000L));
            long observed = this.startNanos;
            if (!this.closed && observed != 0L) {
               StackTraceElement[] stack = this.serverThread.getStackTrace();
               if (stack.length != 0 && this.startNanos == observed) {
                  TickSample sample = TickSample.classify(stack);
                  synchronized (this) {
                     if (this.startNanos == observed) {
                        if (this.counts == null) {
                           this.counts = new int[TickSample.System.values().length];
                        }

                        this.counts[sample.system().ordinal()]++;
                        this.site = sample.frame();
                        if (this.sites.size() < 128 || this.sites.containsKey(sample)) {
                           this.sites.merge(sample, 1, Integer::sum);
                        }
                     }
                  }
               }
            }
         }
      }

      void end(long now) {
         synchronized (this) {
            this.ticks.add(new CloverPerformance.Tick(++this.number, now - this.startNanos, this.counts, this.site, this.tickPendingRequests));
            this.startNanos = 0L;
            this.counts = null;
            this.site = null;
         }

         if (now - this.bucketStart >= 1000000000L || this.ticks.size() >= 2048) {
            this.seal(PerfTraffic.drain(), now);
         }

         if (this.durationNanos != 0L && now - this.captureStart >= this.durationNanos) {
            CloverPerformance.stop(null, 15);
         } else {
            if (now - this.lastAutomatic >= 900000000000L) {
               if (CloverPerformance.WRITER.getQueue().remainingCapacity() > 1) {
                  this.write(null, 15);
               } else {
                  BlockClover.LOGGER.warn("Performance report writer busy; skipped periodic snapshot");
               }

               this.lastAutomatic = now;
            }
         }
      }

      void seal(Map<String, PerfTraffic.Traffic> traffic, long now) {
         Runtime runtime = Runtime.getRuntime();
         Map<TickSample, Integer> finishedSites;
         synchronized (this) {
            finishedSites = this.sites;
            this.sites = new HashMap<>();
         }

         this.windows
            .add(
               new CloverPerformance.Window(
                  this.bucketStart,
                  now,
                  this.ticks,
                  traffic,
                  PerfPopulation.read(this.server),
                  runtime.totalMemory() - runtime.freeMemory(),
                  runtime.totalMemory(),
                  this.chunkRequests,
                  this.pendingChunks,
                  finishedSites
               )
            );
         this.retainedTicks = this.retainedTicks + this.ticks.size();
         this.chunkRequests = 0L;
         this.pendingChunks = 0L;
         this.ticks = new ArrayList<>();
         this.bucketStart = now;
         long cutoff = now - 900000000000L;
         this.retainedTicks = CloverPerformance.trimWindows(this.windows, this.retainedTicks, cutoff, 901, 36000);
      }

      int write(CommandSourceStack source, int minutes) {
         long cutoff = System.nanoTime() - minutes * 60 * 1000000000L;
         List<CloverPerformance.Window> selected = this.windows.stream().filter(w -> w.end() >= cutoff).toList();
         Path destination = this.directory;
         String id = PerfReport.id();
         MinecraftServer targetServer = this.server;

         try {
            CloverPerformance.WRITER.execute(() -> {
               if (!PerfReport.write(destination, id, selected) && source != null && targetServer.isRunning()) {
                  targetServer.execute(() -> {
                     if (!(source.getEntity() instanceof ServerPlayer player && player.hasDisconnected())) {
                        source.sendFailure(Component.translatable("blockclover.command.perf.write_failed", new Object[]{id}));
                     }
                  });
               }
            });
         } catch (RejectedExecutionException var10) {
            BlockClover.LOGGER.warn("Performance report queue full");
            return CloverPerformance.message(source, "busy", false);
         }

         return CloverPerformance.message(source, "saved", true, id);
      }
   }

   record Tick(long number, long nanos, int[] samples, String site, long incompleteChunkFutures) {
   }

   record Window(
      long start,
      long end,
      List<CloverPerformance.Tick> ticks,
      Map<String, PerfTraffic.Traffic> traffic,
      PerfPopulation.Population population,
      long usedHeap,
      long committedHeap,
      long chunkRequests,
      long pendingChunks,
      Map<TickSample, Integer> sites
   ) {
   }
}
