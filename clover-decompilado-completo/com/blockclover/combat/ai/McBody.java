package com.blockclover.combat.ai;

import com.blockclover.combat.Binds;
import com.blockclover.combat.CloverHeathStatus;
import com.blockclover.combat.CloverMagnaCombat;
import com.blockclover.combat.CloverNoelleCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.CombatTable;
import com.blockclover.combat.FighterClaim;
import com.blockclover.combat.FighterLooks;
import com.blockclover.combat.FighterPhase;
import com.blockclover.combat.FighterPoseRules;
import com.blockclover.combat.FighterStance;
import com.blockclover.combat.FighterThrows;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.combat.Strike;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.combat.WardRules;
import com.blockclover.combat.hideout.HideoutScrollRules;
import com.blockclover.encounter.FightGroups;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverBeast;
import com.blockclover.quest.site.RoadEncounters;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.relic.spell.MirrorMasqueradeSpell;
import com.blockclover.stats.CloverMana;
import com.google.gson.JsonArray;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

class McBody implements FighterBody {
   private static final int REPATH = 8;
   private static final double STRAFE = 3.2;
   final LivingEntity entity;
   private long pathAt = -4611686018427387904L;
   private FighterStance stance = FighterStance.IDLE;
   private boolean hopping;
   private int optionEmptyTicks;
   private int shieldVisualTicks;
   @Nullable
   UUID lastTarget;
   private RoadFighterAudio roadAudio;
   @Nullable
   private FighterDef.Arena arenaDef;
   private long arenaFrom;
   private static final DustParticleOptions LIGHT_GUARD = new DustParticleOptions(16766593, 0.65F);

   McBody(LivingEntity entity) {
      this.entity = entity;
   }

   private Mob mob() {
      return (Mob)this.entity;
   }

   private long until(int ticks) {
      return ticks <= 0 ? 0L : this.entity.level().getGameTime() + ticks;
   }

   @Override
   public UUID id() {
      return this.entity.getUUID();
   }

   @Override
   public Vec3 pos() {
      return this.entity.position();
   }

   @Override
   public Vec3 eye() {
      return this.entity.getEyePosition();
   }

   @Override
   public Vec3 look() {
      return this.entity.getViewVector(1.0F);
   }

   @Override
   public float yaw() {
      return this.entity.getYRot();
   }

   @Override
   public AABB box() {
      return this.entity.getBoundingBox();
   }

   @Override
   public double health() {
      return this.entity.getHealth();
   }

   @Override
   public double maxHealth() {
      return this.entity.getMaxHealth();
   }

   @Override
   public boolean alive() {
      return this.entity.isAlive();
   }

   @Override
   public boolean onGround() {
      return this.entity.onGround();
   }

   @Override
   public boolean guarding() {
      return HitStun.guarding(this.entity)
         || HitStun.shielded(this.entity)
         || this.entity instanceof ServerPlayer player && CloverSwordGuard.state(player).defends(player.level().getGameTime());
   }

   @Override
   public boolean shield(double arc, double damage, int ticks) {
      HitStun.shield(this.entity, arc, damage, this.until(ticks));
      long now = this.entity.level().getGameTime();
      if (ticks > 0) {
         this.shieldVisualTicks++;
         if (this.stance.act() != 1 && FighterPoseRules.shouldEnterShieldStance(this.shieldVisualTicks)) {
            this.stance = this.stance.act(1, now, 0.0F);
         }
      } else {
         this.shieldVisualTicks = 0;
         if (this.stance.act() == 1) {
            boolean immediate = !this.entity.isAlive() || HitStun.isStunned(this.entity) || HitStun.staggered(this.entity) || Binds.isBound(this.entity);
            if (FighterPoseRules.shouldExitShieldStance(now - this.stance.since(), immediate)) {
               this.stance = this.stance.act(0, now, 0.0F);
            }
         }
      }

      return true;
   }

   @Override
   public boolean warded() {
      return HitStun.warded(this.entity);
   }

   @Override
   public boolean meleeStance() {
      return CloverModeService.isMode(this.entity.getUUID(), "asta_demon_slayer_sword") || CloverPlayerGrimoire.is(this.entity, "asta");
   }

   @Override
   public boolean ward(FightBody on, WardRules.Ward ward) {
      if (on instanceof McBody other) {
         HitStun.ward(other.entity, ward);
         return true;
      } else {
         return false;
      }
   }

