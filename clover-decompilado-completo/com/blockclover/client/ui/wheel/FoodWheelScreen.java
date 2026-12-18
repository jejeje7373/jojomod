package com.blockclover.client.ui.wheel;

import com.blockclover.BlockClover;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.hud.HudVitalsRules;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.sound.StatSheetSounds;
import com.blockclover.farming.FarmCatalog;
import com.blockclover.farming.FoodCooldowns;
import com.blockclover.farming.FoodWheelRules;
import com.blockclover.network.EatFoodPayload;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.network.FarmStatePayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.SuspiciousStewEffects;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.consume_effects.ConsumeEffect;
import net.minecraft.world.item.consume_effects.TeleportRandomlyConsumeEffect;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.neoforged.neoforge.client.event.InputEvent.Key;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start;
import org.jspecify.annotations.Nullable;

@EventBusSubscriber(
   modid = "blockclover",
   value = {Dist.CLIENT}
)
public final class FoodWheelScreen extends Screen {
   private static final String K = "blockclover.food_wheel.";
   private static final int OPEN_MS = 140;
   private static final int FADE_MS = 110;
   private static final int GLOW_MS = 24;
   private static final CloverUiTexture RING = new CloverUiTexture("food_wheel");
   private static final CloverUiTexture MARKS = new CloverUiTexture("food_wheel_marks");
   @Nullable
   private static FoodWheelPaint.Model painted;
   private static long closedAt = Long.MIN_VALUE;
   private static int eatWait;
   private static boolean eatHeld;
   private static boolean ownUse;
   @Nullable
   private static KeyMapping pressed;
   private static long pressedAt;
   @Nullable
   private static KeyEvent repeated;
   @Nullable
   private static FoodWheelRules.Food last;
   private static List<FoodWheelRules.Food> order = List.of();
   private static List<FoodWheelRules.Food> asked = List.of();
   private final KeyMapping key;
   private final boolean[] moving;
   private IKeyConflictContext[] contexts = new IKeyConflictContext[0];
   private final long openedAt = Util.getMillis();
   private List<FoodWheelRules.Entry> entries = List.of();
   private int selected = -1;
   private int page;
   private long selectedAt;

   private FoodWheelScreen(KeyMapping key, boolean[] moving) {
      super(Component.translatable("blockclover.food_wheel.title"));
      this.key = key;
      this.moving = moving;
   }

   private static boolean canOpen(Minecraft mc) {
      LocalPlayer p = mc.player;
      return p != null
         && mc.gameMode != null
         && mc.gameMode.canHurtPlayer()
         && p.isAlive()
         && mc.gui.screen() == null
         && QuestClientModel.dialogue() == null
         && !ClientCeremony.active()
         && !ClientRevchiCutscene.active()
         && p.containerMenu == p.inventoryMenu;
   }

   public static void press(KeyMapping key) {
      if (pressed == null && (repeated == null || !key.matches(repeated)) && canOpen(Minecraft.getInstance())) {
         pressed = key;
         pressedAt = Util.getMillis();
      }
   }

   @SubscribeEvent
   static void onKey(Key event) {
      repeated = event.getAction() == 2 ? event.getKeyEvent() : null;
   }

   private static void tapOrHold(Minecraft mc) {
      if (pressed != null) {
         KeyMapping key = pressed;
         if (!canOpen(mc)) {
            pressed = null;
         } else if (!key.isDown()) {
            pressed = null;
            tap(mc.player);
         } else if (Util.getMillis() - pressedAt >= 180L) {
            pressed = null;
            open(mc, key);
         }
      }
   }

   private static void tap(LocalPlayer p) {
      if (!busy(p)) {
         List<FoodWheelRules.Entry> entries = build(p);
         int i = FoodWheelRules.tapPick(entries, last, order, e -> preview(p, e, false).block() == FoodWheelRules.Block.NONE, e -> risky(p, e));
         if (i < 0) {
            i = FoodWheelRules.tapPick(entries, null, List.of(), e -> true, e -> risky(p, e));
         }

         if (i >= 0) {
            request(p, entries.get(i));
         } else {
            ClientFarming.say(p.level(), "wheel_none");
         }
      }
   }

