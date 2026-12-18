package com.blockclover.party;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

public final class PartyBook {
   public static final long INVITE_MS = 60000L;
   public static final long DECLINE_COOLDOWN_MS = 30000L;
   public static final int MAX_OUTGOING = 6;
   public static final int MAX_INCOMING = 16;
   public static final long TRUCE_MS = 5000L;
   public static final long PVP_MS = 10000L;
   public static final int MAX_BLOCKED = 64;
   private final Map<UUID, PartyBook.Party> parties = new LinkedHashMap<>();
   private final Map<UUID, UUID> partyOf = new HashMap<>();
   private final List<PartyBook.Invite> invites = new ArrayList<>();
   private final Map<UUID, Set<UUID>> blocked = new HashMap<>();
   private final Map<String, Long> cooldowns = new HashMap<>();
   private final Map<String, Long> truces = new HashMap<>();
   private final Map<UUID, Long> fighting = new HashMap<>();
   private int size;

   public PartyBook(int size) {
      this.size = Math.max(2, size);
   }

   public void setSize(int size) {
      this.size = Math.max(2, size);
   }

   public int size() {
      return this.size;
   }

   public Optional<PartyBook.Party> partyOf(UUID player) {
      UUID id = this.partyOf.get(player);
      return id == null ? Optional.empty() : Optional.ofNullable(this.parties.get(id));
   }

   public boolean together(UUID a, UUID b) {
      if (a.equals(b)) {
         return true;
      } else {
         UUID pa = this.partyOf.get(a);
         return pa != null && pa.equals(this.partyOf.get(b));
      }
   }

   public List<PartyBook.Invite> incoming(UUID player, long now) {
      return this.invites.stream().filter(i -> i.to().equals(player) && !i.hidden() && i.expires() > now).toList();
   }

   public List<PartyBook.Invite> outgoing(UUID player, long now) {
      return this.invites.stream().filter(i -> i.from().equals(player) && i.expires() > now).toList();
   }

   public List<PartyBook.Invite> invites() {
      return List.copyOf(this.invites);
   }

   public boolean truce(UUID a, UUID b, long now) {
      return !this.truces.isEmpty() && this.truces.getOrDefault(pair(a, b), 0L) > now;
   }

   public void fought(UUID a, UUID b, long now) {
      this.fighting.put(a, now + 10000L);
      this.fighting.put(b, now + 10000L);
   }

   public boolean fighting(UUID player, long now) {
      return !this.fighting.isEmpty() && this.fighting.getOrDefault(player, 0L) > now;
   }

   public Set<UUID> blockedBy(UUID player) {
      return Set.copyOf(this.blocked.getOrDefault(player, Set.of()));
   }

   public boolean isBlocked(UUID by, UUID who) {
      return this.blocked.getOrDefault(by, Set.of()).contains(who);
   }

   public List<PartyBook.Party> parties() {
      return List.copyOf(this.parties.values());
   }

   public PartyBook.Result invite(UUID from, UUID to, long now) {
      this.prune(now);
      if (from.equals(to)) {
         return PartyBook.Result.SELF;
      } else {
         Optional<PartyBook.Party> mine = this.partyOf(from);
         if (mine.isPresent() && !mine.get().leader().equals(from)) {
            return PartyBook.Result.NOT_LEADER;
         } else if (mine.isPresent() && mine.get().members().size() >= this.size) {
            return PartyBook.Result.FULL;
         } else if (this.partyOf.containsKey(to)) {
            return PartyBook.Result.ALREADY_IN_PARTY;
         } else if (this.isBlocked(from, to)) {
            return PartyBook.Result.BLOCKED;
         } else if (this.invites.stream().anyMatch(i -> i.from().equals(from) && i.to().equals(to))) {
            return PartyBook.Result.ALREADY_INVITED;
         } else if (this.cooldowns.getOrDefault(pair(from, to), 0L) > now) {
            return PartyBook.Result.COOLDOWN;
         } else if (this.outgoing(from, now).size() >= 6) {
            return PartyBook.Result.TOO_MANY_INVITES;
         } else if (this.incoming(to, now).size() >= 16) {
            return PartyBook.Result.BUSY;
         } else {
            this.invites.add(new PartyBook.Invite(from, to, now + 60000L, this.isBlocked(to, from)));
            this.cooldowns.put(pair(from, to), now + 30000L);
            return PartyBook.Result.OK;
         }
      }
   }

   public void dropInvites(UUID player) {
      this.invites.removeIf(i -> i.from().equals(player) || i.to().equals(player));
   }

   public PartyBook.Result cancel(UUID from, UUID to) {
      return this.invites.removeIf(i -> i.from().equals(from) && i.to().equals(to)) ? PartyBook.Result.OK : PartyBook.Result.NO_INVITE;
   }

