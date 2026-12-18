package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.client.ui.hud.CloverLowHealthLayer;
import com.blockclover.client.ui.hud.HudVitalsRules;
import com.blockclover.client.ui.hud.LowHealthRules;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderGuiEvent.Post;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

public final class LowHealthScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Identifier LAYER = BlockClover.id("low_health");
   private static final String[] LEVELS = new String[]{"25", "15", "10", "05", "half_heart"};
   private static final double[] SHARES = new double[]{0.25, 0.15, 0.1, 0.05, 0.0};
   private final List<Identifier> order = new ArrayList<>();
   private final List<Identifier> frameOrder = new ArrayList<>();
   private int frames;
   private int framesAt;
   private int uploadsAt;
   private boolean pinned;
   private boolean partial;
   private double rimMin;
   private double rimMax;
   private double deepMax;
   private int deepPeak;
   private final double[] haloMin = new double[3];
   private final double[] haloMax = new double[3];
   private final int[] haloPeak = new int[3];
   private final Set<String> layers = new HashSet<>();
   private double hitBefore;
   private final double[] kAt = new double[SHARES.length];
   private int n;
   private int savedWidth;
   private int savedHeight;
   private boolean regen;
   private boolean mobs;
   private double maxBase;
   private double effects;
   private CameraType camera;

   @Override
   public String description() {
      return "Low-health screen edge: threshold, intensity steps, hit surge, heal, max health, death, creative, F1, reduced motion, uploads, layer order";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   private static LowHealthRules.State state() {
      return CloverLowHealthLayer.state();
   }

   @Override
   public void build(ClientAudit.Script script) {
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, Pre.class, e -> this.frameOrder.add(e.getName()));
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         this.order.clear();
         this.order.addAll(this.frameOrder);
         this.frameOrder.clear();
      });
      NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre.class, e -> {
         if (this.pinned) {
            state().u = 0.05;
         }
      });
      NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderFrameEvent.Post.class, e -> {
         this.frames++;
         double env = state().env;
         this.partial |= env > 0.05 && env < 0.95;
         this.rimMin = Math.min(this.rimMin, state().rim);
         this.rimMax = Math.max(this.rimMax, state().rim);
         if (state().deep > this.deepMax) {
            this.deepMax = state().deep;
            this.deepPeak = this.frames;
         }

         for (HudVitalsRules.Quad q : CloverHudLayers.pulse()) {
            this.layers.add(q.layer());
            if (q.layer().startsWith("halo")) {
               int i = q.layer().charAt(4) - '0';
               this.haloMin[i] = Math.min(this.haloMin[i], q.alpha());
               if (q.alpha() > this.haloMax[i]) {
                  this.haloMax[i] = q.alpha();
                  this.haloPeak[i] = this.frames;
               }
            }
         }
      });
      script.command("easy", GAME, 0.4F, "difficulty easy");
      script.command("clear_mobs", GAME, 0.5F, "kill @e[type=!minecraft:player]");
      script.command("stage", GAME, 0.6F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 -8");
      script.command("noon", GAME, 0.6F, "time set noon");
      script.command("weather", GAME, 0.6F, "weather clear");
      script.command("survival", GAME, 0.7F, "gamemode survival @a");
      script.command("clear", GAME, 0.7F, "clear @a");
      script.command("snow", GAME, 0.7F, "fill -24 -61 -24 56 -61 56 minecraft:snow_block");
      script.action("rules", GAME, 0.8F, (mc, s) -> {
         this.camera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         this.effects = (Double)mc.options.screenEffectScale().get();
         mc.options.screenEffectScale().set(1.0);
         this.savedWidth = mc.getWindow().getScreenWidth();
         this.savedHeight = mc.getWindow().getScreenHeight();
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
         HageQa.onServer(mc, p -> {
            GameRules rules = p.level().getGameRules();
            this.regen = (Boolean)rules.get(GameRules.NATURAL_HEALTH_REGENERATION);
            this.mobs = (Boolean)rules.get(GameRules.SPAWN_MOBS);
            rules.set(GameRules.NATURAL_HEALTH_REGENERATION, false, p.level().getServer());
            rules.set(GameRules.SPAWN_MOBS, false, p.level().getServer());
            this.maxBase = p.getAttribute(Attributes.MAX_HEALTH).getBaseValue();
            p.setHealth(p.getMaxHealth());
            return null;
         });
      });
      this.wait(script, "window_1080p", 8.0F, mc -> texel(mc) == 2 && !CloverHudLayers.hidden() && CloverHudLayers.inputs() != null);
      this.health(script, "above_line", 0.25, 0.4);
      this.pause(script, "above_line_held", 1.2F);
      script.action("above_line_mark", GAME, 0.05F, (mc, s) -> this.sample());
      this.pause(script, "above_line_window", 0.5F);
      script.check(
         "nothing_above_25",
         GAME,
         0.05F,
         mc -> !low(mc)
            && mc.player.getHealth() < mc.player.getMaxHealth() * 0.25 + 0.5
            && state().env == 0.0
            && CloverLowHealthLayer.quads() == 0
            && this.layers.contains("halo0")
            && !this.layers.contains("icon")
      );
      script.action("mark_fade_in", GAME, 0.05F, (mc, s) -> this.partial = false);
      this.health(script, "at_25", 0.25, 0.0);
      this.wait(script, "shown_at_25", 5.0F, mc -> low(mc) && state().env >= 1.0);
      script.check("faded_in_not_popped", GAME, 0.05F, mc -> this.partial);
      script.check("no_vines_at_25", GAME, 0.05F, mc -> state().k < 0.08 && CloverLowHealthLayer.quads() >= 2 && CloverLowHealthLayer.quads() <= 3);
      script.check("beat_clock_runs", GAME, 0.05F, mc -> CloverLowHealthLayer.beat() >= 0.0 && CloverLowHealthLayer.beat() < LowHealthRules.period(0.0));
      script.check(
         "layer_order",
         GAME,
         0.1F,
         mc -> {
            int at = this.order.indexOf(LAYER);
            boolean first = at >= 0
               && at < this.order.indexOf(VanillaGuiLayers.CAMERA_OVERLAYS)
               && at < this.order.indexOf(VanillaGuiLayers.CROSSHAIR)
               && at < this.order.indexOf(VanillaGuiLayers.CHAT)
               && at < this.order.indexOf(BlockClover.id("hud_vitals"));

            for (int i = 0; i < at; i++) {
               first &= !this.order.get(i).getNamespace().equals("blockclover");
            }

            return first;
         }
      );
      script.action(
         "log_order",
         GAME,
         0.1F,
         (mc, s) -> s.log(
            "layers: "
               + this.order
               + "; health "
               + mc.player.getHealth()
               + " / "
               + mc.player.getMaxHealth()
               + ", fade "
               + state().env
               + ", k "
               + state().k
               + ", quads "
               + CloverLowHealthLayer.quads()
         )
      );
      this.levels(script, "bright", true);
      script.check(
         "stronger_each_level",
         GAME,
         0.05F,
         mc -> this.kAt[0] < 0.02
            && this.kAt[1] > 0.2
            && this.kAt[2] > this.kAt[1] + 0.15
            && this.kAt[3] > this.kAt[2] + 0.15
            && this.kAt[4] > this.kAt[3] + 0.1
            && this.kAt[4] > 0.99
      );
      script.check("no_vines_near_death", GAME, 0.05F, mc -> CloverLowHealthLayer.quads() == 3);
      script.check("beat_quicker_near_death", GAME, 0.05F, mc -> LowHealthRules.period(state().k) < 0.8);
      this.health(script, "steady_05", 0.05, 0.0);
      this.pause(script, "steady_settle", 2.5F);
      script.action("steady_mark", GAME, 0.05F, (mc, s) -> {
         this.framesAt = this.frames;
         this.uploadsAt = CloverUiTexture.totalUploads();
      });
      this.wait(script, "steady_100_frames", 30.0F, mc -> this.frames - this.framesAt >= 100);
      script.check("no_uploads_while_steady", GAME, 0.0F, mc -> CloverUiTexture.totalUploads() == this.uploadsAt && CloverLowHealthLayer.quads() > 0);
      script.action("effects_off", GAME, 0.05F, (mc, s) -> mc.options.screenEffectScale().set(0.0));
      this.pause(script, "effects_off_settle", 0.3F);
      script.action("still_mark", GAME, 0.05F, (mc, s) -> this.sample());
      this.pause(script, "still_window", 1.6F);
      script.check("steady_with_reduced_motion", GAME, 0.0F, mc -> this.rimMax - this.rimMin < 0.002 && this.rimMin > 0.2);
      script.action("effects_on", GAME, 0.05F, (mc, s) -> {
         mc.options.screenEffectScale().set(1.0);
         this.sample();
      });
      this.pause(script, "beat_window", 1.6F);
      script.check("beats_at_full_motion", GAME, 0.0F, mc -> this.rimMax - this.rimMin > 0.05);
      script.action(
         "log_peaks",
         GAME,
         0.0F,
         (mc, s) -> s.log(
            "peak frames: edge " + this.deepPeak + ", health bar " + this.haloPeak[0] + "; health halo " + this.haloMin[0] + " to " + this.haloMax[0]
         )
      );
      script.check("bar_and_edge_peak_together", GAME, 0.0F, mc -> this.deepPeak == this.haloPeak[0] && this.haloMax[0] - this.haloMin[0] > 0.4);
      script.command("pumpkin", GAME, 0.05F, "item replace entity @a armor.head with minecraft:carved_pumpkin");
      this.pause(script, "pumpkin_worn", 1.0F);
      script.capture("low_pumpkin", GAME, 0.04F);
      script.command("pumpkin_off", GAME, 0.05F, "clear @a");
      script.command("snow_biome", GAME, 0.1F, "fillbiome 0 -64 0 31 -33 31 minecraft:snowy_plains");
      script.command("snowing", GAME, 0.1F, "weather rain");
      this.pause(script, "snow_falls", 6.0F);
      script.capture("low_snow_biome", GAME, 0.04F);
      script.command("plains_back", GAME, 0.05F, "fillbiome 0 -64 0 31 -33 31 minecraft:plains");
      script.command("snow_stops", GAME, 0.1F, "weather clear");
      script.command("snow_swept", GAME, 0.15F, "fill 0 -60 0 31 -60 31 minecraft:air replace minecraft:snow");
      this.health(script, "before_hit", 0.2, 0.0);
      this.pause(script, "before_hit_settle", 1.2F);
      script.action("hit", GAME, 0.05F, (mc, s) -> {
         this.hitBefore = state().hitAt;
         HageQa.onServer(mc, p -> p.hurtServer(p.level(), p.damageSources().generic(), 1.0F));
      });
      this.wait(script, "surge_on_hit", 3.0F, mc -> state().hitAt > this.hitBefore);
      script.optionalCapture("low_hit_surge", GAME, 0.08F);
      script.check("still_low_after_hit", GAME, 0.1F, LowHealthScenario::low);
      script.action("mark_heal", GAME, 0.1F, (mc, s) -> this.partial = false);
      this.health(script, "heal", 1.0, 0.0);
      this.wait(script, "gone_after_heal", 5.0F, mc -> state().env == 0.0 && CloverLowHealthLayer.quads() == 0);
      script.check("faded_out_not_cut", GAME, 0.05F, mc -> this.partial);
      script.action("idle_mark", GAME, 0.05F, (mc, s) -> this.sample());
      this.pause(script, "idle_window", 7.0F);
      script.action(
         "log_idle", GAME, 0.0F, (mc, s) -> s.log("idle halos " + Arrays.toString(this.haloMin) + " to " + Arrays.toString(this.haloMax) + ", " + this.layers)
      );
      script.check(
         "idle_breath_varies",
         GAME,
         0.0F,
         mc -> this.haloMax[0] - this.haloMin[0] > 0.35 && this.haloMax[1] - this.haloMin[1] > 0.35 && this.haloMax[2] - this.haloMin[2] > 0.35
      );
      script.check("idle_bands_run", GAME, 0.0F, mc -> this.layers.containsAll(List.of("band_health", "band_mana", "band_food")));
      this.food(script, "hungry", 4);
      this.wait(script, "hungry_shown", 4.0F, mc -> CloverHudLayers.inputs().food() == 4);
      this.pause(script, "hungry_settle", 0.3F);
      script.action("hungry_mark", GAME, 0.0F, (mc, s) -> this.sample());
      this.pause(script, "hungry_window", 3.2F);
      script.action("log_hungry", GAME, 0.0F, (mc, s) -> s.log("hungry halos " + Arrays.toString(this.haloMin) + " to " + Arrays.toString(this.haloMax)));
      script.check("hunger_heartbeat_kicks", GAME, 0.0F, mc -> this.haloMax[2] > 0.7 && this.haloMin[2] < 0.35 && this.layers.contains("icon"));
      this.food(script, "fed", 20);
      this.health(script, "low_for_max", 0.25, 0.0);
      this.wait(script, "shown_for_max", 5.0F, mc -> state().env >= 1.0);
      script.action("halve_max", GAME, 0.05F, (mc, s) -> {
         this.partial = false;
         HageQa.onServer(mc, p -> {
            p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(this.maxBase - p.getMaxHealth() / 2.0F);
            return null;
         });
      });
      this.wait(script, "gone_after_max_change", 6.0F, mc -> !low(mc) && mc.player.getHealth() < mc.player.getMaxHealth() && state().env == 0.0);
      script.check("max_change_faded", GAME, 0.05F, mc -> this.partial);
      script.action("restore_max", GAME, 0.05F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(this.maxBase);
         return null;
      }));
      this.health(script, "low_for_modes", 0.1, 0.0);
      this.wait(script, "shown_for_modes", 5.0F, mc -> state().env >= 1.0);
      script.command("creative", GAME, 0.05F, "gamemode creative @a");
      this.wait(script, "hidden_in_creative", 4.0F, mc -> CloverHudLayers.hidden() && CloverLowHealthLayer.quads() == 0 && state().env == 0.0);
      script.command("survival_again", GAME, 0.05F, "gamemode survival @a");
      this.wait(script, "back_in_survival", 5.0F, mc -> state().env >= 1.0);
      script.action("f1", GAME, 0.05F, (mc, s) -> mc.gui.hud.toggle());
      this.wait(script, "hidden_with_f1", 3.0F, mc -> CloverLowHealthLayer.quads() == 0 && state().env == 0.0);
      script.action("f1_back", GAME, 0.05F, (mc, s) -> mc.gui.hud.toggle());
      this.wait(script, "back_after_f1", 5.0F, mc -> state().env >= 1.0);
      script.command("hall", GAME, 0.05F, "fill 9 -61 9 23 -54 23 minecraft:deepslate_bricks hollow");
      script.command("hall_lamp", GAME, 0.1F, "setblock 16 -55 21 minecraft:lantern[hanging=true]");
      this.pause(script, "hall_built", 1.5F);
      this.levels(script, "dark", false);
      script.command("hall_gone", GAME, 0.05F, "fill 9 -60 9 23 -54 23 minecraft:air");
      script.command("grass_back", GAME, 0.1F, "fill -24 -61 -24 56 -61 56 minecraft:grass_block");
      script.command("midnight", GAME, 0.15F, "time set midnight");
      this.pause(script, "night_falls", 2.5F);
      this.levels(script, "night", false);
      script.command("noon_again", GAME, 0.05F, "time set noon");
      this.window(script, "854x480", 854, 480);
      this.window(script, "3440x1440", 3440, 1440);
      script.action("window_back", GAME, 0.05F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080));
      this.wait(script, "window_back_1080p", 8.0F, mc -> mc.getWindow().getWidth() == 1920);
      script.action("die", GAME, 0.3F, (mc, s) -> {
         this.partial = false;
         HageQa.onServer(mc, p -> p.hurtServer(p.level(), p.damageSources().generic(), 1000.0F));
      });
      script.waitFor("gone_on_death", DeathScreen.class, 0.2F, 6.0F, mc -> state().env == 0.0 && CloverLowHealthLayer.quads() == 0);
      script.check("death_faded", DeathScreen.class, 0.05F, mc -> this.partial);
      script.capture("low_death_screen", DeathScreen.class, 0.3F);
      script.action("respawn", DeathScreen.class, 0.5F, (mc, s) -> mc.player.respawn());
      this.wait(script, "respawned", 10.0F, mc -> mc.player.isAlive() && CloverHudLayers.inputs() != null && !CloverHudLayers.hidden());
      this.pause(script, "after_respawn", 1.5F);
      script.check("nothing_after_respawn", GAME, 0.05F, mc -> !low(mc) && state().env == 0.0 && CloverLowHealthLayer.quads() == 0);
      script.capture("low_respawned", GAME, 0.1F);
      script.action("restore", GAME, 0.3F, (mc, s) -> {
         mc.options.screenEffectScale().set(this.effects);
         mc.options.setCameraType(this.camera);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight);
         HageQa.onServer(mc, p -> {
            GameRules rules = p.level().getGameRules();
            rules.set(GameRules.NATURAL_HEALTH_REGENERATION, this.regen, p.level().getServer());
            rules.set(GameRules.SPAWN_MOBS, this.mobs, p.level().getServer());
            p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(this.maxBase);
            return null;
         });
      });
      script.command("tp_back", GAME, 0.4F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 0");
      script.done(GAME, 1.2F);
   }

   private void levels(ClientAudit.Script script, String backdrop, boolean record) {
      for (int i = 0; i < SHARES.length; i++) {
         int at = i;
         this.health(script, backdrop + "_" + LEVELS[i], SHARES[i], 0.0);
         this.pause(script, backdrop + "_" + LEVELS[i] + "_settle", 1.6F);
         script.check(backdrop + "_" + LEVELS[i] + "_shown", GAME, 0.02F, mc -> {
            if (record) {
               this.kAt[at] = state().k;
            }

            return low(mc) && state().env >= 1.0 && CloverLowHealthLayer.quads() > 0;
         });
         script.action(backdrop + "_" + LEVELS[i] + "_pin", GAME, 0.05F, (mc, s) -> this.pinned = true);
         script.capture("low_" + backdrop + "_" + LEVELS[i], GAME, 0.25F);
         script.action(backdrop + "_" + LEVELS[i] + "_unpin", GAME, 0.5F, (mc, s) -> this.pinned = false);
      }
   }

   private void window(ClientAudit.Script script, String name, int w, int h) {
      this.health(script, "low_" + name, 0.05, 0.0);
      script.action("window_" + name, GAME, 0.1F, (mc, s) -> {
         this.uploadsAt = CloverUiTexture.totalUploads();
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h);
      });
      this.pause(script, "window_" + name + "_settle", 2.5F);
      script.action(
         "window_" + name + "_size",
         GAME,
         0.02F,
         (mc, s) -> {
            boolean got = mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h;
            s.log(
               "window "
                  + name
                  + ": "
                  + mc.getWindow().getWidth()
                  + " x "
                  + mc.getWindow().getHeight()
                  + ", texel "
                  + texel(mc)
                  + (got ? "" : " (NOT the size asked for: not covered)")
            );
            if (CloverUiTexture.totalUploads() <= this.uploadsAt || state().env < 1.0) {
               s.fail("window " + name + ": the veil was not repainted for the new window");
            }
         }
      );
      script.capture("low_window_" + name, GAME, 0.04F);
   }

   private void health(ClientAudit.Script script, String name, double share, double plus) {
      script.action("health_" + name + "_" + this.n++, GAME, 0.05F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.setHealth(share <= 0.0 ? 1.0F : (float)(p.getMaxHealth() * share + plus));
         return null;
      }));
   }

   private void food(ClientAudit.Script script, String name, int level) {
      script.action("food_" + name, GAME, 0.05F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.getFoodData().setFoodLevel(level);
         return null;
      }));
   }

   private void wait(ClientAudit.Script script, String name, float max, Predicate<Minecraft> until) {
      script.waitFor(name, GAME, 0.05F, max, until);
   }

   private void pause(ClientAudit.Script script, String name, float seconds) {
      script.waitFor(name, GAME, seconds, 1.0F, mc -> true);
   }

   private void sample() {
      this.rimMin = Double.MAX_VALUE;
      this.rimMax = this.deepMax = -1.0;
      Arrays.fill(this.haloMin, Double.MAX_VALUE);
      Arrays.fill(this.haloMax, -1.0);
      this.layers.clear();
   }

   private static boolean low(Minecraft mc) {
      return LowHealthRules.low(mc.player.getHealth(), mc.player.getMaxHealth());
   }

   private static int texel(Minecraft mc) {
      return CloverTexelFrame.texel(mc.getWindow().getWidth(), mc.getWindow().getHeight());
   }
}
