package net.arna.jcraft.forge.client;

import dev.architectury.event.events.client.ClientTickEvent.ClientLevel;
import dev.architectury.networking.NetworkManager;
import dev.architectury.networking.NetworkManager.Side;
import me.shedaniel.autoconfig.AutoConfig;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.api.registry.JBlockEntityTypeRegistry;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.client.JClientConfig;
import net.arna.jcraft.client.JCraftClient;
import net.arna.jcraft.client.gui.hud.EpitaphOverlay;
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
import net.arna.jcraft.client.renderer.block.CoffinTileRenderer;
import net.arna.jcraft.forge.JCraftForge;
import net.arna.jcraft.forge.capability.impl.entity.GrabCapability;
import net.arna.jcraft.forge.capability.impl.entity.GravityCapability;
import net.arna.jcraft.forge.capability.impl.entity.TimeStopCapability;
import net.arna.jcraft.forge.capability.impl.living.BombTrackerCapability;
import net.arna.jcraft.forge.capability.impl.living.CooldownsCapability;
import net.arna.jcraft.forge.capability.impl.living.GravityShiftCapability;
import net.arna.jcraft.forge.capability.impl.living.GunslingerCapability;
import net.arna.jcraft.forge.capability.impl.living.HamonCapability;
import net.arna.jcraft.forge.capability.impl.living.HitPropertyCapability;
import net.arna.jcraft.forge.capability.impl.living.MiscCapability;
import net.arna.jcraft.forge.capability.impl.living.SpecCapability;
import net.arna.jcraft.forge.capability.impl.living.StandCapability;
import net.arna.jcraft.forge.capability.impl.living.VampireCapability;
import net.arna.jcraft.forge.capability.impl.player.PhCapability;
import net.arna.jcraft.forge.capability.impl.world.ShockwaveHandlerCapability;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(
   value = {Dist.CLIENT},
   bus = Bus.MOD,
   modid = "jcraft"
)
public class JCraftForgeClient {
   @SubscribeEvent
   public static void handleClientSetup(FMLClientSetupEvent event) {
      JCraftClient.init();
      ClientLevel.CLIENT_LEVEL_POST.register(JCraftForge::tickWorldCaps);
      ModLoadingContext.get()
         .registerExtensionPoint(
            ConfigScreenFactory.class,
            () -> new ConfigScreenFactory((minecraft, screen) -> (Screen)AutoConfig.getConfigScreen(JClientConfig.class, screen).get())
         );
      BlockEntityRenderers.register((BlockEntityType)JBlockEntityTypeRegistry.COFFIN_TILE.get(), context -> new CoffinTileRenderer());
      registerClientCapabilityReceivers();
      Minecraft.getInstance().tell(EpitaphOverlay::preload);
   }

