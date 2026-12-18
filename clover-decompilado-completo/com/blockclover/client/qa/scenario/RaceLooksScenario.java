package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.appearance.RaceLookRules;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientDodgePose;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.CloverEffectClock;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.network.CloverMarsEventPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class RaceLooksScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final List<String> RACES = List.of("human", "elf", "dwarf", "witch", "devil");
   private static final List<String> DWARF_OUTFITS = List.of("commoner", "torn_shawl", "asta_black_bulls", "jack_red_cloak");
   private static final List<String[]> HAIR_MARKS = List.of(
      new String[]{"witch", "witch_hat_plum", "hat_sash"},
      new String[]{"witch", "witch_hat_felt_umber", "hat_felt"},
      new String[]{"devil", "devil_horns_nub_crimson", "horns_nub"},
      new String[]{"devil", "devil_horns_ram_crimson", "horns_ram"},
      new String[]{"devil", "devil_horns_tall_crimson", "horns_tall"},
      new String[]{"elf", "elf_ears_long", "ears_long"},
      new String[]{"elf", "elf_ears_swept", "ears_swept"}
   );
   private static final List<String> EAR_TONES = List.of("fair", "tan", "deep");
   private static final double HEAD_DISTANCE = 1.9;
   private static final int SITE = 1424;
   private static final double DISTANCE = 3.4;
   private static boolean listening;
   private static RaceLooksScenario live;
   private final boolean hairs;
   private final boolean elvesOnly;
   private final List<ItemStack> savedSlots = new ArrayList<>();
   private RoadTrinkets.Collection savedTrinkets;
   private CloverAppearance savedLook;
   private String savedRace;
   private String savedCls;
   private Vec3 home;
   private ServerLevel homeLevel;
   private float homeYaw;
   private float homePitch;
   private GameType mode;
   private int savedSelected;
   private CameraType oldView;
   private boolean hudHidden;
   private ArmorStand observer;
   private double viewAngle = Double.NaN;
   private boolean headView;
   private long pressed;
   private double distance = 3.4;

   public RaceLooksScenario() {
      this(false);
   }

   public RaceLooksScenario(boolean hairs) {
      this(hairs, false);
   }

   public RaceLooksScenario(boolean hairs, boolean elvesOnly) {
      this.hairs = hairs;
      this.elvesOnly = elvesOnly;
   }

   @Override
   public String description() {
      return this.hairs
         ? "Race looks: every haircut under each hat cut and horn shape, E-menu portrait fit, edit screen with a hat"
         : "Race looks: race synced to the client, race marks drawn, dwarf at 0.9 (hitbox, outfits, Mars armor, Titan)";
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
      s.waitFor("load_saved_player", ClientAudit.AnyScreen.class, 0.0F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_saved_player", ClientAudit.AnyScreen.class, 0.2F, (mc, a) -> {
         if (mc.player.isDeadOrDying() || mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.waitFor("enter_world", ClientAudit.AnyScreen.class, 0.2F, 20.0F, mc -> {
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
         HageQa.onServer(mc, p -> {
            this.home = p.position();
            this.homeLevel = p.level();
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
      });
      this.outfit(s, "commoner");
      if (this.elvesOnly) {
         this.setRace(s, "elf");
         this.views(s, "elf");
      }

      if (this.hairs) {
         this.hairs(s);
      } else {
         this.looks(s);
      }

      s.action("restore_player", GAME, 0.2F, (mc, a) -> {
         this.viewAngle = Double.NaN;
         live = null;
         CloverClientConfig.clearFramingPreview();
         if (mc.gui.hud.isHidden() != this.hudHidden) {
            mc.gui.hud.toggle();
         }

         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.oldView);
         HageQa.onServer(mc, p -> {
            CloverMarsCombat.forget(p);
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
            p.teleportTo(this.homeLevel, this.home.x, this.home.y, this.home.z, Set.of(), this.homeYaw, this.homePitch, true);
            return null;
         });
      });
      s.done(GAME, 0.2F);
   }

   private void looks(ClientAudit.Script s) {
      for (String race : RACES) {
         this.setRace(s, race);
         s.action(race + "_checks", GAME, 0.0F, (mc, a) -> this.checks(mc, a, race));
         this.views(s, race);
      }

      this.setRace(s, "dwarf");

      for (String o : DWARF_OUTFITS.subList(1, DWARF_OUTFITS.size())) {
         this.outfit(s, o);
         this.views(s, "dwarf_" + o);
      }

      this.outfit(s, "commoner");
      s.action("equip_mars", GAME, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.getInventory().setSelectedSlot(0);
         p.getInventory().setItem(0, new ItemStack((ItemLike)BuiltInRegistries.ITEM.getValue(BlockClover.id("mars_grimoire"))));
         return null;
      }));
      s.waitFor(
         "mars_equipped", GAME, 0.2F, 12.0F, mc -> mc.player.getMainHandItem().getItem() instanceof CloverGrimoireItem book && book.book().id().equals("mars")
      );
      s.action("third_for_cast", GAME, 0.0F, (mc, a) -> {
         this.viewAngle = Double.NaN;
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         mc.player.setYRot(0.0F);
         mc.player.setXRot(10.0F);
      });
      HageQa.drawBook(s, "mars_book", "mars");
      this.cast(s, "mars_nemean_armor");
      s.waitForTicks("armor_formed", GAME, 0.0F, 80, 8.0F, mc -> CloverMarsStatus.of(mc.player).armorHp() > 0.0F);
      s.action("book_away", GAME, 1.2F, (mc, a) -> {
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
      this.views(s, "dwarf_mars_armor");
      s.action(
         "dwarf_titan_box",
         GAME,
         0.2F,
         (mc, a) -> {
            float[] got = HageQa.onServer(
               mc,
               p -> {
                  long now = p.level().getGameTime();
                  CloverMarsStatus old = CloverMarsStatus.of(p);
                  p.setData(
                     CloverAttachments.MARS_STATUS,
                     new CloverMarsStatus(
                        old.facets(),
                        old.facetEnd(),
                        old.armorHp(),
                        old.armorEnd(),
                        30.0F,
                        now + 200L,
                        old.swordNext(),
                        old.swordEnd(),
                        old.titanNext(),
                        old.speed(),
                        old.focusId(),
                        old.focusThreat(),
                        old.guarding(),
                        old.forming()
                     )
                  );
                  p.refreshDimensions();
                  float w = p.getBbWidth();
                  float h = p.getBbHeight();
                  float eye = p.getEyeHeight();
                  p.setData(CloverAttachments.MARS_STATUS, old);
                  p.refreshDimensions();
                  return new float[]{w, h, eye, p.getBbWidth(), p.getBbHeight()};
               }
            );
            HageQa.result(
               a,
               "dwarf_titan_full_size",
               Math.abs(got[0] - 6.2F) < 0.01F && Math.abs(got[1] - 5.4F) < 0.01F && Math.abs(got[3] - 0.54F) < 0.01F && Math.abs(got[4] - 1.62F) < 0.01F,
               "mounted " + got[0] + "x" + got[1] + " eye " + got[2] + "; after " + got[3] + "x" + got[4]
            );
         }
      );
   }

   private void hairs(ClientAudit.Script s) {
      List<String> cuts = AppearanceCatalog.get()
         .fields()
         .stream()
         .filter(f -> f.id().equals("hairStyle"))
         .findFirst()
         .map(f -> f.options().stream().map(AppearanceCatalog.Option::id).toList())
         .orElse(List.of());

      for (String[] sheet : HAIR_MARKS) {
         if (!this.elvesOnly || sheet[0].equals("elf")) {
            this.setRace(s, sheet[0]);
            s.action(sheet[2] + "_head_view", GAME, 0.2F, (mc, a) -> {
               face(mc);
               this.headView = true;
               this.view(mc, 35.0, 1.9);
            });
            s.action(sheet[2] + "_settle", GAME, 0.8F, (mc, a) -> face(mc));

            for (String cut : cuts) {
               String name = "game_" + sheet[2] + "__" + cut;
               s.action(name + "_look", GAME, 0.0F, (mc, a) -> drawAs(mc, base(mc).with("hairStyle", cut).with("raceMark", sheet[1])));
               s.waitFor(name + "_drawn", GAME, 0.0F, 10.0F, mc -> CharacterRenderer.request(ClientAppearances.effective(mc.player.getUUID())));
               s.capture(name, GAME, 0.15F);
            }
         }
      }

      for (String ear : List.of("elf_ears_long", "elf_ears_swept")) {
         for (String tone : EAR_TONES) {
            String name = "game_ears_skin__" + ear.substring("elf_".length()) + "_" + tone;
            s.action(name + "_look", GAME, 0.0F, (mc, a) -> drawAs(mc, base(mc).with("skinTone", tone).with("raceMark", ear)));
            s.waitFor(name + "_drawn", GAME, 0.0F, 10.0F, mc -> CharacterRenderer.request(ClientAppearances.effective(mc.player.getUUID())));
            s.capture(name, GAME, 0.15F);
         }
      }

      s.action("head_view_off", GAME, 0.0F, (mc, a) -> {
         this.headView = false;
         this.viewAngle = Double.NaN;
         mc.setCameraEntity(mc.player);
         undraw(mc);
      });
      if (!this.elvesOnly) {
         for (String mark : List.of("witch_hat_plum", "devil_horns_tall_crimson")) {
            s.action("sheet_look_" + mark, GAME, 0.2F, (mc, a) -> {
               if (mc.gui.hud.isHidden()) {
                  mc.gui.hud.toggle();
               }

               drawAs(mc, base(mc).with("raceMark", mark));
            });
            s.waitFor("sheet_look_" + mark + "_drawn", GAME, 0.0F, 10.0F, mc -> CharacterRenderer.request(ClientAppearances.effective(mc.player.getUUID())));
            s.action("sheet_open_" + mark, GAME, 0.0F, (mc, a) -> mc.gui.setScreen(new CloverStatSheetScreen()));
            s.capture("game_portrait_" + mark, CloverStatSheetScreen.class, 1.2F);
            s.action("sheet_close_" + mark, CloverStatSheetScreen.class, 0.0F, (mc, a) -> {
               mc.gui.setScreen(null);
               undraw(mc);
            });
         }

         this.setRace(s, "witch");
         s.action("edit_open", GAME, 0.2F, (mc, a) -> CustomizeScreen.openEdit());
         s.waitFor("edit_drawn", CustomizeScreen.class, 0.4F, 30.0F, mc -> mc.gui.screen() instanceof CustomizeScreen c && c.drawn());
         s.action("edit_preview_has_hat", CustomizeScreen.class, 0.0F, (mc, a) -> {
            String mark = ClientAppearances.withRaceLook(base(mc), mc.player.getUUID()).get("raceMark");
            HageQa.result(a, "edit_preview_wears_hat", mark != null && mark.startsWith("witch_hat_"), "edit preview raceMark " + mark);
         });
         s.capture("game_edit_witch_hat", CustomizeScreen.class, 1.0F);
         s.action("edit_close", CustomizeScreen.class, 0.0F, (mc, a) -> mc.gui.setScreen(null));
         s.waitFor("edit_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null);

         for (String[] forced : List.of(new String[]{"witch", "witch_hat_plum"}, new String[]{"devil", "devil_horns_tall_crimson"})) {
            String mark = forced[1];
            this.setRace(s, forced[0]);
            s.action("edit_force_" + mark, GAME, 0.0F, (mc, a) -> onlyMark(forced[0], mark));
            s.action("edit_open_" + mark, GAME, 0.2F, (mc, a) -> CustomizeScreen.openEdit());
            s.waitFor("edit_drawn_" + mark, CustomizeScreen.class, 0.4F, 30.0F, mc -> mc.gui.screen() instanceof CustomizeScreen c && c.drawn());
            s.action("edit_hair_tab_" + mark, CustomizeScreen.class, 0.0F, (mc, a) -> {
               ((CustomizeScreen)mc.gui.screen()).view().setTab("hair");
               String drawn = ClientAppearances.withRaceLook(base(mc), mc.player.getUUID()).get("raceMark");
               HageQa.result(a, "edit_preview_" + mark, mark.equals(drawn), "edit preview raceMark " + drawn);
            });
            s.capture("game_edit_" + mark, CustomizeScreen.class, 2.0F);
            s.action("edit_close_" + mark, CustomizeScreen.class, 0.0F, (mc, a) -> {
               mc.gui.setScreen(null);
               onlyMark(null, null);
            });
            s.waitFor("edit_closed_" + mark, GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null);
         }

         s.action("hud_off_again", GAME, 0.0F, (mc, a) -> {
            if (!mc.gui.hud.isHidden()) {
               mc.gui.hud.toggle();
            }
         });
      }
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

   private static CloverAppearance base(Minecraft mc) {
      CloverAppearance stored = ClientAppearances.stored(mc.player.getUUID());
      return stored != null && !stored.equals(CloverAppearance.UNSET) ? stored : ClientAppearances.defaults();
   }

   private static void drawAs(Minecraft mc, CloverAppearance look) throws Exception {
      Field field = ClientAppearances.class.getDeclaredField("EFFECTIVE");
      field.setAccessible(true);
      ((Map)field.get(null)).put(mc.player.getUUID(), CloverAppearanceRules.effective(look));
   }

   private static void undraw(Minecraft mc) throws Exception {
      drawAs(mc, ClientAppearances.withRaceLook(base(mc), mc.player.getUUID()));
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
         mc -> ClientAppearances.race(mc.player.getUUID()).equals(race)
            && Math.abs(mc.player.getScale() - RaceLookRules.scale(RaceLookRules.get(), race)) < 0.01
            && CharacterRenderer.request(ClientAppearances.effective(mc.player.getUUID()))
      );
   }

   private void outfit(ClientAudit.Script s, String outfit) {
      s.command("outfit_" + outfit, GAME, 0.0F, "clover appearance outfit " + outfit + " @a");
      s.waitFor("outfit_" + outfit + "_drawn", GAME, 0.1F, 20.0F, mc -> {
         CloverAppearance look = ClientAppearances.effective(mc.player.getUUID());
         return look.outfit().equals(outfit) && CharacterRenderer.request(look);
      });
   }

   private void checks(Minecraft mc, ClientAudit.Script a, String race) throws Exception {
      double want = RaceLookRules.scale(RaceLookRules.get(), race);
      float[] server = HageQa.onServer(
         mc, p -> new float[]{p.getBbHeight(), p.getEyeHeight(), p.getScale(), (float)p.entityInteractionRange(), (float)p.blockInteractionRange()}
      );
      CloverAppearance look = ClientAppearances.effective(mc.player.getUUID());
      String mark = look.get("raceMark");
      String expectMark = RaceLookRules.mark(RaceLookRules.get(), race, mc.player.getUUID());
      HageQa.result(
         a, race + "_race_synced", ClientAppearances.race(mc.player.getUUID()).equals(race), "client race " + ClientAppearances.race(mc.player.getUUID())
      );
      HageQa.result(
         a,
         race + "_mark_drawn",
         mark == null || mark.equals(expectMark) || mark.equals("none"),
         "drawn raceMark " + mark + " (rule pick " + expectMark + "; null = field not in the catalog yet, none = id not offered yet)"
      );
      double h = 1.8 * want;
      double eye = 1.62 * want;
      HageQa.result(
         a,
         race + "_size",
         Math.abs(server[0] - h) < 0.01
            && Math.abs(mc.player.getBbHeight() - h) < 0.01
            && Math.abs(server[1] - eye) < 0.01
            && Math.abs(mc.player.getEyeHeight() - eye) < 0.01,
         "server h "
            + server[0]
            + " eye "
            + server[1]
            + " scale "
            + server[2]
            + "; client h "
            + mc.player.getBbHeight()
            + " eye "
            + mc.player.getEyeHeight()
            + " scale "
            + mc.player.getScale()
            + "; want h "
            + h
      );
      HageQa.result(
         a,
         race + "_reach_unchanged",
         Math.abs(server[3] - 3.0F) < 0.01 && Math.abs(server[4] - 4.5) < 0.01,
         "entity reach " + server[3] + ", block reach " + server[4]
      );
   }

   private void views(ClientAudit.Script s, String label) {
      s.action(label + "_heal", GAME, 0.6F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.setHealth(p.getMaxHealth());
         return null;
      }));
      s.action(label + "_front_view", GAME, 0.3F, (mc, a) -> {
         face(mc);
         this.view(mc, 0.0, 3.4);
      });
      s.capture(label + "_front", GAME, 0.4F);
      s.action(label + "_side_view", GAME, 0.0F, (mc, a) -> this.view(mc, 90.0, 3.4));
      s.capture(label + "_side", GAME, 0.4F);
      s.action(label + "_back_view", GAME, 0.0F, (mc, a) -> this.view(mc, 180.0, 3.4));
      s.capture(label + "_back", GAME, 0.4F);
      s.action(label + "_first_view", GAME, 0.2F, (mc, a) -> {
         this.viewAngle = Double.NaN;
         mc.setCameraEntity(mc.player);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.player.setXRot(25.0F);
      });
      s.capture(label + "_first_person", GAME, 0.4F);
      s.action(label + "_hud_off", GAME, 0.0F, (mc, a) -> {
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
   }

   private void cast(ClientAudit.Script s, String move) {
      s.action("refill_" + move, GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverMana.fill(p);
         return null;
      }));
      s.action("key_" + move, GAME, 0.1F, (mc, a) -> {
         this.pressed = mc.level.getGameTime();
         HageQa.castPage(mc, move);
      });
      s.waitFor("cast_" + move, GAME, 0.0F, 9.0F, mc -> {
         CloverMarsEventPayload event = ClientMarsEffects.latest(mc.player.getId(), move);
         return event != null && event.start() >= this.pressed - 5L;
      });
   }

   private void view(Minecraft mc, double angle, double far) {
      this.viewAngle = angle;
      this.distance = far;
      mc.options.setCameraType(CameraType.FIRST_PERSON);
      this.place(mc);
      mc.setCameraEntity(this.observer);
   }

   private void place(Minecraft mc) {
      LocalPlayer p = mc.player;
      float part = CloverEffectClock.partial();
      double yaw = Math.toRadians(p.getYRot() + this.viewAngle);
      Vec3 feet = ClientDodgePose.renderFeet(p, part, p.getPosition(part));
      Vec3 middle = feet.add(0.0, this.headView ? p.getEyeHeight() + 0.33 : p.getBbHeight() * 0.55, 0.0);
      Vec3 eye = middle.add(-Math.sin(yaw) * this.distance, this.headView ? -0.1 : 0.15, Math.cos(yaw) * this.distance);
      if (this.observer == null) {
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
