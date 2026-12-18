package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.aim.SpellClip;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.combat.clash.ClashIndex;
import com.blockclover.combat.clash.ClashRules;
import com.blockclover.combat.clash.ClashTraits;
import com.blockclover.encounter.FightGroups;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverHeathGeometry;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.HeathCrawlTerrain;
import com.blockclover.magic.HeathSkillRules;
import com.blockclover.network.CloverDodgePayload;
import com.blockclover.network.CloverHeathEventPayload;
import com.blockclover.network.SpellContactPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.scaling.PartyLevel;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCue;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class CloverHeathCombat {
   private static final Map<LivingEntity, CloverHeathCombat.State> STATES = new HashMap<>();
   private static final Set<CloverHeathCombat.Cast> WALLS = new HashSet<>();
   private static final Set<CloverHeathCombat.Cast> LINGERING = new HashSet<>();
   private static final List<CloverHeathCombat.ActiveDial> DIALS = new ArrayList<>();
   private static final List<CloverHeathCombat.PendingBurst> BURSTS = new ArrayList<>();
   private static long nextCoatId;
   private static final int BURST_RING_TICKS = 17;
   public static final Identifier SPEED = BlockClover.id("ice_magic_speed");
   private static final String TREE_FX_MOVE = "heath_tree_fx";
   private static long nextFrostTimerId = 1L;
   private static boolean skillsRegistered;
   private static final boolean QA_FANG_PRE_WAVE2 = "1".equals(System.getenv("CLOVER_QA_HEATH_PRE_WAVE2"));
   private static final List<String> QA_CUE_KINDS = List.of(
      "first_snow",
      "minute_glass",
      "blue_needle",
      "cold_ledger",
      "measured_breath",
      "second_hand",
      "clean_break",
      "cooled_nerves",
      "heel_prints",
      "held_stamp",
      "coat_shimmer",
      "coat_frost",
      "rime_burst",
      "rime_burst_warn",
      "dial_claim_end",
      "dial_ground",
      "dial_friendly",
      "dial_armed",
      "dial_claim",
      "dial_brace",
      "dial_expire",
      "dial_friendly_expire",
      "brace_expire",
      "dial_break_normal"
   );

   private static void registerSkillHooks() {
      if (!skillsRegistered) {
         skillsRegistered = true;
         CloverSkills.registerMoveCaster("heath_rime_dial", (player, build, castId) -> cast(player, "heath_rime_dial", build, true));
         CloverComboService.registerMeleeListener("heath", new CloverComboService.MeleeListener() {
            @Override
            public void onSwing(CloverComboService.MeleeEvent event) {
               CloverHeathCombat.State s = CloverHeathCombat.STATES.get(event.attacker());
               if (s != null) {
                  s.tree.heelPrints = null;
               }
            }
         });
         NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, CloverHeathCombat::onIncomingMelee);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOW, CloverHeathCombat::onKnockBack);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CloverHeathCombat::onPlayerMeleeAttack);
      }
   }

   private CloverHeathCombat() {
   }

   private static long now(LivingEntity e) {
      return e.level().getGameTime();
   }

   private static CloverHeathCombat.State state(LivingEntity e) {
      return STATES.computeIfAbsent(e, CloverHeathCombat.State::new);
   }

   public static boolean holds(LivingEntity e) {
      return CloverPlayerGrimoire.is(e, "heath");
   }

   private static boolean enemy(LivingEntity f, LivingEntity t) {
      return t.isAlive()
         && !t.isSpectator()
         && !(t instanceof Player p && p.isCreative())
         && !CloverLotusCombat.ally(f, t)
         && Combat.canHarm(f, t)
         && CloverLotusCombat.canTarget(f, t);
   }

   public static boolean busy(LivingEntity e) {
      CloverHeathCombat.State s = STATES.get(e);
      return s != null && now(e) < s.busy;
   }

   public static long busyUntil(LivingEntity e) {
      CloverHeathCombat.State s = STATES.get(e);
      return s == null ? Long.MIN_VALUE : s.busy;
   }

   public static long dodgeReadyAt(LivingEntity e) {
      CloverHeathCombat.State s = STATES.get(e);
      return s == null ? Long.MIN_VALUE : s.dodgeReady;
   }

   public static boolean dodgeHeld(ServerPlayer p) {
      CloverHeathCombat.State s = STATES.get(p);
      long t = now(p);
      return !holds(p) || !eligible(p) || !CloverPages.freeOfLocks(p) || !p.onGround() || s != null && (castSpeed(s, t) < 1.0 || failureDue(s, t));
   }

   static boolean disabled(LivingEntity e) {
      if (e.level().isClientSide()) {
         CloverHeathStatus status = CloverHeathStatus.of(e);
         return now(e) < status.frozenEnd() || now(e) < status.stunEnd() || status.speed() == 0.0F && status.castSpeed() > 0.0F;
      } else {
         CloverHeathCombat.State s = STATES.get(e);
         return s != null && (now(e) < s.frozenEnd || now(e) < s.stunEnd || s.lift != null || failureDue(s, now(e)));
      }
   }

   private static CloverHeathCombat.Cast stance(CloverHeathCombat.State s, long tick) {
      if (s != null) {
         for (CloverHeathCombat.Cast c : s.casts) {
            if (!c.cancelled && c.id.equals("heath_ice_funeral") && tick - c.start >= c.page.commit() && tick - c.start < c.page.beat("travel")) {
               return c;
            }
         }
      }

      return null;
   }

   static boolean inStance(LivingEntity e) {
      return stance(STATES.get(e), now(e)) != null;
   }

   private static boolean eligible(LivingEntity e) {
      return e.isAlive()
         && !e.isSpectator()
         && !e.isPassenger()
         && HitStun.canAct(e)
         && !CloverMagnaCombat.isCaged(e)
         && !CloverNoelleCombat.cannotCast(e)
         && !CloverSekkeCombat.busy(e)
         && !CloverMarsCombat.busy(e)
         && !CloverLotusCombat.busy(e);
   }

   private static HeathSkillRules.Lockouts lockouts(LivingEntity e) {
      return (HeathSkillRules.Lockouts)(e instanceof ServerPlayer p ? new HeathSkillRules.Lockouts() {
         @Override
         public boolean ready(String family, long now) {
            return !CloverSkills.onCooldown(p, family);
         }

         @Override
         public void start(String family, long now, int ticks) {
            CloverSkills.startCooldown(p, family, ticks);
         }
      } : new HeathSkillRules.MemoryLockouts());
   }

   @Nullable
   private static Vec3 resolveDialGround(ServerPlayer p, Vec3 raw, HeathSkillRules.DialSpec spec) {
      if (!valid(p, raw)) {
         return null;
      } else {
         double dx = raw.x - p.getX();
         double dz = raw.z - p.getZ();
         double flatDist = Math.hypot(dx, dz);
         double range = spec.targetRangeBlocks();
         boolean clamped = flatDist > range + 1.0E-8;
         double x = clamped ? p.getX() + dx * range / flatDist : raw.x;
         double z = clamped ? p.getZ() + dz * range / flatDist : raw.z;
         double ceilingY = clamped ? p.getY() + 2.5 : raw.y + 0.5;
         double floorY = surface(p.level(), x, z, ceilingY);
         if (!Double.isFinite(floorY)) {
            return null;
         } else if (!clamped && Math.abs(raw.y - floorY) > 2.5) {
            return null;
         } else {
            Vec3 dialPos = new Vec3(x, floorY, z);
            if (!p.level().isLoaded(BlockPos.containing(dialPos))) {
               return null;
            } else if (!SpellClip.clear(p.level(), p.getEyePosition(), dialPos.add(0.0, 0.08, 0.0), p)) {
               return null;
            } else {
               return !p.level().noCollision(new AABB(x - 0.3, floorY + 0.02, z - 0.3, x + 0.3, floorY + 1.8, z + 0.3)) ? null : dialPos;
            }
         }
      }
   }

   public static boolean cast(ServerPlayer p, String id) {
      return cast(p, id, null, false);
   }

   private static boolean cast(ServerPlayer p, String id, @Nullable SkillBuild passedBuild, boolean externalSnapshot) {
      if (CloverHeathKit.isPage(id)
         && holds(p)
         && eligible(p)
         && !CloverModeService.active(p.getUUID())
         && CloverMana.refusal(p, id) == CloverCastRules.Refusal.NONE
         && !(CloverHeathKit.cooldownLeft(p, id, 0.0F) > 0.0F)) {
         boolean isDial = "heath_rime_dial".equals(id);
         SkillBuild build = passedBuild != null ? passedBuild : CloverSkills.of(p);
         if (isDial) {
            if (!CloverSkills.enabled() || !build.active("rime_dial") || CloverSkills.onCooldown(p, "heath_rime_dial")) {
               return false;
            }
         } else if (!CloverPages.unlocked(p, id)) {
            return false;
         }

         CloverHeathCombat.State s = state(p);
         long t = now(p);
         if (t >= s.busy && t >= s.cooldowns.getOrDefault(id, 0L) && !failureDue(s, t)) {
            Vec3 raw = CloverCastService.aim(p, p.level(), id);
            if (isDial) {
               HeathSkillRules.DialSpec spec = HeathSkillRules.dialSpec(build);
               if (spec == null) {
                  return false;
               }

               raw = resolveDialGround(p, raw, spec);
               if (raw == null) {
                  return false;
               }
            } else if (!valid(p, raw)) {
               return false;
            }

            double cost = CloverMana.cost(p, id);
            double paid = cost > 0.0 ? CloverMana.drain(p, cost) : 0.0;
            CloverComboService.stop(p);
            int cd = CloverHeathKit.cooldown(p, id);
            p.getCooldowns().addCooldown(BlockClover.id(id), cd);
            if (CloverSkills.enabled()) {
               if (!externalSnapshot) {
                  CloverSkills.snapshotCast(p, CloverSkills.castId(t), id);
               }

               if (isDial) {
                  HeathSkillRules.DialSpec specx = HeathSkillRules.dialSpec(build);
                  int interruptCd = specx == null ? cd / 2 : Math.max(1, (int)Math.round(specx.interruptCooldownTicks() * CloverStats.derived(p).cooldown()));
                  CloverSkills.startCooldown(p, "heath_rime_dial", interruptCd);
               }
            }

            if (CloverHeathKit.page(id).damage() > 0.0) {
               s.tree.heelPrints = null;
            }

            start(s, id, raw, cd, build, paid);
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static boolean npcCast(LivingEntity e, String id, Supplier<Vec3> aim) {
      if (!(e instanceof Player) && e.level() instanceof ServerLevel && eligible(e) && CloverHeathKit.isPage(id) && !"heath_rime_dial".equals(id)) {
         CloverHeathCombat.State s = state(e);
         long t = now(e);
         if (t >= s.busy && t >= s.cooldowns.getOrDefault(id, 0L) && !failureDue(s, t)) {
            Vec3 raw = aim == null ? e.position().add(e.getLookAngle().scale(8.0)) : aim.get();
            if (!valid(e, raw)) {
               return false;
            } else {
               start(s, id, raw, CloverHeathKit.page(id).cooldown(), SkillBuild.EMPTY, 0.0);
               return true;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static boolean valid(LivingEntity e, Vec3 raw) {
      return raw != null && Double.isFinite(raw.x + raw.y + raw.z) && e.level().isLoaded(BlockPos.containing(raw));
   }

   private static boolean failureDue(CloverHeathCombat.State s, long t) {
      for (CloverHeathCombat.Cast c : s.casts) {
         if (!c.cancelled
            && c.id.equals("heath_ice_funeral")
            && !c.released
            && t - c.start >= c.page.beat("travel")
            && CloverHeathGeometry.DATA.counter().shards(c.charge) == 0) {
            return true;
         }
      }

      return false;
   }

   private static void start(CloverHeathCombat.State s, String id, Vec3 raw, int cd, SkillBuild build, double paidMana) {
      CloverHeathCombat.Cast c = new CloverHeathCombat.Cast(s, id, raw, build, paidMana);
      s.casts.add(c);
      s.sharedUntil = c.start + CloverHeathKit.DATA.sharedRecovery();
      s.busy = Math.max(s.sharedUntil, c.start + c.page.busyTo());
      s.cooldowns.put(id, c.start + cd);
      if (id.equals("heath_ice_wall")) {
         WALLS.add(c);
      }

      c.emit("cast", -1, null, c.aim, 0.0);
      sync(s);
   }

   private static void cancel(CloverHeathCombat.Cast c) {
      if (!c.cancelled) {
         c.cancelled = true;
         CloverHeathCombat.State s = c.state;
         LivingEntity e = s.owner;
         long dropTicks;
         if ("heath_rime_dial".equals(c.id)) {
            HeathSkillRules.DialSpec spec = HeathSkillRules.dialSpec(c.build);
            double cdMult = e instanceof Player p ? CloverStats.derived(p).cooldown() : 1.0;
            dropTicks = Math.max(1L, Math.round((spec != null ? spec.interruptCooldownTicks() : 120) * cdMult));
         } else {
            int cooldown = e instanceof Player p ? CloverHeathKit.cooldown(p, c.id) : c.page.cooldown();
            dropTicks = Math.round(cooldown * CloverHeathKit.DATA.mana().dropCooldown());
         }

         long until = c.start + dropTicks;
         s.cooldowns.put(c.id, until);
         if (e instanceof ServerPlayer p) {
            p.getCooldowns().addCooldown(BlockClover.id(c.id), (int)Math.max(1L, until - now(p)));
            CloverSkills.endCast(p, CloverSkills.castId(c.start));
         }

         c.emit("cancel", -1, null, e.position(), 0.0);
         s.busy = Math.max(s.sharedUntil, s.casts.stream().filter(cast -> !cast.cancelled).mapToLong(cast -> cast.start + cast.page.busyTo()).max().orElse(0L));
         WALLS.remove(c);
      }
   }

   static void interrupted(LivingEntity e) {
      CloverHeathCombat.State s = STATES.get(e);
      if (s == null) {
         if (!holds(e) && !CloverHeathKit.isPage(Combat.currentMove)) {
            return;
         }

         s = state(e);
      }

      endGuard(s);

      for (CloverHeathCombat.Cast c : s.casts) {
         if (!c.cancelled && now(e) - c.start < c.page.commit()) {
            cancel(c);
         }
      }

      sync(s);
   }

   public static boolean defend(ServerPlayer p, int action, int strafe, int forward) {
      return defend(p, action, strafe, forward, Float.NaN);
   }

   public static boolean defend(ServerPlayer p, int action, int strafe, int forward, float clientYaw) {
      if (action == 0) {
         CloverHeathCombat.State s = STATES.get(p);
         if (s != null && s.guarding) {
            endGuard(s);
            sync(s);
            return true;
         } else {
            return false;
         }
      } else if (holds(p) && eligible(p) && CloverPages.free(p) && Math.abs(strafe) <= 1 && Math.abs(forward) <= 1) {
         CloverHeathCombat.State s = state(p);
         long t = now(p);
         if (action == 1) {
            if (s.guarding) {
               return false;
            } else {
               s.guarding = true;
               HitStun.guard(p, t + 2L);
               sync(s);
               return true;
            }
         } else if (action == 2 && t >= s.dodgeReady && p.onGround() && !(castSpeed(s, t) < 1.0) && !failureDue(s, t)) {
            s.tree.heelPrints = null;
            double dist = CloverHeathKit.DATA.walk().dodgeDistance() * frostSpeed(s, t);
            Vec3 dir = new Vec3(strafe == 0 && forward == 0 ? 1.0 : strafe, 0.0, -forward).normalize().scale(dist);
            float yaw = CloverDefaultDodge.travelYaw(p, clientYaw);
            Vec3 delta = CloverHeathGeometry.world(Vec3.ZERO, yaw, dir);
            if (!p.level().isLoaded(BlockPos.containing(p.position().add(delta)))) {
               return false;
            } else {
               s.dodgeReady = t + CloverHeathKit.DATA.walk().dodgeCooldown();
               s.lastDodgeTick = t;
               CloverDodgePayload.send(p, t, strafe, forward, 1, delta, yaw);
               move(p, delta);
               Vec3 to = p.position();
               s.prevX = to.x;
               s.prevY = to.y;
               s.prevZ = to.z;
               s.hasPrev = true;
               return true;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static void endGuard(CloverHeathCombat.State s) {
      if (s.guarding) {
         s.guarding = false;
         HitStun.guard(s.owner, 0L);
      }
   }

   private static void move(LivingEntity e, Vec3 delta) {
      e.move(MoverType.SELF, delta);
      if (e instanceof ServerPlayer p) {
         p.connection.teleport(new PositionMoveRotation(p.position(), p.getDeltaMovement(), 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT));
      }
   }

   static void tracking(StartTracking event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         CloverHeathCombat.State s = STATES.get(event.getTarget());
         if (s != null) {
            for (CloverHeathCombat.Cast c : s.casts) {
               if (!c.cancelled) {
                  int lastAimOrLock = -1;
                  if ("heath_heavenly_ice_fang".equals(c.id)) {
                     for (int i = 0; i < c.history.size(); i++) {
                        String ev = c.history.get(i).event();
                        if ("aim".equals(ev) || "lock".equals(ev)) {
                           lastAimOrLock = i;
                        }
                     }
                  }

                  for (int ix = 0; ix < c.history.size(); ix++) {
                     CloverHeathEventPayload p = c.history.get(ix);
                     if (lastAimOrLock < 0 || !"aim".equals(p.event()) || ix >= lastAimOrLock) {
                        PacketDistributor.sendToPlayer(player, p, new CustomPacketPayload[0]);
                     }
                  }
               }
            }
         }
      }
   }

   private static void area(CloverHeathCombat.Cast c, int age) {
      CloverHeathKit.Page page = c.page;
      Vec3 center = c.aim;
      String f = c.id;
      double range;
      switch (f) {
         case "heath_ground_freeze":
            if (age < page.beat("travel") + CloverHeathGeometry.DATA.lead() || age > Math.ceil(page.beat("impact") + 8)) {
               return;
            }

            center = c.origin;
            range = CloverHeathGeometry.DATA.reach();
            wave(c, age);
            if (c.state.owner instanceof ServerPlayer caster) {
               HeathPractice.wave(caster, c.origin, c.yaw, page, age, c.cuts, c.practiceHits);
            }
            break;
         case "heath_cage_of_infinite_hail":
            if (age < page.beat("impact") || age > page.beat("impact") + 8) {
               return;
            }

            range = 8.0;
            break;
         case "heath_heavenly_ice_fang":
            if (!CloverHeathGeometry.fangLive(age, page.beat("impact"))) {
               return;
            }

            center = fangFoot(c);
            range = CloverHeathGeometry.ERUPTION_REACH;
            if (c.state.owner instanceof ServerPlayer caster) {
               HeathPractice.fang(caster, center, c.yaw, c.aim, c.practiceHits);
            }
            break;
         case "heath_ice_block":
            if (age != page.beat("impact")) {
               return;
            }

            range = CloverHeathGeometry.DATA.blockRadius();
            if (c.state.owner instanceof ServerPlayer caster) {
               HeathPractice.burst(caster, c.aim, range, 0.0, page.height(), c.practiceHits, 1);
            }
            break;
         default:
            return;
      }

      LivingEntity f = c.state.owner;
      AABB bounds = new AABB(center, center).inflate(range + 1.0, c.id.equals("heath_ground_freeze") ? range : 6.0, range + 1.0);
      List<LivingEntity> targets = f.level().getEntitiesOfClass(LivingEntity.class, bounds, tx -> enemy(f, tx));
      if (c.id.equals("heath_cage_of_infinite_hail")) {
         double[][] hail = CloverHeathGeometry.DATA.hail();

         for (int i = 0; i < hail.length; i++) {
            double[] slot = hail[i];
            if (age == Math.ceil(page.beat("impact") + slot[2]) && (c.gone == null || !c.gone[i])) {
               Vec3 at = CloverHeathGeometry.world(c.aim, c.yaw, new Vec3(slot[0], 0.0, slot[1]));
               ClashContacts.Key key = new ClashContacts.Key(f.getId(), "heath_cage_of_infinite_hail", c.start, i);
               SpellCancel.Contact cut = SpellCancel.field(f, key, at.add(0.0, 2.0, 0.0), at, 0.2, false, !c.cut);
               if (cut != null) {
                  gone(c)[i] = true;
                  c.cut = true;
               } else {
                  if (f instanceof ServerPlayer caster) {
                     HeathPractice.burst(caster, at, page.splash(), page.height(), page.height(), c.practiceHits, page.hitCap());
                  }

                  for (LivingEntity t : targets) {
                     if (t.isAlive()
                        && c.hits.getOrDefault(t, 0) < page.hitCap()
                        && Math.abs(t.getY() - at.y) <= page.height()
                        && at.subtract(t.position()).horizontalDistance() <= page.splash() + t.getBbWidth() / 2.0F) {
                        hit(c, t);
                     }
                  }
               }
            }
         }
      } else {
         for (LivingEntity target : targets) {
            if (!c.hits.containsKey(target)) {
               double radius = target.getBbWidth() / 2.0F;
               Vec3 feet = target.position();
               Vec3 p = CloverHeathGeometry.local(c.origin, c.yaw, feet);
               String tx = c.id;
               byte var17 = -1;
               switch (tx.hashCode()) {
                  case -733961640:
                     if (tx.equals("heath_heavenly_ice_fang")) {
                        var17 = 1;
                     }
                     break;
                  case 547430098:
                     if (tx.equals("heath_ice_block")) {
                        var17 = 2;
                     }
                     break;
                  case 1804302536:
                     if (tx.equals("heath_ground_freeze")) {
                        var17 = 0;
                     }
               }

               boolean var10000 = switch (var17) {
                  case 0 -> {
                     double floor = surface(target.level(), feet.x, feet.z, feet.y);
                     double ground = floor - c.origin.y;
                     if (!Double.isFinite(ground)) {
                        yield false;
                     } else {
                        Vec3 prev = CloverHeathGeometry.local(c.origin, c.yaw, new Vec3(target.xo, target.yo, target.zo));
                        double at = CloverHeathGeometry.freezeArrival(p, radius, ground, page);
                        double before = CloverHeathGeometry.freezeArrival(prev, radius, ground, page);
                        yield at <= age + 1.0E-8
                           && (Double.isFinite(before) ? before : at) > age - 1 - 1.0E-8
                           && groundPresent(target, feet)
                           && !ClashContacts.shadowed(c.cuts, CloverHeathGeometry.DATA.reach(), p.x, -p.z)
                           && HeathCrawlTerrain.reaches(HeathCrawlTerrain.of(target.level()), c.origin.x, c.origin.z, c.origin.y, feet.x, feet.z, floor, radius);
                     }
                  }
                  case 1 -> CloverHeathGeometry.eruption(center, c.yaw, target.getBoundingBox());
                  case 2 -> c.aim.subtract(feet).horizontalDistance() <= range + radius
                     && feet.y <= c.aim.y + page.height()
                     && feet.y + target.getBbHeight() >= c.aim.y;
                  default -> false;
               };

               boolean touched = var10000;
               if (touched) {
                  hit(c, target);
               }
            }
         }
      }
   }

   private static LivingEntity fangOn(LivingEntity f, Vec3 point) {
      CloverAimServer.Seen seen = CloverAimServer.seen(f, point, 0.15, e -> enemy(f, e));
      return seen == null ? null : seen.entity();
   }

   private static Vec3 fangCrosshair(ServerPlayer p) {
      return CloverCastService.aim(p, p.level(), "heath_heavenly_ice_fang");
   }

   private static void steerFang(CloverHeathCombat.Cast c, int age) {
      CloverHeathKit.AimLive live = c.page.aimLive();
      LivingEntity f = c.state.owner;
      if (live != null && !c.cancelled && !QA_FANG_PRE_WAVE2) {
         if (age == live.until()) {
            c.emit("lock", age, null, c.aim, c.ground);
         } else if (CloverHeathGeometry.fangSteers(age, live.until()) && f.isAlive()) {
            if (f instanceof ServerPlayer p) {
               Vec3 raw = fangCrosshair(p);
               if (valid(p, raw) && raw.distanceTo(p.getEyePosition()) <= 18.0) {
                  c.crosshair = raw;
               }
            }

            long t = now(f);
            LivingEntity seen = fangOn(f, c.crosshair);
            if (seen != null) {
               c.on = seen;
               c.onSeen = t;
            }

            if (c.on != null && (!CloverHeathGeometry.fangKeeps(t, c.onSeen) || !enemy(f, c.on))) {
               c.on = null;
            }

            CloverHeathGeometry.FangStep next = CloverHeathGeometry.steerFang(
               f.position(),
               f.getEyePosition(),
               c.on == null ? c.crosshair : c.on.position(),
               c.page.range(),
               live.rate(),
               c.aim,
               c.ground,
               c.on == null ? Double.NaN : c.on.getY(),
               (x, z, from) -> CloverCastService.ground(f.level(), new Vec3(x, from, z))
            );
            Vec3 origin = f.position();
            boolean take = WarningRules.takes(next.aim().distanceTo(c.aim), age, live.until());
            Vec3 aim = take ? next.aim() : c.aim;
            double ground = take ? next.ground() : c.ground;
            double dx = aim.x - origin.x;
            double dz = aim.z - origin.z;
            boolean moved = aim.distanceToSqr(c.aim) > 1.0E-10 || Math.abs(ground - c.ground) > 1.0E-6 || origin.distanceToSqr(c.origin) > 1.0E-10;
            c.aim = aim;
            c.ground = ground;
            c.origin = origin;
            if (dx * dx + dz * dz > 1.0E-8) {
               c.yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
            }

            if (moved || c.aimMoved) {
               c.emit("aim", age, null, c.aim, c.ground);
            }

            c.aimMoved = moved;
         }
      }
   }

   private static Vec3 fangFoot(CloverHeathCombat.Cast c) {
      Vec3 groundOrigin = new Vec3(c.origin.x, c.ground, c.origin.z);
      return CloverHeathGeometry.world(groundOrigin, c.yaw, CloverHeathGeometry.fangFoot(CloverHeathGeometry.local(groundOrigin, c.yaw, c.aim)));
   }

   private static void wave(CloverHeathCombat.Cast c, int age) {
      LivingEntity f = c.state.owner;
      ClashContacts.Key key = new ClashContacts.Key(f.getId(), "heath_ground_freeze", c.start, 0);
      ClashRules.Cast rule = null;

      for (CloverMagnaCombat.Patch z : CloverMagnaCombat.patches(f)) {
         if (!c.met.contains(z.key()) && touches(c, z.pos(), z.radius(), age)) {
            c.met.add(z.key());
            if (rule == null) {
               rule = new ClashRules.Cast("heath_ground_freeze", ClashIndex.caster(f, CloverMagnaCombat.power(f)));
            }

            ClashRules.WaveMeet meet = ClashRules.waveMeetsZone(ClashTraits.get(), rule, z.clash());
            if (meet.r().kind() != ClashRules.Kind.NONE) {
               if (meet.zoneOut()) {
                  CloverMagnaCombat.putOut(z);
               }

               if (meet.waveStops()) {
                  cut(c, z.pos(), z.radius(), meet.zoneOut());
               }

               ClashIndex.contact(
                  (ServerLevel)f.level(),
                  !meet.waveStops()
                     ? SpellContactPayload.Kind.WAVE_WIN
                     : (meet.zoneOut() ? SpellContactPayload.Kind.WAVE_TIE : SpellContactPayload.Kind.ZONE_HOLD),
                  key,
                  z.key(),
                  z.pos(),
                  z.radius()
               );
            }
         }
      }

      for (NoelleNest dome : CloverNoelleCombat.nests(f)) {
         if (!c.met.contains(dome) && touches(c, dome.centre, dome.radius, age)) {
            c.met.add(dome);
            Vec3 q = CloverHeathGeometry.local(c.origin, c.yaw, dome.centre);
            double d = Math.hypot(q.x, q.z);
            double k = d > 1.0E-9 ? Math.max(0.0, 1.0 - dome.radius / d) : 0.0;
            ClashRules.BarrierHit hit = CloverNoelleCombat.wave(dome, f, key, CloverHeathGeometry.world(c.origin, c.yaw, new Vec3(q.x * k, q.y, q.z * k)))
               .hit();
            if (!hit.broken() || !(hit.f() > 0.0)) {
               cut(c, dome.centre, dome.radius, hit.broken());
            }
         }
      }
   }

   private static boolean touches(CloverHeathCombat.Cast c, Vec3 at, double radius, int age) {
      Vec3 q = CloverHeathGeometry.local(c.origin, c.yaw, at);
      return Math.abs(q.y) <= 1.5 && CloverHeathGeometry.freezeArrival(q, radius, q.y, c.page) <= age + 1.0E-8;
   }

   private static void cut(CloverHeathCombat.Cast c, Vec3 at, double radius, boolean out) {
      Vec3 q = CloverHeathGeometry.local(c.origin, c.yaw, at);
      c.cuts.add(new ClashContacts.WaveCut(Math.hypot(q.x, q.z), Math.atan2(q.x, -q.z), radius, out));
   }

   private static boolean[] gone(CloverHeathCombat.Cast c) {
      if (c.gone == null) {
         c.gone = new boolean[CloverHeathGeometry.DATA.hail().length];
      }

      return c.gone;
   }

   static void melt(LivingEntity burster, ClashContacts.Key burst, Vec3 at) {
      ClashTraits t = ClashTraits.get();
      ClashTraits.Piece piece = t.pieces().get(burst.move());
      if (piece != null && (!STATES.isEmpty() || !LINGERING.isEmpty())) {
         double[][] hail = CloverHeathGeometry.DATA.hail();
         List<CloverHeathCombat.Cast> cages = new ArrayList<>();

         for (CloverHeathCombat.State s : STATES.values()) {
            for (CloverHeathCombat.Cast c : s.casts) {
               if (c.id.equals("heath_cage_of_infinite_hail")) {
                  cages.add(c);
               }
            }
         }

         for (CloverHeathCombat.Cast cx : LINGERING) {
            if (cx.id.equals("heath_cage_of_infinite_hail")) {
               cages.add(cx);
            }
         }

         for (CloverHeathCombat.Cast cxx : cages) {
            LivingEntity h = cxx.state.owner;
            if (!cxx.cancelled && h.level() == burster.level() && ClashIndex.hostile(burster, h)) {
               List<Integer> inside = new ArrayList<>();

               for (int i = 0; i < hail.length; i++) {
                  if ((cxx.gone == null || !cxx.gone[i]) && !(Math.ceil(cxx.page.beat("impact") + hail[i][2]) <= cxx.lastAge)) {
                     Vec3 s = CloverHeathGeometry.world(cxx.aim, cxx.yaw, new Vec3(hail[i][0], 0.0, hail[i][1]));
                     if (Math.abs(s.y - at.y) <= 3.0 && Math.hypot(s.x - at.x, s.z - at.z) <= piece.burst()) {
                        inside.add(i);
                     }
                  }
               }

               if (!inside.isEmpty()
                  && ClashRules.strikeMelts(
                     t,
                     new ClashRules.Cast(burst.move(), ClashIndex.caster(burster, CloverMagnaCombat.power(burster))),
                     new ClashRules.Cast("heath_cage_of_infinite_hail", ClashIndex.caster(h, CloverMagnaCombat.power(h)))
                  )) {
                  for (int ix : inside) {
                     gone(cxx)[ix] = true;
                  }

                  ClashIndex.contact(
                     (ServerLevel)h.level(),
                     SpellContactPayload.Kind.MELT,
                     burst,
                     new ClashContacts.Key(h.getId(), "heath_cage_of_infinite_hail", cxx.start, 0),
                     at,
                     inside.size()
                  );
               }
            }
         }
      }
   }

   private static boolean groundPresent(LivingEntity target, Vec3 feet) {
      if (target.onGround()) {
         return true;
      } else {
         BlockHitResult floor = SpellClip.ground(target.level(), feet.add(0.0, 0.02, 0.0), feet.add(0.0, -0.65, 0.0));
         return floor.getType() != Type.MISS;
      }
   }

   static double surface(Level level, double x, double z, double hintY) {
      int bx = (int)Math.floor(x);
      int bz = (int)Math.floor(z);
      int top = (int)Math.floor(hintY);
      if (!level.hasChunk(bx >> 4, bz >> 4)) {
         return Double.NaN;
      } else {
         MutableBlockPos pos = new MutableBlockPos();

         for (int y = top; y > top - 7; y--) {
            VoxelShape shape = level.getBlockState(pos.set(bx, y, bz)).getCollisionShape(level, pos);
            if (!shape.isEmpty()) {
               double h = shape.max(Axis.Y, z - bz, x - bx);
               if (Double.isFinite(h)) {
                  return y + h;
               }
            }
         }

         return Double.NaN;
      }
   }

   private static boolean guarded(LivingEntity t, Vec3 from) {
      double dx = from.x - t.getX();
      double dz = from.z - t.getZ();
      CombatState cs = CombatState.peek(t);
      if (cs != null && HitStun.shielded(t) && CombatRules.faces(t.getYHeadRot(), dx, dz, cs.shieldArc)) {
         return true;
      } else {
         return t instanceof ServerPlayer p
               && CloverSwordGuard.state(p).defends(now(p))
               && CombatRules.faces(t.getYHeadRot(), dx, dz, CloverSwordGuard.physicalGuardArc(p, CloverHeathKit.DATA.guard().arc()))
            ? true
            : HitStun.guarding(t) && CombatRules.faces(t.getYHeadRot(), dx, dz, CloverHeathKit.DATA.guard().arc());
      }
   }

   private static void emitTreeAudio(LivingEntity owner, String moveId, String event, @Nullable LivingEntity target, Vec3 pos, float yaw, boolean localOnly) {
      long t = now(owner);
      CloverHeathEventPayload packet = new CloverHeathEventPayload(
         owner.getId(), moveId, t, event, -1, target == null ? -1 : target.getId(), owner.position(), pos, yaw, t, 0.0
      );
      if (localOnly) {
         if (owner instanceof ServerPlayer sp) {
            PacketDistributor.sendToPlayer(sp, packet, new CustomPacketPayload[0]);
         }
      } else if (owner.isAlive() && !owner.isRemoved()) {
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(owner, packet, new CustomPacketPayload[0]);
      } else if (owner.level() instanceof ServerLevel level) {
         PacketDistributor.sendToPlayersTrackingChunk(level, ChunkPos.containing(BlockPos.containing(pos)), packet, new CustomPacketPayload[0]);
      }
   }

   private static double dealFlatDirectDamage(LivingEntity owner, LivingEntity target, CloverHeathCombat.Cast c, double amount) {
      if (!(target.isAlive() && amount > 0.0 && target.level() instanceof ServerLevel level)) {
         return 0.0;
      } else if (!Combat.canHarm(owner, target)) {
         return 0.0;
      } else {
         amount = PartyLevel.damage(owner, target, (float)amount);
         if (!(amount > 0.0)) {
            return 0.0;
         } else {
            float before = target.getHealth();
            float dmg = (float)Math.min((double)before, amount);
            if (dmg <= 0.0F) {
               return 0.0;
            } else if (before - dmg > 1.0E-4F) {
               target.setHealth(before - dmg);
               damage(owner, target, dmg);
               Combat.remember(owner, target);
               return dmg;
            } else {
               damage(owner, target, before);
               Combat.remember(owner, target);
               DamageSource killSource = new DamageSource(
                  level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DamageTypes.GENERIC_KILL), owner, owner
               );
               String outerMove = Combat.currentMove;
               long outerStart = Combat.currentCastStart;
               Strike outer = Combat.current;
               Combat.currentMove = c.id;
               Combat.currentCastStart = c.start;
               Combat.current = new Strike(before, -1, 0.0, Strike.Kind.MOVE, 0.0, c.origin, 0.0, true);
               target.invulnerableTime = 0;

               try {
                  target.hurtServer(level, killSource, Float.MAX_VALUE);
                  if (target.isAlive()) {
                     target.setHealth(0.0F);
                     target.die(killSource);
                  }
               } finally {
                  Combat.current = outer;
                  Combat.currentMove = outerMove;
                  Combat.currentCastStart = outerStart;
                  target.invulnerableTime = 0;
               }

               return before;
            }
         }
      }
   }

   private static void hit(CloverHeathCombat.Cast c, LivingEntity target) {
      LivingEntity owner = c.state.owner;
      long now = now(owner);
      CloverHeathCombat.State s = STATES.get(target);
      CombatState preCs = CombatState.peek(target);
      long guardedBefore = preCs == null ? 0L : preCs.guardedBlows;
      boolean guard = guarded(target, c.launchOrigin != null ? c.launchOrigin : c.origin);
      int preStacks = s != null && now < s.frostEnd ? s.frost : 0;
      long preRemaining = preStacks > 0 ? Math.max(0L, s.frostEnd - now) : 0L;
      boolean shatter = !guard
         && c.id.equals("heath_ice_block")
         && s != null
         && (now < s.frozenEnd || now < s.frostEnd && s.frost >= CloverHeathKit.DATA.rime().max());
      double damage = (c.page.damage() + (shatter ? c.page.shatter() : 0.0)) * CloverMagnaCombat.power(owner);
      Vec3 source = c.launchOrigin == null ? c.origin : c.launchOrigin;
      if (Combat.strike(owner, target, new Strike((float)damage, 0, 0.0, Strike.Kind.MOVE, 0.0, source), c.id, c.start)) {
         CombatState postCs = CombatState.peek(target);
         if (postCs != null && postCs.guardedBlows > guardedBefore) {
            guard = true;
         }

         int nth = c.hits.merge(target, 1, Integer::sum);
         c.emit("hit", nth - 1, target, target.position(), damage);
         if (shatter) {
            s.frost = 0;
            s.frostEnd = 0L;
            s.frostDuration = CloverHeathKit.DATA.rime().ticks();
            if (s.frozenBy != null) {
               thaw(s, now);
            }

            c.emit("shatter", -1, target, target.position(), c.page.shatter() * CloverMagnaCombat.power(owner));
            sync(s);
         }

         if (c.id.equals("heath_heavenly_ice_fang")) {
            Vec3 contactPos = target.position();
            Vec3 fangFootPos = fangFoot(c);
            HeathSkillRules.FangHitOutcome fangOut = HeathSkillRules.evaluateFangHit(
               c.build,
               now,
               c.paidMana,
               target.getStringUUID(),
               target.isAlive() ? target.getHealth() : 0.0,
               guard,
               preStacks,
               preRemaining,
               c.state.tree,
               c.tree,
               lockouts(owner)
            );
            HeathSkillRules.BitingRime bite = c.state.tree.bitingRime;
            if (bite != null && bite.until() > now && owner instanceof ServerPlayer sp && c.state.tree.rimeCoat == null) {
               for (String kind : List.of("coat_shimmer", "dial_brace")) {
                  CloverSkills.cue(sp, kind, sp, new SkillCue((int)(bite.until() - now), sp.position(), c.yaw, false, Map.of("move", "heath_rime_dial")));
               }
            }

            if (fangOut.manaRefund() > 0.0 && owner instanceof ServerPlayer sp) {
               double cur = CloverMana.current(sp);
               double max = CloverMana.max(sp);
               double base = cur < 0.0 ? max : cur;
               CloverMana.set(sp, Math.min(max, base + fangOut.manaRefund()));
               String kind = fangOut.manaRefundHook().replace("heath_", "");
               CloverSkills.cue(
                  sp, kind, sp, new SkillCue(14, sp.position(), sp.getYRot(), false, Map.of("move", "heath_heavenly_ice_fang", "fixedYaw", "true"))
               );
            }

            if (target.isAlive() && !guard) {
               if (fangOut.directDamage() > 0.0) {
                  if (owner instanceof ServerPlayer sp) {
                     CloverSkills.cue(
                        sp,
                        "blue_needle",
                        target,
                        new SkillCue(25, fangFootPos, c.yaw, false, Map.of("move", "heath_heavenly_ice_fang", "fixed", "true", "fixedYaw", "true"))
                     );
                  }

                  emitTreeAudio(owner, "heath_tree_fx", "blue_needle", target, fangFootPos, c.yaw, false);
                  dealFlatDirectDamage(owner, target, c, fangOut.directDamage());
                  if (!target.isAlive()) {
                     sync(c.state);
                     return;
                  }
               }

               s = state(target);
               int totalStacks = c.page.stacks() + fangOut.extraStacks();
               if (totalStacks > 0) {
                  int duration = CloverHeathKit.DATA.rime().ticks() + fangOut.bonusTicks();
                  s.frost = Math.min(CloverHeathKit.DATA.rime().max(), (now < s.frostEnd ? s.frost : 0) + totalStacks);
                  s.frostEnd = now + duration;
                  s.frostDuration = duration;
                  s.frostTimerId = ++nextFrostTimerId;
               }

               for (HeathSkillRules.Proc proc : fangOut.procs()) {
                  if ("heath_first_snow".equals(proc.hook()) || "heath_minute_glass".equals(proc.hook())) {
                     if (owner instanceof ServerPlayer sp) {
                        CloverSkills.cue(
                           sp,
                           proc.hook().replace("heath_", ""),
                           target,
                           new SkillCue(25, contactPos, c.yaw, false, Map.of("move", "heath_heavenly_ice_fang", "fixed", "true", "fixedYaw", "true"))
                        );
                     }

                     emitTreeAudio(owner, "heath_tree_fx", "frost_pip", target, contactPos, c.yaw, false);
                  }
               }

               if (fangOut.coldLedger() != null && target.isAlive()) {
                  HeathSkillRules.ColdLedgerOutcome led = HeathSkillRules.applyColdLedger(
                     fangOut.coldLedger(), now, s.frost, target.getHealth(), lockouts(owner)
                  );
                  s.frost = led.stacksAfter();
                  if (led.clearTimer()) {
                     s.frostEnd = 0L;
                     s.frostDuration = CloverHeathKit.DATA.rime().ticks();
                  }

                  if (owner instanceof ServerPlayer sp) {
                     CloverSkills.cue(
                        sp,
                        "cold_ledger",
                        target,
                        new SkillCue(25, fangFootPos, c.yaw, false, Map.of("move", "heath_heavenly_ice_fang", "fixed", "true", "fixedYaw", "true"))
                     );
                  }

                  emitTreeAudio(owner, "heath_tree_fx", "cold_ledger", target, contactPos, c.yaw, false);
                  dealFlatDirectDamage(owner, target, c, led.damageDealt());
                  if (!target.isAlive()) {
                     sync(s);
                     sync(c.state);
                     return;
                  }
               }

               boolean protectedByArmour = HitStun.armoured(target);
               boolean controllable = now >= s.thawEnd
                  && s.frozenBy == null
                  && s.lift == null
                  && !Binds.isBound(target)
                  && !protectedByArmour
                  && !CloverNoelleCombat.boss(target)
                  && !inStance(target);
               if (controllable && Math.abs(target.getY() - c.ground) <= 0.3) {
                  s.lift = c;
                  s.liftStart = target.position();
                  s.plant = null;
                  int ticks = CloverHeathGeometry.DATA.lift().length - 1;
                  interrupted(target);
                  CloverCastService.cancel(target);
                  Tells.interrupt(target);
                  c.emit("lift", -1, target, s.liftStart, ticks);
               }

               sync(s);
               sync(c.state);
            } else {
               sync(c.state);
            }
         } else if (target.isAlive() && !guard) {
            s = state(target);
            boolean protectedByArmour = HitStun.armoured(target) && (!c.id.equals("heath_ground_freeze") || !FighterKits.attackArmoured(target));
            boolean controllable = now >= s.thawEnd
               && s.frozenBy == null
               && s.lift == null
               && !Binds.isBound(target)
               && !protectedByArmour
               && !CloverNoelleCombat.boss(target)
               && !inStance(target);
            int bonusFrostTicks = 0;
            if (c.id.equals("heath_ground_freeze")) {
               double floorY = surface(target.level(), target.getX(), target.getZ(), target.getY());
               boolean grounded = Double.isFinite(floorY) && Math.abs(target.getY() - floorY) <= 0.3;
               HeathSkillRules.FreezeHitOutcome freezeOut = HeathSkillRules.evaluateFreezeHit(
                  c.build, now, target.getStringUUID(), preStacks, grounded, controllable, c.state.tree, c.tree, lockouts(owner)
               );
               bonusFrostTicks = freezeOut.bonusTicks();
            }

            int count = c.id.equals("heath_cage_of_infinite_hail") ? (c.page.rimeHits().contains(nth) ? 1 : 0) : c.page.stacks();
            if (count > 0) {
               int duration = CloverHeathKit.DATA.rime().ticks() + bonusFrostTicks;
               s.frost = Math.min(CloverHeathKit.DATA.rime().max(), (now < s.frostEnd ? s.frost : 0) + count);
               s.frostEnd = now + duration;
               s.frostDuration = duration;
               s.frostTimerId = ++nextFrostTimerId;
            }

            if (controllable && c.id.equals("heath_ground_freeze")) {
               s.frozenBy = c;
               s.frozenEnd = now + CloverHeathKit.DATA.freeze().ticks();
               s.plant = target.position();
               FighterKits.interruptAttack(target);
               interrupted(target);
               CloverCastService.cancel(target);
               Tells.interrupt(target);
               lock(target, 1, CloverHeathKit.DATA.freeze().ticks());
               c.emit("freeze", -1, target, target.position(), s.frozenEnd);
               if (!c.tree.mantleGranted && owner instanceof ServerPlayer sp) {
                  HeathSkillRules.CoatSpec mantle = HeathSkillRules.mantleCoat(
                     c.build, CloverHeathKit.DATA.rimeCoat().attackerFrost(), CloverHeathKit.DATA.rimeCoat().frostLockoutTicks()
                  );
                  if (mantle != null) {
                     c.tree.mantleGranted = true;
                     giveCoat(sp, owner, mantle, c.yaw);
                  }
               }
            }

            sync(s);
         }
      }
   }

   private static void thaw(CloverHeathCombat.State s, long t) {
      CloverHeathCombat.Cast c = s.frozenBy;
      s.frozenEnd = 0L;
      s.frozenBy = null;
      s.plant = null;
      s.thawEnd = t + CloverHeathKit.DATA.freeze().immune();
      lock(s.owner, 1, 0);
      if (c != null) {
         c.emit("thaw", -1, s.owner, s.owner.position(), s.thawEnd);
      }
   }

   static boolean struggle(ServerPlayer p) {
      CloverHeathCombat.State s = STATES.get(p);
      long t = now(p);
      if (s != null && t < s.frozenEnd) {
         if (t - s.lastPress >= CloverHeathKit.DATA.freeze().pressGap()) {
            s.lastPress = t;
            s.frozenEnd = Math.max(t, s.frozenEnd - CloverHeathKit.DATA.freeze().pressCut());
            if (s.frozenEnd == t) {
               thaw(s, t);
            } else {
               if (s.frozenBy != null) {
                  s.frozenBy.emit("freeze", -1, p, p.position(), s.frozenEnd);
               }

               lock(p, 1, (int)(s.frozenEnd - t));
            }

            sync(s);
         }

         return true;
      } else {
         return false;
      }
   }

   private static void lock(LivingEntity e, int kind, int ticks) {
      if (e instanceof ServerPlayer p) {
         PacketDistributor.sendToPlayer(p, new ControlLockPayload(kind, ticks), new CustomPacketPayload[0]);
      }
   }

   static void damage(LivingEntity attacker, LivingEntity target, double lost) {
      CloverHeathCombat.Cast c = stance(STATES.get(target), now(target));
      if (c != null && !(lost <= 0.0) && !CloverLotusCombat.ally(attacker, target) && Combat.canHarm(attacker, target)) {
         c.charge += lost;
         c.credits.computeIfAbsent(attacker, e -> new CloverHeathCombat.Credit(e, now(target))).damage += lost;
         c.emit("charge", -1, attacker, target.position(), c.charge);
         sync(c.state);
      }
   }

   private static void releaseFuneral(final CloverHeathCombat.Cast c) {
      CloverHeathCombat.State s = c.state;
      CloverHeathGeometry.Counter rules = CloverHeathGeometry.DATA.counter();
      int n = rules.shards(c.charge);
      c.released = true;
      c.launchOrigin = s.owner.position();
      c.emit("release", -1, null, c.aim, n);
      if (n == 0) {
         s.stunEnd = now(s.owner) + rules.stunTicks();
         interrupted(s.owner);
         CloverCastService.cancel(s.owner);
         Tells.interrupt(s.owner);
         lock(s.owner, 0, rules.stunTicks());
         c.emit("backlash", -1, s.owner, s.owner.position(), s.stunEnd);
      } else {
         List<CloverHeathCombat.Credit> ranked = c.credits
            .values()
            .stream()
            .sorted(
               Comparator.<CloverHeathCombat.Credit>comparingDouble(ax -> -ax.damage)
                  .thenComparingLong(ax -> ax.first)
                  .thenComparing(ax -> ax.actor.getStringUUID())
            )
            .limit(n)
            .toList();

         for (int left = n - ranked.size(); left > 0; left--) {
            CloverHeathCombat.Credit best = ranked.getFirst();

            for (CloverHeathCombat.Credit a : ranked) {
               if (a.damage / (a.quota + 1) > best.damage / (best.quota + 1)) {
                  best = a;
               }
            }

            best.quota++;
         }

         for (int i = 0; i < n; i++) {
            CloverHeathCombat.Credit picked = null;

            for (CloverHeathCombat.Credit ax : ranked) {
               if (ax.fired < ax.quota && (picked == null || (i + 1) * ax.quota - n * ax.fired > (i + 1) * picked.quota - n * picked.fired)) {
                  picked = ax;
               }
            }

            picked.fired++;
            c.shots.add(new CloverHeathCombat.Shot(i, picked.actor));
         }

         for (final CloverHeathCombat.Shot shot : c.shots) {
            ClashIndex.add(
               shot.piece = new ClashIndex.Piece(s.owner, "heath_ice_funeral", c.start, shot.index, CloverMagnaCombat.power(s.owner)) {
                  @Override
                  protected Vec3[] segment(long tick) {
                     long age = tick - c.start;
                     return !c.cancelled && shot.tip != null && !(age > Math.ceil(shot.impact)) && shot.target.isAlive()
                        ? CloverHeathCombat.shard(c, shot, age)
                        : null;
                  }

                  @Override
                  protected boolean gone(long tick) {
                     return c.cancelled || tick - c.start > Math.ceil(shot.impact);
                  }

                  @Override
                  protected void stop(Vec3 at) {
                  }
               }
            );
         }
      }
   }

   private static Vec3[] shard(CloverHeathCombat.Cast c, CloverHeathCombat.Shot shot, long age) {
      Vec3 source = c.launchOrigin.add(0.0, 1.15, 0.0);
      double span = Math.max(1.0E-6, shot.impact - shot.launch);
      return new Vec3[]{
         source.lerp(shot.tip, Math.clamp((age - 1L - shot.launch) / span, 0.0, 1.0)), source.lerp(shot.tip, Math.clamp((age - shot.launch) / span, 0.0, 1.0))
      };
   }

   private static void funeral(CloverHeathCombat.Cast c, int age) {
      CloverHeathGeometry.Counter rule = CloverHeathGeometry.DATA.counter();
      LivingEntity f = c.state.owner;
      if (age == rule.release()) {
         releaseFuneral(c);
      }

      for (CloverHeathCombat.Shot shot : c.shots) {
         LivingEntity t = shot.target;
         if ((shot.piece == null || !shot.piece.ended()) && t.isAlive() && !t.isRemoved() && t.level() == f.level() && enemy(f, t)) {
            if (age == Math.ceil(shot.launch)) {
               Vec3 feet = t.position();
               Vec3 local = CloverHeathGeometry.local(c.launchOrigin, c.yaw, feet);
               Vec3 tip = CloverHeathGeometry.funeralTip(shot.index, rule.fraction(c.charge), local);
               shot.tip = CloverHeathGeometry.world(c.launchOrigin, c.yaw, tip);
               c.emit("launch", shot.index, t, feet, shot.launch - age);
            }

            if (shot.tip != null && age > shot.launch && age <= Math.ceil(shot.impact) && shot.piece != null) {
               Vec3[] seg = shard(c, shot, age);
               double radius = ClashTraits.get().pieces().get("heath_ice_funeral").radius();
               SpellCancel.Contact contact = SpellCancel.missile(
                  f, shot.piece.key, seg[0], seg[1], radius, c.page.damage() * CloverMagnaCombat.power(f), seg[0].distanceTo(seg[1]), !c.cut
               );
               if (contact != null) {
                  shot.piece.end(contact.at());
                  if (!contact.reflected()) {
                     c.cut = true;
                  }
                  continue;
               }
            }

            if (age == Math.ceil(shot.impact) && shot.tip != null) {
               Vec3 tip = shot.tip;
               if (!(tip.subtract(t.position()).horizontalDistance() > t.getBbWidth() / 2.0F + 0.02)
                  && !(tip.y < t.getY())
                  && !(tip.y > t.getY() + t.getBbHeight() + 0.05)) {
                  Vec3 source = c.launchOrigin.add(0.0, 1.15, 0.0);
                  if (CloverNoelleCombat.intercept(f, source, tip, "light", shot.piece == null ? null : shot.piece.key) == null
                     && SpellClip.clear(f.level(), source, tip, f)) {
                     double amount = c.page.damage() * CloverMagnaCombat.power(f);
                     if (lastFuneralShard(c, shot)) {
                        HitFeelKey.lastContact(f);
                     }

                     if (Combat.strike(f, t, new Strike((float)amount, 0, 0.0, Strike.Kind.MOVE, 0.0, source), c.id, c.start)) {
                        c.emit("impact", shot.index, t, tip, shot.impact - age);
                     }
                  }
               }
            }
         }
      }
   }

   private static boolean lastFuneralShard(CloverHeathCombat.Cast c, CloverHeathCombat.Shot shot) {
      double mine = Math.ceil(shot.impact);
      boolean after = false;

      for (CloverHeathCombat.Shot other : c.shots) {
         if (other == shot) {
            after = true;
         } else if (other.piece == null || !other.piece.ended()) {
            double at = Math.ceil(other.impact);
            if (at > mine || at == mine && after) {
               return false;
            }
         }
      }

      return true;
   }

   static boolean hasWalls() {
      return !WALLS.isEmpty();
   }

   private static CloverHeathCombat.Crossing crossing(LivingEntity source, Level level, Vec3 from, Vec3 to, double before) {
      CloverHeathCombat.Cast best = null;
      double first = before;
      int pane = -1;

      for (CloverHeathCombat.Cast c : WALLS) {
         LivingEntity owner = c.state.owner;
         long age = now(owner) - c.start;
         if ((source == null || FightGroups.canInteract(owner, source))
            && !c.cancelled
            && owner.level() == level
            && age >= c.page.beat("impact")
            && age < c.page.beat("dissipate")
            && (source == null || !CloverLotusCombat.ally(owner, source))) {
            double[] at = CloverHeathGeometry.pane(CloverHeathGeometry.local(c.origin, c.yaw, from), CloverHeathGeometry.local(c.origin, c.yaw, to), c.open);
            if (at != null && at[0] < first) {
               first = at[0];
               best = c;
               pane = (int)at[1];
            }
         }
      }

      return best == null ? null : new CloverHeathCombat.Crossing(best, first, pane);
   }

   static boolean nearWall(LivingEntity shooter, Level level, Vec3 from, Vec3 to) {
      return crossing(shooter, level, from, to, Double.POSITIVE_INFINITY) != null;
   }

   public static Vec3 intercept(LivingEntity source, Level level, Vec3 from, Vec3 to) {
      return interceptBefore(source, level, from, to, Double.POSITIVE_INFINITY, "spell", null);
   }

   static Vec3 interceptBefore(LivingEntity source, Level level, Vec3 from, Vec3 to, double before, String kind, ClashContacts.Key piece) {
      CloverHeathCombat.Crossing hit;
      while ((hit = crossing(source, level, from, to, before)) != null) {
         Vec3 at = from.lerp(to, hit.at);
         CloverHeathCombat.Cast w = hit.wall;
         if (w.pools == null) {
            w.poolMax = ClashRules.barrierPool(ClashTraits.get(), "heath_ice_wall", ClashIndex.caster(w.state.owner, CloverMagnaCombat.power(w.state.owner)));
            w.pools = new double[CloverHeathGeometry.DATA.wall().length];
            Arrays.fill(w.pools, w.poolMax);
         }

         ClashRules.BarrierHit spent = CloverNoelleCombat.spend(source, kind, piece, "heath_ice_wall", w.pools[hit.pane], w.poolMax);
         w.pools[hit.pane] = spent.pool();
         CloverNoelleCombat.barrierContact(
            (ServerLevel)level,
            source,
            piece,
            new ClashContacts.Key(w.state.owner.getId(), "heath_ice_wall", w.start, hit.pane),
            at,
            spent.broken(),
            w.poolMax > 0.0 ? spent.pool() / w.poolMax : 0.0
         );
         if (!spent.broken()) {
            w.emit("intercept", -1, source, at, 0.0);
            return at;
         }

         w.open = w.open | 1 << hit.pane;
      }

      return null;
   }

   private static double castSpeed(CloverHeathCombat.State s, long t) {
      double factor = 1.0;

      for (CloverHeathCombat.Cast c : s.casts) {
         if (!c.cancelled) {
            for (CloverHeathKit.Window w : c.page.motion()) {
               int age = (int)(t - c.start);
               if (age >= w.from() && age < w.to()) {
                  double wf = HeathSkillRules.heldStampFactor(c.build, c.id, age, w.factor());
                  factor = Math.min(factor, wf);
               }
            }
         }
      }

      return factor;
   }

   private static double frostSpeed(CloverHeathCombat.State s, long t) {
      if (t >= s.frostEnd) {
         return 1.0;
      } else {
         double slow = s.frost * CloverHeathKit.DATA.rime().slow();
         return 1.0 - (CloverNoelleCombat.boss(s.owner) ? Math.min(CloverHeathKit.DATA.rime().bossSlowCap(), slow) : slow);
      }
   }

   private static void sync(CloverHeathCombat.State s) {
      LivingEntity e = s.owner;
      long t = now(e);
      double cast = castSpeed(s, t);
      double retreat = cast >= 1.0 ? s.retreatMul : 1.0;
      float factor = disabled(e) ? 0.0F : (float)(cast * frostSpeed(s, t) * retreat);
      CloverHeathCombat.Cast counter = stance(s, t);
      long stunEnd = s.stunEnd;
      int duration = stunEnd > t ? CloverHeathGeometry.DATA.counter().stunTicks() : 0;
      CombatState combat = CombatState.peek(e);
      HeathSkillRules.RimeCoat coat = s.tree.rimeCoat;
      if (combat != null && combat.clock.stunUntil > Math.max(t, stunEnd)) {
         stunEnd = combat.clock.stunUntil;
         duration = (int)(stunEnd - combat.clock.stunFrom);
      }

      CloverHeathStatus next = new CloverHeathStatus(
         s.frost,
         s.frostEnd,
         s.frostDuration,
         s.frozenEnd,
         s.thawEnd,
         counter == null ? 0L : counter.start + counter.page.beat("travel"),
         counter == null ? 0.0F : (float)counter.charge,
         stunEnd,
         duration,
         factor,
         (float)cast,
         s.guarding,
         coat == null ? 0.0F : (float)coat.pool,
         coat == null ? 0L : coat.until,
         coat == null ? 0 : coat.duration
      );
      CloverHeathStatus old = CloverHeathStatus.of(e);
      if (!next.equals(old)) {
         if (next.speed() != old.speed()) {
            speed(e, factor);
         }

         e.setData(CloverAttachments.HEATH_STATUS, next);
      }

      if (factor < 1.0F) {
         e.setSprinting(false);
      }

      if (cast < 1.0 || disabled(e)) {
         e.setJumping(false);
      }

      if (factor == 0.0F && s.lift == null) {
         if (s.plant == null) {
            s.plant = e.position();
         }

         CloverMagnaCombat.hold(e, s.plant, 0.0);
      } else {
         s.plant = null;
      }
   }

   private static void speed(LivingEntity e, double value) {
      AttributeInstance attr = e.getAttribute(Attributes.MOVEMENT_SPEED);
      if (attr != null) {
         if (value == 1.0) {
            attr.removeModifier(SPEED);
         } else {
            attr.addOrUpdateTransientModifier(new AttributeModifier(SPEED, value - 1.0, Operation.ADD_MULTIPLIED_TOTAL));
         }
      }
   }

   private static void advanceLift(CloverHeathCombat.State s, long t) {
      CloverHeathCombat.Cast c = s.lift;
      int age = (int)(t - c.start) - c.page.beat("impact");
      double[][] lift = CloverHeathGeometry.DATA.lift();
      int index = Math.clamp((long)age, 0, lift.length - 1);
      Vec3 at = CloverHeathGeometry.world(s.liftStart, c.yaw, CloverHeathGeometry.vector(lift[index]));
      LivingEntity e = s.owner;
      if (e.level().isLoaded(BlockPos.containing(at))) {
         Vec3 delta = at.subtract(e.position());
         if (delta.lengthSqr() > 1.0E-8) {
            move(e, delta);
         }
      }

      e.setDeltaMovement(Vec3.ZERO);
      e.fallDistance = 0.0;
      if (age >= lift.length - 1 || at.distanceToSqr(e.position()) > 0.3) {
         s.lift = null;
         s.liftStart = null;
         s.thawEnd = t + CloverHeathKit.DATA.freeze().immune();
         c.emit("land", -1, e, e.position(), s.thawEnd);
      }
   }

   private static void onIncomingMelee(LivingIncomingDamageEvent event) {
      LivingEntity victim = event.getEntity();
      DamageSource source = event.getSource();
      if (!victim.level().isClientSide() && !event.isCanceled() && !(event.getAmount() <= 0.0F)) {
         if (source.getEntity() instanceof LivingEntity attacker && attacker != victim && !CloverLotusCombat.ally(attacker, victim)) {
            CloverHeathCombat.State s = STATES.get(victim);
            if (s != null) {
               long now = now(victim);
               boolean isMelee = Combat.ownHand(source);
               if (isMelee && attacker instanceof ServerPlayer ap && holds(ap) && now < s.frostEnd) {
                  double brittle = HeathSkillRules.brittleFrostFactor(CloverSkills.of(ap), s.frost);
                  if (brittle > 1.0) {
                     event.setAmount((float)(event.getAmount() * brittle));
                  }
               }

               CombatState cs = CombatState.peek(victim);
               long blows = cs == null ? 0L : cs.guardedBlows;
               boolean guarded = cs != null && cs.clock.guardedAt == now && blows != s.lastGuardedBlows;
               s.lastGuardedBlows = blows;
               if (s.tree.cleanBreak != null || s.tree.cooledNerves != null || s.tree.bitingRime != null || s.tree.rimeCoat != null) {
                  float towardYaw = (float)Math.toDegrees(Math.atan2(-(attacker.getX() - victim.getX()), attacker.getZ() - victim.getZ()));
                  HeathSkillRules.MeleeShaveOutcome out = HeathSkillRules.shaveMeleeDamage(now, isMelee, guarded, event.getAmount(), s.tree, lockouts(victim));
                  if (out.cleanBreakShaved() > 0.0 || out.cooledNervesShaved() > 0.0) {
                     if (victim instanceof ServerPlayer sp) {
                        if (out.cleanBreakShaved() > 0.0) {
                           CloverSkills.cue(
                              sp,
                              "clean_break",
                              sp,
                              new SkillCue(14, sp.position(), towardYaw, false, Map.of("move", "heath_heavenly_ice_fang", "fixedYaw", "true"))
                           );
                        }

                        if (out.cooledNervesShaved() > 0.0) {
                           CloverSkills.cue(
                              sp,
                              "cooled_nerves",
                              sp,
                              new SkillCue(14, sp.position(), towardYaw, false, Map.of("move", "heath_ground_freeze", "fixedYaw", "true"))
                           );
                        }
                     }

                     emitTreeAudio(victim, "heath_tree_fx", "guard_shave", victim, victim.position(), towardYaw, false);
                  }

                  int bite = HeathSkillRules.bitingRimeHit(s.tree, isMelee, now, lockouts(victim));
                  if (bite > 0 && victim instanceof ServerPlayer sp) {
                     if (s.tree.rimeCoat == null) {
                        endCoatCues(sp, sp);
                     }

                     coatFrost(sp, attacker, bite);
                  }

                  double damage = out.finalDamage();
                  HeathSkillRules.RimeCoat coat = s.tree.rimeCoat;
                  if (coat != null) {
                     ServerPlayer owner = findPlayer(victim, coat.ownerId);
                     HeathSkillRules.CoatHit hit = HeathSkillRules.absorbWithCoat(
                        s.tree, owner == null ? null : CloverSkills.of(owner), attacker.getStringUUID(), damage, isMelee, now
                     );
                     damage = hit.damage();
                     if (owner != null && hit.attackerFrost() > 0) {
                        coatFrost(owner, attacker, hit.attackerFrost());
                     }

                     if (hit.broken() != null) {
                        breakCoat(owner, victim, towardYaw);
                     }

                     sync(s);
                  }

                  if (!(damage >= event.getAmount())) {
                     if (damage <= 0.0) {
                        event.setCanceled(true);
                        double kb = Combat.current != null ? Combat.current.knockback() : 0.4;
                        if (kb > 0.0) {
                           victim.knockback(kb, attacker.getX() - victim.getX(), attacker.getZ() - victim.getZ(), source, 0.0F);
                        }
                     } else {
                        event.setAmount((float)damage);
                     }
                  }
               }
            }
         }
      }
   }

   private static void onKnockBack(LivingKnockBackEvent event) {
      LivingEntity victim = event.getEntity();
      if (!victim.level().isClientSide() && !event.isCanceled() && !(event.getStrength() <= 0.0F)) {
         CloverHeathCombat.State s = STATES.get(victim);
         if (s != null) {
            s.lastKnockbackTick = now(victim);
         }
      }
   }

   private static boolean ownsDialOrCoat(LivingEntity e) {
      if (!(e instanceof ServerPlayer)) {
         return false;
      } else {
         String uid = e.getStringUUID();

         for (CloverHeathCombat.ActiveDial ad : DIALS) {
            if (uid.equals(ad.dial.ownerId)) {
               return true;
            }
         }

         for (CloverHeathCombat.State st : STATES.values()) {
            if (st.tree.rimeCoat != null && uid.equals(st.tree.rimeCoat.ownerId)) {
               return true;
            }
         }

         return false;
      }
   }

   private static void giveCoat(ServerPlayer owner, LivingEntity wearer, HeathSkillRules.CoatSpec spec, float yaw) {
      CloverHeathCombat.State ws = state(wearer);
      HeathSkillRules.RimeCoat old = ws.tree.rimeCoat;
      HeathSkillRules.RimeCoat coat = HeathSkillRules.grantRimeCoat(ws.tree, owner.getStringUUID(), spec, now(wearer), ++nextCoatId);
      if (coat != null) {
         if (old != null) {
            endCoatCues(findPlayer(wearer, old.ownerId), wearer);
         }

         for (String kind : List.of("coat_shimmer", "dial_brace")) {
            CloverSkills.cue(owner, kind, wearer, new SkillCue(coat.duration, wearer.position(), yaw, false, Map.of("move", "heath_rime_dial")));
         }

         sync(ws);
      }
   }

   private static void endCoatCues(@Nullable ServerPlayer owner, LivingEntity wearer) {
      if (owner != null) {
         CloverSkills.endCue(owner, "coat_shimmer", wearer);
         CloverSkills.endCue(owner, "dial_brace", wearer);
      }
   }

   private static void breakCoat(@Nullable ServerPlayer owner, LivingEntity wearer, float yaw) {
      endCoatCues(owner, wearer);
      if (owner != null) {
         CloverSkills.cue(
            owner,
            "dial_break_normal",
            wearer,
            new SkillCue(14, wearer.position(), yaw, false, Map.of("move", "heath_rime_dial", "fixed", "true", "fixedYaw", "true"))
         );
         emitTreeAudio(owner, "heath_rime_dial", "dial_break", wearer, wearer.position(), yaw, false);
         queueBurst(owner, wearer);
      }
   }

   private static void queueBurst(ServerPlayer owner, LivingEntity wearer) {
      HeathSkillRules.BurstSpec spec = HeathSkillRules.burstSpec(CloverSkills.of(owner));
      if (spec != null) {
         Vec3 pos = wearer.position();
         Tells.show(owner, TellShape.circle(pos, spec.radiusBlocks()), spec.warningTicks());
         CloverSkills.cue(
            owner,
            "rime_burst_warn",
            wearer,
            new SkillCue(17, pos, owner.getYRot(), false, Map.of("move", "heath_rime_dial", "fixed", "true", "fixedYaw", "true"))
         );
         BURSTS.add(new CloverHeathCombat.PendingBurst(owner, pos, now(wearer) + spec.warningTicks(), spec));
      }
   }

   private static void tickBursts() {
      if (!BURSTS.isEmpty()) {
         for (CloverHeathCombat.PendingBurst b : List.copyOf(BURSTS)) {
            ServerPlayer owner = b.owner();
            if (owner.isRemoved() || !owner.isAlive()) {
               BURSTS.remove(b);
            } else if (now(owner) >= b.fireAt()) {
               BURSTS.remove(b);
               double r = b.spec().radiusBlocks();
               AABB box = new AABB(b.pos(), b.pos()).inflate(r, 2.0, r);

               for (LivingEntity e : owner.level()
                  .getEntitiesOfClass(
                     LivingEntity.class,
                     box,
                     ex -> ex != owner && enemy(owner, ex) && !CloverLotusCombat.ally(owner, ex) && HeathSkillRules.inBurst(b.pos(), r, ex.position())
                  )) {
                  coatFrost(owner, e, b.spec().frost());
               }

               CloverSkills.cue(
                  owner,
                  "rime_burst",
                  null,
                  new SkillCue(14, b.pos(), owner.getYRot(), false, Map.of("move", "heath_rime_dial", "fixed", "true", "fixedYaw", "true"))
               );
               emitTreeAudio(owner, "heath_rime_dial", "rime_burst", null, b.pos(), owner.getYRot(), false);
            }
         }
      }
   }

   private static void coatFrost(ServerPlayer owner, LivingEntity target, int count) {
      if (count > 0 && target.isAlive()) {
         CloverHeathCombat.State ts = state(target);
         long now = now(target);
         int duration = CloverHeathKit.DATA.rime().ticks();
         ts.frost = Math.min(CloverHeathKit.DATA.rime().max(), (now < ts.frostEnd ? ts.frost : 0) + count);
         ts.frostEnd = now + duration;
         ts.frostDuration = duration;
         ts.frostTimerId = ++nextFrostTimerId;
         sync(ts);
         float yaw = (float)Math.toDegrees(Math.atan2(-(target.getX() - owner.getX()), target.getZ() - owner.getZ()));
         CloverSkills.cue(
            owner,
            "coat_frost",
            target,
            new SkillCue(22, target.position(), yaw, false, Map.of("move", "heath_heavenly_ice_fang", "fixed", "true", "fixedYaw", "true"))
         );
         emitTreeAudio(owner, "heath_tree_fx", "frost_pip", target, target.position(), yaw, false);
      }
   }

   private static void onPlayerMeleeAttack(AttackEntityEvent event) {
      if (!event.getEntity().level().isClientSide() && !event.isCanceled()) {
         CloverHeathCombat.State s = STATES.get(event.getEntity());
         if (s != null) {
            s.tree.heelPrints = null;
         }
      }
   }

   @Nullable
   private static ServerPlayer findPlayer(LivingEntity context, String uuidStr) {
      if (context.level() instanceof ServerLevel level) {
         try {
            UUID id = UUID.fromString(uuidStr);
            return level.getEntity(id) instanceof ServerPlayer sp ? sp : level.getServer().getPlayerList().getPlayer(id);
         } catch (IllegalArgumentException var6) {
            return null;
         }
      } else {
         return null;
      }
   }

   private static void commitDial(CloverHeathCombat.Cast c) {
      if (!c.tree.dialCommitted) {
         c.tree.dialCommitted = true;
         LivingEntity owner = c.state.owner;
         if (owner.level() instanceof ServerLevel level) {
            long var11 = now(owner);
            Vec3 forward = CloverHeathGeometry.world(Vec3.ZERO, c.yaw, new Vec3(0.0, 0.0, -1.0));
            HeathSkillRules.RimeDial dial = HeathSkillRules.createDial(
               c.build, c.start, owner.getStringUUID(), "heath_" + owner.getStringUUID(), c.aim, forward, var11
            );
            if (dial != null) {
               ServerPlayer sp = owner instanceof ServerPlayer player ? player : null;
               if (sp != null) {
                  long fullUntil = c.state.cooldowns.getOrDefault("heath_rime_dial", c.start + CloverHeathKit.cooldown(sp, "heath_rime_dial"));
                  int rem = (int)Math.max(1L, fullUntil - var11);
                  CloverSkills.startCooldown(sp, "heath_rime_dial", rem);
               }

               Iterator<CloverHeathCombat.ActiveDial> it = DIALS.iterator();

               while (it.hasNext()) {
                  CloverHeathCombat.ActiveDial old = it.next();
                  if (old.dial.ownerId.equals(dial.ownerId)) {
                     it.remove();
                     endDialGroundCues(old);
                     if (old.caster != null) {
                        CloverSkills.cue(
                           old.caster,
                           "dial_expire",
                           null,
                           new SkillCue(10, old.dial.pos, old.yaw, false, Map.of("move", "heath_rime_dial", "fixed", "true", "fixedYaw", "true"))
                        );
                        CloverSkills.cue(
                           old.caster,
                           "dial_friendly_expire",
                           null,
                           new SkillCue(
                              10,
                              old.dial.pos,
                              old.yaw,
                              false,
                              Map.of("move", "heath_rime_dial", "fixed", "true", "fixedYaw", "true", "friendly", "true", "visibility", "party")
                           )
                        );
                     }
                  }
               }

               CloverHeathCombat.ActiveDial active = new CloverHeathCombat.ActiveDial(dial, level, sp, c.yaw);
               DIALS.add(active);
               c.emit("dial_place", -1, null, dial.pos, 0.0);
               if (sp != null) {
                  int life = (int)Math.max(1L, dial.expiresAt - var11);
                  CloverSkills.cue(
                     sp,
                     "dial_ground",
                     null,
                     new SkillCue(life, dial.pos, c.yaw, false, Map.of("move", "heath_rime_dial", "fixed", "true", "fixedYaw", "true"))
                  );
                  CloverSkills.cue(
                     sp,
                     "dial_friendly",
                     null,
                     new SkillCue(
                        life,
                        dial.pos,
                        c.yaw,
                        false,
                        Map.of("move", "heath_rime_dial", "fixed", "true", "fixedYaw", "true", "friendly", "true", "visibility", "party")
                     )
                  );
               }
            }
         }
      }
   }

   private static void endDialGroundCues(CloverHeathCombat.ActiveDial ad) {
      if (ad.caster != null) {
         CloverSkills.endCue(ad.caster, "dial_ground", null);
         CloverSkills.endCue(ad.caster, "dial_friendly", null);
         CloverSkills.endCue(ad.caster, "dial_armed", null);
      }
   }

   private static void tickDials() {
      if (!DIALS.isEmpty()) {
         for (CloverHeathCombat.ActiveDial ad : List.copyOf(DIALS)) {
            long now = ad.level.getGameTime();
            if (ad.caster != null && (!ad.caster.isAlive() || ad.caster.isRemoved())) {
               DIALS.remove(ad);
               endDialGroundCues(ad);
            } else if (now >= ad.dial.expiresAt) {
               DIALS.remove(ad);
               endDialGroundCues(ad);
               if (ad.caster != null) {
                  CloverSkills.cue(
                     ad.caster,
                     "dial_expire",
                     null,
                     new SkillCue(10, ad.dial.pos, ad.yaw, false, Map.of("move", "heath_rime_dial", "fixed", "true", "fixedYaw", "true"))
                  );
                  CloverSkills.cue(
                     ad.caster,
                     "dial_friendly_expire",
                     null,
                     new SkillCue(
                        10,
                        ad.dial.pos,
                        ad.yaw,
                        false,
                        Map.of("move", "heath_rime_dial", "fixed", "true", "fixedYaw", "true", "friendly", "true", "visibility", "party")
                     )
                  );
               }
            } else {
               if (ad.caster != null) {
                  CloverStats.recordCombat(ad.caster);
               }

               if (now >= ad.dial.armAt) {
                  AABB box = new AABB(ad.dial.pos, ad.dial.pos).inflate(ad.dial.radius + 1.5, ad.dial.height + 1.0, ad.dial.radius + 1.5);
                  List<LivingEntity> nearby = ad.level
                     .getEntitiesOfClass(
                        LivingEntity.class,
                        box,
                        e -> e.isAlive()
                           && !e.isSpectator()
                           && (
                              ad.caster != null
                                 ? e == ad.caster || CloverLotusCombat.ally(ad.caster, e) || e instanceof Player pl && !Combat.canHarm(ad.caster, pl)
                                 : e.getStringUUID().equals(ad.dial.ownerId)
                           )
                     );
                  if (!ad.armedCueSent) {
                     ad.armedCueSent = true;
                     if (ad.caster != null) {
                        int life = (int)Math.max(1L, ad.dial.expiresAt - now);
                        CloverSkills.cue(
                           ad.caster,
                           "dial_armed",
                           null,
                           new SkillCue(life, ad.dial.pos, ad.yaw, false, Map.of("move", "heath_rime_dial", "fixed", "true", "fixedYaw", "true"))
                        );
                     }
                  }

                  if (!nearby.isEmpty()) {
                     List<HeathSkillRules.DialCandidate> cands = new ArrayList<>(nearby.size());
                     Map<String, LivingEntity> byId = new HashMap<>();

                     for (LivingEntity e : nearby) {
                        byId.put(e.getStringUUID(), e);
                        cands.add(new HeathSkillRules.DialCandidate(e.getStringUUID(), ad.dial.side, true, e.position()));
                     }

                     for (String id : HeathSkillRules.claimDial(ad.dial, now, cands)) {
                        LivingEntity claimer = byId.get(id);
                        if (ad.caster != null) {
                           CloverSkills.cue(
                              ad.caster,
                              "dial_claim",
                              claimer,
                              new SkillCue(16, ad.dial.pos, ad.yaw, false, Map.of("move", "heath_rime_dial", "fixedYaw", "true"))
                           );
                           if (ad.dial.claimed.size() >= ad.dial.claims) {
                              CloverSkills.cue(
                                 ad.caster,
                                 "dial_claim_end",
                                 claimer,
                                 new SkillCue(16, ad.dial.pos, ad.yaw, false, Map.of("move", "heath_rime_dial", "fixed", "true", "fixedYaw", "true"))
                              );
                           }

                           emitTreeAudio(ad.caster, "heath_rime_dial", "dial_claim", claimer, ad.dial.pos, ad.yaw, false);
                           giveCoat(ad.caster, claimer, ad.dial.coat, ad.yaw);
                        }
                     }

                     if (ad.dial.claimed.size() >= ad.dial.claims) {
                        DIALS.remove(ad);
                        endDialGroundCues(ad);
                     }
                  }
               }
            }
         }
      }
   }

   private static void tickHeelPrints(LivingEntity e, CloverHeathCombat.State s, long t) {
      if (s.tree.heelPrints == null) {
         s.retreatMul = 1.0;
      } else if (!e.isSprinting() && t < s.tree.heelPrints.until()) {
         Vec3 victimPos = null;
         if (e.level() instanceof ServerLevel level) {
            try {
               Entity victim = level.getEntity(UUID.fromString(s.tree.heelPrints.victimId()));
               if (victim != null && victim.level() == level) {
                  victimPos = victim.position();
               }
            } catch (IllegalArgumentException var18) {
            }
         }

         double dx = s.hasPrev ? e.getX() - s.prevX : e.getX() - e.xo;
         double dz = s.hasPrev ? e.getZ() - s.prevZ : e.getZ() - e.zo;
         double moved = Math.hypot(dx, dz);
         boolean recentNonWalk = t - s.lastDodgeTick <= 1L || t - s.lastKnockbackTick <= 1L;
         if (e.onGround() && !recentNonWalk && moved > 1.0E-4) {
            double mul = HeathSkillRules.heelPrintsFactor(t, e.position(), victimPos, dx, dz, false, s.tree);
            s.retreatMul = mul;
            if (mul > 1.0 && t >= s.tree.heelFxAt && e instanceof ServerPlayer sp) {
               double floorY = surface(e.level(), e.getX(), e.getZ(), e.getY() + 0.5);
               if (Double.isFinite(floorY) && Math.abs(floorY - e.getY()) <= 0.6) {
                  float moveYaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
                  CloverSkills.cue(
                     sp,
                     "heel_prints",
                     null,
                     new SkillCue(
                        26,
                        new Vec3(e.getX(), floorY, e.getZ()),
                        moveYaw,
                        false,
                        Map.of("move", "heath_heavenly_ice_fang", "fixed", "true", "fixedYaw", "true")
                     )
                  );
                  s.tree.heelFxAt = t + 8L;
               }
            }
         } else {
            s.retreatMul = 1.0;
         }
      } else {
         s.tree.heelPrints = null;
         s.retreatMul = 1.0;
      }
   }

   static void tick() {
      for (CloverHeathCombat.State s : List.copyOf(STATES.values())) {
         LivingEntity e = s.owner;
         long t = now(e);
         if (e.isAlive() && !e.isRemoved()) {
            boolean dropped = e instanceof Player && !holds(e);
            if (e instanceof ServerPlayer sp) {
               SkillBuild cur = CloverSkills.of(sp);
               if (!cur.equals(s.lastBuild)) {
                  List<HeathSkillRules.RimeDial> rawDials = new ArrayList<>(DIALS.size());

                  for (CloverHeathCombat.ActiveDial ad : DIALS) {
                     rawDials.add(ad.dial);
                  }

                  List<HeathSkillRules.FighterState> allTrees = new ArrayList<>(STATES.size());
                  Map<CloverHeathCombat.State, HeathSkillRules.RimeCoat> coats = new HashMap<>();

                  for (CloverHeathCombat.State st : STATES.values()) {
                     allTrees.add(st.tree);
                     if (st.tree.rimeCoat != null) {
                        coats.put(st, st.tree.rimeCoat);
                     }
                  }

                  List<HeathSkillRules.RimeDial> removed = HeathSkillRules.onRespec(cur, sp.getStringUUID(), s.tree, rawDials, allTrees);
                  coats.forEach((stx, coatx) -> {
                     if (stx.tree.rimeCoat == null) {
                        endCoatCues(findPlayer(stx.owner, coatx.ownerId), stx.owner);
                     }
                  });
                  if (!cur.active("rime_burst")) {
                     BURSTS.removeIf(b -> b.owner() == sp);
                  }

                  if (!removed.isEmpty()) {
                     Set<HeathSkillRules.RimeDial> removedSet = new HashSet<>(removed);
                     DIALS.removeIf(ad -> {
                        if (removedSet.contains(ad.dial)) {
                           endDialGroundCues(ad);
                           return true;
                        } else {
                           return false;
                        }
                     });
                  }

                  if (!cur.active("rime_dial")) {
                     for (CloverHeathCombat.Cast c : List.copyOf(s.casts)) {
                        if (c.id.equals("heath_rime_dial") && !c.cancelled && t - c.start < c.page.commit()) {
                           cancel(c);
                        }
                     }
                  }

                  s.lastBuild = cur;
               }
            }

            if (s.guarding && (dropped || disabled(e) || HitStun.isStunned(e))) {
               endGuard(s);
            }

            if (s.guarding) {
               HitStun.guard(e, t + 2L);
            }

            if (s.frostEnd > 0L && t >= s.frostEnd) {
               s.frost = 0;
               s.frostEnd = 0L;
               s.frostDuration = CloverHeathKit.DATA.rime().ticks();
            }

            s.tree.expireAt(t);
            HeathSkillRules.RimeCoat coat = s.tree.rimeCoat;
            if (coat != null && t >= coat.until) {
               ServerPlayer coatOwner = findPlayer(e, coat.ownerId);
               HeathSkillRules.CoatEnd end = HeathSkillRules.expireCoat(s.tree, coatOwner == null ? null : CloverSkills.of(coatOwner), t);
               endCoatCues(coatOwner, e);
               if (coatOwner != null) {
                  CloverSkills.cue(
                     coatOwner, "brace_expire", e, new SkillCue(18, e.position(), e.getYRot(), false, Map.of("move", "heath_rime_dial", "fixedYaw", "true"))
                  );
                  if (end == HeathSkillRules.CoatEnd.EXPIRE_BURST) {
                     queueBurst(coatOwner, e);
                  }
               }
            }

            tickHeelPrints(e, s, t);
            if (s.frozenBy != null && t >= s.frozenEnd) {
               thaw(s, t);
            }

            if (t >= s.thawEnd) {
               s.thawEnd = 0L;
            }

            if (t >= s.stunEnd) {
               s.stunEnd = 0L;
            }

            if (s.lift != null) {
               advanceLift(s, t);
            }

            for (CloverHeathCombat.Cast cx : List.copyOf(s.casts)) {
               int age = (int)(t - cx.start);
               if (dropped && age < cx.page.commit()) {
                  cancel(cx);
               }

               if (!cx.cancelled && age <= cx.page.end()) {
                  advance(cx, age);
               } else {
                  s.casts.remove(cx);
                  WALLS.remove(cx);
                  if (e instanceof ServerPlayer spx) {
                     CloverSkills.endCast(spx, CloverSkills.castId(cx.start));
                  }
               }
            }

            sync(s);
            s.prevX = e.getX();
            s.prevY = e.getY();
            s.prevZ = e.getZ();
            s.hasPrev = true;
            s.cooldowns.values().removeIf(v -> v <= t);
            if (s.casts.isEmpty()
               && s.cooldowns.isEmpty()
               && !s.guarding
               && t >= Math.max(s.busy, s.dodgeReady)
               && s.tree.isIdle()
               && !ownsDialOrCoat(e)
               && CloverHeathStatus.NONE.equals(CloverHeathStatus.of(e))) {
               STATES.remove(e);
            }
         } else {
            if (e.isDeadOrDying()) {
               death(e);
            }

            forget(e);
         }
      }

      for (CloverHeathCombat.Cast cx : List.copyOf(LINGERING)) {
         int agex = (int)(now(cx.state.owner) - cx.start);
         if (agex > cx.page.end()) {
            LINGERING.remove(cx);
            WALLS.remove(cx);
         } else {
            advance(cx, agex);
         }
      }

      tickDials();
      tickBursts();
   }

   private static void advance(CloverHeathCombat.Cast c, int age) {
      if (age > c.lastAge) {
         CloverStats.recordSpell(c.state.owner);
         c.lastAge = age;
         LivingEntity owner = c.state.owner;
         if (c.id.equals("heath_ground_freeze")) {
            Vec3 foot = new Vec3(owner.getX(), CloverCastService.ground(owner.level(), owner.position()), owner.getZ());
            if (age <= c.page.beat("release")) {
               Vec3 shift = foot.subtract(c.origin);
               if (shift.lengthSqr() > 1.0E-8) {
                  c.aim = c.aim.add(shift);
                  c.origin = foot;
                  c.ground = foot.y;
               }

               if (age == c.page.beat("release")) {
                  c.emit("plant", -1, null, c.aim, c.ground);
               }
            }

            long now = now(owner);
            double dx = c.state.hasPrev ? owner.getX() - c.state.prevX : owner.getX() - owner.xo;
            double dz = c.state.hasPrev ? owner.getZ() - c.state.prevZ : owner.getZ() - owner.zo;
            boolean recentNonWalk = now - c.state.lastDodgeTick <= 1L || now - c.state.lastKnockbackTick <= 1L;
            if (owner instanceof ServerPlayer sp
               && owner.onGround()
               && !owner.isSprinting()
               && !recentNonWalk
               && Math.hypot(dx, dz) > 1.0E-4
               && HeathSkillRules.heldStampFactor(c.build, "heath_ground_freeze", age, 0.0) > 0.0
               && now >= Math.max(c.start, c.tree.nextStrideFx)) {
               double floorY = surface(owner.level(), foot.x, foot.z, foot.y + 0.5);
               if (Double.isFinite(floorY) && Math.abs(floorY - foot.y) <= 0.6) {
                  float moveYaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
                  CloverSkills.cue(
                     sp,
                     "held_stamp",
                     null,
                     new SkillCue(
                        22, new Vec3(foot.x, floorY, foot.z), moveYaw, false, Map.of("move", "heath_ground_freeze", "fixed", "true", "fixedYaw", "true")
                     )
                  );
                  c.tree.nextStrideFx = now + 6L;
               }
            }
         }

         if (c.id.equals("heath_heavenly_ice_fang")) {
            steerFang(c, age);
         }

         if (c.id.equals("heath_ice_funeral")) {
            funeral(c, age);
         } else if (c.id.equals("heath_rime_dial")) {
            if (age == c.page.commit()) {
               c.emit("release", -1, null, c.aim, 0.0);
               commitDial(c);
            }
         } else {
            if (age == c.page.commit()) {
               if (c.id.equals("heath_ice_block")) {
                  c.launchOrigin = owner.position();
               }

               c.emit("release", -1, null, c.aim, 0.0);
            }

            area(c, age);
         }
      }
   }

   static void death(LivingEntity owner) {
      CloverHeathCombat.State s = STATES.get(owner);
      if (s != null) {
         long t = now(owner);
         s.casts.removeIf(c -> {
            if (!c.cancelled && t - c.start >= c.page.commit() && (!c.id.equals("heath_ice_funeral") || c.released)) {
               LINGERING.add(c);
               return true;
            } else {
               return false;
            }
         });
      }
   }

   static void forget(LivingEntity e) {
      CloverHeathCombat.State s = STATES.remove(e);
      if (s != null) {
         if (s.tree.rimeCoat != null) {
            endCoatCues(findPlayer(e, s.tree.rimeCoat.ownerId), e);
         }

         BURSTS.removeIf(b -> b.owner() == e);
         if (s.frozenBy != null) {
            thaw(s, now(e));
         }

         endGuard(s);

         for (CloverHeathCombat.Cast c : s.casts) {
            WALLS.remove(c);
            if (!c.cancelled) {
               c.emit("cancel", -1, null, e.position(), 0.0);
            }

            if (e instanceof ServerPlayer sp) {
               CloverSkills.endCast(sp, CloverSkills.castId(c.start));
            }
         }

         String uid = e.getStringUUID();
         DIALS.removeIf(ad -> {
            if (uid.equals(ad.dial.ownerId)) {
               endDialGroundCues(ad);
               return true;
            } else {
               return false;
            }
         });

         for (CloverHeathCombat.State st : STATES.values()) {
            if (st.tree.rimeCoat != null && uid.equals(st.tree.rimeCoat.ownerId)) {
               st.tree.rimeCoat = null;
               if (e instanceof ServerPlayer sp) {
                  endCoatCues(sp, st.owner);
               }

               sync(st);
            }
         }

         speed(e, 1.0);
         e.setData(CloverAttachments.HEATH_STATUS, CloverHeathStatus.NONE);
      }
   }

   static void clear() {
      for (LivingEntity e : List.copyOf(STATES.keySet())) {
         forget(e);
      }

      LINGERING.clear();
      WALLS.clear();
      DIALS.clear();
      BURSTS.clear();
   }

   public static void clearCooldowns(ServerPlayer player) {
      CloverHeathCombat.State s = STATES.get(player);
      if (s != null) {
         for (String id : CloverHeathKit.PAGES) {
            s.cooldowns.remove(id);
         }

         s.dodgeReady = 0L;
      }

      for (String id : CloverHeathKit.PAGES) {
         player.getCooldowns().removeCooldown(BlockClover.id(id));
      }
   }

   public static void qaReset(ServerPlayer player, LivingEntity... others) {
      forget(player);

      for (LivingEntity e : others) {
         if (e != null) {
            forget(e);
         }
      }

      for (String id : CloverHeathKit.ALL_MOVES) {
         player.getCooldowns().removeCooldown(BlockClover.id(id));
      }

      for (String family : List.of(
         "heath_first_snow",
         "heath_measured_breath",
         "heath_clean_break",
         "heath_blue_needle",
         "heath_biting_rime",
         "heath_minute_glass",
         "heath_second_hand",
         "heath_cooled_nerves",
         "heath_cold_ledger",
         "heath_rime_dial"
      )) {
         CloverSkills.reduceCooldown(player, family, 1000000);
      }

      for (String kind : QA_CUE_KINDS) {
         CloverSkills.endCue(player, kind, null);
         CloverSkills.endCue(player, kind, player);

         for (LivingEntity ex : others) {
            if (ex != null) {
               CloverSkills.endCue(player, kind, ex);
            }
         }
      }
   }

   public static void qaSeedFrost(LivingEntity target, int stacks, int remainingTicks) {
      CloverHeathCombat.State s = state(target);
      long t = now(target);
      s.frost = Math.clamp((long)stacks, 0, CloverHeathKit.DATA.rime().max());
      s.frostDuration = Math.max(CloverHeathKit.DATA.rime().ticks(), remainingTicks);
      s.frostEnd = stacks > 0 && remainingTicks > 0 ? t + remainingTicks : 0L;
      s.frostTimerId = ++nextFrostTimerId;
      sync(s);
   }

   public static int qaDialLifetime(ServerPlayer owner) {
      String uid = owner.getStringUUID();

      for (CloverHeathCombat.ActiveDial ad : DIALS) {
         if (uid.equals(ad.dial.ownerId)) {
            return (int)(ad.dial.expiresAt - ad.dial.armAt);
         }
      }

      return -1;
   }

   public static double qaCoatPool(LivingEntity wearer) {
      CloverHeathCombat.State s = STATES.get(wearer);
      return s != null && s.tree.rimeCoat != null && now(wearer) < s.tree.rimeCoat.until ? s.tree.rimeCoat.pool : -1.0;
   }

   public static long qaCoatLeft(LivingEntity wearer) {
      CloverHeathCombat.State s = STATES.get(wearer);
      return s != null && s.tree.rimeCoat != null ? Math.max(0L, s.tree.rimeCoat.until - now(wearer)) : 0L;
   }

   public static long qaFangStart(LivingEntity caster) {
      return qaCastStart(caster, "heath_heavenly_ice_fang");
   }

   public static long qaCastStart(LivingEntity caster, String id) {
      CloverHeathCombat.State s = STATES.get(caster);
      if (s == null) {
         return -1L;
      } else {
         for (int i = s.casts.size() - 1; i >= 0; i--) {
            CloverHeathCombat.Cast c = s.casts.get(i);
            if (!c.cancelled && id.equals(c.id)) {
               return c.start;
            }
         }

         return -1L;
      }
   }

   @Nullable
   public static Vec3 qaFangAim(LivingEntity caster) {
      CloverHeathCombat.State s = STATES.get(caster);
      if (s == null) {
         return null;
      } else {
         for (int i = s.casts.size() - 1; i >= 0; i--) {
            CloverHeathCombat.Cast c = s.casts.get(i);
            if (!c.cancelled && "heath_heavenly_ice_fang".equals(c.id)) {
               return c.aim;
            }
         }

         return null;
      }
   }

   public static boolean qaFangHit(LivingEntity caster, LivingEntity target) {
      CloverHeathCombat.State s = STATES.get(caster);
      if (s != null && target != null) {
         for (int i = s.casts.size() - 1; i >= 0; i--) {
            CloverHeathCombat.Cast c = s.casts.get(i);
            if (!c.cancelled && "heath_heavenly_ice_fang".equals(c.id)) {
               return c.hits.containsKey(target);
            }
         }

         return false;
      } else {
         return false;
      }
   }

   public static int qaFrostStacks(LivingEntity target) {
      CloverHeathCombat.State s = STATES.get(target);
      return s != null && now(target) < s.frostEnd ? s.frost : 0;
   }

   static {
      registerSkillHooks();
   }

   private static final class ActiveDial {
      final HeathSkillRules.RimeDial dial;
      final ServerLevel level;
      @Nullable
      final ServerPlayer caster;
      final float yaw;
      boolean armedCueSent;

      ActiveDial(HeathSkillRules.RimeDial dial, ServerLevel level, @Nullable ServerPlayer caster, float yaw) {
         this.dial = dial;
         this.level = level;
         this.caster = caster;
         this.yaw = yaw;
      }
   }

   private static final class Cast {
      final CloverHeathCombat.State state;
      final String id;
      final CloverHeathKit.Page page;
      final long start;
      final SkillBuild build;
      final double paidMana;
      final HeathSkillRules.CastState tree = new HeathSkillRules.CastState();
      Vec3 origin;
      Vec3 aim;
      float yaw;
      double ground;
      Vec3 crosshair;
      LivingEntity on;
      long onSeen;
      boolean aimMoved;
      final Map<LivingEntity, Integer> hits = new HashMap<>();
      final Map<UUID, Integer> practiceHits = new HashMap<>();
      final Map<LivingEntity, CloverHeathCombat.Credit> credits = new HashMap<>();
      final List<CloverHeathCombat.Shot> shots = new ArrayList<>();
      final List<CloverHeathEventPayload> history = new ArrayList<>();
      Vec3 launchOrigin;
      double charge;
      boolean cancelled;
      boolean released;
      double[] pools;
      double poolMax;
      int open;
      int lastAge = -1;
      final Set<Object> met = new HashSet<>();
      final List<ClashContacts.WaveCut> cuts = new ArrayList<>();
      boolean[] gone;
      boolean cut;

      Cast(CloverHeathCombat.State s, String id, Vec3 raw, SkillBuild build, double paidMana) {
         this.state = s;
         this.id = id;
         this.page = CloverHeathKit.page(id);
         this.build = build == null ? SkillBuild.EMPTY : build;
         this.paidMana = paidMana;
         LivingEntity f = s.owner;
         this.start = CloverHeathCombat.now(f);
         double distance = Math.hypot(raw.x - f.getX(), raw.z - f.getZ());
         this.yaw = distance < 0.001 ? f.getYRot() : (float)Math.toDegrees(Math.atan2(f.getX() - raw.x, raw.z - f.getZ()));
         Vec3 along = CloverHeathGeometry.world(
            f.position(), this.yaw, new Vec3(0.0, 0.0, -Math.min(distance, this.page.range() > 0.0 ? this.page.range() : 16.0))
         );
         double y = raw.y;
         double enemyFeet = Double.NaN;
         LivingEntity under = CloverHeathCombat.fangOn(f, raw);
         if (under != null) {
            y = enemyFeet = under.getY();
         }

         this.crosshair = raw;
         this.on = under;
         this.onSeen = this.start;
         Vec3 point = id.equals("heath_heavenly_ice_fang")
            ? CloverHeathGeometry.fangAim(
               f.position(), f.getEyePosition(), raw, this.page.range(), enemyFeet, (x, z, from) -> CloverCastService.ground(f.level(), new Vec3(x, from, z))
            )
            : (id.equals("heath_rime_dial") ? raw : new Vec3(along.x, y, along.z));
         this.ground = id.equals("heath_rime_dial") ? raw.y : CloverCastService.ground(f.level(), point.add(0.0, 0.01, 0.0));
         this.origin = !id.equals("heath_ice_wall") && !id.equals("heath_ground_freeze") && !id.equals("heath_rime_dial")
            ? f.position()
            : new Vec3(f.getX(), CloverCastService.ground(f.level(), f.position()), f.getZ());
         this.aim = new Vec3(
            point.x,
            !id.equals("heath_ice_block") && !id.equals("heath_cage_of_infinite_hail") && !id.equals("heath_rime_dial") ? point.y : this.ground,
            point.z
         );
      }

      void emit(String event, int step, LivingEntity target, Vec3 pos, double value) {
         CloverHeathEventPayload packet = new CloverHeathEventPayload(
            this.state.owner.getId(),
            this.id,
            this.start,
            event,
            step,
            target == null ? -1 : target.getId(),
            this.launchOrigin == null ? this.origin : this.launchOrigin,
            pos,
            this.yaw,
            CloverHeathCombat.now(this.state.owner),
            value
         );
         this.history.add(packet);
         if (this.state.owner.isAlive() && !this.state.owner.isRemoved()) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(this.state.owner, packet, new CustomPacketPayload[0]);
         } else if (this.state.owner.level() instanceof ServerLevel level) {
            PacketDistributor.sendToPlayersTrackingChunk(level, ChunkPos.containing(BlockPos.containing(pos)), packet, new CustomPacketPayload[0]);
         }
      }
   }

   private static final class Credit {
      final LivingEntity actor;
      final long first;
      double damage;
      int quota = 1;
      int fired;

      Credit(LivingEntity actor, long first) {
         this.actor = actor;
         this.first = first;
      }
   }

   private record Crossing(CloverHeathCombat.Cast wall, double at, int pane) {
   }

   private record PendingBurst(ServerPlayer owner, Vec3 pos, long fireAt, HeathSkillRules.BurstSpec spec) {
   }

   private static final class Shot {
      final int index;
      final LivingEntity target;
      final double launch;
      final double impact;
      Vec3 tip;
      ClashIndex.Piece piece;

      Shot(int index, LivingEntity target) {
         this.index = index;
         this.target = target;
         CloverHeathGeometry.Counter rules = CloverHeathGeometry.DATA.counter();
         this.launch = rules.release() + index * rules.stagger();
         this.impact = this.launch + rules.flight();
      }
   }

   private static final class State {
      final LivingEntity owner;
      final List<CloverHeathCombat.Cast> casts = new ArrayList<>();
      final Map<String, Long> cooldowns = new HashMap<>();
      final HeathSkillRules.FighterState tree = new HeathSkillRules.FighterState();
      SkillBuild lastBuild = SkillBuild.EMPTY;
      int frost;
      int frostDuration = CloverHeathKit.DATA.rime().ticks();
      long frostTimerId;
      long frostEnd;
      long thawEnd;
      long frozenEnd;
      long stunEnd;
      long busy;
      long sharedUntil;
      long dodgeReady;
      long lastPress = -4611686018427387904L;
      boolean guarding;
      Vec3 plant;
      Vec3 liftStart;
      CloverHeathCombat.Cast frozenBy;
      CloverHeathCombat.Cast lift;
      double retreatMul = 1.0;
      double prevX;
      double prevY;
      double prevZ;
      boolean hasPrev;
      long lastDodgeTick = -4611686018427387904L;
      long lastKnockbackTick = -4611686018427387904L;
      long lastGuardedBlows;

      State(LivingEntity owner) {
         this.owner = owner;
         this.prevX = owner.getX();
         this.prevY = owner.getY();
         this.prevZ = owner.getZ();
         this.hasPrev = true;
      }
   }
}
