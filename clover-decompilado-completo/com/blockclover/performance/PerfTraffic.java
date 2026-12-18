package com.blockclover.performance;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.MinecraftServer;

public final class PerfTraffic {
   private static final int MAX_TYPES_PER_STRIPE = 1024;
   private static final int STRIPES = 16;
   private static volatile PerfTraffic.Session active;

   private PerfTraffic() {
   }

   public static void start(MinecraftServer server) {
      if (active == null || active.server != server) {
         active = new PerfTraffic.Session(server);
      }
   }

   public static void record(Packet<?> packet, PacketFlow serverFlow, int encodedBytes) {
      PerfTraffic.Session session = active;
      if (session != null && packet.type().flow() == serverFlow) {
         Object key = switch (packet) {
            case ClientboundCustomPayloadPacket custom -> key(custom.payload());
            case ServerboundCustomPayloadPacket customx -> key(customx.payload());
            default -> packet.type();
         };
         int stripe = (int)(Thread.currentThread().threadId() & 15L);
         PerfTraffic.Direction direction = serverFlow == PacketFlow.CLIENTBOUND ? session.sent[stripe] : session.received[stripe];
         direction.add(session, key, encodedBytes);
      }
   }

   private static Object key(CustomPacketPayload payload) {
      return payload instanceof DiscardedPayload ? "unregistered_payload" : payload.type();
   }

   public static Map<String, PerfTraffic.Traffic> drain() {
      PerfTraffic.Session session = active;
      return session == null ? Map.of() : session.drain();
   }

   public static Map<String, PerfTraffic.Traffic> stop() {
      PerfTraffic.Session session = active;
      active = null;
      return session == null ? Map.of() : session.drain();
   }

   private static final class Counter {
      long packets;
      long bytes;
   }

   private static final class Direction {
      private Map<Object, PerfTraffic.Counter> counts = new HashMap<>();

      synchronized void add(PerfTraffic.Session session, Object key, int bytes) {
         if (PerfTraffic.active == session) {
            PerfTraffic.Counter counter = this.counts.get(key);
            if (counter == null) {
               Object bucket = this.counts.size() < 1024 ? key : "other_types";
               counter = this.counts.computeIfAbsent(bucket, ignored -> new PerfTraffic.Counter());
            }

            counter.packets++;
            counter.bytes += bytes;
         }
      }

      void drainInto(String prefix, Map<String, PerfTraffic.Traffic> result) {
         Map<Object, PerfTraffic.Counter> previous;
         synchronized (this) {
            if (this.counts.isEmpty()) {
               return;
            }

            previous = this.counts;
            this.counts = new HashMap<>();
         }

         previous.forEach(
            (key, counter) -> {
               String label = switch (key) {
                  case PacketType<?> type -> type.id().toString();
                  case Type<?> typex -> "payload/" + typex.id();
                  default -> key.toString();
               };
               result.merge(
                  prefix + label,
                  new PerfTraffic.Traffic(counter.packets, counter.bytes),
                  (a, b) -> new PerfTraffic.Traffic(a.packets + b.packets, a.encodedBytes + b.encodedBytes)
               );
            }
         );
      }
   }

   private static final class Session {
      final MinecraftServer server;
      final PerfTraffic.Direction[] sent = new PerfTraffic.Direction[16];
      final PerfTraffic.Direction[] received = new PerfTraffic.Direction[16];

      Session(MinecraftServer server) {
         this.server = server;
         Arrays.setAll(this.sent, ignored -> new PerfTraffic.Direction());
         Arrays.setAll(this.received, ignored -> new PerfTraffic.Direction());
      }

      Map<String, PerfTraffic.Traffic> drain() {
         Map<String, PerfTraffic.Traffic> result = new TreeMap<>();

         for (PerfTraffic.Direction direction : this.sent) {
            direction.drainInto("clientbound/", result);
         }

         for (PerfTraffic.Direction direction : this.received) {
            direction.drainInto("serverbound/", result);
         }

         return result;
      }
   }

   public record Traffic(long packets, long encodedBytes) {
   }
}
