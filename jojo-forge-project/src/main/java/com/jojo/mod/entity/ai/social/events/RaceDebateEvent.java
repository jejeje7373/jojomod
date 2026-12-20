package com.jojo.mod.entity.ai.social.events;

import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.social.MicroEventPlan;
import com.jojo.mod.entity.ai.social.MicroEventStep;
import com.jojo.mod.entity.ai.social.NpcMicroEvent;
import com.jojo.mod.mob.SbrRaceManager;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

/**
 * World-condition micro-event: while the Steel Ball Run is active nearby or right after a racer
 * passes through, groups of 2-4 NPCs gather briefly to debate the current leader.
 */
public final class RaceDebateEvent implements NpcMicroEvent {
   private static final long RECENT_RACER_WINDOW_TICKS = 400L; // 20 seconds

   @Override
   public String id() {
      return "race_debate";
   }

   @Override
   public Category category() {
      return Category.WORLD_CONDITION;
   }

   @Override
   public int weight() {
      return 15;
   }

   @Override
   public int minParticipants() {
      return 2;
   }

   @Override
   public int maxParticipants() {
      return 4;
   }

   @Override
   public double searchRadius() {
      return 9.0;
   }

   @Override
   @Nullable
   public MicroEventPlan tryBuildPlan(ServerLevel level, AbstractSmartNpcEntity initiator, List<AbstractSmartNpcEntity> availableNearby) {
      if (availableNearby.isEmpty()) {
         return null;
      }

      boolean activeRace = SbrRaceManager.isAnyRaceActiveNearby(level, initiator.position(), 160.0);
      String leaderName = SbrRaceManager.getActiveRaceLeaderNameNearby(level, initiator.position(), 256.0);
      boolean recentlySawRacer = (level.getGameTime() - initiator.getLastRacerSeenTick()) <= RECENT_RACER_WINDOW_TICKS;

      if (!activeRace && leaderName.isEmpty() && !recentlySawRacer) {
         return null;
      }

      if (leaderName.isEmpty()) {
         leaderName = initiator.getLastSeenLeaderName();
      }
      if (leaderName.isEmpty()) {
         leaderName = initiator.getRandom().nextBoolean() ? "Gyro Zeppeli" : "Diego Brando";
      }

      RandomSource random = initiator.getRandom();
      int targetSize = Math.min(this.maxParticipants(), Math.min(availableNearby.size() + 1, 2 + random.nextInt(3)));
      List<AbstractSmartNpcEntity> group = new ArrayList<>(targetSize);
      group.add(initiator);
      for (AbstractSmartNpcEntity cand : availableNearby) {
         if (group.size() >= targetSize) {
            break;
         }
         group.add(cand);
      }

      String[] templates = new String[]{
         "¡¿Visteis el ritmo que lleva " + leaderName + "?! ¡Va volando en la punta!",
         "Si " + leaderName + " mantiene ese paso hasta el cañón, nadie lo alcanza hoy.",
         "¡Cuidado que el pelotón viene apretando fuerte detrás de " + leaderName + "!",
         "¡Qué etapa de la Steel Ball Run estamos viviendo!"
      };

      int stepCount = Math.min(group.size() >= 3 ? 4 : 3, templates.length);
      List<MicroEventStep> steps = new ArrayList<>(stepCount);
      for (int i = 0; i < stepCount; i++) {
         int speakerIdx = i % group.size();
         int listenerIdx = (speakerIdx + 1) % group.size();
         steps.add(
            MicroEventStep.builder(speakerIdx, listenerIdx, templates[i])
               .bubbleDuration(78)
               .delayAfter(44)
               .nearbyChat(true)
               .particle(i % 2 == 0 ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.NOTE, 3)
               .pitch(1.12F)
               .jump(i == 0 || i == stepCount - 1)
               .swingArm(true)
               .build()
         );
      }

      return new MicroEventPlan(this, group, steps, null, null);
   }
}
