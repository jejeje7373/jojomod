package com.jojo.mod.mob;

import com.jojo.mod.cinematic.RaceCinematicManager;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.HabitantSbrPersona;
import com.jojo.mod.entity.ai.NpcIdentity;
import com.jojo.mod.entity.ai.SmartNpcBrainFactory;
import com.jojo.mod.entity.ai.social.NpcEventCoordinator;
import com.jojo.mod.entity.projectile.TuskNailProjectile;
import com.jojo.mod.mob.lore.HabitantLoreManager;
import com.jojo.mod.mob.lore.HabitantLoreProfile;
import com.jojo.mod.mob.lore.HabitantPersonality;
import com.jojo.mod.mob.lore.NarrativeArchetype;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.quest.NpcDialogueServerHandler;
import com.jojo.mod.registry.ModEntities;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.registry.ModSounds;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.entity.TheWorldStandEntity;
import com.jojo.mod.stand.entity.TuskStandEntity;
import com.jojo.mod.stand.theworld.TheWorldTimeStopManager;
import com.jojo.mod.stand.tusk.TuskAct4VTimeStopManager;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.common.tickable.JEnemies;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.BossEvent.BossBarOverlay;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.tslat.smartbrainlib.api.SmartBrainOwner;
import net.tslat.smartbrainlib.api.core.BrainActivityGroup;
import net.tslat.smartbrainlib.api.core.SmartBrainProvider;
import net.tslat.smartbrainlib.api.core.sensor.ExtendedSensor;
import net.tslat.smartbrainlib.util.BrainUtils;

public class HabitantEntity extends AbstractSmartNpcEntity implements SmartBrainOwner<HabitantEntity> {
   public static final int SKIN_COUNT = 8;
   public static final int STAND_NONE = -1;
   public static final int STAND_THE_WORLD = 0;
   public static final int STAND_TUSK = 1;
   public static final int STAND_JCRAFT = 2;
   public static final float STAND_AWAKEN_CHANCE = 0.30F;

