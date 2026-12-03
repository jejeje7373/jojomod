package net.arna.jcraft.client.renderer.item;

import com.mojang.blaze3d.vertex.PoseStack;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.common.item.StandDiscItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

public class StandDiscItemRenderer {
   public static void render(
      ItemStack stack, ItemDisplayContext displayContext, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay
   ) {
      poseStack.popPose();
      poseStack.pushPose();
      ItemStack renderStack = new ItemStack(Blocks.DIRT);
      StandType type = StandDiscItem.getStandType(stack);
      int skin = StandDiscItem.getSkin(stack);
      ResourceLocation modelLoc = StandTypeUtil.isNone(type) ? JCraft.id("stand_disc") : type.getId().withPath(p -> "stand_disc_%s_%s".formatted(p, skin));
      BakedModel model = Minecraft.getInstance().getModelManager().getModel(new ModelResourceLocation(modelLoc, "inventory"));
      Minecraft.getInstance().getItemRenderer().render(renderStack, displayContext, false, poseStack, buffer, packedLight, packedOverlay, model);
   }
}
