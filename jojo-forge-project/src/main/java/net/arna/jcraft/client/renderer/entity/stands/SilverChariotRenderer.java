package net.arna.jcraft.client.renderer.entity.stands;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.UUID;
import lombok.NonNull;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.client.renderer.entity.layer.AbstractRenderLayer;
import net.arna.jcraft.client.renderer.entity.layer.SCRapierLayer;
import net.arna.jcraft.common.entity.stand.SilverChariotEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

@OnlyIn(Dist.CLIENT)
public class SilverChariotRenderer extends StandEntityRenderer<SilverChariotEntity> {
   public static final ResourceLocation MODEL = JCraft.id("geo/silver_chariot.geo.json");
   private static final ResourceLocation ARMORLESS_TEXTURE = JCraft.id("textures/entity/stands/silver_chariot/no_armor.png");
   private static final ResourceLocation[] POSSESSED_TEXTURES = new ResourceLocation[]{
      JCraft.id("textures/entity/stands/silver_chariot/possessed0.png"),
      JCraft.id("textures/entity/stands/silver_chariot/possessed1.png"),
      JCraft.id("textures/entity/stands/silver_chariot/possessed2.png"),
      JCraft.id("textures/entity/stands/silver_chariot/possessed3.png")
   };

   public SilverChariotRenderer(@NonNull Context context) {
      super(
         context,
         b -> b.addRenderLayer(new SilverChariotRenderer.SCAfterimageLayer())
               .addRenderLayer(new SCRapierLayer())
               .addRenderLayer(new StandEntityRenderer.StandHandItemsRenderLayer<>())
               .setRenderType(SilverChariotRenderer::renderType),
         sc -> MODEL,
         SilverChariotRenderer::getTexture,
         (StandType)JStandTypeRegistry.SILVER_CHARIOT.get(),
         false,
         false,
         0.0F,
         0.0F,
         90.0F
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   @NotNull
   private static RenderType renderType(@NonNull SilverChariotEntity sc) {
      if (sc == null) {
         throw new NullPointerException("sc is marked non-null but is null");
      } else {
         return renderTypeOf(sc, getTexture(sc));
      }
   }

   private static ResourceLocation getTexture(SilverChariotEntity sc) {
      SilverChariotEntity.Mode mode = sc.getMode();
      if (mode == SilverChariotEntity.Mode.ARMORLESS) {
         return ARMORLESS_TEXTURE;
      } else {
         return mode == SilverChariotEntity.Mode.POSSESSED ? POSSESSED_TEXTURES[sc.getSkin()] : StandEntityRenderer.getTextureLocation(sc);
      }
   }

   private static class SCAfterimageLayer extends AbstractRenderLayer<SilverChariotEntity> {
      @Override
      public void render(@NonNull AzRendererPipelineContext<UUID, SilverChariotEntity> pc) {
         if (pc == null) {
            throw new NullPointerException("pc is marked non-null but is null");
         } else {
            SilverChariotEntity animatable = (SilverChariotEntity)pc.animatable();
            PoseStack poseStack = pc.poseStack();
            if (animatable.getMode() == SilverChariotEntity.Mode.ARMORLESS && animatable.hasUser()) {
               Vec3 velocity = JUtils.deltaPos(animatable);
               LivingEntity user = animatable.getUser();
               if (user == null) {
                  return;
               }

               for (int i = 0; i < 3; i++) {
                  float offsetScale = (float)(-(i + 1)) / 2.5F;
                  double y = velocity.y;
                  if (-0.2 < -y && y < 0.2) {
                     y = 0.0;
                  }

                  poseStack.pushPose();
                  poseStack.translate(velocity.x * (double)offsetScale, y * (double)offsetScale, velocity.z * (double)offsetScale);
                  pc.setAlpha((float)(3 - i) / 3.0F);
                  pc.rendererPipeline().reRender(pc);
                  poseStack.popPose();
               }
            }
         }
      }
   }
}
