package com.blockclover.mixin;

import com.blockclover.ceremony.CeremonySite;
import com.blockclover.client.ceremony.CeremonyDirector;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.cutscene.ClientOverlookCutscene;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.cutscene.HageOverlookCutsceneData;
import com.blockclover.cutscene.RevchiCutsceneData;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Camera.class})
abstract class CeremonyCameraMixin {
   @Shadow
   private boolean detached;

   @Shadow
   protected abstract void setPosition(Vec3 var1);

   @Shadow
   protected abstract void setRotation(float var1, float var2, float var3);

   @Inject(
      method = {"alignWithEntity"},
      at = {@At("RETURN")}
   )
   private void blockclover$placeStoryCamera(float partial, CallbackInfo ci) {
      CeremonyDirector.Frame frame = ClientCeremony.camera((Camera)this, partial);
      if (frame != null) {
         Vec3 d = CeremonySite.worldDirection(frame.at().subtract(frame.eye()));
         this.setPosition(CeremonySite.toWorld(frame.eye()));
         this.setRotation((float)Math.toDegrees(Math.atan2(-d.x, d.z)), (float)(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()))), 0.0F);
      } else {
         RevchiCutsceneData.CameraFrame revchi = ClientRevchiCutscene.camera((Camera)this, partial);
         if (revchi != null) {
            Vec3 d = revchi.at().subtract(revchi.eye());
            this.setPosition(revchi.eye());
            this.setRotation((float)Math.toDegrees(Math.atan2(-d.x, d.z)), (float)(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()))), 0.0F);
         } else {
            HageOverlookCutsceneData.CameraFrame overlook = ClientOverlookCutscene.camera((Camera)this, partial);
            if (overlook != null) {
               Vec3 d = overlook.at().subtract(overlook.eye());
               this.setPosition(overlook.eye());
               this.setRotation((float)Math.toDegrees(Math.atan2(-d.x, d.z)), (float)(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()))), 0.0F);
               if (ClientOverlookCutscene.drawsBody()) {
                  this.detached = true;
               }
            }
         }
      }
   }

   @ModifyArg(
      method = {"tick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/attribute/EnvironmentAttributeProbe;tick(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/phys/Vec3;)V"
      ),
      index = 1
   )
   private Vec3 blockclover$sceneProbe(Vec3 position) {
      return ClientOverlookCutscene.probePosition(position);
   }
}
