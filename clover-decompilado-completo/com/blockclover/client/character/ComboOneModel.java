package com.blockclover.client.character;

import com.blockclover.appearance.CloverArmorFit;
import com.blockclover.appearance.CloverGeoMesh;
import com.blockclover.combat.ComboOneMotion;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.ModelPart.Cube;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

final class ComboOneModel extends Model<ComboOneModel.Draw> {
   private static final double EPSILON = 1.0E-6;
   private final ComboOneModel.Surface surface;
   private static final Matrix4f STIFF = new Matrix4f();
   private static final List<String> BONES = List.of("bipedBody", "bipedHead", "bipedRightArm", "bipedLeftArm", "bipedRightLeg", "bipedLeftLeg", "biped");
   private static final int MATRIX = 21;

   static int boneId(String bone) {
      return BONES.indexOf(bone);
   }

   void cloth(CloakModel model, List<ComboOneModel.Cloth> panels) {
      this.surface.cloak = model;
      this.surface.panels = List.copyOf(panels);
   }

   ComboOneModel(List<CloverGeoMesh.Mesh> sources) {
      this(sources, false);
   }

   ComboOneModel(List<CloverGeoMesh.Mesh> sources, boolean armored) {
      this(new ComboOneModel.Surface(sources, null, armored));
   }

   ComboOneModel(CloverGeoMesh.Mesh strained, boolean skin) {
      this(new ComboOneModel.Surface(List.of(strained), skin, false));
   }

   private ComboOneModel(ComboOneModel.Surface surface) {
      super(new ModelPart(List.of(surface), Map.of()), RenderTypes::entityCutoutCull);
      this.surface = surface;
   }

   public void setupAnim(ComboOneModel.Draw draw) {
      this.surface.draw = draw;
   }

   static String bone(String part) {
      return switch (part) {
         case "head", "hat" -> "bipedHead";
         case "body", "jacket" -> "bipedBody";
         case "right_arm", "right_sleeve" -> "bipedRightArm";
         case "left_arm", "left_sleeve" -> "bipedLeftArm";
         case "right_leg", "right_pants" -> "bipedRightLeg";
         case "left_leg", "left_pants" -> "bipedLeftLeg";
         default -> "biped";
      };
   }

   private static List<Float> cutHeights(String bone, int step) {
      if (step <= 1) {
         return cutHeights(bone);
      } else if (bone.equals("bipedBody")) {
         float[] heights = ComboOneMotion.spineHeights();
         List<Float> cuts = new ArrayList<>();
         cuts.add(heights[0]);

         for (int i = 1; i < heights.length; i++) {
            float dy = heights[i] - heights[i - 1];
            int count = (int)Math.ceil(dy / step);

            for (int n = 1; n <= count; n++) {
               cuts.add(heights[i - 1] + n * dy / count);
            }
         }

         return cuts;
      } else {
         List<Float> all = cutHeights(bone);
         List<Float> cuts = new ArrayList<>();

         for (int i = 0; i < all.size(); i += step) {
            cuts.add(all.get(i));
         }

         if (!all.isEmpty() && !cuts.getLast().equals(all.getLast())) {
            cuts.add(all.getLast());
         }

         return cuts;
      }
   }

   private static List<Float> cutHeights(String bone) {
      if (!bone.equals("bipedBody")) {
         if (bone.endsWith("Arm")) {
            return List.of(16.0F, 17.0F, 18.0F, 19.0F, 20.0F);
         } else {
            return bone.endsWith("Leg") ? List.of(4.0F, 5.0F, 6.0F, 7.0F, 8.0F) : List.of();
         }
      } else {
         float[] heights = ComboOneMotion.spineHeights();
         List<Float> cuts = new ArrayList<>();
         cuts.add(heights[0]);

         for (int i = 1; i < heights.length; i++) {
            float dy = heights[i] - heights[i - 1];
            int count = (int)Math.ceil(dy);

            for (int n = 1; n <= count; n++) {
               cuts.add(heights[i - 1] + n * dy / count);
            }
         }

         return cuts;
      }
   }

