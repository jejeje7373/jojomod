package net.arna.jcraft;

import com.google.common.collect.ImmutableList;
import com.jojo.mod.mob.StandMobSupport;
import com.mojang.brigadier.StringReader;
import dev.architectury.event.events.common.CommandRegistrationEvent;
import dev.architectury.networking.NetworkManager;
import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import lombok.NonNull;
import mod.azure.azurelib.animation.cache.AzIdentityRegistry;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.component.world.CommonShockwaveHandlerComponent;
import net.arna.jcraft.api.misc.ConditionalFlightHandler;
import net.arna.jcraft.api.misc.JBlockBreaker;
import net.arna.jcraft.api.registry.JAdvancementTriggerRegistry;
import net.arna.jcraft.api.registry.JBlockEntityTypeRegistry;
import net.arna.jcraft.api.registry.JBlockRegistry;
import net.arna.jcraft.api.registry.JCommandRegistry;
import net.arna.jcraft.api.registry.JCreativeMenuTabRegistry;
import net.arna.jcraft.api.registry.JDimensionRegistry;
import net.arna.jcraft.api.registry.JEnchantmentRegistry;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JEventsRegistry;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.registry.JMarkerExtractorRegistry;
import net.arna.jcraft.api.registry.JMarkerInjectorRegistry;
import net.arna.jcraft.api.registry.JMenuRegistry;
import net.arna.jcraft.api.registry.JMoveActionTypeRegistry;
import net.arna.jcraft.api.registry.JMoveConditionTypeRegistry;
import net.arna.jcraft.api.registry.JMoveTypeRegistry;
import net.arna.jcraft.api.registry.JPacketRegistry;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.api.registry.JRecipeRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JSpecTypeRegistry;
import net.arna.jcraft.api.registry.JSplatterTypeRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.registry.JStatRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.registry.JStructurePieceRegistry;
import net.arna.jcraft.api.registry.JStructureTypeRegistry;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.common.argumenttype.StandArgumentType;
import net.arna.jcraft.common.block.CoffinBlock;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.effects.DazedStatusEffect;
import net.arna.jcraft.common.entity.projectile.KnifeProjectile;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.config.GravityChangerConfig;
import net.arna.jcraft.common.gravity.util.GravityChannel;
import net.arna.jcraft.common.loot.JLootTableHelper;
import net.arna.jcraft.common.network.RemoteStandInteractPacket;
import net.arna.jcraft.common.network.c2s.ConfigUpdatePacket;
import net.arna.jcraft.common.network.c2s.CooldownCancelPacket;
import net.arna.jcraft.common.network.c2s.GunAimPacket;
import net.arna.jcraft.common.network.c2s.MenuCallPacket;
import net.arna.jcraft.common.network.c2s.PlayerInputPacket;
import net.arna.jcraft.common.network.c2s.PredictionTriggerPacket;
import net.arna.jcraft.common.network.c2s.StandBlockPacket;
import net.arna.jcraft.common.network.c2s.VariantInputPacket;
import net.arna.jcraft.common.network.s2c.ServerChannelFeedbackPacket;
import net.arna.jcraft.common.network.s2c.ShaderActivationPacket;
import net.arna.jcraft.common.network.s2c.ShaderDeactivationPacket;
import net.arna.jcraft.common.network.s2c.TimeAccelStatePacket;
import net.arna.jcraft.common.network.s2c.TimeStopStatePacket;
import net.arna.jcraft.common.saveddata.ExclusiveStandsData;
import net.arna.jcraft.common.spec.AnubisSpec;
import net.arna.jcraft.common.spec.BrawlerSpec;
import net.arna.jcraft.common.spec.HamonSpec;
import net.arna.jcraft.common.spec.VampireSpec;
import net.arna.jcraft.common.tickable.JEnemies;
import net.arna.jcraft.common.tickable.MoveTickQueue;
import net.arna.jcraft.common.tickable.PastDimensions;
import net.arna.jcraft.common.tickable.Timestops;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.DashData;
import net.arna.jcraft.common.util.DimensionData;
import net.arna.jcraft.common.util.DummyClientEntityHandler;
import net.arna.jcraft.common.util.EntityInterest;
import net.arna.jcraft.common.util.EntitySelectorOptionsRegistrar;
import net.arna.jcraft.common.util.EvolutionItemHandler;
import net.arna.jcraft.common.util.IClientEntityHandler;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.villagertrades.VillagerTradesModifier;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Position;
import net.minecraft.core.dispenser.AbstractProjectileDispenseBehavior;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.CombatTracker;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.AbstractArrow.Pickup;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.GameRules.BooleanValue;
import net.minecraft.world.level.GameRules.Category;
import net.minecraft.world.level.GameRules.IntegerValue;
import net.minecraft.world.level.GameRules.Key;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Range;