   public PartyBook.Result accept(UUID to, UUID from, long now) {
      PartyBook.Invite inv = this.find(from, to);
      if (inv == null) {
         return PartyBook.Result.NO_INVITE;
      } else if (inv.expires() <= now) {
         this.invites.remove(inv);
         this.cooldowns.put(pair(from, to), inv.expires() + 30000L);
         return PartyBook.Result.EXPIRED;
      } else if (this.fighting.getOrDefault(to, 0L) > now) {
         return PartyBook.Result.FIGHTING;
      } else {
         this.invites.remove(inv);
         if (this.partyOf.containsKey(to)) {
            return PartyBook.Result.ALREADY_IN_PARTY;
         } else {
            Optional<PartyBook.Party> theirs = this.partyOf(from);
            if (theirs.isPresent()) {
               PartyBook.Party p = theirs.get();
               if (p.members().size() >= this.size) {
                  return PartyBook.Result.FULL;
               }

               List<UUID> m = new ArrayList<>(p.members());
               m.add(to);
               this.put(new PartyBook.Party(p.id(), p.leader(), m));
            } else {
               this.put(new PartyBook.Party(UUID.randomUUID(), from, List.of(from, to)));
            }

            this.cooldowns.remove(pair(from, to));
            this.invites.removeIf(i -> i.to().equals(to) || i.to().equals(from));
            this.dropInvitesIfFull(from);
            return PartyBook.Result.OK;
         }
      }
   }

   public PartyBook.Result decline(UUID to, UUID from, long now) {
      PartyBook.Invite inv = this.find(from, to);
      if (inv == null) {
         return PartyBook.Result.NO_INVITE;
      } else {
         this.invites.remove(inv);
         this.cooldowns.put(pair(from, to), now + 30000L);
         return PartyBook.Result.OK;
      }
   }

   public PartyBook.Result leave(UUID player, long now) {
      Optional<PartyBook.Party> p = this.partyOf(player);
      if (p.isEmpty()) {
         return PartyBook.Result.NOT_IN_PARTY;
      } else {
         this.remove(p.get(), player, now);
         return PartyBook.Result.OK;
      }
   }

   public PartyBook.Result kick(UUID leader, UUID member, long now) {
      Optional<PartyBook.Party> p = this.partyOf(leader);
      if (p.isEmpty()) {
         return PartyBook.Result.NOT_IN_PARTY;
      } else if (!p.get().leader().equals(leader)) {
         return PartyBook.Result.NOT_LEADER;
      } else if (leader.equals(member)) {
         return PartyBook.Result.SELF;
      } else if (!p.get().members().contains(member)) {
         return PartyBook.Result.NOT_MEMBER;
      } else {
         this.remove(p.get(), member, now);
         return PartyBook.Result.OK;
      }
   }

   public PartyBook.Result promote(UUID leader, UUID member) {
      Optional<PartyBook.Party> p = this.partyOf(leader);
      if (p.isEmpty()) {
         return PartyBook.Result.NOT_IN_PARTY;
      } else if (!p.get().leader().equals(leader)) {
         return PartyBook.Result.NOT_LEADER;
      } else if (leader.equals(member)) {
         return PartyBook.Result.SELF;
      } else if (!p.get().members().contains(member)) {
         return PartyBook.Result.NOT_MEMBER;
      } else {
         this.put(new PartyBook.Party(p.get().id(), member, p.get().members()));
         return PartyBook.Result.OK;
      }
   }

   public PartyBook.Result disband(UUID leader, long now) {
      Optional<PartyBook.Party> p = this.partyOf(leader);
      if (p.isEmpty()) {
         return PartyBook.Result.NOT_IN_PARTY;
      } else if (!p.get().leader().equals(leader)) {
         return PartyBook.Result.NOT_LEADER;
      } else {
         this.startTruce(p.get(), now);

         for (UUID m : p.get().members()) {
            this.partyOf.remove(m);
         }

         this.parties.remove(p.get().id());
         this.invites.removeIf(i -> i.from().equals(leader));
         return PartyBook.Result.OK;
      }
   }

   public PartyBook.Result block(UUID by, UUID who) {
      if (by.equals(who)) {
         return PartyBook.Result.SELF;
      } else {
         Set<UUID> set = this.blocked.computeIfAbsent(by, k -> new HashSet<>());
         if (set.size() >= 64 && !set.contains(who)) {
            return PartyBook.Result.BLOCKS_FULL;
         } else {
            set.add(who);
            this.invites.removeIf(i -> i.from().equals(by) && i.to().equals(who));
            this.invites.replaceAll(i -> i.from().equals(who) && i.to().equals(by) ? new PartyBook.Invite(who, by, i.expires(), true) : i);
            return PartyBook.Result.OK;
         }
      }
   }