   @SubscribeEvent
   public static void onParticleFactoryRegistration(RegisterParticleProvidersEvent event) {
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.COMBO_BREAK.get(), ComboBreakerParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.COOLDOWN_CANCEL.get(), CooldownCancelParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.HITSPARK_1.get(), provider -> new HitsparkParticle.Factory(provider, 0.4F, 5));
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.HITSPARK_2.get(), provider -> new HitsparkParticle.Factory(provider, 0.66F, 6));
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.HITSPARK_3.get(), provider -> new HitsparkParticle.Factory(provider, 1.0F, 8));
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.BLOOD_HITSPARK_2.get(), provider -> new HitsparkParticle.Factory(provider, 0.66F, 6));
      event.registerSpriteSet(
         (ParticleType)JParticleTypeRegistry.INVERTED_HITSPARK_3.get(), provider -> new InvertedHitsparkParticle.Factory(provider, 1.0F, 8)
      );
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.STUN_SLASH.get(), provider -> new HitsparkParticle.Factory(provider, 0.6F, 6));
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.STUN_PIERCE.get(), provider -> new HitsparkParticle.Factory(provider, 0.6F, 6));
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.KCPARTICLE.get(), KCParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.BACKSTAB.get(), BackstabParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.SPEED_PARTICLE.get(), SpeedParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.BITES_THE_DUST.get(), BitesTheDustParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.BOOM_1.get(), BoomParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.PIXEL.get(), PixelParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.BLOCKSPARK.get(), provider -> new BlocksparkParticle.Factory(provider, 0.15F));
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.GO.get(), GoParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.DO.get(), GoParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.AURA_ARC.get(), AuraArcParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.AURA_BLOB.get(), AuraBlobParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.INVERSION.get(), InversionParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.BREATH.get(), BreathParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.SUN_LOCK_ON.get(), BackstabParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.LOCK_ON.get(), LockOnParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.PURPLE_HAZE_CLOUD.get(), PurpleHazeCloudParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.PURPLE_HAZE_PARTICLE.get(), PurpleHazeErraticParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.DAMAGE_NUMBER.get(), DamageNumberParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.HAMON_SPARK.get(), provider -> new HitsparkParticle.Factory(provider, 0.2F, 4));
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.LEMON.get(), LemonParticle.Factory::new);
      event.registerSpriteSet((ParticleType)JParticleTypeRegistry.METALLICA_MOSH.get(), MoshParticle.Factory::new);
   }

   private static void registerClientCapabilityReceivers() {
      NetworkManager.registerReceiver(Side.S2C, GrabCapability.GRAB_S2C, (buf, context) -> {
         int id = buf.readVarInt();
         if (Minecraft.getInstance().level != null) {
            Entity entity = Minecraft.getInstance().level.getEntity(id);
            if (entity == null) {
               return;
            }

            GrabCapability.getCapabilityOptional(entity).ifPresent(c -> c.applySyncPacket(buf));
         }
      });
      NetworkManager.registerReceiver(Side.S2C, MiscCapability.MISC_S2C, (buf, context) -> {
         int id = buf.readVarInt();
         if (Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(id) instanceof LivingEntity living) {
            MiscCapability.getCapabilityOptional(living).ifPresent(c -> c.applySyncPacket(buf));
         }
      });
      NetworkManager.registerReceiver(Side.S2C, StandCapability.STAND_S2C, (buf, context) -> {
         int id = buf.readInt();
         boolean noStand = buf.readBoolean();
         ResourceLocation standTypeId = noStand ? null : buf.readResourceLocation();
         StandType standType = standTypeId == null ? null : (StandType)JRegistries.STAND_TYPE_REGISTRY.get(standTypeId);
         int skin = buf.readInt();
         if (Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(id) instanceof LivingEntity livingEntity) {
            StandCapability.getCapabilityOptional(livingEntity).ifPresent(c -> {
               c.setTypeAndSkin(standType, skin, true);
               c.applySyncPacket(buf);
            });
         }
      });
      NetworkManager.registerReceiver(Side.S2C, GravityCapability.G_S2C, (buf, context) -> {
         int id = buf.readInt();
         CompoundTag nbt = buf.readNbt();
         if (Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(id) instanceof Player player) {
            GravityCapability.getCapabilityOptional(player).ifPresent(c -> c.deserializeNBT(nbt));
         }
      });
      NetworkManager.registerReceiver(Side.S2C, TimeStopCapability.TIME_S2C, (buf, context) -> {
         int id = buf.readInt();
         CompoundTag nbt = buf.readNbt();
         if (Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(id) instanceof Player player) {
            TimeStopCapability.getCapabilityOptional(player).ifPresent(c -> c.deserializeNBT(nbt));
         }
      });
      NetworkManager.registerReceiver(Side.S2C, BombTrackerCapability.BOMB_S2C, (buf, context) -> {
         LocalPlayer localPlayer = Minecraft.getInstance().player;
         if (localPlayer != null) {
            BombTrackerCapability.getCapabilityOptional(localPlayer).ifPresent(c -> c.applySyncPacket(buf));
         }
      });
      NetworkManager.registerReceiver(Side.S2C, CooldownsCapability.CD_S2C, (buf, context) -> {
         int id = buf.readInt();
         CompoundTag nbt = buf.readNbt();
         if (Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(id) instanceof Player player) {
            CooldownsCapability.getCapabilityOptional(player).ifPresent(c -> c.deserializeNBT(nbt));
         }
      });
      NetworkManager.registerReceiver(Side.S2C, GravityShiftCapability.GS_S2C, (buf, context) -> {
         int id = buf.readInt();
         CompoundTag nbt = buf.readNbt();
         if (Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(id) instanceof LivingEntity living) {
            GravityShiftCapability.getCapability(living).deserializeNBT(nbt);
         }
      });
      NetworkManager.registerReceiver(Side.S2C, HitPropertyCapability.HIT_S2C, (buf, context) -> {
         int id = buf.readVarInt();
         if (Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(id) instanceof LivingEntity livingEntity) {
            HitPropertyCapability.getCapabilityOptional(livingEntity).ifPresent(capability -> capability.applySyncPacket(buf));
         }
      });
      NetworkManager.registerReceiver(Side.S2C, HamonCapability.HAMON_S2C, (buf, context) -> {
         LocalPlayer localPlayer = Minecraft.getInstance().player;
         if (localPlayer != null) {
            HamonCapability.getCapabilityOptional(localPlayer).ifPresent(c -> c.applySyncPacket(buf));
         }
      });
      NetworkManager.registerReceiver(Side.S2C, VampireCapability.VAMP_S2C, (buf, context) -> {
         LocalPlayer localPlayer = Minecraft.getInstance().player;
         if (localPlayer != null) {
            VampireCapability.getCapabilityOptional(localPlayer).ifPresent(c -> c.applySyncPacket(buf));
         }
      });
      NetworkManager.registerReceiver(Side.S2C, GunslingerCapability.GUNSLINGER_S2C, (buf, context) -> {
         LocalPlayer localPlayer = Minecraft.getInstance().player;
         if (localPlayer != null) {
            GunslingerCapability.getCapabilityOptional(localPlayer).ifPresent(c -> c.applySyncPacket(buf));
         }
      });
      NetworkManager.registerReceiver(Side.S2C, ShockwaveHandlerCapability.SHOCK_S2C, (buf, context) -> {
         net.minecraft.client.multiplayer.ClientLevel clientWorld = Minecraft.getInstance().level;
         if (clientWorld != null) {
            ShockwaveHandlerCapability.getCapabilityOptional(clientWorld).ifPresent(shockwaveCap -> shockwaveCap.applySyncPacket(buf));
         }
      });
      NetworkManager.registerReceiver(Side.S2C, PhCapability.PH_S2C, (buf, context) -> {
         int id = buf.readInt();
         CompoundTag nbt = buf.readNbt();
         if (Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(id) instanceof Player player) {
            PhCapability.getCapabilityOptional(player).ifPresent(c -> c.deserializeNBT(nbt));
         }
      });
      NetworkManager.registerReceiver(Side.S2C, SpecCapability.SPEC_S2C, (buf, context) -> {
         int id = buf.readInt();
         CompoundTag nbt = buf.readNbt();
         if (Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(id) instanceof Player player) {
            SpecCapability.getCapabilityOptional(player).ifPresent(c -> c.deserializeNBT(nbt));
         }
      });
   }
}
