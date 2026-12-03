package net.arna.jcraft.client.rendering.api.callbacks;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.architectury.event.Event;
import dev.architectury.event.EventFactory;
import net.minecraft.client.Camera;

public interface PostWorldRenderCallback {
   Event<PostWorldRenderCallback> EVENT = EventFactory.of(
      callbacks -> (matrices, camera, tickDelta, nanoTime) -> callbacks.forEach(c -> c.onWorldRendered(matrices, camera, tickDelta, nanoTime))
   );

   void onWorldRendered(PoseStack var1, Camera var2, float var3, long var4);
}
