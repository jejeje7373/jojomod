package net.arna.jcraft.client.rendering.handler;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import lombok.NonNull;
import net.arna.jcraft.client.rendering.skybox.CrimsonSkyBoxCool;
import net.arna.jcraft.client.rendering.skybox.SkyBoxManager;
import net.arna.jcraft.common.util.BlockInfo;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

public class CrimsonShaderHandler extends StandShaderHandler {
   public static final CrimsonShaderHandler INSTANCE = new CrimsonShaderHandler();
   public long effectLength = 0L;
   public List<BlockInfo> list = new ArrayList<>();

   @Override
   public void onWorldRendered(@NonNull PoseStack matrices, @NonNull Camera camera, float tickDelta, long nanoTime) {
      if (matrices == null) {
         throw new NullPointerException("matrices is marked non-null but is null");
      } else if (camera == null) {
         throw new NullPointerException("camera is marked non-null but is null");
      } else {
         if (this.renderingEffect) {
            Level world = camera.getEntity().level();
            if (this.list.isEmpty()) {
               this.list = JUtils.collectBlockInfo(world, camera.getBlockPosition(), 8);
            }

            BlockRenderDispatcher manager = Minecraft.getInstance().getBlockRenderer();
            BufferSource consumer = Minecraft.getInstance().renderBuffers().bufferSource();

            for (BlockInfo info : this.list) {
               matrices.pushPose();
               matrices.translate(
                  (double)info.pos().getX() - camera.getPosition().x,
                  (double)info.pos().getY() - camera.getPosition().y,
                  (double)info.pos().getZ() - camera.getPosition().z
               );
               manager.getModelRenderer()
                  .tesselateBlock(
                     world,
                     manager.getBlockModel(info.state()),
                     info.state(),
                     info.pos(),
                     matrices,
                     consumer.getBuffer(ItemBlockRenderTypes.getChunkRenderType(info.state())),
                     true,
                     RandomSource.create(),
                     info.state().getSeed(info.pos()),
                     OverlayTexture.NO_OVERLAY
                  );
               matrices.popPose();
            }
         }
      }
   }

   public void tick(Minecraft client) {
      SkyBoxManager skyboxManager = SkyBoxManager.getInstance();
      if (this.shouldRender) {
         if (!this.renderingEffect) {
            this.ticks = 0;
            this.renderingEffect = true;
            skyboxManager.setEnabled(true);
            skyboxManager.setCurrentSkyBox(new CrimsonSkyBoxCool());
         }

         this.ticks++;
         if (this.hasFinishedAnimation()) {
            this.renderingEffect = false;
            this.shouldRender = false;
            skyboxManager.setCurrentSkyBox(null);
            skyboxManager.setEnabled(false);
            this.list.clear();
         }
      } else {
         this.renderingEffect = false;
         skyboxManager.setCurrentSkyBox(null);
         skyboxManager.setEnabled(false);
         this.list.clear();
      }
   }

   private boolean hasFinishedAnimation() {
      return (long)this.ticks > this.effectLength;
   }

   @Override
   public void renderEffect(float tickDelta) {
   }
}
