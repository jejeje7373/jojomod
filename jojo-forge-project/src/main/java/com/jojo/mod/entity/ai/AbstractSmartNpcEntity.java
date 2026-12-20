package com.jojo.mod.entity.ai;

import com.jojo.mod.cinematic.RaceCinematicManager;
import com.jojo.mod.dialogue.DialogueSpeaker;
import com.jojo.mod.entity.ai.social.NpcEventCoordinator;
import com.jojo.mod.network.ModNetwork;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.tslat.smartbrainlib.util.BrainUtils;

/**
 * Shared PathfinderMob base for SmartBrainLib-powered NPCs (Habitantes, Yefri, Fuko, Silas).
 * Persists HomePos and per-player reputation in NBT and bridges Brain ATTACK_TARGET with Mob.setTarget().
 */
public abstract class AbstractSmartNpcEntity extends PathfinderMob {
   private static final EntityDataAccessor<Boolean> DATA_DIALOGUE_AVAILABLE =
      SynchedEntityData.defineId(AbstractSmartNpcEntity.class, EntityDataSerializers.BOOLEAN);
   private static final Map<UUID, Long> LAST_AMBIENT_CHAT_TICK = new ConcurrentHashMap<>();
   public static final int REPUTATION_MIN = -100;
   public static final int REPUTATION_MAX = 100;
   public static final int LOW_REPUTATION_THRESHOLD = -20;
   public static final int HIGH_REPUTATION_THRESHOLD = 25;

   @Nullable
   protected BlockPos homePos;
   protected final Map<UUID, Integer> playerReputation = new HashMap<>();
   protected final Map<UUID, Integer> playerConversationCount = new HashMap<>();
   protected final Map<UUID, Integer> playerLoreStage = new HashMap<>();

   protected int socialCooldown = 60;
   protected int reactionCooldown = 40;
   protected int raceReactCooldown = 0;
   protected int reputationReactCooldown = 0;
   protected int dialogueFleeTicks = 0;
   @Nullable
   protected UUID temporaryFollowUuid = null;
   protected int temporaryFollowTicks = 0;
   protected boolean lastRaining = false;
   protected boolean lastThundering = false;
   private boolean syncingTargetFromBrain = false;
   @Nullable
   private UUID conversingPlayerUuid;
   private long lastRacerSeenTick = -1000L;
   private String lastSeenLeaderName = "";
   @Nullable
   private String lastAmbientSpeech;
   private long lastAmbientSpeechUntilTick = -1000L;

   public record ReputationShareResult(@Nullable UUID notablePlayerUuid, int notableScore) {
   }

   protected AbstractSmartNpcEntity(EntityType<? extends PathfinderMob> type, Level level) {
      super(type, level);
      if (this.getNavigation() instanceof GroundPathNavigation groundNav) {
         groundNav.setCanOpenDoors(true);
         groundNav.setCanPassDoors(true);
      }
   }

