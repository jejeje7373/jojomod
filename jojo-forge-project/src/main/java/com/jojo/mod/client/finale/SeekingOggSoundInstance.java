package com.jojo.mod.client.finale;

import com.jojo.mod.registry.ModSounds;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.lwjgl.BufferUtils;

/**
 * SoundInstance streameado con seek real en PCM para arrancar jojo:sbr_final_stretch
 * en el segundo exacto solicitado (ej: /test_race_finale Steve 55 o 75).
 */
public final class SeekingOggSoundInstance extends AbstractSoundInstance {
   private final float startSeconds;

   public SeekingOggSoundInstance(float startSeconds) {
      super(ModSounds.SBR_FINAL_STRETCH.get().getLocation(), SoundSource.MASTER, RandomSource.create());
      this.startSeconds = Math.max(0.0F, startSeconds);
      this.looping = false;
      this.delay = 0;
      this.volume = 0.92F;
      this.pitch = 1.0F;
      this.relative = true;
      this.attenuation = Attenuation.NONE;
      this.x = 0.0;
      this.y = 0.0;
      this.z = 0.0;
   }

   @Override
   public CompletableFuture<AudioStream> getStream(SoundBufferLibrary soundBuffers, Sound sound, boolean looping) {
      return soundBuffers.getStream(sound.getPath(), false).thenApply(delegate -> {
         if (this.startSeconds <= 0.04F) {
            return delegate;
         }
         return new SeekSkippedAudioStream(delegate, this.startSeconds);
      });
   }

   private static final class SeekSkippedAudioStream implements AudioStream {
      private final AudioStream delegate;
      private final AudioFormat format;
      private boolean skipped;
      private boolean eof;
      private final float seekSeconds;

      private SeekSkippedAudioStream(AudioStream delegate, float seekSeconds) {
         this.delegate = delegate;
         this.format = delegate.getFormat();
         this.seekSeconds = seekSeconds;
      }

      @Override
      public AudioFormat getFormat() {
         return this.format;
      }

      @Override
      public ByteBuffer read(int size) throws IOException {
         if (!this.skipped) {
            this.skipped = true;
            skipInitialBytes();
         }
         if (this.eof) {
            return BufferUtils.createByteBuffer(0);
         }
         ByteBuffer buf = this.delegate.read(size);
         if (buf == null || !buf.hasRemaining()) {
            this.eof = true;
         }
         return buf;
      }

      private void skipInitialBytes() throws IOException {
         float sampleRate = this.format.getSampleRate();
         int frameSize = Math.max(2, this.format.getFrameSize());
         if (sampleRate <= 0.0F) {
            return;
         }
         long bytesPerSecond = (long)(sampleRate * frameSize);
         long remaining = (long)(this.seekSeconds * (double)bytesPerSecond);
         remaining -= remaining % frameSize;

         while (remaining > 0L) {
            int chunk = (int)Math.min(65536L, remaining);
            ByteBuffer discarded = this.delegate.read(chunk);
            if (discarded == null || !discarded.hasRemaining()) {
               this.eof = true;
               break;
            }
            remaining -= discarded.remaining();
         }
      }

      @Override
      public void close() throws IOException {
         this.delegate.close();
      }
   }
}
