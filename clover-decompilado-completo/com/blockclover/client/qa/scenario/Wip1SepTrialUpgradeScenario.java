package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.StoryClock;
import com.blockclover.quest.site.Spars;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.Stat;
import com.blockclover.worldgen.HageWorld;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.BackupConfirmScreen.Listener;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public final class Wip1SepTrialUpgradeScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Path FIXTURE = Path.of("C:\\Users\\hunt3\\SuiteSandboxes\\copies\\jar-check-2026-12-10\\fixtures\\Dec10Wip1Save");
   private static final String FIXTURE_PLAYER_FILE = "507a5553-c76b-3a48-a419-5ebdf6c30e54.dat";
   private static final String COPY_WORLD = "Dec10Wip1SepTrialCopy";
   private static final String TRIAL = "prelude/sep_final_trial";
   private static final List<String> PRE_TRIAL_QUESTS = List.of(
      "prelude/m6",
      "prelude/m1",
      "prelude/m2",
      "prelude/m3",
      "prelude/m4",
      "prelude/m5",
      "prelude/m7",
      "prelude/apr_water",
      "prelude/may_mark",
      "prelude/jun_grow",
      "prelude/jul_wolves",
      "prelude/aug_spar",
      "prelude/sep_inspect"
   );
   private JuneFightPlayer pilot;
   private boolean pilotStarted;
   private boolean backupProceeded;
   private float knightMaxHp;
   private float knightLowestHp = Float.MAX_VALUE;
   private int boutsStarted;
   private int boutsWon;
   private int boutsLost;
   private int lastBoutCount;
   private boolean inBout;
   private long boutStartMs;
   private long lastInteractTick;
   private long lastReplyTick;

   @Override
   public String description() {
      return "Dec10-wip1 save copy loads on current sources, reloads mid-September trial from disk, and completes the trial";
   }

   @Override
   public long timeoutSeconds() {
      return 600L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("alive", ANY, 0.0F, 30.0F, mc -> mc.player != null && mc.level != null);
      s.action("copy_fixture_and_disconnect", ANY, 0.2F, (mc, log) -> {
         String playerUuid = mc.player.getStringUUID();
         Path dst = mc.gameDirectory.toPath().resolve("saves").resolve("Dec10Wip1SepTrialCopy");

         try {
            copyFixture(FIXTURE, dst, playerUuid);
         } catch (IOException var6) {
            throw new IllegalStateException("Failed to copy Dec10Wip1Save fixture", var6);
         }

         log.log("Copied Dec10Wip1Save to " + dst + " (mirrored player dat for " + playerUuid + ")");
         this.backupProceeded = false;
         mc.disconnectFromWorld(Component.empty());
      });
      s.waitFor("initial_world_closed", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      s.action("open_wip1_copy", ANY, 0.2F, (mc, log) -> mc.createWorldOpenFlows().openWorld("Dec10Wip1SepTrialCopy", () -> {}));
      s.waitFor("wip1_copy_loaded", ANY, 0.0F, 120.0F, mc -> {
         this.proceedBackupScreen(mc);
         return mc.level != null && mc.player != null && mc.getSingleplayerServer() != null && mc.gui.screen() == null;
      });
      s.action(
         "verify_wip1_load_and_stage_mid_trial",
         ANY,
         0.5F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestState state = QuestService.state(p);
               QuestData.Step step = QuestService.currentStep(p, "prelude/m6");
               CloverGrimoires.Book owned = CloverPlayerGrimoire.owned(p);
               int day = StoryClock.day(p);
               int timeOfDay = StoryClock.timeOfDay(p);
               boolean inHage = p.level().dimension() == HageWorld.LEVEL;
               boolean loadedOk = inHage
                  && state != null
                  && state.schema == 12
                  && owned != null
                  && "revchi".equals(owned.id())
                  && step != null
                  && "s4".equals(step.id)
                  && day >= 1
                  && timeOfDay > 0;
               HageQa.result(
                  log,
                  "wip1_save_loaded_intact",
                  loadedOk,
                  "dim="
                     + p.level().dimension().identifier()
                     + " schema="
                     + (state == null ? -1 : state.schema)
                     + " book="
                     + (owned == null ? "none" : owned.id())
                     + " m6Step="
                     + (step == null ? "null" : step.id)
                     + " day="
                     + day
                     + " timeOfDay="
                     + timeOfDay
               );
               p.setGameMode(GameType.SURVIVAL);

               for (String q : PRE_TRIAL_QUESTS) {
                  QuestQa.complete(p, q);
               }

               CloverStats.setLevel(p, 9);
               PlayerStats stats = CloverStats.stats(p);
               int unspent = Math.max(0, stats.unspent(CloverStats.table()));
               if (unspent > 0) {
                  int body = (unspent + 1) / 2;
                  int power = unspent - body;
                  if (body > 0) {
                     CloverStats.train(p, Stat.BODY, body);
                  }

                  if (power > 0) {
                     CloverStats.train(p, Stat.POWER, power);
                  }
               }

               PlayerStats trained = CloverStats.stats(p);
               log.log(
                  "Staged Lv 9 stats: body="
                     + trained.trained().body()
                     + " power="
                     + trained.trained().power()
                     + " unspent="
                     + trained.unspent(CloverStats.table())
               );
               QuestQa.month(p, "september");
               QuestQa.start(p, "prelude/sep_final_trial");

               for (int i = 0; i < 6; i++) {
                  QuestData.Step cur = QuestService.currentStep(p, "prelude/sep_final_trial");
                  if (cur == null || "bout".equals(cur.id)) {
                     break;
                  }

                  QuestQa.step(p, "prelude/sep_final_trial");
               }

               QuestQa.setStoryTime(p, Math.max(StoryClock.day(p), 20), 4000);
               CloverPages.refresh(p);
               CloverGrimoires.Book revchi = CloverPlayerGrimoire.owned(p);
               if (revchi != null) {
                  p.getInventory().setItem(0, CloverPlayerGrimoire.stack(revchi));
                  p.getInventory().setSelectedSlot(0);
               }

               p.setHealth(p.getMaxHealth());
               CloverMana.fill(p);
               p.getFoodData().setFoodLevel(20);
               QuestQa.goTo(p, "skull");
               MinecraftServer srv = p.level().getServer();
               CommandSourceStack src = srv.createCommandSourceStack().withSuppressedOutput();
               srv.getCommands().performPrefixedCommand(src, "gamerule advance_time false");
               srv.getCommands().performPrefixedCommand(src, "gamerule spawn_mobs false");
               srv.getCommands().performPrefixedCommand(src, "execute in blockclover:hage run time set 4000");
               return null;
            }
         )
      );
      s.action("save_and_disconnect_mid_trial", ANY, 1.0F, (mc, log) -> {
         this.backupProceeded = false;
         mc.disconnectFromWorld(Component.empty());
      });
      s.waitFor("mid_trial_world_closed", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      s.action("reopen_mid_trial_from_disk", ANY, 0.2F, (mc, log) -> mc.createWorldOpenFlows().openWorld("Dec10Wip1SepTrialCopy", () -> {}));
      s.waitFor("mid_trial_reloaded", ANY, 0.0F, 120.0F, mc -> {
         this.proceedBackupScreen(mc);
         return mc.level != null && mc.player != null && mc.getSingleplayerServer() != null && mc.gui.screen() == null;
      });
      s.action(
         "verify_mid_trial_reload",
         ANY,
         0.5F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               CloverGrimoires.Book owned = CloverPlayerGrimoire.owned(p);
               QuestData.Step step = QuestService.currentStep(p, "prelude/sep_final_trial");
               int level = CloverStats.stats(p).level();
               boolean ok = p.level().dimension() == HageWorld.LEVEL
                  && owned != null
                  && "revchi".equals(owned.id())
                  && level == 9
                  && step != null
                  && "bout".equals(step.id);
               HageQa.result(
                  log,
                  "wip1_mid_sep_trial_reloaded",
                  ok,
                  "dim="
                     + p.level().dimension().identifier()
                     + " book="
                     + (owned == null ? "none" : owned.id())
                     + " Lv="
                     + level
                     + " trialStep="
                     + (step == null ? "null" : step.id)
               );
               this.pilot = new JuneFightPlayer(log);
               this.pilotStarted = false;
               this.inBout = false;
               this.lastBoutCount = 0;
               this.boutStartMs = System.currentTimeMillis();
               return null;
            }
         )
      );
      s.waitFor("fight_passing_knight", ANY, 0.0F, 480.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         if (mc.player == null || mc.level == null) {
            return false;
         } else if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
            return false;
         } else {
            JuneFightPlayer.Frame frame = server(mc, p -> {
               QuestData.Step cur = QuestService.currentStep(p, "prelude/sep_final_trial");
               if (cur != null && "bout".equals(cur.id)) {
                  QuestState.Progress qs = QuestService.state(p).quests.get("prelude/sep_final_trial");
                  int count = qs == null ? 0 : qs.count;
                  Mob rival = Spars.rival(p);
                  if (rival != null && rival.isAlive()) {
                     if (!this.pilotStarted) {
                        this.pilot.start(p, "prelude/sep_final_trial");
                        this.pilotStarted = true;
                     }

                     if (!this.inBout) {
                        this.inBout = true;
                        this.boutsStarted++;
                        this.knightMaxHp = rival.getMaxHealth();
                     }

                     this.knightLowestHp = Math.min(this.knightLowestHp, rival.getHealth());
                     return this.pilot.observe(p, List.of(rival));
                  } else {
                     if (this.inBout) {
                        this.inBout = false;
                        if (count > this.lastBoutCount) {
                           this.boutsWon++;
                        } else {
                           this.boutsLost++;
                        }

                        this.lastBoutCount = count;
                     }

                     return this.pilotStarted ? this.pilot.observe(p, List.of()) : new JuneFightPlayer.Frame(List.of(), false, 0L, false, false, 0L, null);
                  }
               } else {
                  return null;
               }
            });
            if (frame == null) {
               if (this.inBout) {
                  this.inBout = false;
                  this.boutsWon++;
               }

               if (this.pilot != null) {
                  this.pilot.releaseTrialKeys();
               }

               PreludeBot.release(mc);
               return true;
            } else {
               if (frame.ids().isEmpty()) {
                  if (this.pilot != null) {
                     this.pilot.releaseTrialKeys();
                  }

                  PreludeBot.release(mc);
               } else {
                  mc.player.getInventory().setSelectedSlot(0);
                  this.pilot.trialControls(mc, frame);
               }

               return false;
            }
         }
      });
      s.action(
         "verify_bout_and_knight_hp",
         ANY,
         0.4F,
         (mc, log) -> {
            long sec = Math.max(0L, (System.currentTimeMillis() - this.boutStartMs) / 1000L);
            HageQa.onServer(
               mc,
               p -> {
                  if (this.pilotStarted) {
                     this.pilot.finish(p);
                  }

                  QuestData.Step step = QuestService.currentStep(p, "prelude/sep_final_trial");
                  boolean hpLocked = this.knightMaxHp >= 489.0F && this.knightMaxHp <= 499.0F;
                  HageQa.result(
                     log,
                     "wip1_knight_locked_hp",
                     hpLocked,
                     String.format(
                        Locale.ROOT, "knightMaxHp=%.1f lowestHp=%.1f", this.knightMaxHp, this.knightLowestHp == Float.MAX_VALUE ? 0.0F : this.knightLowestHp
                     )
                  );
                  HageQa.result(
                     log,
                     "wip1_trial_bout_won",
                     step != null && "verdict".equals(step.id),
                     String.format(
                        Locale.ROOT,
                        "step=%s time=%ds boutsStarted=%d won=%d lost=%d",
                        step == null ? "done" : step.id,
                        sec,
                        this.boutsStarted,
                        this.boutsWon,
                        this.boutsLost
                     )
                  );
                  return null;
               }
            );
         }
      );
      s.waitFor("verdict_knight_ready", ANY, 0.0F, 20.0F, mc -> findKnight(mc) != null);
      s.action(
         "check_verdict_knight_once",
         ANY,
         0.5F,
         (mc, log) -> {
            int drawn = 0;

            for (Entity e : mc.level.entitiesForRendering()) {
               if (e instanceof CloverPerson c && "knight".equals(c.npcId()) && c.isSilent() && c.isAlive()) {
                  drawn++;
               }
            }

            int serverCount = HageQa.onServer(
               mc,
               p -> p.level()
                  .getEntitiesOfClass(
                     CloverPerson.class,
                     p.getBoundingBox().inflate(48.0),
                     cx -> "knight".equals(cx.npcId()) && cx.isSilent() && cx.isAlive() && cx.broadcastToPlayer(p)
                  )
                  .size()
            );
            HageQa.result(log, "wip1_verdict_knight_once", serverCount == 1 && drawn == 1, serverCount + " on the server, " + drawn + " drawn");
         }
      );
      s.waitFor("complete_verdict_talk", ANY, 0.0F, 25.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         if (Boolean.TRUE.equals(server(mc, p -> QuestRules.isDone(QuestService.state(p), "prelude/sep_final_trial")))) {
            return true;
         } else {
            long now = mc.level.getGameTime();
            if (QuestClientModel.dialogue() != null) {
               if (now >= this.lastReplyTick) {
                  try {
                     ClientAudit.Script.tapKey(mc, 257);
                  } catch (ReflectiveOperationException var8) {
                     throw new IllegalStateException("enter reply", var8);
                  }

                  this.lastReplyTick = now + 8L;
               }

               return false;
            } else {
               CloverPerson knight = findKnight(mc);
               if (knight != null && mc.gameMode != null && now >= this.lastInteractTick) {
                  if (knight.distanceToSqr(mc.player) > 12.25) {
                     Vec3 near = knight.position().add(2.0, 0.0, 0.0);
                     double ky = knight.getY();
                     server(mc, p -> {
                        p.teleportTo(p.level(), near.x, ky, near.z, Set.of(), 90.0F, 0.0F, true);
                        return null;
                     });
                  }

                  mc.gameMode.interact(mc.player, knight, new EntityHitResult(knight, knight.getEyePosition().add(0.0, -0.3, 0.0)), InteractionHand.MAIN_HAND);
                  this.lastInteractTick = now + 12L;
               }

               return false;
            }
         }
      });
      s.action(
         "verify_trial_finished",
         ANY,
         0.3F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestState state = QuestService.state(p);
               boolean done = QuestRules.isDone(state, "prelude/sep_final_trial");
               boolean sendoffOpen = QuestRules.isActive(state, "prelude/sep_sendoff")
                  || QuestService.currentStep(p, "prelude/sep_sendoff") != null
                  || QuestLoader.data().quest("prelude/sep_sendoff") != null;
               HageQa.result(
                  log,
                  "wip1_sep_final_trial_completed",
                  done && sendoffOpen,
                  "trialDone="
                     + done
                     + " tracked="
                     + state.tracked
                     + " active="
                     + QuestRules.activeQuests(QuestLoader.data(), state).stream().map(q -> q.id).toList()
               );
               return null;
            }
         )
      );
      s.done(ANY, 0.3F);
   }

   private void proceedBackupScreen(Minecraft mc) {
      if (mc.gui.screen() instanceof BackupConfirmScreen backup && !this.backupProceeded) {
         this.backupProceeded = true;

         try {
            Field proceed = BackupConfirmScreen.class.getDeclaredField("onProceed");
            proceed.setAccessible(true);
            ((Listener)proceed.get(backup)).proceed(false, false);
         } catch (ReflectiveOperationException var4) {
            throw new IllegalStateException("could not answer backup screen", var4);
         }
      }
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> fn) {
      try {
         return HageQa.onServer(mc, fn);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static CloverPerson findKnight(Minecraft mc) {
      if (mc.level != null && mc.player != null) {
         CloverPerson best = null;

         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof CloverPerson c
               && "knight".equals(c.npcId())
               && c.isSilent()
               && c.isAlive()
               && (best == null || c.distanceToSqr(mc.player) < best.distanceToSqr(mc.player))) {
               best = c;
            }
         }

         return best;
      } else {
         return null;
      }
   }

   private static void copyFixture(final Path src, final Path dst, String targetUuid) throws IOException {
      if (!Files.isDirectory(src)) {
         throw new IOException("Fixture save not found: " + src);
      } else {
         if (Files.exists(dst)) {
            Files.walkFileTree(dst, new SimpleFileVisitor<Path>() {
               public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                  Files.deleteIfExists(file);
                  return FileVisitResult.CONTINUE;
               }

               public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                  Files.deleteIfExists(dir);
                  return FileVisitResult.CONTINUE;
               }
            });
         }

         Files.walkFileTree(src, new SimpleFileVisitor<Path>() {
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
               Files.createDirectories(dst.resolve(src.relativize(dir)));
               return FileVisitResult.CONTINUE;
            }

            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
               if ("session.lock".equals(file.getFileName().toString())) {
                  return FileVisitResult.CONTINUE;
               } else {
                  Files.copy(file, dst.resolve(src.relativize(file)), StandardCopyOption.REPLACE_EXISTING);
                  return FileVisitResult.CONTINUE;
               }
            }
         });
         Path origPlayer = dst.resolve("players").resolve("data").resolve("507a5553-c76b-3a48-a419-5ebdf6c30e54.dat");
         Path targetPlayer = dst.resolve("players").resolve("data").resolve(targetUuid + ".dat");
         if (Files.isRegularFile(origPlayer) && !origPlayer.equals(targetPlayer)) {
            Files.copy(origPlayer, targetPlayer, StandardCopyOption.REPLACE_EXISTING);
         }
      }
   }
}
