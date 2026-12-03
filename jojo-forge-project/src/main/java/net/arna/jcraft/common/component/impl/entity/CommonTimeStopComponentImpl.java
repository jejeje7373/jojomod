package net.arna.jcraft.common.component.impl.entity;

import lombok.NonNull;
import net.arna.jcraft.api.component.entity.CommonTimeStopComponent;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

public class CommonTimeStopComponentImpl implements CommonTimeStopComponent {
   private final Entity entity;
   private int ticks;
   private Vec3 totalVelocity = Vec3.ZERO;

   public CommonTimeStopComponentImpl(Entity entity) {
      this.entity = entity;
   }

   @Override
   public void setTicks(int ticks) {
      if (this.ticks <= 0) {
         this.totalVelocity = Vec3.ZERO;
      }

      this.ticks = ticks;
      this.sync(this.entity);
   }

   public void sync(Entity entity) {
   }

   @Override
   public void addTotalVelocity(Vec3 vel) {
      this.totalVelocity = this.totalVelocity.add(vel);
   }

   @Override
   public void tick(CallbackInfo ci) {
      if (this.ticks > 0) {
         JUtils.stopTick(this.entity);

         for (Entity passenger : this.entity.getPassengers()) {
            JUtils.stopTick(passenger);
         }

         this.ticks--;
         if (this.ticks == 0 && this.totalVelocity.lengthSqr() > 0.01) {
            Vec3i localUp = GravityChangerAPI.getGravityDirection(this.entity).getOpposite().getNormal();
            double upX = this.entity.getX() + (double)localUp.getX() * 0.1;
            double upY = this.entity.getY() + (double)localUp.getY() * 0.1;
            double upZ = this.entity.getZ() + (double)localUp.getZ() * 0.1;
            this.entity.teleportToWithTicket(upX, upY, upZ);
            this.entity.setOnGround(false);
            JUtils.addVelocity(this.entity, this.totalVelocity.x, this.totalVelocity.y, this.totalVelocity.z);
         }

         ci.cancel();
      }
   }

   @Override
   public void readFromNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         this.ticks = tag.getInt("Ticks");
      }
   }

   @Override
   public void writeToNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         tag.putInt("Ticks", this.ticks);
      }
   }

   public Entity getEntity() {
      return this.entity;
   }

   @Override
   public int getTicks() {
      return this.ticks;
   }

   public Vec3 getTotalVelocity() {
      return this.totalVelocity;
   }
}
