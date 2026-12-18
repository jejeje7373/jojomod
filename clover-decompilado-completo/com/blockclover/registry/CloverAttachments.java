package com.blockclover.registry;

import com.blockclover.aim.CloverMeleeFocus;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.combat.CloverHeathStatus;
import com.blockclover.combat.CloverLotusStatus;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.CloverMagnaStatus;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.combat.CloverMimosaStatus;
import com.blockclover.combat.CloverNoelleStatus;
import com.blockclover.combat.CloverRevchiStatus;
import com.blockclover.combat.CloverSekkeStatus;
import com.blockclover.combat.FighterPhase;
import com.blockclover.combat.FighterStance;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.cutscene.SceneMarker;
import com.blockclover.economy.ShopService;
import com.blockclover.economy.WalletState;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmVisit;
import com.blockclover.farming.FoodWheelRules;
import com.blockclover.loot.LootLedger;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.loot.WorldEventRewards;
import com.blockclover.magic.CloverAntiMagicRules;
import com.blockclover.magic.CloverDemonSlayerRpg;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.magic.MovePicks;
import com.blockclover.magic.PageLocks;
import com.blockclover.magic.PagePresentation;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.quest.site.DynamicEncounterRules;
import com.blockclover.quest.site.DynamicEncounterSave;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.reward.ScrollRewardState;
import com.blockclover.rerolls.RerollState;
import com.blockclover.squad.PlayerSquad;
import com.blockclover.stats.EnemyProfile;
import com.blockclover.stats.FightLedger;
import com.blockclover.stats.MentorRewards;
import com.blockclover.stats.PlayerActivity;
import com.blockclover.stats.PlayerMana;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.RaceRollProgress;
import com.blockclover.stats.StatResetRules;
import com.blockclover.trade.TradeState;
import com.mojang.serialization.Codec;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.Clone;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries.Keys;

