package com.blockclover.quest;

import com.blockclover.cutscene.HageOverlookCutscene;
import com.blockclover.cutscene.HageOverlookCutsceneCancelPayload;
import com.blockclover.cutscene.HageOverlookCutscenePayload;
import com.blockclover.cutscene.RevchiAmbushCutscene;
import com.blockclover.cutscene.RevchiCutsceneCancelPayload;
import com.blockclover.cutscene.RevchiCutscenePayload;
import com.blockclover.cutscene.SceneReadyPayload;
import com.blockclover.quest.people.PeopleDirector;
import com.blockclover.quest.site.QuestSites;
import com.blockclover.quest.site.SparDeaths;
import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries.Keys;

public final class CloverQuests {
   private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(Keys.ATTACHMENT_TYPES, "blockclover");
   public static final Supplier<AttachmentType<StoryClock>> STORY_CLOCK = ATTACHMENTS.register(
      "story_clock", () -> AttachmentType.builder(() -> new StoryClock()).serialize(StoryClock.CODEC).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<QuestSave>> QUEST_SAVE = ATTACHMENTS.register(
      "quest_save", () -> AttachmentType.builder(() -> QuestSave.EMPTY).serialize(QuestSave.CODEC, save -> !save.isEmpty()).copyOnDeath().build()
   );
   static final Supplier<AttachmentType<Map<String, String>>> QUEST_BACKUPS = ATTACHMENTS.register(
      "quest_upgrade_backups",
      () -> AttachmentType.builder(Map::of)
         .serialize(Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("revisions"), records -> !records.isEmpty())
         .copyOnDeath()
         .build()
   );
   public static final Supplier<AttachmentType<List<ItemStack>>> DEATH_KEPT = ATTACHMENTS.register(
      "death_kept_quest_items",
      () -> AttachmentType.builder(() -> List.of()).serialize(ItemStack.CODEC.listOf().fieldOf("stacks"), stacks -> !stacks.isEmpty()).build()
   );
   public static final Supplier<AttachmentType<SparDeaths.Kept>> SPAR_KEPT = ATTACHMENTS.register(
      "spar_death_kept", () -> AttachmentType.builder(() -> SparDeaths.Kept.NONE).serialize(SparDeaths.Kept.CODEC, SparDeaths.Kept::present).build()
   );

   private CloverQuests() {
   }

   public static void register(IEventBus modBus) {
      ATTACHMENTS.register(modBus);
      QuestService.register();
      QuestItems.register();
      QuestSites.register(modBus);
      PeopleDirector.register();
      RevchiAmbushCutscene.register();
      HageOverlookCutscene.register();
      NeoForge.EVENT_BUS.addListener(QuestCommands::register);
   }

   public static void payloads(PayloadRegistrar registrar) {
      registrar.playToClient(QuestSyncPayload.TYPE, QuestSyncPayload.STREAM_CODEC);
      registrar.playToClient(QuestNoticesPayload.TYPE, QuestNoticesPayload.STREAM_CODEC);
      registrar.playToClient(QuestWaypointPayload.TYPE, QuestWaypointPayload.STREAM_CODEC);
      registrar.playToClient(QuestDialoguePayload.TYPE, QuestDialoguePayload.STREAM_CODEC);
      registrar.playToClient(QuestDialogueEndPayload.TYPE, QuestDialogueEndPayload.STREAM_CODEC);
      registrar.playToClient(RevchiCutscenePayload.TYPE, RevchiCutscenePayload.STREAM_CODEC);
      registrar.playToClient(HageOverlookCutscenePayload.TYPE, HageOverlookCutscenePayload.STREAM_CODEC);
      registrar.playToServer(QuestReplyPayload.TYPE, QuestReplyPayload.STREAM_CODEC, QuestReplyPayload::handle);
      registrar.playToServer(QuestActionPayload.TYPE, QuestActionPayload.STREAM_CODEC, QuestActionPayload::handle);
      registrar.playToServer(RevchiCutsceneCancelPayload.TYPE, RevchiCutsceneCancelPayload.STREAM_CODEC, RevchiCutsceneCancelPayload::handle);
      registrar.playToServer(SceneReadyPayload.TYPE, SceneReadyPayload.STREAM_CODEC, SceneReadyPayload::handle);
      registrar.playToServer(HageOverlookCutsceneCancelPayload.TYPE, HageOverlookCutsceneCancelPayload.STREAM_CODEC, HageOverlookCutsceneCancelPayload::handle);
   }
}
