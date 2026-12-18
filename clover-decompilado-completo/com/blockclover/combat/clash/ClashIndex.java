package com.blockclover.combat.clash;

import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.Combat;
import com.blockclover.encounter.FightGroups;
import com.blockclover.network.SpellContactPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.scaling.PartyLevel;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.EnemyProfile;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking;
import net.neoforged.neoforge.network.PacketDistributor;

public final class ClashIndex {
   private static final List<ClashIndex.Piece> LIVE = new ArrayList<>();
   private static final ClashContacts.PairMemory PAIRS = new ClashContacts.PairMemory();
   private static final Map<LivingEntity, ClashIndex.First> FIRST = new HashMap<>();
   private static final Map<LivingEntity, Long> LOCKOUT = new HashMap<>();
   private static final ArrayDeque<ClashIndex.Sent> RECENT = new ArrayDeque<>();
   private static final int REPLAY_TICKS = 48;

   private ClashIndex() {
   }

   public static void add(ClashIndex.Piece piece) {
      if (ClashTraits.get().pieces().containsKey(piece.key.move())) {
         LIVE.add(piece);
      }
   }

   public static ClashRules.Caster caster(LivingEntity e, double power) {
      int level;
      if (e instanceof ServerPlayer sp) {
         level = PartyLevel.effective(sp);
      } else if (e instanceof Player p) {
         level = CloverStats.derived(p).level();
      } else {
         EnemyProfile profile = (EnemyProfile)e.getExistingDataOrNull(CloverAttachments.ENEMY_PROFILE);
         level = profile != null && profile.level() > 0 ? profile.level() : Combat.claimOf(e).level();
      }

      return new ClashRules.Caster(Math.max(1, level), power);
   }

   private static boolean ally(LivingEntity a, LivingEntity b) {
      return CloverLotusCombat.ally(a, b);
   }

   private static boolean enemy(LivingEntity a, LivingEntity b) {
      return !ally(a, b) && (Combat.canHarm(a, b) || Combat.canHarm(b, a));
   }

   public static boolean hostile(LivingEntity a, LivingEntity b) {
      return a != b && enemy(a, b);
   }

   public static void tick() {
      tick(true);
   }

