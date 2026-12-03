package com.jojo.mod.client.debug;

import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.entity.TheWorldStandEntity;
import com.jojo.mod.stand.entity.TuskStandEntity;
import com.jojo.mod.stand.theworld.TheWorldRushGeometry;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.world.entity.player.Player;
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
public final class TheWorldRushHitboxDebugRenderer {
   private static final double SEARCH_RADIUS = 160.0;

   private TheWorldRushHitboxDebugRenderer() {
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      if (event.getStage() == Stage.AFTER_ENTITIES) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null && minecraft.player != null && minecraft.getEntityRenderDispatcher().shouldRenderHitBoxes()) {
            List<AbstractStandEntity> rushingStands = minecraft.level
               .getEntitiesOfClass(
                  AbstractStandEntity.class,
                  minecraft.player.getBoundingBox().inflate(160.0),
                  standx -> (standx instanceof TheWorldStandEntity || standx instanceof TuskStandEntity tusk && tusk.getAct() == 4)
                        && standx.isAlive()
                        && !standx.isRemoved()
                        && (standx.getActionState() == StandActionState.PUNCH_RUSH || standx.getActionState() == StandActionState.KICK_RUSH)
               );
            if (!rushingStands.isEmpty()) {
               PoseStack poseStack = event.getPoseStack();
               Vec3 cameraPosition = minecraft.gameRenderer.getMainCamera().getPosition();
               BufferSource buffers = minecraft.renderBuffers().bufferSource();
               VertexConsumer lines = buffers.getBuffer(RenderType.lines());
               poseStack.pushPose();
               poseStack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);

               for (AbstractStandEntity stand : rushingStands) {
                  Player owner = stand.getOwnerPlayer();
                  if (owner != null) {
                     boolean kick = stand.getActionState() == StandActionState.KICK_RUSH;
                     TheWorldRushGeometry.RushFrame frame = TheWorldRushGeometry.renderFrame(owner, stand, event.getPartialTick(), kick);

                     for (AABB hitbox : TheWorldRushGeometry.rushHitboxes(frame, kick)) {
                        if (stand instanceof TuskStandEntity) {
                           LevelRenderer.renderLineBox(poseStack, lines, hitbox, 1.0F, 0.18F, 0.6F, 1.0F);
                        } else if (kick) {
                           LevelRenderer.renderLineBox(poseStack, lines, hitbox, 1.0F, 0.22F, 0.06F, 1.0F);
                        } else {
                           LevelRenderer.renderLineBox(poseStack, lines, hitbox, 1.0F, 0.84F, 0.12F, 1.0F);
                        }
                     }
                  }
               }

               poseStack.popPose();
               buffers.endBatch(RenderType.lines());
            }
         }
      }
   }
}
