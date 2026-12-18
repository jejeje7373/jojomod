package com.blockclover.qa;

import com.blockclover.appearance.CloverAppearances;
import com.blockclover.combat.BreakFreePayload;
import com.blockclover.encounter.FightCueOrigin;
import com.blockclover.encounter.FightGroups;
import com.blockclover.encounter.FightPackets;
import com.blockclover.encounter.FightWireAudit;
import com.blockclover.network.CloverNetwork;
import com.blockclover.skill.SkillCuePayload;
import com.blockclover.skill.SkillCueState;
import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.ServerPayloadContext;
import net.neoforged.neoforge.network.payload.SyncAttachmentsPayload;
import net.neoforged.neoforge.network.payload.SyncAttachmentsPayload.EntityTarget;

final class FightPacketProbe {
   private FightPacketProbe() {
   }

   static void crossing(ServerPlayer guest, Mob boss, BiConsumer<String, Boolean> check) {
      ServerLevel level = guest.level();
      ChunkMap chunks = level.getChunkSource().chunkMap;
      Vec3 start = guest.position();
      float yaw = guest.getYRot();
      float pitch = guest.getXRot();

      try {
         guest.snapTo(start.add(60.0, 0.0, 0.0), yaw, pitch);
         chunks.move(guest);
         check.accept("same_tick_exit_retires_boss", !FightGroups.inPrivateArena(guest) && !chunks.getPlayersWatching(boss).contains(guest));
      } finally {
         guest.snapTo(start, yaw, pitch);
         chunks.move(guest);
      }

      check.accept("same_tick_entry_restores_boss", FightGroups.inPrivateArena(guest));
      if (chunks.isChunkTracked(guest, boss.chunkPosition().x(), boss.chunkPosition().z())) {
         check.accept("same_tick_entry_pairs_loaded_boss", chunks.getPlayersWatching(boss).contains(guest));
      }
   }

   static void run(List<ServerPlayer> players, String phase, BiConsumer<String, Boolean> report) {
      BiConsumer<String, Boolean> check = (key, passed) -> report.accept(phase + "_" + key, passed);
      if (phase.equals("boss")) {
         privateActions(players, check);
      }

      for (ServerPlayer caster : players) {
         ItemStack original = caster.getOffhandItem().copy();
         ItemStack changed = new ItemStack(original.is(Items.AMETHYST_SHARD) ? Items.STICK : Items.AMETHYST_SHARD);
         caster.setItemSlot(EquipmentSlot.OFFHAND, changed);

         try {
            for (ServerPlayer viewer : players) {
               boolean sameGroup = phase.equals("road") || PersonalFightServerAudit.originalMembers(players, viewer, caster);
               check.accept(
                  "locator_" + viewer.getId() + "_" + caster.getId(),
                  FightGroups.canTrack(viewer, caster) == sameGroup && FightGroups.canReceive(viewer, caster) == sameGroup
               );
               checkSend(viewer, caster.getId(), "set_equipment", sameGroup, check, () -> equipment(viewer, caster, changed));
               checkSend(viewer, caster.getId(), "appearance_sync", sameGroup, check, () -> CloverAppearances.sendTo(viewer, caster));
               checkSend(viewer, caster.getId(), "skill_cue", sameGroup, check, () -> skill(viewer, caster.getId()));
            }
         } finally {
            caster.setItemSlot(EquipmentSlot.OFFHAND, original);

            for (ServerPlayer viewer : players) {
               equipment(viewer, caster, original);
            }
         }
      }

      for (ServerPlayer viewer : players) {
         int missingCaster = Integer.MAX_VALUE;
         if (viewer.level().getEntity(missingCaster) != null) {
            throw new IllegalStateException("QA actor ID already in use");
         }

         checkSend(viewer, missingCaster, "skill_cue", false, check, () -> skill(viewer, missingCaster));
      }
   }

