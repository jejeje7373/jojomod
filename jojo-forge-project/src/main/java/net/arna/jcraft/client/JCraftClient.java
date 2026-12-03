package net.arna.jcraft.client;

import com.google.common.base.MoreObjects;
import com.google.common.base.Suppliers;
import com.google.common.collect.ImmutableMap;
import com.jojo.mod.client.hud.JCraftHudBridge;
import com.mojang.blaze3d.platform.InputConstants.Type;
import dev.architectury.registry.ReloadListenerRegistry;
import dev.architectury.registry.client.keymappings.KeyMappingRegistry;
import dev.architectury.registry.client.particle.ParticleProviderRegistry;
import it.unimi.dsi.fastutil.objects.Object2BooleanMap;
import it.unimi.dsi.fastutil.objects.Object2BooleanOpenHashMap;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;
import me.shedaniel.autoconfig.AutoConfig;
import me.shedaniel.autoconfig.serializer.JanksonConfigSerializer;
import mod.azure.azurelib.render.armor.AzArmorRendererRegistry;
import mod.azure.azurelib.render.item.AzItemRendererRegistry;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.pose.PoseModifiers;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.client.aim.GunAimHandler;
import net.arna.jcraft.client.gravity.util.GravityChannelClient;
import net.arna.jcraft.client.gui.hud.JCraftAbilityHud;
import net.arna.jcraft.client.input.AerialKeyBinding;
import net.arna.jcraft.client.input.CrouchKeyBinding;
import net.arna.jcraft.client.input.IJKeyBinding;
import net.arna.jcraft.client.input.TrackedKeyBinding;
import net.arna.jcraft.client.net.ClientPacketHandler;
import net.arna.jcraft.client.particle.AuraArcParticle;
import net.arna.jcraft.client.particle.AuraBlobParticle;
import net.arna.jcraft.client.particle.BackstabParticle;
import net.arna.jcraft.client.particle.BitesTheDustParticle;
import net.arna.jcraft.client.particle.BlocksparkParticle;
import net.arna.jcraft.client.particle.BoomParticle;
import net.arna.jcraft.client.particle.BreathParticle;
import net.arna.jcraft.client.particle.ComboBreakerParticle;
import net.arna.jcraft.client.particle.CooldownCancelParticle;
import net.arna.jcraft.client.particle.DamageNumberParticle;
import net.arna.jcraft.client.particle.GoParticle;
import net.arna.jcraft.client.particle.HitsparkParticle;
import net.arna.jcraft.client.particle.InversionParticle;
import net.arna.jcraft.client.particle.InvertedHitsparkParticle;
import net.arna.jcraft.client.particle.KCParticle;
import net.arna.jcraft.client.particle.LemonParticle;
import net.arna.jcraft.client.particle.LockOnParticle;
import net.arna.jcraft.client.particle.MoshParticle;
import net.arna.jcraft.client.particle.PixelParticle;
import net.arna.jcraft.client.particle.PurpleHazeCloudParticle;
import net.arna.jcraft.client.particle.PurpleHazeErraticParticle;
import net.arna.jcraft.client.particle.SpeedParticle;
import net.arna.jcraft.client.registry.JClientEventsRegistry;
import net.arna.jcraft.client.registry.JRenderLayerRegistry;
import net.arna.jcraft.client.renderer.armor.ArmorRenderer;
import net.arna.jcraft.client.renderer.effects.AttackHitboxEffectRenderer;
import net.arna.jcraft.client.renderer.effects.TimeErasePredictionEffectRenderer;
import net.arna.jcraft.client.renderer.item.GasCanItemRenderer;
import net.arna.jcraft.client.renderer.item.PeacemakerItemRenderer;
import net.arna.jcraft.client.rendering.RenderHandler;
import net.arna.jcraft.client.rendering.StandUserPoseLoader;
import net.arna.jcraft.client.rendering.handler.CrimsonShaderHandler;
import net.arna.jcraft.client.rendering.handler.EpitaphVignetteShaderHandler;
import net.arna.jcraft.client.rendering.handler.MandomRewindShaderHandler;
import net.arna.jcraft.client.rendering.handler.RangerFocusShaderHandler;
import net.arna.jcraft.client.rendering.handler.SpecialParticleShaderHandler;
import net.arna.jcraft.client.rendering.handler.ZaWarudoShaderHandler;
import net.arna.jcraft.client.sound.BoundSoundClient;
import net.arna.jcraft.client.util.BlockBreakerClient;
import net.arna.jcraft.client.util.ClientEntityHandlerImpl;
import net.arna.jcraft.common.util.MovementInputType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier;
import net.minecraft.util.Unit;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

