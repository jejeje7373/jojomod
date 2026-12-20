package com.jojo.mod.worldgen;

import com.jojo.mod.mob.BuildingType;
import com.jojo.mod.mob.FukoEntity;
import com.jojo.mod.mob.FukoSupport;
import com.jojo.mod.mob.GyroZeppeliEntity;
import com.jojo.mod.mob.HabitantRole;
import com.jojo.mod.mob.ModCustomMobs;
import com.jojo.mod.mob.SbrRegistrarEntity;
import com.jojo.mod.mob.SbrStableMasterEntity;
import com.jojo.mod.mob.StevenSteelEntity;
import com.jojo.mod.mob.YefriEntity;
import com.jojo.mod.registry.ModStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

public final class SbrStartVillageCorePiece extends TemplateStructurePiece {
   private static final ResourceLocation CORE_TEMPLATE = new ResourceLocation("jojo", "silverton");
   /** Street-level spawn spots inside silverton.nbt; index 0 is the race start plaza. */
   public static final int[][] SPOTS = new int[][]{
      {78, 15, 92}, {70, 15, 87}, {63, 15, 93}, {73, 15, 64}, {58, 15, 85}, {98, 15, 50}, {60, 16, 61}, {119, 15, 47},
      {103, 15, 42}, {126, 15, 40}, {153, 17, 62}, {99, 16, 29}, {38, 17, 67}, {36, 16, 113}, {59, 16, 39}, {90, 16, 26},
      {126, 15, 31}, {150, 15, 48}, {119, 16, 158}, {37, 17, 58}, {97, 16, 20}, {25, 17, 108}, {123, 16, 22}, {133, 16, 25}
   };
   public static final int SIZE_X = 192;
   public static final int SIZE_Z = 272;
   public static final int STREET_LOCAL_Y = 15;

   private final Rotation rotation;

   public SbrStartVillageCorePiece(StructureTemplateManager manager, BlockPos pos, Rotation rotation) {
      super(
         ModStructures.SBR_START_CORE_PIECE.get(),
         0,
         manager,
         CORE_TEMPLATE,
         CORE_TEMPLATE.toString(),
         createSettings(rotation),
         pos
      );
      this.rotation = rotation;
   }

   public SbrStartVillageCorePiece(StructurePieceSerializationContext ctx, CompoundTag tag) {
      super(
         ModStructures.SBR_START_CORE_PIECE.get(),
         tag,
         ctx.structureTemplateManager(),
         rl -> createSettings(Rotation.valueOf(tag.getString("Rot")))
      );
      this.rotation = Rotation.valueOf(tag.getString("Rot"));
   }

