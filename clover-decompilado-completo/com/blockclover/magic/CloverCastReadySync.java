package com.blockclover.magic;

import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.combat.CloverDefaultDodge;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.combat.HitStun;
import com.blockclover.network.CastReadyPayload;
import com.blockclover.stats.CloverMana;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;

public final class CloverCastReadySync {
   private static final Map<UUID, long[]> SENT = new HashMap<>();

   private CloverCastReadySync() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(CloverCastReadySync::onTick);
      NeoForge.EVENT_BUS.addListener(e -> SENT.remove(e.getEntity().getUUID()));
      NeoForge.EVENT_BUS.addListener(e -> SENT.clear());
   }

   private static void onTick(Post event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         long var11 = player.level().getGameTime();
         long[] ready = new long[]{
            readyTick(
               var11,
               CloverCastService.readyAt(player.getUUID()),
               CloverHeathCombat.busyUntil(player),
               CloverMarsCombat.busyUntil(player),
               CloverLuckCombat.busyUntil(player),
               blocked(player, var11) ? Long.MAX_VALUE : Long.MIN_VALUE
            ),
            Long.MIN_VALUE,
            Long.MIN_VALUE
         };
         CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
         String id = book == null ? "" : book.id();
         long sharedReady = CloverDefaultDodge.sharedReadyAt(player);
         switch (id) {
            case "mars":
               dodge(ready, var11, Math.max(CloverMarsCombat.dodgeReadyAt(player), sharedReady), CloverMarsCombat.dodgeHeld(player) || broke(player));
               break;
            case "heath":
               dodge(ready, var11, Math.max(CloverHeathCombat.dodgeReadyAt(player), sharedReady), CloverHeathCombat.dodgeHeld(player) || broke(player));
               break;
            case "luck":
               dodge(ready, var11, Math.max(CloverLuckCombat.dodgeReadyAt(player), sharedReady), CloverLuckCombat.dodgeHeld(player) || broke(player));
               break;
            default:
               dodge(ready, var11, sharedReady, CloverDefaultDodge.dodgeHeld(player));
         }

         long[] sent = SENT.get(player.getUUID());

         for (int lock = 0; lock < ready.length; lock++) {
            if ((sent == null ? Long.MIN_VALUE : sent[lock]) != ready[lock]) {
               if (sent == null) {
                  SENT.put(player.getUUID(), sent = new long[]{Long.MIN_VALUE, Long.MIN_VALUE, Long.MIN_VALUE});
               }

               sent[lock] = ready[lock];
               PacketDistributor.sendToPlayer(player, new CastReadyPayload(lock, ticks(var11, ready[lock])), new CustomPacketPayload[0]);
            }
         }
      }
   }

   private static boolean broke(ServerPlayer player) {
      return !CloverMana.canDodge(player);
   }

   private static void dodge(long[] ready, long now, long readyAt, boolean held) {
      ready[1] = readyTick(now, readyAt);
      ready[2] = held ? Long.MAX_VALUE : Long.MIN_VALUE;
   }

   private static boolean blocked(ServerPlayer player, long now) {
      CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
      return !HitStun.canAct(player)
         || CloverTaskLock.active(player)
         || CloverCeremony.planted(player)
         || book != null && !CloverModeService.allowsCast(player.getUUID(), book, now);
   }

   public static long readyTick(long now, long... untils) {
      long ready = Long.MIN_VALUE;

      for (long until : untils) {
         ready = Math.max(ready, until);
      }

      return ready <= now ? Long.MIN_VALUE : ready;
   }

   public static int ticks(long now, long ready) {
      if (ready == Long.MIN_VALUE) {
         return 0;
      } else {
         return ready == Long.MAX_VALUE ? -1 : (int)Math.min(2147483647L, ready - now);
      }
   }
}
