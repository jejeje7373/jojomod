package com.jojo.mod.client.renderer.layer;

import com.jojo.mod.JojoMod;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent.AddLayers;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import net.minecraftforge.registries.ForgeRegistries;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.MOD,
   value = {Dist.CLIENT}
)
public final class JojoClientRenderLayers {
   private JojoClientRenderLayers() {
   }

   @SubscribeEvent
   public static void onAddLayers(AddLayers event) {
      addFrozenLayersToEntityRenderers(event);
      addHorseSpinLayer(event);
      addPlayerLayers(event, "default");
      addPlayerLayers(event, "slim");
   }

   private static void addHorseSpinLayer(AddLayers event) {
      if ((Object)event.getRenderer(EntityType.HORSE) instanceof LivingEntityRenderer<?, ?> livingRenderer) {
         ((LivingEntityRenderer<Horse, HorseModel<Horse>>)livingRenderer)
            .addLayer(new SpinHorseGoldenRotationLayer((RenderLayerParent<Horse, HorseModel<Horse>>)livingRenderer));
         JojoMod.LOGGER.info("[SpinHorseGoldenRotationLayer] Registered for vanilla horses");
      } else {
         JojoMod.LOGGER.warn("[SpinHorseGoldenRotationLayer] Missing vanilla horse renderer");
      }
   }

   private static void addFrozenLayersToEntityRenderers(AddLayers event) {
      int count = 0;

      for (EntityType<?> entityType : ForgeRegistries.ENTITY_TYPES.getValues()) {
         if (entityType != EntityType.PLAYER && (Object)event.getRenderer((EntityType)entityType) instanceof LivingEntityRenderer<?, ?> livingRenderer) {
            addFrozenLayer(livingRenderer);
            count++;
         }
      }

      JojoMod.LOGGER.info("[VampireFrozenBodyTintLayer] Registered for {} living entity renderers", count);
   }

   private static void addPlayerLayers(AddLayers event, String skinName) {
      PlayerRenderer renderer = (PlayerRenderer)event.getSkin(skinName);
      if (renderer == null) {
         JojoMod.LOGGER.warn("[JojoClientRenderLayers] Missing player renderer skin: {}", skinName);
      } else {
         renderer.addLayer(new VampireFrozenBodyTintLayer(renderer));
         renderer.addLayer(new VampireFreezerHandCaptureLayer(renderer));
         renderer.addLayer(new SpinPlayerVfxCaptureLayer(renderer, "slim".equals(skinName)));
         renderer.addLayer(new TuskAct3BentArmLayer(renderer, "slim".equals(skinName)));
         renderer.addLayer(new TuskDarkDeterminationEyeLayer(renderer));
         renderer.addLayer(new TuskAct4VRotationRingLayer(renderer, "slim".equals(skinName)));
         renderer.addLayer(new TuskAct1PalmCaptureLayer(renderer));
         renderer.addLayer(new TuskHerbalTeaHeldItemLayer(renderer));
         renderer.addLayer(new VampireLaserHeadCaptureLayer(renderer));
         renderer.addLayer(new StoneMaskChromaticPlayerLayer(renderer));
         renderer.addLayer(new StoneMaskTrackedHandMaskLayer(renderer));
         renderer.addLayer(new StoneMaskHeadLayer(renderer));
         renderer.addLayer(new TuskAct4VPlayerStencilLayer(renderer));
         renderer.addLayer(new RoadRollerMudaRushPlayerArmLayer(renderer));
         JojoMod.LOGGER.info("[JojoClientRenderLayers] Registered for skin: {}", skinName);
      }
   }

   private static void addFrozenLayer(LivingEntityRenderer renderer) {
      renderer.addLayer(new VampireFrozenBodyTintLayer(renderer));
   }
}
