package com.blockclover.mixin;

import com.blockclover.client.character.CharacterVertexStream;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin({BufferBuilder.class})
public abstract class CharacterBufferBuilderMixin implements CharacterVertexStream.Reservation {
   @Shadow
   @Final
   private ByteBufferBuilder buffer;
   @Shadow
   @Final
   private PrimitiveTopology primitiveTopology;
   @Shadow
   @Final
   private VertexFormat format;
   @Shadow
   @Final
   private int vertexSize;
   @Shadow
   private boolean building;
   @Shadow
   private int elementsToFill;
   @Shadow
   private int vertices;
   @Shadow
   private long vertexPointer;

   @Override
   public long blockclover$reserveEntityQuads(int count) {
      if (this.building
         && this.elementsToFill == 0
         && this.format == DefaultVertexFormat.ENTITY
         && this.vertexSize == 36
         && this.primitiveTopology == PrimitiveTopology.QUADS
         && (this.vertices & 3) == 0
         && count > 0
         && (count & 3) == 0
         && count <= 16777215 - this.vertices) {
         int bytes = count * this.vertexSize;
         long address = this.buffer.reserve(bytes);
         this.vertexPointer = address + bytes - this.vertexSize;
         this.vertices += count;
         return address;
      } else {
         return 0L;
      }
   }
}
