package com.blockclover.encounter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

public final class FightPairingPackets {
   private static final ScopedValue<FightPairingPackets.Batch> ACTIVE = ScopedValue.newInstance();

   private FightPairingPackets() {
   }

   static void together(
      int viewer, Runnable pairing, Predicate<Packet<? super ClientGamePacketListener>> permitted, Consumer<Packet<? super ClientGamePacketListener>> send
   ) {
      if (ACTIVE.isBound() && ACTIVE.get().viewer() == viewer) {
         pairing.run();
      } else {
         FightPairingPackets.Batch batch = new FightPairingPackets.Batch(viewer, new ArrayList<>());
         ScopedValue.where(ACTIVE, batch).run(pairing);
         ArrayList<Packet<? super ClientGamePacketListener>> packets = new ArrayList<>(batch.packets().size());

         for (FightPairingPackets.Pending entry : batch.packets()) {
            FightCueOrigin.run(entry.origin(), () -> {
               if (permitted.test(entry.packet())) {
                  packets.add(entry.packet());
               }
            });
         }

         for (int start = 0; start < packets.size(); start += 4096) {
            List<Packet<? super ClientGamePacketListener>> group = packets.subList(start, Math.min(start + 4096, packets.size()));
            send.accept((Packet<? super ClientGamePacketListener>)(group.size() == 1 ? group.getFirst() : new ClientboundBundlePacket(group)));
         }
      }
   }

   public static boolean collect(int viewer, Packet<?> packet) {
      if (ACTIVE.isBound() && ACTIVE.get().viewer() == viewer) {
         List<FightPairingPackets.Pending> packets = ACTIVE.get().packets();
         Entity origin = FightCueOrigin.current();
         if (packet instanceof ClientboundBundlePacket spawn) {
            for (Packet<? super ClientGamePacketListener> entry : spawn.subPackets()) {
               packets.add(new FightPairingPackets.Pending(entry, origin));
            }
         } else {
            packets.add(new FightPairingPackets.Pending((Packet<? super ClientGamePacketListener>)packet, origin));
         }

         return true;
      } else {
         return false;
      }
   }

   private record Batch(int viewer, List<FightPairingPackets.Pending> packets) {
   }

   private record Pending(Packet<? super ClientGamePacketListener> packet, @Nullable Entity origin) {
   }
}
