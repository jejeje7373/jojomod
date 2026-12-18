package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.aim.SpellClip;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.combat.clash.ClashIndex;
import com.blockclover.combat.clash.ClashTraits;
import com.blockclover.encounter.FightGroups;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.magic.LotusSkillRules;
import com.blockclover.network.CastAimPayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CastTrackingPayload;
import com.blockclover.network.CloverLotusEventPayload;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.scaling.PartyLevel;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCue;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.EnemyProfile;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags.EntityTypes;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent.Pre;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class CloverLotusCombat {
   public static final ResourceKey<DamageType> SMOKE = ResourceKey.create(Registries.DAMAGE_TYPE, BlockClover.id("lotus_smoke"));
   public static final int FREE_EXPIRED = 1;
   public static final int FREE_STRUGGLE = 2;
   public static final int FREE_CANCEL = 4;
   public static final int FREE_OWNER = 5;
   private static final Identifier SPEED = BlockClover.id("lotus_movement");
   private static final Identifier SKILL_SPEED = BlockClover.id("lotus_skill_speed");
   private static final Identifier BIND_SPEED = BlockClover.id("lotus_bind_speed");
   private static final Identifier BIND_KNOCKBACK = BlockClover.id("lotus_bind_knockback");
   private static final List<CloverLotusCombat.Cast> CASTS = new ArrayList<>();
   private static final List<LotusField> FIELDS = new ArrayList<>();
   private static final List<CloverLotusCombat.Cast> VISIBLE = new ArrayList<>();
   private static final Map<LivingEntity, CloverLotusCombat.State> STATES = new HashMap<>();
   private static boolean damageBusRegistered;
   @Nullable
   private static DamageSource lastReducedSource;
   private static long lastReducedTick = Long.MIN_VALUE;
   private static int lastReducedVictim = -1;

   private static void ensureDamageBus() {
      if (!damageBusRegistered) {
         damageBusRegistered = true;
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, CloverLotusCombat::onIncomingPre);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CloverLotusCombat::onDamagePre);
         NeoForge.EVENT_BUS.addListener(CloverLotusCombat::onPlayerTickPre);
      }
   }

   private static void onIncomingPre(LivingIncomingDamageEvent event) {
      LivingEntity victim = event.getEntity();
      if (!victim.level().isClientSide() && !STATES.isEmpty()) {
         CloverLotusCombat.State vs = STATES.get(victim);
         LivingEntity attacker = event.getSource().getEntity() instanceof LivingEntity a ? a : null;
         CloverLotusCombat.State as = attacker == null ? null : STATES.get(attacker);
         if (vs != null && (vs.backWard != null || vs.palmWard != null) || as != null && !as.coughs.isEmpty()) {
            CombatState cs = CombatState.peek(victim);
            state(victim).preHitGuardedBlows = cs == null ? 0L : cs.guardedBlows;
         }
      }
   }

   private static void onPlayerTickPre(Pre event) {
      if (event.getEntity() instanceof ServerPlayer sp && !sp.level().isClientSide() && !STATES.isEmpty()) {
         CloverLotusCombat.State s = STATES.get(sp);
         if (s != null && s.crosswind != null) {
            applySkillSpeed(sp, s, now(sp), s.casting == null ? 1.0 : s.casting.page.speed(now(sp) - s.casting.start, s.casting.leaves));
         }
      }
   }

   private static void onDamagePre(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre event) {
      LivingEntity victim = event.getEntity();
      float damage = event.getNewDamage();
      if (!(damage <= 0.0F) && !victim.level().isClientSide()) {
         DamageSource source = event.getSource();
         if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (source.getEntity() instanceof LivingEntity attacker && attacker != victim) {
               float adjusted = reduceDirect(attacker, victim, source, damage);
               if (adjusted != damage) {
                  event.setNewDamage(adjusted);
               }
            }
         }
      }
   }

   private CloverLotusCombat() {
   }

   private static CloverLotusCombat.State state(LivingEntity e) {
      return STATES.computeIfAbsent(e, ignored -> new CloverLotusCombat.State());
   }

   private static long now(LivingEntity e) {
      return e.level().getGameTime();
   }

   private static void event(CloverLotusCombat.Cast c, String event, LivingEntity target, Vec3 point, int value) {
      CloverLotusEventPayload payload = new CloverLotusEventPayload(
         c.owner.getId(), c.page.move(), c.start, event, target == null ? -1 : target.getId(), point, value, now(c.owner)
      );
      if ("tell".equals(event) || "steer".equals(event)) {
         c.outcomes.removeIf(o -> "tell".equals(o.event()) || "steer".equals(o.event()));
      }

      c.outcomes.add(payload);
      CloverLotusEventPayload.send(c.owner, c.page.move(), c.start, event, target, point, value);
   }

   public static void track(ServerPlayer tracker, LivingEntity owner, long primaryStart, boolean primary) {
      for (CloverLotusCombat.Cast c : VISIBLE) {
         if (c.owner == owner && now(owner) <= c.visualEnd && c.opening != null && c.start == primaryStart == primary) {
            if (c.start != primaryStart) {
               PacketDistributor.sendToPlayer(tracker, new CastTrackingPayload(c.opening), new CustomPacketPayload[0]);
               if (c.locked != null) {
                  PacketDistributor.sendToPlayer(tracker, c.locked, new CustomPacketPayload[0]);
               }
            }

            for (CloverLotusEventPayload outcome : c.outcomes) {
               PacketDistributor.sendToPlayer(tracker, outcome, new CustomPacketPayload[0]);
            }
         }
      }
   }

   public static void locked(LivingEntity e, CastAimPayload lock) {
      CloverLotusCombat.Cast c = cast(e, lock.startTick());
      if (c != null) {
         c.locked = lock;
      }
   }

   public static boolean ally(LivingEntity a, LivingEntity b) {
      return !FightGroups.canInteract(a, b) ? false : a == b || a.isAlliedTo(b) || Objects.equals(Combat.creditOf(a), Combat.creditOf(b));
   }

   private static boolean enemy(LivingEntity a, LivingEntity b) {
      return b.isAlive() && !ally(a, b) && Combat.canHarm(a, b);
   }

   private static boolean boss(LivingEntity e) {
      return e.is(EntityTypes.BOSSES)
         || e instanceof EnderDragon
         || e instanceof WitherBoss
         || e.hasData(CloverAttachments.ENEMY_PROFILE) && "boss".equals(((EnemyProfile)e.getData(CloverAttachments.ENEMY_PROFILE)).kind());
   }

   public static boolean riding(LivingEntity e) {
      CloverLotusCombat.State s = STATES.get(e);
      return s != null && s.riding != null;
   }

   public static boolean busy(LivingEntity e) {
      CloverLotusCombat.State s = STATES.get(e);
      return s != null && (s.riding != null || s.casting != null && now(e) - s.casting.start < s.casting.page.busyTo());
   }

   public static boolean canTarget(LivingEntity viewer, LivingEntity target) {
      if (!FightGroups.canInteract(viewer, target)) {
         return false;
      } else if (ally(viewer, target)) {
         return true;
      } else {
         CloverLotusCombat.State s = STATES.get(target);
         if (s != null && s.cloak != null && PartyLevel.allowsSupport(s.cloak.owner, target, viewer)) {
            return false;
         } else if (FIELDS.isEmpty()) {
            return true;
         } else {
            for (LotusField f : FIELDS) {
               if (f.dome()
                  && f.closed(now(viewer))
                  && f.cast.level == viewer.level()
                  && !ally(f.cast.owner, viewer)
                  && FightGroups.canInteract(f.cast.owner, viewer)
                  && Double.isFinite(f.crossing(viewer.getEyePosition(), target.getEyePosition(), now(viewer)))
                  && PartyLevel.allowsSupport(f.cast.owner, target, viewer)) {
                  return false;
               }
            }

            return true;
         }
      }
   }

   public static double weakness(LivingEntity f) {
      CloverLotusCombat.State s = STATES.get(f);
      return s != null && s.exposure.stacks != 0
         ? Math.min(CloverLotusKit.exposure().weaken() * s.exposure.stacks, boss(f) ? CloverLotusKit.exposure().bossCap() : 1.0)
         : 0.0;
   }

   public static void action(LivingEntity e) {
      CloverLotusCombat.State s = STATES.get(e);
      if (s == null) {
         if (CASTS.isEmpty()) {
            return;
         }

         boolean closing = CASTS.stream()
            .anyMatch(
               c -> c.level == e.level()
                  && c.page.move().equals("lotus_hermits_thick_smoke")
                  && c.start + c.page.commit() == now(e)
                  && ally(c.owner, e)
                  && e.distanceToSqr(c.owner) <= c.page.radius() * c.page.radius()
            );
         if (!closing) {
            return;
         }

         s = state(e);
      }

      s.lastAction = now(e);
      reveal(e, s);
      releaseDome(e);
   }

   public static void swing(LivingEntity e) {
      if (!busy(e) && HitStun.canAct(e)) {
         if (e instanceof ServerPlayer player) {
            CloverNoelleCombat.strikeWall(player);
         }

         if (e instanceof ServerPlayer p && !FIELDS.isEmpty()) {
            double damage = Math.max(1.0, p.getAttributeValue(Attributes.ATTACK_DAMAGE));
            if (p.getMainHandItem().isEmpty() || p.getMainHandItem().getItem() instanceof CloverGrimoireItem) {
               damage += CombatTable.get().unarmedBonus();
            }

            strikeWall(p, damage);
         }

         action(e);
      }
   }

   public static boolean releaseDome(LivingEntity e) {
      CloverLotusCombat.State s = STATES.get(e);
      if (s != null
         && s.casting != null
         && s.casting.page.move().equals("lotus_degenerate_kings_smoke_prison")
         && now(e) >= s.casting.start + s.casting.page.commit()) {
         finish(s.casting, "endField");
         return true;
      } else {
         return false;
      }
   }

   public static Vec3 heading(LivingEntity e, Vec3 aim) {
      Vec3 d = aim.subtract(e.position()).multiply(1.0, 0.0, 1.0);
      if (d.horizontalDistanceSqr() < 1.0E-8) {
         d = Vec3.directionFromRotation(0.0F, e.getYRot());
      }

      return d.normalize();
   }

   public static boolean routeSafe(LivingEntity e, Vec3 aim) {
      return !e.isPassenger() && e.onGround() && new LotusCart(e, now(e), e.position(), heading(e, aim)).routeSafe();
   }

   public static void start(LivingEntity e, CastStartPayload opening, Supplier<Vec3> aim, double paid, int lastTick) {
      ensureDamageBus();
      CloverLotusKit.Page p = CloverLotusKit.page(opening.moveId());
      action(e);
      if (p != null) {
         SkillBuild build = e instanceof ServerPlayer sp && CloverSkills.enabled() ? resolveCastBuild(sp, opening.startTick()) : SkillBuild.EMPTY;
         LotusSkillRules.Leaves leaves = LotusSkillRules.Leaves.forMove(p.move(), build);
         CloverLotusCombat.Cast c = new CloverLotusCombat.Cast(e, p, opening.startTick(), heading(e, opening.aim()), aim, paid, leaves);
         c.opening = opening;
         c.visualEnd = c.start + lastTick;
         VISIBLE.add(c);
         CASTS.add(c);
         state(e).casting = c;
         event(c, "cast", null, e.position(), 0);
         update(e, state(e));
      }
   }

   private static SkillBuild resolveCastBuild(ServerPlayer sp, long startTick) {
      SkillBuild snapped = CloverSkills.ofCast(sp, CloverSkills.castId(startTick));
      return snapped.book().isEmpty() ? CloverSkills.of(sp) : snapped;
   }

   private static String fmt(double v) {
      return String.format(Locale.ROOT, "%.6f", Double.isFinite(v) ? v : 0.0);
   }

   private static void replaceCue(ServerPlayer owner, String kind, LivingEntity subject, SkillCue cue) {
      if (CloverSkills.enabled() && owner != null && !owner.isRemoved()) {
         Map<String, String> data = cue.data();
         if (!data.containsKey("ownerId")) {
            Map<String, String> enriched = new LinkedHashMap<>(data);
            enriched.put("ownerId", String.valueOf(owner.getId()));
            cue = new SkillCue(cue.ticks(), cue.pos(), cue.yaw(), cue.own(), enriched);
         }

         CloverSkills.endCue(owner, kind, subject);
         CloverSkills.cue(owner, kind, subject, cue);
      }
   }

   private static boolean isCloaked(LivingEntity e) {
      CloverLotusCombat.State s = STATES.get(e);
      return s != null && s.cloak != null;
   }

   private static Vec3 feetOf(LivingEntity e) {
      CloverLotusCombat.State s = STATES.get(e);
      return s != null && s.bind != null ? s.feet : e.position();
   }

   private static boolean fieldAffects(LotusField field, Vec3 feet, long tick) {
      return field.contains(feet, tick) && SpellClip.clear(field.cast.level, field.centre.add(0.0, 0.4, 0.0), feet.add(0.0, 0.9, 0.0), field.cast.owner);
   }

   private static boolean inOwnedGarden(LivingEntity owner, LivingEntity target, long tick) {
      Vec3 feet = feetOf(target);

      for (LotusField f : FIELDS) {
         if (!f.dome() && f.cast.owner == owner && f.cast.level == target.level() && fieldAffects(f, feet, tick)) {
            return true;
         }
      }

      return false;
   }

   private static void grantRefund(CloverLotusCombat.Cast c, String icdFamily, double refundMana, int icdTicks) {
      if (c.owner instanceof ServerPlayer sp && sp.isAlive() && !sp.isRemoved() && CloverSkills.enabled() && !(refundMana <= 0.0)) {
         if (icdTicks <= 0 || icdFamily.isEmpty() || !CloverSkills.onCooldown(sp, icdFamily)) {
            if (icdTicks > 0 && !icdFamily.isEmpty()) {
               CloverSkills.startCooldown(sp, icdFamily, icdTicks);
            }

            double max = CloverMana.max(sp);
            double raw = CloverMana.current(sp);
            double before = raw < 0.0 ? max : raw;
            double after = Math.min(max, before + refundMana);
            if (after > before) {
               CloverMana.set(sp, after);
            }
         }
      }
   }

   private static CloverLotusCombat.Cast cast(LivingEntity owner, long start) {
      for (CloverLotusCombat.Cast c : CASTS) {
         if (c.owner == owner && c.start == start) {
            return c;
         }
      }

      return null;
   }

   public static void settle(LivingEntity e) {
      for (CloverLotusCombat.Cast c : List.copyOf(CASTS)) {
         if (c.owner == e) {
            advance(c);
         }
      }
   }

   private static CloverLotusCombat.CrossDesired crossDesired(CloverLotusCombat.Cast c, @Nullable Vec3 aim, int age, boolean applyLead) {
      if (aim == null) {
         return new CloverLotusCombat.CrossDesired(null, null);
      } else {
         CloverLotusKit.Page p = c.page;
         Vec3 raw = groundPoint(c, aim);
         double range = LotusSkillRules.castRange(p, c.leaves);
         double radius = LotusSkillRules.castRadius(p, c.leaves);
         double maxDist = range + radius + p.pad() + 2.0;
         Vec3 rayFrom = CloverAimServer.rayStart(c.owner);
         Vec3 eye = c.owner.getEyePosition();
         List<LotusAimRules.Candidate<LivingEntity>> candidates = new ArrayList<>();

         for (LivingEntity e : c.level
            .getEntitiesOfClass(
               LivingEntity.class,
               c.owner.getBoundingBox().inflate(maxDist),
               v -> enemy(c.owner, v)
                  && canTarget(c.owner, v)
                  && v.position().subtract(c.owner.position()).horizontalDistance() <= maxDist + 1.0E-8
                  && SpellClip.clear(c.level, eye, v.getEyePosition(), c.owner)
            )) {
            candidates.add(
               new LotusAimRules.Candidate<>(
                  e, e.getUUID().toString(), e.position(), Math.max(0.5, (double)e.getBbHeight()), CloverAimServer.trail(e, Math.max(3, p.lagTrailTicks() + 1))
               )
            );
         }

         CloverLotusKit.Assist rules = CloverLotusKit.assist();
         double lateral = p.assistLateral() > 0.0 ? p.assistLateral() : (rules != null ? rules.lateral() : 1.5);
         double maxStep = p.lagTrailMaxStep() > 0.0 ? p.lagTrailMaxStep() : (p.leadMaxSpeed() > 0.0 ? p.leadMaxSpeed() + 0.06 : 0.42);
         LotusAimRules.Match<LivingEntity> match = LotusAimRules.crossAcquire(
            rayFrom, aim, candidates, CloverLotusKit.assistCone(p), lateral, p.assistClose(), p.assistCloseCone(), p.lagTrailTicks(), p.lagTrailBand(), maxStep
         );
         if (match == null) {
            return new CloverLotusCombat.CrossDesired(raw, null);
         } else {
            double pull = p.assistPull();
            int leadCap = p.leadMaxTicks() + LotusAimRules.pingTicks(defenderRtt(match.target()), p.pingLockMax());
            Vec3 point = LotusAimRules.crossDesired(
               raw,
               match,
               age,
               p.impact(),
               p.height(),
               pull,
               p.leadFactor(),
               leadCap,
               p.leadMaxSpeed(),
               applyLead,
               (pt, fromY) -> groundPointFrom(c, pt, fromY),
               (a, b) -> SpellClip.clear(c.level, a.add(0.0, 0.9, 0.0), b.add(0.0, 0.9, 0.0), c.owner)
            );
            return new CloverLotusCombat.CrossDesired(point, match.target());
         }
      }
   }

   private static int defenderRtt(@Nullable LivingEntity e) {
      return e instanceof ServerPlayer sp && sp.connection != null ? sp.connection.latency() : 0;
   }

   private static int lockAge(CloverLotusCombat.Cast c) {
      CloverLotusKit.Page p = c.page;
      return p.crossTrack() ? LotusAimRules.lockAge(p.lock(), defenderRtt(c.preferred), p.pingLockMax()) : p.lock();
   }

   public static Vec3 lock(LivingEntity e, long start, Vec3 aim) {
      CloverLotusCombat.Cast c = cast(e, start);
      if (c == null || c.page.range() == 0) {
         return aim;
      } else if (c.marked) {
         return c.target;
      } else {
         c.marked = true;
         c.from = e.position();
         int age = (int)(now(e) - start);
         int until = c.page.move().equals("lotus_smoke_binding_cross_prison") ? c.page.impact() : c.page.active();
         if (c.page.crossTrack()) {
            CloverLotusCombat.CrossDesired desired = crossDesired(c, aim, age, age >= c.page.lock());
            Vec3 p = desired.point();
            if (p == null) {
               return null;
            }

            c.target = p;
            if (desired.target() != null) {
               c.preferred = desired.target();
            }
         } else {
            Vec3 px = groundPoint(c, aim);
            if (px == null) {
               return null;
            }

            c.target = px;
            prefer(c, aim);
            if (age >= c.page.lock()) {
               assist(c, aim);
               c.moved = false;
            }
         }

         int lockAt = lockAge(c);
         boolean lockedAtMark = age >= lockAt;
         c.wasMoving = false;
         c.tellAt = now(e);
         c.tellTicks = until - age;
         if (lockedAtMark) {
            c.lockedTellSent = true;
            c.crossLocked = c.page.crossTrack();
         }

         if (c.page.crossTrack() && !(e instanceof ServerPlayer)) {
            Vec3 d = c.target.subtract(c.from);
            if (d.horizontalDistanceSqr() >= 1.0E-8) {
               float yaw = CloverAimMath.rotation(d)[0];
               c.plantYaw = yaw;
               e.setYRot(yaw);
               e.setYBodyRot(yaw);
               e.setYHeadRot(yaw);
            }
         }

         double tellRadius = LotusSkillRules.castRadius(c.page, c.leaves) + c.page.pad();
         TellShape shape = TellShape.circle(c.target, tellRadius);
         if (lockedAtMark) {
            Tells.show(e, shape, c.tellTicks);
         } else {
            Tells.follow(e, shape, c.tellAt, c.tellTicks, c.start + lockAt);
         }

         event(c, "tell", null, c.target, lockedAtMark ? 1 : 0);
         return c.target;
      }
   }

   private static Vec3 groundPoint(CloverLotusCombat.Cast c, Vec3 to) {
      return to == null ? null : groundPointFrom(c, to, to.y + 0.25);
   }

   private static Vec3 groundPointFrom(CloverLotusCombat.Cast c, Vec3 to, double searchFromY) {
      if (to != null && to.isFinite() && Double.isFinite(searchFromY)) {
         Vec3 from = c.owner.position();
         Vec3 d = to.subtract(from);
         double range = LotusSkillRules.castRange(c.page, c.leaves);
         double t = d.horizontalDistance() > range ? range / d.horizontalDistance() : 1.0;
         Vec3 hit = from.add(d.scale(t));
         double baseY = hit.y + 0.25;
         double startY = Math.max(baseY, searchFromY);
         Vec3 p = LotusCart.ground(c.level, new Vec3(hit.x, startY, hit.z), 24.0, 0.02, 0.06);
         if (p == null && startY > baseY + 1.0E-6) {
            p = LotusCart.ground(c.level, new Vec3(hit.x, baseY, hit.z), 24.0, 0.02, 0.06);
         }

         return p != null && SpellClip.clear(c.level, c.owner.getEyePosition(), p.add(0.0, 0.08, 0.0), c.owner) ? p : null;
      } else {
         return null;
      }
   }

   private static void prefer(CloverLotusCombat.Cast c, Vec3 aim) {
      List<LivingEntity> nearby = c.level.getEntitiesOfClass(LivingEntity.class, new AABB(aim, aim).inflate(0.65, 1.9, 0.65), victim -> enemy(c.owner, victim));
      c.preferred = nearby.stream().min(Comparator.comparingDouble(f -> f.distanceToSqr(aim))).orElse(null);
   }

   private static void moveMark(CloverLotusCombat.Cast c, Vec3 point) {
      if (point != null && !(point.distanceToSqr(c.target) < 1.0E-16)) {
         c.target = point;
         c.moved = true;
      }
   }

   private static void steer(CloverLotusCombat.Cast c, int age) {
      CloverLotusKit.Page p = c.page;
      Vec3 aim = c.aim.get();
      if (p.crossTrack()) {
         CloverLotusCombat.CrossDesired desired = aim != null ? crossDesired(c, aim, age, true) : null;
         if (desired != null && desired.target() != null) {
            c.preferred = desired.target();
         }

         int lockAt = lockAge(c);
         if (desired != null && desired.point() != null) {
            double most = p.steerSpeed() / 20.0 * LotusAimRules.steerScale(p.lock(), p.commit(), lockAt);
            Vec3 stepped = LotusAimRules.step(c.target, desired.point(), most);
            double searchY = Math.max(c.target.y, desired.point().y) + 1.05;
            moveMark(c, groundPointFrom(c, stepped, searchY));
         }

         boolean lockedNow = age >= lockAt;
         if (lockedNow) {
            c.crossLocked = true;
         }

         boolean settledNow = !c.moved && c.wasMoving;
         if (c.moved || settledNow || lockedNow && !c.lockedTellSent) {
            boolean moved = c.moved;
            publish(c, lockedNow);
            c.wasMoving = moved && !lockedNow;
         }
      } else {
         Vec3 wanted = aim == null ? null : groundPoint(c, aim);
         if (wanted != null) {
            moveMark(c, groundPoint(c, LotusAimRules.step(c.target, wanted, p.steerSpeed() / 20.0)));
         }

         if (age == p.lock() && aim != null) {
            assist(c, aim);
            prefer(c, aim);
         }

         boolean lockedNowx = age == p.lock();
         if (c.moved || !c.moved && c.wasMoving || lockedNowx && !c.lockedTellSent) {
            boolean moved = c.moved;
            publish(c, lockedNowx);
            c.wasMoving = moved && !lockedNowx;
         }
      }
   }

   private static void assist(CloverLotusCombat.Cast c, Vec3 aim) {
      CloverLotusKit.Assist rules = CloverLotusKit.assist();
      double pull = c.page.assistPull();
      if (!(pull <= 0.0) && rules != null) {
         Vec3 eye = c.owner.getEyePosition();
         Vec3 ray = aim.subtract(eye);
         if (!(ray.lengthSqr() < 1.0E-16)) {
            double range = LotusSkillRules.castRange(c.page, c.leaves);
            Vec3 far = aim.add(ray.normalize().scale(range));
            LivingEntity best = null;
            double bestCos = -2.0;

            for (LivingEntity e : c.level
               .getEntitiesOfClass(
                  LivingEntity.class,
                  new AABB(eye, far).inflate(rules.lateral() + 0.5),
                  v -> enemy(c.owner, v) && canTarget(c.owner, v) && SpellClip.clear(c.level, eye, v.getEyePosition(), c.owner)
               )) {
               double cos = LotusAimRules.gate(eye, aim, e.position(), CloverLotusKit.assistCone(c.page), rules.lateral());
               if (!Double.isNaN(cos)
                  && (best == null || cos > bestCos + 1.0E-8 || Math.abs(cos - bestCos) <= 1.0E-8 && e.getUUID().compareTo(best.getUUID()) < 0)) {
                  best = e;
                  bestCos = cos;
               }
            }

            if (best != null) {
               moveMark(c, groundPoint(c, LotusAimRules.pull(c.target, best.position(), pull)));
            }
         }
      }
   }

   private static void publish(CloverLotusCombat.Cast c, boolean locked) {
      c.moved = false;
      if (locked) {
         c.lockedTellSent = true;
      }

      double tellRadius = LotusSkillRules.castRadius(c.page, c.leaves) + c.page.pad();
      TellShape shape = TellShape.circle(c.target, tellRadius);
      TellShape shown = locked ? Tells.lock(c.owner, shape, c.tellAt) : Tells.follow(c.owner, shape, c.tellAt, c.tellTicks, c.start + lockAge(c));
      c.target = shown.origin();
      event(c, "steer", null, c.target, locked ? 1 : 0);
      if (c.locked != null) {
         Vec3 d = c.target.subtract(c.from);
         float yaw = d.horizontalDistanceSqr() < 1.0E-8 ? c.locked.yaw() : CloverAimMath.rotation(d)[0];
         c.locked = new CastAimPayload(c.locked.entityId(), c.locked.startTick(), yaw, c.locked.pitch(), c.target, c.target.y, false, c.locked.launchOrigin());
         CloverCastService.relock(c.owner, c.locked);
         if (!(c.owner instanceof ServerPlayer) && d.horizontalDistanceSqr() >= 1.0E-8) {
            c.plantYaw = yaw;
            c.owner.setYRot(yaw);
            c.owner.setYBodyRot(yaw);
            c.owner.setYHeadRot(yaw);
         }
      }
   }

   public static boolean interrupt(LivingEntity e, long start) {
      CloverLotusCombat.Cast c = cast(e, start);
      if (c == null) {
         return false;
      } else if (now(e) - start < c.page.commit()) {
         finish(c, "drop");
         return true;
      } else {
         if (c.page.move().equals("lotus_degenerate_kings_smoke_prison")) {
            finish(c, "endField");
         }

         return false;
      }
   }

   private static void finish(CloverLotusCombat.Cast c, String outcome) {
      if (CASTS.remove(c)) {
         c.preferred = null;
         if ("drop".equals(outcome) && c.marked) {
            Tells.drop(c.owner);
         }

         FIELDS.removeIf(f -> f.cast == c);
         if (c.looseSleevesCueActive && c.owner instanceof ServerPlayer sp) {
            CloverSkills.endCue(sp, "loose_sleeves", sp);
            c.looseSleevesCueActive = false;
         }

         CloverLotusCombat.State s = STATES.get(c.owner);
         if (s != null && s.casting == c) {
            s.casting = null;
         }

         if (c.cart != null) {
            releaseCart(c);
         }

         if (outcome != null) {
            event(c, outcome, null, c.target == null ? c.owner.position() : c.target, 0);
         }
      }
   }

   private static void finishGarden(LotusField field) {
      if (field != null && !field.dome() && !field.leaves.isEmpty()) {
         if (field.leaves.shallowBreath() && !field.exitedAfterOne.isEmpty()) {
            grantRefund(field.cast, "lotus_shallow_breath", field.leaves.shallowBreathRefundMana(), field.leaves.shallowBreathIcdTicks());
         }

         if (field.leaves.coldAsh() && field.pulsed.values().stream().anyMatch(n -> n >= 3)) {
            grantRefund(field.cast, "", field.leaves.coldAshRefundMana(), 0);
         }
      }
   }

   private static void advance(CloverLotusCombat.Cast c) {
      long tick = now(c.owner);
      if (c.processed != tick && CASTS.contains(c)) {
         c.processed = tick;
         int age = (int)(tick - c.start);
         CloverLotusKit.Page p = c.page;
         String move = p.move();
         int mark = p.mark();
         if (p.range() > 0 && age >= mark && !c.marked) {
            lock(c.owner, c.start, c.aim.get());
         }

         if (p.range() > 0 && c.marked && c.target == null) {
            dropAtGround(c);
         } else {
            if (p.range() > 0 && c.marked && age > mark && (p.crossTrack() ? !c.crossLocked : age <= p.lock())) {
               steer(c, age);
            }

            if (age >= p.commit()) {
               c.committed = true;
            }

            if (!move.equals("lotus_smoke_garden") && !move.equals("lotus_degenerate_kings_smoke_prison")) {
               if (move.equals("lotus_smoke_binding_cross_prison")) {
                  if (age == p.captureEnd() && c.leaves.looseSleeves() && c.owner instanceof ServerPlayer sp) {
                     int recoveryTicks = Math.max(1, p.busyTo() - p.captureEnd());
                     Map<String, String> data = Map.of("move", "lotus_smoke_binding_cross_prison", "cast", String.valueOf(c.start), "visibility", "party");
                     replaceCue(sp, "loose_sleeves", sp, new SkillCue(recoveryTicks, sp.position(), sp.yBodyRot, false, data));
                     c.looseSleevesCueActive = true;
                  }

                  if (age >= p.impact() && age <= p.captureEnd() && !c.struck && c.target != null) {
                     cross(c, age == p.captureEnd());
                  }
               } else if (move.equals("lotus_hermits_thick_smoke") && age == p.commit()) {
                  cloak(c);
               } else if (move.equals("lotus_bustling_lazy_vehicle")) {
                  tickCart(c, age);
               }
            } else {
               if (age == p.opens()) {
                  LotusField field = new LotusField(c);
                  FIELDS.add(field);
               }

               if (age >= p.end()) {
                  if (move.equals("lotus_smoke_garden")) {
                     for (LotusField f : FIELDS) {
                        if (f.cast == c) {
                           finishGarden(f);
                           break;
                        }
                     }
                  }

                  finish(c, "endField");
               }
            }

            if (move.equals("lotus_smoke_binding_cross_prison") && age >= p.busyTo() || move.equals("lotus_hermits_thick_smoke") && age >= p.commit()) {
               finish(c, null);
            }

            if (age >= p.busyTo() && !move.equals("lotus_degenerate_kings_smoke_prison") && !move.equals("lotus_bustling_lazy_vehicle")) {
               CloverLotusCombat.State s = STATES.get(c.owner);
               if (s != null && s.casting == c) {
                  s.casting = null;
               }
            }
         }
      }
   }

   private static void dropAtGround(CloverLotusCombat.Cast c) {
      finish(c, "drop");
      CloverCastService.dropLotus(c.owner, c.start, false);
   }

   private static void cross(CloverLotusCombat.Cast c, boolean last) {
      CloverLotusKit.Page p = c.page;
      Vec3 mark = c.target;
      double reach = LotusSkillRules.castRadius(p, c.leaves) + p.pad();
      List<LivingEntity> bodies = c.level
         .getEntitiesOfClass(
            LivingEntity.class,
            new AABB(mark, mark).inflate(reach, p.height(), reach),
            e -> enemy(c.owner, e) && Math.abs(e.getY() - mark.y) <= p.height() && e.position().subtract(mark).horizontalDistanceSqr() <= reach * reach
         );
      if (!bodies.isEmpty()) {
         c.crossBodySeen = true;
      }

      List<LivingEntity> candidates = bodies.stream()
         .filter(e -> SpellClip.clear(c.level, c.from.add(0.0, 0.9, 0.0), e.getBoundingBox().getCenter(), c.owner))
         .toList();
      LivingEntity target = candidates.contains(c.preferred)
         ? c.preferred
         : candidates.stream().min(Comparator.<LivingEntity>comparingDouble(e -> e.distanceToSqr(mark)).thenComparing(Entity::getUUID)).orElse(null);
      if (target != null || last) {
         c.struck = true;
         event(c, "impact", target, mark, 0);
         if (target == null) {
            if (c.owner instanceof ServerPlayer player) {
               YardSpellContacts.footprint(c.owner, mark, mark, p.radius(), p.height())
                  .stream()
                  .min(Comparator.comparingDouble(prop -> prop.getBoundingBox().distanceToSqr(mark)))
                  .ifPresent(prop -> QuestTargets.onSpellContact(player, prop));
            }

            if (!c.crossBodySeen && c.leaves.spareABreath()) {
               grantRefund(c, "lotus_spare_a_breath", c.leaves.spareABreathRefundMana(), c.leaves.spareABreathIcdTicks());
            }
         } else {
            long now = now(target);
            StunRules.Clock clock = CombatState.of(target).clock;
            boolean exempt = clock.bound(now) || now < clock.bindFreeUntil || (p.throughAttack() ? now < clock.armourUntil : clock.armoured(now));
            boolean inGarden = c.leaves.stitchTheRoot() && !exempt && inOwnedGarden(c.owner, target, now);
            double baseContact = p.damage() * CloverMagnaCombat.power(c.owner);
            double contactDamage = LotusSkillRules.crossContactDamage(baseContact, exempt, inGarden, c.leaves);
            double flatBonus = contactDamage - baseContact;
            if (flatBonus > 0.0) {
               double focus = RoadTrinkets.spellHit(c.owner, p.move(), 1.0F);
               if (focus > 1.0E-6) {
                  contactDamage = baseContact + flatBonus / focus;
               }
            }

            if (Combat.strike(c.owner, target, new Strike((float)contactDamage, -1, 0.0, Strike.Kind.MOVE, 0.0, c.from), p.move(), c.start)) {
               if (target.isAlive()) {
                  if (boss(target)) {
                     CloverLotusCombat.State bs = state(target);
                     bs.exposure.bossContact(now);
                     if (bs.dewCueOwner != null) {
                        if (!bs.dewCueOwner.isRemoved()) {
                           CloverSkills.endCue(bs.dewCueOwner, "evening_dew", target);
                        }

                        bs.dewCueOwner = null;
                     }
                  } else {
                     int bindTicks = LotusSkillRules.crossBindTicks(p.bindTicks(), c.leaves);
                     if (!exempt && Binds.bind(c.owner, target, mark, reach, bindTicks, p.throughAttack())) {
                        CloverLotusCombat.State s = state(target);
                        s.bind = c;
                        s.feet = target.position();
                        s.bindAt = now;
                        s.landAt = 0L;
                        s.struggles = 0;
                        hold(target, true);
                        event(c, "bind", target, s.feet, bindTicks);
                        applyCrossWards(c, target, now);
                     } else {
                        CloverLotusCombat.State s = state(target);
                        s.immune = Math.max(s.immune, now + 20L);
                        event(c, "resist", target, target.position(), 0);
                     }
                  }
               }
            }
         }
      }
   }

   private static void applyCrossWards(CloverLotusCombat.Cast c, LivingEntity captive, long now) {
      if (!c.leaves.isEmpty() && c.owner instanceof ServerPlayer sp && CloverSkills.enabled()) {
         if (c.leaves.smokeAtMyBack()) {
            int win = c.leaves.smokeAtMyBackWindowTicks();
            CloverLotusCombat.State os = state(sp);
            os.backWard = new LotusSkillRules.WardCharge(sp.getUUID().toString(), c.start, now, now + win, c.leaves.smokeAtMyBackReduceHp());
            os.backWardCueActive = true;
            replaceCue(
               sp,
               "smoke_at_my_back",
               sp,
               new SkillCue(win, sp.position(), sp.yBodyRot, false, Map.of("move", "lotus_smoke_binding_cross_prison", "cast", String.valueOf(c.start)))
            );
         }

         if (c.leaves.openPalm()) {
            double range = c.leaves.openPalmRangeBlocks();
            List<LivingEntity> nearby = c.level
               .getEntitiesOfClass(
                  LivingEntity.class,
                  new AABB(captive.position(), captive.position()).inflate(range + 0.5),
                  f -> f != c.owner
                     && f.isAlive()
                     && !f.isSpectator()
                     && ally(c.owner, f)
                     && f.position().distanceTo(captive.position()) <= range + 1.0E-6
                     && SpellClip.clear(c.level, c.owner.getEyePosition(), f.getEyePosition(), c.owner)
               );
            nearby.sort(Comparator.comparingDouble(LivingEntity::getHealth).thenComparing(f -> f.getUUID().toString()));
            if (!nearby.isEmpty()) {
               LivingEntity ally = nearby.getFirst();
               CloverLotusCombat.State as = state(ally);
               if (as.palmWardCueOwner != null && as.palmWardCueOwner != sp) {
                  CloverSkills.endCue(as.palmWardCueOwner, "open_palm", ally);
               }

               int shieldTicks = c.leaves.openPalmShieldTicks();
               LotusSkillRules.WardCharge charge = new LotusSkillRules.WardCharge(
                  sp.getUUID().toString(), c.start, now, now + shieldTicks, c.leaves.openPalmShieldHp()
               );
               as.palmWard = new CloverLotusCombat.PalmWard(sp.getId(), sp, charge);
               as.palmWardCueOwner = sp;
               replaceCue(
                  sp,
                  "open_palm",
                  ally,
                  new SkillCue(
                     shieldTicks, ally.position(), ally.yBodyRot, false, Map.of("move", "lotus_smoke_binding_cross_prison", "cast", String.valueOf(c.start))
                  )
               );
            }
         }
      }
   }

   private static void cloak(CloverLotusCombat.Cast c) {
      CloverLotusKit.Page p = c.page;
      List<LivingEntity> nearby = c.level
         .getEntitiesOfClass(
            LivingEntity.class,
            c.owner.getBoundingBox().inflate(p.radius()),
            e -> e != c.owner
               && e.isAlive()
               && ally(c.owner, e)
               && e.distanceToSqr(c.owner) <= p.radius() * p.radius()
               && eligibleCloak(e)
               && SpellClip.clear(c.level, c.owner.getEyePosition(), e.getEyePosition(), c.owner)
         );
      nearby.sort(Comparator.<LivingEntity>comparingDouble(e -> e.distanceToSqr(c.owner)).thenComparing(Entity::getUUID));
      if (eligibleCloak(c.owner)) {
         conceal(c, c.owner);
      }

      for (int i = 0; i < Math.min(p.allies(), nearby.size()); i++) {
         conceal(c, nearby.get(i));
      }
   }

   private static boolean eligibleCloak(LivingEntity e) {
      CloverLotusCombat.State s = STATES.get(e);
      return s == null || s.cloak == null && s.revealed <= now(e);
   }

   private static void conceal(CloverLotusCombat.Cast c, LivingEntity e) {
      CloverLotusCombat.State s = state(e);
      s.cloak = c;
      s.concealUntil = c.start + c.page.end();
      event(c, "cloak", e, e.position(), (int)(s.concealUntil - now(e)));

      for (Mob mob : c.level.getEntitiesOfClass(Mob.class, e.getBoundingBox().inflate(48.0), m -> m.getTarget() == e && !ally(m, e))) {
         mob.setTarget(null);
      }

      if (s.lastAction == now(e)) {
         reveal(e, s);
      }
   }

   private static void reveal(LivingEntity e, CloverLotusCombat.State s) {
      if (s.cloak != null) {
         CloverLotusCombat.Cast c = s.cloak;
         s.cloak = null;
         s.concealUntil = 0L;
         s.revealed = now(e) + c.page.revealedTicks();
         event(c, "reveal", e, e.position(), 0);
      }
   }

   public static void directDamage(LivingEntity target) {
      CloverLotusCombat.State s = STATES.get(target);
      if (s != null) {
         reveal(target, s);
      }
   }

   public static float reduceDirect(LivingEntity attacker, LivingEntity victim, DamageSource source, float amount) {
      if (!(amount <= 0.0F)
         && Float.isFinite(amount)
         && attacker != null
         && victim != null
         && attacker != victim
         && !victim.level().isClientSide()
         && CloverSkills.enabled()
         && !ally(attacker, victim)
         && Combat.canHarm(attacker, victim)) {
         long tick = now(victim);
         if (source == lastReducedSource && tick == lastReducedTick && victim.getId() == lastReducedVictim) {
            return amount;
         } else if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
            && !source.is(SMOKE)
            && !source.is(CloverSekkeCombat.VENOM)
            && !source.is(CloverNoelleCombat.DROWN)
            && !source.is(CloverMagnaCombat.BURN)
            && !source.is(CloverRevchiCombat.REND)
            && !source.is(DamageTypes.THORNS)
            && !source.is(DamageTypes.ON_FIRE)
            && !source.is(DamageTypes.IN_FIRE)
            && !source.is(DamageTypes.HOT_FLOOR)
            && !source.is(DamageTypes.WITHER)
            && !source.is(DamageTypes.MAGIC)
            && !source.is(DamageTypes.INDIRECT_MAGIC)
            && !source.is(DamageTypes.FREEZE)
            && !source.is(DamageTypes.DRAGON_BREATH)) {
            CloverLotusCombat.State as = STATES.get(attacker);
            CloverLotusCombat.State vs = STATES.get(victim);
            CombatState cs = CombatState.peek(victim);
            if (cs != null) {
               boolean guardedThisHit = vs != null && vs.preHitGuardedBlows >= 0L
                  ? cs.guardedBlows > vs.preHitGuardedBlows
                  : cs.clock.guardedAt == HitStun.now(victim);
               if (vs != null) {
                  vs.preHitGuardedBlows = -1L;
               }

               if (guardedThisHit) {
                  return amount;
               }
            }

            CloverLotusCombat.CoughEntry coughEntry = as == null ? null : as.coughs.get(victim.getId());
            if (coughEntry != null && !ownerHoldsLotus(coughEntry.ownerRef)) {
               if (coughEntry.ownerRef != null && !coughEntry.ownerRef.isRemoved()) {
                  CloverSkills.endCue(coughEntry.ownerRef, "coughing_fit", attacker);
               }

               as.coughs.remove(victim.getId());
               coughEntry = null;
            }

            LotusSkillRules.CoughCharge cough = coughEntry != null && PartyLevel.allowsSupport(coughEntry.ownerRef, victim, attacker)
               ? coughEntry.charge
               : null;
            LotusSkillRules.WardCharge back = vs == null ? null : vs.backWard;
            CloverLotusCombat.PalmWard palm = vs == null ? null : vs.palmWard;
            if (palm != null && !ownerHoldsLotus(palm.ownerRef)) {
               if (palm.ownerRef != null && !palm.ownerRef.isRemoved()) {
                  CloverSkills.endCue(palm.ownerRef, "open_palm", victim);
               }

               vs.palmWard = null;
               vs.palmWardCueOwner = null;
               palm = null;
            }

            LotusSkillRules.WardCharge palmCharge = palm != null && PartyLevel.allowsSupport(palm.ownerRef, victim, attacker) ? palm.charge : null;
            if (cough != null && cough.activeAt(tick) || back != null && back.activeAt(tick) || palmCharge != null && palmCharge.activeAt(tick)) {
               lastReducedSource = source;
               lastReducedTick = tick;
               lastReducedVictim = victim.getId();
               LotusSkillRules.DirectReduction r = LotusSkillRules.reduceDirect(tick, amount, cough, back, palmCharge);
               if (r.coughConsumed() && as != null) {
                  as.coughs.remove(victim.getId());
               }

               if (r.backWardConsumed() && vs != null) {
                  vs.backWard = null;
                  if (victim instanceof ServerPlayer sp) {
                     CloverSkills.endCue(sp, "smoke_at_my_back", sp);
                     vs.backWardCueActive = false;
                     if (r.backAbsorbed() > 0.0) {
                        Vec3 from = attacker.position();
                        double rad = Math.toRadians(sp.yBodyRot);
                        Map<String, String> data = Map.of(
                           "move",
                           "lotus_smoke_binding_cross_prison",
                           "cast",
                           String.valueOf(back.castId()),
                           "absorbed",
                           fmt(r.backAbsorbed()),
                           "since",
                           String.valueOf(back.since()),
                           "headingX",
                           fmt(-Math.sin(rad)),
                           "headingZ",
                           fmt(Math.cos(rad)),
                           "fromX",
                           fmt(from.x),
                           "fromY",
                           fmt(from.y),
                           "fromZ",
                           fmt(from.z)
                        );
                        replaceCue(sp, "back_ward_spent", sp, new SkillCue(9, sp.position(), sp.yBodyRot, false, data));
                     }
                  }
               }

               if (r.palmWardConsumed() && vs != null) {
                  vs.palmWard = null;
                  ServerPlayer wardOwner = palm.ownerRef != null && !palm.ownerRef.isRemoved() ? palm.ownerRef : null;
                  vs.palmWardCueOwner = null;
                  if (wardOwner != null) {
                     CloverSkills.endCue(wardOwner, "open_palm", victim);
                     if (r.palmAbsorbed() > 0.0) {
                        Vec3 from = attacker.position();
                        double rad = Math.toRadians(victim.yBodyRot);
                        Map<String, String> data = new LinkedHashMap<>();
                        data.put("move", "lotus_smoke_binding_cross_prison");
                        data.put("cast", String.valueOf(palmCharge.castId()));
                        data.put("absorbed", fmt(r.palmAbsorbed()));
                        data.put("since", String.valueOf(palmCharge.since()));
                        data.put("headingX", fmt(-Math.sin(rad)));
                        data.put("headingZ", fmt(Math.cos(rad)));
                        if (!isCloaked(attacker) && !attacker.isInvisible()) {
                           data.put("fromX", fmt(from.x));
                           data.put("fromY", fmt(from.y));
                           data.put("fromZ", fmt(from.z));
                           data.put("fromWidth", fmt(attacker.getBbWidth()));
                        }

                        if (wardOwner.level() == victim.level() && !isCloaked(wardOwner)) {
                           Vec3 op = wardOwner.position();
                           data.put("ownerX", fmt(op.x));
                           data.put("ownerY", fmt(op.y));
                           data.put("ownerZ", fmt(op.z));
                        }

                        replaceCue(wardOwner, "palm_ward_spent", victim, new SkillCue(9, victim.position(), victim.yBodyRot, false, data));
                     }
                  }
               }

               double coughSaved = Math.max(0.0, amount - r.remaining() - r.backAbsorbed() - r.palmAbsorbed());
               double scaledSaved = coughSaved * (coughEntry == null ? 1.0 : PartyLevel.bonusStrength(coughEntry.ownerRef))
                  + r.backAbsorbed() * PartyLevel.bonusStrength(victim)
                  + r.palmAbsorbed() * (palm == null ? 1.0 : PartyLevel.bonusStrength(palm.ownerRef));
               return (float)Math.max(0.0, amount - scaledSaved);
            } else {
               return amount;
            }
         } else {
            return amount;
         }
      } else {
         return amount;
      }
   }

   public static double walkBoostFraction(LivingEntity e) {
      CloverLotusCombat.State s = STATES.get(e);
      if (s != null && !e.isSprinting() && e.onGround()) {
         long t = now(e);
         return s.ribbon != null && s.ribbon.activeAt(t) ? s.ribbon.pct() / 100.0 : 0.0;
      } else {
         return 0.0;
      }
   }

   public static double strafeExtraFraction(LivingEntity e) {
      CloverLotusCombat.State s = STATES.get(e);
      if (s != null && !e.isSprinting() && e.onGround()) {
         long t = now(e);
         double walk = s.ribbon != null && s.ribbon.activeAt(t) ? s.ribbon.pct() / 100.0 : 0.0;
         double strafe = s.crosswind != null && s.crosswind.activeAt(t) ? s.crosswind.pct() / 100.0 : 0.0;
         return Math.max(0.0, strafe - walk);
      } else {
         return 0.0;
      }
   }

   static void struggle(ServerPlayer player) {
      CloverLotusCombat.State s = STATES.get(player);
      if (s != null && s.bind != null) {
         s.struggles++;
         event(s.bind, "struggle", player, s.feet, (int)Math.max(0L, CombatState.of(player).clock.bindUntil - now(player)));
      }
   }

   private static void free(LivingEntity e, CloverLotusCombat.State s, int code) {
      CloverLotusCombat.Cast c = s.bind;
      s.bind = null;
      s.immune = now(e) + c.page.immunity();
      Binds.free(e);
      hold(e, false);
      CombatState.of(e).clock.bindFreeUntil = s.immune;
      s.landAt = now(e);
      s.landHeight = Math.max(0.0, e.getY() - s.feet.y);
      event(c, "free", e, s.feet, code);
      LotusSkillRules.CollapseOutcome collapse = c.owner.isAlive() && !c.owner.isRemoved() && c.owner.level() == e.level()
         ? LotusSkillRules.collapseHit(code, s.exposure.stacks, c.leaves)
         : null;
      if (collapse != null && e.isAlive()) {
         int priorStacks = s.exposure.stacks;
         s.exposure.stacks = collapse.left();
         event(c, "smokeCollapse", e, s.feet, (int)Math.round(collapse.amount() * 10.0));
         if (c.owner instanceof ServerPlayer sp && CloverSkills.enabled()) {
            Map<String, String> data = Map.of(
               "move",
               "lotus_smoke_binding_cross_prison",
               "cast",
               String.valueOf(c.start),
               "stacks",
               String.valueOf(priorStacks),
               "amount",
               fmt(collapse.amount())
            );
            replaceCue(sp, "smoke_collapse", e, new SkillCue(8, e.position(), e.yBodyRot, false, data));
         }

         double dmg = collapse.amount();
         double focus = RoadTrinkets.spellHit(c.owner, "lotus_smoke_binding_cross_prison", 1.0F);
         if (focus > 1.0E-6) {
            dmg /= focus;
         }

         Combat.strike(c.owner, e, new Strike((float)dmg, -1, 0.0, Strike.Kind.MOVE, 0.0, c.from), "lotus_smoke_binding_cross_prison", c.start);
      }
   }

   private static void hold(LivingEntity e, boolean held) {
      AttributeInstance speed = e.getAttribute(Attributes.MOVEMENT_SPEED);
      AttributeInstance knockback = e.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
      if (held) {
         if (speed != null) {
            speed.addOrUpdateTransientModifier(new AttributeModifier(BIND_SPEED, -1.0, Operation.ADD_MULTIPLIED_TOTAL));
         }

         if (knockback != null) {
            knockback.addOrUpdateTransientModifier(new AttributeModifier(BIND_KNOCKBACK, 1.0, Operation.ADD_VALUE));
         }
      } else {
         if (speed != null) {
            speed.removeModifier(BIND_SPEED);
         }

         if (knockback != null) {
            knockback.removeModifier(BIND_KNOCKBACK);
         }
      }
   }

   static void place(LivingEntity e, Vec3 p) {
      if (p.isFinite()) {
         if (e instanceof ServerPlayer player) {
            player.connection.teleport(new PositionMoveRotation(p, Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT));
         } else {
            e.setPos(p);
         }

         e.setDeltaMovement(Vec3.ZERO);
         e.fallDistance = 0.0;
      }
   }

   private static void tickCart(CloverLotusCombat.Cast c, int age) {
      if (age == c.page.board()) {
         LotusCart cart = new LotusCart(c.owner, c.start, c.owner.position(), c.heading);
         if (!cart.routeSafe()) {
            finish(c, "drop");
            if (c.owner instanceof ServerPlayer player) {
               CloverMana.refundLotus(player, c.paid);
            }

            CloverCastService.dropLotus(c.owner, c.start, true);
            return;
         }

         c.cart = cart;
         cart.lastLanding = cart.landing(cart.origin);
         System.arraycopy(cart.lastLanding, 0, cart.departure, 0, cart.departure.length);
         event(c, "boarding", null, cart.origin, 0);
      }

      LotusCart cart = c.cart;
      if (cart != null) {
         if (age == c.page.commit()) {
            state(c.owner).riding = cart;
            event(c, "board", c.owner, cart.origin, 0);
         }

         if (age < c.page.commit()) {
            for (int i = 0; i < cart.seats.length; i++) {
               LivingEntity rider = cart.seats[i];
               if (rider != null && rider.isShiftKeyDown()) {
                  if (i == 0) {
                     finish(c, null);
                     return;
                  }

                  dismount(c, i, true);
               }
            }
         } else if (cart.advance(age) && age < c.page.beats().get("impact")) {
            Vec3[] safe = cart.landing(cart.position);

            for (int ix = 0; ix < cart.seats.length; ix++) {
               LivingEntity rider = cart.seats[ix];
               if (rider != null) {
                  if (rider.isAlive() && !rider.isRemoved() && rider.level() == c.level) {
                     if (rider.isShiftKeyDown()) {
                        cart.exit[ix] = true;
                     }

                     if (safe != null && cart.exit[ix]) {
                        if (ix == 0) {
                           finish(c, null);
                           return;
                        }

                        dismount(c, ix, true);
                     } else {
                        place(rider, cart.seat(cart.position, ix));
                     }
                  } else {
                     if (ix == 0) {
                        finish(c, null);
                        return;
                     }

                     dismount(c, ix, false);
                  }
               }
            }
         } else {
            finish(c, null);
         }
      }
   }

   public static boolean board(ServerPlayer player) {
      if (player.isAlive() && !player.isSpectator() && !player.isPassenger() && !riding(player) && !busy(player) && HitStun.canAct(player)) {
         for (CloverLotusCombat.Cast c : CASTS) {
            LotusCart cart = c.cart;
            if (cart != null
               && c.level == player.level()
               && c.owner != player
               && ally(c.owner, player)
               && now(player) < c.start + c.page.commit()
               && !(player.distanceToSqr(cart.origin) > c.page.boardRange() * c.page.boardRange())
               && SpellClip.sees(player, c.owner)) {
               for (int i = 1; i < cart.seats.length; i++) {
                  if (cart.seats[i] == null) {
                     Vec3 feet = LotusCart.ground(c.level, player.position(), 1.0, player.getBbWidth() * 0.5, player.getBbHeight());
                     if (feet == null) {
                        return false;
                     }

                     cart.seats[i] = player;
                     cart.departure[i] = feet;
                     state(player).riding = cart;
                     event(c, "board", player, cart.origin, i);
                     update(player, state(player));
                     return true;
                  }
               }
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private static void dismount(CloverLotusCombat.Cast c, int i, boolean reposition) {
      LotusCart cart = c.cart;
      LivingEntity e = cart.seats[i];
      if (e != null) {
         if (reposition && e.isAlive() && !e.isRemoved() && e.level() == c.level) {
            Vec3 ground = now(e) - c.start < c.page.commit() ? cart.departure[i] : cart.safeExit(i);
            if (ground != null) {
               place(e, ground);
            }
         }

         cart.seats[i] = null;
         CloverLotusCombat.State s = STATES.get(e);
         if (s != null && s.riding == cart) {
            s.riding = null;
         }

         event(c, "dismount", e, e.position(), i);
      }
   }

   private static void releaseCart(CloverLotusCombat.Cast c) {
      LotusCart cart = c.cart;

      for (int i = 0; i < cart.seats.length; i++) {
         if (cart.seats[i] != null) {
            dismount(c, i, true);
         }
      }

      c.cart = null;
      event(c, "releaseCart", null, c.owner.position(), 0);
      CloverCastService.releaseLotusRecovery(c.owner, c.start);
   }

   public static boolean strikeWall(ServerPlayer player, double damage) {
      if (!FIELDS.isEmpty() && !(damage <= 0.0) && Double.isFinite(damage) && !busy(player) && HitStun.canAct(player)) {
         Vec3 a = player.getEyePosition();
         Vec3 point = CloverAimServer.aimPoint(player);
         Vec3 dir = point == null ? player.getLookAngle() : point.subtract(a).normalize();
         Vec3 b = a.add(dir.scale(player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE)));
         BlockHitResult terrain = SpellClip.clip(player.level(), a, b, player);
         if (terrain.getType() != Type.MISS) {
            b = terrain.getLocation();
         }

         double best = Double.POSITIVE_INFINITY;
         LotusField selected = null;
         long tick = now(player);

         for (LotusField field : FIELDS) {
            if (field.cast.level == player.level() && field.closed(tick) && enemy(field.cast.owner, player)) {
               double d = field.crossing(a, b, tick);
               if (d < best) {
                  best = d;
                  selected = field;
               }
            }
         }

         if (selected == null) {
            return false;
         } else {
            CloverLotusCombat.State s = state(player);
            if (tick - s.lastWallSwing < 6L) {
               return false;
            } else {
               s.lastWallSwing = tick;
               action(player);
               int i = selected.sector(a.add(dir.scale(best)));
               selected.health[i] = selected.health[i] - damage * (1.0 - weakness(player));
               if (selected.health[i] <= 0.0) {
                  selected.opensUntil[i] = tick + selected.page.refill();
                  event(selected.cast, "breach", player, selected.centre.add(selected.direction(i).scale(selected.page.radius())), i);
               }

               return true;
            }
         }
      } else {
         return false;
      }
   }

   private static void cutWall(LotusField field, long tick) {
      CloverLotusCombat.Cast c = field.cast;
      CloverLotusKit.Page page = field.page;
      ClashTraits.Cut arc = ClashTraits.get().cut();
      double r = page.radius();
      double reach = arc.reach() + arc.bearer();
      boolean fired = false;

      for (LivingEntity holder : c.level
         .getEntitiesOfClass(
            LivingEntity.class,
            new AABB(field.centre, field.centre).inflate(r + reach, page.height() + 1.0, r + reach),
            e -> SpellCancel.active(e) && ClashIndex.hostile(c.owner, e)
         )) {
         double y = holder.getY() + 1.0;
         if (!(y < field.centre.y) && !(y > field.centre.y + page.height())) {
            int n = (int)Math.ceil((Math.PI * 2) * r / 0.25);

            for (int k = 0; k < n; k++) {
               double a = (Math.PI * 2) * k / n;
               double sx = Math.sin(a);
               double sz = -Math.cos(a);
               int sector = field.sector(field.centre.add(sx, 0.0, sz));
               if (field.opensUntil[sector] <= tick) {
                  for (double d = page.inner(); d <= r; d += 0.25) {
                     Vec3 p = new Vec3(field.centre.x + d * sx, y, field.centre.z + d * sz);
                     if (!(Math.hypot(p.x - holder.getX(), p.z - holder.getZ()) > reach) && SpellCancel.touches(holder, p, p, 0.0)) {
                        ClashContacts.Key key = new ClashContacts.Key(c.owner.getId(), page.move(), c.start, sector);
                        if (SpellCancel.cut(c.level, c.owner, holder, key, p, true, !fired)) {
                           field.opensUntil[sector] = tick + page.refill();
                           field.health[sector] = 0.0;
                           event(c, "breach", holder, field.centre.add(field.direction(sector).scale(r)), sector);
                           fired = true;
                        }
                        break;
                     }
                  }
               }
            }
         }
      }
   }

   private static void trackGardenVisitors(LotusField field, long tick) {
      LotusSkillRules.Leaves b = field.leaves;
      if (!field.dome() && b.tracksGardenVisitors()) {
         CloverLotusCombat.Cast c = field.cast;
         double r = field.reach();
         AABB box = new AABB(field.centre.add(-r, -0.01, -r), field.centre.add(r, field.page.height() + 2.5, r));
         Set<LivingEntity> candidates = new HashSet<>();
         if (c.owner.isAlive() && !c.owner.isRemoved() && c.owner.level() == c.level) {
            candidates.add(c.owner);
         }

         candidates.addAll(c.level.getEntitiesOfClass(LivingEntity.class, box, v -> enemy(c.owner, v)));

         for (int id : List.copyOf(field.visitors.keySet())) {
            if (c.level.getEntity(id) instanceof LivingEntity living) {
               candidates.add(living);
            } else {
               field.visitors.remove(id);
            }
         }

         for (LivingEntity f : candidates) {
            if (f.isAlive() && !f.isRemoved() && f.level() == c.level && (f == c.owner || enemy(c.owner, f))) {
               Vec3 feet = feetOf(f);
               Vec3 last = field.visitors.get(f.getId());
               boolean within = fieldAffects(field, feet, tick);
               if (within) {
                  field.visitors.put(f.getId(), feet);
                  if (last == null) {
                     field.exitedAfterOne.remove(f.getId());
                     CloverLotusCombat.State rs = STATES.get(f);
                     if (f != c.owner
                        && field.left.contains(f.getId())
                        && LotusSkillRules.armsChokingReturn(b, field.returned.containsKey(f.getId()), rs == null ? 0 : rs.exposure.stacks)) {
                        field.returned.put(f.getId(), true);
                     }
                  }
               } else if (last != null) {
                  field.visitors.remove(f.getId());
                  if (!(last.distanceToSqr(feet) < 1.0E-12) && fieldAffects(field, last, tick)) {
                     if (f == c.owner) {
                        if (b.crosswind() && !field.crosswindSpent) {
                           field.crosswindSpent = true;
                           LotusSkillRules.WalkWindow win = LotusSkillRules.nextWalkWindow(tick, b.crosswindBoostPct(), b.crosswindDurationTicks());
                           state(f).crosswind = win;
                           if (f instanceof ServerPlayer sp) {
                              Map<String, String> data = Map.of(
                                 "move",
                                 "lotus_smoke_garden",
                                 "cast",
                                 String.valueOf(c.start),
                                 "fromTick",
                                 String.valueOf(win.from()),
                                 "untilTick",
                                 String.valueOf(win.until()),
                                 "pct",
                                 fmt(win.pct()),
                                 "visibility",
                                 "party"
                              );
                              replaceCue(sp, "crosswind", sp, new SkillCue(b.crosswindDurationTicks() + 1, sp.position(), sp.yBodyRot, false, data));
                           }
                        }
                     } else {
                        field.left.add(f.getId());
                        CloverLotusCombat.State fs = STATES.get(f);
                        if (b.shallowBreath() && Integer.valueOf(1).equals(field.pulsed.get(f.getId()))) {
                           field.exitedAfterOne.add(f.getId());
                        }

                        if (b.eveningDew() && fs != null && fs.exposure.stacks > 0 && fs.exposure.matchesSoleDew(c.owner.getId(), c.start)) {
                           fs.exposure.cleanDelay = b.eveningDewDecayAddTicks();
                           if (c.owner instanceof ServerPlayer sp) {
                              if (fs.dewCueOwner != null && fs.dewCueOwner != sp) {
                                 CloverSkills.endCue(fs.dewCueOwner, "evening_dew", f);
                              }

                              fs.dewCueOwner = sp;
                              int cueTicks = LotusSkillRules.clingingAshCueTicks(CloverLotusKit.exposure().decay(), fs.exposure.cleanDelay);
                              double[] towardCaster = LotusSkillRules.horizontalHeading(feet.x, feet.z, c.owner.getX(), c.owner.getZ());
                              Map<String, String> data = Map.of(
                                 "move",
                                 "lotus_smoke_garden",
                                 "cast",
                                 String.valueOf(c.start),
                                 "cleanDelay",
                                 String.valueOf(fs.exposure.cleanDelay),
                                 "towardX",
                                 fmt(towardCaster[0]),
                                 "towardZ",
                                 fmt(towardCaster[1]),
                                 "visibility",
                                 "party"
                              );
                              replaceCue(sp, "evening_dew", f, new SkillCue(cueTicks, feet, f.yBodyRot, false, data));
                           }
                        }
                     }
                  }
               }
            } else {
               field.visitors.remove(f.getId());
            }
         }
      }
   }

   private static void fields() {
      for (LotusField field : List.copyOf(FIELDS)) {
         if (!field.dome() && field.leaves.tracksGardenVisitors()) {
            trackGardenVisitors(field, now(field.cast.owner));
         }
      }

      Map<LivingEntity, List<LotusField>> occupied = new HashMap<>();

      for (LotusField fieldx : List.copyOf(FIELDS)) {
         CloverLotusCombat.Cast c = fieldx.cast;
         long tick = now(c.owner);
         CloverStats.recordSpell(c.owner);

         for (int i = 0; i < fieldx.opensUntil.length; i++) {
            if (fieldx.opensUntil[i] != 0L && fieldx.opensUntil[i] <= tick) {
               fieldx.opensUntil[i] = 0L;
               fieldx.health[i] = fieldx.page.breachDamage();
               event(c, "refill", null, fieldx.centre.add(fieldx.direction(i).scale(fieldx.page.radius())), i);
            }
         }

         if (fieldx.dome() && fieldx.closed(tick) && SpellCancel.used()) {
            cutWall(fieldx, tick);
         }

         double r = fieldx.reach();
         AABB box = new AABB(fieldx.centre.add(-r, -0.01, -r), fieldx.centre.add(r, fieldx.page.height() + 2.5, r));
         if (c.owner instanceof ServerPlayer caster) {
            for (DrillProp prop : QuestTargets.candidates(caster, box)) {
               if (!fieldx.contactedProps.contains(prop.getId())) {
                  AABB face = prop.getBoundingBox();
                  Vec3 nearest = new Vec3(
                     Math.clamp(fieldx.centre.x, face.minX, face.maxX),
                     Math.clamp(fieldx.centre.y, face.minY, face.maxY),
                     Math.clamp(fieldx.centre.z, face.minZ, face.maxZ)
                  );
                  if (fieldx.contains(nearest, tick) && prop.visibleFrom(caster, fieldx.centre.add(0.0, 0.4, 0.0))) {
                     fieldx.contactedProps.add(prop.getId());
                     QuestTargets.onSpellContact(caster, prop);
                  }
               }
            }
         }

         Set<Integer> sensed = new HashSet<>();

         for (LivingEntity e : c.level.getEntitiesOfClass(LivingEntity.class, box, v -> enemy(c.owner, v))) {
            CloverLotusCombat.State s = STATES.get(e);
            Vec3 feet = s != null && s.bind != null ? s.feet : e.position();
            if (fieldAffects(fieldx, feet, tick)) {
               occupied.computeIfAbsent(e, keyx -> new ArrayList<>()).add(fieldx);
               if (fieldx.dome()
                  && fieldx.closed(tick)
                  && c.owner instanceof ServerPlayer caster
                  && (s == null || s.cloak == null)
                  && SpellClip.clear(c.level, c.owner.getEyePosition(), e.getEyePosition(), c.owner)) {
                  sensed.add(e.getId());
                  if (!fieldx.sensed.contains(e.getId())) {
                     CloverLotusEventPayload.sendTo(caster, c.owner, c.page.move(), c.start, "sense", e, feet, 1);
                  }
               }
            }
         }

         if (c.owner instanceof ServerPlayer casterx) {
            for (int old : fieldx.sensed) {
               if (!sensed.contains(old)) {
                  PacketDistributor.sendToPlayer(
                     casterx,
                     new CloverLotusEventPayload(c.owner.getId(), c.page.move(), c.start, "sense", old, fieldx.centre, 0, tick),
                     new CustomPacketPayload[0]
                  );
               }
            }
         }

         fieldx.sensed = sensed;
         if (fieldx.dome() && fieldx.closed(tick) && tick % 5L == 0L) {
            for (Mob mob : c.level.getEntitiesOfClass(Mob.class, box.inflate(24.0), m -> m.getTarget() != null)) {
               if (!canTarget(mob, mob.getTarget())) {
                  mob.setTarget(null);
               }
            }
         }
      }

      for (LivingEntity ex : occupied.keySet()) {
         state(ex);
      }

      Map<LotusField, List<CloverLotusCombat.DeferredThird>> thirds = new LinkedHashMap<>();

      for (Entry<LivingEntity, CloverLotusCombat.State> entry : List.copyOf(STATES.entrySet())) {
         LivingEntity ex = entry.getKey();
         CloverLotusCombat.State s = entry.getValue();
         if (ex.isAlive() && !ex.isRemoved()) {
            long tick = now(ex);
            List<LotusField> included = occupied.getOrDefault(ex, List.of());
            boolean hadDelay = s.exposure.hasCleanDelay();
            if (!included.isEmpty()) {
               if (included.size() == 1 && !included.getFirst().dome() && included.getFirst().leaves.eveningDew()) {
                  LotusField sole = included.getFirst();
                  s.exposure.recordSoleDew(sole.cast.owner.getId(), sole.cast.start);
               } else {
                  s.exposure.clearSoleDew();
               }
            }

            List<LotusField> contacts = LotusSmokeRules.contacts(included, ex.getId());
            boolean contact = !contacts.isEmpty() && s.exposure.contactOpen(tick);
            boolean hot = !LotusSmokeRules.hot(included, tick).isEmpty();
            List<LotusField> live = contact ? contacts : LotusSmokeRules.live(included, ex.getId(), tick);
            if (included.stream().anyMatch(f -> !f.dome())) {
               s.gardenUntil = LotusSmokeRules.gardenSlowUntil(tick);
            }

            boolean seeping = s.bind != null && s.bind.leaves.seepingCross();
            if (seeping) {
               int seepStacks = LotusSkillRules.seepCrossStacks(tick, s.bindAt, s.bind.leaves, s.exposure.stacks, CloverLotusKit.exposure().max());
               s.exposure.seepTo(seepStacks, tick);
            }

            boolean pulsed = s.exposure.advance(!included.isEmpty(), seeping, tick, contact, !live.isEmpty(), hot);
            if (hadDelay && !s.exposure.hasCleanDelay() && s.dewCueOwner != null) {
               if (!s.dewCueOwner.isRemoved()) {
                  CloverSkills.endCue(s.dewCueOwner, "evening_dew", ex);
               }

               s.dewCueOwner = null;
            }

            if (pulsed) {
               LotusField chosen = live.stream()
                  .min(
                     Comparator.<LotusField>comparingDouble(f -> -f.page.pulse().get(s.exposure.stacks - 1) * CloverMagnaCombat.power(f.cast.owner))
                        .thenComparingLong(f -> f.cast.start + f.page.opens())
                        .thenComparing(f -> f.cast.owner.getUUID())
                  )
                  .orElseThrow();
               int count = chosen.pulsed.merge(ex.getId(), 1, Integer::sum);
               if (count == 1) {
                  chosen.firstContact.putIfAbsent(ex.getId(), tick);
               }

               if (chosen.leaves.greyFurrow() && !chosen.furrowSpent && count == 3) {
                  thirds.computeIfAbsent(chosen, ignored -> new ArrayList<>()).add(new CloverLotusCombat.DeferredThird(ex, s.exposure.stacks));
               } else {
                  applyFieldPulse(chosen, ex, s.exposure.stacks, tick);
               }
            }

            if (ex.isAlive() && STATES.get(ex) == s) {
               HashSet<LotusField> walls = new HashSet<>();

               for (LotusField f : included) {
                  if (f.dome() && f.centre.subtract(ex.position()).horizontalDistance() >= f.page.inner()) {
                     walls.add(f);
                  }
               }

               CloverLotusKit.Page dome = CloverLotusKit.page("lotus_degenerate_kings_smoke_prison");
               if (!walls.isEmpty() && !s.walls.containsAll(walls)) {
                  if (s.slowReset <= tick) {
                     s.slows = 0;
                  }

                  int span = (int)Math.round(dome.slowTicks() * dome.slowRepeat().get(Math.min(s.slows, dome.slowRepeat().size() - 1)));
                  if (span > 0) {
                     s.slows++;
                     s.slowReset = tick + dome.slowReset();
                     if (tick + span >= s.slowUntil) {
                        s.slowUntil = tick + span;
                        s.slowDuration = span;
                     }
                  }
               }

               s.walls = walls;
               if (walls.isEmpty()) {
                  s.slowUntil = 0L;
               }

               if (s.cloak != null && tick >= s.concealUntil) {
                  reveal(ex, s);
               }

               if (s.bind != null && !Binds.isBound(ex)) {
                  free(ex, s, LotusSmokeRules.freeCode(s.struggles));
               }

               if (s.bind != null && SpellCancel.used()) {
                  CloverLotusCombat.Cast bind = s.bind;
                  ClashContacts.Key key = new ClashContacts.Key(bind.owner.getId(), bind.page.move(), bind.start, ex.getId());
                  Vec3 centre = ex.getBoundingBox().getCenter();
                  if (SpellCancel.field(bind.owner, key, centre, centre, ex.getBbWidth() * 0.5 + 0.2, false, true) != null) {
                     free(ex, s, 4);
                  }
               }

               pruneSkillState(ex, s, tick);
               update(ex, s);
               if (s.casting == null
                  && s.riding == null
                  && s.bind == null
                  && s.landAt == 0L
                  && s.cloak == null
                  && s.immune <= tick
                  && s.revealed <= tick
                  && !s.exposure.inside
                  && s.exposure.stacks == 0
                  && s.slowReset <= tick
                  && s.gardenUntil <= tick
                  && s.lastAction < tick
                  && s.lastWallSwing + 6L <= tick
                  && s.coughs.isEmpty()
                  && s.backWard == null
                  && s.palmWard == null
                  && s.ribbon == null
                  && s.crosswind == null
                  && s.dewCueOwner == null) {
                  STATES.remove(ex);
               }
            }
         } else {
            forget(ex);
         }
      }

      if (!thirds.isEmpty()) {
         for (Entry<LotusField, List<CloverLotusCombat.DeferredThird>> entryx : thirds.entrySet()) {
            LotusField fieldx = entryx.getKey();
            List<CloverLotusCombat.DeferredThird> pulses = entryx.getValue();
            pulses.sort(
               (a, b) -> LotusSkillRules.<String>thirdPulseOrder()
                  .compare(
                     new LotusSkillRules.ThirdPulseCandidate<>(a.victim.getUUID().toString(), field.firstContact.getOrDefault(a.victim.getId(), Long.MAX_VALUE)),
                     new LotusSkillRules.ThirdPulseCandidate<>(b.victim.getUUID().toString(), field.firstContact.getOrDefault(b.victim.getId(), Long.MAX_VALUE))
                  )
            );

            for (CloverLotusCombat.DeferredThird d : pulses) {
               if (d.victim.isAlive() && !d.victim.isRemoved() && FIELDS.contains(fieldx)) {
                  applyFieldPulse(fieldx, d.victim, d.stacks, now(fieldx.cast.owner));
               }
            }
         }
      }
   }

   private static boolean ownerHoldsLotus(@Nullable ServerPlayer owner) {
      return owner != null && !owner.isRemoved() && "lotus".equals(CloverSkills.equippedBookId(owner));
   }

   private static void pruneSkillState(LivingEntity e, CloverLotusCombat.State s, long tick) {
      Iterator<Entry<Integer, CloverLotusCombat.CoughEntry>> cit = s.coughs.entrySet().iterator();

      while (cit.hasNext()) {
         CloverLotusCombat.CoughEntry ce = cit.next().getValue();
         if (!ce.charge.activeAt(tick) || !ownerHoldsLotus(ce.ownerRef)) {
            if (ce.ownerRef != null && !ce.ownerRef.isRemoved() && !ownerHoldsLotus(ce.ownerRef)) {
               CloverSkills.endCue(ce.ownerRef, "coughing_fit", e);
            }

            cit.remove();
         }
      }

      if (s.backWard != null && !s.backWard.activeAt(tick)) {
         s.backWard = null;
         if (s.backWardCueActive && e instanceof ServerPlayer sp) {
            CloverSkills.endCue(sp, "smoke_at_my_back", sp);
         }

         s.backWardCueActive = false;
      }

      if (s.palmWard != null && (!s.palmWard.charge.activeAt(tick) || !ownerHoldsLotus(s.palmWard.ownerRef))) {
         s.palmWard = null;
         if (s.palmWardCueOwner != null) {
            if (!s.palmWardCueOwner.isRemoved()) {
               CloverSkills.endCue(s.palmWardCueOwner, "open_palm", e);
            }

            s.palmWardCueOwner = null;
         }
      }

      if (s.dewCueOwner != null && !ownerHoldsLotus(s.dewCueOwner)) {
         if (!s.dewCueOwner.isRemoved()) {
            CloverSkills.endCue(s.dewCueOwner, "evening_dew", e);
         }

         s.dewCueOwner = null;
         s.exposure.clearCleanDelay();
      }

      if (s.ribbon != null && tick >= s.ribbon.until()) {
         s.ribbon = null;
      }

      if (s.crosswind != null && tick >= s.crosswind.until()) {
         s.crosswind = null;
      }
   }

   private static void applyFieldPulse(LotusField field, LivingEntity e, int stacks, long tick) {
      CloverLotusCombat.Cast c = field.cast;
      int count = field.pulsed.getOrDefault(e.getId(), 1);
      double base = CloverMimosaCombat.spellDamage(
         c.owner, c.page.pulse().get(stacks - 1).intValue() * CloverMagnaCombat.power(c.owner), c.page.move(), c.start
      );
      LotusSkillRules.PulseOutcome res = LotusSkillRules.fieldPulsePower(field.leaves, count, field.pulsed.size(), field.furrowSpent, base);
      if (res.furrowTriggered()) {
         field.furrowSpent = true;
      }

      double amount = res.amount();
      if (Boolean.TRUE.equals(field.returned.get(e.getId()))) {
         field.returned.put(e.getId(), false);
         amount += field.leaves.chokingReturnBonusHp();
      }

      event(c, "pulse", e, e.position(), stacks);
      gardenFeedback(field, e, count, tick);
      float before = e.getHealth();
      pulseDamage(c, e, amount);
      if (c.page.move().equals("lotus_smoke_garden") && e.getHealth() < before) {
         boolean last = count >= c.page.cap();
         HitFeelSend.landed(
            c.level,
            c.owner,
            e,
            new Strike((float)amount, -1, 0.0, Strike.Kind.MOVE, 0.0, field.centre),
            "lotus_smoke_garden",
            c.start,
            last ? new HitFeelKey("", -1, true) : null,
            false,
            tick
         );
      }
   }

   private static void gardenFeedback(LotusField field, LivingEntity target, int count, long tick) {
      LotusSkillRules.Leaves b = field.leaves;
      if (!b.isEmpty() && field.cast.owner instanceof ServerPlayer sp && CloverSkills.enabled()) {
         CloverLotusCombat.Cast c = field.cast;
         if (count == 1 && b.coughingFit()) {
            long until = tick + b.coughingFitWindowTicks();
            state(target).coughs.put(sp.getId(), new CloverLotusCombat.CoughEntry(sp, new LotusSkillRules.CoughCharge(until, b.coughingFitReduceHp())));
            Map<String, String> data = Map.of("move", "lotus_smoke_garden", "cast", String.valueOf(c.start), "ownerId", String.valueOf(sp.getId()));
            replaceCue(sp, "coughing_fit", target, new SkillCue(27, target.position(), target.yBodyRot, false, data));
         }

         if (count == 3 && b.bitterCrop() && b.bitterCropThirdBonusHp() > 0.0) {
            Vec3 fallbackHeading = c.heading;
            LotusSkillRules.SiphonVector vec = LotusSkillRules.finalBreathVector(
               sp.getX(), sp.getZ(), target.getX(), target.getZ(), fallbackHeading.x, fallbackHeading.z
            );
            Vec3 op = sp.position();
            Map<String, String> data = Map.of(
               "move",
               "lotus_smoke_garden",
               "cast",
               String.valueOf(c.start),
               "towardX",
               fmt(vec.towardX()),
               "towardZ",
               fmt(vec.towardZ()),
               "distance",
               fmt(vec.distance()),
               "ownerX",
               fmt(op.x),
               "ownerY",
               fmt(op.y),
               "ownerZ",
               fmt(op.z),
               "visibility",
               "party"
            );
            replaceCue(sp, "bitter_crop", target, new SkillCue(18, target.position(), target.yBodyRot, false, data));
         }

         if (count == 3 && b.sootRibbon() && !field.sootSpent) {
            field.sootSpent = true;
            LotusSkillRules.WalkWindow win = LotusSkillRules.nextWalkWindow(tick, b.sootRibbonBoostPct(), b.sootRibbonRecoveryTicks());
            CloverLotusCombat.State ownerState = state(sp);
            ownerState.ribbon = win;
            Map<String, String> data = Map.of(
               "move",
               "lotus_smoke_garden",
               "cast",
               String.valueOf(c.start),
               "fromTick",
               String.valueOf(win.from()),
               "untilTick",
               String.valueOf(win.until()),
               "pct",
               fmt(win.pct()),
               "visibility",
               "party"
            );
            replaceCue(sp, "soot_ribbon", sp, new SkillCue(b.sootRibbonRecoveryTicks() + 1, sp.position(), sp.yBodyRot, false, data));
            update(sp, ownerState);
         }
      }
   }

   private static void pulseDamage(CloverLotusCombat.Cast c, LivingEntity e, double damage) {
      DamageSource source = new DamageSource(c.level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(SMOKE), c.owner, c.owner);
      int invulnerable = e.invulnerableTime;

      try {
         e.hurtServer(c.level, source, (float)Math.max(0.0, damage));
      } finally {
         e.invulnerableTime = invulnerable;
      }
   }

   private static void update(LivingEntity e, CloverLotusCombat.State s) {
      long t = now(e);
      if (CloverSkills.enabled() && e instanceof ServerPlayer sp && !"lotus".equals(CloverSkills.equippedBookId(sp))) {
         clearOwnedTempSkills(sp, s);
      }

      double cast = s.casting == null ? 1.0 : s.casting.page.speed(t - s.casting.start, s.casting.leaves);
      boolean inWalkWindow = s.casting != null && LotusSkillRules.isInWalkWindow(s.casting.page, t - s.casting.start);
      if (s.riding != null) {
         cast = 0.0;
      }

      double slow = LotusSmokeRules.slowFactor(t, s.slowUntil, s.gardenUntil);
      if (cast < 1.0 || inWalkWindow || slow < 1.0) {
         e.setSprinting(false);
      }

      double speed = cast * slow;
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

      applySkillSpeed(e, s, t + 1L, cast);
      if (cast < 1.0 || inWalkWindow) {
         e.setJumping(false);
      }

      if (cast == 0.0 && s.riding == null && s.casting != null) {
         if (s.casting.plant == null) {
            s.casting.plant = e.position();
            s.casting.plantYaw = e.yBodyRot;
         }

         e.setYBodyRot(s.casting.plantYaw);
         Vec3 plant = s.casting.plant;
         if (plant.subtract(e.position()).horizontalDistanceSqr() > 0.0025) {
            place(e, new Vec3(plant.x, e.getY(), plant.z));
         }

         e.setDeltaMovement(0.0, Math.min(0.0, e.getDeltaMovement().y), 0.0);
         if (e instanceof Mob m) {
            m.getNavigation().stop();
         }
      }

      long bound = 0L;
      if (s.bind != null && e.level() != s.bind.level) {
         free(e, s, 5);
      } else {
         if (s.bind != null) {
            bound = CombatState.of(e).clock.bindUntil;
            Vec3 desired = pin(e, s.feet, 2.4 * Math.min(1.0, (t - s.bindAt) / 10.0));
            if (e.position().distanceToSqr(desired) > 1.0E-4) {
               place(e, desired);
            }

            e.setDeltaMovement(Vec3.ZERO);
            e.fallDistance = 0.0;
            if (e instanceof Mob m) {
               m.getNavigation().stop();
            }
         } else if (s.landAt > 0L) {
            long age = t - s.landAt;
            Vec3 ground = LotusCart.ground((ServerLevel)e.level(), e.position(), 5.0, e.getBbWidth() * 0.5, e.getBbHeight());
            if (ground != null) {
               Vec3 target = new Vec3(e.getX(), ground.y + s.landHeight * Math.max(0.0, 1.0 - age / 7.0), e.getZ());
               if (e.position().distanceToSqr(target) > 1.0E-4) {
                  place(e, target);
               }
            }

            e.fallDistance = 0.0;
            if (age >= 7L) {
               s.landAt = 0L;
            }
         }

         long dome = s.slowUntil > t ? s.slowUntil : 0L;
         long garden = s.gardenUntil > t ? s.gardenUntil : 0L;
         boolean smoke = garden > dome;
         CloverLotusStatus.set(
            e,
            s.exposure.stacks,
            !s.exposure.inside && s.exposure.stacks <= 0 ? 0L : s.exposure.next,
            s.exposure.inside,
            smoke ? garden : dome,
            bound,
            s.immune > t ? s.immune : 0L,
            s.concealUntil,
            s.revealed > t ? s.revealed : 0L,
            (float)cast,
            s.riding != null,
            smoke ? CloverLotusKit.page("lotus_smoke_garden").slowLinger() + 1 : s.slowDuration,
            s.exposure.stacks > 0 ? s.exposure.decaySpan() : 0
         );
      }
   }

   private static void applySkillSpeed(LivingEntity e, CloverLotusCombat.State s, long moveTick, double cast) {
      double skillBonus = 0.0;
      if (cast > 0.0 && s.riding == null && !e.isSprinting() && e.onGround()) {
         double walk = s.ribbon != null && s.ribbon.activeAt(moveTick) ? s.ribbon.pct() / 100.0 : 0.0;
         double strafe = s.crosswind != null && s.crosswind.activeAt(moveTick) ? s.crosswind.pct() / 100.0 : 0.0;
         double extra = Math.max(0.0, strafe - walk);
         skillBonus = walk;
         if (extra > 0.0 && e instanceof ServerPlayer sp) {
            Input in = sp.getLastClientInput();
            boolean side = in.left() ^ in.right();
            boolean fwd = in.forward() ^ in.backward();
            if (side && !fwd) {
               skillBonus = walk + extra;
            } else if (side) {
               skillBonus = Math.hypot(1.0 + walk, 1.0 + walk + extra) / Math.sqrt(2.0) - 1.0;
            }
         }
      }

      if (skillBonus != s.appliedSkillSpeed) {
         AttributeInstance attr = e.getAttribute(Attributes.MOVEMENT_SPEED);
         if (attr != null) {
            if (skillBonus == 0.0) {
               attr.removeModifier(SKILL_SPEED);
            } else {
               attr.addOrUpdateTransientModifier(new AttributeModifier(SKILL_SPEED, skillBonus, Operation.ADD_MULTIPLIED_TOTAL));
            }
         }

         s.appliedSkillSpeed = skillBonus;
      }
   }

   private static void clearOwnedTempSkills(ServerPlayer owner, CloverLotusCombat.State ownState) {
      boolean liveOwner = !owner.isRemoved();
      if (liveOwner) {
         if (ownState.ribbon != null) {
            CloverSkills.endCue(owner, "soot_ribbon", owner);
         }

         if (ownState.crosswind != null) {
            CloverSkills.endCue(owner, "crosswind", owner);
         }

         if (ownState.backWardCueActive) {
            CloverSkills.endCue(owner, "smoke_at_my_back", owner);
         }
      }

      ownState.ribbon = null;
      ownState.crosswind = null;
      ownState.backWard = null;
      ownState.backWardCueActive = false;
      int ownerId = owner.getId();

      for (Entry<LivingEntity, CloverLotusCombat.State> entry : STATES.entrySet()) {
         LivingEntity target = entry.getKey();
         CloverLotusCombat.State other = entry.getValue();
         if (other.coughs.remove(ownerId) != null && liveOwner) {
            CloverSkills.endCue(owner, "coughing_fit", target);
         }

         if (other.palmWard != null && other.palmWard.ownerId == ownerId) {
            if (liveOwner) {
               CloverSkills.endCue(owner, "open_palm", target);
            }

            other.palmWard = null;
            other.palmWardCueOwner = null;
         }

         if (other.dewCueOwner == owner) {
            if (liveOwner) {
               CloverSkills.endCue(owner, "evening_dew", target);
            }

            other.dewCueOwner = null;
            other.exposure.clearCleanDelay();
         }
      }
   }

   private static Vec3 pin(LivingEntity e, Vec3 feet, double lift) {
      for (double l = lift; l > 1.0E-6; l -= 0.2) {
         Vec3 p = feet.add(0.0, l, 0.0);
         if (!e.level().getBlockCollisions(e, e.getBoundingBox().move(p.subtract(e.position())).deflate(0.001)).iterator().hasNext()) {
            return p;
         }
      }

      return feet;
   }

   static void tick() {
      ensureDamageBus();
      VISIBLE.removeIf(cx -> now(cx.owner) > cx.visualEnd || !cx.owner.isAlive() || cx.owner.isRemoved() || cx.owner.level() != cx.level);
      if (!CASTS.isEmpty() || !STATES.isEmpty()) {
         for (CloverLotusCombat.Cast c : List.copyOf(CASTS)) {
            if (c.owner.isAlive() && !c.owner.isRemoved() && c.owner.level() == c.level) {
               CloverStats.recordSpell(c.owner);
               advance(c);
            } else {
               forget(c.owner);
            }
         }

         fields();
      }
   }

   static int ordinarySlowRemaining(LivingEntity e) {
      CloverLotusCombat.State s = STATES.get(e);
      return s == null ? 0 : (int)Math.max(0L, s.slowUntil - now(e));
   }

   static void trimOrdinarySlow(LivingEntity e, int trimTicks) {
      if (trimTicks > 0) {
         CloverLotusCombat.State s = STATES.get(e);
         if (s != null) {
            long now = now(e);
            if (s.slowUntil > now) {
               s.slowUntil = Math.max(now, s.slowUntil - trimTicks);
               if (s.slowUntil <= now) {
                  s.slowUntil = 0L;
               }

               update(e, s);
            }
         }
      }
   }

   static void forget(LivingEntity e) {
      VISIBLE.removeIf(c -> c.owner == e);

      for (CloverLotusCombat.Cast c : List.copyOf(CASTS)) {
         if (c.owner == e) {
            finish(c, !c.page.move().equals("lotus_degenerate_kings_smoke_prison") && !c.page.move().equals("lotus_smoke_garden") ? "drop" : "endField");
         } else if (c.cart != null) {
            for (int i = 1; i < c.cart.seats.length; i++) {
               if (c.cart.seats[i] == e) {
                  dismount(c, i, false);
               }
            }
         }
      }

      for (Entry<LivingEntity, CloverLotusCombat.State> entry : List.copyOf(STATES.entrySet())) {
         CloverLotusCombat.State s = entry.getValue();
         LivingEntity target = entry.getKey();
         if (s.bind != null && (s.bind.owner == e || target == e)) {
            free(target, s, 5);
         }

         if (s.cloak != null && (s.cloak.owner == e || target == e)) {
            reveal(target, s);
         }

         if (s.coughs.remove(e.getId()) != null && e instanceof ServerPlayer sp && !sp.isRemoved()) {
            CloverSkills.endCue(sp, "coughing_fit", target);
         }

         if (s.palmWard != null && (s.palmWard.ownerId == e.getId() || target == e)) {
            if (s.palmWardCueOwner != null && !s.palmWardCueOwner.isRemoved()) {
               CloverSkills.endCue(s.palmWardCueOwner, "open_palm", target);
            }

            s.palmWardCueOwner = null;
            s.palmWard = null;
         }

         if (s.dewCueOwner == e) {
            if (!s.dewCueOwner.isRemoved()) {
               CloverSkills.endCue(s.dewCueOwner, "evening_dew", target);
            }

            s.dewCueOwner = null;
            s.exposure.clearCleanDelay();
         }
      }

      CloverLotusCombat.State sx = STATES.remove(e);
      if (sx != null) {
         if (e instanceof ServerPlayer sp && !sp.isRemoved()) {
            if (sx.backWardCueActive) {
               CloverSkills.endCue(sp, "smoke_at_my_back", sp);
            }

            if (sx.ribbon != null) {
               CloverSkills.endCue(sp, "soot_ribbon", sp);
            }

            if (sx.crosswind != null) {
               CloverSkills.endCue(sp, "crosswind", sp);
            }
         }

         if (sx.dewCueOwner != null && !sx.dewCueOwner.isRemoved()) {
            CloverSkills.endCue(sx.dewCueOwner, "evening_dew", e);
         }

         AttributeInstance attr = e.getAttribute(Attributes.MOVEMENT_SPEED);
         if (attr != null) {
            attr.removeModifier(SPEED);
            attr.removeModifier(SKILL_SPEED);
         }

         CloverLotusStatus.set(e, 0, 0L, false, 0L, 0L, 0L, 0L, 0L, 1.0F, false, 0, 0);
      }
   }

   static void clear() {
      CASTS.clear();
      FIELDS.clear();
      VISIBLE.clear();
      STATES.clear();
   }

   public static void clearForQa(LivingEntity... actors) {
      for (LivingEntity a : actors) {
         if (a != null) {
            for (CloverLotusCombat.Cast c : List.copyOf(VISIBLE)) {
               if (c.owner == a) {
                  CloverCastService.dropLotus(a, c.start, true);
               }
            }

            for (CloverLotusCombat.Cast cx : List.copyOf(CASTS)) {
               if (cx.owner == a) {
                  CloverCastService.dropLotus(a, cx.start, true);
               }
            }

            forget(a);
            Binds.free(a);
            CombatState cs = CombatState.peek(a);
            if (cs != null) {
               cs.clock.bindUntil = Long.MIN_VALUE;
               cs.clock.bindFreeUntil = Long.MIN_VALUE;
            }
         }
      }
   }

   public static boolean crossLockedForQa(LivingEntity owner) {
      for (CloverLotusCombat.Cast c : CASTS) {
         if (c.owner == owner && c.crossLocked) {
            return true;
         }
      }

      return false;
   }

   @Nullable
   public static Vec3 lockedTargetForQa(LivingEntity owner) {
      for (CloverLotusCombat.Cast c : CASTS) {
         if (c.owner == owner && c.target != null) {
            return c.target;
         }
      }

      return null;
   }

   public static void seedExposureForQa(LivingEntity target, int stacks) {
      CloverLotusCombat.State s = state(target);
      long now = now(target);
      s.exposure.stacks = Math.max(0, Math.min(CloverLotusKit.exposure().max(), stacks));
      s.exposure.inside = false;
      s.exposure.cleanDelay = 0;
      s.exposure.next = now + CloverLotusKit.exposure().decay();
      update(target, s);
   }

   public static boolean forceStruggleFreeForQa(LivingEntity victim) {
      CloverLotusCombat.State s = STATES.get(victim);
      if (s != null && s.bind != null) {
         s.struggles = Math.max(1, s.struggles + 1);
         free(victim, s, 2);
         return true;
      } else {
         return false;
      }
   }

   static final class Cast {
      final LivingEntity owner;
      final ServerLevel level;
      final CloverLotusKit.Page page;
      final long start;
      final Supplier<Vec3> aim;
      final Vec3 heading;
      final LotusSkillRules.Leaves leaves;
      long processed = Long.MIN_VALUE;
      Vec3 from;
      Vec3 target;
      Vec3 plant;
      float plantYaw;
      LivingEntity preferred;
      LotusCart cart;
      CastStartPayload opening;
      CastAimPayload locked;
      long visualEnd;
      long tellAt;
      int tellTicks;
      final List<CloverLotusEventPayload> outcomes = new ArrayList<>();
      double paid;
      boolean committed;
      boolean marked;
      boolean moved;
      boolean wasMoving;
      boolean struck;
      boolean lockedTellSent;
      boolean crossLocked;
      boolean crossBodySeen;
      boolean looseSleevesCueActive;

      Cast(LivingEntity owner, CloverLotusKit.Page page, long start, Vec3 heading, Supplier<Vec3> aim, double paid, LotusSkillRules.Leaves leaves) {
         this.owner = owner;
         this.level = (ServerLevel)owner.level();
         this.page = page;
         this.start = start;
         this.heading = heading;
         this.aim = aim;
         this.paid = paid;
         this.leaves = leaves == null ? LotusSkillRules.Leaves.EMPTY : leaves;
      }
   }

   private record CoughEntry(ServerPlayer ownerRef, LotusSkillRules.CoughCharge charge) {
   }

   private record CrossDesired(@Nullable Vec3 point, @Nullable LivingEntity target) {
   }

   private record DeferredThird(LivingEntity victim, int stacks) {
   }

   private record PalmWard(int ownerId, ServerPlayer ownerRef, LotusSkillRules.WardCharge charge) {
   }

   private static final class State {
      CloverLotusCombat.Cast casting;
      CloverLotusCombat.Cast bind;
      CloverLotusCombat.Cast cloak;
      LotusCart riding;
      Vec3 feet;
      long bindAt;
      long landAt;
      long immune;
      long concealUntil;
      long revealed;
      long slowUntil;
      long slowReset;
      long gardenUntil;
      long lastAction = Long.MIN_VALUE;
      long preHitGuardedBlows = -1L;
      double landHeight;
      double applied = 1.0;
      double appliedSkillSpeed = 0.0;
      int slows;
      int slowDuration;
      int struggles;
      long lastWallSwing = -4611686018427387904L;
      final SmokeExposure exposure = new SmokeExposure();
      Set<LotusField> walls = Set.of();
      final Map<Integer, CloverLotusCombat.CoughEntry> coughs = new HashMap<>();
      LotusSkillRules.WardCharge backWard;
      CloverLotusCombat.PalmWard palmWard;
      LotusSkillRules.WalkWindow ribbon;
      LotusSkillRules.WalkWindow crosswind;
      ServerPlayer dewCueOwner;
      ServerPlayer palmWardCueOwner;
      boolean backWardCueActive;
   }
}
