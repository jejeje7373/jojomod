package com.blockclover.relic.spell;

import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverNoelleCombat;
import com.blockclover.encounter.FightGroups;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.party.Parties;
import com.blockclover.registry.CloverEntities;
import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;
import com.blockclover.relic.RelicSwitch;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre;
import org.jspecify.annotations.Nullable;

public final class GreatTreeSanctuarySpell implements RelicSpell {
   public static final String MOVE = "scroll_great_tree_sanctuary";
   private static final String DATA_PATH = "/data/blockclover/relic/scrolls/scroll_great_tree_sanctuary.json";
   private static final double MAX_HEADROOM = 5.5;
   private static final double MIN_HEADROOM = 0.5;
   @Nullable
   private static volatile GreatTreeSanctuaryRules.Params cachedParams;
   private static boolean registered;
   private static final Map<UUID, GreatTreeSanctuarySpell.Pending> PENDING = new HashMap<>();
   private static final Map<UUID, GreatTreeSanctuarySpell.Live> LIVE = new HashMap<>();

   public static GreatTreeSanctuaryRules.Params params() {
      GreatTreeSanctuaryRules.Params p = cachedParams;
      if (p == null) {
         cachedParams = p = loadParams();
      }

      return p;
   }

   private static GreatTreeSanctuaryRules.Params loadParams() {
      try {
         GreatTreeSanctuaryRules.Params var2;
         try (InputStream in = GreatTreeSanctuarySpell.class.getResourceAsStream("/data/blockclover/relic/scrolls/scroll_great_tree_sanctuary.json")) {
            if (in == null) {
               throw new IllegalStateException("missing /data/blockclover/relic/scrolls/scroll_great_tree_sanctuary.json");
            }

            JsonObject root = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            var2 = (GreatTreeSanctuaryRules.Params)GreatTreeSanctuaryRules.Params.CODEC
               .parse(JsonOps.INSTANCE, root.getAsJsonObject("spell"))
               .getOrThrow(ex -> new IllegalStateException("/data/blockclover/relic/scrolls/scroll_great_tree_sanctuary.json spell: " + ex));
         }

         return var2;
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }
   }

   @Override
   public String moveId() {
      return "scroll_great_tree_sanctuary";
   }

   @Override
   public void onRegister() {
      register();
   }

   @Override
   public void onRunEntitiesDropped(Collection<UUID> ids) {
      dropIds(ids);
   }

