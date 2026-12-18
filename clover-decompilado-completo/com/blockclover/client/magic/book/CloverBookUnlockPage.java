package com.blockclover.client.magic.book;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.magic.CloverCastTable;
import com.blockclover.magic.UnlockMomentMotion;
import com.geckolib.cache.model.BakedGeoModel;
import com.geckolib.cache.model.GeoBone;
import com.geckolib.cache.model.GeoQuad;
import com.geckolib.cache.model.GeoVertex;
import com.geckolib.cache.model.cuboid.GeoCube;
import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.GeoRenderer;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.renderer.layer.GeoRenderLayer;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

final class CloverBookUnlockPage extends GeoRenderLayer<CloverBookFloatRenderer.BookAnimatable, Void, GeoRenderState> {
   static final DataTicket<UnlockMoment.View> VIEW = DataTicket.create("blockclover_book_unlock_page", UnlockMoment.View.class);
   private static final DataTicket<Float> FOIL = DataTicket.create("blockclover_book_unlock_foil", Float.class);
   private static final DataTicket<CloverBookUnlockPage.Print> PRINT = DataTicket.create("blockclover_book_unlock_print", CloverBookUnlockPage.Print.class);
   private static final Map<String, CloverBookUnlockPage.Print> PRINTS = new HashMap<>();
   private static final float LIFT = 8.0E-4F;
   @Nullable
   private static CloverBookUnlockPage.Drawn lastDrawn;
   private final String book;

   CloverBookUnlockPage(GeoRenderer<CloverBookFloatRenderer.BookAnimatable, Void, GeoRenderState> renderer, String book) {
      super(renderer);
      this.book = book;
   }

   @Nullable
   static CloverBookUnlockPage.Drawn lastDrawn() {
      return lastDrawn;
   }

   static void close() {
      TextureManager textures = Minecraft.getInstance().getTextureManager();

      for (CloverBookUnlockPage.Print print : PRINTS.values()) {
         if (print.texture != null) {
            textures.release(print.id);
         }
      }

      PRINTS.clear();
      lastDrawn = null;
   }

   public void addRenderData(CloverBookFloatRenderer.BookAnimatable book, Void object, GeoRenderState state, float partialTick) {
      if (book.unlock != null) {
         state.addGeckolibData(VIEW, book.unlock);
         state.addGeckolibData(FOIL, book.aura == null ? 0.0F : book.aura.foilAmount());
         CloverBookUnlockPage.Print print = PRINTS.get(this.book);
         if (print != null && print.ready()) {
            state.addGeckolibData(PRINT, print);
         }
      }
   }

   @Nullable
   static float[] skip(RenderPassInfo<GeoRenderState> info) {
      return info.renderState().hasGeckolibData(PRINT) ? ((CloverBookUnlockPage.Print)info.getGeckolibData(PRINT)).page : null;
   }

   @Nullable
   static CloverBookInk.Mesh ink(RenderPassInfo<GeoRenderState> info) {
      if (!info.renderState().hasGeckolibData(PRINT)) {
         return null;
      } else {
         CloverBookUnlockPage.Print print = (CloverBookUnlockPage.Print)info.getGeckolibData(PRINT);
         CloverBookUnlockPage.Quads quads = new CloverBookUnlockPage.Quads(print.page);
         info.model().render(info, quads, 0, OverlayTexture.NO_OVERLAY, -1);
         if (quads.count == 0) {
            return null;
         } else {
            lastDrawn = print.compose((UnlockMoment.View)info.getGeckolibData(VIEW), (Float)info.getGeckolibData(FOIL), quads.count / 4);
            float[] out = new float[quads.count * 6];
            float[] lift = quads.lift();

            for (int k = 0; k < quads.count; k++) {
               int n = k * 8;
               int o = k * 6;
               out[o] = quads.data[n] + lift[0];
               out[o + 1] = quads.data[n + 1] + lift[1];
               out[o + 2] = quads.data[n + 2] + lift[2];
               out[o + 3] = 0.5F + quads.data[n + 3] * 0.5F;
               out[o + 4] = quads.data[n + 4];
               out[o + 5] = 1.0F;
            }

            return new CloverBookInk.Mesh(print.id, out, quads.count);
         }
      }
   }

