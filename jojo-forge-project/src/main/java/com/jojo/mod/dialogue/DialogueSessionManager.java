package com.jojo.mod.dialogue;

import com.jojo.mod.dialogue.network.C2SDialogueActionPacket;
import com.jojo.mod.dialogue.network.S2COpenDialoguePacket;
import com.jojo.mod.dialogue.trees.DialogueTreeRegistry;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.NpcIdentity;
import com.jojo.mod.entity.ai.social.VillageSocialNetwork;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.quest.CompanionAffinityManager;
import com.jojo.mod.quest.NpcQuestManager;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.mob.StandMobSupport;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

/**
 * Coordinates active multiplayer-safe NPC dialogue sessions, reputation updates, and SBL conversation locks.
 */
@EventBusSubscriber(modid = "jojo", bus = Bus.FORGE)
public final class DialogueSessionManager {
   private static final double MAX_DISTANCE_SQ = 64.0; // 8.0 blocks

   private static final class ActiveSession {
      final UUID playerUuid;
      final UUID npcUuid;
      final int entityId;
      final DialogueTree tree;
      @Nullable
      final DialogueNode transientEntryNode;
      String currentNodeId;
      final Set<String> rewardedKeys = new HashSet<>();

      ActiveSession(
         UUID playerUuid,
         UUID npcUuid,
         int entityId,
         DialogueTree tree,
         String currentNodeId,
         @Nullable DialogueNode transientEntryNode
      ) {
         this.playerUuid = playerUuid;
         this.npcUuid = npcUuid;
         this.entityId = entityId;
         this.tree = tree;
         this.currentNodeId = currentNodeId;
         this.transientEntryNode = transientEntryNode;
      }
   }

   private static final Map<UUID, ActiveSession> PLAYER_SESSIONS = new ConcurrentHashMap<>();
   private static final Map<UUID, UUID> NPC_SPEAKERS = new ConcurrentHashMap<>();

   private DialogueSessionManager() {
   }

   public static boolean isPlayerInDialogue(@Nullable Player player) {
      return player != null && PLAYER_SESSIONS.containsKey(player.getUUID());
   }

   public static void openDialogue(ServerPlayer player, AbstractSmartNpcEntity npc) {
      if (player == null || npc == null || player.level().isClientSide()) {
         return;
      }
      if (!npc.isAlive() || npc.isCinematicFrozen() || npc.isHostileToPlayers() || npc.isFleeingNow() || npc.getTarget() != null) {
         return;
      }
      if (npc.distanceToSqr(player) > MAX_DISTANCE_SQ) {
         return;
      }

      UUID existingSpeakerId = NPC_SPEAKERS.get(npc.getUUID());
      if (existingSpeakerId != null && !existingSpeakerId.equals(player.getUUID())) {
         ServerPlayer other = player.server.getPlayerList().getPlayer(existingSpeakerId);
         if (other != null && other.isAlive() && other.serverLevel() == player.serverLevel()
            && npc.distanceToSqr(other) <= MAX_DISTANCE_SQ) {
            player.displayClientMessage(
               Component.literal(npc.getNpcSpeakerName() + " está conversando con " + other.getName().getString() + ".")
                  .withStyle(ChatFormatting.YELLOW),
               true
            );
            return;
         }
         NPC_SPEAKERS.remove(npc.getUUID(), existingSpeakerId);
         PLAYER_SESSIONS.remove(existingSpeakerId);
      }

      endPlayerSession(player, false);
      npc.incrementConversationCount(player.getUUID());

      DialogueTree tree = DialogueTreeRegistry.treeFor(npc);
      String mainEntryNodeId = tree.resolveEntryNodeId(DialogueContext.of(player, npc));
      DialogueNode transientEntry = null;
      String initialNodeId = mainEntryNodeId;
      boolean hasDominoReaction = npc instanceof HabitantEntity hab
         && !hab.isSecretEnemy()
         && VillageSocialNetwork.get(player.serverLevel()).findActiveDominoReaction(player.serverLevel(), hab, player) != null;
      if (npc.hasRecentAmbientSpeech() && !hasDominoReaction) {
         String spoken = npc.getRecentAmbientSpeech();
         if (spoken != null && !spoken.isEmpty()) {
            String afterAmbientNodeId = com.jojo.mod.dialogue.trees.HabitantGreetingReplyBuilder.NODE_ID.equals(mainEntryNodeId)
               ? tree.rootNodeId()
               : mainEntryNodeId;
            transientEntry = AmbientSpeechReplyBuilder.buildNode(spoken, afterAmbientNodeId);
            initialNodeId = transientEntry.id();
         }
         npc.clearRecentAmbientSpeech();
      }
      ActiveSession session = new ActiveSession(player.getUUID(), npc.getUUID(), npc.getId(), tree, initialNodeId, transientEntry);
      PLAYER_SESSIONS.put(player.getUUID(), session);
      NPC_SPEAKERS.put(npc.getUUID(), player.getUUID());
      npc.beginDialogueWith(player);

      sendNodePacket(player, npc, session, initialNodeId, null);
   }

