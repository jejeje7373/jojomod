package com.blockclover.client.block;

import com.blockclover.BlockClover;
import com.blockclover.worldgen.HageWorld;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.util.TriState;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SnowyBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult;
import net.neoforged.neoforge.client.model.DelegateBlockStateModel;
import net.neoforged.neoforge.client.model.quad.BakedColors;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

final class HeadquartersSurfaceModels {
   private HeadquartersSurfaceModels() {
   }

   static void bake(ModifyBakingResult event) {
      HeadquartersSurfaceData data = HeadquartersSurfaceModels.WorldData.INSTANCE;
      TextureAtlasSprite[] sprites = new TextureAtlasSprite[data.sheetCount];

      for (int i = 0; i < sprites.length; i++) {
         sprites[i] = (TextureAtlasSprite)event.getTextureGetter().apply(BlockClover.id("block/squad_ground/tile_" + i));
      }

      IdentityHashMap<Block, Integer> kinds = new IdentityHashMap<>();

      for (int i = 0; i < data.blocks.length; i++) {
         kinds.put((Block)BuiltInRegistries.BLOCK.getOptional(Identifier.parse(data.blocks[i])).orElseThrow(), i);
      }

      event.getBakingResult()
         .blockStateModels()
         .replaceAll(
            (state, model) -> {
               Integer kind = kinds.get(state.getBlock());
               return (BlockStateModel)(kind != null && (!state.hasProperty(SnowyBlock.SNOWY) || !state.getValue(SnowyBlock.SNOWY))
                  ? new HeadquartersSurfaceModels.GroundModel(model, kind, data, sprites)
                  : model);
            }
         );
   }

   private static final class GroundModel extends DelegateBlockStateModel {
      private final int kind;
      private final HeadquartersSurfaceData data;
      private final TextureAtlasSprite[] sprites;

      GroundModel(BlockStateModel delegate, int kind, HeadquartersSurfaceData data, TextureAtlasSprite[] sprites) {
         super(delegate);
         this.kind = kind;
         this.data = data;
         this.sprites = sprites;
      }

      public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
         int start = parts.size();
         this.delegate.collectParts(level, pos, state, random, parts);
         HeadquartersSurfaceData.Plot plot = this.data.plot(pos.getX(), pos.getZ());
         if (plot != null && level != BlockAndTintGetter.EMPTY) {
            int cell = plot.cell(pos.getX(), pos.getY(), pos.getZ(), this.kind);
            if (cell >= 0) {
               ClientLevel world = Minecraft.getInstance().level;
               if (world != null && world.dimension() == HageWorld.LEVEL) {
                  int tile = plot.tiles[cell];

                  for (int i = start; i < parts.size(); i++) {
                     parts.set(i, new HeadquartersSurfaceModels.GroundPart(parts.get(i), this.sprites[tile >> 10], tile & 1023, plot.colours, cell * 4));
                  }
               }
            }
         }
      }
   }

   private record GroundPart(BlockStateModelPart original, TextureAtlasSprite sprite, int slot, int[] colours, int offset) implements BlockStateModelPart {
      public List<BakedQuad> getQuads(@Nullable Direction side) {
         List<BakedQuad> quads = this.original.getQuads(side);
         if (!quads.isEmpty() && (side == null || side == Direction.UP)) {
            ArrayList<BakedQuad> result = new ArrayList<>(quads.size());

            for (BakedQuad q : quads) {
               result.add(q.direction() == Direction.UP ? this.ground(q) : q);
            }

            return result;
         } else {
            return quads;
         }
      }

      private BakedQuad ground(BakedQuad q) {
         Vector3fc a = q.position0();
         Vector3fc b = q.position1();
         Vector3fc c = q.position2();
         Vector3fc d = q.position3();
         MaterialInfo material = q.materialInfo();
         MaterialInfo top = new MaterialInfo(
            this.sprite, material.layer(), material.itemRenderType(), -1, material.shade(), material.lightEmission(), material.ambientOcclusion()
         );
         return new BakedQuad(
            a,
            b,
            c,
            d,
            this.uv(a),
            this.uv(b),
            this.uv(c),
            this.uv(d),
            q.direction(),
            top,
            q.bakedNormals(),
            BakedColors.of(this.colour(a), this.colour(b), this.colour(c), this.colour(d))
         );
      }

      private long uv(Vector3fc p) {
         return UVPair.pack(this.sprite.getU(((this.slot & 31) + p.x()) / 32.0F), this.sprite.getV(((this.slot >> 5) + p.z()) / 32.0F));
      }

      private int colour(Vector3fc p) {
         int corner = p.z() < 0.5F ? (p.x() < 0.5F ? 0 : 1) : (p.x() < 0.5F ? 3 : 2);
         return this.colours[this.offset + corner];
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
         return this.original.materialFlags();
      }
   }

   private static final class WorldData {
      static final HeadquartersSurfaceData INSTANCE = HeadquartersSurfaceData.load();
   }
}
