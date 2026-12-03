package net.arna.jcraft.client.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import lombok.NonNull;
import mod.azure.azurelib.animation.AzAnimationContext;
import mod.azure.azurelib.model.AzBakedModel;
import mod.azure.azurelib.model.AzBone;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.stand.CreamEntity;
import net.arna.jcraft.common.entity.stand.D4CEntity;
import net.arna.jcraft.common.entity.stand.KingCrimsonEntity;
import net.arna.jcraft.common.entity.stand.MetallicaEntity;
import net.arna.jcraft.common.util.DimensionData;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class JClientUtils {
   public static final List<DimensionData> activeTimestops = new ArrayList<>();
   public static final Map<Entity, Double> timestopTimestamps = new WeakHashMap<>();

   public static void removeTimestop(int timestopperId) {
      for (DimensionData timestop : activeTimestops) {
         Entity timestopper = timestop.getUser();
         if (timestopper.getId() == timestopperId) {
            timestop.setTimer(0);
            return;
         }
      }
   }

   public static boolean isInTSRange(Entity entity) {
      return entity == null ? false : isInTSRange(entity.position());
   }

   public static boolean isInTSRange(Vec3 pos) {
      for (DimensionData timeStop : activeTimestops) {
         if (timeStop != null && timeStop.getPos().distanceToSqr(pos.x(), pos.y(), pos.z()) <= 65536.0) {
            return true;
         }
      }

      return false;
   }

   public static boolean isInTSRange(BlockPos pos) {
      for (DimensionData timeStop : activeTimestops) {
         if (timeStop != null && timeStop.getPos().distanceToSqr((double)pos.getX(), (double)pos.getY(), (double)pos.getZ()) <= 65536.0) {
            return true;
         }
      }

      return false;
   }

   public static int getTicksIfInTSRange(BlockPos pos) {
      for (DimensionData timeStop : activeTimestops) {
         if (timeStop != null && timeStop.getPos().distanceToSqr((double)pos.getX(), (double)pos.getY(), (double)pos.getZ()) <= 65536.0) {
            return timeStop.getTimer();
         }
      }

      return 0;
   }

   public static <T extends StandEntity<?, ?>> void animateGenericHumanoid(
      @NonNull AzAnimationContext<T> context, T entity, boolean flipBody, boolean flipHead, float tPO, float hPO, float velInfluence
   ) {
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else {
         float overVel = 0.0F;
         AzBakedModel model = context.boneCache().getBakedModel();
         LivingEntity user = entity.getUser();
         if (user != null) {
            if (entity.getMoveStun() < 1) {
               Vec3 playerVel = entity.isRemote() && !entity.remoteControllable() ? entity.getDeltaMovement() : JUtils.deltaPos(user);
               overVel = Mth.clamp((float)playerVel.horizontalDistance() - 0.05F, -1.0F, 1.0F);
               if (playerVel.normalize().add(entity.getLookAngle()).horizontalDistanceSqr() < playerVel.normalize().horizontalDistanceSqr()) {
                  velInfluence *= -1.0F;
               }

               AzBone torso = model.getBoneOrNull("torso");
               if (torso != null) {
                  float pitch = (180.0F + overVel * velInfluence) * 0.017453292F;
                  if (!flipBody) {
                     pitch += 3.1415F;
                     pitch = -pitch;
                  }

                  torso.setRotX(pitch + tPO);
               }
            }

            if (entity.isBlocking() || entity.isIdle()) {
               AzBone head = model.getBoneOrNull("head");
               if (head != null) {
                  float headPitch = (user.getXRot() - overVel * velInfluence) * 0.017453292F;
                  if (!flipHead) {
                     headPitch = -headPitch;
                  }

                  head.setRotX(headPitch + hPO);
               }
            } else if (entity.getMoveStun() > 0 && entity.shouldOffsetHeight()) {
               AzBone base = model.getBoneOrNull("base");
               if (base != null) {
                  float torsoPitch = user.getXRot() * 0.9F * 0.017453292F;
                  base.setRotX(base.getRotX() - torsoPitch);
               }
            }
         }
      }
   }

   public static boolean shouldForceRender(Entity entity) {
      if (entity instanceof D4CEntity d4c && d4c.getState() == D4CEntity.State.FLAG
         || entity instanceof KingCrimsonEntity kc && kc.getTETime() > 0 && kc.getUser() == Minecraft.getInstance().player) {
         return true;
      }

      if (entity instanceof CreamEntity cream && cream.isHalfBall()) {
         return true;
      }

      return false;
   }

   public static boolean shouldNotRender(Entity entity) {
      Entity passenger = entity.getFirstPassenger();
      if (passenger instanceof KingCrimsonEntity kc && kc.getTETime() > 0
         || passenger instanceof D4CEntity d4c && d4c.getState() == D4CEntity.State.FLAG
         || passenger instanceof CreamEntity cream && cream.isHalfBall()
         || passenger instanceof MetallicaEntity metallica && metallica.isInvisible()) {
         return true;
      }

      return false;
   }

   public static void resetPartAngles(ModelPart part) {
      PartPose defaultTransform = part.getInitialPose();
      part.xRot = defaultTransform.xRot;
      part.yRot = defaultTransform.yRot;
      part.zRot = defaultTransform.zRot;
   }

   public static void animateHit(
      CommonHitPropertyComponent.HitAnimation hitAnimation,
      long endHitAnimTime,
      Vec3 randomRotation,
      ModelPart head,
      @Nullable ModelPart hat,
      ModelPart body,
      ModelPart rightArm,
      ModelPart leftArm,
      ModelPart rightLeg,
      ModelPart leftLeg
   ) {
      if (endHitAnimTime > 20L) {
         endHitAnimTime = 20L;
      }

      float angDegrees = (float)endHitAnimTime * 0.017453292F;
      if (endHitAnimTime <= 1L) {
         leftLeg.resetPose();
         rightLeg.resetPose();
         resetPartAngles(body);
      } else {
         body.yRot = (float)(randomRotation.x * (double)angDegrees * 0.35);
         body.zRot = (float)(randomRotation.z * (double)angDegrees * 0.35);
      }

      if (endHitAnimTime != 0L) {
         switch (hitAnimation) {
            case HIGH:
               angDegrees *= 1.5F;
               head.xRot += angDegrees;
               body.xRot -= angDegrees;
               leftLeg.z -= (float)endHitAnimTime * 0.25F;
               rightLeg.z -= (float)endHitAnimTime * 0.25F;
               rightArm.zRot += angDegrees;
               leftArm.zRot -= angDegrees;
               break;
            case MID:
               angDegrees *= 1.5F;
               head.xRot += angDegrees;
               body.xRot += angDegrees;
               leftLeg.z += (float)endHitAnimTime * 0.25F;
               rightLeg.z += (float)endHitAnimTime * 0.25F;
               leftLeg.y -= (float)endHitAnimTime * 0.175F;
               rightLeg.y -= (float)endHitAnimTime * 0.175F;
               rightLeg.xRot -= angDegrees;
               leftLeg.xRot -= angDegrees;
               break;
            case LOW:
               angDegrees *= 1.5F;
               head.xRot += angDegrees;
               body.xRot += angDegrees;
               leftLeg.z += (float)endHitAnimTime * 0.175F;
               rightLeg.z += (float)endHitAnimTime * 0.175F;
               leftLeg.y -= (float)endHitAnimTime * 0.0875F;
               rightLeg.y -= (float)endHitAnimTime * 0.0875F;
               rightLeg.xRot += angDegrees;
               leftLeg.xRot += angDegrees;
               rightArm.zRot += angDegrees;
               leftArm.zRot -= angDegrees;
               break;
            case CRUSH:
               body.xRot += angDegrees;
               leftLeg.z += (float)endHitAnimTime * 0.25F;
               rightLeg.z += (float)endHitAnimTime * 0.25F;
               leftLeg.y -= (float)endHitAnimTime * 0.175F;
               rightLeg.y -= (float)endHitAnimTime * 0.175F;
               angDegrees *= 1.75F;
               head.xRot = head.xRot + Mth.sin((float)endHitAnimTime * 0.1F);
               rightArm.zRot += angDegrees;
               leftArm.zRot -= angDegrees;
               rightLeg.xRot -= angDegrees;
               leftLeg.xRot -= angDegrees;
               break;
            case LAUNCH:
               head.xRot += angDegrees;
               body.xRot += angDegrees;
               leftLeg.z += (float)endHitAnimTime * 0.125F;
               rightLeg.z += (float)endHitAnimTime * 0.125F;
               leftLeg.y -= (float)endHitAnimTime * 0.125F;
               rightLeg.y -= (float)endHitAnimTime * 0.125F;
               rightArm.zRot += angDegrees;
               leftArm.zRot -= angDegrees;
               rightLeg.xRot -= angDegrees;
               leftLeg.xRot -= angDegrees;
            case ROLL:
         }
      }
   }

   public static boolean shouldRenderStands() {
      return JUtils.shouldRenderStandsFor(Minecraft.getInstance().player);
   }
}
