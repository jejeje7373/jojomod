package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverCameraMath;
import com.blockclover.client.camera.CloverCameraSetupScreen;
import com.blockclover.client.camera.CloverFollowCamera;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.MoveHits;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CastStartPayload;
import com.blockclover.registry.CloverAttachments;
import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import java.io.BufferedReader;
import java.nio.file.Files;
import java.util.Locale;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.common.ModConfigSpec.DoubleValue;
import net.neoforged.neoforge.common.ModConfigSpec.IntValue;

public final class ShoulderFramingScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> SETUP = CloverCameraSetupScreen.class;
   private static final String BOLT = "hage_three_leaf_mana_bolt";
   private static final BlockPos STAND = new BlockPos(822, -60, 824);
   private static final DoubleValue DISTANCE = (DoubleValue)CloverClientConfig.SPEC.getValues().get("camera.cameraDistance");
   private static final DoubleValue OFFSET = (DoubleValue)CloverClientConfig.SPEC.getValues().get("camera.shoulderShift");
   private static final DoubleValue HEIGHT = (DoubleValue)CloverClientConfig.SPEC.getValues().get("camera.cameraHeight");
   private static final IntValue TILT = (IntValue)CloverClientConfig.SPEC.getValues().get("camera.cameraTilt");
   private double oldDistance;
   private double oldOffset;
   private double oldHeight;
   private int oldTilt;
   private CameraType oldView;
   private CloverPlayerGrimoire oldBooks;
   private ItemStack oldHand;
   private GameType oldMode;
   private BlockState oldBlock;
   private Vec3 previousImpact;
   private Vec3 initialLens;
   private Vec3 initialFeet;
   private float initialPitch;
   private float initialHeading;
   private long castStarted;

   @Override
   public String description() {
      return "Native shoulder camera editor, height, saved framing, character facing, note block use and Mana Bolt impact";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("close_month_screen", ClientAudit.AnyScreen.class, 0.5F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.gui.screen() == null && mc.player != null;
      });
      s.command("flat", GAME, 0.2F, "execute in minecraft:overworld run tp @a 822.5 -60 824.5 0 0");
      s.waitFor("at_stand", GAME, 0.1F, 15.0F, mc -> mc.level.dimension() == Level.OVERWORLD && mc.player.blockPosition().equals(STAND));
      s.command("daylight", GAME, 0.1F, "time set noon");
      s.command("clear_sky", GAME, 0.15F, "weather clear");
      s.action("prepare", GAME, 0.1F, (mc, log) -> {
         this.oldDistance = (Double)DISTANCE.get();
         this.oldOffset = (Double)OFFSET.get();
         this.oldHeight = (Double)HEIGHT.get();
         this.oldTilt = (Integer)TILT.get();
         this.oldView = mc.options.getCameraType();
         DISTANCE.set(4.5);
         OFFSET.set(1.5);
         HEIGHT.set(0.0);
         TILT.set(23);
         DISTANCE.save();
         mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
         HageQa.onServer(mc, p -> {
            this.oldBooks = CloverPlayerGrimoire.of(p);
            this.oldHand = p.getMainHandItem().copy();
            this.oldMode = p.gameMode();
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("hage_three_leaf"));
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            return null;
         });
         mc.player.setXRot(-17.0F);
         mc.player.xRotO = -17.0F;
      });
      s.action("inspect_pause", GAME, 0.3F, (mc, log) -> ClientAudit.Script.tapKey(mc, 256));
      s.capture("camera_setup_pause_entry", PauseScreen.class, 0.4F);
      s.action("inspect_open_camera_setup", PauseScreen.class, 0.5F, (mc, log) -> click(mc, "title"));
      s.waitFor(
         "preview_live",
         SETUP,
         0.4F,
         6.0F,
         mc -> mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK && CloverFollowCamera.owns(mc.gameRenderer.mainCamera()) && mc.player.onGround()
      );
      s.capture("camera_setup_default", SETUP, 0.7F);
      s.action("set_max_height", SETUP, 0.8F, (mc, log) -> {
         Camera camera = mc.gameRenderer.mainCamera();
         this.initialLens = camera.position();
         this.initialFeet = mc.player.position();
         this.initialPitch = camera.xRot();
         this.initialHeading = mc.player.yBodyRot;
         slider(mc, "height", 6);
      });
      s.waitFor("preview_raised", SETUP, 1.1F, 6.0F, mc -> mc.gameRenderer.mainCamera().position().y > this.initialLens.y + 1.0);
      s.action(
         "measure_editor",
         SETUP,
         0.1F,
         (mc, log) -> {
            Camera camera = mc.gameRenderer.mainCamera();
            Vec3 delta = camera.position().subtract(this.initialLens);
            double pitch = camera.xRot() - this.initialPitch;
            HageQa.result(
               log,
               "world_vertical_lift",
               Math.abs(delta.y - 1.5) < 0.03 && Math.hypot(delta.x, delta.z) < 0.025 && Math.abs(pitch - 6.0) < 0.05,
               "lens delta " + delta + ", pitch change " + pitch
            );
            HageQa.result(
               log,
               "feet_and_heading_planted",
               mc.player.position().distanceTo(this.initialFeet) < 0.001
                  && Math.abs(Mth.wrapDegrees(mc.player.yBodyRot - this.initialHeading)) < 0.5
                  && mc.player.onGround(),
               "feet " + mc.player.position() + ", body yaw " + mc.player.yBodyRot
            );
            HageQa.result(
               log,
               "draft_only",
               (Double)HEIGHT.get() == 0.0 && CloverClientConfig.cameraHeight() == 1.5,
               "saved " + HEIGHT.get() + ", preview " + CloverClientConfig.cameraHeight()
            );
         }
      );
      s.capture("camera_setup_raised", SETUP, 0.2F);
      s.action("cancel_editor", SETUP, 0.3F, (mc, log) -> click(mc, "cancel"));
      s.check(
         "cancel_restores_front_third_person",
         PauseScreen.class,
         0.15F,
         mc -> mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT
            && CloverClientConfig.cameraHeight() == 0.0
            && !CloverClientConfig.previewingFraming()
      );
      s.action("reopen_for_defaults", PauseScreen.class, 0.25F, (mc, log) -> click(mc, "title"));
      s.action(
         "restore_defaults",
         SETUP,
         0.2F,
         (mc, log) -> {
            slider(mc, "distance", 1);
            slider(mc, "shoulder", 0);
            slider(mc, "height", 3);
            click(mc, "defaults");
            HageQa.result(
               log,
               "restore_default_values",
               CloverClientConfig.cameraDistance() == 4.5 && CloverClientConfig.shoulderOffset() == 1.5 && CloverClientConfig.cameraHeight() == 0.0,
               "distance "
                  + CloverClientConfig.cameraDistance()
                  + ", shoulder "
                  + CloverClientConfig.shoulderOffset()
                  + ", height "
                  + CloverClientConfig.cameraHeight()
            );
            slider(mc, "height", 3);
         }
      );
      s.key("escape_editor", SETUP, 0.35F, 256);
      s.check(
         "escape_discards_draft",
         PauseScreen.class,
         0.15F,
         mc -> mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT
            && CloverClientConfig.cameraHeight() == 0.0
            && !CloverClientConfig.previewingFraming()
      );
      s.key("resume_after_cancel", PauseScreen.class, 0.25F, 256);
      s.action("back_to_shoulder", GAME, 0.2F, (mc, log) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
      this.placement(s, "near_left", 1.0, -1.5, 1.5, 23, -1);
      this.placement(s, "center", 1.5, 0.0, 0.75, 0, 0);
      this.placement(s, "far_right", 8.0, 1.5, 1.5, 23, 1);
      s.action("restore", GAME, 0.1F, (mc, log) -> {
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         DISTANCE.set(this.oldDistance);
         OFFSET.set(this.oldOffset);
         HEIGHT.set(this.oldHeight);
         TILT.set(this.oldTilt);
         DISTANCE.save();
         mc.options.setCameraType(this.oldView);
         HageQa.onServer(mc, p -> {
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.oldBooks);
            p.setItemInHand(InteractionHand.MAIN_HAND, this.oldHand);
            p.setGameMode(this.oldMode);
            return null;
         });
      });
      s.done(GAME, 0.5F);
   }

   private static void openFromWorld(ClientAudit.Script s, String name) {
      s.action(name + "_pause", GAME, 0.15F, (mc, log) -> ClientAudit.Script.tapKey(mc, 256));
      s.action(name + "_open_camera_setup", PauseScreen.class, 0.15F, (mc, log) -> click(mc, "title"));
   }

   private void placement(ClientAudit.Script s, String name, double distance, double offset, double height, int tilt, int targetX) {
      BlockPos block = STAND.offset(targetX, 1, 4);
      Vec3 face = Vec3.atCenterOf(block).add(0.0, 0.0, -0.5);
      int[] streak = new int[]{0};
      openFromWorld(s, name);
      s.action(name + "_edit", SETUP, 0.25F, (mc, log) -> {
         slider(mc, "distance", (int)Math.round((distance - 1.0) * 2.0));
         slider(mc, "shoulder", (int)Math.round((offset + 1.5) * 4.0));
         slider(mc, "height", (int)Math.round(height * 4.0));
         click(mc, "save");
      });
      s.check(
         name + "_save_returns_to_game_menu",
         PauseScreen.class,
         0.1F,
         mc -> mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK
            && !CloverClientConfig.previewingFraming()
            && (Double)DISTANCE.get() == distance
            && (Double)OFFSET.get() == offset
            && (Double)HEIGHT.get() == height
      );
      s.key(name + "_resume", PauseScreen.class, 0.2F, 256);
      s.action(name + "_target_block", GAME, 0.3F, (mc, log) -> {
         TILT.set(tilt);
         this.oldBlock = HageQa.onServer(mc, p -> {
            BlockState original = p.level().getBlockState(block);
            p.level().setBlockAndUpdate(block, Blocks.NOTE_BLOCK.defaultBlockState());
            return original;
         });
      });
      s.waitFor(
         name + "_aim", GAME, 0.3F, 12.0F, mc -> mc.level.getBlockState(block).is(Blocks.NOTE_BLOCK) && ShoulderAimScenario.aimAt(mc, face, streak, false)
      );
      s.action(
         name + "_measure",
         GAME,
         0.3F,
         (mc, log) -> {
            Camera camera = mc.gameRenderer.mainCamera();
            Vec3 eye = mc.player.getEyePosition();
            Vec3 boom = camera.position().subtract(eye);
            double rise = height * Math.min(1.0, distance / 4.5);
            float orbitPitch = CloverCameraMath.cameraPitch(mc.player.getXRot(), tilt);
            Vec3 orbit = Vec3.directionFromRotation(orbitPitch, camera.yRot());
            Vec3 boomBeforeLift = boom.subtract(0.0, rise, 0.0);
            double back = -boomBeforeLift.dot(orbit);
            double side = -boom.dot(new Vec3(camera.leftVector()));
            double measuredRise = boom.y + distance * orbit.y;
            HageQa.result(
               log,
               name + "_framing",
               CloverFollowCamera.owns(camera)
                  && Math.abs(back - distance) < 0.08
                  && Math.abs(side - offset) < 0.05
                  && Math.abs(measuredRise - rise) < 0.06
                  && Math.abs(camera.xRot() - orbitPitch - height * 4.0) < 0.15,
               String.format(
                  Locale.ROOT, "measured %.3f back, %.3f right, %.3f up, %.2f degrees extra pitch", back, side, measuredRise, camera.xRot() - orbitPitch
               )
            );

            try (BufferedReader reader = Files.newBufferedReader(mc.gameDirectory.toPath().resolve("config/blockclover-client.toml"))) {
               CommentedConfig saved = new TomlParser().parse(reader);
               double savedBack = ((Number)saved.get("camera.cameraDistance")).doubleValue();
               double savedSide = ((Number)saved.get("camera.shoulderShift")).doubleValue();
               double savedHeight = ((Number)saved.get("camera.cameraHeight")).doubleValue();
               HageQa.result(
                  log,
                  name + "_saved",
                  savedBack == distance && savedSide == offset && savedHeight == height,
                  "saved distance " + savedBack + ", offset " + savedSide + ", height " + savedHeight
               );
            }

            checkTarget(mc, log, name, block, face);
            float yaw = CloverAimMath.rotation(face.subtract(eye))[0];
            float head = Mth.wrapDegrees(mc.player.yHeadRot - yaw);
            float body = Mth.wrapDegrees(mc.player.yBodyRot - yaw);
            float strike = Mth.wrapDegrees(CloverShoulderAim.strikeYaw(mc.player) - yaw);
            float look = Mth.wrapDegrees(camera.yRot() - yaw);
            HageQa.result(
               log,
               name + "_facing",
               Math.abs(head) < 3.0F
                  && Math.abs(body) < 3.0F
                  && Math.abs(strike) < 1.0F
                  && Math.abs(Mth.wrapDegrees(camera.yRot() - mc.player.getYRot())) < 0.5
                  && (offset == 0.0 || Math.abs(look) > 15.0F),
               String.format(Locale.ROOT, "degrees off target: head %.2f, body %.2f, melee %.2f, camera %.2f", head, body, strike, look)
            );
         }
      );
      s.capture(name, GAME, 0.4F);
      s.action(name + "_use", GAME, 0.45F, (mc, log) -> KeyMapping.click(mc.options.keyUse.getKey()));
      s.waitFor(name + "_note_tuned", GAME, 0.1F, 4.0F, mc -> (Integer)mc.level.getBlockState(block).getValue(NoteBlock.NOTE) == 1);
      s.action(name + "_cast", GAME, 0.1F, (mc, log) -> {
         this.previousImpact = MoveHits.qaLastPath();
         HageQa.castPage(mc, 0);
      });
      s.waitFor(name + "_bolt_launched", GAME, 0.0F, 5.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && "hage_three_leaf_mana_bolt".equals(cast.moveId())) {
            this.castStarted = cast.startTick();
            return true;
         } else {
            return false;
         }
      });
      s.waitFor(name + "_impact", GAME, 0.0F, 6.0F, mc -> mc.level.getGameTime() - this.castStarted >= 38L);
      s.action(
         name + "_landing",
         GAME,
         0.0F,
         (mc, log) -> {
            Vec3 impact = MoveHits.qaLastPath();
            HageQa.result(
               log,
               name + "_bolt_impact",
               impact != null && !impact.equals(this.previousImpact) && impact.distanceTo(face) < 0.3,
               "impact " + impact + ", target face " + face
            );
            HageQa.onServer(mc, p -> p.level().setBlockAndUpdate(block, this.oldBlock));
         }
      );
   }

   private static void checkTarget(Minecraft mc, ClientAudit.Script log, String name, BlockPos block, Vec3 face) throws Exception {
      boolean picked = mc.hitResult instanceof BlockHitResult hit
         && hit.getType() == Type.BLOCK
         && hit.getBlockPos().equals(block)
         && hit.getLocation().distanceTo(face) < 0.08;
      HageQa.result(log, name + "_pick", picked, "pick " + mc.hitResult + ", expected face " + face);
      Vec3 aim = HageQa.onServer(mc, p -> CloverCastService.aim(p, p.level()));
      HageQa.result(log, name + "_server_aim", aim.distanceTo(face) < 0.08, "server " + aim + ", expected " + face);
   }

   private static AbstractWidget widget(Screen screen, String key, Object... args) {
      String label = Component.translatable("blockclover.camera_setup." + key, args).getString();

      for (GuiEventListener child : screen.children()) {
         if (child instanceof AbstractWidget widget && widget.getMessage().getString().startsWith(label)) {
            return widget;
         }
      }

      throw new IllegalStateException("Missing camera setup control: " + label);
   }

   static void click(Minecraft mc, String key, Object... args) {
      Screen screen = mc.gui.screen();
      AbstractWidget widget = widget(screen, key, args);
      MouseButtonEvent event = new MouseButtonEvent(
         widget.getX() + widget.getWidth() / 2.0, widget.getY() + widget.getHeight() / 2.0, new MouseButtonInfo(0, 0)
      );
      if (!screen.mouseClicked(event, false)) {
         throw new IllegalStateException("Inactive camera setup control: " + key);
      } else {
         screen.mouseReleased(event);
      }
   }

   private static void slider(Minecraft mc, String key, int stepsFromMin) {
      click(mc, key);
      ClientAudit.Script.press(mc, 268);

      for (int i = 0; i < stepsFromMin; i++) {
         ClientAudit.Script.press(mc, 262);
      }
   }
}
