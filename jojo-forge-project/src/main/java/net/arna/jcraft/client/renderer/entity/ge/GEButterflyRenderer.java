package net.arna.jcraft.client.renderer.entity.ge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.UUID;
import lombok.NonNull;
import mod.azure.azurelib.model.AzBone;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import mod.azure.azurelib.render.layer.AzBlockAndItemLayer;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.GEButterflyEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class GEButterflyRenderer extends AbstractEntityRenderer<GEButterflyEntity> {
   public static final String ID = "gebutterfly";
   private static final RenderType RENDER_TYPE = RenderType.entityTranslucent(JCraft.id("textures/entity/%s.png".formatted("gebutterfly")));

   public GEButterflyRenderer(@NonNull Context context) {
      super(
         context,
         () -> new AbstractEntityRenderer.EntityAnimator("gebutterfly"),
         b -> b.setRenderType(RENDER_TYPE).addRenderLayer(new GEButterflyRenderer.GEButterflyRendererLayer()),
         "gebutterfly"
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   protected static class GEButterflyRendererLayer extends AzBlockAndItemLayer<UUID, GEButterflyEntity> {
      protected ItemStack mainHandItem;

      public void preRender(AzRendererPipelineContext<UUID, GEButterflyEntity> context) {
         super.preRender(context);
         this.mainHandItem = ((GEButterflyEntity)context.animatable()).getItemBySlot(EquipmentSlot.MAINHAND);
      }

      public ItemStack itemStackForBone(AzBone bone, GEButterflyEntity animatable) {
         return bone.getName().equals("base") ? this.mainHandItem : null;
      }

      protected void renderItemForBone(
         AzRendererPipelineContext<UUID, GEButterflyEntity> context, AzBone bone, ItemStack itemStack, GEButterflyEntity animatable
      ) {
         PoseStack poseStack = context.poseStack();
         if (itemStack == this.mainHandItem) {
            poseStack.scale(0.33F, 0.33F, 0.33F);
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            if (itemStack.getItem() instanceof ShieldItem) {
               poseStack.translate(0.0, 0.125, -0.25);
            }
         }

         super.renderItemForBone(context, bone, itemStack, animatable);
      }
   }
}
