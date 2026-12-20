package com.jojo.mod.client.cinematic;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Renderizador de estilo JoJo para presentaciones de corredores (cambio de paleta de color,
 * nombre gigante, grafico hexagonal A-E de estadisticas) y atmosfera cinematografica 35mm
 * del tramo final de la carrera Steel Ball Run.
 */
public final class JojoCinematicHudRenderer {
   public record ParticipantCard(
      String displayName,
      String roleLine,
      String standLine,
      int primaryRgb,
      int secondaryRgb,
      int accentRgb,
      String[] statLetters // VEL, RES, TEC, DET, PRE, POT (A..E)
   ) {
   }

   private static final String[] STAT_LABELS = {"VEL", "RES", "TÉC", "DET", "PRE", "POT"};

   private static final ParticipantCard[] PARTICIPANTS = {
      new ParticipantCard("JOHNNY", "Corredor Principal", "Tusk / Caballo", 0x2277DD, 0xFF55BB, 0x62E6FF, new String[]{"A", "B", "A", "A", "A", "A"}),
      new ParticipantCard("GYRO ZEPPELI", "Maestro del Spin", "Steel Ball / Valkyrie", 0x208C58, 0xB832E0, 0x7CFF8A, new String[]{"A", "A", "A", "A", "B", "B"}),
      new ParticipantCard("DIEGO BRANDO", "Jinete Campeón", "Scary Monsters / Silver Bullet", 0xD4B01E, 0x1A6860, 0xFFE65A, new String[]{"A", "A", "B", "A", "B", "A"}),
      new ParticipantCard("FUKO", "Aliada de la SBR", "Gold Experience", 0xD84C88, 0xF5B942, 0xFF9CD4, new String[]{"B", "A", "A", "B", "A", "B"}),
      new ParticipantCard("YEFRI (JEFRI)", "Corredor Audaz", "Soft & Wet", 0x289AE8, 0x6432B8, 0x7BE6FF, new String[]{"A", "B", "B", "B", "A", "A"}),
      new ParticipantCard("SILAS VANCE", "Habitante Misterioso", "???", 0xA82042, 0x3A1858, 0xFF6B88, new String[]{"B", "B", "B", "C", "A", "C"})
   };

   private JojoCinematicHudRenderer() {
   }

   public static String winnerDisplayName(int winnerSlot, String playerName) {
      if (winnerSlot == 0 && playerName != null && !playerName.isBlank()) {
         return playerName;
      }
      int idx = Mth.clamp(winnerSlot, 0, PARTICIPANTS.length - 1);
      return PARTICIPANTS[idx].displayName();
   }

