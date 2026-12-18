package com.blockclover.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.GpuBackend;
import com.mojang.blaze3d.vulkan.VulkanBackend;
import com.mojang.logging.LogUtils;
import net.neoforged.fml.earlydisplay.DisplayWindow;
import net.neoforged.fml.loading.EarlyLoadingScreenController;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({Window.class})
abstract class EarlyVulkanWindowMixin {
   @Unique
   private static boolean blockclover$earlyWindowClaimed;

   @ModifyExpressionValue(
      method = {"createGlfwWindow"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/neoforged/fml/loading/EarlyLoadingScreenController;current()Lnet/neoforged/fml/loading/EarlyLoadingScreenController;",
         remap = false
      )}
   )
   @Nullable
   private static EarlyLoadingScreenController blockclover$windowForBackend(
      @Nullable EarlyLoadingScreenController screen, @Local(argsOnly = true) GpuBackend backend
   ) {
      if (screen == null || screen.getClass() != DisplayWindow.class) {
         return screen;
      } else if (blockclover$earlyWindowClaimed) {
         return null;
      } else {
         blockclover$earlyWindowClaimed = true;
         if (!(backend instanceof VulkanBackend)) {
            return screen;
         } else {
            long splash = screen.takeOverGlfwWindow();
            if (splash != 0L && splash != -1L && GLFW.glfwGetCurrentContext() == splash) {
               try {
                  GL.createCapabilities();
                  ((DisplayWindow)screen).close();
               } finally {
                  GL.setCapabilities(null);
                  GLFW.glfwMakeContextCurrent(0L);
                  GLFW.glfwDestroyWindow(splash);
               }

               LogUtils.getLogger().info("Block Clover retired the OpenGL splash for a fresh Vulkan window");
               return null;
            } else {
               throw new IllegalStateException("Could not acquire NeoForge's OpenGL splash window for Vulkan handoff");
            }
         }
      }
   }
}
