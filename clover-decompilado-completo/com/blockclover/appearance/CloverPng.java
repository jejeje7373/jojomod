package com.blockclover.appearance;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

public final class CloverPng {
   private static final int[] SIGNATURE = new int[]{137, 80, 78, 71, 13, 10, 26, 10};

   private CloverPng() {
   }

   private static int channels(int type) {
      return switch (type) {
         case 0, 3 -> 1;
         default -> 0;
         case 2 -> 3;
         case 4 -> 2;
         case 6 -> 4;
      };
   }

   private static int u32(byte[] buf, int p) {
      return (buf[p] & 0xFF) << 24 | (buf[p + 1] & 0xFF) << 16 | (buf[p + 2] & 0xFF) << 8 | buf[p + 3] & 0xFF;
   }

   private static byte[] inflate(byte[] bytes) throws IOException {
      Inflater inflater = new Inflater();

      byte[] var10;
      try {
         inflater.setInput(bytes);
         ByteArrayOutputStream out = new ByteArrayOutputStream(bytes.length * 4);
         byte[] chunk = new byte[65536];

         while (!inflater.finished()) {
            int n = inflater.inflate(chunk);
            if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
               break;
            }

            out.write(chunk, 0, n);
         }

         var10 = out.toByteArray();
      } catch (DataFormatException var8) {
         throw new IOException("bad PNG data: " + var8.getMessage(), var8);
      } finally {
         inflater.end();
      }

      return var10;
   }

   public static CloverPng.Image decode(byte[] buf) throws IOException {
      if (buf.length < 8) {
         throw new IOException("not a PNG file");
      } else {
         for (int i = 0; i < 8; i++) {
            if ((buf[i] & 255) != SIGNATURE[i]) {
               throw new IOException("not a PNG file");
            }
         }

         int width = 0;
         int height = 0;
         int depth = 0;
         int type = -1;
         byte[] palette = null;
         byte[] trns = null;
         ByteArrayOutputStream idat = new ByteArrayOutputStream();
         int p = 8;

         while (p + 8 <= buf.length) {
            int len = u32(buf, p);
            if (len < 0 || p + 8 + len > buf.length) {
               throw new IOException("truncated PNG chunk");
            }

            String name = new String(buf, p + 4, 4, StandardCharsets.ISO_8859_1);
            int data = p + 8;
            if (name.equals("IHDR")) {
               width = u32(buf, data);
               height = u32(buf, data + 4);
               depth = buf[data + 8] & 255;
               type = buf[data + 9] & 255;
               if (buf[data + 12] != 0) {
                  throw new IOException("interlaced PNG (save it without interlacing)");
               }
            } else if (name.equals("PLTE")) {
               palette = Arrays.copyOfRange(buf, data, data + len);
            } else if (name.equals("tRNS")) {
               trns = Arrays.copyOfRange(buf, data, data + len);
            } else if (name.equals("IDAT")) {
               idat.write(buf, data, len);
            } else if (name.equals("IEND")) {
               break;
            }

            p += 12 + len;
         }

         p = channels(type);
         if (p == 0) {
            throw new IOException("unsupported PNG colour type " + type);
         } else if (depth == 16) {
            throw new IOException("16-bit PNG (save it as 8-bit)");
         } else if (depth != 8 && (depth >= 8 || type != 0 && type != 3)) {
            throw new IOException("unsupported PNG bit depth " + depth);
         } else if (type == 3 && palette == null) {
            throw new IOException("palette PNG without a palette");
         } else if (width > 0 && height > 0 && (long)width * height <= 67108864L) {
            byte[] raw = inflate(idat.toByteArray());
            int bpp = Math.max(1, p * depth >> 3);
            int stride = (width * p * depth + 7) / 8;
            if (raw.length < (long)(stride + 1) * height) {
               throw new IOException("truncated PNG data");
            } else {
               int[] out = new int[width * height];
               int[] prev = new int[stride];
               int[] cur = new int[stride];
               int maxGrey = (1 << depth) - 1;

               for (int y = 0; y < height; y++) {
                  int filter = raw[y * (stride + 1)] & 255;

                  for (int ix = 0; ix < stride; ix++) {
                     int x = raw[y * (stride + 1) + 1 + ix] & 255;
                     int a = ix >= bpp ? cur[ix - bpp] : 0;
                     int b = prev[ix];
                     int c = ix >= bpp ? prev[ix - bpp] : 0;
                     int v;
                     if (filter == 0) {
                        v = x;
                     } else if (filter == 1) {
                        v = x + a;
                     } else if (filter == 2) {
                        v = x + b;
                     } else if (filter == 3) {
                        v = x + (a + b >> 1);
                     } else {
                        if (filter != 4) {
                           throw new IOException("bad PNG filter " + filter + " on row " + y);
                        }

                        int pp = a + b - c;
                        int pa = Math.abs(pp - a);
                        int pb = Math.abs(pp - b);
                        int pc = Math.abs(pp - c);
                        v = x + (pa <= pb && pa <= pc ? a : (pb <= pc ? b : c));
                     }

                     cur[ix] = v & 0xFF;
                  }

                  for (int x = 0; x < width; x++) {
                     int al = 255;
                     int r;
                     int g;
                     int bl;
                     if (depth < 8) {
                        int bit = x * depth;
                        int s = cur[bit >> 3] >> 8 - depth - (bit & 7) & maxGrey;
                        if (type == 3) {
                           r = palette[s * 3] & 255;
                           g = palette[s * 3 + 1] & 255;
                           bl = palette[s * 3 + 2] & 255;
                           al = trns != null && s < trns.length ? trns[s] & 255 : 255;
                        } else {
                           r = g = bl = (int)Math.floor(s * 255.0 / maxGrey + 0.5);
                           if (trns != null && trns.length >= 2 && ((trns[0] & 255) << 8 | trns[1] & 255) == s) {
                              al = 0;
                           }
                        }
                     } else {
                        int s = x * p;
                        if (type == 6) {
                           r = cur[s];
                           g = cur[s + 1];
                           bl = cur[s + 2];
                           al = cur[s + 3];
                        } else if (type == 2) {
                           r = cur[s];
                           g = cur[s + 1];
                           bl = cur[s + 2];
                           if (trns != null && trns.length >= 6 && (trns[1] & 255) == r && (trns[3] & 255) == g && (trns[5] & 255) == bl) {
                              al = 0;
                           }
                        } else if (type == 0) {
                           r = g = bl = cur[s];
                           if (trns != null && trns.length >= 2 && (trns[1] & 255) == r) {
                              al = 0;
                           }
                        } else if (type == 4) {
                           r = g = bl = cur[s];
                           al = cur[s + 1];
                        } else {
                           int ix = cur[s];
                           r = palette[ix * 3] & 255;
                           g = palette[ix * 3 + 1] & 255;
                           bl = palette[ix * 3 + 2] & 255;
                           al = trns != null && ix < trns.length ? trns[ix] & 255 : 255;
                        }
                     }

                     out[y * width + x] = al << 24 | r << 16 | g << 8 | bl;
                  }

                  int[] swap = prev;
                  prev = cur;
                  cur = swap;
               }

               return new CloverPng.Image(width, height, out);
            }
         } else {
            throw new IOException("bad PNG size " + width + "x" + height);
         }
      }
   }

   public record Image(int width, int height, int[] argb) {
   }
}
