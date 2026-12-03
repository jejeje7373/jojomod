package net.arna.jcraft.common.entity;

import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.Level.ExplosionInteraction;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.Vec3;

public final class StandMeteorEntity extends Mob {
   private final Registry<Structure> structureRegistry;
   private static final ResourceLocation METEOR_LAND = JCraft.id("meteorite_land");
   private static final ResourceLocation METEOR_OCEAN = JCraft.id("meteorite_ocean");

   public StandMeteorEntity(Level level) {
      super((EntityType)JEntityTypeRegistry.STAND_METEOR.get(), level);
      if (level.isClientSide()) {
         this.structureRegistry = null;
      } else {
         this.structureRegistry = level.getServer().registryAccess().registryOrThrow(Registries.STRUCTURE);
         this.setDeltaMovement(this.random.nextDouble() - 0.5, -this.random.nextDouble() * 10.0, this.random.nextDouble() - 0.5);
      }
   }

   protected float getWaterSlowDown() {
      return 0.9F;
   }

   @NonNull
   public Vec3 getFluidFallingAdjustedMovement(double gravity, boolean isFalling, @NonNull Vec3 deltaMovement) {
      if (deltaMovement == null) {
         throw new NullPointerException("deltaMovement is marked non-null but is null");
      } else {
         return !isFalling
            ? deltaMovement
            : deltaMovement.subtract(RotationUtil.vecPlayerToWorld(0.0, gravity, 0.0, GravityChangerAPI.getGravityDirection(this)));
      }
   }

   public void tick() {
      super.tick();
      double x = this.getX();
      double y = this.getY();
      double z = this.getZ();
      if (this.level() instanceof ServerLevel serverLevel) {
         if (this.onGround()) {
            this.level().explode(this, x, y, z, 3.0F, ExplosionInteraction.TNT);
            Structure meteorStructure = this.isUnderWater()
               ? (Structure)this.structureRegistry.get(METEOR_OCEAN)
               : (Structure)this.structureRegistry.get(METEOR_LAND);
            if (meteorStructure == null) {
               JCraft.LOGGER.error("Meteor structure was null!");
            } else {
               placeStructure(meteorStructure, serverLevel, this.blockPosition());
            }

            this.discard();
         }
      } else {
         this.level()
            .addParticle(
               ParticleTypes.FLAME,
               false,
               x + this.random.nextDouble() * 4.0 - 2.0,
               y + this.random.nextDouble() * 4.0 - 2.0,
               z + this.random.nextDouble() * 4.0 - 2.0,
               this.getDeltaMovement().x,
               this.getDeltaMovement().y,
               this.getDeltaMovement().z
            );
      }
   }

   public boolean removeWhenFarAway(double distanceToClosestPlayerSquared) {
      return distanceToClosestPlayerSquared > 262144.0;
   }

   public int getAirSupply() {
      return this.getMaxAirSupply();
   }

   private static void placeStructure(Structure structure, ServerLevel serverLevel, BlockPos pos) {
      ChunkGenerator chunkGenerator = serverLevel.getChunkSource().getGenerator();
      StructureStart structureStart = structure.generate(
         serverLevel.registryAccess(),
         chunkGenerator,
         chunkGenerator.getBiomeSource(),
         serverLevel.getChunkSource().randomState(),
         serverLevel.getStructureManager(),
         serverLevel.getSeed(),
         new ChunkPos(pos),
         0,
         serverLevel,
         holder -> true
      );
      if (!structureStart.isValid()) {
         JCraft.LOGGER.warn("Invalid StructureStart for meteor; " + structureStart);
      } else {
         BoundingBox boundingBox = structureStart.getBoundingBox();
         ChunkPos chunkPos1 = new ChunkPos(SectionPos.blockToSectionCoord(boundingBox.minX()), SectionPos.blockToSectionCoord(boundingBox.minZ()));
         ChunkPos chunkPos2 = new ChunkPos(SectionPos.blockToSectionCoord(boundingBox.maxX()), SectionPos.blockToSectionCoord(boundingBox.maxZ()));
         if (!checkLoaded(serverLevel, chunkPos1, chunkPos2)) {
            return;
         }

         ChunkPos.rangeClosed(chunkPos1, chunkPos2)
            .forEach(
               chunkPos -> structureStart.placeInChunk(
                     serverLevel,
                     serverLevel.structureManager(),
                     chunkGenerator,
                     serverLevel.getRandom(),
                     new BoundingBox(
                        chunkPos.getMinBlockX(), serverLevel.getMinBuildHeight(), chunkPos.getMinBlockZ(), chunkPos.getMaxBlockX(), serverLevel.getMaxBuildHeight(), chunkPos.getMaxBlockZ()
                     ),
                     chunkPos
                  )
            );
      }
   }

   private static boolean checkLoaded(ServerLevel level, ChunkPos start, ChunkPos end) {
      return ChunkPos.rangeClosed(start, end).allMatch(chunkPos -> level.isLoaded(chunkPos.getWorldPosition()));
   }
}
