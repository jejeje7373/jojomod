package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public final class ReccaYardTalkScenario implements ClientQaScenario {
   private static final String QUEST = "prelude/may_mark";
   private static final String KEY = "blockclover.prelude.dlg.may_nash.";
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private ResourceKey<Level> originalLevel;
   private Vec3 originalPosition;
   private GameType originalMode;
   private CameraType originalCamera;
   private PlayerStats originalStats;
   private String originalStory;
   private float yaw;
   private float pitch;

   @Override
   public String description() {
      return "Recca's line in Nash's yard talk shows her name plate and portrait";
   }

   @Override
   public long timeoutSeconds() {
      return 150L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.command("morning_in_hage", ClientAudit.InGame.class, 0.0F, "execute in blockclover:hage run time set day");
      s.action("stage_may_mark_talk_at_the_yard", ANY, 0.0F, (mc, log) -> {
         this.originalCamera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            this.originalLevel = p.level().dimension();
            this.originalPosition = p.position();
            this.originalMode = p.gameMode.getGameModeForPlayer();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.originalStats = CloverStats.stats(p);
            this.originalStory = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            p.setGameMode(GameType.SURVIVAL);
            p.teleportTo(HageQa.hage(p), 116.5, 73.0, 47.5, Set.of(), -90.0F, 0.0F, true);
            QuestQa.reset(p);
            CloverStats.setRace(p, "human", "commoner");
            CloverStats.setLevel(p, 6);
            HageQa.result(log, "may_mark_started", QuestQa.start(p, "prelude/may_mark"), "prelude/may_mark");
            return null;
         });
         QuestClientModel.track("prelude/may_mark");
      });
      s.waitFor("yard_loaded", ANY, 0.0F, 30.0F, HageQa.settled(116.5, 47.5, 1));
      s.waitFor("nash_and_recca_in_the_yard", ANY, 0.0F, 10.0F, mc -> person(mc, "nash") != null && person(mc, "recca") != null);
      int[] aim = new int[]{0};
      s.waitFor("aim_at_nash", ANY, 0.0F, 10.0F, mc -> {
         CloverPerson nash = person(mc, "nash");
         ShoulderAimScenario.aimAt(mc, nash.getEyePosition().add(0.0, -0.35, 0.0), aim);
         return mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == nash;
      });
      s.action("use_key_on_nash", ANY, 0.0F, (mc, log) -> KeyMapping.click(mc.options.keyUse.getKey()));
      line(s, "n1", "nash");
      s.action("next_line", ANY, 0.0F, (mc, log) -> QuestClientModel.reply(QuestClientModel.dialogue().replies().getFirst().index()));
      line(s, "n2", "recca");
      s.action(
         "restore_player",
         ANY,
         0.0F,
         (mc, log) -> {
            QuestClientModel.closeDialogue();
            mc.options.setCameraType(this.originalCamera);
            HageQa.onServer(
               mc,
               p -> {
                  p.teleportTo(
                     Objects.requireNonNull(p.level().getServer().getLevel(this.originalLevel)),
                     this.originalPosition.x,
                     this.originalPosition.y,
                     this.originalPosition.z,
                     Set.of(),
                     this.yaw,
                     this.pitch,
                     true
                  );
                  QuestQa.load(p, this.originalStory);
                  CloverStats.set(p, this.originalStats);
                  p.setGameMode(this.originalMode);
                  return null;
               }
            );
         }
      );
      s.done(ANY, 0.2F);
   }

   private static void line(ClientAudit.Script s, String node, String speaker) {
      s.waitFor(speaker + "_line_" + node, ANY, 0.0F, 6.0F, mc -> {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         return box != null && box.text().equals("blockclover.prelude.dlg.may_nash." + node) && box.speaker().equals(speaker);
      });
      s.action("write_out_" + node, ANY, 0.0F, (mc, log) -> QuestUiQa.skipReveal());
      s.check(speaker + "_portrait_and_name_" + node, ANY, 0.6F, mc -> {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         return box != null && box.speaker().equals(speaker) && !box.speakerName().isEmpty() && QuestUiQa.portraitShown();
      });
      s.capture(speaker + "_line_" + node, ANY, 0.1F);
   }

   private static CloverPerson person(Minecraft mc, String npc) {
      if (mc.level == null) {
         return null;
      } else {
         for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof CloverPerson p
               && p.npcId().equals(npc)
               && !p.faded()
               && !p.isInvisible()
               && !p.isRemoved()
               && p.distanceTo(mc.player) < 16.0F) {
               return p;
            }
         }

         return null;
      }
   }
}
