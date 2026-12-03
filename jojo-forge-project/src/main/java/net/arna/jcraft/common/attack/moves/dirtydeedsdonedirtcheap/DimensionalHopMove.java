package net.arna.jcraft.common.attack.moves.dirtydeedsdonedirtcheap;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import io.netty.buffer.Unpooled;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.IntStream;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.registry.JDimensionRegistry;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.common.tickable.PastDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.lighting.DataLayerStorageMap;
import org.jetbrains.annotations.NotNull;

public final class DimensionalHopMove<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<DimensionalHopMove<A>, A> {
   private final int dimensionalHopDuration;
   static final boolean enableLightingFix = false;

   public DimensionalHopMove(
      int cooldown,
      int windup,
      int duration,
      float moveDistance,
      float damage,
      int stun,
      float hitboxSize,
      float knockback,
      float offset,
      int dimensionalHopDuration
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      if (dimensionalHopDuration < 0) {
         throw new IllegalArgumentException("dimensionHopTime cannot be negative!");
      } else {
         this.dimensionalHopDuration = dimensionalHopDuration;
      }
   }

   @NotNull
   @Override
   public MoveType<DimensionalHopMove<A>> getMoveType() {
      return DimensionalHopMove.Type.INSTANCE.cast();
   }

   @Override
   public boolean conditionsMet(A attacker) {
      return super.conditionsMet(attacker) || attacker.getEntityWorld().dimension().equals(JDimensionRegistry.AU_DIMENSION_KEY);
   }

