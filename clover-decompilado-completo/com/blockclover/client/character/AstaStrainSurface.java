package com.blockclover.client.character;

import com.blockclover.appearance.CloverGeoMesh;
import com.blockclover.appearance.CloverLookComposer;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.magic.CloverCastRigCore;
import com.blockclover.magic.CloverDemonSlayerRpg;
import com.blockclover.magic.CloverUnrealMove;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.InflaterInputStream;
import net.minecraft.client.player.AbstractClientPlayer;
import org.joml.Vector3d;

public final class AstaStrainSurface {
   private AstaStrainSurface() {
   }

   public static float pulse(double tick) {
      return (float)(0.975 + 0.025 * Math.cos(tick * Math.PI / 10.0));
   }

   public static float amount(AbstractClientPlayer player, double gameTick) {
      if (!CloverDemonSlayerRpg.active(player)) {
         return 0.0F;
      } else {
         ClientModes.Mode mode = ClientModes.get(player.getId(), gameTick);
         if (mode != null && "asta_demon_slayer_sword".equals(mode.state().moveId())) {
            float pulse = pulse(mode.s(gameTick));
            CloverCastRigCore rig = CloverPlayerAnimations.rig(mode.state().moveId());
            CloverUnrealMove.Timeline take = rig == null ? null : rig.takes(1);
            if (take != null && take.spec().sword() != null) {
               double[] interval = take.spec().sword();
               double tick = mode.poseTick(gameTick);
               return pulse * (float)Math.clamp(Math.min(tick - interval[0], interval[1] - tick) / 3.0, 0.0, 1.0);
            } else {
               return pulse;
            }
         } else {
            return pulse(gameTick);
         }
      }
   }

   private static double smooth(double x, double lo, double hi) {
      double t = Math.clamp((x - lo) / (hi - lo), 0.0, 1.0);
      return t * t * (3.0 - 2.0 * t);
   }

   private static double belly(double y, double lo, double peak, double hi) {
      return smooth(y, lo, peak) * (1.0 - smooth(y, peak, hi));
   }

   static AstaStrainSurface.Delta flex(double px, double y, double z, int side, boolean leg, boolean skin) {
      double x = side * px - (leg ? 2 : 6);
      if (leg) {
         double thigh = belly(y, 6.18, z < 0.0 ? 8.8 : 9.65, 11.95);
         double calf = belly(y, 4.4, 5.05, 6.12);
         return new AstaStrainSurface.Delta(
            side * x * (x < 0.0 ? 0.09 : 0.34) * (thigh + calf), z * ((z < 0.0 ? 0.34 : 0.26) * thigh + (z < 0.0 ? 0.17 : 0.38) * calf)
         );
      } else {
         double fore = belly(y, 12.75, 15.75, 18.3);
         double upper = belly(y, 17.9, z < 0.0 ? 20.2 : 21.3, 23.95);
         double relief = skin && y < 18.0 ? 0.115 * ridge(perimeter(x, z) + (side < 0 ? 0.55 : 0.0), y) : 0.0;
         return new AstaStrainSurface.Delta(
            side * x * (0.35 * fore + 0.32 * upper + relief / 2.0), z * (0.28 * fore + 0.34 * upper + relief / 2.0) - 0.12 * fore
         );
      }
   }

   private static double perimeter(double x, double z) {
      if (Math.abs(z) >= Math.abs(x)) {
         return z < 0.0 ? x + 2.0 : 10.0 - x;
      } else {
         return x > 0.0 ? 6.0 + z : 14.0 - z;
      }
   }

   private static double ridge(double s, double y) {
      float[] segments = AstaStrainSurface.Masks.RELIEF;
      double height = 0.0;

      for (int i = 0; i < segments.length; i += 6) {
         double ax = segments[i];
         double ay = segments[i + 1];
         double radius = segments[i + 2];
         double dx = segments[i + 3] - ax;
         double dy = segments[i + 4] - ay;
         double x = s - ax;
         if (x > 8.0) {
            x -= 16.0;
         }

         if (x < -8.0) {
            x += 16.0;
         }

         double t = Math.clamp((x * dx + (y - ay) * dy) / (dx * dx + dy * dy), 0.0, 1.0);
         radius += (segments[i + 5] - radius) * t;
         height = Math.max(height, 1.0 - smooth(Math.hypot(x - dx * t, y - ay - dy * t), radius * 0.35, radius + 0.12));
      }

      return height;
   }

   private static double sample(int index) {
      return (AstaStrainSurface.Masks.DATA[index] & 255) / 255.0;
   }

