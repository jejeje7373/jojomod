package com.jojo.mod.entity.ai.behavior;

import com.google.common.collect.ImmutableList;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.mob.BuildingType;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.lore.HabitantPersonality;
import com.mojang.datafixers.util.Pair;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.player.Player;
import net.tslat.smartbrainlib.api.core.behaviour.ExtendedBehaviour;
import net.tslat.smartbrainlib.util.BrainUtils;

/**
 * Keeps fixed building attendants behind their counter within 2-3 blocks of their workstation_pos,
 * turns toward approaching players within ~6 blocks, and delivers a brief personality-matched greeting.
 */
public class AttendWorkstationBehavior<E extends AbstractSmartNpcEntity> extends ExtendedBehaviour<E> {
   private static final double RETURN_DIST_SQ = 6.25; // 2.5 blocks
   private static final double STOP_DIST_SQ = 2.25;   // 1.5 blocks
   private static final double TELEPORT_DIST_SQ = 256.0;
   private static final double PLAYER_LOOK_DIST_SQ = 36.0; // 6.0 blocks
   private static final double PLAYER_GREET_DIST_SQ = 25.0; // 5.0 blocks

   private int repathTimer = 0;

   public AttendWorkstationBehavior() {
      this.runFor(entity -> 120);
      this.cooldownFor(entity -> 5);
   }

   @Override
   protected List<Pair<MemoryModuleType<?>, MemoryStatus>> getMemoryRequirements() {
      return ImmutableList.of(
         Pair.of(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED),
         Pair.of(MemoryModuleType.LOOK_TARGET, MemoryStatus.REGISTERED)
      );
   }

   @Override
   protected boolean checkExtraStartConditions(ServerLevel level, E entity) {
      return isValidAttendant(entity);
   }

   @Override
   protected boolean shouldKeepRunning(E entity) {
      return isValidAttendant(entity);
   }

   @Override
   protected void tick(E entity) {
      if (!(entity instanceof HabitantEntity hab)) {
         return;
      }
      BlockPos post = hab.getWorkstationPos();
      if (post == null) {
         return;
      }
      if (this.repathTimer > 0) {
         this.repathTimer--;
      }
      if (hab.isSleeping()) {
         hab.stopSleeping();
      }
      if (hab.getMainHandItem().isEmpty()) {
         hab.setItemSlot(EquipmentSlot.MAINHAND, hab.getRole().createWorkTool());
         hab.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
      }

      double distSq = hab.blockPosition().distSqr(post);
      if (distSq > TELEPORT_DIST_SQ) {
         hab.getNavigation().stop();
         hab.moveTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, hab.getYRot(), hab.getXRot());
         BrainUtils.clearMemory(hab, MemoryModuleType.WALK_TARGET);
      } else if (distSq > RETURN_DIST_SQ) {
         if (this.repathTimer <= 0) {
            this.repathTimer = 20;
            BrainUtils.setMemory(hab, MemoryModuleType.WALK_TARGET, new WalkTarget(post, 0.90F, 0));
         }
      } else if (distSq <= STOP_DIST_SQ) {
         BrainUtils.clearMemory(hab, MemoryModuleType.WALK_TARGET);
         hab.getNavigation().stop();
      }

