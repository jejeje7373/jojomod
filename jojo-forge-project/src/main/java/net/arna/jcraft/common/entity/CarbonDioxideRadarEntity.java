package net.arna.jcraft.common.entity;

import dev.architectury.extensions.network.EntitySpawnExtension;
import dev.architectury.networking.NetworkManager;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.common.entity.stand.AerosmithEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public class CarbonDioxideRadarEntity extends Entity implements EntitySpawnExtension {
   private static final EntityDataAccessor<Integer> USER_ID = SynchedEntityData.defineId(CarbonDioxideRadarEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Boolean> RADAR_ACTIVE = SynchedEntityData.defineId(CarbonDioxideRadarEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Integer> SKIN = SynchedEntityData.defineId(CarbonDioxideRadarEntity.class, EntityDataSerializers.INT);
   private static final AzCommand SUMMON_THEN_IDLE = AzCommand.controllerBuilder()
      .playSequence(
         "base_controller",
         sequenceBuilder -> sequenceBuilder.queue("summon", props -> props.withPlayBehavior(AzPlayBehaviors.PLAY_ONCE))
               .queue("idle", props -> props.withPlayBehavior(AzPlayBehaviors.LOOP))
      )
      .build();
   private static final AzCommand IDLE_ONLY = AzCommand.create("base_controller", "idle", AzPlayBehaviors.LOOP);
   @Nullable
   private LivingEntity cachedUser;

   public CarbonDioxideRadarEntity(Level level) {
      super((EntityType)JEntityTypeRegistry.CO2_RADAR.get(), level);
      this.noPhysics = true;
      this.noCulling = true;
      this.setNoGravity(true);
      this.setInvisible(true);
   }

   public boolean shouldRenderAtSqrDistance(double distanceSq) {
      return this.getUser() != null && this.getUser().shouldRenderAtSqrDistance(distanceSq);
   }

   protected void defineSynchedData() {
      this.entityData.define(USER_ID, -1);
      this.entityData.define(RADAR_ACTIVE, false);
      this.entityData.define(SKIN, 0);
   }

   public int getUserId() {
      return (Integer)this.entityData.get(USER_ID);
   }

   public boolean isRadarActive() {
      return (Boolean)this.entityData.get(RADAR_ACTIVE);
   }

   public int getSkin() {
      return (Integer)this.entityData.get(SKIN);
   }

   public void setUser(@NonNull LivingEntity user) {
      if (user == null) {
         throw new NullPointerException("user is marked non-null but is null");
      } else {
         this.entityData.set(USER_ID, user.getId());
      }
   }

   @Nullable
   public LivingEntity getUser() {
      int id = this.getUserId();
      if (id < 0) {
         return null;
      } else if (this.cachedUser != null && !this.cachedUser.isRemoved() && this.cachedUser.getId() == id) {
         return this.cachedUser;
      } else if (this.level().getEntity(id) instanceof LivingEntity le) {
         this.cachedUser = le;
         return le;
      } else {
         return null;
      }
   }

   public boolean isInvisible() {
      return !this.isRadarActive() || super.isInvisible();
   }

   public boolean isInvisibleTo(@NonNull Player player) {
      if (player == null) {
         throw new NullPointerException("player is marked non-null but is null");
      } else {
         return !this.isRadarActive();
      }
   }

   public void tick() {
      super.tick();
      if (this.level().isClientSide()) {
         if (this.isRadarActive()) {
            SUMMON_THEN_IDLE.sendForEntity(this);
         } else {
            IDLE_ONLY.sendForEntity(this);
         }

         LivingEntity user = this.getUser();
         if (user != null) {
            this.xo = this.getX();
            this.yo = this.getY();
            this.zo = this.getZ();
            this.yRotO = this.getYRot();
            this.xRotO = this.getXRot();
            this.setPos(user.getX(), user.getEyeY(), user.getZ());
            this.setYRot(user.yHeadRot);
            this.setXRot(user.getXRot());
         }
      } else {
         LivingEntity user = this.getUser();
         if (user != null && !user.isRemoved()) {
            if (!(JUtils.getStand(user) instanceof AerosmithEntity aerosmith)) {
               this.discard();
            } else {
               this.xo = this.getX();
               this.yo = this.getY();
               this.zo = this.getZ();
               this.yRotO = this.getYRot();
               this.xRotO = this.getXRot();
               this.setPos(user.getX(), user.getEyeY(), user.getZ());
               this.setYRot(user.yHeadRot);
               this.setXRot(user.getXRot());
               this.entityData.set(SKIN, aerosmith.getSkin());
               boolean active = aerosmith.getBreathXrayMove().isActive() && aerosmith.isRemote();
               this.entityData.set(RADAR_ACTIVE, active);
               this.setInvisible(!active);
            }
         } else {
            this.discard();
         }
      }
   }

   protected void readAdditionalSaveData(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      }
   }

   protected void addAdditionalSaveData(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      }
   }

   public boolean shouldBeSaved() {
      return false;
   }

   public boolean isPickable() {
      return false;
   }

   public boolean isPushable() {
      return false;
   }

   @NonNull
   public Packet<ClientGamePacketListener> getAddEntityPacket() {
      return NetworkManager.createAddEntityPacket(this);
   }

   public void saveAdditionalSpawnData(@NonNull FriendlyByteBuf buf) {
      if (buf == null) {
         throw new NullPointerException("buf is marked non-null but is null");
      } else {
         buf.writeVarInt(this.getUserId());
      }
   }

   public void loadAdditionalSpawnData(@NonNull FriendlyByteBuf buf) {
      if (buf == null) {
         throw new NullPointerException("buf is marked non-null but is null");
      } else {
         this.entityData.set(USER_ID, buf.readVarInt());
      }
   }
}