   @Override
   public boolean telling() {
      return Tells.left(this.entity) > 0;
   }

   @Override
   public boolean staggered() {
      return HitStun.staggered(this.entity);
   }

   @Override
   public boolean stunned() {
      return HitStun.isStunned(this.entity);
   }

   @Override
   public boolean frozen() {
      return CloverHeathStatus.of(this.entity).frozenEnd() > this.entity.level().getGameTime();
   }

   @Override
   public boolean bound() {
      return Binds.isBound(this.entity) && !CloverMagnaCombat.isCaged(this.entity) && !CloverNoelleCombat.drowning(this.entity);
   }

   @Override
   public String kit() {
      String kit = Combat.kitOf(this.entity);
      return kit == null ? "" : kit;
   }

   @Nullable
   @Override
   public FightBody.Cast cast() {
      FightBody.Cast thrown = FighterThrows.casting(this.entity);
      if (thrown != null) {
         return thrown;
      } else {
         CloverCastService.Running c = CloverCastService.casting(this.entity);
         CloverGrimoires.Move move = c == null ? null : CloverGrimoires.move(c.moveId());
         return move == null
            ? null
            : new FightBody.Cast(c.moveId(), c.startTick() + move.flipTick(), c.startTick() + move.glowTick(), c.launchTick(), c.impactTick(), c.endTick());
      }
   }

   @Override
   public int swingTicks() {
      if (this.entity instanceof ServerPlayer player) {
         MeleeComboChain.State melee = CloverMeleeCombo.state(player);
         long now = player.level().getGameTime();
         if (melee.active(now)) {
            return (int)(melee.localFrames(now) / 3.0);
         }
      }

      CloverComboService.Running combo = CloverComboService.running(this.entity);
      if (combo != null) {
         return (int)Math.max(0L, this.entity.level().getGameTime() - combo.startTick());
      } else {
         return this.entity.swinging ? Math.max(0, this.entity.swingTime) : -1;
      }
   }

   @Override
   public boolean opening() {
      return HitStun.opening(this.entity);
   }

   @Override
   public boolean breakoutDue() {
      return HitStun.breakoutDue(this.entity);
   }

   @Override
   public boolean yielded() {
      return Combat.claimOf(this.entity).over();
   }

   @Override
   public boolean blocked() {
      return this.entity.horizontalCollision;
   }

   @Override
   public void moveTo(Vec3 point, double blocksPerSecond) {
      Mob mob = this.mob();
      double dist = FootworkRules.distance(this.pos(), point);
      if (dist < 0.4) {
         this.halt();
      } else {
         double speed = FootworkRules.speed(blocksPerSecond, mob.getAttributeValue(Attributes.MOVEMENT_SPEED));
         mob.setXxa(0.0F);
         Vec3 ahead = this.pos().add(FootworkRules.flat(point.subtract(this.pos())).scale(Math.min(dist, 1.5)));
         if (dist < 7.0 && Math.abs(point.y - mob.getY()) < 2.5 && McArena.walkable(mob, ahead)) {
            mob.getNavigation().stop();
            mob.getMoveControl().setWantedPosition(point.x, point.y, point.z, speed);
         } else {
            long now = mob.level().getGameTime();
            Vec3 nav = dist > 14.0 ? this.pos().add(FootworkRules.flat(point.subtract(this.pos())).scale(14.0)) : point;
            if (now - this.pathAt < 8L && !mob.getNavigation().isDone()) {
               mob.getNavigation().setSpeedModifier(speed);
            } else {
               this.pathAt = now;
               if (!mob.getNavigation().moveTo(nav.x, nav.y, nav.z, speed) && McArena.walkable(mob, ahead)) {
                  mob.getMoveControl().setWantedPosition(ahead.x, ahead.y, ahead.z, speed);
               }
            }
         }
      }
   }

   @Override
   public void strafe(Vec3 face, Vec3 point, double blocksPerSecond) {
      this.mob().getNavigation().stop();
      this.face(FootworkRules.yaw(this.pos(), face), 20.0);
      Vec3 to = FootworkRules.flat(point.subtract(this.pos()));
      Vec3 front = FootworkRules.direction(this.yaw());
      double input = Math.min(1.0, blocksPerSecond / 3.2);
      this.mob().getMoveControl().strafe((float)(to.dot(front) * input), (float)((to.x * front.z - to.z * front.x) * input));
   }

