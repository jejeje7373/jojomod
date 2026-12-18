package com.blockclover.relic.spell;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;
import org.jspecify.annotations.Nullable;

public final class TomePowerConfig {
   private static final String RESOURCE = "/data/blockclover/relic/tome_powers.json";
   @Nullable
   private static volatile TomePowerConfig cached;
   private final double bodyRadius;
   private final double bodyHeight;
   private final double drop;
   private final int emerge;
   private final TomePowerConfig.BindDefaults bind;
   private final TomePowerConfig.ConfinementSpec confinement;
   private final TomePowerConfig.BindingSpec binding;
   private final TomePowerConfig.ReversalSpec reversal;
   private final Map<String, TomePowerConfig.ProjectileSpec> projectiles;
   private final TomePowerConfig.WardenProfile warden;

   private TomePowerConfig(
      double bodyRadius,
      double bodyHeight,
      double drop,
      int emerge,
      TomePowerConfig.BindDefaults bind,
      TomePowerConfig.ConfinementSpec confinement,
      TomePowerConfig.BindingSpec binding,
      TomePowerConfig.ReversalSpec reversal,
      Map<String, TomePowerConfig.ProjectileSpec> projectiles,
      TomePowerConfig.WardenProfile warden
   ) {
      this.bodyRadius = bodyRadius;
      this.bodyHeight = bodyHeight;
      this.drop = drop;
      this.emerge = emerge;
      this.bind = bind;
      this.confinement = confinement;
      this.binding = binding;
      this.reversal = reversal;
      this.projectiles = Collections.unmodifiableMap(projectiles);
      this.warden = warden;
   }

   public static TomePowerConfig get() {
      TomePowerConfig c = cached;
      if (c == null) {
         try (InputStream in = TomePowerConfig.class.getResourceAsStream("/data/blockclover/relic/tome_powers.json")) {
            if (in == null) {
               throw new IllegalStateException("missing /data/blockclover/relic/tome_powers.json");
            }

            c = parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
            cached = c;
         } catch (IOException var6) {
            throw new UncheckedIOException(var6);
         }
      }

      return c;
   }

   public static TomePowerConfig parse(JsonObject root) {
      double bodyRadius = root.get("bodyRadius").getAsDouble();
      double bodyHeight = root.get("bodyHeight").getAsDouble();
      double drop = root.get("drop").getAsDouble();
      int emerge = root.get("emerge").getAsInt();
      JsonObject b = root.getAsJsonObject("bind");
      TomePowerConfig.BindDefaults bind = new TomePowerConfig.BindDefaults(
         b.get("maxTicks").getAsInt(), b.get("pressCut").getAsInt(), b.get("pressGap").getAsInt(), b.get("immune").getAsInt()
      );
      JsonObject moves = root.getAsJsonObject("moves");
      JsonObject confRaw = moves.getAsJsonObject("confinement");
      JsonObject bindRaw = moves.getAsJsonObject("binding");
      JsonObject revRaw = moves.getAsJsonObject("reversal");
      TomePowerConfig.ConfinementSpec confinement = parseConfinement(emerge, confRaw, null);
      TomePowerConfig.BindingSpec binding = parseBinding(emerge, bind.immune(), bindRaw, null);
      TomePowerConfig.ReversalSpec reversal = parseReversal(emerge, revRaw, null);
      Map<String, TomePowerConfig.ProjectileSpec> projectiles = new LinkedHashMap<>();
      JsonObject projObj = revRaw.getAsJsonObject("projectiles");
      if (projObj != null) {
         for (Entry<String, JsonElement> e : projObj.entrySet()) {
            JsonObject p = e.getValue().getAsJsonObject();
            projectiles.put(
               e.getKey(),
               new TomePowerConfig.ProjectileSpec(
                  e.getKey(),
                  p.get("kind").getAsString(),
                  p.get("element").getAsString(),
                  p.has("pieces") ? p.get("pieces").getAsInt() : 1,
                  p.has("spread") ? p.get("spread").getAsDouble() : 0.0,
                  p.has("speed") ? p.get("speed").getAsDouble() : 0.0,
                  p.get("radius").getAsDouble(),
                  p.get("damage").getAsDouble(),
                  p.get("range").getAsDouble()
               )
            );
         }
      }

      JsonObject w = root.getAsJsonObject("boss").getAsJsonObject("warden");
      JsonObject ps = w.getAsJsonObject("partyScale");
      JsonObject wm = w.getAsJsonObject("moves");
      TomePowerConfig.WardenProfile warden = new TomePowerConfig.WardenProfile(
         w.get("baseHealth").getAsInt(),
         w.get("scale").getAsDouble(),
         w.get("bindGap").getAsInt(),
         doubles(ps.getAsJsonArray("hp")),
         doubles(ps.getAsJsonArray("damage")),
         doubles(ps.getAsJsonArray("pace")),
         parseConfinement(emerge, confRaw, wm.getAsJsonObject("confinement")),
         parseBinding(emerge, bind.immune(), bindRaw, wm.getAsJsonObject("binding")),
         parseReversal(emerge, revRaw, wm.getAsJsonObject("reversal"))
      );
      return new TomePowerConfig(bodyRadius, bodyHeight, drop, emerge, bind, confinement, binding, reversal, projectiles, warden);
   }

