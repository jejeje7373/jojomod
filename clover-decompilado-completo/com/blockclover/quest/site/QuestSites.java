package com.blockclover.quest.site;

import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterClaim;
import com.blockclover.combat.FighterEvents;
import com.blockclover.encounter.FightGroups;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.stats.XpAwards;
import com.blockclover.worldgen.HageWorld;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredRegister.Entities;
import org.jspecify.annotations.Nullable;

public final class QuestSites {
   private static final int TICKS = 10;
   private static final Entities TYPES = DeferredRegister.createEntities("blockclover");
   public static final Map<DrillProp.Kind, DeferredHolder<EntityType<?>, EntityType<DrillProp>>> PROPS = new EnumMap<>(DrillProp.Kind.class);

   private QuestSites() {
   }

   public static void register(IEventBus modBus) {
      TYPES.register(modBus);
      Errands.register(modBus);
      RoadFieldwork.register();
      HageFieldEncounters.register();
      SparDeaths.register();
      PreludePickups.register();
      DynamicEncounterDirector.register();
      NeoForge.EVENT_BUS.addListener(RoadEncounters::defendSeller);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Encounters::wounded);
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, e -> {
         if (e.getEntity() instanceof Mob mob && mob.level() instanceof ServerLevel level) {
            FighterClaim claim = Combat.claimOf(mob);
            UUID killer = resolveKillCredit(level, mob, claim.owner(), Combat.creditOf(e.getSource().getEntity()));
            if (Encounters.withholdKillXp(level, mob, killer)) {
               XpAwards.setEnemy(mob, 0, "");
            }
         }
      });
      FighterEvents.onDefeated((level, fighter, owner, killer, kit) -> {
         RoadEncounters.defeated(level, fighter, owner);
         if (Combat.claimOf(fighter).spar()) {
            Encounters.defeated(level, fighter, owner, killer);
         }

         Spars.won(level, fighter, owner, killer);
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, event -> {
         if (event.getEntity() instanceof Mob mob && mob.level() instanceof ServerLevel level) {
            FighterClaim claim = Combat.claimOf(mob);
            if (claim.present() && !claim.over()) {
               UUID killer = resolveKillCredit(level, mob, claim.owner(), Combat.creditOf(event.getSource().getEntity()));
               Encounters.defeated(level, mob, claim.owner(), killer);
            }
         }
      });
      FighterEvents.onSparLost((player, fighter, kit) -> Spars.lost(player, fighter));
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player) {
            tick(player);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player) {
            RoadEncounters.clear(player, true);
            clear(player, false);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player) {
            clear(player, false);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player) {
            clear(player, true);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> PartyEncounterSites.tickOrphans(e.getServer()));
      NeoForge.EVENT_BUS.addListener(e -> {
         PartyEncounterSites.stop();
         Drills.stop();
         RoadEncounters.stop();
         Encounters.stop();
         Spars.stop();
         SparDeaths.stop();
         RoadFieldwork.stop();
         HolloPouch.stop();
         PreludePickups.stop();
         HageFieldEncounters.stop();
         DynamicEncounterDirector.stop();
      });
   }

   private static void tick(ServerPlayer player) {
      Drills.tickCarry(player);
      HageFieldEncounters.tickActive(player);
      if ((player.tickCount + player.getId()) % 10 == 0 && player.level().dimension() == HageWorld.LEVEL && player.isAlive() && !player.isSpectator()) {
         QuestState state = QuestService.state(player);
         boolean story = state != null && state.started;
         Drills.tickYard(player, story);
         if (story) {
            Drills.tick(player);
            RoadEncounters.tick(player);
            Encounters.tick(player);
            Spars.tick(player);
            RoadFieldwork.tick(player);
            HolloPouch.tick(player);
            PreludePickups.tick(player);
            HageFieldEncounters.poll(player);
            DynamicEncounterDirector.tickPlayer(player);
         }
      }
   }

   private static void clear(ServerPlayer player, boolean forget) {
      Drills.clear(player, forget);
      RoadEncounters.clear(player, false);
      Encounters.clear(player, forget);
      Spars.depart(player);
      RoadFieldwork.clear(player);
      HolloPouch.clear(player);
      PreludePickups.clear(player);
      HageFieldEncounters.clear(player, forget);
      DynamicEncounterDirector.clear(player, forget);
   }

   @Nullable
   private static UUID resolveKillCredit(ServerLevel level, Mob mob, @Nullable UUID owner, @Nullable UUID killer) {
      return killer == null && owner != null && level.dimension() == HageWorld.LEVEL
         ? FightGroups.participants(mob).stream().<UUID>map(Entity::getUUID).findFirst().orElse(null)
         : killer;
   }

   @Nullable
   public static String event(ServerPlayer player) {
      QuestState state = QuestService.state(player);
      QuestData data = QuestLoader.data();
      return state != null && data != null && state.started
         ? QuestRules.activeQuests(data, state).stream().filter(q -> q.kind.equals("event")).map(q -> q.id).findFirst().orElse(null)
         : null;
   }

   public static boolean fighting(ServerPlayer player, String npc) {
      return Encounters.standsIn(player.getUUID(), npc) || Spars.standsIn(player.getUUID(), npc) || HageFieldEncounters.standsIn(player.getUUID(), npc);
   }

   static {
      for (DrillProp.Kind kind : DrillProp.Kind.values()) {
         PROPS.put(
            kind,
            TYPES.registerEntityType(
               kind.id,
               DrillProp::new,
               MobCategory.MISC,
               builder -> builder.sized(kind.width, kind.height).clientTrackingRange(6).noSave().noSummon().noLootTable()
            )
         );
      }
   }
}
