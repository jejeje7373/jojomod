package com.blockclover.client.block;

import com.blockclover.worldgen.HageWorld;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.WeightedVariants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult;
import net.neoforged.neoforge.client.model.DelegateBlockStateModel;
import org.jspecify.annotations.Nullable;

public final class HeadquartersVariantModels {
   private static final long FIRST = 107038380838084L;
   private static final long UNCHANGED = Long.MIN_VALUE;

   private HeadquartersVariantModels() {
   }

   public static void bake(ModifyBakingResult event) {
      HeadquartersVariantModels.Index index = HeadquartersVariantModels.Index.DATA;
      event.getBakingResult()
         .blockStateModels()
         .replaceAll(
            (state, model) -> (BlockStateModel)(model instanceof WeightedVariants && index.eligible.contains(state)
               ? new HeadquartersVariantModels.Model(model, BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("minecraft"), index)
               : model)
         );
   }

   private static BlockState state(String spec) throws IOException {
      int open = spec.indexOf(91);
      String id = open < 0 ? spec : spec.substring(0, open);
      BlockState state = ((Block)BuiltInRegistries.BLOCK
            .getOptional(Identifier.parse(id))
            .orElseThrow(() -> new IOException("Missing weighted estate block " + id)))
         .defaultBlockState();
      if (open >= 0) {
         for (String assignment : spec.substring(open + 1, spec.length() - 1).split(",")) {
            String[] pair = assignment.split("=", 2);
            Property<?> property = state.getBlock().getStateDefinition().getProperty(pair[0]);
            if (property == null) {
               throw new IOException("Invalid authored model state " + spec);
            }

            state = set(state, property, pair[1]);
         }
      }

      return state;
   }

   private static <T extends Comparable<T>> BlockState set(BlockState state, Property<T> prop, String value) throws IOException {
      return (BlockState)state.setValue(prop, (Comparable)prop.getValue(value).orElseThrow(() -> new IOException("Unknown " + prop.getName() + "=" + value)));
   }

   private static final class Index {
      static final HeadquartersVariantModels.Index DATA = new HeadquartersVariantModels.Index();
      final Long2ObjectOpenHashMap<HeadquartersVariantModels.Section> sections = new Long2ObjectOpenHashMap();
      final Set<BlockState> eligible = Collections.newSetFromMap(new IdentityHashMap<>());
      final BlockState[] palette;

      Index() {
         String path = "/data/blockclover/headquarters/model_variants.bin.gz";

         try (
            InputStream raw = Objects.requireNonNull(HeadquartersVariantModels.class.getResourceAsStream(path), path);
            DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)));
         ) {
            if (in.readInt() != 1213290033) {
               throw new IOException("Unexpected headquarters model variant format");
            } else {
               int n = in.readInt();
               if (n > 0 && n <= 4095) {
                  this.palette = new BlockState[n];

                  for (int i = 0; i < n; i++) {
                     this.palette[i] = HeadquartersVariantModels.state(in.readUTF());
                     this.eligible.add(this.palette[i]);
                  }

                  int total = in.readInt();
                  if (total > 0 && total <= 10000) {
                     for (int i = 0; i < total; i++) {
                        long key = SectionPos.asLong(in.readInt(), in.readInt(), in.readInt());
                        int x = in.readInt();
                        int y = in.readInt();
                        int z = in.readInt();
                        int count = in.readInt();
                        if (count < 1 || count > 4096) {
                           throw new IOException("Invalid weighted cell count");
                        }

                        int[] cells = new int[count];

                        for (int k = 0; k < count; k++) {
                           cells[k] = in.readInt();
                           if ((cells[k] & 4095) >= n || cells[k] < 0 || cells[k] >>> 12 >= 4096 || k > 0 && cells[k] >>> 12 <= cells[k - 1] >>> 12) {
                              throw new IOException("Invalid weighted cell");
                           }
                        }

                        if (this.sections.put(key, new HeadquartersVariantModels.Section(x, y, z, cells)) != null) {
                           throw new IOException("Duplicate estate section");
                        }
                     }

                     if (in.read() != -1) {
                        throw new IOException("Trailing variant data");
                     }
                  } else {
                     throw new IOException("Invalid variant section count " + total);
                  }
               } else {
                  throw new IOException("Invalid variant palette size " + n);
               }
            }
         } catch (IOException var19) {
            throw new UncheckedIOException(var19);
         }
      }
   }

   private static final class Model extends DelegateBlockStateModel {
      private final boolean vanilla;
      private final HeadquartersVariantModels.Index index;

      Model(BlockStateModel base, boolean vanilla, HeadquartersVariantModels.Index index) {
         super(base);
         this.vanilla = vanilla;
         this.index = index;
      }

      private long seed(BlockAndTintGetter level, BlockPos pos, BlockState state) {
         if (level == BlockAndTintGetter.EMPTY) {
            return Long.MIN_VALUE;
         } else {
            ClientLevel world = Minecraft.getInstance().level;
            if (world != null && world.dimension() == HageWorld.LEVEL) {
               HeadquartersVariantModels.Section section = (HeadquartersVariantModels.Section)this.index.sections.get(SectionPos.asLong(pos));
               if (section == null) {
                  return Long.MIN_VALUE;
               } else {
                  int slot = (pos.getY() & 15) * 256 + (pos.getZ() & 15) * 16 + (pos.getX() & 15);
                  int k = Arrays.binarySearch(section.cells, slot << 12);
                  if (k < 0) {
                     k = ~k;
                  }

                  if (k == section.cells.length) {
                     return Long.MIN_VALUE;
                  } else {
                     int cell = section.cells[k];
                     if (cell >>> 12 == slot && this.index.palette[cell & 4095] == state) {
                        return this.vanilla
                           ? 107038380838084L
                           : Mth.getSeed(pos.getX() - section.originX, pos.getY() - section.originY, pos.getZ() - section.originZ);
                     } else {
                        return Long.MIN_VALUE;
                     }
                  }
               }
            } else {
               return Long.MIN_VALUE;
            }
         }
      }

      public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
         long seed = this.seed(level, pos, state);
         if (seed != Long.MIN_VALUE) {
            random.setSeed(seed);
         }

         this.delegate.collectParts(level, pos, state, random, parts);
      }

      @Nullable
      public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
         long seed = this.seed(level, pos, state);
         if (seed != Long.MIN_VALUE) {
            random.setSeed(seed);
         }

         return this.delegate.createGeometryKey(level, pos, state, random);
      }
   }

   private record Section(int originX, int originY, int originZ, int[] cells) {
   }
}
