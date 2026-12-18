package com.blockclover.client.relic;

import com.blockclover.client.magic.vfx.CrimsonBloodthornSource;
import com.blockclover.relic.net.CrimsonBloodthornPayload;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientCrimsonBloodthorn {
   private static final long FORGET_AFTER = 240L;
   private static final Map<ClientCrimsonBloodthorn.Key, ClientCrimsonBloodthorn.Entry> STATES = new HashMap<>();

   private ClientCrimsonBloodthorn() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> e.register(CrimsonBloodthornPayload.TYPE, (p, ctx) -> receive(p)));
      NeoForge.EVENT_BUS.addListener(e -> tick());
      NeoForge.EVENT_BUS.addListener(e -> STATES.clear());
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getLevel().isClientSide()) {
            STATES.clear();
         }
      });
   }

   @Nullable
   public static ClientCrimsonBloodthorn.Entry state(int caster, long castStart) {
      return STATES.get(new ClientCrimsonBloodthorn.Key(caster, castStart));
   }

   private static void receive(CrimsonBloodthornPayload p) {
      ClientCrimsonBloodthorn.Key key = new ClientCrimsonBloodthorn.Key(p.caster(), p.castStart());
      if (p.gone()) {
         STATES.remove(key);
         CrimsonBloodthornSource.drop(p.caster(), p.castStart());
      } else {
         double now = now();
         ClientCrimsonBloodthorn.Entry prev = STATES.get(key);
         int n = p.count();
         Vec3[] from = new Vec3[n];

         for (int i = 0; i < n; i++) {
            Vec3 goal = new Vec3(p.x()[i], p.y()[i], p.z()[i]);
            Vec3 old = prev == null ? null : prev.ringAt(i, now);
            from[i] = old == null ? goal : old;
         }

         STATES.put(key, new ClientCrimsonBloodthorn.Entry(p, from, now));
         CrimsonBloodthornSource.sync(p);
      }
   }

   private static void tick() {
      if (!STATES.isEmpty()) {
         ClientLevel level = Minecraft.getInstance().level;
         if (level != null) {
            long now = level.getGameTime();
            STATES.values().removeIf(entry -> now - entry.payload().castStart() > 240L);
            STATES.values().forEach(entry -> CrimsonBloodthornSource.sync(entry.payload()));
         }
      }
   }

   public static double now() {
      Minecraft mc = Minecraft.getInstance();
      return mc.level == null ? 0.0 : (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
   }

   public record Entry(CrimsonBloodthornPayload payload, Vec3[] fromPos, double arrivedAt) {
      public int count() {
         return this.payload.count();
      }

      public int hitMask() {
         return this.payload.hitMask();
      }

      @Nullable
      public Vec3 ringAt(int v, double now) {
         if (v >= 0 && v < this.payload.count()) {
            Vec3 goal = new Vec3(this.payload.x()[v], this.payload.y()[v], this.payload.z()[v]);
            if (!this.payload.locked() && v < this.fromPos.length && this.fromPos[v] != null) {
               double u = Math.clamp(now - this.arrivedAt, 0.0, 1.0);
               return this.fromPos[v].lerp(goal, u);
            } else {
               return goal;
            }
         } else {
            return null;
         }
      }
   }

   private record Key(int caster, long start) {
   }
}
