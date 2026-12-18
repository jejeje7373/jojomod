package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestDialogueEndPayload;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.people.StoryHooks;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.Errands;
import com.blockclover.quest.site.PreludePickups;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.PlayerStats;
import com.blockclover.worldgen.HageWorld;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

final class PreludeEdges {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final ClientAudit.Script script;
   private final PreludeBot bot;
   private int ticks;
   @Nullable
   private Vec3 seen;
   private int day;
   private long time;
   private static final String TUSKS = "prelude/er_tusks";
   private long xp;
   private int tusks;

   PreludeEdges(ClientAudit.Script script, PreludeBot bot) {
      this.script = script;
      this.bot = bot;
   }

   private void until(String name, float seconds, PreludeEdges.Test test) {
      this.script.waitFor(name, ANY, 0.0F, seconds, mc -> {
         try {
            return test.get(mc);
         } catch (Exception var4) {
            throw new IllegalStateException(name, var4);
         }
      });
   }

   private void act(String name, PreludeEdges.Job job) {
      this.script.action(name, ANY, 0.5F, (mc, s) -> job.run(mc));
   }

   private static void stage(Minecraft mc, String month, int level, String quest, int steps) throws Exception {
      ClientAudit.Script.runCommand(mc, "clover stats level @a " + level);
      HageQa.onServer(mc, p -> {
         QuestQa.month(p, month);

         for (int i = 0; i < steps; i++) {
            QuestQa.step(p, quest);
         }

         return null;
      });
   }

   private static void past(Minecraft mc, int upTo) throws Exception {
      HageQa.onServer(mc, p -> {
         HageQa.pastChurch(p, upTo);
         return null;
      });
   }

   private static int count(ServerPlayer p, String quest) {
      QuestState.Progress qs = QuestService.state(p).quests.get(quest);
      return qs == null ? -1 : qs.count;
   }

   private static boolean at(ServerPlayer p, String quest, String step) {
      QuestData.Step st = QuestService.currentStep(p, quest);
      return st != null && st.id.equals(step);
   }

   private static int bandits(ServerPlayer p) {
      int n = 0;

      for (Entity e : HageQa.hage(p).getAllEntities()) {
         n += e instanceof CloverPerson c && c.npcId().equals("bandit") && c.isAlive() ? 1 : 0;
      }

      return n;
   }

   private void owed(String name, Minecraft mc, int foes, int count) throws Exception {
      String seen = HageQa.onServer(
         mc,
         p -> Encounters.foes(p).size()
            + " foes, "
            + bandits(p)
            + " bandits in the level, count "
            + count(p, "prelude/jul_wolves")
            + ", s5 "
            + at(p, "prelude/jul_wolves", "s5")
      );
      this.bot.result(name, seen.equals(foes + " foes, " + foes + " bandits in the level, count " + count + ", s5 true"), seen);
   }

   private static boolean done(Minecraft mc, String quest) throws Exception {
      return HageQa.onServer(mc, p -> QuestRules.isDone(QuestService.state(p), quest));
   }

   private void clock(Minecraft mc, int hour) throws Exception {
      HageQa.personalHour(mc, hour);
   }

   private void stove(String tag) {
      this.until("lily_" + tag, 150.0F, mc -> {
         this.bot.tag = tag + "_";
         this.bot.play(mc, "prelude/m3");
         PreludeBot.Snap now = this.bot.now;
         if (now.person() != null && now.step() != null && now.step().id.equals("s1")) {
            this.seen = now.person();
         }

         return HageQa.onServer(mc, p -> at(p, "prelude/m3", "s2"));
      });
      this.act(
         "lily_" + tag + "_spot",
         mc -> this.bot
            .result(
               "lily_" + tag + "_at_the_stove",
               this.seen != null && this.seen.distanceTo(new Vec3(76.5, 73.0, 47.5)) < 1.5,
               "stood at " + this.seen + ", talked to, hour " + this.bot.now.hour()
            )
      );
   }