   private static boolean risky(LocalPlayer p, FoodWheelRules.Entry e) {
      if (e.basket()) {
         return false;
      } else {
         ItemStack stack = p.getInventory().getItem(e.slot());
         if (!stack.is(Items.GOLDEN_APPLE) && !stack.is(Items.ENCHANTED_GOLDEN_APPLE)) {
            for (ConsumeEffect effect : ((Consumable)stack.get(DataComponents.CONSUMABLE)).onConsumeEffects()) {
               if (effect instanceof TeleportRandomlyConsumeEffect
                  || effect instanceof ApplyStatusEffectsConsumeEffect apply && apply.effects().stream().anyMatch(i -> harms(i.getEffect()))) {
                  return true;
               }
            }

            SuspiciousStewEffects stew = (SuspiciousStewEffects)stack.get(DataComponents.SUSPICIOUS_STEW_EFFECTS);
            return stew != null && stew.effects().stream().anyMatch(i -> harms(i.effect()));
         } else {
            return true;
         }
      }
   }

   private static boolean harms(Holder<MobEffect> effect) {
      return ((MobEffect)effect.value()).getCategory() == MobEffectCategory.HARMFUL;
   }

   private static FoodWheelRules.Preview preview(LocalPlayer p, FoodWheelRules.Entry e, boolean busy) {
      return FoodWheelRules.preview(
         e, p.getFoodData().getFoodLevel(), p.getFoodData().getSaturationLevel(), p.getHealth(), p.getMaxHealth(), busy, FoodCooldowns.cooling(p, stack(p, e))
      );
   }

   private static ItemStack stack(LocalPlayer p, FoodWheelRules.Entry e) {
      return e.basket() ? FoodCooldowns.stack(e.id()) : p.getInventory().getItem(e.slot());
   }

   public static void noteOrder() {
      LocalPlayer p = Minecraft.getInstance().player;
      if (p != null) {
         asked = build(p).stream().map(FoodWheelRules.Entry::food).toList();
      }
   }

   public static void ate(FoodWheelRules.Food food) {
      last = food;
      order = asked;
   }

   @SubscribeEvent
   static void onUseStart(Start event) {
      if (event.getEntity() instanceof LocalPlayer && event.getItem().has(DataComponents.FOOD)) {
         noteOrder();
      }
   }

   @SubscribeEvent
   static void onUseFinish(Finish event) {
      if (event.getEntity() instanceof LocalPlayer && event.getItem().has(DataComponents.FOOD)) {
         ate(new FoodWheelRules.Food(false, BuiltInRegistries.ITEM.getKey(event.getItem().getItem()).toString()));
      }
   }

   private static void open(Minecraft mc, KeyMapping key) {
      KeyMapping[] keys = movement(mc);
      boolean[] moving = new boolean[keys.length];

      for (int i = 0; i < keys.length; i++) {
         moving[i] = keys[i].isDown();
      }

      mc.gui.setScreen(new FoodWheelScreen(key, moving));
      mc.getSoundManager().play(SimpleSoundInstance.forUI((SoundEvent)SoundEvents.UI_BUTTON_CLICK.value(), 1.4F, 0.35F));
   }

   private static KeyMapping[] movement(Minecraft mc) {
      Options o = mc.options;
      return new KeyMapping[]{o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keySprint, o.keyShift};
   }

   public List<FoodWheelRules.Entry> entries() {
      return this.entries;
   }

   public int selected() {
      return this.selected;
   }

   public int page() {
      return this.page;
   }

   @Nullable
   public static FoodWheelRules.Food last() {
      return last;
   }

   public double[] sectorAt(int i) {
      CloverTexelFrame f = this.frame();
      int n = FoodWheelRules.pageSize(this.entries.size(), this.page);
      return new double[]{
         (double)(f.centreX(256) + (FoodWheelPaint.iconX(i, n) + 16) * f.t()) / f.guiScale(),
         (double)(f.centreY(256) + (FoodWheelPaint.iconY(i, n) + 16) * f.t()) / f.guiScale()
      };
   }

