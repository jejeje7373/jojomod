package com.jojo.mod.entity.ai.social.events;

import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.HabitantSbrPersona;
import com.jojo.mod.entity.ai.NpcIdentity;
import com.jojo.mod.entity.ai.social.MicroEventPlan;
import com.jojo.mod.entity.ai.social.MicroEventStep;
import com.jojo.mod.entity.ai.social.NpcMicroEvent;
import com.jojo.mod.mob.HabitantEntity;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * Random idle micro-event: a Habitante with PERIODISTA persona conducts a quick street interview
 * with another Habitante, Yefri, Fuko, or Silas.
 */
public final class QuickInterviewEvent implements NpcMicroEvent {
   private static final String[] JOURNALIST_QUESTIONS = new String[]{
      "Disculpe, ¿tiene un segundo para la crónica de la Steel Ball Run?",
      "¡Prensa de la etapa! ¿Qué opina del ambiente hoy en el pueblo?",
      "Una pregunta rápida para el diario: ¿qué espera de los corredores?"
   };

   private static final String[] JOURNALIST_CLOSINGS = new String[]{
      "¡Excelente cita! La pondré en la columna de mañana.",
      "Anotado palabra por palabra. ¡Muchas gracias por su tiempo!",
      "¡Gran declaración! Esto encantará a los lectores."
   };

   @Override
   public String id() {
      return "quick_interview";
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

      AbstractSmartNpcEntity journalist = null;
      AbstractSmartNpcEntity interviewee = null;

      if (isJournalist(initiator)) {
         journalist = initiator;
         interviewee = availableNearby.get(initiator.getRandom().nextInt(availableNearby.size()));
      } else {
         for (AbstractSmartNpcEntity cand : availableNearby) {
            if (isJournalist(cand)) {
               journalist = cand;
               interviewee = initiator;
               break;
            }
         }
      }

      if (journalist == null || interviewee == null) {
         return null;
      }

      RandomSource random = initiator.getRandom();
      String question = JOURNALIST_QUESTIONS[random.nextInt(JOURNALIST_QUESTIONS.length)];
      String answer = buildAnswerFor(interviewee, random);
      String closing = JOURNALIST_CLOSINGS[random.nextInt(JOURNALIST_CLOSINGS.length)];

      final AbstractSmartNpcEntity journalistRef = journalist;
      List<MicroEventStep> steps = List.of(
         MicroEventStep.builder(0, 1, question)
            .bubbleDuration(80)
            .delayAfter(48)
            .nearbyChat(true)
            .particle(ParticleTypes.NOTE, 2)
            .pitch(1.06F)
            .build(),
         MicroEventStep.builder(1, 0, answer)
            .bubbleDuration(85)
            .delayAfter(52)
            .nearbyChat(true)
            .particle(ParticleTypes.HAPPY_VILLAGER, 2)
            .pitch(1.0F)
            .build(),
         MicroEventStep.builder(0, 1, closing)
            .bubbleDuration(75)
            .delayAfter(42)
            .nearbyChat(true)
            .particle(ParticleTypes.NOTE, 3)
            .pitch(1.10F)
            .onExecute(active -> level.playSound(
               null, journalistRef.getX(), journalistRef.getY(), journalistRef.getZ(),
               SoundEvents.BOOK_PAGE_TURN, SoundSource.NEUTRAL, 0.45F, 1.1F
            ))
            .build()
      );

      return new MicroEventPlan(this, List.of(journalist, interviewee), steps, null, null);
   }

   private static boolean isJournalist(AbstractSmartNpcEntity npc) {
      return npc instanceof HabitantEntity hab
         && !hab.isSecretEnemy()
         && hab.getSbrPersona() == HabitantSbrPersona.PERIODISTA;
   }

   private static String buildAnswerFor(AbstractSmartNpcEntity interviewee, RandomSource random) {
      NpcIdentity identity = interviewee.getNpcIdentity();
      if (identity == NpcIdentity.YEFRI) {
         return random.nextBoolean()
            ? "¡Pon en el periódico que Soft & Wet y yo no le tememos a ningún cazador!"
            : "Mientras nadie me quite mi cerveza, por mí que gane el más valiente.";
      }
      if (identity == NpcIdentity.FUKO) {
         return random.nextBoolean()
            ? "Solo espero que todos los jinetes lleguen sanos y salvos a la meta."
            : "Gold Experience siente mucha determinación en la gente de esta ruta.";
      }
      if (identity == NpcIdentity.SILAS) {
         return random.nextBoolean()
            ? "Admiro el coraje de los punteros... aunque la carrera guarda muchas sorpresas."
            : "Anota esto: en la Steel Ball Run, quien se descuida queda fuera.";
      }
      if (interviewee instanceof HabitantEntity hab) {
         return switch (hab.getRole()) {
            case BLACKSMITH -> "Llevo desde el amanecer forjando herraduras para los mejores corceles.";
            case GUARD -> "Vigilo cada entrada; la ruta trae fama, pero también forasteros peligrosos.";
            case MERCHANT -> "Las ventas suben cada vez que el pelotón cruza frente a mi puesto.";
            case INNKEEPER -> "Las camas de la posada apenas alcanzan para tantos viajeros.";
            case MUSICIAN -> "Estoy componiendo una balada sobre los jinetes de esta etapa.";
            case HERBALIST -> "Preparamos té e infusiones para cualquiera que llegue agotado.";
            case RANCHER -> "Nuestros pastos dan fuerza a los caballos antes del desierto.";
            default -> "¡Nunca había visto tanta energía reunida en este camino!";
         };
      }
      return "¡La Steel Ball Run es el mayor espectáculo que ha pasado por aquí!";
   }
}
