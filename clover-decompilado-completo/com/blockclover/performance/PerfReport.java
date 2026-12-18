package com.blockclover.performance;

import com.blockclover.BlockClover;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

final class PerfReport {
   private static final Pattern REPORT_FILE = Pattern.compile("(perf-[0-9]{8}-[0-9]{6}-[0-9]{3}-[a-f0-9]{8})\\.(txt|json)(\\.tmp)?");
   private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC);

   private PerfReport() {
   }

   static String id() {
      return "perf-" + STAMP.format(Instant.now()) + "-" + UUID.randomUUID().toString().substring(0, 8);
   }

   static PerfReport.Report reduce(List<CloverPerformance.Window> windows) {
      ArrayList<CloverPerformance.Tick> ticks = new ArrayList<>();
      Map<String, PerfTraffic.Traffic> traffic = new TreeMap<>();
      Map<TickSample, Long> siteCounts = new HashMap<>();
      long peak = 0L;
      PerfReport.State last = null;

      for (CloverPerformance.Window w : windows) {
         ticks.addAll(w.ticks());
         w.sites().forEach((site, count) -> siteCounts.merge(site, count.longValue(), Long::sum));
         w.traffic()
            .forEach(
               (type, value) -> traffic.merge(type, value, (a, b) -> new PerfTraffic.Traffic(a.packets() + b.packets(), a.encodedBytes() + b.encodedBytes()))
            );
         peak = Math.max(peak, w.usedHeap());
         last = new PerfReport.State(w.population(), w.usedHeap(), w.committedHeap());
      }

      TickSample.System[] types = TickSample.System.values();
      long[] counts = new long[types.length];
      long sampledTicks = 0L;
      long sum = 0L;
      long over50 = 0L;

      for (CloverPerformance.Tick tick : ticks) {
         sum += tick.nanos();
         if (tick.nanos() > 50000000L) {
            over50++;
         }

         if (tick.samples() != null) {
            sampledTicks++;

            for (int i = 0; i < counts.length; i++) {
               counts[i] += tick.samples()[i];
            }
         }
      }

      ticks.sort(Comparator.comparingLong(CloverPerformance.Tick::nanos).reversed());
      int n = ticks.size();
      double avg = n == 0 ? 0.0 : sum / (1000000.0 * n);
      PerfReport.Summary summary = new PerfReport.Summary(n, avg, percentile(ticks, 95), percentile(ticks, 99), percentile(ticks, 100), over50);
      ArrayList<PerfReport.SystemTime> systems = new ArrayList<>();
      long samples = Arrays.stream(counts).sum();

      for (TickSample.System type : types) {
         long count = counts[type.ordinal()];
         systems.add(new PerfReport.SystemTime(type.name(), count, samples == 0L ? 0.0 : avg * count / samples));
      }

      systems.sort(Comparator.comparingLong(PerfReport.SystemTime::samples).reversed());
      List<PerfReport.Spike> worst = ticks.stream()
         .limit(10L)
         .map(
            tick -> {
               int[] observations = tick.samples();
               int top = 0;
               if (observations != null) {
                  for (int ix = 1; ix < observations.length; ix++) {
                     if (observations[ix] > observations[top]) {
                        top = ix;
                     }
                  }
               }

               return new PerfReport.Spike(
                  tick.number(),
                  tick.nanos() / 1000000.0,
                  observations == null ? "unobserved" : types[top].name(),
                  tick.site(),
                  observations == null ? 0 : Arrays.stream(observations).sum(),
                  tick.incompleteChunkFutures()
               );
            }
         )
         .toList();
      long end = windows.isEmpty() ? System.nanoTime() : windows.getLast().end();
      String capturedThrough = Instant.now().minus(Duration.ofNanos(System.nanoTime() - end)).toString();
      double duration = windows.isEmpty() ? 0.0 : (end - windows.getFirst().start()) / 1.0E9;
      List<PerfReport.HotSite> hottest = siteCounts.entrySet()
         .stream()
         .sorted(Entry.<TickSample, Long>comparingByValue().reversed().thenComparing(e -> e.getKey().frame()))
         .limit(20L)
         .map(e -> new PerfReport.HotSite(e.getKey().system().name(), e.getKey().frame(), e.getValue()))
         .toList();
      return new PerfReport.Report(
         capturedThrough,
         duration,
         summary,
         systems,
         worst,
         hottest,
         sampledTicks,
         traffic,
         last,
         peak,
         Runtime.getRuntime().maxMemory(),
         windows.stream().mapToLong(CloverPerformance.Window::chunkRequests).sum(),
         windows.stream().mapToLong(CloverPerformance.Window::pendingChunks).sum()
      );
   }

   private static double percentile(List<CloverPerformance.Tick> descending, int p) {
      int n = descending.size();
      return n == 0 ? 0.0 : descending.get(n - (int)Math.ceil(n * (p / 100.0))).nanos() / 1000000.0;
   }

   static boolean write(Path directory, String id, List<CloverPerformance.Window> windows) {
      try {
         Files.createDirectories(directory);
         PerfReport.Report report = reduce(windows);
         StringBuilder text = new StringBuilder("Clover Kingdom: Rebirth dedicated/integrated server performance\n");
         PerfReport.Summary s = report.summary();
         text.append(String.format(Locale.ROOT, "%.1f seconds ending %s%n", report.coveredSeconds(), report.capturedThroughUtc()));
         text.append(
            String.format(
               Locale.ROOT,
               "%d ticks | mean %.3f ms | p95 %.3f | p99 %.3f | worst %.3f | over 50 ms: %d%n",
               s.ticks(),
               s.avgMs(),
               s.p95Ms(),
               s.p99Ms(),
               s.maxMs(),
               s.over50()
            )
         );
         text.append("Tick includes queued packets and simulation. Stack samples estimate wall time inside ticks; short paths may have zero samples.\n");

         for (PerfReport.SystemTime system : report.systems()) {
            text.append(
               String.format(Locale.ROOT, "%-16s %8.3f estimated ms/tick  %d samples%n", system.system(), system.estimatedMsPerTick(), system.samples())
            );
         }

         text.append("\nWorst ticks (most sampled subsystem and last observed site)\n");
         report.worstTicks().forEach(t -> text.append(t).append('\n'));
         text.append("\nMost frequently sampled code locations\n");
         report.hottestSites().forEach(sampling -> text.append(sampling).append('\n'));
         text.append("\nMain-thread chunk future requests: ")
            .append(report.synchronousChunkRequests())
            .append("; incomplete at wait entry: ")
            .append(report.incompleteChunkFutures())
            .append('\n');
         text.append("\nLast population and heap: ")
            .append(report.last())
            .append("\nPeak used heap bytes: ")
            .append(report.peakUsedHeapBytes())
            .append("\nHeap limit bytes: ")
            .append(report.maxHeapBytes())
            .append("\n\nPacket type | count | encoded protocol bytes before compression/framing\n");
         report.packets()
            .forEach((key, value) -> text.append(key).append(" | ").append(value.packets()).append(" | ").append(value.encodedBytes()).append('\n'));
         String json = new GsonBuilder().setPrettyPrinting().create().toJson(report);
         publish(directory, id + ".txt", text.toString());

         try {
            publish(directory, id + ".json", json);
         } catch (IOException var8) {
            Files.deleteIfExists(directory.resolve(id + ".txt"));
            throw var8;
         }

         prune(directory);
         BlockClover.LOGGER.info("Server performance report written to {}", directory.resolve(id + ".json"));
         return true;
      } catch (Exception var9) {
         BlockClover.LOGGER.error("Could not write server performance report {}", id, var9);
         return false;
      }
   }

   private static void prune(Path directory) throws IOException {
      ArrayList<Path> complete = new ArrayList<>();

      try (Stream<Path> stream = Files.list(directory)) {
         for (Path path : stream.filter(x$0 -> Files.isRegularFile(x$0)).toList()) {
            Matcher name = REPORT_FILE.matcher(path.getFileName().toString());
            if (name.matches()) {
               boolean isJson = name.group(2).equals("json");
               Path partner = directory.resolve(name.group(1) + (isJson ? ".txt" : ".json"));
               if (name.group(3) != null || !Files.isRegularFile(partner)) {
                  Files.deleteIfExists(path);
               } else if (isJson) {
                  complete.add(path);
               }
            }
         }
      }

      complete.sort(Comparator.reverseOrder());

      for (Path old : complete.stream().skip(10L).toList()) {
         Files.deleteIfExists(old.resolveSibling(old.getFileName().toString().replace(".json", ".txt")));
         Files.deleteIfExists(old);
      }
   }

   private static void publish(Path directory, String name, String data) throws IOException {
      Path pending = directory.resolve(name + ".tmp");

      try {
         Files.writeString(pending, data);
         Files.move(pending, directory.resolve(name), StandardCopyOption.REPLACE_EXISTING);
      } finally {
         Files.deleteIfExists(pending);
      }
   }

   record HotSite(String system, String site, long observations) {
   }

   record Report(
      String capturedThroughUtc,
      double coveredSeconds,
      PerfReport.Summary summary,
      List<PerfReport.SystemTime> systems,
      List<PerfReport.Spike> worstTicks,
      List<PerfReport.HotSite> hottestSites,
      long sampledTicks,
      Map<String, PerfTraffic.Traffic> packets,
      PerfReport.State last,
      long peakUsedHeapBytes,
      long maxHeapBytes,
      long synchronousChunkRequests,
      long incompleteChunkFutures
   ) {
   }

   record Spike(long tick, double ms, String sampledSystem, String lastSampledSite, int samples, long incompleteChunkFutures) {
   }

   record State(PerfPopulation.Population population, long usedHeapBytes, long committedHeapBytes) {
   }

   record Summary(int ticks, double avgMs, double p95Ms, double p99Ms, double maxMs, long over50) {
   }

   record SystemTime(String system, long samples, double estimatedMsPerTick) {
   }
}
