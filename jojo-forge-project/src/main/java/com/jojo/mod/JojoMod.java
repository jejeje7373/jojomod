package com.jojo.mod;

import com.jojo.mod.entity.ai.ModSmartBrainRegistry;
import com.jojo.mod.mob.ModCustomMobs;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.registry.ModCreativeTabs;
import com.jojo.mod.registry.ModEntities;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.registry.ModSounds;
import com.mojang.logging.LogUtils;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod("jojo")
public class JojoMod {
   public static final String MOD_ID = "jojo";
   public static final Logger LOGGER = LogUtils.getLogger();

   public JojoMod() {
      IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
      ModItems.register(modEventBus);
      ModEntities.register(modEventBus);
      ModSounds.register(modEventBus);
      ModCreativeTabs.register(modEventBus);
      ModCustomMobs.register(modEventBus);
      ModSmartBrainRegistry.register(modEventBus);
      com.jojo.mod.registry.ModStructures.register(modEventBus);
      ModNetwork.register();
      LOGGER.info("JOJO Mod Loaded!");
   }
}
