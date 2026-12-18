package com.blockclover.combat.ai;

import com.blockclover.combat.Combat;
import com.blockclover.combat.CombatTable;
import com.blockclover.combat.FighterLooks;
import com.blockclover.combat.NpcAttackSounds;
import com.blockclover.encounter.FightCueOrigin;
import com.blockclover.npc.CloverFighter;
import com.blockclover.registry.CloverSounds;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class RoadFighterAudio {
   private static final JsonObject SHEET;
   private static final Map<String, String> ALIASES = new HashMap<>();
   private static final Map<String, Set<String>> ENCOUNTER_OPTIONS = new HashMap<>();
   private static final Map<String, Map<String, JsonArray>> PREPARATIONS = new HashMap<>();
   private static final ArrayDeque<RoadFighterAudio.Pending> PENDING = new ArrayDeque<>();
   private final Map<JsonArray, Integer> last = new IdentityHashMap<>();
   @Nullable
   private JsonObject kit;
   private JsonObject voice;
   private JsonObject feet;
   private SoundSource source = SoundSource.HOSTILE;
   private FighterDef.Option current;
   private double stride;
   private int cues;
   private long lastHurt = -4611686018427387904L;
   @Nullable
   private DamageSource guardedSource;

   static boolean scoresOption(String kit, String option) {
      return FighterLooks.road(kit) || FighterLooks.wolf(kit) || ENCOUNTER_OPTIONS.getOrDefault(ALIASES.getOrDefault(kit, kit), Set.of()).contains(option);
   }

   @Nullable
   static JsonArray preparation(String kit, String option) {
      Map<String, JsonArray> options = PREPARATIONS.get(ALIASES.getOrDefault(kit, kit));
      return options == null ? null : options.get(option);
   }

   void prepare(LivingEntity actor, String kitId, JsonArray layers) {
      this.source = soundSource(kitId);
      this.layers(actor, actor.position(), layers);
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> PENDING.removeIf(p -> {
         if (e.getServer() == p.level.getServer() && p.tick <= p.level.getGameTime()) {
            p.play();
            return true;
         } else {
            return false;
         }
      }));
      NeoForge.EVENT_BUS.addListener(e -> PENDING.clear());
      NeoForge.EVENT_BUS
         .addListener(
            e -> {
               LivingEntity actor = e.getEntity();
               RoadFighterAudio sounds = of(actor);
               if (sounds != null
                  && FighterLooks.road(Combat.claimOf(actor).kit())
                  && actor.isAlive()
                  && e.getHealthDamage() > 0.0F
                  && actor.level().getGameTime() - sounds.lastHurt >= 7L) {
                  sounds.lastHurt = actor.level().getGameTime();
                  sounds.event(actor, "hurt");
               }

               DamageSource source = e.getSource();
               if (source.getEntity() instanceof LivingEntity attacker
                  && e.getHealthDamage() > 0.0F
                  && (source.is(Combat.STRIKE) || source.is(Combat.MOVE) && Combat.resolvingMove().startsWith("hunter_"))) {
                  RoadFighterAudio attack = of(attacker);
                  if (attack != null && source != attack.guardedSource) {
                     attack.contact(attacker, actor, "hit");
                  }
               }
            }
         );
      NeoForge.EVENT_BUS.addListener(e -> eventAt(e.getEntity(), "death"));
   }

   @Nullable
   private static RoadFighterAudio of(LivingEntity entity) {
      if (!entity.level().isClientSide() && entity instanceof CloverFighter fighter && fighter.brain() instanceof McBrain brain) {
         RoadFighterAudio sounds = ((McBody)brain.kit().body).roadAudio();
         return sounds.configure(Combat.claimOf(entity).kit()) ? sounds : null;
      } else {
         return null;
      }
   }

   public static void guarded(LivingEntity attacker, LivingEntity victim, DamageSource source) {
      eventAt(victim, "guarded");
      RoadFighterAudio audio = of(attacker);
      if (audio != null) {
         audio.guardedSource = source;
         audio.contact(attacker, victim, "guard");
      }
   }

   private void contact(LivingEntity attacker, LivingEntity victim, String event) {
      FighterDef.Option option = this.current;
      String move = Combat.resolvingMove();
      if (!move.startsWith("knight_")) {
         if (move.startsWith("hunter_") && (option == null || !move.equals(option.move()))) {
            FighterDef def = FighterDefs.get().kit(Combat.claimOf(attacker).kit());
            if (def != null) {
               option = def.options().stream().filter(o -> move.equals(o.move())).findFirst().orElse(null);
            }
         }

         if (option != null && (move.startsWith("hunter_") || !option.kind().equals("cast"))) {
            this.cue(attacker, option, event, victim.position());
         }
      }
   }

   public static void bound(LivingEntity hunter, LivingEntity target) {
      RoadFighterAudio audio = of(hunter);
      if (audio != null) {
         audio.layers(hunter, target.position(), SHEET.getAsJsonObject("events").getAsJsonArray("bind"));
      }
   }

   public static boolean comboSwing(LivingEntity actor, int step) {
      RoadFighterAudio audio = of(actor);
      if (audio != null && audio.current != null) {
         String id = Combat.claimOf(actor).kit();
         if (FighterLooks.road(id) || audio.current.kind().equals("combo") && scoresOption(id, audio.current.id())) {
            if (step > 0 && !audio.cue(actor, audio.current, "swing", actor.position())) {
               audio.cue(actor, audio.current, "release", actor.position());
            }

            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static void eventAt(LivingEntity actor, String key) {
      RoadFighterAudio audio = of(actor);
      if (audio != null) {
         if (FighterLooks.road(Combat.claimOf(actor).kit())) {
            audio.event(actor, key);
         } else if ("parry".equals(key) && audio.current != null) {
            audio.cue(actor, audio.current, key, actor.position());
         }
      }
   }

   public static int cueCount(LivingEntity actor) {
      RoadFighterAudio audio = of(actor);
      return audio == null ? 0 : audio.cues;
   }

   private boolean configure(String id) {
      if (this.kit != null) {
         return true;
      } else {
         String scoreId = ALIASES.getOrDefault(id, id);
         if (!FighterLooks.road(id) && !FighterLooks.wolf(id) && !ENCOUNTER_OPTIONS.containsKey(scoreId)) {
            return false;
         } else {
            FighterDef def = FighterDefs.get().kit(id);
            if (def == null) {
               return false;
            } else {
               String key = def.clips() == null ? ALIASES.getOrDefault(id, def.id()) : def.clips();
               this.kit = SHEET.getAsJsonObject("kits").getAsJsonObject(key);
               if (this.kit == null) {
                  return false;
               } else {
                  this.source = soundSource(id);
                  this.voice = SHEET.getAsJsonObject("voices").getAsJsonObject(this.kit.get("voice").getAsString());
                  this.feet = SHEET.getAsJsonObject("feet").getAsJsonObject(this.kit.get("feet").getAsString());
                  return true;
               }
            }
         }
      }
   }

   private static SoundSource soundSource(String id) {
      CombatTable.Kit row = CombatTable.get().kit(id);
      return row == null || !row.spar() && !"allies".equals(row.side()) ? SoundSource.HOSTILE : SoundSource.NEUTRAL;
   }

   void option(LivingEntity actor, FighterDef.Option option, Action.Beat beat) {
      if (this.configure(Combat.claimOf(actor).kit())) {
         if (beat == Action.Beat.BEGIN) {
            this.current = option;
            if (preparation(Combat.claimOf(actor).kit(), option.id()) == null) {
               this.cue(actor, option, "windup", actor.position());
            }
         } else if (beat == Action.Beat.LAUNCH) {
            this.cue(actor, option, "release", actor.position());
         } else if (beat == Action.Beat.INTERRUPT || beat == Action.Beat.FINISH) {
            this.current = null;
         }
      }
   }

   void tick(LivingEntity actor, String id) {
      if (this.configure(id) && actor.onGround()) {
         double step = Math.hypot(actor.getX() - actor.xo, actor.getZ() - actor.zo);
         if (!(step * 20.0 <= 0.25) && !(step > 2.0)) {
            boolean run = step * 20.0 > 3.2;
            this.stride += step;
            if (!(this.stride < this.feet.get(run ? "runStride" : "walkStride").getAsDouble())) {
               this.stride = 0.0;
               this.play(
                  actor,
                  actor.position(),
                  this.feet.getAsJsonArray(run ? "run" : "walk"),
                  value(this.feet, "gain", 1.0) * (run ? 1.0 : 0.8),
                  value(this.feet, "rate", 1.0),
                  0
               );
            }
         } else {
            this.stride = 0.0;
         }
      }
   }

   private void event(LivingEntity actor, String key) {
      JsonArray layers = this.kit.has(key) ? this.kit.getAsJsonArray(key) : SHEET.getAsJsonObject("events").getAsJsonArray(key);
      this.layers(actor, actor.position(), layers);
   }

   private boolean cue(LivingEntity actor, FighterDef.Option option, String event, Vec3 at) {
      if (actor.isSilent()) {
         return true;
      } else {
         if (FighterLooks.wolf(Combat.claimOf(actor).kit())) {
            NpcAttackSounds.Phase phase = switch (event) {
               case "windup" -> NpcAttackSounds.Phase.WINDUP;
               case "release" -> NpcAttackSounds.Phase.SWING;
               case "hit" -> NpcAttackSounds.Phase.CONTACT;
               default -> null;
            };
            if (phase != null && NpcAttackSounds.play(actor, option.id(), phase)) {
               this.cues++;
               return true;
            }
         }

         for (JsonObject source : new JsonObject[]{
            section(this.kit, "options", option.id()), section(this.kit, "kinds", option.kind()), section(SHEET, "kinds", option.kind())
         }) {
            if (source != null && source.has(event)) {
               this.layers(actor, at, source.getAsJsonArray(event));
               return true;
            }
         }

         return false;
      }
   }

   @Nullable
   private static JsonObject section(JsonObject owner, String group, String id) {
      return owner.has(group) ? owner.getAsJsonObject(group).getAsJsonObject(id) : null;
   }

   private void layers(LivingEntity actor, Vec3 at, @Nullable JsonArray list) {
      if (list != null) {
         for (JsonElement el : list) {
            JsonObject layer = el.getAsJsonObject();
            if (!layer.has("chance") || !(actor.getRandom().nextDouble() >= value(layer, "chance", 1.0))) {
               double gain = value(layer, "gain", 1.0);
               double pitch = value(layer, "rate", 1.0);
               JsonArray takes;
               if (layer.has("voice")) {
                  takes = this.voice.getAsJsonArray(layer.get("voice").getAsString());
                  gain *= value(this.voice, "gain", 1.0);
                  pitch *= value(this.voice, "rate", 1.0);
               } else {
                  takes = layer.getAsJsonArray("play");
               }

               this.play(actor, at, takes, gain, pitch, (int)value(layer, "offset", 0.0));
            }
         }
      }
   }

   private void play(LivingEntity actor, Vec3 at, JsonArray takes, double gain, double pitch, int delay) {
      if (!actor.isSilent() && takes != null && !takes.isEmpty() && actor.level() instanceof ServerLevel level) {
         int var14 = takes.size();
         int before = this.last.getOrDefault(takes, -1);
         int next = before < 0 ? actor.getRandom().nextInt(var14) : (before + 1 + (var14 > 2 && actor.getRandom().nextBoolean() ? 1 : 0)) % var14;
         this.last.put(takes, next);
         RoadFighterAudio.Pending cue = new RoadFighterAudio.Pending(
            level, actor, level.getGameTime() + delay, at, takes.get(next).getAsString(), this.source, (float)gain, (float)pitch
         );
         this.cues++;
         if (delay == 0) {
            cue.play();
         } else if (PENDING.size() < 512) {
            PENDING.addLast(cue);
         }
      }
   }

   private static double value(JsonObject row, String key, double fallback) {
      return row.has(key) ? row.get(key).getAsDouble() : fallback;
   }

   static {
      try {
         try (InputStreamReader reader = new InputStreamReader(
               Objects.requireNonNull(RoadFighterAudio.class.getResourceAsStream("/blockclover/road_fighter_score.json")), StandardCharsets.UTF_8
            )) {
            SHEET = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject aliases = SHEET.getAsJsonObject("aliases");
            if (aliases != null) {
               aliases.entrySet().forEach(entryx -> ALIASES.put((String)entryx.getKey(), ((JsonElement)entryx.getValue()).getAsString()));
            }

            for (JsonElement element : SHEET.getAsJsonArray("preparations")) {
               JsonObject group = element.getAsJsonObject();

               for (Entry<String, JsonElement> entry : group.getAsJsonObject("options").entrySet()) {
                  Map<String, JsonArray> options = PREPARATIONS.computeIfAbsent(entry.getKey(), key -> new HashMap<>());

                  for (JsonElement option : entry.getValue().getAsJsonArray()) {
                     options.put(option.getAsString(), group.getAsJsonArray("layers"));
                  }
               }
            }

            JsonObject extra = SHEET.getAsJsonObject("encounterOptions");
            if (extra != null) {
               for (Entry<String, JsonElement> entry : extra.entrySet()) {
                  HashSet<String> options = new HashSet<>();
                  entry.getValue().getAsJsonArray().forEach(optionx -> options.add(optionx.getAsString()));
                  ENCOUNTER_OPTIONS.put(entry.getKey(), Set.copyOf(options));
               }
            }
         }
      } catch (IOException var12) {
         throw new UncheckedIOException(var12);
      }
   }

   private record Pending(ServerLevel level, LivingEntity actor, long tick, Vec3 at, String key, SoundSource source, float gain, float pitch) {
      void play() {
         SoundEvent sound = CloverSounds.move("road/" + this.key);
         if (sound != null) {
            FightCueOrigin.sound(this.level, this.actor, this.at, sound, this.source, this.gain, this.pitch);
         }
      }
   }
}