      Player nearestPlayer = findNearestApproachingPlayer(hab);
      if (nearestPlayer != null) {
         BrainUtils.setMemory(hab, MemoryModuleType.LOOK_TARGET, new EntityTracker(nearestPlayer, true));
         hab.getLookControl().setLookAt(nearestPlayer, 30.0F, 30.0F);
         if (hab.level() instanceof ServerLevel serverLevel
            && hab.distanceToSqr(nearestPlayer) <= PLAYER_GREET_DIST_SQ
            && hab.canAttendantGreet(serverLevel.getGameTime())) {
            hab.markAttendantGreeted(serverLevel.getGameTime());
            hab.speakSmartLine(pickAttendantGreeting(hab), 75, false);
         }
      } else {
         BlockPos lookPoint = post.relative(hab.getCounterFacing(), 2).above();
         BrainUtils.setMemory(hab, MemoryModuleType.LOOK_TARGET, new BlockPosTracker(lookPoint));
      }
   }

   private static boolean isValidAttendant(AbstractSmartNpcEntity entity) {
      return entity instanceof HabitantEntity hab
         && hab.isBuildingAttendant()
         && !entity.isCinematicFrozen()
         && !entity.isConversingWithPlayer()
         && !entity.isHostileToPlayers()
         && entity.getTarget() == null;
   }

   private static Player findNearestApproachingPlayer(HabitantEntity hab) {
      Player best = null;
      double bestDistSq = PLAYER_LOOK_DIST_SQ;
      for (Player player : hab.level().getEntitiesOfClass(Player.class, hab.getBoundingBox().inflate(6.0, 3.0, 6.0))) {
         if (player.isAlive() && !player.isSpectator()) {
            double dSq = hab.distanceToSqr(player);
            if (dSq <= bestDistSq) {
               bestDistSq = dSq;
               best = player;
            }
         }
      }
      return best;
   }

   private static String pickAttendantGreeting(HabitantEntity hab) {
      BuildingType type = hab.getBuildingType();
      HabitantPersonality personality = hab.hasLoreProfile() ? hab.getPersonality() : HabitantPersonality.NEUTRAL;
      if (type == null) {
         return "«¿En qué puedo ayudarte hoy?»";
      }
      return switch (type) {
         case SBR_REGISTRATION -> switch (personality) {
            case ANTIPATICO -> "«La fila de inscripción está aquí delante. Ten las 32 esmeraldas listas.»";
            case AMIGABLE -> "«¡Bienvenido al registro de la Steel Ball Run! Si vienes a correr, el oficial te atiende aquí.»";
            default -> "«¿Vienes a inscribirte en la Steel Ball Run? Acércate al mostrador.»";
         };
         case SALOON -> switch (personality) {
            case ANTIPATICO -> "«Pide rápido y no me ensucies la barra.»";
            case AMIGABLE -> "«¡Pasa, pasa! Tengo jarra fría y guiso caliente tras la barra.»";
            default -> "«¿Se te ofrece algo de beber o escuchar lo que corre por el pueblo?»";
         };
         case STORE -> switch (personality) {
            case ANTIPATICO -> "«Mira lo que necesites en los estantes y paga justo.»";
            case AMIGABLE -> "«¡Bienvenido! Aquí tienes pan, agua y todo para no quedarte a medias en la ruta.»";
            default -> "«Acércate al mostrador si buscas provisiones antes de cabalgar.»";
         };
         case HOTEL -> switch (personality) {
            case ANTIPATICO -> "«Cuartos arriba, llaves abajo. Sin escándalo en los pasillos.»";
            case AMIGABLE -> "«¡Buenas! Hay camas limpias en el segundo piso si necesitas descansar.»";
            default -> "«Si el camino te dejó molido, tengo habitaciones listas arriba.»";
         };
         case BANK -> switch (personality) {
            case ANTIPATICO -> "«Manos a la vista tras los barrotes. ¿Cambio o apuesta?»";
            case AMIGABLE -> "«¡Bienvenido al banco! Cambiamos tus piezas y cuidamos tus ganancias.»";
            default -> "«La ventanilla está abierta para cambios de oro, esmeraldas y apuestas.»";
         };
         case JAIL -> switch (personality) {
            case ANTIPATICO -> "«Más te vale no dar problemas en mi jurisdicción.»";
            case AMIGABLE -> "«Todo en orden por aquí, forastero. ¿Buscas noticias de la ruta o cobras recompensa?»";
            default -> "«Mantén las manos limpias y la vista en el camino. ¿Qué se ofrece?»";
         };
         case STABLE -> switch (personality) {
            case ANTIPATICO -> "«Si tu caballo viene cansado, déjalo aquí y no estorbes la entrada.»";
            case AMIGABLE -> "«¡Trae tu montura sin pena! Aquí curamos cascos cansados y tenemos buen heno.»";
            default -> "«Tengo agua fresca, heno y sillas listas para tu caballo.»";
         };
         case SMITHY -> switch (personality) {
            case ANTIPATICO -> "«El acero no se forja con charla. ¿Compras o vendes?»";
            case AMIGABLE -> "«¡Acércate al yunque! Un buen filo marca la diferencia en las Badlands.»";
            default -> "«El horno está encendido si necesitas herraduras, armas o reparaciones.»";
         };
      };
   }
}
