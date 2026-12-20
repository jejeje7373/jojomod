package com.jojo.mod.entity.ai;

import com.jojo.mod.entity.ai.behavior.AttendWorkstationBehavior;
import com.jojo.mod.entity.ai.behavior.CompanionSupportBehaviour;
import com.jojo.mod.entity.ai.behavior.NpcConverseWithPlayerBehaviour;
import com.jojo.mod.entity.ai.behavior.NpcDangerFleeBehaviour;
import com.jojo.mod.entity.ai.behavior.NpcOpenDoorBehaviour;
import com.jojo.mod.entity.ai.behavior.NpcReputationReactionBehaviour;
import com.jojo.mod.entity.ai.behavior.NpcShelterAndRoutineBehaviour;
import com.jojo.mod.entity.ai.behavior.SbrRaceReactionBehaviour;
import com.jojo.mod.entity.ai.sensor.NearbyRacerSensor;
import com.jojo.mod.entity.ai.sensor.NpcEnvironmentSensor;
import com.jojo.mod.entity.ai.social.NpcSocialEventBehaviour;
import com.jojo.mod.entity.ai.social.NpcSocialSensor;
import com.jojo.mod.mob.HabitantEntity;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.tslat.smartbrainlib.api.SmartBrainOwner;
import net.tslat.smartbrainlib.api.core.BrainActivityGroup;
import net.tslat.smartbrainlib.api.core.behaviour.ExtendedBehaviour;
import net.tslat.smartbrainlib.api.core.behaviour.FirstApplicableBehaviour;
import net.tslat.smartbrainlib.api.core.behaviour.OneRandomBehaviour;
import net.tslat.smartbrainlib.api.core.behaviour.custom.attack.AnimatableMeleeAttack;
import net.tslat.smartbrainlib.api.core.behaviour.custom.look.LookAtTarget;
import net.tslat.smartbrainlib.api.core.behaviour.custom.misc.Idle;
import net.tslat.smartbrainlib.api.core.behaviour.custom.move.FloatToSurfaceOfFluid;
import net.tslat.smartbrainlib.api.core.behaviour.custom.move.MoveToWalkTarget;
import net.tslat.smartbrainlib.api.core.behaviour.custom.path.SetRandomWalkTarget;
import net.tslat.smartbrainlib.api.core.behaviour.custom.path.SetWalkTargetToAttackTarget;
import net.tslat.smartbrainlib.api.core.behaviour.custom.target.InvalidateAttackTarget;
import net.tslat.smartbrainlib.api.core.behaviour.custom.target.SetPlayerLookTarget;
import net.tslat.smartbrainlib.api.core.behaviour.custom.target.SetRandomLookTarget;
import net.tslat.smartbrainlib.api.core.behaviour.custom.target.TargetOrRetaliate;
import net.tslat.smartbrainlib.api.core.sensor.ExtendedSensor;
import net.tslat.smartbrainlib.api.core.sensor.vanilla.HurtBySensor;
import net.tslat.smartbrainlib.api.core.sensor.vanilla.NearbyLivingEntitySensor;
import net.tslat.smartbrainlib.api.core.sensor.vanilla.NearbyPlayersSensor;
import org.apache.commons.lang3.function.ToBooleanBiFunction;

/**
 * Factory assembling shared SmartBrainLib sensors and activity task groups for Habitantes, Yefri, Fuko, and Silas.
 */
public final class SmartNpcBrainFactory {
   private SmartNpcBrainFactory() {
   }

