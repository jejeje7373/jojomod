package net.arna.jcraft.client.model;

import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;

public class JBlockModel<T extends BlockEntity> {
   private final ResourceLocation model;
   private final ResourceLocation texture;
   private final ResourceLocation animation;

   public JBlockModel(@NonNull String name) {
      if (name == null) {
         throw new NullPointerException("name is marked non-null but is null");
      } else {
         this.model = JCraft.id("geo/" + name + ".geo.json");
         this.texture = JCraft.id("textures/block/" + name + ".png");
         this.animation = JCraft.id("animations/" + name + ".animation.json");
      }
   }
}
