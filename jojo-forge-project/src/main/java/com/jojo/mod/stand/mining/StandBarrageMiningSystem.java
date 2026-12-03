package com.jojo.mod.stand.mining;

import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.theworld.TheWorldRushGeometry;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.level.BlockEvent.BreakEvent;

public final class StandBarrageMiningSystem {
   private static final Map<UUID, StandBarrageMiningSystem.MiningSession> SESSIONS = new HashMap<>();
   private static final ThreadLocal<UUID> ACTIVE_BARRAGE_BREAKER = new ThreadLocal<>();
   private static final AtomicInteger NEXT_BREAKER_ID = new AtomicInteger(-1000000000);

   private StandBarrageMiningSystem() {
   }

   public static void tick(ServerPlayer owner, StandBarrageMiningSystem.BarrageShape shape) {
      if (owner != null && shape != null && owner.isAlive() && !owner.isSpectator()) {
         AbstractStandEntity stand = StandManager.findOwnedStand(owner);
         StandBarrageMiningProfile profile = stand == null ? StandBarrageMiningProfile.DISABLED : stand.getBarrageMiningProfile();
         if (profile != null && profile.enabled()) {
            ServerLevel level = owner.serverLevel();
            StandBarrageMiningSystem.MiningSession session = SESSIONS.computeIfAbsent(
               owner.getUUID(), ignored -> new StandBarrageMiningSystem.MiningSession(level)
            );
            if (session.level != level) {
               clearCracks(session);
               session = new StandBarrageMiningSystem.MiningSession(level);
               SESSIONS.put(owner.getUUID(), session);
            }

            for (BlockPos pos : shape == StandBarrageMiningSystem.BarrageShape.KICK ? createKickTargets(stand) : createPunchTargets(stand)) {
               mineOneTick(owner, profile, session, pos);
            }
         } else {
            clear(owner);
         }
      } else {
         clear(owner);
      }
   }

   public static void pause(ServerPlayer owner) {
   }

   public static void clear(ServerPlayer owner) {
      if (owner != null) {
         StandBarrageMiningSystem.MiningSession removed = SESSIONS.remove(owner.getUUID());
         clearCracks(removed);
      }
   }

   public static void tickSavedCracks(ServerPlayer owner) {
      if (owner != null) {
         StandBarrageMiningSystem.MiningSession session = SESSIONS.get(owner.getUUID());
         if (session != null) {
            if (owner.isAlive() && !owner.isSpectator() && session.level == owner.serverLevel()) {
               long gameTime = session.level.getGameTime();
               if (gameTime >= session.nextRefreshGameTime) {
                  session.nextRefreshGameTime = gameTime + 100L;
                  Iterator<Entry<BlockPos, StandBarrageMiningSystem.BlockProgress>> iterator = session.blocks.entrySet().iterator();

                  while (iterator.hasNext()) {
                     Entry<BlockPos, StandBarrageMiningSystem.BlockProgress> entry = iterator.next();
                     StandBarrageMiningSystem.BlockProgress progress = entry.getValue();
                     BlockState current = session.level.getBlockState(entry.getKey());
                     if (current.isAir() || !current.equals(progress.state)) {
                        session.level.destroyBlockProgress(progress.breakerId, entry.getKey(), -1);
                        iterator.remove();
                     } else if (progress.crackStage >= 0) {
                        session.level.destroyBlockProgress(progress.breakerId, entry.getKey(), progress.crackStage);
                     }
                  }
               }
            } else {
               clear(owner);
            }
         }
      }
   }

   public static boolean isBarrageBreak(Player player) {
      UUID active = ACTIVE_BARRAGE_BREAKER.get();
      return player != null && active != null && active.equals(player.getUUID());
   }