   @Override
   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(DATA_DIALOGUE_AVAILABLE, true);
   }

   public abstract NpcIdentity getNpcIdentity();

   public abstract String getNpcSpeakerName();

   public boolean isCinematicFrozen() {
      return RaceCinematicManager.isCinematicActor(this);
   }

   public boolean canFightThreats() {
      return true;
   }

   public boolean shouldFleeDangers() {
      return false;
   }

   public boolean isHostileToPlayers() {
      return false;
   }

   public boolean isBusyWithCompanion() {
      return false;
   }

   public boolean isRaceCheerForced() {
      return false;
   }

   public boolean isConversingWithPlayer() {
      return this.conversingPlayerUuid != null;
   }

   @Nullable
   public UUID getConversingPlayerUuid() {
      return this.conversingPlayerUuid;
   }

   public boolean isDialogueAvailableClient() {
      return this.entityData.get(DATA_DIALOGUE_AVAILABLE);
   }

   public boolean isDialogueFleeing() {
      return this.dialogueFleeTicks > 0;
   }

   public boolean isFleeingNow() {
      if (this.dialogueFleeTicks > 0) {
         return true;
      }
      return !this.level().isClientSide()
         && this.shouldFleeDangers()
         && this.getBrain() != null
         && BrainUtils.hasMemory(this, ModSmartBrainRegistry.NEARBY_DANGER.get());
   }

   public void triggerDialogueFlee(@Nullable LivingEntity threat, int ticks) {
      this.dialogueFleeTicks = Math.max(this.dialogueFleeTicks, Math.max(60, ticks));
      this.temporaryFollowUuid = null;
      this.temporaryFollowTicks = 0;
      if (!this.level().isClientSide()) {
         NpcEventCoordinator.cancelFor(this);
         if (this.isConversingWithPlayer()) {
            com.jojo.mod.dialogue.DialogueSessionManager.endNpcSession(this, false);
         }
         if (this.getBrain() != null && threat != null && threat.isAlive()) {
            BrainUtils.setMemory(this, ModSmartBrainRegistry.NEARBY_DANGER.get(), threat);
         }
      }
   }

   public void setTemporaryFollow(@Nullable UUID playerUuid, int ticks) {
      if (playerUuid == null || ticks <= 0) {
         this.temporaryFollowUuid = null;
         this.temporaryFollowTicks = 0;
      } else {
         this.temporaryFollowUuid = playerUuid;
         this.temporaryFollowTicks = ticks;
      }
   }

   @Nullable
   public UUID getTemporaryFollowUuid() {
      return this.temporaryFollowUuid;
   }

   public boolean isTemporaryFollowing() {
      return this.temporaryFollowUuid != null && this.temporaryFollowTicks > 0;
   }

   public void beginDialogueWith(ServerPlayer player) {
      if (player == null) {
         return;
      }
      if (!this.level().isClientSide()) {
         NpcEventCoordinator.cancelFor(this);
      }
      if (this.isSleeping()) {
         this.stopSleeping();
      }
      this.conversingPlayerUuid = player.getUUID();
      this.getNavigation().stop();
      this.getLookControl().setLookAt(player, 30.0F, 30.0F);
      if (!this.level().isClientSide() && this.getBrain() != null) {
         BrainUtils.clearMemory(this, MemoryModuleType.WALK_TARGET);
         BrainUtils.setMemory(this, ModSmartBrainRegistry.CONVERSING_WITH_PLAYER.get(), player);
         BrainUtils.setMemory(this, MemoryModuleType.LOOK_TARGET, new EntityTracker(player, true));
      }
   }

   public void endDialogueWith(@Nullable UUID expectedPlayerUuid) {
      if (expectedPlayerUuid == null || expectedPlayerUuid.equals(this.conversingPlayerUuid)) {
         this.conversingPlayerUuid = null;
         if (!this.level().isClientSide() && this.getBrain() != null) {
            BrainUtils.clearMemory(this, ModSmartBrainRegistry.CONVERSING_WITH_PLAYER.get());
         }
      }
   }

   public String getReputationTierLabel(@Nullable UUID playerUuid) {
      int score = this.getReputation(playerUuid);
      if (score <= -40) {
         return "Hostil";
      } else if (score <= -20) {
         return "Desconfiado";
      } else if (score < 20) {
         return "Neutral";
      } else if (score < 50) {
         return "Amigable";
      }
      return "Respetado";
   }

   @Override
   public void remove(RemovalReason reason) {
      if (!this.level().isClientSide()) {
         NpcEventCoordinator.cancelFor(this);
         if (this.isConversingWithPlayer()) {
            com.jojo.mod.dialogue.DialogueSessionManager.endNpcSession(this, true);
         }
      }
      super.remove(reason);
   }

   @Nullable
   public BlockPos getHomePos() {
      return this.homePos;
   }

   public void setHomePos(@Nullable BlockPos pos) {
      this.homePos = pos != null ? pos.immutable() : null;
   }

   public int getReputation(@Nullable UUID playerUuid) {
      if (playerUuid == null) {
         return 0;
      }
      return this.playerReputation.getOrDefault(playerUuid, 0);
   }

   public int modifyReputation(@Nullable UUID playerUuid, int delta) {
      if (playerUuid == null || delta == 0) {
         return 0;
      }
      int next = Mth.clamp(this.getReputation(playerUuid) + delta, REPUTATION_MIN, REPUTATION_MAX);
      this.playerReputation.put(playerUuid, next);
      return next;
   }

   public void setReputation(@Nullable UUID playerUuid, int value) {
      if (playerUuid == null) {
         return;
      }
      this.playerReputation.put(playerUuid, Mth.clamp(value, REPUTATION_MIN, REPUTATION_MAX));
   }

   public boolean hasLowReputation(@Nullable Player player) {
      return player != null && this.getReputation(player.getUUID()) <= LOW_REPUTATION_THRESHOLD;
   }

   public boolean hasHighReputation(@Nullable Player player) {
      return player != null && this.getReputation(player.getUUID()) >= HIGH_REPUTATION_THRESHOLD;
   }

   public Map<UUID, Integer> getReputationSnapshot() {
      return Collections.unmodifiableMap(new HashMap<>(this.playerReputation));
   }

   /**
    * Shares known player opinions gently with a social partner and returns the UUID of a notorious
    * low-reputation player if one was discussed.
    */
   @Nullable
   public UUID shareReputationWith(AbstractSmartNpcEntity partner) {
      if (partner == null || partner == this) {
         return null;
      }
      UUID notoriousPlayer = null;
      int worstScore = 0;

      for (Map.Entry<UUID, Integer> entry : this.playerReputation.entrySet()) {
         UUID playerId = entry.getKey();
         int myScore = entry.getValue();
         if (Math.abs(myScore) < 10) {
            continue;
         }
         int partnerScore = partner.getReputation(playerId);
         int step = Integer.compare(myScore, partnerScore) * Math.min(6, Math.abs(myScore - partnerScore));
         if (step != 0) {
            partner.modifyReputation(playerId, step);
         }
         if (myScore <= LOW_REPUTATION_THRESHOLD && myScore < worstScore) {
            worstScore = myScore;
            notoriousPlayer = playerId;
         }
      }

      for (Map.Entry<UUID, Integer> entry : partner.playerReputation.entrySet()) {
         UUID playerId = entry.getKey();
         int partnerScore = entry.getValue();
         if (Math.abs(partnerScore) < 10) {
            continue;
         }
         int myScore = this.getReputation(playerId);
         int step = Integer.compare(partnerScore, myScore) * Math.min(6, Math.abs(partnerScore - myScore));
         if (step != 0) {
            this.modifyReputation(playerId, step);
         }
         if (partnerScore <= LOW_REPUTATION_THRESHOLD && partnerScore < worstScore) {
            worstScore = partnerScore;
            notoriousPlayer = playerId;
         }
      }

      return notoriousPlayer;
   }

   public int getSocialCooldown() {
      return this.socialCooldown;
   }

   public void setSocialCooldown(int ticks) {
      this.socialCooldown = Math.max(0, ticks);
   }

   public boolean isOnSocialCooldown(long gameTime) {
      if (this.socialCooldown > 0) {
         return true;
      }
      if (!this.level().isClientSide() && this.getBrain() != null) {
         Long memUntil = BrainUtils.getMemory(this, ModSmartBrainRegistry.SOCIAL_COOLDOWN.get());
         return memUntil != null && gameTime < memUntil;
      }
      return false;
   }

   public void applySocialCooldown(long gameTime, int ticks) {
      int safeTicks = Math.max(0, ticks);
      this.socialCooldown = safeTicks;
      if (!this.level().isClientSide() && this.getBrain() != null) {
         if (safeTicks > 0) {
            this.getBrain().setMemoryWithExpiry(ModSmartBrainRegistry.SOCIAL_COOLDOWN.get(), gameTime + safeTicks, safeTicks);
         } else {
            BrainUtils.clearMemory(this, ModSmartBrainRegistry.SOCIAL_COOLDOWN.get());
         }
      }
   }

   public void recordRacerSeen(long gameTime, @Nullable String leaderName) {
      this.lastRacerSeenTick = gameTime;
      if (leaderName != null && !leaderName.isEmpty()) {
         this.lastSeenLeaderName = leaderName;
      }
   }

   public long getLastRacerSeenTick() {
      return this.lastRacerSeenTick;
   }

   public String getLastSeenLeaderName() {
      return this.lastSeenLeaderName == null ? "" : this.lastSeenLeaderName;
   }

   /**
    * Averages/shares known player opinions between two NPCs so reputation spreads organically through gossip,
    * returning the most notable player UUID and score discussed (if any).
    */
   public ReputationShareResult averageAndShareReputationWith(AbstractSmartNpcEntity partner) {
      if (partner == null || partner == this) {
         return new ReputationShareResult(null, 0);
      }
      Set<UUID> allPlayers = new HashSet<>(this.playerReputation.keySet());
      allPlayers.addAll(partner.playerReputation.keySet());

      UUID notableId = null;
      int notableScore = 0;
      int bestAbs = 0;

      for (UUID playerId : allPlayers) {
         int scoreA = this.getReputation(playerId);
         int scoreB = partner.getReputation(playerId);
         if (Math.abs(scoreA) < 5 && Math.abs(scoreB) < 5) {
            continue;
         }
         int avg = Math.round((scoreA + scoreB) / 2.0F);
         int stepA = Mth.clamp(avg - scoreA, -8, 8);
         int stepB = Mth.clamp(avg - scoreB, -8, 8);
         if (stepA != 0) {
            scoreA = this.modifyReputation(playerId, stepA);
         }
         if (stepB != 0) {
            scoreB = partner.modifyReputation(playerId, stepB);
         }
         int combinedAbs = Math.max(Math.abs(scoreA), Math.abs(scoreB));
         int extreme = Math.abs(scoreA) >= Math.abs(scoreB) ? scoreA : scoreB;
         if ((extreme <= LOW_REPUTATION_THRESHOLD || extreme >= HIGH_REPUTATION_THRESHOLD) && combinedAbs > bestAbs) {
            bestAbs = combinedAbs;
            notableId = playerId;
            notableScore = extreme;
         }
      }
      return new ReputationShareResult(notableId, notableScore);
   }

   public int getReactionCooldown() {
      return this.reactionCooldown;
   }

   public void setReactionCooldown(int ticks) {
      this.reactionCooldown = Math.max(0, ticks);
   }

   public int getConversationCount(@Nullable UUID playerUuid) {
      return playerUuid == null ? 0 : this.playerConversationCount.getOrDefault(playerUuid, 0);
   }

   public int incrementConversationCount(@Nullable UUID playerUuid) {
      if (playerUuid == null) {
         return 0;
      }
      int next = this.getConversationCount(playerUuid) + 1;
      this.playerConversationCount.put(playerUuid, next);
      return next;
   }

   public int getLoreStage(@Nullable UUID playerUuid) {
      return playerUuid == null ? 0 : Mth.clamp(this.playerLoreStage.getOrDefault(playerUuid, 0), 0, 3);
   }

   public void setLoreStage(@Nullable UUID playerUuid, int stage) {
      if (playerUuid == null) {
         return;
      }
      int clamped = Mth.clamp(stage, 0, 3);
      if (clamped == 0) {
         this.playerLoreStage.remove(playerUuid);
      } else {
         this.playerLoreStage.put(playerUuid, clamped);
      }
   }

   public int advanceLoreStage(@Nullable UUID playerUuid) {
      if (playerUuid == null) {
         return 0;
      }
      int next = Mth.clamp(this.getLoreStage(playerUuid) + 1, 0, 3);
      this.setLoreStage(playerUuid, next);
      return next;
   }

   public int advanceLoreStageTo(@Nullable UUID playerUuid, int minTarget) {
      if (playerUuid == null) {
         return 0;
      }
      int next = Math.max(this.getLoreStage(playerUuid), Mth.clamp(minTarget, 0, 3));
      this.setLoreStage(playerUuid, next);
      return next;
   }

   public int getRaceReactCooldown() {
      return this.raceReactCooldown;
   }

   public void setRaceReactCooldown(int ticks) {
      this.raceReactCooldown = Math.max(0, ticks);
   }

   public int getReputationReactCooldown() {
      return this.reputationReactCooldown;
   }

   public void setReputationReactCooldown(int ticks) {
      this.reputationReactCooldown = Math.max(0, ticks);
   }

   public boolean consumeWeatherTransitionThunder(boolean thunderingNow) {
      boolean started = thunderingNow && !this.lastThundering;
      this.lastThundering = thunderingNow;
      return started;
   }

   public boolean consumeWeatherTransitionRain(boolean rainingNow) {
      boolean started = rainingNow && !this.lastRaining;
      this.lastRaining = rainingNow;
      return started;
   }

   protected void tickSharedSmartTimers() {
      if (this.socialCooldown > 0) {
         this.socialCooldown--;
      }
      if (this.reactionCooldown > 0) {
         this.reactionCooldown--;
      }
      if (this.raceReactCooldown > 0) {
         this.raceReactCooldown--;
      }
      if (this.reputationReactCooldown > 0) {
         this.reputationReactCooldown--;
      }
      if (this.dialogueFleeTicks > 0) {
         this.dialogueFleeTicks--;
         if (this.dialogueFleeTicks == 0 && !this.level().isClientSide() && this.getBrain() != null) {
            BrainUtils.clearMemory(this, ModSmartBrainRegistry.NEARBY_DANGER.get());
         }
      }
      if (this.temporaryFollowTicks > 0) {
         this.temporaryFollowTicks--;
         if (this.temporaryFollowTicks == 0) {
            this.temporaryFollowUuid = null;
         }
      }
      if (!this.level().isClientSide()) {
         boolean available = this.isAlive()
            && !this.isCinematicFrozen()
            && !this.isHostileToPlayers()
            && this.getTarget() == null
            && !this.isFleeingNow()
            && !this.isConversingWithPlayer();
         this.entityData.set(DATA_DIALOGUE_AVAILABLE, available);
      }
      if (this.homePos == null) {
         this.homePos = this.blockPosition();
      }
   }

   /**
    * Synchronizes SmartBrainLib's MemoryModuleType.ATTACK_TARGET with Mob.getTarget() so both
    * JCraft's JEnemies and our custom Stand combat controllers work seamlessly.
    */
   protected void syncBrainAttackTarget() {
      if (this.level().isClientSide() || this.getBrain() == null) {
         return;
      }
      LivingEntity brainTarget = BrainUtils.getMemory(this, MemoryModuleType.ATTACK_TARGET);
      LivingEntity mobTarget = this.getTarget();

      if (this.isCinematicFrozen()) {
         if (brainTarget != null) {
            BrainUtils.clearMemory(this, MemoryModuleType.ATTACK_TARGET);
         }
         if (mobTarget != null) {
            super.setTarget(null);
         }
         return;
      }

      if (brainTarget != null && (!brainTarget.isAlive() || brainTarget.isRemoved())) {
         BrainUtils.clearMemory(this, MemoryModuleType.ATTACK_TARGET);
         brainTarget = null;
      }
      if (mobTarget != null && (!mobTarget.isAlive() || mobTarget.isRemoved())) {
         super.setTarget(null);
         mobTarget = null;
      }

      if (brainTarget != null && mobTarget != brainTarget) {
         this.syncingTargetFromBrain = true;
         try {
            this.setTarget(brainTarget);
         } finally {
            this.syncingTargetFromBrain = false;
         }
         if (this.getTarget() == null) {
            BrainUtils.clearMemory(this, MemoryModuleType.ATTACK_TARGET);
         }
      } else if (brainTarget == null && mobTarget != null) {
         BrainUtils.setMemory(this, MemoryModuleType.ATTACK_TARGET, mobTarget);
      }
   }

   @Override
   public void setTarget(@Nullable LivingEntity target) {
      super.setTarget(target);
      if (!this.syncingTargetFromBrain && !this.level().isClientSide() && this.getBrain() != null) {
         LivingEntity actual = this.getTarget();
         if (actual != null && actual.isAlive()) {
            NpcEventCoordinator.cancelFor(this);
            BrainUtils.setMemory(this, MemoryModuleType.ATTACK_TARGET, actual);
         } else {
            BrainUtils.clearMemory(this, MemoryModuleType.ATTACK_TARGET);
         }
      }
   }

   public void speakAmbientSocialLine(
      String text,
      int durationTicks,
      float voicePitchMultiplier,
      @Nullable UUID eventInstanceId,
      boolean allowNearbyChat
   ) {
      if (this.level().isClientSide() || text == null || text.isEmpty() || !(this.level() instanceof ServerLevel sl)) {
         return;
      }
      String speakerName = this.getNpcSpeakerName();
      this.rememberAmbientSpeech(text, durationTicks);
      ModNetwork.sendNpcSpeech(this, speakerName, text, durationTicks);

      DialogueSpeaker speaker = DialogueSpeaker.forNpc(this);
      SoundEvent voiceSound = ForgeRegistries.SOUND_EVENTS.getValue(speaker.voiceSoundId());
      if (voiceSound == null) {
         voiceSound = SoundEvents.NOTE_BLOCK_HARP.value();
      }
      float jitter = (this.random.nextFloat() * 2.0F - 1.0F) * speaker.voicePitchVariance();
      float pitch = Mth.clamp(speaker.voiceBasePitch() * voicePitchMultiplier + jitter, 0.5F, 2.0F);
      sl.playSound(null, this.getX(), this.getY(), this.getZ(), voiceSound, SoundSource.NEUTRAL, speaker.voiceVolume() * 0.9F, pitch);

      if (allowNearbyChat) {
         long now = sl.getGameTime();
         double maxDistSq = NpcEventCoordinator.AMBIENT_CHAT_RADIUS * NpcEventCoordinator.AMBIENT_CHAT_RADIUS;
         for (ServerPlayer player : sl.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(NpcEventCoordinator.AMBIENT_CHAT_RADIUS))) {
            if (player.isAlive()
               && !player.isSpectator()
               && player.distanceToSqr(this) <= maxDistSq
               && NpcEventCoordinator.canSendAmbientChatTo(player, eventInstanceId, now)) {
               player.sendSystemMessage(
                  Component.literal("«").withStyle(ChatFormatting.DARK_GRAY)
                     .append(Component.literal(speakerName).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC))
                     .append(Component.literal("» ").withStyle(ChatFormatting.DARK_GRAY))
                     .append(Component.literal(text).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC))
               );
            }
         }
      }
   }

   public void speakSmartLine(String text, int durationTicks, boolean allowAmbientChat) {
      this.speakSmartLine(text, durationTicks, allowAmbientChat, true);
   }

   public void speakSmartLine(String text, int durationTicks, boolean allowAmbientChat, boolean rememberForDialogue) {
      if (this.level().isClientSide() || text == null || text.isEmpty()) {
         return;
      }
      if (rememberForDialogue) {
         this.rememberAmbientSpeech(text, durationTicks);
      }
      String speakerName = this.getNpcSpeakerName();
      ModNetwork.sendNpcSpeech(this, speakerName, text, durationTicks);
      if (allowAmbientChat && this.level() instanceof ServerLevel sl) {
         long now = sl.getGameTime();
         for (ServerPlayer player : sl.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(10.0))) {
            Long last = LAST_AMBIENT_CHAT_TICK.get(player.getUUID());
            if (last == null || now - last >= 240L) {
               LAST_AMBIENT_CHAT_TICK.put(player.getUUID(), now);
               player.sendSystemMessage(
                  Component.literal(speakerName + ": ").withStyle(ChatFormatting.GOLD)
                     .append(Component.literal(text).withStyle(ChatFormatting.WHITE))
               );
            }
         }
      }
   }

   protected void rememberAmbientSpeech(String text, int durationTicks) {
      if (text == null || text.isEmpty() || this.isConversingWithPlayer()) {
         return;
      }
      this.lastAmbientSpeech = text;
      long windowTicks = Math.max(300L, durationTicks + 140L);
      this.lastAmbientSpeechUntilTick = this.level().getGameTime() + windowTicks;
   }

   public boolean hasRecentAmbientSpeech() {
      return this.lastAmbientSpeech != null
         && !this.lastAmbientSpeech.isEmpty()
         && this.level().getGameTime() <= this.lastAmbientSpeechUntilTick;
   }

   @Nullable
   public String getRecentAmbientSpeech() {
      return this.hasRecentAmbientSpeech() ? this.lastAmbientSpeech : null;
   }

   public void clearRecentAmbientSpeech() {
      this.lastAmbientSpeech = null;
      this.lastAmbientSpeechUntilTick = -1000L;
   }

   @Override
   public void addAdditionalSaveData(CompoundTag tag) {
      super.addAdditionalSaveData(tag);
      if (this.homePos != null) {
         tag.putLong("HomePos", this.homePos.asLong());
      }
      ListTag repList = new ListTag();
      for (Map.Entry<UUID, Integer> entry : this.playerReputation.entrySet()) {
         if (entry.getValue() != 0) {
            CompoundTag item = new CompoundTag();
            item.putUUID("UUID", entry.getKey());
            item.putInt("Score", entry.getValue());
            repList.add(item);
         }
      }
      tag.put("PlayerReputation", repList);

      ListTag convList = new ListTag();
      for (Map.Entry<UUID, Integer> entry : this.playerConversationCount.entrySet()) {
         if (entry.getValue() > 0) {
            CompoundTag item = new CompoundTag();
            item.putUUID("UUID", entry.getKey());
            item.putInt("Value", entry.getValue());
            convList.add(item);
         }
      }
      tag.put("PlayerConversations", convList);

      ListTag stageList = new ListTag();
      for (Map.Entry<UUID, Integer> entry : this.playerLoreStage.entrySet()) {
         if (entry.getValue() > 0) {
            CompoundTag item = new CompoundTag();
            item.putUUID("UUID", entry.getKey());
            item.putInt("Value", Mth.clamp(entry.getValue(), 0, 3));
            stageList.add(item);
         }
      }
      tag.put("PlayerLoreStage", stageList);
   }

   @Override
   public void readAdditionalSaveData(CompoundTag tag) {
      super.readAdditionalSaveData(tag);
      if (tag.contains("HomePos")) {
         this.homePos = BlockPos.of(tag.getLong("HomePos"));
      }
      this.playerReputation.clear();
      if (tag.contains("PlayerReputation", Tag.TAG_LIST)) {
         ListTag repList = tag.getList("PlayerReputation", Tag.TAG_COMPOUND);
         for (int i = 0; i < repList.size(); i++) {
            CompoundTag item = repList.getCompound(i);
            if (item.hasUUID("UUID")) {
               this.setReputation(item.getUUID("UUID"), item.getInt("Score"));
            }
         }
      }
      this.playerConversationCount.clear();
      if (tag.contains("PlayerConversations", Tag.TAG_LIST)) {
         ListTag convList = tag.getList("PlayerConversations", Tag.TAG_COMPOUND);
         for (int i = 0; i < convList.size(); i++) {
            CompoundTag item = convList.getCompound(i);
            if (item.hasUUID("UUID")) {
               this.playerConversationCount.put(item.getUUID("UUID"), Math.max(0, item.getInt("Value")));
            }
         }
      }
      this.playerLoreStage.clear();
      if (tag.contains("PlayerLoreStage", Tag.TAG_LIST)) {
         ListTag stageList = tag.getList("PlayerLoreStage", Tag.TAG_COMPOUND);
         for (int i = 0; i < stageList.size(); i++) {
            CompoundTag item = stageList.getCompound(i);
            if (item.hasUUID("UUID")) {
               this.setLoreStage(item.getUUID("UUID"), item.getInt("Value"));
            }
         }
      }
   }
}
