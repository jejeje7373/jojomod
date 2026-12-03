package net.arna.jcraft.common.component.impl.living;

import java.util.Random;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public class CommonHitPropertyComponentImpl implements CommonHitPropertyComponent {
   protected final Entity entity;
   protected long endHitAnimTime = 0L;
   protected CommonHitPropertyComponent.HitAnimation hitAnimation = null;
   protected Vec3 randomRotation = Vec3.ZERO;
   protected final Random random;

   public CommonHitPropertyComponentImpl(Entity entity) {
      this.entity = entity;
      this.random = new Random();
   }

   @Override
   public long endHitAnimTime() {
      return this.endHitAnimTime - this.entity.level().getGameTime();
   }

   @Override
   public void setHitAnimation(CommonHitPropertyComponent.HitAnimation hitAnimation, int duration) {
      this.hitAnimation = hitAnimation;
      this.endHitAnimTime = this.entity.level().getGameTime() + (long)duration;
      this.sync(this.entity);
   }

   public void tick() {
   }

   public void sync(Entity entity) {
   }

   public boolean shouldSyncWith(ServerPlayer player) {
      return player.distanceToSqr(this.entity) <= 6400.0;
   }

   public void writeSyncPacket(FriendlyByteBuf buf, ServerPlayer recipient) {
      buf.writeVarLong(this.endHitAnimTime);
      if (this.endHitAnimTime > 0L) {
         buf.writeVarInt(this.hitAnimation.ordinal());
      }
   }

   public void applySyncPacket(FriendlyByteBuf buf) {
      this.endHitAnimTime = buf.readVarLong();
      if (this.endHitAnimTime > 0L) {
         this.hitAnimation = CommonHitPropertyComponent.HitAnimation.values()[buf.readVarInt()];
      }

      this.randomRotation = new Vec3(this.random.nextGaussian(), this.random.nextGaussian(), this.random.nextGaussian());
   }

   @Override
   public void readFromNbt(CompoundTag tag) {
      if (!tag.isEmpty()) {
         this.endHitAnimTime = tag.getLong("EndTime");
         this.hitAnimation = CommonHitPropertyComponent.HitAnimation.values()[tag.getInt("AnimIndex")];
      }
   }

   @Override
   public void writeToNbt(CompoundTag tag) {
      if (this.hitAnimation != null) {
         tag.putLong("EndTime", this.endHitAnimTime);
         tag.putInt("AnimIndex", this.hitAnimation.ordinal());
      }
   }

   @Override
   public CommonHitPropertyComponent.HitAnimation getHitAnimation() {
      return this.hitAnimation;
   }

   @Override
   public Vec3 getRandomRotation() {
      return this.randomRotation;
   }
}