   private static int ink(Vector3d p, CloverGeoMesh.Quad face, int side, boolean leg, boolean skin) {
      double nx = -face.normal(0, 0);
      double ny = -face.normal(0, 1);
      double nz = face.normal(0, 2);
      double x = side * p.x - (leg ? 2 : 6);
      if (leg) {
         if (Math.abs(ny) > 0.5) {
            return -1;
         } else {
            double scale = 2.0 / Math.max(Math.abs(x), Math.abs(p.z));
            double s = nz < -0.5 ? 2.0 + x * scale : (nz > 0.5 ? 10.0 - x * scale : (side * nx > 0.0 ? 6.0 + p.z * scale : 14.0 - p.z * scale));
            return AstaStrainSurface.Tile.LEG.index(s + (side < 0 ? 0.55 : 0.0), p.y);
         }
      } else if (skin && !(p.y > 18.0) && !(ny > 0.5)) {
         return ny < -0.5 ? AstaStrainSurface.Tile.HAND.index(x, p.z) : AstaStrainSurface.Tile.ARM.index(perimeter(x, p.z) + (side < 0 ? 0.55 : 0.0), p.y);
      } else {
         return -1;
      }
   }

   private static int tint(int argb, int index, boolean skin, double amount) {
      if (index < 0) {
         return argb;
      } else {
         double high = sample(index) * amount;
         double low = sample(index + 1) * amount;
         if (high == 0.0 && low == 0.0) {
            return argb;
         } else {
            int result = argb & 0xFF000000;

            for (int shift = 0; shift <= 16; shift += 8) {
               int original = argb >>> shift & 0xFF;
               double target = shift == 0 ? 0.914 : (shift == 8 ? 0.969 : 1.0);
               double shadow = shift == 0 ? 0.32 : (shift == 8 ? 0.34 : 0.25);
               double value = skin
                  ? original + high * (255.0 * target - original) * 0.68 - low * original * shadow
                  : original * (1.0 + high * 0.32 - low * 0.24);
               result |= Math.clamp((long)((int)Math.round(value)), 0, 255) << shift;
            }

            return result;
         }
      }
   }

   private static boolean eligible(CloverGeoMesh.Cube cube) {
      if (!"bipedRightArm".equals(cube.bone())
         && !"bipedLeftArm".equals(cube.bone())
         && !"bipedRightLeg".equals(cube.bone())
         && !"bipedLeftLeg".equals(cube.bone())) {
         return false;
      } else {
         double top = Double.NEGATIVE_INFINITY;

         for (CloverGeoMesh.Quad q : cube.quads()) {
            if ("poly_mesh".equals(q.face())) {
               return false;
            }

            for (int a = 0; a < 3; a++) {
               double n = Math.abs(q.normal(0, a));
               if (n > 1.0E-6 && n < 0.999999) {
                  return false;
               }
            }

            for (int i = 0; i < 4; i++) {
               top = Math.max(top, 24.0 - q.pos()[3 * i + 1]);
            }
         }

         return !cube.bone().endsWith("Leg") || top > 4.4;
      }
   }

   static AstaStrainSurface.Baked bake(CloverGeoMesh.Mesh mesh, CloverLookComposer.Texture texture) {
      List<CloverGeoMesh.Cube> rest = new ArrayList<>();
      List<CloverGeoMesh.Cube> flexed = new ArrayList<>();
      List<AstaStrainSurface.Patch> patches = new ArrayList<>();
      boolean skin = texture.id().equals("body");
      int minWidth = 1;
      int area = 0;

      for (CloverGeoMesh.Cube cube : mesh.cubes()) {
         if (!eligible(cube)) {
            rest.add(cube);
         } else {
            for (CloverGeoMesh.Quad face : cube.quads()) {
               AstaStrainSurface.Patch p = new AstaStrainSurface.Patch(cube, face, texture);
               minWidth = Math.max(minWidth, p.w);
               area += p.w * p.h;
               patches.add(p);
            }
         }
      }

      int width = Math.max(minWidth, (int)Math.ceil(Math.sqrt(area)));
      int cursor = 0;
      int row = 0;
      int rowHeight = 0;

      for (AstaStrainSurface.Patch p : patches) {
         if (cursor + p.w > width) {
            row += rowHeight;
            cursor = 0;
            rowHeight = 0;
         }

         p.x = cursor;
         p.y = row;
         cursor += p.w;
         rowHeight = Math.max(rowHeight, p.h);
      }

      int height = Math.max(1, row + rowHeight);
      int[] atlas = new int[width * height * 9];

      for (AstaStrainSurface.Patch p : patches) {
         p.paint(atlas, width, height, texture, skin);
         flexed.add(p.surface(width * 3, height * 3, skin));
      }

      return new AstaStrainSurface.Baked(
         new CloverGeoMesh.Mesh(mesh.textureWidth(), mesh.textureHeight(), rest),
         new CloverGeoMesh.Mesh(width * 3, height * 3, flexed),
         new CloverLookComposer.Texture(texture.id(), texture.geo(), width * 3, height * 3, atlas, List.of())
      );
   }

