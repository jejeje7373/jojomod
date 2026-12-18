package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId;
import net.minecraft.client.gui.components.toasts.TutorialToast.Icons;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.network.chat.Component;

public final class VanillaTutorialsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final SystemToastId PROBE = new SystemToastId();

   @Override
   public String description() {
      return "Vanilla tutorial step and tutorial toasts are off; other toasts still show";
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.check("finished_on_entry", GAME, 1.0F, mc -> mc.options.tutorialStep == TutorialSteps.NONE);
      script.action("old_profile_at_movement", GAME, 1.2F, (mc, s) -> {
         mc.options.tutorialStep = TutorialSteps.MOVEMENT;
         mc.options.save();
      });
      script.action("relog_out", GAME, 0.3F, (mc, s) -> mc.disconnectFromWorld(Component.empty()));
      script.waitFor("title", ClientAudit.AnyScreen.class, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      script.action(
         "relog_in",
         ClientAudit.AnyScreen.class,
         2.0F,
         (mc, s) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      script.waitFor("back_in", GAME, 0.5F, 120.0F, mc -> mc.player != null && mc.level != null);
      script.check("finished_after_relog", GAME, 1.0F, mc -> mc.options.tutorialStep == TutorialSteps.NONE);
      script.action("add_toasts", GAME, 0.2F, (mc, s) -> {
         mc.gui.toastManager().addToast(new TutorialToast(mc.font, Icons.MOVEMENT_KEYS, Component.literal("Move"), Component.literal("QA"), false));
         SystemToast.add(mc.gui.toastManager(), PROBE, Component.literal("QA system toast"), null);
      });
      script.check("tutorial_toast_hidden", GAME, 0.3F, mc -> mc.gui.toastManager().getToast(TutorialToast.class, Toast.NO_TOKEN) == null);
      script.check("system_toast_kept", GAME, 0.0F, mc -> mc.gui.toastManager().getToast(SystemToast.class, PROBE) != null);
      script.capture("toasts", GAME, 0.5F);
      script.done(GAME, 0.5F);
   }
}
