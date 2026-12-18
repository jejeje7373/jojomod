package com.blockclover.client.exam;

import com.blockclover.BlockClover;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.cutscene.ClientOverlookCutscene;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class ClientKikka {
   private static final Identifier LAYER = BlockClover.id("kikka_exam");
   private static final Vector4f GATE_SKY = new Vector4f(0.7058824F, 0.8039216F, 0.85490197F, 1.0F);
   private static final Vector4f ARENA_SKY = new Vector4f(0.6431373F, 0.7764706F, 0.84705883F, 1.0F);
   private static KikkaCamera.Rails rails;
   private static KikkaCamera.Rail rail;
   private static KikkaCamera.Frame frame;
   private static String scene = "";
   private static double startTick;
   private static long requestedAt;

   private ClientKikka() {
   }

   public static void register(IEventBus bus) {
      bus.addListener(KikkaScenery::register);
      bus.addListener(KikkaCast::register);
      bus.addListener(AddClientReloadListenersEvent.class, e -> e.addListener(LAYER, (ResourceManagerReloadListener)resources -> release()));
      bus.addListener(RegisterGuiLayersEvent.class, e -> e.registerAboveAll(LAYER, (gui, delta) -> {
         if (active()) {
            KikkaSceneHud.draw(gui, scene, seconds(delta.getGameTimeDeltaPartialTick(false)), 0.0);
         } else {
            KikkaSceneHud.loading(gui, rail != null && System.nanoTime() - requestedAt > 400000000L);
         }
      }));
      IEventBus events = NeoForge.EVENT_BUS;
      events.addListener(ClientKikka::commands);
      events.addListener(ClientKikka::tick);
      events.addListener(EventPriority.LOWEST, ClientKikka::render);
      events.addListener(Pre.class, e -> {
         if (active() && !e.getName().equals(LAYER)) {
            e.setCanceled(true);
         }
      });
      events.addListener(EventPriority.HIGHEST, RenderHandEvent.class, e -> {
         if (active()) {
            e.setCanceled(true);
         }
      });
      events.addListener(EventPriority.HIGHEST, InteractionKeyMappingTriggered.class, e -> {
         if (active()) {
            e.setSwingHand(false);
            e.setCanceled(true);
         }
      });
      events.addListener(SelectMusicEvent.class, e -> {
         if (active()) {
            e.overrideMusic(null);
         }
      });
      events.addListener(LoggingOut.class, e -> release());
      events.addListener(Unload.class, e -> {
         if (e.getLevel().isClientSide()) {
            release();
         }
      });
   }

   private static void commands(RegisterClientCommandsEvent e) {
      e.getDispatcher()
         .register(
            (LiteralArgumentBuilder)Commands.literal("blockclover")
               .then(
                  ((LiteralArgumentBuilder)Commands.literal("kikka")
                        .then(
                           ((LiteralArgumentBuilder)Commands.literal("play").then(Commands.literal("arrival").executes(ctx -> play("arrival"))))
                              .then(Commands.literal("arena").executes(ctx -> play("arena")))
                        ))
                     .then(Commands.literal("stop").executes(ctx -> {
                        stop();
                        return 1;
                     }))
               )
         );
   }

   private static int play(String selected) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null
         && mc.player != null
         && mc.player.isAlive()
         && !ClientCeremony.active()
         && !ClientRevchiCutscene.active()
         && !ClientOverlookCutscene.active()) {
         stop();

         try {
            if (rails == null) {
               rails = KikkaCamera.load(mc.getResourceManager());
            }

            scene = selected;
            rail = selected.equals("arrival") ? rails.arrival() : rails.arena();
            requestedAt = System.nanoTime();
            KikkaScenery.prepare(selected);
            KikkaCast.prepare();
            return 1;
         } catch (RuntimeException | IOException var3) {
            failed(var3);
            return 0;
         }
      } else {
         if (mc.player != null) {
            mc.player.sendSystemMessage(Component.translatable("blockclover.kikka.unavailable"));
         }

         return 0;
      }
   }

   public static boolean active() {
      return frame != null;
   }

   public static String scene() {
      return scene;
   }

   public static String shot() {
      return frame == null ? "" : frame.shot();
   }

   public static Vec3 eye() {
      return frame == null ? Vec3.ZERO : frame.eye();
   }

   public static Vec3 direction() {
      return frame == null ? Vec3.ZERO : frame.direction();
   }

   public static float fov() {
      return frame == null ? 0.0F : frame.fov();
   }

   public static double seconds(float partial) {
      ClientLevel level = Minecraft.getInstance().level;
      return active() && level != null ? Math.clamp(((float)level.getGameTime() + partial - startTick) / 20.0, 0.0, rail.duration()) : 0.0;
   }

   private static void render(AfterLevel e) {
      Minecraft mc = Minecraft.getInstance();
      if (rail != null && mc.player != null && mc.level != null) {
         RenderTarget target = mc.gameRenderer.mainRenderTarget();
         if (target.getColorTexture() != null && target.getDepthTexture() != null) {
            try {
               float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
               if (!active()) {
                  boolean sceneryReady = KikkaScenery.ready();
                  boolean castReady = KikkaCast.prepare();
                  if (!sceneryReady || !castReady) {
                     if (System.nanoTime() - requestedAt > 90000000000L) {
                        throw new IllegalStateException("Timed out preparing Kikka scenery or cast");
                     }

                     return;
                  }

                  startTick = (double)mc.level.getGameTime() + partial;
                  frame = rail.sample(0.0);
                  KikkaSceneAudio.update(scene);
               }

               double time = seconds(partial);
               frame = rail.sample(time);
               boolean arrival = scene.equals("arrival");
               GpuDevice device = RenderSystem.getDevice();
               device.createCommandEncoder()
                  .clearColorAndDepthTextures(target.getColorTexture(), arrival ? GATE_SKY : ARENA_SKY, target.getDepthTexture(), 0.0);
               Vec3 d = frame.direction();
               String stageHeight = frame.shot();

               float near = switch (stageHeight) {
                  case "capital" -> 256.0F;
                  case "rooftops" -> 8.0F;
                  default -> 0.12F;
               };
               int stageHeight = target.width < target.height && target.width <= 760 ? target.width : target.height;
               double stageAspect = (double)target.width / stageHeight;
               double fit = frame.shot().equals("capital") ? Math.max(1.0, 1.52 / stageAspect) : 1.0;
               double verticalFov = 2.0 * Math.atan(Math.tan(Math.toRadians(frame.fov()) / 2.0) * fit * target.height / stageHeight);
               Matrix4f clip = new Matrix4f()
                  .setPerspective(
                     (float)verticalFov,
                     (float)target.width / Math.max(1, target.height),
                     arrival ? 13500.0F : 650.0F,
                     near,
                     device.getDeviceInfo().isZZeroToOne()
                  )
                  .lookAlong((float)d.x, (float)d.y, (float)d.z, 0.0F, 1.0F, 0.0F);
               KikkaScenery.draw(scene, frame.shot(), clip, frame.eye());
               KikkaCast.draw(!arrival, time, clip, frame.eye());
            } catch (RuntimeException var18) {
               failed(var18);
            }
         }
      }
   }

   private static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Pre e) {
      if (rail != null) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player == null
            || mc.level == null
            || !mc.player.isAlive()
            || ClientCeremony.active()
            || ClientRevchiCutscene.active()
            || ClientOverlookCutscene.active()
            || seconds(0.0F) >= rail.duration()) {
            stop();
         } else if (active()) {
            KikkaSceneAudio.update(scene);
         }
      }
   }

   public static boolean key(int action, KeyEvent key) {
      if (rail != null && action != 0 && Minecraft.getInstance().gui.screen() == null) {
         if (key.key() == 256 && action == 1) {
            stop();
            return true;
         } else {
            Options options = Minecraft.getInstance().options;
            return active() && !options.keyCommand.matches(key) && !options.keyChat.matches(key) && key.key() != 291 && key.key() != 300;
         }
      } else {
         return false;
      }
   }

   private static void failed(Exception ex) {
      BlockClover.LOGGER.error("Could not play Kikka scene {}", scene, ex);
      release();
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         player.sendSystemMessage(Component.translatable("blockclover.kikka.load_failed"));
      }
   }

   private static void stop() {
      if (rail != null) {
         KikkaScenery.close();
         KikkaCast.close();
      }

      scene = "";
      rail = null;
      frame = null;
      KikkaSceneHud.clear();
      KikkaSceneAudio.stop();
   }

   private static void release() {
      stop();
      rails = null;
   }
}