   private static void split(List<ComboOneModel.Vertex> triangle, float height, List<List<ComboOneModel.Vertex>> out) {
      boolean above = false;
      boolean below = false;

      for (ComboOneModel.Vertex v : triangle) {
         above |= v.y > height + 1.0E-6;
         below |= v.y < height - 1.0E-6;
      }

      if (above && below) {
         List<ComboOneModel.Vertex> high = new ArrayList<>();
         List<ComboOneModel.Vertex> low = new ArrayList<>();

         for (int i = 0; i < triangle.size(); i++) {
            ComboOneModel.Vertex a = triangle.get(i);
            ComboOneModel.Vertex b = triangle.get((i + 1) % triangle.size());
            float da = a.y - height;
            float db = b.y - height;
            if (da >= -1.0E-6) {
               high.add(a);
            }

            if (da <= 1.0E-6) {
               low.add(a);
            }

            if (da > 1.0E-6 && db < -1.0E-6 || da < -1.0E-6 && db > 1.0E-6) {
               ComboOneModel.Vertex edge = a.lerp(b, da / (da - db));
               high.add(edge);
               low.add(edge);
            }
         }

         out.add(high);
         out.add(low);
      } else {
         out.add(triangle);
      }
   }

   record Cloth(String bone, int boneId, CloakPanel panel) {
      Cloth(String bone, CloakPanel panel) {
         this(bone, ComboOneModel.boneId(bone), panel);
      }
   }

   record Draw(
      ComboOneMotion.Pose pose,
      boolean armsOnly,
      int step,
      int hand,
      float tension,
      boolean headOnly,
      @Nullable AvatarRenderState avatar,
      @Nullable CharacterOutlineBounds outlineBounds
   ) {
      Draw(ComboOneMotion.Pose pose, boolean armsOnly, int step, int hand, float tension) {
         this(pose, armsOnly, step, hand, tension, false, null, null);
      }

      Draw(ComboOneMotion.Pose pose, boolean armsOnly, int step, int hand) {
         this(pose, armsOnly, step, hand, 0.0F);
      }

      Draw(ComboOneMotion.Pose pose, boolean armsOnly, int step) {
         this(pose, armsOnly, step, 0);
      }

      Draw(ComboOneMotion.Pose pose, boolean armsOnly) {
         this(pose, armsOnly, 0);
      }
   }

   private static final class Section {
      final String bone;
      private final int boneId;
      final boolean arm;
      final ComboOneModel.Vertex[] rest;
      final int[] indices;
      final float[] posed;
      @Nullable
      final float[] swell;
      private final List<CloverGeoMesh.Quad> faces;
      private final boolean stiff;
      private final ComboOneModel.Section.Grouped[] grouped = new ComboOneModel.Section.Grouped[5];

