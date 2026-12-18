package com.blockclover.combat;

import com.blockclover.magic.CloverMarsKit;
import com.blockclover.registry.CloverAttachments;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

public final class MarsThreat {
   private static final Map<Mob, MarsThreat.Fight> FIGHTS = new HashMap<>();
   private static final Map<LivingEntity, MarsThreat.Provocation> PROVOKED = new HashMap<>();

   private MarsThreat() {
   }

   static void blow(LivingEntity attacker, LivingEntity victim, double amount, String move) {
      if (victim instanceof Mob mob && !(amount <= 0.0)) {
         boolean mineral = CloverMarsKit.isPage(move) || CloverMarsCombat.holds(attacker);
         if (mineral || attacker instanceof Player || Combat.claimOf(attacker).present() || FIGHTS.containsKey(mob)) {
            double multiplier = move.equals("mars_heavy_armored_titan")
               ? CloverMarsKit.DATA.threat().titanMultiplier()
               : (mineral ? CloverMarsKit.DATA.threat().spellMultiplier() : 1.0);
            add(mob, attacker, amount * multiplier, mineral);
         }
      }
   }

   static void guard(LivingEntity attacker, LivingEntity source, double soaked) {
      if (attacker instanceof Mob mob) {
         add(mob, source, soaked * CloverMarsKit.DATA.threat().guardMultiplier(), true);
      }
   }

   static int provoke(LivingEntity victim, LivingEntity mars, int durationTicks, int bossTicks, double pvpReducePct) {
      if (victim != null
         && victim.isAlive()
         && !victim.isRemoved()
         && mars != null
         && mars.isAlive()
         && !mars.isRemoved()
         && victim != mars
         && victim.level() == mars.level()
         && !CloverLotusCombat.ally(mars, victim)
         && Combat.canHarm(mars, victim)) {
         int ticks = victim instanceof Mob mob && CloverNoelleCombat.boss(mob) ? bossTicks : durationTicks;
         if (ticks <= 0) {
            return 0;
         } else {
            long now = victim.level().getGameTime();
            PROVOKED.put(victim, new MarsThreat.Provocation(mars, now + ticks, Math.max(0.0, pvpReducePct)));
            if (victim instanceof Mob mobx && valid(mobx, mars)) {
               MarsThreat.Fight fight = FIGHTS.computeIfAbsent(mobx, m -> new MarsThreat.Fight());
               fight.active = true;
               fight.last = now;
               choose(mobx, fight);
            }

            return ticks;
         }
      } else {
         return 0;
      }
   }

   static double pvpDamageScale(LivingEntity attacker, LivingEntity victim) {
      if (!(attacker instanceof Player)) {
         return 1.0;
      } else {
         MarsThreat.Provocation p = activeProvocation(attacker);
         return p != null && p.mars() != victim ? Math.max(0.0, 1.0 - p.pvpReducePct() / 100.0) : 1.0;
      }
   }

   static boolean isProvokedBy(LivingEntity victim, LivingEntity mars) {
      MarsThreat.Provocation p = activeProvocation(victim);
      return p != null && p.mars() == mars;
   }

   @Nullable
   private static MarsThreat.Provocation activeProvocation(LivingEntity entity) {
      MarsThreat.Provocation p = PROVOKED.get(entity);
      if (p == null) {
         return null;
      } else {
         long now = entity.level().getGameTime();
         if (now < p.until() && entity.isAlive() && !entity.isRemoved() && p.mars().isAlive() && !p.mars().isRemoved() && p.mars().level() == entity.level()) {
            return p;
         } else {
            PROVOKED.remove(entity);
            return null;
         }
      }
   }

   static double score(LivingEntity victim, LivingEntity source) {
      MarsThreat.Fight fight = victim instanceof Mob mob ? FIGHTS.get(mob) : null;
      return fight == null ? 0.0 : fight.scores.getOrDefault(source, 0.0);
   }

   static boolean targeting(LivingEntity enemy, LivingEntity ally) {
      if (!(enemy instanceof Mob mob)) {
         return false;
      } else {
         MarsThreat.Fight fight = FIGHTS.get(mob);
         return mob.getTarget() == ally || fight != null && fight.active && fight.focus == ally;
      }
   }

   private static boolean valid(Mob mob, LivingEntity f) {
      return f != null
         && f.isAlive()
         && !f.isRemoved()
         && f.level() == mob.level()
         && mob.distanceToSqr(f) < 2304.0
         && !CloverLotusCombat.ally(mob, f)
         && Combat.canHarm(mob, f)
         && CloverLotusCombat.canTarget(mob, f);
   }

   private static void add(Mob mob, LivingEntity by, double value, boolean activate) {
      if (mob instanceof Enemy || mob instanceof NeutralMob || Combat.claimOf(mob).present() || mob.getTarget() != null) {
         if (valid(mob, by)) {
            MarsThreat.Fight fight = FIGHTS.computeIfAbsent(mob, m -> new MarsThreat.Fight());
            fight.active |= activate;
            fight.last = mob.level().getGameTime();
            fight.scores.merge(by, value, Double::sum);
            if (fight.active) {
               choose(mob, fight);
            }
         }
      }
   }

