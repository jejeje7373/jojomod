package net.arna.jcraft.client.renderer.entity.ge;

import lombok.NonNull;
import mod.azure.azurelib.render.entity.AzEntityRendererConfig;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.GERScorpionEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class GERScorpionRenderer extends AbstractEntityRenderer<GERScorpionEntity> {
   public static final String ID = "gerscorpion";
   private static final ResourceLocation ROCK = JCraft.id("textures/entity/rock.png");
   private static final ResourceLocation TEXTURE = JCraft.id("textures/entity/gerscorpion.png");

   public GERScorpionRenderer(@NonNull Context context) {
      super(
         AzEntityRendererConfig.<GERScorpionEntity>builder(entity -> JCraft.id("geo/%s.geo.json".formatted("gerscorpion")), entity -> entity.isRock() ? ROCK : TEXTURE)
            .setAnimatorProvider(() -> new AbstractEntityRenderer.EntityAnimator<>("gerscorpion"))
            .build(),
         context
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }
}