      Section(String bone, List<CloverGeoMesh.Quad> faces, @Nullable Boolean skin, boolean armored) {
         this.bone = bone;
         this.stiff = armored && bone.equals("bipedBody");
         this.faces = skin == null ? faces : List.of();
         this.boneId = ComboOneModel.BONES.indexOf(bone);
         this.arm = bone.endsWith("Arm");
         List<Float> cuts = ComboOneModel.cutHeights(bone);
         Map<ComboOneModel.Vertex, Integer> vertices = new LinkedHashMap<>();
         Map<ComboOneModel.Vertex, Vector3f> flatNormals = new LinkedHashMap<>();
         List<Integer> stream = new ArrayList<>();

         for (CloverGeoMesh.Quad face : faces) {
            ComboOneModel.Vertex a = ComboOneModel.Vertex.read(face, 0);
            ComboOneModel.Vertex b = ComboOneModel.Vertex.read(face, 1);
            ComboOneModel.Vertex c = ComboOneModel.Vertex.read(face, 2);
            ComboOneModel.Vertex d = ComboOneModel.Vertex.read(face, 3);
            if (skin != null) {
               Vector3f flat = new Vector3f(b.x - a.x, b.y - a.y, b.z - a.z).cross(d.x - a.x, d.y - a.y, d.z - a.z).normalize();
               if (flat.dot(a.nx, a.ny, a.nz) < 0.0F) {
                  flat.negate();
               }

               for (ComboOneModel.Vertex v : List.of(a, b, c, d)) {
                  flatNormals.put(v, flat);
               }
            }

            if (skin == null && !cuts.isEmpty()) {
               List<List<ComboOneModel.Vertex>> polygons = new ArrayList<>();
               polygons.add(List.of(a, b, c));
               if (!c.equals(d)) {
                  polygons.add(List.of(a, c, d));
               }

               for (float h : cuts) {
                  List<List<ComboOneModel.Vertex>> next = new ArrayList<>();

                  for (List<ComboOneModel.Vertex> polygon : polygons) {
                     ComboOneModel.split(polygon, h, next);
                  }

                  polygons = next;
               }

               for (List<ComboOneModel.Vertex> polygon : polygons) {
                  for (int i = 1; i + 1 < polygon.size(); i++) {
                     int v0 = vertices.computeIfAbsent(polygon.getFirst(), ignored -> vertices.size());
                     int v1 = vertices.computeIfAbsent(polygon.get(i), ignored -> vertices.size());
                     int v2 = vertices.computeIfAbsent(polygon.get(i + 1), ignored -> vertices.size());
                     stream.add(v0);
                     stream.add(v1);
                     stream.add(v2);
                     stream.add(v2);
                  }
               }
            } else {
               for (ComboOneModel.Vertex p : List.of(a, b, c, d)) {
                  stream.add(vertices.computeIfAbsent(p, ignored -> vertices.size()));
               }
            }
         }

         this.rest = vertices.keySet().toArray(ComboOneModel.Vertex[]::new);
         this.indices = stream.stream().mapToInt(Integer::intValue).toArray();
         this.posed = new float[this.rest.length * 6];
         this.swell = skin == null ? null : new float[this.rest.length * 5];
         if (this.swell != null) {
            int side = bone.contains("Right") ? 1 : -1;

            for (int i = 0; i < this.rest.length; i++) {
               ComboOneModel.Vertex v = this.rest[i];
               AstaStrainSurface.Delta delta = AstaStrainSurface.flex(v.x, v.y, v.z, side, !this.arm, skin);
               this.swell[5 * i] = (float)delta.x();
               this.swell[5 * i + 1] = (float)delta.z();
               Vector3f flat = flatNormals.get(v);
               this.swell[5 * i + 2] = flat.x - v.nx;
               this.swell[5 * i + 3] = flat.y - v.ny;
               this.swell[5 * i + 4] = flat.z - v.nz;
            }
         }
      }

      void write(
         ComboOneMotion.Pose motion,
         Pose stack,
         VertexConsumer out,
         int light,
         int overlay,
         int color,
         Vector3f point,
         Vector3f normal,
         float tension,
         @Nullable CharacterOutlineBounds bounds
      ) {
         float stiffAt = Float.NaN;

         for (int i = 0; i < this.rest.length; i++) {
            ComboOneModel.Vertex v = this.rest[i];
            point.set(v.x, v.y, v.z);
            normal.set(v.nx, v.ny, v.nz);
            if (this.swell != null) {
               point.add(tension * this.swell[5 * i], 0.0F, tension * this.swell[5 * i + 1]);
               float relax = 1.0F - tension;
               normal.add(relax * this.swell[5 * i + 2], relax * this.swell[5 * i + 3], relax * this.swell[5 * i + 4]);
            }

            if (this.stiff) {
               float h = (float)CloverArmorFit.skinHeight(this.bone, v.y);
               if (h != stiffAt) {
                  stiffAt = h;
                  motion.boneMatrix(this.bone, h, ComboOneModel.STIFF);
               }

               ComboOneModel.STIFF.transformPosition(point);
               ComboOneModel.STIFF.transformDirection(normal);
               if (normal.lengthSquared() > 0.0F) {
                  normal.normalize();
               }
            } else {
               motion.transform(this.bone, point, normal);
            }

            stack.pose().transformPosition(point.mul(0.0625F));
            stack.transformNormal(normal, normal);
            int base = 6 * i;
            this.posed[base] = point.x;
            this.posed[base + 1] = point.y;
            this.posed[base + 2] = point.z;
            this.posed[base + 3] = normal.x;
            this.posed[base + 4] = normal.y;
            this.posed[base + 5] = normal.z;
         }

         if (bounds != null) {
            bounds.includePosed(this.posed);
         }

         int pigment = this.swell == null ? 0 : Math.clamp((long)Math.round(tension * 8.0F), 0, 8);
         float uOffset = pigment % 3 / 3.0F;
         float vOffset = pigment / 3 / 3.0F;

         for (int index : this.indices) {
            ComboOneModel.Vertex vx = this.rest[index];
            int base = 6 * index;
            out.addVertex(
               this.posed[base],
               this.posed[base + 1],
               this.posed[base + 2],
               color,
               vx.u + uOffset,
               vx.v + vOffset,
               overlay,
               light,
               this.posed[base + 3],
               this.posed[base + 4],
               this.posed[base + 5]
            );
         }
      }