   public static void handleClientAction(ServerPlayer player, int entityId, String nodeId, String optionId) {
      if (player == null || optionId == null) {
         return;
      }
      if (C2SDialogueActionPacket.ACTION_CLOSE.equals(optionId)) {
         endPlayerSession(player, false);
         return;
      }

      ActiveSession session = PLAYER_SESSIONS.get(player.getUUID());
      Entity rawEntity = player.serverLevel().getEntity(entityId);
      if (session == null
         || !(rawEntity instanceof AbstractSmartNpcEntity npc)
         || session.entityId != entityId
         || !npc.isAlive()
         || npc.isCinematicFrozen()
         || npc.isHostileToPlayers()
         || npc.isFleeingNow()
         || npc.getTarget() != null
         || npc.distanceToSqr(player) > MAX_DISTANCE_SQ) {
         endPlayerSession(player, true);
         return;
      }

      DialogueNode currentNode = resolveNode(session, session.currentNodeId);
      if (currentNode == null || (nodeId != null && !nodeId.isEmpty() && !nodeId.equals(currentNode.id()))) {
         sendNodePacket(player, npc, session, session.currentNodeId, null);
         return;
      }

      DialogueContext ctx = DialogueContext.of(player, npc);
      DialogueOption selected = null;
      for (DialogueOption opt : currentNode.resolveOptions(ctx)) {
         if (opt.id().equals(optionId)) {
            selected = opt;
            break;
         }
      }

      if (selected == null) {
         sendNodePacket(player, npc, session, currentNode.id(), null);
         return;
      }

      int repDelta = selected.reputationDelta();
      if (repDelta != 0) {
         String rewardKey = currentNode.id() + ":" + selected.id();
         if (!selected.oncePerSession() || session.rewardedKeys.add(rewardKey)) {
            applyReputationChange(player, npc, repDelta);
         }
      }

      DialogueActionResult actionResult = DialogueActionResult.none();
      if (selected.action() != null) {
         DialogueContext updatedCtx = DialogueContext.of(player, npc);
         actionResult = selected.action().execute(updatedCtx);
         if (actionResult == null) {
            actionResult = DialogueActionResult.none();
         }
      }

      if (actionResult.forceClose() || actionResult.postCloseCallback() != null || npc.isHostileToPlayers() || npc.isFleeingNow() || !npc.isAlive()) {
         String bubble = actionResult.closingSpeechBubble();
         var postClose = actionResult.postCloseCallback();
         endPlayerSession(player, true);
         if (bubble != null && !bubble.isEmpty() && npc.isAlive()) {
            npc.speakSmartLine(DialogueContext.of(player, npc).format(bubble), 90, true, false);
         }
         if (postClose != null && npc.isAlive() && !player.hasDisconnected()) {
            postClose.accept(player);
         }
         return;
      }

      String nextNodeId = actionResult.overrideNextNodeId() != null ? actionResult.overrideNextNodeId() : selected.nextNodeId();
      if (nextNodeId == null) {
         String bubble = actionResult.closingSpeechBubble();
         endPlayerSession(player, true);
         if (bubble != null && !bubble.isEmpty()) {
            npc.speakSmartLine(DialogueContext.of(player, npc).format(bubble), 85, false, false);
         }
         return;
      }

      session.currentNodeId = nextNodeId;
      sendNodePacket(player, npc, session, nextNodeId, actionResult.overrideText());
   }

