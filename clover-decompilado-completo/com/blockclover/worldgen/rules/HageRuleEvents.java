package com.blockclover.worldgen.rules;

import com.blockclover.registry.CloverTreasuryScrollBlock;
import com.blockclover.registry.CloverWideDoorBlock;
import com.blockclover.worldgen.HageWorld;
import com.blockclover.worldgen.KikkaMarketBrick;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.TriState;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.animal.equine.SkeletonHorse;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityInvulnerabilityCheckEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem;
import net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent;
import net.neoforged.neoforge.event.level.BlockEvent.FarmlandTrampleEvent;
import net.neoforged.neoforge.event.level.BlockEvent.FluidPlaceBlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent.Detonate;
import net.neoforged.neoforge.event.level.LevelEvent.Load;
import net.neoforged.neoforge.event.level.PistonEvent.Pre;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.level.block.CropGrowEvent.Pre.Result;
import org.jspecify.annotations.Nullable;

@EventBusSubscriber(
   modid = "blockclover"
)
public final class HageRuleEvents {
   private HageRuleEvents() {
   }

   public static boolean protectedAt(@Nullable LevelAccessor level, BlockPos pos) {
      return level instanceof Level real && real.dimension() == HageWorld.LEVEL && ContinentalTravel.contains(pos.getX(), pos.getZ());
   }

   private static boolean bypasses(@Nullable Entity actor) {
      return actor instanceof Player player && player.canUseGameMasterBlocks();
   }

   private static boolean denied(@Nullable LevelAccessor level, BlockPos pos, @Nullable Entity actor) {
      return protectedAt(level, pos) && !bypasses(actor);
   }

   public static boolean ruled(Player player) {
      return denied(player.level(), player.blockPosition(), player);
   }

   private static boolean altersBlock(BlockState state, Level level, BlockPos pos) {
      Block block = state.getBlock();
      if (block instanceof KikkaMarketBrick brick && brick.isPanel(level, pos)) {
         return false;
      } else if (block instanceof CloverTreasuryScrollBlock && CloverTreasuryScrollBlock.atStand(level, pos)) {
         return false;
      } else if (block instanceof DoorBlock
         || block instanceof CloverWideDoorBlock
         || block instanceof TrapDoorBlock
         || block instanceof FenceGateBlock
         || block instanceof ButtonBlock
         || block instanceof LeverBlock
         || block instanceof BedBlock
         || block instanceof BellBlock) {
         return false;
      } else if (block instanceof LecternBlock) {
         return !(Boolean)state.getValue(LecternBlock.HAS_BOOK);
      } else {
         return block instanceof ChiseledBookShelfBlock ? true : !(block instanceof EnderChestBlock) && state.getMenuProvider(level, pos) == null;
      }
   }

   @SubscribeEvent
   static void onLevelLoad(Load event) {
      if (event.getLevel() instanceof Level level && level.dimension() == HageWorld.LEVEL) {
         WorldBorder border = level.getWorldBorder();
         ((HageBorder)border).blockclover$enableHageBounds();
         if (level instanceof ServerLevel) {
            if (border.getCenterX() != -1511.0 || border.getCenterZ() != 1423.5) {
               border.setCenter(-1511.0, 1423.5);
            }

            if (border.getSize() != HageWorld.BORDER_SIZE) {
               border.setSize(HageWorld.BORDER_SIZE);
            }
         }
      }
   }

   @SubscribeEvent
   static void onBreak(BreakBlockEvent event) {
      if (denied(event.getLevel(), event.getPos(), event.getPlayer())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   static void onLeftClickBlock(LeftClickBlock event) {
      if (denied(event.getLevel(), event.getPos(), event.getEntity())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   static void onPlace(EntityPlaceEvent event) {
      if (denied(event.getLevel(), event.getPos(), event.getEntity())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   static void onRightClickBlock(RightClickBlock event) {
      if (denied(event.getLevel(), event.getPos(), event.getEntity())) {
         event.setUseItem(TriState.FALSE);
         BlockState state = event.getLevel().getBlockState(event.getPos());
         if (altersBlock(state, event.getLevel(), event.getPos())) {
            event.setUseBlock(TriState.FALSE);
         }
      }
   }

   @SubscribeEvent
   static void onRightClickItem(RightClickItem event) {
      Item item = event.getItemStack().getItem();
      if ((item instanceof BucketItem || item instanceof PlaceOnWaterBlockItem)
         && denied(event.getLevel(), event.getEntity().blockPosition(), event.getEntity())) {
         event.setCancellationResult(InteractionResult.FAIL);
         event.setCanceled(true);
      }
   }

   private static boolean decoration(Entity entity) {
      return entity instanceof BlockAttachedEntity || entity instanceof ArmorStand;
   }

   @SubscribeEvent
   static void onEntityInteract(EntityInteract event) {
      Entity target = event.getTarget();
      if (decoration(target) && denied(target.level(), target.blockPosition(), event.getEntity())) {
         event.setCancellationResult(InteractionResult.FAIL);
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   static void onAttackEntity(AttackEntityEvent event) {
      Entity target = event.getTarget();
      if (decoration(target) && denied(target.level(), target.blockPosition(), event.getEntity())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   static void onInvulnerabilityCheck(EntityInvulnerabilityCheckEvent event) {
      Entity entity = event.getEntity();
      DamageSource source = event.getSource();
      if (decoration(entity) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && denied(entity.level(), entity.blockPosition(), source.getEntity())) {
         event.setInvulnerable(true);
      }
   }

   @SubscribeEvent
   static void onPiston(Pre event) {
      if (protectedAt(event.getLevel(), event.getPos())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   static void onBonemeal(BonemealEvent event) {
      if (denied(event.getLevel(), event.getPos(), event.getPlayer())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   static void onTrample(FarmlandTrampleEvent event) {
      if (denied(event.getLevel(), event.getPos(), event.getEntity())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   static void onCropGrow(net.neoforged.neoforge.event.level.block.CropGrowEvent.Pre event) {
      if (protectedAt(event.getLevel(), event.getPos())) {
         event.setResult(Result.DO_NOT_GROW);
      }
   }

   @SubscribeEvent
   static void onExplode(Detonate event) {
      event.getAffectedBlocks().removeIf(pos -> protectedAt(event.getLevel(), pos));
   }

   @SubscribeEvent
   static void onFluidPlace(FluidPlaceBlockEvent event) {
      if (protectedAt(event.getLevel(), event.getPos())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   static void onMobGrief(EntityMobGriefingEvent event) {
      Entity entity = event.getEntity();
      if (protectedAt(entity.level(), entity.blockPosition())) {
         event.setCanGrief(false);
      }
   }

   @SubscribeEvent
   static void onEntityJoin(EntityJoinLevelEvent event) {
      if (event.getEntity() instanceof LightningBolt bolt && protectedAt(event.getLevel(), bolt.blockPosition())) {
         bolt.setVisualOnly(true);
      } else if (event.getEntity() instanceof SkeletonHorse horse && horse.isTrap() && event.getLevel().dimension() == HageWorld.LEVEL) {
         event.setCanceled(true);
      }
   }
}
