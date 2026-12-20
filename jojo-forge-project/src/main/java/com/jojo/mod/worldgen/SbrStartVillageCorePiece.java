package com.jojo.mod.worldgen;

import com.jojo.mod.mob.FukoEntity;
import com.jojo.mod.mob.FukoSupport;
import com.jojo.mod.mob.HabitantRole;
import com.jojo.mod.mob.ModCustomMobs;
import com.jojo.mod.mob.YefriEntity;
import com.jojo.mod.registry.ModStructures;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

public final class SbrStartVillageCorePiece extends TemplateStructurePiece {
   private static final ResourceLocation CORE_TEMPLATE = new ResourceLocation("jojo", "silverton");
   /** Street-level spawn spots inside silverton.nbt; index 0 is the race start plaza. */
   public static final int[][] SPOTS = new int[][]{
      {130, 13, 110}, {122, 13, 105}, {115, 13, 111}, {125, 13, 82}, {110, 13, 103}, {150, 13, 68}, {112, 14, 79}, {171, 13, 65},
      {155, 13, 60}, {178, 13, 58}, {205, 15, 80}, {151, 14, 47}, {90, 15, 85}, {88, 14, 131}, {111, 14, 57}, {142, 14, 44},
      {178, 13, 49}, {202, 13, 66}, {171, 14, 176}, {89, 15, 76}, {149, 14, 38}, {77, 15, 126}, {175, 14, 40}, {185, 14, 43}
   };
   public static final int SIZE_X = 268;
   public static final int SIZE_Z = 260;
   public static final int STREET_LOCAL_Y = 13;
   private static final int BLEND_RADIUS = 12;

