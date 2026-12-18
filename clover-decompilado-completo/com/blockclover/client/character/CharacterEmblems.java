package com.blockclover.client.character;

import com.blockclover.appearance.CharacterEmblemSampling;
import com.blockclover.appearance.CloverGeoMesh;
import com.blockclover.appearance.CloverLookComposer;
import com.blockclover.client.appearance.AppearanceTextures;
import com.blockclover.combat.ComboOneMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class CharacterEmblems {
   private static final Map<String, List<CharacterEmblems.Plane>> MODELS = new HashMap<>();
   private static final Int2ObjectOpenHashMap<Map<String, int[]>> AVATARS = new Int2ObjectOpenHashMap();
   private static final Vector3f POSITION = new Vector3f();
   private static final Vector3f NORMAL = new Vector3f();

   private CharacterEmblems() {
   }

   static List<CharacterEmblems.Plane> models(String variant, CloverLookComposer.Texture texture) throws IOException {
      String key = variant + "/" + texture.geo();
      List<CharacterEmblems.Plane> cached = MODELS.get(key);
      if (cached != null) {
         return cached;
      } else {
         CloverGeoMesh.Mesh mesh = CloverGeoMesh.build(AppearanceTextures.readJson(variant, texture.geo()));
         List<CharacterEmblems.Plane> planes = new ArrayList<>();

         for (CloverGeoMesh.Cube cube : mesh.cubes()) {
            if (!cube.quads().isEmpty()) {
               PlayerModel model = CharacterModels.bake(new CloverGeoMesh.Mesh(mesh.textureWidth(), mesh.textureHeight(), List.of(cube)));
               List<ModelPart> bones = CharacterModels.bonePath(model, cube.part());
               CloverGeoMesh.Quad face = cube.quads().getFirst();
               Vector3f center = new Vector3f();

               for (int i = 0; i < 4; i++) {
                  center.add((float)face.pos()[i * 3], (float)face.pos()[i * 3 + 1], (float)face.pos()[i * 3 + 2]);
               }

               center.mul(0.25F);
               Vector3f labCenter = new Vector3f(-center.x, 24.0F - center.y, center.z);

               for (ModelPart bone : bones) {
                  PartPose rest = bone.getInitialPose();
                  center.sub(rest.x(), rest.y(), rest.z());
               }

               center.mul(0.0625F);
               Vector3f normal = new Vector3f((float)face.normal()[0], (float)face.normal()[1], (float)face.normal()[2]);
               planes.add(
                  new CharacterEmblems.Plane(
                     key,
                     planes.size(),
                     mesh.cubes().size(),
                     model,
                     bones,
                     center,
                     normal,
                     texture.width() / mesh.textureWidth(),
                     ComboOneModel.bone(cube.part()),
                     labCenter
                  )
               );
            }
         }

         List<CharacterEmblems.Plane> result = List.copyOf(planes);
         MODELS.put(key, result);
         return result;
      }
   }

   static int level(CharacterEmblems.Plane plane, int levels, AvatarRenderState state, PoseStack stack, CameraRenderState camera) {
      if (camera.initialized && camera.projectionMatrix.m33() == 0.0F) {
         Map<String, int[]> rigs = (Map<String, int[]>)AVATARS.get(state.id);
         if (rigs == null) {
            rigs = new HashMap<>();
            AVATARS.put(state.id, rigs);
         }

         int[] choices = rigs.get(plane.rig());
         if (choices == null) {
            choices = new int[plane.planeCount()];
            rigs.put(plane.rig(), choices);
         }

         stack.pushPose();

         double pixels;
         try {
            ComboOneMotion.Pose combo = (ComboOneMotion.Pose)state.getRenderData(CharacterRenderer.COMBO_ONE);
            if (combo != null) {
               POSITION.set(plane.labCenter());
               NORMAL.set(plane.normal()).mul(-1.0F, -1.0F, 1.0F);
               combo.transform(plane.comboBone(), POSITION, NORMAL);
               POSITION.mul(0.0625F);
            } else {
               plane.model().setupAnim(state);

               for (ModelPart bone : plane.bones()) {
                  bone.translateAndRotate(stack);
               }

               POSITION.set(plane.center());
               NORMAL.set(plane.normal());
            }

            Matrix4f matrix = stack.last().pose();
            matrix.transformPosition(POSITION);
            matrix.transformDirection(NORMAL).normalize();
            Matrix4f view = camera.viewRotationMatrix;
            double depth = -(view.m02() * POSITION.x + view.m12() * POSITION.y + view.m22() * POSITION.z);
            double facing = POSITION.dot(NORMAL) / Math.max(POSITION.length(), 1.0E-6F);
            double scale = Math.sqrt(matrix.m00() * matrix.m00() + matrix.m01() * matrix.m01() + matrix.m02() * matrix.m02());
            pixels = CharacterEmblemSampling.texelPixels(
               Minecraft.getInstance().gameRenderer.mainRenderTarget().height, camera.projectionMatrix.m11(), depth, facing, scale, plane.density()
            );
         } finally {
            stack.popPose();
         }

         int var21 = CharacterEmblemSampling.pickLevel(pixels, choices[plane.index()], levels);
         choices[plane.index()] = var21;
         return var21;
      } else {
         return 0;
      }
   }

   static void leave(int entityId) {
      AVATARS.remove(entityId);
   }

   static void clear() {
      MODELS.clear();
      AVATARS.clear();
   }

   record Plane(
      String rig,
      int index,
      int planeCount,
      PlayerModel model,
      List<ModelPart> bones,
      Vector3f center,
      Vector3f normal,
      int density,
      String comboBone,
      Vector3f labCenter
   ) {
   }
}