   @Nullable
   private static DialogueNode resolveNode(ActiveSession session, String nodeId) {
      if (session.transientEntryNode != null && session.transientEntryNode.id().equals(nodeId)) {
         return session.transientEntryNode;
      }
      return session.tree.node(nodeId);
   }

   private static void sendNodePacket(
      ServerPlayer player,
      AbstractSmartNpcEntity npc,
      ActiveSession session,
      String nodeId,
      @Nullable String overrideBody
   ) {
      DialogueContext ctx = DialogueContext.of(player, npc);
      DialogueNode node = resolveNode(session, nodeId);
      for (int hop = 0; hop < 4 && node != null && !node.isAllowed(ctx); hop++) {
         String fallback = node.fallbackNodeId();
         if (fallback == null || fallback.equals(node.id())) {
            fallback = session.tree.rootNodeId();
         }
         if (fallback == null || fallback.equals(node.id())) {
            break;
         }
         node = session.tree.node(fallback);
      }
      if (node == null) {
         endPlayerSession(player, true);
         return;
      }

      String resolvedOverrideBody = overrideBody;
      if (node.onEnterAction() != null) {
         DialogueActionResult enterRes = node.onEnterAction().execute(ctx);
         if (enterRes != null) {
            if (enterRes.forceClose() || enterRes.postCloseCallback() != null) {
               String bubble = enterRes.closingSpeechBubble();
               var postClose = enterRes.postCloseCallback();
               endPlayerSession(player, true);
               if (bubble != null && !bubble.isEmpty() && npc.isAlive()) {
                  npc.speakSmartLine(DialogueContext.of(player, npc).format(bubble), 90, true, false);
               }
               if (postClose != null && npc.isAlive() && !player.hasDisconnected()) {
                  postClose.accept(player);
               }
               return;
            }
            if (enterRes.overrideText() != null && resolvedOverrideBody == null) {
               resolvedOverrideBody = enterRes.overrideText();
            }
            ctx = DialogueContext.of(player, npc);
         }
      }

      session.currentNodeId = node.id();
      String body = resolvedOverrideBody != null ? ctx.format(resolvedOverrideBody) : node.resolveText(ctx);

      List<DialogueOption> resolved = node.resolveOptions(ctx);
      List<S2COpenDialoguePacket.OptionData> optionData = new ArrayList<>(resolved.size());
      for (DialogueOption opt : resolved) {
         optionData.add(new S2COpenDialoguePacket.OptionData(opt.id(), opt.resolveLabel(ctx), opt.style()));
      }

      DialogueSpeaker speaker = node.line().speakerOverride() != null
         ? node.line().speakerOverride()
         : (session.tree.defaultSpeaker() != null ? session.tree.defaultSpeaker() : ctx.speaker());
      float typewriterSpeed = node.line().typewriterSpeedOverride() > 0.0F
         ? node.line().typewriterSpeedOverride()
         : speaker.typewriterCharsPerTick();
      String portraitTex = speaker.portraitTexture() == null ? "" : speaker.portraitTexture().toString();

      HeaderMeta meta = buildHeaderMeta(ctx);
      ModNetwork.sendOpenDialogue(
         player,
         new S2COpenDialoguePacket(
            npc.getId(),
            node.id(),
            speaker.displayName(),
            meta.subtitle,
            meta.badgeText,
            meta.badgeColor,
            body,
            ctx.reputation(),
            ctx.reputationLabel(),
            meta.affinityScore,
            meta.affinityLabel,
            speaker.voiceSoundId().toString(),
            speaker.voiceBasePitch(),
            speaker.voicePitchVariance(),
            speaker.voiceVolume(),
            typewriterSpeed,
            portraitTex,
            optionData
         )
      );
   }

   private record HeaderMeta(String subtitle, String badgeText, int badgeColor, int affinityScore, String affinityLabel) {
   }

