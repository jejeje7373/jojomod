package com.blockclover.appearance;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class CloverGeoMesh {
   public static final Map<String, String> RIG_PARTS = Map.of(
      "biped",
      "root",
      "bipedHead",
      "head",
      "bipedHeadwear",
      "hat",
      "bipedBody",
      "body",
      "bipedRightArm",
      "right_arm",
      "bipedLeftArm",
      "left_arm",
      "bipedRightLeg",
      "right_leg",
      "bipedLeftLeg",
      "left_leg"
   );
   public static final double MODEL_Y = 24.0;
   private static final double DEG = Math.PI / 180.0;
   private static final String[] FACE_ORDER = new String[]{"west", "east", "north", "south", "up", "down"};
   private static final int[] TRIANGLE = new int[]{0, 2, 1, 1};
   private static final int[] QUAD = new int[]{0, 3, 2, 1};

   private CloverGeoMesh() {
   }

   private static int[][] corners(String set) {
      return switch (set) {
         case "west" -> new int[][]{{0, 1, 1}, {0, 1, 0}, {0, 0, 0}, {0, 0, 1}};
         case "east" -> new int[][]{{1, 1, 0}, {1, 1, 1}, {1, 0, 1}, {1, 0, 0}};
         case "north" -> new int[][]{{0, 1, 0}, {1, 1, 0}, {1, 0, 0}, {0, 0, 0}};
         case "south" -> new int[][]{{1, 1, 1}, {0, 1, 1}, {0, 0, 1}, {1, 0, 1}};
         case "up" -> new int[][]{{0, 1, 1}, {1, 1, 1}, {1, 1, 0}, {0, 1, 0}};
         default -> new int[][]{{0, 0, 0}, {1, 0, 0}, {1, 0, 1}, {0, 0, 1}};
      };
   }

   private static double[] normal(String set) {
      return switch (set) {
         case "west" -> new double[]{-1.0, 0.0, 0.0};
         case "east" -> new double[]{1.0, 0.0, 0.0};
         case "north" -> new double[]{0.0, 0.0, -1.0};
         case "south" -> new double[]{0.0, 0.0, 1.0};
         case "up" -> new double[]{0.0, 1.0, 0.0};
         default -> new double[]{0.0, -1.0, 0.0};
      };
   }

   private static double[] rotated(int turns, double a, double b, double c, double d) {
      return switch (turns) {
         case 1 -> new double[]{c, b, c, d, a, d, a, b};
         case 2 -> new double[]{c, d, a, d, a, b, c, b};
         case 3 -> new double[]{a, d, a, b, c, b, c, d};
         default -> new double[]{a, b, c, b, c, d, a, d};
      };
   }

   private static double[] boxUvRect(String face, double u, double v, double sx, double sy, double sz) {
      return switch (face) {
         case "west" -> new double[]{u + sz + sx, v + sz, sz, sy};
         case "east" -> new double[]{u, v + sz, sz, sy};
         case "north" -> new double[]{u + sz, v + sz, sx, sy};
         case "south" -> new double[]{u + sz + sx + sz, v + sz, sx, sy};
         case "up" -> new double[]{u + sz, v, sx, sz};
         default -> new double[]{u + sz + sx, v + sz, sx, -sz};
      };
   }

   private static int[] areaAxes(String face) {
      return switch (face) {
         case "west", "east" -> new int[]{1, 2};
         case "north", "south" -> new int[]{0, 1};
         default -> new int[]{0, 2};
      };
   }

   static double[][] cubeBox(JsonObject cube, JsonObject bone) {
      double[] o = vec(cube, "origin");
      double[] s = vec(cube, "size");
      double g = cube.has("inflate") ? cube.get("inflate").getAsDouble() : (bone.has("inflate") ? bone.get("inflate").getAsDouble() : 0.0);
      return new double[][]{{-(o[0] + s[0]) - g, -o[0] + g}, {o[1] - g, o[1] + s[1] + g}, {o[2] - g, o[2] + s[2] + g}};
   }

   private static List<CloverGeoMesh.Face> cubeFaces(JsonObject cube, JsonObject bone, double textureWidth, double textureHeight) {
      double[] size = vec(cube, "size");
      boolean mirror = cube.has("mirror") ? cube.get("mirror").getAsBoolean() : bone.has("mirror") && bone.get("mirror").getAsBoolean();
      boolean box = cube.has("uv") && cube.get("uv").isJsonArray();
      double bu = 0.0;
      double bv = 0.0;
      if (box) {
         JsonArray uv = cube.getAsJsonArray("uv");
         bu = uv.size() > 0 ? uv.get(0).getAsDouble() : 0.0;
         bv = uv.size() > 1 ? uv.get(1).getAsDouble() : 0.0;
      }

      List<CloverGeoMesh.Face> out = new ArrayList<>();

      for (String name : FACE_ORDER) {
         int[] axes = areaAxes(name);
         if (size[axes[0]] != 0.0 && size[axes[1]] != 0.0) {
            int turns = 0;
            double[] rect;
            if (box) {
               rect = boxUvRect(name, bu, bv, size[0], size[1], size[2]);
            } else {
               JsonObject faces = cube.has("uv") && cube.get("uv").isJsonObject() ? cube.getAsJsonObject("uv") : null;
               JsonObject face = faces != null && faces.has(name) ? faces.getAsJsonObject(name) : null;
               if (face == null || !face.has("uv")) {
                  continue;
               }

               double[] fuv = vec(face, "uv");
               double[] s = face.has("uv_size") ? vec(face, "uv_size") : new double[]{0.0, 0.0};
               rect = new double[]{fuv[0], fuv[1], s[0], s[1]};
               int rotation = face.has("uv_rotation") ? face.get("uv_rotation").getAsInt() : 0;
               turns = ((int)(rotation / 90.0) % 4 + 4) % 4;
            }

            String set = name;
            if (!mirror || !name.equals("west") && !name.equals("east")) {
               if (mirror && !box && (name.equals("up") || name.equals("down"))) {
                  set = name.equals("up") ? "down" : "up";
               }
            } else {
               set = name.equals("west") ? "east" : "west";
            }

            double u0 = rect[0] / textureWidth;
            double v0 = rect[1] / textureHeight;
            double u1 = (rect[0] + rect[2]) / textureWidth;
            double v1 = (rect[1] + rect[3]) / textureHeight;
            out.add(new CloverGeoMesh.Face(name, set, mirror ? rotated(turns, u0, v0, u1, v1) : rotated(turns, u1, v0, u0, v1)));
         }
      }

      return out;
   }

   private static double[] mirrored(double[] a) {
      return new double[]{-a[0], a[1], a[2]};
   }

   private static double[][] bakedEuler(@Nullable double[] rotation) {
      double x = rotation == null ? 0.0 : -rotation[0] * (Math.PI / 180.0);
      double y = rotation == null ? 0.0 : -rotation[1] * (Math.PI / 180.0);
      double z = rotation == null ? 0.0 : rotation[2] * (Math.PI / 180.0);
      double a = Math.cos(x);
      double b = Math.sin(x);
      double c = Math.cos(y);
      double d = Math.sin(y);
      double e = Math.cos(z);
      double f = Math.sin(z);
      double ae = a * e;
      double af = a * f;
      double be = b * e;
      double bf = b * f;
      return new double[][]{{c * e, be * d - af, ae * d + bf}, {c * f, bf * d + ae, af * d - be}, {-d, b * c, a * c}};
   }

   private static double[] apply(double[][] m, double[] v) {
      return new double[]{
         m[0][0] * v[0] + m[0][1] * v[1] + m[0][2] * v[2], m[1][0] * v[0] + m[1][1] * v[1] + m[1][2] * v[2], m[2][0] * v[0] + m[2][1] * v[1] + m[2][2] * v[2]
      };
   }

   private static double[] add(double[] a, double[] b) {
      return new double[]{a[0] + b[0], a[1] + b[1], a[2] + b[2]};
   }

   private static double[] sub(double[] a, double[] b) {
      return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
   }

   private static double[] vec(JsonObject json, String key) {
      double[] out = new double[]{0.0, 0.0, 0.0};
      if (json.has(key) && json.get(key).isJsonArray()) {
         JsonArray array = json.getAsJsonArray(key);

         for (int i = 0; i < Math.min(3, array.size()); i++) {
            out[i] = array.get(i).getAsDouble();
         }
      }

      return out;
   }

   public static CloverGeoMesh.Mesh build(JsonObject json) {
      JsonObject geo = json.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
      JsonObject description = geo.has("description") ? geo.getAsJsonObject("description") : new JsonObject();
      int tw = description.has("texture_width") ? description.get("texture_width").getAsInt() : 64;
      int th = description.has("texture_height") ? description.get("texture_height").getAsInt() : 64;
      Map<String, JsonObject> bones = new LinkedHashMap<>();

      for (JsonElement element : geo.has("bones") ? geo.getAsJsonArray("bones") : new JsonArray()) {
         JsonObject bone = element.getAsJsonObject();
         bones.put(bone.get("name").getAsString(), bone);
      }

      Map<String, String> partOf = new HashMap<>();
      List<CloverGeoMesh.Cube> cubes = new ArrayList<>();

      for (JsonObject bone : bones.values()) {
         String name = bone.get("name").getAsString();
         String part = rigPart(name, bones, partOf);
         double[] bonePivot = mirrored(vec(bone, "pivot"));

         for (JsonElement element : bone.has("cubes") ? bone.getAsJsonArray("cubes") : new JsonArray()) {
            JsonObject cube = element.getAsJsonObject();
            double[][] box = cubeBox(cube, bone);
            double[] cubePivot = mirrored(vec(cube, "pivot"));
            double[][] cubeRotation = bakedEuler(cube.has("rotation") ? vec(cube, "rotation") : null);
            List<CloverGeoMesh.Quad> quads = new ArrayList<>();

            for (CloverGeoMesh.Face face : cubeFaces(cube, bone, tw, th)) {
               int[][] c = corners(face.set());
               double[] pos = new double[12];

               for (int i = 0; i < 4; i++) {
                  double[] p = new double[]{box[0][c[i][0]], box[1][c[i][1]], box[2][c[i][2]]};
                  double[] v = add(apply(cubeRotation, sub(p, cubePivot)), sub(cubePivot, bonePivot));
                  double[] scene = toRoot(v, bone, bones);
                  pos[i * 3] = -scene[0];
                  pos[i * 3 + 1] = 24.0 - scene[1];
                  pos[i * 3 + 2] = scene[2];
               }

               double[] n = normalToRoot(apply(cubeRotation, normal(face.set())), bone, bones);
               quads.add(new CloverGeoMesh.Quad(pos, face.uv(), new double[]{-n[0], -n[1], n[2]}, face.name()));
            }

            cubes.add(new CloverGeoMesh.Cube(name, part, quads));
         }

         if (bone.has("poly_mesh")) {
            List<CloverGeoMesh.Quad> polygons = polygonFaces(bone.getAsJsonObject("poly_mesh"), bone, bones, bonePivot, tw, th);
            cubes.add(new CloverGeoMesh.Cube(name, part, polygons));
         }
      }

      return new CloverGeoMesh.Mesh(tw, th, cubes);
   }

   private static List<CloverGeoMesh.Quad> polygonFaces(JsonObject mesh, JsonObject bone, Map<String, JsonObject> bones, double[] pivot, int width, int height) {
      double[][] positions = vectors(mesh, "positions", 3);
      double[][] normals = vectors(mesh, "normals", 3);
      double[][] uvs = vectors(mesh, "uvs", 2);

      for (int i = 0; i < positions.length; i++) {
         double[] scene = toRoot(sub(mirrored(positions[i]), pivot), bone, bones);
         positions[i] = new double[]{-scene[0], 24.0 - scene[1], scene[2]};
      }

      for (int i = 0; i < normals.length; i++) {
         double[] scene = normalToRoot(mirrored(normals[i]), bone, bones);
         normals[i] = new double[]{-scene[0], -scene[1], scene[2]};
      }

      if (!mesh.has("normalized_uvs") || !mesh.get("normalized_uvs").getAsBoolean()) {
         for (double[] uv : uvs) {
            uv[0] /= width;
            uv[1] /= height;
         }
      }

      List<CloverGeoMesh.Quad> result = new ArrayList<>();
      JsonElement polygons = mesh.get("polys");
      if (polygons != null && polygons.isJsonObject()) {
         CloverMeshDeltas deltas = new CloverMeshDeltas(polygons.getAsJsonObject(), 0);

         for (int i = 0; i < deltas.count(); i++) {
            result.add(polygon(deltas.face(), positions, normals, uvs));
         }

         deltas.checkEnd();
      } else if (polygons != null && polygons.isJsonArray()) {
         for (JsonElement face : polygons.getAsJsonArray()) {
            JsonArray indices = face.getAsJsonArray();
            int[][] corners = new int[indices.size()][3];

            for (int i = 0; i < corners.length; i++) {
               JsonArray triple = indices.get(i).getAsJsonArray();
               if (triple.size() != 3) {
                  throw new IllegalArgumentException("poly_mesh corner needs position, normal and UV indices");
               }

               for (int j = 0; j < 3; j++) {
                  corners[i][j] = triple.get(j).getAsBigDecimal().intValueExact();
               }
            }

            result.add(polygon(corners, positions, normals, uvs));
         }
      } else {
         String type = polygons == null ? "quad_list" : polygons.getAsString();

         int size = switch (type) {
            case "tri_list" -> 3;
            case "quad_list" -> 4;
            default -> throw new IllegalArgumentException("unknown poly_mesh list type: " + type);
         };
         if (positions.length % size != 0 || normals.length != positions.length || uvs.length != positions.length) {
            throw new IllegalArgumentException("poly_mesh " + type + " needs matching position, normal and UV buffers");
         }

         for (int start = 0; start < positions.length; start += size) {
            int[][] corners = new int[size][3];

            for (int i = 0; i < size; i++) {
               Arrays.fill(corners[i], start + i);
            }

            result.add(polygon(corners, positions, normals, uvs));
         }
      }

      return List.copyOf(result);
   }

   private static double[][] vectors(JsonObject mesh, String field, int size) {
      if (mesh.get(field).isJsonObject()) {
         return new CloverMeshDeltas(mesh.getAsJsonObject(field), size).vectors();
      } else {
         JsonArray rows = mesh.getAsJsonArray(field);
         double[][] values = new double[rows.size()][size];

         for (int i = 0; i < rows.size(); i++) {
            JsonArray row = rows.get(i).getAsJsonArray();
            if (row.size() != size) {
               throw new IllegalArgumentException("invalid poly_mesh." + field + " vector size");
            }

            for (int axis = 0; axis < size; axis++) {
               double value = row.get(axis).getAsDouble();
               if (!Double.isFinite(value)) {
                  throw new IllegalArgumentException("non-finite poly_mesh." + field);
               }

               values[i][axis] = value;
            }
         }

         return values;
      }
   }

   private static CloverGeoMesh.Quad polygon(int[][] corners, double[][] positions, double[][] normals, double[][] uvs) {
      int[] order = switch (corners.length) {
         case 3 -> TRIANGLE;
         case 4 -> QUAD;
         default -> throw new IllegalArgumentException("poly_mesh face must have three or four corners");
      };
      double[] p = new double[12];
      double[] n = new double[12];
      double[] uv = new double[8];

      for (int i = 0; i < 4; i++) {
         int[] indices = corners[order[i]];
         System.arraycopy(positions[indices[0]], 0, p, i * 3, 3);
         System.arraycopy(normals[indices[1]], 0, n, i * 3, 3);
         System.arraycopy(uvs[indices[2]], 0, uv, i * 2, 2);
      }

      return new CloverGeoMesh.Quad(p, uv, n, "poly_mesh");
   }

   private static double[] toRoot(double[] v, JsonObject bone, Map<String, JsonObject> bones) {
      double[] out = v;
      JsonObject current = bone;

      while (current != null) {
         double[] pivot = mirrored(vec(current, "pivot"));
         JsonObject parent = current.has("parent") ? bones.get(current.get("parent").getAsString()) : null;
         double[] parentPivot = parent == null ? new double[]{0.0, 0.0, 0.0} : mirrored(vec(parent, "pivot"));
         double[][] rest = bakedEuler(current.has("rotation") ? vec(current, "rotation") : null);
         out = add(apply(rest, out), sub(pivot, parentPivot));
         current = parent;
      }

      return out;
   }

   private static double[] normalToRoot(double[] n, JsonObject bone, Map<String, JsonObject> bones) {
      double[] out = n;
      JsonObject current = bone;

      while (current != null) {
         out = apply(bakedEuler(current.has("rotation") ? vec(current, "rotation") : null), out);
         current = current.has("parent") ? bones.get(current.get("parent").getAsString()) : null;
      }

      return out;
   }

   private static String rigPart(String name, Map<String, JsonObject> bones, Map<String, String> memo) {
      String known = memo.get(name);
      if (known != null) {
         return known;
      } else {
         String part = RIG_PARTS.get(name);
         if (part == null) {
            JsonObject bone = bones.get(name);
            String parent = bone != null && bone.has("parent") ? bone.get("parent").getAsString() : null;
            part = parent != null && !parent.equals(name) ? rigPart(parent, bones, memo) : "root";
         }

         memo.put(name, part);
         return part;
      }
   }

   public record Cube(String bone, String part, List<CloverGeoMesh.Quad> quads) {
   }

   private record Face(String name, String set, double[] uv) {
   }

   public record Mesh(int textureWidth, int textureHeight, List<CloverGeoMesh.Cube> cubes) {
      public List<CloverGeoMesh.Cube> part(String part) {
         List<CloverGeoMesh.Cube> out = new ArrayList<>();

         for (CloverGeoMesh.Cube cube : this.cubes) {
            if (cube.part().equals(part)) {
               out.add(cube);
            }
         }

         return out;
      }
   }

   public record Quad(double[] pos, double[] uv, double[] normal, String face) {
      public double normal(int corner, int axis) {
         return this.normal[(this.normal.length == 3 ? 0 : 3 * corner) + axis];
      }
   }
}