public final class CloverAttachments {
   public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES = DeferredRegister.create(Keys.ATTACHMENT_TYPES, "blockclover");
   public static final Supplier<AttachmentType<Integer>> FIGHTING_LEVEL = ATTACHMENT_TYPES.register(
      "fighting_level", () -> AttachmentType.builder(() -> 0).sync((holder, recipient) -> holder == recipient, ByteBufCodecs.VAR_INT).build()
   );
   public static final Supplier<AttachmentType<Integer>> CARRIED_PUP = ATTACHMENT_TYPES.register(
      "carried_pup", () -> AttachmentType.builder(() -> 0).sync((holder, viewer) -> holder == viewer, ByteBufCodecs.VAR_INT).build()
   );
   public static final Supplier<AttachmentType<Boolean>> CARRYING_LOG = ATTACHMENT_TYPES.register(
      "carrying_log",
      () -> AttachmentType.builder(() -> false)
         .serialize(Codec.BOOL.fieldOf("carrying"), carrying -> carrying)
         .sync((holder, viewer) -> holder == viewer, ByteBufCodecs.BOOL)
         .build()
   );
   public static final Supplier<AttachmentType<SceneMarker>> SCENE_MARKER = ATTACHMENT_TYPES.register(
      "scene_marker", () -> AttachmentType.builder(() -> SceneMarker.NONE).serialize(SceneMarker.CODEC, marker -> !marker.isNone()).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<RelicState>> RELIC = ATTACHMENT_TYPES.register(
      "relic",
      () -> AttachmentType.builder(() -> RelicState.EMPTY).serialize(RelicState.CODEC.fieldOf("relic"), s -> !s.equals(RelicState.EMPTY)).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<ScrollRewardState>> SCROLL_REWARDS = ATTACHMENT_TYPES.register(
      "scroll_rewards",
      () -> AttachmentType.builder(() -> ScrollRewardState.EMPTY)
         .serialize(ScrollRewardState.CODEC, s -> !s.equals(ScrollRewardState.EMPTY))
         .copyOnDeath()
         .build()
   );
   public static final Supplier<AttachmentType<DynamicEncounterRules.Save>> DYNAMIC_ENCOUNTERS = ATTACHMENT_TYPES.register(
      "dynamic_encounters", () -> AttachmentType.builder(DynamicEncounterRules::newSave).serialize(DynamicEncounterSave.CODEC).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<WorldEventRewards.Receipt>> EVENT_REWARD_RECEIPT = ATTACHMENT_TYPES.register(
      "event_reward_receipt",
      () -> AttachmentType.builder(() -> WorldEventRewards.Receipt.EMPTY).serialize(WorldEventRewards.Receipt.CODEC).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<WalletState>> WALLET = ATTACHMENT_TYPES.register(
      "wallet", () -> AttachmentType.builder(() -> WalletState.EMPTY).serialize(WalletState.SAVED).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<ShopService.RequestLimit>> SHOP_LIMIT = ATTACHMENT_TYPES.register(
      "shop_limit", () -> AttachmentType.builder(() -> new ShopService.RequestLimit()).build()
   );
   public static final Supplier<AttachmentType<RoadTrinkets.Collection>> ROAD_TRINKETS = ATTACHMENT_TYPES.register(
      "road_trinkets",
      () -> AttachmentType.builder(() -> RoadTrinkets.Collection.EMPTY)
         .serialize(RoadTrinkets.Collection.CODEC)
         .copyOnDeath()
         .sync((holder, player) -> holder == player, ByteBufCodecs.fromCodec(RoadTrinkets.Collection.CODEC.codec()))
         .build()
   );
   public static final Supplier<AttachmentType<TradeState>> TRADE_STATE = ATTACHMENT_TYPES.register(
      "trade_state", () -> AttachmentType.builder(() -> TradeState.EMPTY).serialize(TradeState.CODEC).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<CloverAntiMagicRules.Meter>> ANTI_MAGIC_STRAIN = ATTACHMENT_TYPES.register(
      "anti_magic_strain",
      () -> AttachmentType.builder(() -> CloverAntiMagicRules.Meter.EMPTY)
         .serialize(CloverAntiMagicRules.Meter.CODEC)
         .copyOnDeath()
         .sync(CloverAntiMagicRules.Meter.STREAM_CODEC)
         .build()
   );
   public static final Supplier<AttachmentType<CloverAntiMagicRules.Cuts>> ANTI_MAGIC_CUTS = ATTACHMENT_TYPES.register(
      "anti_magic_cuts", () -> AttachmentType.builder(CloverAntiMagicRules.Cuts::new).build()
   );
   public static final Supplier<AttachmentType<Boolean>> DEMON_SLAYER_STRAIN = ATTACHMENT_TYPES.register(
      "demon_slayer_strain", () -> AttachmentType.builder(() -> false).sync(ByteBufCodecs.BOOL).build()
   );
   public static final Supplier<AttachmentType<CloverDemonSlayerRpg.Marks>> DEMON_SLAYER_FRACTURES = ATTACHMENT_TYPES.register(
      "demon_slayer_fractures",
      () -> AttachmentType.builder(() -> CloverDemonSlayerRpg.Marks.NONE)
         .sync((holder, recipient) -> holder == recipient, CloverDemonSlayerRpg.Marks.CODEC)
         .build()
   );
   public static final Supplier<AttachmentType<CloverDemonSlayerRpg.Flank>> DEMON_SLAYER_FLANK = ATTACHMENT_TYPES.register(
      "demon_slayer_flank", () -> AttachmentType.builder(() -> new CloverDemonSlayerRpg.Flank(new UUID(0L, 0L), -1L, -1L)).build()
   );
   public static final Supplier<AttachmentType<CloverUnrealSword.Start>> TEST_SWORD_START = ATTACHMENT_TYPES.register(
      "test_sword_start", () -> AttachmentType.builder(() -> CloverUnrealSword.Start.NONE).sync(CloverUnrealSword.Start.CODEC).build()
   );
   public static final Supplier<AttachmentType<MeleeComboChain.State>> MELEE_COMBO = ATTACHMENT_TYPES.register(
      "melee_combo", () -> AttachmentType.builder(() -> MeleeComboChain.State.NONE).sync(MeleeComboChain.State.CODEC).build()
   );
   public static final Supplier<AttachmentType<CloverMeleeFocus.State>> MELEE_FOCUS = ATTACHMENT_TYPES.register(
      "melee_focus",
      () -> AttachmentType.builder(() -> CloverMeleeFocus.State.NONE).sync((holder, viewer) -> holder == viewer, CloverMeleeFocus.State.CODEC).build()
   );
   public static final Supplier<AttachmentType<Boolean>> BOOK_BATTLE = ATTACHMENT_TYPES.register(
      "book_battle", () -> AttachmentType.builder(() -> false).sync(ByteBufCodecs.BOOL).build()
   );
   public static final Supplier<AttachmentType<CloverNoelleStatus>> NOELLE_STATUS = ATTACHMENT_TYPES.register(
      "noelle_status", () -> AttachmentType.builder(() -> CloverNoelleStatus.NONE).sync(CloverNoelleStatus.CODEC).build()
   );
   public static final Supplier<AttachmentType<CloverMagnaStatus>> MAGNA_STATUS = ATTACHMENT_TYPES.register(
      "magna_status", () -> AttachmentType.builder(() -> CloverMagnaStatus.NONE).sync(CloverMagnaStatus.CODEC).build()
   );
   public static final Supplier<AttachmentType<CloverHeathStatus>> HEATH_STATUS = ATTACHMENT_TYPES.register(
      "heath_status", () -> AttachmentType.builder(() -> CloverHeathStatus.NONE).sync(CloverHeathStatus.CODEC).build()
   );
   public static final Supplier<AttachmentType<CloverMarsStatus>> MARS_STATUS = ATTACHMENT_TYPES.register(
      "mars_status", () -> AttachmentType.builder(() -> CloverMarsStatus.NONE).sync(CloverMarsStatus.CODEC).build()
   );
   public static final Supplier<AttachmentType<CloverLuckStatus>> LUCK_STATUS = ATTACHMENT_TYPES.register(
      "luck_status", () -> AttachmentType.builder(() -> CloverLuckStatus.NONE).sync(CloverLuckStatus.CODEC).build()
   );
   public static final Supplier<AttachmentType<CloverSekkeStatus>> SEKKE_STATUS = ATTACHMENT_TYPES.register(
      "sekke_status", () -> AttachmentType.builder(() -> CloverSekkeStatus.NONE).sync(CloverSekkeStatus.CODEC).build()
   );
   public static final Supplier<AttachmentType<CloverLotusStatus>> LOTUS_STATUS = ATTACHMENT_TYPES.register(
      "lotus_status", () -> AttachmentType.builder(() -> CloverLotusStatus.NONE).sync(CloverLotusStatus.CODEC).build()
   );
   public static final Supplier<AttachmentType<CloverMimosaStatus>> MIMOSA_STATUS = ATTACHMENT_TYPES.register(
      "mimosa_status", () -> AttachmentType.builder(() -> CloverMimosaStatus.NONE).sync(CloverMimosaStatus.CODEC).build()
   );
   public static final Supplier<AttachmentType<CloverRevchiStatus>> REVCHI_STATUS = ATTACHMENT_TYPES.register(
      "revchi_status", () -> AttachmentType.builder(() -> CloverRevchiStatus.NONE).sync(CloverRevchiStatus.CODEC).build()
   );
   public static final Supplier<AttachmentType<FighterStance>> FIGHTER_STANCE = ATTACHMENT_TYPES.register(
      "fighter_stance", () -> AttachmentType.builder(() -> FighterStance.IDLE).sync(FighterStance.CODEC).build()
   );
   public static final Supplier<AttachmentType<FighterPhase>> FIGHTER_PHASE = ATTACHMENT_TYPES.register(
      "fighter_phase", () -> AttachmentType.builder(() -> new FighterPhase("", 0, "", 0L, null)).sync(FighterPhase.SYNC).build()
   );
   public static final Supplier<AttachmentType<CloverUnrealSword.Stance>> TEST_SWORD_STANCE = ATTACHMENT_TYPES.register(
      "test_sword_stance", () -> AttachmentType.builder(() -> CloverUnrealSword.Stance.NORMAL).sync(CloverUnrealSword.Stance.CODEC).build()
   );
   public static final Supplier<AttachmentType<Long>> TEST_SWORD_BRAKE = ATTACHMENT_TYPES.register(
      "test_sword_brake", () -> AttachmentType.builder(() -> -1L).sync(ByteBufCodecs.VAR_LONG).build()
   );
   public static final Supplier<AttachmentType<CloverSwordGuard.State>> TEST_SWORD_GUARD = ATTACHMENT_TYPES.register(
      "test_sword_guard", () -> AttachmentType.builder(() -> CloverSwordGuard.State.NONE).sync(CloverSwordGuard.State.CODEC).build()
   );
   public static final Supplier<AttachmentType<PlayerStats>> PLAYER_STATS = ATTACHMENT_TYPES.register(
      "player_stats",
      () -> AttachmentType.builder(() -> PlayerStats.UNROLLED)
         .serialize(PlayerStats.CODEC)
         .copyOnDeath()
         .sync((holder, to) -> holder == to, PlayerStats.STREAM_CODEC)
         .build()
   );
   public static final Supplier<AttachmentType<Integer>> STAT_TUTORIAL = ATTACHMENT_TYPES.register(
      "stat_tutorial",
      () -> AttachmentType.builder(() -> 0)
         .serialize(Codec.INT.fieldOf("state"), state -> state != 0)
         .copyOnDeath()
         .sync((holder, to) -> holder == to, ByteBufCodecs.VAR_INT)
         .build()
   );
   public static final Supplier<AttachmentType<String>> STATUS_LABEL = ATTACHMENT_TYPES.register(
      "status_label",
      () -> AttachmentType.builder(() -> "").serialize(Codec.STRING.fieldOf("id"), id -> !id.isEmpty()).copyOnDeath().sync(ByteBufCodecs.STRING_UTF8).build()
   );
   public static final Supplier<AttachmentType<Long>> STAT_RESET_TICK = ATTACHMENT_TYPES.register(
      "stat_reset_tick", () -> AttachmentType.builder(() -> 0L).serialize(StatResetRules.LAST_RESET_CODEC, tick -> tick != 0L).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<Long>> STAT_COMBAT_UNTIL = ATTACHMENT_TYPES.register(
      "stat_combat_until", () -> AttachmentType.builder(() -> 0L).serialize(StatResetRules.LAST_RESET_CODEC, tick -> tick > 0L).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<StatResetRules.Window>> STAT_RESET_WINDOW = ATTACHMENT_TYPES.register(
      "stat_reset_window",
      () -> AttachmentType.builder(() -> StatResetRules.Window.NONE).sync((holder, to) -> holder == to, StatResetRules.Window.STREAM_CODEC).build()
   );
   public static final Supplier<AttachmentType<RaceRollProgress>> ROLL_STAGE = ATTACHMENT_TYPES.register(
      "roll_stage",
      () -> AttachmentType.builder(() -> RaceRollProgress.NONE).serialize(RaceRollProgress.CODEC, progress -> progress.stage() != -1).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<PlayerMana>> PLAYER_MANA = ATTACHMENT_TYPES.register(
      "player_mana",
      () -> AttachmentType.builder(() -> new PlayerMana()).serialize(PlayerMana.CODEC).sync((holder, to) -> holder == to, PlayerMana.STREAM_CODEC).build()
   );
   public static final Supplier<AttachmentType<MovePicks>> MOVE_PICKS = ATTACHMENT_TYPES.register(
      "move_picks",
      () -> AttachmentType.builder(() -> MovePicks.NONE)
         .serialize(MovePicks.CODEC)
         .copyOnDeath()
         .sync((holder, to) -> holder == to, MovePicks.STREAM_CODEC)
         .build()
   );
   public static final Supplier<AttachmentType<PageLocks>> PAGE_LOCKS = ATTACHMENT_TYPES.register(
      "page_locks", () -> AttachmentType.builder(() -> PageLocks.NONE).sync((holder, to) -> holder == to, PageLocks.STREAM_CODEC).build()
   );
   public static final Supplier<AttachmentType<PagePresentation.Clock>> PAGE_CLOCK = ATTACHMENT_TYPES.register(
      "page_clock",
      () -> AttachmentType.builder(() -> PagePresentation.Clock.NONE)
         .sync((holder, to) -> holder == to, ByteBufCodecs.fromCodec(PagePresentation.Clock.CODEC))
         .build()
   );
   public static final Supplier<AttachmentType<Map<String, PagePresentation.Clock>>> PAGE_BOOKMARKS = ATTACHMENT_TYPES.register(
      "page_bookmarks",
      () -> AttachmentType.builder(Map::of).serialize(Codec.unboundedMap(Codec.STRING, PagePresentation.Clock.CODEC).fieldOf("books")).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<UnlockMarks>> UNLOCK_MARKS = ATTACHMENT_TYPES.register(
      "unlock_marks", () -> AttachmentType.builder(() -> UnlockMarks.NONE).serialize(UnlockMarks.CODEC).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<LootLedger>> LOOT_LEDGER = ATTACHMENT_TYPES.register(
      "loot_ledger",
      () -> AttachmentType.builder(() -> LootLedger.NONE).serialize(LootLedger.CODEC, ledger -> !ledger.equals(LootLedger.NONE)).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<PlayerActivity>> PLAYER_ACTIVITY = ATTACHMENT_TYPES.register(
      "player_activity", () -> AttachmentType.builder(() -> new PlayerActivity()).build()
   );
   public static final Supplier<AttachmentType<EnemyProfile>> ENEMY_PROFILE = ATTACHMENT_TYPES.register(
      "enemy_profile", () -> AttachmentType.builder(() -> EnemyProfile.NONE).serialize(EnemyProfile.CODEC, EnemyProfile::isEnemy).build()
   );
   public static final Supplier<AttachmentType<MentorRewards>> MENTOR_REWARDS = ATTACHMENT_TYPES.register(
      "mentor_rewards",
      () -> AttachmentType.builder(() -> MentorRewards.EMPTY).serialize(MentorRewards.CODEC, ledger -> !ledger.ticks().isEmpty()).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<FightLedger>> FIGHT_LEDGER = ATTACHMENT_TYPES.register(
      "fight_ledger", () -> AttachmentType.builder(FightLedger::new).serialize(FightLedger.CODEC, FightLedger::hasReceipt).build()
   );
   public static final Supplier<AttachmentType<CloverAppearance>> PLAYER_APPEARANCE = ATTACHMENT_TYPES.register(
      "player_appearance", () -> AttachmentType.builder(() -> CloverAppearance.UNSET).serialize(CloverAppearance.ATTACHMENT_CODEC).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<PlayerSquad>> PLAYER_SQUAD = ATTACHMENT_TYPES.register(
      "squad",
      () -> AttachmentType.builder(() -> PlayerSquad.NONE)
         .serialize(PlayerSquad.CODEC, squad -> !squad.equals(PlayerSquad.NONE))
         .copyOnDeath()
         .sync(PlayerSquad.STREAM_CODEC)
         .build()
   );
   public static final Supplier<AttachmentType<CloverAppearances.RequestLimit>> APPEARANCE_LIMIT = ATTACHMENT_TYPES.register(
      "appearance_limit", () -> AttachmentType.builder(() -> new CloverAppearances.RequestLimit()).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_PLACED = ATTACHMENT_TYPES.register(
      "hage_placed", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("placed"), placed -> placed).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_RESPAWN_PENDING = ATTACHMENT_TYPES.register(
      "hage_respawn_pending", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("pending"), pending -> pending).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<Boolean>> CONTINENT_TERRAIN_V1 = ATTACHMENT_TYPES.register(
      "continent_terrain_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> SQUAD_HEADQUARTERS_V1 = ATTACHMENT_TYPES.register(
      "squad_headquarters_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> ROYAL_CAPITAL_V1 = ATTACHMENT_TYPES.register(
      "royal_capital_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> FIRST_DUNGEON_V1 = ATTACHMENT_TYPES.register(
      "first_dungeon_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> SAUSSY_VILLAGE_V1 = ATTACHMENT_TYPES.register(
      "saussy_village_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> CONTINENT_OVERHAUL_V1 = ATTACHMENT_TYPES.register(
      "continent_overhaul_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_EAST_BAKED = ATTACHMENT_TYPES.register(
      "hage_east_baked", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("baked"), baked -> baked).build()
   );
   public static final Supplier<AttachmentType<Boolean>> COPPERROOT_FLOOR_V1 = ATTACHMENT_TYPES.register(
      "copperroot_floor_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_FARMING_V1 = ATTACHMENT_TYPES.register(
      "hage_farming_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_KITCHEN_V1 = ATTACHMENT_TYPES.register(
      "hage_kitchen_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_CLOVER_TURNED = ATTACHMENT_TYPES.register(
      "hage_clover_turned", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_DEMON_SKULL_V1 = ATTACHMENT_TYPES.register(
      "hage_demon_skull_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_DEMON_SKULL_V2 = ATTACHMENT_TYPES.register(
      "hage_demon_skull_v2", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_DEMON_SKULL_V3 = ATTACHMENT_TYPES.register(
      "hage_demon_skull_v3", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_DEMON_SKULL_V4 = ATTACHMENT_TYPES.register(
      "hage_demon_skull_v4", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_TOWN_LAYOUT_V1 = ATTACHMENT_TYPES.register(
      "hage_town_layout_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_TOWN_FURNITURE_V1 = ATTACHMENT_TYPES.register(
      "hage_town_furniture_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_PRELUDE_SITES_V1 = ATTACHMENT_TYPES.register(
      "hage_prelude_sites_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_PRELUDE_FURNITURE_V1 = ATTACHMENT_TYPES.register(
      "hage_prelude_furniture_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_BUILDS_V1 = ATTACHMENT_TYPES.register(
      "hage_builds_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_BUILDS_FURNITURE_V1 = ATTACHMENT_TYPES.register(
      "hage_builds_furniture_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_ROUTE_BUILDS_V1 = ATTACHMENT_TYPES.register(
      "hage_route_builds_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_ROUTE_BUILDS_FURNITURE_V1 = ATTACHMENT_TYPES.register(
      "hage_route_builds_furniture_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_CAPITAL_BUILDS_V1 = ATTACHMENT_TYPES.register(
      "hage_capital_builds_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_CAPITAL_BUILDS_FURNITURE_V1 = ATTACHMENT_TYPES.register(
      "hage_capital_builds_furniture_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> SQUAD_BUILDS_V1 = ATTACHMENT_TYPES.register(
      "squad_builds_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> CAPITAL_TREES_V1 = ATTACHMENT_TYPES.register(
      "capital_trees_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_PATHS_V1 = ATTACHMENT_TYPES.register(
      "hage_paths_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_PATHS_FURNITURE_V1 = ATTACHMENT_TYPES.register(
      "hage_paths_furniture_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_YARD_PATH_V1 = ATTACHMENT_TYPES.register(
      "hage_yard_path_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_YARD_PATH_FURNITURE_V1 = ATTACHMENT_TYPES.register(
      "hage_yard_path_furniture_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_YARD_RACK_V1 = ATTACHMENT_TYPES.register(
      "hage_yard_rack_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_YARD_RACK_FURNITURE_V1 = ATTACHMENT_TYPES.register(
      "hage_yard_rack_furniture_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_EXPLORATION_SITES_V1 = ATTACHMENT_TYPES.register(
      "hage_exploration_sites_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_EXPLORATION_SITES_FURNITURE_V1 = ATTACHMENT_TYPES.register(
      "hage_exploration_sites_furniture_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_EXPLORATION_SITES_V2 = ATTACHMENT_TYPES.register(
      "hage_exploration_sites_v2", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_EXPLORATION_SITES_FURNITURE_V2 = ATTACHMENT_TYPES.register(
      "hage_exploration_sites_furniture_v2", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_DEMON_SKULL_UPGRADE_V1 = ATTACHMENT_TYPES.register(
      "hage_demon_skull_upgrade_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_DEMON_SKULL_UPGRADE_FURNITURE_V1 = ATTACHMENT_TYPES.register(
      "hage_demon_skull_upgrade_furniture_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_RPG_WAVE_V1 = ATTACHMENT_TYPES.register(
      "hage_rpg_wave_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_RPG_WAVE_FURNITURE_V1 = ATTACHMENT_TYPES.register(
      "hage_rpg_wave_furniture_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_CRYPT_STAIRS_V1 = ATTACHMENT_TYPES.register(
      "hage_crypt_stairs_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_CRYPT_STAIRS_FURNITURE_V1 = ATTACHMENT_TYPES.register(
      "hage_crypt_stairs_furniture_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_RPG_WAVE_TREES_V1 = ATTACHMENT_TYPES.register(
      "hage_rpg_wave_trees_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> HAGE_RPG_WAVE_TREES_FURNITURE_V1 = ATTACHMENT_TYPES.register(
      "hage_rpg_wave_trees_furniture_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<Boolean>> KIKKA_PASS_V1 = ATTACHMENT_TYPES.register(
      "kikka_pass_v1", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("done"), done -> done).build()
   );
   public static final Supplier<AttachmentType<CeremonyProgress>> HAGE_CEREMONY = ATTACHMENT_TYPES.register(
      "hage_ceremony", () -> AttachmentType.builder(() -> CeremonyProgress.NEW).serialize(CeremonyProgress.CODEC).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<CloverPlayerGrimoire>> BOUND_GRIMOIRES = ATTACHMENT_TYPES.register(
      "bound_grimoires",
      () -> AttachmentType.builder(() -> CloverPlayerGrimoire.NONE)
         .serialize(CloverPlayerGrimoire.CODEC)
         .copyOnDeath()
         .sync(CloverPlayerGrimoire.STREAM_CODEC)
         .build()
   );
   public static final Supplier<AttachmentType<Boolean>> DODGE_HINT_SEEN = ATTACHMENT_TYPES.register(
      "dodge_hint_seen",
      () -> AttachmentType.builder(() -> false)
         .serialize(Codec.BOOL.fieldOf("seen"), seen -> seen)
         .copyOnDeath()
         .sync((holder, recipient) -> holder == recipient, ByteBufCodecs.BOOL)
         .build()
   );
   public static final Supplier<AttachmentType<RerollState>> REROLLS = ATTACHMENT_TYPES.register(
      "rerolls",
      () -> AttachmentType.builder(() -> RerollState.NONE)
         .serialize(RerollState.CODEC)
         .copyOnDeath()
         .sync((holder, player) -> holder == player, RerollState.STREAM_CODEC)
         .build()
   );
   public static final Supplier<AttachmentType<CeremonyProgress>> HAGE_CEREMONY_AWARD = ATTACHMENT_TYPES.register(
      "hage_ceremony_award", () -> AttachmentType.builder(() -> CeremonyProgress.NEW).serialize(CeremonyProgress.CODEC).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<FarmBasket>> FARM_BASKET = ATTACHMENT_TYPES.register(
      "farm_basket", () -> AttachmentType.builder(() -> FarmBasket.EMPTY).serialize(FarmBasket.CODEC).copyOnDeath().build()
   );
   public static final Supplier<AttachmentType<FarmVisit>> FARM_VISIT = ATTACHMENT_TYPES.register(
      "farm_visit", () -> AttachmentType.builder(FarmVisit::new).build()
   );
   public static final Supplier<AttachmentType<FoodWheelRules.Meal>> FOOD_MEAL = ATTACHMENT_TYPES.register(
      "food_meal", () -> AttachmentType.builder(() -> new FoodWheelRules.Meal(0, 0)).serialize(FoodWheelRules.Meal.CODEC).build()
   );

   private CloverAttachments() {
   }

   public static void onPlayerClone(Clone event) {
      Player var3 = event.getOriginal();
      if (var3 instanceof Player) {
         var3 = event.getEntity();
         if (var3 instanceof Player) {
            return;
         }
      }
   }
}