public final class JCraft {
   public static final String MOD_ID = "jcraft";
   public static final Logger LOGGER = LogManager.getLogger("jcraft");
   public static final int SPEC_QUEUE_MOVESTUN_LIMIT = 11;
   public static final int QUEUE_MOVESTUN_LIMIT = 7;
   public static final GravityChangerConfig gravityConfig = new GravityChangerConfig();
   public static final List<Class<?>> SPEC_CLASSES = ImmutableList.of(BrawlerSpec.class, HamonSpec.class, VampireSpec.class, AnubisSpec.class);
   public static final DeferredRegister<CreativeModeTab> CREATIVE_TAB_REGISTRY = DeferredRegister.create("jcraft", Registries.CREATIVE_MODE_TAB);
   public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create("jcraft", Registries.PARTICLE_TYPE);
   public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create("jcraft", Registries.MOB_EFFECT);
   public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create("jcraft", Registries.SOUND_EVENT);
   public static final DeferredRegister<Enchantment> ENCHANTMENT = DeferredRegister.create("jcraft", Registries.ENCHANTMENT);
   public static final DeferredRegister<ResourceLocation> STATS = DeferredRegister.create("jcraft", Registries.CUSTOM_STAT);
   public static final DeferredRegister<MenuType<?>> MENU_REGISTRY = DeferredRegister.create("jcraft", Registries.MENU);
   public static final Key<IntegerValue> CHANCE_MOB_SPAWNS_WITH_STAND = GameRules.register("chanceMobSpawnsWithStand", Category.MOBS, IntegerValue.create(5));
   public static final Key<BooleanValue> ALLOW_MOB_EVOLVED_STANDS = GameRules.register("allowMobEvolvedStands", Category.MOBS, BooleanValue.create(false));
   public static final Key<BooleanValue> STAND_GRIEFING = GameRules.register("standGriefing", Category.MISC, BooleanValue.create(true));
   public static final Key<BooleanValue> KEEP_STAND = GameRules.register("keepStand", Category.MISC, BooleanValue.create(true));
   public static final Key<BooleanValue> DROP_STAND_AS_DISC = GameRules.register("dropStandAsDisc", Category.MISC, BooleanValue.create(false));
   public static final Key<BooleanValue> KEEP_SPEC = GameRules.register("keepSpec", Category.MISC, BooleanValue.create(true));
   public static final Key<IntegerValue> STAND_ARROW_BASE_DAMAGE = GameRules.register("standArrowBaseDamage", Category.MISC, IntegerValue.create(2));
   public static final Key<BooleanValue> FALLING_METEORS = GameRules.register("doFallingMeteors", Category.SPAWNING, BooleanValue.create(true));
   public static final String BASE_CONTROLLER = "base_controller";
   public static final String FIRE_CONTROLLER = "fire_controller";
   public static int preloadLockTicks = 0;
   public static ServerLevel auWorld;
   private static final List<ChunkPos> preloadedChunks = new ArrayList<>();
   public static final Object2IntMap<LivingEntity> burstTimers = new Object2IntOpenHashMap();
   public static final Object2IntMap<LivingEntity> pushblockCooldowns = new Object2IntOpenHashMap();
   public static final Map<LivingEntity, DashData> dashes = new WeakHashMap<>();
   private static final Map<Entity, EntityInterest> entitiesOfInterest = new HashMap<>();
   public static final int DASH_COOLDOWN = 40;
   public static final int LIGHT_COOLDOWN = 20;
   private static IClientEntityHandler clientEntityHandler = DummyClientEntityHandler.INSTANCE;
   private static ExclusiveStandsData exclusiveStandsData = null;