   public static void renderRaceStartParticipantCard(
      GuiGraphics graphics, Minecraft mc, int width, int height, int slotIndex, float localAge, String playerName
   ) {
      ParticipantCard card = PARTICIPANTS[Mth.clamp(slotIndex, 0, PARTICIPANTS.length - 1)];
      String shownName = (slotIndex == 0 && playerName != null && !playerName.isBlank())
         ? playerName.toUpperCase()
         : card.displayName();

      float enter = smoothStep(Mth.clamp(localAge / 7.0F, 0.0F, 1.0F));
      float exit = localAge > 45.0F ? Mth.clamp((54.0F - localAge) / 9.0F, 0.0F, 1.0F) : 1.0F;
      float alpha = enter * exit;
      if (alpha <= 0.01F) {
         return;
      }

      // Lineas de accion blancas sutiles alrededor de la tarjeta de presentacion (paleta anime ya va por shader GLSL)
      renderWhiteAnimeWindLines(graphics, width, height, 0.32F * alpha, localAge);

      int barH = Math.round((float)height * 0.11F);
      boolean panelRight = (slotIndex % 2 == 0);
      float slidePx = (1.0F - enter) * (panelRight ? 42.0F : -42.0F);
      int panelW = Math.min(200, Math.round(width * 0.44F));
      int baseX = panelRight ? (width - panelW - 14) : 14;
      int cardX = Math.round(baseX + slidePx);
      int topY = barH + 10;

      graphics.pose().pushPose();
      graphics.pose().translate(0.0F, 0.0F, 520.0F);

      // Tarjeta oscura estilizada detras del nombre y el hexagono
      int bgAlpha = Math.round(alpha * 170.0F) << 24;
      int accCol = (Math.round(alpha * 255.0F) << 24) | (card.accentRgb() & 0xFFFFFF);
      int cardBot = Math.min(height - barH - 8, topY + 158);
      graphics.fill(cardX, topY, cardX + panelW, cardBot, bgAlpha | 0x0C0814);
      graphics.fill(cardX, topY, cardX + 4, cardBot, accCol);
      graphics.fill(cardX, topY, cardX + panelW, topY + 2, accCol);

      // Nombre en GRANDE estilo JoJo
      float nameScale = shownName.length() > 11 ? 1.75F : 2.15F;
      graphics.pose().pushPose();
      graphics.pose().translate(cardX + 12.0F, topY + 8.0F, 0.0F);
      graphics.pose().scale(nameScale, nameScale, 1.0F);
      int nameColor = (Math.round(alpha * 255.0F) << 24) | 0xFFFFFF;
      int shadowCol = (Math.round(alpha * 220.0F) << 24) | (card.secondaryRgb() & 0xFFFFFF);
      graphics.drawString(mc.font, shownName, 2, 2, shadowCol, false);
      graphics.drawString(mc.font, shownName, 0, 0, nameColor, false);
      graphics.pose().popPose();

      // Subtitulo de Stand / Rol
      int subCol = (Math.round(alpha * 240.0F) << 24) | (card.accentRgb() & 0xFFFFFF);
      graphics.drawString(mc.font, card.roleLine() + " • " + card.standLine(), cardX + 12, topY + 30, subCol, true);
      graphics.fill(cardX + 12, topY + 42, cardX + panelW - 10, topY + 43, (Math.round(alpha * 160.0F) << 24) | (card.accentRgb() & 0xFFFFFF));

      // Grafico Hexagonal / Radar JoJo con letras A..E
      float cx = cardX + panelW * 0.5F;
      float cy = topY + 101.0F;
      float radius = Math.min(39.0F, (cardBot - (topY + 46)) * 0.36F);
      float chartGrow = smoothStep(Mth.clamp((localAge - 3.0F) / 14.0F, 0.0F, 1.0F));
      renderHexagonRadar(graphics, mc, cx, cy, radius, card.statLetters(), card.accentRgb(), card.secondaryRgb(), chartGrow, alpha);

      graphics.pose().popPose();
   }

   public static void renderRaceFinishOverlay(
      GuiGraphics graphics, Minecraft mc, int width, int height, float age, int winnerSlot, String playerName
   ) {
      int barH = Math.round((float)height * 0.11F);
      // Lineas blancas de viento anime limpias en el perimetro sin tapar los rostros ni caballos
      float windStrength;
      if (age < 270.0F) {
         windStrength = 0.22F;
      } else if (age < 1180.0F) {
         windStrength = 0.34F;
      } else if (age < 1440.0F) {
         windStrength = 0.56F;
      } else if (age < 1645.0F) {
         windStrength = 0.78F;
      } else {
         windStrength = Math.max(0.0F, 0.42F * (1.0F - (age - 1645.0F) / 60.0F));
      }
      if (windStrength > 0.01F) {
         renderWhiteAnimeWindLines(graphics, width, height, windStrength, age);
      }

      // Banner de ganador en 1645..1745
      if (age >= 1645.0F) {
         float fade = Mth.clamp((age - 1645.0F) / 12.0F, 0.0F, 1.0F) * Mth.clamp((1750.0F - age) / 14.0F, 0.0F, 1.0F);
         if (fade > 0.02F) {
            String winName = winnerDisplayName(winnerSlot, playerName).toUpperCase();
            String banner = "★ 1° LUGAR — " + winName + " CRUZA LA META ★";
            graphics.pose().pushPose();
            graphics.pose().translate(width * 0.5F, barH + 14.0F, 560.0F);
            graphics.pose().scale(1.30F, 1.30F, 1.0F);
            int bw = mc.font.width(banner);
            int ba = Math.round(fade * 195.0F) << 24;
            graphics.fill(-bw / 2 - 12, -5, bw / 2 + 12, 13, ba | 0x160E04);
            graphics.fill(-bw / 2 - 12, -5, bw / 2 + 12, -4, (Math.round(fade * 255.0F) << 24) | 0xFFD84A);
            graphics.drawString(mc.font, banner, -bw / 2, 0, (Math.round(fade * 255.0F) << 24) | 0xFFE46B, true);
            graphics.pose().popPose();
         }
      }
   }

