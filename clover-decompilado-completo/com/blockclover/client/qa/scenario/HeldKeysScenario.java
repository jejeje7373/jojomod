package com.blockclover.client.qa.scenario;

import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.network.KitchenCookPayload;
import com.blockclover.registry.CloverAttachments;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.lang.reflect.Method;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class HeldKeysScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int E = 69;
   private static final int F = 70;
   private static final int I = 73;
   private static final int REPEATS = 30;
   private Screen sheet;
   private int repeats;
   private int beats;
   private int taps;
   private boolean stable = true;
   private FarmBasket basket;
   private CameraType view;
   private final KitchenBot bot = new KitchenBot();

   @Override
   public String description() {
      return "Held E/F keys act once per press: stat sheet and kitchen chop";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("enter_world", ANY, 0.1F, 30.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.player != null && mc.gui.screen() == null;
      });
      s.action("e_down", GAME, 0.5F, (mc, log) -> key(mc, 69, 1));
      s.waitFor("sheet_open", ANY, 0.0F, 2.0F, mc -> (this.sheet = mc.gui.screen()) instanceof CloverStatSheetScreen);
      this.held(s, "e_held_sheet", 69, mc -> mc.gui.screen() == this.sheet);
      s.action("e_up", ANY, 0.0F, (mc, log) -> key(mc, 69, 0));
      s.action(
         "e_released_still_open",
         ANY,
         0.1F,
         (mc, log) -> HageQa.result(log, "e_released_still_open", mc.gui.screen() == this.sheet, String.valueOf(mc.gui.screen()))
      );
      s.action("e_down_again", ANY, 0.1F, (mc, log) -> key(mc, 69, 1));
      s.action("e_closed", ANY, 0.0F, (mc, log) -> HageQa.result(log, "e_press_closes", mc.gui.screen() == null, String.valueOf(mc.gui.screen())));
      this.held(s, "e_held_closed", 69, mc -> mc.gui.screen() == null);
      s.action("e_up_again", ANY, 0.0F, (mc, log) -> key(mc, 69, 0));

      for (int i = 0; i < 4; i++) {
         boolean open = i % 2 == 0;
         s.action("tap_" + i, ANY, 0.1F, (mc, log) -> {
            key(mc, 69, 1);
            key(mc, 69, 0);
         });
         s.waitFor(
            "tap_" + i + (open ? "_open" : "_closed"),
            ANY,
            0.0F,
            1.0F,
            mc -> open == (mc.gui.screen() instanceof CloverStatSheetScreen) && (open || mc.gui.screen() == null)
         );
         s.action("tap_" + i + "_counted", ANY, 0.0F, (mc, log) -> this.taps++);
      }

      s.action("taps_counted", ANY, 0.0F, (mc, log) -> HageQa.result(log, "rapid_taps_toggle", this.taps == 4, "taps " + this.taps));
      s.action("rebind_i", ANY, 0.1F, (mc, log) -> bind(mc, Type.KEYSYM.getOrCreate(73)));
      s.action("i_down", ANY, 0.1F, (mc, log) -> key(mc, 73, 1));
      s.waitFor("i_sheet_open", ANY, 0.0F, 2.0F, mc -> (this.sheet = mc.gui.screen()) instanceof CloverStatSheetScreen);
      this.held(s, "i_held_sheet", 73, mc -> mc.gui.screen() == this.sheet);
      s.action("i_up", ANY, 0.0F, (mc, log) -> key(mc, 73, 0));
      s.action("escape", ANY, 0.1F, (mc, log) -> {
         key(mc, 256, 1);
         key(mc, 256, 0);
      });
      s.action("escape_closed", ANY, 0.1F, (mc, log) -> HageQa.result(log, "escape_closes", mc.gui.screen() == null, String.valueOf(mc.gui.screen())));
      s.action("old_e_tap", ANY, 0.1F, (mc, log) -> {
         key(mc, 69, 1);
         key(mc, 69, 0);
      });
      s.action("old_e_ignored", ANY, 0.2F, (mc, log) -> HageQa.result(log, "old_e_ignored", mc.gui.screen() == null, String.valueOf(mc.gui.screen())));
      s.action("rebind_mouse4", ANY, 0.1F, (mc, log) -> bind(mc, Type.MOUSE.getOrCreate(3)));
      s.action("mouse4_click", ANY, 0.1F, (mc, log) -> {
         mouse(mc, 1);
         mouse(mc, 0);
      });
      s.waitFor("mouse4_sheet_open", ANY, 0.0F, 2.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
      s.action("mouse4_escape", ANY, 0.1F, (mc, log) -> {
         key(mc, 256, 1);
         key(mc, 256, 0);
      });
      s.action("restore_e", ANY, 0.1F, (mc, log) -> {
         bind(mc, Type.KEYSYM.getOrCreate(69));
         HageQa.result(log, "mouse4_escape_closes", mc.gui.screen() == null, String.valueOf(mc.gui.screen()));
      });
      s.action("stage_kitchen", GAME, 0.2F, (mc, log) -> {
         this.view = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         this.basket = HageQa.onServer(mc, p -> {
            FarmBasket old = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
            p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(1, List.of("tato", "carrot")));
            return old;
         });
         Vec3 stand = KitchenParts.STAND;
         HageQa.teleport(mc, stand.x, stand.y, stand.z, 180.0F, 22.0F, GameType.SURVIVAL);
      });
      s.command("noon", GAME, 0.2F, "execute in blockclover:hage run time set noon");
      s.waitFor("church_loaded", GAME, 0.5F, 85.0F, HageQa.settled(KitchenParts.STAND.x, KitchenParts.STAND.z, 2));
      s.waitFor("cook_to_hit_step", GAME, 0.2F, 60.0F, mc -> {
         KitchenCookPayload own = KitchenCooks.own();
         if (own != null && own.index() == 4) {
            return true;
         } else {
            this.bot.tick(mc, "stewed_tatoes");
            return false;
         }
      });
      s.waitFor("aim_board", GAME, 0.2F, 5.0F, mc -> {
         KitchenBot.release(mc);
         KitchenBot.look(mc, KitchenBot.part("board"));
         return "board".equals(KitchenCooks.aimed());
      });
      s.action("f_down", GAME, 0.1F, (mc, log) -> {
         this.beats = KitchenCooks.own().beats();
         key(mc, 70, 1);
      });
      this.held(s, "f_held", 70, mc -> KitchenCooks.own() != null && KitchenCooks.own().index() == 4);
      s.action("f_up", GAME, 0.0F, (mc, log) -> key(mc, 70, 0));
      s.action("f_one_chop", GAME, 0.4F, (mc, log) -> {
         int got = KitchenCooks.own() == null ? -1 : KitchenCooks.own().beats();
         HageQa.result(log, "held_f_one_chop", got == this.beats + 1, "beats " + this.beats + " -> " + got + " over 30 repeats");
      });
      s.action("f_press_again", GAME, 0.5F, (mc, log) -> {
         log.log("before second press: aimed=" + KitchenCooks.aimed() + " own=" + KitchenCooks.own());
         key(mc, 70, 1);
      });
      s.action("f_up_again", GAME, 0.1F, (mc, log) -> key(mc, 70, 0));
      s.waitFor("f_second_beat", GAME, 0.0F, 2.0F, mc -> KitchenCooks.own() != null && KitchenCooks.own().beats() >= this.beats + 2);
      s.action("f_second_chop", GAME, 0.0F, (mc, log) -> {
         int got = KitchenCooks.own() == null ? -1 : KitchenCooks.own().beats();
         HageQa.result(log, "second_f_press_chops", got == this.beats + 2, "beats " + this.beats + " -> " + got);
      });
      s.action("hold_cancel", GAME, 0.1F, (mc, log) -> mc.options.keyShift.setDown(true));
      s.waitFor("dish_closed", GAME, 0.1F, 8.0F, mc -> KitchenCooks.own() == null);
      s.action("restore", GAME, 0.0F, (mc, log) -> {
         mc.options.keyShift.setDown(false);
         KitchenBot.release(mc);
         mc.options.setCameraType(this.view);
         HageQa.onServer(mc, p -> {
            p.setData(CloverAttachments.FARM_BASKET, this.basket);
            return null;
         });
      });
      s.done(GAME, 0.5F);
   }

   private void held(ClientAudit.Script s, String name, int glfwKey, Predicate<Minecraft> holds) {
      s.action(name + "_start", ANY, 0.0F, (mc, log) -> {
         this.repeats = 0;
         this.stable = true;
      });
      s.waitFor(name, ANY, 0.0F, 5.0F, mc -> {
         try {
            key(mc, glfwKey, 2);
         } catch (ReflectiveOperationException var5) {
            throw new IllegalStateException(var5);
         }

         this.stable = this.stable & holds.test(mc);
         return ++this.repeats >= 30;
      });
      s.action(
         name + "_result",
         ANY,
         0.1F,
         (mc, log) -> HageQa.result(log, name, this.stable && holds.test(mc), "repeats " + this.repeats + ", screen " + mc.gui.screen())
      );
   }

   private static void bind(Minecraft mc, Key key) {
      mc.options.keyInventory.setKey(key);
      KeyMapping.resetMapping();
   }

   private static void key(Minecraft mc, int key, int action) throws ReflectiveOperationException {
      Method m = KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, KeyEvent.class);
      m.setAccessible(true);
      m.invoke(mc.keyboardHandler, mc.getWindow().handle(), action, new KeyEvent(key, 0, 0));
   }

   private static void mouse(Minecraft mc, int action) throws ReflectiveOperationException {
      Method m = MouseHandler.class.getDeclaredMethod("onButton", long.class, MouseButtonInfo.class, int.class);
      m.setAccessible(true);
      m.invoke(mc.mouseHandler, mc.getWindow().handle(), new MouseButtonInfo(3, 0), action);
   }
}
