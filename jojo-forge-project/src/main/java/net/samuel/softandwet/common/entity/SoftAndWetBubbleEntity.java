package net.samuel.softandwet.common.entity;

import dev.architectury.registry.registries.RegistrySupplier;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.AttackData;
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.entity.CommonGrabComponent;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.misc.JBlockBreaker;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.Level.ExplosionInteraction;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.samuel.softandwet.common.BubbleKind;
import net.samuel.softandwet.common.stand.SoftAndWetStandEntity;
import net.samuel.softandwet.registry.SoftAndWetRegistries;
import net.samuel.softandwet.util.BarricadeDamageLedger;
import net.samuel.softandwet.util.BubbleDamageSources;
import net.samuel.softandwet.util.BubbleTargets;
import net.samuel.softandwet.util.CollectedProjectileLauncher;
import net.samuel.softandwet.util.FrictionlessSource;
import net.samuel.softandwet.util.LoveTrainCompat;
import net.samuel.softandwet.util.PlunderBlockInteractions;
import net.samuel.softandwet.util.PlunderFluids;
import net.samuel.softandwet.util.PlunderRules;
import net.samuel.softandwet.util.PlunderTargets;
import net.samuel.softandwet.util.PlunderedTnt;
import net.samuel.softandwet.util.PositionalSounds;
import net.samuel.softandwet.util.ProjectileAim;
import net.samuel.softandwet.util.SoftAndWetEffectTracker;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class SoftAndWetBubbleEntity extends Projectile {
   private static final AzCommand TRAP_SUMMON = AzCommand.create("base_controller", "animation.bubble_trap.summon", AzPlayBehaviors.PLAY_ONCE);
   private static final AzCommand TRAP_IDLE = AzCommand.create("base_controller", "animation.bubble_trap.idle", AzPlayBehaviors.LOOP);
   private static final AzCommand COLLECT_SUMMON = AzCommand.create(
      "base_controller", "animation.bubble_collect_held.summon", AzPlayBehaviors.HOLD_ON_LAST_FRAME
   );
   private static final AzCommand COLLECT_IDLE = AzCommand.create("base_controller", "animation.bubble_collect_held.idle", AzPlayBehaviors.LOOP);
   private static final AzCommand COLLECT_ITEM_SUMMON = AzCommand.create(
      "base_controller", "animation.bubble_collect_held.summon_item", AzPlayBehaviors.HOLD_ON_LAST_FRAME
   );
   private static final AzCommand COLLECT_ITEM_IDLE = AzCommand.create("base_controller", "animation.bubble_collect_held.idle_item", AzPlayBehaviors.LOOP);
   private static final Map<UUID, SoftAndWetBubbleEntity> ACTIVE_CAPTURES = new HashMap<>();
   private static final Map<LivingEntity, Long> RELEASE_PROTECTION = new WeakHashMap<>();
   private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(SoftAndWetBubbleEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(SoftAndWetBubbleEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Boolean> HAS_CONTENT = SynchedEntityData.defineId(SoftAndWetBubbleEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Float> CAPTURE_DIAMETER = SynchedEntityData.defineId(SoftAndWetBubbleEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<ItemStack> STORED_ITEM = SynchedEntityData.defineId(SoftAndWetBubbleEntity.class, EntityDataSerializers.ITEM_STACK);
   private static final EntityDataAccessor<Boolean> GO_BEYOND_FORM = SynchedEntityData.defineId(SoftAndWetBubbleEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> COMMANDED_POSITION = SynchedEntityData.defineId(
      SoftAndWetBubbleEntity.class, EntityDataSerializers.BOOLEAN
   );
   private static final EntityDataAccessor<Integer> SIDE_SLOT = SynchedEntityData.defineId(SoftAndWetBubbleEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Float> BARRICADE_YAW = SynchedEntityData.defineId(SoftAndWetBubbleEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> BARRICADE_PITCH = SynchedEntityData.defineId(SoftAndWetBubbleEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Boolean> SUPERCHARGED = SynchedEntityData.defineId(SoftAndWetBubbleEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Integer> CAPTURED_ENTITY_ID = SynchedEntityData.defineId(
      SoftAndWetBubbleEntity.class, EntityDataSerializers.INT
   );
   private static final EntityDataAccessor<String> STORED_FLUID = SynchedEntityData.defineId(SoftAndWetBubbleEntity.class, EntityDataSerializers.STRING);
   private int maxAge = 100;
   private ItemStack storedItem = ItemStack.EMPTY;
   private MobEffectInstance storedEffect;
   private boolean storedFire;
   private int carriedEntityId = -1;
   private Vec3 commandTarget;
   private UUID beamTarget;
   private int trappedEntityId = -1;
   private UUID trappedEntityUuid;
   private Vec3 captureAnchor;
   private Vec3 captureDestination;
   private boolean commandedPosition;
   private float remainingHealth = 10.0F;
   private long lastEscapeHitTick = -9223372036854775808L;
   private boolean wasCrouching;
   private int appearancePhase;
   private int appearanceStart;
   private boolean idleAnimationStarted;
   private Vec3 interpolationTarget;
   private int interpolationSteps;
   private UUID barricadeId;
   private BlockPos trapBlock;
   private boolean trapDetonated;
   private long barricadeExpiresAt;
   private long trapExpiresAt;
   private boolean selfUtilityApplied;
   private boolean thrownCapture;

   public SoftAndWetBubbleEntity(EntityType<? extends SoftAndWetBubbleEntity> type, Level level) {
      super(type, level);
      this.setNoGravity(true);
   }

   public SoftAndWetBubbleEntity(Level level, LivingEntity owner, BubbleKind kind, SoftAndWetBubbleEntity.Mode mode, int maxAge) {
      this((EntityType<? extends SoftAndWetBubbleEntity>)SoftAndWetRegistries.BUBBLE.get(), level, owner, kind, mode, maxAge);
   }

   protected SoftAndWetBubbleEntity(
      EntityType<? extends SoftAndWetBubbleEntity> type, Level level, LivingEntity owner, BubbleKind kind, SoftAndWetBubbleEntity.Mode mode, int maxAge
   ) {
      this(type, level);
      SynchedEntityData var10000;
      EntityDataAccessor var10001;
      boolean var10002;
      label12: {
         this.setOwner(owner);
         this.setKind(kind);
         this.setMode(mode);
         this.maxAge = maxAge;
         var10000 = this.entityData;
         var10001 = GO_BEYOND_FORM;
         if (JUtils.getStand(owner) instanceof SoftAndWetStandEntity stand && stand.isGoBeyondForm()) {
            var10002 = true;
            break label12;
         }

         var10002 = false;
      }

      var10000.set(var10001, var10002);
      Vec3 start = owner.getEyePosition().add(owner.getLookAngle().normalize().scale(0.7));
      this.setPos(start.x, start.y, start.z);
   }

   protected void defineSynchedData() {
      this.entityData.define(KIND, BubbleKind.UTILITY.ordinal());
      this.entityData.define(MODE, SoftAndWetBubbleEntity.Mode.ORBIT.ordinal());
      this.entityData.define(HAS_CONTENT, false);
      this.entityData.define(CAPTURE_DIAMETER, 2.5F);
      this.entityData.define(STORED_ITEM, ItemStack.EMPTY);
      this.entityData.define(GO_BEYOND_FORM, false);
      this.entityData.define(COMMANDED_POSITION, false);
      this.entityData.define(SIDE_SLOT, 0);
      this.entityData.define(BARRICADE_YAW, 0.0F);
      this.entityData.define(BARRICADE_PITCH, 0.0F);
      this.entityData.define(SUPERCHARGED, false);
      this.entityData.define(CAPTURED_ENTITY_ID, -1);
      this.entityData.define(STORED_FLUID, "");
   }

   public void tick() {
      if (this.level().isClientSide() && this.interpolationTarget != null && this.interpolationSteps > 0) {
         Vec3 next = this.position().lerp(this.interpolationTarget, 1.0 / (double)(this.interpolationSteps--));
         this.setPos(next.x, next.y, next.z);
      }

      SoftAndWetBubbleEntity.Mode mode = this.getMode();
      if (this.level().isClientSide()
         || (mode != SoftAndWetBubbleEntity.Mode.TRAP || this.barricadeExpiresAt <= 0L || this.level().getGameTime() < this.barricadeExpiresAt)
            && (mode != SoftAndWetBubbleEntity.Mode.BLOCK_TRAP || this.trapExpiresAt <= 0L || this.level().getGameTime() < this.trapExpiresAt)) {
         if (!this.level().isClientSide()
            && this.getKind() == BubbleKind.COLLECT
            && !this.hasContent()
            && !this.isCaptureBubble()
            && PlunderFluids.collect(this, this.blockPosition())) {
            this.commandTarget = null;
            this.commandedPosition = false;
            this.entityData.set(COMMANDED_POSITION, false);
            mode = this.getMode();
         }

         boolean stationary = mode == SoftAndWetBubbleEntity.Mode.ORBIT
            || mode == SoftAndWetBubbleEntity.Mode.TRAP
            || mode == SoftAndWetBubbleEntity.Mode.BLOCK_TRAP
            || this.isCaptureBubble() && !this.thrownCapture
            || this.isItemBubble();
         this.setNoPhysics(stationary);
         if (stationary) {
            this.setDeltaMovement(Vec3.ZERO);
         }

         if (this.followsOwnerAim() && this.getOwner() instanceof LivingEntity owner) {
            this.setDeltaMovement(owner.getLookAngle().normalize().scale(0.65));
         } else if (this.commandTarget != null && !stationary && !this.thrownCapture) {
            Vec3 toTarget = this.commandTarget.subtract(this.position());
            if (toTarget.lengthSqr() < 0.36) {
               this.commandTarget = null;
               this.setMode(SoftAndWetBubbleEntity.Mode.ORBIT);
               this.setDeltaMovement(Vec3.ZERO);
            } else {
               this.setDeltaMovement(toTarget.normalize().scale(0.75));
            }
         }

         if (!this.level().isClientSide() && this.getMode() == SoftAndWetBubbleEntity.Mode.GO_BEYOND) {
            LoveTrainCompat.guideTowardsBeams(this);
         }

         if (!stationary) {
            boolean hit = !this.level().isClientSide() && this.tickPlunderCollision();
            if (this.isRemoved()) {
               return;
            }

            if (!hit) {
               Vec3 velocity = this.getDeltaMovement();
               this.setPos(this.getX() + velocity.x, this.getY() + velocity.y, this.getZ() + velocity.z);
               this.setDeltaMovement(velocity.scale(0.99));
            }
         }

         this.updateExpandedHitbox();
         super.tick();
         if (!this.isRemoved()) {
            if (this.thrownCapture) {
               this.captureAnchor = this.position();
            } else if (this.isCaptureBubble() && this.captureAnchor != null) {
               this.setPos(this.captureAnchor.x, this.captureAnchor.y, this.captureAnchor.z);
            }

            this.updateExpandedHitbox();
            if (!this.level().isClientSide()) {
               this.refreshIndefiniteCollectLifetime();
            }

            if (!this.level().isClientSide() && this.maxAge != 2147483647 && this.tickCount >= this.maxAge) {
               this.detonateBubbleTrap();
               this.pop();
            } else {
               mode = this.getMode();
               if (mode == SoftAndWetBubbleEntity.Mode.ORBIT) {
                  this.tickOrbit();
               } else if (mode == SoftAndWetBubbleEntity.Mode.TRAP) {
                  this.tickTrap();
               } else if (mode == SoftAndWetBubbleEntity.Mode.BLOCK_TRAP) {
                  this.tickBlockTrap();
               } else if (mode == SoftAndWetBubbleEntity.Mode.EXPLOSIVE) {
                  this.tickExplosiveBubbleContact();
               } else if (mode == SoftAndWetBubbleEntity.Mode.GUIDED) {
                  this.tickGuidedCarry();
               } else if (this.isCaptureBubble()) {
                  this.tickCaptured();
               } else if (this.isItemBubble()) {
                  this.tickCollectedItem();
               }

               this.spawnTrailParticles();
               if (!this.level().isClientSide() && !this.isRemoved()) {
                  this.tickAppearance();
               }
            }
         }
      } else {
         this.pop();
      }
   }

   private void tickAppearance() {
      int phase = this.getMode() == SoftAndWetBubbleEntity.Mode.CAPTURED ? 1 : (this.isCollectCapture() ? 2 : (this.isItemBubble() ? 3 : 0));
      if (phase != 0) {
         if (phase != this.appearancePhase) {
            this.appearancePhase = phase;
            this.appearanceStart = this.tickCount;
            this.idleAnimationStarted = false;
            (phase == 1 ? TRAP_SUMMON : (phase == 3 ? COLLECT_ITEM_SUMMON : COLLECT_SUMMON)).sendForEntity(this);
         }

         int elapsed = this.tickCount - this.appearanceStart;
         if (!this.idleAnimationStarted && (phase == 1 && elapsed >= 14 || phase >= 2 && elapsed >= 6)) {
            (phase == 1 ? TRAP_IDLE : (phase == 3 ? COLLECT_ITEM_IDLE : COLLECT_IDLE)).sendForEntity(this);
            this.idleAnimationStarted = true;
         }
      }
   }

   private boolean isGoBeyondBubble() {
      return (Boolean)this.entityData.get(GO_BEYOND_FORM)
         || this.getMode() == SoftAndWetBubbleEntity.Mode.TRAP
         || this.getMode() == SoftAndWetBubbleEntity.Mode.CAPTURED
         || this.getMode() == SoftAndWetBubbleEntity.Mode.GO_BEYOND;
   }

   public void setOwner(@Nullable Entity owner) {
      if (this.getMode() != SoftAndWetBubbleEntity.Mode.GO_BEYOND || this.getOwner() == null || this.getOwner() == owner) {
         super.setOwner(owner);
      }
   }

   @Nullable
   public UUID getBeamTarget() {
      return this.beamTarget;
   }

   public void setBeamTarget(@Nullable UUID target) {
      this.beamTarget = target;
   }

   private boolean tickPlunderCollision() {
      Vec3 start = this.position();
      Vec3 end = start.add(this.getDeltaMovement());
      BlockHitResult block = this.level()
         .clip(
            new ClipContext(
               start,
               end,
               this.getKind() != BubbleKind.UTILITY
                     || this.getMode() != SoftAndWetBubbleEntity.Mode.PLUNDER && this.getMode() != SoftAndWetBubbleEntity.Mode.GUIDED
                  ? Block.COLLIDER
                  : Block.OUTLINE,
               this.getKind() == BubbleKind.COLLECT ? Fluid.SOURCE_ONLY : Fluid.NONE,
               this
            )
         );
      double nearest = block.getType() == Type.MISS ? start.distanceToSqr(end) : start.distanceToSqr(block.getLocation());
      EntityHitResult hit = null;

      for (Entity candidate : BubbleTargets.candidates(this.level(), this, this.getBoundingBox().expandTowards(this.getDeltaMovement()).inflate(0.85))) {
         if (this.isValidTarget(candidate) && (!(candidate instanceof PrimedTnt) || !isCollectCaptured(candidate))) {
            AABB box = candidate.getBoundingBox().inflate(candidate instanceof ItemEntity ? 0.35 : 0.55);
            Optional<Vec3> point = box.contains(start) ? Optional.of(start) : box.clip(start, end);
            if (point.isPresent() && start.distanceToSqr(point.get()) <= nearest) {
               nearest = start.distanceToSqr(point.get());
               hit = new EntityHitResult(candidate, point.get());
            }
         }
      }

      if (hit != null) {
         this.setPos(hit.getLocation().x, hit.getLocation().y, hit.getLocation().z);
         this.onHitEntity(hit);
         return true;
      } else if (block.getType() != Type.MISS) {
         this.setPos(block.getLocation().x, block.getLocation().y, block.getLocation().z);
         this.onHitBlock(block);
         return true;
      } else {
         return false;
      }
   }

   private void setNoPhysics(boolean value) {
      this.noPhysics = value;
   }

   private void tickOrbit() {
      if (this.commandTarget != null) {
         Vec3 next = approach(this.position(), this.commandTarget, 0.275);
         if (!this.level().isClientSide() && !this.hasContent() && this.getKind() == BubbleKind.COLLECT) {
            BlockHitResult fluid = this.level().clip(new ClipContext(this.position(), next, Block.COLLIDER, Fluid.SOURCE_ONLY, this));
            if (fluid.getType() == Type.BLOCK && PlunderFluids.collect(this, fluid.getBlockPos())) {
               this.commandTarget = null;
               this.commandedPosition = false;
               this.entityData.set(COMMANDED_POSITION, false);
               return;
            }
         }

         this.setPos(next.x, next.y, next.z);
         if (next.distanceToSqr(this.commandTarget) < 0.01) {
            this.commandTarget = null;
         }
      } else if (!this.commandedPosition) {
         Entity owner = this.getOwner();
         if (owner instanceof LivingEntity living && owner.isAlive()) {
            this.updateSideSlot(living);
            Vec3 nextx = this.getSideHoldPosition(1.0F);
            this.setPos(nextx.x, nextx.y, nextx.z);
            return;
         }

         this.discard();
      }
   }

   public boolean isSideHeld() {
      return this.getMode() == SoftAndWetBubbleEntity.Mode.ITEM_HOVER && !(Boolean)this.entityData.get(COMMANDED_POSITION);
   }

   private void updateSideSlot(LivingEntity owner) {
      int slot = this.level()
         .getEntitiesOfClass(
            SoftAndWetBubbleEntity.class,
            owner.getBoundingBox().inflate(128.0),
            bubble -> bubble.getId() < this.getId()
                  && bubble.isItemBubble()
                  && !(Boolean)bubble.entityData.get(COMMANDED_POSITION)
                  && bubble.isOwnedBy(owner)
         )
         .size();
      this.entityData.set(SIDE_SLOT, slot);
   }

   public Vec3 getSideHoldPosition(float partialTick) {
      if (this.getOwner() instanceof LivingEntity owner) {
         float var7 = Mth.rotLerp(partialTick, owner.yRotO, owner.getYRot());
         Vec3 forward = Vec3.directionFromRotation(0.0F, var7);
         Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
         PlunderRules.ItemSlot slot = PlunderRules.itemSlot((Integer)this.entityData.get(SIDE_SLOT));
         return owner.getPosition(partialTick)
            .add(right.scale(slot.side()))
            .add(forward.scale(slot.forward()))
            .add(0.0, (double)owner.getBbHeight() * 0.65 + slot.height(), 0.0);
      } else {
         return this.position();
      }
   }

   public boolean isOwnedBy(LivingEntity user) {
      Entity owner = this.getOwner();
      if (owner != null) {
         return owner.getUUID().equals(user.getUUID());
      } else {
         CompoundTag data = this.saveWithoutId(new CompoundTag());
         return data.hasUUID("Owner") && data.getUUID("Owner").equals(user.getUUID());
      }
   }

   public static boolean hasCollectCapacity(LivingEntity owner) {
      if (!owner.level().isClientSide() && owner.getServer() != null) {
         int count = 0;

         for (ServerLevel level : owner.getServer().getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
               if (entity instanceof SoftAndWetBubbleEntity) {
                  SoftAndWetBubbleEntity bubble = (SoftAndWetBubbleEntity)entity;
                  if (!bubble.isRemoved() && bubble.getKind() == BubbleKind.COLLECT && bubble.isOwnedBy(owner)) {
                     if (++count >= 20) {
                        return false;
                     }
                  }
               }
            }
         }

         return true;
      } else {
         return true;
      }
   }

   private void tickTrap() {
      if (!this.level().isClientSide()) {
         List<Entity> targets = BubbleTargets.candidates(this.level(), this, this.getBoundingBox().inflate(0.25)).stream().filter(this::isValidTarget).toList();
         if (!targets.isEmpty()) {
            Entity target = targets.stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            if (target != null) {
               if (this.getKind() == BubbleKind.WEAPONIZED) {
                  this.explodeAndDiscard();
               } else {
                  this.damageEntity(target, 2.0F, 8, false);
                  this.pop();
               }
            }
         }
      }
   }

   private void tickExplosiveBubbleContact() {
      if (!this.level().isClientSide()) {
         List<SoftAndWetBubbleEntity> bubbles = this.level()
            .getEntitiesOfClass(SoftAndWetBubbleEntity.class, this.getBoundingBox().inflate(0.15), bubble -> bubble != this && bubble.isAlive());
         if (!bubbles.isEmpty()) {
            bubbles.get(0).pop();
            this.explodeAndDiscard();
         }
      }
   }

   private void tickGuidedCarry() {
      if (this.carriedEntityId >= 0 && !this.level().isClientSide()) {
         if (this.level().getEntity(this.carriedEntityId) instanceof LivingEntity living && living.isAlive()) {
            Vec3 next = this.position().subtract(0.0, (double)living.getBbHeight() * 0.5, 0.0);
            living.teleportTo(next.x, next.y, next.z);
            living.setDeltaMovement(this.getDeltaMovement());
            living.hurtMarked = true;
            return;
         }

         this.carriedEntityId = -1;
      }
   }

   public void capture(LivingEntity target) {
      this.beginCapture(target, SoftAndWetBubbleEntity.Mode.CAPTURED, 60);
   }

   public void armBlockTrap(BlockPos pos) {
      this.trapBlock = pos.immutable();
      this.setMode(SoftAndWetBubbleEntity.Mode.BLOCK_TRAP);
      this.maxAge = this.tickCount + 400;
      this.trapExpiresAt = this.level().getGameTime() + 400L;
      VoxelShape shape = this.level().getBlockState(pos).getCollisionShape(this.level(), pos);
      double top = shape.isEmpty() ? 1.0 : shape.max(Axis.Y);
      this.setPos((double)pos.getX() + 0.5, (double)pos.getY() + top + 0.02, (double)pos.getZ() + 0.5);
      this.setDeltaMovement(Vec3.ZERO);
   }

   private void tickBlockTrap() {
      if (this.level() instanceof ServerLevel server) {
         if (this.trapBlock != null && !this.level().getBlockState(this.trapBlock).isAir()) {
            if (this.tickCount % 4 == 0) {
               server.sendParticles(ParticleTypes.BUBBLE_POP, this.getX(), this.getY() + 0.1, this.getZ(), 4, 0.4, 0.12, 0.4, 0.01);
            }

            AABB trigger = new AABB(
               this.getX() - 0.5, this.getY() - 0.05, this.getZ() - 0.5, this.getX() + 0.5, this.getY() + 0.5, this.getZ() + 0.5
            );
            this.level()
               .getEntitiesOfClass(LivingEntity.class, trigger, target -> this.isValidTarget(target) && !isCollectCaptured(JUtils.getUserIfStand(target)))
               .stream()
               .min(Comparator.comparingDouble(this::distanceToSqr))
               .ifPresent(target -> this.triggerBubbleTrap(JUtils.getUserIfStand(target)));
         } else {
            this.pop();
         }
      }
   }

   public void triggerBubbleTrap(LivingEntity target) {
      if (!this.level().isClientSide() && !isCollectCaptured(target)) {
         JUtils.projectileDamageLogic(
            this,
            this.level(),
            target,
            new AttackData(
               Vec3.ZERO,
               0,
               1,
               true,
               4.0F,
               false,
               0,
               BubbleDamageSources.projectile(this),
               this.getOwner(),
               CommonHitPropertyComponent.HitAnimation.MID,
               null,
               false,
               true,
               true
            )
         );
         this.trapBlock = null;
         if (target.isAlive()) {
            this.capture(target);
         } else {
            this.pop();
         }
      }
   }

   private void detonateBubbleTrap() {
      LivingEntity target = this.getTrappedTarget();
      if (this.getMode() == SoftAndWetBubbleEntity.Mode.CAPTURED && !this.trapDetonated && target != null && target.isAlive()) {
         this.trapDetonated = true;
         JUtils.projectileDamageLogic(
            this,
            this.level(),
            target,
            new AttackData(
               Vec3.ZERO,
               0,
               1,
               false,
               4.0F,
               false,
               0,
               BubbleDamageSources.projectile(this),
               this.getOwner(),
               CommonHitPropertyComponent.HitAnimation.MID,
               null,
               false,
               true,
               false
            )
         );
         if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY(), this.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
            this.level().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.5F, 1.4F);
         }
      }
   }

   public void captureCollect(LivingEntity target, boolean self) {
      SoftAndWetBubbleEntity.Mode var10002 = self ? SoftAndWetBubbleEntity.Mode.SELF_CAPTURE : SoftAndWetBubbleEntity.Mode.COLLECT_CAPTURE;
      int var10003;
      if (self) {
         var10003 = 2147483647;
      } else {
         float var5;
         boolean var10004;
         label19: {
            var5 = target.getBbHeight();
            if (this.getOwner() instanceof LivingEntity owner && PlunderTargets.isFriendly(target, owner)) {
               var10004 = true;
               break label19;
            }

            var10004 = false;
         }

         var10003 = PlunderRules.captureTicks(var5, var10004, this.isSupercharged());
      }

      this.beginCapture(target, var10002, var10003);
   }

   private void refreshIndefiniteCollectLifetime() {
      if (this.getKind() == BubbleKind.COLLECT && !this.thrownCapture) {
         if (this.getStoredFluid() != Fluids.EMPTY
            || this.getMode() == SoftAndWetBubbleEntity.Mode.COLLECT_CAPTURE
               && this.getTrappedEntity() instanceof LivingEntity target
               && this.getOwner() instanceof LivingEntity owner
               && PlunderTargets.isFriendly(target, owner)) {
            this.maxAge = 2147483647;
         }
      }
   }

   public void captureTnt(PrimedTnt target) {
      this.beginCapture(target, SoftAndWetBubbleEntity.Mode.COLLECT_CAPTURE, PlunderRules.captureTicks(target.getBbHeight(), false, this.isSupercharged()));
   }

   private void beginCapture(Entity target, SoftAndWetBubbleEntity.Mode mode, int duration) {
      if (!this.level().isClientSide()) {
         this.setMode(mode);
         this.maxAge = duration == 2147483647 ? duration : this.tickCount + duration;
         this.trappedEntityId = target.getId();
         this.entityData.set(CAPTURED_ENTITY_ID, this.trappedEntityId);
         this.trappedEntityUuid = target.getUUID();
         if (this.isCollectCapture()) {
            ACTIVE_CAPTURES.put(target.getUUID(), this);
         }

         this.captureAnchor = target.position().add(0.0, (double)target.getBbHeight() * 0.5, 0.0);
         this.captureDestination = this.captureAnchor.add(0.0, mode == SoftAndWetBubbleEntity.Mode.CAPTURED ? 2.0 : 1.0, 0.0);
         this.setPos(this.captureAnchor.x, this.captureAnchor.y, this.captureAnchor.z);
         this.setDeltaMovement(Vec3.ZERO);
         this.setNoPhysics(true);
         this.wasCrouching = target.isShiftKeyDown();
         float minimumDiameter = mode == SoftAndWetBubbleEntity.Mode.CAPTURED ? 2.0F : 0.9375F;
         this.entityData.set(CAPTURE_DIAMETER, Math.max(minimumDiameter, Math.max(target.getBbHeight(), target.getBbWidth()) * 1.3F));
         if (target instanceof LivingEntity living) {
            JUtils.cancelMoves(living);
            living.stopUsingItem();
            JCraft.stun(living, mode == SoftAndWetBubbleEntity.Mode.CAPTURED ? 60 : 3, StunType.UNBURSTABLE.ordinal(), this.getOwner());
            applyJcraftEffect(living, mode == SoftAndWetBubbleEntity.Mode.CAPTURED ? 60 : 3, "standless");
            JComponentPlatformUtils.getGrab(living).startGrab(this, duration, 0.0, (double)(-target.getBbHeight()) * 0.5);
         }

         target.setDeltaMovement(Vec3.ZERO);
         target.hurtMarked = true;
      }
   }

   public float getCaptureDiameter() {
      return (Float)this.entityData.get(CAPTURE_DIAMETER);
   }

   private void tickCaptured() {
      if (!this.level().isClientSide()) {
         Entity target = this.getTrappedEntity();
         if (target != null && target.isAlive()) {
            this.faceDirection(target.getLookAngle());
            if (this.thrownCapture) {
               this.captureAnchor = this.position();
            } else if (this.commandTarget != null) {
               this.captureAnchor = approach(this.captureAnchor, this.commandTarget, 0.375);
               this.commandedPosition = true;
               if (this.captureAnchor.distanceToSqr(this.commandTarget) < 0.01) {
                  this.commandTarget = null;
               }
            } else if (!this.commandedPosition && this.captureDestination != null) {
               this.captureAnchor = approach(this.captureAnchor, this.captureDestination, 0.05);
            }

            this.setPos(this.captureAnchor.x, this.captureAnchor.y, this.captureAnchor.z);
            this.updateExpandedHitbox();
            if (target instanceof PrimedTnt tnt) {
               ACTIVE_CAPTURES.put(tnt.getUUID(), this);
               Vec3 position = this.captureAnchor.subtract(0.0, (double)tnt.getBbHeight() * 0.5, 0.0);
               tnt.setPos(position.x, position.y, position.z);
               tnt.setDeltaMovement(Vec3.ZERO);
            } else if (target instanceof LivingEntity living) {
               if (this.isCollectCapture()) {
                  SoftAndWetBubbleEntity existing = ACTIVE_CAPTURES.get(living.getUUID());
                  if (existing != null && existing != this && existing.isAlive()) {
                     this.pop();
                     return;
                  }

                  ACTIVE_CAPTURES.put(living.getUUID(), this);
                  CommonGrabComponent grab = JComponentPlatformUtils.getGrab(living);
                  if (grab.getAttacker() != this) {
                     grab.startGrab(
                        this, this.maxAge == 2147483647 ? this.maxAge : Math.max(1, this.maxAge - this.tickCount), 0.0, (double)(-living.getBbHeight()) * 0.5
                     );
                  }

                  Optional<MobEffect> dazed = BuiltInRegistries.MOB_EFFECT.getOptional(new ResourceLocation("jcraft", "dazed"));
                  dazed.ifPresent(effect -> {
                     MobEffectInstance current = living.getEffect(effect);
                     if (current != null && current.getAmplifier() == StunType.LAUNCH.ordinal()) {
                        living.removeEffect(effect);
                     }
                  });
                  JCraft.stun(living, 3, StunType.UNBURSTABLE.ordinal(), this.getOwner());
                  applyJcraftEffect(living, 3, "standless");
                  boolean crouching = living.isShiftKeyDown();
                  if (this.getMode() == SoftAndWetBubbleEntity.Mode.SELF_CAPTURE && crouching && !this.wasCrouching) {
                     this.pop();
                  }

                  this.wasCrouching = crouching;
               } else if (JComponentPlatformUtils.getGrab(living).getAttacker() != this) {
                  this.pop();
               }
            } else {
               this.pop();
            }
         } else {
            this.pop();
         }
      }
   }

   @Nullable
   private LivingEntity getTrappedTarget() {
      return this.getTrappedEntity() instanceof LivingEntity living ? living : null;
   }

   @Nullable
   private Entity getTrappedEntity() {
      Entity entity = this.level().getEntity(this.level().isClientSide() ? (Integer)this.entityData.get(CAPTURED_ENTITY_ID) : this.trappedEntityId);
      if (this.trappedEntityUuid != null
         && (entity == null || !this.trappedEntityUuid.equals(entity.getUUID()))
         && this.level() instanceof ServerLevel server) {
         entity = server.getEntity(this.trappedEntityUuid);
         if (entity != null) {
            this.trappedEntityId = entity.getId();
            this.entityData.set(CAPTURED_ENTITY_ID, this.trappedEntityId);
         }
      }

      return entity;
   }

   @Nullable
   public Entity getCapturedEntity() {
      return this.isCaptureBubble() ? this.getTrappedEntity() : null;
   }

   public boolean isCaptureBubble() {
      return this.getMode() == SoftAndWetBubbleEntity.Mode.CAPTURED || this.isCollectCapture();
   }

   private boolean isCollectCapture() {
      return this.getMode() == SoftAndWetBubbleEntity.Mode.COLLECT_CAPTURE || this.getMode() == SoftAndWetBubbleEntity.Mode.SELF_CAPTURE;
   }

   public boolean isItemBubble() {
      return this.getMode() == SoftAndWetBubbleEntity.Mode.ITEM_RETURN || this.getMode() == SoftAndWetBubbleEntity.Mode.ITEM_HOVER;
   }

   public static boolean isCollectCaptured(Entity target) {
      return collectBubbleFor(target) != null;
   }

   @Nullable
   private static SoftAndWetBubbleEntity collectBubbleFor(Entity target) {
      if (target instanceof LivingEntity living
         && JComponentPlatformUtils.getGrab(living).getAttacker() instanceof SoftAndWetBubbleEntity bubble
         && bubble.isAlive()
         && bubble.isCollectCapture()) {
         return bubble;
      }

      if (target.level().isClientSide()) {
         return (SoftAndWetBubbleEntity)target.level()
            .getEntitiesOfClass(
               SoftAndWetBubbleEntity.class,
               target.getBoundingBox().inflate(4.0),
               bubblex -> bubblex.isCollectCapture() && !bubblex.isRemoved() && (Integer)bubblex.entityData.get(CAPTURED_ENTITY_ID) == target.getId()
            )
            .stream()
            .findFirst()
            .orElse(null);
      } else {
         SoftAndWetBubbleEntity bubble = ACTIVE_CAPTURES.get(target.getUUID());
         return bubble != null && bubble.isAlive() && bubble.level() == target.level() ? bubble : null;
      }
   }

   public static boolean releaseSelfBubble(LivingEntity target) {
      SoftAndWetBubbleEntity bubble = collectBubbleFor(target);
      if (bubble != null && bubble.getMode() == SoftAndWetBubbleEntity.Mode.SELF_CAPTURE && bubble.getOwner() == target) {
         bubble.pop();
         return true;
      } else {
         return false;
      }
   }

   public static void punchCollectShell(ServerPlayer player) {
      SoftAndWetBubbleEntity bubble = collectBubbleFor(player);
      if (bubble != null && !player.isSpectator() && player.isAlive() && bubble.getTrappedEntity() == player) {
         long now = player.level().getGameTime();
         if (bubble.lastEscapeHitTick != now) {
            float damage = PlunderRules.escapePunchDamage(
               player.getAttributeValue(Attributes.ATTACK_DAMAGE), EnchantmentHelper.getDamageBonus(player.getMainHandItem(), MobType.UNDEFINED), player.getAttackStrengthScale(0.5F)
            );
            if (!(damage <= 0.0F)) {
               bubble.lastEscapeHitTick = now;
               player.resetAttackStrengthTicker();
               bubble.hurt(player.level().damageSources().playerAttack(player), damage);
            }
         }
      }
   }

   public static boolean absorbCapturedDamage(LivingEntity target, DamageSource source, float amount) {
      Long releasedAt = RELEASE_PROTECTION.get(target);
      if (releasedAt != null && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
         if (releasedAt == target.level().getGameTime()) {
            return true;
         }

         RELEASE_PROTECTION.remove(target);
      }

      SoftAndWetBubbleEntity bubble = collectBubbleFor(target);
      if (bubble != null) {
         if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            bubble.pop();
            return false;
         } else {
            bubble.hurt(source, amount);
            return true;
         }
      } else {
         return false;
      }
   }

   public boolean isPickable() {
      return this.getMode() == SoftAndWetBubbleEntity.Mode.CAPTURED || this.isCollectCapture() || this.isItemBubble();
   }

   public boolean fireImmune() {
      return this.getKind() == BubbleKind.COLLECT || super.fireImmune();
   }

   public boolean isInvulnerableTo(@NotNull DamageSource source) {
      return this.getKind() == BubbleKind.COLLECT && source.is(DamageTypeTags.IS_FIRE) || super.isInvulnerableTo(source);
   }

   public boolean hurt(@NotNull DamageSource source, float amount) {
      if (!this.isInvulnerableTo(source)
         && Float.isFinite(amount)
         && !(amount <= 0.0F)
         && (this.getMode() == SoftAndWetBubbleEntity.Mode.CAPTURED || this.isCollectCapture() || this.isItemBubble())
         && !this.isRemoved()) {
         if (!this.level().isClientSide()) {
            this.remainingHealth = PlunderRules.healthAfterDamage(this.remainingHealth, amount);
            if (this.getMode() == SoftAndWetBubbleEntity.Mode.CAPTURED
               || PlunderRules.collectShellBreaks(
                  this.getMode() == SoftAndWetBubbleEntity.Mode.SELF_CAPTURE || this.getTrappedEntity() instanceof Player, this.remainingHealth
               )) {
               this.pop();
            }
         }

         return true;
      } else {
         return false;
      }
   }

   public void remove(@NotNull RemovalReason reason) {
      LivingEntity living = this.getTrappedTarget();
      if (!this.level().isClientSide() && living != null) {
         CommonGrabComponent grab = JComponentPlatformUtils.getGrab(living);
         boolean ownsGrab = grab.getAttacker() == this || grab.getAttacker() == null;
         if (this.isCollectCapture() && ownsGrab && reason.shouldDestroy()) {
            RELEASE_PROTECTION.put(living, this.level().getGameTime());
         }

         if (grab.getAttacker() == this) {
            grab.endGrab();
         }

         if (this.isCaptureBubble() && ownsGrab) {
            int remaining = this.isCollectCapture() ? 3 : Math.min(60, Math.max(1, this.maxAge - this.tickCount)) + 2;
            clearCaptureEffect(living, "standless", remaining);
            Optional<MobEffect> dazed = BuiltInRegistries.MOB_EFFECT.getOptional(new ResourceLocation("jcraft", "dazed"));
            dazed.ifPresent(effect -> {
               MobEffectInstance current = living.getEffect(effect);
               if (current != null && current.getDuration() <= remaining && current.getAmplifier() == StunType.UNBURSTABLE.ordinal()) {
                  living.removeEffect(effect);
               }
            });
         }

         if (ownsGrab) {
            SoftAndWetEffectTracker.protectUntilLanding(living);
         }
      }

      if (this.trappedEntityUuid != null) {
         ACTIVE_CAPTURES.remove(this.trappedEntityUuid, this);
      }

      if (!this.level().isClientSide() && reason.shouldDestroy() && this.isItemBubble() && !this.storedItem.isEmpty()) {
         ItemEntity dropped = new ItemEntity(this.level(), this.getX(), this.getY(), this.getZ(), this.storedItem.copy());
         dropped.setNoPickUpDelay();
         this.level().addFreshEntity(dropped);
         this.setStoredItem(ItemStack.EMPTY);
      }

      if (!this.level().isClientSide() && reason.shouldDestroy() && this.getStoredFluid() != Fluids.EMPTY) {
         PlunderFluids.release(this);
      }

      super.remove(reason);
   }

   public void playerTouch(@NotNull Player player) {
   }

   @NotNull
   public InteractionResult interact(@NotNull Player player, @NotNull InteractionHand hand) {
      if (this.isItemBubble()) {
         if (!this.level().isClientSide()) {
            if (this.getStoredFluid() != Fluids.EMPTY) {
               this.pop();
            } else {
               this.deliverStoredItem(player);
            }
         }

         return InteractionResult.sidedSuccess(this.level().isClientSide());
      } else {
         return super.interact(player, hand);
      }
   }

   protected boolean canHitEntity(@NotNull Entity entity) {
      return this.isValidTarget(entity);
   }

   protected void onHitEntity(@NotNull EntityHitResult result) {
      Entity entity = result.getEntity();
      if (!this.level().isClientSide() && this.isValidTarget(entity)) {
         if (this.thrownCapture) {
            this.releaseThrownCapture();
         } else if (this.getMode() == SoftAndWetBubbleEntity.Mode.GO_BEYOND && LoveTrainCompat.isLoveTrainBeam(entity)) {
            LoveTrainCompat.breakBeams(entity);
            this.pop();
         } else if (this.getMode() == SoftAndWetBubbleEntity.Mode.EXPLOSIVE) {
            if (entity instanceof SoftAndWetBubbleEntity bubble) {
               bubble.pop();
            }

            this.explodeAndDiscard();
         } else {
            if (entity instanceof PrimedTnt tnt
               && (this.getMode() == SoftAndWetBubbleEntity.Mode.PLUNDER || this.getMode() == SoftAndWetBubbleEntity.Mode.GUIDED)) {
               this.applyPlunderTnt(tnt);
               return;
            }

            if ((this.getMode() == SoftAndWetBubbleEntity.Mode.PLUNDER || this.getMode() == SoftAndWetBubbleEntity.Mode.GUIDED)
               && this.getKind() == BubbleKind.COLLECT
               && entity instanceof ItemEntity item) {
               if (this.getOwner() instanceof LivingEntity owner) {
                  HeldCollectBubbleEntity held = new HeldCollectBubbleEntity(this.level(), owner);
                  held.setGoBeyondOrigin(this.isGoBeyondBubble());
                  held.setSupercharged(this.isSupercharged());
                  held.setPos(this.getX(), this.getY(), this.getZ());
                  held.setStoredItem(item.getItem());
                  if (this.level().addFreshEntity(held)) {
                     item.discard();
                     this.discard();
                  }
               }

               return;
            }

            switch (this.getMode()) {
               case EXPLOSIVE:
                  this.explodeAndDiscard();
                  break;
               case PLUNDER_VISUAL:
                  this.pop();
                  break;
               case GUIDED:
               case PLUNDER:
                  this.applyPlunder(entity, result.getLocation());
                  break;
               case GO_BEYOND:
                  this.damageEntity(entity, 6.0F, 40, true);
                  LivingEntity living = BubbleTargets.livingTarget(entity);
                  if (living != null) {
                     this.applyGoBeyondEffects(living);
                  }

                  this.pop();
                  break;
               default:
                  this.applyContentOrKind(entity, false);
                  this.pop();
            }
         }
      }
   }

   private void applyPlunder(Entity victim, Vec3 hit) {
      LivingEntity living = BubbleTargets.livingTarget(victim);
      if (living == null) {
         this.applyNonLivingPlunder(victim, hit);
      } else {
         LivingEntity target = JUtils.getUserIfStand(living);
         if (this.getKind() == BubbleKind.COLLECT && this.isBlockedBy(target)) {
            this.pop();
         } else {
            boolean lower = PlunderTargets.isMount(target) || PlunderRules.isLowerHalf(hit.y, victim.getY(), victim.getBbHeight());
            switch (this.getKind()) {
               case UTILITY:
                  if (lower) {
                     launchSafely(target, this.isSupercharged());
                  } else {
                     SoftAndWetEffectTracker.protectUntilLanding(target);
                     Vec3 direction = this.getDeltaMovement().multiply(1.0, 0.0, 1.0).normalize();
                     double speed = PlunderRules.horizontalLaunchSpeed(this.isSupercharged());
                     target.setDeltaMovement(direction.x * speed, 0.12, direction.z * speed);
                     target.hurtMarked = true;
                  }
                  break;
               case REMOVE:
                  if (lower) {
                     SoftAndWetEffectTracker.removeFriction(
                        target,
                        PlunderRules.frictionTicks(
                           target == this.getOwner() || PlunderTargets.isMount(target),
                           this.isSupercharged(),
                           target != this.getOwner()
                              && (
                                 !(this.getOwner() instanceof LivingEntity ownerx)
                                    || !PlunderTargets.isFriendly(target, ownerx) && !target.hasPassenger(ownerx) && !target.isAlliedTo(ownerx)
                              )
                        ),
                        this.getOwner()
                     );
                  } else {
                     target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, this.isSupercharged() ? 120 : 40, 0, false, true, true));
                     if (this.getOwner() instanceof LivingEntity ownerx) {
                        Entity source = (Entity)(JUtils.getStand(ownerx) instanceof SoftAndWetStandEntity stand ? stand : ownerx);
                        PositionalSounds.play(source, this.isGoBeyondBubble() ? SoftAndWetRegistries.GB_PLUNDER_VISION : SoftAndWetRegistries.PLUNDER_VISION);
                     }
                  }
                  break;
               case COLLECT:
                  if (this.getOwner() instanceof LivingEntity owner) {
                     HeldCollectBubbleEntity held = new HeldCollectBubbleEntity(this.level(), owner);
                     held.setGoBeyondOrigin(this.isGoBeyondBubble());
                     held.setSupercharged(this.isSupercharged());
                     held.setPos(this.getX(), this.getY(), this.getZ());
                     if (this.level().addFreshEntity(held)) {
                        held.captureCollect(target, false);
                        this.discard();
                     }
                  }

                  return;
               case WEAPONIZED:
                  this.applyContentOrKind(victim, this.getMode() == SoftAndWetBubbleEntity.Mode.GUIDED);
            }

            this.pop();
         }
      }
   }

   private void applyNonLivingPlunder(Entity target, Vec3 hit) {
      if (this.getKind() == BubbleKind.UTILITY) {
         Vec3 motion = target.getDeltaMovement();
         if (PlunderRules.isLowerHalf(hit.y, target.getY(), target.getBbHeight())) {
            target.setDeltaMovement(motion.x, PlunderRules.launchSpeed(this.isSupercharged(), 0.04), motion.z);
         } else {
            Vec3 direction = this.getDeltaMovement().multiply(1.0, 0.0, 1.0).normalize();
            double speed = PlunderRules.horizontalLaunchSpeed(this.isSupercharged());
            target.setDeltaMovement(direction.x * speed, 0.12, direction.z * speed);
         }

         target.hurtMarked = true;
      } else if (this.getKind() == BubbleKind.WEAPONIZED) {
         this.applyContentOrKind(target, this.getMode() == SoftAndWetBubbleEntity.Mode.GUIDED);
      }

      this.pop();
   }

   private void applyPlunderTnt(PrimedTnt target) {
      switch (this.getKind()) {
         case UTILITY: {
            Vec3 motion = target.getDeltaMovement();
            target.setDeltaMovement(motion.x, PlunderRules.launchSpeed(this.isSupercharged(), 0.04), motion.z);
            target.hurtMarked = true;
            break;
         }
         case REMOVE: {
            ((PlunderedTnt)target).saw$removeFriction(PlunderRules.frictionTicks(false, this.isSupercharged()));
            ((FrictionlessSource)target).saw$setFrictionSource(this.getOwner() == null ? null : this.getOwner().getUUID());
            Vec3 direction = this.getDeltaMovement().multiply(1.0, 0.0, 1.0).normalize();
            if (direction.lengthSqr() < 1.0E-4) {
               direction = new Vec3(0.0, 0.0, 1.0);
            }

            Vec3 motion = target.getDeltaMovement();
            target.setDeltaMovement(direction.x * 0.35, motion.y, direction.z * 0.35);
            target.hurtMarked = true;
            break;
         }
         case COLLECT:
            if (this.getOwner() instanceof LivingEntity owner) {
               HeldCollectBubbleEntity held = new HeldCollectBubbleEntity(this.level(), owner);
               held.setSupercharged(this.isSupercharged());
               held.setGoBeyondOrigin(this.isGoBeyondBubble());
               held.setPos(this.getX(), this.getY(), this.getZ());
               if (this.level().addFreshEntity(held)) {
                  held.captureTnt(target);
                  this.discard();
               }
            }

            return;
         case WEAPONIZED:
      }

      this.pop();
   }

   public static void launchSafely(LivingEntity target) {
      launchSafely(target, false);
   }

   public static void launchSafely(LivingEntity target, boolean ultimate) {
      SoftAndWetEffectTracker.protectUntilLanding(target);
      Vec3 motion = target.getDeltaMovement();
      target.setDeltaMovement(motion.x, PlunderRules.launchSpeed(ultimate), motion.z);
      target.hurtMarked = true;
   }

   public static void applyUtilityRecoil(LivingEntity user, boolean ultimate) {
      if (user.onGround()) {
         launchSafely(user, ultimate);
      } else {
         SoftAndWetEffectTracker.protectUntilLanding(user);
         user.setDeltaMovement(ProjectileAim.utilityRecoil(user.getDeltaMovement(), user.getLookAngle(), ultimate));
         user.hurtMarked = true;
      }
   }

   public void markSelfUtilityApplied() {
      this.selfUtilityApplied = true;
   }

   private void tickCollectedItem() {
      if (!this.level().isClientSide()) {
         if (!(this.getOwner() instanceof LivingEntity owner) || !owner.isAlive()) {
            this.pop();
            return;
         }

         if (this.commandTarget != null) {
            Vec3 next = approach(this.position(), this.commandTarget, 0.275);
            this.setPos(next.x, next.y, next.z);
            this.commandedPosition = true;
            if (next.distanceToSqr(this.commandTarget) < 0.01) {
               this.commandTarget = null;
            }

            this.setMode(SoftAndWetBubbleEntity.Mode.ITEM_HOVER);
            this.maxAge = 2147483647;
         } else if (this.getMode() == SoftAndWetBubbleEntity.Mode.ITEM_HOVER) {
            if (!this.commandedPosition) {
               this.tickOrbit();
            }
         } else {
            this.updateSideSlot(owner);
            Vec3 destination = this.getSideHoldPosition(1.0F);
            Vec3 difference = destination.subtract(this.position());
            if (difference.lengthSqr() <= 0.07562500000000001) {
               this.setPos(destination.x, destination.y, destination.z);
               this.setMode(SoftAndWetBubbleEntity.Mode.ITEM_HOVER);
               this.maxAge = 2147483647;
            } else {
               Vec3 motion = difference.normalize().scale(Math.min(0.275, difference.length()));
               this.setPos(this.getX() + motion.x, this.getY() + motion.y, this.getZ() + motion.z);
            }
         }
      }
   }

   private static Vec3 approach(Vec3 from, Vec3 to, double speed) {
      Vec3 difference = to.subtract(from);
      return difference.lengthSqr() <= speed * speed ? to : from.add(difference.normalize().scale(speed));
   }

   private boolean isBlockedBy(LivingEntity target) {
      if (!target.isBlocking() && !JUtils.isBlocking(target)) {
         return false;
      } else {
         Vec3 facing = target.getLookAngle().multiply(1.0, 0.0, 1.0).normalize();
         Vec3 incoming = this.getDeltaMovement().multiply(-1.0, 0.0, -1.0).normalize();
         return facing.dot(incoming) > 0.0;
      }
   }

   private static void clearCaptureEffect(LivingEntity target, String path, int remaining) {
      BuiltInRegistries.MOB_EFFECT.getOptional(new ResourceLocation("jcraft", path)).ifPresent(effect -> {
         MobEffectInstance current = target.getEffect(effect);
         if (current != null && current.getDuration() <= remaining && current.getAmplifier() == 0) {
            target.removeEffect(effect);
         }
      });
   }

   private void applyGoBeyondEffects(LivingEntity victim) {
      if (!this.level().isClientSide()) {
         LivingEntity target = JUtils.getUserIfStand(victim);
         applyJcraftEffect(target, 60, "out_of_body", "outofbody");
         applyJcraftEffect(target, 40, "dazed", "dazed_effect");
         applyJcraftEffect(target, 200, "standless");
      }
   }

   private static void applyJcraftEffect(LivingEntity target, int duration, String... paths) {
      for (String path : paths) {
         Optional<MobEffect> effect = BuiltInRegistries.MOB_EFFECT.getOptional(new ResourceLocation("jcraft", path));
         if (effect.isPresent()) {
            target.addEffect(new MobEffectInstance(effect.get(), duration, 0, false, true, true));
            return;
         }
      }
   }

   protected void onHitBlock(@NotNull BlockHitResult result) {
      if (!this.level().isClientSide()) {
         if (this.thrownCapture) {
            this.releaseThrownCapture();
         } else if (this.getKind() != BubbleKind.COLLECT || !PlunderFluids.collect(this, result.getBlockPos())) {
            if (this.getKind() == BubbleKind.UTILITY
               && (this.getMode() == SoftAndWetBubbleEntity.Mode.PLUNDER || this.getMode() == SoftAndWetBubbleEntity.Mode.GUIDED)
               && this.getOwner() instanceof ServerPlayer player
               && PlunderBlockInteractions.activate(player, this.level(), result)) {
               this.pop();
            } else {
               if (this.getKind() == BubbleKind.WEAPONIZED
                  && this.getMode() != SoftAndWetBubbleEntity.Mode.EXPLOSIVE
                  && this.getMode() != SoftAndWetBubbleEntity.Mode.TRAP
                  && this.level().getGameRules().getBoolean(JCraft.STAND_GRIEFING)
                  && this.getOwner() instanceof LivingEntity owner) {
                  BlockPos pos = result.getBlockPos();
                  if (AbstractMove.mayBreak(this.level(), owner, pos, state -> state.getDestroySpeed(this.level(), pos) >= 0.0F)) {
                     float strength = SoftAndWetStandEntity.LIGHT.getDamage() / 2.5F * JServerConfig.BLOCK_BREAKAGE_MULTIPLIER.getValue();
                     float damage = PlunderRules.weaponizedBlockDamage(JBlockBreaker.calcBreakage(this.level(), pos, strength));
                     if (damage > 0.0F) {
                        JBlockBreaker.setBreakState(this.level(), owner, pos, damage, this.position());
                     }
                  }
               }

               if ((this.getMode() == SoftAndWetBubbleEntity.Mode.PLUNDER || this.getMode() == SoftAndWetBubbleEntity.Mode.GUIDED)
                  && this.getOwner() instanceof LivingEntity ownerx
                  && result.getLocation().subtract(ownerx.position()).horizontalDistanceSqr() < 1.0
                  && Math.abs(result.getLocation().y - ownerx.getY()) < 1.0) {
                  if (this.getKind() == BubbleKind.UTILITY && !this.selfUtilityApplied) {
                     ownerx.clearFire();
                     launchSafely(ownerx, this.isSupercharged());
                  } else if (this.getKind() == BubbleKind.REMOVE) {
                     ownerx.clearFire();
                     SoftAndWetEffectTracker.removeFriction(ownerx, PlunderRules.frictionTicks(true, this.isSupercharged()), ownerx);
                  } else if (this.getKind() == BubbleKind.COLLECT) {
                     HeldCollectBubbleEntity held = new HeldCollectBubbleEntity(this.level(), ownerx);
                     held.setGoBeyondOrigin(this.isGoBeyondBubble());
                     held.setSupercharged(this.isSupercharged());
                     if (this.level().addFreshEntity(held)) {
                        held.captureCollect(ownerx, true);
                        this.discard();
                     }

                     return;
                  }
               }

               if (this.getMode() == SoftAndWetBubbleEntity.Mode.EXPLOSIVE) {
                  this.explodeAndDiscard();
               } else {
                  this.pop();
               }
            }
         }
      }
   }

   private void applyContentOrKind(Entity target, boolean unblockable) {
      LivingEntity living = BubbleTargets.livingTarget(target);
      if (this.storedFire) {
         (living == null ? target : living).setSecondsOnFire(5);
      }

      if (this.storedEffect != null && living != null) {
         living.addEffect(new MobEffectInstance(this.storedEffect));
      }

      if (!this.storedItem.isEmpty()) {
         if (this.getOwner() instanceof LivingEntity owner && !this.level().isClientSide()) {
            ItemStack ammo = this.storedItem.copy();
            CollectedProjectileLauncher.launch(owner, ammo, this.position(), CollectedProjectileLauncher.aimPoint(owner));
         }
      } else if (this.getKind() == BubbleKind.WEAPONIZED) {
         this.damageEntity(target, 4.0F, 10, unblockable);
      }
   }

   private void damageEntity(Entity target, float damage, int stunTicks, boolean unblockable) {
      if (target instanceof LivingEntity living) {
         this.damageTarget(living, damage, stunTicks, unblockable);
      } else if (!this.level().isClientSide()) {
         DamageSource source = BubbleDamageSources.projectile(this);
         boolean hit = target.hurt(source, damage);
         LivingEntity living = BubbleTargets.livingTarget(target);
         if (hit && living != null && this.getOwner() instanceof LivingEntity owner) {
            owner.setLastHurtMob(living);
         }
      }
   }

   private void damageTarget(LivingEntity victim, float damage, int stunTicks, boolean unblockable) {
      if (!this.level().isClientSide()) {
         Entity owner = this.getOwner();
         LivingEntity target = JUtils.getUserIfStand(victim);
         Vec3 knockback = this.getDeltaMovement().lengthSqr() > 1.0E-4
            ? this.getDeltaMovement().normalize().scale(0.6)
            : this.position().subtract(victim.position()).normalize().scale(0.4);
         DamageSource source = BubbleDamageSources.projectile(this);
         JUtils.projectileDamageLogic(
            this,
            this.level(),
            target,
            new AttackData(
               knockback, stunTicks, 1, false, damage, true, 6, source, owner, CommonHitPropertyComponent.HitAnimation.MID, null, false, unblockable, true
            )
         );
         if (owner instanceof LivingEntity livingOwner) {
            livingOwner.setLastHurtMob(target);
         }
      }
   }

   private boolean isValidTarget(Entity target) {
      return !this.thrownCapture
            || target != this.getTrappedEntity() && (!(target instanceof LivingEntity living) || JUtils.getUserIfStand(living) != this.getTrappedEntity())
         ? this.getMode() == SoftAndWetBubbleEntity.Mode.GO_BEYOND && target != this && LoveTrainCompat.isLoveTrainBeam(target)
            || BubbleTargets.canCollide(target, this, this.getOwner(), this.getMode() == SoftAndWetBubbleEntity.Mode.EXPLOSIVE)
         : false;
   }

   public boolean isWeaponizedProjectile() {
      return this.getKind() == BubbleKind.WEAPONIZED && this.getMode() != SoftAndWetBubbleEntity.Mode.TRAP;
   }

   public void setBarricadeId(UUID id) {
      this.barricadeId = id;
      this.barricadeExpiresAt = this.level().getGameTime() + 200L;
   }

   public float limitBarricadeDamage(LivingEntity target, float damage) {
      if (this.getMode() == SoftAndWetBubbleEntity.Mode.TRAP && target instanceof Player player && this.level() instanceof ServerLevel server) {
         if (this.barricadeId == null) {
            this.barricadeId = this.getUUID();
         }

         return BarricadeDamageLedger.limit(server, this.barricadeId, player, damage);
      }

      return damage;
   }

   public boolean damageExplosionTarget(Entity target) {
      if (!this.isValidTarget(target)) {
         return false;
      } else {
         this.damageEntity(target, this.isUltimateWeaponized() ? 7.0F : 2.0F, this.getMode() == SoftAndWetBubbleEntity.Mode.TRAP ? 8 : 10, false);
         return true;
      }
   }

   public static void launchCollectedItems(LivingEntity owner) {
      if (!owner.level().isClientSide() && !isCollectCaptured(owner) && !owner.isSpectator()) {
         List<SoftAndWetBubbleEntity> bubbles = owner.level()
            .getEntitiesOfClass(
               SoftAndWetBubbleEntity.class,
               owner.getBoundingBox().inflate(128.0),
               bubblex -> bubblex.isAlive()
                     && bubblex.getKind() == BubbleKind.COLLECT
                     && bubblex.isOwnedBy(owner)
                     && (
                        !bubblex.storedItem.isEmpty()
                           || bubblex.isCollectCapture()
                              && !bubblex.thrownCapture
                              && bubblex.getTrappedEntity() instanceof LivingEntity
                              && bubblex.getTrappedEntity() != owner
                     )
            );
         Vec3 aim = CollectedProjectileLauncher.aimPoint(owner);

         for (SoftAndWetBubbleEntity bubble : bubbles) {
            if (bubble.isCollectCapture()) {
               bubble.throwCapturedEntity(aim);
            } else {
               ItemStack ammo = bubble.storedItem.copyWithCount(1);
               int count = bubble.storedItem.getCount();

               for (int i = 0; i < count; i++) {
                  CollectedProjectileLauncher.launch(owner, ammo.copy(), bubble.position(), aim);
               }

               bubble.setStoredItem(ItemStack.EMPTY);
               bubble.pop();
            }
         }
      }
   }

   private void throwCapturedEntity(Vec3 aim) {
      this.thrownCapture = true;
      this.commandTarget = null;
      this.captureDestination = null;
      this.commandedPosition = true;
      this.entityData.set(COMMANDED_POSITION, true);
      this.maxAge = Math.min(this.maxAge, this.tickCount + 100);
      this.setDeltaMovement(aim.subtract(this.position()).normalize().scale(1.25));
      this.hurtMarked = true;
   }

   private void releaseThrownCapture() {
      Entity target = this.getTrappedEntity();
      Vec3 motion = this.getDeltaMovement();
      this.pop();
      if (target != null && target.isAlive()) {
         target.setDeltaMovement(motion);
         target.hurtMarked = true;
      }
   }

   public void commandTo(Vec3 target) {
      this.entityData.set(COMMANDED_POSITION, true);
      if (this.getKind() == BubbleKind.COLLECT) {
         this.commandTarget = target;
         this.commandedPosition = true;
         if (!this.isItemBubble() && !this.isCollectCapture()) {
            this.setMode(SoftAndWetBubbleEntity.Mode.ORBIT);
            this.maxAge = 2147483647;
         }
      } else if (this.getMode() == SoftAndWetBubbleEntity.Mode.ORBIT) {
         this.commandTarget = target;
         this.setMode(SoftAndWetBubbleEntity.Mode.SHOT);
         this.maxAge = Math.max(this.maxAge, this.tickCount + 80);
      }
   }

   public void setStoredItem(ItemStack item) {
      this.storedItem = item.copy();
      this.updateHasContent();
   }

   public ItemStack getStoredItem() {
      return this.level().isClientSide() ? (ItemStack)this.entityData.get(STORED_ITEM) : this.storedItem;
   }

   public void setStoredEffect(@Nullable MobEffectInstance effect) {
      this.storedEffect = effect == null ? null : new MobEffectInstance(effect);
      this.updateHasContent();
   }

   public void setStoredFire(boolean storedFire) {
      this.storedFire = storedFire;
      this.updateHasContent();
   }

   public boolean hasContent() {
      return (Boolean)this.entityData.get(HAS_CONTENT);
   }

   public void copyStoredContentFrom(SoftAndWetBubbleEntity other) {
      this.setStoredItem(other.storedItem);
      this.setStoredEffect(other.storedEffect);
      this.setStoredFire(other.storedFire);
   }

   private void updateHasContent() {
      this.entityData
         .set(HAS_CONTENT, this.storedFire || this.storedEffect != null || !this.storedItem.isEmpty() || this.getStoredFluid() != Fluids.EMPTY);
      this.entityData.set(STORED_ITEM, this.storedItem.copy());
   }

   private void deliverStoredItem(Player player) {
      if (!this.level().isClientSide() && !this.storedItem.isEmpty() && !(player.distanceToSqr(this) > 16.0)) {
         ItemStack remainder = this.storedItem.copy();
         if (player.getMainHandItem().isEmpty()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, remainder);
            remainder = ItemStack.EMPTY;
         }

         player.getInventory().add(remainder);
         this.setStoredItem(remainder);
         if (remainder.isEmpty()) {
            this.setStoredItem(ItemStack.EMPTY);
            this.updateHasContent();
            this.pop();
         }
      }
   }

   public BubbleKind getKind() {
      return BubbleKind.byId((Integer)this.entityData.get(KIND));
   }

   public void setKind(BubbleKind kind) {
      this.entityData.set(KIND, kind.ordinal());
   }

   public SoftAndWetBubbleEntity.Mode getMode() {
      return SoftAndWetBubbleEntity.Mode.byId((Integer)this.entityData.get(MODE));
   }

   public void setMode(SoftAndWetBubbleEntity.Mode mode) {
      this.entityData.set(MODE, mode.ordinal());
   }

   public void setMaxAge(int maxAge) {
      this.maxAge = maxAge;
   }

   public void setGoBeyondOrigin(boolean goBeyond) {
      this.entityData.set(GO_BEYOND_FORM, goBeyond);
   }

   public void setSupercharged(boolean supercharged) {
      this.entityData.set(SUPERCHARGED, supercharged);
   }

   public net.minecraft.world.level.material.Fluid getStoredFluid() {
      ResourceLocation id = ResourceLocation.tryParse((String)this.entityData.get(STORED_FLUID));
      return id == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.getOptional(id).orElse(Fluids.EMPTY);
   }

   public void setStoredFluid(net.minecraft.world.level.material.Fluid fluid) {
      this.entityData.set(STORED_FLUID, fluid == Fluids.EMPTY ? "" : BuiltInRegistries.FLUID.getKey(fluid).toString());
      this.updateHasContent();
   }

   public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps, boolean teleport) {
      if (!this.level().isClientSide() || !this.isCaptureBubble() && !this.isItemBubble() && this.getMode() != SoftAndWetBubbleEntity.Mode.ORBIT) {
         super.lerpTo(x, y, z, yaw, pitch, steps, teleport);
      } else {
         this.interpolationTarget = new Vec3(x, y, z);
         this.interpolationSteps = Math.max(3, steps);
         this.setRot(yaw, pitch);
      }
   }

   public boolean isSupercharged() {
      return (Boolean)this.entityData.get(SUPERCHARGED);
   }

   public boolean isUltimateWeaponized() {
      return this.isSupercharged() && this.getKind() == BubbleKind.WEAPONIZED && this.getMode() == SoftAndWetBubbleEntity.Mode.EXPLOSIVE;
   }

   private boolean followsOwnerAim() {
      return this.getMode() == SoftAndWetBubbleEntity.Mode.GUIDED || this.isUltimateWeaponized() && this.isGoBeyondBubble();
   }

   public void setDeltaMovement(@NotNull Vec3 deltaMovement) {
      super.setDeltaMovement(deltaMovement);
      this.rotateToward(deltaMovement, false);
   }

   public void faceDirection(Vec3 direction) {
      this.rotateToward(direction, true);
      if (this.getMode() == SoftAndWetBubbleEntity.Mode.TRAP) {
         this.entityData.set(BARRICADE_YAW, this.getYRot());
         this.entityData.set(BARRICADE_PITCH, this.getXRot());
      }
   }

   public float getModelYaw(float partialTick) {
      return this.getMode() == SoftAndWetBubbleEntity.Mode.TRAP
         ? (Float)this.entityData.get(BARRICADE_YAW)
         : Mth.rotLerp(partialTick, this.yRotO, this.getYRot());
   }

   public float getModelPitch(float partialTick) {
      return this.getMode() == SoftAndWetBubbleEntity.Mode.TRAP
         ? (Float)this.entityData.get(BARRICADE_PITCH)
         : Mth.lerp(partialTick, this.xRotO, this.getXRot());
   }

   private void rotateToward(Vec3 direction, boolean snapPrevious) {
      if (!(direction.lengthSqr() < 1.0E-4)) {
         Vec3 normalized = direction.normalize();
         double horizontal = Math.sqrt(normalized.x * normalized.x + normalized.z * normalized.z);
         this.setYRot((float)(Math.atan2(normalized.x, normalized.z) * 57.29577951308232));
         this.setXRot((float)(Math.atan2(normalized.y, horizontal) * 57.29577951308232));
         if (snapPrevious) {
            this.yRotO = this.getYRot();
            this.xRotO = this.getXRot();
         }
      }
   }

   private void updateExpandedHitbox() {
      double radius = switch (this.getMode()) {
         case EXPLOSIVE -> 0.8;
         default -> 0.55;
         case TRAP -> 0.65;
         case CAPTURED, COLLECT_CAPTURE, SELF_CAPTURE -> (double)this.getCaptureDiameter() * 0.5;
      };
      this.setBoundingBox(
         new AABB(
            this.getX() - radius,
            this.getY() - radius,
            this.getZ() - radius,
            this.getX() + radius,
            this.getY() + radius,
            this.getZ() + radius
         )
      );
   }

   private void spawnTrailParticles() {
      if (this.level() instanceof ServerLevel serverLevel && (this.getMode() != SoftAndWetBubbleEntity.Mode.ORBIT || this.tickCount % 5 == 0)) {
         double r = (double)(this.getKind().color() >> 16 & 0xFF) / 255.0;
         double g = (double)(this.getKind().color() >> 8 & 0xFF) / 255.0;
         double b = (double)(this.getKind().color() & 0xFF) / 255.0;
         serverLevel.sendParticles(ParticleTypes.BUBBLE_POP, this.getX(), this.getY(), this.getZ(), 1, r * 0.04, g * 0.04, b * 0.04, 0.0);
         return;
      }
   }

   private void explodeAndDiscard() {
      if (!this.level().isClientSide()) {
         if (this.getMode() == SoftAndWetBubbleEntity.Mode.EXPLOSIVE) {
            this.level()
               .playSound(
                  null,
                  this.getX(),
                  this.getY(),
                  this.getZ(),
                  (SoundEvent)SoftAndWetRegistries.EXPLOSIVE_BUBBLE_SOUND.get(),
                  SoundSource.PLAYERS,
                  1.0F,
                  1.0F
               );
         }

         if (this.getMode() == SoftAndWetBubbleEntity.Mode.TRAP) {
            this.level().playSound(null, this.blockPosition(), (SoundEvent)SoftAndWetRegistries.BUBBLE_BARRICADE_POP.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
         }

         if (this.isUltimateWeaponized()) {
            this.level()
               .explode(
                  this,
                  this.getX(),
                  this.getY(),
                  this.getZ(),
                  2.0F,
                  this.level().getGameRules().getBoolean(JCraft.STAND_GRIEFING) ? ExplosionInteraction.TNT : ExplosionInteraction.NONE
               );
         } else {
            this.level().explode(this, this.getX(), this.getY(), this.getZ(), 2.0F, ExplosionInteraction.NONE);
         }
      }

      this.discard();
   }

   public void pop() {
      if (!this.level().isClientSide()) {
         if (this.getMode() != SoftAndWetBubbleEntity.Mode.EXPLOSIVE) {
            RegistrySupplier<SoundEvent> sound = this.getMode() == SoftAndWetBubbleEntity.Mode.TRAP
               ? SoftAndWetRegistries.BUBBLE_BARRICADE_POP
               : (this.isGoBeyondBubble() ? SoftAndWetRegistries.GB_BUBBLE_POP : SoftAndWetRegistries.BUBBLE_POP);
            this.level().playSound(null, this.blockPosition(), (SoundEvent)sound.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
         }

         if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.BUBBLE_POP, this.getX(), this.getY(), this.getZ(), 8, 0.2, 0.2, 0.2, 0.02);
         }
      }

      this.discard();
   }

   public boolean isNoGravity() {
      return true;
   }

   public void addAdditionalSaveData(@NotNull CompoundTag tag) {
      super.addAdditionalSaveData(tag);
      tag.putInt("Kind", this.getKind().ordinal());
      tag.putInt("Mode", this.getMode().ordinal());
      if (this.barricadeId != null) {
         tag.putUUID("BarricadeId", this.barricadeId);
      }

      tag.putLong("BarricadeExpiresAt", this.barricadeExpiresAt);
      tag.putLong("TrapExpiresAt", this.trapExpiresAt);
      if (this.trapBlock != null) {
         tag.putLong("TrapBlock", this.trapBlock.asLong());
      }

      tag.putBoolean("TrapDetonated", this.trapDetonated);
      tag.putBoolean("ThrownCapture", this.thrownCapture);
      tag.putBoolean("SelfUtilityApplied", this.selfUtilityApplied);
      if (this.getMode() == SoftAndWetBubbleEntity.Mode.TRAP) {
         tag.putFloat("BarricadeYaw", (Float)this.entityData.get(BARRICADE_YAW));
         tag.putFloat("BarricadePitch", (Float)this.entityData.get(BARRICADE_PITCH));
      }

      tag.putBoolean("GoBeyondForm", (Boolean)this.entityData.get(GO_BEYOND_FORM));
      tag.putBoolean("Supercharged", this.isSupercharged());
      tag.putString("StoredFluid", (String)this.entityData.get(STORED_FLUID));
      tag.putInt("MaxAge", this.maxAge);
      tag.putInt("BubbleAge", this.tickCount);
      tag.putFloat("BubbleHealth", this.remainingHealth);
      tag.putBoolean("CommandedPosition", this.commandedPosition);
      if (this.commandTarget != null) {
         tag.put("CommandTarget", this.newDoubleList(new double[]{this.commandTarget.x, this.commandTarget.y, this.commandTarget.z}));
      }

      if (this.captureDestination != null) {
         tag.put(
            "CaptureDestination",
            this.newDoubleList(new double[]{this.captureDestination.x, this.captureDestination.y, this.captureDestination.z})
         );
      }

      if (this.trappedEntityUuid != null) {
         tag.putUUID("CapturedEntity", this.trappedEntityUuid);
      }

      tag.putFloat("CaptureDiameter", this.getCaptureDiameter());
      tag.putBoolean("StoredFire", this.storedFire);
      if (!this.storedItem.isEmpty()) {
         tag.put("StoredItem", this.storedItem.save(new CompoundTag()));
      }

      if (this.storedEffect != null) {
         tag.put("StoredEffect", this.storedEffect.save(new CompoundTag()));
      }
   }

   public void readAdditionalSaveData(@NotNull CompoundTag tag) {
      super.readAdditionalSaveData(tag);
      this.setKind(BubbleKind.byId(tag.getInt("Kind")));
      this.setMode(SoftAndWetBubbleEntity.Mode.byId(tag.getInt("Mode")));
      this.barricadeId = tag.hasUUID("BarricadeId") ? tag.getUUID("BarricadeId") : null;
      this.barricadeExpiresAt = tag.getLong("BarricadeExpiresAt");
      this.trapExpiresAt = tag.getLong("TrapExpiresAt");
      this.trapBlock = tag.contains("TrapBlock") ? BlockPos.of(tag.getLong("TrapBlock")) : null;
      this.trapDetonated = tag.getBoolean("TrapDetonated");
      this.thrownCapture = tag.getBoolean("ThrownCapture");
      this.selfUtilityApplied = tag.getBoolean("SelfUtilityApplied");
      if (this.getMode() == SoftAndWetBubbleEntity.Mode.TRAP) {
         this.entityData.set(BARRICADE_YAW, tag.contains("BarricadeYaw") ? tag.getFloat("BarricadeYaw") : this.getYRot());
         this.entityData.set(BARRICADE_PITCH, tag.contains("BarricadePitch") ? tag.getFloat("BarricadePitch") : this.getXRot());
      }

      this.entityData.set(GO_BEYOND_FORM, tag.getBoolean("GoBeyondForm"));
      this.setSupercharged(tag.getBoolean("Supercharged"));
      this.entityData.set(STORED_FLUID, tag.getString("StoredFluid"));
      if (tag.contains("MaxAge", 3)) {
         this.maxAge = tag.getInt("MaxAge");
      }

      this.tickCount = tag.getInt("BubbleAge");
      this.remainingHealth = tag.contains("BubbleHealth") ? tag.getFloat("BubbleHealth") : 10.0F;
      this.commandedPosition = tag.getBoolean("CommandedPosition");
      this.entityData.set(COMMANDED_POSITION, this.commandedPosition);
      this.commandTarget = readPosition(tag, "CommandTarget");
      this.captureDestination = readPosition(tag, "CaptureDestination");
      if (tag.hasUUID("CapturedEntity")) {
         this.trappedEntityUuid = tag.getUUID("CapturedEntity");
         this.captureAnchor = this.position();
      }

      if (tag.contains("CaptureDiameter")) {
         this.entityData.set(CAPTURE_DIAMETER, tag.getFloat("CaptureDiameter"));
      }

      this.storedFire = tag.getBoolean("StoredFire");
      this.storedItem = tag.contains("StoredItem", 10) ? ItemStack.of(tag.getCompound("StoredItem")) : ItemStack.EMPTY;
      this.storedEffect = tag.contains("StoredEffect", 10) ? MobEffectInstance.load(tag.getCompound("StoredEffect")) : null;
      this.updateHasContent();
   }

   @Nullable
   private static Vec3 readPosition(CompoundTag tag, String key) {
      ListTag coordinates = tag.getList(key, 6);
      return coordinates.size() == 3 ? new Vec3(coordinates.getDouble(0), coordinates.getDouble(1), coordinates.getDouble(2)) : null;
   }

   public static enum Mode {
      ORBIT,
      TRAP,
      SHOT,
      EXPLOSIVE,
      GUIDED,
      GO_BEYOND,
      PLUNDER_VISUAL,
      CAPTURED,
      PLUNDER,
      COLLECT_CAPTURE,
      SELF_CAPTURE,
      ITEM_RETURN,
      ITEM_HOVER,
      BLOCK_TRAP;

      public static SoftAndWetBubbleEntity.Mode byId(int id) {
         SoftAndWetBubbleEntity.Mode[] values = values();
         return id >= 0 && id < values.length ? values[id] : ORBIT;
      }
   }
}
