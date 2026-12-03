package net.arna.jcraft.forge.events;

import net.arna.jcraft.client.JCraftClient;
import net.arna.jcraft.client.gui.hud.EpitaphOverlay;
import net.arna.jcraft.client.gui.hud.JCraftHudOverlay;
import net.arna.jcraft.client.registry.JEntityModelLayerRegistry;
import net.arna.jcraft.client.registry.JEntityRendererRegister;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions;
import net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   value = {Dist.CLIENT},
   bus = Bus.MOD,
   modid = "jcraft"
)
public class ClientSetupEvents {
   @SubscribeEvent
   public static void registerEntityModelLayers(RegisterLayerDefinitions event) {
      JEntityModelLayerRegistry.init(modelLayerDefinition -> event.registerLayerDefinition(modelLayerDefinition.getKey(), modelLayerDefinition.getValue()));
   }

   @SubscribeEvent
   public static void onInitializeClient(RegisterRenderers event) {
      JEntityRendererRegister.registerEntityRenderers(
         rendererData -> event.registerEntityRenderer((EntityType)rendererData.supplier().get(), rendererData.provider())
      );
   }

   @SubscribeEvent
   public static void registerGuiOverlays(RegisterGuiOverlaysEvent event) {
      event.registerBelow(
         VanillaGuiOverlay.CHAT_PANEL.id(), "hud", (gui, guiGraphics, partialTick, screenWidth, screenHeight) -> JCraftHudOverlay.render(guiGraphics)
      );
      event.registerBelow(
         VanillaGuiOverlay.PLAYER_HEALTH.id(), "epitaph", (gui, guiGraphics, partialTick, screenWidth, screenHeight) -> EpitaphOverlay.render()
      );
   }

   @SubscribeEvent(
      priority = EventPriority.HIGH
   )
   public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
      JCraftClient.registerKeyBindings(event::register);
   }
}