   static void tick(boolean indexed) {
      ClashTraits t = ClashTraits.get();
      if (!LOCKOUT.isEmpty()) {
         LOCKOUT.entrySet().removeIf(e -> e.getKey().isRemoved() || e.getKey().level().getGameTime() - e.getValue() >= t.tuning().unionLockout());
      }

      if (!FIRST.isEmpty()) {
         FIRST.entrySet().removeIf(e -> e.getKey().isRemoved() || e.getKey().level().getGameTime() - e.getValue().tick() > t.tuning().repeatWindow());
      }

      while (!RECENT.isEmpty() && RECENT.getFirst().level.getGameTime() - RECENT.getFirst().packet.tick() >= 48L) {
         RECENT.removeFirst();
      }

      if (!LIVE.isEmpty()) {
         LIVE.removeIf(px -> {
            boolean gone = px.ended || px.owner.isRemoved() || !px.owner.isAlive() || px.owner.level() != px.level || px.gone(px.level.getGameTime());
            if (gone) {
               PAIRS.forget(px.key);
            } else {
               CloverStats.recordFlight(px.owner);
            }

            return gone;
         });
         LivingEntity one = LIVE.isEmpty() ? null : LIVE.getFirst().owner;
         if (!LIVE.stream().noneMatch(px -> px.owner != one)) {
            int n = LIVE.size();
            Vec3[][] seg = new Vec3[n][];
            ClashBroadphase.Bounds[] bounds = indexed && n >= 12 ? new ClashBroadphase.Bounds[n] : null;

            for (int i = 0; i < n; i++) {
               ClashIndex.Piece p = LIVE.get(i);
               seg[i] = p.segment(p.level.getGameTime());
               if (bounds != null && seg[i] != null) {
                  Vec3 a = seg[i][0];
                  Vec3 b = seg[i][1];
                  bounds[i] = ClashBroadphase.Bounds.swept(i, a.x, a.y, a.z, b.x, b.y, b.z, p.radius(), t.tuning().unionReach());
               }
            }

            List<ClashIndex.Contact> found = new ArrayList<>();
            ClashBroadphase.visit(n, bounds, (ix, j) -> {
               ClashIndex.Piece px = LIVE.get(ix);
               ClashIndex.Piece q = LIVE.get(j);
               if (seg[ix] != null && seg[j] != null && px.owner != q.owner && px.level == q.level && FightGroups.canInteract(px.owner, q.owner)) {
                  if (ClashContacts.related(t, px.key.move(), q.key.move())) {
                     boolean ally = ally(px.owner, q.owner);
                     ClashContacts.Route route = ClashContacts.route(t, ally, !ally && enemy(px.owner, q.owner), px.key.move(), q.key.move());
                     if (route != ClashContacts.Route.NONE) {
                        double rp = route == ClashContacts.Route.UNION ? t.tuning().unionReach() : px.radius();
                        double rq = route == ClashContacts.Route.UNION ? 0.0 : q.radius();
                        ClashRules.SegmentMeet m = ClashRules.segmentsMeet(xyz(seg[ix][0]), xyz(seg[ix][1]), xyz(seg[j][0]), xyz(seg[j][1]), rp, rq);
                        if (m.meet() && PAIRS.first(px.key, q.key)) {
                           Vec3 pa = seg[ix][0].lerp(seg[ix][1], m.s());
                           Vec3 qa = seg[j][0].lerp(seg[j][1], m.s());
                           found.add(new ClashIndex.Contact(m.s(), px, q, route, pa.lerp(qa, rp + rq > 0.0 ? rp / (rp + rq) : 0.5)));
                        }
                     }
                  }
               }
            });
            found.sort(Comparator.comparingDouble(ClashIndex.Contact::s));

            for (ClashIndex.Contact c : found) {
               if (!c.p.ended && !c.q.ended) {
                  if (c.route == ClashContacts.Route.UNION) {
                     union(t, c);
                  } else {
                     clash(t, c);
                  }
               }
            }
         }
      }
   }

   private static void clash(ClashTraits t, ClashIndex.Contact c) {
      ClashIndex.Piece p = c.p;
      ClashIndex.Piece q = c.q;
      ClashRules.Resolve res = ClashRules.resolve(
         t, new ClashRules.Cast(p.key.move(), p.caster), new ClashRules.Cast(q.key.move(), q.caster), repeat(p.owner, p.key), repeat(q.owner, q.key)
      );
      if (res.kind() != ClashRules.Kind.NONE) {
         mark(p.owner, p.key);
         mark(q.owner, q.key);
         if (res.kind() == ClashRules.Kind.TIE) {
            p.end(c.point);
            q.end(c.point);
            contact(p.level, SpellContactPayload.Kind.TIE, p.key, q.key, c.point, res.ratio());
         } else {
            ClashIndex.Piece w = "a".equals(res.winner()) ? p : q;
            ClashIndex.Piece l = w == p ? q : p;
            l.end(c.point);
            contact(p.level, SpellContactPayload.Kind.WIN, w.key, l.key, c.point, res.margin() == null ? 0.0 : res.margin());
         }
      }
   }

   private static void union(ClashTraits t, ClashIndex.Contact c) {
      ClashIndex.Piece host = ClashContacts.host(t, c.p.key.move(), c.q.key.move()) ? c.p : c.q;
      ClashIndex.Piece bolt = host == c.p ? c.q : c.p;
      if (!host.united) {
         ClashRules.Union u = ClashRules.union(t, new ClashRules.Cast(host.key.move(), host.caster), new ClashRules.Cast(bolt.key.move(), bolt.caster));
         if (u != null && host.union(bolt, u)) {
            host.united = true;
            bolt.end(c.point);
            contact(host.level, SpellContactPayload.Kind.UNION, host.key, bolt.key, c.point, u.damage());
         }
      }
   }

