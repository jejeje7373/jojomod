package net.arna.jcraft.common.component.impl.living;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntRBTreeMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import it.unimi.dsi.fastutil.objects.Object2IntMap.Entry;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.JParticleType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public class CommonCooldownsComponentImpl implements CommonCooldownsComponent {
   public final Object2IntMap<CooldownType> cooldowns = new Object2IntRBTreeMap();
   protected final Object2IntMap<CooldownType> initialDurations = new Object2IntRBTreeMap();
   private final Entity entity;
   public boolean skipSync;

   public CommonCooldownsComponentImpl(@NonNull Entity entity) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else {
         this.entity = entity;
      }
   }

   @Override
   public int getCooldown(CooldownType type) {
      return Math.max(this.cooldowns.getOrDefault(type, 0), 0);
   }

   @Override
   public int getInitialDuration(CooldownType type) {
      return this.initialDurations.getOrDefault(type, 0);
   }

   @Override
   public void setCooldown(CooldownType type, int duration) {
      if (duration == 0) {
         this.clear(type);
      } else {
         if (type.isOverrideNoCooldowns() || JServerConfig.ENABLE_MOVE_COOLDOWNS.getValue()) {
            duration = (int)((float)duration * JServerConfig.COOLDOWN_MULTIPLIER.getValue());
            this.cooldowns.put(type, duration);
            this.initialDurations.put(type, duration);
            this.sync(this.entity);
         }
      }
   }

   @Override
   public void cooldownCancel() {
      if (!this.entity.isSpectator()) {
         if (this.entity instanceof Player player && player.isCreative()) {
            this.clear();
            return;
         }

         if (this.getCooldown(CooldownType.COOLDOWN_CANCEL) <= 0) {
            if (JServerConfig.ENABLE_MOVE_COOLDOWNS.getValue()) {
               this.skipSync = true;

               for (CooldownType type : CooldownType.values()) {
                  if (!type.isNonResettable()) {
                     this.clear(type);
                  }
               }

               this.skipSync = false;
               this.startCooldown(CooldownType.COOLDOWN_CANCEL);
               Vec3 pPos = this.entity.getEyePosition();
               this.entity.level().playSound(null, this.entity, (SoundEvent)JSoundRegistry.COOLDOWN_CANCEL.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
               if (!this.entity.level().isClientSide) {
                  JCraft.createParticle((ServerLevel)this.entity.level(), pPos.x, pPos.y, pPos.z, JParticleType.COOLDOWN_CANCEL);
               }

               this.sync(this.entity);
            }
         }
      }
   }

   @Override
   public void clear(CooldownType type) {
      this.cooldowns.put(type, 0);
      this.initialDurations.put(type, 0);
      this.sync(this.entity);
   }

   @Override
   public void clear() {
      this.skipSync = true;

      for (CooldownType type : CooldownType.values()) {
         this.clear(type);
      }

      this.skipSync = false;
      this.sync(this.entity);
   }

   public void sync(Entity entity) {
   }

   public void tick() {
      boolean isClient = this.entity.level().isClientSide;
      boolean shouldSync = false;
      ObjectIterator var3 = this.cooldowns.object2IntEntrySet().iterator();

      while (var3.hasNext()) {
         Entry<CooldownType> entry = (Entry<CooldownType>)var3.next();
         if ((!isClient || entry.getIntValue() > 1) && entry.getIntValue() > 0) {
            entry.setValue(entry.getIntValue() - 1);
            if (!isClient && entry.getIntValue() <= 0) {
               shouldSync = true;
            }
         }
      }

      if (shouldSync) {
         this.sync(this.entity);
      }
   }

   @Override
   public void readFromNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         readMap(this.cooldowns, tag.getCompound("Cooldowns"));
         readMap(this.initialDurations, tag.getCompound("InitialDurations"));
      }
   }

   private static void readMap(Object2IntMap<CooldownType> map, CompoundTag tag) {
      for (CooldownType type : CooldownType.values()) {
         if (tag.contains(type.name(), 3)) {
            map.put(type, tag.getInt(type.name()));
         } else {
            map.removeInt(type);
         }
      }
   }

   @Override
   public void writeToNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         tag.put("Cooldowns", writeMap(this.cooldowns));
         tag.put("InitialDurations", writeMap(this.initialDurations));
      }
   }

   private static CompoundTag writeMap(Object2IntMap<CooldownType> map) {
      CompoundTag nbt = new CompoundTag();
      map.object2IntEntrySet().forEach(entry -> {
         if (entry.getIntValue() > 0) {
            nbt.putInt(((CooldownType)entry.getKey()).name(), entry.getIntValue());
         }
      });
      return nbt;
   }

   public boolean shouldSyncWith(ServerPlayer player) {
      return player == this.entity;
   }
}