   public static void init() {
      JRegistries.init();
      JParticleTypeRegistry.init();
      PARTICLES.register();
      JSoundRegistry.init();
      SOUNDS.register();
      JEntityTypeRegistry.ENTITY_TYPE_REGISTRY.register();
      JBlockRegistry.BLOCK_REGISTRY.register();
      JItemRegistry.ITEM_REGISTRY.register();
      JBlockEntityTypeRegistry.BLOCK_ENTITY_TYPE_REGISTRY.register();
      JRecipeRegistry.register();
      JStandTypeRegistry.STAND_TYPE_REGISTRY.register();
      JSpecTypeRegistry.SPEC_TYPE_REGISTRY.register();
      JMoveActionTypeRegistry.MOVE_ACTION_TYPE_REGISTRY.register();
      JMoveConditionTypeRegistry.MOVE_CONDITION_TYPE_REGISTRY.register();
      JMoveTypeRegistry.MOVE_TYPE_REGISTRY.register();
      JMarkerExtractorRegistry.EXTRACTOR_REGISTRY.register();
      JMarkerInjectorRegistry.INJECTOR_REGISTRY.register();
      JSplatterTypeRegistry.SPLATTER_TYPE_REGISTRY.register();
      JTagRegistry.init();
      JAdvancementTriggerRegistry.init();
      JCreativeMenuTabRegistry.init();
      CREATIVE_TAB_REGISTRY.register();
      JMenuRegistry.init();
      MENU_REGISTRY.register();
      CommandRegistrationEvent.EVENT.register(JCommandRegistry::registerCommands);
      JEventsRegistry.registerEvents();
      JStatusRegistry.init();
      EFFECTS.register();
      JEntityTypeRegistry.registerAttributes();
      JStructureTypeRegistry.register();
      JStructurePieceRegistry.register();
      JDimensionRegistry.init();
      JEnchantmentRegistry.init();
      ENCHANTMENT.register();
      JLootTableHelper.registerLootTables();
      TimeAccelStatePacket.init();
      JServerConfig.init();
      JStatRegistry.init();
      STATS.register();
      MoveTickQueue.registerMoveTickQueue();
      GravityChannel.registerReceivers();
      JBlockBreaker.init();
      VillagerTradesModifier.init();
      ConditionalFlightHandler.init();
      NetworkManager.registerReceiver(NetworkManager.c2s(), JPacketRegistry.C2S_PLAYER_INPUT, PlayerInputPacket::handle);
      NetworkManager.registerReceiver(NetworkManager.c2s(), JPacketRegistry.C2S_PLAYER_INPUT_HOLD, PlayerInputPacket::handleHold);
      NetworkManager.registerReceiver(NetworkManager.c2s(), ConfigUpdatePacket.ID, ConfigUpdatePacket::handle);
      NetworkManager.registerReceiver(NetworkManager.c2s(), JPacketRegistry.C2S_STAND_BLOCK, StandBlockPacket::handle);
      NetworkManager.registerReceiver(NetworkManager.c2s(), JPacketRegistry.C2S_COOLDOWN_CANCEL, CooldownCancelPacket::handle);
      NetworkManager.registerReceiver(NetworkManager.c2s(), JPacketRegistry.C2S_REMOTE_STAND_INTERACT, RemoteStandInteractPacket::handle);
      NetworkManager.registerReceiver(NetworkManager.c2s(), JPacketRegistry.C2S_PREDICTION_TRIGGER, PredictionTriggerPacket::handle);
      NetworkManager.registerReceiver(NetworkManager.c2s(), JPacketRegistry.C2S_MENU_CALL, MenuCallPacket::handle);
      NetworkManager.registerReceiver(NetworkManager.c2s(), JPacketRegistry.C2S_VARIANT, VariantInputPacket::handle);
      NetworkManager.registerReceiver(NetworkManager.c2s(), JPacketRegistry.C2S_GUN_AIM, GunAimPacket::handle);
   }