   public static double repeat(LivingEntity owner, ClashContacts.Key key) {
      ClashIndex.First f = FIRST.get(owner);
      return f != null && !f.key.equals(key) ? ClashRules.repeatScale(ClashTraits.get(), (double)(owner.level().getGameTime() - f.tick)) : 1.0;
   }

   public static void mark(LivingEntity owner, ClashContacts.Key key) {
      FIRST.putIfAbsent(owner, new ClashIndex.First(owner.level().getGameTime(), key));
   }

   public static boolean unionHit(LivingEntity victim) {
      long now = victim.level().getGameTime();
      Long last = LOCKOUT.get(victim);
      if (last != null && now - last < ClashTraits.get().tuning().unionLockout()) {
         return false;
      } else {
         LOCKOUT.put(victim, now);
         return true;
      }
   }

   public static void contact(ServerLevel level, SpellContactPayload.Kind kind, ClashContacts.Key a, ClashContacts.Key b, Vec3 at, double value) {
      SpellContactPayload packet = new SpellContactPayload(kind, a, b, at, level.getGameTime(), (float)value);
      PacketDistributor.sendToPlayersTrackingChunk(level, ChunkPos.containing(BlockPos.containing(at)), packet, new CustomPacketPayload[0]);
      if (RECENT.size() >= 12) {
         RECENT.removeFirst();
      }

      RECENT.addLast(new ClashIndex.Sent(level, packet));
   }

   public static void tracking(StartTracking event) {
      if (!RECENT.isEmpty() && event.getEntity() instanceof ServerPlayer player && event.getTarget() instanceof LivingEntity e) {
         for (ClashIndex.Sent s : RECENT) {
            SpellContactPayload p = s.packet;
            if (s.level == e.level() && s.level.getGameTime() - p.tick() < 48L && (p.a().entity() == e.getId() || p.b().entity() == e.getId())) {
               PacketDistributor.sendToPlayer(player, p, new CustomPacketPayload[0]);
            }
         }
      }
   }

   public static void clear() {
      LIVE.clear();
      PAIRS.clear();
      FIRST.clear();
      LOCKOUT.clear();
      RECENT.clear();
   }

   private static double[] xyz(Vec3 v) {
      return new double[]{v.x, v.y, v.z};
   }

   private record Contact(double s, ClashIndex.Piece p, ClashIndex.Piece q, ClashContacts.Route route, Vec3 point) {
   }

   private record First(long tick, ClashContacts.Key key) {
   }

   public abstract static class Piece {
      public final LivingEntity owner;
      public final ClashContacts.Key key;
      final ServerLevel level;
      final ClashRules.Caster caster;
      boolean ended;
      boolean united;

      protected Piece(LivingEntity owner, String move, long start, int index, double power) {
         this.owner = owner;
         this.key = new ClashContacts.Key(owner.getId(), move, start, index);
         this.level = (ServerLevel)owner.level();
         this.caster = ClashIndex.caster(owner, power);
      }

      protected abstract Vec3[] segment(long var1);

      protected abstract boolean gone(long var1);

      protected abstract void stop(Vec3 var1);

      protected boolean union(ClashIndex.Piece bolt, ClashRules.Union union) {
         return false;
      }

      public final boolean ended() {
         return this.ended;
      }

      public final void end(Vec3 at) {
         if (!this.ended) {
            this.ended = true;
            this.stop(at);
         }
      }

      double radius() {
         return ClashTraits.get().pieces().get(this.key.move()).radius();
      }
   }

   private record Sent(ServerLevel level, SpellContactPayload packet) {
   }
}
