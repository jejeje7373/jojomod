package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CeremonySite;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.farming.FarmScreen;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestJournalScreen;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.client.quest.site.YardTargetGuide;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.reveal.GrimoireRevealScreen;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.Tells;
import com.blockclover.combat.ai.KitBrain;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.farming.FarmSites;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.network.ModeTogglePayload;
import com.blockclover.network.TrainStatPayload;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import com.blockclover.quest.StoryClock;
import com.blockclover.quest.people.NashRace;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.Drills;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.HageFieldEncounters;
import com.blockclover.quest.site.QuestSites;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.quest.site.Spars;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.PlayerStats;
import com.blockclover.worldgen.HageWorld;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

final class PreludeBot {
   private static final Logger LOG = LogUtils.getLogger();
   private static final Vec3 AISLE = CeremonySite.toWorld(new Vec3(21.85, 4.0, 37.75));
   private static final int STEP_TICKS = 3600;
   private final ClientAudit.Script script;
   private final KitchenBot kitchen = new KitchenBot();
   @Nullable
   private JuneFightPlayer examiner;
   private String examinerKey = "";
   private final List<String> staged = new ArrayList<>();
   private final Set<String> placementCaptures = new HashSet<>();
   private String key = "";
   private int age;
   private int cool;
   private int tries;
   private int deaths;
   private int settle;
   private int deadTicks;
   private int monthTicks;
   private int blocked;
   private int trained;
   private long began;
   private boolean checked;
   private boolean assisted;
   private boolean shot;
   private boolean spoke;
   @Nullable
   private Vec3 going;
   @Nullable
   private Vec3 spot;
   private boolean losing;
   private boolean sparLost;
   @Nullable
   private String sparDeathAt;
   private int framed;
   private int talked;
   private int carried;
   private int inHours;
   private int telling;
   private int overlap;
   private int overlapWorst;
   private double apart = Double.MAX_VALUE;
   private int teller;
   private String tell = "";
   private final Set<String> tells = new HashSet<>();
   int gates;
   boolean passive;
   int leaf = 3;
   @Nullable
   String book;
   PreludeBot.Snap now;
   String tag = "";
   @Nullable
   String only;

   PreludeBot(ClientAudit.Script script) {
      this.script = script;
   }

   void log(String line) {
      this.script.log(line);
      LOG.info("QA {}", line);
   }

   void result(String name, boolean ok, String detail) {
      HageQa.result(this.script, name, ok, detail);
      LOG.info("QA rule {} {} {}", new Object[]{name, ok, detail});
   }

   List<String> staged() {
      return this.staged;
   }

   void shoot(Minecraft mc, String name) {
      Screenshot.grab(this.script.output().toFile(), this.tag + name + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {});
   }

   private PreludeBot.Snap snap(ServerPlayer p) {
      QuestState state = QuestService.state(p);
      QuestData data = QuestLoader.data();
      String wanted = this.only != null
         ? this.only
         : data.quests.stream().filter(q -> q.kind.equals("main") && QuestRules.isActive(state, q.id)).map(q -> q.id).findFirst().orElse(null);
      QuestData.Step step = wanted == null ? null : QuestRules.currentStep(data, state, wanted);
      ServerLevel level = p.level();
      int hour = (StoryClock.timeOfDay(p) / 1000 + 6) % 24;
      Vec3 person = null;
      int persons = 0;
      boolean stands = true;
      List<String> windows = List.of("any");
      if (step != null && step.type.equals("talk")) {
         QuestData.Npc npc = data.npc(step.npc);
         windows = step.window != null ? List.of(step.window) : (npc.windows == null ? windows : npc.windows);

         for (Entity e : level.getAllEntities()) {
            if (e instanceof CloverPerson c && c.npcId().equals(step.npc) && c.isSilent() && c.broadcastToPlayer(p)) {
               persons++;
               person = c.position();
               AABB box = c.getBoundingBox();
               stands = !level.noCollision(c, box.move(0.0, -0.1, 0.0)) && level.noCollision(c, box.deflate(0.05, 0.01, 0.05).move(0.0, 0.02, 0.0));
            }
         }
      }

      List<Integer> foes = new ArrayList<>();
      if (step != null && step.type.equals("kill")) {
         Encounters.foes(p).stream().filter(LivingEntity::isAlive).forEach(m -> foes.add(m.getId()));
      }

      if (step != null && "field_deed".equals(step.type) && step.deed != null) {
         Mob fieldFoe = HageFieldEncounters.activeFoe(p, step.deed);
         if (fieldFoe != null && fieldFoe.isAlive()) {
            foes.add(fieldFoe.getId());
         }
      }

      Mob rival = Spars.rival(p);
      if (rival != null) {
         foes.add(rival.getId());
         double near = Double.MAX_VALUE;

         for (Entity ex : level.getAllEntities()) {
            if (ex instanceof CloverPerson c && c.isSilent() && c.broadcastToPlayer(p)) {
               near = Math.min(near, c.position().subtract(rival.position()).horizontalDistance());
            }
         }

         this.apart = Math.min(this.apart, near);
         this.overlap = near < 0.6 ? this.overlap + 1 : 0;
         this.overlapWorst = Math.max(this.overlapWorst, this.overlap);
      }

      this.teller = 0;

      for (int id : foes) {
         if (level.getEntity(id) instanceof Mob m && m instanceof CloverFighter f && f.brain() instanceof McBrain b) {
            KitBrain.View view = b.kit().view();
            if (Tells.left(m) > 0 && view.phaseTick() > 5 && List.of("charge", "pounce", "bind", "bind_yuno").contains(view.option())
               || view.option().equals("lash") && view.phaseTick() > 5) {
               this.teller = id;
               this.tell = f instanceof CloverPerson c ? c.npcId() + "_" + view.option() : ((CloverBeast)f).npcId() + "_" + view.option();
            }
         }
      }

      List<Integer> props = new ArrayList<>();
      if (step != null && step.type.equals("drill")) {
         for (DrillProp.Kind kind : DrillProp.Kind.values()) {
            Drills.props(p, kind).forEach(d -> props.add(d.getId()));
         }
      }

      boolean book = CloverPlayerGrimoire.owned(p) != null || p.getInventory().contains(s -> s.getItem() instanceof CloverGrimoireItem);
      boolean luck = CloverPlayerGrimoire.is(p, "luck") || state.flags.getOrDefault("grimoire.book.luck", false);
      boolean boots = CloverLuckStatus.of(p).boots();
      PlayerStats stats = CloverStats.stats(p);
      return new PreludeBot.Snap(
         wanted,
         step,
         step == null ? 0 : state.quests.get(wanted).count,
         hour,
         QuestRules.periodOf(data, hour),
         state.session != null,
         state.montage != null,
         state.month,
         stats.level(),
         LevelRules.xpTotal(CloverStats.table(), stats.level()) + stats.xp(),
         p.getHealth(),
         p.getMaxHealth(),
         book,
         state.flags.getOrDefault("grimoire.anti_magic", false),
         luck,
         boots,
         CloverModeService.held(p, "asta_demon_slayer_sword"),
         person,
         persons,
         stands,
         foes,
         props,
         windows,
         stats.unspent(CloverStats.table()),
         state.chapterDone
      );
   }

