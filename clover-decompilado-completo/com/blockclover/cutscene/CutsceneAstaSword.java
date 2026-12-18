package com.blockclover.cutscene;

import com.blockclover.audio.CloverPlayerSounds;
import com.blockclover.combat.FighterStance;
import com.blockclover.combat.GreatswordCues;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverModeService;
import com.blockclover.network.ComboStepPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverSounds;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public final class CutsceneAstaSword {
   private static final int CLEAVE_STEP = 0;

   private CutsceneAstaSword() {
   }

   public static boolean draw(LivingEntity actor) {
      if (!actor.hasData(CloverAttachments.FIGHTER_STANCE)) {
         actor.setData(CloverAttachments.FIGHTER_STANCE, FighterStance.IDLE);
      }

      return CloverModeService.in(actor, "asta_demon_slayer_sword") || CloverModeService.setNpcMode(actor, "asta_demon_slayer_sword", true);
   }

   public static boolean sheathe(LivingEntity actor) {
      return CloverModeService.setNpcMode(actor, "asta_demon_slayer_sword", false);
   }

   public static int cleaveContactTicks() {
      return Math.max(0, CloverComboService.hitTick("fighter_greatsword", 0));
   }

   public static void cleave(LivingEntity actor, ServerPlayer viewer, Vec3 target) {
      Vec3 from = actor.position();
      float yaw = (float)Math.toDegrees(Math.atan2(from.x - target.x, target.z - from.z));
      PacketDistributor.sendToPlayer(
         viewer, new ComboStepPayload(actor.getId(), "fighter_greatsword", 0, actor.level().getGameTime(), from, yaw), new CustomPacketPayload[0]
      );
   }

   public static void cleaveSounds(LivingEntity actor, ServerPlayer viewer, long previousAge, long age) {
      GreatswordCues.Cut cut = GreatswordCues.strike(0);
      int first = GreatswordCues.firstFrame(0);
      Vec3 at = actor.getBoundingBox().getCenter();

      for (GreatswordCues.Cue air : cut.airs()) {
         sound(viewer, at, air, previousAge, age, GreatswordCues.npcSoundTick(air, first));
      }

      sound(viewer, at, cut.hit(), previousAge, age, cleaveContactTicks());
   }

   private static void sound(ServerPlayer viewer, Vec3 at, GreatswordCues.Cue cue, long previousAge, long age, int tick) {
      if (cue != null && tick > previousAge && tick <= age) {
         CloverPlayerSounds.playTo(viewer, at, CloverSounds.greatsword(cue.recording(), false), SoundSource.NEUTRAL, cue.volume(), 1.0F);
      }
   }
}