   private static HeaderMeta buildHeaderMeta(DialogueContext ctx) {
      AbstractSmartNpcEntity npc = ctx.npc();
      NpcIdentity identity = npc.getNpcIdentity();
      if (identity == NpcIdentity.YEFRI) {
         int joy = CompanionAffinityManager.getScore(ctx.player(), CompanionAffinityManager.Companion.YEFRI);
         return new HeaderMeta("Usuario de Soft & Wet", "Soft & Wet", 0xFF5FC2E8, joy, CompanionAffinityManager.moodLabel(joy));
      }
      if (identity == NpcIdentity.FUKO) {
         int joy = CompanionAffinityManager.getScore(ctx.player(), CompanionAffinityManager.Companion.FUKO);
         return new HeaderMeta("Usuaria de Gold Experience", "Gold Experience", 0xFF7AD96E, joy, CompanionAffinityManager.moodLabel(joy));
      }
      if (identity == NpcIdentity.SILAS) {
         int stage = NpcQuestManager.getQuestData(ctx.player()).getInt(NpcQuestManager.KEY_SILAS_STAGE);
         int joy = stage < 7 ? CompanionAffinityManager.getScore(ctx.player(), CompanionAffinityManager.Companion.SILAS) : -1;
         String joyLabel = joy >= 0 ? CompanionAffinityManager.moodLabel(joy) : "";
         int trustPct = Math.min(100, stage * 16);
         return new HeaderMeta("Habitante Misterioso", "Confianza: " + trustPct + "%", stage >= 6 ? 0xFFE5534B : 0xFFD4A44C, joy, joyLabel);
      }

      HabitantEntity hab = (HabitantEntity)npc;
      boolean playerStand = StandManager.getStandType(ctx.player()).isPresent() || StandMobSupport.hasJCraftStand(ctx.player());
      if (hab.hasLoreProfile()) {
         var profile = hab.getLoreProfile();
         String subtitle = profile.professionName() + " · " + profile.personality().displayName();
         String badge = (hab.hasStand() && playerStand) ? "Usuario de Stand" : profile.personality().displayName();
         int badgeColor = (hab.hasStand() && playerStand) ? 0xFFE5B84B : profile.personality().badgeColor();
         return new HeaderMeta(subtitle, badge, badgeColor, -1, "");
      }
      String subtitle = hab.getRole().displayTitle() + " · " + hab.getSbrPersona().getDisplayName();
      String badge = (hab.hasStand() && playerStand) ? "Usuario de Stand" : hab.getSbrPersona().getDisplayName();
      int badgeColor = (hab.hasStand() && playerStand) ? 0xFFE5B84B : 0xFF8FB8D8;
      return new HeaderMeta(subtitle, badge, badgeColor, -1, "");
   }

   static void applyReputationChange(ServerPlayer player, AbstractSmartNpcEntity npc, int delta) {
      if (player == null || npc == null || delta == 0) {
         return;
      }
      int updatedRep = npc.modifyReputation(player.getUUID(), delta);
      syncCompanionAffinityDelta(player, npc, delta);
      if (npc.level() instanceof ServerLevel sl) {
         spawnReputationFeedback(sl, npc, delta);
         if (npc instanceof HabitantEntity hab && !hab.isSecretEnemy()) {
            if (delta > 0 && updatedRep >= 25) {
               VillageSocialNetwork.get(sl).recordPlayerHelpedOrTrusted(sl, hab, player);
            } else if (delta <= -12) {
               VillageSocialNetwork.get(sl).recordPlayerHurtOrProvoked(sl, hab, player);
            }
         }
      }
   }

   private static void syncCompanionAffinityDelta(ServerPlayer player, AbstractSmartNpcEntity npc, int repDelta) {
      int joyDelta = repDelta > 0 ? Math.max(1, repDelta / 2) : Math.min(-1, repDelta / 2);
      switch (npc.getNpcIdentity()) {
         case YEFRI -> CompanionAffinityManager.addScore(player, CompanionAffinityManager.Companion.YEFRI, joyDelta);
         case FUKO -> CompanionAffinityManager.addScore(player, CompanionAffinityManager.Companion.FUKO, joyDelta);
         case SILAS -> {
            if (npc instanceof HabitantEntity h && !h.isBetrayed()) {
               CompanionAffinityManager.addScore(player, CompanionAffinityManager.Companion.SILAS, joyDelta);
            }
         }
         default -> {
         }
      }
   }

