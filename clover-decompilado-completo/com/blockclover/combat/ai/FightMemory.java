package com.blockclover.combat.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class FightMemory {
   private static final int KEEP = 6000;
   private static final int RING = 40;
   private static final int CALL = 15;
   private final Map<UUID, FightMemory.Track> tracks = new HashMap<>();
   private final Map<String, GroupTokens> groups = new HashMap<>();
   private final List<FightMemory.Call> calls = new ArrayList<>();
   private long pruned;

   FightMemory.Track track(FightBody target, Vec3 watcher, boolean attacking, long now) {
      FightMemory.Track t = this.tracks.computeIfAbsent(target.id(), k -> new FightMemory.Track());
      if (t.used != now || t.last != null && t.last.pos().distanceToSqr(target.pos()) > 4.0) {
         t.used = now;
         t.sample(target, now);
         if (now - this.pruned >= 200L) {
            this.pruned = now;
            this.tracks.values().removeIf(o -> now - o.used > 6000L);
            this.groups.values().removeIf(g -> g.size() == 0);
         }
      }

      t.watch(target.pos(), watcher, attacking);
      return t;
   }

   GroupTokens group(String key) {
      return this.groups.computeIfAbsent(key, k -> new GroupTokens());
   }

   void call(String group, UUID target, Vec3 from, double range, long now) {
      this.calls.removeIf(c -> now - c.tick > 15L);
      this.calls.add(new FightMemory.Call(group, target, from, range, now));
   }

   @Nullable
   UUID called(String group, Vec3 pos, long now) {
      for (FightMemory.Call c : this.calls) {
         if (now - c.tick <= 15L && c.group.equals(group) && c.from.distanceTo(pos) <= c.range) {
            return c.target;
         }
      }

      return null;
   }

   private record Call(String group, UUID target, Vec3 from, double range, long tick) {
   }

   static final class Track {
      final PerceptionBuffer seen = new PerceptionBuffer(40);
      final PlayerHabits habits = new PlayerHabits();
      @Nullable
      private Snapshot last;
      private long used = -4611686018427387904L;
      private int lastSwing = -1;
      @Nullable
      private Vec3 nearest;
      private boolean threat;

      private void watch(Vec3 target, Vec3 watcher, boolean attacking) {
         if (this.nearest == null || watcher.distanceToSqr(target) < this.nearest.distanceToSqr(target)) {
            this.nearest = watcher;
         }

         this.threat |= attacking;
      }

      private void sample(FightBody t, long now) {
         boolean fresh = this.last == null || now - this.last.tick() > 10L;
         Vec3 velocity = fresh ? Vec3.ZERO : this.velocity(t.pos(), now);
         FightBody.Cast cast = t.cast();
         boolean swung = t.swingTicks() >= 0 && (this.lastSwing < 0 || t.swingTicks() < this.lastSwing);
         this.lastSwing = t.swingTicks();
         Snapshot s = new Snapshot(
            now,
            t.pos(),
            velocity,
            t.look(),
            cast == null ? "" : cast.moveId(),
            Snapshot.Cast.at(now, cast),
            swung,
            t.health() / Math.max(1.0, t.maxHealth()),
            t.stunned() || t.bound(),
            !t.onGround(),
            t.meleeStance()
         );
         if (this.nearest != null && !fresh) {
            Vec3 out = FootworkRules.flat(t.pos().subtract(this.nearest));
            Vec3 facing = FootworkRules.flat(t.look());
            this.habits
               .observe(
                  now,
                  cast != null && this.last.castMove().isEmpty(),
                  swung,
                  FootworkRules.distance(t.pos(), this.nearest),
                  velocity.x * out.x + velocity.z * out.z,
                  velocity.z * out.x - velocity.x * out.z,
                  this.threat,
                  t.guarding(),
                  s.health() > this.last.health() + 1.0E-4,
                  s.health() < this.last.health() - 1.0E-4,
                  velocity.x * facing.z - velocity.z * facing.x,
                  velocity.dot(facing),
                  t.swingTicks() < 0
               );
         }

         this.nearest = null;
         this.threat = false;
         this.last = s;
         this.seen.add(s);
      }

      private Vec3 velocity(Vec3 pos, long now) {
         Snapshot back = this.seen.at(now - 3L);
         if (back == null || now - back.tick() > 6L) {
            back = this.last;
         }

         Vec3 v = pos.subtract(back.pos()).scale(1.0 / Math.max(1L, now - back.tick()));
         return v.lengthSqr() > 4.0 ? Vec3.ZERO : v;
      }
   }
}
