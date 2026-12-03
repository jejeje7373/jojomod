package net.arna.jcraft.client.rendering.handler;

import com.mojang.blaze3d.vertex.PoseStack;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.rendering.api.PostEffect;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.joml.Vector3f;

public class MandomRewindShaderHandler extends StandShaderHandler {
   public static final MandomRewindShaderHandler INSTANCE = new MandomRewindShaderHandler();
   private static final PostEffect EFFECT = new PostEffect(JCraft.id("shaders/post/mandom_rewind.json"));
   public int duration = 23;
   public Vector3f shaderColor = new Vector3f(1.0F, 0.2F, 0.6F);

   private MandomRewindShaderHandler() {
      if (INSTANCE != null) {
         throw new IllegalStateException("An instance already exists.");
      }
   }

   @Override
   public void onWorldRendered(@NonNull PoseStack matrices, @NonNull Camera camera, float tickDelta, long nanoTime) {
      if (matrices == null) {
         throw new NullPointerException("matrices is marked non-null but is null");
      } else if (camera == null) {
         throw new NullPointerException("camera is marked non-null but is null");
      } else {
         if (this.renderingEffect) {
            float progress = Math.min(1.0F, ((float)this.ticks + tickDelta) / (float)this.duration);
            float intensity = (float)Math.cos((double)progress * 1.5707963267948966);
            EFFECT.getUniform("Intensity").set(intensity);
            EFFECT.getUniform("Time").set((float)this.ticks * 0.05F + tickDelta * 0.05F);
            EFFECT.getUniform("Color").set(this.shaderColor.x(), this.shaderColor.y(), this.shaderColor.z());
         }
      }
   }

   @Override
   public void renderEffect(float tickDelta) {
      if (this.renderingEffect) {
         EFFECT.render(tickDelta);
      }
   }

   public void tick(Minecraft client) {
      if (!this.shouldRender) {
         this.renderingEffect = false;
      } else {
         if (!this.renderingEffect) {
            this.ticks = 0;
            this.renderingEffect = true;
         }

         this.ticks++;
         if (this.ticks > this.duration) {
            this.renderingEffect = false;
            this.shouldRender = false;
         }
      }
   }
}
