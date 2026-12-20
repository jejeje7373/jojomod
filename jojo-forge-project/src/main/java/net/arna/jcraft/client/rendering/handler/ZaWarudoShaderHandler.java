package net.arna.jcraft.client.rendering.handler;

import com.jojo.mod.client.effect.TheWorldTimeStopVfx;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.rendering.api.PostEffect;
import net.arna.jcraft.mixin_logic.StillDepthHolder;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

public class ZaWarudoShaderHandler extends StandShaderHandler {
   public static ZaWarudoShaderHandler INSTANCE = new ZaWarudoShaderHandler();
   public final ResourceLocation SHADER_ID = JCraft.id("shaders/post/za_warudo.json");
   public float prevRadius = 0.0F;
   public float radius = 0.0F;
   public long effectLength = 0L;
   @Nullable
   public LivingEntity shaderSourceEntity = null;
   private final PostEffect EFFECT = new PostEffect(this.SHADER_ID, this::setup);

   private void setup(PostEffect effect) {
      Minecraft mc = Minecraft.getInstance();
      effect.setSampler("DepthSampler", ((StillDepthHolder)mc.getMainRenderTarget()).jcraft$getDepthTexture());
      effect.getUniform("ViewPort").set(0, 0, mc.getWindow().getWidth(), mc.getWindow().getHeight());
   }

   @Override
   public void onWorldRendered(@NonNull PoseStack matrices, @NonNull Camera camera, float tickDelta, long nanoTime) {
      if (matrices == null) {
         throw new NullPointerException("matrices is marked non-null but is null");
      } else if (camera == null) {
         throw new NullPointerException("camera is marked non-null but is null");
      } else {
         if (this.renderingEffect) {
            this.EFFECT.getUniform("InverseTransformMatrix").set(getInverseTransformMatrix(this.projectionMatrix));
            Vec3 cameraPos = camera.getPosition();
            this.EFFECT.getUniform("CameraPosition").set((float)cameraPos.x, (float)cameraPos.y, (float)cameraPos.z);
            if (this.shaderSourceEntity != null) {
               this.EFFECT
                  .getUniform("Center")
                  .set(
                     lerp(this.shaderSourceEntity.getX(), this.shaderSourceEntity.xo, tickDelta),
                     lerp(
                        this.shaderSourceEntity.getY() + (double)(this.shaderSourceEntity.getBbHeight() / 2.0F),
                        this.shaderSourceEntity.yo + (double)(this.shaderSourceEntity.getBbHeight() / 2.0F),
                        tickDelta
                     ),
                     lerp(this.shaderSourceEntity.getZ(), this.shaderSourceEntity.zo, tickDelta)
                  );
            }

            this.EFFECT.getUniform("Radius").set(Math.max(0.0F, lerp((double)this.radius, (double)this.prevRadius, tickDelta)));
         }
      }
   }

   public void tick(Minecraft client) {
      if (!this.shouldRender) {
         this.renderingEffect = false;
      } else {
         if (!this.renderingEffect) {
            this.EFFECT.getUniform("OuterSat").set(1.0F);
            this.ticks = 0;
            this.radius = 0.0F;
            this.renderingEffect = true;
         }

         this.ticks++;
         this.prevRadius = this.radius;
         float expansionRate = 4.0F;
         int inversion = 100 / (int)expansionRate;
         if (this.ticks < inversion) {
            this.radius += expansionRate;
         } else if (this.ticks == inversion) {
            this.EFFECT.getUniform("OuterSat").set(0.3F);
         } else if (this.ticks < 2 * inversion) {
            this.radius -= 2.0F * expansionRate;
         }

         if ((long)this.ticks > this.effectLength) {
            this.renderingEffect = false;
            this.shouldRender = false;
         }
      }
   }

   @Override
   public void renderEffect(float tickDelta) {
      if (this.renderingEffect && !TheWorldTimeStopVfx.shouldSuppressTimeStopScreenShader()) {
         this.EFFECT.render(tickDelta);
      }
   }

   private static Matrix4f getInverseTransformMatrix(Matrix4f outMat) {
      Matrix4f projection = RenderSystem.getProjectionMatrix();
      Matrix4f modelView = RenderSystem.getModelViewMatrix();
      outMat.identity();
      outMat.mul(projection);
      outMat.mul(modelView);
      outMat.invert();
      return outMat;
   }

   private static float lerp(double n, double prevN, float tickDelta) {
      return (float)Mth.lerp((double)tickDelta, prevN, n);
   }
}