   private static void spawnReputationFeedback(ServerLevel level, AbstractSmartNpcEntity npc, int delta) {
      if (delta > 0) {
         level.sendParticles(ParticleTypes.HAPPY_VILLAGER, npc.getX(), npc.getY() + 1.9, npc.getZ(), 5, 0.3, 0.3, 0.3, 0.02);
         level.playSound(null, npc.getX(), npc.getY(), npc.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.NEUTRAL, 0.65F, 1.2F);
      } else if (delta < 0) {
         level.sendParticles(ParticleTypes.ANGRY_VILLAGER, npc.getX(), npc.getY() + 1.9, npc.getZ(), 5, 0.3, 0.3, 0.3, 0.02);
         level.playSound(null, npc.getX(), npc.getY(), npc.getZ(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.85F, 0.9F);
      }
   }

   public static void endPlayerSession(@Nullable ServerPlayer player, boolean sendClosePacket) {
      if (player == null) {
         return;
      }
      ActiveSession removed = PLAYER_SESSIONS.remove(player.getUUID());
      if (removed != null) {
         NPC_SPEAKERS.remove(removed.npcUuid, player.getUUID());
         Entity ent = player.serverLevel().getEntity(removed.entityId);
         if (ent instanceof AbstractSmartNpcEntity npc) {
            npc.endDialogueWith(player.getUUID());
         }
      }
      if (sendClosePacket && !player.hasDisconnected()) {
         ModNetwork.sendOpenDialogue(player, S2COpenDialoguePacket.close());
      }
   }

   public static void endNpcSession(@Nullable AbstractSmartNpcEntity npc, boolean sendClosePacket) {
      if (npc == null) {
         return;
      }
      UUID playerUuid = NPC_SPEAKERS.remove(npc.getUUID());
      npc.endDialogueWith(null);
      if (playerUuid != null) {
         PLAYER_SESSIONS.remove(playerUuid);
         if (sendClosePacket && npc.level() instanceof ServerLevel level) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(playerUuid);
            if (player != null && !player.hasDisconnected()) {
               ModNetwork.sendOpenDialogue(player, S2COpenDialoguePacket.close());
            }
         }
      }
   }

   @SubscribeEvent
   public static void onLivingHurt(LivingHurtEvent event) {
      if (event.getEntity().level().isClientSide()) {
         return;
      }
      if (event.getEntity() instanceof ServerPlayer player && PLAYER_SESSIONS.containsKey(player.getUUID())) {
         endPlayerSession(player, true);
      } else if (event.getEntity() instanceof AbstractSmartNpcEntity npc && npc.isConversingWithPlayer()) {
         endNpcSession(npc, true);
      }
   }

   @SubscribeEvent
   public static void onLivingDeath(LivingDeathEvent event) {
      if (event.getEntity().level().isClientSide()) {
         return;
      }
      if (event.getEntity() instanceof ServerPlayer player && PLAYER_SESSIONS.containsKey(player.getUUID())) {
         endPlayerSession(player, true);
      } else if (event.getEntity() instanceof AbstractSmartNpcEntity npc && npc.isConversingWithPlayer()) {
         endNpcSession(npc, true);
      }
   }

   @SubscribeEvent
   public static void onServerTick(TickEvent.ServerTickEvent event) {
      if (event.phase != TickEvent.Phase.END || PLAYER_SESSIONS.isEmpty()) {
         return;
      }
      if (event.getServer().getTickCount() % 5 != 0) {
         return;
      }
      for (ActiveSession session : new ArrayList<>(PLAYER_SESSIONS.values())) {
         ServerPlayer player = event.getServer().getPlayerList().getPlayer(session.playerUuid);
         if (player == null || !player.isAlive() || player.hasDisconnected()) {
            PLAYER_SESSIONS.remove(session.playerUuid);
            NPC_SPEAKERS.remove(session.npcUuid, session.playerUuid);
            continue;
         }
         Entity raw = player.serverLevel().getEntity(session.entityId);
         if (!(raw instanceof AbstractSmartNpcEntity npc)
            || !npc.isAlive()
            || npc.isRemoved()
            || npc.isCinematicFrozen()
            || npc.isHostileToPlayers()
            || npc.isFleeingNow()
            || npc.getTarget() != null
            || npc.distanceToSqr(player) > MAX_DISTANCE_SQ) {
            endPlayerSession(player, true);
         }
      }
   }

   @SubscribeEvent
   public static void onPlayerLoggedOut(PlayerLoggedOutEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         endPlayerSession(player, false);
      }
   }
}
