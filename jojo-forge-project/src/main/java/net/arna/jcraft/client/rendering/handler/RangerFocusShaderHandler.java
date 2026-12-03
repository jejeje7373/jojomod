package net.arna.jcraft.client.rendering.handler;

import com.mojang.blaze3d.vertex.PoseStack;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.rendering.api.PostEffect;
import net.arna.jcraft.common.spec.RangerSpec;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

public class RangerFocusShaderHandler extends StandShaderHandler {
   public static final RangerFocusShaderHandler INSTANCE = new RangerFocusShaderHandler();
   private static final PostEffect EFFECT = new PostEffect(JCraft.id("shaders/post/ranger_focus.json"));
   private static final float FADE_PER_TICK = 0.1F;
   private float fade = 0.0F;

   private RangerFocusShaderHandler() {
      if (INSTANCE != null) {
         throw new IllegalStateException("An instance already exists.");
      }
   }

   @Override
   public void onWorldRendered(@NonNull PoseStack matrices, @NonNull Camera camera, float tickDelta, long nanoTime) {
      if (matrices == null) {
         throw new NullPointerException("matrices is marked non-null but is null");
      } else if (camera == null) {
         throw new NullPointerException("camera is marked non-null but is null");
      } else {
         EFFECT.getUniform("Fade").set(this.fade);
      }
   }

   @Override
   public void renderEffect(float tickDelta) {
      if (this.fade > 0.0F) {
         EFFECT.render(tickDelta);
      }
   }

   public void tick(Minecraft client) {
      boolean focusing = client.player != null
         && JUtils.getSpec(client.player) instanceof RangerSpec
         && JComponentPlatformUtils.getGunslinger(client.player).isFocusActive();
      this.fade = Mth.clamp(this.fade + (focusing ? 0.1F : -0.1F), 0.0F, 1.0F);
   }
}
