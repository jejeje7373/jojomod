package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import net.neoforged.fml.ModList;

public final class SmokeScenario implements ClientQaScenario {
   @Override
   public String description() {
      return "Client boots with the mod, enters the QA world, captures one frame";
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.command("noon", ClientAudit.InGame.class, 1.0F, "time set noon");
      script.command("clear_weather", ClientAudit.InGame.class, 1.1F, "weather clear");
      script.check("mod_loaded", ClientAudit.InGame.class, 1.5F, mc -> ModList.get().isLoaded("blockclover"));
      script.check("player_alive", ClientAudit.InGame.class, 1.5F, mc -> mc.player != null && mc.player.isAlive());
      script.check("integrated_server", ClientAudit.InGame.class, 1.5F, mc -> mc.getSingleplayerServer() != null);
      script.capture("world", ClientAudit.InGame.class, 5.0F);
      script.done(ClientAudit.InGame.class, 5.5F);
   }
}