   record Baked(CloverGeoMesh.Mesh rest, CloverGeoMesh.Mesh affected, CloverLookComposer.Texture atlas) {
   }

   record Delta(double x, double z) {
   }

   private static final class Masks {
      static final byte[] DATA = read();
      static final int IMAGE_BYTES = 38912;
      static final float[] RELIEF = relief();

      private static float[] relief() {
         FloatBuffer tail = ByteBuffer.wrap(DATA, 38912, DATA.length - 38912).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
         float[] result = new float[tail.remaining()];
         tail.get(result);
         return result;
      }

      private static byte[] read() {
         try {
            byte[] var3;
            try (InputStream raw = AstaStrainSurface.class.getResourceAsStream("/assets/blockclover/character/asta_strain.mask")) {
               if (raw == null) {
                  throw new IOException("Missing Asta strain masks");
               }

               try (InflaterInputStream stream = new InflaterInputStream(raw)) {
                  byte[] data = stream.readAllBytes();
                  if (data.length <= 38912 || (data.length - 38912) % 24 != 0) {
                     throw new IOException("Invalid Asta strain masks");
                  }

                  var3 = data;
               }
            }

            return var3;
         } catch (IOException var8) {
            throw new IllegalStateException(var8);
         }
      }
   }

   private static final class Patch {
      final CloverGeoMesh.Quad face;
      final CloverGeoMesh.Cube cube;
      final boolean leg;
      final int side;
      final Vector3d origin;
      final Vector3d along;
      final Vector3d down;
      final int w;
      final int h;
      final int cols;
      final int rows;
      int x;
      int y;

      Patch(CloverGeoMesh.Cube cube, CloverGeoMesh.Quad face, CloverLookComposer.Texture texture) {
         this.cube = cube;
         this.face = face;
         this.leg = cube.bone().endsWith("Leg");
         this.side = cube.bone().contains("Right") ? 1 : -1;
         this.origin = point(face, 0);
         this.along = point(face, 1).sub(this.origin);
         this.down = point(face, 3).sub(this.origin);
         this.cols = Math.max(1, (int)Math.ceil(this.along.length() * 2.0));
         this.rows = Math.max(1, (int)Math.ceil(this.down.length() * 2.0));
         this.w = texels(texture, face, 1, this.along.length());
         this.h = texels(texture, face, 3, this.down.length());
      }

      private static int texels(CloverLookComposer.Texture texture, CloverGeoMesh.Quad face, int corner, double length) {
         double du = (face.uv()[corner * 2] - face.uv()[0]) * texture.width();
         double dv = (face.uv()[corner * 2 + 1] - face.uv()[1]) * texture.height();
         return Math.max(1, (int)Math.ceil(Math.max(8.0 * length, Math.hypot(du, dv))));
      }

      private static Vector3d point(CloverGeoMesh.Quad face, int corner) {
         int i = 3 * corner;
         return new Vector3d(-face.pos()[i], 24.0 - face.pos()[i + 1], face.pos()[i + 2]);
      }

      private Vector3d at(double u, double v, Vector3d out) {
         return out.set(this.origin).fma(u, this.along).fma(v, this.down);
      }

      void paint(int[] atlas, int width, int height, CloverLookComposer.Texture texture, boolean skin) {
         double[] uv = this.face.uv();
         Vector3d p = new Vector3d();

         for (int j = 0; j < this.h; j++) {
            for (int i = 0; i < this.w; i++) {
               double u = (i + 0.5) / this.w;
               double v = (j + 0.5) / this.h;
               int tx = Math.clamp((long)((int)Math.floor(texture.width() * (uv[0] + u * (uv[2] - uv[0]) + v * (uv[6] - uv[0])))), 0, texture.width() - 1);
               int ty = Math.clamp((long)((int)Math.floor(texture.height() * (uv[1] + u * (uv[3] - uv[1]) + v * (uv[7] - uv[1])))), 0, texture.height() - 1);
               int color = texture.argb()[ty * texture.width() + tx];
               int mask = AstaStrainSurface.ink(this.at(u, v, p), this.face, this.side, this.leg, skin);

               for (int level = 0; level <= 8; level++) {
                  int target = (this.y + j + level / 3 * height) * width * 3 + this.x + i + level % 3 * width;
                  atlas[target] = AstaStrainSurface.tint(color, mask, skin, level / 8.0);
               }
            }
         }
      }