   private static void privateActions(List<ServerPlayer> players, BiConsumer<String, Boolean> check) {
      ServerPlayer owner = players.get(0);
      ServerPlayer partner = players.get(1);
      ServerPlayer observer = players.get(2);
      ServerLevel level = owner.level();
      Interaction target = new Interaction(EntityTypes.INTERACTION, level);
      Vec3 hit = new Vec3(0.1, 0.5, 0.1);
      check.accept("public_position_interaction", observer.interactOn(target, InteractionHand.MAIN_HAND, hit).consumesAction());
      FightGroups.claim(target, owner);
      check.accept("member_position_interaction", partner.interactOn(target, InteractionHand.MAIN_HAND, hit).consumesAction());
      check.accept("isolated_position_interaction", observer.interactOn(target, InteractionHand.MAIN_HAND, hit) == InteractionResult.FAIL);
      Pig mob = Objects.requireNonNull((Pig)EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND));
      DamageSource lava = level.damageSources().lava();
      check.accept("public_terrain_damage", !CommonHooks.onEntityIncomingDamage(mob, new DamageContainer(lava, 1.0F)));
      FightGroups.claim(mob, owner);
      check.accept("isolated_lava_damage", CommonHooks.onEntityIncomingDamage(mob, new DamageContainer(lava, 1.0F)));
      check.accept("isolated_suffocation_damage", CommonHooks.onEntityIncomingDamage(mob, new DamageContainer(level.damageSources().inWall(), 1.0F)));
      SyncAttachmentsPayload ownAttachment = new SyncAttachmentsPayload(new EntityTarget(owner.getId()), List.of(), new byte[0]);
      SyncAttachmentsPayload otherAttachment = new SyncAttachmentsPayload(new EntityTarget(observer.getId()), List.of(), new byte[0]);
      long ownSent = FightWireAudit.count(owner, "sync_attachments", owner.getId(), true);
      long otherSent = FightWireAudit.count(owner, "sync_attachments", observer.getId(), true);
      long otherDenied = FightWireAudit.count(owner, "sync_attachments", observer.getId(), false);
      PacketDistributor.sendToPlayer(owner, ownAttachment, new CustomPacketPayload[]{otherAttachment, ownAttachment});
      check.accept("mixed_bundle_keeps_authorized_attachments", FightWireAudit.count(owner, "sync_attachments", owner.getId(), true) == ownSent + 2L);
      check.accept(
         "mixed_bundle_excludes_other_encounter_attachment",
         FightWireAudit.count(owner, "sync_attachments", observer.getId(), true) == otherSent
            && FightWireAudit.count(owner, "sync_attachments", observer.getId(), false) == otherDenied + 1L
      );
      long[] before = players.stream().mapToLong(p -> FightWireAudit.count(p, "level_particles", owner.getId(), true)).toArray();
      CloverNetwork.fromPlayer((request, context) -> context.enqueueWork(() -> {
         check.accept("queued_input_has_authenticated_origin", FightCueOrigin.current() == owner);
         level.sendParticles(ParticleTypes.END_ROD, owner.getX(), owner.getY() + 1.0, owner.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
      })).handle(new BreakFreePayload(), new ServerPayloadContext(owner.connection, BreakFreePayload.TYPE.id()));

      for (int i = 0; i < players.size(); i++) {
         ServerPlayer viewer = players.get(i);
         long delivered = FightWireAudit.count(viewer, "level_particles", owner.getId(), true) - before[i];
         check.accept("input_particle_recipient_" + i, delivered == (PersonalFightServerAudit.originalMembers(players, viewer, owner) ? 1 : 0));
      }
   }

   private static void equipment(ServerPlayer viewer, ServerPlayer caster, ItemStack stack) {
      FightPackets.send(viewer, new ClientboundSetEquipmentPacket(caster.getId(), List.of(Pair.of(EquipmentSlot.OFFHAND, stack))));
   }

   private static void skill(ServerPlayer viewer, int caster) {
      SkillCueState cue = new SkillCueState(caster, "personal_fight_probe", viewer.level().getGameTime(), 1, viewer.position(), 0.0F);
      PacketDistributor.sendToPlayer(viewer, new SkillCuePayload(caster, true, cue), new CustomPacketPayload[0]);
   }

   static void overlap(ServerPlayer player, BiConsumer<String, Boolean> check) {
      ServerLevel level = player.level();
      Vec3 start = player.position();
      ArrayList<Mob> bosses = new ArrayList<>();

      try {
         for (int x : List.of(-4, 4)) {
            Mob boss = Objects.requireNonNull((Pig)EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND));
            boss.setNoAi(true);
            boss.snapTo(start.add(x, 0.0, 0.0), 0.0F, 0.0F);
            FightGroups.claimBoss(boss, player);
            if (!level.addFreshEntity(boss)) {
               throw new IllegalStateException("Overlap fixture could not enter the test world");
            }

            bosses.add(boss);
         }

         level.getChunkSource().chunkMap.move(player);
         check.accept("overlap_enters_both_bosses", bosses.stream().allMatch(b -> FightGroups.canReceive(player, b)));
         player.snapTo(start.add(0.0, 0.0, 25.0), player.getYRot(), player.getXRot());
         level.getChunkSource().chunkMap.move(player);
         check.accept("overlap_retains_both_in_exit_band", bosses.stream().allMatch(b -> FightGroups.canReceive(player, b)));
         player.snapTo(start.add(0.0, 0.0, 30.0), player.getYRot(), player.getXRot());
         level.getChunkSource().chunkMap.move(player);
         check.accept("overlap_exits_both", bosses.stream().noneMatch(b -> FightGroups.canReceive(player, b)));
      } finally {
         bosses.forEach(Entity::discard);
         player.snapTo(start, player.getYRot(), player.getXRot());
         level.getChunkSource().chunkMap.move(player);
      }
   }

   private static void checkSend(ServerPlayer viewer, int caster, String type, boolean visible, BiConsumer<String, Boolean> check, Runnable emit) {
      long sent = FightWireAudit.count(viewer, type, caster, true);
      long blocked = FightWireAudit.count(viewer, type, caster, false);
      emit.run();
      check.accept(
         type + "_direct_" + viewer.getId() + "_" + caster,
         FightWireAudit.count(viewer, type, caster, true) - sent == (visible ? 1 : 0)
            && FightWireAudit.count(viewer, type, caster, false) - blocked == (visible ? 0 : 1)
      );
   }
}