   void buildLily() {
      for (int hour : new int[]{8, 14, 19, 23}) {
         this.act("stage_" + hour, mc -> {
            past(mc, 0);
            this.clock(mc, hour);
            HageQa.onServer(mc, p -> QuestQa.complete(p, "prelude/m1") && QuestQa.complete(p, "prelude/m2"));
            this.seen = null;
         });
         this.stove("hour" + hour);
      }

      this.act("walk_stage", mc -> {
         past(mc, 0);
         this.clock(mc, 8);
         HageQa.onServer(mc, p -> QuestQa.complete(p, "prelude/m1"));
         HageQa.teleport(mc, 81.0, 73.0, 60.0, 0.0F, 10.0F, GameType.SURVIVAL);
         this.seen = null;
      });
      this.until("walk_home", 60.0F, mc -> {
         this.seen = lily(mc);
         return this.seen != null && this.seen.z > 60.0;
      });
      this.act("walk_start", mc -> {
         this.bot.result("walk_from_the_orphanage", true, "from " + this.seen);
         HageQa.onServer(mc, p -> QuestQa.complete(p, "prelude/m2"));
         this.ticks = 0;
      });
      this.until("walk_done", 120.0F, mc -> {
         this.ticks++;
         this.seen = lily(mc);
         if (this.seen != null) {
            Vec3 d = this.seen.add(0.0, 1.4, 0.0).subtract(mc.player.getEyePosition());
            mc.player.setYRot((float)Math.toDegrees(Math.atan2(-d.x, d.z)));
            if (this.ticks % 40 == 0) {
               this.bot.log("lily walks: " + this.seen);
            }
         }

         return this.seen != null && this.seen.distanceTo(new Vec3(76.5, 73.0, 47.5)) < 1.5;
      });
      this.act("walked", mc -> this.bot.result("walk_reaches_the_stove", true, this.ticks / 20 + " s, at " + this.seen));
      this.stove("walked");
      this.act("m2_stage", mc -> {
         past(mc, 0);
         this.clock(mc, 14);
         HageQa.onServer(mc, p -> QuestQa.complete(p, "prelude/m1"));
         this.seen = null;
      });
      this.until("m2_played", 400.0F, mc -> this.bot.play(mc, "prelude/m2"));
      this.stove("after_m2");
      this.act("death_stage", mc -> {
         past(mc, 0);
         this.clock(mc, 14);
         HageQa.onServer(mc, p -> {
            QuestQa.complete(p, "prelude/m1");
            QuestQa.complete(p, "prelude/m2");
            return QuestQa.goTo(p, "stove");
         });
         this.seen = null;
      });
      this.until("death_lily_there", 60.0F, mc -> lily(mc) != null);
      this.act("death", mc -> HageQa.onServer(mc, p -> {
         p.hurtServer(p.level(), p.damageSources().fellOutOfWorld(), 10000.0F);
         return null;
      }));
      this.until("death_screen", 30.0F, mc -> mc.gui.screen() instanceof DeathScreen);
      this.stove("after_death");
      this.act("hours_stage", mc -> {
         HageQa.onServer(mc, p -> QuestQa.reset(p));
         stage(mc, "april", 6, "", 0);
         this.clock(mc, 19);
         HageQa.onServer(mc, p -> QuestQa.goTo(p, "yard"));
      });
      this.script
         .action(
            "hours",
            ANY,
            6.0F,
            (mc, s) -> {
               QuestView.TrackerView tracker = QuestClientModel.view().tracker();
               this.bot.tag = "";
               this.bot
                  .result(
                     "lily_stays_open_in_the_evening",
                     tracker != null && tracker.opens() == null && QuestClientModel.waypoint().shown(),
                     tracker + ", arrow " + QuestClientModel.waypoint().shown()
                  );
               this.clock(mc, 8);
            }
         );
      this.script
         .action(
            "in_hours", ANY, 10.0F, (mc, s) -> this.bot.result("in_hours_arrow", QuestClientModel.waypoint().shown(), QuestClientModel.waypoint().toString())
         );
      this.act("summary", mc -> HageQa.onServer(mc, p -> {
         ((PrimaryLevelData)p.level().getServer().getWorldData()).setAllowCommands(true);
         return p.teleportTo(p.level().getServer().overworld(), 0.5, -60.0, 0.5, Set.of(), 0.0F, 0.0F, true);
      }));
      this.script.done(ANY, 2.0F);
   }

