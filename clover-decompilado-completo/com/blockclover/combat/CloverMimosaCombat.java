package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.aim.SpellClip;
import com.blockclover.combat.ai.FighterDef;
import com.blockclover.combat.ai.FighterDefs;
import com.blockclover.encounter.FightGroups;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.MimosaSkillRules;
import com.blockclover.magic.motion.MimosaFlowerfieldMotion;
import com.blockclover.network.CloverMimosaEventPayload;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverEntities;
import com.blockclover.scaling.PartyLevel;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCue;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.EnemyProfile;
import com.blockclover.stats.XpAwards;
import com.blockclover.worldevent.EventBattle;
import com.blockclover.worldgen.HageWorld;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.common.Tags.EntityTypes;
import org.jspecify.annotations.Nullable;

public final class CloverMimosaCombat {
   private static final Identifier SPEED = BlockClover.id("mimosa_movement");
   private static final List<CloverMimosaCombat.Cast> CASTS = new ArrayList<>();
   private static final Map<LivingEntity, CloverMimosaCombat.State> STATES = new HashMap<>();
   private static final Map<MimosaPlantTarget, CloverMimosaCombat.Cast> TARGETS = new HashMap<>();
   private static final double EPS = 1.0E-6;

   private CloverMimosaCombat() {
   }

   private static CloverMimosaCombat.State state(LivingEntity e) {
      return STATES.computeIfAbsent(e, ignored -> new CloverMimosaCombat.State());
   }

   private static long now(LivingEntity e) {
      return e.level().getGameTime();
   }

   private static boolean ally(LivingEntity a, LivingEntity b) {
      return CloverLotusCombat.ally(a, b);
   }

   private static boolean enemy(LivingEntity a, LivingEntity b) {
      return b.isAlive() && !b.isSpectator() && !ally(a, b) && Combat.canHarm(a, b);
   }

   private static boolean boss(LivingEntity e) {
      return e.is(EntityTypes.BOSSES)
         || e instanceof EnderDragon
         || e instanceof WitherBoss
         || e.hasData(CloverAttachments.ENEMY_PROFILE) && "boss".equals(((EnemyProfile)e.getData(CloverAttachments.ENEMY_PROFILE)).kind());
   }

   public static boolean occupied(LivingEntity e) {
      CloverMimosaCombat.State s = STATES.get(e);
      return s != null && s.shelter != null;
   }

   public static boolean worn(LivingEntity e) {
      CloverMimosaCombat.State s = STATES.get(e);
      return s != null && s.robe != null && s.robe.active;
   }

   public static boolean sustaining(LivingEntity e) {
      CloverMimosaCombat.State s = STATES.get(e);
      return s != null && (s.robe != null && s.robe.active || s.touch != null && s.touch.active);
   }

   @Nullable
   public static Vec3 fieldPoint(LivingEntity owner) {
      CloverMimosaCombat.State s = STATES.get(owner);
      if (s != null) {
         for (CloverMimosaCombat.Cast c : s.casts) {
            if ("mimosa_flowerbud_shot".equals(c.move) && c.field != null && !c.ended) {
               return c.point;
            }
         }
      }

      return null;
   }

   public static boolean hasActiveFieldWarning(LivingEntity owner) {
      CloverMimosaCombat.State s = STATES.get(owner);
      if (s == null) {
         return false;
      } else {
         TellPayload activeTell = Tells.active(owner);
         if (activeTell == null) {
            return false;
         } else {
            for (CloverMimosaCombat.Cast c : s.casts) {
               if ("mimosa_flowerbud_shot".equals(c.move) && c.field != null && !c.ended && activeTell.startTick() == c.land) {
                  return true;
               }
            }

            return false;
         }
      }
   }

   public static boolean handsBusy(LivingEntity e) {
      CloverMimosaCombat.State s = STATES.get(e);
      return s != null && (s.shelter != null || s.touch != null && s.touch.active && !s.touch.auto);
   }

   private static float strikeDamageWithFlat(LivingEntity owner, String move, double baseDamage, double flatBonus) {
      if (flatBonus <= 0.0) {
         return (float)baseDamage;
      } else {
         float focus = RoadTrinkets.spellHit(owner, move, 1.0F);
         return (float)(baseDamage + flatBonus / Math.max(1.0E-6F, focus));
      }
   }

   static int ordinarySlowRemaining(LivingEntity e) {
      CloverMimosaCombat.State s = STATES.get(e);
      return s == null ? 0 : (int)Math.max(0L, s.slowUntil - now(e));
   }

