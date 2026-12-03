package net.samuel.softandwet.fabric.client;

import dev.architectury.event.events.client.ClientGuiEvent;
import dev.architectury.event.events.client.ClientGuiEvent.ScreenRenderPost;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.samuel.softandwet.common.BubbleKind;
import net.samuel.softandwet.common.stand.SoftAndWetStandEntity;
import net.samuel.softandwet.registry.SoftAndWetRegistries;
import net.samuel.softandwet.util.PlunderPlayerState;
import net.samuel.softandwet.util.SpinSoftAndWetSwapHandler;

public final class PlunderHud {
   private PlunderHud() {
   }

   public static void registerChatOverlay() {
      ClientGuiEvent.RENDER_POST.register((ScreenRenderPost)(screen, graphics, mouseX, mouseY, partialTick) -> {
         if (screen instanceof ChatScreen) {
            render(graphics, partialTick);
         }
      });
   }

   public static void render(GuiGraphics graphics, float partialTick) {
      Minecraft client = Minecraft.getInstance();
      if (client.player != null && !client.options.hideGui && !client.player.isSpectator()) {
         StandEntity active = JUtils.getStand(client.player);
         if (active instanceof SoftAndWetStandEntity
            || active == null
               && SoftAndWetClientConfig.get().plunderWithoutStand
               && SpinSoftAndWetSwapHandler.isSoftAndWetType(JComponentPlatformUtils.getStandComponent(client.player).getType())) {
            BubbleKind selected = active instanceof SoftAndWetStandEntity stand ? stand.getSelectedBubbleKind() : PlunderPlayerState.selected(client.player);
            int x = client.getWindow().getGuiScaledWidth() / 2;
            boolean goBeyond = active instanceof SoftAndWetStandEntity standx
               ? standx.isGoBeyondForm()
               : JComponentPlatformUtils.getStandComponent(client.player).getType() == SoftAndWetRegistries.SOFT_AND_WET_GO_BEYOND.get();
            int y = textY(client.getWindow().getGuiScaledHeight(), goBeyond, client.gui.overlayMessageTime > 0);
            Component label = Component.translatable("hud.softandwet.plunder", new Object[]{selected.displayName()});
            int halfWidth = client.font.width(label) / 2;
            graphics.pose().pushPose();
            graphics.pose().translate(0.0, 0.0, 400.0);
            graphics.fill(x - halfWidth - 3, y - 2, x + halfWidth + 3, y + 9 + 2, -805306368);
            graphics.drawCenteredString(client.font, label, x, y, selected.color());
            graphics.pose().popPose();
         }
      }
   }

   static int textY(int height, boolean goBeyond, boolean actionBar) {
      return height - (goBeyond ? 98 : 78) - (actionBar ? 12 : 0);
   }
}
