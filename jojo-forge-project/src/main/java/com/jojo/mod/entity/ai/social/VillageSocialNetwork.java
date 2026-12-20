package com.jojo.mod.entity.ai.social;

import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.lore.NarrativeArchetype;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

/**
 * Persistent per-level social network linking Habitantes in the same village_id via canonical
 * narrative bonds and tracking domino-effect reactions (help, hurt/provocation, death).
 */
@EventBusSubscriber(modid = "jojo", bus = Bus.FORGE)
public final class VillageSocialNetwork extends SavedData {
   private static final String DATA_NAME = "jojo_village_social_network";
   private static final long HURT_MEMORY_TICKS = 24000L;

   public enum BondType {
      VIEJA_RIVALIDAD,
      CUIDADO_PROTECTOR,
      DEUDA_PENDIENTE,
      FAVOR_SILENCIOSO,
      AMISTAD_CERCANA;

      public static BondType byName(@Nullable String raw) {
         if (raw == null || raw.isBlank()) {
            return AMISTAD_CERCANA;
         }
         String norm = raw.trim().toUpperCase(Locale.ROOT);
         for (BondType t : values()) {
            if (t.name().equals(norm)) {
               return t;
            }
         }
         return AMISTAD_CERCANA;
      }

      public boolean isCloseFriendlyBond() {
         return this == AMISTAD_CERCANA || this == CUIDADO_PROTECTOR || this == FAVOR_SILENCIOSO;
      }
   }

   public record VillageBond(
      String villageId,
      UUID npcA,
      String nameA,
      NarrativeArchetype archA,
      UUID npcB,
      String nameB,
      NarrativeArchetype archB,
      BondType type
   ) {
      public boolean involves(UUID uuid) {
         return this.npcA.equals(uuid) || this.npcB.equals(uuid);
      }

      @Nullable
      public UUID partnerOf(UUID uuid) {
         if (this.npcA.equals(uuid)) {
            return this.npcB;
         }
         if (this.npcB.equals(uuid)) {
            return this.npcA;
         }
         return null;
      }

      public String partnerNameOf(UUID uuid) {
         if (this.npcA.equals(uuid)) {
            return this.nameB;
         }
         if (this.npcB.equals(uuid)) {
            return this.nameA;
         }
         return "";
      }

      @Nullable
      public NarrativeArchetype partnerArchOf(UUID uuid) {
         if (this.npcA.equals(uuid)) {
            return this.archB;
         }
         if (this.npcB.equals(uuid)) {
            return this.archA;
         }
         return null;
      }
   }

   public record PlaceholderNames(
      String relName,
      String rival,
      String protegido,
      String acreedor,
      String incomprendido,
      String amigo
   ) {
   }

   public enum DominoKind {
      DEATH_BY_PLAYER,
      DEATH_EXTERNAL,
      DEATH_RIVAL,
      HURT_OR_PROVOKED,
      HELPED_HIGH_REP
   }

   public record DominoReaction(
      DominoKind kind,
      String subjectName,
      UUID subjectUuid,
      String villageId
   ) {
   }

   private record HurtRecord(String villageId, UUID victimUuid, String victimName, UUID playerUuid, long expiresTick) {
   }

   private record HelpedRecord(String villageId, UUID subjectUuid, String subjectName, UUID playerUuid, long recordedTick) {
   }

   private record DeathRecord(String villageId, UUID deceasedUuid, String deceasedName, @Nullable UUID killerPlayerUuid, long diedTick) {
   }

   private final List<VillageBond> bonds = new ArrayList<>();
   private final Map<String, HurtRecord> hurtRecords = new HashMap<>();
   private final Map<String, HelpedRecord> helpedRecords = new HashMap<>();
   private final Map<UUID, DeathRecord> deathRecords = new HashMap<>();
   private final Set<String> shownGoodDomino = new HashSet<>();

   public static VillageSocialNetwork get(ServerLevel level) {
      return level.getDataStorage().computeIfAbsent(VillageSocialNetwork::load, VillageSocialNetwork::new, DATA_NAME);
   }

   public VillageSocialNetwork() {
   }