   public void submitRenderTask(RenderPassInfo<GeoRenderState> info, SubmitNodeCollector collector) {
      if (info.renderState().hasGeckolibData(VIEW) && info.willRender() && !info.model().isMissingno()) {
         UnlockMoment.View view = (UnlockMoment.View)info.getGeckolibData(VIEW);
         float foilLight = (Float)info.getGeckolibData(FOIL);
         CloverBookUnlockPage.Print print = PRINTS.computeIfAbsent(this.book, id -> CloverBookUnlockPage.Print.of(id, info.model()));
         if (print.ready() && info.renderState().hasGeckolibData(PRINT)) {
            info.renderPosed(
               () -> {
                  CloverBookUnlockPage.Quads quads = new CloverBookUnlockPage.Quads(print.page);
                  info.model().render(info, quads, info.packedLight(), OverlayTexture.NO_OVERLAY, -1);
                  if (quads.count != 0) {
                     lastDrawn = print.compose(view, foilLight, quads.count / 4);
                     float[] data = Arrays.copyOf(quads.data, quads.count * 8);
                     float[] lift = quads.lift();
                     int light = info.packedLight();
                     collector.submitCustomGeometry(
                        new PoseStack(),
                        RenderTypes.entityCutout(print.id),
                        (pose, buffer) -> {
                           for (int n = 0; n < data.length; n += 8) {
                              buffer.addVertex(data[n] + lift[0], data[n + 1] + lift[1], data[n + 2] + lift[2])
                                 .setColor(-1)
                                 .setUv(data[n + 3] * 0.5F, data[n + 4])
                                 .setOverlay(OverlayTexture.NO_OVERLAY)
                                 .setLight(light)
                                 .setNormal(data[n + 5], data[n + 6], data[n + 7]);
                           }
                        }
                     );
                  }
               }
            );
         }
      }
   }

   record Drawn(String book, int face, int head, boolean pen, float foil, float inkLight, int inked, int quads, int[] pageRect, int[] faceRect) {
   }

   private static final class Print {
      final String book;
      final Identifier id;
      final float[] page;
      final List<float[]> faces;
      final int ink;
      final int glow;
      private final CompletableFuture<CloverBookUnlockPage.Print.Loaded> loading;
      @Nullable
      private CloverBookUnlockPage.Print.Loaded loaded;
      @Nullable
      DynamicTexture texture;
      private long composed = -1L;
      private boolean failed;

      private Print(String book, float[] page, List<float[]> faces, int ink, int glow) {
         this.book = book;
         this.id = BlockClover.id("unlock_page/" + book);
         this.page = page;
         this.faces = faces;
         this.ink = ink;
         this.glow = glow;
         ResourceManager resources = Minecraft.getInstance().getResourceManager();
         this.loading = CompletableFuture.supplyAsync(
            () -> {
               try {
                  int[] size = new int[2];
                  byte[] print = read(resources, CloverBookTextures.color(book), size);
                  if (print == null) {
                     throw new IOException("no print for " + book);
                  } else {
                     int w = size[0];
                     int h = size[1];
                     byte[] foil = read(resources, CloverBookTextures.foil(book), size);
                     if (foil != null && (size[0] != w || size[1] != h)) {
                        foil = null;
                     }

                     UnlockMomentMotion.Ink ink0 = UnlockMomentMotion.data().ink();
                     List<int[]> rects = new ArrayList<>();
                     List<UnlockMomentMotion.WriteMap> maps = new ArrayList<>();
                     List<byte[]> lit = new ArrayList<>();
                     boolean[] foilOn = new boolean[faces.size()];
                     Map<String, UnlockMomentMotion.WriteMap> byRect = new HashMap<>();
                     Map<UnlockMomentMotion.WriteMap, byte[]> litOf = new HashMap<>();
                     byte[] foilPrint = foil;

                     for (int i = 0; i < faces.size(); i++) {
                        float[] f = faces.get(i);
                        int[] r = new int[]{Math.round(f[0] * w), Math.round(f[1] * h), Math.round(f[2] * w), Math.round(f[3] * h)};
                        rects.add(r);
                        UnlockMomentMotion.WriteMap map = byRect.computeIfAbsent(
                           Arrays.toString(r), key -> UnlockMomentMotion.writeMap(print, w, r[0], r[1], r[2], r[3], ink0)
                        );
                        maps.add(map);
                        lit.add(
                           foilPrint == null
                              ? null
                              : litOf.computeIfAbsent(map, key -> UnlockMomentMotion.litPaper(foilPrint, w, r[0], r[1], r[2], r[3], key, ink0))
                        );
                        int n = 0;
                        if (foil != null) {
                           for (int j = r[1]; j < r[1] + r[3]; j += 2) {
                              for (int k = r[0]; k < r[0] + r[2]; k += 2) {
                                 if ((foil[(j * w + k) * 4 + 3] & 255) > 128) {
                                    n++;
                                 }
                              }
                           }
                        }

                        foilOn[i] = n > r[2] * r[3] / 4.0 * 0.004;
                     }

                     return new CloverBookUnlockPage.Print.Loaded(w, h, print, foil, rects, maps, lit, foilOn);
                  }
               } catch (IOException var23) {
                  throw new UncheckedIOException(var23);
               }
            },
            Util.backgroundExecutor()
         );
      }