   private static final EntityDataAccessor<Integer> SKIN_INDEX = SynchedEntityData.defineId(HabitantEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Boolean> SLIM_MODEL = SynchedEntityData.defineId(HabitantEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Integer> ROLE_ID = SynchedEntityData.defineId(HabitantEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Boolean> HAS_STAND = SynchedEntityData.defineId(HabitantEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Integer> STAND_CATEGORY = SynchedEntityData.defineId(HabitantEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Integer> TUSK_ACT = SynchedEntityData.defineId(HabitantEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Boolean> CHEERING = SynchedEntityData.defineId(HabitantEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> SECRET_ENEMY = SynchedEntityData.defineId(HabitantEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> BETRAYED = SynchedEntityData.defineId(HabitantEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> JOJO_POSING = SynchedEntityData.defineId(HabitantEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> DIEGO_RACER = SynchedEntityData.defineId(HabitantEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<String> LORE_ID = SynchedEntityData.defineId(HabitantEntity.class, EntityDataSerializers.STRING);
   private static final EntityDataAccessor<Boolean> DANCING = SynchedEntityData.defineId(HabitantEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> DRINKING = SynchedEntityData.defineId(HabitantEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<String> BUILDING_STATION = SynchedEntityData.defineId(HabitantEntity.class, EntityDataSerializers.STRING);

   @Nullable
   private BlockPos workPos;
   @Nullable
   private BlockPos gatherPos;
   @Nullable
   private BlockPos saloonPos;
   @Nullable
   private BlockPos workstationPos;
   @Nullable
   private BuildingType buildingType;
   private Direction counterFacing = Direction.SOUTH;
   private long lastAttendantGreetTick = -1000L;
   private String personalName = "";
   private HabitantSbrPersona sbrPersona = HabitantSbrPersona.ESPECTADOR;
   private String loreId = "";
   private HabitantPersonality personality = HabitantPersonality.NEUTRAL;
   private String profession = "";
   private boolean loreAssigned;
   private String villageId = "";
   @Nullable
   private NarrativeArchetype narrativeArchetype;
   private int danceTicks;
   private int drinkTicks;
   private final Map<UUID, Long> helpCooldowns = new HashMap<>();
   private final Map<UUID, Integer> insultStrikes = new HashMap<>();
   @Nullable
   private UUID provokedTargetUuid;
   private int provokedTicks;
   private int calmAttemptCooldownTicks;
   private boolean standAssigned;
   @Nullable
   private UUID standUuid;
   private int cheerTicks;
   private boolean lastTimeStopActive;
   @Nullable
   private UUID trustTargetPlayerUuid;
   @Nullable
   public UUID companionOwnerUuid;
   public boolean companionFollowing;
   private int barrageTicksRemaining;
   private int barrageCooldown;
   private int rangedCooldown;
   private int comboCooldown;
   private int dismissDelayTicks;

   @Nullable
   private HabitantEntity pendingPartner;
   private String[] pendingConversation;
   private int conversationStep;
   private int conversationTimer;

   private final ServerBossEvent bossEvent = new ServerBossEvent(
      Component.literal("Silas — Asesino de la SBR"), BossBarColor.RED, BossBarOverlay.NOTCHED_10
   );

   public HabitantEntity(EntityType<? extends PathfinderMob> type, Level level) {
      super(type, level);
      this.bossEvent.setVisible(false);
      if (!level.isClientSide()) {
         boolean slim = this.random.nextBoolean();
         this.setSlimModel(slim);
         this.setSkinIndex(this.random.nextInt(SKIN_COUNT));
         this.setRole(HabitantRole.randomVillageRole(this.random));
         this.sbrPersona = HabitantSbrPersona.random(this.random);
         this.personalName = HabitantDialogueBank.randomFirstName(this.random, slim);
         this.setTuskAct(1 + this.random.nextInt(4));
         this.setCustomName(Component.literal("Habitante"));
         this.setCustomNameVisible(false);
      }
   }

   @Override
   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(SKIN_INDEX, 0);
      this.entityData.define(SLIM_MODEL, false);
      this.entityData.define(ROLE_ID, HabitantRole.RANCHER.ordinal());
      this.entityData.define(HAS_STAND, false);
      this.entityData.define(STAND_CATEGORY, STAND_NONE);
      this.entityData.define(TUSK_ACT, 1);
      this.entityData.define(CHEERING, false);
      this.entityData.define(SECRET_ENEMY, false);
      this.entityData.define(BETRAYED, false);
      this.entityData.define(JOJO_POSING, false);
      this.entityData.define(DIEGO_RACER, false);
      this.entityData.define(LORE_ID, "");
      this.entityData.define(DANCING, false);
      this.entityData.define(DRINKING, false);
      this.entityData.define(BUILDING_STATION, "");
   }

   @Override
   protected void registerGoals() {
      // AI is managed by SmartBrainLib (BrainActivityGroup + ExtendedSensor + ExtendedBehaviour).
   }

   @Override
   protected Brain.Provider<?> brainProvider() {
      return new SmartBrainProvider<>(this);
   }

   @Override
   public List<? extends ExtendedSensor<? extends HabitantEntity>> getSensors() {
      return SmartNpcBrainFactory.createDefaultSensors();
   }

   @Override
   public BrainActivityGroup<? extends HabitantEntity> getCoreTasks() {
      return SmartNpcBrainFactory.createCoreTasks();
   }

   @Override
   public BrainActivityGroup<? extends HabitantEntity> getIdleTasks() {
      return SmartNpcBrainFactory.createIdleTasks(this::isValidSmartTarget, HabitantEntity::isSmartAlly, 0.78F);
   }

   @Override
   public BrainActivityGroup<? extends HabitantEntity> getFightTasks() {
      return SmartNpcBrainFactory.createFightTasks(HabitantEntity::shouldInvalidateSmartTarget, 1.18F);
   }

   @Override
   public NpcIdentity getNpcIdentity() {
      return this.isSecretEnemy() ? NpcIdentity.SILAS : NpcIdentity.HABITANT;
   }

   @Override
   public String getNpcSpeakerName() {
      return this.getDialogueHeaderName();
   }

   @Override
   public boolean canFightThreats() {
      return this.canDefendInCombat() || this.isProvokedBrawlActive();
   }

   @Override
   public boolean shouldFleeDangers() {
      return !this.canDefendInCombat() && !this.isProvokedBrawlActive() && !(this.isSecretEnemy() && this.isBetrayed());
   }

   @Override
   public boolean isHostileToPlayers() {
      return this.isSecretEnemy() && this.isBetrayed();
   }

   @Override
   public boolean isBusyWithCompanion() {
      return this.isSecretEnemy() && !this.isBetrayed() && this.companionOwnerUuid != null && this.companionFollowing;
   }

   @Override
   public boolean isRaceCheerForced() {
      return this.isCheering() && !this.isSecretEnemy();
   }

   public HabitantSbrPersona getSbrPersona() {
      return this.sbrPersona == null ? HabitantSbrPersona.ESPECTADOR : this.sbrPersona;
   }

   public void setSbrPersona(@Nullable HabitantSbrPersona persona) {
      this.sbrPersona = persona == null ? HabitantSbrPersona.ESPECTADOR : persona;
   }

   private boolean isValidSmartTarget(LivingEntity target) {
      if (target == null || target == this || !target.isAlive() || target.isRemoved()) {
         return false;
      }
      if (target instanceof AbstractStandEntity || target instanceof StandEntity) {
         return false;
      }
      if (this.isSecretEnemy() && this.isBetrayed()) {
         if (target instanceof Player p) {
            return !p.isCreative() && !p.isSpectator();
         }
         return target instanceof HabitantEntity || target instanceof FukoEntity || target instanceof YefriEntity;
      }
      if (this.isProvokedAgainst(target)) {
         return !(target instanceof Player p && (p.isCreative() || p.isSpectator()));
      }
      if (!this.canDefendVillagers()) {
         return false;
      }
      if (target instanceof DioBossEntity) {
         return true;
      }
      if (target instanceof HumanStandUserEntity standUser) {
         return standUser.isSbrHunter() || standUser.getTarget() instanceof Player || standUser.getTarget() instanceof HabitantEntity;
      }
      if (target instanceof HabitantEntity other && other.isSecretEnemy() && other.isBetrayed()) {
         return true;
      }
      if (target instanceof YefriEntity yefri && yefri.isViolent()) {
         return true;
      }
      if (target instanceof Monster && !(target instanceof Creeper)) {
         return true;
      }
      LivingEntity lastHurt = BrainUtils.getLastAttacker(this);
      if (lastHurt == target && !(target instanceof HabitantEntity h && !h.isBetrayed())) {
         return !(target instanceof Player p && (p.isCreative() || p.isSpectator()));
      }
      return false;
   }

   private static boolean isSmartAlly(HabitantEntity self, LivingEntity other) {
      if (other == null) {
         return false;
      }
      if (self.isSecretEnemy() && self.isBetrayed()) {
         return false;
      }
      if (other instanceof HabitantEntity h && (!h.isSecretEnemy() || !h.isBetrayed())) {
         return true;
      }
      if (other instanceof FukoEntity || (other instanceof YefriEntity y && !y.isViolent())) {
         return true;
      }
      return other instanceof StevenSteelEntity
         || other instanceof GyroZeppeliEntity
         || other instanceof SbrRegistrarEntity
         || other instanceof SbrStableMasterEntity;
   }

   private static boolean shouldInvalidateSmartTarget(HabitantEntity self, LivingEntity target) {
      if (target == null || !target.isAlive() || target.isRemoved() || self.isCinematicFrozen() || !self.canFightThreats()) {
         return true;
      }
      if (self.isProvokedAgainst(target)) {
         if (target instanceof Player p && (p.isCreative() || p.isSpectator())) {
            return true;
         }
         return self.distanceToSqr(target) > 625.0;
      }
      if (self.distanceToSqr(target) > 1024.0) {
         return true;
      }
      return !self.isValidSmartTarget(target);
   }

   public boolean canDefendInCombat() {
      if (this.isSecretEnemy() && !this.isBetrayed()) {
         return false;
      }
      return this.hasStand() || this.getRole().isLawEnforcement() || (this.isSecretEnemy() && this.isBetrayed());
   }

   private boolean canDefendVillagers() {
      return (!this.isSecretEnemy() || !this.isBetrayed()) && (this.hasStand() || this.getRole().isLawEnforcement());
   }

   public int getSkinIndex() {
      return this.entityData.get(SKIN_INDEX);
   }

   public void setSkinIndex(int idx) {
      this.entityData.set(SKIN_INDEX, Math.floorMod(idx, SKIN_COUNT));
   }

   public boolean isSlimModel() {
      return this.entityData.get(SLIM_MODEL);
   }

   public void setSlimModel(boolean slim) {
      this.entityData.set(SLIM_MODEL, slim);
   }

   public boolean isDiegoRacer() {
      return this.entityData.get(DIEGO_RACER);
   }

   public void setDiegoRacer(boolean diego) {
      this.entityData.set(DIEGO_RACER, diego);
      if (diego) {
         this.loreAssigned = true;
      }
   }

   public boolean hasLoreProfile() {
      return !this.isSecretEnemy() && !this.isDiegoRacer() && !this.getLoreId().isEmpty();
   }

   public String getLoreId() {
      String synced = this.entityData.get(LORE_ID);
      return (synced != null && !synced.isEmpty()) ? synced : (this.loreId == null ? "" : this.loreId);
   }

   public HabitantLoreProfile getLoreProfile() {
      HabitantLoreProfile profile = HabitantLoreManager.getById(this.getLoreId());
      return profile != null ? profile : HabitantLoreManager.fallbackDefault();
   }

   public HabitantPersonality getPersonality() {
      return this.personality == null ? HabitantPersonality.NEUTRAL : this.personality;
   }

   public String getProfession() {
      return this.profession == null ? "" : this.profession;
   }

   public void applyLoreProfile(HabitantLoreProfile profile) {
      if (profile == null) {
         return;
      }
      this.loreId = profile.id();
      this.personality = profile.personality();
      this.profession = profile.professionId();
      this.loreAssigned = true;
      this.entityData.set(LORE_ID, profile.id());
      this.setRole(profile.habitantRole());
      this.setSbrPersona(profile.sbrPersona());
      this.applyLoreEquipment(profile);
   }

   private void applyLoreEquipment(HabitantLoreProfile profile) {
      if (this.level().isClientSide() || this.isSecretEnemy() || this.isDiegoRacer()) {
         return;
      }
      this.setItemSlot(EquipmentSlot.MAINHAND, profile.createMainHandStack());
      this.setItemSlot(EquipmentSlot.OFFHAND, profile.createOffHandStack());
      this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
      this.setDropChance(EquipmentSlot.OFFHAND, 0.0F);
   }

   public long getHelpCooldownRemaining(UUID playerUuid, long gameTime) {
      if (playerUuid == null) {
         return 0L;
      }
      Long until = this.helpCooldowns.get(playerUuid);
      return until == null ? 0L : Math.max(0L, until - gameTime);
   }

   public void setHelpCooldown(UUID playerUuid, long untilGameTime) {
      if (playerUuid != null) {
         this.helpCooldowns.put(playerUuid, untilGameTime);
      }
   }

   public int recordInsultStrike(UUID playerUuid) {
      if (playerUuid == null) {
         return 1;
      }
      int next = this.insultStrikes.getOrDefault(playerUuid, 0) + 1;
      this.insultStrikes.put(playerUuid, next);
      return next;
   }

   public void clearInsultStrikes(UUID playerUuid) {
      if (playerUuid != null) {
         this.insultStrikes.remove(playerUuid);
      }
   }

   public boolean isProvokedBrawlActive() {
      return !this.isSecretEnemy() && this.provokedTargetUuid != null && this.provokedTicks > 0;
   }

   public boolean isProvokedAgainst(@Nullable Entity target) {
      return this.isProvokedBrawlActive() && target != null && this.provokedTargetUuid.equals(target.getUUID());
   }

   public void startProvokedBrawl(ServerPlayer player, int durationTicks) {
      if (player == null || this.level().isClientSide() || this.isSecretEnemy()) {
         return;
      }
      NpcEventCoordinator.cancelFor(this);
      if (this.isSleeping()) {
         this.stopSleeping();
      }
      this.provokedTargetUuid = player.getUUID();
      this.provokedTicks = Math.max(160, durationTicks);
      this.calmAttemptCooldownTicks = 20;
      this.setTarget(player);
      if (this.getBrain() != null) {
         BrainUtils.setMemory(this, MemoryModuleType.ATTACK_TARGET, player);
      }
      if (this.level() instanceof ServerLevel sl) {
         sl.sendParticles(ParticleTypes.ANGRY_VILLAGER, this.getX(), this.getY() + 1.9, this.getZ(), 6, 0.35, 0.3, 0.35, 0.02);
         sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.95F, 0.9F);
      }
   }

   public void stopProvokedBrawl() {
      this.provokedTargetUuid = null;
      this.provokedTicks = 0;
      this.setTarget(null);
      this.setLastHurtByMob(null);
      if (!this.level().isClientSide() && this.getBrain() != null) {
         BrainUtils.clearMemory(this, MemoryModuleType.ATTACK_TARGET);
         BrainUtils.clearMemory(this, MemoryModuleType.WALK_TARGET);
      }
      this.getNavigation().stop();
   }

   private void handleCalmAttempt(ServerPlayer player) {
      ItemStack held = player.getMainHandItem();
      boolean isGift = !held.isEmpty()
         && (held.isEdible() || held.is(Items.EMERALD) || held.is(ModItems.HERBAL_TEA.get()) || held.is(Items.POPPY) || held.is(Items.GOLD_INGOT));

      if (!held.isEmpty() && !isGift) {
         player.displayClientMessage(
            Component.literal("Para tranquilizarlo: agáchate + clic derecho con la mano vacía o con comida/regalo.").withStyle(ChatFormatting.YELLOW),
            true
         );
         return;
      }

      if (this.calmAttemptCooldownTicks > 0) {
         int secs = Math.max(1, (this.calmAttemptCooldownTicks + 19) / 20);
         player.displayClientMessage(
            Component.literal("Aún está demasiado furioso para escucharte (" + secs + "s).").withStyle(ChatFormatting.RED),
            true
         );
         return;
      }

      HabitantLoreProfile profile = this.getLoreProfile();
      int rep = this.getReputation(player.getUUID());
      float baseChance = Mth.clamp(0.60F - profile.calmDifficulty() * 0.25F, 0.35F, 0.60F);
      float repBonus = Mth.clamp(rep / 200.0F, -0.10F, 0.15F);
      float giftBonus = isGift ? 0.22F : 0.0F;
      float successChance = Mth.clamp(baseChance + repBonus + giftBonus, 0.25F, 0.88F);

      if (isGift) {
         if (!player.getAbilities().instabuild) {
            held.shrink(1);
         }
         this.modifyReputation(player.getUUID(), 8);
      }

      if (this.random.nextFloat() < successChance) {
         this.stopProvokedBrawl();
         this.modifyReputation(player.getUUID(), 6);
         this.clearInsultStrikes(player.getUUID());
         this.speakLine(profile.calmSuccessLine().replace("{player}", player.getName().getString()), 90, true);
         if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.getX(), this.getY() + 1.9, this.getZ(), 7, 0.35, 0.3, 0.35, 0.02);
            sl.sendParticles(ParticleTypes.NOTE, this.getX(), this.getY() + 2.1, this.getZ(), 4, 0.3, 0.2, 0.3, 0.02);
            sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.9F, 1.05F);
         }
         player.displayClientMessage(
            Component.literal(this.getPersonalName() + " se ha tranquilizado.").withStyle(ChatFormatting.GREEN),
            true
         );
      } else {
         this.provokedTicks = Math.max(this.provokedTicks, 180);
         this.calmAttemptCooldownTicks = 55;
         this.speakLine(profile.calmFailLine().replace("{player}", player.getName().getString()), 80, true);
         if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.ANGRY_VILLAGER, this.getX(), this.getY() + 1.9, this.getZ(), 6, 0.35, 0.3, 0.35, 0.02);
            sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.95F, 0.85F);
         }
         player.displayClientMessage(
            Component.literal("No lograste calmar a " + this.getPersonalName() + " (" + Math.round(successChance * 100.0F) + "% prob.).")
               .withStyle(ChatFormatting.RED),
            true
         );
      }
   }

   public HabitantRole getRole() {
      return HabitantRole.byId(this.entityData.get(ROLE_ID));
   }

   public void setRole(HabitantRole role) {
      HabitantRole safe = role == null ? HabitantRole.RANCHER : role;
      this.entityData.set(ROLE_ID, safe.ordinal());
   }

   public boolean hasStand() {
      return this.entityData.get(HAS_STAND);
   }

   public void setHasStand(boolean hasStand) {
      this.entityData.set(HAS_STAND, hasStand);
   }

   public int getStandCategory() {
      return this.entityData.get(STAND_CATEGORY);
   }

   public void setStandCategory(int category) {
      this.entityData.set(STAND_CATEGORY, category);
   }

   public int getTuskAct() {
      return this.entityData.get(TUSK_ACT);
   }

   public void setTuskAct(int act) {
      this.entityData.set(TUSK_ACT, Mth.clamp(act, 1, 4));
   }

   public boolean isCheering() {
      return this.entityData.get(CHEERING);
   }

   public void setCheering(boolean cheering, int durationTicks) {
      this.entityData.set(CHEERING, cheering);
      this.cheerTicks = cheering ? Math.max(20, durationTicks) : 0;
      if (cheering && this.isSleeping()) {
         this.stopSleeping();
      }
   }

   public boolean isSecretEnemy() {
      return this.entityData.get(SECRET_ENEMY);
   }

   public boolean isBetrayed() {
      return this.entityData.get(BETRAYED);
   }

   public boolean isJojoPosing() {
      return this.entityData.get(JOJO_POSING);
   }

   public void setJojoPosing(boolean posing) {
      this.entityData.set(JOJO_POSING, posing);
   }

   public String getPersonalName() {
      if (this.isSecretEnemy()) {
         return "Silas Vance";
      }
      return this.personalName == null || this.personalName.isEmpty() ? "Habitante" : this.personalName;
   }

   public void setPersonalName(String name) {
      this.personalName = name == null ? "" : name;
   }

   public String getDialogueHeaderName() {
      if (this.isSecretEnemy()) {
         return this.isBetrayed() ? "Silas — Asesino de la SBR" : "Silas (Habitante)";
      }
      if (this.hasBuildingStation()) {
         return switch (this.getBuildingStation()) {
            case "hotel" -> "Recepcionista del Hotel (" + this.getPersonalName() + ")";
            case "store" -> "Tendero del General Store (" + this.getPersonalName() + ")";
            case "saloon" -> "Barista del Saloon (" + this.getPersonalName() + ")";
            case "sheriff" -> "Sheriff (" + this.getPersonalName() + ")";
            case "deputy" -> "Ayudante del Sheriff (" + this.getPersonalName() + ")";
            case "smithy" -> "Herrero de la Forja (" + this.getPersonalName() + ")";
            default -> "Habitante (" + this.getPersonalName() + ")";
         };
      }
      return "Habitante (" + this.getPersonalName() + ")";
   }

   public boolean isDancing() {
      return this.entityData.get(DANCING);
   }

   public void setDancing(boolean dancing, int durationTicks) {
      this.entityData.set(DANCING, dancing);
      this.danceTicks = dancing ? Math.max(40, durationTicks) : 0;
      if (dancing) {
         if (this.isSleeping()) {
            this.stopSleeping();
         }
         this.entityData.set(DRINKING, false);
         this.drinkTicks = 0;
      }
   }

   public boolean isDrinking() {
      return this.entityData.get(DRINKING);
   }

   public void setDrinking(boolean drinking, int durationTicks) {
      this.entityData.set(DRINKING, drinking);
      this.drinkTicks = drinking ? Math.max(30, durationTicks) : 0;
      if (drinking) {
         if (this.isSleeping()) {
            this.stopSleeping();
         }
         this.entityData.set(DANCING, false);
         this.danceTicks = 0;
         if (!this.level().isClientSide()) {
            this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.BEER.get()));
            this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
         }
      }
   }

   public String getBuildingStation() {
      String station = this.entityData.get(BUILDING_STATION);
      return station == null ? "" : station;
   }

   public boolean hasBuildingStation() {
      return !this.getBuildingStation().isEmpty();
   }

   public boolean isSaloonHappyHour() {
      long dayTime = this.level().getDayTime() % 24000L;
      boolean wetWeather = this.level() instanceof ServerLevel serverLevel
         ? serverLevel.isRaining() && serverLevel.getBiome(this.blockPosition()).value().getPrecipitationAt(this.blockPosition()) == Biome.Precipitation.RAIN
         : (this.level().isRaining() || this.level().isThundering());
      return dayTime >= 9000L && dayTime < 15500L && !wetWeather;
   }

   public boolean isStationLockedNow() {
      if (this.isBuildingAttendant() && this.getTarget() == null && !this.isProvokedBrawlActive()) {
         return true;
      }
      if (!this.hasBuildingStation() || this.getTarget() != null || this.isProvokedBrawlActive()) {
         return false;
      }
      if ("saloon".equals(this.getBuildingStation())) {
         return true;
      }
      return !(this.isSaloonHappyHour() && this.saloonPos != null);
   }

   public boolean isBuildingAttendant() {
      return this.buildingType != null && this.workstationPos != null;
   }

   @Nullable
   public BlockPos getWorkstationPos() {
      return this.workstationPos;
   }

   @Nullable
   public BuildingType getBuildingType() {
      return this.buildingType;
   }

   public Direction getCounterFacing() {
      return this.counterFacing != null ? this.counterFacing : Direction.SOUTH;
   }

   public boolean canAttendantGreet(long gameTime) {
      return gameTime - this.lastAttendantGreetTick >= 400L;
   }

   public void markAttendantGreeted(long gameTime) {
      this.lastAttendantGreetTick = gameTime;
   }

   public void configureBuildingAttendant(
      BuildingType type,
      BlockPos workstationPos,
      Direction counterFacing,
      HabitantRole role,
      @Nullable String customFirstName
   ) {
      this.buildingType = type;
      this.workstationPos = workstationPos != null ? workstationPos.immutable() : null;
      this.workPos = this.workstationPos;
      this.counterFacing = (counterFacing != null && counterFacing.getAxis().isHorizontal()) ? counterFacing : Direction.SOUTH;
      this.configureBuildingStation(type.toStationKey(), role, customFirstName);
   }

   public void configureBuildingStation(String station, HabitantRole role, @Nullable String customFirstName) {
      this.entityData.set(BUILDING_STATION, station == null ? "" : station);
      this.setRole(role);
      this.loreAssigned = true;
      this.loreId = "";
      this.entityData.set(LORE_ID, "");
      if (customFirstName != null && !customFirstName.isEmpty()) {
         this.personalName = customFirstName;
      }
      if (!this.level().isClientSide()) {
         this.setItemSlot(EquipmentSlot.MAINHAND, this.getRole().createWorkTool());
         this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
      }
   }

   public void setSaloonPos(@Nullable BlockPos pos) {
      this.saloonPos = pos != null ? pos.immutable() : null;
   }

   @Nullable
   public BlockPos getSaloonPos() {
      return this.saloonPos;
   }

   public void setVillageAnchors(BlockPos home, BlockPos work, BlockPos gather) {
      this.setHomePos(home);
      this.workPos = work != null ? work.immutable() : null;
      this.gatherPos = gather != null ? gather.immutable() : null;
      BlockPos anchor = this.gatherPos != null ? this.gatherPos : (home != null ? home : this.blockPosition());
      if (anchor != null && (this.villageId == null || this.villageId.isEmpty())) {
         this.villageId = computeVillageId(anchor);
      }
   }

   public static String computeVillageId(BlockPos pos) {
      return "village_" + (pos.getX() >> 6) + "_" + (pos.getZ() >> 6);
   }

   public String getVillageId() {
      if (this.villageId == null || this.villageId.isEmpty()) {
         BlockPos anchor = this.gatherPos != null
            ? this.gatherPos
            : (this.getHomePos() != null ? this.getHomePos() : this.blockPosition());
         this.villageId = computeVillageId(anchor);
      }
      return this.villageId;
   }

   public void setVillageId(@Nullable String villageId) {
      this.villageId = villageId == null ? "" : villageId.trim();
   }

   public NarrativeArchetype getNarrativeArchetype() {
      if (this.narrativeArchetype == null) {
         this.narrativeArchetype = NarrativeArchetype.bySeed(this.getUUID().getLeastSignificantBits());
      }
      return this.narrativeArchetype;
   }

   public void setNarrativeArchetype(@Nullable NarrativeArchetype narrativeArchetype) {
      this.narrativeArchetype = narrativeArchetype;
   }

   @Nullable
   public BlockPos getWorkPos() {
      return this.workPos;
   }

   @Nullable
   public BlockPos getGatherPos() {
      return this.gatherPos;
   }

   @Nullable
   public UUID getTrustTargetPlayerUuid() {
      return this.trustTargetPlayerUuid;
   }

   public void setTrustTargetPlayerUuid(@Nullable UUID uuid) {
      this.trustTargetPlayerUuid = uuid;
   }

   public void configureAsSilas(BlockPos anchor) {
      this.entityData.set(SECRET_ENEMY, true);
      this.entityData.set(BETRAYED, false);
      this.loreAssigned = true;
      this.loreId = "";
      this.entityData.set(LORE_ID, "");
      this.setSlimModel(false);
      this.setSkinIndex(0);
      this.setRole(HabitantRole.SECRET_ENEMY);
      this.personalName = "Silas Vance";
      this.setPersistenceRequired();
      this.setVillageAnchors(anchor, anchor, anchor);
      this.setCustomName(Component.literal("Silas (Habitante)").withStyle(ChatFormatting.GOLD));
      this.setCustomNameVisible(true);
      this.assignSilasStand();
   }

   private void assignSilasStand() {
      this.standAssigned = true;
      this.setHasStand(true);
      StandType preferred = JStandTypeRegistry.D4C.get();
      if (preferred == null || StandTypeUtil.isNone(preferred)) {
         preferred = JStandTypeRegistry.KING_CRIMSON.get();
      }
      if (preferred == null || StandTypeUtil.isNone(preferred)) {
         preferred = JStandTypeRegistry.KILLER_QUEEN.get();
      }
      if (preferred != null && !StandTypeUtil.isNone(preferred)) {
         this.assignJCraftStand(preferred);
      } else {
         this.setStandCategory(STAND_THE_WORLD);
         this.clearJCraftStand();
      }
   }

   public void prepareBetrayalVisuals() {
      if (this.level().isClientSide() || !this.isSecretEnemy()) {
         return;
      }
      NpcEventCoordinator.cancelFor(this);
      if (this.isSleeping()) {
         this.stopSleeping();
      }
      this.entityData.set(BETRAYED, true);
      this.setCheering(false, 0);
      this.setPersistenceRequired();
      this.assignSilasStand();

      Component bossTitle = Component.literal("Silas — Asesino de la SBR").withStyle(ChatFormatting.RED);
      this.setCustomName(bossTitle);
      this.setCustomNameVisible(true);
   }

   public void summonBetrayalStandNow() {
      if (this.level() instanceof ServerLevel serverLevel) {
         if (this.getStandCategory() == STAND_JCRAFT && JUtils.getStand(this) == null) {
            JCraft.summon(serverLevel, this);
         } else if (this.getStandCategory() != STAND_JCRAFT) {
            this.ensureCustomStandSummoned();
         }
      }
   }

   public void activateBetrayalCombat(@Nullable ServerPlayer player) {
      if (this.level().isClientSide() || !this.isSecretEnemy()) {
         return;
      }
      this.prepareBetrayalVisuals();
      this.setJojoPosing(false);
      this.companionFollowing = false;
      this.xpReward = 140;

      AttributeInstance maxHp = this.getAttribute(Attributes.MAX_HEALTH);
      if (maxHp != null) {
         maxHp.setBaseValue(180.0);
      }
      AttributeInstance dmg = this.getAttribute(Attributes.ATTACK_DAMAGE);
      if (dmg != null) {
         dmg.setBaseValue(8.5);
      }
      AttributeInstance armor = this.getAttribute(Attributes.ARMOR);
      if (armor != null) {
         armor.setBaseValue(8.0);
      }
      AttributeInstance kb = this.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
      if (kb != null) {
         kb.setBaseValue(0.55);
      }
      AttributeInstance speed = this.getAttribute(Attributes.MOVEMENT_SPEED);
      if (speed != null) {
         speed.setBaseValue(0.34);
      }
      AttributeInstance range = this.getAttribute(Attributes.FOLLOW_RANGE);
      if (range != null) {
         range.setBaseValue(40.0);
      }
      this.setHealth(this.getMaxHealth());

      Component bossTitle = Component.literal("Silas — Asesino de la SBR").withStyle(ChatFormatting.RED);
      this.bossEvent.setName(bossTitle);
      this.bossEvent.setVisible(true);

      if (player != null && player.isAlive() && !player.isCreative() && !player.isSpectator()) {
         this.setTarget(player);
         this.trustTargetPlayerUuid = player.getUUID();
         player.sendSystemMessage(
            Component.literal("Silas: «Qué ingenuo fuiste al confiar en mí... ¡Mi Stand acabará contigo ahora mismo!»")
               .withStyle(ChatFormatting.RED)
         );
      }

      if (this.level() instanceof ServerLevel serverLevel) {
         serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.15F, 0.9F);
         serverLevel.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1.1, this.getZ(), 18, 0.5, 0.6, 0.5, 0.04);
         this.summonBetrayalStandNow();

         List<HabitantEntity> neighbors = serverLevel.getEntitiesOfClass(HabitantEntity.class, this.getBoundingBox().inflate(32.0));
         for (HabitantEntity neighbor : neighbors) {
            if (neighbor != this && !neighbor.isSecretEnemy() && neighbor.isAlive()) {
               neighbor.sayReaction(HabitantDialogueBank.ReactionCategory.SILAS_BETRAYAL_SHOCK, false);
               if (neighbor.canDefendVillagers() && neighbor.getTarget() == null) {
                  neighbor.setTarget(this);
               }
            }
         }
      }
   }

   public void triggerBetrayal(@Nullable ServerPlayer player) {
      if (this.level().isClientSide() || !this.isSecretEnemy()) {
         return;
      }
      this.prepareBetrayalVisuals();
      this.activateBetrayalCombat(player);
   }

   private void rollStandOrPeaceful() {
      this.standAssigned = true;
      if (this.isSecretEnemy()) {
         this.assignSilasStand();
         return;
      }

      boolean awakened = this.random.nextFloat() < STAND_AWAKEN_CHANCE;
      this.setHasStand(awakened);
      if (!awakened) {
         this.setStandCategory(STAND_NONE);
         this.clearJCraftStand();
         this.dismissCustomStandOnly();
         return;
      }

      List<StandType> jcraftStands = getAvailableJCraftStands();
      int totalChoices = 2 + jcraftStands.size();
      int pick = this.random.nextInt(totalChoices);
      if (pick == 0) {
         this.setStandCategory(STAND_THE_WORLD);
         this.clearJCraftStand();
      } else if (pick == 1) {
         this.setStandCategory(STAND_TUSK);
         this.setTuskAct(1 + this.random.nextInt(4));
         this.clearJCraftStand();
      } else {
         this.assignJCraftStand(jcraftStands.get(pick - 2));
      }
   }

   private static List<StandType> getAvailableJCraftStands() {
      return StandTypeUtil.streamAllObtainable()
         .filter(type -> type != null && !StandTypeUtil.isNone(type) && type.getEntityType() != null)
         .toList();
   }

   private void assignJCraftStand(StandType standType) {
      this.setStandCategory(STAND_JCRAFT);
      int skinCount = 1;
      try {
         StandData data = standType.getData();
         if (data != null && data.getInfo() != null) {
            skinCount = Math.max(1, data.getInfo().getSkinCount());
         }
      } catch (Throwable ignored) {
      }
      int skin = this.random.nextInt(skinCount);
      CommonStandComponent component = JComponentPlatformUtils.getStandComponent(this);
      component.setTypeAndSkin(standType, skin, true);
      if (!this.level().isClientSide() && !JEnemies.contains(this)) {
         JEnemies.add(this);
      }
   }

   private void clearJCraftStand() {
      try {
         CommonStandComponent component = JComponentPlatformUtils.getStandComponent(this);
         if (!StandTypeUtil.isNone(component.getType())) {
            component.setTypeAndSkin(JStandTypeRegistry.NONE.get(), 0, false);
         }
         StandEntity stand = JUtils.getStand(this);
         if (stand != null) {
            stand.desummon();
         }
      } catch (Throwable ignored) {
      }
   }

   @Nullable
   @Override
   public SpawnGroupData finalizeSpawn(
      ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData spawnData, @Nullable CompoundTag tag
   ) {
      SpawnGroupData result = super.finalizeSpawn(level, difficulty, reason, spawnData, tag);
      if (!this.isSecretEnemy()) {
         boolean slim = this.random.nextBoolean();
         this.setSlimModel(slim);
         this.setSkinIndex(this.random.nextInt(SKIN_COUNT));
         this.setRole(HabitantRole.randomVillageRole(this.random));
         this.sbrPersona = HabitantSbrPersona.random(this.random);
         this.personalName = HabitantDialogueBank.randomFirstName(this.random, slim);
         this.setCustomName(Component.literal("Habitante"));
         this.setCustomNameVisible(false);
         if (!this.isDiegoRacer() && !this.loreAssigned) {
            this.applyLoreProfile(HabitantLoreManager.pickRandom(this.random));
         }
         if (this.getHomePos() == null) {
            this.setHomePos(this.blockPosition());
         }
         if (this.workPos == null) {
            this.workPos = this.blockPosition();
         }
         if (this.gatherPos == null) {
            this.gatherPos = this.blockPosition();
         }
      }

      if (tag != null && tag.contains("StandAssigned")) {
         this.standAssigned = tag.getBoolean("StandAssigned");
      }
      if (!this.standAssigned) {
         this.rollStandOrPeaceful();
      }
      return result;
   }

   @Override
   public void addAdditionalSaveData(CompoundTag tag) {
      super.addAdditionalSaveData(tag);
      tag.putInt("SkinIndex", this.getSkinIndex());
      tag.putBoolean("SlimModel", this.isSlimModel());
      tag.putInt("RoleId", this.getRole().ordinal());
      tag.putBoolean("HasStand", this.hasStand());
      tag.putInt("StandCategory", this.getStandCategory());
      tag.putInt("TuskAct", this.getTuskAct());
      tag.putBoolean("StandAssigned", this.standAssigned);
      tag.putBoolean("SecretEnemy", this.isSecretEnemy());
      tag.putBoolean("Betrayed", this.isBetrayed());
      tag.putString("PersonalName", this.personalName == null ? "" : this.personalName);
      tag.putString("SbrPersona", this.getSbrPersona().name());
      tag.putString("lore_id", this.getLoreId());
      tag.putString("personality", this.getPersonality().name());
      tag.putString("profession", this.getProfession());
      tag.putBoolean("LoreAssigned", this.loreAssigned);
      tag.putString("VillageId", this.getVillageId());
      tag.putString("NarrativeArchetype", this.getNarrativeArchetype().name());

      CompoundTag repMapTag = new CompoundTag();
      for (Map.Entry<UUID, Integer> entry : this.playerReputation.entrySet()) {
         if (entry.getValue() != 0) {
            repMapTag.putInt(entry.getKey().toString(), entry.getValue());
         }
      }
      tag.put("reputation", repMapTag);

      long now = this.level().getGameTime();
      CompoundTag helpCdTag = new CompoundTag();
      for (Map.Entry<UUID, Long> entry : this.helpCooldowns.entrySet()) {
         if (entry.getValue() > now) {
            helpCdTag.putLong(entry.getKey().toString(), entry.getValue());
         }
      }
      tag.put("help_cooldown", helpCdTag);
      if (this.workPos != null) {
         tag.putLong("WorkPos", this.workPos.asLong());
      }
      if (this.gatherPos != null) {
         tag.putLong("GatherPos", this.gatherPos.asLong());
      }
      if (this.saloonPos != null) {
         tag.putLong("SaloonPos", this.saloonPos.asLong());
      }
      tag.putString("BuildingStation", this.getBuildingStation());
      if (this.workstationPos != null) {
         tag.putLong("workstation_pos", this.workstationPos.asLong());
      }
      if (this.buildingType != null) {
         tag.putString("building_type", this.buildingType.name());
      }
      tag.putString("counter_facing", this.getCounterFacing().getName());
      if (this.trustTargetPlayerUuid != null) {
         tag.putUUID("TrustPlayer", this.trustTargetPlayerUuid);
      }
      if (this.companionOwnerUuid != null) {
         tag.putUUID("CompanionOwner", this.companionOwnerUuid);
      }
      tag.putBoolean("CompanionFollowing", this.companionFollowing);
   }

   @Override
   public void readAdditionalSaveData(CompoundTag tag) {
      super.readAdditionalSaveData(tag);
      if (tag.contains("SkinIndex")) {
         this.setSkinIndex(tag.getInt("SkinIndex"));
      }
      if (tag.contains("SlimModel")) {
         this.setSlimModel(tag.getBoolean("SlimModel"));
      }
      if (tag.contains("RoleId")) {
         this.setRole(HabitantRole.byId(tag.getInt("RoleId")));
      }
      if (tag.contains("HasStand")) {
         this.setHasStand(tag.getBoolean("HasStand"));
      }
      if (tag.contains("StandCategory")) {
         this.setStandCategory(tag.getInt("StandCategory"));
      }
      if (tag.contains("TuskAct")) {
         this.setTuskAct(tag.getInt("TuskAct"));
      }
      if (tag.contains("StandAssigned")) {
         this.standAssigned = tag.getBoolean("StandAssigned");
      }
      if (tag.contains("SecretEnemy")) {
         this.entityData.set(SECRET_ENEMY, tag.getBoolean("SecretEnemy"));
      }
      if (tag.contains("Betrayed")) {
         this.entityData.set(BETRAYED, tag.getBoolean("Betrayed"));
      }
      if (tag.contains("PersonalName")) {
         this.personalName = tag.getString("PersonalName");
      }
      if (tag.contains("SbrPersona")) {
         this.sbrPersona = HabitantSbrPersona.byName(tag.getString("SbrPersona"));
      }
      if (tag.contains("lore_id")) {
         this.loreId = tag.getString("lore_id");
         this.entityData.set(LORE_ID, this.loreId);
         this.loreAssigned = tag.getBoolean("LoreAssigned") || !this.loreId.isEmpty();
      } else if (tag.contains("LoreAssigned")) {
         this.loreAssigned = tag.getBoolean("LoreAssigned");
      }
      if (tag.contains("personality")) {
         this.personality = HabitantPersonality.byName(tag.getString("personality"));
      }
      if (tag.contains("profession")) {
         this.profession = tag.getString("profession");
      }
      if (tag.contains("VillageId")) {
         this.villageId = tag.getString("VillageId");
      }
      if (tag.contains("NarrativeArchetype")) {
         this.narrativeArchetype = NarrativeArchetype.byName(tag.getString("NarrativeArchetype"));
      }
      if (tag.contains("reputation", Tag.TAG_COMPOUND) && this.playerReputation.isEmpty()) {
         CompoundTag repMapTag = tag.getCompound("reputation");
         for (String key : repMapTag.getAllKeys()) {
            try {
               this.setReputation(UUID.fromString(key), repMapTag.getInt(key));
            } catch (IllegalArgumentException ignored) {
            }
         }
      }
      this.helpCooldowns.clear();
      if (tag.contains("help_cooldown", Tag.TAG_COMPOUND)) {
         CompoundTag helpCdTag = tag.getCompound("help_cooldown");
         for (String key : helpCdTag.getAllKeys()) {
            try {
               this.helpCooldowns.put(UUID.fromString(key), helpCdTag.getLong(key));
            } catch (IllegalArgumentException ignored) {
            }
         }
      }
      if (this.loreAssigned && !this.loreId.isEmpty() && !this.level().isClientSide()) {
         HabitantLoreProfile loaded = HabitantLoreManager.getById(this.loreId);
         if (loaded != null) {
            this.applyLoreEquipment(loaded);
         }
      }
      if (tag.contains("WorkPos")) {
         this.workPos = BlockPos.of(tag.getLong("WorkPos"));
      }
      if (tag.contains("GatherPos")) {
         this.gatherPos = BlockPos.of(tag.getLong("GatherPos"));
      }
      if (tag.contains("SaloonPos")) {
         this.saloonPos = BlockPos.of(tag.getLong("SaloonPos"));
      }
      if (tag.contains("BuildingStation")) {
         String station = tag.getString("BuildingStation");
         this.entityData.set(BUILDING_STATION, station);
         if (!station.isEmpty()) {
            this.loreAssigned = true;
         }
      }
      if (tag.contains("workstation_pos")) {
         this.workstationPos = BlockPos.of(tag.getLong("workstation_pos"));
      }
      if (tag.contains("building_type")) {
         this.buildingType = BuildingType.fromName(tag.getString("building_type"));
      } else if (!this.getBuildingStation().isEmpty() && this.workstationPos != null) {
         this.buildingType = BuildingType.fromName(this.getBuildingStation());
      }
      if (tag.contains("counter_facing")) {
         Direction parsed = Direction.byName(tag.getString("counter_facing"));
         this.counterFacing = (parsed != null && parsed.getAxis().isHorizontal()) ? parsed : Direction.SOUTH;
      }
      if (tag.hasUUID("TrustPlayer")) {
         this.trustTargetPlayerUuid = tag.getUUID("TrustPlayer");
      }
      if (tag.hasUUID("CompanionOwner")) {
         this.companionOwnerUuid = tag.getUUID("CompanionOwner");
      }
      if (tag.contains("CompanionFollowing")) {
         this.companionFollowing = tag.getBoolean("CompanionFollowing");
      }
      if (this.isSecretEnemy()) {
         if (this.isBetrayed()) {
            Component title = Component.literal("Silas — Asesino de la SBR").withStyle(ChatFormatting.RED);
            this.setCustomName(title);
            this.setCustomNameVisible(true);
            this.bossEvent.setName(title);
            this.bossEvent.setVisible(true);
         } else {
            this.setCustomName(Component.literal("Silas (Habitante)").withStyle(ChatFormatting.GOLD));
            this.setCustomNameVisible(true);
         }
      }
   }

   @Override
   public void startSeenByPlayer(ServerPlayer player) {
      super.startSeenByPlayer(player);
      this.bossEvent.addPlayer(player);
   }

   @Override
   public void stopSeenByPlayer(ServerPlayer player) {
      super.stopSeenByPlayer(player);
      this.bossEvent.removePlayer(player);
   }

   @Override
   public boolean hurt(DamageSource source, float amount) {
      if (this.isSleeping()) {
         this.stopSleeping();
      }
      if (!this.level().isClientSide() && source.getEntity() instanceof ServerPlayer player && !player.isCreative()) {
         if (!(this.isSecretEnemy() && this.isBetrayed())) {
            this.modifyReputation(player.getUUID(), -25);
         }
      }
      if (this.isSecretEnemy() && !this.isBetrayed() && source.getEntity() instanceof ServerPlayer player && !player.isCreative()) {
         if (!RaceCinematicManager.isInCinematic(player)) {
            RaceCinematicManager.startSilasBetrayalCinematic(player, this);
            return false;
         }
         this.triggerBetrayal(player);
      }
      return super.hurt(source, amount);
   }

   @Override
   protected InteractionResult mobInteract(Player player, InteractionHand hand) {
      if (hand != InteractionHand.MAIN_HAND) {
         return InteractionResult.PASS;
      }
      if (this.isSleeping()) {
         this.stopSleeping();
      }
      if (this.isSecretEnemy() && this.isBetrayed()) {
         return InteractionResult.PASS;
      }
      if (!this.isSecretEnemy() && this.isProvokedAgainst(player)) {
         if (!this.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
            this.getLookControl().setLookAt(serverPlayer, 30.0F, 30.0F);
            if (serverPlayer.isShiftKeyDown()) {
               this.handleCalmAttempt(serverPlayer);
            } else {
               serverPlayer.displayClientMessage(
                  Component.literal("Está furioso: agáchate + clic derecho (mano vacía o regalo) para intentar tranquilizarlo.")
                     .withStyle(ChatFormatting.YELLOW),
                  true
               );
            }
         }
         return InteractionResult.sidedSuccess(this.level().isClientSide());
      }
      if (!this.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
         this.getLookControl().setLookAt(serverPlayer, 30.0F, 30.0F);
         NpcDialogueServerHandler.openHabitantDialogue(serverPlayer, this);
      }
      return InteractionResult.sidedSuccess(this.level().isClientSide());
   }

   @Override
   public boolean doHurtTarget(Entity target) {
      if (this.isProvokedAgainst(target)) {
         boolean hurt = target.hurt(this.damageSources().mobAttack(this), 3.5F);
         if (hurt) {
            this.doEnchantDamageEffects(this, target);
            if (target instanceof LivingEntity living) {
               double dx = this.getX() - living.getX();
               double dz = this.getZ() - living.getZ();
               living.knockback(0.35, dx, dz);
            }
            this.swing(InteractionHand.MAIN_HAND, true);
         }
         return hurt;
      }
      return super.doHurtTarget(target);
   }

   @Override
   protected void customServerAiStep() {
      super.customServerAiStep();
      this.tickSharedSmartTimers();
      if (!this.isSecretEnemy() && !this.isDiegoRacer() && !this.loreAssigned) {
         this.applyLoreProfile(HabitantLoreManager.pickRandom(this.random));
      }
      if (this.calmAttemptCooldownTicks > 0) {
         this.calmAttemptCooldownTicks--;
      }
      if (this.provokedTicks > 0) {
         this.provokedTicks--;
         if (this.provokedTicks <= 0) {
            this.stopProvokedBrawl();
         }
      }
      if (!this.standAssigned) {
         this.rollStandOrPeaceful();
      }

      if (this.isSecretEnemy() && this.isBetrayed()) {
         this.bossEvent.setVisible(this.isAlive());
         this.bossEvent.setProgress(Mth.clamp(this.getHealth() / Math.max(1.0F, this.getMaxHealth()), 0.0F, 1.0F));
      } else {
         this.bossEvent.setVisible(false);
      }

      if (this.cheerTicks > 0) {
         this.cheerTicks--;
         if (this.cheerTicks <= 0) {
            this.entityData.set(CHEERING, false);
         }
      }
      if (this.isConversingWithPlayer() || this.getTarget() != null || this.isSleeping()) {
         if (this.danceTicks > 0 || this.isDancing()) {
            this.danceTicks = 0;
            this.entityData.set(DANCING, false);
         }
         if (this.drinkTicks > 0 || this.isDrinking()) {
            this.drinkTicks = 0;
            this.entityData.set(DRINKING, false);
         }
      } else {
         if (this.danceTicks > 0) {
            this.danceTicks--;
            if (this.tickCount % 16 == 0 && this.level() instanceof ServerLevel sl) {
               sl.sendParticles(ParticleTypes.NOTE, this.getX(), this.getY() + 2.1, this.getZ(), 1, 0.35, 0.2, 0.35, 0.5);
            }
            if (this.tickCount % 22 == 0 && this.onGround()) {
               this.setDeltaMovement(this.getDeltaMovement().x, 0.24, this.getDeltaMovement().z);
               this.hasImpulse = true;
            }
            if (this.danceTicks <= 0) {
               this.entityData.set(DANCING, false);
            }
         }
         if (this.drinkTicks > 0) {
            this.drinkTicks--;
            if (this.tickCount % 24 == 0 && this.level() instanceof ServerLevel sl) {
               sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.GENERIC_DRINK, SoundSource.NEUTRAL, 0.45F, 1.0F);
               sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.getX(), this.getY() + 1.8, this.getZ(), 2, 0.25, 0.25, 0.25, 0.02);
            }
            if (this.drinkTicks <= 0) {
               this.entityData.set(DRINKING, false);
            }
         }
      }
      if (this.barrageCooldown > 0) {
         this.barrageCooldown--;
      }
      if (this.rangedCooldown > 0) {
         this.rangedCooldown--;
      }
      if (this.comboCooldown > 0) {
         this.comboCooldown--;
      }