   private CloverTexelFrame frame() {
      return CloverTexelFrame.of(this.minecraft.getWindow());
   }

   private static List<FoodWheelRules.Entry> build(LocalPlayer p) {
      List<FoodWheelRules.Stack> stacks = new ArrayList<>();
      Inventory inventory = p.getInventory();

      for (int slot = 0; slot <= 40; slot++) {
         ItemStack stack = slot >= 36 && slot != 40 ? ItemStack.EMPTY : inventory.getItem(slot);
         FoodProperties food = (FoodProperties)stack.get(DataComponents.FOOD);
         if (food != null && stack.has(DataComponents.CONSUMABLE)) {
            stacks.add(
               new FoodWheelRules.Stack(
                  slot,
                  BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                  List.of(stack.getItem(), stack.getComponentsPatch()),
                  stack.getCount(),
                  food.nutrition(),
                  food.saturation(),
                  food.canAlwaysEat()
               )
            );
         }
      }

      FarmStatePayload state = ClientFarming.state();
      return FoodWheelRules.entriesFromSlots(state == null ? List.of() : state.slots(), FarmCatalog.items(), stacks);
   }

   private void select(int index) {
      if (index != this.selected) {
         if (index >= 0) {
            StatSheetSounds.hover(null, "slot.food");
         }

         this.selected = index;
         this.selectedAt = Util.getMillis();
      }

      if (index >= 0) {
         this.page = index / 8;
      }
   }

   private void turnPage(int dir) {
      this.page = FoodWheelRules.flip(this.page, dir, this.entries.size());
      this.select(this.selected < 0 ? -1 : Math.min(this.entries.size() - 1, this.page * 8 + this.selected % 8));
   }

   private static boolean busy(LocalPlayer p) {
      FarmMotionPayload motion = ClientFarming.motion(p.getId());
      return p.isUsingItem() || eatWait > 0 || motion != null && motion.task().equals("consume");
   }

   private void pick(int index) {
      if (index >= 0 && index < this.entries.size()) {
         if (!busy(this.minecraft.player)) {
            request(this.minecraft.player, this.entries.get(index));
         }

         this.onClose();
      }
   }

   private static void request(LocalPlayer p, FoodWheelRules.Entry e) {
      noteOrder();
      ClientPacketDistributor.sendToServer(new EatFoodPayload(e.basket(), e.slot(), e.id()), new CustomPacketPayload[0]);
      eatWait = e.basket() ? 0 : 20;
   }

   public void added() {
      KeyMapping[] keys = movement(this.minecraft);
      this.contexts = new IKeyConflictContext[keys.length];

      for (int i = 0; i < keys.length; i++) {
         this.contexts[i] = keys[i].getKeyConflictContext();
         keys[i].setKeyConflictContext(KeyConflictContext.UNIVERSAL);
      }
   }

   protected void init() {
      KeyMapping[] keys = movement(this.minecraft);

      for (int i = 0; i < keys.length; i++) {
         keys[i].setDown(this.moving[i]);
      }

      this.entries = build(this.minecraft.player);
   }

   public void tick() {
      LocalPlayer p = this.minecraft.player;
      if (p != null
         && p.isAlive()
         && this.minecraft.gameMode != null
         && this.minecraft.gameMode.canHurtPlayer()
         && !ClientCeremony.active()
         && !ClientRevchiCutscene.active()
         && QuestClientModel.dialogue() == null) {
         FoodWheelRules.Entry lit = this.selected >= 0 && this.selected < this.entries.size() ? this.entries.get(this.selected) : null;
         List<FoodWheelRules.Entry> next = build(p);
         if (!next.equals(this.entries)) {
            this.entries = next;
            int at = -1;

            for (int i = 0; lit != null && i < next.size(); i++) {
               if (next.get(i).basket() == lit.basket() && next.get(i).id().equals(lit.id()) && next.get(i).slot() == lit.slot()) {
                  at = i;
               }
            }

            this.selected = at;
            this.page = at >= 0 ? at / 8 : Math.min(this.page, FoodWheelRules.pages(next.size()) - 1);
         }
      } else {
         this.onClose();
      }
   }

