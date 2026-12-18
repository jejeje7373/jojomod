package com.blockclover.client.character;

import com.blockclover.BlockClover;
import com.blockclover.combat.ComboOneMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class ComboOneEquipment {
   private static final ContextKey<ComboOneEquipment.Socket[]> SOCKETS = new ContextKey(BlockClover.id("combo_one_equipment"));
   private static final ThreadLocal<ComboOneEquipment.Scratch> SCRATCH = ThreadLocal.withInitial(ComboOneEquipment.Scratch::new);
   private static long armorSubmits;

   private ComboOneEquipment() {
   }

   public static long armorSubmits() {
      return armorSubmits;
   }

   public static boolean submitArmor(
      OrderedSubmitNodeCollector collector,
      PlayerModel model,
      AvatarRenderState state,
      PoseStack stack,
      RenderType type,
      int light,
      int overlay,
      int tint,
      @Nullable TextureAtlasSprite sprite,
      int outline,
      @Nullable CrumblingOverlay damage
   ) {
      ComboOneMotion.Pose pose = (ComboOneMotion.Pose)state.getRenderData(CharacterRenderer.COMBO_ONE);
      if (pose == null) {
         return false;
      } else {
         stack.pushPose();

         try {
            stack.translate(0.0F, 1.501F, 0.0F);
            stack.scale(-1.0F, -1.0F, 1.0F);
            ComboOneModel.Draw draw = new ComboOneModel.Draw(pose, false, (Integer)state.getRenderDataOrDefault(CharacterRenderer.GROUPED_SKIN, 1));
            collector.submitModel(CharacterModels.combo(model), draw, stack, type, light, overlay, tint, sprite, outline, damage);
            armorSubmits++;
         } finally {
            stack.popPose();
         }

         return true;
      }
   }

   public static boolean translateToHand(HumanoidRenderState state, HumanoidArm arm, PoseStack stack) {
      ComboOneMotion.Pose pose = (ComboOneMotion.Pose)state.getRenderData(CharacterRenderer.COMBO_ONE);
      if (pose == null) {
         return false;
      } else {
         boolean right = arm == HumanoidArm.RIGHT;
         stack.translate(0.0F, 1.501F, 0.0F);
         stack.scale(-0.0625F, -0.0625F, 0.0625F);
         stack.mulPose(pose.boneMatrix(right ? "bipedRightForearm" : "bipedLeftForearm", 12.0F, SCRATCH.get().matrix));
         stack.translate(right ? 5.0F : -5.0F, 22.0F, 0.0F);
         stack.scale(-16.0F, -16.0F, 16.0F);
         return true;
      }
   }

   public static boolean apply(HumanoidModel<?> model, HumanoidRenderState state) {
      ComboOneMotion.Pose pose = (ComboOneMotion.Pose)state.getRenderData(CharacterRenderer.COMBO_ONE);
      if (pose == null) {
         return false;
      } else {
         ComboOneEquipment.Socket[] sockets = (ComboOneEquipment.Socket[])state.getRenderData(SOCKETS);
         if (sockets == null) {
            sockets = new ComboOneEquipment.Socket[]{
               socket(pose, "bipedHead", 0.0F, 24.0F),
               socket(pose, "bipedBody", 0.0F, 24.0F),
               socket(pose, "bipedRightArm", 5.0F, 22.0F),
               socket(pose, "bipedLeftArm", -5.0F, 22.0F),
               socket(pose, "bipedRightLeg", 2.0F, 12.0F),
               socket(pose, "bipedLeftLeg", -2.0F, 12.0F)
            };
            state.setRenderData(SOCKETS, sockets);
         }

         model.root().resetPose();
         sockets[0].apply(model.head);
         sockets[1].apply(model.body);
         sockets[2].apply(model.rightArm);
         sockets[3].apply(model.leftArm);
         sockets[4].apply(model.rightLeg);
         sockets[5].apply(model.leftLeg);
         return true;
      }
   }

   static void posePart(ComboOneMotion.Pose pose, ModelPart part, String bone, float x, float y) {
      ComboOneEquipment.Scratch s = SCRATCH.get();
      computeSocket(pose, bone, x, y, s);
      part.setPos(-s.point.x, 24.0F - s.point.y, s.point.z);
      part.setRotation(s.normal.x, s.normal.y, s.normal.z);
   }

   private static ComboOneEquipment.Socket socket(ComboOneMotion.Pose pose, String bone, float x, float y) {
      ComboOneEquipment.Scratch s = SCRATCH.get();
      computeSocket(pose, bone, x, y, s);
      return new ComboOneEquipment.Socket(new Vector3f(-s.point.x, 24.0F - s.point.y, s.point.z), new Vector3f(s.normal));
   }

   private static void computeSocket(ComboOneMotion.Pose pose, String bone, float x, float y, ComboOneEquipment.Scratch s) {
      Matrix3f basis = s.basis;
      Vector3f p = s.point;
      Vector3f n = s.normal;

      for (int j = 0; j < 3; j++) {
         p.set(x, y, 0.0F);
         n.set(j == 0 ? -1.0F : 0.0F, j == 1 ? -1.0F : 0.0F, j == 2 ? 1.0F : 0.0F);
         pose.transform(bone, p, n);
         basis.setColumn(j, n.mul(-1.0F, -1.0F, 1.0F));
      }

      s.quat.setFromNormalized(basis).getEulerAnglesZYX(n);
   }

   private static final class Scratch {
      final Matrix3f basis = new Matrix3f();
      final Matrix4f matrix = new Matrix4f();
      final Vector3f point = new Vector3f();
      final Vector3f normal = new Vector3f();
      final Quaternionf quat = new Quaternionf();
   }

   private record Socket(Vector3f point, Vector3f rotation) {
      void apply(ModelPart part) {
         part.setPos(this.point.x, this.point.y, this.point.z);
         part.setRotation(this.rotation.x, this.rotation.y, this.rotation.z);
      }
   }
}