   private static void registerAzArmor() {
      AzIdentityRegistry.register((Item)JItemRegistry.STONE_MASK.get(), new Item[0]);
      AzIdentityRegistry.register((Item)JItemRegistry.RED_HAT.get(), new Item[0]);
   }

   private static void registerAzItems() {
      AzIdentityRegistry.register((Item)JItemRegistry.PEACEMAKER.get(), new Item[0]);
   }

   public static void postInit() {
      initBlockPostLoad();
      EvolutionItemHandler.init();
      initDispenserBehaviors();
      JStatRegistry.initFormatters();
      registerAzArmor();
      registerAzItems();
      initMoveSets();
   }

   private static void initBlockPostLoad() {
      CoffinBlock.init();
   }

   private static void initDispenserBehaviors() {
      DispenserBlock.registerBehavior((ItemLike)JItemRegistry.KNIFE.get(), new AbstractProjectileDispenseBehavior() {
         @NonNull
         protected Projectile getProjectile(@NonNull Level world, @NonNull Position position, @NonNull ItemStack stack) {
            if (world == null) {
               throw new NullPointerException("world is marked non-null but is null");
            } else if (position == null) {
               throw new NullPointerException("position is marked non-null but is null");
            } else if (stack == null) {
               throw new NullPointerException("stack is marked non-null but is null");
            } else {
               KnifeProjectile knife = new KnifeProjectile(world);
               knife.pickup = Pickup.ALLOWED;
               knife.setPos(position.x(), position.y(), position.z());
               return knife;
            }
         }
      });
   }

   private static void initMoveSets() {
      List<Class<?>> classes = new ArrayList<>();

      for (Field field : JEntityTypeRegistry.class.getFields()) {
         Type type = field.getGenericType();
         if (type instanceof ParameterizedType) {
            ParameterizedType regSupType = (ParameterizedType)type;
            if (regSupType.getRawType() == RegistrySupplier.class && regSupType.getActualTypeArguments().length == 1) {
               Type var9 = regSupType.getActualTypeArguments()[0];
               if (var9 instanceof ParameterizedType) {
                  ParameterizedType entTypeType = (ParameterizedType)var9;
                  if (entTypeType.getActualTypeArguments().length == 1) {
                     var9 = entTypeType.getActualTypeArguments()[0];
                     if (var9 instanceof Class) {
                        Class<?> entityClass = (Class<?>)var9;
                        if (StandEntity.class.isAssignableFrom(entityClass)) {
                           classes.add(entityClass);
                        }
                     }
                  }
               }
            }
         }
      }

      classes.addAll(SPEC_CLASSES);

      for (Class<?> c : classes) {
         try {
            Class.forName(c.getName(), true, JCraft.class.getClassLoader());
         } catch (ClassNotFoundException var10) {
         }
      }
   }

