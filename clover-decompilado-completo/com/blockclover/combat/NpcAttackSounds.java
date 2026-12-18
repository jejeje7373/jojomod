package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.encounter.FightCueOrigin;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class NpcAttackSounds {
   public static final String PATH = "/assets/blockclover/combat/npc_attack_sounds.json";
   public static final Map<String, NpcAttackSounds.Npc> NPCS = load(
      NpcAttackSounds.class.getResourceAsStream("/assets/blockclover/combat/npc_attack_sounds.json")
   );
   private static final Map<NpcAttackSounds.Row, Integer> LAST = new IdentityHashMap<>();

   private NpcAttackSounds() {
   }

   public static boolean play(Entity npc, String attackId, NpcAttackSounds.Phase phase) {
      if (!npc.isSilent() && npc.level() instanceof ServerLevel level) {
         String var14 = Objects.requireNonNullElse(Combat.kitOf(npc), "");
         NpcAttackSounds.Npc entry = NPCS.get(var14);
         if (entry == null && FighterLooks.wolf(var14)) {
            entry = NPCS.get("wolf");
         }

         NpcAttackSounds.Row row = entry == null ? null : entry.attacks().getOrDefault(attackId, Map.of()).get(phase);
         if (row == null) {
            return false;
         } else {
            RandomSource random = npc.getRandom();
            int n = row.sounds().size();
            int before = LAST.getOrDefault(row, -1);
            int pick = n == 1 ? 0 : (before < 0 ? random.nextInt(n) : (before + 1 + random.nextInt(n - 1)) % n);
            LAST.put(row, pick);
            SoundEvent sound = (SoundEvent)BuiltInRegistries.SOUND_EVENT.getValue(BlockClover.id(row.sounds().get(pick)));
            if (sound == null) {
               return false;
            } else {
               float pitch = row.pitchMin() + random.nextFloat() * (row.pitchMax() - row.pitchMin());
               Vec3 at = npc.getBoundingBox().getCenter();
               FightCueOrigin.sound(level, npc, at, sound, entry.bus(), row.volume(), pitch);
               return true;
            }
         }
      } else {
         return false;
      }
   }

   public static Map<String, Integer> ownSounds() {
      LinkedHashMap<String, Integer> own = new LinkedHashMap<>();

      for (NpcAttackSounds.Npc npc : NPCS.values()) {
         for (Map<NpcAttackSounds.Phase, NpcAttackSounds.Row> phases : npc.attacks().values()) {
            for (NpcAttackSounds.Row row : phases.values()) {
               for (String id : row.sounds()) {
                  if (id.startsWith("npc/")) {
                     own.put(id, row.distance());
                  }
               }
            }
         }
      }

      return own;
   }

   public static Set<String> soundIds() {
      LinkedHashSet<String> ids = new LinkedHashSet<>();
      NPCS.values().forEach(npc -> npc.attacks().values().forEach(p -> p.values().forEach(r -> ids.addAll(r.sounds()))));
      return ids;
   }

   public static Map<String, NpcAttackSounds.Npc> parse(JsonObject sheet) {
      LinkedHashMap<String, NpcAttackSounds.Npc> npcs = new LinkedHashMap<>();

      for (Entry<String, JsonElement> npc : sheet.getAsJsonObject("npcs").entrySet()) {
         JsonObject body = npc.getValue().getAsJsonObject();
         SoundSource bus = body.get("bus").getAsString().equals("neutral") ? SoundSource.NEUTRAL : SoundSource.HOSTILE;
         LinkedHashMap<String, Map<NpcAttackSounds.Phase, NpcAttackSounds.Row>> attacks = new LinkedHashMap<>();

         for (Entry<String, JsonElement> attack : body.getAsJsonObject("attacks").entrySet()) {
            EnumMap<NpcAttackSounds.Phase, NpcAttackSounds.Row> phases = new EnumMap<>(NpcAttackSounds.Phase.class);

            for (Entry<String, JsonElement> phase : attack.getValue().getAsJsonObject().entrySet()) {
               JsonObject row = phase.getValue().getAsJsonObject();
               JsonArray pitch = row.getAsJsonArray("pitch");
               phases.put(
                  NpcAttackSounds.Phase.valueOf(phase.getKey().toUpperCase(Locale.ROOT)),
                  new NpcAttackSounds.Row(
                     row.getAsJsonArray("sounds").asList().stream().<String>map(JsonElement::getAsString).toList(),
                     row.get("volume").getAsFloat(),
                     pitch.get(0).getAsFloat(),
                     pitch.get(1).getAsFloat(),
                     row.get("distance").getAsInt()
                  )
               );
            }

            attacks.put(attack.getKey(), Map.copyOf(phases));
         }

         npcs.put(npc.getKey(), new NpcAttackSounds.Npc(bus, Map.copyOf(attacks)));
      }

      return Map.copyOf(npcs);
   }

   static Map<String, NpcAttackSounds.Npc> load(InputStream stream) {
      try {
         Map var2;
         try (InputStreamReader reader = new InputStreamReader(
               Objects.requireNonNull(stream, "/assets/blockclover/combat/npc_attack_sounds.json"), StandardCharsets.UTF_8
            )) {
            var2 = parse(JsonParser.parseReader(reader).getAsJsonObject());
         }

         return var2;
      } catch (Exception var6) {
         BlockClover.LOGGER.error("NPC attack sounds: could not read {}", "/assets/blockclover/combat/npc_attack_sounds.json", var6);
         return Map.of();
      }
   }

   public record Npc(SoundSource bus, Map<String, Map<NpcAttackSounds.Phase, NpcAttackSounds.Row>> attacks) {
   }

   public static enum Phase {
      WINDUP,
      SWING,
      CONTACT;
   }

   public record Row(List<String> sounds, float volume, float pitchMin, float pitchMax, int distance) {
      public Row(List<String> sounds, float volume, float pitchMin, float pitchMax, int distance) {
         if (sounds.isEmpty()) {
            throw new IllegalArgumentException("An NPC attack sound needs at least one recording");
         } else {
            for (String id : sounds) {
               if (id.isEmpty()) {
                  throw new IllegalArgumentException("An NPC attack sound ID is empty");
               }

               BlockClover.id(id);
            }

            if (Float.isFinite(volume)
               && !(volume <= 0.0F)
               && Float.isFinite(pitchMin)
               && !(pitchMin <= 0.0F)
               && Float.isFinite(pitchMax)
               && !(pitchMax < pitchMin)
               && distance > 0) {
               this.sounds = sounds;
               this.volume = volume;
               this.pitchMin = pitchMin;
               this.pitchMax = pitchMax;
               this.distance = distance;
            } else {
               throw new IllegalArgumentException("Invalid NPC attack sound volume, pitch or distance");
            }
         }
      }
   }
}
