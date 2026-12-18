package com.blockclover.client.ui.hud;

import com.blockclover.BlockClover;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.loot.LootRevealScreen;
import com.blockclover.client.party.PartyFrames;
import com.blockclover.client.quest.ProgressCues;
import com.blockclover.client.ui.AlertBadge;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.mixin.HudContextualBarAccessor;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.LevelHolds;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.PlayerMana;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.StatsTable;
import com.mojang.blaze3d.platform.Window;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.contextualbar.ExperienceBar;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.DisplaySlot;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.RenderGuiEvent.Pre;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class CloverHudLayers {
   private static final int VX = 6;
   private static final int VY = 6;
   public static boolean idleFade = false;
   private static final Set<Identifier> HIDDEN_VANILLA = Set.of(
      VanillaGuiLayers.PLAYER_HEALTH, VanillaGuiLayers.FOOD_LEVEL, VanillaGuiLayers.EXPERIENCE_LEVEL, VanillaGuiLayers.ARMOR_LEVEL, VanillaGuiLayers.AIR_LEVEL
   );
   private static final Map<String, String> MATERIALS = Map.of(
      "leather", "leather", "chainmail", "chain", "iron", "iron", "gold", "gold", "diamond", "diamond", "netherite", "netherite"
   );
   private static final EquipmentSlot[] WORN = new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
   private static final String[] LAYERS = new String[]{
      "hot",
      "chip",
      "flash",
      "alarm",
      "icon",
      "ghost0",
      "ghost1",
      "ghost2",
      "ghost3",
      "halo0",
      "halo1",
      "halo2",
      "band_health",
      "band_mana",
      "band_food",
      "band_anti"
   };
   private static final HudVitalsRules.Say SAY = (key, arg) -> arg == null
      ? Component.translatable("blockclover.hud." + key).getString()
      : Component.translatable("blockclover.hud." + key, new Object[]{arg}).getString();
   private static final CloverUiTexture BASE = new CloverUiTexture("hud_vitals");
   private static final CloverUiTexture STATUS_MARKS = new CloverUiTexture("hud_status_marks");
   private static CombatStatusMarks.Row lastMarks = CombatStatusMarks.EMPTY;
   private static int fightingLevelFootprint;
   private static final Map<String, CloverUiTexture> TEXTURES = new HashMap<>();
   private static final HudVitalsRules.Passes PASSES = new HudVitalsRules.Passes();
   private static final int[] DRAWN = new int[3];
   @Nullable
   private static LocalPlayer who;
   @Nullable
   private static HudVitalsRules.Inputs inputs;
   private static HudVitalsRules.Events events;
   private static int settle;
   private static long ticks;
   private static long movedTick;
   private static long combatTick;
   private static double idleAt;
   private static double lastHealth;
   private static double lastMana;
   private static double lastMaxMana;
   private static long lastXpTotal;
   private static int lastLevel;
   private static double lastXpFrac;
   private static int lastHurtMob;
   @Nullable
   private static Vec3 lastPos;
   @Nullable
   private static HudVitalsModel shown;
   @Nullable
   private static HudVitalsModel model;
   @Nullable
   private static HudVitalsRules.Inputs builtIn;
   private static HudVitalsRules.Events builtEvents;
   private static double builtCover;
   private static int builtStep;
   private static boolean builtFlash;
   private static List<HudVitalsRules.Quad> pulse;
   private static boolean tabBoundsCached;
   @Nullable
   private static TabListOverlapRules.RectPx cachedTabBounds;
   public static final long[] DRAWS;

   private CloverHudLayers() {
   }

   public static void register(IEventBus modBus) {
      TabListLayer.register(modBus);
      modBus.addListener(CloverHudLayers::layers);
      NeoForge.EVENT_BUS.addListener(CloverHudLayers::hideVanilla);
      NeoForge.EVENT_BUS.addListener(Post.class, e -> tick());
      NeoForge.EVENT_BUS.addListener(Pre.class, e -> {
         tabBoundsCached = false;
         CloverTexelFrame.syncWindow(Minecraft.getInstance().getWindow());
      });
      NeoForge.EVENT_BUS
         .addListener(net.neoforged.neoforge.client.event.ScreenEvent.Render.Pre.class, e -> CloverTexelFrame.syncWindow(Minecraft.getInstance().getWindow()));
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> {
         tabBoundsCached = false;
         cachedTabBounds = null;
      });
   }

   private static void layers(RegisterGuiLayersEvent event) {
      event.registerAbove(VanillaGuiLayers.HOTBAR, BlockClover.id("hud_vitals"), CloverHudLayers::render);
      event.registerAbove(VanillaGuiLayers.HOTBAR, BlockClover.id("hud_anti_magic"), CloverAntiMagicGauge::render);
   }

   public static boolean hidden() {
      Minecraft mc = Minecraft.getInstance();
      return mc.player == null
         || mc.gameMode == null
         || !mc.gameMode.canHurtPlayer()
         || mc.gui.hud.isHidden()
         || ClientCeremony.active()
         || ClientRevchiCutscene.active();
   }

   public static boolean covered() {
      return LootRevealScreen.current() != null || Minecraft.getInstance().gui.screen() instanceof CustomizeScreen;
   }

   public static boolean tabListOpen() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null || mc.player == null || mc.gui.hud.isHidden()) {
         return false;
      } else if (TabListLayer.qaForcedOpen()) {
         return true;
      } else {
         return !mc.options.keyPlayerList.isDown()
            ? false
            : !mc.isLocalServer()
               || mc.player.connection.getListedOnlinePlayers().size() > 1
               || mc.level.getScoreboard().getDisplayObjective(DisplaySlot.LIST) != null;
      }
   }

   @Nullable
   public static TabListOverlapRules.RectPx tabListBoundsPx() {
      if (!tabListOpen()) {
         return null;
      } else if (tabBoundsCached) {
         return cachedTabBounds;
      } else {
         TabListOverlapRules.RectPx bounds;
         if (TabListLayer.enabled()) {
            bounds = TabListLayer.boundsPx();
         } else {
            Minecraft mc = Minecraft.getInstance();
            Window w = mc.getWindow();
            bounds = mc.gui.hud.getTabList() instanceof TabListBoundsProvider provider
               ? provider.blockclover$tabListBoundsPx(w.getGuiScaledWidth(), w.getGuiScale())
               : null;
         }

         cachedTabBounds = bounds;
         tabBoundsCached = true;
         return bounds;
      }
   }

   public static boolean tabListOverlaps(int left, int top, int right, int bottom) {
      TabListOverlapRules.RectPx tab = tabListBoundsPx();
      return tab != null && TabListOverlapRules.overlaps(tab, new TabListOverlapRules.RectPx(left, top, right, bottom));
   }

   @Nullable
   public static HudVitalsRules.Inputs inputs() {
      return inputs;
   }

   @Nullable
   public static HudVitalsModel paintedVitals() {
      return shown;
   }

   public static List<HudVitalsRules.Quad> pulse() {
      return pulse;
   }

   public static int[] drawn() {
      return (int[])DRAWN.clone();
   }

   public static CloverHudLayers.Rect vitalsRect() {
      return new CloverHudLayers.Rect(6, 6, 236, 80 + fightingLevelFootprint);
   }

   public static CloverAntiMagicGauge.View antiMagicGauge() {
      return CloverAntiMagicGauge.last();
   }

   static double clock() {
      return Util.getMillis() / 1000.0;
   }

   private static void hideVanilla(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
      Identifier name = event.getName();
      if (name.equals(VanillaGuiLayers.CHAT) && Minecraft.getInstance().gui.screen() instanceof CustomizeScreen) {
         event.setCanceled(true);
      } else if (!hidden()) {
         if (HIDDEN_VANILLA.contains(name)) {
            event.setCanceled(true);
         } else if ((name.equals(VanillaGuiLayers.CONTEXTUAL_INFO_BAR) || name.equals(VanillaGuiLayers.CONTEXTUAL_INFO_BAR_BACKGROUND))
            && ((HudContextualBarAccessor)Minecraft.getInstance().gui.hud).blockclover$contextualInfoBar().getSecond() instanceof ExperienceBar) {
            event.setCanceled(true);
         }
      }
   }

   public static void refuseCast() {
      events = new HudVitalsRules.Events(events.hit(), events.cast(), events.xp(), events.levelUp(), HudVitalsRules.Event.at(clock()));
   }

   private static void tick() {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player == null) {
         who = null;
         inputs = null;
         model = null;
         shown = null;
      } else {
         ticks++;
         double now = clock();
         StatsTable table = CloverStats.table();
         PlayerStats stats = CloverStats.stats(player);
         PlayerMana pm = CloverMana.of(player);
         double health = player.getHealth();
         double maxHealth = player.getMaxHealth();
         double mana = pm.current();
         double maxMana = CloverMana.max(player);
         int level = stats.level();
         long need = LevelRules.xpToNext(table, level);
         double xpFrac = need > 0L ? (double)stats.xp() / need : 1.0;
         long xpTotal = LevelRules.xpTotal(table, level) + stats.xp();
         Vec3 pos = player.position();
         if (player != who) {
            who = player;
            events = HudVitalsRules.Events.NONE;
            settle = 40;
            movedTick = combatTick = ticks;
            idleAt = now;
         } else if (settle > 0) {
            settle--;
         } else {
            HudVitalsRules.Events e = events;
            if (health < lastHealth - 0.001) {
               e = new HudVitalsRules.Events(new HudVitalsRules.Event(now, lastHealth / maxHealth, 0L), e.cast(), e.xp(), e.levelUp(), e.refuse());
            }

            if (mana < lastMana - 0.001 && lastMaxMana > 0.0) {
               e = new HudVitalsRules.Events(e.hit(), new HudVitalsRules.Event(now, lastMana / lastMaxMana, 0L), e.xp(), e.levelUp(), e.refuse());
            }

            if (xpTotal > lastXpTotal) {
               boolean up = level > lastLevel;
               if (up) {
                  ProgressCues.request("level_up");
               }

               e = new HudVitalsRules.Events(
                  e.hit(),
                  e.cast(),
                  new HudVitalsRules.Event(now, up ? 0.0 : lastXpFrac, xpTotal - lastXpTotal),
                  up ? HudVitalsRules.Event.at(now) : e.levelUp(),
                  e.refuse()
               );
            }

            events = e;
         }

         if (lastPos == null || pos.distanceToSqr(lastPos) > 1.0E-6) {
            movedTick = ticks;
         }

         if (player.hurtTime > 0 || player.getLastHurtMobTimestamp() != lastHurtMob) {
            combatTick = ticks;
         }

         lastPos = pos;
         lastHurtMob = player.getLastHurtMobTimestamp();
         lastHealth = health;
         lastMana = mana;
         lastMaxMana = maxMana;
         lastXpTotal = xpTotal;
         lastLevel = level;
         lastXpFrac = xpFrac;
         StatsTable.Regen regen = table.regen();
         boolean resting = ticks - movedTick >= regen.restStillSeconds() * 20.0 && ticks - combatTick >= regen.restCombatSeconds() * 20.0;
         List<HudVitalsRules.Worn> worn = new ArrayList<>(4);

         for (EquipmentSlot slot : WORN) {
            worn.add(worn(player.getItemBySlot(slot)));
         }

         int air = player.getAirSupply();
         int airMax = player.getMaxAirSupply();
         inputs = new HudVitalsRules.Inputs(
            CloverStats.derived(player).stage(),
            level,
            LevelHolds.closedAt(table, level, stats.gatesCleared()),
            level >= table.maxLevel(),
            xpFrac,
            stats.unspent(table),
            health,
            maxHealth,
            mana,
            maxMana,
            pm.exhausted(),
            resting,
            CloverStats.derived(player).regenResting(),
            player.getFoodData().getFoodLevel(),
            player.getFoodData().getSaturationLevel(),
            player.getArmorValue(),
            worn,
            air < airMax ? air : null,
            airMax,
            mc.options.keyInventory.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT),
            CloverStats.antiMagic(player),
            (Integer)player.getData(CloverAttachments.FIGHTING_LEVEL)
         );
         if (ticks - combatTick < 20L || HudVitalsRules.busy(inputs, events, now)) {
            idleAt = now;
         }
      }
   }

   @Nullable
   private static HudVitalsRules.Worn worn(ItemStack stack) {
      if (stack.isEmpty()) {
         return null;
      } else {
         Equippable eq = (Equippable)stack.get(DataComponents.EQUIPPABLE);
         String material = eq == null ? null : eq.assetId().map(k -> MATERIALS.get(k.identifier().getPath())).orElse(null);
         CloverUiThemes.Palette hud = CloverUiThemes.hud();
         CloverUiThemes.Tones tones = material != null ? hud.tones("armour." + material) : hud.tones("steel");
         double dur = stack.isDamageableItem() ? 1.0 - (double)stack.getDamageValue() / stack.getMaxDamage() : 1.0;
         return new HudVitalsRules.Worn(tones, dur);
      }
   }

   private static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
      int previousFootprint = fightingLevelFootprint;
      fightingLevelFootprint = 0;
      HudVitalsRules.Inputs in = inputs;
      if (in != null && !hidden() && !covered()) {
         CloverTexelFrame f = CloverTexelFrame.of(Minecraft.getInstance().getWindow());
         if (!tabListOverlaps(6 * f.t(), 6 * f.t(), 242 * f.t(), (86 + previousFootprint) * f.t())) {
            DRAWS[0]++;
            double t = clock();
            double cover = HudVitalsRules.cover(idleFade, HudVitalsRules.busy(in, events, t), idleAt, CloverStats.table().regen().restCombatSeconds(), t);
            int step = HudVitalsRules.step(t);
            boolean flash = HudVitalsRules.iconFlash(events, t);
            if (model == null || !in.equals(builtIn) || !events.equals(builtEvents) || cover != builtCover || step != builtStep || flash != builtFlash) {
               model = HudVitalsRules.model(in, events, t, cover, SAY);
               builtIn = in;
               builtEvents = events;
               builtCover = cover;
               builtStep = step;
               builtFlash = flash;
            }

            HudVitalsModel m = model;
            if (!m.equals(shown) || BASE.id() == null) {
               repaint(m);
               shown = m;
            }

            f.push(g.pose(), -4 * f.t(), -4 * f.t());
            f.probe(g.pose(), DRAWN);
            BASE.draw(g, 0, 0);
            if (m.badge()) {
               AlertBadge.draw(g, 49, HudVitalsPaint.badgeY(m), t);
            }

            PASSES.healthBeat = CloverLowHealthLayer.beat();
            pulse = HudVitalsRules.pulse(m, events, t, PASSES);

            for (HudVitalsRules.Quad q : pulse) {
               int tint = (int)Math.round(q.alpha() * 255.0) << 24 | 16777215;
               TEXTURES.get(q.layer()).draw(g, q.x(), q.y(), q.u(), q.v(), q.w(), q.h(), tint);
            }

            LocalPlayer player = Minecraft.getInstance().player;
            CombatStatusMarks.Row marks = player == null ? CombatStatusMarks.EMPTY : CombatStatusMarks.row(player);
            int extraStrip = HudVitalsPaint.extraStrip(m);
            if (marks.height() > 0) {
               if (STATUS_MARKS.id() == null || !marks.equals(lastMarks)) {
                  CloverTexelSurface strip = new CloverTexelSurface(marks.width(), marks.height());
                  CombatStatusMarks.paint(strip, marks, 0, 0);
                  STATUS_MARKS.upload(strip);
               }

               STATUS_MARKS.draw(g, 10, 90 + extraStrip);
            }

            lastMarks = marks;
            fightingLevelFootprint = extraStrip + marks.height();
            g.pose().popMatrix();
         } else {
            fightingLevelFootprint = previousFootprint;
         }

         PartyFrames.draw(g, f);
      }
   }

   private static void repaint(HudVitalsModel m) {
      CloverTexelSurface s = new CloverTexelSurface(256, HudVitalsPaint.surfaceHeight(m));
      HudVitalsPaint.paintHud(s, m, false);
      HudVitalsPaint.Layers l = HudVitalsPaint.paintPulse(s, m);
      HudVitalsPaint.ditherOut(s, m.cover());
      BASE.upload(s);
      TEXTURES.get("hot").upload(l.hot());
      TEXTURES.get("chip").upload(l.chip());
      TEXTURES.get("flash").upload(l.flash());
      TEXTURES.get("alarm").upload(l.alarm());
      TEXTURES.get("icon").upload(l.icon());

      for (int i = 0; i < 4; i++) {
         TEXTURES.get("ghost" + i).upload(l.ghost().get(i));
      }

      for (int i = 0; i < 3; i++) {
         TEXTURES.get("halo" + i).upload(l.halo().get(i));
      }

      for (String id : HudVitalsPaint.BAND_IDS) {
         CloverUiTexture band = TEXTURES.get("band_" + id);
         if (band.id() == null) {
            band.upload(HudVitalsPaint.paintBand(HudVitalsPaint.ramp(id)[5]));
         }
      }
   }

   static {
      for (String layer : LAYERS) {
         TEXTURES.put(layer, new CloverUiTexture("hud_vitals_" + layer));
      }

      events = HudVitalsRules.Events.NONE;
      builtEvents = HudVitalsRules.Events.NONE;
      pulse = List.of();
      DRAWS = new long[3];
   }

   public record Rect(int x, int y, int w, int h) {
   }
}
