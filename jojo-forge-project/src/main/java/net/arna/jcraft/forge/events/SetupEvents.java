package net.arna.jcraft.forge.events;

import dev.architectury.platform.Platform;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.registry.JItemPropertiesRegistry;
import net.arna.jcraft.common.argumenttype.AttackArgumentType;
import net.arna.jcraft.common.argumenttype.SpecArgumentType;
import net.arna.jcraft.common.argumenttype.StandArgumentType;
import net.arna.jcraft.forge.capability.impl.entity.GrabCapability;
import net.arna.jcraft.forge.capability.impl.entity.TimeStopCapability;
import net.arna.jcraft.forge.capability.impl.living.BombTrackerCapability;
import net.arna.jcraft.forge.capability.impl.living.CooldownsCapability;
import net.arna.jcraft.forge.capability.impl.living.GunslingerCapability;
import net.arna.jcraft.forge.capability.impl.living.HamonCapability;
import net.arna.jcraft.forge.capability.impl.living.HitPropertyCapability;
import net.arna.jcraft.forge.capability.impl.living.MiscCapability;
import net.arna.jcraft.forge.capability.impl.living.SpecCapability;
import net.arna.jcraft.forge.capability.impl.living.StandCapability;
import net.arna.jcraft.forge.capability.impl.living.VampireCapability;
import net.arna.jcraft.forge.capability.impl.player.PhCapability;
import net.arna.jcraft.forge.capability.impl.world.ShockwaveHandlerCapability;
import net.minecraft.commands.synchronization.ArgumentTypeInfos;
import net.minecraft.commands.synchronization.SingletonArgumentInfo;
import net.minecraft.core.registries.Registries;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import net.minecraftforge.registries.RegisterEvent;

@EventBusSubscriber(
   bus = Bus.MOD,
   modid = "jcraft"
)
public class SetupEvents {
   @SubscribeEvent
   public static void registerCapabilities(RegisterCapabilitiesEvent event) {
      event.register(PhCapability.class);
      event.register(SpecCapability.class);
      event.register(GrabCapability.class);
      event.register(TimeStopCapability.class);
      event.register(BombTrackerCapability.class);
      event.register(CooldownsCapability.class);
      event.register(HitPropertyCapability.class);
      event.register(MiscCapability.class);
      event.register(StandCapability.class);
      event.register(HamonCapability.class);
      event.register(VampireCapability.class);
      event.register(GunslingerCapability.class);
      event.register(ShockwaveHandlerCapability.class);
   }

   @SubscribeEvent(
      priority = EventPriority.LOW
   )
   public static void register(RegisterEvent event) {
      if (event.getRegistryKey() == Registries.ITEM && Platform.getEnv() == Dist.CLIENT) {
         JItemPropertiesRegistry.registerItemProperties();
      }

      if (event.getRegistryKey() == Registries.COMMAND_ARGUMENT_TYPE) {
         SingletonArgumentInfo<StandArgumentType> standArgInfo = SingletonArgumentInfo.contextFree(StandArgumentType::stand);
         ArgumentTypeInfos.registerByClass(StandArgumentType.class, standArgInfo);
         event.register(Registries.COMMAND_ARGUMENT_TYPE, JCraft.id("stand"), () -> standArgInfo);
         SingletonArgumentInfo<SpecArgumentType> specArgInfo = SingletonArgumentInfo.contextFree(SpecArgumentType::spec);
         ArgumentTypeInfos.registerByClass(SpecArgumentType.class, specArgInfo);
         event.register(Registries.COMMAND_ARGUMENT_TYPE, JCraft.id("spec"), () -> specArgInfo);
         SingletonArgumentInfo<AttackArgumentType> attackArgInfo = SingletonArgumentInfo.contextFree(AttackArgumentType::attack);
         ArgumentTypeInfos.registerByClass(AttackArgumentType.class, attackArgInfo);
         event.register(Registries.COMMAND_ARGUMENT_TYPE, JCraft.id("attack"), () -> attackArgInfo);
      }
   }
}
