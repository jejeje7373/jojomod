package com.blockclover.combat;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.netty.buffer.ByteBuf;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

public final class MeleeComboChain {
   public static final int COUNT = 5;
   public static final int BUFFER_TAKE_FRAMES = 21;
   private static final String CHAIN_PATH = "/assets/blockclover/animations/unreal/normal_m1_chain.json";
   private static final MeleeComboChain.Loaded LOADED = load();
   private static final double PLAYER_RATE = LOADED.playerRate();
   private static final MeleeComboChain.Step[] STEPS = LOADED.steps();

   private MeleeComboChain() {
   }

   private static MeleeComboChain.Loaded load() {
      try {
         MeleeComboChain.Loaded var14;
         try (
            InputStream in = MeleeComboChain.class.getResourceAsStream("/assets/blockclover/animations/unreal/normal_m1_chain.json");
            InputStreamReader reader = new InputStreamReader(
               Objects.requireNonNull(in, "/assets/blockclover/animations/unreal/normal_m1_chain.json"), StandardCharsets.UTF_8
            );
         ) {
            JsonObject data = JsonParser.parseReader(reader).getAsJsonObject();
            if (data.get("fps").getAsInt() != 60) {
               throw new IllegalStateException("Expected 60 fps in /assets/blockclover/animations/unreal/normal_m1_chain.json");
            }

            double rate = data.has("playerRate") ? data.get("playerRate").getAsDouble() : 1.0;
            if (!(rate > 0.0) || !(rate <= 2.0)) {
               throw new IllegalStateException("Invalid playerRate " + rate + " in /assets/blockclover/animations/unreal/normal_m1_chain.json");
            }

            JsonArray rows = data.getAsJsonArray("steps");
            if (rows.size() != 5) {
               throw new IllegalStateException("Expected 5 steps in /assets/blockclover/animations/unreal/normal_m1_chain.json");
            }

            MeleeComboChain.Step[] steps = new MeleeComboChain.Step[5];

            for (int i = 0; i < 5; i++) {
               JsonObject row = rows.get(i).getAsJsonObject();
               steps[i] = new MeleeComboChain.Step(
                  row.get("id").getAsString(),
                  row.get("length").getAsInt(),
                  row.get("handoff").getAsInt(),
                  row.get("contact").getAsInt(),
                  MeleeContactShape.Limb.valueOf(row.get("limb").getAsString().toUpperCase(Locale.ROOT))
               );
            }

            var14 = new MeleeComboChain.Loaded(rate, steps);
         }

         return var14;
      } catch (IOException var13) {
         throw new IllegalStateException("Could not read /assets/blockclover/animations/unreal/normal_m1_chain.json", var13);
      }
   }

   public static double playerRate() {
      return PLAYER_RATE;
   }

   public static long playerFrames(int takeFrames) {
      return takeFrames <= 0 ? 0L : (long)Math.ceil(takeFrames / PLAYER_RATE - 1.0E-9);
   }

   public static int takeFrames(long elapsedGameFrames) {
      return elapsedGameFrames <= 0L ? 0 : (int)Math.floor(elapsedGameFrames * PLAYER_RATE + 1.0E-9);
   }

   public static int durationFrames(int step) {
      return STEPS[step].length();
   }

   public static int chainFrames(int step) {
      return STEPS[step].chain();
   }

   public static int contactFrame(int step) {
      return STEPS[step].contact();
   }

   public static String clip(int step) {
      return STEPS[step].clip();
   }

   public static MeleeContactShape.Limb mainLimb(int step) {
      return STEPS[step].limb();
   }

   public static boolean isClip(@Nullable String id) {
      return stepOf(id) >= 0;
   }

   public static int stepOf(@Nullable String id) {
      if (id == null) {
         return -1;
      } else {
         for (int i = 0; i < STEPS.length; i++) {
            if (STEPS[i].clip().equals(id)) {
               return i;
            }
         }

         return -1;
      }
   }

   public static List<MeleeContactRules.Contact> contacts(int step) {
      return MeleeComboSounds.contacts(step);
   }

   private record Loaded(double playerRate, MeleeComboChain.Step[] steps) {
   }

