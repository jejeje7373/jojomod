package net.arna.jcraft.common.component.impl.living;

import com.jojo.mod.mob.StandMobSupport;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.registry.JAdvancementTriggerRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

public class CommonStandComponentImpl implements CommonStandComponent {
   private final Entity entity;
   private StandEntity<?, ?> stand;
   private StandType type;
   private int skin;
   private boolean tagged;

   public CommonStandComponentImpl(Entity entity) {
      this.entity = entity;
   }

   @Override
   public void setTypeAndSkin(@Nullable StandType type, int skin, boolean loading) {
      if (type == JStandTypeRegistry.THE_WORLD.get()
         || type == JStandTypeRegistry.SHADOW_THE_WORLD.get()
         || type == JStandTypeRegistry.THE_WORLD_OVER_HEAVEN.get()) {
         type = (StandType)JStandTypeRegistry.NONE.get();
      }

      if (this.entity.level().isClientSide || !(this.entity instanceof Player) || JCraft.getExclusiveStandsData().switchStand(this.type, type)) {
         if (!StandTypeUtil.isNone(type) && this.entity instanceof ServerPlayer player) {
            if (!loading) {
               JUtils.maySendStandAboutInfo(player);
            }

            JAdvancementTriggerRegistry.OBTAINED_STAND.trigger(player, type);
         }

         this.type = type;
         this.skin = skin;
         this.sync(this.entity);
         StandMobSupport.onJCraftStandComponentChanged(this.entity, type);
      }
   }

   @Override
   public void setSkin(int skin) {
      if (this.type != null) {
         this.skin = Mth.clamp(skin, 0, this.type.getData().getInfo().getSkinCount() - 1);
         this.sync(this.entity);
      }
   }

   @Override
   public void setStand(@Nullable StandEntity<?, ?> stand) {
      this.stand = stand;
      this.sync(this.entity);
   }

   @Nullable
   @Override
   public StandType getType() {
      if (this.type == null && this.stand != null) {
         JCraft.LOGGER.warn("StandType of {} is null despite non-null stand {}", this.stand.getUser(), this.stand);
      }

      return this.type;
   }

   @Nullable
   @Override
   public StandEntity<?, ?> getStand() {
      if (this.stand != null && !this.stand.isAlive()) {
         this.setStand(null);
      }

      if (this.entity.getFirstPassenger() instanceof StandEntity<?, ?> passenger && this.stand != passenger) {
         this.setStand(passenger);
      }

      return this.stand;
   }

   @Override
   public void setTagged(boolean tagged) {
      this.tagged = tagged;
      this.sync(this.entity);
   }

   public void sync(Entity entity) {
   }

   @Override
   public void readFromNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         this.type = StandTypeUtil.readFromNBT(tag, "Type");
         this.skin = tag.getInt("Skin");
         this.tagged = tag.getBoolean("Tagged");
      }
   }

   @Override
   public void writeToNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         tag.putString("Type", this.type == null ? "" : this.type.getId().toString());
         tag.putInt("Skin", this.skin);
         tag.putBoolean("Tagged", this.tagged);
      }
   }

   public void applySyncPacket(FriendlyByteBuf buf) {
      Entity entity = buf.readBoolean() ? this.entity.level().getEntity(buf.readVarInt()) : null;
      if (entity == null || entity instanceof StandEntity) {
         this.stand = (StandEntity<?, ?>)entity;
      }
   }

   public void writeSyncPacket(FriendlyByteBuf buf, ServerPlayer recipient) {
      buf.writeBoolean(this.stand != null);
      if (this.stand != null) {
         buf.writeVarInt(this.stand.getId());
      }
   }

   @Override
   public int getSkin() {
      return this.skin;
   }

   @Override
   public boolean isTagged() {
      return this.tagged;
   }
}
