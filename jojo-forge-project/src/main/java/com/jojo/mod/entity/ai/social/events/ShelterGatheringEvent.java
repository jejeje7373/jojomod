package com.jojo.mod.entity.ai.social.events;

import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.sensor.NpcEnvironmentSensor;
import com.jojo.mod.entity.ai.social.MicroEventPlan;
import com.jojo.mod.entity.ai.social.MicroEventStep;
import com.jojo.mod.entity.ai.social.NpcMicroEvent;
import com.jojo.mod.mob.HabitantEntity;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

/**
 * World-condition micro-event: during rain, thunder, or night, NPCs taking shelter near each other
 * exchange remarks about the weather or night watch.
 */
public final class ShelterGatheringEvent implements NpcMicroEvent {
   private static final String[][] STORM_LINES = new String[][]{
      {
         "¡Qué tormenta tan fuerte cayó sobre el pueblo!",
         "Menos mal que alcanzamos techo antes de que cayera otro rayo.",
         "Con suerte despejará para que sigan los jinetes al alba."
      },
      {
         "Este aguacero va a dejar barro hasta en los corrales.",
         "Prefiero esperar bajo viga seca que resbalar en el camino."
      }
   };

   private static final String[][] RAIN_LINES = new String[][]{
      {
         "Esta lluvia no da tregua... qué bien se está bajo techo.",
         "Sí, al menos limpia el polvo que levantaron los caballos.",
         "Tómate un respiro hasta que escampe."
      },
      {
         "¿Oyes caer la lluvia sobre el tejado?",
         "Mejor esperar aquí dentro a que pase el chaparrón."
      }
   };

   private static final String[][] NIGHT_LINES = new String[][]{
      {
         "La noche está tranquila, aunque conviene mantener las farolas encendidas.",
         "De acuerdo, de noche los caminos se vuelven traicioneros.",
         "Descansa bien en cuanto termine la ronda."
      },
      {
         "Qué silencio queda en la aldea cuando cae el sol.",
         "Sí, por suerte los vigilantes no pierden de vista la entrada."
      }
   };

   @Override
   public String id() {
      return "shelter_gathering";
   }

   @Override
   public Category category() {
      return Category.WORLD_CONDITION;
   }

   @Override
   public int weight() {
      return 10;
   }

   @Override
   public int minParticipants() {
      return 2;
   }

   @Override
   public int maxParticipants() {
      return 3;
   }

   @Override
   public double searchRadius() {
      return 7.5;
   }

   @Override
   @Nullable
   public MicroEventPlan tryBuildPlan(ServerLevel level, AbstractSmartNpcEntity initiator, List<AbstractSmartNpcEntity> availableNearby) {
      BlockPos pos = initiator.blockPosition();
      boolean thundering = NpcEnvironmentSensor.hasVisibleStorm(level, pos);
      boolean raining = NpcEnvironmentSensor.hasVisibleRain(level, pos);
      long dayTime = level.getDayTime() % 24000L;
      boolean isNight = dayTime >= 12500L && dayTime <= 23500L;

      if (!thundering && !raining && !isNight) {
         return null;
      }
      if (!isSheltered(level, initiator)) {
         return null;
      }

      List<AbstractSmartNpcEntity> sheltered = new ArrayList<>();
      sheltered.add(initiator);
      for (AbstractSmartNpcEntity cand : availableNearby) {
         if (isSheltered(level, cand)) {
            sheltered.add(cand);
            if (sheltered.size() >= this.maxParticipants()) {
               break;
            }
         }
      }
      if (sheltered.size() < this.minParticipants()) {
         return null;
      }

      RandomSource random = initiator.getRandom();
      String[][] pool = thundering ? STORM_LINES : (raining ? RAIN_LINES : NIGHT_LINES);
      String[] chosen = pool[random.nextInt(pool.length)];

      List<MicroEventStep> steps = new ArrayList<>(chosen.length);
      for (int i = 0; i < chosen.length; i++) {
         int speakerIdx = i % sheltered.size();
         int listenerIdx = (speakerIdx + 1) % sheltered.size();
         steps.add(
            MicroEventStep.builder(speakerIdx, listenerIdx, chosen[i])
               .bubbleDuration(80)
               .delayAfter(52)
               .nearbyChat(true)
               .particle(isNight ? ParticleTypes.NOTE : ParticleTypes.HAPPY_VILLAGER, 2)
               .pitch(0.94F)
               .swingArm(false)
               .build()
         );
      }

      return new MicroEventPlan(this, sheltered, steps, null, null);
   }

   private static boolean isSheltered(ServerLevel level, AbstractSmartNpcEntity npc) {
      if (!level.canSeeSky(npc.blockPosition().above())) {
         return true;
      }
      BlockPos home = npc.getHomePos();
      if (home != null && npc.blockPosition().distSqr(home) <= 36.0) {
         return true;
      }
      return npc instanceof HabitantEntity hab && hab.getRole().prefersNightWatch() && !level.isThundering();
   }
}
