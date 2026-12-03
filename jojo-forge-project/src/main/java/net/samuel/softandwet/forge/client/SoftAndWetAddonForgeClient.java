package net.samuel.softandwet.forge.client;

import dev.architectury.event.events.client.ClientGuiEvent;
import dev.architectury.event.events.client.ClientTickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory;
import net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers;
import net.minecraftforge.client.event.ModelEvent.RegisterAdditional;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.samuel.softandwet.SoftAndWetAddon;
import net.samuel.softandwet.fabric.client.HeldFluidRenderer;
import net.samuel.softandwet.fabric.client.PlunderHud;
import net.samuel.softandwet.fabric.client.SmoothTntRenderer;
import net.samuel.softandwet.fabric.client.SoftAndWetBubbleRenderer;
import net.samuel.softandwet.fabric.client.SoftAndWetClientConfig;
import net.samuel.softandwet.fabric.client.SoftAndWetClientControls;
import net.samuel.softandwet.fabric.client.SoftAndWetClientNetworking;
import net.samuel.softandwet.fabric.client.SoftAndWetConfigScreen;
import net.samuel.softandwet.fabric.client.SoftAndWetPlayerAnimations;
import net.samuel.softandwet.fabric.client.SoftAndWetStandRenderer;
import net.samuel.softandwet.registry.SoftAndWetRegistries;

@EventBusSubscriber(
   value = {Dist.CLIENT},
   bus = Bus.MOD,
   modid = "jcraft_soft_and_wet_addon"
)
public final class SoftAndWetAddonForgeClient {
   private SoftAndWetAddonForgeClient() {
   }

   @SubscribeEvent
   public static void setup(FMLClientSetupEvent event) {
      ModLoadingContext.get().registerExtensionPoint(ConfigScreenFactory.class, () -> new ConfigScreenFactory(SoftAndWetConfigScreen::new));
      event.enqueueWork(() -> {
         HeldFluidRenderer.setVisualProvider(bubble -> {
            FluidState state = bubble.getStoredFluid().defaultFluidState();
            IClientFluidTypeExtensions extension = IClientFluidTypeExtensions.of(state);
            ResourceLocation texture = extension.getStillTexture(state, bubble.level(), bubble.blockPosition());
            if (texture == null) {
               return null;
            } else {
               TextureAtlasSprite sprite = (TextureAtlasSprite)Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(texture);
               return new HeldFluidRenderer.Visual(sprite, extension.getTintColor(state, bubble.level(), bubble.blockPosition()));
            }
         });
         SoftAndWetClientConfig.load();
         SoftAndWetPlayerAnimations.register();
         SoftAndWetClientNetworking.register();
         ClientGuiEvent.RENDER_HUD.register(PlunderHud::render);
         PlunderHud.registerChatOverlay();
         ClientTickEvent.CLIENT_POST.register(SoftAndWetClientControls::tick);
      });
   }

   @SubscribeEvent
   public static void renderers(RegisterRenderers event) {
      event.registerEntityRenderer(EntityType.TNT, SmoothTntRenderer::new);
      event.registerEntityRenderer((EntityType)SoftAndWetRegistries.SOFT_AND_WET_ENTITY.get(), SoftAndWetStandRenderer::new);
      event.registerEntityRenderer((EntityType)SoftAndWetRegistries.SOFT_AND_WET_GO_BEYOND_ENTITY.get(), context -> new SoftAndWetStandRenderer(context, true));
      event.registerEntityRenderer((EntityType)SoftAndWetRegistries.BUBBLE.get(), SoftAndWetBubbleRenderer::new);
      event.registerEntityRenderer((EntityType)SoftAndWetRegistries.BUBBLE_TRAP_ENTITY.get(), SoftAndWetBubbleRenderer::new);
      event.registerEntityRenderer((EntityType)SoftAndWetRegistries.BUBBLE_COLLECT_HELD_ENTITY.get(), SoftAndWetBubbleRenderer::new);
   }

   @SubscribeEvent
   public static void additionalModels(RegisterAdditional event) {
      for (String stand : new String[]{"soft_and_wet", "soft_and_wet_go_beyond"}) {
         for (int skin = 0; skin < 4; skin++) {
            event.register(new ModelResourceLocation(SoftAndWetAddon.jcraftId("stand_disc_" + stand + "_" + skin), "inventory"));
         }
      }
   }
}
