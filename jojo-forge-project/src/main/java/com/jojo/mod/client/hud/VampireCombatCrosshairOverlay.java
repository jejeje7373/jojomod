package com.jojo.mod.client.hud;

import com.jojo.mod.client.camera.CombatShoulderCamera;
import com.jojo.mod.client.camera.TuskAct4VHitCutsceneCamera;
import com.jojo.mod.client.camera.VampireBloodsuckingCutsceneCamera;
import com.jojo.mod.client.camera.VampireWeakUltimateCutsceneCamera;
import com.jojo.mod.client.cinematic.RaceCinematicClientState;
import com.jojo.mod.client.event.RoadRollerClientMovement;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent.Post;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class VampireCombatCrosshairOverlay {
   private static final ResourceLocation VANILLA_ICONS = new ResourceLocation("textures/gui/icons.png");

   private VampireCombatCrosshairOverlay() {
   }

   @SubscribeEvent
   public static void onRenderOverlayPost(Post event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null && !minecraft.options.hideGui) {
         if (CombatShoulderCamera.shouldUseShoulderCamera(minecraft)
            && !RaceCinematicClientState.isActive()
            && !RoadRollerClientMovement.isLocalSequenceActive()
            && !VampireBloodsuckingCutsceneCamera.isActive()
            && !VampireWeakUltimateCutsceneCamera.isActive()
            && !TuskAct4VHitCutsceneCamera.isActive()) {
            if (event.getOverlay() != null && event.getOverlay().id() != null) {
               if ("crosshair".equals(event.getOverlay().id().getPath())) {
                  GuiGraphics graphics = event.getGuiGraphics();
                  int centerX = minecraft.getWindow().getGuiScaledWidth() / 2;
                  int centerY = minecraft.getWindow().getGuiScaledHeight() / 2;
                  RenderSystem.enableBlend();
                  RenderSystem.defaultBlendFunc();
                  graphics.blit(VANILLA_ICONS, centerX - 7, centerY - 7, 0, 0, 15, 15);
                  RenderSystem.disableBlend();
               }
            }
         }
      }
   }
}
