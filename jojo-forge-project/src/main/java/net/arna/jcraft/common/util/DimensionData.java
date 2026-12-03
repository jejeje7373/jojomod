package net.arna.jcraft.common.util;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class DimensionData {
   private final LivingEntity user;
   @Nullable
   private Vec3 pos = null;
   private final ResourceKey<Level> worldKey;
   private int timer = 300;

   public DimensionData(LivingEntity user, ResourceKey<Level> worldKey, int timer) {
      this.user = user;
      this.worldKey = worldKey;
      this.timer = timer;
   }

   public DimensionData(LivingEntity user, @Nullable Vec3 pos, ResourceKey<Level> worldKey) {
      this.user = user;
      this.pos = pos;
      this.worldKey = worldKey;
   }

   public DimensionData(LivingEntity user, @Nullable Vec3 pos, ResourceKey<Level> worldKey, int timer) {
      this.user = user;
      this.pos = pos;
      this.worldKey = worldKey;
      if (timer <= 0) {
         throw new IllegalArgumentException("timer must be positive!");
      } else {
         this.timer = timer;
      }
   }

   public void decreaseTimer() {
      this.timer--;
   }

   public LivingEntity getUser() {
      return this.user;
   }

   @Nullable
   public Vec3 getPos() {
      return this.pos;
   }

   public ResourceKey<Level> getWorldKey() {
      return this.worldKey;
   }

   public int getTimer() {
      return this.timer;
   }

   public void setPos(@Nullable Vec3 pos) {
      this.pos = pos;
   }

   public void setTimer(int timer) {
      this.timer = timer;
   }

   @Override
   public boolean equals(Object o) {
      if (o == this) {
         return true;
      } else if (!(o instanceof DimensionData other)) {
         return false;
      } else if (!other.canEqual(this)) {
         return false;
      } else if (this.getTimer() != other.getTimer()) {
         return false;
      } else {
         Object this$user = this.getUser();
         Object other$user = other.getUser();
         if (this$user == null ? other$user == null : this$user.equals(other$user)) {
            Object this$pos = this.getPos();
            Object other$pos = other.getPos();
            if (this$pos == null ? other$pos == null : this$pos.equals(other$pos)) {
               Object this$worldKey = this.getWorldKey();
               Object other$worldKey = other.getWorldKey();
               return this$worldKey == null ? other$worldKey == null : this$worldKey.equals(other$worldKey);
            } else {
               return false;
            }
         } else {
            return false;
         }
      }
   }

   protected boolean canEqual(Object other) {
      return other instanceof DimensionData;
   }

   @Override
   public int hashCode() {
      int PRIME = 59;
      int result = 1;
      result = result * 59 + this.getTimer();
      Object $user = this.getUser();
      result = result * 59 + ($user == null ? 43 : $user.hashCode());
      Object $pos = this.getPos();
      result = result * 59 + ($pos == null ? 43 : $pos.hashCode());
      Object $worldKey = this.getWorldKey();
      return result * 59 + ($worldKey == null ? 43 : $worldKey.hashCode());
   }

   @Override
   public String toString() {
      return "DimensionData(user=" + this.getUser() + ", pos=" + this.getPos() + ", worldKey=" + this.getWorldKey() + ", timer=" + this.getTimer() + ")";
   }
}
