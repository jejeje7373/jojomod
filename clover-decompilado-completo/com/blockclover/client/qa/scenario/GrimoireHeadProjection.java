package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.book.CloverBookInk;
import java.awt.geom.Area;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix4f;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

final class GrimoireHeadProjection {
   private static final int[][] HEAD_FACES = new int[][]{{0, 4, 6, 2}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1}, {4, 5, 7, 6}};

   private GrimoireHeadProjection() {
   }

   static GrimoireHeadProjection.Sample sample(Matrix4f head, CloverBookInk.Mesh mesh, Quaternionfc camera) {
      Vector3f[] corners = new Vector3f[8];
      Vector3f center = new Vector3f();

      for (int i = 0; i < corners.length; i++) {
         Vector3f p = new Vector3f((i & 1) == 0 ? -4.0F : 4.0F, (i & 2) == 0 ? 24.0F : 32.0F, (i & 4) == 0 ? -4.0F : 4.0F);
         corners[i] = camera.transformInverse(head.transformPosition(p));
         if (corners[i].z >= -0.01F) {
            return new GrimoireHeadProjection.Sample(Double.NaN, Double.NaN);
         }

         center.add(corners[i]);
      }

      center.mul(0.125F);
      List<GrimoireHeadProjection.Face> visible = new ArrayList<>(3);
      double headArea = 0.0;

      for (int[] indices : HEAD_FACES) {
         Vector3f[] points = new Vector3f[]{corners[indices[0]], corners[indices[1]], corners[indices[2]], corners[indices[3]]};
         Vector3f n = normal(points);
         double d = n.dot(points[0]);
         if (!(-d * (n.dot(center) - d) >= 0.0) && !(Math.abs(d) < 1.0E-9)) {
            GrimoireHeadProjection.Face face = project(points, n, d);
            visible.add(face);
            headArea += area(face.outline);
         }
      }

      if (!(headArea <= 0.0) && mesh.vertices() != 0) {
         Area overlap = new Area();
         Area obscured = new Area();
         float[] vertices = mesh.data();

         for (int first = 0; first + 3 < mesh.vertices(); first += 4) {
            Vector3f[] quad = new Vector3f[4];

            for (int k = 0; k < 4; k++) {
               int j = (first + k) * 6;
               quad[k] = camera.transformInverse(new Vector3f(vertices[j], vertices[j + 1], vertices[j + 2]));
               if (quad[k].z >= -0.01F) {
                  return new GrimoireHeadProjection.Sample(Double.NaN, Double.NaN);
               }
            }

            Vector3f n = normal(quad);
            double d = n.dot(quad[0]);
            if (!(Math.abs(d) < 1.0E-9)) {
               GrimoireHeadProjection.Face book = project(quad, n, d);

               for (GrimoireHeadProjection.Face face : visible) {
                  if (face.outline.getBounds2D().intersects(book.outline.getBounds2D())) {
                     Area shared = new Area(book.outline);
                     shared.intersect(face.outline);
                     if (!shared.isEmpty()) {
                        overlap.add(shared);
                        java.awt.geom.Path2D.Double front = new java.awt.geom.Path2D.Double();
                        boolean begun = false;
                        GrimoireHeadProjection.Point last = point(quad[3]);
                        double dl = book.inverseDepth(last) - face.inverseDepth(last);

                        for (Vector3f vertex : quad) {
                           GrimoireHeadProjection.Point next = point(vertex);
                           double dn = book.inverseDepth(next) - face.inverseDepth(next);
                           if (dl > 0.0 != dn > 0.0) {
                              double u = dl / (dl - dn);
                              begun = append(front, begun, last.x + u * (next.x - last.x), last.y + u * (next.y - last.y));
                           }

                           if (dn > 0.0) {
                              begun = append(front, begun, next.x, next.y);
                           }

                           last = next;
                           dl = dn;
                        }

                        if (begun) {
                           front.closePath();
                           shared.intersect(new Area(front));
                           obscured.add(shared);
                        }
                     }
                  }
               }
            }
         }

         return new GrimoireHeadProjection.Sample(area(overlap) / headArea, area(obscured) / headArea);
      } else {
         return new GrimoireHeadProjection.Sample(Double.NaN, Double.NaN);
      }
   }

   private static Vector3f normal(Vector3f[] q) {
      return q[1].sub(q[0], new Vector3f()).cross(q[2].sub(q[0], new Vector3f()));
   }

   private static GrimoireHeadProjection.Point point(Vector3f v) {
      return new GrimoireHeadProjection.Point((double)(-v.x / v.z), (double)(-v.y / v.z));
   }

   private static GrimoireHeadProjection.Face project(Vector3f[] quad, Vector3f n, double d) {
      java.awt.geom.Path2D.Double path = new java.awt.geom.Path2D.Double();

      for (int i = 0; i < quad.length; i++) {
         GrimoireHeadProjection.Point p = point(quad[i]);
         append(path, i != 0, p.x, p.y);
      }

      path.closePath();
      return new GrimoireHeadProjection.Face(new Area(path), n.x / d, n.y / d, -n.z / d);
   }

   private static boolean append(java.awt.geom.Path2D.Double path, boolean begun, double x, double y) {
      if (begun) {
         path.lineTo(x, y);
      } else {
         path.moveTo(x, y);
      }

      return true;
   }

   private static double area(Area shape) {
      double sum = 0.0;
      double startX = 0.0;
      double startY = 0.0;
      double x = 0.0;
      double y = 0.0;
      double[] xy = new double[6];

      for (PathIterator it = shape.getPathIterator(null); !it.isDone(); it.next()) {
         int kind = it.currentSegment(xy);
         if (kind == 0) {
            startX = x = xy[0];
            startY = y = xy[1];
         } else if (kind == 1) {
            sum += x * xy[1] - xy[0] * y;
            x = xy[0];
            y = xy[1];
         } else if (kind == 4) {
            sum += x * startY - startX * y;
         }
      }

      return Math.abs(sum) / 2.0;
   }

   private record Face(Area outline, double a, double b, double c) {
      double inverseDepth(GrimoireHeadProjection.Point p) {
         return this.a * p.x + this.b * p.y + this.c;
      }
   }

   private record Point(double x, double y) {
   }

   record Sample(double overlap, double obscured) {
   }
}