   private static Set<BlockPos> createPunchTargets(AbstractStandEntity stand) {
      Vec3 forward = TheWorldRushGeometry.horizontalForward(stand.yBodyRot);
      Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
      int reach = Math.max(1, Mth.ceil(4.0));
      Set<BlockPos> targets = new LinkedHashSet<>(reach * 6);

      for (int depth = 1; depth <= reach; depth++) {
         for (int height = 0; height < 2; height++) {
            for (int lateral = -1; lateral <= 1; lateral++) {
               targets.add(targetAt(stand, forward, right, depth, lateral, height));
            }
         }
      }

      return targets;
   }

   private static Set<BlockPos> createKickTargets(AbstractStandEntity stand) {
      Vec3 forward = TheWorldRushGeometry.horizontalForward(stand.yBodyRot);
      Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
      int reach = Math.max(1, Mth.ceil(4.0));
      Set<BlockPos> targets = new LinkedHashSet<>(reach * 6);

      for (int depth = 1; depth <= reach; depth++) {
         int stepY = -(depth - 1);

         for (int height = 0; height < 2; height++) {
            for (int lateral = -1; lateral <= 1; lateral++) {
               targets.add(targetAt(stand, forward, right, depth, lateral, stepY + height));
            }
         }
      }

      return targets;
   }

   private static BlockPos targetAt(AbstractStandEntity stand, Vec3 forward, Vec3 right, int depth, int lateral, int heightOffset) {
      return BlockPos.containing(
         stand.getX() + forward.x * (double)depth + right.x * (double)lateral,
         stand.getY() + 0.01 + (double)heightOffset,
         stand.getZ() + forward.z * (double)depth + right.z * (double)lateral
      );
   }

   private static void mineOneTick(ServerPlayer owner, StandBarrageMiningProfile profile, StandBarrageMiningSystem.MiningSession session, BlockPos pos) {
      ServerLevel level = session.level;
      if (level.isInWorldBounds(pos)) {
         BlockState state = level.getBlockState(pos);
         if (state.isAir()) {
            removeProgress(session, pos);
         } else {
            float hardness = state.getDestroySpeed(level, pos);
            if (!(hardness < 0.0F) && canAttemptBreak(owner, level, pos, state)) {
               StandBarrageMiningSystem.BlockProgress progress = session.blocks.get(pos);
               if (progress == null || !progress.state.equals(state)) {
                  removeProgress(session, pos);
                  progress = new StandBarrageMiningSystem.BlockProgress(state, NEXT_BREAKER_ID.getAndDecrement());
                  session.blocks.put(pos.immutable(), progress);
               }

               if (!progress.denied) {
                  StandBarrageMiningProfile.ToolSelection tool = profile.selectTool(state);
                  boolean canHarvest = ForgeEventFactory.doPlayerHarvestCheck(owner, state, tool.canHarvest());
                  float increment;
                  if (hardness == 0.0F) {
                     increment = 1.0F;
                  } else {
                     increment = tool.destroySpeed() / hardness / (canHarvest ? 30.0F : 100.0F);
                  }

                  progress.amount = progress.amount + Math.max(0.0F, increment);
                  int crackStage = Math.min(9, (int)(progress.amount * 10.0F));
                  if (crackStage != progress.crackStage && progress.amount < 1.0F) {
                     level.destroyBlockProgress(progress.breakerId, pos, crackStage);
                     progress.crackStage = crackStage;
                  }

                  if (!(progress.amount < 1.0F)) {
                     StandBarrageMiningSystem.BreakResult result = breakBlock(owner, pos, state, tool.stack(), canHarvest);
                     level.destroyBlockProgress(progress.breakerId, pos, -1);
                     if (result != StandBarrageMiningSystem.BreakResult.SUCCESS && result != StandBarrageMiningSystem.BreakResult.RETRY) {
                        progress.amount = 0.0F;
                        progress.crackStage = -1;
                        progress.denied = true;
                     } else {
                        session.blocks.remove(pos);
                     }
                  }
               }
            } else {
               removeProgress(session, pos);
            }
         }
      }
   }