   private static JsonObject merge(JsonObject base, @Nullable JsonObject over) {
      JsonObject out = base.deepCopy();
      if (over == null) {
         return out;
      } else {
         for (Entry<String, JsonElement> e : over.entrySet()) {
            if ("fromEmerge".equals(e.getKey()) && out.has("fromEmerge")) {
               JsonObject fe = out.getAsJsonObject("fromEmerge");

               for (Entry<String, JsonElement> f : e.getValue().getAsJsonObject().entrySet()) {
                  fe.add(f.getKey(), f.getValue());
               }
            } else {
               out.add(e.getKey(), e.getValue());
            }
         }

         return out;
      }
   }

   private static TomePowerConfig.ConfinementSpec parseConfinement(int emerge, JsonObject base, @Nullable JsonObject over) {
      JsonObject m = merge(base, over);
      JsonObject fe = m.getAsJsonObject("fromEmerge");
      return new TomePowerConfig.ConfinementSpec(
         m.get("move").getAsString(),
         m.get("cooldown").getAsInt(),
         m.get("range").getAsDouble(),
         emerge + fe.get("warnFrom").getAsInt(),
         emerge + fe.get("lock").getAsInt(),
         emerge + fe.get("rise").getAsInt(),
         emerge + fe.get("riseEnd").getAsInt(),
         emerge + fe.get("busyTo").getAsInt(),
         m.get("hold").getAsInt(),
         m.get("holdOutside").getAsInt(),
         m.get("fade").getAsInt(),
         m.get("breakShow").getAsInt(),
         m.get("radius").getAsDouble(),
         m.get("segments").getAsInt(),
         m.get("height").getAsDouble(),
         m.get("thickness").getAsDouble(),
         m.get("segmentHealth").getAsDouble(),
         m.get("nudge").getAsDouble(),
         m.get("sample").getAsDouble()
      );
   }

   private static TomePowerConfig.BindingSpec parseBinding(int emerge, int defaultImmune, JsonObject base, @Nullable JsonObject over) {
      JsonObject m = merge(base, over);
      JsonObject fe = m.getAsJsonObject("fromEmerge");
      return new TomePowerConfig.BindingSpec(
         m.get("move").getAsString(),
         m.get("cooldown").getAsInt(),
         m.get("range").getAsDouble(),
         emerge + fe.get("warnFrom").getAsInt(),
         emerge + fe.get("lock").getAsInt(),
         emerge + fe.get("leave").getAsInt(),
         emerge + fe.get("anchor").getAsInt(),
         emerge + fe.get("busyTo").getAsInt(),
         emerge + fe.get("end").getAsInt(),
         m.get("radius").getAsDouble(),
         m.get("slamRadius").getAsDouble(),
         m.get("slamDamage").getAsDouble(),
         m.get("maxChains").getAsInt(),
         m.get("chainSpeed").getAsDouble(),
         m.get("chainMinFlight").getAsInt(),
         m.get("chainHeight").getAsDouble(),
         m.get("chainWidth").getAsDouble(),
         m.get("missOff").getAsDouble(),
         m.get("missShow").getAsInt(),
         m.get("catchDamage").getAsDouble(),
         m.get("dragTicks").getAsInt(),
         m.get("dragTo").getAsDouble(),
         m.get("root").getAsInt(),
         m.has("immune") ? m.get("immune").getAsInt() : defaultImmune
      );
   }

