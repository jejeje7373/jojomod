package com.blockclover.client.ui.admin;

import com.blockclover.admin.AdminPage;
import com.blockclover.client.CloverPressGate;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.sound.StatSheetSounds;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

public final class AdminPanelScreen extends Screen {
   private static final String K = "blockclover.admin.";
   private static final int W = 840;
   private static final int H = 472;
   private static final CloverUiTexture TEXTURE = new CloverUiTexture("admin_panel");
   private static final Gson GSON = new Gson();
   private AdminPage data;
   private final CloverTexelSurface surface = new CloverTexelSurface(840, 472);
   private List<AdminPaint.Region> regions = List.of();
   private String hover = "";
   private String search = "";
   private String notice = "";
   private String exportPath = "";
   private int rosterIndex;
   private int rosterSort;
   private int causePage;
   private boolean rosterDescending;
   private boolean focus;
   private boolean dirty = true;
   private boolean drawn;
   private long searchAt;

   private AdminPanelScreen(AdminPage initial) {
      super(Component.translatable("blockclover.admin.title"));
      this.data = initial;
      this.search = initial.query();
   }

   public static void show(String json) {
      Minecraft mc = Minecraft.getInstance();
      JsonObject root = JsonParser.parseString(json).getAsJsonObject();
      if (root.has("export") && root.get("export").getAsBoolean()) {
         if (mc.gui.screen() instanceof AdminPanelScreen panel) {
            panel.exportPath = root.get("path").getAsString();
            panel.notice = panel.exportPath.isEmpty()
               ? I18n.get("blockclover.admin.export_failed", new Object[0])
               : I18n.get("blockclover.admin.exported", new Object[]{panel.exportPath});
            panel.dirty = true;
            StatSheetSounds.play(panel.exportPath.isEmpty() ? "refused" : "saved");
         }
      } else {
         AdminPage incoming = (AdminPage)GSON.fromJson(root, AdminPage.class);
         if (mc.gui.screen() instanceof AdminPanelScreen panel) {
            if (incoming.page() == 3 && panel.page() == 3) {
               panel.causePage = Math.min(panel.causePage, Math.max(0, (incoming.data().causes().size() - 1) / 3));
            } else {
               panel.causePage = 0;
            }

            panel.data = incoming;
            if (panel.searchAt == 0L) {
               panel.search = incoming.query();
            }

            panel.notice = "";
            panel.dirty = true;
            panel.drawn = false;
         } else if (mc.gui.screen() == null) {
            mc.gui.setScreen(new AdminPanelScreen(incoming));
            StatSheetSounds.play("open");
         }
      }
   }

   public static void refused() {
      if (Minecraft.getInstance().gui.screen() instanceof AdminPanelScreen panel) {
         panel.notice = I18n.get("blockclover.admin.refused", new Object[0]);
         panel.dirty = true;
         StatSheetSounds.play("refused");
      }
   }

   public int page() {
      return this.data.page();
   }

   public boolean economyVisible() {
      return this.data.economy();
   }

   public boolean hasRegion(String id) {
      return this.regions.stream().anyMatch(r -> r.id().equals(id));
   }

   public boolean drawn() {
      return this.drawn;
   }

