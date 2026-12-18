package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.quest.QuestJournalScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.StatTutorial;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

public final class QuestKeyHintsScenario implements ClientQaScenario {
   private static final String QUEST = "prelude/m4";
   private Key savedKey;
   private KeyModifier modifier;
   private String story;
   private int width;
   private int height;
   private int scale;
   private ResourceKey<Level> dimension;
   private Vec3 position;
   private float yaw;
   private float pitch;
   private GameType mode;
   private CloverPlayerGrimoire books;
   private UnlockMarks marks;
   private PlayerStats stats;
   private int tutorial;

   @Override
   public String description() {
      return "Rebound battle slot on the March tracker and J journal, in native ink at two scales";
   }

   @Override
   public void build(ClientAudit.Script s) {
      Class<ClientAudit.InGame> game = ClientAudit.InGame.class;
      s.waitFor("world", ClientAudit.AnyScreen.class, 0.0F, 45.0F, mc -> {
         if (mc.gui.screen() instanceof DeathScreen && mc.player != null) {
            mc.player.respawn();
         }

         return mc.player != null && mc.player.isAlive() && mc.gui.screen() == null;
      });
      s.action("stage_yard_task", game, 0.2F, (mc, log) -> {
         this.width = mc.getWindow().getScreenWidth();
         this.height = mc.getWindow().getScreenHeight();
         this.scale = (Integer)mc.options.guiScale().get();
         this.savedKey = BattleMode.SLOTS[0].getKey();
         this.modifier = BattleMode.SLOTS[0].getKeyModifier();
         HageQa.onServer(mc, p -> {
            this.dimension = p.level().dimension();
            this.position = p.position();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.mode = p.gameMode.getGameModeForPlayer();
            this.story = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.books = CloverPlayerGrimoire.of(p);
            this.marks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
            this.stats = CloverStats.stats(p);
            this.tutorial = StatTutorial.state(p);
            p.teleportTo(HageQa.hage(p), 116.5, 73.0, 47.5, Set.of(), -90.0F, 0.0F, true);
            p.setGameMode(GameType.SURVIVAL);
            QuestQa.reset(p);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("luck"));
            QuestQa.complete(p, "prelude/m6");
            QuestService.state(p).flags.put("grimoire.received", true);
            QuestService.state(p).flags.put("grimoire.book.luck", true);
            CloverStats.setLevel(p, 3);
            StatTutorial.reset(p, 2);
            CloverPages.refresh(p);
            QuestQa.start(p, "prelude/m4");

            for (int i = 0; i < 8; i++) {
               QuestData.Step step = QuestService.currentStep(p, "prelude/m4");
               if (step != null && "s2c".equals(step.id)) {
                  return true;
               }

               if (!QuestQa.step(p, "prelude/m4")) {
                  break;
               }
            }

            throw new IllegalStateException("Fixed practice was not reached");
         });
         QuestClientModel.track("prelude/m4");
      });
      s.waitFor(
         "quest_sync", game, 0.1F, 12.0F, mc -> QuestClientModel.view().tracker() != null && "prelude/m4".equals(QuestClientModel.view().tracker().quest())
      );
      examineBinding(s, "normal", 1920, 1080, 3, 75, "K");
      examineBinding(s, "small", 854, 480, 2, 86, "V");
      s.action(
         "restore",
         game,
         0.2F,
         (mc, log) -> {
            BattleMode.SLOTS[0].setKeyModifierAndCode(this.modifier, this.savedKey);
            KeyMapping.resetMapping();
            mc.options.guiScale().set(this.scale);
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.width, this.height);
            HageQa.onServer(
               mc,
               p -> {
                  QuestQa.load(p, this.story);
                  p.setGameMode(this.mode);
                  p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
                  p.setData(CloverAttachments.UNLOCK_MARKS, this.marks);
                  CloverStats.set(p, this.stats);
                  StatTutorial.reset(p, this.tutorial);
                  CloverPages.refresh(p);
                  return p.teleportTo(
                     p.level().getServer().getLevel(this.dimension), this.position.x, this.position.y, this.position.z, Set.of(), this.yaw, this.pitch, true
                  );
               }
            );
         }
      );
      s.done(game, 0.4F);
   }

   private static void examineBinding(ClientAudit.Script s, String tag, int width, int height, int guiScale, int code, String label) {
      Class<ClientAudit.InGame> game = ClientAudit.InGame.class;
      s.action(tag + "_bind_and_resize", game, 0.2F, (mc, log) -> {
         BattleMode.SLOTS[0].setKeyModifierAndCode(KeyModifier.NONE, Type.KEYSYM.getOrCreate(code));
         KeyMapping.resetMapping();
         mc.options.guiScale().set(guiScale);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), width, height);
      });
      s.waitFor(
         tag + "_tracker_key",
         game,
         0.3F,
         10.0F,
         mc -> mc.getWindow().getWidth() == width
            && mc.getWindow().getHeight() == height
            && QuestUiQa.trackerObjectiveKeys().stream().anyMatch(label::equalsIgnoreCase)
            && !mc.options.keyHotbarSlots[0].getKey().equals(BattleMode.SLOTS[0].getKey())
      );
      s.capture(tag + "_tracker", game, 0.6F);
      s.action(tag + "_open_journal", game, 0.8F, (mc, log) -> ClientAudit.Script.tapKey(mc, QuestHud.JOURNAL));

      for (int i = 0; i < 4; i++) {
         s.key(tag + "_first_" + i, QuestJournalScreen.class, 0.2F, 265);
      }

      s.waitFor(tag + "_journal_key", QuestJournalScreen.class, 0.35F, 8.0F, mc -> {
         QuestJournalScreen journal = (QuestJournalScreen)mc.gui.screen();
         if (journal.displayedObjectiveKeys().stream().anyMatch(label::equalsIgnoreCase)) {
            return true;
         } else {
            if (mc.player.tickCount % 6 == 0) {
               ClientAudit.Script.press(mc, 264);
            }

            return false;
         }
      });
      s.capture(tag + "_journal", QuestJournalScreen.class, 0.7F);
      s.key(tag + "_close", QuestJournalScreen.class, 0.9F, 256);
   }
}
