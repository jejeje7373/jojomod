package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.squad.PlayerSquad;
import com.blockclover.squad.Squads;
import com.mojang.blaze3d.platform.Window;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

public final class SquadRobesScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String FREE = "commoner";
   private static final String UNIFORM = "asta_black_bulls";
   private PlayerSquad savedSquad = PlayerSquad.NONE;
   private CloverAppearance savedAppearance;

   @Override
   public long timeoutSeconds() {
      return 1500L;
   }

   @Override
   public String description() {
      return "Squad set by command syncs to the client, draws the robe over free outfits, toggles off/on";
   }

   @Override
   public void build(ClientAudit.Script s) {
      String variant = System.getProperty("blockclover.qa.variant", "off");
      boolean finalViews = variant.startsWith("final,");
      boolean compare = finalViews || "comparison".equals(variant);
      List<String> squads = finalViews ? Arrays.stream(variant.substring(6).split(",")).distinct().toList() : PlayerSquad.IDS;
      if (!squads.isEmpty() && PlayerSquad.IDS.containsAll(squads)) {
         this.run(s, compare ? "off_" : "", "solas".equals(variant), squads);
         if (compare) {
            new SquadRobeGallery("off_", false, squads).add(s, true);
            s.action("enable_staged_solas_pack", GAME, 0.0F, (mc, a) -> shaders(true));
            s.waitFor("iris_activated_solas", GAME, 0.8F, 120.0F, mc -> CharacterOutline.shaderPackInUse());
            this.run(s, "solas_", true, squads);
            new SquadRobeGallery("solas_", true, squads).add(s, true);
            s.action("restore_shader_settings", GAME, 0.0F, (mc, a) -> shaders(false));
         }

         s.done(GAME, 0.5F);
      } else {
         throw new IllegalArgumentException("Unknown squads " + squads);
      }
   }

   private static void shaders(boolean enabled) throws ReflectiveOperationException {
      Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
      Class<?> config = Class.forName("net.irisshaders.iris.api.v0.IrisApiConfig");
      Object instance = api.getMethod("getInstance").invoke(null);
      Object settings = api.getMethod("getConfig").invoke(instance);
      config.getMethod("setShadersEnabledAndApply", boolean.class).invoke(settings, enabled);
   }

   private void run(ClientAudit.Script s, String prefix, boolean shaders, List<String> squads) {
      s.action("save_outfit", GAME, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.savedAppearance = (CloverAppearance)p.getExistingDataOrNull(CloverAttachments.PLAYER_APPEARANCE);
         this.savedSquad = Squads.get(p);
         log.log("saved outfit " + (this.savedAppearance == null ? "(unset)" : this.savedAppearance.outfit()) + " and squad " + this.savedSquad);
         return null;
      }));
      s.command("clear_squad", GAME, 0.0F, "clover squad set @p none");
      s.command("free_outfit", GAME, 0.2F, "clover appearance outfit commoner @p");
      s.waitFor(
         "starts_without_squad",
         GAME,
         0.2F,
         5.0F,
         mc -> Squads.squad(mc.player).isEmpty() && robeIs(mc, "none") && ClientAppearances.effective(mc.player.getUUID()).outfit().equals("commoner")
      );
      s.command("robe_on", GAME, 0.0F, "clover squad robe @p on");
      s.command("join_black_bulls", GAME, 0.1F, "clover squad set @p black_bulls");
      s.waitFor("attachment_synced", GAME, 0.0F, 5.0F, mc -> Squads.squad(mc.player).equals("black_bulls") && Squads.showRobe(mc.player));
      s.waitFor("record_synced", GAME, 0.0F, 5.0F, mc -> ClientAppearances.squad(mc.player.getUUID()).squad().equals("black_bulls"));
      s.check("robe_drawn_over_free_outfit", GAME, 0.2F, mc -> robeIs(mc, "squad_black_bulls"));
      s.check(
         "server_agrees",
         GAME,
         0.0F,
         mc -> mc.getSingleplayerServer() != null
            && Squads.squad(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID())).equals("black_bulls")
      );
      s.action("open_sheet_with_E", GAME, 0.0F, (mc, log) -> ClientAudit.Script.tapKey(mc, mc.options.keyInventory));
      Class<CloverStatSheetScreen> sheet = CloverStatSheetScreen.class;
      Class<CustomizeScreen> edit = CustomizeScreen.class;
      s.waitFor(
         "edit_button_drawn", sheet, 0.0F, 10.0F, mc -> ((CloverStatSheetScreen)mc.gui.screen()).paintedRegions().stream().anyMatch(r -> r.id().equals("edit"))
      );
      s.action("click_edit", sheet, 0.0F, (mc, log) -> {
         CloverStatSheetScreen screen = (CloverStatSheetScreen)mc.gui.screen();
         StatSheetLayout.Region r = screen.paintedRegions().stream().filter(region -> region.id().equals("edit")).findFirst().orElseThrow();
         Window window = mc.getWindow();
         CloverTexelFrame f = CloverTexelFrame.menu(window);
         double x = (f.centreX(840) + (r.x() + r.w() / 2.0) * f.t()) / f.guiScale();
         double y = (f.centreY(472) + (r.y() + r.h() / 2.0) * f.t()) / f.guiScale();
         screen.mouseMoved(x, y);
         screen.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)), false);
      });
      s.waitFor("clothing_tab_drawn", edit, 0.0F, 10.0F, mc -> hasControl(mc, "tab.clothing"));
      s.action("click_clothing", edit, 0.0F, (mc, log) -> CustomizeScenario.click(mc, "tab.clothing"));
      s.waitFor("robe_button_drawn", edit, 0.0F, 10.0F, mc -> hasControl(mc, "squad_robe"));
      s.action("click_robe_off", edit, 0.0F, (mc, log) -> CustomizeScenario.click(mc, "squad_robe"));
      s.waitFor(
         "toggle_off_synced",
         edit,
         0.25F,
         8.0F,
         mc -> !Squads.showRobe(mc.player) && !ClientAppearances.squad(mc.player.getUUID()).showRobe() && robeIs(mc, "none")
      );
      s.waitFor("bare_preview_ready", edit, 0.25F, 22.0F, mc -> ((CustomizeScreen)mc.gui.screen()).drawn());
      s.capture(prefix + "customization_robe_off", edit, 0.35F);
      s.action("click_robe_on", edit, 0.0F, (mc, log) -> CustomizeScenario.click(mc, "squad_robe"));
      s.waitFor(
         "toggle_on_synced",
         edit,
         0.25F,
         8.0F,
         mc -> Squads.showRobe(mc.player) && ClientAppearances.squad(mc.player.getUUID()).showRobe() && robeIs(mc, "squad_black_bulls")
      );
      s.waitFor("robed_preview_ready", edit, 0.25F, 22.0F, mc -> ((CustomizeScreen)mc.gui.screen()).drawn());
      s.capture(prefix + "customization_robe_on", edit, 0.35F);
      s.key("return_to_sheet", edit, 0.0F, 256);
      s.key("close_sheet", sheet, 0.25F, 256);
      s.command("uniform_outfit", GAME, 0.2F, "clover appearance outfit asta_black_bulls @p");
      s.waitFor(
         "uniform_wears_no_robe",
         GAME,
         0.0F,
         5.0F,
         mc -> ClientAppearances.effective(mc.player.getUUID()).outfit().equals("asta_black_bulls") && robeIs(mc, "none")
      );
      s.command("crimson_lion", GAME, 0.2F, "clover squad set @p crimson_lion");
      s.command("free_again", GAME, 0.1F, "clover appearance outfit commoner @p");
      s.waitFor(
         "other_squad_robe",
         GAME,
         0.0F,
         5.0F,
         mc -> Squads.squad(mc.player).equals("crimson_lion")
            && ClientAppearances.effective(mc.player.getUUID()).outfit().equals("commoner")
            && robeIs(mc, "squad_crimson_lion")
      );
      s.command("leave_squad", GAME, 0.2F, "clover squad set @p none");
      s.waitFor("left_squad", GAME, 0.0F, 5.0F, mc -> Squads.squad(mc.player).isEmpty() && robeIs(mc, "none"));
      new SquadRobeGallery(prefix, shaders, squads).add(s, false);
      s.action("restore_squad", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         Squads.set(p, this.savedSquad.squad());
         Squads.setShowRobe(p, this.savedSquad.showRobe());
         if (this.savedAppearance == null) {
            CloverAppearances.reset(p);
         } else {
            CloverAppearances.set(p, this.savedAppearance);
         }

         return null;
      }));
   }

   private static boolean robeIs(Minecraft mc, String robe) {
      return robe.equals(ClientAppearances.effective(mc.player.getUUID()).get("squadRobe"));
   }

   private static boolean hasControl(Minecraft mc, String control) {
      return ((CustomizeScreen)mc.gui.screen()).view().regions().stream().anyMatch(r -> r.id().equals(control));
   }
}
