package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.paint.StatSheetLayout;
import java.util.List;

final class SheetInputQa {
   private SheetInputQa() {
   }

   static void number(ClientAudit.Script script, String name, float at, String tab) {
      script.action(name, CloverStatSheetScreen.class, at, (mc, log) -> {
         CloverStatSheetScreen sheet = (CloverStatSheetScreen)mc.gui.screen();
         List<String> tabs = sheet.paintedRegions().stream().map(StatSheetLayout.Region::id).filter(id -> id.startsWith("tab.")).toList();
         int index = tabs.indexOf("tab." + tab);
         if (index < 0) {
            throw new IllegalStateException("Missing " + tab + " in " + tabs);
         } else {
            ClientAudit.Script.press(mc, 49 + index);
         }
      });
   }
}
