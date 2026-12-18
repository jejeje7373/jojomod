package com.blockclover.client.stats;

import com.blockclover.mixin.NameplateStrata;
import com.mojang.blaze3d.textures.GpuTextureView;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Font.GlyphVisitor;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.ColoredRectangleRenderState;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

final class NameplateBatch implements PlayerPlatePaint.FillSink {
   private final GuiRenderState target = new GuiRenderState();
   private final Map<GpuTextureView, List<GlyphRenderState>> pages = new IdentityHashMap<>();
   private final List<List<GlyphRenderState>> order = new ArrayList<>();
   private Matrix3x2f pose = new Matrix3x2f();

   NameplateBatch(GuiRenderState gui) {
      Object layer = ((NameplateStrata)this.target).blockclover$strata().getFirst();
      ((NameplateStrata)gui).blockclover$strata().add(layer);
      gui.nextStratum();
   }

   void position(int x, int bottom, int unit, float invScale) {
      this.pose = new Matrix3x2f().scaling(invScale).translate(x, bottom).scale(unit);
   }

   @Override
   public void fill(int x0, int y0, int x1, int y1, int colour) {
      this.target
         .addGlyphToCurrentLayer(
            new ColoredRectangleRenderState(RenderPipelines.GUI, TextureSetup.noTexture(), this.pose, x0, y0, x1, y1, colour, colour, null, null)
         );
   }

   void text(NameplateBatch.Line line, int y) {
      line.pose.set(this.pose).translate(0.0F, y);

      for (GlyphRenderState glyph : line.glyphs) {
         GpuTextureView page = glyph.renderable().textureView();
         List<GlyphRenderState> items = this.pages.get(page);
         if (items == null) {
            items = new ArrayList<>();
            this.pages.put(page, items);
            this.order.add(items);
         }

         items.add(glyph);
      }
   }

   void finish() {
      for (List<GlyphRenderState> page : this.order) {
         for (GlyphRenderState glyph : page) {
            this.target.addGlyphToCurrentLayer(glyph);
         }
      }
   }

   static final class Line implements GlyphVisitor {
      private final List<GlyphRenderState> glyphs = new ArrayList<>();
      private final Matrix3x2f pose = new Matrix3x2f();
      @Nullable
      private Component value;
      private int ink;
      private int width;
      private boolean animated;

      int measure(Font font, @Nullable Component next, int colour) {
         if (this.animated || colour != this.ink || !Objects.equals(this.value, next)) {
            this.glyphs.clear();
            this.value = next;
            this.ink = colour;
            this.width = next == null ? 0 : font.width(next);
            this.animated = false;
            if (next != null) {
               FormattedCharSequence text = next.getVisualOrderText();
               this.animated = !text.accept((i, style, code) -> !style.isObfuscated());
               font.prepareText(text, -this.width / 2, 0.0F, colour, false, false, 0).visit(this);
            }
         }

         return this.width;
      }

      public void acceptRenderable(TextRenderable glyph) {
         this.glyphs.add(new GlyphRenderState(this.pose, glyph, null));
      }
   }
}
