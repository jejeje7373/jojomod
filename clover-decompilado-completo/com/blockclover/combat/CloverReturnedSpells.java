package com.blockclover.combat;

import com.blockclover.aim.CloverAimServer;
import com.blockclover.aim.SpellClip;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.magic.CloverAntiMagicRules;
import com.blockclover.network.CloverSpellReturnPayload;
import com.blockclover.relic.spell.TomePowersServer;
import com.blockclover.skill.CloverSkills;
import com.blockclover.stats.CloverStats;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking;
import net.neoforged.neoforge.network.PacketDistributor;

public final class CloverReturnedSpells {
   static final String MOVE = "asta_returned_spell";
   private static final List<CloverReturnedSpells.Flight> ACTIVE = new ArrayList<>();
   private static final int MAX_RANGE = 64;
   private static final int MAX_AGE = 180;

   private CloverReturnedSpells() {
   }

   public static void launch(ServerPlayer wielder, ClashContacts.Key incoming, Vec3 at, double speed, double radius, double originalDamage) {
      ServerLevel level = wielder.level();
      if (Double.isFinite(speed) && !(speed <= 0.0) && Double.isFinite(radius) && !(radius < 0.0) && Double.isFinite(originalDamage) && !(originalDamage < 0.0)
         )
       {
         Vec3 velocity = CloverAimServer.aimFrom(wielder, at, wielder.getLookAngle()).normalize().scale(speed);
         Entity caster = level.getEntity(incoming.entity());
         double range = CloverAntiMagicRules.returnRange();
         if (caster != null) {
            range = Math.max(range, at.distanceTo(caster.getBoundingBox().getCenter()) + radius);
         }

         CloverSpellReturnPayload packet = new CloverSpellReturnPayload(
            CloverSpellReturnPayload.Outcome.LAUNCH, incoming, wielder.getId(), level.getGameTime(), at, velocity, Math.min(64.0, range), radius
         );
         ACTIVE.add(new CloverReturnedSpells.Flight(level, wielder, packet, (float)CloverAntiMagicRules.returnDamage(originalDamage, CloverSkills.of(wielder))));
         CloverStats.recordCombat(wielder);
         send(level, at, packet);
      }
   }

   static void tick() {
      ACTIVE.removeIf(CloverReturnedSpells::step);
   }

