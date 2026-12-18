package com.blockclover.client.character;

import com.blockclover.appearance.CloverGeoMesh;
import com.blockclover.combat.ComboOneMotion;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

final class CloakPanel {
   private static final float HIP = 12.0F;
   private static final float HEATH_MOUNT_X = 2.23F;
   private static final float HEATH_MOUNT_Y = 14.55F;
   private static final float HEATH_MOUNT_Z = 2.35F;
   private static final float NEBRA_TOP = 19.0F;
   private static final float NEBRA_HEM = 1.0F;
   private static final float NEBRA_BACK_WIDTH = 16.5F;
   private static final float NEBRA_BACK_Z = 2.55F;
   private static final float NEBRA_SIDE_DEPTH = 8.0F;
   private static final float NEBRA_SIDE_LIFT = 0.125F;
   private static final float[] NEBRA_LIP_X = new float[]{7.65F, 7.22F, 7.46F, 8.91F, 8.22F, 7.73F, 9.86F, 11.12F, 9.22F, 9.72F};
   private static final float[] NEBRA_LIP_Z = new float[]{-1.66F, -1.78F, -2.37F, -1.22F, -1.94F, -2.84F, -1.52F, -0.37F, -1.86F, -2.46F};
   private static final float[] NEBRA_CURL = new float[]{0.14F, 0.2F, 0.46F, 0.71F, 0.32F, 0.58F, 1.36F, 1.86F, 0.69F, 0.28F};
   private static final float[] NEBRA_OUTER_X = new float[]{8.43F, 8.59F, 9.12F, 9.65F, 10.02F, 10.66F, 11.13F, 12.35F, 13.12F, 13.2F};
   private static final int POSE_CACHE_SIZE = 32;
   private final CloakPanel.Cut cut;
   @Nullable
   private final CloakPanel.ShoulderCaps squadCaps;
   private final boolean flies;
   private final List<CloverGeoMesh.Quad> faces;
   @Nullable
   private final List<CloverGeoMesh.Quad> sourceFaces;
   @Nullable
   private CloakPanel coarsePanel;
   private final CloakPanel.Vertex[] vertices;
   private final CloakPanel.Vertex[] corners;
   private final int[] cornerVert;
   private final float[] cornerU;
   private final float[] cornerV;
   private final float[] restPos;
   private final float[] paintedNorm;
   private final float[] restSurf;
   private final float[] surf;
   private final float[] tmpPos;
   private final float[] posed;
   private final float[] skinHeights;
   private final int[] vertexSkinSlot;
   private final int[] skinOffsets;
   private final int[] activeSkirt;
   @Nullable
   private final float[] skirtData;
   private final CloakPanel.PoseSlot[] poseCache = new CloakPanel.PoseSlot[32];
   private int poseClock;
   @Nullable
   private CloakPanel.PoseSlot activeSlot;
   private float[] activePosNorm;
   @Nullable
   private float[] flownPosNorm;
   private final float yoke;
   private final Quaternionf rotation = new Quaternionf();
   private final float[] next = new float[8];
   @Nullable
   private final CloakMotion.Fit fit;
   private final double[] flownPose = new double[10];
   private final CloakMotion.Swing swing = new CloakMotion.Swing();
   @Nullable
   private CloakPanel.Knot[] knots;
   private boolean flying;
   private boolean flownStale = true;
   private final CloakPanel.Limb left = new CloakPanel.Limb();
   private final CloakPanel.Limb right = new CloakPanel.Limb();
   private final CloakPanel.HelperLimb[] helperLimbs = new CloakPanel.HelperLimb[]{
      new CloakPanel.HelperLimb(),
      new CloakPanel.HelperLimb(),
      new CloakPanel.HelperLimb(),
      new CloakPanel.HelperLimb(),
      new CloakPanel.HelperLimb(),
      new CloakPanel.HelperLimb()
   };

   private static boolean isDecoratedBack(String bone) {
      return bone.equals("squadOrcaBack") || bone.equals("squadPeacockBack");
   }

   @Nullable
   static CloakPanel bind(CloverGeoMesh.Cube cube) {
      return bind(cube, CloakPanel.Context.EMPTY);
   }

   @Nullable
   static CloakPanel bind(CloverGeoMesh.Cube cube, CloakPanel.Context context) {
      if (!cube.quads().isEmpty() && !cube.quads().getFirst().face().equals("poly_mesh")) {
         CloakPanel.Cut cut = cut(cube, context);
         if (cut == null) {
            return null;
         } else {
            List<CloverGeoMesh.Quad> raw = cube.quads();
            List<CloverGeoMesh.Quad> faces = cut.spacing > 0.0F ? subdivide(raw, cut.spacing) : raw;
            List<CloverGeoMesh.Quad> coarseSource = cut.spacing > 0.0F && cut.spacing < 2.0F ? raw : null;
            return new CloakPanel(
               cut,
               faces,
               CloakMotion.fit(cube.bone()),
               CloakMotion.isCloakBone(cube.bone()),
               isDecoratedBack(cube.bone()) ? context.squadCaps() : null,
               coarseSource
            );
         }
      } else {
         return null;
      }
   }

   CloakPanel lod(boolean coarse) {
      if (coarse && this.sourceFaces != null) {
         CloakPanel panel = this.coarsePanel;
         if (panel == null) {
            panel = this.coarsePanel = new CloakPanel(this.cut, subdivide(this.sourceFaces, 2.0), this.fit, this.flies, this.squadCaps, null);
         }

         return panel;
      } else {
         return this;
      }
   }

   static List<CloverGeoMesh.Quad> fitCapeOverBook(CloverGeoMesh.Cube cube) {
      List<CloverGeoMesh.Quad> sub = subdivide(cube.quads(), 0.24);
      CloakPanel.Cut staticCut = CloakPanel.Cut.bookMount();
      CloakPanel helper = new CloakPanel(staticCut, sub, null, false, null, null);
      float slope = (float)Math.tan(Math.PI / 18);

      for (CloakPanel.Vertex v : helper.vertices) {
         float x = v.x;
         float y = v.y;
         float z = v.rest.z;
         float top = Math.min(20.0F, 19.72F - (x - 0.21F) * slope);
         float across = 1.0F - smooth(Math.abs(x - 0.15F), 1.55F, 2.9F);
         float belowTop = 1.0F - smooth(y, top + 0.08F, Math.min(top + 0.4F, 20.22F));
         float nz = z - 0.43F * across * belowTop * smooth(-z, 1.12F, 2.25F);
         v.position.set(v.rest.x, v.rest.y, nz);
      }

      helper.updateNormals();
      List<CloverGeoMesh.Quad> out = new ArrayList<>(sub.size());

      for (int f = 0; f < sub.size(); f++) {
         CloverGeoMesh.Quad src = sub.get(f);
         double[] pos = new double[12];
         double[] norm = new double[12];

         for (int c = 0; c < 4; c++) {
            CloakPanel.Vertex v = helper.corners[f * 4 + c];
            pos[c * 3] = v.position.x;
            pos[c * 3 + 1] = v.position.y;
            pos[c * 3 + 2] = v.position.z;
            norm[c * 3] = v.normal.x;
            norm[c * 3 + 1] = v.normal.y;
            norm[c * 3 + 2] = v.normal.z;
         }

         out.add(new CloverGeoMesh.Quad(pos, src.uv(), norm, src.face()));
      }

      return out;
   }

   @Nullable
   CloakMotion.Fit fit() {
      return this.fit;
   }

   boolean flies() {
      return this.flies;
   }

   boolean needsArms() {
      return this.cut.mode != CloakPanel.Mode.SKIRT && this.cut.mode != CloakPanel.Mode.PENDANT && this.cut.mode != CloakPanel.Mode.BOOK_MOUNT;
   }

   @Nullable
   private static CloakPanel.Cut cut(CloverGeoMesh.Cube cube, CloakPanel.Context context) {
      String bone = cube.bone();
      if (bone.startsWith("squad") && CloakMotion.fit(bone) != null) {
         return CloakPanel.Cut.squad(bone);
      } else {
         int side = bone.endsWith("Right") ? -1 : (bone.endsWith("Left") ? 1 : 0);

         return switch (bone) {
            case "oldWomanDressFall", "villageSkirtFall", "wardenFall" -> CloakPanel.Cut.skirt(0.75F, true, false, true, 13.6F, 4.05F, 2.57F);
            case "nebraDressFall" -> CloakPanel.Cut.skirt(0.75F, true, false, true, 13.3F, 3.1F, 2.57F);
            case "nebraTabardFall" -> CloakPanel.Cut.skirt(0.75F, true, false, true, 13.3F, 4.05F, 3.12F);
            case "juliusRobeFall" -> CloakPanel.Cut.skirt(0.75F, true, false, true, 13.6F, 4.05F, 3.4F);
            case "juliusGownFall" -> CloakPanel.Cut.skirt(0.75F, true, false, true, 13.6F, 3.1F, 2.57F);
            case "luckTunicFall", "klausTunicFall", "salimTunicFall", "marxTunicFall", "mageTunicFall", "vanessaSkirtLining" -> CloakPanel.Cut.skirt(
               0.75F, true, false, false, 13.6F, 2.44F, 2.57F
            );
            case "vanessaHipSling" -> CloakPanel.Cut.skirt(0.75F, true, true, false, 13.6F, 2.56F, 2.86F);
            case "heathCoatBack" -> CloakPanel.Cut.skirt(1.5F, false, false, false, 13.6F, 2.44F, 2.57F);
            case "rillCoat", "lotusCoatBack" -> CloakPanel.Cut.travel(1.5F, false, true, false, false);
            case "kaiserCapeBack" -> CloakPanel.Cut.travel(1.5F, false, false, true, false);
            case "revchiCoatBack" -> CloakPanel.Cut.travel(1.5F, false, false, true, true);
            case "williamCoatBack" -> CloakPanel.Cut.travel(0.75F, true, false, true, false);
            case "williamMantleYoke" -> CloakPanel.Cut.travel(0.75F, true, false, false, false);
            case "nozelCapeBack" -> CloakPanel.Cut.travel(0.75F, true, false, true, true, 1.0F, 9.5F, 0, 0.0F, null, context.shapedEagleCape() ? 1 : 0);
            case "nozelFeatherYoke" -> CloakPanel.Cut.travel(1.5F, true, false, false, true);
            case "fuegoleonCoatBack", "dorothyCoatBack" -> CloakPanel.Cut.travel(1.5F, true, false, true, true);
            case "mimosaCoatBack", "klausCoatBack" -> CloakPanel.Cut.travel(1.5F, true, false, true, true, 1.0F, 9.5F, 0, 2.0F, null, 0);
            case "marsCoatBack" -> CloakPanel.Cut.travel(1.5F, true, false, true, true, 1.0F, 9.5F, 0, 0.0F, context.marsFacing(), 0);
            case "charlotteCoatBack" -> CloakPanel.Cut.travel(1.5F, true, false, true, true).on(sideOf(cube));
            case "cloakMantleRight", "cloakMantleLeft" -> CloakPanel.Cut.travel(1.5F, false, false, true, true).on(side);
            case "captainTrainRight", "captainTrainLeft" -> CloakPanel.Cut.travel(0.75F, true, false, true, false).on(side);
            case "captainMantleRight", "captainMantleLeft" -> CloakPanel.Cut.travel(0.75F, true, false, false, false).on(side);
            case "nozelTrainRight", "nozelTrainLeft" -> CloakPanel.Cut.travel(
               0.75F, true, false, true, true, 0.15F, 15.75F, side, 0.0F, null, context.shapedEagleCape() ? -1 : 0
            );
            case "nozelMantleRight", "nozelMantleLeft" -> CloakPanel.Cut.travel(1.5F, true, false, false, true).on(side);
            case "kaiserTrainRight", "kaiserTrainLeft" -> CloakPanel.Cut.travel(1.5F, false, false, true, false).on(side);
            case "peacockTrainRight", "peacockTrainLeft", "fuegoleonTrainRight", "fuegoleonTrainLeft" -> CloakPanel.Cut.travel(
               1.5F, true, false, true, true, 0.7F, 11.75F, side, 0.0F, null, 0
            );
            case "mimosaTrainRight", "mimosaTrainLeft", "klausTrainRight", "klausTrainLeft" -> CloakPanel.Cut.travel(
               1.5F, true, false, true, true, 0.7F, 11.75F, side, 2.0F, null, 0
            );
            case "marsTrainRight", "marsTrainLeft" -> CloakPanel.Cut.travel(1.5F, true, false, true, true, 0.33F, 11.75F, side, 0.0F, context.marsFacing(), 0);
            case "marxCapeBack", "marxCapeRight", "marxCapeLeft" -> CloakPanel.Cut.marxCape();
            case "heathHelperCloak" -> CloakPanel.Cut.helperCloak(0);
            case "heathHelperWeltRight" -> CloakPanel.Cut.helperCloak(1);
            case "heathHelperWeltLeft" -> CloakPanel.Cut.helperCloak(-1);
            case "klausShawlRight", "klausShawlLeft" -> CloakPanel.Cut.shawl(false, side);
            case "salimShawlRight", "salimShawlLeft" -> CloakPanel.Cut.shawl(true, side);
            case "lotusStrapRight", "lotusStrapLeft" -> CloakPanel.Cut.pendant(side);
            case "heathGrimoireMount" -> CloakPanel.Cut.bookMount();
            default -> null;
         };
      }
   }

