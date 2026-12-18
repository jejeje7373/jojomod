package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.door.CloverAutoDoors;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverBlocks;
import com.blockclover.registry.CloverWideDoorBlock;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.settings.KeyModifier;

public final class DoorUseScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private BlockPos doorPos;
   private BlockPos secondPos;
   private Vec3 near;
   private static final int REBOUND = 327;
   private final Map<BlockPos, BlockState> original = new LinkedHashMap<>();
   private ServerLevel home;
   private Vec3 homePosition;
   private float homeYaw;
   private float homePitch;
   private GameType homeMode;
   private CloverPlayerGrimoire oldBooks;
   private ItemStack mainHand;
   private ItemStack offHand;
   private CameraType camera;
   private Key useKey;
   private KeyModifier useModifier;
   private boolean battle;
   private int traderId = -1;
   private BlockHitResult previouslyVisible;

   @Override
   public String description() {
      return "Physical door Use from the eye and shoulder, remapped keys, battle input, competing targets and server validation";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_loaded", ANY, 0.0F, 40.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         if (mc.player != null && mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }

         return mc.player != null && mc.player.isAlive() && mc.gui.screen() == null && mc.getSingleplayerServer() != null;
      });
      s.action("prepare_flat_world_doors", ANY, 0.0F, (mc, audit) -> {
         CloverAutoDoors.qaSuspended = true;
         this.useKey = mc.options.keyUse.getKey();
         this.useModifier = mc.options.keyUse.getKeyModifier();
         this.camera = mc.options.getCameraType();
         this.battle = BattleMode.on();
         if (this.battle) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         bind(mc, Type.MOUSE.getOrCreate(1));
         HageQa.onServer(mc, p -> {
            this.home = p.level();
            this.homePosition = p.position();
            this.homeYaw = p.getYRot();
            this.homePitch = p.getXRot();
            this.homeMode = p.gameMode();
            this.oldBooks = CloverPlayerGrimoire.of(p);
            this.mainHand = p.getMainHandItem().copy();
            this.offHand = p.getOffhandItem().copy();
            ServerLevel flat = p.level().getServer().overworld();
            flat.getChunk(2, 2);
            int y = flat.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, 44, 43);
            this.doorPos = new BlockPos(44, y, 43);
            if (y > flat.getMinY() && !flat.getBlockState(this.doorPos.below()).isAir()) {
               this.secondPos = this.doorPos.east();
               this.near = new Vec3(this.doorPos.getX() + 0.5, y, this.doorPos.getZ() - 0.67);
               audit.log("CloverQaFlat terrain y=" + y + " door=" + this.doorPos.toShortString());

               for (BlockPos at : BlockPos.betweenClosed(this.doorPos.offset(-4, -1, -8), this.doorPos.offset(4, 3, 2))) {
                  BlockPos pos = at.immutable();
                  this.original.put(pos, flat.getBlockState(pos));
                  flat.setBlock(pos, pos.getY() < this.doorPos.getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
               }

               door(flat, this.doorPos, Blocks.OAK_DOOR, false);
               door(flat, this.secondPos, Blocks.BIRCH_DOOR, false);
               p.setGameMode(GameType.SURVIVAL);
               p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
               p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
               p.teleportTo(flat, this.near.x, this.near.y, this.near.z, Set.of(), 0.0F, -35.0F, true);
               return null;
            } else {
               throw new IllegalStateException("Loaded QA terrain has no floor below " + this.doorPos);
            }
         });
         CloverClientConfig.previewFraming(CloverClientConfig.savedFraming());
         mc.options.setCameraType(CameraType.FIRST_PERSON);
      });
      s.waitFor(
         "survival_eye_camera_fixture",
         ANY,
         0.4F,
         10.0F,
         mc -> mc.gui.screen() == null
            && this.atNear(mc)
            && mc.options.getCameraType().isFirstPerson()
            && !CloverShoulderAim.active(mc.player)
            && mc.gameRenderer.mainCamera().position().distanceTo(mc.player.getEyePosition()) < 0.1
            && mc.level.getBlockState(this.doorPos).is(Blocks.OAK_DOOR)
      );
      this.click(s, "eye_near_missed_leaf", DoorUseScenario.Aim.MISS, true, false, false);
      this.click(s, "eye_direct_lower", DoorUseScenario.Aim.LOWER, false, false, false);
      this.click(s, "eye_direct_upper", DoorUseScenario.Aim.UPPER, true, false, false);
      this.click(s, "eye_second_door", DoorUseScenario.Aim.SECOND, true, true, false);
      s.action("place_talking_npc_beside_door", ANY, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         WanderingTrader trader = (WanderingTrader)EntityTypes.WANDERING_TRADER.create(p.level(), EntitySpawnReason.COMMAND);
         if (trader == null) {
            throw new IllegalStateException("Could not create trader");
         } else {
            trader.setNoAi(true);
            trader.snapTo(this.near.x - 0.77, this.near.y, this.near.z + 0.64, 0.0F, 0.0F);
            p.level().addFreshEntity(trader);
            this.traderId = trader.getId();
            return null;
         }
      }));
      this.click(s, "direct_npc_takes_use", DoorUseScenario.Aim.TRADER, true, true, false);
      s.action("close_trade_and_reset_doors", ANY, 0.0F, (mc, audit) -> {
         if (mc.gui.screen() instanceof MerchantScreen screen) {
            screen.onClose();
         }

         HageQa.onServer(mc, p -> {
            Entity trader = p.level().getEntity(this.traderId);
            if (trader != null) {
               trader.discard();
            }

            door(p.level(), this.doorPos, Blocks.OAK_DOOR, false);
            door(p.level(), this.secondPos, Blocks.BIRCH_DOOR, false);
            return null;
         });
         CloverClientConfig.clearFramingPreview();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
      s.waitFor(
         "gameplay_shoulder_camera_active",
         ANY,
         0.2F,
         8.0F,
         mc -> mc.gui.screen() == null && CloverShoulderAim.active(mc.player) && doorState(mc.level, this.doorPos, false)
      );
      this.click(s, "shoulder_near_missed_leaf", DoorUseScenario.Aim.MISS, true, false, false);
      s.action("draw_guard_capable_mars_book", ANY, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("mars"));
         return null;
      }));
      s.waitFor("mars_equipped", ANY, 0.1F, 8.0F, mc -> CloverPlayerGrimoire.is(mc.player, "mars"));
      s.action("physical_battle_key", ANY, 0.0F, (mc, audit) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      s.waitFor(
         "battle_book_and_shoulder_active", ANY, 0.2F, 5.0F, mc -> BattleMode.on() && BattleMode.bookDrawn(mc.player) && CloverShoulderAim.active(mc.player)
      );
      this.click(s, "battle_near_missed_leaf", DoorUseScenario.Aim.MISS, false, false, true);
      s.action("leave_battle_and_rebind_use", ANY, 0.0F, (mc, audit) -> {
         ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         bind(mc, Type.KEYSYM.getOrCreate(327));
      });
      this.click(s, "old_mouse_binding_does_nothing", DoorUseScenario.Aim.MISS, false, false, false);
      this.aim(s, "rebound_near_door", DoorUseScenario.Aim.MISS);
      s.action("physical_rebound_use", ANY, 0.0F, (mc, audit) -> ClientAudit.Script.tapKey(mc, 327));
      this.verify(s, "rebound_key_uses_door", true, false, false, false);
      s.action("stage_iron_and_restore_right_click", ANY, 0.0F, (mc, audit) -> {
         bind(mc, Type.MOUSE.getOrCreate(1));
         HageQa.onServer(mc, p -> {
            door(p.level(), this.doorPos, Blocks.IRON_DOOR, false);
            clearDoor(p.level(), this.secondPos);
            return null;
         });
      });
      s.waitFor(
         "iron_replaced_both_halves",
         ANY,
         0.2F,
         5.0F,
         mc -> mc.level.getBlockState(this.doorPos).is(Blocks.IRON_DOOR)
            && mc.level.getBlockState(this.doorPos.above()).is(Blocks.IRON_DOOR)
            && mc.level.isEmptyBlock(this.secondPos)
      );
      this.click(s, "iron_door_stays_shut", DoorUseScenario.Aim.MISS, false, false, false);
      s.action("stage_wall_within_reach", ANY, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         door(p.level(), this.doorPos, Blocks.OAK_DOOR, false);

         for (int x = -2; x <= 2; x++) {
            for (int y = 0; y < 3; y++) {
               p.level().setBlock(this.doorPos.offset(x, y, -1), Blocks.GLASS_PANE.defaultBlockState(), 3);
            }
         }

         p.teleportTo(p.level(), this.near.x, this.near.y, this.doorPos.getZ() - 0.95, Set.of(), 0.0F, -35.0F, true);
         return null;
      }));
      this.click(s, "solid_wall_stops_proximity", DoorUseScenario.Aim.BARRIER, false, false, false);
      this.staleUse(s, "server_rejects_pre_wall_hit");
      s.action("move_out_of_range", ANY, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         for (BlockPos pos : BlockPos.betweenClosed(this.doorPos.offset(-2, 0, -1), this.doorPos.offset(2, 2, -1))) {
            p.level().setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
         }

         p.teleportTo(p.level(), this.near.x, this.near.y, this.doorPos.getZ() - p.blockInteractionRange() - 0.25, Set.of(), 0.0F, 0.0F, true);
         return null;
      }));
      this.click(s, "ordinary_use_out_of_reach", DoorUseScenario.Aim.FAR, false, false, false);
      this.staleUse(s, "server_rejects_now_distant_hit");
      s.action(
         "place_church_wide_entry",
         ANY,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               CloverWideDoorBlock wide = (CloverWideDoorBlock)CloverBlocks.BY_ID.get("hage_wide_entry").get();

               for (int row = 0; row < 2; row++) {
                  for (int col = 0; col < 3; col++) {
                     p.level()
                        .setBlock(this.doorPos.offset(1 - col, row, 0), (BlockState)wide.defaultBlockState().setValue(wide.sectionProperty(), row * 3 + col), 2);
                  }
               }

               p.teleportTo(p.level(), this.near.x, this.near.y, this.near.z, Set.of(), 0.0F, -60.0F, true);
               return null;
            }
         )
      );
      s.waitFor("wide_entry_closed", ANY, 0.2F, 6.0F, mc -> this.wideSections(mc.level, false) == 6);
      this.aim(s, "wide_entry_near", DoorUseScenario.Aim.MISS);
      s.action("use_hage_wide_entry", ANY, 0.0F, (mc, audit) -> mouse(mc, 1));
      s.action("release_wide_entry", ANY, 0.09F, (mc, audit) -> mouse(mc, 0));
      s.action(
         "wide_entry_server_and_client",
         ANY,
         0.6F,
         (mc, audit) -> {
            int networked = this.wideSections(mc.level, true);
            int authoritative = HageQa.onServer(mc, p -> this.wideSections(p.level(), true));
            HageQa.result(
               audit, "all_six_church_entry_sections_open", networked == 6 && authoritative == 6, "client=" + networked + "/6 server=" + authoritative + "/6"
            );
         }
      );
      s.action("restore_player_bindings_and_flat_world", ANY, 0.0F, (mc, audit) -> {
         CloverAutoDoors.qaSuspended = false;
         mc.options.keyUse.setKeyModifierAndCode(this.useModifier, this.useKey);
         KeyMapping.resetMapping();
         CloverClientConfig.clearFramingPreview();
         mc.options.setCameraType(this.camera);
         if (this.battle != BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         HageQa.onServer(mc, p -> {
            ServerLevel level = p.level();
            Entity trader = level.getEntity(this.traderId);
            if (trader != null) {
               trader.discard();
            }

            this.original.forEach((pos, state) -> level.setBlock(pos, state, 2));
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.oldBooks);
            p.setItemInHand(InteractionHand.MAIN_HAND, this.mainHand);
            p.setItemInHand(InteractionHand.OFF_HAND, this.offHand);
            p.setGameMode(this.homeMode);
            p.teleportTo(this.home, this.homePosition.x, this.homePosition.y, this.homePosition.z, Set.of(), this.homeYaw, this.homePitch, true);
            return null;
         });
      });
      s.done(ANY, 0.2F);
   }

   private void click(ClientAudit.Script s, String label, DoorUseScenario.Aim target, boolean first, boolean second, boolean inBattle) {
      this.aim(s, label, target);
      s.action(label + "_mouse_press", ANY, 0.0F, (mc, audit) -> mouse(mc, 1));
      s.action(label + "_mouse_release", ANY, 0.09F, (mc, audit) -> mouse(mc, 0));
      this.verify(s, label, first, second, inBattle, target == DoorUseScenario.Aim.TRADER);
   }

   private void aim(ClientAudit.Script s, String label, DoorUseScenario.Aim target) {
      int[] steady = new int[]{0};
      s.waitFor(
         label + "_native_pick",
         ANY,
         0.2F,
         5.0F,
         mc -> {
            if (mc.player != null && mc.level != null && mc.gui.screen() == null) {
               BlockPos pos = switch (target) {
                  case LOWER -> this.doorPos;
                  case SECOND -> this.secondPos.above();
                  default -> this.doorPos.above();
               };
               Entity trader = target == DoorUseScenario.Aim.TRADER ? mc.level.getEntity(this.traderId) : null;
               if (target == DoorUseScenario.Aim.TRADER && trader == null) {
                  return false;
               } else {
                  boolean openSky = target == DoorUseScenario.Aim.MISS || target == DoorUseScenario.Aim.BARRIER;
                  float[] look = new float[]{0.0F, -35.0F};
                  if (!openSky) {
                     Vec3 point = trader != null
                        ? trader.getBoundingBox().getCenter()
                        : mc.level.getBlockState(pos).getShape(mc.level, pos).bounds().getCenter().add(Vec3.atLowerCornerOf(pos));
                     look = CloverAimMath.rotation(point.subtract(mc.player.getEyePosition()));
                  }

                  mc.player.setYRot(look[0]);
                  mc.player.setXRot(look[1]);
                  mc.player.yRotO = look[0];
                  mc.player.xRotO = look[1];
                  HitResult hit = mc.hitResult;
                  if (hit == null) {
                     return false;
                  } else {
                     boolean picked = switch (target) {
                        case MISS -> this.atNear(mc) && hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS;
                        default -> {
                           if (hit instanceof BlockHitResult b && b.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && pos.equals(b.getBlockPos())) {
                              yield true;
                           }

                           yield false;
                        }
                        case TRADER -> {
                           if (hit instanceof EntityHitResult e && e.getEntity().getId() == this.traderId) {
                              yield true;
                           }

                           yield false;
                        }
                        case BARRIER -> mc.level.getBlockState(this.doorPos.north().above()).is(Blocks.GLASS_PANE)
                           && mc.player.getZ() < this.doorPos.getZ() - 0.9
                           && !this.hitsDoor(hit);
                        case FAR -> mc.player.getZ() < this.doorPos.getZ() - mc.player.blockInteractionRange() && !this.hitsDoor(hit);
                     };
                     steady[0] = picked ? steady[0] + 1 : 0;
                     if (steady[0] < 3) {
                        return false;
                     } else {
                        if (target == DoorUseScenario.Aim.UPPER) {
                           this.previouslyVisible = (BlockHitResult)hit;
                        }

                        s.log(label + " camera=" + mc.options.getCameraType() + " hit=" + hit + " feet=" + mc.player.position());
                        return true;
                     }
                  }
               }
            } else {
               return false;
            }
         }
      );
   }

   private void staleUse(ClientAudit.Script s, String label) {
      s.action(label + "_use_previous_upper_selection", ANY, 0.0F, (mc, audit) -> {
         if (this.previouslyVisible == null) {
            throw new IllegalStateException("Missing original visible upper-leaf pick");
         } else {
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, this.previouslyVisible);
         }
      });
      this.verify(s, label, false, false, false, false);
   }

   private void verify(ClientAudit.Script s, String label, boolean first, boolean second, boolean inBattle, boolean trade) {
      s.action(
         label + "_server_result",
         ANY,
         0.55F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               boolean merchant = !trade || p.level().getEntity(this.traderId) instanceof WanderingTrader trader && trader.getTradingPlayer() == p;
               boolean secondState = p.level().isEmptyBlock(this.secondPos) ? !second : doorState(p.level(), this.secondPos, second);
               boolean guarding = CloverMarsStatus.of(p).guarding();
               HageQa.result(
                  audit,
                  label,
                  doorState(p.level(), this.doorPos, first)
                     && secondState
                     && merchant
                     && (!trade || mc.gui.screen() instanceof MerchantScreen)
                     && BattleMode.on() == inBattle
                     && (!inBattle || !guarding && BattleMode.bookDrawn(mc.player)),
                  "primary lower/upper="
                     + states(p.level(), this.doorPos)
                     + " secondary="
                     + states(p.level(), this.secondPos)
                     + " battle="
                     + BattleMode.on()
                     + " guard="
                     + guarding
                     + " screen="
                     + mc.gui.screen()
               );
               return null;
            }
         )
      );
   }

   private boolean hitsDoor(HitResult hit) {
      return hit instanceof BlockHitResult b
         && b.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
         && (this.doorPos.equals(b.getBlockPos()) || this.doorPos.above().equals(b.getBlockPos()));
   }

   private boolean atNear(Minecraft mc) {
      return mc.player.position().distanceTo(this.near) < 0.15;
   }

   private static boolean doorState(Level level, BlockPos at, boolean open) {
      for (int row = 0; row < 2; row++) {
         BlockState state = level.getBlockState(at.above(row));
         if (!(state.getBlock() instanceof DoorBlock) || (Boolean)state.getValue(DoorBlock.OPEN) != open) {
            return false;
         }
      }

      return true;
   }

   private int wideSections(Level level, boolean open) {
      int matching = 0;

      for (int row = 0; row < 2; row++) {
         for (int col = 0; col < 3; col++) {
            BlockState state = level.getBlockState(this.doorPos.offset(1 - col, row, 0));
            if (state.getBlock() instanceof CloverWideDoorBlock wide
               && (Integer)state.getValue(wide.sectionProperty()) == row * 3 + col
               && (Boolean)state.getValue(CloverWideDoorBlock.OPEN) == open) {
               matching++;
            }
         }
      }

      return matching;
   }

   private static String states(Level level, BlockPos at) {
      return level.getBlockState(at) + "/" + level.getBlockState(at.above());
   }

   private static void door(ServerLevel level, BlockPos pos, Block type, boolean open) {
      BlockState state = (BlockState)((BlockState)type.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH)).setValue(DoorBlock.OPEN, open);
      level.setBlock(pos, (BlockState)state.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), 2);
      level.setBlock(pos.above(), (BlockState)state.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);
   }

   private static void clearDoor(ServerLevel level, BlockPos pos) {
      level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
      level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2);
   }

   private static void bind(Minecraft mc, Key key) {
      mc.options.keyUse.setKeyModifierAndCode(KeyModifier.NONE, key);
      KeyMapping.resetMapping();
   }

   private static void mouse(Minecraft mc, int action) throws ReflectiveOperationException {
      Method button = MouseHandler.class.getDeclaredMethod("onButton", long.class, MouseButtonInfo.class, int.class);
      button.setAccessible(true);
      button.invoke(mc.mouseHandler, mc.getWindow().handle(), new MouseButtonInfo(1, 0), action);
   }

   private static enum Aim {
      MISS,
      LOWER,
      UPPER,
      SECOND,
      TRADER,
      BARRIER,
      FAR;
   }
}
