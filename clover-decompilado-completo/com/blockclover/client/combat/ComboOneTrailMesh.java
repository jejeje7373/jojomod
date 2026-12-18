package com.blockclover.client.combat;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.Reader;
import java.util.Arrays;
import java.util.Map;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class ComboOneTrailMesh {
   private final ComboOneTrailMesh.Bake data;
   private final double[] ends;
   private final float[] sectionBuffer;
   private final Vector3f point = new Vector3f();
   private final Vector3f blade = new Vector3f();
   private final Vector3f normal = new Vector3f();
   private final Vector3f travel = new Vector3f();
   private final Vector3f previousNormal = new Vector3f();
   private final Vector3f along = new Vector3f();
   private final Vector3f across = new Vector3f();
   private final Vector3f face = new Vector3f();
   private final Vector3f center = new Vector3f();
   private final Vector3f velocity = new Vector3f();
   private final Vector3f offset = new Vector3f();
   private final Quaternionf heading = new Quaternionf();
   private final Vector3f[] bases;
   private final Vector3f[] tips;
   private final float[] ages;
   private final float[] drives;
   private static final int[] FRINGE = new int[]{0, 1, 3, 0, 3, 2};

   private ComboOneTrailMesh(ComboOneTrailMesh.Bake bake, int cuts) {
      this.data = bake;
      if (bake.version == 1
         && bake.hz == 720
         && bake.fps == 60
         && bake.cuts.length >= 1
         && (cuts <= 0 || bake.cuts.length == cuts)
         && bake.bladeZ != null
         && bake.bladeZ.length == 2
         && bake.path.length >= 2
         && bake.templates != null) {
         this.ends = new double[bake.cuts.length];

         for (int i = 0; i < this.ends.length; i++) {
            this.ends[i] = bake.cuts[i].end / bake.fps;
         }

         for (ComboOneTrailMesh.Birth birth : bake.births) {
            this.ends[birth.strike - 1] = Math.max(this.ends[birth.strike - 1], birth.born + birth.life);
         }

         double maxFrames = Arrays.stream(bake.cuts).mapToDouble(ComboOneTrailMesh.Cut::maxFrames).max().orElseThrow();
         int capacity = (int)Math.ceil(maxFrames * bake.hz / bake.fps) + 4;
         this.bases = vectors(capacity);
         this.tips = vectors(capacity);
         this.ages = new float[capacity];
         this.drives = new float[capacity];
         this.sectionBuffer = new float[2 * bake.strokes.length * bake.section.length * 7];
      } else {
         throw new IllegalArgumentException("Unsupported blade trail bake");
      }
   }

   public static ComboOneTrailMesh read(Reader source) {
      return new ComboOneTrailMesh((ComboOneTrailMesh.Bake)new Gson().fromJson(source, ComboOneTrailMesh.Bake.class), 5);
   }

   public static ComboOneTrailMesh move(JsonObject json, ComboOneTrailMesh shapes) {
      ComboOneTrailMesh.Bake bake = (ComboOneTrailMesh.Bake)new Gson().fromJson(json, ComboOneTrailMesh.Bake.class);
      return new ComboOneTrailMesh(
         new ComboOneTrailMesh.Bake(
            bake.version,
            bake.hz,
            bake.fps,
            bake.from,
            bake.path,
            bake.cuts,
            bake.strokes,
            bake.section,
            bake.births == null ? new ComboOneTrailMesh.Birth[0] : bake.births,
            shapes.data.templates,
            bake.bladeZ
         ),
         0
      );
   }

   public double end(int strike) {
      return this.ends[strike - 1];
   }

   public double end() {
      return Arrays.stream(this.ends).max().orElseThrow();
   }

   public int cuts() {
      return this.ends.length;
   }

   public float bladeZ(int endpoint) {
      return this.data.bladeZ[endpoint];
   }

   private static Vector3f[] vectors(int count) {
      Vector3f[] result = new Vector3f[count];
      Arrays.setAll(result, i -> new Vector3f());
      return result;
   }

   public ComboOneTrailMesh.Counts sample(int strike, double time, ComboOneTrailMesh.Space space, ComboOneTrailMesh.Vertices vertices) {
      return this.sample(strike, time, space, vertices, Double.POSITIVE_INFINITY, ComboOneTrailMesh.Pass.ALL);
   }

   ComboOneTrailMesh.Counts sample(
      int strike, double time, ComboOneTrailMesh.Space space, ComboOneTrailMesh.Vertices vertices, double releasedThrough, ComboOneTrailMesh.Pass pass
   ) {
      int from = vertices.count();
      if (pass != ComboOneTrailMesh.Pass.LANDING && time <= releasedThrough) {
         this.ribbon(strike, time, space, vertices);
      }

      int ribbon = vertices.count() - from;
      int flecks = 0;
      int globs = 0;
      int solid = ribbon;
      float detached = 0.0F;

      for (ComboOneTrailMesh.Birth birth : this.data.births) {
         if ((pass == ComboOneTrailMesh.Pass.ALL || birth.landing == (pass == ComboOneTrailMesh.Pass.LANDING))
            && birth.strike == strike
            && !(birth.born > releasedThrough)
            && !(time < birth.born)
            && !(time >= birth.born + birth.life)) {
            int before = vertices.count();
            int fringe = this.particle(birth, time - birth.born, space, vertices);
            if (vertices.count() != before) {
               flecks++;
               if (birth.kind.equals("glob")) {
                  globs++;
               }

               solid += vertices.count() - before - fringe;
               detached = Math.max(detached, this.offset.length());
            }
         }
      }

      return new ComboOneTrailMesh.Counts(ribbon, flecks, globs, solid, detached);
   }

   private static float smooth(double a, double b, double x) {
      float t = (float)Math.clamp((x - a) / (b - a), 0.0, 1.0);
      return t * t * (3.0F - 2.0F * t);
   }

   private void row(double[] a, double[] b, double u, int to, float age, float rate, ComboOneTrailMesh.Space space, boolean head) {
      double t = a[0] + (b[0] - a[0]) * u;
      vector(a, b, u, 1, this.bases[to]);
      vector(a, b, u, 4, this.tips[to]);
      if (head) {
         space.head(t, this.bases[to], this.tips[to]);
      } else {
         space.at(t, this.bases[to]);
         space.at(t, this.tips[to]);
      }

      this.ages[to] = age;
      this.drives[to] = rate;
   }

   private static void vector(double[] a, double[] b, double u, int j, Vector3f out) {
      out.set(a[j] + (b[j] - a[j]) * u, a[j + 1] + (b[j + 1] - a[j + 1]) * u, a[j + 2] + (b[j + 2] - a[j + 2]) * u);
   }

   private void ribbon(int strike, double time, ComboOneTrailMesh.Space space, ComboOneTrailMesh.Vertices out) {
      ComboOneTrailMesh.Cut cut = this.data.cuts[strike - 1];
      double frame = time * this.data.fps;
      if (!(frame <= cut.start) && !(frame >= cut.end)) {
         int i = Math.clamp((long)((int)Math.floor((time - this.data.from) * this.data.hz)), 0, this.data.path.length - 2);
         double[] a = this.data.path[i];
         double[] b = this.data.path[i + 1];
         double u = Math.clamp((time - a[0]) / (b[0] - a[0]), 0.0, 1.0);
         double inkTime = a[8] + (b[8] - a[8]) * u;
         float drive = (float)(a[7] + (b[7] - a[7]) * u);
         float gain = (0.18F + 0.82F * drive) * smooth(cut.start, cut.start + 3.0, frame) * (1.0F - smooth(cut.release, cut.end, frame));
         if (!(gain <= 0.001F)) {
            this.row(a, b, u, 0, 0.0F, drive, space, true);
            int n = 1;

            for (int j = i; j >= 0 && this.data.path[j][0] * this.data.fps >= cut.start; j--) {
               double[] s = this.data.path[j];
               double age = inkTime - s[8];
               if (!(age < 1.0E-6)) {
                  if (age >= 1.0) {
                     double[] next = this.data.path[j + 1];
                     this.row(s, next, (age - 1.0) / (next[8] - s[8]), n++, 1.0F, (float)s[7], space, false);
                     break;
                  }

                  this.row(s, s, 0.0, n++, (float)age, (float)s[7], space, false);
               }
            }

            int ring = this.data.section.length;
            int width = this.data.strokes.length * ring;
            out.reserve((n - 1) * width * 6);
            float brushWidth = 0.27F + 0.73F * smooth(0.0, 0.85, gain);
            this.previousNormal.set(0.0F, 1.0F, 0.0F);

            for (int jx = n - 1; jx >= 0; jx--) {
               this.travel.set(this.tips[Math.max(0, jx - 1)]).sub(this.tips[Math.min(n - 1, jx + 1)]);
               this.blade.set(this.tips[jx]).sub(this.bases[jx]);
               this.normal.set(this.travel).cross(this.blade);
               if (this.normal.lengthSquared() < 1.0E-14F) {
                  this.normal.set(this.previousNormal);
               } else {
                  this.normal.normalize();
               }

               this.previousNormal.set(this.normal);
               float age = this.ages[jx];
               int slot = (n - 1 - jx & 1) * width;
               int index = slot * 7;

               for (float[][] stroke : this.data.strokes) {
                  int next = 1;

                  while (next < stroke.length - 1 && stroke[next][0] < age) {
                     next++;
                  }

                  float[] low = stroke[next - 1];
                  float[] high = stroke[next];
                  float t = Math.clamp((age - low[0]) / (high[0] - low[0]), 0.0F, 1.0F);
                  float inner = low[1] + (high[1] - low[1]) * t;
                  float span = low[2] + (high[2] - low[2]) * t - inner;
                  float thickness = this.blade.length() * span * brushWidth * 0.103F;

                  for (float[] pair : this.data.section) {
                     float radius = inner + span * pair[0];
                     this.point.set(this.bases[jx]).fma(1.0F - (1.0F - radius) * brushWidth, this.blade).fma(thickness * pair[1], this.normal);
                     this.sectionBuffer[index++] = this.point.x;
                     this.sectionBuffer[index++] = this.point.y;
                     this.sectionBuffer[index++] = this.point.z;
                     this.sectionBuffer[index++] = age;
                     this.sectionBuffer[index++] = radius;
                     this.sectionBuffer[index++] = 0.86F + 0.14F * Math.abs(pair[1]);
                     this.sectionBuffer[index++] = this.drives[jx];
                  }
               }

               if (jx != n - 1) {
                  int older = width - slot;

                  for (int k = 0; k < width; k++) {
                     int edge = k % ring == ring - 1 ? k - ring + 1 : k + 1;
                     this.emit(older + k, gain, out);
                     this.emit(slot + k, gain, out);
                     this.emit(slot + edge, gain, out);
                     this.emit(older + k, gain, out);
                     this.emit(slot + edge, gain, out);
                     this.emit(older + edge, gain, out);
                  }
               }
            }
         }
      }
   }

   private void emit(int i, float gain, ComboOneTrailMesh.Vertices out) {
      int k = i * 7;
      this.point.set(this.sectionBuffer[k], this.sectionBuffer[k + 1], this.sectionBuffer[k + 2]);
      out.put(
         this.point,
         1.0F,
         1.0F,
         1.0F,
         1.0F,
         this.sectionBuffer[k + 3],
         this.sectionBuffer[k + 4],
         this.sectionBuffer[k + 5],
         this.sectionBuffer[k + 6],
         gain,
         0,
         0.0F,
         0.0F
      );
   }

   private int particle(ComboOneTrailMesh.Birth birth, double dt, ComboOneTrailMesh.Space space, ComboOneTrailMesh.Vertices out) {
      float age = (float)(dt / birth.life);
      float drag = (float)(1.0 + birth.drag * dt);
      int alpha = Math.round(255.0F * smooth(0.0, 0.06, age) * (1.0F - smooth(0.54, 1.0, age)));
      if (alpha != 0 && !(birth.size <= 0.0F)) {
         float angle = (float)(birth.roll + birth.tumble * dt + birth.id % 37 * 0.79);
         this.offset.set(birth.launch).mul((float)dt / drag).fma((float)(0.5 * dt * dt), this.point.set(birth.drift));
         this.center.set(birth.origin).add(this.offset);
         this.velocity.set(birth.launch).mul(1.0F / (drag * drag)).fma((float)dt, this.point);
         this.along.set(this.velocity);
         if (this.along.lengthSquared() < 1.0E-10F) {
            this.along.set(0.0F, 1.0F, 0.0F);
         } else {
            this.along.normalize();
         }

         if (this.along.x < -0.9999999F) {
            this.heading.set(0.0F, 1.0F, 0.0F, 0.0F);
         } else {
            this.heading.set(0.0F, -this.along.z, this.along.y, 1.0F + this.along.x).normalize();
         }

         this.across.set(0.0F, 1.0F, 0.0F).rotate(this.heading).rotateAxis(angle, this.along.x, this.along.y, this.along.z);
         boolean glob = birth.kind.equals("glob");
         boolean ember = birth.kind.equals("ember");
         if (glob || !birth.kind.equals("sliver")) {
            float bend = glob ? 0.22F * (float)Math.sin(angle) : 0.55F * (float)Math.sin(angle) + 0.22F;
            this.along.rotateAxis(bend, this.across.x, this.across.y, this.across.z);
         }

         this.face.set(this.along).cross(this.across);
         float scale = birth.size * (1.0F - 0.19F * smooth(0.55, 1.0, age));
         float stretch = glob ? (float)(1.0 + 0.37 * (1.0F - smooth(0.0, 0.37, age)) - 0.1 * Math.exp(-Math.pow(age - 0.47, 2.0) / 0.014)) : 1.0F;
         float lateral = (float)(scale / Math.sqrt(stretch));
         float shade = 1.0F - 0.22F * smooth(0.42, 0.95, age);
         space.at(birth.sweptAt, this.center);
         space.direction(birth.sweptAt, this.along);
         space.direction(birth.sweptAt, this.across);
         space.direction(birth.sweptAt, this.face);
         space.direction(birth.sweptAt, this.offset);
         ComboOneTrailMesh.Template[] variants = this.data.templates.get(birth.kind);
         ComboOneTrailMesh.Template template = variants[birth.id % variants.length];
         int[] color = glob && "charcoal".equals(birth.palette) ? template.charcoal : template.colors;
         out.reserve(template.shape.length / 3 + 6);
         int fringe = 0;
         if (ember && age < 0.74F) {
            float radius = scale * 0.73F * this.along.length();
            float light = Math.round(alpha * 0.74F * (1.0F - smooth(0.25, 0.74, age))) / 255.0F;
            this.point.set(this.center).fma(scale * 0.07F, this.along);

            for (int corner : FRINGE) {
               float x = (corner & 1) == 0 ? -radius : radius;
               float y = corner < 2 ? -radius * 0.94F : radius * 0.94F;
               out.put(this.point, 0.88235295F, 0.12156863F, 0.21176471F, light, 0.0F, 0.0F, 1.0F, 0.0F, 1.0F, 2, x, y);
            }

            fringe = 6;
         }

         for (int k = 0; k < template.shape.length; k += 3) {
            this.point
               .set(this.center)
               .fma(template.shape[k] * scale * stretch, this.along)
               .fma(template.shape[k + 1] * lateral, this.across)
               .fma(template.shape[k + 2] * lateral, this.face);
            out.put(
               this.point,
               (int)(color[k] * shade) / 255.0F,
               (int)(color[k + 1] * shade) / 255.0F,
               (int)(color[k + 2] * shade) / 255.0F,
               alpha / 255.0F,
               0.0F,
               0.0F,
               1.0F,
               0.0F,
               1.0F,
               1,
               0.0F,
               0.0F
            );
         }

         return fringe;
      } else {
         return 0;
      }
   }

   private record Bake(
      int version,
      int hz,
      int fps,
      double from,
      double[][] path,
      ComboOneTrailMesh.Cut[] cuts,
      float[][][] strokes,
      float[][] section,
      ComboOneTrailMesh.Birth[] births,
      Map<String, ComboOneTrailMesh.Template[]> templates,
      float[] bladeZ
   ) {
   }

   private record Birth(
      int id,
      String kind,
      String palette,
      int strike,
      double born,
      double sweptAt,
      boolean landing,
      float[] origin,
      float[] launch,
      float[] drift,
      float drag,
      double life,
      float size,
      float roll,
      float tumble
   ) {
   }

   public record Counts(int ribbonVertices, int flecks, int globs, int emissiveVertices, float detachedDistance) {
   }

   private record Cut(double start, double contact, double release, double end, double maxFrames) {
   }

   static enum Pass {
      ALL,
      SWING,
      LANDING;
   }

   public interface Space {
      void at(double var1, Vector3f var3);

      void direction(double var1, Vector3f var3);

      default void head(double sourceSeconds, Vector3f base, Vector3f tip) {
         this.at(sourceSeconds, base);
         this.at(sourceSeconds, tip);
      }
   }

   private record Template(float[] shape, int[] colors, int[] charcoal) {
   }

   public static final class Vertices {
      public static final int STRIDE = 15;
      private float[] values = new float[0];
      private int used;

      public float[] data() {
         return this.values;
      }

      public int count() {
         return this.used / 15;
      }

      public void clear() {
         this.used = 0;
      }

      public void release() {
         this.used = 0;
         this.values = new float[0];
      }

      private void reserve(int vertices) {
         int end = this.used + 15 * vertices;
         if (end > this.values.length) {
            this.values = Arrays.copyOf(this.values, Math.max(end, Math.max(61440, this.values.length * 2)));
         }
      }

      private void put(
         Vector3f p, float r, float g, float b, float a, float u, float v, float ridge, float heat, float gain, int mode, float glowX, float glowY
      ) {
         this.values[this.used++] = p.x;
         this.values[this.used++] = p.y;
         this.values[this.used++] = p.z;
         this.values[this.used++] = r;
         this.values[this.used++] = g;
         this.values[this.used++] = b;
         this.values[this.used++] = a;
         this.values[this.used++] = u;
         this.values[this.used++] = v;
         this.values[this.used++] = ridge;
         this.values[this.used++] = heat;
         this.values[this.used++] = gain;
         this.values[this.used++] = mode;
         this.values[this.used++] = glowX;
         this.values[this.used++] = glowY;
      }
   }
}
