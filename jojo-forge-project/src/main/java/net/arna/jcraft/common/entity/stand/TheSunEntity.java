package net.arna.jcraft.common.entity.stand;

import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.Objects;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.moves.shared.NoOpMove;
import net.arna.jcraft.common.attack.moves.thesun.FireMeteorAttack;
import net.arna.jcraft.common.attack.moves.thesun.FireSunBeamAttack;
import net.arna.jcraft.common.attack.moves.thesun.MeteorShowerAttack;
import net.arna.jcraft.common.entity.damage.JDamageSources;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

public final class TheSunEntity extends StandEntity<TheSunEntity, TheSunEntity.State> {
   public static final MoveSet<TheSunEntity, TheSunEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.THE_SUN, TheSunEntity::registerMoves, TheSunEntity.class, TheSunEntity.State.class
   );
   private static final EntityDataAccessor<Boolean> PASSIVE = SynchedEntityData.defineId(TheSunEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Float> SCALE = SynchedEntityData.defineId(TheSunEntity.class, EntityDataSerializers.FLOAT);
   public float prevScale = 1.0F;
   public float curScale = 1.0F;
   public static final float MAX_SCALE = 3.0F;
   public static final float MIN_SCALE = 1.0F;
   public static final double MAX_DISTANCE = 64.0;
   public static final double AIMING_DISTANCE = 128.0;
   private int overextensionTime = 0;
   private Vec3 desiredPosition;
   public static final StandData DATA = StandData.builder()
      .idleRotation(0.0F)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.the_sun"))
            .proCount(2)
            .conCount(2)
            .freeSpace(
               Component.literal(
                  "Cannot buffer moves.\n Must stay within 64.0 blocks of the user, otherwise it loses size and disappears.\nGrace period of 1 second before heat field activates after summoning.\nHeat field applies Nausea > Weakness > Slowness > Burning as entities get closer."
               )
            )
            .skinName(Component.literal(":D"))
            .skinName(Component.literal("Neutron Star"))
            .skinName(Component.literal("Dark"))
            .build()
      )
      .summonData(SummonData.builder().sound(JSoundRegistry.SUN_SUMMON).animDuration(40).build())
      .build();
   private static final FireSunBeamAttack FIRE_SUNBEAM = new FireSunBeamAttack(100, 5, 10, 1, 0.0F)
      .withInfo(Component.nullToEmpty("Fire Sunbeam"), Component.nullToEmpty("Fires a sunbeam with perfect precision."));
   private static final FireMeteorAttack FIRE_METEOR = new FireMeteorAttack(0, 20, 1, 1.0F, 2.5F, 0.0F, 2.0, IntSet.of(5))
      .withCrouchingVariant(FIRE_SUNBEAM)
      .withInfo(
         Component.nullToEmpty("Fire Meteor"),
         Component.nullToEmpty("Fires a high-velocity meteor with perfect precision.\nPast 75% of max size, the meteor is explosive.")
      );
   private static final FireMeteorAttack STARBURST = new FireMeteorAttack(40, 24, 3, 1.75F, 2.5F, 10.0F, 2.0, IntSet.of(8, 16, 24))
      .withInfo(
         Component.nullToEmpty("Starburst"),
         Component.nullToEmpty("Fires 3 bursts of meteors with high spread.\nAmount of meteors changes proportional to the size of The Sun.")
      );
   private static final MeteorShowerAttack METEOR_SHOWER = new MeteorShowerAttack(120, 10, 110, 2)
      .withSound(JSoundRegistry.SUN_SHOWER)
      .withoutSlowness()
      .withInfo(
         Component.nullToEmpty("Meteor Shower"),
         Component.nullToEmpty("Fires a hail of meteors in all directions for 5 seconds.\nAmount of meteors changes proportional to the size of The Sun.")
      );
   private static final FireSunBeamAttack INCINERATING_SUNSHINE = new FireSunBeamAttack(180, 8, 24, 3, 2.5F)
      .withInfo(Component.nullToEmpty("Incinerating Sunshine"), Component.nullToEmpty("Fires 3 sunbeams."));
   private static final NoOpMove<TheSunEntity> CHANGE_SIZE = (NoOpMove<TheSunEntity>)new NoOpMove(0, 0, 0.0F)
      .withInfo(
         Component.nullToEmpty("Change Size"),
         Component.nullToEmpty("Use while standing to expand size.\nCrouch to shrink.\nSize decreases movement speed and increases heat field.")
      );
   private static final NoOpMove<TheSunEntity> MOVE = (NoOpMove<TheSunEntity>)((NoOpMove)new NoOpMove(0, 0, 0.0F).withHoldable())
      .withInfo(Component.nullToEmpty("Move"), Component.nullToEmpty("Moves The Sun to the looked location."));
   private static final NoOpMove<TheSunEntity> TOGGLE_PASSIVE = new NoOpMove<TheSunEntity>(0, 0, 0.0F)
      .withCrouchingVariant(MOVE)
      .withInfo(
         Component.nullToEmpty("Toggle Passive"),
         Component.nullToEmpty(
            "Toggles The Sun between an Active and Passive mode.\nActive mode - the one it's in when summoned, allows usage of stand moves.\nPassive mode - allows usage of spec moves while keeping the Sun summoned."
         )
      );

   public Vec3 randomPos() {
      return this.randomPos((double)this.getRawScale());
   }

   private Vec3 randomPos(double scale) {
      return new Vec3(
         this.getX() + this.random.nextGaussian() * scale,
         this.getY() + this.random.nextGaussian() * scale,
         this.getZ() + this.random.nextGaussian() * scale
      );
   }

   public TheSunEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.THE_SUN.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(1.0F, 0.8F, 0.4F), new Vector3f(1.0F, 1.0F, 0.0F), new Vector3f(0.4F, 0.8F, 1.0F), new Vector3f(0.6F, 0.1F, 0.8F)
      };
      this.flyDist = 0.5F;
      this.setNoGravity(true);
      this.setAlphaOverride(1.0F);
   }

   @Override
   public boolean canHoldMove(@Nullable MoveInputType type) {
      return type == MoveInputType.ULTIMATE;
   }

   private static void registerMoves(MoveMap<TheSunEntity, TheSunEntity.State> moves) {
      moves.register(MoveClass.HEAVY, FIRE_METEOR, null).withCrouchingVariant(null);
      moves.register(MoveClass.SPECIAL1, STARBURST, null);
      moves.register(MoveClass.SPECIAL2, METEOR_SHOWER, null);
      moves.register(MoveClass.SPECIAL3, INCINERATING_SUNSHINE, null);
      moves.register(MoveClass.ULTIMATE, CHANGE_SIZE, null);
      moves.register(MoveClass.UTILITY, TOGGLE_PASSIVE, null).withCrouchingVariant(null);
   }

   @Override
   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(PASSIVE, false);
      this.entityData.define(SCALE, 1.0F);
   }

   @Override
   public boolean handleMove(MoveClass moveClass) {
      LivingEntity user = this.getUserOrThrow();
      boolean sneaking = user.isShiftKeyDown();
      switch (moveClass) {
         case ULTIMATE:
            boolean shrink = user.isShiftKeyDown();
            float newScale = this.getRawScale() + (shrink ? -0.05F : 0.05F);
            if (!shrink && newScale <= 3.0F) {
               int roundScale = Math.round(newScale * 1.2F);
               AABB newBox = newBoundingBox(this.getX() + 1.0, this.getY() + 1.0, this.getZ() + 1.0, newScale * 2.0F);
               BlockPos start = BlockPos.containing(newBox.minX, newBox.minY, newBox.minZ);
               BlockPos end = BlockPos.containing(newBox.maxX, newBox.maxY, newBox.maxZ);

               for (int x = start.getX(); x < end.getX(); x += roundScale) {
                  for (int y = start.getY(); y < end.getY(); y += roundScale) {
                     for (int z = start.getZ(); z < end.getZ(); z += roundScale) {
                        BlockPos blockPos = new BlockPos(x, y, z);
                        if (this.level().loadedAndEntityCanStandOn(blockPos, this)) {
                           return false;
                        }
                     }
                  }
               }
            }

            this.entityData.set(SCALE, Mth.clamp(newScale, 1.0F, 3.0F));
            break;
         case UTILITY:
            if (sneaking) {
               Vec3 eP = user.getEyePosition();
               Vec3 rangeMod = user.getLookAngle().scale(64.0);
               this.desiredPosition = this.level().clip(new ClipContext(eP, eP.add(rangeMod), Block.COLLIDER, Fluid.NONE, user)).getLocation();
            } else {
               this.togglePassive();
            }
            break;
         default:
            return super.handleMove(moveClass);
      }

      return true;
   }

   public Vec3 acquireTargetPosition() {
      LivingEntity user = this.getUser();
      if (user == null) {
         return null;
      } else {
         Vec3 eP = user.getEyePosition();
         Vec3 rangeMod = user.getLookAngle().scale(128.0);
         EntityHitResult eHit = ProjectileUtil.getEntityHitResult(user, eP, eP.add(rangeMod), user.getBoundingBox().inflate(128.0), EntitySelector.NO_CREATIVE_OR_SPECTATOR, 16384.0);
         Vec3 targetPosition = Objects.requireNonNullElseGet(
               eHit, () -> user.level().clip(new ClipContext(eP, eP.add(rangeMod), Block.COLLIDER, Fluid.NONE, user))
            )
            .getLocation();
         if (user instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection
               .send(
                  new ClientboundLevelParticlesPacket(
                     (SimpleParticleType)JParticleTypeRegistry.SUN_LOCK_ON.get(),
                     true,
                     targetPosition.x,
                     targetPosition.y,
                     targetPosition.z,
                     0.0F,
                     0.0F,
                     0.0F,
                     0.0F,
                     1
                  )
               );
         }

         return targetPosition;
      }
   }

   @Override
   public void queueMove(MoveInputType type) {
   }

   private void togglePassive() {
      boolean newPassive = !(Boolean)this.entityData.get(PASSIVE);
      this.entityData.set(PASSIVE, newPassive);
      if (this.getUserOrThrow() instanceof Player player) {
         player.displayClientMessage(Component.translatable("entity.jcraft.the_sun." + (newPassive ? "passive" : "active")), true);
      }
   }

   public boolean isPassive() {
      return (Boolean)this.entityData.get(PASSIVE);
   }

   @Override
   public boolean allowMoveHandling() {
      return !this.isPassive();
   }

   @Override
   public boolean hurt(@NotNull DamageSource source, float amount) {
      return !source.is(DamageTypeTags.IS_FIRE) && !source.is(DamageTypes.IN_WALL) ? super.hurt(source, amount) : false;
   }

   @Override
   public boolean remoteControllable() {
      return false;
   }

   public boolean causeFallDamage(float fallDistance, float damageMultiplier, @NonNull DamageSource damageSource) {
      if (damageSource == null) {
         throw new NullPointerException("damageSource is marked non-null but is null");
      } else {
         return false;
      }
   }

   public boolean isPushedByFluid() {
      return false;
   }

   public boolean isPushable() {
      return false;
   }

   @Override
   public void tryBlock() {
   }

   @Override
   public void push(@NotNull Entity entity) {
      if (!this.isPassengerOfSameVehicle(entity) && !entity.noPhysics && !this.noPhysics && entity.isPushable()) {
         double d = entity.getX() - this.getX();
         double e = entity.getZ() - this.getZ();
         double f = Mth.absMax(d, e);
         if (!(f < 0.001)) {
            f = Math.sqrt(f);
            d /= f;
            e /= f;
            double g = 1.0 / f;
            if (g > 1.0) {
               g = 1.0;
            }

            d *= g;
            e *= g;
            d *= 0.1;
            e *= 0.1;
            entity.push(d, 0.0, e);
         }
      }
   }

   @Override
   public boolean canCollideWith(@NotNull Entity other) {
      return other.canBeCollidedWith() && !this.isPassengerOfSameVehicle(other);
   }

   @Override
   public double getEngagementDistance() {
      return 128.0;
   }

   @Override
   public void tick() {
      super.tick();
      LivingEntity user = this.getUser();
      if (user != null) {
         float scale = this.getRawScale();
         float heatFieldSize = scale * 20.0F;
         if (this.level().isClientSide()) {
            Vec3 pos = this.randomPos();
            Vec3 vel = JUtils.randUnitVec(this.random).scale(0.2 * (double)scale).add(this.getDeltaMovement());

            for (int i = 0; i < (int)heatFieldSize; i++) {
               this.level()
                  .addParticle(
                     this.getSkin() == 2 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME,
                     false,
                     pos.x,
                     pos.y,
                     pos.z,
                     vel.x,
                     vel.y,
                     vel.z
                  );
            }
         } else {
            this.flyDist = 0.5F / scale;
            Vec3 pos = this.position();
            Vec3 userPos = user.position();
            if (!this.isRemote()) {
               this.setRemote(true);
            }

            if (this.desiredPosition == null) {
               Direction gravity = GravityChangerAPI.getGravityDirection(user);
               int desiredHeight = 32;
               this.desiredPosition = userPos.add(Vec3.atLowerCornerOf(gravity.getNormal().multiply(-desiredHeight)));
            } else {
               if (user instanceof Mob) {
                  if (Mth.sin((float)this.tickCount / 100.0F) > 1.0F) {
                     this.initMove(MoveClass.ULTIMATE);
                  }

                  Direction gravity = GravityChangerAPI.getGravityDirection(user);
                  this.desiredPosition = userPos.add(Vec3.atLowerCornerOf(gravity.getNormal().multiply((int)(-heatFieldSize))));
               }

               double distance = pos.distanceToSqr(userPos);
               if (distance > 4096.0) {
                  this.desiredPosition = this.desiredPosition.add(userPos.subtract(pos).normalize());
                  if (++this.overextensionTime > 20) {
                     this.entityData.set(SCALE, Mth.clamp(this.getRawScale() - 0.1F, 1.0F, 3.0F));
                  }
               } else {
                  this.overextensionTime = 0;
               }

               if (this.desiredPosition.distanceToSqr(pos) > (double)(scale * scale * 3.0F)) {
                  Vec3 towards = this.desiredPosition.subtract(pos).normalize().scale((double)this.flyDist);
                  this.setDeltaMovement(towards);
               } else {
                  this.setDeltaMovement(this.getDeltaMovement().scale(0.5));
               }
            }

            if (this.tickCount > 20) {
               if (this.tickCount % 40 == 0 && this.random.nextDouble() >= 0.5) {
                  this.playSound((SoundEvent)JSoundRegistry.SUN_IDLE.get(), 1.0F, this.random.nextFloat());
               }

               if (heatFieldSize > 0.0F) {
                  for (Entity entity : this.level()
                     .getEntities(this, this.getBoundingBox().inflate((double)heatFieldSize), EntitySelector.ENTITY_STILL_ALIVE.and(this::hasLineOfSight))) {
                     double distancex = entity.distanceToSqr(this);
                     double exposure = 125.0 * (double)scale;
                     if (distancex == 0.0) {
                        exposure *= 10.0;
                     } else {
                        exposure *= 1.0 / distancex;
                     }

                     if (exposure > 2.0) {
                        if (exposure > 8.0) {
                           entity.hurt(JDamageSources.create(this.level(), DamageTypes.ON_FIRE), 1.5F);
                        }

                        entity.setSecondsOnFire(2);
                     }

                     if (entity instanceof LivingEntity living && living.isAlive() && exposure > 0.25) {
                        living.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 10, 0, true, false));
                        if (exposure > 0.5) {
                           living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 10, 0, true, false));
                           if (exposure > 1.0) {
                              living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 0, true, false));
                           }
                        }
                     }
                  }
               }
            }
         }

         this.prevScale = this.curScale;
         this.curScale = this.getRawScale();
      }
   }

   public static void dryOut(ServerLevel serverWorld, BlockPos pos) {
      if (serverWorld.getGameRules().getBoolean(JCraft.STAND_GRIEFING)) {
         BlockState blockState = serverWorld.getBlockState(pos);
         if (blockState.getBlock() instanceof BucketPickup fluidDrainable) {
            fluidDrainable.pickupBlock(serverWorld, pos, blockState);
         }
      }
   }

   @NonNull
   protected AABB makeBoundingBox() {
      double x = this.getX();
      double y = this.getY();
      double z = this.getZ();
      float scale = this.getRawScale() * 1.5F;
      return newBoundingBox(x, y, z, scale);
   }

   private static AABB newBoundingBox(double x, double y, double z, float scale) {
      return new AABB(x - (double)scale, y - (double)scale, z - (double)scale, x + (double)scale, y + (double)scale, z + (double)scale);
   }

   public boolean isOnFire() {
      return false;
   }

   @Override
   public boolean isNoGravity() {
      return true;
   }

   @NonNull
   public TheSunEntity getThis() {
      return this;
   }

   public float getRawScale() {
      return (Float)this.entityData.get(SCALE);
   }

   public float getScale(float tickDelta) {
      return Mth.lerp(tickDelta, this.prevScale, this.curScale);
   }

   protected TheSunEntity.State[] getStateValues() {
      return TheSunEntity.State.values();
   }

   public TheSunEntity.State getBlockState() {
      return null;
   }

   public static enum State implements StandAnimationState<TheSunEntity> {
      IDLE(AzCommand.create("base_controller", "animation.sun.idle", AzPlayBehaviors.LOOP));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(TheSunEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
