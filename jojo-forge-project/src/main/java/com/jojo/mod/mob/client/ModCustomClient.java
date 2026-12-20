package com.jojo.mod.mob.client;

import com.jojo.mod.mob.ModCustomMobs;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.MOD,
   value = {Dist.CLIENT}
)
public final class ModCustomClient {
   private ModCustomClient() {
   }

   @SubscribeEvent
   public static void onRegisterRenderers(RegisterRenderers var0) {
      var0.registerEntityRenderer((EntityType)ModCustomMobs.STAND_USER.get(), HumanStandUserRenderer::new);
      var0.registerEntityRenderer((EntityType)ModCustomMobs.DIO_BOSS.get(), DioBossRenderer::new);
      var0.registerEntityRenderer((EntityType)ModCustomMobs.SBR_REGISTRAR.get(), SbrRegistrarRenderer::new);
      var0.registerEntityRenderer((EntityType)ModCustomMobs.STEVEN_STEEL.get(), StevenSteelRenderer::new);
      var0.registerEntityRenderer((EntityType)ModCustomMobs.SBR_STABLE_MASTER.get(), SbrStableMasterRenderer::new);
      FukoClientSupport.onRegisterRenderers(var0);
      var0.registerEntityRenderer((EntityType)ModCustomMobs.GYRO_ZEPPELI.get(), GyroZeppeliRenderer::new);
      var0.registerEntityRenderer((EntityType)ModCustomMobs.YEFRI.get(), YefriRenderer::new);
      var0.registerEntityRenderer((EntityType)ModCustomMobs.HABITANT.get(), HabitantRenderer::new);
   }
}
