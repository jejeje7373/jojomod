package net.arna.jcraft.common.util;

import net.arna.jcraft.api.component.living.CommonBombTrackerComponent;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.SheerHeartAttackEntity;
import net.arna.jcraft.common.entity.projectile.BlockProjectile;
import net.arna.jcraft.common.entity.stand.AbstractPurpleHazeEntity;
import net.arna.jcraft.common.entity.stand.HGEntity;
import net.arna.jcraft.common.entity.stand.MetallicaEntity;
import net.arna.jcraft.common.entity.stand.WhiteSnakeEntity;
import net.arna.jcraft.common.entity.vehicle.AbstractGroundVehicleEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;

public interface IClientEntityHandler {
   void bombTrackerParticleTick(Entity var1, CommonBombTrackerComponent.BombData var2);

   void standEntityClientTick(StandEntity<?, ?> var1);

   void whiteSnakeRemoteClientTick(WhiteSnakeEntity var1);

   void hierophantGreenRemoteClientTick(HGEntity var1);

   void purpleHazeRemoteClientTick(AbstractPurpleHazeEntity<?, ?> var1);

   void sheerHeartAttackEntityTick(SheerHeartAttackEntity var1);

   void displayMetallicaAura(MetallicaEntity var1);

   void vehicleMovementTick(AbstractGroundVehicleEntity var1);

   void spawnGroundedMoshParticles(AbstractArrow var1);

   void blockProjectileTick(BlockProjectile var1);
}
