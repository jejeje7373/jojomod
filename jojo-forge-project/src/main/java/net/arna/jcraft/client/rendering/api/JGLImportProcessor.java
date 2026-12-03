package net.arna.jcraft.client.rendering.api;

import com.mojang.blaze3d.preprocessor.GlslPreprocessor;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import net.arna.jcraft.JCraft;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import org.apache.commons.io.IOUtils;
import org.jetbrains.annotations.Nullable;

public class JGLImportProcessor extends GlslPreprocessor {
   @Nullable
   public String applyImport(boolean pUseFullPath, String pDirectory) {
      ResourceLocation resourcelocation = new ResourceLocation(pDirectory);
      ResourceLocation resourcelocation1 = new ResourceLocation(resourcelocation.getNamespace(), "shaders/include/" + resourcelocation.getPath());

      try {
         Resource resource1 = (Resource)Minecraft.getInstance().getResourceManager().getResource(resourcelocation1).get();
         return IOUtils.toString(resource1.open(), StandardCharsets.UTF_8);
      } catch (IOException var6) {
         JCraft.LOGGER.error("Could not open GLSL import {}: {}", pDirectory, var6.getMessage());
         return "#error " + var6.getMessage();
      }
   }
}
