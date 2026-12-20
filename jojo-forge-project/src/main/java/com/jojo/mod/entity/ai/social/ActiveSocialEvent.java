package com.jojo.mod.entity.ai.social;

import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.ModSmartBrainRegistry;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.phys.Vec3;
import net.tslat.smartbrainlib.util.BrainUtils;

/**
 * Server-side state machine running a single social micro-event among 2-4 smart NPCs.
 */
public final class ActiveSocialEvent {
   public enum Phase {
      APPROACHING,
      PERFORMING,
      FINISHING,
      ENDED
   }

   private static final int MAX_APPROACH_TICKS = 100;
   private static final int FINISH_HOLD_TICKS = 30;
   private static final double MAX_MEMBER_DISTANCE_SQ = 196.0; // 14 blocks
   private static final double PLAYER_PRESENCE_RADIUS = 40.0;

   private final UUID instanceId = UUID.randomUUID();
   private final ServerLevel level;
   private final MicroEventPlan plan;
   private Phase phase = Phase.APPROACHING;
   private int phaseTicks = 0;
   private int stepIndex = 0;
   private int stepWaitTicks = 0;

   public ActiveSocialEvent(ServerLevel level, MicroEventPlan plan) {
      this.level = level;
      this.plan = plan;
   }

   public UUID getInstanceId() {
      return this.instanceId;
   }

   public ServerLevel getLevel() {
      return this.level;
   }

   public MicroEventPlan getPlan() {
      return this.plan;
   }

   public List<AbstractSmartNpcEntity> getParticipants() {
      return this.plan.participants();
   }

   public Phase getPhase() {
      return this.phase;
   }

   @Nullable
   public LivingEntity getFocusEntity() {
      return this.plan.focusEntity();
   }

   public void onStart() {
      List<AbstractSmartNpcEntity> participants = this.plan.participants();
      int totalSteps = this.plan.steps().size();
      AbstractSmartNpcEntity initiator = participants.get(0);
      AbstractSmartNpcEntity primaryPartner = participants.size() > 1 ? participants.get(1) : initiator;

      for (int i = 0; i < participants.size(); i++) {
         AbstractSmartNpcEntity npc = participants.get(i);
         if (npc.isSleeping()) {
            npc.stopSleeping();
         }
         ActiveMicroEventState state = new ActiveMicroEventState(
            this.instanceId,
            this.plan.event().id(),
            0,
            totalSteps,
            i == 0
         );
         BrainUtils.setMemory(npc, ModSmartBrainRegistry.ACTIVE_MICRO_EVENT.get(), state);
         AbstractSmartNpcEntity partnerRef = (i == 0) ? primaryPartner : initiator;
         BrainUtils.setMemory(npc, ModSmartBrainRegistry.SOCIAL_PARTNER.get(), partnerRef);
      }
   }

   /**
    * Advances the event by one server tick. Returns false once completed or interrupted.
    */
   public boolean tick() {
      if (this.phase == Phase.ENDED) {
         return false;
      }

      UUID interruptedBy = this.findInterruptedParticipant();
      if (interruptedBy != null) {
         this.cleanup(false, interruptedBy);
         return false;
      }

      if (!NpcEventCoordinator.hasPlayerWithin(this.level, this.plan.participants().get(0).position(), PLAYER_PRESENCE_RADIUS)) {
         this.cleanup(false, null);
         return false;
      }

      this.phaseTicks++;
      switch (this.phase) {
         case APPROACHING -> this.tickApproaching();
         case PERFORMING -> this.tickPerforming();
         case FINISHING -> this.tickFinishing();
         case ENDED -> {
            return false;
         }
      }

      return this.phase != Phase.ENDED;
   }

