package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.relic.RelicChoiceScreen;
import com.blockclover.client.ui.skilltree.SkillTreeBackend;
import com.blockclover.client.ui.skilltree.SkillTreeScreen;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.ObjectSelectionList.Entry;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.gui.modlist.ModListScreen;
import net.neoforged.neoforge.client.gui.widget.ModsButton;
import net.neoforged.neoforgespi.language.IModInfo;

public final class ModIdentityScenario implements ClientQaScenario {
   private static final String NAME = "Clover Kingdom: Rebirth";
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;

   @Override
   public String description() {
      return "Player-facing mod name in the E menu, music options and Mods list";
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("login_ready", ClientAudit.InLevel.class, 0.0F, 20.0F, mc -> {
         Screen screen = mc.gui.screen();
         if (screen instanceof RelicChoiceScreen || screen instanceof QuestMonthScreen) {
            screen.onClose();
         }

         return screen == null && mc.player.tickCount >= 30;
      });
      script.check("loaded_display_name", GAME, 0.0F, mc -> {
         IModInfo info = ((ModContainer)ModList.get().getModContainerById("blockclover").orElseThrow()).getModInfo();
         script.log(info.getModId() + " = " + info.getDisplayName());
         return "Clover Kingdom: Rebirth".equals(info.getDisplayName());
      });
      script.check("controls_category", GAME, 0.0F, mc -> "Clover Kingdom: Rebirth".equals(Component.translatable("key.category.blockclover.main").getString()));
      script.action("press_inventory_key", GAME, 0.0F, (mc, audit) -> ClientAudit.Script.tapKey(mc, mc.options.keyInventory));
      script.capture("identity_e_menu", SHEET, 0.6F);
      script.action("clear_pointer", SHEET, 0.0F, (mc, audit) -> mc.gui.screen().mouseMoved(-1.0, -1.0));
      silentHover(script, "tab.race");
      silentHover(script, "tab.inventory");
      silentHover(script, "tab.equipment");
      silentHover(script, "tab.status");
      silentHover(script, "stat.body");
      silentHover(script, "plus.body");
      script.action("equipment_tab", SHEET, 0.0F, (mc, audit) -> ((CloverStatSheetScreen)mc.gui.screen()).setTab("equipment"));
      silentHover(script, "gear.slot.bracelet");
      script.action("leave_slot", SHEET, 0.0F, (mc, audit) -> mc.gui.screen().mouseMoved(-1.0, -1.0));
      script.action("inventory_tab", SHEET, 0.0F, (mc, audit) -> ((CloverStatSheetScreen)mc.gui.screen()).setTab("inventory"));
      script.waitFor(
         "store_visible", SHEET, 0.0F, 5.0F, mc -> GrimoireBagScenario.has(mc, "store.grimoire_reroll") || GrimoireBagScenario.has(mc, "act.roll_grimoire")
      );
      script.check(
         "wallet_name",
         SHEET,
         0.0F,
         mc -> Component.translatable("blockclover.screen.stats.inv.store_title").getString().toUpperCase(Locale.ROOT).contains("MANA ESSENCE")
      );
      script.capture("identity_store", SHEET, 0.35F);
      script.key("close_sheet", SHEET, 0.0F, 256);
      script.action("open_skills", GAME, 0.2F, (mc, audit) -> {
         SkillTreeBackend.setFixture(new SkillTreeBackend.Fixture("magna", List.of("magna"), 6, Set.of(), Map.of(), false, true));
         SkillTreeScreen.openDirect("magna");
      });
      script.check("hover_skill_node", SkillTreeScreen.class, 0.45F, mc -> {
         SkillTreeScreen tree = (SkillTreeScreen)mc.gui.screen();
         tree.mouseMoved(-1.0, -1.0);
         double[] point = tree.regionGuiCentre("node.hot_stitch");
         if (point == null) {
            return false;
         } else {
            List<String> cues = hoverCues(script, mc, "node.hot_stitch", point[0], point[1]);
            return cues.size() == 1 && cues.getFirst().startsWith("blockclover:ui/hover_node_");
         }
      });
      script.action("close_skills", SkillTreeScreen.class, 0.0F, (mc, audit) -> {
         SkillTreeBackend.setFixture(null);
         mc.gui.screen().onClose();
      });
      script.action("music_options", GAME, 0.2F, (mc, audit) -> mc.gui.setScreen(new SoundOptionsScreen(null, mc.options)));
      script.action("show_music_slider", SoundOptionsScreen.class, 0.0F, (mc, audit) -> {
         OptionsList list = mc.gui.screen().children().stream().filter(OptionsList.class::isInstance).map(OptionsList.class::cast).findFirst().orElseThrow();
         list.setScrollAmount(list.maxScrollAmount());
      });
      script.check(
         "music_name",
         SoundOptionsScreen.class,
         0.0F,
         mc -> Component.translatable("blockclover.options.scene_music").getString().contains("Clover Kingdom: Rebirth")
      );
      script.capture("identity_music", SoundOptionsScreen.class, 0.45F);
      script.key("close_music", SoundOptionsScreen.class, 0.0F, 256);
      script.action("leave_qa_world", GAME, 0.2F, (mc, audit) -> mc.disconnectFromWorld(Component.empty()));
      script.waitFor("title_ready", TitleScreen.class, 0.0F, 30.0F, mc -> mc.gui.overlay() == null);
      script.capture("identity_title", TitleScreen.class, 0.6F);
      script.action(
         "open_mods",
         TitleScreen.class,
         0.0F,
         (mc, audit) -> mc.gui
            .screen()
            .children()
            .stream()
            .filter(ModsButton.class::isInstance)
            .map(ModsButton.class::cast)
            .findFirst()
            .orElseThrow()
            .onPress(new KeyEvent(257, 0, 0))
      );
      script.action(
         "find_mod",
         ModListScreen.class,
         0.0F,
         (mc, audit) -> mc.gui
            .screen()
            .children()
            .stream()
            .filter(EditBox.class::isInstance)
            .map(EditBox.class::cast)
            .findFirst()
            .orElseThrow()
            .setValue("Rebirth")
      );
      script.check("selected_mod_name", ModListScreen.class, 0.2F, mc -> {
         for (GuiEventListener child : mc.gui.screen().children()) {
            if (child instanceof ObjectSelectionList<?> list && list.getSelected() != null) {
               return ((Entry)list.getSelected()).getNarration().getString().contains("Clover Kingdom: Rebirth");
            }
         }

         return false;
      });
      script.capture("identity_mods", ModListScreen.class, 0.6F);
      script.key("close_mods", ModListScreen.class, 0.0F, 256);
      script.done(TitleScreen.class, 0.1F);
   }

