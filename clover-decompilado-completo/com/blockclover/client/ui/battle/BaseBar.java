package com.blockclover.client.ui.battle;

import com.blockclover.client.combat.ClientControlLock;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ItemDecoratorHandler;
import org.jspecify.annotations.Nullable;

public final class BaseBar {
   private static final Identifier INDICATOR = Identifier.withDefaultNamespace("hud/hotbar_attack_indicator_background");
   private static final Identifier INDICATOR_FILL = Identifier.withDefaultNamespace("hud/hotbar_attack_indicator_progress");
   private static final int SWEEP = 16;
   private static final CloverUiThemes.Palette PALETTE = CloverUiThemes.grimoire();
   private static final CloverUiTexture BAR = new CloverUiTexture("hud_base_bar");
   private static final CloverUiTexture MARKS = new CloverUiTexture("hud_base_bar_marks");
   private static final CloverUiTexture OFFHAND = new CloverUiTexture("hud_base_offhand");
   private static final CloverUiTexture OFFHAND_MARKS = new CloverUiTexture("hud_base_offhand_marks");
   private static final int[] DRAWN = new int[3];
   private static boolean belt;
   private static boolean bookless;
   @Nullable
   private static CloverGrimoires.Book book;
   @Nullable
   private static String heldName;
   private static boolean gateDown;
   private static int lastHand = -1;
   private static ItemStack lastHeld = ItemStack.EMPTY;
   private static long heldAt = Long.MIN_VALUE;
   private static long gateAt = Long.MIN_VALUE;
   @Nullable
   private static BaseBar.Model built;
   @Nullable
   private static BaseBar.Model painted;
   private static double paintedOpening = -1.0;
   private static int beltPaints;
   private static long modelTick = Long.MIN_VALUE;

   private BaseBar() {
   }

   static void reset() {
      gateDown = false;
      bookless = false;
      belt = false;
      book = null;
      heldName = null;
      lastHand = -1;
      lastHeld = ItemStack.EMPTY;
      modelTick = Long.MIN_VALUE;
      gateAt = Long.MIN_VALUE;
      heldAt = Long.MIN_VALUE;
      painted = null;
      built = null;
   }

   static boolean belt() {
      return belt;
   }

   static boolean opens() {
      return belt && book == null;
   }

   public static boolean shown() {
      return belt && !BattleMode.bookBar() && !CloverHudLayers.hidden();
   }

   public static int[] drawn() {
      return (int[])DRAWN.clone();
   }

   static int beltPaints() {
      return beltPaints;
   }

   @Nullable
   public static BaseBarPaint.Bar bar() {
      return built == null ? null : built.bar();
   }

   @Nullable
   public static BaseBarPaint.Stack offhand() {
      return built == null ? null : built.offhand();
   }

   static void tick(Minecraft mc, LocalPlayer player, boolean gate) {
      Inventory inventory = player.getInventory();
      int hand = inventory.getSelectedSlot();
      ItemStack held = inventory.getItem(hand);
      book = CloverPlayerGrimoire.equipped(player);
      bookless = book == null;

      for (int i = 0; i < inventory.getContainerSize(); i++) {
         ItemStack stack = inventory.getItem(i);
         book = book != null ? book : BattleMode.barBook(stack);
         bookless = bookless & !(stack.getItem() instanceof CloverGrimoireItem);
      }

      belt = mc.gameMode != null && mc.gameMode.canHurtPlayer();
      heldName = held.isEmpty() ? BattleMode.say("base.bare_hands") : tagName(held);
      if (lastHand >= 0
         && (
            hand != lastHand
               || held.isEmpty() != lastHeld.isEmpty()
               || !held.isEmpty() && (!held.is(lastHeld.getItem()) || !held.getHoverName().equals(lastHeld.getHoverName()))
         )) {
         heldAt = BattleMode.ticks();
      }

      lastHand = hand;
      lastHeld = held;
      if (gate && !gateDown && BattleMode.on()) {
         gateAt = BattleMode.ticks();
      }

      gateDown = gate;
   }

   @Nullable
   private static String tagName(ItemStack stack) {
      String name = stack.getHoverName().getString().toUpperCase(Locale.ROOT);
      return BattleModeRules.tagFits(name) ? name : null;
   }

   static boolean namesHeld() {
      return heldName != null;
   }

   private static String clickCap(KeyMapping key) {
      Key k = key.getKey();
      return k.getType() == Type.MOUSE && k.getValue() <= 1
         ? (k.getValue() == 0 ? BattleMode.say("key.mouse_left") : BattleMode.say("key.mouse_right"))
         : BattleMode.keyName(key);
   }

