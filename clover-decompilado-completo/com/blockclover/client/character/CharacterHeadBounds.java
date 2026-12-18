package com.blockclover.client.character;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverGeoMesh;
import com.blockclover.combat.ComboOneMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class CharacterHeadBounds {
   public static final ContextKey<AABB> POSED = new ContextKey(BlockClover.id("posed_head_bounds"));
   private static final Map<PlayerModel, AABB> REST = new WeakHashMap<>();

   private CharacterHeadBounds() {
   }

   static void bake(PlayerModel model, List<CloverGeoMesh.Mesh> meshes) {
      Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
      Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);

      for (CloverGeoMesh.Mesh mesh : meshes) {
         for (String part : List.of("head", "hat")) {
            for (CloverGeoMesh.Cube cube : mesh.part(part)) {
               for (CloverGeoMesh.Quad face : cube.quads()) {
                  double[] p = face.pos();

                  for (int i = 0; i < p.length; i += 3) {
                     float x = (float)(-p[i]);
                     float y = (float)(24.0 - p[i + 1]);
                     float z = (float)p[i + 2];
                     min.set(Math.min(min.x, x), Math.min(min.y, y), Math.min(min.z, z));
                     max.set(Math.max(max.x, x), Math.max(max.y, y), Math.max(max.z, z));
                  }
               }
            }
         }
      }

      if (min.y <= max.y) {
         REST.put(model, new AABB(min.x, min.y, min.z, max.x, max.y, max.z));
      }
   }

   static void capture(AvatarRenderState state, @Nullable CharacterRenderer.CharacterLook look, PoseStack feet, ComboOneMotion.Pose pose) {
      if (look != null && state.nameTag != null && !CharacterOutline.renderingShadowPass()) {
         AABB rest = null;

         for (CharacterRenderer.Layer layer : look.layers()) {
            AABB box = REST.get(layer.model());
            if (box != null) {
               rest = rest == null ? box : rest.minmax(box);
            }
         }

         if (rest != null) {
            Matrix4f head = new Matrix4f(feet.last().pose()).scale(0.0625F).mul(pose.boneMatrix("bipedHead", 28.0F, new Matrix4f()));
            Vector3f min = new Vector3f();
            Vector3f max = new Vector3f();
            head.transformAab((float)rest.minX, (float)rest.minY, (float)rest.minZ, (float)rest.maxX, (float)rest.maxY, (float)rest.maxZ, min, max);
            state.setRenderData(POSED, new AABB(min.x, min.y, min.z, max.x, max.y, max.z));
         }
      }
   }
}
