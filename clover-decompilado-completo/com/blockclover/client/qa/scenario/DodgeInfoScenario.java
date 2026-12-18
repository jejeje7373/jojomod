package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollState;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

public final class DodgeInfoScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private RerollState savedRerolls;
   private CloverPlayerGrimoire savedBooks;
   private UnlockMarks savedMarks;
   private KeyModifier savedMod;
   private Key savedKey;
   private int savedWidth;
   private int savedHeight;

   @Override
   public String description() {
      return "E menu GRIMOIRE tab: Dodge info with the live key for Mars, Heath and Luck, none for Magna, follows bag swaps and a rebind";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      script.action("respawn_if_needed", ANY, 0.0F, (mc, s) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      script.command("peaceful", GAME, 0.5F, "difficulty peaceful");
      script.command("clear_mobs", GAME, 0.5F, "kill @e[type=!minecraft:player]");
      script.command("stage", GAME, 0.6F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 10");
      script.command("survival", GAME, 0.7F, "gamemode survival @a");
      script.action("setup", GAME, 1.0F, (mc, s) -> {
         this.savedWidth = mc.getWindow().getScreenWidth();
         this.savedHeight = mc.getWindow().getScreenHeight();
         this.savedMod = ClientMarsDefense.DODGE.getKeyModifier();
         this.savedKey = ClientMarsDefense.DODGE.getKey();
         s.log("dodge binding at start: " + label());
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
         HageQa.onServer(mc, p -> {
            p.resetFallDistance();
            p.setHealth(p.getMaxHealth());
            this.savedRerolls = CloverRerolls.of(p);
            this.savedBooks = CloverPlayerGrimoire.of(p);
            this.savedMarks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
            Set<String> quiet = new HashSet<>(this.savedMarks.books());
            quiet.addAll(List.of("mars", "heath", "luck", "magna"));
            p.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(quiet, this.savedMarks.known(), this.savedMarks.fresh(), List.of()));
            p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("mars")));
            CloverRerolls.set(p, new RerollState(0, 0, 0, true, 3, List.of("heath", "luck", "magna"), ""));
            CloverPages.refresh(p);
            return null;
         });
      });
      script.action("default_binding", GAME, 0.2F, (mc, s) -> bind(KeyModifier.NONE, ClientMarsDefense.DODGE.getDefaultKey()));
      script.waitFor(
         "setup_synced", GAME, 0.3F, 10.0F, mc -> equipped(mc).equals("mars") && CloverRerolls.of(mc.player).slots() == 3 && mc.getWindow().getWidth() == 1920
      );
      script.waitFor("no_moment", GAME, 0.3F, 40.0F, mc -> {
         if (!UnlockMoment.active()) {
            return true;
         } else {
            try {
               ClientAudit.Script.tapKey(mc, 257);
               return false;
            } catch (ReflectiveOperationException var2) {
               throw new IllegalStateException(var2);
            }
         }
      });
      openSheet(script, "mars");
      SheetInputQa.number(script, "mars_grimoire_key", 0.4F, "grimoire");
      script.action("mars_bag_section", SHEET, 0.6F, (mc, s) -> bagSection(mc));
      shows(script, "mars", 0.9F, "LEFT ALT");
      script.capture("mars_dodge", SHEET, 1.1F);
      swap(script, "heath", 0, 1.3F);
      shows(script, "heath", 0.4F, "LEFT ALT");
      script.capture("heath_dodge", SHEET, 0.6F);
      swap(script, "luck", 1, 0.8F);
      shows(script, "luck", 0.4F, "LEFT ALT");
      script.capture("luck_dodge", SHEET, 0.6F);
      swap(script, "magna", 2, 0.8F);
      script.action(
         "magna_state",
         SHEET,
         0.35F,
         (mc, s) -> s.log(
            "magna: tab="
               + tab(mc)
               + " dodgeRegion="
               + has(mc, "info.dodge")
               + " key='"
               + sheet(mc).grimDodgeKey()
               + "' regions="
               + sheet(mc).paintedRegions().stream().map(StatSheetLayout.Region::id).toList()
         )
      );
      script.check("magna_no_dodge", SHEET, 0.4F, mc -> tab(mc).equals("grimoire") && !has(mc, "info.dodge") && sheet(mc).grimDodgeKey().isEmpty());
      script.capture("magna_no_dodge", SHEET, 0.6F);
      closeSheet(script, "magna", 0.9F);
      script.action("rebind_v", GAME, 0.3F, (mc, s) -> {
         bind(KeyModifier.NONE, Type.KEYSYM.getOrCreate(86));
         s.log("dodge rebound to: " + label());
      });
      openSheet(script, "rebound");
      SheetInputQa.number(script, "rebound_grimoire_key", 0.4F, "grimoire");
      script.action("rebound_bag_section", SHEET, 0.6F, (mc, s) -> bagSection(mc));
      swap(script, "luck", 2, 0.8F);
      shows(script, "rebound_luck", 0.4F, "V");
      script.capture("luck_dodge_rebound_v", SHEET, 0.6F);
      closeSheet(script, "rebound", 0.9F);
      script.action("restore_binding", GAME, 0.3F, (mc, s) -> bind(this.savedMod, this.savedKey));
      openSheet(script, "restored");
      SheetInputQa.number(script, "restored_grimoire_key", 0.4F, "grimoire");
      script.check("restored_label", SHEET, 0.7F, mc -> has(mc, "info.dodge") && sheet(mc).grimDodgeKey().equals(label()));
      script.capture("luck_dodge_restored", SHEET, 0.9F);
      closeSheet(script, "restored", 1.1F);
      script.action("restore", GAME, 0.3F, (mc, s) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight);
         HageQa.onServer(mc, p -> {
            CloverRerolls.set(p, this.savedRerolls);
            p.setData(CloverAttachments.UNLOCK_MARKS, this.savedMarks);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
            CloverPages.refresh(p);
            return null;
         });
      });
      script.done(ANY, 1.0F);
   }

   private static void swap(ClientAudit.Script script, String book, int slot, float at) {
      String tag = "swap_" + book + "_" + slot;
      script.action(tag + "_bag_section", SHEET, at, (mc, s) -> bagSection(mc));
      script.action(tag + "_select", SHEET, 0.3F, (mc, s) -> click(mc, "bagslot." + slot));
      script.action(tag + "_equip", SHEET, 0.3F, (mc, s) -> click(mc, "act.bag_equip"));
      script.waitFor(tag + "_done", SHEET, 0.0F, 5.0F, mc -> equipped(mc).equals(book));
   }

   private static void shows(ClientAudit.Script script, String tag, float at, String key) {
      script.check(
         tag + "_dodge_shown",
         SHEET,
         at,
         mc -> tab(mc).equals("grimoire") && has(mc, "info.dodge") && sheet(mc).grimDodgeKey().equals(key) && label().equals(key)
      );
   }

   private static void bind(KeyModifier mod, Key key) {
      ClientMarsDefense.DODGE.setKeyModifierAndCode(mod, key);
      KeyMapping.resetMapping();
   }

   private static String label() {
      return ClientMarsDefense.DODGE.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
   }

   private static void openSheet(ClientAudit.Script script, String tag) {
      script.action(tag + "_tap_e", GAME, 0.3F, (mc, s) -> ClientAudit.Script.tapKey(mc, 69));
      script.waitFor(tag + "_sheet_open", SHEET, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
   }

   private static void closeSheet(ClientAudit.Script script, String tag, float at) {
      script.key(tag + "_close", SHEET, at, 256);
      script.waitFor(tag + "_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null);
   }

   private static CloverStatSheetScreen sheet(Minecraft mc) {
      return (CloverStatSheetScreen)mc.gui.screen();
   }

   private static String tab(Minecraft mc) {
      return mc.gui.screen() instanceof CloverStatSheetScreen sheet ? sheet.tab() : "";
   }

   private static boolean has(Minecraft mc, String id) {
      return mc.gui.screen() instanceof CloverStatSheetScreen sheet && sheet.paintedRegions().stream().anyMatch(r -> r.id().equals(id));
   }

   private static String equipped(Minecraft mc) {
      CloverGrimoires.Book book = CloverPlayerGrimoire.owned(mc.player);
      return book == null ? "" : book.id();
   }

   private static void bagSection(Minecraft mc) {
      if (has(mc, "act.grim_bag")) {
         click(mc, "act.grim_bag");
      }
   }

   private static void click(Minecraft mc, String id) {
      CloverStatSheetScreen sheet = sheet(mc);
      StatSheetLayout.Region r = sheet.paintedRegions()
         .stream()
         .filter(xx -> xx.id().equals(id))
         .findFirst()
         .orElseThrow(() -> new IllegalStateException("no region " + id + " on " + sheet.tab()));
      int[] d = sheet.drawn();
      double gs = mc.getWindow().getGuiScale();
      double x = (d[0] + (r.x() + r.w() / 2.0) * d[2]) / gs;
      double y = (d[1] + (r.y() + r.h() / 2.0) * d[2]) / gs;
      sheet.mouseMoved(x, y);
      sheet.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)), false);
   }
}
