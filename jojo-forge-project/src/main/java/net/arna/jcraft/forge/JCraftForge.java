package net.arna.jcraft.forge;

import dev.architectury.event.events.common.TickEvent.ServerLevelTick;
import dev.architectury.platform.forge.EventBuses;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.events.EntityTickEvent;
import net.arna.jcraft.forge.capability.impl.entity.GrabCapability;
import net.arna.jcraft.forge.capability.impl.entity.GravityCapability;
import net.arna.jcraft.forge.capability.impl.living.BombTrackerCapability;
import net.arna.jcraft.forge.capability.impl.living.CooldownsCapability;
import net.arna.jcraft.forge.capability.impl.living.GravityShiftCapability;
import net.arna.jcraft.forge.capability.impl.living.HamonCapability;
import net.arna.jcraft.forge.capability.impl.living.HitPropertyCapability;
import net.arna.jcraft.forge.capability.impl.living.MiscCapability;
import net.arna.jcraft.forge.capability.impl.living.VampireCapability;
import net.arna.jcraft.forge.capability.impl.world.ShockwaveHandlerCapability;
import net.arna.jcraft.forge.loot.JForgeLootModifiers;
import net.arna.jcraft.platform.forge.JPermsPlatformImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.Bindings;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.server.permission.events.PermissionGatherEvent.Nodes;
import net.minecraftforge.server.permission.nodes.PermissionNode;

@Mod("jcraft")
public final class JCraftForge {
   public JCraftForge(FMLJavaModLoadingContext ctx) {
      IEventBus modBus = ctx.getModEventBus();
      IEventBus forgeBus = (IEventBus)Bindings.getForgeBus().get();
      EventBuses.registerModEventBus("jcraft", modBus);
      JCraft.init();
      modBus.addListener(this::onInitializeCommon);
      forgeBus.addListener(this::registerPermissions);
      JForgeLootModifiers.register(modBus);
      JNetworkingForge.initServer();
      EntityTickEvent.ENTITY_PRE.register(JCraftForge::tickEntityCaps);
      ServerLevelTick.SERVER_LEVEL_POST.register(JCraftForge::tickWorldCaps);
   }

   @SubscribeEvent
   public void onInitializeCommon(FMLCommonSetupEvent event) {
      JCraft.postInit();
   }

   public static void tickWorldCaps(Level world) {
      ShockwaveHandlerCapability.getCapability(world).tick();
   }

   public static void tickEntityCaps(Entity entity) {
      GrabCapability.getCapability(entity).tick();
      GravityCapability.getCapability(entity).tick();
      if (entity instanceof LivingEntity living) {
         GravityShiftCapability.getCapability(living).tick();
         BombTrackerCapability.getCapability(living).tick();
         CooldownsCapability.getCapability(living).tick();
         HitPropertyCapability.getCapability(living).tick();
         MiscCapability.getCapability(living).tick();
         HamonCapability.getCapability(living).tick();
         VampireCapability.getCapability(living).tick();
      }
   }

   private void registerPermissions(Nodes event) {
      JPermsPlatformImpl.gatherNodes(nodes -> event.addNodes(nodes.toArray(PermissionNode[]::new)));
   }
}
