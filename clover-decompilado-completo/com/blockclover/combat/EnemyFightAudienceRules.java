package com.blockclover.combat;

public final class EnemyFightAudienceRules {
   public static final int WINDOW = 160;
   public static final int EVERY = 2;
   public static final int TARGET_AGAIN = 80;
   public static final int AUDIENCE_POLL = 10;
   public static final double SEEN = 32.0;

   private EnemyFightAudienceRules() {
   }

   public static boolean isFightActive(long now, long lastActivity) {
      return now - lastActivity <= 160L;
   }

   public static boolean shouldKeepViewer(boolean fightActive, boolean presentInLevel, boolean canInteract, boolean canTrack, boolean spectator, double distSqr) {
      return fightActive && presentInLevel && !spectator && canInteract && canTrack && distSqr <= 1024.0;
   }

   public static boolean shouldSend(long now, boolean hasSentBefore, boolean stateChanged, long lastActivity, long lastActivitySent) {
      return !hasSentBefore || stateChanged || lastActivity > lastActivitySent && now - lastActivitySent >= 80L;
   }

   public static int payloadAge(long now, long lastActivity) {
      return (int)Math.clamp(now - lastActivity, 0L, 160L);
   }

   public static boolean isAudiencePollTick(long now, int entityId) {
      return Math.floorMod(now + entityId, 10) == 0;
   }
}
