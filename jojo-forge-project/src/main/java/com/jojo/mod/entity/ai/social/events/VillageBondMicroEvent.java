package com.jojo.mod.entity.ai.social.events;

import com.jojo.mod.dialogue.HabitantNarrativeBank;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.social.MicroEventPlan;
import com.jojo.mod.entity.ai.social.MicroEventStep;
import com.jojo.mod.entity.ai.social.NpcMicroEvent;
import com.jojo.mod.entity.ai.social.VillageSocialNetwork;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.lore.NarrativeArchetype;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;

/**
 * Random idle micro-event: bonded Habitantes in the same village_id play out their canonical
 * 3-line exchanges (Creador + Bufon DEUDA_PENDIENTE or Gobernante + Rebelde VIEJA_RIVALIDAD).
 */
public final class VillageBondMicroEvent implements NpcMicroEvent {
   @Override
   public String id() {
      return "village_bond_exchange";
   }

   @Override
   public Category category() {
      return Category.RANDOM_IDLE;
   }

   @Override
   public int weight() {
      return 14;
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
      if (!(initiator instanceof HabitantEntity initHab) || initHab.isSecretEnemy() || availableNearby.isEmpty()) {
         return null;
      }

      VillageSocialNetwork net = VillageSocialNetwork.get(level);
      net.ensureBondsForVillage(level, initHab);
      String villageId = initHab.getVillageId();

      for (AbstractSmartNpcEntity candidate : availableNearby) {
         if (!(candidate instanceof HabitantEntity partnerHab) || partnerHab.isSecretEnemy()) {
            continue;
         }
         if (!villageId.equals(partnerHab.getVillageId())) {
            continue;
         }
         VillageSocialNetwork.VillageBond bond = net.findBondBetween(initHab.getUUID(), partnerHab.getUUID());
         if (bond == null) {
            continue;
         }

         if (bond.type() == VillageSocialNetwork.BondType.DEUDA_PENDIENTE) {
            HabitantEntity creator = initHab.getNarrativeArchetype() == NarrativeArchetype.CREADOR ? initHab : partnerHab;
            HabitantEntity bufon = creator == initHab ? partnerHab : initHab;
            if (creator.getNarrativeArchetype() == NarrativeArchetype.CREADOR
               && bufon.getNarrativeArchetype() == NarrativeArchetype.BUFON) {
               String[] raw = HabitantNarrativeBank.MICRO_DEUDA_CREADOR_BUFON;
               return buildThreeStepPlan(
                  creator,
                  bufon,
                  raw[0].replace("{rel_name}", bufon.getPersonalName()),
                  raw[1].replace("{rel_name}", creator.getPersonalName()),
                  raw[2].replace("{rel_name}", bufon.getPersonalName())
               );
            }
         } else if (bond.type() == VillageSocialNetwork.BondType.VIEJA_RIVALIDAD) {
            HabitantEntity ruler = initHab.getNarrativeArchetype() == NarrativeArchetype.GOBERNANTE ? initHab : partnerHab;
            HabitantEntity rebel = ruler == initHab ? partnerHab : initHab;
            if (ruler.getNarrativeArchetype() == NarrativeArchetype.GOBERNANTE
               && rebel.getNarrativeArchetype() == NarrativeArchetype.REBELDE) {
               String[] raw = HabitantNarrativeBank.MICRO_RIVALIDAD_GOBERNANTE_REBELDE;
               return buildThreeStepPlan(
                  ruler,
                  rebel,
                  raw[0].replace("{rel_name}", rebel.getPersonalName()),
                  raw[1].replace("{rel_name}", ruler.getPersonalName()),
                  raw[2].replace("{rel_name}", rebel.getPersonalName())
               );
            }
         }
      }

      return null;
   }

   private MicroEventPlan buildThreeStepPlan(
      HabitantEntity firstSpeaker,
      HabitantEntity secondSpeaker,
      String line1,
      String line2,
      String line3
   ) {
      List<MicroEventStep> steps = List.of(
         MicroEventStep.builder(0, 1, line1)
            .bubbleDuration(82)
            .delayAfter(46)
            .nearbyChat(true)
            .particle(ParticleTypes.SMOKE, 1)
            .pitch(0.96F)
            .build(),
         MicroEventStep.builder(1, 0, line2)
            .bubbleDuration(82)
            .delayAfter(46)
            .nearbyChat(true)
            .pitch(1.06F)
            .build(),
         MicroEventStep.builder(0, 1, line3)
            .bubbleDuration(82)
            .delayAfter(44)
            .nearbyChat(true)
            .pitch(0.94F)
            .build()
      );
      return new MicroEventPlan(this, List.of(firstSpeaker, secondSpeaker), steps, null, null);
   }
}
