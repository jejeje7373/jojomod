package com.blockclover.worldgen;

import com.blockclover.BlockClover;
import com.blockclover.worldgen.rules.ContinentalTravel;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.biome.Climate.Sampler;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ContinentalBiomes extends BiomeSource {
   private static final MapCodec<ContinentalBiomes> CODEC = RecordCodecBuilder.mapCodec(
      instance -> instance.group(RegistryOps.retrieveGetter(Registries.BIOME))
         .apply(instance, registry -> new ContinentalBiomes(new FixedBiomeSource(region(registry, "hage")), registry))
   );
   private static final DeferredRegister<MapCodec<? extends BiomeSource>> SOURCES = DeferredRegister.create(Registries.BIOME_SOURCE, "blockclover");
   private final BiomeSource original;
   private final Holder<Biome> clover;
   private final Holder<Biome> heart;
   private final Holder<Biome> diamond;
   private final Holder<Biome> neutral;
   private final Holder<Biome> spade;
   private final Holder<Biome> sea;

   public static void register(IEventBus modBus) {
      SOURCES.register(modBus);
   }

   private ContinentalBiomes(BiomeSource source, HolderGetter<Biome> registry) {
      this.original = source;
      this.clover = region(registry, "hage");
      this.heart = region(registry, "heart");
      this.diamond = region(registry, "diamond");
      this.neutral = region(registry, "neutral");
      this.spade = region(registry, "spade");
      this.sea = region(registry, "coastal_sea");
   }

   public static MapCodec<HageChunkGenerator> generatorCodec() {
      return RecordCodecBuilder.mapCodec(
         instance -> instance.group(
               BiomeSource.CODEC
                  .fieldOf("biome_source")
                  .forGetter(g -> g.getBiomeSource() instanceof ContinentalBiomes biomes ? biomes.original : g.getBiomeSource()),
               RegistryOps.retrieveGetter(Registries.BIOME)
            )
            .apply(instance, (source, registry) -> {
               boolean hage = source instanceof FixedBiomeSource fixed && fixed.getNoiseBiome(0, 0, 0).is(key("hage"));
               return new HageChunkGenerator((BiomeSource)(hage ? new ContinentalBiomes(source, registry) : source));
            })
      );
   }

   private static ResourceKey<Biome> key(String name) {
      return ResourceKey.create(Registries.BIOME, BlockClover.id(name));
   }

   private static Holder<Biome> region(HolderGetter<Biome> registry, String name) {
      return registry.getOrThrow(key(name));
   }

   public static void prepareLegacyUpperBiomes(CompoundTag tag) {
      int cx = tag.getIntOr("xPos", Integer.MIN_VALUE);
      int cz = tag.getIntOr("zPos", Integer.MIN_VALUE);
      if (cx >= -72 && cx < 212 && cz >= -48 && cz < 48) {
         fillMissingLegacyBiomes(tag, 24);
      }
   }

   static void fillMissingLegacyBiomes(CompoundTag tag, int end) {
      int first = 16;
      if (end > first) {
         CompoundTag[] upper = new CompoundTag[end - first];
         ListTag sections = tag.getListOrEmpty("sections");

         for (Tag element : sections) {
            if (element instanceof CompoundTag section) {
               int y = section.getByteOr("Y", (byte)-1);
               if (y >= first && y < end) {
                  upper[y - first] = section;
               }
            }
         }

         for (int y = first; y < end; y++) {
            CompoundTag sectionx = upper[y - first];
            if (sectionx == null) {
               sectionx = new CompoundTag();
               sectionx.putByte("Y", (byte)y);
               sections.add(sectionx);
            }

            if (!sectionx.contains("biomes")) {
               ListTag palette = new ListTag();
               palette.add(StringTag.valueOf("blockclover:hage"));
               CompoundTag biomes = new CompoundTag();
               biomes.put("palette", palette);
               sectionx.put("biomes", biomes);
            }
         }

         tag.put("sections", sections);
      }
   }

   public static boolean repairSavedChunk(ServerLevel level, ChunkAccess chunk) {
      if (HageWorld.inRegion(chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ())
         && level.getChunkSource().getGenerator().getBiomeSource() instanceof ContinentalBiomes source) {
         int var13 = chunk.getPos().x() << 2;
         int qz = chunk.getPos().z() << 2;
         ArrayList wanted = new ArrayList(16);
         boolean hasRegional = false;
         Sampler sampler = level.getChunkSource().randomState().sampler();

         for (int changed = 0; changed < 4; changed++) {
            for (int x = 0; x < 4; x++) {
               Holder<Biome> biome = source.getNoiseBiome(var13 + x, 0, qz + changed, sampler);
               hasRegional |= biome != source.clover;
               wanted.add(biome);
            }
         }

         if (!hasRegional) {
            return false;
         } else {
            boolean changed = false;

            for (int index = 0; index < chunk.getSections().length; index++) {
               LevelChunkSection section = chunk.getSection(index);
               if (section.getBiomes().maybeHas(biome -> biome.equals(source.clover))) {
                  int qy = chunk.getSectionYFromSectionIndex(index) << 2;
                  boolean[] replace = new boolean[]{false};
                  section.fillBiomesFromNoise((x, y, z, ignored) -> {
                     Holder<Biome> before = section.getNoiseBiome(x & 3, y & 3, z & 3);
                     if (!before.equals(source.clover)) {
                        return before;
                     } else {
                        Holder<Biome> after = (Holder<Biome>)wanted.get((z & 3) * 4 + (x & 3));
                        replace[0] |= !before.equals(after);
                        return after;
                     }
                  }, sampler, var13, qy, qz);
                  changed |= replace[0];
               }
            }

            if (changed) {
               chunk.markUnsaved();
            }

            return changed;
         }
      } else {
         return false;
      }
   }

   protected Stream<Holder<Biome>> collectPossibleBiomes() {
      return Stream.of(this.clover, this.heart, this.diamond, this.neutral, this.spade, this.sea);
   }

   protected MapCodec<? extends BiomeSource> codec() {
      return CODEC;
   }

   public static String biomeIdForRegion(String region) {
      return "blockclover:" + switch (region) {
         case "heart", "diamond", "neutral", "spade" -> region;
         case "sea" -> "coastal_sea";
         default -> "hage";
      };
   }

   public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ, Sampler sampler) {
      String var5 = ContinentalTravel.mask().regionAt((quartX << 2) + 2, (quartZ << 2) + 2);

      return switch (var5) {
         case "heart" -> this.heart;
         case "diamond" -> this.diamond;
         case "neutral" -> this.neutral;
         case "spade" -> this.spade;
         case "sea" -> this.sea;
         default -> this.clover;
      };
   }

   static {
      SOURCES.register("continental", () -> CODEC);
   }
}
