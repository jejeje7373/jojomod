package com.blockclover.admin;

import com.blockclover.BlockClover;
import com.mojang.serialization.Codec;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

final class AdminData extends SavedData {
   static final Codec<AdminData> CODEC = CompoundTag.CODEC.xmap(AdminData::read, AdminData::write);
   private static final SavedDataType<AdminData> TYPE = new SavedDataType(BlockClover.id("kingdom_records"), AdminData::new, CODEC);
   final AdminLedger ledger = new AdminLedger();
   @Nullable
   AdminSnapshot cached;

   static AdminData of(MinecraftServer server) {
      return (AdminData)server.overworld().getDataStorage().computeIfAbsent(TYPE);
   }

   private static CompoundTag counts(Map<?, Long> values) {
      CompoundTag tag = new CompoundTag();
      values.forEach((key, n) -> tag.putLong(key.toString(), n));
      return tag;
   }

   private static void counts(CompoundTag tag, Map<String, Long> into) {
      for (String key : tag.keySet()) {
         into.put(key, tag.getLongOr(key, 0L));
      }
   }

   private CompoundTag write() {
      CompoundTag root = new CompoundTag();
      CompoundTag people = new CompoundTag();
      this.ledger.people.forEach((id, h) -> people.put(id.toString(), writeHistory(h)));
      root.put("players", people);
      root.put("causes", counts(this.ledger.causes));
      root.put("stepDeaths", counts(this.ledger.stepDeaths));
      ListTag bins = new ListTag();

      for (AdminSnapshot.Cell cell : this.ledger.cells.values()) {
         CompoundTag c = new CompoundTag();
         c.putString("dimension", cell.dimension());
         c.putInt("x", cell.x());
         c.putInt("z", cell.z());
         c.putString("area", cell.area());
         c.putLong("n", cell.deaths());
         bins.add(c);
      }

      root.put("cells", bins);
      return root;
   }

   private static AdminData read(CompoundTag root) {
      AdminData data = new AdminData();
      AdminLedger ledger = data.ledger;
      CompoundTag people = root.getCompoundOrEmpty("players");

      for (String key : people.keySet()) {
         try {
            UUID id = UUID.fromString(key);
            ledger.people.put(id, readHistory(id, people.getCompoundOrEmpty(key)));
         } catch (IllegalArgumentException var8) {
            BlockClover.LOGGER.warn("Skipping damaged Kingdom Records player key {}", key);
         }
      }

      counts(root.getCompoundOrEmpty("causes"), ledger.causes);
      counts(root.getCompoundOrEmpty("stepDeaths"), ledger.stepDeaths);

      for (Tag item : root.getListOrEmpty("cells")) {
         if (item instanceof CompoundTag c) {
            AdminLedger.Bin bin = new AdminLedger.Bin(c.getStringOr("dimension", ""), c.getIntOr("x", 0), c.getIntOr("z", 0));
            ledger.cells.put(bin, new AdminSnapshot.Cell(bin.dimension(), bin.x(), bin.z(), c.getStringOr("area", ""), c.getLongOr("n", 0L)));
         }
      }

      return data;
   }

   private static CompoundTag writeHistory(AdminLedger.History h) {
      CompoundTag p = new CompoundTag();
      p.putString("name", h.name);
      p.putString("race", h.race);
      p.putString("status", h.status);
      p.putString("book", h.book);
      p.putString("area", h.area);
      p.putString("step", h.step);
      p.putString("quitStep", h.online ? h.step : h.quitStep);
      p.putInt("level", h.level);
      p.putInt("returns", h.returns);
      p.putLong("first", h.firstSeen);
      p.putLong("last", h.lastSeen);
      p.putLong("sessions", h.sessions);
      p.putLong("total", h.total);
      p.putLong("active", h.active);
      p.putLong("deaths", h.deaths);
      p.put("levels", counts(h.levels));
      p.put("counters", counts(h.counters));
      CompoundTag steps = new CompoundTag();
      h.steps.forEach((k, n) -> steps.putLong(k, h.completed.contains(k) ? ~n : n));
      p.put("steps", steps);
      ListTag sessions = new ListTag();

      for (AdminSnapshot.Session s : h.sessions()) {
         CompoundTag t = new CompoundTag();
         t.putLong("start", s.start());
         t.putLong("end", s.end());
         t.putLong("active", s.active());
         t.putString("step", s.step());
         sessions.add(t);
      }

      p.put("recent", sessions);
      ListTag deaths = new ListTag();

      for (AdminSnapshot.Death d : h.recentDeaths) {
         CompoundTag t = new CompoundTag();
         t.putLong("at", d.at());
         t.putString("cause", d.cause());
         t.putString("dimension", d.dimension());
         t.putInt("x", d.x());
         t.putInt("y", d.y());
         t.putInt("z", d.z());
         t.putString("area", d.area());
         t.putString("step", d.step());
         deaths.add(t);
      }

      p.put("losses", deaths);
      return p;
   }

   private static AdminLedger.History readHistory(UUID id, CompoundTag p) {
      AdminLedger.History h = new AdminLedger.History(id);
      h.name = p.getStringOr("name", "");
      h.race = p.getStringOr("race", "");
      h.status = p.getStringOr("status", "");
      h.book = p.getStringOr("book", "");
      h.area = p.getStringOr("area", "");
      h.step = p.getStringOr("step", "");
      h.quitStep = p.getStringOr("quitStep", "");
      h.level = p.getIntOr("level", 1);
      h.returns = p.getIntOr("returns", 0);
      h.firstSeen = p.getLongOr("first", 0L);
      h.lastSeen = p.getLongOr("last", 0L);
      h.sessions = p.getLongOr("sessions", 0L);
      h.total = p.getLongOr("total", 0L);
      h.active = p.getLongOr("active", 0L);
      h.deaths = p.getLongOr("deaths", 0L);
      CompoundTag levels = p.getCompoundOrEmpty("levels");

      for (String key : levels.keySet()) {
         try {
            h.levels.put(Integer.parseInt(key), levels.getLongOr(key, 0L));
         } catch (NumberFormatException var9) {
            BlockClover.LOGGER.warn("Skipping damaged Kingdom Records level {}", key);
         }
      }

      counts(p.getCompoundOrEmpty("counters"), h.counters);
      CompoundTag steps = p.getCompoundOrEmpty("steps");

      for (String key : steps.keySet()) {
         long value = steps.getLongOr(key, 0L);
         if (value < 0L) {
            h.completed.add(key);
         }

         h.steps.put(key, value < 0L ? ~value : value);
      }

      for (Tag item : p.getListOrEmpty("recent")) {
         if (item instanceof CompoundTag t) {
            h.recentSessions
               .add(new AdminSnapshot.Session(t.getLongOr("start", 0L), t.getLongOr("end", 0L), t.getLongOr("active", 0L), t.getStringOr("step", "")));
            if (h.recentSessions.size() >= 12) {
               break;
            }
         }
      }

      for (Tag itemx : p.getListOrEmpty("losses")) {
         if (itemx instanceof CompoundTag tx) {
            h.recentDeaths
               .add(
                  new AdminSnapshot.Death(
                     tx.getLongOr("at", 0L),
                     tx.getStringOr("cause", ""),
                     tx.getStringOr("dimension", ""),
                     tx.getIntOr("x", 0),
                     tx.getIntOr("y", 0),
                     tx.getIntOr("z", 0),
                     tx.getStringOr("area", ""),
                     tx.getStringOr("step", "")
                  )
               );
            if (h.recentDeaths.size() >= 12) {
               break;
            }
         }
      }

      return h;
   }
}