   @Override
   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      LivingEntity baseEntity = attacker.getBaseEntity();
      if (baseEntity.level() != JCraft.auWorld) {
         JCraft.auWorld.getChunkSource().addRegionTicket(TicketType.PORTAL, baseEntity.chunkPosition(), -5, baseEntity.blockPosition());
         JCraft.preloadLockTicks = this.getWindup();
      }
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      if (this.dimensionalHopDuration == 0) {
         return targets;
      } else {
         ServerLevel world = (ServerLevel)attacker.getEntityWorld();
         if (world.dimension().equals(JDimensionRegistry.AU_DIMENSION_KEY)) {
            if (user instanceof ServerPlayer serverPlayer) {
               boolean isStored = PastDimensions.tryExit(user, targets);
               if (!isStored) {
                  PastDimensions.safeReturn(serverPlayer);
               }

               return Set.of();
            } else {
               return Set.of();
            }
         } else if (JCraft.auWorld == null) {
            throw new IllegalStateException("Alternate Universe could not be found.");
         } else {
            LivingEntity baseEntity = attacker.getBaseEntity();
            fixLightInAU(baseEntity, world, JCraft.auWorld);
            Set<LivingEntity> toHop = new HashSet<>(targets);
            toHop.add(user);
            int heightOffset = JCraft.auWorld.getHeight() - world.getHeight();

            for (LivingEntity entity : toHop) {
               JCraft.dimensionHop(entity, heightOffset / 2, this.dimensionalHopDuration);
            }

            return targets;
         }
      }
   }

   private static void fixLightInAU(LivingEntity attacker, ServerLevel world, ServerLevel auWorld) {
      ChunkPos origin = attacker.chunkPosition();
      boolean someModMessedUpLight = true;
      DataLayerStorageMap<?> ogBlockLightStorage = null;
      DataLayerStorageMap<?> ogUncachedBlockLightStorage = null;
      DataLayerStorageMap<?> auBlockLightStorage = null;
      DataLayerStorageMap<?> auUncachedBlockLightStorage = null;
      DataLayerStorageMap<?> ogSkyLightStorage = null;
      DataLayerStorageMap<?> ogUncachedSkyLightStorage = null;
      DataLayerStorageMap<?> auSkyLightStorage = null;
      DataLayerStorageMap<?> auUncachedSkyLightStorage = null;

      for (int x = -3; x < 4; x++) {
         for (int z = -3; z < 4; z++) {
            int cX = origin.x + x;
            int cZ = origin.z + z;
            JCraft.preloadChunk(auWorld, cX, cZ);
            LevelChunk ogChunk = world.getChunk(cX, cZ);
            LevelChunk auChunk = auWorld.getChunk(cX, cZ);
            LevelChunkSection[] sections = ogChunk.getSections();
            LevelChunkSection[] copies = IntStream.range(0, sections.length).mapToObj(i -> {
               LevelChunkSection copy = new LevelChunkSection(world.registryAccess().registryOrThrow(Registries.BIOME));
               FriendlyByteBuf serialized = new FriendlyByteBuf(Unpooled.buffer());
               sections[i].write(serialized);
               copy.read(serialized);
               return copy;
            }).toArray(LevelChunkSection[]::new);
            LevelChunkSection[] auSec = auChunk.getSections();
            System.arraycopy(copies, 0, auSec, 0, Math.min(copies.length, auSec.length));
            if (!someModMessedUpLight) {
               for (int y = auWorld.getMinBuildHeight(); y < auWorld.getMaxBuildHeight(); y += 16) {
                  long cPos = SectionPos.asLong(new BlockPos(cX * 16, y, cZ * 16));
                  DataLayer a = ogBlockLightStorage.getLayer(cPos);
                  if (a != null) {
                     auBlockLightStorage.setLayer(cPos, a);
                  }

                  a = ogUncachedBlockLightStorage.getLayer(cPos);
                  if (a != null) {
                     auUncachedBlockLightStorage.setLayer(cPos, a);
                  }

                  a = ogSkyLightStorage.getLayer(cPos);
                  if (a != null) {
                     auSkyLightStorage.setLayer(cPos, a);
                  }

                  a = ogUncachedSkyLightStorage.getLayer(cPos);
                  if (a != null) {
                     auUncachedSkyLightStorage.setLayer(cPos, a);
                  }
               }
            }
         }
      }

      for (BlockPos pos : BlockPos.betweenClosed(
         new BlockPos(origin.getMinBlockX() - 48, world.getMinBuildHeight(), origin.getMinBlockZ() - 48),
         new BlockPos(origin.getMaxBlockX() + 48, world.getMaxBuildHeight(), origin.getMaxBlockZ() + 48)
      )) {
         auWorld.removeBlockEntity(pos);
         auWorld.getBlockEntity(pos);
         if (auWorld.getBlockState(pos).is(JTagRegistry.AU_REPLACED_WITH_AIR)) {
            auWorld.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
         }
      }
   }

   @NonNull
   protected DimensionalHopMove<A> getThis() {
      return this;
   }

   @NonNull
   public DimensionalHopMove<A> copy() {
      return this.copyExtras(
         new DimensionalHopMove<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.getDimensionalHopDuration()
         )
      );
   }

   public int getDimensionalHopDuration() {
      return this.dimensionalHopDuration;
   }

   public static class Type extends AbstractSimpleAttack.Type<DimensionalHopMove<?>> {
      public static final DimensionalHopMove.Type INSTANCE = new DimensionalHopMove.Type();

      @NotNull
      @Override
      protected App<Mu<DimensionalHopMove<?>>, DimensionalHopMove<?>> buildCodec(Instance<DimensionalHopMove<?>> instance) {
         return instance.group(
               this.extras(),
               this.attackExtras(),
               this.cooldown(),
               this.windup(),
               this.duration(),
               this.moveDistance(),
               this.damage(),
               this.stun(),
               this.hitboxSize(),
               this.knockback(),
               this.offset(),
               ExtraCodecs.NON_NEGATIVE_INT.fieldOf("dimensionalHopDuration").forGetter(DimensionalHopMove::getDimensionalHopDuration)
            )
            .apply(instance, this.applyAttackExtras(DimensionalHopMove::new));
      }
   }
}