   private void tickApproaching() {
      List<AbstractSmartNpcEntity> participants = this.plan.participants();
      if (this.phaseTicks > MAX_APPROACH_TICKS) {
         this.cleanup(false, null);
         return;
      }

      boolean allReady = true;
      if (participants.size() == 2) {
         AbstractSmartNpcEntity a = participants.get(0);
         AbstractSmartNpcEntity b = participants.get(1);
         double distSq = a.distanceToSqr(b);

         BrainUtils.setMemory(a, MemoryModuleType.LOOK_TARGET, new EntityTracker(b, true));
         BrainUtils.setMemory(b, MemoryModuleType.LOOK_TARGET, new EntityTracker(a, true));

         if (distSq > 9.61) { // > 3.1 blocks
            allReady = false;
            BrainUtils.setMemory(a, MemoryModuleType.WALK_TARGET, new WalkTarget(b, 0.90F, 2));
            BrainUtils.setMemory(b, MemoryModuleType.WALK_TARGET, new WalkTarget(a, 0.90F, 2));
         } else {
            if (distSq < 3.24) { // < 1.8 blocks -> stop pushing
               BrainUtils.clearMemory(a, MemoryModuleType.WALK_TARGET);
               BrainUtils.clearMemory(b, MemoryModuleType.WALK_TARGET);
               a.getNavigation().stop();
               b.getNavigation().stop();
            } else {
               BrainUtils.clearMemory(a, MemoryModuleType.WALK_TARGET);
               BrainUtils.clearMemory(b, MemoryModuleType.WALK_TARGET);
            }
         }
      } else {
         Vec3 centroid = this.computeCentroid(participants);
         for (int i = 0; i < participants.size(); i++) {
            AbstractSmartNpcEntity npc = participants.get(i);
            AbstractSmartNpcEntity lookTarget = participants.get(i == 0 ? 1 : 0);
            BrainUtils.setMemory(npc, MemoryModuleType.LOOK_TARGET, new EntityTracker(lookTarget, true));

            if (npc.position().distanceToSqr(centroid) > 10.89) { // > 3.3 blocks from centroid
               allReady = false;
               BrainUtils.setMemory(npc, MemoryModuleType.WALK_TARGET, new WalkTarget(centroid, 0.92F, 2));
            } else {
               BrainUtils.clearMemory(npc, MemoryModuleType.WALK_TARGET);
            }
         }
      }

      if (allReady) {
         for (AbstractSmartNpcEntity npc : participants) {
            BrainUtils.clearMemory(npc, MemoryModuleType.WALK_TARGET);
            npc.getNavigation().stop();
         }
         this.phase = Phase.PERFORMING;
         this.phaseTicks = 0;
         this.stepIndex = 0;
         this.stepWaitTicks = 6;
      }
   }

   private void tickPerforming() {
      List<AbstractSmartNpcEntity> participants = this.plan.participants();
      List<MicroEventStep> steps = this.plan.steps();

      for (AbstractSmartNpcEntity npc : participants) {
         BrainUtils.clearMemory(npc, MemoryModuleType.WALK_TARGET);
      }

      if (this.stepIndex >= steps.size()) {
         this.phase = Phase.FINISHING;
         this.phaseTicks = 0;
         return;
      }

      if (this.stepWaitTicks > 0) {
         this.stepWaitTicks--;
         return;
      }

      MicroEventStep step = steps.get(this.stepIndex);
      int speakerIdx = Math.max(0, Math.min(participants.size() - 1, step.speakerIndex()));
      AbstractSmartNpcEntity speaker = participants.get(speakerIdx);

      LivingEntity gazeTarget;
      if (step.listenerIndex() >= 0 && step.listenerIndex() < participants.size() && step.listenerIndex() != speakerIdx) {
         gazeTarget = participants.get(step.listenerIndex());
      } else if (this.plan.focusEntity() != null && this.plan.focusEntity().isAlive()) {
         gazeTarget = this.plan.focusEntity();
      } else {
         gazeTarget = participants.get((speakerIdx + 1) % participants.size());
      }

      speaker.getLookControl().setLookAt(gazeTarget, 30.0F, 30.0F);
      BrainUtils.setMemory(speaker, MemoryModuleType.LOOK_TARGET, new EntityTracker(gazeTarget, true));

      for (int i = 0; i < participants.size(); i++) {
         if (i == speakerIdx) {
            continue;
         }
         AbstractSmartNpcEntity other = participants.get(i);
         LivingEntity otherLook = (step.listenerIndex() < 0 && this.plan.focusEntity() != null && this.plan.focusEntity().isAlive())
            ? this.plan.focusEntity()
            : speaker;
         other.getLookControl().setLookAt(otherLook, 30.0F, 30.0F);
         BrainUtils.setMemory(other, MemoryModuleType.LOOK_TARGET, new EntityTracker(otherLook, true));
      }

      if (step.swingArm()) {
         speaker.swing(InteractionHand.MAIN_HAND, true);
      }
      if (step.jump() && speaker.onGround()) {
         speaker.getJumpControl().jump();
      }
      if (step.particle() != null && step.particleCount() > 0) {
         this.level.sendParticles(
            step.particle(),
            speaker.getX(),
            speaker.getY() + 1.95,
            speaker.getZ(),
            step.particleCount(),
            0.25,
            0.25,
            0.25,
            0.02
         );
      }

      if (!step.line().isEmpty()) {
         speaker.speakAmbientSocialLine(
            step.line(),
            step.bubbleDurationTicks(),
            step.voicePitchMultiplier(),
            this.instanceId,
            step.sendNearbyChat()
         );
      }

      if (step.onExecute() != null) {
         step.onExecute().accept(this);
      }

      this.stepIndex++;
      for (AbstractSmartNpcEntity npc : participants) {
         ActiveMicroEventState current = BrainUtils.getMemory(npc, ModSmartBrainRegistry.ACTIVE_MICRO_EVENT.get());
         if (current != null) {
            BrainUtils.setMemory(npc, ModSmartBrainRegistry.ACTIVE_MICRO_EVENT.get(), current.withStep(this.stepIndex));
         }
      }

      if (this.stepIndex >= steps.size()) {
         this.phase = Phase.FINISHING;
         this.phaseTicks = 0;
      } else {
         this.stepWaitTicks = step.delayAfterTicks();
      }
   }

