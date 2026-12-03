package net.arna.jcraft.client.rendering.skybox;

import com.google.common.collect.Lists;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

public class Textures {
   private final List<Textures.Texture> textureList = Lists.newArrayList();

   public Textures(Textures.Texture north, Textures.Texture south, Textures.Texture east, Textures.Texture west, Textures.Texture up, Textures.Texture down) {
      this.textureList.add(down);
      this.textureList.add(north);
      this.textureList.add(south);
      this.textureList.add(up);
      this.textureList.add(east);
      this.textureList.add(west);
   }

   public Textures.Texture byId(int i) {
      return this.textureList.get(i);
   }

   public static record Texture(ResourceLocation textureId, float minU, float minV, float maxU, float maxV) {
      public Texture(ResourceLocation textureId) {
         this(textureId, 0.0F, 0.0F, 1.0F, 1.0F);
      }

      public Textures.Texture withUV(float minU, float minV, float maxU, float maxV) {
         return new Textures.Texture(this.textureId(), minU, minV, maxU, maxV);
      }
   }
}
