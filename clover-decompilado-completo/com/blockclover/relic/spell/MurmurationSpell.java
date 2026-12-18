package com.blockclover.relic.spell;

import com.blockclover.aim.SpellClip;
import com.blockclover.combat.CloverDefaultDodge;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.combat.clash.ClashIndex;
import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;
import com.blockclover.relic.RelicSwitch;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class MurmurationSpell implements RelicSpell {
   public static final String MOVE = "scroll_murmuration";
   @Nullable
   private static volatile MurmurationRules.Params cachedParams;
   private static final Map<UUID, MurmurationSpell.State> ACTIVE = new HashMap<>();
   private static final Map<UUID, Integer> QA_LAST_CATCHES = new HashMap<>();
   private static final Map<UUID, Integer> QA_LAST_BATS_LEFT = new HashMap<>();
   private static final Map<UUID, Integer> QA_LAST_PASS_HITS = new HashMap<>();

   public MurmurationSpell() {
      ScrollServer.attach(this);
   }

   public static MurmurationRules.Params params() {
      MurmurationRules.Params p = cachedParams;
      if (p == null) {
         cachedParams = p = ScrollParamLoader.load("scroll_murmuration", MurmurationRules.Params.CODEC);
      }

      return p;
   }

   @Override
   public String moveId() {
      return "scroll_murmuration";
   }

   @Override
   public void onRegister() {
      ScrollServer.register();
   }

   @Override
   public void release(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         MurmurationRules.Params p = params();
         MurmurationSpell.State s = new MurmurationSpell.State(level, caster, cast, p);
         ACTIVE.put(caster.getUUID(), s);
         QA_LAST_CATCHES.put(caster.getUUID(), 0);
         QA_LAST_BATS_LEFT.put(caster.getUUID(), p.batCount());
         QA_LAST_PASS_HITS.put(caster.getUUID(), 0);
         stepState(s);
      }
   }

   @Override
   public void tick(RelicCast cast, int age) {
      MurmurationSpell.State s = ACTIVE.get(cast.caster().getUUID());
      if (s != null && s.castStart == cast.start()) {
         stepState(s);
      }
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      UUID id = cast.caster().getUUID();
      MurmurationSpell.State s = ACTIVE.get(id);
      if (s != null && s.castStart == cast.start()) {
         if (reason == EndReason.CASTER_GONE) {
            ACTIVE.remove(id, s);
            Tells.drop(cast.caster());
         } else if (reason != EndReason.FINISHED && s.rulesState.phase == MurmurationRules.Phase.WINDUP) {
            ACTIVE.remove(id, s);
            Tells.drop(cast.caster());
         }
      }
   }

   void tickAll(MinecraftServer server) {
      if (!ACTIVE.isEmpty()) {
         Iterator<MurmurationSpell.State> it = ACTIVE.values().iterator();

         while (it.hasNext()) {
            MurmurationSpell.State s = it.next();
            if (RelicSwitch.on(server) && !s.caster.isRemoved() && s.caster.isAlive() && s.caster.level() == s.level) {
               stepState(s);
               if (MurmurationRules.castDone(s.rulesState)) {
                  it.remove();
               }
            } else {
               Tells.drop(s.caster);
               it.remove();
            }
         }
      }
   }

   void dropIds(Set<UUID> drop) {
      for (UUID id : drop) {
         MurmurationSpell.State s = ACTIVE.remove(id);
         if (s != null) {
            Tells.drop(s.caster);
         }
      }
   }

   void clearAll() {
      ACTIVE.clear();
      QA_LAST_CATCHES.clear();
      QA_LAST_BATS_LEFT.clear();
      QA_LAST_PASS_HITS.clear();
   }

   public static boolean orbitInPlay() {
      if (ACTIVE.isEmpty()) {
         return false;
      } else {
         for (MurmurationSpell.State s : ACTIVE.values()) {
            if (s.rulesState.phase == MurmurationRules.Phase.ORBIT && s.rulesState.catches < s.params.maxCatches()) {
               return true;
            }
         }

         return false;
      }
   }

   @Nullable
   public static MurmurationSpell.CatchContact previewCatchMissile(LivingEntity attacker, ClashContacts.Key piece, Vec3 from, Vec3 to, double radius) {
      if (!ACTIVE.isEmpty() && attacker.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         String pieceKey = pieceKey(piece);
         MurmurationSpell.State bestState = null;
         ScrollControlRules.OrbitCrossing bestCross = null;

         for (MurmurationSpell.State s : ACTIVE.values()) {
            if (s.rulesState.phase == MurmurationRules.Phase.ORBIT
               && s.level == level
               && s.caster.isAlive()
               && !s.caster.isSpectator()
               && s.rulesState.catches < s.params.maxCatches()
               && s.rulesState.bats >= s.params.batsPerCatch()
               && !s.rulesState.caughtIds.contains(pieceKey)
               && ClashIndex.hostile(attacker, s.caster)) {
               ScrollControlRules.OrbitCrossing cross = ScrollControlRules.sweptOrbitCrossing(
                  s.caster.getX(),
                  s.caster.getY(),
                  s.caster.getZ(),
                  s.params.orbitRadius(),
                  s.params.orbitHeightMin(),
                  s.params.orbitHeightMax(),
                  from.x,
                  from.y,
                  from.z,
                  to.x,
                  to.y,
                  to.z,
                  radius,
                  1.0
               );
               if (cross != null && (bestCross == null || cross.share() < bestCross.share())) {
                  bestState = s;
                  bestCross = cross;
               }
            }
         }

         return bestState != null && bestCross != null
            ? new MurmurationSpell.CatchContact(bestState.caster, new Vec3(bestCross.x(), bestCross.y(), bestCross.z()))
            : null;
      } else {
         return null;
      }
   }

   public static boolean commitCatchMissile(LivingEntity attacker, LivingEntity holder, ClashContacts.Key piece, Vec3 hitAt) {
      if (holder.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         MurmurationSpell.State s = ACTIVE.get(holder.getUUID());
         if (s == null || s.rulesState.phase != MurmurationRules.Phase.ORBIT || s.level != level || !s.caster.isAlive()) {
            return false;
         } else if (!ClashIndex.hostile(attacker, s.caster)) {
            return false;
         } else {
            String pieceKey = pieceKey(piece);
            return recordCatch(s, pieceKey, hitAt);
         }
      } else {
         return false;
      }
   }

   @Nullable
   public static MurmurationSpell.SwallowResult trySwallowLane(LivingEntity attacker, String moveId, Vec3 from, Vec3 to, double laneRadius, double cutShare) {
      if (!ACTIVE.isEmpty() && attacker.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         String laneKey = "lane:" + attacker.getId() + ":" + moveId + ":" + level.getGameTime();
         MurmurationSpell.State bestState = null;
         ScrollControlRules.OrbitCrossing bestCross = null;

         for (MurmurationSpell.State s : ACTIVE.values()) {
            if (s.rulesState.phase == MurmurationRules.Phase.ORBIT
               && s.level == level
               && s.caster.isAlive()
               && !s.caster.isSpectator()
               && s.rulesState.catches < s.params.maxCatches()
               && s.rulesState.bats >= s.params.batsPerCatch()
               && !s.rulesState.caughtIds.contains(laneKey)
               && ClashIndex.hostile(attacker, s.caster)) {
               ScrollControlRules.OrbitCrossing cross = ScrollControlRules.sweptOrbitCrossing(
                  s.caster.getX(),
                  s.caster.getY(),
                  s.caster.getZ(),
                  s.params.orbitRadius(),
                  -0.5,
                  Math.max(s.params.orbitHeightMax(), s.caster.getBbHeight() + 0.5),
                  from.x,
                  from.y,
                  from.z,
                  to.x,
                  to.y,
                  to.z,
                  laneRadius,
                  cutShare
               );
               if (cross != null) {
                  Vec3 hitAt = new Vec3(cross.x(), cross.y(), cross.z());
                  double losLift = from.y < s.caster.getY() + 0.5 ? 1.0 : 0.0;
                  Vec3 losFrom = from.add(0.0, losLift, 0.0);
                  Vec3 losTo = hitAt.add(0.0, losLift, 0.0);
                  if ((from.equals(hitAt) || SpellClip.clear(level, losFrom, losTo, attacker)) && (bestCross == null || cross.share() < bestCross.share())) {
                     bestState = s;
                     bestCross = cross;
                  }
               }
            }
         }

         if (bestState != null && bestCross != null) {
            Vec3 hitAt = new Vec3(bestCross.x(), bestCross.y(), bestCross.z());
            return !recordCatch(bestState, laneKey, hitAt) ? null : new MurmurationSpell.SwallowResult(bestCross.share(), hitAt);
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static boolean recordCatch(MurmurationSpell.State s, String key, Vec3 hitAt) {
      if (s.rulesState.catches >= s.params.maxCatches() || s.rulesState.bats < s.params.batsPerCatch()) {
         return false;
      } else if (!s.rulesState.caughtIds.add(key)) {
         return false;
      } else {
         s.rulesState.catches++;
         int minBats = s.params.batCount() - s.params.maxCatches() * s.params.batsPerCatch();
         s.rulesState.bats = Math.max(minBats, s.rulesState.bats - s.params.batsPerCatch());
         QA_LAST_CATCHES.put(s.caster.getUUID(), s.rulesState.catches);
         QA_LAST_BATS_LEFT.put(s.caster.getUUID(), s.rulesState.bats);
         return true;
      }
   }

   private static String pieceKey(ClashContacts.Key piece) {
      return piece.entity() + ":" + piece.move() + ":" + piece.start() + ":" + piece.index();
   }

   private static void stepState(MurmurationSpell.State s) {
      ServerLevel level = s.level;
      long now = level.getGameTime();
      if (now != s.lastStepTick) {
         s.lastStepTick = now;
         LivingEntity caster = s.caster;
         if (caster.isAlive() && !caster.isRemoved() && caster.level() == level && RelicSwitch.on(level.getServer())) {
            MurmurationRules.Params p = s.params;
            int age = (int)(now - s.castStart);
            Vec3 queryCenter = s.rulesState.targetPos != null && s.rulesState.phase == MurmurationRules.Phase.PASSES
               ? new Vec3(s.rulesState.targetPos[0], s.rulesState.targetPos[1], s.rulesState.targetPos[2])
               : caster.position();
            double queryRadius = s.rulesState.phase == MurmurationRules.Phase.PASSES ? 10.0 : p.maxRange() + 3.0;
            List<LivingEntity> nearby = ScrollServer.near(caster, queryCenter, queryRadius, 6.0, 8.0);
            Map<String, LivingEntity> byId = new HashMap<>(nearby.size());
            List<MurmurationRules.Body> targets = new ArrayList<>(nearby.size());

            for (LivingEntity e : nearby) {
               String key = e.getUUID().toString();
               byId.put(key, e);
               targets.add(new MurmurationRules.Body(key, new double[]{e.getX(), e.getY(), e.getZ()}, e.getBbHeight(), CloverDefaultDodge.isDodgingAny(e, now)));
            }

            Vec3 eye = caster.getEyePosition();
            Vec3 aimPoint = ScrollServer.aim(s.cast, p.maxRange());
            Vec3 aimDir = aimPoint.subtract(eye);
            if (aimDir.lengthSqr() < 1.0E-6) {
               aimDir = caster.getLookAngle();
            }

            MurmurationRules.Aim aim = new MurmurationRules.Aim(new double[]{eye.x, eye.y, eye.z}, new double[]{aimDir.x, aimDir.y, aimDir.z});
            MurmurationRules.Body casterBody = new MurmurationRules.Body(
               caster.getUUID().toString(), new double[]{caster.getX(), caster.getY(), caster.getZ()}, caster.getBbHeight()
            );
            MurmurationRules.World world = new MurmurationRules.World(
               id -> {
                  LivingEntity e = byId.get(id);
                  return e == null || CloverLotusCombat.ally(caster, e) || !Combat.canHarm(caster, e);
               },
               (a, b) -> !SpellClip.clear(level, new Vec3(a[0], a[1], a[2]), new Vec3(b[0], b[1], b[2]), caster),
               (bx, bz) -> GlacierBreathSpell.waterSurfaceY(level, bx, bz, queryCenter.y),
               (gx, gz) -> {
                  double gy = ScrollServer.ground(level, gx, gz, caster.getY() + 4.0, 12.0);
                  return Double.isFinite(gy) ? gy : caster.getY();
               }
            );

            for (MurmurationRules.Event ev : MurmurationRules.stepCast(s.rulesState, age, casterBody, aim, targets, List.of(), world, p)) {
               handleEvent(s, level, ev, byId);
            }
         } else {
            s.rulesState.cancelled = true;
            Tells.drop(caster);
         }
      }
   }

   private static void handleEvent(MurmurationSpell.State s, ServerLevel level, MurmurationRules.Event ev, Map<String, LivingEntity> byId) {
      LivingEntity caster = s.caster;
      MurmurationRules.Params p = s.params;
      if (ev.type() == MurmurationRules.EventType.GATHER && ev.from() != null && ev.to() != null) {
         Vec3 fromGround = ScrollServer.onGround(level, caster, new Vec3(ev.from()[0], ev.from()[1], ev.from()[2]));
         Vec3 toGround = ScrollServer.onGround(level, caster, new Vec3(ev.to()[0], ev.to()[1], ev.to()[2]));
         Tells.show(caster, TellShape.line(fromGround, toGround, p.swoopRadius()), ev.warnTicks(), "scroll_murmuration");
      } else if (ev.type() == MurmurationRules.EventType.HIT) {
         LivingEntity victim = byId.get(ev.id());
         if (victim != null && victim.isAlive()) {
            Vec3 from = s.rulesState.swoopLine != null
               ? new Vec3(s.rulesState.swoopLine.from()[0], s.rulesState.swoopLine.from()[1], s.rulesState.swoopLine.from()[2])
               : caster.position();
            if (ScrollServer.hit(caster, victim, "scroll_murmuration", ev.damage(), from, ev.pass() == p.passes() - 1)) {
               QA_LAST_PASS_HITS.merge(caster.getUUID(), 1, Integer::sum);
            }
         }
      }
   }

   public static boolean qaActive(UUID casterId) {
      return ACTIVE.containsKey(casterId);
   }

   public static int qaLastCatches(UUID casterId) {
      return QA_LAST_CATCHES.getOrDefault(casterId, 0);
   }

   public static int qaLastBatsLeft(UUID casterId) {
      return QA_LAST_BATS_LEFT.getOrDefault(casterId, 0);
   }

   public static int qaLastPassHits(UUID casterId) {
      return QA_LAST_PASS_HITS.getOrDefault(casterId, 0);
   }

   public record CatchContact(LivingEntity holder, Vec3 at) {
   }

   private static final class State {
      final ServerLevel level;
      final LivingEntity caster;
      final RelicCast cast;
      final long castStart;
      final MurmurationRules.Params params;
      final MurmurationRules.CastState rulesState;
      long lastStepTick = Long.MIN_VALUE;

      State(ServerLevel level, LivingEntity caster, RelicCast cast, MurmurationRules.Params params) {
         this.level = level;
         this.caster = caster;
         this.cast = cast;
         this.castStart = cast.start();
         this.params = params;
         MurmurationRules.Body casterBody = new MurmurationRules.Body(
            caster.getUUID().toString(), new double[]{caster.getX(), caster.getY(), caster.getZ()}, caster.getBbHeight()
         );
         this.rulesState = MurmurationRules.beginCast(casterBody, 0, params);
      }
   }

   public record SwallowResult(double share, Vec3 at) {
   }
}
