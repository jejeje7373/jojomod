package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverFollowCamera;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.farming.KitchenInput;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.CastPagePayload;
import com.blockclover.network.KitchenCookPayload;
import com.blockclover.network.ModeTogglePayload;
import com.blockclover.network.TestSwordStancePayload;
import com.blockclover.network.TestSwordSwingPayload;
import com.blockclover.registry.CloverAttachments;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class ForcedThirdPersonScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private FarmBasket oldBasket;
   private CloverPlayerGrimoire oldBooks;
   private ItemStack oldHand;
   private GameType oldMode;
   private Difficulty oldDifficulty;
   private int savedW;
   private int savedH;
   private final List<Double> zoomInTrace = new ArrayList<>();
   private final List<Double> zoomOutTrace = new ArrayList<>();
   private final List<String> cookingArmClips = new ArrayList<>();
   private final KitchenBot bot = new KitchenBot();

   @Override
   public String description() {
      return "Forced third person default/F5, Spectator exemption, smooth stove zoom-in/out, custom first-person cooking rig and combat/magic blocking";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      Vec3 stand = KitchenParts.STAND;
      s.waitFor("close_month", ClientAudit.AnyScreen.class, 0.4F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.gui.screen() == null && mc.player != null;
      });
      s.action(
         "check_default_perspective",
         GAME,
         0.2F,
         (mc, log) -> {
            this.savedW = mc.getWindow().getScreenWidth();
            this.savedH = mc.getWindow().getScreenHeight();
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720);
            HageQa.onServer(mc, p -> {
               this.oldBasket = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
               this.oldBooks = CloverPlayerGrimoire.of(p);
               this.oldHand = p.getMainHandItem().copy();
               this.oldMode = p.gameMode();
               this.oldDifficulty = p.level().getServer().getWorldData().getDifficulty();
               p.level().getServer().setDifficulty(Difficulty.PEACEFUL, true);
               p.setGameMode(GameType.SURVIVAL);
               p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
               p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(1, List.of("tato", "tato")));
               return null;
            });
            HageQa.result(
               log,
               "default_third_person_back",
               mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK && CloverFollowCamera.owns(mc.gameRenderer.mainCamera()),
               "cameraType=" + mc.options.getCameraType() + ", owns=" + CloverFollowCamera.owns(mc.gameRenderer.mainCamera())
            );
         }
      );
      s.action("f5_to_front", GAME, 0.35F, (mc, log) -> ClientAudit.Script.tapKey(mc, mc.options.keyTogglePerspective));
      s.check("f5_reached_front", GAME, 0.55F, mc -> mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT);
      s.action("f5_back_to_back", GAME, 0.7F, (mc, log) -> ClientAudit.Script.tapKey(mc, mc.options.keyTogglePerspective));
      s.check("f5_skipped_first_person", GAME, 0.9F, mc -> mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK);
      s.action("direct_first_person_refused", GAME, 1.05F, (mc, log) -> mc.options.setCameraType(CameraType.FIRST_PERSON));
      s.check("forced_back_to_third_person", GAME, 1.25F, mc -> mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK);
      s.action("spectator_on", GAME, 1.4F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.setGameMode(GameType.SPECTATOR);
         return null;
      }));
      s.waitFor("is_spectator", GAME, 1.5F, 5.0F, mc -> mc.player.isSpectator());
      s.action("spectator_first_person", GAME, 0.1F, (mc, log) -> mc.options.setCameraType(CameraType.FIRST_PERSON));
      s.check("spectator_keeps_first_person", GAME, 0.35F, mc -> mc.options.getCameraType() == CameraType.FIRST_PERSON);
      s.action("spectator_off", GAME, 0.5F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.setGameMode(GameType.SURVIVAL);
         return null;
      }));
      s.waitFor(
         "survival_restored_third_person", GAME, 0.6F, 5.0F, mc -> !mc.player.isSpectator() && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK
      );
      s.action("teleport_to_stove", GAME, 0.1F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("asta"));
            return null;
         });
         HageQa.teleport(mc, stand.x, stand.y, stand.z, 180.0F, 12.0F, GameType.SURVIVAL);
      });
      s.command("hage_noon", GAME, 0.2F, "execute in blockclover:hage run time set noon");
      s.waitFor("church_loaded", GAME, 0.4F, 85.0F, HageQa.settled(stand.x, stand.z, 2));
      s.waitFor(
         "unlock_moment_clear", GAME, 0.1F, 30.0F, mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty() && CloverTaskCamera.state()[0] <= 0.001
      );
      s.action("open_battle_and_draw_sword", GAME, 0.3F, (mc, log) -> {
         if (!BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      s.waitFor("battle_mode_ready", GAME, 0.2F, 5.0F, mc -> BattleMode.on());
      s.action("draw_sword", GAME, 0.2F, (mc, log) -> ClientAudit.Script.tapKey(mc, mc.options.keyHotbarSlots[0]));
      s.waitFor("sword_drawn", GAME, 0.3F, 8.0F, mc -> CloverUnrealSword.held(mc.player));
      s.capture("01_third_person_sword_before_stove", GAME, 0.4F);
      int[] stoveStreak = new int[]{0};
      s.waitFor("aim_stove", GAME, 0.2F, 8.0F, mc -> StoveCameraScenario.aimAt(mc, KitchenBot.STOVE, stoveStreak));
      s.action("open_stove", GAME, 0.2F, (mc, log) -> {
         this.zoomInTrace.clear();
         KeyMapping.click(mc.options.keyUse.getKey());
      });
      s.waitFor("zoom_in_settled", GAME, 0.0F, 6.0F, mc -> {
         double z = CloverTaskCamera.state()[0];
         if (KitchenInput.list() || z > 0.0) {
            this.zoomInTrace.add(z);
         }

         return KitchenInput.list() && mc.options.getCameraType() == CameraType.FIRST_PERSON && CloverTaskCamera.ownsCustomFirstPerson() && z >= 0.999;
      });
      s.action(
         "check_zoom_in",
         GAME,
         0.1F,
         (mc, log) -> {
            long mid = this.zoomInTrace.stream().filter(v -> v > 0.05 && v < 0.95).count();
            HageQa.result(
               log,
               "smooth_zoom_in",
               mid >= 2L,
               String.format(Locale.ROOT, "samples=%d intermediate=%d trace=%s", this.zoomInTrace.size(), mid, this.zoomInTrace)
            );
            HageQa.result(
               log,
               "custom_first_person_active",
               mc.options.getCameraType() == CameraType.FIRST_PERSON && CloverTaskCamera.hidesLocalPlayer(mc.player),
               "camera=" + mc.options.getCameraType() + " hides=" + CloverTaskCamera.hidesLocalPlayer(mc.player)
            );
         }
      );
      s.capture("02_stove_list_custom_first_person", GAME, 0.25F);
      s.action(
         "probe_blocks_in_stove",
         GAME,
         0.45F,
         (mc, log) -> {
            ClientAudit.Script.tapKey(mc, mc.options.keyTogglePerspective);
            KeyMapping.click(mc.options.keyAttack.getKey());
            ClientAudit.Script.tapKey(mc, ClientModes.SPIRIT_DIVE);
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
            ClientAudit.Script.tapKey(mc, mc.options.keyHotbarSlots[0]);
            int epoch = ClientComboOne.equipmentEpoch(mc.player);
            ClientPacketDistributor.sendToServer(
               new TestSwordSwingPayload(mc.player.getYRot(), mc.player.getInventory().getSelectedSlot(), epoch, -1), new CustomPacketPayload[0]
            );
            ClientPacketDistributor.sendToServer(new CastPagePayload(0, 999), new CustomPacketPayload[0]);
            ClientPacketDistributor.sendToServer(ModeTogglePayload.INSTANCE, new CustomPacketPayload[0]);
            ClientPacketDistributor.sendToServer(ModeTogglePayload.SLOT, new CustomPacketPayload[0]);
            ClientPacketDistributor.sendToServer(
               new TestSwordStancePayload(true, mc.player.getInventory().getSelectedSlot(), epoch), new CustomPacketPayload[0]
            );
         }
      );
      s.action(
         "verify_blocks_in_stove",
         GAME,
         0.9F,
         (mc, log) -> {
            HageQa.result(log, "f5_blocked_in_stove", mc.options.getCameraType() == CameraType.FIRST_PERSON, "camera=" + mc.options.getCameraType());
            HageQa.onServer(
               mc,
               p -> {
                  boolean noSwing = CloverUnrealSword.start(p).strike() < 0 && CloverComboService.running(p) == null;
                  boolean noCast = CloverCastService.casting(p) == null;
                  boolean stillHeld = CloverUnrealSword.held(p);
                  boolean noGuard = CloverSwordGuard.state(p).mode() == CloverSwordGuard.Mode.NONE;
                  HageQa.result(
                     log,
                     "combat_and_magic_blocked_in_stove",
                     noSwing && noCast && stillHeld && noGuard,
                     "noSwing=" + noSwing + " noCast=" + noCast + " stillHeld=" + stillHeld + " noGuard=" + noGuard
                  );
                  return null;
               }
            );
         }
      );
      s.waitFor("select_boiled_tatoes", GAME, 1.05F, 6.0F, mc -> {
         if (!KitchenInput.selected().equals("boiled_tatoes")) {
            KitchenBot.wheel(mc, -1.0);
         }

         return KitchenInput.selected().equals("boiled_tatoes");
      });
      s.action("start_cooking_enter", GAME, 0.1F, (mc, log) -> {
         this.cookingArmClips.clear();
         CharacterRenderer.observeSleeveDraws((clip, pose, hand) -> {
            if (KitchenCooks.own() != null && CloverTaskCamera.ownsCustomFirstPerson()) {
               this.cookingArmClips.add(clip);
            }
         });
         ClientAudit.Script.tapKey(mc, 257);
      });
      s.waitFor(
         "cooking_started_no_bounce",
         GAME,
         0.1F,
         5.0F,
         mc -> KitchenCooks.own() != null && mc.options.getCameraType() == CameraType.FIRST_PERSON && CloverTaskCamera.state()[0] >= 0.999
      );
      s.waitFor("cooking_carrying_jug", GAME, 0.1F, 12.0F, mc -> {
         KitchenCookPayload own = KitchenCooks.own();
         if (own == null) {
            return false;
         } else {
            if (own.index() == 0) {
               this.bot.tick(mc, "boiled_tatoes");
            }

            return own.index() >= 1;
         }
      });
      s.capture("03_cooking_carrying_first_person", GAME, 0.15F);
      s.waitFor("cooking_pouring_gesture", GAME, 0.1F, 12.0F, mc -> {
         KitchenCookPayload own = KitchenCooks.own();
         if (own == null) {
            return false;
         } else {
            if (own.index() == 1) {
               this.bot.tick(mc, "boiled_tatoes");
            }

            return own.index() == 1 && own.hold() >= 0L && own.held(mc.level.getGameTime()) >= 8.0;
         }
      });
      s.capture("04_cooking_gesture_articulated_rig", GAME, 0.0F);
      s.action(
         "verify_articulated_cooking_rig",
         GAME,
         0.1F,
         (mc, log) -> {
            KitchenBot.release(mc);
            CharacterRenderer.observeSleeveDraws(null);
            boolean usedArticulatedRig = !this.cookingArmClips.isEmpty() && this.cookingArmClips.stream().allMatch(c -> c.startsWith("ue_melee_"));
            HageQa.result(
               log,
               "cooking_uses_articulated_rig",
               usedArticulatedRig,
               "draws=" + this.cookingArmClips.size() + " sample=" + (this.cookingArmClips.isEmpty() ? "none" : this.cookingArmClips.getFirst())
            );
         }
      );
      s.action("walk_away_from_stove", GAME, 0.25F, (mc, log) -> {
         this.zoomOutTrace.clear();
         mc.player.setYRot(180.0F);
         mc.player.setXRot(10.0F);
         mc.options.keyDown.setDown(true);
      });
      s.waitFor("walked_out_and_zoomed_back", GAME, 0.3F, 10.0F, mc -> {
         if (KitchenCooks.own() == null) {
            this.zoomOutTrace.add(CloverTaskCamera.state()[0]);
         }

         if (KitchenCooks.own() == null && CloverTaskCamera.state()[0] <= 0.001 && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
            mc.options.keyDown.setDown(false);
            return true;
         } else {
            return false;
         }
      });
      s.action(
         "verify_zoom_out_and_restored_animations",
         GAME,
         0.2F,
         (mc, log) -> {
            mc.options.keyDown.setDown(false);
            long mid = this.zoomOutTrace.stream().filter(v -> v > 0.05 && v < 0.95).count();
            HageQa.result(
               log,
               "smooth_zoom_out",
               mid >= 2L,
               String.format(Locale.ROOT, "samples=%d intermediate=%d trace=%s", this.zoomOutTrace.size(), mid, this.zoomOutTrace)
            );
            HageQa.result(
               log,
               "returned_to_third_person_with_sword",
               mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK
                  && CloverFollowCamera.owns(mc.gameRenderer.mainCamera())
                  && CloverUnrealSword.held(mc.player)
                  && !CloverTaskCamera.hidesLocalPlayer(mc.player),
               "camera=" + mc.options.getCameraType() + " swordHeld=" + CloverUnrealSword.held(mc.player)
            );
            KeyMapping.click(mc.options.keyAttack.getKey());
         }
      );
      s.waitFor("swing_works_after_leaving_stove", GAME, 0.05F, 3.0F, mc -> CloverUnrealSword.start(mc.player).strike() >= 0);
      s.capture("05_back_in_third_person_with_sword", GAME, 0.3F);
      s.waitFor("before_stove_matrix", GAME, 0.35F, 2.0F, mc -> true);
      StoveCameraScenario.addProbes(s);
      s.action("restore", GAME, 0.55F, (mc, log) -> {
         CloverClientConfig.saveFraming(CloverClientConfig.Framing.DEFAULTS);
         CharacterRenderer.observeSleeveDraws(null);
         mc.options.keyDown.setDown(false);
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedW, this.savedH);
         HageQa.onServer(mc, p -> {
            p.level().getServer().setDifficulty(this.oldDifficulty, true);
            p.setData(CloverAttachments.FARM_BASKET, this.oldBasket);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.oldBooks);
            p.setItemInHand(InteractionHand.MAIN_HAND, this.oldHand);
            p.setGameMode(this.oldMode);
            return null;
         });
      });
      s.done(GAME, 0.75F);
   }
}