   @Override
   public void face(float yaw, double degrees) {
      float turned = Mth.approachDegrees(this.entity.getYRot(), yaw, (float)degrees);
      this.entity.setYRot(turned);
      this.entity.setYBodyRot(turned);
      this.entity.setYHeadRot(turned);
   }

   @Override
   public void halt() {
      Mob mob = this.mob();
      mob.getNavigation().stop();
      mob.getMoveControl().setWait();
      mob.setXxa(0.0F);
      mob.setZza(0.0F);
   }

   @Override
   public void drive(Vec3 step) {
      if (this.hopping) {
         this.hopping = false;
         float way = Mth.wrapDegrees(FootworkRules.yaw(Vec3.ZERO, step) - this.entity.getYRot());
         this.stance = this.stance.act(3, this.entity.level().getGameTime(), way);
      }

      this.entity.setDeltaMovement(step.x, this.entity.getDeltaMovement().y, step.z);
   }

   @Override
   public void jump(double up) {
      Vec3 v = this.entity.getDeltaMovement();
      this.entity.setDeltaMovement(v.x, up, v.z);
      this.entity.hurtMarked = true;
   }

   @Override
   public void actionBeat(FighterDef.Option option, Action.Beat beat, int windup) {
      String kit = Combat.claimOf(this.entity).kit();
      FighterDef def = FighterDefs.get().kit(kit);
      if (def != null && FighterLooks.syncsLoadout(kit)) {
         long now = this.entity.level().getGameTime();
         if (beat == Action.Beat.BEGIN) {
            this.optionEmptyTicks = 0;
            this.stance = this.stance.option(def.id(), option.id(), now, windup, false);
         }

         if (beat == Action.Beat.LAUNCH || beat == Action.Beat.FINISH) {
            this.optionEmptyTicks = 0;
            this.stance = this.stance.option(def.id(), option.id(), this.stance.optionSince(), windup, beat == Action.Beat.LAUNCH);
         }
      }

      if (beat == Action.Beat.BEGIN) {
         JsonArray preparation = RoadFighterAudio.preparation(kit, option.id());
         if (preparation != null) {
            this.roadAudio().prepare(this.entity, kit, preparation);
         }
      }

      if (RoadFighterAudio.scoresOption(kit, option.id())) {
         this.roadAudio().option(this.entity, option, beat);
      }

      this.actionBeat(option.kind(), beat);
   }

   RoadFighterAudio roadAudio() {
      if (this.roadAudio == null) {
         this.roadAudio = new RoadFighterAudio();
      }

      return this.roadAudio;
   }

   @Override
   public void actionBeat(String kind, Action.Beat beat) {
      if (this.entity instanceof CloverBeast beast && beast.boarSounds() != null) {
         beast.boarSounds().action(kind, beat);
      }
      int act = switch (kind) {
         case "guard" -> 1;
         case "parry", "counter" -> 2;
         case "sidestep" -> 3;
         default -> 0;
      };
      if (act != 0) {
         if (beat == Action.Beat.LAUNCH) {
            this.hopping = act == 3;
            if (!this.hopping) {
               this.stance = this.stance.act(act, this.entity.level().getGameTime(), 0.0F);
            }
         } else if ((beat == Action.Beat.FINISH || beat == Action.Beat.INTERRUPT) && this.stance.act() != 0) {
            this.hopping = false;
            this.stance = this.stance.act(0, this.entity.level().getGameTime(), 0.0F);
         }
      }
   }