   private static VillageSocialNetwork load(CompoundTag tag) {
      VillageSocialNetwork net = new VillageSocialNetwork();

      ListTag bondsTag = tag.getList("Bonds", Tag.TAG_COMPOUND);
      for (int i = 0; i < bondsTag.size(); i++) {
         CompoundTag b = bondsTag.getCompound(i);
         try {
            net.bonds.add(new VillageBond(
               b.getString("VillageId"),
               b.getUUID("NpcA"),
               b.getString("NameA"),
               NarrativeArchetype.byName(b.getString("ArchA")),
               b.getUUID("NpcB"),
               b.getString("NameB"),
               NarrativeArchetype.byName(b.getString("ArchB")),
               BondType.byName(b.getString("Type"))
            ));
         } catch (Exception ignored) {
         }
      }

      ListTag hurtTag = tag.getList("HurtRecords", Tag.TAG_COMPOUND);
      for (int i = 0; i < hurtTag.size(); i++) {
         CompoundTag h = hurtTag.getCompound(i);
         try {
            HurtRecord rec = new HurtRecord(
               h.getString("VillageId"),
               h.getUUID("VictimUuid"),
               h.getString("VictimName"),
               h.getUUID("PlayerUuid"),
               h.getLong("ExpiresTick")
            );
            net.hurtRecords.put(hurtKey(rec.victimUuid(), rec.playerUuid()), rec);
         } catch (Exception ignored) {
         }
      }

      ListTag helpTag = tag.getList("HelpedRecords", Tag.TAG_COMPOUND);
      for (int i = 0; i < helpTag.size(); i++) {
         CompoundTag h = helpTag.getCompound(i);
         try {
            HelpedRecord rec = new HelpedRecord(
               h.getString("VillageId"),
               h.getUUID("SubjectUuid"),
               h.getString("SubjectName"),
               h.getUUID("PlayerUuid"),
               h.getLong("RecordedTick")
            );
            net.helpedRecords.put(helpKey(rec.subjectUuid(), rec.playerUuid()), rec);
         } catch (Exception ignored) {
         }
      }

      ListTag deathTag = tag.getList("DeathRecords", Tag.TAG_COMPOUND);
      for (int i = 0; i < deathTag.size(); i++) {
         CompoundTag d = deathTag.getCompound(i);
         try {
            UUID killer = d.hasUUID("KillerUuid") ? d.getUUID("KillerUuid") : null;
            DeathRecord rec = new DeathRecord(
               d.getString("VillageId"),
               d.getUUID("DeceasedUuid"),
               d.getString("DeceasedName"),
               killer,
               d.getLong("DiedTick")
            );
            net.deathRecords.put(rec.deceasedUuid(), rec);
         } catch (Exception ignored) {
         }
      }

      ListTag shownTag = tag.getList("ShownGoodDomino", Tag.TAG_STRING);
      for (int i = 0; i < shownTag.size(); i++) {
         net.shownGoodDomino.add(shownTag.getString(i));
      }

      return net;
   }

   @Override
   public CompoundTag save(CompoundTag tag) {
      ListTag bondsTag = new ListTag();
      for (VillageBond b : this.bonds) {
         CompoundTag bt = new CompoundTag();
         bt.putString("VillageId", b.villageId());
         bt.putUUID("NpcA", b.npcA());
         bt.putString("NameA", b.nameA());
         bt.putString("ArchA", b.archA().name());
         bt.putUUID("NpcB", b.npcB());
         bt.putString("NameB", b.nameB());
         bt.putString("ArchB", b.archB().name());
         bt.putString("Type", b.type().name());
         bondsTag.add(bt);
      }
      tag.put("Bonds", bondsTag);

      ListTag hurtTag = new ListTag();
      for (HurtRecord h : this.hurtRecords.values()) {
         CompoundTag ht = new CompoundTag();
         ht.putString("VillageId", h.villageId());
         ht.putUUID("VictimUuid", h.victimUuid());
         ht.putString("VictimName", h.victimName());
         ht.putUUID("PlayerUuid", h.playerUuid());
         ht.putLong("ExpiresTick", h.expiresTick());
         hurtTag.add(ht);
      }
      tag.put("HurtRecords", hurtTag);

      ListTag helpTag = new ListTag();
      for (HelpedRecord h : this.helpedRecords.values()) {
         CompoundTag ht = new CompoundTag();
         ht.putString("VillageId", h.villageId());
         ht.putUUID("SubjectUuid", h.subjectUuid());
         ht.putString("SubjectName", h.subjectName());
         ht.putUUID("PlayerUuid", h.playerUuid());
         ht.putLong("RecordedTick", h.recordedTick());
         helpTag.add(ht);
      }
      tag.put("HelpedRecords", helpTag);

      ListTag deathTag = new ListTag();
      for (DeathRecord d : this.deathRecords.values()) {
         CompoundTag dt = new CompoundTag();
         dt.putString("VillageId", d.villageId());
         dt.putUUID("DeceasedUuid", d.deceasedUuid());
         dt.putString("DeceasedName", d.deceasedName());
         if (d.killerPlayerUuid() != null) {
            dt.putUUID("KillerUuid", d.killerPlayerUuid());
         }
         dt.putLong("DiedTick", d.diedTick());
         deathTag.add(dt);
      }
      tag.put("DeathRecords", deathTag);

      ListTag shownTag = new ListTag();
      for (String key : this.shownGoodDomino) {
         shownTag.add(StringTag.valueOf(key));
      }
      tag.put("ShownGoodDomino", shownTag);

      return tag;
   }

