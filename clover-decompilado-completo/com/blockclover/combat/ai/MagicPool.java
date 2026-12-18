package com.blockclover.combat.ai;

import com.blockclover.combat.CombatTable;
import com.blockclover.combat.magic.BanditMagicData;
import com.blockclover.combat.magic.BanditRoll;
import com.blockclover.magic.CloverGrimoires;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.Map.Entry;
import org.jspecify.annotations.Nullable;

public final class MagicPool {
   public static final String MANA_BOLT = "hage_three_leaf_mana_bolt";
   private static final Set<String> BOLT_ONLY = Set.of(
      "move",
      "lock",
      "lands",
      "windup",
      "windups",
      "holdAt",
      "shape",
      "speed",
      "lead",
      "error",
      "min",
      "max",
      "cooldown",
      "recovery",
      "tell",
      "ahead",
      "feet",
      "beside",
      "armour"
   );
   private static final Set<String> KIT_KEEPS = Set.of("id", "use", "weight", "boosts", "then", "onHit", "onMiss", "chance", "when", "token");

   private MagicPool() {
   }

   public static BanditMagicData released() {
      return MagicPool.Released.DATA;
   }

   static List<FighterDef.Option> options(FighterDef def, List<String> errors) {
      List<FighterDef.Option> out = new ArrayList<>();
      BanditMagicData data = BanditMagicData.get();
      boolean interruptibleShots = data.tuning().getOrDefault(def.id(), BanditMagicData.Tuning.DEFAULT).interruptibleShots();

      for (BanditMagicData.Spell spell : data.spells()) {
         JsonObject o = spell.option().deepCopy();
         if (interruptibleShots && spell.job().equals("shot")) {
            o.addProperty("armour", "none");
         }

         o.addProperty("id", spell.id());
         o.addProperty("spell", spell.id());
         o.addProperty("job", spell.job());
         String kind = o.has("kind") ? o.get("kind").getAsString() : "";
         if ((kind.equals("cast") || kind.equals("ward")) && !o.has("move")) {
            o.addProperty("move", spell.id());
         }

         String at = def.id() + ".magic." + spell.id();
         if (!CombatTable.get().moves().containsKey(spell.id())) {
            errors.add(at + ": spell '" + spell.id() + "' has no row in combat_table.json");
         }

         if (def.option(spell.id()) != null) {
            errors.add(at + ": the kit already has an option called " + spell.id());
         }

         out.add(FighterDef.option(o, errors, at));
      }

      return List.copyOf(out);
   }

   @Nullable
   public static FighterDef def(FighterDefs defs, String kitId, BanditRoll roll) {
      FighterDef base = defs.kit(kitId);
      return base == null ? null : def(base, defs.magic(base.id()), roll);
   }

   public static FighterDef def(FighterDef base, List<FighterDef.Option> pool, BanditRoll roll) {
      if (roll.present() && !roll.spells().isEmpty() && pool.stream().map(FighterDef.Option::id).toList().containsAll(roll.spells())) {
         List<FighterDef.Option> rolled = pool.stream().filter(ox -> roll.spells().contains(ox.text("spell", ""))).toList();
         FighterDef.Option shot = rolled.stream().filter(ox -> ox.text("job", "").equals("shot")).findFirst().orElse(null);
         List<FighterDef.Option> out = new ArrayList<>();
         boolean shotPlaced = false;

         for (FighterDef.Option o : base.options()) {
            if (!o.move().equals("hage_three_leaf_mana_bolt")) {
               out.add(o);
            } else if (shot != null) {
               out.add(asBolt(o, shot));
               shotPlaced = true;
            }
         }

         for (FighterDef.Option ox : rolled) {
            if (ox != shot || !shotPlaced) {
               out.add(ox);
            }
         }

         return base.withOptions(out);
      } else {
         return base;
      }
   }

   private static FighterDef.Option asBolt(FighterDef.Option bolt, FighterDef.Option shot) {
      JsonObject j = bolt.json().deepCopy();
      BOLT_ONLY.forEach(j::remove);

      for (Entry<String, JsonElement> e : shot.json().entrySet()) {
         if (!KIT_KEEPS.contains(e.getKey())) {
            j.add(e.getKey(), e.getValue().deepCopy());
         }
      }

      return FighterDef.option(j, new ArrayList<>(), bolt.id());
   }

   private static final class Released {
      static final BanditMagicData DATA = BanditMagicData.get()
         .only(id -> CloverGrimoires.move(id) != null && MagicPool.class.getResource("/assets/blockclover/moves/" + id + ".json") != null);
   }
}
