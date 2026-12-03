package net.arna.jcraft.client.rendering.api;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;

public class PostProcessHandler {
   private static final List<PostProcessor> instances = new ArrayList<>();
   private static boolean didCopyDepth = false;

   public static void addInstance(PostProcessor instance) {
      instances.add(instance);
   }

   public static void copyDepthBuffer() {
      if (!didCopyDepth) {
         instances.forEach(PostProcessor::copyDepthBuffer);
         didCopyDepth = true;
      }
   }

   public static void resize(int width, int height) {
      instances.forEach(i -> i.resize(width, height));
   }

   public static void renderLast(PoseStack matrices) {
      copyDepthBuffer();
      PostProcessor.viewModelStack = matrices;
      instances.forEach(PostProcessor::applyPostProcess);
      didCopyDepth = false;
   }
}
