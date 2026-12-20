package com.jojo.mod.entity.ai.social.events;

import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.ModSmartBrainRegistry;
import com.jojo.mod.entity.ai.NpcIdentity;
import com.jojo.mod.entity.ai.social.ActiveSocialEvent;
import com.jojo.mod.entity.ai.social.MicroEventPlan;
import com.jojo.mod.entity.ai.social.MicroEventStep;
import com.jojo.mod.entity.ai.social.NpcMicroEvent;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.lore.HabitantArchetype;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.phys.Vec3;
import net.tslat.smartbrainlib.util.BrainUtils;

/**
 * Random idle micro-event: two NPCs briefly disagree with angry villager particles and higher-pitched
 * rapid voice tones, then walk off in opposite directions.
 */
public final class BriefArgumentEvent implements NpcMicroEvent {
   private static final String[][] ARGUMENT_TRIPLES = new String[][]{
      {
         "¡Te dije que dejaste las cajas bloqueando el paso del camino!",
         "¡No exageres, caben dos caballos de sobra por ahí!",
         "¡Hablaremos cuando no estés tan terco!"
      },
      {
         "¡Ese jinete pasó primero por la esquina, lo vi clarísimo!",
         "¡Qué va! El otro caballo llevaba medio cuerpo de ventaja.",
         "¡Bah, no se puede discutir contigo!"
      },
      {
         "¡Deja de subir los precios cada vez que pasa la carrera!",
         "¡Se llama oferta y demanda, vecino, no caridad!",
         "¡Qué carácter! Mejor me doy la vuelta."
      }
   };

   @Override
   public String id() {
      return "brief_argument";
   }

   @Override
   public Category category() {
      return Category.RANDOM_IDLE;
   }

   @Override
   public int weight() {
      return 9;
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
      AbstractSmartNpcEntity partner = pickPartnerForArgument(random, initiator, availableNearby);

      // Keep Fuko gentle with ordinary villagers; allow tension only with Silas/Yefri or other pairs
      if (initiator.getNpcIdentity() == NpcIdentity.FUKO && partner.getNpcIdentity() == NpcIdentity.HABITANT) {
         return null;
      }

      String[] lines = ARGUMENT_TRIPLES[random.nextInt(ARGUMENT_TRIPLES.length)];
      List<MicroEventStep> steps = List.of(
         MicroEventStep.builder(0, 1, lines[0])
            .bubbleDuration(70)
            .delayAfter(38)
            .nearbyChat(true)
            .particle(ParticleTypes.ANGRY_VILLAGER, 3)
            .pitch(1.26F)
            .swingArm(true)
            .build(),
         MicroEventStep.builder(1, 0, lines[1])
            .bubbleDuration(70)
            .delayAfter(38)
            .nearbyChat(true)
            .particle(ParticleTypes.ANGRY_VILLAGER, 3)
            .pitch(1.30F)
            .swingArm(true)
            .build(),
         MicroEventStep.builder(0, 1, lines[2])
            .bubbleDuration(68)
            .delayAfter(36)
            .nearbyChat(true)
            .particle(ParticleTypes.ANGRY_VILLAGER, 2)
            .pitch(1.24F)
            .swingArm(true)
            .build()
      );

      return new MicroEventPlan(this, List.of(initiator, partner), steps, null, BriefArgumentEvent::walkSeparateWays);
   }

   private static AbstractSmartNpcEntity pickPartnerForArgument(
      RandomSource random,
      AbstractSmartNpcEntity initiator,
      List<AbstractSmartNpcEntity> availableNearby
   ) {
      if (initiator instanceof HabitantEntity initHab && initHab.hasLoreProfile()) {
         HabitantArchetype initArch = initHab.getLoreProfile().archetype();
         List<AbstractSmartNpcEntity> opposed = new ArrayList<>();
         for (AbstractSmartNpcEntity candidate : availableNearby) {
            if (candidate instanceof HabitantEntity candHab
               && candHab.hasLoreProfile()
               && initArch.relationTo(candHab.getLoreProfile().archetype()) == HabitantArchetype.Relation.OPPOSED) {
               opposed.add(candidate);
            }
         }
         if (!opposed.isEmpty() && random.nextFloat() < 0.80F) {
            return opposed.get(random.nextInt(opposed.size()));
         }
      }
      return availableNearby.get(random.nextInt(availableNearby.size()));
   }

   private static void walkSeparateWays(ActiveSocialEvent active) {
      List<AbstractSmartNpcEntity> participants = active.getParticipants();
      if (participants.size() < 2) {
         return;
      }
      AbstractSmartNpcEntity a = participants.get(0);
      AbstractSmartNpcEntity b = participants.get(1);
      if (!a.isAlive() || !b.isAlive() || a.isConversingWithPlayer() || b.isConversingWithPlayer()) {
         return;
      }

      Vec3 diff = new Vec3(a.getX() - b.getX(), 0.0, a.getZ() - b.getZ());
      Vec3 dir = diff.lengthSqr() > 0.01 ? diff.normalize() : new Vec3(1.0, 0.0, 0.0);

      Vec3 destA = a.position().add(dir.scale(5.5));
      Vec3 destB = b.position().subtract(dir.scale(5.5));

      if (!BrainUtils.hasMemory(a, ModSmartBrainRegistry.NEARBY_DANGER.get()) && a.getTarget() == null) {
         BrainUtils.setMemory(a, MemoryModuleType.WALK_TARGET, new WalkTarget(destA, 0.95F, 1));
      }
      if (!BrainUtils.hasMemory(b, ModSmartBrainRegistry.NEARBY_DANGER.get()) && b.getTarget() == null) {
         BrainUtils.setMemory(b, MemoryModuleType.WALK_TARGET, new WalkTarget(destB, 0.95F, 1));
      }
   }
}
