package com.jojo.mod.worldgen;

import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.HabitantRole;
import com.jojo.mod.mob.ModCustomMobs;
import com.jojo.mod.mob.YefriEntity;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;

public final class SbrVillageRuntimeUpgrader {
   private SbrVillageRuntimeUpgrader() {
   }

   public static final class UpgradeSavedData extends SavedData {
      private static final String NAME = "jojo_sbr_village_upgrades";
      private final Set<Long> upgradedCells = new HashSet<>();

      public static UpgradeSavedData get(ServerLevel level) {
         return level.getServer().overworld().getDataStorage().computeIfAbsent(UpgradeSavedData::load, UpgradeSavedData::new, NAME);
      }

      private static UpgradeSavedData load(CompoundTag tag) {
         UpgradeSavedData data = new UpgradeSavedData();
         for (long cell : tag.getLongArray("Cells")) {
            data.upgradedCells.add(cell);
         }
         return data;
      }

      @Override
      public CompoundTag save(CompoundTag tag) {
         tag.put("Cells", new LongArrayTag(this.upgradedCells.stream().mapToLong(Long::longValue).toArray()));
         return tag;
      }

      public boolean containsCell(long key) {
         return this.upgradedCells.contains(key);
      }

      public void addCell(long key) {
         if (this.upgradedCells.add(key)) {
            this.setDirty();
         }
      }
   }

   private static long cellKey(BlockPos pos) {
      int cx = Math.floorDiv(pos.getX(), 64);
      int cz = Math.floorDiv(pos.getZ(), 64);
      return ((long)cx << 32) ^ (cz & 0xFFFFFFFFL);
   }

