package net.arna.jcraft.client.sound;

import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.entity.stand.AerosmithEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

public class AerosmithSoundInstance extends AbstractTickableSoundInstance {
   public static final float FLYBY_DISTANCE = 10.0F;
   private final AerosmithEntity aerosmith;
   private final boolean isFlyby;

   public AerosmithSoundInstance(AerosmithEntity aerosmith) {
      this(aerosmith, false);
   }

   private AerosmithSoundInstance(AerosmithEntity aerosmith, boolean isFlyby) {
      super(isFlyby ? (SoundEvent)JSoundRegistry.AS_DIST.get() : (SoundEvent)JSoundRegistry.AS_IDLE.get(), getSoundSourceFor(aerosmith), aerosmith.getRandom());
      this.aerosmith = aerosmith;
      this.isFlyby = isFlyby;
      this.looping = true;
      this.delay = 0;
      this.update();
   }

   private static SoundSource getSoundSourceFor(AerosmithEntity aerosmith) {
      LivingEntity user = aerosmith.getUser();
      return user instanceof Player ? SoundSource.PLAYERS : (user instanceof Mob ? SoundSource.HOSTILE : SoundSource.NEUTRAL);
   }

   public void tick() {
      if (!this.isStopped()) {
         this.update();
         if (!this.aerosmith.isRemoved() && this.aerosmith.isAlive() && this.aerosmith.getUser() != null) {
            Minecraft client = Minecraft.getInstance();
            LocalPlayer player = client.player;
            if (player != null && this.volume != 0.0F) {
               if (player.distanceToSqr(this.aerosmith) < 100.0 != this.isFlyby) {
                  this.stop();
                  client.getSoundManager().queueTickingSound(new AerosmithSoundInstance(this.aerosmith, !this.isFlyby));
                  this.volume = 0.0F;
               }
            }
         } else {
            this.stop();
         }
      }
   }

   private void update() {
      this.x = this.aerosmith.getX();
      this.y = this.aerosmith.getY();
      this.z = this.aerosmith.getZ();
   }
}
