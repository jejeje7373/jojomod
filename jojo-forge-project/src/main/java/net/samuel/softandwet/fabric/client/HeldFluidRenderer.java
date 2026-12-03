package net.samuel.softandwet.fabric.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.function.Function;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;

public final class HeldFluidRenderer {
   private static Function<SoftAndWetBubbleEntity, HeldFluidRenderer.Visual> visualProvider = bubble -> null;

   public static void setVisualProvider(Function<SoftAndWetBubbleEntity, HeldFluidRenderer.Visual> provider) {
      visualProvider = provider;
   }

   private HeldFluidRenderer() {
   }

   public static void render(SoftAndWetBubbleEntity bubble, PoseStack pose, MultiBufferSource buffers, int light) {
      Fluid fluid = bubble.getStoredFluid();
      HeldFluidRenderer.Visual visual = visualProvider.apply(bubble);
      if (visual != null) {
         FluidState state = fluid.defaultFluidState();
         TextureAtlasSprite sprite = visual.sprite();
         int color = visual.color();
         boolean lava = state.is(FluidTags.LAVA);
         VertexConsumer vertices = buffers.getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
         float[][][] faces = new float[][][]{
            {{-0.32F, -0.32F, -0.32F}, {-0.32F, 0.32F, -0.32F}, {0.32F, 0.32F, -0.32F}, {0.32F, -0.32F, -0.32F}},
            {{0.32F, -0.32F, 0.32F}, {0.32F, 0.32F, 0.32F}, {-0.32F, 0.32F, 0.32F}, {-0.32F, -0.32F, 0.32F}},
            {{-0.32F, -0.32F, 0.32F}, {-0.32F, 0.32F, 0.32F}, {-0.32F, 0.32F, -0.32F}, {-0.32F, -0.32F, -0.32F}},
            {{0.32F, -0.32F, -0.32F}, {0.32F, 0.32F, -0.32F}, {0.32F, 0.32F, 0.32F}, {0.32F, -0.32F, 0.32F}},
            {{-0.32F, 0.32F, -0.32F}, {-0.32F, 0.32F, 0.32F}, {0.32F, 0.32F, 0.32F}, {0.32F, 0.32F, -0.32F}},
            {{-0.32F, -0.32F, 0.32F}, {-0.32F, -0.32F, -0.32F}, {0.32F, -0.32F, -0.32F}, {0.32F, -0.32F, 0.32F}}
         };
         float[][] normals = new float[][]{
            {0.0F, 0.0F, -1.0F}, {0.0F, 0.0F, 1.0F}, {-1.0F, 0.0F, 0.0F}, {1.0F, 0.0F, 0.0F}, {0.0F, 1.0F, 0.0F}, {0.0F, -1.0F, 0.0F}
         };

         for (int face = 0; face < faces.length; face++) {
            for (int corner = 0; corner < 4; corner++) {
               float[] point = faces[face][corner];
               float[] normal = normals[face];
               vertices.vertex(pose.last().pose(), point[0], point[1], point[2])
                  .color((float)(color >> 16 & 0xFF) / 255.0F, (float)(color >> 8 & 0xFF) / 255.0F, (float)(color & 0xFF) / 255.0F, lava ? 1.0F : 0.75F)
                  .uv(corner < 2 ? sprite.getU0() : sprite.getU1(), corner != 0 && corner != 3 ? sprite.getV0() : sprite.getV1())
                  .overlayCoords(OverlayTexture.NO_OVERLAY)
                  .uv2(lava ? 15728880 : light)
                  .normal(pose.last().normal(), normal[0], normal[1], normal[2])
                  .endVertex();
            }
         }
      }
   }

   public static record Visual(TextureAtlasSprite sprite, int color) {
   }
}