   public static void renderWhiteAnimeWindLines(
      GuiGraphics graphics, int width, int height, float intensity, float age
   ) {
      if (intensity <= 0.01F) {
         return;
      }
      Matrix4f pose = graphics.pose().last().pose();
      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      RenderSystem.disableDepthTest();
      RenderSystem.setShader(GameRenderer::getPositionColorShader);

      BufferBuilder buf = Tesselator.getInstance().getBuilder();
      buf.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

      float cx = width * 0.5F;
      float cy = height * 0.5F;
      float outerR = (float)Math.hypot(width, height) * 0.62F;
      float s = Mth.clamp(intensity, 0.0F, 1.0F);
      int rays = 28;

      for (int i = 0; i < rays; i++) {
         float jitter = 0.04F * Mth.sin(age * 0.85F + i * 2.17F);
         float ang = (float)(Math.PI * 2.0 * i / rays) + jitter;
         float pulse = (age * 0.45F + i * 0.31F) % 1.0F;
         float innerRatio = 0.58F + 0.14F * ((float)Math.sin(pulse * Math.PI));
         float innerR = outerR * innerRatio;
         float halfTip = (0.007F + 0.006F * (i % 3 == 0 ? 1.0F : 0.45F)) * (0.75F + 0.35F * s);

         float x0 = cx + Mth.cos(ang) * innerR;
         float y0 = cy + Mth.sin(ang) * innerR;
         float x1 = cx + Mth.cos(ang - halfTip) * outerR;
         float y1 = cy + Mth.sin(ang - halfTip) * outerR;
         float x2 = cx + Mth.cos(ang + halfTip) * outerR;
         float y2 = cy + Mth.sin(ang + halfTip) * outerR;

         float tipAlpha = s * (0.28F + 0.18F * (i % 2));
         buf.vertex(pose, x0, y0, 0.0F).color(1.0F, 1.0F, 1.0F, 0.0F).endVertex();
         buf.vertex(pose, x1, y1, 0.0F).color(1.0F, 1.0F, 1.0F, tipAlpha).endVertex();
         buf.vertex(pose, x2, y2, 0.0F).color(0.96F, 0.99F, 1.0F, tipAlpha).endVertex();
      }

      BufferUploader.drawWithShader(buf.end());
      RenderSystem.enableDepthTest();
      RenderSystem.disableBlend();
   }