   public PartyBook.Result unblock(UUID by, UUID who) {
      Set<UUID> set = this.blocked.get(by);
      if (set != null && set.remove(who)) {
         if (set.isEmpty()) {
            this.blocked.remove(by);
         }

         return PartyBook.Result.OK;
      } else {
         return PartyBook.Result.NOT_MEMBER;
      }
   }

   public List<PartyBook.Invite> prune(long now) {
      this.cooldowns.values().removeIf(until -> until <= now);
      this.truces.values().removeIf(until -> until <= now);
      this.fighting.values().removeIf(until -> until <= now);
      List<PartyBook.Invite> gone = this.invites.stream().filter(ix -> ix.expires() <= now).toList();
      this.invites.removeAll(gone);

      for (PartyBook.Invite i : gone) {
         this.cooldowns.put(pair(i.from(), i.to()), i.expires() + 30000L);
      }

      return gone;
   }

   public boolean passLead(UUID party, Predicate<UUID> present) {
      PartyBook.Party p = this.parties.get(party);
      if (p != null && !present.test(p.leader())) {
         for (UUID m : p.members()) {
            if (present.test(m)) {
               this.put(new PartyBook.Party(p.id(), m, p.members()));
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   public void restore(PartyBook.Party saved) {
      List<UUID> m = saved.members().stream().distinct().filter(u -> !this.partyOf.containsKey(u)).limit(this.size).toList();
      if (m.size() >= 2) {
         this.put(new PartyBook.Party(saved.id(), m.contains(saved.leader()) ? saved.leader() : m.getFirst(), m));
      }
   }

   public void restoreBlocks(UUID by, Set<UUID> who) {
      if (!who.isEmpty()) {
         this.blocked.put(by, new HashSet<>(who.stream().limit(64L).toList()));
      }
   }

   public Map<UUID, Set<UUID>> blocks() {
      Map<UUID, Set<UUID>> out = new HashMap<>();
      this.blocked.forEach((k, v) -> out.put(k, Set.copyOf(v)));
      return out;
   }

   private void put(PartyBook.Party p) {
      this.parties.put(p.id(), p);

      for (UUID m : p.members()) {
         this.partyOf.put(m, p.id());
      }

      this.invites.removeIf(i -> !i.from().equals(p.leader()) && p.members().contains(i.from()));
   }

   private void startTruce(PartyBook.Party p, long now) {
      long until = now + 5000L;

      for (UUID a : p.members()) {
         for (UUID b : p.members()) {
            if (!a.equals(b)) {
               this.truces.merge(pair(a, b), until, Math::max);
            }
         }
      }
   }

   private void remove(PartyBook.Party p, UUID member, long now) {
      this.startTruce(p, now);
      this.partyOf.remove(member);
      this.invites.removeIf(i -> i.from().equals(member));
      List<UUID> m = new ArrayList<>(p.members());
      m.remove(member);
      if (m.size() >= 2) {
         this.put(new PartyBook.Party(p.id(), p.leader().equals(member) ? m.getFirst() : p.leader(), m));
      } else {
         for (UUID u : m) {
            this.partyOf.remove(u);
         }

         this.parties.remove(p.id());
         this.invites.removeIf(i -> m.contains(i.from()));
      }
   }

   private void dropInvitesIfFull(UUID leader) {
      this.partyOf(leader).filter(p -> p.members().size() >= this.size).ifPresent(p -> this.invites.removeIf(i -> i.from().equals(leader)));
   }

   @Nullable
   private PartyBook.Invite find(UUID from, UUID to) {
      for (PartyBook.Invite i : this.invites) {
         if (i.from().equals(from) && i.to().equals(to) && !i.hidden()) {
            return i;
         }
      }

      return null;
   }

   private static String pair(UUID from, UUID to) {
      return from + ">" + to;
   }

   public record Invite(UUID from, UUID to, long expires, boolean hidden) {
   }

   public record Party(UUID id, UUID leader, List<UUID> members) {
      public Party(UUID id, UUID leader, List<UUID> members) {
         members = List.copyOf(members);
         this.id = id;
         this.leader = leader;
         this.members = members;
      }
   }

   public static enum Result {
      OK,
      SELF,
      FULL,
      ALREADY_IN_PARTY,
      NOT_LEADER,
      NOT_IN_PARTY,
      NO_INVITE,
      EXPIRED,
      TOO_MANY_INVITES,
      COOLDOWN,
      BLOCKED,
      ALREADY_INVITED,
      NOT_MEMBER,
      NOT_ONLINE,
      BLOCKS_FULL,
      BUSY,
      NOT_NOW,
      FIGHTING;
   }
}
