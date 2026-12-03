package net.arna.jcraft.mixin.client;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin({Camera.class})
public interface CameraInvoker {
   @Invoker("getMaxZoom")
   double invokeClipToSpace(double var1);

   @Invoker("move")
   void invokeMoveBy(double var1, double var3, double var5);

   @Invoker("setPosition")
   void invokeSetPos(double var1, double var3, double var5);
}
