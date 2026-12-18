package com.blockclover.client.magic.book;

import com.geckolib.cache.model.BakedGeoModel;
import com.geckolib.cache.model.GeoBone;
import com.geckolib.cache.model.GeoQuad;
import com.geckolib.cache.model.GeoVertex;
import com.geckolib.cache.model.cuboid.CuboidGeoBone;
import com.geckolib.cache.model.cuboid.GeoCube;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.RenderPassInfo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

final class CeremonyBookSkin extends GeoBone {
   private static final float[] PAPER_CUTS = new float[]{0.0F, 0.66F, 0.75F, 0.83F, 0.89F, 0.94F, 0.975F, 1.0F};
   private static final float[] SPINE_CUTS = spineCuts();
   private static final float[] ENDS = new float[]{0.0F, 1.0F};
   private static final float LEAF_GAP = (float)Math.toRadians(2.0);
   private final GeoCube[] source;
   private final List<CeremonyBookSkin.Strip> strips = new ArrayList<>();
   private final boolean leather;
   private final boolean turning;
   private final boolean front;
   private final CeremonyBookSkin.LeafFan fan;
   private final int leafIndex;
   private final int spineLightFloor;
   private final float halfPaper;
   private final float halfDepth;
   private final float leatherWidth;
   private final float spineX;
   private float lastAngle = Float.NaN;
   private float lastYaw = Float.NaN;
   private final Vector3f vertex = new Vector3f();
   private final Vector3f normal = new Vector3f();
   private final Vector3f evenNormal = new Vector3f();