   private static boolean canAttemptBreak(ServerPlayer owner, ServerLevel level, BlockPos pos, BlockState state) {
      if (!level.mayInteract(owner, pos)) {
         return false;
      } else {
         GameType gameType = owner.gameMode.getGameModeForPlayer();
         return owner.blockActionRestricted(level, pos, gameType) ? false : !(state.getBlock() instanceof GameMasterBlock) || owner.canUseGameMasterBlocks();
      }
   }

   private static StandBarrageMiningSystem.BreakResult breakBlock(
      ServerPlayer owner, BlockPos pos, BlockState expectedState, ItemStack virtualTool, boolean canHarvest
   ) {
      ServerLevel level = owner.serverLevel();
      BlockState currentState = level.getBlockState(pos);
      if (currentState != expectedState) {
         return StandBarrageMiningSystem.BreakResult.RETRY;
      } else {
         BreakEvent event = new BreakEvent(level, pos, currentState, owner);
         int defaultExperience = canHarvest ? currentState.getExpDrop(level, level.random, pos, 0, 0) : 0;
         event.setExpToDrop(defaultExperience);
         ACTIVE_BARRAGE_BREAKER.set(owner.getUUID());

         try {
            MinecraftForge.EVENT_BUS.post(event);
         } finally {
            ACTIVE_BARRAGE_BREAKER.remove();
         }

         if (event.isCanceled()) {
            owner.connection.send(new ClientboundBlockUpdatePacket(level, pos));
            return StandBarrageMiningSystem.BreakResult.DENIED;
         } else {
            currentState = level.getBlockState(pos);
            if (currentState != expectedState) {
               owner.connection.send(new ClientboundBlockUpdatePacket(level, pos));
               return StandBarrageMiningSystem.BreakResult.RETRY;
            } else {
               BlockEntity blockEntity = level.getBlockEntity(pos);
               Block block = currentState.getBlock();
               boolean removed = currentState.onDestroyedByPlayer(level, pos, owner, canHarvest, level.getFluidState(pos));
               if (!removed) {
                  owner.connection.send(new ClientboundBlockUpdatePacket(level, pos));
                  return StandBarrageMiningSystem.BreakResult.DENIED;
               } else {
                  block.destroy(level, pos, currentState);
                  level.levelEvent(owner, 2001, pos, Block.getId(currentState));
                  if (canHarvest) {
                     block.playerDestroy(level, owner, pos, currentState, blockEntity, virtualTool.copy());
                  }

                  if (event.getExpToDrop() > 0) {
                     block.popExperience(level, pos, event.getExpToDrop());
                  }

                  return StandBarrageMiningSystem.BreakResult.SUCCESS;
               }
            }
         }
      }
   }

   private static void removeProgress(StandBarrageMiningSystem.MiningSession session, BlockPos pos) {
      StandBarrageMiningSystem.BlockProgress removed = session.blocks.remove(pos);
      if (removed != null) {
         session.level.destroyBlockProgress(removed.breakerId, pos, -1);
      }
   }

   private static void clearCracks(StandBarrageMiningSystem.MiningSession session) {
      if (session != null) {
         for (Entry<BlockPos, StandBarrageMiningSystem.BlockProgress> entry : session.blocks.entrySet()) {
            session.level.destroyBlockProgress(entry.getValue().breakerId, entry.getKey(), -1);
         }

         session.blocks.clear();
      }
   }

   public static enum BarrageShape {
      PUNCH,
      KICK;
   }

   private static final class BlockProgress {
      private final BlockState state;
      private final int breakerId;
      private float amount;
      private int crackStage = -1;
      private boolean denied;

      private BlockProgress(BlockState state, int breakerId) {
         this.state = state;
         this.breakerId = breakerId;
      }
   }

   private static enum BreakResult {
      SUCCESS,
      DENIED,
      RETRY;
   }

   private static final class MiningSession {
      private final ServerLevel level;
      private final Map<BlockPos, StandBarrageMiningSystem.BlockProgress> blocks = new HashMap<>();
      private long nextRefreshGameTime;

      private MiningSession(ServerLevel level) {
         this.level = level;
         this.nextRefreshGameTime = level.getGameTime();
      }
   }
}