      void writeGrouped(
         ComboOneMotion.Pose motion,
         Pose stack,
         VertexConsumer out,
         int light,
         int overlay,
         int color,
         ComboOneModel.Shared shared,
         int step,
         @Nullable CharacterOutlineBounds bounds
      ) {
         ComboOneModel.Section.Grouped g = this.grouped[step];
         if (g == null) {
            g = this.grouped[step] = new ComboOneModel.Section.Grouped(this.bone, this.faces, step);
         }

         boolean normalize = !g.unitRest;

         for (int s = 0; s < g.heights.length; s++) {
            int o = shared.offset(motion, stack, this.bone, this.boneId, this.stiff ? (float)CloverArmorFit.skinHeight(this.bone, g.heights[s]) : g.heights[s]);
            g.offsets[s] = o;
            if (!normalize && !shared.unitLinear[o / 21]) {
               normalize = true;
            }
         }

         float[] m = shared.matrices;
         float[] rest = g.rest;
         float[] posed = g.posed;
         float[] uv = g.uv;
         int[] slots = g.slots;
         int[] offsets = g.offsets;
         if (normalize) {
            int i = 0;

            for (int b = 0; i < slots.length; b += 6) {
               int o = offsets[slots[i]];
               float x = rest[b];
               float y = rest[b + 1];
               float z = rest[b + 2];
               float nx = rest[b + 3];
               float ny = rest[b + 4];
               float nz = rest[b + 5];
               posed[b] = m[o] * x + m[o + 3] * y + m[o + 6] * z + m[o + 9];
               posed[b + 1] = m[o + 1] * x + m[o + 4] * y + m[o + 7] * z + m[o + 10];
               posed[b + 2] = m[o + 2] * x + m[o + 5] * y + m[o + 8] * z + m[o + 11];
               float tx = m[o + 12] * nx + m[o + 15] * ny + m[o + 18] * nz;
               float ty = m[o + 13] * nx + m[o + 16] * ny + m[o + 19] * nz;
               float tz = m[o + 14] * nx + m[o + 17] * ny + m[o + 20] * nz;
               float length = tx * tx + ty * ty + tz * tz;
               if (length > 0.0F) {
                  float scale = (float)(1.0 / Math.sqrt(length));
                  tx *= scale;
                  ty *= scale;
                  tz *= scale;
               }

               posed[b + 3] = tx;
               posed[b + 4] = ty;
               posed[b + 5] = tz;
               i++;
            }
         } else {
            int i = 0;

            for (int b = 0; i < slots.length; b += 6) {
               int o = offsets[slots[i]];
               float x = rest[b];
               float y = rest[b + 1];
               float z = rest[b + 2];
               float nx = rest[b + 3];
               float ny = rest[b + 4];
               float nz = rest[b + 5];
               posed[b] = m[o] * x + m[o + 3] * y + m[o + 6] * z + m[o + 9];
               posed[b + 1] = m[o + 1] * x + m[o + 4] * y + m[o + 7] * z + m[o + 10];
               posed[b + 2] = m[o + 2] * x + m[o + 5] * y + m[o + 8] * z + m[o + 11];
               posed[b + 3] = m[o + 12] * nx + m[o + 15] * ny + m[o + 18] * nz;
               posed[b + 4] = m[o + 13] * nx + m[o + 16] * ny + m[o + 19] * nz;
               posed[b + 5] = m[o + 14] * nx + m[o + 17] * ny + m[o + 20] * nz;
               i++;
            }
         }

         if (bounds != null) {
            bounds.includePosed(posed);
         }

         if (!CharacterVertexStream.write(out, g.indices, posed, uv, null, color, overlay, light)) {
            for (int index : g.indices) {
               int b = 6 * index;
               out.addVertex(
                  posed[b], posed[b + 1], posed[b + 2], color, uv[2 * index], uv[2 * index + 1], overlay, light, posed[b + 3], posed[b + 4], posed[b + 5]
               );
            }
         }
      }

