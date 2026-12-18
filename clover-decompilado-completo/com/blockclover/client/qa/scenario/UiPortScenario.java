package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.StatSheetKeys;
import com.blockclover.client.ui.battle.BaseBar;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.client.ui.hud.HudVitalsRules;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.mixin.HudContextualBarAccessor;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.TrainResultPayload;
import com.blockclover.network.TrainStatPayload;
import com.blockclover.registry.CloverItems;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.Stat;
import com.blockclover.stats.TrainingRules;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.contextualbar.ContextualBar;
import net.minecraft.client.gui.contextualbar.ExperienceBar;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

public final class UiPortScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final Set<Identifier> HIDDEN = Set.of(
      VanillaGuiLayers.PLAYER_HEALTH, VanillaGuiLayers.FOOD_LEVEL, VanillaGuiLayers.EXPERIENCE_LEVEL, VanillaGuiLayers.ARMOR_LEVEL, VanillaGuiLayers.AIR_LEVEL
   );
   private static final int BOOK_SLOT = 3;
   private static final int START_SLOT = 0;
   private static final int REFUSED_REQUEST = 7777;
   private static final int[] GUI_SCALES = new int[]{1, 2, 3, 4, 0};
   private final Map<Identifier, Integer> drawn = new HashMap<>();
   private int frames;
   private int framesAt;
   private int uploadsAt;
   private int unspentAt;
   private boolean actionBarSeen;
   private int savedWidth;
   private int savedHeight;
   private int savedGuiScale;
   private final List<int[]> probes = new ArrayList<>();

   @Override
   public String description() {
      return "UI port: vanilla HUD hiding, stat sheet keys and training, idle uploads, battle mode, death, captures";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      HageQa.allPages(script);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, Pre.class, e -> this.drawn.merge(e.getName(), 1, Integer::sum));
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         this.frames++;
         this.actionBarSeen = this.actionBarSeen | actionBar(Minecraft.getInstance());
      });
      script.command("peaceful", GAME, 0.5F, "difficulty peaceful");
      script.command("clear_mobs", GAME, 0.5F, "kill @e[type=!minecraft:player]");
      script.command("stage", GAME, 0.6F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 0");
      script.command("noon", GAME, 0.6F, "time set noon");
      script.command("survival", GAME, 0.7F, "gamemode survival @a");
      script.command("clear", GAME, 0.7F, "clear @a");
      script.command("level_1", GAME, 0.8F, "clover stats level @a 1");
      script.command("reset_points", GAME, 0.8F, "clover stats resetpoints @a");
      script.command("mana_fill", GAME, 0.8F, "clover stats mana @a fill");
      script.action("select_start_slot", GAME, 0.9F, (mc, s) -> mc.player.getInventory().setSelectedSlot(0));
      script.waitFor("vitals_shown", GAME, 1.5F, 10.0F, mc -> !CloverHudLayers.hidden() && CloverHudLayers.inputs() != null);
      script.action("reset_layers_a", GAME, 0.1F, (mc, s) -> this.drawn.clear());
      script.check("a_vanilla_vitals_hidden", GAME, 1.5F, mc -> HIDDEN.stream().allMatch(id -> this.count(id) == 0));
      script.check(
         "a_belt_and_chat_drawn", GAME, 1.5F, mc -> BaseBar.shown() && this.count(VanillaGuiLayers.HOTBAR) == 0 && this.count(VanillaGuiLayers.CHAT) > 0
      );
      script.check(
         "a_xp_bar_hidden",
         GAME,
         1.5F,
         mc -> contextual(mc) instanceof ExperienceBar
            && this.count(VanillaGuiLayers.CONTEXTUAL_INFO_BAR) == 0
            && this.count(VanillaGuiLayers.CONTEXTUAL_INFO_BAR_BACKGROUND) == 0
      );
      script.action("log_a", GAME, 1.6F, (mc, s) -> s.log("layers drawn: " + this.drawn));
      script.check("h_vitals_clear_of_centre", GAME, 1.6F, UiPortScenario::vitalsClearOfCentre);
      script.capture("ui_hud", GAME, 2.0F);
      script.command(
         "summon_horse",
         GAME,
         2.2F,
         "execute as @p at @s run summon minecraft:horse ~2 ~ ~ {Tame:1b,NoAI:1b,Tags:[\"clover_qa_horse\"],equipment:{saddle:{id:\"minecraft:saddle\",count:1}}}"
      );
      script.command("mount_horse", GAME, 2.6F, "ride @p mount @e[type=minecraft:horse,tag=clover_qa_horse,limit=1]");
      script.waitFor("riding", GAME, 2.8F, 8.0F, mc -> mc.player.getVehicle() != null && mc.player.jumpableVehicle() != null);
      script.action("reset_layers_horse", GAME, 0.3F, (mc, s) -> this.drawn.clear());
      script.check("a_jump_bar_drawn", GAME, 1.3F, mc -> !(contextual(mc) instanceof ExperienceBar) && this.count(VanillaGuiLayers.CONTEXTUAL_INFO_BAR) > 0);
      script.command("dismount", GAME, 1.4F, "ride @p dismount");
      script.command("remove_horse", GAME, 1.6F, "kill @e[type=minecraft:horse,tag=clover_qa_horse]");
      script.command("restage", GAME, 1.8F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 0");
      script.waitFor("no_points", GAME, 2.5F, 8.0F, mc -> mc.player.getVehicle() == null && unspent(mc) == 0);
      script.action(
         "train_without_points", GAME, 0.1F, (mc, s) -> ClientPacketDistributor.sendToServer(new TrainStatPayload("body", 1, 7777), new CustomPacketPayload[0])
      );
      script.waitFor("c_zero_points_refused", GAME, 0.2F, 5.0F, mc -> {
         TrainResultPayload r = StatSheetKeys.lastResult();
         return r != null && r.request() == 7777 && r.result() == TrainingRules.Result.NOT_ENOUGH_POINTS;
      });
      script.waitFor("resting", GAME, 0.5F, 20.0F, mc -> CloverHudLayers.inputs() != null && CloverHudLayers.inputs().resting());
      script.action("idle_start", GAME, 1.0F, (mc, s) -> this.markIdle());
      script.waitFor("idle_100_frames", GAME, 0.1F, 30.0F, mc -> this.frames - this.framesAt >= 100);
      script.check("d_no_uploads_idle_hud", GAME, 0.0F, mc -> CloverUiTexture.totalUploads() == this.uploadsAt);
      script.command("level_3", GAME, 0.2F, "clover stats level @a 3");
      script.waitFor("points_synced", GAME, 0.3F, 8.0F, mc -> unspent(mc) > 0);
      script.action("tap_e", GAME, 0.2F, (mc, s) -> {
         this.unspentAt = unspent(mc);
         ClientAudit.Script.tapKey(mc, 69);
      });
      script.check("b_e_opens_sheet", SHEET, 0.3F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
      script.capture("ui_sheet", SHEET, 1.0F);
      script.key("add_point", SHEET, 1.3F, 68);
      script.key("confirm", SHEET, 1.4F, 257);
      script.waitFor("c_train_ok", SHEET, 1.5F, 5.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen sheet && Boolean.TRUE.equals(sheet.saved()));
      script.check("c_points_dropped", SHEET, 0.5F, mc -> unspent(mc) == this.unspentAt - 1 && CloverStats.stats(mc.player).trained().get(Stat.BODY) >= 1);
      script.optionalCapture("ui_sheet_saved", SHEET, 0.6F);
      script.action("sheet_idle_start", SHEET, 4.5F, (mc, s) -> this.markIdle());
      script.waitFor("sheet_idle_100_frames", SHEET, 0.1F, 30.0F, mc -> this.frames - this.framesAt >= 100);
      script.check("d_no_uploads_idle_sheet", SHEET, 0.0F, mc -> CloverUiTexture.totalUploads() == this.uploadsAt);
      script.action("window_1080p", SHEET, 0.2F, (mc, s) -> {
         this.savedWidth = mc.getWindow().getScreenWidth();
         this.savedHeight = mc.getWindow().getScreenHeight();
         this.savedGuiScale = (Integer)mc.options.guiScale().get();
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
      });
      script.waitFor("texel_2", SHEET, 0.3F, 5.0F, mc -> texel(mc) == 2);
      script.capture("ui_sheet_t2", SHEET, 0.5F);

      for (int i = 0; i < GUI_SCALES.length; i++) {
         int gs = GUI_SCALES[i];
         String name = gs == 0 ? "auto" : String.valueOf(gs);
         script.action("gui_scale_" + name, SHEET, 0.8F + i * 0.6F, (mc, s) -> mc.options.guiScale().set(gs));
         script.action("probe_gui_scale_" + name, SHEET, 1.2F + i * 0.6F, (mc, s) -> {
            int[] probe = probe(mc);
            this.probes.add(probe);
            s.log("GUI scale " + name + " (" + mc.getWindow().getGuiScale() + "): sheet x, y, t and vitals x, y, t = " + Arrays.toString(probe));
         });
      }

      script.check(
         "i_drawn_same_at_every_gui_scale",
         SHEET,
         4.0F,
         mc -> this.probes.size() == GUI_SCALES.length
            && this.probes.stream().allMatch(p -> Arrays.equals(p, this.probes.get(0)))
            && this.probes.get(0)[2] == 2
            && this.probes.get(0)[5] == 2
      );
      script.action("restore_gui_scale", SHEET, 4.0F, (mc, s) -> mc.options.guiScale().set(this.savedGuiScale));
      script.key("e_closes", SHEET, 4.2F, 69);
      script.check("b_e_closed_sheet", GAME, 0.3F, mc -> mc.gui.screen() == null);
      script.capture("ui_hud_t2", GAME, 0.5F);
      script.action("window_restore", GAME, 0.6F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight));
      script.waitFor(
         "window_restored", GAME, 0.7F, 5.0F, mc -> mc.getWindow().getScreenWidth() == this.savedWidth && mc.getWindow().getScreenHeight() == this.savedHeight
      );
      script.action("crouch_e", GAME, 0.6F, (mc, s) -> {
         mc.options.keyShift.setDown(true);
         ClientAudit.Script.tapKey(mc, 69);
      });
      script.check("b_crouch_e_inventory", InventoryScreen.class, 0.3F, mc -> {
         mc.options.keyShift.setDown(false);
         return mc.gui.screen() instanceof InventoryScreen;
      });
      script.key("close_inventory", InventoryScreen.class, 0.5F, 256);
      script.action("rebind_i", GAME, 0.5F, (mc, s) -> {
         mc.options.keyShift.setDown(false);
         rebind(mc, Type.KEYSYM.getOrCreate(73));
         ClientAudit.Script.tapKey(mc, 73);
      });
      script.check("b_rebound_key_opens_sheet", SHEET, 0.3F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
      script.key("rebound_key_closes", SHEET, 0.5F, 73);
      script.check("b_rebound_key_closed", GAME, 0.3F, mc -> mc.gui.screen() == null);
      script.action("restore_inventory_key", GAME, 0.4F, (mc, s) -> rebind(mc, mc.options.keyInventory.getDefaultKey()));
      script.action("z_without_book", GAME, 0.6F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.check(
         "e_belt_without_book",
         GAME,
         0.9F,
         mc -> BattleMode.on() && BaseBar.shown() && !BattleMode.refusing() && mc.player.getInventory().getSelectedSlot() == 0
      );
      script.action("z_belt_off", GAME, 1.0F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.check("e_belt_left", GAME, 1.3F, mc -> !BattleMode.on());
      script.action("book_in_pack", GAME, 1.4F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.getInventory().setItem(20, new ItemStack(magna()));
         return null;
      }));
      script.waitFor(
         "book_in_pack_synced", GAME, 1.5F, 8.0F, mc -> BaseBar.shown() && BaseBar.bar().book() != null && BaseBar.bar().book().id().equals("magna")
      );
      script.action("z_book_in_pack", GAME, 0.2F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.check(
         "e_refused_book_in_pack",
         GAME,
         0.5F,
         mc -> !BattleMode.on() && BattleMode.refusing() && BaseBar.shown() && mc.player.getInventory().getSelectedSlot() == 0
      );
      script.optionalCapture("ui_battle_refused", GAME, 0.6F);
      script.action("book_on_hotbar", GAME, 1.5F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.getInventory().setItem(20, ItemStack.EMPTY);
         p.getInventory().setItem(3, new ItemStack(magna()));
         return null;
      }));
      script.waitFor("book_synced", GAME, 1.6F, 8.0F, mc -> mc.player.getInventory().getItem(3).is(magna()));
      script.action("z_enter", GAME, 0.2F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.waitFor("e_battle_on", GAME, 0.1F, 3.0F, mc -> BattleMode.on() && mc.player.getInventory().getSelectedSlot() == 3);
      script.action("reset_layers_battle", GAME, 0.6F, (mc, s) -> this.drawn.clear());
      script.check("e_hotbar_hidden", GAME, 1.4F, mc -> this.count(VanillaGuiLayers.HOTBAR) == 0 && this.count(VanillaGuiLayers.CHAT) > 0);
      script.check("h_bar_clear_of_centre", GAME, 1.4F, UiPortScenario::barClearOfCentre);
      script.capture("ui_battle", GAME, 1.6F);
      script.action("press_5_and_7", GAME, 1.8F, (mc, s) -> {
         ClientAudit.Script.tapKey(mc, 53);
         ClientAudit.Script.tapKey(mc, 55);
      });
      script.check("e_hotbar_keys_drained", GAME, 2.1F, mc -> mc.player.getInventory().getSelectedSlot() == 3 && BattleMode.on());
      script.action("wheel", GAME, 2.2F, (mc, s) -> scroll(mc, -1.0));
      script.check("e_wheel_drained", GAME, 2.5F, mc -> mc.player.getInventory().getSelectedSlot() == 3 && BattleMode.on());
      script.action("look_up", GAME, 2.6F, (mc, s) -> mc.player.setXRot(-60.0F));
      script.action("right_click", GAME, 2.8F, (mc, s) -> KeyMapping.click(mc.options.keyUse.getKey()));
      script.check("f_right_click_casts_nothing", GAME, 3.6F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
      script.action("page_key", GAME, 3.7F, (mc, s) -> HageQa.castPage(mc, 0));
      script.waitFor("f_cast_seen", GAME, 3.7F, 8.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) != null);
      script.optionalCapture("ui_battle_cast", GAME, 0.3F);
      script.waitFor("f_cooldown_runs", GAME, 0.0F, 15.0F, mc -> mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem()));
      script.waitFor(
         "cooldown_sweep",
         GAME,
         0.0F,
         10.0F,
         mc -> {
            CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            return cast != null
               && mc.level.getGameTime() - cast.startTick() > magna().book().move().releaseTick() + 3
               && mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem());
         }
      );
      script.capture("ui_battle_cooldown", GAME, 0.0F);
      script.check("f_cooldown_captured_mid_sweep", GAME, 0.0F, mc -> mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem()));
      script.waitFor("cast_over", GAME, 0.0F, 20.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
      script.action("z_leave", GAME, 0.5F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.waitFor("e_battle_off_slot_restored", GAME, 0.6F, 3.0F, mc -> !BattleMode.on() && mc.player.getInventory().getSelectedSlot() == 0);
      script.action("z_again", GAME, 1.5F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.waitFor("battle_on_again", GAME, 1.6F, 3.0F, mc -> BattleMode.on());
      script.command("kill_player", GAME, 0.5F, "kill @a");
      script.action("respawn", DeathScreen.class, 1.0F, (mc, s) -> mc.player.respawn());
      script.waitFor("respawned", GAME, 0.5F, 10.0F, mc -> mc.player.isAlive() && CloverHudLayers.inputs() != null);
      script.check("g_battle_off_after_death", GAME, 2.5F, mc -> !BattleMode.on());
      script.check("g_vitals_after_respawn", GAME, 2.5F, UiPortScenario::vitalsMatchPlayer);
      script.capture("ui_respawned", GAME, 2.7F);
      script.check("h_no_action_bar_text", GAME, 2.8F, mc -> !this.actionBarSeen);
      script.action("log_end", GAME, 2.9F, (mc, s) -> s.log("frames " + this.frames + ", uploads " + CloverUiTexture.totalUploads()));
      script.command("creative", GAME, 3.0F, "gamemode creative @a");
      script.command("normal", GAME, 3.0F, "difficulty normal");
      script.done(GAME, 3.3F);
   }

   static int texel(Minecraft mc) {
      return CloverTexelFrame.texel(mc.getWindow());
   }

   private static int[] probe(Minecraft mc) {
      int[] sheet = mc.gui.screen() instanceof CloverStatSheetScreen s ? s.drawn() : new int[3];
      int[] vitals = CloverHudLayers.drawn();
      return new int[]{sheet[0], sheet[1], sheet[2], vitals[0], vitals[1], vitals[2]};
   }

   private int count(Identifier layer) {
      return this.drawn.getOrDefault(layer, 0);
   }

   private void markIdle() {
      this.framesAt = this.frames;
      this.uploadsAt = CloverUiTexture.totalUploads();
   }

   private static ContextualBar contextual(Minecraft mc) {
      return (ContextualBar)((HudContextualBarAccessor)mc.gui.hud).blockclover$contextualInfoBar().getSecond();
   }

   static CloverGrimoireItem magna() {
      return grimoire("magna");
   }

   static CloverGrimoireItem grimoire(String id) {
      return CloverItems.GRIMOIRES.stream().map(e -> (CloverGrimoireItem)e.get()).filter(i -> i.book().id().equals(id)).findFirst().orElseThrow();
   }

   private static int unspent(Minecraft mc) {
      return CloverStats.stats(mc.player).unspent(CloverStats.table());
   }

   private static void rebind(Minecraft mc, Key key) {
      mc.options.keyInventory.setKey(key);
      KeyMapping.resetMapping();
   }

   static void scroll(Minecraft mc, double y) throws ReflectiveOperationException {
      Method onScroll = MouseHandler.class.getDeclaredMethod("onScroll", long.class, double.class, double.class);
      onScroll.setAccessible(true);
      onScroll.invoke(mc.mouseHandler, mc.getWindow().handle(), 0.0, y);
   }

   static boolean actionBar(Minecraft mc) {
      try {
         Field time = Hud.class.getDeclaredField("overlayMessageTime");
         Field message = Hud.class.getDeclaredField("overlayMessageString");
         Field title = Hud.class.getDeclaredField("title");
         time.setAccessible(true);
         message.setAccessible(true);
         title.setAccessible(true);
         boolean bar = time.getInt(mc.gui.hud) > 0
            && (!(message.get(mc.gui.hud) instanceof Component c && c.getContents() instanceof TranslatableContents t) || !t.getKey().equals("mount.onboard"));
         return bar || title.get(mc.gui.hud) != null;
      } catch (ReflectiveOperationException var8) {
         throw new IllegalStateException(var8);
      }
   }

   private static boolean vitalsClearOfCentre(Minecraft mc) {
      Window w = mc.getWindow();
      CloverTexelFrame f = CloverTexelFrame.of(w);
      CloverHudLayers.Rect r = CloverHudLayers.vitalsRect();
      return (r.x() + r.w()) * f.t() < w.getWidth() / 2 && (r.y() + r.h()) * f.t() < w.getHeight() / 2;
   }

   private static boolean barClearOfCentre(Minecraft mc) {
      Window w = mc.getWindow();
      CloverTexelFrame f = CloverTexelFrame.of(w);
      return (f.rows() - 6 - 55) * f.t() > w.getHeight() / 2;
   }

   private static boolean vitalsMatchPlayer(Minecraft mc) {
      HudVitalsRules.Inputs in = CloverHudLayers.inputs();
      return in != null
         && !CloverHudLayers.hidden()
         && Math.abs(in.health() - mc.player.getHealth()) < 0.001
         && Math.abs(in.maxHealth() - mc.player.getMaxHealth()) < 0.001
         && Math.abs(in.health() - in.maxHealth()) < 0.001
         && Math.abs(in.mana() - CloverMana.max(mc.player)) < 1.0E-6
         && !in.exhausted();
   }
}
