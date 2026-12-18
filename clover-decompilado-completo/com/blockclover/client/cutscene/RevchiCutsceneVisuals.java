package com.blockclover.client.cutscene;

import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.cutscene.RevchiCutsceneData;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Quaternionf;

final class RevchiCutsceneVisuals {
   private static final int YUNO_BOOK_ID = -9001;
   private static boolean registered;

   private RevchiCutsceneVisuals() {
   }

   static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(RevchiCutsceneVisuals::onSubmit);
      }
   }

   private static void onSubmit(SubmitCustomGeometryEvent event) {
      if (ClientRevchiCutscene.active()) {
         RevchiCutsceneData.CameraFrame frame = ClientRevchiCutscene.currentFrame();
         if (frame != null && !frame.viewRestored()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
               double seconds = ClientRevchiCutscene.seconds(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true));
               float ticks = (float)(seconds * 20.0);
               RevchiCutsceneData.Effects fx = frame.effects();
               RevchiCutsceneData.ActorPose yuno = frame.actors().get("yuno");
               RevchiCutsceneData.ActorPose revchi = frame.actors().get("revchi");
               if (yuno != null && yuno.visible() && revchi != null) {
                  Vec3 home = yuno.worldFeet().add(-0.55, 1.48 + Math.sin(seconds * 3.4) * 0.06, 0.25);
                  Vec3 pulled = revchi.worldFeet().add(1.45, 1.55, 0.0);
                  Vec3 bookPos = home.lerp(pulled, fx.yunoBookPull());
                  Quaternionf rot = new Quaternionf().rotationYXZ((float)(seconds * 0.65), 0.28F, 0.0F);
                  float windAura = (float)(0.35 + 0.45 * (1.0 - fx.yunoBookPull()));
                  CloverBookFloatRenderer.renderCutsceneBook("yuno", -9001, bookPos, rot, 1.0, 0.55, 1.0, "wind", windAura, ticks, event);
               }
            }
         }
      }
   }
}
