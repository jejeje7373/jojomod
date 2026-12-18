package com.blockclover.client.character;

import com.blockclover.appearance.CharacterTexturePacking;
import com.blockclover.appearance.CloverArmorFit;
import com.blockclover.appearance.CloverGeoMesh;
import com.blockclover.appearance.CloverLookComposer;
import com.blockclover.client.appearance.AppearanceTextures;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.Map.Entry;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.ModelPart.Cube;
import net.minecraft.client.model.geom.ModelPart.Polygon;
import net.minecraft.client.model.geom.ModelPart.Vertex;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.Direction;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

final class CharacterModels {
   private static final Map<String, List<String>> TREE = Map.of(
      "root",
      List.of("head", "body", "right_arm", "left_arm", "right_leg", "left_leg"),
      "head",
      List.of("hat"),
      "body",
      List.of("jacket"),
      "right_arm",
      List.of("right_sleeve"),
      "left_arm",
      List.of("left_sleeve"),
      "right_leg",
      List.of("right_pants"),
      "left_leg",
      List.of("left_pants")
   );
   private static final Map<String, PlayerModel> MODELS = new HashMap<>();
   private static final Map<String, CharacterModels.PackedModels> PACKED = new HashMap<>();
   private static final Map<PlayerModel, ComboOneModel> COMBO_MODELS = new WeakHashMap<>();
   private static final Map<PlayerModel, Map<Integer, ComboOneModel>> SKIN_MODELS = new WeakHashMap<>();
   private static final Map<PlayerModel, Map<Integer, ComboOneModel>> TUCKED_MODELS = new WeakHashMap<>();
   private static final int BODY = 1;
   private static final int HAT = 2;
   private static final int JACKET = 4;
   private static final int LEFT_SLEEVE = 8;
   private static final int RIGHT_SLEEVE = 16;
   private static final int LEFT_PANTS = 32;
   private static final int RIGHT_PANTS = 64;
   private static final int ALL_PARTS = 127;

   private CharacterModels() {
   }

   static PlayerModel get(String variant, String geoPath) throws IOException {
      String key = variant + "/" + geoPath;
      PlayerModel model = MODELS.get(key);
      if (model == null) {
         model = bake(CloverGeoMesh.build(AppearanceTextures.readJson(variant, geoPath)));
         MODELS.put(key, model);
      }

      return model;
   }

   static CharacterModels.PackedModels packed(String variant, List<CloverLookComposer.Texture> textures) throws IOException {
      StringBuilder keyBuilder = new StringBuilder(variant);

      for (CloverLookComposer.Texture texture : textures) {
         keyBuilder.append('|').append(texture.geo()).append('@').append(texture.width()).append('x').append(texture.height());
      }

      String key = keyBuilder.toString();
      CharacterModels.PackedModels cached = PACKED.get(key);
      if (cached != null) {
         return cached;
      } else {
         List<CloverGeoMesh.Mesh> meshes = new ArrayList<>();

         for (CloverLookComposer.Texture texture : textures) {
            meshes.add(CloverGeoMesh.build(AppearanceTextures.readJson(variant, texture.geo())));
         }

         CharacterTexturePacking.Page page = CharacterTexturePacking.layout(meshes, textures);
         List<CloverGeoMesh.Mesh> remapped = new ArrayList<>();
         List<PlayerModel> layers = new ArrayList<>();

         for (int i = 0; i < meshes.size(); i++) {
            CloverGeoMesh.Mesh mesh = page.remap(i, meshes.get(i));
            remapped.add(mesh);
            layers.add(bake(mesh));
         }

         CharacterModels.PackedModels models = new CharacterModels.PackedModels(page, bake(remapped), List.copyOf(layers));
         PACKED.put(key, models);
         return models;
      }
   }

   static List<ModelPart> bonePath(PlayerModel model, String part) {
      if (part.equals("root")) {
         return List.of(model.root());
      } else {
         for (Entry<String, List<String>> entry : TREE.entrySet()) {
            if (entry.getValue().contains(part)) {
               List<ModelPart> path = new ArrayList<>(bonePath(model, entry.getKey()));
               path.add(path.getLast().getChild(part));
               return List.copyOf(path);
            }
         }

         throw new IllegalArgumentException("unknown player model part " + part);
      }
   }

   static void clear() {
      MODELS.clear();
      PACKED.clear();
      COMBO_MODELS.clear();
      SKIN_MODELS.clear();
      TUCKED_MODELS.clear();
   }

   static ComboOneModel combo(PlayerModel model) {
      return COMBO_MODELS.computeIfAbsent(model, source -> comboGeometry(source, 127));
   }