      if (this.workPos == null) {
         this.workPos = this.getHomePos() != null ? this.getHomePos() : this.blockPosition();
      }
      if (this.gatherPos == null) {
         this.gatherPos = this.getHomePos() != null ? this.getHomePos() : this.blockPosition();
      }

      this.tickWorldAwareness();
      this.tickConversationSequence();

      if (!this.isCinematicFrozen()) {
         this.tickBrain(this);
         this.syncBrainAttackTarget();
      }

      if (!this.isProvokedBrawlActive() && this.hasStand() && (this.canDefendInCombat() || (this.isSecretEnemy() && this.isBetrayed()))) {
         this.tickStandCombat();
      } else {
         this.barrageTicksRemaining = 0;
         this.dismissAllStands();
      }
   }

   private void tickWorldAwareness() {
      if (!(this.level() instanceof ServerLevel serverLevel)) {
         return;
      }

      boolean tsNow = TheWorldTimeStopManager.isActive(serverLevel) || TuskAct4VTimeStopManager.isActive(serverLevel);
      if (this.lastTimeStopActive && !tsNow && !this.isSleeping()) {
         this.sayReaction(HabitantDialogueBank.ReactionCategory.TIMESTOP_END, false);
      }
      this.lastTimeStopActive = tsNow;

      if (this.tickCount % 40 != 0 || this.isSleeping() || this.isCheering() || this.getTarget() != null || this.reactionCooldown > 0 || this.isSecretEnemy() || NpcEventCoordinator.isLocked(this)) {
         return;
      }

      List<ServerPlayer> nearbyPlayers = serverLevel.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(9.0), ServerPlayer::isAlive);
      if (!nearbyPlayers.isEmpty() && this.random.nextInt(5) == 0) {
         ServerPlayer p = nearbyPlayers.get(0);
         boolean playerHasStandOut = StandManager.findOwnedStand(p) != null || StandMobSupport.hasActiveJCraftStand(p);
         if (playerHasStandOut) {
            this.sayReaction(
               this.hasStand()
                  ? HabitantDialogueBank.ReactionCategory.PLAYER_STAND_SEEN_BY_USER
                  : HabitantDialogueBank.ReactionCategory.PLAYER_STAND_FELT_BY_NONUSER,
               false
            );
         } else if (p.getHealth() < p.getMaxHealth() * 0.35F) {
            this.sayReaction(HabitantDialogueBank.ReactionCategory.PLAYER_LOW_HP, false);
         } else if (p.getVehicle() instanceof AbstractHorse) {
            this.sayReaction(HabitantDialogueBank.ReactionCategory.PLAYER_HORSE_RACE, false);
         }
      }
   }

   private void tickConversationSequence() {
      if (this.pendingConversation == null || this.pendingPartner == null) {
         return;
      }
      if (!this.pendingPartner.isAlive() || this.isSleeping() || this.getTarget() != null || this.isCheering()) {
         this.clearPendingConversation();
         return;
      }
      this.conversationTimer--;
      if (this.conversationTimer > 0) {
         return;
      }
      if (this.conversationStep >= this.pendingConversation.length) {
         this.clearPendingConversation();
         return;
      }

      HabitantEntity speaker = (this.conversationStep % 2 == 0) ? this : this.pendingPartner;
      HabitantEntity listener = (speaker == this) ? this.pendingPartner : this;
      String line = this.pendingConversation[this.conversationStep];
      speaker.getLookControl().setLookAt(listener, 30.0F, 30.0F);
      listener.getLookControl().setLookAt(speaker, 30.0F, 30.0F);
      speaker.swing(InteractionHand.MAIN_HAND, true);
      speaker.speakLine(line, 85, this.conversationStep == 0);
      if (this.level() instanceof ServerLevel sl) {
         sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, speaker.getX(), speaker.getY() + 1.9, speaker.getZ(), 2, 0.25, 0.25, 0.25, 0.01);
      }
      this.conversationStep++;
      this.conversationTimer = 50;
   }

   private void clearPendingConversation() {
      this.pendingConversation = null;
      this.pendingPartner = null;
      this.conversationStep = 0;
      this.conversationTimer = 0;
   }

   public void startConversationWith(HabitantEntity partner) {
      if (partner == null || partner == this || this.pendingConversation != null || partner.pendingConversation != null) {
         return;
      }
      this.pendingPartner = partner;
      this.pendingConversation = HabitantDialogueBank.randomConversation(this.random);
      this.conversationStep = 0;
      this.conversationTimer = 2;
      this.socialCooldown = 280 + this.random.nextInt(180);
      partner.socialCooldown = 280 + partner.random.nextInt(180);
   }

   public void sayReaction(HabitantDialogueBank.ReactionCategory category, boolean chatAlso) {
      if (this.reactionCooldown > 0 && category != HabitantDialogueBank.ReactionCategory.SILAS_BETRAYAL_SHOCK) {
         return;
      }
      this.reactionCooldown = category == HabitantDialogueBank.ReactionCategory.CHEER_RACERS ? 55 : 140;
      String line = HabitantDialogueBank.randomReaction(this.random, category);
      this.speakLine(line, 85, chatAlso);
   }

   public void speakLine(String text, int durationTicks, boolean allowAmbientChat) {
      this.speakSmartLine(text, durationTicks, allowAmbientChat);
   }

   private void tickStandCombat() {
      LivingEntity target = this.getTarget();
      if (target != null && (!target.isAlive() || target.isRemoved())) {
         this.setTarget(null);
         target = null;
      }
      if (target instanceof HabitantEntity h && !h.isBetrayed()) {
         this.setTarget(null);
         target = null;
      }

      if (this.getStandCategory() == STAND_JCRAFT) {
         this.dismissCustomStandOnly();
         CommonStandComponent component = JComponentPlatformUtils.getStandComponent(this);
         if (StandTypeUtil.isNone(component.getType())) {
            List<StandType> list = getAvailableJCraftStands();
            if (!list.isEmpty()) {
               this.assignJCraftStand(list.get(this.random.nextInt(list.size())));
            } else {
               this.setStandCategory(STAND_THE_WORLD);
            }
         } else if (!JEnemies.contains(this)) {
            JEnemies.add(this);
         }

         if (target != null) {
            this.dismissDelayTicks = 100;
            this.getLookControl().setLookAt(target, 30.0F, 30.0F);
         } else {
            this.setLastHurtByMob(null);
            if (this.dismissDelayTicks > 0) {
               this.dismissDelayTicks--;
            } else {
               try {
                  StandEntity stand = JUtils.getStand(this);
                  if (stand != null) {
                     stand.desummon();
                  }
               } catch (Throwable ignored) {
               }
            }
         }
         return;
      }

      if (target != null) {
         this.dismissDelayTicks = 100;
         this.getLookControl().setLookAt(target, 30.0F, 30.0F);
         AbstractStandEntity stand = this.ensureCustomStandSummoned();
         if (stand != null) {
            double distSqr = this.distanceToSqr(target);
            if (this.barrageTicksRemaining > 0) {
               this.barrageTicksRemaining--;
               if (stand.getActionState() != StandActionState.PUNCH_RUSH) {
                  stand.setActionState(StandActionState.PUNCH_RUSH);
               }
               if (this.barrageTicksRemaining % 3 == 0) {
                  StandMobSupport.damageEntitiesInCone(this, 3.6, 2.5F, 0.12);
               }
               if (this.barrageTicksRemaining == 0) {
                  stand.setActionState(StandActionState.IDLE);
               }
            } else if (this.getStandCategory() == STAND_TUSK) {
               this.tickTuskCombat(target, distSqr, stand);
            } else {
               this.tickTheWorldCombat(target, distSqr, stand);
            }
         }
      } else {
         this.barrageTicksRemaining = 0;
         if (this.dismissDelayTicks > 0) {
            this.dismissDelayTicks--;
         } else {
            this.dismissCustomStandOnly();
         }
      }
   }

   private void tickTheWorldCombat(LivingEntity target, double distSqr, AbstractStandEntity stand) {
      if (distSqr <= 14.0 && this.barrageCooldown <= 0 && this.random.nextInt(10) == 0) {
         this.barrageTicksRemaining = 22;
         this.barrageCooldown = 110;
         stand.setActionState(StandActionState.PUNCH_RUSH);
         StandMobSupport.playSound(this.level(), this, ModSounds.THE_WORLD_PUNCH_RUSH.get(), 1.1F, 1.0F);
      } else if (distSqr <= 12.25 && this.comboCooldown <= 0) {
         this.comboCooldown = 18;
         stand.requestBasicAttack();
         this.swing(InteractionHand.MAIN_HAND, true);
         StandMobSupport.playSound(this.level(), this, ModSounds.THE_WORLD_BASIC_ATTACK_1.get(), 0.9F, 1.0F);
         StandMobSupport.damageEntitiesInCone(this, 3.3, 5.0F, 0.35);
      }
   }

   private void tickTuskCombat(LivingEntity target, double distSqr, AbstractStandEntity stand) {
      if (distSqr > 9.0 && distSqr <= 324.0 && this.rangedCooldown <= 0 && this.hasLineOfSight(target)) {
         this.rangedCooldown = 28;
         TuskNailProjectile nail = new TuskNailProjectile(this.level(), this);
         nail.setVisualStyle(this.getTuskAct());
         nail.setGuidedTarget(target);
         nail.shoot(target.getX() - this.getX(), target.getY(0.5) - nail.getY(), target.getZ() - this.getZ(), 1.55F, 3.0F);
         this.level().addFreshEntity(nail);
         this.swing(InteractionHand.MAIN_HAND, true);
         stand.requestBasicAttack();
         StandMobSupport.playSound(this.level(), this, ModSounds.TUSK_NAIL_SHOT.get(), 1.0F, 1.0F);
      } else if (distSqr <= 11.0 && this.comboCooldown <= 0) {
         this.comboCooldown = 20;
         stand.requestBasicAttack();
         this.swing(InteractionHand.MAIN_HAND, true);
         StandMobSupport.damageEntitiesInCone(this, 3.1, 4.5F, 0.3);
      }
   }

   @Nullable
   private AbstractStandEntity ensureCustomStandSummoned() {
      if (!(this.level() instanceof ServerLevel sl)) {
         return null;
      }
      if (this.standUuid != null && sl.getEntity(this.standUuid) instanceof AbstractStandEntity existing && existing.isAlive()) {
         return existing;
      }
      AbstractStandEntity stand;
      if (this.getStandCategory() == STAND_TUSK) {
         TuskStandEntity tusk = ModEntities.TUSK_STAND.get().create(sl);
         if (tusk == null) {
            return null;
         }
         tusk.setActImmediately(this.getTuskAct());
         stand = tusk;
      } else {
         TheWorldStandEntity tw = ModEntities.THE_WORLD_STAND.get().create(sl);
         if (tw == null) {
            return null;
         }
         stand = tw;
      }
      stand.setPos(this.getX(), this.getY(), this.getZ());
      StandMobSupport.setMobOwner(stand, this);
      stand.setActionState(StandActionState.SUMMONING);
      sl.addFreshEntity(stand);
      this.standUuid = stand.getUUID();
      StandMobSupport.playSound(
         sl,
         this,
         this.getStandCategory() == STAND_TUSK ? ModSounds.TUSK_SUMMON.get() : ModSounds.THE_WORLD_SUMMON.get(),
         1.0F,
         1.0F
      );
      return stand;
   }

   private void dismissCustomStandOnly() {
      if (this.level() instanceof ServerLevel sl && this.standUuid != null) {
         Entity existing = sl.getEntity(this.standUuid);
         if (existing != null) {
            existing.discard();
         }
         this.standUuid = null;
      }
   }

   private void dismissAllStands() {
      this.dismissCustomStandOnly();
      try {
         StandEntity stand = JUtils.getStand(this);
         if (stand != null) {
            stand.desummon();
         }
      } catch (Throwable ignored) {
      }
   }

   @Override
   protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
      super.dropCustomDeathLoot(source, looting, recentlyHit);
      if (this.isSecretEnemy() && this.isBetrayed()) {
         this.spawnAtLocation(ModItems.HERBAL_TEA.get());
      }
   }

   @Override
   public boolean removeWhenFarAway(double distance) {
      return false;
   }
}
