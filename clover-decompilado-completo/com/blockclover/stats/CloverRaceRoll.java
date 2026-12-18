package com.blockclover.stats;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.appearance.Customization;
import com.blockclover.network.RaceRollStatePayload;
import com.blockclover.registry.CloverAttachments;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.TriState;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Pre;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem;
import net.neoforged.neoforge.event.tick.PlayerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;

public final class CloverRaceRoll {
   private static final Identifier HOLD = BlockClover.id("race_roll_hold");
   private static final boolean QA_CLIENT = Boolean.getBoolean("blockclover.clientAudit");
   public static final boolean QA_BYPASS = QA_CLIENT
         && !Set.of("race_roll", "customize", "skill_tree_fresh_player").contains(System.getProperty("blockclover.clientAuditScenario", ""))
      || Boolean.getBoolean("blockclover.serverAudit")
         && (Boolean.parseBoolean(System.getenv("CLOVER_QA_TWO_PLAYER")) || Boolean.parseBoolean(System.getenv("CLOVER_QA_FINAL_KNIGHT_PARTY")));
   public static final Deque<Double> QA_ROLLS = new ArrayDeque<>();
   private static final double DRIFT = 0.75;
   private static final double TELEPORT = 8.0;
   private static final Map<ServerPlayer, CloverRaceRoll.Anchor> ANCHORS = new WeakHashMap<>();
   private static final Map<ServerPlayer, long[]> LAST_ACTION = new WeakHashMap<>();

   private CloverRaceRoll() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(CloverRaceRoll::onTick);
      NeoForge.EVENT_BUS.addListener(PlayerRespawnEvent.class, e -> ANCHORS.remove(e.getEntity()));
      NeoForge.EVENT_BUS.addListener(PlayerLoggedOutEvent.class, e -> {
         ANCHORS.remove(e.getEntity());
         LAST_ACTION.remove(e.getEntity());
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, LivingIncomingDamageEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && held(p) && !e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(LivingChangeTargetEvent.class, e -> {
         if (e.getNewAboutToBeSetTarget() instanceof ServerPlayer p && held(p)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RightClickBlock.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && held(p)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RightClickItem.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && held(p)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, LeftClickBlock.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && held(p)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, EntityInteract.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && held(p)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, AttackEntityEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && held(p)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(Pre.class, e -> {
         if (e.getPlayer() instanceof ServerPlayer p && held(p)) {
            e.setCanPickup(TriState.FALSE);
         }
      });
      NeoForge.EVENT_BUS.addListener(EntityMountEvent.class, e -> {
         if (e.isMounting() && e.getEntityMounting() instanceof ServerPlayer p && held(p) && ANCHORS.containsKey(p)) {
            e.setCanceled(true);
         }
      });
   }

   public static boolean held(ServerPlayer player) {
      return !(player instanceof FakePlayer) && !CloverStats.rollDone(player);
   }

   public static int stage(ServerPlayer player) {
      return RaceRollRules.stage(CloverStats.rollDone(player), ((RaceRollProgress)player.getData(CloverAttachments.ROLL_STAGE)).stage());
   }

   static void login(ServerPlayer player) {
      if (QA_BYPASS) {
         CloverStats.rollIfNeeded(player);
      } else if (held(player)) {
         if (stage(player) == -1 && !player.hasData(CloverAttachments.PLAYER_APPEARANCE)) {
            CloverAppearances.set(player, Customization.get().startingLook());
         }

         send(player);
      }
   }

   public static void customized(ServerPlayer player) {
      player.setData(CloverAttachments.ROLL_STAGE, new RaceRollProgress(0, "", ""));
      send(player);
   }

   public static void act(ServerPlayer player, int action) {
      long now = player.level().getGameTime();
      long[] last = LAST_ACTION.computeIfAbsent(player, p -> new long[]{Long.MIN_VALUE});
      if (RaceRollRules.ready(last[0], now)) {
         last[0] = now;
         int stage = stage(player);
         if (held(player) && RaceRollRules.allowed(stage, action)) {
            RaceRollProgress progress = (RaceRollProgress)player.getData(CloverAttachments.ROLL_STAGE);
            double roll = QA_CLIENT && !QA_ROLLS.isEmpty() ? QA_ROLLS.poll() : player.getRandom().nextDouble();
            switch (action) {
               case 0:
                  player.setData(
                     CloverAttachments.ROLL_STAGE, new RaceRollProgress(RaceRollRules.next(stage), StatRules.rollRace(CloverStats.table(), roll), "")
                  );
                  break;
               case 1:
                  player.setData(
                     CloverAttachments.ROLL_STAGE,
                     new RaceRollProgress(RaceRollRules.next(stage), progress.race(), StatRules.rollClass(CloverStats.table(), progress.race(), roll))
                  );
                  break;
               default:
                  CloverStats.enter(player, new StatRules.Roll(progress.race(), progress.cls()));
                  player.setData(CloverAttachments.ROLL_STAGE, RaceRollProgress.NONE);
                  release(player);
                  NeoForge.EVENT_BUS.post(new CloverRollCompleteEvent(player));
            }
         }

         send(player);
      }
   }

   private static void send(ServerPlayer player) {
      int stage = stage(player);
      RaceRollProgress progress = (RaceRollProgress)player.getData(CloverAttachments.ROLL_STAGE);
      PlayerStats stats = CloverStats.stats(player);
      boolean done = stage == 3;
      PacketDistributor.sendToPlayer(
         player, new RaceRollStatePayload((byte)stage, done ? stats.race() : progress.race(), done ? stats.cls() : progress.cls()), new CustomPacketPayload[0]
      );
   }

   private static void onTick(Post event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         if (!held(player)) {
            if (ANCHORS.containsKey(player)) {
               player.setData(CloverAttachments.ROLL_STAGE, RaceRollProgress.NONE);
               release(player);
               send(player);
            }
         } else {
            player.stopRiding();
            lock(player, Attributes.MOVEMENT_SPEED);
            lock(player, Attributes.JUMP_STRENGTH);
            CloverRaceRoll.Anchor anchor = ANCHORS.get(player);
            Vec3 drift = anchor == null ? Vec3.ZERO : player.position().subtract(anchor.feet);
            double up = Math.max(0.0, drift.y);
            double side = drift.horizontalDistance();
            if (anchor != null && anchor.level == player.level().dimension() && !(side > 8.0) && !(up > 8.0)) {
               Vec3 feet = new Vec3(anchor.feet.x, Math.min(anchor.feet.y, player.getY()), anchor.feet.z);
               ANCHORS.put(player, new CloverRaceRoll.Anchor(anchor.level, feet));
               if (side > 0.75 || up > 0.75) {
                  player.connection.teleport(new PositionMoveRotation(feet, Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT));
               }
            } else {
               ANCHORS.put(player, new CloverRaceRoll.Anchor(player.level().dimension(), player.position()));
            }
         }
      }
   }

   private static void lock(ServerPlayer player, Holder<Attribute> attribute) {
      AttributeInstance instance = player.getAttribute(attribute);
      if (instance != null && !instance.hasModifier(HOLD)) {
         instance.addTransientModifier(new AttributeModifier(HOLD, -1.0, Operation.ADD_MULTIPLIED_TOTAL));
      }
   }

   private static void release(ServerPlayer player) {
      ANCHORS.remove(player);

      for (Holder<Attribute> attribute : List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH)) {
         AttributeInstance instance = player.getAttribute(attribute);
         if (instance != null) {
            instance.removeModifier(HOLD);
         }
      }
   }

   private record Anchor(ResourceKey<Level> level, Vec3 feet) {
   }
}
