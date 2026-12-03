package net.arna.jcraft.client.gravity.util;

import java.util.Optional;
import net.arna.jcraft.api.component.entity.CommonGravityComponent;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

public class NetworkUtilClient {
   public static Optional<CommonGravityComponent> getGravityComponent(Minecraft client, int entityId) {
      if (client.level == null) {
         return Optional.empty();
      } else {
         Entity entity = client.level.getEntity(entityId);
         return entity == null ? Optional.empty() : Optional.ofNullable(GravityChangerAPI.getGravityComponent(entity));
      }
   }
}
