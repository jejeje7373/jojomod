package net.arna.jcraft.forge.capability.impl.living;

import dev.architectury.networking.NetworkManager;
import dev.architectury.networking.NetworkManager.Side;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.component.impl.player.CommonSpecComponentImpl;
import net.arna.jcraft.forge.JNetworkingForge;
import net.arna.jcraft.forge.capability.api.JCapability;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.entity.player.PlayerEvent.StartTracking;

public class SpecCapability extends CommonSpecComponentImpl implements JCapability {
   public static ResourceLocation SPEC_S2C = JCraft.id("spec_s2c");
   public static ResourceLocation SPEC_C2S = JCraft.id("spec_c2s");
   public static Capability<SpecCapability> CAPABILITY = CapabilityManager.get(new CapabilityToken<SpecCapability>() {
   });

   public SpecCapability(LivingEntity livingEntity) {
      super(livingEntity);
   }

   @Override
   public void sync(Entity entity) {
      super.sync(entity);
      if (entity != null) {
         syncEntityCapability(entity);
      }
   }

   public static void syncEntityCapability(Entity entity) {
      if (entity instanceof Player living) {
         JNetworkingForge.sendPackets(living, SPEC_S2C, SPEC_C2S, getCapability(living));
      }
   }

   public static void syncEntityCapability(StartTracking event) {
      if (event.getEntity() instanceof Player && event.getEntity().level() instanceof ServerLevel) {
         syncEntityCapability(event.getEntity());
      }
   }

   public CompoundTag serializeNBT() {
      CompoundTag tag = new CompoundTag();
      super.writeToNbt(tag);
      return tag;
   }

   public void deserializeNBT(CompoundTag tag) {
      super.readFromNbt(tag);
   }

   public static LazyOptional<SpecCapability> getCapabilityOptional(LivingEntity livingEntity) {
      return livingEntity.getCapability(CAPABILITY);
   }

   public static SpecCapability getCapability(LivingEntity livingEntity) {
      return (SpecCapability)livingEntity.getCapability(CAPABILITY).orElse(new SpecCapability(livingEntity));
   }

   public static void initServer() {
      NetworkManager.registerReceiver(Side.C2S, SPEC_C2S, (buf, context) -> {
         int id = buf.readInt();
         CompoundTag nbt = buf.readNbt();
         if (context.getPlayer().level().getEntity(id) instanceof Player player) {
            getCapabilityOptional(player).ifPresent(c -> c.deserializeNBT(nbt));
         }
      });
   }
}