@OnlyIn(Dist.CLIENT)
public class JCraftClient {
   public static final String JCRAFT_KEY_CAT = "key.category.jcraft";
   public static final TrackedKeyBinding STAND_SUMMON_KEY = TrackedKeyBinding.create("key.jcraft.standsummon", Type.KEYSYM, -1, "key.category.jcraft");
   public static final TrackedKeyBinding HEAVY_KEY = TrackedKeyBinding.create("key.jcraft.heavy", Type.KEYSYM, 72, "key.category.jcraft");
   public static final TrackedKeyBinding BARRAGE_KEY = TrackedKeyBinding.create("key.jcraft.barrage", Type.KEYSYM, -1, "key.category.jcraft");
   public static final TrackedKeyBinding ULT_KEY = TrackedKeyBinding.create("key.jcraft.ultimate", Type.KEYSYM, -1, "key.category.jcraft");
   public static final TrackedKeyBinding SPECIAL1_KEY = TrackedKeyBinding.create("key.jcraft.special1", Type.KEYSYM, -1, "key.category.jcraft");
   public static final TrackedKeyBinding SPECIAL2_KEY = TrackedKeyBinding.create("key.jcraft.special2", Type.KEYSYM, -1, "key.category.jcraft");
   public static final TrackedKeyBinding SPECIAL3_KEY = TrackedKeyBinding.create("key.jcraft.special3", Type.KEYSYM, -1, "key.category.jcraft");
   public static final TrackedKeyBinding COOLDOWN_CANCEL_KEY = TrackedKeyBinding.create("key.jcraft.cooldowncancel", Type.KEYSYM, 75, "key.category.jcraft");
   public static final TrackedKeyBinding UTILITY_KEY = TrackedKeyBinding.create("key.jcraft.utility", Type.KEYSYM, -1, "key.category.jcraft");
   public static final TrackedKeyBinding DASH_KEY = TrackedKeyBinding.create("key.jcraft.dash", Type.MOUSE, 3, "key.category.jcraft");
   public static final IJKeyBinding AERIAL_VARIANT_KEY = AerialKeyBinding.INSTANCE;
   public static final IJKeyBinding CROUCH_VARIANT_KEY = CrouchKeyBinding.INSTANCE;
   private static final AtomicReference<Object> bindings = new AtomicReference<>();
   private static final AtomicReference<Object> movementBindings = new AtomicReference<>();
   private static final AtomicReference<Object> trackedUseKey = new AtomicReference<>();
   public static Supplier<DecimalFormat> decimalFormat = Suppliers.memoize(JCraftClient::createDecimalFormat);
   public static boolean comboStarted = false;
   public static int framesSinceComboStarted = 0;
   public static final List<String> comboRemarks = List.of(
      "admin rdm!!!", "baby combo", "caught lackin", "kinda ez", "skill issue", "cancelled on twitter", "sent to bulgaria", "down bad"
   );
   public static int comboCounter = 0;
   public static float damageScaling = 1.0F;
   public static int framesSinceCounted = 0;
   public static int IPSTriggerFramesLeft = 0;
   public static final int IPS_TRIGGER_FRAMES = 120;

   public static void init() {
      JCraft.setClientEntityHandler(ClientEntityHandlerImpl.INSTANCE);
      AutoConfig.register(JClientConfig.class, JanksonConfigSerializer::new);
      JClientConfig.load();
      ReloadListenerRegistry.register(PackType.CLIENT_RESOURCES, new JCraftClient.DecimalFormatUpdater());
      ReloadListenerRegistry.register(PackType.CLIENT_RESOURCES, StandUserPoseLoader::onReload);
      GravityChannelClient.init();
      BlockBreakerClient.init();
      BoundSoundClient.init();
      GunAimHandler.init();
      JRenderLayerRegistry.init();
      RenderHandler.init();
      JClientEventsRegistry.registerClientEvents();
      JCraftAbilityHud.init();
      PoseModifiers.register();
      AzArmorRendererRegistry.register(ArmorRenderer.simple("stone_mask"), (Item)JItemRegistry.STONE_MASK.get(), new Item[0]);
      AzArmorRendererRegistry.register(ArmorRenderer.simple("red_hat"), (Item)JItemRegistry.RED_HAT.get(), new Item[0]);
      AzItemRendererRegistry.register((Item)JItemRegistry.GAS_CAN.get(), GasCanItemRenderer::new);
      AzItemRendererRegistry.register((Item)JItemRegistry.PEACEMAKER.get(), PeacemakerItemRenderer::new);
      SpecialParticleShaderHandler.INSTANCE.init();
      ZaWarudoShaderHandler.INSTANCE.init();
      CrimsonShaderHandler.INSTANCE.init();
      EpitaphVignetteShaderHandler.INSTANCE.init();
      MandomRewindShaderHandler.INSTANCE.init();
      RangerFocusShaderHandler.INSTANCE.init();
      ClientPacketHandler.init();
      AttackHitboxEffectRenderer.init();
      TimeErasePredictionEffectRenderer.init();
   }

