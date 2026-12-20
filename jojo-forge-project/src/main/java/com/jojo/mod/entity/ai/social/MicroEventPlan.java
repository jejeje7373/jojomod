package com.jojo.mod.entity.ai.social;

import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import java.util.List;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;

/**
 * Concrete execution plan built by an NpcMicroEvent for a specific group of NPCs.
 */
public record MicroEventPlan(
   NpcMicroEvent event,
   List<AbstractSmartNpcEntity> participants,
   List<MicroEventStep> steps,
   @Nullable LivingEntity focusEntity,
   @Nullable Consumer<ActiveSocialEvent> onComplete,
   int minCooldownTicks,
   int maxCooldownTicks
) {
   public static final int DEFAULT_MIN_COOLDOWN_TICKS = 600;  // 30s
   public static final int DEFAULT_MAX_COOLDOWN_TICKS = 1800; // 90s

   public MicroEventPlan(
      NpcMicroEvent event,
      List<AbstractSmartNpcEntity> participants,
      List<MicroEventStep> steps,
      @Nullable LivingEntity focusEntity,
      @Nullable Consumer<ActiveSocialEvent> onComplete
   ) {
      this(event, participants, steps, focusEntity, onComplete, DEFAULT_MIN_COOLDOWN_TICKS, DEFAULT_MAX_COOLDOWN_TICKS);
   }
}
