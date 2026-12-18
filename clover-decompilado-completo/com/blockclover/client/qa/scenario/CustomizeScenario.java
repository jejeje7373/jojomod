package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CharacterStyle;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.Customization;
import com.blockclover.client.appearance.AppearanceTextures;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.client.ui.customize.CustomizeView;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.raceroll.RaceRollScreen;
import com.blockclover.network.RaceRollActionPayload;
import com.blockclover.network.SetAppearancePayload;
import com.blockclover.stats.CloverRaceRoll;
import com.blockclover.stats.CloverStats;
import com.mojang.blaze3d.platform.Window;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

public final class CustomizeScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> SCREEN = CustomizeScreen.class;
   private static final Class<?> ROLL = RaceRollScreen.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final String WORLD = System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat");
   private static final CloverAppearance STARTING = Customization.get().startingLook();
   private static final List<String> FEATURED = List.of("noelle", "yami", "charlotte", "nacht", "magna", "luck", "mimosa", "nozel");
   private CloverAppearance made = STARTING;
   private int windowW;
   private int windowH;
   private final List<SoundInstance> heard = new ArrayList<>();
   private final Consumer<PlaySoundEvent> listen = e -> {
      if (e.getName().startsWith("ui/") || e.getName().startsWith("race_roll_")) {
         this.heard.add(e.getOriginalSound());
      }
   };

   @Override
   public void cleanup(Minecraft mc) {
      NeoForge.EVENT_BUS.unregister(this.listen);
   }

   private void checkSounds(ClientAudit.Script log, String tag, String... expected) {
      List<String> ids = this.heard.stream().map(s -> s.getIdentifier().getPath()).toList();
      boolean levels = this.heard
         .stream()
         .allMatch(s -> s.getVolume() > 0.0F && (s.getIdentifier().getPath().startsWith("race_roll_") || s.getVolume() <= 0.33F));
      HageQa.result(log, tag, levels && ids.equals(List.of(expected)), ids + " volumes " + this.heard.stream().map(SoundInstance::getVolume).toList());
      this.heard.clear();
   }

   private void checkRoll(ClientAudit.Script log, String result) {
      List<String> ids = this.heard.stream().map(s -> s.getIdentifier().getPath()).toList();
      boolean sequence = ids.size() >= 10
         && ids.getFirst().equals("race_roll_start")
         && ids.getLast().equals("race_roll_" + result)
         && ids.subList(1, ids.size() - 1).stream().allMatch(id -> id.equals("race_roll_tick") || id.equals("race_roll_edge"));
      HageQa.result(log, result + "_spin_and_reveal", sequence, ids.toString());
      this.heard.clear();
   }

   private void sweep(Minecraft mc) {
      CustomizeView view = screen(mc).view();
      CloverTexelFrame f = CloverTexelFrame.menu(mc.getWindow());

      for (StatSheetLayout.Region r : view.regions()) {
         double x = (f.centreX(view.sheetW()) + (r.x() + r.w() * 0.5) * f.t()) / f.guiScale();
         double y = (f.centreY(view.sheetH()) + (r.y() + r.h() * 0.5) * f.t()) / f.guiScale();
         screen(mc).mouseMoved(x, y);
         if (r.id().equals("pick.hairStyle." + FEATURED.getFirst())) {
            screen(mc).mouseScrolled(x, y, 0.0, -1.0);
            screen(mc).mouseScrolled(x, y, 0.0, 1.0);
         }
      }
   }

   @Override
   public String description() {
      return "Character screen: first join, forged requests refused, Confirm then the race roll, Edit, Cancel, death";
   }

   @Override
   public long timeoutSeconds() {
      return 360L;
   }

   private static ServerPlayer server(Minecraft mc) {
      return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
   }

   static boolean open(Minecraft mc) {
      return mc.player != null && mc.gui.screen() instanceof CustomizeScreen && mc.getSingleplayerServer() != null && server(mc) != null;
   }

   private static CustomizeScreen screen(Minecraft mc) {
      return (CustomizeScreen)mc.gui.screen();
   }

   private static boolean drawn(Minecraft mc) {
      return mc.gui.screen() instanceof CustomizeScreen screen && screen.drawn();
   }

   private static CloverAppearance stored(Minecraft mc) {
      return ClientAppearances.stored(mc.player.getUUID());
   }

   private static int stage(Minecraft mc) {
      return CloverRaceRoll.stage(server(mc));
   }

   private static void send(List<CloverAppearanceRules.Choice> picks) {
      ClientPacketDistributor.sendToServer(new SetAppearancePayload(picks), new CustomPacketPayload[0]);
   }

   private static List<CloverAppearanceRules.Choice> whole() {
      return Customization.get().modes().get("start").stream().map(id -> new CloverAppearanceRules.Choice(id, STARTING.get(id))).toList();
   }

   private static List<CloverAppearanceRules.Choice> whole(String field, String option) {
      return whole().stream().map(c -> c.field().equals(field) ? new CloverAppearanceRules.Choice(field, option) : c).toList();
   }

   private static void page(ClientAudit.Script script, String name, String tab) {
      script.action(name + "_tab", SCREEN, 0.2F, (mc, s) -> screen(mc).view().setTab(tab));
      script.waitFor(name + "_drawn", SCREEN, 0.4F, 30.0F, CustomizeScenario::drawn);
      script.capture(name, SCREEN, 1.5F);
   }

   private static List<String> hairOnPage(Minecraft mc) {
      return screen(mc).view().layers().getFirst().cells().stream().map(CustomizeView.Cell::option).toList();
   }

   private static void firstHairPage(Minecraft mc, ClientAudit.Script script, CloverAppearance expected) {
      List<String> shown = hairOnPage(mc);
      HageQa.result(script, "featured_hair_in_poll_order", shown.equals(FEATURED), shown.toString());
      HageQa.result(
         script, "off_page_style_still_worn", !shown.contains(expected.hairStyle()) && expected.equals(screen(mc).view().look()), expected.hairStyle()
      );
   }

   private static StatSheetLayout.Region region(CustomizeView view, String id) {
      return view.regions().stream().filter(r -> r.id().equals(id)).findFirst().orElseThrow(() -> new IllegalStateException(id));
   }

   static void click(Minecraft mc, String id) {
      CustomizeView view = screen(mc).view();
      StatSheetLayout.Region r = region(view, id);
      Window w = mc.getWindow();
      CloverTexelFrame f = CloverTexelFrame.menu(w);
      double x = (f.centreX(view.sheetW()) + (r.x() + r.w() * 0.5) * f.t()) / f.guiScale();
      double y = (f.centreY(view.sheetH()) + (r.y() + r.h() * 0.5) * f.t()) / f.guiScale();
      screen(mc).mouseMoved(x, y);
      MouseButtonEvent event = new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0));
      screen(mc).mouseClicked(event, false);
   }

   private static void pad(Minecraft mc, int button) {
      CustomizeScreen picker = screen(mc);
      picker.gamepadButtons(1 << button);
      picker.gamepadButtons(0);
   }

   private void featuredPageAndFooter(ClientAudit.Script script) {
      script.waitFor("first_page_ready", SCREEN, 0.4F, 30.0F, CustomizeScenario::drawn);
      script.check("first_page_has_authored_hair_colours", SCREEN, 0.0F, mc -> {
         CustomizeView view = screen(mc).view();
         CharacterStyle style = AppearanceTextures.loadedStyle(AppearanceCatalog.get().defaultVariant());
         if (style == null) {
            return false;
         } else {
            for (String colour : Customization.get().fields().get("hairColor").options()) {
               StatSheetLayout.Region r = region(view, "pick.hairColor." + colour);
               List<String> ramp = style.channels().get("hair").get(colour);
               int highlight = Integer.parseInt(ramp.get((int)Math.round(0.12 * (ramp.size() - 1))).substring(1), 16);
               if (view.sheet().get(r.x() + r.w() / 2, r.y() + 3) != highlight) {
                  return false;
               }
            }

            return true;
         }
      });
      script.action("start_shows_eight_without_changing_hair", SCREEN, 0.0F, (mc, s) -> firstHairPage(mc, s, STARTING));
      script.action("listen_and_browse", SCREEN, 0.0F, (mc, s) -> {
         NeoForge.EVENT_BUS.addListener(PlaySoundEvent.class, this.listen);
         this.sweep(mc);
      });
      script.capture("customize_start_hair", SCREEN, 0.4F);
      script.action("narrow_window", SCREEN, 0.5F, (mc, s) -> {
         Window w = mc.getWindow();
         this.windowW = w.getScreenWidth();
         this.windowH = w.getScreenHeight();
         GLFW.glfwSetWindowSize(w.handle(), 640, 360);
      });
      script.waitFor(
         "compact_page_fits",
         SCREEN,
         0.6F,
         10.0F,
         mc -> mc.getWindow().getWidth() == 640
            && mc.getWindow().getHeight() == 360
            && screen(mc).view().sheetW() <= 640
            && screen(mc).view().sheetH() <= 360
            && drawn(mc)
      );
      script.action(
         "check_compact_controls",
         SCREEN,
         0.4F,
         (mc, s) -> {
            CustomizeView view = screen(mc).view();
            StatSheetLayout.Region confirm = region(view, "confirm");
            StatSheetLayout.Region random = region(view, "random");
            HageQa.result(
               s,
               "confirm_lower_right_random_separate",
               confirm.x() > view.sheetW() / 2 && confirm.y() > view.sheetH() * 3 / 4 && random.x() + random.w() < confirm.x(),
               random + ", " + confirm
            );

            for (StatSheetLayout.Region r : view.regions()) {
               if (r.x() < 0 || r.y() < 0 || r.x() + r.w() > view.sheetW() || r.y() + r.h() > view.sheetH()) {
                  s.fail("compact control clipped: " + r);
               }
            }

            firstHairPage(mc, s, STARTING);
            screen(mc).keyPressed(new KeyEvent(258, 0, 1));
            HageQa.result(
               s,
               "keyboard_focuses_confirm_without_changing_look",
               "confirm".equals(view.focusedControl()) && STARTING.equals(view.look()),
               String.valueOf(view.focusedControl())
            );
         }
      );
      script.capture("customize_confirm_narrow", SCREEN, 0.8F);
      script.action("gamepad_random", SCREEN, 1.0F, (mc, s) -> {
         pad(mc, 14);
         HageQa.result(s, "pad_reaches_random", "random".equals(screen(mc).view().focusedControl()), String.valueOf(screen(mc).view().focusedControl()));
         this.checkSounds(s, "hover_wheel_tab_pad_silent");
         if ("random".equals(screen(mc).view().focusedControl())) {
            pad(mc, 0);
         }
      });
      script.check(
         "random_changes_only_the_draft", SCREEN, 1.2F, mc -> !STARTING.equals(screen(mc).view().look()) && STARTING.equals(stored(mc)) && stage(mc) == -1
      );
      script.action("restore_starting_look_and_window", SCREEN, 1.3F, (mc, s) -> {
         this.checkSounds(s, "random_one_click", "ui/click");

         for (CloverAppearanceRules.Choice choice : whole()) {
            screen(mc).view().pick(choice.field(), choice.option());
         }

         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.windowW, this.windowH);
      });
      script.waitFor(
         "window_restored", SCREEN, 1.4F, 10.0F, mc -> mc.getWindow().getScreenWidth() == this.windowW && mc.getWindow().getScreenHeight() == this.windowH
      );
   }

   @Override
   public void build(ClientAudit.Script script) {
      RaceRollScenario.setPlayersAside(script);
      script.waitFor("first_join_opens_the_character_screen", ANY, 0.0F, 120.0F, CustomizeScenario::open);
      script.check("before_the_roll", SCREEN, 1.0F, mc -> stage(mc) == -1 && CloverRaceRoll.held(server(mc)) && STARTING.equals(stored(mc)));
      this.featuredPageAndFooter(script);
      page(script, "customize_start_face", "face");
      page(script, "customize_start_clothing", "clothing");
      List<List<CloverAppearanceRules.Choice>> forged = new ArrayList<>(List.of(whole("outfit", "asta_black_bulls"), whole().subList(1, whole().size())));
      List<CloverAppearanceRules.Choice> accessory = new ArrayList<>(whole("hairColor", "ash"));
      accessory.add(new CloverAppearanceRules.Choice("necklace", "none"));
      forged.add(accessory);

      for (int i = 0; i < forged.size(); i++) {
         List<CloverAppearanceRules.Choice> picks = forged.get(i);
         float at = 2 + i * 2;
         script.action("forged_" + i, SCREEN, at, (mc, s) -> send(picks));
         script.check("forged_" + i + "_refused", SCREEN, at + 1.2F, mc -> stage(mc) == -1 && STARTING.equals(stored(mc)));
      }

      script.action("early_rolls", SCREEN, 8.0F, (mc, s) -> {
         ClientPacketDistributor.sendToServer(new RaceRollActionPayload((byte)0), new CustomPacketPayload[0]);
         ClientPacketDistributor.sendToServer(new RaceRollActionPayload((byte)-1), new CustomPacketPayload[0]);
      });
      script.check("early_rolls_refused", SCREEN, 9.2F, mc -> stage(mc) == -1 && open(mc));
      script.action("pick", SCREEN, 9.4F, (mc, s) -> {
         screen(mc).view().pick("hairStyle", "spiky");
         screen(mc).view().pick("hairColor", "silver");
         this.made = screen(mc).view().look();
      });
      script.action("confirm_pointer", SCREEN, 10.0F, (mc, s) -> {
         this.heard.clear();
         click(mc, "confirm");
      });
      script.waitFor("the_roll_opens", ANY, 0.0F, 10.0F, mc -> mc.gui.screen() instanceof RaceRollScreen);
      script.action("confirm_sound", ROLL, 0.0F, (mc, s) -> this.checkSounds(s, "confirm_one_sound", "ui/saved"));
      script.check("look_saved", ROLL, 1.0F, mc -> stage(mc) == 0 && this.made.equals(stored(mc)) && this.made.get("hairColor").equals("silver"));
      script.action("change_during_the_roll", ROLL, 1.2F, (mc, s) -> send(List.of(new CloverAppearanceRules.Choice("hairColor", "ash"))));
      script.check("refused_during_the_roll", ROLL, 2.5F, mc -> this.made.equals(stored(mc)));
      script.action("relog_out", ROLL, 2.6F, (mc, s) -> mc.disconnectFromWorld(Component.empty()));
      script.waitFor("title", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      script.action("relog_in", ANY, 2.0F, (mc, s) -> mc.createWorldOpenFlows().openWorld(WORLD, () -> {}));
      script.waitFor("relog_opens_the_roll", ANY, 0.0F, 120.0F, mc -> mc.gui.screen() instanceof RaceRollScreen && mc.getSingleplayerServer() != null);
      script.check("relog_keeps_step_and_look", ROLL, 1.0F, mc -> stage(mc) == 0 && this.made.equals(stored(mc)) && CloverRaceRoll.held(server(mc)));
      script.action("force_human", ROLL, 2.6F, (mc, s) -> RaceRollScenario.force(mc, "human", "noble"));
      script.action("race_browse", ROLL, 2.7F, (mc, s) -> {
         this.heard.clear();
         RaceRollScreen roll = (RaceRollScreen)mc.gui.screen();

         for (int y = 0; y < mc.getWindow().getGuiScaledHeight(); y += 12) {
            for (int x = 0; x < mc.getWindow().getGuiScaledWidth(); x += 22) {
               roll.mouseMoved(x, y);
            }
         }

         roll.keyPressed(new KeyEvent(262, 0, 0));
         roll.keyPressed(new KeyEvent(263, 0, 0));
         this.checkSounds(s, "race_hover_arrows_silent");
      });
      script.key("roll_race", ROLL, 3.0F, 257);
      script.waitFor("race_landed", ROLL, 3.5F, 20.0F, mc -> stage(mc) == 1 && RaceRollScenario.landed(mc));
      script.action("race_sounds", ROLL, 0.0F, (mc, s) -> this.checkRoll(s, "race_human"));
      script.key("roll_class", ROLL, 1.5F, 257);
      script.waitFor("class_landed", ROLL, 2.0F, 20.0F, mc -> stage(mc) == 2 && RaceRollScenario.landed(mc));
      script.action("class_sounds", ROLL, 0.0F, (mc, s) -> this.checkRoll(s, "class_noble"));
      script.key("enter_the_world", ROLL, 1.5F, 257);
      script.waitFor("in_the_world", ANY, 0.0F, 20.0F, mc -> CloverStats.rollDone(mc.player) && !(mc.gui.screen() instanceof RaceRollScreen));
      script.action("enter_sound", ANY, 0.0F, (mc, s) -> this.checkSounds(s, "enter_one_sound", "race_roll_enter"));
      script.action("stat_sheet", ANY, 2.0F, (mc, s) -> mc.gui.setScreen(new CloverStatSheetScreen()));
      script.capture("customize_stat_sheet", SHEET, 1.5F);
      script.action(
         "edit",
         SHEET,
         1.8F,
         (mc, s) -> {
            StatSheetLayout.Region edit = ((CloverStatSheetScreen)mc.gui.screen())
               .paintedRegions()
               .stream()
               .filter(r -> r.id().equals("edit"))
               .findFirst()
               .orElseThrow();
            CloverTexelFrame f = CloverTexelFrame.menu(mc.getWindow());
            double x = (f.centreX(840) + (edit.x() + edit.w() * 0.5) * f.t()) / f.guiScale();
            double y = (f.centreY(472) + (edit.y() + edit.h() * 0.5) * f.t()) / f.guiScale();
            mc.gui.screen().mouseMoved(x, y);
            mc.gui.screen().mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)), false);
            HageQa.result(s, "the_edit_button_opens_the_screen", mc.gui.screen() instanceof CustomizeScreen, String.valueOf(mc.gui.screen()));
         }
      );
      script.check("nothing_to_confirm", SCREEN, 0.5F, mc -> !screen(mc).view().canConfirm() && this.made.equals(screen(mc).view().look()));
      script.waitFor("edit_drawn", SCREEN, 0.6F, 30.0F, CustomizeScenario::drawn);
      script.action("edit_shows_eight_without_changing_hair", SCREEN, 0.0F, (mc, s) -> firstHairPage(mc, s, this.made));
      script.capture("customize_edit", SCREEN, 1.5F);
      script.action("edit_sweep", SCREEN, 0.0F, (mc, s) -> {
         this.heard.clear();
         this.sweep(mc);
      });
      script.key("tab_to_header", SCREEN, 1.5F, 258);
      script.key("tab_to_first_grid_tile", SCREEN, 1.5F, 258);
      script.check(
         "browsing_a_featured_cut_keeps_saved_style",
         SCREEN,
         1.5F,
         mc -> ("pick.hairStyle." + FEATURED.getFirst()).equals(screen(mc).view().focusedControl())
            && this.made.equals(screen(mc).view().look())
            && screen(mc).view().picks().isEmpty()
      );
      script.action("forged_edit", SCREEN, 1.6F, (mc, s) -> send(List.of(new CloverAppearanceRules.Choice("outfit", "asta_black_bulls"))));
      script.check("forged_edit_refused", SCREEN, 3.0F, mc -> this.made.equals(stored(mc)));
      script.action(
         "pick_color",
         SCREEN,
         3.1F,
         (mc, s) -> {
            this.checkSounds(s, "edit_browse_silent");
            screen(mc).view().pick("hairColor", "ash");
            HageQa.result(
               s,
               "sends_the_color_only",
               screen(mc).view().picks().equals(List.of(new CloverAppearanceRules.Choice("hairColor", "ash"))),
               screen(mc).view().picks().toString()
            );
         }
      );
      script.action("confirm_edit", SCREEN, 3.3F, (mc, s) -> click(mc, "confirm"));
      script.waitFor("back_on_the_sheet", ANY, 0.0F, 10.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
      script.action("edit_sounds", SHEET, 0.0F, (mc, s) -> this.checkSounds(s, "edit_pick_save", "ui/click", "ui/saved"));
      script.check("color_only", SHEET, 0.5F, mc -> this.made.with("hairColor", "ash").equals(stored(mc)));
      script.action("edit_again", SHEET, 0.8F, (mc, s) -> CustomizeScreen.openEdit());
      script.action("pick_then_cancel", SCREEN, 0.5F, (mc, s) -> {
         screen(mc).view().pick("hairStyle", "noelle");
         screen(mc).view().pick("eyeShape", "tower_keeper");
         screen(mc).view().pick("outfit", "torn_shawl");
      });
      page(script, "customize_later_clothing", "clothing");
      page(script, "customize_preview_depth_front", "hair");
      script.action("turn_live_preview", SCREEN, 1.6F, (mc, s) -> click(mc, "turn.r"));
      script.waitFor("side_preview_settled", SCREEN, 2.0F, 8.0F, mc -> {
         double yaw = screen(mc).view().liveView().yaw();
         return yaw > 1.2 && yaw < 1.27 && drawn(mc);
      });
      script.capture("customize_preview_depth_side", SCREEN, 0.3F);
      page(script, "customize_later_face", "face");
      script.action("browse_outfits", SCREEN, 1.8F, (mc, s) -> {
         this.heard.clear();
         screen(mc).view().setTab("outfits");
      });
      script.waitFor("wardrobe_toggle", SCREEN, 0.2F, 10.0F, mc -> screen(mc).view().regions().stream().anyMatch(r -> r.id().equals("view.wardrobe")));
      script.action("shop_sweep", SCREEN, 0.0F, (mc, s) -> {
         this.sweep(mc);
         this.checkSounds(s, "shop_hover_silent");
         click(mc, "view.wardrobe");
      });
      script.action("wardrobe_sweep", SCREEN, 0.4F, (mc, s) -> {
         this.sweep(mc);
         this.checkSounds(s, "wardrobe_one_click", "ui/click");
      });
      script.key("cancel", SCREEN, 0.7F, 256);
      script.check("cancel_changes_nothing", SHEET, 1.0F, mc -> this.made.with("hairColor", "ash").equals(stored(mc)));
      script.action("close_sheet", SHEET, 1.2F, (mc, s) -> mc.gui.setScreen(null));
      script.command("die", ANY, 1.5F, "kill @a");
      script.waitFor("died", ANY, 0.0F, 10.0F, mc -> mc.gui.screen() instanceof DeathScreen);
      script.action("respawn", DeathScreen.class, 1.5F, (mc, s) -> mc.player.respawn());
      script.waitFor("respawned", ANY, 0.0F, 20.0F, mc -> mc.player.isAlive() && !(mc.gui.screen() instanceof DeathScreen));
      script.check(
         "look_survives_death", ANY, 1.5F, mc -> this.made.with("hairColor", "ash").equals(stored(mc)) && !(mc.gui.screen() instanceof CustomizeScreen)
      );
   }
}
