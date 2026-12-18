package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.door.CloverAutoDoors;
import com.mojang.authlib.GameProfile;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class AutoDoorsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int X0 = 520;
   private static final int Z0 = 520;
   private final Map<BlockPos, BlockState> original = new LinkedHashMap<>();
   private BlockPos single;
   private BlockPos left;
   private BlockPos right;
   private BlockPos iron;
   private BlockPos locked;
   private int y;
   private Vec3 home;
   private GameType mode;
   private double borderX;
   private double borderZ;
   private double borderSize;
   private FakePlayer peer;
   private Entity guest;
   private long leftAt;

   @Override
   public String description() {
      return "Automatic doors: open near, close after the delay, no flapping, double/iron/locked doors, manual hold, doorway, two players";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_loaded", ClientAudit.AnyScreen.class, 0.0F, 40.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.player != null && mc.player.isAlive() && mc.gui.screen() == null && mc.getSingleplayerServer() != null;
      });
      s.action("build_door_row", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         ServerLevel flat = p.level().getServer().overworld();
         this.home = p.position();
         this.mode = p.gameMode();
         flat.getChunk(32, 32);
         this.y = flat.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, 520, 520);

         for (BlockPos at : BlockPos.betweenClosed(515, this.y - 1, 514, 550, this.y + 3, 526)) {
            BlockPos pos = at.immutable();
            this.original.put(pos, flat.getBlockState(pos));
            flat.setBlock(pos, (pos.getY() < this.y ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
         }

         this.single = new BlockPos(520, this.y, 520);
         this.right = new BlockPos(528, this.y, 520);
         this.left = this.right.east();
         this.iron = new BlockPos(536, this.y, 520);
         this.locked = new BlockPos(544, this.y, 520);
         door(flat, this.single, Blocks.OAK_DOOR, DoorHingeSide.LEFT);
         door(flat, this.right, Blocks.SPRUCE_DOOR, DoorHingeSide.RIGHT);
         door(flat, this.left, Blocks.SPRUCE_DOOR, DoorHingeSide.LEFT);
         door(flat, this.iron, Blocks.IRON_DOOR, DoorHingeSide.LEFT);
         door(flat, this.locked, Blocks.OAK_DOOR, DoorHingeSide.LEFT);
         p.setGameMode(GameType.SURVIVAL);
         return this.at(p, this.single, 6.0);
      }));
      s.waitForTicks("settled_far_away", GAME, 0.3F, 40, 10.0F, mc -> !open(mc, this.single));
      s.action("walk_up", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> this.at(p, this.single, 1.2)));
      s.waitForTicks("opens_near", GAME, 0.0F, 20, 5.0F, mc -> open(mc, this.single));
      s.action("walk_away", GAME, 0.3F, (mc, a) -> this.leftAt = HageQa.onServer(mc, p -> {
         this.at(p, this.single, 4.0);
         return p.level().getGameTime();
      }));
      s.waitForTicks("closes_after_delay", GAME, 0.0F, 60, 8.0F, mc -> !open(mc, this.single));
      s.action("delay_measured", GAME, 0.0F, (mc, a) -> {
         long took = server(mc, p -> p.level().getGameTime()) - this.leftAt;
         HageQa.result(a, "close_delay", took >= 15L && took <= 21L, took + " ticks after leaving (delay 15)");
      });
      s.action("hover_open", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> this.at(p, this.single, 1.2)));
      s.waitForTicks("hover_opened", GAME, 0.0F, 20, 5.0F, mc -> open(mc, this.single));
      int[] tick = new int[]{0};
      int[] flips = new int[]{0};
      boolean[] was = new boolean[]{true};
      s.waitForTicks("hover_edge_no_flap", GAME, 0.0F, 200, 15.0F, mc -> {
         int t = (int)(tick[0]++);
         server(mc, p -> this.at(p, this.single, t / 6 % 2 == 0 ? 2.6 : 3.4));
         boolean now = open(mc, this.single);
         if (now != was[0]) {
            flips[0]++;
         }

         was[0] = now;
         return t >= 80;
      });
      s.action(
         "hover_result",
         GAME,
         0.0F,
         (mc, a) -> HageQa.result(
            a, "hover_no_flap", flips[0] == 0 && open(mc, this.single), flips[0] + " state changes over 80 ticks hovering 2.6-3.4 blocks out"
         )
      );
      s.action("leave_hover", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> this.at(p, this.single, 5.0)));
      s.waitForTicks("hover_closed", GAME, 0.0F, 60, 8.0F, mc -> !open(mc, this.single));
      s.action("reset_cost_warm", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverAutoDoors.resetCost();
         return null;
      }));
      s.action(
         "walk_up_double",
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(mc, p -> p.teleportTo(p.level(), this.right.getX() - 0.3, this.y, this.right.getZ() + 1.5, Set.of(), 180.0F, 0.0F, true))
      );
      s.waitForTicks("double_opens_together", GAME, 0.0F, 20, 5.0F, mc -> open(mc, this.right) && open(mc, this.left));
      s.action("leave_double", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> this.at(p, this.right, 5.0)));
      s.waitForTicks("double_closes", GAME, 0.0F, 60, 8.0F, mc -> !open(mc, this.right) || !open(mc, this.left));
      s.action(
         "double_closed_together",
         GAME,
         0.0F,
         (mc, a) -> HageQa.result(
            a, "double_closed_together", !open(mc, this.right) && !open(mc, this.left), "right " + open(mc, this.right) + ", left " + open(mc, this.left)
         )
      );
      s.action("left_leaf_open_by_someone", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         ServerLevel flat = p.level().getServer().overworld();
         BlockState state = flat.getBlockState(this.left);
         ((DoorBlock)state.getBlock()).setOpen(null, flat, state, this.left, true);
         return p.teleportTo(flat, this.right.getX() - 0.3, this.y, this.right.getZ() + 1.5, Set.of(), 180.0F, 0.0F, true);
      }));
      s.waitForTicks("right_leaf_opens", GAME, 0.0F, 20, 5.0F, mc -> open(mc, this.right));
      s.action("leave_half_open_double", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> this.at(p, this.right, 5.0)));
      s.waitForTicks("right_leaf_closes", GAME, 0.0F, 60, 8.0F, mc -> !open(mc, this.right));
      s.action("foreign_leaf_result", GAME, 0.5F, (mc, a) -> {
         HageQa.result(a, "foreign_open_leaf_not_closed", open(mc, this.left), "left leaf opened by someone else stays open");
         HageQa.onServer(mc, p -> {
            ServerLevel flat = p.level().getServer().overworld();
            BlockState state = flat.getBlockState(this.left);
            ((DoorBlock)state.getBlock()).setOpen(null, flat, state, this.left, false);
            return null;
         });
      });
      s.action("zombie_beside_double", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.guest = spawn(p, (Mob)EntityTypes.ZOMBIE.create(p.level(), EntitySpawnReason.COMMAND), this.right, 1.0);
         return null;
      }));
      s.action("zombie_result", GAME, 1.2F, (mc, a) -> {
         HageQa.result(a, "hostile_mob_does_not_open", !open(mc, this.right) && !open(mc, this.left), "zombie 1 block out");
         HageQa.onServer(mc, p -> {
            this.guest.discard();
            return null;
         });
      });
      s.action("walk_up_iron", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> this.at(p, this.iron, 1.0)));
      s.action("iron_result", GAME, 1.0F, (mc, a) -> HageQa.result(a, "iron_door_stays_shut", !open(mc, this.iron), "1 block out, 1 s"));
      s.action("lock_door_outside_border", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         WorldBorder border = p.level().getWorldBorder();
         this.borderX = border.getCenterX();
         this.borderZ = border.getCenterZ();
         this.borderSize = border.getSize();
         border.setCenter(this.locked.getX() - 500, 520.0);
         border.setSize(1000.0);
         return p.teleportTo(p.level(), this.locked.getX() - 0.5, this.y, 521.2, Set.of(), 180.0F, 0.0F, true);
      }));
      s.action("locked_result", GAME, 1.0F, (mc, a) -> {
         HageQa.result(a, "locked_door_stays_shut", !open(mc, this.locked), "player cannot use it by hand (outside the border)");
         HageQa.onServer(mc, p -> {
            WorldBorder border = p.level().getWorldBorder();
            border.setCenter(this.borderX, this.borderZ);
            border.setSize(this.borderSize);
            return this.at(p, this.single, 6.0);
         });
      });
      s.action("manual_walk_up", GAME, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> this.at(p, this.single, 1.2)));
      s.waitForTicks("manual_auto_opened", GAME, 0.0F, 20, 5.0F, mc -> open(mc, this.single));
      s.action("close_by_hand", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> use(p, this.single)));
      s.action(
         "closed_by_hand_stays",
         GAME,
         1.0F,
         (mc, a) -> HageQa.result(a, "closed_by_hand_stays_shut_in_range", !open(mc, this.single), "1 s standing 1.2 blocks out")
      );
      s.action("leave_and_return", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> this.at(p, this.single, 5.0)));
      s.action("come_back", GAME, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> this.at(p, this.single, 1.2)));
      s.waitForTicks("reopens_on_return", GAME, 0.0F, 20, 5.0F, mc -> open(mc, this.single));
      s.action("leave_again", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> this.at(p, this.single, 5.0)));
      s.waitForTicks("closed_again", GAME, 0.0F, 60, 8.0F, mc -> !open(mc, this.single));
      s.action("open_by_hand_from_afar", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.at(p, this.single, 2.5);
         return use(p, this.single);
      }));
      s.action("walk_off_after_manual_open", GAME, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> this.at(p, this.single, 5.0)));
      s.action("manual_open_result", GAME, 1.5F, (mc, a) -> {
         HageQa.result(a, "opened_by_hand_not_auto_closed", open(mc, this.single), "1.5 s after walking off");
         HageQa.onServer(mc, p -> use(p, this.single));
      });
      s.action("open_for_doorway", GAME, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> this.at(p, this.single, 1.2)));
      s.waitForTicks("doorway_opened", GAME, 0.0F, 20, 5.0F, mc -> open(mc, this.single));
      s.action("villager_in_doorway", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.guest = spawn(p, (Mob)EntityTypes.VILLAGER.create(p.level(), EntitySpawnReason.COMMAND), this.single, 0.0);
         return this.at(p, this.single, 5.0);
      }));
      s.action("doorway_result", GAME, 1.5F, (mc, a) -> {
         HageQa.result(a, "not_closed_on_entity_in_doorway", open(mc, this.single), "villager in the doorway 1.5 s");
         HageQa.onServer(mc, p -> {
            this.guest.discard();
            return null;
         });
      });
      s.waitForTicks("closes_once_doorway_clear", GAME, 0.0F, 30, 5.0F, mc -> !open(mc, this.single));
      s.action("peer_joins", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.peer = new FakePlayer(p.level(), new GameProfile(UUID.randomUUID(), "DoorPeer"));
         this.peer.snapTo(this.single.getX() + 0.5, this.y, this.single.getZ() + 2.5, 180.0F, 0.0F);
         this.peer.setOnGround(true);
         p.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(this.peer)));
         p.level().addNewPlayer(this.peer);
         return this.at(p, this.single, 1.2);
      }));
      s.waitForTicks("opened_for_two", GAME, 0.0F, 20, 5.0F, mc -> open(mc, this.single));
      s.action("first_player_leaves", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> this.at(p, this.single, 6.0)));
      s.action("peer_keeps_it_open", GAME, 1.5F, (mc, a) -> {
         HageQa.result(a, "other_player_keeps_door_open", open(mc, this.single), "peer 2 blocks out, 1.5 s");
         HageQa.onServer(mc, p -> {
            p.level().removePlayerImmediately(this.peer, RemovalReason.UNLOADED_WITH_PLAYER);
            p.connection.send(new ClientboundPlayerInfoRemovePacket(List.of(this.peer.getUUID())));
            return null;
         });
      });
      s.waitForTicks("closes_when_both_gone", GAME, 0.0F, 40, 6.0F, mc -> !open(mc, this.single));
      s.action("cost_and_restore", GAME, 0.0F, (mc, a) -> {
         double ns = CloverAutoDoors.costPerPlayerTickNanos();
         HageQa.result(a, "cost_per_player_tick", ns < 20000.0, CloverAutoDoors.costReport());
         HageQa.onServer(mc, p -> {
            ServerLevel flat = p.level().getServer().overworld();
            this.original.forEach((pos, state) -> flat.setBlock(pos, state, 2));
            p.setGameMode(this.mode);
            return p.teleportTo(flat, this.home.x, this.home.y, this.home.z, Set.of(), 0.0F, 0.0F, true);
         });
      });
      s.done(GAME, 0.5F);
   }

   private boolean at(ServerPlayer p, BlockPos door, double distance) {
      return p.teleportTo(p.level().getServer().overworld(), door.getX() + 0.5, this.y, door.getZ() + 0.5 + distance, Set.of(), 180.0F, 0.0F, true);
   }

   private static boolean use(ServerPlayer p, BlockPos door) {
      BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(door), Direction.SOUTH, door, false);
      return p.gameMode.useItemOn(p, p.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit).consumesAction();
   }

   private static Entity spawn(ServerPlayer p, Mob mob, BlockPos door, double south) {
      mob.setNoAi(true);
      mob.snapTo(door.getX() + 0.5, door.getY(), door.getZ() + 0.5 + south, 0.0F, 0.0F);
      p.level().addFreshEntity(mob);
      return mob;
   }

   private static boolean open(Minecraft mc, BlockPos pos) {
      return server(mc, p -> {
         BlockState state = p.level().getServer().overworld().getBlockState(pos);
         return state.getBlock() instanceof DoorBlock && (Boolean)state.getValue(DoorBlock.OPEN);
      });
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static void door(ServerLevel level, BlockPos pos, Block type, DoorHingeSide hinge) {
      BlockState state = (BlockState)((BlockState)type.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH)).setValue(DoorBlock.HINGE, hinge);
      level.setBlock(pos, (BlockState)state.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), 2);
      level.setBlock(pos.above(), (BlockState)state.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);
   }
}
