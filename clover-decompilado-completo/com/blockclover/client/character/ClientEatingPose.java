package com.blockclover.client.character;

import com.blockclover.BlockClover;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.EatingPoseRules;
import com.blockclover.farming.FarmCatalog;
import com.blockclover.network.FarmMotionPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class ClientEatingPose {
   public static final ContextKey<HumanoidArm> EATING_ARM = new ContextKey(BlockClover.id("eating_arm"));
   private static final Map<Integer, ClientEatingPose.HandSnapshot> HANDS = new HashMap<>();
   private static final Matrix4f WORK_MATRIX = new Matrix4f();
   private static final Matrix4f BONE_MATRIX = new Matrix4f();

   private ClientEatingPose() {
   }

   public static boolean isConsumingBasket(int entityId) {
      FarmMotionPayload motion = ClientFarming.motion(entityId);
      return motion != null && motion.startTick() >= 0L && motion.task().equals("consume");
   }

   public static ComboOneMotion.Pose apply(ComboOneMotion.Pose base, AbstractClientPlayer player, AvatarRenderState state) {
      if (player.level() == null) {
         return base;
      } else {
         HumanoidArm arm = null;
         boolean drink = false;
         double elapsedSeconds = 0.0;
         double durationSeconds = 0.0;
         if (player.isUsingItem()) {
            ItemStack useItem = player.getUseItem();
            Consumable consumable = (Consumable)useItem.get(DataComponents.CONSUMABLE);
            ItemUseAnimation anim = consumable != null ? consumable.animation() : useItem.getUseAnimation();
            boolean edible = useItem.has(DataComponents.FOOD) || anim == ItemUseAnimation.EAT || anim == ItemUseAnimation.DRINK;
            if (edible) {
               arm = player.getUsedItemHand() == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
               drink = anim == ItemUseAnimation.DRINK;
               int totalTicks = Math.max(1, useItem.getUseDuration(player));
               double elapsedTicks = Math.max(0.0, (double)(totalTicks - player.getUseItemRemainingTicks()) + state.partialTick);
               elapsedSeconds = elapsedTicks / 20.0;
               durationSeconds = totalTicks / 20.0;
            }
         }

         if (arm == null) {
            FarmMotionPayload motion = ClientFarming.motion(player.getId());
            if (motion != null && motion.startTick() >= 0L && motion.task().equals("consume")) {
               double now = (double)player.level().getGameTime() + state.partialTick;
               double elapsedTicks = now - motion.startTick();
               int totalTicks = Math.max(1, motion.ticks());
               if (elapsedTicks >= 0.0 && elapsedTicks < totalTicks) {
                  arm = player.getMainArm();
                  FarmCatalog.Item item = FarmCatalog.items().get(motion.crop());
                  drink = item != null ? item.kind().equals("drink") : motion.crop().equals("moguro_juice");
                  elapsedSeconds = elapsedTicks / 20.0;
                  durationSeconds = totalTicks / 20.0;
               }
            }
         }

         if (arm == null) {
            state.setRenderData(EATING_ARM, null);
            return base;
         } else {
            EatingPoseRules.Sample sample = EatingPoseRules.sample(elapsedSeconds, durationSeconds, drink);
            if (sample.weight() <= 0.001F) {
               state.setRenderData(EATING_ARM, null);
               return base;
            } else {
               state.setRenderData(EATING_ARM, arm);
               ComboOneMotion.Pose eatClip = ComboOneMotion.sampleTake("ue_npc_take_drink_1", sample.clipSeconds());
               return ComboOneMotion.overlayEating(base, eatClip, arm == HumanoidArm.LEFT, drink, sample);
            }
         }
      }
   }

   public static void captureHand(AvatarRenderState state, Vec3 camera, PoseStack feet, ComboOneMotion.Pose pose) {
      if (!CharacterOutline.renderingShadowPass()) {
         HumanoidArm arm = (HumanoidArm)state.getRenderData(EATING_ARM);
         if (arm == null) {
            HANDS.remove(state.id);
         } else {
            ClientLevel level = Minecraft.getInstance().level;
            if (level != null) {
               boolean left = arm == HumanoidArm.LEFT;
               float side = left ? -1.0F : 1.0F;
               String forearm = left ? "bipedLeftForearm" : "bipedRightForearm";
               WORK_MATRIX.set(feet.last().pose()).scale(0.0625F);
               Matrix4f palmMat = new Matrix4f(WORK_MATRIX).mul(pose.boneMatrix(forearm, 12.0F, BONE_MATRIX));
               Vector3f palmRel = palmMat.transformPosition(new Vector3f(side * 6.0F, 12.0F, 0.0F));
               Matrix4f headMat = new Matrix4f(WORK_MATRIX).mul(pose.boneMatrix("bipedHead", 24.0F, BONE_MATRIX));
               Vector3f mouthRel = headMat.transformPosition(new Vector3f(0.0F, 25.5F, -4.0F));
               double at = (double)level.getGameTime() + state.partialTick;
               HANDS.put(
                  state.id,
                  new ClientEatingPose.HandSnapshot(at, camera.add(palmRel.x, palmRel.y, palmRel.z), camera.add(mouthRel.x, mouthRel.y, mouthRel.z), left)
               );
            }
         }
      }
   }

   @Nullable
   public static ClientEatingPose.HandSnapshot hand(int entityId, double tick) {
      ClientEatingPose.HandSnapshot snap = HANDS.get(entityId);
      return snap != null && Math.abs(tick - snap.at()) <= 2.5 ? snap : null;
   }

   public static void forget(int entityId) {
      HANDS.remove(entityId);
   }

   public static void clear() {
      HANDS.clear();
   }

   public record HandSnapshot(double at, Vec3 palm, Vec3 mouth, boolean left) {
   }
}
