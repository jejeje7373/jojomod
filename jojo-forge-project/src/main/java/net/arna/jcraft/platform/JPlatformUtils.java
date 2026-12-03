package net.arna.jcraft.platform;

import dev.architectury.injectables.annotations.ExpectPlatform;
import dev.architectury.injectables.annotations.ExpectPlatform.Transformed;
import net.arna.jcraft.client.rendering.api.MultiInstancePostProcessor;
import net.arna.jcraft.client.rendering.post.TimestopShaderFX;
import net.arna.jcraft.platform.forge.JPlatformUtilsImpl;
import net.minecraft.client.renderer.ShaderInstance;

public class JPlatformUtils {
   @ExpectPlatform
   @Transformed
   public static MultiInstancePostProcessor<TimestopShaderFX> getZaWarudo() {
      return JPlatformUtilsImpl.getZaWarudo();
   }

   @ExpectPlatform
   @Transformed
   public static ShaderInstance getTest() {
      return JPlatformUtilsImpl.getTest();
   }

   @ExpectPlatform
   @Transformed
   public static ShaderInstance getRred() {
      return JPlatformUtilsImpl.getRred();
   }
}
