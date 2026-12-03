package net.arna.jcraft.common.entity;

import java.util.Arrays;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.common.util.IOwnable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class GEButterflyEntity extends FlyingMob implements IOwnable {
   private boolean hasMaster = false;
   private LivingEntity master;
   public static final AzCommand IDLE = AzCommand.create("base_controller", "animation.gebutterfly.idle", AzPlayBehaviors.LOOP);

   public GEButterflyEntity(EntityType<? extends FlyingMob> entityType, Level world) {
      super(entityType, world);
      this.moveControl = new FlyingMoveControl(this, 10, false);
      this.navigation = new FlyingPathNavigation(this, world);
      Arrays.fill(this.handDropChances, 2.0F);
   }

   @Override
   public LivingEntity getMaster() {
      return this.master;
   }

   @Override
   public void setMaster(LivingEntity m) {
      this.master = m;
      this.hasMaster = true;
   }

   protected void registerGoals() {
      this.goalSelector.addGoal(0, new FloatGoal(this));
      this.goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8.0F));
   }

   public InteractionResult interactAt(Player player, Vec3 hitPos, InteractionHand hand) {
      if (player == this.master) {
         if (player.getItemInHand(hand).isEmpty()) {
            player.setItemInHand(hand, this.getMainHandItem());
            this.discard();
            return InteractionResult.SUCCESS;
         } else {
            return InteractionResult.FAIL;
         }
      } else {
         return InteractionResult.FAIL;
      }
   }

   public void tick() {
      super.tick();
      if (this.level().isClientSide) {
         IDLE.sendForEntity(this);
      }

      if (this.hasMaster) {
         if (this.master == null) {
            this.kill();
         } else {
            if (this.distanceToSqr(this.master) > 16.0) {
               this.navigation.moveTo(this.master, 1.0);
            } else if (this.navigation.isInProgress()) {
               this.navigation.stop();
            }
         }
      }
   }

   public static Builder createButterflyAttributes() {
      return Mob.createMobAttributes().add(Attributes.FLYING_SPEED, 1.0).add(Attributes.MAX_HEALTH, 10.0);
   }

   public void addAdditionalSaveData(CompoundTag nbt) {
      super.addAdditionalSaveData(nbt);
      nbt.putBoolean("HasMaster", this.hasMaster);
      if (this.master instanceof Player player) {
         nbt.putUUID("MasterUUID", player.getUUID());
      }
   }

   public void readAdditionalSaveData(CompoundTag nbt) {
      super.readAdditionalSaveData(nbt);
      this.hasMaster = nbt.getBoolean("HasMaster");
      if (nbt.hasUUID("MasterUUID")) {
         this.setMaster(this.level().getPlayerByUUID(nbt.getUUID("MasterUUID")));
      }
   }
}