   static void trimOrdinarySlow(LivingEntity e, int trimTicks) {
      if (trimTicks > 0) {
         CloverMimosaCombat.State s = STATES.get(e);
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

   private static SkillBuild castBuild(LivingEntity owner, long start) {
      SkillBuild snap = CloverSkills.ofCast(owner, CloverSkills.castId(start));
      return snap.isEmpty() ? CloverSkills.of(owner) : snap;
   }

   private static void emitCue(CloverMimosaCombat.Cast c, String node, @Nullable Entity subject, int ticks, boolean own, boolean sight, boolean sound) {
      if (c.owner instanceof ServerPlayer caster) {
         Vec3 pos = subject != null ? subject.position() : c.point;
         Map<String, String> data = new HashMap<>(4);
         data.put("move", c.move);
         data.put("start", Long.toString(c.start));
         if (sight) {
            data.put("sight", "1");
         }

         if (sound) {
            data.put("sound", "1");
         }

         CloverSkills.cue(caster, node, subject, new SkillCue(ticks, pos, 0.0F, own, data));
      }
   }

   private static void emitNodeCues(CloverMimosaCombat.Cast c, List<String> nodes, @Nullable Entity subject, int ticks, boolean own, boolean sight) {
      if (!nodes.isEmpty()) {
         List<String> sounded = MimosaSkillRules.soundCueNodes(c.move, nodes);

         for (String node : nodes) {
            emitCue(c, node, subject, ticks, own, sight, sounded.contains(node));
         }
      }
   }

   private static void endCue(CloverMimosaCombat.Cast c, String node, @Nullable Entity subject) {
      if (c.owner instanceof ServerPlayer caster) {
         CloverSkills.endCue(caster, node, subject);
      }
   }

   private static void cueAs(ServerPlayer caster, String move, long castStart, String kind, Entity subject, int ticks) {
      CloverSkills.cue(caster, kind, subject, new SkillCue(ticks, subject.position(), 0.0F, false, Map.of("move", move, "start", Long.toString(castStart))));
   }

   private static void resumeMark(CloverMimosaCombat.State s, long now) {
      if (s.markUnder != null) {
         MimosaSkillRules.MarkSlot slot = MimosaSkillRules.markResume(new MimosaSkillRules.Mark(s.mark, s.markUntil), s.markUnder, now);
         s.mark = slot.top().amount();
         s.markUntil = slot.top().until();
         s.markUnder = slot.under();
      }
   }

   private static boolean vulnerable(CloverMimosaCombat.State s, double amount, long until, long now) {
      resumeMark(s, now);
      MimosaSkillRules.Mark top = s.markUntil > now ? new MimosaSkillRules.Mark(s.mark, s.markUntil) : null;
      MimosaSkillRules.MarkSlot slot = MimosaSkillRules.vulnerable(top, s.markUnder, new MimosaSkillRules.Mark(amount, until), now);
      s.mark = slot.top().amount();
      s.markUntil = slot.top().until();
      s.markUnder = slot.under();
      return slot.took();
   }

   private static void clearDust(LivingEntity target, CloverMimosaCombat.State s) {
      if (s.pollen != null) {
         if (s.pollen.by() instanceof ServerPlayer caster && !caster.isRemoved()) {
            CloverSkills.endCue(caster, "bitter_pollen_dust", target);
         }

         s.pollen = null;
      }
   }

   private static void dust(CloverMimosaCombat.Cast c, LivingEntity t, MimosaSkillRules.Dust d, boolean bloom, long now) {
      if (!bloom) {
         for (Entry<LivingEntity, CloverMimosaCombat.State> entry : STATES.entrySet()) {
            CloverMimosaCombat.Pollen p = entry.getValue().pollen;
            if (p != null && p.by() == c.owner && !p.bloom()) {
               clearDust(entry.getKey(), entry.getValue());
            }
         }
      }

      CloverMimosaCombat.State ts = state(t);
      clearDust(t, ts);
      ts.pollen = new CloverMimosaCombat.Pollen(c.owner, c.move, c.start, now + d.ticks(), d.bonusHp(), bloom);
      emitCue(c, "bitter_pollen_dust", t, d.ticks(), false, false, false);
      if (bloom) {
         emitCue(c, "pollen_bloom_dust", t, 30, false, false, false);
      }
   }

   private static double popPollen(LivingEntity victim, CloverMimosaCombat.State s, LivingEntity attacker, long now) {
      CloverMimosaCombat.Pollen p = s.pollen;
      if (p != null
         && now < p.until()
         && !"mimosa_flowerbud_shot".equals(Combat.currentMove)
         && !"mimosa_magic_flower_guidepost".equals(Combat.currentMove)
         && (attacker == p.by() || ally(attacker, p.by()))) {
         clearDust(victim, s);
         if (p.by() instanceof ServerPlayer caster && !caster.isRemoved()) {
            cueAs(caster, p.move(), p.castStart(), "bitter_pollen", victim, 30);
         }

         return p.bonus();
      } else {
         return 0.0;
      }
   }

   private static void endSwiftCue(LivingEntity target, CloverMimosaCombat.State s) {
      if (s.swiftCueCaster != null) {
         CloverSkills.endCue(s.swiftCueCaster, "walk_beside_me", target);
         s.swiftCueCaster = null;
      }
   }

   private static boolean canAct(LivingEntity e) {
      return e.isAlive() && !e.isRemoved() && !e.isSpectator() && !handsBusy(e) && HitStun.canAct(e) && !Binds.isBound(e);
   }

   private static boolean owns(LivingEntity e, String move) {
      CloverMimosaCombat.State s = STATES.get(e);
      return s != null && s.casts.stream().anyMatch(c -> c.move.equals(move));
   }

   private static double ranged(LivingEntity owner, double range) {
      return range * (worn(owner) ? 1.0 + CloverMimosaKit.page("mimosa_princess_healing_flower_robe").rangeBonus() : 1.0);
   }

   private static Vec3 look(LivingEntity e) {
      Vec3 point = e instanceof ServerPlayer p ? CloverAimServer.aimPoint(p) : null;
      return point == null ? e.getLookAngle() : point.subtract(e.getEyePosition()).normalize();
   }

   private static double alignment(LivingEntity owner, Vec3 point) {
      Vec3 delta = point.subtract(owner.getEyePosition());
      return delta.lengthSqr() < 1.0E-6 ? 1.0 : look(owner).dot(delta.normalize());
   }

   private static boolean inCone(LivingEntity owner, Vec3 point, double degrees) {
      return alignment(owner, point) + 1.0E-6 >= Math.cos(Math.toRadians(degrees));
   }

   private static List<LivingEntity> nearby(CloverMimosaCombat.Cast c, Vec3 p, double range) {
      return c.level
         .getEntitiesOfClass(
            LivingEntity.class,
            AABB.ofSize(p, 2.0 * range, 2.0 * range, 2.0 * range),
            e -> e.isAlive() && !e.isSpectator() && e.position().distanceToSqr(p) <= range * range + 1.0E-6
         );
   }

   @Nullable
   private static Vec3 placement(LivingEntity owner, Vec3 aim) {
      Vec3 eye = owner.getEyePosition();
      Vec3 end = eye.add(aim.subtract(eye).normalize().scale(CloverMimosaKit.placed().range() + eye.distanceTo(owner.position())));
      BlockHitResult hit = SpellClip.clip(owner.level(), eye, end, owner);
      if (hit.getType() == Type.BLOCK && hit.getDirection() == Direction.UP) {
         Vec3 p = hit.getLocation();
         return !(owner.position().distanceToSqr(p) > CloverMimosaKit.placed().range() * CloverMimosaKit.placed().range() + 1.0E-6)
               && owner.level().isLoaded(hit.getBlockPos())
               && owner.level().getFluidState(hit.getBlockPos()).isEmpty()
               && owner.level().noCollision(owner, owner.getBoundingBox().move(p.subtract(owner.position())).deflate(0.001))
            ? p
            : null;
      } else {
         return null;
      }
   }

   public static boolean allows(LivingEntity owner, String move, Vec3 aim) {
      if (canAct(owner) && !owns(owner, move)) {
         CloverMimosaCombat.State s = STATES.get(owner);
         if (s != null && s.ready.getOrDefault(move, 0L) > now(owner)) {
            return false;
         } else {
            if (owner instanceof ServerPlayer player) {
               if (CloverMimosaKit.cooldownLeft(player, move, 0.0F) > 0.0F || !CloverMana.canCast(player)) {
                  return false;
               }

               CloverMimosaKit.Page p = CloverMimosaKit.page(move);
               double minimum = "mimosa_healing_flower_touch".equals(move)
                  ? 0.0
                  : ("mimosa_princess_healing_flower_robe".equals(move) ? p.drain() / 20.0 : p.mana());
               if (!player.isCreative() && CloverMana.current(player) + 1.0E-6 < minimum * CloverStats.derived(player).manaCost()) {
                  return false;
               }
            }

            return !"mimosa_dream_healing_flower_basket".equals(move) || !owner.isShiftKeyDown() || placement(owner, aim) != null;
         }
      } else {
         return false;
      }
   }

   public static void start(LivingEntity owner, String move, long start, Vec3 aim, Supplier<Vec3> liveAim) {
      if (CloverMimosaKit.page(move) != null) {
         boolean placed = "mimosa_dream_healing_flower_basket".equals(move) && owner.isShiftKeyDown();
         Vec3 point = placed ? placement(owner, aim) : owner.position();
         if (point != null) {
            CloverMimosaCombat.Cast c = new CloverMimosaCombat.Cast(owner, move, start, point, liveAim, placed, castBuild(owner, start));
            if ("mimosa_flowerbud_shot".equals(move)) {
               if (!pay(c, c.p.mana())) {
                  return;
               }

               cooldown(c);
            }

            CASTS.add(c);
            CloverMimosaCombat.State s = state(owner);
            s.casts.add(c);
            if ("mimosa_healing_flower_touch".equals(move)) {
               s.touch = c;
            }

            if ("mimosa_princess_healing_flower_robe".equals(move)) {
               s.robe = c;
            }

            if (placed) {
               signal(c, "place", null, 0);
            }
         }
      }
   }

   public static Vec3 lockTruthAim(LivingEntity caster, long start, Vec3 aim) {
      CloverMimosaCombat.State owner = STATES.get(caster);
      if (owner != null) {
         for (CloverMimosaCombat.Cast cast : owner.casts) {
            if (cast.start == start && "mimosa_flower_of_truth".equals(cast.move)) {
               if (caster instanceof ServerPlayer player) {
                  cast.practice = TruthPracticeContact.aimed(player);
               }

               if (cast.practice != null) {
                  return cast.practice.point();
               }

               cast.lockedTruthAim = aim;
               break;
            }
         }
      }

      return aim;
   }

   private static CloverMimosaCombat.Signal signal(CloverMimosaCombat.Cast c, String name, Entity target, int value) {
      boolean regen = "regen".equals(name) || "unregen".equals(name);
      Vec3 pos = regen && target != null ? target.position() : c.point;
      return signalAt(c, name, target, pos, value);
   }

   private static CloverMimosaCombat.Signal signalAt(CloverMimosaCombat.Cast c, String name, @Nullable Entity target, Vec3 pos, int value) {
      long tick = c.level.getGameTime();
      boolean regen = "regen".equals(name) || "unregen".equals(name);
      CloverMimosaCombat.Signal event = new CloverMimosaCombat.Signal(name, target, pos, value, tick);
      if ("shield".equals(name) || "petals".equals(name) || "heal".equals(name) && !c.auto) {
         c.signals.removeIf(s -> s.name.equals(name));
      }

      if (regen) {
         c.signals.removeIf(s -> s.target == target && s.name.equals("regen"));
      }

      if (c.garden != null) {
         c.garden.signals.add(event);
      } else if (!c.ended && !"outline".equals(name) && !"mark".equals(name) && !"unregen".equals(name)) {
         c.signals.add(event);
      }

      if ("outline".equals(name)) {
         for (ServerPlayer observer : c.level.players()) {
            if (ally(c.owner, observer)) {
               send(observer, c, event);
            }
         }
      } else {
         CloverMimosaEventPayload.send(c.owner, c.move, c.start, name, target, pos, value);
      }

      return event;
   }

   private static void send(ServerPlayer tracker, CloverMimosaCombat.Cast c, CloverMimosaCombat.Signal s) {
      CloverMimosaEventPayload.sendTo(tracker, c.owner, c.move, c.start, s.name, s.target, s.pos, s.value, s.tick);
   }

   public static void track(ServerPlayer tracker, LivingEntity entity) {
      for (CloverMimosaCombat.Cast c : CASTS) {
         if (c.owner == entity) {
            for (CloverMimosaCombat.Signal s : c.signals) {
               send(tracker, c, s);
            }
         }
      }

      CloverMimosaCombat.State s = STATES.get(entity);
      if (s != null) {
         if (s.fadingTruth != null && s.fadingTruth.level == tracker.level() && now(entity) < s.truthClearAt) {
            for (CloverMimosaCombat.Signal event : s.fadingTruth.signals) {
               send(tracker, s.fadingTruth, event);
            }
         }

         if (s.marked != null && s.markUntil > now(entity)) {
            send(tracker, s.marked.cast, s.marked.signal);
         }

         if (s.outline != null && s.outline.signal.tick + s.outline.signal.value > now(entity) && ally(s.outline.cast.owner, tracker)) {
            send(tracker, s.outline.cast, s.outline.signal);
         }
      }
   }

   private static void cooldown(CloverMimosaCombat.Cast c) {
      if (c.owner.isAlive() && !c.owner.isRemoved()) {
         if (c.owner instanceof ServerPlayer player) {
            player.getCooldowns().addCooldown(BlockClover.id(c.move), CloverMimosaKit.cooldown(player, c.move));
         } else {
            state(c.owner).ready.put(c.move, now(c.owner) + c.p.cooldown());
         }
      }
   }

   public static boolean releaseTouch(ServerPlayer player) {
      CloverMimosaCombat.State s = STATES.get(player);
      if (s != null && s.touch != null && !s.touch.auto && (s.touch.active || !worn(player))) {
         CloverMimosaCombat.Cast c = s.touch;
         if (!c.active) {
            CloverCastService.cancelMimosa(player, c.start);
         }

         finish(c, "end");
         return true;
      } else {
         return false;
      }
   }

   public static void endRobe(LivingEntity e) {
      CloverMimosaCombat.State s = STATES.get(e);
      if (s != null && s.robe != null) {
         finish(s.robe, "end");
      }
   }

   public static boolean interrupt(LivingEntity e, long start) {
      for (CloverMimosaCombat.Cast c : List.copyOf(CASTS)) {
         if (c.owner == e && c.start == start && (!c.active || "mimosa_healing_flower_touch".equals(c.move))) {
            if (c.auto && c.active && !e.isAlive()) {
               return false;
            } else {
               finish(c, "end");
               return true;
            }
         }
      }

      return false;
   }

   private static void finish(CloverMimosaCombat.Cast c, String reason) {
      finish(c, reason, "break".equals(reason) ? 1 : 0);
   }

   private static void finish(CloverMimosaCombat.Cast c, String reason, int detail) {
      if (!c.ended) {
         c.ended = true;
         if (c.activeMotionCue != null) {
            endCue(c, c.activeMotionCue, c.owner);
            c.activeMotionCue = null;
         }

         if (c.extendedCue && c.target != null) {
            endCue(c, "close_enough", c.target);
            c.extendedCue = false;
         }

         if (c.sprouts != null) {
            for (CloverMimosaCombat.Cast sprout : c.sprouts) {
               finish(sprout, reason, detail);
            }
         }

         if ("mimosa_flowerbud_shot".equals(c.move) && c.field != null) {
            TellPayload activeTell = Tells.active(c.owner);
            if (activeTell != null && activeTell.startTick() == c.land) {
               Tells.drop(c.owner);
            }
         }

         removeSurface(c);
         CloverMimosaCombat.Signal end = signal(
            c,
            c.garden == null ? reason : ("break".equals(reason) ? "sprout_break" : "sprout_end"),
            (Entity)(c.practice == null ? c.target : c.practice.prop()),
            detail
         );
         CASTS.remove(c);
         CloverMimosaCombat.State owner = STATES.get(c.owner);
         if (owner != null) {
            if (c.garden == null && "mimosa_flower_of_truth".equals(c.move) && !c.signals.isEmpty()) {
               CloverGrimoires.Move move = CloverGrimoires.move("mimosa_flower_of_truth");
               if (move != null) {
                  c.signals.add(end);
                  owner.fadingTruth = c;
                  owner.truthClearAt = c.start + move.lastTick() + 1L;
               }
            }

            owner.casts.remove(c);
            if (owner.touch == c) {
               owner.touch = null;
            }

            if (owner.robe == c) {
               owner.robe = null;
            }
         }

         if (c.target != null) {
            CloverMimosaCombat.State target = STATES.get(c.target);
            if (target != null && target.shelter == c) {
               target.shelter = null;
            }

            if (target != null && target.roots == c) {
               target.roots = null;
               if (Binds.isBound(c.target)) {
                  Binds.free(c.target);
                  CombatState.of(c.target).clock.bindFreeUntil = now(c.target) + CombatTable.get().bind().immune();
               }

               CombatState combat = CombatState.peek(c.target);
               if (combat != null) {
                  target.bindFreeUntil = combat.clock.bindFreeUntil;
               }
            }
         }

         if (c.active && ("mimosa_healing_flower_touch".equals(c.move) || "mimosa_princess_healing_flower_robe".equals(c.move))) {
            cooldown(c);
         }

         if (c.garden == null && !"mimosa_princess_healing_flower_robe".equals(c.move)) {
            CloverCastService.releaseMimosaRecovery(c.owner, c.start);
         }
      }
   }

   private static boolean pay(CloverMimosaCombat.Cast c, double amount) {
      return !(
         c.owner instanceof ServerPlayer player
            && !c.detached
            && !player.isCreative()
            && !CloverMana.payChannel(player, amount * CloverStats.derived(player).manaCost())
      );
   }

   private static void land(CloverMimosaCombat.Cast c) {
      c.active = true;
      String var1 = c.move;
      switch (var1) {
         case "mimosa_flowerbud_shot":
            Vec3 origin = MimosaFlowerfieldMotion.groundUnder(c.level, c.owner.position());
            if (origin == null) {
               origin = c.owner.position();
            }

            Vec3 firstSteer = resolveFieldSteer(c);
            Vec3 initialHeading = MimosaFlowerfieldMotion.startField(origin, firstSteer, look(c.owner)).dir();
            int heading = MimosaFlowerfieldMotion.encodeHeading(initialHeading);
            Vec3 decodedHeading = MimosaFlowerfieldMotion.direction(heading);
            MimosaFlowerfieldMotion.State startState = MimosaFlowerfieldMotion.startField(origin, firstSteer, decodedHeading);
            long now = c.level.getGameTime();
            c.field = new CloverMimosaCombat.Field(startState, firstSteer, now);
            c.point = origin;
            signal(c, "field_open", null, heading);
            signalAt(c, "field_steer", null, firstSteer, 0);
            Tells.follow(c.owner, TellShape.circle(c.point, c.p.radius()), c.land, c.p.duration(), 0L);
            break;
         case "mimosa_healing_flower_touch":
            c.auto = worn(c.owner);
            if (!c.auto) {
               return;
            }

            CloverMimosaKit.Page robe = CloverMimosaKit.page("mimosa_princess_healing_flower_robe");
            nearby(c, c.owner.position(), robe.autoRange())
               .stream()
               .filter(t -> t != c.owner && ally(c.owner, t) && t.getHealth() < t.getMaxHealth())
               .sorted(Comparator.comparingDouble(t -> t.getHealth() / t.getMaxHealth()))
               .limit(robe.autoTargets())
               .forEach(c.patients::add);
            if (c.patients.size() < robe.autoTargets()) {
               c.patients.add(c.owner);
            }

            for (LivingEntity t : c.patients) {
               signal(c, "heal", t, 1);
            }
            break;
         case "mimosa_dream_healing_flower_basket":
            boolean worn = worn(c.owner);
            c.capMultiplier = worn ? 1.0 + CloverMimosaKit.page("mimosa_princess_healing_flower_robe").basketBonus() : 1.0;
            c.healMultiplier = worn ? 1.0 + CloverMimosaKit.page("mimosa_princess_healing_flower_robe").healBonus() : 1.0;
            c.pool = c.poolMax = c.owner.getMaxHealth() * c.p.pool() * c.capMultiplier;
            if (c.placed) {
               Vec3 towardCaster = c.owner.position().subtract(c.point);
               int yaw = (int)Math.round(Math.toDegrees(Math.atan2(towardCaster.x, towardCaster.z)));
               signal(c, "plant", null, yaw);
            } else {
               c.point = c.owner.position();
               shelter(c, c.owner);
            }

            surface(c);
            cooldown(c);
            break;
         case "mimosa_flower_of_truth":
         case "mimosa_magic_flower_guidepost":
            Vec3 pos = c.lockedTruthAim == null ? c.aim.get() : c.lockedTruthAim;
            if (c.practice != null) {
               c.point = c.practice.point();
               signal(c, "tell", c.practice.prop(), 0);
               cooldown(c);
               return;
            }

            if ("mimosa_magic_flower_guidepost".equals(c.move)) {
               Vec3 forward = CloverLotusCombat.heading(c.owner, pos);
               List<Double> d = CloverMimosaKit.guidepostOffset();
               pos = c.owner.position().add(forward.scale(-d.get(2))).add(-forward.z * d.get(0), d.get(1), forward.x * d.get(0));
            }

            Vec3 surface = "mimosa_flower_of_truth".equals(c.move)
               ? MimosaTruthArea.visibleSoil(c.level, c.owner, pos)
               : MimosaFlowerfieldMotion.groundUnder(c.level, pos);
            if (surface == null) {
               finish(c, "miss");
               return;
            }

            c.point = surface;
            c.pool = c.poolMax = c.p.health();
            if ("mimosa_magic_flower_guidepost".equals(c.move)) {
               surface(c);
            }

            signal(c, "mimosa_flower_of_truth".equals(c.move) ? "tell" : "plant", null, 0);
            cooldown(c);
            break;
         case "mimosa_princess_healing_flower_robe":
            signal(c, "wear", c.owner, 0);
      }
   }

   private static boolean validBed(CloverMimosaCombat.Cast c) {
      if (!c.level.isLoaded(BlockPos.containing(c.point))) {
         return false;
      } else {
         BlockHitResult hit = SpellClip.ground(c.level, c.point.add(0.0, 0.05, 0.0), c.point.subtract(0.0, 0.1, 0.0));
         return hit.getType() == Type.BLOCK
            && hit.getDirection() == Direction.UP
            && c.level.getFluidState(hit.getBlockPos()).isEmpty()
            && c.level.noCollision(c.owner, c.owner.getBoundingBox().move(c.point.subtract(c.owner.position())).deflate(0.001));
      }
   }

   private static void shelter(CloverMimosaCombat.Cast c, LivingEntity patient) {
      c.target = patient;
      c.enter = c.level.getGameTime();
      c.sneakWasDown = patient.isShiftKeyDown();
      c.cap = c.capMax = patient.getMaxHealth() * c.p.cap() * c.capMultiplier;
      state(patient).shelter = c;
      signal(c, "shelter", patient, c.placed ? 1 : 0);
   }

   public static boolean enter(ServerPlayer player) {
      if (canAct(player) && !player.isPassenger()) {
         CloverMimosaKit.Page rule = CloverMimosaKit.placed();
         CloverMimosaCombat.Cast best = null;
         double bestAim = -2.0;

         for (CloverMimosaCombat.Cast c : CASTS) {
            long now = now(player);
            long open = c.land + rule.growTicks();
            if (c.placed
               && c.active
               && c.target == null
               && c.level == player.level()
               && now >= open
               && now < open + rule.ticks()
               && ally(c.owner, player)
               && (c.owner == player || !owns(player, "mimosa_dream_healing_flower_basket"))
               && !(c.point.distanceToSqr(player.position()) > rule.enterRange() * rule.enterRange())) {
               Vec3 centre = c.point.add(0.0, 0.7, 0.0);
               double aim = alignment(player, centre);
               if (aim > bestAim
                  && inCone(player, centre, rule.aimCone())
                  && SpellClip.clear(c.level, player.getEyePosition(), centre, player)
                  && c.level.noCollision(player, player.getBoundingBox().move(c.point.subtract(player.position())).deflate(0.001))) {
                  best = c;
                  bestAim = aim;
               }
            }
         }

         if (best == null) {
            return false;
         } else {
            best.enteredFrom = player.position();
            CloverLotusCombat.place(player, best.point);
            shelter(best, player);
            return true;
         }
      } else {
         return false;
      }
   }

   private static void touch(CloverMimosaCombat.Cast c, Map<CloverMimosaCombat.Heal, CloverMimosaCombat.Offer> offers) {
      LivingEntity owner = c.owner;
      if (!c.auto && c.target != null) {
         double ordinaryReach = ranged(owner, c.p.breakRange());
         double extraReach = MimosaSkillRules.touchExtraBreakRange(c.build, ally(owner, c.target));
         double dist = owner.distanceTo(c.target);
         if (!c.target.isAlive()
            || c.target.level() != c.level
            || dist > ordinaryReach + extraReach + 1.0E-6
            || !SpellClip.sees(owner, c.target)
            || !inCone(owner, c.target.getEyePosition(), c.p.holdCone())) {
            finish(c, "end", 3);
            return;
         }

         boolean nowExtended = extraReach > 0.0 && dist > ordinaryReach + 1.0E-6;
         if (nowExtended != c.extendedCue) {
            if (nowExtended) {
               emitCue(c, "close_enough", c.target, c.p.ticks(), false, false, false);
            } else {
               endCue(c, "close_enough", c.target);
            }

            c.extendedCue = nowExtended;
         }
      } else if (!c.auto) {
         c.target = nearby(c, owner.position(), ranged(owner, c.p.range()))
            .stream()
            .filter(
               t -> t != owner
                  && (t instanceof Player || ally(owner, t))
                  && SpellClip.sees(owner, t)
                  && inCone(
                     owner,
                     t.getEyePosition(),
                     MimosaSkillRules.touchCatchCone(c.build, c.p.catchCone(), ally(owner, t), t.getHealth() < t.getMaxHealth() - 1.0E-6)
                  )
            )
            .min(
               Comparator.<LivingEntity>comparingDouble(t -> -alignment(owner, t.getEyePosition()))
                  .thenComparingDouble(owner::distanceToSqr)
                  .thenComparingInt(Entity::getId)
            )
            .orElse(null);
         if (c.target != null || c.signals.isEmpty()) {
            signal(c, "heal", c.target == null ? owner : c.target, 0);
         }

         if (c.target != null && !inCone(owner, c.target.getEyePosition(), c.p.catchCone())) {
            emitCue(c, "find_the_patient", c.target, 30, false, false, false);
         }
      }

      if (!pay(c, (double)c.p.mana() / c.p.ticks())) {
         finish(c, "end", 4);
      } else {
         if (c.auto) {
            CloverMimosaKit.Page robe = CloverMimosaKit.page("mimosa_princess_healing_flower_robe");

            for (LivingEntity t : c.patients) {
               if (t.isAlive() && t.level() == c.level && owner.distanceToSqr(t) <= robe.autoRange() * robe.autoRange()) {
                  offer(offers, c, t, robe.autoRate(), true);
               }
            }
         } else if (c.target != null) {
            boolean allied = ally(owner, c.target);
            boolean injured = c.target.getHealth() < c.target.getMaxHealth() - 1.0E-6;
            MimosaSkillRules.TouchHeldResult held = MimosaSkillRules.touchHeldStep(c.build, c.touchHeld, allied, injured);
            c.touchHeld = held.heldTicks();
            emitNodeCues(c, held.cueNodes(), c.target, 30, false, false);
            double raw = c.target.getMaxHealth() * c.p.rate() / 20.0 + held.bonusHp() * PartyLevel.bonusStrength(owner);
            offerRaw(offers, c, c.target, raw, true, allied ? sharedSap(c) : null);
         } else {
            double raw = owner.getMaxHealth() * c.p.selfRate() / 20.0 * MimosaSkillRules.touchSelfShare(c.build);
            offerRaw(offers, c, owner, raw, true, null);
         }
      }
   }

   @Nullable
   private static Runnable sharedSap(CloverMimosaCombat.Cast c) {
      return c.owner instanceof ServerPlayer player && MimosaSkillRules.sharedSap(c.build, 0, 0.0) != null ? () -> {
         MimosaSkillRules.SapStep step = MimosaSkillRules.sharedSap(c.build, c.sapTicks, c.sapGiven);
         c.sapTicks = step.sapTicks();
         if (!(step.mana() <= 0.0)) {
            c.sapGiven = c.sapGiven + step.mana();
            CloverMana.restore(player, CloverMana.current(player) + step.mana());
            emitCue(c, "shared_sap", c.target, 30, false, false, false);
         }
      } : null;
   }

   private static void basket(CloverMimosaCombat.Cast c, Map<CloverMimosaCombat.Heal, CloverMimosaCombat.Offer> offers, long now) {
      if (c.target == null) {
         if (now >= c.land + CloverMimosaKit.placed().growTicks() + CloverMimosaKit.placed().ticks()) {
            finish(c, "end");
         }
      } else {
         LivingEntity t = c.target;
         if (t.isAlive() && t.level() == c.level && now < c.enter + c.p.ticks() && !(c.point.distanceTo(t.position()) > c.p.radius())) {
            boolean sneak = t.isShiftKeyDown();
            if (sneak && !c.sneakWasDown) {
               if (c.placed && c.enteredFrom != null && c.level.noCollision(t, t.getBoundingBox().move(c.enteredFrom.subtract(t.position())))) {
                  CloverLotusCombat.place(t, c.enteredFrom);
               }

               finish(c, "end");
            } else {
               c.sneakWasDown = sneak;
               offer(offers, c, t, c.p.rate() * (c.placed ? c.healMultiplier : 1.0), !c.placed);
            }
         } else {
            finish(c, "end");
         }
      }
   }

   private static void guidepost(CloverMimosaCombat.Cast c, Map<CloverMimosaCombat.Heal, CloverMimosaCombat.Offer> offers, long now) {
      if (!c.pulsed && now >= c.land + c.p.growTicks()) {
         c.pulsed = true;
         double reach = ranged(c.owner, 1.0);
         signal(c, "pulse", null, (int)Math.round(reach * 100.0));
         int markTicks = MimosaSkillRules.guidepostMarkTicks(c.build, c.p.markTicks());
         MimosaSkillRules.Burst burst = MimosaSkillRules.pollenBurst(c.build);

         for (LivingEntity t : nearby(c, c.point, reach * c.p.outlineRange())) {
            if (enemy(c.owner, t)) {
               CloverMimosaCombat.State s = state(t);
               boolean inMark = t.position().distanceTo(c.point) <= reach * c.p.markRange() + 1.0E-6;
               long newOutlineEnd = now + c.p.outlineTicks();
               if (newOutlineEnd >= s.outlineUntil) {
                  s.outline = new CloverMimosaCombat.SignalSource(c, signal(c, "outline", t, c.p.outlineTicks()));
               }

               s.outlineUntil = Math.max(s.outlineUntil, newOutlineEnd);
               if (inMark) {
                  if (burst != null) {
                     if (s.pollen != null && now < s.pollen.until() && s.pollen.by() == c.owner) {
                        clearDust(t, s);
                        emitNodeCues(c, List.of("pollen_burst"), t, 30, false, false);
                        Combat.strike(
                           c.owner,
                           t,
                           new Strike(strikeDamageWithFlat(c.owner, c.move, 0.0, burst.burstHp()), -1, 0.0, Strike.Kind.MOVE, 0.0, c.point),
                           c.move,
                           c.start
                        );
                     }

                     if (t.isAlive()) {
                        dust(c, t, burst.dust(), true, now);
                     }
                  }

                  if (t.isAlive()) {
                     double mark = worn(c.owner) ? CloverMimosaKit.page("mimosa_princess_healing_flower_robe").mark() : c.p.mark();
                     if (vulnerable(s, mark, now + markTicks, now)) {
                        s.marked = new CloverMimosaCombat.SignalSource(c, signal(c, "mark", t, markTicks));
                     }
                  }
               }
            }
         }
      }

      HashSet<LivingEntity> pending = new HashSet<>(c.regenTargets);
      List<LivingEntity> allies = new ArrayList<>();

      for (LivingEntity tx : nearby(c, c.point, ranged(c.owner, c.p.regenRange()))) {
         if (ally(c.owner, tx)) {
            allies.add(tx);
         }
      }

      double waysideBonus = MimosaSkillRules.guidepostHealBonus(c.build, c.waysidePaid);
      LivingEntity waysideTarget = null;
      if (waysideBonus > 0.0) {
         List<MimosaSkillRules.HealthEntry<LivingEntity>> eligible = new ArrayList<>();

         for (LivingEntity txx : allies) {
            if (txx != c.owner && !(txx.getHealth() >= txx.getMaxHealth() - 1.0E-6)) {
               eligible.add(new MimosaSkillRules.HealthEntry<>(txx, txx.getId(), txx.getHealth(), txx.getMaxHealth()));
            }
         }

         waysideTarget = MimosaSkillRules.pickLowestHealthShare(eligible);
      }

      for (LivingEntity txxx : allies) {
         if (c.regenTargets.add(txxx)) {
            signal(c, "regen", txxx, 0);
         }

         pending.remove(txxx);
         if (txxx == waysideTarget) {
            double raw = txxx.getMaxHealth() * c.p.regen() / 20.0 + waysideBonus;
            offerRaw(offers, c, txxx, raw, true, () -> {
               c.waysidePaid = true;
               emitNodeCues(c, List.of("little_wayside_bloom"), t, 30, false, false);
            });
         } else {
            offer(offers, c, txxx, c.p.regen(), true);
         }
      }

      for (LivingEntity txxx : pending) {
         c.regenTargets.remove(txxx);
         signal(c, "unregen", txxx, 0);
      }
   }

   private static Vec3 resolveFieldSteer(CloverMimosaCombat.Cast c) {
      return MimosaFlowerfieldMotion.resolveSteer(c.level, c.owner, c.aim.get(), c.owner.getEyePosition(), c.owner.position(), look(c.owner));
   }

   private static void flowerfield(CloverMimosaCombat.Cast c, Map<CloverMimosaCombat.Heal, CloverMimosaCombat.Offer> offers, long now) {
      int age = (int)(now - c.land);
      if (age >= c.p.duration()) {
         finish(c, "end");
      } else {
         CloverMimosaCombat.Field field = c.field;
         if (age > 0) {
            Vec3 liveSteer = resolveFieldSteer(c);
            double movedFromSent = liveSteer.subtract(field.lastSentSteer).horizontalDistanceSqr();
            boolean steady = liveSteer.subtract(field.lastAim).horizontalDistanceSqr() < 1.0E-6;
            field.lastAim = liveSteer;
            if (now - field.lastSentTick >= 2L && (movedFromSent >= 0.04000000000000001 || steady && movedFromSent >= 4.0E-4)) {
               field.lastSentSteer = liveSteer;
               field.lastSentTick = now;
               signalAt(c, "field_steer", null, liveSteer, 0);
            }

            field.state = MimosaFlowerfieldMotion.steerStep(
               field.state, field.lastSentSteer, (x, z, fromY) -> MimosaFlowerfieldMotion.groundHeight(c.level, x, z, fromY)
            );
            c.point = field.state.point();
            TellPayload activeTell = Tells.active(c.owner);
            if (activeTell != null && activeTell.startTick() == c.land) {
               Tells.follow(c.owner, TellShape.circle(c.point, c.p.radius()), c.land, c.p.duration(), 0L);
            }
         }

         AABB region = new AABB(c.point, c.point).inflate(c.p.radius() + 1.0E-6, c.p.heightTolerance() + 1.0E-6, c.p.radius() + 1.0E-6);
         List<LivingEntity> touched = new ArrayList<>();

         for (LivingEntity target : c.level.getEntitiesOfClass(LivingEntity.class, region)) {
            if (target.isAlive()
               && !target.isSpectator()
               && now >= field.nextContact.getOrDefault(target.getId(), 0L)
               && MimosaFlowerfieldMotion.inside(c.point, target.position())) {
               boolean friendly = ally(c.owner, target);
               if ((friendly ? !(target.getHealth() >= target.getMaxHealth()) : enemy(c.owner, target))
                  && SpellClip.clear(c.level, c.point.add(0.0, 0.18, 0.0), target.position().add(0.0, 0.18, 0.0), c.owner)) {
                  touched.add(target);
               }
            }
         }

         touched.sort(Comparator.comparingInt(Entity::getId));
         if (MimosaSkillRules.applicable(c.build) && (field.tree.patient == null || field.tree.foe == null)) {
            if (field.tree.patient == null) {
               List<MimosaSkillRules.Positioned<LivingEntity>> patients = new ArrayList<>();

               for (LivingEntity t : touched) {
                  if (ally(c.owner, t) && t.getHealth() < t.getMaxHealth() - 1.0E-6) {
                     patients.add(new MimosaSkillRules.Positioned<>(t, t.getX(), t.getY(), t.getZ()));
                  }
               }

               LivingEntity firstPatient = MimosaSkillRules.pickNearest(c.point.x, c.point.y, c.point.z, patients);
               if (firstPatient != null) {
                  field.tree.patient = firstPatient.getUUID();
               }
            }

            if (field.tree.foe == null) {
               List<MimosaSkillRules.Positioned<LivingEntity>> foes = new ArrayList<>();

               for (LivingEntity tx : touched) {
                  if (enemy(c.owner, tx)) {
                     foes.add(new MimosaSkillRules.Positioned<>(tx, tx.getX(), tx.getY(), tx.getZ()));
                  }
               }

               LivingEntity firstFoe = MimosaSkillRules.pickNearest(c.point.x, c.point.y, c.point.z, foes);
               if (firstFoe != null) {
                  field.tree.foe = firstFoe.getUUID();
               }
            }
         }

         for (LivingEntity targetx : touched) {
            boolean friendly = ally(c.owner, targetx);
            field.nextContact.put(targetx.getId(), now + c.p.pulseEvery());
            if (friendly) {
               boolean isPatient = targetx.getUUID().equals(field.tree.patient);
               MimosaSkillRules.PulseBonus leaves = isPatient
                  ? MimosaSkillRules.fieldLeaves(c.build, field.tree.heals, "field_heal", "field_contact")
                  : MimosaSkillRules.PulseBonus.NONE;
               MimosaSkillRules.SwiftSpec swift = MimosaSkillRules.fieldSwift(c.build);
               double hp = MimosaRules.adjustHealing(
                  c.p.heal() + leaves.bonusHp() * PartyLevel.bonusStrength(c.owner), worn(c.owner), state(targetx).fireUntil > now
               );
               Runnable onLanded = leaves.nodes().isEmpty() && !isPatient && swift == null
                  ? null
                  : () -> {
                     if (isPatient) {
                        field.tree.heals++;
                        emitNodeCues(c, leaves.nodes(), target, 30, false, false);
                     }

                     if (swift != null) {
                        CloverMimosaCombat.State ts = state(target);
                        boolean cueAlive = ts.swiftUntil > now
                           && ts.swiftCueCaster != null
                           && ts.swiftCueCaster.isAlive()
                           && !ts.swiftCueCaster.isRemoved()
                           && ts.swiftCueCaster.level() == target.level()
                           && CloverSkills.of(ts.swiftCueCaster).active("walk_beside_me");
                        MimosaSkillRules.SwiftState nextSwift = MimosaSkillRules.applySwift(ts.swiftAmount, ts.swiftUntil, now, swift);
                        ts.swiftAmount = nextSwift.amount();
                        ts.swiftUntil = nextSwift.until();
                        if (!cueAlive && c.owner instanceof ServerPlayer sp) {
                           endSwiftCue(target, ts);
                           ts.swiftCueCaster = sp;
                           emitCue(c, "walk_beside_me", target, 1200, false, false, false);
                        }
                     }
                  };
               putOffer(offers, c, targetx, hp, onLanded);
            } else {
               boolean isFoe = targetx.getUUID().equals(field.tree.foe);
               MimosaSkillRules.PulseBonus leaves = isFoe
                  ? MimosaSkillRules.fieldLeaves(c.build, field.tree.hurts, "field_damage")
                  : MimosaSkillRules.PulseBonus.NONE;
               float before = targetx.getHealth() + targetx.getAbsorptionAmount();
               float damage = strikeDamageWithFlat(c.owner, c.move, c.p.damage() * Combat.moveScale(c.owner), leaves.bonusHp());
               Combat.strike(c.owner, targetx, new Strike(damage, -1, 0.0, Strike.Kind.MOVE, 0.0, c.point), c.move, c.start);
               if (targetx.getHealth() + targetx.getAbsorptionAmount() < before) {
                  fieldContact(c, "field_hit", targetx);
                  state(targetx).fieldDamagedBy.put(c.owner.getUUID(), now);
                  if (isFoe) {
                     emitNodeCues(c, leaves.nodes(), targetx, 30, false, false);
                     MimosaSkillRules.Dust bitter = field.tree.hurts++ == 0 ? MimosaSkillRules.bitterPollen(c.build) : null;
                     if (bitter != null && targetx.isAlive()) {
                        dust(c, targetx, bitter, false, now);
                     }
                  }
               }
            }
         }

         if (c.owner instanceof ServerPlayer player && c.level.dimension() == HageWorld.LEVEL) {
            for (DrillProp prop : c.level.getEntitiesOfClass(DrillProp.class, region)) {
               if (prop.isPickable() && prop.isAlive() && prop.broadcastToPlayer(player) && !field.struckProps.contains(prop.getId())) {
                  switch (prop.kind()) {
                     case TARGET:
                     case SWING:
                     case DUMMY:
                     case CROW:
                     case MOTE:
                        Vec3 from = c.point.add(0.0, 0.18, 0.0);
                        Vec3 face;
                        if (prop.kind() == DrillProp.Kind.TARGET) {
                           face = fieldBoardContact(player, prop, c.point);
                           if (face == null) {
                              continue;
                           }
                        } else {
                           face = prop.hittableFace(now);
                           if (!MimosaFlowerfieldMotion.inside(c.point, face) || !SpellClip.clear(c.level, from, face, player)) {
                              continue;
                           }
                        }

                        if (QuestTargets.onSpellContact(player, prop)) {
                           field.struckProps.add(prop.getId());
                           fieldContact(c, "field_hit", prop, face);
                        }
                  }
               }
            }
         }
      }
   }

   @Nullable
   public static Vec3 fieldBoardContact(ServerPlayer player, DrillProp board, Vec3 center) {
      return TruthPracticeContact.boardInField(
         board.position(), board.getDirection(), center, p -> SpellClip.clear(player.level(), center.add(0.0, 0.18, 0.0), p, player)
      );
   }

   private static void fieldContact(CloverMimosaCombat.Cast c, String event, Entity recipient) {
      fieldContact(c, event, recipient, recipient.position());
   }

   private static void fieldContact(CloverMimosaCombat.Cast c, String event, Entity recipient, Vec3 pos) {
      CloverMimosaEventPayload.send(c.owner, c.move, c.start, event, recipient, pos, 0);
   }

   private static void slow(LivingEntity t, CloverMimosaKit.Page p, long now) {
      int duration = CloverMagnaCombat.slowDuration(t, p.slowTicks());
      if (duration > 0 && !CloverMagnaCombat.slowed(t, now)) {
         CloverMimosaCombat.State s = state(t);
         s.slowUntil = Math.max(s.slowUntil, now + duration);
      }
   }

   private static void truth(CloverMimosaCombat.Cast c, long now) {
      if (now >= c.land + c.p.tellTicks()) {
         if (c.practice != null) {
            if (!c.pulsed) {
               TruthPracticeContact hit = c.practice.atBind((ServerPlayer)c.owner, c.p.radius());
               if (hit == null || !bindPractice(c, hit, now)) {
                  finish(c, "miss");
                  return;
               }
            }

            if (!c.bloomed && now >= c.boundAt + c.p.bloomTicks()) {
               c.bloomed = true;
               signal(c, "bloom", c.practice.prop(), 0);
            }

            if (now >= c.boundAt + c.p.bindTicks()) {
               finish(c, "end");
            }
         } else {
            if (c.sprouts == null) {
               c.sprouts = new ArrayList<>();
               List<LivingEntity> candidates = MimosaTruthArea.candidates(c.level, c.owner, c.point, c.p, t -> enemy(c.owner, t));

               for (LivingEntity t : candidates) {
                  CloverMimosaCombat.State s = state(t);
                  boolean repeat = MimosaRules.repeatBind(now, s.firstBind, s.immune);
                  int ticks = MimosaRules.bindTicks(now, s.firstBind, s.immune, MimosaSkillRules.strangleTicks(c.build, inOwnField(c.owner, t)));
                  Vec3 root = MimosaFlowerfieldMotion.groundUnder(c.level, t.position());
                  if (root == null) {
                     root = t.position();
                  }

                  if (ticks != 0 && !boss(t) && Binds.bind(c.owner, t, c.point, c.p.radius() + t.getBbWidth(), ticks, true)) {
                     if (repeat) {
                        s.immune = now + ticks + c.p.immune();
                     } else {
                        s.firstBind = now;
                     }

                     CloverMimosaCombat.Cast sprout = new CloverMimosaCombat.Cast(c.owner, "mimosa_flower_of_truth", c.start, root, c.aim, false, c.build);
                     sprout.garden = c;
                     sprout.target = t;
                     sprout.boundAt = now;
                     sprout.active = true;
                     s.roots = sprout;
                     c.sprouts.add(sprout);
                     surface(sprout);
                     signal(sprout, "sprout_bind", t, ticks);
                     if (c.sprouts.size() >= c.p.maxTargets()) {
                        break;
                     }
                  } else {
                     StunRules.Clock clock = CombatState.of(t).clock;
                     if (!boss(t)) {
                        s.bindFreeUntil = Math.max(s.bindFreeUntil, Math.max(clock.bindFreeUntil, clock.armourUntil));
                     }

                     slow(t, c.p, now);
                  }
               }

               if (c.sprouts.isEmpty()) {
                  if (candidates.isEmpty() && c.owner instanceof ServerPlayer player) {
                     TruthPracticeContact contact = TruthPracticeContact.inRoots(player, c.point, c.p.radius());
                     if (contact != null && bindPractice(c, contact, now)) {
                        return;
                     }
                  }

                  finish(c, "miss");
                  return;
               }
            }

            for (CloverMimosaCombat.Cast sprout : c.sprouts) {
               if (!sprout.ended) {
                  truthSprout(sprout, now);
               }
            }

            if (c.sprouts.stream().allMatch(sproutx -> sproutx.ended)) {
               finish(c, "end");
            }
         }
      }
   }

   private static boolean inOwnField(LivingEntity owner, LivingEntity t) {
      CloverMimosaCombat.State s = STATES.get(owner);
      if (s == null) {
         return false;
      } else {
         for (CloverMimosaCombat.Cast f : s.casts) {
            if ("mimosa_flowerbud_shot".equals(f.move)
               && f.field != null
               && !f.ended
               && Math.abs(t.getY() - f.point.y) <= f.p.heightTolerance()
               && MimosaTruthArea.reachSquared(f.point, t.position(), t.getBbWidth()) <= f.p.radius() * f.p.radius() + 1.0E-6) {
               return true;
            }
         }

         return false;
      }
   }

   private static void truthSprout(CloverMimosaCombat.Cast c, long now) {
      LivingEntity t = c.target;
      if (!t.isRemoved() && t.level() == c.level && enemy(c.owner, t) && (c.bloomed || c.hitSurface != null && !c.hitSurface.isRemoved())) {
         if (!c.releasedRoots && !Binds.isBound(t)) {
            c.releasedRoots = true;
            slow(t, c.p, now);
         }

         if (!c.bloomed && now >= c.boundAt + c.p.bloomTicks()) {
            c.bloomed = true;
            removeSurface(c);
            boolean overlap = MimosaTruthArea.inside(c.point, t.position(), c.p.sproutRadius(), c.p.heightTolerance())
               && MimosaTruthArea.visible(c.level, c.owner, c.point, t);
            if (overlap) {
               CloverMimosaCombat.Cast parent = c.garden != null ? c.garden : c;
               SkillBuild build = parent.build;
               int rainWindow = MimosaSkillRules.truthRainWindowTicks(build);
               Long lastFieldHit = state(t).fieldDamagedBy.get(c.owner.getUUID());
               boolean fieldPrimed = rainWindow > 0 && lastFieldHit != null && now - lastFieldHit <= rainWindow;
               MimosaSkillRules.TruthBloomResult bloomRes = MimosaSkillRules.truthBloom(build, worn(c.owner), parent.rainPaid, fieldPrimed, parent.briarPaid);
               parent.rainPaid = bloomRes.rainPaid();
               parent.briarPaid = bloomRes.briarPaid();
               int flags = (bloomRes.treeHit() ? 1 : 0) | (bloomRes.briarApplied() ? 2 : 0);
               signal(c, "sprout_bloom", t, flags);
               emitNodeCues(parent, bloomRes.cueNodes(), t, 30, false, false);
               float bloomDamage = strikeDamageWithFlat(c.owner, c.move, c.p.damage() * Combat.moveScale(c.owner), bloomRes.bonusDamage());
               Combat.strike(c.owner, t, new Strike(bloomDamage, -1, 0.0, Strike.Kind.MOVE, 0.0, c.point), c.move, c.start);
               if (t.isAlive()) {
                  CloverMimosaCombat.State s = state(t);
                  double weaken = worn(c.owner)
                     ? CloverMimosaKit.page("mimosa_princess_healing_flower_robe").weaken()
                     : (bloomRes.weakenOverride() != null ? bloomRes.weakenOverride() : c.p.weaken());
                  if (s.weakenUntil <= now || weaken >= s.weaken - 1.0E-6) {
                     s.weaken = weaken;
                     s.weakenUntil = now + c.p.weakenTicks();
                  }

                  MimosaSkillRules.Mark wilt = MimosaSkillRules.wiltingBloom(build, now);
                  if (wilt != null && vulnerable(s, wilt.amount(), wilt.until(), now)) {
                     emitCue(parent, "wilting_bloom", t, (int)(wilt.until() - now), false, false, false);
                  }
               }
            } else {
               signal(c, "sprout_bloom", t, 0);
            }
         }

         if (c.bloomed && !Binds.isBound(t)) {
            finish(c, "end");
         }
      } else {
         finish(c, "end");
      }
   }

   private static boolean bindPractice(CloverMimosaCombat.Cast c, TruthPracticeContact hit, long now) {
      ServerPlayer player = (ServerPlayer)c.owner;
      if (!QuestTargets.onSpellContact(player, hit.prop())) {
         return false;
      } else {
         c.practice = hit;
         c.pulsed = true;
         c.boundAt = now;
         c.point = hit.point();
         signal(c, "prop", hit.prop(), hit.prop().kind().ordinal());
         signal(c, "bind", hit.prop(), c.p.bindTicks());
         return true;
      }
   }

   private static void offer(
      Map<CloverMimosaCombat.Heal, CloverMimosaCombat.Offer> offers, CloverMimosaCombat.Cast c, LivingEntity t, double rate, boolean bonus
   ) {
      offerRaw(offers, c, t, t.getMaxHealth() * rate / 20.0, bonus, null);
   }

   private static void offerRaw(
      Map<CloverMimosaCombat.Heal, CloverMimosaCombat.Offer> offers,
      CloverMimosaCombat.Cast c,
      LivingEntity t,
      double rawAmount,
      boolean bonus,
      @Nullable Runnable onLanded
   ) {
      if (FightGroups.canInteract(c.owner, t)) {
         CloverMimosaCombat.State s = state(t);
         double amount = MimosaRules.adjustHealing(rawAmount, bonus && !c.detached && worn(c.owner), s.fireUntil > c.level.getGameTime());
         if ("mimosa_magic_flower_guidepost".equals(c.move)) {
            s.regen = true;
         }

         if ("mimosa_healing_flower_touch".equals(c.move)) {
            s.healUntil = Math.max(s.healUntil, c.land + c.p.ticks());
         }

         putOffer(offers, c, t, amount, onLanded);
      }
   }

   private static void putOffer(
      Map<CloverMimosaCombat.Heal, CloverMimosaCombat.Offer> offers, CloverMimosaCombat.Cast c, LivingEntity t, double amount, @Nullable Runnable onLanded
   ) {
      CloverMimosaCombat.Heal key = new CloverMimosaCombat.Heal(t, c.move);
      CloverMimosaCombat.Offer other = offers.get(key);
      if (other == null || amount > other.hp + 1.0E-6) {
         offers.put(key, new CloverMimosaCombat.Offer(amount, c, onLanded));
      }
   }

   private static void heal(CloverMimosaCombat.Heal key, CloverMimosaCombat.Offer offer) {
      LivingEntity t = key.target;
      CloverMimosaCombat.Cast c = offer.cast;
      if (t.isAlive() && !c.ended && FightGroups.canInteract(c.owner, t) && PartyLevel.allowsSupport(c.owner, t, null)) {
         boolean basket = "mimosa_dream_healing_flower_basket".equals(key.kind);
         if (basket && PartyLevel.bonusStrength(t) < 1.0) {
            double capacity = t.getMaxHealth() * c.p.cap() * c.capMultiplier;
            if (c.capMax > capacity && c.capMax > 0.0) {
               c.cap = c.cap * (capacity / c.capMax);
               c.capMax = capacity;
            }
         }

         double amount = MimosaRules.payableHeal(offer.hp, t.getHealth(), t.getMaxHealth(), basket ? c.cap : Double.POSITIVE_INFINITY);
         float before = t.getHealth();
         if (amount > 0.0) {
            t.heal((float)amount);
         }

         boolean healed = t.getHealth() > before;
         if (healed) {
            XpAwards.healed(c.owner, t, t.getHealth() - before);
         }

         if (healed) {
            EventBattle.supported(c.owner, t, null, t.getHealth() - before);
         }

         if (healed && "mimosa_flowerbud_shot".equals(c.move)) {
            fieldContact(c, "field_heal", t);
         }

         if (healed && offer.onLanded() != null) {
            offer.onLanded().run();
         }

         if (basket) {
            c.cap = c.cap - Math.max(0.0F, t.getHealth() - before);
            int step = (int)Math.ceil(10.0 * Math.max(0.0, c.cap) / c.capMax - 1.0E-6);
            if (step < c.capStep) {
               c.capStep = step;
               signal(c, "petals", t, 10 * step);
            }

            if (c.cap <= 1.0E-6) {
               finish(c, "end");
            }
         }
      }
   }

   private static void advance(CloverMimosaCombat.Cast c, Map<CloverMimosaCombat.Heal, CloverMimosaCombat.Offer> offers) {
      long now = c.level.getGameTime();
      if (c.hitSurface != null && c.hitSurface.isRemoved()) {
         finish(c, "end");
      } else if (c.owner.isAlive() && !c.owner.isRemoved() && c.owner.level() == c.level && !c.owner.isSpectator() || c.auto && c.active && c.detached) {
         if (c.owner instanceof ServerPlayer p
            && (!c.active || "mimosa_healing_flower_touch".equals(c.move) && !c.auto)
            && !CloverPlayerGrimoire.is(p, "mimosa")) {
            if ("mimosa_princess_healing_flower_robe".equals(c.move)) {
               CloverModeService.endMimosa(c.owner);
            } else if (!c.active) {
               CloverCastService.cancelMimosa(c.owner, c.start);
            }

            finish(c, "end");
         } else if (now < c.land) {
            if (HitStun.isStunned(c.owner) || Binds.isBound(c.owner)) {
               if ("mimosa_princess_healing_flower_robe".equals(c.move)) {
                  CloverModeService.endMimosa(c.owner);
               } else {
                  CloverCastService.cancelMimosa(c.owner, c.start);
               }

               finish(c, "end");
            }
         } else {
            if (!c.active) {
               if (c.placed && !validBed(c)) {
                  finish(c, "miss");
                  return;
               }

               if (!"mimosa_healing_flower_touch".equals(c.move)
                  && !"mimosa_princess_healing_flower_robe".equals(c.move)
                  && !"mimosa_flowerbud_shot".equals(c.move)
                  && !pay(c, c.p.mana())) {
                  finish(c, "miss");
                  return;
               }

               land(c);
            }

            if (!c.ended) {
               if (("mimosa_healing_flower_touch".equals(c.move) || "mimosa_magic_flower_guidepost".equals(c.move)) && now >= c.land + c.p.ticks()) {
                  finish(c, "end");
               } else {
                  String var6 = c.move;
                  switch (var6) {
                     case "mimosa_flowerbud_shot":
                        flowerfield(c, offers, now);
                        break;
                     case "mimosa_healing_flower_touch":
                        if (c.detached || !HitStun.isStunned(c.owner) && !Binds.isBound(c.owner)) {
                           touch(c, offers);
                        } else {
                           finish(c, "end");
                        }
                        break;
                     case "mimosa_dream_healing_flower_basket":
                        basket(c, offers, now);
                        break;
                     case "mimosa_flower_of_truth":
                        truth(c, now);
                        break;
                     case "mimosa_magic_flower_guidepost":
                        guidepost(c, offers, now);
                        break;
                     case "mimosa_princess_healing_flower_robe":
                        if (pay(c, c.p.drain() / 20.0)) {
                           offer(offers, c, c.owner, c.p.regen(), false);
                        } else {
                           finish(c, "end", 4);
                           CloverModeService.endMimosa(c.owner);
                        }
                  }
               }
            }
         }
      } else {
         finish(c, "break", 2);
      }
   }

   static void tick() {
      if (!CASTS.isEmpty() || !STATES.isEmpty()) {
         for (CloverMimosaCombat.State s : STATES.values()) {
            s.regen = false;
            s.healUntil = 0L;
         }

         Map<CloverMimosaCombat.Heal, CloverMimosaCombat.Offer> offers = new LinkedHashMap<>();

         for (CloverMimosaCombat.Cast c : List.copyOf(CASTS)) {
            if (!c.ended) {
               CloverStats.recordSpell(c.owner);
               advance(c, offers);
            }
         }

         offers.forEach(CloverMimosaCombat::heal);
         Iterator<Entry<LivingEntity, CloverMimosaCombat.State>> entries = STATES.entrySet().iterator();

         while (entries.hasNext()) {
            Entry<LivingEntity, CloverMimosaCombat.State> entry = entries.next();
            LivingEntity e = entry.getKey();
            CloverMimosaCombat.State s = entry.getValue();
            if (!update(e, s)) {
               entries.remove();
            }
         }
      }
   }

   private static boolean update(LivingEntity e, CloverMimosaCombat.State s) {
      long now = now(e);
      if (s.fadingTruth != null && now >= s.truthClearAt) {
         s.fadingTruth = null;
      }

      s.spent.values().removeIf(p -> p.until <= now);
      s.ready.values().removeIf(ready -> ready <= now);
      if (s.pollen != null && s.pollen.until() <= now) {
         s.pollen = null;
      }

      resumeMark(s, now);
      s.fieldDamagedBy.values().removeIf(hitAt -> now - hitAt > 200L);
      if (s.outline != null && s.outline.signal.tick + s.outline.signal.value <= now) {
         s.outline = null;
      }

      if (s.outlineUntil <= now) {
         s.outlineUntil = 0L;
      }

      if (s.markUntil <= now) {
         s.markUntil = 0L;
         s.marked = null;
      }

      if (s.weakenUntil > 0L && s.weakenUntil <= now) {
         s.weakenUntil = 0L;
      }

      if (s.fireUntil <= now) {
         s.fireUntil = 0L;
      }

      if (s.slowUntil <= now || CloverMagnaCombat.slowed(e, now)) {
         s.slowUntil = 0L;
      }

      if (s.swiftUntil <= now) {
         s.swiftUntil = 0L;
         s.swiftAmount = 0.0;
         endSwiftCue(e, s);
      }

      boolean casting = false;
      boolean noSprint = false;
      boolean noJump = false;
      double speed = 1.0;

      for (CloverMimosaCombat.Cast c : s.casts) {
         if (!c.detached) {
            casting = true;
            long age = now - c.start;
            String wantMotionCue = null;
            int cueRemaining = 0;

            for (CloverMimosaKit.Window w0 : (c.placed ? CloverMimosaKit.placed() : c.p).motion()) {
               CloverMimosaKit.Window w = "mimosa_flower_of_truth".equals(c.move) ? MimosaSkillRules.truthWindow(c.build, w0) : w0;
               if (age >= w.from() && age < w.to() && (!w.held() || c.active && !c.auto)) {
                  speed = Math.min(speed, w.factor());
                  noSprint = true;
                  noJump = true;
               }

               if ("mimosa_flower_of_truth".equals(c.move) && wantMotionCue == null) {
                  String cue = MimosaSkillRules.truthMotionCue(c.build, w0, age);
                  if (cue != null) {
                     wantMotionCue = cue;
                     cueRemaining = (int)("gardeners_pace".equals(cue) ? w.to() - age : w0.to() - age);
                  }
               }
            }

            if ("mimosa_flower_of_truth".equals(c.move) && !Objects.equals(wantMotionCue, c.activeMotionCue)) {
               if (c.activeMotionCue != null) {
                  endCue(c, c.activeMotionCue, c.owner);
               }

               if (wantMotionCue != null && cueRemaining > 0) {
                  emitCue(c, wantMotionCue, c.owner, cueRemaining, false, false, false);
               }

               c.activeMotionCue = wantMotionCue;
            }
         }
      }

      if (s.shelter != null) {
         speed = 0.0;
         noSprint = true;
         noJump = true;
      }

      if (s.swiftUntil > now && speed > 0.0 && e.onGround() && !e.isSprinting()) {
         speed *= 1.0 + s.swiftAmount;
      }

      if (s.slowUntil > now) {
         speed *= 1.0 - CloverMimosaKit.page("mimosa_flower_of_truth").slow();
         noSprint = true;
      }

      if (worn(e)) {
         noSprint = true;
      }

      if (e.isSprinting() && noSprint) {
         e.setSprinting(false);
      }

      if (noJump) {
         e.setJumping(false);
      }

      if (speed != s.speed) {
         AttributeInstance attr = e.getAttribute(Attributes.MOVEMENT_SPEED);
         if (attr != null) {
            if (speed == 1.0) {
               attr.removeModifier(SPEED);
            } else {
               attr.addOrUpdateTransientModifier(new AttributeModifier(SPEED, speed - 1.0, Operation.ADD_MULTIPLIED_TOTAL));
            }
         }

         s.speed = speed;
      }

      if (speed == 0.0) {
         if (s.planted == null) {
            s.planted = e.position();
         }

         Vec3 p = e.position();
         if (p.subtract(s.planted).horizontalDistanceSqr() > 0.0225) {
            CloverLotusCombat.place(e, new Vec3(s.planted.x, p.y, s.planted.z));
         }

         e.setDeltaMovement(0.0, Math.min(0.0, e.getDeltaMovement().y), 0.0);
         if (e instanceof Mob mob) {
            mob.getNavigation().stop();
         }
      } else {
         s.planted = null;
      }

      CombatState combat = CombatState.peek(e);
      long bound = s.roots != null && combat != null && combat.clock.bound(now) ? combat.clock.bindUntil : 0L;
      long immune = Math.max(s.immune, s.roots != null && combat != null ? combat.clock.bindFreeUntil : s.bindFreeUntil);
      new CloverMimosaStatus(
            (float)speed,
            noSprint,
            noJump,
            s.shelter != null,
            s.slowUntil,
            s.weakenUntil,
            s.markUntil,
            s.fireUntil,
            s.healUntil,
            s.shelter == null ? 0 : percent(s.shelter),
            worn(e),
            s.regen,
            bound,
            immune > now ? immune : 0L
         )
         .apply(e);
      return casting
         || s.fadingTruth != null
         || s.shelter != null
         || s.roots != null
         || s.firstBind + CloverMimosaKit.page("mimosa_flower_of_truth").repeatWindow() > now
         || s.immune > now
         || s.slowUntil > now
         || s.swiftUntil > now
         || s.markUntil > 0L
         || s.weakenUntil > 0L
         || s.fireUntil > 0L
         || s.healUntil > 0L
         || s.regen
         || s.outline != null
         || s.outlineUntil > now
         || !s.spent.isEmpty()
         || !s.ready.isEmpty()
         || s.bindFreeUntil > now
         || s.lastPlantSwing + 6L > now
         || s.pollen != null
         || s.markUnder != null
         || !s.fieldDamagedBy.isEmpty();
   }

   private static int percent(CloverMimosaCombat.Cast c) {
      return (int)Math.round(100.0 * Math.max(0.0, c.pool) / c.poolMax);
   }

   private static void hitPlant(CloverMimosaCombat.Cast c, double damage, @Nullable LivingEntity attacker) {
      if ("mimosa_dream_healing_flower_basket".equals(c.move) && PartyLevel.bonusStrength(c.owner) < 1.0) {
         double capacity = c.owner.getMaxHealth() * c.p.pool() * c.capMultiplier;
         if (c.poolMax > capacity && c.poolMax > 0.0) {
            c.pool = c.pool * (capacity / c.poolMax);
            c.poolMax = capacity;
         }
      }

      c.pool -= damage;
      if (c.pool <= 1.0E-6) {
         finish(c, "break");
      } else {
         signal(c, "shield", attacker, percent(c));
      }
   }

   private static void breakSprout(CloverMimosaCombat.Cast sprout, LivingEntity attacker) {
      signal(sprout, "shield", attacker, sprout.target.getId());
      finish(sprout, "break");
   }

   private static boolean attackable(CloverMimosaCombat.Cast c, LivingEntity attacker) {
      if (!FightGroups.canInteract(c.owner, attacker)) {
         return false;
      } else if (!c.active || c.ended || c.level != attacker.level() || ally(c.owner, attacker)) {
         return false;
      } else {
         return "mimosa_flower_of_truth".equals(c.move)
            ? c.target != null && c.target != attacker && ally(c.target, attacker) && !c.bloomed && now(attacker) < c.boundAt + c.p.bloomTicks()
            : "mimosa_dream_healing_flower_basket".equals(c.move) || "mimosa_magic_flower_guidepost".equals(c.move);
      }
   }

   private static AABB plantBox(CloverMimosaCombat.Cast c) {
      double radius = c.garden != null ? c.p.sproutRadius() : ("mimosa_magic_flower_guidepost".equals(c.move) ? 0.65 : c.p.radius());
      return AABB.ofSize(c.point.add(0.0, 0.9, 0.0), radius * 2.0, 1.8, radius * 2.0);
   }

   private static void surface(CloverMimosaCombat.Cast c) {
      MimosaPlantTarget proxy = new MimosaPlantTarget(CloverEntities.MIMOSA_PLANT.get(), c.level);
      proxy.configure((float)plantBox(c).getXsize(), c.owner, c.garden != null ? c.target : null);
      proxy.setPos(c.point);
      if (c.level.addFreshEntity(proxy)) {
         c.hitSurface = proxy;
         TARGETS.put(proxy, c);
      }
   }

   private static void removeSurface(CloverMimosaCombat.Cast c) {
      if (c.hitSurface != null) {
         TARGETS.remove(c.hitSurface);
         c.hitSurface.discard();
         c.hitSurface = null;
      }
   }

   static boolean acceptsProjectile(MimosaPlantTarget target, Entity source) {
      CloverMimosaCombat.Cast c = TARGETS.get(target);
      return c != null && source instanceof LivingEntity attacker && attackable(c, attacker);
   }

   static boolean projectileHit(MimosaPlantTarget target, DamageSource source, float amount) {
      CloverMimosaCombat.Cast c = TARGETS.get(target);
      if (amount <= 0.0F || c == null || !(source.getEntity() instanceof LivingEntity attacker && attackable(c, attacker))) {
         return false;
      } else if ("mimosa_dream_healing_flower_basket".equals(c.move) && c.target != null && source.is(DamageTypeTags.IS_EXPLOSION)) {
         return false;
      } else {
         if ("mimosa_flower_of_truth".equals(c.move)) {
            breakSprout(c, attacker);
         } else if ("mimosa_dream_healing_flower_basket".equals(c.move) && c.target != null) {
            incoming(c.target, attacker, source, amount);
         } else {
            hitPlant(c, amount, attacker);
         }

         return true;
      }
   }

   static boolean spellPlants(
      LivingEntity caster,
      Vec3 from,
      Predicate<AABB> touches,
      double damage,
      Map<CloverMimosaCombat.PlantKey, Integer> hits,
      int tick,
      int every,
      boolean stops,
      String move,
      long start
   ) {
      if (!TARGETS.isEmpty() && !(damage <= 0.0)) {
         boolean struck = false;
         ArrayList<CloverMimosaCombat.Cast> candidates = new ArrayList<>(TARGETS.values());
         if (stops) {
            candidates.sort(Comparator.comparingDouble(cx -> plantBox(cx).distanceToSqr(from)));
         }

         for (CloverMimosaCombat.Cast c : candidates) {
            if (attackable(c, caster) && (!"mimosa_dream_healing_flower_basket".equals(c.move) || c.target == null)) {
               AABB box = plantBox(c);
               if (touches.test(box) && SpellClip.clear(c.level, from, box.getCenter(), caster)) {
                  CloverMimosaCombat.PlantKey key = new CloverMimosaCombat.PlantKey(
                     c.owner.getUUID(), c.start, c.move, c.garden == null ? -1 : c.target.getId()
                  );
                  Integer last = hits.get(key);
                  if (last == null || every > 0 && tick - last >= every) {
                     hits.put(key, tick);
                     if ("mimosa_flower_of_truth".equals(c.move)) {
                        breakSprout(c, caster);
                     } else {
                        hitPlant(c, spellDamage(caster, damage, move, start), caster);
                     }

                     struck = true;
                     if (stops) {
                        break;
                     }
                  }
               }
            }
         }

         return struck;
      } else {
         return false;
      }
   }

   static double spellDamage(LivingEntity caster, double amount, String move, long start) {
      CloverMimosaCombat.State s = STATES.get(caster);
      if (s == null) {
         return amount;
      } else {
         CloverMimosaCombat.Spell key = start < 0L ? null : new CloverMimosaCombat.Spell(move, start);
         CloverMimosaCombat.Spent existing = key == null ? null : s.spent.get(key);
         if (existing != null) {
            return amount * (1.0 - existing.reduction);
         } else {
            long now = now(caster);
            if (s.weakenUntil > now) {
               amount *= 1.0 - s.weaken;
               if (key != null) {
                  CloverGrimoires.Move def = CloverGrimoires.move(move);
                  s.spent
                     .put(
                        key,
                        new CloverMimosaCombat.Spent(
                           s.weaken, now + Math.max(CloverMimosaKit.page("mimosa_flower_of_truth").weakenTicks(), def == null ? 0 : def.lastTick())
                        )
                     );
               }

               s.weakenUntil = 0L;
            }

            return amount;
         }
      }
   }

   static float incoming(LivingEntity victim, @Nullable LivingEntity attacker, DamageSource source, float amount) {
      if (!(amount <= 0.0F) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
         long now = now(victim);
         CloverMimosaCombat.State target = STATES.get(victim);
         boolean hostile = attacker != null && !ally(attacker, victim);
         if (hostile) {
            boolean spell = source.is(Combat.MOVE) || source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC);
            CloverMimosaCombat.State by = STATES.get(attacker);
            if (by != null && (spell || by.weakenUntil > now && noncaster(attacker))) {
               amount = (float)spellDamage(attacker, amount, Combat.currentMove, Combat.currentCastStart);
            }

            if (attacker instanceof Player) {
               target = state(victim);
               target.fireUntil = now + CloverMimosaKit.underFire().ticks();
            }
         }

         if (target == null) {
            return amount;
         } else {
            if (hostile && attacker != null) {
               amount += (float)popPollen(victim, target, attacker, now);
            }

            resumeMark(target, now);
            if (hostile && target.markUntil > now) {
               amount = (float)(amount * (1.0 + target.mark));
            }

            if (target.shelter != null && PartyLevel.allowsSupport(target.shelter.owner, victim, attacker)) {
               XpAwards.absorbed(target.shelter.owner, victim, attacker, Math.min(target.shelter.pool, (double)amount));
               hitPlant(target.shelter, amount, attacker);
               return 0.0F;
            } else {
               return amount;
            }
         }
      } else {
         return amount;
      }
   }

   private static boolean noncaster(LivingEntity attacker) {
      if (attacker instanceof Player) {
         return false;
      } else {
         String id = Combat.kitOf(attacker);
         FighterDef def = id == null ? null : FighterDefs.get().kit(id);
         return def == null || def.options().stream().noneMatch(o -> !o.move().isEmpty());
      }
   }

   public static boolean strikePlant(ServerPlayer player, double damage) {
      if (!CASTS.isEmpty() && canAct(player) && Double.isFinite(damage) && !(damage <= 0.0)) {
         Vec3 eye = player.getEyePosition();
         Vec3 end = eye.add(look(player).scale(player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE)));
         BlockHitResult wall = SpellClip.clip(player.level(), eye, end, player);
         if (wall.getType() == Type.BLOCK) {
            end = wall.getLocation();
         }

         CloverMimosaCombat.Cast best = null;
         double distance = Double.POSITIVE_INFINITY;

         for (CloverMimosaCombat.Cast c : TARGETS.values()) {
            if (attackable(c, player)) {
               AABB box = plantBox(c);
               Optional<Vec3> hit = box.contains(eye) ? Optional.of(eye) : box.clip(eye, end);
               if (hit.isPresent() && hit.get().distanceToSqr(eye) < distance) {
                  best = c;
                  distance = hit.get().distanceToSqr(eye);
               }
            }
         }

         if (best == null) {
            return false;
         } else {
            long now = now(player);
            CloverMimosaCombat.State s = state(player);
            if (now - s.lastPlantSwing < 6L) {
               return false;
            } else {
               s.lastPlantSwing = now;
               if ("mimosa_flower_of_truth".equals(best.move)) {
                  breakSprout(best, player);
               } else if ("mimosa_dream_healing_flower_basket".equals(best.move) && best.target != null) {
                  DamageSource source = player.damageSources().playerAttack(player);
                  incoming(best.target, player, source, (float)damage);
               } else {
                  hitPlant(best, damage, player);
               }

               return true;
            }
         }
      } else {
         return false;
      }
   }

