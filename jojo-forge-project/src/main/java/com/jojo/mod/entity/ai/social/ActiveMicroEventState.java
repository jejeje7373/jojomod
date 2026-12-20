package com.jojo.mod.entity.ai.social;

import java.util.UUID;

/**
 * Snapshot stored in Brain memory (ACTIVE_MICRO_EVENT) representing an NPC's active social micro-event.
 */
public record ActiveMicroEventState(
   UUID instanceId,
   String eventId,
   int step,
   int totalSteps,
   boolean initiator
) {
   public ActiveMicroEventState withStep(int nextStep) {
      return new ActiveMicroEventState(this.instanceId, this.eventId, nextStep, this.totalSteps, this.initiator);
   }
}
