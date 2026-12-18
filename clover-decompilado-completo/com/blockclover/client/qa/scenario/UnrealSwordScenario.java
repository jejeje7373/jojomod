package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.ComboOneCamera;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.registry.CloverItems;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

public final class UnrealSwordScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final List<Integer> ALL = List.of(0, 1, 2, 3, 4);
   private final List<BlockPos> glass = new ArrayList<>();
   private final List<Integer> seen = new ArrayList<>();
   private UnrealSwordScenario.SavedPlayer previous;
   private CameraType previousView;
   private boolean previousHud;
   private boolean recording;
   private boolean touchingWall;
   private long lastStart;
   private long bodyBefore;
   private long handsBefore;
   private long idleBefore;
   private long firstStart;
   private int lastStrike;
   private int contacts;
   private int heldCallbacks;
   private double zoom;
   private double shift;
   private double worldFov;
   private double handFov;
   private double yaw;
   private double pitch;
   private double furthestWallZ;
   private Vec3 start;
   private Vec3 wallStart;
   private volatile double serverWallZ = Double.NaN;
   private volatile boolean wallReady;
   private volatile boolean restored;

   @Override
   public String description() {
      return "Demon-Slayer grimoire sword: five distinct attack presses, one queued strike, idle and late resets, bounded camera and terrain collision";
   }

   private static int strike(Minecraft mc) {
      return CloverUnrealSword.start(mc.player).strike();
   }

   private static void click(Minecraft mc) {
      KeyMapping.click(mc.options.keyAttack.getKey());
   }

   private static void hideHud(Minecraft mc, boolean hidden) {
      if (mc.gui.hud.isHidden() != hidden) {
         mc.gui.hud.toggle();
      }
   }

   private void begin(Minecraft mc) {
      this.seen.clear();
      this.lastStart = -1L;
      this.lastStrike = -1;
      this.zoom = this.shift = this.worldFov = this.handFov = this.yaw = this.pitch = 0.0;
      this.contacts = this.heldCallbacks = 0;
      this.start = mc.player.position();
      this.furthestWallZ = mc.player.getBoundingBox().maxZ;
      this.recording = true;
   }

   private void observe(Post event) {
      Minecraft mc = Minecraft.getInstance();
      if (this.recording && mc.player != null && !mc.isPaused()) {
         if (this.touchingWall) {
            this.furthestWallZ = Math.max(this.furthestWallZ, mc.player.getBoundingBox().maxZ);
         }

         ComboOneChain.Phase phase = ClientComboOne.phase(mc.player.getId(), 0.0F);
         if (phase != null) {
            int n = phase.strike();
            long epoch = CloverUnrealSword.startTick(mc.player);
            if (epoch != this.lastStart || n != this.lastStrike) {
               this.seen.add(n);
               this.lastStart = epoch;
               this.lastStrike = n;
            }

            if (phase.localSeconds() * 60.0 >= ComboOneChain.contactFrame(n) - ComboOneChain.startFrame(n)) {
               this.contacts |= 1 << n;
            }

            ComboOneCamera.Sample camera = ComboOneCamera.lastApplied();
            if (!(camera.seconds() < 0.0)) {
               this.zoom = Math.max(this.zoom, Math.abs(camera.zoomRatio() - 1.0));
               this.yaw = Math.max(this.yaw, (double)Math.abs(ComboOneCamera.yawOffset()));
               this.pitch = Math.max(this.pitch, (double)Math.abs(ComboOneCamera.pitchOffset()));
               this.shift = Math.max(this.shift, Math.abs(ComboOneCamera.thirdPersonDisplacement()));
               this.worldFov = Math.max(this.worldFov, (double)Math.abs(ComboOneCamera.worldFovDelta()));
               this.handFov = Math.max(this.handFov, (double)Math.abs(ComboOneCamera.handFovDelta()));
            }
         }
      }
   }

   private static boolean quietCamera() {
      return ComboOneCamera.lastApplied().seconds() < 0.0
         && Math.abs(ComboOneCamera.thirdPersonDisplacement()) < 1.0E-4
         && Math.abs(ComboOneCamera.worldFovDelta()) < 1.0E-4
         && Math.abs(ComboOneCamera.handFovDelta()) < 1.0E-4
         && Math.abs(ComboOneCamera.yawOffset()) < 1.0E-4
         && Math.abs(ComboOneCamera.pitchOffset()) < 1.0E-4;
   }

   private boolean boundedCamera(ClientAudit.Script script, boolean firstPerson) {
      script.log(
         "Camera max |zoom ratio - 1|="
            + this.zoom
            + " displacement="
            + this.shift
            + " world/hand FOV="
            + this.worldFov
            + "/"
            + this.handFov
            + " yaw/pitch="
            + this.yaw
            + "/"
            + this.pitch
      );
      if (!(this.zoom < 0.001)
         && !(this.zoom > 0.0351)
         && !(this.shift > 0.216)
         && !(this.worldFov > 2.2)
         && !(this.handFov > 2.2)
         && !(this.yaw > 1.401)
         && !(this.pitch > 1.401)) {
         return firstPerson ? this.worldFov > 0.01 && this.handFov > 0.01 && this.yaw + this.pitch > 0.01 : this.shift > 0.005;
      } else {
         return false;
      }
   }

   private static void awaitStrike(ClientAudit.Script script, String name, int number) {
      script.waitFor(name, GAME, 0.0F, 4.0F, mc -> strike(mc) == number);
   }

   private static void awaitIdle(ClientAudit.Script script, String name) {
      script.waitFor(name, GAME, 0.0F, 6.0F, mc -> strike(mc) < 0 && ClientComboOne.phase(mc.player.getId(), 0.0F) == null && quietCamera());
   }

   private void checkSequence(ClientAudit.Script script, String name, List<Integer> stages) {
      script.check(name, GAME, 0.0F, mc -> {
         script.log(name + " stages (zero based) " + this.seen);
         return this.seen.equals(stages);
      });
   }

   @Override
   public void build(ClientAudit.Script script) {
      NeoForge.EVENT_BUS.addListener(this::observe);
      script.action("return_to_qa_world", ClientAudit.AnyScreen.class, 0.25F, (mc, s) -> {
         if (mc.player != null && mc.player.isDeadOrDying()) {
            mc.player.respawn();
         }
      });
      script.command("daylight", GAME, 0.25F, "time set noon");
      script.command("clear_skies", GAME, 0.25F, "weather clear");
      script.action("equip_painted_grimoire_sword", GAME, 0.25F, (mc, s) -> {
         this.previousView = mc.options.getCameraType();
         this.idleBefore = CharacterRenderer.locomotionDraws().bodies();
         this.previousHud = mc.gui.hud.isHidden();
         hideHud(mc, true);
         mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
         equipAtQaSite(mc, item -> this.previous = item);
      });
      script.waitFor(
         "held_at_rest",
         GAME,
         0.25F,
         12.0F,
         mc -> CloverUnrealSword.held(mc.player)
            && mc.player.onGround()
            && !mc.player.isDeadOrDying()
            && strike(mc) < 0
            && CharacterRenderer.locomotionDraws().bodies() > this.idleBefore
      );
      script.capture("equipped_at_rest", GAME, 0.8F);
      script.action("aim_at_actual_ground_for_held_input", GAME, 0.0F, (mc, s) -> mc.player.setXRot(74.0F));
      script.waitFor("crosshair_reaches_solid_ground", GAME, 0.0F, 3.0F, mc -> mc.hitResult != null && mc.hitResult.getType() == Type.BLOCK);
      script.action("single_attack_press", GAME, 0.0F, (mc, s) -> {
         this.begin(mc);
         click(mc);
      });
      awaitStrike(script, "single_press_entered_strike_one", 0);
      script.waitFor(
         "hold_through_strike_and_recovery",
         GAME,
         0.0F,
         6.0F,
         mc -> {
            mc.options.keyAttack.setDown(true);
            if (mc.hitResult != null
               && mc.hitResult.getType() == Type.BLOCK
               && ClientHooks.onClickInput(0, mc.options.keyAttack, InteractionHand.MAIN_HAND).isCanceled()) {
               this.heldCallbacks++;
            }

            return strike(mc) < 0 && this.heldCallbacks >= 8;
         }
      );
      script.action("release_mouse", GAME, 0.0F, (mc, s) -> {
         mc.options.keyAttack.setDown(false);
         mc.player.setXRot(0.0F);
      });
      awaitIdle(script, "one_press_returned_to_still_camera");
      this.checkSequence(script, "holding_authorized_one_strike", List.of(0));
      script.check(
         "single_strike_finished_at_its_own_root",
         GAME,
         0.0F,
         mc -> {
            Vector3f expected = new Vector3f();
            ComboOneMotion.strikeTravel(0, ComboOneChain.durationFrames(0) / 60.0, expected);
            Vec3 delta = mc.player.position().subtract(this.start);
            double scale = 0.9375 * mc.player.getScale();
            script.log("Single strike travel " + delta + ", native held callbacks " + this.heldCallbacks);
            return Math.abs(delta.x + expected.x * scale) < 0.2
               && Math.abs(delta.z + expected.z * scale) < 0.2
               && delta.horizontalDistance() < 3.5
               && (this.contacts & 1) != 0;
         }
      );
      script.action("begin_queue_test", GAME, 0.0F, (mc, s) -> {
         this.begin(mc);
         click(mc);
      });
      awaitStrike(script, "queue_test_strike_one", 0);
      script.action("three_early_presses_in_one_strike", GAME, 0.0F, (mc, s) -> {
         click(mc);
         click(mc);
         click(mc);
      });
      awaitStrike(script, "buffer_started_strike_two", 1);
      awaitIdle(script, "no_unearned_third_strike");
      this.checkSequence(script, "early_presses_filled_one_queue_slot", List.of(0, 1));
      script.action("begin_late_reset", GAME, 0.0F, (mc, s) -> {
         this.begin(mc);
         click(mc);
      });
      awaitStrike(script, "late_reset_strike_one", 0);
      script.waitFor("late_reset_outside_chain_window", GAME, 0.0F, 4.0F, mc -> {
         ComboOneChain.Phase p = ClientComboOne.phase(mc.player.getId(), 0.0F);
         return p != null && p.strike() == 0 && p.localSeconds() >= ComboOneChain.chainFrame(0) / 60.0 + 0.45;
      });
      script.action("click_after_chain_window", GAME, 0.0F, (mc, s) -> {
         this.firstStart = CloverUnrealSword.startTick(mc.player);
         click(mc);
      });
      script.waitFor("late_click_restarts_first_strike", GAME, 0.0F, 3.0F, mc -> strike(mc) == 0 && CloverUnrealSword.startTick(mc.player) > this.firstStart);
      awaitIdle(script, "restarted_strike_returns_to_idle");
      this.checkSequence(script, "restart_did_not_advance_to_second_strike", List.of(0, 0));
      script.action("start_five_click_chain", GAME, 0.0F, (mc, s) -> {
         this.begin(mc);
         this.bodyBefore = CharacterRenderer.comboOneBodySubmits();
         click(mc);
      });

      for (int n = 0; n < 5; n++) {
         int index = n;
         awaitStrike(script, "click_" + (n + 1) + "_entered_its_own_strike", n);
         if (n < 4) {
            script.action("press_for_strike_" + (n + 2), GAME, 0.0F, (mc, s) -> click(mc));
         }

         if (n == 0 || n == 2 || n >= 3) {
            script.waitFor(
               "third_person_windup_" + (n + 1),
               GAME,
               0.0F,
               3.0F,
               mc -> {
                  ComboOneChain.Phase p = ClientComboOne.phase(mc.player.getId(), 0.0F);
                  return p != null
                     && p.strike() == index
                     && p.localSeconds() >= (ComboOneChain.contactFrame(index) - ComboOneChain.startFrame(index)) / 60.0 - 0.12;
               }
            );
            script.capture("third_person_strike_" + (n + 1), GAME, 0.0F);
         }
      }

      awaitIdle(script, "fifth_strike_settles_at_rest");
      this.checkSequence(script, "five_presses_authorized_five_strikes", ALL);
      script.check("all_five_contact_frames_and_authored_route", GAME, 0.0F, mc -> {
         Vec3 delta = mc.player.position().subtract(this.start);
         script.log("Five-strike travel " + delta + ", contact mask " + this.contacts);
         return this.contacts == 31 && CharacterRenderer.comboOneBodySubmits() > this.bodyBefore && Math.abs(delta.x) < 0.3 && Math.abs(delta.z - 6.278) < 0.3;
      });
      script.check("third_person_camera_moves_within_bounds", GAME, 0.0F, mc -> this.boundedCamera(script, false));
      new SwordAimingQa().add(script);
      this.wallTest(script);
      restoreHand(script, () -> this.previous);
      script.done(GAME, 0.0F);
   }

   static void equipAtQaSite(Minecraft mc, Consumer<UnrealSwordScenario.SavedPlayer> keep) {
      IntegratedServer server = mc.getSingleplayerServer();
      server.execute(
         () -> {
            ServerPlayer p = (ServerPlayer)server.getPlayerList().getPlayers().getFirst();
            ServerLevel level = server.overworld();
            int x = 408;
            int z = 384;
            int y = level.getChunk(x >> 4, z >> 4).getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1;
            if (!level.getBlockState(new BlockPos(x, y - 1, z)).isSolid()) {
               throw new IllegalStateException("Missing solid floor at the Combo 1 QA site");
            } else {
               keep.accept(
                  new UnrealSwordScenario.SavedPlayer(
                     p.getMainHandItem().copy(),
                     p.gameMode.getGameModeForPlayer(),
                     p.getAbilities().flying,
                     p.getFoodData().getFoodLevel(),
                     server.getWorldData().getDifficulty()
                  )
               );
               server.setDifficulty(Difficulty.PEACEFUL, true);
               p.setHealth(p.getMaxHealth());
               p.setGameMode(GameType.SURVIVAL);
               p.getAbilities().flying = false;
               p.onUpdateAbilities();
               p.teleportTo(level, x + 0.5, y, z + 0.5, Set.of(), 0.0F, 0.0F, true);
               p.getFoodData().setFoodLevel(20);
               CloverGrimoireItem asta = CloverItems.GRIMOIRES
                  .stream()
                  .map(i -> (CloverGrimoireItem)i.get())
                  .filter(i -> "asta_demon_slayer_sword".equals(i.book().mode()))
                  .findFirst()
                  .orElseThrow();
               p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(asta));
               p.inventoryMenu.broadcastChanges();
               p.getCooldowns().removeCooldown(CloverItems.GRIMOIRE_COOLDOWN.orElseThrow());
               if (!CloverModeService.in(p, "asta_demon_slayer_sword")) {
                  CloverModeService.keyToggle(p);
               }

               if (!CloverModeService.in(p, "asta_demon_slayer_sword")) {
                  throw new IllegalStateException("Asta's sword mode did not start at the Combo 1 QA site");
               }
            }
         }
      );
   }

   static void restoreHand(ClientAudit.Script script, Supplier<UnrealSwordScenario.SavedPlayer> saved) {
      script.action("restore_original_item_and_gamemode", GAME, 0.0F, (mc, s) -> {
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> {
            ServerPlayer p = (ServerPlayer)server.getPlayerList().getPlayers().getFirst();
            UnrealSwordScenario.SavedPlayer original = saved.get();
            server.setDifficulty(original.difficulty(), true);
            p.setItemInHand(InteractionHand.MAIN_HAND, original.item());
            p.setGameMode(original.mode());
            p.getAbilities().flying = original.flying();
            p.onUpdateAbilities();
            p.getFoodData().setFoodLevel(original.food());
            p.inventoryMenu.broadcastChanges();
         });
      });
      script.waitFor(
         "original_item_and_gamemode_restored",
         GAME,
         0.0F,
         3.0F,
         mc -> ItemStack.matches(mc.player.getMainHandItem(), saved.get().item()) && mc.gameMode.getPlayerMode() == saved.get().mode()
      );
   }

   private void wallTest(ClientAudit.Script script) {
      script.action("prepare_collision_test", GAME, 0.0F, (mc, s) -> {
         this.wallStart = mc.player.position();
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> {
            ServerLevel level = server.overworld();
            BlockPos base = BlockPos.containing(this.wallStart).offset(0, 0, 2);

            for (int x = -1; x <= 1; x++) {
               for (int y = 0; y < 3; y++) {
                  BlockPos p = base.offset(x, y, 0);
                  if (level.isEmptyBlock(p)) {
                     level.setBlockAndUpdate(p, Blocks.GLASS.defaultBlockState());
                     this.glass.add(p);
                  }
               }
            }

            this.wallReady = true;
         });
      });
      script.waitFor(
         "client_received_wall",
         GAME,
         0.0F,
         5.0F,
         mc -> this.wallReady && mc.level.getBlockState(BlockPos.containing(this.wallStart).offset(0, 1, 2)).is(Blocks.GLASS)
      );
      script.action("first_person_attack", GAME, 0.0F, (mc, s) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         hideHud(mc, false);
         this.begin(mc);
         this.touchingWall = true;
         this.handsBefore = CharacterRenderer.comboOneFirstPersonSubmits();
         click(mc);
      });

      for (int n = 0; n < 4; n++) {
         int index = n;
         awaitStrike(script, "first_person_strike_" + (n + 1) + "_starts", n);
         if (n < 3) {
            script.action("first_person_press_" + (n + 2), GAME, 0.0F, (mc, s) -> click(mc));
         }

         if (n == 0 || n == 2) {
            script.waitFor("hands_at_strike_" + (n + 1), GAME, 0.0F, 3.0F, mc -> {
               ComboOneChain.Phase p = ClientComboOne.phase(mc.player.getId(), 0.0F);
               return p != null && p.strike() == index && p.localSeconds() >= 0.18 && CharacterRenderer.comboOneFirstPersonSubmits() > this.handsBefore;
            });
            script.capture("first_person_strike_" + (n + 1), GAME, 0.0F);
         }
      }

      awaitIdle(script, "fourth_strike_recovers_without_a_fifth_click");
      this.checkSequence(script, "first_person_four_presses_do_not_authorize_the_finisher", List.of(0, 1, 2, 3));
      script.action("read_authoritative_wall_endpoint", GAME, 0.0F, (mc, s) -> {
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> this.serverWallZ = ((ServerPlayer)server.getPlayerList().getPlayers().getFirst()).getZ());
      });
      script.waitFor("received_authoritative_endpoint", GAME, 0.0F, 3.0F, mc -> Double.isFinite(this.serverWallZ));
      script.check(
         "server_and_prediction_stopped_at_wall",
         GAME,
         0.0F,
         mc -> {
            double plane = Math.floor(this.wallStart.z) + 2.0;
            double client = mc.player.getZ();
            script.log(
               "Blocked route: client "
                  + (client - this.wallStart.z)
                  + ", server "
                  + (this.serverWallZ - this.wallStart.z)
                  + ", maximum predicted leading edge relative to wall "
                  + (this.furthestWallZ - plane)
            );
            return this.serverWallZ - this.wallStart.z > 0.15
               && Math.abs(client - this.serverWallZ) < 0.08
               && this.furthestWallZ <= plane + 0.011
               && this.furthestWallZ >= plane - 0.08;
         }
      );
      script.check("first_person_camera_moves_within_bounds", GAME, 0.0F, mc -> this.boundedCamera(script, true));
      script.action("swing_before_unequipping", GAME, 0.0F, (mc, s) -> click(mc));
      awaitStrike(script, "equipped_item_starts_strike_again", 0);
      script.action("unequip_during_windup", GAME, 0.0F, (mc, s) -> {
         this.recording = this.touchingWall = false;
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> {
            ServerPlayer p = (ServerPlayer)server.getPlayerList().getPlayers().getFirst();
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.inventoryMenu.broadcastChanges();

            for (BlockPos block : this.glass) {
               if (server.overworld().getBlockState(block).is(Blocks.GLASS)) {
                  server.overworld().removeBlock(block, false);
               }
            }

            this.restored = true;
         });
         mc.options.setCameraType(this.previousView);
         hideHud(mc, this.previousHud);
      });
      script.waitFor(
         "ordinary_rendering_and_camera_restored",
         GAME,
         0.0F,
         6.0F,
         mc -> this.restored && !CloverUnrealSword.held(mc.player) && strike(mc) < 0 && quietCamera()
      );
   }

   record SavedPlayer(ItemStack item, GameType mode, boolean flying, int food, Difficulty difficulty) {
   }
}
