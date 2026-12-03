package net.arna.jcraft.client.registry;

import dev.architectury.registry.client.level.entity.EntityRendererRegistry;
import dev.architectury.registry.registries.RegistrySupplier;
import java.util.function.Consumer;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.client.renderer.entity.CarbonDioxideRadarRenderer;
import net.arna.jcraft.client.renderer.entity.HGNetRenderer;
import net.arna.jcraft.client.renderer.entity.SandTornadoRenderer;
import net.arna.jcraft.client.renderer.entity.SheerHeartAttackRenderer;
import net.arna.jcraft.client.renderer.entity.StandMeteorRenderer;
import net.arna.jcraft.client.renderer.entity.TrainingDummyRenderer;
import net.arna.jcraft.client.renderer.entity.ge.GEButterflyRenderer;
import net.arna.jcraft.client.renderer.entity.ge.GEFrogRenderer;
import net.arna.jcraft.client.renderer.entity.ge.GERScorpionRenderer;
import net.arna.jcraft.client.renderer.entity.ge.GESnakeRenderer;
import net.arna.jcraft.client.renderer.entity.ge.GETreeRenderer;
import net.arna.jcraft.client.renderer.entity.ge.GEVinesRenderer;
import net.arna.jcraft.client.renderer.entity.npc.AyaTsujiRenderer;
import net.arna.jcraft.client.renderer.entity.npc.DarbyOlderRenderer;
import net.arna.jcraft.client.renderer.entity.npc.DarbyYoungerRenderer;
import net.arna.jcraft.client.renderer.entity.npc.PetshopRenderer;
import net.arna.jcraft.client.renderer.entity.npc.SpecUserRenderer;
import net.arna.jcraft.client.renderer.entity.npc.TonpettyRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.AnkhRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.BisectRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.BlockProjectileRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.BloodProjectileRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.BubbleRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.BulletRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.GasCanRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.IceBranchRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.IcicleRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.ItemTossProjectileRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.KnifeRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.LargeIcicleRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.LaserProjectileRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.LifeDetectorRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.MatchRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.MeteorRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.ProjectileRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.RapierRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.RazorRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.RedBindRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.ScalpelRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.SunBeamRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.WSAcidRenderer;
import net.arna.jcraft.client.renderer.entity.stands.AerosmithRenderer;
import net.arna.jcraft.client.renderer.entity.stands.CMoonRenderer;
import net.arna.jcraft.client.renderer.entity.stands.ChariotRequiemRenderer;
import net.arna.jcraft.client.renderer.entity.stands.CreamRenderer;
import net.arna.jcraft.client.renderer.entity.stands.GoldExperienceRenderer;
import net.arna.jcraft.client.renderer.entity.stands.HorusRenderer;
import net.arna.jcraft.client.renderer.entity.stands.KQBTDRenderer;
import net.arna.jcraft.client.renderer.entity.stands.KingCrimsonRenderer;
import net.arna.jcraft.client.renderer.entity.stands.MadeInHeavenRenderer;
import net.arna.jcraft.client.renderer.entity.stands.MagiciansRedRenderer;
import net.arna.jcraft.client.renderer.entity.stands.MandomRenderer;
import net.arna.jcraft.client.renderer.entity.stands.MetallicaRenderer;
import net.arna.jcraft.client.renderer.entity.stands.PurpleHazeRenderer;
import net.arna.jcraft.client.renderer.entity.stands.SPTWRenderer;
import net.arna.jcraft.client.renderer.entity.stands.ShadowTheWorldRenderer;
import net.arna.jcraft.client.renderer.entity.stands.SilverChariotRenderer;
import net.arna.jcraft.client.renderer.entity.stands.StandEntityRenderer;
import net.arna.jcraft.client.renderer.entity.stands.StarPlatinumRenderer;
import net.arna.jcraft.client.renderer.entity.stands.TheFoolRenderer;
import net.arna.jcraft.client.renderer.entity.stands.TheHandRenderer;
import net.arna.jcraft.client.renderer.entity.stands.TheSunRenderer;
import net.arna.jcraft.client.renderer.entity.stands.TheWorldOverHeavenRenderer;
import net.arna.jcraft.client.renderer.entity.stands.WhiteSnakeRenderer;
import net.arna.jcraft.client.renderer.entity.vehicles.RoadRollerRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public interface JEntityRendererRegister {
   JEntityRendererRegister.RendererData<?>[] entries = new JEntityRendererRegister.RendererData[]{
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.STAR_PLATINUM, StarPlatinumRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.SPTW, SPTWRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.KING_CRIMSON, KingCrimsonRenderer::new),
      new JEntityRendererRegister.RendererData(
         JEntityTypeRegistry.D4C,
         context -> new StandEntityRenderer<>(
               context, b -> b.addRenderLayer(new StandEntityRenderer.StandHandItemsRenderLayer<>()), (StandType)JStandTypeRegistry.D4C.get(), 0.0F, 0.0F
            )
      ),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.CREAM, CreamRenderer::new),
      new JEntityRendererRegister.RendererData(
         JEntityTypeRegistry.KILLER_QUEEN,
         context -> new StandEntityRenderer<>(
               context,
               b -> b.addRenderLayer(new StandEntityRenderer.StandHandItemsRenderLayer<>()),
               (StandType)JStandTypeRegistry.KILLER_QUEEN.get(),
               -0.17453292F,
               -0.36F
            )
      ),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.KILLER_QUEEN_BITES_THE_DUST, KQBTDRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.SHEER_HEART_ATTACK, SheerHeartAttackRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.WHITE_SNAKE, WhiteSnakeRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.C_MOON, CMoonRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.MADE_IN_HEAVEN, MadeInHeavenRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.SHADOW_THE_WORLD, ShadowTheWorldRenderer::of),
      new JEntityRendererRegister.RendererData(
         JEntityTypeRegistry.THE_WORLD,
         context -> new StandEntityRenderer<>(
               context,
               b -> b.addRenderLayer(new StandEntityRenderer.StandHandItemsRenderLayer<>()),
               (StandType)JStandTypeRegistry.THE_WORLD.get(),
               -0.17453292F,
               -0.17453292F
            )
      ),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.THE_WORLD_OVER_HEAVEN, TheWorldOverHeavenRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.SILVER_CHARIOT, SilverChariotRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.MAGICIANS_RED, MagiciansRedRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.THE_FOOL, TheFoolRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.GOLD_EXPERIENCE, GoldExperienceRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.GE_TREE, GETreeRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.GE_VINES, GEVinesRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.GE_FROG, GEFrogRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.GE_SNAKE, GESnakeRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.GE_BUTTERFLY, GEButterflyRenderer::new),
      new JEntityRendererRegister.RendererData(
         JEntityTypeRegistry.HIEROPHANT_GREEN,
         context -> new StandEntityRenderer<>(
               context,
               b -> b.addRenderLayer(new StandEntityRenderer.StandHandItemsRenderLayer<>()),
               (StandType)JStandTypeRegistry.HIEROPHANT_GREEN.get(),
               0.0F,
               -0.2F
            )
      ),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.EMERALD, context -> new ProjectileRenderer(context, "emerald")),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.BISECT, BisectRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.HG_NET, HGNetRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.THE_SUN, TheSunRenderer::new),
      new JEntityRendererRegister.RendererData(
         JEntityTypeRegistry.GER,
         context -> new StandEntityRenderer<>(
               context,
               b -> b.addRenderLayer(new StandEntityRenderer.StandHandItemsRenderLayer<>()),
               (StandType)JStandTypeRegistry.GOLD_EXPERIENCE_REQUIEM.get(),
               0.0F,
               0.0F
            )
      ),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.GER_SCORPION, GERScorpionRenderer::new),
      new JEntityRendererRegister.RendererData(
         JEntityTypeRegistry.PURPLE_HAZE_DISTORTION,
         context -> new StandEntityRenderer<>(
               context,
               b -> b.addRenderLayer(new StandEntityRenderer.StandHandItemsRenderLayer<>()),
               (StandType)JStandTypeRegistry.PURPLE_HAZE_DISTORTION.get(),
               0.0F,
               0.0F
            )
      ),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.PURPLE_HAZE, PurpleHazeRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.HORUS, HorusRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.ICICLE, IcicleRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.LARGE_ICICLE, LargeIcicleRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.ICE_BRANCH, IceBranchRenderer::new),
      new JEntityRendererRegister.RendererData(
         JEntityTypeRegistry.CRAZY_DIAMOND,
         context -> new StandEntityRenderer<>(
               context,
               b -> b.addRenderLayer(new StandEntityRenderer.StandHandItemsRenderLayer<>()),
               (StandType)JStandTypeRegistry.CRAZY_DIAMOND.get(),
               0.0F,
               0.0F
            )
      ),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.AEROSMITH, AerosmithRenderer::of),
      new JEntityRendererRegister.RendererData(
         JEntityTypeRegistry.CINDERELLA, context -> new StandEntityRenderer<>(context, (StandType)JStandTypeRegistry.CINDERELLA.get())
      ),
      new JEntityRendererRegister.RendererData(
         JEntityTypeRegistry.OSIRIS, context -> new StandEntityRenderer<>(context, (StandType)JStandTypeRegistry.OSIRIS.get())
      ),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.ATUM, context -> new StandEntityRenderer<>(context, (StandType)JStandTypeRegistry.ATUM.get())),
      new JEntityRendererRegister.RendererData(
         JEntityTypeRegistry.DIVER_DOWN, context -> new StandEntityRenderer<>(context, (StandType)JStandTypeRegistry.DIVER_DOWN.get())
      ),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.CHARIOT_REQUIEM, ChariotRequiemRenderer::new),
      new JEntityRendererRegister.RendererData(
         JEntityTypeRegistry.DRAGONS_DREAM, context -> new StandEntityRenderer<>(context, (StandType)JStandTypeRegistry.DRAGONS_DREAM.get(), 0.0F, 1.5707F)
      ),
      new JEntityRendererRegister.RendererData(
         JEntityTypeRegistry.FOO_FIGHTERS, context -> new StandEntityRenderer<>(context, (StandType)JStandTypeRegistry.FOO_FIGHTERS.get())
      ),
      new JEntityRendererRegister.RendererData(
         JEntityTypeRegistry.GOO_GOO_DOLLS, context -> new StandEntityRenderer<>(context, (StandType)JStandTypeRegistry.GOO_GOO_DOLLS.get())
      ),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.LASER_PROJECTILE, LaserProjectileRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.BLOOD_PROJECTILE, BloodProjectileRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.BLOCK_PROJECTILE, BlockProjectileRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.KNIFE, KnifeRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.SCALPEL, ScalpelRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.RAZOR, RazorRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.ANKH, AnkhRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.BUBBLE, BubbleRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.LIFE_DETECTOR, LifeDetectorRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.RED_BIND, RedBindRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.SAND_TORNADO, SandTornadoRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.WS_ACID_PROJECTILE, WSAcidRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.SUN_BEAM, SunBeamRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.BULLET, BulletRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.RAPIER, RapierRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.METEOR, MeteorRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.PH_CAPSULE, context -> new ProjectileRenderer(context, "ph_capsule")),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.PURPLE_HAZE_CLOUD, JEntityRendererRegister::createEmpty),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.STAND_ARROW_PROJECTILE, context -> new ProjectileRenderer(context, "stand_arrow")),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.AEROBOMB, context -> new ProjectileRenderer(context, "aerobomb")),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.HAMON_WAVE, JEntityRendererRegister::createEmpty),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.GAS_CAN_PROJECTILE, GasCanRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.MATCH_PROJECTILE, MatchRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.ROAD_ROLLER, RoadRollerRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.PETSHOP, PetshopRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.AYA_TSUJI, AyaTsujiRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.DARBY_OLDER, DarbyOlderRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.DARBY_YOUNGER, DarbyYoungerRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.TONPETTY, TonpettyRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.METALLICA, MetallicaRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.THE_HAND, TheHandRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.MANDOM, MandomRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.STAND_METEOR, StandMeteorRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.CO2_RADAR, CarbonDioxideRadarRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.TRAINING_DUMMY, TrainingDummyRenderer::new),
      new JEntityRendererRegister.RendererData(JEntityTypeRegistry.ITEM_TOSS_PROJECTILE, ItemTossProjectileRenderer::new),
      new JEntityRendererRegister.RendererData(
         JEntityTypeRegistry.BRAWLER_SPEC_USER,
         context -> new SpecUserRenderer(context, JCraft.id("geo/humanoid.geo.json"), JCraft.id("textures/entity/jonathan.png"))
      ),
      new JEntityRendererRegister.RendererData(
         JEntityTypeRegistry.HAMON_SPEC_USER,
         context -> new SpecUserRenderer(context, JCraft.id("geo/hamon_monk.geo.json"), JCraft.id("textures/entity/hamon_spec_user.png"))
      ),
      new JEntityRendererRegister.RendererData(
         JEntityTypeRegistry.VAMPIRE_SPEC_USER,
         context -> new SpecUserRenderer(context, JCraft.id("geo/humanoid.geo.json"), JCraft.id("textures/entity/vampire_spec_user.png"))
      ),
      new JEntityRendererRegister.RendererData(
         JEntityTypeRegistry.ANUBIS_SPEC_USER,
         context -> new SpecUserRenderer(context, JCraft.id("geo/chaka.geo.json"), JCraft.id("textures/entity/chaka.png"))
      )
   };

   static void registerEntityRenderers(Consumer<JEntityRendererRegister.RendererData<?>> consumer) {
      for (JEntityRendererRegister.RendererData<?> entry : entries) {
         consumer.accept(entry);
      }
   }

   static <T extends Entity> EntityRenderer<T> createEmpty(Context ctx) {
      return new EntityRenderer<T>(ctx) {
         public ResourceLocation getTextureLocation(@NonNull T entity) {
            if (entity == null) {
               throw new NullPointerException("entity is marked non-null but is null");
            } else {
               return null;
            }
         }
      };
   }

   public static record RendererData<T extends Entity>(RegistrySupplier<? extends EntityType<? extends T>> supplier, EntityRendererProvider<T> provider) {
      public void registerFabric() {
         EntityRendererRegistry.register(this.supplier, this.provider);
      }
   }
}
