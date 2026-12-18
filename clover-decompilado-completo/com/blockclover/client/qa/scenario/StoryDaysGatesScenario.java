package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.StoryClock;
import com.blockclover.stats.CloverStats;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class StoryDaysGatesScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final long FAR = 24010000L;
   private static final String MAY = "prelude/may_mark";
   private static final List<String> MONTHS = List.of("march", "april", "may", "june", "july", "august", "september");
   private int entryDay;
   private Path world;
   private String uuid;
   private String expectedStep;
   private JsonObject legacy;
   private long paid;
   private int statLevel;
   private long statXp;

   @Override
   public String description() {
      return "Personal calendar across every Hage month in a day-1000 realm and a reopened released May save";
   }

   @Override
   public long timeoutSeconds() {
      return 450L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action(
         "old_realm_first_visit",
         ANY,
         1.0F,
         (mc, log) -> {
            HageQa.teleport(mc, 83.0, 75.0, 35.0, 0.0F, 0.0F, GameType.SURVIVAL);
            HageQa.onServer(
               mc,
               p -> {
                  MinecraftServer srv = p.level().getServer();
                  CommandSourceStack source = srv.createCommandSourceStack().withSuppressedOutput();
                  srv.getCommands().performPrefixedCommand(source, "gamerule advance_time false");
                  srv.getCommands().performPrefixedCommand(source, "execute in blockclover:hage run time set 24010000");
                  QuestQa.reset(p);
                  QuestService.begin(p);
                  HageQa.result(
                     log,
                     "fresh_day_1_in_day_1000_realm",
                     p.level().getDefaultClockTime() == 24010000L && StoryClock.day(p) == 1,
                     "realm " + p.level().getDefaultClockTime() + ", date " + StoryClock.day(p)
                  );
                  return null;
               }
            );
         }
      );
      soloPause(s);

      for (int index = 0; index < MONTHS.size(); index++) {
         this.month(s, index);
      }

      s.action("stage_released_may_save", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestQa.reset(p);
         QuestQa.month(p, "may");
         QuestQa.start(p, "prelude/may_mark");
         QuestQa.step(p, "prelude/may_mark");
         QuestState state = QuestService.state(p);
         this.legacy = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().deepCopy();
         this.legacy.addProperty("schema", 11);
         this.legacy.remove("contentVersion");
         this.legacy.addProperty("day", 19);
         this.legacy.addProperty("hour", 14);
         this.legacy.addProperty("monthStartDay", 19);
         this.legacy.addProperty("migrationProbe", "keep the root field");
         this.legacy.getAsJsonObject("flags").addProperty("qa_may_migration_flag", true);
         this.legacy.addProperty("tracked", "prelude/may_mark");
         this.legacy.addProperty("waitDetour", false);
         JsonObject row = this.legacy.getAsJsonObject("quests").getAsJsonObject("prelude/may_mark");
         row.addProperty("migrationProbe", "keep the objective field");

         for (Entry<String, JsonElement> value : this.legacy.getAsJsonObject("quests").entrySet()) {
            value.getValue().getAsJsonObject().remove("stepId");
         }

         this.expectedStep = QuestService.currentStep(p, "prelude/may_mark").id;
         this.paid = state.xpEarned;
         this.statLevel = CloverStats.stats(p).level();
         this.statXp = CloverStats.stats(p).xp();
         this.uuid = p.getUUID().toString();
         this.world = p.level().getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
         return null;
      }));
      closeWorld(s, "before_migration");
      s.action("write_old_player_attachment_in_closed_qa_save", ANY, 0.1F, (mc, log) -> {
         Path levelDat = this.world.resolve("level.dat");

         try (Stream<Path> paths = Files.walk(this.world, 5)) {
            List<Path> files = paths.filter(f -> f.equals(levelDat) || f.getFileName().toString().equals(this.uuid + ".dat")).toList();
            int changed = 0;

            for (Path file : files) {
               CompoundTag root = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
               if (this.installLegacy(root)) {
                  NbtIo.writeCompressed(root, file);
                  changed++;
                  log.log("Installed schema 11 QA payload in " + this.world.relativize(file));
               }
            }

            if (changed == 0) {
               throw new IllegalStateException("No saved quest attachment in the isolated QA player data " + files);
            }
         }
      });
      reopen(s, "migration");
      this.verify(s, "migration");
      closeWorld(s, "once_more");
      reopen(s, "once_more");
      this.verify(s, "no_duplicate_backup");
      s.action(
         "leave_hage_on_migrated_save",
         ANY,
         0.2F,
         (mc, log) -> HageQa.onServer(mc, p -> p.teleportTo(p.level().getServer().overworld(), 0.5, -60.0, 0.5, Set.of(), 0.0F, 0.0F, true))
      );
      s.waitFor("overworld_sync", ANY, 0.2F, 35.0F, mc -> mc.level != null && mc.level.dimension() == Level.OVERWORLD && QuestClientModel.view().day() == 19);
      this.verify(s, "after_dimension_transfer");
      s.action("return_to_hage", ANY, 0.2F, (mc, log) -> HageQa.teleport(mc, 83.0, 75.0, 35.0, 0.0F, 0.0F, GameType.SURVIVAL));
      s.waitFor(
         "return_to_hage_synced", ANY, 0.2F, 35.0F, mc -> mc.level != null && mc.level.dimension() == HageWorld.LEVEL && QuestClientModel.view().day() == 19
      );
      s.action("enable_normal_death_screen", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.level().getGameRules().set(GameRules.IMMEDIATE_RESPAWN, false, p.level().getServer());
         return null;
      }));
      s.waitFor("real_survival_death", ANY, 0.1F, 30.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> {
               if (!p.isAlive()) {
                  return true;
               } else if (!p.isChangingDimension() && p.connection.hasClientLoaded()) {
                  p.kill(p.level());
                  return !p.isAlive();
               } else {
                  return false;
               }
            });
         } catch (Exception var2x) {
            throw new IllegalStateException(var2x);
         }
      });
      s.action("death_screen_respawn", DeathScreen.class, 1.1F, (mc, log) -> mc.player.respawn());
      s.waitFor(
         "respawned_with_own_date",
         ANY,
         0.2F,
         40.0F,
         mc -> mc.player != null && mc.player.isAlive() && QuestClientModel.view().day() == 19 && mc.gui.screen() == null
      );
      this.verify(s, "after_death_and_respawn");
      s.done(ANY, 0.1F);
   }

   private static void soloPause(ClientAudit.Script s) {
      AtomicReference<StoryDaysGatesScenario.Reading> latest = new AtomicReference<>();
      AtomicReference<StoryDaysGatesScenario.Reading> frozen = new AtomicReference<>();
      long[] capturedAt = new long[]{0L};
      Consumer<Post> probe = event -> {
         List<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
         if (!players.isEmpty()) {
            ServerPlayer p = players.getFirst();
            latest.set(new StoryDaysGatesScenario.Reading(StoryClock.day(p), StoryClock.timeOfDay(p), p.level().getGameTime()));
         }
      };
      s.action("observe_running_calendar", ClientAudit.InGame.class, 0.15F, (mc, log) -> NeoForge.EVENT_BUS.addListener(Post.class, probe));
      s.waitFor("server_has_simulated_personal_clock", ANY, 0.1F, 8.0F, mc -> latest.get() != null);
      s.action("escape_opens_solo_pause", ClientAudit.InGame.class, 0.1F, (mc, log) -> ClientAudit.Script.tapKey(mc, 256));
      s.waitFor("ordinary_menu_pauses_integrated_world", PauseScreen.class, 0.1F, 8.0F, mc -> mc.isPaused());
      s.action("sample_settled_pause", PauseScreen.class, 0.6F, (mc, log) -> {
         frozen.set(latest.get());
         capturedAt[0] = System.nanoTime();
      });
      s.waitFor("wall_time_passes_in_pause_menu", PauseScreen.class, 0.1F, 12.0F, mc -> System.nanoTime() - capturedAt[0] >= 2200000000L);
      s.action(
         "pause_preserves_personal_date_and_subhour_ticks",
         PauseScreen.class,
         0.1F,
         (mc, log) -> {
            HageQa.result(
               log,
               "paused_solo_does_not_earn_time",
               mc.isPaused() && frozen.get().equals(latest.get()),
               "before " + frozen.get() + ", after " + latest.get() + ", wall milliseconds " + (System.nanoTime() - capturedAt[0]) / 1000000L
            );
            ClientAudit.Script.press(mc, 256);
         }
      );
      s.waitFor("resume_advances_same_character", ClientAudit.InGame.class, 0.1F, 8.0F, mc -> !mc.isPaused() && latest.get().solar() > frozen.get().solar());
      s.action("close_calendar_probe", ANY, 0.1F, (mc, log) -> NeoForge.EVENT_BUS.unregister(probe));
   }

   private void month(ClientAudit.Script s, int index) {
      String name = MONTHS.get(index);
      s.waitFor(name + "_ordinary_month_visible", ANY, 0.1F, 35.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return QuestClientModel.view().started() && QuestClientModel.view().monthIndex() == index && QuestClientModel.view().montage() == null;
      });
      s.action(
         name + "_complete_only_required_main_objectives",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestState state = QuestService.state(p);
               this.entryDay = StoryClock.day(p);
               List<QuestData.Quest> quests = QuestLoader.data().quests.stream().filter(qx -> qx.kind.equals("main") && name.equals(qx.month)).toList();

               for (QuestData.Quest q : quests) {
                  if (!QuestRules.isDone(state, q.id) && !QuestQa.complete(p, q.id)) {
                     throw new IllegalStateException(q.id);
                  }
               }

               HageQa.result(
                  log,
                  name + "_closure_earned",
                  quests.stream().allMatch(qx -> QuestRules.isDone(state, qx.id)),
                  "quest fixtures paid once, " + quests.stream().map(qx -> qx.id).toList() + ", personal day " + this.entryDay
               );
               QuestQa.setStoryTime(p, this.entryDay, 17975);
               return null;
            }
         )
      );
      s.waitFor(
         name + "_natural_midnight",
         ANY,
         0.1F,
         25.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> StoryClock.day(p) == this.entryDay + 1 && QuestService.state(p).day == this.entryDay + 1 && p.level().getDefaultClockTime() == 24010000L
               );
            } catch (Exception var3x) {
               throw new IllegalStateException(var3x);
            }
         }
      );
      s.action(
         name + "_check_next_authored_month",
         ANY,
         0.3F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestState state = QuestService.state(p);
               boolean last = index == MONTHS.size() - 1;
               HageQa.result(
                  log,
                  name + "_next_month_or_departure",
                  last ? state.chapterDone : state.month == index + 1,
                  "month " + state.month + ", personal date " + state.day + ", realm " + p.level().getDefaultClockTime()
               );
               return null;
            }
         )
      );
   }

   private boolean installLegacy(CompoundTag compound) {
      Optional<CompoundTag> save = compound.getCompound("blockclover:quest_save");
      if (save.isPresent()) {
         save.get().putString("state", this.legacy.toString());
         compound.remove("blockclover:story_clock");
         compound.remove("blockclover:quest_upgrade_backups");
         return true;
      } else {
         boolean changed = false;

         for (String key : compound.keySet()) {
            if (compound.get(key) instanceof CompoundTag nested) {
               changed |= this.installLegacy(nested);
            }
         }

         return changed;
      }
   }

   private static void closeWorld(ClientAudit.Script s, String label) {
      s.action("save_and_leave_" + label, ANY, 0.1F, (mc, log) -> mc.disconnectFromWorld(Component.empty()));
      s.waitFor("closed_" + label, ANY, 0.1F, 45.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
   }

   private static void reopen(ClientAudit.Script s, String label) {
      s.action(
         "reopen_" + label,
         ANY,
         0.3F,
         (mc, log) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      s.waitFor("loaded_" + label, ANY, 0.2F, 45.0F, mc -> mc.getSingleplayerServer() != null && mc.player != null && QuestClientModel.view().started());
   }

   private void verify(ClientAudit.Script s, String label) {
      s.action(
         "check_" + label,
         ANY,
         0.2F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               JsonObject save = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json();
               JsonObject row = save.getAsJsonObject("quests").getAsJsonObject("prelude/may_mark");
               Map<String, String> backups = QuestQa.upgradeBackups(p);
               String backup = backups.get("schema-11-content-0");
               QuestData.Step step = QuestService.currentStep(p, "prelude/may_mark");
               HageQa.result(
                  log,
                  label + "_step_flags_unknowns_and_reward",
                  save.get("schema").getAsInt() == 12
                     && save.get("contentVersion").getAsInt() == 1
                     && step != null
                     && this.expectedStep.equals(step.id)
                     && this.expectedStep.equals(row.get("stepId").getAsString())
                     && this.legacy.get("migrationProbe").equals(save.get("migrationProbe"))
                     && this.legacy.getAsJsonObject("quests").getAsJsonObject("prelude/may_mark").get("migrationProbe").equals(row.get("migrationProbe"))
                     && save.getAsJsonObject("flags").get("qa_may_migration_flag").getAsBoolean()
                     && "prelude/may_mark".equals(QuestService.state(p).tracked)
                     && row.get("count").equals(this.legacy.getAsJsonObject("quests").getAsJsonObject("prelude/may_mark").get("count"))
                     && CloverStats.stats(p).level() == this.statLevel
                     && CloverStats.stats(p).xp() == this.statXp
                     && QuestService.state(p).xpEarned == this.paid
                     && QuestService.state(p).month == 2
                     && QuestService.state(p).day == 19
                     && StoryClock.day(p) == 19,
                  "quest " + (step == null ? "none" : step.id) + ", XP " + QuestService.state(p).xpEarned + ", date " + StoryClock.day(p)
               );
               HageQa.result(
                  log,
                  label + "_one_exact_backup",
                  backups.size() == 1 && backup != null && this.legacy.equals(JsonParser.parseString(backup)),
                  "stored revisions " + backups.keySet()
               );
               return null;
            }
         )
      );
   }

   private record Reading(int day, int solar, long worldTick) {
   }
}
