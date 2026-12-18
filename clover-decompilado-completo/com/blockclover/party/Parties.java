package com.blockclover.party;

import com.blockclover.config.CloverServerConfig;
import com.blockclover.encounter.FightGroups;
import com.blockclover.worldevent.WorldEvents;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiPredicate;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

public final class Parties {
   @Nullable
   private static PartyBook book;
   @Nullable
   private static MinecraftServer server;
   public static volatile BiPredicate<UUID, UUID> clientView = (a, b) -> false;

   private Parties() {
   }

   public static boolean together(@Nullable Entity a, @Nullable Entity b) {
      UUID pa = playerOf(a);
      UUID pb = playerOf(b);
      if (pa == null || pb == null) {
         return false;
      } else if (pa.equals(pb)) {
         return true;
      } else {
         Entity level = a != null ? a : b;
         if (level.level().isClientSide()) {
            return clientView.test(pa, pb);
         } else {
            PartyBook bk = book;
            return bk != null && bk.together(pa, pb);
         }
      }
   }

   public static List<ServerPlayer> members(ServerPlayer p) {
      PartyBook bk = book;
      Optional<PartyBook.Party> party = bk == null ? Optional.empty() : bk.partyOf(p.getUUID());
      if (!party.isEmpty() && p.level().getServer() != null) {
         List<ServerPlayer> out = new ArrayList<>();
         PlayerList list = p.level().getServer().getPlayerList();

         for (UUID id : party.get().members()) {
            ServerPlayer m = list.getPlayer(id);
            if (m != null) {
               out.add(m);
            }
         }

         if (!out.contains(p)) {
            out.add(p);
         }

         return List.copyOf(out);
      } else {
         return List.of(p);
      }
   }

   public static boolean isBlocked(UUID by, UUID who) {
      PartyBook bk = book;
      return bk != null && bk.isBlocked(by, who);
   }

   public static Optional<UUID> partyId(ServerPlayer p) {
      PartyBook bk = book;
      return bk == null ? Optional.empty() : bk.partyOf(p.getUUID()).map(PartyBook.Party::id);
   }

   public static List<UUID> roster(UUID member) {
      PartyBook bk = book;
      return bk == null ? List.of(member) : bk.partyOf(member).map(PartyBook.Party::members).orElse(List.of(member));
   }

   public static boolean canHarm(@Nullable Entity attacker, @Nullable Entity victim) {
      if (together(attacker, victim)) {
         return false;
      } else if (WorldEvents.allied(attacker, victim)) {
         return false;
      } else {
         PartyBook bk = book;
         if (bk != null && attacker != null && !attacker.level().isClientSide()) {
            UUID a = playerOf(attacker);
            UUID b = playerOf(victim);
            if (a != null && b != null) {
               long now = System.currentTimeMillis();
               if (!bk.truce(a, b, now) && !WorldEvents.truce(a, b, now)) {
                  if (attacker.level() instanceof ServerLevel level) {
                     ServerPlayer first = attacker instanceof ServerPlayer p ? p : level.getServer().getPlayerList().getPlayer(a);
                     ServerPlayer second = victim instanceof ServerPlayer px ? px : level.getServer().getPlayerList().getPlayer(b);
                     return first == null || second == null || !FightGroups.alliedInArena(first, second);
                  } else {
                     return true;
                  }
               } else {
                  return false;
               }
            } else {
               return true;
            }
         } else {
            return true;
         }
      }
   }

   public static boolean inRecentPvp(UUID player) {
      PartyBook bk = book;
      return bk != null && bk.fighting(player, System.currentTimeMillis());
   }

   public static void recordPvp(@Nullable Entity attacker, @Nullable Entity victim) {
      PartyBook bk = book;
      if (bk != null) {
         UUID a = playerOf(attacker);
         UUID b = playerOf(victim);
         if (a != null && b != null && !a.equals(b)) {
            bk.fought(a, b, System.currentTimeMillis());
         }
      }
   }

   @Nullable
   public static UUID playerOf(@Nullable Entity e) {
      for (int i = 0; i < 4 && e != null; i++) {
         if (e instanceof Player) {
            return e.getUUID();
         }

         Entity owner = (Entity)(e instanceof TraceableEntity t ? t.getOwner() : (e instanceof OwnableEntity pet ? pet.getOwner() : null));
         if (owner == e) {
            return null;
         }

         e = owner;
      }

      return null;
   }

   @Nullable
   static PartyBook book() {
      return book;
   }

   @Nullable
   static MinecraftServer server() {
      return server;
   }

   static void open(MinecraftServer s, PartyBook b) {
      server = s;
      book = b;
   }

   static void close() {
      server = null;
      book = null;
   }

   static int configuredSize() {
      return CloverServerConfig.partySize();
   }
}
