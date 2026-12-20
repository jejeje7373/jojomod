package com.jojo.mod.entity.ai.social.events;

import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.HabitantSbrPersona;
import com.jojo.mod.entity.ai.social.MicroEventPlan;
import com.jojo.mod.entity.ai.social.MicroEventStep;
import com.jojo.mod.entity.ai.social.NpcMicroEvent;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.SbrRaceManager;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Random idle micro-event: a Habitante with APOSTADOR persona debates SBR odds with a nearby NPC,
 * tosses emerald coin particles, and either celebrates or grumbles at the end.
 */
public final class StreetBetEvent implements NpcMicroEvent {
   private static final ItemParticleOption EMERALD_PARTICLE =
      new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.EMERALD));

   @Override
   public String id() {
      return "street_bet";
   }

   @Override
   public Category category() {
      return Category.RANDOM_IDLE;
   }

   @Override
   public int weight() {
      return 16;
   }

   @Override
   public int minParticipants() {
      return 2;
   }

   @Override
   public int maxParticipants() {
      return 2;
   }

   @Override
   @Nullable
   public MicroEventPlan tryBuildPlan(ServerLevel level, AbstractSmartNpcEntity initiator, List<AbstractSmartNpcEntity> availableNearby) {
      if (availableNearby.isEmpty()) {
         return null;
      }

      AbstractSmartNpcEntity bettor = null;
      AbstractSmartNpcEntity other = null;

      if (isBettor(initiator)) {
         bettor = initiator;
         other = availableNearby.get(initiator.getRandom().nextInt(availableNearby.size()));
      } else {
         for (AbstractSmartNpcEntity cand : availableNearby) {
            if (isBettor(cand)) {
               bettor = cand;
               other = initiator;
               break;
            }
         }
      }

      if (bettor == null || other == null) {
         return null;
      }

      RandomSource random = initiator.getRandom();
      String favorite = pickFavoriteName(level, bettor, random);
      String rival = favorite.equals("Diego Brando") ? "Gyro Zeppeli" : "Diego Brando";
      boolean celebrate = random.nextBoolean();

      String line1 = "¡Pongo tres esmeraldas a que " + favorite + " lidera la Steel Ball Run en esta etapa!";
      String line2 = "¿En serio? Yo veo a " + rival + " mucho más rápido en las curvas del cañón.";
      String line3 = celebrate
         ? "¡Trato hecho! ¡Cuando cobre mi apuesta invito la ronda en el saloon!"
         : "Bah... siempre dudas de mis corazonadas. ¡La próxima me subes la cuota!";

      final AbstractSmartNpcEntity bettorRef = bettor;
      List<MicroEventStep> steps = List.of(
         MicroEventStep.builder(0, 1, line1)
            .bubbleDuration(80)
            .delayAfter(50)
            .nearbyChat(true)
            .particle(EMERALD_PARTICLE, 5)
            .pitch(1.10F)
            .jump(true)
            .onExecute(active -> level.playSound(
               null, bettorRef.getX(), bettorRef.getY(), bettorRef.getZ(),
               SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.NEUTRAL, 0.35F, 1.35F
            ))
            .build(),
         MicroEventStep.builder(1, 0, line2)
            .bubbleDuration(78)
            .delayAfter(46)
            .nearbyChat(true)
            .particle(ParticleTypes.NOTE, 2)
            .pitch(1.0F)
            .build(),
         MicroEventStep.builder(0, 1, line3)
            .bubbleDuration(80)
            .delayAfter(44)
            .nearbyChat(true)
            .particle(celebrate ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.ANGRY_VILLAGER, 4)
            .pitch(celebrate ? 1.16F : 0.90F)
            .jump(celebrate)
            .build()
      );

      return new MicroEventPlan(this, List.of(bettor, other), steps, null, null);
   }

   private static boolean isBettor(AbstractSmartNpcEntity npc) {
      return npc instanceof HabitantEntity hab
         && !hab.isSecretEnemy()
         && hab.getSbrPersona() == HabitantSbrPersona.APOSTADOR;
   }

   private static String pickFavoriteName(ServerLevel level, AbstractSmartNpcEntity bettor, RandomSource random) {
      String activeLeader = SbrRaceManager.getActiveRaceLeaderNameNearby(level, bettor.position(), 256.0);
      if (!activeLeader.isEmpty() && random.nextFloat() < 0.70F) {
         return activeLeader;
      }
      return random.nextBoolean() ? "Gyro Zeppeli" : "Diego Brando";
   }
}
