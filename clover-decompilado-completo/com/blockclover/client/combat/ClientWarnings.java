package com.blockclover.client.combat;

import com.blockclover.combat.WarningMotion;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import org.jspecify.annotations.Nullable;

public final class ClientWarnings {
   private static final int MAX_TRACKS = 256;
   private static final double STALE_TICKS = 240.0;
   private static final double EPS = 1.0E-6;
   private static final LinkedHashMap<ClientWarnings.Key, ClientWarnings.Track> TRACKS = new LinkedHashMap<>();
   private static final boolean AUDIT = Boolean.getBoolean("blockclover.clientAudit");
   private static final boolean SNAP = AUDIT && "true".equals(System.getenv("CLOVER_QA_WARNING_SNAP"));
   private static long clientTicks;
   private static double maxClock;
   private static boolean registered;
   @Nullable
   private static ClientWarnings.Observer observer;
   private static final WarningMotion.Ground LEVEL_GROUND = (x, z, hint) -> {
      ClientLevel level = Minecraft.getInstance().level;
      return level == null ? hint : ClientTells.ground(level, x, z, hint);
   };

   private ClientWarnings() {
   }

   public static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(Pre.class, event -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && !mc.isPaused()) {
               clientTicks++;
            }
         });
         NeoForge.EVENT_BUS.addListener(LoggingOut.class, event -> clear());
         NeoForge.EVENT_BUS.addListener(Unload.class, event -> {
            if (event.getLevel().isClientSide()) {
               clear();
            }
         });
      }
   }

   public static double clock(float partialTick) {
      double raw = (double)clientTicks + partialTick;
      if (Double.isFinite(raw) && raw > maxClock) {
         maxClock = raw;
      }

      return maxClock;
   }

   public static double now() {
      Minecraft mc = Minecraft.getInstance();
      return mc != null && mc.level != null ? clock(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)) : Math.max(maxClock, (double)clientTicks);
   }

   public static void observe(@Nullable ClientWarnings.Observer obs) {
      observer = obs;
   }

   public static void sample(int casterId, long castStart, String key, double sampleTick, Vec3 origin, double yawDeg, double size, double size2, boolean locked) {
      sample(casterId, castStart, key, sampleTick, now(), origin, yawDeg, size, size2, locked);
   }

   public static void sample(
      int casterId, long castStart, String key, double sampleTick, double arrive, Vec3 origin, double yawDeg, double size, double size2, boolean locked
   ) {
      if (origin != null
         && origin.isFinite()
         && Double.isFinite(sampleTick)
         && Double.isFinite(arrive)
         && Double.isFinite(yawDeg)
         && Double.isFinite(size)
         && Double.isFinite(size2)) {
         ClientWarnings.Key k = new ClientWarnings.Key(casterId, castStart, key);
         ClientWarnings.Track track = TRACKS.get(k);
         if (track != null && !track.samples.isEmpty()) {
            WarningMotion.Sample last = track.samples.getLast();
            if (last.locked() || sampleTick < last.tick() - 1.0E-6) {
               return;
            }
         }

         if (track == null) {
            prune(arrive);
            if (TRACKS.size() >= 256) {
               TRACKS.pollFirstEntry();
            }

            track = new ClientWarnings.Track(arrive);
            TRACKS.put(k, track);
         }

         track.lastTouch = arrive;
         track.goneAt = Double.POSITIVE_INFINITY;
         ArrayList<WarningMotion.Sample> list = track.samples;
         WarningMotion.Sample next = new WarningMotion.Sample(
            sampleTick, arrive, origin.x, origin.y, origin.z, yawDeg, Math.max(0.0, size), Math.max(0.0, size2), locked
         );
         if (!list.isEmpty()) {
            WarningMotion.Sample last = list.getLast();
            if (sampleTick <= last.tick() + 1.0E-6) {
               list.set(list.size() - 1, next);
            } else {
               list.add(next);
               if (list.size() > 8) {
                  list.removeFirst();
               }
            }
         } else {
            list.add(next);
         }
      }
   }

   @Nullable
   public static WarningMotion.State drawn(int casterId, long castStart, String key, double now) {
      return drawn(casterId, castStart, key, now, LEVEL_GROUND);
   }

   @Nullable
   public static WarningMotion.State drawnAir(int casterId, long castStart, String key, double now) {
      return drawn(casterId, castStart, key, now, WarningMotion.AIRBORNE);
   }

   @Nullable
   public static WarningMotion.State drawn(int casterId, long castStart, String key, double now, @Nullable WarningMotion.Ground ground) {
      ClientWarnings.Key k = new ClientWarnings.Key(casterId, castStart, key);
      ClientWarnings.Track track = TRACKS.get(k);
      if (track != null && !track.samples.isEmpty()) {
         Minecraft mc = Minecraft.getInstance();
         ClientLevel level = mc == null ? null : mc.level;
         if (level != null && level.getEntity(casterId) == null) {
            if (Double.isInfinite(track.goneAt)) {
               track.goneAt = now;
            }
         } else if (level != null) {
            track.goneAt = Double.POSITIVE_INFINITY;
         }

         if (now >= track.goneAt + 4.0) {
            TRACKS.remove(k);
            return null;
         } else {
            track.lastTouch = now;
            WarningMotion.State state = WarningMotion.drawn(track.samples, now, track.seenAt, track.goneAt, ground);
            if (SNAP) {
               WarningMotion.Sample raw = track.samples.getLast();
               state = new WarningMotion.State(
                  raw.x(),
                  ground == null ? raw.y() : ground.y(raw.x(), raw.z(), raw.y()),
                  raw.z(),
                  raw.yaw(),
                  raw.size(),
                  raw.size2(),
                  state.alpha(),
                  raw.locked()
               );
            }

            if (AUDIT && observer != null) {
               observer.drawn(casterId, castStart, key, now, state);
            }

            return state;
         }
      } else {
         return null;
      }
   }

   public static double renderTick(int casterId, long castStart, String key, double now) {
      ClientWarnings.Track track = TRACKS.get(new ClientWarnings.Key(casterId, castStart, key));
      return track != null && !track.samples.isEmpty() ? WarningMotion.renderTick(track.samples, now, track.goneAt) : Double.NaN;
   }

   public static boolean has(int casterId, long castStart, String key) {
      ClientWarnings.Track track = TRACKS.get(new ClientWarnings.Key(casterId, castStart, key));
      return track != null && !track.samples.isEmpty();
   }

   @Nullable
   public static WarningMotion.Sample latestSample(int casterId, long castStart, String key) {
      ClientWarnings.Track track = TRACKS.get(new ClientWarnings.Key(casterId, castStart, key));
      return track != null && !track.samples.isEmpty() ? track.samples.getLast() : null;
   }

   public static void drop(int casterId, long castStart, String key) {
      TRACKS.remove(new ClientWarnings.Key(casterId, castStart, key));
   }

   public static void dropCaster(int casterId) {
      TRACKS.keySet().removeIf(k -> k.casterId() == casterId);
   }

   public static void clear() {
      TRACKS.clear();
      clientTicks = 0L;
      maxClock = 0.0;
   }

   private static void prune(double now) {
      Iterator<Entry<ClientWarnings.Key, ClientWarnings.Track>> it = TRACKS.entrySet().iterator();

      while (it.hasNext()) {
         ClientWarnings.Track tr = it.next().getValue();
         if (now - tr.lastTouch > 240.0 || now >= tr.goneAt + 4.0) {
            it.remove();
         }
      }
   }

   private record Key(int casterId, long castStart, String key) {
   }

   @FunctionalInterface
   public interface Observer {
      void drawn(int var1, long var2, String var4, double var5, WarningMotion.State var7);
   }

   private static final class Track {
      final ArrayList<WarningMotion.Sample> samples = new ArrayList<>(8);
      final double seenAt;
      double goneAt = Double.POSITIVE_INFINITY;
      double lastTouch;

      Track(double seenAt) {
         this.seenAt = seenAt;
         this.lastTouch = seenAt;
      }
   }
}
