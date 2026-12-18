package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.aim.SpellClip;
import com.blockclover.audio.CloverPlayerSounds;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.combat.clash.ClashIndex;
import com.blockclover.combat.clash.ClashRules;
import com.blockclover.combat.clash.ClashTraits;
import com.blockclover.encounter.ArenaRules;
import com.blockclover.encounter.SoftWalls;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.MagnaSkillRules;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMagnaScorchPayload;
import com.blockclover.network.SpellContactPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverSounds;
import com.blockclover.scaling.PartyLevel;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCue;
import com.blockclover.skill.SkillMoveCaster;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.EnemyProfile;
import com.blockclover.stats.PlayerMana;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.function.DoublePredicate;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags.EntityTypes;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jspecify.annotations.Nullable;

public final class CloverMagnaCombat {
   static final ResourceKey<DamageType> BURN = ResourceKey.create(Registries.DAMAGE_TYPE, BlockClover.id("magna_burn"));
   public static final String CUE_DASH_RUN = "magna_dash_run";
   public static final String CUE_DASH_END = "magna_dash_end";
   public static final String CUE_DASH_AIM = "magna_dash_aim";
   public static final String CUE_STOKED_CAST = "magna_stoked_cast";
   public static final String CUE_STRIDE_BOOST = "magna_stride_boost";
   public static final SkillMoveCaster CINDER_STEP_CASTER = CloverMagnaCombat::tryCastStep;
   private static final Identifier SPEED = BlockClover.id("magna_movement");
   private static final Identifier SKILL_SPEED = BlockClover.id("magna_skill_speed");
   private static final double DROP_TOLERANCE = 0.65;
   private static final int SWEEP_SUBSTEPS = 12;
   private static final List<CloverMagnaFlight> FLIGHTS = new ArrayList<>();
   private static final List<CloverMagnaCombat.Patch> PATCHES = new ArrayList<>();
   private static final List<CloverMagnaCombat.Trail> TRAILS = new ArrayList<>();
   private static final Map<LivingEntity, CloverMagnaCombat.Effects> AFFECTED = new HashMap<>();
   private static final List<CloverMagnaCombat.DelayedSound> DELAYED_SOUNDS = new ArrayList<>();
   private static boolean registered;
   private static boolean trailHitsLive;
   private static int patchIndex;
   private static final int BODIES_NONE = 0;
   private static final int BODIES_BARE = 1;
   private static final int BODIES_WIDE = 2;

   public static CloverMagnaCombat.QaMetrics qaMetrics(LivingEntity player) {
      CloverMagnaCombat.Effects s = AFFECTED.get(player);
      return s == null
         ? CloverMagnaCombat.QaMetrics.EMPTY
         : new CloverMagnaCombat.QaMetrics(
            s.qaBuckshotWalk,
            s.qaPeakLace,
            s.qaDashFeetFreeAge,
            s.qaDashMoved,
            s.qaDashTurnedDeg,
            s.qaFireCutRemoved,
            s.qaWindMitigated,
            s.qaDashEndReason,
            s.qaDashStart,
            s.qaDashDirX,
            s.qaDashDirZ,
            s.qaBlastPos,
            s.qaBlastAge,
            s.qaCrashAge,
            s.airDash
         );
   }

   public static void resetForQa(LivingEntity entity) {
      for (CloverMagnaFlight flight : List.copyOf(FLIGHTS)) {
         if (flight.caster == entity) {
            flight.endRope(true);
            FLIGHTS.remove(flight);
         }
      }

      PATCHES.removeIf(p -> p.source() == entity);
      TRAILS.removeIf(t -> t.owner() == entity);
      forget(entity);
   }

   public static void applyBurnForQa(LivingEntity caster, LivingEntity target, int stacks) {
      burn(caster, target, stacks);
   }

   public static void applySlowForQa(LivingEntity e, int ticks) {
      state(e).slowUntil = now(e) + ticks;
   }

   public static boolean slowedForQa(LivingEntity e) {
      return slowed(e, now(e));
   }

   public static boolean strikeWindForQa(LivingEntity attacker, ServerPlayer target, float amount, long tick) {
      return Combat.strike(attacker, target, new Strike(amount, -1, 0.0, Strike.Kind.MOVE, 0.0, attacker.position()), "yuno_wind_blades_shower", tick);
   }

   public static CloverMagnaCombat.DashProbe probeDashForQa(ServerPlayer player, Vec3 start, double dx, double dz) {
      double dist = Math.hypot(dx, dz);
      double hx = dist > 1.0E-9 ? dx / dist : 0.0;
      double hz = dist > 1.0E-9 ? dz / dist : 1.0;
      CloverMagnaCombat.SweepResult r = sweepDash(player.level(), player, start, dx, dz, hx, hz, 1);
      return new CloverMagnaCombat.DashProbe(r.pos(), r.fraction(), r.reason());
   }

   private CloverMagnaCombat() {
   }

