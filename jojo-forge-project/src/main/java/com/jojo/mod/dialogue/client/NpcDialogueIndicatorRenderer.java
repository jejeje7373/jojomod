package com.jojo.mod.dialogue.client;

import com.jojo.mod.client.npc.ClientNpcSpeechState;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Matrix4f;

/**
 * Renders a discreet floating speech-bubble indicator above smart NPCs when the player is within ~6 blocks
 * and the NPC is available to talk (not in combat, fleeing, cinematic-frozen, or already conversing).
 */
@EventBusSubscriber(modid = "jojo", bus = Bus.FORGE, value = Dist.CLIENT)
public final class NpcDialogueIndicatorRenderer {
   private static final double MAX_INDICATOR_DIST_SQ = 36.0; // 6 blocks

   private NpcDialogueIndicatorRenderer() {
   }

   @SubscribeEvent
   public static void onRenderLivingPost(RenderLivingEvent.Post<LivingEntity, ?> event) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null || mc.player == null || mc.screen != null) {
         return;
      }
      if (!(event.getEntity() instanceof AbstractSmartNpcEntity npc)) {
         return;
      }
      if (!npc.isAlive() || npc.isInvisible()) {
         return;
      }
      if (!npc.isDialogueAvailableClient()) {
         return;
      }
      if (npc.distanceToSqr(mc.player) > MAX_INDICATOR_DIST_SQ) {
         return;
      }
      if (ClientNpcSpeechState.getActiveBubble(npc.getId(), mc.level.getGameTime()) != null) {
         return;
      }

      Font font = mc.font;
      EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
      float bob = Mth.sin(((float)npc.tickCount + event.getPartialTick()) * 0.14F) * 0.045F;

      PoseStack poseStack = event.getPoseStack();
      poseStack.pushPose();
      try {
         poseStack.translate(0.0, npc.getBbHeight() + 0.50 + bob, 0.0);
         poseStack.mulPose(dispatcher.cameraOrientation());
         poseStack.scale(-0.022F, -0.022F, 0.022F);

         Matrix4f matrix = poseStack.last().pose();
         MultiBufferSource buffer = event.getMultiBufferSource();
         int packedLight = event.getPackedLight();

         Component icon = Component.literal("···");
         float tx = -font.width(icon) / 2.0F;
         font.drawInBatch(icon, tx, -4.0F, 0xFFF3C969, false, matrix, buffer, Font.DisplayMode.NORMAL, 0xA8181210, packedLight);
      } finally {
         poseStack.popPose();
      }
   }
}
