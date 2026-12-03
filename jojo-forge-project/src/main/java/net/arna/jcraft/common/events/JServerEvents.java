package net.arna.jcraft.common.events;

import com.jcraft_eoe.jjbacosplay.CosplayItem;
import dev.architectury.event.CompoundEventResult;
import dev.architectury.event.EventResult;
import dev.architectury.platform.Platform;
import dev.architectury.registry.registries.RegistrySupplier;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import it.unimi.dsi.fastutil.objects.Object2IntMap.Entry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.attack.moves.BlockMarkerMove;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.component.living.CommonVampireComponent;
import net.arna.jcraft.api.registry.JBlockRegistry;
import net.arna.jcraft.api.registry.JDimensionRegistry;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.registry.JSpecTypeRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.api.spec.SpecType;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.common.block.CoffinBlock;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.data.AttackerDataLoader;
import net.arna.jcraft.common.entity.StandMeteorEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.item.AuMockItem;
import net.arna.jcraft.common.item.RewindMockItem;
import net.arna.jcraft.common.item.StandDiscItem;
import net.arna.jcraft.common.marker.BlockMarkerMoves;
import net.arna.jcraft.common.network.s2c.AttackerDataPacket;
import net.arna.jcraft.common.saveddata.ExclusiveStandsData;
import net.arna.jcraft.common.system.GunAiming;
import net.arna.jcraft.common.tickable.FrameDataRequests;
import net.arna.jcraft.common.tickable.JEnemies;
import net.arna.jcraft.common.tickable.MagneticFields;
import net.arna.jcraft.common.tickable.PastDimensions;
import net.arna.jcraft.common.tickable.PeacemakerReload;
import net.arna.jcraft.common.tickable.RazorCoughs;
import net.arna.jcraft.common.tickable.Revivables;
import net.arna.jcraft.common.tickable.RevolverFire;
import net.arna.jcraft.common.tickable.Timestops;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.DashData;
import net.arna.jcraft.common.util.EntityInterest;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.mixin_logic.EntityAddon;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EquipmentSlot.Type;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.Level.ExplosionInteraction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class JServerEvents {
   private static final List<Enchantment> JCRAFT_ARMOR_ENCHANTS = List.of(
      Enchantments.ALL_DAMAGE_PROTECTION, Enchantments.PROJECTILE_PROTECTION, Enchantments.BLAST_PROTECTION, Enchantments.FIRE_PROTECTION, Enchantments.UNBREAKING
   );
   private static final List<List<Item>> EQUIPMENT = List.of(
      List.of(Items.AIR, Items.GOLDEN_BOOTS, Items.CHAINMAIL_BOOTS, Items.IRON_BOOTS, Items.DIAMOND_BOOTS, Items.NETHERITE_BOOTS),
      List.of(Items.AIR, Items.GOLDEN_LEGGINGS, Items.CHAINMAIL_LEGGINGS, Items.IRON_LEGGINGS, Items.DIAMOND_LEGGINGS, Items.NETHERITE_LEGGINGS),
      List.of(Items.AIR, Items.GOLDEN_CHESTPLATE, Items.CHAINMAIL_CHESTPLATE, Items.IRON_CHESTPLATE, Items.DIAMOND_CHESTPLATE, Items.NETHERITE_CHESTPLATE),
      List.of(Items.AIR, Items.GOLDEN_HELMET, Items.CHAINMAIL_HELMET, Items.IRON_HELMET, Items.DIAMOND_HELMET, Items.NETHERITE_HELMET)
   );
   private static final List<ArmorMaterial> VANILLA_MATERIAL = Arrays.asList(ArmorMaterials.values());
   private static final List<List<CosplayItem<?>>> COSPLAY = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());

   public static void finishLoading(MinecraftServer server) {
      JCraft.auWorld = server.getLevel(JDimensionRegistry.AU_DIMENSION_KEY);
      JCraft.setExclusiveStandsData(ExclusiveStandsData.fromDefaultFile(server));
      if (Platform.isModLoaded("jjbacosplay")) {
         for (CosplayItem<?> cosplay : CosplayItem.all()) {
            switch (cosplay.getSlot()) {
               case HELMET:
                  COSPLAY.get(3).add(cosplay);
                  break;
               case CHESTPLATE:
                  COSPLAY.get(2).add(cosplay);
                  break;
               case LEGGINGS:
                  COSPLAY.get(1).add(cosplay);
                  break;
               case BOOTS:
                  COSPLAY.get(0).add(cosplay);
            }
         }
      }
   }

   public static void saveExclusives(MinecraftServer server) {
      if (JCraft.getExclusiveStandsData() != null) {
         JCraft.getExclusiveStandsData().saveToDefaultFile(server);
      }
   }

   public static AABB createBurstHitbox(Vec3 pPos) {
      Vec3 min = pPos.subtract(2.0, 2.0, 2.0);
      Vec3 max = pPos.add(2.0, 2.0, 2.0);
      return new AABB(min, max);
   }

   public static void serverPostTick(MinecraftServer server) {
      if (JCraft.preloadLockTicks > 0) {
         JCraft.preloadLockTicks--;
      }

      RevolverFire.tick(server);
      PeacemakerReload.tick(server);
      PastDimensions.tick(server);
      Timestops.tick(server);
      Revivables.tick(server);
      JEnemies.tick();
      FrameDataRequests.tick();
      MagneticFields.tick();
      RazorCoughs.tick();

      for (ServerPlayer player : JUtils.all(server)) {
         if (player != null && player.isAlive() && player.getLastHurtByMob() != null) {
            JComponentPlatformUtils.getMiscData(player).startDamageTimer();
         }
      }

      Object2IntMap<LivingEntity> newBurstTimers = new Object2IntOpenHashMap();
      ObjectIterator var21 = JCraft.burstTimers.object2IntEntrySet().iterator();

      while (var21.hasNext()) {
         Entry<LivingEntity> burst = (Entry<LivingEntity>)var21.next();
         LivingEntity playerx = (LivingEntity)burst.getKey();
         burst.setValue(burst.getIntValue() - 1);
         int newVal = burst.getIntValue();
         Set<Entity> filter = new HashSet<>();
         filter.add(playerx);
         if (playerx.isVehicle()) {
            filter.addAll(playerx.getPassengers());
         }

         if (newVal > 0) {
            newBurstTimers.put(playerx, newVal);
         } else {
            playerx.removeEffect((MobEffect)JStatusRegistry.DAZED.get());
            JCraft.stun(playerx, 10, 1);
            Vec3 pPos = playerx.getEyePosition();
            AABB burstHitbox = createBurstHitbox(pPos);
            List<? extends Entity> toPush = playerx.level().getEntitiesOfClass(Entity.class, burstHitbox, EntitySelector.LIVING_ENTITY_STILL_ALIVE.and(e -> !filter.contains(e)));
            JUtils.displayHitbox(playerx.level(), burstHitbox);

            for (Entity ent : toPush) {
               Vec3 awayVector = ent.position().subtract(pPos).normalize();
               boolean pushAway = true;
               if (ent instanceof StandEntity<?, ?> stand) {
                  if (stand.hasUser()) {
                     JCraft.stun(stand.getUser(), 10, 3, playerx);
                     stand.cancelMove();
                  }
               } else if (ent.getFirstPassenger() instanceof StandEntity<?, ?> standx) {
                  if (standx.blocking) {
                     pushAway = false;
                  } else if (ent instanceof LivingEntity living) {
                     JCraft.stun(living, 10, 3, playerx);
                     standx.cancelMove();
                  }
               }

               if (pushAway) {
                  JUtils.setVelocity(ent, awayVector.x, awayVector.y / 5.0 + 0.4, awayVector.z);
               }
            }
         }
      }

      JCraft.burstTimers.clear();
      JCraft.burstTimers.putAll(newBurstTimers);
      JCraft.pushblockCooldowns.replaceAll((key, value) -> value - 1);

      for (java.util.Map.Entry<LivingEntity, DashData> entry : new HashSet<>(JCraft.dashes.entrySet())) {
         DashData dash = entry.getValue();
         dash.tickDash();
         if (dash.finished) {
            JCraft.dashes.remove(entry.getKey());
         }
      }

      Map<Entity, EntityInterest> entitiesOfInterest = JCraft.getEntitiesOfInterest();
      HashMap<Entity, EntityInterest> newItemsOfInterest = new HashMap<>();
      Iterator var27 = entitiesOfInterest.entrySet().iterator();

      while (true) {
         Entity entity;
         EntityInterest interest;
         boolean saveForNextIteration;
         label118:
         while (true) {
            if (!var27.hasNext()) {
               entitiesOfInterest.clear();
               entitiesOfInterest.putAll(newItemsOfInterest);
               if (AttackerDataLoader.isDirty()) {
                  AttackerDataPacket.send(server.getPlayerList().getPlayers());
                  AttackerDataLoader.setDirty(false);
               }

               return;
            }

            java.util.Map.Entry<Entity, EntityInterest> entityAndInterest = (java.util.Map.Entry<Entity, EntityInterest>)var27.next();
            entity = entityAndInterest.getKey();
            if (entity != null && entity.isAlive()) {
               interest = entityAndInterest.getValue();
               ServerLevel serverWorld = (ServerLevel)entity.level();
               saveForNextIteration = true;
               switch (interest.getType()) {
                  case BLOCK_ATTRACTION:
                     BlockPos attractionBlockPos = interest.getAttractionBlockPos();
                     if (entity.distanceToSqr((double)attractionBlockPos.getX(), (double)attractionBlockPos.getY(), (double)attractionBlockPos.getZ())
                        < 4.0) {
                        boolean mayBreak = AbstractMove.mayBreak(serverWorld, attractionUser(entity), attractionBlockPos, null);
                        dimensionalExplosion(serverWorld, mayBreak, entity);
                        if (mayBreak) {
                           serverWorld.setBlockAndUpdate(attractionBlockPos, Blocks.AIR.defaultBlockState());
                        }
                     } else {
                        BlockPos delta = attractionBlockPos.subtract(entity.blockPosition());
                        Vec3 towardsVel = new Vec3((double)delta.getX(), (double)delta.getY(), (double)delta.getZ()).normalize();
                        entity.push(towardsVel.x, towardsVel.y, towardsVel.z);
                        entity.hurtMarked = true;
                     }
                     break label118;
                  case ITEM_ATTRACTION:
                     if (!(entity instanceof ItemEntity item)) {
                        break;
                     }

                     Iterator var35 = entitiesOfInterest.entrySet().iterator();

                     while (true) {
                        if (!var35.hasNext()) {
                           break label118;
                        }

                        java.util.Map.Entry<Entity, EntityInterest> entityAndInterest2 = (java.util.Map.Entry<Entity, EntityInterest>)var35.next();
                        Entity entity2 = entityAndInterest2.getKey();
                        if (entity2 instanceof ItemEntity item2
                           && entityAndInterest2.getValue().getType() == EntityInterest.ItemInterestType.ITEM_ATTRACTION
                           && item2 != entity
                           && item2.level() == serverWorld
                           && item2.getItem().getItem() == item.getItem().getItem()
                           && item2.distanceToSqr(entity) <= 256.0) {
                           Vec3 converge = item2.position().subtract(entity.position());
                           Vec3 towardsVector = converge.normalize().scale(0.25);
                           entity.push(towardsVector.x, towardsVector.y, towardsVector.z);
                           entity.hurtMarked = true;
                           if ((double)item2.distanceTo(entity) <= 1.0) {
                              Vec3 midPos = item.position().add(item2.position()).scale(0.5);
                              LivingEntity user = attractionUser(item);
                              if (user == null) {
                                 user = attractionUser(item2);
                              }

                              boolean mayBreak = AbstractMove.mayBreak(serverWorld, user, BlockPos.containing(midPos), null);
                              dimensionalExplosion(serverWorld, mayBreak, entity, item2);
                              saveForNextIteration = false;
                           }
                        }
                     }
                  default:
                     saveForNextIteration = false;
                     break label118;
               }
            }
         }

         if (saveForNextIteration) {
            newItemsOfInterest.put(entity, interest);
         }
      }
   }

   @Nullable
   private static LivingEntity attractionUser(Entity entity) {
      if (entity instanceof ItemEntity item && item.getOwner() instanceof LivingEntity owner) {
         return owner;
      }

      return null;
   }

   private static void dimensionalExplosion(ServerLevel serverWorld, boolean griefing, Entity one) {
      dimensionalExplosion(serverWorld, griefing, one, null);
   }

   private static void dimensionalExplosion(ServerLevel serverWorld, boolean griefing, Entity one, @Nullable Entity other) {
      Vec3 midPos = one.position();
      if (other != null) {
         midPos = midPos.add(other.position()).scale(0.5);
         other.discard();
      }

      one.discard();
      Explosion explosion = serverWorld.explode(
         null, midPos.x, midPos.y, midPos.z, 1.0F, griefing ? ExplosionInteraction.BLOCK : ExplosionInteraction.NONE
      );

      for (LivingEntity ent : serverWorld.getEntitiesOfClass(
         LivingEntity.class, new AABB(midPos.add(1.5, 1.5, 1.5), midPos.subtract(1.5, 1.5, 1.5)), EntitySelector.ENTITY_STILL_ALIVE
      )) {
         ent.hurt(explosion.getDamageSource(), 7.0F);
         JCraft.stun(ent, 10, 3);
         ent.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.KNOCKDOWN.get(), 35, 0));
      }
   }

   public static EventResult entityLoad(Entity entity, boolean worldGenSpawned) {
      ServerLevel world = (ServerLevel)entity.level();
      if (entity instanceof ItemEntity item) {
         ItemStack stack = item.getItem();
         if (stack.is((Item)JItemRegistry.ANUBIS.get())) {
            item.setPickUpDelay(0);
            return EventResult.pass();
         }

         if (stack.is((Item)JItemRegistry.FV_REVOLVER.get())) {
            JCraft.markItemOfInterest(item, EntityInterest.itemAttractionInterest((Item)JItemRegistry.FV_REVOLVER.get()));
            return EventResult.pass();
         }

         if (world.dimension().equals(JDimensionRegistry.AU_DIMENSION_KEY)) {
            if (item.getOwner() != null || stack.getItem() instanceof AuMockItem) {
               return EventResult.pass();
            }

            ItemStack mockStack = AuMockItem.createMockStack(stack);
            if (stack.getItem() instanceof BlockItem) {
               mockStack.getOrCreateTag().putIntArray("AttractPos", new int[]{item.getBlockX(), item.getBlockY(), item.getBlockZ()});
            }

            item.setItem(mockStack);
         } else if (stack.getItem() instanceof AuMockItem) {
            CompoundTag stackData = stack.getOrCreateTag();
            if (stackData.contains("AttractPos")) {
               String itemId = stackData.getString("MockItem");
               int[] attractPos = stackData.getIntArray("AttractPos");
               BlockPos attractBlockPos = new BlockPos(attractPos[0], attractPos[1], attractPos[2]);
               if (BuiltInRegistries.ITEM.getKey(world.getBlockState(attractBlockPos).getBlock().asItem()).toString().equals(itemId)) {
                  JCraft.markItemOfInterest(item, EntityInterest.blockAttractionInterest(attractBlockPos));
               }
            } else {
               JCraft.markItemOfInterest(item, EntityInterest.itemAttractionInterest(stack.getItem()));
            }
         }
      }

      if (entity instanceof Mob mob) {
         CommonStandComponent standData = JComponentPlatformUtils.getStandComponent(mob);
         if (!StandTypeUtil.isNone(standData.getType())) {
            JEnemies.add(mob);
            return EventResult.pass();
         }

         if (!mob.getType().is(JTagRegistry.CAN_HAVE_STAND)) {
            return EventResult.pass();
         }

         if (standData.isTagged()) {
            return EventResult.pass();
         }

         if (standData.getType() != null) {
            return EventResult.pass();
         }

         RandomSource random = mob.getRandom();
         GameRules gameRules = world.getGameRules();
         standData.setTagged(true);
         if (!JServerConfig.SPAWNER_STANDS.getValue() && ((EntityAddon)mob).jcraft$isFromSpawner()) {
            return EventResult.pass();
         }

         if (100 - random.nextInt(0, 100) > gameRules.getInt(JCraft.CHANCE_MOB_SPAWNS_WITH_STAND)) {
            return EventResult.pass();
         }

         StandType type = StandTypeUtil.generateStandTypeForMob(gameRules);
         standData.setType(type);
         AttributeInstance followRange = mob.getAttribute(Attributes.FOLLOW_RANGE);
         if (followRange != null) {
            followRange.setBaseValue(Mth.clamp(128.0 * (1.0 + (double)entity.level().getDifficulty().getId()) / 4.0, 10.0, 128.0));
         }

         AttributeInstance movementSpeed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
         if (movementSpeed != null && movementSpeed.getBaseValue() < 0.3) {
            movementSpeed.setBaseValue(0.3);
         }

         if ((double)mob.getMaxHealth() > 100.0) {
            return EventResult.pass();
         }

         NonNullList<ItemStack> handItems = (NonNullList<ItemStack>)mob.getHandSlots();
         if (type == JStandTypeRegistry.SILVER_CHARIOT.get() && random.nextInt(5) == 4) {
            handItems.set(0, new ItemStack((ItemLike)JItemRegistry.ANUBIS.get()));
         }

         if ((float)random.nextInt(0, 100) <= 100.0F * JServerConfig.STAND_ARROW_SPAWN_RATE.getValue()) {
            handItems.set(1, new ItemStack((ItemLike)JItemRegistry.STAND_ARROW.get()));
            mob.setDropChance(EquipmentSlot.OFFHAND, 100.0F);
         }

         armorMob(mob);
         JEnemies.add(mob);
      }

      return EventResult.pass();
   }

   public static void armorMob(Mob mob) {
      RandomSource random = mob.getRandom();
      NonNullList<ItemStack> armorItems = (NonNullList<ItemStack>)mob.getArmorSlots();
      ItemStack itemStack = null;
      int baseArmorLevel = random.nextInt(1, 6);
      int enchantsSize = JCRAFT_ARMOR_ENCHANTS.size();

      for (int slot = 0; slot < 4; slot++) {
         int armorLevel = 0;
         int diamondLevel = 4;
         if (Platform.isModLoaded("jjbacosplay")) {
            List<CosplayItem<?>> slottedCosplay = COSPLAY.get(slot);
            if (!slottedCosplay.isEmpty()) {
               boolean goldPreferred = mob.getType().is(JTagRegistry.PREFERS_GOLD_DRIP);
               CosplayItem<?> randomCosplay = slottedCosplay.get(random.nextInt(slottedCosplay.size()));
               ArmorItem selected = goldPreferred && randomCosplay.get(ArmorMaterials.GOLD) != null
                  ? (ArmorItem)randomCosplay.get(ArmorMaterials.GOLD).get()
                  : (ArmorItem)JUtils.chooseRandom(random, randomCosplay.getAll()).get();
               itemStack = new ItemStack(selected);
               if (VANILLA_MATERIAL.contains(selected.getMaterial())) {
                  armorLevel = ((ArmorMaterials)selected.getMaterial()).ordinal();
               } else {
                  armorLevel = 4;
               }
            }
         } else {
            armorLevel = baseArmorLevel + random.nextInt(-1, 1);
            itemStack = new ItemStack((ItemLike)EQUIPMENT.get(slot).get(armorLevel));
         }

         if (itemStack != null) {
            Enchantment enchantment = JCRAFT_ARMOR_ENCHANTS.get(random.nextInt(enchantsSize));
            itemStack.enchant(enchantment, enchantment.getMaxLevel());
            armorItems.set(slot, itemStack);
            if (armorLevel >= 4) {
               mob.setDropChance(EquipmentSlot.byTypeAndIndex(Type.ARMOR, slot), 0.0F);
            }
         }
      }
   }

   public static EventResult rightClickBlock(Player player, InteractionHand hand, BlockPos blockPos, Direction direction) {
      if (!JUtils.canAct(player)) {
         return EventResult.interruptFalse();
      } else {
         StandEntity<?, ?> stand = JUtils.getStand(player);
         return stand != null && stand.isRemoteAndControllable() ? EventResult.interruptFalse() : EventResult.pass();
      }
   }

   public static EventResult leftClickBlock(Player player, InteractionHand hand, BlockPos blockPos, Direction direction) {
      if (!JUtils.canAct(player)) {
         return EventResult.interruptFalse();
      } else {
         StandEntity<?, ?> stand = JUtils.getStand(player);
         return stand != null && stand.isRemoteAndControllable() ? EventResult.interruptFalse() : EventResult.pass();
      }
   }

   public static CompoundEventResult<ItemStack> rightClick(Player player, InteractionHand hand) {
      ItemStack stack = player.getItemInHand(hand);
      return !JUtils.canAct(player) ? CompoundEventResult.interruptFalse(stack) : CompoundEventResult.pass();
   }

   public static EventResult death(LivingEntity living, DamageSource source) {
      if (living.level() instanceof ServerLevel serverWorld) {
         if (living instanceof ServerPlayer serverPlayer) {
            GameRules gameRules = serverWorld.getGameRules();
            if (gameRules.getBoolean(JCraft.DROP_STAND_AS_DISC)) {
               CommonStandComponent standData = JComponentPlatformUtils.getStandComponent(living);
               StandType standType = standData.getType();
               if (standType != null && standType != JStandTypeRegistry.NONE.get()) {
                  int skin = Math.max(0, Math.min(standData.getSkin(), standType.getData().getInfo().getSkinCount() - 1));
                  ItemStack disc = StandDiscItem.createDiscStack(standType, skin, true);
                  Containers.dropItemStack(serverWorld, living.getX(), living.getY(), living.getZ(), disc);
               }

               standData.setTypeAndSkin((StandType)JStandTypeRegistry.NONE.get(), 0, false);
            } else if (!gameRules.getBoolean(JCraft.KEEP_STAND)) {
               JComponentPlatformUtils.getStandComponent(living).setTypeAndSkin((StandType)JStandTypeRegistry.NONE.get(), 0, false);
            }

            if (!gameRules.getBoolean(JCraft.KEEP_SPEC)) {
               JComponentPlatformUtils.getSpecData(serverPlayer).setType((SpecType)JSpecTypeRegistry.NONE.get());
            }

            if (source.getEntity() instanceof LivingEntity killer) {
               if (serverPlayer.getId() == killer.getId()) {
                  return EventResult.pass();
               }

               JComponentPlatformUtils.getCooldowns(killer).clear(CooldownType.COMBO_BREAKER);
               boolean killVampirism = JServerConfig.KILL_VAMPIRISM.getValue();
               if (killVampirism) {
                  if (killer instanceof ServerPlayer killerPlayer) {
                     killerPlayer.getFoodData().eat(20, 20.0F);
                     CommonVampireComponent vampireComponent = JComponentPlatformUtils.getVampirism(killerPlayer);
                     if (vampireComponent.isVampire()) {
                        vampireComponent.setBlood(20.0F);
                     }
                  }

                  killer.setHealth(killer.getMaxHealth());
               }
            }
         }

         Revivables.addRevivable(living.getType(), living.position(), serverWorld.dimension());
      }

      return EventResult.pass();
   }

   public static EventResult hurt(LivingEntity entity, DamageSource source, float damage) {
      if (damage < 0.01F) {
         return EventResult.pass();
      } else {
         if (entity.level() instanceof ServerLevel serverWorld) {
            maybeLaunch(entity, source, serverWorld, entity.getEffect((MobEffect)JStatusRegistry.DAZED.get()), source.getEntity());
         }

         return EventResult.pass();
      }
   }

   public static void maybeLaunch(LivingEntity entity, DamageSource source, ServerLevel serverWorld, MobEffectInstance stun, Entity attacker) {
      if (stun != null && stun.getAmplifier() != 2) {
         boolean toLaunch = false;
         boolean projectileAttack = false;
         if (attacker instanceof LivingEntity living) {
            projectileAttack = source.is(DamageTypeTags.IS_PROJECTILE);
            boolean hasWeapon = projectileAttack;
            if (!projectileAttack) {
               hasWeapon = !living.getMainHandItem().getAttributeModifiers(EquipmentSlot.MAINHAND).isEmpty();
            }

            toLaunch = hasWeapon;
         }

         if (source.is(DamageTypes.EXPLOSION)) {
            toLaunch = true;
         }

         if (toLaunch) {
            int duration = stun.getDuration() / 3;
            entity.removeEffect((MobEffect)JStatusRegistry.DAZED.get());
            JCraft.stun(entity, duration, 3, attacker);
            Vec3i upVec = GravityChangerAPI.getGravityDirection(entity).getNormal();
            Vec3 upVecD = new Vec3((double)(-upVec.getX()) / 3.0, (double)(-upVec.getY()) / 3.0, (double)(-upVec.getZ()) / 3.0);
            Vec3 sourcePos = source.getSourcePosition();
            if (sourcePos == null) {
               sourcePos = new Vec3(entity.getRandom().nextGaussian(), entity.getRandom().nextGaussian(), entity.getRandom().nextGaussian())
                  .add(entity.position())
                  .subtract(upVecD);
            }

            Vec3 knockback = entity.position().subtract(sourcePos).normalize().add(upVecD);
            GravityChangerAPI.setWorldVelocity(entity, knockback);
            entity.hurtMarked = true;
            JCraft.createParticle(
               serverWorld,
               entity.getX() - (double)upVec.getX(),
               entity.getY() - (double)upVec.getY(),
               entity.getZ() - (double)upVec.getZ(),
               projectileAttack ? JParticleType.STUN_PIERCE : JParticleType.STUN_SLASH
            );
         }
      }
   }

   public static InteractionResult allowSleep(Player player, BlockPos sleepingPos) {
      if (player.level() instanceof ServerLevel serverWorld && serverWorld.getBlockState(sleepingPos).is((Block)JBlockRegistry.COFFIN_BLOCK.get())) {
         return serverWorld.isDay() ? InteractionResult.SUCCESS : InteractionResult.FAIL;
      }

      return InteractionResult.PASS;
   }

   public static InteractionResult allowBed(Entity entity, BlockPos sleepingPos, BlockState state, boolean b) {
      if (state.is((Block)JBlockRegistry.COFFIN_BLOCK.get()) && entity instanceof ServerPlayer serverPlayer) {
         return serverPlayer.isSleepingLongEnough() ? InteractionResult.FAIL : InteractionResult.SUCCESS;
      } else {
         return InteractionResult.PASS;
      }
   }

   public static Direction modifySleepingDirection(Entity entity, BlockPos sleepingPos, Direction sleepingDirection) {
      BlockState state = entity.level().getBlockState(sleepingPos);
      return state.is((Block)JBlockRegistry.COFFIN_BLOCK.get()) ? (Direction)state.getValue(CoffinBlock.FACING) : sleepingDirection;
   }

   public static void stopSleeping(Entity entity, BlockPos sleepingPos) {
      if (entity instanceof ServerPlayer serverPlayer && serverPlayer.isSleepingLongEnough() && serverPlayer.level() instanceof ServerLevel serverWorld) {
         BlockState state = serverWorld.getBlockState(sleepingPos);
         if (state.is((Block)JBlockRegistry.COFFIN_BLOCK.get())) {
            if (serverWorld.sleepStatus.areEnoughSleeping(serverWorld.getGameRules().getInt(GameRules.RULE_PLAYERS_SLEEPING_PERCENTAGE)) && serverWorld.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)) {
               serverWorld.setDayTime(serverWorld.getDayTime() / 24000L * 24000L + 13000L);
            }

            serverWorld.setBlockAndUpdate(sleepingPos, (BlockState)state.setValue(CoffinBlock.OCCUPIED, false));
         }
      }
   }

   public static void serverLevelPostTick(ServerLevel serverLevel) {
      DimensionType dimensionType = serverLevel.dimensionType();
      if (!dimensionType.hasCeiling() && serverLevel.getGameRules().getBoolean(JCraft.FALLING_METEORS)) {
         List<ServerPlayer> players = serverLevel.getPlayers(LivingEntity::isAlive);
         if (!players.isEmpty()) {
            double chance = (double)JServerConfig.METEOR_SPAWN_RATE.getValue() / 100.0 / 20.0;
            if (!(serverLevel.random.nextDouble() >= chance)) {
               ServerPlayer player = players.get(serverLevel.random.nextInt(players.size()));
               Vec3 randomPos = new Vec3(
                  player.getX() + serverLevel.random.nextDouble() * 128.0 - 64.0,
                  (double)Math.min(242, serverLevel.getMaxBuildHeight() - 1),
                  player.getZ() + serverLevel.random.nextDouble() * 128.0 - 64.0
               );
               BlockPos randomBlockPos = BlockPos.containing(randomPos);
               if (serverLevel.isLoaded(randomBlockPos) && serverLevel.getBiome(randomBlockPos).is(JTagRegistry.METEORS_CAN_FALL)) {
                  StandMeteorEntity meteor = new StandMeteorEntity(serverLevel);
                  meteor.setPos(randomPos);
                  serverLevel.addFreshEntity(meteor);
               }
            }
         }
      }
   }

   public static EventResult beforeBlockSet(
      @NonNull BlockPos blockPos, @NonNull BlockState oldBlockState, @NonNull BlockState newBlockState, @NonNull Level level
   ) {
      if (blockPos == null) {
         throw new NullPointerException("blockPos is marked non-null but is null");
      } else if (oldBlockState == null) {
         throw new NullPointerException("oldBlockState is marked non-null but is null");
      } else if (newBlockState == null) {
         throw new NullPointerException("newBlockState is marked non-null but is null");
      } else if (level == null) {
         throw new NullPointerException("level is marked non-null but is null");
      } else if (!level.isClientSide() && (!oldBlockState.is(BlockTags.LEAVES) || !newBlockState.is(BlockTags.LEAVES))) {
         BlockMarkerMoves.mergeQueues();
         BlockMarkerMoves.forEach(move -> move.addBlock(blockPos, oldBlockState, level));
         return EventResult.pass();
      } else {
         return EventResult.pass();
      }
   }

   public static EventResult processBlockLoot(
      @NonNull List<ItemStack> loot, @NonNull BlockState state, @NonNull ServerLevel serverLevel, @NonNull BlockPos pos, @Nullable BlockEntity blockEntity
   ) {
      if (loot == null) {
         throw new NullPointerException("loot is marked non-null but is null");
      } else if (state == null) {
         throw new NullPointerException("state is marked non-null but is null");
      } else if (serverLevel == null) {
         throw new NullPointerException("serverLevel is marked non-null but is null");
      } else if (pos == null) {
         throw new NullPointerException("pos is marked non-null but is null");
      } else if (!JServerConfig.MANDOM_AFFECTS_BLOCKS.getValue()) {
         return EventResult.pass();
      } else {
         Optional<BlockMarkerMove> move = BlockMarkerMoves.findFirst(m -> m.isRecording() && m.isInRange(pos, serverLevel));
         if (move.isEmpty()) {
            return EventResult.pass();
         } else {
            List<ItemStack> modifiedList = new LinkedList<>();

            for (ItemStack stack : loot) {
               if (stack.getItem() instanceof RewindMockItem) {
                  modifiedList.add(stack);
               } else {
                  modifiedList.add(RewindMockItem.createMockStack(stack, move.get()));
               }
            }

            loot.clear();
            loot.addAll(modifiedList);
            return EventResult.pass();
         }
      }
   }

   public static void playerRespawn(ServerPlayer serverPlayer, boolean conqueredEnd) {
      GunAiming.set(serverPlayer, false);
      CommonVampireComponent vamp = JComponentPlatformUtils.getVampirism(serverPlayer);
      if (vamp != null) {
         vamp.resetBlood();
      }
   }
}
