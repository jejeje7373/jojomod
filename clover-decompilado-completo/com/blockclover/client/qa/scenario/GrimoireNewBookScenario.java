package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.unlock.UnlockCaption;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.UnlockCaptionPaint;
import com.blockclover.client.ui.roll.GrimoireRollScreen;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.magic.GrimoireUnlockRules;
import com.blockclover.magic.PageLocks;
import com.blockclover.magic.PagePresentation;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.magic.UnlockMomentMotion;
import com.blockclover.network.NewBookMomentPayload;
import com.blockclover.network.RerollActionPayload;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollRules;
import com.blockclover.rerolls.RerollState;
import com.blockclover.stats.CloverStats;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

public final class GrimoireNewBookScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> ROLL = GrimoireRollScreen.class;
   private final List<String> heard = new ArrayList<>();
   private final Consumer<PlaySoundEvent> onSound = e -> {
      SoundInstance s = e.getOriginalSound();
      if (s != null && UnlockMoment.active()) {
         this.heard.add((s.getSource() == SoundSource.UI ? "" : "!") + s.getIdentifier().getPath());
      }
   };
   private final Set<String> flagged = new HashSet<>();
   private ClientAudit.Script audit;
   private RerollState savedRerolls;
   private CloverPlayerGrimoire savedBooks;
   private UnlockMarks savedMarks;
   private GameType savedMode;
   private int savedLevel;
   private Difficulty savedDifficulty;
   private String heldOther = "";
   private List<String> expected = List.of();
   private String accepted = "";
   private double opened;
   private double leftAt;
   private long pressed;

   @Override
   public String description() {
      return "New grimoire moment: reroll, ceremony, ACCEPT, close writes exactly the owned pages once; DENY and STORE play nothing; Space skips; a relog resumes; a held other edition does not skip it";
   }

   @Override
   public long timeoutSeconds() {
      return 600L;
   }

   private static double seconds() {
      return UnlockMoment.state()[0];
   }

   private static String equipped(Minecraft mc) {
      CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(mc.player);
      return book == null ? "" : book.id();
   }

   private static boolean quiet(Minecraft mc) throws Exception {
      return !UnlockMoment.active()
         && UnlockMomentQueue.queue().isEmpty()
         && HageQa.onServer(
            mc,
            p -> !PagePresentation.active(p)
               && ((UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS)).pending().isEmpty()
               && ((PagePresentation.Clock)p.getData(CloverAttachments.PAGE_CLOCK)).token() == 0L
         );
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.audit = s;
      s.waitFor("world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      s.action("respawn_if_needed", ANY, 0.0F, (mc, log) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.action("drop_leftover_roll", ANY, 0.2F, (mc, log) -> {
         boolean dropped = HageQa.onServer(mc, p -> {
            RerollState r = CloverRerolls.of(p);
            if (r.pending().isEmpty()) {
               return false;
            } else {
               CloverRerolls.set(p, new RerollState(r.grimoire(), r.race(), r.status(), r.bag(), r.slots(), r.stored(), ""));
               log.log("dropped a leftover pending roll: " + r.pending());
               return true;
            }
         });
         if (dropped) {
            GrimoireRollScreen.qaForget();
         }
      });
      s.waitFor("screens_closed", ANY, 0.5F, 15.0F, mc -> {
         if (mc.gui.screen() != null) {
            mc.gui.setScreen(null);
         }

         return mc.gui.screen() == null;
      });
      s.action(
         "clear_unlock_moment",
         GAME,
         0.5F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               this.savedRerolls = CloverRerolls.of(p);
               this.savedBooks = CloverPlayerGrimoire.of(p);
               this.savedMarks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
               this.savedMode = p.gameMode.getGameModeForPlayer();
               this.savedLevel = CloverStats.stats(p).level();
               this.savedDifficulty = p.level().getServer().getWorldData().getDifficulty();
               Set<String> books = new HashSet<>();
               Set<String> known = new HashSet<>();
               GrimoirePathRules.paths().forEach((book, path) -> {
                  books.add(book);
                  known.addAll(path);
               });
               QuestState story = QuestService.state(p);
               if (!books.isEmpty() && this.savedMarks.books().containsAll(books) && this.savedMarks.known().containsAll(known)) {
                  this.savedMarks = UnlockMarks.NONE;
                  log.log("healed the unlock marks an earlier cut-short run left behind");
               }

               if (story != null) {
                  List<String> orphans = books.stream()
                     .flatMap(book -> GrimoirePathRules.steps(book).stream().limit(3L))
                     .map(GrimoirePathRules.Step::quest)
                     .filter(quest -> quest != null && !story.quests.containsKey(quest) && story.flags.getOrDefault(QuestRules.doneFlag(quest), false))
                     .distinct()
                     .toList();
                  if (!orphans.isEmpty()) {
                     orphans.forEach(quest -> story.flags.remove(QuestRules.doneFlag(quest)));
                     QuestService.saveSiteState(p);
                     log.log("healed story steps an earlier cut-short run left flagged done: " + orphans);
                  }
               }

               p.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(books, known, List.of(), List.of()));
               p.removeData(CloverAttachments.PAGE_BOOKMARKS);
               CloverPages.refresh(p);
               return null;
            }
         )
      );
      s.waitFor("unlock_clear", GAME, 0.2F, 40.0F, mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty());
      s.command("peaceful", GAME, 0.2F, "difficulty peaceful");
      s.command("clear_mobs", GAME, 0.2F, "kill @e[type=!minecraft:player]");
      s.command("noon", GAME, 0.1F, "time set noon");
      s.command("clear_sky", GAME, 0.1F, "weather clear");
      s.command("ground", GAME, 0.2F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 0");
      s.command("clear_inventory", GAME, 0.2F, "clear @a");
      size(s, "", GAME, 1920, 1080);
      s.action("stage", GAME, 0.8F, (mc, log) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         NeoForge.EVENT_BUS.addListener(PlaySoundEvent.class, this.onSound);
         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.SURVIVAL);
            p.resetFallDistance();
            p.setHealth(p.getMaxHealth());
            CloverStats.rollIfNeeded(p);
            CloverStats.setLevel(p, 7);
            QuestState story = QuestService.state(p);
            if (story != null) {
               for (CloverGrimoires.Book book : CloverGrimoires.books()) {
                  List<GrimoirePathRules.Step> path = GrimoirePathRules.steps(book.id());

                  for (int i = 0; i < Math.min(3, path.size()); i++) {
                     String quest = path.get(i).quest();
                     if (quest != null && quest.startsWith("prelude/") && !story.flags.getOrDefault(QuestRules.doneFlag(quest), false)) {
                        story.flags.put(QuestRules.doneFlag(quest), true);
                        this.flagged.add(QuestRules.doneFlag(quest));
                     }
                  }
               }
            }

            log.log("staged level 7, story " + (story == null ? "off (first pages only)" : "steps " + this.flagged));
            CloverRerolls.set(p, new RerollState(6, 0, 0, false, 0, List.of(), ""));
            p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("magna")));
            CloverPages.refresh(p);
            return null;
         });
      });
      s.command("give_bag", GAME, 0.3F, "clover rerolls bag @a true");
      s.waitFor(
         "staged",
         GAME,
         0.2F,
         5.0F,
         mc -> CloverRerolls.of(mc.player).grimoire() == 6
            && CloverRerolls.of(mc.player).bag()
            && equipped(mc).equals("magna")
            && UnlockMomentQueue.queue().isEmpty()
      );
      s.action("count_moments", GAME, 0.2F, (mc, log) -> this.opened = UnlockMoment.state()[3]);

      for (String[] plain : new String[][]{{"deny", "3"}, {"store", "2"}}) {
         String tag = plain[0];
         this.roll(s, tag);
         this.decide(s, tag, plain[1].equals("3") ? 51 : 50, tag);
         this.close(s, tag);
         s.action(
            tag + "_plays_nothing",
            GAME,
            2.5F,
            (mc, log) -> HageQa.result(
               log,
               tag + "_plays_nothing",
               quiet(mc) && UnlockMoment.state()[3] == this.opened && equipped(mc).equals("magna") && "".equals(GrimoireRollScreen.lastClosed()),
               "moments opened " + UnlockMoment.state()[3] + ", equipped " + equipped(mc)
            )
         );
      }

      this.accept(s, "accept");
      s.waitFor("accept_rising", GAME, 0.0F, 3.0F, mc -> seconds() >= 0.3);
      s.capture("1920x1080_third_rise", GAME, 0.0F);
      s.waitFor("accept_first_page_writing", GAME, 0.0F, 5.0F, mc -> seconds() >= this.plan().pages().getFirst().write() + 0.55);
      s.capture("1920x1080_first_writing_page_1", GAME, 0.0F);
      s.check(
         "accept_caption_is_the_new_books",
         GAME,
         0.0F,
         mc -> {
            UnlockCaptionPaint.Model m = UnlockCaption.shown();
            return m != null
               && m.id().equals(this.expected.getFirst())
               && m.title().equals("YOUR NEW GRIMOIRE")
               && (this.expected.size() == 1 ? m.count() == null : ("1 OF " + this.expected.size()).equals(m.count()));
         }
      );
      s.waitFor("accept_last_page_lit", GAME, 0.0F, 40.0F, mc -> !UnlockMoment.active() || seconds() >= this.plan().pages().getLast().lit() + 0.3);
      s.capture("1920x1080_first_last_page_lit", GAME, 0.0F);
      s.waitFor("accept_going_back", GAME, 0.0F, 6.0F, mc -> !UnlockMoment.active() || seconds() >= this.plan().closing().zoomOut() + 0.26);
      s.capture("1920x1080_third_return", GAME, 0.0F);
      s.waitFor(
         "accept_moment_over",
         GAME,
         0.0F,
         10.0F,
         mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty() && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK
      );
      s.action(
         "accept_wrote_its_pages_once",
         GAME,
         0.3F,
         (mc, log) -> {
            long written = this.heard.stream().filter(h -> h.equals("ui/page_written")).count();
            long turns = this.heard.stream().filter(h -> h.contains("book_pages")).count();
            HageQa.result(
               log,
               "accept_every_page_shown",
               quiet(mc) && UnlockMoment.state()[3] == this.opened + 1.0 && UnlockMoment.state()[2] == this.expected.size(),
               this.expected.size() + " pages, acknowledged " + UnlockMoment.state()[2] + ", moments opened " + (UnlockMoment.state()[3] - this.opened)
            );
            HageQa.result(
               log,
               "accept_one_cue_per_page_on_the_ui_bus",
               written == this.expected.size() && turns == this.expected.size() && this.heard.stream().noneMatch(h -> h.startsWith("!")),
               this.heard.toString()
            );
            ClientPacketDistributor.sendToServer(new NewBookMomentPayload(), new CustomPacketPayload[0]);
         }
      );
      s.action(
         "accept_not_replayed",
         GAME,
         2.5F,
         (mc, log) -> HageQa.result(
            log, "accept_not_replayed", quiet(mc) && UnlockMoment.state()[3] == this.opened + 1.0, "moments opened " + (UnlockMoment.state()[3] - this.opened)
         )
      );
      size(s, "skip_", GAME, 854, 480);
      this.accept(s, "skip");
      s.waitFor("skip_rising", GAME, 0.0F, 3.0F, mc -> seconds() >= 0.3);
      s.capture("854x480_third_rise", GAME, 0.0F);
      s.waitFor("skip_first_page_writing", GAME, 0.0F, 5.0F, mc -> seconds() >= this.plan().pages().getFirst().write() + 0.55);
      s.capture("854x480_first_writing_page_1", GAME, 0.0F);
      s.action("skip_space", GAME, 0.0F, (mc, log) -> {
         this.leftAt = seconds();
         this.pressed = System.nanoTime();
         this.heard.clear();
         ClientAudit.Script.tapKey(mc, 32);
      });
      s.waitFor("skip_going_back", GAME, 0.0F, 3.0F, mc -> !UnlockMoment.active() || seconds() >= this.plan().closing().zoomOut() + 0.2);
      s.capture("854x480_third_return", GAME, 0.0F);
      s.waitFor("skip_moment_over", GAME, 0.0F, 6.0F, mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty());
      s.action(
         "skip_went_to_the_close",
         GAME,
         0.2F,
         (mc, log) -> {
            double took = (System.nanoTime() - this.pressed) * 1.0E-9;
            double rest = this.plan().end() - this.leftAt;
            double close = this.plan().end() - this.plan().closing().at();
            HageQa.result(
               log,
               "skip_went_to_the_close",
               quiet(mc)
                  && took < close + 1.2
                  && (this.expected.size() == 1 || took < rest - 1.0)
                  && this.heard.stream().noneMatch(h -> h.equals("ui/page_written")),
               String.format(
                  Locale.ROOT,
                  "Space at %.2f s of %.2f (%d pages): over %.2f s later (the close alone is %.2f s); cues after it %s",
                  this.leftAt,
                  this.plan().end(),
                  this.expected.size(),
                  took,
                  close,
                  this.heard
               )
            );
         }
      );
      size(s, "relog_", GAME, 1920, 1080);
      this.accept(s, "relog");
      s.waitFor("relog_first_page_writing", GAME, 0.0F, 5.0F, mc -> seconds() >= this.plan().pages().getFirst().write() + 0.4);
      s.action("relog_out", GAME, 0.0F, (mc, log) -> {
         this.leftAt = seconds();
         HageQa.onServer(mc, p -> {
            QuestState story = QuestService.state(p);
            if (story != null) {
               this.flagged.forEach(story.flags::remove);
            }

            this.flagged.clear();
            QuestService.saveSiteState(p);
            return null;
         });
         mc.disconnectFromWorld(Component.empty());
      });
      s.waitFor("relog_title", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      s.check("relog_moment_gone_with_the_world", ANY, 0.0F, mc -> !UnlockMoment.active());
      s.action(
         "relog_in", ANY, 1.0F, (mc, log) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      s.waitFor("relog_back_in", ANY, 0.5F, 120.0F, mc -> mc.player != null && mc.getSingleplayerServer() != null);
      s.waitFor("relog_moment_resumes", ANY, 0.0F, 40.0F, mc -> {
         if (mc.gui.screen() != null && mc.gui.screen().getClass().getName().startsWith("com.blockclover.")) {
            this.audit.log("relog: closed " + mc.gui.screen().getClass().getSimpleName());
            mc.gui.setScreen(null);
         }

         return UnlockMoment.active();
      });
      s.action(
         "relog_resumed_where_it_was",
         GAME,
         0.0F,
         (mc, log) -> HageQa.result(
            log,
            "relog_resumed_where_it_was",
            UnlockMoment.state()[6] == 1.0 && UnlockMoment.moves().equals(this.expected) && seconds() >= this.leftAt - 0.25 && seconds() < this.leftAt + 2.0,
            String.format(
               Locale.ROOT,
               "left at %.2f s, back at %.2f s, new book %s, pages %s",
               this.leftAt,
               seconds(),
               UnlockMoment.state()[6] == 1.0,
               UnlockMoment.moves()
            )
         )
      );
      s.capture("1920x1080_first_resumed_after_relog", GAME, 0.4F);
      s.waitFor("relog_moment_over", GAME, 0.0F, 40.0F, mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty());
      s.action(
         "relog_finished",
         GAME,
         0.3F,
         (mc, log) -> HageQa.result(log, "relog_finished_once", quiet(mc) && equipped(mc).equals(this.accepted), "equipped " + equipped(mc))
      );
      this.accept(s, "held", true);
      s.waitFor("held_book_open", GAME, 0.0F, 4.0F, mc -> !UnlockMoment.active() || seconds() >= UnlockMomentMotion.data(true).firstTurn() + 0.15);
      s.action(
         "held_plays_on_the_accepted_book",
         GAME,
         0.0F,
         (mc, log) -> {
            HageQa.result(
               log,
               "held_plays_on_the_accepted_book",
               UnlockMoment.active() && UnlockMoment.view(this.accepted) != null && equipped(mc).equals(this.accepted),
               "holding " + this.heldOther + ", moment on " + this.accepted + " " + (UnlockMoment.view(this.accepted) != null) + ", equipped " + equipped(mc)
            );
            ClientAudit.Script.tapKey(mc, 32);
         }
      );
      s.waitFor("held_moment_over", GAME, 0.0F, 8.0F, mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty());
      s.action(
         "held_once_then_hand_again",
         GAME,
         2.0F,
         (mc, log) -> {
            HageQa.result(
               log,
               "held_once_then_hand_again",
               quiet(mc) && UnlockMoment.state()[3] == this.opened + 1.0 && equipped(mc).equals(this.heldOther),
               "moments opened " + (UnlockMoment.state()[3] - this.opened) + ", equipped " + equipped(mc)
            );
            HageQa.onServer(mc, p -> {
               p.getInventory().setItem(p.getInventory().getSelectedSlot(), ItemStack.EMPTY);
               return null;
            });
         }
      );
      s.action("restore", GAME, 0.3F, (mc, log) -> {
         NeoForge.EVENT_BUS.unregister(this.onSound);
         HageQa.onServer(mc, p -> {
            QuestState story = QuestService.state(p);
            if (story != null) {
               this.flagged.forEach(story.flags::remove);
            }

            QuestService.saveSiteState(p);
            CloverStats.setLevel(p, this.savedLevel);
            CloverRerolls.set(p, this.savedRerolls);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
            p.setData(CloverAttachments.UNLOCK_MARKS, this.savedMarks);
            p.removeData(CloverAttachments.PAGE_BOOKMARKS);
            p.setGameMode(this.savedMode);
            if (this.savedDifficulty != null) {
               p.level().getServer().setDifficulty(this.savedDifficulty, true);
            }

            CloverPages.refresh(p);
            return null;
         });
      });
      s.done(ANY, 1.0F);
   }

   static void settle(ClientAudit.Script s, String tag) {
      s.waitFor(tag + "_new_book_moment", GAME, 0.0F, 8.0F, mc -> UnlockMoment.active() && UnlockMoment.state()[6] == 1.0);
      s.waitFor(tag + "_new_book_open", GAME, 0.0F, 4.0F, mc -> !UnlockMoment.active() || seconds() >= UnlockMomentMotion.data(true).firstTurn() + 0.15);
      s.action(tag + "_new_book_skip", GAME, 0.0F, (mc, log) -> ClientAudit.Script.tapKey(mc, 32));
      s.waitFor(tag + "_new_book_over", GAME, 0.0F, 8.0F, mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty());
   }

   private UnlockMomentMotion.Plan plan() {
      return UnlockMomentMotion.momentPlan(UnlockMomentMotion.data(true), Math.max(1, this.expected.size()));
   }

   private static void size(ClientAudit.Script s, String tag, Class<?> screen, int w, int h) {
      s.action(tag + "window_" + w, screen, 0.3F, (mc, log) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h));
      s.waitFor(tag + "window_" + w + "_on", screen, 0.2F, 5.0F, mc -> mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h);
   }

   private void roll(ClientAudit.Script s, String tag) {
      s.action(tag + "_reroll", GAME, 0.6F, (mc, log) -> {
         GrimoireRerollScreenScenario.next(mc, null);
         ClientPacketDistributor.sendToServer(new RerollActionPayload(RerollRules.Action.ROLL_GRIMOIRE.ordinal(), -1), new CustomPacketPayload[0]);
      });
      s.waitFor(
         tag + "_ceremony_open", ANY, 0.0F, 8.0F, mc -> mc.gui.screen() instanceof GrimoireRollScreen && !CloverRerolls.of(mc.player).pending().isEmpty()
      );
      s.key(tag + "_skip_build_up", ROLL, 1.2F, 257);
      s.waitFor(tag + "_altar", ROLL, 0.0F, 3.0F, mc -> GrimoireRollScreen.deciding());
   }

   private void decide(ClientAudit.Script s, String tag, int key, String result) {
      s.action(tag + "_decide", ROLL, 0.6F, (mc, log) -> {
         log.log(tag + ": rolled " + CloverRerolls.of(mc.player).pending());
         ClientAudit.Script.press(mc, key);
      });
      if (key != 50) {
         s.waitFor(tag + "_asked", ROLL, 0.0F, 3.0F, mc -> GrimoireRollScreen.confirming() != null);
         s.action(tag + "_hold", ROLL, 0.0F, (mc, log) -> GrimoireRerollScreenScenario.enter(mc, true));
         s.waitFor(tag + "_held", ROLL, 0.0F, 3.0F, mc -> GrimoireRollScreen.resultShown() != null);
         s.action(tag + "_release", ROLL, 0.0F, (mc, log) -> GrimoireRerollScreenScenario.enter(mc, false));
      }

      s.waitFor(
         tag + "_decided",
         ROLL,
         0.0F,
         8.0F,
         mc -> GrimoireRollScreen.resultReady() && result.equals(GrimoireRollScreen.resultShown()) && CloverRerolls.of(mc.player).pending().isEmpty()
      );
   }

   private void close(ClientAudit.Script s, String tag) {
      s.key(tag + "_done", ROLL, 0.3F, 256);
      s.waitFor(tag + "_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null && !GrimoireRollScreen.showing());
   }

   private void accept(ClientAudit.Script s, String tag) {
      this.accept(s, tag, false);
   }

   private void accept(ClientAudit.Script s, String tag, boolean holdOther) {
      this.roll(s, tag);
      this.decide(s, tag, 49, "accept");
      s.action(tag + "_pages_owned", ROLL, 0.2F, (mc, log) -> {
         CloverGrimoires.Book bound = CloverPlayerGrimoire.owned(mc.player);
         this.accepted = bound == null ? "" : bound.id();
         this.expected = HageQa.onServer(mc, p -> GrimoireUnlockRules.open(CloverPages.steps(p, this.accepted)));
         this.opened = UnlockMoment.state()[3];
         this.heard.clear();
         log.log(tag + ": accepted " + this.accepted + ", pages owned " + this.expected);
      });
      s.action(
         tag + "_nothing_under_the_ceremony",
         ROLL,
         1.5F,
         (mc, log) -> HageQa.result(log, tag + "_nothing_under_the_ceremony", quiet(mc) && !this.expected.isEmpty(), "pages owned " + this.expected)
      );
      if (holdOther) {
         s.action(tag + "_hold_other_edition", ROLL, 0.2F, (mc, log) -> {
            this.heldOther = CloverGrimoires.books().stream().map(CloverGrimoires.Book::id).filter(id -> !id.equals(this.accepted)).findFirst().orElseThrow();
            HageQa.onServer(mc, p -> {
               p.getInventory().setItem(p.getInventory().getSelectedSlot(), new ItemStack(UiPortScenario.grimoire(this.heldOther)));
               return null;
            });
            log.log(tag + ": holding " + this.heldOther + " while " + this.accepted + " is bound");
         });
         s.waitFor(
            tag + "_held_counts_as_equipped",
            ROLL,
            0.0F,
            3.0F,
            mc -> equipped(mc).equals(this.heldOther)
               && CloverPlayerGrimoire.owned(mc.player) != null
               && CloverPlayerGrimoire.owned(mc.player).id().equals(this.accepted)
         );
      }

      this.close(s, tag);
      if (holdOther) {
         s.action(
            tag + "_state_after_close",
            GAME,
            1.0F,
            (mc, log) -> {
               log.log(
                  tag
                     + " server: "
                     + HageQa.onServer(
                        mc,
                        p -> "books "
                           + CloverPlayerGrimoire.of(p).books()
                           + ", equipped "
                           + CloverPlayerGrimoire.equipped(p).id()
                           + ", bookmarks "
                           + p.getData(CloverAttachments.PAGE_BOOKMARKS)
                           + ", pending "
                           + ((UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS)).pending()
                           + ", locks "
                           + ((PageLocks)p.getData(CloverAttachments.PAGE_LOCKS)).book()
                           + " "
                           + ((PageLocks)p.getData(CloverAttachments.PAGE_LOCKS)).pending()
                           + ", clock "
                           + p.getData(CloverAttachments.PAGE_CLOCK)
                     )
               );
               log.log(
                  tag
                     + " client: locks "
                     + ((PageLocks)mc.player.getData(CloverAttachments.PAGE_LOCKS)).book()
                     + " "
                     + ((PageLocks)mc.player.getData(CloverAttachments.PAGE_LOCKS)).pending()
                     + ", clock "
                     + mc.player.getData(CloverAttachments.PAGE_CLOCK)
                     + ", mayOpen "
                     + UnlockMomentQueue.mayOpen()
                     + ", screen "
                     + mc.gui.screen()
               );
            }
         );
      }

      s.waitFor(tag + "_moment_opens", GAME, 0.0F, 8.0F, mc -> UnlockMoment.active() && UnlockMoment.state()[6] == 1.0);
      s.action(
         tag + "_writes_the_pages_owned",
         GAME,
         0.0F,
         (mc, log) -> HageQa.result(
            log,
            tag + "_writes_the_pages_owned",
            UnlockMoment.moves().equals(this.expected) && this.accepted.equals(GrimoireRollScreen.lastClosed()) && UnlockMoment.state()[3] == this.opened + 1.0,
            this.accepted + " writes " + UnlockMoment.moves() + ", owned " + this.expected
         )
      );
   }
}
