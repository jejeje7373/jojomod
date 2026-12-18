package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.aim.SpellClip;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.magic.SekkeSkillRules;
import com.blockclover.network.CastAimPayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CastTrackingPayload;
import com.blockclover.network.CloverSekkeEventPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCue;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.function.Supplier;
import net.minecraft.core.Holder.Reference;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class CloverSekkeCombat {
   static final ResourceKey<DamageType> VENOM = ResourceKey.create(Registries.DAMAGE_TYPE, BlockClover.id("sekke_venom"));
   private static final Identifier SPEED = BlockClover.id("sekke_movement");
   private static final Identifier BRASS_SOLES_SPEED = BlockClover.id("sekke_brass_soles");
   private static final List<SekkeCast> CASTS = new ArrayList<>();
   private static final Map<LivingEntity, CloverSekkeCombat.State> ACTORS = new HashMap<>();

   private CloverSekkeCombat() {
   }

   private static CloverSekkeCombat.State state(LivingEntity e) {
      return ACTORS.computeIfAbsent(e, k -> {
         CloverSekkeCombat.State s = new CloverSekkeCombat.State();
         s.prevX = k.getX();
         s.prevZ = k.getZ();
         return s;
      });
   }

   private static long now(LivingEntity e) {
      return e.level().getGameTime();
   }

   public static List<CloverSekkeEventPayload> outcomes(LivingEntity owner, long start) {
      for (SekkeCast c : CASTS) {
         if (c.owner == owner && c.start == start) {
            return List.copyOf(c.outcomes);
         }
      }

      return List.of();
   }

   public static void start(LivingEntity owner, CastStartPayload opening, Supplier<Vec3> aim, int end) {
      CloverSekkeCombat.State s = ACTORS.get(owner);
      if (s != null && s.hands != null) {
         if (canCancelWhip(owner)) {
            stop(s.hands, false);
         }

         s.hands = null;
      }

      if (CloverSekkeKit.isPage(opening.moveId())) {
         SekkeCast cast = new SekkeCast(owner, opening, aim, end);
         CASTS.add(cast);
         s = state(owner);
         s.hands = cast;
         cast.tick();
         update(owner, s);
      }
   }

   public static boolean canCancelWhip(LivingEntity e) {
      CloverSekkeCombat.State s = ACTORS.get(e);
      return s != null && s.hands != null && s.hands.page.cancelWindow(s.hands.age()) && !s.hands.stopped;
   }

   public static boolean busy(LivingEntity e) {
      CloverSekkeCombat.State s = ACTORS.get(e);
      return s != null && s.hands != null && !s.hands.stopped && s.hands.age() < busyTo(s.hands);
   }

   private static int busyTo(SekkeCast c) {
      if (c.page.ride() != null) {
         return c.landed ? 0 : c.page.busyTo() + c.extra;
      } else {
         return c.page.busyTo();
      }
   }

   public static long readyAt(LivingEntity owner) {
      CloverSekkeCombat.State s = ACTORS.get(owner);
      return s != null && s.hands != null && !s.hands.stopped ? s.hands.start + busyTo(s.hands) : Long.MIN_VALUE;
   }

   public static void input(ServerPlayer p, long start, String action) {
      CloverSekkeCombat.State state = ACTORS.get(p);
      if (state != null && state.hands != null && state.hands.start == start) {
         SekkeCast cast = state.hands;
         if (action.equals("release") && cast.page.ride() != null) {
            cast.releaseAt = Math.min(cast.releaseAt, cast.age());
         } else if (action.equals("sprint") && canCancelWhip(p)) {
            settle(p);
            stop(cast, false);
         }
      }
   }

   public static void settle(LivingEntity owner) {
      for (SekkeCast c : List.copyOf(CASTS)) {
         if (c.owner == owner && owner.level() == c.level && owner.isAlive()) {
            c.tick();
         }
      }
   }

   public static boolean interrupt(LivingEntity owner, long start) {
      CloverSekkeCombat.State s = ACTORS.get(owner);
      if (s != null && s.hands != null && s.hands.start == start) {
         SekkeCast c = s.hands;
         settle(owner);
         if (c.age() < c.page.commit() || !c.page.move().equals("sekke_mana_blast") && !c.page.move().equals("sekke_poison_lizard")) {
            if (!c.stopped && c.age() < busyTo(c)) {
               stop(c, c.age() < c.page.commit());
               return true;
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static void stop(SekkeCast c, boolean early) {
      if (!c.stopped) {
         c.stopped = true;
         if (c.ward > 0.0) {
            c.ward = 0.0;
            c.wardClosed = true;
            c.emit("ward_break", 0, c.feet, Vec3.ZERO, null);
         }

         if (c.page.ride() != null && c.feet != null) {
            c.endRide();
         }

         c.clearLizardWarning();
         c.emit("cast_stop", 0, c.owner.position(), Vec3.ZERO, null);
         CloverCastService.dropSekke(c.owner, c.start, early);
         CloverSekkeCombat.State s = ACTORS.get(c.owner);
         if (s != null) {
            if (s.hands == c) {
               s.hands = null;
            }

            if (s.ward == c) {
               s.ward = null;
            }

            update(c.owner, s);
         }
      }
   }

   static void releaseRecovery(SekkeCast cast) {
      CloverCastService.releaseSekkeRecovery(cast.owner, cast.start);
   }

   static boolean isNickPrimed(LivingEntity target, LivingEntity owner, long now) {
      CloverSekkeCombat.State ts = ACTORS.get(target);
      if (ts == null) {
         return false;
      } else {
         SekkeVenom v = ts.poisons.get(owner);
         return v != null && v.activeStacks(now) > 0 ? ts.nickCharges.getOrDefault(owner, 0) > 0 : false;
      }
   }

   static void consumeNick(LivingEntity target, LivingEntity owner) {
      CloverSekkeCombat.State ts = ACTORS.get(target);
      if (ts != null) {
         int cur = ts.nickCharges.getOrDefault(owner, 0);
         if (cur <= 1) {
            ts.nickCharges.remove(owner);
         } else {
            ts.nickCharges.put(owner, cur - 1);
         }

         update(target, ts);
      }
   }

   static void armTurnedCuff(LivingEntity owner, long now, int windowTicks, double reduceHp) {
      if (windowTicks > 0 && !(reduceHp <= 0.0) && owner.isAlive()) {
         CloverSekkeCombat.State s = state(owner);
         s.turnedCuff = new SekkeSkillRules.WardTimer(now, now + windowTicks, windowTicks, reduceHp);
         if (owner instanceof ServerPlayer player) {
            CloverSkills.endCue(player, "cuff_ready", player);
            CloverSkills.cue(
               player,
               "cuff_ready",
               player,
               new SkillCue(
                  windowTicks, player.position(), player.getYRot(), false, Map.of("sound", "sekke_st_cuff_arm", "soundGain", "0.56", "soundHeight", "1.05")
               )
            );
         }

         update(owner, s);
      }
   }

   static void armBrassSoles(LivingEntity owner, long now, SkillBuild build) {
      if (SekkeSkillRules.has(build, "sekke_brass_soles", "brass_soles")) {
         CloverSekkeCombat.State s = state(owner);
         s.brassSoles.arm(now, build);
         if (owner instanceof ServerPlayer player) {
            CloverSkills.cue(
               player,
               "brass_soles",
               player,
               new SkillCue(
                  s.brassSoles.duration,
                  player.position(),
                  player.getYRot(),
                  false,
                  Map.of("sound", "sekke_st_brass_soles", "soundGain", "0.44", "soundHeight", "0.18", "soundDelay", "1")
               )
            );
         }

         update(owner, s);
      }
   }

   static void tryStartBrassRecoil(SekkeCast cast, Vec3 forwardDir) {
      if (cast.owner instanceof ServerPlayer player) {
         if (player.onGround()) {
            if (SekkeSkillRules.has(cast.castBuild, "sekke_brass_recoil", "brass_recoil")) {
               CloverSekkeCombat.State s = state(player);
               double dx = 0.0;
               double dz = 0.0;
               Input in = player.getLastClientInput();
               int fwd = (in.forward() ? 1 : 0) - (in.backward() ? 1 : 0);
               int strafe = (in.left() ? 1 : 0) - (in.right() ? 1 : 0);
               if (fwd != 0 || strafe != 0) {
                  double yawRad = Math.toRadians(player.getYRot());
                  double fx = -Math.sin(yawRad);
                  double fz = Math.cos(yawRad);
                  double lz = -fx;
                  dx = fx * fwd + fz * strafe;
                  dz = fz * fwd + lz * strafe;
               }

               if (Math.hypot(dx, dz) < 0.015) {
                  dx = player.getX() - s.prevX;
                  dz = player.getZ() - s.prevZ;
               }

               if (Math.hypot(dx, dz) < 0.015) {
                  dx = s.lastStepDx;
                  dz = s.lastStepDz;
               }

               if (Math.hypot(dx, dz) < 0.015) {
                  Vec3 vel = player.getDeltaMovement();
                  dx = vel.x;
                  dz = vel.z;
               }

               double len = Math.hypot(dx, dz);
               double mx = len > 1.0E-4 ? dx / len : 0.0;
               double mz = len > 1.0E-4 ? dz / len : 0.0;
               long now = now(player);
               SekkeSkillRules.RecoilState recoil = SekkeSkillRules.tryStartBrassRecoil(
                  cast.castBuild,
                  cast.castId,
                  now,
                  player.getX(),
                  player.getZ(),
                  forwardDir.x,
                  forwardDir.z,
                  mx,
                  mz,
                  (x, z) -> recoilGround(cast.level, player, x, z) != null
               );
               if (recoil != null) {
                  s.recoil = recoil;
                  s.recoilCast = cast;
                  s.lastRecoilTick = now;
                  float shotYaw = (float)Math.toDegrees(Math.atan2(-forwardDir.x, forwardDir.z));
                  CloverSkills.cue(
                     player,
                     "brass_recoil",
                     player,
                     new SkillCue(
                        16,
                        player.position(),
                        shotYaw,
                        false,
                        Map.ofEntries(
                           Map.entry("fixed", "true"),
                           Map.entry("fixedYaw", "true"),
                           Map.entry("castId", String.valueOf(cast.castId)),
                           Map.entry("dirX", String.valueOf(recoil.dx)),
                           Map.entry("dirZ", String.valueOf(recoil.dz)),
                           Map.entry("total", String.valueOf(recoil.total)),
                           Map.entry("sound", "sekke_st_recoil_step"),
                           Map.entry("soundGain", "0.62"),
                           Map.entry("soundHeight", "0.15"),
                           Map.entry("soundDelay", "3")
                        )
                     )
                  );
                  cast.emit("recoil", 0, player.position(), new Vec3(recoil.dx, 0.0, recoil.dz), null);
               }
            }
         }
      }
   }

   @Nullable
   private static Vec3 recoilGround(ServerLevel level, LivingEntity actor, double x, double z) {
      if (!actor.onGround()) {
         return null;
      } else {
         Vec3 probe = new Vec3(x, actor.getY() + 0.45, z);
         Vec3 floor = LotusCart.ground(level, probe, 1.05, actor.getBbWidth() * 0.45, actor.getBbHeight());
         if (floor != null && !(Math.abs(floor.y - actor.getY()) > 0.65)) {
            AABB shifted = actor.getBoundingBox().move(floor.x - actor.getX(), floor.y - actor.getY() + 0.02, floor.z - actor.getZ());
            return !level.noCollision(actor, shifted) ? null : floor;
         } else {
            return null;
         }
      }
   }

   static int venomStacks(LivingEntity target, LivingEntity owner, long now) {
      CloverSekkeCombat.State ts = ACTORS.get(target);
      SekkeVenom v = ts == null ? null : ts.poisons.get(owner);
      return v == null ? 0 : v.activeStacks(now);
   }

   static void loadBronzeRetort(LivingEntity owner, int castId, long now) {
      CloverSekkeCombat.State s = ACTORS.get(owner);
      if (s != null) {
         s.retort.load(castId, now);
      }
   }

   static double retortLoadedFor(LivingEntity owner, int castId) {
      CloverSekkeCombat.State s = ACTORS.get(owner);
      return s == null ? 0.0 : s.retort.loadedFor(castId);
   }

   static void payBronzeRetort(LivingEntity owner, int castId) {
      CloverSekkeCombat.State s = ACTORS.get(owner);
      if (s != null && s.retort.pay(castId) > 0.0) {
         s.retort.clear();
      }
   }

   static void onBlastKill(SekkeCast cast, LivingEntity target) {
      if (cast.owner instanceof ServerPlayer player && player.isAlive()) {
         boolean helper = target instanceof OwnableEntity pet && pet.getOwner() != null;
         int lockout = SekkeSkillRules.endlessNeedlesLockout(cast.castBuild, true, helper, CloverSkills.onCooldown(player, "sekke_endless_needles"));
         if (lockout > 0) {
            CloverSkills.startCooldown(player, "sekke_endless_needles", lockout);
            player.getCooldowns().removeCooldown(BlockClover.id("sekke_mana_blast"));
            Vec3 from = target.position();
            CloverSkills.cue(
               player,
               "endless_needles",
               player,
               new SkillCue(
                  12,
                  player.position(),
                  player.getYRot(),
                  false,
                  Map.of(
                     "fixed",
                     "true",
                     "fromX",
                     String.valueOf(from.x),
                     "fromY",
                     String.valueOf(from.y),
                     "fromZ",
                     String.valueOf(from.z),
                     "sound",
                     "sekke_st_mana_chime",
                     "soundGain",
                     "0.52",
                     "soundDelay",
                     "2"
                  )
               )
            );
         }
      }
   }

   static void refundMana(ServerPlayer player, double amount, String reason, Vec3 fromPos) {
      if (!(amount <= 0.0) && player.isAlive()) {
         double max = CloverMana.max(player);
         double cur = CloverMana.current(player);
         if (cur < 0.0) {
            cur = max;
         }

         CloverMana.set(player, Math.min(max, cur + amount));
         CloverSkills.cue(
            player,
            reason,
            player,
            new SkillCue(
               11,
               player.position(),
               player.getYRot(),
               false,
               Map.of("fixed", "true", "fromX", String.valueOf(fromPos.x), "fromY", String.valueOf(fromPos.y), "fromZ", String.valueOf(fromPos.z))
            )
         );
         CloverSkills.cue(
            player,
            "sekke_mana_chime",
            player,
            new SkillCue(4, player.position(), 0.0F, true, Map.of("sound", "sekke_st_mana_chime", "soundGain", "0.52", "soundDelay", "2"))
         );
      }
   }

   static void bite(SekkeCast c, LivingEntity target) {
      long now = now(target);
      CloverSekkeCombat.State existingTargetState = ACTORS.get(target);
      SekkeVenom existingVenom = existingTargetState != null ? existingTargetState.poisons.get(c.owner) : null;
      int prevStacks = existingVenom != null ? existingVenom.activeStacks(now) : 0;
      CloverSekkeKit.Venom rules = c.page.venom();
      double power = CloverMagnaCombat.power(c.owner);
      int slowRem = ordinarySlowRemaining(c.owner);
      SekkeSkillRules.LizardBiteOutcome out = SekkeSkillRules.evaluateLizardBite(c.castBuild, c.page.hit().damage() * power, rules.ticks(), prevStacks, slowRem);
      boolean targetAlive = target.isAlive();
      if (targetAlive) {
         CloverSekkeCombat.State targetState = state(target);
         SekkeVenom p = targetState.poisons.computeIfAbsent(c.owner, ignored -> new SekkeVenom());
         p.bite(now, power, rules, out.venomDurationTicks());
         if (out.nickChargesPrimed() > 0) {
            targetState.nickCharges.put(c.owner, out.nickChargesPrimed());
         }

         update(target, targetState);
      }

      if (c.owner instanceof ServerPlayer player) {
         if (out.surgeHp() > 0.0) {
            Vec3 dir = c.direction != null ? c.direction : target.position().subtract(player.position());
            double len = Math.hypot(dir.x, dir.z);
            CloverSkills.cue(
               player,
               "venom_surge",
               target,
               new SkillCue(
                  10,
                  target.position(),
                  0.0F,
                  false,
                  Map.of(
                     "fixed",
                     "true",
                     "dirX",
                     String.valueOf(len > 1.0E-6 ? dir.x / len : 0.0),
                     "dirZ",
                     String.valueOf(len > 1.0E-6 ? dir.z / len : -1.0),
                     "sound",
                     "sekke/sekke_u_lizard_venom",
                     "soundGain",
                     "0.58",
                     "soundHeight",
                     "1.0"
                  )
               )
            );
         }

         if (targetAlive && out.patientExtensionTicks() > 0) {
            CloverSkills.cue(
               player,
               "patient_fang",
               target,
               new SkillCue(
                  6, target.position(), 0.0F, false, Map.of("sound", "sekke_st_patient_simmer", "soundGain", "0.46", "soundHeight", "0.85", "soundDelay", "2")
               )
            );
         }

         if (targetAlive && out.armedHeelGlove()) {
            CloverSekkeCombat.State os = state(player);
            os.heelGloves
               .put(target.getUUID(), new SekkeSkillRules.WardTimer(now, now + out.heelGloveWindowTicks(), out.heelGloveWindowTicks(), out.heelGloveReduceHp()));
            syncGloveCue(player, os, now, true);
            update(player, os);
         }

         if (!c.lizardQuickScalesResolved && out.quickScalesRefund() > 0.0) {
            c.lizardQuickScalesResolved = true;
            refundMana(player, out.quickScalesRefund(), "quick_scales", target.position());
         }

         if (!c.lizardShedResolved && out.slowTrimmedTicks() > 0) {
            c.lizardShedResolved = true;
            trimOrdinarySlow(player, c.castBuild);
            double yawRad = Math.toRadians(player.getYRot());
            double fx = -Math.sin(yawRad);
            double fz = Math.cos(yawRad);
            CloverSkills.cue(
               player,
               "shedding_brass",
               player,
               new SkillCue(
                  14,
                  player.position(),
                  player.getYRot(),
                  false,
                  Map.ofEntries(
                     Map.entry("fixed", "true"),
                     Map.entry("fixedYaw", "true"),
                     Map.entry("dirX", String.valueOf(fx)),
                     Map.entry("dirZ", String.valueOf(fz)),
                     Map.entry("sound", "sekke_st_shed_hiss"),
                     Map.entry("soundGain", "0.58"),
                     Map.entry("soundHeight", "0.65"),
                     Map.entry("sound2", "sekke_st_shed_flake"),
                     Map.entry("sound2Gain", "0.62"),
                     Map.entry("sound2Height", "0.55"),
                     Map.entry("sound2Delay", "1")
                  )
               )
            );
         }
      }
   }

   private static int ordinarySlowRemaining(LivingEntity entity) {
      int best = 0;
      MobEffectInstance slow = entity.getEffect(MobEffects.SLOWNESS);
      if (slow != null && !slow.isInfiniteDuration()) {
         best = Math.max(best, slow.getDuration());
      }

      best = Math.max(best, CloverMagnaCombat.ordinarySlowRemaining(entity));
      best = Math.max(best, CloverMimosaCombat.ordinarySlowRemaining(entity));
      best = Math.max(best, CloverLotusCombat.ordinarySlowRemaining(entity));
      best = Math.max(best, CloverNoelleCombat.ordinarySlowRemaining(entity));
      best = Math.max(best, CloverLuckCombat.ordinarySlowRemaining(entity));
      return Math.max(best, CloverRevchiCombat.ordinarySlowRemaining(entity));
   }

   private static void trimOrdinarySlow(LivingEntity entity, @Nullable SkillBuild build) {
      MobEffectInstance slow = entity.getEffect(MobEffects.SLOWNESS);
      if (slow != null && !slow.isInfiniteDuration()) {
         SekkeSkillRules.SlowTrim trim = SekkeSkillRules.trimSlowTicks(slow.getDuration(), build);
         if (trim.trimmed() > 0) {
            entity.removeEffect(MobEffects.SLOWNESS);
            if (trim.nextRemaining() > 0) {
               entity.addEffect(
                  new MobEffectInstance(MobEffects.SLOWNESS, trim.nextRemaining(), slow.getAmplifier(), slow.isAmbient(), slow.isVisible(), slow.showIcon())
               );
            }
         }
      }

      int magnaRem = CloverMagnaCombat.ordinarySlowRemaining(entity);
      if (magnaRem > 0) {
         CloverMagnaCombat.trimOrdinarySlow(entity, SekkeSkillRules.trimSlowTicks(magnaRem, build).trimmed());
      }

      int mimosaRem = CloverMimosaCombat.ordinarySlowRemaining(entity);
      if (mimosaRem > 0) {
         CloverMimosaCombat.trimOrdinarySlow(entity, SekkeSkillRules.trimSlowTicks(mimosaRem, build).trimmed());
      }

      int lotusRem = CloverLotusCombat.ordinarySlowRemaining(entity);
      if (lotusRem > 0) {
         CloverLotusCombat.trimOrdinarySlow(entity, SekkeSkillRules.trimSlowTicks(lotusRem, build).trimmed());
      }

      int noelleRem = CloverNoelleCombat.ordinarySlowRemaining(entity);
      if (noelleRem > 0) {
         CloverNoelleCombat.trimOrdinarySlow(entity, SekkeSkillRules.trimSlowTicks(noelleRem, build).trimmed());
      }

      int luckRem = CloverLuckCombat.ordinarySlowRemaining(entity);
      if (luckRem > 0) {
         CloverLuckCombat.trimOrdinarySlow(entity, SekkeSkillRules.trimSlowTicks(luckRem, build).trimmed());
      }

      int revchiRem = CloverRevchiCombat.ordinarySlowRemaining(entity);
      if (revchiRem > 0) {
         CloverRevchiCombat.trimOrdinarySlow(entity, SekkeSkillRules.trimSlowTicks(revchiRem, build).trimmed());
      }
   }

   private static void syncGloveCue(ServerPlayer player, CloverSekkeCombat.State s, long now, boolean playArmSound) {
      SekkeSkillRules.WardTimer latest = latestGlove(s, now);
      if (latest == null) {
         if (!s.gloveCuePhase.isEmpty()) {
            CloverSkills.endCue(player, "glove_ready", player);
            CloverSkills.endCue(player, "glove_ready_fade", player);
            s.gloveCuePhase = "";
         }
      } else {
         SekkeSkillRules.CuePhase phase = SekkeSkillRules.fadingStatusPhase("glove_ready", latest.start(), latest.until(), now);
         if (playArmSound || !phase.kind().equals(s.gloveCuePhase)) {
            CloverSkills.endCue(player, "glove_ready", player);
            CloverSkills.endCue(player, "glove_ready_fade", player);
            s.gloveCuePhase = phase.kind();
            int span = (int)Math.max(1L, phase.until() - now);
            Map<String, String> data = playArmSound ? Map.of("sound", "sekke_st_glove_arm", "soundGain", "0.54", "soundHeight", "1.02") : Map.of();
            CloverSkills.cue(player, phase.kind(), player, new SkillCue(span, player.position(), player.getYRot(), false, data));
         }
      }
   }

   @Nullable
   private static SekkeSkillRules.WardTimer latestGlove(CloverSekkeCombat.State s, long now) {
      SekkeSkillRules.WardTimer best = null;

      for (SekkeSkillRules.WardTimer g : s.heelGloves.values()) {
         if (g.activeAt(now) && (best == null || g.until() >= best.until())) {
            best = g;
         }
      }

      return best;
   }

   static float absorb(LivingEntity target, DamageSource source, float damage) {
      float afterShell = absorbShell(target, source, damage);
      return absorbSkillWards(target, source, afterShell);
   }

   static float absorbShell(LivingEntity target, DamageSource source, float damage) {
      if (!(damage <= 0.0F)
         && source.getEntity() instanceof LivingEntity attacker
         && attacker != target
         && !source.is(VENOM)
         && !source.is(CloverMagnaCombat.BURN)
         && !source.is(CloverNoelleCombat.DROWN)
         && !source.is(CloverLotusCombat.SMOKE)
         && !source.is(CloverRevchiCombat.REND)
         && !source.is(DamageTypes.THORNS)) {
         CloverSekkeCombat.State s = ACTORS.get(target);
         if (s == null) {
            return damage;
         } else {
            settle(target);
            double remaining = damage;
            SekkeCast c = s.ward;
            if (c == null && s.hands != null && s.hands.ward > 0.0) {
               c = s.hands;
            }

            if (c != null && c.ward > 0.0) {
               boolean breaker = "noelle_sea_dragons_roar".equals(Combat.currentMove);
               double used = breaker ? 0.0 : Math.min(remaining, c.ward);
               c.ward = breaker ? 0.0 : c.ward - used;
               if (c.ward <= 0.0) {
                  c.wardClosed = true;
                  c.emit("ward_break", 0, c.feet, Vec3.ZERO, null);
                  if (c.age() < c.page.busyTo()) {
                     stop(c, false);
                  }

                  s.ward = null;
               }

               remaining -= used;
               update(target, s);
            }

            return (float)remaining;
         }
      } else {
         return damage;
      }
   }

   static float absorbSkillWards(LivingEntity target, DamageSource source, float damage) {
      if (!(damage <= 0.0F)
         && source.getEntity() instanceof LivingEntity attacker
         && attacker != target
         && !source.is(VENOM)
         && !source.is(CloverMagnaCombat.BURN)
         && !source.is(CloverNoelleCombat.DROWN)
         && !source.is(CloverLotusCombat.SMOKE)
         && !source.is(CloverRevchiCombat.REND)
         && !source.is(DamageTypes.THORNS)) {
         CloverSekkeCombat.State s = ACTORS.get(target);
         if (s == null) {
            return damage;
         } else {
            double remaining = damage;
            boolean directHit = !source.is(DamageTypes.WITHER)
               && !source.is(DamageTypes.ON_FIRE)
               && !source.is(DamageTypes.IN_FIRE)
               && !source.is(DamageTypes.MAGIC)
               && !source.is(DamageTypes.INDIRECT_MAGIC);
            if (directHit && remaining > 0.0 && target instanceof ServerPlayer player) {
               long now = now(target);
               SkillBuild build = CloverSkills.of(player);
               if (SekkeSkillRules.isSekkeBuild(build)) {
                  boolean hostile = Combat.canHarm(attacker, target) && !CloverLotusCombat.ally(attacker, target);
                  double yawRad = Math.toRadians(target.getYHeadRot());
                  double fx = -Math.sin(yawRad);
                  double fz = Math.cos(yawRad);
                  Vec3 originPos = Combat.current != null && Combat.current.from() != null ? Combat.current.from() : attacker.position();
                  boolean frontal = SekkeSkillRules.isFrontal(fx, fz, originPos.x - target.getX(), originPos.z - target.getZ());
                  SekkeSkillRules.WardTimer glove = s.heelGloves.get(attacker.getUUID());
                  SekkeSkillRules.IncomingWardResult res = SekkeSkillRules.resolveIncomingWards(
                     build, s.turnedCuff, glove, now, remaining, true, hostile, frontal
                  );
                  if (res.spentCuff()) {
                     s.turnedCuff = SekkeSkillRules.WardTimer.NONE;
                     CloverSkills.endCue(player, "cuff_ready", player);
                     CloverSkills.cue(
                        player,
                        "turned_cuff_spend",
                        player,
                        new SkillCue(
                           12,
                           player.position(),
                           player.yBodyRot,
                           false,
                           Map.of("fixed", "true", "fixedYaw", "true", "sound", "sekke_st_cuff_absorb", "soundGain", "0.72", "soundHeight", "1.10")
                        )
                     );
                     s.retort.arm(now, build);
                  }

                  if (res.spentGlove()) {
                     s.heelGloves.remove(attacker.getUUID());
                     syncGloveCue(player, s, now, false);
                     CloverSkills.cue(
                        player,
                        "heel_glove_spend",
                        player,
                        new SkillCue(
                           12,
                           player.position(),
                           player.yBodyRot,
                           false,
                           Map.of("fixed", "true", "fixedYaw", "true", "sound", "sekke_st_glove_absorb", "soundGain", "0.72", "soundHeight", "1.08")
                        )
                     );
                  }

                  remaining = Math.max(0.0, remaining - res.totalAbsorbed());
                  if (res.spentCuff() || res.spentGlove()) {
                     update(target, s);
                  }
               }
            }

            return (float)remaining;
         }
      } else {
         return damage;
      }
   }

   private static void pulse(LivingEntity target, CloverSekkeCombat.State s) {
      long now = now(target);
      CloverSekkeKit.Venom rules = CloverSekkeKit.page("sekke_poison_lizard").venom();

      for (Entry<LivingEntity, SekkeVenom> entry : List.copyOf(s.poisons.entrySet())) {
         LivingEntity owner = entry.getKey();
         SekkeVenom p = entry.getValue();
         if (owner.isAlive() && owner.level() == target.level() && Combat.canHarm(owner, target) && !CloverLotusCombat.ally(owner, target)) {
            double damage = p.drain(now, rules);
            if (damage > 0.0 && target.level() instanceof ServerLevel level) {
               Reference<DamageType> type = level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(VENOM);
               int hurt = target.hurtTime;
               int duration = target.hurtDuration;
               target.hurtServer(level, new DamageSource(type, owner, owner), (float)damage);
               target.hurtTime = hurt;
               target.hurtDuration = duration;
            }

            if (now >= p.until) {
               s.poisons.remove(owner);
               s.nickCharges.remove(owner);
            }
         } else {
            s.poisons.remove(owner);
            s.nickCharges.remove(owner);
         }
      }
   }

   private static void stepSkills(LivingEntity e, CloverSekkeCombat.State s) {
      long now = now(e);
      if (Double.isFinite(s.prevX)) {
         double dx = e.getX() - s.prevX;
         double dz = e.getZ() - s.prevZ;
         if (Math.hypot(dx, dz) > 1.0E-4) {
            s.lastStepDx = dx;
            s.lastStepDz = dz;
         } else {
            s.lastStepDx = 0.0;
            s.lastStepDz = 0.0;
         }
      }

      s.prevX = e.getX();
      s.prevZ = e.getZ();
      if (e instanceof ServerPlayer player) {
         SkillBuild build = CloverSkills.of(player);
         boolean sekkeActive = SekkeSkillRules.isSekkeBuild(build);
         if (!sekkeActive) {
            if (s.turnedCuff.activeAt(now)) {
               s.turnedCuff = SekkeSkillRules.WardTimer.NONE;
               CloverSkills.endCue(player, "cuff_ready", player);
            }

            if (!s.heelGloves.isEmpty()) {
               s.heelGloves.clear();
               syncGloveCue(player, s, now, false);
            }

            if (s.brassSoles.activeAt(now)) {
               s.brassSoles.clear();
               CloverSkills.endCue(player, "brass_soles", player);
            }

            if (s.recoil != null) {
               CloverSkills.endCue(player, "brass_recoil", player);
            }

            s.recoil = null;
            s.recoilCast = null;
            s.lastRecoilTick = Long.MIN_VALUE;
            s.retort.clear();
         } else {
            boolean hasCuff = SekkeSkillRules.has(build, "sekke_turned_cuff", "turned_cuff");
            if (!hasCuff && s.turnedCuff.activeAt(now)) {
               s.turnedCuff = SekkeSkillRules.WardTimer.NONE;
               CloverSkills.endCue(player, "cuff_ready", player);
            } else if (s.turnedCuff.duration() > 0 && !s.turnedCuff.activeAt(now)) {
               s.turnedCuff = SekkeSkillRules.WardTimer.NONE;
            }

            if (!SekkeSkillRules.has(build, "sekke_heel_of_the_glove", "heel_of_the_glove")) {
               s.heelGloves.clear();
            } else {
               s.heelGloves.entrySet().removeIf(entry -> !entry.getValue().activeAt(now));
            }

            syncGloveCue(player, s, now, false);
            int loaded = s.retort.castId;
            if (!SekkeSkillRules.has(build, "sekke_bronze_retort", "bronze_retort")
               || loaded < 0 && now >= s.retort.until
               || loaded >= 0 && CASTS.stream().noneMatch(c -> c.owner == e && c.castId == loaded && !c.blastDone && !c.stopped)) {
               s.retort.clear();
            }

            if (!SekkeSkillRules.has(build, "sekke_brass_soles", "brass_soles")) {
               if (s.brassSoles.activeAt(now)) {
                  CloverSkills.endCue(player, "brass_soles", player);
               }

               s.brassSoles.clear();
            }

            if (!SekkeSkillRules.has(build, "sekke_brass_recoil", "brass_recoil")) {
               if (s.recoil != null) {
                  CloverSkills.endCue(player, "brass_recoil", player);
               }

               s.recoil = null;
               s.recoilCast = null;
               s.lastRecoilTick = Long.MIN_VALUE;
            }
         }

         if (s.recoil != null && s.lastRecoilTick != now && e.level() instanceof ServerLevel level) {
            s.lastRecoilTick = now;
            SekkeSkillRules.RecoilState r = s.recoil;
            if (!player.onGround()) {
               r.cancelled = true;
               r.cancelTick = now;
               if (s.recoilCast != null) {
                  s.recoilCast.emit("recoil_cancel", 0, player.position(), Vec3.ZERO, null);
               }

               CloverSkills.endCue(player, "brass_recoil", player);
               s.recoil = null;
               s.recoilCast = null;
               s.lastRecoilTick = Long.MIN_VALUE;
            } else {
               SekkeSkillRules.RecoilStep step = SekkeSkillRules.stepBrassRecoil(
                  r, now, player.getX(), player.getZ(), (x, z) -> recoilGround(level, player, x, z) != null
               );
               if (step.moved()) {
                  Vec3 floor = recoilGround(level, player, step.nextX(), step.nextZ());
                  if (floor != null) {
                     double stepX = step.nextX() - player.getX();
                     double stepZ = step.nextZ() - player.getZ();
                     double along = s.lastStepDx * r.dx + s.lastStepDz * r.dz;
                     double perpX = s.lastStepDx - r.dx * along;
                     double perpZ = s.lastStepDz - r.dz * along;
                     double ownAlong = along > 0.0 ? Math.max(0.0, along - r.stepDistance()) : along;
                     double vx = (perpX + r.dx * ownAlong) * 0.546 + stepX;
                     double vz = (perpZ + r.dz * ownAlong) * 0.546 + stepZ;
                     player.setDeltaMovement(vx, Math.min(0.0, player.getDeltaMovement().y), vz);
                     player.hurtMarked = true;
                  } else {
                     r.cancelled = true;
                     r.cancelTick = now;
                     if (s.recoilCast != null) {
                        s.recoilCast.emit("recoil_cancel", 0, player.position(), Vec3.ZERO, null);
                     }

                     CloverSkills.endCue(player, "brass_recoil", player);
                     s.recoil = null;
                     s.recoilCast = null;
                     s.lastRecoilTick = Long.MIN_VALUE;
                  }
               } else if (step.cancelledNow()) {
                  if (s.recoilCast != null) {
                     s.recoilCast.emit("recoil_cancel", 0, player.position(), Vec3.ZERO, null);
                  }

                  CloverSkills.endCue(player, "brass_recoil", player);
                  s.recoil = null;
                  s.recoilCast = null;
                  s.lastRecoilTick = Long.MIN_VALUE;
               }

               if (step.finished()) {
                  s.recoil = null;
                  s.recoilCast = null;
                  s.lastRecoilTick = Long.MIN_VALUE;
               }
            }
         }

         double wantSolesBonus = 0.0;
         if (s.brassSoles.activeAt(now) && e.onGround() && s.speed >= 0.999999 && !e.isSprinting() && !isDodging(e, now)) {
            CombatState cs = CombatState.peek(e);
            boolean free = cs == null || !cs.clock.bound(now) && !cs.clock.stunned(now);
            if (free) {
               double yawRad = Math.toRadians(e.getYRot());
               double fx = -Math.sin(yawRad);
               double fz = Math.cos(yawRad);
               double moved = Math.hypot(s.lastStepDx, s.lastStepDz);
               double moveDx = s.lastStepDx;
               double moveDz = s.lastStepDz;
               if (moved <= 1.0E-4) {
                  Input in = player.getLastClientInput();
                  int fwd = (in.forward() ? 1 : 0) - (in.backward() ? 1 : 0);
                  int strafe = (in.left() ? 1 : 0) - (in.right() ? 1 : 0);
                  if (fwd != 0 || strafe != 0) {
                     double lz = -fx;
                     moveDx = fx * fwd + fz * strafe;
                     moveDz = fz * fwd + lz * strafe;
                  }
               }

               if (SekkeSkillRules.isStrafe(moveDx, moveDz, fx, fz, false)) {
                  wantSolesBonus = s.brassSoles.boost;
                  if (moved > 0.02) {
                     SekkeSkillRules.TreadStep tread = SekkeSkillRules.advanceBrassSolesTread(s.brassSoles, now, moved, e.getX(), e.getY(), e.getZ(), fx, fz);
                     if (tread.emitted()) {
                        double ty = tread.y();
                        if (e.level() instanceof ServerLevel levelx) {
                           BlockHitResult g = SpellClip.ground(
                              levelx, new Vec3(tread.x(), e.getY() + 0.5, tread.z()), new Vec3(tread.x(), e.getY() - 1.5, tread.z())
                           );
                           if (g.getType() == Type.BLOCK) {
                              ty = g.getLocation().y + 0.012;
                           }
                        }

                        CloverSkills.cue(
                           player,
                           "brass_soles_step",
                           null,
                           new SkillCue(
                              12,
                              new Vec3(tread.x(), ty, tread.z()),
                              e.getYRot(),
                              false,
                              Map.of("fixed", "true", "fixedYaw", "true", "dirX", String.valueOf(fx), "dirZ", String.valueOf(fz))
                           )
                        );
                     }
                  }
               }
            }
         }

         if (wantSolesBonus != s.solesBonusApplied) {
            AttributeInstance attr = e.getAttribute(Attributes.MOVEMENT_SPEED);
            if (attr != null) {
               if (wantSolesBonus <= 0.0) {
                  attr.removeModifier(BRASS_SOLES_SPEED);
               } else {
                  attr.addOrUpdateTransientModifier(new AttributeModifier(BRASS_SOLES_SPEED, wantSolesBonus, Operation.ADD_MULTIPLIED_TOTAL));
               }
            }

            s.solesBonusApplied = wantSolesBonus;
         }
      }

      if (!s.nickCharges.isEmpty()) {
         s.nickCharges
            .entrySet()
            .removeIf(
               en -> en.getKey() instanceof ServerPlayer owner && !SekkeSkillRules.has(CloverSkills.of(owner), "sekke_nick_the_scales", "nick_the_scales")
            );
      }
   }

   private static boolean isDodging(LivingEntity e, long now) {
      return CloverDefaultDodge.isDodgingAny(e, now);
   }

   private static void update(LivingEntity e, CloverSekkeCombat.State s) {
      long now = now(e);
      SekkeCast c = s.hands;
      double speed = 1.0;
      if (c != null) {
         speed = c.page.speed(c.age());
         if (c.page.move().equals("sekke_poison_lizard") && c.age() >= 0 && c.age() < c.page.commit()) {
            speed = SekkeSkillRules.lizardWindupFactor(speed, c.castBuild);
         }

         if (c.page.ride() != null && c.age() >= c.page.ride().launch()) {
            speed = c.landed ? 1.0 : 0.0;
         }

         if (now >= c.start + busyTo(c)) {
            s.hands = null;
            speed = 1.0;
         }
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

      if (speed < 1.0) {
         e.setSprinting(false);
         e.setJumping(false);
      }

      if (speed == 0.0 && c != null && c.feet != null) {
         if (c.page.ride() != null && c.lastFeet != null) {
            CloverMagnaCombat.hold(e, c.lastFeet, 0.0);
         } else {
            CloverMagnaCombat.hold(e, c.feet, 0.0);
            if (c.direction != null) {
               e.setYBodyRot((float)Math.toDegrees(Math.atan2(-c.direction.x, c.direction.z)));
            }
         }
      }

      SekkeCast ward = s.ward;
      if (ward != null && ward.ward <= 0.0) {
         ward = null;
         s.ward = null;
      }

      CloverSekkeKit.Venom rules = CloverSekkeKit.page("sekke_poison_lizard").venom();
      List<CloverSekkeStatus.Venom> venoms = s.poisons.entrySet().stream().map(entry -> {
         SekkeVenom p = entry.getValue();
         int span = p.span > 0 ? p.span : rules.ticks();
         return new CloverSekkeStatus.Venom(entry.getKey().getId(), p.stacks, p.until, span, (float)(p.power * p.stacks * rules.perSecondPerStack()));
      }).sorted(Comparator.comparingInt(CloverSekkeStatus.Venom::source)).toList();
      long cuffUntil = s.turnedCuff.activeAt(now) ? s.turnedCuff.until() : 0L;
      int cuffSpan = s.turnedCuff.activeAt(now) ? s.turnedCuff.duration() : 0;
      SekkeSkillRules.WardTimer latestGlove = latestGlove(s, now);
      long gloveUntil = latestGlove != null ? latestGlove.until() : 0L;
      int gloveSpan = latestGlove != null ? latestGlove.duration() : 0;
      List<CloverSekkeStatus.Mark> nicks = s.nickCharges
         .entrySet()
         .stream()
         .filter(en -> en.getValue() > 0 && s.poisons.containsKey(en.getKey()) && s.poisons.get(en.getKey()).activeStacks(now) > 0)
         .map(en -> {
            SekkeVenom v = s.poisons.get(en.getKey());
            return new CloverSekkeStatus.Mark(en.getKey().getId(), v.until, v.span > 0 ? v.span : rules.ticks());
         })
         .sorted(Comparator.comparingInt(CloverSekkeStatus.Mark::owner))
         .toList();
      CloverSekkeStatus view = new CloverSekkeStatus(
         venoms,
         ward == null ? 0.0F : (float)ward.ward,
         ward == null ? 0L : ward.start + ward.page.ward().end(),
         (float)speed,
         cuffUntil,
         cuffSpan,
         gloveUntil,
         gloveSpan,
         nicks
      );
      if (!view.equals(CloverSekkeStatus.of(e))) {
         e.setData(CloverAttachments.SEKKE_STATUS, view);
      }
   }

   static void tick() {
      for (SekkeCast c : List.copyOf(CASTS)) {
         if (!c.owner.isRemoved() && c.owner.isAlive() && c.owner.level() == c.level) {
            CloverStats.recordSpell(c.owner);
            c.tick();
            if (c.ward > 0.0) {
               state(c.owner).ward = c;
            }

            if (c.age() > c.end + 16 && c.balls.isEmpty()) {
               CASTS.remove(c);
            }
         } else {
            forget(c.owner);
         }
      }

      for (Entry<LivingEntity, CloverSekkeCombat.State> entry : List.copyOf(ACTORS.entrySet())) {
         LivingEntity e = entry.getKey();
         CloverSekkeCombat.State s = entry.getValue();
         if (!e.isRemoved() && e.isAlive()) {
            if (!s.poisons.isEmpty()) {
               pulse(e, s);
            }

            if (e.isAlive()) {
               stepSkills(e, s);
               update(e, s);
               long now = now(e);
               if (s.poisons.isEmpty() && s.hands == null && s.ward == null && !s.hasActiveSkillState(now)) {
                  ACTORS.remove(e, s);
               }
            }
         } else {
            forget(e);
         }
      }
   }

   public static void clearActorForQa(LivingEntity actor) {
      for (SekkeCast c : List.copyOf(CASTS)) {
         if (c.owner == actor) {
            CloverCastService.dropSekke(actor, c.start, false);
         }
      }

      forget(actor);
      if (actor instanceof ServerPlayer player) {
         for (String pageId : CloverSekkeKit.PAGES) {
            player.getCooldowns().removeCooldown(BlockClover.id(pageId));
         }

         CloverItems.GRIMOIRE_COOLDOWN.ifPresent(group -> player.getCooldowns().removeCooldown(group));
      }
   }

   public static void seedVenomForQa(LivingEntity owner, LivingEntity target, int stacks) {
      if (stacks > 0 && owner.isAlive() && target.isAlive()) {
         long now = now(target);
         CloverSekkeKit.Venom rules = CloverSekkeKit.page("sekke_poison_lizard").venom();
         CloverSekkeCombat.State ts = state(target);
         SekkeVenom p = ts.poisons.computeIfAbsent(owner, ignored -> new SekkeVenom());

         for (int i = 0; i < stacks; i++) {
            p.bite(now, CloverMagnaCombat.power(owner), rules, rules.ticks());
         }

         update(target, ts);
      }
   }

   static boolean hasActiveLizardWarning(LivingEntity caster) {
      TellPayload active = Tells.active(caster);
      if (active == null) {
         return false;
      } else {
         for (SekkeCast c : CASTS) {
            if (c.owner == caster && !c.stopped && !c.lizardDone && c.ownsLizardWarning(active.startTick())) {
               return true;
            }
         }

         return false;
      }
   }

   static void forget(LivingEntity actor) {
      for (SekkeCast c : List.copyOf(CASTS)) {
         if (c.owner == actor) {
            c.clearLizardWarning();
         }
      }

      CASTS.removeIf(cx -> cx.owner == actor);
      CloverSekkeCombat.State s = ACTORS.remove(actor);
      if (s != null) {
         AttributeInstance attr = actor.getAttribute(Attributes.MOVEMENT_SPEED);
         if (attr != null) {
            attr.removeModifier(SPEED);
            attr.removeModifier(BRASS_SOLES_SPEED);
         }

         if (actor instanceof ServerPlayer player) {
            CloverSkills.endCue(player, "cuff_ready", player);
            CloverSkills.endCue(player, "glove_ready", player);
            CloverSkills.endCue(player, "glove_ready_fade", player);
            CloverSkills.endCue(player, "brass_soles", player);
            CloverSkills.endCue(player, "brass_recoil", player);
            CloverSkills.endCue(player, "true_bore_lane", player);
         }

         if (!CloverSekkeStatus.NONE.equals(CloverSekkeStatus.of(actor))) {
            actor.setData(CloverAttachments.SEKKE_STATUS, CloverSekkeStatus.NONE);
         }
      }

      UUID uuid = actor.getUUID();

      for (Entry<LivingEntity, CloverSekkeCombat.State> entry : ACTORS.entrySet()) {
         LivingEntity otherEntity = entry.getKey();
         CloverSekkeCombat.State other = entry.getValue();
         boolean changed = other.poisons.remove(actor) != null;
         changed |= other.nickCharges.remove(actor) != null;
         boolean removedGlove = other.heelGloves.remove(uuid) != null;
         if (removedGlove && otherEntity instanceof ServerPlayer otherPlayer) {
            syncGloveCue(otherPlayer, other, now(otherPlayer), false);
         }

         changed |= removedGlove;
         if (changed) {
            update(otherEntity, other);
         }
      }
   }

   static void clear() {
      for (LivingEntity e : List.copyOf(ACTORS.keySet())) {
         forget(e);
      }

      CASTS.clear();
   }

   public static void track(ServerPlayer viewer, LivingEntity owner, long primary, boolean current) {
      for (SekkeCast c : CASTS) {
         if (c.owner == owner
            && c.start == primary == current
            && c.age() <= c.end + c.extra
            && (!c.stopped || c.page.move().equals("sekke_magnum_cannonball") && !c.outcomes.stream().noneMatch(ex -> ex.event().equals("fire")))) {
            if (!current) {
               PacketDistributor.sendToPlayer(viewer, new CastTrackingPayload(c.opening), new CustomPacketPayload[0]);
            }

            for (CloverSekkeEventPayload e : c.outcomes) {
               PacketDistributor.sendToPlayer(viewer, e, new CustomPacketPayload[0]);
            }

            if (c.stopped) {
               PacketDistributor.sendToPlayer(viewer, CastAimPayload.cancel(owner.getId(), c.start), new CustomPacketPayload[0]);
            }
         }
      }
   }

   private static final class State {
      SekkeCast hands;
      SekkeCast ward;
      final Map<LivingEntity, SekkeVenom> poisons = new HashMap<>();
      double speed = 1.0;
      SekkeSkillRules.WardTimer turnedCuff = SekkeSkillRules.WardTimer.NONE;
      final Map<UUID, SekkeSkillRules.WardTimer> heelGloves = new HashMap<>();
      String gloveCuePhase = "";
      final SekkeSkillRules.BrassSolesState brassSoles = new SekkeSkillRules.BrassSolesState();
      double solesBonusApplied = 0.0;
      @Nullable
      SekkeSkillRules.RecoilState recoil;
      @Nullable
      SekkeCast recoilCast;
      long lastRecoilTick = Long.MIN_VALUE;
      final SekkeSkillRules.RetortState retort = new SekkeSkillRules.RetortState();
      final Map<LivingEntity, Integer> nickCharges = new HashMap<>();
      double prevX = Double.NaN;
      double prevZ = Double.NaN;
      double lastStepDx = 0.0;
      double lastStepDz = 0.0;

      boolean hasActiveSkillState(long now) {
         return this.turnedCuff.activeAt(now)
            || !this.heelGloves.isEmpty()
            || this.brassSoles.activeAt(now)
            || this.solesBonusApplied > 0.0
            || this.recoil != null
            || !this.nickCharges.isEmpty()
            || this.retort.duration > 0;
      }
   }
}
