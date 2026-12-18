package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverShoulderCamera;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.party.ClientParties;
import com.blockclover.client.party.PartyFrames;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.client.ui.hud.HudVitalsModel;
import com.blockclover.client.ui.hud.HudVitalsPaint;
import com.blockclover.combat.Combat;
import com.blockclover.party.PartyPayloads;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.mojang.blaze3d.platform.Window;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class GroupScalingClientScenario implements ClientQaScenario {
   private final Path dir = Path.of(System.getProperty("blockclover.qa.coordDir"));
   private final boolean helper = "B".equals(System.getProperty("blockclover.qa.role"));
   private final boolean observer = "C".equals(System.getProperty("blockclover.qa.role"));
   private int savedWidth;
   private int savedHeight;
   private int savedGuiScale;

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 2200L;
   }

   @Override
   public String description() {
      return "Live group scaling on a dedicated server";
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<ClientAudit.AnyScreen> any = ClientAudit.AnyScreen.class;
      script.waitFor("launch_ready", any, 0.0F, 90.0F, mc -> mc.gui.overlay() == null && mc.gui.screen() instanceof TitleScreen);
      script.action(
         "join",
         any,
         0.0F,
         (mc, audit) -> {
            String host = System.getProperty("blockclover.qa.server");
            ConnectScreen.startConnecting(
               new TitleScreen(), mc, ServerAddress.parseString(host), new ServerData("Clover group scaling QA", host, Type.OTHER), false, null
            );
         }
      );
      script.waitFor("dedicated_world", any, 0.0F, 120.0F, mc -> mc.player != null && mc.level != null && !mc.hasSingleplayerServer());
      if (this.observer) {
         this.waitSignal(script, "observer_in_private_fight_area");
         script.check("outsider_cannot_see_private_boar", any, 1.0F, mc -> {
            for (Entity actor : mc.level.entitiesForRendering()) {
               if ("boar".equals(Combat.kitOf(actor))) {
                  return false;
               }
            }

            return true;
         });
         this.signal(script, "observed_private");
         this.waitSignal(script, "release_c");
         script.done(any, 0.2F);
      } else {
         if (this.helper) {
            this.waitSignal(script, "private_fixture");
            this.helperViews(script, "base");
            this.signal(script, "helper_baseline");
            this.respondToInvite(script, "one");
            this.waitSignal(script, "mentor_checked");
            script.waitFor(
               "owner_synced_level_9", any, 0.0F, 90.0F, mc -> mc.player != null && (Integer)mc.player.getData(CloverAttachments.FIGHTING_LEVEL) == 9
            );
            this.helperViews(script, "synced");
            this.hudMultiScaleViews(script);
            this.waitSignal(script, "target_view_complete");
            script.action("leave_party", any, 0.0F, (mc, audit) -> {
               mc.gui.setScreen(null);
               this.send(PartyPayloads.Action.LEAVE, "CloverQaB");
            });
            this.signal(script, "left_party");
            this.waitSignal(script, "invite_two");
            script.waitFor("level_restored", any, 0.0F, 60.0F, mc -> mc.player != null && (Integer)mc.player.getData(CloverAttachments.FIGHTING_LEVEL) == 0);
            this.respondToInvite(script, "two");
            this.waitSignal(script, "exit_public_party");
            script.action("leave_public_fight_party", any, 0.0F, (mc, audit) -> this.send(PartyPayloads.Action.LEAVE, "CloverQaB"));
            this.waitSignal(script, "release_b");
         } else {
            script.waitFor("boss_fixture_ready", any, 0.0F, 120.0F, mc -> Files.exists(this.dir.resolve("launch_b.txt")));
            script.check("solo_level_untouched", any, 0.0F, mc -> mc.player != null && (Integer)mc.player.getData(CloverAttachments.FIGHTING_LEVEL) == 0);
            script.capture("group_scaling_solo", any, 0.25F);
            this.waitSignal(script, "private_fixture");
            this.targetView(script, "base");
            this.invite(script, "one");
            this.waitSignal(script, "mentor_checked");
            this.targetView(script, "synced");
            this.signal(script, "target_view_complete");
            this.invite(script, "two");
            this.waitSignal(script, "complete");
         }

         this.signal(script, this.helper ? "b_finished" : "a_finished");
         script.done(any, 0.2F);
      }
   }

   private void helperViews(ClientAudit.Script script, String state) {
      Class<ClientAudit.AnyScreen> any = ClientAudit.AnyScreen.class;
      script.waitFor("owner_in_frame_" + state, any, 0.0F, 30.0F, mc -> mc.level != null && mc.level.getPlayerByUUID(this.id("CloverQaA")) != null);
      script.action("aim_first_person_" + state, any, 0.0F, (mc, audit) -> {
         mc.gui.setScreen(null);
         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         this.aimAtPartner(mc, "CloverQaA");
      });
      script.check("first_person_camera_" + state, any, 0.2F, mc -> mc.options.getCameraType() == CameraType.FIRST_PERSON && mc.getCameraEntity() == mc.player);
      script.capture("helper_first_person_" + state, any, 0.2F);
      script.action("right_shoulder_" + state, any, 0.0F, (mc, audit) -> {
         CloverShoulderCamera.setQaDisableShoulder(false);
         CloverClientConfig.previewFraming(CloverClientConfig.Framing.DEFAULTS);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
      script.check("right_shoulder_camera_" + state, any, 0.3F, mc -> CloverShoulderCamera.applies(mc.player) && CloverClientConfig.shoulderOffset() > 0.0);
      script.capture("helper_third_person_" + state, any, 0.4F);
      script.action("set_side_camera_" + state, any, 0.0F, (mc, audit) -> {
         Vec3 from = mc.player.position();
         Vec3 to = this.partner(mc, "CloverQaA").position();
         Vec3 across = to.subtract(from).multiply(1.0, 0.0, 1.0).normalize();
         Vec3 focus = from.lerp(to, 0.5).add(0.0, 1.0, 0.0);
         Vec3 eye = focus.add(new Vec3(-across.z, 0.0, across.x).scale(4.0 + from.distanceTo(to) * 0.8)).add(0.0, 2.0, 0.0);
         float[] rotation = CloverAimMath.rotation(focus.subtract(eye));
         ArmorStand camera = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
         camera.snapTo(eye.x, eye.y - camera.getEyeHeight(), eye.z, rotation[0], rotation[1]);
         camera.setYHeadRot(rotation[0]);
         camera.yRotO = rotation[0];
         camera.xRotO = rotation[1];
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.setCameraEntity(camera);
      });
      script.check("side_camera_" + state, any, 0.2F, mc -> mc.getCameraEntity() instanceof ArmorStand);
      script.capture("helper_side_" + state, any, 0.3F);
      script.action("return_to_owner_camera_" + state, any, 0.0F, (mc, audit) -> restoreCamera(mc));
      this.partyPage(script, state);
   }

   private void hudMultiScaleViews(ClientAudit.Script script) {
      Class<ClientAudit.AnyScreen> any = ClientAudit.AnyScreen.class;
      script.action("hud_multiscale_prepare", any, 0.0F, (mc, audit) -> {
         mc.gui.setScreen(null);
         this.savedWidth = mc.getWindow().getWidth();
         this.savedHeight = mc.getWindow().getHeight();
         this.savedGuiScale = (Integer)mc.options.guiScale().get();
         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         this.aimAtPartner(mc, "CloverQaA");
      });
      this.hudScales(script, "points", true);
      this.signal(script, "hud_points_done");
      this.waitSignal(script, "hud_no_points_ready");
      script.waitFor(
         "hud_unspent_zero_synced",
         any,
         0.0F,
         30.0F,
         mc -> mc.player != null
            && CloverStats.stats(mc.player).unspent(CloverStats.table()) == 0
            && CloverHudLayers.paintedVitals() != null
            && HudVitalsPaint.extraStrip(CloverHudLayers.paintedVitals()) == 0
      );
      this.hudScales(script, "nopoints", false);
      this.signal(script, "hud_no_points_done");
      this.waitSignal(script, "hud_points_restored");
      script.action("hud_multiscale_restore", any, 0.0F, (mc, audit) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight);
         mc.options.guiScale().set(this.savedGuiScale);
         mc.resizeGui();
         restoreCamera(mc);
      });
      script.waitFor(
         "hud_multiscale_window_restored",
         any,
         0.0F,
         10.0F,
         mc -> mc.getWindow().getWidth() == this.savedWidth && mc.getWindow().getHeight() == this.savedHeight
      );
   }

   private void hudScales(ClientAudit.Script script, String tag, boolean withPoints) {
      Class<ClientAudit.AnyScreen> any = ClientAudit.AnyScreen.class;
      int w = 1920;
      int h = 1080;
      int expectedExtra = withPoints ? 16 : 0;

      for (int scale : new int[]{2, 3, 4}) {
         String name = "helper_hud_synced_" + tag + "_gui" + scale;
         script.action(name + "_set", any, 0.0F, (mc, audit) -> {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h);
            mc.options.guiScale().set(scale);
            mc.resizeGui();
         });
         script.waitFor(
            name + "_ready",
            any,
            0.25F,
            10.0F,
            mc -> {
               Window win = mc.getWindow();
               HudVitalsModel v = CloverHudLayers.paintedVitals();
               int wantScale = Math.min(scale, Math.min(win.getWidth() / 320, win.getHeight() / 240));
               return win.getWidth() >= 1280
                  && win.getHeight() >= 960
                  && win.getGuiScale() == wantScale
                  && v != null
                  && v.fightingTag() != null
                  && HudVitalsPaint.extraStrip(v) == expectedExtra
                  && CloverHudLayers.vitalsRect().h() == 80 + expectedExtra
                  && PartyFrames.rect() != null
                  && PartyFrames.rect().x() >= CloverHudLayers.vitalsRect().x() + CloverHudLayers.vitalsRect().w();
            }
         );
         script.action(
            name + "_log",
            any,
            0.0F,
            (mc, audit) -> {
               Window win = mc.getWindow();
               CloverHudLayers.Rect rect = CloverHudLayers.vitalsRect();
               script.log(
                  name
                     + ": "
                     + win.getWidth()
                     + "x"
                     + win.getHeight()
                     + " guiScale="
                     + win.getGuiScale()
                     + " vitalsRect="
                     + rect
                     + " partyRect="
                     + PartyFrames.rect()
               );
            }
         );
         script.check(
            name + "_layout",
            any,
            0.1F,
            mc -> {
               Window win = mc.getWindow();
               HudVitalsModel v = CloverHudLayers.paintedVitals();
               CloverHudLayers.Rect rect = CloverHudLayers.vitalsRect();
               boolean pointsOk = withPoints ? !v.tags().isEmpty() : v.tags().isEmpty();
               return win.getGuiScale() == scale
                  && pointsOk
                  && "FIGHTING AS LEVEL 9".equals(v.fightingTag().text())
                  && HudVitalsPaint.extraStrip(v) == expectedExtra
                  && rect.h() == 80 + expectedExtra
                  && PartyFrames.rect() != null
                  && PartyFrames.rect().x() >= rect.x() + rect.w();
            }
         );
         script.capture(name, any, 0.15F);
      }
   }

   private void targetView(ClientAudit.Script script, String state) {
      Class<ClientAudit.AnyScreen> any = ClientAudit.AnyScreen.class;
      script.waitFor("helper_in_target_view_" + state, any, 0.0F, 30.0F, mc -> mc.level != null && mc.level.getPlayerByUUID(this.id("CloverQaB")) != null);
      script.action("face_helper_" + state, any, 0.0F, (mc, audit) -> {
         mc.gui.setScreen(null);
         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         this.aimAtPartner(mc, "CloverQaB");
      });
      script.check(
         "target_level_untouched_" + state,
         any,
         0.2F,
         mc -> mc.player != null && (Integer)mc.player.getData(CloverAttachments.FIGHTING_LEVEL) == 0 && mc.options.getCameraType() == CameraType.FIRST_PERSON
      );
      script.capture("owner_target_" + state, any, 0.3F);
      script.action("restore_target_camera_" + state, any, 0.0F, (mc, audit) -> restoreCamera(mc));
   }

   private Player partner(Minecraft mc, String user) {
      Player peer = mc.level.getPlayerByUUID(this.id(user));
      if (peer == null) {
         throw new IllegalStateException("Camera subject left the scene: " + user);
      } else {
         return peer;
      }
   }

   private void aimAtPartner(Minecraft mc, String user) {
      float[] rotation = CloverAimMath.rotation(this.partner(mc, user).getEyePosition().subtract(mc.player.getEyePosition()));
      mc.player.setYRot(rotation[0]);
      mc.player.setXRot(rotation[1]);
      mc.player.setYHeadRot(rotation[0]);
      mc.player.yRotO = rotation[0];
      mc.player.xRotO = rotation[1];
   }

   private static void restoreCamera(Minecraft mc) {
      mc.setCameraEntity(mc.player);
      mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      CloverClientConfig.clearFramingPreview();
      CloverTaskCamera.setQaAllowFirstPerson(false);
   }

   private void invite(ClientAudit.Script script, String round) {
      this.waitSignal(script, "invite_" + round);
      script.action("invite_helper_" + round, ClientAudit.AnyScreen.class, 0.0F, (mc, audit) -> this.send(PartyPayloads.Action.INVITE, "CloverQaB"));
      this.signal(script, "invited_" + round);
   }

   private void respondToInvite(ClientAudit.Script script, String round) {
      this.waitSignal(script, "invited_" + round);
      script.waitFor(
         "invite_received_" + round,
         ClientAudit.AnyScreen.class,
         0.0F,
         30.0F,
         mc -> ClientParties.invites().stream().anyMatch(invite -> invite.incoming() && invite.id().equals(this.id("CloverQaA")))
      );
      script.action("accept_invite_" + round, ClientAudit.AnyScreen.class, 0.0F, (mc, audit) -> this.send(PartyPayloads.Action.ACCEPT, "CloverQaA"));
   }

   private UUID id(String user) {
      try {
         return UUID.fromString(Files.readString(this.dir.resolve(user + ".uuid")).trim());
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private void send(PartyPayloads.Action action, String user) {
      ClientPacketDistributor.sendToServer(PartyPayloads.ActionPayload.of(action, this.id(user)), new CustomPacketPayload[0]);
   }

   private void partyPage(ClientAudit.Script script, String state) {
      script.action("open_party_" + state, ClientAudit.AnyScreen.class, 0.0F, (mc, audit) -> {
         CloverStatSheetScreen sheet = new CloverStatSheetScreen();
         mc.gui.setScreen(sheet);
         sheet.setTab("party");
      });
      script.capture("helper_party_" + state, CloverStatSheetScreen.class, 0.4F);
      script.action("close_party_" + state, CloverStatSheetScreen.class, 0.0F, (mc, audit) -> mc.gui.setScreen(null));
   }

   private void waitSignal(ClientAudit.Script script, String name) {
      int seconds = !name.equals("complete") && !name.equals("exit_public_party") ? 600 : 1500;
      script.waitFor(name, ClientAudit.AnyScreen.class, 0.0F, seconds, mc -> {
         if (Files.exists(this.dir.resolve("failure.txt"))) {
            throw new IllegalStateException("Dedicated server failed");
         } else {
            return Files.exists(this.dir.resolve(name));
         }
      });
   }

   private void signal(ClientAudit.Script script, String name) {
      script.action(name, ClientAudit.AnyScreen.class, 0.0F, (mc, audit) -> {
         try {
            Files.writeString(this.dir.resolve(name), "ok");
         } catch (IOException var5) {
            throw new UncheckedIOException(var5);
         }
      });
   }
}
