package net.arna.jcraft.common.entity.npc;

import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.tickable.JEnemies;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.level.Level;

public class DarbyYoungerEntity extends PathfinderMob {
   public DarbyYoungerEntity(Level world) {
      super((EntityType)JEntityTypeRegistry.DARBY_YOUNGER.get(), world);
      CommonStandComponent standData = JComponentPlatformUtils.getStandComponent(this);
      standData.setType((StandType)JStandTypeRegistry.ATUM.get());
      standData.setSkin(0);
      if (!world.isClientSide()) {
         JEnemies.add(this);
      }
   }

   public static Builder createDarbyYoungerAttributes() {
      return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 10.0).add(Attributes.MOVEMENT_SPEED, 0.5);
   }
}