   private static void choose(Mob mob, MarsThreat.Fight fight) {
      MarsThreat.Provocation taunt = activeProvocation(mob);
      LivingEntity best;
      if (taunt != null && valid(mob, taunt.mars())) {
         best = taunt.mars();
      } else {
         best = valid(mob, fight.focus) ? fight.focus : null;
         if (best == null && valid(mob, mob.getTarget())) {
            best = mob.getTarget();
         }

         for (Entry<LivingEntity, Double> entry : fight.scores.entrySet()) {
            LivingEntity candidate = entry.getKey();
            if (valid(mob, candidate)
               && (best == null || entry.getValue() > fight.scores.getOrDefault(best, 0.0) * CloverMarsKit.DATA.threat().retargetRatio())) {
               best = candidate;
            }
         }
      }

      fight.focus = best;
      if (best != null && mob.getTarget() != best && !Combat.claimOf(mob).present()) {
         mob.setTarget(best);
      }

      publish(mob, best, best == null ? 0.0F : (float)Math.round(fight.scores.getOrDefault(best, 0.0)));
   }

   @Nullable
   public static UUID preferred(LivingEntity f) {
      if (f instanceof Mob mob) {
         MarsThreat.Provocation taunt = activeProvocation(mob);
         if (taunt != null && valid(mob, taunt.mars())) {
            return taunt.mars().getUUID();
         }
      }

      MarsThreat.Fight fight = f instanceof Mob m ? FIGHTS.get(m) : null;
      return fight != null && fight.active && fight.focus != null ? fight.focus.getUUID() : null;
   }

   private static void publish(Mob mob, @Nullable LivingEntity focus, float threat) {
      CloverMarsStatus s = CloverMarsStatus.of(mob);
      int id = focus == null ? -1 : focus.getId();
      if (s.focusId() != id || s.focusThreat() != threat) {
         mob.setData(
            CloverAttachments.MARS_STATUS,
            new CloverMarsStatus(
               s.facets(),
               s.facetEnd(),
               s.armorHp(),
               s.armorEnd(),
               s.titanHp(),
               s.titanEnd(),
               s.swordNext(),
               s.swordEnd(),
               s.titanNext(),
               s.speed(),
               id,
               threat,
               s.guarding(),
               s.forming()
            )
         );
      }
   }

   static void tick() {
      PROVOKED.entrySet()
         .removeIf(
            entryx -> {
               LivingEntity entity = (LivingEntity)entryx.getKey();
               MarsThreat.Provocation p = (MarsThreat.Provocation)entryx.getValue();
               return !entity.isAlive()
                  || entity.isRemoved()
                  || !p.mars().isAlive()
                  || p.mars().isRemoved()
                  || p.mars().level() != entity.level()
                  || entity.level().getGameTime() >= p.until();
            }
         );

      for (Entry<Mob, MarsThreat.Fight> entry : List.copyOf(FIGHTS.entrySet())) {
         Mob m = entry.getKey();
         MarsThreat.Fight f = entry.getValue();
         long t = m.level().getGameTime();
         if (m.isAlive() && !m.isRemoved() && (t - f.last < CloverMarsKit.DATA.facets().expire() || PROVOKED.containsKey(m))) {
            if (t % CloverMarsKit.DATA.threat().decayPeriod() == 0L) {
               f.scores.keySet().removeIf(e -> !valid(m, e));
               f.scores.replaceAll((e, score) -> score * CloverMarsKit.DATA.threat().decay());
            }

            if (f.active && (m.getTarget() != f.focus && !Combat.claimOf(m).present() || t % 10L == 0L)) {
               choose(m, f);
            }
         } else {
            FIGHTS.remove(m);
            if (f.active) {
               publish(m, null, 0.0F);
            }
         }
      }
   }

   static void forget(LivingEntity e) {
      PROVOKED.remove(e);
      PROVOKED.values().removeIf(p -> p.mars() == e);
      if (e instanceof Mob m && FIGHTS.remove(m) != null) {
         publish(m, null, 0.0F);
      }

      for (Entry<Mob, MarsThreat.Fight> entry : FIGHTS.entrySet()) {
         if (entry.getValue().scores.remove(e) != null && entry.getValue().focus == e) {
            entry.getValue().focus = null;
            if (entry.getValue().active) {
               choose(entry.getKey(), entry.getValue());
            }
         }
      }
   }

   static void clear() {
      FIGHTS.clear();
      PROVOKED.clear();
   }

   private static final class Fight {
      final Map<LivingEntity, Double> scores = new HashMap<>();
      boolean active;
      long last;
      LivingEntity focus;
   }

   private record Provocation(LivingEntity mars, long until, double pvpReducePct) {
   }
}
