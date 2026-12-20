package com.jojo.mod.client.npc;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Matrix4f;

@EventBusSubscriber(modid = "jojo", bus = Bus.FORGE, value = Dist.CLIENT)
public final class NpcSpeechBubbleRenderer {
   private NpcSpeechBubbleRenderer() {
   }

   @SubscribeEvent
   public static void onRenderLivingPost(RenderLivingEvent.Post<LivingEntity, ?> event) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null || mc.player == null) {
         return;
      }
      LivingEntity entity = event.getEntity();
      if (entity == mc.player || entity.distanceToSqr(mc.player) > 484.0) {
         return;
      }
      ClientNpcSpeechState.SpeechBubble bubble = ClientNpcSpeechState.getActiveBubble(entity.getId(), mc.level.getGameTime());
      if (bubble == null) {
         return;
      }

      Font font = mc.font;
      EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
      List<FormattedCharSequence> lines = font.split(Component.literal(bubble.text()), 145);
      int lineCount = Math.min(3, Math.max(1, lines.size()));
      int maxWidth = 0;
      for (int i = 0; i < lineCount; i++) {
         maxWidth = Math.max(maxWidth, font.width(lines.get(i)));
      }
      int boxW = maxWidth + 10;
      int boxH = lineCount * 10 + 6;

      PoseStack poseStack = event.getPoseStack();
      poseStack.pushPose();
      poseStack.translate(0.0, entity.getBbHeight() + 0.72, 0.0);
      poseStack.mulPose(dispatcher.cameraOrientation());
      poseStack.scale(-0.022F, -0.022F, 0.022F);

      Matrix4f matrix = poseStack.last().pose();
      MultiBufferSource buffer = event.getMultiBufferSource();
      int packedLight = event.getPackedLight();

      int x0 = -boxW / 2;
      int y0 = -boxH;

      // Dark translucent bubble + subtle gold border rendered via drawInBatch background + lines
      for (int i = 0; i < lineCount; i++) {
         FormattedCharSequence line = lines.get(i);
         int lineW = font.width(line);
         float tx = -lineW / 2.0F;
         float ty = (float)(y0 + 3 + i * 10);
         font.drawInBatch(line, tx, ty, 0xFFFDF6E3, false, matrix, buffer, Font.DisplayMode.NORMAL, 0xB8141018, packedLight);
      }
      if (lines.size() > 0 && !bubble.speakerLabel().isEmpty()) {
         // Thin speaker label tag right above the text
         Component header = Component.literal(bubble.speakerLabel());
         float hx = -font.width(header) / 2.0F;
         font.drawInBatch(header, hx, (float)(y0 - 9), 0xFFE5B84B, false, matrix, buffer, Font.DisplayMode.NORMAL, 0xB8141018, packedLight);
      }

      poseStack.popPose();
   }
}