   private static int sideOf(CloverGeoMesh.Cube cube) {
      double min = Double.POSITIVE_INFINITY;
      double max = Double.NEGATIVE_INFINITY;

      for (CloverGeoMesh.Quad face : cube.quads()) {
         for (int i = 0; i < 12; i += 3) {
            min = Math.min(min, face.pos()[i]);
            max = Math.max(max, face.pos()[i]);
         }
      }

      return max < -3.0 ? -1 : (min > 3.0 ? 1 : 0);
   }

   private CloakPanel(
      CloakPanel.Cut cut,
      List<CloverGeoMesh.Quad> faces,
      @Nullable CloakMotion.Fit fit,
      boolean flies,
      @Nullable CloakPanel.ShoulderCaps squadCaps,
      @Nullable List<CloverGeoMesh.Quad> sourceFaces
   ) {
      this.cut = cut;
      this.squadCaps = squadCaps;
      this.fit = fit;
      this.flies = flies;
      this.faces = faces;
      this.sourceFaces = sourceFaces;
      this.yoke = cut.mode == CloakPanel.Mode.SQUAD ? 13.75F : (cut.openFront ? 20.15F : (cut.openShoulders ? 20.4F : 23.25F));
      this.corners = new CloakPanel.Vertex[faces.size() * 4];
      this.cornerVert = new int[this.corners.length];
      this.cornerU = new float[this.corners.length];
      this.cornerV = new float[this.corners.length];
      Map<CloakPanel.Corner, Integer> distinct = new LinkedHashMap<>();
      List<CloakPanel.Vertex> unique = new ArrayList<>();
      int index = 0;

      for (CloverGeoMesh.Quad face : faces) {
         double[] fuv = face.uv();

         for (int i = 0; i < 4; i++) {
            CloakPanel.Corner key = new CloakPanel.Corner(
               face.pos()[3 * i],
               face.pos()[3 * i + 1],
               face.pos()[3 * i + 2],
               fuv[2 * i],
               fuv[2 * i + 1],
               face.normal(i, 0),
               face.normal(i, 1),
               face.normal(i, 2)
            );
            Integer existing = distinct.get(key);
            int vi;
            if (existing == null) {
               vi = unique.size();
               distinct.put(key, vi);
               unique.add(new CloakPanel.Vertex(key, cut, this.yoke));
            } else {
               vi = existing;
            }

            this.corners[index] = unique.get(vi);
            this.cornerVert[index] = vi;
            this.cornerU[index] = (float)fuv[2 * i];
            this.cornerV[index] = (float)fuv[2 * i + 1];
            index++;
         }
      }

      this.vertices = unique.toArray(CloakPanel.Vertex[]::new);
      this.restPos = new float[this.vertices.length * 3];
      this.paintedNorm = new float[this.vertices.length * 3];
      this.restSurf = new float[this.vertices.length * 3];
      this.surf = new float[this.vertices.length * 3];
      this.tmpPos = new float[this.vertices.length * 3];
      this.posed = new float[this.vertices.length * 6];
      this.activePosNorm = new float[this.vertices.length * 6];
      if (cut.nebraShape != 0) {
         this.shapeNebraCape(cut.nebraShape > 0);
         this.surfaces();

         for (int i = 0; i < this.vertices.length; i++) {
            CloakPanel.Vertex vertex = this.vertices[i];
            float sx = this.surf[3 * i];
            float sy = this.surf[3 * i + 1];
            float sz = this.surf[3 * i + 2];
            vertex.painted.set(sx, sy, sz);
            vertex.normal.set(sx, sy, sz);
            this.restSurf[3 * i] = sx;
            this.restSurf[3 * i + 1] = sy;
            this.restSurf[3 * i + 2] = sz;
            vertex.initWeights(cut, this.yoke);
         }
      } else {
         this.surfaces();
         System.arraycopy(this.surf, 0, this.restSurf, 0, this.surf.length);
      }

      int i = 0;

      for (int b = 0; i < this.vertices.length; b += 3) {
         CloakPanel.Vertex v = this.vertices[i];
         this.restPos[b] = v.rest.x;
         this.restPos[b + 1] = v.rest.y;
         this.restPos[b + 2] = v.rest.z;
         this.paintedNorm[b] = v.painted.x;
         this.paintedNorm[b + 1] = v.painted.y;
         this.paintedNorm[b + 2] = v.painted.z;
         i++;
      }

      this.packRest(this.activePosNorm);
      Map<Float, Integer> distinctY = new LinkedHashMap<>();
      this.vertexSkinSlot = new int[this.vertices.length];
      int skirtCount = 0;

      for (int ix = 0; ix < this.vertices.length; ix++) {
         CloakPanel.Vertex v = this.vertices[ix];
         this.vertexSkinSlot[ix] = distinctY.computeIfAbsent(v.skinY, ignored -> distinctY.size());
         if (cut.mode == CloakPanel.Mode.SKIRT && v.drop > 0.0F) {
            skirtCount++;
         }
      }

      this.skinHeights = new float[distinctY.size()];
      distinctY.forEach((y, slot) -> this.skinHeights[slot] = y);
      this.skinOffsets = new int[this.skinHeights.length];
      this.activeSkirt = new int[skirtCount];
      if (skirtCount > 0) {
         this.skirtData = new float[skirtCount * 12];
         int k = 0;

         for (int ixx = 0; ixx < this.vertices.length; ixx++) {
            CloakPanel.Vertex v = this.vertices[ixx];
            if (v.drop > 0.0F) {
               this.activeSkirt[k] = ixx;
               int d = k * 12;
               this.skirtData[d] = v.rest.x;
               this.skirtData[d + 1] = v.rest.z;
               this.skirtData[d + 2] = v.drop;
               this.skirtData[d + 3] = v.rear;
               this.skirtData[d + 4] = v.backRight;
               this.skirtData[d + 5] = v.backLeft;
               this.skirtData[d + 6] = v.skirtRight;
               this.skirtData[d + 7] = v.skirtCarry;
               this.skirtData[d + 8] = v.rearCoverRight;
               this.skirtData[d + 9] = v.rearCoverLeft;
               this.skirtData[d + 10] = v.frontCoverRight;
               this.skirtData[d + 11] = v.frontCoverLeft;
               k++;
            }
         }
      } else {
         this.skirtData = null;
      }
   }

   private void packRest(float[] out) {
      float[] rp = this.restPos;
      float[] pn = this.paintedNorm;
      int i = 0;
      int b = 0;

      for (int o = 0; i < this.vertices.length; o += 6) {
         out[o] = rp[b];
         out[o + 1] = rp[b + 1];
         out[o + 2] = rp[b + 2];
         out[o + 3] = pn[b];
         out[o + 4] = pn[b + 1];
         out[o + 5] = pn[b + 2];
         i++;
         b += 3;
      }
   }

   private void packVertices(float[] out) {
      int i = 0;

      for (int b = 0; i < this.vertices.length; b += 6) {
         CloakPanel.Vertex v = this.vertices[i];
         out[b] = v.position.x;
         out[b + 1] = v.position.y;
         out[b + 2] = v.position.z;
         out[b + 3] = v.normal.x;
         out[b + 4] = v.normal.y;
         out[b + 5] = v.normal.z;
         i++;
      }
   }

   private void shapeNebraCape(boolean back) {
      float[] sec = new float[4];

      for (CloakPanel.Vertex v : this.vertices) {
         float x = -v.rest.x;
         float y = 24.0F - v.rest.y;
         float z = v.rest.z;
         float height = back ? y : y - 0.125F;
         float t = clamp((19.0F - height) / 18.0F);
         float sleeveEase = Math.max(0.0F, 1.0F - t / 0.44F * (t / 0.44F));
         sleeveEase *= sleeveEase;
         float sleeveWidth = back ? clamp((Math.abs(x) - 3.68F) / 1.25F) : 1.0F;
         float xr = 7.85F + 2.69F * t;
         float zr = 1.33F + 4.82F * t + 0.46F * t * t + 0.55F * sleeveEase * sleeveWidth;
         float nx;
         float ny;
         float nz;
         if (back) {
            float u = x / 8.25F;
            float overlap = z - 2.55F;
            float fullness = 0.37F * (float)Math.sin(Math.PI * (u + 1.0F) * 2.0) * (float)Math.sin(Math.PI * u) * t;
            nx = u * xr;
            ny = y + 0.12F * t * t * Math.abs(u);
            nz = zr + fullness + overlap;
         } else {
            float side = Math.signum(x);
            float s = clamp((2.55F - z) / 8.0F);
            float xo = nebraByHeight(t, NEBRA_OUTER_X);
            float xf = nebraByHeight(t, NEBRA_LIP_X);
            float zf = nebraByHeight(t, NEBRA_LIP_Z);
            nebraSection(s, xr, zr, xo, xf, zf, nebraByHeight(t, NEBRA_CURL), sec);
            float thickness = Math.abs(x) - 8.25F;
            float sRim = Math.max(0.0F, (s - 0.45F) / 0.55F);
            float lift = 0.12F + 0.79F * sRim * sRim - 0.48F * (float)Math.sin(Math.PI * s);
            nx = side * (sec[0] + sec[2] * thickness);
            ny = height + lift * t * t * t;
            nz = sec[1] + sec[3] * thickness;
         }

         v.rest.set(-nx, 24.0F - ny, nz);
         v.position.set(v.rest);
      }
   }

