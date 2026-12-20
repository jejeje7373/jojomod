package com.jojo.mod.entity.ai.social.events;

import com.jojo.mod.dialogue.HabitantNarrativeBank;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.NpcDialogueBankExtra;
import com.jojo.mod.entity.ai.NpcIdentity;
import com.jojo.mod.entity.ai.social.MicroEventPlan;
import com.jojo.mod.entity.ai.social.MicroEventStep;
import com.jojo.mod.entity.ai.social.NpcMicroEvent;
import com.jojo.mod.mob.FukoEntity;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.YefriEntity;
import com.jojo.mod.mob.lore.HabitantArchetype;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

/**
 * Random idle micro-event: two NPCs greet each other, trade 2-3 short gossip lines,
 * and average/share their player reputation maps.
 */
public final class GossipChatEvent implements NpcMicroEvent {
   private static final String[][] VILLAGER_GOSSIP_TRIPLES = new String[][]{
      {
         "¡Buenas! ¿Cómo va la jornada por esta calle?",
         "Tranquila, aunque el herrero no para con tantas herraduras nuevas.",
         "Con la Steel Ball Run en marcha nadie descansa del todo."
      },
      {
         "¿Probaste el pan caliente del puesto esta mañana?",
         "Sí, y el té herbal de la posada sabe mejor cuando baja el polvo.",
         "Habrá que guardar provisiones por si llegan más jinetes."
      },
      {
         "Oí que varios corredores vieron luces raras rumbo a la Palma del Diablo.",
         "Dicen que esa zona cambia a cualquiera que se pierda entre los cañones.",
         "Más vale no alejarse mucho de los caminos marcados."
      },
      {
         "¿Te fijaste en cómo la gente del pueblo comenta cada etapa?",
         "Todos tienen un favorito distinto para ganar el gran premio.",
         "Mientras el pueblo siga en paz, todo espectáculo es bienvenido."
      }
   };

   private static final String[] HIGH_REP_GOSSIP_LINES = new String[]{
      "Por cierto, %s se ha portado muy bien con los vecinos últimamente.",
      "Si ves a %s, trátale con respeto; se ha ganado la confianza del pueblo.",
      "Todos hablan maravillas de cómo %s ayuda por aquí."
   };

   @Override
   public String id() {
      return "gossip_chat";
   }

   @Override
   public Category category() {
      return Category.RANDOM_IDLE;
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
      return 2;
   }

