package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.registry.CloverBlocks;
import com.blockclover.worldgen.rules.HageSpawn;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.equine.SkeletonHorse;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.jspecify.annotations.Nullable;

public final class HageRulesScenario implements ClientQaScenario {
   private static final Vec3 FIELDS = new Vec3(42.0, 75.0, 205.0);
   private static final BlockPos ARCHIVE = new BlockPos(225, 116, -220);
   private static final Vec3 PARLOUR = new Vec3(-62.5, 78.1, -3.5);
   private ResourceKey<Level> savedLevel = Level.OVERWORLD;
   private Vec3 savedPos = Vec3.ZERO;
   private GameType savedMode = GameType.CREATIVE;
   @Nullable
   private BlockPos farmland;

   @Override
   public String description() {
      return "Hage rules: arrival spot and facing, border, break/place refused, door and chest open, no trampling, bookshelf holds and keeps its books, lectern holds a book, no thunder trap horse or raid, plain mobs still spawn";
   }

   @Override
   public long timeoutSeconds() {
      return 400L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      Vec3 spawn = HageSpawn.position();
      script.action("setup", game, 1.0F, (mc, s) -> HageQa.onServer(mc, player -> {
         this.savedLevel = player.level().dimension();
         this.savedPos = player.position();
         this.savedMode = player.gameMode();
         player.getInventory().clearContent();
         return null;
      }));
      script.action("arrive", game, 1.2F, (mc, s) -> HageQa.onServer(mc, player -> {
         player.setGameMode(GameType.SPECTATOR);
         return player.teleportTo(HageQa.hage(player), spawn.x, spawn.y, spawn.z, Set.of(), -90.0F, -24.0F, true);
      }));
      script.waitFor("loaded_spawn", game, 1.5F, 60.0F, HageQa.settled(spawn.x, spawn.z, 4));
      script.action(
         "spawn_and_border",
         game,
         0.5F,
         (mc, s) -> {
            HageQa.onServer(
               mc,
               player -> {
                  ServerLevel level = HageQa.hage(player);
                  BlockPos feet = player.blockPosition();
                  boolean at = player.level() == level
                     && player.position().distanceTo(spawn) < 0.01
                     && player.getYRot() == -90.0F
                     && player.getXRot() == -24.0F;
                  HageQa.result(
                     s,
                     "spawn_position_facing",
                     at,
                     String.format(
                        Locale.ROOT,
                        "%s at %.2f %.2f %.2f yaw %.1f pitch %.1f",
                        player.level().dimension().identifier(),
                        player.getX(),
                        player.getY(),
                        player.getZ(),
                        player.getYRot(),
                        player.getXRot()
                     )
                  );
                  BlockState ground = level.getBlockState(feet.below());
                  boolean safe = level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                     && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
                     && !ground.getCollisionShape(level, feet.below()).isEmpty()
                     && ground.getFluidState().isEmpty();
                  HageQa.result(s, "spawn_safe_ground", safe, "feet " + level.getBlockState(feet) + ", ground " + ground);
                  Vec3 eye = player.getEyePosition();
                  BlockHitResult view = level.clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(40.0)), Block.OUTLINE, Fluid.NONE, player));
                  HageQa.result(
                     s,
                     "spawn_looks_at_build",
                     view.getType() == Type.BLOCK,
                     "look ray hits " + level.getBlockState(view.getBlockPos()) + " at " + view.getBlockPos().toShortString()
                  );
                  WorldBorder border = level.getWorldBorder();
                  boolean borderOk = border.getMinX() == -10226.0 && border.getMaxX() == 7204.0 && border.getMinZ() == -9376.0 && border.getMaxZ() == 12223.0;
                  HageQa.result(
                     s,
                     "border_server",
                     borderOk,
                     String.format(Locale.ROOT, "centre %.1f %.1f size %.1f", border.getCenterX(), border.getCenterZ(), border.getSize())
                  );
                  return null;
               }
            );
            WorldBorder client = mc.level.getWorldBorder();
            HageQa.result(
               s,
               "border_client",
               client.getMinX() == -10226.0 && client.getMaxX() == 7204.0 && client.getMinZ() == -9376.0 && client.getMaxZ() == 12223.0,
               String.format(Locale.ROOT, "x %.1f..%.1f z %.1f..%.1f", client.getMinX(), client.getMaxX(), client.getMinZ(), client.getMaxZ())
            );
         }
      );
      script.action(
         "break_and_place",
         game,
         0.8F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel level = HageQa.hage(player);
               player.setGameMode(GameType.SURVIVAL);
               Vec3 eye = player.getEyePosition();
               BlockPos wall = level.clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(40.0)), Block.OUTLINE, Fluid.NONE, player)).getBlockPos();

               for (BlockPos target : new BlockPos[]{player.blockPosition().below(), wall}) {
                  BlockState before = level.getBlockState(target);
                  boolean broke = player.gameMode.destroyBlock(target);
                  HageQa.result(
                     s,
                     "break_refused",
                     !broke && level.getBlockState(target) == before,
                     before + " at " + target.toShortString() + " -> destroyBlock " + broke + ", now " + level.getBlockState(target)
                  );
               }

               BlockPos ground = player.blockPosition().below().south(3);
               ground = new BlockPos(ground.getX(), level.getHeight(Types.MOTION_BLOCKING, ground.getX(), ground.getZ()) - 1, ground.getZ());
               BlockState above = level.getBlockState(ground.above());
               player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT, 4));
               InteractionResult result = player.gameMode
                  .useItemOn(
                     player,
                     level,
                     player.getMainHandItem(),
                     InteractionHand.MAIN_HAND,
                     new BlockHitResult(Vec3.atCenterOf(ground).add(0.0, 0.5, 0.0), Direction.UP, ground, false)
                  );
               HageQa.result(
                  s,
                  "place_refused",
                  level.getBlockState(ground.above()) == above,
                  "dirt on "
                     + level.getBlockState(ground)
                     + " at "
                     + ground.toShortString()
                     + " -> "
                     + result
                     + ", above now "
                     + level.getBlockState(ground.above())
               );
               player.getInventory().clearContent();
               return null;
            }
         )
      );
      script.action(
         "door_and_chest",
         game,
         1.0F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel level = HageQa.hage(player);
               BlockPos door = nearest(
                  level,
                  player.blockPosition(),
                  64,
                  12,
                  30,
                  (pos, state) -> state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER
               );
               if (door == null) {
                  HageQa.result(s, "door_opens", false, "no door within 64 blocks of the spawn");
               } else {
                  boolean was = (Boolean)level.getBlockState(door).getValue(DoorBlock.OPEN);
                  Direction facing = (Direction)level.getBlockState(door).getValue(DoorBlock.FACING);
                  InteractionResult result = player.gameMode
                     .useItemOn(player, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(door), facing, door, false));
                  boolean now = (Boolean)level.getBlockState(door).getValue(DoorBlock.OPEN);
                  HageQa.result(
                     s,
                     "door_opens",
                     now != was,
                     level.getBlockState(door).getBlock() + " at " + door.toShortString() + " open " + was + " -> " + now + " (" + result + ")"
                  );
                  if (now != was) {
                     player.gameMode
                        .useItemOn(player, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(door), facing, door, false));
                  }
               }

               BlockPos chest = nearest(level, player.blockPosition(), 128, 16, 40, (pos, state) -> state.getBlock() instanceof ChestBlock);
               if (chest == null) {
                  HageQa.result(s, "chest_opens", false, "no chest within 128 blocks of the spawn (loaded chunks)");
               } else {
                  InteractionResult resultx = player.gameMode
                     .useItemOn(
                        player,
                        level,
                        ItemStack.EMPTY,
                        InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(chest).add(0.0, 0.5, 0.0), Direction.UP, chest, false)
                     );
                  boolean open = player.containerMenu != player.inventoryMenu;
                  HageQa.result(
                     s,
                     "chest_opens",
                     open,
                     "chest at " + chest.toShortString() + " -> " + resultx + ", menu " + player.containerMenu.getClass().getSimpleName()
                  );
                  player.closeContainer();
               }

               BlockPos lectern = nearest(
                  level,
                  player.blockPosition(),
                  64,
                  12,
                  30,
                  (pos, state) -> state.getBlock() instanceof LecternBlock && (Boolean)state.getValue(LecternBlock.HAS_BOOK)
               );
               if (lectern == null) {
                  HageQa.result(s, "lectern_has_book", false, "no lectern with has_book=true within 64 blocks of the spawn");
               } else {
                  ItemStack book = level.getBlockEntity(lectern) instanceof LecternBlockEntity entity ? entity.getBook() : ItemStack.EMPTY;
                  HageQa.result(
                     s,
                     "lectern_has_book",
                     !book.isEmpty(),
                     "lectern at " + lectern.toShortString() + " holds " + (book.isEmpty() ? "nothing" : book.getItem())
                  );
               }

               player.setGameMode(GameType.SPECTATOR);
               return null;
            }
         )
      );
      script.action(
         "mob_paths",
         game,
         0.5F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel level = HageQa.hage(player);
               BlockPos at = player.blockPosition();
               SkeletonHorse trap = (SkeletonHorse)EntityTypes.SKELETON_HORSE.create(level, EntitySpawnReason.EVENT);
               trap.setTrap(true);
               trap.setPos(at.getX(), at.getY(), at.getZ());
               boolean added = level.addFreshEntity(trap);
               HageQa.result(s, "no_trap_horse", !added && level.getEntity(trap.getUUID()) == null, "trap skeleton horse addFreshEntity " + added);
               SkeletonHorse plain = (SkeletonHorse)EntityTypes.SKELETON_HORSE.spawn(level, at, EntitySpawnReason.COMMAND);
               HageQa.result(s, "plain_mob_spawns", plain != null && level.getEntity(plain.getUUID()) == plain, "plain skeleton horse " + plain);
               if (plain != null) {
                  plain.discard();
               }

               player.setGameMode(GameType.SURVIVAL);
               boolean rule = (Boolean)level.getGameRules().get(GameRules.RAIDS);
               boolean attribute = (Boolean)level.environmentAttributes().getValue(EnvironmentAttributes.CAN_START_RAID, at);
               Raid raid = level.getRaids().createOrExtendRaid(player, at);
               HageQa.result(
                  s,
                  "no_raid",
                  rule && !attribute && raid == null && level.getRaidAt(at) == null,
                  "raids rule " + rule + ", can_start_raid " + attribute + ", createOrExtendRaid -> " + raid
               );
               player.setGameMode(GameType.SPECTATOR);
               return null;
            }
         )
      );
      script.action("to_fields", game, 1.2F, (mc, s) -> HageQa.teleport(mc, FIELDS.x, FIELDS.y, FIELDS.z, 0.0F, 30.0F, GameType.SPECTATOR));
      script.waitFor("loaded_fields", game, 1.5F, 60.0F, HageQa.settled(FIELDS.x, FIELDS.z, 4));
      script.action(
         "drop_on_farmland",
         game,
         0.5F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel level = HageQa.hage(player);
               this.farmland = nearest(
                  level, player.blockPosition(), 40, 20, 20, (pos, state) -> state.getBlock() instanceof FarmlandBlock && clearAbove(level, pos, 5)
               );
               if (this.farmland == null) {
                  HageQa.result(s, "farmland_not_trampled", false, "no farmland with open air above within 40 blocks of " + FIELDS);
                  return null;
               } else {
                  player.setGameMode(GameType.SURVIVAL);
                  player.teleportTo(level, this.farmland.getX() + 0.5, this.farmland.getY() + 4, this.farmland.getZ() + 0.5, Set.of(), 0.0F, 30.0F, true);
                  return null;
               }
            }
         )
      );
      script.action(
         "farmland_check",
         game,
         3.5F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               if (this.farmland != null) {
                  ServerLevel level = HageQa.hage(player);
                  boolean landed = player.onGround() && player.getY() < this.farmland.getY() + 1.5;
                  boolean still = level.getBlockState(this.farmland).getBlock() instanceof FarmlandBlock;
                  HageQa.result(
                     s,
                     "farmland_not_trampled",
                     landed && still,
                     "fell from "
                        + (this.farmland.getY() + 4)
                        + " onto "
                        + this.farmland.toShortString()
                        + ": landed "
                        + landed
                        + " (y "
                        + String.format(Locale.ROOT, "%.2f", player.getY())
                        + "), block now "
                        + level.getBlockState(this.farmland)
                  );
               }

               player.setGameMode(GameType.SPECTATOR);
               return null;
            }
         )
      );
      script.action(
         "to_archive",
         game,
         3.7F,
         (mc, s) -> HageQa.teleport(mc, ARCHIVE.getX() + 0.5, ARCHIVE.getY() - 1, ARCHIVE.getZ() + 2.5, 180.0F, 0.0F, GameType.SPECTATOR)
      );
      script.waitFor("loaded_archive", game, 1.5F, 60.0F, HageQa.settled(ARCHIVE.getX() + 0.5, ARCHIVE.getZ() + 2.5, 4));
      script.action(
         "archive_protection",
         game,
         0.5F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel level = HageQa.hage(player);
               BlockState shelf = level.getBlockState(ARCHIVE);
               player.setGameMode(GameType.SURVIVAL);
               boolean broke = player.gameMode.destroyBlock(ARCHIVE);
               HageQa.result(
                  s,
                  "archive_shelf_protected",
                  shelf.getBlock() == CloverBlocks.BY_ID.get("archive_bindings").get() && !broke && level.getBlockState(ARCHIVE) == shelf,
                  shelf + " at " + ARCHIVE.toShortString() + ", destroyBlock returned " + broke
               );
               player.setGameMode(GameType.SPECTATOR);
               return null;
            }
         )
      );
      script.action("to_parlour", game, 0.7F, (mc, s) -> HageQa.teleport(mc, PARLOUR.x, PARLOUR.y, PARLOUR.z, 180.0F, 0.0F, GameType.SPECTATOR));
      script.waitFor("loaded_parlour", game, 1.5F, 60.0F, HageQa.settled(PARLOUR.x, PARLOUR.z, 4));
      script.action(
         "bookshelf",
         game,
         0.5F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel level = HageQa.hage(player);
               BlockPos shelf = nearest(
                  level,
                  player.blockPosition(),
                  4,
                  1,
                  3,
                  (pos, state) -> state.getBlock() instanceof ChiseledBookShelfBlock
                     && ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES.stream().anyMatch(state::getValue)
               );
               if (shelf == null) {
                  HageQa.result(s, "bookshelf_has_books", false, "no occupied chiseled bookshelf in the village parlour");
                  return null;
               } else {
                  BlockState shelfState = level.getBlockState(shelf);
                  StringBuilder slots = new StringBuilder();
                  ChiseledBookShelfBlockEntity shelfEntity = level.getBlockEntity(shelf) instanceof ChiseledBookShelfBlockEntity e ? e : null;
                  boolean match = shelfEntity != null;

                  for (int slot = 0; slot < ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES.size(); slot++) {
                     boolean occupied = (Boolean)shelfState.getValue((Property)ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES.get(slot));
                     ItemStack item = shelfEntity != null ? shelfEntity.getItem(slot) : ItemStack.EMPTY;
                     match &= occupied == !item.isEmpty();
                     slots.append(slot).append(occupied ? "=occupied:" : "=empty:").append(item.isEmpty() ? "-" : item.getItem().toString()).append(' ');
                  }

                  HageQa.result(s, "bookshelf_has_books", match, "shelf at " + shelf.toShortString() + " slots " + slots.toString().trim());
                  player.setGameMode(GameType.SURVIVAL);
                  int before = books(level, shelf);
                  Direction face = (Direction)level.getBlockState(shelf).getValue(ChiseledBookShelfBlock.FACING);
                  Direction side = face.getClockWise();
                  Vec3 centre = Vec3.atCenterOf(shelf).add(face.getStepX() * 0.5, 0.0, face.getStepZ() * 0.5);

                  for (double across : new double[]{-0.3333333333333333, 0.0, 0.3333333333333333}) {
                     for (double up : new double[]{0.25, -0.25}) {
                        Vec3 hit = centre.add(side.getStepX() * across, up, side.getStepZ() * across);
                        player.gameMode.useItemOn(player, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, shelf, false));
                     }
                  }

                  int after = books(level, shelf);
                  boolean taken = player.getInventory().contains(stack -> !stack.isEmpty());
                  HageQa.result(
                     s,
                     "bookshelf_keeps_books",
                     after == before && !taken,
                     "shelf at "
                        + shelf.toShortString()
                        + " facing "
                        + face
                        + ": "
                        + before
                        + " books -> "
                        + after
                        + " after 6 clicks, player holds books "
                        + taken
                  );
                  player.getInventory().clearContent();
                  return null;
               }
            }
         )
      );
      script.action("restore", game, 1.0F, (mc, s) -> HageQa.onServer(mc, player -> {
         ServerLevel back = player.level().getServer().getLevel(this.savedLevel);
         player.setGameMode(this.savedMode);
         return player.teleportTo(back, this.savedPos.x, this.savedPos.y, this.savedPos.z, Set.of(), 0.0F, 0.0F, true);
      }));
      script.done(game, 2.0F);
   }

   private static int books(ServerLevel level, BlockPos pos) {
      return level.getBlockEntity(pos) instanceof ChiseledBookShelfBlockEntity shelf
         ? (int)shelf.getItems().stream().filter(stack -> !stack.isEmpty()).count()
         : 0;
   }

   private static boolean clearAbove(ServerLevel level, BlockPos pos, int blocks) {
      for (int up = 1; up <= blocks; up++) {
         BlockPos above = pos.above(up);
         if (!level.getBlockState(above).getCollisionShape(level, above).isEmpty()) {
            return false;
         }
      }

      return true;
   }

   @Nullable
   private static BlockPos nearest(ServerLevel level, BlockPos from, int radius, int down, int up, BiPredicate<BlockPos, BlockState> match) {
      BlockPos best = null;
      double bestDistance = Double.MAX_VALUE;
      MutableBlockPos pos = new MutableBlockPos();

      for (int x = from.getX() - radius; x <= from.getX() + radius; x++) {
         for (int z = from.getZ() - radius; z <= from.getZ() + radius; z++) {
            if (level.getChunkSource().getChunkNow(x >> 4, z >> 4) != null) {
               for (int y = from.getY() - down; y <= from.getY() + up; y++) {
                  pos.set(x, y, z);
                  double distance = pos.distSqr(from);
                  if (distance < bestDistance && match.test(pos, level.getBlockState(pos))) {
                     best = pos.immutable();
                     bestDistance = distance;
                  }
               }
            }
         }
      }

      return best;
   }
}
