package com.blockclover.client.magic;

import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.network.CastStartPayload;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class ClientSekkeSeat {
   private ClientSekkeSeat() {
   }

   public static Vec3 eye(Entity holder, float partial) {
      long now = holder.level().getGameTime();
      CastStartPayload cast = ClientCasts.active(holder.getId(), now);
      return cast != null && "sekke_shooting_star".equals(cast.moveId())
         ? eye(cast, ClientCasts.poseTick(cast, (float)(now - cast.startTick()) + partial))
         : Vec3.ZERO;
   }

   public static Vec3 eye(@Nullable CastStartPayload cast, double poseTick) {
      if (cast != null && "sekke_shooting_star".equals(cast.moveId())) {
         CloverMoveDef def = CloverMoveVfxRenderer.def(cast.moveId());
         double[] eye = def == null ? null : def.rideEye(poseTick);
         if (eye == null) {
            return Vec3.ZERO;
         } else {
            double z = eye[2] + CloverSekkeKit.page("sekke_shooting_star").ride().distance(poseTick, 0);
            double yaw = Math.toRadians(cast.yaw());
            double c = Math.cos(yaw);
            double s = Math.sin(yaw);
            return new Vec3(-c * eye[0] + s * z, eye[1], -s * eye[0] - c * z);
         }
      } else {
         return Vec3.ZERO;
      }
   }
}
