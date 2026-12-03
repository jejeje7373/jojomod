package net.arna.jcraft.client.model.entity.stand;

import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.entity.stand.KingCrimsonEntity;

public class KingCrimsonModel extends StandEntityModel<KingCrimsonEntity> {
   public KingCrimsonModel() {
      super((StandType)JStandTypeRegistry.KING_CRIMSON.get());
   }
}
