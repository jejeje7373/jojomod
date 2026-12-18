package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.quest.site.DrillProp;
import java.util.List;
import net.minecraft.client.Minecraft;

final class YardLuckFourthStrike {
   private final int form;
   private final boolean aimAtDisc;
   private boolean started;
   private boolean fourthInput;
   private int requestedStep;
   private long impact = -1L;

   private YardLuckFourthStrike(int form, boolean aimAtDisc) {
      this.form = form;
      this.aimAtDisc = aimAtDisc;
   }

   static void add(List<YardCastCase> rows, int form) {
      rows.add(new YardLuckFourthStrike(form, true).row());
   }

   static void glovesComparison(List<YardCastCase> rows) {
      add(rows, 1);
      rows.add(new YardLuckFourthStrike(1, false).row());
   }

   private YardCastCase row() {
      String id = this.form == 3 ? "both_m1_4" : (this.aimAtDisc ? "gloves_m1_4" : "gloves_m1_4_aim_above");
      YardCastCase row = new YardCastCase("luck", id, 1.1, 132, 0, this::input)
         .withSetup(mc -> YardCombatCases.equip(mc, this.form))
         .confirmedBy(() -> this.fourthInput && this.impact >= 0L);
      return this.aimAtDisc ? row.impactAt(() -> this.impact) : row.withoutCredit();
   }

   private void input(Minecraft mc, int tick) throws Exception {
      CloverLuckStatus state = CloverLuckStatus.of(mc.player);
      DrillProp plate = YardCastCase.target(mc);
      if (plate != null) {
         boolean full = this.form == 3;
         List<CloverLuckKit.ComboStep> sequence = full ? CloverLuckKit.DATA.combos().both() : CloverLuckKit.DATA.combos().gloves();
         boolean thirdStarted = this.started && state.meleeForm() == this.form && state.meleeStep() >= 2;
         if (!thirdStarted) {
            ShoulderAimScenario.aimAt(mc, mc.player.getEyePosition().add(-32.0, 0.0, 0.0), new int[1]);
         } else if (this.aimAtDisc) {
            YardCastCase.aim(mc, 0);
         } else {
            ShoulderAimScenario.aimAt(mc, plate.getBoundingBox().getCenter().add(0.0, 3.0, 0.0), new int[1]);
         }

         if (!this.started) {
            if (state.gloves() && state.boots() == full) {
               int lead = sequence.get(0).chain() + sequence.get(1).chain() + sequence.get(2).chain() + sequence.get(3).hit();
               long phase = Math.floorMod(mc.level.getGameTime() + lead + 2L, 64);
               if (tick >= 7 && phase >= 10L && phase <= 12L) {
                  YardCombatCases.clickAttack(mc);
                  this.started = true;
               }
            } else {
               if (tick == 15) {
                  YardCombatCases.equip(mc, this.form);
               }
            }
         } else if (state.meleeForm() == this.form && state.meleeStep() >= 0) {
            int step = state.meleeStep();
            if (step == 3) {
               this.impact = state.meleeStart() + sequence.get(3).hit();
            } else if (this.requestedStep <= step) {
               if (step == 2) {
                  long age = mc.level.getGameTime() - state.meleeStart();
                  if (age < (full ? 11 : 9)) {
                     return;
                  }

                  CloverShoulderAim.StrikeAim aim = CloverShoulderAim.strikeAim(mc.player);
                  if (aim.targetId() != (this.aimAtDisc ? plate.getId() : -1)) {
                     return;
                  }

                  this.fourthInput = true;
               }

               YardCombatCases.clickAttack(mc);
               this.requestedStep = step + 1;
            }
         }
      }
   }
}
