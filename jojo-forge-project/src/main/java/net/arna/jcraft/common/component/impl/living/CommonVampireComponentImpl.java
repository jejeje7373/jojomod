package net.arna.jcraft.common.component.impl.living;

import net.arna.jcraft.api.component.living.CommonVampireComponent;
import net.arna.jcraft.common.food.IFoodData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodData;

public abstract class CommonVampireComponentImpl implements CommonVampireComponent {
   private final LivingEntity entity;
   private FoodData foodData = null;
   private boolean isVampire = false;
   private float blood = 20.0F;
   private byte healCount = 0;
   private int regenTick = 0;
   private int starveTick = 0;
   public static final int MIN_REGEN_BLOOD = 16;

   public CommonVampireComponentImpl(LivingEntity entity) {
      this.entity = entity;
      if (entity instanceof IFoodData iFoodData) {
         this.foodData = iFoodData.getFoodData();
      }
   }

   public void tick() {
   }

   @Override
   public void setBlood(float blood) {
      this.blood = Mth.clamp(blood, 0.0F, 20.0F);
      this.sync(this.entity);
   }

   @Override
   public boolean isVampire() {
      return false;
   }

   @Override
   public void setVampire(boolean b) {
      if (b != this.isVampire) {
         this.isVampire = b;
         this.sync(this.entity);
      }
   }

   public void sync(Entity entity) {
   }

   public boolean shouldSyncWith(ServerPlayer player) {
      return player == this.entity;
   }

   public void writeSyncPacket(FriendlyByteBuf buf, ServerPlayer recipient) {
      buf.writeFloat(this.blood);
      buf.writeBoolean(this.isVampire);
   }

   public void applySyncPacket(FriendlyByteBuf buf) {
      this.blood = buf.readFloat();
      this.isVampire = buf.readBoolean();
   }

   @Override
   public void readFromNbt(CompoundTag tag) {
      this.blood = tag.getFloat("Blood");
      this.isVampire = tag.getBoolean("Vampire");
   }

   @Override
   public void writeToNbt(CompoundTag tag) {
      tag.putFloat("Blood", this.blood);
      tag.putBoolean("Vampire", this.isVampire);
   }

   @Override
   public float getBlood() {
      return this.blood;
   }
}
