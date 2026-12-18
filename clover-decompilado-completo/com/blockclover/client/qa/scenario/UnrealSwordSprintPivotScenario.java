package com.blockclover.client.qa.scenario;

import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.magic.CloverUnrealSword;
import net.minecraft.client.CameraType;

public final class UnrealSwordSprintPivotScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private final SwordRenderProbe probe = new SwordRenderProbe();
   private UnrealSwordScenario.SavedPlayer previous;
   private CameraType camera;
   private boolean hidden;

   @Override
   public String description() {
      return "Six overlapping native greatsword sprint pivots and a near half-turn in combat stance";
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.probe.register();
      s.action("equip_grimoire", GAME, 0.25F, (mc, script) -> {
         this.camera = mc.options.getCameraType();
         this.hidden = mc.gui.hud.isHidden();
         if (!this.hidden) {
            mc.gui.hud.toggle();
         }

         mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
         UnrealSwordScenario.equipAtQaSite(mc, saved -> this.previous = saved);
      });
      s.waitFor(
         "grounded_drawn_combat_idle",
         GAME,
         0.0F,
         15.0F,
         mc -> mc.player.onGround()
            && CloverUnrealSword.held(mc.player)
            && CloverUnrealSword.combatStance(mc.player)
            && this.probe.last() != null
            && "idle_combat".equals(this.probe.last().clip())
      );
      s.action("sprint_at_clear_horizon", GAME, 0.0F, (mc, script) -> {
         mc.player.setXRot(-CloverClientConfig.cameraTilt() - 1);
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      s.waitFor(
         "holding_sprint_on_native_fast_loop",
         GAME,
         0.0F,
         5.0F,
         mc -> mc.player.isSprinting() && this.probe.last() != null && "run_fast_combat_loop".equals(this.probe.last().clip())
      );
      new SwordTurnResponseQa(this.probe).sprintReversals(s, "combat", "run_fast_combat", -1);
      s.action("release_controls_and_restore_view", GAME, 0.0F, (mc, script) -> {
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
         mc.options.setCameraType(this.camera);
         if (mc.gui.hud.isHidden() != this.hidden) {
            mc.gui.hud.toggle();
         }

         this.probe.close();
      });
      UnrealSwordScenario.restoreHand(s, () -> this.previous);
      s.done(GAME, 0.0F);
   }
}
