package com.jojo.mod.client.model.stand;

import com.jojo.mod.client.effect.TuskAct4VHitClientState;
import com.jojo.mod.client.effect.TuskTimeStopHitClientSupport;
import com.jojo.mod.client.stand.ClientTimeStopState;
import com.jojo.mod.stand.entity.TuskStandEntity;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.state.BoneSnapshot;
import software.bernie.geckolib.model.GeoModel;

public final class TuskStandModel extends GeoModel<TuskStandEntity> {
   private static final ResourceLocation[] MODELS = createActResources("geo/stand/tusk/tusk_act_", ".geo.json");
   private static final ResourceLocation[] TEXTURES = createActResources("textures/entity/stand/tusk/tusk_act_", ".png");
   private static final ResourceLocation ACT_4_ANIMATIONS = new ResourceLocation("jojo", "animations/stand/tusk/tusk_act_4.animation.json");
   private static final Map<Long, Integer> LAST_RENDERED_ACT = new ConcurrentHashMap<>();

   public ResourceLocation getModelResource(TuskStandEntity animatable) {
      return MODELS[index(animatable)];
   }

   public ResourceLocation getTextureResource(TuskStandEntity animatable) {
      return TEXTURES[index(animatable)];
   }

   public ResourceLocation getAnimationResource(TuskStandEntity animatable) {
      return ACT_4_ANIMATIONS;
   }

   public void handleAnimations(TuskStandEntity var1, long var2, AnimationState<TuskStandEntity> var4) {
      int currentAct = var1 == null ? 1 : var1.getAct();
      Integer previousAct = LAST_RENDERED_ACT.put(var2, currentAct);

      if (var1 != null) {
         AnimatableManager<TuskStandEntity> manager = var1.getAnimatableInstanceCache().getManagerForId(var2);
         if (previousAct == null || previousAct != currentAct) {
            manager.getBoneSnapshotCollection().clear();
            BakedGeoModel currentModel = this.getBakedModel(this.getModelResource(var1));
            resetBakedModelToInitialSnapshots(currentModel);
         }

         if (currentAct < 4) {
            manager.getBoneSnapshotCollection().clear();
            BakedGeoModel currentModel = this.getBakedModel(this.getModelResource(var1));
            resetBakedModelToInitialSnapshots(currentModel);
            return;
         }
      }

      if (TuskAct4VHitClientState.isLocalSequenceActorLocked() || TuskTimeStopHitClientSupport.shouldExemptClientEntity(var1)) {
         var4.setData(DataTickets.TICK, (double)TuskTimeStopHitClientSupport.getLiveClientTicks());
      } else if (ClientTimeStopState.shouldFreezeEntity(var1)) {
         float var5 = ClientTimeStopState.getFrozenRenderPartialTick(var1, Minecraft.getInstance().getFrameTime());
         var4.setData(DataTickets.TICK, (double)var1.tickCount + (double)var5 - (double)Minecraft.getInstance().getFrameTime());
      } else {
         var4.setData(DataTickets.TICK, (double)TuskTimeStopHitClientSupport.getLiveClientTicks());
      }

      super.handleAnimations(var1, var2, var4);
   }

   private static void resetBakedModelToInitialSnapshots(BakedGeoModel model) {
      if (model != null) {
         for (GeoBone bone : model.topLevelBones()) {
            resetBoneHierarchy(bone);
         }
      }
   }

   private static void resetBoneHierarchy(CoreGeoBone bone) {
      if (bone != null) {
         BoneSnapshot initial = bone.getInitialSnapshot();
         if (initial != null) {
            bone.updateRotation(initial.getRotX(), initial.getRotY(), initial.getRotZ());
            bone.updatePosition(initial.getOffsetX(), initial.getOffsetY(), initial.getOffsetZ());
            bone.updateScale(initial.getScaleX(), initial.getScaleY(), initial.getScaleZ());
         }

         for (CoreGeoBone child : bone.getChildBones()) {
            resetBoneHierarchy(child);
         }
      }
   }

   private static int index(TuskStandEntity entity) {
      int act = entity == null ? 1 : entity.getAct();
      return Math.max(1, Math.min(4, act)) - 1;
   }

   private static ResourceLocation[] createActResources(String prefix, String suffix) {
      ResourceLocation[] resources = new ResourceLocation[4];

      for (int act = 1; act <= 4; act++) {
         resources[act - 1] = new ResourceLocation("jojo", prefix + act + suffix);
      }

      return resources;
   }
}
