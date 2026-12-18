package com.blockclover.magic;

import com.blockclover.BlockClover;
import com.blockclover.aim.SpellClip;
import com.blockclover.audio.CloverPlayerSounds;
import com.blockclover.combat.Combat;
import com.blockclover.combat.DodgeLog;
import com.blockclover.combat.FlankTrackRules;
import com.blockclover.combat.HitFeelKey;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.Strike;
import com.blockclover.network.CastAimPayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.party.Parties;
import com.blockclover.registry.CloverSounds;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCue;
import com.blockclover.skill.SkillMoveCaster;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class CloverAstaKit {
   public static final SkillMoveCaster HILT_CASTER = CloverAstaKit::tryCastHiltBash;
   private static final Map<UUID, AstaSkillRules.Memory> MEMORIES = new HashMap<>();
   private static final Map<UUID, Long> DASH_CUTS = new HashMap<>();
   private static final Map<UUID, CloverAstaKit.HiltCast> ACTIVE_HILTS = new HashMap<>();
   private static final List<CloverAstaKit.ActivePush> ACTIVE_PUSHES = new ArrayList<>();
   private static final List<CloverAstaKit.DelayedSound> DELAYED_SOUNDS = new ArrayList<>();
   private static final ThreadLocal<CloverAstaKit.SwordHitPlan> CURRENT_SWORD_PLAN = new ThreadLocal<>();
   private static boolean registered;

   private CloverAstaKit() {
   }

   static void register() {
      if (!registered) {
         registered = true;
         CloverSkills.registerMoveCaster("asta_hilt_check", HILT_CASTER);
         NeoForge.EVENT_BUS.addListener(CloverAstaKit::tick);
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer player) {
               syncHiltCooldownUi(player);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer player) {
               syncHiltCooldownUi(player);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> forget(e.getEntity().getUUID(), false));
         NeoForge.EVENT_BUS.addListener(e -> forget(e.getEntity().getUUID(), true));
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer player) {
               forget(player.getUUID(), true);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer player) {
               forget(player.getUUID(), true);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getSlot() == EquipmentSlot.MAINHAND && e.getEntity() instanceof ServerPlayer player) {
               CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
               if (book == null || !"asta".equals(book.id())) {
                  forget(player.getUUID(), true);
               }
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> clearAll());
      }
   }

   private static AstaSkillRules.Memory memory(ServerPlayer player) {
      return MEMORIES.computeIfAbsent(player.getUUID(), ignored -> new AstaSkillRules.Memory());
   }

   public static void forget(UUID playerId, boolean keepCooldown) {
      MEMORIES.remove(playerId);
      DASH_CUTS.remove(playerId);
      CloverAstaKit.HiltCast cast = ACTIVE_HILTS.remove(playerId);
      if (cast != null) {
         CloverSkills.endCast(cast.caster, cast.castId);
         if (!cast.released) {
            cast.released = true;
            CloverUnrealSword.syncTravelEndpoint(cast.caster);
         }

         if (cast.broadcast) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(
               cast.caster, CastAimPayload.cancel(cast.caster.getId(), cast.startTick), new CustomPacketPayload[0]
            );
         }
      }
   }

   public static void clearAll() {
      MEMORIES.clear();
      DASH_CUTS.clear();
      ACTIVE_HILTS.clear();
      ACTIVE_PUSHES.clear();
      DELAYED_SOUNDS.clear();
      CURRENT_SWORD_PLAN.remove();
   }

   public static boolean busy(LivingEntity entity) {
      return ACTIVE_HILTS.containsKey(entity.getUUID());
   }

   public static boolean feetLocked(LivingEntity entity) {
      CloverAstaKit.HiltCast cast = ACTIVE_HILTS.get(entity.getUUID());
      if (cast == null) {
         return false;
      } else {
         long age = entity.level().getGameTime() - cast.startTick;
         return age >= 0L && age < 14L;
      }
   }

   public static CloverAstaKit.SwordHitPlan takeCurrentSwordPlan() {
      CloverAstaKit.SwordHitPlan plan = CURRENT_SWORD_PLAN.get();
      CURRENT_SWORD_PLAN.remove();
      return plan == null ? CloverAstaKit.SwordHitPlan.NONE : plan;
   }

   public static CloverAstaKit.SwordHitPlan peekSwordHit(
      ServerPlayer player,
      LivingEntity victim,
      int step,
      long stringId,
      boolean standing,
      boolean m1,
      SkillBuild strikeBuild,
      @Nullable CloverDemonSlayerRpg.TakenFlank flank
   ) {
      boolean flankFollowup = flank != null && victim.getUUID().equals(flank.target());
      SkillBuild build = flankFollowup && !flank.build().isEmpty() ? flank.build() : strikeBuild;
      if (build != null && !build.isEmpty() && "asta".equals(build.book())) {
         long now = player.level().getGameTime();
         AstaSkillRules.Memory preview = memory(player).copy();
         boolean hostile = Combat.canHarm(player, victim);
         int marksBefore = CloverDemonSlayerRpg.fractures(player, victim);
         AstaSkillRules.SwordEvent ev = new AstaSkillRules.SwordEvent(
            true,
            now,
            victim.getStringUUID(),
            hostile,
            true,
            standing,
            m1,
            true,
            standing ? step : -1,
            stringId,
            false,
            marksBefore,
            false,
            flankFollowup,
            flankFollowup ? flank.lungeId() : 0L,
            pincerAllyDistance(player, victim, build, flankFollowup),
            CloverAntiMagicStrain.burnout(player),
            false
         );
         AstaSkillRules.SwordResult result = AstaSkillRules.onSwordEvent(build, preview, ev, String.valueOf(player.getId()));
         CloverAstaKit.SwordHitPlan plan = new CloverAstaKit.SwordHitPlan(result.bonusHp(), result.fractureTicks());
         CURRENT_SWORD_PLAN.set(plan);
         return plan;
      } else {
         CURRENT_SWORD_PLAN.remove();
         return CloverAstaKit.SwordHitPlan.NONE;
      }
   }

   public static CloverAstaKit.SwordHitPlan commitSwordHit(
      ServerPlayer player,
      LivingEntity victim,
      int step,
      long stringId,
      boolean standing,
      boolean m1,
      boolean landed,
      boolean blocked,
      boolean marked,
      int marksBefore,
      SkillBuild strikeBuild,
      @Nullable CloverDemonSlayerRpg.TakenFlank flank
   ) {
      return commitSwordHit(player, victim, step, stringId, standing, m1, landed, blocked, marked, marksBefore, false, strikeBuild, flank);
   }

   public static CloverAstaKit.SwordHitPlan commitSwordHit(
      ServerPlayer player,
      LivingEntity victim,
      int step,
      long stringId,
      boolean standing,
      boolean m1,
      boolean landed,
      boolean blocked,
      boolean marked,
      int marksBefore,
      boolean reachUsed,
      SkillBuild strikeBuild,
      @Nullable CloverDemonSlayerRpg.TakenFlank flank
   ) {
      CURRENT_SWORD_PLAN.remove();
      boolean flankFollowup = flank != null && victim.getUUID().equals(flank.target());
      SkillBuild build = flankFollowup && !flank.build().isEmpty() ? flank.build() : strikeBuild;
      if (build == null || build.isEmpty() || !"asta".equals(build.book())) {
         return CloverAstaKit.SwordHitPlan.NONE;
      } else if (!landed) {
         return CloverAstaKit.SwordHitPlan.NONE;
      } else {
         long now = player.level().getGameTime();
         AstaSkillRules.Memory mem = memory(player);
         mem.pruneOldOpeningTargets(now);
         boolean hostile = Combat.canHarm(player, victim);
         double allyDistance = blocked ? Double.POSITIVE_INFINITY : pincerAllyDistance(player, victim, build, flankFollowup);
         AstaSkillRules.SwordEvent ev = new AstaSkillRules.SwordEvent(
            true,
            now,
            victim.getStringUUID(),
            hostile,
            true,
            standing,
            m1,
            true,
            standing ? step : -1,
            stringId,
            blocked,
            marksBefore,
            marked,
            flankFollowup,
            flankFollowup ? flank.lungeId() : 0L,
            allyDistance,
            CloverAntiMagicStrain.burnout(player),
            reachUsed
         );
         AstaSkillRules.SwordResult result = AstaSkillRules.onSwordEvent(build, mem, ev, String.valueOf(player.getId()));
         CloverAntiMagicStrain.shed(player, result.strainShed());
         emitCues(player, victim, result.cues(), victim.position(), victim.getBoundingBox().getCenter(), player.getYRot(), Map.of());
         return new CloverAstaKit.SwordHitPlan(result.bonusHp(), result.fractureTicks());
      }
   }

   public static void clearCurrentSwordPlan() {
      CURRENT_SWORD_PLAN.remove();
   }

   public static void onNonStandingSwordHit(ServerPlayer player, LivingEntity victim, boolean blocked) {
      if (!blocked) {
         SkillBuild build = CloverSkills.of(player);
         if (!build.isEmpty() && "asta".equals(build.book())) {
            long now = player.level().getGameTime();
            AstaSkillRules.Memory mem = memory(player);
            mem.pruneOldOpeningTargets(now);
            AstaSkillRules.SwordEvent ev = new AstaSkillRules.SwordEvent(
               true,
               now,
               victim.getStringUUID(),
               Combat.canHarm(player, victim),
               true,
               false,
               false,
               true,
               -1,
               0L,
               false,
               CloverDemonSlayerRpg.fractures(player, victim),
               false,
               false,
               0L,
               Double.POSITIVE_INFINITY,
               CloverAntiMagicStrain.burnout(player),
               false
            );
            AstaSkillRules.onSwordEvent(build, mem, ev, String.valueOf(player.getId()));
         }
      }
   }

   public static void onSwordMiss(
      ServerPlayer player, int step, long stringId, boolean standing, SkillBuild strikeBuild, @Nullable CloverDemonSlayerRpg.TakenFlank flank
   ) {
      SkillBuild build = flank != null && !flank.build().isEmpty() ? flank.build() : strikeBuild;
      if (build != null && !build.isEmpty() && "asta".equals(build.book())) {
         long now = player.level().getGameTime();
         AstaSkillRules.Memory mem = memory(player);
         LivingEntity flankedTarget = null;
         int marks = 0;
         if (flank != null) {
            ServerLevel result = player.level();
            if (result instanceof ServerLevel && result.getEntity(flank.target()) instanceof LivingEntity living && living.isAlive()) {
               flankedTarget = living;
               marks = CloverDemonSlayerRpg.fractures(player, living);
            }
         }

         AstaSkillRules.SwordEvent ev = new AstaSkillRules.SwordEvent(
            false,
            now,
            flankedTarget != null ? flankedTarget.getStringUUID() : "",
            true,
            true,
            standing,
            true,
            true,
            standing ? step : -1,
            stringId,
            false,
            marks,
            false,
            flank != null,
            flank != null ? flank.lungeId() : 0L,
            Double.POSITIVE_INFINITY,
            CloverAntiMagicStrain.burnout(player),
            false
         );
         AstaSkillRules.SwordResult result = AstaSkillRules.onSwordEvent(build, mem, ev, String.valueOf(player.getId()));
         Entity subject = (Entity)(flankedTarget != null ? flankedTarget : player);
         emitCues(player, subject, result.cues(), subject.position(), subject.getBoundingBox().getCenter(), player.getYRot(), Map.of());
      }
   }

   private static double pincerAllyDistance(ServerPlayer caster, LivingEntity victim, SkillBuild build, boolean flankFollowup) {
      if (flankFollowup && AstaSkillRules.active(build, "bulls_pincer")) {
         double best = Double.POSITIVE_INFINITY;
         AABB box = victim.getBoundingBox().inflate(3.5);

         for (LivingEntity candidate : victim.level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (candidate != caster
               && candidate != victim
               && candidate.isAlive()
               && !candidate.isSpectator()
               && !(candidate instanceof ArmorStand)
               && pincerAlly(caster, candidate)) {
               best = Math.min(best, candidate.position().distanceTo(victim.position()));
            }
         }

         return best;
      } else {
         return Double.POSITIVE_INFINITY;
      }
   }

   private static boolean pincerAlly(ServerPlayer caster, LivingEntity candidate) {
      return candidate instanceof Player
         ? Parties.together(caster, candidate) || caster.isAlliedTo(candidate)
         : caster.getUUID().equals(Parties.playerOf(candidate)) || caster.getUUID().equals(Combat.creditOf(candidate));
   }

   public static double peekFlankLungeBonus(ServerPlayer player, LivingEntity victim) {
      SkillBuild build = CloverSkills.of(player);
      return !AstaSkillRules.active(build, "branded_flank")
         ? 0.0
         : AstaSkillRules.onLungeArrive(
               build,
               memory(player).copy(),
               player.level().getGameTime(),
               victim.getStringUUID(),
               lungeId(player),
               true,
               CloverDemonSlayerRpg.fractures(player, victim)
            )
            .bonusHp();
   }

   public static void onFlankLungeConnected(ServerPlayer player, LivingEntity victim, int marksBefore) {
      SkillBuild build = CloverSkills.of(player);
      if (AstaSkillRules.active(build, "branded_flank")) {
         AstaSkillRules.LungeArriveResult result = AstaSkillRules.onLungeArrive(
            build, memory(player), player.level().getGameTime(), victim.getStringUUID(), lungeId(player), true, marksBefore
         );
         emitCues(player, victim, result.cues(), victim.position(), player.getYRot());
      }
   }

   private static long lungeId(ServerPlayer player) {
      long id = CloverDemonSlayerRpg.lungeId(player);
      if (id != 0L) {
         return id;
      } else {
         CloverCastService.Running running = CloverCastService.casting(player);
         return running == null ? 0L : -running.startTick();
      }
   }

   static void armDashCut(ServerPlayer player, SkillBuild build, long until) {
      if (AstaSkillRules.active(build, "cut_through")) {
         DASH_CUTS.put(player.getUUID(), until);
      }
   }

   public static boolean anyDashCut() {
      return !DASH_CUTS.isEmpty();
   }

   public static boolean dashCutReady(ServerPlayer player) {
      Long until = DASH_CUTS.get(player.getUUID());
      if (until == null) {
         return false;
      } else {
         long now = player.level().getGameTime();
         CloverCastService.Running running = CloverCastService.casting(player);
         CloverSwordAbility sword = running == null ? null : CloverSwordAbility.of(running.moveId());
         if (now <= until && sword != null && sword.flank()) {
            FlankTrackRules.Track track = sword.track() != null ? sword.track() : FlankTrackRules.Track.DEFAULT;
            long age = now - running.startTick();
            return age >= track.launch() && age <= track.arrival();
         } else {
            DASH_CUTS.remove(player.getUUID());
            return false;
         }
      }
   }

   static AstaSkillRules.DashCutResult dashCut(ServerPlayer player, SkillBuild build, long tick, boolean burnout) {
      return !dashCutReady(player)
         ? AstaSkillRules.DashCutResult.NONE
         : AstaSkillRules.onDashCut(build, memory(player), tick, lungeId(player), burnout, String.valueOf(player.getId()));
   }

   public static double physicalGuardArc(ServerPlayer player, double baseArcDegrees) {
      return AstaSkillRules.physicalGuardDegrees(baseArcDegrees, CloverSkills.of(player));
   }

   public static CloverAstaKit.GuardHitPlan previewGuard(ServerPlayer player, boolean physical, boolean frontal) {
      return evaluateGuard(player, true, physical, frontal, false, true);
   }

   public static CloverAstaKit.GuardHitPlan onIncomingGuard(ServerPlayer player, boolean guarded, boolean physical, boolean frontal, boolean parry) {
      return evaluateGuard(player, guarded, physical, frontal, parry, false);
   }

   private static CloverAstaKit.GuardHitPlan evaluateGuard(
      ServerPlayer player, boolean guarded, boolean physical, boolean frontal, boolean parry, boolean preview
   ) {
      SkillBuild build = CloverSkills.of(player);
      if (!build.isEmpty() && "asta".equals(build.book())) {
         long now = player.level().getGameTime();
         AstaSkillRules.Memory mem = preview ? memory(player).copy() : memory(player);
         int cdLeft = CloverSkills.cooldownLeft(player, "asta_braced_wrists");
         if (cdLeft > 0) {
            mem.syncBracedReadyAt(now + cdLeft);
         }

         long raisedAt = CloverSwordGuard.guardRaisedAt(player);
         boolean hasRaised = raisedAt != Long.MIN_VALUE;
         AstaSkillRules.HitTakenEvent ev = new AstaSkillRules.HitTakenEvent(
            now, guarded, physical, frontal, parry, hasRaised, raisedAt, CloverAntiMagicStrain.burnout(player)
         );
         AstaSkillRules.HitTakenResult res = AstaSkillRules.onHitTaken(build, mem, ev, String.valueOf(player.getId()));
         if (preview) {
            return new CloverAstaKit.GuardHitPlan(res.chipPoints());
         } else {
            if (res.braced()) {
               CloverSkills.startCooldown(player, "asta_braced_wrists", 100);
            }

            CloverAntiMagicStrain.shed(player, res.strainShed());
            emitCues(player, player, res.cues(), player.position(), player.position().add(0.0, 1.0, 0.0), player.getYRot(), Map.of());
            return new CloverAstaKit.GuardHitPlan(res.chipPoints());
         }
      } else {
         return CloverAstaKit.GuardHitPlan.NONE;
      }
   }

   public static boolean canCastHiltBash(ServerPlayer player) {
      return canCastHiltBash(player, CloverSkills.of(player));
   }

   private static boolean isGrounded(ServerPlayer player) {
      if (player.onGround()) {
         return true;
      } else {
         AABB feet = player.getBoundingBox();
         AABB soles = new AABB(feet.minX + 0.001, feet.minY - 0.025, feet.minZ + 0.001, feet.maxX - 0.001, feet.minY + 0.001, feet.maxZ - 0.001);
         double vy = player.getDeltaMovement().y();
         return vy <= 0.025 && vy > -0.1 && player.level().getBlockCollisions(player, soles).iterator().hasNext();
      }
   }

   public static boolean canCastHiltBash(ServerPlayer player, SkillBuild build) {
      if (AstaSkillRules.hiltCheckParams(build) == null) {
         return false;
      } else {
         return !CloverUnrealSword.held(player)
               || !player.isAlive()
               || player.isSpectator()
               || player.isPassenger()
               || player.isSleeping()
               || player.isInWater()
               || player.getAbilities().flying
               || player.isFallFlying()
               || !isGrounded(player)
               || !CloverComboService.mayFight(player)
               || !HitStun.canAct(player)
               || CloverSwordGuard.blocksAttack(player)
               || CloverUnrealSword.blocksPage(player)
               || CloverCastService.casting(player) != null
               || busy(player)
            ? false
            : !CloverSkills.onCooldown(player, "asta_hilt_check");
      }
   }

   private static void syncHiltCooldownUi(ServerPlayer player) {
      int remaining = CloverSkills.cooldownLeft(player, "asta_hilt_check");
      Identifier group = BlockClover.id("asta_hilt_check");
      if (remaining <= 0) {
         player.getCooldowns().removeCooldown(group);
      } else {
         player.getCooldowns().addCooldown(group, remaining);
      }
   }

   public static boolean tryCastHiltBash(ServerPlayer player, SkillBuild build, int castId) {
      AstaSkillRules.HiltParams params = AstaSkillRules.hiltCheckParams(build);
      if (params != null && canCastHiltBash(player, build)) {
         long now = player.level().getGameTime();
         CloverUnrealSword.stopSwing(player);
         CloverSwordBrake.cancel(player);
         player.setSprinting(false);
         player.setDeltaMovement(0.0, player.getDeltaMovement().y(), 0.0);
         CloverSkills.startCooldown(player, "asta_hilt_check", params.cooldownTicks());
         player.getCooldowns().addCooldown(BlockClover.id("asta_hilt_check"), params.cooldownTicks());
         AstaSkillRules.HiltLunge lunge = AstaSkillRules.HiltLunge.fromMove();
         CloverAstaKit.HiltCast cast = new CloverAstaKit.HiltCast(player, build, params, lunge, castId, now);
         ACTIVE_HILTS.put(player.getUUID(), cast);
         if (CloverGrimoires.move("asta_hilt_check") != null) {
            ServerLevel rad = player.level();
            if (rad instanceof ServerLevel) {
               double radx = Math.toRadians(cast.committedYaw);
               double totalReach = params.reachBlocks() + lunge.travelBlocks();
               Vec3 aim = player.position().add(-Math.sin(radx) * totalReach, 0.0, Math.cos(radx) * totalReach);
               CastStartPayload payload = new CastStartPayload(
                  player.getId(),
                  "asta_hilt_check",
                  now,
                  player.position(),
                  cast.committedYaw,
                  player.getXRot(),
                  aim,
                  player.position().y,
                  player.getRandom().nextInt()
               );
               PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, payload, new CustomPacketPayload[0]);
               cast.broadcast = true;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private static void tick(Post event) {
      long serverTick = event.getServer().overworld().getGameTime();
      if (!DELAYED_SOUNDS.isEmpty()) {
         Iterator<CloverAstaKit.DelayedSound> it = DELAYED_SOUNDS.iterator();

         while (it.hasNext()) {
            CloverAstaKit.DelayedSound ds = it.next();
            if (serverTick >= ds.playAt()) {
               it.remove();
               ServerPlayer caster = event.getServer().getPlayerList().getPlayer(ds.casterId());
               if (caster != null && caster.isAlive()) {
                  playRawSound(caster, ds.at(), ds.sound(), ds.gain(), ds.own());
               }
            }
         }
      }

      if (!ACTIVE_HILTS.isEmpty()) {
         for (CloverAstaKit.HiltCast cast : List.copyOf(ACTIVE_HILTS.values())) {
            tickHiltCast(cast);
         }
      }

      if (!ACTIVE_PUSHES.isEmpty()) {
         Iterator<CloverAstaKit.ActivePush> it = ACTIVE_PUSHES.iterator();

         while (it.hasNext()) {
            CloverAstaKit.ActivePush push = it.next();
            if (push.target.isAlive() && !push.target.isRemoved() && push.ticksLeft > 0) {
               push.target.move(MoverType.SELF, new Vec3(push.dxPerTick, 0.0, push.dzPerTick));
               if (push.target instanceof ServerPlayer victimPlayer) {
                  CloverUnrealSword.syncTravelEndpoint(victimPlayer);
               } else {
                  push.target.hurtMarked = true;
               }

               if (--push.ticksLeft <= 0) {
                  it.remove();
               }
            } else {
               it.remove();
            }
         }
      }

      if (!MEMORIES.isEmpty()) {
         for (UUID playerId : List.copyOf(MEMORIES.keySet())) {
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(playerId);
            if (player == null || !"asta".equals(CloverSkills.of(player).book())) {
               forget(playerId, true);
            }
         }
      }

      if (!DASH_CUTS.isEmpty()) {
         DASH_CUTS.values().removeIf(until -> until < serverTick);
      }
   }

   private static void tickHiltCast(CloverAstaKit.HiltCast cast) {
      ServerPlayer player = cast.caster;
      if (ACTIVE_HILTS.containsKey(player.getUUID())) {
         long now = player.level().getGameTime();
         long age = now - cast.startTick;
         boolean interrupted = player.isRemoved()
            || !player.isAlive()
            || player.isSpectator()
            || !CloverUnrealSword.held(player)
            || player.getInventory().getSelectedSlot() != cast.handSlot
            || !HitStun.canAct(player)
            || age < 14L && !isGrounded(player);
         if (interrupted) {
            endHiltCast(cast, !cast.contacted);
         } else {
            if (!cast.committed) {
               cast.committedYaw = Mth.wrapDegrees(player.getYRot());
               boolean committing = age >= 5L;
               if (committing) {
                  cast.committed = true;
               }

               if (cast.broadcast && (committing || Math.abs(Mth.wrapDegrees(cast.committedYaw - cast.lastBroadcastYaw)) > 0.5F)) {
                  cast.lastBroadcastYaw = cast.committedYaw;
                  double rad = Math.toRadians(cast.committedYaw);
                  double totalReach = cast.params.reachBlocks() + cast.lunge.travelBlocks();
                  Vec3 aim = player.position().add(-Math.sin(rad) * totalReach, 0.0, Math.cos(rad) * totalReach);
                  PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                     player,
                     new CastAimPayload(player.getId(), cast.startTick, cast.committedYaw, player.getXRot(), aim, player.position().y, false, player.position()),
                     new CustomPacketPayload[0]
                  );
               }
            }

            if (!cast.whooshed && age >= 8L) {
               cast.whooshed = true;
               playRawSound(player, player.position().add(0.0, 1.1, 0.0), "asta_hilt_whoosh", 0.85F, false);
            }

            label77: {
               int lastActiveTick = cast.params.contactTicks() + cast.lunge.activeTicks() - 1;
               if (!cast.contacted && age >= (long)Math.floor(cast.lunge.launchTicks()) && age <= lastActiveTick) {
                  ServerLevel probeReach = player.level();
                  if (probeReach instanceof ServerLevel) {
                     double probeReachx = cast.lunge.travelBlocks() + cast.params.reachBlocks() + 0.5;
                     double wall = measureWallDistance(probeReach, player, cast.committedYaw, probeReachx);
                     double ledge = measureLedgeDistance(probeReach, player, cast.committedYaw, cast.lunge.travelBlocks() + cast.lunge.edgeBlocks() + 0.5);
                     Map<Integer, LivingEntity> byId = new HashMap<>();
                     List<AstaSkillRules.HiltTarget> targets = collectHiltTargets(
                        probeReach, player, probeReachx, cast.params.heightBlocks(), byId, cast.startTick
                     );
                     AstaSkillRules.HiltLungeStep lungeStep = AstaSkillRules.lungeTickMinecraft(
                        cast.params, cast.lunge, cast.travelled, age, cast.committedYaw, wall, ledge, targets
                     );
                     if (lungeStep.step() > 1.0E-4) {
                        double rad = Math.toRadians(cast.committedYaw);
                        double nx = player.getX() - Math.sin(rad) * lungeStep.step();
                        double nz = player.getZ() + Math.cos(rad) * lungeStep.step();
                        double ny = groundedStepY(probeReach, player, nx, player.getY(), nz);
                        player.setDeltaMovement(0.0, 0.0, 0.0);
                        player.setPos(nx, ny, nz);
                        player.resetFallDistance();
                        player.setOnGround(true);
                        cast.anchorX = nx;
                        cast.anchorZ = nz;
                        cast.travelled = lungeStep.travelled();
                        CloverUnrealSword.syncTravelEndpointWithY(player);
                     } else {
                        holdPlantedFeet(player, cast);
                     }

                     if (lungeStep.outcome() != null) {
                        if (lungeStep.outcome().hit()) {
                           cast.contacted = true;
                           applyHiltHit(cast, lungeStep.outcome(), byId, now);
                        } else if (age >= lastActiveTick) {
                           cast.contacted = true;
                        }
                     }
                     break label77;
                  }
               }

               if (age < 14L) {
                  holdPlantedFeet(player, cast);
               } else if (!cast.released) {
                  cast.released = true;
                  CloverUnrealSword.syncTravelEndpoint(player);
               }
            }

            if (age >= cast.params.endTicks()) {
               endHiltCast(cast, false);
            }
         }
      }
   }

   private static void holdPlantedFeet(ServerPlayer player, CloverAstaKit.HiltCast cast) {
      player.setDeltaMovement(0.0, player.getDeltaMovement().y(), 0.0);
      double driftSq = (player.getX() - cast.anchorX) * (player.getX() - cast.anchorX) + (player.getZ() - cast.anchorZ) * (player.getZ() - cast.anchorZ);
      if (driftSq > 1.0E-4) {
         player.setPos(cast.anchorX, player.getY(), cast.anchorZ);
         CloverUnrealSword.syncTravelEndpoint(player);
      } else {
         player.connection.resetPosition();
      }
   }

   private static double groundedStepY(ServerLevel level, ServerPlayer player, double x, double curY, double z) {
      BlockHitResult hit = SpellClip.ground(level, new Vec3(x, curY + 0.65, z), new Vec3(x, curY - 1.05, z));
      if (hit.getType() == Type.BLOCK && level.getFluidState(hit.getBlockPos()).isEmpty()) {
         double y = hit.getLocation().y;
         if (y <= curY + 0.61 && y >= curY - 1.01) {
            double stand = standOn(level, player, x, y, z, curY);
            if (!Double.isNaN(stand)) {
               return stand;
            }
         }
      }

      return curY;
   }

   private static double standOn(ServerLevel level, ServerPlayer player, double x, double floorY, double z, double curY) {
      AABB box = new AABB(x - 0.28, floorY + 0.02, z - 0.28, x + 0.28, floorY + 1.78, z + 0.28);
      double top = Double.NEGATIVE_INFINITY;

      for (VoxelShape shape : level.getBlockCollisions(player, box)) {
         top = Math.max(top, shape.max(Axis.Y));
      }

      if (top == Double.NEGATIVE_INFINITY) {
         return floorY;
      } else if (top > curY + 0.61) {
         return Double.NaN;
      } else {
         AABB raised = new AABB(x - 0.28, top + 0.02, z - 0.28, x + 0.28, top + 1.78, z + 0.28);
         return level.getBlockCollisions(player, raised).iterator().hasNext() ? Double.NaN : top;
      }
   }

   private static double measureLedgeDistance(ServerLevel level, ServerPlayer caster, float yRotDeg, double maxDist) {
      double rad = Math.toRadians(yRotDeg);
      double fx = -Math.sin(rad);
      double fz = Math.cos(rad);
      double curY = caster.getY();
      double d = 0.25;

      while (d <= maxDist + 1.0E-6) {
         double x = caster.getX() + fx * d;
         double z = caster.getZ() + fz * d;
         if (!level.isLoaded(BlockPos.containing(x, curY, z))) {
            return Math.max(0.0, d - 0.25);
         }

         BlockHitResult hit = SpellClip.ground(level, new Vec3(x, curY + 0.65, z), new Vec3(x, curY - 1.05, z));
         if (hit.getType() == Type.BLOCK && level.getFluidState(hit.getBlockPos()).isEmpty()) {
            double floorY = hit.getLocation().y;
            if (!(floorY > curY + 0.61) && !(floorY < curY - 1.01)) {
               double stand = standOn(level, caster, x, floorY, z, curY);
               if (Double.isNaN(stand)) {
                  return Math.max(0.0, d - 0.25);
               }

               curY = stand;
               d += 0.25;
               continue;
            }

            return Math.max(0.0, d - 0.25);
         }

         return Math.max(0.0, d - 0.25);
      }

      return Double.POSITIVE_INFINITY;
   }

   private static List<AstaSkillRules.HiltTarget> collectHiltTargets(
      ServerLevel level, ServerPlayer caster, double probeReach, double heightBlocks, Map<Integer, LivingEntity> byId, long castStart
   ) {
      AABB query = caster.getBoundingBox().inflate(probeReach + 1.0, heightBlocks + 1.0, probeReach + 1.0);
      List<AstaSkillRules.HiltTarget> targets = new ArrayList<>();
      Vec3 feet = caster.position();

      for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, query)) {
         if (e != caster && e.isAlive() && !e.isSpectator() && e.isPickable() && !e.isInvulnerable()) {
            long dodged = DodgeLog.last(e);
            if (dodged == Long.MIN_VALUE || !AstaSkillRules.hiltDodgeSaves(dodged - castStart)) {
               boolean hostile = Combat.canHarm(caster, e);
               boolean visible = hostile && SpellClip.sees(caster, e);
               AABB bb = e.getBoundingBox();
               double half = Math.max(bb.getXsize(), bb.getZsize()) * 0.5;
               targets.add(
                  new AstaSkillRules.HiltTarget(
                     e.getId(), e.getX() - feet.x, e.getY() - feet.y, e.getZ() - feet.z, hostile, visible, new AstaSkillRules.HiltBody(half, bb.getYsize())
                  )
               );
               byId.put(e.getId(), e);
            }
         }
      }

      return targets;
   }

   private static void endHiltCast(CloverAstaKit.HiltCast cast, boolean cancelled) {
      if (ACTIVE_HILTS.remove(cast.caster.getUUID(), cast)) {
         if (!cast.released) {
            cast.released = true;
            CloverUnrealSword.syncTravelEndpoint(cast.caster);
         }

         CloverSkills.endCast(cast.caster, cast.castId);
         if (cancelled && cast.broadcast) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(
               cast.caster, CastAimPayload.cancel(cast.caster.getId(), cast.startTick), new CustomPacketPayload[0]
            );
         }
      }
   }

   private static void applyHiltHit(CloverAstaKit.HiltCast cast, AstaSkillRules.HiltOutcome outcome, Map<Integer, LivingEntity> byId, long now) {
      ServerPlayer caster = cast.caster;
      LivingEntity victim = byId.get(outcome.hitId());
      if (victim != null && victim.isAlive()) {
         long guardedBlowsBefore = Combat.guardedBlows(victim);
         int marks = CloverDemonSlayerRpg.fractures(caster, victim);
         String casterId = String.valueOf(caster.getId());
         double bonusHp = AstaSkillRules.onHiltHit(cast.build, memory(caster).copy(), now, victim.getStringUUID(), cast.castId, true, marks, casterId)
            .bonusHp();
         HitFeelKey.next(caster, "asta_hilt_check", 0, true);
         boolean landed = Combat.strike(
            caster, victim, new Strike((float)outcome.damageHp(), -1, 0.0, Strike.Kind.HAND, 0.0, caster.position(), 0.0, false, (float)bonusHp)
         );
         if (landed) {
            boolean guarded = Combat.guardedBlows(victim) != guardedBlowsBefore;
            playRawSound(caster, victim.getBoundingBox().getCenter(), "asta_hilt_punch", 1.0F, false);
            if (outcome.push() != null && victim.isAlive() && !HitStun.armoured(victim)) {
               double kbResist = victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
               double effectiveBlocks = outcome.push().blocks() * Math.max(0.0, 1.0 - kbResist) * (guarded ? 0.4 : 1.0);
               if (effectiveBlocks > 1.0E-4) {
                  LivingKnockBackEvent kbEvent = CommonHooks.onLivingKnockBack(
                     victim, (float)effectiveBlocks, -outcome.push().dir()[0], -outcome.push().dir()[2]
                  );
                  effectiveBlocks = kbEvent.isCanceled() ? 0.0 : Math.max(0.0, (double)kbEvent.getStrength());
               }

               if (effectiveBlocks > 1.0E-4) {
                  double step = effectiveBlocks / outcome.push().ticks();
                  ACTIVE_PUSHES.add(
                     new CloverAstaKit.ActivePush(victim, outcome.push().dir()[0] * step, outcome.push().dir()[2] * step, outcome.push().ticks())
                  );
               }
            }

            Map<String, String> castData = Map.of("castStart", String.valueOf(cast.startTick));
            CloverSkills.cue(
               caster,
               "hilt_hit",
               victim,
               new SkillCue(10, victim.position(), cast.committedYaw, false, Map.of("move", "asta_hilt_check", "castStart", String.valueOf(cast.startTick)))
            );
            AstaSkillRules.HiltHitResult hit = AstaSkillRules.onHiltHit(
               cast.build, memory(caster), now, victim.getStringUUID(), cast.castId, !guarded, marks, casterId
            );
            if (hit.cooldownCutTicks() > 0) {
               CloverSkills.reduceCooldown(caster, "asta_hilt_check", hit.cooldownCutTicks());
               syncHiltCooldownUi(caster);
            }

            emitCues(caster, victim, hit.cues(), victim.position(), victim.getBoundingBox().getCenter(), cast.committedYaw, castData);
         }
      }
   }

   private static double measureWallDistance(ServerLevel level, ServerPlayer caster, float yRotDeg, double maxReach) {
      double rad = Math.toRadians(yRotDeg);
      Vec3 forward = new Vec3(-Math.sin(rad), 0.0, Math.cos(rad));
      Vec3 right = new Vec3(-Math.cos(rad), 0.0, -Math.sin(rad));
      Vec3 origin = caster.position();
      double curY = origin.y;
      double prevD = 0.0;
      double[] heights = new double[]{0.65, 1.0, 1.3};
      double[] offsets = new double[]{0.0, -0.25, 0.25};
      double stepSize = 0.25;

      for (double d = stepSize; d <= maxReach + 1.0E-6; d += stepSize) {
         double segEnd = Math.min(d, maxReach);
         double prevX = origin.x + forward.x * prevD;
         double prevZ = origin.z + forward.z * prevD;
         double nextX = origin.x + forward.x * segEnd;
         double nextZ = origin.z + forward.z * segEnd;
         double segBest = Double.POSITIVE_INFINITY;

         for (double h : heights) {
            for (double side : offsets) {
               Vec3 s = new Vec3(prevX + right.x * side, curY + h, prevZ + right.z * side);
               Vec3 e = new Vec3(nextX + right.x * side, curY + h, nextZ + right.z * side);
               BlockHitResult hit = level.clip(new ClipContext(s, e, Block.COLLIDER, Fluid.NONE, caster));
               if (hit.getType() == Type.BLOCK) {
                  double along = prevD + hit.getLocation().subtract(s).dot(forward);
                  if (along >= 0.0 && along < segBest) {
                     segBest = along;
                  }
               }
            }
         }

         if (segBest < Double.POSITIVE_INFINITY) {
            return segBest;
         }

         BlockHitResult floorHit = SpellClip.ground(level, new Vec3(nextX, curY + 0.65, nextZ), new Vec3(nextX, curY - 1.05, nextZ));
         if (floorHit.getType() == Type.BLOCK && level.getFluidState(floorHit.getBlockPos()).isEmpty()) {
            double fy = floorHit.getLocation().y;
            if (fy <= curY + 0.61 && fy >= curY - 1.01) {
               curY = fy;
            }
         }

         prevD = segEnd;
      }

      return Double.POSITIVE_INFINITY;
   }

   static void emitCues(ServerPlayer caster, @Nullable Entity subject, List<AstaSkillRules.CueEntry> cues, Vec3 pos, float yaw) {
      Vec3 soundPos = subject != null ? subject.getBoundingBox().getCenter() : pos;
      emitCues(caster, subject, cues, pos, soundPos, yaw, Map.of());
   }

   static void emitCues(
      ServerPlayer caster, @Nullable Entity subject, List<AstaSkillRules.CueEntry> cues, Vec3 cuePos, Vec3 soundPos, float yaw, Map<String, String> extraData
   ) {
      if (!cues.isEmpty()) {
         long now = caster.level().getGameTime();

         for (AstaSkillRules.CueEntry cue : cues) {
            int duration = Math.max(1, cue.until() - cue.from());
            Entity target = (Entity)(cue.own() && !isTargetEmber(cue.kind()) ? caster : (subject != null ? subject : caster));
            String host = hostMoveForCue(cue.kind());
            Map<String, String> data;
            if (extraData.isEmpty()) {
               data = host != null ? Map.of("move", host) : Map.of();
            } else {
               Map<String, String> merged = new HashMap<>(extraData);
               if (host != null) {
                  merged.put("move", host);
               }

               data = Map.copyOf(merged);
            }

            CloverSkills.cue(caster, cue.kind(), target, new SkillCue(duration, cuePos, yaw, cue.own(), data));
            AstaSkillRules.CueSound sound = AstaSkillRules.soundForCue(cue.kind());
            if (sound != null) {
               if (sound.offsetTicks() > 0.0) {
                  long delay = Math.max(1L, Math.round(sound.offsetTicks()));
                  long overworldTick = caster.level().getServer().overworld().getGameTime();
                  DELAYED_SOUNDS.add(
                     new CloverAstaKit.DelayedSound(caster.getUUID(), soundPos, sound.sound(), sound.gain(), sound.own(), overworldTick + delay)
                  );
               } else {
                  playRawSound(caster, soundPos, sound.sound(), sound.gain(), sound.own());
               }
            }
         }
      }
   }

   @Nullable
   private static String hostMoveForCue(String kind) {
      return switch (kind) {
         case "opening_cut", "inside_edge", "all_five", "heavy_last_stroke", "swing_through_it", "breaking_point" -> "asta_skill_feedback_combo";
         case "braced_wrists", "narrow_guard", "steady_blade" -> "asta_skill_feedback_guard";
         case "stubborn_mark", "bulls_pincer" -> "asta_skill_feedback_marks";
         case "marking_hilt" -> "asta_hilt_check";
         default -> null;
      };
   }

   private static boolean isTargetEmber(String kind) {
      return "stubborn_mark".equals(kind);
   }

   private static void playRawSound(ServerPlayer caster, Vec3 point, String soundId, float gain, boolean own) {
      SoundEvent sound = CloverSounds.move(soundId);
      if (sound != null) {
         ServerLevel var7 = caster.level();
         if (var7 instanceof ServerLevel) {
            if (own) {
               CloverPlayerSounds.playTo(caster, point, sound, SoundSource.PLAYERS, gain, 1.0F);
            } else {
               CloverPlayerSounds.play(var7, caster, point, sound, SoundSource.PLAYERS, gain, 1.0F);
            }

            return;
         }
      }
   }

   private static final class ActivePush {
      final LivingEntity target;
      final double dxPerTick;
      final double dzPerTick;
      int ticksLeft;

      ActivePush(LivingEntity target, double dxPerTick, double dzPerTick, int ticksLeft) {
         this.target = target;
         this.dxPerTick = dxPerTick;
         this.dzPerTick = dzPerTick;
         this.ticksLeft = ticksLeft;
      }
   }

   private record DelayedSound(UUID casterId, Vec3 at, String sound, float gain, boolean own, long playAt) {
   }

   public record GuardHitPlan(double chipPoints) {
      public static final CloverAstaKit.GuardHitPlan NONE = new CloverAstaKit.GuardHitPlan(0.0);
   }

   private static final class HiltCast {
      final ServerPlayer caster;
      final SkillBuild build;
      final AstaSkillRules.HiltParams params;
      final AstaSkillRules.HiltLunge lunge;
      final int castId;
      final long startTick;
      final int handSlot;
      double anchorX;
      double anchorZ;
      double travelled;
      float committedYaw;
      float lastBroadcastYaw;
      boolean committed;
      boolean contacted;
      boolean whooshed;
      boolean released;
      boolean broadcast;

      HiltCast(ServerPlayer caster, SkillBuild build, AstaSkillRules.HiltParams params, AstaSkillRules.HiltLunge lunge, int castId, long startTick) {
         this.caster = caster;
         this.build = build;
         this.params = params;
         this.lunge = lunge;
         this.castId = castId;
         this.startTick = startTick;
         this.handSlot = caster.getInventory().getSelectedSlot();
         this.anchorX = caster.getX();
         this.anchorZ = caster.getZ();
         this.committedYaw = Mth.wrapDegrees(caster.getYRot());
         this.lastBroadcastYaw = this.committedYaw;
      }
   }

   public record SwordHitPlan(double bonusHp, int fractureExtraTicks) {
      public static final CloverAstaKit.SwordHitPlan NONE = new CloverAstaKit.SwordHitPlan(0.0, 0);
   }
}
