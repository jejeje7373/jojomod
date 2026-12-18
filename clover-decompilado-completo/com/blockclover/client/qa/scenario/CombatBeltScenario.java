package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.battle.BaseBar;
import com.blockclover.client.ui.battle.BaseBarPaint;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.PageLocks;
import com.blockclover.registry.CloverAttachments;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Post;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

public final class CombatBeltScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int[] GUI_SCALES = new int[]{1, 2, 3, 4, 0};
   private static final List<String> BOOKS = List.of("hage_three_leaf", "asta", "magna", "luck", "noelle", "yuno");
   private final Map<Identifier, Integer> drawn = new HashMap<>();
   private final List<int[]> probes = new ArrayList<>();
   private float jumpBarLift;
   private int frames;
   private int framesAt;
   private int uploadsAt;
   private boolean watching;
   private int watched;
   private int badFrames;
   private boolean actionBarSeen;
   private CeremonyProgress ceremony = CeremonyProgress.NEW;
   private int savedWidth;
   private int savedHeight;
   private int savedGuiScale;

   @Override
   public String description() {
      return "The no-grimoire combat belt: real stacks, vanilla input, battle mode, GUI scales, jump bar, books, creative";
   }

   @Override
   public long timeoutSeconds() {
      return 400L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, Pre.class, e -> this.drawn.merge(e.getName(), 1, Integer::sum));
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, Post.class, e -> {
         if (e.getName().equals(VanillaGuiLayers.CONTEXTUAL_INFO_BAR)) {
            this.jumpBarLift = -e.getGuiGraphics().pose().m21();
         }
      });
      NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderFrameEvent.Post.class, e -> {
         this.frames++;
         this.actionBarSeen = this.actionBarSeen | UiPortScenario.actionBar(Minecraft.getInstance());
         if (this.watching) {
            this.watched++;
            this.badFrames = this.badFrames + (BaseBar.shown() == BattleMode.bookBar() ? 1 : 0);
         }
      });
      script.command("peaceful", GAME, 0.5F, "difficulty peaceful");
      script.command("clear_mobs", GAME, 0.5F, "kill @e[type=!minecraft:player]");
      script.command("stage", GAME, 0.6F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 0");
      script.command("noon", GAME, 0.6F, "time set noon");
      script.command("survival", GAME, 0.7F, "gamemode survival @a");
      script.command("clear", GAME, 0.7F, "clear @a");
      server(script, "fresh", p -> {
         this.ceremony = CloverCeremony.progress(p);
         CloverCeremony.qaRestore(p, CeremonyProgress.NEW);
      });
      script.action("empty_hand", GAME, 0.8F, (mc, s) -> {
         this.savedWidth = mc.getWindow().getScreenWidth();
         this.savedHeight = mc.getWindow().getScreenHeight();
         this.savedGuiScale = (Integer)mc.options.guiScale().get();
         hand(mc, 8);
      });
      String[] items = new String[]{
         "iron_sword[damage=95]",
         "iron_pickaxe[damage=230]",
         "bread 5",
         "snow_block 64",
         "coal_block 12",
         "ender_pearl 16",
         "grass_block 32",
         "diamond_sword[enchantments={sharpness:1}]"
      };

      for (int i = 0; i < items.length; i++) {
         script.command("item_" + i, GAME, 0.9F, "item replace entity @a hotbar." + i + " with minecraft:" + items[i]);
      }

      script.command("item_offhand", GAME, 0.9F, "item replace entity @a weapon.offhand with minecraft:shield[damage=60]");
      script.waitFor(
         "belt_shown",
         GAME,
         1.0F,
         10.0F,
         mc -> BaseBar.shown() && mc.player.getOffhandItem().is(Items.SHIELD) && hand(mc) == 8 && mc.player.getInventory().getItem(7).is(Items.DIAMOND_SWORD)
      );
      script.action("reset_layers", GAME, 0.5F, (mc, s) -> this.drawn.clear());
      script.check("hotbar_hidden_chat_drawn", GAME, 1.5F, mc -> this.count(VanillaGuiLayers.HOTBAR) == 0 && this.count(VanillaGuiLayers.CHAT) > 0);
      script.check("stacks_match", GAME, 1.5F, CombatBeltScenario::stacksMatch);
      script.check(
         "damaged_bars",
         GAME,
         1.5F,
         mc -> close(wear(0), 0.62)
            && close(wear(1), 0.07999999999999996)
            && wear(2) == null
            && BaseBar.offhand() != null
            && close(BaseBar.offhand().wear(), 0.8214285714285714)
      );
      script.check("empty_hand_selected", GAME, 1.5F, mc -> BaseBar.bar().hand() == 8 && BaseBar.bar().items().get(8) == null);
      script.capture("belt_calm_empty_hand", GAME, 1.6F);
      script.action("key_4", GAME, 1.8F, (mc, s) -> ClientAudit.Script.tapKey(mc, 52));
      script.check("key_picks_hand", GAME, 2.1F, mc -> hand(mc) == 3 && BaseBar.bar().hand() == 3);
      script.check(
         "hand_tag_not_vanillas_name",
         GAME,
         2.3F,
         mc -> BaseBar.bar().tags().stream().anyMatch(t -> t.text().contains("SNOW")) && this.count(VanillaGuiLayers.SELECTED_ITEM_NAME) == 0
      );
      script.capture("belt_calm_pick", GAME, 2.4F);
      script.action("wheel", GAME, 2.6F, (mc, s) -> UiPortScenario.scroll(mc, -1.0));
      script.check("wheel_picks_next", GAME, 2.9F, mc -> hand(mc) == 4 && BaseBar.bar().hand() == 4);
      script.action("swap", GAME, 3.0F, (mc, s) -> ClientAudit.Script.tapKey(mc, 70));
      script.waitFor(
         "swap_hands", GAME, 3.1F, 4.0F, mc -> mc.player.getOffhandItem().is(Items.COAL_BLOCK) && BaseBar.offhand() != null && BaseBar.offhand().count() == 12
      );
      script.action("swap_back", GAME, 0.3F, (mc, s) -> ClientAudit.Script.tapKey(mc, 70));
      script.waitFor("swapped_back", GAME, 0.4F, 4.0F, mc -> mc.player.getOffhandItem().is(Items.SHIELD));
      script.action("look_down", GAME, 0.1F, (mc, s) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.player.setXRot(90.0F);
      });
      script.action("pick_block", GAME, 0.6F, (mc, s) -> KeyMapping.click(mc.options.keyPickItem.getKey()));
      script.check("pick_block_picks_stack", GAME, 1.2F, mc -> hand(mc) == 6);
      script.waitFor("resting", GAME, 4.5F, 20.0F, mc -> CloverHudLayers.inputs() != null && CloverHudLayers.inputs().resting());
      script.action("idle_start", GAME, 1.0F, (mc, s) -> {
         this.framesAt = this.frames;
         this.uploadsAt = CloverUiTexture.totalUploads();
      });
      script.waitFor("idle_100_frames", GAME, 0.1F, 30.0F, mc -> this.frames - this.framesAt >= 100);
      script.check("no_uploads_idle", GAME, 0.0F, mc -> CloverUiTexture.totalUploads() == this.uploadsAt);
      script.action("indicator", GAME, 0.1F, (mc, s) -> {
         mc.player.setXRot(-20.0F);
         mc.options.attackIndicator().set(AttackIndicatorStatus.HOTBAR);
         hand(mc, 0);
      });
      script.optionalCapture("belt_indicator", GAME, 0.3F);
      script.action("indicator_off", GAME, 1.5F, (mc, s) -> {
         mc.options.attackIndicator().set(AttackIndicatorStatus.CROSSHAIR);
         hand(mc, 8);
      });
      script.waitFor("hand_tag_gone", GAME, 2.0F, 5.0F, mc -> BaseBar.bar().hand() == 8 && BaseBar.bar().tags().isEmpty());
      script.action("z_in", GAME, 2.0F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.optionalCapture("belt_opening", GAME, 2.5F);
      script.check("battle_on_belt", GAME, 3.2F, mc -> BattleMode.on() && BaseBar.shown() && hand(mc) == 8 && BaseBar.bar().open() == 6);
      script.check("leave_cue", GAME, 3.2F, mc -> BaseBar.bar().tags().size() == 2);
      script.capture("belt_battle", GAME, 3.3F);
      script.action("battle_key_1", GAME, 3.5F, (mc, s) -> ClientAudit.Script.tapKey(mc, 49));
      script.check("battle_key_picks_hand", GAME, 3.8F, mc -> hand(mc) == 0 && BattleMode.on() && BaseBar.bar().lmb().icon().equals("base_strike"));
      script.action("battle_wheel", GAME, 3.9F, (mc, s) -> UiPortScenario.scroll(mc, 1.0));
      script.check("battle_wheel_wraps", GAME, 4.2F, mc -> hand(mc) == 8 && BattleMode.on());
      script.action("left_click", GAME, 4.6F, (mc, s) -> {
         hand(mc, 8);
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      script.waitFor(
         "brawl_on_plate",
         GAME,
         4.6F,
         4.0F,
         mc -> CloverMeleeCombo.state(mc.player).active(mc.level.getGameTime())
            && BaseBar.bar().lmb().icon().equals("base_brawl")
            && BaseBar.bar().lmb().pips() == 1
      );
      script.capture("belt_brawl", GAME, 0.0F);
      script.action("sword", GAME, 1.5F, (mc, s) -> hand(mc, 0));
      script.action("sword_swing", GAME, 2.5F, (mc, s) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      script.waitFor("strike_cooldown_on_plate", GAME, 2.5F, 3.0F, mc -> BaseBar.bar().lmb().done() != null && mc.player.getAttackStrengthScale(0.0F) < 1.0F);
      script.optionalCapture("belt_strike", GAME, 0.1F);
      script.action("pearl", GAME, 1.0F, (mc, s) -> {
         hand(mc, 5);
         mc.player.setXRot(-85.0F);
      });
      script.action("right_click", GAME, 1.4F, (mc, s) -> KeyMapping.click(mc.options.keyUse.getKey()));
      script.waitFor(
         "pearl_cooldown",
         GAME,
         1.4F,
         3.0F,
         mc -> BaseBar.bar().items().get(5) != null && BaseBar.bar().items().get(5).cooldown() != null && BaseBar.bar().items().get(5).count() == 15
      );
      script.capture("belt_cooldown", GAME, 0.1F);
      script.check("cooldown_captured", GAME, 0.2F, mc -> mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem()));
      script.action("open_inventory", GAME, 1.0F, (mc, s) -> mc.gui.setScreen(new InventoryScreen(mc.player)));
      script.check("inventory_ends_battle", InventoryScreen.class, 0.4F, mc -> !BattleMode.on() && BaseBar.shown());
      script.key("close_inventory", InventoryScreen.class, 0.6F, 256);
      script.action("z_in_again", GAME, 1.5F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.waitFor("battle_again", GAME, 1.6F, 3.0F, mc -> BattleMode.on());
      script.action("z_out", GAME, 2.6F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.waitFor("z_leaves", GAME, 2.7F, 3.0F, mc -> !BattleMode.on());
      script.check("belt_closed", GAME, 1.2F, mc -> BaseBar.shown() && BaseBar.bar().open() == 0);
      script.command("restage", GAME, 1.3F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 0");
      script.command(
         "summon_horse",
         GAME,
         1.6F,
         "execute as @p at @s run summon minecraft:horse ~2 ~ ~ {Tame:1b,NoAI:1b,Tags:[\"clover_qa_horse\"],equipment:{saddle:{id:\"minecraft:saddle\",count:1}}}"
      );
      script.command("mount_horse", GAME, 2.0F, "ride @p mount @e[type=minecraft:horse,tag=clover_qa_horse,limit=1]");
      script.waitFor("riding", GAME, 2.2F, 8.0F, mc -> mc.player.jumpableVehicle() != null);
      script.action("reset_layers_horse", GAME, 0.3F, (mc, s) -> {
         this.drawn.clear();
         this.jumpBarLift = 0.0F;
      });
      script.check(
         "jump_bar_clear_of_belt",
         GAME,
         1.0F,
         mc -> this.count(VanillaGuiLayers.CONTEXTUAL_INFO_BAR) > 0
            && (mc.getWindow().getGuiScaledHeight() - 24 - this.jumpBarLift) * mc.getWindow().getGuiScale() <= BaseBar.drawn()[1]
      );
      script.capture("belt_horse", GAME, 1.1F);
      script.command("dismount", GAME, 1.3F, "ride @p dismount");
      script.command("remove_horse", GAME, 1.5F, "kill @e[type=minecraft:horse,tag=clover_qa_horse]");
      script.action("flat_hand", GAME, 1.8F, (mc, s) -> {
         hand(mc, 2);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
      });
      script.waitFor("texel_2", GAME, 1.9F, 5.0F, mc -> UiPortScenario.texel(mc) == 2);

      for (int i = 0; i < GUI_SCALES.length; i++) {
         int gs = GUI_SCALES[i];
         String name = gs == 0 ? "auto" : String.valueOf(gs);
         script.action("gui_scale_" + name, GAME, 3.0F + i * 1.0F, (mc, s) -> mc.options.guiScale().set(gs));
         script.action("probe_" + name, GAME, 3.6F + i * 1.0F, (mc, s) -> {
            this.probes.add(BaseBar.drawn());
            s.log("GUI scale " + name + " (" + mc.getWindow().getGuiScale() + "): belt x, y, t = " + Arrays.toString(BaseBar.drawn()));
         });
         script.capture("belt_1080_gui_" + name, GAME, 3.7F + i * 1.0F);
      }

      script.check(
         "same_px_at_every_gui_scale",
         GAME,
         8.2F,
         mc -> this.probes.size() == GUI_SCALES.length
            && this.probes.get(0)[2] == 2
            && this.probes.stream().allMatch(p -> Arrays.equals(p, this.probes.get(0)))
      );
      script.action("window_854", GAME, 8.3F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), 854, 480));
      script.waitFor("texel_1", GAME, 8.4F, 5.0F, mc -> mc.getWindow().getWidth() == 854);
      script.command("obsidian", GAME, 0.1F, "item replace entity @a hotbar.5 with minecraft:obsidian 64");
      script.command("black_concrete", GAME, 0.1F, "item replace entity @a hotbar.6 with minecraft:black_concrete 32");
      script.command("coal_offhand", GAME, 0.1F, "item replace entity @a weapon.offhand with minecraft:coal_block 12");
      script.capture("belt_854", GAME, 0.6F);
      script.action("dark_hand", GAME, 0.6F, (mc, s) -> hand(mc, 4));
      script.capture("belt_854_dark_hand", GAME, 0.75F);
      script.action("dark_hand_back", GAME, 0.75F, (mc, s) -> hand(mc, 2));
      script.action("z_854", GAME, 0.8F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.capture("belt_854_battle", GAME, 2.2F);
      script.action("z_854_out", GAME, 2.4F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.action("window_restore", GAME, 2.6F, (mc, s) -> {
         mc.options.guiScale().set(this.savedGuiScale);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight);
      });
      script.waitFor("window_restored", GAME, 2.7F, 5.0F, mc -> mc.getWindow().getScreenWidth() == this.savedWidth && !BattleMode.on());

      for (String id : BOOKS) {
         give(script, "give_" + id, 8, id);
         script.waitFor(
            "belt_with_" + id,
            GAME,
            0.6F,
            8.0F,
            mc -> BaseBar.shown() && BaseBar.bar().book() != null && BaseBar.bar().book().id().equals(MoveBarPaint.look(id).id())
         );
         script.check("not_locked_" + id, GAME, 0.3F, mc -> BaseBar.bar().tags().stream().noneMatch(t -> t.at() == -3));
         script.capture("book_calm_" + id, GAME, 0.4F);
         script.action("watch_" + id, GAME, 0.5F, (mc, s) -> {
            this.drawn.clear();
            this.watching = true;
            this.badFrames = this.watched = 0;
         });
         script.action("z_" + id, GAME, 0.6F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
         script.waitFor("battle_" + id, GAME, 0.6F, 3.0F, mc -> BattleMode.on() && hand(mc) == 8 && !BaseBar.shown());
         script.optionalCapture("book_opening_" + id, GAME, 0.1F);
         script.capture("book_battle_" + id, GAME, 1.3F);
         script.action("z_out_" + id, GAME, 1.4F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
         script.waitFor("left_" + id, GAME, 1.5F, 3.0F, mc -> !BattleMode.on() && hand(mc) == 2 && BaseBar.shown());
         script.check("hand_over_" + id, GAME, 0.3F, mc -> {
            this.watching = false;
            return this.watched > 20 && this.badFrames == 0 && this.count(VanillaGuiLayers.HOTBAR) == 0;
         });
      }

      script.action("clear_book_slot", GAME, 0.4F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.getInventory().setItem(8, ItemStack.EMPTY);
         return null;
      }));
      give(script, "book_in_pack", 20, "magna");
      script.waitFor("pack_book_on_belt", GAME, 0.6F, 8.0F, mc -> BaseBar.bar().book() != null && mc.player.getInventory().getItem(8).isEmpty());
      script.action("z_refused", GAME, 2.5F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.check("refused_over_belt", GAME, 2.8F, mc -> !BattleMode.on() && BattleMode.refusing() && BaseBar.shown());
      script.capture("book_refused", GAME, 2.9F);
      script.action("take_book", GAME, 4.5F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.getInventory().setItem(20, ItemStack.EMPTY);
         return null;
      }));
      script.waitFor("belt_back", GAME, 4.6F, 8.0F, mc -> BaseBar.shown() && BaseBar.bar().book() == null);
      this.liveBar(script);
      script.action("f1", GAME, 0.3F, (mc, s) -> ClientAudit.Script.tapKey(mc, 290));
      script.action("reset_layers_f1", GAME, 0.6F, (mc, s) -> this.drawn.clear());
      script.check("f1_hides", GAME, 1.0F, mc -> mc.gui.hud.isHidden() && !BaseBar.shown() && this.count(VanillaGuiLayers.HOTBAR) == 0);
      script.capture("f1", GAME, 1.1F);
      script.action("f1_back", GAME, 1.3F, (mc, s) -> ClientAudit.Script.tapKey(mc, 290));
      script.action("left_arm", GAME, 1.5F, (mc, s) -> {
         mc.options.mainHand().set(HumanoidArm.LEFT);
         mc.options.broadcastOptions();
      });
      script.waitFor("left_arm_on", GAME, 1.6F, 5.0F, mc -> BaseBar.shown() && mc.player.getMainArm() == HumanoidArm.LEFT);
      script.capture("belt_left_arm", GAME, 0.5F);
      script.action("right_arm", GAME, 0.7F, (mc, s) -> {
         mc.options.mainHand().set(HumanoidArm.RIGHT);
         mc.options.broadcastOptions();
      });
      script.command("accented", GAME, 0.9F, "item replace entity @a hotbar.1 with minecraft:iron_sword[custom_name=\"Épée d'été\"]");
      script.waitFor("accented_synced", GAME, 1.0F, 5.0F, mc -> mc.player.getInventory().getItem(1).getHoverName().getString().startsWith("É"));
      script.action("accented_hand", GAME, 2.8F, (mc, s) -> {
         this.drawn.clear();
         hand(mc, 1);
      });
      script.check("accented_is_vanillas", GAME, 3.2F, mc -> BaseBar.bar().tags().isEmpty() && this.count(VanillaGuiLayers.SELECTED_ITEM_NAME) > 0);
      script.capture("belt_accented_name", GAME, 3.3F);
      script.action("z_before_creative", GAME, 0.3F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.command("creative", GAME, 1.5F, "gamemode creative @a");
      script.waitFor("creative_on", GAME, 1.6F, 5.0F, mc -> mc.player.isCreative());
      script.action("reset_layers_creative", GAME, 0.5F, (mc, s) -> this.drawn.clear());
      script.check("creative_vanilla", GAME, 1.4F, mc -> !BaseBar.shown() && !BattleMode.on() && this.count(VanillaGuiLayers.HOTBAR) > 0);
      script.capture("creative", GAME, 1.5F);
      script.command("survival_again", GAME, 1.7F, "gamemode survival @a");
      script.waitFor("belt_after_creative", GAME, 1.8F, 5.0F, mc -> BaseBar.shown());
      script.action("z_before_death", GAME, 0.5F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.waitFor("battle_before_death", GAME, 0.6F, 3.0F, mc -> BattleMode.on());
      script.command("kill_player", GAME, 0.5F, "kill @a");
      script.action("respawn", DeathScreen.class, 1.0F, (mc, s) -> mc.player.respawn());
      script.waitFor("respawned", GAME, 0.5F, 10.0F, mc -> mc.player.isAlive() && BaseBar.shown());
      script.check("battle_off_after_death", GAME, 1.0F, mc -> !BattleMode.on() && BaseBar.bar().items().stream().allMatch(ix -> ix == null));
      script.check("no_action_bar_text", GAME, 1.1F, mc -> !this.actionBarSeen);
      script.command("leave_creative", GAME, 1.2F, "gamemode creative @a");
      script.command("normal", GAME, 1.2F, "difficulty normal");
      script.done(GAME, 1.5F);
   }

   private void liveBar(ClientAudit.Script script) {
      script.check("default_keys", GAME, 0.1F, mc -> BattleMode.KEY.getDefaultKey().getValue() == 66 && ClientFarming.BASKET.getDefaultKey().getValue() == 90);
      script.action("live_open", GAME, 0.5F, (mc, s) -> {
         hand(mc, 2);
         this.drawn.clear();
         this.watching = true;
         this.badFrames = this.watched = 0;
         ClientAudit.Script.tapKey(mc, BattleMode.KEY);
      });
      script.waitFor("live_belt", GAME, 0.6F, 4.0F, mc -> BattleMode.on() && BaseBar.shown() && BaseBar.bar().open() == 6);
      give(script, "live_book", 8, "magna");
      script.waitFor("live_book_shown", GAME, 0.6F, 5.0F, mc -> book("magna") && open() && hand(mc) == 2);
      script.action("live_wheel", GAME, 0.2F, (mc, s) -> UiPortScenario.scroll(mc, -1.0));
      script.check("live_pick_takes_the_book", GAME, 0.5F, mc -> hand(mc) == 8 && BattleMode.on());
      give(script, "live_swap", 8, "yuno");
      script.waitFor("live_swapped", GAME, 0.6F, 5.0F, mc -> book("yuno") && open() && hand(mc) == 8);
      String page = UiPortScenario.grimoire("yuno").book().moves().get(1).id();
      server(script, "live_lock", p -> p.setData(CloverAttachments.PAGE_LOCKS, new PageLocks("yuno", Set.of(page), Set.of(), List.of(), List.of())));
      script.waitFor("live_locked", GAME, 0.2F, 5.0F, mc -> BattleMode.bar().slots().get(1).tint() == MoveBarPaint.Tint.LOCKED);
      server(script, "live_unlock", p -> p.setData(CloverAttachments.PAGE_LOCKS, new PageLocks("yuno", Set.of(), Set.of(), List.of(), List.of())));
      script.waitFor(
         "live_unlocked",
         GAME,
         0.2F,
         5.0F,
         mc -> BattleMode.bar().slots().get(1).pulse() == 2
            && BattleMode.bar().slots().get(0).pulse() == 0
            && BattleMode.bar().tag() != null
            && BattleMode.bar().tag().at() == 1
      );
      script.capture("live_unlocked", GAME, 0.1F);
      script.waitFor("live_unlocked_prompt", GAME, 0.3F, 5.0F, mc -> prompt(mc, 1));
      server(script, "live_lose", p -> p.getInventory().setItem(8, ItemStack.EMPTY));
      script.waitFor("live_belt_again", GAME, 0.2F, 5.0F, mc -> BattleMode.on() && BaseBar.shown() && hand(mc) == 2);
      script.check("live_hand_overs", GAME, 1.0F, mc -> {
         this.watching = false;
         return this.watched > 100 && this.badFrames == 0 && this.count(VanillaGuiLayers.HOTBAR) == 0;
      });
      script.action("live_out", GAME, 1.1F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      give(script, "live_book_closed", 8, "magna");
      script.waitFor("live_closed", GAME, 1.6F, 5.0F, mc -> !BattleMode.on() && !mc.player.getInventory().getItem(8).isEmpty());
      script.action("live_in", GAME, 1.0F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.waitFor("live_entry_prompt", GAME, 1.1F, 4.0F, mc -> open() && prompt(mc, 0) && BattleMode.bar().slots().get(0).pulse() == 0);
      script.waitFor("live_then_leave_cue", GAME, 0.1F, 5.0F, mc -> BattleMode.bar().tag() != null && BattleMode.bar().tag().at() == -1);
      script.action("live_done", GAME, 0.1F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      server(script, "live_restore", p -> {
         p.getInventory().setItem(8, ItemStack.EMPTY);
         CloverCeremony.qaRestore(p, this.ceremony);
      });
      script.waitFor("live_over", GAME, 1.2F, 5.0F, mc -> !BattleMode.on() && hand(mc) == 2 && BaseBar.shown());
   }

   private static void server(ClientAudit.Script script, String name, Consumer<ServerPlayer> action) {
      script.action(name, GAME, 0.1F, (mc, s) -> HageQa.onServer(mc, p -> {
         action.accept(p);
         return null;
      }));
   }

   private static boolean open() {
      return BattleMode.bar() != null && BattleMode.bar().open() == 6;
   }

   private static boolean book(String id) {
      return BattleMode.on()
         && BattleMode.bookBar()
         && BattleMode.bar() != null
         && BattleMode.bar().look() != null
         && BattleMode.bar().look().id().equals(MoveBarPaint.look(id).id());
   }

   private static String tag() {
      return BattleMode.bar().tag() == null ? null : BattleMode.bar().tag().text();
   }

   private static boolean prompt(Minecraft mc, int page) {
      return ("Press " + BattleMode.slotKeyName(page) + " to cast").equals(tag());
   }

   private static void give(ClientAudit.Script script, String name, int slot, String book) {
      script.action(name, GAME, 0.5F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.getInventory().setItem(slot, new ItemStack(UiPortScenario.grimoire(book)));
         return null;
      }));
   }

   private int count(Identifier layer) {
      return this.drawn.getOrDefault(layer, 0);
   }

   private static int hand(Minecraft mc) {
      return mc.player.getInventory().getSelectedSlot();
   }

   private static void hand(Minecraft mc, int slot) {
      mc.player.getInventory().setSelectedSlot(slot);
   }

   private static Double wear(int i) {
      return BaseBar.bar().items().get(i).wear();
   }

   private static boolean close(Double a, double b) {
      return a != null && Math.abs(a - b) < 1.0E-9;
   }

   private static boolean stacksMatch(Minecraft mc) {
      Inventory inv = mc.player.getInventory();

      for (int i = 0; i < 9; i++) {
         BaseBarPaint.Stack shown = BaseBar.bar().items().get(i);
         if (shown == null ? !inv.getItem(i).isEmpty() : shown.count() != inv.getItem(i).getCount()) {
            return false;
         }
      }

      return true;
   }
}
