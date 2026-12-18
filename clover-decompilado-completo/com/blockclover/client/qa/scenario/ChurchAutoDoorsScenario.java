package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.door.CloverAutoDoors;
import com.blockclover.quest.people.TownResidentPerson;
import com.blockclover.registry.CloverWideDoorBlock;
import com.blockclover.worldgen.TownResidentsData;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.resources.ResourceKey;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class ChurchAutoDoorsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final BlockPos CHURCH = new BlockPos(68, 74, 37);
   private static final Direction CHURCH_FACING = Direction.WEST;
   private static final BlockPos BARN = new BlockPos(-197, 74, 61);
   private static final Direction BARN_FACING = Direction.WEST;
   private static final BlockPos TOWER_RIGHT = new BlockPos(206, 110, -202);
   private static final BlockPos TOWER_LEFT = new BlockPos(206, 110, -201);
   private ResourceKey<Level> savedDim = Level.OVERWORLD;
   private Vec3 savedPos = Vec3.ZERO;
   private GameType savedMode = GameType.CREATIVE;
   private boolean savedToggleSprint;
   private FakePlayer peer;
   private Entity guest;
   private TownResidentPerson resident;
   private volatile int sprintPhase;
   private volatile boolean sprintedIn;
   private volatile boolean sprintedOut;
   private volatile boolean bumpedIn;
   private volatile boolean bumpedOut;
   private volatile double openedAtDistIn = -1.0;
   private volatile double openedAtDistOut = -1.0;

   @Override
   public String description() {
      return "Church & Barn 3x2 wide automatic doors: walk/sprint in and out, whole-doorway range, manual hold, two players, NPCs walking through, and Grimoire Tower doors";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_loaded", ClientAudit.AnyScreen.class, 0.0F, 40.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.player != null && mc.player.isAlive() && mc.gui.screen() == null && mc.getSingleplayerServer() != null;
      });
      s.action("prepare_hage_church", GAME, 0.0F, (mc, a) -> {
         this.savedToggleSprint = (Boolean)mc.options.toggleSprint().get();
         mc.options.toggleSprint().set(false);
         HageQa.onServer(mc, p -> {
            this.savedDim = p.level().dimension();
            this.savedPos = p.position();
            this.savedMode = p.gameMode();
            ServerLevel hage = HageQa.hage(p);
            hage.getChunk(CHURCH.getX() >> 4, CHURCH.getZ() >> 4);
            p.setGameMode(GameType.SURVIVAL);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.removeAllEffects();
            p.getFoodData().setFoodLevel(20);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            forceWide(hage, CHURCH, CHURCH_FACING, 0, false);
            return tp(p, hage, 62.0, 73.0, 37.5, -90.0F);
         });
         NeoForge.EVENT_BUS.addListener(e -> this.onClientTick(mc));
      });
      s.waitFor("church_chunks_settled", GAME, 0.3F, 30.0F, HageQa.settled(62.0, 37.5, 4));
      s.waitForTicks("church_starts_closed", GAME, 0.0F, 40, 10.0F, mc -> wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 0);
      s.action("walk_up_outer_north_leaf", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> tp(p, HageQa.hage(p), 65.8, 73.0, 36.5, -90.0F)));
      s.waitForTicks("opens_from_outer_north_leaf", GAME, 0.0F, 20, 5.0F, mc -> wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 6);
      s.action("walk_inside_past_close_radius", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> tp(p, HageQa.hage(p), 74.5, 74.0625, 37.5, -90.0F)));
      s.waitForTicks("closes_after_entering", GAME, 0.0F, 60, 8.0F, mc -> wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 0);
      s.action(
         "walk_in_result",
         GAME,
         0.0F,
         (mc, a) -> HageQa.result(
            a,
            "church_walk_in_both_leaves_and_close",
            wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 0,
            "opened 6/6 from outer north leaf and closed 0/6 inside"
         )
      );
      s.action("walk_up_inside_south_leaf", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> tp(p, HageQa.hage(p), 71.1, 74.0625, 38.5, 90.0F)));
      s.waitForTicks("opens_from_inside_south_leaf", GAME, 0.0F, 20, 5.0F, mc -> wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 6);
      s.action("walk_outside_past_close_radius", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> tp(p, HageQa.hage(p), 62.0, 73.0, 37.5, -90.0F)));
      s.waitForTicks("closes_after_exiting", GAME, 0.0F, 60, 8.0F, mc -> wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 0);
      s.action(
         "walk_out_result",
         GAME,
         0.0F,
         (mc, a) -> HageQa.result(
            a,
            "church_walk_out_both_leaves_and_close",
            wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 0,
            "opened 6/6 from inside south leaf and closed 0/6 outside"
         )
      );
      s.action("reset_cost_warm", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverAutoDoors.resetCost();
         return null;
      }));
      s.action("start_sprint_in", GAME, 0.0F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            p.getFoodData().setFoodLevel(20);
            return tp(p, HageQa.hage(p), 62.0, 73.0, 37.5, -90.0F);
         });
         this.openedAtDistIn = -1.0;
         this.bumpedIn = false;
         this.sprintedIn = false;
         this.sprintPhase = 1;
      });
      s.waitForTicks("sprint_in_crosses_church", GAME, 0.0F, 120, 15.0F, mc -> mc.player != null && mc.player.getX() >= 74.0);
      s.action("stop_sprint_in", GAME, 0.0F, (mc, a) -> {
         this.sprintPhase = 0;
         releaseKeys(mc);
      });
      s.waitForTicks("sprint_in_door_closes", GAME, 0.0F, 60, 8.0F, mc -> wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 0);
      s.action(
         "sprint_in_result",
         GAME,
         0.0F,
         (mc, a) -> HageQa.result(
            a,
            "church_sprint_in_no_bump",
            this.sprintedIn && !this.bumpedIn && this.openedAtDistIn >= 1.8 && wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 0,
            String.format(Locale.ROOT, "sprinted=%s bumped=%s openedAt=%.2f blocks before centre", this.sprintedIn, this.bumpedIn, this.openedAtDistIn)
         )
      );
      s.action("start_sprint_out", GAME, 0.0F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            p.getFoodData().setFoodLevel(20);
            return tp(p, HageQa.hage(p), 74.5, 74.0625, 37.5, 90.0F);
         });
         this.openedAtDistOut = -1.0;
         this.bumpedOut = false;
         this.sprintedOut = false;
         this.sprintPhase = 2;
      });
      s.waitForTicks("sprint_out_crosses_church", GAME, 0.0F, 120, 15.0F, mc -> mc.player != null && mc.player.getX() <= 62.5);
      s.action("stop_sprint_out", GAME, 0.0F, (mc, a) -> {
         this.sprintPhase = 0;
         releaseKeys(mc);
      });
      s.waitForTicks("sprint_out_door_closes", GAME, 0.0F, 60, 8.0F, mc -> wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 0);
      s.action(
         "sprint_out_result",
         GAME,
         0.0F,
         (mc, a) -> HageQa.result(
            a,
            "church_sprint_out_no_bump",
            this.sprintedOut && !this.bumpedOut && this.openedAtDistOut >= 1.8 && wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 0,
            String.format(Locale.ROOT, "sprinted=%s bumped=%s openedAt=%.2f blocks before centre", this.sprintedOut, this.bumpedOut, this.openedAtDistOut)
         )
      );
      s.action("manual_walk_up", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> tp(p, HageQa.hage(p), 66.2, 74.0, 37.5, -90.0F)));
      s.waitForTicks("manual_opened", GAME, 0.0F, 20, 5.0F, mc -> wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 6);
      s.action("manual_close_outer_top_section", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> useBlock(p, new BlockPos(68, 75, 38), Direction.WEST)));
      s.action(
         "manual_stays_shut",
         GAME,
         1.0F,
         (mc, a) -> HageQa.result(
            a, "church_manual_close_holds_in_range", wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 0, "0/6 open for 1 s after closing outer section by hand"
         )
      );
      s.action("manual_leave", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> tp(p, HageQa.hage(p), 61.0, 73.0, 37.5, -90.0F)));
      s.action("manual_return", GAME, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> tp(p, HageQa.hage(p), 66.2, 74.0, 37.5, -90.0F)));
      s.waitForTicks("manual_reopens", GAME, 0.0F, 20, 5.0F, mc -> wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 6);
      s.action("manual_clear_away", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> tp(p, HageQa.hage(p), 61.0, 73.0, 37.5, -90.0F)));
      s.waitForTicks("manual_closed_again", GAME, 0.0F, 60, 8.0F, mc -> wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 0);
      s.action("two_players_join", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         this.peer = new FakePlayer(hage, new GameProfile(UUID.randomUUID(), "ChurchPeer"));
         this.peer.snapTo(65.5, 73.0, 36.5, -90.0F, 0.0F);
         this.peer.setOnGround(true);
         p.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(this.peer)));
         hage.addNewPlayer(this.peer);
         return tp(p, hage, 66.2, 74.0, 37.5, -90.0F);
      }));
      s.waitForTicks("two_players_opened", GAME, 0.0F, 20, 5.0F, mc -> wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 6);
      s.action("first_player_walks_deep_inside", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> tp(p, HageQa.hage(p), 75.0, 74.0625, 37.5, -90.0F)));
      s.action(
         "peer_keeps_church_open",
         GAME,
         1.5F,
         (mc, a) -> {
            HageQa.result(
               a,
               "church_two_players_keep_open",
               wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 6,
               "peer 3.0 blocks outside north leaf held 6/6 open for 1.5 s"
            );
            HageQa.onServer(mc, p -> {
               ServerLevel hage = HageQa.hage(p);
               hage.removePlayerImmediately(this.peer, RemovalReason.UNLOADED_WITH_PLAYER);
               p.connection.send(new ClientboundPlayerInfoRemovePacket(List.of(this.peer.getUUID())));
               this.peer = null;
               return null;
            });
         }
      );
      s.waitForTicks("two_players_closes_when_both_gone", GAME, 0.0F, 60, 8.0F, mc -> wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 0);
      s.action("open_for_npc_doorway_check", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> tp(p, HageQa.hage(p), 66.2, 74.0, 37.5, -90.0F)));
      s.waitForTicks("npc_doorway_opened", GAME, 0.0F, 20, 5.0F, mc -> wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 6);
      s.action("place_npc_in_outer_leaf_and_leave", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         Mob villager = (Mob)EntityTypes.VILLAGER.create(hage, EntitySpawnReason.COMMAND);
         villager.setNoAi(true);
         villager.snapTo(68.5, 74.0, 36.5, 0.0F, 0.0F);
         hage.addFreshEntity(villager);
         this.guest = villager;
         return tp(p, hage, 60.0, 73.0, 37.5, -90.0F);
      }));
      s.action(
         "npc_in_outer_leaf_keeps_open",
         GAME,
         1.5F,
         (mc, a) -> {
            HageQa.result(
               a,
               "church_never_closes_on_npc_in_outer_column",
               wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 6,
               "villager in outer north leaf (68,74,36) kept 6/6 open"
            );
            HageQa.onServer(mc, p -> {
               if (this.guest != null) {
                  this.guest.discard();
                  this.guest = null;
               }

               return null;
            });
         }
      );
      s.waitForTicks("closes_once_npc_leaves_doorway", GAME, 0.0F, 40, 6.0F, mc -> wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 0);
      boolean[] residentSawOpen = new boolean[]{false};
      s.action(
         "spawn_resident_walking_through_church",
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel hage = HageQa.hage(p);
               tp(p, hage, 59.0, 73.0, 37.5, -90.0F);
               TownResidentsData.Route route = new TownResidentsData.Route(
                  "qa_church_walk",
                  "pingpong",
                  List.of("commoner"),
                  List.of("day"),
                  0.55,
                  List.of(new TownResidentsData.Stop(new BlockPos(67, 74, 37), 0, -90), new TownResidentsData.Stop(new BlockPos(73, 74, 37), 200, -90))
               );
               this.resident = TownResidentPerson.spawnDirect(hage, "hage", "qa_church_walk", route, new Vec3(67.2, 74.0, 37.5), -90.0F, "commoner");
               return this.resident != null;
            }
         )
      );
      s.waitForTicks("resident_crosses_closed_church_door", GAME, 0.0F, 140, 15.0F, mc -> {
         if (wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 6) {
            residentSawOpen[0] = true;
         }

         return server(mc, p -> this.resident != null && !this.resident.isRemoved() && this.resident.getX() >= 71.5);
      });
      s.waitForTicks("resident_closes_church_behind", GAME, 0.0F, 80, 10.0F, mc -> wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 0);
      s.action(
         "resident_walk_through_result",
         GAME,
         0.0F,
         (mc, a) -> {
            boolean crossed = server(mc, p -> this.resident != null && !this.resident.isRemoved() && this.resident.getX() >= 71.5);
            HageQa.result(
               a,
               "npc_resident_walks_through_church_and_closes",
               residentSawOpen[0] && crossed && wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 0,
               "sawOpen=" + residentSawOpen[0] + " crossed=" + crossed + " closedAfter=" + (wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 0)
            );
            HageQa.onServer(mc, p -> {
               if (this.resident != null) {
                  this.resident.discard();
                  this.resident = null;
               }

               return null;
            });
         }
      );
      s.action(
         "spawn_resident_handover",
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel hage = HageQa.hage(p);
               tp(p, hage, 65.2, 73.0, 37.5, -90.0F);
               TownResidentsData.Route route = new TownResidentsData.Route(
                  "qa_church_handover",
                  "pingpong",
                  List.of("commoner"),
                  List.of("day"),
                  0.55,
                  List.of(new TownResidentsData.Stop(new BlockPos(67, 74, 37), 0, -90), new TownResidentsData.Stop(new BlockPos(74, 74, 37), 200, -90))
               );
               this.resident = TownResidentPerson.spawnDirect(hage, "hage", "qa_church_handover", route, new Vec3(67.2, 74.0, 37.5), -90.0F, "commoner");
               return this.resident != null;
            }
         )
      );
      s.waitForTicks(
         "handover_resident_crossed",
         GAME,
         0.0F,
         140,
         15.0F,
         mc -> server(mc, p -> this.resident != null && !this.resident.isRemoved() && this.resident.getX() >= 72.0)
            && wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 6
      );
      s.action(
         "handover_holds_open_for_player",
         GAME,
         2.0F,
         (mc, a) -> {
            boolean stillOpen = wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 6;
            boolean tracked = server(mc, p -> CloverAutoDoors.tracked(HageQa.hage(p), CHURCH));
            HageQa.result(
               a, "npc_resident_handover_keeps_church_open", stillOpen && tracked, "open=" + stillOpen + " trackedByAutoDoors=" + tracked + " after 2.0 s"
            );
            HageQa.onServer(mc, p -> {
               if (this.resident != null) {
                  this.resident.discard();
                  this.resident = null;
               }

               return tp(p, HageQa.hage(p), 59.0, 73.0, 37.5, -90.0F);
            });
         }
      );
      s.waitForTicks("handover_closes_after_player_leaves", GAME, 0.0F, 60, 8.0F, mc -> wideOpenCount(mc, CHURCH, CHURCH_FACING, 0) == 0);
      s.action("visit_hage_barn_wide_door", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         hage.getChunk(BARN.getX() >> 4, BARN.getZ() >> 4);
         forceWide(hage, BARN, BARN_FACING, 6, false);
         int gy = hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, -203, 61);
         return tp(p, hage, -203.0, gy, 61.5, -90.0F);
      }));
      s.waitFor("barn_chunks_settled", GAME, 0.3F, 30.0F, HageQa.settled(-203.0, 61.5, 4));
      s.waitForTicks("barn_starts_closed", GAME, 0.0F, 30, 8.0F, mc -> wideOpenCount(mc, BARN, BARN_FACING, 6) == 0);
      s.action("walk_up_barn_wide_door", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         int gy = hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, -199, 62);
         return tp(p, hage, -199.2, gy, 62.5, -90.0F);
      }));
      s.waitForTicks("barn_wide_door_opens", GAME, 0.0F, 20, 5.0F, mc -> wideOpenCount(mc, BARN, BARN_FACING, 6) == 6);
      s.action("leave_barn_wide_door", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         int gy = hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, -203, 61);
         return tp(p, hage, -203.0, gy, 61.5, -90.0F);
      }));
      s.waitForTicks("barn_wide_door_closes", GAME, 0.0F, 60, 8.0F, mc -> wideOpenCount(mc, BARN, BARN_FACING, 6) == 0);
      s.action(
         "barn_result",
         GAME,
         0.0F,
         (mc, a) -> HageQa.result(
            a, "barn_carriage_wide_door_auto_opens_and_closes", wideOpenCount(mc, BARN, BARN_FACING, 6) == 0, "opened 6/6 style-1 sections and closed 0/6"
         )
      );
      s.action("visit_grimoire_tower_doors", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         hage.getChunk(TOWER_RIGHT.getX() >> 4, TOWER_RIGHT.getZ() >> 4);
         return tp(p, hage, 201.5, 110.0, -201.0, -90.0F);
      }));
      s.waitFor("tower_chunks_settled", GAME, 0.3F, 30.0F, HageQa.settled(201.5, -201.0, 4));
      s.action("walk_up_tower_double_door", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> tp(p, HageQa.hage(p), 205.2, 110.0, -201.0, -90.0F)));
      s.waitForTicks("tower_double_opens", GAME, 0.0F, 20, 5.0F, mc -> doorOpen(mc, TOWER_RIGHT) && doorOpen(mc, TOWER_LEFT));
      s.action("leave_tower_double_door", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> tp(p, HageQa.hage(p), 201.5, 110.0, -201.0, -90.0F)));
      s.waitForTicks("tower_double_closes", GAME, 0.0F, 60, 8.0F, mc -> !doorOpen(mc, TOWER_RIGHT) && !doorOpen(mc, TOWER_LEFT));
      s.action(
         "tower_result",
         GAME,
         0.0F,
         (mc, a) -> HageQa.result(
            a,
            "grimoire_tower_double_door_auto_opens_and_closes",
            !doorOpen(mc, TOWER_RIGHT) && !doorOpen(mc, TOWER_LEFT),
            "both dark_oak_door leaves opened and closed together"
         )
      );
      s.action("cost_and_restore", GAME, 0.0F, (mc, a) -> {
         this.sprintPhase = 0;
         releaseKeys(mc);
         mc.options.toggleSprint().set(this.savedToggleSprint);
         double ns = CloverAutoDoors.costPerPlayerTickNanos();
         HageQa.result(a, "church_auto_doors_cost_per_player_tick", ns < 20000.0, CloverAutoDoors.costReport());
         HageQa.onServer(mc, p -> {
            ServerLevel hage = HageQa.hage(p);
            if (this.peer != null) {
               hage.removePlayerImmediately(this.peer, RemovalReason.UNLOADED_WITH_PLAYER);
               p.connection.send(new ClientboundPlayerInfoRemovePacket(List.of(this.peer.getUUID())));
               this.peer = null;
            }

            if (this.guest != null) {
               this.guest.discard();
               this.guest = null;
            }

            if (this.resident != null) {
               this.resident.discard();
               this.resident = null;
            }

            ServerLevel back = p.level().getServer().getLevel(this.savedDim);
            p.setGameMode(this.savedMode);
            return p.teleportTo(back, this.savedPos.x, this.savedPos.y, this.savedPos.z, Set.of(), 0.0F, 0.0F, true);
         });
      });
      s.done(GAME, 0.5F);
   }

   private void onClientTick(Minecraft mc) {
      int phase = this.sprintPhase;
      if (phase != 0 && mc.player != null && mc.level != null) {
         float yaw = phase == 1 ? -90.0F : 90.0F;
         mc.player.setYRot(yaw);
         mc.player.setXRot(0.0F);
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
         double x = mc.player.getX();
         double distToDoor = Math.abs(x - (CHURCH.getX() + 0.5));
         boolean clientOpen = wideOpenCountLocal(mc.level, CHURCH, CHURCH_FACING, 0) == 6;
         if (phase == 1) {
            if (mc.player.isSprinting()) {
               this.sprintedIn = true;
            }

            if (clientOpen && this.openedAtDistIn < 0.0 && x < CHURCH.getX() + 0.5) {
               this.openedAtDistIn = distToDoor;
            }

            if (mc.player.horizontalCollision && x >= 67.2 && x <= 69.8) {
               this.bumpedIn = true;
            }
         } else if (phase == 2) {
            if (mc.player.isSprinting()) {
               this.sprintedOut = true;
            }

            if (clientOpen && this.openedAtDistOut < 0.0 && x > CHURCH.getX() + 0.5) {
               this.openedAtDistOut = distToDoor;
            }

            if (mc.player.horizontalCollision && x >= 67.2 && x <= 69.8) {
               this.bumpedOut = true;
            }
         }
      }
   }

   private static void releaseKeys(Minecraft mc) {
      mc.options.keyUp.setDown(false);
      mc.options.keySprint.setDown(false);
   }

   private static boolean tp(ServerPlayer p, ServerLevel level, double x, double y, double z, float yaw) {
      return p.teleportTo(level, x, y, z, Set.of(), yaw, 0.0F, true);
   }

   private static boolean useBlock(ServerPlayer p, BlockPos pos, Direction face) {
      BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false);
      return p.gameMode.useItemOn(p, p.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit).consumesAction();
   }

   private static void forceWide(ServerLevel level, BlockPos midBot, Direction facing, int styleBase, boolean open) {
      BlockState state = level.getBlockState(midBot);
      if (state.getBlock() instanceof CloverWideDoorBlock wide) {
         wide.setOpen(null, level, state, midBot, open);
      }
   }

   private static int wideOpenCount(Minecraft mc, BlockPos midBot, Direction facing, int styleBase) {
      return server(mc, p -> wideOpenCountLocal(HageQa.hage(p), midBot, facing, styleBase));
   }

   private static int wideOpenCountLocal(Level level, BlockPos midBot, Direction facing, int styleBase) {
      Direction leftDir = facing.getClockWise();
      int open = 0;

      for (int r = 0; r <= 1; r++) {
         for (int c = 0; c <= 2; c++) {
            BlockPos cell = midBot.above(r).relative(leftDir, 1 - c);
            BlockState st = level.getBlockState(cell);
            if (st.getBlock() instanceof CloverWideDoorBlock wide
               && st.getValue(HorizontalDirectionalBlock.FACING) == facing
               && (Integer)st.getValue(wide.sectionProperty()) == styleBase + r * 3 + c
               && (Boolean)st.getValue(CloverWideDoorBlock.OPEN)) {
               open++;
            }
         }
      }

      return open;
   }

   private static boolean doorOpen(Minecraft mc, BlockPos pos) {
      return server(mc, p -> {
         BlockState st = HageQa.hage(p).getBlockState(pos);
         return st.getBlock() instanceof DoorBlock && (Boolean)st.getValue(DoorBlock.OPEN);
      });
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