   public record State(
      int step,
      long startFrame,
      float yaw,
      double x,
      double z,
      int previousStep,
      int previousAge,
      float previousYaw,
      boolean queued,
      float queuedYaw,
      boolean released,
      int targetId,
      int queuedTargetId
   ) {
      public static final MeleeComboChain.State NONE = new MeleeComboChain.State(-1, -1L, 0.0F, 0.0, 0.0, -1, 0, 0.0F, false, 0.0F, false, -1, -1);
      public static final StreamCodec<ByteBuf, MeleeComboChain.State> CODEC = StreamCodec.of(
         (b, s) -> b.writeByte(s.step)
            .writeLong(s.startFrame)
            .writeFloat(s.yaw)
            .writeDouble(s.x)
            .writeDouble(s.z)
            .writeByte(s.previousStep)
            .writeShort(s.previousAge)
            .writeFloat(s.previousYaw)
            .writeBoolean(s.queued)
            .writeFloat(s.queuedYaw)
            .writeBoolean(s.released)
            .writeInt(s.targetId)
            .writeInt(s.queuedTargetId),
         b -> new MeleeComboChain.State(
            b.readByte(),
            b.readLong(),
            b.readFloat(),
            b.readDouble(),
            b.readDouble(),
            b.readByte(),
            b.readShort(),
            b.readFloat(),
            b.readBoolean(),
            b.readFloat(),
            b.readBoolean(),
            b.readInt(),
            b.readInt()
         )
      );

      public State(
         int step,
         long startFrame,
         float yaw,
         double x,
         double z,
         int previousStep,
         int previousAge,
         float previousYaw,
         boolean queued,
         float queuedYaw,
         boolean released
      ) {
         this(step, startFrame, yaw, x, z, previousStep, previousAge, previousYaw, queued, queuedYaw, released, -1, -1);
      }

      public static MeleeComboChain.State first(long frame, float yaw, double x, double z) {
         return first(frame, yaw, x, z, -1);
      }

      public static MeleeComboChain.State first(long frame, float yaw, double x, double z, int targetId) {
         return new MeleeComboChain.State(0, frame, yaw, x, z, -1, 0, yaw, false, 0.0F, false, targetId, -1);
      }

      public long startTick() {
         return Math.floorDiv(this.startFrame, 3);
      }

      public long handoffFrame() {
         return this.startFrame + MeleeComboChain.playerFrames(MeleeComboChain.STEPS[this.step].chain());
      }

      public long endFrame() {
         return this.startFrame + MeleeComboChain.playerFrames(MeleeComboChain.STEPS[this.step].length());
      }

      public double localFrames(double tick) {
         return this.step < 0
            ? 0.0
            : Math.min((double)MeleeComboChain.STEPS[this.step].length(), Math.max(0.0, (tick * 3.0 - this.startFrame) * MeleeComboChain.PLAYER_RATE));
      }

      public boolean active(double tick) {
         return this.step >= 0 && tick * 3.0 < this.endFrame();
      }

      public boolean feetLocked(double tick) {
         if (this.step < 0) {
            return false;
         } else {
            return this.queued && tick * 3.0 >= this.handoffFrame()
               ? this.buffered(0.0, 0.0).feetLocked(tick)
               : !this.released && this.active(tick) && (this.queued || this.localFrames(tick) < MeleeComboChain.STEPS[this.step].contact() + 3);
         }
      }

      public MeleeComboChain.State release() {
         return new MeleeComboChain.State(
            this.step,
            this.startFrame,
            this.yaw,
            this.x,
            this.z,
            this.previousStep,
            this.previousAge,
            this.previousYaw,
            this.queued,
            this.queuedYaw,
            true,
            this.targetId,
            this.queuedTargetId
         );
      }

      public boolean canContinue(long frame) {
         return this.step + 1 < 5 && frame < Math.min(this.endFrame(), this.handoffFrame() + MeleeComboChain.playerFrames(21));
      }

      public boolean bufferOccupied(long frame) {
         return this.queued && frame < this.handoffFrame();
      }

      public int previousTargetForPress(long frame) {
         if (this.step < 0 || frame < this.startFrame) {
            return -1;
         } else if (this.queued) {
            return this.bufferOccupied(frame) ? -1 : this.buffered(this.x, this.z).previousTargetForPress(frame);
         } else {
            return frame >= this.handoffFrame() && !this.canContinue(frame) ? -1 : this.targetId;
         }
      }

      public MeleeComboChain.State buffer(float aim) {
         return this.buffer(aim, -1);
      }

      public MeleeComboChain.State buffer(float aim, int target) {
         return this.queued
            ? this
            : new MeleeComboChain.State(
               this.step,
               this.startFrame,
               this.yaw,
               this.x,
               this.z,
               this.previousStep,
               this.previousAge,
               this.previousYaw,
               true,
               aim,
               this.released,
               this.targetId,
               target
            );
      }

      public MeleeComboChain.State advance(int next, long frame, double x, double z, float aim) {
         return this.advance(next, frame, x, z, aim, -1);
      }

      public MeleeComboChain.State advance(int next, long frame, double x, double z, float aim, int target) {
         return new MeleeComboChain.State(
            next,
            frame,
            aim,
            x,
            z,
            this.released ? -1 : this.step,
            Math.clamp((long)MeleeComboChain.takeFrames(frame - this.startFrame), 0, MeleeComboChain.STEPS[this.step].length()),
            this.strikeFacing(),
            false,
            0.0F,
            false,
            target,
            -1
         );
      }

      public MeleeComboChain.State buffered(double x, double z) {
         return this.advance((this.step + 1) % 5, this.handoffFrame(), x, z, this.queuedYaw, this.queuedTargetId);
      }

      public float bodyYaw(double tick) {
         float facing = this.strikeFacing();
         if (this.previousStep < 0 && facing == this.yaw) {
            return this.yaw;
         } else {
            float from = this.previousStep < 0 ? this.yaw : this.previousYaw;
            float u = (float)Math.clamp(this.localFrames(tick) / MeleeComboChain.STEPS[this.step].contact(), 0.0, 1.0);
            return from + Mth.wrapDegrees(facing - from) * u * u * (3.0F - 2.0F * u);
         }
      }

      public float strikeFacing() {
         return this.yaw;
      }
   }

   private record Step(String clip, int length, int chain, int contact, MeleeContactShape.Limb limb) {
   }
}
