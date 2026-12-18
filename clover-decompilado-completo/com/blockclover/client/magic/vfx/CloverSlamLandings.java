package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverSwordAbility;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.SlamLandingPayload;
import java.util.Collection;
import java.util.LinkedHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

public final class CloverSlamLandings {
   private static final LinkedHashMap<CloverSlamLandings.Key, CloverSlamLandings.Landing> LANDED = new LinkedHashMap<>();

   private CloverSlamLandings() {
   }

   static void accept(SlamLandingPayload event) {
      ClientLevel level = Minecraft.getInstance().level;
      CastStartPayload p = event.cast();
      CloverSwordAbility sword = CloverSwordAbility.of(p.moveId());
      CloverMoveDef def = CloverMoveVfxRenderer.def(p.moveId());
      CloverVfxMove move = CloverMoveVfxRenderer.move(p.moveId());
      if (level != null
         && move != null
         && def != null
         && sword != null
         && sword.kind().equals("slam")
         && CloverCastRules.finite(event.feet())
         && event.tick() >= p.startTick()
         && !(level.getGameTime() - event.tick() > move.lastTick() - sword.arrival() + 1.0)) {
         CloverSlamLandings.Key key = new CloverSlamLandings.Key(p.entityId(), p.startTick());
         if (!LANDED.containsKey(key)) {
            CloverCastRig rig = CloverCastRig.of(p);
            if (rig != null) {
               Vec3 feet = event.feet();
               double yaw = Math.toRadians(p.yaw());
               CloverMoveCoreVfxSource source = new CloverMoveCoreVfxSource(def, rig, CloverMoveMotion.forMove(def), layer -> layer.start() >= sword.arrival());
               CloverActiveCasts.Cast cast = new CloverActiveCasts.Cast(
                  p.entityId(),
                  move,
                  source,
                  p.startTick(),
                  feet.x + Math.sin(yaw) * sword.distance(),
                  feet.y,
                  feet.z - Math.cos(yaw) * sword.distance(),
                  p.yaw()
               );
               if (LANDED.size() >= 32) {
                  LANDED.pollFirstEntry();
               }

               LANDED.put(key, new CloverSlamLandings.Landing(event, cast, sword.arrival()));
            }
         }
      }
   }

   public static Collection<CloverSlamLandings.Landing> active() {
      return LANDED.values();
   }

   static void sweep(long now) {
      LANDED.values().removeIf(l -> l.moveTick(now) > l.cast().move().lastTick() + 1.0);
   }

   static void conceal(int owner) {
      LANDED.keySet().removeIf(key -> key.entityId == owner);
   }

   static void clear() {
      LANDED.clear();
   }

   private record Key(int entityId, long start) {
   }

   public record Landing(SlamLandingPayload event, CloverActiveCasts.Cast cast, double arrival) {
      public double moveTick(double now) {
         return this.arrival + (now - this.event.tick());
      }
   }
}