   public static void registerKeyBindings(@Nullable Consumer<KeyMapping> register) {
      Consumer<KeyMapping> consumer = (Consumer<KeyMapping>)MoreObjects.firstNonNull(register, KeyMappingRegistry::register);
      List<TrackedKeyBinding> bindings = List.of(
         STAND_SUMMON_KEY, HEAVY_KEY, BARRAGE_KEY, ULT_KEY, SPECIAL1_KEY, SPECIAL2_KEY, SPECIAL3_KEY, COOLDOWN_CANCEL_KEY, UTILITY_KEY, DASH_KEY
      );
      bindings.forEach(kb -> consumer.accept(kb.getParent()));
   }

   public static void markIPSTriggered() {
      IPSTriggerFramesLeft = 120;
   }

   public static void markComboStarted() {
      comboStarted = true;
      framesSinceComboStarted = 0;
   }

   private static Map<IJKeyBinding, MovementInputType> createMovementBindingsMap() {
      Options options = Minecraft.getInstance().options;
      return ImmutableMap.<IJKeyBinding, MovementInputType>builder()
         .put(TrackedKeyBinding.wrap(options.keyUp), MovementInputType.FORWARD)
         .put(TrackedKeyBinding.wrap(options.keyDown), MovementInputType.BACKWARD)
         .put(TrackedKeyBinding.wrap(options.keyLeft), MovementInputType.LEFT)
         .put(TrackedKeyBinding.wrap(options.keyRight), MovementInputType.RIGHT)
         .put(TrackedKeyBinding.wrap(options.keyJump), MovementInputType.JUMP)
         .put(TrackedKeyBinding.wrap(options.keyShift), MovementInputType.CROUCH)
         .put(DASH_KEY, MovementInputType.DASH)
         .put(TrackedKeyBinding.wrap(options.keyPickItem), MovementInputType.THROW)
         .build();
   }

   public static String generateName(KeyMapping keyBinding, boolean makeShort) {
      String str = keyBinding.saveString();
      String[] components = str.split("\\.");
      String last = components[components.length - 1];
      String secondLast = components[components.length - 2] + " ";
      if (components[components.length - 2].equals("keyboard")) {
         secondLast = "";
      }

      if (makeShort) {
         if (!secondLast.isEmpty()) {
            secondLast = secondLast.substring(0, 1);
         }

         if (!last.isEmpty()) {
            last = last.substring(0, 1);
         }
      }

      return StringUtils.capitalize(secondLast) + StringUtils.capitalize(last);
   }

   public static <E extends Enum<E>> Object2BooleanMap<E> getChangedInputs(Map<? extends IJKeyBinding, E> bindings) {
      return bindings.entrySet()
         .stream()
         .filter(entry -> entry.getKey().isChangedThisTick())
         .collect(Object2BooleanOpenHashMap::new, (map, entry) -> map.put(entry.getValue(), entry.getKey().isPressedThisTick()), Map::putAll);
   }

