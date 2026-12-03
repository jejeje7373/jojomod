package net.arna.jcraft.client.model;

import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.minecraft.resources.ResourceLocation;

public class JProjectileModel<T> {
   private final ResourceLocation model;
   private final ResourceLocation texture;
   private final ResourceLocation animation;

   public JProjectileModel(@NonNull String name) {
      this(name, false);
      if (name == null) {
         throw new NullPointerException("name is marked non-null but is null");
      }
   }

   public JProjectileModel(@NonNull String name, boolean hasAnimation) {
      if (name == null) {
         throw new NullPointerException("name is marked non-null but is null");
      } else {
         this.model = JCraft.id("geo/" + name + ".geo.json");
         this.texture = JCraft.id("textures/entity/projectiles/" + name + ".png");
         this.animation = hasAnimation ? JCraft.id("animations/" + name + ".animation.json") : JCraft.id("animations/knife.animation.json");
      }
   }
}
