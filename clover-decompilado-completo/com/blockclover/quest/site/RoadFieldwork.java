package com.blockclover.quest.site;

import com.blockclover.network.FarmMotionPayload;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class RoadFieldwork {
   private static final String FOREST = "journey/forest_kin";
   private static final String WASHOUT = "journey/washout_cart";
   private static final String MILL = "journey/copperwood_watermill";
   private static final String PORTAL = "journey/west_portal";
   private static final RoadFieldwork.Rules RULES;
   private static final Map<UUID, RoadFieldwork.Field> FIELDS;

   private RoadFieldwork() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(RoadFieldwork::died);
      NeoForge.EVENT_BUS
         .addListener(
            event -> {
               if (event.getHand() == InteractionHand.MAIN_HAND
                  && event.getEntity() instanceof ServerPlayer player
                  && event.getTarget() instanceof CloverBeast beast
                  && player.getUUID().equals(beast.storyOwner())
                  && player.distanceToSqr(beast) <= 12.0
                  && beast.isAlive()
                  && !player.isSpectator()) {
                  String step = beast.npcId().equals("road_lost_pup") ? "search" : (beast.npcId().equals("road_wolf_parent") ? "reunion" : "");
                  if (!step.isEmpty() && QuestService.roadAction(player, "journey/forest_kin", step)) {
                     tick(player);
                     event.setCancellationResult(InteractionResult.SUCCESS);
                     event.setCanceled(true);
                  }
               }
            }
         );
      NeoForge.EVENT_BUS
         .addListener(
            event -> {
               if (event.getHand() == InteractionHand.MAIN_HAND
                  && event.getEntity() instanceof ServerPlayer player
                  && player.level().dimension() == HageWorld.LEVEL
                  && !player.isSpectator()) {
                  QuestData.Step step = QuestService.currentStep(player, "journey/west_portal");
                  if (step != null && step.id.equals("rubble")) {
                     Vec3 at = SiteGround.place(player.level(), step.place);
                     if (at != null
                        && Vec3.atCenterOf(event.getPos()).distanceToSqr(at) < 49.0
                        && player.position().distanceToSqr(at) < 49.0
                        && QuestService.roadAction(player, "journey/west_portal", step.id)) {
                        event.setCancellationResult(InteractionResult.SUCCESS);
                        event.setCanceled(true);
                     }
                  }
               }
            }
         );
   }

   static void clear(ServerPlayer player) {
      clearCarry(player);
      RoadFieldwork.Field f = FIELDS.remove(player.getUUID());
      if (f != null) {
         if (f.mining >= 0L) {
            motion(player, 0, -1L);
         }

         f.discard();
      }
   }

   private static void clearCarry(ServerPlayer player) {
      if ((Integer)player.getData(CloverAttachments.CARRIED_PUP) != 0) {
         player.setData(CloverAttachments.CARRIED_PUP, 0);
      }
   }

   static void stop() {
      FIELDS.values().forEach(RoadFieldwork.Field::discard);
      FIELDS.clear();
   }

   @Nullable
   public static Vec3 guide(ServerPlayer player, String quest, String stepId) {
      if (!"journey/forest_kin".equals(quest) && !"journey/washout_cart".equals(quest) && !"journey/copperwood_watermill".equals(quest)) {
         return null;
      } else {
         RoadFieldwork.Field f = FIELDS.get(player.getUUID());
         if (f != null && stepId.equals(f.step) && !stepId.equals("hunter")) {
            Stream<DrillProp> props = f.props.values().stream().filter(p -> p.isAlive() && !p.isRemoved());
            Optional<DrillProp> pickup = props.min(Comparator.comparingDouble(player::distanceToSqr));
            if (pickup.isPresent()) {
               return pickup.get().position();
            } else {
               String npc = switch (stepId) {
                  case "search" -> "road_lost_pup";
                  case "reunion" -> "road_wolf_parent";
                  case "hunt", "resumeHunt" -> "road_deer";
                  default -> "";
               };
               return npc.isEmpty()
                  ? null
                  : f.animals
                     .stream()
                     .filter(a -> a.isAlive() && a.npcId().equals(npc))
                     .min(Comparator.comparingDouble(player::distanceToSqr))
                     .<Vec3>map(Entity::position)
                     .orElse(null);
            }
         } else {
            return null;
         }
      }
   }

   static void tick(ServerPlayer player) {
      QuestData.Step step = QuestService.currentStep(player, "journey/copperwood_watermill");
      if (step == null) {
         step = QuestService.currentStep(player, "journey/washout_cart");
      }

      if (step == null) {
         step = QuestService.currentStep(player, "journey/forest_kin");
      }

      boolean returned = step != null && step.id.equals("return") && on(player, "journey/forest_kin", "return");
      if (step != null && (returned || List.of("search", "reunion", "gather", "hunt", "hunter", "resumeHunt", "clearing").contains(step.id))) {
         Vec3 anchor = SiteGround.place(player.level(), returned ? "road_forest_parent" : step.place);
         if (anchor != null && (step.id.equals("reunion") || !(player.distanceToSqr(anchor) > (returned ? 676 : 9216)))) {
            RoadFieldwork.Field field = FIELDS.computeIfAbsent(player.getUUID(), id -> new RoadFieldwork.Field());
            if (!field.step.equals(step.id)) {
               clearCarry(player);
               if (field.mining >= 0L) {
                  motion(player, 0, -1L);
               }

               field.discard();
               field.step = step.id;
            }

            field.props.values().removeIf(Entity::isRemoved);
            field.animals.removeIf(beast -> !beast.isAlive());
            QuestState state = QuestService.state(player);
            String var6 = step.id;
            switch (var6) {
               case "search":
               case "reunion":
               case "return":
                  wolves(player, field, anchor, step.id);
                  break;
               case "clearing":
                  for (int i = 0; i < RULES.cargo.size(); i++) {
                     if ((state.roadCargoReserved & ~state.roadCargoCollected & 1 << i) != 0) {
                        prop(player, field, i, cargoKind(i), anchor.add(i - 1, 0.0, 1.0));
                     }
                  }

                  if (state.roadCargoCollected == (1 << RULES.cargo.size()) - 1) {
                     QuestService.roadAction(player, "journey/washout_cart", "clearing");
                  }
                  break;
               case "gather":
                  DrillProp ore = prop(player, field, 0, DrillProp.Kind.ORE, anchor);
                  if (field.mining < 0L || ore == null) {
                     return;
                  }

                  if (player.distanceToSqr(ore) > 25.0) {
                     field.mining = -1L;
                     motion(player, 0, -1L);
                  } else if (player.level().getGameTime() - field.mining >= RULES.mineTicks) {
                     field.mining = field.mining + RULES.mineTicks;

                     for (int ix = 0; ix < RULES.ironYield; ix++) {
                        QuestService.roadAction(player, "journey/copperwood_watermill", "gather");
                     }

                     int count = state.quests.get("journey/copperwood_watermill").count;
                     if (QuestService.currentStep(player, "journey/copperwood_watermill").id.equals("gather")) {
                        motion(player, count / RULES.ironYield, field.mining);
                     } else {
                        field.mining = -1L;
                        motion(player, 0, -1L);
                     }
                  }
                  break;
               default:
                  for (int ix = state.roadMeatCollected; ix < state.roadMeatDropped; ix++) {
                     prop(player, field, ix, DrillProp.Kind.MEAT, anchor.add(ix % 3 - 1, 0.0, 2.0));
                  }

                  if (step.id.equals("resumeHunt") && state.roadMeatCollected >= RULES.meatRequired) {
                     QuestService.roadAction(player, "journey/copperwood_watermill", step.id);
                  } else if (!step.id.equals("hunter")) {
                     deer(player, field, anchor);
                  }
            }

            for (DrillProp drop : List.copyOf(field.props.values())) {
               if (drop.kind() != DrillProp.Kind.ORE && player.distanceToSqr(drop) < 2.25) {
                  use(player, drop);
               }
            }
         } else {
            clear(player);
         }
      } else {
         if (FIELDS.containsKey(player.getUUID())) {
            clear(player);
         }
      }
   }

   private static void wolves(ServerPlayer p, RoadFieldwork.Field field, Vec3 at, String step) {
      if (p.distanceToSqr(at) < 2304.0) {
         questWolf(p, field, at, step.equals("search") ? "road_lost_pup" : "road_wolf_parent", step.equals("search"));
      }

      if (step.equals("reunion")) {
         CloverBeast pup = questWolf(p, field, CloverBeast.carryPosition(p), "road_carried_pup", true);
         if (pup != null && (Integer)p.getData(CloverAttachments.CARRIED_PUP) != pup.getId()) {
            p.setData(CloverAttachments.CARRIED_PUP, pup.getId());
         }
      } else if (step.equals("return")) {
         questWolf(p, field, at.add(0.9, 0.0, 0.65), "road_returned_pup", true);
      }
   }

   @Nullable
   private static CloverBeast questWolf(ServerPlayer p, RoadFieldwork.Field field, Vec3 at, String id, boolean small) {
      for (CloverBeast wolf : field.animals) {
         if (wolf.npcId().equals(id)) {
            return wolf;
         }
      }

      CloverBeast wolfx = animal(p, field, at, false, id);
      if (wolfx != null) {
         wolfx.setInvulnerable(true);
         wolfx.setNoAi(true);
         if (small) {
            wolfx.getAttribute(Attributes.SCALE).setBaseValue(0.48);
         }
      }

      return wolfx;
   }

   @Nullable
   private static CloverBeast animal(ServerPlayer p, RoadFieldwork.Field f, Vec3 at, boolean deer, String id) {
      boolean carried = id.equals("road_carried_pup");
      Vec3 ground = carried ? at : SiteGround.near(p.level(), at);
      if (ground == null) {
         return null;
      } else {
         CloverBeast beast = new CloverBeast((EntityType<? extends CloverBeast>)(deer ? CloverNpcs.DEER : CloverNpcs.WOLF).get(), p.level());
         beast.setStoryOwner(p.getUUID());
         beast.setNpc(id);
         beast.setTransientSpawn(true);
         beast.setPersistenceRequired();
         beast.snapTo(ground.x, ground.y, ground.z, p.getRandom().nextFloat() * 360.0F, 0.0F);
         if (carried) {
            beast.carryBy(p);
         }

         if (!p.level().addFreshEntity(beast)) {
            return null;
         } else {
            f.animals.add(beast);
            return beast;
         }
      }
   }

   private static void deer(ServerPlayer player, RoadFieldwork.Field field, Vec3 at) {
      if (field.animals.size() < 3) {
         RandomSource rng = player.getRandom();
         animal(player, field, at.add(rng.nextInt(17) - 8, 0.0, rng.nextInt(17) - 8), true, "road_deer");
      }

      for (CloverBeast beast : field.animals) {
         Vec3 away = beast.position().subtract(player.position()).multiply(1.0, 0.0, 1.0);
         if (!(away.lengthSqr() > 121.0) || !(beast.distanceToSqr(at) < 900.0)) {
            Vec3 goal = beast.distanceToSqr(at) > 900.0 ? at : beast.position().add(away.normalize().scale(9.0));
            Vec3 stand = SiteGround.near(player.level(), goal, 4);
            if (stand != null) {
               beast.getNavigation().moveTo(stand.x, stand.y, stand.z, 1.3);
            }
         }
      }
   }

   private static void died(LivingDeathEvent e) {
      if (e.getEntity() instanceof CloverBeast deer
         && deer.npcId().equals("road_deer")
         && e.getSource().getEntity() instanceof ServerPlayer player
         && player.getUUID().equals(deer.storyOwner())) {
         QuestData.Step step = QuestService.currentStep(player, "journey/copperwood_watermill");
         RoadFieldwork.Field f = FIELDS.get(player.getUUID());
         if (step != null && f != null && f.animals.remove(deer) && (step.id.equals("hunt") || step.id.equals("resumeHunt"))) {
            QuestState state = QuestService.state(player);
            if (state.roadMeatDropped < RULES.meatRequired && player.getRandom().nextDouble() < RULES.meatChance) {
               int slot = state.roadMeatDropped++;
               prop(player, f, slot, DrillProp.Kind.MEAT, deer.position());
            }

            if (step.id.equals("hunt")) {
               QuestService.roadAction(player, "journey/copperwood_watermill", "hunt");
            } else {
               QuestService.saveRoadState(player);
            }
         }
      }
   }

   private static DrillProp.Kind cargoKind(int slot) {
      return RULES.cargo.get(slot).equals("wheel") ? DrillProp.Kind.WHEEL : DrillProp.Kind.GOODS;
   }

   public static boolean hasCargo(ServerPlayer player, int slot) {
      QuestState state = QuestService.state(player);
      return state != null && slot >= 0 && slot < RULES.cargo.size() && (state.roadCargoReserved & 1 << slot) != 0;
   }

   public static boolean banditFell(ServerPlayer player, int slot, Vec3 at) {
      if (hasCargo(player, slot)) {
         return true;
      } else {
         QuestData.Step step = QuestService.currentStep(player, "journey/washout_cart");
         if (step != null && step.id.equals("clearing") && slot >= 0 && slot < RULES.cargo.size() && !(player.getRandom().nextDouble() >= RULES.cargoChance)) {
            QuestService.state(player).roadCargoReserved |= 1 << slot;
            RoadFieldwork.Field f = FIELDS.computeIfAbsent(player.getUUID(), id -> new RoadFieldwork.Field());
            prop(player, f, slot, cargoKind(slot), at);
            QuestService.saveRoadState(player);
            return true;
         } else {
            return false;
         }
      }
   }

   @Nullable
   private static DrillProp prop(ServerPlayer p, RoadFieldwork.Field f, int slot, DrillProp.Kind kind, Vec3 at) {
      DrillProp existing = f.props.get(slot);
      if (existing != null && !existing.isRemoved()) {
         return existing;
      } else {
         Vec3 pos = SiteGround.near(p.level(), at);
         if (pos == null) {
            return null;
         } else {
            DrillProp prop = new DrillProp((EntityType<? extends DrillProp>)QuestSites.PROPS.get(kind).get(), p.level());
            prop.setOwner(p.getUUID());
            prop.setSpot(slot);
            prop.snapTo(pos.x, pos.y, pos.z, 0.0F, 0.0F);
            if (!p.level().addFreshEntity(prop)) {
               return null;
            } else {
               f.props.put(slot, prop);
               return prop;
            }
         }
      }
   }

   static void use(ServerPlayer p, DrillProp prop) {
      RoadFieldwork.Field f = FIELDS.get(p.getUUID());
      if (f != null
         && p.isAlive()
         && !p.isSpectator()
         && !prop.isRemoved()
         && p.getUUID().equals(prop.owner())
         && f.props.containsValue(prop)
         && !(p.distanceToSqr(prop) > 25.0)) {
         QuestState state = QuestService.state(p);
         if (prop.kind() == DrillProp.Kind.ORE && on(p, "journey/copperwood_watermill", "gather")) {
            if (f.mining < 0L) {
               f.mining = p.level().getGameTime();
               motion(p, state.quests.get("journey/copperwood_watermill").count / RULES.ironYield, f.mining);
            }
         } else {
            if (prop.kind() != DrillProp.Kind.MEAT
               || !on(p, "journey/copperwood_watermill", "hunt")
                  && !on(p, "journey/copperwood_watermill", "hunter")
                  && !on(p, "journey/copperwood_watermill", "resumeHunt")) {
               if (prop.kind() != DrillProp.Kind.WHEEL && prop.kind() != DrillProp.Kind.GOODS || !on(p, "journey/washout_cart", "clearing")) {
                  return;
               }

               state.roadCargoCollected = state.roadCargoCollected | 1 << prop.spot();
               f.props.remove(prop.spot());
            } else {
               if (state.roadMeatCollected >= state.roadMeatDropped) {
                  return;
               }

               int oldest = state.roadMeatCollected++;
               DrillProp first = f.props.remove(oldest);
               if (first != null && first != prop) {
                  first.setSpot(prop.spot());
                  f.props.put(prop.spot(), first);
               } else {
                  f.props.remove(prop.spot());
               }
            }

            prop.discard();
            p.level().playSound(null, p.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.5F, 1.0F);
            QuestService.saveRoadState(p);
         }
      }
   }

   private static boolean on(ServerPlayer p, String mission, String id) {
      QuestData.Step step = QuestService.currentStep(p, mission);
      return step != null && id.equals(step.id);
   }

   private static void motion(ServerPlayer p, int stage, long start) {
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(
         p,
         new FarmMotionPayload(p.getId(), "copperroot", "iron", start < 0L ? "" : "mine", stage, RULES.targets, start, RULES.mineTicks),
         new CustomPacketPayload[0]
      );
   }

   static {
      try (InputStreamReader source = new InputStreamReader(
            Objects.requireNonNull(RoadFieldwork.class.getResourceAsStream("/blockclover/road_fieldwork.json")), StandardCharsets.UTF_8
         )) {
         RULES = (RoadFieldwork.Rules)new Gson().fromJson(source, RoadFieldwork.Rules.class);
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }

      FIELDS = new HashMap<>();
   }

   private static final class Field {
      final Map<Integer, DrillProp> props = new HashMap<>();
      final List<CloverBeast> animals = new ArrayList<>();
      String step = "";
      long mining = -1L;

      void discard() {
         this.props.values().forEach(Entity::discard);
         this.animals.forEach(Entity::discard);
         this.props.clear();
         this.animals.clear();
         this.mining = -1L;
      }
   }

   private record Rules(int mineTicks, int ironYield, int targets, int meatRequired, double meatChance, double cargoChance, List<String> cargo) {
   }
}