   private static float nebraByHeight(float t, float[] values) {
      float p = clamp(t) * (values.length - 1);
      int i = Math.min(values.length - 2, (int)Math.floor(p));
      float u = p - i;
      float a = values[Math.max(0, i - 1)];
      float b = values[i];
      float c = values[i + 1];
      float d = values[Math.min(values.length - 1, i + 2)];
      return b + 0.5F * u * (c - a + u * (2.0F * a - 5.0F * b + 4.0F * c - d + u * (3.0F * (b - c) + d - a)));
   }

   private static void nebraSection(float s, float xr, float zr, float xo, float xf, float zf, float turn, float[] out) {
      boolean rear = s < 0.57F;
      float u = rear ? s / 0.57F : (s - 0.57F) / 0.43F;
      float v = 1.0F - u;
      float x0;
      float x1;
      float x2;
      float x3;
      float z0;
      float z1;
      float z2;
      float z3;
      if (rear) {
         x0 = xr - 0.18F;
         x1 = xr + 0.5F;
         x2 = xo;
         x3 = xo;
         z0 = zr - 0.04F;
         z1 = zr - 0.04F;
         z2 = zr + (zf - zr) * 0.29F;
         z3 = zr + (zf - zr) * 0.68F;
      } else {
         x0 = xo;
         x1 = xo;
         x2 = xf + 0.27F * (xo - xf);
         x3 = xf;
         z0 = zr + (zf - zr) * 0.68F;
         z1 = zf - 0.65F;
         z2 = zf - 0.4F;
         z3 = zf + turn;
      }

      float cx = v * v * v * x0 + 3.0F * v * v * u * x1 + 3.0F * v * u * u * x2 + u * u * u * x3;
      float cz = v * v * v * z0 + 3.0F * v * v * u * z1 + 3.0F * v * u * u * z2 + u * u * u * z3;
      float dx = v * v * (x1 - x0) + 2.0F * v * u * (x2 - x1) + u * u * (x3 - x2);
      float dz = v * v * (z1 - z0) + 2.0F * v * u * (z2 - z1) + u * u * (z3 - z2);
      float length = (float)Math.hypot(dx, dz);
      out[0] = cx;
      out[1] = cz;
      out[2] = -dz / length;
      out[3] = dx / length;
   }

   List<CloverGeoMesh.Quad> faces() {
      return this.faces;
   }

   void write(String bone, ComboOneMotion.Pose pose, Pose stack, VertexConsumer out, int light, int overlay, int color, @Nullable CharacterOutlineBounds bounds) {
      ComboOneModel.Shared shared = new ComboOneModel.Shared();
      shared.reset(stack);
      this.write(bone, ComboOneModel.boneId(bone), pose, stack, out, light, overlay, color, shared, bounds);
   }

   void write(
      String bone,
      int boneId,
      ComboOneMotion.Pose pose,
      Pose stack,
      VertexConsumer out,
      int light,
      int overlay,
      int color,
      ComboOneModel.Shared shared,
      @Nullable CharacterOutlineBounds bounds
   ) {
      int[] offsets = this.skinOffsets;
      float[] heights = this.skinHeights;

      for (int s = 0; s < heights.length; s++) {
         offsets[s] = shared.offset(pose, stack, bone, boneId, heights[s]);
      }

      float[] m = shared.matrices;
      float[] src = this.flying && this.flownPosNorm != null ? this.flownPosNorm : this.activePosNorm;
      float[] dst = this.posed;
      int[] slots = this.vertexSkinSlot;
      int i = 0;

      for (int b = 0; i < slots.length; b += 6) {
         int o = offsets[slots[i]];
         float x = -src[b];
         float y = 24.0F - src[b + 1];
         float z = src[b + 2];
         float nx = -src[b + 3];
         float ny = -src[b + 4];
         float nz = src[b + 5];
         dst[b] = m[o] * x + m[o + 3] * y + m[o + 6] * z + m[o + 9];
         dst[b + 1] = m[o + 1] * x + m[o + 4] * y + m[o + 7] * z + m[o + 10];
         dst[b + 2] = m[o + 2] * x + m[o + 5] * y + m[o + 8] * z + m[o + 11];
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

         dst[b + 3] = tx;
         dst[b + 4] = ty;
         dst[b + 5] = tz;
         i++;
      }

      if (bounds != null) {
         bounds.includePosed(dst);
      }

      int[] cv = this.cornerVert;
      float[] cu = this.cornerU;
      float[] cva = this.cornerV;
      if (!CharacterVertexStream.write(out, cv, dst, cu, cva, color, overlay, light)) {
         int ix = 0;

         for (int n = cv.length; ix < n; ix++) {
            int b = cv[ix] * 6;
            out.addVertex(dst[b], dst[b + 1], dst[b + 2], color, cu[ix], cva[ix], overlay, light, dst[b + 3], dst[b + 4], dst[b + 5]);
         }
      }
   }

   private static List<CloverGeoMesh.Quad> subdivide(List<CloverGeoMesh.Quad> source, double spacing) {
      List<CloverGeoMesh.Quad> result = new ArrayList<>();
      int[] du = new int[]{0, 1, 1, 0};
      int[] dv = new int[]{0, 0, 1, 1};

      for (CloverGeoMesh.Quad face : source) {
         int width = subdivisions(face.pos(), 1, spacing);
         int height = subdivisions(face.pos(), 3, spacing);

         for (int j = 0; j < height; j++) {
            for (int i = 0; i < width; i++) {
               double[] pos = new double[12];
               double[] uv = new double[8];

               for (int k = 0; k < 4; k++) {
                  double u = (double)(i + du[k]) / width;
                  double v = (double)(j + dv[k]) / height;
                  interpolate(face.pos(), 3, u, v, pos, k);
                  interpolate(face.uv(), 2, u, v, uv, k);
               }

               result.add(new CloverGeoMesh.Quad(pos, uv, face.normal(), face.face()));
            }
         }
      }

      return result;
   }

   private static int subdivisions(double[] pos, int end, double spacing) {
      double x = pos[3 * end] - pos[0];
      double y = pos[3 * end + 1] - pos[1];
      double z = pos[3 * end + 2] - pos[2];
      return Math.max(1, (int)Math.ceil(Math.sqrt(x * x + y * y + z * z) / spacing - 1.0E-5));
   }

   private static void interpolate(double[] source, int channels, double u, double v, double[] out, int k) {
      for (int n = 0; n < channels; n++) {
         double top = (1.0 - u) * source[n] + u * source[n + channels];
         double bottom = (1.0 - u) * source[n + 3 * channels] + u * source[n + 2 * channels];
         out[k * channels + n] = (1.0 - v) * top + v * bottom;
      }
   }

   float position(int face, int corner, int axis) {
      float[] src = this.flying && this.flownPosNorm != null ? this.flownPosNorm : this.activePosNorm;
      return src[this.cornerVert[face * 4 + corner] * 6 + axis];
   }

   float normal(int face, int corner, int axis) {
      float[] src = this.flying && this.flownPosNorm != null ? this.flownPosNorm : this.activePosNorm;
      return src[this.cornerVert[face * 4 + corner] * 6 + 3 + axis];
   }

   void fly(@Nullable double[] motion, CloakMotion.Fit hung) {
      this.flying = motion != null;
      if (motion != null && (this.flownStale || !Arrays.equals(this.flownPose, motion))) {
         System.arraycopy(motion, 0, this.flownPose, 0, this.flownPose.length);
         this.flownStale = false;
         if (this.knots == null) {
            this.knots = this.knots(hung);
         }

         if (this.flownPosNorm == null) {
            this.flownPosNorm = new float[this.vertices.length * 6];
         }

         System.arraycopy(this.activePosNorm, 0, this.flownPosNorm, 0, this.activePosNorm.length);
         this.swing.set(motion, hung.cloth());
         float[] src = this.activePosNorm;
         float[] dst = this.flownPosNorm;

         for (CloakPanel.Knot knot : this.knots) {
            int first = knot.indices[0] * 6;
            knot.point.deform(this.swing, -src[first], 24.0F - src[first + 1], src[first + 2]);
            float x = (float)(-this.swing.x);
            float y = (float)(24.0 - this.swing.y);
            float z = (float)this.swing.z;
            if (this.swing.angle == 0.0) {
               for (int vi : knot.indices) {
                  int b = vi * 6;
                  dst[b] = x;
                  dst[b + 1] = y;
                  dst[b + 2] = z;
               }
            } else {
               float sin = (float)this.swing.sin;
               float cos = (float)this.swing.cos;

               for (int vi : knot.indices) {
                  int b = vi * 6;
                  float ny = src[b + 4];
                  float nz = src[b + 5];
                  dst[b] = x;
                  dst[b + 1] = y;
                  dst[b + 2] = z;
                  dst[b + 3] = src[b + 3];
                  dst[b + 4] = ny * cos - nz * sin;
                  dst[b + 5] = nz * cos + ny * sin;
               }
            }
         }
      }
   }

   private CloakPanel.Knot[] knots(CloakMotion.Fit hung) {
      Map<Vector3f, List<Integer>> places = new LinkedHashMap<>();

      for (int i = 0; i < this.vertices.length; i++) {
         places.computeIfAbsent(this.vertices[i].rest, rest -> new ArrayList<>()).add(i);
      }

      List<CloakPanel.Knot> moving = new ArrayList<>();

      for (List<Integer> seam : places.values()) {
         CloakPanel.Vertex first = this.vertices[seam.getFirst()];
         CloakMotion.Point point = new CloakMotion.Point(first.x, first.y, first.rest.z, hung);
         if (point.moves) {
            int[] idx = new int[seam.size()];

            for (int i = 0; i < idx.length; i++) {
               idx[i] = seam.get(i);
            }

            moving.add(new CloakPanel.Knot(point, idx));
         }
      }

      return moving.toArray(CloakPanel.Knot[]::new);
   }

