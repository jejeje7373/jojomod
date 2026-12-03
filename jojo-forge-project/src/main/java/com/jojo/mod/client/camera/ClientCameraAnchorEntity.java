package com.jojo.mod.client.camera;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class ClientCameraAnchorEntity extends Entity {
   public ClientCameraAnchorEntity(Level level) {
      super(EntityType.MARKER, level);
      this.noPhysics = true;
      this.noCulling = true;
   }

   public void setCameraTransform(Vec3 pos, float yaw, float pitch) {
      this.xo = pos.x;
      this.yo = pos.y;
      this.zo = pos.z;
      this.yRotO = yaw;
      this.xRotO = pitch;
      this.setPos(pos.x, pos.y, pos.z);
      this.setYRot(yaw);
      this.setXRot(pitch);
      this.setYHeadRot(yaw);
      this.setYBodyRot(yaw);
   }

   public void turn(double yRot, double xRot) {
   }

   public void setDeltaMovement(Vec3 deltaMovement) {
      super.setDeltaMovement(Vec3.ZERO);
   }

   protected void defineSynchedData() {
   }

   protected void readAdditionalSaveData(CompoundTag tag) {
   }

   protected void addAdditionalSaveData(CompoundTag tag) {
   }

   protected float getEyeHeight(Pose pose, EntityDimensions dimensions) {
      return 0.0F;
   }

   public boolean shouldRenderAtSqrDistance(double distance) {
      return false;
   }

   public boolean isPickable() {
      return false;
   }

   public boolean isAttackable() {
      return false;
   }

   public boolean skipAttackInteraction(Entity attacker) {
      return true;
   }

   public Packet<ClientGamePacketListener> getAddEntityPacket() {
      throw new UnsupportedOperationException("Client-only camera anchor does not use spawn packet.");
   }
}
