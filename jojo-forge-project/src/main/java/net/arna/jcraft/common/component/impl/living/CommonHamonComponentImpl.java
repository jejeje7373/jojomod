package net.arna.jcraft.common.component.impl.living;

import java.util.UUID;
import lombok.NonNull;
import net.arna.jcraft.api.component.living.CommonHamonComponent;
import net.arna.jcraft.common.spec.HamonSpec;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public class CommonHamonComponentImpl implements CommonHamonComponent {
   private final LivingEntity entity;
   private float hamonCharge = 0.0F;
   private boolean hamonizeReady = false;
   private UUID lastZoomPunched;
   private int lastZoomPunchedTick = -2147483648;
   private UUID lastSendoed;
   private int lastSendoedTick = -2147483648;
   private UUID lastSendoAired;
   private int lastSendoAiredTick = -2147483648;
   private UUID lastStomped;
   private int lastStompedTick = -2147483648;
   private int activeLesson;
   private final int[] lessonTicks = new int[6];

   public CommonHamonComponentImpl(LivingEntity entity) {
      this.entity = entity;
   }

   @Override
   public void setHamonCharge(float charge) {
      this.hamonCharge = charge;
      this.sync(this.entity);
   }

   @Override
   public void setHamonizeReady(boolean ready) {
      this.hamonizeReady = ready;
      this.sync(this.entity);
   }

   @Override
   public void setLastZoomPunched(@NonNull UUID lastZoomPunched) {
      if (lastZoomPunched == null) {
         throw new NullPointerException("lastZoomPunched is marked non-null but is null");
      } else {
         this.lastZoomPunched = lastZoomPunched;
         this.lastZoomPunchedTick = 0;
      }
   }

   @Override
   public void increaseLastZoomPunchedTick() {
      this.lastZoomPunchedTick++;
   }

   @Override
   public void resetLastZoomPunched() {
      this.lastZoomPunched = null;
      this.lastZoomPunchedTick = -2147483648;
   }

   @Override
   public void setLastSendoed(@NonNull UUID lastSendoed) {
      if (lastSendoed == null) {
         throw new NullPointerException("lastSendoed is marked non-null but is null");
      } else {
         this.lastSendoed = lastSendoed;
         this.lastSendoedTick = 0;
      }
   }

   @Override
   public void increaseLastSendoedTick() {
      this.lastSendoedTick++;
   }

   @Override
   public void resetLastSendoed() {
      this.lastSendoed = null;
      this.lastSendoedTick = -2147483648;
   }

   @Override
   public void setLastSendoAired(@NonNull UUID lastSendoAired) {
      if (lastSendoAired == null) {
         throw new NullPointerException("lastSendoAired is marked non-null but is null");
      } else {
         this.lastSendoAired = lastSendoAired;
         this.lastSendoAiredTick = 0;
      }
   }

   @Override
   public void increaseLastSendoAiredTick() {
      this.lastSendoAiredTick++;
   }

   @Override
   public void resetLastSendoAired() {
      this.lastSendoAired = null;
      this.lastSendoAiredTick = -2147483648;
   }

   @Override
   public void setLastStomped(@NonNull UUID lastStomped) {
      if (lastStomped == null) {
         throw new NullPointerException("lastStomped is marked non-null but is null");
      } else {
         this.lastStomped = lastStomped;
         this.lastStompedTick = 0;
      }
   }

   @Override
   public void increaseLastStompedTick() {
      this.lastStompedTick++;
   }

   @Override
   public void resetLastStomped() {
      this.lastStomped = null;
      this.lastStompedTick = -2147483648;
   }

   @Override
   public int getLessonTicks(int lesson) {
      return lesson > 0 && lesson <= 6 ? this.lessonTicks[lesson - 1] : 0;
   }

   @Override
   public void resetLessonTicks(int lesson) {
      if (lesson > 0 && lesson <= 6) {
         this.lessonTicks[lesson - 1] = 0;
      }
   }

   public void sync(Entity entity) {
   }

   public boolean shouldSyncWith(ServerPlayer player) {
      return true;
   }

   public void writeSyncPacket(FriendlyByteBuf buf, ServerPlayer recipient) {
      buf.writeFloat(this.hamonCharge);
      buf.writeBoolean(this.hamonizeReady);
   }

   public void applySyncPacket(FriendlyByteBuf buf) {
      this.hamonCharge = buf.readFloat();
      this.hamonizeReady = buf.readBoolean();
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

   public void tick() {
      if (!this.entity.level().isClientSide()) {
         if ((this.hamonCharge > 0.0F || this.hamonizeReady) && !(JUtils.getSpec(this.entity) instanceof HamonSpec)) {
            this.hamonCharge = 0.0F;
            this.hamonizeReady = false;
            this.sync(this.entity);
         }

         if (this.activeLesson > 0 && this.activeLesson <= 6) {
            this.lessonTicks[this.activeLesson - 1]++;
         }
      }
   }

   @Override
   public float getHamonCharge() {
      return this.hamonCharge;
   }

   @Override
   public boolean isHamonizeReady() {
      return this.hamonizeReady;
   }

   @Override
   public UUID getLastZoomPunched() {
      return this.lastZoomPunched;
   }

   @Override
   public int getLastZoomPunchedTick() {
      return this.lastZoomPunchedTick;
   }

   @Override
   public UUID getLastSendoed() {
      return this.lastSendoed;
   }

   @Override
   public int getLastSendoedTick() {
      return this.lastSendoedTick;
   }

   @Override
   public UUID getLastSendoAired() {
      return this.lastSendoAired;
   }

   @Override
   public int getLastSendoAiredTick() {
      return this.lastSendoAiredTick;
   }

   @Override
   public UUID getLastStomped() {
      return this.lastStomped;
   }

   @Override
   public int getLastStompedTick() {
      return this.lastStompedTick;
   }

   @Override
   public int getActiveLesson() {
      return this.activeLesson;
   }

   @Override
   public void setActiveLesson(int activeLesson) {
      this.activeLesson = activeLesson;
   }
}