   private boolean tryCacheHit(float[] key, int capRev, @Nullable Matrix4f arm) {
      boolean needArm = arm != null;

      for (CloakPanel.PoseSlot slot : this.poseCache) {
         if (slot != null && slot.capRev == capRev && slot.hasArm == needArm && Arrays.equals(slot.key, key) && (!needArm || slot.arm.equals(arm))) {
            slot.lastUsed = ++this.poseClock;
            if (this.activeSlot != slot) {
               this.activeSlot = slot;
               this.activePosNorm = slot.posNorm;
               this.flownStale = true;
            }

            return true;
         }
      }

      return false;
   }

   private CloakPanel.PoseSlot allocateSlot(float[] key, int capRev, @Nullable Matrix4f arm) {
      CloakPanel.PoseSlot chosen = null;
      int oldest = Integer.MAX_VALUE;

      for (int i = 0; i < this.poseCache.length; i++) {
         CloakPanel.PoseSlot s = this.poseCache[i];
         if (s == null) {
            chosen = this.poseCache[i] = new CloakPanel.PoseSlot(this.vertices.length);
            break;
         }

         if (s.lastUsed < oldest) {
            oldest = s.lastUsed;
            chosen = s;
         }
      }

      System.arraycopy(key, 0, chosen.key, 0, key.length);
      chosen.capRev = capRev;
      chosen.hasArm = arm != null;
      if (arm != null) {
         chosen.arm.set(arm);
      }

      chosen.lastUsed = ++this.poseClock;
      this.activeSlot = chosen;
      this.activePosNorm = chosen.posNorm;
      this.flownStale = true;
      return chosen;
   }

   private void commitCache(float[] key, int capRev, @Nullable Matrix4f arm) {
      CloakPanel.PoseSlot chosen = this.allocateSlot(key, capRev, arm);
      this.packVertices(chosen.posNorm);
   }

   private void commitUpdatedNormals(float[] key, int capRev, @Nullable Matrix4f arm) {
      CloakPanel.PoseSlot chosen = this.allocateSlot(key, capRev, arm);
      this.surfaces();
      this.updateNormalsFromTmpPos(chosen.posNorm);
   }

   void pose(Matrix4f rightInBody, Matrix4f leftInBody, float rightArm, float leftArm, float rightRoll, float leftRoll, float rightLeg, float leftLeg) {
      this.pose(
         rightInBody,
         leftInBody,
         rightArm,
         leftArm,
         rightRoll,
         leftRoll,
         Math.max(0.0F, rightLeg),
         Math.max(0.0F, leftLeg),
         Math.min(0.0F, rightLeg),
         Math.min(0.0F, leftLeg)
      );
   }

   void pose(
      Matrix4f rightInBody,
      Matrix4f leftInBody,
      float rightArm,
      float leftArm,
      float rightRoll,
      float leftRoll,
      float rearRight,
      float rearLeft,
      float foreRight,
      float foreLeft
   ) {
      switch (this.cut.mode) {
         case TRAVEL:
         case SQUAD:
            this.bendTravel(rightInBody, leftInBody, rightArm, leftArm, rightRoll, leftRoll, rearRight, rearLeft, foreRight, foreLeft);
            break;
         case SKIRT:
            Arrays.fill(this.next, 0.0F);
            this.next[0] = rearRight;
            this.next[1] = rearLeft;
            this.next[2] = foreRight;
            this.next[3] = foreLeft;
            if (this.tryCacheHit(this.next, 0, null)) {
               return;
            }

            CloakPanel.PoseSlot slot = this.allocateSlot(this.next, 0, null);
            if (rearRight == 0.0F && rearLeft == 0.0F && foreRight == 0.0F && foreLeft == 0.0F) {
               this.packRest(slot.posNorm);
            } else {
               this.bendSkirtToTmpPos(rearRight, rearLeft, foreRight, foreLeft);
               this.surfacesFromTmpPos();
               this.updateNormalsFromTmpPos(slot.posNorm);
            }
            break;
         case MARX_CAPE:
            Arrays.fill(this.next, 0.0F);
            this.next[0] = rightArm;
            this.next[1] = leftArm;
            this.next[2] = rearRight;
            this.next[3] = rearLeft;
            if (this.tryCacheHit(this.next, 0, null)) {
               return;
            }

            this.bendMarxCape(rightArm, leftArm, rearRight, rearLeft);
            this.commitUpdatedNormals(this.next, 0, null);
            break;
         case HELPER_CLOAK:
            Arrays.fill(this.next, 0.0F);
            this.next[0] = rightArm;
            this.next[1] = leftArm;
            this.next[2] = rearRight;
            this.next[3] = rearLeft;
            this.next[4] = foreRight;
            this.next[5] = foreLeft;
            if (this.tryCacheHit(this.next, 0, null)) {
               return;
            }

            this.bendHelperCloak(rightArm, leftArm, rearRight, rearLeft, foreRight, foreLeft);
            this.commitUpdatedNormals(this.next, 0, null);
            break;
         case SHAWL:
            Matrix4f arm = this.cut.arm < 0 ? rightInBody : leftInBody;
            Arrays.fill(this.next, 0.0F);
            if (this.tryCacheHit(this.next, 0, arm)) {
               return;
            }

            this.bendShawl(arm);
            this.commitUpdatedNormals(this.next, 0, arm);
            break;
         case PENDANT:
            float angle = Math.max(0.0F, -(this.cut.arm < 0 ? foreRight : foreLeft));
            Arrays.fill(this.next, 0.0F);
            this.next[0] = angle;
            if (this.tryCacheHit(this.next, 0, null)) {
               return;
            }

            this.bendPendant(angle);
            this.surfaces();

            for (int i = 0; i < this.vertices.length; i++) {
               this.vertices[i].normal.set(this.surf[3 * i], this.surf[3 * i + 1], this.surf[3 * i + 2]);
            }

            this.commitCache(this.next, 0, null);
            break;
         case BOOK_MOUNT:
            float stride = Math.max(0.0F, Math.max(rearRight, rearLeft));
            Arrays.fill(this.next, 0.0F);
            this.next[0] = stride;
            if (this.tryCacheHit(this.next, 0, null)) {
               return;
            }

            this.bendBookMount(stride);
            this.commitCache(this.next, 0, null);
      }
   }

   private void bendTravel(
      Matrix4f rightInBody,
      Matrix4f leftInBody,
      float rightArm,
      float leftArm,
      float rightRoll,
      float leftRoll,
      float rearRight,
      float rearLeft,
      float foreRight,
      float foreLeft
   ) {
      float step = (float)Math.sin(Math.min(Math.PI / 2, (double)Math.max(0.0F, Math.max(rearLeft, rearRight))));
      boolean squad = this.cut.mode == CloakPanel.Mode.SQUAD;
      float heelCos = squad ? (float)Math.sqrt(Math.max(0.01F, 1.0F - step * step)) : 1.0F;
      boolean arms = this.cut.openShoulders || this.cut.openFront || this.cut.sleeveSocket != null;
      Arrays.fill(this.next, 0.0F);
      this.next[0] = step;
      this.next[1] = arms ? rightArm : 0.0F;
      this.next[2] = arms ? leftArm : 0.0F;
      this.next[3] = this.cut.openFront ? Math.max(0.0F, -foreRight) : 0.0F;
      this.next[4] = this.cut.openFront ? Math.max(0.0F, -foreLeft) : 0.0F;
      float roll = this.next[5] = this.cut.fittedCuffs ? (float)Math.min(0.125, Math.max(0.0, Math.max(Math.sin(rightRoll), -Math.sin(leftRoll)))) : 0.0F;
      Matrix4f arm = this.cut.arm < 0 ? rightInBody : leftInBody;
      int revision = -1;
      if (this.squadCaps != null) {
         this.squadCaps.right.update(rightInBody);
         this.squadCaps.left.update(leftInBody);
         revision = this.squadCaps.right.revision + this.squadCaps.left.revision;
      }

      Matrix4f armKey = this.cut.arm == 0 ? null : arm;
      if (!this.tryCacheHit(this.next, revision, armKey)) {
         this.right.set(this.next[1], this.next[3], roll);
         this.left.set(this.next[2], this.next[4], roll);

         for (CloakPanel.Vertex v : this.vertices) {
            Vector3f p = v.position.set(v.rest);
            if (v.carry > 0.0F) {
               arm.transformPosition(p).lerp(v.rest, 1.0F - v.carry);
            }

            float x = -p.x;
            float y = 24.0F - p.y;
            float z = p.z;
            CloakPanel.Limb limb = v.x > 0.0F ? this.right : this.left;
            if (v.socket != 0.0F) {
               y += v.socket * Math.max(0.0F, v.y + limb.sockRise - y);
            }

            x += v.cuff * roll;
            float clearance = v.sweep * step;
            if (squad && v.y < 14.0F && v.rear > 0.0F) {
               float heel = Math.min((3.1F + (12.0F - v.y) * step) / heelCos, 12.1F * step + 3.1F * heelCos);
               clearance = Math.max(clearance, Math.max(0.0F, heel - v.rest.z) * v.rear * (1.0F - smooth(Math.abs(v.x), 4.3F, 6.5F)));
            }

            float side = Math.signum(v.x);
            if (v.sleeve != 0.0F) {
               float glove = Math.min((3.45F + (22.0F - v.y) * limb.gloveSin) / limb.gloveCos, 10.45F * limb.gloveSin + 3.45F * limb.gloveCos);
               float contact = Math.max(0.0F, glove - (squad ? v.rest.z : 2.1F)) * v.sleeve * v.rear * limb.contact * smooth(v.y, 4.0F, 13.0F);
               clearance = Math.max(clearance, contact);
               x += side * v.edge * 1.5F * limb.carry;
               if (this.cut.shoulderLift != 0.0F) {
                  y += this.cut.shoulderLift * v.sleeve * v.rear * smooth(v.y, 15.0F, 20.0F) * limb.carry;
               }
            }

            if (this.squadCaps != null && v.rest.z > 2.3F) {
               CloakPanel.ShoulderEnvelope cap = v.x > 0.0F ? this.squadCaps.right : this.squadCaps.left;
               clearance = Math.max(clearance, cap.offset(v.x, v.y));
            }

            z += clearance;
            if (v.breast != 0.0F) {
               float face = (-2.53F - (y - 22.0F) * limb.sockSin) / limb.sockCos;
               float contact = z - Math.max(limb.sockFront, face) - v.facingDepth;
               float bend = contact >= 0.8F ? contact : Math.max(0.0F, contact + 0.8F) * Math.max(0.0F, contact + 0.8F) / 3.2F;
               z -= v.breast * bend * limb.sockContact;
            }

            if (this.cut.openFront && v.y < this.yoke) {
               float turn = limb.turn * v.opening;
               x += side * v.hinge * (1.0F - (float)Math.cos(turn));
               z -= v.hinge * (float)Math.sin(turn) + limb.pitch * v.opening * (20.0F - v.y);
               float down = (22.0F - y) * limb.cos + z * limb.sin;
               float depth = z * limb.cos - (22.0F - y) * limb.sin;
               float cuff = limb.ease * smooth(down, 4.0F, 7.0F) * (1.0F - smooth(down, 13.2F, 16.3F)) * (1.0F - smooth(Math.abs(depth), 2.7F, 5.2F));
               float underArm = 4.34F - 1.29F * smooth(y, 14.32F, 15.65F);
               x -= side * Math.max(0.0F, Math.abs(x) - underArm) * 0.85F * cuff;
            }

            p.set(-x, 24.0F - y, z);
         }

         this.commitUpdatedNormals(this.next, revision, armKey);
      }
   }

