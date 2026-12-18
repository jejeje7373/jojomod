package com.blockclover.client.qa.scenario;

import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.farming.FarmSites;
import com.blockclover.network.FarmMotionPayload;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class ShoulderFarmScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private final FarmSites.Row row = FarmSites.row("f_s1", "tato");

   @Override
   public String description() {
      return "Shoulder camera: the farm row under the crosshair is prompted and F starts it";
   }

   @Override
   public void build(ClientAudit.Script script) {
      Vec3 work = this.row.work().get(1);
      Vec3 standing = work.add(0.0, 0.08, -2.45);
      int[] clear = new int[]{0};
      int[] streak = new int[]{0};
      script.waitFor("screens_closed", ClientAudit.AnyScreen.class, 0.5F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         clear[0] = mc.gui.screen() == null ? clear[0] + 1 : 0;
         return clear[0] >= 40;
      });
      script.action("stage", GAME, 0.2F, (mc, s) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.teleport(mc, standing.x, standing.y, standing.z, 0.0F, 30.0F, GameType.ADVENTURE);
      });
      script.waitFor("chunks", GAME, 0.2F, 85.0F, HageQa.settled(standing.x, standing.z, 2));
      script.waitFor("aimed", GAME, 0.2F, 8.0F, mc -> ShoulderAimScenario.aimAt(mc, work.add(0.0, 0.1, 0.0), streak));
      script.action("f", GAME, 0.6F, (mc, s) -> {
         FarmSites.Target target = ClientFarming.aim(mc.player);
         HageQa.result(s, "row_under_crosshair", target != null && target.row() == this.row, "target " + target);
         HageQa.result(s, "plain_look_misses", target != null && !target.equals(FarmSites.aim(mc.player)), "plain look " + FarmSites.aim(mc.player));
         KeyMapping.click(mc.options.keySwapOffhand.getKey());
      });
      script.waitFor("chore_started", GAME, 0.2F, 4.0F, mc -> ClientFarming.motion(mc.player.getId()) != null);
      script.action("chore_holds", GAME, 1.5F, (mc, s) -> {
         FarmMotionPayload motion = ClientFarming.motion(mc.player.getId());
         HageQa.result(s, "chore_holds", motion != null, "motion " + motion);
      });
      script.capture("farm_shoulder", GAME, 1.6F);
      script.command("back_home", GAME, 1.8F, "execute in minecraft:overworld run tp @a 0.5 -60 0.5");
      script.waitFor("home", GAME, 2.0F, 20.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      script.done(GAME, 0.5F);
   }
}