   private static void renderHexagonRadar(
      GuiGraphics graphics,
      Minecraft mc,
      float cx,
      float cy,
      float radius,
      String[] letters,
      int accentRgb,
      int secondaryRgb,
      float grow,
      float alpha
   ) {
      Matrix4f pose = graphics.pose().last().pose();
      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      RenderSystem.disableDepthTest();
      RenderSystem.setShader(GameRenderer::getPositionColorShader);

      float ar = ((accentRgb >> 16) & 0xFF) / 255.0F;
      float ag = ((accentRgb >> 8) & 0xFF) / 255.0F;
      float ab = (accentRgb & 0xFF) / 255.0F;
      float sr = ((secondaryRgb >> 16) & 0xFF) / 255.0F;
      float sg = ((secondaryRgb >> 8) & 0xFF) / 255.0F;
      float sb = (secondaryRgb & 0xFF) / 255.0F;

      BufferBuilder buf = Tesselator.getInstance().getBuilder();
      buf.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

      // Anillos concentricos E..A (5 niveles)
      for (int ring = 1; ring <= 5; ring++) {
         float r = radius * (ring / 5.0F);
         float lineA = (ring == 5 ? 0.65F : 0.26F) * alpha;
         for (int i = 0; i < 6; i++) {
            float a0 = (float)(-Math.PI * 0.5 + (Math.PI * 2.0 * i) / 6.0);
            float a1 = (float)(-Math.PI * 0.5 + (Math.PI * 2.0 * ((i + 1) % 6)) / 6.0);
            drawThickSegment(buf, pose, cx + Mth.cos(a0) * r, cy + Mth.sin(a0) * r, cx + Mth.cos(a1) * r, cy + Mth.sin(a1) * r, ring == 5 ? 1.15F : 0.75F, 0.85F, 0.90F, 1.0F, lineA);
         }
      }

      // Radios desde el centro
      for (int i = 0; i < 6; i++) {
         float a = (float)(-Math.PI * 0.5 + (Math.PI * 2.0 * i) / 6.0);
         drawThickSegment(buf, pose, cx, cy, cx + Mth.cos(a) * radius, cy + Mth.sin(a) * radius, 0.7F, 0.85F, 0.90F, 1.0F, 0.28F * alpha);
      }

      // Poligono relleno de estadisticas
      float[] vx = new float[6];
      float[] vy = new float[6];
      for (int i = 0; i < 6; i++) {
         float a = (float)(-Math.PI * 0.5 + (Math.PI * 2.0 * i) / 6.0);
         float statR = radius * rankToRatio(letters[i]) * grow;
         vx[i] = cx + Mth.cos(a) * statR;
         vy[i] = cy + Mth.sin(a) * statR;
      }

      for (int i = 0; i < 6; i++) {
         int next = (i + 1) % 6;
         buf.vertex(pose, cx, cy, 0.0F).color(sr, sg, sb, 0.50F * alpha).endVertex();
         buf.vertex(pose, vx[i], vy[i], 0.0F).color(ar, ag, ab, 0.58F * alpha).endVertex();
         buf.vertex(pose, vx[next], vy[next], 0.0F).color(ar, ag, ab, 0.58F * alpha).endVertex();
         drawThickSegment(buf, pose, vx[i], vy[i], vx[next], vy[next], 1.55F, ar, ag, ab, 0.95F * alpha);
      }

      BufferUploader.drawWithShader(buf.end());
      RenderSystem.enableDepthTest();
      RenderSystem.disableBlend();

      // Etiquetas VEL/RES/... y letras A..E alrededor del hexagono
      for (int i = 0; i < 6; i++) {
         float a = (float)(-Math.PI * 0.5 + (Math.PI * 2.0 * i) / 6.0);
         float labelDist = radius + 12.5F;
         int lx = Math.round(cx + Mth.cos(a) * labelDist);
         int ly = Math.round(cy + Mth.sin(a) * (radius + 9.0F));
         String txt = STAT_LABELS[i] + " " + letters[i];
         int col = (Math.round(alpha * 255.0F) << 24) | (rankColor(letters[i]) & 0xFFFFFF);
         graphics.drawCenteredString(mc.font, txt, lx, ly - 4, col);
      }
   }

   private static float rankToRatio(String letter) {
      return switch (letter) {
         case "A" -> 1.00F;
         case "B" -> 0.80F;
         case "C" -> 0.60F;
         case "D" -> 0.40F;
         default -> 0.22F;
      };
   }