   private void bendSkirtToTmpPos(float rearRight, float rearLeft, float foreRight, float foreLeft) {
      float[] pos = this.tmpPos;
      System.arraycopy(this.restPos, 0, pos, 0, this.restPos.length);
      float[] sd = this.skirtData;
      if (sd != null) {
         float trailing = Math.max(rearRight, rearLeft);
         float contact = smooth(trailing, 0.0F, 0.2F);
         float sinLeg = (float)Math.sin(trailing);
         float cosLeg = Math.max(0.1F, (float)Math.cos(trailing));
         float advance = Math.max(-foreRight, -foreLeft);
         float lead = smooth(advance, 0.0F, 0.2F);
         float sinFront = (float)Math.sin(advance);
         float cosFront = Math.max(0.1F, (float)Math.cos(advance));
         float frontReach = this.cut.ankleLength ? 12.3F : 6.7F;
         boolean ankleLen = this.cut.ankleLength;
         boolean closedFront = this.cut.closedFront && advance > 0.0F;
         boolean rearRightDominant = rearRight >= rearLeft;
         boolean foreRightLeading = foreRight < foreLeft;
         float belt = this.cut.belt;
         float rearRadius = this.cut.rearRadius;
         float frontRadius = this.cut.frontRadius;
         float invCosLeg = 1.0F / cosLeg;
         float maxRearEdge = 11.7F * sinLeg + rearRadius * cosLeg;
         float invCosFront = 1.0F / cosFront;
         float maxFrontEdge = frontReach * sinFront + frontRadius * cosFront;
         int[] indices = this.activeSkirt;
         int k = 0;
         int d = 0;

         for (int n = indices.length; k < n; d += 12) {
            float restX = sd[d];
            float z = sd[d + 1];
            float drop = sd[d + 2];
            float rear = sd[d + 3];
            float back = Math.max(sd[d + 4] * rearRight, sd[d + 5] * rearLeft);
            float skirtRight = sd[d + 6];
            float front = ankleLen
               ? Math.min(foreRight * (0.28F + 0.72F * skirtRight), foreLeft * (1.0F - 0.72F * skirtRight))
               : skirtRight * foreRight + (1.0F - skirtRight) * foreLeft;
            float turn = 0.97F * rear * back + 0.72F * (1.0F - rear) * front;
            float skirtCarry = sd[d + 7];
            float y;
            float depth;
            if (turn == 0.0F) {
               y = belt - drop;
               depth = z;
            } else {
               float sinT;
               float cosT;
               if (turn >= (float) (-Math.PI / 2) && turn <= (float) (Math.PI / 2)) {
                  float t2 = turn * turn;
                  sinT = turn * (1.0F + t2 * (-0.16666667F + t2 * (0.008333334F + t2 * (-1.984127E-4F + t2 * (2.7557319E-6F - t2 * 2.5052108E-8F)))));
                  cosT = 1.0F + t2 * (-0.5F + t2 * (0.041666668F + t2 * (-0.0013888889F + t2 * (2.4801588E-5F - t2 * 2.755732E-7F))));
               } else {
                  sinT = (float)Math.sin(turn);
                  cosT = (float)Math.cos(turn);
               }

               y = belt - drop + skirtCarry * drop * (1.0F - cosT);
               depth = z + drop * sinT;
            }

            if (contact > 0.0F) {
               float rearEdge = Math.min((rearRadius - (y - 12.0F) * sinLeg) * invCosLeg, maxRearEdge);
               float cover = rearRightDominant ? sd[d + 8] : sd[d + 9];
               depth += contact * cover * Math.max(0.0F, rearEdge - depth);
            }

            if (closedFront) {
               float frontEdge = -Math.min((frontRadius - (y - 12.0F) * sinFront) * invCosFront, maxFrontEdge);
               float frontCover = foreRightLeading ? sd[d + 10] : sd[d + 11];
               depth += lead * frontCover * Math.min(0.0F, frontEdge - depth);
            }

            int p3 = indices[k] * 3;
            pos[p3] = restX;
            pos[p3 + 1] = 24.0F - y;
            pos[p3 + 2] = z + skirtCarry * (depth - z);
            k++;
         }
      }
   }

   private void bendMarxCape(float rightArm, float leftArm, float rearRight, float rearLeft) {
      float[] sin = new float[]{(float)Math.sin(rightArm), (float)Math.sin(leftArm), (float)Math.sin(rearRight), (float)Math.sin(rearLeft)};
      float[] cos = new float[]{(float)Math.cos(rightArm), (float)Math.cos(leftArm), (float)Math.cos(rearRight), (float)Math.cos(rearLeft)};
      float[] leadSin = new float[]{Math.max(0.0F, -sin[0]), Math.max(0.0F, -sin[1])};
      float[] leadCos = new float[]{(float)Math.cos(Math.min(0.0F, rightArm)), (float)Math.cos(Math.min(0.0F, leftArm))};
      float[] heel = new float[2];
      float[] push = new float[2];

      for (int j = 0; j < 2; j++) {
         heel[j] = 12.0F - 12.35F * cos[2 + j] + 2.65F * sin[2 + j];
         float restDepth = 3.04F + 0.254F * (22.72F - heel[j]);
         push[j] = Math.max(0.0F, 12.35F * sin[2 + j] + 2.65F * cos[2 + j] + 0.32F - restDepth);
      }

      for (CloakPanel.Vertex v : this.vertices) {
         int s = v.sideIndex;
         float armExtent = marxExtent(sin[s], cos[s], 22.0F, 10.25F, 2.66F, v.y);
         float elbow = v.marxArm * Math.max(0.0F, armExtent + 0.35F - v.marxBack);
         float calf0 = Math.max(
            0.0F, Math.max(marxExtent(sin[2], cos[2], 12.0F, 12.35F, 2.65F, v.y) + 0.32F - v.marxBack, push[0] * (1.0F - smooth(v.y, heel[0], 20.45F)))
         );
         float calf1 = Math.max(
            0.0F, Math.max(marxExtent(sin[3], cos[3], 12.0F, 12.35F, 2.65F, v.y) + 0.32F - v.marxBack, push[1] * (1.0F - smooth(v.y, heel[1], 20.45F)))
         );
         float ankle = Math.max(v.marxLegR * calf0, v.marxLegL * calf1);
         float lift = v.marxFore * Math.min(Math.max(0.0F, 21.64F - v.y), Math.max(0.0F, (22.0F - v.y) * (1.0F - leadCos[s]) - v.rest.z * leadSin[s]));
         float forward = v.marxFore * Math.max(0.0F, marxExtent(leadSin[s], leadCos[s], 22.0F, 10.25F, 2.61F, v.y + lift) + 0.32F + v.marxFront);
         float width = v.marxOutside * (0.64F * leadSin[s] + 0.11F * Math.abs(sin[s]));
         float nx = v.x + Math.signum(v.x) * width;
         float ny = v.y + lift;
         float nz = v.rest.z + v.marxRear * Math.max(elbow, ankle) - forward;
         v.position.set(-nx, 24.0F - ny, nz);
      }
   }

   private static float marxExtent(float sin, float cos, float joint, float length, float r, float y) {
      return sin <= 0.0F ? 0.0F : Math.min((r + (joint - y) * sin) / Math.max(0.18F, cos), length * sin + r * cos);
   }

   private void bendHelperCloak(float rightArm, float leftArm, float rearRight, float rearLeft, float foreRight, float foreLeft) {
      this.helperLimbs[0].set(rightArm);
      this.helperLimbs[1].set(leftArm);
      this.helperLimbs[2].set(rearRight);
      this.helperLimbs[3].set(rearLeft);
      this.helperLimbs[4].set(foreRight);
      this.helperLimbs[5].set(foreLeft);
      float turn = this.cut.weltSide != 0 ? 1.45F * smooth(-(this.cut.weltSide > 0 ? rightArm : leftArm), 0.13F, 0.56F) : 0.0F;
      float curl = (float)Math.sin(turn);
      float fold = 1.0F - (float)Math.cos(turn);

      for (CloakPanel.Vertex v : this.vertices) {
         CloakPanel.HelperLimb sleeve = this.helperLimbs[v.sideIndex];
         float rise = Math.max(0.0F, 2.3F * sleeve.cos + 2.6F * sleeve.sin - 2.3F);
         float liftedHem = Math.max(
            Math.max((1.0F - this.helperLimbs[2].cos) * v.helperRight * v.helperBack, (1.0F - this.helperLimbs[4].cos) * v.helperRight * v.helperFront),
            Math.max((1.0F - this.helperLimbs[3].cos) * v.helperLeft * v.helperBack, (1.0F - this.helperLimbs[5].cos) * v.helperLeft * v.helperFront)
         );
         float wristRise = sleeve.side < 0.0F ? (1.0F - sleeve.cos) * 8.25F * v.helperOpening : 0.0F;
         float y = v.y + v.helperArm * v.helperCrown * rise + 4.5F * v.helperHem * liftedHem + wristRise;
         float frontEase = 0.46F * sleeve.sin * v.helperArm * v.helperCrown;
         float backEase = frontEase;

         for (int j = 0; j < 6; j++) {
            CloakPanel.HelperLimb angle = this.helperLimbs[j];
            if (angle.side != 0.0F && (j >= 2 || j == v.sideIndex)) {
               boolean leg = j >= 2;
               float easing = !leg ? v.helperArm * smooth(v.y, 5.5F, 12.0F) : (j != 2 && j != 4 ? v.helperLeft : v.helperRight) * v.helperSkirt;
               float depth = leg ? angle.extent(12.0F, 12.5F, 3.05F, y) : angle.extent(22.0F, 10.35F, 2.7F, y);
               float edge = Math.max(0.0F, depth + 0.25F - (angle.side > 0.0F ? v.helperBackDepth : v.helperFrontDepth)) * easing;
               if (angle.side > 0.0F) {
                  backEase = Math.max(backEase, edge);
               } else {
                  frontEase = Math.max(frontEase, edge);
               }
            }
         }

         float x = v.x + Math.signum(v.x) * 0.65F * sleeve.sin * v.helperOuter * smooth(v.y, 6.0F, 12.0F);
         float lip = this.cut.weltSide != 0 ? Math.max(0.0F, 6.5F + 0.23F * (15.2F - v.y) - Math.abs(v.x)) : 0.0F;
         float nx = x + this.cut.weltSide * lip * fold;
         float nz = v.rest.z + v.helperBack * backEase - v.helperFront * frontEase + lip * curl;
         v.position.set(-nx, 24.0F - y, nz);
      }
   }