   public static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!LIVE.isEmpty()) {
               tickAll();
            }
         });
         NeoForge.EVENT_BUS.addListener(EventPriority.LOW, GreatTreeSanctuarySpell::onDamagePre);
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!e.getEntity().level().isClientSide()) {
               dropIds(List.of(e.getEntity().getUUID()));
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> dropIds(List.of(e.getEntity().getUUID())));
         NeoForge.EVENT_BUS.addListener(e -> dropIds(List.of(e.getEntity().getUUID())));
         NeoForge.EVENT_BUS.addListener(e -> dropIds(List.of(e.getEntity().getUUID())));
         NeoForge.EVENT_BUS.addListener(e -> clearAll());
      }
   }

   static boolean owns(GreatTreeEntity entity) {
      for (GreatTreeSanctuarySpell.Live live : LIVE.values()) {
         if (live.entity == entity) {
            return true;
         }
      }

      return false;
   }

   static boolean isAlly(LivingEntity caster, LivingEntity candidate) {
      if (candidate == caster) {
         return true;
      } else {
         return !FightGroups.canInteract(caster, candidate) ? false : CloverLotusCombat.ally(caster, candidate) || !Parties.canHarm(caster, candidate);
      }
   }

   static ScrollPlanting.World world(ServerLevel level) {
      return (x, y, z) -> {
         BlockPos pos = new BlockPos(x, y, z);
         if (!level.hasChunkAt(pos)) {
            return ScrollPlanting.Cell.AIR;
         } else {
            BlockState state = level.getBlockState(pos);
            if (!state.getFluidState().isEmpty()) {
               return ScrollPlanting.Cell.WATER;
            } else {
               return state.getCollisionShape(level, pos).isEmpty() ? ScrollPlanting.Cell.AIR : ScrollPlanting.Cell.SOLID;
            }
         }
      };
   }

   @Nullable
   private static GreatTreeSanctuarySpell.Spot plantSpot(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (!(caster.level() instanceof ServerLevel level)) {
         return null;
      } else {
         Vec3 var11 = caster.getEyePosition();
         Vec3 aim = cast.aimAtLock();
         Vec3 dir;
         if (aim != null && aim.distanceToSqr(var11) > 1.0E-4) {
            dir = aim.subtract(var11).normalize();
         } else if (caster instanceof Mob mob
            && mob.getTarget() != null
            && mob.getTarget().isAlive()
            && mob.getTarget().getEyePosition().distanceToSqr(var11) > 1.0E-4) {
            dir = mob.getTarget().getEyePosition().subtract(var11).normalize();
         } else {
            dir = CloverCastRules.lookVector(caster.getYRot(), caster.getXRot()).normalize();
         }

         ScrollPlanting.Planting p = GreatTreeSanctuaryRules.plant(
            params(), world(level), new double[]{var11.x, var11.y, var11.z}, new double[]{dir.x, dir.y, dir.z}
         );
         if (!p.ok()) {
            return null;
         } else {
            double groundY = exactGroundY(level, p.x(), p.y(), p.z());
            double headroom = measureHeadroom(level, p.x(), groundY, p.z());
            return new GreatTreeSanctuarySpell.Spot(p.x(), groundY, p.z(), headroom);
         }
      }
   }

   private static double exactGroundY(ServerLevel level, double x, int topY, double z) {
      BlockPos support = new BlockPos((int)Math.floor(x), topY - 1, (int)Math.floor(z));
      if (!level.hasChunkAt(support)) {
         return topY;
      } else {
         VoxelShape shape = level.getBlockState(support).getCollisionShape(level, support);
         if (shape.isEmpty()) {
            return topY;
         } else {
            double max = shape.max(Axis.Y);
            return Double.isFinite(max) && max > 0.0 ? topY - 1 + max : topY;
         }
      }
   }

   static double measureHeadroom(ServerLevel level, double x, double groundY, double z) {
      int bx = (int)Math.floor(x);
      int bz = (int)Math.floor(z);
      int baseY = (int)Math.floor(groundY + 0.05);
      int topCheck = (int)Math.ceil(groundY + 5.5);
      double best = 5.5;

      for (int by = baseY; by <= topCheck; by++) {
         BlockPos pos = new BlockPos(bx, by, bz);
         if (!level.hasChunkAt(pos)) {
            break;
         }

         VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
         if (!shape.isEmpty()) {
            double blockBottom = by + shape.min(Axis.Y);
            if (blockBottom >= groundY + 0.05) {
               best = Math.min(best, blockBottom - groundY);
               break;
            }
         }
      }

      return Math.clamp(best, 0.5, 5.5);
   }

   @Override
   public boolean canRelease(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         GreatTreeSanctuarySpell.Spot spot = plantSpot(cast);
         if (spot == null) {
            PENDING.remove(caster.getUUID());
            return false;
         } else {
            PENDING.put(caster.getUUID(), new GreatTreeSanctuarySpell.Pending(cast.start(), spot));
            return true;
         }
      } else {
         return false;
      }
   }

   @Override
   public void release(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         GreatTreeSanctuarySpell.Pending pending = PENDING.remove(caster.getUUID());
         GreatTreeSanctuarySpell.Spot spot = pending != null && pending.castStart == cast.start() ? pending.spot : plantSpot(cast);
         if (spot != null) {
            GreatTreeSanctuarySpell.Live old = LIVE.remove(caster.getUUID());
            if (old != null) {
               removeEntity(old);
            }

            GreatTreeSanctuaryRules.Params p = params();
            GreatTreeEntity entity = new GreatTreeEntity(CloverEntities.GREAT_TREE.get(), level);
            entity.configure(caster, p.radiusBlocks(), spot.headroom);
            entity.snapTo(spot.x, spot.y, spot.z, 0.0F, 0.0F);
            GreatTreeSanctuaryRules.Field field = new GreatTreeSanctuaryRules.Field(new double[]{spot.x, spot.y, spot.z}, caster.getUUID().toString());
            GreatTreeSanctuarySpell.Live live = new GreatTreeSanctuarySpell.Live(caster, level, level.getGameTime(), spot, field, entity);
            LIVE.put(caster.getUUID(), live);
            level.addFreshEntity(entity);

            for (LivingEntity e : queryBodies(live, p)) {
               if (isAlly(caster, e) && GreatTreeSanctuaryRules.inField(p, field.root(), posOf(e))) {
                  field.inside().add(e.getUUID().toString());
               }
            }
         }
      }
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      UUID id = cast.caster().getUUID();
      PENDING.remove(id);
      if (reason == EndReason.CASTER_GONE) {
         GreatTreeSanctuarySpell.Live live = LIVE.remove(id);
         if (live != null) {
            removeEntity(live);
         }
      }
   }

   private static void tickAll() {
      GreatTreeSanctuaryRules.Params p = params();

      for (GreatTreeSanctuarySpell.Live live : List.copyOf(LIVE.values())) {
         LivingEntity caster = live.caster;
         if (RelicSwitch.on(live.level.getServer()) && !caster.isRemoved() && caster.isAlive() && caster.level() == live.level && !live.entity.isRemoved()) {
            int age = (int)(live.level.getGameTime() - live.releaseTick);
            if (age > live.lastAge) {
               if (age > p.durationTicks()) {
                  LIVE.remove(caster.getUUID(), live);
                  removeEntity(live);
               } else {
                  live.lastAge = age;
                  step(live, p, age);
               }
            }
         } else {
            LIVE.remove(caster.getUUID(), live);
            removeEntity(live);
         }
      }
   }

   private static void step(GreatTreeSanctuarySpell.Live live, GreatTreeSanctuaryRules.Params p, int age) {
      List<LivingEntity> nearby = queryBodies(live, p);
      List<GreatTreeSanctuaryRules.Body> bodies = new ArrayList<>(nearby.size());
      Map<String, LivingEntity> byId = new HashMap<>(nearby.size() * 2);

      for (LivingEntity e : nearby) {
         String id = e.getUUID().toString();
         bodies.add(new GreatTreeSanctuaryRules.Body(id, posOf(e)));
         byId.put(id, e);
      }

      for (GreatTreeSanctuaryRules.Effect eff : GreatTreeSanctuaryRules.tickField(p, live.field, age, bodies, b -> {
         LivingEntity candidate = byId.get(b.id());
         return candidate != null && isAlly(live.caster, candidate);
      })) {
         LivingEntity target = byId.get(eff.id());
         if (target != null && target.isAlive()) {
            if (eff.cleanse()) {
               CloverNoelleCombat.cleanseSlowsAndBurn(target);
            }

            if (eff.heal() > 0.0F) {
               target.heal(eff.heal());
            }
         }
      }
   }

   private static void onDamagePre(Pre event) {
      if (!LIVE.isEmpty()) {
         LivingEntity victim = event.getEntity();
         float damage = event.getNewDamage();
         if (!victim.level().isClientSide() && !(damage <= 0.0F) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            String victimId = victim.getUUID().toString();
            GreatTreeSanctuaryRules.Params p = params();

            for (GreatTreeSanctuarySpell.Live live : LIVE.values()) {
               if (live.level == victim.level() && isAlly(live.caster, victim) && live.field.inside().contains(victimId)) {
                  event.setNewDamage((float)GreatTreeSanctuaryRules.reduce(p, damage, true));
                  return;
               }
            }
         }
      }
   }

   private static List<LivingEntity> queryBodies(GreatTreeSanctuarySpell.Live live, GreatTreeSanctuaryRules.Params p) {
      double r = p.radiusBlocks() + 1.0;
      double[] root = live.field.root();
      AABB box = new AABB(root[0] - r, root[1] - p.heightBelowBlocks() - 1.0, root[2] - r, root[0] + r, root[1] + p.heightAboveBlocks() + 1.0, root[2] + r);
      return live.level.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !e.isSpectator());
   }

   private static double[] posOf(LivingEntity e) {
      return new double[]{e.getX(), e.getY(), e.getZ()};
   }

   private static void removeEntity(GreatTreeSanctuarySpell.Live live) {
      if (!live.entity.isRemoved()) {
         live.entity.discard();
      }
   }

   // $VF: One or more variable merging failures!
   // $VF: Could not properly define all variable types!
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public static void dropIds(Collection<UUID> ids) {
      if (!ids.isEmpty()) {
         <unknown> var10000;
         for (UUID id : var10000_1) {
            PENDING.remove(id);
            GreatTreeSanctuarySpell.Live live = LIVE.remove(id);
            if (live != null) {
               removeEntity(live);
            }
         }
      }
   }

   public static void clearAll() {
      for (GreatTreeSanctuarySpell.Live live : List.copyOf(LIVE.values())) {
         removeEntity(live);
      }

      LIVE.clear();
      PENDING.clear();
   }

   public static boolean qaHasActive(UUID casterId) {
      return LIVE.containsKey(casterId);
   }

   @Nullable
   public static GreatTreeEntity qaEntity(UUID casterId) {
      GreatTreeSanctuarySpell.Live live = LIVE.get(casterId);
      return live == null ? null : live.entity;
   }

   @Nullable
   public static Vec3 qaRoot(UUID casterId) {
      GreatTreeSanctuarySpell.Live live = LIVE.get(casterId);
      return live == null ? null : new Vec3(live.spot.x, live.spot.y, live.spot.z);
   }

   public static boolean qaInside(UUID casterId, UUID entityId) {
      GreatTreeSanctuarySpell.Live live = LIVE.get(casterId);
      return live != null && live.field.inside().contains(entityId.toString());
   }

   public static boolean qaCleansed(UUID casterId, UUID entityId) {
      GreatTreeSanctuarySpell.Live live = LIVE.get(casterId);
      return live != null && live.field.cleansed().contains(entityId.toString());
   }

   private static final class Live {
      final LivingEntity caster;
      final ServerLevel level;
      final long releaseTick;
      final GreatTreeSanctuarySpell.Spot spot;
      final GreatTreeSanctuaryRules.Field field;
      final GreatTreeEntity entity;
      int lastAge = 0;

      Live(
         LivingEntity caster,
         ServerLevel level,
         long releaseTick,
         GreatTreeSanctuarySpell.Spot spot,
         GreatTreeSanctuaryRules.Field field,
         GreatTreeEntity entity
      ) {
         this.caster = caster;
         this.level = level;
         this.releaseTick = releaseTick;
         this.spot = spot;
         this.field = field;
         this.entity = entity;
      }
   }

   private record Pending(long castStart, GreatTreeSanctuarySpell.Spot spot) {
   }

   private record Spot(double x, double y, double z, double headroom) {
   }
}