   private static TomePowerConfig.ReversalSpec parseReversal(int emerge, JsonObject base, @Nullable JsonObject over) {
      JsonObject m = merge(base, over);
      JsonObject fe = m.getAsJsonObject("fromEmerge");
      JsonObject pulse = m.getAsJsonObject("pulse");
      return new TomePowerConfig.ReversalSpec(
         m.get("move").getAsString(),
         m.get("cooldown").getAsInt(),
         fe.has("warnFrom") ? emerge + fe.get("warnFrom").getAsInt() : null,
         emerge + fe.get("form").getAsInt(),
         emerge + fe.get("open").getAsInt(),
         emerge + fe.get("close").getAsInt(),
         m.get("distance").getAsDouble(),
         m.get("width").getAsDouble(),
         m.get("height").getAsDouble(),
         m.get("maxHeld").getAsInt(),
         m.get("orbit").getAsDouble(),
         m.get("spin").getAsDouble(),
         m.get("drawIn").getAsInt(),
         m.get("cameFrom").getAsDouble(),
         m.get("aimHeight").getAsDouble(),
         m.get("releaseShow").getAsInt(),
         pulse.get("length").getAsDouble(),
         pulse.get("width").getAsDouble(),
         m.has("releaseWarn") ? m.get("releaseWarn").getAsInt() : 0,
         m.has("releaseWarnWidth") ? m.get("releaseWarnWidth").getAsDouble() : 1.4
      );
   }

   private static double[] doubles(JsonArray arr) {
      double[] out = new double[arr.size()];

      for (int i = 0; i < arr.size(); i++) {
         out[i] = arr.get(i).getAsDouble();
      }

      return out;
   }

   public double bodyRadius() {
      return this.bodyRadius;
   }

   public double bodyHeight() {
      return this.bodyHeight;
   }

   public double drop() {
      return this.drop;
   }

   public int emerge() {
      return this.emerge;
   }

   public TomePowerConfig.BindDefaults bind() {
      return this.bind;
   }

   public TomePowerConfig.ConfinementSpec confinement(boolean wardenProfile) {
      return wardenProfile ? this.warden.confinement() : this.confinement;
   }

   public TomePowerConfig.BindingSpec binding(boolean wardenProfile) {
      return wardenProfile ? this.warden.binding() : this.binding;
   }

   public TomePowerConfig.ReversalSpec reversal(boolean wardenProfile) {
      return wardenProfile ? this.warden.reversal() : this.reversal;
   }

   public Map<String, TomePowerConfig.ProjectileSpec> projectiles() {
      return this.projectiles;
   }

   @Nullable
   public TomePowerConfig.ProjectileSpec projectile(String moveId) {
      return this.projectiles.get(moveId);
   }

   public TomePowerConfig.WardenProfile warden() {
      return this.warden;
   }

   public record BindDefaults(int maxTicks, int pressCut, int pressGap, int immune) {
   }

   public record BindingSpec(
      String move,
      int cooldown,
      double range,
      int warnFrom,
      int lock,
      int leave,
      int anchor,
      int busyTo,
      int end,
      double radius,
      double slamRadius,
      double slamDamage,
      int maxChains,
      double chainSpeed,
      int chainMinFlight,
      double chainHeight,
      double chainWidth,
      double missOff,
      int missShow,
      double catchDamage,
      int dragTicks,
      double dragTo,
      int root,
      int immune
   ) {
   }

   public record ConfinementSpec(
      String move,
      int cooldown,
      double range,
      int warnFrom,
      int lock,
      int rise,
      int riseEnd,
      int busyTo,
      int hold,
      int holdOutside,
      int fade,
      int breakShow,
      double radius,
      int segments,
      double height,
      double thickness,
      double segmentHealth,
      double nudge,
      double sample
   ) {
   }

   public record ProjectileSpec(String move, String kind, String element, int pieces, double spread, double speed, double radius, double damage, double range) {
   }

   public record ReversalSpec(
      String move,
      int cooldown,
      @Nullable Integer warnFrom,
      int form,
      int open,
      int close,
      double distance,
      double width,
      double height,
      int maxHeld,
      double orbit,
      double spin,
      int drawIn,
      double cameFrom,
      double aimHeight,
      int releaseShow,
      double pulseLength,
      double pulseWidth,
      int releaseWarn,
      double releaseWarnWidth
   ) {
   }

   public record WardenProfile(
      int baseHealth,
      double scale,
      int bindGap,
      double[] hpScale,
      double[] damageScale,
      double[] paceBonus,
      TomePowerConfig.ConfinementSpec confinement,
      TomePowerConfig.BindingSpec binding,
      TomePowerConfig.ReversalSpec reversal
   ) {
      public TomePowerConfig.WardenScale scaleFor(int partySize) {
         int n = Math.max(1, Math.min(4, partySize)) - 1;
         double hp = n < this.hpScale.length ? this.hpScale[n] : 1.0;
         double dmg = n < this.damageScale.length ? this.damageScale[n] : 1.0;
         double pace = n < this.paceBonus.length ? this.paceBonus[n] : 0.0;
         return new TomePowerConfig.WardenScale(n + 1, hp, dmg, pace, (int)Math.round(this.baseHealth * hp));
      }
   }

   public record WardenScale(int party, double hp, double damage, double pace, int maxHealth) {
   }
}
