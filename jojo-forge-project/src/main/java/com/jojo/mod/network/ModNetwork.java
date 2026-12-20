package com.jojo.mod.network;

import com.jojo.mod.dialogue.network.C2SDialogueActionPacket;
import com.jojo.mod.dialogue.network.S2COpenDialoguePacket;
import com.jojo.mod.spin.SpinData;
import com.jojo.mod.spin.SpinHorseController;
import com.jojo.mod.spin.SpinRuntime;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.StandType;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.theworld.TheWorldRoadRollerMotion;
import com.jojo.mod.stand.theworld.TheWorldTimeStopManager;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import com.jojo.mod.stand.tusk.TuskData;
import com.jojo.mod.stand.tusk.TuskRuntime;
import com.jojo.mod.vampire.VampireData;
import com.jojo.mod.vampire.skill.VampireSkill;
import com.jojo.mod.vampire.skill.VampireSkillRegistry;
import com.jojo.mod.vampire.skill.VampireSkillRuntime;
import com.jojo.mod.vampire.skill.VampireSkillSlot;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.PacketDistributor.TargetPoint;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ModNetwork {
   private static final String PROTOCOL_VERSION = "42";
   public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(new ResourceLocation("jojo", "main"), () -> "42", "42"::equals, "42"::equals);
   private static int packetId = 0;

   private ModNetwork() {
   }

   public static void register() {
      CHANNEL.registerMessage(
         nextId(),
         C2SPlayerAnimationStatePacket.class,
         C2SPlayerAnimationStatePacket::encode,
         C2SPlayerAnimationStatePacket::decode,
         C2SPlayerAnimationStatePacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_SERVER)
      );
      CHANNEL.registerMessage(
         nextId(),
         C2SSpinActionPacket.class,
         C2SSpinActionPacket::encode,
         C2SSpinActionPacket::decode,
         C2SSpinActionPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_SERVER)
      );
      CHANNEL.registerMessage(
         nextId(),
         C2SSpinBookPagePacket.class,
         C2SSpinBookPagePacket::encode,
         C2SSpinBookPagePacket::decode,
         C2SSpinBookPagePacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_SERVER)
      );
      CHANNEL.registerMessage(
         nextId(),
         C2SSpinHorseInputPacket.class,
         C2SSpinHorseInputPacket::encode,
         C2SSpinHorseInputPacket::decode,
         C2SSpinHorseInputPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_SERVER)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CSyncSpinDataPacket.class,
         S2CSyncSpinDataPacket::encode,
         S2CSyncSpinDataPacket::decode,
         S2CSyncSpinDataPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CSpinPlayerPresentationPacket.class,
         S2CSpinPlayerPresentationPacket::encode,
         S2CSpinPlayerPresentationPacket::decode,
         S2CSpinPlayerPresentationPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2COpenSpinLessonBookPacket.class,
         S2COpenSpinLessonBookPacket::encode,
         S2COpenSpinLessonBookPacket::decode,
         S2COpenSpinLessonBookPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CSpinCorpseBindingPacket.class,
         S2CSpinCorpseBindingPacket::encode,
         S2CSpinCorpseBindingPacket::decode,
         S2CSpinCorpseBindingPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CSyncTuskDataPacket.class,
         S2CSyncTuskDataPacket::encode,
         S2CSyncTuskDataPacket::decode,
         S2CSyncTuskDataPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         C2STuskSkillPacket.class,
         C2STuskSkillPacket::encode,
         C2STuskSkillPacket::decode,
         C2STuskSkillPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_SERVER)
      );
      CHANNEL.registerMessage(
         nextId(),
         C2STuskHerbalTeaPacket.class,
         C2STuskHerbalTeaPacket::encode,
         C2STuskHerbalTeaPacket::decode,
         C2STuskHerbalTeaPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_SERVER)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CTuskHerbalTeaStatePacket.class,
         S2CTuskHerbalTeaStatePacket::encode,
         S2CTuskHerbalTeaStatePacket::decode,
         S2CTuskHerbalTeaStatePacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CTuskGlideStatePacket.class,
         S2CTuskGlideStatePacket::encode,
         S2CTuskGlideStatePacket::decode,
         S2CTuskGlideStatePacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CTuskWormholeStatePacket.class,
         S2CTuskWormholeStatePacket::encode,
         S2CTuskWormholeStatePacket::decode,
         S2CTuskWormholeStatePacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CTuskAct1ShotVfxPacket.class,
         S2CTuskAct1ShotVfxPacket::encode,
         S2CTuskAct1ShotVfxPacket::decode,
         S2CTuskAct1ShotVfxPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CTuskAct4VTimeStopPacket.class,
         S2CTuskAct4VTimeStopPacket::encode,
         S2CTuskAct4VTimeStopPacket::decode,
         S2CTuskAct4VTimeStopPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CTuskSoundPacket.class,
         S2CTuskSoundPacket::encode,
         S2CTuskSoundPacket::decode,
         S2CTuskSoundPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         C2SStandTogglePacket.class,
         C2SStandTogglePacket::encode,
         C2SStandTogglePacket::decode,
         C2SStandTogglePacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_SERVER)
      );
      CHANNEL.registerMessage(
         nextId(),
         C2SStandAttackPacket.class,
         C2SStandAttackPacket::encode,
         C2SStandAttackPacket::decode,
         C2SStandAttackPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_SERVER)
      );
      CHANNEL.registerMessage(
         nextId(),
         C2SStandBarragePacket.class,
         C2SStandBarragePacket::encode,
         C2SStandBarragePacket::decode,
         C2SStandBarragePacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_SERVER)
      );
      CHANNEL.registerMessage(
         nextId(),
         C2SStandGuardPacket.class,
         C2SStandGuardPacket::encode,
         C2SStandGuardPacket::decode,
         C2SStandGuardPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_SERVER)
      );
      CHANNEL.registerMessage(
         nextId(),
         C2STheWorldSkillPacket.class,
         C2STheWorldSkillPacket::encode,
         C2STheWorldSkillPacket::decode,
         C2STheWorldSkillPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_SERVER)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CTheWorldCombatPacket.class,
         S2CTheWorldCombatPacket::encode,
         S2CTheWorldCombatPacket::decode,
         S2CTheWorldCombatPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CTimeStopAuthorityPacket.class,
         S2CTimeStopAuthorityPacket::encode,
         S2CTimeStopAuthorityPacket::decode,
         S2CTimeStopAuthorityPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CTheWorldTimeStopVfxPacket.class,
         S2CTheWorldTimeStopVfxPacket::encode,
         S2CTheWorldTimeStopVfxPacket::decode,
         S2CTheWorldTimeStopVfxPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CRoadRollerCinematicPacket.class,
         S2CRoadRollerCinematicPacket::encode,
         S2CRoadRollerCinematicPacket::decode,
         S2CRoadRollerCinematicPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CTheWorldTeleportVfxPacket.class,
         S2CTheWorldTeleportVfxPacket::encode,
         S2CTheWorldTeleportVfxPacket::decode,
         S2CTheWorldTeleportVfxPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         C2SToggleVampireCombatPacket.class,
         C2SToggleVampireCombatPacket::encode,
         C2SToggleVampireCombatPacket::decode,
         C2SToggleVampireCombatPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_SERVER)
      );
      CHANNEL.registerMessage(
         nextId(),
         C2SVampireBasicAttackPacket.class,
         C2SVampireBasicAttackPacket::encode,
         C2SVampireBasicAttackPacket::decode,
         C2SVampireBasicAttackPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_SERVER)
      );
      CHANNEL.registerMessage(
         nextId(),
         C2SVampireSkillCastPacket.class,
         C2SVampireSkillCastPacket::encode,
         C2SVampireSkillCastPacket::decode,
         C2SVampireSkillCastPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_SERVER)
      );
      CHANNEL.registerMessage(
         nextId(),
         C2SVampireLaserAimPacket.class,
         C2SVampireLaserAimPacket::encode,
         C2SVampireLaserAimPacket::decode,
         C2SVampireLaserAimPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_SERVER)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CSyncVampireDataPacket.class,
         S2CSyncVampireDataPacket::encode,
         S2CSyncVampireDataPacket::decode,
         S2CSyncVampireDataPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CVampireAttackHitboxDebugPacket.class,
         S2CVampireAttackHitboxDebugPacket::encode,
         S2CVampireAttackHitboxDebugPacket::decode,
         S2CVampireAttackHitboxDebugPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CPlayPlayerAnimationPacket.class,
         S2CPlayPlayerAnimationPacket::encode,
         S2CPlayPlayerAnimationPacket::decode,
         S2CPlayPlayerAnimationPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CTuskAct4VHitSequencePacket.class,
         S2CTuskAct4VHitSequencePacket::encode,
         S2CTuskAct4VHitSequencePacket::decode,
         S2CTuskAct4VHitSequencePacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CVampireStunPacket.class,
         S2CVampireStunPacket::encode,
         S2CVampireStunPacket::decode,
         S2CVampireStunPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CVampireCounterReadyEffectPacket.class,
         S2CVampireCounterReadyEffectPacket::encode,
         S2CVampireCounterReadyEffectPacket::decode,
         S2CVampireCounterReadyEffectPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CVampireFrozenVisualPacket.class,
         S2CVampireFrozenVisualPacket::encode,
         S2CVampireFrozenVisualPacket::decode,
         S2CVampireFrozenVisualPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CRaceFinaleStartPacket.class,
         S2CRaceFinaleStartPacket::encode,
         S2CRaceFinaleStartPacket::decode,
         S2CRaceFinaleStartPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CVampireFreezerHandEffectPacket.class,
         S2CVampireFreezerHandEffectPacket::encode,
         S2CVampireFreezerHandEffectPacket::decode,
         S2CVampireFreezerHandEffectPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CVampireFreezerPoseLockPacket.class,
         S2CVampireFreezerPoseLockPacket::encode,
         S2CVampireFreezerPoseLockPacket::decode,
         S2CVampireFreezerPoseLockPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CVampireLaserEffectPacket.class,
         S2CVampireLaserEffectPacket::encode,
         S2CVampireLaserEffectPacket::decode,
         S2CVampireLaserEffectPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CVampireLaserAimPacket.class,
         S2CVampireLaserAimPacket::encode,
         S2CVampireLaserAimPacket::decode,
         S2CVampireLaserAimPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CVampireBloodsuckingEffectPacket.class,
         S2CVampireBloodsuckingEffectPacket::encode,
         S2CVampireBloodsuckingEffectPacket::decode,
         S2CVampireBloodsuckingEffectPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CVampireWeakUltimatePacket.class,
         S2CVampireWeakUltimatePacket::encode,
         S2CVampireWeakUltimatePacket::decode,
         S2CVampireWeakUltimatePacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CStandArrowAwakeningVfxPacket.class,
         S2CStandArrowAwakeningVfxPacket::encode,
         S2CStandArrowAwakeningVfxPacket::decode,
         S2CStandArrowAwakeningVfxPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CRaceCinematicPacket.class,
         S2CRaceCinematicPacket::encode,
         S2CRaceCinematicPacket::decode,
         S2CRaceCinematicPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2CNpcSpeechPacket.class,
         S2CNpcSpeechPacket::encode,
         S2CNpcSpeechPacket::decode,
         S2CNpcSpeechPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2COpenNpcDialoguePacket.class,
         S2COpenNpcDialoguePacket::encode,
         S2COpenNpcDialoguePacket::decode,
         S2COpenNpcDialoguePacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         C2SNpcDialogueChoicePacket.class,
         C2SNpcDialogueChoicePacket::encode,
         C2SNpcDialogueChoicePacket::decode,
         C2SNpcDialogueChoicePacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_SERVER)
      );
      CHANNEL.registerMessage(
         nextId(),
         S2COpenDialoguePacket.class,
         S2COpenDialoguePacket::encode,
         S2COpenDialoguePacket::decode,
         S2COpenDialoguePacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_CLIENT)
      );
      CHANNEL.registerMessage(
         nextId(),
         C2SDialogueActionPacket.class,
         C2SDialogueActionPacket::encode,
         C2SDialogueActionPacket::decode,
         C2SDialogueActionPacket::handle,
         Optional.of(NetworkDirection.PLAY_TO_SERVER)
      );
   }

   public static void sendToServer(Object packet) {
      CHANNEL.sendToServer(packet);
   }

   public static void sendSpinSync(ServerPlayer player) {
      if (player != null) {
         CHANNEL.send(
            PacketDistributor.PLAYER.with(() -> player),
            new S2CSyncSpinDataPacket(
               SpinData.isSpinUser(player),
               SpinData.hasStartedBook(player),
               SpinData.getCompletedLessons(player),
               SpinData.isCorpseLeftArmBound(player),
               SpinData.hasObservedSunflower(player),
               SpinData.hasObservedNautilus(player),
               SpinData.getCompanionHorseUuid(player).isPresent(),
               SpinData.getCompanionHorseUuid(player).orElse(null),
               SpinData.hasReadLessonFive(player),
               SpinData.getHorseStamina(player),
               SpinData.getSpinGauge(player),
               Math.max(SpinRuntime.state(player).getSpinVisualGauge(), SpinData.getSpinGauge(player)),
               SpinRuntime.state(player).isGoldenRectangleCharging(),
               SpinRuntime.state(player).isSpinChargeMounted(),
               SpinRuntime.state(player).isGoldenRectangleReady(),
               SpinRuntime.state(player).getSpinDecayDelayTicks(),
               SpinHorseController.isCompleteGoldenRotationActive(player)
            )
         );
         sendSpinPresentationToTracking(player);
      }
   }

   public static void sendSpinPresentation(ServerPlayer recipient, ServerPlayer subject) {
      if (recipient != null && subject != null) {
         CHANNEL.send(PacketDistributor.PLAYER.with(() -> recipient), createSpinPresentation(subject));
      }
   }

   public static void sendSpinPresentationToTracking(ServerPlayer subject) {
      if (subject != null) {
         CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> subject), createSpinPresentation(subject));
      }
   }

   private static S2CSpinPlayerPresentationPacket createSpinPresentation(ServerPlayer player) {
      int spinGauge = SpinData.getSpinGauge(player);
      boolean tuskOwned = StandManager.getStandType(player).orElse(null) == StandType.TUSK;
      return new S2CSpinPlayerPresentationPacket(
         player.getUUID(),
         SpinData.isSpinUser(player),
         spinGauge,
         Math.max(SpinRuntime.state(player).getSpinVisualGauge(), spinGauge) & 32767
            | (TuskData.getRightNails(player) & 15) << 16
            | (TuskData.getLeftNails(player) & 15) << 20
            | 268435456,
         tuskOwned,
         !tuskOwned || TuskData.isActiveRightArm(player)
      );
   }

   public static void sendOpenSpinLessonBook(ServerPlayer player) {
      if (player != null) {
         int unlockedTuskAct = StandManager.getStandType(player).orElse(null) == StandType.TUSK ? TuskData.getUnlockedAct(player) : 0;
         CHANNEL.send(
            PacketDistributor.PLAYER.with(() -> player),
            new S2COpenSpinLessonBookPacket(
               SpinData.getCompletedLessons(player),
               SpinData.isCorpseLeftArmBound(player),
               SpinData.hasObservedSunflower(player),
               SpinData.hasObservedNautilus(player),
               unlockedTuskAct
            )
         );
      }
   }

   public static void sendSpinCorpseBinding(ServerPlayer player) {
      if (player != null) {
         CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new S2CSpinCorpseBindingPacket());
      }
   }

   public static void sendTuskSync(ServerPlayer player) {
      if (player != null) {
         boolean owned = StandManager.getStandType(player).orElse(null) == StandType.TUSK;
         TuskRuntime.State runtime = TuskRuntime.state(player);
         int currentAct = TuskData.getCurrentAct(player);
         int primaryCooldown = currentAct != 2 && currentAct != 3 ? runtime.act1PrimaryCooldownTicks : runtime.act2PrimaryCooldownTicks;
         int volleyCooldown = currentAct == 2 ? runtime.act2VolleyCooldownTicks : runtime.act1VolleyCooldownTicks;
         CHANNEL.send(
            PacketDistributor.PLAYER.with(() -> player),
            new S2CSyncTuskDataPacket(
               owned,
               TuskData.getUnlockedAct(player),
               currentAct,
               TuskData.getRightNails(player),
               TuskData.getLeftNails(player),
               TuskData.isActiveRightArm(player),
               primaryCooldown,
               volleyCooldown,
               runtime.act1GlideCooldownTicks,
               runtime.act4RemoteRushCooldownTicks,
               runtime.act4BarrageCooldownTicks,
               TuskCombatHandler.getSkillLockState(player)
            )
         );
         sendSpinPresentationToTracking(player);
      }
   }

   public static void sendTheWorldSync(
      ServerPlayer player,
      int[] cooldownTicks,
      int[] cooldownTotalTicks,
      boolean standOwned,
      boolean timeStopCharging,
      int timeStopChargeTicks,
      boolean knifeCharging,
      int knifeChargeTicks,
      int counterReadyTicks,
      int rushType,
      boolean timeStopActive,
      boolean counterTimeStop,
      UUID timeStopOwner,
      int timeStopRemainingTicks,
      int timeStopTotalTicks
   ) {
      if (player != null) {
         boolean localPlayerIsTimeStopOwner = timeStopActive && timeStopOwner != null && timeStopOwner.equals(player.getUUID());
         int timeStopOwnerStandEntityId = -1;
         if (timeStopActive && timeStopOwner != null && player.serverLevel().getPlayerByUUID(timeStopOwner) instanceof ServerPlayer ownerPlayer) {
            AbstractStandEntity ownerStand = StandManager.findOwnedStand(ownerPlayer);
            if (ownerStand != null && ownerStand.isAlive() && !ownerStand.isRemoved()) {
               timeStopOwnerStandEntityId = ownerStand.getId();
            }
         }

         CHANNEL.send(
            PacketDistributor.PLAYER.with(() -> player),
            new S2CTheWorldCombatPacket(
               cooldownTicks,
               cooldownTotalTicks,
               standOwned,
               timeStopCharging,
               timeStopChargeTicks,
               knifeCharging,
               knifeChargeTicks,
               counterReadyTicks,
               rushType,
               timeStopActive,
               counterTimeStop,
               timeStopOwner,
               localPlayerIsTimeStopOwner,
               timeStopOwnerStandEntityId,
               timeStopRemainingTicks,
               timeStopTotalTicks
            )
         );
      }
   }

   public static void sendTimeStopAuthority(ServerLevel level) {
      if (level != null) {
         S2CTimeStopAuthorityPacket packet = createTimeStopAuthority(level);

         for (ServerPlayer player : level.players()) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
         }
      }
   }

   public static void sendTimeStopAuthority(ServerPlayer recipient) {
      if (recipient != null) {
         CHANNEL.send(PacketDistributor.PLAYER.with(() -> recipient), createTimeStopAuthority(recipient.serverLevel()));
      }
   }

   private static S2CTimeStopAuthorityPacket createTimeStopAuthority(ServerLevel level) {
      boolean active = TheWorldTimeStopManager.isActive(level);
      UUID ownerUuid = TheWorldTimeStopManager.getOwner(level);
      int ownerEntityId = -1;
      int ownerStandEntityId = -1;
      if (active && ownerUuid != null && level.getPlayerByUUID(ownerUuid) instanceof ServerPlayer owner) {
         ownerEntityId = owner.getId();
         AbstractStandEntity stand = StandManager.findOwnedStand(owner);
         if (stand != null && stand.isAlive() && !stand.isRemoved()) {
            ownerStandEntityId = stand.getId();
         }
      }

      return new S2CTimeStopAuthorityPacket(active, ownerUuid, ownerEntityId, ownerStandEntityId);
   }

   public static void sendTheWorldTimeStopVfx(ServerPlayer caster, boolean longCast, int stoppedDurationTicks) {
      if (caster != null) {
         AbstractStandEntity stand = StandManager.findOwnedStand(caster);
         int standEntityId = stand == null ? -1 : stand.getId();
         Vec3 origin = caster.position();
         long seed = caster.getUUID().getMostSignificantBits() ^ caster.getUUID().getLeastSignificantBits() ^ caster.serverLevel().getGameTime();
         S2CTheWorldTimeStopVfxPacket packet = new S2CTheWorldTimeStopVfxPacket(
            caster.getId(),
            standEntityId,
            longCast,
            Math.max(1, stoppedDurationTicks),
            origin.x,
            origin.y,
            origin.z,
            caster.getYRot(),
            seed
         );

         for (ServerPlayer player : caster.serverLevel().players()) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
         }
      }
   }

   public static void sendRoadRollerCinematicStart(ServerPlayer recipient, ServerPlayer caster, TheWorldRoadRollerMotion.MotionPlan plan, int sequenceAge) {
      if (recipient != null && caster != null && plan != null) {
         CHANNEL.send(PacketDistributor.PLAYER.with(() -> recipient), S2CRoadRollerCinematicPacket.start(caster.getUUID(), plan, sequenceAge));
      }
   }

   public static void sendRoadRollerCinematicStop(ServerPlayer recipient, UUID casterUuid) {
      if (recipient != null && casterUuid != null) {
         CHANNEL.send(PacketDistributor.PLAYER.with(() -> recipient), S2CRoadRollerCinematicPacket.stop(casterUuid));
      }
   }

   public static void sendTheWorldTeleportVfx(ServerPlayer player) {
      if (player != null) {
         CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new S2CTheWorldTeleportVfxPacket());
      }
   }

   public static void sendVampireSync(ServerPlayer player) {
      if (player != null) {
         int[] cooldownTicks = new int[6];
         int[] cooldownTotalTicks = new int[6];

         for (VampireSkillSlot slot : VampireSkillSlot.values()) {
            cooldownTicks[slot.index()] = VampireSkillRuntime.getCooldown(player, slot);
            VampireSkill skill = VampireSkillRegistry.get(slot);
            cooldownTotalTicks[slot.index()] = skill == null ? 0 : Math.max(0, skill.cooldownTicks());
         }

         CHANNEL.send(
            PacketDistributor.PLAYER.with(() -> player),
            new S2CSyncVampireDataPacket(
               VampireData.isVampire(player),
               VampireData.isCombatMode(player),
               VampireData.getComboIndex(player),
               VampireData.getAttackCooldown(player),
               VampireData.getAttackMoveLockTicks(player),
               cooldownTicks,
               cooldownTotalTicks
            )
         );
      }
   }

   public static void sendVampireAttackHitboxDebugToTracking(Entity entity, AABB box, boolean finisher) {
      if (entity != null && box != null) {
         CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity), new S2CVampireAttackHitboxDebugPacket(box, finisher, 4));
      }
   }

   public static void sendPlayerAnimationToTracking(Entity entity, String animationName) {
      if (entity != null) {
         CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity), new S2CPlayPlayerAnimationPacket(entity.getId(), animationName));
      }
   }

   public static void sendTuskAct4VHitSequenceToTracking(Entity owner, Entity victim, Entity stand, Entity hole, int durationTicks) {
      if (owner != null) {
         S2CTuskAct4VHitSequencePacket packet = new S2CTuskAct4VHitSequencePacket(
            owner.getId(),
            victim == null ? -1 : victim.getId(),
            stand == null ? -1 : stand.getId(),
            hole == null ? -1 : hole.getId(),
            Math.max(0, durationTicks),
            owner.level().getGameTime(),
            victim == null ? 0.0 : victim.getX(),
            victim == null ? 0.0 : victim.getY(),
            victim == null ? 0.0 : victim.getZ(),
            victim == null ? 0.0F : victim.getYRot(),
            victim == null ? 0.0F : victim.getXRot()
         );
         if (owner.level() instanceof ServerLevel serverLevel) {
            double radiusSqr = 36864.0;
            UUID ownerUuid = owner.getUUID();
            UUID victimUuid = victim instanceof ServerPlayer serverVictim ? serverVictim.getUUID() : null;

            for (ServerPlayer recipient : serverLevel.players()) {
               boolean forcedActor = recipient.getUUID().equals(ownerUuid) || victimUuid != null && recipient.getUUID().equals(victimUuid);
               if (forcedActor || !(recipient.distanceToSqr(owner) > radiusSqr)) {
                  CHANNEL.send(PacketDistributor.PLAYER.with(() -> recipient), packet);
               }
            }
         } else {
            CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), packet);
         }
      }
   }

   public static void sendTuskHerbalTeaStateToTracking(Entity player, boolean active, int durationTicks) {
      if (player != null) {
         CHANNEL.send(
            PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
            new S2CTuskHerbalTeaStatePacket(player.getId(), active, Math.max(0, durationTicks))
         );
      }
   }

   public static void sendTuskGlideStateToTracking(Entity player, boolean active, Vec3 normal, Vec3 direction, Vec3 velocity) {
      if (player != null) {
         CHANNEL.send(
            PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
            new S2CTuskGlideStatePacket(
               player.getId(),
               active,
               normal == null ? Vec3.ZERO : normal,
               direction == null ? Vec3.ZERO : direction,
               velocity == null ? Vec3.ZERO : velocity
            )
         );
      }
   }

   public static void sendTuskWormholeStateToTracking(Entity player, boolean active, Vec3 surfaceNormal, int targetId) {
      if (player != null) {
         CHANNEL.send(
            PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
            new S2CTuskWormholeStatePacket(player.getId(), active, surfaceNormal == null ? new Vec3(0.0, 1.0, 0.0) : surfaceNormal, targetId)
         );
      }
   }

   public static void sendTuskAct1ShotVfxToTracking(Entity player, Vec3 origin, Vec3 target, boolean bluePalette, float originSphereScale) {
      sendTuskAct1ShotVfxToTracking(player, origin, target, bluePalette, originSphereScale, true);
   }

   public static void sendTuskAct1ShotVfxToTracking(
      Entity player, Vec3 origin, Vec3 target, boolean bluePalette, float originSphereScale, boolean firingRight
   ) {
      if (player != null && origin != null && target != null) {
         CHANNEL.send(
            PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
            new S2CTuskAct1ShotVfxPacket(origin, target, bluePalette, originSphereScale, player.getId(), firingRight)
         );
      }
   }

   public static void sendTuskAct4VTimeStop(ServerLevel level, boolean active, UUID ownerUuid, UUID horseUuid) {
      if (level != null) {
         S2CTuskAct4VTimeStopPacket packet = new S2CTuskAct4VTimeStopPacket(active, ownerUuid, horseUuid);

         for (ServerPlayer player : level.players()) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
         }
      }
   }

   public static void sendTuskAct4VTimeStop(ServerPlayer recipient, boolean active, UUID ownerUuid, UUID horseUuid) {
      if (recipient != null) {
         CHANNEL.send(PacketDistributor.PLAYER.with(() -> recipient), new S2CTuskAct4VTimeStopPacket(active, ownerUuid, horseUuid));
      }
   }

   public static void sendTuskSoundToTracking(Entity keyEntity, Entity followedEntity, ResourceLocation soundId, byte action, float volume, float pitch) {
      if (keyEntity != null && soundId != null) {
         Entity followed = followedEntity == null ? keyEntity : followedEntity;
         CHANNEL.send(
            PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> keyEntity),
            new S2CTuskSoundPacket(
               keyEntity.getId(),
               followed == null ? -1 : followed.getId(),
               soundId,
               action,
               false,
               followed == null ? keyEntity.position() : followed.position(),
               volume,
               pitch
            )
         );
      }
   }

   public static void sendTuskSoundToPlayer(
      ServerPlayer recipient, Entity keyEntity, Entity followedEntity, ResourceLocation soundId, byte action, float volume, float pitch
   ) {
      if (recipient != null && keyEntity != null && soundId != null) {
         Entity followed = followedEntity == null ? keyEntity : followedEntity;
         CHANNEL.send(
            PacketDistributor.PLAYER.with(() -> recipient),
            new S2CTuskSoundPacket(
               keyEntity.getId(),
               followed == null ? -1 : followed.getId(),
               soundId,
               action,
               false,
               followed == null ? keyEntity.position() : followed.position(),
               volume,
               pitch
            )
         );
      }
   }

   public static void sendTuskSoundNear(
      ServerLevel level, Vec3 position, int keyEntityId, int followEntityId, ResourceLocation soundId, byte action, float volume, float pitch, double radius
   ) {
      if (level != null && position != null && soundId != null) {
         S2CTuskSoundPacket packet = new S2CTuskSoundPacket(keyEntityId, followEntityId, soundId, action, false, position, volume, pitch);
         CHANNEL.send(
            PacketDistributor.NEAR.with(TargetPoint.p(position.x, position.y, position.z, Math.max(1.0, radius), level.dimension())),
            packet
         );
      }
   }

   public static void sendTuskFlatSoundNear(
      ServerLevel level,
      Vec3 center,
      int keyEntityId,
      ResourceLocation soundId,
      byte action,
      float volume,
      float pitch,
      double radius,
      ServerPlayer... forcedRecipients
   ) {
      if (level != null && center != null && soundId != null) {
         double radiusSqr = Math.max(1.0, radius) * Math.max(1.0, radius);
         Set<UUID> forced = new HashSet<>();
         if (forcedRecipients != null) {
            for (ServerPlayer recipient : forcedRecipients) {
               if (recipient != null && recipient.serverLevel() == level) {
                  forced.add(recipient.getUUID());
               }
            }
         }

         S2CTuskSoundPacket packet = new S2CTuskSoundPacket(keyEntityId, -1, soundId, action, true, Vec3.ZERO, volume, pitch);

         for (ServerPlayer recipientx : level.players()) {
            if (forced.contains(recipientx.getUUID()) || !(recipientx.distanceToSqr(center) > radiusSqr)) {
               CHANNEL.send(PacketDistributor.PLAYER.with(() -> recipientx), packet);
            }
         }
      }
   }

   public static void sendTuskFlatSoundToLevel(ServerLevel level, int keyEntityId, ResourceLocation soundId, byte action, float volume, float pitch) {
      if (level != null && soundId != null) {
         S2CTuskSoundPacket packet = new S2CTuskSoundPacket(keyEntityId, -1, soundId, action, true, Vec3.ZERO, volume, pitch);

         for (ServerPlayer recipient : level.players()) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> recipient), packet);
         }
      }
   }

   public static void sendVampireStunToPlayer(ServerPlayer player, int stunTicks) {
      if (player != null) {
         CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new S2CVampireStunPacket(Math.max(0, stunTicks)));
      }
   }

   public static void sendVampireCounterReadyEffectToTracking(Entity entity, int durationTicks) {
      if (entity != null) {
         CHANNEL.send(
            PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity),
            new S2CVampireCounterReadyEffectPacket(entity.getId(), Math.max(0, durationTicks))
         );
      }
   }

   public static void sendVampireFrozenVisualToTracking(Entity entity, int durationTicks, boolean shatter) {
      if (entity != null) {
         S2CVampireFrozenVisualPacket packet = createVampireFrozenVisual(entity, durationTicks, shatter);
         if (entity.level() instanceof ServerLevel serverLevel) {
            CHANNEL.send(
               PacketDistributor.NEAR.with(TargetPoint.p(entity.getX(), entity.getY(), entity.getZ(), 96.0, serverLevel.dimension())), packet
            );
         } else {
            CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity), packet);
         }
      }
   }

   public static void sendVampireFrozenVisual(ServerPlayer recipient, Entity entity, int durationTicks) {
      if (recipient != null && entity != null) {
         CHANNEL.send(PacketDistributor.PLAYER.with(() -> recipient), createVampireFrozenVisual(entity, durationTicks, false));
      }
   }

   private static S2CVampireFrozenVisualPacket createVampireFrozenVisual(Entity entity, int durationTicks, boolean shatter) {
      return new S2CVampireFrozenVisualPacket(
         entity.getId(), Math.max(0, durationTicks), shatter, entity.getX(), entity.getY(), entity.getZ(), entity.getBbWidth(), entity.getBbHeight()
      );
   }

   public static void sendVampireFreezerHandEffectToTracking(Entity caster, Entity target, int durationTicks) {
      if (caster != null) {
         S2CVampireFreezerHandEffectPacket packet = new S2CVampireFreezerHandEffectPacket(
            caster.getId(), target == null ? -1 : target.getId(), Math.max(0, durationTicks)
         );
         if (caster.level() instanceof ServerLevel serverLevel) {
            CHANNEL.send(
               PacketDistributor.NEAR.with(TargetPoint.p(caster.getX(), caster.getY(), caster.getZ(), 96.0, serverLevel.dimension())), packet
            );
         } else {
            CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> caster), packet);
         }
      }
   }

   public static void sendVampireFreezerPoseLockToTracking(Entity caster, int durationTicks, float yaw, float pitch) {
      sendVampireFreezerPoseLockToTracking(caster, durationTicks, yaw, yaw, yaw, pitch, 0, Math.max(0, durationTicks));
   }

   public static void sendVampireFreezerPoseLockToTracking(
      Entity caster, int durationTicks, float directYaw, float startYaw, float endYaw, float pitch, int directHoldTicks
   ) {
      sendVampireFreezerPoseLockToTracking(
         caster, durationTicks, directYaw, startYaw, endYaw, pitch, directHoldTicks, Math.max(0, durationTicks - directHoldTicks)
      );
   }

   public static void sendVampireFreezerPoseLockToTracking(
      Entity caster, int durationTicks, float directYaw, float startYaw, float endYaw, float pitch, int directHoldTicks, int sweepTicks
   ) {
      if (caster != null) {
         S2CVampireFreezerPoseLockPacket packet = new S2CVampireFreezerPoseLockPacket(
            caster.getId(), Math.max(0, durationTicks), directYaw, startYaw, endYaw, pitch, Math.max(0, directHoldTicks), Math.max(1, sweepTicks)
         );
         if (caster.level() instanceof ServerLevel serverLevel) {
            CHANNEL.send(
               PacketDistributor.NEAR.with(TargetPoint.p(caster.getX(), caster.getY(), caster.getZ(), 192.0, serverLevel.dimension())), packet
            );
         } else {
            CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> caster), packet);
         }
      }
   }

   public static void sendVampireLaserEffectToTracking(Entity caster, int durationTicks) {
      if (caster != null) {
         S2CVampireLaserEffectPacket packet = new S2CVampireLaserEffectPacket(caster.getId(), Math.max(0, durationTicks));
         if (caster.level() instanceof ServerLevel serverLevel) {
            CHANNEL.send(
               PacketDistributor.NEAR.with(TargetPoint.p(caster.getX(), caster.getY(), caster.getZ(), 192.0, serverLevel.dimension())), packet
            );
         } else {
            CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> caster), packet);
         }
      }
   }

   public static void sendVampireLaserAimToTracking(Entity caster, Vec3 direction, float bodyYaw) {
      if (caster != null && direction != null && Float.isFinite(bodyYaw)) {
         S2CVampireLaserAimPacket packet = new S2CVampireLaserAimPacket(
            caster.getId(), (float)direction.x, (float)direction.y, (float)direction.z, bodyYaw
         );
         if (caster.level() instanceof ServerLevel serverLevel) {
            CHANNEL.send(
               PacketDistributor.NEAR.with(TargetPoint.p(caster.getX(), caster.getY(), caster.getZ(), 192.0, serverLevel.dimension())), packet
            );
         } else {
            CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> caster), packet);
         }
      }
   }

   public static void sendVampireBloodsuckingEffectToTracking(Entity caster, Entity target, int durationTicks) {
      if (caster != null) {
         S2CVampireBloodsuckingEffectPacket packet = new S2CVampireBloodsuckingEffectPacket(
            caster.getId(), target == null ? -1 : target.getId(), Math.max(0, durationTicks)
         );
         if (caster.level() instanceof ServerLevel serverLevel) {
            CHANNEL.send(
               PacketDistributor.NEAR.with(TargetPoint.p(caster.getX(), caster.getY(), caster.getZ(), 192.0, serverLevel.dimension())), packet
            );
         } else {
            CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> caster), packet);
         }
      }
   }

   public static void sendVampireWeakUltimateToTracking(Entity caster, Entity target, int durationTicks, long randomSeed) {
      if (caster != null) {
         S2CVampireWeakUltimatePacket packet = new S2CVampireWeakUltimatePacket(
            caster.getId(), target == null ? -1 : target.getId(), Math.max(0, durationTicks), randomSeed, caster.level().getGameTime()
         );
         if (caster.level() instanceof ServerLevel serverLevel) {
            CHANNEL.send(
               PacketDistributor.NEAR.with(TargetPoint.p(caster.getX(), caster.getY(), caster.getZ(), 192.0, serverLevel.dimension())), packet
            );
         } else {
            CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> caster), packet);
         }
      }
   }

   public static void sendStandArrowAwakeningVfxToTracking(Entity caster, Vec3 lockedFeetPosition, float lockedYaw, int durationTicks) {
      if (caster != null && lockedFeetPosition != null) {
         S2CStandArrowAwakeningVfxPacket packet = new S2CStandArrowAwakeningVfxPacket(
            caster.getId(), lockedFeetPosition.x, lockedFeetPosition.y, lockedFeetPosition.z, lockedYaw, Math.max(0, durationTicks)
         );
         if (caster.level() instanceof ServerLevel serverLevel) {
            CHANNEL.send(
               PacketDistributor.NEAR.with(TargetPoint.p(caster.getX(), caster.getY(), caster.getZ(), 192.0, serverLevel.dimension())), packet
            );
         } else {
            CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> caster), packet);
         }
      }
   }

   public static void sendRaceCinematicStart(ServerPlayer player, S2CRaceCinematicPacket packet) {
      if (player != null && packet != null) {
         CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
      }
   }

   public static void sendRaceCinematicStop(ServerPlayer player) {
      if (player != null) {
         CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), S2CRaceCinematicPacket.stop());
      }
   }

   public static void sendNpcSpeech(Entity speaker, String speakerLabel, String text, int durationTicks) {
      if (speaker != null && speaker.level() instanceof ServerLevel serverLevel) {
         S2CNpcSpeechPacket packet = new S2CNpcSpeechPacket(speaker.getId(), speakerLabel, text, durationTicks);
         CHANNEL.send(
            PacketDistributor.NEAR.with(TargetPoint.p(speaker.getX(), speaker.getY(), speaker.getZ(), 28.0, serverLevel.dimension())),
            packet
         );
      }
   }

   public static void sendOpenNpcDialogue(ServerPlayer player, S2COpenNpcDialoguePacket packet) {
      if (player != null && packet != null) {
         CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
      }
   }

   public static void sendOpenDialogue(ServerPlayer player, S2COpenDialoguePacket packet) {
      if (player != null && packet != null) {
         CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
      }
   }

   public static void sendRaceFinale(ServerPlayer player, S2CRaceFinaleStartPacket packet) {
      if (player != null && packet != null) {
         CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
      }
   }

   private static int nextId() {
      return packetId++;
   }
}