   private void bendShawl(Matrix4f arm) {
      boolean fitted = this.cut.fittedCuffs;

      for (CloakPanel.Vertex v : this.vertices) {
         Vector3f p = v.position.set(v.rest);
         if (v.shawlWeight > 0.0F) {
            arm.transformPosition(p).lerp(v.rest, 1.0F - v.shawlWeight);
            if (v.chestContact > 0.0F) {
               float inward = fitted && v.rest.z > 0.0F ? -1.0F : 1.0F;
               p.z = p.z - inward * Math.max(0.0F, inward * (p.z - v.rest.z)) * v.chestContact;
            }
         }
      }
   }

   private void bendPendant(float angle) {
      float sin = (float)Math.sin(angle);
      float cos = (float)Math.cos(angle);
      float seam = 13.82F;
      float seamDepth = -2.25F;
      float slope = 0.11009175F;
      float straightLength = (float)Math.hypot(1.0, slope);
      float approach = sin - slope * cos;
      float freeDrop = approach > 0.0F ? Math.max(0.0F, (sin * (seam - 12.0F) - cos * seamDepth - 2.4F) / approach) : Float.POSITIVE_INFINITY;

      for (CloakPanel.Vertex v : this.vertices) {
         float contact = Math.max(0.0F, seam - v.y - freeDrop);
         float ny = v.y + contact * (1.0F - straightLength * cos);
         float nz = v.rest.z + contact * (slope - straightLength * sin);
         v.position.set(v.rest.x, 24.0F - ny, nz);
      }
   }

   private void bendBookMount(float stride) {
      float angle = -0.05F - 0.82F * stride;
      float cos = (float)Math.cos(angle);
      float sin = (float)Math.sin(angle);

      for (CloakPanel.Vertex v : this.vertices) {
         float dy = v.y - 14.55F;
         float dz = v.rest.z - 2.35F;
         float ny = 14.55F + dy * cos - dz * sin;
         float nz = 2.35F + dy * sin + dz * cos;
         v.position.set(v.rest.x, 24.0F - ny, nz);
         float snY = -v.painted.y;
         float snZ = v.painted.z;
         float rnY = snY * cos - snZ * sin;
         float rnZ = snY * sin + snZ * cos;
         v.normal.set(v.painted.x, -rnY, rnZ);
      }
   }

   private void updateNormalsFromTmpPos(float[] outPosNorm) {
      float[] pos = this.tmpPos;
      float[] pn = this.paintedNorm;
      float[] rs = this.restSurf;
      float[] s = this.surf;
      int i = 0;
      int b = 0;
      int o = 0;

      for (int n = this.vertices.length; i < n; o += 6) {
         label22: {
            outPosNorm[o] = pos[b];
            outPosNorm[o + 1] = pos[b + 1];
            outPosNorm[o + 2] = pos[b + 2];
            float px = pn[b];
            float py = pn[b + 1];
            float pz = pn[b + 2];
            float rx = rs[b];
            float ry = rs[b + 1];
            float rz = rs[b + 2];
            float sx = s[b];
            float sy = s[b + 1];
            float sz = s[b + 2];
            if (rx * rx + ry * ry + rz * rz > 0.0F && sx * sx + sy * sy + sz * sz > 0.0F) {
               float dx = rx - sx;
               float dy = ry - sy;
               float dz = rz - sz;
               if (dx * dx + dy * dy + dz * dz > 1.0E-12F) {
                  float dot = rx * sx + ry * sy + rz * sz;
                  if (dot > -0.9999F) {
                     float qx = ry * sz - rz * sy;
                     float qy = rz * sx - rx * sz;
                     float qz = rx * sy - ry * sx;
                     float qw = 1.0F + dot;
                     float inv = 2.0F / (qx * qx + qy * qy + qz * qz + qw * qw);
                     float tx = inv * (qy * pz - qz * py);
                     float ty = inv * (qz * px - qx * pz);
                     float tz = inv * (qx * py - qy * px);
                     outPosNorm[o + 3] = px + qw * tx + (qy * tz - qz * ty);
                     outPosNorm[o + 4] = py + qw * ty + (qz * tx - qx * tz);
                     outPosNorm[o + 5] = pz + qw * tz + (qx * ty - qy * tx);
                  } else {
                     Vector3f tmp = this.vertices[i].normal.set(px, py, pz);
                     this.rotation.rotationTo(rx, ry, rz, sx, sy, sz).transform(tmp);
                     outPosNorm[o + 3] = tmp.x;
                     outPosNorm[o + 4] = tmp.y;
                     outPosNorm[o + 5] = tmp.z;
                  }
                  break label22;
               }
            }

            outPosNorm[o + 3] = px;
            outPosNorm[o + 4] = py;
            outPosNorm[o + 5] = pz;
         }

         i++;
         b += 3;
      }
   }

   private void updateNormals() {
      this.surfaces();
      float[] rs = this.restSurf;
      float[] s = this.surf;
      int i = 0;

      for (int b = 0; i < this.vertices.length; b += 3) {
         CloakPanel.Vertex v = this.vertices[i];
         v.normal.set(v.painted);
         float rx = rs[b];
         float ry = rs[b + 1];
         float rz = rs[b + 2];
         float sx = s[b];
         float sy = s[b + 1];
         float sz = s[b + 2];
         float rLen = rx * rx + ry * ry + rz * rz;
         float sLen = sx * sx + sy * sy + sz * sz;
         if (rLen > 0.0F && sLen > 0.0F) {
            float dx = rx - sx;
            float dy = ry - sy;
            float dz = rz - sz;
            if (dx * dx + dy * dy + dz * dz > 1.0E-12F) {
               this.rotation.rotationTo(rx, ry, rz, sx, sy, sz).transform(v.normal);
            }
         }

         i++;
      }
   }

   private void surfaces() {
      float[] pos = this.tmpPos;
      int i = 0;

      for (int b = 0; i < this.vertices.length; b += 3) {
         Vector3f p = this.vertices[i].position;
         pos[b] = p.x;
         pos[b + 1] = p.y;
         pos[b + 2] = p.z;
         i++;
      }

      this.surfacesFromTmpPos();
   }

   private void surfacesFromTmpPos() {
      float[] pos = this.tmpPos;
      float[] s = this.surf;
      Arrays.fill(s, 0.0F);
      int[] cv = this.cornerVert;
      int i = 0;

      for (int n = cv.length; i < n; i += 4) {
         int i0 = cv[i] * 3;
         int i1 = cv[i + 1] * 3;
         int i2 = cv[i + 2] * 3;
         int i3 = cv[i + 3] * 3;
         float ax = pos[i0];
         float ay = pos[i0 + 1];
         float az = pos[i0 + 2];
         float bx = pos[i1] - ax;
         float by = pos[i1 + 1] - ay;
         float bz = pos[i1 + 2] - az;
         float cx = pos[i2] - ax;
         float cy = pos[i2 + 1] - ay;
         float cz = pos[i2 + 2] - az;
         float nx = by * cz - bz * cy;
         float ny = bz * cx - bx * cz;
         float nz = bx * cy - by * cx;
         s[i0] += nx;
         s[i0 + 1] = s[i0 + 1] + ny;
         s[i0 + 2] = s[i0 + 2] + nz;
         s[i1] += nx;
         s[i1 + 1] = s[i1 + 1] + ny;
         s[i1 + 2] = s[i1 + 2] + nz;
         s[i2] += nx;
         s[i2 + 1] = s[i2 + 1] + ny;
         s[i2 + 2] = s[i2 + 2] + nz;
         float dx = pos[i3] - ax;
         float dy = pos[i3 + 1] - ay;
         float dz = pos[i3 + 2] - az;
         nx = cy * dz - cz * dy;
         ny = cz * dx - cx * dz;
         nz = cx * dy - cy * dx;
         s[i0] += nx;
         s[i0 + 1] = s[i0 + 1] + ny;
         s[i0 + 2] = s[i0 + 2] + nz;
         s[i2] += nx;
         s[i2 + 1] = s[i2 + 1] + ny;
         s[i2 + 2] = s[i2 + 2] + nz;
         s[i3] += nx;
         s[i3 + 1] = s[i3 + 1] + ny;
         s[i3 + 2] = s[i3 + 2] + nz;
      }

      for (int ix = 0; ix < s.length; ix += 3) {
         float sx = s[ix];
         float sy = s[ix + 1];
         float sz = s[ix + 2];
         float lenSq = sx * sx + sy * sy + sz * sz;
         if (lenSq > 0.0F) {
            float inv = (float)(1.0 / Math.sqrt(lenSq));
            s[ix] = sx * inv;
            s[ix + 1] = sy * inv;
            s[ix + 2] = sz * inv;
         }
      }
   }

   private static float clamp(float x) {
      return Math.max(0.0F, Math.min(1.0F, x));
   }

   private static float smooth(float x, float low, float high) {
      float t = clamp((x - low) / (high - low));
      return t * t * (3.0F - 2.0F * t);
   }

   record Context(boolean shapedEagleCape, @Nullable CloakPanel.Plane marsFacing, @Nullable CloakPanel.ShoulderCaps squadCaps) {
      static final CloakPanel.Context EMPTY = new CloakPanel.Context(false, null, null);

      static CloakPanel.Context of(List<CloverGeoMesh.Mesh> meshes) {
         boolean hasNebraDress = false;
         int nozelCapeCubes = 0;
         CloakPanel.Plane outfitMars = null;
         CloakPanel.Plane emblemMars = null;
         CloakPanel.ShoulderCaps squadCaps = null;

         for (CloverGeoMesh.Mesh mesh : meshes) {
            CloverGeoMesh.Cube rightCap = null;
            CloverGeoMesh.Cube leftCap = null;
            boolean decorated = false;

            for (CloverGeoMesh.Cube cube : mesh.cubes()) {
               String bone = cube.bone();
               if (CloakPanel.isDecoratedBack(bone)) {
                  decorated = true;
               } else if (rightCap == null && bone.equals("bipedRightArm")) {
                  rightCap = cube;
               } else if (leftCap == null && bone.equals("bipedLeftArm")) {
                  leftCap = cube;
               }

               if (bone.equals("nebraDressFall")) {
                  hasNebraDress = true;
               } else if (bone.equals("nozelCapeBack")) {
                  nozelCapeCubes++;
               } else if (bone.equals("marsTrainLeft")) {
                  CloakPanel.Plane plane = northPlane(cube);
                  if (plane != null) {
                     if (cube.quads().size() > 1 && outfitMars == null) {
                        outfitMars = plane;
                     } else if (cube.quads().size() == 1 && emblemMars == null) {
                        emblemMars = new CloakPanel.Plane(plane.nx, plane.ny, plane.nz, plane.constant + 0.04F);
                     }
                  }
               }
            }

            if (decorated && rightCap != null && leftCap != null) {
               squadCaps = new CloakPanel.ShoulderCaps(new CloakPanel.ShoulderEnvelope(rightCap), new CloakPanel.ShoulderEnvelope(leftCap));
            }
         }

         return new CloakPanel.Context(hasNebraDress && nozelCapeCubes == 1, outfitMars != null ? outfitMars : emblemMars, squadCaps);
      }