   public String exportPath() {
      return this.exportPath;
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void removed() {
      AdminClient.close();
      TEXTURE.retire();
      super.removed();
   }

   public void onClose() {
      StatSheetSounds.play("close");
      super.onClose();
   }

   public void tick() {
      if (this.searchAt != 0L && Util.getMillis() >= this.searchAt && !AdminClient.pending()) {
         this.submitSearch();
      }
   }

   private void paint() {
      if (this.dirty || TEXTURE.id() == null) {
         this.regions = AdminPaint.paint(
            this.surface, this.data, this.hover, this.search, this.focus, this.causePage, this.notice, AdminClient.KEY.getTranslatedKeyMessage().getString()
         );
         TEXTURE.upload(this.surface);
         this.dirty = false;
      }
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
      this.paint();
      CloverTexelFrame f = CloverTexelFrame.menu(this.minecraft.getWindow());
      f.push(g.pose(), f.centreX(840), f.centreY(472));
      TEXTURE.draw(g, 0, 0);
      g.pose().popMatrix();
      if (!this.hover.isEmpty()) {
         g.requestCursor(CursorTypes.POINTING_HAND);
      }

      this.drawn = true;
   }

   private String at(double mouseX, double mouseY) {
      this.paint();
      CloverTexelFrame f = CloverTexelFrame.menu(this.minecraft.getWindow());
      int x = f.mouseTexel(mouseX, f.centreX(840));
      int y = f.mouseTexel(mouseY, f.centreY(472));

      for (AdminPaint.Region r : this.regions) {
         if (x >= r.x() && y >= r.y() && x < r.x() + r.w() && y < r.y() + r.h()) {
            return r.id();
         }
      }

      return "";
   }

   public void mouseMoved(double mouseX, double mouseY) {
      String next = this.at(mouseX, mouseY);
      if (!next.equals(this.hover)) {
         this.hover = next;
         this.dirty = true;
      }
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
      if (event.button() != 0) {
         return false;
      } else {
         this.activate(this.at(event.x(), event.y()));
         return true;
      }
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
      if (dy != 0.0) {
         this.activate(dy < 0.0 ? "next" : "prev");
      }

      return true;
   }

   private String subject() {
      return this.page() == 5 ? this.data.data().players().getFirst().id().toString() : "";
   }

   private void request(int page, int index, String query, int sort, boolean descending, String uuid) {
      this.searchAt = 0L;
      this.notice = I18n.get("blockclover.admin.busy", new Object[0]);
      this.dirty = true;
      AdminClient.request(page, index, query, sort, descending, uuid);
   }

   private void submitSearch() {
      this.searchAt = 0L;
      if (this.page() == 1 && !this.data.query().equals(this.search)) {
         this.request(1, 0, this.search, this.data.sort(), this.data.descending(), "");
      }
   }

   public void activate(String action) {
      if ("close".equals(action)) {
         this.onClose();
      } else if (!AdminClient.pending()) {
         int dot = action.indexOf(46);
         String verb = dot < 0 ? action : action.substring(0, dot);
         if (!verb.equals("cell") && !verb.equals("step") && !action.startsWith("cause.")) {
            int n = dot < 0 ? 0 : Integer.parseInt(action.substring(dot + 1));
            this.hover = "";
            this.focus = verb.equals("find");
            this.notice = "";
            this.dirty = true;
            switch (verb) {
               case "tab":
                  if (n == 4 && !this.data.economy()) {
                     return;
                  }

                  if (this.page() == 5 && n == 1) {
                     this.request(1, this.rosterIndex, this.search, this.rosterSort, this.rosterDescending, "");
                  } else {
                     this.request(n, 0, "", 0, false, "");
                  }
                  break;
               case "jump":
                  this.request(2, n / 8, "", 0, false, "");
                  break;
               case "find":
               case "":
                  return;
               case "sort":
                  this.request(1, 0, this.search, n, n == this.data.sort() ? !this.data.descending() : n != 0, "");
                  break;
               case "row":
                  if (this.page() != 1 || n < 0 || n >= this.data.data().players().size()) {
                     return;
                  }

                  this.rosterIndex = this.data.index();
                  this.rosterSort = this.data.sort();
                  this.rosterDescending = this.data.descending();
                  this.request(5, 0, this.data.query(), 0, false, this.data.data().players().get(n).id().toString());
                  break;
               case "back":
                  this.request(1, this.rosterIndex, this.search, this.rosterSort, this.rosterDescending, "");
                  break;
               case "kind":
                  this.request(3, 0, "", 1 - this.data.sort(), this.data.descending(), "");
                  break;
               case "order":
               case "view":
                  this.request(this.page(), 0, this.data.query(), n, false, this.subject());
                  break;
               case "zoom":
                  this.request(3, this.data.index(), "", this.data.sort(), !this.data.descending(), "");
                  break;
               case "cause":
                  this.causePage = (this.causePage + 1) % Math.max(1, (this.data.data().causes().size() + 2) / 3);
                  break;
               case "prev":
               case "next":
                  int next = this.data.index() + (verb.equals("prev") ? -1 : 1);
                  if (next < 0 || next >= this.data.pages()) {
                     return;
                  }

                  this.request(this.page(), next, this.data.query(), this.data.sort(), this.data.descending(), this.subject());
                  break;
               case "refresh":
                  this.request(this.page(), this.data.index(), this.search, this.data.sort(), this.data.descending(), this.subject());
                  break;
               case "export":
                  if (this.page() != 1 && this.page() != 2) {
                     return;
                  }

                  this.exportPath = "";
                  this.request(this.page() == 1 ? 6 : 7, 0, "", 0, false, "");
                  break;
               default:
                  return;
            }

            StatSheetSounds.play(verb.equals("tab") ? "page" : "click");
         }
      }
   }

   private void editSearch(String value) {
      this.search = value;
      this.searchAt = Util.getMillis() + 220L;
      this.dirty = true;
   }

   public boolean charTyped(CharacterEvent event) {
      if (!this.focus) {
         return false;
      } else {
         int c = event.codepoint();
         if (this.search.length() < 16 && (c == 95 || c >= 97 && c <= 122 || c >= 65 && c <= 90 || c >= 48 && c <= 57)) {
            this.editSearch(this.search + (char)c);
         }

         return true;
      }
   }

   public boolean keyPressed(KeyEvent event) {
      int key = event.key();
      if (this.focus) {
         if (key == 256 || key == 257 || key == 335) {
            this.focus = false;
            if (!AdminClient.pending()) {
               this.submitSearch();
            }

            this.dirty = true;
         } else if (key == 259 && !this.search.isEmpty()) {
            this.editSearch(this.search.substring(0, this.search.length() - 1));
         }

         return true;
      } else {
         if (key == 256) {
            this.activate(this.page() == 5 ? "back" : "close");
         } else if (CloverPressGate.pressed(AdminClient.KEY, event)) {
            this.activate("close");
         } else if (key == 70 && event.hasControlDown() && this.page() == 1) {
            this.activate("find");
         } else if (key == 258) {
            this.activate("tab." + Math.floorMod((this.page() == 5 ? 1 : this.page()) + (event.hasShiftDown() ? -1 : 1), this.data.economy() ? 5 : 4));
         } else if (key == 263) {
            this.activate("prev");
         } else {
            if (key != 262) {
               return super.keyPressed(event);
            }

            this.activate("next");
         }

         return true;
      }
   }
}