   private boolean moveKey(KeyEvent event, boolean down) {
      KeyMapping[] keys = movement(this.minecraft);

      for (int i = 0; i < keys.length; i++) {
         if (keys[i].matches(event)) {
            this.moving[i] = down;
            keys[i].setDown(down);
            return true;
         }
      }

      return false;
   }

   private void released() {
      if (this.selected >= 0) {
         this.pick(this.selected);
      } else {
         this.onClose();
      }
   }

   public boolean keyPressed(KeyEvent event) {
      if (this.key.matches(event)) {
         return true;
      } else if (event.isEscape()) {
         this.onClose();
         return true;
      } else if (this.moveKey(event, true)) {
         return true;
      } else {
         int k = event.key();
         int n = FoodWheelRules.pageSize(this.entries.size(), this.page);
         int digit = k >= 49 && k <= 57 ? k - 49 : (k >= 321 && k <= 329 ? k - 321 : -1);
         if (digit >= 0 && digit < n) {
            this.pick(this.page * 8 + digit);
         } else if (k == 263 || k == 262) {
            this.select(FoodWheelRules.rotate(this.selected, k == 262 ? 1 : -1, this.entries.size()));
         } else if (k == 265 || k == 264) {
            this.turnPage(k == 264 ? 1 : -1);
         } else if (k == 257 || k == 335) {
            this.pick(this.selected);
         }

         return true;
      }
   }

   public boolean keyReleased(KeyEvent event) {
      if (this.key.matches(event)) {
         this.released();
      } else {
         this.moveKey(event, false);
      }

      return true;
   }

   public void mouseMoved(double mouseX, double mouseY) {
      CloverTexelFrame f = this.frame();
      double dx = (mouseX * f.guiScale() - f.centreX(256)) / f.t() - 128.0;
      double dy = (mouseY * f.guiScale() - f.centreY(256)) / f.t() - 128.0;
      int sector = FoodWheelRules.sector(dx, dy, FoodWheelRules.pageSize(this.entries.size(), this.page));
      this.select(sector < 0 ? -1 : this.page * 8 + sector);
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (this.key.matchesMouse(event)) {
         return true;
      } else {
         if (event.button() == 0) {
            this.mouseMoved(event.x(), event.y());
            this.released();
         } else if (event.button() == 1) {
            this.onClose();
         }

         return true;
      }
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      if (this.key.matchesMouse(event)) {
         this.released();
      }

      return true;
   }

   public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
      int dir = scrollY < 0.0 ? 1 : -1;
      if (FoodWheelRules.pages(this.entries.size()) > 1) {
         this.turnPage(dir);
      } else {
         this.select(FoodWheelRules.rotate(this.selected, dir, this.entries.size()));
      }

      return true;
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void removed() {
      KeyMapping[] keys = movement(this.minecraft);

      for (int i = 0; i < keys.length; i++) {
         keys[i].setKeyConflictContext(this.contexts[i]);
      }

      closedAt = Util.getMillis();
   }

   private static String say(String key, Object... args) {
      return Component.translatable("blockclover.food_wheel." + key, args).getString();
   }

   private static String number(float v) {
      float r = Math.round(v * 10.0F) / 10.0F;
      return r == (int)r ? Integer.toString((int)r) : Float.toString(r);
   }

   private Component name(FoodWheelRules.Entry e) {
      return (Component)(e.basket()
         ? Component.translatable("farming.blockclover.item." + e.id() + ".name")
         : this.minecraft.player.getInventory().getItem(e.slot()).getHoverName());
   }

   private static boolean ascii(String text) {
      return text.chars().allMatch(c -> c >= 32 && c <= 126);
   }