      private static final class Grouped {
         final float[] rest;
         final float[] uv;
         final float[] posed;
         final int[] slots;
         final int[] offsets;
         final int[] indices;
         final float[] heights;
         final boolean unitRest;

         Grouped(String bone, List<CloverGeoMesh.Quad> faces, int step) {
            List<Float> cuts = ComboOneModel.cutHeights(bone, step);
            Map<ComboOneModel.Vertex, Integer> vertices = new LinkedHashMap<>();
            List<Integer> stream = new ArrayList<>();

            for (CloverGeoMesh.Quad face : faces) {
               ComboOneModel.Vertex a = ComboOneModel.Vertex.read(face, 0);
               ComboOneModel.Vertex b = ComboOneModel.Vertex.read(face, 1);
               ComboOneModel.Vertex c = ComboOneModel.Vertex.read(face, 2);
               ComboOneModel.Vertex d = ComboOneModel.Vertex.read(face, 3);
               boolean cut = false;
               if (!cuts.isEmpty()) {
                  float minY = Math.min(Math.min(a.y, b.y), Math.min(c.y, d.y));
                  float maxY = Math.max(Math.max(a.y, b.y), Math.max(c.y, d.y));

                  for (int ci = 0; ci < cuts.size(); ci++) {
                     float h = cuts.get(ci);
                     if (maxY > h + 1.0E-6 && minY < h - 1.0E-6) {
                        cut = true;
                        break;
                     }
                  }
               }

               if (!cut) {
                  stream.add(vertices.computeIfAbsent(a, ignored -> vertices.size()));
                  stream.add(vertices.computeIfAbsent(b, ignored -> vertices.size()));
                  stream.add(vertices.computeIfAbsent(c, ignored -> vertices.size()));
                  stream.add(vertices.computeIfAbsent(d, ignored -> vertices.size()));
               } else {
                  List<List<ComboOneModel.Vertex>> polygons = new ArrayList<>();
                  if (step > 1) {
                     polygons.add(c.equals(d) ? List.of(a, b, c) : List.of(a, b, c, d));
                  } else {
                     polygons.add(List.of(a, b, c));
                     if (!c.equals(d)) {
                        polygons.add(List.of(a, c, d));
                     }
                  }

                  for (float h : cuts) {
                     List<List<ComboOneModel.Vertex>> next = new ArrayList<>();

                     for (List<ComboOneModel.Vertex> polygon : polygons) {
                        ComboOneModel.split(polygon, h, next);
                     }

                     polygons = next;
                  }

                  for (List<ComboOneModel.Vertex> polygon : polygons) {
                     int n = polygon.size();

                     for (int i = 1; i + 1 < n; i += 2) {
                        for (ComboOneModel.Vertex p : List.of(polygon.getFirst(), polygon.get(i), polygon.get(i + 1), polygon.get(Math.min(i + 2, n - 1)))) {
                           stream.add(vertices.computeIfAbsent(p, ignored -> vertices.size()));
                        }
                     }
                  }
               }
            }

            ComboOneModel.Vertex[] unique = vertices.keySet().toArray(ComboOneModel.Vertex[]::new);
            this.indices = stream.stream().mapToInt(Integer::intValue).toArray();
            Map<Float, Integer> distinct = new LinkedHashMap<>();
            this.slots = new int[unique.length];
            this.rest = new float[unique.length * 6];
            this.uv = new float[unique.length * 2];
            boolean allUnit = true;

            for (int i = 0; i < unique.length; i++) {
               ComboOneModel.Vertex v = unique[i];
               this.slots[i] = distinct.computeIfAbsent(v.y, ignored -> distinct.size());
               this.rest[6 * i] = v.x;
               this.rest[6 * i + 1] = v.y;
               this.rest[6 * i + 2] = v.z;
               this.rest[6 * i + 3] = v.nx;
               this.rest[6 * i + 4] = v.ny;
               this.rest[6 * i + 5] = v.nz;
               this.uv[2 * i] = v.u;
               this.uv[2 * i + 1] = v.v;
               float nl = v.nx * v.nx + v.ny * v.ny + v.nz * v.nz;
               if (Math.abs(nl - 1.0F) > 1.0E-4F) {
                  allUnit = false;
               }
            }

            this.unitRest = allUnit;
            this.heights = new float[distinct.size()];
            distinct.forEach((y, slot) -> this.heights[slot] = y);
            this.offsets = new int[this.heights.length];
            this.posed = new float[unique.length * 6];
         }
      }
   }

