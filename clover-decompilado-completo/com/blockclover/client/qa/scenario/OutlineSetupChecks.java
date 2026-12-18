package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverCameraSetupScreen;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.electronwill.nightconfig.toml.TomlParser;
import java.io.BufferedReader;
import java.nio.file.Files;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;

final class OutlineSetupChecks {
   private OutlineSetupChecks() {
   }

   static void append(ClientAudit.Script s) {
      Class<?> game = ClientAudit.InGame.class;
      Class<?> setup = CloverCameraSetupScreen.class;
      boolean[] original = new boolean[]{true};
      long[] counters = new long[2];
      s.action("outline_setup_pause", game, 0.0F, (mc, log) -> {
         original[0] = CloverClientConfig.characterOutline();
         CloverClientConfig.saveCharacterOutline(true);
         ClientAudit.Script.tapKey(mc, 256);
      });
      s.action("outline_setup_open", PauseScreen.class, 0.2F, (mc, log) -> ShoulderFramingScenario.click(mc, "title"));
      s.action("outline_setup_disable", setup, 0.4F, (mc, log) -> {
         ShoulderFramingScenario.click(mc, "outline", Component.translatable("options.on"));
         CharacterRenderer.Stats stats = CharacterRenderer.stats();
         counters[0] = stats.outlinePasses();
         counters[1] = stats.batchedDepthDraws();
      });
      s.capture("camera_setup_outline_off", setup, 1.2F);
      s.check(
         "outline_setup_preview_stops_drawing",
         setup,
         1.4F,
         mc -> !CloverClientConfig.characterOutline()
            && CharacterRenderer.stats().outlinePasses() == counters[0]
            && CharacterRenderer.stats().batchedDepthDraws() == counters[1]
      );
      s.action("outline_setup_cancel", setup, 1.5F, (mc, log) -> ShoulderFramingScenario.click(mc, "cancel"));
      s.check("outline_setup_cancel_restores", PauseScreen.class, 0.1F, mc -> CloverClientConfig.characterOutline());
      s.action("outline_setup_reopen", PauseScreen.class, 0.2F, (mc, log) -> ShoulderFramingScenario.click(mc, "title"));
      s.capture("camera_setup_outline_on", setup, 0.5F);
      s.action("outline_setup_save", setup, 0.6F, (mc, log) -> {
         ShoulderFramingScenario.click(mc, "outline", Component.translatable("options.on"));
         ShoulderFramingScenario.click(mc, "save");
      });
      s.action("outline_setup_verify_file", PauseScreen.class, 0.2F, (mc, log) -> {
         try (BufferedReader reader = Files.newBufferedReader(mc.gameDirectory.toPath().resolve("config/blockclover-client.toml"))) {
            Boolean saved = (Boolean)new TomlParser().parse(reader).get("camera.characterOutline");
            if (!Boolean.FALSE.equals(saved) || CloverClientConfig.characterOutline()) {
               log.fail("Outline off did not persist");
            }
         } finally {
            CloverClientConfig.saveCharacterOutline(original[0]);
         }
      });
      s.key("outline_setup_resume", PauseScreen.class, 0.3F, 256);
   }
}