   private FoodWheelPaint.Model model() {
      LocalPlayer p = this.minecraft.player;
      int n = FoodWheelRules.pageSize(this.entries.size(), this.page);
      int first = this.page * 8;
      int food = p.getFoodData().getFoodLevel();
      boolean busy = busy(p);
      List<FoodWheelPaint.Sector> sectors = new ArrayList<>(n);

      for (int i = 0; i < n; i++) {
         FoodWheelRules.Entry e = this.entries.get(first + i);
         sectors.add(new FoodWheelPaint.Sector(e.count(), preview(p, e, busy).block() != FoodWheelRules.Block.NONE, e.food().equals(last)));
      }

      List<FoodWheelPaint.Row> rows = new ArrayList<>();
      int lit = this.selected - first;
      if (this.entries.isEmpty()) {
         rows.add(new FoodWheelPaint.Row(say("none_hint_1"), 3));
         rows.add(new FoodWheelPaint.Row(say("none_hint_2"), 3));
         return new FoodWheelPaint.Model(sectors, -1, 0, 0, 1, List.of(say("none")), -1, 0, rows);
      } else {
         int pages = FoodWheelRules.pages(this.entries.size());
         if (lit >= 0 && lit < n) {
            FoodWheelRules.Entry e = this.entries.get(this.selected);
            FoodWheelRules.Preview v = preview(p, e, busy);
            rows.add(new FoodWheelPaint.Row(say("hunger", v.gain()), 0));
            rows.add(new FoodWheelPaint.Row(say("saturation", number(v.saturation())), 0));
            if (e.healing() > 0.0F) {
               rows.add(new FoodWheelPaint.Row(say("heal", HudVitalsRules.fmt(v.heal())), 1));
            }

            Consumable consumable = e.basket() ? null : (Consumable)p.getInventory().getItem(e.slot()).get(DataComponents.CONSUMABLE);
            if (consumable != null) {
               for (ConsumeEffect effect : consumable.onConsumeEffects()) {
                  if (effect instanceof ApplyStatusEffectsConsumeEffect glow) {
                     ApplyStatusEffectsConsumeEffect var10000 = glow;

                     try {
                        var30 = var10000.effects();
                     } catch (Throwable var22) {
                        throw new MatchException(var22.toString(), var22);
                     }

                     List var18 = var30;
                     var10000 = glow;

                     try {
                        var10000.probability();
                     } catch (Throwable var21) {
                        throw new MatchException(var21.toString(), var21);
                     }

                     if (true) {
                        for (MobEffectInstance instance : var18) {
                           String label = ((MobEffect)instance.getEffect().value()).getDisplayName().getString()
                              + (instance.getAmplifier() > 0 ? " " + (instance.getAmplifier() + 1) : "");
                           if (rows.size() < 4 && ascii(label)) {
                              rows.add(new FoodWheelPaint.Row(label, 1));
                           }
                        }
                     }
                  }
               }
            }

            if (v.block() != FoodWheelRules.Block.NONE) {
               int wait = e.basket() ? FoodCooldowns.secondsLeft(p, e.id()) : 0;
               FoodWheelPaint.Row var10001 = new FoodWheelPaint.Row;
               String var32;
               if (v.block() == FoodWheelRules.Block.COOLDOWN && wait > 0) {
                  var32 = say("cooldown", wait);
               } else {
                  var32 = say(switch (v.block()) {
                     case RECOVERED -> "recovered";
                     case BUSY -> "busy";
                     case COOLDOWN -> "cooldown_wait";
                     default -> "full";
                  });
               }

               var10001./* $VF: Unable to resugar constructor */<init>(var32, 2);
               rows.add(var10001);
            }

            String name = this.name(e).getString();
            List<String> lines = ascii(name) ? StatSheetPaint.wrapWords(name, "text", 88, null) : List.of();
            int glow = (int)Math.min(4L, 1L + (Util.getMillis() - this.selectedAt) / 24L);
            return new FoodWheelPaint.Model(sectors, lit, glow, this.page, pages, lines, food, v.gain(), rows);
         } else {
            rows.add(new FoodWheelPaint.Row(say("hint_hold"), 3));
            if (pages > 1) {
               rows.add(new FoodWheelPaint.Row(say("hint_pages"), 3));
            }

            return new FoodWheelPaint.Model(sectors, -1, 0, this.page, pages, List.of(say("title")), food, 0, rows);
         }
      }
   }

