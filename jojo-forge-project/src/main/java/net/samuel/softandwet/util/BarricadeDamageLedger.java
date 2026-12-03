package net.samuel.softandwet.util;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;

public final class BarricadeDamageLedger extends SavedData {
   private final Map<UUID, BarricadeDamageLedger.Entry> casts = new HashMap<>();

   public static float limit(ServerLevel level, UUID cast, Player target, float damage) {
      ServerLevel overworld = level.getServer().overworld();
      BarricadeDamageLedger ledger = (BarricadeDamageLedger)overworld.getDataStorage()
         .computeIfAbsent(BarricadeDamageLedger::load, BarricadeDamageLedger::new, "jcraft_saw_barricade_damage");
      long now = overworld.getGameTime();
      ledger.casts.values().removeIf(entryx -> entryx.expiresAt < now);
      BarricadeDamageLedger.Entry entry = ledger.casts
         .computeIfAbsent(cast, ignored -> new BarricadeDamageLedger.Entry(now + 240L, new BarricadeDamageBudget()));
      float allowed = entry.budget.spend(target.getUUID(), damage);
      ledger.setDirty();
      return allowed;
   }

   private static BarricadeDamageLedger load(CompoundTag tag) {
      BarricadeDamageLedger ledger = new BarricadeDamageLedger();

      for (Tag element : tag.getList("Casts", 10)) {
         CompoundTag cast = (CompoundTag)element;
         if (cast.hasUUID("Id")) {
            BarricadeDamageBudget budget = new BarricadeDamageBudget();

            for (Tag hit : cast.getList("Targets", 10)) {
               CompoundTag target = (CompoundTag)hit;
               if (target.hasUUID("Id")) {
                  budget.restore(target.getUUID("Id"), target.getFloat("Damage"));
               }
            }

            ledger.casts.put(cast.getUUID("Id"), new BarricadeDamageLedger.Entry(cast.getLong("Expires"), budget));
         }
      }

      return ledger;
   }

   public CompoundTag save(CompoundTag tag) {
      ListTag entries = new ListTag();
      this.casts.forEach((id, entry) -> {
         CompoundTag cast = new CompoundTag();
         cast.putUUID("Id", id);
         cast.putLong("Expires", entry.expiresAt);
         ListTag targets = new ListTag();
         entry.budget.snapshot().forEach((target, damage) -> {
            CompoundTag hit = new CompoundTag();
            hit.putUUID("Id", target);
            hit.putFloat("Damage", damage);
            targets.add(hit);
         });
         cast.put("Targets", targets);
         entries.add(cast);
      });
      tag.put("Casts", entries);
      return tag;
   }

   private static record Entry(long expiresAt, BarricadeDamageBudget budget) {
   }
}