   public static void registerEntitySelectorOptions(EntitySelectorOptionsRegistrar registrar) {
      registrar.register("jcraft_timestopped", parser -> {
         parser.setSuggestions((builder, consumer) -> SharedSuggestionProvider.suggest(Arrays.asList("true", "false"), builder));
         boolean invert = parser.shouldInvertValue();
         StringReader reader = parser.getReader();
         boolean value = reader.readBoolean() && !invert;
         parser.addPredicate(e -> JUtils.isAffectedByTimeStop(e) == value);
      }, p -> true, Component.translatable("argument.entity.options.jcraft_timestopped"));
      registrar.register(
         "jcraft_stand",
         parser -> {
            StringReader reader = parser.getReader();
            int cursor = reader.getCursor();
            ResourceLocation resourceLocation = ResourceLocation.read(reader);
            parser.setSuggestions(
               (builder, consumer) -> SharedSuggestionProvider.suggest(
                     JRegistries.STAND_TYPE_REGISTRY.getIds().stream().map(ResourceLocation::toString), builder
                  )
            );

            StandType standType;
            try {
               standType = (StandType)JRegistries.STAND_TYPE_REGISTRY.get(resourceLocation);
            } catch (IllegalArgumentException var6) {
               reader.setCursor(cursor);
               throw StandArgumentType.NOT_FOUND.createWithContext(reader);
            }

            parser.addPredicate(e -> {
               if (e instanceof LivingEntity entity) {
                  CommonStandComponent standData = JComponentPlatformUtils.getStandComponent(entity);
                  return standData.getType() == standType;
               } else {
                  return false;
               }
            });
         },
         p -> true,
         Component.translatable("argument.entity.options.jcraft_stand")
      );
   }

