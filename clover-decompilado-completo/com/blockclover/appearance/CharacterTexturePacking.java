package com.blockclover.appearance;

import java.util.ArrayList;
import java.util.List;

public final class CharacterTexturePacking {
   public static final int LAYERS = 3;
   private static final int HAIR = 1;
   private static final List<Integer> BODY_FIRST = List.of(0, 1, 2);
   private static final List<Integer> HAIR_FIRST = List.of(1, 0, 2);

   private CharacterTexturePacking() {
   }

   public static CharacterTexturePacking.Page layout(List<CloverGeoMesh.Mesh> meshes, List<CloverLookComposer.Texture> layers) {
      if (layers.size() == 3 && meshes.size() == 3) {
         int width = layers.getFirst().width();
         boolean polygonHair = meshes.get(1).cubes().stream().flatMap(cubex -> cubex.quads().stream()).anyMatch(quadx -> quadx.face().equals("poly_mesh"));
         CharacterTexturePacking.Strip[] strips = new CharacterTexturePacking.Strip[3];
         int used = 0;

         for (int i : polygonHair ? HAIR_FIRST : BODY_FIRST) {
            CloverLookComposer.Texture texture = layers.get(i);
            if (texture.width() != width || !texture.mips().isEmpty()) {
               throw new IllegalArgumentException("incompatible texture width or mip levels on " + texture.id());
            }

            int height = texture.height();
            boolean atOrigin = polygonHair && i == 1 && texture.id().equals("hair") && height > 0 && Integer.bitCount(height) == 1;
            int first = height;
            int last = -1;

            for (CloverGeoMesh.Cube cube : meshes.get(i).cubes()) {
               for (CloverGeoMesh.Quad quad : cube.quads()) {
                  if (quad.face().equals("poly_mesh") && !atOrigin) {
                     throw new IllegalArgumentException("polygon UVs require their original texture on " + texture.id());
                  }

                  for (int v = 1; v < quad.uv().length; v += 2) {
                     double value = quad.uv()[v];
                     if (!(value >= 0.0) || !(value <= 1.0)) {
                        throw new IllegalArgumentException("V outside the texture on " + texture.id());
                     }

                     int row = (int)Math.floor(value * height);
                     first = Math.min(first, row);
                     last = Math.max(last, row);
                  }
               }
            }

            first = !atOrigin && last >= 0 ? first - 1 : 0;
            last = Math.min(height, last + 1);
            strips[i] = new CharacterTexturePacking.Strip(height, first, last, used);
            used += last - first + 1;
         }

         return new CharacterTexturePacking.Page(width, Integer.highestOneBit(used - 1) << 1, List.of(strips));
      } else {
         throw new IllegalArgumentException("a character page needs body, hair and outfit");
      }
   }

   public record Page(int width, int height, List<CharacterTexturePacking.Strip> strips) {
      public Page(int width, int height, List<CharacterTexturePacking.Strip> strips) {
         strips = List.copyOf(strips);
         this.width = width;
         this.height = height;
         this.strips = strips;
      }

      public void pack(List<CloverLookComposer.Texture> layers, CharacterTexturePacking.Sink sink) {
         for (int i = 0; i < this.strips.size(); i++) {
            CharacterTexturePacking.Strip strip = this.strips.get(i);
            int[] pixels = layers.get(i).argb();

            for (int y = strip.firstRow(); y <= strip.lastRow(); y++) {
               int row = Math.clamp((long)y, 0, strip.height() - 1) * this.width;
               int outY = strip.top() + y - strip.firstRow();

               for (int x = 0; x < this.width; x++) {
                  sink.set(x, outY, pixels[row + x]);
               }
            }
         }
      }

      public CloverGeoMesh.Mesh remap(int layer, CloverGeoMesh.Mesh mesh) {
         CharacterTexturePacking.Strip strip = this.strips.get(layer);
         List<CloverGeoMesh.Cube> cubes = new ArrayList<>(mesh.cubes().size());

         for (CloverGeoMesh.Cube cube : mesh.cubes()) {
            List<CloverGeoMesh.Quad> quads = new ArrayList<>(cube.quads().size());

            for (CloverGeoMesh.Quad quad : cube.quads()) {
               double[] uv = (double[])quad.uv().clone();

               for (int v = 1; v < uv.length; v += 2) {
                  uv[v] = strip.remapV(uv[v], this.height);
               }

               quads.add(new CloverGeoMesh.Quad(quad.pos(), uv, quad.normal(), quad.face()));
            }

            cubes.add(new CloverGeoMesh.Cube(cube.bone(), cube.part(), List.copyOf(quads)));
         }

         return new CloverGeoMesh.Mesh(this.width, this.height, List.copyOf(cubes));
      }
   }

   public interface Sink {
      void set(int var1, int var2, int var3);
   }

   public record Strip(int height, int firstRow, int lastRow, int top) {
      public double remapV(double v, int pageHeight) {
         return (v * this.height - this.firstRow + this.top) / pageHeight;
      }
   }
}