      @Nullable
      private static CloakPanel.Plane northPlane(CloverGeoMesh.Cube cube) {
         for (CloverGeoMesh.Quad quad : cube.quads()) {
            if (quad.face().equals("north")) {
               double[] p = quad.pos();
               Vector3f a = new Vector3f((float)(-p[0]), (float)(24.0 - p[1]), (float)p[2]);
               Vector3f b = new Vector3f((float)(-p[3]), (float)(24.0 - p[4]), (float)p[5]);
               Vector3f c = new Vector3f((float)(-p[6]), (float)(24.0 - p[7]), (float)p[8]);
               Vector3f n = c.sub(b, new Vector3f()).cross(a.sub(b, new Vector3f())).normalize();
               return new CloakPanel.Plane(n.x, n.y, n.z, -n.dot(a));
            }
         }

         return null;
      }
   }

   private record Corner(double x, double y, double z, double u, double v, double nx, double ny, double nz) {
   }

   private record Cut(
      CloakPanel.Mode mode,
      float spacing,
      boolean openShoulders,
      boolean openFront,
      boolean joinedHem,
      boolean fittedCuffs,
      float armFollow,
      float hemRelease,
      int arm,
      float shoulderLift,
      @Nullable CloakPanel.Plane sleeveSocket,
      boolean closedFront,
      boolean hipSling,
      boolean ankleLength,
      float belt,
      float frontRadius,
      float rearRadius,
      int weltSide,
      int nebraShape
   ) {
      static CloakPanel.Cut travel(
         float spacing,
         boolean openShoulders,
         boolean openFront,
         boolean joinedHem,
         boolean fittedCuffs,
         float armFollow,
         float hemRelease,
         int arm,
         float shoulderLift,
         @Nullable CloakPanel.Plane sleeveSocket,
         int nebraShape
      ) {
         return new CloakPanel.Cut(
            CloakPanel.Mode.TRAVEL,
            spacing,
            openShoulders,
            openFront,
            joinedHem,
            fittedCuffs,
            armFollow,
            hemRelease,
            arm,
            shoulderLift,
            sleeveSocket,
            false,
            false,
            false,
            0.0F,
            0.0F,
            0.0F,
            0,
            nebraShape
         );
      }

      static CloakPanel.Cut travel(float spacing, boolean openShoulders, boolean openFront, boolean joinedHem, boolean fittedCuffs) {
         return travel(spacing, openShoulders, openFront, joinedHem, fittedCuffs, 1.0F, 9.5F, 0, 0.0F, null, 0);
      }

      static CloakPanel.Cut squad(String bone) {
         return new CloakPanel.Cut(
            CloakPanel.Mode.SQUAD,
            CloakPanel.isDecoratedBack(bone) ? 0.75F : 1.5F,
            true,
            false,
            false,
            false,
            0.0F,
            0.0F,
            0,
            0.0F,
            null,
            false,
            false,
            false,
            0.0F,
            0.0F,
            0.0F,
            0,
            0
         );
      }

      CloakPanel.Cut on(int side) {
         return new CloakPanel.Cut(
            this.mode,
            this.spacing,
            this.openShoulders,
            this.openFront,
            this.joinedHem,
            this.fittedCuffs,
            this.armFollow,
            this.hemRelease,
            side,
            this.shoulderLift,
            this.sleeveSocket,
            this.closedFront,
            this.hipSling,
            this.ankleLength,
            this.belt,
            this.frontRadius,
            this.rearRadius,
            this.weltSide,
            this.nebraShape
         );
      }

      static CloakPanel.Cut skirt(float spacing, boolean closedFront, boolean hipSling, boolean ankleLength, float belt, float frontRadius, float rearRadius) {
         return new CloakPanel.Cut(
            CloakPanel.Mode.SKIRT,
            spacing,
            false,
            false,
            false,
            false,
            0.0F,
            0.0F,
            0,
            0.0F,
            null,
            closedFront,
            hipSling,
            ankleLength,
            belt,
            frontRadius,
            rearRadius,
            0,
            0
         );
      }

      static CloakPanel.Cut marxCape() {
         return new CloakPanel.Cut(
            CloakPanel.Mode.MARX_CAPE, 0.85F, false, false, false, false, 0.0F, 0.0F, 0, 0.0F, null, false, false, false, 0.0F, 0.0F, 0.0F, 0, 0
         );
      }

      static CloakPanel.Cut helperCloak(int weltSide) {
         return new CloakPanel.Cut(
            CloakPanel.Mode.HELPER_CLOAK, 1.0F, false, false, false, false, 0.0F, 0.0F, 0, 0.0F, null, false, false, false, 0.0F, 0.0F, 0.0F, weltSide, 0
         );
      }

      static CloakPanel.Cut shawl(boolean fitted, int side) {
         return new CloakPanel.Cut(
            CloakPanel.Mode.SHAWL, 0.35F, false, false, false, fitted, 0.0F, 0.0F, side, 0.0F, null, false, false, false, 0.0F, 0.0F, 0.0F, 0, 0
         );
      }

      static CloakPanel.Cut pendant(int side) {
         return new CloakPanel.Cut(
            CloakPanel.Mode.PENDANT, 0.4F, false, false, false, false, 0.0F, 0.0F, side, 0.0F, null, false, false, false, 0.0F, 0.0F, 0.0F, 0, 0
         );
      }

      static CloakPanel.Cut bookMount() {
         return new CloakPanel.Cut(
            CloakPanel.Mode.BOOK_MOUNT, 0.0F, false, false, false, false, 0.0F, 0.0F, 0, 0.0F, null, false, false, false, 0.0F, 0.0F, 0.0F, 0, 0
         );
      }
   }

   private static final class HelperLimb {
      float side;
      float sin;
      float cos;

      void set(float angle) {
         this.side = Math.signum(angle);
         this.sin = (float)Math.sin(Math.abs(angle));
         this.cos = Math.max(0.15F, (float)Math.cos(angle));
      }

      float extent(float joint, float length, float radius, float y) {
         return Math.min((radius + (joint - y) * this.sin) / this.cos, length * this.sin + radius * this.cos);
      }
   }

   private record Knot(CloakMotion.Point point, int[] indices) {
   }

   private static final class Limb {
      float gloveSin;
      float gloveCos;
      float contact;
      float carry;
      float turn;
      float pitch;
      float cos;
      float sin;
      float ease;
      float sockSin;
      float sockCos;
      float sockContact;
      float sockRise;
      float sockFront;

      void set(float armAngle, float lead, float roll) {
         float angle = Math.max(0.0F, Math.min(1.15F, armAngle));
         this.gloveSin = (float)Math.sin(angle);
         this.gloveCos = (float)Math.cos(angle);
         this.contact = CloakPanel.smooth(angle, 0.0F, 0.35F);
         this.carry = CloakPanel.smooth(angle, 0.0F, 0.72F);
         this.turn = Math.min(1.38F, lead * 2.2F);
         this.pitch = Math.min(0.12F, 0.6F * lead);
         this.cos = (float)Math.cos(armAngle);
         this.sin = (float)Math.sin(armAngle);
         this.ease = CloakPanel.smooth(Math.abs(armAngle), 0.05F, 0.4F);
         this.sockSin = this.sin;
         this.sockCos = this.cos;
         this.sockContact = CloakPanel.smooth(Math.abs(armAngle), 0.0F, 0.22F);
         this.sockRise = 2.31F * Math.abs(this.sin) - 2.15F * (1.0F - this.cos) + 3.35F * roll;
         this.sockFront = -2.53F * this.cos - Math.max(2.45F * this.sin, -3.8F * this.sin);
      }
   }

   private static enum Mode {
      TRAVEL,
      SQUAD,
      SKIRT,
      MARX_CAPE,
      HELPER_CLOAK,
      SHAWL,
      PENDANT,
      BOOK_MOUNT;
   }

   record Plane(float nx, float ny, float nz, float constant) {
      float distanceToPoint(float x, float y, float z) {
         return this.nx * x + this.ny * y + this.nz * z + this.constant;
      }
   }

   private static final class PoseSlot {
      final float[] key = new float[8];
      int capRev = Integer.MIN_VALUE;
      boolean hasArm;
      final Matrix4f arm = new Matrix4f();
      final float[] posNorm;
      int lastUsed;

      PoseSlot(int vertexCount) {
         this.posNorm = new float[vertexCount * 6];
      }
   }

   private record ShoulderCaps(CloakPanel.ShoulderEnvelope right, CloakPanel.ShoulderEnvelope left) {
   }

   private static final class ShoulderEnvelope {
      private final Vector3f[] rest;
      private final Vector3f[] posed;
      private final Vector3f[] normals;
      private final float[] constants;
      private final Vector3f center = new Vector3f();
      private final Vector3f side = new Vector3f();
      private final Matrix4f previous = new Matrix4f();
      private int revision;
      private float minX;
      private float maxX;

      ShoulderEnvelope(CloverGeoMesh.Cube cap) {
         this.rest = new Vector3f[cap.quads().size() * 4];
         this.posed = new Vector3f[this.rest.length];
         this.normals = new Vector3f[cap.quads().size()];
         this.constants = new float[this.normals.length];
         int index = 0;

         for (CloverGeoMesh.Quad face : cap.quads()) {
            this.normals[index / 4] = new Vector3f();

            for (int c = 0; c < 12; c += 3) {
               this.rest[index] = new Vector3f((float)face.pos()[c], (float)face.pos()[c + 1], (float)face.pos()[c + 2]);
               this.posed[index++] = new Vector3f();
            }
         }
      }

      void update(Matrix4f arm) {
         if (this.revision == 0 || !this.previous.equals(arm)) {
            this.previous.set(arm);
            this.revision++;
            this.minX = Float.POSITIVE_INFINITY;
            this.maxX = Float.NEGATIVE_INFINITY;
            this.center.zero();

            for (int i = 0; i < this.rest.length; i++) {
               Vector3f p = arm.transformPosition(this.rest[i], this.posed[i]);
               p.set(-p.x, 24.0F - p.y, p.z);
               this.minX = Math.min(this.minX, p.x);
               this.maxX = Math.max(this.maxX, p.x);
               this.center.add(p);
            }

            this.center.div(this.rest.length);

            for (int i = 0; i < this.normals.length; i++) {
               Vector3f a = this.posed[i * 4];
               Vector3f n = this.normals[i].set(this.posed[i * 4 + 1]).sub(a).cross(this.side.set(this.posed[i * 4 + 2]).sub(a)).normalize();
               float c = -n.dot(a);
               if (n.dot(this.center) + c > 0.0F) {
                  n.negate();
                  c = -c;
               }

               this.constants[i] = c;
            }
         }
      }

