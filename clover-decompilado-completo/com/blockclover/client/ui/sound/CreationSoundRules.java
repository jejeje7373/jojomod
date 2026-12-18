package com.blockclover.client.ui.sound;

import com.blockclover.appearance.Customization;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public final class CreationSoundRules {
   public static final long HOVER_SUPPRESS_AFTER_PRESS_MS = 120L;
   private static final Set<String> SILENT_REGIONS = Set.of("model", "view", "body", "ask", "card", "portrait", "ledger", "softcaps");

   private CreationSoundRules() {
   }

   @Nullable
   public static CreationSoundRules.Cue hoverCue(@Nullable String prevHover, @Nullable String nextHover, boolean busy) {
      if (!busy && nextHover != null && !nextHover.isEmpty() && !nextHover.equals(prevHover)) {
         if (!SILENT_REGIONS.contains(nextHover)
            && !nextHover.startsWith("gear.rail.")
            && (!nextHover.startsWith("turn.") || nextHover.equals("turn.l") || nextHover.equals("turn.r"))) {
            if (nextHover.startsWith("node.")) {
               return CreationSoundRules.Cue.HOVER_NODE;
            } else if (nextHover.startsWith("tab.")
               || nextHover.startsWith("view.")
               || nextHover.startsWith("book.")
               || nextHover.startsWith("gear.view.")
               || nextHover.startsWith("trade.pick.tab.")) {
               return CreationSoundRules.Cue.HOVER_TAB;
            } else if (nextHover.startsWith("pick.")
               || nextHover.startsWith("gear.slot.")
               || nextHover.startsWith("gear.cell.")
               || nextHover.startsWith("bagslot.")
               || nextHover.startsWith("roll.slot.")
               || nextHover.startsWith("slot.")
               || nextHover.startsWith("relic.slot.")
               || nextHover.startsWith("relic.scroll.")
               || nextHover.startsWith("slot-")
               || nextHover.startsWith("card.") && !"card.close".equals(nextHover) && !"card.action".equals(nextHover)
               || nextHover.startsWith("party.seat.")
               || nextHover.startsWith("trade.mine.")
               || nextHover.startsWith("trade.theirs.")) {
               return CreationSoundRules.Cue.HOVER_SLOT;
            } else {
               return !nextHover.startsWith("row.")
                     && !nextHover.startsWith("stat.")
                     && !nextHover.startsWith("legend.")
                     && !nextHover.startsWith("source.")
                     && !nextHover.startsWith("bonus.")
                     && !nextHover.startsWith("inv.")
                     && !nextHover.startsWith("offer.")
                     && !nextHover.startsWith("wear.")
                     && !nextHover.startsWith("gear.item.")
                     && !nextHover.startsWith("party.row.")
                     && !nextHover.startsWith("party.inv.pick.")
                     && !nextHover.startsWith("trade.row.")
                     && !nextHover.startsWith("trade.pick.t.")
                     && !nextHover.startsWith("relic.tome.")
                  ? CreationSoundRules.Cue.HOVER
                  : CreationSoundRules.Cue.HOVER_ROW;
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   @Nullable
   public static CreationSoundRules.Cue shopAnswerCue(String step) {
      return "ok".equals(step) ? CreationSoundRules.Cue.CONFIRM : null;
   }

   @Nullable
   public static CreationSoundRules.Cue appearanceAnswerCue(Customization.Answer answer) {
      return answer == Customization.Answer.OK ? CreationSoundRules.Cue.CONFIRM : null;
   }

   public static enum Bucket {
      HOVER,
      PICK,
      NONE;
   }

   public static enum Cue {
      HOVER("hover_button", 0.32F, 0.96F, 1.04F, CreationSoundRules.Bucket.HOVER, 75L, true),
      HOVER_TAB("hover_tab", 0.32F, 0.96F, 1.04F, CreationSoundRules.Bucket.HOVER, 75L, true),
      HOVER_ROW("hover_row", 0.32F, 0.96F, 1.04F, CreationSoundRules.Bucket.HOVER, 75L, true),
      HOVER_NODE("hover_node", 0.32F, 0.96F, 1.04F, CreationSoundRules.Bucket.HOVER, 75L, true),
      HOVER_SLOT("hover_slot", 0.32F, 0.96F, 1.04F, CreationSoundRules.Bucket.HOVER, 75L, true),
      PICK("click", 0.25F, 1.0F, 1.0F, CreationSoundRules.Bucket.PICK, 75L, false),
      CONFIRM("saved", 0.32F, 1.0F, 1.0F, CreationSoundRules.Bucket.NONE, 0L, false);

      private final String action;
      private final float volume;
      private final float minPitch;
      private final float maxPitch;
      private final CreationSoundRules.Bucket bucket;
      private final long cooldownMs;
      private final boolean softHover;

      private Cue(String action, float volume, float minPitch, float maxPitch, CreationSoundRules.Bucket bucket, long cooldownMs, boolean softHover) {
         this.action = action;
         this.volume = volume;
         this.minPitch = minPitch;
         this.maxPitch = maxPitch;
         this.bucket = bucket;
         this.cooldownMs = cooldownMs;
         this.softHover = softHover;
      }

      public String action() {
         return this.action;
      }

      public float volume() {
         return this.volume;
      }

      public float minPitch() {
         return this.minPitch;
      }

      public float maxPitch() {
         return this.maxPitch;
      }

      public CreationSoundRules.Bucket bucket() {
         return this.bucket;
      }

      public long cooldownMs() {
         return this.cooldownMs;
      }

      public boolean softHover() {
         return this.softHover;
      }
   }

   public static final class Gate {
      private final Map<CreationSoundRules.Bucket, Long> lastBucketMs = new EnumMap<>(CreationSoundRules.Bucket.class);
      private long lastPressMs = -2305843009213693952L;

      @Nullable
      public CreationSoundRules.Play trigger(@Nullable CreationSoundRules.Cue cue, long nowMs, double unitRandom) {
         if (cue == null) {
            return null;
         } else if (cue.softHover() && nowMs - this.lastPressMs < 120L) {
            return null;
         } else {
            if (cue.bucket() != CreationSoundRules.Bucket.NONE && cue.cooldownMs() > 0L) {
               Long prev = this.lastBucketMs.get(cue.bucket());
               if (prev != null && nowMs - prev < cue.cooldownMs()) {
                  return null;
               }

               this.lastBucketMs.put(cue.bucket(), nowMs);
            }

            if (!cue.softHover()) {
               this.lastPressMs = nowMs;
            }

            double t = Math.clamp(unitRandom, 0.0, 1.0);
            float pitch = cue.minPitch() + (float)(t * (cue.maxPitch() - cue.minPitch()));
            return new CreationSoundRules.Play(cue, cue.action(), cue.volume(), pitch);
         }
      }

      public void noteExternalPress(long nowMs) {
         this.lastPressMs = nowMs;
      }
   }

   public record Play(CreationSoundRules.Cue cue, String action, float volume, float pitch) {
   }
}
