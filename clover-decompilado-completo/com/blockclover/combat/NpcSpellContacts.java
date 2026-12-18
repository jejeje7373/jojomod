package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.encounter.FightCueOrigin;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class NpcSpellContacts {
   public static final String SLAM = "asta_demon_slayer_leap_slam";
   public static final String TORNADO_LAND = "yuno/tornado_npc_body_land";

   private NpcSpellContacts() {
   }

   @Nullable
   public static NpcSpellContacts.Cue forCast(String kit, String move) {
      if (kit.equals("asta") && move.equals("asta_demon_slayer_leap_slam")) {
         return new NpcSpellContacts.Cue("greatsword/hit33", 0.62F);
      } else if (!kit.equals("yuno") && !kit.equals("yuno_ally")) {
         return null;
      } else {
         return switch (move) {
            case "yuno_swift_white_hawk" -> new NpcSpellContacts.Cue("yuno/hawk_talon", 1.0F);
            case "yuno_towering_tornado" -> new NpcSpellContacts.Cue("road/mage_gust_push_shove", 0.64F);
            default -> null;
         };
      }
   }

   static void play(LivingEntity caster, LivingEntity target, String sound, float gain) {
      SoundEvent event = (SoundEvent)BuiltInRegistries.SOUND_EVENT.getValue(BlockClover.id(sound));
      if (event != null && !caster.isSilent() && target.level() instanceof ServerLevel level) {
         Vec3 var7 = target.getBoundingBox().getCenter();
         FightCueOrigin.sound(level, caster, var7, event, SoundSource.NEUTRAL, gain, 1.0F);
      }
   }

   public record Cue(String sound, float gain) {
   }
}
