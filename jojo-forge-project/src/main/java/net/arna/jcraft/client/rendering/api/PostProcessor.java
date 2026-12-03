package net.arna.jcraft.client.rendering.api;

import com.google.common.collect.Lists;
import com.google.gson.JsonParseException;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.datafixers.util.Pair;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.function.Consumer;
import net.arna.jcraft.JCraft;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public abstract class PostProcessor {
   protected static final Minecraft MC = Minecraft.getInstance();
   public static final Collection<Pair<String, Consumer<Uniform>>> COMMON_UNIFORMS = Lists.newArrayList(
      new Pair[]{
         Pair.of(
            "cameraPos",
            (Consumer<Uniform>)u -> u.set(
                  new Vector3f(
                     (float)MC.gameRenderer.getMainCamera().getPosition().x,
                     (float)MC.gameRenderer.getMainCamera().getPosition().y,
                     (float)MC.gameRenderer.getMainCamera().getPosition().z
                  )
               )
         ),
         Pair.of("lookVector", (Consumer<Uniform>)u -> u.set(MC.gameRenderer.getMainCamera().getLookVector())),
         Pair.of("upVector", (Consumer<Uniform>)u -> u.set(MC.gameRenderer.getMainCamera().getUpVector())),
         Pair.of("leftVector", (Consumer<Uniform>)u -> u.set(MC.gameRenderer.getMainCamera().getLeftVector())),
         Pair.of("invViewMat", (Consumer<Uniform>)u -> {
            Matrix4f invertedViewMatrix = new Matrix4f(PostProcessor.viewModelStack.last().pose());
            invertedViewMatrix.invert();
            u.set(invertedViewMatrix);
         }),
         Pair.of("invProjMat", (Consumer<Uniform>)u -> {
            Matrix4f invertedProjectionMatrix = new Matrix4f(RenderSystem.getProjectionMatrix());
            invertedProjectionMatrix.invert();
            u.set(invertedProjectionMatrix);
         }),
         Pair.of("nearPlaneDistance", (Consumer<Uniform>)u -> u.set(0.05F)),
         Pair.of("farPlaneDistance", (Consumer<Uniform>)u -> u.set(MC.gameRenderer.getDepthFar())),
         Pair.of("fov", (Consumer<Uniform>)u -> u.set((float)Math.toRadians(MC.gameRenderer.getFov(MC.gameRenderer.getMainCamera(), MC.getFrameTime(), true)))),
         Pair.of("aspectRatio", (Consumer<Uniform>)u -> u.set((float)MC.getWindow().getScreenWidth() / (float)MC.getWindow().getScreenHeight()))
      }
   );
   public static PoseStack viewModelStack;
   private boolean initialized = false;
   protected PostChain shaderEffect;
   protected EffectInstance[] effects;
   private RenderTarget tempDepthBuffer;
   private Collection<Pair<Uniform, Consumer<Uniform>>> defaultUniforms;
   private boolean isActive = true;
   protected double time;

   public abstract ResourceLocation getShaderEffectId();

   public void init() {
      this.loadPostChain();
      if (this.shaderEffect != null) {
         this.tempDepthBuffer = this.shaderEffect.getTempTarget("depthMain");
         this.defaultUniforms = new ArrayList<>();

         for (EffectInstance e : this.effects) {
            for (Pair<String, Consumer<Uniform>> pair : COMMON_UNIFORMS) {
               Uniform u = e.getUniform((String)pair.getFirst());
               if (u != null) {
                  this.defaultUniforms.add(Pair.of(u, (Consumer)pair.getSecond()));
               }
            }
         }
      }

      this.initialized = true;
   }

   public final void loadPostChain() {
      if (this.shaderEffect != null) {
         this.shaderEffect.close();
         this.shaderEffect = null;
      }

      try {
         ResourceLocation file = this.getShaderEffectId();
         file = new ResourceLocation(file.getNamespace(), "shaders/post/" + file.getPath() + ".json");
         this.shaderEffect = new PostChain(MC.getTextureManager(), MC.getResourceManager(), MC.getMainRenderTarget(), file);
         this.shaderEffect.resize(MC.getWindow().getScreenWidth(), MC.getWindow().getScreenHeight());
         this.effects = this.shaderEffect.passes.stream().map(PostPass::getEffect).toArray(EffectInstance[]::new);
      } catch (JsonParseException | IOException var2) {
         JCraft.LOGGER.error("Failed to load post-processing shader: ", var2);
      }
   }

   public final void copyDepthBuffer() {
      if (this.isActive) {
         if (this.shaderEffect == null || this.tempDepthBuffer == null) {
            return;
         }

         this.tempDepthBuffer.copyDepthFrom(MC.getMainRenderTarget());
         GlStateManager._glBindFramebuffer(36009, MC.getMainRenderTarget().frameBufferId);
      }
   }

   public void resize(int width, int height) {
      if (this.shaderEffect != null) {
         this.shaderEffect.resize(width, height);
         if (this.tempDepthBuffer != null) {
            this.tempDepthBuffer.resize(width, height, Minecraft.ON_OSX);
         }
      }
   }

   private void applyDefaultUniforms() {
      Arrays.stream(this.effects).forEach(e -> e.safeGetUniform("time").set((float)this.time));
      this.defaultUniforms.forEach(pair -> ((Consumer)pair.getSecond()).accept((Uniform)pair.getFirst()));
   }

   public final void applyPostProcess() {
      if (this.isActive) {
         if (!this.initialized) {
            this.init();
         }

         if (this.shaderEffect != null) {
            this.time = this.time + (double)MC.getDeltaFrameTime() / 20.0;
            this.applyDefaultUniforms();
            this.beforeProcess(viewModelStack);
            if (!this.isActive) {
               return;
            }

            this.shaderEffect.process(MC.getFrameTime());
            GlStateManager._glBindFramebuffer(36009, MC.getMainRenderTarget().frameBufferId);
            this.afterProcess();
         }
      }
   }

   public abstract void beforeProcess(PoseStack var1);

   public abstract void afterProcess();

   public final void setActive(boolean active) {
      this.isActive = active;
      if (!active) {
         this.time = 0.0;
      }
   }

   public final boolean isActive() {
      return this.isActive;
   }
}
