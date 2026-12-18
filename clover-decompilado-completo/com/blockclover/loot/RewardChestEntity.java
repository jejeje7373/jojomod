package com.blockclover.loot;

import com.blockclover.audio.CloverPlayerSounds;
import com.blockclover.registry.CloverEntities;
import com.blockclover.registry.CloverSounds;
import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager.ControllerRegistrar;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import com.geckolib.util.GeckoLibUtil;
import java.util.UUID;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.SynchedEntityData.Builder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class RewardChestEntity extends Entity implements GeoEntity {
   private static final EntityDataAccessor<Byte> STATE = SynchedEntityData.defineId(RewardChestEntity.class, EntityDataSerializers.BYTE);
   private static final EntityDataAccessor<String> RARITY = SynchedEntityData.defineId(RewardChestEntity.class, EntityDataSerializers.STRING);
   private static final EntityDataAccessor<Integer> TINT_RGB = SynchedEntityData.defineId(RewardChestEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Long> STATE_TICK = SynchedEntityData.defineId(RewardChestEntity.class, EntityDataSerializers.LONG);
   private static final RawAnimation CLIP_SPAWN_TO_IDLE = RawAnimation.begin().thenPlay("spawn").thenLoop("idle");
   private static final RawAnimation CLIP_IDLE = RawAnimation.begin().thenLoop("idle");
   private static final RawAnimation CLIP_OPEN_HOLD = RawAnimation.begin().thenPlayAndHold("open");
   @Nullable
   private static volatile RewardChestEntity.InteractHandler interactHandler;
   @Nullable
   private static volatile RewardChestEntity.SoundCueListener soundCueListener;
   private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
   @Nullable
   private UUID owner;
   private boolean landSoundPlayed;
   private boolean swellSoundPlayed = true;
   private boolean burstSoundPlayed = true;
   private int shownState = -1;
   private long shownStateTick = Long.MIN_VALUE;

   public RewardChestEntity(EntityType<? extends RewardChestEntity> type, Level level) {
      super(type, level);
      this.noPhysics = true;
      this.setNoGravity(true);
   }

   @Nullable
   public static RewardChestEntity.InteractHandler setInteractHandler(@Nullable RewardChestEntity.InteractHandler handler) {
      RewardChestEntity.InteractHandler previous = interactHandler;
      interactHandler = handler;
      return previous;
   }

   @Nullable
   public static RewardChestEntity.SoundCueListener setSoundCueListener(@Nullable RewardChestEntity.SoundCueListener listener) {
      RewardChestEntity.SoundCueListener previous = soundCueListener;
      soundCueListener = listener;
      return previous;
   }

   @Nullable
   public static RewardChestEntity spawn(ServerLevel level, Vec3 pos, float yaw, String rarity, @Nullable UUID owner, boolean playSpawnAnim) {
      RewardChestEntity chest = (RewardChestEntity)CloverEntities.REWARD_CHEST.get().create(level, EntitySpawnReason.EVENT);
      if (chest == null) {
         return null;
      } else {
         chest.snapTo(pos.x, pos.y, pos.z, yaw, 0.0F);
         chest.setOwner(owner);
         chest.setRarity(rarity);
         chest.landSoundPlayed = !playSpawnAnim;
         chest.setState(playSpawnAnim ? 0 : 1);
         return level.addFreshEntity(chest) ? chest : null;
      }
   }

   protected void defineSynchedData(Builder builder) {
      builder.define(STATE, (byte)1);
      builder.define(RARITY, "common");
      builder.define(TINT_RGB, -1);
      builder.define(STATE_TICK, 0L);
   }

   public String rarity() {
      return (String)this.entityData.get(RARITY);
   }

   public void setRarity(@Nullable String rarity) {
      if (!this.level().isClientSide()) {
         String normalized = RewardChestRules.normalizeRarity(rarity);
         if (!normalized.equals(this.entityData.get(RARITY))) {
            this.entityData.set(RARITY, normalized);
         }
      }
   }

   public int customTintRgb() {
      return (Integer)this.entityData.get(TINT_RGB);
   }

   public void setTintColor(int rgb) {
      if (!this.level().isClientSide()) {
         int masked = rgb & 16777215;
         if ((Integer)this.entityData.get(TINT_RGB) != masked) {
            this.entityData.set(TINT_RGB, masked);
         }
      }
   }

   public void clearTintColor() {
      if (!this.level().isClientSide()) {
         if ((Integer)this.entityData.get(TINT_RGB) != -1) {
            this.entityData.set(TINT_RGB, -1);
         }
      }
   }

   public int resolvedTintRgb() {
      return RewardChestRules.resolveTintRgb(this.rarity(), this.customTintRgb());
   }

   public int state() {
      return (Byte)this.entityData.get(STATE) & 0xFF;
   }

   public boolean isSpawning() {
      return this.state() == 0;
   }

   public boolean isOpen() {
      return this.state() == 2;
   }

   public long stateTick() {
      return (Long)this.entityData.get(STATE_TICK);
   }

   public long ticksInState() {
      return Math.max(0L, this.level().getGameTime() - this.stateTick());
   }

   public void triggerSpawn() {
      if (!this.level().isClientSide()) {
         this.landSoundPlayed = false;
         this.swellSoundPlayed = true;
         this.burstSoundPlayed = true;
         this.setState(0);
      }
   }

   public void setIdle() {
      if (!this.level().isClientSide()) {
         this.landSoundPlayed = true;
         this.swellSoundPlayed = true;
         this.burstSoundPlayed = true;
         this.setState(1);
      }
   }

   public boolean triggerOpen() {
      if (!this.level().isClientSide() && !this.isOpen()) {
         this.landSoundPlayed = true;
         this.swellSoundPlayed = false;
         this.burstSoundPlayed = false;
         this.setState(2);
         this.playChestCue("world/reward_chest_open", (SoundEvent)CloverSounds.REWARD_CHEST_OPEN.get(), 0.9F, 0L);
         return true;
      } else {
         return false;
      }
   }

   private void setState(int next) {
      byte nextByte = (byte)next;
      long now = this.level().getGameTime();
      if ((Byte)this.entityData.get(STATE) != nextByte) {
         this.entityData.set(STATE, nextByte);
      }

      if ((Long)this.entityData.get(STATE_TICK) != now) {
         this.entityData.set(STATE_TICK, now);
      }
   }

   private void playChestCue(String cueKey, SoundEvent sound, float volume, long elapsedTicks) {
      if (this.level() instanceof ServerLevel serverLevel) {
         RewardChestEntity.SoundCueListener var10 = soundCueListener;
         if (this.owner != null) {
            if (serverLevel.getPlayerByUUID(this.owner) instanceof ServerPlayer viewer) {
               CloverPlayerSounds.playTo(viewer, this.position(), sound, SoundSource.BLOCKS, volume, 1.0F);
               if (var10 != null) {
                  var10.onSoundCue(this, cueKey, this.rarity(), elapsedTicks, elapsedTicks / 20.0);
               }
            }
         } else {
            serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(), sound, SoundSource.BLOCKS, volume, 1.0F);
            if (var10 != null) {
               var10.onSoundCue(this, cueKey, this.rarity(), elapsedTicks, elapsedTicks / 20.0);
            }
         }
      }
   }

   @Nullable
   public UUID owner() {
      return this.owner;
   }

   public void setOwner(@Nullable UUID owner) {
      this.owner = owner;
   }

   public boolean broadcastToPlayer(ServerPlayer player) {
      return this.owner == null || this.owner.equals(player.getUUID());
   }

   public boolean isPickable() {
      return !this.isOpen();
   }

   public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
      if (hand == InteractionHand.MAIN_HAND && !this.isOpen() && !player.isSpectator()) {
         if (this.owner != null && !this.owner.equals(player.getUUID())) {
            return InteractionResult.PASS;
         } else if (player instanceof ServerPlayer serverPlayer) {
            RewardChestEntity.InteractHandler handler = interactHandler;
            return (InteractionResult)(handler != null ? handler.onInteract(serverPlayer, this) : InteractionResult.PASS);
         } else {
            return InteractionResult.SUCCESS;
         }
      } else {
         return InteractionResult.PASS;
      }
   }

   public void tick() {
      super.tick();
      if (!this.level().isClientSide()) {
         if (this.owner != null && (this.tickCount + this.getId()) % 40 == 0 && this.level().getPlayerByUUID(this.owner) == null) {
            this.discard();
            return;
         }

         if (this.isSpawning()) {
            long elapsed = this.ticksInState();
            if (!this.landSoundPlayed && elapsed >= 8L) {
               this.landSoundPlayed = true;
               this.playChestCue("world/reward_chest_land", (SoundEvent)CloverSounds.REWARD_CHEST_LAND.get(), 0.92F, elapsed);
            }

            if (elapsed >= 10L) {
               this.setState(1);
            }
         } else if (this.isOpen()) {
            long elapsedx = this.ticksInState();
            if (!this.swellSoundPlayed && elapsedx >= 5L) {
               this.swellSoundPlayed = true;
               this.playChestCue("world/reward_chest_swell", (SoundEvent)CloverSounds.REWARD_CHEST_SWELL.get(), 0.88F, elapsedx);
            }

            String burstTier = RewardChestRules.openBurstRarityTier(this.rarity());
            if (!this.burstSoundPlayed && elapsedx >= RewardChestRules.openBurstSoundTick(burstTier)) {
               this.burstSoundPlayed = true;

               SoundEvent burstSound = switch (burstTier) {
                  case "common" -> (SoundEvent)CloverSounds.REWARD_CHEST_BURST_COMMON.get();
                  case "uncommon" -> (SoundEvent)CloverSounds.REWARD_CHEST_BURST_UNCOMMON.get();
                  default -> (SoundEvent)CloverSounds.REWARD_CHEST_BURST_RARE.get();
               };
               this.playChestCue("world/reward_chest_burst_" + burstTier, burstSound, 0.95F, elapsedx);
            }
         }
      }
   }

   public boolean isAttackable() {
      return false;
   }

   public boolean skipAttackInteraction(Entity source) {
      return true;
   }

   public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
      return false;
   }

   public boolean fireImmune() {
      return true;
   }

   public boolean displayFireAnimation() {
      return false;
   }

   public boolean isPushable() {
      return false;
   }

   public boolean isPushedByFluid() {
      return false;
   }

   public boolean ignoreExplosion(Explosion explosion) {
      return true;
   }

   public boolean isIgnoringBlockTriggers() {
      return true;
   }

   public PushReaction getPistonPushReaction() {
      return PushReaction.IGNORE;
   }

   public boolean canBeHitByProjectile() {
      return false;
   }

   public boolean shouldBeSaved() {
      return false;
   }

   protected void readAdditionalSaveData(ValueInput input) {
   }

   protected void addAdditionalSaveData(ValueOutput output) {
   }

   public void registerControllers(ControllerRegistrar controllers) {
      controllers.add(new AnimationController("chest", 0, test -> {
         AnimationController<RewardChestEntity> controller = test.controller();
         int curState = this.state();
         long curTick = this.stateTick();
         if (curState == this.shownState && curTick != this.shownStateTick && (curState == 0 || curState == 2)) {
            controller.reset();
         }

         this.shownState = curState;
         this.shownStateTick = curTick;

         PlayState playState = switch (curState) {
            case 0 -> test.setAndContinue(CLIP_SPAWN_TO_IDLE);
            case 2 -> test.setAndContinue(CLIP_OPEN_HOLD);
            default -> test.setAndContinue(CLIP_IDLE);
         };
         if ((curState == 2 || curState == 0) && controller.getCurrentTimelineTime() >= 0.0) {
            double elapsedSec = Math.max(0.0, (double)(this.level().getGameTime() - curTick) + test.renderState().getPartialTick()) / 20.0;
            double clipLen = curState == 2 ? 1.0 : 0.5;
            controller.setAnimationTime(Math.min(elapsedSec, clipLen));
         }

         return playState;
      }));
   }

   public AnimatableInstanceCache getAnimatableInstanceCache() {
      return this.cache;
   }

   @FunctionalInterface
   public interface InteractHandler {
      InteractionResult onInteract(ServerPlayer var1, RewardChestEntity var2);
   }

   @FunctionalInterface
   public interface SoundCueListener {
      void onSoundCue(RewardChestEntity var1, String var2, String var3, long var4, double var6);
   }
}