   void syncStance(boolean engaged, String option, long punishUntil) {
      String kit = Combat.claimOf(this.entity).kit();
      if (FighterLooks.road(kit)) {
         this.roadAudio().tick(this.entity, kit);
      }

      if (FighterLooks.syncsLoadout(kit)) {
         FighterDef def = FighterDefs.get().kit(kit);
         if (def != null) {
            if (this.stance.act() == 1 && this.shieldVisualTicks == 0 && !HitStun.guarding(this.entity) && !HitStun.shielded(this.entity)) {
               long nowTick = this.entity.level().getGameTime();
               boolean immediate = !this.entity.isAlive() || HitStun.isStunned(this.entity) || HitStun.staggered(this.entity) || Binds.isBound(this.entity);
               if (FighterPoseRules.shouldExitShieldStance(nowTick - this.stance.since(), immediate)) {
                  this.stance = this.stance.act(0, nowTick, 0.0F);
               }
            }

            if (this.stance.kit().isEmpty()) {
               this.optionEmptyTicks = 0;
               this.stance = this.stance.option(def.id(), "", 0L, 0, false);
            } else if (!this.stance.option().equals(option)) {
               if (option.isEmpty()) {
                  boolean interrupted = !this.entity.isAlive()
                     || Combat.claimOf(this.entity).over()
                     || HitStun.isStunned(this.entity)
                     || HitStun.staggered(this.entity)
                     || Binds.isBound(this.entity);
                  this.optionEmptyTicks++;
                  if (!FighterPoseRules.shouldHoldClearedOption(this.optionEmptyTicks, interrupted)) {
                     this.stance = this.stance.option(def.id(), "", 0L, 0, false);
                  }
               } else {
                  this.optionEmptyTicks = 0;
                  this.stance = this.stance.option(def.id(), "", 0L, 0, false);
               }
            } else {
               this.optionEmptyTicks = 0;
            }
         }
      }

      if (!(this.entity instanceof CloverBeast)) {
         if (this.entity.isAlive()) {
            if (Combat.claimOf(this.entity).over()) {
               this.clearStance();
            } else {
               this.stance = this.stance.engaged(engaged).punish(this.entity.level().getGameTime(), punishUntil);
               if (!this.stance.equals(this.entity.getExistingDataOrNull(CloverAttachments.FIGHTER_STANCE))) {
                  this.entity.setData(CloverAttachments.FIGHTER_STANCE, this.stance);
               }
            }
         }
      }
   }

   void syncPhase(@Nullable PhaseRules.Shown shown) {
      if (shown != null) {
         FighterClaim claim = Combat.claimOf(this.entity);
         if (this.entity.isAlive() && !claim.over()) {
            long now = this.entity.level().getGameTime();
            FighterPhase old = FighterPhase.of(this.entity);
            FighterPhase next = old != null && old.index() == shown.index()
               ? old
               : new FighterPhase(claim.kit(), shown.index(), shown.stance(), now, old == null ? null : old.arena());
            if (shown.arena() != this.arenaDef) {
               this.arenaDef = shown.arena();
               this.arenaFrom = now;
               next = next.arena(null);
            }

            if (this.arenaDef != null && next.arena() == null) {
               CastStartPayload cast = CloverCastService.placed(this.entity);
               CloverCastService.Running running = CloverCastService.casting(this.entity);
               if (cast != null
                  && running != null
                  && now > running.launchTick()
                  && cast.startTick() >= this.arenaFrom
                  && this.arenaDef.sword().equals(cast.moveId())) {
                  Vec3 center = new Vec3(cast.origin().x, cast.groundY(), cast.origin().z);
                  next = next.arena(
                     new FighterPhase.Arena(
                        center,
                        cast.yaw(),
                        this.arenaDef.swords(),
                        this.arenaDef.radius(),
                        this.arenaDef.sword(),
                        this.arenaDef.dim(),
                        cast.startTick() + this.arenaDef.delay()
                     )
                  );
               }
            }

            if (!next.equals(old)) {
               this.entity.setData(CloverAttachments.FIGHTER_PHASE, next);
            }
         } else {
            this.clearPhase();
         }
      }
   }

   private void clearPhase() {
      FighterPhase.clear(this.entity);
      this.arenaDef = null;
   }

   void clearStance() {
      this.clearPhase();
      if (this.entity.hasData(CloverAttachments.FIGHTER_STANCE)) {
         this.entity.removeData(CloverAttachments.FIGHTER_STANCE);
      }
   }

   @Override
   public void playAction(String clip, boolean rootMotion) {
      if (this.entity instanceof CloverBeast beast) {
         beast.playAction(clip, rootMotion);
      }
   }

   @Override
   public void stopAction() {
      if (this.entity instanceof CloverBeast beast) {
         beast.stopAction();
      }
   }

   @Override
   public void playCombo(String comboId, int step) {
      CloverComboService.play(this.entity, comboId, step);
   }

