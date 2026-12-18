package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.RoadTrinketScreen;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.worldgen.HageWorld;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayer.RespawnConfig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;

public final class StoryCheckpointScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String TOWER = "prelude/m6";
   private static final String SENDOFF = "prelude/sep_sendoff";
   private static final String FOREST = "journey/forest_kin";
   private static final String WASHOUT = "journey/washout_cart";
   private static final String MILL = "journey/copperwood_watermill";
   private static final String PORTAL = "journey/west_portal";
   private static final String TEMPLE = "journey/muster_temple";
   private static final String ESCORT = "journey/overlook_escort";
   private static final String TUNNEL = "journey/stone_tunnel";
   private static final String GATE = "journey/kikka_gate";
   private static final Vec3 CHURCH = new Vec3(61.5, 73.0, 37.5);
   private StoryCheckpointScenario.Objective beforeDeath;
   private ServerPlayer oldBody;
   private QuestSave originalStory;
   private QuestSave churchStory;
   private PlayerStats originalStats;
   private RoadTrinkets.Collection originalLoot;
   private CloverPlayerGrimoire originalBooks;
   private CeremonyProgress originalCeremony;
   private CeremonyProgress originalAward;
   private final List<ItemStack> inventory = new ArrayList<>();
   private RespawnConfig originalSpawn;
   private ResourceKey<Level> originalDimension;
   private Vec3 originalPosition;
   private GameType originalMode;
   private float originalYaw;
   private float originalPitch;
   private boolean originalKeep;
   private boolean originalImmediate;
   private UUID traveler;
   private String trackedStep;

   @Override
   public String description() {
      return "Story checkpoint arrivals, deaths, saved-world reentry and independent travelers";
   }

   @Override
   public long timeoutSeconds() {
      return 520L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.action("prepare_survival_traveler", ClientAudit.InGame.class, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.originalStory = (QuestSave)p.getData(CloverQuests.QUEST_SAVE);
         this.originalStats = CloverStats.stats(p);
         this.originalLoot = RoadTrinkets.of(p);
         this.originalBooks = CloverPlayerGrimoire.of(p);
         this.originalCeremony = CloverCeremony.progress(p);
         this.originalAward = CloverCeremony.extraAward(p);

         for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            this.inventory.add(p.getInventory().getItem(i).copy());
         }

         this.originalSpawn = p.getRespawnConfig();
         this.originalDimension = p.level().dimension();
         this.originalPosition = p.position();
         this.originalMode = p.gameMode.getGameModeForPlayer();
         this.originalYaw = p.getYRot();
         this.originalPitch = p.getXRot();
         this.traveler = p.getUUID();
         ServerLevel hage = HageQa.hage(p);
         this.originalKeep = (Boolean)hage.getGameRules().get(GameRules.KEEP_INVENTORY);
         this.originalImmediate = (Boolean)hage.getGameRules().get(GameRules.IMMEDIATE_RESPAWN);
         hage.getGameRules().set(GameRules.KEEP_INVENTORY, true, hage.getServer());
         hage.getGameRules().set(GameRules.IMMEDIATE_RESPAWN, false, hage.getServer());
         p.setGameMode(GameType.SURVIVAL);
         p.setRespawnPosition(null, false);
         QuestQa.goTo(p, "yard");
         p.getInventory().clearContent();
         p.removeData(CloverAttachments.BOUND_GRIMOIRES);
         CloverCeremony.qaRestore(p, CeremonyProgress.NEW);
         CloverStats.set(p, this.originalStats.withGrimoire("none").withProgress(1, 0L));
         QuestQa.reset(p);
         CloverStats.setRace(p, "human", "commoner");
         QuestQa.start(p, "prelude/m6");
         return null;
      }));
      this.death(script, "before_tower", "prelude/m6", new Vec3(196.5, 107.0, -200.5));
      arrival(script, "prelude/m6", "s6", "church_door", null);
      this.death(script, "church", "prelude/m1", CHURCH);
      script.action("save_church_traveler_and_prepare_sendoff", ANY, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.churchStory = (QuestSave)p.getData(CloverQuests.QUEST_SAVE);
         QuestQa.month(p, "september");
         QuestQa.complete(p, "prelude/sep_inspect");
         QuestQa.complete(p, "prelude/sep_final_trial");
         CloverStats.setLevel(p, 9);
         return null;
      }));
      arrival(script, "prelude/sep_sendoff", "s6", "east_gate", null);
      this.deathAtSite(script, "sendoff", "journey/forest_kin", "east_gate");
      arrival(script, "journey/forest_kin", "exit", "road_forest_exit", null);
      this.deathAtSite(script, "forest_exit", "journey/washout_cart", "road_forest_exit");
      complete(script, "journey/washout_cart");
      arrival(script, "journey/copperwood_watermill", "village", "road_mill_village", "request");
      this.deathAtSite(script, "copperwood", "journey/copperwood_watermill", "road_mill_village");
      complete(script, "journey/copperwood_watermill");
      arrival(script, "journey/west_portal", "detour", "road_portal_west_portal", "threshold");
      this.deathAtSite(script, "west_portal", "journey/west_portal", "road_portal_west_portal");
      arrival(script, "journey/west_portal", "crossing", "road_portal_exit", null);
      this.deathAtSite(script, "portal_exit", "journey/muster_temple", "road_portal_exit");
      arrival(script, "journey/muster_temple", "ascent", "road_temple_return", null);
      this.deathAtSite(script, "upper_muster", "journey/overlook_escort", "road_temple_return");
      complete(script, "journey/overlook_escort");
      this.deathAtSite(script, "escort_trail_end", "journey/stone_tunnel", "road_escort_tunnel");
      arrival(script, "journey/stone_tunnel", "exit", "road_tunnel_end", null);
      this.deathAtSite(script, "before_kikka_arrival", "journey/kikka_gate", "road_tunnel_end");
      arrival(script, "journey/kikka_gate", "approach", "road_gate_gate", null);
      script.action("leave_the_reached_gate_and_close_world", ANY, 0.1F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            QuestQa.goTo(p, "yard");
            if (!QuestRules.isDone(QuestService.state(p), "journey/kikka_gate")) {
               throw new IllegalStateException("Kikka has not been reached");
            } else {
               return null;
            }
         });
         mc.disconnectFromWorld(Component.empty());
      });
      script.waitFor("integrated_server_and_world_closed", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      script.action(
         "open_same_travelers_save",
         ANY,
         0.2F,
         (mc, log) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      script.waitFor(
         "same_player_and_gate_receipt_loaded",
         ANY,
         0.0F,
         100.0F,
         mc -> mc.level != null
            && mc.player != null
            && this.traveler.equals(mc.player.getUUID())
            && server(mc, p -> p.getUUID().equals(this.traveler) && QuestRules.isDone(QuestService.state(p), "journey/kikka_gate"))
      );
      script.action(
         "another_traveler_keeps_church",
         ANY,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               FakePlayer other = new FakePlayer(p.level(), new GameProfile(UUID.randomUUID(), "EarlierTraveler"));
               other.setData(CloverQuests.QUEST_SAVE, this.churchStory);
               CloverStats.setRace(other, "human", "commoner");
               TeleportTransition initial = new TeleportTransition(p.level(), p.position(), Vec3.ZERO, 0.0F, 0.0F, TeleportTransition.DO_NOTHING);
               PlayerRespawnPositionEvent event = (PlayerRespawnPositionEvent)NeoForge.EVENT_BUS.post(new PlayerRespawnPositionEvent(other, initial, false));
               Vec3 destination = event.getTeleportTransition().position();
               HageQa.result(
                  log,
                  "second_player_uses_own_story",
                  event.getTeleportTransition().newLevel().dimension() == HageWorld.LEVEL
                     && near(destination, CHURCH)
                     && !QuestRules.isDone(QuestService.state(other), "journey/kikka_gate"),
                  "Other traveler at " + destination + ", main traveler has reached Kikka"
               );
               return null;
            }
         )
      );
      this.deathAtSite(script, "kikka_after_rejoin", "journey/kikka_gate", "road_gate_gate");
      script.waitFor("kikka_visible_after_terrain_screen", ClientAudit.InGame.class, 0.0F, 45.0F, HageQa.settled(2792.5, -147.5, 1));
      script.capture("kikka_after_respawn", ClientAudit.InGame.class, 0.2F);
      script.action(
         "restore_qa_save",
         ANY,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel hage = HageQa.hage(p);
               hage.getGameRules().set(GameRules.KEEP_INVENTORY, this.originalKeep, hage.getServer());
               hage.getGameRules().set(GameRules.IMMEDIATE_RESPAWN, this.originalImmediate, hage.getServer());
               p.teleportTo(
                  Objects.requireNonNull(hage.getServer().getLevel(this.originalDimension)),
                  this.originalPosition.x,
                  this.originalPosition.y,
                  this.originalPosition.z,
                  Set.of(),
                  this.originalYaw,
                  this.originalPitch,
                  true
               );
               p.setRespawnPosition(this.originalSpawn, false);
               p.setGameMode(this.originalMode);

               for (int i = 0; i < this.inventory.size(); i++) {
                  p.getInventory().setItem(i, this.inventory.get(i));
               }

               CloverCeremony.qaRestore(p, this.originalCeremony, this.originalAward);
               p.setData(CloverAttachments.BOUND_GRIMOIRES, this.originalBooks);
               p.setData(CloverAttachments.ROAD_TRINKETS, this.originalLoot);
               p.setData(CloverQuests.QUEST_SAVE, this.originalStory);
               CloverStats.set(p, this.originalStats);
               QuestQa.load(p, null);
               return null;
            }
         )
      );
      script.done(ANY, 0.0F);
   }

   private static void complete(ClientAudit.Script script, String quest) {
      script.action("load_progress_through_" + quest, ANY, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> QuestQa.complete(p, quest)));
   }

   private static void arrival(ClientAudit.Script script, String quest, String step, String place, String next) {
      script.action("approach_" + place, ANY, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestQa.goTo(p, "yard");
         if (!QuestRules.isActive(QuestService.state(p), quest)) {
            QuestQa.start(p, quest);
         }

         for (QuestData.Step authored : QuestLoader.data().quest(quest).steps) {
            if (step.equals(authored.id)) {
               break;
            }

            QuestData.Step current = QuestService.currentStep(p, quest);
            if (current != null && authored.id.equals(current.id)) {
               QuestQa.step(p, quest);
            }
         }

         QuestData.Step current = QuestService.currentStep(p, quest);
         if (current == null || !step.equals(current.id) || !"reach".equals(current.type) || !place.equals(current.place)) {
            throw new IllegalStateException("Expected an unpaid reach step " + quest + "/" + step);
         } else if (!QuestQa.goTo(p, place)) {
            throw new IllegalStateException("Could not travel to " + place);
         } else {
            return null;
         }
      }));
      script.waitFor("earned_arrival_" + place, ANY, 0.0F, 25.0F, mc -> {
         closeCard(mc);
         return mc.level != null && server(mc, p -> {
            QuestData.Step current = QuestService.currentStep(p, quest);
            return next == null ? QuestRules.isDone(QuestService.state(p), quest) : current != null && next.equals(current.id);
         });
      });
   }

   private void deathAtSite(ClientAudit.Script script, String title, String quest, String place) {
      this.death(script, title, quest, null, place);
   }

   private void death(ClientAudit.Script script, String title, String quest, Vec3 anchor) {
      this.death(script, title, quest, anchor, null);
   }

   private void death(ClientAudit.Script script, String title, String quest, Vec3 anchor, String place) {
      script.action("track_" + title, ANY, 0.1F, (mc, log) -> {
         closeCard(mc);
         this.trackedStep = HageQa.onServer(mc, p -> {
            QuestData.Step current = QuestService.currentStep(p, quest);
            return current == null ? null : current.id;
         });
         if (this.trackedStep != null) {
            QuestClientModel.track(quest);
         }
      });
      script.waitFor("tracker_before_" + title, ANY, 0.0F, 12.0F, mc -> this.trackerMatches(quest));
      script.action("travel_away_from_" + title, ANY, 0.1F, (mc, log) -> {
         closeCard(mc);
         HageQa.onServer(mc, p -> {
            QuestQa.goTo(p, "yard");
            this.beforeDeath = StoryCheckpointScenario.Objective.read(p, quest);
            this.oldBody = p;
            return null;
         });
      });
      script.waitFor("ordinary_survival_death_" + title, ANY, 0.0F, 25.0F, mc -> {
         closeCard(mc);
         return server(mc, p -> {
            if (!p.isAlive()) {
               return true;
            } else if (!p.isChangingDimension() && p.connection.hasClientLoaded()) {
               p.kill(p.level());
               return !p.isAlive();
            } else {
               return false;
            }
         });
      });
      script.action("respawn_button_" + title, DeathScreen.class, 1.1F, (mc, log) -> mc.player.respawn());
      script.waitFor(
         "arrived_" + title,
         ANY,
         0.0F,
         35.0F,
         mc -> {
            closeCard(mc);
            if (mc.level != null && mc.player != null && mc.player.isAlive() && mc.level.dimension() == HageWorld.LEVEL) {
               Vec3 expected;
               if (place == null) {
                  expected = anchor;
               } else {
                  QuestLoader.Site at = QuestLoader.sites().get(place);
                  expected = new Vec3(at.x(), at.y(), at.z());
               }

               return near(mc.player.position(), expected)
                  && this.trackerMatches(quest)
                  && server(mc, p -> p != this.oldBody && p.isAlive() && near(p.position(), expected));
            } else {
               return false;
            }
         }
      );
      script.action(
         "check_ground_and_objective_" + title,
         ANY,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               BlockPos feet = p.blockPosition();
               BlockPos floor = BlockPos.containing(p.getX(), p.getY() - 0.05, p.getZ());
               boolean headroom = p.level().noCollision(p, p.getBoundingBox());
               boolean dry = p.level().getFluidState(feet).isEmpty() && p.level().getFluidState(feet.above()).isEmpty();
               boolean supported = !p.level().getBlockState(floor).getCollisionShape(p.level(), floor).isEmpty();
               HageQa.result(
                  log,
                  title + "_safe_destination",
                  headroom && dry && supported,
                  p.level().dimension().identifier()
                     + " at "
                     + p.position()
                     + ", clear player body="
                     + headroom
                     + ", dry feet and head="
                     + dry
                     + ", supported="
                     + supported
               );
               StoryCheckpointScenario.Objective after = StoryCheckpointScenario.Objective.read(p, quest);
               HageQa.result(log, title + "_same_objective", this.beforeDeath.equals(after), quest + " " + this.beforeDeath + " -> " + after);
               return null;
            }
         )
      );
   }

   private boolean trackerMatches(String quest) {
      if (this.trackedStep == null) {
         return true;
      } else {
         QuestView.TrackerView tracker = QuestClientModel.view().tracker();
         return tracker != null && quest.equals(tracker.quest()) && this.trackedStep.equals(tracker.step());
      }
   }

   private static boolean near(Vec3 a, Vec3 b) {
      return Math.abs(a.x - b.x) <= 6.75 && Math.abs(a.z - b.z) <= 6.75 && Math.abs(a.y - b.y) <= 8.0;
   }

   private static void closeCard(Minecraft mc) {
      RoadQuestScenario.closeChapterCards(mc);
      if (mc.gui.screen() instanceof RoadTrinketScreen card) {
         card.onClose();
      }
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private record Objective(String status, int step, int count, int completions) {
      static StoryCheckpointScenario.Objective read(ServerPlayer player, String quest) {
         QuestState.Progress progress = QuestService.state(player).quests.get(quest);
         if (progress == null) {
            throw new IllegalStateException("Missing objective " + quest);
         } else {
            return new StoryCheckpointScenario.Objective(progress.status, progress.step, progress.count, progress.completions);
         }
      }
   }
}
