package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CeremonySite;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.cutscene.ClientOverlookCutscene;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.exam.ClientKikka;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.battle.BaseBar;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.client.ui.hud.CloverHudProbe;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestView;
import com.mojang.blaze3d.platform.Window;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Util;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import org.lwjgl.glfw.GLFW;

public final class CutsceneHudTexelScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final int[][] WINDOWS = new int[][]{{1920, 1080}, {854, 480}};
   private static final int[] SCALES = new int[]{2, 3, 4};
   private static final Vec3 AISLE = CeremonySite.toWorld(new Vec3(21.85, 4.0, 37.75));
   private static final Set<String> SIZE_ONLY = Set.of("ceremony.waypoint", "ceremony.prompt");
   private final List<CutsceneHudTexelScenario.Sample> samples = new ArrayList<>();
   private final Map<String, CutsceneHudTexelScenario.Sample> last = new HashMap<>();
   private final Map<String, int[]> rects = new HashMap<>();
   private boolean recording;
   private int width;
   private int height;
   private int scale;
   private boolean hudHidden;
   private Difficulty difficulty = Difficulty.NORMAL;
   private String story;
   private CeremonyProgress ceremony;
   private CeremonyProgress award;
   private GameType mode;
   private ResourceKey<Level> dimension;
   private Vec3 home;
   private float yaw;
   private float pitch;
   private long markMs;

   @Override
   public String description() {
      return "Ceremony and cutscene overlays: same px size at GUI 2/3/4, tracker texel, no overlaps, frame-sampled fades";
   }

   @Override
   public long timeoutSeconds() {
      return 600L;
   }

   @Override
   public void cleanup(Minecraft mc) {
      CloverHudProbe.observer = null;
      QuestUiQa.hold(false);

      try {
         ClientAudit.Script.runCommand(mc, "tick unfreeze");
      } catch (RuntimeException var3) {
      }
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      s.action("respawn_if_needed", ANY, 0.0F, (mc, log) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.waitFor("unlock_clear", ANY, 0.2F, 30.0F, mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty());
      s.waitFor("no_screen", ANY, 0.2F, 20.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         RoadQuestScenario.closeChapterCards(mc);
         return mc.gui.screen() == null && mc.player != null && mc.player.isAlive();
      });
      s.action("difficulty_seen", GAME, 0.1F, (mc, log) -> this.difficulty = mc.getSingleplayerServer().getWorldData().getDifficulty());
      s.command("peaceful", GAME, 0.1F, "difficulty peaceful");
      s.command("noon", GAME, 0.1F, "execute in blockclover:hage run time set noon");
      s.action(
         "stage_ceremony",
         GAME,
         0.1F,
         (mc, log) -> {
            this.width = mc.getWindow().getScreenWidth();
            this.height = mc.getWindow().getScreenHeight();
            this.scale = (Integer)mc.options.guiScale().get();
            this.hudHidden = mc.gui.hud.isHidden();
            if (this.hudHidden) {
               mc.gui.hud.toggle();
            }

            CloverHudProbe.observer = (piece, x, y, w, h, t, alpha, ms) -> {
               CutsceneHudTexelScenario.Sample sample = new CutsceneHudTexelScenario.Sample(piece, x, y, w, h, t, alpha, ms);
               this.last.put(piece, sample);
               if (this.recording) {
                  this.samples.add(sample);
               }
            };
            this.view(mc, 1920, 1080, 2);
            HageQa.onServer(mc, p -> {
               this.story = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
               this.ceremony = CloverCeremony.progress(p);
               this.award = CloverCeremony.extraAward(p);
               this.mode = p.gameMode();
               this.dimension = p.level().dimension();
               this.home = p.position();
               this.yaw = p.getYRot();
               this.pitch = p.getXRot();
               QuestQa.reset(p);
               CloverCeremony.qaRestore(p, new CeremonyProgress(1, false, 0, false));
               p.setHealth(p.getMaxHealth());
               return null;
            });
            QuestUiQa.hold(true);
            String q = "blockclover.prelude.";
            QuestView.TrackerView tracker = new QuestView.TrackerView(
               "prelude/m6", q + "q.m6.title", "main", "s2", q + "q.m6.s2", 0, 0, q + "place.tower", null, 0, null, false, 0, false, null, null, null
            );
            QuestUiQa.view(
               new QuestView(
                  false, null, null, false, tracker, List.of(), q + "month.march", 0, 1, "morning", q + "period.morning", null, List.of(), false, List.of()
               )
            );
            this.record();
            HageQa.teleport(mc, AISLE.x, AISLE.y, AISLE.z, -90.0F, 0.0F, GameType.ADVENTURE);
         }
      );
      s.waitFor("at_aisle", GAME, 0.2F, 65.0F, HageQa.settled(AISLE.x, AISLE.z, 2));
      s.action(
         "ceremony_state",
         GAME,
         0.5F,
         (mc, log) -> {
            QuestView story = QuestClientModel.view();
            log.log(
               "ceremony state "
                  + ClientCeremony.state()
                  + ", guide "
                  + ClientCeremony.guideShown()
                  + ", in hall "
                  + ClientCeremony.inHall()
                  + ", story started "
                  + story.started()
                  + ", offer "
                  + story.offer()
                  + ", drawn "
                  + this.last.keySet()
                  + ", screen "
                  + mc.gui.screen()
            );
         }
      );
      s.waitFor("ceremony_guide_shown", GAME, 0.1F, 10.0F, mc -> this.full("ceremony.objective") && this.full("ceremony.prompt"));
      s.action("check_card_fade_in", GAME, 0.05F, (mc, log) -> this.ramp(s, "ceremony_objective_fades_in", "ceremony.objective", true, 0L));
      this.sizes(s, "ceremony", "ceremony.objective", "ceremony.waypoint", "ceremony.prompt");
      s.action("gui3_for_talk", GAME, 0.05F, (mc, log) -> this.view(mc, 1920, 1080, 3));
      s.waitFor("gui3_prompt_settled", GAME, 0.2F, 10.0F, mc -> fits(mc, 1920, 1080, 3) && this.full("ceremony.prompt"));
      s.action("talk", GAME, 0.1F, (mc, log) -> {
         this.record();
         InteractionKeyMappingTriggered click = ClientHooks.onClickInput(1, mc.options.keyUse, InteractionHand.MAIN_HAND);
         HageQa.result(s, "talk_claimed", click.isCanceled(), "Use beside the aisle candidate");
      });
      s.waitFor("caption_shown", GAME, 0.1F, 8.0F, mc -> ClientCeremony.conversing() && this.full("ceremony.caption") && this.gone("ceremony.prompt"));
      s.command("freeze_talk", GAME, 0.0F, "tick freeze");
      s.action("check_talk_fades", GAME, 0.05F, (mc, log) -> {
         this.ramp(s, "ceremony_prompt_fades_out", "ceremony.prompt", false, 0L);
         this.ramp(s, "ceremony_caption_fades_in", "ceremony.caption", true, 0L);
         this.recording = false;
      });
      this.sizes(s, "ceremony_talk", "ceremony.caption", "ceremony.objective");
      s.command("unfreeze_talk", GAME, 0.05F, "tick unfreeze");
      s.waitFor("talk_over", GAME, 0.2F, 10.0F, mc -> !ClientCeremony.conversing());
      s.action("story_view_released", GAME, 0.0F, (mc, log) -> QuestUiQa.hold(false));
      s.command("normal_for_cutscenes", GAME, 0.1F, "difficulty normal");
      s.action("view_for_revchi", GAME, 0.05F, (mc, log) -> {
         this.view(mc, 1920, 1080, 3);
         this.record();
      });
      s.command("start_revchi", GAME, 0.1F, "execute as @p run clover cutscene revchi");
      s.waitFor("revchi_caption_and_skip", GAME, 0.1F, 40.0F, mc -> ClientRevchiCutscene.active() && this.full("revchi.caption") && this.full("revchi.skip"));
      s.command("freeze_revchi", GAME, 0.0F, "tick freeze");
      s.action("check_revchi_fade_in", GAME, 0.05F, (mc, log) -> {
         this.ramp(s, "revchi_skip_fades_in", "revchi.skip", true, 0L);
         this.ramp(s, "revchi_caption_fades_in", "revchi.caption", true, 0L);
         this.recording = false;
      });
      this.sizes(s, "revchi", "revchi.caption", "revchi.skip");
      s.action("view_for_crossfade", GAME, 0.05F, (mc, log) -> {
         this.view(mc, 1920, 1080, 3);
         this.record();
         this.markMs = 0L;
      });
      s.command("unfreeze_revchi", GAME, 0.05F, "tick unfreeze");
      s.waitFor(
         "revchi_line_crossfaded",
         GAME,
         0.1F,
         40.0F,
         mc -> {
            CutsceneHudTexelScenario.Sample out = this.last.get("revchi.caption_out");
            if (out != null && this.markMs == 0L) {
               this.markMs = this.samples
                  .stream()
                  .filter(q -> q.piece().equals("revchi.caption_out"))
                  .mapToLong(CutsceneHudTexelScenario.Sample::ms)
                  .min()
                  .orElse(0L);
            }

            return this.markMs > 0L && this.gone("revchi.caption_out") && this.full("revchi.caption");
         }
      );
      s.action(
         "check_crossfade",
         GAME,
         0.05F,
         (mc, log) -> {
            this.ramp(
               s,
               "revchi_old_line_fades_out",
               this.samples.stream().filter(q -> q.piece().equals("revchi.caption_out") || q.piece().equals("revchi.caption") && q.ms() < this.markMs).toList(),
               false
            );
            this.ramp(s, "revchi_new_line_fades_in", "revchi.caption", true, this.markMs);
            this.recording = false;
         }
      );
      s.capture("revchi_after_crossfade", GAME, 0.05F);
      s.command("stop_revchi", GAME, 0.05F, "execute as @p run clover cutscene stop");
      s.waitFor("revchi_stopped", ANY, 0.2F, 20.0F, mc -> !ClientRevchiCutscene.active() && mc.gui.screen() == null);
      s.action("view_for_overlook", GAME, 0.3F, (mc, log) -> {
         this.view(mc, 1920, 1080, 3);
         this.record();
      });
      s.command("start_overlook", GAME, 0.1F, "execute as @p run clover cutscene overlook");
      s.waitFor(
         "overlook_caption_and_skip", GAME, 0.1F, 60.0F, mc -> ClientOverlookCutscene.active() && this.full("overlook.caption") && this.full("overlook.skip")
      );
      s.command("freeze_overlook", GAME, 0.0F, "tick freeze");
      s.action("check_overlook_fade_in", GAME, 0.05F, (mc, log) -> {
         this.ramp(s, "overlook_skip_fades_in", "overlook.skip", true, 0L);
         this.recording = false;
      });
      this.sizes(s, "overlook", "overlook.caption", "overlook.skip");
      s.command("unfreeze_overlook", GAME, 0.05F, "tick unfreeze");
      s.command("stop_overlook", GAME, 0.05F, "execute as @p run clover cutscene stop");
      s.waitFor("overlook_stopped", ANY, 0.2F, 20.0F, mc -> !ClientOverlookCutscene.active() && mc.gui.screen() == null);
      this.kikka(s);
      s.action("restore", ANY, 0.1F, (mc, log) -> {
         CloverHudProbe.observer = null;
         mc.options.guiScale().set(this.scale);
         mc.resizeGui();
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.width, this.height);
         if (this.hudHidden != mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, p -> {
            CloverCeremony.qaRestore(p, this.ceremony, this.award);
            QuestQa.load(p, this.story);
            p.level().getServer().setDifficulty(this.difficulty, true);
            p.setGameMode(this.mode);
            return p.teleportTo(p.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
         });
      });
      s.done(ANY, 0.3F);
   }

   private void kikka(ClientAudit.Script s) {
      int view = 0;

      for (int[] win : WINDOWS) {
         String size = win[0] + "x" + win[1];

         for (int gui : win[0] == 1920 ? SCALES : new int[]{2}) {
            String tag = "kikka_" + size + "_gui" + gui;
            boolean first = view++ == 0;
            s.action(tag + "_set", GAME, 0.2F, (mc, log) -> this.view(mc, win[0], win[1], gui));
            s.waitFor(tag + "_fits", GAME, 0.1F, 10.0F, mc -> fits(mc, win[0], win[1], gui));
            s.action(tag + "_play", GAME, 0.05F, (mc, log) -> mc.player.connection.sendCommand("blockclover kikka play arrival"));
            s.waitFor(tag + "_loading_or_scene", GAME, 0.1F, 65.0F, mc -> this.full("kikka.loading") || ClientKikka.active());
            s.action(tag + "_measure", GAME, 0.0F, (mc, log) -> {
               if (this.full("kikka.loading")) {
                  this.measure(s, mc, tag, size, List.of("kikka.loading"));
               } else {
                  log.log("note " + tag + ": the scene was ready before the label's 0.4 s delay; not measured");
               }

               if (first) {
                  this.record();
               }
            });
            s.capture(tag, GAME, 0.0F);
            s.action(tag + "_stop", GAME, 0.05F, (mc, log) -> mc.player.connection.sendCommand("blockclover kikka stop"));
            s.waitFor(tag + "_stopped", GAME, 0.1F, 10.0F, mc -> !ClientKikka.active() && this.gone("kikka.loading"));
            if (first) {
               s.action(tag + "_check_fade_out", GAME, 0.05F, (mc, log) -> {
                  if (this.samples.stream().anyMatch(q -> q.piece().equals("kikka.loading"))) {
                     this.ramp(s, "kikka_loading_fades_out", "kikka.loading", false, 0L);
                  } else {
                     log.log("note kikka_loading_fades_out: the label was not up when stopped");
                  }

                  this.recording = false;
               });
            }
         }
      }
   }

   private void sizes(ClientAudit.Script s, String label, String... pieces) {
      for (int[] win : WINDOWS) {
         String size = win[0] + "x" + win[1];

         for (int gui : win[0] == 1920 ? SCALES : new int[]{2}) {
            String tag = label + "_" + size + "_gui" + gui;
            s.action(tag + "_set", GAME, 0.05F, (mc, log) -> this.view(mc, win[0], win[1], gui));
            s.waitFor(tag + "_shown", GAME, 0.3F, 10.0F, mc -> fits(mc, win[0], win[1], gui) && Arrays.stream(pieces).allMatch(this::full));
            s.action(tag + "_measure", GAME, 0.05F, (mc, log) -> this.measure(s, mc, tag, size, List.of(pieces)));
            s.capture(tag, GAME, 0.05F);
         }
      }
   }

   private void measure(ClientAudit.Script s, Minecraft mc, String tag, String size, List<String> pieces) {
      Window w = mc.getWindow();
      CloverTexelFrame f = QuestHud.frame();
      int t = f.t();
      StringBuilder detail = new StringBuilder();
      boolean ok = true;
      List<int[]> drawn = new ArrayList<>();

      for (String piece : pieces) {
         CutsceneHudTexelScenario.Sample p = this.last.get(piece);
         if (p == null) {
            ok = false;
            detail.append(piece).append(" not drawn; ");
         } else {
            int[] rect = new int[]{p.x(), p.y(), p.w(), p.h()};
            int[] key = SIZE_ONLY.contains(piece) ? new int[]{p.w(), p.h(), piece.endsWith("prompt") ? p.x() : 0} : rect;
            String stage = tag.substring(0, tag.indexOf("_" + size));
            int[] firstKey = this.rects.putIfAbsent(stage + piece + size, key);
            boolean same = firstKey == null || Arrays.equals(firstKey, key);
            ok &= same && p.t() == t && t == CloverTexelFrame.texel(w);
            detail.append(piece)
               .append(' ')
               .append(Arrays.toString(rect))
               .append(same ? "" : " (was " + Arrays.toString(firstKey) + ")")
               .append(" t")
               .append(p.t())
               .append("; ");
            if (!piece.equals("ceremony.waypoint")) {
               drawn.add(rect);
            }
         }
      }

      boolean cutscene = ClientRevchiCutscene.active() || ClientOverlookCutscene.active();
      int trackerBottom = QuestHud.trackerBottom() * w.getGuiScale();
      if (trackerBottom > 0 && !cutscene) {
         drawn.add(new int[]{(f.cols() - 6 - 196) * t, 0, 196 * t, trackerBottom});
      }

      if (!CloverHudLayers.hidden() && !cutscene) {
         CloverHudLayers.Rect v = CloverHudLayers.vitalsRect();
         drawn.add(new int[]{v.x() * t, v.y() * t, v.w() * t, v.h() * t});
      }

      boolean clear = true;

      for (int i = 0; i < drawn.size(); i++) {
         for (int j = i + 1; j < drawn.size(); j++) {
            clear &= !overlap(drawn.get(i), drawn.get(j));
         }
      }

      HageQa.result(s, tag + "_fixed_texel", ok, detail + "tracker texel " + t + ", GUI scale " + w.getGuiScale());
      CutsceneHudTexelScenario.Sample caption = pieces.contains("ceremony.caption") ? this.last.get("ceremony.caption") : null;
      if (caption != null) {
         int hotbar = BaseBar.shown() ? (f.rows() - 6 - 55) * t : (w.getGuiScaledHeight() - 22) * w.getGuiScale();
         HageQa.result(
            s,
            tag + "_caption_over_hotbar",
            caption.y() + caption.h() <= hotbar,
            "caption bottom " + (caption.y() + caption.h()) + " px, hotbar top " + hotbar + " px"
         );
      }

      HageQa.result(s, tag + "_no_overlap", clear, drawn.stream().map(Arrays::toString).reduce((a, b) -> a + " " + b).orElse(""));
   }

   private static boolean overlap(int[] a, int[] b) {
      return a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + b[3] && b[1] < a[1] + a[3];
   }

   private void view(Minecraft mc, int w, int h, int gui) {
      GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h);
      mc.options.guiScale().set(gui);
      mc.resizeGui();
      this.last.clear();
   }

   private static boolean fits(Minecraft mc, int w, int h, int gui) {
      Window win = mc.getWindow();
      return win.getWidth() == w && win.getHeight() == h && win.getGuiScale() == Math.min(gui, Math.min(w / 320, h / 240));
   }

   private boolean full(String piece) {
      CutsceneHudTexelScenario.Sample p = this.last.get(piece);
      return p != null && p.alpha() >= 1.0 && Util.getMillis() - p.ms() < 100L;
   }

   private boolean gone(String piece) {
      CutsceneHudTexelScenario.Sample p = this.last.get(piece);
      return p == null || Util.getMillis() - p.ms() > 100L;
   }

   private void record() {
      this.samples.clear();
      this.recording = true;
   }

   private void ramp(ClientAudit.Script s, String name, String piece, boolean rising, long sinceMs) {
      this.ramp(s, name, this.samples.stream().filter(q -> q.piece().equals(piece) && q.ms() >= sinceMs).toList(), rising);
   }

   private void ramp(ClientAudit.Script s, String name, List<CutsceneHudTexelScenario.Sample> all, boolean rising) {
      int from = 0;
      int to = all.size() - 1;
      if (rising) {
         for (int i = 0; i < all.size(); i++) {
            if (all.get(i).alpha() >= 1.0) {
               to = i;
               break;
            }
         }
      } else {
         for (int ix = 0; ix < all.size(); ix++) {
            if (all.get(ix).alpha() >= 1.0) {
               from = ix;
            }
         }
      }

      List<CutsceneHudTexelScenario.Sample> run = all.isEmpty() ? all : all.subList(from, to + 1);
      double seconds = rising ? 0.22 : 0.4;
      StringBuilder trace = new StringBuilder();
      boolean ok = run.size() >= 4;
      long worstGap = 0L;
      double worstJump = 0.0;

      for (int ixx = 0; ixx < run.size(); ixx++) {
         CutsceneHudTexelScenario.Sample q = run.get(ixx);
         trace.append(String.format(Locale.ROOT, " %d:%.3f", q.ms() - run.get(0).ms(), q.alpha()));
         if (ixx != 0) {
            double d = q.alpha() - run.get(ixx - 1).alpha();
            long gap = q.ms() - run.get(ixx - 1).ms();
            worstGap = Math.max(worstGap, gap);
            double allowed = Math.min(0.1, (gap + 2L) / 1000.0) / seconds + 1.0E-6;
            worstJump = Math.max(worstJump, Math.abs(d) - allowed);
            ok &= rising ? d >= -1.0E-9 : d <= 1.0E-9;
            ok &= Math.abs(d) <= allowed;
         }
      }

      double edge = Math.min(0.1, 2L * worstGap / 1000.0) / seconds + 1.0E-6;
      if (!run.isEmpty()) {
         ok &= (rising ? run.get(0) : run.get(run.size() - 1)).alpha() <= edge;
      }

      double took = run.size() < 2 ? -1.0 : (run.get(run.size() - 1).ms() - run.get(0).ms()) / 1000.0;
      ok &= took >= seconds - 2L * worstGap / 1000.0 - 0.01 && (worstGap > 100L || took <= seconds + 0.02);
      HageQa.result(
         s,
         name,
         ok,
         String.format(
            Locale.ROOT,
            "%d frames, ramp %.3f s (expected %.2f), worst frame %d ms, over-rate %.4f;%s",
            run.size(),
            took,
            seconds,
            worstGap,
            Math.max(0.0, worstJump),
            trace
         )
      );
   }

   private record Sample(String piece, int x, int y, int w, int h, int t, double alpha, long ms) {
   }
}
