package com.blockclover.npc;

import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredRegister.Entities;
import org.jspecify.annotations.Nullable;

public final class CloverNpcs {
   private static final Entities TYPES = DeferredRegister.createEntities("blockclover");
   public static final DeferredHolder<EntityType<?>, EntityType<CloverPerson>> PERSON = TYPES.registerEntityType(
      "person", CloverPerson::new, MobCategory.MISC, builder -> builder.sized(0.6F, 1.8F).eyeHeight(1.62F).clientTrackingRange(10).noLootTable()
   );
   public static final DeferredHolder<EntityType<?>, EntityType<CloverBeast>> BOAR = beast("boar");
   public static final DeferredHolder<EntityType<?>, EntityType<CloverBeast>> WOLF = beast("wolf");
   public static final DeferredHolder<EntityType<?>, EntityType<CloverBeast>> DEER = beast("white_tailed_deer");
   public static final DeferredHolder<EntityType<?>, EntityType<CloverBeast>> BOBCAT = beast("bobcat");
   public static final DeferredHolder<EntityType<?>, EntityType<CloverBeast>> RIDGE_HOUND = beast("ridge_hound");
   public static final DeferredHolder<EntityType<?>, EntityType<CloverBeast>> MANA_MOTH = beast("mana_moth");
   public static final DeferredHolder<EntityType<?>, EntityType<CloverBeast>> INKBOUND_SCRIBE = beast("inkbound_scribe");
   public static final DeferredHolder<EntityType<?>, EntityType<CloverBeast>> RUNE_HUSK = beast("rune_husk");
   public static final DeferredHolder<EntityType<?>, EntityType<CloverBeast>> CHAIN_WARDEN = beast("chain_warden");
   public static final DeferredHolder<EntityType<?>, EntityType<CloverBeast>> KILN_GOLEM = beast("kiln_golem");
   public static final DeferredHolder<EntityType<?>, EntityType<CloverBeast>> CINDER_MOTH = beast("cinder_moth");
   public static final DeferredHolder<EntityType<?>, EntityType<CloverBeast>> KILN_MOTHER = beast("kiln_mother");
   public static final DeferredHolder<EntityType<?>, EntityType<CloverBeast>> TOLL_SENTINEL = beast("toll_sentinel");
   public static final DeferredHolder<EntityType<?>, EntityType<CloverBeast>> ECHO_BAT = beast("echo_bat");
   public static final DeferredHolder<EntityType<?>, EntityType<CloverBeast>> BELL_COLOSSUS = beast("bell_colossus");

   private CloverNpcs() {
   }

   private static DeferredHolder<EntityType<?>, EntityType<CloverBeast>> beast(String id) {
      CreatureData data = CreatureData.get(id);
      return TYPES.registerEntityType(
         id, CloverBeast::new, MobCategory.MISC, builder -> builder.sized(data.width(), data.height()).clientTrackingRange(10).noLootTable()
      );
   }

   public static void register(IEventBus modBus) {
      TYPES.register(modBus);
      modBus.addListener(CloverNpcs::attributes);
      NeoForge.EVENT_BUS.addListener(NpcCommands::register);
   }

   public static void payloads(PayloadRegistrar registrar) {
   }

   private static void attributes(EntityAttributeCreationEvent event) {
      event.put((EntityType)PERSON.get(), CloverPerson.attributes().build());
      event.put((EntityType)BOAR.get(), CloverBeast.attributes().build());
      event.put((EntityType)WOLF.get(), CloverBeast.attributes().build());
      event.put((EntityType)DEER.get(), CloverBeast.attributes().build());
      event.put((EntityType)BOBCAT.get(), CloverBeast.attributes().build());
      event.put((EntityType)RIDGE_HOUND.get(), CloverBeast.attributes().build());
      event.put((EntityType)MANA_MOTH.get(), CloverBeast.attributes().build());
      event.put((EntityType)INKBOUND_SCRIBE.get(), CloverBeast.attributes().build());
      event.put((EntityType)RUNE_HUSK.get(), CloverBeast.attributes().build());
      event.put((EntityType)CHAIN_WARDEN.get(), CloverBeast.attributes().build());
      event.put((EntityType)KILN_GOLEM.get(), CloverBeast.attributes().build());
      event.put((EntityType)CINDER_MOTH.get(), CloverBeast.attributes().build());
      event.put((EntityType)KILN_MOTHER.get(), CloverBeast.attributes().build());
      event.put((EntityType)TOLL_SENTINEL.get(), CloverBeast.attributes().build());
      event.put((EntityType)ECHO_BAT.get(), CloverBeast.attributes().build());
      event.put((EntityType)BELL_COLOSSUS.get(), CloverBeast.attributes().build());
   }

   @Nullable
   public static CloverPerson spawnPerson(ServerLevel level, String npcId, Vec3 pos, float yaw, boolean transientSpawn) {
      return spawnPerson(level, npcId, pos, yaw, transientSpawn, null);
   }

   @Nullable
   public static CloverPerson spawnPerson(ServerLevel level, String npcId, Vec3 pos, float yaw, boolean transientSpawn, @Nullable UUID owner) {
      return spawnPerson(level, npcId, pos, yaw, transientSpawn, owner, person -> {});
   }

   @Nullable
   public static CloverPerson spawnPerson(
      ServerLevel level, String npcId, Vec3 pos, float yaw, boolean transientSpawn, @Nullable UUID owner, Consumer<CloverPerson> beforeTracking
   ) {
      CloverPerson person = new CloverPerson((EntityType<? extends CloverPerson>)PERSON.get(), level);
      person.setNpc(npcId);
      person.setStoryOwner(owner);
      person.setTransientSpawn(transientSpawn);
      return place(level, person, pos, yaw, beforeTracking) ? person : null;
   }

   @Nullable
   public static CloverBeast spawnBeast(ServerLevel level, EntityType<CloverBeast> type, Vec3 pos, float yaw, boolean transientSpawn) {
      return spawnBeast(level, type, pos, yaw, transientSpawn, null);
   }

   @Nullable
   public static CloverBeast spawnBeast(ServerLevel level, EntityType<CloverBeast> type, Vec3 pos, float yaw, boolean transientSpawn, @Nullable UUID owner) {
      return spawnBeast(level, type, pos, yaw, transientSpawn, owner, beast -> {});
   }

   @Nullable
   public static CloverBeast spawnBeast(
      ServerLevel level, EntityType<CloverBeast> type, Vec3 pos, float yaw, boolean transientSpawn, @Nullable UUID owner, Consumer<CloverBeast> beforeTracking
   ) {
      CloverBeast beast = new CloverBeast(type, level);
      beast.setStoryOwner(owner);
      beast.setTransientSpawn(transientSpawn);
      return place(level, beast, pos, yaw, beforeTracking) ? beast : null;
   }

   private static <T extends Mob> boolean place(ServerLevel level, T mob, Vec3 pos, float yaw, Consumer<T> beforeTracking) {
      mob.snapTo(pos.x, pos.y, pos.z, yaw, 0.0F);
      mob.setYHeadRot(yaw);
      mob.setYBodyRot(yaw);
      mob.setPersistenceRequired();
      beforeTracking.accept(mob);
      return level.addFreshEntity(mob);
   }
}
