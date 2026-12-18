package com.blockclover.worldgen;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;

final class ContinentalDressingArchive {
   private final DataInputStream input;
   private final boolean compact;
   private byte[] scratch;

   ContinentalDressingArchive(DataInputStream input) throws IOException {
      this.input = input;
      int version = input.readInt();
      if (version != 1111704625 && version != 1111704626) {
         throw new IOException("Invalid dressing archive");
      } else {
         this.compact = version == 1111704626;
      }
   }

   byte[] tile(int tx, int tz, int length) throws IOException {
      if (length >= 0 && length <= 4194304) {
         byte[] bytes = new byte[length];
         if (!this.compact) {
            this.input.readFully(bytes);
            return bytes;
         } else {
            int size = this.input.readInt();
            int chunks = this.input.readUnsignedShort();
            int records = this.input.readInt();
            int headers = 4 * chunks;
            if (chunks <= 1024 && records >= 0 && records <= length / 2 && size >= headers + 2 * records && size <= length + length / 10) {
               if (this.scratch == null || this.scratch.length < size) {
                  this.scratch = new byte[Math.max(65536, size)];
               }

               this.input.readFully(this.scratch, 0, size);
               ByteBuffer ids = ByteBuffer.wrap(this.scratch, 0, headers);
               int tails = headers + 2 * records;
               ByteBuffer extra = ByteBuffer.wrap(this.scratch, tails, size - tails);
               ByteBuffer out = ByteBuffer.wrap(bytes);
               int chunk = -1;
               int index = 0;

               try {
                  while (ids.hasRemaining()) {
                     chunk += ids.getShort();
                     int count = ids.getShort() & '\uffff';
                     out.putShort((short)chunk).putShort((short)count);
                     int end = out.position() + count;

                     while (out.position() < end) {
                        if (index >= records) {
                           throw new IOException("Missing dressing record");
                        }

                        int kind = this.scratch[headers + index] & 255;
                        int local = this.scratch[headers + records + index] & 255;
                        index++;
                        out.put((byte)local).put((byte)kind);
                        if (kind >= 128) {
                           out.put(extra.get());
                        } else if (kind >= 64) {
                           out.putShort(extra.getShort()).putLong(extra.getLong()).putLong(extra.getLong());
                        } else if (kind >= 32) {
                           int code = extra.get() & 255;
                           if (code == 255) {
                              out.putLong(extra.getLong());
                           } else {
                              if (code >= 15) {
                                 throw new IOException("Invalid shrub scale code");
                              }

                              int x = tx * 512 + (chunk & 31) * 16 + (local & 15);
                              int z = tz * 512 + (chunk >> 5) * 16 + (local >> 4);
                              out.putDouble(shrubScale(Math.floorDiv(x, 10) + code % 5 - 1, Math.floorDiv(z, 10) + code / 5 - 1));
                           }
                        }
                     }

                     if (out.position() != end) {
                        throw new IOException("Misaligned dressing chunk");
                     }
                  }
               } catch (BufferOverflowException | BufferUnderflowException var22) {
                  throw new IOException("Incorrect packed dressing tile length", var22);
               }

               if (!out.hasRemaining() && index == records && !extra.hasRemaining()) {
                  return bytes;
               } else {
                  throw new IOException("Incomplete dressing tile");
               }
            } else {
               throw new IOException("Invalid packed dressing tile");
            }
         }
      } else {
         throw new IOException("Invalid dressing tile length");
      }
   }

   private static double shrubScale(int x, int z) {
      int h = x * 668265261 ^ z * 374761393 ^ 940576779;
      h = (h ^ h >>> 15) * -2048144789;
      h = (h ^ h >>> 13) * -1028477387;
      double noise = Integer.toUnsignedLong(h ^ h >>> 16) / 4.2949673E9F;
      return (0.65 + noise * 0.9) * 1.9;
   }
}
