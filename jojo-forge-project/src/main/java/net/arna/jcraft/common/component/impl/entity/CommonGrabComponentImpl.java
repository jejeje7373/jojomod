package net.arna.jcraft.common.component.impl.entity;

import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.component.entity.CommonGrabComponent;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public abstract class CommonGrabComponentImpl implements CommonGrabComponent {
   private final Entity grabbed;
   public Entity attacker = null;
   public int duration = 0;
   private double distance;
   private double verticalOffset = 0.4;

   public CommonGrabComponentImpl(Entity grabbed) {
      this.grabbed = grabbed;
   }

   @Override
   public void startGrab(Entity attacker, int duration, double distance) {
      this.startGrab(attacker, duration, distance, 0.4);
   }

   @Override
   public void startGrab(Entity attacker, int duration, double distance, double verticalOffset) {
      if (attacker == null) {
         JCraft.LOGGER.warn(String.format("Null attacker tried to grab: %s", this.grabbed));
      } else {
         this.attacker = attacker;
         this.duration = duration;
         this.distance = distance;
         this.verticalOffset = verticalOffset;
         this.sync(this.grabbed);
      }
   }

   @Override
   public void endGrab() {
      this.attacker = null;
      this.duration = 0;
      this.sync(this.grabbed);
   }

   public void tick() {
      if (this.attacker != null) {
         if (this.grabbed instanceof LivingEntity living) {
            MobEffectInstance stun = living.getEffect((MobEffect)JStatusRegistry.DAZED.get());
            if (stun != null && stun.getAmplifier() == StunType.LAUNCH.ordinal()) {
               this.endGrab();
               return;
            }
         }

         if (this.attacker.isAlive() && this.duration-- > 0) {
            Direction gravity = GravityChangerAPI.getGravityDirection(this.attacker);
            Vec3 newPos = this.attacker
               .position()
               .add(RotationUtil.vecPlayerToWorld(new Vec3(0.0, this.verticalOffset, 0.0), gravity))
               .add(this.attacker.getLookAngle().scale(this.distance));
            if (!this.attacker.level().loadedAndEntityCanStandOn(BlockPos.containing(newPos), this.grabbed)) {
               if (this.grabbed instanceof ServerPlayer serverPlayer) {
                  serverPlayer.teleportTo(newPos.x, newPos.y, newPos.z);
               } else {
                  this.grabbed.setPos(newPos);
               }
            }

            this.grabbed.setDeltaMovement(Vec3.ZERO);
         } else {
            this.endGrab();
         }
      }
   }

   public void sync(Entity entity) {
   }

   public boolean shouldSyncWith(ServerPlayer player) {
      return player.distanceToSqr(this.grabbed) <= 6400.0;
   }

   public void writeSyncPacket(FriendlyByteBuf buf, ServerPlayer recipient) {
      boolean notGrabbing = this.attacker == null;
      buf.writeBoolean(notGrabbing);
      if (!notGrabbing) {
         buf.writeVarInt(this.attacker.getId());
         buf.writeVarInt(this.duration);
         buf.writeDouble(this.distance);
         buf.writeDouble(this.verticalOffset);
      }
   }

   public void applySyncPacket(FriendlyByteBuf buf) {
      if (buf.readBoolean()) {
         this.attacker = null;
         this.duration = 0;
      } else {
         this.attacker = this.grabbed.level().getEntity(buf.readVarInt());
         this.duration = buf.readVarInt();
         this.distance = buf.readDouble();
         this.verticalOffset = buf.readDouble();
      }
   }

   @Override
   public void readFromNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      }
   }

   @Override
   public void writeToNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      }
   }

   @Override
   public Entity getGrabbed() {
      return this.grabbed;
   }

   @Override
   public Entity getAttacker() {
      return this.attacker;
   }

   @Override
   public int getDuration() {
      return this.duration;
   }
}
