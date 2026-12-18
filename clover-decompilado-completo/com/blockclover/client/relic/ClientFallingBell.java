package com.blockclover.client.relic;

import com.blockclover.client.magic.vfx.FallingBellSource;
import com.blockclover.relic.net.FallingBellPayload;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientFallingBell {
   private static final long FORGET_AFTER = 400L;
   private static final Map<ClientFallingBell.Key, ClientFallingBell.Entry> STATES = new HashMap<>();

   private ClientFallingBell() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> e.register(FallingBellPayload.TYPE, (p, ctx) -> receive(p)));
      NeoForge.EVENT_BUS.addListener(e -> tick());
      NeoForge.EVENT_BUS.addListener(e -> STATES.clear());
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getLevel().isClientSide()) {
            STATES.clear();
         }
      });
   }

   @Nullable
   public static ClientFallingBell.Entry state(int caster, long castStart) {
      return STATES.get(new ClientFallingBell.Key(caster, castStart));
   }

   private static void receive(FallingBellPayload p) {
      ClientFallingBell.Key key = new ClientFallingBell.Key(p.caster(), p.castStart());
      if (p.gone()) {
         STATES.remove(key);
         FallingBellSource.drop(p.caster(), p.castStart());
      } else {
         double now = now();
         ClientFallingBell.Entry prev = STATES.get(key);
         Vec3 from = prev == null ? new Vec3(p.x(), p.y(), p.z()) : prev.spotAt(now);
         STATES.put(key, new ClientFallingBell.Entry(p, from, now));
         FallingBellSource.sync(p);
      }
   }

   private static void tick() {
      if (!STATES.isEmpty()) {
         ClientLevel level = Minecraft.getInstance().level;
         if (level != null) {
            long now = level.getGameTime();
            STATES.values().removeIf(entry -> now - entry.payload().castStart() > 400L);
            STATES.values().forEach(entry -> FallingBellSource.sync(entry.payload()));
         }
      }
   }

   public static double now() {
      Minecraft mc = Minecraft.getInstance();
      return mc.level == null ? 0.0 : (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
   }

   public record Entry(FallingBellPayload payload, Vec3 fromPos, double arrivedAt) {
      public Vec3 spotAt(double now) {
         Vec3 goal = new Vec3(this.payload.x(), this.payload.y(), this.payload.z());
         if (this.payload.locked()) {
            return goal;
         } else {
            double u = Math.clamp(now - this.arrivedAt, 0.0, 1.0);
            return this.fromPos.lerp(goal, u);
         }
      }
   }

   private record Key(int caster, long start) {
   }
}
