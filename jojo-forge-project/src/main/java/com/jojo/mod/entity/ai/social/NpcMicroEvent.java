package com.jojo.mod.entity.ai.social;

import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;

/**
 * Extensible contract for NPC-to-NPC ambient micro-events (both random idle and world-conditional).
 */
public interface NpcMicroEvent {
   enum Category {
      WORLD_CONDITION,
      RANDOM_IDLE
   }

   String id();

   Category category();

   int weight();

   int minParticipants();

   int maxParticipants();

   default double searchRadius() {
      return 8.0;
   }

   @Nullable
   MicroEventPlan tryBuildPlan(ServerLevel level, AbstractSmartNpcEntity initiator, List<AbstractSmartNpcEntity> availableNearby);
}
