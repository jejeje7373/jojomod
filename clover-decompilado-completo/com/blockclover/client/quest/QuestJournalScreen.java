package com.blockclover.client.quest;

import com.blockclover.client.CloverPressGate;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.sound.StatSheetSounds;
import com.blockclover.quest.QuestView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public final class QuestJournalScreen extends Screen {
   private static final CloverUiTexture SHEET = new CloverUiTexture("quest_journal");
   private final CloverTexelSurface sheet = new CloverTexelSurface(840, 472);
   private List<StatSheetLayout.Region> regions = List.of();
   @Nullable
   private QuestBookPaint.Journal painted;
   private String paintedRest = "";
   @Nullable
   private FieldLessonUi paintedField;
   @Nullable
   private QuestView builtFrom;
   private List<QuestView.Entry> entries = List.of();
   private String tab = "main";
   @Nullable
   private String picked;
   private int scroll;
   private String detailQuest = "";
   private int detailPage = -1;
   @Nullable
   private String hover;
   private boolean dirty = true;

   public QuestJournalScreen() {
      super(Component.translatable("blockclover.questui.journal.title"));
      QuestView.TrackerView tracked = QuestClientModel.view().tracker();
      this.picked = trackedId(QuestClientModel.view());
      if (!QuestClientModel.view().waiting().isEmpty() && tracked != null && (tracked.kind() == null || "main".equals(tracked.kind()))) {
         this.picked = QuestClientModel.view().waiting().getFirst().id();
      }

      boolean suggested = QuestClientModel.view().guidedTraining() && QuestClientModel.view().waiting().stream().anyMatch(w -> w.id().equals(this.picked));
      if (!suggested && this.picked != null && tracked != null && this.picked.equals(tracked.quest())) {
         for (QuestView.Entry e : QuestClientModel.view().journal()) {
            if (e.quest().equals(this.picked)) {
               this.tab = tabOf(e.kind());
            }
         }
      }

      QuestClientModel.journalOpened();
   }

   public boolean isPauseScreen() {
      return false;
   }

   public String tab() {
      return this.tab;
   }

   public String waitInstruction() {
      return this.paintedRest;
   }

   public List<String> waitDetailLines() {
      if (this.painted != null && this.painted.detail() != null) {
         QuestBookPaint.Detail detail = this.painted.detail();
         return List.of(detail.title(), detail.summary(), detail.rewards(), QuestHud.say("journal." + detail.button()), detail.summaryHeading());
      } else {
         return List.of();
      }
   }

   public String displayedDestination() {
      return this.painted != null && this.painted.detail() != null ? this.painted.detail().hint() : "";
   }

   public int texel(int x, int y) {
      return this.sheet.get(x, y);
   }

   public String displayedObjective() {
      return this.painted != null && this.painted.detail() != null
         ? this.painted
            .detail()
            .steps()
            .stream()
            .filter(step -> step.state() == QuestBookPaint.StepState.CURRENT)
            .map(QuestBookPaint.Step::text)
            .findFirst()
            .orElse("")
         : "";
   }

   public List<String> displayedObjectiveKeys() {
      return this.painted != null && this.painted.detail() != null
         ? this.painted
            .detail()
            .steps()
            .stream()
            .filter(step -> step.state() == QuestBookPaint.StepState.CURRENT)
            .findFirst()
            .map(step -> step.instruction().keyNames())
            .orElse(List.of())
         : List.of();
   }

   public String displayedObjectiveCount() {
      return this.painted != null && this.painted.detail() != null
         ? this.painted
            .detail()
            .steps()
            .stream()
            .filter(step -> step.state() == QuestBookPaint.StepState.CURRENT && step.of() > 1)
            .map(step -> step.count() + "/" + step.of())
            .findFirst()
            .orElse("")
         : "";
   }

   @Nullable
   private static String trackedId(QuestView view) {
      QuestView.TrackerView tracker = view.tracker();
      if (tracker == null) {
         return null;
      } else if ("wait".equals(tracker.kind())) {
         return tracker.step();
      } else {
         return tracker.quest() == null && view.journalWait() != null ? "" : tracker.quest();
      }
   }

   private static String tabOf(String kind) {
      return kind.equals("main") ? "main" : (kind.equals("hidden") ? "hidden" : "side");
   }

   private static String join(String... parts) {
      StringBuilder out = new StringBuilder();

      for (String part : parts) {
         if (!part.isEmpty()) {
            out.append(out.isEmpty() ? "" : "  -  ").append(part);
         }
      }

      return out.toString();
   }

   private static String rewards(QuestView.Rewards r) {
      List<String> parts = new ArrayList<>();
      if (r.xp() > 0L) {
         parts.add(QuestHud.say("toast.xp", r.xp()));
      }

      if (!r.lootTier().isEmpty()) {
         parts.add(QuestHud.lootName(r.lootTier(), r.lootSlot()));
      }

      r.items().forEach(i -> parts.add(QuestHud.tr(i)));
      r.trust().forEach((npc, add) -> parts.add(QuestHud.say("reward.trust", QuestHud.tr(npc), add)));
      if (!r.pages().isEmpty()) {
         parts.add(QuestHud.say("reward.page", QuestHud.pages(r.pages())));
      }

      return join(parts.toArray(String[]::new));
   }

   private QuestBookPaint.Journal model(String rest) {
      QuestView view = QuestClientModel.view();
      String tracked = trackedId(view);
      this.entries = new ArrayList<>();
      QuestView.Entry main = null;
      if (this.tab.equals("main")) {
         if (view.journalWait() != null) {
            main = new QuestView.Entry(
               "",
               "main",
               "blockclover.questui.journal.main_story",
               view.journalWait().text(),
               null,
               null,
               view.month(),
               "active",
               0,
               List.of(),
               QuestView.Rewards.NONE
            );
         } else {
            main = view.journal().stream().filter(e -> e.kind().equals("main") && e.status().equals("active")).findFirst().orElse(null);
         }

         if (main != null) {
            this.entries.add(main);
         }
      }

      int firstSuggestion = this.entries.size();
      if (this.tab.equals("main")) {
         for (QuestView.WaitView w : view.waiting()) {
            this.entries
               .add(
                  view.journal()
                     .stream()
                     .filter(e -> e.quest().equals(w.id()))
                     .findFirst()
                     .orElseGet(
                        () -> new QuestView.Entry(w.id(), w.kind(), w.title(), w.text(), w.place(), null, null, "active", 0, List.of(), QuestView.Rewards.NONE)
                     )
               );
         }
      }

      for (QuestView.Entry e : view.journal()) {
         if (e != main && tabOf(e.kind()).equals(this.tab) && !e.status().equals("lapsed")) {
            this.entries.add(e);
         }
      }

      int selected = -1;

      for (int i = 0; i < this.entries.size(); i++) {
         if (this.entries.get(i).quest().equals(this.picked)) {
            selected = i;
         }
      }

      if (selected < 0 && !this.entries.isEmpty()) {
         selected = 0;
         this.picked = this.entries.get(0).quest();
      }

      List<String> restLines = QuestBookPaint.restLines(rest);
      int visible = QuestBookPaint.visibleRows(restLines);
      this.scroll = Math.max(0, Math.min(this.scroll, this.entries.size() - visible));
      if (selected >= 0) {
         this.scroll = Math.max(Math.min(this.scroll, selected), selected - visible + 1);
      }

      List<QuestBookPaint.Row> rows = new ArrayList<>(this.entries.size());

      for (QuestView.Entry ex : this.entries) {
         boolean done = ex.status().equals("done");
         int ideaIndex = rows.size() - firstSuggestion;
         boolean idea = this.tab.equals("main") && ideaIndex >= 0 && ideaIndex < view.waiting().size();
         String subtitle;
         String badge;
         if (ex.quest().isEmpty()) {
            subtitle = QuestHud.tr(view.journalWait().place());
            badge = "";
         } else if (idea) {
            subtitle = QuestHud.waitDestination(view.waiting().get(ideaIndex));
            badge = ex.kind().equals("wait") ? "" : QuestHud.say("kind." + ex.kind());
         } else {
            subtitle = join(
               Set.of("event", "errand").contains(ex.kind()) ? QuestHud.say("kind." + ex.kind()) : "",
               ex.kind().equals("errand") ? "" : QuestHud.tr(ex.month()),
               QuestHud.tr(ex.giver())
            );
            badge = done ? QuestHud.say("journal.done") : QuestHud.say("journal.step", ex.steps().size());
         }

         rows.add(new QuestBookPaint.Row(QuestHud.tr(ex.title()), subtitle, ex.status(), badge, ex.quest().equals(tracked)));
      }

      QuestBookPaint.Detail detail = null;
      if (selected >= 0) {
         QuestView.Entry ex = this.entries.get(selected);
         List<QuestBookPaint.Step> steps = new ArrayList<>(ex.steps().size());
         String summary = QuestHud.tr(ex.summary());
         String hint = ex.status().equals("active") ? QuestHud.tr(ex.hint()) : "";
         if (ex.quest().isEmpty()) {
            QuestView.TrackerView guide = view.journalWait();
            summary = rest.isEmpty() ? QuestHud.tr(guide.text()) : QuestHud.say("journal.orphanage_bunk");
            if (rest.isEmpty() && guide.hint() != null) {
               hint = guide.hintArg() != 0 ? QuestHud.tr(guide.hint(), guide.hintArg()) : QuestHud.tr(guide.hint());
            }
         }

         boolean reachedCurrent = false;

         for (QuestView.StepView s : ex.steps()) {
            if (rest.isEmpty() || view.mainRest() == null || !ex.quest().equals(view.mainRest().quest()) || s.done()) {
               QuestBookPaint.StepState state = s.done()
                  ? QuestBookPaint.StepState.COMPLETED
                  : (reachedCurrent ? QuestBookPaint.StepState.UPCOMING : QuestBookPaint.StepState.CURRENT);
               reachedCurrent |= !s.done();
               String text = QuestHud.template(s.text());
               FieldLessonUi field = state != QuestBookPaint.StepState.CURRENT ? null : FieldLessonUi.current(s.text(), this.minecraft.player);
               if (field != null) {
                  text = QuestHud.template("blockclover.prelude.q.jun_grow.field.at", QuestHud.tr(field.destination()), field.instruction());
                  hint = QuestInstruction.resolve(field.hint()).text();
               }

               if (s.tally() != null) {
                  text = text + "  " + QuestHud.tally(s.tally());
               }

               steps.add(new QuestBookPaint.Step(text, s.count(), s.of(), state));
            }
         }

         boolean open = ex.status().equals("active");
         boolean stockUp = ex.quest().startsWith("row:");
         String heading = stockUp ? "journal.optional_activity" : (ex.quest().isEmpty() && !rest.isEmpty() ? "journal.where" : "journal.goal");
         if (!this.detailQuest.equals(ex.quest())) {
            this.detailQuest = ex.quest();
            this.detailPage = -1;
         }

         int perPage = ex.quest().startsWith("journey/") ? 5 : Math.max(1, steps.size());
         int pages = Math.max(1, (steps.size() + perPage - 1) / perPage);
         int page = this.detailPage < 0 ? pages - 1 : Math.min(this.detailPage, pages - 1);
         detail = new QuestBookPaint.Detail(
            QuestHud.tr(ex.title()),
            join(
               QuestHud.say("kind." + ex.kind()),
               QuestHud.tr(ex.month()),
               ex.giver() == null ? "" : QuestHud.say("journal.from", QuestHud.tr(ex.giver())),
               ex.suggestedLevel() > 0 ? QuestHud.say("journal.level", ex.suggestedLevel()) : ""
            ),
            QuestHud.say(heading),
            summary,
            steps.subList(page * perPage, Math.min(steps.size(), (page + 1) * perPage)),
            hint,
            rewards(ex.rewards()),
            !open
               ? (RoadTrinketScreen.savedPiece(this.minecraft, ex.quest()) == null ? "" : "receipt")
               : (stockUp ? (ex.quest().equals(tracked) ? "clear_marker" : "mark_field") : (ex.quest().equals(tracked) ? "untrack" : "track")),
            open && ex.kind().equals("errand") && ex.steps().size() > 1,
            page,
            pages
         );
      }

      int period = Math.max(0, List.of("morning", "afternoon", "evening", "night").indexOf(view.periodId()));
      return new QuestBookPaint.Journal(
         this.tab,
         restLines,
         rows,
         selected,
         this.scroll,
         this.hover,
         detail,
         QuestHud.tr(view.month()),
         view.monthIndex(),
         Math.max(8, view.monthIndex() + 1),
         QuestHud.say("journal.day", view.day()),
         period,
         String.join(", ", view.items().stream().map(x$0 -> QuestHud.tr(x$0)).toList()),
         QuestHud.JOURNAL.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT)
      );
   }

   private int originX(CloverTexelFrame f) {
      return f.centreX(840);
   }

   private int originY(CloverTexelFrame f) {
      return f.centreY(472);
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
      if (this.minecraft.player == null) {
         this.onClose();
      } else {
         QuestView view = QuestClientModel.view();
         String rest = this.tab.equals("main") && view.mainRest() != null ? QuestHud.restInstruction(view.mainRest(), this.minecraft.player) : "";
         FieldLessonUi field = "prelude/jun_grow".equals(this.picked)
            ? FieldLessonUi.current("blockclover.prelude.q.jun_grow.s3", this.minecraft.player)
            : null;
         if (this.dirty || view != this.builtFrom || !rest.equals(this.paintedRest) || !Objects.equals(field, this.paintedField) || SHEET.id() == null) {
            QuestBookPaint.Journal m = this.model(rest);
            if (!m.equals(this.painted) || SHEET.id() == null) {
               this.regions = QuestBookPaint.journal(this.sheet, m, QuestHud::say);
               SHEET.upload(this.sheet);
               this.painted = m;
            }

            this.builtFrom = view;
            this.paintedRest = rest;
            this.paintedField = field;
            this.dirty = false;
         }

         CloverTexelFrame f = CloverTexelFrame.menu(this.minecraft.getWindow());
         f.push(g.pose(), this.originX(f), this.originY(f));
         SHEET.draw(g, 0, 0);
         g.pose().popMatrix();
      }
   }

   private void setTab(String next) {
      if (!next.equals(this.tab)) {
         this.tab = next;
         this.picked = null;
         this.scroll = 0;
      }

      this.dirty = true;
   }

   private void pick(int by) {
      if (!this.entries.isEmpty()) {
         int at = 0;

         for (int i = 0; i < this.entries.size(); i++) {
            if (this.entries.get(i).quest().equals(this.picked)) {
               at = i;
            }
         }

         this.picked = this.entries.get(Math.max(0, Math.min(this.entries.size() - 1, at + by))).quest();
         this.dirty = true;
      }
   }

   private void toggleTrack() {
      QuestBookPaint.Journal m = this.painted;
      if (m != null && m.detail() != null && this.picked != null) {
         if (!m.detail().button().equals("track") && !m.detail().button().equals("mark_field")) {
            if (m.detail().button().equals("clear_marker")) {
               QuestClientModel.track("");
            } else if (m.detail().button().equals("untrack")) {
               QuestClientModel.untrack();
            } else if (m.detail().button().equals("receipt")) {
               RoadTrinketScreen.replay(this.minecraft, this.picked, this);
            }
         } else {
            boolean detour = this.tab.equals("main") && this.builtFrom != null && this.builtFrom.waiting().stream().anyMatch(w -> w.id().equals(this.picked));
            QuestClientModel.track(detour ? "wait:" + this.picked : this.picked);
         }
      }
   }

   private void abandon() {
      if (this.painted != null && this.painted.detail() != null && this.painted.detail().abandon() && this.picked != null) {
         QuestClientModel.abandon(this.picked);
      }
   }

   @Nullable
   private String at(double mouseX, double mouseY) {
      CloverTexelFrame f = CloverTexelFrame.menu(this.minecraft.getWindow());
      return QuestBookPaint.hit(this.regions, f.mouseTexel(mouseX, this.originX(f)), f.mouseTexel(mouseY, this.originY(f)));
   }

   public void mouseMoved(double mouseX, double mouseY) {
      String now = this.at(mouseX, mouseY);
      if (!Objects.equals(now, this.hover)) {
         StatSheetSounds.hover(this.hover, now);
         this.hover = now;
         this.dirty = true;
      }
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      String id = event.button() == 0 ? this.at(event.x(), event.y()) : null;
      if (id == null) {
         return false;
      } else {
         if (id.startsWith("tab.")) {
            this.setTab(id.substring(4));
         } else if (id.startsWith("row.")) {
            int index = Integer.parseInt(id.substring(4));
            if (index < this.entries.size()) {
               this.picked = this.entries.get(index).quest();
               this.dirty = true;
            }
         } else if (id.equals("track")) {
            this.toggleTrack();
         } else if (id.equals("abandon")) {
            this.abandon();
         } else if ((id.equals("older_steps") || id.equals("newer_steps")) && this.painted != null && this.painted.detail() != null) {
            this.detailPage = this.painted.detail().stepPage() + (id.equals("older_steps") ? -1 : 1);
            this.dirty = true;
         }

         return true;
      }
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
      this.pick(scrollY > 0.0 ? -1 : 1);
      return true;
   }

   public boolean keyPressed(KeyEvent event) {
      int key = event.key();
      if (QuestHud.JOURNAL.matches(event) && !event.isEscape()) {
         if (CloverPressGate.pressed(QuestHud.JOURNAL, event)) {
            this.onClose();
         }
      } else if (event.isEscape()) {
         this.onClose();
      } else if (key == 258) {
         int i = List.of(QuestBookPaint.TABS).indexOf(this.tab) + (event.hasShiftDown() ? 2 : 1);
         this.setTab(QuestBookPaint.TABS[i % 3]);
      } else if (key >= 49 && key <= 51) {
         this.setTab(QuestBookPaint.TABS[key - 49]);
      } else if (key == 265 || key == 87) {
         this.pick(-1);
      } else if (key == 264 || key == 83) {
         this.pick(1);
      } else if (key != 257 && key != 335) {
         if (key != 261) {
            return false;
         }

         this.abandon();
      } else {
         this.toggleTrack();
      }

      return true;
   }
}
