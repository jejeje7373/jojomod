package com.jojo.mod.cinematic;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Vector3f;

/**
 * Modo debug para /test_race_finale: proyecta particulas visibles en el servidor
 * sobre la curva Catmull-Rom y los waypoints del A* para inspeccionar visualmente
 * la ruta antes de iniciar la cinematica.
 */
@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE
)
public final class RaceFinaleRouteDebug {
   private static final class DebugPreview {
      final ResourceKey<Level> dimension;
      final RaceFinaleSpline spline;
      int remainingTicks;

      DebugPreview(ResourceKey<Level> dimension, RaceFinaleSpline spline, int remainingTicks) {
         this.dimension = dimension;
         this.spline = spline;
         this.remainingTicks = remainingTicks;
      }
   }

   private static final Map<UUID, DebugPreview> PREVIEWS = new ConcurrentHashMap<>();
   private static final DustParticleOptions PATH_GREEN = new DustParticleOptions(new Vector3f(0.15F, 1.00F, 0.35F), 1.65F);
   private static final DustParticleOptions WAYPOINT_GOLD = new DustParticleOptions(new Vector3f(1.00F, 0.85F, 0.15F), 2.10F);
   private static final DustParticleOptions FINISH_RED = new DustParticleOptions(new Vector3f(1.00F, 0.22F, 0.22F), 2.35F);

   private RaceFinaleRouteDebug() {
   }

   public static void show(ServerPlayer player, RaceFinaleSpline spline, int durationTicks) {
      if (player == null || spline == null) {
         return;
      }
      PREVIEWS.put(player.getUUID(), new DebugPreview(player.serverLevel().dimension(), spline, Math.max(20, durationTicks)));
      renderPreviewParticles(player.serverLevel(), player, spline);
   }

   public static void clear(ServerPlayer player) {
      if (player != null) {
         PREVIEWS.remove(player.getUUID());
      }
   }

   @SubscribeEvent
   public static void onServerTick(ServerTickEvent event) {
      if (event.phase != Phase.END || event.getServer() == null || PREVIEWS.isEmpty()) {
         return;
      }
      Iterator<Map.Entry<UUID, DebugPreview>> it = PREVIEWS.entrySet().iterator();
      while (it.hasNext()) {
         Map.Entry<UUID, DebugPreview> entry = it.next();
         DebugPreview preview = entry.getValue();
         preview.remainingTicks--;
         ServerPlayer player = event.getServer().getPlayerList().getPlayer(entry.getKey());
         if (preview.remainingTicks <= 0 || player == null || !player.serverLevel().dimension().equals(preview.dimension)) {
            it.remove();
            continue;
         }
         if (preview.remainingTicks % 6 == 0) {
            renderPreviewParticles(player.serverLevel(), player, preview.spline);
         }
      }
   }

   private static void renderPreviewParticles(ServerLevel level, ServerPlayer player, RaceFinaleSpline spline) {
      double len = spline.getTotalLength();
      double step = Math.max(1.6, len / 110.0);
      for (double d = 0.0; d <= len; d += step) {
         Vec3 p = spline.sampleByDistance(d).pos();
         if (p.distanceToSqr(player.position()) <= 256.0 * 256.0) {
            double y = RaceFinaleTerrainSampler.snapGroundY(level, p.x, p.z, p.y, 4);
            level.sendParticles(player, PATH_GREEN, true, p.x, y + 0.75, p.z, 1, 0.0, 0.0, 0.0, 0.0);
         }
      }

      List<Vec3> wps = spline.getControlPoints();
      for (int i = 0; i < wps.size(); i++) {
         Vec3 wp = wps.get(i);
         if (wp.distanceToSqr(player.position()) > 256.0 * 256.0) {
            continue;
         }
         double y = RaceFinaleTerrainSampler.snapGroundY(level, wp.x, wp.z, wp.y, 4);
         if (i == wps.size() - 1) {
            for (double h = 0.6; h <= 4.5; h += 0.9) {
               level.sendParticles(player, FINISH_RED, true, wp.x, y + h, wp.z, 1, 0.05, 0.05, 0.05, 0.0);
            }
         } else {
            level.sendParticles(player, WAYPOINT_GOLD, true, wp.x, y + 0.85, wp.z, 1, 0.0, 0.0, 0.0, 0.0);
            level.sendParticles(player, ParticleTypes.END_ROD, true, wp.x, y + 1.85, wp.z, 1, 0.0, 0.0, 0.0, 0.0);
         }
      }
   }
}
