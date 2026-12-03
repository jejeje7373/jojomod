package com.jojo.mod.client.debug;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class VampireAttackHitboxDebugRenderer {
   private static final List<VampireAttackHitboxDebugRenderer.DebugBox> BOXES = new ArrayList<>();

   private VampireAttackHitboxDebugRenderer() {
   }

   public static void addBox(AABB box, boolean finisher, int durationTicks) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null && box != null) {
         long expiresAt = minecraft.level.getGameTime() + (long)Math.max(1, durationTicks);
         BOXES.add(new VampireAttackHitboxDebugRenderer.DebugBox(box, finisher, expiresAt));
      }
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      if (event.getStage() == Stage.AFTER_ENTITIES) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null && !BOXES.isEmpty()) {
            long now = minecraft.level.getGameTime();
            BOXES.removeIf(box -> box.expiresAt <= now);
            if (!BOXES.isEmpty()) {
               if (minecraft.getEntityRenderDispatcher().shouldRenderHitBoxes()) {
                  PoseStack poseStack = event.getPoseStack();
                  Vec3 cameraPosition = minecraft.gameRenderer.getMainCamera().getPosition();
                  BufferSource bufferSource = minecraft.renderBuffers().bufferSource();
                  VertexConsumer vertexConsumer = bufferSource.getBuffer(RenderType.lines());
                  poseStack.pushPose();
                  poseStack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);
                  Iterator<VampireAttackHitboxDebugRenderer.DebugBox> iterator = BOXES.iterator();

                  while (iterator.hasNext()) {
                     VampireAttackHitboxDebugRenderer.DebugBox debugBox = iterator.next();
                     if (debugBox.expiresAt <= now) {
                        iterator.remove();
                     } else if (debugBox.finisher) {
                        LevelRenderer.renderLineBox(poseStack, vertexConsumer, debugBox.box, 1.0F, 0.18F, 0.05F, 1.0F);
                     } else {
                        LevelRenderer.renderLineBox(poseStack, vertexConsumer, debugBox.box, 1.0F, 0.85F, 0.15F, 1.0F);
                     }
                  }

                  poseStack.popPose();
                  bufferSource.endBatch(RenderType.lines());
               }
            }
         }
      }
   }

   private static record DebugBox(AABB box, boolean finisher, long expiresAt) {
   }
}
