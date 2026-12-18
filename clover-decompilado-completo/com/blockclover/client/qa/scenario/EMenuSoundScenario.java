package com.blockclover.client.qa.scenario;

import com.blockclover.client.audio.CloverSceneMusic;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.roll.GrimoireRollScreen;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollState;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.StatTutorial;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class EMenuSoundScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final Class<?> REVEAL = GrimoireRollScreen.class;
   private static final String BANGLE = "bell_bangle";
   private final List<EMenuSoundScenario.Heard> heard = new ArrayList<>();
   private final Consumer<PlaySoundEvent> onSound = e -> {
      SoundInstance s = e.getOriginalSound();
      if (s != null
         && (s.getSource() == SoundSource.UI || s.getIdentifier().getPath().startsWith("ui/"))
         && !s.getIdentifier().getPath().startsWith("ui/roll/")) {
         Minecraft mc = Minecraft.getInstance();
         this.heard.add(new EMenuSoundScenario.Heard(s, mc.player == null ? -1 : mc.player.tickCount));
      }
   };
   private final Consumer<Post> onTick = e -> {
      for (EMenuSoundScenario.Heard h : this.heard) {
         if (h.active == null) {
            h.active = Minecraft.getInstance().getSoundManager().isActive(h.sound);
         }
      }
   };
   private long start;
   private String current = "";
   private int mark;
   private int expected;
   private double modMusic;
   private double master;
   private double uiBus;
   private PlayerStats savedStats;
   private RerollState savedRerolls;
   private CloverPlayerGrimoire savedBooks;
   private RoadTrinkets.Collection savedGear;

   @Override
   public String description() {
      return "E menu UI sounds: one UI-bus cue per action by key and mouse, none idle, none doubled, mod music at 0";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      s.action("respawn_if_needed", ANY, 0.0F, (mc, a) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.action("clear_unfinished_qa_roll", ANY, 0.3F, (mc, a) -> {
         if (HageQa.onServer(mc, p -> {
            RerollState r = CloverRerolls.of(p);
            if (r.pending().isEmpty()) {
               return false;
            } else {
               CloverRerolls.set(p, new RerollState(r.grimoire(), r.race(), r.status(), r.bag(), r.slots(), r.stored(), ""));
               return true;
            }
         })) {
            GrimoireRollScreen.qaForget();
            if (mc.gui.screen() instanceof GrimoireRollScreen) {
               mc.gui.setScreen(null);
            }
         }
      });
      s.command("peaceful", GAME, 0.5F, "difficulty peaceful");
      s.command("clear_mobs", GAME, 0.5F, "kill @e[type=!minecraft:player]");
      s.command("stage", GAME, 0.6F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 10");
      s.command("survival", GAME, 0.7F, "gamemode survival @a");
      s.action("player", GAME, 0.9F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.resetFallDistance();
         p.setHealth(p.getMaxHealth());
         CloverStats.rollIfNeeded(p);
         this.savedStats = CloverStats.stats(p);
         this.savedRerolls = CloverRerolls.of(p);
         this.savedBooks = CloverPlayerGrimoire.of(p);
         this.savedGear = (RoadTrinkets.Collection)p.getData(CloverAttachments.ROAD_TRINKETS);
         CloverStats.setLevel(p, 10);
         CloverStats.resetPoints(p);
         StatTutorial.reset(p, 2);
         CloverRerolls.set(p, RerollState.NONE);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("magna")));
         p.setData(CloverAttachments.ROAD_TRINKETS, new RoadTrinkets.Collection(Map.of("earlier_bracelet", "bell_bangle"), Map.of()));
         CloverPages.refresh(p);
         return null;
      }));
      s.command("give_reroll", GAME, 1.1F, "clover rerolls give grimoire @a 1");
      s.command("give_bag", GAME, 1.2F, "clover rerolls bag @a true");
      s.waitFor(
         "synced",
         GAME,
         0.2F,
         10.0F,
         mc -> mc.player.onGround()
            && CloverStats.stats(mc.player).level() == 10
            && CloverStats.stats(mc.player).unspent(CloverStats.table()) >= 3
            && CloverRerolls.of(mc.player).grimoire() == 1
            && CloverRerolls.of(mc.player).bag()
            && RoadTrinkets.of(mc.player).receipts().containsValue("bell_bangle")
      );
      s.waitFor("no_moment", GAME, 0.3F, 40.0F, mc -> {
         if (!UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty()) {
            return true;
         } else {
            try {
               if (UnlockMoment.active()) {
                  ClientAudit.Script.tapKey(mc, 257);
               }

               return false;
            } catch (ReflectiveOperationException var2) {
               throw new IllegalStateException(var2);
            }
         }
      });
      s.action(
         "mod_music_zero_and_listen",
         GAME,
         0.2F,
         (mc, a) -> {
            this.modMusic = (Double)CloverSceneMusic.option().get();
            CloverSceneMusic.option().set(0.0);
            this.master = (Double)mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).get();
            this.uiBus = (Double)mc.options.getSoundSourceOptionInstance(SoundSource.UI).get();
            mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.02);
            mc.options.getSoundSourceOptionInstance(SoundSource.UI).set(1.0);
            this.start = Util.getMillis();
            NeoForge.EVENT_BUS.addListener(PlaySoundEvent.class, this.onSound);
            NeoForge.EVENT_BUS.addListener(Post.class, this.onTick);
            a.log(
               "buses master="
                  + mc.options.getFinalSoundSourceVolume(SoundSource.MASTER)
                  + " ui="
                  + mc.options.getFinalSoundSourceVolume(SoundSource.UI)
                  + " music="
                  + mc.options.getFinalSoundSourceVolume(SoundSource.MUSIC)
                  + " blockclover_music="
                  + CloverSceneMusic.option().get()
            );
         }
      );
      this.expect(s, "open_by_e", "ui/sheet_open", (mc, a) -> ClientAudit.Script.tapKey(mc, mc.options.keyInventory));
      this.none(s, "hover_tabs", (mc, a) -> {
         List<String> tabs = StatSheetLayout.rail(RelicSwitch.onHere(), CloverStats.stats(mc.player).level());

         for (String tab : tabs) {
            hover(mc, "tab." + tab);
         }

         a.log("crossed " + tabs);
      });
      this.none(s, "hover_tab", (mc, a) -> hover(mc, "tab.status"));
      this.none(s, "idle_hover", (mc, a) -> hover(mc, "tab.status"));
      this.none(s, "hover_row", (mc, a) -> hover(mc, "stat.body"));
      this.none(s, "hover_button", (mc, a) -> hover(mc, "plus.body"));
      this.expect(s, "tab_key", "ui/page_", (mc, a) -> ClientAudit.Script.press(mc, 258));
      this.expect(s, "tab_mouse_status", "ui/page_", (mc, a) -> click(mc, "tab.status"));
      this.none(s, "same_tab_key_1", (mc, a) -> ClientAudit.Script.press(mc, 49));
      this.expect(s, "stat_select_mouse", "ui/click", (mc, a) -> click(mc, "stat.power"));
      this.expect(s, "stat_select_key_down", "ui/click", (mc, a) -> ClientAudit.Script.press(mc, 264));
      this.expect(s, "add_mouse", "ui/point_add", (mc, a) -> click(mc, "plus.body"));
      this.expect(s, "add_key", "ui/point_add", (mc, a) -> ClientAudit.Script.press(mc, 262));
      this.expect(s, "remove_key", "ui/point_remove", (mc, a) -> ClientAudit.Script.press(mc, 263));
      this.expect(s, "add_mouse_2", "ui/point_add", (mc, a) -> click(mc, "plus.body"));
      this.expect(s, "confirm_mouse_saved", "ui/saved", (mc, a) -> click(mc, "confirm"));
      s.check("points_saved", SHEET, 0.0F, mc -> Boolean.TRUE.equals(sheet(mc).saved()) && sheet(mc).pending().sum() == 0);
      this.expect(s, "confirm_key_nothing_pending", "ui/refused", (mc, a) -> ClientAudit.Script.press(mc, 257));
      this.expect(s, "equipment_key", "ui/page_", (mc, a) -> ClientAudit.Script.press(mc, 49 + StatSheetLayout.RAIL.indexOf("equipment")));
      this.none(s, "hover_slot", (mc, a) -> hover(mc, "gear.slot.bracelet"));
      this.expect(s, "gear_slot_key", "ui/click", (mc, a) -> ClientAudit.Script.press(mc, 262));
      this.expect(s, "gear_slot_mouse", "ui/click", (mc, a) -> click(mc, "gear.slot.bracelet"));
      this.expect(s, "gear_item_mouse", "ui/click", (mc, a) -> click(mc, "gear.item.bell_bangle"));
      this.expect(s, "gear_apply_mouse", "ui/equip", (mc, a) -> click(mc, "gear.apply"));
      s.waitFor("bangle_worn", SHEET, 0.0F, 5.0F, mc -> "bell_bangle".equals(RoadTrinkets.of(mc.player).wornBase("bracelet")));
      this.expect(s, "inventory_mouse", "ui/page_", (mc, a) -> click(mc, "tab.inventory"));
      s.action("roll", SHEET, 0.3F, (mc, a) -> {
         this.current = "roll_grimoire";
         this.mark = this.heard.size();
         GrimoireRerollScreenScenario.next(mc, null);
         click(mc, "act.roll_grimoire");
      });
      s.waitFor("roll_deciding", ANY, 0.0F, 25.0F, mc -> GrimoireRollScreen.deciding());
      s.action(
         "roll_sounds",
         REVEAL,
         0.2F,
         (mc, a) -> HageQa.result(
            a,
            "roll_grimoire",
            this.heard.size() == this.mark,
            this.heard.subList(this.mark, this.heard.size()).stream().map(EMenuSoundScenario.Heard::id).toList().toString()
         )
      );
      this.expect(s, "open_picker", "ui/page_", (mc, a) -> ClientAudit.Script.press(mc, 50));
      s.check("first_slot_open", REVEAL, 0.0F, mc -> GrimoireRollScreen.picking() == 0);
      this.expect(s, "store_slot_1", "ui/store", (mc, a) -> ClientAudit.Script.press(mc, 49));
      s.waitFor(
         "stored",
         REVEAL,
         0.0F,
         8.0F,
         mc -> GrimoireRollScreen.resultReady() && !CloverRerolls.of(mc.player).stored().isEmpty() && !CloverRerolls.of(mc.player).stored().get(0).isEmpty()
      );
      s.action("after_store_quiet", REVEAL, 1.0F, (mc, a) -> this.once(a, "store_slot_1_plus_answer", "ui/store", mc));
      this.expect(s, "close_result", "ui/click", (mc, a) -> ClientAudit.Script.press(mc, 256));
      s.waitFor("result_closed", ANY, 0.0F, 4.0F, mc -> mc.gui.screen() == null);
      this.expect(s, "reopen_by_e", "ui/sheet_open", (mc, a) -> ClientAudit.Script.tapKey(mc, mc.options.keyInventory));
      this.expect(s, "grimoire_mouse", "ui/page_", (mc, a) -> click(mc, "tab.grimoire"));
      s.action("bag_section", SHEET, 0.3F, (mc, a) -> {
         if (has(mc, "act.grim_bag")) {
            this.expected++;
            click(mc, "act.grim_bag");
         }
      });
      this.expect(s, "bag_slot_mouse", "ui/click", (mc, a) -> click(mc, "bagslot.0"));
      this.expect(s, "discard_arm_mouse", "ui/click", (mc, a) -> click(mc, "act.bag_discard"));
      this.expect(s, "discard_drop_mouse", "ui/drop", (mc, a) -> click(mc, "act.bag_discard"));
      s.waitFor("dropped", SHEET, 0.0F, 5.0F, mc -> CloverRerolls.of(mc.player).stored().stream().allMatch(String::isEmpty));
      this.expect(s, "close_esc", "ui/sheet_close", (mc, a) -> ClientAudit.Script.tapKey(mc, 256));
      s.check("closed_by_esc", ANY, 0.0F, mc -> mc.gui.screen() == null);
      this.expect(s, "open_again", "ui/sheet_open", (mc, a) -> ClientAudit.Script.tapKey(mc, mc.options.keyInventory));
      this.expect(s, "close_e", "ui/sheet_close", (mc, a) -> ClientAudit.Script.tapKey(mc, mc.options.keyInventory));
      s.check("closed_by_e_stays_closed", ANY, 0.5F, mc -> mc.gui.screen() == null);
      s.action(
         "summary",
         GAME,
         0.3F,
         (mc, a) -> {
            NeoForge.EVENT_BUS.unregister(this.onSound);
            NeoForge.EVENT_BUS.unregister(this.onTick);
            long ui = this.heard.stream().filter(h -> h.id().startsWith("blockclover:ui/")).count();
            HageQa.result(a, "every_cue_on_ui_bus", this.heard.stream().allMatch(h -> h.sound.getSource() == SoundSource.UI), this.heard.size() + " heard");
            HageQa.result(
               a,
               "every_cue_given_a_channel_with_mod_music_0",
               this.heard.stream().allMatch(h -> Boolean.TRUE.equals(h.active)) && (Double)CloverSceneMusic.option().get() == 0.0,
               "blockclover_music=" + CloverSceneMusic.option().get()
            );
            HageQa.result(a, "total_matches_actions", ui == this.expected, ui + " ui cues for " + this.expected + " sounding actions");
            Path out = a.output().resolve("emenu_sounds.json");
            Files.writeString(
               out, new GsonBuilder().setPrettyPrinting().create().toJson(Map.of("heard", this.heard.stream().map(EMenuSoundScenario.Heard::json).toList()))
            );
            a.log("wrote " + out);
         }
      );
      s.action("restore", GAME, 0.2F, (mc, a) -> {
         CloverSceneMusic.option().set(this.modMusic);
         mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(this.master);
         mc.options.getSoundSourceOptionInstance(SoundSource.UI).set(this.uiBus);
         HageQa.onServer(mc, p -> {
            CloverStats.set(p, this.savedStats);
            CloverRerolls.set(p, this.savedRerolls);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
            p.setData(CloverAttachments.ROAD_TRINKETS, this.savedGear);
            CloverPages.refresh(p);
            return null;
         });
      });
      s.done(GAME, 0.5F);
   }

   private void expect(ClientAudit.Script s, String name, String cue, ClientAudit.Action action) {
      s.action(name, ANY, 0.3F, (mc, a) -> {
         this.current = name;
         this.mark = this.heard.size();
         this.expected++;
         action.run(mc, a);
      });
      s.waitFor(name + "_heard", ANY, 0.0F, 5.0F, mc -> this.heard.size() > this.mark);
      s.action(name + "_once", ANY, 0.45F, (mc, a) -> this.once(a, name, cue, mc));
   }

   private void none(ClientAudit.Script s, String name, ClientAudit.Action action) {
      s.action(name, ANY, 0.3F, (mc, a) -> {
         this.current = name;
         this.mark = this.heard.size();
         action.run(mc, a);
      });
      s.action(name + "_silent", ANY, 0.8F, (mc, a) -> {
         List<EMenuSoundScenario.Heard> got = this.heard.subList(this.mark, this.heard.size());
         HageQa.result(a, name + "_silent", got.isEmpty(), got.stream().map(EMenuSoundScenario.Heard::id).toList().toString());
      });
   }

   private void once(ClientAudit.Script a, String name, String cue, Minecraft mc) {
      List<EMenuSoundScenario.Heard> got = List.copyOf(this.heard.subList(this.mark, this.heard.size()));

      for (EMenuSoundScenario.Heard h : got) {
         if (!h.logged) {
            a.log("sound " + new GsonBuilder().create().toJson(h.json()));
         }

         h.logged = true;
      }

      boolean ok = got.size() == 1
         && got.get(0).id().startsWith("blockclover:" + cue)
         && got.get(0).sound.getSource() == SoundSource.UI
         && Boolean.TRUE.equals(got.get(0).active);
      HageQa.result(a, name, ok, got.stream().map(hx -> hx.id() + "@" + hx.ms + "ms").toList().toString());
   }

   private static Object safe(Supplier<Float> f) {
      try {
         return f.get();
      } catch (RuntimeException var2) {
         return null;
      }
   }

   private static CloverStatSheetScreen sheet(Minecraft mc) {
      return (CloverStatSheetScreen)mc.gui.screen();
   }

   private static boolean has(Minecraft mc, String id) {
      return mc.gui.screen() instanceof CloverStatSheetScreen sheet && sheet.paintedRegions().stream().anyMatch(r -> r.id().equals(id));
   }

   private static double[] centre(Minecraft mc, StatSheetLayout.Region r) {
      int[] d = sheet(mc).drawn();
      double gs = mc.getWindow().getGuiScale();
      return new double[]{(d[0] + (r.x() + r.w() / 2.0) * d[2]) / gs, (d[1] + (r.y() + r.h() / 2.0) * d[2]) / gs};
   }

   private static void hover(Minecraft mc, String id) {
      double[] c = centre(mc, sheet(mc).paintedRegions().stream().filter(r -> r.id().equals(id)).findFirst().orElseThrow());
      sheet(mc).mouseMoved(c[0], c[1]);
      if (!id.equals(sheet(mc).hovered())) {
         throw new IllegalStateException("Missed " + id + ", hit " + sheet(mc).hovered());
      }
   }

   private static void click(Minecraft mc, String id) {
      CloverStatSheetScreen sheet = sheet(mc);
      StatSheetLayout.Region r = sheet.paintedRegions()
         .stream()
         .filter(x -> x.id().equals(id))
         .findFirst()
         .orElseThrow(() -> new IllegalStateException("no region " + id + " on " + sheet.tab()));
      double[] c = centre(mc, r);
      sheet.mouseClicked(new MouseButtonEvent(c[0], c[1], new MouseButtonInfo(0, 0)), false);
   }

   private final class Heard {
      final long ms;
      final int tick;
      final SoundInstance sound;
      final String action;
      Boolean active;
      boolean logged;

      Heard(SoundInstance sound, int tick) {
         Objects.requireNonNull(EMenuSoundScenario.this);
         super();
         this.ms = Util.getMillis() - EMenuSoundScenario.this.start;
         this.action = EMenuSoundScenario.this.current;
         this.sound = sound;
         this.tick = tick;
      }

      String id() {
         return this.sound.getIdentifier().toString();
      }

      Map<String, Object> json() {
         Map<String, Object> m = new LinkedHashMap<>();
         m.put("ms", this.ms);
         m.put("tick", this.tick);
         m.put("id", this.id());
         m.put("source", this.sound.getSource().getName());
         m.put("volume", EMenuSoundScenario.safe(() -> this.sound.getVolume()));
         m.put("pitch", EMenuSoundScenario.safe(() -> this.sound.getPitch()));
         m.put("active", this.active);
         m.put("action", this.action);
         return m;
      }
   }
}