   static void forget(LivingEntity e) {
      for (CloverMimosaCombat.Cast c : List.copyOf(CASTS)) {
         if (c.owner == e) {
            if (c.auto && c.active && !e.isAlive()) {
               c.detached = true;
            } else {
               finish(c, "break", 2);
            }
         } else if (c.target == e) {
            finish(c, "end");
         } else if (c.sprouts != null) {
            for (CloverMimosaCombat.Cast sprout : c.sprouts) {
               if (sprout.target == e) {
                  finish(sprout, "end");
               }
            }
         }
      }

      CloverMimosaCombat.State s = STATES.remove(e);
      if (s != null) {
         clearDust(e, s);
         endSwiftCue(e, s);
         AttributeInstance attr = e.getAttribute(Attributes.MOVEMENT_SPEED);
         if (attr != null) {
            attr.removeModifier(SPEED);
         }

         CloverMimosaStatus.NONE.apply(e);
      }

      UUID id = e.getUUID();

      for (Entry<LivingEntity, CloverMimosaCombat.State> entry : STATES.entrySet()) {
         LivingEntity other = entry.getKey();
         CloverMimosaCombat.State st = entry.getValue();
         if (st.swiftCueCaster == e) {
            endSwiftCue(other, st);
         }

         if (st.pollen != null && st.pollen.by() == e) {
            st.pollen = null;
         }

         st.fieldDamagedBy.remove(id);
      }
   }

