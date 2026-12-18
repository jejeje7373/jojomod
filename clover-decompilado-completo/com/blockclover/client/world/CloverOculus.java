package com.blockclover.client.world;

import com.blockclover.BlockClover;
import com.blockclover.registry.CloverBlocks;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector2fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

public final class CloverOculus {
   private static final Matrix4f MODEL_VIEW = new Matrix4f();
   private static final boolean AUDITING = Boolean.getBoolean("blockclover.clientAudit");
   private static CloverOculus.Seal seal;
   private static long firstTick = Long.MIN_VALUE;
   private static double sampleTime = -1.0;
   private static boolean halo = true;
   private static boolean rays = true;
   private static boolean dust = true;
   private static CloverOculus.OcclusionProbe qaProbe;

   private CloverOculus() {
   }

   public static void register(IEventBus modBus) {
      seal = loadSeal();
      modBus.addListener(CloverOculusVolume::register);
      modBus.addListener(CloverOculusMotes::registerReloadListener);
      modBus.addListener(CloverOculus::onReload);
      NeoForge.EVENT_BUS.addListener(CloverOculus::draw);
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, event -> release());
      NeoForge.EVENT_BUS.addListener(Unload.class, event -> {
         if (event.getLevel().isClientSide()) {
            release();
         }
      });
   }

   private static CloverOculus.Seal loadSeal() {
      String path = "/data/blockclover/hage/world/oculus.json";

      try {
         CloverOculus.Seal var5;
         try (InputStreamReader reader = new InputStreamReader(
               Objects.requireNonNull(CloverOculus.class.getResourceAsStream(path), path), StandardCharsets.UTF_8
            )) {
            JsonObject marker = JsonParser.parseReader(reader).getAsJsonObject();
            Vector3f min = vec3(marker, "min");
            Vector3f max = vec3(marker, "max");
            var5 = new CloverOculus.Seal(
               new BlockPos(marker.get("x").getAsInt(), marker.get("y").getAsInt(), marker.get("z").getAsInt()),
               marker.get("turn").getAsInt(),
               marker.get("sourceOffsetY").getAsFloat(),
               vec2(marker, "upperLeaf"),
               vec2(marker, "podium"),
               vec2(marker, "bottomScale"),
               vec2(marker, "fadeRange"),
               new Vector3f(min).add(max).mul(0.5F),
               new Vector3f(max).sub(min).mul(0.5F)
            );
         }

         return var5;
      } catch (IOException var8) {
         throw new UncheckedIOException(var8);
      }
   }

   private static Vector2f vec2(JsonObject marker, String key) {
      JsonArray v = marker.getAsJsonArray(key);
      return new Vector2f(v.get(0).getAsFloat(), v.get(1).getAsFloat());
   }

   private static Vector3f vec3(JsonObject marker, String key) {
      JsonArray v = marker.getAsJsonArray(key);
      return new Vector3f(v.get(0).getAsFloat(), v.get(1).getAsFloat(), v.get(2).getAsFloat());
   }

   private static void onReload(AddClientReloadListenersEvent event) {
      event.addListener(BlockClover.id("oculus_render_resources"), (ResourceManagerReloadListener)manager -> CloverOculusVolume.close());
   }

   private static void release() {
      firstTick = Long.MIN_VALUE;
      qaProbe = null;
      CloverOculusVolume.close();
   }

   private static void draw(AfterLevel event) {
      if (AUDITING && qaProbe != null) {
         CloverOculus.OcclusionProbe probe = qaProbe;
         qaProbe = null;
         probe.before().run();
         drawTower(event);
         probe.after().run();
      } else {
         drawTower(event);
      }
   }

   private static void drawTower(AfterLevel event) {
      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      if (level != null && level.dimension() == HageWorld.LEVEL) {
         CameraRenderState camera = event.getLevelRenderState().cameraRenderState;
         BlockPos pos = seal.block();
         double dx = pos.getX() + 0.5 - camera.pos.x;
         double dy = pos.getY() + seal.sourceOffsetY() - camera.pos.y;
         double dz = pos.getZ() + 0.5 - camera.pos.z;
         double radius2 = dx * dx + dz * dz;
         if (!(dy <= 0.0)
            && !(dy > 160.0)
            && !(radius2 > 25600.0)
            && level.hasChunkAt(pos)
            && level.getBlockState(pos).is((Block)CloverBlocks.BY_ID.get("oculus_inlay").get())) {
            long tick = level.getGameTime();
            if (firstTick == Long.MIN_VALUE) {
               firstTick = tick;
            }

            float seconds = sampleTime >= 0.0
               ? (float)sampleTime
               : (float)(((float)(tick - firstTick) + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)) / 20.0);
            float hallFade = (1.0F - smoothStep(22.0, 30.0, Math.sqrt(radius2))) * (1.0F - smoothStep(0.5, 5.0, -dy)) * smoothStep(-100.0, -95.0, -dy);
            MODEL_VIEW.set(event.getModelViewMatrix()).translate((float)dx, (float)dy, (float)dz).rotateY((float)(-seal.turn() * Math.PI / 2.0));
            CloverOculusVolume.draw(mc, camera.projectionMatrix, MODEL_VIEW, seconds, hallFade, halo, rays, dust, seal);
         }
      }
   }

   private static float smoothStep(double low, double high, double value) {
      double t = Math.clamp((value - low) / (high - low), 0.0, 1.0);
      return (float)(t * t * (3.0 - 2.0 * t));
   }

   public static void setQaEffects(boolean drawHalo, boolean drawRays, boolean drawDust, double seconds) {
      if (AUDITING) {
         sampleTime = seconds;
         halo = seconds < 0.0 || drawHalo;
         rays = seconds < 0.0 || drawRays;
         dust = seconds < 0.0 || drawDust;
      }
   }

   public static void setQaOcclusionProbe(Runnable before, Runnable after) {
      if (AUDITING) {
         qaProbe = new CloverOculus.OcclusionProbe(before, after);
      }
   }

   private record OcclusionProbe(Runnable before, Runnable after) {
   }

   record Seal(
      BlockPos block,
      int turn,
      float sourceOffsetY,
      Vector2fc upperLeaf,
      Vector2fc podium,
      Vector2fc bottomScale,
      Vector2fc fadeRange,
      Vector3fc centre,
      Vector3fc halfSize
   ) {
   }
}