   @Nullable
   private static BaseBarPaint.Stack stack(LocalPlayer player, ItemStack stack) {
      if (stack.isEmpty()) {
         return null;
      } else {
         float left = player.getCooldowns().getCooldownPercent(stack, 0.0F);
         boolean durability = stack.isDamageableItem();
         Double wear = !stack.isBarVisible() ? null : durability ? 1.0 - (double)stack.getDamageValue() / stack.getMaxDamage() : stack.getBarWidth() / 13.0;
         return new BaseBarPaint.Stack(
            stack.getCount(),
            wear,
            wear != null && !durability ? stack.getBarColor() & 16777215 : null,
            left > 0.0F ? Math.floor((1.0F - left) * 16.0F) / 16.0 : null
         );
      }
   }

   private static BaseBarPaint.Lmb lmb(Minecraft mc, LocalPlayer player) {
      String key = clickCap(mc.options.keyAttack);
      Double stun = ClientControlLock.locked() ? 0.0 : null;
      if (player.getMainHandItem().isEmpty()) {
         long now = player.level().getGameTime();
         MeleeComboChain.State run = CloverMeleeCombo.state(player);
         if (!run.active(now)) {
            ClientCombos.Run old = ClientCombos.current(player.getId(), now);
            if (old != null && old.combo.id().equals("basic_brawl")) {
               double t = old.local(now);
               int hit = old.step.hits()[0];
               int pulse = stun != null ? 0 : (t >= hit && t < hit + 2.5 ? 2 : (t < old.step.chain() ? 1 : 0));
               return new BaseBarPaint.Lmb(key, "base_brawl", pulse, stun, old.start.step() + 1, old.combo.steps().size());
            } else {
               int capacity = CloverMeleeCombo.supported(player) ? 5 : 5;
               return new BaseBarPaint.Lmb(key, "base_brawl", 0, stun, 0, capacity);
            }
         } else {
            double frame = run.localFrames(now);
            int step = run.step();
            int hit = MeleeComboChain.contactFrame(step);
            int pulse = stun != null ? 0 : (frame >= hit && frame < hit + 7 ? 2 : (frame < MeleeComboChain.chainFrames(step) ? 1 : 0));
            return new BaseBarPaint.Lmb(key, "base_brawl", pulse, stun, step + 1, 5);
         }
      } else {
         float scale = player.getAttackStrengthScale(0.0F);
         double t = BattleModeRules.steps(Math.round(scale * player.getCurrentItemAttackStrengthDelay())) * 2.5;
         boolean swung = scale < 1.0F && t < 2.5 && player.swinging && player.swingingArm == InteractionHand.MAIN_HAND;
         Double done = stun != null ? stun : (scale < 1.0F && !swung ? t / player.getCurrentItemAttackStrengthDelay() : null);
         return new BaseBarPaint.Lmb(key, "base_strike", stun == null && swung ? 2 : 0, done, null, 0);
      }
   }

   private static BaseBar.Model model(Minecraft mc, LocalPlayer player) {
      Inventory inventory = player.getInventory();
      int p = BattleMode.bookBar() ? 0 : Math.max(0, BattleMode.step());
      int hand = inventory.getSelectedSlot();
      boolean on = BattleMode.on();
      List<BaseBarPaint.Stack> items = new ArrayList<>(9);

      for (int i = 0; i < 9; i++) {
         items.add(stack(player, inventory.getItem(i)));
      }

      MoveBarPaint.Tag locked = new MoveBarPaint.Tag(-3, null, BattleMode.say("base.grimoire_locked"), PALETTE.c("textDim"), null, null);
      int ba = BattleMode.sinceSwitch() - 6;
      List<MoveBarPaint.Tag> tags = new ArrayList<>();
      if (BattleMode.age(heldAt) < 20 && heldName != null) {
         tags.add(new MoveBarPaint.Tag(hand, null, heldName, PALETTE.c("hi"), null, null));
      } else if (on && p == 6) {
         if (bookless && BattleMode.age(gateAt) < 20) {
            tags.add(locked);
         } else if (ba >= 0 && ba < 20) {
            tags.add(new MoveBarPaint.Tag(-1, BattleMode.battleKey(), BattleMode.say("battle.leave"), PALETTE.c("head"), null, null));
            if (bookless) {
               tags.add(locked);
            }
         }
      }

      BaseBarPaint.Rmb rmb = null;
      return new BaseBar.Model(
         new BaseBarPaint.Bar(
            p,
            BattleMode.battleKey(),
            BattleMode.hotbarSlotKeys(),
            hand,
            items,
            lmb(mc, player),
            rmb,
            book == null ? null : MoveBarPaint.look(book.id()),
            List.copyOf(tags)
         ),
         stack(player, player.getOffhandItem()),
         player.getMainArm() == HumanoidArm.RIGHT ? -1 : 1
      );
   }

