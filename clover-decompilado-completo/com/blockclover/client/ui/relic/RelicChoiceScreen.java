package com.blockclover.client.ui.relic;

import com.blockclover.client.CloverPressGate;
import com.blockclover.client.relic.RelicCatalog;
import com.blockclover.client.relic.RelicChoiceRules;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.skilltree.SkillTreeBackend;
import com.blockclover.client.ui.sound.StatSheetSounds;
import com.blockclover.relic.RelicData;
import com.blockclover.relic.RelicDefs;
import com.blockclover.relic.RelicRulesData;
import com.blockclover.relic.RelicRun;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.ScrollDef;
import com.blockclover.relic.TomeDef;
import com.blockclover.relic.net.RelicPickOfferPayload;
import com.blockclover.relic.net.RelicPickPayload;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Util;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

public final class RelicChoiceScreen extends Screen {
   private static final int W = 840;
   private static final int H = 472;
   private static final CloverUiTexture SHEET = new CloverUiTexture("relic_choice");
   private static final CloverUiTexture[] TOMES = new CloverUiTexture[]{
      new CloverUiTexture("relic_tome_0"), new CloverUiTexture("relic_tome_1"), new CloverUiTexture("relic_tome_2")
   };
   private static final StatSheetLayout.Lang L = I18n::get;
   private final RelicChoiceScreen.Kind kind;
   @Nullable
   private final RelicPickOfferPayload offer;
   @Nullable
   private final String place;
   private final List<String> tomeIds;
   private final List<String> ownedAtOpen;
   private final RelicChoiceRules.Choice choice;
   private final Map<String, Double> turn = new HashMap<>();
   @Nullable
   private CloverTexelSurface surface;
   private final CloverTexelSurface[] tomeSurfaces = new CloverTexelSurface[3];
   private final int[][] tomeBoxes = new int[3][];
   private RelicChoicePaint.Out out = new RelicChoicePaint.Out();
   private String stamp = "";
   @Nullable
   private String hover;
   @Nullable
   private String dragId;
   private int dragX;
   private double dragFrom;
   private long lastNanos = -1L;
   private double enterSentAt = -1.0;
   private long enterPendingRev;
   private int d = 1;

   RelicChoiceScreen(RelicChoiceScreen.Kind kind, @Nullable RelicPickOfferPayload offer, @Nullable String place) {
      super(Component.translatable(kind == RelicChoiceScreen.Kind.GATE ? "blockclover.relic.gate.members" : "blockclover.relic.choice.title"));
      this.kind = kind;
      this.offer = offer;
      this.place = place;
      this.tomeIds = kind == RelicChoiceScreen.Kind.TOME ? tomeOfferIds(offer) : List.of();
      this.ownedAtOpen = kind == RelicChoiceScreen.Kind.TOME ? List.copyOf(RelicClientState.ownedTomes().keySet()) : List.of();
      this.choice = new RelicChoiceRules.Choice(kind == RelicChoiceScreen.Kind.TOME);
   }