   static ComboOneModel armored(PlayerModel model) {
      return tucked(model, 1);
   }

   static ComboOneModel tucked(PlayerModel model, int fitMask) {
      return fitMask == 0
         ? combo(model)
         : TUCKED_MODELS.computeIfAbsent(model, ignored -> new HashMap<>()).computeIfAbsent(fitMask, key -> comboGeometry(model, 127, key));
   }

   static ComboOneModel skin(PlayerModel model, AvatarRenderState state) {
      int mask = state.showHat ? 2 : 0;
      if (!state.isSpectator) {
         mask |= 1
            | (state.showJacket ? 4 : 0)
            | (state.showLeftSleeve ? 8 : 0)
            | (state.showRightSleeve ? 16 : 0)
            | (state.showLeftPants ? 32 : 0)
            | (state.showRightPants ? 64 : 0);
      }

      return skin(model, mask);
   }

   static ComboOneModel skin(PlayerModel model, boolean rightSleeve, boolean leftSleeve) {
      return skin(model, 127 & ~(rightSleeve ? 0 : 16) & ~(leftSleeve ? 0 : 8));
   }

   private static ComboOneModel skin(PlayerModel model, int mask) {
      return mask == 127
         ? combo(model)
         : SKIN_MODELS.computeIfAbsent(model, ignored -> new HashMap<>()).computeIfAbsent(mask, key -> comboGeometry(model, key));
   }

   private static boolean included(String part, int mask) {
      int bit = switch (part) {
         case "head", "root" -> 0;
         case "hat" -> 2;
         case "jacket" -> 4;
         case "left_sleeve" -> 8;
         case "right_sleeve" -> 16;
         case "left_pants" -> 32;
         case "right_pants" -> 64;
         default -> 1;
      };
      return bit == 0 || (mask & bit) != 0;
   }

   private static ComboOneModel comboGeometry(PlayerModel model, int mask) {
      return comboGeometry(model, mask, 0);
   }

   private static ComboOneModel comboGeometry(PlayerModel model, int mask, int fitMask) {
      boolean fullArmor = (fitMask & 1) != 0;
      Map<String, Vector3f> pivots = new HashMap<>();
      List<CloverGeoMesh.Cube> cubes = new ArrayList<>();
      List<ComboOneModel.Cloth> cloth = new ArrayList<>();
      model.root().visit(new PoseStack(), (ignored, path, i, cube) -> {
         String name = path.isEmpty() ? "root" : path.substring(path.lastIndexOf(47) + 1);
         if (mask == 127 || included(name, mask)) {
            if (cube instanceof CharacterModels.PolygonCube poly) {
               if (poly.panel != null) {
                  cloth.add(new ComboOneModel.Cloth(ComboOneModel.bone(name), poly.panel));
               } else {
                  cubes.add(new CloverGeoMesh.Cube(name, name, poly.faces));
               }
            } else {
               Vector3f pivot = pivots.computeIfAbsent(name, part -> {
                  Vector3f offset = new Vector3f();

                  for (ModelPart bone : bonePath(model, part)) {
                     PartPose rest = bone.getInitialPose();
                     offset.add(rest.x(), rest.y(), rest.z());
                  }

                  return offset;
               });
               List<CloverGeoMesh.Quad> faces = new ArrayList<>();

               for (Polygon polygon : cube.polygons) {
                  double[] xyz = new double[12];
                  double[] uv = new double[8];

                  for (int k = 0; k < 4; k++) {
                     Vertex v = polygon.vertices()[k];
                     xyz[3 * k] = v.x() + pivot.x;
                     xyz[3 * k + 1] = v.y() + pivot.y;
                     xyz[3 * k + 2] = v.z() + pivot.z;
                     uv[2 * k] = v.u();
                     uv[2 * k + 1] = v.v();
                  }

                  Vector3fc n = polygon.normal();
                  faces.add(new CloverGeoMesh.Quad(xyz, uv, new double[]{n.x(), n.y(), n.z()}, "cube"));
               }

               cubes.add(new CloverGeoMesh.Cube(name, name, faces));
            }
         }
      });
      if (fitMask != 0) {
         cubes.replaceAll(c -> tucked(c, fitMask));
      }

      ComboOneModel articulated = new ComboOneModel(List.of(new CloverGeoMesh.Mesh(1, 1, cubes)), fullArmor);
      if (!fullArmor && model instanceof CloakModel cloak && !cloth.isEmpty()) {
         articulated.cloth(cloak, cloth);
      }

      return articulated;
   }

