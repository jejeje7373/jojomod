package com.blockclover.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.MapCodec;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class KikkaMarketBrick extends Block {
   private static final MapCodec<KikkaMarketBrick> CODEC = simpleCodec(KikkaMarketBrick::new);
   private static final KikkaMarketBrick.Opening OPENING = KikkaMarketBrick.Opening.load();
   private static final double WATCH_DIAMETER = OPENING.closeRange() * 2.0;
   private static final AABB WATCH = AABB.ofSize(OPENING.center(), WATCH_DIAMETER, WATCH_DIAMETER, WATCH_DIAMETER);
   private static final int CHECK_TICKS = 5;

   public KikkaMarketBrick(Properties properties) {
      super(properties);
   }

   protected MapCodec<KikkaMarketBrick> codec() {
      return CODEC;
   }

   public boolean isPanel(Level level, BlockPos pos) {
      return level.dimension() == HageWorld.LEVEL && OPENING.volume().contains(Vec3.atCenterOf(pos));
   }

   protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
      if (this.isPanel(level, pos)
         && !player.isSpectator()
         && !(player.getEyePosition().distanceToSqr(OPENING.center()) > OPENING.centerRange() * OPENING.centerRange())) {
         HitResult sight = player.pick(OPENING.reach(), 1.0F, false);
         if (sight.getType() == Type.BLOCK && ((BlockHitResult)sight).getBlockPos().equals(pos)) {
            if (level instanceof ServerLevel server) {
               if (!server.hasChunksAt(OPENING.lower(), OPENING.upper()) || !server.getBlockState(OPENING.lintel()).is(this)) {
                  return InteractionResult.PASS;
               }

               for (BlockPos brick : BlockPos.betweenClosed(OPENING.lower(), OPENING.upper())) {
                  if (!server.getBlockState(brick).is(this)) {
                     return InteractionResult.PASS;
                  }
               }

               server.scheduleTick(OPENING.lintel(), this, 5);

               for (BlockPos brickx : BlockPos.betweenClosed(OPENING.lower(), OPENING.upper())) {
                  server.setBlockAndUpdate(brickx, Blocks.AIR.defaultBlockState());
               }
            }

            return InteractionResult.SUCCESS;
         } else {
            return InteractionResult.PASS;
         }
      } else {
         return InteractionResult.PASS;
      }
   }

   protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
      if (level.dimension() == HageWorld.LEVEL && pos.equals(OPENING.lintel())) {
         boolean occupied = !level.getEntitiesOfClass(
                  Player.class,
                  WATCH,
                  p -> p.isAlive() && !p.isSpectator() && p.getEyePosition().distanceToSqr(OPENING.center()) <= OPENING.closeRange() * OPENING.closeRange()
               )
               .isEmpty()
            || !level.getEntitiesOfClass(LivingEntity.class, OPENING.volume()).isEmpty();
         if (!occupied && level.hasChunksAt(OPENING.lower(), OPENING.upper())) {
            for (BlockPos brick : BlockPos.betweenClosed(OPENING.lower(), OPENING.upper())) {
               if (level.getBlockState(brick).isAir()) {
                  level.setBlockAndUpdate(brick, this.defaultBlockState());
               }
            }
         } else {
            level.scheduleTick(pos, this, 5);
         }
      }
   }

   private record Opening(BlockPos lower, BlockPos upper, BlockPos lintel, Vec3 center, AABB volume, double reach, double centerRange, double closeRange) {
      static KikkaMarketBrick.Opening load() {
         String path = "/data/blockclover/hage/world/market_wall.json";

         try {
            KikkaMarketBrick.Opening var7;
            try (InputStreamReader reader = new InputStreamReader(
                  Objects.requireNonNull(KikkaMarketBrick.class.getResourceAsStream(path), path), StandardCharsets.UTF_8
               )) {
               JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
               BlockPos lower = position(json.getAsJsonArray("lower"));
               BlockPos upper = position(json.getAsJsonArray("upper"));
               BlockPos touch = position(json.getAsJsonArray("touch"));
               BlockPos lintel = new BlockPos(touch.getX(), upper.getY() + 1, touch.getZ());
               var7 = new KikkaMarketBrick.Opening(
                  lower,
                  upper,
                  lintel,
                  Vec3.atCenterOf(touch),
                  AABB.encapsulatingFullBlocks(lower, upper),
                  json.get("reach").getAsDouble(),
                  json.get("centerRange").getAsDouble(),
                  json.get("closeRange").getAsDouble()
               );
            }

            return var7;
         } catch (IOException var10) {
            throw new IllegalStateException("Cannot read Kikka market wall " + path, var10);
         }
      }

      private static BlockPos position(JsonArray p) {
         return new BlockPos(p.get(0).getAsInt(), p.get(1).getAsInt(), p.get(2).getAsInt());
      }
   }
}