   private static String hurtKey(UUID victimUuid, UUID playerUuid) {
      return victimUuid + "|" + playerUuid;
   }

   private static String helpKey(UUID subjectUuid, UUID playerUuid) {
      return subjectUuid + "|" + playerUuid;
   }

   private static String shownKey(UUID speakerUuid, UUID playerUuid, UUID subjectUuid) {
      return speakerUuid + "|" + playerUuid + "|" + subjectUuid;
   }

   /**
    * Lazily forms canonical and friendship bonds among alive Habitantes in the same village_id.
    */
   public void ensureBondsForVillage(ServerLevel level, HabitantEntity anchor) {
      if (level == null || anchor == null || anchor.isSecretEnemy()) {
         return;
      }
      String villageId = anchor.getVillageId();
      AABB box = anchor.getBoundingBox().inflate(96.0);
      List<HabitantEntity> villagers = level.getEntitiesOfClass(
         HabitantEntity.class,
         box,
         h -> h != null && h.isAlive() && !h.isSecretEnemy() && villageId.equals(h.getVillageId())
      );
      if (villagers.size() < 2) {
         return;
      }

      boolean changed = false;
      // Refresh stored display names in existing bonds for live entities
      Map<UUID, HabitantEntity> byUuid = new HashMap<>();
      for (HabitantEntity h : villagers) {
         byUuid.put(h.getUUID(), h);
      }
      for (int i = 0; i < this.bonds.size(); i++) {
         VillageBond b = this.bonds.get(i);
         if (!villageId.equals(b.villageId())) {
            continue;
         }
         HabitantEntity a = byUuid.get(b.npcA());
         HabitantEntity c = byUuid.get(b.npcB());
         String na = a != null ? a.getPersonalName() : b.nameA();
         String nc = c != null ? c.getPersonalName() : b.nameB();
         NarrativeArchetype aa = a != null ? a.getNarrativeArchetype() : b.archA();
         NarrativeArchetype ac = c != null ? c.getNarrativeArchetype() : b.archB();
         if (!na.equals(b.nameA()) || !nc.equals(b.nameB()) || aa != b.archA() || ac != b.archB()) {
            this.bonds.set(i, new VillageBond(villageId, b.npcA(), na, aa, b.npcB(), nc, ac, b.type()));
            changed = true;
         }
      }

      changed |= tryFormCanonicalBond(villageId, villagers, NarrativeArchetype.GOBERNANTE, NarrativeArchetype.REBELDE, BondType.VIEJA_RIVALIDAD);
      changed |= tryFormCanonicalBond(villageId, villagers, NarrativeArchetype.CUIDADOR, NarrativeArchetype.HEROE, BondType.CUIDADO_PROTECTOR);
      changed |= tryFormCanonicalBond(villageId, villagers, NarrativeArchetype.BUFON, NarrativeArchetype.CREADOR, BondType.DEUDA_PENDIENTE);
      changed |= tryFormCanonicalBond(villageId, villagers, NarrativeArchetype.INOCENTE, NarrativeArchetype.MAGO, BondType.FAVOR_SILENCIOSO);

      // Pair remaining villagers that do not yet have any bond in this village with AMISTAD_CERCANA
      List<HabitantEntity> unbonded = new ArrayList<>();
      for (HabitantEntity h : villagers) {
         if (!hasAnyBond(villageId, h.getUUID())) {
            unbonded.add(h);
         }
      }
      for (int i = 0; i + 1 < unbonded.size(); i += 2) {
         HabitantEntity a = unbonded.get(i);
         HabitantEntity b = unbonded.get(i + 1);
         if (!hasBondBetween(a.getUUID(), b.getUUID())) {
            this.bonds.add(new VillageBond(
               villageId,
               a.getUUID(), a.getPersonalName(), a.getNarrativeArchetype(),
               b.getUUID(), b.getPersonalName(), b.getNarrativeArchetype(),
               BondType.AMISTAD_CERCANA
            ));
            changed = true;
         }
      }
      // If odd villager left unbonded, link to the first villager that isn't itself
      if (unbonded.size() % 2 == 1) {
         HabitantEntity lone = unbonded.get(unbonded.size() - 1);
         for (HabitantEntity candidate : villagers) {
            if (!candidate.getUUID().equals(lone.getUUID()) && !hasBondBetween(lone.getUUID(), candidate.getUUID())) {
               this.bonds.add(new VillageBond(
                  villageId,
                  lone.getUUID(), lone.getPersonalName(), lone.getNarrativeArchetype(),
                  candidate.getUUID(), candidate.getPersonalName(), candidate.getNarrativeArchetype(),
                  BondType.AMISTAD_CERCANA
               ));
               changed = true;
               break;
            }
         }
      }

      if (changed) {
         this.setDirty();
      }
   }