   private static StructurePlaceSettings createSettings(Rotation rot) {
      return new StructurePlaceSettings()
         .setRotation(rot)
         .setIgnoreEntities(true)
         .addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK);
   }

   @Override
   protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
      super.addAdditionalSaveData(ctx, tag);
      tag.putString("Rot", this.rotation.name());
   }

   @Override
   protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox box) {
   }

   @Override
   public void postProcess(
      WorldGenLevel level,
      StructureManager structureManager,
      ChunkGenerator generator,
      RandomSource random,
      BoundingBox chunkBox,
      ChunkPos chunkPos,
      BlockPos pivot
   ) {
      BoundingBox bb = this.boundingBox;
      int oy = this.templatePosition.getY();
      int x0 = Math.max(chunkBox.minX(), bb.minX()), x1 = Math.min(chunkBox.maxX(), bb.maxX());
      int z0 = Math.max(chunkBox.minZ(), bb.minZ()), z1 = Math.min(chunkBox.maxZ(), bb.maxZ());
      BlockPos.MutableBlockPos cur = new BlockPos.MutableBlockPos();
      // Clear natural terrain inside the Silverton footprint so the imported town is not buried.
      if (x0 <= x1 && z0 <= z1) {
         BlockState air = Blocks.AIR.defaultBlockState();
         for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
               for (int y = Math.min(bb.maxY(), level.getMaxBuildHeight() - 1); y >= oy; y--) {
                  cur.set(x, y, z);
                  if (!level.getBlockState(cur).isAir()) {
                     level.setBlock(cur, air, 2);
                  }
               }
            }
         }
      }
      super.postProcess(level, structureManager, generator, random, chunkBox, chunkPos, pivot);

      // Foundation: fill any gap under the town down to natural ground.
      if (x0 <= x1 && z0 <= z1) {
         BlockState[] support = new BlockState[]{
            Blocks.RED_SANDSTONE.defaultBlockState(), Blocks.TERRACOTTA.defaultBlockState(), Blocks.SANDSTONE.defaultBlockState()
         };
         for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
               for (int dy = 1; dy <= 64; dy++) {
                  cur.set(x, oy - dy, z);
                  if (cur.getY() <= level.getMinBuildHeight() || SbrStructureBuilder.isSolidNaturalGround(level.getBlockState(cur))) {
                     break;
                  }
                  level.setBlock(cur, SbrStructureBuilder.pick(x, oy - dy, z, support), 2);
               }
            }
         }
      }

      // Mobs and NPCs of Silverton. Coordinates are local to silverton.nbt (street level spots).
      BlockPos gather = SbrStructureBuilder.toWorld(this.templatePosition, SPOTS[1][0], SPOTS[1][1], SPOTS[1][2], this.rotation);
      BlockPos saloonCenter = SbrStructureBuilder.toWorld(this.templatePosition, SPOTS[2][0], SPOTS[2][1], SPOTS[2][2], this.rotation);
      spawnNpc(level, chunkBox, SPOTS[0][0], SPOTS[0][1], SPOTS[0][2], ModCustomMobs.STEVEN_STEEL.get());
      spawnNpc(level, chunkBox, SPOTS[1][0], SPOTS[1][1], SPOTS[1][2], ModCustomMobs.SBR_REGISTRAR.get());
      spawnNpc(level, chunkBox, SPOTS[2][0], SPOTS[2][1], SPOTS[2][2], ModCustomMobs.SBR_STABLE_MASTER.get());
      spawnFuko(level, chunkBox, SPOTS[3][0], SPOTS[3][1], SPOTS[3][2]);
      spawnNpc(level, chunkBox, SPOTS[4][0], SPOTS[4][1], SPOTS[4][2], (EntityType<? extends net.minecraft.world.entity.Mob>)ModCustomMobs.GYRO_ZEPPELI.get());
      spawnYefri(level, chunkBox, SPOTS[5][0], SPOTS[5][1], SPOTS[5][2]);
      SbrStructureBuilder.spawnHorse(level, chunkBox, this.templatePosition, this.rotation, SPOTS[6][0], SPOTS[6][1], SPOTS[6][2]);
      SbrStructureBuilder.spawnHorse(level, chunkBox, this.templatePosition, this.rotation, SPOTS[7][0], SPOTS[7][1], SPOTS[7][2]);

      HabitantRole[] roles = new HabitantRole[]{
         HabitantRole.BARTENDER, HabitantRole.INNKEEPER, HabitantRole.MERCHANT, HabitantRole.SHERIFF, HabitantRole.BANKER,
         HabitantRole.STABLEHAND, HabitantRole.RANCHER, HabitantRole.HERBALIST, HabitantRole.BLACKSMITH, HabitantRole.MUSICIAN,
         HabitantRole.GUARD, HabitantRole.TRAVELER, HabitantRole.RANCHER, HabitantRole.GUARD, HabitantRole.TRAVELER, HabitantRole.MERCHANT
      };
      for (int i = 8; i < SPOTS.length; i++) {
         int[] s = SPOTS[i];
         BlockPos home = SbrStructureBuilder.toWorld(this.templatePosition, s[0], s[1], s[2], this.rotation);
         SbrStructureBuilder.spawnHabitant(
            level, chunkBox, this.templatePosition, this.rotation, s[0], s[1], s[2], home, home, gather, saloonCenter, roles[(i - 8) % roles.length]
         );
      }
   }

   private <T extends net.minecraft.world.entity.Mob> void spawnNpc(
      WorldGenLevel level, BoundingBox chunkBox, int lx, int ly, int lz, EntityType<T> type
   ) {
      BlockPos pos = SbrStructureBuilder.toWorld(this.templatePosition, lx, ly, lz, this.rotation);
      if (!chunkBox.isInside(pos)) {
         return;
      }
      T mob = type.create(level.getLevel());
      if (mob != null) {
         mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
         mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);
         level.addFreshEntityWithPassengers(mob);
      }
   }

   private void spawnFuko(WorldGenLevel level, BoundingBox chunkBox, int lx, int ly, int lz) {
      BlockPos pos = SbrStructureBuilder.toWorld(this.templatePosition, lx, ly, lz, this.rotation);
      if (!chunkBox.isInside(pos)) {
         return;
      }
      FukoEntity fuko = ((EntityType<FukoEntity>)ModCustomMobs.FUKO.get()).create(level.getLevel());
      if (fuko != null) {
         fuko.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
         fuko.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);
         FukoSupport.assignGoldExperience(fuko);
         level.addFreshEntityWithPassengers(fuko);
      }
   }

   private void spawnYefri(WorldGenLevel level, BoundingBox chunkBox, int lx, int ly, int lz) {
      BlockPos pos = SbrStructureBuilder.toWorld(this.templatePosition, lx, ly, lz, this.rotation);
      if (!chunkBox.isInside(pos)) {
         return;
      }
      YefriEntity yefri = ModCustomMobs.YEFRI.get().create(level.getLevel());
      if (yefri != null) {
         yefri.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
         yefri.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);
         yefri.setViolent(false);
         yefri.setBossBarVisible(false);
         level.addFreshEntityWithPassengers(yefri);
      }
   }

   private void flattenAndClearCore(WorldGenLevel level, BoundingBox chunkBox) {
      BlockState[] roadPalette = new BlockState[]{
         Blocks.DIRT_PATH.defaultBlockState(),
         Blocks.DIRT_PATH.defaultBlockState(),
         Blocks.PACKED_MUD.defaultBlockState(),
         Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState(),
         Blocks.GRAVEL.defaultBlockState()
      };
      BlockState[] lotGroundPalette = new BlockState[]{
         Blocks.PACKED_MUD.defaultBlockState(),
         Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState(),
         Blocks.RED_SANDSTONE.defaultBlockState(),
         Blocks.DIRT_PATH.defaultBlockState()
      };
      BlockState[] supportPalette = new BlockState[]{
         Blocks.RED_SANDSTONE.defaultBlockState(),
         Blocks.TERRACOTTA.defaultBlockState(),
         Blocks.MUD_BRICKS.defaultBlockState()
      };

      // West & East building strips (cleared high to remove any Badlands ridges or dead bushes)
      SbrStructureBuilder.flattenTerrainPlate(
         level, chunkBox, this.templatePosition, this.rotation,
         0, 0, 14, 55, 1, 25, lotGroundPalette, supportPalette
      );
      SbrStructureBuilder.flattenTerrainPlate(
         level, chunkBox, this.templatePosition, this.rotation,
         23, 0, 38, 43, 1, 25, lotGroundPalette, supportPalette
      );

      // Core Main Street (x=15..22, z=0..55) and South-East Starting Plaza (x=23..38, z=44..55)
      SbrStructureBuilder.flattenTerrainPlate(
         level, chunkBox, this.templatePosition, this.rotation,
         15, 0, 22, 55, 1, 25, roadPalette, supportPalette
      );
      SbrStructureBuilder.flattenTerrainPlate(
         level, chunkBox, this.templatePosition, this.rotation,
         23, 44, 38, 55, 1, 25, roadPalette, supportPalette
      );

      // South Approach & Starting Gate zone (z=56..67): flatten floor and clear all terrain while keeping gate blocks
      SbrStructureBuilder.buildDeepFoundation(
         level, chunkBox, this.templatePosition, this.rotation,
         0, 56, 38, 67, 1, roadPalette, supportPalette, Blocks.MUD_BRICKS.defaultBlockState(), 18
      );
      SbrStructureBuilder.clearAir(level, chunkBox, this.templatePosition, this.rotation, 0, 2, 56, 11, 26, 67);
      SbrStructureBuilder.clearAir(level, chunkBox, this.templatePosition, this.rotation, 24, 2, 56, 38, 26, 67);
      SbrStructureBuilder.clearAir(level, chunkBox, this.templatePosition, this.rotation, 12, 2, 61, 23, 26, 67);
      SbrStructureBuilder.clearNaturalTerrainAbove(
         level, chunkBox, this.templatePosition, this.rotation, 12, 2, 56, 23, 26, 60
      );
   }

   private void reinforceCoreFoundations(WorldGenLevel level, BoundingBox chunkBox) {
      BlockState[] supportPalette = new BlockState[]{
         Blocks.RED_SANDSTONE.defaultBlockState(),
         Blocks.TERRACOTTA.defaultBlockState(),
         Blocks.MUD_BRICKS.defaultBlockState()
      };
      for (int x = 0; x <= 38; x++) {
         for (int z = 0; z <= 67; z++) {
            BlockPos base = SbrStructureBuilder.toWorld(this.templatePosition, x, 0, z, this.rotation);
            if (!chunkBox.isInside(base)) {
               continue;
            }
            BlockState at0 = level.getBlockState(base);
            BlockState at1 = level.getBlockState(base.above());
            if (!at0.blocksMotion() && !at1.blocksMotion()) {
               continue;
            }
            if (!at0.blocksMotion()) {
               level.setBlock(base, SbrStructureBuilder.pick(x, 0, z, supportPalette), 2);
            }
            for (int dy = 1; dy <= 18; dy++) {
               BlockPos below = base.below(dy);
               if (SbrStructureBuilder.isSolidNaturalGround(level.getBlockState(below))) {
                  break;
               }
               level.setBlock(below, SbrStructureBuilder.pick(x, -dy, z, supportPalette), 2);
            }
         }
      }
   }
}