package com.blockclover.combat;

import com.blockclover.combat.hideout.HideoutFightService;
import com.blockclover.combat.magic.BanditRoll;
import com.blockclover.combat.vault.VaultFightService;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverPages;
import com.blockclover.network.CastWavePayload;
import com.blockclover.network.CloverNetwork;
import java.util.function.Supplier;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries.Keys;

public final class CloverCombat {
   private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(Keys.ATTACHMENT_TYPES, "blockclover");
   static final Supplier<AttachmentType<FighterClaim>> FIGHTER = ATTACHMENTS.register(
      "fighter",
      () -> AttachmentType.builder(() -> FighterClaim.NONE)
         .serialize(FighterClaim.CODEC, FighterClaim::present)
         .sync(ByteBufCodecs.fromCodec(FighterClaim.CODEC.codec()))
         .build()
   );
   static final Supplier<AttachmentType<BanditRoll>> BANDIT_MAGIC = ATTACHMENTS.register(
      "bandit_magic",
      () -> AttachmentType.builder(() -> BanditRoll.NONE)
         .serialize(BanditMagic.CODEC, BanditRoll::present)
         .sync(ByteBufCodecs.fromCodec(BanditMagic.CODEC.codec()))
         .build()
   );
   static final Supplier<AttachmentType<FighterWardView>> WARD = ATTACHMENTS.register(
      "fighter_ward", () -> AttachmentType.builder(() -> FighterWardView.NONE).sync(FighterWardView.CODEC).build()
   );
   static final Supplier<AttachmentType<FighterBindView>> BIND = ATTACHMENTS.register(
      "fighter_bind", () -> AttachmentType.builder(() -> FighterBindView.NONE).sync(FighterBindView.CODEC).build()
   );

   private CloverCombat() {
   }

   public static void register(IEventBus modBus) {
      ATTACHMENTS.register(modBus);
      CombatEvents.register();
      CloverTaskLock.register();
      CloverDefaultDodge.register();
      VaultFightService.register();
      HideoutFightService.register();
      NeoForge.EVENT_BUS.addListener(FightCommands::register);
   }

   public static void payloads(PayloadRegistrar registrar) {
      CloverPages.payloads(registrar);
      registrar.playToClient(ControlLockPayload.TYPE, ControlLockPayload.STREAM_CODEC);
      registrar.playToServer(BreakFreePayload.TYPE, BreakFreePayload.STREAM_CODEC, CloverNetwork.fromPlayer(BreakFreePayload::handle));
      registrar.playToClient(CastWavePayload.TYPE, CastWavePayload.STREAM_CODEC);
      registrar.playToClient(TellPayload.TYPE, TellPayload.STREAM_CODEC);
      registrar.playToClient(EnemyBarPayload.TYPE, EnemyBarPayload.STREAM_CODEC);
      CloverComboService.payloads(registrar);
   }
}
