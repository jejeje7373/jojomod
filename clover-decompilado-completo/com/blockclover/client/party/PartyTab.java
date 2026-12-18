package com.blockclover.client.party;

import com.blockclover.client.CloverPressGate;
import com.blockclover.client.ui.paint.PartyPage;
import com.blockclover.client.ui.sound.StatSheetSounds;
import com.blockclover.party.PartyPayloads;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

public final class PartyTab {
   private final PartyPage.Ui ui = new PartyPage.Ui();
   @Nullable
   private PartyPage.View view;
   private long builtAt;
   private boolean builtOpen;
   private boolean sent;
   private final BiConsumer<PartyPayloads.Action, String> send = (action, id) -> {
      this.sent = true;
      ClientParties.send(action, UUID.fromString(id));
   };

   public PartyPage.State state(boolean open, int level, boolean notice) {
      long now = Util.getMillis();
      if (open) {
         ClientParties.refreshRoster();
      }

      if (this.view == null || this.builtOpen != open || now - this.builtAt >= 50L) {
         this.view = read(open, level);
         this.builtAt = now;
         this.builtOpen = open;
      }

      return new PartyPage.State(this.ui, this.view, this.ui.focused() && now / 500L % 2L == 0L, notice);
   }

   private static PartyPage.View read(boolean open, int level) {
      LocalPlayer player = Minecraft.getInstance().player;
      String self = player == null ? "" : player.getUUID().toString();
      List<PartyPayloads.RosterRow> roster = ClientParties.roster();
      UUID leader = ClientParties.leader();
      return new PartyPage.View(
         self,
         open ? roster.stream().map(r -> new PartyPage.Row(r.id().toString(), r.name(), r.level(), r.party())).toList() : List.of(),
         ClientParties.named()
            .stream()
            .map(
               m -> {
                  String id = m.id().toString();
                  PartyPayloads.Frame f = ClientParties.frame(m.id());
                  Integer at = id.equals(self)
                     ? level
                     : (
                        f != null && f.level() > 0
                           ? f.level()
                           : roster.stream().filter(r -> r.id().equals(m.id())).map(PartyPayloads.RosterRow::level).findFirst().orElse(null)
                     );
                  return new PartyPage.Seat(id, m.name(), m.online(), at);
               }
            )
            .toList(),
         leader == null ? null : leader.toString(),
         ClientParties.openInvites(),
         ClientParties.blocked().stream().map(b -> new PartyPage.Blocked(b.id().toString(), b.name())).toList(),
         ClientParties.size()
      );
   }

   public void faces(GuiGraphicsExtractor g) {
      for (PartyPage.Face f : this.ui.faces()) {
         PartyFaces.draw(g, UUID.fromString(f.id()), f.x(), f.y(), f.dim());
      }
   }

   public void click(String region) {
      StatSheetSounds.play("click");
      if (this.view != null) {
         PartyPage.click(this.ui, this.view, region, this.send);
      }
   }

   public boolean key(KeyEvent event) {
      if (!event.hasControlDown() && !event.hasAltDown()) {
         String name = switch (event.key()) {
            case 256 -> "Escape";
            case 257, 335 -> "Enter";
            case 258 -> "Tab";
            case 259 -> "Backspace";
            case 261 -> "Delete";
            case 262 -> "ArrowRight";
            case 263 -> "ArrowLeft";
            case 264 -> "ArrowDown";
            case 265 -> "ArrowUp";
            default -> "";
         };
         return name.isEmpty() ? this.ui.focused() : this.press(name, CloverPressGate.repeating(event));
      } else {
         return this.ui.focused();
      }
   }

   public boolean typed(CharacterEvent event) {
      String k = event.codepointAsString();
      return (this.ui.focused() || k.equals("/")) && this.press(k, false);
   }

   private boolean press(String key, boolean repeat) {
      if (this.view == null) {
         return false;
      } else {
         String query = this.ui.query();
         List<?> before = this.ui.picked();
         this.sent = false;
         boolean used = PartyPage.key(this.ui, this.view, key, repeat, this.send);
         if (this.sent || query.equals(this.ui.query()) && !before.equals(this.ui.picked())) {
            StatSheetSounds.play("click");
         }

         return used;
      }
   }

   public boolean wheel(int x, int y, int dir) {
      return PartyPage.wheel(this.ui, x, y, dir);
   }

   public boolean grab(int x, int y) {
      return PartyPage.grab(this.ui, x, y);
   }

   public boolean drag(int y) {
      return PartyPage.drag(this.ui, y);
   }

   public void letGo() {
      PartyPage.letGo(this.ui);
   }

   public PartyPage.Ui ui() {
      return this.ui;
   }
}