   private boolean tryFormCanonicalBond(
      String villageId,
      List<HabitantEntity> villagers,
      NarrativeArchetype archA,
      NarrativeArchetype archB,
      BondType type
   ) {
      for (VillageBond existing : this.bonds) {
         if (villageId.equals(existing.villageId()) && existing.type() == type) {
            return false;
         }
      }
      HabitantEntity first = null;
      HabitantEntity second = null;
      for (HabitantEntity h : villagers) {
         if (first == null && h.getNarrativeArchetype() == archA) {
            first = h;
         } else if (second == null && h.getNarrativeArchetype() == archB) {
            second = h;
         }
      }
      if (first != null && second != null && !first.getUUID().equals(second.getUUID())) {
         this.bonds.add(new VillageBond(
            villageId,
            first.getUUID(), first.getPersonalName(), first.getNarrativeArchetype(),
            second.getUUID(), second.getPersonalName(), second.getNarrativeArchetype(),
            type
         ));
         return true;
      }
      return false;
   }

   private boolean hasAnyBond(String villageId, UUID npcUuid) {
      for (VillageBond b : this.bonds) {
         if (villageId.equals(b.villageId()) && b.involves(npcUuid)) {
            return true;
         }
      }
      return false;
   }

   private boolean hasBondBetween(UUID a, UUID b) {
      return findBondBetween(a, b) != null;
   }

   @Nullable
   public VillageBond findBondBetween(UUID a, UUID b) {
      for (VillageBond bond : this.bonds) {
         if ((bond.npcA().equals(a) && bond.npcB().equals(b))
            || (bond.npcA().equals(b) && bond.npcB().equals(a))) {
            return bond;
         }
      }
      return null;
   }

   public List<VillageBond> bondsFor(String villageId, UUID npcUuid) {
      List<VillageBond> result = new ArrayList<>();
      for (VillageBond b : this.bonds) {
         if (villageId.equals(b.villageId()) && b.involves(npcUuid)) {
            result.add(b);
         }
      }
      return result;
   }

