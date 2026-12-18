package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.audio.CloverCombatMusic;
import com.blockclover.client.audio.CloverSceneMusic;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.character.CharacterRenderMode;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.magic.vfx.CloverPhaseArenas;
import com.blockclover.client.party.ClientParties;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.combat.FighterPhase;
import com.blockclover.party.PartyPayloads;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class PersonalFightClientScenario implements ClientQaScenario {
   private final String role = System.getProperty("blockclover.qa.role");
   private final Path dir = Path.of(System.getProperty("blockclover.qa.coordDir"));
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private long lastTrackingDiagnostic;

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 840L;
   }

   @Override
   public String description() {
      return "Personal road fights and boss ghosts, player " + this.role;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("launch_receipt", ANY, 0.0F, (mc, audit) -> Files.writeString(this.dir.resolve("loading" + this.role), "ok"));
      s.waitFor("title", ANY, 0.0F, 120.0F, mc -> mc.gui.overlay() == null && mc.gui.screen() instanceof TitleScreen);
      s.action(
         "join",
         ANY,
         0.0F,
         (mc, audit) -> {
            String host = System.getProperty("blockclover.qa.server");
            ConnectScreen.startConnecting(
               new TitleScreen(), mc, ServerAddress.parseString(host), new ServerData("Personal fights QA", host, Type.OTHER), false, null
            );
         }
      );
      s.waitFor(
         "four_real_clients",
         ANY,
         0.0F,
         300.0F,
         mc -> mc.player != null && mc.level != null && !mc.hasSingleplayerServer() && Files.exists(this.dir.resolve("members"))
      );
      s.action("camera", ANY, 0.0F, (mc, audit) -> {
         if (mc.gui.screen() != null) {
            mc.gui.setScreen(null);
         }

         CloverTaskCamera.setQaAllowFirstPerson(true);
         CharacterRenderMode.set(CharacterRenderMode.FULL);
         mc.options.setCameraType(this.role.equals("B") ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
         mc.options.fov().set(72);
         audit.log("Camera=" + mc.options.getCameraType() + ", shaderPackInUse=" + CharacterOutline.shaderPackInUse());
         if (Boolean.parseBoolean(System.getenv("CLOVER_QA_SHADERS_ENABLED")) && !CharacterOutline.shaderPackInUse()) {
            audit.fail("Shader pack requested but inactive");
         }
      });
      if ("A".equals(this.role)) {
         s.action("invite_b", ANY, 0.0F, (mc, audit) -> this.action(PartyPayloads.Action.INVITE, 1));
      } else if ("B".equals(this.role)) {
         s.waitFor(
            "receive_invite", ANY, 0.0F, 40.0F, mc -> ClientParties.invites().stream().anyMatch(invite -> invite.incoming() && invite.id().equals(this.id(0)))
         );
         s.action("accept_a", ANY, 0.0F, (mc, audit) -> this.action(PartyPayloads.Action.ACCEPT, 0));
      }

      if (Boolean.parseBoolean(System.getenv("CLOVER_QA_FINAL_KNIGHT_PARTY"))) {
         this.trial(s);
      } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_SPAR_PARTY_DEATH"))) {
         this.sparPartyDeath(s);
      } else {
         this.view(s, "road");
         if (this.role.equals("A")) {
            s.waitFor("outside_gate", ANY, 0.0F, 160.0F, mc -> Files.exists(this.dir.resolve("gate_outside")) && !ClientFightGroups.hasArena());
            s.action("gate_clear", ANY, 0.0F, (mc, audit) -> this.ack("gate_clear"));
            s.waitFor("approaching_gate", ANY, 0.0F, 40.0F, mc -> Files.exists(this.dir.resolve("gate_approach")) && ClientFightGroups.hasArena());
            s.action("face_gate", ANY, 0.0F, (mc, audit) -> {
               CloverTaskCamera.setQaAllowFirstPerson(true);
               mc.options.setCameraType(CameraType.FIRST_PERSON);
               if (mc.gui.screen() != null) {
                  mc.gui.setScreen(null);
               }
            });
            s.check("first_person_gate_camera", ANY, 0.5F, mc -> mc.options.getCameraType().isFirstPerson());

            for (int i = 0; i < 12; i++) {
               if (i == 1) {
                  s.action("approach_gate", ANY, 1.0F + i * 0.25F, (mc, audit) -> mc.options.keyUp.setDown(true));
               }

               if (i == 7) {
                  s.action("stop_at_gate", ANY, 1.0F + i * 0.25F, (mc, audit) -> mc.options.keyUp.setDown(false));
               }

               s.capture("gate_" + String.format("%02d", i), ANY, 1.0F + i * 0.25F);
            }

            s.action("gate_receipt", ANY, 4.0F, (mc, audit) -> this.ack("gate"));
         }

         this.view(s, "boss");
         if ("A".equals(this.role)) {
            s.waitFor("kick_requested", ANY, 0.0F, 40.0F, mc -> Files.exists(this.dir.resolve("kick")));
            s.action("kick_partner_during_boss", ANY, 0.0F, (mc, audit) -> this.action(PartyPayloads.Action.KICK, 1));
         }

         this.view(s, "split");
         s.waitFor("regroup_requested", ANY, 0.0F, 60.0F, mc -> Files.exists(this.dir.resolve("regroup")));
         if (this.role.equals("C")) {
            s.action("start_second_party", ANY, 0.0F, (mc, audit) -> this.action(PartyPayloads.Action.INVITE, 3));
         }

         if (this.role.equals("D")) {
            this.accept(s, 2, "join_second_party");
         }

         this.view(s, "teams");
         s.waitFor("end_of_team_bout", ANY, 0.0F, 180.0F, mc -> Files.exists(this.dir.resolve("depart")));
         if ("C".equals(this.role)) {
            s.action("disconnect_in_boss", ANY, 0.0F, (mc, audit) -> mc.disconnectFromWorld(Component.empty()));
            s.waitFor("logout_observed", ANY, 0.0F, 60.0F, mc -> mc.level == null && Files.exists(this.dir.resolve("reconnect")));
            s.check(
               "old_world_clears_arena",
               ANY,
               0.0F,
               mc -> !ClientFightGroups.hasArena()
                  && this.lines("teamsC").stream().noneMatch(line -> ClientFightGroups.hasGhost(Integer.parseInt(line.split(" ")[0])))
            );
            s.action(
               "reconnect_in_boss",
               ANY,
               0.0F,
               (mc, audit) -> {
                  String host = System.getProperty("blockclover.qa.server");
                  ConnectScreen.startConnecting(
                     new TitleScreen(), mc, ServerAddress.parseString(host), new ServerData("Personal fights QA", host, Type.OTHER), false, null
                  );
               }
            );
            s.waitFor("second_join", ANY, 0.0F, 90.0F, mc -> mc.level != null && mc.player != null && mc.player.isAlive());
            s.action("rejoined", ANY, 0.0F, (mc, audit) -> Files.writeString(this.dir.resolve("rejoinedC"), "ok"));
         } else if ("D".equals(this.role)) {
            s.waitFor("died_in_boss", ANY, 0.0F, 75.0F, mc -> mc.player != null && mc.player.isDeadOrDying());
            s.action("respawn", ANY, 1.2F, (mc, audit) -> mc.player.respawn());
            s.waitFor("respawn_ready", ANY, 0.0F, 90.0F, mc -> mc.level != null && mc.player != null && mc.player.isAlive());
            s.action("respawned", ANY, 0.0F, (mc, audit) -> Files.writeString(this.dir.resolve("respawnedD"), "ok"));
         }

         if (this.role.equals("A") || this.role.equals("B")) {
            s.waitFor("next_bout_reinvite", ANY, 0.0F, 120.0F, mc -> Files.exists(this.dir.resolve("reinvite")));
            if (this.role.equals("A")) {
               s.action("invite_for_next_bout", ANY, 0.0F, (mc, audit) -> this.action(PartyPayloads.Action.INVITE, 1));
            } else {
               this.accept(s, 0, "rejoin_for_next_bout");
            }
         }

         s.waitFor(
            "leave_arena",
            ANY,
            0.0F,
            90.0F,
            mc -> Files.exists(this.dir.resolve("exit")) && mc.level != null && mc.level.dimension() == Level.OVERWORLD && !ClientFightGroups.hasArena()
         );
         s.waitFor(
            "all_travelers_regain_normal_bodies",
            ANY,
            0.0F,
            40.0F,
            mc -> mc.level != null && this.lines("exit").stream().mapToInt(Integer::parseInt).allMatch(id -> mc.level.getEntity(id) != null)
         );
         s.check("ghost_stream_cleared", ANY, 1.0F, mc -> {
            for (String line : this.lines("split" + this.role)) {
               if (ClientFightGroups.hasGhost(Integer.parseInt(line.split(" ")[0]))) {
                  return false;
               }
            }

            return true;
         });
         if (this.role.equals("A")) {
            PersonalFightVisualScenario.nearProbe(s, ANY);
         }

         s.action("exit_receipt", ANY, 1.0F, (mc, audit) -> this.ack("exit"));
         s.waitFor("server_done", ANY, 0.0F, 60.0F, mc -> Files.exists(this.dir.resolve("done")));
         s.done(ANY, 0.2F);
      }
   }

   private void trial(ClientAudit.Script s) {
      s.waitFor("trial_party_at_skull", ANY, 0.0F, 120.0F, mc -> Files.exists(this.dir.resolve("trial")));
      boolean outside = this.role.equals("C");
      s.waitFor("unobstructed_intro", ANY, 0.0F, 10.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.gui.screen() == null && mc.gui.overlay() == null;
      });
      s.action("frame_trial_intro", ANY, 0.0F, (mc, audit) -> {
         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.options.setCameraType(this.role.equals("B") ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
      });
      s.capture("awakening_intro", ANY, 1.6F);
      s.waitFor(
         "knight_visibility_phase_and_ghost",
         ANY,
         0.0F,
         75.0F,
         mc -> {
            List<String> ids = this.lines("trial");
            int boss = Integer.parseInt(ids.get(0));
            int peer = Integer.parseInt(ids.get(outside ? 1 : 2));
            if (mc.level == null) {
               return false;
            } else {
               boolean ghost = ClientFightGroups.hasGhost(peer) && mc.level.getEntity(peer) == null;
               Entity body = mc.level.getEntity(boss);
               CloverSceneMusic layer = CloverCombatMusic.sound("layer");
               int swords = CloverPhaseArenas.submittedSwords(boss);
               double dim = CloverPhaseArenas.dimWeight(boss);
               FighterPhase phase = body instanceof Mob mob ? FighterPhase.of(mob) : null;
               boolean visible = outside
                  ? body == null && swords == 0 && dim == 0.0 && layer == null
                  : phase != null
                     && phase.index() == 2
                     && phase.arena() != null
                     && phase.arena().swords() == 12
                     && mc.level.getGameTime() >= phase.arena().from()
                     && swords > 0
                     && dim > 0.0
                     && layer != null
                     && layer.gain() > 0.0F;
               long now = System.nanoTime();
               if (ghost && visible || now - this.lastTrackingDiagnostic > 5000000000L) {
                  s.log(
                     "Trial viewer "
                        + this.role
                        + " peer ghost="
                        + ghost
                        + ", boss tracked="
                        + (body != null)
                        + ", phase="
                        + (phase == null ? "none" : phase.index())
                        + ", swords drawn="
                        + swords
                        + ", arena dim="
                        + dim
                        + ", music layer="
                        + (layer == null ? "absent" : layer.gain())
                  );
                  this.lastTrackingDiagnostic = now;
               }

               return ghost && visible;
            }
         }
      );
      s.action(
         "trial_camera",
         ANY,
         0.0F,
         (mc, audit) -> {
            RoadQuestScenario.closeChapterCards(mc);
            CloverTaskCamera.setQaAllowFirstPerson(true);
            mc.options.setCameraType(this.role.equals("B") ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
            audit.log(
               "View " + mc.options.getCameraType() + ", shaders " + CharacterOutline.shaderPackInUse() + ", phase music events " + CloverCombatMusic.events()
            );
         }
      );
      s.waitFor("unobstructed_trial_view", ANY, 0.0F, 10.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.gui.screen() == null && mc.gui.overlay() == null;
      });

      for (int i = 0; i < 12; i++) {
         s.check("unobstructed_frame_" + i, ANY, i * 0.25F, mc -> mc.gui.screen() == null && mc.gui.overlay() == null);
         s.capture("trial_" + String.format("%02d", i), ANY, i * 0.25F);
      }

      s.action("trial_view_received", ANY, 3.0F, (mc, audit) -> this.ack("trial"));
      s.waitFor("verdict", ANY, 0.0F, 60.0F, mc -> Files.exists(this.dir.resolve("done")));
      s.done(ANY, 0.2F);
   }

   private void sparPartyDeath(ClientAudit.Script s) {
      s.waitFor("spar_victim_named", ANY, 0.0F, 300.0F, mc -> Files.exists(this.dir.resolve("victim")));
      boolean[] respawned = new boolean[]{false};
      s.waitFor("spar_down_notice", ANY, 0.0F, 60.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else {
            boolean victim = this.lines("victim").getFirst().equals(this.role);
            if (mc.player.isDeadOrDying()) {
               if (!respawned[0]) {
                  respawned[0] = true;
                  s.log("Died in the spar; respawning");
                  mc.player.respawn();
               }

               return false;
            } else {
               if (mc.gui.screen() instanceof DeathScreen) {
                  mc.gui.setScreen(null);
               }

               RoadQuestScenario.closeChapterCards(mc);
               return (!victim || respawned[0]) && QuestHud.hasLiveToastKind("spar_down");
            }
         }
      });
      s.action("spar_notice_seen", ANY, 0.0F, (mc, audit) -> {
         audit.log("spar_down notice seen by " + this.role + " (respawned=" + respawned[0] + ")");
         this.ack("spar");
      });
      s.waitFor("fresh_bout", ANY, 0.0F, 300.0F, mc -> Files.exists(this.dir.resolve("done")));
      s.done(ANY, 0.2F);
   }

   private void accept(ClientAudit.Script s, int host, String name) {
      s.waitFor(
         name + "_invite", ANY, 0.0F, 40.0F, mc -> ClientParties.invites().stream().anyMatch(invite -> invite.incoming() && invite.id().equals(this.id(host)))
      );
      s.action(name, ANY, 0.0F, (mc, audit) -> this.action(PartyPayloads.Action.ACCEPT, host));
   }

   private void view(ClientAudit.Script s, String phase) {
      String manifest = phase + this.role;
      s.waitFor(phase + "_staged", ANY, 0.0F, 160.0F, mc -> Files.exists(this.dir.resolve(manifest)) && mc.level != null);
      s.waitFor(phase + "_tracking_settled", ANY, 0.0F, 50.0F, mc -> this.matches(mc, manifest));
      if (!phase.equals("road")) {
         s.waitFor(phase + "_ghost_and_gate_drawn", ANY, 0.0F, 40.0F, mc -> ClientFightGroups.drewGhostAndBarrier());
      }

      s.check(phase + "_stable_visibility", ANY, 1.5F, mc -> this.matches(mc, manifest) && ClientFightGroups.hasArena() != phase.equals("road"));
      s.action(phase + "_view", ANY, 1.5F, (mc, audit) -> {
         if (mc.gui.screen() != null) {
            mc.gui.setScreen(null);
         }

         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.options.setCameraType(this.role.equals("B") ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
         audit.log(manifest + " " + this.lines(manifest));
      });
      s.check(
         phase + "_camera", ANY, 1.9F, mc -> mc.options.getCameraType() == (this.role.equals("B") ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON)
      );

      for (int frame = 0; frame < 12; frame++) {
         float time = 2.0F + frame * 0.25F;
         if (frame == 2) {
            s.action(phase + "_walk", ANY, time, (mc, audit) -> mc.options.keyLeft.setDown(true));
         }

         if (frame == 5) {
            s.action(phase + "_turn", ANY, time, (mc, audit) -> {
               mc.options.keyLeft.setDown(false);
               mc.options.keyRight.setDown(true);
            });
         }

         if (frame == 8) {
            s.action(phase + "_stop", ANY, time, (mc, audit) -> mc.options.keyRight.setDown(false));
         }

         s.capture(phase + "_" + String.format("%02d", frame), ANY, time);
      }

      s.action(phase + "_receipt", ANY, 5.1F, (mc, audit) -> this.ack(phase));
   }

   private boolean matches(Minecraft mc, String manifest) {
      if (mc.level == null) {
         return false;
      } else {
         for (String line : this.lines(manifest)) {
            String[] fields = line.split(" ");
            int entity = Integer.parseInt(fields[0]);
            boolean body = mc.level.getEntity(entity) != null;
            boolean ghost = ClientFightGroups.hasGhost(entity);
            if (body != fields[1].equals("body")
               || ghost != fields[1].equals("ghost")
               || ghost && !ClientFightGroups.matchesGhostLook(entity, Long.parseLong(fields[2]), Float.parseFloat(fields[3]))) {
               long now = System.nanoTime();
               if (now - this.lastTrackingDiagnostic > 5000000000L) {
                  BlockClover.LOGGER
                     .info(
                        "Personal fight QA {} waiting for actor {}: expected {}, body {}, ghost {}, arena {}",
                        new Object[]{manifest, entity, fields[1], body, ghost, ClientFightGroups.hasArena()}
                     );
                  this.lastTrackingDiagnostic = now;
               }

               return false;
            }
         }

         return true;
      }
   }

   private List<String> lines(String name) {
      try {
         return Files.readAllLines(this.dir.resolve(name));
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private UUID id(int player) {
      return UUID.fromString(this.lines("members").get(player));
   }

   private void action(PartyPayloads.Action action, int target) {
      ClientPacketDistributor.sendToServer(PartyPayloads.ActionPayload.of(action, this.id(target)), new CustomPacketPayload[0]);
   }

   private void ack(String phase) {
      try {
         Files.writeString(this.dir.resolve(phase + this.role + ".ack"), "ok");
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }
}