      float offset(float x, float y) {
         if (!(y < 10.0F) && !(y >= 28.0F) && !(x < this.minX - 1.25F) && !(x > this.maxX + 1.25F)) {
            float near = Float.NEGATIVE_INFINITY;
            float far = Float.POSITIVE_INFINITY;

            for (int i = 0; i < this.normals.length; i++) {
               Vector3f n = this.normals[i];
               float h = 0.38F - this.constants[i] - n.x * x - n.y * y;
               if (n.z > 1.0E-5F) {
                  far = Math.min(far, h / n.z);
               } else if (n.z < -1.0E-5F) {
                  near = Math.max(near, h / n.z);
               } else if (h < 0.0F) {
                  return 0.0F;
               }
            }

            if (far < near) {
               return 0.0F;
            } else {
               float weight = CloakPanel.smooth(far - near, 0.0F, 1.2F);
               return weight * Math.max(0.0F, far + 0.12F - (3.38F + 0.10510424F * (23.9F - y)));
            }
         } else {
            return 0.0F;
         }
      }
   }

   private static final class Vertex {
      final Vector3f rest;
      final Vector3f painted;
      final Vector3f position;
      final Vector3f normal;
      float x;
      float y;
      float skinY;
      float carry;
      float sweep;
      float opening;
      float hinge;
      float sleeve;
      float edge;
      float cuff;
      float rear;
      float socket;
      float breast;
      float facingDepth;
      float drop;
      float skirtRight;
      float backRight;
      float backLeft;
      float coverRight;
      float coverLeft;
      float skirtCarry;
      float rearCoverRight;
      float rearCoverLeft;
      float frontCoverRight;
      float frontCoverLeft;
      float shawlWeight;
      float chestContact;
      float marxBack;
      float marxRear;
      float marxArm;
      float marxFore;
      float marxOutside;
      float marxFront;
      float marxLegR;
      float marxLegL;
      float helperArm;
      float helperOuter;
      float helperFront;
      float helperBack;
      float helperCrown;
      float helperSkirt;
      float helperHem;
      float helperFrontDepth;
      float helperBackDepth;
      float helperOpening;
      float helperRight;
      float helperLeft;
      int sideIndex;

      Vertex(CloakPanel.Corner corner, CloakPanel.Cut cut, float yoke) {
         this.rest = new Vector3f((float)corner.x(), (float)corner.y(), (float)corner.z());
         this.painted = new Vector3f((float)corner.nx(), (float)corner.ny(), (float)corner.nz());
         this.position = new Vector3f(this.rest);
         this.normal = new Vector3f(this.painted);
         this.initWeights(cut, yoke);
      }

      void initWeights(CloakPanel.Cut cut, float yoke) {
         this.x = -this.rest.x;
         this.y = 24.0F - this.rest.y;
         float z = this.rest.z;
         float ax = Math.abs(this.x);
         this.skinY = this.y;
         switch (cut.mode) {
            case TRAVEL:
            case SQUAD:
               float fall = cut.openFront ? 8.9F : (cut.fittedCuffs ? 10.0F : 12.0F);
               this.rear = CloakPanel.smooth(z, -2.15F, 2.42F);
               float hemSweep = cut.joinedHem ? 1.0F - CloakPanel.smooth(this.y, 3.25F, cut.hemRelease) * (1.0F - this.rear) : this.rear;
               this.carry = cut.arm != 0
                  ? cut.armFollow * CloakPanel.smooth(ax, 3.3F, 5.7F) * CloakPanel.smooth(this.y, 9.4F, 15.1F) * (1.0F - this.rear)
                  : 0.0F;
               this.sweep = hemSweep * Math.min(1.0F, Math.max(0.0F, (yoke - this.y) / fall)) * 11.65F;
               this.opening = cut.openFront ? (1.0F - this.rear) * CloakPanel.smooth(20.0F - this.y, 0.0F, 4.9F) : 0.0F;
               this.hinge = cut.openFront ? Math.max(0.0F, 5.4F + 0.04F * (22.0F - this.y) - ax) : 0.0F;
               this.sleeve = cut.openShoulders ? CloakPanel.smooth(ax, 1.65F, 3.72F) : 0.0F;
               this.socket = cut.sleeveSocket != null ? CloakPanel.smooth(ax, 2.6F, 3.82F) * CloakPanel.smooth(this.y, 20.2F, 24.0F) : 0.0F;
               this.breast = cut.sleeveSocket != null
                  ? CloakPanel.smooth(ax, 2.85F, 3.8F) * CloakPanel.smooth(this.y, 15.3F, 19.15F) * (1.0F - CloakPanel.smooth(z, -1.65F, 1.6F))
                  : 0.0F;
               this.facingDepth = cut.sleeveSocket != null ? cut.sleeveSocket.distanceToPoint(this.x, this.y, z) / cut.sleeveSocket.nz : 0.0F;
               this.edge = cut.openShoulders && cut.mode != CloakPanel.Mode.SQUAD
                  ? CloakPanel.smooth(ax, 5.2F, 8.1F) * CloakPanel.smooth(this.y, 6.0F, 13.0F) * (1.0F - CloakPanel.smooth(this.y, 18.0F, 23.0F))
                  : 0.0F;
               this.cuff = cut.fittedCuffs
                  ? 8.0F
                     * Math.signum(this.x)
                     * CloakPanel.smooth(ax, 4.1F, 8.05F)
                     * CloakPanel.smooth(this.y, 4.0F, 11.0F)
                     * (1.0F - CloakPanel.smooth(this.y, 18.5F, 23.0F))
                  : 0.0F;
               break;
            case SKIRT:
               this.drop = cut.belt - this.y;
               this.rear = CloakPanel.smooth(z, -2.15F, 2.62F);
               this.skinY = this.y - Math.max(0.0F, this.y - 12.0F) * (1.0F - this.rear) * (1.0F - CloakPanel.smooth(this.y, cut.belt, cut.belt + 2.0F));
               this.skirtRight = CloakPanel.smooth(this.x, -3.4F, 3.4F);
               this.backRight = 0.44F + 0.56F * CloakPanel.smooth(this.x, -5.8F, -1.6F);
               this.backLeft = 0.44F + 0.56F * CloakPanel.smooth(-this.x, -5.8F, -1.6F);
               this.coverRight = CloakPanel.smooth(this.x, -2.65F, -0.55F);
               this.coverLeft = CloakPanel.smooth(-this.x, -2.65F, -0.55F);
               this.skirtCarry = cut.hipSling ? CloakPanel.smooth(Math.abs(z), 0.44F, 1.98F) : 1.0F;
               float rearDrop = this.rear * CloakPanel.smooth(this.drop, 0.0F, 0.75F);
               this.rearCoverRight = this.coverRight * rearDrop;
               this.rearCoverLeft = this.coverLeft * rearDrop;
               float frontBase = CloakPanel.smooth(-z, -0.4F, 1.72F) * CloakPanel.smooth(this.drop, 0.0F, 0.36F);
               this.frontCoverRight = CloakPanel.smooth(this.x, -2.0F, -0.65F) * frontBase;
               this.frontCoverLeft = CloakPanel.smooth(-this.x, -2.0F, -0.65F) * frontBase;
               break;
            case MARX_CAPE:
               float d = Math.max(0.0F, 22.72F - this.y);
               float radius = 1.0F + 0.023F * d;
               float across = (z - 0.184F * d) / radius;
               this.sideIndex = this.x > 0.0F ? 0 : 1;
               this.marxBack = 3.04F * radius + 0.184F * d - 0.42F * CloakPanel.smooth(ax, 6.1F, 8.4F);
               this.marxRear = CloakPanel.smooth(across, -1.13F, 1.81F);
               this.marxArm = CloakPanel.smooth(ax, 2.2F, 3.74F)
                  * (1.0F - CloakPanel.smooth(ax, 8.86F, 10.95F))
                  * (1.0F - CloakPanel.smooth(this.y, 21.92F, 22.7F));
               this.marxFore = (1.0F - CloakPanel.smooth(across, -2.2F, 1.3F))
                  * CloakPanel.smooth(this.y, 16.25F, 18.65F)
                  * (1.0F - CloakPanel.smooth(this.y, 22.15F, 22.78F));
               this.marxOutside = CloakPanel.smooth(ax / radius, 7.25F, 8.48F)
                  * (1.0F - CloakPanel.smooth(across, 0.1F, 2.65F))
                  * CloakPanel.smooth(this.y, 13.3F, 17.9F);
               this.marxFront = -2.76F * radius + 0.184F * d;
               this.marxLegR = 1.0F - CloakPanel.smooth(Math.abs(this.x - 2.0F), 2.1F, 5.32F);
               this.marxLegL = 1.0F - CloakPanel.smooth(Math.abs(this.x + 2.0F), 2.1F, 5.32F);
               break;
            case HELPER_CLOAK:
               this.sideIndex = this.x > 0.0F ? 0 : 1;
               this.helperArm = CloakPanel.smooth(ax, 2.35F, 3.65F);
               this.helperOuter = CloakPanel.smooth(ax, 4.2F, 8.2F);
               this.helperFront = CloakPanel.smooth(-z, -1.5F, 2.55F);
               this.helperBack = CloakPanel.smooth(z, -1.5F, 2.65F);
               this.helperCrown = CloakPanel.smooth(this.y, 17.5F, 23.7F);
               this.helperSkirt = 1.0F - CloakPanel.smooth(this.y, 13.5F, 19.0F);
               this.helperHem = 1.0F - CloakPanel.smooth(this.y, 1.5F, 14.0F);
               this.helperFrontDepth = 2.85F + Math.max(0.0F, 22.5F - this.y) * 0.077F;
               this.helperBackDepth = 3.08F + Math.max(0.0F, 22.5F - this.y) * 0.1F;
               this.helperOpening = CloakPanel.smooth(ax, 3.6F, 5.1F)
                  * (1.0F - CloakPanel.smooth(ax, 7.7F, 9.4F))
                  * CloakPanel.smooth(this.y, 8.5F, 11.6F)
                  * (1.0F - CloakPanel.smooth(this.y, 16.2F, 20.8F))
                  * CloakPanel.smooth(-z, 0.25F, 2.6F);
               this.helperRight = CloakPanel.smooth(this.x, -3.5F, -0.75F) * (1.0F - CloakPanel.smooth(this.x, 4.65F, 7.9F));
               this.helperLeft = CloakPanel.smooth(-this.x, -3.5F, -0.75F) * (1.0F - CloakPanel.smooth(-this.x, 4.65F, 7.9F));
               break;
            case SHAWL:
               boolean rightSide = cut.arm < 0;
               boolean fitted = cut.fittedCuffs;
               float outside = (rightSide ? 1 : -1) * this.x;
               this.shawlWeight = CloakPanel.smooth(outside, 2.15F, 3.9F);
               float depth = fitted ? -Math.abs(z) : z;
               float release = fitted ? CloakPanel.smooth(outside, 3.22F, 4.1F) : CloakPanel.smooth(outside, 4.13F, 6.02F);
               this.chestContact = (1.0F - release) * (1.0F - CloakPanel.smooth(depth, -2.35F, 0.05F));
            case PENDANT:
            case BOOK_MOUNT:
         }
      }
   }
}
