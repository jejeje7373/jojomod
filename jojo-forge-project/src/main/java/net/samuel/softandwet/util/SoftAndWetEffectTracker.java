package net.samuel.softandwet.util;

import dev.architectury.event.events.common.TickEvent;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.samuel.softandwet.registry.SoftAndWetRegistries;

public final class SoftAndWetEffectTracker {
   private static final Map<UUID, SoftAndWetEffectTracker.LandingEntry> SAFE_LANDINGS = new HashMap<>();
   private static final Map<UUID, SoftAndWetEffectTracker.SilentEntry> SILENT_UNTIL = new HashMap<>();

   private SoftAndWetEffectTracker() {
   }

   public static void init() {
      TickEvent.SERVER_PRE.register(SoftAndWetEffectTracker::tick);
   }

   public static void protectUntilLanding(LivingEntity entity) {
      entity.addEffect(new MobEffectInstance((MobEffect)SoftAndWetRegistries.SAFE_LANDING.get(), 2147483647, 0, false, false, true));
      SAFE_LANDINGS.put(entity.getUUID(), new SoftAndWetEffectTracker.LandingEntry(entity.level().getGameTime(), !entity.onGround()));
      entity.fallDistance = 0.0F;
   }

   public static void tickSafeLanding(LivingEntity entity) {
      entity.fallDistance = 0.0F;
      if (!entity.level().isClientSide()) {
         long now = entity.level().getGameTime();
         SoftAndWetEffectTracker.LandingEntry entry = SAFE_LANDINGS.computeIfAbsent(
            entity.getUUID(), id -> new SoftAndWetEffectTracker.LandingEntry(now, !entity.onGround())
         );
         if (!entity.onGround()) {
            entry.airborne = true;
         } else if (entity.getDeltaMovement().y <= 0.0 && (entry.airborne || now - entry.started > 5L)) {
            entity.removeEffect((MobEffect)SoftAndWetRegistries.SAFE_LANDING.get());
            SAFE_LANDINGS.remove(entity.getUUID());
         }
      }
   }

   public static void removeFriction(LivingEntity entity, int ticks, Entity source) {
      entity.addEffect(new MobEffectInstance((MobEffect)SoftAndWetRegistries.FRICTIONLESS.get(), ticks, 0, false, false, true));
      ((FrictionlessSource)entity).saw$setFrictionSource(source == null ? null : source.getUUID());
      if (entity.getDeltaMovement().horizontalDistanceSqr() < 0.1225) {
         Vec3 direction = entity.getLookAngle().multiply(1.0, 0.0, 1.0).normalize().scale(0.35);
         entity.setDeltaMovement(direction.x, entity.getDeltaMovement().y, direction.z);
         entity.hurtMarked = true;
      }
   }

   public static void restoreFriction(Entity entity, UUID source) {
      if (entity instanceof FrictionlessSource data && source.equals(data.saw$getFrictionSource())) {
         if (entity instanceof LivingEntity living) {
            living.removeEffect((MobEffect)SoftAndWetRegistries.FRICTIONLESS.get());
         } else if (entity instanceof PlunderedTnt tnt) {
            tnt.saw$removeFriction(0);
         }

         data.saw$setFrictionSource(null);
         return;
      }
   }

   public static void glideFriction(LivingEntity entity) {
      entity.addEffect(new MobEffectInstance((MobEffect)SoftAndWetRegistries.FRICTIONLESS.get(), 3, 1, false, false, false));
   }

   public static void removeSound(LivingEntity entity, int ticks) {
      SILENT_UNTIL.put(entity.getUUID(), new SoftAndWetEffectTracker.SilentEntry(entity.level().getGameTime() + (long)ticks, entity.isSilent()));
      entity.setSilent(true);
   }

   private static void tick(MinecraftServer server) {
      SAFE_LANDINGS.keySet().removeIf(id -> {
         if (findEntity(server, id) instanceof LivingEntity livingx && livingx.hasEffect((MobEffect)SoftAndWetRegistries.SAFE_LANDING.get())) {
            return false;
         }

         return true;
      });
      Iterator<Entry<UUID, SoftAndWetEffectTracker.SilentEntry>> silent = SILENT_UNTIL.entrySet().iterator();

      while (silent.hasNext()) {
         Entry<UUID, SoftAndWetEffectTracker.SilentEntry> entry = silent.next();
         Entity entity = findEntity(server, entry.getKey());
         if (entity instanceof LivingEntity living && living.level().getGameTime() < entry.getValue().expiresAt()) {
            living.setSilent(true);
            continue;
         }

         if (entity instanceof LivingEntity living && !entry.getValue().wasSilent()) {
            living.setSilent(false);
         }

         silent.remove();
      }
   }

   private static Entity findEntity(MinecraftServer server, UUID id) {
      for (ServerLevel level : server.getAllLevels()) {
         Entity entity = level.getEntity(id);
         if (entity != null) {
            return entity;
         }
      }

      return null;
   }

   private static final class LandingEntry {
      private final long started;
      private boolean airborne;

      private LandingEntry(long started, boolean airborne) {
         this.started = started;
         this.airborne = airborne;
      }
   }

   private static record SilentEntry(long expiresAt, boolean wasSilent) {
   }
}