   private static void silentHover(ClientAudit.Script script, String id) {
      script.waitFor(
         "painted_" + id, SHEET, 0.0F, 3.0F, mc -> ((CloverStatSheetScreen)mc.gui.screen()).paintedRegions().stream().anyMatch(r -> r.id().equals(id))
      );
      script.check("hover_" + id, SHEET, 0.18F, mc -> {
         CloverStatSheetScreen sheet = (CloverStatSheetScreen)mc.gui.screen();
         StatSheetLayout.Region region = sheet.paintedRegions().stream().filter(r -> r.id().equals(id)).findFirst().orElseThrow();
         int[] frame = sheet.drawn();
         double scale = mc.getWindow().getGuiScale();
         double x = (frame[0] + (region.x() + region.w() / 2.0) * frame[2]) / scale;
         double y = (frame[1] + (region.y() + region.h() / 2.0) * frame[2]) / scale;
         return hoverCues(script, mc, id, x, y).isEmpty() && id.equals(sheet.hovered());
      });
   }

   private static List<String> hoverCues(ClientAudit.Script script, Minecraft mc, String id, double x, double y) {
      ArrayList<String> cues = new ArrayList<>();
      SoundEventListener observer = (sound, event, range) -> {
         if (sound.getSource() == SoundSource.UI) {
            cues.add(sound.getIdentifier().toString());
            script.log(id + " " + sound.getIdentifier() + " pitch=" + sound.getPitch());
         }
      };
      mc.getSoundManager().addListener(observer);

      try {
         mc.gui.screen().mouseMoved(x, y);
      } finally {
         mc.getSoundManager().removeListener(observer);
      }

      return cues;
   }
}
