package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.BattleModeRules;
import com.blockclover.client.ui.hud.CloverAntiMagicGauge;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.magic.CloverAntiMagicRules;
import com.blockclover.magic.CloverAntiMagicStrain;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.registry.CloverAttachments;
import com.mojang.blaze3d.platform.Window;
import java.util.function.LongFunction;
import java.util.function.Predicate;
import org.lwjgl.glfw.GLFW;

public final class StrainBarScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private UnrealSwordScenario.SavedPlayer saved;
   private CloverAntiMagicRules.Meter previous;
   private boolean hidden;
   private int width;
   private int height;
   private int scale;

   @Override
   public String description() {
      return "Strain gauge beside the battle bar at GUI 2 and 4, battle off and on, 0 / 75 / Burnout";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.action("equip_sword", GAME, 0.0F, (mc, log) -> {
         this.width = mc.getWindow().getScreenWidth();
         this.height = mc.getWindow().getScreenHeight();
         this.scale = (Integer)mc.options.guiScale().get();
         this.hidden = mc.gui.hud.isHidden();
         if (this.hidden) {
            mc.gui.hud.toggle();
         }

         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
         UnrealSwordScenario.equipAtQaSite(mc, value -> this.saved = value);
      });
      s.waitFor(
         "drawn",
         GAME,
         0.0F,
         15.0F,
         mc -> CloverUnrealSword.held(mc.player) && mc.player.onGround() && mc.getWindow().getWidth() == 1920 && mc.getWindow().getHeight() == 1080
      );
      s.action("keep_strain", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> this.previous = CloverAntiMagicStrain.state(p)));

      for (int gui : new int[]{2, 4}) {
         for (boolean battle : new boolean[]{false, true}) {
            String tag = "gui" + gui + (battle ? "_battle" : "_calm");
            s.action(tag + "_set", GAME, 0.0F, (mc, log) -> {
               mc.options.guiScale().set(gui);
               mc.resizeGui();
               if (BattleMode.on() != battle) {
                  ClientAudit.Script.tapKey(mc, BattleMode.KEY);
               }
            });
            s.waitFor(tag + "_mode", GAME, 0.0F, 4.0F, mc -> BattleMode.on() == battle && mc.getWindow().getGuiScale() == gui);
            this.shot(s, tag + "_0", now -> CloverAntiMagicRules.Meter.EMPTY, v -> v.heat() == 0 && !v.warning() && v.burnoutTenths() == 0);
            this.shot(s, tag + "_75", now -> new CloverAntiMagicRules.Meter(75.0, now, -1L), v -> v.heat() == 75 && v.warning());
            this.shot(s, tag + "_burnout", now -> new CloverAntiMagicRules.Meter(100.0, now, now + 120L), v -> v.heat() == 100 && v.burnoutTenths() > 0);
         }
      }

      s.action("restore_view", GAME, 0.0F, (mc, log) -> {
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         mc.options.guiScale().set(this.scale);
         mc.resizeGui();
         if (this.hidden != mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.width, this.height);
         HageQa.onServer(mc, p -> {
            if (CloverModeService.in(p, "asta_demon_slayer_sword")) {
               CloverModeService.keyToggle(p);
            }

            p.setData(CloverAttachments.ANTI_MAGIC_STRAIN, this.previous);
            return null;
         });
      });
      UnrealSwordScenario.restoreHand(s, () -> this.saved);
      s.done(GAME, 0.0F);
   }

   private void shot(ClientAudit.Script s, String tag, LongFunction<CloverAntiMagicRules.Meter> meter, Predicate<CloverAntiMagicGauge.View> shows) {
      s.action(tag + "_strain", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.ANTI_MAGIC_STRAIN, meter.apply(p.level().getGameTime()));
         return null;
      }));
      s.waitFor(tag + "_shown", GAME, 0.0F, 3.0F, mc -> CloverHudLayers.antiMagicGauge().visible() && shows.test(CloverHudLayers.antiMagicGauge()));
      s.check(
         tag + "_beside_bar",
         GAME,
         0.0F,
         mc -> {
            Window w = mc.getWindow();
            CloverTexelFrame f = CloverTexelFrame.of(w.getWidth(), w.getHeight(), w.getGuiScale());
            int[] at = CloverAntiMagicGauge.place(f.cols(), f.rows(), f.guiScale(), f.t(), false);
            int barRight = BattleModeRules.barX(f.cols()) + 305 + 53;
            int barY = BattleModeRules.barY(f.rows());
            s.log(
               tag
                  + " gauge texel "
                  + at[0]
                  + ","
                  + at[1]
                  + " (t "
                  + f.t()
                  + ", grid "
                  + f.cols()
                  + "x"
                  + f.rows()
                  + "), bar+dodge right "
                  + barRight
                  + ", bar top "
                  + barY
                  + ", view "
                  + CloverHudLayers.antiMagicGauge()
            );
            return at[0] > barRight && at[0] + 148 <= f.cols() - 6 && at[1] >= barY && at[1] + 30 <= f.rows() - 6;
         }
      );
      s.capture(tag, GAME, 0.1F);
   }
}
