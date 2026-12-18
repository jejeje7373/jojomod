package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.aim.SpellClip;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverTargetLift;
import com.blockclover.magic.YunoSkillRules;
import com.blockclover.network.CastAimPayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillCue;
import com.blockclover.stats.CloverStats;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.function.Predicate;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class CloverYunoCombat {
   private static final int MAX_ACTIVE = 256;
   private static final Identifier SKILL_SPEED = BlockClover.id("yuno_skill_speed");
   private static final Identifier ALLY_TAILWIND = BlockClover.id("yuno_ally_tailwind");
   private static final Map<UUID, CloverYunoCombat.FighterState> STATES = new HashMap<>();
   private static final Map<UUID, CloverYunoCombat.AllyTailwind> ALLY_BUFFS = new HashMap<>();
   private static final List<CloverYunoCombat.TornadoFlight> TORNADOES = new ArrayList<>();
   private static final List<CloverYunoCombat.HawkFlight> HAWKS = new ArrayList<>();
   private static boolean registered;

   private CloverYunoCombat() {
   }

   public static void ensureRegistered() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(CloverYunoCombat::onServerTick);
         NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, CloverYunoCombat::onIncomingDamage);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CloverYunoCombat::onDeath);
         NeoForge.EVENT_BUS.addListener(CloverYunoCombat::onLeaveLevel);
         NeoForge.EVENT_BUS.addListener(CloverYunoCombat::onChangedDimension);
         NeoForge.EVENT_BUS.addListener(CloverYunoCombat::onLogout);
         NeoForge.EVENT_BUS.addListener(CloverYunoCombat::onServerStopped);
      }
   }

   static YunoSkillRules.Resolved resolvedForCast(LivingEntity caster, long startTick) {
      return caster instanceof ServerPlayer player
         ? YunoSkillRules.Resolved.of(CloverSkills.ofCast(player, CloverSkills.castId(startTick)))
         : YunoSkillRules.Resolved.EMPTY;
   }

   static void onCastStart(LivingEntity caster, String moveId, long startTick, YunoSkillRules.Resolved resolved) {
      ensureRegistered();
      if (!caster.level().isClientSide() && CloverSkills.enabled()) {
         CloverYunoCombat.FighterState s = state(caster);
         s.activeMove = moveId;
         s.activeCastStart = startTick;
         s.activeResolved = resolved;
         if (caster instanceof ServerPlayer player) {
            s.lastBook = CloverSkills.equippedBookId(player);
         }
      }
   }

   static void onCastClose(LivingEntity caster, long startTick) {
      if (CloverSkills.enabled()) {
         CloverYunoCombat.FighterState s = STATES.get(caster.getUUID());
         if (s != null && s.activeCastStart == startTick) {
            if ("yuno_towering_tornado".equals(s.activeMove)) {
               s.yielding.eligibleUntil = Long.MIN_VALUE;
            }

            s.activeMove = null;
            s.activeCastStart = Long.MIN_VALUE;
            s.activeResolved = YunoSkillRules.Resolved.EMPTY;
         }
      }
   }

   static long lastTornadoHitTick(LivingEntity caster, UUID victimId) {
      CloverYunoCombat.FighterState s = STATES.get(caster.getUUID());
      if (s == null) {
         return Long.MIN_VALUE;
      } else {
         Long at = s.tornadoHitAt.get(victimId);
         return at == null ? Long.MIN_VALUE : at;
      }
   }

   static boolean suspended(LivingEntity caster) {
      return caster instanceof ServerPlayer p && !"yuno".equals(CloverSkills.equippedBookId(p));
   }

   public static boolean hunted(LivingEntity caster, LivingEntity victim) {
      CloverYunoCombat.FighterState s = STATES.get(caster.getUUID());
      CloverYunoCombat.HuntedMark mark = s == null ? null : s.hunted.get(victim.getUUID());
      return mark != null && caster.level().getGameTime() < mark.until();
   }

   private static void markHunted(LivingEntity caster, LivingEntity victim, long now, long until) {
      CloverYunoCombat.FighterState s = state(caster);
      CloverYunoCombat.HuntedMark previous = s.hunted.put(victim.getUUID(), new CloverYunoCombat.HuntedMark(victim, until));
      if (caster instanceof ServerPlayer player) {
         if (previous != null) {
            CloverSkills.endCue(player, "hunted_prey", victim);
         }

         Map<String, String> data = new LinkedHashMap<>();
         data.put("move", "yuno_swift_white_hawk");
         data.put("formed", Long.toString(now));
         data.put("until", Long.toString(until));
         data.put("width", fmt(victim.getBbWidth()));
         data.put("height", fmt(victim.getBbHeight()));
         CloverSkills.cue(player, "hunted_prey", victim, new SkillCue((int)Math.max(1L, until - now), victim.position(), 0.0F, false, data));
      }
   }

   private static void dropHunted(CloverYunoCombat.FighterState s, long now, boolean all) {
      s.hunted.values().removeIf(mark -> {
         LivingEntity v = mark.victim();
         if (!all && now < mark.until() && v.isAlive() && !v.isRemoved()) {
            return false;
         } else {
            if (s.entity instanceof ServerPlayer owner && now < mark.until()) {
               CloverSkills.endCue(owner, "hunted_prey", v);
            }

            return true;
         }
      });
   }

   @Nullable
   static LivingEntity nearestAllyWithin(LivingEntity caster, Vec3 pos, double radius) {
      if (!(radius <= 0.0) && caster.level() instanceof ServerLevel level) {
         double var12 = radius + 1.0E-6;
         LivingEntity best = null;

         for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos, pos).inflate(radius + 1.0))) {
            if (candidate != caster && candidate.isAlive() && !candidate.isSpectator() && isAlly(caster, candidate)) {
               double dist = candidate.position().distanceTo(pos);
               if (dist <= var12 && (dist < var12 || best != null && candidate.getUUID().toString().compareTo(best.getUUID().toString()) < 0)) {
                  var12 = dist;
                  best = candidate;
               }
            }
         }

         return best;
      } else {
         return null;
      }
   }

   static float strikeDamage(LivingEntity caster, String move, double base, double total, double moveScale) {
      double flat = total - base;
      return flat == 0.0 ? (float)(base * moveScale) : YunoSkillRules.damageBeforeFocus(base, total, moveScale, RoadTrinkets.spellHit(caster, move, 1.0F));
   }

   static boolean isAlly(LivingEntity caster, LivingEntity candidate) {
      return candidate == caster
         ? false
         : CloverLotusCombat.ally(caster, candidate) || caster instanceof Player && candidate instanceof Player && !Combat.canHarm(caster, candidate);
   }

   public static void launch(String moveId, LivingEntity caster, CastStartPayload locked, long startTick) {
      ensureRegistered();
      if (caster.level() instanceof ServerLevel level) {
         List<CombatTable.ShapeRow> rows = CombatTable.get().moves().get(moveId);
         CloverMoveDef def = rows == null ? null : MoveHits.def(moveId);
         if (def != null) {
            YunoSkillRules.Resolved resolved = resolvedForCast(caster, startTick);
            int nowAge = (int)(level.getGameTime() - startTick);
            MoveEnv env = MoveEnv.of(moveId, locked);
            if ("yuno_towering_tornado".equals(moveId)) {
               if (TORNADOES.size() >= 256 || rows.isEmpty()) {
                  return;
               }

               CombatTable.ShapeRow row = rows.getFirst();
               double from = CombatRules.time(row.from(), def.beats());
               double to = CombatRules.time(row.to(), def.beats());
               if (from > to) {
                  return;
               }

               Vec3 foot = env.at(row.at()).add(0.0, row.base(), 0.0);
               CloverYunoCombat.TornadoFlight flight = new CloverYunoCombat.TornadoFlight(
                  def, caster, level, env, startTick, nowAge - 1, row, from, to, resolved, foot
               );
               TORNADOES.add(flight);
               onTornadoErupted(caster, startTick, resolved);
            } else if ("yuno_swift_white_hawk".equals(moveId)) {
               if (HAWKS.size() >= 256) {
                  return;
               }

               UUID aimed = findAimedHostile(caster, level, locked.aim());
               CloverYunoCombat.HawkFlight flight = new CloverYunoCombat.HawkFlight(def, caster, level, env, startTick, nowAge - 1, resolved, aimed);

               for (CombatTable.ShapeRow row : rows) {
                  double from = CombatRules.time(row.from(), def.beats());
                  double to = CombatRules.time(row.to(), def.beats());
                  if (from <= to) {
                     flight.shapes
                        .add(
                           new CloverYunoCombat.HawkShape(
                              row, from, to, new CloverMoveMotion.Context(0.0, to, def, new CloverMoveDef.Params(row.params()), env)
                           )
                        );
                  }
               }

               HAWKS.add(flight);
            }
         }
      }
   }

   private static void onTornadoErupted(LivingEntity caster, long startTick, YunoSkillRules.Resolved resolved) {
      if (resolved.tailwindStep() || resolved.backToTheWind()) {
         CloverYunoCombat.FighterState s = state(caster);
         long now = caster.level().getGameTime();
         if (resolved.tailwindStep() && resolved.tailwindDurationTicks() > 0) {
            s.tailUntil = now + resolved.tailwindDurationTicks();
            s.tailSpeedPct = resolved.tailwindSpeedPct();
         }

         if (resolved.backToTheWind() && resolved.backWindowTicks() > 0) {
            CloverMoveDef def = MoveHits.def("yuno_towering_tornado");
            double end = def == null ? Double.NaN : def.beat("end");
            if (Double.isNaN(end)) {
               return;
            }

            s.yielding.erupt(startTick + (long)Math.ceil(end), resolved.backWindowTicks(), resolved.backReducePct());
         }
      }
   }

   @Nullable
   private static UUID findAimedHostile(LivingEntity caster, ServerLevel level, Vec3 aim) {
      double bestDistSq = 9.0;
      UUID best = null;

      for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(aim, aim).inflate(3.0))) {
         if (e.isAlive() && !isAlly(caster, e) && Combat.canHarm(caster, e)) {
            double distSq = e.getBoundingBox().getCenter().distanceToSqr(aim);
            if (distSq < bestDistSq) {
               bestDistSq = distSq;
               best = e.getUUID();
            }
         }
      }

      return best;
   }

   private static void onServerTick(Post event) {
      MinecraftServer server = event.getServer();
      tickTornadoes();
      tickHawks();
      tickFighters(server);
      tickAllyTailwinds(server);
   }

   private static void tickTornadoes() {
      if (!TORNADOES.isEmpty()) {
         for (CloverYunoCombat.TornadoFlight f : List.copyOf(TORNADOES)) {
            int now = (int)(f.level.getGameTime() - f.start);
            boolean gone = f.caster.level() != f.level || f.caster.isRemoved() && !f.caster.isDeadOrDying();
            if (!gone) {
               CloverStats.recordFlight(f.caster);
            }

            for (; !gone && f.tick < now; updateCompanions(f)) {
               f.tick++;
               f.state.suspended = suspended(f.caster);
               carryTornado(f);
               if (f.landingTarget != null) {
                  checkTornadoLanding(f);
               }

               if (!f.captured.isEmpty()) {
                  landFallingGale(f);
               }

               if (!f.ended && f.tick >= f.from) {
                  stepTornadoColumn(f, Math.min(f.to, (double)f.tick), f.tick);
                  if (f.tick >= f.to) {
                     f.ended = true;
                  }
               }
            }

            boolean companionDone = !f.resolved.watchMyBack()
               || f.state.landedAt.values().stream().allMatch(at -> f.tick >= at + f.resolved.watchAfterLandTicks());
            if (gone || f.landingTarget == null && f.lifted.isEmpty() && f.captured.isEmpty() && f.ended && f.tick >= f.goneAt && companionDone) {
               endCompanions(f);
               TORNADOES.remove(f);
               if (!gone) {
                  MoveHits.reportFlightEnd(f.caster, f.def.id(), f.start, !f.lastHitTick.isEmpty());
               }
            }
         }
      }
   }

   private static void stepTornadoColumn(CloverYunoCombat.TornadoFlight f, double at, int tick) {
      CombatTable.ShapeRow row = f.row;
      Vec3 c = f.foot;
      if (CloverNoelleCombat.intercept(f.caster, f.caster.getEyePosition(), c.add(0.0, 0.6, 0.0), "spell") != null) {
         f.ended = true;
      } else {
         double radius = row.radius() * f.radiusScale;
         double slope = row.slope() * f.radiusScale;
         double flare = row.flare() * f.radiusScale;
         double wide = radius + slope + flare;
         double height = row.rise() <= 0 ? row.height() : row.height() * Math.min(1.0, (at - f.from + 1.0) / row.rise());
         AABB reach = new AABB(c.x - wide, c.y - 0.5, c.z - wide, c.x + wide, c.y + height, c.z + wide);
         Vec3 heart = c.add(0.0, Math.min(1.2, height * 0.5), 0.0);
         ClashContacts.Key areaKey = new ClashContacts.Key(f.caster.getId(), f.def.id(), f.start, 0);
         if (SpellCancel.field(f.caster, areaKey, f.caster.getEyePosition(), heart, Math.min(radius + slope, 1.6), true, true) != null) {
            f.ended = true;
         } else {
            Predicate<AABB> touches = box -> HitShapes.column(c, radius, slope, flare, height, row.height(), box);
            if (f.caster instanceof ServerPlayer player) {
               double assisted = QuestTargets.personalReach(radius + slope);
               AABB search = reach.minmax(new AABB(c, c).inflate(assisted));

               for (DrillProp prop : QuestTargets.candidates(player, search)) {
                  AABB box = prop.getBoundingBox();
                  if ((touches.test(box) || QuestTargets.airborneDrill(prop) && HitShapes.sphere(c, assisted, box)) && prop.visibleFrom(player, heart)) {
                     Integer last = f.lastHitTick.get(prop.getUUID());
                     if ((last == null || row.every() > 0 && tick - last >= row.every()) && QuestTargets.onSpellContact(player, prop)) {
                        f.lastHitTick.put(prop.getUUID(), tick);
                        MoveHits.reportPractice(player, f.def.id(), row.kind(), prop);
                     }
                  }
               }
            }

            CloverMimosaCombat.spellPlants(f.caster, heart, touches, row.damage() * f.scale, f.plants, tick, row.every(), false, f.def.id(), f.start);
            f.state.suspended = suspended(f.caster);
            List<LivingEntity> candidates = new ArrayList<>();

            for (LivingEntity e : f.level.getEntitiesOfClass(LivingEntity.class, reach)) {
               if (e.isAlive()
                  && !isAlly(f.caster, e)
                  && Combat.canHarm(f.caster, e)
                  && YunoSkillRules.canPulse(f.state, f.resolved, e.getUUID().toString(), tick)
                  && touches.test(e.getBoundingBox())
                  && clear(f.level, heart, e)) {
                  candidates.add(e);
               }
            }

            if (!candidates.isEmpty()) {
               candidates.sort(
                  (a, b) -> YunoSkillRules.compareTornadoTargets(
                     c.x, c.z, a.getUUID().toString(), a.getX(), a.getZ(), b.getUUID().toString(), b.getX(), b.getZ()
                  )
               );
               long gameTime = f.level.getGameTime();

               for (LivingEntity victim : candidates) {
                  LivingEntity friendAlly = f.resolved.windwardFriend()
                     ? nearestAllyWithin(f.caster, victim.position(), f.resolved.windwardRadiusBlocks())
                     : null;
                  YunoSkillRules.AllyCandidate friendCand = friendAlly == null ? null : toCandidate(friendAlly);
                  String vid = victim.getUUID().toString();
                  String prevFirst = f.state.first;
                  boolean prevSecond = f.state.second;
                  String prevFriend = f.state.friend;
                  int prevFriendUntil = f.state.friendUntil;
                  Integer prevConsec = f.state.consecutivePulses.get(vid);
                  Integer prevLastHit = f.state.lastHits.get(vid);
                  Integer prevTornadoHit = f.state.tornadoHits.get(vid);
                  Integer prevPulses = f.state.pulseCounts.get(vid);
                  YunoSkillRules.TornadoHitResult res = YunoSkillRules.resolveTornadoHit(f.state, f.resolved, vid, tick, friendCand, hunted(f.caster, victim));
                  float healthBefore = victim.getHealth() + victim.getAbsorptionAmount();
                  long guards = CombatState.guardedBlows(victim);
                  float dmg = strikeDamage(f.caster, f.def.id(), res.baseDamage(), res.totalDamage(), f.scale);
                  if (Combat.strike(
                     f.caster,
                     victim,
                     new Strike(dmg, row.stun(), row.knockback(), Strike.Kind.MOVE, 0.0, c, row.poise(), row.breaksGuard()),
                     f.def.id(),
                     f.start
                  )) {
                     f.lastHitTick.put(victim.getUUID(), tick);
                     boolean guarded = CombatState.guardedBlows(victim) != guards;
                     if (row.lift() > 0 && !guarded) {
                        liftTornado(f, victim, tick);
                     }

                     if (f.sparContact != null && !f.soundedSparHit && !guarded && healthBefore > victim.getHealth() + victim.getAbsorptionAmount()) {
                        f.soundedSparHit = true;
                        NpcSpellContacts.play(f.caster, victim, f.sparContact.sound(), f.sparContact.gain());
                        if (f.lifted.containsKey(victim)) {
                           f.landingTarget = victim;
                        }
                     }

                     if (CloverSkills.enabled()) {
                        CloverYunoCombat.FighterState fs = state(f.caster);
                        fs.tornadoHitAt.put(victim.getUUID(), gameTime);
                        if (res.friendId() != null && friendAlly != null && f.resolved.windwardDurationTicks() > 0) {
                           applyAllyTailwind(f.caster, friendAlly, gameTime + f.resolved.windwardDurationTicks(), f.resolved.windwardSpeedPct());
                        }
                     }
                  } else {
                     f.state.first = prevFirst;
                     f.state.second = prevSecond;
                     f.state.friend = prevFriend;
                     f.state.friendUntil = prevFriendUntil;
                     if (prevConsec == null) {
                        f.state.consecutivePulses.remove(vid);
                     } else {
                        f.state.consecutivePulses.put(vid, prevConsec);
                     }

                     if (prevLastHit == null) {
                        f.state.lastHits.remove(vid);
                     } else {
                        f.state.lastHits.put(vid, prevLastHit);
                     }

                     if (prevTornadoHit == null) {
                        f.state.tornadoHits.remove(vid);
                     } else {
                        f.state.tornadoHits.put(vid, prevTornadoHit);
                     }

                     if (prevPulses == null) {
                        f.state.pulseCounts.remove(vid);
                     } else {
                        f.state.pulseCounts.put(vid, prevPulses);
                     }
                  }
               }
            }
         }
      }
   }

   private static void updateCompanions(CloverYunoCombat.TornadoFlight f) {
      YunoSkillRules.Column column = YunoSkillRules.tornadoColumn(f.state, f.resolved, new double[]{f.foot.x, f.foot.y, f.foot.z}, f.tick);
      if (f.caster instanceof ServerPlayer player && !f.state.suspended && f.resolved.watchMyBack() && companionOpen(f, column)) {
         double r = f.resolved.watchAllyRadiusBlocks();
         Set<LivingEntity> inReach = new HashSet<>();

         for (LivingEntity ally : f.level
            .getEntitiesOfClass(LivingEntity.class, new AABB(f.foot, f.foot).inflate(r, 8.0, r), e -> e.isAlive() && isAlly(f.caster, e))) {
            if (YunoSkillRules.companionWindMul(f.resolved, true, column, new double[]{ally.getX(), ally.getY(), ally.getZ()}, true) > 1.0) {
               inReach.add(ally);
            }
         }

         for (LivingEntity gone : List.copyOf(f.companions)) {
            if (!inReach.contains(gone)) {
               f.companions.remove(gone);
               CloverSkills.endCue(player, "companion_wind", gone);
            }
         }

         for (LivingEntity allyx : inReach) {
            if (f.companions.add(allyx)) {
               CloverSkills.cue(
                  player,
                  "companion_wind",
                  allyx,
                  new SkillCue(
                     Math.max(1, f.goneAt + f.resolved.watchAfterLandTicks() - f.tick + 1),
                     allyx.position(),
                     allyx.getYRot(),
                     false,
                     Map.of("move", "yuno_towering_tornado")
                  )
               );
            }
         }
      } else {
         endCompanions(f);
      }
   }

   private static boolean companionOpen(CloverYunoCombat.TornadoFlight f, YunoSkillRules.Column column) {
      for (String id : f.state.pulseCounts.keySet()) {
         if (YunoSkillRules.companionWindOpen(f.state, f.resolved, true, column, id, f.tick)) {
            return true;
         }
      }

      return false;
   }

   private static void endCompanions(CloverYunoCombat.TornadoFlight f) {
      if (!f.companions.isEmpty()) {
         if (f.caster instanceof ServerPlayer player) {
            for (LivingEntity ally : f.companions) {
               CloverSkills.endCue(player, "companion_wind", ally);
            }
         }

         f.companions.clear();
      }
   }

   private static double companionWindMul(LivingEntity ally, LivingEntity victim) {
      double best = 1.0;
      String vid = victim.getUUID().toString();

      for (CloverYunoCombat.TornadoFlight f : TORNADOES) {
         if (f.caster != ally && f.resolved.watchMyBack() && f.level == ally.level() && isAlly(f.caster, ally)) {
            YunoSkillRules.Column column = YunoSkillRules.tornadoColumn(f.state, f.resolved, new double[]{f.foot.x, f.foot.y, f.foot.z}, f.tick);
            if (YunoSkillRules.companionWindOpen(f.state, f.resolved, !f.state.suspended, column, vid, f.tick)) {
               best = Math.max(
                  best, YunoSkillRules.companionWindMul(f.resolved, !f.state.suspended, column, new double[]{ally.getX(), ally.getY(), ally.getZ()}, true)
               );
            }
         }
      }

      return best;
   }

   private static void liftTornado(CloverYunoCombat.TornadoFlight f, LivingEntity victim, int tick) {
      CombatState state = CombatState.of(victim);
      long now = HitStun.now(victim);
      if (tick < f.end && victim.isAlive() && now >= state.liftFreeUntil && !state.clock.armoured(now)) {
         CloverTargetLift lift = YunoSkillRules.tornadoCaptureLift(f.rise, f.end, tick);
         double until = victim instanceof Player ? Math.min(lift.to(), (double)(tick + f.row.lift())) : lift.to();
         f.lifted.put(victim, new CloverYunoCombat.Carried(until, victim.position(), lift.pos(tick), lift));
         f.captured.add(victim);
         state.liftFreeUntil = now + (long)(until - tick) + CombatTable.get().bind().immune();
      }
   }

   private static void landFallingGale(CloverYunoCombat.TornadoFlight f) {
      for (LivingEntity e : List.copyOf(f.captured)) {
         String id = e.getUUID().toString();
         if (e.isAlive() && e.level() == f.level && !f.state.landed.contains(id) && f.tick <= f.goneAt + 200) {
            boolean grounded = e.onGround();
            double bonus = YunoSkillRules.fallingGaleLanding(f.state, f.resolved, id, f.tick, !grounded, grounded, e.isAlive(), HitStun.guarding(e));
            if (f.state.landed.contains(id)) {
               f.captured.remove(e);
            }

            if (!(bonus <= 0.0)) {
               float dmg = strikeDamage(f.caster, f.def.id(), 0.0, bonus, f.scale);
               HitFeelKey.lastContact(f.caster);
               if (Combat.strike(f.caster, e, new Strike(dmg, 0, 0.0, Strike.Kind.MOVE, 0.0, f.foot, 0.0, false), f.def.id(), f.start)) {
                  CloverYunoCombat.FighterState fs = STATES.get(f.caster.getUUID());
                  if (fs != null) {
                     fs.qaFallingLandings++;
                  }
               }
            }
         } else {
            f.captured.remove(e);
         }
      }
   }

   private static void carryTornado(CloverYunoCombat.TornadoFlight f) {
      f.lifted.entrySet().removeIf(entry -> {
         LivingEntity e = entry.getKey();
         if (e.isAlive() && e.level() == f.level && !HitStun.armoured(e)) {
            CloverYunoCombat.Carried carried = entry.getValue();
            boolean end = f.tick >= carried.until;
            double[] nowLab = carried.lift().pos(Math.min((double)f.tick, carried.until));
            double[] capLab = carried.curveAtCaptureLab();
            double[] relLab = new double[]{nowLab[0] - capLab[0], (nowLab[1] - capLab[1]) * f.liftScale, nowLab[2] - capLab[2]};
            Vec3 worldRel = f.env.world(relLab).subtract(f.env.world(new double[3]));
            Vec3 wanted = carried.feet().add(worldRel);
            Vec3 delta = wanted.subtract(e.position());
            if (delta.lengthSqr() > 9.0) {
               return true;
            } else {
               e.move(MoverType.SELF, delta);
               if (e instanceof ServerPlayer p && delta.lengthSqr() > 4.0E-4) {
                  p.connection.teleport(new PositionMoveRotation(e.position(), Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.X_ROT, Relative.Y_ROT));
               }

               if (!end) {
                  e.setDeltaMovement(Vec3.ZERO);
                  e.resetFallDistance();
                  return false;
               } else {
                  double[] relVel = carried.lift().release();
                  double[] scaledRelease = new double[]{relVel[0], relVel[1] * f.liftScale, relVel[2]};
                  e.setDeltaMovement(f.env.world(scaledRelease).subtract(f.env.world(new double[3])));
                  e.hurtMarked = true;
                  e.resetFallDistance();
                  return true;
               }
            }
         } else {
            return true;
         }
      });
   }

   private static void checkTornadoLanding(CloverYunoCombat.TornadoFlight f) {
      LivingEntity target = f.landingTarget;
      if (target != null && target.isAlive() && target.level() == f.level && !target.isInWater() && f.tick <= f.end + 200) {
         if (!target.onGround()) {
            f.wasAirborne = true;
         } else if (f.wasAirborne && !f.lifted.containsKey(target)) {
            NpcSpellContacts.play(f.caster, target, "yuno/tornado_npc_body_land", 1.0F);
            f.landingTarget = null;
         }
      } else {
         f.landingTarget = null;
      }
   }

   private static void tickHawks() {
      if (!HAWKS.isEmpty()) {
         for (CloverYunoCombat.HawkFlight f : List.copyOf(HAWKS)) {
            int now = (int)(f.level.getGameTime() - f.start);
            boolean gone = f.caster.level() != f.level || f.caster.isRemoved() && !f.caster.isDeadOrDying();
            if (!gone) {
               CloverStats.recordFlight(f.caster);
            }

            while (!gone && f.tick < now) {
               f.tick++;

               for (CloverYunoCombat.HawkShape s : f.shapes) {
                  if (!s.ended && f.tick >= s.from) {
                     double a = Math.max(s.from, (double)(f.tick - 1));
                     double b = Math.min(s.to, (double)f.tick);
                     if (a <= b) {
                        if ("path".equals(s.row.kind())) {
                           stepHawkPath(f, s, a, b, f.tick);
                        } else {
                           stepHawkSplash(f, s, b, f.tick);
                        }
                     }

                     if (f.tick >= s.to) {
                        s.ended = true;
                     }
                  }
               }
            }

            if (gone || f.shapes.stream().allMatch(sx -> sx.ended)) {
               HAWKS.remove(f);
               if (!gone) {
                  MoveHits.reportFlightEnd(f.caster, f.def.id(), f.start, !f.hitVictims.isEmpty() || !f.hitProps.isEmpty());
               }
            }
         }
      }
   }

   private static void stepHawkPath(CloverYunoCombat.HawkFlight f, CloverYunoCombat.HawkShape s, double from, double to, int tick) {
      Vec3 a = hawkPlace(f, s, from);
      Vec3 b = hawkPlace(f, s, to);
      if (a != null && b != null) {
         ClashContacts.Key key = new ClashContacts.Key(f.caster.getId(), f.def.id(), f.start, 0);
         double r = s.row.radius();
         Vec3 eye = f.env.world(new double[]{0.0, f.env.feetY() + 1.5, 0.0});
         List<LivingEntity> bodies = f.level.getEntitiesOfClass(LivingEntity.class, new AABB(a, b).inflate(r));
         ServerPlayer player = f.caster instanceof ServerPlayer p ? p : null;
         QuestTargets.PathContact first = player != null && s.row.stops() ? QuestTargets.firstPathContact(player, a, b, r) : null;
         Vec3 flightEnd = first == null ? b : first.point();
         if (s.row.stops() && (first != null || SpellCancel.missilesInPlay(f.caster))) {
            double stop = 1.0;

            for (LivingEntity body : bodies) {
               if (!isAlly(f.caster, body) && Combat.canHarm(f.caster, body) && (clear(f.level, eye, body) || f.exact && clear(f.level, a, body))) {
                  stop = Math.min(stop, HitShapes.firstSweep(a, b, r, body.getBoundingBox()));
               }
            }

            Vec3 bodyEnd = a.lerp(b, stop);
            if (a.distanceToSqr(bodyEnd) < a.distanceToSqr(flightEnd)) {
               flightEnd = bodyEnd;
               first = null;
            }
         }

         if (CloverNoelleCombat.intercept(f.caster, a, flightEnd, "spell", key) != null) {
            cancelHawk(f);
         } else if (SpellCancel.missile(f.caster, key, a, flightEnd, r, s.row.damage() * f.scale, a.distanceTo(b), true) != null) {
            cancelHawk(f);
         } else {
            Vec3 plantEnd = first == null ? b : flightEnd;
            if (CloverMimosaCombat.spellPlants(
                  f.caster,
                  a,
                  box -> HitShapes.swept(a, plantEnd, r, box),
                  s.row.damage() * f.scale,
                  s.plants,
                  tick,
                  s.row.every(),
                  s.row.stops(),
                  f.def.id(),
                  f.start
               )
               && s.row.stops()) {
               s.ended = true;
            } else if (player != null && first != null) {
               hitHawkProp(f, s.row, player, first.prop());
               s.ended = true;
            } else {
               if (player != null && !s.row.stops()) {
                  double assisted = QuestTargets.personalReach(r);

                  for (DrillProp prop : QuestTargets.candidates(player, new AABB(a, b).inflate(assisted))) {
                     double radius = QuestTargets.airborneDrill(prop) ? assisted : r;
                     if (HitShapes.swept(a, b, radius, prop.getBoundingBox()) && prop.visibleFrom(player, a)) {
                        hitHawkProp(f, s.row, player, prop);
                     }
                  }
               }

               for (LivingEntity e : bodies) {
                  if (HitShapes.swept(a, b, r, e.getBoundingBox())
                     && (clear(f.level, eye, e) || f.exact && clear(f.level, a, e))
                     && hitHawkVictim(f, s.row, e, null)
                     && s.row.stops()) {
                     s.ended = true;
                     return;
                  }
               }
            }
         }
      }
   }

   private static void stepHawkSplash(CloverYunoCombat.HawkFlight f, CloverYunoCombat.HawkShape s, double at, int tick) {
      CombatTable.ShapeRow row = s.row;
      Vec3 c = hawkPlace(f, s, at);
      if (c != null) {
         c = c.add(0.0, row.base(), 0.0);
         if (CloverNoelleCombat.intercept(f.caster, f.caster.getEyePosition(), c.add(0.0, 0.6, 0.0), "spell") != null) {
            s.ended = true;
         } else {
            double wide = row.radius() + row.slope() + row.flare();
            double height = row.rise() <= 0 ? row.height() : row.height() * Math.min(1.0, (at - s.from + 1.0) / row.rise());
            AABB reach = new AABB(c.x - wide, c.y - 0.5, c.z - wide, c.x + wide, c.y + height, c.z + wide);
            Vec3 heart = c.add(0.0, Math.min(1.2, height * 0.5), 0.0);
            Vec3 foot = c;
            ClashContacts.Key areaKey = new ClashContacts.Key(f.caster.getId(), f.def.id(), f.start, f.shapes.indexOf(s));
            if (SpellCancel.field(f.caster, areaKey, f.caster.getEyePosition(), heart, Math.min(row.radius() + row.slope(), 1.6), true, true) != null) {
               s.ended = true;
            } else {
               Predicate<AABB> touches = boxx -> HitShapes.column(c, row.radius(), row.slope(), row.flare(), height, row.height(), boxx);
               if (f.caster instanceof ServerPlayer player) {
                  double assisted = QuestTargets.personalReach(row.radius() + row.slope());
                  AABB search = reach.minmax(new AABB(c, c).inflate(assisted));

                  for (DrillProp prop : QuestTargets.candidates(player, search)) {
                     AABB box = prop.getBoundingBox();
                     if ((touches.test(box) || QuestTargets.airborneDrill(prop) && HitShapes.sphere(c, assisted, box)) && prop.visibleFrom(player, heart)) {
                        hitHawkProp(f, row, player, prop);
                     }
                  }
               }

               CloverMimosaCombat.spellPlants(f.caster, heart, touches, row.damage() * f.scale, s.plants, tick, row.every(), false, f.def.id(), f.start);

               for (LivingEntity e : f.level.getEntitiesOfClass(LivingEntity.class, reach)) {
                  if (touches.test(e.getBoundingBox()) && clear(f.level, heart, e)) {
                     hitHawkVictim(f, row, e, foot);
                  }
               }
            }
         }
      }
   }

   private static void cancelHawk(CloverYunoCombat.HawkFlight f) {
      f.shapes.forEach(shape -> shape.ended = true);
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(f.caster, CastAimPayload.cancel(f.caster.getId(), f.start), new CustomPacketPayload[0]);
   }

   private static void hitHawkProp(CloverYunoCombat.HawkFlight f, CombatTable.ShapeRow row, ServerPlayer player, DrillProp prop) {
      if (!f.hitProps.contains(prop.getUUID())) {
         if (QuestTargets.onSpellContact(player, prop)) {
            f.hitProps.add(prop.getUUID());
            MoveHits.reportPractice(player, f.def.id(), row.kind(), prop);
         }
      }
   }

   private static boolean hitHawkVictim(CloverYunoCombat.HawkFlight f, CombatTable.ShapeRow row, LivingEntity victim, @Nullable Vec3 from) {
      if (!isAlly(f.caster, victim) && Combat.canHarm(f.caster, victim) && !f.hitVictims.contains(victim.getUUID())) {
         f.state.suspended = suspended(f.caster);
         boolean otherHostileNear = f.resolved.hawkAlone() && hasOtherHostileWithin(f.caster, f.level, victim, f.resolved.hawkAloneRadiusBlocks());
         String aimedId = f.aimedTargetId == null ? null : f.aimedTargetId.toString();
         String vid = victim.getUUID().toString();
         boolean prevAimedHit = f.state.aimedHit;
         int tick = f.tick;
         YunoSkillRules.HawkHitResult res = YunoSkillRules.resolveHawkHit(f.state, f.resolved, vid, otherHostileNear, aimedId, tick);
         float healthBefore = victim.getHealth() + victim.getAbsorptionAmount();
         long guards = f.sparContact != null ? CombatState.guardedBlows(victim) : 0L;
         if (Combat.strike(
            f.caster,
            victim,
            new Strike(
               strikeDamage(f.caster, f.def.id(), res.baseDamage(), res.totalDamage(), f.scale),
               row.stun(),
               row.knockback(),
               Strike.Kind.MOVE,
               0.0,
               from,
               row.poise(),
               row.breaksGuard()
            ),
            f.def.id(),
            f.start
         )) {
            f.hitVictims.add(victim.getUUID());
            if (res.huntedUntil() >= 0 && CloverSkills.enabled()) {
               long now = f.level.getGameTime();
               markHunted(f.caster, victim, now, f.start + res.huntedUntil());
            }

            if (f.sparContact != null
               && !f.soundedSparHit
               && guards == CombatState.guardedBlows(victim)
               && healthBefore > victim.getHealth() + victim.getAbsorptionAmount()) {
               f.soundedSparHit = true;
               NpcSpellContacts.play(f.caster, victim, f.sparContact.sound(), f.sparContact.gain());
            }

            return true;
         } else {
            f.state.aimedHit = prevAimedHit;
            f.state.hawkVictims.remove(vid);
            f.state.marks.removeIf(m -> m.target().equals(vid));
            return false;
         }
      } else {
         return false;
      }
   }

   private static boolean hasOtherHostileWithin(LivingEntity caster, ServerLevel level, LivingEntity victim, double radius) {
      if (radius <= 0.0) {
         return false;
      } else {
         Vec3 pos = victim.position();

         for (LivingEntity other : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos, pos).inflate(radius + 1.0))) {
            if (other != victim
               && other != caster
               && other.isAlive()
               && !isAlly(caster, other)
               && Combat.canHarm(caster, other)
               && other.position().distanceTo(pos) <= radius + 1.0E-6) {
               return true;
            }
         }

         return false;
      }
   }

   @Nullable
   private static Vec3 hawkPlace(CloverYunoCombat.HawkFlight f, CloverYunoCombat.HawkShape s, double tick) {
      String at = s.row.at();
      if (!at.startsWith("path:")) {
         return f.env.at(at);
      } else {
         double[] p = f.motion.path(at.substring(5), tick, s.context);
         return p == null ? null : f.env.world(p);
      }
   }

   private static void tickFighters(MinecraftServer server) {
      if (!STATES.isEmpty()) {
         Iterator<Entry<UUID, CloverYunoCombat.FighterState>> it = STATES.entrySet().iterator();

         while (it.hasNext()) {
            CloverYunoCombat.FighterState s = it.next().getValue();
            LivingEntity entity = resolveEntity(server, s.entity, s.id);
            if (entity != null && entity.isAlive() && !entity.isRemoved() && CloverSkills.enabled()) {
               s.entity = entity;
               long now = entity.level().getGameTime();
               s.tornadoHitAt.entrySet().removeIf(e -> now - e.getValue() > 200L);
               if (!s.hunted.isEmpty()) {
                  dropHunted(s, now, false);
               }

               boolean present = true;
               if (entity instanceof ServerPlayer player) {
                  String equipped = CloverSkills.equippedBookId(player);
                  if (!equipped.equals(s.lastBook)) {
                     if ("yuno".equals(s.lastBook) && !"yuno".equals(equipped)) {
                        suspendBuffsOnBookSwap(player, s);
                     }

                     s.lastBook = equipped;
                  }

                  present = "yuno".equals(equipped);
                  if (present && s.activeMove == null && now < s.yielding.armedUntil && !CloverSkills.of(player).active("back_to_the_wind")) {
                     s.yielding.armedUntil = Long.MIN_VALUE;
                  }
               }

               if (s.lastWalkSample != now) {
                  s.lastWalkSample = now;
                  Vec3 curPos = entity.position();
                  Vec3 step = curPos.subtract(s.prevPos);
                  s.prevPos = curPos;
                  YunoSkillRules.WalkInput input = readWalkInput(entity, step);
                  boolean groundWalk = !input.sprint() && !input.jump() && input.grounded();
                  if (present && groundWalk && YunoSkillRules.isWalkingBackward(input.x(), input.z(), input.yawRad())) {
                     s.yielding.stepBack(now);
                  }

                  double sideFactor = present && now < s.tailUntil && s.tailSpeedPct > 0.0 ? 1.0 + s.tailSpeedPct / 100.0 : 1.0;
                  double applied = 1.0;
                  String wakeLeaf = null;
                  double vx = input.x();
                  double vz = input.z();
                  double mag = Math.hypot(vx, vz);
                  if (present && groundWalk && mag > 1.0E-6) {
                     double yaw = input.yawRad();
                     double sideBoost = (vx * Math.cos(yaw) + vz * Math.sin(yaw)) * (sideFactor - 1.0);
                     applied = Math.hypot(vx + sideBoost * Math.cos(yaw), vz + sideBoost * Math.sin(yaw)) / mag;
                     if (Math.abs(sideBoost) > 1.0E-6) {
                        wakeLeaf = "tailwind_step";
                     }
                  }

                  if (wakeLeaf == null && present && "yuno_crescent_kamaitachi".equals(s.activeMove) && s.activeResolved.sweepingSleeves()) {
                     long age = now - s.activeCastStart;
                     if (age >= 10L && age < 29L && groundWalk && mag > 1.0E-6) {
                        wakeLeaf = "sweeping_sleeves";
                     }
                  }

                  applySpeedModifier(entity, SKILL_SPEED, applied, s.appliedSpeed);
                  s.appliedSpeed = applied;
                  if (applied > s.qaPeakSpeed) {
                     s.qaPeakSpeed = applied;
                  }

                  if (entity instanceof ServerPlayer player) {
                     updateCasterHeelWakes(player, s, now, wakeLeaf, step, input);
                  }

                  if (s.isIdle(now)) {
                     it.remove();
                  }
               }
            } else {
               clearCasterModifiersAndCues(s);
               it.remove();
            }
         }
      }
   }

   private static void updateCasterHeelWakes(
      ServerPlayer player, CloverYunoCombat.FighterState s, long now, @Nullable String wakeLeaf, Vec3 step, YunoSkillRules.WalkInput input
   ) {
      double velX = step.x;
      double velZ = step.z;
      if (Math.hypot(velX, velZ) < 1.0E-4 && Math.hypot(input.x(), input.z()) > 1.0E-4) {
         velX = input.x() * 0.2;
         velZ = input.z() * 0.2;
      }

      if (wakeLeaf != null) {
         String moveId = moveForWakeLeaf(wakeLeaf);
         int remaining = remainingCasterWakeTicks(s, now, wakeLeaf);
         boolean turned = headingTurned(s.lastWakeVelX, s.lastWakeVelZ, velX, velZ);
         boolean moveChanged = s.activeWakeMove != null && !moveId.equals(s.activeWakeMove);
         boolean leafNeedsRefresh = !wakeLeaf.equals(s.activeWakeLeaf) || now >= s.leafUntil || turned;
         boolean washNeedsRefresh = !s.washOpen || moveChanged || now >= s.washUntil - 3L || turned;
         if (leafNeedsRefresh) {
            if (s.activeWakeLeaf != null) {
               CloverSkills.endCue(player, s.activeWakeLeaf, player);
            }

            s.activeWakeLeaf = wakeLeaf;
            s.activeWakeMove = moveId;
            s.leafUntil = now + remaining;
            CloverSkills.cue(player, wakeLeaf, player, new SkillCue(remaining, player.position(), player.getYRot(), false, heelData(moveId, velX, velZ, null)));
         }

         if (washNeedsRefresh) {
            if (s.washOpen) {
               CloverSkills.endCue(player, "caster_heel_wash", player);
            }

            if (!s.washOpen || moveChanged) {
               s.washFrom = now;
            }

            s.washOpen = true;
            int washTicks = remaining + 3;
            s.washUntil = now + washTicks;
            CloverSkills.cue(
               player,
               "caster_heel_wash",
               player,
               new SkillCue(washTicks, player.position(), player.getYRot(), false, washData(moveId, velX, velZ, now, s.washFrom, null))
            );
         }

         if (Math.hypot(velX, velZ) >= 1.0E-4) {
            s.lastWakeVelX = velX;
            s.lastWakeVelZ = velZ;
         }

         if (now >= s.lastCurlTick + 9L) {
            s.lastCurlTick = now;
            CloverSkills.cue(
               player, "caster_heel_curl", player, new SkillCue(9, player.position(), player.getYRot(), false, heelData(moveId, velX, velZ, null))
            );
         }
      } else {
         if (s.activeWakeLeaf != null) {
            CloverSkills.endCue(player, s.activeWakeLeaf, player);
            s.activeWakeLeaf = null;
            s.leafUntil = Long.MIN_VALUE;
         }

         if (s.washOpen) {
            s.washOpen = false;
            s.washUntil = Long.MIN_VALUE;
            String fadeMove = s.activeWakeMove != null ? s.activeWakeMove : "yuno_towering_tornado";
            double fx = Math.hypot(s.lastWakeVelX, s.lastWakeVelZ) >= 1.0E-4 ? s.lastWakeVelX : velX;
            double fz = Math.hypot(s.lastWakeVelX, s.lastWakeVelZ) >= 1.0E-4 ? s.lastWakeVelZ : velZ;
            CloverSkills.endCue(player, "caster_heel_wash", player);
            CloverSkills.cue(
               player,
               "caster_heel_wash",
               player,
               new SkillCue(3, player.position(), player.getYRot(), false, washData(fadeMove, fx, fz, now, s.washFrom, now))
            );
            s.activeWakeMove = null;
         }
      }
   }

   private static int remainingCasterWakeTicks(CloverYunoCombat.FighterState s, long now, String wakeLeaf) {
      return switch (wakeLeaf) {
         case "tailwind_step" -> (int)Math.max(1L, s.tailUntil - now);
         case "sweeping_sleeves" -> (int)Math.max(1L, s.activeCastStart + 29L - now);
         default -> 40;
      };
   }

   private static boolean headingTurned(double ax, double az, double bx, double bz) {
      double la = Math.hypot(ax, az);
      double lb = Math.hypot(bx, bz);
      return !(la < 1.0E-4) && !(lb < 1.0E-4) ? (ax * bx + az * bz) / (la * lb) < 0.94 : false;
   }

   private static String moveForWakeLeaf(String leaf) {
      byte var2 = -1;
      switch (leaf.hashCode()) {
         case 1817885314:
            if (leaf.equals("sweeping_sleeves")) {
               var2 = 0;
            }
         default:
            return switch (var2) {
               case 0 -> "yuno_crescent_kamaitachi";
               default -> "yuno_towering_tornado";
            };
      }
   }

   private static Map<String, String> heelData(String moveId, double vx, double vz, @Nullable Long releaseTick) {
      Map<String, String> data = new LinkedHashMap<>();
      data.put("move", moveId);
      data.put("vx", fmt(vx));
      data.put("vz", fmt(vz));
      if (releaseTick != null) {
         data.put("release", Long.toString(releaseTick));
      }

      return data;
   }

   private static Map<String, String> washData(String moveId, double vx, double vz, long now, long from, @Nullable Long release) {
      Map<String, String> data = heelData(moveId, vx, vz, release);
      data.put("clipAgeTicks", Long.toString(now - from));
      return data;
   }

   private static void applyAllyTailwind(LivingEntity caster, LivingEntity ally, long until, double speedPct) {
      CloverYunoCombat.AllyTailwind existing = ALLY_BUFFS.get(ally.getUUID());
      if (existing != null) {
         existing.ally = ally;
         if (!(speedPct < existing.speedPct - 1.0E-6)) {
            boolean ownerChanged = !caster.getUUID().equals(existing.ownerId);
            if (ownerChanged && ally.level().getServer() != null) {
               endAllyTailwindCuesOnly(ally.level().getServer(), existing, ally, false);
            }

            if (speedPct > existing.speedPct + 1.0E-6) {
               existing.speedPct = speedPct;
               existing.speedResolved = CloverYunoCombat.AllyTailwind.windwardResolved(speedPct);
               existing.ownerId = caster.getUUID();
               existing.ownerEntity = caster;
               existing.until = until;
            } else {
               existing.ownerId = caster.getUUID();
               existing.ownerEntity = caster;
               existing.until = Math.max(existing.until, until);
            }
         }
      } else {
         ALLY_BUFFS.put(ally.getUUID(), new CloverYunoCombat.AllyTailwind(ally, caster, until, speedPct));
      }
   }

   private static void tickAllyTailwinds(MinecraftServer server) {
      if (!ALLY_BUFFS.isEmpty()) {
         Iterator<Entry<UUID, CloverYunoCombat.AllyTailwind>> it = ALLY_BUFFS.entrySet().iterator();

         while (it.hasNext()) {
            CloverYunoCombat.AllyTailwind buff = it.next().getValue();
            LivingEntity ally = resolveEntity(server, buff.ally, buff.allyId);
            if (ally != null && ally.isAlive() && !ally.isRemoved()) {
               buff.ally = ally;
               long now = ally.level().getGameTime();
               LivingEntity ownerLiving = resolveEntity(server, buff.ownerEntity, buff.ownerId);
               ServerPlayer ownerPlayer = ownerLiving instanceof ServerPlayer sp ? sp : null;
               boolean ownerPresent = ownerLiving != null
                  && ownerLiving.isAlive()
                  && ownerLiving.level() == ally.level()
                  && (ownerPlayer == null || "yuno".equals(CloverSkills.equippedBookId(ownerPlayer)));
               if (now < buff.until && ownerPresent) {
                  buff.ownerEntity = ownerLiving;
                  if (buff.lastWalkSample != now) {
                     buff.lastWalkSample = now;
                     Vec3 curPos = ally.position();
                     Vec3 step = curPos.subtract(buff.prevPos);
                     buff.prevPos = curPos;
                     YunoSkillRules.WalkInput input = readWalkInput(ally, step);
                     YunoSkillRules.AllyStepResult stepRes = YunoSkillRules.evaluateAllySideBoost(
                        input.x(), input.z(), input.yawRad(), input.sprint(), input.jump(), input.grounded(), 1.0, buff.speedResolved
                     );
                     double applied = 1.0;
                     boolean movingSideways = stepRes.velocity() != null;
                     if (movingSideways) {
                        double baseMag = Math.hypot(input.x(), input.z());
                        double newMag = Math.hypot(stepRes.velocity()[0], stepRes.velocity()[2]);
                        applied = baseMag > 1.0E-6 ? newMag / baseMag : 1.0;
                     }

                     applySpeedModifier(ally, ALLY_TAILWIND, applied, buff.appliedSpeed);
                     buff.appliedSpeed = applied;
                     if (applied > buff.qaPeakSpeed) {
                        buff.qaPeakSpeed = applied;
                     }

                     if (ownerPlayer != null) {
                        double vx = step.x;
                        double vz = step.z;
                        if (Math.hypot(vx, vz) < 1.0E-4 && movingSideways) {
                           vx = stepRes.velocity()[0] * 0.2;
                           vz = stepRes.velocity()[2] * 0.2;
                        }

                        if (!movingSideways) {
                           if (buff.leafOpen) {
                              buff.leafOpen = false;
                              buff.leafUntil = Long.MIN_VALUE;
                              CloverSkills.endCue(ownerPlayer, "windward_friend", ally);
                           }

                           if (buff.washOpen) {
                              buff.washOpen = false;
                              buff.washUntil = Long.MIN_VALUE;
                              double fx = Math.hypot(buff.lastVelX, buff.lastVelZ) >= 1.0E-4 ? buff.lastVelX : vx;
                              double fz = Math.hypot(buff.lastVelX, buff.lastVelZ) >= 1.0E-4 ? buff.lastVelZ : vz;
                              CloverSkills.endCue(ownerPlayer, "ally_heel_wash", ally);
                              CloverSkills.cue(
                                 ownerPlayer,
                                 "ally_heel_wash",
                                 ally,
                                 new SkillCue(3, ally.position(), ally.getYRot(), false, washData("yuno_towering_tornado", fx, fz, now, buff.washFrom, now))
                              );
                           }
                        } else {
                           int remaining = (int)Math.max(1L, buff.until - now);
                           boolean turned = headingTurned(buff.lastVelX, buff.lastVelZ, vx, vz);
                           if (!buff.leafOpen || now >= buff.leafUntil || turned) {
                              if (buff.leafOpen) {
                                 CloverSkills.endCue(ownerPlayer, "windward_friend", ally);
                              }

                              buff.leafOpen = true;
                              buff.leafUntil = now + remaining;
                              CloverSkills.cue(
                                 ownerPlayer,
                                 "windward_friend",
                                 ally,
                                 new SkillCue(remaining, ally.position(), ally.getYRot(), false, heelData("yuno_towering_tornado", vx, vz, null))
                              );
                           }

                           if (!buff.washOpen || now >= buff.washUntil - 3L || turned) {
                              if (buff.washOpen) {
                                 CloverSkills.endCue(ownerPlayer, "ally_heel_wash", ally);
                              } else {
                                 buff.washFrom = now;
                              }

                              buff.washOpen = true;
                              int washTicks = remaining + 3;
                              buff.washUntil = now + washTicks;
                              CloverSkills.cue(
                                 ownerPlayer,
                                 "ally_heel_wash",
                                 ally,
                                 new SkillCue(
                                    washTicks, ally.position(), ally.getYRot(), false, washData("yuno_towering_tornado", vx, vz, now, buff.washFrom, null)
                                 )
                              );
                           }

                           if (Math.hypot(vx, vz) >= 1.0E-4) {
                              buff.lastVelX = vx;
                              buff.lastVelZ = vz;
                           }

                           if (now >= buff.lastCurlTick + 9L) {
                              buff.lastCurlTick = now;
                              CloverSkills.cue(
                                 ownerPlayer,
                                 "ally_heel_curl",
                                 ally,
                                 new SkillCue(9, ally.position(), ally.getYRot(), false, heelData("yuno_towering_tornado", vx, vz, null))
                              );
                           }
                        }
                     }
                  }
               } else {
                  endAllyTailwind(server, buff, ally, ownerPresent);
                  it.remove();
               }
            } else {
               endAllyTailwind(server, buff, null, false);
               it.remove();
            }
         }
      }
   }

   private static void endAllyTailwind(MinecraftServer server, CloverYunoCombat.AllyTailwind buff, @Nullable LivingEntity ally, boolean fadeOut) {
      if (ally != null) {
         removeSpeedModifier(ally, ALLY_TAILWIND);
      }

      buff.appliedSpeed = 1.0;
      endAllyTailwindCuesOnly(server, buff, ally != null ? ally : buff.ally, fadeOut && ally != null);
   }

   private static void endAllyTailwindCuesOnly(MinecraftServer server, CloverYunoCombat.AllyTailwind buff, @Nullable LivingEntity subject, boolean fadeOut) {
      ServerPlayer owner = server.getPlayerList().getPlayer(buff.ownerId);
      if (owner != null && subject != null) {
         if (!fadeOut && buff.lastCurlTick != Long.MIN_VALUE) {
            CloverSkills.endCue(owner, "ally_heel_curl", subject);
         }

         if (buff.leafOpen) {
            CloverSkills.endCue(owner, "windward_friend", subject);
         }

         if (buff.washOpen || !fadeOut) {
            CloverSkills.endCue(owner, "ally_heel_wash", subject);
            if (fadeOut) {
               long now = subject.level().getGameTime();
               CloverSkills.cue(
                  owner,
                  "ally_heel_wash",
                  subject,
                  new SkillCue(
                     3, subject.position(), subject.getYRot(), false, washData("yuno_towering_tornado", buff.lastVelX, buff.lastVelZ, now, buff.washFrom, now)
                  )
               );
            }
         }
      }

      buff.leafOpen = false;
      buff.washOpen = false;
      buff.leafUntil = Long.MIN_VALUE;
      buff.washUntil = Long.MIN_VALUE;
   }

   private static void onIncomingDamage(LivingIncomingDamageEvent event) {
      LivingEntity victim = event.getEntity();
      if (!victim.level().isClientSide() && !event.isCanceled() && !(event.getAmount() <= 0.0F)) {
         if (!TORNADOES.isEmpty() && CloverSkills.enabled() && event.getSource().getEntity() instanceof LivingEntity ally) {
            double mul = companionWindMul(ally, victim);
            if (mul > 1.0) {
               event.setAmount((float)(event.getAmount() * mul));
               CloverYunoCombat.FighterState owner = null;

               for (CloverYunoCombat.TornadoFlight f : TORNADOES) {
                  if (f.state.pulseCounts.containsKey(victim.getUUID().toString())) {
                     owner = STATES.get(f.caster.getUUID());
                  }
               }

               if (owner != null) {
                  owner.qaCompanionBoosts++;
               }
            }
         }

         CloverYunoCombat.FighterState s = STATES.get(victim.getUUID());
         long now = victim.level().getGameTime();
         if (s != null && now < s.yielding.armedUntil) {
            if (CloverSkills.enabled()
               && !(
                  victim instanceof ServerPlayer player
                     && (!"yuno".equals(CloverSkills.equippedBookId(player)) || s.activeMove == null && !CloverSkills.of(player).active("back_to_the_wind"))
               )) {
               DamageSource source = event.getSource();
               if (source.getEntity() instanceof LivingEntity livingAttacker && livingAttacker != victim && !isAlly(victim, livingAttacker)) {
                  if (isPhysicalHit(source)) {
                     s.qaYieldingTriggers++;
                     double mult = 1.0 - s.yielding.consume(now) / 100.0;
                     event.setAmount((float)(event.getAmount() * mult));
                  }
               }
            }
         }
      }
   }

   private static boolean isPhysicalHit(DamageSource source) {
      return !source.is(Combat.MOVE)
            && !source.is(CloverMagnaCombat.BURN)
            && !source.is(CloverNoelleCombat.DROWN)
            && !source.is(CloverSekkeCombat.VENOM)
            && !source.is(CloverLotusCombat.SMOKE)
            && !source.is(CloverRevchiCombat.REND)
            && !source.is(DamageTypes.THORNS)
            && !source.is(DamageTypes.MAGIC)
            && !source.is(DamageTypes.INDIRECT_MAGIC)
            && !source.is(DamageTypes.LIGHTNING_BOLT)
            && !source.is(DamageTypeTags.IS_FIRE)
         ? source.is(Combat.STRIKE)
            || Combat.ownHand(source)
            || source.is(DamageTypes.MOB_ATTACK)
            || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO)
            || source.is(DamageTypes.PLAYER_ATTACK)
            || source.is(DamageTypeTags.IS_PROJECTILE)
         : false;
   }

   private static YunoSkillRules.WalkInput readWalkInput(LivingEntity entity, Vec3 step) {
      if (!Binds.isBound(entity) && !HitStun.isStunned(entity)) {
         double labYaw = YunoSkillRules.mcYawToLabYaw(entity.getYRot());
         boolean grounded = entity.onGround()
            || !(entity instanceof ServerPlayer) && !entity.level().noCollision(entity, entity.getBoundingBox().move(0.0, -0.08, 0.0));
         boolean sprint = entity.isSprinting();
         boolean jump = false;
         double x = step.x;
         double z = step.z;
         if (entity instanceof ServerPlayer player) {
            Input in = player.getLastClientInput();
            sprint = sprint || in.sprint();
            jump = in.jump();
            double right = (in.right() ? 1.0 : 0.0) - (in.left() ? 1.0 : 0.0);
            double forward = (in.forward() ? 1.0 : 0.0) - (in.backward() ? 1.0 : 0.0);
            if (right != 0.0 || forward != 0.0) {
               double norm = Math.hypot(right, forward);
               double lr = right / norm;
               double lf = forward / norm;
               x = lr * Math.cos(labYaw) + lf * Math.sin(labYaw);
               z = lr * Math.sin(labYaw) - lf * Math.cos(labYaw);
            }
         }

         return new YunoSkillRules.WalkInput(x, z, labYaw, sprint, jump, grounded);
      } else {
         return YunoSkillRules.WalkInput.STILL;
      }
   }

   private static void applySpeedModifier(LivingEntity entity, Identifier id, double factor, double previous) {
      if (!(Math.abs(factor - previous) < 1.0E-5)) {
         AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
         if (attr != null) {
            if (Math.abs(factor - 1.0) < 1.0E-5) {
               attr.removeModifier(id);
            } else {
               attr.addOrUpdateTransientModifier(new AttributeModifier(id, factor - 1.0, Operation.ADD_MULTIPLIED_TOTAL));
            }
         }
      }
   }

   private static void removeSpeedModifier(LivingEntity entity, Identifier id) {
      AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
      if (attr != null) {
         attr.removeModifier(id);
      }
   }

   private static void suspendBuffsOnBookSwap(ServerPlayer player, CloverYunoCombat.FighterState s) {
      s.yielding.eligibleUntil = Long.MIN_VALUE;
      s.yielding.armedUntil = Long.MIN_VALUE;
      s.tailUntil = Long.MIN_VALUE;
      s.tornadoHitAt.clear();
      dropHunted(s, player.level().getGameTime(), true);
      removeSpeedModifier(player, SKILL_SPEED);
      s.appliedSpeed = 1.0;
      if (s.activeWakeLeaf != null) {
         CloverSkills.endCue(player, s.activeWakeLeaf, player);
         s.activeWakeLeaf = null;
      }

      CloverSkills.endCue(player, "caster_heel_wash", player);
      CloverSkills.endCue(player, "caster_heel_curl", player);
      s.washOpen = false;
   }

   private static void clearCasterModifiersAndCues(CloverYunoCombat.FighterState s) {
      if (s.entity != null) {
         removeSpeedModifier(s.entity, SKILL_SPEED);
      }

      if (s.entity != null) {
         dropHunted(s, s.entity.level().getGameTime(), true);
      }

      if (s.entity instanceof ServerPlayer player) {
         if (s.activeWakeLeaf != null) {
            CloverSkills.endCue(player, s.activeWakeLeaf, player);
         }

         CloverSkills.endCue(player, "caster_heel_wash", player);
         CloverSkills.endCue(player, "caster_heel_curl", player);
      }

      s.appliedSpeed = 1.0;
      s.activeWakeLeaf = null;
      s.activeWakeMove = null;
      s.washOpen = false;
      s.leafUntil = Long.MIN_VALUE;
      s.washUntil = Long.MIN_VALUE;
      s.hunted.clear();
   }

   private static CloverYunoCombat.FighterState state(LivingEntity entity) {
      CloverYunoCombat.FighterState s = STATES.computeIfAbsent(entity.getUUID(), ignored -> new CloverYunoCombat.FighterState(entity));
      s.entity = entity;
      return s;
   }

   @Nullable
   private static LivingEntity resolveEntity(MinecraftServer server, @Nullable LivingEntity cached, UUID id) {
      if (cached instanceof ServerPlayer) {
         return server.getPlayerList().getPlayer(id);
      } else {
         return cached != null && !cached.isRemoved() ? cached : null;
      }
   }

   private static YunoSkillRules.AllyCandidate toCandidate(LivingEntity ally) {
      return new YunoSkillRules.AllyCandidate(ally.getUUID().toString(), new double[]{ally.getX(), ally.getY(), ally.getZ()});
   }

   private static boolean clear(ServerLevel level, Vec3 from, LivingEntity victim) {
      return SpellClip.clear(level, from, victim.getBoundingBox().getCenter(), victim) || SpellClip.clear(level, from, victim.getEyePosition(), victim);
   }

   static String fmt(double v) {
      return String.format(Locale.ROOT, "%.5f", v);
   }

   public static void forget(LivingEntity entity) {
      CloverYunoCombat.FighterState removed = STATES.remove(entity.getUUID());
      if (removed != null) {
         clearCasterModifiersAndCues(removed);
      }

      for (CloverYunoCombat.FighterState state : STATES.values()) {
         CloverYunoCombat.HuntedMark mark = state.hunted.remove(entity.getUUID());
         if (mark != null && state.entity instanceof ServerPlayer owner) {
            CloverSkills.endCue(owner, "hunted_prey", entity);
         }
      }

      removeSpeedModifier(entity, SKILL_SPEED);
      CloverYunoCombat.AllyTailwind ally = ALLY_BUFFS.remove(entity.getUUID());
      if (ally != null && entity.level().getServer() != null) {
         endAllyTailwind(entity.level().getServer(), ally, entity, false);
      } else {
         removeSpeedModifier(entity, ALLY_TAILWIND);
      }

      MinecraftServer server = entity.level().getServer();
      if (server != null) {
         ALLY_BUFFS.values().removeIf(buff -> {
            if (!entity.getUUID().equals(buff.ownerId)) {
               return false;
            } else {
               endAllyTailwind(server, buff, buff.ally, false);
               return true;
            }
         });
      }
   }

   public static void resetForQa(LivingEntity entity) {
      forget(entity);
      UUID id = entity.getUUID();
      TORNADOES.removeIf(f -> f.caster.getUUID().equals(id));
      HAWKS.removeIf(f -> f.caster.getUUID().equals(id));
   }

   static void recordCrescentQaOutcome(ServerPlayer caster, @Nullable String convergenceKind, boolean horizonContact) {
      CloverYunoCombat.FighterState s = STATES.get(caster.getUUID());
      if (s != null) {
         s.qaConvergenceKind = convergenceKind;
         s.qaHorizonContact = s.qaHorizonContact || horizonContact;
      }
   }

   static void recordCrescentQaReturn(ServerPlayer caster) {
      CloverYunoCombat.FighterState s = STATES.get(caster.getUUID());
      if (s != null) {
         s.qaReturnLaunches++;
      }
   }

   static void recordCrescentQaHoning(ServerPlayer caster, double bonus) {
      CloverYunoCombat.FighterState s = STATES.get(caster.getUUID());
      if (s != null) {
         s.qaHoningBonus = Math.max(s.qaHoningBonus, bonus);
      }
   }

   public static CloverYunoCombat.QaMetrics qaMetrics(LivingEntity caster, @Nullable LivingEntity ally) {
      CloverYunoCombat.FighterState s = STATES.get(caster.getUUID());
      CloverYunoCombat.AllyTailwind ab = ally == null ? null : ALLY_BUFFS.get(ally.getUUID());
      long now = caster.level().getGameTime();
      boolean allyActive = ab != null && now < ab.until;
      double allyPeak = ab == null ? 1.0 : ab.qaPeakSpeed;
      if (s == null) {
         return new CloverYunoCombat.QaMetrics(1.0, 1.0, false, false, 0, 0, null, false, 0, 0, 0, 0.0, allyActive, allyPeak);
      } else {
         int hunted = (int)s.hunted.values().stream().filter(m -> now < m.until()).count();
         return new CloverYunoCombat.QaMetrics(
            s.qaPeakSpeed,
            s.appliedSpeed,
            now < s.tailUntil,
            now < s.yielding.armedUntil,
            s.qaYieldingTriggers,
            hunted,
            s.qaConvergenceKind,
            s.qaHorizonContact,
            s.qaReturnLaunches,
            s.qaFallingLandings,
            s.qaCompanionBoosts,
            s.qaHoningBonus,
            allyActive,
            allyPeak
         );
      }
   }

   public static void clear() {
      for (CloverYunoCombat.FighterState s : STATES.values()) {
         clearCasterModifiersAndCues(s);
      }

      for (CloverYunoCombat.AllyTailwind b : ALLY_BUFFS.values()) {
         if (b.ally != null) {
            removeSpeedModifier(b.ally, ALLY_TAILWIND);
         }
      }

      STATES.clear();
      ALLY_BUFFS.clear();
      TORNADOES.clear();
      HAWKS.clear();
   }

   private static void onDeath(LivingDeathEvent event) {
      if (!event.getEntity().level().isClientSide()) {
         forget(event.getEntity());
      }
   }

   private static void onLeaveLevel(EntityLeaveLevelEvent event) {
      if (!event.getLevel().isClientSide() && event.getEntity() instanceof LivingEntity living) {
         forget(living);
      }
   }

   private static void onChangedDimension(PlayerChangedDimensionEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         forget(player);
      }
   }

   private static void onLogout(PlayerLoggedOutEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         forget(player);
      }
   }

   private static void onServerStopped(ServerStoppedEvent event) {
      clear();
   }

   private static final class AllyTailwind {
      final UUID allyId;
      LivingEntity ally;
      UUID ownerId;
      LivingEntity ownerEntity;
      long until;
      double speedPct;
      YunoSkillRules.Resolved speedResolved;
      double appliedSpeed = 1.0;
      double qaPeakSpeed = 1.0;
      Vec3 prevPos;
      long lastWalkSample = Long.MIN_VALUE;
      boolean leafOpen;
      boolean washOpen;
      long washFrom;
      long leafUntil = Long.MIN_VALUE;
      long washUntil = Long.MIN_VALUE;
      double lastVelX;
      double lastVelZ;
      long lastCurlTick = Long.MIN_VALUE;

      AllyTailwind(LivingEntity ally, LivingEntity owner, long until, double speedPct) {
         this.allyId = ally.getUUID();
         this.ally = ally;
         this.ownerId = owner.getUUID();
         this.ownerEntity = owner;
         this.until = until;
         this.speedPct = speedPct;
         this.speedResolved = windwardResolved(speedPct);
         this.prevPos = ally.position();
      }

      private static YunoSkillRules.Resolved windwardResolved(double speedPct) {
         return new YunoSkillRules.Resolved(
            false,
            0.0,
            false,
            0,
            0.0,
            false,
            0,
            0,
            false,
            0,
            0.0,
            false,
            0,
            0.0,
            false,
            0.0,
            0.0,
            0,
            false,
            0.0,
            0,
            false,
            0,
            false,
            0,
            0.0,
            false,
            0.0,
            false,
            0.0,
            0.0,
            false,
            0,
            0.0,
            false,
            0.0,
            false,
            0.0,
            false,
            0.0,
            0.0,
            false,
            0,
            false,
            0,
            0.0,
            true,
            0.0,
            0,
            speedPct,
            false,
            0.0,
            0.0,
            false,
            100.0,
            100.0
         );
      }
   }

   private record Carried(double until, Vec3 feet, double[] curveAtCaptureLab, CloverTargetLift lift) {
   }

   private static final class FighterState {
      final UUID id;
      LivingEntity entity;
      String lastBook = "";
      Vec3 prevPos;
      long lastWalkSample = Long.MIN_VALUE;
      double appliedSpeed = 1.0;
      @Nullable
      String activeMove;
      long activeCastStart = Long.MIN_VALUE;
      YunoSkillRules.Resolved activeResolved = YunoSkillRules.Resolved.EMPTY;
      final Map<UUID, Long> tornadoHitAt = new HashMap<>();
      final CloverYunoCombat.YieldingBreeze yielding = new CloverYunoCombat.YieldingBreeze();
      int qaYieldingTriggers;
      @Nullable
      String qaConvergenceKind;
      boolean qaHorizonContact;
      int qaReturnLaunches;
      int qaFallingLandings;
      int qaCompanionBoosts;
      double qaHoningBonus;
      double qaPeakSpeed = 1.0;
      long tailUntil = Long.MIN_VALUE;
      double tailSpeedPct;
      final Map<UUID, CloverYunoCombat.HuntedMark> hunted = new HashMap<>();
      @Nullable
      String activeWakeLeaf;
      @Nullable
      String activeWakeMove;
      boolean washOpen;
      long washFrom;
      long leafUntil = Long.MIN_VALUE;
      long washUntil = Long.MIN_VALUE;
      double lastWakeVelX;
      double lastWakeVelZ;
      long lastCurlTick = Long.MIN_VALUE;

      FighterState(LivingEntity entity) {
         this.id = entity.getUUID();
         this.entity = entity;
         this.prevPos = entity.position();
      }

      boolean isIdle(long now) {
         return this.activeMove == null
            && now >= this.yielding.eligibleUntil
            && now >= this.yielding.armedUntil
            && now >= this.tailUntil
            && this.hunted.isEmpty()
            && this.tornadoHitAt.isEmpty()
            && this.activeWakeLeaf == null
            && !this.washOpen
            && this.appliedSpeed == 1.0;
      }
   }

   private static final class HawkFlight {
      final CloverMoveDef def;
      final CloverMoveMotion motion;
      final LivingEntity caster;
      final ServerLevel level;
      final MoveEnv env;
      final long start;
      final float scale;
      final boolean exact;
      final YunoSkillRules.Resolved resolved;
      final YunoSkillRules.CastState state = new YunoSkillRules.CastState();
      @Nullable
      final UUID aimedTargetId;
      final List<CloverYunoCombat.HawkShape> shapes = new ArrayList<>();
      final Set<UUID> hitVictims = new HashSet<>();
      final Set<UUID> hitProps = new HashSet<>();
      @Nullable
      final NpcSpellContacts.Cue sparContact;
      boolean soundedSparHit;
      int tick;

      HawkFlight(
         CloverMoveDef def,
         LivingEntity caster,
         ServerLevel level,
         MoveEnv env,
         long start,
         int tick,
         YunoSkillRules.Resolved resolved,
         @Nullable UUID aimedTargetId
      ) {
         this.def = def;
         this.motion = CloverMoveMotion.forMove(def);
         this.caster = caster;
         this.level = level;
         this.env = env;
         this.start = start;
         this.tick = tick;
         this.scale = (float)Combat.moveScale(caster);
         this.exact = env.core() != null && env.core().aimPoint();
         this.resolved = resolved;
         this.aimedTargetId = aimedTargetId;
         this.sparContact = NpcSpellContacts.forCast(Combat.claimOf(caster).kit(), def.id());
      }
   }

   private static final class HawkShape {
      final CombatTable.ShapeRow row;
      final double from;
      final double to;
      final CloverMoveMotion.Context context;
      final Map<CloverMimosaCombat.PlantKey, Integer> plants = new HashMap<>();
      boolean ended;

      HawkShape(CombatTable.ShapeRow row, double from, double to, CloverMoveMotion.Context context) {
         this.row = row;
         this.from = from;
         this.to = to;
         this.context = context;
      }
   }

   private record HuntedMark(LivingEntity victim, long until) {
   }

   public record QaMetrics(
      double peakSpeed,
      double currentSpeed,
      boolean tailActive,
      boolean yieldingArmed,
      int yieldingTriggers,
      int huntedMarks,
      @Nullable String convergenceKind,
      boolean horizonContact,
      int returnLaunches,
      int fallingLandings,
      int companionBoosts,
      double honingBonus,
      boolean allyTailwindActive,
      double allyPeakSpeed
   ) {
      public static final CloverYunoCombat.QaMetrics EMPTY = new CloverYunoCombat.QaMetrics(1.0, 1.0, false, false, 0, 0, null, false, 0, 0, 0, 0.0, false, 1.0);
   }

   private static final class TornadoFlight {
      final CloverMoveDef def;
      final LivingEntity caster;
      final ServerLevel level;
      final MoveEnv env;
      final long start;
      final float scale;
      final YunoSkillRules.Resolved resolved;
      final YunoSkillRules.CastState state = new YunoSkillRules.CastState();
      final CombatTable.ShapeRow row;
      final double from;
      final double to;
      final double radiusScale;
      final double liftScale;
      final Vec3 foot;
      final int rise;
      final int end;
      final int goneAt;
      @Nullable
      final NpcSpellContacts.Cue sparContact;
      final Map<CloverMimosaCombat.PlantKey, Integer> plants = new HashMap<>();
      final Map<UUID, Integer> lastHitTick = new HashMap<>();
      final Map<LivingEntity, CloverYunoCombat.Carried> lifted = new HashMap<>();
      final Set<LivingEntity> captured = new HashSet<>();
      final Set<LivingEntity> companions = new HashSet<>();
      boolean soundedSparHit;
      @Nullable
      LivingEntity landingTarget;
      boolean wasAirborne;
      boolean ended;
      int tick;

      TornadoFlight(
         CloverMoveDef def,
         LivingEntity caster,
         ServerLevel level,
         MoveEnv env,
         long start,
         int tick,
         CombatTable.ShapeRow row,
         double from,
         double to,
         YunoSkillRules.Resolved resolved,
         Vec3 foot
      ) {
         this.def = def;
         this.caster = caster;
         this.level = level;
         this.env = env;
         this.start = start;
         this.tick = tick;
         this.row = row;
         this.resolved = resolved;
         this.foot = foot;
         this.scale = (float)Combat.moveScale(caster);
         this.sparContact = NpcSpellContacts.forCast(Combat.claimOf(caster).kit(), def.id());
         this.state.suspended = CloverYunoCombat.suspended(caster);
         boolean present = !this.state.suspended;
         this.rise = YunoSkillRules.tornadoRise(resolved, present);
         this.end = YunoSkillRules.tornadoEnd(resolved, present);
         this.goneAt = YunoSkillRules.tornadoGoneAt(resolved, present);
         this.from = from - YunoSkillRules.tornadoEruptEarlier(resolved, present);
         this.to = to - YunoSkillRules.tornadoEruptEarlier(resolved, present) + YunoSkillRules.tornadoExtraTicks(resolved, present);
         YunoSkillRules.onTornadoErupt(this.state, resolved, new double[]{foot.x, foot.y, foot.z}, this.rise);
         this.radiusScale = this.state.radiusScale != null ? this.state.radiusScale : 1.0;
         this.liftScale = this.state.carryScale != null ? this.state.carryScale : 1.0;
      }
   }

   static final class YieldingBreeze {
      long eligibleUntil = Long.MIN_VALUE;
      long armedUntil = Long.MIN_VALUE;
      private int window;
      private double eligiblePct;
      private double armedPct;

      void erupt(long until, int window, double percent) {
         this.eligibleUntil = until;
         this.window = window;
         this.eligiblePct = percent;
      }

      void stepBack(long now) {
         if (now < this.eligibleUntil) {
            this.armedUntil = Math.max(this.armedUntil, now + this.window);
            this.armedPct = this.eligiblePct;
            this.eligibleUntil = Long.MIN_VALUE;
         }
      }

      double consume(long now) {
         if (now >= this.armedUntil) {
            return 0.0;
         } else {
            this.armedUntil = Long.MIN_VALUE;
            return this.armedPct;
         }
      }
   }
}
