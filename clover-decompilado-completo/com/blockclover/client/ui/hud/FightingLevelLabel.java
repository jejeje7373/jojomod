package com.blockclover.client.ui.hud;

import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.registry.CloverAttachments;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

public final class FightingLevelLabel {
   private static final CloverUiTexture TEXTURE = new CloverUiTexture("party_fighting_level");
   private static final CloverTexelSurface.Text TYPE = CloverTexelSurface.Text.of("text").colour(16770212).shadow(3417110);
   private static int painted;
   private static int height;

   private FightingLevelLabel() {
   }

   public static int draw(GuiGraphicsExtractor graphics, Player player, int x, int y) {
      int level = (Integer)player.getData(CloverAttachments.FIGHTING_LEVEL);
      if (level <= 0) {
         return 0;
      } else {
         if (painted != level || TEXTURE.id() == null) {
            String label = Component.translatable("blockclover.party.fighting_level", new Object[]{level}).getString();
            CloverTexelSurface surface = new CloverTexelSurface(
               CloverTexelSurface.measure(label, TYPE) + 2, CloverTexelSurface.inkHeight(label, TYPE, true) + 2
            );
            surface.type(label, 0, 0, TYPE);
            TEXTURE.upload(surface);
            painted = level;
            height = surface.h;
         }

         TEXTURE.draw(graphics, x, y);
         return height;
      }
   }
}