   static final class Shared {
      private final SkinMapIndex index = new SkinMapIndex();
      float[] matrices = new float[1344];
      boolean[] unitLinear = new boolean[64];
      boolean unit;
      final Matrix4f map = new Matrix4f();
      final Matrix3f linear = new Matrix3f();

      void reset(Pose stack) {
         this.index.reset();
         this.unit = unit(stack.normal());
      }

      int offset(ComboOneMotion.Pose motion, Pose stack, String bone, int boneId, float y) {
         float key = motion.skinKey(bone, y);
         int count = this.index.size();
         int slot = CharacterVertexStream.reference ? this.index.referenceSlot(boneId, key) : this.index.slot(boneId, key);
         if (slot < count) {
            return slot * 21;
         } else {
            if (count == this.unitLinear.length) {
               this.unitLinear = Arrays.copyOf(this.unitLinear, 2 * count);
               this.matrices = Arrays.copyOf(this.matrices, 2 * count * 21);
            }

            motion.boneMatrix(bone, y, this.map);
            stack.normal().mul(this.linear.set(this.map), this.linear);
            stack.pose().mul(this.map.scaleLocal(0.0625F), this.map);
            float[] m = this.matrices;
            int o = count * 21;
            m[o] = this.map.m00();
            m[o + 1] = this.map.m01();
            m[o + 2] = this.map.m02();
            m[o + 3] = this.map.m10();
            m[o + 4] = this.map.m11();
            m[o + 5] = this.map.m12();
            m[o + 6] = this.map.m20();
            m[o + 7] = this.map.m21();
            m[o + 8] = this.map.m22();
            m[o + 9] = this.map.m30();
            m[o + 10] = this.map.m31();
            m[o + 11] = this.map.m32();
            m[o + 12] = this.linear.m00;
            m[o + 13] = this.linear.m01;
            m[o + 14] = this.linear.m02;
            m[o + 15] = this.linear.m10;
            m[o + 16] = this.linear.m11;
            m[o + 17] = this.linear.m12;
            m[o + 18] = this.linear.m20;
            m[o + 19] = this.linear.m21;
            m[o + 20] = this.linear.m22;
            this.unitLinear[count] = this.unit && unit(this.linear);
            return o;
         }
      }

      private static boolean unit(Matrix3f n) {
         return Math.abs(n.m00 * n.m00 + n.m01 * n.m01 + n.m02 * n.m02 - 1.0F) < 1.0E-4
            && Math.abs(n.m10 * n.m10 + n.m11 * n.m11 + n.m12 * n.m12 - 1.0F) < 1.0E-4
            && Math.abs(n.m20 * n.m20 + n.m21 * n.m21 + n.m22 * n.m22 - 1.0F) < 1.0E-4
            && Math.abs(n.m00 * n.m10 + n.m01 * n.m11 + n.m02 * n.m12) < 1.0E-4
            && Math.abs(n.m00 * n.m20 + n.m01 * n.m21 + n.m02 * n.m22) < 1.0E-4
            && Math.abs(n.m10 * n.m20 + n.m11 * n.m21 + n.m12 * n.m22) < 1.0E-4;
      }
   }

