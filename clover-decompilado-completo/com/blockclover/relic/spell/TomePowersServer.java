package com.blockclover.relic.spell;

import com.blockclover.aim.SpellClip;
import com.blockclover.combat.Binds;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverMagnaCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.HitFeelKey;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.Strike;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.combat.clash.ClashIndex;
import com.blockclover.combat.vault.VaultFightService;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverMoveSounds;
import com.blockclover.magic.motion.TomeReversalMotion;
import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.net.TomeBindingPayload;
import com.blockclover.relic.net.TomeConfinementPayload;
import com.blockclover.relic.net.TomeReversalPayload;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class TomePowersServer {
   public static final String WARDEN_TAG = "blockclover_warden_profile";
   public static final String UNBINDABLE_TAG = "blockclover_unbindable";
   private static final int MAX_FLIGHT_AGE = 180;
   private static final double ROOT_DRIFT = 0.35;
   private static final double EPS = 1.0E-6;
   private static final Map<UUID, TomePowersServer.ConfinementState> CONFINEMENTS = new HashMap<>();
   private static final Map<UUID, TomePowersServer.BindingState> BINDINGS = new HashMap<>();
   private static final Map<UUID, TomePowersServer.ReversalState> REVERSALS = new HashMap<>();
   private static final List<TomePowersServer.ReturnedFlight> RETURNED = new ArrayList<>();
   private static final Map<UUID, UUID> BOUND_VICTIMS = new HashMap<>();
   private static final Map<UUID, Long> LAST_PULSE_TICK = new HashMap<>();
   private static final Map<UUID, Long> LAST_RELEASE_TICK = new HashMap<>();
   private static final Map<UUID, Integer> LAST_RELEASE_COUNT = new HashMap<>();

   private TomePowersServer() {
   }

   public static boolean confinementInPlay() {
      return !CONFINEMENTS.isEmpty();
   }

   public static boolean reversalInPlay() {
      return !REVERSALS.isEmpty();
   }

   public static boolean hasStandingConfinement(UUID casterId) {
      TomePowersServer.ConfinementState st = CONFINEMENTS.get(casterId);
      return st != null && st.risen && !st.fading && !st.ended;
   }

   public static boolean isConfinementFading(UUID casterId) {
      TomePowersServer.ConfinementState st = CONFINEMENTS.get(casterId);
      return st != null && st.fading && !st.ended;
   }

   public static boolean isBoundByTome(UUID victimId) {
      return BOUND_VICTIMS.containsKey(victimId);
   }

   @Nullable
   public static TomePowersServer.ArenaSnapshot activeConfinementOf(UUID casterId) {
      TomePowersServer.ConfinementState st = CONFINEMENTS.get(casterId);
      if (st != null && st.risen && !st.fading && !st.ended) {
         int up = 0;

         for (TomeConfinementRules.Segment s : st.segments) {
            if (s.standing()) {
               up++;
            }
         }

         return new TomePowersServer.ArenaSnapshot(st.lockedCenter, st.spec.radius(), up, st.holdEnd);
      } else {
         return null;
      }
   }

   public static int standingSegments(UUID casterId) {
      TomePowersServer.ConfinementState st = CONFINEMENTS.get(casterId);
      if (st != null && st.risen && !st.fading && !st.ended) {
         int up = 0;

         for (TomeConfinementRules.Segment s : st.segments) {
            if (s.standing()) {
               up++;
            }
         }

         return up;
      } else {
         return 0;
      }
   }

   public static int gapSegments(UUID casterId) {
      TomePowersServer.ConfinementState st = CONFINEMENTS.get(casterId);
      if (st != null && st.risen) {
         int gaps = 0;

         for (TomeConfinementRules.Segment s : st.segments) {
            if (s.state == TomeConfinementRules.SegmentState.GAP) {
               gaps++;
            }
         }

         return gaps;
      } else {
         return 0;
      }
   }

   public static int gapSegments(UUID casterId, TomeConfinementRules.GapReason reason) {
      TomePowersServer.ConfinementState st = CONFINEMENTS.get(casterId);
      if (st != null && st.risen) {
         int gaps = 0;

         for (TomeConfinementRules.Segment s : st.segments) {
            if (s.state == TomeConfinementRules.SegmentState.GAP && s.gapReason == reason) {
               gaps++;
            }
         }

         return gaps;
      } else {
         return 0;
      }
   }

   public static double[] standingSegmentElevations(UUID casterId) {
      TomePowersServer.ConfinementState st = CONFINEMENTS.get(casterId);
      return st != null && st.risen ? st.segments.stream().filter(TomeConfinementRules.Segment::standing).mapToDouble(s -> s.ay).toArray() : new double[0];
   }

   @Nullable
   public static TomeBindingRules.DragStopReason lastDragStop(UUID casterId, UUID victimId) {
      TomePowersServer.BindingState st = BINDINGS.get(casterId);
      if (st == null) {
         return null;
      } else {
         for (TomePowersServer.ActiveChain ch : st.chains) {
            if (ch.locked.targetId().equals(victimId)) {
               return ch.lastStopReason;
            }
         }

         return null;
      }
   }

   public static String bindingDebug(UUID casterId) {
      TomePowersServer.BindingState st = BINDINGS.get(casterId);
      if (st == null) {
         return "none";
      } else {
         StringBuilder sb = new StringBuilder(
            String.format(Locale.ROOT, "anchor=(%.2f,%.2f,%.2f) chains=%d [", st.anchorPos.x, st.anchorPos.y, st.anchorPos.z, st.chains.size())
         );

         for (TomePowersServer.ActiveChain ch : st.chains) {
            sb.append(
               String.format(
                  Locale.ROOT,
                  "{idx=%d eid=%d dist=%.2f blk=%s phase=%s stop=%s} ",
                  ch.locked.index(),
                  ch.targetEntityId,
                  ch.locked.distance(),
                  ch.blocked,
                  ch.phase,
                  ch.lastStopReason
               )
            );
         }

         return sb.append("]").toString();
      }
   }

   public static int heldCount(UUID casterId) {
      TomePowersServer.ReversalState st = REVERSALS.get(casterId);
      return st != null && !st.released ? st.held.size() : 0;
   }

   public static long lastPulseTick(UUID casterId) {
      return LAST_PULSE_TICK.getOrDefault(casterId, Long.MIN_VALUE);
   }

   public static long lastReleaseTick(UUID casterId) {
      return LAST_RELEASE_TICK.getOrDefault(casterId, Long.MIN_VALUE);
   }

   public static int lastReleaseCount(UUID casterId) {
      return LAST_RELEASE_COUNT.getOrDefault(casterId, 0);
   }

   public static int activeConfinements() {
      return CONFINEMENTS.size();
   }

   public static int activeBindings() {
      return BINDINGS.size();
   }

   public static int activeReversals() {
      return REVERSALS.size();
   }

   public static int activeReturnedFlights() {
      return RETURNED.size();
   }

   static boolean isWarden(LivingEntity caster) {
      return "vault_warden".equals(Combat.kitOf(caster)) || caster.entityTags().contains("blockclover_warden_profile");
   }

   static boolean isUnbindableBoss(LivingEntity victim) {
      if (victim.entityTags().contains("blockclover_unbindable")) {
         return true;
      } else if (!(victim instanceof EnderDragon) && !(victim instanceof WitherBoss)) {
         String kit = Combat.kitOf(victim);
         return kit != null && !kit.isEmpty() && FighterKits.isBossKit(kit);
      } else {
         return true;
      }
   }

   static boolean isArmoured(LivingEntity victim) {
      return HitStun.armoured(victim) || CloverMagnaCombat.flightArmoured(victim);
   }

   static boolean isAllyOrProtected(LivingEntity caster, LivingEntity target) {
      return target == caster || CloverLotusCombat.ally(caster, target) || !Combat.canHarm(caster, target);
   }

   static void startConfinement(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         if (!CONFINEMENTS.containsKey(caster.getUUID())) {
            boolean warden = isWarden(caster);
            TomePowerConfig.ConfinementSpec spec = TomePowerConfig.get().confinement(warden);
            CONFINEMENTS.put(caster.getUUID(), new TomePowersServer.ConfinementState(level, caster, cast, spec, warden));
         }
      }
   }

   static void lockConfinement(RelicCast cast) {
      TomePowersServer.ConfinementState st = CONFINEMENTS.get(cast.caster().getUUID());
      if (st != null && !st.locked && st.startTick == cast.start()) {
         if (st.level.getGameTime() - st.startTick >= st.spec.lock()) {
            lockConfinementAt(st, cast.aimAtLock());
         }
      }
   }

   static void tickConfinementCast(RelicCast cast, int age) {
      TomePowersServer.ConfinementState st = CONFINEMENTS.get(cast.caster().getUUID());
      if (st != null && st.startTick == cast.start() && !st.risen) {
         if (!st.locked && age >= st.spec.warnFrom() && age <= st.spec.lock()) {
            Vec3 want = confinementAimSpot(st, null);
            long tellStart = st.startTick + st.spec.warnFrom();
            int tellDuration = Math.max(1, st.spec.rise() - st.spec.warnFrom());
            TellShape taken = Tells.follow(st.caster, TellShape.circle(want, st.spec.radius()), tellStart, tellDuration, st.startTick + st.spec.lock());
            st.takenCenter = taken.origin();
            if (age == st.spec.lock()) {
               lockConfinementAt(st, st.takenCenter);
            }
         }
      }
   }

   static void endConfinementCast(RelicCast cast, EndReason reason) {
      TomePowersServer.ConfinementState st = CONFINEMENTS.get(cast.caster().getUUID());
      if (st != null && st.startTick == cast.start()) {
         if (!st.risen && reason != EndReason.FINISHED) {
            CONFINEMENTS.remove(cast.caster().getUUID());
            Tells.drop(cast.caster());
            sendConfinementSync(st, true, (byte)5);
         }
      }
   }

   private static void lockConfinementAt(TomePowersServer.ConfinementState st, @Nullable Vec3 fallbackAim) {
      if (!st.locked) {
         Vec3 want = confinementAimSpot(st, fallbackAim);
         TellShape locked = Tells.lock(st.caster, TellShape.circle(want, st.spec.radius()), st.startTick + st.spec.warnFrom());
         st.lockedCenter = locked.origin();
         st.takenCenter = st.lockedCenter;
         st.locked = true;
         sendConfinementSync(st, false, (byte)0);
      }
   }

   private static Vec3 confinementAimSpot(TomePowersServer.ConfinementState st, @Nullable Vec3 overrideAim) {
      LivingEntity caster = st.caster;
      ServerLevel level = st.level;
      TomePowerConfig.ConfinementSpec spec = st.spec;
      Vec3 raw;
      if (st.warden) {
         List<TomeConfinementRules.AimCandidate> foes = collectConfinementFoes(level, caster, spec.range() + spec.radius() + 12.0);
         TomeConfinementRules.BossAimPlan plan = TomeConfinementRules.bossAim(spec, caster.getX(), caster.getY(), caster.getZ(), foes);
         raw = new Vec3(plan.x(), plan.y(), plan.z());
      } else if (overrideAim != null) {
         raw = overrideAim;
      } else {
         raw = ScrollServer.aim(st.cast, spec.range());
      }

      double[] clamped = TomeConfinementRules.clampRange(caster.getX(), caster.getZ(), raw.x, raw.z, spec.range());
      return ScrollServer.onGround(level, caster, new Vec3(clamped[0], raw.y, clamped[1]));
   }

   private static void stepConfinement(TomePowersServer.ConfinementState st, long now) {
      if (!aliveInLevel(st.caster, st.level)) {
         if (!st.risen) {
            Tells.drop(st.caster);
         }

         sendConfinementSync(st, true, (byte)5);
         st.ended = true;
      } else {
         long age = now - st.startTick;
         if (!st.risen) {
            if (!st.locked && age >= st.spec.lock()) {
               lockConfinementAt(st, st.takenCenter);
            }

            if (age >= st.spec.rise()) {
               if (!st.locked) {
                  lockConfinementAt(st, st.takenCenter);
               }

               raiseConfinement(st, now);
            }
         } else if (!st.ended) {
            if (!st.castFinished && age >= st.spec.riseEnd()) {
               st.castFinished = true;
               CloverCastService.finishRelic(st.caster);
            }

            if (st.fading) {
               if (now >= st.fadeEndTick) {
                  st.ended = true;
               }
            } else {
               boolean casterInside = TomeConfinementRules.insideRing(st.segments, st.caster.getX(), st.caster.getZ());
               st.holdEnd = TomeConfinementRules.shortenIfOutside(now, st.holdEnd, st.riseEndTick, casterInside, st.spec);
               if (now > st.holdEnd) {
                  st.fading = true;
                  st.fadeEndTick = now + st.spec.fade();
                  Vec3 soundPos = st.lockedCenter.add(0.0, 1.0, 0.0);
                  CloverMoveSounds.cueAt(st.caster, "tome_confinement", "road/tome_conf_crumble", soundPos);
                  CloverMoveSounds.cueAt(st.caster, "tome_confinement", "road/tome_conf_sink", soundPos);
                  CloverMoveSounds.cueAt(st.caster, "tome_confinement", "road/tome_conf_settle", soundPos);
                  sendConfinementSync(st, false, (byte)4);
               } else {
                  enforceConfinementWalls(st);
               }
            }
         }
      }
   }

   private static void raiseConfinement(TomePowersServer.ConfinementState st, long now) {
      TomePowerConfig cfg = TomePowerConfig.get();
      Vec3 c = st.lockedCenter;
      st.segments = TomeConfinementRules.ringSegments(st.spec, c.x, c.y, c.z);
      TomeConfinementRules.WorldProbe probe = worldProbe(st.level, cfg.drop());
      AABB search = new AABB(c, c).inflate(st.spec.radius() + 2.5, 4.0, st.spec.radius() + 2.5);
      List<LivingEntity> nearby = st.level.getEntitiesOfClass(LivingEntity.class, search, ex -> ex.isAlive() && !ex.isSpectator());
      Map<UUID, LivingEntity> byId = new HashMap<>();
      List<TomeConfinementRules.Body> bodies = new ArrayList<>(nearby.size());

      for (LivingEntity e : nearby) {
         byId.put(e.getUUID(), e);
         bodies.add(new TomeConfinementRules.Body(e.getUUID(), e.getX(), e.getY(), e.getZ(), bodyRadiusOf(e, cfg), e.getBbHeight()));
      }

      List<TomeConfinementRules.Segment> alreadyUp = new ArrayList<>(st.segments.size());

      for (TomeConfinementRules.Segment seg : st.segments) {
         TomeConfinementRules.seatSegmentOnTerrain(seg, c.y, cfg.drop(), probe);
         TomeConfinementRules.RiseOutcome out = TomeConfinementRules.planSegmentRise(st.spec, cfg.drop(), seg, alreadyUp, bodies, probe);
         if (out.up()) {
            alreadyUp.add(seg);

            for (TomeConfinementRules.Nudge nudge : out.nudges()) {
               LivingEntity e = byId.get(nudge.id());
               if (e != null && e.isAlive()) {
                  teleportKeepLook(e, nudge.toX(), nudge.toY(), nudge.toZ());

                  for (int i = 0; i < bodies.size(); i++) {
                     TomeConfinementRules.Body old = bodies.get(i);
                     if (old.id().equals(nudge.id())) {
                        bodies.set(i, new TomeConfinementRules.Body(old.id(), nudge.toX(), nudge.toY(), nudge.toZ(), old.radius(), old.height()));
                        break;
                     }
                  }
               }
            }
         }
      }

      st.risen = true;
      st.riseEndTick = st.startTick + st.spec.riseEnd();
      boolean casterInside = TomeConfinementRules.insideRing(st.segments, st.caster.getX(), st.caster.getZ());
      st.holdEnd = TomeConfinementRules.initialHoldEnd(st.riseEndTick, casterInside, st.spec);

      for (LivingEntity e : nearby) {
         st.lastPos.put(e.getUUID(), e.position());
      }

      Vec3 soundPos = c.add(0.0, 1.0, 0.0);
      CloverMoveSounds.cueAt(st.caster, "tome_confinement", "road/tome_conf_tear", soundPos);
      CloverMoveSounds.cueAt(st.caster, "tome_confinement", "road/tome_conf_boom", soundPos);
      CloverMoveSounds.cueAt(st.caster, "tome_confinement", "road/tome_conf_voice", soundPos);
      CloverMoveSounds.cueAt(st.caster, "tome_confinement", "road/tome_conf_seat", soundPos);
      CloverMoveSounds.cueAt(st.caster, "tome_confinement", "road/tome_conf_grit", soundPos);
      sendConfinementSync(st, false, (byte)1);
   }

   private static void enforceConfinementWalls(TomePowersServer.ConfinementState st) {
      TomePowerConfig cfg = TomePowerConfig.get();
      TomeConfinementRules.WorldProbe probe = worldProbe(st.level, cfg.drop());
      Vec3 c = st.lockedCenter;
      AABB search = new AABB(c, c).inflate(st.spec.radius() + 3.0, st.spec.height() + 2.5, st.spec.radius() + 3.0);
      Set<UUID> seen = new HashSet<>();

      for (LivingEntity e : st.level.getEntitiesOfClass(LivingEntity.class, search, entity -> entity.isAlive() && !entity.isSpectator())) {
         UUID id = e.getUUID();
         seen.add(id);
         Vec3 cur = e.position();
         Vec3 prev = st.lastPos.get(id);
         if (prev == null) {
            st.lastPos.put(id, cur);
         } else {
            double r = bodyRadiusOf(e, cfg);
            double[] fixed = TomeConfinementRules.blockBodyMove(
               st.segments, st.spec.thickness(), r, prev.x, prev.z, cur.x, cur.z, cur.y, cur.y + e.getBbHeight()
            );
            if (fixed != null) {
               if (!probe.solidColumn(fixed[0], fixed[1], r, cur.y, cur.y + e.getBbHeight())) {
                  teleportKeepLook(e, fixed[0], cur.y, fixed[1]);
                  Vec3 vel = e.getDeltaMovement();
                  e.setDeltaMovement(0.0, vel.y, 0.0);
                  st.lastPos.put(id, new Vec3(fixed[0], cur.y, fixed[1]));
               } else {
                  st.lastPos.put(id, cur);
               }
            } else {
               st.lastPos.put(id, cur);
            }
         }
      }

      st.lastPos.keySet().retainAll(seen);
   }

   @Nullable
   public static TomePowersServer.WallContact hitWallOnLine(LivingEntity attacker, Vec3 from, Vec3 to, double padRadius, double damage) {
      if (!CONFINEMENTS.isEmpty() && attacker.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         TomeConfinementRules.WallHit best = null;
         TomePowersServer.ConfinementState bestState = null;

         for (TomePowersServer.ConfinementState st : CONFINEMENTS.values()) {
            if (st.level == level && st.risen && !st.fading && !st.ended) {
               TomeConfinementRules.WallHit hit = TomeConfinementRules.segmentOnLine(st.segments, from.x, from.y, from.z, to.x, to.y, to.z, padRadius);
               if (hit != null && (best == null || hit.share() < best.share())) {
                  best = hit;
                  bestState = st;
               }
            }
         }

         if (best != null && bestState != null) {
            boolean broke = damage > 0.0 && TomeConfinementRules.hurtSegment(best.segment(), damage, level.getGameTime());
            Vec3 at = new Vec3(best.hitX(), best.hitY(), best.hitZ());
            if (damage > 0.0) {
               playSegmentHitAudio(bestState, at, broke);
               sendConfinementSync(bestState, false, (byte)(broke ? 3 : 2));
            }

            return new TomePowersServer.WallContact(at, broke, best.share());
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   public static boolean blocksLine(LivingEntity attacker, Vec3 from, Vec3 to) {
      return !CONFINEMENTS.isEmpty() && attacker.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())
         ? wallShareOnLine(level, from, to) <= 1.0
         : false;
   }

   private static double wallShareOnLine(ServerLevel level, Vec3 from, Vec3 to) {
      double best = 2.0;

      for (TomePowersServer.ConfinementState st : CONFINEMENTS.values()) {
         if (st.level == level && st.risen && !st.fading && !st.ended) {
            TomeConfinementRules.WallHit hit = TomeConfinementRules.segmentOnLine(st.segments, from.x, from.y, from.z, to.x, to.y, to.z, 0.0);
            if (hit != null && hit.share() < best) {
               best = hit.share();
            }
         }
      }

      return best;
   }

   private static boolean wallBlocksBodyDrag(ServerLevel level, double fromX, double fromZ, double toX, double toZ, double y0, double y1) {
      double midY = (y0 + y1) * 0.5;

      for (TomePowersServer.ConfinementState st : CONFINEMENTS.values()) {
         if (st.level == level && st.risen && !st.fading && !st.ended) {
            if (TomeConfinementRules.segmentOnLine(st.segments, fromX, midY, fromZ, toX, midY, toZ, 0.25) != null) {
               return true;
            }

            if (TomeConfinementRules.blockBodyMove(st.segments, st.spec.thickness(), TomePowerConfig.get().bodyRadius(), fromX, fromZ, toX, toZ, y0, y1)
               != null) {
               return true;
            }
         }
      }

      return false;
   }

   public static boolean interceptWall(LivingEntity attacker, Vec3 from, Vec3 to, double damage) {
      return hitWallOnLine(attacker, from, to, 0.05, damage) != null;
   }

   public static boolean hitWallMelee(LivingEntity attacker, double reach, double arcDeg, double damage) {
      if (!CONFINEMENTS.isEmpty() && !(damage <= 0.0) && attacker.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         Vec3 look = attacker.getLookAngle();
         double fl = Math.hypot(look.x, look.z);
         if (fl < 1.0E-6) {
            return false;
         } else {
            double fx = look.x / fl;
            double fz = look.z / fl;
            double cosLim = Math.cos(Math.toRadians(arcDeg * 0.5));
            double ax = attacker.getX();
            double ay = attacker.getY();
            double az = attacker.getZ();
            TomeConfinementRules.Segment best = null;
            TomePowersServer.ConfinementState bestState = null;
            double bestDist = Double.POSITIVE_INFINITY;

            for (TomePowersServer.ConfinementState st : CONFINEMENTS.values()) {
               if (st.level == level && st.risen && !st.fading && !st.ended) {
                  for (TomeConfinementRules.Segment s : st.segments) {
                     if (s.standing() && !(ay + attacker.getBbHeight() < s.ay) && !(ay > s.ay + s.height)) {
                        double d = TomeConfinementRules.distanceToSegment(ax, az, s);
                        if (!(d > reach + st.spec.thickness() * 0.5 + 1.0E-6)) {
                           double dx = s.midX() - ax;
                           double dz = s.midZ() - az;
                           double len = Math.hypot(dx, dz);
                           if ((!(len > 1.0E-6) || !((dx * fx + dz * fz) / len < cosLim - 1.0E-6)) && d < bestDist) {
                              bestDist = d;
                              best = s;
                              bestState = st;
                           }
                        }
                     }
                  }
               }
            }

            if (best != null && bestState != null) {
               boolean broke = TomeConfinementRules.hurtSegment(best, damage, level.getGameTime());
               Vec3 at = new Vec3(best.midX(), best.ay + 1.1, best.midZ());
               playSegmentHitAudio(bestState, at, broke);
               sendConfinementSync(bestState, false, (byte)(broke ? 3 : 2));
               return true;
            } else {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   public static int hitWallArea(LivingEntity attacker, Vec3 centre, double radius, double damage) {
      if (!CONFINEMENTS.isEmpty() && !(damage <= 0.0) && attacker.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         int hit = 0;
         long now = level.getGameTime();

         for (TomePowersServer.ConfinementState st : CONFINEMENTS.values()) {
            if (st.level == level && st.risen && !st.fading && !st.ended) {
               boolean stateHit = false;
               boolean stateBroke = false;
               Vec3 lastAt = centre;

               for (TomeConfinementRules.Segment s : st.segments) {
                  if (s.standing()
                     && !(centre.y + radius < s.ay - 1.0)
                     && !(centre.y - radius > s.ay + s.height + 1.0)
                     && TomeConfinementRules.distanceToSegment(centre.x, centre.z, s) <= radius + 1.0E-6) {
                     boolean broke = TomeConfinementRules.hurtSegment(s, damage, now);
                     lastAt = new Vec3(s.midX(), s.ay + 1.1, s.midZ());
                     stateHit = true;
                     stateBroke |= broke;
                     hit++;
                  }
               }

               if (stateHit) {
                  playSegmentHitAudio(st, lastAt, stateBroke);
                  sendConfinementSync(st, false, (byte)(stateBroke ? 3 : 2));
               }
            }
         }

         return hit;
      } else {
         return 0;
      }
   }

   private static void playSegmentHitAudio(TomePowersServer.ConfinementState st, Vec3 at, boolean broke) {
      if (broke) {
         CloverMoveSounds.cueAt(st.caster, "tome_confinement", "road/tome_conf_seg_break", at);
         CloverMoveSounds.cueAt(st.caster, "tome_confinement", "road/tome_conf_seg_dust", at);
      } else {
         CloverMoveSounds.cueAt(st.caster, "tome_confinement", "road/tome_conf_seg_hit", at);
      }
   }

   static void startBinding(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         boolean warden = isWarden(caster);
         TomePowerConfig.BindingSpec spec = TomePowerConfig.get().binding(warden);
         TomePowersServer.BindingState prev = BINDINGS.remove(caster.getUUID());
         if (prev != null) {
            letGoBinding(prev, level.getGameTime());
         }

         BINDINGS.put(caster.getUUID(), new TomePowersServer.BindingState(level, caster, cast, spec, warden));
      }
   }

   static void lockBinding(RelicCast cast) {
      TomePowersServer.BindingState st = BINDINGS.get(cast.caster().getUUID());
      if (st != null && !st.locked && st.startTick == cast.start()) {
         if (st.level.getGameTime() - st.startTick >= st.spec.lock()) {
            lockBindingAt(st, cast.aimAtLock(), st.level.getGameTime());
         }
      }
   }

   static void tickBindingCast(RelicCast cast, int age) {
      TomePowersServer.BindingState st = BINDINGS.get(cast.caster().getUUID());
      if (st != null && st.startTick == cast.start() && !st.anchored) {
         if (!st.locked && age >= st.spec.warnFrom() && age <= st.spec.lock()) {
            Vec3 want = bindingAimSpot(st, null);
            long tellStart = st.startTick + st.spec.warnFrom();
            int tellDuration = Math.max(1, st.spec.anchor() - st.spec.warnFrom());
            TellShape taken = Tells.follow(st.caster, TellShape.circle(want, st.spec.radius()), tellStart, tellDuration, st.startTick + st.spec.lock());
            st.takenAnchor = taken.origin();
            if (age == st.spec.lock()) {
               lockBindingAt(st, st.takenAnchor, st.level.getGameTime());
            }
         }
      }
   }

   static void endBindingCast(RelicCast cast, EndReason reason) {
      TomePowersServer.BindingState st = BINDINGS.get(cast.caster().getUUID());
      if (st != null && st.startTick == cast.start()) {
         if (!st.anchored && reason != EndReason.FINISHED) {
            BINDINGS.remove(cast.caster().getUUID());
            Tells.drop(cast.caster());
            sendBindingSync(st, true);
         }
      }
   }

   private static void lockBindingAt(TomePowersServer.BindingState st, @Nullable Vec3 fallbackAim, long now) {
      if (!st.locked) {
         Vec3 want = bindingAimSpot(st, fallbackAim);
         TellShape locked = Tells.lock(st.caster, TellShape.circle(want, st.spec.radius()), st.startTick + st.spec.warnFrom());
         st.anchorPos = locked.origin();
         st.takenAnchor = st.anchorPos;
         st.locked = true;
         List<LivingEntity> near = ScrollServer.near(st.caster, st.anchorPos, st.spec.radius() + 1.0, 2.5, 4.0);
         Map<UUID, Integer> entityIds = new HashMap<>(near.size());
         List<TomeBindingRules.Target> candidates = new ArrayList<>(near.size());

         for (LivingEntity e : near) {
            entityIds.put(e.getUUID(), e.getId());
            boolean ally = isAllyOrProtected(st.caster, e);
            boolean alreadyBound = Binds.isBound(e) || isBoundByTome(e.getUUID());
            boolean immune = Binds.isBindImmune(e) || st.warden && !VaultFightService.controlAllowed(st.caster.getUUID(), e.getUUID(), now);
            candidates.add(
               new TomeBindingRules.Target(
                  e.getUUID(), e.getX(), e.getY(), e.getZ(), e.isAlive(), ally, alreadyBound, immune, isUnbindableBoss(e), isArmoured(e)
               )
            );
         }

         for (TomeBindingRules.LockedChain lc : TomeBindingRules.selectTargets(st.spec, st.anchorPos.x, st.anchorPos.y, st.anchorPos.z, candidates)) {
            st.chains.add(new TomePowersServer.ActiveChain(lc, entityIds.getOrDefault(lc.targetId(), -1), st.spec.chainHeight()));
         }

         sendBindingSync(st, false);
      }
   }

   private static Vec3 bindingAimSpot(TomePowersServer.BindingState st, @Nullable Vec3 overrideAim) {
      LivingEntity caster = st.caster;
      ServerLevel level = st.level;
      TomePowerConfig.BindingSpec spec = st.spec;
      Vec3 raw;
      if (st.warden) {
         List<LivingEntity> near = ScrollServer.near(caster, caster.position(), spec.range() + spec.radius() + 10.0, 6.0, 8.0);
         List<TomeBindingRules.Target> foes = new ArrayList<>();

         for (LivingEntity e : near) {
            if (!isAllyOrProtected(caster, e) && (e instanceof ServerPlayer || foes.isEmpty())) {
               foes.add(new TomeBindingRules.Target(e.getUUID(), e.getX(), e.getY(), e.getZ(), true, false, false, false, false, false));
            }
         }

         TomeBindingRules.BossAimPlan plan = TomeBindingRules.bossAim(spec, caster.getX(), caster.getY(), caster.getZ(), foes);
         raw = new Vec3(plan.x(), plan.y(), plan.z());
      } else if (overrideAim != null) {
         raw = overrideAim;
      } else {
         raw = ScrollServer.aim(st.cast, spec.range());
      }

      double[] clamped = TomeConfinementRules.clampRange(caster.getX(), caster.getZ(), raw.x, raw.z, spec.range());
      return ScrollServer.onGround(level, caster, new Vec3(clamped[0], raw.y, clamped[1]));
   }

   private static boolean stepBinding(TomePowersServer.BindingState st, long now) {
      if (!aliveInLevel(st.caster, st.level)) {
         if (!st.anchored) {
            Tells.drop(st.caster);
         }

         letGoBinding(st, now);
         sendBindingSync(st, true);
         return false;
      } else {
         long age = now - st.startTick;
         if (!st.anchored) {
            if (!st.locked && age >= st.spec.lock()) {
               lockBindingAt(st, st.takenAnchor, now);
            }

            if (age < st.spec.anchor()) {
               return true;
            }

            if (!st.locked) {
               lockBindingAt(st, st.takenAnchor, now);
            }

            anchorAndLaunchChains(st, now);
         }

         if (st.anchored && !st.castFinished && age >= st.spec.anchor() + 4) {
            st.castFinished = true;
            CloverCastService.finishRelic(st.caster);
         }

         boolean anyActive = false;

         for (TomePowersServer.ActiveChain ch : st.chains) {
            if (stepChain(st, ch, now)) {
               anyActive = true;
            }
         }

         if (anyActive) {
            return true;
         } else {
            long minKeep = st.spec.anchor() + 14;

            for (TomePowersServer.ActiveChain chx : st.chains) {
               if (chx.endedAtTick >= 0L && (chx.phase == TomePowersServer.ChainPhase.MISSED || chx.phase == TomePowersServer.ChainPhase.CAUGHT_RESISTED)) {
                  minKeep = Math.max(minKeep, chx.endedAtTick - st.startTick + 8L);
               }
            }

            if (age < minKeep) {
               return true;
            } else {
               st.finishedAt = (int)Math.max((long)(st.spec.anchor() + 1), now - st.startTick);
               sendBindingSync(st, false);
               return false;
            }
         }
      }
   }

   private static void anchorAndLaunchChains(TomePowersServer.BindingState st, long now) {
      st.anchored = true;
      Vec3 anchor = st.anchorPos;
      Vec3 soundPos = anchor.add(0.0, 0.5, 0.0);
      CloverMoveSounds.cueAt(st.caster, "tome_binding", "road/tome_bind_slam", soundPos);
      CloverMoveSounds.cueAt(st.caster, "tome_binding", "road/tome_bind_spike", soundPos);
      CloverMoveSounds.cueAt(st.caster, "tome_binding", "road/tome_bind_iron", soundPos);
      CloverMoveSounds.cueAt(st.caster, "tome_binding", "road/tome_bind_rumble", soundPos);
      if (!st.chains.isEmpty()) {
         CloverMoveSounds.cueAt(st.caster, "tome_binding", "road/tome_bind_launch", anchor.add(0.0, 1.0, 0.0));
         CloverMoveSounds.cueAt(st.caster, "tome_binding", "road/tome_bind_whip", anchor.add(0.0, 1.0, 0.0));
      }

      if (st.spec.slamDamage() > 0.0) {
         for (LivingEntity e : ScrollServer.near(st.caster, anchor, st.spec.slamRadius() + 0.5, 2.0, 3.0)) {
            if (!isAllyOrProtected(st.caster, e)) {
               double d = Math.hypot(e.getX() - anchor.x, e.getZ() - anchor.z);
               if (d <= st.spec.slamRadius() + 1.0E-6) {
                  ScrollServer.hit(st.caster, e, "tome_binding", (float)st.spec.slamDamage(), anchor, false);
               }
            }
         }
      }

      for (TomePowersServer.ActiveChain ch : st.chains) {
         double blockShare = blockShareOnLine(st.level, ch.from, ch.to, st.caster);
         double wallShare = wallShareOnLine(st.level, ch.from, ch.to);
         double cut = Math.min(blockShare, wallShare);
         if (cut <= 1.0) {
            ch.blocked = true;
            ch.to = ch.from.lerp(ch.to, cut);
         }

         ch.launchTick = now;
         double flatDist = Math.hypot(ch.to.x - ch.from.x, ch.to.z - ch.from.z);
         ch.arriveTick = TomeBindingRules.arriveTick(now, flatDist, st.spec);
         ch.phase = TomePowersServer.ChainPhase.FLYING;
      }

      sendBindingSync(st, false);
   }

   private static boolean stepChain(TomePowersServer.BindingState st, TomePowersServer.ActiveChain ch, long now) {
      if (ch.phase != TomePowersServer.ChainPhase.DONE
         && ch.phase != TomePowersServer.ChainPhase.MISSED
         && ch.phase != TomePowersServer.ChainPhase.CAUGHT_RESISTED) {
         LivingEntity target = resolveLiving(st.level, ch.locked.targetId());
         if (ch.phase != TomePowersServer.ChainPhase.FLYING) {
            if (ch.phase == TomePowersServer.ChainPhase.DRAG) {
               if (target != null && target.isAlive() && !target.isSpectator()) {
                  TomePowerConfig cfg = TomePowerConfig.get();
                  int stepIndex = (int)Math.max(1L, now - ch.dragStartTick);
                  double prevX = target.getX();
                  double prevY = target.getY();
                  double prevZ = target.getZ();
                  TomeBindingRules.DragStep step = TomeBindingRules.stepDrag(
                     prevX,
                     prevY,
                     prevZ,
                     ch.dragStart.x,
                     ch.dragStart.z,
                     ch.dragGoalX,
                     ch.dragGoalZ,
                     stepIndex,
                     st.spec.dragTicks(),
                     bodyRadiusOf(target, cfg),
                     target.getBbHeight(),
                     cfg.drop(),
                     dragWorld(st.level, cfg.drop())
                  );
                  double dx = step.x() - prevX;
                  double dy = step.y() - prevY;
                  double dz = step.z() - prevZ;
                  if (dx * dx + dy * dy + dz * dz > 1.0E-10) {
                     Vec3 vel = step.ended() ? Vec3.ZERO : new Vec3(dx, Math.max(0.0, dy), dz);
                     moveSmoothKeepLook(target, step.x(), step.y(), step.z(), vel);
                  }

                  if (target instanceof Mob mob) {
                     mob.getNavigation().stop();
                     mob.setZza(0.0F);
                     mob.setXxa(0.0F);
                  }

                  if (step.ended()) {
                     target.setDeltaMovement(0.0, Math.min(0.0, target.getDeltaMovement().y), 0.0);
                     ch.dragGoalX = target.getX();
                     ch.dragGoalZ = target.getZ();
                     ch.dragEndTick = now;
                     ch.lastStopReason = step.reason();
                     enterRoot(st, ch, target, now);
                  }

                  return true;
               } else {
                  releaseVictim(st, ch, target, now);
                  return false;
               }
            } else if (ch.phase != TomePowersServer.ChainPhase.ROOT) {
               return false;
            } else if (target != null && target.isAlive() && !target.isSpectator() && now < ch.rootUntil) {
               holdRooted(target, ch.rootAnchor);
               return true;
            } else {
               releaseVictim(st, ch, target, now);
               return false;
            }
         } else if (now < ch.arriveTick) {
            return true;
         } else {
            if (!ch.blocked) {
               double cut = Math.min(blockShareOnLine(st.level, ch.from, ch.to, st.caster), wallShareOnLine(st.level, ch.from, ch.to));
               if (cut <= 1.0) {
                  ch.blocked = true;
               }
            }

            if (!ch.blocked
               && target != null
               && target.isAlive()
               && !target.isSpectator()
               && !isAllyOrProtected(st.caster, target)
               && !Binds.isBound(target)
               && !isBoundByTome(target.getUUID())) {
               boolean caught = TomeBindingRules.caughtOnArrival(
                  st.anchorPos.x, st.anchorPos.z, ch.locked.lockedX(), ch.locked.lockedZ(), target.getX(), target.getZ(), st.spec.missOff()
               );
               if (!caught) {
                  ch.phase = TomePowersServer.ChainPhase.MISSED;
                  ch.endedAtTick = now;
                  sendBindingSync(st, false);
                  return false;
               } else {
                  Vec3 hitPos = target.position().add(0.0, 1.0, 0.0);
                  CloverMoveSounds.cueAt(st.caster, "tome_binding", "road/tome_bind_catch_clank", hitPos);
                  CloverMoveSounds.cueAt(st.caster, "tome_binding", "road/tome_bind_catch_thump", hitPos);
                  if (st.spec.catchDamage() > 0.0) {
                     ScrollServer.hit(st.caster, target, "tome_binding", (float)st.spec.catchDamage(), st.anchorPos, true);
                  }

                  if (!target.isAlive()) {
                     ch.phase = TomePowersServer.ChainPhase.DONE;
                     ch.endedAtTick = now;
                     sendBindingSync(st, false);
                     return false;
                  } else {
                     boolean immune = Binds.isBindImmune(target) || st.warden && !VaultFightService.controlAllowed(st.caster.getUUID(), target.getUUID(), now);
                     boolean holdable = TomeBindingRules.canHold(
                        isUnbindableBoss(target), isArmoured(target), Binds.isBound(target) || isBoundByTome(target.getUUID()), immune
                     );
                     if (!holdable) {
                        ch.phase = TomePowersServer.ChainPhase.CAUGHT_RESISTED;
                        ch.endedAtTick = now;
                        sendBindingSync(st, false);
                        return false;
                     } else {
                        ch.targetEntityId = target.getId();
                        ch.dragStart = target.position();
                        double[] goal = TomeBindingRules.dragGoal(st.anchorPos.x, st.anchorPos.z, target.getX(), target.getZ(), st.spec.dragTo());
                        ch.dragGoalX = goal[0];
                        ch.dragGoalZ = goal[1];
                        ch.dragStartTick = now;
                        ch.dragEndTick = now + st.spec.dragTicks();
                        BOUND_VICTIMS.put(target.getUUID(), st.caster.getUUID());
                        double d = Math.hypot(target.getX() - st.anchorPos.x, target.getZ() - st.anchorPos.z);
                        if (d <= st.spec.dragTo() + 1.0E-6) {
                           ch.dragEndTick = now;
                           ch.lastStopReason = TomeBindingRules.DragStopReason.ARRIVED;
                           enterRoot(st, ch, target, now);
                        } else {
                           ch.phase = TomePowersServer.ChainPhase.DRAG;
                           CloverMoveSounds.cueAt(st.caster, "tome_binding", "road/tome_bind_drag_scrape", target.position());
                           CloverMoveSounds.cueAt(st.caster, "tome_binding", "road/tome_bind_drag_chain", target.position());
                           sendBindingSync(st, false);
                        }

                        return true;
                     }
                  }
               }
            } else {
               ch.phase = TomePowersServer.ChainPhase.MISSED;
               ch.endedAtTick = now;
               sendBindingSync(st, false);
               return false;
            }
         }
      } else {
         return false;
      }
   }

   private static void enterRoot(TomePowersServer.BindingState st, TomePowersServer.ActiveChain ch, LivingEntity target, long now) {
      ch.phase = TomePowersServer.ChainPhase.ROOT;
      ch.rootAnchor = target.position();
      ch.rootUntil = now + st.spec.root();
      Vec3 soundPos = target.position().add(0.0, 1.0, 0.0);
      CloverMoveSounds.cueAt(st.caster, "tome_binding", "road/tome_bind_lock", soundPos);
      CloverMoveSounds.cueAt(st.caster, "tome_binding", "road/tome_bind_lock_snap", soundPos);
      sendBindingSync(st, false);
   }

   private static void holdRooted(LivingEntity target, Vec3 anchor) {
      target.setDeltaMovement(0.0, Math.min(0.0, target.getDeltaMovement().y), 0.0);
      if (target instanceof Mob mob) {
         mob.getNavigation().stop();
         mob.setZza(0.0F);
         mob.setXxa(0.0F);
      }

      double dx = target.getX() - anchor.x;
      double dz = target.getZ() - anchor.z;
      if (dx * dx + dz * dz > 0.12249999999999998) {
         teleportKeepLook(target, anchor.x, target.getY(), anchor.z);
      }
   }

   private static void releaseVictim(TomePowersServer.BindingState st, TomePowersServer.ActiveChain ch, @Nullable LivingEntity target, long now) {
      ch.phase = TomePowersServer.ChainPhase.DONE;
      ch.endedAtTick = now;
      BOUND_VICTIMS.remove(ch.locked.targetId(), st.caster.getUUID());
      Vec3 soundPos = (target != null ? target.position() : ch.rootAnchor).add(0.0, 0.8, 0.0);
      CloverMoveSounds.cueAt(st.caster, "tome_binding", "road/tome_bind_release", soundPos);
      CloverMoveSounds.cueAt(st.caster, "tome_binding", "road/tome_bind_slack", soundPos);
      CloverMoveSounds.cueAt(st.caster, "tome_binding", "road/tome_bind_dust", soundPos);
      if (target != null && target.isAlive()) {
         Binds.grantBindImmunity(target, st.spec.immune());
         if (st.warden) {
            VaultFightService.markControlEnd(st.caster.getUUID(), target.getUUID(), now);
         }
      }

      sendBindingSync(st, false);
   }

   private static void letGoBinding(TomePowersServer.BindingState st, long now) {
      for (TomePowersServer.ActiveChain ch : st.chains) {
         if (ch.phase != TomePowersServer.ChainPhase.DRAG && ch.phase != TomePowersServer.ChainPhase.ROOT) {
            ch.phase = TomePowersServer.ChainPhase.DONE;
         } else {
            releaseVictim(st, ch, resolveLiving(st.level, ch.locked.targetId()), now);
         }
      }
   }

   static void startReversal(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         boolean warden = isWarden(caster);
         TomePowerConfig.ReversalSpec spec = TomePowerConfig.get().reversal(warden);
         TomePowersServer.ReversalState st = new TomePowersServer.ReversalState(level, caster, cast, spec, warden);
         REVERSALS.put(caster.getUUID(), st);
         sendReversalSync(st, -1, false, false, (byte)0, null, null);
      }
   }

   static void pressReversal(RelicCast cast) {
      LivingEntity caster = cast.caster();
      TomePowersServer.ReversalState st = REVERSALS.get(caster.getUUID());
      if (st != null && !st.released && st.startTick == cast.start()) {
         long now = st.level.getGameTime();
         if (now - st.startTick >= st.spec.open()) {
            st.pressRequested = true;
            if (st.spec.releaseWarn() <= 0) {
               releaseReversal(st, now, "press", null, null);
               REVERSALS.remove(caster.getUUID(), st);
               CloverCastService.finishRelic(caster);
            }
         }
      }
   }

   static void endReversalCast(RelicCast cast, EndReason reason) {
      TomePowersServer.ReversalState st = REVERSALS.get(cast.caster().getUUID());
      if (st != null && st.startTick == cast.start()) {
         if (reason != EndReason.FINISHED) {
            REVERSALS.remove(cast.caster().getUUID(), st);
            Tells.drop(cast.caster());
            sendReversalSync(st, -1, false, true, (byte)4, null, null);
         } else if (!st.released && !st.warden) {
            releaseReversal(st, st.level.getGameTime(), "window", null, null);
            REVERSALS.remove(cast.caster().getUUID(), st);
         }
      }
   }

   private static boolean stepReversal(TomePowersServer.ReversalState st, long now) {
      if (st.released) {
         return false;
      } else if (!aliveInLevel(st.caster, st.level)) {
         Tells.drop(st.caster);
         sendReversalSync(st, -1, false, true, (byte)4, null, null);
         return false;
      } else {
         long age = now - st.startTick;
         Vec3 goal = reversalAimGoal(st, false);
         st.seal = TomeReversalRules.sealOf(st.caster.getX(), st.caster.getY(), st.caster.getZ(), goal.x, goal.z, st.spec);
         Integer warnFrom = st.spec.warnFrom();
         if (warnFrom != null && age >= warnFrom.intValue() && age < st.spec.open()) {
            long tellStart = st.startTick + warnFrom.intValue();
            Vec3 left = new Vec3(st.seal.cx() - st.seal.rx() * st.seal.radius(), st.caster.getY(), st.seal.cz() - st.seal.rz() * st.seal.radius());
            Vec3 right = new Vec3(st.seal.cx() + st.seal.rx() * st.seal.radius(), st.caster.getY(), st.seal.cz() + st.seal.rz() * st.seal.radius());
            TellShape bar = TellShape.line(left, right, 0.7);
            if (age < st.spec.form()) {
               Tells.follow(st.caster, bar, tellStart, st.spec.open() - warnFrom, st.startTick + st.spec.form());
            } else if (!st.openWarnLocked) {
               st.openWarnLocked = true;
               Tells.lock(st.caster, bar, tellStart);
            }
         }

         if (!st.opened && age >= st.spec.open()) {
            st.opened = true;
            Vec3 sealPos = new Vec3(st.seal.cx(), st.seal.cy(), st.seal.cz());
            CloverMoveSounds.cueAt(st.caster, "tome_reversal", "road/tome_rev_open", sealPos);
            sendReversalSync(st, -1, false, false, (byte)1, null, null);
         }

         if (st.spec.releaseWarn() > 0) {
            boolean wantLock = st.releaseAt < 0L
               && !st.held.isEmpty()
               && (st.pressRequested && age >= st.spec.open() || age >= st.spec.close() - st.spec.releaseWarn());
            if (wantLock) {
               st.releaseAim = reversalAimGoal(st, true);
               st.releaseSeal = TomeReversalRules.sealOf(st.caster.getX(), st.caster.getY(), st.caster.getZ(), st.releaseAim.x, st.releaseAim.z, st.spec);
               st.releaseAt = now + st.spec.releaseWarn();
               Vec3 from = new Vec3(st.releaseSeal.cx(), st.caster.getY(), st.releaseSeal.cz());
               Vec3 to = new Vec3(st.releaseAim.x, st.caster.getY(), st.releaseAim.z());
               Tells.show(st.caster, TellShape.line(from, to, st.spec.releaseWarnWidth() * 0.5), st.spec.releaseWarn(), "tome_reversal");
            }

            if (st.releaseAt >= 0L) {
               if (now >= st.releaseAt) {
                  releaseReversal(st, now, st.pressRequested ? "press" : "window", st.releaseAim, st.releaseSeal);
                  return false;
               }

               return true;
            }
         }

         if ((!st.pressRequested || age < st.spec.open()) && age < st.spec.close()) {
            return true;
         } else {
            releaseReversal(st, now, st.pressRequested ? "press" : "window", null, null);
            return false;
         }
      }
   }

   private static Vec3 reversalAimGoal(TomePowersServer.ReversalState st, boolean forRelease) {
      LivingEntity caster = st.caster;
      if (st.warden) {
         List<TomeReversalRules.AimCandidate> foes = collectReversalFoes(st.level, caster, 32.0);
         TomeReversalRules.BossAimPlan plan = TomeReversalRules.bossAim(caster.getX(), caster.getY(), caster.getZ(), foes, st.fedCounts, forRelease);
         return new Vec3(plan.x(), plan.y() + st.spec.aimHeight(), plan.z());
      } else if (caster instanceof ServerPlayer player) {
         return CloverCastService.aim(player, st.level, "tome_reversal");
      } else {
         Vec3 raw = ScrollServer.aim(st.cast, 24.0);
         return new Vec3(raw.x, raw.y + st.spec.aimHeight(), raw.z);
      }
   }

   private static void releaseReversal(
      TomePowersServer.ReversalState st, long now, String reason, @Nullable Vec3 lockedGoal, @Nullable TomeReversalRules.Seal lockedSeal
   ) {
      if (!st.released) {
         st.released = true;
         Vec3 goal = lockedGoal != null ? lockedGoal : reversalAimGoal(st, true);
         TomeReversalRules.Seal seal = lockedSeal != null
            ? lockedSeal
            : (st.seal != null ? st.seal : TomeReversalRules.sealOf(st.caster.getX(), st.caster.getY(), st.caster.getZ(), goal.x, goal.z, st.spec));
         int relTick = (int)Math.max((long)st.spec.open(), now - st.startTick);
         Vec3 sealPos = new Vec3(seal.cx(), seal.cy(), seal.cz());
         if (st.held.isEmpty()) {
            LAST_PULSE_TICK.put(st.caster.getUUID(), now);
            LAST_RELEASE_TICK.put(st.caster.getUUID(), now);
            LAST_RELEASE_COUNT.put(st.caster.getUUID(), 0);
            CloverMoveSounds.cueAt(st.caster, "tome_reversal", "road/tome_rev_pulse", sealPos);
            CloverMoveSounds.cueAt(st.caster, "tome_reversal", "road/tome_rev_dust", sealPos);
            sendReversalSync(st, relTick, true, false, (byte)3, sealPos, new Vec3(seal.nx(), 0.0, seal.nz()));
            CloverCastService.finishRelic(st.caster);
         } else {
            LAST_RELEASE_TICK.put(st.caster.getUUID(), now);
            LAST_RELEASE_COUNT.put(st.caster.getUUID(), st.held.size());

            for (TomePowersServer.HeldPiece piece : st.held) {
               double[] fromArr = TomeReversalRules.orbitPos(
                  seal, piece.slot, st.spec, piece.caughtAt.x, piece.caughtAt.y, piece.caughtAt.z, piece.catchTick, now
               );
               Vec3 from = new Vec3(fromArr[0], fromArr[1], fromArr[2]);
               double[] dir = TomeReversalRules.releaseDirection(seal, from.x, from.y, from.z, goal.x, goal.y, goal.z, piece.isVolley, piece.spreadDeg);
               piece.launchFrom = from;
               piece.launchDir = new Vec3(dir[0], dir[1], dir[2]);
               Vec3 vel = piece.launchDir.scale(Math.max(0.4, piece.speed));
               RETURNED.add(new TomePowersServer.ReturnedFlight(st.level, st.caster, piece.moveId, from, vel, piece.radius, piece.damage, piece.range, now));
            }

            Vec3 relDir = goal.subtract(sealPos).lengthSqr() > 1.0E-6 ? goal.subtract(sealPos).normalize() : new Vec3(seal.nx(), 0.0, seal.nz());
            CloverMoveSounds.cueAt(st.caster, "tome_reversal", "road/tome_rev_release_boom", sealPos);
            CloverMoveSounds.cueAt(st.caster, "tome_reversal", "road/tome_rev_release_whoosh", sealPos);
            CloverMoveSounds.cueAt(st.caster, "tome_reversal", "road/tome_rev_release_voice", sealPos);
            CloverMoveSounds.cueAt(st.caster, "tome_reversal", "road/tome_rev_dust", sealPos);
            sendReversalSync(st, relTick, false, false, (byte)2, sealPos, relDir);
            CloverCastService.finishRelic(st.caster);
         }
      }
   }

   @Nullable
   public static TomePowersServer.CatchContact previewCatchMissile(LivingEntity attacker, ClashContacts.Key piece, Vec3 from, Vec3 to, double radius) {
      if (!REVERSALS.isEmpty() && attacker.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         long now = level.getGameTime();
         TomePowersServer.ReversalState bestState = null;
         TomeReversalRules.Crossing bestCross = null;

         for (TomePowersServer.ReversalState st : REVERSALS.values()) {
            if (!st.released && st.level == level && st.caster.isAlive() && !st.caster.isSpectator()) {
               long age = now - st.startTick;
               if (age >= st.spec.open() && age < st.spec.close() && ClashIndex.hostile(attacker, st.caster)) {
                  TomeReversalRules.Seal seal = st.seal != null
                     ? st.seal
                     : TomeReversalRules.sealOf(st.caster.getX(), st.caster.getY(), st.caster.getZ(), attacker.getX(), attacker.getZ(), st.spec);
                  TomeReversalRules.Crossing cross = TomeReversalRules.crossesFront(seal, from.x, from.y, from.z, to.x, to.y, to.z, radius);
                  if (cross != null) {
                     boolean alreadyUnit = "yuno_wind_blades_shower".equals(piece.move()) && st.hasUnitKey(piece);
                     if ((alreadyUnit || st.held.size() < st.spec.maxHeld()) && (bestCross == null || cross.share() < bestCross.share())) {
                        bestState = st;
                        bestCross = cross;
                     }
                  }
               }
            }
         }

         return bestState != null && bestCross != null
            ? new TomePowersServer.CatchContact(bestState.caster, new Vec3(bestCross.x(), bestCross.y(), bestCross.z()))
            : null;
      } else {
         return null;
      }
   }

   public static boolean commitCatchMissile(
      LivingEntity attacker, LivingEntity holder, ClashContacts.Key piece, Vec3 from, Vec3 to, Vec3 hitAt, double radius, double directDamage, double speed
   ) {
      if (!(speed <= 0.0) && !(directDamage < 0.0) && holder.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         TomePowersServer.ReversalState st = REVERSALS.get(holder.getUUID());
         if (st != null && !st.released && st.level == level && st.caster.isAlive()) {
            long now = level.getGameTime();
            long age = now - st.startTick;
            if (age < st.spec.open() || age >= st.spec.close()) {
               return false;
            } else if ("yuno_wind_blades_shower".equals(piece.move()) && st.hasUnitKey(piece)) {
               return true;
            } else if (st.held.size() >= st.spec.maxHeld()) {
               return false;
            } else {
               TomePowerConfig.ProjectileSpec pspec = TomePowerConfig.get().projectile(piece.move());
               boolean isVolley = pspec != null && "volley".equals(pspec.kind());
               int pieceKind = pspec != null && "unit".equals(pspec.kind()) ? 2 : (isVolley ? 1 : 0);
               int elemIdx = TomeReversalMotion.elementIndex(pspec != null ? pspec.element() : inferElement(piece.move()));
               double spreadDeg = isVolley ? estimateVolleySpread(attacker, st.seal, from, to, pspec.spread()) : 0.0;
               double range = pspec != null ? pspec.range() : 24.0;
               double flightSpeed = pspec != null && pspec.speed() > 0.0 ? pspec.speed() : Math.max(0.6, speed);
               st.held
                  .add(
                     new TomePowersServer.HeldPiece(
                        piece.move(),
                        st.held.size(),
                        hitAt,
                        hitAt,
                        now,
                        directDamage,
                        flightSpeed,
                        Math.max(0.18, radius),
                        range,
                        isVolley,
                        spreadDeg,
                        elemIdx,
                        pieceKind,
                        piece
                     )
                  );
               st.fedCounts.merge(attacker.getUUID(), 1, Integer::sum);
               CloverMoveSounds.cueAt(st.caster, "tome_reversal", "road/tome_rev_catch", hitAt);
               CloverMoveSounds.cueAt(st.caster, "tome_reversal", "road/tome_rev_catch_chime", hitAt);
               if (st.held.size() >= st.spec.maxHeld()) {
                  CloverMoveSounds.cueAt(st.caster, "tome_reversal", "road/tome_rev_full", hitAt);
               }

               sendReversalSync(st, -1, false, false, (byte)0, null, null);
               return true;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   @Nullable
   public static TomePowersServer.CatchContact tryCatchMissile(
      LivingEntity attacker, ClashContacts.Key piece, Vec3 from, Vec3 to, double radius, double directDamage, double speed
   ) {
      TomePowersServer.CatchContact c = previewCatchMissile(attacker, piece, from, to, radius);
      if (c == null) {
         return null;
      } else if (!from.equals(c.at()) && !SpellClip.clear(attacker.level(), from, c.at(), attacker)) {
         return null;
      } else {
         return commitCatchMissile(attacker, c.holder(), piece, from, to, c.at(), radius, directDamage, speed) ? c : null;
      }
   }

   @Nullable
   public static TomePowersServer.SwallowResult trySwallowLane(
      LivingEntity attacker, String moveId, Vec3 from, Vec3 to, double laneRadius, double damage, double cutShare
   ) {
      if (!REVERSALS.isEmpty() && attacker.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         TomePowerConfig cfg = TomePowerConfig.get();
         long now = level.getGameTime();
         TomePowersServer.ReversalState bestState = null;
         TomeReversalRules.Crossing bestCross = null;

         for (TomePowersServer.ReversalState st : REVERSALS.values()) {
            if (!st.released && st.level == level && st.caster.isAlive() && !st.caster.isSpectator()) {
               long age = now - st.startTick;
               if (age >= st.spec.open() && age < st.spec.close() && ClashIndex.hostile(attacker, st.caster) && st.held.size() < st.spec.maxHeld()) {
                  TomeReversalRules.Seal seal = st.seal != null
                     ? st.seal
                     : TomeReversalRules.sealOf(st.caster.getX(), st.caster.getY(), st.caster.getZ(), attacker.getX(), attacker.getZ(), st.spec);
                  TomeReversalRules.Crossing cross = TomeReversalRules.laneSwallowed(
                     seal,
                     st.caster.getX(),
                     st.caster.getY(),
                     st.caster.getZ(),
                     bodyRadiusOf(st.caster, cfg),
                     st.caster.getBbHeight(),
                     from.x,
                     from.y,
                     from.z,
                     to.x,
                     to.y,
                     to.z,
                     laneRadius,
                     cutShare
                  );
                  if (cross != null && (bestCross == null || cross.share() < bestCross.share())) {
                     bestState = st;
                     bestCross = cross;
                  }
               }
            }
         }

         if (bestState != null && bestCross != null) {
            Vec3 hitAt = new Vec3(bestCross.x(), bestCross.y(), bestCross.z());
            Vec3 backDir = from.subtract(to);
            Vec3 cameAt = backDir.lengthSqr() > 1.0E-6 ? hitAt.add(backDir.normalize()) : hitAt;
            TomePowerConfig.ProjectileSpec pspec = cfg.projectile(moveId);
            int elemIdx = TomeReversalMotion.elementIndex(pspec != null ? pspec.element() : inferElement(moveId));
            double speed = pspec != null && pspec.speed() > 0.0 ? pspec.speed() : 1.5;
            double range = pspec != null ? pspec.range() : Math.max(12.0, from.distanceTo(to));
            bestState.held
               .add(
                  new TomePowersServer.HeldPiece(
                     moveId, bestState.held.size(), hitAt, cameAt, now, damage, speed, Math.max(0.25, laneRadius), range, false, 0.0, elemIdx, 3, null
                  )
               );
            bestState.fedCounts.merge(attacker.getUUID(), 1, Integer::sum);
            CloverMoveSounds.cueAt(bestState.caster, "tome_reversal", "road/tome_rev_swallow", hitAt);
            if (bestState.held.size() >= bestState.spec.maxHeld()) {
               CloverMoveSounds.cueAt(bestState.caster, "tome_reversal", "road/tome_rev_full", hitAt);
            }

            sendReversalSync(bestState, -1, false, false, (byte)0, null, null);
            return new TomePowersServer.SwallowResult(bestCross.share(), hitAt);
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static double estimateVolleySpread(LivingEntity attacker, @Nullable TomeReversalRules.Seal seal, Vec3 from, Vec3 to, double maxSpread) {
      if (seal != null && !(maxSpread <= 1.0E-6)) {
         double refX = seal.cx() - attacker.getX();
         double refZ = seal.cz() - attacker.getZ();
         double velX = to.x - from.x;
         double velZ = to.z - from.z;
         double rLen = Math.hypot(refX, refZ);
         double vLen = Math.hypot(velX, velZ);
         if (!(rLen < 1.0E-6) && !(vLen < 1.0E-6)) {
            double cross = (refX * velZ - refZ * velX) / (rLen * vLen);
            double dot = (refX * velX + refZ * velZ) / (rLen * vLen);
            double deg = Math.toDegrees(Math.atan2(cross, dot));
            return Math.max(-maxSpread * 0.5, Math.min(maxSpread * 0.5, deg));
         } else {
            return 0.0;
         }
      } else {
         return 0.0;
      }
   }

   private static boolean stepReturnedFlight(TomePowersServer.ReturnedFlight f) {
      long age = f.level.getGameTime() - f.startTick;
      if (age <= 0L) {
         return true;
      } else if (age <= 180L && aliveInLevel(f.caster, f.level)) {
         double step = Math.min(f.speed, f.left);
         if (step <= 1.0E-6) {
            return false;
         } else {
            Vec3 from = f.pos;
            Vec3 to = from.add(f.dir.scale(step));
            if (!chunksLoaded(f.level, from, to)) {
               return false;
            } else {
               BlockHitResult block = SpellClip.clip(f.level, from, to, f.caster);
               boolean hitBlock = block.getType() != Type.MISS;
               Vec3 end = hitBlock ? block.getLocation() : to;
               TomePowersServer.WallContact wall = hitWallOnLine(f.caster, from, end, f.radius, f.damage);
               if (wall != null) {
                  return false;
               } else {
                  record Hit(LivingEntity victim, Vec3 at, double distSqr) {
                  }

                  List<Hit> hits = new ArrayList<>();

                  for (LivingEntity e : f.level.getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(f.radius))) {
                     if (e.isAlive() && !e.isSpectator() && !isAllyOrProtected(f.caster, e)) {
                        AABB box = e.getBoundingBox().inflate(f.radius);
                        Vec3 hitAt = box.contains(from) ? from : (Vec3)box.clip(from, end).orElse(null);
                        if (hitAt != null && SpellClip.clear(f.level, hitAt, e.getBoundingBox().getCenter(), f.caster)) {
                           hits.add(new Hit(e, hitAt, from.distanceToSqr(hitAt)));
                        }
                     }
                  }

                  hits.sort(Comparator.comparingDouble(Hit::distSqr));

                  for (Hit h : hits) {
                     HitFeelKey.next(f.caster, "tome_reversal", -1, true);
                     if (Combat.strike(f.caster, h.victim(), new Strike((float)f.damage, -1, 0.0, Strike.Kind.MOVE, 0.0, from))) {
                        return false;
                     }

                     if (h.victim().getBoundingBox().inflate(f.radius + 1.0E-6).contains(h.at())) {
                        return false;
                     }
                  }

                  if (hitBlock) {
                     return false;
                  } else {
                     f.pos = to;
                     f.left -= step;
                     return f.left > 1.0E-6;
                  }
               }
            }
         }
      } else {
         return false;
      }
   }

   public static void tick(MinecraftServer server) {
      if (!CONFINEMENTS.isEmpty() || !BINDINGS.isEmpty() || !REVERSALS.isEmpty() || !RETURNED.isEmpty()) {
         if (!RelicSwitch.on(server)) {
            clear();
         } else {
            if (!CONFINEMENTS.isEmpty()) {
               Iterator<TomePowersServer.ConfinementState> it = CONFINEMENTS.values().iterator();

               while (it.hasNext()) {
                  TomePowersServer.ConfinementState st = it.next();
                  stepConfinement(st, st.level.getGameTime());
                  if (st.ended) {
                     it.remove();
                  }
               }
            }

            if (!BINDINGS.isEmpty()) {
               Iterator<TomePowersServer.BindingState> it = BINDINGS.values().iterator();

               while (it.hasNext()) {
                  TomePowersServer.BindingState st = it.next();
                  if (!stepBinding(st, st.level.getGameTime())) {
                     it.remove();
                  }
               }
            }

            if (!REVERSALS.isEmpty()) {
               Iterator<TomePowersServer.ReversalState> it = REVERSALS.values().iterator();

               while (it.hasNext()) {
                  TomePowersServer.ReversalState st = it.next();
                  if (!stepReversal(st, st.level.getGameTime())) {
                     it.remove();
                  }
               }
            }

            if (!RETURNED.isEmpty()) {
               RETURNED.removeIf(f -> !stepReturnedFlight(f));
            }
         }
      }
   }

   public static void forget(LivingEntity entity) {
      forgetIds(List.of(entity.getUUID()));
   }

   public static void forgetIds(Collection<UUID> ids) {
      if (!ids.isEmpty()) {
         Set<UUID> drop = (Set<UUID>)(ids instanceof Set<UUID> s ? s : new HashSet<>(ids));

         for (UUID id : drop) {
            TomePowersServer.ConfinementState c = CONFINEMENTS.remove(id);
            if (c != null) {
               if (!c.risen) {
                  Tells.drop(c.caster);
               }

               sendConfinementSync(c, true, (byte)5);
            }

            TomePowersServer.BindingState b = BINDINGS.remove(id);
            if (b != null) {
               if (!b.anchored) {
                  Tells.drop(b.caster);
               }

               letGoBinding(b, b.level.getGameTime());
               sendBindingSync(b, true);
            }

            TomePowersServer.ReversalState r = REVERSALS.remove(id);
            if (r != null) {
               Tells.drop(r.caster);
               sendReversalSync(r, -1, false, true, (byte)4, null, null);
            }
         }

         for (TomePowersServer.BindingState bx : BINDINGS.values()) {
            long now = bx.level.getGameTime();

            for (TomePowersServer.ActiveChain ch : bx.chains) {
               if (drop.contains(ch.locked.targetId()) && (ch.phase == TomePowersServer.ChainPhase.DRAG || ch.phase == TomePowersServer.ChainPhase.ROOT)) {
                  releaseVictim(bx, ch, resolveLiving(bx.level, ch.locked.targetId()), now);
               }
            }
         }

         BOUND_VICTIMS.keySet().removeAll(drop);
         BOUND_VICTIMS.values().removeAll(drop);
         RETURNED.removeIf(f -> drop.contains(f.caster.getUUID()));
      }
   }

   public static void clear() {
      CONFINEMENTS.clear();
      BINDINGS.clear();
      REVERSALS.clear();
      RETURNED.clear();
      BOUND_VICTIMS.clear();
      LAST_PULSE_TICK.clear();
      LAST_RELEASE_TICK.clear();
      LAST_RELEASE_COUNT.clear();
   }

   private static TomeConfinementRules.WorldProbe worldProbe(final ServerLevel level, final double maxDrop) {
      return new TomeConfinementRules.WorldProbe() {
         @Override
         public boolean solidColumn(double x, double z, double r, double y0, double y1) {
            if (!level.hasChunkAt(BlockPos.containing(x, y0, z))) {
               return true;
            } else {
               AABB box = new AABB(x - r, y0 + 0.06, z - r, x + r, Math.max(y0 + 0.2, y1 - 0.05), z + r);
               return !level.noCollision(null, box);
            }
         }

         @Override
         public double floorAt(double x, double z, double refY) {
            double y = ScrollServer.ground(level, x, z, refY + 0.55, maxDrop + 3.0);
            if (y == Double.POSITIVE_INFINITY) {
               y = ScrollServer.ground(level, x, z, refY + maxDrop + 0.55, maxDrop + 3.0);
            }

            if (Double.isFinite(y)) {
               return y;
            } else {
               return y == Double.POSITIVE_INFINITY ? Double.POSITIVE_INFINITY : Double.NEGATIVE_INFINITY;
            }
         }
      };
   }

   private static TomeBindingRules.DragWorld dragWorld(final ServerLevel level, double maxDrop) {
      final TomeConfinementRules.WorldProbe base = worldProbe(level, maxDrop);
      return new TomeBindingRules.DragWorld() {
         @Override
         public boolean solidColumn(double x, double z, double r, double y0, double y1) {
            return base.solidColumn(x, z, r, y0, y1);
         }

         @Override
         public double floorAt(double x, double z, double refY) {
            return base.floorAt(x, z, refY);
         }

         @Override
         public boolean inWater(double x, double z, double y) {
            BlockPos pos = BlockPos.containing(x, y + 0.1, z);
            return !level.hasChunkAt(pos) || !level.getFluidState(pos).isEmpty();
         }

         @Override
         public boolean blockedByWall(double fromX, double fromZ, double toX, double toZ, double y0, double y1) {
            return TomePowersServer.wallBlocksBodyDrag(level, fromX, fromZ, toX, toZ, y0, y1);
         }
      };
   }

   private static double blockShareOnLine(ServerLevel level, Vec3 from, Vec3 to, LivingEntity caster) {
      if (!chunksLoaded(level, from, to)) {
         return 0.0;
      } else {
         BlockHitResult hit = SpellClip.clip(level, from, to, caster);
         if (hit.getType() == Type.MISS) {
            return 2.0;
         } else {
            double len = from.distanceTo(to);
            return len < 1.0E-6 ? 0.0 : hit.getLocation().distanceTo(from) / len;
         }
      }
   }

   private static boolean chunksLoaded(ServerLevel level, Vec3 from, Vec3 to) {
      BlockPos a = BlockPos.containing(from);
      BlockPos b = BlockPos.containing(to);

      for (int x = Math.min(a.getX(), b.getX()) >> 4; x <= Math.max(a.getX(), b.getX()) >> 4; x++) {
         for (int z = Math.min(a.getZ(), b.getZ()) >> 4; z <= Math.max(a.getZ(), b.getZ()) >> 4; z++) {
            if (!level.getChunkSource().hasChunk(x, z)) {
               return false;
            }
         }
      }

      return true;
   }

   private static double bodyRadiusOf(LivingEntity e, TomePowerConfig cfg) {
      return Math.max(cfg.bodyRadius(), e.getBbWidth() * 0.5);
   }

   private static boolean aliveInLevel(LivingEntity e, ServerLevel level) {
      return !e.isRemoved() && e.isAlive() && e.level() == level;
   }

   @Nullable
   private static LivingEntity resolveLiving(ServerLevel level, UUID id) {
      return level.getEntity(id) instanceof LivingEntity living ? living : null;
   }

   private static void teleportKeepLook(LivingEntity e, double x, double y, double z) {
      moveSmoothKeepLook(e, x, y, z, Vec3.ZERO);
   }

   private static void moveSmoothKeepLook(LivingEntity e, double x, double y, double z, Vec3 velocity) {
      if (e instanceof ServerPlayer p) {
         p.connection.teleport(new PositionMoveRotation(new Vec3(x, y, z), velocity, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT));
      } else {
         e.setDeltaMovement(velocity);
         e.setPos(x, y, z);
      }
   }

   private static List<TomeConfinementRules.AimCandidate> collectConfinementFoes(ServerLevel level, LivingEntity caster, double r) {
      List<LivingEntity> near = ScrollServer.near(caster, caster.position(), r, 6.0, 8.0);
      List<TomeConfinementRules.AimCandidate> players = new ArrayList<>();
      List<TomeConfinementRules.AimCandidate> others = new ArrayList<>();

      for (LivingEntity e : near) {
         if (!isAllyOrProtected(caster, e)) {
            TomeConfinementRules.AimCandidate cand = new TomeConfinementRules.AimCandidate(e.getUUID(), e.getX(), e.getY(), e.getZ(), 0.0);
            if (e instanceof ServerPlayer) {
               players.add(cand);
            } else {
               others.add(cand);
            }
         }
      }

      return players.isEmpty() ? others : players;
   }

   private static List<TomeReversalRules.AimCandidate> collectReversalFoes(ServerLevel level, LivingEntity caster, double r) {
      List<LivingEntity> near = ScrollServer.near(caster, caster.position(), r, 6.0, 8.0);
      List<TomeReversalRules.AimCandidate> players = new ArrayList<>();
      List<TomeReversalRules.AimCandidate> others = new ArrayList<>();

      for (LivingEntity e : near) {
         if (!isAllyOrProtected(caster, e)) {
            TomeReversalRules.AimCandidate cand = new TomeReversalRules.AimCandidate(e.getUUID(), e.getX(), e.getY(), e.getZ(), 0.0);
            if (e instanceof ServerPlayer) {
               players.add(cand);
            } else {
               others.add(cand);
            }
         }
      }

      return players.isEmpty() ? others : players;
   }

   private static void sendConfinementSync(TomePowersServer.ConfinementState st, boolean gone, byte eventKind) {
      if (!st.caster.isRemoved()) {
         int holdEndAge = st.risen ? (int)Math.max((long)st.spec.riseEnd(), st.holdEnd - st.startTick) : st.spec.riseEnd() + st.spec.hold();
         List<TomeConfinementPayload.Seg> segs = new ArrayList<>(st.segments.size());

         for (TomeConfinementRules.Segment s : st.segments) {
            int hitAge = s.hitTick != Long.MIN_VALUE ? (int)Math.max(0L, s.hitTick - st.startTick) : -1;
            int brokenAge = s.brokenTick != Long.MIN_VALUE ? (int)Math.max(0L, s.brokenTick - st.startTick) : -1;
            segs.add(
               new TomeConfinementPayload.Seg(
                  s.index,
                  s.state == TomeConfinementRules.SegmentState.GAP,
                  (float)s.ax,
                  (float)s.ay,
                  (float)s.az,
                  (float)s.bx,
                  (float)s.by,
                  (float)s.bz,
                  (float)s.health,
                  hitAge,
                  (float)s.hitLost,
                  brokenAge
               )
            );
         }

         TomeConfinementPayload payload = new TomeConfinementPayload(
            st.caster.getId(),
            st.startTick,
            st.spec.rise(),
            st.spec.riseEnd(),
            holdEndAge,
            st.spec.fade(),
            (float)st.lockedCenter.x,
            (float)st.lockedCenter.y,
            (float)st.lockedCenter.z,
            (float)st.spec.segmentHealth(),
            gone,
            eventKind,
            segs
         );
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(st.caster, payload, new CustomPacketPayload[0]);
      }
   }

   private static void sendBindingSync(TomePowersServer.BindingState st, boolean gone) {
      if (!st.caster.isRemoved()) {
         int leaveTick = Math.max(0, st.spec.anchor() - 4);
         List<TomeBindingPayload.Chain> chains = new ArrayList<>(st.chains.size());

         for (TomePowersServer.ActiveChain ch : st.chains) {
            byte phase = switch (ch.phase) {
               case LOCKED, FLYING -> 0;
               case DRAG -> 1;
               case ROOT -> 2;
               case MISSED, CAUGHT_RESISTED -> 3;
               case DONE -> 4;
            };
            int launchAge = ch.launchTick > 0L ? (int)Math.max(0L, ch.launchTick - st.startTick) : st.spec.anchor();
            int arriveAge = ch.arriveTick > 0L ? (int)Math.max(launchAge + 1L, ch.arriveTick - st.startTick) : st.spec.anchor() + st.spec.chainMinFlight();
            int dragStartAge = ch.dragStartTick > 0L ? (int)Math.max(0L, ch.dragStartTick - st.startTick) : -1;
            int dragEndAge = ch.dragEndTick > 0L ? (int)Math.max(0L, ch.dragEndTick - st.startTick) : -1;
            int rootUntilAge = ch.rootUntil > 0L ? (int)Math.max(0L, ch.rootUntil - st.startTick) : -1;
            int endedAtAge = ch.endedAtTick >= 0L ? (int)Math.max(0L, ch.endedAtTick - st.startTick) : -1;
            double dragToY = ch.phase != TomePowersServer.ChainPhase.ROOT && ch.phase != TomePowersServer.ChainPhase.DONE ? ch.dragStart.y : ch.rootAnchor.y;
            chains.add(
               new TomeBindingPayload.Chain(
                  ch.locked.index(),
                  ch.targetEntityId,
                  phase,
                  ch.blocked,
                  launchAge,
                  arriveAge,
                  dragStartAge,
                  dragEndAge,
                  rootUntilAge,
                  endedAtAge,
                  (float)ch.to.x,
                  (float)(ch.to.y - st.spec.chainHeight()),
                  (float)ch.to.z,
                  (float)ch.dragStart.x,
                  (float)ch.dragStart.y,
                  (float)ch.dragStart.z,
                  (float)ch.dragGoalX,
                  (float)dragToY,
                  (float)ch.dragGoalZ
               )
            );
         }

         TomeBindingPayload payload = new TomeBindingPayload(
            st.caster.getId(),
            st.startTick,
            leaveTick,
            st.spec.anchor(),
            st.finishedAt,
            (float)st.anchorPos.x,
            (float)st.anchorPos.y,
            (float)st.anchorPos.z,
            gone,
            chains
         );
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(st.caster, payload, new CustomPacketPayload[0]);
      }
   }

   private static void sendReversalSync(
      TomePowersServer.ReversalState st, int releasedAt, boolean emptyPulse, boolean gone, byte eventKind, @Nullable Vec3 relPos, @Nullable Vec3 relDir
   ) {
      if (!st.caster.isRemoved()) {
         TomeReversalRules.Seal seal = st.seal;
         float rx = relPos != null ? (float)relPos.x : (seal != null ? (float)seal.cx() : (float)st.caster.getX());
         float ry = relPos != null ? (float)relPos.y : (seal != null ? (float)seal.cy() : (float)(st.caster.getY() + st.spec.height()));
         float rz = relPos != null ? (float)relPos.z : (seal != null ? (float)seal.cz() : (float)st.caster.getZ());
         float dx = relDir != null ? (float)relDir.x : (seal != null ? (float)seal.nx() : 0.0F);
         float dy = relDir != null ? (float)relDir.y : 0.0F;
         float dz = relDir != null ? (float)relDir.z : (seal != null ? (float)seal.nz() : -1.0F);
         List<TomeReversalPayload.Piece> pieces = new ArrayList<>(st.held.size());

         for (TomePowersServer.HeldPiece hp : st.held) {
            int caughtAge = (int)Math.max((long)st.spec.open(), hp.catchTick - st.startTick);
            Vec3 lf = hp.launchFrom != null ? hp.launchFrom : hp.caughtAt;
            Vec3 ld = hp.launchDir != null ? hp.launchDir : new Vec3(dx, dy, dz);
            pieces.add(
               new TomeReversalPayload.Piece(
                  hp.slot,
                  caughtAge,
                  (byte)hp.elemIdx,
                  (byte)hp.pieceKind,
                  (float)hp.caughtAt.x,
                  (float)hp.caughtAt.y,
                  (float)hp.caughtAt.z,
                  (float)hp.cameAt.x,
                  (float)hp.cameAt.y,
                  (float)hp.cameAt.z,
                  (float)lf.x,
                  (float)lf.y,
                  (float)lf.z,
                  (float)ld.x,
                  (float)ld.y,
                  (float)ld.z,
                  (float)hp.speed
               )
            );
         }

         TomeReversalPayload payload = new TomeReversalPayload(
            st.caster.getId(),
            st.startTick,
            st.spec.form(),
            st.spec.open(),
            st.spec.close(),
            (float)st.spec.width(),
            (float)st.spec.distance(),
            (float)st.spec.height(),
            releasedAt,
            emptyPulse,
            gone,
            eventKind,
            rx,
            ry,
            rz,
            dx,
            dy,
            dz,
            pieces
         );
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(st.caster, payload, new CustomPacketPayload[0]);
      }
   }

   private static String inferElement(String moveId) {
      if (moveId.contains("magna") || moveId.contains("ember") || moveId.contains("blaze") || moveId.contains("flame") || moveId.contains("cinder")) {
         return "fire";
      } else if (moveId.contains("noelle") || moveId.contains("water")) {
         return "water";
      } else if (moveId.contains("mars") || moveId.contains("stone") || moveId.contains("earth") || moveId.contains("rock")) {
         return "mineral";
      } else if (moveId.contains("yuno") || moveId.contains("wind") || moveId.contains("gale") || moveId.contains("mimosa")) {
         return "wind";
      } else if (moveId.contains("luck") || moveId.contains("spark") || moveId.contains("thunder") || moveId.contains("lightning")) {
         return "lightning";
      } else if (moveId.contains("sekke") || moveId.contains("bronze") || moveId.contains("steel")) {
         return "bronze";
      } else if (moveId.contains("knight") || moveId.contains("light") || moveId.contains("judgment")) {
         return "light";
      } else if (moveId.contains("heath") || moveId.contains("ice") || moveId.contains("frost")) {
         return "ice";
      } else {
         return !moveId.contains("warden") && !moveId.contains("lotus") && !moveId.contains("witch") && !moveId.contains("dark") ? "mana" : "dark";
      }
   }

   private static final class ActiveChain {
      final TomeBindingRules.LockedChain locked;
      int targetEntityId;
      final Vec3 from;
      Vec3 to;
      TomePowersServer.ChainPhase phase = TomePowersServer.ChainPhase.LOCKED;
      boolean blocked;
      long launchTick;
      long arriveTick;
      Vec3 dragStart = Vec3.ZERO;
      double dragGoalX;
      double dragGoalZ;
      long dragStartTick;
      long dragEndTick;
      Vec3 rootAnchor = Vec3.ZERO;
      long rootUntil;
      long endedAtTick = -1L;
      @Nullable
      TomeBindingRules.DragStopReason lastStopReason;

      ActiveChain(TomeBindingRules.LockedChain locked, int targetEntityId, double chainHeight) {
         this.locked = locked;
         this.targetEntityId = targetEntityId;
         this.from = new Vec3(locked.anchorX(), locked.anchorY() + chainHeight, locked.anchorZ());
         this.to = new Vec3(locked.lockedX(), locked.lockedY() + chainHeight, locked.lockedZ());
      }
   }

   public record ArenaSnapshot(Vec3 centre, double radius, int standingSegments, long holdEnd) {
   }

   private static final class BindingState {
      final ServerLevel level;
      final LivingEntity caster;
      final RelicCast cast;
      final TomePowerConfig.BindingSpec spec;
      final boolean warden;
      final long startTick;
      Vec3 takenAnchor;
      Vec3 anchorPos;
      boolean locked;
      boolean anchored;
      boolean castFinished;
      int finishedAt = -1;
      final List<TomePowersServer.ActiveChain> chains = new ArrayList<>();

      BindingState(ServerLevel level, LivingEntity caster, RelicCast cast, TomePowerConfig.BindingSpec spec, boolean warden) {
         this.level = level;
         this.caster = caster;
         this.cast = cast;
         this.spec = spec;
         this.warden = warden;
         this.startTick = cast.start();
         this.takenAnchor = caster.position();
         this.anchorPos = caster.position();
      }
   }

   public record CatchContact(LivingEntity holder, Vec3 at) {
   }

   private static enum ChainPhase {
      LOCKED,
      FLYING,
      DRAG,
      ROOT,
      MISSED,
      CAUGHT_RESISTED,
      DONE;
   }

   private static final class ConfinementState {
      final ServerLevel level;
      final LivingEntity caster;
      final RelicCast cast;
      final TomePowerConfig.ConfinementSpec spec;
      final boolean warden;
      final long startTick;
      Vec3 takenCenter;
      Vec3 lockedCenter;
      boolean locked;
      boolean risen;
      boolean castFinished;
      boolean fading;
      boolean ended;
      long riseEndTick;
      long holdEnd;
      long fadeEndTick;
      List<TomeConfinementRules.Segment> segments = List.of();
      final Map<UUID, Vec3> lastPos = new HashMap<>();

      ConfinementState(ServerLevel level, LivingEntity caster, RelicCast cast, TomePowerConfig.ConfinementSpec spec, boolean warden) {
         this.level = level;
         this.caster = caster;
         this.cast = cast;
         this.spec = spec;
         this.warden = warden;
         this.startTick = cast.start();
         this.takenCenter = caster.position();
         this.lockedCenter = caster.position();
      }
   }

   private static final class HeldPiece {
      final String moveId;
      final int slot;
      final Vec3 caughtAt;
      final Vec3 cameAt;
      final long catchTick;
      final double damage;
      final double speed;
      final double radius;
      final double range;
      final boolean isVolley;
      final double spreadDeg;
      final int elemIdx;
      final int pieceKind;
      @Nullable
      final ClashContacts.Key unitKey;
      @Nullable
      Vec3 launchFrom;
      @Nullable
      Vec3 launchDir;

      HeldPiece(
         String moveId,
         int slot,
         Vec3 caughtAt,
         Vec3 cameAt,
         long catchTick,
         double damage,
         double speed,
         double radius,
         double range,
         boolean isVolley,
         double spreadDeg,
         int elemIdx,
         int pieceKind,
         @Nullable ClashContacts.Key unitKey
      ) {
         this.moveId = moveId;
         this.slot = slot;
         this.caughtAt = caughtAt;
         this.cameAt = cameAt;
         this.catchTick = catchTick;
         this.damage = damage;
         this.speed = speed;
         this.radius = radius;
         this.range = range;
         this.isVolley = isVolley;
         this.spreadDeg = spreadDeg;
         this.elemIdx = elemIdx;
         this.pieceKind = pieceKind;
         this.unitKey = unitKey;
      }
   }

   private static final class ReturnedFlight {
      final ServerLevel level;
      final LivingEntity caster;
      final String moveId;
      final Vec3 dir;
      final double speed;
      final double radius;
      final double damage;
      final long startTick;
      Vec3 pos;
      double left;

      ReturnedFlight(
         ServerLevel level, LivingEntity caster, String moveId, Vec3 startPos, Vec3 velocity, double radius, double damage, double range, long startTick
      ) {
         this.level = level;
         this.caster = caster;
         this.moveId = moveId;
         this.pos = startPos;
         double v = velocity.length();
         this.speed = Math.max(0.4, v);
         this.dir = v > 1.0E-6 ? velocity.scale(1.0 / v) : new Vec3(0.0, 0.0, -1.0);
         this.radius = radius;
         this.damage = damage;
         this.left = range;
         this.startTick = startTick;
      }
   }

   private static final class ReversalState {
      final ServerLevel level;
      final LivingEntity caster;
      final RelicCast cast;
      final TomePowerConfig.ReversalSpec spec;
      final boolean warden;
      final long startTick;
      @Nullable
      TomeReversalRules.Seal seal;
      boolean openWarnLocked;
      boolean opened;
      boolean pressRequested;
      boolean released;
      long releaseAt = -1L;
      @Nullable
      Vec3 releaseAim;
      @Nullable
      TomeReversalRules.Seal releaseSeal;
      final List<TomePowersServer.HeldPiece> held = new ArrayList<>();
      final Map<UUID, Integer> fedCounts = new HashMap<>();

      ReversalState(ServerLevel level, LivingEntity caster, RelicCast cast, TomePowerConfig.ReversalSpec spec, boolean warden) {
         this.level = level;
         this.caster = caster;
         this.cast = cast;
         this.spec = spec;
         this.warden = warden;
         this.startTick = cast.start();
      }

      boolean hasUnitKey(ClashContacts.Key key) {
         for (TomePowersServer.HeldPiece hp : this.held) {
            if (hp.unitKey != null && hp.unitKey.entity() == key.entity() && hp.unitKey.start() == key.start() && hp.unitKey.move().equals(key.move())) {
               return true;
            }
         }

         return false;
      }
   }

   public record SwallowResult(double share, Vec3 at) {
   }

   public record WallContact(Vec3 at, boolean broke, double share) {
   }
}
