package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonySite;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.ceremony.CeremonyDirector;
import com.blockclover.client.ceremony.CeremonyVisuals;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.exam.ClientKikka;
import com.blockclover.client.exam.KikkaCast;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestDialoguePayload;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov;
import net.neoforged.neoforge.common.NeoForge;

public final class CutsceneCastScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Vec3 AISLE = CeremonySite.toWorld(new Vec3(21.85, 4.0, 37.75));
   private ResourceKey<Level> dimension;
   private Vec3 home;
   private GameType mode;
   private float yaw;
   private float pitch;
   private CameraType perspective;
   private boolean inspectBeard;
   private boolean jointedPlayer;
   private Vec3 openingEye;
   private int veiled = -1;

   @Override
   public String description() {
      return "Inspect the tower and Kikka performances in their native cutscenes";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   private void playerDrawn(Pre<?> event) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null && ((AvatarRenderState)event.getRenderState()).id == self.getId()) {
         this.jointedPlayer = ((AvatarRenderState)event.getRenderState()).getRenderData(CharacterRenderer.COMBO_ONE) != null;
      }
   }

   @Override
   public void build(ClientAudit.Script script) {
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::playerDrawn);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ComputeFov.class, event -> {
         if (this.inspectBeard && ClientCeremony.active()) {
            event.setFOV(18.0F);
         }
      });
      script.action("enter_tower", GAME, 0.0F, (mc, audit) -> {
         this.perspective = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, player -> {
            this.dimension = player.level().dimension();
            this.home = player.position();
            this.yaw = player.getYRot();
            this.pitch = player.getXRot();
            this.mode = player.gameMode();
            return null;
         });
         stage(mc, AISLE);
      });
      script.waitFor("settled_tower", GAME, 0.0F, 65.0F, HageQa.settled(AISLE.x, AISLE.z, 2));
      script.action("arm_reward_free_visit", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, player -> CloverCeremony.preview(player, 3)));
      script.waitFor(
         "assembled_congregation",
         GAME,
         0.0F,
         30.0F,
         mc -> ClientCeremony.state() != null
            && ClientCeremony.state().preview()
            && CeremonyVisuals.lastCastCount() == 24
            && "ue_npc_idle_2".equals(CeremonyVisuals.lastTake(1))
      );
      script.action("inspect_waiting_participant", GAME, 0.0F, (mc, audit) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
      script.waitFor(
         "third_person_player_is_the_games_own_and_jointed",
         GAME,
         0.0F,
         15.0F,
         mc -> ClientCeremony.inHall() && CeremonyVisuals.lastCastCount() == 24 && this.jointedPlayer
      );
      script.capture("third_person_participant", GAME, 0.0F);
      script.action("resume_walk_in_view", GAME, 0.0F, (mc, audit) -> mc.options.setCameraType(CameraType.FIRST_PERSON));
      script.waitFor("first_person_hides_own_body", GAME, 0.0F, 8.0F, mc -> CeremonyVisuals.lastCastCount() == 24);
      script.action("talk_to_friend", GAME, 0.0F, (mc, audit) -> {
         InteractionKeyMappingTriggered interaction = ClientHooks.onClickInput(1, mc.options.keyUse, InteractionHand.MAIN_HAND);
         HageQa.result(audit, "native_use_at_aisle", interaction.isCanceled(), "Entrance friend claimed the player's use");
      });
      script.waitFor("friend_submits_wave", GAME, 0.0F, 15.0F, mc -> ClientCeremony.conversing() && "ue_npc_wave_3".equals(CeremonyVisuals.lastTake(2)));
      script.capture("entrance_friend", GAME, 0.45F);
      script.action("film_in_third_person", GAME, 0.0F, (mc, audit) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
      script.action("stand_for_ceremony", GAME, 0.0F, (mc, audit) -> stage(mc, CeremonySite.MARK));
      script.waitFor("opening_starts", GAME, 0.0F, 35.0F, mc -> {
         CeremonyDirector.Frame frame = ClientCeremony.active() ? ClientCeremony.currentFrame() : null;
         this.openingEye = frame == null ? null : frame.eye();
         return frame != null && ClientCeremony.seconds(0.0F) < 0.5;
      });
      towerFrame(script, "opening_first_look", 0.2);
      towerFrame(script, "opening_climbs", 0.8);
      towerFrame(script, "opening_clear", 1.5);
      script.check(
         "opening_is_over_the_crowd",
         GAME,
         0.0F,
         mc -> {
            Vec3 eye = ClientCeremony.currentFrame().eye();
            return ClientCeremony.seconds(0.0F) < 2.5
               && eye.y >= 7.09
               && eye.x == this.openingEye.x
               && eye.z == this.openingEye.z
               && CeremonyVisuals.lastCastCount() < 25;
         }
      );
      towerFrame(script, "drouot_platform", 4.15);
      script.action(
         "check_waiting_cast",
         GAME,
         0.0F,
         (mc, audit) -> {
            Set<String> idles = new HashSet<>();
            int waiting = 0;

            for (int i = 0; i < 25; i++) {
               String take = CeremonyVisuals.lastTake(i);
               if (take != null && !take.isEmpty()) {
                  waiting++;
                  if (take.startsWith("ue_npc_idle_")) {
                     idles.add(take);
                  }
               }
            }

            HageQa.result(
               audit,
               "sage_low_arm_idle",
               "ue_npc_idle_2".equals(CeremonyVisuals.lastTake(1)),
               "Drouot drew " + CeremonyVisuals.lastTake(1) + " at " + ClientCeremony.seconds(0.0F)
            );
            HageQa.result(
               audit, "each_waiting_role_performs", waiting == 25 && idles.size() == 5 && CeremonyVisuals.lastCastCount() == 25, waiting + " actors, " + idles
            );
            this.inspectBeard = true;
         }
      );
      towerFrame(script, "drouot_beard_inspection", 4.9);
      script.action("restore_scene_lens", GAME, 0.0F, (mc, audit) -> this.inspectBeard = false);
      towerFrame(script, "drouot_invitation", 8.65);
      script.check(
         "one_drouot_on_the_platform",
         GAME,
         0.0F,
         mc -> mc.level
            .getEntitiesOfClass(
               CloverPerson.class, mc.player.getBoundingBox().inflate(64.0), person -> person.npcId().equals("drouot") && !person.isInvisible()
            )
            .isEmpty()
      );
      script.check("invitation_uses_talking_take", GAME, 0.0F, mc -> "ue_npc_talking_1".equals(CeremonyVisuals.lastTake(1)));
      towerFrame(script, "congregation", 16.2);
      towerFrame(script, "first_reader", 21.4);
      towerFrame(script, "participant_receives", 24.88);
      script.check(
         "hands_return_to_the_book",
         GAME,
         0.0F,
         mc -> CeremonyVisuals.lastBookCount() == 24 && CeremonyVisuals.lastTake(0).isEmpty() && ClientCeremony.showPlayer()
      );
      script.waitFor("tower_hands_back", ClientAudit.AnyScreen.class, 0.0F, 12.0F, mc -> !ClientCeremony.active());
      HageQa.putAwayReveal(script, "tower");
      script.action(
         "return_to_flat",
         GAME,
         0.0F,
         (mc, audit) -> {
            mc.options.setCameraType(this.perspective);
            HageQa.onServer(
               mc,
               player -> {
                  player.setGameMode(this.mode);
                  return player.teleportTo(
                     player.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true
                  );
               }
            );
         }
      );
      script.waitFor("home_dimension", GAME, 0.0F, 20.0F, mc -> mc.level != null && mc.level.dimension() == this.dimension);
      script.action("talk_to_a_veiled_drouot", GAME, 0.0F, (mc, audit) -> this.veiled = HageQa.onServer(mc, player -> {
         CloverPerson person = CloverNpcs.spawnPerson(player.level(), "drouot", player.position().add(0.0, 0.0, 3.0), 180.0F, true);
         person.setInvisible(true);
         return person.getId();
      }));
      script.waitFor("veiled_drouot_arrives", GAME, 0.0F, 10.0F, mc -> mc.level.getEntity(this.veiled) instanceof CloverPerson person && person.isInvisible());
      script.action(
         "veiled_drouot_box",
         GAME,
         3.0F,
         (mc, audit) -> {
            QuestUiQa.hold(true);
            QuestUiQa.dialogue(
               new QuestDialoguePayload(
                  1,
                  "drouot",
                  this.veiled,
                  "drouot",
                  "blockclover.prelude.npc.drouot",
                  "ceremony.blockclover.invitation",
                  List.of(new QuestDialoguePayload.Reply(0, "blockclover.prelude.ui.continue"))
               )
            );
         }
      );
      script.capture("veiled_drouot_portrait", GAME, 2.0F);
      script.action("veiled_drouot_leaves", GAME, 0.0F, (mc, audit) -> {
         QuestUiQa.hold(false);
         HageQa.onServer(mc, player -> {
            player.level().getEntity(this.veiled).discard();
            return null;
         });
      });
      kikka(script, "play arrival");
      script.waitFor(
         "street_actors_submit",
         GAME,
         0.0F,
         110.0F,
         mc -> "arrival".equals(ClientKikka.scene()) && ClientKikka.active() && KikkaCast.lastArticulatedPeople() > 0
      );
      script.capture("western_gate_cast", GAME, 0.0F);
      kikka(script, "stop");
      script.waitFor("arrival_releases_camera", GAME, 0.0F, 10.0F, mc -> !ClientKikka.active());
      kikka(script, "play arena");
      script.waitFor("arena_appears", GAME, 0.0F, 110.0F, mc -> "arena".equals(ClientKikka.scene()) && ClientKikka.active());
      arenaFrame(script, "arena_applicants", 1.25, "");
      script.check("submitted_applicant_rigs", GAME, 0.0F, mc -> KikkaCast.lastArticulatedPeople() > 1);
      arenaFrame(script, "fuegoleon_brow", 12.35, "ue_npc_salute");
      arenaFrame(script, "yami_greeting", 37.8, "ue_npc_wave_2");
      arenaFrame(script, "william_speaks", 41.5, "ue_npc_talking_1");
      arenaFrame(script, "waiting_field", 46.0, "");
      script.check("field_applicants_use_crowd_palette", GAME, 0.0F, mc -> KikkaCast.lastCrowdPeople() > 8);
      kikka(script, "stop");
      script.waitFor("arena_releases_camera", GAME, 0.0F, 10.0F, mc -> !ClientKikka.active() && ClientKikka.scene().isEmpty());
      script.done(GAME, 0.2F);
   }

   private static void stage(Minecraft mc, Vec3 at) throws Exception {
      HageQa.teleport(mc, at.x, at.y, at.z, -90.0F, 0.0F, GameType.ADVENTURE);
   }

   private static void towerFrame(ClientAudit.Script s, String name, double at) {
      s.waitFor(name + "_clock", GAME, 0.0F, 35.0F, mc -> ClientCeremony.active() && ClientCeremony.seconds(0.0F) >= at);
      s.capture(name, GAME, 0.0F);
   }

   private static void kikka(ClientAudit.Script s, String command) {
      s.action(command.replace(' ', '_'), GAME, 0.0F, (mc, audit) -> mc.player.connection.sendCommand("blockclover kikka " + command));
   }

   private static void arenaFrame(ClientAudit.Script s, String name, double at, String cue) {
      s.waitFor(name + "_clock", GAME, 0.0F, 40.0F, mc -> ClientKikka.active() && ClientKikka.seconds(0.0F) >= at);
      if (!cue.isEmpty()) {
         s.check(name + "_submitted", GAME, 0.0F, mc -> KikkaCast.lastCue(cue));
      }

      s.capture(name, GAME, 0.0F);
   }
}