   private static volatile TemplateFootprint cachedFootprint;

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
         .addProcessor(BlockIgnoreProcessor.STRUCTURE_AND_AIR);
   }

   @Override
   protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
      super.addAdditionalSaveData(ctx, tag);
      tag.putString("Rot", this.rotation.name());
   }

   public BlockPos getPlazaWorldPos() {
      return SbrStructureBuilder.toWorld(this.templatePosition, SPOTS[0][0], SPOTS[0][1], SPOTS[0][2], this.rotation);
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
      int streetWorldY = oy + STREET_LOCAL_Y;
      int x0 = Math.max(chunkBox.minX(), bb.minX());
      int x1 = Math.min(chunkBox.maxX(), bb.maxX());
      int z0 = Math.max(chunkBox.minZ(), bb.minZ());
      int z1 = Math.min(chunkBox.maxZ(), bb.maxZ());

      TemplateFootprint footprint = getOrComputeFootprint(this.template);
      BlockPos.MutableBlockPos cur = new BlockPos.MutableBlockPos();

      // 1. Smart terrain clearing: clear natural dunes/cliffs/fluids ABOVE occupied columns AND interior empty gaps.
      //    Exterior border columns are handled by smooth dune blending in step 3.
      if (x0 <= x1 && z0 <= z1) {
         BlockState air = Blocks.AIR.defaultBlockState();
         int maxBuildY = level.getMaxBuildHeight() - 1;
         int minBuildY = level.getMinBuildHeight();
         for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
               int[] local = toLocalXZ(x, z);
               int colMinY = footprint.minY(local[0], local[1]);
               boolean isExterior = footprint.isExterior(local[0], local[1]);
               if (colMinY < 0 && isExterior) {
                  continue;
               }
               int clearBottom = (colMinY >= 0) ? (oy + colMinY) : streetWorldY;
               int colMaxY = (colMinY >= 0) ? footprint.maxY(local[0], local[1]) : STREET_LOCAL_Y;
               int clearTop = Math.min(maxBuildY, Math.max(bb.maxY(), oy + colMaxY + 12));
               for (int y = clearTop; y >= clearBottom; y--) {
                  cur.set(x, y, z);
                  BlockState curState = level.getBlockState(cur);
                  if (!curState.isAir() || !curState.getFluidState().isEmpty()) {
                     level.setBlock(cur, air, 2);
                  }
               }
               // Also seal any underground fluid (aquifer/cave water) directly beneath clearBottom.
               int fluidFloor = Math.max(minBuildY + 1, Math.min(clearBottom, oy) - 2);
               for (int y = clearBottom - 1; y >= fluidFloor; y--) {
                  cur.set(x, y, z);
                  if (!level.getBlockState(cur).getFluidState().isEmpty()) {
                     level.setBlock(cur, Blocks.SANDSTONE.defaultBlockState(), 2);
                  }
               }
            }
         }
      }

      // 2. Place Silverton blocks using BlockIgnoreProcessor.STRUCTURE_AND_AIR.
      super.postProcess(level, structureManager, generator, random, chunkBox, chunkPos, pivot);

      // 3. Safe ground-only foundation, interior floor sealing & perimeter sand-dune slope blending.
      if (x0 <= x1 && z0 <= z1) {
         BlockState[] desertSupport = new BlockState[]{
            Blocks.SANDSTONE.defaultBlockState(),
            Blocks.SMOOTH_SANDSTONE.defaultBlockState(),
            Blocks.SANDSTONE.defaultBlockState()
         };
         BlockState[] badlandsSupport = new BlockState[]{
            Blocks.RED_SANDSTONE.defaultBlockState(),
            Blocks.TERRACOTTA.defaultBlockState(),
            Blocks.RED_SANDSTONE.defaultBlockState()
         };
         BlockState air = Blocks.AIR.defaultBlockState();
         int minBuildY = level.getMinBuildHeight();
         int maxBuildY = level.getMaxBuildHeight() - 1;

         for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
               int[] local = toLocalXZ(x, z);
               int colMinY = footprint.minY(local[0], local[1]);
               boolean isExterior = footprint.isExterior(local[0], local[1]);
               cur.set(x, streetWorldY, z);
               boolean isBadlands = level.getBiome(cur).is(BiomeTags.IS_BADLANDS);
               BlockState[] supportPalette = isBadlands ? badlandsSupport : desertSupport;
               BlockState solidSub = isBadlands ? Blocks.RED_SANDSTONE.defaultBlockState() : Blocks.SANDSTONE.defaultBlockState();
               BlockState topSurface = isBadlands ? Blocks.RED_SAND.defaultBlockState() : Blocks.SAND.defaultBlockState();

               if (colMinY >= 0 || !isExterior) {
                  // Only fill foundation beneath actual ground-contact columns (colMinY <= STREET_LOCAL_Y)
                  // or interior empty pockets. Never build pillars under overhanging roofs/balconies.
                  if (colMinY < 0 || colMinY <= STREET_LOCAL_Y) {
                     int startY = (colMinY >= 0) ? Math.min(oy + colMinY - 1, streetWorldY - 1) : (streetWorldY - 1);
                     for (int dy = 0; dy < 48; dy++) {
                        int fy = startY - dy;
                        if (fy <= minBuildY) {
                           break;
                        }
                        cur.set(x, fy, z);
                        BlockState existing = level.getBlockState(cur);
                        if (SbrStructureBuilder.isSolidNaturalGround(existing)
                           && existing.getFluidState().isEmpty()
                           && !existing.is(Blocks.SAND)
                           && !existing.is(Blocks.RED_SAND)) {
                           break;
                        }
                        BlockState fill = (colMinY < 0 && dy == 0) ? topSurface : SbrStructureBuilder.pick(x, fy, z, supportPalette);
                        level.setBlock(cur, fill, 2);
                     }
                  }
               } else {
                  // Exterior border column inside the bounding box: blend nearby sand dunes/valleys cleanly.
                  int dist = footprint.distToOccupied(local[0], local[1]);
                  if (dist > 0 && dist <= BLEND_RADIUS) {
                     int naturalY = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                     int slopeOffset = Math.max(0, dist - 2);
                     int maxAllowedY = streetWorldY + slopeOffset;
                     int minAllowedY = streetWorldY - dist;

                     // Seal any fluid in the border column so rivers/aquifers can never spill in.
                     int sealLow = Math.max(minBuildY + 1, oy - 2);
                     int sealHigh = Math.min(maxBuildY, Math.max(naturalY, maxAllowedY) + 2);
                     for (int y = sealHigh; y >= sealLow; y--) {
                        cur.set(x, y, z);
                        if (!level.getBlockState(cur).getFluidState().isEmpty()) {
                           level.setBlock(cur, (y > maxAllowedY) ? air : solidSub, 2);
                        }
                     }

                     if (naturalY > maxAllowedY) {
                        int topClear = Math.min(maxBuildY, naturalY + 4);
                        for (int y = topClear; y > maxAllowedY; y--) {
                           cur.set(x, y, z);
                           BlockState curState = level.getBlockState(cur);
                           if (!curState.isAir() || !curState.getFluidState().isEmpty()) {
                              level.setBlock(cur, air, 2);
                           }
                        }
                        cur.set(x, maxAllowedY, z);
                        if (SbrStructureBuilder.isSolidNaturalGround(level.getBlockState(cur))) {
                           if (maxAllowedY - 1 > minBuildY) {
                              cur.set(x, maxAllowedY - 1, z);
                              BlockState under = level.getBlockState(cur);
                              if (under.isAir() || under.is(Blocks.SAND) || under.is(Blocks.RED_SAND)) {
                                 level.setBlock(cur, solidSub, 2);
                              }
                           }
                           cur.set(x, maxAllowedY, z);
                           level.setBlock(cur, topSurface, 2);
                        }
                     } else if (naturalY < minAllowedY && dist <= 8) {
                        for (int y = minAllowedY; y > naturalY && y > minBuildY; y--) {
                           cur.set(x, y, z);
                           BlockState existing = level.getBlockState(cur);
                           if (SbrStructureBuilder.isSolidNaturalGround(existing)
                              && existing.getFluidState().isEmpty()
                              && !existing.is(Blocks.SAND)
                              && !existing.is(Blocks.RED_SAND)) {
                              break;
                           }
                           BlockState fill = (y == minAllowedY) ? topSurface : solidSub;
                           level.setBlock(cur, fill, 2);
                        }
                     }
                  }
               }
            }
         }
      }

      // 4. Mobs and NPCs of Silverton. Coordinates are local to silverton.nbt (street level spots).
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

   private int[] toLocalXZ(int wx, int wz) {
      int dx = wx - this.templatePosition.getX();
      int dz = wz - this.templatePosition.getZ();
      if (this.rotation == Rotation.NONE) {
         return new int[]{dx, dz};
      }
      Rotation inv = switch (this.rotation) {
         case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
         case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
         case CLOCKWISE_180 -> Rotation.CLOCKWISE_180;
         default -> Rotation.NONE;
      };
      BlockPos local = StructureTemplate.transform(new BlockPos(dx, 0, dz), Mirror.NONE, inv, BlockPos.ZERO);
      return new int[]{local.getX(), local.getZ()};
   }

   private static TemplateFootprint getOrComputeFootprint(StructureTemplate template) {
      TemplateFootprint fp = cachedFootprint;
      if (fp != null) {
         return fp;
      }
      synchronized (SbrStartVillageCorePiece.class) {
         if (cachedFootprint == null) {
            cachedFootprint = TemplateFootprint.fromTemplate(template, SIZE_X, SIZE_Z, BLEND_RADIUS);
         }
         return cachedFootprint;
      }
   }

   private static final class TemplateFootprint {
      private final int sizeX;
      private final int sizeZ;
      private final short[] minY;
      private final short[] maxY;
      private final byte[] distToOccupied;
      private final boolean[] exterior;

      private TemplateFootprint(int sizeX, int sizeZ, short[] minY, short[] maxY, byte[] distToOccupied, boolean[] exterior) {
         this.sizeX = sizeX;
         this.sizeZ = sizeZ;
         this.minY = minY;
         this.maxY = maxY;
         this.distToOccupied = distToOccupied;
         this.exterior = exterior;
      }

      int minY(int lx, int lz) {
         if (lx < 0 || lx >= this.sizeX || lz < 0 || lz >= this.sizeZ) {
            return -1;
         }
         return this.minY[lx + lz * this.sizeX];
      }

      int maxY(int lx, int lz) {
         if (lx < 0 || lx >= this.sizeX || lz < 0 || lz >= this.sizeZ) {
            return -1;
         }
         return this.maxY[lx + lz * this.sizeX];
      }

      int distToOccupied(int lx, int lz) {
         if (lx < 0 || lx >= this.sizeX || lz < 0 || lz >= this.sizeZ) {
            return -1;
         }
         return this.distToOccupied[lx + lz * this.sizeX];
      }

      boolean isExterior(int lx, int lz) {
         if (lx < 0 || lx >= this.sizeX || lz < 0 || lz >= this.sizeZ) {
            return true;
         }
         return this.exterior[lx + lz * this.sizeX];
      }

      static TemplateFootprint fromTemplate(StructureTemplate template, int sizeX, int sizeZ, int maxRadius) {
         int total = sizeX * sizeZ;
         short[] minY = new short[total];
         short[] maxY = new short[total];
         byte[] dist = new byte[total];
         boolean[] exterior = new boolean[total];
         Arrays.fill(minY, (short)-1);
         Arrays.fill(maxY, (short)-1);
         Arrays.fill(dist, (byte)-1);

         CompoundTag saved = template.save(new CompoundTag());
         ListTag paletteList = saved.getList("palette", Tag.TAG_COMPOUND);
         boolean[] ignored = new boolean[paletteList.size()];
         for (int i = 0; i < paletteList.size(); i++) {
            String name = paletteList.getCompound(i).getString("Name");
            ignored[i] = name.equals("minecraft:air")
               || name.equals("minecraft:cave_air")
               || name.equals("minecraft:void_air")
               || name.equals("minecraft:structure_void")
               || name.equals("minecraft:structure_block");
         }

         ListTag blocks = saved.getList("blocks", Tag.TAG_COMPOUND);
         int[] queue = new int[total];
         int head = 0;
         int tail = 0;

         for (int i = 0; i < blocks.size(); i++) {
            CompoundTag bTag = blocks.getCompound(i);
            int stateIdx = bTag.getInt("state");
            if (stateIdx >= 0 && stateIdx < ignored.length && ignored[stateIdx]) {
               continue;
            }
            ListTag posTag = bTag.getList("pos", Tag.TAG_INT);
            int lx = posTag.getInt(0);
            int ly = posTag.getInt(1);
            int lz = posTag.getInt(2);
            if (lx < 0 || lx >= sizeX || lz < 0 || lz >= sizeZ) {
               continue;
            }
            int idx = lx + lz * sizeX;
            if (minY[idx] == -1) {
               minY[idx] = (short)ly;
               maxY[idx] = (short)ly;
               dist[idx] = 0;
               queue[tail++] = idx;
            } else {
               if (ly < minY[idx]) {
                  minY[idx] = (short)ly;
               }
               if (ly > maxY[idx]) {
                  maxY[idx] = (short)ly;
               }
            }
         }

         int[] dx = new int[]{1, -1, 0, 0};
         int[] dz = new int[]{0, 0, 1, -1};
         while (head < tail) {
            int curIdx = queue[head++];
            int curDist = dist[curIdx];
            if (curDist >= maxRadius) {
               continue;
            }
            int cx = curIdx % sizeX;
            int cz = curIdx / sizeX;
            for (int d = 0; d < 4; d++) {
               int nx = cx + dx[d];
               int nz = cz + dz[d];
               if (nx < 0 || nx >= sizeX || nz < 0 || nz >= sizeZ) {
                  continue;
               }
               int nIdx = nx + nz * sizeX;
               if (dist[nIdx] == -1) {
                  dist[nIdx] = (byte)(curDist + 1);
                  queue[tail++] = nIdx;
               }
            }
         }

         // Flood-fill empty columns from the 4 outer edges to separate exterior borders from interior gaps.
         head = 0;
         tail = 0;
         for (int x = 0; x < sizeX; x++) {
            int topIdx = x;
            if (minY[topIdx] == -1 && !exterior[topIdx]) {
               exterior[topIdx] = true;
               queue[tail++] = topIdx;
            }
            int botIdx = x + (sizeZ - 1) * sizeX;
            if (minY[botIdx] == -1 && !exterior[botIdx]) {
               exterior[botIdx] = true;
               queue[tail++] = botIdx;
            }
         }
         for (int z = 0; z < sizeZ; z++) {
            int leftIdx = z * sizeX;
            if (minY[leftIdx] == -1 && !exterior[leftIdx]) {
               exterior[leftIdx] = true;
               queue[tail++] = leftIdx;
            }
            int rightIdx = (sizeX - 1) + z * sizeX;
            if (minY[rightIdx] == -1 && !exterior[rightIdx]) {
               exterior[rightIdx] = true;
               queue[tail++] = rightIdx;
            }
         }
         while (head < tail) {
            int curIdx = queue[head++];
            int cx = curIdx % sizeX;
            int cz = curIdx / sizeX;
            for (int d = 0; d < 4; d++) {
               int nx = cx + dx[d];
               int nz = cz + dz[d];
               if (nx < 0 || nx >= sizeX || nz < 0 || nz >= sizeZ) {
                  continue;
               }
               int nIdx = nx + nz * sizeX;
               if (minY[nIdx] == -1 && !exterior[nIdx]) {
                  exterior[nIdx] = true;
                  queue[tail++] = nIdx;
               }
            }
         }

         return new TemplateFootprint(sizeX, sizeZ, minY, maxY, dist, exterior);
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
}