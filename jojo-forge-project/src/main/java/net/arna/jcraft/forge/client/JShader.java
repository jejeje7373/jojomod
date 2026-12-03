package net.arna.jcraft.forge.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.shaders.AbstractUniform;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.function.Consumer;
import net.arna.jcraft.client.rendering.IJShader;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.ChainedJsonException;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.util.GsonHelper;

public abstract class JShader extends ShaderInstance implements IJShader {
   protected Map<String, Consumer<AbstractUniform>> defaultUniformData;

   public JShader(ResourceProvider factory, ResourceLocation name, VertexFormat format) throws IOException {
      super(factory, name, format);
   }

   @Override
   public void setUniformDefaults() {
      for (Entry<String, Consumer<AbstractUniform>> defaultDataEntry : this.getDefaultUniformData().entrySet()) {
         AbstractUniform t = (AbstractUniform)this.uniformMap.get(defaultDataEntry.getKey());
         defaultDataEntry.getValue().accept(t);
         float var4 = 0.0F;
      }
   }

   public Map<String, Consumer<AbstractUniform>> getDefaultUniformData() {
      if (this.defaultUniformData == null) {
         this.defaultUniformData = new HashMap<>();
      }

      return this.defaultUniformData;
   }

   public abstract ShaderHolder getHolder();

   public void parseUniformNode(JsonElement pJson) throws ChainedJsonException {
      super.parseUniformNode(pJson);
      JsonObject jsonobject = GsonHelper.convertToJsonObject(pJson, "uniform");
      String uniformName = GsonHelper.getAsString(jsonobject, "name");
      if (this.getHolder().uniformsToCache.contains(uniformName)) {
         Uniform uniform = (Uniform)this.uniforms.get(this.uniforms.size() - 1);
         Consumer<AbstractUniform> consumer;
         if (uniform.getType() <= 3) {
            IntBuffer buffer = uniform.getIntBuffer();
            buffer.position(0);
            int[] array = new int[uniform.getCount()];

            for (int i = 0; i < uniform.getCount(); i++) {
               array[i] = buffer.get(i);
            }

            consumer = u -> {
               buffer.position(0);
               buffer.put(array);
            };
         } else {
            FloatBuffer buffer = uniform.getFloatBuffer();
            buffer.position(0);
            float[] array = new float[uniform.getCount()];

            for (int i = 0; i < uniform.getCount(); i++) {
               array[i] = buffer.get(i);
            }

            consumer = u -> {
               buffer.position(0);
               buffer.put(array);
            };
         }

         this.getDefaultUniformData().put(uniformName, consumer);
      }
   }
}
