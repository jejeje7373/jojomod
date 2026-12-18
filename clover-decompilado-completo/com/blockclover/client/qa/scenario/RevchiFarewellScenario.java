package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.npc.PersonFade;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.cutscene.RevchiAmbushCutscene;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.PageLocks;
import com.blockclover.magic.PagePresentation;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import com.blockclover.quest.site.Encounters;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.PlayerStats;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.joml.Vector3fc;

public final class RevchiFarewellScenario implements ClientQaScenario {
   private static final String M7 = "prelude/m7";
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final boolean aprilReady;
   private UUID beforeReload;
   private Mob boss;
   private long attackAt;
   private long beforeReward;
   private int asta;
   private int yuno;
   private String saved;
   private PlayerStats stats;
   private CloverPlayerGrimoire books;
   private UnlockMarks marks;
   private Map<String, PagePresentation.Clock> bookmarks;
   private ItemStack hand;
   private Vec3 origin;
   private ResourceKey<Level> dimension;
   private float yaw;
   private float pitch;
   private GameType mode;
   private CameraType camera;
   private String observed = "";
   private long lookAtTick;

   public RevchiFarewellScenario(boolean aprilReady) {
      this.aprilReady = aprilReady;
   }

   @Override
   public String description() {
      return "Actual lane victory, saved Asta and Yuno dialogue, both departures, an earned page and the next quest guide";
   }

