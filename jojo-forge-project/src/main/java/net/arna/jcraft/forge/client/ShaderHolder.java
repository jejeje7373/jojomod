package net.arna.jcraft.forge.client;

import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.RenderStateShard.ShaderStateShard;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;

public class ShaderHolder {
   public final ResourceLocation shaderLocation;
   public final VertexFormat shaderFormat;
   protected JShader shaderInstance;
   public Collection<String> uniformsToCache;
   private final ShaderStateShard shard = new ShaderStateShard(this.getInstance());

   public ShaderHolder(ResourceLocation shaderLocation, VertexFormat shaderFormat, String... uniformsToCache) {
      this.shaderLocation = shaderLocation;
      this.shaderFormat = shaderFormat;
      this.uniformsToCache = new ArrayList<>(List.of(uniformsToCache));
   }

   public JShader createInstance(ResourceProvider provider) throws IOException {
      final ShaderHolder shaderHolder = this;
      JShader shaderInstance = new JShader(provider, this.shaderLocation, this.shaderFormat) {
         @Override
         public ShaderHolder getHolder() {
            return shaderHolder;
         }
      };
      this.shaderInstance = shaderInstance;
      return shaderInstance;
   }

   public Supplier<ShaderInstance> getInstance() {
      return () -> this.shaderInstance;
   }

   public ShaderStateShard getShard() {
      return this.shard;
   }
}
