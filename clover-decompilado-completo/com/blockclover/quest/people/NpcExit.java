package com.blockclover.quest.people;

import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverPerson;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class NpcExit {
   private static final int POLL_TICKS = 10;
   private static final double WALK_STRIDE = 24.0;
   private static final double WALK_SPEED = 0.7;
   private static final int QA_LOG = 64;
   private static final Map<UUID, NpcExit.Exiting> EXITING = new LinkedHashMap<>();
   private static final Deque<NpcExit.Removal> REMOVALS = new ArrayDeque<>();
   private static boolean registered;

   private NpcExit() {
   }

   static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!EXITING.isEmpty() && e.getServer().getTickCount() % 10 == 0) {
               EXITING.values().removeIf(NpcExit::step);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            EXITING.values().forEach(x -> x.mob.discard());
            EXITING.clear();
            REMOVALS.clear();
         });
      }
   }

   public static void begin(Mob mob) {
      begin(mob, new NpcExit.Plan(List.of(), NpcExitRules.Config.DEFAULT, null, null));
   }

   public static void begin(Mob mob, NpcExit.Plan plan) {
      if (!mob.isRemoved() && mob.level() instanceof ServerLevel level && !EXITING.containsKey(mob.getUUID())) {
         if (Combat.claimOf(mob).present()) {
            FighterKits.yieldFight(mob);
         }

         if (mob instanceof CloverFighter fighter) {
            fighter.setBrain(null);
         }

         if (mob instanceof CloverPerson person) {
            person.setTransientSpawn(true);
            person.setTalkerId(-1);
         }

         if (!(mob instanceof CloverPerson)) {
            mob.goalSelector.removeAllGoals(g -> true);
         }

         mob.clearHome();
         mob.setTarget(null);
         mob.getNavigation().stop();
         List<double[]> route = plan.route();
         if (route.isEmpty()) {
            double[] to = NpcExitRules.awayPoint(plan.cfg(), mob.getX(), mob.getZ(), viewers(level, mob, plan), mob.getYRot());
            route = List.of(new double[]{to[0], mob.getY(), to[1]});
         }

         EXITING.put(mob.getUUID(), new NpcExit.Exiting(mob, plan, route, level.getGameTime()));
      }
   }

   public static boolean exiting(Entity entity) {
      return EXITING.containsKey(entity.getUUID());
   }

   public static void pollNow(Entity entity) {
      NpcExit.Exiting x = EXITING.get(entity.getUUID());
      if (x != null && step(x)) {
         EXITING.remove(entity.getUUID());
      }
   }

   public static boolean sees(ServerPlayer player, Vec3 at) {
      NpcExitRules.Config cfg = NpcExitRules.Config.DEFAULT;
      return !NpcExitRules.unseenBy(cfg, at.x, at.z, List.of(viewer(player)), cfg.nearRadius());
   }

   public static List<NpcExit.Removal> removalsForQa() {
      return List.copyOf(REMOVALS);
   }

   private static boolean step(NpcExit.Exiting x) {
      Mob mob = x.mob;
      if (!mob.isRemoved() && mob.level() instanceof ServerLevel level) {
         long var10 = level.getGameTime();
         NpcExitRules.Config cfg = x.plan.cfg();
         List viewers = viewers(level, mob, x.plan);
         if (x.fadeAt < 0L) {
            x.leg = NpcExitRules.leg(cfg.arriveRadius(), x.route, x.leg, mob.getX(), mob.getZ());
            String what = NpcExitRules.decide(cfg, mob.getX(), mob.getZ(), viewers, var10 - x.since, x.leg >= x.route.size());
            if ("remove".equals(what)) {
               return remove(x, "remove", viewers);
            } else {
               BooleanSupplier hold = x.plan.hold();
               if (!("fade".equals(what) && mob instanceof CloverPerson person) || hold != null && hold.getAsBoolean()) {
                  walk(x, var10);
                  return false;
               } else {
                  mob.getNavigation().stop();
                  person.setFaded(true);
                  x.fadeAt = var10 + cfg.fadeTicks();
                  return false;
               }
            }
         } else {
            return var10 < x.fadeAt ? false : remove(x, "fade", viewers);
         }
      } else {
         return true;
      }
   }

   private static boolean remove(NpcExit.Exiting x, String how, List<NpcExitRules.Viewer> viewers) {
      Mob mob = x.mob;
      NpcExitRules.Config cfg = x.plan.cfg();
      boolean seen = !NpcExitRules.unseenBy(cfg, mob.getX(), mob.getZ(), viewers, cfg.nearRadius());
      String npc = mob instanceof CloverPerson person ? person.npcId() : mob.getType().toShortString();
      if (REMOVALS.size() >= 64) {
         REMOVALS.removeFirst();
      }

      REMOVALS.addLast(new NpcExit.Removal(mob.getUUID(), npc, x.start, mob.position(), how, seen));
      mob.discard();
      return true;
   }

   private static void walk(NpcExit.Exiting x, long now) {
      Mob mob = x.mob;
      BooleanSupplier hold = x.plan.hold();
      if (now < x.since + x.plan.cfg().lingerTicks() || hold != null && hold.getAsBoolean() || x.leg >= x.route.size()) {
         mob.getNavigation().stop();
      } else if (mob.getNavigation().isDone()) {
         double[] to = x.route.get(x.leg);
         double dx = to[0] - mob.getX();
         double dz = to[2] - mob.getZ();
         double d = Math.sqrt(dx * dx + dz * dz);
         double k = d > 24.0 ? 24.0 / d : 1.0;
         double tx = mob.getX() + dx * k;
         double tz = mob.getZ() + dz * k;
         if (mob.level().isLoaded(BlockPos.containing(tx, mob.getY(), tz))) {
            mob.getNavigation().moveTo(tx, mob.getY() + (to[1] - mob.getY()) * k, tz, 0.7);
         }
      }
   }

   private static List<NpcExitRules.Viewer> viewers(ServerLevel level, Mob mob, NpcExit.Plan plan) {
      double r = plan.cfg().viewFarRadius() + 2.0;
      AABB box = new AABB(mob.getX() - r, level.getMinY() - 64, mob.getZ() - r, mob.getX() + r, level.getMaxY() + 64, mob.getZ() + r);
      List<NpcExitRules.Viewer> out = new ArrayList<>();

      for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, box)) {
         if (!p.isSpectator() && (plan.viewers() == null ? mob.broadcastToPlayer(p) : plan.viewers().test(p))) {
            out.add(viewer(p));
         }
      }

      return out;
   }

   private static NpcExitRules.Viewer viewer(ServerPlayer p) {
      return new NpcExitRules.Viewer(p.getX(), p.getZ(), p.getYRot());
   }

   private static final class Exiting {
      final Mob mob;
      final NpcExit.Plan plan;
      final List<double[]> route;
      final long since;
      final Vec3 start;
      int leg;
      long fadeAt = -1L;

      Exiting(Mob mob, NpcExit.Plan plan, List<double[]> route, long since) {
         this.mob = mob;
         this.plan = plan;
         this.route = route;
         this.since = since;
         this.start = mob.position();
      }
   }

   public record Plan(List<double[]> route, NpcExitRules.Config cfg, @Nullable Predicate<ServerPlayer> viewers, @Nullable BooleanSupplier hold) {
   }

   public record Removal(UUID id, String npc, Vec3 start, Vec3 at, String how, boolean seen) {
   }
}
