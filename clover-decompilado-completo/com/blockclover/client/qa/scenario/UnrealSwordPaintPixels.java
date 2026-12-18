package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.combat.ComboOneTrailRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

final class UnrealSwordPaintPixels implements ComboOneTrailRenderer.PassProbe {
   private final ClientAudit.Script script;
   private final String prefix;
   private final float expectedStrength;
   private final Predicate<ComboOneTrailRenderer.Draw> frame;
   private final long initialShadowCount = ComboOneTrailRenderer.skippedShadowAnchors();
   private ComboOneTrailRenderer.Draw selected;
   private float appliedStrength;
   private int written;

   UnrealSwordPaintPixels(ClientAudit.Script script, String prefix, float expectedStrength, Predicate<ComboOneTrailRenderer.Draw> frame) {
      this.script = script;
      this.prefix = prefix;
      this.expectedStrength = expectedStrength;
      this.frame = frame;
   }

   @Override
   public boolean select(List<ComboOneTrailRenderer.Draw> draws) {
      if (this.selected != null) {
         return false;
      } else {
         for (ComboOneTrailRenderer.Draw draw : draws) {
            if (this.frame.test(draw)) {
               this.selected = draw;
               return true;
            }
         }

         return false;
      }
   }

   @Override
   public void before() {
      this.capture("before");
   }

   @Override
   public void afterPaint() {
      this.capture("paint");
   }

   @Override
   public void afterGlow(RenderPipeline pipeline) {
      this.appliedStrength = Float.parseFloat(pipeline.getShaderDefines().values().getOrDefault("GLOW_STRENGTH", "NaN"));
      this.capture("glow");
   }

   private void capture(String stage) {
      Minecraft mc = Minecraft.getInstance();
      Screenshot.grab(
         this.script.output().toFile(), this.prefix + "_" + stage + ".png", mc.gameRenderer.mainRenderTarget(), 1, message -> mc.execute(() -> this.written++)
      );
   }

   boolean ready() {
      return this.written == 3;
   }

   void verify() throws IOException {
      if (this.ready()) {
         Path dir = this.script.output().resolve("screenshots");
         BufferedImage before = ImageIO.read(dir.resolve(this.prefix + "_before.png").toFile());
         BufferedImage paint = ImageIO.read(dir.resolve(this.prefix + "_paint.png").toFile());
         BufferedImage glow = ImageIO.read(dir.resolve(this.prefix + "_glow.png").toFile());
         int painted = 0;
         int lit = 0;
         int outer = 0;

         for (int y = 0; y < before.getHeight(); y++) {
            for (int x = 0; x < before.getWidth(); x++) {
               int initial = before.getRGB(x, y);
               int solid = paint.getRGB(x, y);
               int luminous = glow.getRGB(x, y);
               int difference = 0;
               int added = 0;

               for (int shift = 0; shift <= 16; shift += 8) {
                  int pigment = solid >>> shift & 0xFF;
                  difference += Math.abs(pigment - (initial >>> shift & 0xFF));
                  added += (luminous >>> shift & 0xFF) - pigment;
               }

               if (difference >= 12) {
                  painted++;
               }

               if (added >= 5) {
                  lit++;
                  if (difference < 3) {
                     outer++;
                  }
               }
            }
         }

         int area = before.getHeight() * before.getWidth();
         String evidence = this.prefix
            + ", source frame="
            + this.selected.sourceSeconds() * 60.0
            + ", paint="
            + painted
            + ", glow="
            + lit
            + ", outside paint="
            + outer
            + ", image pixels="
            + area
            + ", applied glow gain="
            + this.appliedStrength
            + ", shader pack="
            + CharacterOutline.shaderPackInUse()
            + ", ignored shadow submissions="
            + (ComboOneTrailRenderer.skippedShadowAnchors() - this.initialShadowCount);
         HageQa.result(this.script, this.prefix + " submits the lab glow gain", this.appliedStrength == this.expectedStrength, evidence);
         HageQa.result(this.script, "sword paint changes resolved scene pixels", painted >= Math.max(60, area / 10000), evidence);
         HageQa.result(
            this.script,
            "sword selective glow lights pixels beyond the painted surface",
            lit >= Math.max(24, area / 25000) && outer >= Math.max(8, area / 100000),
            evidence
         );
      }
   }
}