   public static void markItemOfInterest(@NonNull Entity entity, @NonNull EntityInterest interest) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else if (interest == null) {
         throw new NullPointerException("interest is marked non-null but is null");
      } else {
         entitiesOfInterest.put(entity, interest);
      }
   }

   public static void beginTimestop(@NonNull LivingEntity timestopper, @NonNull Vec3 position, @NonNull ServerLevel world, int duration) {
      if (timestopper == null) {
         throw new NullPointerException("timestopper is marked non-null but is null");
      } else if (position == null) {
         throw new NullPointerException("position is marked non-null but is null");
      } else if (world == null) {
         throw new NullPointerException("world is marked non-null but is null");
      } else {
         ResourceKey<Level> worldRegistryKey = world.dimension();
         Timestops.enqueue(new DimensionData(timestopper, position, worldRegistryKey, duration));
         StandMobSupport.onJCraftBeginTimestop(timestopper, world, duration);
         TimeStopStatePacket.send(world.players(), TimeStopStatePacket.createStartPacket(timestopper.getId(), position, worldRegistryKey, duration));

         for (ServerPlayer serverPlayer : world.getEntitiesOfClass(
            ServerPlayer.class, new AABB(position.add(96.0, 96.0, 96.0), position.subtract(96.0, 96.0, 96.0)), EntitySelector.LIVING_ENTITY_STILL_ALIVE
         )) {
            ShaderActivationPacket.send(serverPlayer, timestopper, 0, duration, ShaderActivationPacket.Type.ZA_WARUDO);
            if (serverPlayer != timestopper && !serverPlayer.isCreative()) {
               for (int i = 0; i < serverPlayer.getInventory().items.size(); i++) {
                  serverPlayer.getCooldowns().addCooldown(((ItemStack)serverPlayer.getInventory().items.get(i)).getItem(), duration);
               }

               serverPlayer.getCooldowns().addCooldown(serverPlayer.getOffhandItem().getItem(), duration);
            }
         }
      }
   }

   public static void stopTimestop(Entity timestopper) {
      DimensionData timestop = Timestops.getTimestop(timestopper);
      if (timestop != null && timestopper.level() instanceof ServerLevel serverWorld) {
         List var10000 = serverWorld.players();
         int var10001 = timestopper.getId();
         StandMobSupport.onJCraftStopTimestop(timestopper);
         TimeStopStatePacket.send(var10000, TimeStopStatePacket.createStopPacket(var10001));
         Vec3 position = Objects.requireNonNull(timestop.getPos());

         for (ServerPlayer serverPlayer : serverWorld.getEntitiesOfClass(
            ServerPlayer.class, new AABB(position.add(96.0, 96.0, 96.0), position.subtract(96.0, 96.0, 96.0)), EntitySelector.LIVING_ENTITY_STILL_ALIVE
         )) {
            ShaderDeactivationPacket.send(serverPlayer, ShaderActivationPacket.Type.ZA_WARUDO);

            for (int i = 0; i < serverPlayer.getInventory().items.size(); i++) {
               serverPlayer.getCooldowns().removeCooldown(((ItemStack)serverPlayer.getInventory().items.get(i)).getItem());
            }

            serverPlayer.getCooldowns().removeCooldown(serverPlayer.getOffhandItem().getItem());
         }

         Timestops.remove(timestop);
      }
   }

   public static void clearPreloadedChunks() {
      if (!preloadedChunks.isEmpty()) {
         for (ChunkPos p : preloadedChunks) {
            auWorld.setChunkForced(p.x, p.z, false);
         }

         preloadedChunks.clear();
      }
   }

   public static void preloadChunk(ServerLevel auWorld, int chunkX, int chunkZ) {
      if (!auWorld.getForcedChunks().contains(new ChunkPos(chunkX, chunkZ).toLong())) {
         preloadedChunks.add(new ChunkPos(chunkX, chunkZ));
         auWorld.setChunkForced(chunkX, chunkZ, true);
      }
   }

   public static StandEntity<?, ?> summon(LivingEntity user) {
      return summon(user.level(), user);
   }

   public static StandEntity<?, ?> summon(Level world, LivingEntity user) {
      if (!user.hasEffect((MobEffect)JStatusRegistry.STANDLESS.get()) && !user.isSpectator()) {
         CommonStandComponent standData = JComponentPlatformUtils.getStandComponent(user);
         StandType type = standData.getType();
         if (StandTypeUtil.isNone(type)) {
            return null;
         } else {
            StandEntity<?, ?> stand = type.createEntity(world);
            int skin = standData.getSkin();
            stand.setSkin(skin);
            stand.setPos(user.position().subtract(user.getLookAngle()));
            stand.startRiding(user);
            stand.setUser(user);
            if (user instanceof ServerPlayer player) {
               if (JUtils.canAct(user) && StandBlockPacket.isBlocking(player)) {
                  stand.wantToBlock = true;
                  stand.tryBlock();
               }
            } else if (user instanceof Mob mob) {
               JEnemies.add(mob);
            }

            world.addFreshEntity(stand);
            standData.setStand(stand);
            return stand;
         }
      } else {
         return null;
      }
   }

   public static void createParticle(ServerLevel world, double x, double y, double z, JParticleType type) {
      if (world != null && type != null) {
         FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
         buf.writeShort(3);
         buf.writeDouble(x);
         buf.writeDouble(y);
         buf.writeDouble(z);
         buf.writeEnum(type);
         ServerChannelFeedbackPacket.send(JUtils.around(world, new Vec3(x, y, z), 128.0), buf);
      }
   }

   public static void createHitsparks(ServerLevel world, double x, double y, double z, JParticleType type, int sparkCount, double sparkSpeed) {
      if (world != null && type != null) {
         FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
         buf.writeShort(5);
         buf.writeDouble(x);
         buf.writeDouble(y);
         buf.writeDouble(z);
         buf.writeEnum(type);
         buf.writeInt(sparkCount);
         buf.writeDouble(sparkSpeed);
         ServerChannelFeedbackPacket.send(JUtils.around(world, new Vec3(x, y, z), 128.0), buf);
      }
   }

   public static void createHitscanTraceParticle(ServerLevel world, Vec3 start, Vec3 velocity, JParticleType type) {
      if (world != null && type != null) {
         FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
         buf.writeShort(14);
         buf.writeDouble(start.x());
         buf.writeDouble(start.y());
         buf.writeDouble(start.z());
         buf.writeDouble(velocity.x());
         buf.writeDouble(velocity.y());
         buf.writeDouble(velocity.z());
         buf.writeEnum(type);
         ServerChannelFeedbackPacket.send(JUtils.around(world, start, 128.0), buf);
      }
   }

   public static void tryPushBlock(ServerLevel world, LivingEntity user, @NonNull StandEntity<?, ?> stand) {
      if (stand == null) {
         throw new NullPointerException("stand is marked non-null but is null");
      } else if (pushblockCooldowns.getOrDefault(user, -1) <= 0) {
         float third = stand.getMaxStandGauge() / 3.0F;
         float gauge = stand.getStandGauge();
         if (!(gauge <= third)) {
            pushblockCooldowns.put(user, 8);
            stand.setStandGauge(gauge - third);
            stand.setMoveStun(10);
            world.playSound(null, user, (SoundEvent)JSoundRegistry.STAND_PUSHBLOCK.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
            JUtils.setVelocity(user, Vec3.ZERO);
            Vec3 position = user.position();
            double userWidth = (double)user.getBbWidth();
            IntSet pushed = new IntOpenHashSet();

            for (Entity entity : world.getAllEntities()) {
               if (entity != user && entity != stand && entity instanceof LivingEntity) {
                  LivingEntity living = (LivingEntity)entity;
                  LivingEntity target = living;
                  CommonStandComponent standComponent = JComponentPlatformUtils.getStandComponent(living);
                  if (standComponent.getStand() != null) {
                     StandEntity<?, ?> targetStand = standComponent.getStand();
                     if (targetStand.distanceToSqr(position) < living.distanceToSqr(position)) {
                        target = targetStand;
                     }
                  }

                  double distance = target.position().distanceTo(position);
                  double radius = (double)target.getBbWidth() + 2.0;
                  if (target instanceof StandEntity) {
                     StandEntity<?, ?> standTarget = (StandEntity<?, ?>)target;
                     if (!standTarget.isRemote() && standTarget.hasUser()) {
                        target = standTarget.getUserOrThrow();
                     }
                  }

                  int id = target.getId();
                  if (!pushed.contains(id) && distance < radius) {
                     if (DashData.isDashing(target)) {
                        DashData.getDash(target).finished = true;
                     }

                     double launchVel = target.onGround() ? 1.5 : 0.75;
                     if (distance < userWidth * 2.0) {
                        launchVel += (userWidth * 2.0 - distance) / 1.5;
                     }

                     Vec3 delta = target.position().subtract(position).normalize();

                     delta = switch (GravityChangerAPI.getGravityDirection(target).getAxis()) {
                        case X -> new Vec3(0.0, delta.y, delta.z);
                        case Y -> new Vec3(delta.x, 0.0, delta.z);
                        case Z -> new Vec3(delta.x, delta.y, 0.0);
                        default -> throw new IncompatibleClassChangeError();
                     };
                     JComponentPlatformUtils.getShockwaveHandler(world)
                        .addShockwave(stand.getEyePosition(), delta, 1.5F, CommonShockwaveHandlerComponent.Shockwave.Type.PUSHBLOCK);
                     JUtils.addVelocity(target, delta.scale(launchVel));
                     pushed.add(id);
                  }
               }
            }
         }
      }
   }

   public static void comboBreak(ServerLevel world, LivingEntity player, MobEffectInstance stun) {
      if (stun != null) {
         if (!player.isSpectator()) {
            CommonCooldownsComponent cooldowns = JComponentPlatformUtils.getCooldowns(player);
            if (stun.getDuration() > 1 && DazedStatusEffect.canBeComboBroken(stun.getAmplifier()) && cooldowns.getCooldown(CooldownType.COMBO_BREAKER) <= 0) {
               cooldowns.startCooldown(CooldownType.COMBO_BREAKER);
               stun(player, 5, 2);
               world.playSound(null, player, (SoundEvent)JSoundRegistry.COMBO_BREAK.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
               Vec3 pPos = player.getEyePosition();
               burstTimers.put(player, 4);
               createParticle(world, pPos.x, pPos.y, pPos.z, JParticleType.COMBO_BREAK);
            }
         }
      }
   }

   @Nullable
   public static <T extends Entity> T teleportToWorld(T e, ServerLevel w, double x, double y, double z) {
      if (!e.isRemoved()) {
         e.unRide();
         T entity = (T)e.getType().create(w);
         if (entity != null) {
            entity.restoreFrom(e);
            entity.moveTo(x, y, z, e.getYRot(), e.getXRot());
            entity.setDeltaMovement(e.getDeltaMovement());
            w.addDuringTeleport(entity);
            e.setRemoved(RemovalReason.CHANGED_DIMENSION);
            w.resetEmptyTime();
            return entity;
         }
      }

      return null;
   }

   public static void dimensionHop(LivingEntity entity, int heightOffset, int time) {
      ServerLevel original = (ServerLevel)entity.level();
      MinecraftServer server = original.getServer();
      ServerLevel au = server.getLevel(JDimensionRegistry.AU_DIMENSION_KEY);
      if (au == null) {
         LOGGER.fatal("Alternate universe world does not exist!");
      } else if (original != au) {
         Vec3 pos = entity.position();
         LivingEntity finalEnt = entity;
         if (entity instanceof ServerPlayer player) {
            ChunkPos chunkPos = new ChunkPos(BlockPos.containing(pos.x, pos.y, pos.z));
            au.getChunkSource().addRegionTicket(TicketType.POST_TELEPORT, chunkPos, 1, player.getId());
            player.teleportTo(au, pos.x, pos.y - (double)heightOffset, pos.z, entity.getYRot(), entity.getXRot());
            player.connection
               .send(
                  new ClientboundSoundPacket(
                     BuiltInRegistries.SOUND_EVENT.wrapAsHolder((SoundEvent)JSoundRegistry.D4C_ALT_UNIVERSE_AMBIENCE.get()),
                     SoundSource.MUSIC,
                     pos.x,
                     pos.y - (double)heightOffset,
                     pos.z,
                     1.0F,
                     1.0F,
                     0L
                  )
               );
         } else {
            finalEnt = teleportToWorld(entity, au, entity.getX(), entity.getY() - (double)heightOffset, entity.getZ());
         }

         if (finalEnt == null) {
            LOGGER.error("Failed to teleport " + entity + " to alternate universe!");
         } else {
            finalEnt.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 9, true, false, true));
            PastDimensions.enqueue(new DimensionData(finalEnt, pos, original.dimension(), time));
         }
      }
   }

   public static boolean wasRecentlyAttacked(CombatTracker tracker) {
      tracker.recheckStatus();
      return tracker.inCombat;
   }

   public static ResourceLocation id(String name) {
      return new ResourceLocation("jcraft", name);
   }

   public static void stun(LivingEntity victim, int duration, @Range(from = 0L,to = 4L) int amplifier) {
      stun(victim, duration, amplifier, null);
   }

   public static void stun(LivingEntity victim, int duration, @Range(from = 0L,to = 4L) int amplifier, @Nullable Entity attacker) {
      if (victim != null && victim.isAlive() && duration != 0) {
         victim.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.DAZED.get(), duration, amplifier, false, false, true));
      }
   }

   public static void prefixedLog(boolean isClient, String msg) {
      LOGGER.info(isClient ? "[CLIENT]: " + msg : "[SERVER]: " + msg);
   }

   public static Map<Entity, EntityInterest> getEntitiesOfInterest() {
      return entitiesOfInterest;
   }

   public static IClientEntityHandler getClientEntityHandler() {
      return clientEntityHandler;
   }

   public static void setClientEntityHandler(IClientEntityHandler clientEntityHandler) {
      JCraft.clientEntityHandler = clientEntityHandler;
   }

   public static ExclusiveStandsData getExclusiveStandsData() {
      return exclusiveStandsData;
   }

   public static void setExclusiveStandsData(ExclusiveStandsData exclusiveStandsData) {
      JCraft.exclusiveStandsData = exclusiveStandsData;
   }
}
