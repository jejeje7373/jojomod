package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.appearance.Customization;
import com.blockclover.appearance.RaceLookRules;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientDodgePose;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.economy.ClientShop;
import com.blockclover.client.magic.CloverEffectClock;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.client.ui.customize.CustomizeView;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.network.SetAppearancePayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.Window;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class RaceColorsScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> SCREEN = CustomizeScreen.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final String WORLD = System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat");
   private static final int SITE = 1424;
   private static final double DISTANCE = 3.0;
   private static final String HAT = "crimson";
   private static final String HORN = "jade";
   private static final List<String> MORE_HATS = List.of("teal", "ivory", "amethyst");
   private static boolean listening;
   @Nullable
   private static RaceColorsScenario live;
   private final List<ItemStack> savedSlots = new ArrayList<>();
   private RoadTrinkets.Collection savedTrinkets;
   private CloverAppearance savedLook;
   private String savedRace;
   private String savedCls;
   private Vec3 home;
   private ResourceKey<Level> homeDim;
   private float homeYaw;
   private float homePitch;
   private GameType mode;
   private int savedSelected;
   private CameraType oldView;
   private boolean hudHidden;
   private ArmorStand observer;
   private double viewAngle = Double.NaN;
   private int windowW;
   private int windowH;
   private String sheetTab;
   private CloverAppearance beforeForged;

   @Override
   public String description() {
      return "Race colours (witch hat, devil horns) via the RACE tab, saved, drawn, old saves, relog, death, forged refused; E-menu OUTFITS button";
   }

   @Override
   public long timeoutSeconds() {
      return 480L;
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new RuntimeException(var3);
      }
   }

   private static CustomizeScreen screen(Minecraft mc) {
      return (CustomizeScreen)mc.gui.screen();
   }

   private static boolean drawn(Minecraft mc) {
      return mc.gui.screen() instanceof CustomizeScreen c && c.drawn();
   }

   private static UUID me(Minecraft mc) {
      return mc.player.getUUID();
   }

   private static String drawnMark(Minecraft mc) {
      return ClientAppearances.effective(me(mc)).get("raceMark");
   }

   private static String drawnColour(Minecraft mc) {
      RaceLookRules.MarkShape shape = RaceLookRules.parseShape(drawnMark(mc));
      return shape == null ? "" : shape.color();
   }

   private static void pause(ClientAudit.Script s, String name) {
      s.waitFor(name, ANY, 0.0F, 1.0F, mc -> true);
   }

   private static String uuidMark(Minecraft mc, String race) {
      return RaceLookRules.mark(RaceLookRules.get(), race, me(mc));
   }

   private static CloverAppearance serverLook(Minecraft mc) {
      return server(mc, CloverAppearances::stored);
   }

   private static void sheetClick(Minecraft mc, String id) {
      CloverStatSheetScreen sheet = (CloverStatSheetScreen)mc.gui.screen();
      StatSheetLayout.Region r = sheet.tutorialView()
         .regions()
         .stream()
         .filter(xx -> xx.id().equals(id))
         .findFirst()
         .orElseThrow(() -> new IllegalStateException("no sheet region " + id));
      Window w = mc.getWindow();
      CloverTexelFrame f = CloverTexelFrame.menu(w);
      double x = (f.centreX(840) + (r.x() + r.w() * 0.5) * f.t()) / f.guiScale();
      double y = (f.centreY(472) + (r.y() + r.h() * 0.5) * f.t()) / f.guiScale();
      sheet.mouseMoved(x, y);
      sheet.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)), false);
   }

   private static boolean sheetUp(Minecraft mc) {
      return mc.gui.screen() instanceof CloverStatSheetScreen sheet && !sheet.tutorialView().regions().isEmpty();
   }

   private static void onlyMark(@Nullable String race, @Nullable String mark) throws Exception {
      Field field = RaceLookRules.class.getDeclaredField("loaded");
      field.setAccessible(true);
      field.set(null, null);
      if (race != null) {
         Map<String, RaceLookRules.Look> table = new LinkedHashMap<>(RaceLookRules.get());
         table.put(race, new RaceLookRules.Look(RaceLookRules.look(table, race).scale(), List.of(mark)));
         field.set(null, table);
      }
   }

   private static void redraw(Minecraft mc) throws Exception {
      Field field = ClientAppearances.class.getDeclaredField("EFFECTIVE");
      field.setAccessible(true);
      ((Map)field.get(null)).put(me(mc), CloverAppearanceRules.effective(ClientAppearances.withRaceLook(ClientAppearances.stored(me(mc)), me(mc))));
   }

   @Override
   public void build(ClientAudit.Script s) {
      if (!listening) {
         listening = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (live != null) {
               live.frame();
            }
         });
      }

      live = this;
      HageQa.allPages(s);
      s.waitFor("load_saved_player", ANY, 0.0F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_saved_player", ANY, 0.2F, (mc, a) -> {
         if (mc.player.isDeadOrDying() || mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.waitFor("enter_world", ANY, 0.2F, 20.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.level != null && mc.gui.screen() == null;
      });
      s.command("unfreeze", GAME, 0.0F, "tick unfreeze");
      s.command("daylight", GAME, 0.0F, "time set noon");
      s.command("clear_weather", GAME, 0.0F, "weather clear");
      s.action("stage_on_open_ground", GAME, 0.3F, (mc, a) -> {
         this.oldView = mc.options.getCameraType();
         this.hudHidden = mc.gui.hud.isHidden();
         ClientShop.setVisitedDayOverride(Long.MIN_VALUE);
         HageQa.onServer(mc, p -> {
            this.home = p.position();
            this.homeDim = p.level().dimension();
            this.homeYaw = p.getYRot();
            this.homePitch = p.getXRot();
            this.mode = p.gameMode();
            this.savedLook = CloverAppearances.stored(p);
            this.savedRace = CloverStats.stats(p).race();
            this.savedCls = CloverStats.stats(p).cls();
            this.savedTrinkets = RoadTrinkets.of(p);
            RoadTrinkets.Collection t = this.savedTrinkets;
            p.setData(CloverAttachments.ROAD_TRINKETS, new RoadTrinkets.Collection(t.receipts(), t.worn(), t.pieces(), t.pity(), Map.of(), t.cleared()));
            Inventory inventory = p.getInventory();
            this.savedSelected = inventory.getSelectedSlot();

            for (int i = 0; i < inventory.getContainerSize(); i++) {
               this.savedSlots.add(inventory.getItem(i).copy());
            }

            p.setGameMode(GameType.SURVIVAL);
            inventory.clearContent();
            ServerLevel level = p.level().getServer().overworld();
            int y = level.getChunk(89, 89).getHeight(Types.MOTION_BLOCKING, 1424, 1424) + 1;
            p.teleportTo(level, 1424.5, y, 1424.5, Set.of(), 180.0F, 0.0F, true);
            return null;
         });
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         CloverClientConfig.previewFraming(CloverClientConfig.savedFraming());
         Window w = mc.getWindow();
         this.windowW = w.getScreenWidth();
         this.windowH = w.getScreenHeight();
      });
      s.command("outfit_commoner", GAME, 0.0F, "clover appearance outfit commoner @a");
      s.check("both_modes_offer_race_colours", GAME, 0.2F, mc -> {
         Map<String, List<String>> modes = Customization.get().modes();
         return modes.get("start").containsAll(List.of("hatColor", "hornColor")) && modes.get("edit").containsAll(List.of("hatColor", "hornColor"));
      });
      this.setRace(s, "witch");
      this.oldSave(s);
      this.pickOnRaceTab(s, "witch", "hatColor", "crimson");
      this.views(s, "witch_crimson");
      this.moreHats(s);
      this.setRace(s, "devil");
      s.check("devil_default_draws_uuid_horns", GAME, 0.0F, mc -> uuidMark(mc, "devil").equals(drawnMark(mc)));
      this.pickOnRaceTab(s, "devil", "hornColor", "jade");
      this.views(s, "devil_jade");
      this.hornShapes(s);
      this.forged(s);
      this.relogAndDeath(s);
      this.outfitsButton(s);
      s.action(
         "restore_player",
         ANY,
         0.2F,
         (mc, a) -> {
            this.viewAngle = Double.NaN;
            live = null;
            onlyMark(null, null);
            ClientShop.setVisitedDayOverride(null);
            CloverClientConfig.clearFramingPreview();
            if (mc.gui.screen() != null) {
               mc.gui.setScreen(null);
            }

            GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.windowW, this.windowH);
            if (mc.gui.hud.isHidden() != this.hudHidden) {
               mc.gui.hud.toggle();
            }

            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(this.oldView);
            HageQa.onServer(
               mc,
               p -> {
                  if (this.savedRace != null && !this.savedRace.isEmpty()) {
                     CloverStats.setRace(p, this.savedRace, this.savedCls);
                  }

                  CloverAppearances.set(p, this.savedLook);
                  if (this.savedTrinkets != null) {
                     p.setData(CloverAttachments.ROAD_TRINKETS, this.savedTrinkets);
                  }

                  Inventory inventory = p.getInventory();
                  inventory.clearContent();

                  for (int k = 0; k < this.savedSlots.size(); k++) {
                     inventory.setItem(k, this.savedSlots.get(k));
                  }

                  inventory.setSelectedSlot(this.savedSelected);
                  p.setGameMode(this.mode);
                  ServerLevel level = p.level().getServer().getLevel(this.homeDim);
                  p.teleportTo(
                     level == null ? p.level().getServer().overworld() : level,
                     this.home.x,
                     this.home.y,
                     this.home.z,
                     Set.of(),
                     this.homeYaw,
                     this.homePitch,
                     true
                  );
                  return null;
               }
            );
         }
      );
      s.done(ANY, 0.5F);
   }

   private void oldSave(ClientAudit.Script s) {
      s.action(
         "old_save_record",
         GAME,
         0.2F,
         (mc, a) -> {
            String[] got = HageQa.onServer(
               mc,
               p -> {
                  Codec<CloverAppearance> codec = CloverAppearance.ATTACHMENT_CODEC.codec();
                  JsonObject json = ((JsonElement)codec.encodeStart(
                           JsonOps.INSTANCE, CloverAppearances.stored(p).with("hatColor", "plum").with("hornColor", "bone")
                        )
                        .getOrThrow())
                     .getAsJsonObject();
                  boolean had = json.has("hatColor") && json.has("hornColor");
                  JsonObject old = json.deepCopy();
                  old.remove("hatColor");
                  old.remove("hornColor");
                  CloverAppearance loaded = (CloverAppearance)codec.parse(JsonOps.INSTANCE, old).getOrThrow();
                  CloverAppearances.set(p, loaded);
                  return new String[]{String.valueOf(had), loaded.hatColor(), loaded.hornColor()};
               }
            );
            HageQa.result(
               a,
               "old_save_loads_default_colours",
               "true".equals(got[0]) && "default".equals(got[1]) && "default".equals(got[2]),
               "fields written " + got[0] + "; loaded hatColor " + got[1] + ", hornColor " + got[2]
            );
         }
      );
      s.waitFor(
         "old_save_synced",
         GAME,
         0.0F,
         10.0F,
         mc -> ClientAppearances.stored(me(mc)) != null
            && "default".equals(ClientAppearances.stored(me(mc)).hatColor())
            && CharacterRenderer.request(ClientAppearances.effective(me(mc)))
      );
      s.action(
         "old_save_draws_uuid_hat",
         GAME,
         0.0F,
         (mc, a) -> HageQa.result(
            a,
            "old_save_draws_uuid_hat_no_drift",
            uuidMark(mc, "witch").equals(drawnMark(mc)),
            "drawn " + drawnMark(mc) + ", UUID pick " + uuidMark(mc, "witch")
         )
      );
      s.action("default_front_view", GAME, 0.4F, (mc, a) -> {
         face(mc);
         this.view(mc, 0.0);
      });
      s.capture("witch_default_front", GAME, 0.5F);
      s.action("default_view_off", GAME, 0.0F, (mc, a) -> {
         this.viewAngle = Double.NaN;
         mc.setCameraEntity(mc.player);
      });
   }

   private void pickOnRaceTab(ClientAudit.Script s, String race, String field, String colour) {
      String p = race + "_";
      s.action(p + "open_sheet", GAME, 0.2F, (mc, a) -> mc.gui.setScreen(new CloverStatSheetScreen()));
      s.waitFor(p + "sheet_up", SHEET, 0.3F, 10.0F, RaceColorsScenario::sheetUp);
      s.action(p + "edit_click", SHEET, 0.6F, (mc, a) -> sheetClick(mc, "edit"));
      s.waitFor(p + "edit_drawn", SCREEN, 0.3F, 30.0F, RaceColorsScenario::drawn);
      s.check(p + "edit_opens_on_first_tab", SCREEN, 0.0F, mc -> "hair".equals(screen(mc).view().tab()) && !screen(mc).view().inShop());
      s.action(p + "race_tab_click", SCREEN, 0.2F, (mc, a) -> {
         CustomizeScenario.click(mc, "tab.race");
         HageQa.result(a, p + "race_tab_opens", "race".equals(screen(mc).view().tab()), screen(mc).view().tab());
      });
      s.waitFor(p + "race_tab_drawn", SCREEN, 0.3F, 30.0F, RaceColorsScenario::drawn);
      s.capture("race_tab_" + race + "_default", SCREEN, 0.6F);
      s.action(
         p + "swatch_click",
         SCREEN,
         0.0F,
         (mc, a) -> {
            CustomizeScenario.click(mc, "pick." + field + "." + colour);
            CustomizeView view = screen(mc).view();
            String want = RaceLookRules.recolorMark(uuidMark(mc, race), view.look().hatColor(), view.look().hornColor());
            HageQa.result(
               a,
               p + "swatch_picks_" + colour,
               colour.equals(view.look().get(field))
                  && view.picks().equals(List.of(new CloverAppearanceRules.Choice(field, colour)))
                  && want.equals(view.liveRaceMark()),
               "look " + view.look().get(field) + ", picks " + view.picks() + ", live " + view.liveRaceMark() + " want " + want
            );
         }
      );
      s.waitFor(p + "swatch_drawn", SCREEN, 0.2F, 30.0F, RaceColorsScenario::drawn);
      s.capture("race_tab_" + race + "_" + colour, SCREEN, 0.6F);
      s.action(
         p + "other_shape_click",
         SCREEN,
         0.0F,
         (mc, a) -> {
            RaceLookRules.MarkShape own = RaceLookRules.parseShape(uuidMark(mc, race));
            String other = race.equals("witch") ? ("sash".equals(own.shape()) ? "felt" : "sash") : ("tall".equals(own.shape()) ? "ram" : "tall");
            CustomizeScenario.click(mc, "racepreview." + other);
            CustomizeView view = screen(mc).view();
            RaceLookRules.MarkShape shown = RaceLookRules.parseShape(view.liveRaceMark());
            HageQa.result(
               a,
               p + "other_shape_preview_only",
               shown != null
                  && other.equals(shown.shape())
                  && colour.equals(shown.color())
                  && view.picks().equals(List.of(new CloverAppearanceRules.Choice(field, colour))),
               "own " + own.shape() + ", previewing " + view.liveRaceMark() + ", picks " + view.picks()
            );
         }
      );
      s.waitFor(p + "other_shape_drawn", SCREEN, 0.2F, 30.0F, RaceColorsScenario::drawn);
      s.capture("race_tab_" + race + "_other_shape_preview", SCREEN, 0.6F);
      s.action(p + "confirm_click", SCREEN, 0.2F, (mc, a) -> CustomizeScenario.click(mc, "confirm"));
      s.waitFor(p + "back_on_sheet", ANY, 0.0F, 10.0F, RaceColorsScenario::sheetUp);
      s.waitFor(p + "server_saved", SHEET, 0.0F, 10.0F, mc -> colour.equals(serverLook(mc).get(field)));
      s.waitFor(
         p + "client_synced",
         SHEET,
         0.0F,
         10.0F,
         mc -> colour.equals(ClientAppearances.stored(me(mc)).get(field)) && CharacterRenderer.request(ClientAppearances.effective(me(mc)))
      );
      s.action(
         p + "drawn_colour",
         SHEET,
         0.0F,
         (mc, a) -> {
            RaceLookRules.MarkShape own = RaceLookRules.parseShape(uuidMark(mc, race));
            RaceLookRules.MarkShape drawn = RaceLookRules.parseShape(drawnMark(mc));
            HageQa.result(
               a,
               p + "saved_and_drawn_" + colour,
               drawn != null && own.shape().equals(drawn.shape()) && colour.equals(drawn.color()) && colour.equals(serverLook(mc).get(field)),
               "server " + serverLook(mc).get(field) + ", drawn " + drawnMark(mc) + ", own " + uuidMark(mc, race)
            );
         }
      );
      s.capture("sheet_portrait_" + race + "_" + colour, SHEET, 1.2F);
      s.action(p + "close_sheet", SHEET, 0.0F, (mc, a) -> mc.gui.setScreen(null));
      s.waitFor(p + "sheet_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null);
   }

   private void moreHats(ClientAudit.Script s) {
      for (String colour : MORE_HATS) {
         s.action(
            "hat_" + colour, GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> CloverAppearances.set(p, CloverAppearances.stored(p).with("hatColor", colour)))
         );
         s.waitFor(
            "hat_" + colour + "_drawn",
            GAME,
            0.0F,
            10.0F,
            mc -> colour.equals(drawnColour(mc)) && CharacterRenderer.request(ClientAppearances.effective(me(mc)))
         );
         this.front(s, "witch_" + colour);
      }

      s.action(
         "hat_back_to_crimson",
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(mc, p -> CloverAppearances.set(p, CloverAppearances.stored(p).with("hatColor", "crimson")))
      );
      s.waitFor("hat_back_drawn", GAME, 0.0F, 10.0F, mc -> "crimson".equals(drawnColour(mc)));
      s.action("other_cut", GAME, 0.0F, (mc, a) -> {
         boolean felt = "felt".equals(RaceLookRules.parseShape(uuidMark(mc, "witch")).shape());
         onlyMark("witch", felt ? "witch_hat_plum" : "witch_hat_felt_umber");
         redraw(mc);
         String want = felt ? "witch_hat_crimson" : "witch_hat_felt_crimson";
         HageQa.result(a, "other_cut_takes_colour", want.equals(drawnMark(mc)), "drawn " + drawnMark(mc) + " want " + want);
      });
      s.waitFor("other_cut_drawn", GAME, 0.0F, 10.0F, mc -> CharacterRenderer.request(ClientAppearances.effective(me(mc))));
      this.front(s, "witch_other_cut_crimson");
      s.action("other_cut_off", GAME, 0.0F, (mc, a) -> {
         onlyMark(null, null);
         redraw(mc);
      });
   }

   private void hornShapes(ClientAudit.Script s) {
      for (String shape : List.of("nub", "ram", "tall")) {
         s.action("horns_" + shape, GAME, 0.0F, (mc, a) -> {
            onlyMark("devil", "devil_horns_" + shape + "_black");
            redraw(mc);
            String want = "devil_horns_" + shape + "_jade";
            HageQa.result(a, "horns_" + shape + "_take_jade", want.equals(drawnMark(mc)), "drawn " + drawnMark(mc));
         });
         s.waitFor("horns_" + shape + "_drawn", GAME, 0.0F, 10.0F, mc -> CharacterRenderer.request(ClientAppearances.effective(me(mc))));
         this.front(s, "devil_" + shape + "_jade");
         s.action("horns_" + shape + "_side_view", GAME, 0.0F, (mc, a) -> {
            face(mc);
            this.view(mc, 90.0);
         });
         pause(s, "horns_" + shape + "_side_clock");
         s.capture("devil_" + shape + "_jade_side", GAME, 0.4F);
         s.action("horns_" + shape + "_view_off", GAME, 0.0F, (mc, a) -> {
            this.viewAngle = Double.NaN;
            mc.setCameraEntity(mc.player);
         });
      }

      s.action("horns_table_back", GAME, 0.0F, (mc, a) -> {
         onlyMark(null, null);
         redraw(mc);
      });
   }

   private void forged(ClientAudit.Script s) {
      pause(s, "forged_clock");
      s.action("forged_snapshot", GAME, 1.5F, (mc, a) -> this.beforeForged = serverLook(mc));
      String[][] forgeries = new String[][]{{"hatColor", "neon"}, {"hornColor", "gold"}, {"hatColor", "devil_horns_tall_black"}};

      for (int i = 0; i < forgeries.length; i++) {
         CloverAppearanceRules.Choice c = new CloverAppearanceRules.Choice(forgeries[i][0], forgeries[i][1]);
         float at = 1.6F + i * 2;
         s.action(
            "forged_" + c.field() + "_" + c.option(),
            GAME,
            at,
            (mc, a) -> ClientPacketDistributor.sendToServer(new SetAppearancePayload(List.of(c)), new CustomPacketPayload[0])
         );
         s.check(
            "forged_" + c.field() + "_" + c.option() + "_refused",
            GAME,
            at + 1.4F,
            mc -> this.beforeForged.equals(serverLook(mc)) && "crimson".equals(serverLook(mc).hatColor()) && "jade".equals(serverLook(mc).hornColor())
         );
      }
   }

   private void relogAndDeath(ClientAudit.Script s) {
      s.action("relog_out", GAME, 0.2F, (mc, a) -> {
         this.viewAngle = Double.NaN;
         mc.setCameraEntity(mc.player);
         this.observer = null;
         mc.disconnectFromWorld(Component.empty());
      });
      s.waitFor("title", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      s.action("relog_in", ANY, 2.0F, (mc, a) -> mc.createWorldOpenFlows().openWorld(WORLD, () -> {}));
      s.waitFor(
         "relogged",
         ANY,
         0.0F,
         120.0F,
         mc -> {
            if (mc.gui.screen() instanceof QuestMonthScreen month) {
               month.onClose();
            }

            return mc.level != null
               && mc.player != null
               && mc.getSingleplayerServer() != null
               && mc.gui.screen() == null
               && ClientAppearances.stored(me(mc)) != null
               && "devil".equals(ClientAppearances.race(me(mc)));
         }
      );
      s.action("relog_keeps_colours", GAME, 1.0F, (mc, a) -> keeps(mc, a, "relog"));
      s.action("relog_hud_off", GAME, 0.0F, (mc, a) -> {
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      s.command("die", GAME, 0.3F, "kill @a");
      s.waitFor("died", ANY, 0.0F, 10.0F, mc -> mc.gui.screen() instanceof DeathScreen);
      s.action("respawn", DeathScreen.class, 1.5F, (mc, a) -> mc.player.respawn());
      s.waitFor("respawned", ANY, 0.0F, 20.0F, mc -> mc.player != null && mc.player.isAlive() && !(mc.gui.screen() instanceof DeathScreen));
      s.action("death_keeps_colours", ANY, 1.5F, (mc, a) -> keeps(mc, a, "death"));
   }

   private static void keeps(Minecraft mc, ClientAudit.Script a, String when) {
      CloverAppearance server = serverLook(mc);
      CloverAppearance client = ClientAppearances.stored(me(mc));
      RaceLookRules.MarkShape drawn = RaceLookRules.parseShape(drawnMark(mc));
      HageQa.result(
         a,
         when + "_keeps_colours",
         "crimson".equals(server.hatColor())
            && "jade".equals(server.hornColor())
            && "crimson".equals(client.hatColor())
            && "jade".equals(client.hornColor())
            && drawn != null
            && "jade".equals(drawn.color()),
         "server " + server.hatColor() + "/" + server.hornColor() + ", client " + client.hatColor() + "/" + client.hornColor() + ", drawn " + drawnMark(mc)
      );
   }

   private void outfitsButton(ClientAudit.Script s) {
      for (int[] size : new int[][]{{2560, 1369}, {1920, 1080}}) {
         String tag = size[0] + "x" + size[1];
         s.action("window_" + tag, ANY, 0.3F, (mc, a) -> {
            ClientShop.setVisitedDayOverride(Long.MIN_VALUE);
            if (mc.gui.hud.isHidden()) {
               mc.gui.hud.toggle();
            }

            GLFW.glfwSetWindowSize(mc.getWindow().handle(), size[0], size[1]);
            mc.gui.setScreen(new CloverStatSheetScreen());
         });
         s.waitFor(
            "sheet_fresh_" + tag,
            ANY,
            0.5F,
            15.0F,
            mc -> mc.getWindow().getWidth() == size[0]
               && mc.getWindow().getHeight() == size[1]
               && sheetUp(mc)
               && ((CloverStatSheetScreen)mc.gui.screen()).outfitsFresh()
         );
         s.capture("sheet_outfits_fresh_" + tag, SHEET, 1.0F);
         s.capture("sheet_outfits_fresh_" + tag + "_b", SHEET, 1.35F);
         s.action("sheet_tab_race_" + tag, SHEET, 1.4F, (mc, a) -> {
            ((CloverStatSheetScreen)mc.gui.screen()).setTab("race");
            this.sheetTab = ((CloverStatSheetScreen)mc.gui.screen()).tutorialView().tab();
         });
         s.action("outfits_click_" + tag, SHEET, 1.7F, (mc, a) -> sheetClick(mc, "outfits"));
         s.waitFor("shop_drawn_" + tag, SCREEN, 0.3F, 30.0F, RaceColorsScenario::drawn);
         s.check("outfits_click_opens_shop_tab_" + tag, SCREEN, 0.0F, mc -> screen(mc).view().inShop() && !ClientShop.isOutfitsFreshToday());
         s.capture("outfits_from_sheet_" + tag, SCREEN, 0.8F);
         s.key("shop_escape_" + tag, SCREEN, 1.0F, 256);
         s.waitFor("escape_back_" + tag, ANY, 0.0F, 10.0F, RaceColorsScenario::sheetUp);
         s.waitFor("visited_painted_" + tag, SHEET, 0.3F, 10.0F, mc -> !((CloverStatSheetScreen)mc.gui.screen()).outfitsFresh());
         s.check("escape_returns_same_tab_" + tag, SHEET, 0.0F, mc -> this.sheetTab.equals(((CloverStatSheetScreen)mc.gui.screen()).tutorialView().tab()));
         s.capture("sheet_outfits_visited_" + tag, SHEET, 0.8F);
         s.key("key_o_" + tag, SHEET, 1.0F, 79);
         s.waitFor("key_o_shop_drawn_" + tag, SCREEN, 0.3F, 30.0F, RaceColorsScenario::drawn);
         s.check("key_o_opens_shop_tab_" + tag, SCREEN, 0.0F, mc -> screen(mc).view().inShop());
         s.action("shop_cancel_click_" + tag, SCREEN, 0.3F, (mc, a) -> CustomizeScenario.click(mc, "cancel"));
         s.waitFor("cancel_back_" + tag, ANY, 0.0F, 10.0F, RaceColorsScenario::sheetUp);
         s.check("cancel_returns_same_tab_" + tag, SHEET, 0.2F, mc -> this.sheetTab.equals(((CloverStatSheetScreen)mc.gui.screen()).tutorialView().tab()));
         s.action("edit_click_" + tag, SHEET, 0.4F, (mc, a) -> sheetClick(mc, "edit"));
         s.waitFor("edit_drawn_" + tag, SCREEN, 0.3F, 30.0F, RaceColorsScenario::drawn);
         s.check("edit_still_first_tab_" + tag, SCREEN, 0.0F, mc -> "hair".equals(screen(mc).view().tab()) && !screen(mc).view().inShop());
         s.key("edit_escape_" + tag, SCREEN, 0.3F, 256);
         s.waitFor("edit_back_" + tag, ANY, 0.0F, 10.0F, RaceColorsScenario::sheetUp);
         s.action("sheet_close_" + tag, SHEET, 0.2F, (mc, a) -> mc.gui.setScreen(null));
      }
   }

   private void setRace(ClientAudit.Script s, String race) {
      s.action("race_" + race, GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverStats.setRace(p, race, race.equals("devil") ? "lowest" : "commoner");
         return null;
      }));
      s.waitFor(
         "race_" + race + "_synced",
         GAME,
         0.1F,
         20.0F,
         mc -> ClientAppearances.race(me(mc)).equals(race) && CharacterRenderer.request(ClientAppearances.effective(me(mc)))
      );
   }

   private void front(ClientAudit.Script s, String label) {
      pause(s, label + "_front_clock");
      s.action(label + "_front_view", GAME, 0.3F, (mc, a) -> {
         face(mc);
         this.view(mc, 0.0);
      });
      s.capture(label + "_front", GAME, 0.4F);
      s.action(label + "_view_off", GAME, 0.0F, (mc, a) -> {
         this.viewAngle = Double.NaN;
         mc.setCameraEntity(mc.player);
      });
   }

   private void views(ClientAudit.Script s, String label) {
      pause(s, label + "_front_clock");
      s.action(label + "_front_view", GAME, 0.4F, (mc, a) -> {
         face(mc);
         this.view(mc, 0.0);
      });
      s.capture(label + "_front", GAME, 0.4F);
      s.action(label + "_side_view", GAME, 0.0F, (mc, a) -> this.view(mc, 90.0));
      pause(s, label + "_side_clock");
      s.capture(label + "_side", GAME, 0.4F);
      s.action(label + "_back_view", GAME, 0.0F, (mc, a) -> this.view(mc, 180.0));
      pause(s, label + "_back_clock");
      s.capture(label + "_back", GAME, 0.4F);
      s.action(label + "_view_off", GAME, 0.0F, (mc, a) -> {
         this.viewAngle = Double.NaN;
         mc.setCameraEntity(mc.player);
      });
   }

   private static void face(Minecraft mc) {
      LocalPlayer p = mc.player;
      p.setYRot(180.0F);
      p.setXRot(0.0F);
      p.setYHeadRot(180.0F);
      p.setYBodyRot(180.0F);
      p.yRotO = 180.0F;
      p.xRotO = 0.0F;
      p.yHeadRotO = 180.0F;
      p.yBodyRotO = 180.0F;
   }

   private void view(Minecraft mc, double angle) {
      this.viewAngle = angle;
      mc.options.setCameraType(CameraType.FIRST_PERSON);
      this.place(mc);
      mc.setCameraEntity(this.observer);
   }

   private void place(Minecraft mc) {
      LocalPlayer p = mc.player;
      float part = CloverEffectClock.partial();
      double yaw = Math.toRadians(p.getYRot() + this.viewAngle);
      Vec3 feet = ClientDodgePose.renderFeet(p, part, p.getPosition(part));
      Vec3 middle = feet.add(0.0, p.getBbHeight() * 0.7, 0.0);
      Vec3 eye = middle.add(-Math.sin(yaw) * 3.0, 0.25, Math.cos(yaw) * 3.0);
      if (this.observer == null || this.observer.level() != mc.level) {
         this.observer = new ArmorStand(mc.level, eye.x, eye.y, eye.z);
      }

      float[] look = CloverAimMath.rotation(middle.subtract(eye));
      this.observer.snapTo(eye.x, eye.y - this.observer.getEyeHeight(), eye.z, look[0], look[1]);
      this.observer.setYHeadRot(look[0]);
   }

   private void frame() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && mc.level != null && !Double.isNaN(this.viewAngle) && mc.getCameraEntity() == this.observer) {
         this.place(mc);
      }
   }
}
