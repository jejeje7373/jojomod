package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.aim.SpellClip;
import com.blockclover.combat.ai.KnightTrialRecovery;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.combat.clash.ClashIndex;
import com.blockclover.combat.clash.ClashRules;
import com.blockclover.combat.clash.ClashTraits;
import com.blockclover.encounter.FightGroups;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverNoelleKit;
import com.blockclover.magic.NoelleSkillRules;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverNoelleEventPayload;
import com.blockclover.network.SpellContactPayload;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.scaling.PartyLevel;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCue;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.EnemyProfile;
import com.blockclover.stats.XpAwards;
import com.blockclover.worldevent.EventBattle;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.common.Tags.EntityTypes;
import net.neoforged.neoforge.event.tick.EntityTickEvent.Pre;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class CloverNoelleCombat {
   static final ResourceKey<DamageType> DROWN = ResourceKey.create(Registries.DAMAGE_TYPE, BlockClover.id("water_drowning"));
   private static final Map<LivingEntity, CloverNoelleCombat.State> AFFECTED = new HashMap<>();
   private static final List<NoelleWaterball> BALLS = new ArrayList<>();
   private static final List<NoelleNest> DOMES = new ArrayList<>();
   private static final Map<LivingEntity, CloverNoelleCombat.BlockedBlow> BLOCKED_BLOWS = new HashMap<>();
   private static final NoelleStruckLedger STRUCK = new NoelleStruckLedger();
   private static final Identifier SPEED = BlockClover.id("water_movement");

   private CloverNoelleCombat() {
   }

   private static CloverNoelleCombat.State state(LivingEntity e) {
      return AFFECTED.computeIfAbsent(e, ignored -> new CloverNoelleCombat.State());
   }

   private static long now(LivingEntity e) {
      return e.level().getGameTime();
   }

   static boolean enemy(LivingEntity owner, LivingEntity e) {
      return e.isAlive() && !CloverLotusCombat.ally(owner, e) && Combat.canHarm(owner, e);
   }

   private static boolean friendlyShield(LivingEntity owner, LivingEntity target) {
      return !FightGroups.canInteract(owner, target)
         ? false
         : CloverLotusCombat.ally(owner, target) || owner instanceof Player p && p.getTeam() == null && target instanceof Player;
   }

   static boolean boss(LivingEntity target) {
      return target.is(EntityTypes.BOSSES)
         || target instanceof EnderDragon
         || target instanceof WitherBoss
         || KnightTrialRecovery.knight(Combat.kitOf(target))
         || target.hasData(CloverAttachments.ENEMY_PROFILE) && ((EnemyProfile)target.getData(CloverAttachments.ENEMY_PROFILE)).kind().equals("boss");
   }

   static SkillBuild castBuild(LivingEntity owner, long startTick) {
      if (owner instanceof ServerPlayer sp) {
         SkillBuild snap = CloverSkills.ofCast(sp, CloverSkills.castId(startTick));
         if (!snap.isEmpty()) {
            return snap;
         } else {
            CloverNoelleCombat.State s = AFFECTED.get(owner);
            return s != null && s.start == startTick && !s.castBuild.isEmpty() ? s.castBuild : CloverSkills.of(sp);
         }
      } else {
         return SkillBuild.EMPTY;
      }
   }

   public static Entity shieldTarget(LivingEntity owner, Vec3 aim) {
      Vec3 eye = owner.getEyePosition();
      Vec3 dir = aim.subtract(eye).normalize();
      if (owner instanceof ServerPlayer p) {
         Vec3[] ray = CloverAimServer.ray(p);
         if (ray != null) {
            eye = ray[0];
            dir = ray[1].subtract(eye).normalize();
         }
      }

      SkillBuild build = CloverSkills.of(owner);
      double baseRange = CloverNoelleKit.page("noelle_water_shield").range();
      double maxRange = NoelleSkillRules.shieldRange(baseRange, true, true, build);
      Vec3 end = eye.add(dir.scale(maxRange + eye.distanceTo(owner.position()) + 1.0));
      BlockHitResult wall = SpellClip.clip(owner.level(), eye, end, owner);
      if (wall.getType() != Type.MISS) {
         end = wall.getLocation();
      }

      AABB corridor = new AABB(eye, end).inflate(1.0);
      List<DrillProp> practice = owner instanceof ServerPlayer player ? QuestTargets.candidates(player, corridor) : List.of();
      EntityHitResult hit = ProjectileUtil.getEntityHitResult(
         owner,
         eye,
         end,
         corridor,
         e -> {
            if (!(e instanceof DrillProp prop)) {
               if (e instanceof LivingEntity target
                  && target != owner
                  && target.isAlive()
                  && !target.isSpectator()
                  && target.isPickable()
                  && SpellClip.sees(owner, target)) {
                  boolean ally = friendlyShield(owner, target);
                  if (!ally && !enemy(owner, target)) {
                     return false;
                  } else {
                     boolean injured = target.getHealth() < target.getMaxHealth() - 1.0E-4F;
                     boolean sameTeamAlly = CloverLotusCombat.ally(owner, target);
                     double allowed = NoelleSkillRules.shieldRange(baseRange, sameTeamAlly, injured, build);
                     return owner.position().distanceToSqr(target.position()) <= (allowed + 1.0E-9) * (allowed + 1.0E-9);
                  }
               } else {
                  return false;
               }
            } else {
               return practice.contains(prop) && prop.visibleFrom(owner) && prop.getBoundingBox().distanceToSqr(owner.position()) <= baseRange * baseRange;
            }
         },
         eye.distanceToSqr(end)
      );
      return (Entity)(hit == null ? owner : hit.getEntity());
   }

   public static Vec3 shieldPoint(Entity target) {
      return target instanceof DrillProp ? target.getBoundingBox().getCenter() : target.position();
   }

   public static void start(LivingEntity owner, String move, long start, Entity shieldTarget) {
      CloverNoelleKit.Page page = CloverNoelleKit.page(move);
      if (page != null) {
         CloverNoelleCombat.State s = state(owner);
         s.start = start;
         s.casting = page;
         s.castBuild = castBuild(owner, start);
         if (move.equals("noelle_sea_dragons_nest")) {
            s.nestGround = nestGround(owner);
         }

         if (move.equals("noelle_water_shield")) {
            s.shieldTarget = shieldTarget;
            s.enemyShield = !(shieldTarget instanceof LivingEntity body && friendlyShield(owner, body));
            s.shieldStart = start;
            s.shieldReadyTick = owner instanceof ServerPlayer sp ? start + CloverNoelleKit.cooldown(sp, "noelle_water_shield") : start + page.cooldown();
            s.ring = null;
            s.hostileCatchRadius = NoelleSkillRules.hostileCatchRadius(page.drown().radius(), s.castBuild);
            boolean farAlly = !s.enemyShield
               && shieldTarget instanceof LivingEntity bodyx
               && bodyx != owner
               && owner.position().distanceTo(bodyx.position()) > page.range() + 1.0E-9;
            s.extendedReach = farAlly;
            s.extendedReachFrom = farAlly ? owner.position() : null;
         }

         publish(owner, s);
      }
   }

   public static int waterballLead(LivingEntity owner, String move, long now) {
      CloverNoelleCombat.State s = AFFECTED.get(owner);
      if ("noelle_sea_dragons_waterball".equals(move) && s != null && owner instanceof ServerPlayer sp) {
         SkillBuild build = CloverSkills.of(sp);
         if (!NoelleSkillRules.isThreadReady(now, s.threadReadyTick, build)) {
            return 0;
         } else {
            s.threadReadyTick = -1000000000L;
            return NoelleSkillRules.waterballLeadTicks(true, build);
         }
      } else {
         return 0;
      }
   }

   public static Vec3 aim(LivingEntity owner, String move, Vec3 fallback) {
      CloverNoelleCombat.State s = AFFECTED.get(owner);
      if (move.equals("noelle_sea_dragons_nest") && s != null && s.nestGround != null) {
         return s.nestGround;
      } else if (move.equals("noelle_water_shield") && s != null && s.shieldTarget != null) {
         return s.ring == null ? shieldPoint(s.shieldTarget) : s.ring;
      } else {
         return fallback;
      }
   }

   public static void launch(LivingEntity owner, CastStartPayload lock) {
      if (lock.moveId().equals("noelle_sea_dragons_waterball")) {
         BALLS.add(new NoelleWaterball(owner, lock));
      }
   }

   public static Vec3 nestGround(LivingEntity owner) {
      Vec3 at = owner.position();
      if (!owner.level().isLoaded(owner.blockPosition())) {
         return null;
      } else {
         BlockHitResult floor = SpellClip.ground(owner.level(), at.add(0.0, 0.05, 0.0), at.subtract(0.0, 24.0, 0.0));
         return floor.getType() == Type.BLOCK ? floor.getLocation() : null;
      }
   }

   public static boolean cannotCast(LivingEntity e) {
      CloverNoelleCombat.State s = AFFECTED.get(e);
      return s != null && (s.drowning || s.nest != null);
   }

   public static boolean castingOrHoldingNest(LivingEntity owner) {
      CloverNoelleCombat.State state = AFFECTED.get(owner);
      return state != null && (state.casting != null || state.nest != null);
   }

   public static boolean holdingNest(LivingEntity e) {
      CloverNoelleCombat.State s = AFFECTED.get(e);
      return s != null && s.nest != null;
   }

   public static boolean drowning(LivingEntity e) {
      CloverNoelleCombat.State s = AFFECTED.get(e);
      return s != null && s.drowning;
   }

   static boolean isSecondDrop(LivingEntity owner, UUID targetId, long now, SkillBuild build) {
      CloverNoelleCombat.State s = AFFECTED.get(owner);
      return s != null && NoelleSkillRules.isSecondDrop(now, s.lastDirectTarget, s.lastDirectTick, targetId, build);
   }

   static void recordDirectHit(LivingEntity owner, UUID targetId, long now, SkillBuild build) {
      if (owner.isAlive() && !owner.isRemoved()) {
         CloverNoelleCombat.State s = state(owner);
         s.lastDirectTarget = targetId;
         s.lastDirectTick = now;
         s.threadReadyTick = now;
         if (NoelleSkillRules.active(build, "stand_behind_me")) {
            s.wardFoe = targetId;
            s.wardUntil = now + NoelleSkillRules.STAND_BEHIND_ME_WINDOW_TICKS;
         }
      }
   }

   static void clearDirectSequence(LivingEntity owner) {
      CloverNoelleCombat.State s = AFFECTED.get(owner);
      if (s != null) {
         s.lastDirectTarget = null;
         s.lastDirectTick = -1000000000L;
      }
   }

   static boolean isSoaked(LivingEntity target) {
      CloverNoelleCombat.State s = AFFECTED.get(target);
      return s != null && wet(s, now(target));
   }

   static void soakAtLeast(LivingEntity target, int ticks) {
      if (target.isAlive() && ticks > 0) {
         CloverNoelleCombat.State s = state(target);
         s.wetUntil = Math.max(s.wetUntil, now(target) + ticks);
         douse(target);
         publish(target, s);
      }
   }

   static boolean hurtTeammateRecently(LivingEntity owner, LivingEntity attacker, long now, SkillBuild build) {
      if (!NoelleSkillRules.active(build, "noble_retribution")) {
         return false;
      } else {
         Map<UUID, Long> victims = STRUCK.victimsOf(attacker.getUUID());
         if (!victims.isEmpty() && owner.level() instanceof ServerLevel level) {
            UUID var15 = owner.getUUID();

            for (Entry<UUID, Long> entry : victims.entrySet()) {
               UUID victimId = entry.getKey();
               long hitTick = entry.getValue();
               if (!victimId.equals(var15)
                  && now - hitTick <= NoelleSkillRules.NOBLE_RETRIBUTION_WINDOW_TICKS
                  && level.getEntity(victimId) instanceof LivingEntity living
                  && living != owner
                  && CloverLotusCombat.ally(owner, living)) {
                  return true;
               }
            }

            return false;
         } else {
            return false;
         }
      }
   }

   @Nullable
   static LivingEntity lastStruckTeammate(LivingEntity owner, LivingEntity foe, long now) {
      Map<UUID, Long> victims = STRUCK.victimsOf(foe.getUUID());
      if (!victims.isEmpty() && owner.level() instanceof ServerLevel level) {
         LivingEntity var15 = null;
         long bestTick = -1000000000L;

         for (Entry<UUID, Long> entry : victims.entrySet()) {
            long hitTick = entry.getValue();
            if (!entry.getKey().equals(owner.getUUID())
               && NoelleSkillRules.shelterEligible(now, hitTick)
               && hitTick > bestTick
               && level.getEntity(entry.getKey()) instanceof LivingEntity e
               && e != owner
               && e.isAlive()
               && !e.isSpectator()
               && CloverLotusCombat.ally(owner, e)) {
               var15 = e;
               bestTick = hitTick;
            }
         }

         return var15;
      } else {
         return null;
      }
   }

   static void applyShelteringSpray(LivingEntity owner, LivingEntity ally, long castStart, long now, SkillBuild build) {
      if (owner.isAlive() && !owner.isRemoved() && ally.isAlive() && !ally.isRemoved() && ally != owner) {
         CloverNoelleCombat.State as = state(ally);
         if (now >= as.sprayLockUntil) {
            double pool = NoelleSkillRules.shelterPool(build, ally.getHealth(), ally.getMaxHealth());
            if (!(pool <= 1.0E-9)) {
               boolean merciful = pool > NoelleSkillRules.SHELTERING_SPRAY_BARRIER_HP + 1.0E-9;
               as.sprayPool = pool;
               as.sprayMax = pool;
               as.sprayUntil = now + NoelleSkillRules.SHELTERING_SPRAY_DURATION_TICKS;
               as.sprayLockUntil = now + NoelleSkillRules.SHELTERING_SPRAY_ALLY_LOCKOUT_TICKS;
               as.sprayBy = owner;
               if (owner instanceof ServerPlayer sp) {
                  CloverSkills.endCue(sp, "shelter", ally);
                  CloverSkills.endCue(sp, "shelter_merciful", ally);
                  CloverSkills.cue(
                     sp,
                     merciful ? "shelter_merciful" : "shelter",
                     ally,
                     new SkillCue(
                        NoelleSkillRules.SHELTERING_SPRAY_DURATION_TICKS,
                        ally.position(),
                        ally.getYRot(),
                        false,
                        Map.of("move", "noelle_sea_dragons_waterball")
                     )
                  );
               }

               event(owner, ally, castStart, merciful ? "skill_shelter_merciful" : "skill_shelter", ally.position());
               if (NoelleSkillRules.active(build, "purifying_spray")) {
                  douse(ally);
                  clearAllOrdinarySlows(ally);
                  as.fireproofUntil = Math.max(as.fireproofUntil, now + NoelleSkillRules.PURIFYING_SPRAY_BURN_BLOCK_TICKS);
                  if (owner instanceof ServerPlayer sp) {
                     CloverSkills.cue(
                        sp, "purify", ally, new SkillCue(16, ally.position(), ally.getYRot(), false, Map.of("move", "noelle_sea_dragons_waterball"))
                     );
                  }

                  event(owner, ally, castStart, "skill_purify", ally.position());
               }

               publish(ally, as);
            }
         }
      }
   }

   public static void cleanseSlowsAndBurn(LivingEntity entity) {
      douse(entity);
      clearAllOrdinarySlows(entity);
   }

   private static void clearAllOrdinarySlows(LivingEntity entity) {
      entity.removeEffect(MobEffects.SLOWNESS);
      int magnaRem = CloverMagnaCombat.ordinarySlowRemaining(entity);
      if (magnaRem > 0) {
         CloverMagnaCombat.trimOrdinarySlow(entity, magnaRem);
      }

      int mimosaRem = CloverMimosaCombat.ordinarySlowRemaining(entity);
      if (mimosaRem > 0) {
         CloverMimosaCombat.trimOrdinarySlow(entity, mimosaRem);
      }

      int lotusRem = CloverLotusCombat.ordinarySlowRemaining(entity);
      if (lotusRem > 0) {
         CloverLotusCombat.trimOrdinarySlow(entity, lotusRem);
      }

      int noelleRem = ordinarySlowRemaining(entity);
      if (noelleRem > 0) {
         trimOrdinarySlow(entity, noelleRem);
      }

      int luckRem = CloverLuckCombat.ordinarySlowRemaining(entity);
      if (luckRem > 0) {
         CloverLuckCombat.trimOrdinarySlow(entity, luckRem);
      }

      int revchiRem = CloverRevchiCombat.ordinarySlowRemaining(entity);
      if (revchiRem > 0) {
         CloverRevchiCombat.trimOrdinarySlow(entity, revchiRem);
      }
   }

   public static float meleeIncoming(LivingEntity attacker, LivingEntity victim, float amount) {
      if (!(amount <= 0.0F) && attacker != null && victim != null && attacker != victim && victim.isAlive() && !CloverLotusCombat.ally(attacker, victim)) {
         long now = now(victim);
         UUID attackerId = attacker.getUUID();
         LivingEntity wardOwner = null;
         CloverNoelleCombat.State wardState = null;
         double saved = 0.0;
         CloverNoelleCombat.State selfState = AFFECTED.get(victim);
         if (selfState != null && attackerId.equals(selfState.wardFoe) && now < selfState.wardUntil) {
            double selfSaved = NoelleSkillRules.meleeWardSaved(
               amount, true, now, selfState.wardFoe, selfState.wardUntil, attackerId, true, false, CloverSkills.of(victim)
            );
            if (selfSaved > 0.0) {
               wardOwner = victim;
               wardState = selfState;
               saved = selfSaved;
            }
         }

         if (wardOwner == null) {
            for (Entry<LivingEntity, CloverNoelleCombat.State> entry : AFFECTED.entrySet()) {
               LivingEntity owner = entry.getKey();
               CloverNoelleCombat.State os = entry.getValue();
               if (owner != victim
                  && owner.isAlive()
                  && !owner.isRemoved()
                  && owner.level() == victim.level()
                  && attackerId.equals(os.wardFoe)
                  && now < os.wardUntil
                  && CloverLotusCombat.ally(owner, victim)) {
                  double allySaved = NoelleSkillRules.meleeWardSaved(
                     amount, true, now, os.wardFoe, os.wardUntil, attackerId, false, true, CloverSkills.of(owner)
                  );
                  if (allySaved > 0.0) {
                     wardOwner = owner;
                     wardState = os;
                     saved = allySaved;
                     break;
                  }
               }
            }
         }

         if (wardOwner != null && wardState != null && !(saved <= 0.0)) {
            wardState.wardFoe = null;
            wardState.wardUntil = -1000000000L;
            if (wardOwner instanceof ServerPlayer sp) {
               float yaw = NoelleSkillRules.bearingYaw(victim.getX(), victim.getZ(), attacker.getX(), attacker.getZ());
               CloverSkills.cue(sp, "stand_behind_me", victim, new SkillCue(12, victim.position(), yaw, false, Map.of("move", "noelle_sea_dragons_waterball")));
            }

            event(wardOwner, victim, now, "skill_stand_behind", victim.position());
            return (float)(amount - saved);
         } else {
            return amount;
         }
      } else {
         return amount;
      }
   }

   public static void settle(LivingEntity owner) {
      CloverNoelleCombat.State s = AFFECTED.get(owner);
      if (s != null && s.casting != null) {
         long age = now(owner) - s.start;
         CloverNoelleKit.Page page = s.casting;
         if (page.move().equals("noelle_sea_dragons_nest")) {
            Vec3 ground = nestGround(owner);
            if (ground != null) {
               s.nestGround = ground;
            }
         }

         if (page.move().equals("noelle_water_shield") && s.ring == null && age >= page.tellAt() && age < page.closeAt() && valid(owner, s.shieldTarget)) {
            s.ring = shieldPoint(s.shieldTarget);
            double catchRadius = s.hostileCatchRadius > 0.0 ? s.hostileCatchRadius : page.drown().radius();
            int tellTicks = (int)(page.closeAt() - age);
            if (s.enemyShield) {
               Tells.show(owner, TellShape.circle(s.ring, catchRadius), tellTicks);
               if (owner instanceof ServerPlayer sp) {
                  boolean royal = NoelleSkillRules.active(s.castBuild, "royal_promise");
                  CloverSkills.cue(
                     sp,
                     royal ? "tell_royal" : "tell_base",
                     s.shieldTarget,
                     new SkillCue(
                        tellTicks,
                        s.ring,
                        0.0F,
                        false,
                        Map.of(
                           "move",
                           "noelle_water_shield",
                           "fixed",
                           "true",
                           "visibleTo",
                           "observers",
                           "radius",
                           String.valueOf(catchRadius),
                           "baseRadius",
                           String.valueOf(page.drown().radius())
                        )
                     )
                  );
               }
            }

            event(owner, s.shieldTarget, s.start, s.enemyShield ? "drown_windup" : "shield_windup", s.ring);
         }

         if (age >= page.lands()) {
            s.casting = null;
            if (page.move().equals("noelle_water_shield")) {
               closeShield(owner, s);
            } else if (page.move().equals("noelle_sea_dragons_nest") && s.nestGround != null) {
               s.nest = new NoelleNest(owner, s.nestGround, s.start, s.start + page.lands());
               DOMES.add(s.nest);
            }

            publish(owner, s);
         }
      }
   }

   private static boolean valid(LivingEntity owner, Entity target) {
      return target != null && target.isAlive() && !target.isRemoved() && FightGroups.canInteract(owner, target);
   }

   private static void closeShield(LivingEntity owner, CloverNoelleCombat.State caster) {
      CloverNoelleKit.Page m = CloverNoelleKit.page("noelle_water_shield");
      double catchRadius = caster.hostileCatchRadius > 0.0 ? caster.hostileCatchRadius : m.drown().radius();
      if (owner instanceof ServerPlayer sp && caster.enemyShield) {
         CloverSkills.endCue(sp, "tell_base", caster.shieldTarget);
         CloverSkills.endCue(sp, "tell_royal", caster.shieldTarget);
      }

      if (caster.shieldTarget instanceof DrillProp prop && owner instanceof ServerPlayer player) {
         boolean touched = valid(owner, prop)
            && caster.ring != null
            && prop.visibleFrom(player)
            && Math.abs(shieldPoint(prop).y - caster.ring.y) <= 2.5
            && HitShapes.disc(caster.ring, catchRadius, prop.getBoundingBox())
            && QuestTargets.onSpellContact(player, prop);
         event(owner, prop, caster.start, touched ? "drown_hold" : "shield_miss", shieldPoint(prop));
      } else {
         LivingEntity target = (LivingEntity)caster.shieldTarget;
         if (valid(owner, target)
            && (
               !caster.enemyShield
                  || enemy(owner, target)
                     && caster.ring != null
                     && !(CloverMagnaCombat.flat(target.position(), caster.ring) > catchRadius + 1.0E-9)
                     && !(Math.abs(target.getY() - caster.ring.y) > 2.5)
            )) {
            long now = now(target);
            CloverNoelleCombat.State s = state(target);
            if (!caster.enemyShield) {
               if (!friendlyShield(owner, target)) {
                  return;
               }

               SkillBuild build = caster.castBuild;
               double bonus = NoelleSkillRules.shieldPoolBonus(target.getMaxHealth(), m.ally().pool(), build) * PartyLevel.bonusStrength(owner);
               double pool = target.getMaxHealth() * m.ally().pool() + bonus;
               int shieldTicks = NoelleSkillRules.friendlyShieldTicks(m.ally().ticks(), build);
               if (s.protector instanceof ServerPlayer prevSp) {
                  CloverSkills.endCue(prevSp, "royal_crest", target);
                  CloverSkills.endCue(prevSp, "shield_hit", target);
               }

               s.pool = Math.max(s.shieldUntil > now ? s.pool : 0.0, pool);
               s.maxPool = Math.max(s.shieldUntil > now ? s.maxPool : 0.0, pool);
               s.shieldUntil = now + shieldTicks;
               s.protectStart = caster.start;
               s.protector = owner;
               s.shieldBuild = build;
               s.shieldBonus = bonus;
               if (owner instanceof ServerPlayer sp) {
                  if (bonus > 0.0) {
                     CloverSkills.cue(
                        sp, "royal_crest", target, new SkillCue(shieldTicks, target.position(), 0.0F, false, Map.of("move", "noelle_water_shield"))
                     );
                  }

                  if (caster.extendedReach && caster.extendedReachFrom != null) {
                     float reachYaw = NoelleSkillRules.bearingYaw(target.getX(), target.getZ(), caster.extendedReachFrom.x, caster.extendedReachFrom.z);
                     CloverSkills.cue(
                        sp,
                        "chosen_ward",
                        target,
                        new SkillCue(Math.min(12, shieldTicks), target.position(), reachYaw, false, Map.of("move", "noelle_water_shield"))
                     );
                  }
               }
            } else {
               StunRules.Clock clock = CombatState.of(target).clock;
               if (boss(target) || HitStun.armoured(target)) {
                  addSlow(target, s, m.drown().ticks());
                  s.wetUntil = Math.max(s.wetUntil, now + m.drown().ticks());
                  douse(target);
                  publish(target, s);
                  event(owner, target, caster.start, "shield_miss", target.position());
                  return;
               }

               if (!StunRules.bind(clock, now, m.drown().ticks(), CloverNoelleKit.bind().maxTicks(), CloverNoelleKit.bind().immune())) {
                  event(owner, target, caster.start, "shield_miss", target.position());
                  return;
               }

               s.drowning = true;
               s.drownStart = caster.start;
               s.captor = owner;
               s.immuneUntil = clock.bindFreeUntil;
               s.nextDamage = now + m.drown().every();
               stunned(target);
               CloverCastService.cancel(target);
               Tells.interrupt(target);
            }

            douse(target);
            publish(target, s);
            event(owner, target, caster.start, caster.enemyShield ? "drown_hold" : "shield_hold", target.position());
         } else {
            event(owner, target, caster.start, "shield_miss", caster.ring != null ? caster.ring : owner.position());
         }
      }
   }

   private static void addSlow(LivingEntity e, CloverNoelleCombat.State s, int duration) {
      long now = now(e);
      int ticks = CloverMagnaCombat.slowDuration(e, duration);
      if (ticks > 0) {
         s.slowUntil = Math.max(s.slowUntil, now + ticks);
      }
   }

   static void stunned(LivingEntity owner) {
      CloverNoelleCombat.State s = AFFECTED.get(owner);
      if (s != null && s.nest != null && CloverNoelleKit.stunDropsNest()) {
         endNest(s.nest, "stunned");
      }
   }

   public static void cancel(LivingEntity owner) {
      CloverNoelleCombat.State s = AFFECTED.get(owner);
      if (s != null) {
         if (owner instanceof ServerPlayer sp && s.shieldStart == s.start && s.enemyShield && s.shieldTarget != null) {
            CloverSkills.endCue(sp, "tell_base", s.shieldTarget);
            CloverSkills.endCue(sp, "tell_royal", s.shieldTarget);
         }

         s.casting = null;
         s.plant = null;
         if (s.nest != null && CloverNoelleKit.stunDropsNest()) {
            endNest(s.nest, "stunned");
         }

         if (s.shieldStart == s.start) {
            s.shieldTarget = null;
            s.shieldStart = -1L;
            s.enemyShield = false;
            s.ring = null;
            s.extendedReach = false;
            s.extendedReachFrom = null;
         }

         Tells.drop(owner);
         publish(owner, s);
      }
   }

   static boolean press(ServerPlayer target) {
      CloverNoelleCombat.State s = AFFECTED.get(target);
      if (s != null && s.drowning) {
         long now = now(target);
         StunRules.Clock c = CombatState.of(target).clock;
         if (StunRules.press(c, now, CloverNoelleKit.bind().pressCut(), CloverNoelleKit.bind().pressGap(), CloverNoelleKit.bind().immune())) {
            c.bindUntil = Math.max(now + 1L, c.bindUntil);
            s.immuneUntil = c.bindFreeUntil = c.bindUntil + CloverNoelleKit.bind().immune();
            publish(target, s);
         }

         return true;
      } else {
         return false;
      }
   }

   static void soak(LivingEntity target) {
      soak(target, CloverNoelleKit.soak().ticks());
   }

   static void soak(LivingEntity target, int ticks) {
      if (target.isAlive() && ticks > 0) {
         CloverNoelleCombat.State s = state(target);
         s.wetUntil = Math.max(s.wetUntil, now(target) + ticks);
         douse(target);
         publish(target, s);
      }
   }

   private static void douse(LivingEntity e) {
      if (e.isOnFire()) {
         e.clearFire();
      }

      CloverMagnaCombat.spendBurn(e);
   }

   static boolean blocksBurn(LivingEntity e) {
      CloverNoelleCombat.State s = AFFECTED.get(e);
      if (s == null) {
         return false;
      } else {
         long now = now(e);
         return wet(s, now) || s.blockedBurnAt == now || s.fireproofUntil > now;
      }
   }

   private static boolean wet(CloverNoelleCombat.State s, long now) {
      return s.wetUntil > now || s.wading || s.shieldUntil > now && s.pool > 0.0 || s.drowning;
   }

   static float elemental(LivingEntity target, boolean fire, boolean lightning, float amount) {
      CloverNoelleCombat.State s = AFFECTED.get(target);
      if (s != null && wet(s, now(target)) && (fire || lightning)) {
         if (fire) {
            s.blockedBurnAt = now(target);
         }

         s.wetUntil = 0L;
         publish(target, s);
         return lightning ? (float)(amount * (1.0 + CloverNoelleKit.soak().lightning())) : amount;
      } else {
         return amount;
      }
   }

   static float absorb(LivingEntity target, float amount) {
      return absorb(target, null, amount);
   }

   public static float absorb(LivingEntity target, @Nullable DamageSource source, float amount) {
      long now = now(target);
      LivingEntity attacker = source != null && source.getEntity() instanceof LivingEntity living ? living : null;
      if (amount > 0.0F && attacker != null && attacker != target && CloverSkills.enabled() && !CloverLotusCombat.ally(attacker, target)) {
         STRUCK.record(attacker.getUUID(), target.getUUID(), now);
      }

      CloverNoelleCombat.State s = AFFECTED.get(target);
      if (s != null && !(amount <= 0.0F)) {
         boolean hasShield = s.pool > 1.0E-9 && now < s.shieldUntil;
         boolean hasSpray = s.sprayPool > 1.0E-9 && now < s.sprayUntil;
         if (!hasShield && !hasSpray) {
            s.halfKnockAt = -1L;
            return amount;
         } else {
            boolean hostileBreak = attacker != null && attacker != target && enemy(target, attacker);
            if (!hasSpray || hasShield && !(s.sprayPool > s.pool + 1.0E-9)) {
               if (!PartyLevel.allowsSupport(s.protector, target, source == null ? null : source.getEntity())) {
                  return amount;
               } else {
                  if (s.protector != null && (PartyLevel.bonusStrength(s.protector) < 1.0 || PartyLevel.bonusStrength(target) < 1.0)) {
                     double base = target.getMaxHealth() * CloverNoelleKit.page("noelle_water_shield").ally().pool();
                     double full = NoelleSkillRules.shieldPool(target.getMaxHealth(), CloverNoelleKit.page("noelle_water_shield").ally().pool(), s.shieldBuild);
                     double projected = PartyLevel.projectBonus(s.protector, base, full);
                     if (s.maxPool > projected && s.maxPool > 0.0) {
                        s.pool = s.pool * (projected / s.maxPool);
                        s.maxPool = projected;
                        s.shieldBonus = projected - base;
                     }
                  }

                  double taken = Math.min(s.pool, (double)amount);
                  if (source != null && source.getEntity() != null) {
                     EventBattle.supported(s.protector, target, source.getEntity(), taken);
                     XpAwards.absorbed(s.protector, target, source.getEntity(), taken);
                  }

                  s.pool -= taken;
                  s.halfKnockAt = now;
                  double share = s.maxPool > 1.0E-9 ? Math.max(0.0, s.pool / s.maxPool) : 0.0;
                  int leftTicks = (int)Math.max(0L, s.shieldUntil - now);
                  if (s.protector instanceof ServerPlayer sp && valid(target, sp) && leftTicks > 0 && s.pool > 1.0E-6) {
                     float hitYaw = attacker != null
                        ? NoelleSkillRules.bearingYaw(target.getX(), target.getZ(), attacker.getX(), attacker.getZ())
                        : target.getYRot();
                     CloverSkills.cue(
                        sp,
                        "shield_hit",
                        target,
                        new SkillCue(Math.min(10, leftTicks), target.position(), hitYaw, false, Map.of("move", "noelle_water_shield"))
                     );
                  }

                  String hitAudio = share < 0.35 ? "skill_shield_worn" : "skill_shield_hit";
                  if (!s.shieldBuild.isEmpty()) {
                     LivingEntity audioOwner = valid(target, s.protector) ? s.protector : target;
                     event(audioOwner, target, s.protectStart, hitAudio, target.position());
                  }

                  if (hasSpray) {
                     s.sprayPool = Math.max(0.0, s.sprayPool - taken);
                     if (s.sprayPool <= 1.0E-9) {
                        s.sprayPool = 0.0;
                        s.sprayUntil = now;
                        if (s.sprayBy instanceof ServerPlayer sp && valid(target, sp)) {
                           CloverSkills.endCue(sp, "shelter", target);
                           CloverSkills.endCue(sp, "shelter_merciful", target);
                        }
                     }
                  }

                  if (s.pool <= 1.0E-6) {
                     endBubble(target, s, false, hostileBreak, attacker);
                  } else {
                     publish(target, s);
                  }

                  return (float)(amount - taken);
               }
            } else if (!PartyLevel.allowsSupport(s.sprayBy, target, attacker)) {
               return amount;
            } else {
               double takenx = Math.min(s.sprayPool, (double)amount);
               if (attacker != null && s.sprayBy != null) {
                  EventBattle.supported(s.sprayBy, target, attacker, takenx);
                  XpAwards.absorbed(s.sprayBy, target, attacker, takenx);
               }

               s.sprayPool -= takenx;
               if (s.sprayBy instanceof ServerPlayer sp && valid(target, sp)) {
                  float hitYaw = attacker != null
                     ? NoelleSkillRules.bearingYaw(target.getX(), target.getZ(), attacker.getX(), attacker.getZ())
                     : target.getYRot();
                  CloverSkills.cue(sp, "spray_hit", target, new SkillCue(10, target.position(), hitYaw, false, Map.of("move", "noelle_sea_dragons_waterball")));
                  if (s.sprayPool <= 1.0E-9) {
                     CloverSkills.endCue(sp, "shelter", target);
                     CloverSkills.endCue(sp, "shelter_merciful", target);
                  }
               }

               if (s.sprayPool <= 1.0E-9) {
                  s.sprayPool = 0.0;
                  s.sprayUntil = now;
               }

               LivingEntity audioOwner = valid(target, s.sprayBy) ? s.sprayBy : target;
               event(audioOwner, target, now, "skill_spray_hit", target.position());
               if (hasShield) {
                  s.pool = Math.max(0.0, s.pool - takenx);
                  if (s.pool <= 1.0E-6) {
                     endBubble(target, s, false, hostileBreak, attacker);
                  } else {
                     publish(target, s);
                  }
               }

               return (float)(amount - takenx);
            }
         }
      } else {
         return amount;
      }
   }

   public static double knockScalePure(LivingEntity e) {
      return computeKnockScale(e, false);
   }

   static double knockScale(LivingEntity e) {
      return computeKnockScale(e, true);
   }

   public static double knockScale(LivingEntity e, double intoX, double intoZ) {
      return computeKnockScale(e, true);
   }

   private static double computeKnockScale(LivingEntity e, boolean consume) {
      CloverNoelleCombat.State s = AFFECTED.get(e);
      if (s == null) {
         return 1.0;
      } else {
         long now = now(e);
         boolean absorbedNow = s.halfKnockAt == now;
         boolean shieldedHit = s.pool > 0.0 && s.shieldUntil > now || absorbedNow;
         if (!shieldedHit) {
            return 1.0;
         } else {
            double scale = CloverNoelleKit.page("noelle_water_shield").ally().knock();
            if (consume && absorbedNow && s.pool <= 1.0E-6) {
               s.halfKnockAt = -1L;
            }

            return scale;
         }
      }
   }

   private static void endBubble(LivingEntity target, CloverNoelleCombat.State s, boolean drown, boolean hostileBreak, @Nullable LivingEntity attacker) {
      long now = now(target);
      LivingEntity owner = drown ? s.captor : s.protector;
      long start = drown ? s.drownStart : s.protectStart;
      SkillBuild endedShieldBuild = s.shieldBuild;
      double remainingPool = s.pool;
      if (!drown && owner instanceof ServerPlayer sp) {
         CloverSkills.endCue(sp, "royal_crest", target);
         CloverSkills.endCue(sp, "shield_hit", target);
      }

      if (drown) {
         s.drowning = false;
         s.captor = null;
         s.drownStart = -1L;
         StunRules.Clock c = CombatState.of(target).clock;
         c.bindUntil = now;
         s.immuneUntil = c.bindFreeUntil = now + CloverNoelleKit.bind().immune();
      } else {
         s.pool = s.maxPool = 0.0;
         s.protector = null;
         s.protectStart = -1L;
         s.shieldUntil = 0L;
         s.shieldBuild = SkillBuild.EMPTY;
         s.shieldBonus = 0.0;
         double stillHeal = NoelleSkillRules.stillWatersHeal(remainingPool, !hostileBreak && target.isAlive(), endedShieldBuild);
         if (stillHeal > 1.0E-9 && PartyLevel.allowsSupport(owner, target, null)) {
            double payable = MimosaRules.payableHeal(stillHeal, target.getHealth(), target.getMaxHealth(), Double.POSITIVE_INFINITY);
            float before = target.getHealth();
            if (payable > 0.0) {
               target.heal((float)payable);
            }

            float gained = Math.max(0.0F, target.getHealth() - before);
            if (gained > 0.0F) {
               if (owner != null) {
                  XpAwards.healed(owner, target, gained);
                  EventBattle.supported(owner, target, null, gained);
               }

               if (owner instanceof ServerPlayer sp && valid(target, sp)) {
                  CloverSkills.cue(sp, "still_waters", target, new SkillCue(21, target.position(), 0.0F, false, Map.of("move", "noelle_water_shield")));
               }

               LivingEntity audioOwner = valid(target, owner) ? owner : target;
               event(audioOwner, target, start, "skill_still_waters", target.position());
            }
         }

         int cutTicks = NoelleSkillRules.graceRenewedCutTicks(hostileBreak && target.isAlive(), endedShieldBuild);
         if (cutTicks > 0 && owner instanceof ServerPlayer sp && !sp.isRemoved()) {
            CloverNoelleCombat.State ownerState = AFFECTED.get(sp);
            if (ownerState != null && ownerState.shieldReadyTick > now) {
               ownerState.shieldReadyTick = Math.max(now, ownerState.shieldReadyTick - cutTicks);
               int left = (int)Math.max(0L, ownerState.shieldReadyTick - now);
               if (left > 0) {
                  sp.getCooldowns().addCooldown(BlockClover.id("noelle_water_shield"), left);
               } else {
                  sp.getCooldowns().removeCooldown(BlockClover.id("noelle_water_shield"));
               }
            }
         }
      }

      publish(target, s);
      LivingEntity source = valid(target, owner) ? owner : target;
      if (!drown || source == owner) {
         burst(source, target.position(), CloverNoelleKit.page("noelle_water_shield").burst(), 0.0, drown ? null : target);
      }

      event(source, target, start, drown ? "drown_burst" : "shield_burst", target.position());
   }

   private static void burst(LivingEntity owner, Vec3 at, CloverNoelleKit.Burst rule, double wall, LivingEntity protectedAlly) {
      ServerLevel level = (ServerLevel)owner.level();
      double radius = rule.radius() + wall + 1.0;

      for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius), ex -> ex != protectedAlly && enemy(owner, ex))) {
         if (!(Math.abs(CloverMagnaCombat.flat(at, e.position()) - wall) > rule.radius() + e.getBbWidth() / 2.0F) && CloverMagnaCombat.visible(owner, at, e)) {
            soak(e);
            CloverMagnaCombat.push(e, e.position().subtract(at), rule.push(), rule.pushTicks());
         }
      }

      CloverMagnaCombat.douse(owner, null, at, rule.radius(), wall);
   }

   static void sendPrivateEvent(ServerPlayer recipient, LivingEntity owner, Entity target, long start, String kind, Vec3 at) {
      CloverNoelleEventPayload packet = new CloverNoelleEventPayload(owner.getId(), target == null ? -1 : target.getId(), start, now(owner), kind, at);
      PacketDistributor.sendToPlayer(recipient, packet, new CustomPacketPayload[0]);
   }

   static void event(LivingEntity owner, Entity target, long start, String kind, Vec3 at) {
      CloverNoelleEventPayload packet = new CloverNoelleEventPayload(owner.getId(), target == null ? -1 : target.getId(), start, now(owner), kind, at);
      if (target != null && target != owner && owner.level() == target.level()) {
         ChunkMap chunks = ((ServerLevel)owner.level()).getChunkSource().chunkMap;
         HashSet<ServerPlayer> recipients = new HashSet<>(chunks.getPlayersWatching(owner));
         recipients.addAll(chunks.getPlayersWatching(target));
         if (owner instanceof ServerPlayer p) {
            recipients.add(p);
         }

         if (target instanceof ServerPlayer p) {
            recipients.add(p);
         }

         recipients.forEach(px -> PacketDistributor.sendToPlayer(px, packet, new CustomPacketPayload[0]));
      } else {
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(owner, packet, new CustomPacketPayload[0]);
      }

      if (kind.endsWith("_burst") || kind.equals("waterball_impact") || kind.equals("shield_miss")) {
         ArrayDeque<CloverNoelleEventPayload> recent = state(owner).recent;
         if (recent.size() >= 12) {
            recent.removeFirst();
         }

         recent.addLast(packet);
      }
   }

   public static void track(ServerPlayer tracker, LivingEntity owner) {
      CloverNoelleCombat.State s = AFFECTED.get(owner);
      if (s != null) {
         for (CloverNoelleEventPayload packet : s.recent) {
            if (now(owner) - packet.tick() < 48L) {
               PacketDistributor.sendToPlayer(tracker, packet, new CustomPacketPayload[0]);
            }
         }
      }

      if (s != null && s.casting != null && s.casting.move().equals("noelle_water_shield") && s.ring != null && valid(owner, s.shieldTarget)) {
         PacketDistributor.sendToPlayer(
            tracker,
            new CloverNoelleEventPayload(
               owner.getId(), s.shieldTarget.getId(), s.start, s.start + s.casting.tellAt(), s.enemyShield ? "drown_windup" : "shield_windup", s.ring
            ),
            new CustomPacketPayload[0]
         );
      }
   }

   private static void endNest(NoelleNest dome, String reason) {
      if (DOMES.remove(dome)) {
         LivingEntity owner = dome.owner;
         CloverNoelleCombat.State s = AFFECTED.get(owner);
         if (s != null && s.nest == dome) {
            s.nest = null;
            if (reason.equals("dropped") && owner instanceof ServerPlayer p) {
               int left = (int)Math.max(
                  0L, dome.start + Math.round(CloverNoelleKit.cooldown(p, "noelle_sea_dragons_nest") * CloverNoelleKit.nestDropCooldown()) - now(owner)
               );
               if (left > 0) {
                  p.getCooldowns().addCooldown(BlockClover.id("noelle_sea_dragons_nest"), left);
               } else {
                  p.getCooldowns().removeCooldown(BlockClover.id("noelle_sea_dragons_nest"));
               }
            }

            publish(owner, s);
            if (owner.isAlive() && !owner.isRemoved()) {
               burst(owner, dome.centre, CloverNoelleKit.page("noelle_sea_dragons_nest").burst(), dome.radius, null);
               event(owner, owner, dome.start, "nest_burst", dome.centre);
            }
         }
      }
   }

   static Vec3 intercept(LivingEntity attacker, Vec3 from, Vec3 to, String kind) {
      return intercept(attacker, from, to, kind, null);
   }

   static Vec3 intercept(LivingEntity attacker, Vec3 from, Vec3 to, String kind, ClashContacts.Key piece) {
      return intercept(attacker, attacker.level(), from, to, kind, null, piece);
   }

   static ClashRules.BarrierHit spend(LivingEntity attacker, String kind, ClashContacts.Key piece, String barrier, double pool, double max) {
      String move = piece == null ? null : piece.move();
      boolean traits = attacker != null && move != null && ClashTraits.get().pieces().containsKey(move);
      ClashRules.BarrierHit hit = ClashContacts.spend(
         ClashTraits.get(),
         traits ? move : null,
         attacker == null ? new ClashRules.Caster(1.0, 1.0) : ClashIndex.caster(attacker, CloverMagnaCombat.power(attacker)),
         barrier,
         ClashContacts.share(CloverNoelleKit.page("noelle_sea_dragons_nest").cost().get(kind), CloverNoelleKit.page("noelle_sea_dragons_nest").hitPoints()),
         pool,
         max,
         traits ? ClashIndex.repeat(attacker, piece) : 1.0
      );
      if (traits) {
         ClashIndex.mark(attacker, piece);
      }

      return hit;
   }

   static void barrierContact(
      ServerLevel level, LivingEntity attacker, ClashContacts.Key piece, ClashContacts.Key barrier, Vec3 at, boolean broken, double left
   ) {
      ClashIndex.contact(
         level,
         broken ? SpellContactPayload.Kind.BARRIER_BREAK : SpellContactPayload.Kind.BARRIER_HIT,
         piece != null ? piece : new ClashContacts.Key(attacker == null ? -1 : attacker.getId(), "", 0L, 0),
         barrier,
         at,
         left
      );
   }

   static boolean blockDamage(LivingEntity attacker, LivingEntity victim, String kind) {
      if (DOMES.isEmpty() && BLOCKED_BLOWS.isEmpty()) {
         return false;
      } else {
         Vec3 from = "noelle_sea_dragons_waterball".equals(Combat.currentMove) && Combat.current != null && Combat.current.from() != null
            ? Combat.current.from()
            : attacker.getEyePosition();
         Vec3 to = victim.getBoundingBox().getCenter();
         String attack = Combat.currentMove.isEmpty() ? kind : Combat.currentMove;
         CloverNoelleCombat.BlockedBlow previous = BLOCKED_BLOWS.get(attacker);
         return previous != null
               && previous.tick() == now(attacker)
               && previous.castStart() == Combat.currentCastStart
               && previous.attack().equals(attack)
               && Double.isFinite(NoelleNest.entry(from, to, previous.wall.centre, previous.wall.radius))
               && PartyLevel.allowsSupport(previous.wall.owner, victim, attacker)
            ? true
            : intercept(attacker, attacker.level(), from, to, kind, attack, null, victim) != null;
      }
   }

   private static Vec3 intercept(LivingEntity attacker, Level level, Vec3 from, Vec3 to, String kind, String attack, ClashContacts.Key piece) {
      return intercept(attacker, level, from, to, kind, attack, piece, null);
   }

   private static Vec3 intercept(
      LivingEntity attacker, Level level, Vec3 from, Vec3 to, String kind, String attack, ClashContacts.Key piece, @Nullable LivingEntity victim
   ) {
      NoelleNest first = null;
      double best = Double.POSITIVE_INFINITY;

      for (NoelleNest dome : DOMES) {
         if (level == dome.level && (attacker == null || FightGroups.canInteract(dome.owner, attacker) && !CloverLotusCombat.ally(dome.owner, attacker))) {
            double t = NoelleNest.entry(from, to, dome.centre, dome.radius);
            if (t < best && !dome.open(from.lerp(to, t), now(dome.owner))) {
               boolean allowed = victim != null ? PartyLevel.allowsSupport(dome.owner, victim, attacker) : PartyLevel.allowsBarrier(dome.owner, attacker);
               if (allowed) {
                  best = t;
                  first = dome;
               }
            }
         }
      }

      if (attack == null && !"melee".equals(kind) && CloverHeathCombat.hasWalls()) {
         Vec3 ice = CloverHeathCombat.interceptBefore(attacker, level, from, to, best, kind, piece);
         if (ice != null) {
            return ice;
         }
      }

      if (first == null) {
         return null;
      } else {
         Vec3 at = from.lerp(to, best);
         ClashRules.BarrierHit hit = spend(attacker, kind, piece, "noelle_sea_dragons_nest", first.pool, first.max);
         first.pool = hit.pool();
         event(first.owner, attacker, first.start, "nest_hit", at);
         barrierContact(
            first.level,
            attacker,
            piece,
            new ClashContacts.Key(first.owner.getId(), "noelle_sea_dragons_nest", first.start, 0),
            at,
            hit.broken(),
            first.pool / first.max
         );
         if (hit.broken()) {
            endNest(first, "broken");
            return null;
         } else {
            if (attack != null) {
               BLOCKED_BLOWS.put(attacker, new CloverNoelleCombat.BlockedBlow(now(attacker), Combat.currentCastStart, attack, first));
            }

            publish(first.owner, state(first.owner));
            return at;
         }
      }
   }

   static List<NoelleNest> nests(LivingEntity caster) {
      if (DOMES.isEmpty()) {
         return List.of();
      } else {
         ArrayList<NoelleNest> out = new ArrayList<>();

         for (NoelleNest dome : DOMES) {
            if (dome.level == caster.level() && ClashIndex.hostile(caster, dome.owner)) {
               out.add(dome);
            }
         }

         return out;
      }
   }

   static ClashRules.NestHit wave(NoelleNest dome, LivingEntity caster, ClashContacts.Key wave, Vec3 at) {
      ClashRules.NestHit hit = ClashRules.waveHitsNest(
         ClashTraits.get(), new ClashRules.Cast(wave.move(), ClashIndex.caster(caster, CloverMagnaCombat.power(caster))), dome.pool
      );
      dome.pool = hit.hit().pool();
      long now = now(dome.owner);
      if (hit.breach() != null) {
         dome.breach = new ClashRules.Breach(new double[]{at.x, at.y, at.z}, now, hit.breach().width(), hit.breach().ticks());
      }

      ClashContacts.Key key = new ClashContacts.Key(dome.owner.getId(), "noelle_sea_dragons_nest", dome.start, 0);
      if (hit.breach() != null) {
         ClashIndex.contact(dome.level, SpellContactPayload.Kind.BREACH, wave, key, at, dome.pool / dome.max);
      } else {
         barrierContact(dome.level, caster, wave, key, at, hit.hit().broken(), dome.pool / dome.max);
      }

      event(dome.owner, caster, dome.start, "nest_hit", at);
      if (hit.hit().broken()) {
         endNest(dome, "broken");
      } else {
         publish(dome.owner, state(dome.owner));
      }

      return hit;
   }

   static boolean strikeWall(ServerPlayer player) {
      if (!DOMES.isEmpty() && HitStun.canAct(player)) {
         Vec3[] ray = CloverAimServer.ray(player);
         Vec3 a = ray == null ? player.getEyePosition() : ray[0];
         Vec3 dir = ray == null ? player.getLookAngle() : ray[1].subtract(a).normalize();
         Vec3 b = a.add(dir.scale(player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE)));
         BlockHitResult terrain = SpellClip.clip(player.level(), a, b, player);
         if (terrain.getType() != Type.MISS) {
            b = terrain.getLocation();
         }

         EntityHitResult body = ProjectileUtil.getEntityHitResult(
            player, a, b, new AABB(a, b).inflate(1.0), e -> e instanceof LivingEntity living && enemy(player, living) && e.isPickable(), a.distanceToSqr(b)
         );
         return body != null ? false : intercept(player, a, b, "melee") != null;
      } else {
         return false;
      }
   }

   static void projectileTick(Pre event) {
      if ((!DOMES.isEmpty() || CloverHeathCombat.hasWalls()) && event.getEntity() instanceof Projectile p && !p.level().isClientSide() && !p.isRemoved()) {
         Vec3 from = p.position();
         Vec3 to = from.add(p.getDeltaMovement());
         if (!(p.getDeltaMovement().lengthSqr() < 1.0E-6)) {
            boolean near = DOMES.stream()
               .anyMatch(n -> n.level == p.level() && Double.isFinite(NoelleNest.entry(from, from.add(p.getDeltaMovement()), n.centre, n.radius)));
            LivingEntity shooter = p.getOwner() instanceof LivingEntity l ? l : null;
            if (near || CloverHeathCombat.nearWall(shooter, p.level(), from, to)) {
               BlockHitResult terrain = SpellClip.clip(p.level(), from, to, p);
               if (terrain.getType() != Type.MISS) {
                  to = terrain.getLocation();
               }

               EntityHitResult first = ProjectileUtil.getEntityHitResult(
                  p, from, to, new AABB(from, to).inflate(1.0), e -> e != p.getOwner() && e.isPickable() && !e.isSpectator(), from.distanceToSqr(to)
               );
               if (first != null) {
                  to = first.getLocation();
               }

               if (intercept(shooter, p.level(), from, to, shooter != null && boss(shooter) ? "heavy" : "light", null, null) != null) {
                  p.discard();
                  event.setCanceled(true);
               }
            }
         }
      }
   }

   static void tick() {
      BLOCKED_BLOWS.entrySet()
         .removeIf(ex -> ((CloverNoelleCombat.BlockedBlow)ex.getValue()).tick() < now((LivingEntity)ex.getKey()) || ((LivingEntity)ex.getKey()).isRemoved());

      for (NoelleWaterball ball : List.copyOf(BALLS)) {
         if (ball.tick()) {
            BALLS.remove(ball);
         }
      }

      HashSet<LivingEntity> waders = new HashSet<>();

      for (NoelleNest dome : List.copyOf(DOMES)) {
         LivingEntity owner = dome.owner;
         if (!owner.isAlive() || owner.isRemoved() || owner.level() != dome.level) {
            forget(owner);
         } else if (owner.isShiftKeyDown()) {
            endNest(dome, "dropped");
         } else if (now(owner) >= dome.until) {
            endNest(dome, "expired");
         } else if (owner instanceof ServerPlayer p && !p.isCreative() && !CloverMana.upkeep(p, CloverNoelleKit.page("noelle_sea_dragons_nest").drain() / 20.0)
            )
          {
            endNest(dome, "mana");
         } else {
            CloverStats.recordSpell(owner);
            AABB box = new AABB(dome.centre, dome.centre).inflate(dome.radius + 1.0);

            for (LivingEntity e : dome.level.getEntitiesOfClass(LivingEntity.class, box, ex -> enemy(owner, ex))) {
               if (Math.abs(e.position().distanceTo(dome.centre) - dome.radius) <= CloverNoelleKit.page("noelle_sea_dragons_nest").wall() / 2.0
                  && e.getY() >= dome.centre.y - 0.5
                  && !dome.open(e.position(), now(owner))) {
                  waders.add(e);
                  state(e);
               }
            }
         }
      }

      for (Entry<LivingEntity, CloverNoelleCombat.State> item : List.copyOf(AFFECTED.entrySet())) {
         LivingEntity ex = item.getKey();
         CloverNoelleCombat.State s = item.getValue();
         if (ex.isAlive() && !ex.isRemoved()) {
            settle(ex);
            long now = now(ex);

            while (!s.recent.isEmpty() && now - s.recent.getFirst().tick() >= 48L) {
               s.recent.removeFirst();
            }

            if (s.pool > 0.0 && (now >= s.shieldUntil || s.protector != null && !valid(ex, s.protector))) {
               endBubble(ex, s, false, false, null);
            }

            if (s.sprayPool > 0.0 && (now >= s.sprayUntil || s.sprayBy != null && !valid(ex, s.sprayBy))) {
               s.sprayPool = 0.0;
               if (s.sprayBy instanceof ServerPlayer sp && valid(ex, sp)) {
                  CloverSkills.endCue(sp, "shelter", ex);
                  CloverSkills.endCue(sp, "shelter_merciful", ex);
               }

               s.sprayBy = null;
            }

            if (s.drowning) {
               tickDrown(ex, s);
            }

            if (ex.isAlive() && AFFECTED.containsKey(ex)) {
               boolean wading = waders.contains(ex);
               if (wading != s.wading) {
                  s.wading = wading;
                  s.wetUntil = Math.max(s.wetUntil, now + CloverNoelleKit.soak().ticks());
               }

               if (wet(s, now) || s.fireproofUntil > now) {
                  douse(ex);
               }

               if (s.shieldTarget != null && (s.shieldTarget.isRemoved() || now >= s.shieldStart + CloverNoelleKit.page("noelle_water_shield").beat("end"))) {
                  s.shieldTarget = null;
                  s.ring = null;
                  s.shieldStart = -1L;
                  s.enemyShield = false;
               }

               publish(ex, s);
               boolean hasSkillState = s.wardUntil > now
                  || s.sprayPool > 1.0E-9
                  || s.sprayLockUntil > now
                  || s.fireproofUntil > now
                  || s.shieldReadyTick > now
                  || s.lastDirectTick != -1000000000L && now - s.lastDirectTick <= NoelleSkillRules.A_SECOND_DROP_WINDOW_TICKS
                  || s.threadReadyTick != -1000000000L && now - s.threadReadyTick <= NoelleSkillRules.THREAD_THE_SPRAY_WINDOW_TICKS;
               if (CloverNoelleStatus.of(ex).equals(CloverNoelleStatus.NONE)
                  && s.casting == null
                  && s.recent.isEmpty()
                  && s.halfKnockAt < now
                  && !hasSkillState) {
                  AFFECTED.remove(ex, s);
               }
            }
         } else {
            forget(ex);
         }
      }
   }

   private static void tickDrown(LivingEntity target, CloverNoelleCombat.State s) {
      long now = now(target);
      StunRules.Clock c = CombatState.of(target).clock;
      if (now >= s.nextDamage && now <= c.bindUntil && valid(target, s.captor)) {
         s.nextDamage = s.nextDamage + CloverNoelleKit.page("noelle_water_shield").drown().every();
         ServerLevel level = (ServerLevel)target.level();
         DamageSource damage = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DROWN), s.captor, s.captor);
         int immunity = target.invulnerableTime;
         target.invulnerableTime = 0;

         try {
            target.hurtServer(level, damage, (float)CloverNoelleKit.page("noelle_water_shield").drown().damage());
         } finally {
            target.invulnerableTime = immunity;
         }
      }

      if (target.isAlive()) {
         if (now < c.bindUntil && valid(target, s.captor)) {
            if (SpellCancel.used()) {
               Vec3 centre = target.getBoundingBox().getCenter();
               ClashContacts.Key key = new ClashContacts.Key(s.captor.getId(), "noelle_water_shield", s.drownStart, 0);
               if (SpellCancel.field(s.captor, key, centre, centre, target.getBbWidth() / 2.0F + 0.35, false, true) != null) {
                  endBubble(target, s, true, false, null);
               }
            }
         } else {
            endBubble(target, s, true, false, null);
         }
      }
   }

   private static void publish(LivingEntity e, CloverNoelleCombat.State s) {
      long now = now(e);
      boolean inWalkWindow = false;
      double cast;
      if (s.nest != null) {
         cast = CloverNoelleKit.page("noelle_sea_dragons_nest").held().factor();
      } else if (s.casting == null) {
         cast = 1.0;
      } else {
         long age = now - s.start;
         double baseCast = s.casting.speed(age);
         inWalkWindow = "noelle_sea_dragons_waterball".equals(s.casting.move()) && NoelleSkillRules.isInWalkWindow(s.casting, age);
         cast = inWalkWindow ? NoelleSkillRules.waterballWalkFactor(baseCast, s.castBuild) : baseCast;
      }

      double slow = s.drowning
         ? CloverNoelleKit.page("noelle_water_shield").drown().slow()
         : Math.max(
            s.slowUntil > now ? CloverNoelleKit.page("noelle_water_shield").drown().bossSlow() : 0.0,
            s.wading ? CloverNoelleKit.page("noelle_sea_dragons_nest").wade() : 0.0
         );
      double speed = cast;
      if (slow > 0.0) {
         double fire = CloverMagnaStatus.of(e).slowed() ? CloverMagnaKit.slow().amount() : 0.0;
         double smoke = CloverLotusStatus.of(e).slowUntil() > now ? CloverLotusKit.page("lotus_degenerate_kings_smoke_prison").slow() : 0.0;
         double plant = CloverMimosaStatus.of(e).slowUntil() > now ? CloverMimosaKit.page("mimosa_flower_of_truth").slow() : 0.0;
         speed = cast * ((1.0 - Math.max(slow, Math.max(plant, Math.max(fire, smoke)))) / ((1.0 - fire) * (1.0 - smoke) * (1.0 - plant)));
      }

      s.prevPos = e.position();
      if (speed != s.applied) {
         AttributeInstance attr = e.getAttribute(Attributes.MOVEMENT_SPEED);
         if (attr != null) {
            if (speed == 1.0) {
               attr.removeModifier(SPEED);
            } else {
               attr.addOrUpdateTransientModifier(new AttributeModifier(SPEED, speed - 1.0, Operation.ADD_MULTIPLIED_TOTAL));
            }
         }

         s.applied = speed;
      }

      if (cast < 1.0 || inWalkWindow || slow > 0.0) {
         e.setSprinting(false);
      }

      if (cast < 1.0 || inWalkWindow || s.drowning) {
         e.setJumping(false);
      }

      if (cast == 0.0) {
         if (s.plant == null) {
            s.plant = e.position();
         }

         CloverMagnaCombat.hold(e, s.plant, 0.0);
      } else {
         s.plant = null;
      }

      NoelleNest n = s.nest;
      CloverNoelleStatus view = new CloverNoelleStatus(
         wet(s, now),
         (float)s.pool,
         s.pool > 0.0 ? s.shieldUntil : 0L,
         s.drowning ? CombatState.of(e).clock.bindUntil : 0L,
         s.immuneUntil > now ? s.immuneUntil : 0L,
         n == null ? 0 : n.hp(),
         n == null ? 0L : n.until,
         n == null ? Vec3.ZERO : n.centre,
         (float)cast,
         slow > 0.0,
         s.shieldTarget == null ? -1 : s.shieldTarget.getId(),
         s.enemyShield,
         s.shieldStart,
         n == null ? -1L : n.start,
         s.drowning ? s.drownStart : s.protectStart,
         s.drowning ? s.captor.getId() : (s.protector == null ? -1 : s.protector.getId()),
         s.wetUntil > now ? s.wetUntil : 0L,
         s.slowUntil > now ? s.slowUntil : 0L,
         (float)s.maxPool
      );
      if (!view.equals(CloverNoelleStatus.of(e))) {
         e.setData(CloverAttachments.NOELLE_STATUS, view);
      }
   }

   private static boolean otherKitsFree(LivingEntity e) {
      return CloverMagnaStatus.of(e).castSpeed() >= 1.0F
         && CloverLotusStatus.of(e).castSpeed() >= 1.0F
         && CloverMimosaStatus.of(e).castSpeed() >= 1.0F
         && CloverSekkeStatus.of(e).castSpeed() >= 1.0F
         && CloverHeathStatus.of(e).castSpeed() >= 1.0F
         && CloverMarsStatus.of(e).speed() >= 1.0F;
   }

   static int ordinarySlowRemaining(LivingEntity e) {
      CloverNoelleCombat.State s = AFFECTED.get(e);
      return s == null ? 0 : (int)Math.max(0L, s.slowUntil - now(e));
   }

   static void trimOrdinarySlow(LivingEntity e, int trimTicks) {
      if (trimTicks > 0) {
         CloverNoelleCombat.State s = AFFECTED.get(e);
         if (s != null) {
            long now = now(e);
            if (s.slowUntil > now) {
               s.slowUntil = Math.max(now, s.slowUntil - trimTicks);
               if (s.slowUntil <= now) {
                  s.slowUntil = 0L;
               }

               publish(e, s);
            }
         }
      }
   }

   static void forget(LivingEntity e) {
      CloverNoelleCombat.State s = AFFECTED.remove(e);
      if (s != null) {
         if (e instanceof ServerPlayer sp) {
            CloverSkills.endCue(sp, "reservoir", sp);
            CloverSkills.endCue(sp, "drench_crown", sp);
            CloverSkills.endCue(sp, "stand_behind_me", sp);
            if (s.shieldTarget != null) {
               CloverSkills.endCue(sp, "tell_base", s.shieldTarget);
               CloverSkills.endCue(sp, "tell_royal", s.shieldTarget);
               CloverSkills.endCue(sp, "chosen_ward", s.shieldTarget);
            }
         }

         if (s.protector instanceof ServerPlayer spx) {
            CloverSkills.endCue(spx, "royal_crest", e);
            CloverSkills.endCue(spx, "shield_hit", e);
            CloverSkills.endCue(spx, "chosen_ward", e);
            CloverSkills.endCue(spx, "still_waters", e);
         }

         if (s.sprayBy instanceof ServerPlayer spx) {
            CloverSkills.endCue(spx, "shelter", e);
            CloverSkills.endCue(spx, "shelter_merciful", e);
            CloverSkills.endCue(spx, "spray_hit", e);
            CloverSkills.endCue(spx, "purify", e);
         }

         STRUCK.forget(e.getUUID());
         if (s.nest != null) {
            DOMES.remove(s.nest);
         }

         AttributeInstance speed = e.getAttribute(Attributes.MOVEMENT_SPEED);
         if (speed != null) {
            speed.removeModifier(SPEED);
         }

         if (!CloverNoelleStatus.of(e).equals(CloverNoelleStatus.NONE)) {
            e.setData(CloverAttachments.NOELLE_STATUS, CloverNoelleStatus.NONE);
         }
      }
   }

   public static CloverNoelleCombat.QaState qaState(@Nullable LivingEntity e) {
      if (e == null) {
         return CloverNoelleCombat.QaState.EMPTY;
      } else {
         long now = now(e);
         CloverNoelleCombat.State s = AFFECTED.get(e);
         CloverNoelleStatus st = CloverNoelleStatus.of(e);
         return s == null
            ? new CloverNoelleCombat.QaState(
               st.castSpeed(),
               1.0,
               st.shieldPool(),
               st.shieldMax(),
               Math.max(0L, st.shieldUntil() - now),
               st.drownUntil() > now,
               Math.max(0L, st.soakUntil() - now),
               0.0F,
               0L,
               0L,
               false,
               -1000000000L,
               0L,
               1.0,
               false,
               0.0
            )
            : new CloverNoelleCombat.QaState(
               st.castSpeed(),
               s.applied,
               (float)s.pool,
               (float)s.maxPool,
               s.pool > 0.0 ? Math.max(0L, s.shieldUntil - now) : 0L,
               s.drowning,
               Math.max(0L, s.wetUntil - now),
               (float)(s.sprayUntil > now ? s.sprayPool : 0.0),
               s.sprayPool > 0.0 ? Math.max(0L, s.sprayUntil - now) : 0L,
               Math.max(0L, s.fireproofUntil - now),
               s.wardFoe != null && s.wardUntil > now,
               s.lastDirectTick,
               Math.max(0L, s.shieldReadyTick - now),
               knockScalePure(e),
               s.extendedReach,
               s.hostileCatchRadius
            );
      }
   }

   public static void resetForQa(@Nullable LivingEntity e) {
      if (e != null && Boolean.getBoolean("blockclover.clientAudit")) {
         for (int i = BALLS.size() - 1; i >= 0; i--) {
            if (BALLS.get(i).ownedBy(e)) {
               BALLS.remove(i).abort();
            }
         }

         DOMES.removeIf(d -> d.owner == e);
         BLOCKED_BLOWS.remove(e);
         forget(e);
         if (e instanceof ServerPlayer sp) {
            for (String page : CloverNoelleKit.PAGES) {
               sp.getCooldowns().removeCooldown(BlockClover.id(page));
            }

            CloverItems.GRIMOIRE_COOLDOWN.ifPresent(g -> sp.getCooldowns().removeCooldown(g));
         }
      }
   }

   public static void primeDirectHitForQa(ServerPlayer owner, LivingEntity target, long atTick) {
      if (Boolean.getBoolean("blockclover.clientAudit")) {
         CloverNoelleCombat.State s = state(owner);
         s.lastDirectTarget = target.getUUID();
         s.lastDirectTick = atTick;
         s.threadReadyTick = atTick;
      }
   }

   public static void soakForQa(LivingEntity target, int ticks) {
      if (Boolean.getBoolean("blockclover.clientAudit")) {
         soak(target, ticks);
      }
   }

   static void clear() {
      BALLS.clear();
      DOMES.clear();
      AFFECTED.clear();
      BLOCKED_BLOWS.clear();
      STRUCK.clear();
   }

   private record BlockedBlow(long tick, long castStart, String attack, NoelleNest wall) {
   }

   public record QaState(
      float castSpeed,
      double appliedSpeed,
      float shieldPool,
      float shieldMax,
      long shieldLeft,
      boolean drowning,
      long soakLeft,
      float sprayPool,
      long sprayLeft,
      long fireproofLeft,
      boolean wardActive,
      long lastDirectTick,
      long shieldCooldownLeft,
      double knockScalePure,
      boolean extendedReach,
      double hostileCatchRadius
   ) {
      public static final CloverNoelleCombat.QaState EMPTY = new CloverNoelleCombat.QaState(
         1.0F, 1.0, 0.0F, 0.0F, 0L, false, 0L, 0.0F, 0L, 0L, false, -1000000000L, 0L, 1.0, false, 0.0
      );
   }

   private static final class State {
      CloverNoelleKit.Page casting;
      long start;
      long shieldUntil;
      long nextDamage;
      long wetUntil;
      long slowUntil;
      long immuneUntil;
      long protectStart = -1L;
      long drownStart = -1L;
      long blockedBurnAt = -1L;
      long halfKnockAt = -1L;
      long shieldStart = -1L;
      Entity shieldTarget;
      LivingEntity protector;
      LivingEntity captor;
      Vec3 ring;
      Vec3 plant;
      Vec3 nestGround;
      Vec3 prevPos;
      final ArrayDeque<CloverNoelleEventPayload> recent = new ArrayDeque<>();
      boolean enemyShield;
      boolean drowning;
      boolean wading;
      double pool;
      double maxPool;
      double applied = 1.0;
      NoelleNest nest;
      SkillBuild castBuild = SkillBuild.EMPTY;
      SkillBuild shieldBuild = SkillBuild.EMPTY;
      double shieldBonus;
      boolean extendedReach;
      @Nullable
      Vec3 extendedReachFrom;
      double hostileCatchRadius;
      long shieldReadyTick = -1000000000L;
      @Nullable
      UUID lastDirectTarget;
      long lastDirectTick = -1000000000L;
      long threadReadyTick = -1000000000L;
      @Nullable
      UUID wardFoe;
      long wardUntil = -1000000000L;
      double sprayPool;
      double sprayMax;
      long sprayUntil = -1000000000L;
      long sprayLockUntil = -1000000000L;
      long fireproofUntil = -1000000000L;
      @Nullable
      LivingEntity sprayBy;
   }
}