      @Nullable
      private static byte[] read(ResourceManager resources, Identifier id, int[] size) throws IOException {
         Optional<Resource> resource = resources.getResource(id);
         if (resource.isEmpty()) {
            return null;
         } else {
            byte[] var17;
            try (InputStream in = resource.get().open()) {
               NativeImage image = NativeImage.read(in);

               try {
                  int w = image.getWidth();
                  int h = image.getHeight();
                  byte[] out = new byte[w * h * 4];

                  for (int j = 0; j < h; j++) {
                     for (int i = 0; i < w; i++) {
                        int argb = image.getPixel(i, j);
                        int a = (j * w + i) * 4;
                        out[a] = (byte)(argb >> 16);
                        out[a + 1] = (byte)(argb >> 8);
                        out[a + 2] = (byte)argb;
                        out[a + 3] = (byte)(argb >>> 24);
                     }
                  }

                  size[0] = w;
                  size[1] = h;
                  var17 = out;
               } catch (Throwable var15) {
                  if (image != null) {
                     try {
                        image.close();
                     } catch (Throwable var14) {
                        var15.addSuppressed(var14);
                     }
                  }

                  throw var15;
               }

               if (image != null) {
                  image.close();
               }
            }

            return var17;
         }
      }

      static CloverBookUnlockPage.Print of(String book, BakedGeoModel model) {
         float[] page = north(model, "pages");
         List<float[]> faces = new ArrayList<>();
         int k = 1;

         while (true) {
            float[] leaf = north(model, "page_flip_" + k);
            if (leaf == null) {
               if (page != null) {
                  faces.add(page);
               }

               k = 16777215;
               int rim = 12566463;

               for (CloverCastTable.Book b : CloverCastTable.get().books()) {
                  if (b.id().equals(book)) {
                     k = b.glowTint();
                     rim = b.glowRim();
                  }
               }

               CloverBookUnlockPage.Print print = new CloverBookUnlockPage.Print(book, page == null ? new float[]{0.0F, 0.0F, 0.0F, 0.0F} : page, faces, rim, k);
               print.failed = page == null;
               BlockClover.LOGGER.info("Unlock page: {} faces {} page {}", new Object[]{book, faces.size(), Arrays.toString(print.page)});
               return print;
            }

            faces.add(leaf);
            k++;
         }
      }

      @Nullable
      private static float[] north(BakedGeoModel model, String name) {
         GeoBone bone = (GeoBone)model.getBone(name).orElse(null);
         GeoCube[] cubes = bone == null ? null : CeremonyBookSkin.cubesOf(bone);
         if (cubes != null && cubes.length != 0) {
            for (GeoQuad quad : cubes[0].quads()) {
               if (quad != null && quad.direction() == Direction.NORTH) {
                  float u0 = 1.0F;
                  float v0 = 1.0F;
                  float u1 = 0.0F;
                  float v1 = 0.0F;

                  for (GeoVertex v : quad.vertices()) {
                     u0 = Math.min(u0, v.texU());
                     u1 = Math.max(u1, v.texU());
                     v0 = Math.min(v0, v.texV());
                     v1 = Math.max(v1, v.texV());
                  }

                  return new float[]{u0, v0, u1 - u0, v1 - v0};
               }
            }

            return null;
         } else {
            return null;
         }
      }

      boolean ready() {
         if (this.failed) {
            return false;
         } else {
            if (this.loaded == null && this.loading.isDone()) {
               try {
                  this.loaded = this.loading.join();
               } catch (RuntimeException var2) {
                  this.failed = true;
                  BlockClover.LOGGER.error("Unlock page: cannot read the print of {}", this.book, var2);
               }
            }

            return this.loaded != null;
         }
      }

