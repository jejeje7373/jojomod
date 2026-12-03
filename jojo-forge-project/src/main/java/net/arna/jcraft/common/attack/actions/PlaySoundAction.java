package net.arna.jcraft.common.attack.actions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.architectury.registry.registries.RegistrySupplier;
import java.util.Set;
import java.util.function.Supplier;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.core.MoveAction;
import net.arna.jcraft.api.attack.core.MoveActionType;
import net.arna.jcraft.api.attack.core.RunMoment;
import net.arna.jcraft.common.util.JCodecUtils;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;

public class PlaySoundAction extends MoveAction<PlaySoundAction, IAttacker<?, ?>> {
   private final Supplier<SoundEvent> sound;
   private final float minVol;
   private final float maxVol;
   private final float minPitch;
   private final float maxPitch;
   private final boolean bind;
   private final boolean linger;

   private PlaySoundAction(
      Supplier<SoundEvent> sound, float minVol, float maxVol, float minPitch, float maxPitch, boolean bind, boolean onImpact, boolean linger
   ) {
      this.sound = sound;
      this.minVol = minVol;
      this.maxVol = maxVol;
      this.minPitch = minPitch;
      this.maxPitch = maxPitch;
      this.bind = bind;
      this.linger = linger;
      if (onImpact) {
         this.setRunMoment(RunMoment.ON_HIT);
      }
   }

   public static PlaySoundAction playSound(SoundEvent sound) {
      return playSound(sound, 1.0F, 1.0F);
   }

   public static PlaySoundAction playSound(SoundEvent sound, float volume, float pitch) {
      return playSound(sound, volume, volume, pitch, pitch);
   }

   public static PlaySoundAction playSound(SoundEvent sound, float volMin, float volMax, float pitchMin, float pitchMax) {
      return new PlaySoundAction(() -> sound, volMin, volMax, pitchMin, pitchMax, true, false, false);
   }

   public static PlaySoundAction playSound(RegistrySupplier<SoundEvent> sound) {
      return playSound(sound, 1.0F, 1.0F);
   }

   public static PlaySoundAction playSound(RegistrySupplier<SoundEvent> sound, float volume, float pitch) {
      return playSound(sound, volume, volume, pitch, pitch);
   }

   public static PlaySoundAction playSound(RegistrySupplier<SoundEvent> sound, float volMin, float volMax, float pitchMin, float pitchMax) {
      return new PlaySoundAction(sound, volMin, volMax, pitchMin, pitchMax, true, false, false);
   }

   public static PlaySoundAction playImpactSound(SoundEvent sound) {
      return playImpactSound(sound, 1.0F, 1.0F);
   }

   public static PlaySoundAction playImpactSound(SoundEvent sound, float volume, float pitch) {
      return playImpactSound(sound, volume, volume, pitch, pitch);
   }

   public static PlaySoundAction playImpactSound(SoundEvent sound, float volMin, float volMax, float pitchMin, float pitchMax) {
      return new PlaySoundAction(() -> sound, volMin, volMax, pitchMin, pitchMax, false, true, false);
   }

   public static PlaySoundAction playImpactSound(RegistrySupplier<SoundEvent> sound) {
      return playImpactSound(sound, 1.0F, 1.0F);
   }

   public static PlaySoundAction playImpactSound(RegistrySupplier<SoundEvent> sound, float volume, float pitch) {
      return playImpactSound(sound, volume, volume, pitch, pitch);
   }

   public static PlaySoundAction playImpactSound(RegistrySupplier<SoundEvent> sound, float volMin, float volMax, float pitchMin, float pitchMax) {
      return new PlaySoundAction(sound, volMin, volMax, pitchMin, pitchMax, false, true, false);
   }

   public PlaySoundAction onImpact() {
      return this.copyRunMoment(new PlaySoundAction(this.sound, this.minVol, this.maxVol, this.minPitch, this.maxPitch, this.bind, true, this.linger));
   }

   public PlaySoundAction linger() {
      return this.copyRunMoment(new PlaySoundAction(this.sound, this.minVol, this.maxVol, this.minPitch, this.maxPitch, this.bind, false, true));
   }

   private static float randomize(RandomSource random, float min, float max) {
      return min + (max - min) * random.nextFloat();
   }

   @Override
   public void perform(IAttacker<?, ?> attacker, LivingEntity user, Set<LivingEntity> targets) {
      float volume = randomize(attacker.getBaseEntity().getRandom(), this.minVol, this.maxVol);
      float pitch = randomize(attacker.getBaseEntity().getRandom(), this.minPitch, this.maxPitch);
      attacker.playAttackerSound(this.sound.get(), volume, pitch, this.bind, this.linger);
   }

   @NonNull
   @Override
   public MoveActionType<PlaySoundAction> getType() {
      return PlaySoundAction.Type.INSTANCE;
   }

   public Supplier<SoundEvent> getSound() {
      return this.sound;
   }

   public float getMinVol() {
      return this.minVol;
   }

   public float getMaxVol() {
      return this.maxVol;
   }

   public float getMinPitch() {
      return this.minPitch;
   }

   public float getMaxPitch() {
      return this.maxPitch;
   }

   public boolean isBind() {
      return this.bind;
   }

   public boolean isLinger() {
      return this.linger;
   }

   public static class Type extends MoveActionType<PlaySoundAction> {
      public static final PlaySoundAction.Type INSTANCE = new PlaySoundAction.Type();

      @Override
      public Codec<PlaySoundAction> getCodec() {
         return RecordCodecBuilder.create(
            instance -> instance.group(
                     this.runMoment(),
                     JCodecUtils.SOUND_EVENT_SUPPLIER_CODEC.fieldOf("sound").forGetter(PlaySoundAction::getSound),
                     Codec.FLOAT.optionalFieldOf("min_vol", 1.0F).forGetter(PlaySoundAction::getMinVol),
                     Codec.FLOAT.optionalFieldOf("max_vol", 1.0F).forGetter(PlaySoundAction::getMaxVol),
                     Codec.FLOAT.optionalFieldOf("min_pitch", 1.0F).forGetter(PlaySoundAction::getMinPitch),
                     Codec.FLOAT.optionalFieldOf("max_pitch", 1.0F).forGetter(PlaySoundAction::getMaxPitch),
                     Codec.BOOL.optionalFieldOf("bind", true).forGetter(PlaySoundAction::isBind),
                     Codec.BOOL.optionalFieldOf("linger", false).forGetter(PlaySoundAction::isLinger)
                  )
                  .apply(
                     instance,
                     this.apply(
                        (sound, minVol, maxVol, minPitch, maxPitch, bind, linger) -> new PlaySoundAction(
                              sound, minVol, maxVol, minPitch, maxPitch, bind, false, linger
                           )
                     )
                  )
         );
      }
   }
}