   @Override
   public long timeoutSeconds() {
      return 280L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.command("morning_in_the_lane", ClientAudit.InGame.class, 0.0F, "execute in blockclover:hage run time set day");
      s.action("stage_before_lane_arrival", ClientAudit.InGame.class, 0.0F, (mc, log) -> {
         this.camera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            this.origin = p.position();
            this.dimension = p.level().dimension();
            this.mode = p.gameMode.getGameModeForPlayer();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.stats = CloverStats.stats(p);
            this.saved = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.books = CloverPlayerGrimoire.of(p);
            this.marks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
            this.bookmarks = (Map<String, PagePresentation.Clock>)p.getData(CloverAttachments.PAGE_BOOKMARKS);
            this.hand = p.getMainHandItem().copy();
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            p.setGameMode(GameType.SURVIVAL);
            QuestQa.reset(p);
            CloverStats.setRace(p, "human", "commoner");
            CloverStats.setLevel(p, 5);

            for (int n : List.of(6, 1, 2, 3, 4, 5)) {
               QuestQa.complete(p, "prelude/m" + n);
            }

            QuestQa.start(p, "prelude/m7");
            QuestQa.step(p, "prelude/m7");
            if (this.aprilReady) {
               QuestQa.day(p, 1);
            }

            CloverStats.setLevel(p, 3);
            p.removeData(CloverAttachments.PAGE_BOOKMARKS);
            p.setData(CloverAttachments.UNLOCK_MARKS, UnlockMarks.NONE);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("heath"));
            QuestQa.goTo(p, "lane");
            return null;
         });
         QuestClientModel.track("prelude/m7");
      });
      s.waitFor(
         "actual_revchi_and_two_owned_fighters",
         ANY,
         0.0F,
         35.0F,
         mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            return server(
               mc,
               p -> {
                  if (RevchiAmbushCutscene.active(p)) {
                     return false;
                  } else {
                     List<Mob> foes = Encounters.foes(p);
                     if (foes.isEmpty()) {
                        return false;
                     } else {
                        this.boss = foes.getFirst();
                        return this.boss instanceof CloverPerson person
                           && "chain_bandit".equals(person.npcId())
                           && Encounters.companions(p.getUUID(), this.boss).size() == 2;
                     }
                  }
               }
            );
         }
      );
      s.action(
         "last_hit_fixture_and_visibility",
         ANY,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               FakePlayer other = new FakePlayer(p.level(), new GameProfile(UUID.randomUUID(), "OtherLanePlayer"));
               HageQa.result(
                  log,
                  "other_viewer_has_no_fighters_in_this_encounter",
                  !this.boss.broadcastToPlayer(other) && Encounters.companions(p.getUUID(), this.boss).stream().noneMatch(a -> a.broadcastToPlayer(other)),
                  this.boss.getUUID().toString()
               );
               p.setHealth(p.getMaxHealth());
               p.connection.teleport(p.getX(), p.getY(), p.getZ(), 0.0F, 12.0F);
               this.boss.setNoAi(true);
               this.boss.snapTo(p.getX(), p.getY(), p.getZ() + 1.65, 180.0F, 0.0F);
               this.boss.setHealth(0.1F);
               this.boss.invulnerableTime = 0;
               return null;
            }
         )
      );
      s.waitFor("regular_attack_and_genuine_defeat", ANY, 0.25F, 16.0F, mc -> {
         if (server(mc, p -> !this.boss.isAlive())) {
            return true;
         } else {
            long now = mc.level.getGameTime();
            if (now >= this.attackAt) {
               KeyMapping.click(mc.options.keyAttack.getKey());
               this.attackAt = now + 12L;
            }

            return false;
         }
      });
      s.waitFor("asta_addresses_traveler_in_lane", ANY, 0.0F, 22.0F, mc -> this.seeTalk(mc, s, "asta", "victory"));
      s.capture("asta_after_victory", ANY, 2.5F);
      s.action(
         "inspect_both_world_actors_and_pending_reward",
         ANY,
         0.0F,
         (mc, log) -> {
            checkFaces(mc, log, "after_asta", "asta");
            HageQa.onServer(
               mc,
               p -> {
                  checkPair(p, log, "after_asta");
                  HageQa.result(log, "m7_completion_waits_for_both_lines", !QuestRules.isDone(QuestService.state(p), "prelude/m7"), step(p));
                  PlayerStats fighter = CloverStats.stats(p);
                  long toFour = LevelRules.xpTotal(CloverStats.table(), 4) - LevelRules.xpTotal(CloverStats.table(), fighter.level()) - fighter.xp();
                  CloverStats.addXp(p, Math.max(0L, toFour));
                  HageQa.result(
                     log,
                     "earned_page_waits_during_astas_line",
                     ((PageLocks)p.getData(CloverAttachments.PAGE_LOCKS)).pending().contains("heath_ground_freeze") && !PagePresentation.active(p),
                     ((PageLocks)p.getData(CloverAttachments.PAGE_LOCKS)).pending().toString()
                  );
                  return null;
               }
            );
         }
      );
      reply(s, "asta");
      s.waitFor("yuno_addresses_traveler", ANY, 0.0F, 8.0F, mc -> this.seeTalk(mc, s, "yuno", "second_line"));
      s.capture("yuno_before_departure", ANY, 2.5F);
      s.action("disconnect_during_yunos_line", ANY, 0.0F, (mc, log) -> {
         this.beforeReload = mc.player.getUUID();
         this.beforeReward = HageQa.onServer(mc, p -> QuestService.state(p).xpEarned);
         mc.disconnectFromWorld(Component.empty());
      });
      s.waitFor("saved_world_closed", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      s.action(
         "open_same_lane_save",
         ANY,
         0.2F,
         (mc, log) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      s.waitFor(
         "rejoin_at_yuno_without_replaying_asta_or_revchi",
         ANY,
         0.0F,
         95.0F,
         mc -> this.seeTalk(mc, s, "yuno", "same_save")
            && mc.player.getUUID().equals(this.beforeReload)
            && server(
               mc,
               p -> Encounters.foes(p).isEmpty()
                  && QuestService.state(p).xpEarned == this.beforeReward
                  && !QuestRules.isDone(QuestService.state(p), "prelude/m7")
            )
      );
      s.action("record_visible_companions", ANY, 1.0F, (mc, log) -> {
         checkFaces(mc, log, "after_yuno_rejoin", "yuno");
         HageQa.onServer(mc, p -> {
            checkPair(p, log, "after_yuno_rejoin");
            return null;
         });
         this.asta = companion(mc, "asta").getId();
         this.yuno = companion(mc, "yuno").getId();
         log.log("Both visible from " + mc.options.getCameraType() + ", Asta " + this.asta + ", Yuno " + this.yuno);
      });
      reply(s, "yuno");
      s.waitFor(
         "both_fade_on_camera_after_last_line",
         ANY,
         0.0F,
         7.0F,
         mc -> {
            if (mc.level.getEntity(this.asta) instanceof CloverPerson a && mc.level.getEntity(this.yuno) instanceof CloverPerson y) {
               Camera var13 = mc.gameRenderer.mainCamera();
               Vec3 toward = a.getEyePosition().lerp(y.getEyePosition(), 0.5).subtract(var13.position());
               float yaw = (float)Math.toDegrees(Math.atan2(-toward.x, toward.z));
               float pitch = (float)(-Math.toDegrees(Math.atan2(toward.y, toward.horizontalDistance())));
               mc.player.turn(Mth.clamp(Mth.wrapDegrees(yaw - var13.yRot()), -15.0F, 15.0F) / 0.15, Mth.clamp(pitch - var13.xRot(), -7.0F, 7.0F) / 0.15);
               float first = PersonFade.of(a);
               float second = PersonFade.of(y);
               if (QuestClientModel.dialogue() == null
                  && a.faded()
                  && y.faded()
                  && !(first <= 0.12F)
                  && !(first >= 0.78F)
                  && !(second <= 0.12F)
                  && !(second >= 0.78F)) {
                  boolean inFrame = onScreenPair(mc, a, y);
                  s.log("Live opacity Asta " + first + ", Yuno " + second + ", both still in frame " + inFrame);
                  return inFrame
                     && !UnlockMoment.active()
                     && server(
                        mc,
                        p -> !QuestRules.isDone(QuestService.state(p), "prelude/m7")
                           && !((PageLocks)p.getData(CloverAttachments.PAGE_LOCKS)).pending().isEmpty()
                           && !PagePresentation.active(p)
                     );
               } else {
                  return false;
               }
            } else {
               return false;
            }
         }
      );
      s.capture("both_companions_fading", ANY, 0.0F);
      s.waitFor(
         "both_removed_and_reward_paid_once",
         ANY,
         0.0F,
         8.0F,
         mc -> mc.level.getEntity(this.asta) == null
            && mc.level.getEntity(this.yuno) == null
            && server(
               mc,
               p -> QuestRules.isDone(QuestService.state(p), "prelude/m7")
                  && QuestService.state(p).quests.get("prelude/m7").completions == 1
                  && QuestService.state(p).xpEarned > this.beforeReward
            )
      );
      s.waitFor("earned_page_plays_after_farewell", ANY, 0.0F, 35.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return UnlockMoment.active() && server(mc, PagePresentation::active);
      });
      s.waitFor(
         "next_tracker_and_waypoint",
         ANY,
         0.0F,
         28.0F,
         mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            QuestView.TrackerView tr = QuestClientModel.view().tracker();
            QuestWaypointPayload waypoint = QuestClientModel.waypoint();
            if (tr == null) {
               return false;
            } else {
               boolean expected = this.aprilReady
                  ? waypoint.shown()
                     && "prelude/apr_water".equals(tr.quest())
                     && "overlook".equals(tr.step())
                     && "blockclover.prelude.place.overlook".equals(waypoint.placeName())
                  : QuestUiQa.showsTrainingLead();
               return expected
                  && QuestUiQa.trackerShown()
                  && !UnlockMoment.active()
                  && server(mc, p -> !PagePresentation.active(p) && ((PageLocks)p.getData(CloverAttachments.PAGE_LOCKS)).pending().isEmpty());
            }
         }
      );
      s.capture("next_tracker_and_lane_cleared", ANY, 0.3F);
      s.action(
         "record_next_guidance_and_restore",
         ANY,
         0.0F,
         (mc, log) -> {
            log.log("Next tracker " + QuestClientModel.view().tracker() + ", waypoint " + QuestClientModel.waypoint());
            mc.options.setCameraType(this.camera);
            HageQa.onServer(
               mc,
               p -> {
                  QuestState state = QuestService.state(p);
                  long paid = state.xpEarned;
                  HageQa.result(
                     log,
                     "duplicate_defeat_and_departure_refused",
                     !QuestService.event(p, "kill", "chain_bandit", false, "lane")
                        && !QuestService.event(p, "companions_depart", null, false, "lane")
                        && state.xpEarned == paid,
                     "before farewell " + this.beforeReward + ", paid once " + paid
                  );
                  p.teleportTo(
                     p.level().getServer().getLevel(this.dimension), this.origin.x, this.origin.y, this.origin.z, Set.of(), this.yaw, this.pitch, true
                  );
                  p.setGameMode(this.mode);
                  CloverStats.set(p, this.stats);
                  QuestQa.load(p, this.saved);
                  p.setItemInHand(InteractionHand.MAIN_HAND, this.hand);
                  p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
                  p.setData(CloverAttachments.UNLOCK_MARKS, this.marks);
                  p.setData(CloverAttachments.PAGE_BOOKMARKS, this.bookmarks);
                  CloverPages.refresh(p);
                  return null;
               }
            );
         }
      );
      s.done(ANY, 0.3F);
   }

   private static void checkFaces(Minecraft mc, ClientAudit.Script log, String phase, String npc) {
      CloverPerson who = companion(mc, npc);
      if (who != null && mc.player != null) {
         float to = (float)Math.toDegrees(Math.atan2(who.getX() - mc.player.getX(), mc.player.getZ() - who.getZ()));
         float head = Mth.wrapDegrees(who.yHeadRot - to);
         float body = Mth.wrapDegrees(who.yBodyRot - to);
         HageQa.result(log, phase + "_" + npc + "_faces_the_player", Math.abs(head) < 12.0F && Math.abs(body) < 30.0F, "head " + head + ", body " + body);
      } else {
         HageQa.result(log, phase + "_" + npc + "_faces_the_player", false, "missing client actor for " + npc);
      }
   }

   private static void checkPair(ServerPlayer owner, ClientAudit.Script log, String phase) {
      FakePlayer neighbor = new FakePlayer(owner.level(), new GameProfile(UUID.randomUUID(), "OtherLanePlayer"));
      List<CloverPerson> actors = owner.level()
         .getEntitiesOfClass(
            CloverPerson.class, owner.getBoundingBox().inflate(16.0), a -> ("asta".equals(a.npcId()) || "yuno".equals(a.npcId())) && a.broadcastToPlayer(owner)
         );
      List<String> names = actors.stream().map(CloverPerson::npcId).sorted().toList();
      double spacing = actors.size() == 2 ? actors.getFirst().distanceTo((Entity)actors.getLast()) : 0.0;
      HageQa.result(
         log,
         phase + "_one_private_asta_and_one_private_yuno",
         names.equals(List.of("asta", "yuno")) && actors.stream().noneMatch(a -> a.broadcastToPlayer(neighbor)),
         names + ", " + spacing + " blocks apart"
      );
   }

   private static String step(ServerPlayer p) {
      QuestData.Step step = QuestService.currentStep(p, "prelude/m7");
      return step == null ? "done" : step.id;
   }

   private static boolean speaking(String person) {
      QuestDialoguePayload box = QuestClientModel.dialogue();
      return box != null && person.equals(box.speaker()) && box.text().contains("m7_after_");
   }

   private static void reply(ClientAudit.Script s, String who) {
      long[] retry = new long[]{0L};
      s.waitFor("continue_" + who, ANY, 0.3F, 8.0F, mc -> {
         if (!speaking(who)) {
            return true;
         } else {
            long now = mc.level.getGameTime();
            if (now >= retry[0]) {
               QuestClientModel.reply(QuestClientModel.dialogue().replies().getFirst().index());
               retry[0] = now + 8L;
            }

            return false;
         }
      });
   }

   private static CloverPerson companion(Minecraft mc, String who) {
      if (mc.level != null && mc.player != null) {
         List<CloverPerson> bodies = mc.level
            .getEntitiesOfClass(CloverPerson.class, mc.player.getBoundingBox().inflate(20.0), a -> who.equals(a.npcId()) && a.isAlive());
         return bodies.size() == 1 ? bodies.getFirst() : null;
      } else {
         return null;
      }
   }

   private boolean seeTalk(Minecraft mc, ClientAudit.Script s, String npc, String phase) {
      if (speaking(npc) && mc.player != null) {
         CloverPerson a = companion(mc, "asta");
         CloverPerson y = companion(mc, "yuno");
         if (a != null && y != null) {
            Camera cam = mc.gameRenderer.mainCamera();
            if (!this.observed.equals(phase)) {
               String line = I18n.get(QuestClientModel.dialogue().text(), new Object[0]);
               String expected = npc.equals("asta") ? "You all right? Thanks for standing with us!" : "My grimoire’s safe. Keep yours close on the way back.";
               HageQa.result(s, phase + "_dialogue_text", expected.equals(line), npc + " | " + line);
               s.log(
                  phase
                     + " normal shoulder, player "
                     + mc.player.position()
                     + " yaw "
                     + mc.player.getYRot()
                     + ", camera yaw "
                     + cam.yRot()
                     + ", Asta "
                     + a.position()
                     + " projected "
                     + mc.gameRenderer.projectPointToScreen(a.getEyePosition())
                     + ", Yuno "
                     + y.position()
                     + " projected "
                     + mc.gameRenderer.projectPointToScreen(y.getEyePosition())
               );
               this.observed = phase;
               this.lookAtTick = mc.player.tickCount + 16;
            }

            if (visiblePair(mc)) {
               return true;
            } else if (mc.player.tickCount < this.lookAtTick) {
               return false;
            } else {
               Vec3 toward = a.getEyePosition().lerp(y.getEyePosition(), 0.5).subtract(cam.position());
               float yaw = (float)Math.toDegrees(Math.atan2(-toward.x, toward.z));
               float pitch = (float)(-Math.toDegrees(Math.atan2(toward.y, toward.horizontalDistance())));
               mc.player.turn(Mth.clamp(Mth.wrapDegrees(yaw - cam.yRot()), -15.0F, 15.0F) / 0.15, Mth.clamp(pitch - cam.xRot(), -7.0F, 7.0F) / 0.15);
               this.lookAtTick = mc.player.tickCount + 3;
               s.log(phase + " ordinary look toward the two companions, yaw " + yaw + " pitch " + pitch);
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static boolean visiblePair(Minecraft mc) {
      if (mc.player != null && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
         Camera camera = mc.gameRenderer.mainCamera();
         Vector3fc forward = camera.forwardVector();
         Vec3 look = new Vec3(forward.x(), forward.y(), forward.z());
         double screenSeparation = 0.0;

         for (String npc : List.of("asta", "yuno")) {
            CloverPerson actor = companion(mc, npc);
            if (actor != null && !(look.dot(actor.getEyePosition().subtract(camera.position())) <= 0.0)) {
               Vec3 screen = mc.gameRenderer.projectPointToScreen(actor.getEyePosition());
               if (!(Math.abs(screen.x) >= 0.93) && !(Math.abs(screen.y) >= 0.93)) {
                  screenSeparation += (npc.equals("asta") ? 1 : -1) * screen.x;
                  continue;
               }

               return false;
            }

            return false;
         }

         return Math.abs(screenSeparation) >= 0.18;
      } else {
         return false;
      }
   }

   private static boolean onScreenPair(Minecraft mc, CloverPerson a, CloverPerson y) {
      if (mc.player != null && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
         Camera camera = mc.gameRenderer.mainCamera();
         Vector3fc forward = camera.forwardVector();
         Vec3 look = new Vec3(forward.x(), forward.y(), forward.z());

         for (CloverPerson actor : List.of(a, y)) {
            if (look.dot(actor.getEyePosition().subtract(camera.position())) <= 0.0) {
               return false;
            }

            Vec3 screen = mc.gameRenderer.projectPointToScreen(actor.getEyePosition());
            if (Math.abs(screen.x) >= 0.95 || Math.abs(screen.y) >= 0.95) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private static boolean server(Minecraft mc, Function<ServerPlayer, Boolean> check) {
      try {
         return HageQa.onServer(mc, check);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
