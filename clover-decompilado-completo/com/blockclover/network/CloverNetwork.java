package com.blockclover.network;

import com.blockclover.combat.CloverCombat;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.economy.ShopPayloads;
import com.blockclover.economy.ShopService;
import com.blockclover.encounter.FightCueOrigin;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.party.PartyPayloads;
import com.blockclover.party.PartyService;
import com.blockclover.quest.CloverQuests;
import com.blockclover.release.ReleaseSyncPayload;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.net.CrimsonBloodthornPayload;
import com.blockclover.relic.net.FallingBellPayload;
import com.blockclover.relic.net.RelicCastPayload;
import com.blockclover.relic.net.RelicCastStatePayload;
import com.blockclover.relic.net.RelicEnterPayload;
import com.blockclover.relic.net.RelicEquipPayload;
import com.blockclover.relic.net.RelicPartyPayload;
import com.blockclover.relic.net.RelicPickOfferPayload;
import com.blockclover.relic.net.RelicPickPayload;
import com.blockclover.relic.net.RelicRefusalPayload;
import com.blockclover.relic.net.RelicStatePayload;
import com.blockclover.relic.net.SteelBulwarkPayload;
import com.blockclover.relic.net.TomeBindingPayload;
import com.blockclover.relic.net.TomeConfinementPayload;
import com.blockclover.relic.net.TomeReversalPayload;
import com.blockclover.relic.net.VeilOfNightPayload;
import com.blockclover.skill.CloverSkills;
import com.blockclover.trade.TradePayloads;
import com.blockclover.trade.TradeService;
import com.blockclover.worldevent.EventAlliesPayload;
import com.blockclover.worldevent.EventDispatch;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class CloverNetwork {
   public static final String PROTOCOL_VERSION = "94";

   private CloverNetwork() {
   }

   public static <T extends CustomPacketPayload> IPayloadHandler<T> fromPlayer(IPayloadHandler<T> handler) {
      return (request, context) -> context.enqueueWork(() -> {
         if (context.player() instanceof ServerPlayer player) {
            FightCueOrigin.run(player, () -> handler.handle(request, context));
         }
      });
   }

   public static <T extends CustomPacketPayload> IPayloadHandler<T> duringGameplay(IPayloadHandler<T> handler) {
      return fromPlayer((request, context) -> {
         if (!CloverTaskLock.sceneActive((ServerPlayer)context.player())) {
            handler.handle(request, context);
         }
      });
   }

   public static void register(RegisterPayloadHandlersEvent event) {
      PayloadRegistrar registrar = event.registrar("blockclover").versioned("94");
      registrar.playToServer(AdminQueryPayload.TYPE, AdminQueryPayload.CODEC, AdminQueryPayload::handle);
      registrar.playToClient(AdminReplyPayload.TYPE, AdminReplyPayload.CODEC);
      registrar.playToClient(GhostPosePayload.TYPE, GhostPosePayload.CODEC);
      registrar.playToClient(GhostLookPayload.TYPE, GhostLookPayload.CODEC);
      registrar.playToClient(FightArenaPayload.TYPE, FightArenaPayload.CODEC);
      registrar.playToClient(SoftWallsPayload.TYPE, SoftWallsPayload.CODEC);
      registrar.playToClient(ReleaseSyncPayload.TYPE, ReleaseSyncPayload.CODEC);
      registrar.playToServer(TrainStatPayload.TYPE, TrainStatPayload.STREAM_CODEC, duringGameplay(TrainStatPayload::handle));
      registrar.playToServer(SkipStatTutorialPayload.TYPE, SkipStatTutorialPayload.STREAM_CODEC, SkipStatTutorialPayload::handle);
      registrar.playToServer(EquipTrinketPayload.TYPE, EquipTrinketPayload.CODEC, duringGameplay(EquipTrinketPayload::handle));
      registrar.playToClient(LootRevealPayload.TYPE, LootRevealPayload.CODEC);
      registrar.playToClient(TrainResultPayload.TYPE, TrainResultPayload.STREAM_CODEC);
      registrar.playToServer(ResetStatsPayload.TYPE, ResetStatsPayload.STREAM_CODEC, ResetStatsPayload::handle);
      registrar.playToClient(ResetResultPayload.TYPE, ResetResultPayload.STREAM_CODEC);
      registrar.playToServer(RaceRollActionPayload.TYPE, RaceRollActionPayload.STREAM_CODEC, RaceRollActionPayload::handle);
      registrar.playToClient(RaceRollStatePayload.TYPE, RaceRollStatePayload.STREAM_CODEC);
      registrar.playToClient(BenchStartPayload.TYPE, BenchStartPayload.STREAM_CODEC);
      registrar.playToServer(SetAppearancePayload.TYPE, SetAppearancePayload.STREAM_CODEC, duringGameplay(SetAppearancePayload::handle));
      registrar.playToClient(AppearanceAnswerPayload.TYPE, AppearanceAnswerPayload.STREAM_CODEC);
      registrar.playToClient(AppearanceSyncPayload.TYPE, AppearanceSyncPayload.STREAM_CODEC);
      registrar.playToClient(PlayerPortraitPayloads.Snapshot.TYPE, PlayerPortraitPayloads.Snapshot.CODEC);
      registrar.playToClient(PlayerPortraitPayloads.Update.TYPE, PlayerPortraitPayloads.Update.CODEC);
      registrar.playToClient(TabListStatusPayloads.Snapshot.TYPE, TabListStatusPayloads.Snapshot.CODEC);
      registrar.playToClient(TabListStatusPayloads.Update.TYPE, TabListStatusPayloads.Update.CODEC);
      registrar.playToClient(TabListStatusPayloads.Remove.TYPE, TabListStatusPayloads.Remove.CODEC);
      registrar.playToServer(SquadRobeTogglePayload.TYPE, SquadRobeTogglePayload.STREAM_CODEC, duringGameplay(SquadRobeTogglePayload::handle));
      registrar.playToClient(CastStartPayload.TYPE, CastStartPayload.STREAM_CODEC);
      registrar.playToServer(RelicCastPayload.TYPE, RelicCastPayload.STREAM_CODEC, fromPlayer(RelicService::cast));
      registrar.playToServer(RelicEquipPayload.TYPE, RelicEquipPayload.STREAM_CODEC, duringGameplay(RelicService::equip));
      registrar.playToServer(RelicPickPayload.TYPE, RelicPickPayload.STREAM_CODEC, duringGameplay(RelicService::pick));
      registrar.playToServer(RelicEnterPayload.TYPE, RelicEnterPayload.STREAM_CODEC, duringGameplay(RelicService::enter));
      registrar.playToClient(RelicStatePayload.TYPE, RelicStatePayload.STREAM_CODEC);
      registrar.playToClient(RelicPickOfferPayload.TYPE, RelicPickOfferPayload.STREAM_CODEC);
      registrar.playToClient(RelicPartyPayload.TYPE, RelicPartyPayload.STREAM_CODEC);
      registrar.playToClient(RelicRefusalPayload.TYPE, RelicRefusalPayload.STREAM_CODEC);
      registrar.playToClient(RelicCastStatePayload.TYPE, RelicCastStatePayload.STREAM_CODEC);
      registrar.playToClient(SteelBulwarkPayload.TYPE, SteelBulwarkPayload.STREAM_CODEC);
      registrar.playToClient(FallingBellPayload.TYPE, FallingBellPayload.STREAM_CODEC);
      registrar.playToClient(VeilOfNightPayload.TYPE, VeilOfNightPayload.STREAM_CODEC);
      registrar.playToClient(TomeConfinementPayload.TYPE, TomeConfinementPayload.STREAM_CODEC);
      registrar.playToClient(TomeBindingPayload.TYPE, TomeBindingPayload.STREAM_CODEC);
      registrar.playToClient(TomeReversalPayload.TYPE, TomeReversalPayload.STREAM_CODEC);
      registrar.playToClient(CrimsonBloodthornPayload.TYPE, CrimsonBloodthornPayload.STREAM_CODEC);
      registrar.playToClient(CastPageReplyPayload.TYPE, CastPageReplyPayload.STREAM_CODEC);
      registrar.playToClient(CastTrackingPayload.TYPE, CastTrackingPayload.STREAM_CODEC);
      registrar.playToClient(CastAimPayload.TYPE, CastAimPayload.STREAM_CODEC);
      registrar.playToClient(CastLiveAimPayload.TYPE, CastLiveAimPayload.STREAM_CODEC);
      registrar.playToClient(YunoKnifePayload.TYPE, YunoKnifePayload.CODEC);
      registrar.playToClient(SlamLandingPayload.TYPE, SlamLandingPayload.CODEC);
      registrar.playToClient(CloverMagnaScorchPayload.TYPE, CloverMagnaScorchPayload.CODEC);
      registrar.playToClient(CloverSekkeEventPayload.TYPE, CloverSekkeEventPayload.CODEC);
      registrar.playToServer(SekkeInputPayload.TYPE, SekkeInputPayload.CODEC, duringGameplay(SekkeInputPayload::handle));
      registrar.playToClient(CloverMarsEventPayload.TYPE, CloverMarsEventPayload.CODEC);
      registrar.playToClient(CloverLuckEventPayload.TYPE, CloverLuckEventPayload.CODEC);
      registrar.playToClient(CloverHeathEventPayload.TYPE, CloverHeathEventPayload.CODEC);
      registrar.playToServer(MarsDefensePayload.TYPE, MarsDefensePayload.CODEC, fromPlayer(MarsDefensePayload::handle));
      registrar.playToClient(CloverDodgePayload.TYPE, CloverDodgePayload.CODEC);
      registrar.playToClient(CloverLotusEventPayload.TYPE, CloverLotusEventPayload.CODEC);
      registrar.playToClient(CloverMimosaEventPayload.TYPE, CloverMimosaEventPayload.CODEC);
      registrar.playToServer(MimosaActionPayload.TYPE, MimosaActionPayload.CODEC, fromPlayer(MimosaActionPayload::handle));
      registrar.playToClient(CloverNoelleEventPayload.TYPE, CloverNoelleEventPayload.CODEC);
      registrar.playToClient(SpellContactPayload.TYPE, SpellContactPayload.CODEC);
      registrar.playToClient(CloverSpellReturnPayload.TYPE, CloverSpellReturnPayload.CODEC);
      registrar.playToServer(LotusBoardPayload.TYPE, LotusBoardPayload.CODEC, duringGameplay(LotusBoardPayload::handle));
      registrar.playToClient(DashContactPayload.TYPE, DashContactPayload.STREAM_CODEC);
      registrar.playToClient(GreatswordContactPayload.TYPE, GreatswordContactPayload.CODEC);
      registrar.playToServer(FarmActionPayload.TYPE, FarmActionPayload.STREAM_CODEC, duringGameplay(FarmActionPayload::handle));
      registrar.playToServer(EatFoodPayload.TYPE, EatFoodPayload.STREAM_CODEC, duringGameplay(EatFoodPayload::handle));
      registrar.playToClient(FarmStatePayload.TYPE, FarmStatePayload.STREAM_CODEC);
      registrar.playToClient(FarmMotionPayload.TYPE, FarmMotionPayload.STREAM_CODEC);
      registrar.playToServer(KitchenActPayload.TYPE, KitchenActPayload.STREAM_CODEC, duringGameplay(KitchenActPayload::handle));
      registrar.playToClient(KitchenCookPayload.TYPE, KitchenCookPayload.STREAM_CODEC);
      registrar.playToServer(CeremonyActionPayload.TYPE, CeremonyActionPayload.STREAM_CODEC, CeremonyActionPayload::handle);
      registrar.playToClient(CeremonyStatePayload.TYPE, CeremonyStatePayload.STREAM_CODEC);
      registrar.playToClient(GrimoireRevealPayload.TYPE, GrimoireRevealPayload.STREAM_CODEC);
      registrar.playToServer(RerollActionPayload.TYPE, RerollActionPayload.CODEC, duringGameplay(RerollActionPayload::handle));
      registrar.playToClient(RerollAnswerPayload.TYPE, RerollAnswerPayload.CODEC);
      registrar.playToClient(ModeStatePayload.TYPE, ModeStatePayload.STREAM_CODEC);
      registrar.playToClient(CastReadyPayload.TYPE, CastReadyPayload.STREAM_CODEC);
      registrar.playToClient(MoveHitFlashPayload.TYPE, MoveHitFlashPayload.STREAM_CODEC);
      registrar.playToClient(HitFeelPayload.TYPE, HitFeelPayload.STREAM_CODEC);
      registrar.playToServer(ModeTogglePayload.TYPE, ModeTogglePayload.STREAM_CODEC, fromPlayer(ModeTogglePayload::handle));
      registrar.playToServer(AimPointPayload.TYPE, AimPointPayload.STREAM_CODEC, fromPlayer(AimPointPayload::handle));
      registrar.playToServer(TestSwordSwingPayload.TYPE, TestSwordSwingPayload.STREAM_CODEC, fromPlayer(TestSwordSwingPayload::handle));
      registrar.playToServer(AttackMovementPayload.TYPE, AttackMovementPayload.CODEC, fromPlayer(AttackMovementPayload::handle));
      registrar.playToServer(TestSwordStancePayload.TYPE, TestSwordStancePayload.STREAM_CODEC, fromPlayer(TestSwordStancePayload::handle));
      registrar.playToServer(DropCarryLogPayload.TYPE, DropCarryLogPayload.STREAM_CODEC, duringGameplay(DropCarryLogPayload::handle));
      registrar.playToServer(PartyPayloads.ActionPayload.TYPE, PartyPayloads.ActionPayload.CODEC, PartyService::handle);
      registrar.playToClient(PartyPayloads.StatePayload.TYPE, PartyPayloads.StatePayload.CODEC);
      registrar.playToClient(PartyPayloads.RosterPayload.TYPE, PartyPayloads.RosterPayload.CODEC);
      registrar.playToClient(PartyPayloads.FramesPayload.TYPE, PartyPayloads.FramesPayload.CODEC);
      registrar.playToServer(TradePayloads.ActionPayload.TYPE, TradePayloads.ActionPayload.CODEC, duringGameplay(TradeService::handle));
      registrar.playToClient(TradePayloads.StatePayload.TYPE, TradePayloads.StatePayload.CODEC);
      registrar.playToClient(TradePayloads.NearbyPayload.TYPE, TradePayloads.NearbyPayload.CODEC);
      registrar.playToClient(TradePayloads.NoticePayload.TYPE, TradePayloads.NoticePayload.CODEC);
      registrar.playToServer(ShopPayloads.Request.TYPE, ShopPayloads.Request.CODEC, duringGameplay(ShopService::request));
      registrar.playToServer(ShopPayloads.Buy.TYPE, ShopPayloads.Buy.CODEC, ShopService::buy);
      registrar.playToClient(ShopPayloads.Answer.TYPE, ShopPayloads.Answer.CODEC);
      registrar.playToClient(ShopPayloads.State.TYPE, ShopPayloads.State.CODEC);
      CloverNpcs.payloads(registrar);
      registrar.playToClient(EventDispatch.TYPE, EventDispatch.CODEC);
      registrar.playToClient(EventAlliesPayload.TYPE, EventAlliesPayload.CODEC);
      CloverQuests.payloads(registrar);
      CloverCombat.payloads(registrar);
      CloverSkills.payloads(registrar);
   }
}
