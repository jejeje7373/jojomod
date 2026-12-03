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

public class PetshopEntity extends PathfinderMob {
   public PetshopEntity(Level world) {
      super((EntityType)JEntityTypeRegistry.PETSHOP.get(), world);
      CommonStandComponent standData = JComponentPlatformUtils.getStandComponent(this);
      standData.setType((StandType)JStandTypeRegistry.HORUS.get());
      standData.setSkin(0);
      if (!world.isClientSide()) {
         JEnemies.add(this);
      }
   }

   public static Builder createPetshopAttributes() {
      return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 10.0).add(Attributes.FLYING_SPEED, 1.0).add(Attributes.MOVEMENT_SPEED, 0.375);
   }
}