   static void clear() {
      CASTS.clear();
      STATES.clear();
      TARGETS.clear();
   }

   public static void clearForQa(LivingEntity e) {
      forget(e);
      CombatState.drop(e);
      CloverMimosaCombat.State s = STATES.remove(e);
      if (s != null) {
         endSwiftCue(e, s);
      }

      AttributeInstance attr = e.getAttribute(Attributes.MOVEMENT_SPEED);
      if (attr != null) {
         attr.removeModifier(SPEED);
      }
   }

   public static boolean dustedForQa(LivingEntity caster, LivingEntity target) {
      CloverMimosaCombat.State s = STATES.get(target);
      return s != null && s.pollen != null && s.pollen.by() == caster && now(target) < s.pollen.until();
   }

   public static double markForQa(LivingEntity target) {
      CloverMimosaCombat.State s = STATES.get(target);
      if (s == null) {
         return 0.0;
      } else {
         resumeMark(s, now(target));
         return s.markUntil > now(target) ? s.mark : 0.0;
      }
   }

   public static double consumeWeakenForQa(LivingEntity target) {
      return spellDamage(target, 1.0, null, 0L);
   }

   private static final class Cast {
      final LivingEntity owner;
      final ServerLevel level;
      final String move;
      final CloverMimosaKit.Page p;
      final long start;
      final long land;
      final Supplier<Vec3> aim;
      final boolean placed;
      final SkillBuild build;
      final List<LivingEntity> patients = new ArrayList<>();
      final List<CloverMimosaCombat.Signal> signals = new ArrayList<>();
      final Set<LivingEntity> regenTargets = new HashSet<>();
      Vec3 point;
      Vec3 enteredFrom;
      LivingEntity target;
      TruthPracticeContact practice;
      Vec3 lockedTruthAim;
      CloverMimosaCombat.Cast garden;
      List<CloverMimosaCombat.Cast> sprouts;
      CloverMimosaCombat.Field field;
      MimosaPlantTarget hitSurface;
      boolean active;
      boolean auto;
      boolean detached;
      boolean pulsed;
      boolean bloomed;
      boolean releasedRoots;
      boolean ended;
      boolean sneakWasDown;
      boolean rainPaid;
      boolean briarPaid;
      boolean waysidePaid;
      boolean extendedCue;
      int touchHeld;
      int sapTicks;
      double sapGiven;
      @Nullable
      String activeMotionCue;
      long enter;
      long boundAt;
      double pool;
      double poolMax;
      double cap;
      double capMax;
      double capMultiplier = 1.0;
      double healMultiplier = 1.0;
      int capStep = 10;