   private static boolean step(CloverReturnedSpells.Flight f) {
      CloverSpellReturnPayload p = f.launch;
      long age = f.level.getGameTime() - p.startTick();
      if (age <= 0L) {
         return false;
      } else {
         double speed = p.velocity().length();
         Vec3 from = p.position().add(p.velocity().scale(Math.min((double)(age - 1L), p.range() / speed)));
         if (age <= 180L && !f.wielder.isRemoved() && f.wielder.level() == f.level) {
            CloverStats.recordFlight(f.wielder);
            Vec3 to = p.position().add(p.velocity().scale(Math.min((double)age, p.range() / speed)));
            BlockPos a = BlockPos.containing(from);
            BlockPos b = BlockPos.containing(to);

            for (int x = Math.min(a.getX(), b.getX()) >> 4; x <= Math.max(a.getX(), b.getX()) >> 4; x++) {
               for (int z = Math.min(a.getZ(), b.getZ()) >> 4; z <= Math.max(a.getZ(), b.getZ()) >> 4; z++) {
                  if (!f.level.getChunkSource().hasChunk(x, z)) {
                     return stop(f, CloverSpellReturnPayload.Outcome.MISS, from);
                  }
               }
            }

            BlockHitResult block = SpellClip.clip(f.level, from, to, f.wielder);
            boolean wall = block.getType() != Type.MISS;
            Vec3 end = wall ? block.getLocation() : to;
            TomePowersServer.WallContact tomeWall = TomePowersServer.hitWallOnLine(f.wielder, from, end, p.radius(), f.damage);
            if (tomeWall != null) {
               return stop(f, CloverSpellReturnPayload.Outcome.BLOCK, tomeWall.at());
            } else {
               List<CloverReturnedSpells.Contact> contacts = new ArrayList<>();

               for (LivingEntity e : f.level.getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(p.radius()))) {
                  if (e.isAlive() && !CloverLotusCombat.ally(f.wielder, e) && Combat.canHarm(f.wielder, e)) {
                     AABB box = e.getBoundingBox().inflate(p.radius());
                     Vec3 contact = box.contains(from) ? from : (Vec3)box.clip(from, end).orElse(null);
                     if (contact != null && SpellClip.clear(f.level, contact, e.getBoundingBox().getCenter(), f.wielder)) {
                        contacts.add(new CloverReturnedSpells.Contact(e, contact, from.distanceToSqr(contact)));
                     }
                  }
               }

               contacts.sort(Comparator.comparingDouble(CloverReturnedSpells.Contact::distance));
               Vec3 checked = from;

               for (CloverReturnedSpells.Contact contact : contacts) {
                  Vec3 ward = CloverNoelleCombat.intercept(f.wielder, checked, contact.at, "spell");
                  if (ward != null) {
                     return stop(f, CloverSpellReturnPayload.Outcome.BLOCK, ward);
                  }

                  if (Combat.strike(f.wielder, contact.victim, new Strike(f.damage, -1, 0.0, Strike.Kind.MOVE, 0.0, from, 0.0, false), "asta_returned_spell")) {
                     return stop(f, CloverSpellReturnPayload.Outcome.HIT, contact.at);
                  }

                  if (contact.victim.getBoundingBox().inflate(p.radius() + 1.0E-6).contains(contact.at)) {
                     return stop(f, CloverSpellReturnPayload.Outcome.BLOCK, contact.at);
                  }

                  checked = contact.at;
               }

               Vec3 wardx = CloverNoelleCombat.intercept(f.wielder, checked, end, "spell");
               if (wardx != null) {
                  return stop(f, CloverSpellReturnPayload.Outcome.BLOCK, wardx);
               } else {
                  return wall
                     ? stop(f, CloverSpellReturnPayload.Outcome.BLOCK, end)
                     : age * speed >= p.range() && stop(f, CloverSpellReturnPayload.Outcome.MISS, to);
               }
            }
         } else {
            return stop(f, CloverSpellReturnPayload.Outcome.MISS, from);
         }
      }
   }

   private static boolean stop(CloverReturnedSpells.Flight f, CloverSpellReturnPayload.Outcome outcome, Vec3 at) {
      CloverSpellReturnPayload packet = f.launch.stop(outcome, at);
      send(f.level, f.launch.position(), packet);
      if (!chunk(at).equals(chunk(f.launch.position()))) {
         send(f.level, at, packet);
      }

      return true;
   }

   private static ChunkPos chunk(Vec3 at) {
      return ChunkPos.containing(BlockPos.containing(at));
   }

   private static void send(ServerLevel level, Vec3 at, CloverSpellReturnPayload p) {
      PacketDistributor.sendToPlayersTrackingChunk(level, chunk(at), p, new CustomPacketPayload[0]);
   }

   static void tracking(StartTracking event) {
      if (event.getEntity() instanceof ServerPlayer viewer) {
         int var5 = event.getTarget().getId();

         for (CloverReturnedSpells.Flight f : ACTIVE) {
            if (viewer.level() == f.level && (f.launch.wielder() == var5 || f.launch.incoming().entity() == var5)) {
               PacketDistributor.sendToPlayer(viewer, f.launch, new CustomPacketPayload[0]);
            }
         }
      }
   }

   static void clear() {
      ACTIVE.clear();
   }

   private record Contact(LivingEntity victim, Vec3 at, double distance) {
   }

   private record Flight(ServerLevel level, ServerPlayer wielder, CloverSpellReturnPayload launch, float damage) {
   }
}
