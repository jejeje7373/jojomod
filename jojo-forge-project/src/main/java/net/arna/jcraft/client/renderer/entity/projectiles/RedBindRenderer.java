package net.arna.jcraft.client.renderer.entity.projectiles;

import com.mojang.blaze3d.vertex.PoseStack;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.projectile.RedBindEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.NotNull;

public class RedBindRenderer extends AbstractEntityRenderer<RedBindEntity> {
   public static final String ID = "red_bind";
   private static final RenderType RENDER_TYPE = RenderType.eyes(JCraft.id("textures/entity/%s.png".formatted("red_bind")));

   public RedBindRenderer(@NonNull Context context) {
      super(context, () -> new AbstractEntityRenderer.EntityAnimator("red_bind"), b -> b.setPrerenderEntry(pc -> {
            RedBindEntity animatable = (RedBindEntity)pc.animatable();
            PoseStack poseStack = pc.poseStack();
            float xz = animatable.getBoundWidth();
            poseStack.scale(xz, 1.0F, xz);
            return pc;
         }).setRenderType(RENDER_TYPE), "red_bind");
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   public boolean shouldShowName(@NotNull RedBindEntity entity) {
      return false;
   }

   public int getBlockLightLevel(@NonNull RedBindEntity entity, @NonNull BlockPos pos) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else if (pos == null) {
         throw new NullPointerException("pos is marked non-null but is null");
      } else {
         return 15;
      }
   }
}
