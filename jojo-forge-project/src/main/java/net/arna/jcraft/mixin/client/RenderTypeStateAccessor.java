package net.arna.jcraft.mixin.client;

import net.minecraft.client.renderer.RenderType.CompositeState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(
   targets = {"net.minecraft.client.renderer.RenderType$CompositeRenderType"}
)
public interface RenderTypeStateAccessor {
   @Invoker("state")
   CompositeState jcraft$callState();
}
