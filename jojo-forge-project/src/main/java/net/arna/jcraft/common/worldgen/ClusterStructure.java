package net.arna.jcraft.common.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectListIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.arna.jcraft.api.registry.JStructureTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder.Reference;
import net.minecraft.core.HolderLookup.RegistryLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.Structure.GenerationContext;
import net.minecraft.world.level.levelgen.structure.Structure.GenerationStub;
import net.minecraft.world.level.levelgen.structure.Structure.StructureSettings;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

public class ClusterStructure extends Structure {
   public static final MapCodec<ClusterStructure> CODEC = RecordCodecBuilder.mapCodec(
      inst -> inst.group(
               settingsCodec(inst),
               ResourceLocation.CODEC.fieldOf("start_pool").forGetter(s -> s.startPool),
               Codec.BOOL.optionalFieldOf("one_main_structure", true).forGetter(s -> s.oneMainStructure),
               Codec.INT.optionalFieldOf("radius", 32).forGetter(s -> s.radius),
               Codec.INT.optionalFieldOf("bury_depth", 0).forGetter(s -> s.buryDepth),
               Codec.INT.optionalFieldOf("min_satellites", 2).forGetter(s -> s.minSatellites),
               Codec.INT.optionalFieldOf("max_satellites", 5).forGetter(s -> s.maxSatellites)
            )
            .apply(inst, ClusterStructure::new)
   );
   private final ResourceLocation startPool;
   private final boolean oneMainStructure;
   private final int radius;
   private final int buryDepth;
   private final int minSatellites;
   private final int maxSatellites;

   private static boolean overlapsAny(BoundingBox candidate, BoundingBox[] existing) {
      for (BoundingBox box : existing) {
         if (box != null && box.intersects(candidate)) {
            return true;
         }
      }

      return false;
   }

   public ClusterStructure(
      StructureSettings settings, ResourceLocation startPool, boolean oneMainStructure, int radius, int buryDepth, int minSatellites, int maxSatellites
   ) {
      super(settings);
      this.startPool = startPool;
      this.oneMainStructure = oneMainStructure;
      this.radius = Math.max(1, radius);
      this.buryDepth = buryDepth;
      this.minSatellites = Math.max(0, minSatellites);
      this.maxSatellites = Math.max(this.minSatellites, maxSatellites);
   }

   public StructureType<?> type() {
      return (StructureType<?>)JStructureTypeRegistry.CLUSTER.get();
   }

   protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
      RegistryLookup<StructureTemplatePool> poolLookup = ctx.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL);
      Optional<Reference<StructureTemplatePool>> optPool = poolLookup.get(ResourceKey.create(Registries.TEMPLATE_POOL, this.startPool));
      if (optPool.isEmpty()) {
         return Optional.empty();
      } else {
         StructureTemplatePool pool = (StructureTemplatePool)optPool.get().value();
         List<SinglePoolElement> allSingles = new ArrayList<>();
         ObjectListIterator poolIt = pool.templates.iterator();

         while (poolIt.hasNext()) {
            StructurePoolElement e = (StructurePoolElement)poolIt.next();
            if (e instanceof SinglePoolElement singlePoolElement) {
               allSingles.add(singlePoolElement);
            }
         }

         if (allSingles.isEmpty()) {
            return Optional.empty();
         } else {
            int count = clampRandom(ctx.random(), this.minSatellites, this.maxSatellites);
            Consumer<StructurePiecesBuilder> generator = builder -> {
               RandomSource rand = ctx.random();
               ChunkPos ch = ctx.chunkPos();
               int x = ch.getMiddleBlockX();
               int z = ch.getMiddleBlockZ();
               int y = ctx.chunkGenerator().getFirstOccupiedHeight(x, z, Types.OCEAN_FLOOR_WG, ctx.heightAccessor(), ctx.randomState());
               BoundingBox[] occupied = new BoundingBox[1 + count];
               StructureTemplateManager manager = ctx.structureTemplateManager();
               List<SinglePoolElement> satelliteCandidates;
               if (this.oneMainStructure) {
                  SinglePoolElement mainElem = allSingles.get(0);
                  BlockPos mainPos = new BlockPos(x, y, z);
                  Rotation mainRot = randomRotation(rand);
                  builder.addPiece(ClusterTemplatePiece.fromPoolElement(manager, mainElem, mainPos, mainRot));
                  BoundingBox mainBox = mainElem.getBoundingBox(manager, mainPos, mainRot);
                  occupied[0] = mainBox;
                  satelliteCandidates = allSingles.subList(1, allSingles.size());
               } else {
                  satelliteCandidates = allSingles;
               }

               for (int i = 0; i < count && !satelliteCandidates.isEmpty(); i++) {
                  int tries = 0;

                  while (tries++ < 10) {
                     SinglePoolElement choice = satelliteCandidates.get(rand.nextInt(satelliteCandidates.size()));
                     Rotation rot = randomRotation(rand);
                     double angle = rand.nextDouble() * 3.141592653589793 * 2.0;
                     int r = (int)Math.round(rand.nextDouble() * (double)this.radius);
                     int sx = x + (int)Math.round(Math.cos(angle) * (double)r);
                     int sz = z + (int)Math.round(Math.sin(angle) * (double)r);
                     int sy = ctx.chunkGenerator().getFirstOccupiedHeight(sx, sz, Types.WORLD_SURFACE_WG, ctx.heightAccessor(), ctx.randomState());
                     if (this.buryDepth > 0) {
                        sy = Mth.clamp(sy - this.buryDepth, ctx.heightAccessor().getMinBuildHeight(), ctx.heightAccessor().getMaxBuildHeight());
                     }

                     BlockPos sPos = new BlockPos(sx, sy, sz);
                     BoundingBox satBox = choice.getBoundingBox(manager, sPos, rot);
                     if (!overlapsAny(satBox, occupied)) {
                        occupied[i + 1] = satBox;
                        builder.addPiece(ClusterTemplatePiece.fromPoolElement(manager, choice, sPos, rot));
                        break;
                     }
                  }
               }
            };
            return Structure.onTopOfChunkCenter(ctx, Types.WORLD_SURFACE_WG, generator);
         }
      }
   }

   private static int clampRandom(RandomSource rand, int min, int max) {
      return max <= min ? min : min + rand.nextInt(max - min + 1);
   }

   private static Rotation randomRotation(RandomSource rand) {
      Rotation[] rs = Rotation.values();
      return rs[rand.nextInt(rs.length)];
   }
}
