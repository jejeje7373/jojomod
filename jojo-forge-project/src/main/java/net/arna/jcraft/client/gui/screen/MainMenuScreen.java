package net.arna.jcraft.client.gui.screen;

import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.common.menu.MainMenu;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class MainMenuScreen extends AbstractContainerScreen<MainMenu> {
   protected StandEntity<?, ?> stand;

   public MainMenuScreen(MainMenu menu, Inventory playerInventory, Component title) {
      super(menu, playerInventory, title);
      this.stand = JUtils.getStand(playerInventory.player);
   }

   protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
      guiGraphics.blit(JCraft.id("textures/gui/menu_screen.png"), this.leftPos, this.topPos, 0, 0, this.imageWidth, this.imageHeight);
   }

   protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
      int row = 0;
      this.drawText(guiGraphics, this.title, row++, 0);
      if (this.stand != null && !StandTypeUtil.isNone(this.stand.getStandType())) {
         StandInfo info = this.stand.getStandData().getInfo();
         this.drawText(guiGraphics, info.getName(), row++, 0);
         String desc = String.format(
            "entity.%s.%s%s.info.desc", "jcraft", info.getName(), this.stand.getModeOrdinal() == 0 ? "" : Integer.toString(this.stand.getModeOrdinal())
         );
         this.drawText(guiGraphics, Component.translatable(desc), row++, 0);
         this.drawText(guiGraphics, Component.literal("PROS"), row++, 0);
         int pros = info.getProCount();
         String proFormatted = "entity.%s.%s.info.pro%d";

         for (int p = 1; p <= pros; p++) {
            Component pro = Component.literal("● ").append(Component.translatable(String.format("entity.%s.%s.info.pro%d", "jcraft", info.getNameKey(), p)));
            this.drawText(guiGraphics, pro, row++, 0);
         }

         this.drawText(guiGraphics, Component.literal("CONS"), row++, 0);
         int cons = info.getConCount();
         String conFormatted = "entity.%s.%s.info.con%d";

         for (int c = 1; c <= cons; c++) {
            Component pro = Component.literal("● ").append(Component.translatable(String.format("entity.%s.%s.info.con%d", "jcraft", info.getNameKey(), c)));
            this.drawText(guiGraphics, pro, row++, 0);
         }
      } else {
         this.drawText(guiGraphics, ((StandType)JStandTypeRegistry.NONE.get()).getData().getInfo().getName(), row++, 0);
      }
   }

   protected void drawText(GuiGraphics guiGraphics, Component text, int row, int col) {
      this.drawText(guiGraphics, text, row, col, 4210752);
   }

   protected void drawText(GuiGraphics guiGraphics, Component text, int row, int col, int color) {
      guiGraphics.drawString(this.font, text, this.titleLabelX + 10 * col, this.titleLabelY + 10 * row, color, false);
   }
}
