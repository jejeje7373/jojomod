package net.arna.jcraft.client.renderer.entity.layer;

import java.util.UUID;
import lombok.NonNull;
import mod.azure.azurelib.model.AzBone;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import mod.azure.azurelib.render.layer.AzRenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public abstract class AbstractRenderLayer<T extends Entity> implements AzRenderLayer<UUID, T> {
   protected AbstractRenderLayer() {
   }

   public void preRender(@NonNull AzRendererPipelineContext<UUID, T> pc) {
      if (pc == null) {
         throw new NullPointerException("pc is marked non-null but is null");
      }
   }

   public void render(@NonNull AzRendererPipelineContext<UUID, T> pc) {
      if (pc == null) {
         throw new NullPointerException("pc is marked non-null but is null");
      }
   }

   public void renderForBone(@NonNull AzRendererPipelineContext<UUID, T> pc, @NonNull AzBone bone) {
      if (pc == null) {
         throw new NullPointerException("pc is marked non-null but is null");
      } else if (bone == null) {
         throw new NullPointerException("bone is marked non-null but is null");
      }
   }

   public static <T extends Entity> void setDefaultGlow(@NonNull AzRendererPipelineContext<UUID, T> pc) {
      if (pc == null) {
         throw new NullPointerException("pc is marked non-null but is null");
      } else {
         pc.setPackedLight(15728640);
         pc.setPackedLight(OverlayTexture.NO_OVERLAY);
         pc.setRed(1.0F);
         pc.setGreen(1.0F);
         pc.setBlue(1.0F);
         pc.setAlpha(1.0F);
      }
   }
}
