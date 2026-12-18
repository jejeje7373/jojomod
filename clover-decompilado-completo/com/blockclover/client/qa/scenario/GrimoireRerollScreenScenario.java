package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.roll.GrimoireRollRules;
import com.blockclover.client.ui.roll.GrimoireRollScreen;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.PagePresentation;
import com.blockclover.network.GrimoireRevealPayload;
import com.blockclover.network.RerollActionPayload;
import com.blockclover.network.RerollAnswerPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollRules;
import com.blockclover.rerolls.RerollState;
import com.blockclover.stats.CloverStats;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.ToDoubleFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class GrimoireRerollScreenScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final Class<?> ROLL = GrimoireRollScreen.class;
   private static final String[] FORCED = new String[]{"noelle", "yuno", "asta"};
   private final boolean duplicatesOnly;
   private final List<String> heard = new ArrayList<>();
   private final Consumer<PlaySoundEvent> onSound = e -> {
      SoundInstance s = e.getOriginalSound();
      if (s != null && s.getIdentifier().getPath().startsWith("ui/")) {
         this.heard.add((s.getSource() == SoundSource.UI ? "" : "!") + s.getIdentifier().getPath().substring(3));
      }
   };
   private int awayTicks;
   private final List<String> awayWhat = new ArrayList<>();
   private boolean watching;
   private final Consumer<Post> watch = e -> {
      Screen screen = Minecraft.getInstance().gui.screen();
      if (this.watching && !(screen instanceof GrimoireRollScreen)) {
         this.awayTicks++;
         this.awayWhat
            .add(
               (screen == null ? "none" : screen.getClass().getSimpleName())
                  + " after "
                  + GrimoireRollScreen.resultShown()
                  + " at "
                  + String.format("%.2f", GrimoireRollScreen.seconds())
            );
      }
   };
   private String accepted = "";
   private Difficulty savedDifficulty = Difficulty.NORMAL;
   private static final List<String> POOL = List.of("noelle", "heath", "luck", "sekke", "lotus", "mars", "revchi", "magna");
   private RerollState savedRerolls;
   private CloverPlayerGrimoire savedBooks;
   private String rolled = "";
   private String before = "";
   private List<String> bagBefore = List.of();

   public GrimoireRerollScreenScenario(boolean duplicatesOnly) {
      this.duplicatesOnly = duplicatesOnly;
   }

   @Override
   public String description() {
      return this.duplicatesOnly
         ? "Grimoire rerolls spend one ticket on equipped and stored duplicates, down to the last ticket"
         : "Grimoire Roll Ceremony: 5 rerolls through E > GRIMOIRE > REROLL each open it and reach the altar; 3-, 4- and 5-leaf acts at two sizes";
   }

   @Override
   public long timeoutSeconds() {
      return 780L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      script.action("respawn_if_needed", ANY, 0.0F, (mc, s) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      HageQa.allPages(script);
      script.waitFor("unlock_clear", ANY, 0.2F, 30.0F, mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty());
      script.action("difficulty_seen", GAME, 0.2F, (mc, s) -> this.savedDifficulty = mc.getSingleplayerServer().getWorldData().getDifficulty());
      script.command("peaceful", GAME, 0.5F, "difficulty peaceful");
      script.command("clear_mobs", GAME, 0.5F, "kill @e[type=!minecraft:player]");
      script.command("stage", GAME, 0.6F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 10");
      script.command("survival", GAME, 0.7F, "gamemode survival @a");
      script.command("clear_hand", GAME, 0.8F, "clear @a");
      size(script, 1920, 1080);
      script.action("setup", GAME, 1.0F, (mc, s) -> {
         NeoForge.EVENT_BUS.addListener(PlaySoundEvent.class, this.onSound);
         HageQa.onServer(mc, p -> {
            p.resetFallDistance();
            p.setHealth(p.getMaxHealth());
            PagePresentation.clear(p);
            CloverStats.rollIfNeeded(p);
            this.savedRerolls = CloverRerolls.of(p);
            this.savedBooks = CloverPlayerGrimoire.of(p);
            CloverRerolls.set(p, new RerollState(5, 0, 0, false, 0, List.of(), ""));
            p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("magna")));
            CloverPages.refresh(p);
            return null;
         });
      });
      script.waitFor("setup_synced", GAME, 0.2F, 5.0F, mc -> CloverRerolls.of(mc.player).grimoire() == 5 && equipped(mc).equals("magna"));
      if (this.duplicatesOnly) {
         this.confirmAndDuplicate(script);
         this.restore(script);
      } else {
         this.roll(script, "roll_1", 4);
         this.whole(script, "roll_1");
         this.decide(script, "roll_1", 51, "drop", 4);
         this.roll(script, "roll_2", 3);
         this.skip(script, "roll_2", 256);
         this.decide(script, "roll_2", 49, "equip", 3);
         this.roll(script, "roll_3", 2);
         this.skip(script, "roll_3", 257);
         this.decide(script, "roll_3", 256, "drop", 2);
         script.command("give_bag", GAME, 0.3F, "clover rerolls bag @a true");
         script.waitFor("bag_synced", GAME, 0.2F, 5.0F, mc -> CloverRerolls.of(mc.player).bag());
         this.roll(script, "roll_4", 1);
         this.whole(script, "roll_4");
         this.decide(script, "roll_4", 50, "store", 1);
         this.roll(script, "roll_5", 0);
         script.action("relog_out", ROLL, 0.5F, (mc, s) -> mc.disconnectFromWorld(Component.empty()));
         script.waitFor("relog_title", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
         script.action(
            "relog_in", ANY, 1.0F, (mc, s) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
         );
         script.waitFor("relog_back_in", ANY, 0.5F, 120.0F, mc -> mc.player != null && mc.getSingleplayerServer() != null);
         script.action("relog_listen", ANY, 0.0F, (mc, s) -> this.heard.clear());
         script.waitFor("relog_ceremony_back", ANY, 0.0F, 30.0F, mc -> GrimoireRollScreen.showing());
         script.check(
            "relog_straight_to_altar",
            ROLL,
            0.0F,
            mc -> GrimoireRollScreen.deciding()
               && !CloverRerolls.of(mc.player).pending().isEmpty()
               && GrimoireRollScreen.seconds() < GrimoireRollScreen.plan().decisionAt() + 1.5
         );
         script.capture("relog_altar", ROLL, 0.5F);
         script.action("relog_seen", ROLL, 0.1F, (mc, s) -> {
            HageQa.result(s, "relog_no_ceremony_cues", this.heard.stream().noneMatch(h -> h.startsWith("roll/")), this.heard.toString());
            this.heard.clear();
         });
         this.decide(script, "relog", 51, "drop", 0);
         this.again(script);
         this.confirmAndDuplicate(script);
         this.storeToSlot(script);

         for (int[] size : new int[][]{{1920, 1080}, {854, 480}}) {
            size(script, size[0], size[1]);

            for (String book : FORCED) {
               this.forced(script, book, size[0] + "x" + size[1]);
            }
         }

         size(script, 1920, 1080);
         this.restore(script);
      }
   }

   private void restore(ClientAudit.Script script) {
      script.action("restore", GAME, 0.3F, (mc, s) -> {
         NeoForge.EVENT_BUS.unregister(this.onSound);
         HageQa.onServer(mc, p -> {
            CloverRerolls.set(p, this.savedRerolls);
            CloverRerolls.qaNextRoll(null);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
            CloverPages.refresh(p);
            p.level().getServer().setDifficulty(this.savedDifficulty, true);
            return null;
         });
      });
      script.done(ANY, 1.0F);
   }

   private static void size(ClientAudit.Script script, int w, int h) {
      size(script, "", GAME, w, h);
   }

   private static void size(ClientAudit.Script script, String tag, Class<?> screen, int w, int h) {
      script.action(tag + "window_" + w, screen, 0.3F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h));
      script.waitFor(tag + "window_" + w + "_on", screen, 0.2F, 5.0F, mc -> mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h);
   }

   private void again(ClientAudit.Script script) {
      script.command("again_give", GAME, 0.3F, "clover rerolls give grimoire @a 3");
      script.command("again_slots", GAME, 0.2F, "clover rerolls slots @a 3");
      script.waitFor("again_synced", GAME, 0.2F, 5.0F, mc -> CloverRerolls.of(mc.player).grimoire() == 3 && CloverRerolls.of(mc.player).slots() == 3);
      this.roll(script, "again_1", 2);
      script.action("again_watch", ROLL, 0.0F, (mc, s) -> {
         this.awayTicks = 0;
         this.awayWhat.clear();
         this.watching = true;
         NeoForge.EVENT_BUS.addListener(Post.class, this.watch);
      });
      this.skip(script, "again_1", 257);
      this.decide(script, "again_1", 51, "drop", 2, false);
      script.capture("again_result_deny_1920x1080", ROLL, 0.3F);
      this.reroll(script, "again_2", 82, 1);
      this.skip(script, "again_2", 32);
      this.decide(script, "again_2", 49, "equip", 1, false);
      script.action("again_2_accepted", ROLL, 0.0F, (mc, s) -> this.accepted = this.rolled);
      size(script, "again_2_", ROLL, 854, 480);
      script.capture("again_result_accept_854x480", ROLL, 0.4F);
      size(script, "again_2b_", ROLL, 1920, 1080);
      this.reroll(script, "again_3", 257, 0);
      this.skip(script, "again_3", 256);
      this.decide(script, "again_3", 50, "store", 0, false);
      script.action("again_none_buy", ROLL, 0.3F, (mc, s) -> {
         GrimoireRollScreen.sent();
         this.heard.clear();
         ClientAudit.Script.press(mc, 82);
      });
      script.check(
         "again_none_store_note",
         ROLL,
         0.8F,
         mc -> GrimoireRollScreen.resultShown() != null
            && GrimoireRollScreen.sent().isEmpty()
            && CloverRerolls.of(mc.player).grimoire() == 0
            && this.heard.equals(List.of("refused"))
      );
      script.capture("again_result_none_1920x1080", ROLL, 0.2F);
      size(script, "again_none_", ROLL, 854, 480);
      script.capture("again_result_none_854x480", ROLL, 0.4F);
      size(script, "again_none_b_", ROLL, 1920, 1080);
      script.action("again_done", ROLL, 0.3F, (mc, s) -> {
         this.watching = false;
         NeoForge.EVENT_BUS.unregister(this.watch);
         ClientAudit.Script.press(mc, 256);
      });
      script.waitFor("again_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null);
      script.action(
         "again_end",
         GAME,
         0.3F,
         (mc, s) -> {
            HageQa.result(
               s, "again_never_closed", this.awayTicks == 0, this.awayTicks + " ticks without the ceremony between the first roll and DONE " + this.awayWhat
            );
            HageQa.result(
               s,
               "again_close_hook",
               this.accepted.equals(GrimoireRollScreen.lastClosed()) && !GrimoireRollScreen.due(),
               "closed with " + GrimoireRollScreen.lastClosed() + ", accepted " + this.accepted + ", equipped " + equipped(mc)
            );
         }
      );
      GrimoireNewBookScenario.settle(script, "again");
   }

   private void reroll(ClientAudit.Script script, String tag, int key, int left) {
      script.action(tag + "_press", ROLL, 0.2F, (mc, s) -> {
         GrimoireRollScreen.sent();
         this.heard.clear();
         next(mc, null);
         ClientAudit.Script.press(mc, key);
      });
      script.waitFor(
         tag + "_ceremony_again",
         ROLL,
         0.0F,
         5.0F,
         mc -> GrimoireRollScreen.resultShown() == null && GrimoireRollScreen.showing() && !CloverRerolls.of(mc.player).pending().isEmpty()
      );
      script.check(tag + "_in_build_up", ROLL, 0.0F, mc -> !GrimoireRollScreen.deciding() && GrimoireRollScreen.seconds() < 1.5);
      script.check(
         tag + "_spent_once",
         ROLL,
         0.1F,
         mc -> CloverRerolls.of(mc.player).grimoire() == left
            && CloverRerolls.of(mc.player).pending().equals(GrimoireRollScreen.plan().resultId())
            && GrimoireRollScreen.sent().equals(List.of(RerollRules.Action.ROLL_GRIMOIRE))
      );
      script.check(tag + "_summon_cue", ROLL, 0.3F, mc -> this.heard.contains("roll/summon") && !this.heard.contains("reroll"));
   }

   private void roll(ClientAudit.Script script, String tag, int after) {
      this.clickReroll(script, tag, null);
      script.waitFor(tag + "_ceremony_open", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof GrimoireRollScreen);
      script.check(tag + "_in_build_up", ROLL, 0.0F, mc -> !GrimoireRollScreen.deciding() && GrimoireRollScreen.seconds() < 1.5);
      script.check(
         tag + "_spent",
         ROLL,
         0.1F,
         mc -> CloverRerolls.of(mc.player).grimoire() == after && CloverRerolls.of(mc.player).pending().equals(GrimoireRollScreen.plan().resultId())
      );
   }

   static void next(Minecraft mc, String book) throws Exception {
      HageQa.onServer(
         mc,
         p -> {
            CloverGrimoires.Book owned = CloverPlayerGrimoire.owned(p);
            CloverRerolls.qaNextRoll(
               book != null
                  ? book
                  : POOL.stream().filter(b -> RerollRules.heldAt(CloverRerolls.of(p), owned == null ? "" : owned.id(), b) == -2).findFirst().orElseThrow()
            );
            return null;
         }
      );
   }

   private void clickReroll(ClientAudit.Script script, String tag, String book) {
      openSheet(script, tag);
      SheetInputQa.number(script, tag + "_grimoire_key", 0.4F, "grimoire");
      script.check(tag + "_grimoire_tab", SHEET, 0.6F, mc -> sheet(mc).tab().equals("grimoire") && has(mc, "act.roll_grimoire"));
      script.action(tag + "_click_reroll", SHEET, 0.8F, (mc, s) -> {
         this.heard.clear();
         GrimoireRollScreen.sent();
         next(mc, book);
         click(mc, "act.roll_grimoire");
      });
   }

   private boolean pageOnly() {
      return this.heard.size() == 1 && this.heard.get(0).startsWith("page");
   }

   private static void mouse(Minecraft mc, String id, boolean down) {
      double[] at = id == null ? new double[]{0.0, 0.0} : GrimoireRollScreen.regionPoint(id);
      if (at == null) {
         throw new IllegalStateException("no button " + id + " on the ceremony");
      } else {
         MouseButtonEvent event = new MouseButtonEvent(at[0], at[1], new MouseButtonInfo(0, 0));
         if (down) {
            mc.gui.screen().mouseClicked(event, false);
         } else {
            mc.gui.screen().mouseReleased(event);
         }
      }
   }

   static void enter(Minecraft mc, boolean down) {
      KeyEvent event = new KeyEvent(257, 0, 0);
      if (down) {
         mc.gui.screen().keyPressed(event);
      } else {
         mc.gui.screen().keyReleased(event);
      }
   }

   private void confirm(ClientAudit.Script script, String tag, String kind) {
      script.action(
         tag + "_confirm_state",
         ROLL,
         0.3F,
         (mc, s) -> {
            HageQa.result(
               s,
               tag + "_confirm_state",
               kind.equals(GrimoireRollScreen.confirming())
                  && GrimoireRollScreen.resultShown() == null
                  && GrimoireRollScreen.sent().isEmpty()
                  && !CloverRerolls.of(mc.player).pending().isEmpty()
                  && this.pageOnly(),
               "confirming " + GrimoireRollScreen.confirming() + ", pending " + CloverRerolls.of(mc.player).pending() + ", cues " + this.heard
            );
            this.heard.clear();
            enter(mc, true);
         }
      );
      script.waitFor(tag + "_confirm_held", ROLL, 0.0F, 3.0F, mc -> GrimoireRollScreen.resultShown() != null);
      script.action(tag + "_confirm_release", ROLL, 0.0F, (mc, s) -> enter(mc, false));
   }

   private void confirmAndDuplicate(ClientAudit.Script script) {
      script.action("cd_setup", GAME, 0.3F, (mc, s) -> HageQa.onServer(mc, p -> {
         CloverRerolls.set(p, new RerollState(5, 0, 0, true, 2, List.of("heath", ""), ""));
         p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("magna")));
         CloverPages.refresh(p);
         return null;
      }));
      script.waitFor(
         "cd_synced",
         GAME,
         0.2F,
         5.0F,
         mc -> CloverRerolls.of(mc.player).grimoire() == 5 && CloverRerolls.of(mc.player).slots() == 2 && equipped(mc).equals("magna")
      );
      this.clickReroll(script, "cd_1", "noelle");
      script.waitFor(
         "cd_1_altar", ROLL, 0.0F, 30.0F, mc -> GrimoireRollScreen.deciding() && GrimoireRollScreen.seconds() >= GrimoireRollScreen.plan().decisionAt() + 0.6
      );
      script.action("cd_1_double_press", ROLL, 0.0F, (mc, s) -> {
         this.heard.removeIf(h -> h.startsWith("roll/"));
         GrimoireRollScreen.sent();
         ClientAudit.Script.press(mc, 49);
         ClientAudit.Script.press(mc, 49);
      });
      script.action(
         "cd_1_taps",
         ROLL,
         0.2F,
         (mc, s) -> {
            boolean asked = "accept".equals(GrimoireRollScreen.confirming()) && this.pageOnly();
            ClientAudit.Script.press(mc, 257);
            ClientAudit.Script.press(mc, 257);
            ClientAudit.Script.press(mc, 49);
            ClientAudit.Script.press(mc, 50);
            ClientAudit.Script.press(mc, 51);
            ClientAudit.Script.press(mc, 32);
            HageQa.result(
               s,
               "cd_double_press_only_asks",
               asked && "accept".equals(GrimoireRollScreen.confirming()) && GrimoireRollScreen.sent().isEmpty(),
               "confirming " + GrimoireRollScreen.confirming() + ", cues " + this.heard
            );
         }
      );
      script.check(
         "cd_1_nothing_decided",
         ROLL,
         0.5F,
         mc -> "accept".equals(GrimoireRollScreen.confirming())
            && GrimoireRollScreen.resultShown() == null
            && CloverRerolls.of(mc.player).pending().equals("noelle")
            && equipped(mc).equals("magna")
            && CloverRerolls.of(mc.player).stored().equals(List.of("heath", ""))
            && GrimoireRollScreen.sent().isEmpty()
      );
      still(script, "confirm_accept");
      script.action("cd_1_back", ROLL, 0.2F, (mc, s) -> {
         this.heard.clear();
         ClientAudit.Script.press(mc, 256);
      });
      script.check(
         "cd_back_to_altar",
         ROLL,
         0.3F,
         mc -> GrimoireRollScreen.confirming() == null
            && GrimoireRollScreen.deciding()
            && CloverRerolls.of(mc.player).pending().equals("noelle")
            && GrimoireRollScreen.sent().isEmpty()
            && this.heard.equals(List.of("click"))
      );
      script.action("cd_1_click_accept", ROLL, 0.2F, (mc, s) -> {
         this.heard.clear();
         mouse(mc, "roll.accept", true);
         mouse(mc, null, false);
      });
      script.waitFor(
         "cd_1_click_asked", ROLL, 0.0F, 3.0F, mc -> "accept".equals(GrimoireRollScreen.confirming()) && GrimoireRollScreen.regionPoint("roll.confirm") != null
      );
      script.action("cd_1_mouse_short", ROLL, 0.0F, (mc, s) -> {
         this.heard.clear();
         mouse(mc, "roll.confirm", true);
      });
      script.action("cd_1_mouse_short_up", ROLL, 0.0F, (mc, s) -> mouse(mc, null, false));
      script.action(
         "cd_1_click_back",
         ROLL,
         0.0F,
         (mc, s) -> {
            boolean nothing = "accept".equals(GrimoireRollScreen.confirming()) && GrimoireRollScreen.sent().isEmpty() && this.heard.equals(List.of("refused"));
            this.heard.clear();
            mouse(mc, "roll.back", true);
            mouse(mc, null, false);
            HageQa.result(
               s,
               "cd_mouse_tap_decides_nothing_back_returns",
               nothing
                  && GrimoireRollScreen.confirming() == null
                  && GrimoireRollScreen.deciding()
                  && GrimoireRollScreen.sent().isEmpty()
                  && CloverRerolls.of(mc.player).pending().equals("noelle")
                  && this.heard.equals(List.of("click")),
               "after the tap: asked and unsent " + nothing + "; after BACK: confirming " + GrimoireRollScreen.confirming() + ", cues " + this.heard
            );
         }
      );
      script.action("cd_1_deny", ROLL, 0.2F, (mc, s) -> {
         this.heard.clear();
         ClientAudit.Script.press(mc, 51);
      });
      script.check("cd_deny_asks", ROLL, 0.4F, mc -> "deny".equals(GrimoireRollScreen.confirming()) && GrimoireRollScreen.sent().isEmpty());
      still(script, "confirm_deny");
      script.action("cd_1_short_hold", ROLL, 0.2F, (mc, s) -> {
         this.heard.clear();
         enter(mc, true);
      });
      script.action("cd_1_short_release", ROLL, 0.3F, (mc, s) -> enter(mc, false));
      script.check(
         "cd_short_hold_decides_nothing",
         ROLL,
         0.5F,
         mc -> "deny".equals(GrimoireRollScreen.confirming())
            && GrimoireRollScreen.sent().isEmpty()
            && CloverRerolls.of(mc.player).pending().equals("noelle")
            && this.heard.equals(List.of("refused"))
      );
      script.action("cd_1_hold", ROLL, 0.1F, (mc, s) -> {
         this.heard.clear();
         mouse(mc, "roll.confirm", true);
      });
      script.waitFor("cd_1_denied", ROLL, 0.0F, 3.0F, mc -> GrimoireRollScreen.resultReady());
      script.action(
         "cd_1_denied_once",
         ROLL,
         0.3F,
         (mc, s) -> {
            mouse(mc, null, false);
            List<RerollRules.Action> sent = GrimoireRollScreen.sent();
            RerollState now = CloverRerolls.of(mc.player);
            HageQa.result(
               s,
               "cd_confirm_denies_once",
               "deny".equals(GrimoireRollScreen.resultShown())
                  && sent.equals(List.of(RerollRules.Action.DENY))
                  && now.pending().isEmpty()
                  && now.grimoire() == 4
                  && equipped(mc).equals("magna")
                  && this.heard.equals(List.of("drop")),
               "sent " + sent + ", rerolls " + now.grimoire() + ", equipped " + equipped(mc) + ", cues " + this.heard
            );
         }
      );
      script.action("cd_2_press", ROLL, 0.2F, (mc, s) -> {
         next(mc, "luck");
         ClientAudit.Script.press(mc, 82);
      });
      script.waitFor("cd_2_ceremony", ROLL, 0.0F, 5.0F, mc -> GrimoireRollScreen.resultShown() == null && CloverRerolls.of(mc.player).pending().equals("luck"));
      this.skip(script, "cd_2", 32);
      script.action("cd_2_accept", ROLL, 0.5F, (mc, s) -> {
         this.heard.clear();
         GrimoireRollScreen.sent();
         ClientAudit.Script.press(mc, 257);
      });
      this.confirm(script, "cd_2", "accept");
      script.waitFor("cd_2_answered", ROLL, 0.0F, 8.0F, mc -> GrimoireRollScreen.resultReady() && CloverRerolls.of(mc.player).pending().isEmpty());
      script.action(
         "cd_2_accepted_once",
         ROLL,
         0.3F,
         (mc, s) -> {
            List<RerollRules.Action> sent = GrimoireRollScreen.sent();
            HageQa.result(
               s,
               "cd_confirm_accepts_once",
               "accept".equals(GrimoireRollScreen.resultShown())
                  && sent.equals(List.of(RerollRules.Action.ACCEPT))
                  && equipped(mc).equals("luck")
                  && CloverRerolls.of(mc.player).grimoire() == 3
                  && this.heard.equals(List.of("equip")),
               "sent " + sent + ", equipped " + equipped(mc) + ", rerolls " + CloverRerolls.of(mc.player).grimoire() + ", cues " + this.heard
            );
         }
      );
      this.duplicate(script, "cd_dup_equipped", "luck", -1);
      this.duplicate(script, "cd_dup_bag", "heath", 0);
      script.key("cd_done", ROLL, 0.3F, 256);
      script.waitFor("cd_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null && !GrimoireRollScreen.showing());
      GrimoireNewBookScenario.settle(script, "cd");
      script.action("cd_dup_menu_setup", GAME, 0.3F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("noelle")));
         CloverPages.refresh(p);
         return null;
      }));
      script.waitFor("cd_dup_menu_synced", GAME, 0.2F, 5.0F, mc -> equipped(mc).equals("noelle"));
      this.clickReroll(script, "cd_dup_menu", "noelle");
      script.waitFor(
         "cd_dup_menu_open", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof GrimoireRollScreen && GrimoireRollScreen.plan().resultId().equals("noelle")
      );
      script.check(
         "cd_dup_menu_plays_ceremony",
         ROLL,
         0.1F,
         mc -> GrimoireRollScreen.seconds() < 1.5
            && GrimoireRollScreen.resultShown() == null
            && CloverRerolls.of(mc.player).pending().isEmpty()
            && CloverRerolls.of(mc.player).grimoire() == 0
      );
      script.waitFor(
         "cd_dup_menu_card",
         ROLL,
         0.0F,
         30.0F,
         mc -> "duplicate".equals(GrimoireRollScreen.resultShown()) && GrimoireRollScreen.seconds() >= GrimoireRollScreen.plan().decisionAt() + 1.5
      );
      script.action(
         "cd_dup_menu_seen",
         ROLL,
         0.0F,
         (mc, s) -> {
            GrimoireRollRules.Plan plan = GrimoireRollScreen.plan();
            Set<GrimoireRollRules.Phase> want = EnumSet.allOf(GrimoireRollRules.Phase.class);
            if (plan.twistAt() == null) {
               want.remove(GrimoireRollRules.Phase.TWIST);
            }

            HageQa.result(
               s,
               "cd_dup_menu_card",
               GrimoireRollScreen.seen().equals(want)
                  && GrimoireRollScreen.duplicateHeld() == -1
                  && CloverRerolls.of(mc.player).grimoire() == 0
                  && GrimoireRollScreen.sent().isEmpty()
                  && !GrimoireRollScreen.deciding(),
               "acts " + GrimoireRollScreen.seen() + ", held " + GrimoireRollScreen.duplicateHeld() + ", rerolls " + CloverRerolls.of(mc.player).grimoire()
            );
         }
      );
      still(script, "duplicate");
      script.key("cd_dup_menu_done", ROLL, 0.3F, 256);
      script.waitFor("cd_dup_menu_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null && !GrimoireRollScreen.showing());
      script.check(
         "cd_dup_menu_no_accept",
         GAME,
         0.2F,
         mc -> "".equals(GrimoireRollScreen.lastClosed())
            && equipped(mc).equals("noelle")
            && CloverRerolls.of(mc.player).grimoire() == 0
            && CloverRerolls.of(mc.player).pending().isEmpty()
      );
      script.waitFor("cd_none_left", GAME, 0.2F, 5.0F, mc -> CloverRerolls.of(mc.player).grimoire() == 0);
   }

   private void storeToSlot(ClientAudit.Script script) {
      script.action("ss_setup", GAME, 0.3F, (mc, s) -> HageQa.onServer(mc, p -> {
         CloverRerolls.set(p, new RerollState(3, 0, 0, true, 3, List.of("heath", "", ""), ""));
         p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("magna")));
         CloverPages.refresh(p);
         return null;
      }));
      script.waitFor(
         "ss_synced",
         GAME,
         0.2F,
         5.0F,
         mc -> CloverRerolls.of(mc.player).grimoire() == 3 && CloverRerolls.of(mc.player).slots() == 3 && equipped(mc).equals("magna")
      );
      this.clickReroll(script, "ss_1", "luck");
      script.waitFor(
         "ss_1_altar", ROLL, 0.0F, 30.0F, mc -> GrimoireRollScreen.deciding() && GrimoireRollScreen.seconds() >= GrimoireRollScreen.plan().decisionAt() + 0.6
      );
      script.action(
         "ss_1_store",
         ROLL,
         0.0F,
         (mc, s) -> {
            this.heard.removeIf(h -> h.startsWith("roll/"));
            GrimoireRollScreen.sent();
            boolean button = GrimoireRollScreen.regionPoint("roll.store") != null;
            ClientAudit.Script.press(mc, 50);
            HageQa.result(
               s,
               "ss_store_only_opens_picker",
               button
                  && GrimoireRollScreen.picking() == 1
                  && GrimoireRollScreen.sent().isEmpty()
                  && this.pageOnly()
                  && GrimoireRollScreen.resultShown() == null
                  && CloverRerolls.of(mc.player).pending().equals("luck"),
               "STORE button " + button + ", picking " + GrimoireRollScreen.picking() + ", cues " + this.heard
            );
         }
      );
      still(script, "picker");
      script.action(
         "ss_1_arrows",
         ROLL,
         0.2F,
         (mc, s) -> {
            this.heard.clear();
            List<Integer> at = new ArrayList<>();

            for (int key : new int[]{262, 262, 263, 263}) {
               ClientAudit.Script.press(mc, key);
               at.add(GrimoireRollScreen.picking());
            }

            HageQa.result(
               s,
               "ss_arrows_move_over_unlocked_slots",
               at.equals(List.of(2, 0, 2, 1)) && GrimoireRollScreen.sent().isEmpty() && this.heard.equals(List.of("click", "click", "click", "click")),
               "cursor " + at + ", cues " + this.heard
            );
            this.heard.clear();
            ClientAudit.Script.press(mc, 256);
         }
      );
      script.check(
         "ss_esc_back_to_altar",
         ROLL,
         0.3F,
         mc -> GrimoireRollScreen.picking() == -1
            && GrimoireRollScreen.deciding()
            && CloverRerolls.of(mc.player).pending().equals("luck")
            && GrimoireRollScreen.sent().isEmpty()
            && this.heard.equals(List.of("click"))
      );
      script.action("ss_1_click_store", ROLL, 0.2F, (mc, s) -> {
         mouse(mc, "roll.store", true);
         mouse(mc, null, false);
      });
      script.waitFor("ss_1_click_opened", ROLL, 0.0F, 3.0F, mc -> GrimoireRollScreen.picking() == 1 && GrimoireRollScreen.regionPoint("roll.slot.4") != null);
      script.action(
         "ss_1_hover_back",
         ROLL,
         0.0F,
         (mc, s) -> {
            List<Integer> at = new ArrayList<>();

            for (int slot : new int[]{2, 4, 0}) {
               double[] p = GrimoireRollScreen.regionPoint("roll.slot." + slot);
               mc.gui.screen().mouseMoved(p[0], p[1]);
               at.add(GrimoireRollScreen.picking());
            }

            this.heard.clear();
            mouse(mc, "roll.back", true);
            mouse(mc, null, false);
            HageQa.result(
               s,
               "ss_mouse_moves_cursor_back_returns",
               at.equals(List.of(2, 4, 0))
                  && GrimoireRollScreen.picking() == -1
                  && GrimoireRollScreen.deciding()
                  && GrimoireRollScreen.sent().isEmpty()
                  && this.heard.equals(List.of("click")),
               "cursor " + at + ", picking " + GrimoireRollScreen.picking() + ", cues " + this.heard
            );
         }
      );
      script.action(
         "ss_1_locked",
         ROLL,
         0.3F,
         (mc, s) -> {
            ClientAudit.Script.press(mc, 50);
            this.heard.clear();
            ClientAudit.Script.press(mc, 53);
            HageQa.result(
               s,
               "ss_locked_slot_refused",
               GrimoireRollScreen.picking() == 4
                  && GrimoireRollScreen.sent().isEmpty()
                  && this.heard.equals(List.of("refused"))
                  && GrimoireRollScreen.resultShown() == null,
               "picking " + GrimoireRollScreen.picking() + ", cues " + this.heard
            );
         }
      );
      script.capture("picker_locked_note_1920x1080", ROLL, 0.3F);
      script.action("ss_1_key_3", ROLL, 0.1F, (mc, s) -> {
         this.heard.clear();
         ClientAudit.Script.press(mc, 51);
      });
      script.waitFor("ss_1_stored", ROLL, 0.0F, 8.0F, mc -> GrimoireRollScreen.resultReady() && CloverRerolls.of(mc.player).pending().isEmpty());
      script.action(
         "ss_1_stored_once",
         ROLL,
         0.3F,
         (mc, s) -> {
            List<RerollRules.Action> sent = GrimoireRollScreen.sent();
            RerollState now = HageQa.onServer(mc, CloverRerolls::of);
            HageQa.result(
               s,
               "ss_open_slot_by_key_stores_at_once",
               "store".equals(GrimoireRollScreen.resultShown())
                  && sent.equals(List.of(RerollRules.Action.STORE))
                  && now.stored().equals(List.of("heath", "", "luck"))
                  && CloverRerolls.of(mc.player).stored().equals(now.stored())
                  && now.pending().isEmpty()
                  && now.grimoire() == 2
                  && equipped(mc).equals("magna")
                  && this.heard.equals(List.of("store")),
               "sent " + sent + ", server bag " + now.stored() + ", rerolls " + now.grimoire() + ", cues " + this.heard
            );
         }
      );
      script.capture("result_store_open_1920x1080", ROLL, 0.3F);
      script.key("ss_1_done", ROLL, 0.3F, 256);
      script.waitFor("ss_1_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null && !GrimoireRollScreen.showing());
      this.clickReroll(script, "ss_2", "noelle");
      script.waitFor(
         "ss_2_altar", ROLL, 0.0F, 30.0F, mc -> GrimoireRollScreen.deciding() && GrimoireRollScreen.seconds() >= GrimoireRollScreen.plan().decisionAt() + 0.6
      );
      script.action(
         "ss_2_pick_filled",
         ROLL,
         0.0F,
         (mc, s) -> {
            this.heard.removeIf(h -> h.startsWith("roll/"));
            GrimoireRollScreen.sent();
            ClientAudit.Script.press(mc, 50);
            boolean picker = GrimoireRollScreen.picking() == 1 && this.pageOnly();
            this.heard.clear();
            ClientAudit.Script.press(mc, 49);
            HageQa.result(
               s,
               "ss_filled_slot_only_asks",
               picker
                  && "overwrite".equals(GrimoireRollScreen.confirming())
                  && GrimoireRollScreen.sent().isEmpty()
                  && this.pageOnly()
                  && GrimoireRollScreen.resultShown() == null,
               "picker " + picker + ", confirming " + GrimoireRollScreen.confirming() + ", cues " + this.heard
            );
         }
      );
      still(script, "confirm_overwrite");
      script.action(
         "ss_2_taps",
         ROLL,
         0.2F,
         (mc, s) -> {
            for (int key : new int[]{257, 257, 49, 50, 51, 263, 262, 32}) {
               ClientAudit.Script.press(mc, key);
            }

            RerollState now = HageQa.onServer(mc, CloverRerolls::of);
            HageQa.result(
               s,
               "ss_overwrite_taps_decide_nothing",
               "overwrite".equals(GrimoireRollScreen.confirming())
                  && GrimoireRollScreen.sent().isEmpty()
                  && now.stored().equals(List.of("heath", "", "luck"))
                  && now.pending().equals("noelle"),
               "server bag " + now.stored() + ", pending " + now.pending()
            );
            this.heard.clear();
            ClientAudit.Script.press(mc, 256);
            boolean picker = GrimoireRollScreen.confirming() == null && GrimoireRollScreen.picking() == 0 && this.heard.equals(List.of("click"));
            this.heard.clear();
            ClientAudit.Script.press(mc, 256);
            HageQa.result(
               s,
               "ss_esc_back_to_picker_then_altar",
               picker
                  && GrimoireRollScreen.picking() == -1
                  && GrimoireRollScreen.deciding()
                  && GrimoireRollScreen.sent().isEmpty()
                  && this.heard.equals(List.of("click")),
               "back to the picker " + picker + ", picking " + GrimoireRollScreen.picking() + ", cues " + this.heard
            );
         }
      );
      script.action("ss_2_click_store", ROLL, 0.3F, (mc, s) -> {
         mouse(mc, "roll.store", true);
         mouse(mc, null, false);
      });
      script.waitFor("ss_2_click_opened", ROLL, 0.0F, 3.0F, mc -> GrimoireRollScreen.picking() >= 0 && GrimoireRollScreen.regionPoint("roll.slot.0") != null);
      script.action("ss_2_click_slot", ROLL, 0.0F, (mc, s) -> {
         mouse(mc, "roll.slot.0", true);
         mouse(mc, null, false);
      });
      script.waitFor(
         "ss_2_click_asked",
         ROLL,
         0.0F,
         3.0F,
         mc -> "overwrite".equals(GrimoireRollScreen.confirming()) && GrimoireRollScreen.regionPoint("roll.confirm") != null
      );
      script.action("ss_2_mouse_short", ROLL, 0.0F, (mc, s) -> {
         this.heard.clear();
         mouse(mc, "roll.confirm", true);
      });
      script.action("ss_2_mouse_short_up", ROLL, 0.0F, (mc, s) -> mouse(mc, null, false));
      script.action(
         "ss_2_click_back",
         ROLL,
         0.0F,
         (mc, s) -> {
            boolean nothing = "overwrite".equals(GrimoireRollScreen.confirming())
               && GrimoireRollScreen.sent().isEmpty()
               && this.heard.equals(List.of("refused"));
            this.heard.clear();
            mouse(mc, "roll.back", true);
            mouse(mc, null, false);
            HageQa.result(
               s,
               "ss_mouse_tap_overwrites_nothing_back_to_picker",
               nothing
                  && GrimoireRollScreen.confirming() == null
                  && GrimoireRollScreen.picking() == 0
                  && GrimoireRollScreen.sent().isEmpty()
                  && this.heard.equals(List.of("click")),
               "after the tap: asked and unsent " + nothing + "; after BACK: picking " + GrimoireRollScreen.picking() + ", cues " + this.heard
            );
         }
      );
      script.waitFor("ss_2_picker_again", ROLL, 0.0F, 3.0F, mc -> GrimoireRollScreen.picking() == 0 && GrimoireRollScreen.regionPoint("roll.slot.0") != null);
      script.action("ss_2_click_slot_again", ROLL, 0.0F, (mc, s) -> {
         mouse(mc, "roll.slot.0", true);
         mouse(mc, null, false);
      });
      script.waitFor(
         "ss_2_asked_again",
         ROLL,
         0.0F,
         3.0F,
         mc -> "overwrite".equals(GrimoireRollScreen.confirming()) && GrimoireRollScreen.regionPoint("roll.confirm") != null
      );
      script.action("ss_2_hold", ROLL, 0.1F, (mc, s) -> {
         this.heard.clear();
         mouse(mc, "roll.confirm", true);
      });
      script.waitFor("ss_2_overwritten", ROLL, 0.0F, 3.0F, mc -> GrimoireRollScreen.resultReady());
      script.action(
         "ss_2_overwritten_once",
         ROLL,
         0.3F,
         (mc, s) -> {
            mouse(mc, null, false);
            List<RerollRules.Action> sent = GrimoireRollScreen.sent();
            RerollState now = HageQa.onServer(mc, CloverRerolls::of);
            HageQa.result(
               s,
               "ss_held_confirm_overwrites_once",
               "store".equals(GrimoireRollScreen.resultShown())
                  && sent.equals(List.of(RerollRules.Action.STORE))
                  && now.stored().equals(List.of("noelle", "", "luck"))
                  && CloverRerolls.of(mc.player).stored().equals(now.stored())
                  && now.pending().isEmpty()
                  && now.grimoire() == 1
                  && equipped(mc).equals("magna")
                  && this.heard.equals(List.of("drop")),
               "sent " + sent + ", server bag " + now.stored() + ", rerolls " + now.grimoire() + ", cues " + this.heard
            );
         }
      );
      still(script, "result_replaced");
      script.key("ss_2_done", ROLL, 0.3F, 256);
      script.waitFor("ss_2_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null && !GrimoireRollScreen.showing());
      this.clickReroll(script, "ss_3", "sekke");
      script.waitFor("ss_3_open", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof GrimoireRollScreen);
      this.skip(script, "ss_3", 32);
      Object[][] bad = new Object[][]{
         {5, "", "a locked slot"},
         {-1, "", "no slot"},
         {6, "", "a slot past the bag"},
         {0, "", "a filled slot named open"},
         {0, "heath", "a filled slot named with another book"},
         {1, "luck", "an open slot named filled"}
      };

      for (int i = 0; i < bad.length; i++) {
         int n = i;
         script.action(
            "ss_3_bad_" + i,
            ROLL,
            0.5F,
            (mc, s) -> ClientPacketDistributor.sendToServer(
               new RerollActionPayload(RerollRules.Action.STORE.ordinal(), (Integer)bad[n][0], (String)bad[n][1]), new CustomPacketPayload[0]
            )
         );
         script.action(
            "ss_3_bad_" + i + "_refused",
            ROLL,
            0.6F,
            (mc, s) -> {
               RerollState now = HageQa.onServer(mc, CloverRerolls::of);
               HageQa.result(
                  s,
                  "ss_server_refuses_" + n,
                  now.stored().equals(List.of("noelle", "", "luck")) && now.pending().equals("sekke") && now.grimoire() == 0 && GrimoireRollScreen.deciding(),
                  bad[n][2] + " (slot " + bad[n][0] + ", expect '" + bad[n][1] + "'): server bag " + now.stored() + ", pending " + now.pending()
               );
            }
         );
      }

      script.action("ss_3_store", ROLL, 0.5F, (mc, s) -> {
         GrimoireRollScreen.refused("");
         GrimoireRollScreen.sent();
         this.heard.clear();
         ClientAudit.Script.press(mc, 50);
         ClientAudit.Script.press(mc, 257);
      });
      script.waitFor("ss_3_stored", ROLL, 0.0F, 8.0F, mc -> GrimoireRollScreen.resultReady() && CloverRerolls.of(mc.player).pending().isEmpty());
      script.action(
         "ss_3_stored_once",
         ROLL,
         0.3F,
         (mc, s) -> {
            List<RerollRules.Action> sent = GrimoireRollScreen.sent();
            RerollState now = HageQa.onServer(mc, CloverRerolls::of);
            HageQa.result(
               s,
               "ss_enter_stores_in_first_open_slot",
               "store".equals(GrimoireRollScreen.resultShown())
                  && sent.equals(List.of(RerollRules.Action.STORE))
                  && now.stored().equals(List.of("noelle", "sekke", "luck")),
               "sent " + sent + ", server bag " + now.stored() + ", cues " + this.heard
            );
         }
      );
      script.key("ss_3_done", ROLL, 0.3F, 256);
      script.waitFor("ss_3_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null && !GrimoireRollScreen.showing());
      script.action("ss_4_setup", GAME, 0.3F, (mc, s) -> HageQa.onServer(mc, p -> {
         CloverRerolls.set(p, new RerollState(1, 0, 0, false, 0, List.of(), ""));
         return null;
      }));
      script.waitFor("ss_4_synced", GAME, 0.2F, 5.0F, mc -> CloverRerolls.of(mc.player).grimoire() == 1 && !CloverRerolls.of(mc.player).bag());
      this.clickReroll(script, "ss_4", "mars");
      script.waitFor("ss_4_open", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof GrimoireRollScreen);
      this.skip(script, "ss_4", 32);
      script.action(
         "ss_4_no_bag",
         ROLL,
         0.3F,
         (mc, s) -> {
            boolean buy = GrimoireRollScreen.regionPoint("roll.buy_bag") != null && GrimoireRollScreen.regionPoint("roll.store") == null;
            this.heard.clear();
            GrimoireRollScreen.sent();
            ClientAudit.Script.press(mc, 50);
            mouse(mc, "roll.buy_bag", true);
            mouse(mc, null, false);
            RerollState now = HageQa.onServer(mc, CloverRerolls::of);
            HageQa.result(
               s,
               "ss_no_bag_is_buy_bag",
               buy
                  && GrimoireRollScreen.picking() == -1
                  && GrimoireRollScreen.deciding()
                  && GrimoireRollScreen.sent().isEmpty()
                  && this.heard.equals(List.of("refused", "refused"))
                  && now.pending().equals("mars")
                  && !now.bag(),
               "BUY BAG button " + buy + ", picking " + GrimoireRollScreen.picking() + ", cues " + this.heard
            );
            this.heard.clear();
         }
      );
      script.capture("no_bag_altar_1920x1080", ROLL, 0.3F);
      this.decide(script, "ss_4", 51, "drop", 0);
   }

   private void duplicate(ClientAudit.Script script, String tag, String book, int held) {
      int[] before = new int[1];
      script.action(tag + "_press", ROLL, 0.3F, (mc, s) -> {
         before[0] = CloverRerolls.of(mc.player).grimoire();
         GrimoireRollScreen.sent();
         this.heard.clear();
         next(mc, book);
         ClientAudit.Script.press(mc, 82);
      });
      script.waitFor(
         tag + "_ceremony",
         ROLL,
         0.0F,
         5.0F,
         mc -> GrimoireRollScreen.resultShown() == null && GrimoireRollScreen.plan().resultId().equals(book) && GrimoireRollScreen.seconds() < 1.5
      );
      script.check(
         tag + "_summon_cue", ROLL, 0.3F, mc -> this.heard.contains("roll/summon") && !this.heard.contains("reroll") && !this.heard.contains("refused")
      );
      script.key(tag + "_skip", ROLL, 0.9F, 32);
      script.waitFor(tag + "_card", ROLL, 0.0F, 3.0F, mc -> "duplicate".equals(GrimoireRollScreen.resultShown()) && GrimoireRollScreen.resultReady());
      script.action(
         tag + "_keys",
         ROLL,
         0.4F,
         (mc, s) -> {
            String was = equipped(mc);
            List<String> bag = CloverRerolls.of(mc.player).stored();
            ClientAudit.Script.press(mc, 49);
            ClientAudit.Script.press(mc, 50);
            ClientAudit.Script.press(mc, 51);
            ClientAudit.Script.press(mc, 257);
            ClientAudit.Script.press(mc, 257);
            List<RerollRules.Action> sent = GrimoireRollScreen.sent();
            RerollState now = CloverRerolls.of(mc.player);
            HageQa.result(
               s,
               tag + "_spent_once_no_decision",
               "duplicate".equals(GrimoireRollScreen.resultShown())
                  && GrimoireRollScreen.duplicateHeld() == held
                  && now.grimoire() == before[0] - 1
                  && now.pending().isEmpty()
                  && sent.equals(List.of(RerollRules.Action.ROLL_GRIMOIRE))
                  && GrimoireRollScreen.confirming() == null
                  && !GrimoireRollScreen.deciding()
                  && equipped(mc).equals(was)
                  && now.stored().equals(bag),
               book
                  + " held "
                  + GrimoireRollScreen.duplicateHeld()
                  + ", rerolls "
                  + before[0]
                  + " -> "
                  + now.grimoire()
                  + ", pending '"
                  + now.pending()
                  + "', sent "
                  + sent
            );
         }
      );
      script.capture(tag, ROLL, 0.3F);
   }

   private static void still(ClientAudit.Script script, String name) {
      script.waitFor(name + "_settled", ROLL, 0.0F, 3.0F, mc -> GrimoireRollScreen.confirming() == null || GrimoireRollScreen.confirmSeconds() >= 0.3);
      script.action(name + "_rt", ROLL, 0.3F, (mc, s) -> {
         GrimoireRollScreen.hold(true);
         s.log("frame " + name + " rt=" + GrimoireRollScreen.seconds());
      });
      script.capture(name + "_1920x1080", ROLL, 0.2F);
      size(script, name + "_", ROLL, 854, 480);
      script.capture(name + "_854x480", ROLL, 0.4F);
      size(script, name + "_b_", ROLL, 1920, 1080);
      script.action(name + "_on", ROLL, 0.2F, (mc, s) -> GrimoireRollScreen.hold(false));
   }

   private void whole(ClientAudit.Script script, String tag) {
      script.waitFor(tag + "_altar", ROLL, 0.0F, 30.0F, mc -> GrimoireRollScreen.deciding());
      script.action(
         tag + "_acts",
         ROLL,
         0.6F,
         (mc, s) -> {
            GrimoireRollRules.Plan plan = GrimoireRollScreen.plan();
            Set<GrimoireRollRules.Phase> want = EnumSet.allOf(GrimoireRollRules.Phase.class);
            if (plan.twistAt() == null) {
               want.remove(GrimoireRollRules.Phase.TWIST);
            }

            HageQa.result(
               s,
               tag + "_every_act",
               GrimoireRollScreen.seen().equals(want),
               plan.resultId() + " " + GrimoireRollScreen.seen() + ", altar planned at " + String.format("%.2f", plan.decisionAt()) + " s"
            );
            frames(s, tag);
            this.cues(s, tag, plan);
         }
      );
      script.capture(tag + "_altar", ROLL, 0.3F);
   }

   private void skip(ClientAudit.Script script, String tag, int key) {
      script.key(tag + "_skip", ROLL, 1.2F, key);
      script.waitFor(tag + "_altar", ROLL, 0.0F, 2.0F, mc -> GrimoireRollScreen.deciding() && !CloverRerolls.of(mc.player).pending().isEmpty());
      script.capture(tag + "_altar", ROLL, 0.6F);
   }

   private void decide(ClientAudit.Script script, String tag, int key, String cue, int left) {
      this.decide(script, tag, key, cue, left, true);
   }

   private void decide(ClientAudit.Script script, String tag, int key, String cue, int left, boolean close) {
      script.action(tag + "_decide", ROLL, 0.5F, (mc, s) -> {
         this.rolled = CloverRerolls.of(mc.player).pending();
         this.before = equipped(mc);
         this.bagBefore = CloverRerolls.of(mc.player).stored();
         this.heard.removeIf(h -> h.startsWith("roll/"));
         GrimoireRollScreen.sent();
         s.log(tag + ": rolled " + this.rolled + ", " + cue);
         ClientAudit.Script.press(mc, key);
      });
      String kind = cue.equals("equip") ? "accept" : (cue.equals("store") ? "store" : "deny");
      if (!kind.equals("store")) {
         this.confirm(script, tag, kind);
      } else {
         script.action(
            tag + "_pick",
            ROLL,
            0.3F,
            (mc, s) -> {
               HageQa.result(
                  s,
                  tag + "_picker",
                  GrimoireRollScreen.picking() == RerollRules.freeSlot(this.bagBefore) && GrimoireRollScreen.sent().isEmpty() && this.pageOnly(),
                  "picking " + GrimoireRollScreen.picking() + ", bag " + this.bagBefore + ", cues " + this.heard
               );
               this.heard.clear();
               ClientAudit.Script.press(mc, 257);
            }
         );
      }

      script.waitFor(tag + "_decided", ROLL, 0.0F, 8.0F, mc -> GrimoireRollScreen.resultReady() && CloverRerolls.of(mc.player).pending().isEmpty());
      script.action(
         tag + "_once",
         ROLL,
         0.3F,
         (mc, s) -> {
            List<RerollRules.Action> sent = GrimoireRollScreen.sent();
            HageQa.result(
               s,
               tag + "_result_plate",
               kind.equals(GrimoireRollScreen.resultShown()) && sent.size() == 1 && sent.get(0).name().toLowerCase(Locale.ROOT).equals(kind),
               GrimoireRollScreen.resultShown() + ", sent " + sent
            );
            RerollState now = CloverRerolls.of(mc.player);

            boolean landed = switch (cue) {
               case "equip" -> equipped(mc).equals(this.rolled) && now.stored().equals(this.bagBefore);
               case "store" -> equipped(mc).equals(this.before)
                  && Collections.frequency(now.stored(), this.rolled) == Collections.frequency(this.bagBefore, this.rolled) + 1;
               default -> equipped(mc).equals(this.before) && now.stored().equals(this.bagBefore);
            };
            HageQa.result(
               s,
               tag + "_decision_once",
               landed && now.grimoire() == left && !GrimoireRollScreen.due() && this.heard.equals(List.of(cue)),
               cue + " " + this.rolled + ": equipped " + equipped(mc) + ", stored " + now.stored() + ", rerolls " + now.grimoire() + ", cues " + this.heard
            );
         }
      );
      if (close) {
         script.key(tag + "_done", ROLL, 0.1F, 256);
         script.waitFor(tag + "_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null && !GrimoireRollScreen.showing());
         if (cue.equals("equip")) {
            GrimoireNewBookScenario.settle(script, tag);
         }
      }
   }

   private static void frames(ClientAudit.Script s, String tag) {
      List<double[]> f = GrimoireRollScreen.orbitFrames();
      double[] paint = f.stream().mapToDouble(x -> x[0]).sorted().toArray();
      double[] gap = f.stream().mapToDouble(x -> x[1]).sorted().toArray();
      if (paint.length < 30) {
         HageQa.result(s, tag + "_orbit_frames", false, paint.length + " frames");
      } else {
         double p95 = paint[(int)(paint.length * 0.95)];
         HageQa.result(
            s,
            tag + "_orbit_frame_time",
            p95 < 16.666666666666668,
            String.format(
               "%d frames: paint+upload avg %.2f p95 %.2f max %.2f ms; frame gap avg %.2f p95 %.2f max %.2f ms",
               paint.length,
               Arrays.stream(paint).average().orElse(0.0),
               p95,
               paint[paint.length - 1],
               Arrays.stream(gap).average().orElse(0.0),
               gap[(int)(gap.length * 0.95)],
               gap[gap.length - 1]
            )
         );
      }
   }

   private void cues(ClientAudit.Script s, String tag, GrimoireRollRules.Plan plan) {
      long ticks = this.heard.stream().filter(h -> h.startsWith("roll/tick_")).count();
      boolean ok = this.once("roll/summon")
         && this.once("roll/bed")
         && this.once("roll/converge")
         && this.heard.stream().filter(h -> h.startsWith("roll/reveal_")).count() == 1L
         && ticks >= plan.tickTimes().size()
         && !this.heard.contains("reroll")
         && this.heard.stream().noneMatch(h -> h.startsWith("!"))
         && (plan.leaves() < 4 || this.once("roll/twist_" + plan.leaves() + "leaf"));
      HageQa.result(s, tag + "_cues", ok, this.heard.toString());
   }

   private boolean once(String id) {
      return this.heard.stream().filter(id::equals).count() == 1L;
   }

   private void forced(ClientAudit.Script script, String book, String size) {
      String tag = book + "_" + size;
      openSheet(script, tag);
      script.action(
         tag + "_roll",
         SHEET,
         0.5F,
         (mc, s) -> {
            this.heard.clear();
            HageQa.onServer(
               mc,
               p -> {
                  CloverRerolls.set(p, RerollRules.rollGrimoire(RerollRules.give(CloverRerolls.of(p), RerollRules.Kind.GRIMOIRE, 1), "", book).state());
                  PacketDistributor.sendToPlayer(
                     p,
                     GrimoireRevealPayload.forPlayer(p, book, GrimoirePoolRules.tierChanceForBook(book, CloverCeremony.rarityWeights()), true),
                     new CustomPacketPayload[0]
                  );
                  PacketDistributor.sendToPlayer(
                     p,
                     new RerollAnswerPayload(RerollRules.Action.ROLL_GRIMOIRE.ordinal(), "ok", CloverStats.stats(p).race(), CloverStats.stats(p).cls()),
                     new CustomPacketPayload[0]
                  );
                  return null;
               }
            );
         }
      );
      script.waitFor(tag + "_open", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof GrimoireRollScreen && GrimoireRollScreen.plan().resultId().equals(book));
      at(script, tag, "act1_shelves", p -> 0.62);
      at(script, tag, "act2_orbit", p -> p.t0() + 0.25);
      at(script, tag, "act2_slowing", p -> p.convergeAt() - 0.5);
      at(script, tag, "act3_leaves", p -> p.convergeAt() + 0.95);
      if (!book.equals("noelle")) {
         at(script, tag, "act3_twist", p -> p.twistAt() + p.twistDur() * 0.6);
      }

      at(script, tag, "act4_unseal", p -> p.revealAt() + 0.2);
      at(script, tag, "act5_altar", p -> p.decisionAt() + 1.0);
      script.action(
         tag + "_acts",
         ROLL,
         0.1F,
         (mc, s) -> {
            HageQa.result(
               s,
               tag + "_reached_altar",
               GrimoireRollScreen.deciding() && GrimoireRollScreen.seen().contains(GrimoireRollRules.Phase.DECISION),
               GrimoireRollScreen.seen().toString()
            );
            this.cues(s, tag, GrimoireRollScreen.plan());
         }
      );
      this.decide(script, tag, 51, "drop", 0);
   }

   private static void at(ClientAudit.Script script, String tag, String act, ToDoubleFunction<GrimoireRollRules.Plan> when) {
      script.waitFor(tag + "_" + act + "_due", ROLL, 0.0F, 30.0F, mc -> GrimoireRollScreen.seconds() >= when.applyAsDouble(GrimoireRollScreen.plan()));
      script.action(tag + "_" + act + "_rt", ROLL, 0.0F, (mc, s) -> {
         GrimoireRollScreen.hold(true);
         s.log("frame " + tag + "_" + act + " rt=" + GrimoireRollScreen.seconds());
      });
      script.capture(tag + "_" + act, ROLL, 0.15F);
      script.action(tag + "_" + act + "_on", ROLL, 0.15F, (mc, s) -> GrimoireRollScreen.hold(false));
   }

   private static void openSheet(ClientAudit.Script script, String tag) {
      script.action(tag + "_tap_e", GAME, 0.3F, (mc, s) -> ClientAudit.Script.tapKey(mc, 69));
      script.waitFor(tag + "_sheet_open", SHEET, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
   }

   private static CloverStatSheetScreen sheet(Minecraft mc) {
      return (CloverStatSheetScreen)mc.gui.screen();
   }

   private static boolean has(Minecraft mc, String id) {
      return mc.gui.screen() instanceof CloverStatSheetScreen sheet && sheet.paintedRegions().stream().anyMatch(r -> r.id().equals(id));
   }

   private static String equipped(Minecraft mc) {
      CloverGrimoires.Book book = CloverPlayerGrimoire.owned(mc.player);
      return book == null ? "" : book.id();
   }

   private static void click(Minecraft mc, String id) {
      CloverStatSheetScreen sheet = sheet(mc);
      StatSheetLayout.Region r = sheet.paintedRegions()
         .stream()
         .filter(xx -> xx.id().equals(id))
         .findFirst()
         .orElseThrow(() -> new IllegalStateException("no region " + id + " on " + sheet.tab()));
      int[] d = sheet.drawn();
      double gs = mc.getWindow().getGuiScale();
      double x = (d[0] + (r.x() + r.w() / 2.0) * d[2]) / gs;
      double y = (d[1] + (r.y() + r.h() / 2.0) * d[2]) / gs;
      sheet.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)), false);
   }
}
