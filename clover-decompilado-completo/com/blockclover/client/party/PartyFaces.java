package com.blockclover.client.party;

import com.blockclover.client.appearance.PlayerPortraitFaces;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class PartyFaces {
   private PartyFaces() {
   }

   static void clear() {
   }

   static void draw(GuiGraphicsExtractor g, UUID id, int x, int y, boolean dim) {
      PlayerPortraitFaces.draw(g, id, x + 1, y + 1, 16, dim);
   }
}
