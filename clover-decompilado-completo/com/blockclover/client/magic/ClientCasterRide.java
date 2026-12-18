package com.blockclover.client.magic;

import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.magic.vfx.CloverMoveCoreVfxSource;
import com.blockclover.magic.CasterRideRules;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.network.CastStartPayload;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class ClientCasterRide {
   private ClientCasterRide() {
   }

   public static Vec3 offset(LivingEntity caster, float partial) {
      CloverActiveCasts.Cast cast = CloverActiveCasts.get(caster.getId());
      if (cast != null && cast.source() instanceof CloverMoveCoreVfxSource source && source.move().ride() != null && source.move().ride().figure()) {
         CastStartPayload start = ClientCasts.current(caster.getId(), cast.startTick(), cast.move().id());
         if (start == null) {
            return Vec3.ZERO;
         } else {
            CloverMoveSpace axes = new CloverMoveSpace(0.0, 0.0, 0.0, start.yaw());
            return CasterRideRules.offset(
               tick -> {
                  double[] at = source.move().ride().at(source.move(), tick, source.env(), source.motion());
                  if (at == null) {
                     return null;
                  } else {
                     double[] w = axes.toWorld(at);
                     return new Vec3(w[0], w[1], w[2]);
                  }
               },
               cast.tick(caster.level().getGameTime(), partial),
               source.move().lastTick(),
               start.origin(),
               caster.getPositionCodec().getBase(),
               caster.getPosition(partial)
            );
         }
      } else {
         return Vec3.ZERO;
      }
   }
}
