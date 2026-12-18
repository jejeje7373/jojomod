package com.blockclover.client.magic.book;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

final class NpcBookMotion {
   static final NpcBookMotion.Data DATA = (NpcBookMotion.Data)new Gson().fromJson(resource("npc_book_states"), NpcBookMotion.Data.class);
   private String state = "calm";
   private String previous = "calm";
   private double started = Double.NEGATIVE_INFINITY;
   private long castId = Long.MIN_VALUE;
   private NpcBookMotion.Pose from;
   private double ground;
   private static final NpcBookMotion.Rest CALM = rest("calm");
   private static final NpcBookMotion.Rest ALERT = rest("alert");

   static JsonObject resource(String name) {
      try {
         JsonObject var2;
         try (InputStreamReader reader = new InputStreamReader(
               Objects.requireNonNull(NpcBookMotion.class.getResourceAsStream("/assets/blockclover/grimoire/" + name + ".json")), StandardCharsets.UTF_8
            )) {
            var2 = JsonParser.parseReader(reader).getAsJsonObject();
         }

         return var2;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   static double smooth(double n) {
      double k = Math.clamp(n, 0.0, 1.0);
      return k * k * (3.0 - 2.0 * k);
   }

   private static double mix(double a, double b, double w) {
      return a + (b - a) * w;
   }

   private static Quaternionf rotation(double[] degrees) {
      return new Quaternionf().rotationZYX((float)Math.toRadians(degrees[2]), (float)Math.toRadians(degrees[1]), (float)Math.toRadians(degrees[0]));
   }

   void change(String next, long nextCast, double tick) {
      if (!this.state.equals(next) || nextCast != this.castId && (next.equals("cast") || DATA.states().get(next).turnPages())) {
         this.from = this.at(tick);
         this.previous = this.state;
         this.state = next;
         this.started = tick;
         this.castId = nextCast;
      }
   }

   private static NpcBookMotion.Rest rest(String name) {
      NpcBookMotion.Position p = DATA.states().get(name);
      return new NpcBookMotion.Rest(p, rotation(p.rot()));
   }

   NpcBookMotion.Rest settled(double tick) {
      if (tick - this.started < 24.0) {
         return null;
      } else {
         String var3 = this.state;

         return switch (var3) {
            case "calm" -> CALM;
            case "alert" -> ALERT;
            default -> null;
         };
      }
   }

   String state() {
      return this.state;
   }

   boolean defeated() {
      return this.state.equals("defeat");
   }

   void ground(double localGround) {
      this.ground = localGround;
   }

   NpcBookMotion.Pose at(double tick) {
      double age = Math.max(0.0, tick - this.started);
      NpcBookMotion.Cast c = DATA.cast();
      if (this.defeated()) {
         NpcBookMotion.Defeat d = DATA.defeat();
         double rest = this.ground + d.lie().lift() * this.from.scale();
         double fall = Math.sqrt(Math.max(0.0, this.from.at().y - rest) / d.gravity());
         double open = this.from.open() * (1.0 - smooth(age / d.closeTicks()));
         double flip = !(this.from.flip() < 0.0) && !(this.from.flip() + age >= c.flipTicks()) && open != 0.0 ? this.from.flip() + age : -1.0;
         return new NpcBookMotion.Pose(
            new Vec3(this.from.at().x, Math.max(rest, this.from.at().y - d.gravity() * age * age), this.from.at().z),
            new Quaternionf(this.from.rotation()).slerp(rotation(d.lie().rot()), (float)smooth(age / Math.max(0.001, fall))),
            this.from.scale(),
            open,
            this.from.aura() * (1.0 - smooth(age / d.auraOutTicks())),
            flip,
            1.0 - Math.clamp((age - fall - d.fadeDelayTicks()) / d.fadeTicks(), 0.0, 1.0)
         );
      } else {
         NpcBookMotion.Position s = DATA.states().get(this.state);
         double bob = s.bob() == null ? 0.0 : s.bob().amp() * Math.sin((Math.PI * 2) * tick / s.bob().periodTicks());
         Vec3 at = new Vec3(s.at()[0], s.at()[1] + bob, s.at()[2]);
         Quaternionf q = rotation(s.rot());
         double scale = s.scale();
         boolean cast = this.state.equals("cast") || s.turnPages();
         double targetOpen = s.open() / DATA.states().get("cast").open();
         double targetAura = this.state.equals("cast") ? c.auraPeak() : s.aura();
         double open = mix(this.from == null ? 0.0 : this.from.open(), targetOpen, smooth(age / (targetOpen > 0.0 ? c.openTicks() : c.closeTicks())));
         double previousAura = this.from == null ? 0.0 : this.from.aura();
         double fadeTicks = targetAura > 0.0 ? c.auraInTicks() : c.auraOutTicks() * Math.max(1.0, previousAura / c.auraPeak());
         double aura = mix(previousAura, targetAura, smooth(age / fadeTicks));
         double due = this.from != null && this.from.flip() >= 0.0 ? c.flipTicks() - this.from.flip() : 0.0;
         double flip = age < due ? this.from.flip() + age : -1.0;
         if (cast && flip < 0.0 && age >= c.flipAtTick()) {
            double turn = (age - c.flipAtTick()) % c.flipEveryTicks();
            if (turn < c.flipTicks() && (!(due > c.flipAtTick()) || !(age < c.flipAtTick() + c.flipEveryTicks()))) {
               flip = turn;
            }
         }

         if (this.from != null && age < s.blendTicks()) {
            double w = smooth(age / s.blendTicks());
            at = this.from.at().lerp(at, w);
            if (this.state.equals("calm") || this.previous.equals("calm")) {
               double[] arc = DATA.hipArc();
               at = at.add(new Vec3(arc[0], arc[1], arc[2]).scale(4.0 * w * (1.0 - w)));
            }

            q = new Quaternionf(this.from.rotation()).slerp(q, (float)w);
            scale = mix(this.from.scale(), scale, w);
         }

         return new NpcBookMotion.Pose(at, q, scale, open, aura, open > 0.0 ? flip : -1.0, 1.0);
      }
   }

   record Bob(double amp, double periodTicks) {
   }

   record Cast(
      double openTicks, double flipAtTick, double flipEveryTicks, double flipTicks, double closeTicks, double auraInTicks, double auraPeak, double auraOutTicks
   ) {
   }

   record Data(
      double cullBlocks,
      Map<String, NpcBookMotion.Position> states,
      double[] hipArc,
      NpcBookMotion.Cast cast,
      NpcBookMotion.Defeat defeat,
      Map<String, NpcBookMotion.Element> elements
   ) {
      String auraElement(String element, boolean authoredEdition) {
         NpcBookMotion.Element common = authoredEdition ? null : this.elements.get(element);
         return common == null ? element : common.aura();
      }
   }

   record Defeat(double closeTicks, double auraOutTicks, double gravity, NpcBookMotion.Lie lie, double fadeDelayTicks, double fadeTicks) {
   }

   record Element(String aura) {
   }

   record Lie(double[] rot, double lift) {
   }

   record Pose(Vec3 at, Quaternionf rotation, double scale, double open, double aura, double flip, double alpha) {
   }

   record Position(double[] at, double[] rot, double scale, double open, NpcBookMotion.Bob bob, double blendTicks, double aura, boolean turnPages) {
   }

   record Rest(NpcBookMotion.Position pose, Quaternionf rotation) {
   }
}