   private static CloverGeoMesh.Cube tucked(CloverGeoMesh.Cube cube, int fitMask) {
      String bone = ComboOneModel.bone(cube.part());
      if (!CloverArmorFit.fitsMask(bone, fitMask)) {
         return cube;
      } else {
         List<CloverGeoMesh.Quad> faces = new ArrayList<>(cube.quads().size());

         for (CloverGeoMesh.Quad quad : cube.quads()) {
            double[] pos = (double[])quad.pos().clone();

            for (int i = 0; i < pos.length; i += 3) {
               double[] scene = CloverArmorFit.tuckMask(bone, new double[]{-pos[i], 24.0 - pos[i + 1], pos[i + 2]}, fitMask);
               pos[i] = -scene[0];
               pos[i + 1] = 24.0 - scene[1];
               pos[i + 2] = scene[2];
            }

            faces.add(new CloverGeoMesh.Quad(pos, quad.uv(), quad.normal(), quad.face()));
         }

         return new CloverGeoMesh.Cube(cube.bone(), cube.part(), faces);
      }
   }

   static int size() {
      return MODELS.size() + PACKED.size() * 4;
   }

   static PlayerModel bake(CloverGeoMesh.Mesh mesh) {
      return bake(List.of(mesh));
   }

   static PlayerModel bake(List<CloverGeoMesh.Mesh> meshes) {
      ModelPart vanilla = LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, false), 64, 64).bakeRoot();
      List<CloakPanel> panels = new ArrayList<>();
      CloakPanel.Context context = CloakPanel.Context.of(meshes);
      ModelPart root = copy(vanilla, "root", meshes, panels, context, 0.0F, 0.0F, 0.0F);
      PlayerModel model = (PlayerModel)(panels.isEmpty() ? new PlayerModel(root, false) : new CloakModel(root, panels));
      CharacterHeadBounds.bake(model, meshes);
      return model;
   }

   private static ModelPart copy(
      ModelPart template, String name, List<CloverGeoMesh.Mesh> meshes, List<CloakPanel> panels, CloakPanel.Context context, float ox, float oy, float oz
   ) {
      PartPose pose = template.getInitialPose();
      float x = ox + pose.x();
      float y = oy + pose.y();
      float z = oz + pose.z();
      List<Cube> cubes = new ArrayList<>();

      for (CloverGeoMesh.Mesh mesh : meshes) {
         for (CloverGeoMesh.Cube cube : mesh.part(name)) {
            List<CloverGeoMesh.Quad> quads = cube.quads();
            if (!quads.isEmpty()) {
               CloakPanel panel = CloakPanel.bind(cube, context);
               if (panel != null) {
                  panels.add(panel);
                  cubes.add(new CharacterModels.PolygonCube(panel.faces(), x, y, z, panel));
               } else if (cube.bone().equals("luckBookDrape")) {
                  cubes.add(new CharacterModels.PolygonCube(CloakPanel.fitCapeOverBook(cube), x, y, z, null));
               } else if (quads.getFirst().face().equals("poly_mesh")) {
                  cubes.add(new CharacterModels.PolygonCube(quads, x, y, z, null));
               } else {
                  cubes.add(new CharacterModels.GeoCube(quads, x, y, z));
               }
            }
         }
      }

      Map<String, ModelPart> children = new LinkedHashMap<>();

      for (String child : TREE.getOrDefault(name, List.of())) {
         children.put(child, copy(template.getChild(child), child, meshes, panels, context, x, y, z));
      }

      ModelPart part = new ModelPart(cubes, children);
      part.setInitialPose(pose);
      part.loadPose(pose);
      return part;
   }

   static final class GeoCube extends Cube {
      private static final Direction[] DIRECTIONS = Direction.values();

      GeoCube(List<CloverGeoMesh.Quad> quads, float ox, float oy, float oz) {
         super(0, 0, minOf(quads, 0, ox), minOf(quads, 1, oy), minOf(quads, 2, oz), 1.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0.0F, false, 1.0F, 1.0F, faces(quads.size()));

         for (int q = 0; q < quads.size(); q++) {
            CloverGeoMesh.Quad quad = quads.get(q);
            Vertex[] vertices = new Vertex[4];

            for (int i = 0; i < 4; i++) {
               vertices[i] = new Vertex(
                  (float)quad.pos()[i * 3] - ox,
                  (float)quad.pos()[i * 3 + 1] - oy,
                  (float)quad.pos()[i * 3 + 2] - oz,
                  (float)quad.uv()[i * 2],
                  (float)quad.uv()[i * 2 + 1]
               );
            }

            this.polygons[q] = new Polygon(vertices, new Vector3f((float)quad.normal()[0], (float)quad.normal()[1], (float)quad.normal()[2]));
         }
      }

      public void compile(Pose pose, VertexConsumer builder, int lightCoords, int overlayCoords, int color) {
         Matrix4f matrix = pose.pose();
         Vector3f scratchVector = new Vector3f();

         for (Polygon polygon : this.polygons) {
            Vector3f normal = pose.transformNormal(polygon.normal(), scratchVector);
            float nx = normal.x();
            float ny = normal.y();
            float nz = normal.z();

            for (Vertex vertex : polygon.vertices()) {
               Vector3f pos = matrix.transformPosition(vertex.worldX(), vertex.worldY(), vertex.worldZ(), scratchVector);
               builder.addVertex(pos.x(), pos.y(), pos.z(), color, vertex.u(), vertex.v(), overlayCoords, lightCoords, nx, ny, nz);
            }
         }
      }

      private static Set<Direction> faces(int count) {
         if (count > DIRECTIONS.length) {
            throw new IllegalArgumentException("a geo cube has at most 6 faces, got " + count);
         } else {
            Set<Direction> out = EnumSet.noneOf(Direction.class);

            for (int i = 0; i < count; i++) {
               out.add(DIRECTIONS[i]);
            }

            return out;
         }
      }

      private static float minOf(List<CloverGeoMesh.Quad> quads, int axis, float offset) {
         double min = Double.MAX_VALUE;

         for (CloverGeoMesh.Quad quad : quads) {
            for (int i = 0; i < 4; i++) {
               min = Math.min(min, quad.pos()[i * 3 + axis]);
            }
         }

         return (float)min - offset;
      }
   }

   record PackedModels(CharacterTexturePacking.Page page, PlayerModel merged, List<PlayerModel> layers) {
   }

   private static final class PolygonCube extends Cube {
      private final List<CloverGeoMesh.Quad> faces;
      private final float ox;
      private final float oy;
      private final float oz;
      @Nullable
      private final CloakPanel panel;

      PolygonCube(List<CloverGeoMesh.Quad> faces, float ox, float oy, float oz, @Nullable CloakPanel panel) {
         super(
            0,
            0,
            CharacterModels.GeoCube.minOf(faces, 0, ox),
            CharacterModels.GeoCube.minOf(faces, 1, oy),
            CharacterModels.GeoCube.minOf(faces, 2, oz),
            extent(faces, 0),
            extent(faces, 1),
            extent(faces, 2),
            0.0F,
            0.0F,
            0.0F,
            false,
            1.0F,
            1.0F,
            Set.of()
         );
         this.faces = faces;
         this.ox = ox;
         this.oy = oy;
         this.oz = oz;
         this.panel = panel;
      }

      private static float extent(List<CloverGeoMesh.Quad> faces, int axis) {
         double min = Double.POSITIVE_INFINITY;
         double max = Double.NEGATIVE_INFINITY;

         for (CloverGeoMesh.Quad face : faces) {
            for (int i = axis; i < 12; i += 3) {
               min = Math.min(min, face.pos()[i]);
               max = Math.max(max, face.pos()[i]);
            }
         }

         return (float)(max - min);
      }

      public void compile(Pose pose, VertexConsumer output, int light, int overlay, int color) {
         for (int i = 0; i < this.faces.size(); i++) {
            CloverGeoMesh.Quad face = this.faces.get(i);

            for (int c = 0; c < 4; c++) {
               double x;
               double y;
               double z;
               double nx;
               double ny;
               double nz;
               if (this.panel == null) {
                  x = face.pos()[c * 3];
                  y = face.pos()[c * 3 + 1];
                  z = face.pos()[c * 3 + 2];
                  nx = face.normal(c, 0);
                  ny = face.normal(c, 1);
                  nz = face.normal(c, 2);
               } else {
                  x = this.panel.position(i, c, 0);
                  y = this.panel.position(i, c, 1);
                  z = this.panel.position(i, c, 2);
                  nx = this.panel.normal(i, c, 0);
                  ny = this.panel.normal(i, c, 1);
                  nz = this.panel.normal(i, c, 2);
               }

               output.addVertex(pose.pose(), ((float)x - this.ox) / 16.0F, ((float)y - this.oy) / 16.0F, ((float)z - this.oz) / 16.0F)
                  .setColor(color)
                  .setUv((float)face.uv()[c * 2], (float)face.uv()[c * 2 + 1])
                  .setOverlay(overlay)
                  .setLight(light)
                  .setNormal(pose, (float)nx, (float)ny, (float)nz);
            }
         }
      }
   }
}
