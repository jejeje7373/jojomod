package com.jojo.mod.client.renderer.stand;

import com.jojo.mod.registry.ModEntities;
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
public final class StandClientRenderers {
   private StandClientRenderers() {
   }

   @SubscribeEvent
   public static void onRegisterRenderers(RegisterRenderers event) {
      event.registerEntityRenderer((EntityType)ModEntities.THE_WORLD_STAND.get(), TheWorldStandRenderer::new);
      event.registerEntityRenderer((EntityType)ModEntities.THROWN_KNIFE.get(), ThrownKnifeRenderer::new);
      event.registerEntityRenderer((EntityType)ModEntities.STEEL_BALL_PROJECTILE.get(), SteelBallProjectileRenderer::new);
      event.registerEntityRenderer((EntityType)ModEntities.TUSK_STAND.get(), TuskStandRenderer::new);
      event.registerEntityRenderer((EntityType)ModEntities.TUSK_NAIL_PROJECTILE.get(), TuskNailProjectileRenderer::new);
      event.registerEntityRenderer((EntityType)ModEntities.TUSK_ROTATION_HOLE.get(), TuskRotationHoleRenderer::new);
      event.registerEntityRenderer((EntityType)ModEntities.ROAD_ROLLER.get(), RoadRollerRenderer::new);
   }
}