   public PlaceholderNames resolvePlaceholders(ServerLevel level, HabitantEntity speaker, @Nullable ServerPlayer player) {
      this.ensureBondsForVillage(level, speaker);
      String villageId = speaker.getVillageId();
      UUID selfId = speaker.getUUID();
      List<VillageBond> myBonds = bondsFor(villageId, selfId);

      String rival = "";
      String protegido = "";
      String acreedor = "";
      String incomprendido = "";
      String amigo = "";
      String relName = "";

      for (VillageBond b : myBonds) {
         String partner = b.partnerNameOf(selfId);
         if (partner.isEmpty()) {
            continue;
         }
         if (relName.isEmpty()) {
            relName = partner;
         }
         switch (b.type()) {
            case VIEJA_RIVALIDAD -> {
               if (rival.isEmpty()) rival = partner;
            }
            case CUIDADO_PROTECTOR -> {
               if (protegido.isEmpty()) protegido = partner;
               if (amigo.isEmpty()) amigo = partner;
            }
            case DEUDA_PENDIENTE -> {
               if (acreedor.isEmpty()) acreedor = partner;
            }
            case FAVOR_SILENCIOSO -> {
               if (incomprendido.isEmpty()) incomprendido = partner;
               if (amigo.isEmpty()) amigo = partner;
            }
            case AMISTAD_CERCANA -> {
               if (amigo.isEmpty()) amigo = partner;
            }
         }
      }

      if (player != null) {
         DominoReaction reaction = findActiveDominoReaction(level, speaker, player);
         if (reaction != null && !reaction.subjectName().isEmpty()) {
            if (reaction.kind() == DominoKind.DEATH_RIVAL) {
               rival = reaction.subjectName();
            } else {
               amigo = reaction.subjectName();
            }
         }
      }

      // Fallback to any real fellow villager in the same village_id so variables never stay raw
      if (relName.isEmpty() || amigo.isEmpty() || rival.isEmpty() || protegido.isEmpty() || acreedor.isEmpty() || incomprendido.isEmpty()) {
         List<HabitantEntity> nearby = level.getEntitiesOfClass(
            HabitantEntity.class,
            speaker.getBoundingBox().inflate(96.0),
            h -> h != null && h.isAlive() && !h.isSecretEnemy() && !h.getUUID().equals(selfId) && villageId.equals(h.getVillageId())
         );
         String fallbackNeighbor = nearby.isEmpty() ? "un vecino" : nearby.get(0).getPersonalName();
         if (relName.isEmpty()) relName = fallbackNeighbor;
         if (amigo.isEmpty()) amigo = relName;
         if (rival.isEmpty()) rival = relName;
         if (protegido.isEmpty()) protegido = relName;
         if (acreedor.isEmpty()) acreedor = relName;
         if (incomprendido.isEmpty()) incomprendido = relName;
      }

      return new PlaceholderNames(relName, rival, protegido, acreedor, incomprendido, amigo);
   }

   public void recordPlayerHelpedOrTrusted(ServerLevel level, HabitantEntity subject, ServerPlayer player) {
      if (level == null || subject == null || player == null || subject.isSecretEnemy()) {
         return;
      }
      this.ensureBondsForVillage(level, subject);
      String key = helpKey(subject.getUUID(), player.getUUID());
      this.helpedRecords.put(key, new HelpedRecord(
         subject.getVillageId(),
         subject.getUUID(),
         subject.getPersonalName(),
         player.getUUID(),
         level.getGameTime()
      ));
      this.hurtRecords.remove(hurtKey(subject.getUUID(), player.getUUID()));
      this.setDirty();
   }

   public void recordPlayerHurtOrProvoked(ServerLevel level, HabitantEntity victim, ServerPlayer player) {
      if (level == null || victim == null || player == null || victim.isSecretEnemy()) {
         return;
      }
      this.ensureBondsForVillage(level, victim);
      long expires = level.getGameTime() + HURT_MEMORY_TICKS;
      this.hurtRecords.put(
         hurtKey(victim.getUUID(), player.getUUID()),
         new HurtRecord(victim.getVillageId(), victim.getUUID(), victim.getPersonalName(), player.getUUID(), expires)
      );
      this.setDirty();
   }

   public void recordNpcDeath(ServerLevel level, HabitantEntity deceased, @Nullable UUID killerPlayerUuid) {
      if (level == null || deceased == null || deceased.isSecretEnemy()) {
         return;
      }
      this.ensureBondsForVillage(level, deceased);
      this.deathRecords.put(
         deceased.getUUID(),
         new DeathRecord(
            deceased.getVillageId(),
            deceased.getUUID(),
            deceased.getPersonalName(),
            killerPlayerUuid,
            level.getGameTime()
         )
      );
      this.setDirty();
   }

