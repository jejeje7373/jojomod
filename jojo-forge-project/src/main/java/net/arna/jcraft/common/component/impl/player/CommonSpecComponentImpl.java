package net.arna.jcraft.common.component.impl.player;

import com.jojo.mod.mob.StandMobSupport;
import lombok.NonNull;
import net.arna.jcraft.api.component.player.CommonSpecComponent;
import net.arna.jcraft.api.registry.JAdvancementTriggerRegistry;
import net.arna.jcraft.api.registry.JSpecTypeRegistry;
import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.api.spec.SpecType;
import net.arna.jcraft.api.spec.SpecTypeUtil;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

public abstract class CommonSpecComponentImpl implements CommonSpecComponent {
   protected final LivingEntity user;
   private SpecType type = (SpecType)JSpecTypeRegistry.NONE.get();
   private JSpec<?, ?> spec;

   public CommonSpecComponentImpl(LivingEntity livingEntity) {
      this.user = livingEntity;
   }

   @Override
   public SpecType getType() {
      return this.type;
   }

   @Override
   public void setType(SpecType type) {
      this.setTypeRaw(type, false);
      this.sync(this.user);
   }

   private void setTypeRaw(SpecType type, boolean loading) {
      if (type == JSpecTypeRegistry.VAMPIRE.get()) {
         type = (SpecType)JSpecTypeRegistry.NONE.get();
      }

      this.type = type;
      this.spec = type == null ? null : type.createSpec(this.user);
      if (!SpecTypeUtil.isNone(type) && this.user instanceof ServerPlayer player) {
         if (!loading) {
            JUtils.maySendSpecAboutInfo(player);
         }

         JAdvancementTriggerRegistry.OBTAINED_SPEC.trigger(player, type);
      }

      StandMobSupport.onJCraftSpecComponentChanged(this.user, type);
   }

   @Nullable
   @Override
   public JSpec<?, ?> getSpec() {
      return this.spec;
   }

   public void sync(Entity entity) {
   }

   @Override
   public void readFromNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         SpecType type = SpecTypeUtil.readFromNBT(tag, "Type");
         this.setTypeRaw(type, true);
      }
   }

   @Override
   public void writeToNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         if (this.type != null) {
            tag.putString("Type", this.type.getId().toString());
         }
      }
   }

   public boolean shouldSyncWith(ServerPlayer player) {
      return player == this.user;
   }
}