      CloverBookUnlockPage.Drawn compose(UnlockMoment.View view, float foilLight, int quads) {
         CloverBookUnlockPage.Print.Loaded L = this.loaded;
         UnlockMomentMotion.Frame f = view.frame();
         UnlockMomentMotion.Data D = UnlockMomentMotion.data();
         int i = Math.min(f.turned(), this.faces.size() - 1);
         int head = (int)Math.floor(255.0 * Math.clamp(f.written(), 0.0, 1.0));
         UnlockMomentMotion.WriteMap map = L.maps().get(i);
         int[] r = L.rects().get(i);
         double penLight = map.inked() > 0 ? f.pen() : 0.0;
         boolean pen = penLight > 0.0;
         byte[] lit = L.lit().get(i);
         float foil = lit == null ? 0.0F : foilLight;
         float inkLight = L.foilOn()[i] ? 0.0F : (float)(D.inkLight() * f.light());
         CloverBookUnlockPage.Drawn drawn = new CloverBookUnlockPage.Drawn(this.book, i, head, pen, foil, inkLight, map.inked(), quads, L.rects().getLast(), r);
         int w = map.w();
         int h = map.h();
         long key = (long)i << 32 | (long)head << 24 | Math.round(penLight * 255.0) << 16 | Math.round(foil * 255.0F) << 8 | Math.round(inkLight * 255.0F);
         if (this.texture != null && key == this.composed) {
            return drawn;
         } else {
            if (this.texture == null) {
               this.texture = new DynamicTexture(this.id.toString(), w * 2, h, false);
               Minecraft.getInstance().getTextureManager().register(this.id, this.texture);
            }

            this.composed = key;
            NativeImage out = this.texture.getPixels();
            if (out != null && out.getWidth() == w * 2 && out.getHeight() == h) {
               byte[] m = map.rgba();
               byte[] print = L.print();
               byte[] foilPrint = L.foil();
               double trail = D.ink().trail() * 255.0;
               double pool = D.ink().pool();
               double aspect = (double)w / h;
               double px = map.pen()[head * 2] / w;
               double py = map.pen()[head * 2 + 1] / h;
               int inkR = this.ink >> 16 & 0xFF;
               int inkG = this.ink >> 8 & 0xFF;
               int inkB = this.ink & 0xFF;
               int glowR = this.glow >> 16 & 0xFF;
               int glowG = this.glow >> 8 & 0xFF;
               int glowB = this.glow & 0xFF;

               for (int j = 0; j < h; j++) {
                  for (int k = 0; k < w; k++) {
                     int q = (j * w + k) * 4;
                     int src = ((r[1] + j) * L.width() + r[0] + k) * 4;
                     int turn = m[q + 3] & 255;
                     boolean inked = turn > 0;
                     boolean down = turn <= head;
                     int pr = print[src] & 255;
                     int pg = print[src + 1] & 255;
                     int pb = print[src + 2] & 255;
                     int mr = m[q] & 255;
                     int mg = m[q + 1] & 255;
                     int mb = m[q + 2] & 255;
                     out.setPixel(k, j, inked && !down ? 0xFF000000 | mr << 16 | mg << 8 | mb : 0xFF000000 | pr << 16 | pg << 8 | pb);
                     double a1 = 0.0;
                     if (inked && down && (inkLight > 0.0F || pen)) {
                        double stroke = Math.clamp(((mr - pr) * 0.299 + (mg - pg) * 0.587 + (mb - pb) * 0.114) / 255.0 * 5.0, 0.0, 1.0);
                        double fresh = pen ? penLight * smoothstep(head - trail, head, turn) : 0.0;
                        a1 = stroke * Math.max((double)inkLight, fresh);
                     }

                     double a2 = foil > 0.0F ? (foilPrint[src + 3] & 255) / 255.0 * foil : 0.0;
                     double a3 = 0.0;
                     if (pen) {
                        double dx = ((k + 0.5) / w - px) * aspect / pool;
                        double dy = ((j + 0.5) / h - py) / pool;
                        double d = dx * dx + dy * dy;
                        a3 = d < 16.0 ? 0.55 * penLight * Math.exp(-d) : 0.0;
                     }

                     double w1 = a1 * (1.0 - a2) * (1.0 - a3);
                     double w2 = a2 * (1.0 - a3);
                     double alpha = w1 + w2 + a3;
                     int light = 0;
                     if (alpha > 0.004) {
                        boolean bare = inked && !down;
                        int fr = foil <= 0.0F ? 0 : (bare ? lit[q] : foilPrint[src]) & 255;
                        int fg = foil <= 0.0F ? 0 : (bare ? lit[q + 1] : foilPrint[src + 1]) & 255;
                        int fb = foil <= 0.0F ? 0 : (bare ? lit[q + 2] : foilPrint[src + 2]) & 255;
                        light = (int)Math.round(alpha * 255.0) << 24
                           | channel((inkR * w1 + fr * w2 + glowR * a3) / alpha) << 16
                           | channel((inkG * w1 + fg * w2 + glowG * a3) / alpha) << 8
                           | channel((inkB * w1 + fb * w2 + glowB * a3) / alpha);
                     }

                     out.setPixel(w + k, j, light);
                  }
               }

               this.texture.upload();
               return drawn;
            } else {
               return drawn;
            }
         }
      }