   public void markGoodDominoShown(UUID speakerUuid, UUID playerUuid, UUID subjectUuid) {
      if (this.shownGoodDomino.add(shownKey(speakerUuid, playerUuid, subjectUuid))) {
         this.setDirty();
      }
   }

   @Nullable
   public DominoReaction findActiveDominoReaction(ServerLevel level, HabitantEntity speaker, ServerPlayer player) {
      if (level == null || speaker == null || player == null || speaker.isSecretEnemy()) {
         return null;
      }
      this.ensureBondsForVillage(level, speaker);
      String villageId = speaker.getVillageId();
      UUID speakerId = speaker.getUUID();
      UUID playerId = player.getUUID();
      long now = level.getGameTime();
      List<VillageBond> myBonds = bondsFor(villageId, speakerId);
      if (myBonds.isEmpty()) {
         return null;
      }

      // Priority 1: Death of a bonded villager (4C)
      for (VillageBond b : myBonds) {
         UUID partnerId = b.partnerOf(speakerId);
         if (partnerId == null) {
            continue;
         }
         DeathRecord death = this.deathRecords.get(partnerId);
         if (death == null || !villageId.equals(death.villageId())) {
            continue;
         }
         if (b.type() == BondType.VIEJA_RIVALIDAD) {
            return new DominoReaction(DominoKind.DEATH_RIVAL, death.deceasedName(), partnerId, villageId);
         }
         if (b.type().isCloseFriendlyBond()) {
            if (playerId.equals(death.killerPlayerUuid())) {
               return new DominoReaction(DominoKind.DEATH_BY_PLAYER, death.deceasedName(), partnerId, villageId);
            }
            return new DominoReaction(DominoKind.DEATH_EXTERNAL, death.deceasedName(), partnerId, villageId);
         }
      }

      // Priority 2: Player hurt or severely provoked a bonded villager (4B)
      for (VillageBond b : myBonds) {
         UUID partnerId = b.partnerOf(speakerId);
         if (partnerId == null) {
            continue;
         }
         HurtRecord hurt = this.hurtRecords.get(hurtKey(partnerId, playerId));
         if (hurt != null && hurt.expiresTick() > now && villageId.equals(hurt.villageId())) {
            return new DominoReaction(DominoKind.HURT_OR_PROVOKED, hurt.victimName(), partnerId, villageId);
         }
      }

      // Priority 3: Player helped or gained high reputation with a bonded villager (4A)
      for (VillageBond b : myBonds) {
         UUID partnerId = b.partnerOf(speakerId);
         if (partnerId == null) {
            continue;
         }
         HelpedRecord help = this.helpedRecords.get(helpKey(partnerId, playerId));
         if (help != null
            && villageId.equals(help.villageId())
            && !this.shownGoodDomino.contains(shownKey(speakerId, playerId, partnerId))) {
            return new DominoReaction(DominoKind.HELPED_HIGH_REP, help.subjectName(), partnerId, villageId);
         }
      }

      return null;
   }

   @SubscribeEvent
   public static void onLivingHurt(LivingHurtEvent event) {
      if (event.getEntity().level().isClientSide()) {
         return;
      }
      if (event.getEntity() instanceof HabitantEntity victim
         && !victim.isSecretEnemy()
         && victim.level() instanceof ServerLevel sl) {
         Entity attacker = event.getSource().getEntity();
         if (attacker instanceof ServerPlayer player) {
            get(sl).recordPlayerHurtOrProvoked(sl, victim, player);
         }
      }
   }

   @SubscribeEvent
   public static void onLivingDeath(LivingDeathEvent event) {
      if (event.getEntity().level().isClientSide()) {
         return;
      }
      if (event.getEntity() instanceof HabitantEntity deceased
         && !deceased.isSecretEnemy()
         && deceased.level() instanceof ServerLevel sl) {
         UUID killerId = null;
         Entity attacker = event.getSource().getEntity();
         if (attacker instanceof ServerPlayer player) {
            killerId = player.getUUID();
         } else if (deceased.getLastHurtByMob() instanceof ServerPlayer lastPlayer) {
            killerId = lastPlayer.getUUID();
         }
         get(sl).recordNpcDeath(sl, deceased, killerId);
      }
   }
}
