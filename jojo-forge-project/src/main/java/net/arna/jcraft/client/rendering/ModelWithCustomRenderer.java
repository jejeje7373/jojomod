package net.arna.jcraft.client.rendering;

import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class ModelWithCustomRenderer implements BakedModel {
   private final BakedModel model;

   public ModelWithCustomRenderer(BakedModel model) {
      this.model = model;
   }

   @NotNull
   public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction direction, @NotNull RandomSource random) {
      return this.model.getQuads(state, direction, random);
   }

   public boolean useAmbientOcclusion() {
      return this.model.useAmbientOcclusion();
   }

   public boolean isGui3d() {
      return this.model.isGui3d();
   }

   public boolean usesBlockLight() {
      return this.model.usesBlockLight();
   }

   public boolean isCustomRenderer() {
      return true;
   }

   @NotNull
   public TextureAtlasSprite getParticleIcon() {
      return this.model.getParticleIcon();
   }

   @NotNull
   public ItemTransforms getTransforms() {
      return this.model.getTransforms();
   }

   @NotNull
   public ItemOverrides getOverrides() {
      return this.model.getOverrides();
   }
}
