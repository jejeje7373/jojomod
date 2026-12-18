package com.blockclover.combat;

import com.blockclover.audio.CloverPlayerSounds;
import com.blockclover.registry.CloverSounds;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.IntStream;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class MeleeComboSounds {
   private static final List<MeleeComboSounds.Strike> STRIKES = load();

   private MeleeComboSounds() {
   }

   public static void preload() {
   }

   public static int swingTick(int strike) {
      return STRIKES.get(strike).swingTick();
   }

   public static MeleeComboSounds.Cue air(int strike) {
      return STRIKES.get(strike).air();
   }

   public static MeleeComboSounds.Cue impact(int strike) {
      return STRIKES.get(strike).impact();
   }

   public static int contactFrame(int strike) {
      return STRIKES.get(strike).contactFrame();
   }

   public static int strikeContactFrame(int strike) {
      return STRIKES.get(strike).strikeContactFrame();
   }

   public static int contactTick(int strike) {
      return STRIKES.get(strike).contactTick();
   }

   public static List<MeleeContactRules.Contact> contacts(int strike) {
      return STRIKES.get(strike).contacts();
   }

   public static void swing(LivingEntity fighter, int strike) {
      play(fighter, fighter.getBoundingBox().getCenter(), STRIKES.get(strike).air());
   }

   public static void hit(LivingEntity fighter, int strike, Vec3 point) {
      play(fighter, point, STRIKES.get(strike).impact());
   }

   private static void play(LivingEntity fighter, Vec3 point, MeleeComboSounds.Cue cue) {
      if (!fighter.isSilent() && fighter.level() instanceof ServerLevel level) {
         SoundEvent var5 = Objects.requireNonNull(CloverSounds.move(cue.key()), cue.key());
         CloverPlayerSounds.play(level, fighter, point, var5, fighter instanceof Player ? SoundSource.PLAYERS : SoundSource.NEUTRAL, cue.gain(), 1.0F);
      }
   }

   private static List<MeleeComboSounds.Strike> load() {
      String path = "/assets/blockclover/animations/unreal/normal_m1_sfx.json";

      try {
         List var8;
         try (
            InputStream in = MeleeComboSounds.class.getResourceAsStream(path);
            InputStreamReader reader = new InputStreamReader(Objects.requireNonNull(in, path), StandardCharsets.UTF_8);
         ) {
            JsonObject sheet = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject bank = sheet.getAsJsonObject("sounds");
            double fps = sheet.get("fps").getAsDouble();
            JsonArray rows = sheet.getAsJsonArray("strikes");
            if (rows.size() != 5) {
               throw new IllegalStateException("Strike count mismatch in " + path);
            }

            var8 = IntStream.range(0, rows.size())
               .mapToObj(
                  step -> {
                     JsonObject row = rows.get(step).getAsJsonObject();
                     String id = row.get("id").getAsString();
                     if (!MeleeComboChain.clip(step).equals(id)) {
                        throw new IllegalStateException("SFX clip mismatch at step " + step + ": " + id);
                     } else {
                        int start = row.get("startFrame").getAsInt();
                        int hit = row.get("contactFrame").getAsInt();
                        if (hit - start != MeleeComboChain.contactFrame(step)) {
                           throw new IllegalStateException("SFX contact mismatch at step " + step + ": " + (hit - start));
                        } else {
                           JsonObject pass = row.getAsJsonArray("whooshes").get(0).getAsJsonObject();
                           MeleeComboSounds.Cue air = cue(bank, pass.get("sound").getAsString());
                           double onset = (pass.get("frame").getAsInt() - start) / fps - air.peakSeconds();
                           List<MeleeContactRules.Contact> contacts = row.getAsJsonArray("contacts")
                              .asList()
                              .stream()
                              .map(
                                 c -> {
                                    JsonObject blow = c.getAsJsonObject();
                                    int frame = blow.get("frame").getAsInt();
                                    return new MeleeContactRules.Contact(
                                       MeleeContactShape.Limb.valueOf(blow.get("limb").getAsString().toUpperCase(Locale.ROOT)), frame - start, frame == hit
                                    );
                                 }
                              )
                              .toList();
                           return new MeleeComboSounds.Strike(
                              air,
                              cue(bank, row.get("hit").getAsString()),
                              Math.max(0, (int)Math.round(onset * 20.0)),
                              (int)Math.round((hit - start) * 20 / fps),
                              hit,
                              hit - start,
                              contacts
                           );
                        }
                     }
                  }
               )
               .toList();
         }

         return var8;
      } catch (IOException var13) {
         throw new IllegalStateException("Could not read " + path, var13);
      }
   }

   private static MeleeComboSounds.Cue cue(JsonObject bank, String key) {
      JsonObject row = bank.getAsJsonObject(key);
      return new MeleeComboSounds.Cue(
         row.get("event").getAsString().substring("moves/".length()), 0.85F * row.get("gain").getAsFloat(), row.get("peak").getAsDouble()
      );
   }

   public record Cue(String key, float gain, double peakSeconds) {
   }

   private record Strike(
      MeleeComboSounds.Cue air,
      MeleeComboSounds.Cue impact,
      int swingTick,
      int contactTick,
      int contactFrame,
      int strikeContactFrame,
      List<MeleeContactRules.Contact> contacts
   ) {
   }
}
