package net.arna.jcraft.mixin.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import net.arna.jcraft.mixin_logic.StillDepthHolder;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({RenderTarget.class})
public abstract class RenderTargetMixin implements StillDepthHolder {
   @Shadow
   @Final
   public boolean useDepth;
   @Shadow
   public int width;
   @Shadow
   public int height;
   @Unique
   private int jcraft$depthTexture;

   @Shadow
   public abstract void bindWrite(boolean var1);

   @Inject(
      method = {"createBuffers"},
      at = {@At("RETURN")}
   )
   private void createDepthTexture(int width, int height, boolean clearError, CallbackInfo ci) {
      if (this.useDepth) {
         this.jcraft$depthTexture = GL11.glGenTextures();
         RenderSystem.bindTexture(this.jcraft$depthTexture);
         RenderSystem.texParameter(3553, 10241, 9729);
         RenderSystem.texParameter(3553, 10240, 9729);
         RenderSystem.texParameter(3553, 10242, 33071);
         RenderSystem.texParameter(3553, 10243, 33071);
         GlStateManager._texImage2D(3553, 0, 33190, width, height, 0, 6402, 5121, null);
      }
   }

   @Inject(
      method = {"destroyBuffers"},
      at = {@At("RETURN")}
   )
   private void deleteDepthTexture(CallbackInfo ci) {
      if (this.jcraft$depthTexture != 0) {
         TextureUtil.releaseTextureId(this.jcraft$depthTexture);
         this.jcraft$depthTexture = 0;
      }
   }

   @Override
   public int jcraft$getDepthTexture() {
      return this.jcraft$depthTexture;
   }

   @Override
   public void jcraft$freezeDepth() {
      if (this.useDepth) {
         this.bindWrite(false);
         RenderSystem.bindTexture(this.jcraft$depthTexture);
         GL11.glCopyTexSubImage2D(3553, 0, 0, 0, 0, 0, this.width, this.height);
      }
   }
}
