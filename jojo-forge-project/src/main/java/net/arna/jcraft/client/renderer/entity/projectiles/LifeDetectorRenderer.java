package net.arna.jcraft.client.renderer.entity.projectiles;

import java.util.UUID;
import lombok.NonNull;
import mod.azure.azurelib.render.AzLayerRenderer;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import mod.azure.azurelib.render.entity.AzEntityRendererPipeline;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.renderer.BaseModelRenderer;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.projectile.LifeDetectorEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

@OnlyIn(Dist.CLIENT)
public class LifeDetectorRenderer extends AbstractEntityRenderer<LifeDetectorEntity> {
   public static final String ID = "detector";
   private static final RenderType RENDER_TYPE = RenderType.eyes(JCraft.id("textures/entity/%s.png".formatted("detector")));

   public LifeDetectorRenderer(@NonNull Context context) {
      super(
         context,
         () -> new AbstractEntityRenderer.EntityAnimator("detector"),
         b -> b.setRenderType(RENDER_TYPE).setModelRenderer((pc, layer) -> new BaseModelRenderer<LifeDetectorEntity>((AzEntityRendererPipeline)pc, layer) {
                  @Override
                  protected void midRender(@NonNull AzRendererPipelineContext<UUID, LifeDetectorEntity> pc) {
                     if (pc == null) {
                        throw new NullPointerException("pc is marked non-null but is null");
                     } else {
                        ProjectileModelRenderer.faceRotationInverted(pc.poseStack(), (Entity)pc.animatable(), pc.partialTick());
                     }
                  }
               }),
         "detector"
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   public boolean shouldShowName(@NotNull LifeDetectorEntity entity) {
      return false;
   }

   public int getBlockLightLevel(@NonNull LifeDetectorEntity entity, @NonNull BlockPos pos) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else if (pos == null) {
         throw new NullPointerException("pos is marked non-null but is null");
      } else {
         return 15;
      }
   }
}
