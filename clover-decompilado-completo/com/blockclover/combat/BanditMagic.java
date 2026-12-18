package com.blockclover.combat;

import com.blockclover.combat.ai.FighterDef;
import com.blockclover.combat.ai.FighterDefs;
import com.blockclover.combat.ai.MagicPool;
import com.blockclover.combat.magic.BanditMagicData;
import com.blockclover.combat.magic.BanditMagicRules;
import com.blockclover.combat.magic.BanditRoll;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.Map.Entry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

public final class BanditMagic {
   public static final MapCodec<BanditRoll> CODEC = RecordCodecBuilder.mapCodec(
      i -> i.group(
            Codec.STRING.optionalFieldOf("element", "").forGetter(BanditRoll::element),
            Codec.STRING.listOf().optionalFieldOf("spells", List.of()).forGetter(BanditRoll::spells),
            Codec.STRING.optionalFieldOf("cover", "").forGetter(BanditRoll::cover)
         )
         .apply(i, BanditRoll::new)
   );
   private static final int ENCOUNTER_TICKS = 200;
   private static final Map<Level, Map<String, BanditMagic.Encounter>> BY_LEVEL = new WeakHashMap<>();

   private BanditMagic() {
   }

   public static BanditRoll roll(@Nullable Entity entity) {
      if (entity == null) {
         return BanditRoll.NONE;
      } else {
         BanditRoll roll = (BanditRoll)entity.getExistingDataOrNull(CloverCombat.BANDIT_MAGIC);
         return roll == null ? BanditRoll.NONE : roll;
      }
   }

   static FighterDef prepare(Mob fighter, FighterDef def, String kit, String role, String groupId, @Nullable UUID owner) {
      BanditMagicData data = MagicPool.released();
      List<FighterDef.Option> pool = FighterDefs.get().magic(def.id());
      if (!pool.isEmpty() && BanditMagicRules.rolls(data, kit, role)) {
         BanditRoll roll = roll(fighter);
         if (!roll.present()) {
            long seed = BanditMagicRules.seed(fighter.getUUID());
            roll = Combat.claimOf(fighter).present() ? BanditMagicRules.roll(data, seed, kit, role) : bag(data, fighter, groupId, owner).roll(seed, kit, role);
            fighter.setData(CloverCombat.BANDIT_MAGIC, roll);
         }

         return MagicPool.def(def, pool.stream().filter(o -> data.spell(o.id()) != null).toList(), roll);
      } else {
         return def;
      }
   }

   private static BanditMagicRules.Bag bag(BanditMagicData data, Mob fighter, String groupId, @Nullable UUID owner) {
      long now = fighter.level().getGameTime();
      String key = !groupId.isEmpty() ? groupId : (owner == null ? "public" : owner.toString());
      Map<String, BanditMagic.Encounter> encounters = BY_LEVEL.computeIfAbsent(
         fighter.level(), level -> new LinkedHashMap<String, BanditMagic.Encounter>(16, 0.75F, true) {
            @Override
            protected boolean removeEldestEntry(Entry<String, BanditMagic.Encounter> eldest) {
               return this.size() > 64;
            }
         }
      );
      BanditMagic.Encounter open = encounters.get(key);
      BanditMagicRules.Bag bag = open != null && now >= open.last() && now - open.last() <= 200L
         ? open.bag()
         : new BanditMagicRules.Bag(data, key.hashCode() * 25214903917L + now);
      encounters.put(key, new BanditMagic.Encounter(bag, now));
      return bag;
   }

   private record Encounter(BanditMagicRules.Bag bag, long last) {
   }
}
