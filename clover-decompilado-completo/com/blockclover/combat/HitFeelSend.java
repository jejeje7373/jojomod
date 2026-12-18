package com.blockclover.combat;

import com.blockclover.magic.CloverCastService;
import com.blockclover.network.HitFeelPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class HitFeelSend {
   static final double BYSTANDER = 32.0;
   static final int CONTACT_GAP = 40;
   private static final Map<String, String> KEYS = Map.of("secondary_spark", "luck_skipping_spark");
   private static final Map<Long, HitFeelSend.Pending> PENDING = new LinkedHashMap<>();
   private static final Map<Long, HitFeelSend.Count> CONTACTS = new HashMap<>();
   @Nullable
   static BiConsumer<HitFeelPayload, List<ServerPlayer>> qaSent;

   private HitFeelSend() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, e -> {
         HitFeelKey.clear();
         if (!PENDING.isEmpty()) {
            flush();
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         PENDING.clear();
         CONTACTS.clear();
         HitFeelKey.clear();
      });
   }

   static String feelKey(String move) {
      return KEYS.getOrDefault(move, move);
   }

   static void landed(
      ServerLevel level,
      LivingEntity attacker,
      LivingEntity victim,
      Strike strike,
      String move,
      long castStart,
      @Nullable HitFeelKey key,
      boolean guarded,
      long now
   ) {
      HitFeelRules.Data d = HitFeelRules.data();
      String feel = key != null && !key.move().isEmpty() ? key.move() : feelKey(move);
      boolean hand = strike.kind() == Strike.Kind.HAND;
      long pair = (long)attacker.getId() << 32 | victim.getId() & 4294967295L;
      int contact = key != null && key.contact() >= 0 ? key.contact() : count(pair, feel, hand ? -1L : start(attacker, move, castStart), now);
      boolean last = key != null && key.last();
      HitFeelRules.Row row = d.row(feel);
      int flags = (row != null && row.multi() ? 4 : 0) | (guarded ? 8 : 0) | (CloverNoelleCombat.boss(victim) ? 2 : 0);
      boolean killed = !victim.isAlive() || victim.isDeadOrDying();
      int tier = HitFeelRules.TIERS.indexOf(HitFeelRules.resolveTier(d, row, contact, last, flags, killed, hand));
      Vec3 centre = victim.getBoundingBox().getCenter();
      Vec3 from = strike.from() != null ? strike.from() : attacker.getBoundingBox().getCenter();
      Vec3 dir = centre.subtract(from);
      dir = dir.lengthSqr() < 1.0E-6 ? attacker.getLookAngle() : dir.normalize();
      Vec3 pos = centre.subtract(dir.scale(victim.getBbWidth() / 2.0F));
      HitFeelPayload payload = new HitFeelPayload(
         attacker.getId(),
         victim.getId(),
         feel,
         last ? 255 : contact,
         tier,
         (float)pos.x,
         (float)pos.y,
         (float)pos.z,
         (float)dir.x,
         (float)dir.y,
         (float)dir.z,
         flags
      );
      HitFeelSend.Pending was = PENDING.get(pair);
      if (was != null) {
         int merged = was.payload().flags() | flags;
         HitFeelPayload keep = tier > was.payload().tier() ? payload : was.payload();
         payload = new HitFeelPayload(
            keep.attacker(), keep.victim(), keep.move(), keep.contact(), keep.tier(), keep.px(), keep.py(), keep.pz(), keep.dx(), keep.dy(), keep.dz(), merged
         );
      }

      PENDING.put(pair, new HitFeelSend.Pending(level, attacker, victim, payload));
   }

   public static void hazard(ServerLevel level, LivingEntity victim, String move, Vec3 from, int sourceId) {
      int attackerId = sourceId < 0 ? sourceId : -1;
      HitFeelRules.Data d = HitFeelRules.data();
      String feel = feelKey(move);
      long now = level.getGameTime();
      long pair = (long)attackerId << 32 | victim.getId() & 4294967295L;
      int contact = count(pair, feel, -1L, now);
      HitFeelRules.Row row = d.row(feel);
      int flags = (row != null && row.multi() ? 4 : 0) | (CloverNoelleCombat.boss(victim) ? 2 : 0);
      boolean killed = !victim.isAlive() || victim.isDeadOrDying();
      int tier = HitFeelRules.TIERS.indexOf(HitFeelRules.resolveTier(d, row, contact, false, flags, killed, false));
      Vec3 centre = victim.getBoundingBox().getCenter();
      Vec3 dir = centre.subtract(from);
      dir = dir.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : dir.normalize();
      Vec3 pos = centre.subtract(dir.scale(victim.getBbWidth() / 2.0F));
      HitFeelPayload payload = new HitFeelPayload(
         attackerId, victim.getId(), feel, contact, tier, (float)pos.x, (float)pos.y, (float)pos.z, (float)dir.x, (float)dir.y, (float)dir.z, flags
      );
      HitFeelSend.Pending was = PENDING.get(pair);
      if (was != null) {
         int merged = was.payload().flags() | flags;
         HitFeelPayload keep = tier > was.payload().tier() ? payload : was.payload();
         payload = new HitFeelPayload(
            keep.attacker(), keep.victim(), keep.move(), keep.contact(), keep.tier(), keep.px(), keep.py(), keep.pz(), keep.dx(), keep.dy(), keep.dz(), merged
         );
      }

      PENDING.put(pair, new HitFeelSend.Pending(level, null, victim, payload));
   }

   private static long start(LivingEntity attacker, String move, long castStart) {
      if (castStart >= 0L) {
         return castStart;
      } else {
         CloverCastService.Running cast = CloverCastService.casting(attacker);
         return cast == null || !move.isEmpty() && !move.equals(cast.moveId()) ? -1L : cast.startTick();
      }
   }

   private static int count(long pair, String move, long start, long now) {
      HitFeelSend.Count c = CONTACTS.get(pair);
      boolean same = c != null && c.move().equals(move) && c.start() == start && (start >= 0L || now - c.tick() <= 40L);
      int n = same ? Math.min(c.n() + 1, 254) : 0;
      if (CONTACTS.size() > 512) {
         CONTACTS.values().removeIf(x -> now - x.tick() > 200L);
      }

      CONTACTS.put(pair, new HitFeelSend.Count(move, start, now, n));
      return n;
   }

   private static void flush() {
      Map<String, Integer> victims = new HashMap<>();

      for (HitFeelSend.Pending p : PENDING.values()) {
         victims.merge(p.payload().attacker() + "|" + p.payload().move(), 1, Integer::sum);
      }

      double range = 1024.0;

      for (HitFeelSend.Pending p : PENDING.values()) {
         HitFeelPayload payload = p.payload();
         if (victims.get(payload.attacker() + "|" + payload.move()) > 1) {
            payload = new HitFeelPayload(
               payload.attacker(),
               payload.victim(),
               payload.move(),
               payload.contact(),
               payload.tier(),
               payload.px(),
               payload.py(),
               payload.pz(),
               payload.dx(),
               payload.dy(),
               payload.dz(),
               payload.flags() | 1
            );
         }

         ArrayList<ServerPlayer> seen = qaSent == null ? null : new ArrayList<>();

         for (ServerPlayer player : p.level().players()) {
            if (player == p.attacker() || player == p.victim() || player.distanceToSqr(p.victim()) <= range) {
               PacketDistributor.sendToPlayer(player, payload, new CustomPacketPayload[0]);
               if (seen != null) {
                  seen.add(player);
               }
            }
         }

         if (seen != null) {
            qaSent.accept(payload, seen);
         }
      }

      PENDING.clear();
   }

   private record Count(String move, long start, long tick, int n) {
   }

   private record Pending(ServerLevel level, @Nullable LivingEntity attacker, LivingEntity victim, HitFeelPayload payload) {
   }
}