   @Nullable
   private static Vec3 lily(Minecraft mc) {
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e instanceof CloverPerson c && c.npcId().equals("lily") && c.isSilent()) {
            return c.position();
         }
      }

      return null;
   }

   private void later(Minecraft mc, int hours) throws Exception {
      HageQa.later(mc, hours * 1000);
   }

   private static String shown(Minecraft mc) {
      QuestView.TrackerView t = QuestClientModel.view().tracker();
      return t + ", arrow " + QuestClientModel.waypoint();
   }

   private static boolean waits(String who, int hour) {
      QuestView.TrackerView t = QuestClientModel.view().tracker();
      return t != null && t.opens() != null && Objects.equals(who, t.opens().who()) && t.opens().hour() == hour && t.lost() == null;
   }

   private void atBunk(Minecraft mc) throws Exception {
      HageQa.teleport(mc, 79.5, 73.0, 74.5, 90.0F, 52.0F, GameType.SURVIVAL);
   }

   private void after(String name, float seconds, PreludeEdges.Job job) {
      this.pause(name, seconds);
      this.script.action(name, ANY, 0.0F, (mc, s) -> job.run(mc));
   }

   private void pause(String name, float seconds) {
      int[] left = new int[]{Math.round(seconds * 20.0F)};
      this.until(name + "_wait", seconds + 30.0F, mc -> --left[0] <= 0);
   }

   private void use(String name) {
      this.after(name, 1.0F, mc -> KeyMapping.click(mc.options.keyUse.getKey()));
      this.pause(name + "_done", 0.7F);
   }

   private static int storyDay(Minecraft mc) throws Exception {
      return HageQa.onServer(mc, p -> QuestService.state(p).day);
   }

   private void monthAway(String name) {
      this.until(name, 30.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen) {
            if (++this.ticks % 30 == 29) {
               ClientAudit.Script.press(mc, 257);
            }

            return false;
         } else {
            return HageQa.onServer(mc, p -> QuestService.state(p).montage == null);
         }
      });
   }

   private static long earned(ServerPlayer p) {
      PlayerStats stats = CloverStats.stats(p);
      return LevelRules.xpTotal(CloverStats.table(), stats.level()) + stats.xp();
   }

   private static long worth(ServerPlayer p) {
      return QuestRules.enemyWorth(new QuestRules.Ctx(QuestLoader.data(), CloverStats.table(), true), QuestService.state(p), 1.0);
   }

   void buildSpark() {
      this.act("spark_stage", mc -> {
         this.clock(mc, 9);
         past(mc, 4);
      });
      this.after("spark_past", 3.0F, mc -> this.bot.result("past_m4_m5_next", HageQa.onServer(mc, p -> at(p, "prelude/m5", "s1")), shown(mc)));
      this.act("wait_stage", mc -> {
         this.clock(mc, 14);
         HageQa.onServer(mc, p -> QuestQa.goTo(p, "church"));
      });
      this.after(
         "wait_shown",
         6.0F,
         mc -> {
            QuestView view = QuestClientModel.view();
            this.bot
               .result(
                  "waiting_suggests",
                  view.waiting().size() >= 2
                     && view.waiting().size() <= 3
                     && view.waiting().stream().anyMatch(w -> w.kind().equals("errand"))
                     && "prelude/m5".equals(view.tracker().quest()),
                  view.waiting() + ""
               );
            this.bot.shoot(mc, "waiting_tracker");
            QuestClientModel.track(view.waiting().getLast().id());
         }
      );
      this.after(
         "wait_tracked",
         3.0F,
         mc -> {
            this.bot
               .result(
                  "suggestion_tracked_with_arrow", "wait".equals(QuestClientModel.view().tracker().kind()) && QuestClientModel.waypoint().shown(), shown(mc)
               );
            this.bot.shoot(mc, "waiting_tracked");
            ClientAudit.Script.tapKey(mc, 74);
         }
      );
      this.after("wait_journal", 2.0F, mc -> {
         this.bot.shoot(mc, "waiting_journal");
         ClientAudit.Script.press(mc, 74);
         QuestClientModel.track("");
      });
      this.act("wait_over", mc -> this.clock(mc, 19));
      this.after(
         "wait_gone",
         4.0F,
         mc -> this.bot
            .result(
               "no_suggestions_when_open",
               QuestClientModel.view().waiting().isEmpty() && "prelude/m5".equals(QuestClientModel.view().tracker().quest()),
               shown(mc)
            )
      );
      this.act("errand_stage", mc -> {
         this.clock(mc, 33);
         HageQa.onServer(mc, p -> QuestQa.start(p, "prelude/er_tusks"));
         this.bot.only = "prelude/er_tusks";
      });
      this.until("errand_taken", 150.0F, mc -> {
         this.bot.play(mc, "prelude/er_tusks");
         return HageQa.onServer(mc, p -> at(p, "prelude/er_tusks", "s2"));
      });
      this.act("errand_before", mc -> this.xp = HageQa.onServer(mc, PreludeEdges::earned));
      this.until(
         "errand_killed",
         400.0F,
         mc -> {
            this.bot.play(mc, "prelude/er_tusks");
            return HageQa.onServer(
               mc,
               p -> {
                  if (at(p, "prelude/er_tusks", "s3")) {
                     return true;
                  } else {
                     for (Entity entity : HageQa.hage(p).getAllEntities()) {
                        if (entity instanceof ItemEntity trophy
                           && trophy.isAlive()
                           && trophy.getItem().is(Errands.item("boar_tusk"))
                           && p.getUUID().equals(trophy.getTarget())) {
                           p.teleportTo(trophy.getX(), trophy.getY(), trophy.getZ());
                           trophy.playerTouch(p);
                           break;
                        }
                     }

                     return false;
                  }
               }
            );
         }
      );
      this.act(
         "errand_goods",
         mc -> {
            this.tusks = HageQa.onServer(mc, p -> p.getInventory().countItem(Errands.item("boar_tusk")));
            this.bot
               .result(
                  "errand_boars_drop_tusks_and_no_xp",
                  this.tusks >= 3 && HageQa.onServer(mc, p -> earned(p) == this.xp),
                  HageQa.onServer(mc, p -> this.tusks + " tusks collected, XP " + this.xp + " -> " + earned(p))
               );
         }
      );
      this.until("errand_done", 150.0F, mc -> this.bot.play(mc, "prelude/er_tusks"));
      this.act(
         "errand_paid",
         mc -> {
            this.bot.only = null;
            this.bot
               .result(
                  "errand_pays_half_an_enemy",
                  HageQa.onServer(
                     mc, p -> earned(p) == this.xp + Math.round(worth(p) * 0.5) && p.getInventory().countItem(Errands.item("boar_tusk")) == this.tusks - 3
                  ),
                  this.tusks + " tusks, 3 taken; " + HageQa.onServer(mc, p -> this.xp + " -> " + earned(p))
               );
            String paid = HageQa.onServer(
               mc,
               p -> {
                  StringBuilder out = new StringBuilder();

                  for (String er : List.of("er_firewood", "er_practice")) {
                     long before = earned(p);
                     QuestQa.complete(p, "prelude/" + er);
                     out.append(earned(p) > before ? "paid " : "gift ");
                  }

                  return ""
                     + out
                     + ((FarmBasket)p.getData(CloverAttachments.FARM_BASKET)).portions()
                     + p.getInventory().getNonEquipmentItems().stream().filter(i -> !i.isEmpty()).toList();
               }
            );
            this.bot.result("later_errands_of_the_day_give_their_dish", paid.startsWith("gift gift") && paid.contains("stewed_tatoes"), paid);
         }
      );
      this.act("holder_stage", mc -> HageQa.onServer(mc, p -> {
         QuestQa.reset(p);
         this.xp = earned(p);
         return QuestService.begin(p);
      }));
      this.after(
         "holder_skips",
         3.0F,
         mc -> this.bot
            .result(
               "holder_skips_the_tower_unpaid",
               HageQa.onServer(mc, p -> QuestRules.isDone(QuestService.state(p), "prelude/m6") && at(p, "prelude/m1", "s1") && earned(p) == this.xp),
               shown(mc)
            )
      );
      this.act("summary", mc -> {
         this.bot.staged().forEach(line -> this.script.log("staged: " + line));
         HageQa.onServer(mc, p -> {
            CloverCeremony.qaRestore(p, CeremonyProgress.NEW);
            ((PrimaryLevelData)p.level().getServer().getWorldData()).setAllowCommands(true);
            return p.teleportTo(p.level().getServer().overworld(), 0.5, -60.0, 0.5, Set.of(), 0.0F, 0.0F, true);
         });
      });
      this.script.done(ANY, 2.0F);
   }

   private static long realXp(ServerPlayer p) {
      PlayerStats stats = CloverStats.stats(p);
      return stats.level() * 1000000L + stats.xp();
   }

   private static CloverPerson nearbyPerson(Minecraft mc, String npc) {
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e instanceof CloverPerson c && c.npcId().equals(npc) && !c.faded() && c.distanceTo(mc.player) < 12.0F) {
            return c;
         }
      }

      return null;
   }

   private void askLily(String name) {
      this.until(name, 10.0F, mc -> {
         CloverPerson lily = nearbyPerson(mc, "lily");
         if (lily != null && mc.gui.screen() == null) {
            PreludeBot.look(mc, lily.getEyePosition().add(0.0, -0.3, 0.0));
            if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == lily) {
               KeyMapping.click(mc.options.keyUse.getKey());
               return true;
            } else {
               return false;
            }
         } else {
            return false;
         }
      });
   }

   private static int bread(ServerPlayer p) {
      return Math.toIntExact(portions(p).stream().filter("hearth_flatbread"::equals).count());
   }

   private static List<String> portions(ServerPlayer p) {
      return ((FarmBasket)p.getData(CloverAttachments.FARM_BASKET)).portions();
   }

   private static Void carry(ServerPlayer p, String... portions) {
      p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, List.of(portions)));
      PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
      return null;
   }

   void buildBread() {
      this.act("stage", mc -> {
         past(mc, 0);
         this.clock(mc, 8);
      });
      this.until("lily_talked", 120.0F, mc -> {
         if (HageQa.onServer(mc, p -> at(p, "prelude/m1", "s1b"))) {
            return !QuestUiQa.talking();
         } else {
            this.bot.play(mc, "prelude/m1");
            return false;
         }
      });
      this.act(
         "given",
         mc -> {
            PreludeBot.release(mc);
            this.bot
               .result(
                  "lily_gives_three_bread",
                  HageQa.onServer(mc, p -> bread(p) == 3 && portions(p).size() == 3 && p.getInventory().countItem(Items.BREAD) == 0),
                  HageQa.onServer(mc, PreludeEdges::bread) + " bread"
               );
         }
      );
      this.after("lesson", 2.0F, mc -> {
         this.bot.shoot(mc, "bread_lesson");
         HageQa.onServer(mc, p -> {
            p.getInventory().clearContent();
            return carry(p);
         });
      });
      this.askLily("ask_lily_with_empty_basket");
      this.after(
         "asked_once",
         2.0F,
         mc -> {
            this.bot
               .result(
                  "lily_gives_another_to_whoever_has_none",
                  HageQa.onServer(mc, PreludeEdges::bread) == 1 && !QuestUiQa.talking(),
                  HageQa.onServer(mc, PreludeEdges::bread) + " bread"
               );
            this.bot.shoot(mc, "bread_again");
         }
      );
      this.askLily("ask_lily_with_one_bread");
      this.after(
         "asked_twice",
         2.0F,
         mc -> {
            this.bot
               .result(
                  "no_more_while_you_have_some",
                  HageQa.onServer(mc, PreludeEdges::bread) == 1 && QuestUiQa.talking(),
                  HageQa.onServer(mc, PreludeEdges::bread) + " bread"
               );
            HageQa.onServer(mc, p -> {
               QuestService.endDialogue(p, QuestDialogueEndPayload.Reason.CLOSED);
               p.getFoodData().setFoodLevel(20);
               return null;
            });
         }
      );
      this.after(
         "full",
         1.0F,
         mc -> {
            String before = HageQa.onServer(
               mc,
               p -> at(p, "prelude/m1", "s1b")
                  + " step, "
                  + bread(p)
                  + " bread, hunger "
                  + p.getFoodData().getFoodLevel()
                  + ", needs food "
                  + p.getFoodData().needsFood()
                  + ", invulnerable "
                  + p.getAbilities().invulnerable
            );
            this.bot.result("full_on_the_lesson_before_eating", before.equals("true step, 1 bread, hunger 20, needs food false, invulnerable false"), before);
            ClientAudit.Script.tapKey(mc, 82);
         }
      );
      this.until("flatbread_is_being_eaten", 3.0F, mc -> {
         FarmMotionPayload motion = ClientFarming.motion(mc.player.getId());
         return motion != null && motion.task().equals("consume") && motion.crop().equals("hearth_flatbread");
      });
      this.act("eating", mc -> this.bot.shoot(mc, "bread_eating"));
      this.until("r_eats_at_full_hunger", 8.0F, mc -> HageQa.onServer(mc, p -> at(p, "prelude/m1", "s2") && bread(p) == 0));
      this.after("eaten", 2.0F, mc -> this.bot.shoot(mc, "bread_eaten"));
      this.act("to_recca", mc -> {
         HageQa.onServer(mc, p -> QuestQa.complete(p, "prelude/m1"));
         HageQa.teleport(mc, -4.4, 73.0, 167.2, 90.0F, 5.0F, GameType.SURVIVAL);
      });
      this.until("recca_is_there", 60.0F, mc -> nearbyPerson(mc, "recca") != null);
      this.after(
         "recca_settled",
         4.0F,
         mc -> {
            CloverPerson body = nearbyPerson(mc, "recca");
            double toPlayer = Math.toDegrees(Math.atan2(body.getX() - mc.player.getX(), mc.player.getZ() - body.getZ()));
            double off = Math.abs(Mth.wrapDegrees(body.yBodyRot - toPlayer));
            this.bot
               .result(
                  "recca_faces_the_way_in",
                  off < 30.0 && !QuestUiQa.talking(),
                  "body " + body.yBodyRot + ", the player is at " + toPlayer + ", off by " + off + ", at " + body.position()
               );
            this.bot.shoot(mc, "recca_at_the_field");
         }
      );
      this.act("mixed_basket", mc -> HageQa.onServer(mc, p -> {
         QuestQa.complete(p, "prelude/m1");

         while (QuestService.currentStep(p, "prelude/m2") != null && !"moguro".equals(QuestService.currentStep(p, "prelude/m2").crop)) {
            QuestQa.step(p, "prelude/m2");
         }

         p.getFoodData().setFoodLevel(20);
         return carry(p, "hearth_flatbread", "tato", "wheat", "boiled_tatoes", "tato_tempura", "stewed_tatoes");
      }));
      this.after(
         "mixed_basket_has_room",
         2.0F,
         mc -> this.bot
            .result(
               "the_step_has_room_for_moguro",
               HageQa.onServer(
                  mc,
                  p -> {
                     FarmBasket basket = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
                     return at(p, "prelude/m2", "s5")
                        && !p.getFoodData().needsFood()
                        && basket.slots().size() == 6
                        && basket.roomFor("moguro") == 12
                        && StoryHooks.spareSlot(p, "moguro", basket) < 0;
                  }
               ),
               HageQa.onServer(mc, p -> portions(p).toString())
            )
      );
      this.until(
         "harvest_fits_alongside_four_meals",
         100.0F,
         mc -> this.bot.play(mc, "prelude/m2")
            && HageQa.onServer(
               mc,
               p -> {
                  FarmBasket basket = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
                  return basket.countOf("tato") >= 1
                     && basket.countOf("wheat") >= 1
                     && basket.countOf("moguro") >= 3
                     && basket.countOf("hearth_flatbread") == 1
                     && basket.countOf("boiled_tatoes") == 1
                     && basket.countOf("tato_tempura") == 1
                     && basket.countOf("stewed_tatoes") == 1
                     && QuestRules.isDone(QuestService.state(p), "prelude/m2");
               }
            )
      );
      this.act(
         "old_lesson",
         mc -> {
            String seen = HageQa.onServer(
               mc,
               p -> {
                  long[] xp = new long[]{realXp(p), 0L, 0L};
                  QuestQa.load(
                     p,
                     "{\"schema\":4,\"started\":true,\"month\":0,\"day\":1,\"monthStartDay\":1,\"quests\":{\"prelude/m3\":{\"status\":\"active\",\"step\":5,\"count\":0}},\"flags\":{\"prelude.m6.done\":true,\"prelude.m1.done\":true,\"prelude.m2.done\":true,\"grimoire.received\":true}}"
                  );
                  xp[1] = realXp(p);
                  boolean ended = QuestRules.isDone(QuestService.state(p), "prelude/m3");
                  QuestQa.load(p, null);
                  xp[2] = realXp(p);
                  return (ended && xp[1] > xp[0] && xp[2] == xp[1] ? "paid once " : "wrong ") + ended + Arrays.toString(xp);
               }
            );
            this.bot.result("old_lesson_ends_m3_and_pays_once", seen.startsWith("paid once"), seen);
         }
      );
      this.act("summary", mc -> HageQa.onServer(mc, p -> {
         ((PrimaryLevelData)p.level().getServer().getWorldData()).setAllowCommands(true);
         return p.teleportTo(p.level().getServer().overworld(), 0.5, -60.0, 0.5, Set.of(), 0.0F, 0.0F, true);
      }));
      this.script.done(ANY, 2.0F);
   }

   void buildClarity() {
      this.act("afternoon", mc -> {
         this.clock(mc, 14);
         past(mc, 4);
         HageQa.onServer(mc, p -> QuestQa.goTo(p, "church"));
      });
      this.after("orsi_waits", 5.0F, mc -> {
         this.bot.result("m5_afternoon_guides_to_an_activity", QuestUiQa.showsTrainingLead(), shown(mc));
         this.bot.shoot(mc, "m5_afternoon");
      });
      this.act("evening", mc -> this.clock(mc, 18));
      this.after("orsi_open", 5.0F, mc -> {
         this.bot.result("m5_evening_open", QuestClientModel.view().tracker().opens() == null && QuestClientModel.waypoint().shown(), shown(mc));
         this.later(mc, 14);
      });
      this.after("orsi_next_morning", 5.0F, mc -> {
         this.bot.result("m5_next_morning_still_open", QuestClientModel.view().tracker().opens() == null && QuestClientModel.waypoint().shown(), shown(mc));
         this.bot.shoot(mc, "m5_next_morning");
      });
      this.until("orsi_asta_yuno_talked", 240.0F, mc -> {
         this.bot.play(mc, "prelude/m5");
         return HageQa.onServer(mc, p -> at(p, "prelude/m5", "s4"));
      });
      this.act("bunk_by_day", mc -> {
         this.clock(mc, 10);
         past(mc, 4);
         HageQa.onServer(mc, p -> {
            for (int i = 0; i < 3; i++) {
               QuestQa.step(p, "prelude/m5");
            }

            return null;
         });
         this.atBunk(mc);
      });
      this.after("bunk_waits", 6.0F, mc -> {
         this.bot.result("daytime_bunk_replaced_by_side_guide", QuestUiQa.showsTrainingLead(), shown(mc));
         this.bot.shoot(mc, "bunk_by_day");
         this.day = storyDay(mc);
      });
      this.use("bunk_by_day_used");
      this.act("bunk_by_day_after", mc -> {
         this.bot.result("rest_refused_by_day", storyDay(mc) == this.day && !done(mc, "prelude/m5") && !mc.player.isSleeping(), "day " + storyDay(mc));
         this.bot.shoot(mc, "bunk_refused");
         this.clock(mc, 19);
      });
      this.after("bunk_evening", 4.0F, mc -> {
         this.time = HageQa.onServer(mc, p -> p.level().getDefaultClockTime());
         this.day = storyDay(mc);
      });
      this.use("bunk_evening_used");
      this.act("rest_card", mc -> this.bot.shoot(mc, "rest_card"));
      this.act(
         "rested",
         mc -> {
            long now = HageQa.onServer(mc, p -> p.level().getDefaultClockTime());
            boolean spawn = HageQa.onServer(
               mc, p -> p.getRespawnConfig() != null && p.getRespawnConfig().respawnData().pos().closerThan(p.blockPosition(), 6.0)
            );
            this.bot
               .result(
                  "rest_in_the_evening",
                  storyDay(mc) == this.day + 1 && done(mc, "prelude/m5") && now - this.time < 400L && !spawn && !mc.player.isSleeping(),
                  "day " + this.day + " -> " + storyDay(mc) + ", clock +" + (now - this.time) + ", spawn set " + spawn
               );
         }
      );
      this.act("april_trained", mc -> HageQa.onServer(mc, p -> {
         QuestQa.month(p, "april");
         return QuestQa.complete(p, "prelude/apr_water");
      }));
      this.after("month_gate", 8.0F, mc -> {
         this.bot.result("april_public_side_guide", QuestUiQa.showsTrainingLead(), shown(mc));
         this.bot.shoot(mc, "april_public_side_guide");
         this.day = storyDay(mc);
      });
      this.use("bunk_again");
      this.act("bunk_again_after", mc -> {
         this.bot.result("rest_once_a_day", storyDay(mc) == this.day, "day " + storyDay(mc));
         this.bot.shoot(mc, "rested_today");
         this.later(mc, 10);
      });
      this.after("same_personal_afternoon", 4.0F, mc -> {
         this.bot.result("daytime_ticks_keep_wakeup_date", storyDay(mc) == this.day, "day " + this.day + " -> " + storyDay(mc));
         this.bot.result("before_midnight_preserves_april_guide", QuestUiQa.showsTrainingLead(), shown(mc));
         this.bot.shoot(mc, "april_guide_before_midnight");
         this.later(mc, 14);
      });
      this.monthAway("april_ends");
      this.act(
         "natural_may_handoff",
         mc -> this.bot
            .result(
               "midnight_advances_without_bunk",
               storyDay(mc) == this.day + 1 && HageQa.onServer(mc, p -> QuestService.state(p).month == 2),
               "day " + this.day + " -> " + storyDay(mc)
            )
      );
      this.act("side", mc -> {
         HageQa.onServer(mc, p -> {
            QuestQa.start(p, "prelude/aug_spar");
            QuestQa.step(p, "prelude/aug_spar");
            return QuestQa.step(p, "prelude/aug_spar");
         });
         QuestClientModel.track("prelude/aug_spar");
         this.later(mc, 9);
      });
      this.after("side_waits", 5.0F, mc -> {
         this.bot.result("side_person_open_on_a_later_day", QuestClientModel.view().tracker().opens() == null, shown(mc));
         HageQa.onServer(mc, p -> {
            QuestState.Progress qs = QuestService.state(p).quests.get("prelude/aug_spar");
            qs.stepDay = QuestService.state(p).day;
            qs.opened = false;
            return QuestQa.day(p, 0);
         });
      });
      this.after("side_waits_today", 3.0F, mc -> {
         this.bot.result("side_person_says_when", waits("blockclover.prelude.npc.yuno", 12) && !QuestClientModel.waypoint().shown(), shown(mc));
         this.bot.shoot(mc, "side_person_hint");
      });
      this.act("summary", mc -> HageQa.onServer(mc, p -> {
         ((PrimaryLevelData)p.level().getServer().getWorldData()).setAllowCommands(true);
         return p.teleportTo(p.level().getServer().overworld(), 0.5, -60.0, 0.5, Set.of(), 0.0F, 0.0F, true);
      }));
      this.script.done(ANY, 2.0F);
   }

   void build() {
      this.act("ally_stage", mc -> {
         past(mc, 5);
         HageQa.onServer(mc, p -> QuestQa.step(p, "prelude/m7"));
         ClientAudit.Script.runCommand(mc, "clover stats level @a 5");
         this.bot.passive = true;
      });
      this.until("ally_wins", 400.0F, mc -> {
         HageQa.onServer(mc, p -> {
            if (p.getHealth() < p.getMaxHealth() / 2.0F) {
               p.setHealth(p.getMaxHealth());
            }

            return null;
         });
         return this.bot.play(mc, "prelude/m7");
      });
      this.act("ally_kill_counts", mc -> {
         this.bot.passive = false;
         this.bot.result("ally_kill_counts", done(mc, "prelude/m7"), "the player never struck");
      });
      this.act("side_stage", mc -> {
         stage(mc, "april", 6, "", 0);
         this.bot.only = "prelude/apr_ridge_scouts";
         QuestClientModel.track("prelude/apr_ridge_scouts");
      });
      this.until("side_quest", 300.0F, mc -> this.bot.play(mc, "prelude/apr_ridge_scouts"));
      this.act("event_stage", mc -> {
         QuestClientModel.track("");
         this.bot.result("side_quest_done", done(mc, "prelude/apr_ridge_scouts"), "apr_ridge_scouts");
         HageQa.onServer(mc, p -> QuestQa.start(p, "prelude/ev_boar"));
         this.bot.only = "prelude/ev_boar";
      });
      this.until("event_quest", 400.0F, mc -> this.bot.play(mc, "prelude/ev_boar"));
      this.act("hidden_stage", mc -> {
         this.bot.result("event_quest_done", done(mc, "prelude/ev_boar"), "ev_boar");
         this.bot.only = null;
         stage(mc, "august", 7, "", 0);
      });
      this.until("hidden_quest", 60.0F, mc -> {
         if (this.ticks++ % 200 == 0) {
            HageQa.onServer(mc, p -> QuestQa.goTo(p, "tower_cellar"));
         }

         HageQa.onServer(mc, p -> {
            if (QuestRules.isActive(QuestService.state(p), "prelude/aug_stash")) {
               DrillProp prop = PreludePickups.activeProp(p, "drouot_stash");
               if (prop != null) {
                  PreludePickups.useProp(p, prop);
               } else if (PreludePickups.withinReach(p, "drouot_stash")) {
                  QuestService.targetedEvent(p, "recover", "drouot_stash", "prelude/aug_stash", "s1", "tower_cellar");
               }
            }

            return null;
         });
         return done(mc, "prelude/aug_stash");
      });
      this.act("hidden_done", mc -> this.bot.result("hidden_quest_done", done(mc, "prelude/aug_stash"), "aug_stash found and recovered"));
      this.act("bandits_stage", mc -> {
         HageQa.onServer(mc, p -> {
            QuestQa.reset(p);
            return null;
         });
         stage(mc, "june", 7, "prelude/jun_grow", 2);
         this.bot.passive = true;
      });
      this.until("bandits_come", 90.0F, mc -> {
         this.bot.play(mc, "prelude/jun_grow");
         return this.bot.now.foes().size() == 2;
      });
      this.act("bandits_two", mc -> {
         this.owed("bandits_owed", mc, 2, 0);
         QuestView.TrackerView tracker = QuestClientModel.view().tracker();
         this.bot.result("tracker_says_fight", tracker != null && tracker.fight(), String.valueOf(tracker));
         HageQa.onServer(mc, p -> {
            p.setHealth(2.0F);
            return null;
         });
      });
      this.until("bandits_kill_the_player", 120.0F, mc -> mc.gui.screen() instanceof DeathScreen);
      this.act("death", mc -> {
         this.bot.shoot(mc, "death_to_bandits");
         this.owed("death_ends_the_fight", mc, 0, 0);
      });
      this.until("bandits_again", 120.0F, mc -> {
         this.bot.play(mc, "prelude/jun_grow");
         return mc.player.isAlive() && this.bot.now.foes().size() == 2;
      });
      this.script.action("after_death", ANY, 4.0F, (mc, s) -> {
         this.owed("death_back_to_what_is_owed", mc, 2, 0);
         this.bot.passive = false;
      });
      this.until("one_bandit_falls", 400.0F, mc -> {
         this.bot.play(mc, "prelude/jun_grow");
         return this.bot.now.count() == 1;
      });
      this.act("leave", mc -> HageQa.onServer(mc, p -> {
         this.bot.passive = true;
         return QuestQa.goTo(p, "church");
      }));
      this.until("leaving_ends_the_fight", 60.0F, mc -> HageQa.onServer(mc, p -> Encounters.foes(p).isEmpty()));
      this.act("left", mc -> this.owed("left_no_bandits", mc, 0, 1));
      this.until("return", 90.0F, mc -> {
         this.bot.play(mc, "prelude/jun_grow");
         return this.bot.now.foes().size() == 1;
      });
      this.script.action("returned", ANY, 6.0F, (mc, s) -> this.owed("return_only_what_is_owed", mc, 1, 1));
      this.act("relog_out", mc -> mc.disconnectFromWorld(Component.empty()));
      this.until("title", 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      this.script
         .action(
            "relog_in", ANY, 2.0F, (mc, s) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
         );
      this.until(
         "back_in", 120.0F, mc -> mc.level != null && mc.player != null && mc.getSingleplayerServer() != null && mc.level.dimension() == HageWorld.LEVEL
      );
      this.until("relog_return", 90.0F, mc -> {
         this.bot.play(mc, "prelude/jun_grow");
         return this.bot.now.foes().size() == 1;
      });
      this.script.action("relogged", ANY, 6.0F, (mc, s) -> {
         this.owed("relog_keeps_the_step", mc, 1, 1);
         this.bot.shoot(mc, "relogged");
         this.bot.passive = false;
      });
      this.act("gate_stage", mc -> {
         HageQa.onServer(mc, p -> {
            QuestQa.reset(p);
            return null;
         });
         stage(mc, "september", 7, "", 0);
         ClientAudit.Script.runCommand(mc, "clover stats level @a 7");
         HageQa.onServer(mc, p -> {
            for (int i = 0; i < 2; i++) {
               QuestQa.step(p, "prelude/sep_inspect");
            }

            QuestQa.complete(p, "prelude/sep_final_trial");

            for (int i = 0; i < 4; i++) {
               QuestQa.step(p, "prelude/sep_sendoff");
            }

            return null;
         });
         ClientAudit.Script.runCommand(mc, "clover stats level @a 7");
      });
      this.script.action("to_the_gate", ANY, 3.0F, (mc, s) -> HageQa.onServer(mc, p -> QuestQa.goTo(p, "east_gate")));
      this.script
         .action(
            "gate_refuses",
            ANY,
            12.0F,
            (mc, s) -> {
               QuestView.TrackerView tracker = QuestClientModel.view().tracker();
               String seen = HageQa.onServer(
                  mc,
                  p -> "s5 "
                     + at(p, "prelude/sep_sendoff", "s5")
                     + ", place "
                     + QuestService.state(p).place
                     + ", chapter "
                     + QuestService.state(p).chapterDone
                     + ", Lv "
                     + QuestService.state(p).level
               );
               this.bot
                  .result(
                     "departure_refused_below_8",
                     seen.equals("s5 true, place east_gate, chapter false, Lv 7")
                        && tracker != null
                        && tracker.waitingLevel()
                        && QuestLoader.data().ui.get("needs_level").equals(tracker.hint())
                        && tracker.hintArg() == 8
                        && !QuestClientModel.waypoint().shown(),
                     seen + ", " + tracker + ", arrow " + QuestClientModel.waypoint().shown()
                  );
               this.bot.shoot(mc, "departure_refused");
               ClientAudit.Script.runCommand(mc, "clover stats level @a 8");
            }
         );
      this.until("gate_opens", 30.0F, mc -> !HageQa.onServer(mc, p -> at(p, "prelude/sep_sendoff", "s5")));
      this.act("gate_opened", mc -> this.bot.result("departure_at_8", done(mc, "prelude/sep_sendoff"), "walks out at level 8"));
      this.act("summary", mc -> {
         this.bot.staged().forEach(line -> this.script.log("staged: " + line));
         this.script.log("staged: months, levels and earlier steps set by QuestQa; ally fight and death set the player's health; ev_boar started by hand");
         HageQa.onServer(mc, p -> {
            ((PrimaryLevelData)p.level().getServer().getWorldData()).setAllowCommands(true);
            return p.teleportTo(p.level().getServer().overworld(), 0.5, -60.0, 0.5, Set.of(), 0.0F, 0.0F, true);
         });
      });
      this.script.done(ANY, 2.0F);
   }

   private interface Job {
      void run(Minecraft var1) throws Exception;
   }

   private interface Test {
      boolean get(Minecraft var1) throws Exception;
   }
}
