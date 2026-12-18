package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class HageMapUpdateScenario implements ClientQaScenario {
   @Override
   public String description() {
      return "Automatic map revision on a historical QA save copy";
   }

   @Override
   public void build(ClientAudit.Script script) {
      Path result = Path.of("audit", "map-update-result.json");
      script.waitFor("server_migrated_copy", ClientAudit.InGame.class, 0.0F, 200.0F, mc -> Files.isRegularFile(result));
      script.check("saved_copy_checks", ClientAudit.InGame.class, 0.0F, mc -> {
         try {
            return JsonParser.parseString(Files.readString(result)).getAsJsonObject().get("status").getAsString().equals("passed");
         } catch (IOException var3) {
            throw new IllegalStateException(var3);
         }
      });
      script.done(ClientAudit.InGame.class, 0.0F);
   }
}
