package net.arna.jcraft.api.spec;

import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import mod.azure.azurelib.util.MoveAnalysis;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.component.player.CommonSpecComponent;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.common.events.JServerEvents;
import net.arna.jcraft.common.food.IFoodData;
import net.arna.jcraft.common.tickable.JEnemies;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class SpecUserMob extends PathfinderMob implements JSpecHolder, IFoodData {
   protected final CommonSpecComponent component;
   private static final EntityDataAccessor<Boolean> ANIMATION_RESET = SynchedEntityData.defineId(SpecUserMob.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<String> ANIMATION = SynchedEntityData.defineId(SpecUserMob.class, EntityDataSerializers.STRING);
   private static final EntityDataAccessor<Float> ANIMATION_SPEED = SynchedEntityData.defineId(SpecUserMob.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(SpecUserMob.class, EntityDataSerializers.INT);
   public static final String MOVEMENT_CONTROLLER = "movement";
   protected FoodData foodData = null;
   private final MoveAnalysis moveAnalysis = new MoveAnalysis(this);
   private static final AzCommand IDLE = AzCommand.create("movement", "misc.idle", AzPlayBehaviors.LOOP);
   private static final AzCommand WALK = AzCommand.create("movement", "move.walk", AzPlayBehaviors.LOOP);
   private static final AzCommand RUN = AzCommand.create("movement", "move.run", AzPlayBehaviors.LOOP);

   public SpecUserMob(EntityType<? extends PathfinderMob> entityType, Level level) {
      super(entityType, level);
      this.component = JComponentPlatformUtils.getSpecData(this);
      this.setPersistenceRequired();
      if (!level.isClientSide()) {
         JEnemies.add(this);
      }
   }

   public void tick() {
      this.setSpeed((float)this.getAttribute(Attributes.MOVEMENT_SPEED).getValue());
      super.tick();
      if (this.level().isClientSide()) {
         this.moveAnalysis.update();
      } else {
         this.entityData.set(ANIMATION_RESET, false);
         JSpec<?, ?> spec = this.getSpec();
         if (spec != null) {
            LivingEntity target = this.getTarget();
            if (target != null) {
               this.lookAt(Anchor.EYES, target.getEyePosition());
               if (target.distanceToSqr(this) > 1.0) {
                  Vec3 posTowards = DefaultRandomPos.getPosTowards(this, 2, 7, target.position(), 1.5707963705062866);
                  if (posTowards != null) {
                     this.getNavigation().moveTo(posTowards.x, posTowards.y, posTowards.z, 1.0);
                  }
               }
            }

            spec.tickSpec();
         } else {
            this.setAnimation("", 1.0F);
         }
      }
   }

   protected int getInitialVariant() {
      return 0;
   }

   public void setVariant(int variant) {
      this.entityData.set(VARIANT, variant);
   }

   public int getVariant() {
      return (Integer)this.entityData.get(VARIANT);
   }

   protected void registerGoals() {
      this.goalSelector.addGoal(0, new FloatGoal(this));
      this.goalSelector.addGoal(3, new RandomStrollGoal(this, 0.6));
      this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));
      this.goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 8.0F));
      this.goalSelector.addGoal(10, new OpenDoorGoal(this, true));
      this.targetSelector.addGoal(1, new HurtByTargetGoal(this, new Class[0]));
   }

   public void load(CompoundTag compound) {
      super.load(compound);
      if (compound.contains("Reroll")) {
         this.reroll(compound.getCompound("Reroll"));
      }
   }

   protected void rerollVariant() {
      this.setVariant(this.random.nextInt(3));
   }

   protected void rerollStand(float standChance) {
      CommonStandComponent standComponent = JComponentPlatformUtils.getStandComponent(this);
      if (this.random.nextFloat() * 100.0F > standChance) {
         standComponent.setType((StandType)JStandTypeRegistry.NONE.get());
      } else {
         standComponent.setType(StandTypeUtil.generateStandTypeForMob(this.level().getGameRules()));
         if (this.random.nextFloat() > 0.9F) {
            standComponent.setSkin(this.random.nextInt(3));
         }
      }
   }

   protected void rerollSpec() {
      this.component.setType(SpecTypeUtil.getRandom(this.random));
   }

   protected void rerollEquipment() {
      JServerEvents.armorMob(this);
   }

   protected void reroll(CompoundTag nbt) {
      if (nbt.contains("Variant")) {
         this.rerollVariant();
      }

      if (nbt.contains("Stand")) {
         float standChance = nbt.contains("StandChance")
            ? nbt.getFloat("StandChance")
            : (float)this.level().getGameRules().getInt(JCraft.CHANCE_MOB_SPAWNS_WITH_STAND);
         this.rerollStand(standChance);
      }

      if (nbt.contains("Spec")) {
         this.rerollSpec();
      }

      if (nbt.contains("Equipment")) {
         this.rerollEquipment();
      }

      nbt.remove("Reroll");
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(ANIMATION, "");
      this.entityData.define(ANIMATION_SPEED, 1.0F);
      this.entityData.define(ANIMATION_RESET, false);
      this.entityData.define(VARIANT, this.getInitialVariant());
   }

   @Nullable
   @Override
   public FoodData getFoodData() {
      return this.foodData;
   }

   @Override
   public void setSpecType(SpecType type) {
      this.component.setType(type);
   }

   @Override
   public JSpec<?, ?> getSpec() {
      return this.component.getSpec();
   }

   @Override
   public void setAnimation(String animationID, float animationSpeed) {
      this.entityData.set(ANIMATION_RESET, ((String)this.entityData.get(ANIMATION)).equals(animationID));
      this.entityData.set(ANIMATION, animationID);
      this.entityData.set(ANIMATION_SPEED, animationSpeed);
      if (!animationID.isEmpty()) {
         AzCommand.create("base_controller", animationID, AzPlayBehaviors.PLAY_ONCE, 0.0F, animationSpeed, 0.0F, 0.0F, 0.0F, false).sendForEntity(this);
      }
   }

   public void updateAnimations() {
      boolean isMovingOnGround = this.moveAnalysis.isMovingHorizontally() && this.onGround();
      if (!this.isDeadOrDying()) {
         if (!isMovingOnGround) {
            if (!this.isAggressive()) {
               IDLE.sendForEntity(this);
            }
         } else {
            if (this.isAggressive() && !this.swinging) {
               RUN.sendForEntity(this);
            } else {
               WALK.sendForEntity(this);
            }
         }
      }
   }
}
