package com.blockclover.client.cutscene;

import com.blockclover.BlockClover;
import com.blockclover.cutscene.RevchiCutsceneCancelPayload;
import com.blockclover.cutscene.RevchiCutsceneData;
import com.blockclover.cutscene.RevchiCutscenePayload;
import com.blockclover.worldgen.HageWorld;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public final class ClientRevchiCutscene {
   private static final Identifier LAYER = BlockClover.id("revchi_cutscene");
   @Nullable
   private static RevchiCutscenePayload state;
   @Nullable
   private static RevchiCutsceneData.View entryView;
   @Nullable
   private static RevchiCutsceneData.CameraFrame frame;
   private static long canceledStartTick = Long.MIN_VALUE;

   private ClientRevchiCutscene() {
   }

   public static void register(IEventBus bus) {
      bus.addListener(e -> e.register(RevchiCutscenePayload.TYPE, (payload, ctx) -> receive(payload)));
      bus.addListener(e -> e.registerAboveAll(LAYER, RevchiCutsceneHud::draw));
      RevchiCutsceneVisuals.register();
      IEventBus events = NeoForge.EVENT_BUS;
      events.addListener(EventPriority.HIGHEST, e -> {
         if (active()) {
            e.setSwingHand(false);
            e.setCanceled(true);
         }
      });
      events.addListener(EventPriority.HIGHEST, e -> {
         if (active() && e.getAction() == 1 && Minecraft.getInstance().gui.screen() == null) {
            e.setCanceled(true);
         }
      });
      events.addListener(EventPriority.HIGHEST, e -> {
         if (active() && Minecraft.getInstance().gui.screen() == null) {
            e.setCanceled(true);
         }
      });
      events.addListener(EventPriority.HIGHEST, e -> {
         if (active()) {
            e.setCanceled(true);
         }
      });
      events.addListener(EventPriority.HIGHEST, e -> {
         LocalPlayer viewer = Minecraft.getInstance().player;
         if (viewer != null && viewer.getId() == ((AvatarRenderState)e.getRenderState()).id && active() && (frame == null || !frame.viewRestored())) {
            e.setCanceled(true);
         }
      });
      events.addListener(e -> {
         if (frame != null && active()) {
            e.setFOV((float)frame.fov());
         }
      });
      events.addListener(e -> {
         if (active() && !e.getName().equals(LAYER)) {
            e.setCanceled(true);
         }
      });
      events.addListener(e -> clear());
      events.addListener(e -> {
         if (e.getLevel().isClientSide()) {
            clear();
         }
      });
   }

   private static void receive(RevchiCutscenePayload payload) {
      if (!payload.active()) {
         clear();
      } else {
         if (state == null || state.startTick() != payload.startTick()) {
            entryView = null;
            frame = null;
            canceledStartTick = Long.MIN_VALUE;
         }

         state = payload;
      }
   }

   private static boolean hage() {
      Minecraft mc = Minecraft.getInstance();
      return mc.level != null && mc.level.dimension() == HageWorld.LEVEL && mc.player != null && mc.player.isAlive() && !mc.player.isSpectator();
   }

   private static long clockTick() {
      ClientLevel level = Minecraft.getInstance().level;
      return level == null ? 0L : level.getGameTime();
   }

   public static boolean active() {
      if (state != null && state.active() && state.startTick() != canceledStartTick && hage()) {
         long elapsed = clockTick() - state.startTick();
         return elapsed >= -20L && elapsed < RevchiCutsceneData.get().durationTicks();
      } else {
         return false;
      }
   }

   public static double seconds(float partial) {
      return active() && state != null ? Math.clamp(((float)(clockTick() - state.startTick()) + partial) / 20.0, 0.0, RevchiCutsceneData.get().duration) : 0.0;
   }

   @Nullable
   public static Vec3 origin() {
      return state == null ? null : state.origin();
   }

   @Nullable
   public static RevchiCutsceneData.CameraFrame currentFrame() {
      return active() ? frame : null;
   }

   public static String shot() {
      return active() && frame != null ? frame.shot() : "";
   }

   @Nullable
   public static RevchiCutsceneData.CameraFrame camera(Camera vanilla, float partial) {
      if (active() && state != null && vanilla.entity() == Minecraft.getInstance().player) {
         if (entryView == null) {
            Vec3 eye = vanilla.position();
            Vector3fc fwd = vanilla.forwardVector();
            Vec3 at = eye.add(fwd.x(), fwd.y(), fwd.z());
            double fov = vanilla.getFov() > 1.0F ? vanilla.getFov() : ((Integer)Minecraft.getInstance().options.fov().get()).intValue();
            entryView = new RevchiCutsceneData.View(eye, at, fov, vanilla.isDetached());
         }

         frame = RevchiCutsceneData.get().sample(seconds(partial), state.origin(), entryView);
         return frame;
      } else {
         frame = null;
         return null;
      }
   }

   public static boolean skippable() {
      return active() && state != null && state.skippable();
   }

   public static boolean preview() {
      return active() && state != null && state.preview();
   }

   public static boolean key(int action, KeyEvent key) {
      Minecraft mc = Minecraft.getInstance();
      if (active() && mc.gui.screen() == null && action != 0) {
         if (key.key() == 256 && action == 1) {
            if (skippable()) {
               skip();
            }

            return true;
         } else {
            return key.key() != 291 && key.key() != 300;
         }
      } else {
         return false;
      }
   }

   public static void skip() {
      if (state != null && state.skippable()) {
         canceledStartTick = state.startTick();
         if (Minecraft.getInstance().getConnection() != null) {
            ClientPacketDistributor.sendToServer(RevchiCutsceneCancelPayload.INSTANCE, new CustomPacketPayload[0]);
         }

         state = null;
         entryView = null;
         frame = null;
      }
   }

   private static void clear() {
      state = null;
      entryView = null;
      frame = null;
      canceledStartTick = Long.MIN_VALUE;
   }
}