      private static int channel(double v) {
         return Math.clamp(Math.round(v), 0, 255);
      }

      private static double smoothstep(double a, double b, double x) {
         double u = Math.clamp((x - a) / (b - a), 0.0, 1.0);
         return u * u * (3.0 - 2.0 * u);
      }

      private record Loaded(
         int width,
         int height,
         byte[] print,
         @Nullable byte[] foil,
         List<int[]> rects,
         List<UnlockMomentMotion.WriteMap> maps,
         List<byte[]> lit,
         boolean[] foilOn
      ) {
      }
   }

   private static final class Quads implements VertexConsumer {
      static final int STRIDE = 8;
      private final float u0;
      private final float v0;
      private final float u1;
      private final float v1;
      private float[] data = new float[256];
      private final float[] quad = new float[32];
      private int count;
      private int at;

      Quads(float[] page) {
         this.u0 = page[0];
         this.v0 = page[1];
         this.u1 = page[0] + page[2];
         this.v1 = page[1] + page[3];
      }

      public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
         int i = this.at++ * 8;
         this.quad[i] = x;
         this.quad[i + 1] = y;
         this.quad[i + 2] = z;
         this.quad[i + 3] = (u - this.u0) / (this.u1 - this.u0);
         this.quad[i + 4] = (v - this.v0) / (this.v1 - this.v0);
         this.quad[i + 5] = nx;
         this.quad[i + 6] = ny;
         this.quad[i + 7] = nz;
         if (this.at >= 4) {
            this.at = 0;

            for (int k = 0; k < 4; k++) {
               float p = this.quad[k * 8 + 3];
               float q = this.quad[k * 8 + 4];
               if (p < -1.0E-4F || p > 1.0001F || q < -1.0E-4F || q > 1.0001F) {
                  return;
               }
            }

            if ((this.count + 4) * 8 > this.data.length) {
               this.data = Arrays.copyOf(this.data, this.data.length * 2);
            }

            System.arraycopy(this.quad, 0, this.data, this.count * 8, this.quad.length);
            this.count += 4;
         }
      }

      float[] lift() {
         float x = 0.0F;
         float y = 0.0F;
         float z = 0.0F;

         for (int n = 0; n < this.count * 8; n += 8) {
            x += this.data[n + 5];
            y += this.data[n + 6];
            z += this.data[n + 7];
         }

         float length = (float)Math.sqrt(x * x + y * y + z * z);
         return length < 1.0E-6F ? new float[3] : new float[]{x / length * 8.0E-4F, y / length * 8.0E-4F, z / length * 8.0E-4F};
      }

      public VertexConsumer addVertex(float x, float y, float z) {
         throw new UnsupportedOperationException("book quads arrive whole");
      }

      public VertexConsumer setColor(int rgba) {
         return this;
      }

      public VertexConsumer setColor(int r, int g, int b, int a) {
         return this;
      }

      public VertexConsumer setUv(float u, float v) {
         return this;
      }

      public VertexConsumer setUv1(int u, int v) {
         return this;
      }

      public VertexConsumer setUv2(int u, int v) {
         return this;
      }

      public VertexConsumer setNormal(float x, float y, float z) {
         return this;
      }

      public VertexConsumer setLineWidth(float width) {
         return this;
      }
   }
}