   public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
      if (this.minecraft.player != null) {
         FoodWheelPaint.Model m = this.model();
         if (!m.equals(painted) || RING.id() == null) {
            CloverTexelSurface s = new CloverTexelSurface(256, 256);
            CloverTexelSurface marks = new CloverTexelSurface(256, 256);
            FoodWheelPaint.paint(s, marks, m);
            RING.upload(s);
            MARKS.upload(marks);
            painted = m;
         }

         double t = Math.min(1.0, (Util.getMillis() - this.openedAt) / 140.0);
         double ease = 1.0 - (1.0 - t) * (1.0 - t) * (1.0 - t);
         CloverTexelFrame f = this.frame();
         f.push(g.pose(), f.centreX(256), f.centreY(256) + (int)Math.round((1.0 - ease) * 6.0) * f.t());
         int tint = (int)Math.round(ease * 255.0) << 24 | 16777215;
         RING.draw(g, 0, 0, 0, 0, 256, 256, tint);
         int n = m.sectors().size();
         int first = this.page * 8;

         for (int i = 0; i < n && first + i < this.entries.size(); i++) {
            FoodWheelRules.Entry e = this.entries.get(first + i);
            int x = FoodWheelPaint.iconX(i, n);
            int y = FoodWheelPaint.iconY(i, n);
            if (e.basket()) {
               g.blit(RenderPipelines.GUI_TEXTURED, BlockClover.id("textures/item/farming/" + e.id() + ".png"), x, y, 0.0F, 0.0F, 32, 32, 32, 32, 32, 32, tint);
            } else if (ease >= 1.0) {
               g.pose().pushMatrix();
               g.pose().translate(x, y);
               g.pose().scale(2.0F);
               g.item(this.minecraft.player, this.minecraft.player.getInventory().getItem(e.slot()), 0, 0, 1 + i);
               g.pose().popMatrix();
            }
         }

         MARKS.draw(g, 0, 0, 0, 0, 256, 256, tint);
         if (m.selected() >= 0 && m.name().isEmpty()) {
            Component name = this.name(this.entries.get(this.selected));
            g.text(this.minecraft.font, name, 128 - this.minecraft.font.width(name) / 2, 90, -2308470, true);
         }

         g.pose().popMatrix();
      }
   }

   private static void fade(GuiGraphicsExtractor g, DeltaTracker delta) {
      long age = Util.getMillis() - closedAt;
      Minecraft mc = Minecraft.getInstance();
      if (age >= 0L && age < 110L && mc.gui.screen() == null && RING.id() != null) {
         CloverTexelFrame f = CloverTexelFrame.of(mc.getWindow());
         double left = 1.0 - age / 110.0;
         f.push(g.pose(), f.centreX(256), f.centreY(256));
         RING.draw(g, 0, 0, 0, 0, 256, 256, (int)Math.round(left * left * 255.0) << 24 | 16777215);
         g.pose().popMatrix();
      }
   }

   @SubscribeEvent
   static void onLayers(RegisterGuiLayersEvent event) {
      event.registerAboveAll(BlockClover.id("food_wheel_fade"), FoodWheelScreen::fade);
   }

   @SubscribeEvent
   static void onUse(InteractionKeyMappingTriggered event) {
      ownUse = ownUse | event.isUseItem();
   }

   @SubscribeEvent
   static void afterTick(Post event) {
      LocalPlayer p = Minecraft.getInstance().player;
      if (ownUse && p != null && p.isUsingItem()) {
         eatWait = 0;
      }

      ownUse = false;
   }

   @SubscribeEvent
   static void onTick(Pre event) {
      Minecraft mc = Minecraft.getInstance();
      tapOrHold(mc);
      if (mc.player == null) {
         eatWait = 0;
         eatHeld = false;
      } else if (eatWait > 0 || eatHeld) {
         if (mc.player.isUsingItem() && mc.player.getUseItem().has(DataComponents.FOOD)) {
            eatHeld = true;
            eatWait = 0;
            mc.options.keyUse.setDown(true);
         } else if (eatHeld) {
            eatHeld = false;
            mc.options.keyUse.setDown(false);
         } else {
            eatWait--;
         }
      }
   }
}