   @Nullable
   public static StandEntity<?, ?> getStandEntity() {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player == null) {
         return null;
      } else {
         for (Entity e : player.getPassengers()) {
            if (e instanceof StandEntity) {
               return (StandEntity<?, ?>)e;
            }
         }

         return null;
      }
   }

   private static DecimalFormat createDecimalFormat() {
      return new DecimalFormat("#.#", DecimalFormatSymbols.getInstance(Locale.forLanguageTag(Minecraft.getInstance().options.languageCode)));
   }

   public static void registerParticleSpriteSets() {
      ParticleProviderRegistry.register(JParticleTypeRegistry.COMBO_BREAK, ComboBreakerParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.COOLDOWN_CANCEL, CooldownCancelParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.HITSPARK_1, provider -> new HitsparkParticle.Factory(provider, 0.4F, 5));
      ParticleProviderRegistry.register(JParticleTypeRegistry.HITSPARK_2, provider -> new HitsparkParticle.Factory(provider, 0.66F, 6));
      ParticleProviderRegistry.register(JParticleTypeRegistry.HITSPARK_3, provider -> new HitsparkParticle.Factory(provider, 1.0F, 8));
      ParticleProviderRegistry.register(JParticleTypeRegistry.BLOOD_HITSPARK_2, provider -> new HitsparkParticle.Factory(provider, 0.66F, 6));
      ParticleProviderRegistry.register(JParticleTypeRegistry.INVERTED_HITSPARK_3, provider -> new InvertedHitsparkParticle.Factory(provider, 1.0F, 8));
      ParticleProviderRegistry.register(JParticleTypeRegistry.STUN_SLASH, provider -> new HitsparkParticle.Factory(provider, 0.6F, 6));
      ParticleProviderRegistry.register(JParticleTypeRegistry.STUN_PIERCE, provider -> new HitsparkParticle.Factory(provider, 0.6F, 6));
      ParticleProviderRegistry.register(JParticleTypeRegistry.KCPARTICLE, KCParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.BACKSTAB, BackstabParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.SPEED_PARTICLE, SpeedParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.BITES_THE_DUST, BitesTheDustParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.BOOM_1, BoomParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.PIXEL, PixelParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.BLOCKSPARK, provider -> new BlocksparkParticle.Factory(provider, 0.15F));
      ParticleProviderRegistry.register(JParticleTypeRegistry.GO, GoParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.DO, GoParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.AURA_ARC, AuraArcParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.AURA_BLOB, AuraBlobParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.INVERSION, InversionParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.BREATH, BreathParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.SUN_LOCK_ON, BackstabParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.LOCK_ON, LockOnParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.PURPLE_HAZE_CLOUD, PurpleHazeCloudParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.PURPLE_HAZE_PARTICLE, PurpleHazeErraticParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.DAMAGE_NUMBER, DamageNumberParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.HAMON_SPARK, provider -> new HitsparkParticle.Factory(provider, 0.2F, 6));
      ParticleProviderRegistry.register(JParticleTypeRegistry.LEMON, LemonParticle.Factory::new);
      ParticleProviderRegistry.register(JParticleTypeRegistry.METALLICA_MOSH, MoshParticle.Factory::new);
   }

   public static Map<IJKeyBinding, MoveInputType> getBindings() {
      Object $value = bindings.get();
      if ($value == null) {
         synchronized (bindings) {
            $value = bindings.get();
            if ($value == null) {
               Map<IJKeyBinding, MoveInputType> actualValue = ImmutableMap.<IJKeyBinding, MoveInputType>builder()
                  .put(STAND_SUMMON_KEY, MoveInputType.STAND_SUMMON)
                  .put(TrackedKeyBinding.wrap(Minecraft.getInstance().options.keyAttack), MoveInputType.LIGHT)
                  .put(HEAVY_KEY, MoveInputType.HEAVY)
                  .put(BARRAGE_KEY, MoveInputType.BARRAGE)
                  .put(SPECIAL1_KEY, MoveInputType.SPECIAL1)
                  .put(SPECIAL2_KEY, MoveInputType.SPECIAL2)
                  .put(SPECIAL3_KEY, MoveInputType.SPECIAL3)
                  .put(ULT_KEY, MoveInputType.ULTIMATE)
                  .put(UTILITY_KEY, MoveInputType.UTILITY)
                  .put(TrackedKeyBinding.wrap(Minecraft.getInstance().options.keyPickItem), MoveInputType.TOSS)
                  .build();
               $value = actualValue == null ? bindings : actualValue;
               bindings.set($value);
            }
         }
      }

      return JCraftHudBridge.wrapBindings((Map<IJKeyBinding, MoveInputType>)($value == bindings ? null : $value));
   }

   public static Map<IJKeyBinding, MovementInputType> getMovementBindings() {
      Object $value = movementBindings.get();
      if ($value == null) {
         synchronized (movementBindings) {
            $value = movementBindings.get();
            if ($value == null) {
               Map<IJKeyBinding, MovementInputType> actualValue = createMovementBindingsMap();
               $value = actualValue == null ? movementBindings : actualValue;
               movementBindings.set($value);
            }
         }
      }

      return (Map<IJKeyBinding, MovementInputType>)($value == movementBindings ? null : $value);
   }

   public static TrackedKeyBinding getTrackedUseKey() {
      Object $value = trackedUseKey.get();
      if ($value == null) {
         synchronized (trackedUseKey) {
            $value = trackedUseKey.get();
            if ($value == null) {
               TrackedKeyBinding actualValue = TrackedKeyBinding.wrap(Minecraft.getInstance().options.keyUse);
               $value = actualValue == null ? trackedUseKey : actualValue;
               trackedUseKey.set($value);
            }
         }
      }

      return (TrackedKeyBinding)($value == trackedUseKey ? null : $value);
   }

   private static class DecimalFormatUpdater implements PreparableReloadListener {
      private final ResourceLocation fabricId = JCraft.id("decimal_format_updater");

      public CompletableFuture<Void> reload(
         PreparationBarrier synchronizer,
         ResourceManager manager,
         ProfilerFiller prepareProfiler,
         ProfilerFiller applyProfiler,
         Executor prepareExecutor,
         Executor applyExecutor
      ) {
         return synchronizer.wait(Unit.INSTANCE)
            .thenRunAsync(() -> JCraftClient.decimalFormat = Suppliers.memoize(JCraftClient::createDecimalFormat), applyExecutor);
      }

      public ResourceLocation getFabricId() {
         return this.fabricId;
      }
   }
}