   @Override
   public void playCombo(String comboId, int step, double travel) {
      CloverComboService.play(this.entity, comboId, step, travel);
   }

   @Override
   public void stopCombo() {
      CloverComboService.stop(this.entity);
   }

   @Override
   public void mode(String moveId, boolean on) {
      CloverModeService.setNpcMode(this.entity, moveId, on);
   }

   @Override
   public void dropMode(String moveId) {
      CloverModeService.dropNpcMode(this.entity, moveId);
   }

   @Override
   public boolean held(String moveId) {
      return CloverModeService.held(this.entity, moveId);
   }

   @Override
   public void free(FightBody friend) {
      Binds.free(((McBody)friend).entity);
   }

   @Override
   public boolean startCast(String moveId, Supplier<Vec3> aim) {
      return CombatTable.get().thrown().containsKey(moveId) && !HideoutScrollRules.usesScroll(this.kit(), moveId)
         ? FighterThrows.start(this.entity, moveId, aim)
         : CloverCastService.tryCastNpc(this.entity, moveId, aim);
   }

   @Override
   public boolean playsAuthoritativeCasts() {
      return true;
   }

   @Override
   public void cancelCast() {
      FighterThrows.interrupt(this.entity);
      CloverCastService.cancel(this.entity);
   }

   @Override
   public void tell(TellShape shape, int ticks) {
      this.tell(shape, ticks, 0);
   }

   @Override
   public void tell(TellShape shape, int ticks, int holdTicks) {
      Tells.sequence(this.entity, shape, ticks, holdTicks);
      if (ticks > 0) {
         RoadEncounters.tell(this.entity, shape, ticks);
      }

      if (ticks > 0 && this.entity instanceof CloverBeast beast && beast.boarSounds() != null) {
         beast.boarSounds().warn();
      }
   }

   @Override
   public boolean showStep(String move, TellShape mark, int age, int remaining) {
      if (!CloverCastService.showNpcStep(this.entity, move, mark.origin(), age)) {
         return false;
      } else {
         Tells.show(this.entity, mark, remaining, move);
         return true;
      }
   }

   @Override
   public void dropTell() {
      Tells.interrupt(this.entity);
   }

   @Override
   public boolean strike(FightBody victim, Strike strike) {
      return victim instanceof DecoyBody decoy
         ? MirrorMasqueradeSpell.onDirectHit(decoy.copy, this.entity)
         : victim instanceof McBody other && Combat.strike(this.entity, other.entity, strike);
   }

   @Override
   public void hyperArmour(int ticks) {
      HitStun.fighterAttackArmour(this.entity, this.until(ticks));
   }

   @Override
   public void guard(int ticks) {
      HitStun.guard(this.entity, this.until(ticks));
      this.crouch(ticks > 0);
   }

   @Override
   public void parry(int ticks) {
      HitStun.parry(this.entity, this.until(ticks));
      this.crouch(ticks > 0);
   }

   private void crouch(boolean on) {
      if (!(this.entity instanceof CloverBeast)) {
         this.entity.setPose(on ? Pose.CROUCHING : Pose.STANDING);
      }
   }

   @Override
   public void open(int ticks) {
      HitStun.open(this.entity, ticks);
   }

   @Override
   public void stun(int ticks) {
      HitStun.stun(this.entity, ticks);
   }

   @Override
   public void breakout() {
      RoadFighterAudio.eventAt(this.entity, "breakout");
      HitStun.breakout(this.entity);
   }

   @Override
   public void heal(double amount) {
      this.entity.heal((float)amount);
   }

   @Override
   public void restoreTrialPhaseResources(double manaFraction, double hpFraction) {
      for (ServerPlayer player : FightGroups.participants(this.entity)) {
         CloverMana.returnTrialMana(player, manaFraction);
         player.heal((float)(player.getMaxHealth() * hpFraction));
      }
   }

   @Override
   public void lightGuardContact() {
      if (this.entity.level() instanceof ServerLevel level) {
         Vec3 var5 = this.entity.getBoundingBox().getCenter().add(FootworkRules.flat(this.look()).scale(0.4));

         for (ServerPlayer viewer : FightGroups.participants(this.entity)) {
            level.sendParticles(viewer, LIGHT_GUARD, false, false, var5.x, var5.y, var5.z, 6, 0.16, 0.23, 0.12, 0.035);
         }
      }
   }
}