   private static final class Surface extends Cube {
      @Nullable
      CloakModel cloak;
      List<ComboOneModel.Cloth> panels = List.of();
      final List<ComboOneModel.Section> sections = new ArrayList<>();
      final Vector3f point = new Vector3f();
      final Vector3f normal = new Vector3f();
      final ComboOneModel.Shared shared = new ComboOneModel.Shared();
      ComboOneModel.Draw draw;

      Surface(List<CloverGeoMesh.Mesh> sources, @Nullable Boolean skin, boolean armored) {
         super(0, 0, 0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0.0F, false, 1.0F, 1.0F, Set.of());

         for (CloverGeoMesh.Mesh source : sources) {
            Map<String, List<CloverGeoMesh.Quad>> groups = new LinkedHashMap<>();

            for (CloverGeoMesh.Cube cube : source.cubes()) {
               groups.computeIfAbsent(ComboOneModel.bone(cube.part()), ignored -> new ArrayList<>()).addAll(cube.quads());
            }

            groups.forEach((bone, faces) -> this.sections.add(new ComboOneModel.Section(bone, (List<CloverGeoMesh.Quad>)faces, skin, armored)));
         }
      }

      public void compile(Pose stack, VertexConsumer out, int light, int overlay, int color) {
         boolean hasCloth = this.cloak != null && !this.draw.headOnly && !this.draw.armsOnly;
         if (this.draw.step > 0 || hasCloth) {
            this.shared.reset(stack);
         }

         for (ComboOneModel.Section section : this.sections) {
            if ((!this.draw.headOnly || section.bone.equals("bipedHead"))
               && (!this.draw.armsOnly || section.arm)
               && (this.draw.hand == 0 || section.bone.contains("Left") == this.draw.hand < 0)) {
               if (this.draw.step > 0 && section.swell == null) {
                  section.writeGrouped(this.draw.pose, stack, out, light, overlay, color, this.shared, this.draw.step, this.draw.outlineBounds);
               } else {
                  section.write(this.draw.pose, stack, out, light, overlay, color, this.point, this.normal, this.draw.tension, this.draw.outlineBounds);
               }
            }
         }

         if (hasCloth) {
            boolean coarseCloth = CharacterOutline.renderingShadowPass() || this.draw.step >= 4;
            this.cloak.articulated(this.draw, coarseCloth);

            for (ComboOneModel.Cloth cloth : this.panels) {
               cloth.panel
                  .lod(coarseCloth)
                  .write(cloth.bone, cloth.boneId, this.draw.pose, stack, out, light, overlay, color, this.shared, this.draw.outlineBounds);
            }
         }
      }
   }

   private record Vertex(float x, float y, float z, float nx, float ny, float nz, float u, float v) {
      static ComboOneModel.Vertex read(CloverGeoMesh.Quad face, int i) {
         return new ComboOneModel.Vertex(
            (float)(-face.pos()[3 * i]),
            (float)(24.0 - face.pos()[3 * i + 1]),
            (float)face.pos()[3 * i + 2],
            (float)(-face.normal(i, 0)),
            (float)(-face.normal(i, 1)),
            (float)face.normal(i, 2),
            (float)face.uv()[2 * i],
            (float)face.uv()[2 * i + 1]
         );
      }

      ComboOneModel.Vertex lerp(ComboOneModel.Vertex b, float t) {
         return new ComboOneModel.Vertex(
            this.x + (b.x - this.x) * t,
            this.y + (b.y - this.y) * t,
            this.z + (b.z - this.z) * t,
            this.nx + (b.nx - this.nx) * t,
            this.ny + (b.ny - this.ny) * t,
            this.nz + (b.nz - this.nz) * t,
            this.u + (b.u - this.u) * t,
            this.v + (b.v - this.v) * t
         );
      }
   }
}