   private static int rankColor(String letter) {
      return switch (letter) {
         case "A" -> 0xFF70FF96;
         case "B" -> 0xFF73D6FF;
         case "C" -> 0xFFFFDF66;
         case "D" -> 0xFFFF9654;
         default -> 0xFFFF6666;
      };
   }

   private static void fillScreen(GuiGraphics graphics, int width, int height, int argb) {
      graphics.pose().pushPose();
      graphics.pose().translate(0.0F, 0.0F, 535.0F);
      graphics.fill(0, 0, width, height, argb);
      graphics.pose().popPose();
   }

   private static void drawThickSegment(
      BufferBuilder buf, Matrix4f pose, float x0, float y0, float x1, float y1, float halfW, float r, float g, float b, float a
   ) {
      float dx = x1 - x0;
      float dy = y1 - y0;
      float len = Mth.sqrt(dx * dx + dy * dy);
      if (len < 1.0E-4F) {
         return;
      }
      float nx = (-dy / len) * halfW;
      float ny = (dx / len) * halfW;
      buf.vertex(pose, x0 - nx, y0 - ny, 0.0F).color(r, g, b, a).endVertex();
      buf.vertex(pose, x1 - nx, y1 - ny, 0.0F).color(r, g, b, a).endVertex();
      buf.vertex(pose, x1 + nx, y1 + ny, 0.0F).color(r, g, b, a).endVertex();
      buf.vertex(pose, x0 - nx, y0 - ny, 0.0F).color(r, g, b, a).endVertex();
      buf.vertex(pose, x1 + nx, y1 + ny, 0.0F).color(r, g, b, a).endVertex();
      buf.vertex(pose, x0 + nx, y0 + ny, 0.0F).color(r, g, b, a).endVertex();
   }

   private static void addQuad(
      BufferBuilder buf, Matrix4f pose, float x0, float y0, float x1, float y1,
      float r0, float g0, float b0, float a0, float r1, float g1, float b1, float a1
   ) {
      buf.vertex(pose, x0, y0, 0.0F).color(r0, g0, b0, a0).endVertex();
      buf.vertex(pose, x0, y1, 0.0F).color(r1, g1, b1, a1).endVertex();
      buf.vertex(pose, x1, y1, 0.0F).color(r1, g1, b1, a1).endVertex();
      buf.vertex(pose, x0, y0, 0.0F).color(r0, g0, b0, a0).endVertex();
      buf.vertex(pose, x1, y1, 0.0F).color(r1, g1, b1, a1).endVertex();
      buf.vertex(pose, x1, y0, 0.0F).color(r0, g0, b0, a0).endVertex();
   }

   private static void addQuadH(
      BufferBuilder buf, Matrix4f pose, float x0, float y0, float x1, float y1,
      float r0, float g0, float b0, float a0, float r1, float g1, float b1, float a1
   ) {
      buf.vertex(pose, x0, y0, 0.0F).color(r0, g0, b0, a0).endVertex();
      buf.vertex(pose, x0, y1, 0.0F).color(r0, g0, b0, a0).endVertex();
      buf.vertex(pose, x1, y1, 0.0F).color(r1, g1, b1, a1).endVertex();
      buf.vertex(pose, x0, y0, 0.0F).color(r0, g0, b0, a0).endVertex();
      buf.vertex(pose, x1, y1, 0.0F).color(r1, g1, b1, a1).endVertex();
      buf.vertex(pose, x1, y0, 0.0F).color(r1, g1, b1, a1).endVertex();
   }

   private static void addQuadV(
      BufferBuilder buf, Matrix4f pose, float x0, float y0, float x1, float y1,
      float r0, float g0, float b0, float a0, float r1, float g1, float b1, float a1
   ) {
      addQuad(buf, pose, x0, y0, x1, y1, r0, g0, b0, a0, r1, g1, b1, a1);
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }
}
