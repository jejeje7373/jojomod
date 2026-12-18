package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyBookAppearance;
import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CeremonySite;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.ceremony.CeremonyVisuals;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.reveal.GrimoireRevealScreen;
import com.blockclover.client.ui.tutorial.ClientStatTutorial;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.magic.PageLocks;
import com.blockclover.magic.PagePresentation;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.CeremonyActionPayload;
import com.blockclover.network.CeremonyStatePayload;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.StatTutorial;
import com.blockclover.worldgen.HageStampUpgrade;
import com.blockclover.worldgen.HageWorld;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import org.lwjgl.glfw.GLFW;

public final class HageCeremonyScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Vec3 AISLE = CeremonySite.toWorld(new Vec3(21.85, 4.0, 37.75));
   private final List<ItemStack> inventory = new ArrayList<>();
   private CeremonyProgress saved;
   private CeremonyProgress savedAward;
   private CeremonyProgress earned;
   private CloverPlayerGrimoire savedBooks;
   private ResourceKey<Level> dimension;
   private Vec3 home;
   private GameType mode;
   private float yaw;
   private float pitch;
   private CameraType camera;
   private int originalBooks;
   private int outcome;
   private String reservedBook;
   private String savedStory;
   private String beforeUnlockStory;
   private String queuedMove;
   private PlayerStats savedStats;
   private UnlockMarks savedMarks;
   private Map<String, PagePresentation.Clock> savedBookmarks;
   private final boolean candidateChat;
   private int savedWidth;
   private int savedHeight;
   private int savedScale;
   private int savedTutorial;

   public HageCeremonyScenario() {
      this(false);
   }

   public HageCeremonyScenario(boolean candidateChat) {
      this.candidateChat = candidateChat;
   }

   @Override
   public String description() {
      return this.candidateChat
         ? "The aisle candidate's passive caption stays visible with focused vanilla chat"
         : "Hold the tower participant through the film, recover a real interruption, then rehearse both rare endings";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.action("enter_hage", GAME, 0.0F, (mc, s) -> {
         this.camera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            this.dimension = p.level().dimension();
            this.home = p.position();
            this.mode = p.gameMode();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.saved = CloverCeremony.progress(p);
            this.savedAward = CloverCeremony.extraAward(p);

            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
               this.inventory.add(p.getInventory().getItem(i).copy());
            }

            this.savedBooks = CloverPlayerGrimoire.of(p);
            this.savedStory = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.savedStats = CloverStats.stats(p);
            this.savedMarks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
            this.savedBookmarks = (Map<String, PagePresentation.Clock>)p.getData(CloverAttachments.PAGE_BOOKMARKS);
            CloverStats.setLevel(p, 1);
            p.setData(CloverAttachments.UNLOCK_MARKS, UnlockMarks.NONE);
            p.removeData(CloverAttachments.PAGE_BOOKMARKS);
            p.getInventory().clearContent();
            p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            this.originalBooks = books(p);
            CloverCeremony.qaRestore(p, new CeremonyProgress(1, false, 0, false));
            QuestQa.reset(p);
            return null;
         });
         stage(mc, AISLE);
      });
      script.waitFor("walk_into_tower", GAME, 0.0F, 65.0F, HageQa.settled(AISLE.x, AISLE.z, 2));
      if (this.candidateChat) {
         this.candidateChat(script);
         this.restore(script);
      } else {
         script.action("upright_skylight_on_explored_chunks", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
            checkSavedSkylight(p, s);
            return null;
         }));
         script.waitFor("tower_cast_drawn", GAME, 0.0F, 18.0F, mc -> CeremonyVisuals.lastCastCount() == 24);
         script.capture("approach", GAME, 0.0F);
         converse(script, "live");
         script.action("take_place", GAME, 0.0F, (mc, s) -> stage(mc, CeremonySite.MARK));
         script.waitFor("first_start", GAME, 0.0F, 22.0F, mc -> ClientCeremony.active() && ClientCeremony.seconds(0.0F) > 0.35);
         script.action(
            "try_skipping_live_handoff",
            GAME,
            0.0F,
            (mc, s) -> {
               this.outcome = ClientCeremony.leaf();
               this.reservedBook = ClientCeremony.book();
               ClientAudit.Script.tapKey(mc, 256);
               ClientAudit.Script.tapKey(mc, mc.options.keyInventory);
               ClientAudit.Script.tapKey(mc, mc.options.keyChat);
               mc.gui.setScreen(new PauseScreen(true));
               HageQa.result(
                  s, "esc_inventory_chat_and_menu_cannot_leave_live_film", ClientCeremony.storyActive() && mc.gui.screen() == null, ClientCeremony.shot()
               );
               MenuScreens.create(MenuType.GENERIC_9x1, mc, 17, Component.empty());
               HageQa.onServer(
                  mc,
                  p -> {
                     CeremonyStatePayload before = CloverCeremony.snapshot(p);
                     CloverCeremony.action(p, new CeremonyActionPayload(2, before.startTick()));
                     Vec3 feet = p.position();
                     p.connection.handleMovePlayer(new Pos(feet.add(6.0, 1.0, 6.0), true, false));
                     HageQa.result(
                        s,
                        "live_clock_refuses_cancellation_and_walkout",
                        CloverCeremony.planted(p) && before.equals(CloverCeremony.snapshot(p)) && feet.distanceToSqr(p.position()) < 1.0E-4,
                        p.position() + " during take " + before.startTick()
                     );
                     return null;
                  }
               );
            }
         );
         script.waitFor(
            "late_container_is_closed_without_stealing_scene",
            GAME,
            0.0F,
            3.0F,
            mc -> ClientCeremony.storyActive() && mc.player.containerMenu == mc.player.inventoryMenu
         );
         script.action(
            "external_dimension_transfer_before_handoff",
            GAME,
            0.1F,
            (mc, s) -> HageQa.onServer(mc, p -> p.teleportTo(p.level().getServer().overworld(), 0.5, 128.0, 0.5, Set.of(), 0.0F, 0.0F, true))
         );
         script.waitFor(
            "camera_released_on_transfer", GAME, 0.0F, 25.0F, mc -> mc.level != null && mc.level.dimension() == Level.OVERWORLD && !ClientCeremony.active()
         );
         script.action(
            "leave_mark",
            GAME,
            0.0F,
            (mc, s) -> {
               HageQa.onServer(
                  mc,
                  p -> {
                     CeremonyProgress progress = CloverCeremony.progress(p);
                     HageQa.result(
                        s,
                        "transfer_releases_lock_and_preserves_roll",
                        !CloverCeremony.planted(p) && this.outcome == progress.leaf() && !progress.received() && books(p) == this.originalBooks,
                        progress.toString()
                     );
                     return null;
                  }
               );
               stage(mc, AISLE);
            }
         );
         script.waitFor("left_mark", GAME, 0.0F, 25.0F, mc -> mc.level.dimension() == HageWorld.LEVEL && mc.player.position().distanceTo(AISLE) < 1.0);
         script.action("reenter_mark", GAME, 0.2F, (mc, s) -> stage(mc, CeremonySite.MARK));
         script.waitFor(
            "retry_started", GAME, 0.0F, 15.0F, mc -> ClientCeremony.active() && ClientCeremony.leaf() == this.outcome && ClientCeremony.seconds(0.0F) > 0.1
         );
         relog(script, "unfinished_take");
         script.waitFor(
            "previous_roll_waits_at_mark",
            GAME,
            0.0F,
            20.0F,
            mc -> !ClientCeremony.active()
               && ClientCeremony.state() != null
               && ClientCeremony.state().startTick() < 0L
               && this.reservedBook.equals(ClientCeremony.book())
               && !ClientCeremony.completed()
         );
         script.action(
            "rejoin_reserved_take",
            GAME,
            0.15F,
            (mc, s) -> {
               HageQa.result(
                  s,
                  "live_disconnect_releases_server_and_client",
                  !HageQa.onServer(mc, CloverCeremony::planted) && mc.player.position().distanceToSqr(CeremonySite.MARK) < 1.0,
                  ClientCeremony.state().toString()
               );
               InteractionKeyMappingTriggered click = ClientHooks.onClickInput(1, mc.options.keyUse, InteractionHand.MAIN_HAND);
               HageQa.result(s, "real_use_rejoins_after_login", click.isCanceled(), "Use at the saved floor mark");
            }
         );
         script.waitFor(
            "saved_take_resumed",
            GAME,
            0.0F,
            16.0F,
            mc -> ClientCeremony.storyActive() && ClientCeremony.leaf() == this.outcome && this.reservedBook.equals(ClientCeremony.book())
         );
         frame(script, "skylight", 2.18);
         frame(script, "master", 4.6);
         script.check("detached_crane", GAME, 0.0F, mc -> mc.gameRenderer.mainCamera().position().distanceTo(mc.player.getEyePosition()) > 25.0);
         script.action("try_walking_during_descent", GAME, 0.0F, (mc, s) -> mc.options.keyUp.setDown(true));
         frame(script, "invitation", 8.55);
         script.action("participant_still_on_mark", GAME, 0.0F, (mc, s) -> {
            mc.options.keyUp.setDown(false);
            HageQa.onServer(mc, p -> {
               HageQa.result(s, "cutscene_holds_feet", p.position().distanceTo(CeremonySite.MARK) < 0.05 && CloverCeremony.planted(p), p.position().toString());
               return null;
            });
         });
         frame(script, "swarm", 16.2);
         script.check("crowd_and_books_rendered", GAME, 0.0F, mc -> CeremonyVisuals.lastCastCount() == 25 && CeremonyVisuals.lastBookCount() >= 19);
         frame(script, "opening_pages", 21.4);
         script.waitFor(
            "reward_beat",
            GAME,
            0.0F,
            35.0F,
            mc -> ClientCeremony.active() && ClientCeremony.seconds(0.0F) > CeremonySite.receiptTicks(this.outcome) / 20.0 + 0.2
         );
         script.action(
            "verify_grimoire",
            GAME,
            0.0F,
            (mc, s) -> HageQa.onServer(
               mc,
               p -> {
                  this.earned = CloverCeremony.progress(p);
                  CloverGrimoires.Book book = CloverPlayerGrimoire.owned(p);
                  boolean bound = book != null
                     && this.earned.book().equals(book.id())
                     && CeremonyBookAppearance.matches(CloverPlayerGrimoire.stack(book), book.id());
                  HageQa.result(s, "earned_edition_retains_tower_binding", bound, this.earned.item());
                  HageQa.result(
                     s,
                     "one_permanent_book",
                     this.earned.received() && this.earned.leaf() == this.outcome && bound && books(p) == this.originalBooks,
                     this.earned.toString()
                  );
                  GrimoirePathRules.Step next = GrimoirePathRules.steps(this.earned.book()).get(1);
                  this.queuedMove = next.move();
                  boolean initiallyLocked = !CloverPages.unlocked(p, this.queuedMove);
                  QuestService.saveSiteState(p);
                  this.beforeUnlockStory = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
                  QuestService.state(p).flags.put(QuestRules.doneFlag(next.quest()), true);
                  QuestService.saveSiteState(p);
                  CloverStats.setLevel(p, next.level());
                  CloverPages.refresh(p);
                  PagePresentation.ready(p);
                  HageQa.result(
                     s,
                     "earned_page_waits_for_ceremony_end",
                     initiallyLocked
                        && CloverCeremony.planted(p)
                        && ((PageLocks)p.getData(CloverAttachments.PAGE_LOCKS)).pending().contains(this.queuedMove)
                        && ((PagePresentation.Clock)p.getData(CloverAttachments.PAGE_CLOCK)).token() == 0L
                        && !PagePresentation.active(p),
                     this.queuedMove + " at tower tick " + (p.level().getGameTime() - CloverCeremony.snapshot(p).startTick())
                  );
                  return null;
               }
            )
         );
         end(script, "live");
         script.waitFor(
            "queued_page_opens_after_handoff_card",
            GAME,
            0.0F,
            14.0F,
            mc -> !ClientCeremony.active() && UnlockMoment.active() && UnlockMoment.moves().contains(this.queuedMove)
         );
         script.waitFor("visible_page_acknowledged_before_its_clock_advances", GAME, 0.0F, 5.0F, mc -> {
            PagePresentation.Clock clock = (PagePresentation.Clock)mc.player.getData(CloverAttachments.PAGE_CLOCK);
            return UnlockMoment.active() && clock.token() != 0L && clock.since() >= 0L && clock.moves().contains(this.queuedMove);
         });
         script.waitFor("queued_page_returns_controls", GAME, 0.0F, 30.0F, mc -> !UnlockMoment.active());
         script.action(
            "live_authored_end_restores_menus",
            GAME,
            0.1F,
            (mc, s) -> {
               HageQa.onServer(
                  mc,
                  p -> {
                     HageQa.result(
                        s,
                        "earned_page_clock_and_protection_end_together",
                        !PagePresentation.active(p)
                           && ((PagePresentation.Clock)p.getData(CloverAttachments.PAGE_CLOCK)).token() == 0L
                           && !((PageLocks)p.getData(CloverAttachments.PAGE_LOCKS)).pending().contains(this.queuedMove),
                        this.queuedMove
                     );
                     CloverStats.setLevel(p, 1);
                     QuestQa.load(p, this.beforeUnlockStory);
                     return null;
                  }
               );
               mc.gui.setScreen(new PauseScreen(true));
               HageQa.result(
                  s, "pause_opens_after_handoff", mc.gui.screen() instanceof PauseScreen, "Release at the end, after the separately dismissible reward card"
               );
               mc.gui.setScreen(null);
            }
         );
         relog(script, "finished_take");
         script.waitFor("finished_receipt_restored", GAME, 0.0F, 20.0F, mc -> ClientCeremony.completed() && !ClientCeremony.active());
         script.action(
            "completed_take_cannot_pay_again",
            GAME,
            0.1F,
            (mc, s) -> HageQa.onServer(
               mc,
               p -> {
                  CloverCeremony.action(p, new CeremonyActionPayload(3, -1L));
                  HageQa.result(
                     s,
                     "finished_receipt_survives_reconnect_without_second_take",
                     this.earned.equals(CloverCeremony.progress(p))
                        && !CloverCeremony.scheduled(p)
                        && CloverPlayerGrimoire.of(p).books().equals(List.of(this.reservedBook)),
                     CloverCeremony.progress(p).toString()
                  );
                  return null;
               }
            )
         );

         for (int leaf : new int[]{4, 5}) {
            String label = "preview_" + leaf;
            CameraType walkingView = leaf == 5 ? CameraType.THIRD_PERSON_BACK : CameraType.THIRD_PERSON_FRONT;
            script.action(label + "_arm", GAME, 0.0F, (mc, s) -> {
               mc.options.setCameraType(walkingView);
               stage(mc, AISLE);
               HageQa.onServer(mc, p -> {
                  MinecraftServer server = p.level().getServer();
                  server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withEntity(p), "clover ceremony preview " + leaf);
                  return null;
               });
            });
            script.waitFor(label + "_armed", GAME, 0.0F, 8.0F, mc -> ClientCeremony.state() != null && ClientCeremony.state().preview());
            converse(script, label);
            script.action(label + "_place", GAME, 0.0F, (mc, s) -> stage(mc, CeremonySite.MARK));
            script.waitFor(
               label + "_started", GAME, 0.0F, 22.0F, mc -> ClientCeremony.active() && ClientCeremony.leaf() == leaf && ClientCeremony.seconds(0.0F) > 0.1
            );
            frame(script, label + "_reaction", leaf == 4 ? 25.7 : 29.2);
            frame(script, label + "_approach", leaf == 4 ? 29.3 : 32.45);
            frame(script, label + "_received", CeremonySite.receiptTicks(leaf) / 20.0 + 0.34);
            script.check(
               label + "_music_over_chosen_book",
               GAME,
               0.0F,
               mc -> Math.abs(ClientCeremony.musicGain() - 0.54) < 0.01 && Math.abs(ClientCeremony.roomGain() - 0.045) < 0.01
            );
            script.check(label + "_personal_book_drawn", GAME, 0.0F, mc -> CeremonyVisuals.lastBookCount() == 24 && ClientCeremony.showPlayer());
            script.check(label + "_flight_sound", GAME, 0.0F, mc -> ClientCeremony.playedCues().contains(leaf == 4 ? "chosen_four" : "chosen_five"));
            end(script, label);
            script.action(
               label + "_private_reward",
               GAME,
               0.0F,
               (mc, s) -> HageQa.onServer(
                  mc,
                  p -> {
                     HageQa.result(
                        s,
                        label + "_preserves_story",
                        this.earned.equals(CloverCeremony.progress(p)) && CloverPlayerGrimoire.is(p, this.earned.book()) && books(p) == this.originalBooks,
                        CloverCeremony.progress(p).toString()
                     );
                     return null;
                  }
               )
            );
            script.waitFor(
               label + "_perspective_restored_without_reward_notice",
               GAME,
               0.0F,
               4.0F,
               mc -> mc.options.getCameraType() == walkingView
                  && ClientCeremony.state() != null
                  && !ClientCeremony.state().preview()
                  && !GrimoireRevealScreen.due()
            );
         }

         CeremonyLifecycleQa.addSteps(script);
         this.restore(script);
      }
   }

   private void candidateChat(ClientAudit.Script script) {
      Class<?> chat = ChatScreen.class;
      script.action("small_chat_window", GAME, 0.0F, (mc, s) -> {
         this.savedWidth = mc.getWindow().getScreenWidth();
         this.savedHeight = mc.getWindow().getScreenHeight();
         this.savedScale = (Integer)mc.options.guiScale().get();
         mc.options.guiScale().set(2);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 854, 480);

         for (int i = 1; i <= 22; i++) {
            mc.gui.hud.getChat().addClientSystemMessage(Component.literal("Tower chat message " + i));
         }
      });
      script.waitFor("small_chat_size", GAME, 0.0F, 6.0F, mc -> mc.getWindow().getWidth() == 854 && mc.getWindow().getHeight() == 480);
      converse(script, "aisle");
      script.action("ordinary_chat_key", GAME, 0.0F, (mc, s) -> ClientAudit.Script.tapKey(mc, mc.options.keyChat));
      script.action("chat_takes_edit_and_scroll", chat, 0.1F, (mc, s) -> {
         ChatScreen screen = (ChatScreen)mc.gui.screen();
         screen.insertText("", true);

         for (char c : "tower 12".toCharArray()) {
            screen.charTyped(new CharacterEvent(c));
         }

         screen.mouseScrolled(10.0, 90.0, 0.0, 1.0);
      });
      script.action(
         "measure_caption_clearance_and_focus",
         chat,
         0.2F,
         (mc, s) -> {
            int height = mc.getWindow().getGuiScaledHeight();
            int top = ClientCeremony.focusedCaptionTop();
            int bottom = QuestHud.focusedChatHeight(height) - 40;
            boolean focus = mc.gui.screen().getFocused() instanceof EditBox input && input.isFocused() && input.getValue().equals("tower 12");
            HageQa.result(
               s,
               "passive_caption_clear_of_editor_and_history",
               ClientCeremony.conversing() && bottom <= top - 11 && top < height - 20 && focus && !ClientCeremony.interact(),
               "history bottom " + bottom + ", caption y " + top + ".." + (height - 20) + ", input y " + (height - 14)
            );
         }
      );
      script.capture("tower_candidate_chat_small", chat, 0.25F);
      script.key("leave_chat", chat, 0.3F, 256);
      script.check("conversation_survives_chat", GAME, 0.0F, mc -> ClientCeremony.conversing() && !ClientCeremony.active());
      script.action("arm_first_training_point", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         this.savedTutorial = StatTutorial.state(p);
         StatTutorial.reset(p, 0);
         CloverStats.resetPoints(p);
         return CloverStats.addXp(p, LevelRules.xpToNext(CloverStats.table(), 1));
      }));
      Class<?> sheet = CloverStatSheetScreen.class;
      script.waitFor("earned_point_synced", GAME, 0.0F, 8.0F, mc -> ClientStatTutorial.active() && !ClientCeremony.conversing());
      script.action("open_training_sheet_with_inventory_key", GAME, 0.0F, (mc, s) -> ClientAudit.Script.tapKey(mc, mc.options.keyInventory));
      script.waitFor("training_sheet_has_opened", sheet, 0.0F, 8.0F, mc -> ClientStatTutorial.active());
      script.key("defer_stat_choice", sheet, 0.1F, 256);
      script.action("chat_with_training_reminder", GAME, 0.0F, (mc, s) -> ClientAudit.Script.tapKey(mc, mc.options.keyChat));
      script.action(
         "measure_training_reminder",
         chat,
         0.2F,
         (mc, s) -> {
            int bottom = ClientStatTutorial.chatReminderBottom(Integer.MAX_VALUE);
            int historyBottom = QuestHud.focusedChatHeight(mc.getWindow().getGuiScaledHeight()) - 40;
            double line = (int)(9.0 * (1.0 + (Double)mc.options.chatLineSpacing().get())) * mc.gui.hud.getChat().getScale();
            int historyTop = historyBottom - (int)Math.ceil(mc.gui.hud.getChat().getLinesPerPage() * line);
            HageQa.result(
               s,
               "training_reminder_above_focused_history",
               bottom > 0 && historyTop >= bottom && mc.gui.screen().getFocused() instanceof EditBox input && input.isFocused(),
               "reminder bottom " + bottom + ", history top " + historyTop
            );
         }
      );
      script.capture("training_reminder_chat_small", chat, 0.35F);
      script.key("leave_reminder_chat", chat, 0.4F, 256);
      script.action("restore_chat_window", GAME, 0.0F, (mc, s) -> {
         mc.options.guiScale().set(this.savedScale);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight);
      });
   }

   private void restore(ClientAudit.Script script) {
      script.action("restore_player", GAME, 0.0F, (mc, s) -> {
         mc.options.setCameraType(this.camera);
         HageQa.onServer(mc, p -> {
            CloverCeremony.qaRestore(p, this.saved, this.savedAward);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
            QuestQa.load(p, this.savedStory);
            CloverStats.set(p, this.savedStats);
            if (this.candidateChat) {
               StatTutorial.reset(p, this.savedTutorial);
            }

            p.setData(CloverAttachments.UNLOCK_MARKS, this.savedMarks);
            p.setData(CloverAttachments.PAGE_BOOKMARKS, this.savedBookmarks);
            CloverPages.refresh(p);

            for (int i = 0; i < this.inventory.size(); i++) {
               p.getInventory().setItem(i, this.inventory.get(i));
            }

            p.setGameMode(this.mode);
            return p.teleportTo(p.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
         });
      });
      script.done(GAME, 0.7F);
   }

   private static void stage(Minecraft mc, Vec3 mark) throws Exception {
      HageQa.teleport(mc, mark.x, mark.y, mark.z, -90.0F, 0.0F, GameType.ADVENTURE);
   }

   private static void relog(ClientAudit.Script script, String label) {
      Class<?> any = ClientAudit.AnyScreen.class;
      script.action(label + "_disconnect", GAME, 0.0F, (mc, s) -> mc.disconnectFromWorld(Component.empty()));
      script.waitFor(label + "_world_closed", any, 0.0F, 50.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      script.action(
         label + "_reopen_same_save",
         any,
         0.5F,
         (mc, s) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      script.waitFor(label + "_back_in_hage", GAME, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null && mc.level.dimension() == HageWorld.LEVEL);
   }

   private static void converse(ClientAudit.Script script, String label) {
      script.waitFor(label + "_near_candidate", GAME, 0.0F, 8.0F, mc -> mc.player.position().distanceTo(AISLE) < 1.0 && ClientCeremony.inHall());
      script.action(label + "_talk", GAME, 0.2F, (mc, s) -> {
         InteractionKeyMappingTriggered click = ClientHooks.onClickInput(1, mc.options.keyUse, InteractionHand.MAIN_HAND);
         HageQa.result(s, label + "_use_claimed", click.isCanceled(), "Native Use beside the aisle candidate");
      });
      script.waitFor(label + "_candidate_replies", GAME, 0.0F, 6.0F, mc -> ClientCeremony.conversing());
   }

   private static void frame(ClientAudit.Script script, String label, double seconds) {
      script.waitFor(label + "_clock", GAME, 0.0F, 40.0F, mc -> ClientCeremony.active() && ClientCeremony.seconds(0.0F) >= seconds);
      script.capture(label, GAME, 0.0F);
   }

   private static void end(ClientAudit.Script script, String label) {
      script.waitFor(label + "_returns_control", ClientAudit.AnyScreen.class, 0.0F, 15.0F, mc -> !ClientCeremony.active());
      if (label.equals("live")) {
         HageQa.putAwayReveal(script, label);
      }
   }

   private static void checkSavedSkylight(ServerPlayer player, ClientAudit.Script s) {
      ServerLevel level = HageQa.hage(player);
      BlockPos old = new BlockPos(232, 200, -202);
      BlockPos edited = old.south();
      LevelChunk chunk = new LevelChunk(level, new ChunkPos(old.getX() >> 4, old.getZ() >> 4));

      try {
         BlockState stone = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, "blockclover:oculus_ashlar[facing=east]", false).blockState();
         BlockState gold = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, "blockclover:oculus_inlay[facing=east,section=1]", false).blockState();
         BlockState turned = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, "blockclover:oculus_inlay[facing=west,section=58]", false).blockState();
         write(chunk, old, gold);
         write(chunk, old.above(), stone);
         write(chunk, edited, Blocks.DIAMOND_BLOCK.defaultBlockState());
         write(chunk, edited.above(), stone);
         int count = HageStampUpgrade.SKYLIGHT.apply(chunk);
         HageQa.result(
            s,
            "old_clover_rotates_once",
            count == 1
               && chunk.getBlockState(old) == turned
               && chunk.getBlockState(edited).is(Blocks.DIAMOND_BLOCK)
               && HageStampUpgrade.SKYLIGHT.apply(chunk) == 0,
            "Changed " + count + " original ceiling cells in the sampled chunk"
         );
         HageQa.result(s, "real_hage_skylight_is_upright", level.getBlockState(old) == turned, level.getBlockState(old).toString());
      } catch (CommandSyntaxException var10) {
         throw new IllegalStateException(var10);
      }
   }

   private static void write(LevelChunk chunk, BlockPos pos, BlockState state) {
      chunk.getSection(chunk.getSectionIndex(pos.getY())).setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state);
   }

   private static int books(ServerPlayer player) {
      int count = 0;

      for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
         ItemStack stack = player.getInventory().getItem(i);
         if (stack.getItem() instanceof CloverGrimoireItem) {
            count += stack.getCount();
         }
      }

      return count;
   }
}
