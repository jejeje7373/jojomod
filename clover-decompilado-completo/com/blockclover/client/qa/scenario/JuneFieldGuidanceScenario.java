package com.blockclover.client.qa.scenario;

import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.farming.FarmGuide;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestJournalScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmCatalog;
import com.blockclover.farming.FarmSites;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public final class JuneFieldGuidanceScenario implements ClientQaScenario {
   private static final String QUEST = "prelude/jun_grow";
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final boolean chooseTatoes;
   private String save;
   private FarmBasket basket;
   private PlayerStats stats;
   private CloverPlayerGrimoire books;
   private ItemStack offhand;
   private ItemStack main;
   private Vec3 originalPosition;
   private ResourceKey<Level> dimension;
   private GameType mode;
   private CameraType camera;
   private float yaw;
   private float pitch;
   private long rewardBefore;
   private String crop;
   private List<Vec3> path;
   private int node;

   public JuneFieldGuidanceScenario() {
      this(false);
   }

   public JuneFieldGuidanceScenario(boolean chooseTatoes) {
      this.chooseTatoes = chooseTatoes;
   }

   @Override
   public String description() {
      return "June's ordinary field visit, following the live journal, tracker and world marker on " + (this.chooseTatoes ? "tatoes" : "wheat");
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      int priorVisits = this.chooseTatoes ? 1 : 0;
      s.action("load_june_before_talking_to_lily", GAME, 0.0F, (mc, log) -> {
         this.camera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            this.save = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.stats = CloverStats.stats(p);
            this.books = CloverPlayerGrimoire.of(p);
            this.basket = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
            this.main = p.getMainHandItem().copy();
            this.offhand = p.getOffhandItem().copy();
            this.originalPosition = p.position();
            this.dimension = p.level().dimension();
            this.mode = p.gameMode.getGameModeForPlayer();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            QuestQa.goTo(p, "orphanage");
            p.setGameMode(GameType.SURVIVAL);
            QuestQa.reset(p);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.chooseTatoes ? new CloverPlayerGrimoire(List.of("luck")) : CloverPlayerGrimoire.NONE);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.setItemInHand(InteractionHand.OFF_HAND, this.chooseTatoes ? ItemStack.EMPTY : CloverPlayerGrimoire.stack(CloverGrimoires.book("asta")));
            p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(priorVisits, List.of()));
            PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
            CloverStats.setRace(p, "human", "commoner");
            CloverStats.setLevel(p, 7);
            QuestQa.month(p, "june");
            this.rewardBefore = QuestService.state(p).xpEarned;
            return null;
         });
      });
      s.command("morning_in_hage", ANY, 0.0F, "execute in blockclover:hage run time set day");
      talk(s, "lily", "s1", -1.7);
      talk(s, "farmer", "s2", 1.8);
      String first = FarmCatalog.task(priorVisits, 0);
      String second = FarmCatalog.task(priorVisits, 1);
      s.waitFor(
         "a_concrete_field_objective", GAME, 0.2F, 15.0F, mc -> onStep("s3") && marker() != null && QuestUiQa.trackerShown() && instruction(hud(), first)
      );
      s.action(
         "record_initial_tracker_and_marker",
         GAME,
         0.0F,
         (mc, log) -> {
            log.log("Initial tracker: " + hud() + " / world marker " + marker());
            FarmSites.Row row = FarmSites.rows()
               .stream()
               .filter(r -> r.site().equals("f_se1") && r.work().stream().anyMatch(cell -> cell.distanceTo(marker()) < 1.0))
               .findFirst()
               .orElseThrow();
            this.crop = row.crop();
            if (!instruction(hud(), this.crop + " row")) {
               throw new IllegalStateException("Tracker did not name the marked crop: " + hud());
            }
         }
      );
      s.capture("initial_row_tracker", GAME, 0.3F);
      this.journal(s, "initial", first);
      if (this.chooseTatoes) {
         s.action("approach_the_other_offered_crop", GAME, 0.0F, (mc, log) -> {
            if (!"wheat".equals(this.crop)) {
               throw new IllegalStateException("Expected wheat at the farmer");
            } else {
               Vec3 at = FarmSites.row("f_se1", "tato").work().get(1);
               HageQa.teleport(mc, at.x + 7.0, at.y + 0.1, at.z - 2.0, 90.0F, 0.0F, GameType.SURVIVAL);
            }
         });
         s.waitFor(
            "tracker_selects_the_tato_row",
            GAME,
            0.2F,
            10.0F,
            mc -> marker() != null && instruction(hud(), "tato row") && QuestClientModel.waypoint().placeName().endsWith(".tato")
         );
         s.action("record_tato_choice", GAME, 0.0F, (mc, log) -> {
            this.crop = "tato";
            log.log("Alternative row: " + hud() + " / world marker " + marker());
         });
         s.capture("chosen_tato_row", GAME, 0.2F);
         this.journal(s, "chosen_tato", first);
      }

      s.action("find_walking_path_around_the_hay", GAME, 0.0F, (mc, log) -> {
         Vec3 destination = marker();
         this.path = FarmGuide.walkingPath(mc.player.position(), destination);
         if (this.path.isEmpty()) {
            throw new IllegalStateException("No walkable path to the marked row from " + mc.player.position());
         } else {
            this.node = 0;
            log.log("Walking from " + mc.player.position() + " toward " + destination + " along " + this.path.size() + " blocks");
         }
      });
      s.waitFor("walk_from_farmer_to_marked_row", GAME, 0.0F, 80.0F, mc -> this.walkToMarker(mc, s));
      s.action("stop_at_the_row", GAME, 0.0F, (mc, log) -> {
         mc.options.keyUp.setDown(false);
         mc.options.keyJump.setDown(false);
         log.log("At " + mc.player.position() + ", marked soil " + marker());
      });
      this.use(s, "first_chore", first, false);
      s.waitFor("second_chore_ready", GAME, 0.0F, 18.0F, mc -> ready(mc, second));
      s.action("record_next_chore_tracker", GAME, 0.0F, (mc, log) -> log.log("Next tracker: " + hud() + " / world marker " + marker()));
      s.capture("second_chore_tracker", GAME, 0.2F);
      this.journal(s, "second_chore", second);
      this.use(s, "second_chore", second, false);
      s.waitFor("ripe_plants_are_marked", GAME, 0.0F, 18.0F, mc -> ready(mc, "harvest"));
      s.action("record_harvest_tracker", GAME, 0.0F, (mc, log) -> log.log("Harvest tracker: " + hud() + " / world marker " + marker()));
      s.capture("harvest_tracker", GAME, 0.2F);
      this.use(s, "harvest", "harvest", true);
      s.waitFor("one_harvest_completes_june", ANY, 0.0F, 30.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return serverDone(mc) && !onStep("s3") && mc.gui.screen() == null;
      });
      s.action(
         "record_harvest_credit",
         GAME,
         0.0F,
         (mc, log) -> {
            String next = hud();
            HageQa.onServer(
               mc,
               p -> {
                  QuestState state = QuestService.state(p);
                  FarmBasket harvested = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
                  HageQa.result(
                     log,
                     "actual_harvest_and_single_completion",
                     harvested.visits() == priorVisits + 1
                        && harvested.countOf(this.crop) > 0
                        && state.quests.get("prelude/jun_grow").completions == 1
                        && state.xpEarned > this.rewardBefore,
                     harvested.portions() + ", completions " + state.quests.get("prelude/jun_grow").completions + ", next tracker " + next
                  );
                  return null;
               }
            );
         }
      );
      s.capture("completed_field_visit", GAME, 0.35F);
      s.action(
         "restore_qa_player",
         GAME,
         0.25F,
         (mc, log) -> {
            mc.options.setCameraType(this.camera);
            HageQa.onServer(
               mc,
               p -> {
                  p.teleportTo(
                     p.level().getServer().getLevel(this.dimension),
                     this.originalPosition.x,
                     this.originalPosition.y,
                     this.originalPosition.z,
                     Set.of(),
                     this.yaw,
                     this.pitch,
                     true
                  );
                  p.setGameMode(this.mode);
                  p.setData(CloverAttachments.FARM_BASKET, this.basket);
                  PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
                  p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
                  p.setItemInHand(InteractionHand.MAIN_HAND, this.main);
                  p.setItemInHand(InteractionHand.OFF_HAND, this.offhand);
                  CloverStats.set(p, this.stats);
                  QuestQa.load(p, this.save);
                  return null;
               }
            );
         }
      );
      s.done(GAME, 0.3F);
   }

   private static boolean serverDone(Minecraft mc) {
      try {
         return HageQa.onServer(mc, p -> QuestRules.isDone(QuestService.state(p), "prelude/jun_grow"));
      } catch (Exception var2) {
         throw new IllegalStateException(var2);
      }
   }

   private static String hud() {
      return String.join(" ", QuestUiQa.trackerLines()).replaceAll("\\s+", " ").trim();
   }

   private static boolean onStep(String step) {
      QuestView.TrackerView t = QuestClientModel.view().tracker();
      return t != null && "prelude/jun_grow".equals(t.quest()) && step.equals(t.step());
   }

   private static Vec3 marker() {
      QuestWaypointPayload wp = QuestClientModel.waypoint();
      return wp.shown() && Double.isFinite(wp.y()) ? new Vec3(wp.x(), wp.y(), wp.z()) : null;
   }

   private static boolean instruction(String text, String task) {
      return text.toLowerCase(Locale.ROOT).contains(task);
   }

   private void journal(ClientAudit.Script s, String phase, String task) {
      s.action("open_journal_" + phase, GAME, 0.0F, (mc, log) -> ClientAudit.Script.tapKey(mc, 74));
      s.waitFor("rendered_journal_" + phase, QuestJournalScreen.class, 0.1F, 6.0F, mc -> {
         String shown = ((QuestJournalScreen)mc.gui.screen()).displayedObjective();
         return instruction(shown, task) && instruction(shown, this.crop + " row");
      });
      s.action(
         "record_journal_" + phase,
         QuestJournalScreen.class,
         0.0F,
         (mc, log) -> log.log("Journal: " + ((QuestJournalScreen)mc.gui.screen()).displayedObjective())
      );
      s.capture(phase + "_journal", QuestJournalScreen.class, 0.2F);
      s.key("close_journal_" + phase, QuestJournalScreen.class, 0.2F, 74);
   }

   private static void talk(ClientAudit.Script s, String npc, String step, double offset) {
      s.waitFor("tracker_points_to_" + npc, ANY, 0.0F, 25.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return onStep(step) && marker() != null && npc.equals(QuestClientModel.waypoint().npc());
      });
      s.action("approach_" + npc + "_at_quest_waypoint", GAME, 0.0F, (mc, log) -> {
         Vec3 at = marker();
         HageQa.teleport(mc, at.x + offset, at.y, at.z, offset < 0.0 ? -90.0F : 90.0F, 0.0F, GameType.SURVIVAL);
      });
      int[] replies = new int[]{0};
      long[] nextClick = new long[]{0L};
      s.waitFor("talk_to_" + npc, GAME, 0.2F, 30.0F, mc -> {
         if (!onStep(step)) {
            return replies[0] > 0;
         } else if (mc.level.getGameTime() < nextClick[0]) {
            return false;
         } else {
            QuestDialoguePayload dialogue = QuestClientModel.dialogue();
            if (dialogue != null && npc.equals(dialogue.speaker())) {
               QuestClientModel.reply(dialogue.replies().getFirst().index());
               replies[0]++;
               nextClick[0] = mc.level.getGameTime() + 8L;
            } else if (dialogue == null) {
               for (Entity entity : mc.level.entitiesForRendering()) {
                  if (entity instanceof CloverPerson person && npc.equals(person.npcId()) && !person.faded() && person.distanceToSqr(mc.player) < 14.0) {
                     PreludeBot.look(mc, person.getEyePosition().add(0.0, -0.3, 0.0));
                     if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == person) {
                        KeyMapping.click(mc.options.keyUse.getKey());
                        nextClick[0] = mc.level.getGameTime() + 8L;
                     }
                     break;
                  }
               }
            }

            return false;
         }
      });
   }

   private boolean walkToMarker(Minecraft mc, ClientAudit.Script log) {
      Vec3 target = marker();
      if (target == null) {
         return false;
      } else {
         Vec3 feet = mc.player.position();

         while (this.node < this.path.size() && this.path.get(this.node).subtract(feet).horizontalDistance() < 0.45) {
            this.node++;
         }

         Vec3 delta = (this.node < this.path.size() ? this.path.get(this.node) : target).subtract(feet);
         boolean arrived = target.subtract(feet).horizontalDistance() < 2.2;
         if (mc.player.tickCount % 100 == 0) {
            log.log("Walk at " + feet + " toward " + (this.node < this.path.size() ? this.path.get(this.node) : target));
         }

         if (!arrived) {
            mc.player.setYRot((float)Math.toDegrees(Math.atan2(-delta.x, delta.z)));
         }

         mc.options.keyUp.setDown(!arrived);
         mc.options.keyJump.setDown(!arrived && (mc.player.horizontalCollision || delta.y > 0.6));
         return arrived;
      }
   }

   private static boolean ready(Minecraft mc, String task) {
      FarmMotionPayload motion = ClientFarming.motion(mc.player.getId());
      if (motion != null && motion.task().equals(task) && motion.startTick() < 0L && instruction(hud(), task)) {
         FarmSites.Row row = FarmSites.row(motion.site(), motion.crop());
         Vec3 where = marker();
         return row != null && where != null && where.distanceToSqr(FarmSites.visitGuide(row, motion, mc.level.getGameTime())) < 0.01;
      } else {
         return false;
      }
   }

   private void use(ClientAudit.Script s, String phase, String task, boolean ripe) {
      s.waitFor(
         "use_marked_cell_" + phase,
         GAME,
         0.0F,
         10.0F,
         mc -> {
            Vec3 target = marker();
            if (target == null) {
               return false;
            } else {
               mc.options.keyUp.setDown(false);
               mc.options.keyJump.setDown(false);
               Vec3 painted = QuestUiQa.fieldGuidePoint();
               if (painted != null && !(painted.distanceToSqr(target) > 0.01)) {
                  PreludeBot.look(mc, painted);
                  FarmSites.Target aimed = ClientFarming.aim(mc.player);
                  if (aimed != null && aimed.row() != null && aimed.row().crop().equals(this.crop) && aimed.ripe() == ripe) {
                     s.log("Used the painted quest diamond at " + painted + " on " + aimed.row().crop() + " " + aimed.kind());
                     KeyMapping.click(mc.options.keyUse.getKey());
                     return true;
                  } else {
                     if (mc.player.tickCount % 40 == 0) {
                        s.log(
                           "Aim at "
                              + painted
                              + " from "
                              + mc.player.getEyePosition()
                              + " in "
                              + mc.options.getCameraType()
                              + ", look "
                              + mc.player.getLookAngle()
                              + ", ground "
                              + mc.level.getBlockState(BlockPos.containing(painted).below())
                              + ", selected "
                              + (aimed == null ? "none" : aimed.kind())
                        );
                     }

                     mc.options.keyUp.setDown(target.subtract(mc.player.position()).horizontalDistance() > 2.4);
                     return false;
                  }
               } else {
                  PreludeBot.look(mc, target);
                  return false;
               }
            }
         }
      );
      s.waitFor("server_started_" + phase, GAME, 0.0F, 5.0F, mc -> {
         FarmMotionPayload motion = ClientFarming.motion(mc.player.getId());
         return motion != null && motion.startTick() >= 0L && task.equals(motion.task());
      });
   }
}
