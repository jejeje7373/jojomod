package net.arna.jcraft.mixin.client;

import java.util.Optional;
import net.minecraft.client.renderer.RenderStateShard.TextureStateShard;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin({TextureStateShard.class})
public interface TextureStateShardAccessor {
   @Invoker("cutoutTexture")
   Optional<ResourceLocation> jcraft$cutoutTexture();
}