      CloverGeoMesh.Cube surface(int width, int height, boolean skin) {
         int stride = this.cols + 1;
         int count = stride * (this.rows + 1);
         Vector3d[] rest = new Vector3d[count];
         Vector3d[] active = new Vector3d[count];
         Vector3d[] normals = new Vector3d[count];

         for (int j = 0; j <= this.rows; j++) {
            for (int i = 0; i <= this.cols; i++) {
               int k = j * stride + i;
               Vector3d p = rest[k] = this.at((double)i / this.cols, (double)j / this.rows, new Vector3d());
               AstaStrainSurface.Delta d = AstaStrainSurface.flex(p.x, p.y, p.z, this.side, this.leg, skin);
               active[k] = new Vector3d(p.x + d.x, p.y, p.z + d.z);
               normals[k] = new Vector3d();
            }
         }

         Vector3d ab = new Vector3d();
         Vector3d ac = new Vector3d();

         for (int j = 0; j < this.rows; j++) {
            for (int i = 0; i < this.cols; i++) {
               int a = j * stride + i;
               int b = a + 1;
               int c = b + stride;
               int d = a + stride;
               triangle(active, normals, a, b, c, ab, ac);
               triangle(active, normals, a, c, d, ab, ac);
            }
         }

         Vector3d outward = new Vector3d(-this.face.normal(0, 0), -this.face.normal(0, 1), this.face.normal(0, 2));

         for (Vector3d normal : normals) {
            if (normal.lengthSquared() < 1.0E-15) {
               normal.set(outward);
            } else {
               normal.normalize();
            }

            if (normal.dot(outward) < 0.0) {
               normal.negate();
            }
         }

         List<CloverGeoMesh.Quad> quads = new ArrayList<>(this.cols * this.rows);

         for (int j = 0; j < this.rows; j++) {
            for (int i = 0; i < this.cols; i++) {
               int k = j * stride + i;
               int[] corners = new int[]{k, k + 1, k + stride + 1, k + stride};
               double[] pos = new double[12];
               double[] uv = new double[8];
               double[] normal = new double[12];

               for (int n = 0; n < 4; n++) {
                  int q = corners[n];
                  Vector3d p = rest[q];
                  Vector3d norm = normals[q];
                  pos[n * 3] = -p.x;
                  pos[n * 3 + 1] = 24.0 - p.y;
                  pos[n * 3 + 2] = p.z;
                  normal[n * 3] = -norm.x;
                  normal[n * 3 + 1] = -norm.y;
                  normal[n * 3 + 2] = norm.z;
                  uv[n * 2] = (this.x + (double)(q % stride) * this.w / this.cols) / width;
                  uv[n * 2 + 1] = (this.y + (double)(q / stride) * this.h / this.rows) / height;
               }

               quads.add(new CloverGeoMesh.Quad(pos, uv, normal, this.face.face()));
            }
         }

         return new CloverGeoMesh.Cube(this.cube.bone(), this.cube.part(), quads);
      }

      private static void triangle(Vector3d[] p, Vector3d[] normals, int a, int b, int c, Vector3d ab, Vector3d ac) {
         p[b].sub(p[a], ab).cross(p[c].sub(p[a], ac));
         normals[a].add(ab);
         normals[b].add(ab);
         normals[c].add(ab);
      }
   }

   private static enum Tile {
      ARM(0, 0, 12, 128, 48),
      HAND(12288, -2, -2, 32, 32),
      LEG(14336, 0, 0, 128, 96);

      final int offset;
      final int x0;
      final int y0;
      final int width;
      final int height;

      private Tile(int offset, int x0, int y0, int width, int height) {
         this.offset = offset;
         this.x0 = x0;
         this.y0 = y0;
         this.width = width;
         this.height = height;
      }

      int index(double x, double y) {
         int col = (int)Math.floor((x - this.x0) * 8.0);
         int row = (int)Math.floor((y - this.y0) * 8.0);
         if (row >= 0 && row < this.height) {
            col = this == HAND ? Math.clamp((long)col, 0, this.width - 1) : Math.floorMod(col, this.width);
            return this.offset + 2 * (row * this.width + col);
         } else {
            return -1;
         }
      }
   }
}