   public void removed() {
      super.removed();
      SHEET.retire();

      for (CloverUiTexture t : TOMES) {
         t.retire();
      }

      this.surface = null;
      Arrays.fill(this.tomeSurfaces, null);
      Arrays.fill(this.tomeBoxes, null);
      this.stamp = "";
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void onClose() {
      StatSheetSounds.play("click");
      super.onClose();
   }

   private static RelicDefs defs() {
      return RelicData.bundled();
   }

   static RelicChoicePaint.TomeInfo tomeInfo(String id) {
      RelicCatalog.Tome t = RelicCatalog.get().tome(id);
      TomeDef def = defs().tomes().get(id);
      List<String> fits = new ArrayList<>();
      if (t != null) {
         for (String b : t.fits()) {
            if (RelicChoiceRules.GRIMOIRES.contains(b)) {
               fits.add(b);
            }
         }
      }

      return new RelicChoicePaint.TomeInfo(
         id, RelicChoicePaint.tonesOf(id), List.copyOf(fits), t != null ? t.note() : Map.of(), def != null ? def.tier() : 1, def != null ? def.maxTier() : 3
      );
   }

   static RelicChoicePaint.ScrollInfo scrollInfo(String id) {
      RelicCatalog.Scroll s = RelicCatalog.get().scroll(id);
      if (s != null) {
         return new RelicChoicePaint.ScrollInfo(id, s.element(), s.role());
      } else {
         ScrollDef def = defs().scrolls().get(id);
         return new RelicChoicePaint.ScrollInfo(id, def != null ? def.element() : "", "");
      }
   }

   @Nullable
   private static RelicChoicePaint.Own own() {
      String book = SkillTreeBackend.equippedBook(Minecraft.getInstance().player);
      return RelicChoiceRules.GRIMOIRES.contains(book) ? new RelicChoicePaint.Own(book, L.tr("relic.blockclover.grimoire." + book)) : null;
   }

   static List<String> tomeOfferIds(@Nullable RelicPickOfferPayload offer) {
      return offer == null ? List.of() : RelicChoiceRules.tomeOffer(offer.relicIds(), RelicClientState.ownedTomes().keySet(), defs().rules().pickOfferCount());
   }

   private RelicChoicePaint.TomeScene tomeScene() {
      List<RelicChoicePaint.TomeInfo> list = new ArrayList<>();
      List<RelicChoicePaint.TomeInfo> all = new ArrayList<>();

      for (String id : this.tomeIds) {
         list.add(tomeInfo(id));
      }

      for (RelicCatalog.Tome t : RelicCatalog.get().tomes) {
         all.add(tomeInfo(t.id()));
      }

      List<String> owned = new ArrayList<>();

      for (String id : this.ownedAtOpen) {
         owned.add(L.tr("relic.blockclover." + id));
      }

      return new RelicChoicePaint.TomeScene(list, all, owned, own(), RelicChoiceScreens.party.get());
   }

   private RelicChoicePaint.ScrollScene scrollScene() {
      List<RelicChoicePaint.ScrollInfo> list = new ArrayList<>();
      Map<String, Integer> carried = new HashMap<>();
      if (this.offer != null) {
         for (String id : this.offer.relicIds()) {
            list.add(scrollInfo(id));
            carried.put(id, RelicClientState.scrollCount(id));
         }
      }

      return new RelicChoicePaint.ScrollScene(this.offer != null ? this.offer.dungeon() : "", list, carried, RelicChoiceScreens.party.get());
   }

   @Nullable
   private RelicChoicePaint.GateScene gateScene() {
      RelicChoiceRules.Place p = RelicChoiceRules.place(this.place);
      LocalPlayer player = Minecraft.getInstance().player;
      if (p != null && player != null) {
         RelicRulesData.Lockouts rule = defs().rules().lockouts(p.tome() ? RelicRun.Kind.TOME : RelicRun.Kind.HIDEOUT);
         RelicState.Lockout lock = RelicClientState.state().lockouts().get(p.id());
         String book = SkillTreeBackend.equippedBook(player);
         String selfName = player.getGameProfile().name();
         List<RelicChoiceRules.Member> members = new ArrayList<>();
         members.add(
            new RelicChoiceRules.Member(
               selfName,
               book == null ? "" : book,
               lock == null ? null : new RelicChoiceRules.Lock(lock.untilEpochMs(), lock.reason() == RelicState.Reason.DEATH),
               true
            )
         );

         for (RelicChoiceRules.Member other : RelicChoiceScreens.gateParty.apply(p.id())) {
            if (!other.you() && !other.name().equals(selfName)) {
               members.add(other);
            }
         }

         Map<String, Integer> carried = new HashMap<>();
         Map<String, RelicChoicePaint.ScrollInfo> scrolls = new LinkedHashMap<>();
         if (!p.tome()) {
            for (String id : p.offers()) {
               scrolls.put(id, scrollInfo(id));
               carried.put(id, RelicClientState.scrollCount(id));
            }
         }

         return new RelicChoicePaint.GateScene(
            p,
            rule.winLockoutMinutes(),
            rule.deathLockoutMinutes(),
            members,
            carried,
            scrolls,
            RelicClientState.nowEpochMs(),
            RelicChoiceScreens.gateRefusal.apply(p.id())
         );
      } else {
         return null;
      }
   }

   private double yawOf(String id, int i) {
      return (id.equals(this.choice.sel) ? this.choice.clock * 0.45 : Math.sin(this.choice.clock * 0.35 + i * 2.1) * 0.5 + 0.25)
         + this.turn.getOrDefault(id, 0.0);
   }

   private void paintIfChanged(int texel) {
      long now = RelicClientState.nowEpochMs();
      RelicChoicePaint.GateScene g = this.kind == RelicChoiceScreen.Kind.GATE ? this.gateScene() : null;
      boolean animated = this.kind == RelicChoiceScreen.Kind.TOME || !this.choice.opened() || this.choice.stage == RelicChoiceRules.Stage.TAKEN;
      String gateStamp = g == null ? "" : "|" + g.members() + "|" + g.refusal();
      String next = this.kind
         + "|"
         + this.choice.stage
         + "|"
         + this.choice.sel
         + "|"
         + this.hover
         + "|"
         + this.choice.asking()
         + "|"
         + this.choice.askReady()
         + "|"
         + this.choice.took
         + "|"
         + (this.kind == RelicChoiceScreen.Kind.GATE ? now / 1000L : (animated ? (long)Math.floor(this.choice.clock * 20.0) : -1L))
         + "|"
         + RelicClientState.partyRevision()
         + "|"
         + this.turn
         + "|"
         + texel
         + gateStamp;
      if (!next.equals(this.stamp) || this.surface == null) {
         this.stamp = next;
         if (this.surface == null) {
            this.surface = new CloverTexelSurface(840, 472);
         }

         Arrays.fill(this.surface.data, 0);
         this.out = new RelicChoicePaint.Out();
         switch (this.kind) {
            case TOME:
               RelicChoicePaint.paintTome(this.surface, this.out, this.tomeScene(), this.choice, this.hover, L);
               break;
            case SCROLL:
               RelicChoicePaint.paintScroll(this.surface, this.out, this.scrollScene(), this.choice, this.hover, L);
               break;
            case GATE:
               if (g != null) {
                  RelicChoicePaint.paintGate(this.surface, this.out, g, this.hover, L);
               }
         }

         SHEET.upload(this.surface);

         for (int i = 0; i < TOMES.length; i++) {
            if (i >= this.out.slots.size()) {
               this.tomeBoxes[i] = null;
            } else {
               RelicChoicePaint.TomeSlot slot = this.out.slots.get(i);
               int[] box = RelicTomeRaster.box(slot);
               int pw = box[2] * this.d;
               int ph = box[3] * this.d;
               if (this.tomeSurfaces[i] == null || this.tomeSurfaces[i].w != pw || this.tomeSurfaces[i].h != ph) {
                  this.tomeSurfaces[i] = new CloverTexelSurface(pw, ph);
               }

               RelicTomeRaster.draw(this.tomeSurfaces[i].data, box, this.d, slot, this.yawOf(slot.spinId(), slot.spinIndex()));
               TOMES[i].upload(this.tomeSurfaces[i]);
               this.tomeBoxes[i] = box;
            }
         }
      }
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
      if (this.minecraft.player == null) {
         this.onClose();
      } else {
         long nanos = Util.getNanos();
         this.choice.tick(this.lastNanos < 0L ? 0.0 : (nanos - this.lastNanos) / 1.0E9);
         this.lastNanos = nanos;
         if (this.choice.stage == RelicChoiceRules.Stage.CLOSED) {
            this.onClose();
         } else {
            if (this.kind == RelicChoiceScreen.Kind.GATE && this.enterSentAt >= 0.0) {
               String refusal = this.place != null ? RelicChoiceScreens.gateRefusal.apply(this.place) : null;
               if (refusal != null && !refusal.isEmpty()) {
                  this.enterSentAt = -1.0;
               } else if (RelicClientState.partyRevision() >= this.enterPendingRev + 2L && this.choice.clock - this.enterSentAt >= 0.08
                  || this.choice.clock - this.enterSentAt >= 0.4) {
                  this.enterSentAt = -1.0;
                  super.onClose();
                  return;
               }
            }

            CloverTexelFrame f = CloverTexelFrame.menu(this.minecraft.getWindow());
            this.d = Math.max(1, Math.min(4, f.t()));
            this.paintIfChanged(f.t());
            f.push(g.pose(), f.centreX(840), f.centreY(472));
            SHEET.draw(g, 0, 0);

            for (int i = 0; i < TOMES.length; i++) {
               int[] box = this.tomeBoxes[i];
               if (box != null) {
                  g.pose().pushMatrix();
                  g.pose().scale(1.0F / this.d);
                  TOMES[i].draw(g, box[0] * this.d, box[1] * this.d);
                  g.pose().popMatrix();
               }
            }

            g.pose().popMatrix();
            if (this.hover != null && !this.hover.equals("ask.wait")) {
               g.requestCursor(CursorTypes.POINTING_HAND);
            }
         }
      }
   }

   private int[] texelAt(double mouseX, double mouseY) {
      CloverTexelFrame f = CloverTexelFrame.menu(this.minecraft.getWindow());
      return new int[]{f.mouseTexel(mouseX, f.centreX(840)), f.mouseTexel(mouseY, f.centreY(472))};
   }

   private void act(@Nullable String id) {
      if (id != null) {
         if (this.kind == RelicChoiceScreen.Kind.GATE) {
            if (id.equals("leave")) {
               this.onClose();
            } else if (id.equals("enter") && this.enterSentAt < 0.0) {
               RelicChoicePaint.GateScene g = this.gateScene();
               if (g != null && RelicChoiceRules.canEnter(g.members(), g.now(), L, g.refusal())) {
                  this.enterPendingRev = RelicClientState.partyRevision();
                  this.enterSentAt = this.choice.clock;
                  StatSheetSounds.play("click");
                  RelicChoiceScreens.enter.accept(g.place().id());
               }
            }
         } else {
            RelicChoiceRules.Stage wasStage = this.choice.stage;
            boolean wasAsking = this.choice.asking();
            String wasSel = this.choice.sel;
            RelicChoiceRules.Effect e = this.choice.act(id);
            boolean changed = this.choice.stage != wasStage
               || this.choice.asking() != wasAsking
               || !Objects.equals(this.choice.sel, wasSel)
               || e != RelicChoiceRules.Effect.NONE;
            if (changed && !id.startsWith("turn.") && !id.startsWith("pip.")) {
               StatSheetSounds.play("click");
            }

            if (this.choice.stage != wasStage || this.choice.asking() != wasAsking) {
               this.hover = null;
            }

            if (e == RelicChoiceRules.Effect.TAKE && this.offer != null && this.choice.took != null) {
               int index = RelicChoiceRules.pickIndex(this.offer.relicIds(), this.choice.took);
               if (index >= 0) {
                  RelicChoiceScreens.markTaken(this.offer.pickId());
                  ClientPacketDistributor.sendToServer(new RelicPickPayload(this.offer.pickId(), index), new CustomPacketPayload[0]);
               }
            } else if (e == RelicChoiceRules.Effect.CLOSE) {
               this.onClose();
            }
         }
      }
   }

   boolean click(String id) {
      for (RelicChoicePaint.Region r : this.out.regions) {
         if (r.id().equals(id)) {
            String hit = this.out.at(r.x() + r.w() / 2, r.y() + r.h() / 2);
            if (!id.equals(hit)) {
               return false;
            }

            this.act(hit);
            return true;
         }
      }

      return false;
   }

   RelicChoiceRules.Choice choice() {
      return this.choice;
   }

   public void mouseMoved(double mouseX, double mouseY) {
      int[] t = this.texelAt(mouseX, mouseY);
      String next = this.out.at(t[0], t[1]);
      if (this.dragId == null) {
         StatSheetSounds.hover(this.hover, next);
      }

      this.hover = next;
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (event.button() != 0) {
         return false;
      } else {
         int[] t = this.texelAt(event.x(), event.y());
         String id = this.out.at(t[0], t[1]);
         if (id != null && id.startsWith("turn.")) {
            this.dragId = id.substring(5);
            this.dragX = t[0];
            this.dragFrom = this.turn.getOrDefault(this.dragId, 0.0);
         }

         this.act(id);
         return true;
      }
   }

   public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
      if (this.dragId == null) {
         return false;
      } else {
         int[] t = this.texelAt(event.x(), event.y());
         this.turn.put(this.dragId, this.dragFrom + (t[0] - this.dragX) * 0.045);
         return true;
      }
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      this.dragId = null;
      return true;
   }

   public boolean keyPressed(KeyEvent event) {
      int key = event.key();
      if (key == 256) {
         if (this.kind == RelicChoiceScreen.Kind.GATE) {
            this.onClose();
         } else {
            if (this.choice.asking()) {
               StatSheetSounds.play("click");
            }

            if (this.choice.escape() == RelicChoiceRules.Effect.CLOSE) {
               this.onClose();
            }
         }

         return true;
      } else if ((key == 257 || key == 335) && this.kind != RelicChoiceScreen.Kind.GATE) {
         if (!CloverPressGate.repeating(event)) {
            this.act(this.choice.asking() ? "ask.yes" : "take");
         }

         return true;
      } else {
         return super.keyPressed(event);
      }
   }

   static enum Kind {
      TOME,
      SCROLL,
      GATE;
   }
}
