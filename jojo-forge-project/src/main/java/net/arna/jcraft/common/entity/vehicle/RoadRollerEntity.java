package net.arna.jcraft.common.entity.vehicle;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.Level.ExplosionInteraction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class RoadRollerEntity extends AbstractGroundVehicleEntity {
   private static boolean recipeChecked = false;
   private static Recipe<?> recipe = null;
   private int ridingTicks = 0;
   private static final double INLINE_SPEED = 0.1;
   private static final double TURN_RATE = 5.0;
   private static final Map<BlockState, BlockState> FLATTENED_BLOCK_STATES = Map.ofEntries(
      Map.entry(Blocks.DIRT.defaultBlockState(), Blocks.FARMLAND.defaultBlockState()),
      Map.entry(Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT_PATH.defaultBlockState()),
      Map.entry(Blocks.COBBLESTONE.defaultBlockState(), Blocks.STONE.defaultBlockState()),
      Map.entry(Blocks.COBBLED_DEEPSLATE.defaultBlockState(), Blocks.DEEPSLATE.defaultBlockState()),
      Map.entry(Blocks.SANDSTONE.defaultBlockState(), Blocks.SMOOTH_SANDSTONE.defaultBlockState())
   );

   public RoadRollerEntity(Level level) {
      super((EntityType<? extends LivingEntity>)JEntityTypeRegistry.ROAD_ROLLER.get(), level);
      if (!recipeChecked) {
         Optional<Recipe<?>> maybe = level.getRecipeManager()
            .getRecipes()
            .stream()
            .filter(r -> r.getResultItem(level.registryAccess()).is((Item)JItemRegistry.ROAD_ROLLER.get()))
            .findFirst();
         maybe.ifPresent(value -> recipe = (Recipe<?>)value);
         recipeChecked = true;
      }
   }

   @Override
   public void tick() {
      super.tick();
      if (this.level().isClientSide()) {
         if (this.isVehicle()) {
            SHAKE_CMD.sendForEntity(this);
            if ((this.ridingTicks - 52) % 82 == 0) {
               this.level()
                  .playLocalSound(
                     this.getX(),
                     this.getY(),
                     this.getZ(),
                     (SoundEvent)JSoundRegistry.ROAD_ROLLER_ACTIVE.get(),
                     SoundSource.NEUTRAL,
                     1.0F,
                     1.0F,
                     true
                  );
            }

            this.ridingTicks++;
            Direction gravity = GravityChangerAPI.getGravityDirection(this);
            float yaw = this.yRotO + 90.0F;
            Vec3 down = new Vec3((double)gravity.getStepX(), (double)gravity.getStepY(), (double)gravity.getStepZ());
            Vec3 forward = new Vec3((double)Mth.cos(yaw * 0.017453292F), 0.0, (double)Mth.sin(yaw * 0.017453292F));
            Vec3 right = new Vec3((double)Mth.cos((yaw + 90.0F) * 0.017453292F), 0.0, (double)Mth.sin((yaw + 90.0F) * 0.017453292F));
            Vec3 localPos = new Vec3(
               -forward.x * 2.62 - right.x * (0.65 + this.random.nextDouble() / 5.0 - 0.1) - down.x * 2.25,
               -forward.y * 2.62 - right.y * (0.65 + this.random.nextDouble() / 5.0 - 0.1) - down.y * 2.25,
               -forward.z * 2.62 - right.z * (0.65 + this.random.nextDouble() / 5.0 - 0.1) - down.z * 2.25
            );
            Vec3 worldPos = RotationUtil.vecWorldToPlayer(localPos.x, localPos.y, localPos.z, gravity).add(this.position());
            this.level()
               .addParticle(
                  ParticleTypes.SMOKE,
                  worldPos.x,
                  worldPos.y,
                  worldPos.z,
                  down.x * 0.03 - forward.x * 0.06 + this.random.nextDouble() * 0.05 - 0.025,
                  down.y * 0.03 - forward.y * 0.06 + this.random.nextDouble() * 0.05 - 0.025,
                  down.z * 0.03 - forward.z * 0.06 + this.random.nextDouble() * 0.05 - 0.025
               );
         } else {
            this.ridingTicks = 0;
         }

         if (this.steeringLeft()) {
            STEER_LEFT_CMD.sendForEntity(this);
         } else if (this.steeringRignt()) {
            STEER_RIGHT_CMD.sendForEntity(this);
         } else {
            STEER_NEUTRAL_CMD.sendForEntity(this);
         }

         if (this.movingForward()) {
            MOVE_FORWARD_CMD.sendForEntity(this);
         } else if (this.movingBack()) {
            MOVE_BACKWARD_CMD.sendForEntity(this);
         }

         if (this.getHurtTime() > 0) {
            HIT_CMD.sendForEntity(this);
         }

         if (this.deathTime > 0) {
            DEATH_CMD.sendForEntity(this);
         }
      }
   }

   protected void tickDeath() {
      super.tickDeath();
      if (this.deathTime == 1) {
         Level level = this.level();
         Vec3 pos = this.position();
         if (!level.isClientSide()) {
            level.explode(
               this,
               pos.x,
               pos.y,
               pos.z,
               2.0F,
               this.level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING) ? ExplosionInteraction.MOB : ExplosionInteraction.NONE
            );

            for (Ingredient ingredient : recipe.getIngredients()) {
               ItemStack[] items = ingredient.getItems();

               for (ItemStack stack : items) {
                  ItemEntity drop = new ItemEntity(level, pos.x, pos.y, pos.z, stack);
                  drop.setPickUpDelay(40);
                  drop.setDeltaMovement(JUtils.randUnitVec(this.random));
                  level.addFreshEntity(drop);
               }
            }
         }
      }
   }

   @Override
   public void movementTick(boolean w, boolean a, boolean s, boolean d, boolean space, boolean sneak) {
      double drag = 0.99;
      Level level = this.level();
      Direction gravity = GravityChangerAPI.getGravityDirection(this);
      this.oldYRot = this.getYRot();
      Vec3 movement = this.getDeltaMovement();
      if (Double.isNaN(movement.x)) {
         movement = new Vec3(0.0, movement.y, movement.z);
      }

      if (Double.isNaN(movement.y)) {
         movement = new Vec3(movement.x, 0.0, movement.z);
      }

      if (Double.isNaN(movement.z)) {
         movement = new Vec3(movement.x, movement.y, 0.0);
      }

      boolean grounded = this.onGround();
      if (grounded) {
         drag = (double)this.getGroundFriction();
      } else {
         Optional<BlockPos> supporting = level.findSupportingBlock(this, this.getBoundingBox().inflate(0.1));
         if (supporting.isPresent()) {
            grounded = true;
            drag = (double)level.getBlockState(supporting.get()).getBlock().getFriction();
         }
      }

      if (grounded) {
         if (w || s) {
            double inline;
            if (w) {
               inline = 0.1;
            } else {
               inline = -0.1;
            }

            if (a || d) {
               double movementSpeed = movement.length();
               if (Double.isNaN(movementSpeed)) {
                  movementSpeed = 0.0;
               }

               float turnCW = 0.0F;
               if (d) {
                  turnCW = (float)((double)turnCW + Math.sqrt(movementSpeed));
               } else {
                  turnCW = (float)((double)turnCW - Math.sqrt(movementSpeed));
               }

               turnCW = (float)((double)turnCW * (s ? -5.0 : 5.0));
               this.setYRot(this.oldYRot + turnCW);
            }

            this.setDeltaMovement(movement.add(this.getForward().scale(inline)));
         }
      } else if (movement.lengthSqr() == 0.0) {
         this.setDeltaMovement(movement.add(RotationUtil.vecPlayerToWorld(new Vec3(0.0, -0.02, 0.0), gravity)));
      }

      if (level instanceof ServerLevel serverLevel) {
         for (int x = -1; x < 2; x++) {
            for (int y = 0; y < 2; y++) {
               for (int z = -1; z < 2; z++) {
                  Vec3 offset = new Vec3((double)x, -0.1 * (double)y, (double)z);
                  offset = RotationUtil.vecPlayerToWorld(offset, gravity);
                  BlockPos blockPos = this.blockPosition().offset(Mth.floor(offset.x), Mth.floor(offset.y), Mth.floor(offset.z));
                  BlockState state = serverLevel.getBlockState(blockPos);
                  Block block = state.getBlock();
                  if (FLATTENED_BLOCK_STATES.containsKey(state)) {
                     if (JServerConfig.ROLLER_FLATTENING.getValue()) {
                        serverLevel.setBlock(blockPos, FLATTENED_BLOCK_STATES.get(state), 3);
                     }
                  } else if (block != Blocks.DIRT_PATH
                     && JServerConfig.ROLLER_DESTROYING.getValue()
                     && (state.canBeReplaced() || y == 0 && block.getExplosionResistance() <= 3.0F)) {
                     serverLevel.destroyBlock(blockPos, true);
                  }
               }
            }
         }
      }

      this.setDeltaMovement(this.getDeltaMovement().scale(drag));
   }

   @NonNull
   public InteractionResult interact(@NonNull Player player, @NonNull InteractionHand hand) {
      if (player == null) {
         throw new NullPointerException("player is marked non-null but is null");
      } else if (hand == null) {
         throw new NullPointerException("hand is marked non-null but is null");
      } else if (player.isSecondaryUseActive()) {
         return InteractionResult.PASS;
      } else if (this.getFirstPassenger() == null) {
         if (!this.level().isClientSide()) {
            return player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
         } else {
            return InteractionResult.SUCCESS;
         }
      } else {
         return InteractionResult.PASS;
      }
   }

   @Nullable
   public ItemStack getPickResult() {
      return ((Item)JItemRegistry.ROAD_ROLLER.get()).getDefaultInstance();
   }

   @Nullable
   protected SoundEvent getHurtSound(@NonNull DamageSource damageSource) {
      if (damageSource == null) {
         throw new NullPointerException("damageSource is marked non-null but is null");
      } else {
         return (SoundEvent)JSoundRegistry.ROAD_ROLLER_HIT.get();
      }
   }

   protected void addPassenger(@NonNull Entity passenger) {
      if (passenger == null) {
         throw new NullPointerException("passenger is marked non-null but is null");
      } else {
         super.addPassenger(passenger);
         if (passenger == this.getFirstPassenger()) {
            this.playSound((SoundEvent)JSoundRegistry.ROAD_ROLLER_IGNITION.get());
         }
      }
   }

   public boolean addEffect(MobEffectInstance effectInstance, @Nullable Entity entity) {
      MobEffect effect = effectInstance.getEffect();
      return effect != JStatusRegistry.KNOCKDOWN.get()
            && effect != JStatusRegistry.BLEEDING.get()
            && effect != MobEffects.POISON
            && effect != MobEffects.WITHER
         ? super.addEffect(effectInstance, entity)
         : false;
   }

   @Override
   public boolean hurt(@NonNull DamageSource source, float amount) {
      if (source == null) {
         throw new NullPointerException("source is marked non-null but is null");
      } else {
         return !source.is(DamageTypes.SWEET_BERRY_BUSH)
               && !source.is(DamageTypes.STING)
               && !source.is(DamageTypes.THORNS)
               && !source.is(DamageTypes.STARVE)
            ? super.hurt(source, amount)
            : false;
      }
   }

   public void resetFallDistance() {
      Level level = this.level();
      if (!level.isClientSide() && (double)this.fallDistance > 6.0) {
         DamageSource ds = this.level().damageSources().cramming();

         for (LivingEntity living : JUtils.generateHitbox(this.level(), this.position(), 3.5, Set.of(this))) {
            if (JUtils.canDamage(ds, living)) {
               LivingEntity target = JUtils.getUserIfStand(living);
               if (this.getOwner() != target) {
                  Attacks.damageLogic(
                     this.level(),
                     target,
                     target.position().subtract(this.position()),
                     25,
                     3,
                     false,
                     12.0F,
                     false,
                     21,
                     ds,
                     this.getOwner(),
                     CommonHitPropertyComponent.HitAnimation.CRUSH,
                     false
                  );
               }
            }
         }

         JComponentPlatformUtils.getShockwaveHandler(level)
            .addShockwave(this.position(), Vec3.atLowerCornerOf(GravityChangerAPI.getGravityDirection(this).getNormal()), 4.5F);
         ClientboundLevelParticlesPacket poofPacket = new ClientboundLevelParticlesPacket(
            ParticleTypes.POOF, false, this.getX(), this.getY(), this.getZ(), 0.2F, 0.2F, 0.2F, 0.3F, 32
         );
         JUtils.tracking(this).forEach(serverPlayer -> serverPlayer.connection.send(poofPacket));
         this.playSound((SoundEvent)JSoundRegistry.ROAD_ROLLER_SLAM.get());
      }

      super.resetFallDistance();
   }

   public double getPassengersRidingOffset() {
      return 1.0;
   }

   public void readAdditionalSaveData(@NonNull CompoundTag compound) {
      if (compound == null) {
         throw new NullPointerException("compound is marked non-null but is null");
      }
   }

   public void addAdditionalSaveData(@NonNull CompoundTag compound) {
      if (compound == null) {
         throw new NullPointerException("compound is marked non-null but is null");
      }
   }
}
