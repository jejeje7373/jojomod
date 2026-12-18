package com.blockclover.client.farming;

import com.blockclover.BlockClover;
import com.blockclover.client.ui.hud.HudVitalsRules;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.FontDescription.Resource;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

final class FarmPaint {
   static final int INK = -13620448;
   static final int DIM = -10134200;
   static final int LIGHT = -596035;
   static final int GREEN = -11967938;
   private static final Map<String, Identifier> TEXTURES = new HashMap<>();
   static float alpha = 1.0F;

   private FarmPaint() {
   }

   static int faded(int color) {
      if (alpha >= 1.0F) {
         return color;
      } else {
         int a = Math.round((color >>> 24) * alpha);
         return (a == 0 ? 0 : Math.max(4, a)) << 24 | color & 16777215;
      }
   }

   static void fill(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
      g.fill(x0, y0, x1, y1, faded(color));
   }

   static Component words(String key, Object... args) {
      return Component.translatable("farming.blockclover." + key, args);
   }

   static Component item(String id) {
      return words("item." + id + ".name");
   }

   static Component notice(String value) {
      if (value.startsWith("cooldown|")) {
         return words("notice.cooldown", value.substring(9));
      } else if (!value.startsWith("ate|")) {
         return words("notice." + value);
      } else {
         String[] result = value.split("\\|");
         if (result.length != 4) {
            return words("notice.ate");
         } else {
            try {
               float healed = Float.parseFloat(result[3]);
               LocalPlayer player = Minecraft.getInstance().player;
               return healed > 0.0F && player != null
                  ? words("basket.recovered", health(healed), health(player.getHealth()), health(player.getMaxHealth()))
                  : words("basket.consumed", item(result[1]), Integer.parseInt(result[2]));
            } catch (NumberFormatException var4) {
               return words("notice.ate");
            }
         }
      }
   }

   static String health(float points) {
      return HudVitalsRules.fmt(points);
   }

   static String number(float value) {
      float rounded = Math.round(value * 10.0F) / 10.0F;
      return rounded == (int)rounded ? Integer.toString((int)rounded) : Float.toString(rounded);
   }

   static Component face(Component value, FarmPaint.Face face) {
      return value.copy().withStyle(style -> style.withFont(face.font));
   }

   static void image(GuiGraphicsExtractor g, String name, int x, int y, int w, int h) {
      image(g, name, x, y, w, h, -1);
   }

   static void image(GuiGraphicsExtractor g, String name, int x, int y, int w, int h, int tint) {
      section(g, "gui/farming/" + name, x, y, w, h, 0, 0, w, h, w, h, tint);
   }

   static void portion(GuiGraphicsExtractor g, String id, int x, int y, int size) {
      portion(g, id, x, y, size, -1);
   }

   static void portion(GuiGraphicsExtractor g, String id, int x, int y, int size, int tint) {
      section(g, "item/farming/" + id, x, y, size, size, 0, 0, 32, 32, 32, 32, tint);
   }

   static void section(
      GuiGraphicsExtractor g, String name, int x, int y, int w, int h, int u, int v, int regionW, int regionH, int textureW, int textureH, int tint
   ) {
      Identifier id = TEXTURES.computeIfAbsent(name, key -> BlockClover.id("textures/" + key + ".png"));
      g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, u, v, w, h, regionW, regionH, textureW, textureH, faded(tint));
   }

   static void line(GuiGraphicsExtractor g, Component value, FarmPaint.Face face, int x, int y, int color) {
      g.text(Minecraft.getInstance().font, face(value, face), x, y + face.yOffset, faded(color), false);
   }

   static void centered(GuiGraphicsExtractor g, Component value, FarmPaint.Face face, int x, int y, int color) {
      Font font = Minecraft.getInstance().font;
      Component styled = face(value, face);
      g.text(font, styled, x - font.width(styled) / 2, y + face.yOffset, faded(color), false);
   }

   static void type(GuiGraphicsExtractor g, Component value, FarmPaint.Face face, int x, int y, int color, int align, int maxWidth) {
      Font font = Minecraft.getInstance().font;
      Component styled = face(value, face);
      int w = font.width(styled) - 1;
      FormattedCharSequence text = styled.getVisualOrderText();
      if (maxWidth > 0 && w > maxWidth) {
         Component dots = face(Component.literal(".."), face);
         FormattedText clipped = FormattedText.composite(new FormattedText[]{font.substrByWidth(styled, Math.max(0, maxWidth + 1 - font.width(dots))), dots});
         text = Language.getInstance().getVisualOrder(clipped);
         w = font.width(text) - 1;
      }

      g.text(font, text, align == 0 ? x : (align == 1 ? x - w / 2 : x - w), y + face.yOffset, faded(color), false);
   }

   static void step(GuiGraphicsExtractor g, int x, int y, int w, int h, int color, int corner) {
      fill(g, x + corner, y, x + w - corner, y + h, color);
      fill(g, x, y + corner, x + w, y + h - corner, color);
      if (corner > 1) {
         fill(g, x + 1, y + 1, x + w - 1, y + h - 1, color);
      }
   }

   static void wrap(GuiGraphicsExtractor g, Component value, FarmPaint.Face face, int x, int y, int width, int lines, int gap, int color) {
      Font font = Minecraft.getInstance().font;
      List<FormattedCharSequence> wrapped = font.split(face(value, face), width);

      for (int i = 0; i < Math.min(wrapped.size(), lines); i++) {
         g.text(font, wrapped.get(i), x, y + face.yOffset + i * gap, faded(color), false);
      }
   }

   static void plate(GuiGraphicsExtractor g, int centerX, int y, String id) {
      image(g, "plate", centerX - 56, y + 14, 112, 44);
      portion(g, id.isEmpty() ? "field_basket" : id, centerX - 32, y - 18, 64);
   }

   static void bevel(GuiGraphicsExtractor g, int x, int y, int w, int h, int edge, int top, int body) {
      fill(g, x + 2, y, x + w - 2, y + h, edge);
      fill(g, x, y + 2, x + w, y + h - 1, edge);
      fill(g, x + 2, y + 1, x + w - 2, y + h - 2, body);
      fill(g, x + 3, y + 2, x + w - 3, y + 3, top);
   }

   static enum Face {
      DISPLAY("display", 0),
      TEXT("text", 0),
      MICRO("micro", -1);

      final Resource font;
      final int yOffset;

      private Face(String name, int yOffset) {
         this.font = new Resource(BlockClover.id("farming/" + name));
         this.yOffset = yOffset;
      }
   }
}
