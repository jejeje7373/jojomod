package com.blockclover.magic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class UnlockMomentMotion {
   public static final String PATH = "/blockclover/unlock_moment.json";
   private static final double DEG = Math.PI / 180.0;
   private static UnlockMomentMotion.Data data;
   private static UnlockMomentMotion.Data newBook;

   private UnlockMomentMotion() {
   }

   public static synchronized UnlockMomentMotion.Data data() {
      if (data == null) {
         try (InputStreamReader in = new InputStreamReader(
               Objects.requireNonNull(UnlockMomentMotion.class.getResourceAsStream("/blockclover/unlock_moment.json"), "/blockclover/unlock_moment.json"),
               StandardCharsets.UTF_8
            )) {
            JsonObject json = JsonParser.parseReader(in).getAsJsonObject();
            data = UnlockMomentMotion.Data.of(json);
            newBook = UnlockMomentMotion.Data.of(json, "newBook");
         } catch (IOException var5) {
            throw new UncheckedIOException(var5);
         }
      }

      return data;
   }

   public static synchronized UnlockMomentMotion.Data data(boolean newGrimoire) {
      UnlockMomentMotion.Data earned = data();
      return newGrimoire ? newBook : earned;
   }

   private static double clamp(double k) {
      return k < 0.0 ? 0.0 : (k > 1.0 ? 1.0 : k);
   }

   private static double smooth(double k) {
      double u = clamp(k);
      return u * u * (3.0 - 2.0 * u);
   }

   private static double span(double t, double[] range) {
      return clamp((t - range[0]) / (range[1] - range[0]));
   }

   public static UnlockMomentMotion.Plan momentPlan(UnlockMomentMotion.Data D, int pages) {
      List<UnlockMomentMotion.Page> out = new ArrayList<>(pages);
      double at = D.firstTurn();

      for (int i = 0; i < pages; i++) {
         double landed = at + D.turn();
         double write = landed + D.settle();
         double written = write + D.write();
         double lit = written + D.light();
         double hold = lit + D.hold();
         out.add(new UnlockMomentMotion.Page(at, landed, write, written, lit, hold, hold + D.dim()));
         at = hold + D.dim();
      }

      UnlockMomentMotion.Closing closing = new UnlockMomentMotion.Closing(
         at, new double[]{at + D.close()[0], at + D.close()[1]}, new double[]{at + D.back()[0], at + D.back()[1]}, at + D.beatZoomOut()
      );
      return new UnlockMomentMotion.Plan(List.copyOf(out), closing, Math.max(closing.back()[1], closing.zoomOut() + D.zoomOut()) + D.tail());
   }

   public static double zoomAt(UnlockMomentMotion.Data D, UnlockMomentMotion.Plan plan, double t) {
      double z = t < plan.closing().zoomOut() ? (t - D.zoomDelay()) / D.zoomIn() : 1.0 - (t - plan.closing().zoomOut()) / D.zoomOut();
      return smooth(z);
   }

   public static double leafYaw(UnlockMomentMotion.Data D, UnlockMomentMotion.Plan plan, int k, double t) {
      UnlockMomentMotion.Page page = k >= 1 && k <= plan.pages().size() ? plan.pages().get(k - 1) : null;
      if (page != null && !(t <= page.turn())) {
         double land = D.readOpen() - D.landGap() - D.fan() * (k - 1);
         double u = clamp((t - page.turn()) / (page.landed() - page.turn()));
         double lift = D.lift();
         return u < lift ? 90.0 * Math.pow(u / lift, 2.0) : 90.0 + (land - 90.0) * (1.0 - Math.pow(1.0 - (u - lift) / (1.0 - lift), 2.0));
      } else {
         return 0.0;
      }
   }

   public static UnlockMomentMotion.Frame momentAt(UnlockMomentMotion.Data D, UnlockMomentMotion.Plan plan, double t) {
      UnlockMomentMotion.Closing C = plan.closing();
      double zoom = zoomAt(D, plan, t);
      double rise = t < C.at() ? 1.0 - Math.pow(1.0 - span(t, D.rise()), 3.0) : 1.0 - smooth(span(t, C.back()));
      double swing = Math.sin(Math.PI * (t < C.at() ? span(t, D.rise()) : span(t, C.back())));
      double open = t < C.at() ? span(t, D.open()) : 1.0 - span(t, C.close());
      int page = -1;

      for (int i = 0; i < plan.pages().size(); i++) {
         if (t >= plan.pages().get(i).turn()) {
            page = i;
         }
      }

      UnlockMomentMotion.Page p = page >= 0 ? plan.pages().get(page) : null;
      boolean up = p != null && leafYaw(D, plan, page + 1, t) > D.showGap();
      double written = up ? clamp((t - p.write()) / (p.written() - p.write())) : 1.0;
      double light = p != null ? Math.min(smooth((t - p.written()) / (p.lit() - p.written())), 1.0 - smooth((t - p.hold()) / (p.next() - p.hold()))) : 0.0;
      double aura = D.aura() * (t < C.at() ? smooth(span(t, D.open())) : 1.0 - smooth(span(t, C.close())));
      double glow = aura + (1.0 - aura) * light;
      double pen = up ? Math.min(clamp((t - p.write()) / D.ink().penFade()), 1.0 - clamp((t - p.written()) / D.ink().penFade())) : 0.0;
      double alpha = p != null ? Math.min(clamp((t - p.landed() - D.captionAfter()) / D.captionFade()), 1.0 - clamp((t - p.hold()) / D.captionFade())) : 0.0;
      boolean caption = alpha > 0.0;
      return new UnlockMomentMotion.Frame(
         zoom,
         zoom >= D.hideBody(),
         rise,
         swing,
         open,
         page,
         page + (p != null && !up ? 0 : 1),
         written,
         pen,
         light,
         aura,
         glow,
         caption ? page : -1,
         caption ? alpha : 0.0,
         caption && !Double.isNaN(continueAt(D, plan, t))
      );
   }

   public static double continueAt(UnlockMomentMotion.Data D, UnlockMomentMotion.Plan plan, double t) {
      if (D.skipAll()) {
         return t >= plan.pages().getFirst().turn() && t < plan.closing().at() ? plan.closing().at() : Double.NaN;
      } else {
         UnlockMomentMotion.Page p = null;

         for (UnlockMomentMotion.Page q : plan.pages()) {
            if (t >= q.turn()) {
               p = q;
            }
         }

         return p != null && canContinue(D, p, t) ? p.hold() : Double.NaN;
      }
   }

   public static boolean canContinue(UnlockMomentMotion.Data data, UnlockMomentMotion.Page page, double seconds) {
      return seconds >= page.lit() + data.minRead() && seconds < page.hold() + 1.0E-9;
   }

   private static double[] dirOf(double yaw, double pitch) {
      return new double[]{-Math.sin(yaw) * Math.cos(pitch), Math.sin(pitch), -Math.cos(yaw) * Math.cos(pitch)};
   }

   public static UnlockMomentMotion.Lens cameraAt(UnlockMomentMotion.Data D, double[] eye, double yaw, double pitch, double e) {
      double k = 1.0 - e;
      double[] forward = dirOf(yaw, pitch - D.tilt() * (Math.PI / 180.0) * Math.cos(pitch) * k);
      double[] right = new double[]{Math.cos(yaw), 0.0, -Math.sin(yaw)};
      double[] position = new double[3];

      for (int i = 0; i < 3; i++) {
         position[i] = eye[i] - forward[i] * D.distance() * k + right[i] * D.shift() * k;
      }

      return new UnlockMomentMotion.Lens(position, forward, D.fov());
   }

   static double[] mul(double[] a, double[] b) {
      double[] o = new double[16];

      for (int c = 0; c < 4; c++) {
         for (int r = 0; r < 4; r++) {
            o[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3];
         }
      }

      return o;
   }

   static double[] trs(double[] t, double[] euler, double s) {
      double cx = Math.cos(euler[0]);
      double sx = Math.sin(euler[0]);
      double cy = Math.cos(euler[1]);
      double sy = Math.sin(euler[1]);
      double cz = Math.cos(euler[2]);
      double sz = Math.sin(euler[2]);
      return new double[]{
         cz * cy * s,
         sz * cy * s,
         -sy * s,
         0.0,
         (cz * sy * sx - sz * cx) * s,
         (sz * sy * sx + cz * cx) * s,
         cy * sx * s,
         0.0,
         (cz * sy * cx + sz * sx) * s,
         (sz * sy * cx - cz * sx) * s,
         cy * cx * s,
         0.0,
         t[0],
         t[1],
         t[2],
         1.0
      };
   }

   public static double[] readMatrix(UnlockMomentMotion.Data D, double[] eye, double yaw, double pitch, double bob) {
      double[] at = D.readAt();
      double[] rot = D.readRot();
      return mul(
         mul(trs(eye, new double[]{0.0, yaw, 0.0}, 1.0), trs(new double[3], new double[]{pitch, 0.0, 0.0}, 1.0)),
         trs(
            new double[]{at[0], at[1] + bob, at[2]},
            new double[]{rot[0] * (Math.PI / 180.0), rot[1] * (Math.PI / 180.0), rot[2] * (Math.PI / 180.0)},
            D.readScale()
         )
      );
   }

   public static double bobAt(UnlockMomentMotion.Data D, double t) {
      return D.bobPeriodTicks() > 0.0 ? D.bobAmp() * Math.sin((Math.PI * 2) * t * 20.0 / D.bobPeriodTicks()) : 0.0;
   }

   private static int[] liftPaper(byte[] rgba, int width, int x0, int y0, int w, int h, int R) {
      int n = w * h;
      int[] rowMax = new int[n * 3];
      int[] paper = new int[n * 3];

      for (int j = 0; j < h; j++) {
         for (int i = 0; i < w; i++) {
            for (int c = 0; c < 3; c++) {
               int m = 0;

               for (int k = Math.max(0, i - R); k <= Math.min(w - 1, i + R); k++) {
                  m = Math.max(m, rgba[((y0 + j) * width + x0 + k) * 4 + c] & 255);
               }

               rowMax[(j * w + i) * 3 + c] = m;
            }
         }
      }

      for (int j = 0; j < h; j++) {
         for (int i = 0; i < w; i++) {
            for (int c = 0; c < 3; c++) {
               int m = 0;

               for (int k = Math.max(0, j - R); k <= Math.min(h - 1, j + R); k++) {
                  m = Math.max(m, rowMax[(k * w + i) * 3 + c]);
               }

               paper[(j * w + i) * 3 + c] = m;
            }
         }
      }

      return paper;
   }

   public static byte[] litPaper(byte[] foil, int width, int x0, int y0, int w, int h, UnlockMomentMotion.WriteMap map, UnlockMomentMotion.Ink ink) {
      int[] paper = liftPaper(foil, width, x0, y0, w, h, ink.liftRadius());
      byte[] out = new byte[w * h * 4];

      for (int q = 0; q < w * h; q++) {
         int a = ((y0 + q / w) * width + x0 + q % w) * 4;
         boolean inked = map.rgba()[q * 4 + 3] != 0;

         for (int c = 0; c < 3; c++) {
            out[q * 4 + c] = inked ? (byte)paper[q * 3 + c] : foil[a + c];
         }

         out[q * 4 + 3] = foil[a + 3];
      }

      return out;
   }

   public static UnlockMomentMotion.WriteMap writeMap(byte[] rgba, int width, int x0, int y0, int w, int h, UnlockMomentMotion.Ink ink) {
      int n = w * h;
      int[] paper = liftPaper(rgba, width, x0, y0, w, h, ink.liftRadius());
      int[] inked = new int[n];
      int[] rows = new int[h];
      int[] line = new int[h];
      int count = 0;

      for (int j = 0; j < h; j++) {
         for (int i = 0; i < w; i++) {
            int p = (j * w + i) * 3;
            int a = ((y0 + j) * width + x0 + i) * 4;
            if (luma(paper[p], paper[p + 1], paper[p + 2]) - luma(rgba[a] & 255, rgba[a + 1] & 255, rgba[a + 2] & 255) > ink.threshold()) {
               inked[count++] = j * w + i;
               rows[j]++;
            }
         }
      }

      long sum = 0L;
      int used = 0;

      for (int v : rows) {
         if (v > 0) {
            sum += v;
            used++;
         }
      }

      double gap = Math.max(1.0, ink.lineShare() * sum / Math.max(1, used));
      int j = 1;

      for (int k = 0; j < h; j++) {
         if (rows[j] > gap && rows[j - 1] <= gap) {
            k++;
         }

         line[j] = k;
      }

      long[] order = new long[count];

      for (int ix = 0; ix < count; ix++) {
         int q = inked[ix];
         int row = q / w;
         order[ix] = line[row] * 65536L + q % w * 64L + (row & 63) << 32 | q;
      }

      Arrays.sort(order);
      byte[] out = new byte[n * 4];
      float[] pen = new float[512];
      int[] counts = new int[256];

      for (int q = 0; q < n; q++) {
         int a = ((y0 + q / w) * width + x0 + q % w) * 4;
         out[q * 4] = rgba[a];
         out[q * 4 + 1] = rgba[a + 1];
         out[q * 4 + 2] = rgba[a + 2];
      }

      for (int ix = 0; ix < count; ix++) {
         int q = (int)order[ix];
         int turn = 1 + (int)Math.floor((double)ix / count * 255.0);
         int qi = q % w;
         int qj = q / w;
         pen[turn * 2] = pen[turn * 2] + qi;
         pen[turn * 2 + 1] = pen[turn * 2 + 1] + qj;
         counts[turn]++;

         for (int jx = Math.max(0, qj - ink.spread()); jx <= Math.min(h - 1, qj + ink.spread()); jx++) {
            for (int k = Math.max(0, qi - ink.spread()); k <= Math.min(w - 1, qi + ink.spread()); k++) {
               int e = jx * w + k;
               if (out[e * 4 + 3] == 0) {
                  out[e * 4] = (byte)paper[e * 3];
                  out[e * 4 + 1] = (byte)paper[e * 3 + 1];
                  out[e * 4 + 2] = (byte)paper[e * 3 + 2];
                  out[e * 4 + 3] = (byte)turn;
               }
            }
         }
      }

      for (int kx = 1; kx < 256; kx++) {
         if (counts[kx] > 0) {
            pen[kx * 2] = (float)((double)pen[kx * 2] / counts[kx]);
            pen[kx * 2 + 1] = (float)((double)pen[kx * 2 + 1] / counts[kx]);
         } else {
            pen[kx * 2] = pen[kx * 2 - 2];
            pen[kx * 2 + 1] = pen[kx * 2 - 1];
         }
      }

      pen[0] = pen[2];
      pen[1] = pen[3];
      return new UnlockMomentMotion.WriteMap(w, h, out, pen, count);
   }

   private static double luma(int r, int g, int b) {
      return (r * 299 + g * 587 + b * 114) / 1000.0;
   }

   public record Closing(double at, double[] close, double[] back, double zoomOut) {
   }

   public record Data(
      double zoomDelay,
      double zoomIn,
      double zoomOut,
      double hideBody,
      double fov,
      double distance,
      double shift,
      double tilt,
      double[] readAt,
      double[] readRot,
      double readScale,
      double readOpen,
      double[] arc,
      double bobAmp,
      double bobPeriodTicks,
      double lookOmega,
      double[] rise,
      double[] open,
      double firstTurn,
      double turn,
      double settle,
      double write,
      double light,
      double hold,
      double minRead,
      double dim,
      double[] close,
      double[] back,
      double beatZoomOut,
      double tail,
      double landGap,
      double fan,
      double lift,
      double showGap,
      UnlockMomentMotion.Ink ink,
      double aura,
      double layer,
      double halo,
      double inkLight,
      Map<String, String> elements,
      double captionAfter,
      double captionFade,
      boolean skipAll
   ) {
      public static UnlockMomentMotion.Data of(JsonObject j) {
         return of(j, null);
      }

      public static UnlockMomentMotion.Data of(JsonObject j, String style) {
         JsonObject c = j.getAsJsonObject("camera");
         JsonObject s = c.getAsJsonObject("shoulder");
         JsonObject b = j.getAsJsonObject("book");
         JsonObject r = b.getAsJsonObject("read");
         JsonObject t = j.getAsJsonObject("beats").deepCopy();
         JsonObject l = j.getAsJsonObject("leaf");
         JsonObject i = j.getAsJsonObject("ink");
         JsonObject g = j.getAsJsonObject("light");
         JsonObject own = style == null ? null : j.getAsJsonObject(style);
         if (own != null) {
            own.getAsJsonObject("beats").entrySet().forEach(e -> t.add((String)e.getKey(), (JsonElement)e.getValue()));
         }

         Map<String, String> elements = new HashMap<>();
         g.getAsJsonObject("elements").entrySet().forEach(e -> elements.put((String)e.getKey(), ((JsonElement)e.getValue()).getAsString()));
         return new UnlockMomentMotion.Data(
            n(c, "zoomDelay"),
            n(c, "zoomIn"),
            n(c, "zoomOut"),
            n(c, "hideBody"),
            n(c, "fov"),
            n(s, "distance"),
            n(s, "shift"),
            n(s, "tilt"),
            a(r, "at"),
            a(r, "rot"),
            n(r, "scale"),
            n(r, "open"),
            a(b, "arc"),
            n(b.getAsJsonObject("bob"), "amp"),
            n(b.getAsJsonObject("bob"), "periodTicks"),
            n(b, "lookOmega"),
            a(t, "rise"),
            a(t, "open"),
            n(t, "firstTurn"),
            n(t, "turn"),
            n(t, "settle"),
            n(t, "write"),
            n(t, "light"),
            n(t, "hold"),
            n(t, "minRead"),
            n(t, "dim"),
            a(t, "close"),
            a(t, "back"),
            n(t, "zoomOut"),
            n(t, "tail"),
            n(l, "landGap"),
            n(l, "fan"),
            n(l, "lift"),
            n(l, "showGap"),
            new UnlockMomentMotion.Ink(
               (int)n(i, "threshold"), (int)n(i, "liftRadius"), (int)n(i, "spread"), n(i, "lineShare"), n(i, "trail"), n(i, "pool"), n(i, "penFade")
            ),
            n(g, "aura"),
            n(g, "layer"),
            n(g, "halo"),
            n(g, "ink"),
            Map.copyOf(elements),
            n(j.getAsJsonObject("caption"), "after"),
            n(j.getAsJsonObject("caption"), "fade"),
            own != null && own.has("skipAll") && own.get("skipAll").getAsBoolean()
         );
      }

      private static double n(JsonObject o, String key) {
         return o.get(key).getAsDouble();
      }

      private static double[] a(JsonObject o, String key) {
         JsonArray array = o.getAsJsonArray(key);
         double[] out = new double[array.size()];

         for (int k = 0; k < out.length; k++) {
            out[k] = array.get(k).getAsDouble();
         }

         return out;
      }
   }

   public record Frame(
      double zoom,
      boolean bodyHidden,
      double rise,
      double swing,
      double open,
      int page,
      int turned,
      double written,
      double pen,
      double light,
      double aura,
      double glow,
      int captionPage,
      double captionAlpha,
      boolean captionReady
   ) {
   }

   public record Ink(int threshold, int liftRadius, int spread, double lineShare, double trail, double pool, double penFade) {
   }

   public record Lens(double[] position, double[] forward, double fov) {
   }

   public record Page(double turn, double landed, double write, double written, double lit, double hold, double next) {
   }

   public record Plan(List<UnlockMomentMotion.Page> pages, UnlockMomentMotion.Closing closing, double end) {
   }

   public record WriteMap(int w, int h, byte[] rgba, float[] pen, int inked) {
   }
}