   @Nullable
   private static Vec3 place(Minecraft mc, String place) throws Exception {
      return HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         QuestData.Place at = QuestLoader.data().place(place);
         hage.getChunk((int)Math.floor(at.x) >> 4, (int)Math.floor(at.z) >> 4);
         return SiteGround.place(hage, place);
      });
   }

   @Nullable
   static Vec3 near(Minecraft mc, Vec3 at) throws Exception {
      return HageQa.onServer(mc, p -> {
         HageQa.hage(p).getChunk((int)Math.floor(at.x) >> 4, (int)Math.floor(at.z) >> 4);
         return SiteGround.near(HageQa.hage(p), at, 3);
      });
   }

   boolean go(Minecraft mc, Vec3 to, double within) throws Exception {
      boolean here = mc.level.dimension() == HageWorld.LEVEL
         && mc.player.position().distanceTo(to) <= within
         && HageQa.missingChunks(mc, mc.player.chunkPosition().x(), mc.player.chunkPosition().z(), 2) == 0;
      if (here) {
         if (this.going == null || ++this.settle > 15) {
            this.going = null;
            return true;
         }
      } else if (this.going == null || this.going.distanceTo(to) > 0.5 || ++this.settle > 300) {
         this.going = to;
         this.settle = 0;
         HageQa.onServer(mc, p -> {
            p.stopRiding();
            return p.teleportTo(HageQa.hage(p), to.x, to.y, to.z, Set.of(), p.getYRot(), 0.0F, true);
         });
      }

      return false;
   }

   private static void press(KeyMapping key) {
      KeyMapping.click(key.getKey());
   }

   static void look(Minecraft mc, Vec3 at) {
      Vec3 d = at.subtract(mc.player.getEyePosition());
      float eyeYaw = (float)Math.toDegrees(Math.atan2(-d.x, d.z));
      if (CloverShoulderAim.active(mc.player)
         && CloverTaskCamera.easedZoom(mc.player) < 1.0E-4
         && Math.abs(Mth.wrapDegrees(eyeYaw - mc.player.getYRot())) < 75.0F) {
         ShoulderAimScenario.aimAt(mc, at, new int[1], false);
      } else {
         mc.player.setYRot(eyeYaw);
         mc.player.setXRot((float)(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()))));
      }
   }

   static void release(Minecraft mc) {
      mc.options.keyUp.setDown(false);
      mc.options.keyDown.setDown(false);
      mc.options.keyJump.setDown(false);
      mc.options.keySprint.setDown(false);
      mc.options.keyLeft.setDown(false);
      mc.options.keyRight.setDown(false);
   }

   void until(Minecraft mc, int hour) throws Exception {
      int hours = Math.floorMod(hour - this.now.hour, 24);
      HageQa.later(mc, Math.max(1, hours) * 1000);
      this.staged.add("clock +" + hours + "h at " + this.key);
      this.cool = 45;
   }

   private static int from(String period) {
      return QuestLoader.data().periods.stream().filter(p -> p.id.equals(period)).findFirst().orElseThrow().from;
   }

   boolean play(Minecraft mc, @Nullable String until) throws Exception {
      this.now = HageQa.onServer(mc, this::snap);
      boolean inSpar = this.now.step != null && "drill".equals(this.now.step.type) && this.now.step.drill.startsWith("spar_");
      if (this.examiner != null && !this.examinerKey.isEmpty() && (!inSpar || !this.examinerKey.equals(this.now.quest + "/" + this.now.step.id))) {
         JuneFightPlayer finished = this.examiner;
         finished.releaseTrialKeys();
         HageQa.onServer(mc, p -> {
            finished.finish(p);
            return null;
         });
         this.examinerKey = "";
         release(mc);
      }

      if (mc.gui.screen() instanceof DeathScreen) {
         release(mc);
         if (++this.deadTicks == 30) {
            this.deaths++;
            if (this.losing && this.sparDeathAt == null) {
               this.sparDeathAt = this.now.step == null ? "- - " + this.now.count : this.now.step.id + " " + this.now.step.type + " " + this.now.count;
            }

            this.log("DIED at " + this.key + " (" + this.deaths + ")");
            mc.player.respawn();
            this.going = null;
            this.cool = 60;
         }

         return false;
      } else {
         this.deadTicks = 0;
         if (mc.gui.screen() instanceof GrimoireRevealScreen reveal) {
            if (GrimoireRevealScreen.allShown()) {
               this.shoot(mc, "grimoire_reveal");
               reveal.onClose();
            }

            return false;
         } else if (mc.gui.screen() instanceof QuestMonthScreen) {
            if (++this.monthTicks == 40) {
               this.shoot(mc, "month_" + this.now.month);
               ClientAudit.Script.press(mc, 257);
            }

            return false;
         } else {
            this.monthTicks = 0;
            if (QuestUiQa.talking()) {
               release(mc);
               if (this.spoke) {
                  if (++this.age % 7 == 0) {
                     ClientAudit.Script.tapKey(mc, 257);
                  }

                  return false;
               } else {
                  if (++this.talked == 40) {
                     this.spoke = true;
                     this.shoot(mc, "talk_" + this.key.replace('/', '_'));
                     CloverPerson who = null;

                     for (Entity e : mc.level.entitiesForRendering()) {
                        if (e instanceof CloverPerson c
                           && c.isSilent()
                           && this.now.step != null
                           && c.npcId().equals(this.now.step.npc)
                           && (who == null || c.distanceToSqr(mc.player) < who.distanceToSqr(mc.player))) {
                           who = c;
                        }
                     }

                     if (who != null) {
                        float to = (float)Math.toDegrees(Math.atan2(who.getX() - mc.player.getX(), mc.player.getZ() - who.getZ()));
                        float head = Mth.wrapDegrees(who.yHeadRot - to);
                        float body = Mth.wrapDegrees(who.yBodyRot - to);
                        this.result(
                           this.key + "_" + who.npcId() + "_faces_the_player",
                           Math.abs(head) < 12.0F && Math.abs(body) < 30.0F,
                           "head " + head + ", body " + body
                        );
                     }
                  }

                  return false;
               }
            } else {
               boolean over = until == null ? this.now.chapter : HageQa.onServer(mc, p -> QuestRules.isDone(QuestService.state(p), until));
               String want = this.now.quest + "/" + (this.now.step == null ? "-" : this.now.step.id);
               if (over || !want.equals(this.key)) {
                  release(mc);
                  if (this.now.step != null || !this.key.isEmpty()) {
                     this.log(
                        "PASS "
                           + this.key
                           + " in "
                           + this.age / 20
                           + " s, now Lv "
                           + this.now.level
                           + " xp "
                           + this.now.xp
                           + (this.deaths > 0 ? ", deaths " + this.deaths : "")
                     );
                  }

                  if (this.apart < Double.MAX_VALUE) {
                     this.result(
                        this.key + "_people_apart",
                        this.overlapWorst <= 3,
                        "nearest person " + this.apart + " from the fighter, in each other for " + this.overlapWorst + " ticks at most"
                     );
                     this.overlapWorst = 0;
                     this.apart = Double.MAX_VALUE;
                  }

                  mc.options.setCameraType(CameraType.FIRST_PERSON);
                  this.framed = this.talked = this.carried = 0;
                  this.key = want;
                  this.age = this.tries = this.deaths = this.cool = 0;
                  this.checked = this.assisted = this.shot = this.spoke = false;
                  this.going = this.spot = null;
                  if (over) {
                     this.key = "";
                     return true;
                  }
               }

               this.age++;
               if (!(mc.gui.screen() instanceof QuestJournalScreen) || this.now.step != null && this.now.step.type.equals("open_journal")) {
                  if (mc.gui.screen() instanceof FarmScreen screen && (this.now.step == null || !Set.of("cook", "eat").contains(this.now.step.type))) {
                     screen.onClose();
                  }

                  boolean spar = this.now.step != null && "drill".equals(this.now.step.type) && this.now.step.drill.startsWith("spar_");
                  if (this.age > 3600 * (spar ? 4 : (this.now.foes.isEmpty() ? 1 : 2))) {
                     this.result(
                        this.key,
                        false,
                        "not finished: count "
                           + this.now.count
                           + ", hour "
                           + this.now.hour
                           + ", foes "
                           + this.now.foes.size()
                           + ", persons "
                           + this.now.persons
                           + ", at "
                           + mc.player.position()
                     );
                     this.shoot(mc, "stuck_" + this.key.replace('/', '_'));
                     if (this.now.step != null) {
                        HageQa.onServer(mc, p -> QuestQa.step(p, this.now.quest));
                        this.staged.add("PASSED BY HAND " + this.key);
                     }

                     this.age = 0;
                     return false;
                  } else if (this.cool > 0) {
                     this.cool--;
                     return false;
                  } else if (this.now.step == null) {
                     if (this.only == null && !this.checked && !this.now.montage && this.age > 60) {
                        this.checked = true;
                        QuestView view = QuestClientModel.view();
                        QuestView.TrackerView tracker = view.tracker();
                        QuestRules.Gate gate = HageQa.onServer(
                           mc, p -> QuestRules.monthGate(new QuestRules.Ctx(QuestLoader.data(), CloverStats.table(), true), QuestService.state(p))
                        );
                        this.result(
                           "month_" + this.now.month + "_guided_interval",
                           gate.trained() && !gate.days() && !gate.open() && QuestUiQa.showsTrainingLead(),
                           gate + ", tracker " + (tracker == null ? null : tracker.text())
                        );
                        this.shoot(mc, "training_lead_" + this.now.month);
                        this.gates++;
                     }

                     if (!this.now.montage && this.age > 100) {
                        this.until(mc, 7);
                        this.age = 0;
                     }

                     return false;
                  } else {
                     if (this.age <= 20
                        && this.now.step.type.equals("talk")
                        && QuestClientModel.waypoint().shown()
                        && this.now.step.npc.equals(QuestClientModel.waypoint().npc())) {
                        QuestWaypointPayload first = QuestClientModel.waypoint();
                        QuestLoader.Site site = QuestLoader.sites().get(this.now.step.place);
                        if (site != null && Math.hypot(first.x() - site.x(), first.z() - site.z()) > site.radius() + 24.0) {
                           this.result(this.key + "_first_arrow", false, first.npc() + " at " + first.x() + " " + first.z() + ", not " + this.now.step.place);
                        }
                     }

                     if (this.age == 15
                        && QuestClientModel.view().tracker() != null
                        && this.now.quest.equals(QuestClientModel.view().tracker().quest())
                        && this.now.step.waypoint != null
                        && this.now.step.waypoint.place != null
                        && QuestClientModel.waypoint().shown()) {
                        QuestWaypointPayload first = QuestClientModel.waypoint();
                        QuestLoader.Site site = QuestLoader.sites().get(this.now.step.waypoint.place);
                        this.result(
                           this.key + "_first_arrow",
                           site == null || Math.hypot(first.x() - site.x(), first.z() - site.z()) <= site.radius() + 24.0,
                           first.placeName() + " at " + first.x() + " " + first.z()
                        );
                     }

                     this.inHours = !this.now.windows.contains("any") && !this.now.windows.contains(this.now.period) ? 0 : this.inHours + 1;
                     if (!this.checked
                        && this.age > 40
                        && this.inHours > 30
                        && mc.level.dimension() == HageWorld.LEVEL
                        && !this.now.step.type.equals("level_at_least")) {
                        this.checked = true;
                        QuestWaypointPayload wp = QuestClientModel.waypoint();
                        QuestView.TrackerView tracker = QuestClientModel.view().tracker();
                        if (tracker != null) {
                           this.log(
                              "text "
                                 + this.key
                                 + ": "
                                 + I18n.get(tracker.text(), new Object[0])
                                 + " / hint "
                                 + (tracker.hint() == null ? null : I18n.get(tracker.hint(), new Object[0]))
                           );
                        }

                        this.result(
                           this.key + "_waypoint",
                           wp.shown() && tracker != null,
                           (tracker == null ? "no tracker" : tracker.quest()) + " -> " + wp.placeName() + " " + wp.npc()
                        );
                     }

                     if (this.now.book && this.now.unspent > 0 && !this.now.step.type.equals("spend_points") && this.now.month > 0) {
                        String stat = this.trained++ % 2 == 0 ? "body" : "power";
                        this.log("trains " + (this.now.unspent + 1) / 2 + " " + stat);
                        ClientPacketDistributor.sendToServer(new TrainStatPayload(stat, (this.now.unspent + 1) / 2), new CustomPacketPayload[0]);
                        this.cool = 30;
                        return false;
                     } else {
                        this.step(mc, this.now.step);
                        return false;
                     }
                  }
               } else {
                  if (this.age % 25 == 24) {
                     this.shoot(mc, "journal_" + this.now.level);
                     ClientAudit.Script.press(mc, 74);
                  }

                  return false;
               }
            }
         }
      }
   }

   private void step(Minecraft mc, QuestData.Step st) throws Exception {
      if (this.now.month <= 1
         || this.now.hour >= 7 && this.now.hour <= 16
         || !this.now.foes.isEmpty()
         || !st.type.equals("kill")
            && (!st.type.equals("talk") || !this.now.windows.contains("any"))
            && (!st.type.equals("drill") || !st.drill.startsWith("spar_"))) {
         boolean casts = st.type.equals("kill")
            || st.type.equals("field_deed")
            || st.type.equals("drill")
               && (st.drill.startsWith("spar_") || Set.of("cast_targets", "mana_rest", "cast_range", "moving_target", "mana_storm").contains(st.drill));
         if (!casts && BattleMode.on()) {
            if (this.age % 20 == 0) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }
         } else {
            String var4 = st.type;
            switch (var4) {
               case "talk":
                  this.talk(mc, st);
                  break;
               case "reach":
                  this.go(mc, place(mc, st.place), 1.5);
                  break;
               case "open_journal":
                  ClientAudit.Script.tapKey(mc, 74);
                  this.cool = 25;
                  break;
               case "farm_visit":
                  this.farm(mc, st.place, "tato");
                  break;
               case "gather":
                  this.farm(mc, st.field, st.crop);
                  break;
               case "cook":
                  this.cook(mc, st.dish);
                  break;
               case "eat":
                  this.eat(mc);
                  break;
               case "drill":
                  this.drill(mc, st);
                  break;
               case "companions_depart":
                  release(mc);
                  break;
               case "kill":
               case "field_deed":
                  if (this.now.foes.isEmpty()) {
                     release(mc);
                     Vec3 anchor = st.creditAnchor == null ? null : SiteGround.anchor(st.place, st.creditAnchor);
                     Vec3 at = anchor == null ? place(mc, st.place) : anchor;
                     if (st.place.equals("well")) {
                        Vec3 by = near(mc, at.add(6.0, 0.0, 3.0));
                        at = by == null ? at : by;
                     }

                     if (mc.player.position().distanceTo(at) > 12.0 || mc.level.dimension() != HageWorld.LEVEL) {
                        this.go(mc, at, 2.0);
                     }
                  } else {
                     this.fight(mc);
                  }
                  break;
               case "sleep":
                  this.sleep(mc);
                  break;
               case "ceremony_received":
                  this.ceremony(mc);
                  break;
               case "spend_points":
                  this.log("spends " + this.now.unspent);
                  ClientPacketDistributor.sendToServer(new TrainStatPayload("body", this.now.unspent), new CustomPacketPayload[0]);
                  this.cool = 40;
                  break;
               case "level_at_least":
                  if (this.age > 200) {
                     this.result(this.key + "_natural_level", false, "Lv " + this.now.level + " is below " + st.level);
                     ClientAudit.Script.runCommand(mc, "clover stats level @a " + st.level);
                     this.cool = 60;
                  }
                  break;
               default:
                  if (st.type.equals("time_window") && this.go(mc, place(mc, st.place), 2.0) && !this.now.period.equals(st.window)) {
                     this.until(mc, from(st.window));
                  }
            }
         }
      } else {
         this.until(mc, 10);
      }
   }

   private void talk(Minecraft mc, QuestData.Step st) throws Exception {
      if (!this.now.windows.contains("any") && !this.now.windows.contains(this.now.period)) {
         this.until(mc, from(this.now.windows.getFirst()));
      } else if (this.now.person == null) {
         this.spot = null;
         this.go(mc, place(mc, st.place), 3.0);
      } else {
         Entity body = null;
         int shown = 0;

         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof CloverPerson c && c.npcId().equals(st.npc) && c.isSilent()) {
               shown++;
               body = c;
            }
         }

         if (this.spot == null || this.tries > 0 && this.age % 80 == 0) {
            double turn = Math.toRadians(45 * this.tries++) + Math.atan2(mc.player.getZ() - this.now.person.z, mc.player.getX() - this.now.person.x);
            Vec3 at = near(mc, this.now.person.add(Math.cos(turn) * 1.8, 0.0, Math.sin(turn) * 1.8));
            this.spot = at != null && !(at.distanceTo(this.now.person) > 2.8) && !(at.distanceTo(this.now.person) < 0.7)
               ? at
               : this.now.person.add(Math.cos(turn) * 1.5, 0.0, Math.sin(turn) * 1.5);
            this.going = null;
            this.settle = 0;
         }

         if (this.go(mc, this.spot, 1.0) && body != null) {
            look(mc, body.getEyePosition().add(0.0, -0.3, 0.0));
            if (++this.framed >= 25) {
               if (!this.shot) {
                  if (this.age < 40) {
                     return;
                  }

                  this.shot = true;
                  this.result(this.key + "_" + st.npc + "_once", this.now.persons == 1 && shown == 1, this.now.persons + " on the server, " + shown + " drawn");
                  this.result(this.key + "_" + st.npc + "_stands", this.now.stands, "at " + this.now.person);
                  this.shoot(mc, "npc_" + this.key.replace('/', '_'));
               }

               if (this.age % 12 == 0) {
                  press(mc.options.keyUse);
               }
            }
         }
      }
   }

   private void farm(Minecraft mc, String site, String crop) throws Exception {
      FarmSites.Row row = FarmSites.row(site, crop);
      if (row == null) {
         throw new IllegalStateException("no row " + site + " " + crop);
      } else {
         Vec3 work = row.work().get(1);
         Vec3 ripe = row.ripe().get(1);
         Vec3 stand = work.subtract(ripe.subtract(work).multiply(1.0, 0.0, 1.0).normalize().scale(2.45)).add(0.0, 0.08, 0.0);
         if (this.go(mc, stand, 1.2)) {
            FarmMotionPayload motion = ClientFarming.motion(mc.player.getId());
            if (motion == null || motion.startTick() < 0L || motion.task().equals("consume")) {
               boolean harvest = motion != null && motion.task().equals("harvest");
               if (this.now.step.mana) {
                  this.hold(mc, true);
               }

               look(mc, harvest ? ripe.add(0.0, 0.42, 0.0) : work.add(0.0, 0.12, 0.0));
               if (this.age % 10 == 0) {
                  press(mc.options.keyUse);
               }

               if (!this.shot && harvest) {
                  this.shot = true;
                  this.shoot(mc, "farm_" + this.key.replace('/', '_'));
               }
            }
         }
      }
   }

   private static int have(String item) {
      return ClientFarming.state() == null ? 0 : (int)ClientFarming.state().basket().stream().filter(item::equals).count();
   }

   private void cook(Minecraft mc, String dish) throws Exception {
      if (mc.gui.screen() instanceof FarmScreen screen) {
         screen.onClose();
      } else if (KitchenCooks.own() != null) {
         this.kitchen.tick(mc, dish);
         if (!this.shot && KitchenCooks.own().index() > 2) {
            this.shot = true;
            this.shoot(mc, "stove_" + dish);
         }
      } else {
         String need = switch (dish) {
            case "tato_tempura" -> have("tato") < 1 ? "tato" : (have("wheat") < 1 ? "wheat" : null);
            case "stewed_tatoes" -> have("tato") < 1 ? "tato" : (have("carrot") < 1 ? "carrot" : null);
            case "moguro_juice" -> have("moguro") < 3 ? "moguro" : null;
            default -> null;
         };
         if (need != null) {
            this.farm(mc, need.equals("moguro") ? "f_sv" : "f_s1", need);
         } else if (this.go(mc, KitchenParts.STAND, 0.5)) {
            this.kitchen.tick(mc, dish);
         }
      }
   }

   private int meals() {
      return have("tato_tempura") + have("moguro_juice") + have("stewed_tatoes") + have("boiled_tatoes") + have("hearth_flatbread");
   }

   private void eat(Minecraft mc) throws Exception {
      boolean meal = this.meals() > 0;
      if (meal && mc.gui.screen() instanceof FarmScreen screen) {
         screen.onClose();
         this.cool = 20;
      } else if (!meal) {
         if (!this.shot) {
            this.shot = true;
            this.log("no meal left for " + this.key + ": cooks one");
         }

         this.cook(mc, "tato_tempura");
      } else {
         ClientAudit.Script.tapKey(mc, 82);
         this.cool = 60;
      }
   }

   private void drill(Minecraft mc, QuestData.Step st) throws Exception {
      List<Entity> props = new ArrayList<>();

      for (int id : this.now.props) {
         Entity e = mc.level.getEntity(id);
         if (e != null) {
            props.add(e);
         }
      }

      String var12 = st.drill;
      switch (var12) {
         case "spar_asta":
         case "spar_yuno":
         case "spar_asta_may":
         case "spar_passing_knight":
            if (st.drill.equals("spar_asta") && !this.sparLost) {
               this.losing = this.losing | !this.now.foes.isEmpty();
               if (this.losing && this.now.foes.isEmpty()) {
                  this.losing = false;
                  this.sparLost = true;
                  this.result(
                     "spar_lost_kills_and_resets",
                     this.sparDeathAt != null && this.sparDeathAt.endsWith(" talk 0") && this.now.count == 0,
                     "at death " + this.sparDeathAt + ", back on " + st.id + " count " + this.now.count + ", hp " + this.now.hp
                  );
                  this.shoot(mc, "spar_lost");
               }
            }

            if (this.now.foes.isEmpty()) {
               if (this.examiner != null) {
                  this.examiner.releaseTrialKeys();
               }

               release(mc);
               Vec3 at = place(mc, st.place);
               if (mc.player.position().distanceTo(at) > 10.0) {
                  this.go(mc, at, 2.0);
               }
            } else if (this.losing) {
               if (this.examiner != null) {
                  this.examiner.releaseTrialKeys();
               }

               release(mc);
            } else {
               if (this.now.book) {
                  this.hold(mc, true);
               }

               if (this.examiner == null) {
                  this.examiner = new JuneFightPlayer(this.script);
               }

               if (!this.key.equals(this.examinerKey)) {
                  this.examinerKey = this.key;
                  HageQa.onServer(mc, px -> {
                     this.examiner.start(px, this.now.quest);
                     return null;
                  });
               }

               JuneFightPlayer.Frame frame = HageQa.onServer(mc, px -> {
                  Mob rival = Spars.rival(px);
                  return this.examiner.observe(px, rival == null ? List.of() : List.of(rival));
               });
               this.examiner.trialControls(mc, frame);
            }
            break;
         case "dummies":
            this.hold(mc, false);
            this.blow(mc, props, DrillProp.Kind.DUMMY);
            break;
         case "hill_loop":
            NashRace.Seen race = HageQa.onServer(mc, NashRace::seen);
            if (race != null && race.phase().equals("RUN")) {
               this.go(mc, place(mc, "overlook"), 2.0);
            }
            break;
         case "scare_crows":
            Entity to = props.stream()
               .filter(px -> ((DrillProp)px).kind() == DrillProp.Kind.CROW)
               .min(Comparator.comparingDouble(px -> px.distanceToSqr(mc.player)))
               .orElse(null);
            if (to != null && this.age % 30 < 25) {
               this.go(mc, to.position(), 3.0);
            } else if (to == null && this.age % 100 == 0) {
               this.QuestQaGo(mc, st.place);
            }
            break;
         case "log_carry":
            Vec3 pile = SiteGround.anchor("yard", "log_pickup");
            Vec3 rack = SiteGround.anchor("yard", "log_drop");
            boolean carries = false;

            for (Entity e : mc.level.entitiesForRendering()) {
               carries |= e instanceof DrillProp p && p.carrier() == mc.player;
            }

            Entity log = props.stream()
               .filter(px -> ((DrillProp)px).kind() == DrillProp.Kind.LOG)
               .min(Comparator.comparingDouble(px -> px.distanceToSqr(mc.player)))
               .orElse(null);
            if (this.now.hour < 8 || this.now.hour > 15) {
               this.until(mc, 10);
            } else if (carries) {
               if (!this.shot) {
                  mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                  mc.player.setXRot(15.0F);
                  mc.player.setYRot(-60.0F);
                  if (++this.carried > 30) {
                     this.shot = true;
                     this.shoot(mc, "log_carry");
                     mc.options.setCameraType(CameraType.FIRST_PERSON);
                  }
               } else if (this.age % 30 > 10) {
                  this.go(mc, near(mc, rack), 2.0);
               }
            } else if (log != null && !(log.distanceTo(mc.player) > 2.8)) {
               look(mc, log.getBoundingBox().getCenter());
               if (this.age % 20 == 0) {
                  press(mc.options.keyUse);
               }
            } else {
               this.go(mc, near(mc, log == null ? pile : log.position().add(1.2, 0.0, 0.6)), 2.0);
            }
            break;
         case "mana_storm":
            this.cast(mc, props, DrillProp.Kind.MOTE, "yard", "yard");
            break;
         case "moving_target":
            this.cast(mc, props, DrillProp.Kind.SWING, "yard", "swing_stand");
            break;
         default:
            this.cast(mc, props, DrillProp.Kind.TARGET, "yard", "cast_stand");
      }
   }

   private void QuestQaGo(Minecraft mc, String place) throws Exception {
      HageQa.onServer(mc, p -> QuestQa.goTo(p, place));
      this.going = null;
   }

   private void blow(Minecraft mc, List<Entity> props, DrillProp.Kind kind) throws Exception {
      List<Entity> list = props.stream().filter(p -> ((DrillProp)p).kind() == kind).sorted(Comparator.comparingInt(p -> ((DrillProp)p).spot())).toList();
      if (list.isEmpty()) {
         this.go(mc, place(mc, "yard"), 3.0);
      } else {
         boolean markedFaces = "cast_targets".equals(this.now.step.drill) || "moving_target".equals(this.now.step.drill);
         Entity to;
         if (markedFaces) {
            to = list.stream().filter(p -> YardTargetGuide.state(kind.id, ((DrillProp)p).spot()) == YardTargetGuide.State.REMAINING).findFirst().orElse(null);
            if (to == null) {
               return;
            }
         } else {
            to = list.get(this.age / 160 % list.size());
         }

         AABB box = to.getBoundingBox();
         Vec3 feet = to.position();
         Vec3 side = markedFaces
            ? new Vec3((kind == DrillProp.Kind.TARGET ? box.minX : box.getCenter().x) - 1.9, SiteGround.anchor("yard", "cast_stand").y, box.getCenter().z)
            : feet.add(new Vec3(-1.0, 0.0, 0.0).scale(1.8));
         double reach = markedFaces ? 0.55 : 1.5;
         if (markedFaces
            ? !(Math.hypot(mc.player.getX() - side.x, mc.player.getZ() - side.z) > reach)
            : !(mc.player.position().subtract(box.getCenter()).horizontalDistance() > 2.6)) {
            Vec3 aim = kind == DrillProp.Kind.TARGET ? new Vec3(box.minX + 0.04, box.getCenter().y, box.getCenter().z) : box.getCenter();
            look(mc, aim);
            if (!this.shot && this.age > 60) {
               this.shot = true;
               this.shoot(mc, "drill_" + this.key.replace('/', '_'));
            }

            if (this.age % 14 == 0) {
               press(mc.options.keyAttack);
            }
         } else {
            Vec3 at = markedFaces ? side : near(mc, side);
            if (at != null) {
               this.go(mc, at, reach);
            }
         }
      }
   }

   private void cast(Minecraft mc, List<Entity> props, DrillProp.Kind kind, String place, String stand) throws Exception {
      this.hold(mc, true);
      if (this.age % 200 == 1) {
         this.log("cast " + this.key + ": mana " + CloverMana.current(mc.player) + ", Lv " + this.now.level + ", count " + this.now.count);
      }

      if (this.now.anti) {
         this.draw(mc);
         this.blow(mc, props, kind);
      } else if (this.now.luck) {
         if (!BattleMode.on()) {
            if (this.age % 20 == 0) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }
         } else if (!this.now.boots) {
            if (this.age % 30 == 0) {
               HageQa.castPage(mc, 0);
            }
         } else {
            this.blow(mc, props, kind);
         }
      } else {
         Vec3 led = HageQa.onServer(mc, p -> Drills.guide(p, this.now.step.drill));
         Vec3 at = led == null ? SiteGround.anchor(place, stand) : led;
         Vec3 stood = at == null ? place(mc, place) : near(mc, at);
         List<Entity> list = props.stream().filter(p -> ((DrillProp)p).kind() == kind).sorted(Comparator.comparingInt(p -> ((DrillProp)p).spot())).toList();
         if (list.isEmpty()) {
            this.go(mc, stood, 1.5);
         } else {
            boolean markedFaces = "cast_targets".equals(this.now.step.drill) || "moving_target".equals(this.now.step.drill);
            DrillProp face;
            if (markedFaces) {
               face = list.stream()
                  .map(DrillProp.class::cast)
                  .filter(p -> YardTargetGuide.state(kind.id, p.spot()) == YardTargetGuide.State.REMAINING)
                  .findFirst()
                  .orElse(null);
               if (face == null) {
                  return;
               }

               Vec3 approach = kind == DrillProp.Kind.TARGET && face.spot() == 4 ? face.position().add(-3.0, 0.0, -2.0) : face.position().add(-4.0, 0.0, 0.0);
               stood = near(mc, approach);
            } else {
               face = (DrillProp)list.get(this.age / 120 % list.size());
            }

            if (stood != null && this.go(mc, stood, markedFaces ? 0.65 : 1.5)) {
               CloverGrimoires.Book book = CloverPlayerGrimoire.owned(mc.player);
               Vec3 aim = markedFaces ? face.hittableFace(mc.level.getGameTime()) : face.getBoundingBox().getCenter();
               if (markedFaces && book != null && "lotus".equals(book.id())) {
                  aim = new Vec3(aim.x - 0.8, stood.y + 0.02, aim.z);
               }

               look(mc, aim);
               if (markedFaces && this.age % 200 == 0) {
                  Vec3 actualAim = HageQa.onServer(mc, p -> CloverCastService.aim(p, p.level()));
                  this.log(
                     "aiming page one at "
                        + kind.id
                        + " "
                        + face.spot()
                        + " with "
                        + (book == null ? "no book" : book.id())
                        + ", range "
                        + mc.player.distanceTo(face)
                        + ", stance "
                        + mc.player.position()
                        + ", intended "
                        + aim
                        + ", server aim "
                        + actualAim
                        + ", target bounds "
                        + face.getBoundingBox()
                  );
               }

               if (book != null && "lotus".equals(book.id()) && markedFaces && (kind == DrillProp.Kind.SWING || face.spot() >= 2)) {
                  String capture = "lotus_" + kind.id + "_ground_placement";
                  if (this.placementCaptures.add(capture)) {
                     this.shoot(mc, capture);
                  }
               }

               if (this.age % 15 == 0) {
                  HageQa.castPage(mc, 0);
               }

               if (!this.shot && this.age % 120 == 40) {
                  this.shot = true;
                  this.shoot(mc, "cast_" + this.key.replace('/', '_'));
               }
            }
         }
      }
   }

   private void hold(Minecraft mc, boolean book) {
      for (int i = 0; i < 9; i++) {
         if (mc.player.getInventory().getItem(i).getItem() instanceof CloverGrimoireItem == book) {
            mc.player.getInventory().setSelectedSlot(i);
            return;
         }
      }
   }

   private void draw(Minecraft mc) {
      if (!this.now.drawn && this.age % 60 == 0) {
         ClientPacketDistributor.sendToServer(ModeTogglePayload.INSTANCE, new CustomPacketPayload[0]);
      }
   }

   private void fight(Minecraft mc) throws Exception {
      Entity foe = this.now
         .foes
         .stream()
         .<Entity>map(mc.level::getEntity)
         .filter(e -> e != null)
         .min(Comparator.comparingDouble(e -> e.distanceToSqr(mc.player)))
         .orElse(null);
      if (foe == null) {
         release(mc);
      } else if (this.teller != 0 && !this.tells.contains(this.tell) && mc.level.getEntity(this.teller) != null) {
         foe = mc.level.getEntity(this.teller);
         look(mc, foe.getEyePosition().add(0.0, -0.6, 0.0));
         release(mc);
         if (++this.telling >= 7 && mc.player.hasLineOfSight(foe)) {
            this.telling = 0;
            this.tells.add(this.tell);
            this.shoot(mc, "tell_" + this.tell + "_" + (this.now.step.enemy == null ? "spar" : "kill"));
         }
      } else {
         if (this.now.book) {
            this.hold(mc, true);
            if (this.now.anti) {
               this.draw(mc);
            }
         }

         double away = foe.position().subtract(mc.player.position()).horizontalDistance();
         this.blocked = !(away > 5.0) || !mc.player.horizontalCollision && mc.player.hasLineOfSight(foe) ? 0 : this.blocked + 1;
         if (this.blocked > 100) {
            this.blocked = 0;
            Vec3 beside = near(mc, foe.position().add(2.0, 0.0, 0.0));
            this.log("fight " + this.key + ": walled off, set beside the foe at " + foe.position());
            if (beside != null && !this.staged.contains("set beside a foe behind a wall at " + this.key)) {
               this.staged.add("set beside a foe behind a wall at " + this.key);
            }

            if (beside != null) {
               HageQa.onServer(mc, p -> p.teleportTo(HageQa.hage(p), beside.x, beside.y, beside.z, Set.of(), p.getYRot(), 0.0F, true));
            }
         } else {
            look(mc, foe.getBoundingBox().getCenter());
            this.framed = away < 7.0 && mc.player.hasLineOfSight(foe) ? this.framed + 1 : 0;
            if (!this.shot && this.framed > 10 && this.age > 60) {
               this.shot = true;
               this.shoot(mc, "fight_" + this.key.replace('/', '_'));
               if (this.now.step.enemy != null && this.now.step.enemy.equals("chain_bandit")) {
                  this.result(
                     this.key + "_allies", HageQa.onServer(mc, p -> QuestSites.fighting(p, "asta") && QuestSites.fighting(p, "yuno")), "Asta and Yuno fight"
                  );
               }
            }

            Vec3 site = this.now.step.place == null ? null : place(mc, this.now.step.place);
            double foeOut = site == null ? 0.0 : foe.position().subtract(site).horizontalDistance();
            boolean back = foeOut > 12.0 && site.subtract(mc.player.position()).horizontalDistance() < foeOut;
            mc.options.keyDown.setDown(back);
            mc.options.keyUp.setDown(!back && away > 2.2);
            mc.options.keySprint.setDown(away > 6.0);
            mc.options.keyLeft.setDown(away < 6.0 && this.age % 60 < 30);
            mc.options.keyRight.setDown(away < 6.0 && this.age % 60 >= 30);
            mc.options.keyJump.setDown(mc.player.horizontalCollision);
            if (this.passive || this.losing) {
               release(mc);
            } else if (this.now.luck) {
               if (!BattleMode.on()) {
                  if (this.age % 20 == 0) {
                     KeyMapping.click(BattleMode.KEY.getKey());
                  }
               } else if (!this.now.boots) {
                  if (this.age % 30 == 0) {
                     HageQa.castPage(mc, 0);
                  }
               } else if (away < 3.2 && this.age % 8 == 0) {
                  press(mc.options.keyAttack);
               }
            } else if (!this.now.book || this.now.anti || (away > 4.0 ? this.age % 10 != 0 : this.age % 60 != 0)) {
               if (away < 3.2 && (this.now.anti ? this.age % 4 == 0 : mc.player.getAttackStrengthScale(0.0F) > 0.95F)) {
                  press(mc.options.keyAttack);
               }
            } else {
               HageQa.castPage(mc, 0);
            }

            if (this.age % 200 == 0 && foe instanceof Mob m) {
               this.log(
                  "fight "
                     + this.key
                     + ": "
                     + this.now.foes.size()
                     + " foes, nearest "
                     + String.format(
                        Locale.ROOT, "%.1f away, %.0f of %.0f hp, player %.0f of %.0f", away, m.getHealth(), m.getMaxHealth(), this.now.hp, this.now.max
                     )
               );
            }

            if (this.deaths >= 1 && !this.assisted) {
               this.assisted = true;
               this.staged.add("HEALED while fighting " + this.key + " after a death");
            }

            if (this.assisted && this.now.hp < this.now.max * 0.4) {
               HageQa.onServer(mc, p -> {
                  p.setHealth(p.getMaxHealth());
                  return null;
               });
            }
         }
      }
   }

   private void sleep(Minecraft mc) throws Exception {
      if (mc.player.isSleeping()) {
         if (!this.shot) {
            this.shot = true;
            this.shoot(mc, "bed_" + this.key.replace('/', '_'));
         }
      } else if (this.now.hour != 21) {
         this.until(mc, 21);
      } else {
         BlockPos bed = HageQa.onServer(mc, p -> {
            ServerLevel hage = HageQa.hage(p);

            for (BlockPos atx : BlockPos.betweenClosed(76, 72, 61, 86, 82, 76)) {
               BlockState s = hage.getBlockState(atx);
               if (s.is(BlockTags.BEDS) && !(Boolean)s.getValue(BedBlock.OCCUPIED)) {
                  return atx.immutable();
               }
            }

            return null;
         });
         if (bed == null) {
            throw new IllegalStateException("no bed in the dormitory");
         } else {
            Vec3 at = near(mc, Vec3.atBottomCenterOf(bed).add(this.tries % 2 == 0 ? 1.3 : -1.3, 0.0, this.tries / 2 % 2 == 0 ? 0.0 : 1.0));
            if (at != null && this.go(mc, at, 1.5)) {
               look(mc, Vec3.atBottomCenterOf(bed).add(0.0, 0.3, 0.0));
               if (this.age % 20 == 0) {
                  press(mc.options.keyUse);
                  if (this.age % 80 == 0) {
                     this.tries++;
                  }
               }
            } else {
               if (this.age % 60 == 0) {
                  this.tries++;
               }
            }
         }
      }
   }

   private void ceremony(Minecraft mc) throws Exception {
      if (ClientCeremony.active()) {
         if (!this.shot && ClientCeremony.seconds(0.0F) > 16.0) {
            this.shot = true;
            this.shoot(mc, "ceremony_" + (this.book == null ? String.valueOf(this.leaf) : this.book));
         }
      } else {
         if (this.tries == 0) {
            HageQa.onServer(mc, p -> {
               p.getInventory().setItem(1, ItemStack.EMPTY);
               if (this.book == null && this.leaf == 0) {
                  CloverCeremony.qaRestore(p, CeremonyProgress.NEW);
               } else if (this.book == null) {
                  CloverCeremony.qaRestore(p, new CeremonyProgress(1, false, this.leaf, false));
               } else {
                  CloverCeremony.qaRestore(p, CeremonyProgress.NEW);
                  CloverCeremony.AwardResult result = CloverCeremony.award(p, Objects.requireNonNull(GrimoirePoolRules.entry(this.book), this.book));
                  if (result != CloverCeremony.AwardResult.ARMED) {
                     throw new IllegalStateException("award " + this.book + ": " + result);
                  }
               }

               return null;
            });
            this.staged
               .add(
                  this.book == null
                     ? (this.leaf == 0 ? "ceremony rolled randomly from the full pool" : "ceremony outcome set to " + this.leaf + " leaves")
                     : "ceremony awards the " + this.book + " book"
               );
            this.tries = 1;
         } else if (this.tries == 1) {
            if (this.go(mc, AISLE, 1.0) && this.age % 20 == 0) {
               mc.player.setYRot(-90.0F);
               press(mc.options.keyUse);
               ClientHooks.onClickInput(1, mc.options.keyUse, InteractionHand.MAIN_HAND);
               this.tries = 2;
               this.cool = 60;
            }
         } else {
            this.go(mc, CeremonySite.MARK, 1.0);
         }
      }
   }

   record Snap(
      @Nullable String quest,
      @Nullable QuestData.Step step,
      int count,
      int hour,
      String period,
      boolean talking,
      boolean montage,
      int month,
      int level,
      long xp,
      float hp,
      float max,
      boolean book,
      boolean anti,
      boolean luck,
      boolean boots,
      boolean drawn,
      @Nullable Vec3 person,
      int persons,
      boolean stands,
      List<Integer> foes,
      List<Integer> props,
      List<String> windows,
      int unspent,
      boolean chapter
   ) {
   }
}