   public static <E extends AbstractSmartNpcEntity & SmartBrainOwner<E>> List<ExtendedSensor<E>> createDefaultSensors() {
      NearbyPlayersSensor<E> playerSensor = new NearbyPlayersSensor<>();
      playerSensor.setRadius(24.0);
      playerSensor.setScanRate(entity -> 20);

      NearbyLivingEntitySensor<E> livingSensor = new NearbyLivingEntitySensor<>();
      livingSensor.setRadius(24.0, 10.0);
      livingSensor.setScanRate(entity -> 15);

      HurtBySensor<E> hurtSensor = new HurtBySensor<>();
      hurtSensor.setScanRate(entity -> 10);

      NearbyRacerSensor<E> racerSensor = new NearbyRacerSensor<>();
      racerSensor.setRadius(28.0);
      racerSensor.setScanRate(entity -> 20);

      NpcEnvironmentSensor<E> envSensor = new NpcEnvironmentSensor<>();
      envSensor.setScanRate(entity -> 40);

      NpcSocialSensor<E> socialSensor = new NpcSocialSensor<>();
      socialSensor.setScanRate(entity -> 30);

      return List.of(playerSensor, livingSensor, hurtSensor, racerSensor, envSensor, socialSensor);
   }

   public static <E extends AbstractSmartNpcEntity & SmartBrainOwner<E>> BrainActivityGroup<E> createCoreTasks() {
      return BrainActivityGroup.<E>coreTasks(
         new Behavior[]{
            new FloatToSurfaceOfFluid<E>(),
            new NpcOpenDoorBehaviour<E>(),
            new LookAtTarget<E>(),
            new MoveToWalkTarget<E>(),
            new NpcDangerFleeBehaviour<E>()
         }
      );
   }

   @SuppressWarnings("unchecked")
   public static <E extends AbstractSmartNpcEntity & SmartBrainOwner<E>> BrainActivityGroup<E> createIdleTasks(
      Predicate<LivingEntity> attackPredicate,
      BiPredicate<E, LivingEntity> allyPredicate,
      float wanderSpeed
   ) {
      ExtendedBehaviour<E> idleRandom = new OneRandomBehaviour<>(
         new SetRandomWalkTarget<E>()
            .setRadius(10.0, 4.0)
            .speedModifier(wanderSpeed)
            .startCondition(e -> !e.isSleeping() && !e.isCinematicFrozen() && !e.isBusyWithCompanion() && !e.isConversingWithPlayer()
               && !(e instanceof HabitantEntity h && h.isStationLockedNow())),
         new SetPlayerLookTarget<E>()
            .startCondition(e -> !e.isSleeping() && !e.isCinematicFrozen() && !e.isConversingWithPlayer()),
         new SetRandomLookTarget<E>()
            .startCondition(e -> !e.isSleeping() && !e.isCinematicFrozen() && !e.isConversingWithPlayer()),
         new Idle<E>().runFor(e -> e.getRandom().nextInt(30, 60))
      );

      ExtendedBehaviour<E> primary = new FirstApplicableBehaviour<>(
         new TargetOrRetaliate<E>()
            .attackablePredicate(attackPredicate)
            .isAllyIf(allyPredicate)
            .startCondition(e -> !e.isCinematicFrozen() && e.canFightThreats()),
         new NpcConverseWithPlayerBehaviour<E>(),
         new AttendWorkstationBehavior<E>(),
         new CompanionSupportBehaviour<E>(),
         new SbrRaceReactionBehaviour<E>(),
         new NpcSocialEventBehaviour<E>(),
         new NpcReputationReactionBehaviour<E>(),
         new NpcShelterAndRoutineBehaviour<E>(),
         idleRandom
      );

      return BrainActivityGroup.<E>idleTasks(new Behavior[]{primary});
   }

   public static <E extends AbstractSmartNpcEntity & SmartBrainOwner<E>> BrainActivityGroup<E> createFightTasks(
      ToBooleanBiFunction<E, LivingEntity> invalidatePredicate,
      float chaseSpeed
   ) {
      return BrainActivityGroup.<E>fightTasks(
         new Behavior[]{
            new InvalidateAttackTarget<E>().invalidateIf(invalidatePredicate),
            new SetWalkTargetToAttackTarget<E>().speedMod(chaseSpeed),
            new AnimatableMeleeAttack<E>(0).attackInterval(e -> 18)
         }
      );
   }
}