   @Override
   @Nullable
   public MicroEventPlan tryBuildPlan(ServerLevel level, AbstractSmartNpcEntity initiator, List<AbstractSmartNpcEntity> availableNearby) {
      if (availableNearby.isEmpty()) {
         return null;
      }
      RandomSource random = initiator.getRandom();
      AbstractSmartNpcEntity partner = pickPartnerForGossip(random, initiator, availableNearby);

      String[] baseLines;
      if (initiator.getNpcIdentity() != NpcIdentity.HABITANT || partner.getNpcIdentity() != NpcIdentity.HABITANT) {
         baseLines = NpcDialogueBankExtra.randomCrossConversation(random, initiator, partner);
      } else if (random.nextBoolean()) {
         baseLines = VILLAGER_GOSSIP_TRIPLES[random.nextInt(VILLAGER_GOSSIP_TRIPLES.length)];
      } else {
         baseLines = NpcDialogueBankExtra.randomCrossConversation(random, initiator, partner);
      }

      // Compute shared reputation preview to optionally mention a notable player on the last line
      AbstractSmartNpcEntity.ReputationShareResult repPreview = initiator.averageAndShareReputationWith(partner);
      String notableLine = null;
      if (repPreview.notablePlayerUuid() != null && random.nextFloat() < 0.55F) {
         ServerPlayer p = level.getServer().getPlayerList().getPlayer(repPreview.notablePlayerUuid());
         if (p != null) {
            String name = p.getName().getString();
            if (repPreview.notableScore() <= AbstractSmartNpcEntity.LOW_REPUTATION_THRESHOLD) {
               notableLine = NpcDialogueBankExtra.randomLowRepGossip(random, name);
            } else if (repPreview.notableScore() >= AbstractSmartNpcEntity.HIGH_REPUTATION_THRESHOLD) {
               notableLine = String.format(HIGH_REP_GOSSIP_LINES[random.nextInt(HIGH_REP_GOSSIP_LINES.length)], name);
            }
         }
      }

      if (notableLine == null && initiator.getNpcIdentity() == NpcIdentity.HABITANT && partner.getNpcIdentity() == NpcIdentity.HABITANT && random.nextFloat() < 0.45F) {
         var box = initiator.getBoundingBox().inflate(96.0);
         List<String> companionMentions = new ArrayList<>();
         if (!level.getEntitiesOfClass(YefriEntity.class, box, e -> e.isAlive()).isEmpty()) {
            companionMentions.add(HabitantNarrativeBank.MENTION_YEFRI_BUBBLE);
         }
         if (!level.getEntitiesOfClass(FukoEntity.class, box, e -> e.isAlive()).isEmpty()) {
            companionMentions.add(HabitantNarrativeBank.MENTION_FUKO_BUBBLE);
         }
         if (!level.getEntitiesOfClass(HabitantEntity.class, box, e -> e.isAlive() && e.isSecretEnemy() && !e.isBetrayed()).isEmpty()) {
            companionMentions.add(HabitantNarrativeBank.MENTION_SILAS_BUBBLE);
         }
         if (!companionMentions.isEmpty()) {
            notableLine = companionMentions.get(random.nextInt(companionMentions.size()));
         }
      }

      List<MicroEventStep> steps = new ArrayList<>(3);
      int count = Math.min(3, baseLines.length);
      for (int i = 0; i < count; i++) {
         int speakerIdx = i % 2;
         int listenerIdx = 1 - speakerIdx;
         String line = (i == count - 1 && notableLine != null) ? notableLine : baseLines[i];
         MicroEventStep.Builder builder = MicroEventStep.builder(speakerIdx, listenerIdx, line)
            .bubbleDuration(78)
            .delayAfter(48)
            .nearbyChat(true)
            .particle(ParticleTypes.HAPPY_VILLAGER, 2)
            .pitch(1.0F);
         if (i == 1) {
            builder.onExecute(active -> initiator.averageAndShareReputationWith(partner));
         }
         steps.add(builder.build());
      }

      if (steps.size() == 2 && notableLine != null && baseLines.length == 2) {
         steps.add(
            MicroEventStep.builder(0, 1, notableLine)
               .bubbleDuration(80)
               .delayAfter(46)
               .nearbyChat(true)
               .particle(ParticleTypes.HAPPY_VILLAGER, 2)
               .pitch(0.98F)
               .build()
         );
      }

      return new MicroEventPlan(this, List.of(initiator, partner), steps, null, null);
   }

   private static AbstractSmartNpcEntity pickPartnerForGossip(
      RandomSource random,
      AbstractSmartNpcEntity initiator,
      List<AbstractSmartNpcEntity> availableNearby
   ) {
      if (initiator instanceof HabitantEntity initHab && initHab.hasLoreProfile()) {
         HabitantArchetype initArch = initHab.getLoreProfile().archetype();
         List<AbstractSmartNpcEntity> affine = new ArrayList<>();
         for (AbstractSmartNpcEntity candidate : availableNearby) {
            if (candidate instanceof HabitantEntity candHab
               && candHab.hasLoreProfile()
               && initArch.relationTo(candHab.getLoreProfile().archetype()) == HabitantArchetype.Relation.AFFINE) {
               affine.add(candidate);
            }
         }
         if (!affine.isEmpty() && random.nextFloat() < 0.75F) {
            return affine.get(random.nextInt(affine.size()));
         }
      }
      return availableNearby.get(random.nextInt(availableNearby.size()));
   }
}
