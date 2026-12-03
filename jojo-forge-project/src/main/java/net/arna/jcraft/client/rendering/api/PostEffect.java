package net.arna.jcraft.client.rendering.api;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import java.util.Collections;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.rendering.api.callbacks.DisplayResizeCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;

public class PostEffect implements DisplayResizeCallback {
   private static final Set<PostEffect> INSTANCES = Collections.newSetFromMap(new WeakHashMap<>());
   private final ResourceLocation location;
   private final Consumer<PostEffect> initCallback;
   private PostChain postChain;

   public PostEffect(ResourceLocation location) {
      this(location, e -> {
      });
   }

   public PostEffect(ResourceLocation location, Consumer<PostEffect> initCallback) {
      INSTANCES.add(this);
      this.location = location;
      this.initCallback = initCallback;
      DisplayResizeCallback.EVENT.register(this);
   }

   public static void initAll() {
      INSTANCES.forEach(effect -> {
         try {
            effect.initialize();
         } catch (IOException var2) {
            JCraft.LOGGER.error("Failed to initialize post effect {}", effect.getLocation(), var2);
         }
      });
   }

   public void initialize() throws IOException {
      this.release(false);
      Minecraft mc = Minecraft.getInstance();
      this.postChain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), mc.getMainRenderTarget(), this.location);
      this.resize(mc.getWindow().getWidth(), mc.getWindow().getHeight());
   }

   public void resize(int width, int height) {
      if (this.isInitialized()) {
         this.postChain.resize(width, height);
         this.initCallback.accept(this);
      }
   }

   public Uniform getUniform(String name) {
      return this.postChain
         .passes
         .stream()
         .map(pass -> pass.getEffect().getUniform(name))
         .filter(Objects::nonNull)
         .findFirst()
         .orElseThrow(() -> new IllegalArgumentException("Uniform not found: " + name));
   }

   public RenderTarget getRenderTarget(String name) {
      return Optional.ofNullable(this.postChain.getTempTarget(name)).orElseThrow(() -> new IllegalArgumentException("Render target not found: " + name));
   }

   public void setSampler(String name, int textureId) {
      this.postChain.passes.forEach(pass -> pass.getEffect().setSampler(name, () -> textureId));
   }

   public void release() {
      this.release(true);
   }

   private void release(boolean remove) {
      if (this.isInitialized()) {
         this.postChain.close();
         this.postChain = null;
         if (remove) {
            INSTANCES.remove(this);
         }

         DisplayResizeCallback.EVENT.unregister(this);
      }
   }

   public void render(float tickDelta) {
      if (this.postChain != null) {
         RenderSystem.disableBlend();
         RenderSystem.disableDepthTest();
         RenderSystem.resetTextureMatrix();
         this.postChain.process(tickDelta);
         Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
         RenderSystem.disableBlend();
         RenderSystem.blendFunc(770, 771);
         RenderSystem.enableDepthTest();
      }
   }

   public boolean isInitialized() {
      return this.postChain != null;
   }

   @Override
   public void onResolutionChanged(int newWidth, int newHeight) {
      this.resize(newWidth, newHeight);
   }

   public ResourceLocation getLocation() {
      return this.location;
   }

   public PostChain getPostChain() {
      return this.postChain;
   }
}
