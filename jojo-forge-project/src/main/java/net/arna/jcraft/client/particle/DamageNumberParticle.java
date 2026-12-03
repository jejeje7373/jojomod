package net.arna.jcraft.client.particle;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.arna.jcraft.client.JClientConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Font.DisplayMode;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public class DamageNumberParticle extends Particle {
   private static final List<Float> POSITIONS = new ArrayList<>(Arrays.asList(0.0F, -0.25F, 0.12F, -0.12F, 0.25F));
   private static final DecimalFormat DF = new DecimalFormat("0.0");
   private final Font fontRenderer = Minecraft.getInstance().font;
   private final Component text;
   private final int color;
   private final int darkColor;
   private float fadeout = -1.0F;
   private float prevFadeout = -1.0F;
   private float visualDY = 0.0F;
   private float prevVisualDY = 0.0F;
   private float visualDX = 0.0F;
   private float prevVisualDX = 0.0F;

   public DamageNumberParticle(ClientLevel clientLevel, double x, double y, double z, double damageAmount, double ySpeed, double animationPos) {
      super(clientLevel, x, y, z);
      this.lifetime = 35;
      this.color = JClientConfig.getInstance().getDummyDamageIndicatorColor();
      this.darkColor = JClientConfig.getInstance().getDummyDamageIndicatorColorShadow();
      this.text = Component.literal(DF.format(Math.abs(damageAmount)));
      this.yd = 0.8;
      int posIndex = (int)animationPos % POSITIONS.size();
      this.xd = (double)POSITIONS.get(posIndex).floatValue();
   }

   public void render(VertexConsumer consumer, Camera camera, float partialTicks) {
      Vec3 cameraPos = camera.getPosition();
      float particleX = (float)(Mth.lerp((double)partialTicks, this.xo, this.x) - cameraPos.x());
      float particleY = (float)(Mth.lerp((double)partialTicks, this.yo, this.y) - cameraPos.y());
      float particleZ = (float)(Mth.lerp((double)partialTicks, this.zo, this.z) - cameraPos.z());
      int light = 15728880;
      PoseStack poseStack = new PoseStack();
      poseStack.pushPose();
      poseStack.translate(particleX, particleY, particleZ);
      double distanceFromCam = 4.0;
      double inc = Mth.clamp(distanceFromCam / 32.0, 0.0, 5.0);
      poseStack.translate(0.0, (1.0 + inc / 4.0) * (double)Mth.lerp(partialTicks, this.prevVisualDY, this.visualDY), 0.0);
      float fadeout = Mth.lerp(partialTicks, this.prevFadeout, this.fadeout);
      float defScale = 0.018F;
      float scale = (float)((double)defScale * distanceFromCam);
      poseStack.mulPose(camera.rotation());
      poseStack.translate((1.0 + inc) * (double)Mth.lerp(partialTicks, this.prevVisualDX, this.visualDX), 0.0, 0.0);
      poseStack.scale(-scale, -scale, scale);
      poseStack.translate(0.0, 4.0 * (double)(1.0F - fadeout), 0.0);
      poseStack.scale(fadeout, fadeout, fadeout);
      poseStack.translate(0.0, -distanceFromCam / 10.0, 0.0);
      BufferSource buffer = Minecraft.getInstance().renderBuffers().bufferSource();
      RenderSystem.enableDepthTest();
      RenderSystem.enableBlend();
      RenderSystem.blendFuncSeparate(770, 771, 1, 0);
      float x1 = 0.5F - (float)this.fontRenderer.width(this.text) / 2.0F;
      this.fontRenderer.drawInBatch(this.text, x1, 0.0F, this.color, false, poseStack.last().pose(), buffer, DisplayMode.NORMAL, 0, light);
      poseStack.translate(1.0, 1.0, 0.03);
      this.fontRenderer.drawInBatch(this.text, x1, 0.0F, this.darkColor, false, poseStack.last().pose(), buffer, DisplayMode.NORMAL, 0, light);
      buffer.endBatch();
      poseStack.popPose();
   }

   public void tick() {
      this.xo = this.x;
      this.yo = this.y;
      this.zo = this.z;
      if (this.age++ >= this.lifetime) {
         this.remove();
      } else {
         float length = 6.0F;
         this.prevFadeout = this.fadeout;
         this.fadeout = (float)this.age > (float)this.lifetime - length ? ((float)this.lifetime - (float)this.age) / length : 1.0F;
         this.prevVisualDY = this.visualDY;
         this.visualDY = this.visualDY + (float)this.yd;
         this.prevVisualDX = this.visualDX;
         this.visualDX = this.visualDX + (float)this.xd;
         if (Math.sqrt(Mth.square((double)this.visualDX * 1.5) + (double)Mth.square(this.visualDY - 1.0F)) < 0.8999999999999999) {
            this.yd /= 2.0;
         } else {
            this.yd = 0.0;
            this.xd = 0.0;
         }
      }
   }

   public ParticleRenderType getRenderType() {
      return ParticleRenderType.CUSTOM;
   }

   public static class Factory implements ParticleProvider<SimpleParticleType> {
      public Factory(SpriteSet spriteSet) {
      }

      public Particle createParticle(
         SimpleParticleType typeIn, ClientLevel worldIn, double x, double y, double z, double damageAmount, double ySpeed, double zSpeed
      ) {
         return new DamageNumberParticle(worldIn, x, y, z, damageAmount, ySpeed, zSpeed);
      }
   }
}