   private void tickFinishing() {
      if (this.phaseTicks < FINISH_HOLD_TICKS) {
         return;
      }
      this.cleanup(true, null);
   }

   public void cancel(@Nullable UUID interruptedNpcUuid) {
      if (this.phase == Phase.ENDED) {
         return;
      }
      this.cleanup(false, interruptedNpcUuid);
   }

   private void cleanup(boolean completed, @Nullable UUID interruptedNpcUuid) {
      if (this.phase == Phase.ENDED) {
         return;
      }
      this.phase = Phase.ENDED;

      long now = this.level.getGameTime();
      List<AbstractSmartNpcEntity> participants = this.plan.participants();

      for (AbstractSmartNpcEntity npc : participants) {
         if (npc == null) {
            continue;
         }
         if (!npc.isRemoved() && npc.getBrain() != null) {
            BrainUtils.clearMemory(npc, ModSmartBrainRegistry.ACTIVE_MICRO_EVENT.get());
            BrainUtils.clearMemory(npc, ModSmartBrainRegistry.SOCIAL_PARTNER.get());

            boolean isInterrupted = interruptedNpcUuid != null && interruptedNpcUuid.equals(npc.getUUID());
            boolean busyElsewhere = npc.isConversingWithPlayer() || npc.isFleeingNow() || npc.getTarget() != null;
            if (!completed && !isInterrupted && !busyElsewhere) {
               BrainUtils.clearMemory(npc, MemoryModuleType.WALK_TARGET);
               npc.getNavigation().stop();
            }
         }
      }

      if (completed) {
         if (this.plan.onComplete() != null) {
            this.plan.onComplete().accept(this);
         }
         int minCd = Math.max(200, this.plan.minCooldownTicks());
         int maxCd = Math.max(minCd, this.plan.maxCooldownTicks());
         for (AbstractSmartNpcEntity npc : participants) {
            if (npc != null && npc.isAlive()) {
               int cd = minCd + (maxCd > minCd ? npc.getRandom().nextInt(maxCd - minCd + 1) : 0);
               npc.applySocialCooldown(now, cd);
            }
         }
      } else {
         for (AbstractSmartNpcEntity npc : participants) {
            if (npc == null || !npc.isAlive()) {
               continue;
            }
            boolean isInterrupted = interruptedNpcUuid != null && interruptedNpcUuid.equals(npc.getUUID());
            boolean inCombatOrChat = npc.isConversingWithPlayer() || npc.isFleeingNow() || npc.getTarget() != null;
            if (!isInterrupted && !inCombatOrChat) {
               int retryCd = 160 + npc.getRandom().nextInt(80);
               npc.applySocialCooldown(now, retryCd);
            }
         }
      }
   }

   @Nullable
   private UUID findInterruptedParticipant() {
      List<AbstractSmartNpcEntity> participants = this.plan.participants();
      if (participants.isEmpty()) {
         return UUID.randomUUID();
      }
      AbstractSmartNpcEntity initiator = participants.get(0);
      for (AbstractSmartNpcEntity npc : participants) {
         if (npc == null || !npc.isAlive() || npc.isRemoved()) {
            return npc != null ? npc.getUUID() : initiator.getUUID();
         }
         if (npc.isConversingWithPlayer()
            || npc.isCinematicFrozen()
            || npc.isHostileToPlayers()
            || npc.isFleeingNow()
            || npc.isSleeping()
            || npc.isBusyWithCompanion()
            || npc.isTemporaryFollowing()
            || npc.isRaceCheerForced()
            || npc.getTarget() != null) {
            return npc.getUUID();
         }
         if (npc.getBrain() != null) {
            if (BrainUtils.hasMemory(npc, MemoryModuleType.ATTACK_TARGET)
               || BrainUtils.hasMemory(npc, ModSmartBrainRegistry.NEARBY_DANGER.get())
               || BrainUtils.hasMemory(npc, ModSmartBrainRegistry.NEARBY_SBR_RACER.get())) {
               return npc.getUUID();
            }
         }
         if (npc != initiator && npc.distanceToSqr(initiator) > MAX_MEMBER_DISTANCE_SQ) {
            return npc.getUUID();
         }
      }
      return null;
   }

   private Vec3 computeCentroid(List<AbstractSmartNpcEntity> participants) {
      double sx = 0.0;
      double sy = 0.0;
      double sz = 0.0;
      for (AbstractSmartNpcEntity npc : participants) {
         sx += npc.getX();
         sy += npc.getY();
         sz += npc.getZ();
      }
      double count = participants.size();
      return new Vec3(sx / count, sy / count, sz / count);
   }
}