   static void draw(GuiGraphicsExtractor g, DeltaTracker delta, Minecraft mc, LocalPlayer player, CloverTexelFrame f, double opening, int drop) {
      if (BattleMode.ticks() != modelTick || built == null) {
         built = model(mc, player);
         modelTick = BattleMode.ticks();
      }

      BaseBar.Model m = built;
      if (!m.equals(painted) || opening != paintedOpening || BAR.id() == null) {
         CloverTexelSurface s = new CloverTexelSurface(334, 55);
         CloverTexelSurface marks = new CloverTexelSurface(334, 55);
         BaseBarPaint.paint(s, marks, PALETTE, m.bar(), opening);
         if (BAR.upload(s)) {
            beltPaints++;
         }

         MARKS.upload(marks);
         if (m.offhand() != null) {
            s = new CloverTexelSurface(32, 28);
            marks = new CloverTexelSurface(32, 28);
            BaseBarPaint.paintOffhand(s, marks, PALETTE, m.offhand(), m.side());
            OFFHAND.upload(s);
            OFFHAND_MARKS.upload(marks);
         }

         painted = m;
         paintedOpening = opening;
      }

      f.push(g.pose(), (f.cols() - 334 >> 1) * f.t(), (f.rows() - 6 - 55 + drop) * f.t());
      f.probe(g.pose(), DRAWN);
      ItemStack offhand = player.getOffhandItem();
      MoveBarPaint.Dodge dodge = BattleMode.beltDodge(opening, drop > 0);
      int dodgeX = m.offhand() != null && m.side() > 0 ? 309 : 280;
      if (dodge != null) {
         BattleMode.drawDodgeCharm(g, dodge, dodgeX);
      }

      if (m.offhand() != null) {
         int x = BaseBarPaint.offhandX(opening, m.side());
         int y = 20;
         int ix = x + BaseBarPaint.offhandItemX(m.side());
         int iy = y + 4;
         OFFHAND.draw(g, x, y);
         item(g, delta, player, offhand, ix, iy, 10);
         OFFHAND_MARKS.draw(g, x, y);
         ItemDecoratorHandler.of(offhand).render(g, mc.font, offhand, ix, iy);
      }

      BAR.draw(g, 0, 0);
      Inventory inventory = player.getInventory();

      for (int i = 0; i < 9; i++) {
         item(g, delta, player, inventory.getItem(i), BaseBarPaint.itemX(i), 24, 1 + i);
      }

      MARKS.draw(g, 0, 0);

      for (int i = 0; i < 9; i++) {
         ItemStack stack = inventory.getItem(i);
         ItemDecoratorHandler.of(stack).render(g, mc.font, stack, BaseBarPaint.itemX(i), 24);
      }

      g.pose().popMatrix();
      if (drop == 0) {
         indicator(g, mc, player, f, m, opening, dodge != null ? dodgeX + 53 : -1);
      }
   }

   private static void item(GuiGraphicsExtractor g, DeltaTracker delta, LocalPlayer player, ItemStack stack, int x, int y, int seed) {
      if (!stack.isEmpty()) {
         float pop = stack.getPopTime() - delta.getGameTimeDeltaPartialTick(false);
         g.pose().pushMatrix();
         if (pop > 0.0F) {
            float squeeze = 1.0F + pop / 5.0F;
            g.pose().translate(x + 8, y + 12);
            g.pose().scale(1.0F / squeeze, (squeeze + 1.0F) / 2.0F);
            g.pose().translate(-(x + 8), -(y + 12));
         }

         g.item(player, stack, x, y, seed);
         g.pose().popMatrix();
      }
   }

   private static void indicator(
      GuiGraphicsExtractor g, Minecraft mc, LocalPlayer player, CloverTexelFrame f, BaseBar.Model m, double opening, int dodgeRightEdge
   ) {
      float scale = player.getAttackStrengthScale(0.0F);
      if (mc.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR && !(scale >= 1.0F)) {
         int left = f.cols() - 334 >> 1;
         int gs = f.guiScale();
         int[] reach = BaseBarPaint.reach(opening);
         int right = Math.max(reach[1], dodgeRightEdge);
         int x = m.side() < 0 ? Math.ceilDiv((left + right) * f.t(), gs) + 4 : Math.floorDiv((left + reach[0]) * f.t(), gs) - 22;
         int y = g.guiHeight() - 20;
         int fill = (int)(scale * 19.0F);
         g.blitSprite(RenderPipelines.GUI_TEXTURED, INDICATOR, x, y, 18, 18);
         g.blitSprite(RenderPipelines.GUI_TEXTURED, INDICATOR_FILL, 18, 18, 0, 18 - fill, x, y + 18 - fill, 18, fill);
      }
   }

   private record Model(BaseBarPaint.Bar bar, @Nullable BaseBarPaint.Stack offhand, int side) {
   }
}