      Cast(LivingEntity owner, String move, long start, Vec3 point, Supplier<Vec3> aim, boolean placed, SkillBuild build) {
         this.owner = owner;
         this.level = (ServerLevel)owner.level();
         this.move = move;
         this.p = CloverMimosaKit.page(move);
         this.start = start;
         this.land = start + (placed ? CloverMimosaKit.placed().castAt() : this.p.castAt());
         this.point = point;
         this.aim = aim;
         this.placed = placed;
         this.build = build == null ? SkillBuild.EMPTY : build;
      }
   }

   private static final class Field {
      final Map<Integer, Long> nextContact = new HashMap<>();
      final Set<Integer> struckProps = new HashSet<>();
      final CloverMimosaCombat.FieldTree tree = new CloverMimosaCombat.FieldTree();
      MimosaFlowerfieldMotion.State state;
      Vec3 lastAim;
      Vec3 lastSentSteer;
      long lastSentTick = Long.MIN_VALUE;

      Field(MimosaFlowerfieldMotion.State state, Vec3 firstSteer, long sentTick) {
         this.state = state;
         this.lastAim = firstSteer;
         this.lastSentSteer = firstSteer;
         this.lastSentTick = sentTick;
      }
   }

   private static final class FieldTree {
      @Nullable
      UUID patient;
      @Nullable
      UUID foe;
      int heals;
      int hurts;
   }

