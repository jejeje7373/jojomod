package com.blockclover.combat.ai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class GroupTokens {
   private static final int SILENT = 10;
   private static final int WAITING = 15;
   private static final int LONGEST = 400;
   private final Map<UUID, GroupTokens.Member> members = new LinkedHashMap<>();
   private int fallen;
   private long lastStart = -4611686018427387904L;
   private long knocked = -4611686018427387904L;

   public void beat(FightBody body, long now, boolean recovering) {
      this.beat(body.id(), body.pos(), now);
      GroupTokens.Member m = this.members.get(body.id());
      m.body = body;
      m.recovering = recovering;
   }

   public void beat(UUID id, Vec3 pos, long now) {
      GroupTokens.Member m = this.members.computeIfAbsent(id, k -> new GroupTokens.Member());
      m.beat = now;
      m.pos = pos;
      this.members.values().removeIf(ox -> now - ox.beat > 10L && this.drop(ox));

      for (GroupTokens.Member o : this.members.values()) {
         if (now - o.since > 400L) {
            o.attack = o.tell = false;
         }
      }
   }

   public boolean take(UUID id, long now, boolean tell, int attackers, int tells, int gap) {
      return this.take(id, now, tell, attackers, tells, gap, false, Integer.MAX_VALUE);
   }

   public boolean take(UUID id, long now, boolean tell, int attackers, int tells, int gap, boolean onWard, int wardAttackers) {
      return this.take(id, now, tell, attackers, tells, gap, onWard, wardAttackers, null, Integer.MAX_VALUE);
   }

   public boolean take(
      UUID id, long now, boolean tell, int attackers, int tells, int gap, boolean onWard, int wardAttackers, @Nullable UUID target, int perTarget
   ) {
      GroupTokens.Member m = this.members.get(id);
      if (m == null) {
         return false;
      } else {
         int attacking = 0;
         int telling = 0;
         int ward = 0;
         int onTarget = 0;
         boolean first = this.members.size() <= 1 || now - this.lastStart >= gap;

         for (GroupTokens.Member o : this.members.values()) {
            if (o != m) {
               attacking += o.attack ? 1 : 0;
               telling += o.tell ? 1 : 0;
               ward += o.attack && o.onWard ? 1 : 0;
               onTarget += o.attack && target != null && target.equals(o.target) ? 1 : 0;
               first &= o.attack || now - o.wanted > 15L || o.served >= m.served;
            }
         }

         if (first && attacking < attackers && onTarget < perTarget && (!tell || telling < tells) && (!onWard || ward < wardAttackers)) {
            m.attack = true;
            m.tell |= tell;
            m.onWard = onWard;
            m.target = target;
            m.since = m.served = this.lastStart = now;
            m.wanted = -4611686018427387904L;
            return true;
         } else {
            m.wanted = now;
            return false;
         }
      }
   }

   public boolean takeTell(UUID id, int tells) {
      GroupTokens.Member m = this.members.get(id);
      if (m != null && !m.tell) {
         int telling = 0;

         for (GroupTokens.Member o : this.members.values()) {
            telling += o != m && o.tell ? 1 : 0;
         }

         if (telling >= tells) {
            return false;
         } else {
            m.tell = true;
            m.since = m.beat;
            return true;
         }
      } else {
         return true;
      }
   }

   public void release(UUID id) {
      this.release(id, false);
   }

   public void release(UUID id, boolean keepTell) {
      GroupTokens.Member m = this.members.get(id);
      if (m != null) {
         m.attack = false;
         m.tell &= keepTell;
      }
   }

   public boolean engaged(UUID id) {
      return this.members.entrySet().stream().anyMatch(e -> !e.getKey().equals(id) && e.getValue().attack);
   }

   public boolean recovering(UUID id) {
      return this.members.entrySet().stream().anyMatch(e -> !e.getKey().equals(id) && e.getValue().recovering);
   }

   public List<FightBody> bodies(UUID id) {
      List<FightBody> out = new ArrayList<>();
      this.members.forEach((k, m) -> {
         if (!k.equals(id) && m.body != null && m.body.alive()) {
            out.add(m.body);
         }
      });
      return out;
   }

   @Nullable
   public FightBody attacker(UUID id) {
      for (Entry<UUID, GroupTokens.Member> e : this.members.entrySet()) {
         if (!e.getKey().equals(id) && e.getValue().attack && e.getValue().body != null) {
            return e.getValue().body;
         }
      }

      return null;
   }

   @Nullable
   public FightBody recoverer(UUID id) {
      for (Entry<UUID, GroupTokens.Member> e : this.members.entrySet()) {
         if (!e.getKey().equals(id) && e.getValue().recovering && e.getValue().body != null) {
            return e.getValue().body;
         }
      }

      return null;
   }

   public int down() {
      int down = this.fallen;

      for (GroupTokens.Member m : this.members.values()) {
         down += dead(m) ? 1 : 0;
      }

      return down;
   }

   private static boolean dead(GroupTokens.Member m) {
      return m.body != null && m.body.health() <= 0.0;
   }

   private boolean drop(GroupTokens.Member m) {
      this.fallen = this.fallen + (dead(m) ? 1 : 0);
      m.body = null;
      return true;
   }

   public int index(UUID id) {
      int i = 0;

      for (UUID k : this.members.keySet()) {
         if (k.equals(id)) {
            return i;
         }

         i++;
      }

      return i;
   }

   public void knocked(long now) {
      this.knocked = now;
   }

   public long sinceKnocked(long now) {
      return now - this.knocked;
   }

   public void leave(UUID id) {
      GroupTokens.Member m = this.members.remove(id);
      if (m != null) {
         this.drop(m);
      }
   }

   public int size() {
      return this.members.size();
   }

   public boolean attacking(UUID id) {
      GroupTokens.Member m = this.members.get(id);
      return m != null && m.attack;
   }

   public boolean telling(UUID id) {
      GroupTokens.Member m = this.members.get(id);
      return m != null && m.tell;
   }

   public List<Vec3> others(UUID id) {
      List<Vec3> out = new ArrayList<>();
      this.members.forEach((k, m) -> {
         if (!k.equals(id)) {
            out.add(m.pos);
         }
      });
      return out;
   }

   private static final class Member {
      Vec3 pos = Vec3.ZERO;
      long beat;
      long since;
      long served = Long.MIN_VALUE;
      long wanted = -4611686018427387904L;
      boolean attack;
      boolean tell;
      boolean recovering;
      boolean onWard;
      @Nullable
      FightBody body;
      @Nullable
      UUID target;
   }
}