   public static void ensureStartVillageUpgraded(ServerLevel level, BlockPos center) {
      if (level == null || center == null) {
         return;
      }
      convertNearbyVillagers(level, center, 84.0);
      long key = cellKey(center);
      UpgradeSavedData data = UpgradeSavedData.get(level);
      if (data.containsCell(key)) {
         return;
      }
      data.addCell(key);

      AABB box = new AABB(center).inflate(84.0);
      List<HabitantEntity> habitants = level.getEntitiesOfClass(HabitantEntity.class, box);
      int needed = Math.max(0, 12 - habitants.size());
      for (int i = 0; i < needed; i++) {
         double angle = (Math.PI * 2.0 * i) / Math.max(1, needed);
         int sx = center.getX() + (int)Math.round(Math.cos(angle) * (10.0 + (i % 3) * 6.0));
         int sz = center.getZ() + (int)Math.round(Math.sin(angle) * (10.0 + (i % 3) * 6.0));
         spawnHabitantAtSurface(level, sx, sz, center, null);
      }

      if (level.getEntitiesOfClass(YefriEntity.class, new AABB(center).inflate(96.0)).isEmpty()) {
         YefriEntity yefri = ModCustomMobs.YEFRI.get().create(level);
         if (yefri != null) {
            BlockPos pos = surfaceAt(level, center.getX() - 8, center.getZ() - 6);
            yefri.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
            yefri.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);
            yefri.setViolent(false);
            yefri.setBossBarVisible(false);
            level.addFreshEntity(yefri);
         }
      }
   }

   public static HabitantEntity ensureRouteVillageReady(ServerLevel level, BlockPos center) {
      convertNearbyVillagers(level, center, 84.0);

      AABB box = new AABB(center).inflate(84.0);
      List<HabitantEntity> existing = level.getEntitiesOfClass(HabitantEntity.class, box);
      HabitantEntity silas = existing.stream().filter(HabitantEntity::isSecretEnemy).findFirst().orElse(null);

      if (!hasAnyBedNear(level, center, 40)) {
         buildFallbackWaystation(level, center);
      }

      if (existing.size() < 14) {
         int toSpawn = 14 - existing.size();
         for (int i = 0; i < toSpawn; i++) {
            double angle = (Math.PI * 2.0 * i) / Math.max(1, toSpawn);
            int sx = center.getX() + (int)Math.round(Math.cos(angle) * (9.0 + (i % 3) * 6.0));
            int sz = center.getZ() + (int)Math.round(Math.sin(angle) * (9.0 + (i % 3) * 6.0));
            spawnHabitantAtSurface(level, sx, sz, center, null);
         }
      }

      if (silas == null) {
         BlockPos silasPos = surfaceAt(level, center.getX() - 8, center.getZ() + 6);
         silas = ModCustomMobs.HABITANT.get().create(level);
         if (silas != null) {
            silas.moveTo(silasPos.getX() + 0.5, silasPos.getY(), silasPos.getZ() + 0.5, 0.0F, 0.0F);
            silas.configureAsSilas(center);
            level.addFreshEntity(silas);
         }
      }
      return silas;
   }

   public static void convertNearbyVillagers(ServerLevel level, BlockPos center, double radius) {
      AABB box = new AABB(center).inflate(radius);
      List<Villager> villagers = level.getEntitiesOfClass(Villager.class, box);
      for (Villager v : villagers) {
         if (!v.isAlive()) {
            continue;
         }
         HabitantEntity hab = ModCustomMobs.HABITANT.get().create(level);
         if (hab != null) {
            hab.moveTo(v.getX(), v.getY(), v.getZ(), v.getYRot(), v.getXRot());
            hab.setVillageAnchors(v.blockPosition(), v.blockPosition(), center);
            hab.finalizeSpawn(level, level.getCurrentDifficultyAt(v.blockPosition()), MobSpawnType.CONVERSION, null, null);
            level.addFreshEntity(hab);
         }
         v.discard();
      }
   }

   private static void spawnHabitantAtSurface(ServerLevel level, int x, int z, BlockPos gather, @Nullable HabitantRole role) {
      BlockPos pos = surfaceAt(level, x, z);
      HabitantEntity hab = ModCustomMobs.HABITANT.get().create(level);
      if (hab != null) {
         hab.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.random.nextFloat() * 360.0F, 0.0F);
         hab.setVillageAnchors(pos, pos, gather);
         hab.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);
         if (role != null) {
            hab.setRole(role);
         }
         level.addFreshEntity(hab);
      }
   }

   private static boolean hasAnyBedNear(ServerLevel level, BlockPos center, int radius) {
      BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
      for (int dx = -radius; dx <= radius; dx += 2) {
         for (int dz = -radius; dz <= radius; dz += 2) {
            for (int dy = -6; dy <= 8; dy += 2) {
               cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
               if (level.getBlockState(cursor).getBlock() instanceof BedBlock) {
                  return true;
               }
            }
         }
      }
      return false;
   }

   private static void buildFallbackWaystation(ServerLevel level, BlockPos center) {
      BlockPos base = surfaceAt(level, center.getX() + 8, center.getZ() - 4);
      BlockState logY = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);

      // Floor + deep terrain-aware foundation
      for (int dx = 0; dx <= 8; dx++) {
         for (int dz = 0; dz <= 8; dz++) {
            BlockPos floorPos = base.offset(dx, -1, dz);
            BlockState floor = (dz <= 1) ? Blocks.DARK_OAK_PLANKS.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState();
            level.setBlock(floorPos, floor, 2);
            for (int dy = 1; dy <= 10; dy++) {
               BlockPos below = floorPos.below(dy);
               if (SbrStructureBuilder.isSolidNaturalGround(level.getBlockState(below))) {
                  break;
               }
               level.setBlock(below, (dy % 2 == 0) ? Blocks.MUD_BRICKS.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState(), 2);
            }
            for (int dy = 0; dy <= 7; dy++) {
               level.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
            }
         }
      }

      // Porch posts, overhanging porch roof & water trough
      level.setBlock(base.offset(0, 0, 0), logY, 2);
      level.setBlock(base.offset(8, 0, 0), logY, 2);
      level.setBlockAndUpdate(base.offset(0, 1, 0), Blocks.DARK_OAK_FENCE.defaultBlockState());
      level.setBlockAndUpdate(base.offset(0, 2, 0), Blocks.DARK_OAK_FENCE.defaultBlockState());
      level.setBlockAndUpdate(base.offset(8, 1, 0), Blocks.DARK_OAK_FENCE.defaultBlockState());
      level.setBlockAndUpdate(base.offset(8, 2, 0), Blocks.DARK_OAK_FENCE.defaultBlockState());
      for (int dx = 0; dx <= 8; dx++) {
         level.setBlock(base.offset(dx, 3, 0), Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM), 2);
         level.setBlock(base.offset(dx, 3, 1), Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
      }
      level.setBlockAndUpdate(base.offset(4, 2, 0), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
      level.setBlockAndUpdate(base.offset(1, 0, 1), Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
      level.setBlockAndUpdate(base.offset(7, 0, 1), Blocks.BARREL.defaultBlockState());

      // Cabin walls (dz = 2..8, dy = 0..3)
      for (int dy = 0; dy <= 3; dy++) {
         for (int dx = 0; dx <= 8; dx++) {
            for (int dz = 2; dz <= 8; dz++) {
               boolean border = dx == 0 || dx == 8 || dz == 2 || dz == 8;
               if (!border) {
                  continue;
               }
               boolean corner = (dx == 0 || dx == 8) && (dz == 2 || dz == 8);
               BlockState wall = corner
                  ? logY
                  : ((dy == 0) ? Blocks.MUD_BRICKS.defaultBlockState()
                     : ((dx + dz) % 3 == 0 ? Blocks.TERRACOTTA.defaultBlockState() : Blocks.SPRUCE_PLANKS.defaultBlockState()));
               level.setBlock(base.offset(dx, dy, dz), wall, 2);
            }
         }
      }

      // Door & windows
      BlockState doorState = Blocks.DARK_OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
      level.setBlockAndUpdate(base.offset(4, 0, 2), doorState.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
      level.setBlockAndUpdate(base.offset(4, 1, 2), doorState.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
      level.setBlockAndUpdate(base.offset(2, 1, 2), Blocks.GLASS_PANE.defaultBlockState());
      level.setBlockAndUpdate(base.offset(6, 1, 2), Blocks.GLASS_PANE.defaultBlockState());

      // Pitched Gable Roof (dz = 2..8)
      for (int dz = 2; dz <= 8; dz++) {
         for (int dx = 0; dx <= 8; dx++) {
            int dist = Math.abs(dx - 4);
            int roofY = 6 - dist / 2;
            if (dx < 4) {
               level.setBlock(base.offset(dx, roofY, dz), Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST).setValue(StairBlock.HALF, Half.BOTTOM), 2);
            } else if (dx > 4) {
               level.setBlock(base.offset(dx, roofY, dz), Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST).setValue(StairBlock.HALF, Half.BOTTOM), 2);
            } else {
               level.setBlock(base.offset(dx, 6, dz), Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM), 2);
            }
            if (dz == 2 || dz == 8) {
               for (int gy = 4; gy < roofY; gy++) {
                  level.setBlock(base.offset(dx, gy, dz), Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
               }
            }
         }
      }

      // Accessible beds & interior lighting
      placeBed(level, base.offset(2, 0, 6), Direction.SOUTH);
      placeBed(level, base.offset(4, 0, 6), Direction.SOUTH);
      placeBed(level, base.offset(6, 0, 6), Direction.SOUTH);
      level.setBlockAndUpdate(base.offset(1, 0, 4), Blocks.BARREL.defaultBlockState());
      level.setBlockAndUpdate(base.offset(1, 1, 4), Blocks.LANTERN.defaultBlockState());
      level.setBlockAndUpdate(base.offset(7, 0, 4), Blocks.CRAFTING_TABLE.defaultBlockState());
      level.setBlockAndUpdate(base.offset(4, 4, 5), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
   }

   private static void placeBed(ServerLevel level, BlockPos foot, Direction facing) {
      BlockState base = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, facing);
      level.setBlockAndUpdate(foot, base.setValue(BedBlock.PART, BedPart.FOOT));
      level.setBlockAndUpdate(foot.relative(facing), base.setValue(BedBlock.PART, BedPart.HEAD));
   }

   private static BlockPos surfaceAt(ServerLevel level, int x, int z) {
      int y = level.getHeightmapPos(Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z)).getY();
      if (y < level.getMinBuildHeight() + 5) {
         y = 65;
      }
      return new BlockPos(x, y, z);
   }
}
