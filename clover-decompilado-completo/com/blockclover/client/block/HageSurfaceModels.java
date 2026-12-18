package com.blockclover.client.block;

import com.blockclover.BlockClover;
import com.blockclover.registry.CloverBlocks;
import com.blockclover.worldgen.HageWorld;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.BakedQuad.MaterialInfo;
import net.minecraft.client.resources.model.sprite.Material.Baked;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.util.TriState;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SnowyBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult;
import net.neoforged.neoforge.client.model.DelegateBlockStateModel;
import net.neoforged.neoforge.client.model.quad.BakedColors;
import net.neoforged.neoforge.client.model.quad.BakedNormals;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public final class HageSurfaceModels {
   private HageSurfaceModels() {
   }

   public static void bake(ModifyBakingResult event) {
      HageSurfaceData data = HageSurfaceModels.WorldData.INSTANCE;
      Function<Identifier, TextureAtlasSprite> getter = event.getTextureGetter();
      IdentityHashMap<TextureAtlasSprite, TextureAtlasSprite> grains = new IdentityHashMap<>();
      IdentityHashMap<Block, Integer> blocks = new IdentityHashMap<>();
      TextureAtlasSprite[] blades = new TextureAtlasSprite[data.plantBlocks.length];

      for (int i = 0; i < blades.length; i++) {
         blocks.put((Block)CloverBlocks.BY_ID.get(data.plantBlocks[i]).get(), ~i);
         blades[i] = getter.apply(BlockClover.id("block/hage_world/blades_" + i));
      }

      for (int i = 0; i < data.groundBlocks.length; i++) {
         String name = data.groundBlocks[i];
         blocks.put((Block)CloverBlocks.BY_ID.get(name).get(), i + 1);
         String top = (name.equals("hage_grass_block") ? "hage_grass" : name) + "_top";

         for (int k = 0; k < data.grainCounts[i]; k++) {
            String texture = top + (k == 0 ? "" : "_" + k);
            grains.put(getter.apply(BlockClover.id("block/" + texture)), getter.apply(BlockClover.id("block/hage_world/grain_" + texture)));
         }
      }

      TextureAtlasSprite[] roads = new TextureAtlasSprite[(data.roadCount + 1023) / 1024];

      for (int i = 0; i < roads.length; i++) {
         roads[i] = getter.apply(BlockClover.id("block/hage_world/paver_" + i));
      }

      HageSurfaceModels.Sprites sprites = new HageSurfaceModels.Sprites(blades, roads, grains);
      event.getBakingResult()
         .blockStateModels()
         .replaceAll(
            (state, model) -> {
               Integer kind = blocks.get(state.getBlock());
               return (BlockStateModel)(kind != null && (!state.hasProperty(SnowyBlock.SNOWY) || !state.getValue(SnowyBlock.SNOWY))
                  ? new HageSurfaceModels.SurfaceModel(model, kind, data, sprites)
                  : model);
            }
         );
      HeadquartersSurfaceModels.bake(event);
   }

   private static BakedQuad mapped(
      BakedQuad q,
      TextureAtlasSprite target,
      int slot,
      int across,
      BakedColors colours,
      Vector3fc a,
      Vector3fc b,
      Vector3fc c,
      Vector3fc d,
      Direction direction,
      BakedNormals normals
   ) {
      MaterialInfo old = q.materialInfo();
      MaterialInfo material = new MaterialInfo(target, old.layer(), old.itemRenderType(), -1, old.shade(), old.lightEmission(), old.ambientOcclusion());
      return new BakedQuad(
         a,
         b,
         c,
         d,
         uv(q.packedUV0(), old.sprite(), target, slot, across),
         uv(q.packedUV1(), old.sprite(), target, slot, across),
         uv(q.packedUV2(), old.sprite(), target, slot, across),
         uv(q.packedUV3(), old.sprite(), target, slot, across),
         direction,
         material,
         normals,
         colours
      );
   }

   private static long uv(long packed, TextureAtlasSprite from, TextureAtlasSprite to, int slot, int across) {
      float u = (UVPair.unpackU(packed) - from.getU0()) / (from.getU1() - from.getU0());
      float v = (UVPair.unpackV(packed) - from.getV0()) / (from.getV1() - from.getV0());
      return UVPair.pack(to.getU((slot % across + u) / across), to.getV((slot / across + v) / across));
   }

   private record Sprites(TextureAtlasSprite[] blades, TextureAtlasSprite[] road, Map<TextureAtlasSprite, TextureAtlasSprite> grains) {
   }

   private static final class SurfaceModel extends DelegateBlockStateModel {
      private final int kind;
      private final HageSurfaceData data;
      private final HageSurfaceModels.Sprites sprites;

      SurfaceModel(BlockStateModel model, int kind, HageSurfaceData data, HageSurfaceModels.Sprites sprites) {
         super(model);
         this.kind = kind;
         this.data = data;
         this.sprites = sprites;
      }

      public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
         int start = parts.size();
         this.delegate.collectParts(level, pos, state, random, parts);
         ClientLevel world = Minecraft.getInstance().level;
         if (level != BlockAndTintGetter.EMPTY && world != null && world.dimension() == HageWorld.LEVEL) {
            boolean plant = this.kind < 0;
            int cell = this.data.cell(pos.getX(), pos.getY() - (plant ? 1 : 0), pos.getZ());
            if (cell >= 0) {
               int blade = Byte.toUnsignedInt(this.data.blades[cell]) - 1;
               if (plant ? blade >= 0 && blade / 32 == ~this.kind : this.data.ground[cell] == this.kind) {
                  int phase = 0;
                  if (plant) {
                     double x = pos.getX() + 0.5 + this.data.transforms[0][cell] / 256.0;
                     double z = pos.getZ() + 0.5 + this.data.transforms[1][cell] / 256.0;
                     phase = Math.floorMod((int)Math.round((x * 0.35 + z * 0.19) * 4.0 / Math.PI), 8);
                  }

                  for (int k = start; k < parts.size(); k++) {
                     parts.set(k, new HageSurfaceModels.SurfacePart(parts.get(k), this.kind, cell, phase, this.data, this.sprites));
                  }
               }
            }
         }
      }

      @Deprecated
      public int materialFlags() {
         return this.delegate.materialFlags() | (this.kind < 0 ? 2 : 0);
      }

      public int materialFlags(BlockAndTintGetter level, BlockPos pos, BlockState state) {
         return this.delegate.materialFlags(level, pos, state) | (this.kind < 0 ? 2 : 0);
      }
   }

   private record SurfacePart(BlockStateModelPart original, int kind, int cell, int phase, HageSurfaceData data, HageSurfaceModels.Sprites sprites)
      implements BlockStateModelPart {
      public List<BakedQuad> getQuads(@Nullable Direction side) {
         List<BakedQuad> quads = this.original.getQuads(side);
         if (!quads.isEmpty() && (this.kind <= 0 || side == null || side == Direction.UP)) {
            ArrayList<BakedQuad> result = new ArrayList<>(quads.size());

            for (BakedQuad q : quads) {
               result.add(this.kind < 0 ? this.plant(q) : (q.direction() == Direction.UP ? this.ground(q) : q));
            }

            return result;
         } else {
            return quads;
         }
      }

      private BakedQuad ground(BakedQuad q) {
         int ref = this.data.surface[this.cell];
         if (ref < 0) {
            int slot = ~ref;
            return HageSurfaceModels.mapped(
               q,
               this.sprites.road[slot / 1024],
               slot % 1024,
               32,
               q.bakedColors(),
               q.position0(),
               q.position1(),
               q.position2(),
               q.position3(),
               q.direction(),
               q.bakedNormals()
            );
         } else {
            TextureAtlasSprite grain = this.sprites.grains.get(q.materialInfo().sprite());
            if (grain != null && ref != 0) {
               int offset = (ref - 1) * 4;
               return HageSurfaceModels.mapped(
                  q,
                  grain,
                  0,
                  1,
                  BakedColors.of(
                     this.corner(q.position0(), offset),
                     this.corner(q.position1(), offset),
                     this.corner(q.position2(), offset),
                     this.corner(q.position3(), offset)
                  ),
                  q.position0(),
                  q.position1(),
                  q.position2(),
                  q.position3(),
                  q.direction(),
                  q.bakedNormals()
               );
            } else {
               return q;
            }
         }
      }

      private int corner(Vector3fc p, int offset) {
         int index = p.z() < 0.5F ? (p.x() < 0.5F ? 0 : 1) : (p.x() < 0.5F ? 3 : 2);
         return this.data.colours[offset + index];
      }

      private Vector3fc vertex(Vector3fc p) {
         byte cos = this.data.transforms[2][this.cell];
         byte sin = this.data.transforms[3][this.cell];
         if (cos == 0 && sin == 0) {
            return p;
         } else {
            float x = p.x() - 0.5F;
            float z = p.z() - 0.5F;
            float cosWidth = cos / 110.0F;
            float sinWidth = sin / 110.0F;
            return new Vector3f(
               0.5F + this.data.transforms[0][this.cell] / 256.0F + cosWidth * x + sinWidth * z,
               p.y() * (1.0F + this.data.transforms[4][this.cell] / 256.0F),
               0.5F + this.data.transforms[1][this.cell] / 256.0F - sinWidth * x + cosWidth * z
            );
         }
      }

      private BakedQuad plant(BakedQuad q) {
         Vector3fc a = this.vertex(q.position0());
         Vector3fc b = this.vertex(q.position1());
         Vector3fc c = this.vertex(q.position2());
         Vector3fc d = this.vertex(q.position3());
         boolean alongU = Math.abs(UVPair.unpackU(q.packedUV1()) - UVPair.unpackU(q.packedUV0()))
            > Math.abs(UVPair.unpackU(q.packedUV3()) - UVPair.unpackU(q.packedUV0()));
         Vector3fc end = alongU ? b : d;
         float deltaU = UVPair.unpackU(alongU ? q.packedUV1() : q.packedUV3()) - UVPair.unpackU(q.packedUV0());
         float alignment = ((end.x() - a.x()) * 0.067F + (end.z() - a.z()) * 0.024F) * deltaU;
         int shade = (Byte.toUnsignedInt(this.data.blades[this.cell]) - 1) % 32;
         int slot = shade * 8 + (this.phase + (alignment < 0.0F ? 4 : 0) & 7);
         int normal = BakedNormals.computeQuadNormal(a, b, c, d);
         Direction facing = Direction.getApproximateNearest(BakedNormals.unpackX(normal), BakedNormals.unpackY(normal), BakedNormals.unpackZ(normal));
         return HageSurfaceModels.mapped(q, this.sprites.blades[~this.kind], slot, 16, q.bakedColors(), a, b, c, d, facing, BakedNormals.of(normal));
      }

      public boolean useAmbientOcclusion() {
         return this.original.useAmbientOcclusion();
      }

      public TriState ambientOcclusion() {
         return this.original.ambientOcclusion();
      }

      public Baked particleMaterial() {
         return this.original.particleMaterial();
      }

      public int materialFlags() {
         return this.original.materialFlags() | (this.kind < 0 ? 2 : 0);
      }
   }

   private static final class WorldData {
      static final HageSurfaceData INSTANCE = HageSurfaceData.load();
   }
}
