package net.arna.jcraft.client.util;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;

public record AlphaMultiBufferSource(MultiBufferSource delegate, float alpha) implements MultiBufferSource {
   public VertexConsumer getBuffer(RenderType renderType) {
      return new AlphaVertexConsumer(this.delegate.getBuffer(blendable(renderType)), this.alpha);
   }

   private static RenderType blendable(RenderType renderType) {
      return renderType != Sheets.cutoutBlockSheet() && renderType != Sheets.solidBlockSheet() && renderType != Sheets.translucentCullBlockSheet() ? renderType : Sheets.translucentItemSheet();
   }
}