   public static void register() {
      if (!registered) {
         registered = true;
         CloverSkills.registerMoveCaster("magna_cinder_step", CINDER_STEP_CASTER);
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, CloverMagnaCombat::onIncomingPre);
         NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, CloverMagnaCombat::onIncoming);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CloverMagnaCombat::onDamagePost);
         NeoForge.EVENT_BUS.addListener(CloverMagnaCombat::onPlayerTick);
         NeoForge.EVENT_BUS.addListener(CloverMagnaCombat::onAttack);
         NeoForge.EVENT_BUS.addListener(CloverMagnaCombat::onUseItem);
         NeoForge.EVENT_BUS.addListener(e -> forget(e.getEntity()));
         NeoForge.EVENT_BUS.addListener(e -> forget(e.getEntity()));
      }
   }

   private static void ensureRegistered() {
      if (!registered) {
         register();
      }
   }

   private static CloverMagnaCombat.Effects state(LivingEntity e) {
      return AFFECTED.computeIfAbsent(e, ignored -> new CloverMagnaCombat.Effects());
   }

   static long now(LivingEntity e) {
      return e.level().getGameTime();
   }

   static double power(LivingEntity e) {
      return e instanceof Player p ? CloverStats.derived(p).spellDamage() : Combat.moveScale(e);
   }

   static double fireFocus(LivingEntity caster) {
      if (caster instanceof Player p) {
         RoadTrinkets.Collection gear = RoadTrinkets.of(p);
         return gear.worn().isEmpty() ? 1.0 : RoadTrinkets.elementMultiplier(gear, RoadTrinkets.wearer(p), "fire");
      } else {
         return 1.0;
      }
   }

   static int burnStacks(LivingEntity e) {
      CloverMagnaCombat.Effects s = AFFECTED.get(e);
      return s == null ? 0 : s.stacks;
   }

   public static int burnStacksForQa(LivingEntity e) {
      return burnStacks(e);
   }

   static boolean refundMana(ServerPlayer player, double amount) {
      if (amount <= 0.0) {
         return false;
      } else {
         double max = CloverMana.max(player);
         double cur = CloverMana.current(player);
         double before = cur < 0.0 ? max : cur;
         double after = Math.min(max, before + amount);
         if (after <= before + 1.0E-9) {
            return false;
         } else {
            CloverMana.set(player, after);
            return true;
         }
      }
   }

   public static boolean dashBusy(LivingEntity e) {
      CloverMagnaCombat.Effects s = AFFECTED.get(e);
      return s != null && s.dash != null && now(e) < s.dash.actionFree;
   }

   public static boolean flightArmoured(LivingEntity e) {
      CloverMagnaCombat.Effects s = AFFECTED.get(e);
      return s != null && s.dash != null && MagnaSkillRules.dashArmoured(s.dash.done, (int)(now(e) - s.dash.start));
   }

   public static void interrupted(LivingEntity e) {
      CloverMagnaCombat.Effects s = AFFECTED.get(e);
      if (s != null && s.dash != null && !s.dash.done) {
         interruptDash(e, s, "stunned");
         update(e, s);
      }
   }

   static boolean enemy(LivingEntity caster, LivingEntity e) {
      return caster != e && e.isAlive() && !e.isAlliedTo(caster) && Combat.canHarm(caster, e);
   }

   public static void newCast(LivingEntity caster, String id, long start) {
      ensureRegistered();

      for (CloverMagnaFlight f : List.copyOf(FLIGHTS)) {
         if (f.caster == caster) {
            f.tick();
         }
      }

      drop(caster);
      CloverMagnaKit.Page page = CloverMagnaKit.page(id);
      if (page != null) {
         CloverMagnaCombat.Effects s = state(caster);
         s.casting = page;
         s.start = start;
         s.castBuild = SkillBuild.EMPTY;
         s.castWalkOverride = -1.0;
         s.castWalkHeel = null;
         s.castWindCharged = false;
         s.castStoked = 0.0;
         s.releaseSampled = false;
         if (caster instanceof ServerPlayer player && CloverSkills.enabled()) {
            int cid = CloverSkills.castId(start);
            SkillBuild snap = CloverSkills.ofCast(player, cid);
            if (snap.isEmpty()) {
               CloverSkills.snapshotCast(player, cid, id);
               snap = CloverSkills.ofCast(player, cid);
            }

            s.castBuild = snap;
            MagnaSkillRules.Build build = MagnaSkillRules.of(snap);
            if ("magna_exploding_fireball".equals(id) && MagnaSkillRules.canSpendWindCharge(start, s.windUntil, build)) {
               s.castWindCharged = true;
               s.windUntil = -1000000000L;
               CloverSkills.endCue(player, "wind_charge", player);
            } else if ("magna_exploding_buckshot".equals(id)) {
               MagnaSkillRules.BuckshotWalk walk = MagnaSkillRules.buckshotWalk(page.speed(0), build);
               s.qaBuckshotWalk = walk.factor();
               if (walk.heelCueKind() != null) {
                  s.castWalkOverride = walk.factor();
                  s.castWalkHeel = walk.heelCueKind();
                  CloverSkills.cue(
                     player,
                     "magna_stride_boost",
                     player,
                     new SkillCue(31, player.position(), 0.0F, false, Map.of("heel", walk.heelCueKind(), "cast", String.valueOf(start)))
                  );
               }
            }
         }

         update(caster, s);
      }
   }

   static CloverMagnaCombat.CastContext takeCastContext(LivingEntity caster, long start) {
      CloverMagnaCombat.Effects s = AFFECTED.get(caster);
      if (s != null && s.start == start) {
         if (s.casting != null && "magna_exploding_fireball".equals(s.casting.move()) && !s.releaseSampled) {
            sampleFireballRelease(caster, s, now(caster));
         }

         return new CloverMagnaCombat.CastContext(s.castBuild, s.castWindCharged, s.castStoked);
      } else {
         if (caster instanceof ServerPlayer player && CloverSkills.enabled()) {
            SkillBuild snap = CloverSkills.ofCast(player, CloverSkills.castId(start));
            if (!snap.isEmpty()) {
               return new CloverMagnaCombat.CastContext(snap, false, 0.0);
            }
         }

         return CloverMagnaCombat.CastContext.EMPTY;
      }
   }

   public static void drop(LivingEntity caster) {
      for (CloverMagnaFlight flight : FLIGHTS) {
         if (flight.caster == caster) {
            flight.endRope(true);
         }
      }

      CloverMagnaCombat.Effects s = AFFECTED.get(caster);
      if (s != null) {
         if (caster instanceof ServerPlayer player) {
            if (s.castWalkHeel != null) {
               CloverSkills.endCue(player, "magna_stride_boost", player);
            }

            if (s.castStoked > 0.0 && s.casting != null && now(caster) - s.start < s.casting.beat("travel")) {
               CloverSkills.endCue(player, "magna_stoked_cast", player);
            }
         }

         s.casting = null;
         s.plant = null;
         s.castWalkOverride = -1.0;
         s.castWalkHeel = null;
         update(caster, s);
      }
   }

   public static void launch(LivingEntity caster, CastStartPayload locked) {
      FLIGHTS.add(new CloverMagnaFlight(caster, locked));
   }

   public static void punch(LivingEntity caster, long start, CastStartPayload locked) {
      for (CloverMagnaFlight f : FLIGHTS) {
         if (f.caster == caster && f.start == start) {
            f.target = CloverMagnaFlight.targetFeet(locked);
         }
      }
   }

   static void release(CloverMagnaFlight f, LivingEntity victim) {
      CloverMagnaCombat.Effects s = victim == null ? null : AFFECTED.get(victim);
      if (s != null && s.slowOwner == f) {
         s.slowUntil = 0L;
         s.slowOwner = null;
         update(victim, s);
      }

      CloverMagnaCombat.Effects c = AFFECTED.get(f.caster);
      if (c != null && c.start == f.start) {
         c.casting = null;
         c.castWalkOverride = -1.0;
         c.castWalkHeel = null;
         update(f.caster, c);
      }

      CloverCastService.releaseRope(f.caster, f.start);
   }

   static void ropeContact(CloverMagnaFlight flight, Entity target) {
      CloverMagnaCombat.Effects state = state(flight.caster);
      state.ropeStart = flight.start;
      state.ropeTarget = target == null ? -1 : target.getId();
      state.ropeEnd = target == null ? now(flight.caster) : -1L;
   }

   static void ropeEnded(CloverMagnaFlight flight) {
      CloverMagnaCombat.Effects state = AFFECTED.get(flight.caster);
      if (state != null && state.ropeStart == flight.start) {
         state.ropeEnd = now(flight.caster);
      }
   }

   static int spendBurn(LivingEntity e) {
      CloverMagnaCombat.Effects s = AFFECTED.get(e);
      if (s == null) {
         return 0;
      } else {
         int n = s.stacks;
         s.stacks = 0;
         return n;
      }
   }

   private static boolean immune(LivingEntity e) {
      return CloverPlayerGrimoire.is(e, "magna");
   }

   static void burn(LivingEntity caster, LivingEntity e, int stacks) {
      if (e.isAlive() && !immune(e) && !e.isInWater() && !CloverNoelleCombat.blocksBurn(e)) {
         CloverMagnaCombat.Effects s = state(e);
         CloverMagnaKit.Burn b = CloverMagnaKit.burn();
         boolean lit = s.stacks > 0;
         if (!lit) {
            s.burnNext = now(e) + b.every();
         }

         s.stacks = Math.min(b.maxStacks(), s.stacks + stacks);
         s.burner = caster;
         s.expires = MagnaSkillRules.burnUntil(lit, s.expires, now(e), b.ticks());
      }
   }

   static boolean rekindleBurn(LivingEntity e, int ticks) {
      CloverMagnaCombat.Effects s = AFFECTED.get(e);
      if (ticks <= 0 || s == null || s.stacks <= 0) {
         return false;
      } else if (e.isAlive() && !immune(e) && !e.isInWater() && !CloverNoelleCombat.blocksBurn(e)) {
         s.expires = Math.max(s.expires, now(e) + ticks);
         return true;
      } else {
         return false;
      }
   }

   static void slow(CloverMagnaFlight source, LivingEntity e, int ticks) {
      int duration = slowDuration(e, ticks);
      if (duration > 0) {
         CloverMagnaCombat.Effects s = state(e);
         long now = now(e);
         if (now + duration > s.slowUntil) {
            s.slowUntil = now + duration;
            s.slowOwner = source;
            s.slowTicks = ticks;
            s.slowStacks = s.slows > 1 ? 1 : 2;
         }
      }
   }

   static int slowDuration(LivingEntity e, int ticks) {
      CloverMagnaKit.Slow slow = CloverMagnaKit.slow();
      CloverMagnaCombat.Effects s = state(e);
      long now = now(e);
      if (now >= s.drReset) {
         s.slows = 0;
      }

      int duration = (int)Math.round(ticks * slow.repeat().get(Math.min(s.slows, slow.repeat().size() - 1)));
      if (duration == 0) {
         return 0;
      } else {
         s.slows++;
         s.drReset = now + slow.reset();
         return duration;
      }
   }

   static boolean slowed(LivingEntity e, long now) {
      CloverMagnaCombat.Effects s = AFFECTED.get(e);
      return s != null && s.slowUntil > now;
   }

   static void cage(CloverMagnaFlight f, LivingEntity e) {
      long now = now(e);
      StunRules.Clock clock = CombatState.of(e).clock;
      if (now >= clock.bindFreeUntil) {
         int ticks = f.page.ticks();
         if (!(e instanceof EnderDragon)
            && !(e instanceof WitherBoss)
            && !e.is(EntityTypes.BOSSES)
            && !HitStun.armoured(e)
            && (!e.hasData(CloverAttachments.ENEMY_PROFILE) || !((EnemyProfile)e.getData(CloverAttachments.ENEMY_PROFILE)).kind().equals("boss"))) {
            if (!StunRules.bind(clock, now, ticks, CombatTable.get().bind().maxTicks(), CombatTable.get().bind().immune())) {
               return;
            }

            CloverMagnaCombat.Effects s = state(e);
            s.cage = f.target;
            s.radius = f.page.radius();
            if (s.dash != null && !s.dash.done) {
               interruptDash(e, s, "caged");
            }

            CloverCastService.cancel(e);

            for (CloverMagnaFlight rope : FLIGHTS) {
               if (rope.caster == e) {
                  rope.endRope(true);
               }
            }

            Tells.interrupt(e);
         } else {
            slow(f, e, ticks);
         }

         CloverMagnaCombat.Effects s = state(e);
         s.cageOwner = f.caster;
         s.cageNext = now;
         s.cageBurnUntil = now + ticks;
      }
   }

   public static boolean isCaged(LivingEntity e) {
      CloverMagnaCombat.Effects s = AFFECTED.get(e);
      return s != null && s.cage != null && Binds.isBound(e);
   }

   static boolean struggle(ServerPlayer e) {
      if (!isCaged(e)) {
         return false;
      } else {
         StunRules.Clock clock = CombatState.of(e).clock;
         CombatTable.BindRow bind = CombatTable.get().bind();
         if (StunRules.press(clock, now(e), bind.pressCut(), bind.pressGap(), bind.immune())) {
            state(e).cageBurnUntil = clock.bindUntil;
         }

         return true;
      }
   }

   static void breakCage(LivingEntity owner, LivingEntity e, Vec3 centre) {
      CloverMagnaCombat.Effects s = AFFECTED.get(e);
      if (s != null && s.cageOwner == owner && centre.equals(s.cage)) {
         Binds.free(e);
         s.cage = null;
         s.cageBurnUntil = 0L;
         update(e, s);
      }
   }

   public static boolean tryCastStep(ServerPlayer player, SkillBuild rawBuild, int castId) {
      ensureRegistered();
      if (CloverSkills.enabled()) {
         ServerLevel build = player.level();
         if (build instanceof ServerLevel) {
            MagnaSkillRules.Build buildx = MagnaSkillRules.of(rawBuild);
            MagnaSkillRules.DashSpec spec = MagnaSkillRules.cinderStep(buildx);
            if (spec != null && player.isAlive() && !player.isSpectator() && !player.isPassenger() && !player.isFallFlying()) {
               if (CloverTaskLock.active(player)) {
                  return false;
               }

               CloverNoelleCombat.settle(player);
               CloverRevchiCombat.settle(player);
               boolean grounded = grounded(build, player);
               CloverMagnaCombat.Effects was = AFFECTED.get(player);
               if (!isCaged(player)
                  && !Binds.isBound(player)
                  && HitStun.canAct(player)
                  && !CloverNoelleCombat.cannotCast(player)
                  && !CloverNoelleCombat.drowning(player)
                  && !CloverRevchiCombat.cannotCast(player)
                  && (grounded || was == null || !was.airDash)
                  && !player.isInWater()
                  && !player.isInLava()) {
                  long now = build.getGameTime();
                  if (!dashBusy(player)
                     && CloverCastService.casting(player) == null
                     && CloverCastService.readyAt(player.getUUID()) <= now
                     && !CloverSkills.castOrChannelInProgress(player)) {
                     if (!CloverSkills.onCooldown(player, "magna_cinder_step") && !(CloverMagnaKit.cooldownLeft(player, "magna_cinder_step", 0.0F) > 0.0F)) {
                        double manaCost = player.isCreative() ? 0.0 : CloverCastRules.manaCost(spec.mana(), CloverStats.derived(player).manaCost());
                        PlayerMana mana = CloverMana.of(player);
                        if (CloverCastRules.checkMana(manaCost, mana.exhausted(), mana.current()) != CloverCastRules.Refusal.NONE) {
                           return false;
                        }

                        double[] dir = dashWay(player, build);
                        double firstLen = spec.firstTickLength();
                        CloverMagnaCombat.SweepResult probe = sweepDash(
                           build, player, player.position(), dir[0] * firstLen, dir[1] * firstLen, dir[0], dir[1], 1
                        );
                        if (probe.fraction() <= 1.0E-9) {
                           return false;
                        }

                        for (CloverMagnaFlight flight : FLIGHTS) {
                           if (flight.caster == player) {
                              flight.endRope(true);
                           }
                        }

                        CloverComboService.stop(player);
                        if (manaCost > 0.0) {
                           CloverMana.drain(player, manaCost);
                        }

                        double cdMult = CloverStats.derived(player).cooldown();
                        int fullCd = spec.cooldown(cdMult);
                        int dropCd = Math.max(1, spec.dropCooldown(cdMult, CloverMagnaKit.dropCooldown()));
                        player.getCooldowns().addCooldown(BlockClover.id("magna_cinder_step"), fullCd);
                        CloverSkills.startCooldown(player, "magna_cinder_step", dropCd);
                        LivingEntity nearEnemy = findNearestHostile(build, player, MagnaSkillRules.cinderReturnWithin(buildx));
                        CloverMagnaCombat.Effects s = state(player);
                        if (!grounded) {
                           s.airDash = true;
                        }

                        s.casting = null;
                        s.castWalkOverride = -1.0;
                        s.plant = player.position();
                        s.dash = new CloverMagnaCombat.Dash(
                           now,
                           castId,
                           spec,
                           buildx,
                           dir[0],
                           dir[1],
                           fullCd,
                           dropCd,
                           nearEnemy,
                           grounded,
                           floorAt(build, player.position()),
                           player.position(),
                           player.fallDistance
                        );
                        CloverSkills.endCue(player, "magna_dash_end", player);
                        CloverSkills.endCue(player, "magna_dash_aim", player);
                        CloverSkills.cue(
                           player,
                           "magna_dash_run",
                           player,
                           new SkillCue(
                              spec.actionTick() + 9,
                              player.position(),
                              s.dash.launchYaw,
                              false,
                              Map.ofEntries(
                                 Map.entry("start", String.valueOf(now)),
                                 Map.entry("cast", String.valueOf(castId)),
                                 Map.entry("travel", String.valueOf(spec.travelBlocks())),
                                 Map.entry("travelAdd", String.valueOf(spec.travelAddBlocks())),
                                 Map.entry("turnMax", String.valueOf(spec.turnMaxDeg())),
                                 Map.entry("dirX", String.valueOf(dir[0])),
                                 Map.entry("dirZ", String.valueOf(dir[1]))
                              )
                           )
                        );
                        long stoked = MagnaSkillRules.stokedUntil(now, spec, buildx);
                        if (stoked > now) {
                           s.stokedUntil = stoked;
                           CloverSkills.endCue(player, "stoked_embers_primed", player);
                           CloverSkills.cue(
                              player,
                              "stoked_embers_primed",
                              player,
                              new SkillCue((int)(stoked - now), player.position(), 0.0F, false, Map.of("until", String.valueOf(stoked)))
                           );
                        }

                        playSound(build, player, player.position().add(0.0, 0.4, 0.0), "magna/cs_ignite", "cs_ignite", 0.71F);
                        update(player, s);
                        return true;
                     }

                     return false;
                  }

                  return false;
               }

               return false;
            }

            return false;
         }
      }

      return false;
   }

   private static double[] dashWay(ServerPlayer player, ServerLevel level) {
      Input in = player.getLastClientInput();
      if (!in.left() && !in.right() && !in.backward()) {
         Vec3 goal = CloverCastService.aim(player, level, "magna_cinder_step");
         double dx = goal.x - player.getX();
         double dz = goal.z - player.getZ();
         double l = Math.hypot(dx, dz);
         return l > 1.0E-9 ? new double[]{dx / l, dz / l} : dashLaunchDirection(player);
      } else {
         return dashLaunchDirection(player);
      }
   }

   private static double[] dashLaunchDirection(ServerPlayer player) {
      double rad = Math.toRadians(player.getYRot());
      double fx = -Math.sin(rad);
      double fz = Math.cos(rad);
      double rx = -fz;
      Input in = player.getLastClientInput();
      int fIn = (in.forward() ? 1 : 0) - (in.backward() ? 1 : 0);
      int rIn = (in.right() ? 1 : 0) - (in.left() ? 1 : 0);
      double wx = fIn == 0 && rIn == 0 ? fx : fx * fIn + rx * rIn;
      double wz = fIn == 0 && rIn == 0 ? fz : fz * fIn + fx * rIn;
      double len = Math.hypot(wx, wz);
      return len > 1.0E-9 ? new double[]{wx / len, wz / len} : new double[]{0.0, -1.0};
   }

   private static boolean grounded(ServerLevel level, LivingEntity e) {
      double floor = floorAt(level, e.position());
      return Double.isFinite(floor) && e.getY() - floor <= 0.1;
   }

   private static double steerInput(ServerPlayer player) {
      Input in = player.getLastClientInput();
      return (in.right() ? 1.0 : 0.0) - (in.left() ? 1.0 : 0.0);
   }

   @Nullable
   private static LivingEntity findNearestHostile(ServerLevel level, ServerPlayer player, double within) {
      if (within <= 0.0) {
         return null;
      } else {
         LivingEntity best = null;
         double bestDist = within + 1.0E-9;

         for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(within + 1.0, 2.5, within + 1.0))) {
            if (enemy(player, e) && !(Math.abs(e.getY() - player.getY()) > 2.5)) {
               double d = flat(e.position(), player.position());
               if (d <= bestDist - 1.0E-9) {
                  bestDist = d;
                  best = e;
               }
            }
         }

         return best;
      }
   }

   private static void stepDash(ServerPlayer player, CloverMagnaCombat.Effects s, long now) {
      CloverMagnaCombat.Dash d = s.dash;
      if (d != null) {
         int age = (int)(now - d.start);
         ServerLevel level = player.level();
         List<MagnaSkillRules.Body> foes = !d.done && age >= d.spec.startTick() && age <= d.spec.lockTick() ? foes(level, player, d) : List.of();
         if (!d.done) {
            if (player.isSpectator()
               || !HitStun.canAct(player)
               || isCaged(player)
               || Binds.isBound(player)
               || CloverNoelleCombat.drowning(player)
               || CloverTaskLock.active(player)) {
               interruptDash(player, s, isCaged(player) ? "caged" : "stunned");
               return;
            }

            if (age < d.spec.startTick()) {
               aimDash(player, level, d, age);
            } else {
               if (!d.pushed) {
                  launchDash(player, level, d, age, foes);
               }

               flyDash(player, level, s, d, age, now, foes);
            }
         }

         if (s.dash == d) {
            CloverMagnaCombat.Plan plan = null;
            if (!d.done && age >= d.spec.startTick()) {
               plan = age >= d.spec.lockTick() ? restPlan(player, level, d, age) : dashPlan(player, level, d, age + 1, foes, 2);
               updateAhead(player, d, age, plan, age + 1);
            }

            if (age == d.spec.startTick() + 6 && !d.blasted && d.crashTarget < 0) {
               if (d.at.y - floorAt(level, d.at) <= 0.1) {
                  playSound(level, player, d.at, "magna/cs_skid", "cs_skid", 0.71F);
               }

               scheduleSound(level, player, Vec3.ZERO, "magna/cs_crackle", "cs_crackle", 0.71F, now + 1L);
            }

            if (age >= d.spec.startTick() && !d.blasted && d.ringShape == null) {
               warnDash(player, level, d, age, plan, foes);
            }

            if (d.done && !d.blasted && age >= d.spec.blastTick()) {
               dashBlast(player, level, d);
            }

            if (d.done && now >= d.actionFree) {
               CloverSkills.endCast(player, d.castId);
               s.dash = null;
            }
         }
      }
   }

   private static List<MagnaSkillRules.Body> foes(ServerLevel level, ServerPlayer player, CloverMagnaCombat.Dash d) {
      double reach = d.spec.travelBlocks() + CloverMagnaKit.dashTrack().reachAdd() + 1.0;
      List<MagnaSkillRules.Body> out = new ArrayList<>();

      for (LivingEntity e : level.getEntitiesOfClass(
         LivingEntity.class,
         player.getBoundingBox().inflate(reach, 2.5, reach),
         ex -> enemy(player, ex) && !ex.isSpectator() && !ex.isInvisible() && SpellClip.sees(player, ex)
      )) {
         out.add(new MagnaSkillRules.Body(e.getX(), e.getY(), e.getZ(), e.getBbWidth() * 0.5));
      }

      return out;
   }

   private static void aimDash(ServerPlayer player, ServerLevel level, CloverMagnaCombat.Dash d, int age) {
      double[] dir = dashWay(player, level);
      if (!(Math.abs(dir[0] - d.dirX) < 1.0E-6) || !(Math.abs(dir[1] - d.dirZ) < 1.0E-6)) {
         d.aim(dir[0], dir[1]);
         sendDashAim(player, d, age, false);
      }
   }

   private static void sendDashAim(ServerPlayer player, CloverMagnaCombat.Dash d, int age, boolean locked) {
      CloverSkills.endCue(player, "magna_dash_aim", player);
      CloverSkills.cue(
         player,
         "magna_dash_aim",
         player,
         new SkillCue(
            Math.max(1, d.spec.blastTick() - age),
            player.position(),
            d.launchYaw,
            false,
            Map.of(
               "start",
               String.valueOf(d.start),
               "tick",
               String.valueOf(age),
               "dirX",
               String.valueOf(d.dirX),
               "dirZ",
               String.valueOf(d.dirZ),
               "locked",
               locked ? "1" : "0",
               "travel",
               String.valueOf(d.spec.travelBlocks()),
               "ahead",
               String.valueOf(d.ahead)
            )
         )
      );
   }

   private static int aheadOf(ServerPlayer player, CloverMagnaCombat.Dash d, CloverMagnaCombat.Plan plan, int planFrom) {
      int body = plan.body() != null && enemy(player, plan.body()) ? plan.body().getId() : -1;
      return MagnaSkillRules.dashCrashAhead(d.done, planFrom, d.spec.startTick(), plan.reason(), body);
   }

   private static void updateAhead(ServerPlayer player, CloverMagnaCombat.Dash d, int age, CloverMagnaCombat.Plan plan, int planFrom) {
      int ahead = aheadOf(player, d, plan, planFrom);
      if (ahead != d.ahead) {
         d.ahead = ahead;
         sendDashAim(player, d, age, true);
      }
   }

   private static void launchDash(ServerPlayer player, ServerLevel level, CloverMagnaCombat.Dash d, int age, List<MagnaSkillRules.Body> foes) {
      d.pushed = true;
      d.at = player.position();
      CloverMagnaCombat.Effects qa = state(player);
      qa.qaDashStart = d.at;
      qa.qaDashDirX = d.dirX;
      qa.qaDashDirZ = d.dirZ;
      CloverMagnaCombat.Plan plan = dashPlan(player, level, d, d.spec.startTick(), foes, 2);
      if (d.grounded) {
         CloverMagnaCombat.Landing end = lastLanding(level, plan.pts(), d.at.y);
         if (end.cut()) {
            d.spec = d.spec.withTravel(end.len());
            d.capped = true;
            plan = dashPlan(player, level, d, d.spec.startTick(), foes, 2);
         }
      }

      CloverSkills.startCooldown(player, "magna_cinder_step", Math.max(1, d.fullCooldown - age));
      d.ahead = aheadOf(player, d, plan, d.spec.startTick());
      sendDashAim(player, d, age, true);
      playSound(level, player, d.at.add(0.0, 0.5, 0.0), "magna/cs_launch", "cs_launch", 0.71F);
      playSound(level, player, d.at.add(0.0, 0.9, 0.0), "magna/cs_wind", "cs_wind", 0.71F);
      scheduleSound(level, player, new Vec3(0.0, 0.5, 0.0), "magna/cs_rush", "cs_rush", 0.71F, d.start + age + 1L);
   }

   private static void flyDash(
      ServerPlayer player, ServerLevel level, CloverMagnaCombat.Effects s, CloverMagnaCombat.Dash d, int age, long now, List<MagnaSkillRules.Body> foes
   ) {
      Vec3 before = d.at;
      MagnaSkillRules.DashStep step = MagnaSkillRules.dashTickStep(
         age, d.spec, d.dirX, d.dirZ, d.steeredDeg, d.trackedDeg, steerInput(player), before.x, before.y, before.z, foes
      );
      CloverMagnaCombat.SweepResult res = sweepDash(level, player, before, step.dx(), step.dz(), step.headX(), step.headZ(), 2);
      placeDashing(player, d, res.pos());
      d.steeredDeg = step.steeredDeg();
      d.trackedDeg = step.trackedDeg();
      d.turnedDeg = step.turnedDeg();
      d.moved = d.moved + step.arcBlocks() * res.fraction();
      d.path.add(res.pos());
      s.qaDashMoved = d.moved;
      s.qaDashTurnedDeg = d.turnedDeg;
      if (flat(before, res.pos()) > 1.0E-9) {
         layTrail(player, level, d, before, res.pos(), now);
      }

      if (res.fraction() < 0.999999999) {
         LivingEntity e = "body".equals(res.reason()) && res.body() != null && enemy(player, res.body()) ? res.body() : null;
         if (e == null) {
            endDash(player, s, res.reason(), now);
            return;
         }

         Vec3 contact = new Vec3((res.pos().x + e.getX()) / 2.0, res.pos().y, (res.pos().z + e.getZ()) / 2.0);
         d.crashTarget = e.getId();
         s.qaCrashAge = age;
         CloverSkills.cue(
            player,
            "dash_crash",
            player,
            new SkillCue(
               11,
               contact,
               d.launchYaw + (float)d.turnedDeg,
               false,
               Map.of("fixed", "1", "start", String.valueOf(d.start), "target", String.valueOf(e.getId()))
            )
         );
         playSound(level, player, contact.add(0.0, 0.9, 0.0), "magna/cs_crash", "cs_crash", 0.71F);
         Combat.strike(player, e, new Strike((float)(d.spec.crashDamage() * power(player)), -1, 0.0, Strike.Kind.MOVE, 0.0, d.at), "magna_cinder_step", d.start);
         burn(player, e, d.spec.burnStacks());
         endDash(player, s, "crash", now);
      } else if (age >= d.spec.stopTick()) {
         endDash(player, s, d.capped ? "drop" : "done", now);
      }
   }

   private static void placeDashing(ServerPlayer player, CloverMagnaCombat.Dash d, Vec3 pos) {
      player.setDeltaMovement(Vec3.ZERO);
      player.fallDistance = d.fall0;
      player.connection.teleport(new PositionMoveRotation(pos, Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT));
      d.at = player.position();
   }

   private static void warnDash(
      ServerPlayer player, ServerLevel level, CloverMagnaCombat.Dash d, int age, @Nullable CloverMagnaCombat.Plan plan, List<MagnaSkillRules.Body> foes
   ) {
      Vec3 stop = d.ring != null ? d.ring : dashStop(level, d, plan != null ? plan : dashPlan(player, level, d, age + 1, foes, 2));
      TellShape shape = TellShape.circle(blastPoint(level, d, stop), d.spec.blastRadius());
      if (age >= d.spec.lockTick()) {
         if (d.ring == null) {
            d.ring = stop;
         }

         d.ringShape = Tells.lock(player, shape, d.start);
      } else {
         Tells.follow(player, shape, d.start, d.spec.blastTick(), d.start + d.spec.lockTick());
      }
   }

   private static CloverMagnaCombat.Plan dashPlan(
      ServerPlayer player, ServerLevel level, CloverMagnaCombat.Dash d, int t0, List<MagnaSkillRules.Body> foes, int bodies
   ) {
      List<Vec3> pts = new ArrayList<>();
      pts.add(d.at);
      double steered = d.steeredDeg;
      double tracked = d.trackedDeg;
      double steer = steerInput(player);

      for (int t = Math.max(t0, d.spec.startTick()); t <= d.spec.stopTick(); t++) {
         Vec3 from = pts.getLast();
         MagnaSkillRules.DashStep step = MagnaSkillRules.dashTickStep(t, d.spec, d.dirX, d.dirZ, steered, tracked, steer, from.x, from.y, from.z, foes);
         CloverMagnaCombat.SweepResult r = sweepDash(level, player, from, step.dx(), step.dz(), step.headX(), step.headZ(), bodies);
         pts.add(r.pos());
         steered = step.steeredDeg();
         tracked = step.trackedDeg();
         if (r.fraction() < 0.999999999) {
            return new CloverMagnaCombat.Plan(pts, r.reason(), r.body());
         }
      }

      return new CloverMagnaCombat.Plan(pts, "", null);
   }

   private static CloverMagnaCombat.Plan restPlan(ServerPlayer player, ServerLevel level, CloverMagnaCombat.Dash d, int age) {
      if (d.rest == null) {
         d.rest = dashPlan(player, level, d, age + 1, List.of(), 0);
         d.restFrom = age;
      }

      List<Vec3> all = d.rest.pts();
      List<Vec3> pts = all.subList(Math.min(age - d.restFrom, all.size() - 1), all.size());
      if (pts.size() < 2) {
         return new CloverMagnaCombat.Plan(List.copyOf(pts), d.rest.reason(), null);
      } else {
         double x0 = Double.MAX_VALUE;
         double y0 = Double.MAX_VALUE;
         double z0 = Double.MAX_VALUE;
         double x1 = -Double.MAX_VALUE;
         double y1 = -Double.MAX_VALUE;
         double z1 = -Double.MAX_VALUE;

         for (Vec3 p : pts) {
            x0 = Math.min(x0, p.x);
            y0 = Math.min(y0, p.y);
            z0 = Math.min(z0, p.z);
            x1 = Math.max(x1, p.x);
            y1 = Math.max(y1, p.y);
            z1 = Math.max(z1, p.z);
         }

         List<LivingEntity> bodies = level.getEntitiesOfClass(
            LivingEntity.class, new AABB(x0, y0, z0, x1, y1, z1).inflate(2.0, 2.0, 2.0), o -> o != player && o.isAlive() && !o.isSpectator()
         );

         for (int i = 1; i < pts.size(); i++) {
            Vec3 a = pts.get(i - 1);
            Vec3 b = pts.get(i);
            double dx = b.x - a.x;
            double dz = b.z - a.z;
            double clear = 0.0;

            for (int k = 1; k <= 12; k++) {
               double frac = k / 12.0;
               CloverMagnaCombat.SweepResult hit = bodyMet(player, bodies, 2, a, dx, dz, a.y, clear, frac);
               if (hit != null) {
                  List<Vec3> cut = new ArrayList<>(pts.subList(0, i));
                  cut.add(hit.pos());
                  return new CloverMagnaCombat.Plan(cut, "body", hit.body());
               }

               clear = frac;
            }
         }

         return new CloverMagnaCombat.Plan(List.copyOf(pts), d.rest.reason(), null);
      }
   }

   private static Vec3 dashStop(ServerLevel level, CloverMagnaCombat.Dash d, CloverMagnaCombat.Plan plan) {
      List<Vec3> pts = plan.pts();
      if (!d.grounded) {
         return pts.getLast();
      } else {
         List<Vec3> all = new ArrayList<>(d.path.subList(0, d.path.size() - 1));
         all.addAll(pts);
         return lastLanding(level, all, d.path.getFirst().y).pos();
      }
   }

   private static CloverMagnaCombat.Landing lastLanding(ServerLevel level, List<Vec3> pts, double y) {
      double maxDrop = CloverMagnaKit.dashGround().maxDrop();
      Predicate<Vec3> lands = p -> y - standFloorAt(level, p) <= maxDrop + 1.0E-9;
      double[] lens = new double[pts.size()];

      for (int i = 1; i < pts.size(); i++) {
         lens[i] = lens[i - 1] + flat(pts.get(i - 1), pts.get(i));
      }

      if (lands.test(pts.getLast())) {
         return new CloverMagnaCombat.Landing(pts.getLast(), lens[pts.size() - 1], false);
      } else {
         for (int i = pts.size() - 2; i >= 0; i--) {
            if (lands.test(pts.get(i))) {
               Vec3 a = pts.get(i);
               Vec3 b = pts.get(i + 1);
               double lo = 0.0;
               double hi = 1.0;

               for (int n = 0; n < 20; n++) {
                  double mid = (lo + hi) / 2.0;
                  if (lands.test(a.lerp(b, mid))) {
                     lo = mid;
                  } else {
                     hi = mid;
                  }
               }

               return new CloverMagnaCombat.Landing(a.lerp(b, lo), lens[i] + (lens[i + 1] - lens[i]) * lo, true);
            }
         }

         return new CloverMagnaCombat.Landing(pts.getFirst(), 0.0, true);
      }
   }

   private static double floorAt(ServerLevel level, Vec3 p) {
      if (!level.hasChunkAt(BlockPos.containing(p))) {
         return Double.NaN;
      } else {
         BlockHitResult hit = SpellClip.ground(level, p.add(0.0, 0.05, 0.0), p.subtract(0.0, 64.0, 0.0));
         return hit.getType() == Type.BLOCK ? hit.getLocation().y : Double.NaN;
      }
   }

   private static double standFloorAt(ServerLevel level, Vec3 p) {
      if (!level.hasChunkAt(BlockPos.containing(p))) {
         return Double.NaN;
      } else {
         BlockHitResult hit = SpellClip.ground(level, p.add(0.0, 0.05, 0.0), p.subtract(0.0, 64.0, 0.0));
         if (hit.getType() != Type.BLOCK) {
            return Double.NaN;
         } else {
            BlockPos at = hit.getBlockPos();
            return !level.getFluidState(at).is(FluidTags.LAVA) && !level.getBlockState(at).is(Blocks.MAGMA_BLOCK) ? hit.getLocation().y : Double.NaN;
         }
      }
   }

   private static Vec3 blastPoint(ServerLevel level, CloverMagnaCombat.Dash d, Vec3 ring) {
      double under = floorAt(level, ring);
      return new Vec3(ring.x, d.floor0 - under <= CloverMagnaKit.dashGround().maxDrop() + 1.0E-9 ? under : ring.y, ring.z);
   }

   private static boolean floored(ServerLevel level, Vec3 pos, double r) {
      double centre = floorAt(level, pos);

      for (int i = 0; i < 16; i++) {
         double a = i * Math.PI / 4.0;
         double k = i < 8 ? r : r / 2.0;
         if (!(Math.abs(floorAt(level, new Vec3(pos.x + k * Math.sin(a), pos.y, pos.z + k * Math.cos(a))) - centre) <= 0.001)) {
            return false;
         }
      }

      return Double.isFinite(centre);
   }

   private static void layTrail(ServerPlayer player, ServerLevel level, CloverMagnaCombat.Dash d, Vec3 a, Vec3 b, long now) {
      double maxDrop = CloverMagnaKit.dashGround().maxDrop();
      DoublePredicate lands = u -> d.floor0 - standFloorAt(level, a.lerp(b, u)) <= maxDrop + 1.0E-9;
      double u0 = 0.0;
      double u1 = 1.0;
      if (!lands.test(0.0) && !lands.test(1.0)) {
         if (!lands.test(0.5)) {
            return;
         }

         u0 = trailEdge(lands, 0.0, 0.5);
         u1 = trailEdge(lands, 1.0, 0.5);
      } else if (!lands.test(0.0)) {
         u0 = trailEdge(lands, 1.0, 0.0);
      } else if (!lands.test(1.0)) {
         u1 = trailEdge(lands, 0.0, 1.0);
      }

      Vec3 mid = a.lerp(b, (u0 + u1) / 2.0);
      BlockHitResult floor = SpellClip.ground(level, mid.add(0.0, 0.05, 0.0), mid.subtract(0.0, 64.0, 0.0));
      if (floor.getType() == Type.BLOCK
         && level.getFluidState(floor.getBlockPos()).isEmpty()
         && !level.getBlockState(floor.getBlockPos()).is(Blocks.MAGMA_BLOCK)) {
         double y = floor.getLocation().y;
         Vec3 p = new Vec3(a.x + (b.x - a.x) * u0, y, a.z + (b.z - a.z) * u0);
         Vec3 q = new Vec3(a.x + (b.x - a.x) * u1, y, a.z + (b.z - a.z) * u1);
         if (!(flat(p, q) <= 1.0E-9)) {
            Vec3 at = new Vec3(mid.x, y, mid.z);
            long until = now + d.spec.trailTicks();
            TRAILS.add(
               new CloverMagnaCombat.Trail(
                  player,
                  level,
                  new CloverMagnaCombat.TrailKey(player.getId(), d.start),
                  p,
                  q,
                  at,
                  d.spec.trailHalfWidth(),
                  until,
                  d.spec.trailEvery(),
                  d.spec.trailMaxStacks()
               )
            );
            float yaw = CloverAimMath.rotation(new Vec3(q.x - p.x, 0.0, q.z - p.z))[0];
            CloverSkills.cue(
               player,
               "dash_trail",
               player,
               new SkillCue(
                  d.spec.trailTicks(),
                  at,
                  yaw,
                  false,
                  Map.of(
                     "fixed",
                     "1",
                     "start",
                     String.valueOf(d.start),
                     "from",
                     String.valueOf(now),
                     "until",
                     String.valueOf(until),
                     "a",
                     p.x + "," + p.y + "," + p.z,
                     "b",
                     q.x + "," + q.y + "," + q.z,
                     "len",
                     String.valueOf(flat(p, q)),
                     "half",
                     String.valueOf(d.spec.trailHalfWidth())
                  )
               )
            );
         }
      }
   }

   private static double trailEdge(DoublePredicate lands, double lo, double hi) {
      boolean atLo = lands.test(lo);

      for (int n = 0; n < 20; n++) {
         double mid = (lo + hi) / 2.0;
         if (lands.test(mid) == atLo) {
            lo = mid;
         } else {
            hi = mid;
         }
      }

      return atLo ? lo : hi;
   }

   private static void tickTrails() {
      if (TRAILS.isEmpty()) {
         if (trailHitsLive) {
            for (CloverMagnaCombat.Effects s : AFFECTED.values()) {
               s.trailHits.clear();
            }
         }

         trailHitsLive = false;
      } else {
         trailHitsLive = true;
         Map<LivingEntity, Set<CloverMagnaCombat.TrailKey>> on = new LinkedHashMap<>();
         Map<CloverMagnaCombat.TrailKey, CloverMagnaCombat.Trail> live = new HashMap<>();

         for (CloverMagnaCombat.Trail t : List.copyOf(TRAILS)) {
            long now = t.level().getGameTime();
            if (now < t.until() && !t.owner().isRemoved() && t.owner().level() == t.level()) {
               live.putIfAbsent(t.key(), t);
               AABB box = new AABB(t.a(), t.b()).inflate(t.half() + 1.0, 1.0, t.half() + 1.0);

               for (LivingEntity e : t.level().getEntitiesOfClass(LivingEntity.class, box)) {
                  Set<CloverMagnaCombat.TrailKey> counted = on.get(e);
                  if ((counted == null || !counted.contains(t.key()))
                     && enemy(t.owner(), e)
                     && !(Math.abs(e.getY() - t.a().y) > 1.000000001)
                     && !(segmentDistance(e.position(), t.a(), t.b()) > t.half() + 1.0E-9)
                     && visible(t.owner(), t.mid(), e)) {
                     CloverMagnaCombat.Effects es = AFFECTED.get(e);
                     if (es == null || now >= es.pushedUntil) {
                        on.computeIfAbsent(e, k -> new HashSet<>()).add(t.key());
                     }
                  }
               }
            } else {
               TRAILS.remove(t);
            }
         }

         on.keySet().forEach(CloverMagnaCombat::state);

         for (Entry<LivingEntity, CloverMagnaCombat.Effects> entry : List.copyOf(AFFECTED.entrySet())) {
            CloverMagnaCombat.Effects es = entry.getValue();
            Set<CloverMagnaCombat.TrailKey> here = on.getOrDefault(entry.getKey(), Set.of());
            if (!es.trailHits.isEmpty() || !here.isEmpty()) {
               es.trailHits.keySet().retainAll(live.keySet());

               for (Entry<CloverMagnaCombat.TrailKey, int[]> hit : es.trailHits.entrySet()) {
                  if (!here.contains(hit.getKey())) {
                     hit.getValue()[1] = 0;
                  }
               }

               for (CloverMagnaCombat.TrailKey k : here) {
                  CloverMagnaCombat.Trail tx = live.get(k);
                  int[] r = es.trailHits.computeIfAbsent(k, x -> new int[2]);
                  if (r[1]++ % tx.every() == 0 && r[0] < tx.max()) {
                     r[0]++;
                     burn(tx.owner(), entry.getKey(), 1);
                  }
               }
            }
         }
      }
   }

   private static double segmentDistance(Vec3 p, Vec3 a, Vec3 b) {
      double x = b.x - a.x;
      double z = b.z - a.z;
      double l = x * x + z * z;
      double u = l < 1.0E-9 ? 0.0 : Math.max(0.0, Math.min(1.0, ((p.x - a.x) * x + (p.z - a.z) * z) / l));
      return Math.hypot(p.x - a.x - x * u, p.z - a.z - z * u);
   }

   private static void dashBlast(ServerPlayer player, ServerLevel level, CloverMagnaCombat.Dash d) {
      d.blasted = true;
      Vec3 pos = d.ringShape != null ? d.ringShape.origin() : blastPoint(level, d, d.ring != null ? d.ring : player.position());
      double radius = d.spec.blastRadius();
      double reach = radius + CloverMagnaKit.bodyRadius();
      double height = d.spec.blastHeight();
      CloverMagnaCombat.Effects qa = state(player);
      qa.qaBlastPos = pos;
      qa.qaBlastAge = (int)(level.getGameTime() - d.start);
      CloverSkills.cue(
         player,
         "dash_blast",
         player,
         new SkillCue(
            84,
            pos,
            0.0F,
            false,
            Map.of("fixed", "1", "start", String.valueOf(d.start), "radius", String.valueOf(radius), "floored", floored(level, pos, radius) ? "1" : "0")
         )
      );
      playSound(level, player, pos.add(0.0, 0.4, 0.0), "magna/cs_blast", "cs_blast", 0.71F);
      playSound(level, player, pos.add(0.0, 0.1, 0.0), "magna/cs_stomp", "cs_stomp", 0.71F);
      scheduleSound(level, player, Vec3.ZERO, "magna/cs_embers", "cs_embers", 0.71F, level.getGameTime() + 3L);

      for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos, pos).inflate(reach + 1.0, height + 1.0, reach + 1.0))) {
         if (enemy(player, e) && !(Math.abs(e.getY() - pos.y) > height + 1.0E-9) && !(flat(e.position(), pos) > reach + 1.0E-9) && visible(player, pos, e)) {
            HitFeelKey.lastContact(player);
            Combat.strike(
               player, e, new Strike((float)(d.spec.blastDamage() * power(player)), -1, 0.0, Strike.Kind.MOVE, 0.0, pos), "magna_cinder_step", d.start
            );
            burn(player, e, d.spec.burnStacks());
         }
      }
   }

   private static void interruptDash(LivingEntity entity, CloverMagnaCombat.Effects s, String reason) {
      CloverMagnaCombat.Dash d = s.dash;
      if (d != null && !d.done) {
         long now = now(entity);
         int age = (int)(now - d.start);
         if (age >= d.spec.startTick() && d.pushed) {
            if (entity instanceof ServerPlayer player) {
               endDash(player, s, reason, now);
            } else {
               d.done = true;
               d.blasted = true;
            }
         } else {
            s.qaDashEndReason = "pre:" + reason;
            d.done = true;
            d.blasted = true;
            d.full = false;
            d.feetFree = now;
            d.actionFree = now;
            if (entity instanceof ServerPlayer player) {
               int left = (int)Math.max(1L, d.start + d.dropCooldown - now);
               player.getCooldowns().addCooldown(BlockClover.id("magna_cinder_step"), left);
               CloverSkills.endCue(player, "magna_dash_run", player);
               CloverSkills.endCue(player, "magna_dash_aim", player);
               CloverSkills.endCast(player, d.castId);
            }

            s.dash = null;
         }
      }
   }

   private static void endDash(ServerPlayer player, CloverMagnaCombat.Effects s, String reason, long now) {
      CloverMagnaCombat.Dash d = s.dash;
      if (d != null && !d.done) {
         ServerLevel level = player.level();
         if (d.grounded) {
            CloverMagnaCombat.Landing end = lastLanding(level, d.path, d.path.getFirst().y);
            if (end.cut()) {
               placeDashing(player, d, end.pos());
               d.moved = end.len();
               if ("done".equals(reason)) {
                  reason = "drop";
               }
            }
         }

         d.done = true;
         d.full = MagnaSkillRules.dashFull(reason);
         d.feetFree = d.start + d.spec.walkTick();
         d.actionFree = d.start + d.spec.actionTick();
         if (d.ring == null) {
            d.ring = player.position();
         }

         boolean broken = MagnaSkillRules.dashInterrupt(reason);
         if (broken) {
            d.blasted = true;
            Tells.drop(player);
         }

         s.qaDashFeetFreeAge = (int)(d.feetFree - d.start);
         s.qaDashMoved = d.moved;
         s.qaDashTurnedDeg = d.turnedDeg;
         s.qaDashEndReason = reason;
         s.plant = player.position();
         int endAge = (int)Math.max(0L, now - d.start);
         CloverSkills.cue(
            player,
            "magna_dash_end",
            player,
            new SkillCue(
               Math.max(1, d.spec.actionTick() + 9 - endAge),
               player.position(),
               d.launchYaw + (float)d.turnedDeg,
               false,
               Map.of(
                  "start",
                  String.valueOf(d.start),
                  "age",
                  String.valueOf(endAge),
                  "full",
                  d.full ? "1" : "0",
                  "reason",
                  reason,
                  "moved",
                  String.valueOf(d.moved),
                  "turned",
                  String.valueOf(d.turnedDeg),
                  "feetFree",
                  String.valueOf(d.feetFree),
                  "target",
                  String.valueOf(d.crashTarget)
               )
            )
         );
         LivingEntity near = d.nearEnemy;
         boolean nearAlive = near != null && near.isAlive() && !near.isRemoved() && near.level() == player.level();
         double endDist = nearAlive ? flat(near.position(), player.position()) : 0.0;
         MagnaSkillRules.RefundOutcome refund = MagnaSkillRules.cinderReturnRefund(reason, near != null, nearAlive, endDist, d.build);
         if (refund.triggered() && refundMana(player, refund.mana()) && refund.cueKind() != null) {
            CloverSkills.cue(player, refund.cueKind(), player, new SkillCue(21, player.position(), 0.0F, false));
         }

         MagnaSkillRules.Shed shed = MagnaSkillRules.shedTheFlames(
            d.full,
            slowed(player, now),
            isInIgnition(player),
            player.isInWater() ? 0 : player.getRemainingFireTicks(),
            CloverSkills.onCooldown(player, "magna_singe_the_hem"),
            d.build
         );
         if (shed.triggered()) {
            CloverSkills.startCooldown(player, "magna_singe_the_hem", shed.icdTicks());
            if (shed.endSlow()) {
               s.slowUntil = now;
               s.slowOwner = null;
            }

            if (shed.cut().cut()) {
               applyFireCut(player, shed.cut(), "magna_singe_the_hem");
            }
         }
      }
   }

   private static CloverMagnaCombat.SweepResult sweepDash(
      ServerLevel level, ServerPlayer player, Vec3 startPos, double dx, double dz, double headX, double headZ, int bodies
   ) {
      double dist = Math.hypot(dx, dz);
      if (dist <= 1.0E-9) {
         return new CloverMagnaCombat.SweepResult(startPos, 1.0, "", null);
      } else {
         double halfW = player.getBbWidth() * 0.5;
         double height = player.getBbHeight();
         double maxStep = CloverMagnaKit.dashGround().stepUp();
         double lead = CloverMagnaKit.dashLeadBlocks();
         double bodyR = Math.max(halfW, CloverMagnaKit.bodyRadius());
         int leadSamples = Math.max(4, (int)Math.ceil(lead / 0.25));
         List<LivingEntity> nearbyBodies = bodies == 0
            ? List.of()
            : level.getEntitiesOfClass(
               LivingEntity.class,
               boxAt(startPos.x, startPos.y, startPos.z, halfW, height).expandTowards(dx, 0.0, dz).inflate(bodyR + 1.0, 2.0, bodyR + 1.0),
               o -> o != player && o.isAlive() && !o.isSpectator()
            );
         Vec3 cur = startPos;
         boolean gates = SoftWalls.active(player);
         double clearFrac = 0.0;

         for (int i = 1; i <= 12; i++) {
            double frac = i / 12.0;
            double nx = startPos.x + dx * frac;
            double nz = startPos.z + dz * frac;
            BlockPos at = BlockPos.containing(nx, cur.y, nz);
            if (!level.isLoaded(at)) {
               return new CloverMagnaCombat.SweepResult(cur, clearFrac, "unloaded", null);
            }

            if (!level.getWorldBorder().isWithinBounds(at) || !ArenaRules.withinFight(player, new Vec3(nx, cur.y, nz))) {
               return new CloverMagnaCombat.SweepResult(cur, clearFrac, "edge", null);
            }

            double nextY = cur.y;
            if (!level.noCollision(player, boxAt(nx, cur.y, nz, halfW, height))) {
               double stepY = stepUpY(level, player, nx, cur.y, nz, halfW, height, maxStep);
               if (!Double.isFinite(stepY)) {
                  boolean feetClear = level.noCollision(player, boxAt(nx, cur.y, nz, halfW, Math.min(0.9, height * 0.5)));
                  return new CloverMagnaCombat.SweepResult(cur, clearFrac, feetClear ? "ceiling" : "wall", null);
               }

               nextY = stepY;
            }

            Vec3 next = new Vec3(nx, nextY, nz);
            if (gates && SoftWalls.blocksStep(player, cur, next, halfW, 0.0)) {
               return new CloverMagnaCombat.SweepResult(cur, clearFrac, "wall", null);
            }

            String hazard = footHazard(level, nx, nextY, nz, halfW);
            if (!hazard.isEmpty()) {
               return new CloverMagnaCombat.SweepResult(cur, clearFrac, hazard, null);
            }

            double leadY = nextY;

            for (int k = 1; k <= leadSamples; k++) {
               double lx = nx + headX * lead * ((double)k / leadSamples);
               double lz = nz + headZ * lead * ((double)k / leadSamples);
               if (!level.noCollision(player, boxAt(lx, leadY, lz, bodyR, height))) {
                  double stairY = stepUpY(level, player, lx, leadY, lz, bodyR, height, maxStep);
                  if (!Double.isFinite(stairY)) {
                     return new CloverMagnaCombat.SweepResult(cur, clearFrac, "wall", null);
                  }

                  leadY = stairY;
               }
            }

            CloverMagnaCombat.SweepResult met = bodyMet(player, nearbyBodies, bodies, startPos, dx, dz, cur.y, clearFrac, frac);
            if (met != null) {
               return met;
            }

            cur = next;
            clearFrac = frac;
         }

         return new CloverMagnaCombat.SweepResult(cur, 1.0, "", null);
      }
   }

   @Nullable
   private static CloverMagnaCombat.SweepResult bodyMet(
      ServerPlayer player, List<LivingEntity> bodies, int mode, Vec3 start, double dx, double dz, double y, double clear, double frac
   ) {
      if (mode == 0) {
         return null;
      } else {
         double bodyR = Math.max(player.getBbWidth() * 0.5, CloverMagnaKit.bodyRadius());
         double shroud = CloverMagnaKit.crashReach() - 2.0 * CloverMagnaKit.bodyRadius();
         Vec3 candidate = new Vec3(start.x + dx * frac, y, start.z + dz * frac);

         for (LivingEntity other : bodies) {
            if (!(Math.abs(other.getY() - y) > 2.0)) {
               double minDist = other.getBbWidth() * 0.5 + bodyR + (mode == 2 && enemy(player, other) ? shroud : 0.0);
               double dNext = flat(other.position(), candidate);
               if (dNext < minDist - 1.0E-9 && dNext < flat(other.position(), start) - 1.0E-9) {
                  double lo = clear;
                  double hi = frac;

                  for (int n = 0; n < 12; n++) {
                     double mid = (lo + hi) / 2.0;
                     if (flat(other.position(), new Vec3(start.x + dx * mid, 0.0, start.z + dz * mid)) < minDist - 1.0E-9) {
                        hi = mid;
                     } else {
                        lo = mid;
                     }
                  }

                  return new CloverMagnaCombat.SweepResult(new Vec3(start.x + dx * lo, y, start.z + dz * lo), lo, "body", other);
               }
            }
         }

         return null;
      }
   }

   private static String footHazard(ServerLevel level, double x, double y, double z, double halfW) {
      MutableBlockPos pos = new MutableBlockPos();
      int y0 = (int)Math.floor(y + 0.001);
      int y1 = (int)Math.floor(y + 0.5);

      for (int bx = (int)Math.floor(x - halfW); bx <= (int)Math.floor(x + halfW); bx++) {
         for (int bz = (int)Math.floor(z - halfW); bz <= (int)Math.floor(z + halfW); bz++) {
            for (int by = y0; by <= y1; by++) {
               if (!level.hasChunkAt(pos.set(bx, by, bz))) {
                  return "unloaded";
               }

               BlockState bs = level.getBlockState(pos);
               if (bs.getFluidState().is(FluidTags.LAVA)) {
                  return "lava";
               }

               if (bs.is(BlockTags.FIRE) || CampfireBlock.isLitCampfire(bs)) {
                  return "fire";
               }
            }
         }
      }

      return "";
   }

   private static double stepUpY(ServerLevel level, ServerPlayer player, double x, double baseY, double z, double halfW, double height, double maxStep) {
      AABB lifted = boxAt(x, baseY + maxStep, z, halfW, height);
      if (!level.noCollision(player, lifted)) {
         for (int s = 1; s <= 6; s++) {
            double tryY = baseY + maxStep * (s / 6.0);
            if (level.noCollision(player, boxAt(x, tryY, z, halfW, height))) {
               return tryY;
            }
         }

         return Double.NaN;
      } else {
         AABB sweep = boxAt(x, baseY, z, halfW, height + maxStep);
         double dy = -maxStep;

         for (VoxelShape shape : level.getBlockCollisions(player, sweep)) {
            dy = shape.collide(Axis.Y, lifted, dy);
         }

         double landedY = baseY + maxStep + dy;
         return landedY > baseY + 1.0E-4 && landedY <= baseY + maxStep + 1.0E-4 && level.noCollision(player, boxAt(x, landedY, z, halfW, height))
            ? landedY
            : Double.NaN;
      }
   }

   private static AABB boxAt(double x, double y, double z, double halfW, double height) {
      return new AABB(x - halfW, y, z - halfW, x + halfW, y + height, z + halfW);
   }

   private static boolean isWindHit(DamageSource source, String resolvingMove) {
      return "wind".equals(RoadTrinkets.moveElement(resolvingMove)) || source.is(DamageTypes.WIND_CHARGE);
   }

   private static void onIncomingPre(LivingIncomingDamageEvent event) {
      if (!event.getEntity().level().isClientSide() && event.getEntity() instanceof ServerPlayer player && CloverSkills.enabled()) {
         CloverMagnaCombat.Effects s = AFFECTED.get(player);
         if (s != null && now(player) <= s.mittUntil) {
            s.mittPreAmount = event.getAmount();
            s.mittPreGuardBlows = CombatState.guardedBlows(player);
         }
      }
   }

   private static void onIncoming(LivingIncomingDamageEvent event) {
      if (!event.getEntity().level().isClientSide() && event.getEntity() instanceof ServerPlayer player && CloverSkills.enabled() && !event.isCanceled()) {
         DamageSource source = event.getSource();
         if (!source.is(BURN)) {
            if (source.is(DamageTypeTags.IS_FIRE) && CloverPlayerGrimoire.is(player, "magna")) {
               state(player);
            }

            if (source.getEntity() instanceof LivingEntity attacker && attacker != player) {
               if (isWindHit(source, Combat.resolvingMove()) && Combat.canHarm(attacker, player) && !player.isAlliedTo(attacker)) {
                  CloverMagnaCombat.Effects s = AFFECTED.get(player);
                  if (s != null && !(event.getAmount() <= 0.0F)) {
                     MagnaSkillRules.Build build = MagnaSkillRules.of(CloverSkills.of(player));
                     long nowTick = now(player);
                     MagnaSkillRules.MittOutcome mitt = MagnaSkillRules.mitigateWindHit(true, event.getAmount(), nowTick, s.mittUntil, build);
                     if (mitt.triggered()) {
                        s.mittUntil = -1000000000L;
                        boolean thisBlowGuarded = CombatState.guardedBlows(player) != s.mittPreGuardBlows;
                        double guardScale = thisBlowGuarded && s.mittPreAmount > 1.0E-6F
                           ? Math.clamp((double)(event.getAmount() / s.mittPreAmount), 0.0, 1.0)
                           : 1.0;
                        double effectiveReduce = mitt.reducedBy() * guardScale * PartyLevel.bonusStrength(player);
                        s.qaWindMitigated += effectiveReduce;
                        event.setAmount((float)Math.max(0.0, event.getAmount() - effectiveReduce));
                        Vec3 dir = attacker.position().subtract(player.position()).multiply(1.0, 0.0, 1.0);
                        dir = dir.horizontalDistanceSqr() > 1.0E-8 ? dir.normalize() : player.getLookAngle().multiply(1.0, 0.0, 1.0).normalize();
                        Vec3 bracePos = player.position().add(dir.x * 0.45, 1.02, dir.z * 0.45);
                        float yaw = MagnaSkillRules.contactCueYawDeg(player.getX(), player.getZ(), attacker.getX(), attacker.getZ());
                        CloverSkills.cue(player, "catchers_mitt_brace", player, new SkillCue(14, bracePos, yaw, false, Map.of("fixed", "1", "fixedYaw", "1")));
                     }
                  }
               }
            }
         }
      }
   }

   private static void onDamagePost(Post event) {
      if (!event.getEntity().level().isClientSide() && event.getEntity() instanceof ServerPlayer player && player.isAlive() && CloverSkills.enabled()) {
         DamageSource source = event.getSource();
         if (!source.is(BURN) && source.getEntity() instanceof LivingEntity attacker && attacker != player) {
            boolean wind = isWindHit(source, Combat.resolvingMove());
            if (wind) {
               boolean hostile = Combat.canHarm(attacker, player) && !player.isAlliedTo(attacker);
               MagnaSkillRules.Build build = MagnaSkillRules.of(CloverSkills.of(player));
               boolean onIcd = CloverSkills.onCooldown(player, "magna_wind_in_the_furnace");
               long now = now(player);
               MagnaSkillRules.WindChargeOutcome out = MagnaSkillRules.onHostileWindDamage(
                  true, hostile, player.isAlive(), event.getHealthDamage(), now, onIcd, build
               );
               if (out.armed()) {
                  CloverMagnaCombat.Effects s = state(player);
                  s.windUntil = out.windUntil();
                  if (out.mittUntil() > -1000000000L) {
                     s.mittUntil = out.mittUntil();
                  }

                  CloverSkills.startCooldown(player, "magna_wind_in_the_furnace", out.icdTicks());
                  CloverSkills.endCue(player, "wind_charge", player);
                  CloverSkills.cue(player, "wind_charge", player, new SkillCue(out.windCueTicks(), player.position(), 0.0F, false));
                  ServerLevel level = player.level();
                  playSound(level, player, player.position().add(0.0, 1.2, 0.0), "magna/wf_intake", "wf_intake", 0.71F);
                  scheduleSound(level, player, new Vec3(0.0, 1.2, 0.0), "magna/wf_catch", "wf_catch", 0.71F, now + 3L);
               }
            }
         }
      }
   }

   private static void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
      if (event.getEntity() instanceof ServerPlayer player && player.isAlive() && CloverSkills.enabled() && player.level().tickRateManager().runsNormally()) {
         CloverMagnaCombat.Effects s = AFFECTED.get(player);
         int fireTicks = player.getRemainingFireTicks();
         if (s != null || fireTicks > 0 || player.isInLava()) {
            MagnaSkillRules.Build build = MagnaSkillRules.of(CloverSkills.of(player));
            if (s != null || build.has("magna_cold_cuff") || build.has("magna_singe_the_hem")) {
               if (s == null) {
                  s = state(player);
               }

               if (player.isInWater()) {
                  s.wasInIgnition = false;
                  s.fireTempered = false;
               } else {
                  boolean inIgnition = isInIgnition(player);
                  if (s.wasInIgnition && !inIgnition && fireTicks > 0) {
                     boolean onIcd = CloverSkills.onCooldown(player, "magna_cold_cuff");
                     MagnaSkillRules.FireCut cut = MagnaSkillRules.onLeaveIgnition(true, false, fireTicks, onIcd, build);
                     if (cut.cut()) {
                        applyFireCut(player, cut, "magna_cold_cuff");
                        s.fireTempered = true;
                     }
                  } else if (inIgnition) {
                     s.fireTempered = false;
                  } else if (s.fireTempered && fireTicks <= 0) {
                     s.fireTempered = false;
                     fireOut(player, "cold_cuff_out", 0);
                  }

                  s.wasInIgnition = inIgnition;
               }
            }
         }
      }
   }

   private static void onAttack(AttackEntityEvent event) {
      if (!event.getEntity().level().isClientSide() && dashBusy(event.getEntity())) {
         event.setCanceled(true);
      }
   }

   private static void onUseItem(RightClickItem event) {
      if (!event.getLevel().isClientSide() && dashBusy(event.getEntity())) {
         event.setCanceled(true);
      }
   }

   private static boolean isInIgnition(LivingEntity entity) {
      if (entity.isInLava()) {
         return true;
      } else {
         Level level = entity.level();
         AABB box = entity.getBoundingBox().deflate(0.001);
         int minX = (int)Math.floor(box.minX);
         int maxX = (int)Math.floor(box.maxX);
         int minY = (int)Math.floor(box.minY);
         int maxY = (int)Math.floor(box.maxY);
         int minZ = (int)Math.floor(box.minZ);
         int maxZ = (int)Math.floor(box.maxZ);
         MutableBlockPos pos = new MutableBlockPos();

         for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
               for (int z = minZ; z <= maxZ; z++) {
                  pos.set(x, y, z);
                  BlockState bs = level.getBlockState(pos);
                  if (bs.is(BlockTags.FIRE) || bs.is(Blocks.LAVA) || bs.getFluidState().is(FluidTags.LAVA) || CampfireBlock.isLitCampfire(bs)) {
                     return true;
                  }
               }
            }
         }

         if (entity.onGround()) {
            BlockPos under = BlockPos.containing(entity.getX(), entity.getY() - 0.05, entity.getZ());
            if (level.getBlockState(under).is(Blocks.MAGMA_BLOCK)) {
               return true;
            }
         }

         return false;
      }
   }

   private static void applyFireCut(ServerPlayer player, MagnaSkillRules.FireCut cut, String icdFamily) {
      CloverMagnaCombat.Effects var10000 = state(player);
      var10000.qaFireCutRemoved = var10000.qaFireCutRemoved + cut.removedTicks();
      player.setRemainingFireTicks(cut.remainingTicks());
      CloverSkills.startCooldown(player, icdFamily, cut.icdTicks());
      if (cut.cutCueKind() != null) {
         CloverSkills.cue(
            player,
            cut.cutCueKind(),
            player,
            new SkillCue(
               45,
               player.position(),
               player.yBodyRot,
               false,
               Map.of("fixed", "1", "fixedYaw", "1", "removed", String.valueOf(cut.removedTicks()), "left", String.valueOf(cut.remainingTicks()))
            )
         );
      }

      if (cut.extinguished() && cut.outCueKind() != null) {
         fireOut(player, cut.outCueKind(), cut.removedTicks());
      } else {
         ServerLevel level = player.level();
         playSound(level, player, player.position().add(0.0, 0.9, 0.0), "magna/ex_sizzle_a", "ex_sizzle_a", 0.71F);
      }
   }

   private static void fireOut(ServerPlayer player, String outCueKind, int removedTicks) {
      ServerLevel level = player.level();
      CloverSkills.cue(
         player, outCueKind, player, new SkillCue(30, player.position(), 0.0F, false, Map.of("removed", String.valueOf(removedTicks), "left", "0"))
      );
      playSound(level, player, player.position().add(0.0, 0.9, 0.0), "magna/ex_sizzle_b", "ex_sizzle_b", 0.71F);
      playSound(level, player, player.position().add(0.0, 0.9, 0.0), "magna/ex_out", "ex_out", 0.71F);
   }

   private static void playSound(ServerLevel level, LivingEntity actor, Vec3 at, String key, String stem, float gain) {
      SoundEvent sound = CloverSounds.move(key);
      if (sound == null) {
         sound = CloverSounds.move(stem);
      }

      if (sound != null) {
         CloverPlayerSounds.play(level, actor, at, sound, actor instanceof Player ? SoundSource.PLAYERS : SoundSource.NEUTRAL, gain, 1.0F);
      }
   }

   private static void scheduleSound(ServerLevel level, LivingEntity actor, Vec3 offset, String key, String stem, float gain, long playAt) {
      DELAYED_SOUNDS.add(new CloverMagnaCombat.DelayedSound(level, actor.getUUID(), offset, key, stem, gain, playAt));
   }

   private static void sampleFireballRelease(LivingEntity e, CloverMagnaCombat.Effects s, long now) {
      s.releaseSampled = true;
      if (e instanceof ServerPlayer player && CloverSkills.enabled()) {
         MagnaSkillRules.Build build = MagnaSkillRules.of(s.castBuild);
         double stoked = MagnaSkillRules.stokedBonus(now, s.stokedUntil, build);
         if (stoked > 0.0) {
            s.castStoked = stoked;
            s.stokedUntil = -1000000000L;
            CloverSkills.endCue(player, "stoked_embers_primed", player);
            int remaining = Math.max(16, s.casting.beat("end") - (int)(now - s.start) + 16);
            CloverSkills.cue(
               player, "magna_stoked_cast", player, new SkillCue(remaining, player.position(), 0.0F, false, Map.of("cast", String.valueOf(s.start)))
            );
         }

         long releaseTick = s.start + s.casting.beat("release");
         long until = MagnaSkillRules.blazingFootworkUntil(releaseTick, build);
         if (until > now + 1L) {
            s.laceFrom = releaseTick;
            s.laceUntil = Math.max(s.laceUntil, until);
            CloverSkills.cue(
               player,
               "magna_stride_boost",
               player,
               new SkillCue((int)Math.max(1L, until - releaseTick - 1L), player.position(), 0.0F, false, Map.of("heel", "heel_loose_laces"))
            );
         }
      }
   }

   static void patch(CloverMagnaFlight f, Vec3 pos, double radius) {
      if (f.level.isLoaded(BlockPos.containing(pos))) {
         BlockHitResult floor = SpellClip.ground(f.level, pos.add(0.0, 0.1, 0.0), pos.subtract(0.0, 24.0, 0.0));
         if (floor.getType() == Type.BLOCK && f.level.getFluidState(floor.getBlockPos()).isEmpty()) {
            Vec3 at = floor.getLocation();
            int ticks = CloverMagnaKit.scorch().ticks();
            long start = now(f.caster);
            ClashTraits t = ClashTraits.get();
            double weight = ClashRules.weight(t, t.pieces().containsKey(f.page.move()) ? f.page.move() : "magna_scorch");
            PATCHES.add(
               new CloverMagnaCombat.Patch(
                  f.caster,
                  f.level,
                  at,
                  radius,
                  start + ticks,
                  new ClashContacts.Key(f.caster.getId(), "magna_scorch", start, patchIndex++),
                  new ClashRules.Cast("magna_scorch", ClashIndex.caster(f.caster, f.power), false, weight)
               )
            );
            CloverMagnaScorchPayload.send(f.caster, at, radius, start, ticks);
         }
      }
   }

   static List<CloverMagnaCombat.Patch> patches(LivingEntity caster) {
      if (PATCHES.isEmpty()) {
         return List.of();
      } else {
         List<CloverMagnaCombat.Patch> out = new ArrayList<>();

         for (CloverMagnaCombat.Patch p : PATCHES) {
            if (p.level() == caster.level() && p.until() > now(caster) && ClashIndex.hostile(caster, p.source())) {
               out.add(p);
            }
         }

         return out;
      }
   }

   static void putOut(CloverMagnaCombat.Patch p) {
      PATCHES.remove(p);
   }

   static void douse(LivingEntity owner, ClashContacts.Key piece, Vec3 at, double radius, double ring) {
      for (CloverMagnaCombat.Patch p : patches(owner)) {
         double d = flat(at, p.pos());
         if (!(Math.abs(p.pos().y - at.y) > 1.5) && !((ring > 0.0 ? Math.abs(d - ring) : d) > radius + p.radius())) {
            boolean out = true;
            if (piece != null) {
               ClashRules.WaveMeet meet = ClashRules.waveMeetsZone(
                  ClashTraits.get(), new ClashRules.Cast(piece.move(), ClashIndex.caster(owner, power(owner))), p.clash()
               );
               if (meet.r().kind() == ClashRules.Kind.NONE) {
                  continue;
               }

               out = meet.zoneOut();
            }

            if (out) {
               putOut(p);
            }

            ClashIndex.contact(
               p.level(),
               out ? SpellContactPayload.Kind.DOUSE : SpellContactPayload.Kind.ZONE_HOLD,
               piece != null ? piece : new ClashContacts.Key(owner.getId(), "", 0L, 0),
               p.key(),
               p.pos(),
               p.radius()
            );
         }
      }
   }

   static boolean skim(LivingEntity owner, ClashContacts.Key piece, Set<ClashContacts.Key> met, Vec3 from, Vec3 to, double r, Vec3 landing, double burst) {
      ClashTraits t = ClashTraits.get();

      for (CloverMagnaCombat.Patch p : patches(owner)) {
         if (!met.contains(p.key())
            && !(flat(p.pos(), landing) <= burst + p.radius())
            && ClashRules.skimAt(t, xyz(from), xyz(to), r, xyz(p.pos()), p.radius()) != null) {
            met.add(p.key());
            ClashRules.SkimMeet meet = ClashRules.skimZone(t, new ClashRules.Cast(piece.move(), ClashIndex.caster(owner, power(owner))), p.clash());
            if (meet.r().kind() != ClashRules.Kind.NONE) {
               if (meet.zoneOut()) {
                  putOut(p);
               }

               ClashIndex.contact(p.level(), SpellContactPayload.Kind.SKIM, piece, p.key(), p.pos(), meet.pieceEnds() ? (meet.zoneOut() ? 0.0 : -1.0) : 1.0);
               if (meet.pieceEnds()) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   private static double[] xyz(Vec3 v) {
      return new double[]{v.x, v.y, v.z};
   }

   public static void track(ServerPlayer player, LivingEntity owner, long currentCast) {
      for (CloverMagnaFlight f : FLIGHTS) {
         if (f.caster == owner && f.start == currentCast) {
            f.trackContact(player);
         }
      }

      int ticks = CloverMagnaKit.scorch().ticks();

      for (CloverMagnaCombat.Patch patch : PATCHES) {
         if (patch.source() == owner && patch.until() > now(owner) && player.level() == patch.level()) {
            CloverMagnaScorchPayload.sendTo(player, owner, patch.pos(), patch.radius(), patch.until() - ticks, ticks);
         }
      }
   }

   static int ordinarySlowRemaining(LivingEntity e) {
      CloverMagnaCombat.Effects s = AFFECTED.get(e);
      return s == null ? 0 : (int)Math.max(0L, s.slowUntil - now(e));
   }

   static void trimOrdinarySlow(LivingEntity e, int trimTicks) {
      if (trimTicks > 0) {
         CloverMagnaCombat.Effects s = AFFECTED.get(e);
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

   static void push(LivingEntity e, Vec3 dir, double distance, int ticks) {
      CloverMagnaCombat.Effects s = state(e);
      double scale = CloverNoelleCombat.knockScale(e);
      Vec3 displacement = dir.multiply(1.0, 0.0, 1.0).normalize().scale(distance * scale);
      s.push = displacement.scale(1.0 / ticks);
      s.pushedUntil = now(e) + ticks;
   }

   static void tick() {
      ensureRegistered();
      MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
      if (server == null || server.tickRateManager().runsNormally()) {
         if (!DELAYED_SOUNDS.isEmpty()) {
            Iterator<CloverMagnaCombat.DelayedSound> it = DELAYED_SOUNDS.iterator();

            while (it.hasNext()) {
               CloverMagnaCombat.DelayedSound ds = it.next();
               if (ds.level().getGameTime() >= ds.playAt()) {
                  it.remove();
                  if (ds.level().getEntity(ds.actorId()) instanceof LivingEntity living && living.isAlive()) {
                     playSound(ds.level(), living, living.position().add(ds.offset()), ds.key(), ds.stem(), ds.gain());
                  }
               }
            }
         }

         if (!FLIGHTS.isEmpty() || !PATCHES.isEmpty() || !TRAILS.isEmpty() || !AFFECTED.isEmpty()) {
            for (CloverMagnaFlight f : List.copyOf(FLIGHTS)) {
               if (f.tick()) {
                  FLIGHTS.remove(f);
               }
            }

            Map<LivingEntity, LivingEntity> standing = new LinkedHashMap<>();

            for (CloverMagnaCombat.Patch p : List.copyOf(PATCHES)) {
               if (p.level().getGameTime() < p.until() && p.source().level() == p.level()) {
                  CloverStats.recordSpell(p.source());
                  double r = p.radius();

                  for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, new AABB(p.pos(), p.pos()).inflate(r, 1.0, r))) {
                     if (enemy(p.source(), e) && Math.abs(e.getY() - p.pos().y) <= 1.0 && flat(e.position(), p.pos()) <= r && visible(p.source(), p.pos(), e)) {
                        standing.putIfAbsent(e, p.source());
                     }
                  }
               } else {
                  PATCHES.remove(p);
               }
            }

            standing.keySet().forEach(CloverMagnaCombat::state);

            for (Entry<LivingEntity, CloverMagnaCombat.Effects> entry : List.copyOf(AFFECTED.entrySet())) {
               LivingEntity ex = entry.getKey();
               CloverMagnaCombat.Effects s = entry.getValue();
               if (ex.isAlive() && !ex.isRemoved()) {
                  long now = now(ex);
                  if (s.dash != null && ex instanceof ServerPlayer player) {
                     stepDash(player, s, now);
                     if (!ex.isAlive() || ex.isRemoved()) {
                        forget(ex);
                        continue;
                     }
                  }

                  if (s.airDash && (s.dash == null || s.dash.done) && grounded((ServerLevel)ex.level(), ex)) {
                     s.airDash = false;
                  }

                  if (s.push != null) {
                     if (now < s.pushedUntil && !HitStun.armoured(ex)) {
                        ex.setDeltaMovement(s.push.x, ex.getDeltaMovement().y, s.push.z);
                        ex.hurtMarked = true;
                     } else {
                        s.push = null;
                     }
                  }

                  LivingEntity ground = standing.get(ex);
                  s.scorched = ground != null;
                  if (ground != null && now >= s.pushedUntil) {
                     if (++s.scorchTicks >= CloverMagnaKit.scorch().every()) {
                        burn(ground, ex, 1);
                        s.scorchTicks = 0;
                     }
                  } else {
                     s.scorchTicks = 0;
                  }

                  if (s.cage != null && !Binds.isBound(ex)) {
                     s.cage = null;
                     s.cageBurnUntil = 0L;
                  }

                  if (now < s.cageBurnUntil && now >= s.cageNext) {
                     burn(s.cageOwner, ex, 1);
                     s.cageNext = now + CloverMagnaKit.page("magna_prison_kill_buckshot").stackEvery();
                  }

                  if (s.stacks > 0) {
                     tickBurn(ex, s);
                  }

                  if (ex.isAlive()) {
                     update(ex, s);
                  }

                  if (s.stacks == 0
                     && s.casting == null
                     && s.cage == null
                     && s.ropeStart < 0L
                     && s.drReset <= now
                     && s.cageBurnUntil <= now
                     && ground == null
                     && now >= s.pushedUntil
                     && now >= s.freeUntil
                     && s.dash == null
                     && !s.airDash
                     && now >= s.stokedUntil
                     && s.trailHits.isEmpty()
                     && now >= s.laceUntil
                     && now > s.windUntil
                     && now > s.mittUntil
                     && !s.wasInIgnition
                     && ex.getRemainingFireTicks() <= 0) {
                     AFFECTED.remove(ex, s);
                  }
               } else {
                  forget(ex);
               }
            }

            tickTrails();
         }
      }
   }

   private static void tickBurn(LivingEntity e, CloverMagnaCombat.Effects s) {
      if (!e.isInWater() && !immune(e) && enemy(s.burner, e)) {
         ServerLevel level = (ServerLevel)e.level();
         CloverMagnaKit.Burn rules = CloverMagnaKit.burn();
         if (level.isRainingAt(e.blockPosition())) {
            s.expires--;
         }

         long now = now(e);
         if (now >= s.burnNext) {
            s.burnNext = s.burnNext + rules.every();
            DamageSource damage = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(BURN), s.burner, s.burner);
            int hurtTime = e.hurtTime;
            int hurtDuration = e.hurtDuration;
            e.hurtServer(level, damage, RoadTrinkets.focusHit(s.burner, "fire", (float)(s.stacks * rules.perSecond() * rules.every() / 20.0 * power(s.burner))));
            e.hurtTime = hurtTime;
            e.hurtDuration = hurtDuration;
         }

         if (now >= s.expires) {
            s.stacks = 0;
         }
      } else {
         s.stacks = 0;
      }
   }

   static double flat(Vec3 a, Vec3 b) {
      return Math.hypot(a.x - b.x, a.z - b.z);
   }

   static boolean visible(LivingEntity caster, Vec3 point, LivingEntity e) {
      Vec3 eye = point.add(0.0, 0.4, 0.0);
      return SpellClip.clear(e.level(), eye, e.getBoundingBox().getCenter(), caster) || SpellClip.clear(e.level(), eye, e.getEyePosition(), caster);
   }

   private static void update(LivingEntity e, CloverMagnaCombat.Effects s) {
      long now = now(e);
      double castSpeed = 1.0;
      if (s.casting != null) {
         int age = (int)(now - s.start);
         if ("magna_exploding_fireball".equals(s.casting.move()) && !s.releaseSampled && age >= s.casting.beat("release")) {
            sampleFireballRelease(e, s, now);
         }

         castSpeed = s.casting.speed(age);
         if (s.castWalkOverride > 0.0 && castSpeed > 0.0 && castSpeed < 1.0) {
            castSpeed = s.castWalkOverride;
         }

         List<Integer> armour = s.casting.armour();
         if (armour != null && age >= armour.getFirst() && age < armour.getLast() && !HitStun.armoured(e)) {
            HitStun.hyperArmour(e, s.start + armour.getLast().intValue());
         }

         if (age >= s.casting.beat("end")) {
            s.casting = null;
            s.castWalkOverride = -1.0;
            s.castWalkHeel = null;
         }
      }

      boolean dashFeetLocked = s.dash != null && now < s.dash.feetFree;
      boolean dashCarrying = s.dash != null && !s.dash.done && now >= s.dash.start + s.dash.spec.startTick() && now <= s.dash.start + s.dash.spec.stopTick();
      if (dashFeetLocked) {
         castSpeed = 0.0;
      }

      boolean slowed = now < s.slowUntil;
      boolean caged = s.cage != null && Binds.isBound(e);
      if (e instanceof ServerPlayer player && !CloverPlayerGrimoire.is(player, "magna")) {
         if (s.windUntil != -1000000000L) {
            s.windUntil = -1000000000L;
            CloverSkills.endCue(player, "wind_charge", player);
         }

         s.mittUntil = -1000000000L;
         if (s.laceUntil != -1000000000L) {
            s.laceFrom = -1000000000L;
            s.laceUntil = -1000000000L;
            CloverSkills.endCue(player, "magna_stride_boost", player);
         }
      }

      double laceMul = 1.0;
      boolean laceMovedThisTick = false;
      if (now < s.laceUntil && e instanceof ServerPlayer player && CloverSkills.enabled()) {
         MagnaSkillRules.Build liveBuild = MagnaSkillRules.of(CloverSkills.of(player));
         laceMul = MagnaSkillRules.blazingFootworkMultiplier(now + 1L, s.laceUntil, player.onGround(), player.isSprinting(), liveBuild);
         if (laceMul > s.qaPeakLace) {
            s.qaPeakLace = laceMul;
         }

         laceMovedThisTick = now > s.laceFrom
            && MagnaSkillRules.blazingFootworkMultiplier(now, s.laceUntil, player.onGround(), player.isSprinting(), liveBuild) > 1.0;
      }

      if (e instanceof ServerPlayer player && CloverSkills.enabled()) {
         String activeHeel = null;
         if (s.castWalkHeel != null && s.casting != null && castSpeed > 0.0 && castSpeed < 1.0) {
            activeHeel = s.castWalkHeel;
         } else if (laceMovedThisTick && castSpeed > 0.0) {
            activeHeel = "heel_loose_laces";
         }

         sampleBoostedHeel(player, s, activeHeel, now);
      }

      double speed = castSpeed * (slowed ? 1.0 - CloverMagnaKit.slow().amount() : 1.0);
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

      if (laceMul != s.skillSpeed) {
         AttributeInstance attr = e.getAttribute(Attributes.MOVEMENT_SPEED);
         if (attr != null) {
            if (laceMul == 1.0) {
               attr.removeModifier(SKILL_SPEED);
            } else {
               attr.addOrUpdateTransientModifier(new AttributeModifier(SKILL_SPEED, laceMul - 1.0, Operation.ADD_MULTIPLIED_TOTAL));
            }
         }

         s.skillSpeed = laceMul;
      }

      if (speed < 1.0 || caged) {
         e.setSprinting(false);
      }

      if (castSpeed < 1.0 || caged) {
         e.setJumping(false);
      }

      if (castSpeed == 0.0 && !dashCarrying) {
         if (s.plant == null) {
            s.plant = e.position();
         }

         hold(e, s.plant, 0.0);
      } else {
         s.plant = null;
      }

      if (caged) {
         hold(e, s.cage, s.radius);
      }

      if (s.ropeStart >= 0L && now >= s.ropeStart + CloverMagnaKit.page("magna_flame_rope_binding").beat("end")) {
         s.ropeStart = s.ropeEnd = -1L;
         s.ropeTarget = -1;
      }

      StunRules.Clock clock = CombatState.of(e).clock;
      if (caged) {
         s.freeUntil = clock.bindFreeUntil;
      }

      CloverMagnaStatus last = CloverMagnaStatus.of(e);
      long burnUntil = s.stacks == 0 ? 0L : (last.burnStacks() == s.stacks && Math.abs(last.burnUntil() - s.expires) <= 10L ? last.burnUntil() : s.expires);
      CloverMagnaKit.Slow slowRule = CloverMagnaKit.slow();
      boolean slowImmune = !slowed && s.slows >= slowRule.repeat().size() - 1 && now < s.drReset;
      long free = !caged && now < s.freeUntil && s.freeUntil == clock.bindFreeUntil ? s.freeUntil : 0L;
      CloverMagnaStatus view = new CloverMagnaStatus(
         s.stacks,
         caged ? clock.bindUntil : 0L,
         slowed,
         (float)castSpeed,
         s.ropeStart,
         s.ropeTarget,
         s.ropeEnd,
         burnUntil,
         slowed ? s.slowUntil : 0L,
         slowed ? s.slowStacks : 0,
         slowed ? s.slowTicks : 0,
         slowImmune ? s.drReset : 0L,
         free,
         s.scorched
      );
      if (!view.equals(last)) {
         e.setData(CloverAttachments.MAGNA_STATUS, view);
      }
   }

   private static void sampleBoostedHeel(ServerPlayer player, CloverMagnaCombat.Effects s, @Nullable String heelKind, long now) {
      if (heelKind != null && player.onGround() && now >= s.pushedUntil && player.isAlive()) {
         Vec3 cur = player.position();
         if (s.lastHeelPos == null) {
            s.lastHeelPos = cur;
         } else {
            double dx = cur.x - s.lastHeelPos.x;
            double dz = cur.z - s.lastHeelPos.z;
            double step = Math.hypot(dx, dz);
            s.lastHeelPos = cur;
            if (!(step < 0.015)) {
               s.heelDist += step;
               boolean firstStep = now - s.lastHeelTick >= 8L && s.heelDist >= 0.14;
               boolean nextStep = now - s.lastHeelTick >= 3L && s.heelDist >= 0.62;
               if (firstStep || nextStep) {
                  double ux = dx / step;
                  double uz = dz / step;
                  double rx = -uz;
                  double fx = cur.x + rx * (s.heelSide * 0.14);
                  double fz = cur.z + ux * (s.heelSide * 0.14);
                  BlockHitResult floor = SpellClip.ground(player.level(), new Vec3(fx, cur.y + 0.3, fz), new Vec3(fx, cur.y - 0.5, fz));
                  double fy = floor.getType() == Type.BLOCK ? floor.getLocation().y : cur.y;
                  CloverSkills.cue(
                     player,
                     heelKind,
                     player,
                     new SkillCue(14, new Vec3(fx, fy + 0.016, fz), 0.0F, false, Map.of("fixed", "1", "dirX", String.valueOf(ux), "dirZ", String.valueOf(uz)))
                  );
                  s.heelSide = -s.heelSide;
                  s.heelDist = 0.0;
                  s.lastHeelTick = now;
               }
            }
         }
      } else {
         s.lastHeelPos = null;
         s.heelDist = 0.0;
      }
   }

   static void hold(LivingEntity e, Vec3 centre, double radius) {
      hold(e, centre, radius, false);
   }

   static void hold(LivingEntity e, Vec3 centre, double radius, boolean preserveVertical) {
      Vec3 pos = e.position();
      double d = flat(pos, centre);
      if (radius == 0.0 || d > radius) {
         e.setDeltaMovement(0.0, preserveVertical ? e.getDeltaMovement().y : Math.min(0.0, e.getDeltaMovement().y), 0.0);
         if (e instanceof Mob mob && radius == 0.0) {
            mob.getNavigation().stop();
         }
      }

      if (!(d <= radius + 0.04)) {
         Vec3 edge = new Vec3(centre.x + (pos.x - centre.x) * radius / d, pos.y, centre.z + (pos.z - centre.z) * radius / d);
         if (e instanceof ServerPlayer p) {
            p.connection
               .teleport(
                  new PositionMoveRotation(edge, preserveVertical ? e.getDeltaMovement() : Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT)
               );
         } else {
            e.setPos(edge);
         }
      }
   }

   static void forget(LivingEntity e) {
      DELAYED_SOUNDS.removeIf(ds -> ds.actorId().equals(e.getUUID()));
      CloverMagnaCombat.Effects s = AFFECTED.remove(e);
      if (s != null) {
         if (e instanceof ServerPlayer player) {
            if (s.dash != null) {
               CloverSkills.endCast(player, s.dash.castId);
               if (!s.dash.blasted) {
                  Tells.drop(player);
               }
            }

            CloverSkills.endCue(player, "magna_dash_run", player);
            CloverSkills.endCue(player, "magna_dash_end", player);
            CloverSkills.endCue(player, "magna_dash_aim", player);
            CloverSkills.endCue(player, "stoked_embers_primed", player);
            CloverSkills.endCue(player, "wind_charge", player);
            CloverSkills.endCue(player, "magna_stride_boost", player);
            CloverSkills.endCue(player, "magna_stoked_cast", player);
         }

         AttributeInstance attr = e.getAttribute(Attributes.MOVEMENT_SPEED);
         if (attr != null) {
            if (s.speed != 1.0) {
               attr.removeModifier(SPEED);
            }

            if (s.skillSpeed != 1.0) {
               attr.removeModifier(SKILL_SPEED);
            }
         }

         if (!CloverMagnaStatus.of(e).equals(CloverMagnaStatus.NONE)) {
            e.setData(CloverAttachments.MAGNA_STATUS, CloverMagnaStatus.NONE);
         }
      }
   }

   static void clear() {
      FLIGHTS.clear();
      PATCHES.clear();
      TRAILS.clear();
      AFFECTED.clear();
      DELAYED_SOUNDS.clear();
   }

   record CastContext(SkillBuild build, boolean windCharged, double stokedHp) {
      static final CloverMagnaCombat.CastContext EMPTY = new CloverMagnaCombat.CastContext(SkillBuild.EMPTY, false, 0.0);
   }

   private static final class Dash {
      final long start;
      final int castId;
      MagnaSkillRules.DashSpec spec;
      final MagnaSkillRules.Build build;
      double dirX;
      double dirZ;
      float launchYaw;
      final int fullCooldown;
      final int dropCooldown;
      @Nullable
      final LivingEntity nearEnemy;
      final boolean grounded;
      final double floor0;
      final List<Vec3> path = new ArrayList<>();
      final double fall0;
      Vec3 at;
      double steeredDeg;
      double trackedDeg;
      double turnedDeg;
      double moved;
      @Nullable
      CloverMagnaCombat.Plan rest;
      int restFrom;
      boolean done;
      boolean full;
      boolean pushed;
      boolean capped;
      boolean blasted;
      @Nullable
      Vec3 ring;
      @Nullable
      TellShape ringShape;
      int crashTarget = -1;
      int ahead = -1;
      long feetFree;
      long actionFree;

      Dash(
         long start,
         int castId,
         MagnaSkillRules.DashSpec spec,
         MagnaSkillRules.Build build,
         double dirX,
         double dirZ,
         int fullCooldown,
         int dropCooldown,
         @Nullable LivingEntity nearEnemy,
         boolean grounded,
         double floor0,
         Vec3 from,
         double fall0
      ) {
         this.start = start;
         this.castId = castId;
         this.spec = spec;
         this.build = build;
         this.fullCooldown = fullCooldown;
         this.dropCooldown = dropCooldown;
         this.nearEnemy = nearEnemy;
         this.grounded = grounded;
         this.floor0 = floor0;
         this.path.add(from);
         this.at = from;
         this.fall0 = fall0;
         this.feetFree = start + spec.walkTick();
         this.actionFree = start + spec.actionTick();
         this.aim(dirX, dirZ);
      }

      void aim(double x, double z) {
         this.dirX = x;
         this.dirZ = z;
         this.launchYaw = CloverAimMath.rotation(new Vec3(x, 0.0, z))[0];
      }
   }

   public record DashProbe(Vec3 endPos, double fraction, String reason) {
   }

   private record DelayedSound(ServerLevel level, UUID actorId, Vec3 offset, String key, String stem, float gain, long playAt) {
   }

   private static final class Effects {
      CloverMagnaKit.Page casting;
      long start;
      Vec3 plant;
      Vec3 push;
      int stacks;
      int scorchTicks;
      int slows;
      int slowTicks;
      int slowStacks;
      long expires;
      long burnNext;
      long slowUntil;
      long drReset;
      long cageNext;
      long cageBurnUntil;
      long pushedUntil;
      long freeUntil;
      boolean scorched;
      LivingEntity burner;
      LivingEntity cageOwner;
      Vec3 cage;
      double radius;
      CloverMagnaFlight slowOwner;
      long ropeStart = -1L;
      long ropeEnd = -1L;
      int ropeTarget = -1;
      double speed = 1.0;
      double skillSpeed = 1.0;
      SkillBuild castBuild = SkillBuild.EMPTY;
      double castWalkOverride = -1.0;
      @Nullable
      String castWalkHeel;
      boolean castWindCharged;
      boolean releaseSampled;
      boolean fireTempered;
      long windUntil = -1000000000L;
      long mittUntil = -1000000000L;
      float mittPreAmount;
      long mittPreGuardBlows;
      long laceFrom = -1000000000L;
      long laceUntil = -1000000000L;
      boolean wasInIgnition;
      @Nullable
      CloverMagnaCombat.Dash dash;
      boolean airDash;
      long stokedUntil = -1000000000L;
      double castStoked;
      final Map<CloverMagnaCombat.TrailKey, int[]> trailHits = new HashMap<>();
      @Nullable
      Vec3 lastHeelPos;
      double heelDist;
      long lastHeelTick = -1000000000L;
      int heelSide = 1;
      double qaBuckshotWalk;
      double qaPeakLace = 1.0;
      int qaDashFeetFreeAge = -1;
      double qaDashMoved;
      double qaDashTurnedDeg;
      int qaFireCutRemoved;
      double qaWindMitigated;
      String qaDashEndReason = "";
      @Nullable
      Vec3 qaDashStart;
      @Nullable
      Vec3 qaBlastPos;
      double qaDashDirX;
      double qaDashDirZ;
      int qaBlastAge = -1;
      int qaCrashAge = -1;
   }

   private record Landing(Vec3 pos, double len, boolean cut) {
   }

   record Patch(LivingEntity source, ServerLevel level, Vec3 pos, double radius, long until, ClashContacts.Key key, ClashRules.Cast clash) {
   }

   private record Plan(List<Vec3> pts, String reason, @Nullable LivingEntity body) {
   }

   public record QaMetrics(
      double buckshotWalk,
      double peakLace,
      int dashFeetFreeAge,
      double dashMoved,
      double dashTurnedDeg,
      int fireCutRemoved,
      double windMitigated,
      String dashEndReason,
      @Nullable Vec3 dashStart,
      double dashDirX,
      double dashDirZ,
      @Nullable Vec3 blastPos,
      int blastAge,
      int crashAge,
      boolean airDashUsed
   ) {
      public static final CloverMagnaCombat.QaMetrics EMPTY = new CloverMagnaCombat.QaMetrics(
         0.0, 1.0, -1, 0.0, 0.0, 0, 0.0, "", null, 0.0, 0.0, null, -1, -1, false
      );
   }

   private record SweepResult(Vec3 pos, double fraction, String reason, @Nullable LivingEntity body) {
   }

   private record Trail(
      ServerPlayer owner, ServerLevel level, CloverMagnaCombat.TrailKey key, Vec3 a, Vec3 b, Vec3 mid, double half, long until, int every, int max
   ) {
   }

   private record TrailKey(int owner, long start) {
   }
}