   private record Heal(LivingEntity target, String kind) {
   }

   private record Offer(double hp, CloverMimosaCombat.Cast cast, @Nullable Runnable onLanded) {
   }

   record PlantKey(UUID caster, long start, String move, int sprout) {
   }

   private record Pollen(LivingEntity by, String move, long castStart, long until, double bonus, boolean bloom) {
   }

   private record Signal(String name, Entity target, Vec3 pos, int value, long tick) {
   }

   private record SignalSource(CloverMimosaCombat.Cast cast, CloverMimosaCombat.Signal signal) {
   }

   private record Spell(String move, long start) {
   }

   private record Spent(double reduction, long until) {
   }

   private static final class State {
      final List<CloverMimosaCombat.Cast> casts = new ArrayList<>();
      CloverMimosaCombat.Cast shelter;
      CloverMimosaCombat.Cast touch;
      CloverMimosaCombat.Cast robe;
      CloverMimosaCombat.Cast roots;
      CloverMimosaCombat.Cast fadingTruth;
      long truthClearAt;
      CloverMimosaCombat.SignalSource outline;
      CloverMimosaCombat.SignalSource marked;
      Vec3 planted;
      long firstBind = -4611686018427387904L;
      long immune;
      long bindFreeUntil;
      long slowUntil;
      long weakenUntil;
      long markUntil;
      long fireUntil;
      long healUntil;
      long lastPlantSwing = -4611686018427387904L;
      long swiftUntil;
      long outlineUntil;
      double weaken;
      double mark;
      double speed = 1.0;
      double swiftAmount;
      boolean regen;
      @Nullable
      ServerPlayer swiftCueCaster;
      @Nullable
      MimosaSkillRules.Mark markUnder;
      @Nullable
      CloverMimosaCombat.Pollen pollen;
      final Map<UUID, Long> fieldDamagedBy = new HashMap<>();
      final Map<CloverMimosaCombat.Spell, CloverMimosaCombat.Spent> spent = new HashMap<>();
      final Map<String, Long> ready = new HashMap<>();
   }
}