   static boolean exposed(float opening, float yaw, float[] previous, int count) {
      float inside = Math.signum(opening) * yaw;
      if (!(inside <= LEAF_GAP) && !(Math.abs(opening) - inside <= LEAF_GAP)) {
         for (int i = 0; i < count; i++) {
            if (Math.abs(previous[i] - yaw) < LEAF_GAP) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   static float leafHalfThickness(float halfPaper, float radius) {
      return Math.min(0.025F * halfPaper, 0.008F * Math.abs(radius));
   }

   static BakedGeoModel wrap(BakedGeoModel source, int boardLightFloor) {
      if (!source.isMissingno() && source.getBone("pages").orElse(null) instanceof CuboidGeoBone pages) {
         float[] var7 = bounds(pages.cubes);
         CeremonyBookSkin.LeafFan fan = new CeremonyBookSkin.LeafFan();
         GeoBone[] roots = new GeoBone[source.topLevelBones().length];

         for (int i = 0; i < roots.length; i++) {
            roots[i] = copy(source.topLevelBones()[i], null, var7[5], fan, boardLightFloor);
         }

         return new BakedGeoModel(roots, source.locators(), source.properties());
      } else {
         return source;
      }
   }

   static GeoCube[] cubesOf(GeoBone bone) {
      if (bone instanceof CeremonyBookSkin flex) {
         return flex.source;
      } else if (bone instanceof LitBookBoard board) {
         return board.cubes;
      } else {
         return bone instanceof CuboidGeoBone solid ? solid.cubes : null;
      }
   }

   private static GeoBone copy(GeoBone src, GeoBone parent, float halfPaper, CeremonyBookSkin.LeafFan fan, int boardLightFloor) {
      if (!(src instanceof CuboidGeoBone solid)) {
         throw new IllegalArgumentException("Unsupported ceremony bone " + src.name());
      } else {
         GeoBone[] children = new GeoBone[src.children().length];
         String name = src.name();
         GeoBone dst = (GeoBone)(!name.equals("spine") && !name.equals("pages") && !name.equals("pages_front") && !name.startsWith("page_flip_")
            ? (
               boardLightFloor <= 0 || !name.equals("cover_front") && !name.equals("cover_back")
                  ? new CuboidGeoBone(
                     parent,
                     name,
                     children,
                     solid.cubes,
                     src.locators(),
                     src.pivotX(),
                     src.pivotY(),
                     src.pivotZ(),
                     src.baseRotX(),
                     src.baseRotY(),
                     src.baseRotZ()
                  )
                  : new LitBookBoard(solid, parent, children, boardLightFloor)
            )
            : new CeremonyBookSkin(solid, parent, children, halfPaper, fan, boardLightFloor));

         for (int i = 0; i < children.length; i++) {
            children[i] = copy(src.children()[i], dst, halfPaper, fan, boardLightFloor);
         }

         return dst;
      }
   }

   private CeremonyBookSkin(CuboidGeoBone src, GeoBone parent, GeoBone[] children, float halfPaper, CeremonyBookSkin.LeafFan fan, int boardLightFloor) {
      super(parent, src.name(), children, src.locators(), src.pivotX(), src.pivotY(), src.pivotZ(), src.baseRotX(), src.baseRotY(), src.baseRotZ());
      this.source = src.cubes;
      this.leather = this.name.equals("spine");
      this.spineLightFloor = this.leather ? boardLightFloor : 0;
      this.turning = this.name.startsWith("page_flip_");
      this.fan = fan;
      this.leafIndex = this.turning ? Integer.parseInt(this.name.substring("page_flip_".length())) - 1 : -1;
      if (this.leafIndex >= 0 && this.leafIndex < fan.leaves.length) {
         fan.leaves[this.leafIndex] = this;
      }

      this.front = this.name.equals("pages_front");
      this.halfPaper = halfPaper;
      float[] b = bounds(this.source);
      this.spineX = b[0];
      this.leatherWidth = b[3] - b[0];
      this.halfDepth = b[5];
      float width = -b[0];
      float bendWidth = Math.min(0.34F * width, Math.max(0.16F * width, 1.25F * halfPaper));

      for (GeoCube cube : this.source) {
         for (GeoQuad face : cube.quads()) {
            if (face != null) {
               this.split(face);
            }
         }
      }

      if (!this.leather) {
         for (CeremonyBookSkin.Strip strip : this.strips) {
            for (int i = 0; i < 4; i++) {
               GeoVertex v = strip.rest[i];
               float u = Math.clamp(1.0F + v.posX() / bendWidth, 0.0F, 1.0F);
               float layer = this.turning ? 1.0F : Math.max(0.0F, 1.0F - Math.abs(v.posZ()) / halfPaper);
               strip.crease[i] = u * u * (3.0F - 2.0F * u) * layer;
            }
         }
      }
   }

   private static float[] bounds(GeoCube[] cubes) {
      float[] b = new float[]{
         Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY
      };

      for (GeoCube cube : cubes) {
         for (GeoQuad q : cube.quads()) {
            if (q != null) {
               for (GeoVertex v : q.vertices()) {
                  b[0] = Math.min(b[0], v.posX());
                  b[1] = Math.min(b[1], v.posY());
                  b[2] = Math.min(b[2], v.posZ());
                  b[3] = Math.max(b[3], v.posX());
                  b[4] = Math.max(b[4], v.posY());
                  b[5] = Math.max(b[5], v.posZ());
               }
            }
         }
      }

      return b;
   }

   private static float[] spineCuts() {
      float[] cuts = new float[25];

      for (int i = 0; i < cuts.length; i++) {
         cuts[i] = i / 24.0F;
      }

      return cuts;
   }

   private float axis(GeoVertex v) {
      return this.leather ? v.posZ() : v.posX();
   }

   private static GeoVertex lerp(GeoVertex a, GeoVertex b, float t) {
      return new GeoVertex(
         a.posX() + (b.posX() - a.posX()) * t,
         a.posY() + (b.posY() - a.posY()) * t,
         a.posZ() + (b.posZ() - a.posZ()) * t,
         a.texU() + (b.texU() - a.texU()) * t,
         a.texV() + (b.texV() - a.texV()) * t
      );
   }

   private void split(GeoQuad face) {
      GeoVertex[] v = face.vertices();
      boolean along = this.axis(v[0]) != this.axis(v[1]);
      float start = along ? this.axis(v[0]) : this.axis(v[1]);
      float end = along ? this.axis(v[1]) : this.axis(v[2]);
      float[] cuts = start == end ? ENDS : (this.leather ? SPINE_CUTS : PAPER_CUTS);
      float du = 0.0F;
      float dv = 0.0F;
      if (this.leather) {
         for (int j = 1; j < 4; j++) {
            float span = v[j].posZ() - v[0].posZ();
            if (span != 0.0F && v[j].posX() == v[0].posX() && v[j].posY() == v[0].posY()) {
               du = (v[j].texU() - v[0].texU()) / span;
               dv = (v[j].texV() - v[0].texV()) / span;
               break;
            }
         }
      }

      for (int k = 1; k < cuts.length; k++) {
         float a = start <= end ? cuts[k - 1] : 1.0F - cuts[cuts.length - k];
         float b = start <= end ? cuts[k] : 1.0F - cuts[cuts.length - k - 1];
         GeoVertex[] points = along
            ? new GeoVertex[]{lerp(v[0], v[1], a), lerp(v[0], v[1], b), lerp(v[3], v[2], b), lerp(v[3], v[2], a)}
            : new GeoVertex[]{lerp(v[0], v[3], a), lerp(v[1], v[2], a), lerp(v[1], v[2], b), lerp(v[0], v[3], b)};
         this.strips.add(new CeremonyBookSkin.Strip(points, face, du, dv));
      }
   }

   static void leather(float angle, float restZ, float across, float halfDepth, float width, float halfPaper, Vector3f result) {
      double c = Math.cos(-angle / 2.0F);
      double s = Math.sin(-angle / 2.0F);
      double shoulder = Math.max(0.0, c);
      double u = Math.abs(restZ / halfDepth) * 2.0F;
      double t = Math.copySign(u <= 1.0 ? shoulder * u : shoulder + (1.0 - shoulder) * (u - 1.0), (double)restZ);
      double distance = Math.abs(t);
      double side;
      double n;
      if (c >= 0.0 && distance <= c) {
         n = halfDepth * s;
         side = halfDepth * distance;
      } else {
         double start = c >= 0.0 ? 0.0 : halfDepth * c / s;
         double x = start - halfDepth * (distance - shoulder);
         n = c * x + s * halfDepth;
         side = -s * x + c * halfDepth;
      }

      double shut = Math.pow(shoulder, 4.0);
      double roll = (1.0 - distance * distance) * (1.0 - distance * distance);
      double crown = width * (shut + (1.0 - shut) * roll * 0.48);
      double lining = 0.0;
      if (c > 1.0E-7 && distance < c) {
         double radius = halfDepth * distance / c;
         double crease = 0.36 * halfPaper * Math.abs(s);
         lining = s * (halfDepth - radius) - crease * Math.max(0.0, 1.0 - radius / halfPaper);
      }

      n += across * crown - (1.0F - across) * lining;
      side *= Math.signum(t);
      result.set((float)(c * n - s * side), (float)(t * halfDepth - restZ), (float)(s * n + c * side));
   }

   private static float yaw(GeoBone bone) {
      return bone != null && bone.frameSnapshot != null ? bone.frameSnapshot.getRotY() : 0.0F;
   }

   boolean visibleAt(BakedGeoModel model) {
      return !this.turning
         || this.leafIndex >= 0
            && this.leafIndex < this.fan.leaves.length
            && this.fan.visible(this.leafIndex, yaw((GeoBone)model.getBone("cover_front").orElse(null)));
   }

   Vector3f auraCorner(BakedGeoModel model, Vector3f corner) {
      Vector3f point = new Vector3f(corner);
      if (!this.turning) {
         return point;
      } else {
         float pageYaw = yaw(this);
         float opening = yaw((GeoBone)model.getBone("cover_front").orElse(null));
         float depth = 0.36F * this.halfPaper * (float)Math.abs(Math.sin(opening / 2.0F));
         float atFold = Math.abs(corner.x) < 1.0E-5F ? depth : 0.0F;
         point.x = point.x + (float)(Math.sin(pageYaw) * corner.z + Math.cos(-opening / 2.0F + pageYaw) * atFold);
         point.z = point.z + (float)(-Math.cos(pageYaw) * corner.z + Math.sin(-opening / 2.0F + pageYaw) * atFold);
         return point;
      }
   }

   private void pose(float angle, float pageYaw) {
      if (angle != this.lastAngle || pageYaw != this.lastYaw) {
         this.lastAngle = angle;
         this.lastYaw = pageYaw;
         double half = -angle / 2.0F;
         double c = Math.cos(half);
         double s = Math.sin(half);
         double depth = 0.36 * this.halfPaper * Math.abs(s);
         double gx = c * depth;
         double gz = s * depth;
         float dx = (float)(Math.cos(pageYaw) * gx - Math.sin(pageYaw) * gz);
         float dz = (float)(Math.sin(pageYaw) * gx + Math.cos(pageYaw) * gz);
         float shut = (float)Math.pow(Math.max(0.0, c), 4.0);
         float leafSin = (float)Math.sin(pageYaw);
         float leafCos = (float)Math.cos(pageYaw);

         for (CeremonyBookSkin.Strip q : this.strips) {
            for (int i = 0; i < 4; i++) {
               GeoVertex v = q.rest[i];
               if (this.leather) {
                  leather(angle, v.posZ(), (v.posX() - this.spineX) / this.leatherWidth, this.halfDepth, this.leatherWidth, this.halfPaper, this.vertex);
                  q.position[3 * i] = this.vertex.x + this.spineX * shut;
                  q.position[3 * i + 2] = this.vertex.z;
                  q.uv[2 * i] = v.texU() + q.uSlope * this.vertex.y;
                  q.uv[2 * i + 1] = v.texV() + q.vSlope * this.vertex.y;
               } else {
                  q.position[3 * i] = v.posX() + dx * q.crease[i];
                  q.position[3 * i + 2] = v.posZ() + dz * q.crease[i];
                  if (this.turning) {
                     q.position[3 * i] = q.position[3 * i] + leafSin * v.posZ();
                     q.position[3 * i + 2] = q.position[3 * i + 2] + (-leafCos * v.posZ() + q.side * leafHalfThickness(this.halfPaper, v.posX()));
                  } else {
                     float layer = Math.max(0.0F, 1.0F - Math.abs(v.posZ()) / this.halfPaper);
                     q.position[3 * i + 2] = q.position[3 * i + 2] + (this.front ? -1 : 1) * 0.04F * this.halfPaper * (layer - q.crease[i]);
                  }
               }
            }

            q.faceNormal();
            q.normal.mul(q.winding);
         }
      }
   }

   public <R extends GeoRenderState> void render(RenderPassInfo<R> info, PoseStack stack, VertexConsumer writer, int light, int overlay, int color) {
      if ((this.frameSnapshot == null || !this.frameSnapshot.isHidden()) && this.visibleAt(info.model())) {
         float angle = yaw((GeoBone)info.model().getBone("cover_front").orElse(null));
         this.pose(angle, this.turning ? yaw(this) : (this.front ? angle : 0.0F));
         Pose matrix = stack.last();
         boolean even = this.turning && Math.abs(angle) > 1.0E-4F && info.renderState().hasGeckolibData(CloverBookUnlockPage.VIEW);
         if (even) {
            double b = -Math.PI * yaw(this) / Math.abs(angle);
            this.evenNormal.set((float)(-Math.sin(b)), 0.0F, (float)(-Math.cos(b)));
         }

         int spineLight = this.spineLightFloor > 0 ? LitBookBoard.packedLight(light, this.spineLightFloor) : light;

         for (CeremonyBookSkin.Strip q : this.strips) {
            boolean litSpine = this.spineLightFloor > 0 && q.outerSpineFace;
            if (litSpine) {
               this.normal.set(0.0F, 1.0F, 0.0F);
            } else {
               matrix.normal().transform(even ? this.evenNormal : q.normal, this.normal);
            }

            for (int i = 0; i < 4; i++) {
               float[] p = q.position;
               matrix.pose().transformPosition(p[i * 3], p[i * 3 + 1], p[i * 3 + 2], this.vertex);
               writer.addVertex(
                  this.vertex.x,
                  this.vertex.y,
                  this.vertex.z,
                  color,
                  q.uv[i * 2],
                  q.uv[i * 2 + 1],
                  overlay,
                  litSpine ? spineLight : light,
                  this.normal.x,
                  this.normal.y,
                  this.normal.z
               );
            }
         }
      }
   }

   private static final class LeafFan {
      final CeremonyBookSkin[] leaves = new CeremonyBookSkin[8];
      final float[] angles = new float[8];
      final float[] shown = new float[8];
      float lastCover = Float.NaN;
      int visible;

      boolean visible(int index, float cover) {
         boolean changed = cover != this.lastCover;

         for (int i = 0; i < this.leaves.length; i++) {
            float angle = CeremonyBookSkin.yaw(this.leaves[i]);
            if (angle != this.angles[i]) {
               changed = true;
            }

            this.angles[i] = angle;
         }

         if (changed) {
            this.lastCover = cover;
            this.visible = 0;
            int count = 0;

            for (int i = 0; i < this.leaves.length; i++) {
               if (this.leaves[i] != null && CeremonyBookSkin.exposed(cover, this.angles[i], this.shown, count)) {
                  this.shown[count++] = this.angles[i];
                  this.visible |= 1 << i;
               }
            }
         }

         return (this.visible & 1 << index) != 0;
      }
   }

   private static final class Strip {
      final GeoVertex[] rest;
      final float[] position = new float[12];
      final float[] uv = new float[8];
      final float[] crease = new float[4];
      final Vector3f normal = new Vector3f();
      final float uSlope;
      final float vSlope;
      final float winding;
      final float side;
      final boolean outerSpineFace;

      Strip(GeoVertex[] rest, GeoQuad face, float du, float dv) {
         this.rest = rest;
         this.outerSpineFace = face.direction() == Direction.EAST;
         this.uSlope = du;
         this.vSlope = dv;
         this.side = Math.signum(face.normalZ());

         for (int i = 0; i < 4; i++) {
            GeoVertex v = rest[i];
            this.position[i * 3] = v.posX();
            this.position[i * 3 + 1] = v.posY();
            this.position[i * 3 + 2] = v.posZ();
            this.uv[i * 2] = v.texU();
            this.uv[i * 2 + 1] = v.texV();
         }

         this.faceNormal();
         this.winding = this.normal.dot(face.normalX(), face.normalY(), face.normalZ()) < 0.0F ? -1.0F : 1.0F;
      }

      void faceNormal() {
         float[] p = this.position;
         float x = p[3] - p[0];
         float y = p[4] - p[1];
         float z = p[5] - p[2];
         float a = p[9] - p[0];
         float b = p[10] - p[1];
         float c = p[11] - p[2];
         this.normal.set(y * c - z * b, z * a - x * c, x * b - y * a);
         if (this.normal.lengthSquared() > 0.0F) {
            this.normal.normalize();
         }
      }
   }
}
