package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.client.camera.CloverCameraMath;
import com.blockclover.client.camera.CloverFollowCamera;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.farming.KitchenInput;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmSites;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.FarmActionPayload;
import com.blockclover.network.KitchenActPayload;
import com.blockclover.network.KitchenCookPayload;
import com.blockclover.registry.CloverAttachments;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class StoveCameraScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Vec3 STOVE_FRONT = new Vec3(74.5, 73.65, 47.95);
   private static final Vec3 STOVE_POT = new Vec3(74.5, 74.24, 47.5);
   private CloverClientConfig.Framing oldFraming;
   private FarmBasket oldBasket;
   private CloverPlayerGrimoire oldBooks;
   private ItemStack oldHand;
   private GameType oldMode;
   private Difficulty oldDifficulty;
   private int savedW;
   private int savedH;

   @Override
   public String description() {
      return "Stove camera: normal right-click entry across shoulder offsets, front view, combat mode on/off, cooking and exit";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("close_month", ClientAudit.AnyScreen.class, 0.4F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.gui.screen() == null && mc.player != null;
      });
      s.action("stage", GAME, 0.2F, (mc, log) -> {
         this.savedW = mc.getWindow().getScreenWidth();
         this.savedH = mc.getWindow().getScreenHeight();
         this.oldFraming = CloverClientConfig.savedFraming();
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
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("asta"));
            p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(1, List.of("tato", "tato", "wheat")));
            return null;
         });
         HageQa.teleport(mc, KitchenParts.STAND.x, KitchenParts.STAND.y, KitchenParts.STAND.z, 180.0F, 10.0F, GameType.SURVIVAL);
      });
      s.command("hage_noon", GAME, 0.25F, "execute in blockclover:hage run time set noon");
      s.waitFor("church_loaded", GAME, 0.4F, 85.0F, HageQa.settled(KitchenParts.STAND.x, KitchenParts.STAND.z, 2));
      addProbes(s);
      s.action("restore", GAME, 1.0F, (mc, log) -> {
         CloverClientConfig.saveFraming(this.oldFraming);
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
      s.done(GAME, 1.3F);
   }

   static boolean aimAt(Minecraft mc, Vec3 point, int[] streak) {
      LocalPlayer player = mc.player;
      Camera camera = mc.gameRenderer.mainCamera();
      if (player != null && camera.isInitialized()) {
         float[] wanted = CloverAimMath.rotation(point.subtract(camera.position()));
         float tilt = CloverClientConfig.cameraTilt();
         float lo = -90.0F;
         float hi = 90.0F;

         for (int i = 0; i < 40; i++) {
            float mid = (lo + hi) * 0.5F;
            float orbitPitch = CloverCameraMath.cameraPitch(mid, tilt);
            if (CloverCameraMath.lensPitch(orbitPitch, CloverClientConfig.cameraHeight()) < wanted[1]) {
               lo = mid;
            } else {
               hi = mid;
            }
         }

         float targetPitch = (lo + hi) * 0.5F;
         float dy = Mth.wrapDegrees(wanted[0] - player.getYRot());
         float dp = targetPitch - player.getXRot();
         double error = Math.abs(dy) + Math.abs(dp);
         float nextYaw = player.getYRot() + dy * 0.55F;
         float nextPitch = Mth.clamp(player.getXRot() + dp * 0.55F, -90.0F, 90.0F);
         player.setYRot(nextYaw);
         player.setXRot(nextPitch);
         player.yRotO = nextYaw;
         player.xRotO = nextPitch;
         player.setYHeadRot(nextYaw);
         streak[0] = error < 0.08 ? streak[0] + 1 : 0;
         return streak[0] >= 8;
      } else {
         return false;
      }
   }

   static void addProbes(ClientAudit.Script s) {
      Supplier<ItemStack> empty = () -> ItemStack.EMPTY;
      probeInstantFlick(s);
      probeEntry(s, "default_pot_target", CameraType.THIRD_PERSON_BACK, CloverClientConfig.Framing.DEFAULTS, KitchenParts.STAND, STOVE_POT, false, false, empty);
      probeEntry(
         s,
         "default_mid_center",
         CameraType.THIRD_PERSON_BACK,
         CloverClientConfig.Framing.DEFAULTS,
         new Vec3(74.5, 73.0, 49.6),
         STOVE_FRONT,
         false,
         false,
         empty
      );
      probeEntry(s, "default_farm_stand", CameraType.THIRD_PERSON_BACK, CloverClientConfig.Framing.DEFAULTS, FarmSites.STAND, STOVE_FRONT, false, false, empty);
      probeEntry(
         s,
         "default_far_in_range",
         CameraType.THIRD_PERSON_BACK,
         CloverClientConfig.Framing.DEFAULTS,
         new Vec3(74.5, 73.0, 52.0),
         STOVE_FRONT,
         false,
         false,
         empty
      );
      probeOutOfRangeNoFalsePrompt(s);
      probeEntry(
         s,
         "left_shoulder",
         CameraType.THIRD_PERSON_BACK,
         new CloverClientConfig.Framing(4.5, -1.5, 0.0),
         new Vec3(74.5, 73.0, 49.6),
         STOVE_FRONT,
         false,
         false,
         empty
      );
      probeEntry(
         s,
         "close_center",
         CameraType.THIRD_PERSON_BACK,
         new CloverClientConfig.Framing(1.5, 0.0, 0.75),
         new Vec3(74.5, 73.0, 48.8),
         STOVE_FRONT,
         false,
         false,
         empty
      );
      probeEntry(
         s, "raised_right", CameraType.THIRD_PERSON_BACK, new CloverClientConfig.Framing(4.5, 1.5, 1.5), KitchenParts.STAND, STOVE_FRONT, false, false, empty
      );
      probeEntry(
         s,
         "far_raised_right",
         CameraType.THIRD_PERSON_BACK,
         new CloverClientConfig.Framing(8.0, 1.5, 1.5),
         KitchenParts.STAND,
         STOVE_FRONT,
         false,
         false,
         empty
      );
      probeEntry(
         s,
         "front_third_person",
         CameraType.THIRD_PERSON_FRONT,
         CloverClientConfig.Framing.DEFAULTS,
         new Vec3(74.5, 73.0, 49.0),
         STOVE_FRONT,
         false,
         false,
         empty
      );
      probeEntry(
         s,
         "combat_off_holding_dirt",
         CameraType.THIRD_PERSON_BACK,
         CloverClientConfig.Framing.DEFAULTS,
         KitchenParts.STAND,
         STOVE_FRONT,
         false,
         false,
         () -> new ItemStack(Items.DIRT, 4)
      );
      probeEntry(s, "combat_on_stowed", CameraType.THIRD_PERSON_BACK, CloverClientConfig.Framing.DEFAULTS, KitchenParts.STAND, STOVE_FRONT, true, false, empty);
      probeEntry(
         s, "combat_on_sword_drawn", CameraType.THIRD_PERSON_BACK, CloverClientConfig.Framing.DEFAULTS, KitchenParts.STAND, STOVE_FRONT, true, true, empty
      );
      probeNormalBeforeDuringAfter(s);
   }

   private static void probeInstantFlick(ClientAudit.Script s) {
      s.action("instant_flick_setup", GAME, 0.15F, (mc, log) -> {
         resetClean(mc, CloverClientConfig.Framing.DEFAULTS, CameraType.THIRD_PERSON_BACK, false, false, ItemStack.EMPTY);
         HageQa.teleport(mc, KitchenParts.STAND.x, KitchenParts.STAND.y, KitchenParts.STAND.z, 95.0F, 0.0F, GameType.SURVIVAL);
      });
      int[] waitAway = new int[]{0};
      s.waitFor(
         "instant_flick_away_synced",
         GAME,
         0.2F,
         5.0F,
         mc -> !KitchenInput.list() && KitchenCooks.own() == null && CloverTaskCamera.state()[0] <= 0.001 && ++waitAway[0] >= 8
      );
      s.action("instant_flick_turn", GAME, 0.05F, (mc, log) -> {
         mc.player.setYRot(149.1F);
         mc.player.setXRot(49.6F);
         mc.player.yRotO = 149.1F;
         mc.player.xRotO = 49.6F;
      });
      boolean[] clicked = new boolean[]{false};
      s.waitFor("instant_flick_click", GAME, 0.0F, 4.0F, mc -> {
         if (!clicked[0] && ClientFarming.aim(mc.player) != null) {
            clicked[0] = true;
            mc.options.keyUse.setDown(true);
            KeyMapping.click(mc.options.keyUse.getKey());
            return true;
         } else {
            return false;
         }
      });
      s.action("instant_flick_release", GAME, 0.1F, (mc, log) -> mc.options.keyUse.setDown(false));
      s.action(
         "instant_flick_check",
         GAME,
         0.85F,
         (mc, log) -> {
            Camera cam = mc.gameRenderer.mainCamera();
            double eyeDist = cam.position().distanceTo(mc.player.getEyePosition(1.0F));
            FarmSites.Target fpAim = ClientFarming.aim(mc.player);
            boolean ok = KitchenInput.list()
               && mc.options.getCameraType() == CameraType.FIRST_PERSON
               && !cam.isDetached()
               && eyeDist < 0.05
               && CloverTaskCamera.state()[0] >= 0.999
               && CloverTaskCamera.hidesLocalPlayer(mc.player)
               && fpAim != null
               && fpAim.kind().equals("stove");
            HageQa.result(
               log,
               "instant_flick_entered_fp_on_stove",
               ok,
               String.format(
                  Locale.ROOT,
                  "list=%s cam=%s eyeDist=%.3f zoom=%.3f fpAim=%s",
                  KitchenInput.list(),
                  mc.options.getCameraType(),
                  eyeDist,
                  CloverTaskCamera.state()[0],
                  fpAim == null ? "null" : fpAim.kind()
               )
            );
         }
      );
      s.action("instant_flick_exit", GAME, 0.95F, (mc, log) -> mc.options.keyShift.setDown(true));
      s.action("instant_flick_exit_up", GAME, 1.1F, (mc, log) -> mc.options.keyShift.setDown(false));
      s.waitFor(
         "instant_flick_done",
         GAME,
         1.8F,
         3.0F,
         mc -> !KitchenInput.list() && CloverTaskCamera.state()[0] <= 0.001 && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK
      );
   }

   private static void probeOutOfRangeNoFalsePrompt(ClientAudit.Script s) {
      s.action("out_of_range_setup", GAME, 0.15F, (mc, log) -> {
         resetClean(mc, CloverClientConfig.Framing.DEFAULTS, CameraType.THIRD_PERSON_BACK, false, false, ItemStack.EMPTY);
         HageQa.teleport(mc, 74.5, 73.0, 53.2, 180.0F, 10.0F, GameType.SURVIVAL);
      });
      int[] st = new int[]{0};
      s.waitFor("out_of_range_aim", GAME, 0.25F, 5.0F, mc -> aimAt(mc, STOVE_FRONT, st));
      s.action(
         "out_of_range_check",
         GAME,
         0.1F,
         (mc, log) -> {
            double dist = mc.player.getEyePosition().distanceTo(Vec3.atCenterOf(FarmSites.STOVE));
            FarmSites.Target aim = ClientFarming.aim(mc.player);
            HageQa.result(
               log,
               "out_of_range_no_false_prompt",
               dist > 5.25 && aim == null && !ClientFarming.claimsUse(mc),
               String.format(Locale.ROOT, "dist=%.2f aim=%s claims=%s", dist, aim == null ? "null" : aim.kind(), ClientFarming.claimsUse(mc))
            );
         }
      );
      s.waitFor("out_of_range_done", GAME, 0.2F, 2.0F, mc -> true);
   }

   private static void probeNormalBeforeDuringAfter(ClientAudit.Script s) {
      KitchenBot bot = new KitchenBot();
      List<String> rigClips = new ArrayList<>();
      s.action("showcase_setup", GAME, 0.15F, (mc, log) -> {
         resetClean(mc, CloverClientConfig.Framing.DEFAULTS, CameraType.THIRD_PERSON_BACK, false, false, ItemStack.EMPTY);
         HageQa.onServer(mc, p -> {
            p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(1, List.of("tato", "tato", "wheat")));
            return null;
         });
         HageQa.teleport(mc, KitchenParts.STAND.x, KitchenParts.STAND.y, KitchenParts.STAND.z, 180.0F, 10.0F, GameType.SURVIVAL);
      });
      s.waitFor(
         "showcase_ready",
         GAME,
         0.2F,
         6.0F,
         mc -> !KitchenInput.list()
            && KitchenCooks.own() == null
            && CloverTaskCamera.state()[0] <= 0.001
            && !BattleMode.on()
            && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK
      );
      int[] st = new int[]{0};
      s.waitFor("showcase_aim", GAME, 0.1F, 6.0F, mc -> aimAt(mc, STOVE_FRONT, st));
      s.capture("stove_01_before_shoulder", GAME, 0.15F);
      s.action("showcase_first_rc", GAME, 0.25F, (mc, log) -> {
         mc.options.keyUse.setDown(true);
         KeyMapping.click(mc.options.keyUse.getKey());
      });
      s.action("showcase_first_rc_up", GAME, 0.35F, (mc, log) -> mc.options.keyUse.setDown(false));
      s.waitFor(
         "showcase_settled_fp",
         GAME,
         0.35F,
         4.0F,
         mc -> KitchenInput.list()
            && mc.options.getCameraType() == CameraType.FIRST_PERSON
            && !mc.gameRenderer.mainCamera().isDetached()
            && CloverTaskCamera.state()[0] >= 0.999
      );
      s.capture("stove_02_during_list_fp", GAME, 0.15F);
      s.waitFor("showcase_select_boiled", GAME, 0.2F, 4.0F, mc -> {
         if (!KitchenInput.selected().equals("boiled_tatoes")) {
            KitchenBot.wheel(mc, -1.0);
         }

         return KitchenInput.selected().equals("boiled_tatoes");
      });
      s.action(
         "showcase_second_rc",
         GAME,
         0.1F,
         (mc, log) -> {
            rigClips.clear();
            CharacterRenderer.observeSleeveDraws((clip, pose, hand) -> {
               if (KitchenCooks.own() != null && CloverTaskCamera.ownsCustomFirstPerson()) {
                  rigClips.add(clip);
               }
            });
            FarmSites.Target fpAim = ClientFarming.aim(mc.player);
            log.log(
               String.format(
                  Locale.ROOT,
                  "after_open_aim clientAim=%s yRot=%.2f xRot=%.2f eyeDist=%.4f",
                  fpAim == null ? "null" : fpAim.kind(),
                  mc.player.getYRot(),
                  mc.player.getXRot(),
                  mc.gameRenderer.mainCamera().position().distanceTo(mc.player.getEyePosition(1.0F))
               )
            );
            mc.options.keyUse.setDown(true);
            KeyMapping.click(mc.options.keyUse.getKey());
         }
      );
      s.action("showcase_second_rc_up", GAME, 0.2F, (mc, log) -> mc.options.keyUse.setDown(false));
      s.waitFor("showcase_cook_started", GAME, 0.25F, 4.0F, mc -> KitchenCooks.own() != null);
      s.action(
         "showcase_check_second_rc",
         GAME,
         0.05F,
         (mc, log) -> HageQa.result(
            log,
            "second_right_click_starts_cooking",
            KitchenCooks.own() != null && mc.options.getCameraType() == CameraType.FIRST_PERSON && CloverTaskCamera.ownsCustomFirstPerson(),
            "cook=" + KitchenCooks.own() + " cam=" + mc.options.getCameraType()
         )
      );
      s.waitFor("showcase_carry_jug", GAME, 0.1F, 12.0F, mc -> {
         KitchenCookPayload own = KitchenCooks.own();
         if (own == null) {
            return false;
         } else {
            if (own.index() == 0) {
               bot.tick(mc, "boiled_tatoes");
            }

            return own.index() >= 1;
         }
      });
      s.capture("stove_03_during_cooking_carry_fp", GAME, 0.15F);
      s.waitFor("showcase_pour_rig", GAME, 0.1F, 12.0F, mc -> {
         KitchenCookPayload own = KitchenCooks.own();
         if (own == null) {
            return false;
         } else {
            if (own.index() == 1) {
               bot.tick(mc, "boiled_tatoes");
            }

            return own.index() == 1 && own.hold() >= 0L && own.held(mc.level.getGameTime()) >= 8.0;
         }
      });
      s.capture("stove_04_during_cooking_rig_fp", GAME, 0.0F);
      s.action(
         "showcase_check_rig_and_exit",
         GAME,
         0.1F,
         (mc, log) -> {
            KitchenBot.release(mc);
            CharacterRenderer.observeSleeveDraws(null);
            boolean usedRig = !rigClips.isEmpty() && rigClips.stream().allMatch(c -> c.startsWith("ue_melee_"));
            HageQa.result(
               log,
               "showcase_cooking_uses_articulated_rig",
               usedRig,
               "draws=" + rigClips.size() + " sample=" + (rigClips.isEmpty() ? "none" : rigClips.getFirst())
            );
            mc.player.setYRot(180.0F);
            mc.player.setXRot(10.0F);
            mc.options.keyDown.setDown(true);
         }
      );
      s.waitFor(
         "showcase_exited_shoulder",
         GAME,
         0.2F,
         10.0F,
         mc -> {
            if (KitchenCooks.own() == null
               && !KitchenInput.list()
               && CloverTaskCamera.state()[0] <= 0.001
               && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK
               && mc.gameRenderer.mainCamera().isDetached()
               && !CloverTaskCamera.hidesLocalPlayer(mc.player)) {
               mc.options.keyDown.setDown(false);
               return true;
            } else {
               return false;
            }
         }
      );
      s.action(
         "showcase_check_exit",
         GAME,
         0.2F,
         (mc, log) -> {
            mc.options.keyDown.setDown(false);
            Camera cam = mc.gameRenderer.mainCamera();
            HageQa.result(
               log,
               "showcase_restored_ordinary_shoulder",
               mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK
                  && cam.isDetached()
                  && CloverFollowCamera.owns(cam)
                  && !CloverTaskCamera.hidesLocalPlayer(mc.player),
               String.format(
                  Locale.ROOT,
                  "cam=%s detached=%s owns=%s hides=%s",
                  mc.options.getCameraType(),
                  cam.isDetached(),
                  CloverFollowCamera.owns(cam),
                  CloverTaskCamera.hidesLocalPlayer(mc.player)
               )
            );
         }
      );
      s.capture("stove_05_after_exit_shoulder", GAME, 0.3F);
      s.waitFor("showcase_done", GAME, 0.35F, 2.0F, mc -> true);
   }

   private static void probeEntry(
      ClientAudit.Script s,
      String name,
      CameraType startCam,
      CloverClientConfig.Framing framing,
      Vec3 pos,
      Vec3 target,
      boolean battle,
      boolean drawSword,
      Supplier<ItemStack> hand
   ) {
      s.action(name + "_setup", GAME, 0.15F, (mc, log) -> {
         resetClean(mc, framing, startCam, battle, drawSword, hand.get());
         HageQa.teleport(mc, pos.x, pos.y, pos.z, 180.0F, 10.0F, GameType.SURVIVAL);
      });
      boolean[] askedSword = new boolean[]{false};
      s.waitFor(
         name + "_ready",
         GAME,
         0.2F,
         8.0F,
         mc -> {
            if (battle && drawSword && BattleMode.on() && !CloverUnrealSword.held(mc.player) && !askedSword[0]) {
               askedSword[0] = true;
               KeyMapping.click(mc.options.keyHotbarSlots[0].getKey());
            }

            return !KitchenInput.list()
               && KitchenCooks.own() == null
               && CloverTaskCamera.state()[0] <= 0.001
               && battle == BattleMode.on()
               && (!drawSword || CloverUnrealSword.held(mc.player));
         }
      );
      int[] st = new int[]{0};
      s.waitFor(name + "_aim", GAME, 0.1F, 6.0F, mc -> {
         if (startCam == CameraType.THIRD_PERSON_FRONT) {
            Vec3 d = target.subtract(mc.player.getEyePosition());
            mc.player.setYRot((float)Math.toDegrees(Math.atan2(-d.x, d.z)));
            mc.player.setXRot((float)(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()))));
            return ++st[0] >= 6;
         } else {
            return aimAt(mc, target, st);
         }
      });
      s.action(name + "_click", GAME, 0.1F, (mc, log) -> {
         logPreClick(mc, log, name);
         mc.options.keyUse.setDown(true);
         KeyMapping.click(mc.options.keyUse.getKey());
      });
      s.action(name + "_click_up", GAME, 0.2F, (mc, log) -> mc.options.keyUse.setDown(false));
      s.action(
         name + "_check_enter",
         GAME,
         1.0F,
         (mc, log) -> {
            Camera cam = mc.gameRenderer.mainCamera();
            double eyeDist = cam.position().distanceTo(mc.player.getEyePosition(1.0F));
            FarmSites.Target fpAim = ClientFarming.aim(mc.player);
            boolean entered = KitchenInput.list()
               && mc.options.getCameraType() == CameraType.FIRST_PERSON
               && !cam.isDetached()
               && eyeDist < 0.05
               && CloverTaskCamera.state()[0] >= 0.999
               && CloverTaskCamera.hidesLocalPlayer(mc.player)
               && fpAim != null
               && fpAim.kind().equals("stove");
            HageQa.result(
               log,
               name + "_entered_fp",
               entered,
               String.format(
                  Locale.ROOT,
                  "list=%s camType=%s detached=%s eyeDist=%.3f zoom=%.3f hides=%s fpAim=%s",
                  KitchenInput.list(),
                  mc.options.getCameraType(),
                  cam.isDetached(),
                  eyeDist,
                  CloverTaskCamera.state()[0],
                  CloverTaskCamera.hidesLocalPlayer(mc.player),
                  fpAim == null ? "null" : fpAim.kind()
               )
            );
         }
      );
      s.action(name + "_exit", GAME, 1.1F, (mc, log) -> {
         if (KitchenInput.list()) {
            mc.options.keyShift.setDown(true);
         }
      });
      s.action(name + "_exit_release", GAME, 1.25F, (mc, log) -> mc.options.keyShift.setDown(false));
      s.action(
         name + "_check_exit",
         GAME,
         2.0F,
         (mc, log) -> {
            Camera cam = mc.gameRenderer.mainCamera();
            boolean restored = !KitchenInput.list()
               && KitchenCooks.own() == null
               && CloverTaskCamera.state()[0] <= 0.001
               && mc.options.getCameraType() == startCam
               && cam.isDetached()
               && !CloverTaskCamera.hidesLocalPlayer(mc.player);
            HageQa.result(
               log,
               name + "_exited_clean",
               restored,
               String.format(
                  Locale.ROOT,
                  "wanted=%s got=%s detached=%s zoom=%.3f hides=%s owns=%s",
                  startCam,
                  mc.options.getCameraType(),
                  cam.isDetached(),
                  CloverTaskCamera.state()[0],
                  CloverTaskCamera.hidesLocalPlayer(mc.player),
                  CloverFollowCamera.owns(cam)
               )
            );
         }
      );
      s.waitFor(name + "_done", GAME, 2.05F, 2.0F, mc -> true);
   }

   private static void logPreClick(Minecraft mc, ClientAudit.Script log, String name) throws Exception {
      FarmSites.Target clientAim = ClientFarming.aim(mc.player);
      boolean claims = ClientFarming.claimsUse(mc);
      Vec3[] clientRay = CloverShoulderAim.ray(mc.player);
      String serverDiag = HageQa.onServer(
         mc,
         p -> {
            Vec3[] sRay = CloverAimServer.ray(p);
            FarmSites.Target sAim = FarmSites.aim(p, sRay);
            double dist = p.getEyePosition().distanceTo(Vec3.atCenterOf(FarmSites.STOVE));
            return String.format(
               Locale.ROOT, "srvRay=%s srvAim=%s stoveDist=%.2f near=%s", sRay == null ? "null" : "ok", sAim == null ? "null" : sAim.kind(), dist, dist <= 5.25
            );
         }
      );
      log.log(
         String.format(
            Locale.ROOT,
            "%s preClick: cliAim=%s claims=%s cliRay=%s %s",
            name,
            clientAim == null ? "null" : clientAim.kind(),
            claims,
            clientRay == null ? "null" : "ok",
            serverDiag
         )
      );
   }

   private static void resetClean(Minecraft mc, CloverClientConfig.Framing framing, CameraType camType, boolean battle, boolean drawSword, ItemStack hand) throws Exception {
      if (KitchenInput.list()) {
         ClientFarming.send("close", "", -1);
      }

      if (KitchenCooks.own() != null) {
         ClientPacketDistributor.sendToServer(new KitchenActPayload((byte)3, "", KitchenCooks.own().index()), new CustomPacketPayload[0]);
      }

      HageQa.onServer(mc, p -> {
         CloverFarming.action(p, new FarmActionPayload("close", "", -1, CloverFarming.snapshot(p).revision()));
         p.setItemInHand(InteractionHand.MAIN_HAND, hand.copy());
         if (!drawSword && CloverUnrealSword.held(p)) {
            CloverModeService.keyToggle(p);
         }

         return null;
      });
      CloverClientConfig.saveFraming(framing);
      mc.options.setCameraType(camType);
      if (battle != BattleMode.on()) {
         ClientAudit.Script.tapKey(mc, BattleMode.KEY);
      }
   }
}
