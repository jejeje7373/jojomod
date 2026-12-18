package com.blockclover.qa;

import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordedMethod;
import jdk.jfr.consumer.RecordingFile;

final class FightLoadProfile implements AutoCloseable {
   private final Recording recording = new Recording();
   private final long serverThread = Thread.currentThread().threadId();
   private long cpuStart;
   private static final Set<String> TRACK_FIELDS = Set.of("claim", "admittedBoss", "audience", "party");
   private static final Set<String> SEND_METHODS = Set.of(
      "filter",
      "cancelHidden",
      "pairing",
      "payload",
      "tracking",
      "trackingAndSelf",
      "all",
      "dimension",
      "near",
      "localCue",
      "scopedParticles",
      "worldCue",
      "damage",
      "pickup",
      "crit",
      "leash",
      "passengers",
      "ride",
      "riderEffect",
      "initialEffects",
      "observe"
   );

   void start() {
      this.recording.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(1L)).withStackTrace();
      this.recording.start();
      ThreadMXBean cpu = ManagementFactory.getThreadMXBean();
      if (!cpu.isCurrentThreadCpuTimeSupported()) {
         throw new IllegalStateException("Server thread CPU timer unavailable");
      } else {
         if (!cpu.isThreadCpuTimeEnabled()) {
            cpu.setThreadCpuTimeEnabled(true);
         }

         this.cpuStart = cpu.getCurrentThreadCpuTime();
      }
   }

   Map<String, Object> finish(String phase, int ticks) throws IOException {
      long cpuNs = ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime() - this.cpuStart;
      this.recording.stop();
      Path directory = Path.of(System.getProperty("blockclover.serverAuditOutput")).getParent();
      Files.createDirectories(directory);
      Path file = directory.resolve("fight-300-" + phase + ".jfr");
      this.recording.dump(file);
      return summarize(file, ticks, cpuNs, this.serverThread);
   }

   static Map<String, Object> summarize(Path file, int ticks, long cpuNs, long threadId) throws IOException {
      long samples = 0L;
      long track = 0L;
      long claim = 0L;
      long send = 0L;
      long union = 0L;
      long watch = 0L;
      long pairHooks = 0L;
      long watchOutside = 0L;
      long otherHookWork = 0L;
      long expanded = 0L;
      RecordingFile input = new RecordingFile(file);

      try {
         while (input.hasMoreEvents()) {
            RecordedEvent event = input.readEvent();
            if (event.getEventType().getName().equals("jdk.ExecutionSample")
               && (
                  threadId >= 0L
                     ? event.getThread("sampledThread").getJavaThreadId() == threadId
                     : "Server thread".equals(event.getThread("sampledThread").getJavaName())
               )
               && event.getStackTrace() != null) {
               samples++;
               boolean inTrack = false;
               boolean inClaim = false;
               boolean inSend = false;
               boolean inWatch = false;
               boolean inPairHook = false;

               for (RecordedFrame frame : event.getStackTrace().getFrames()) {
                  RecordedMethod method = frame.getMethod();
                  String type = method.getType().getName();
                  String name = method.getName();
                  String injected = name.contains("blockclover$") ? name.substring(name.lastIndexOf("blockclover$") + "blockclover$".length()) : "";
                  if (type.startsWith("io.netty.")
                     || type.startsWith("sun.nio.")
                     || type.startsWith("java.net.")
                     || (
                           type.equals("net.minecraft.network.Connection")
                              || type.endsWith("PacketListenerImpl")
                              || type.equals("net.neoforged.neoforge.network.PacketDistributor")
                        )
                        && (name.startsWith("send") || name.startsWith("flush") || name.startsWith("write"))) {
                     break;
                  }

                  if (type.equals("com.blockclover.encounter.FightTracking") && name.equals("watch")) {
                     inWatch = true;
                  }

                  if ((type.equals("net.minecraft.server.level.ChunkMap$TrackedEntity") || type.equals("com.blockclover.mixin.FightTrackedEntityMixin"))
                     && (injected.equals("visibility") || injected.equals("updateGhost"))) {
                     inPairHook = true;
                  }

                  if (type.equals("com.blockclover.encounter.FightGroups") && name.equals("canTrack")
                     || type.startsWith("com.blockclover.encounter.FightVisibility")
                     || type.equals("com.blockclover.encounter.FightArenas") && name.equals("admitted")
                     || TRACK_FIELDS.contains(injected)) {
                     inTrack = true;
                  }

                  if (type.equals("com.blockclover.combat.Combat") && (name.equals("claimOf") || name.equals("readFighter")) || injected.equals("fighter")) {
                     inClaim = true;
                  }

                  if (type.equals("com.blockclover.encounter.FightPackets")
                     || type.equals("com.blockclover.encounter.FightPairingPackets")
                     || SEND_METHODS.contains(injected)) {
                     inSend = true;
                  }
               }

               if (inTrack) {
                  track++;
               }

               if (inClaim) {
                  claim++;
               }

               if (inSend) {
                  send++;
               }

               boolean narrow = inTrack || inClaim || inSend;
               if (narrow) {
                  union++;
               }

               if (inWatch) {
                  watch++;
               }

               if (inPairHook) {
                  pairHooks++;
               }

               if (inWatch && !narrow) {
                  watchOutside++;
               }

               if (inPairHook && !narrow && !inWatch) {
                  otherHookWork++;
               }

               if (narrow || inWatch || inPairHook) {
                  expanded++;
               }
            }
         }
      } catch (Throwable var40) {
         try {
            input.close();
         } catch (Throwable var39) {
            var40.addSuppressed(var39);
         }

         throw var40;
      }

      input.close();
      if (samples >= 100L && cpuNs > 0L) {
         double cpuMsPerTick = cpuNs / 1000000.0 / ticks;
         LinkedHashMap<String, Object> result = new LinkedHashMap<>();
         result.put("jfr", file.getFileName().toString());
         result.put("serverCpuNanos", cpuNs);
         result.put("measuredTicks", ticks);
         result.put("classifier", "policy-before-native-send-v3");
         result.put("periodRequestedMs", 1);
         result.put("serverThreadExecutionSamples", samples);
         result.put("serverThreadCpuMsPerTick", cpuMsPerTick);
         result.put("canTrack", estimate(track, samples, cpuMsPerTick));
         result.put("claimOf", estimate(claim, samples, cpuMsPerTick));
         result.put("fightSender", estimate(send, samples, cpuMsPerTick));
         result.put("nonOverlappingUnion", estimate(union, samples, cpuMsPerTick));
         result.put("fightTrackingWatchInclusive", estimate(watch, samples, cpuMsPerTick));
         result.put("trackedEntityMixinPairHooksInclusive", estimate(pairHooks, samples, cpuMsPerTick));
         result.put("watchOutsideRequestedUnion", estimate(watchOutside, samples, cpuMsPerTick));
         result.put("pairHooksOutsideRequestedUnionAndWatch", estimate(otherHookWork, samples, cpuMsPerTick));
         result.put("expandedUnionIncludingPairBookkeeping", estimate(expanded, samples, cpuMsPerTick));
         return result;
      } else {
         throw new IllegalStateException("Insufficient server CPU samples in " + file);
      }
   }

   public static void main(String[] args) throws IOException {
      if (args.length != 3) {
         throw new IllegalArgumentException("Expected <raw.jfr> <ticks> <serverCpuNanos>");
      } else {
         System.out
            .println(
               new GsonBuilder().setPrettyPrinting().create().toJson(summarize(Path.of(args[0]), Integer.parseInt(args[1]), Long.parseLong(args[2]), -1L))
            );
      }
   }

   private static Map<String, Object> estimate(long hits, long samples, double cpuMs) {
      double z = 1.96;
      double share = (double)hits / samples;
      double half = z * Math.sqrt(share * (1.0 - share) / samples + z * z / (4.0 * samples * samples));
      double upper = (share + z * z / (2L * samples) + half) / (1.0 + z * z / samples);
      return Map.of("samples", hits, "cpuMsPerTickEstimate", share * cpuMs, "wilson95UpperCpuMsPerTick", upper * cpuMs);
   }

   @Override
   public void close() {
      this.recording.close();
   }
}
