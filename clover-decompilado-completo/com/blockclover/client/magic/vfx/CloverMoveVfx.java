package com.blockclover.client.magic.vfx;

import com.blockclover.BlockClover;
import com.blockclover.client.clash.ClashContactClient;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.magic.ClientSekkeEffects;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.magic.CloverNoelleAudio;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.magic.CloverSwordAbility;
import com.blockclover.magic.motion.KnightLightMotion;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverLuckEventPayload;
import com.blockclover.network.CloverMagnaScorchPayload;
import com.blockclover.network.CloverMarsEventPayload;
import com.blockclover.network.CloverMimosaEventPayload;
import com.blockclover.network.CloverNoelleEventPayload;
import com.blockclover.network.CloverSekkeEventPayload;
import com.blockclover.network.CloverSpellReturnPayload;
import com.blockclover.network.DashContactPayload;
import com.blockclover.network.ModeStatePayload;
import com.blockclover.network.MoveHitFlashPayload;
import com.blockclover.network.SlamLandingPayload;
import com.blockclover.network.SpellContactPayload;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCueState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import org.jspecify.annotations.Nullable;

public final class CloverMoveVfx {
   private CloverMoveVfx() {
   }

   public static void register(IEventBus modBus) {
      CloverPhaseArenas.register();
      modBus.addListener(RegisterClientPayloadHandlersEvent.class, event -> {
         event.register(CloverSekkeEventPayload.TYPE, (p, context) -> ClientSekkeEffects.receive(p));
         event.register(CloverMarsEventPayload.TYPE, (p, context) -> ClientMarsEffects.receive(p));
         event.register(CloverLuckEventPayload.TYPE, (p, context) -> ClientLuckEffects.receive(p));
         event.register(MoveHitFlashPayload.TYPE, (p, context) -> CloverScreenFlash.hit(p));
         event.register(DashContactPayload.TYPE, (p, context) -> CloverDashContacts.accept(p));
         event.register(SpellContactPayload.TYPE, (p, context) -> ClashContactClient.onContact(p));
         event.register(CloverSpellReturnPayload.TYPE, (p, context) -> CloverReturnedSpellEffects.accept(p));
         event.register(SlamLandingPayload.TYPE, (p, context) -> CloverSlamLandings.accept(p));
         event.register(CloverMagnaScorchPayload.TYPE, (p, context) -> CloverMagnaEffects.accept(p));
         event.register(CloverNoelleEventPayload.TYPE, (p, context) -> {
            CloverNoelleEffects.accept(p);
            CloverNoelleAudio.accept(p);
         });
      });
      modBus.addListener(CloverVfxPipelines::register);
      modBus.addListener(CloverMagnaEffects::register);
      modBus.addListener(CloverNoelleEffects::register);
      modBus.addListener(ClientMimosaEffects::register);
      modBus.addListener(CloverFlankEchoes::register);
      modBus.addListener(CloverAntiMagicWardRenderer::register);
      modBus.addListener(CloverVfxHalo::register);
      modBus.addListener(CloverMoveVfx::registerReloadListener);
      modBus.addListener(CloverMoveVfx::registerGuiLayer);
      NeoForge.EVENT_BUS.addListener(CloverMoveVfx::onAfterLevel);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, RenderHandEvent.class, CloverMoveVfxRenderer.INSTANCE::onRenderHand);
      NeoForge.EVENT_BUS.addListener(CloverMoveVfx::onLoggingOut);
      NeoForge.EVENT_BUS.addListener(CloverMoveVfx::onLevelUnload);
      ClientCasts.addListener(CloverMoveVfx::onCastStart);
   }

   private static void onCastStart(CastStartPayload p) {
      CloverMoveDef def = CloverMoveVfxRenderer.def(p.moveId());
      CloverCastRig rig = def == null ? null : CloverCastRig.of(p);
      if (rig != null) {
         CloverSwordAbility sword = CloverSwordAbility.of(p.moveId());
         CloverVfxSource source = (CloverVfxSource)("yuno_wind_blades_shower".equals(p.moveId())
            ? new CloverYunoShowerSource(def, rig, p)
            : (
               "yuno_crescent_kamaitachi".equals(p.moveId())
                  ? new CloverYunoCrescentSource(def, rig, p)
                  : (
                     CloverRevchiEncounterSource.isBossCast(p)
                        ? new CloverRevchiEncounterSource(def, rig, p)
                        : (
                           ClientRevchiPrimarySource.isPlayerBinding(p)
                              ? new ClientRevchiPrimarySource(def, rig, p)
                              : (
                                 "bandit_rock_wall".equals(p.moveId())
                                    ? new BanditRockWallSource(def, rig, p)
                                    : (
                                       "scroll_steel_bulwark".equals(p.moveId())
                                          ? new SteelBulwarkSource(def, rig, p)
                                          : (
                                             "scroll_falling_bell".equals(p.moveId())
                                                ? new FallingBellSource(def, rig, p)
                                                : (
                                                   "scroll_veil_of_night".equals(p.moveId())
                                                      ? new VeilOfNightSource(def, rig, p)
                                                      : (
                                                         "tome_confinement".equals(p.moveId())
                                                            ? new TomeConfinementSource(def, rig, p)
                                                            : (
                                                               "tome_binding".equals(p.moveId())
                                                                  ? new TomeBindingSource(def, rig, p)
                                                                  : (
                                                                     "tome_reversal".equals(p.moveId())
                                                                        ? new TomeReversalSource(def, rig, p)
                                                                        : (
                                                                           "scroll_skyward_gale".equals(p.moveId())
                                                                              ? new SkywardGaleSource(def, rig, p)
                                                                              : (
                                                                                 "scroll_sky_spear_thunderfall".equals(p.moveId())
                                                                                    ? new SkySpearThunderfallSource(def, rig, p)
                                                                                    : (
                                                                                       "scroll_mirror_masquerade".equals(p.moveId())
                                                                                          ? new MirrorMasqueradeSource(def, rig, p)
                                                                                          : (
                                                                                             "scroll_crimson_bloodthorn".equals(p.moveId())
                                                                                                ? new CrimsonBloodthornSource(def, rig, p)
                                                                                                : (
                                                                                                   "asta_hilt_check".equals(p.moveId())
                                                                                                      ? new CloverMoveCoreVfxSource(
                                                                                                         def,
                                                                                                         rig,
                                                                                                         CloverMoveMotion.forMove(def),
                                                                                                         layer -> hiltLayerVisible(p, layer, rig.skills())
                                                                                                      )
                                                                                                      : (
                                                                                                         p.moveId().startsWith("mimosa_")
                                                                                                            ? new CloverMimosaSource(def, rig, p)
                                                                                                            : (
                                                                                                               CloverSekkeKit.isPage(p.moveId())
                                                                                                                  ? new CloverSekkeSource(def, rig, p)
                                                                                                                  : (
                                                                                                                     CloverLotusKit.isPage(p.moveId())
                                                                                                                        ? new CloverLotusSource(def, rig, p)
                                                                                                                        : (
                                                                                                                           CloverHeathKit.isPage(p.moveId())
                                                                                                                              ? new CloverHeathSource(
                                                                                                                                 def, rig, p
                                                                                                                              )
                                                                                                                              : (
                                                                                                                                 p.moveId()
                                                                                                                                          .equals(
                                                                                                                                             "noelle_water_shield"
                                                                                                                                          )
                                                                                                                                       || p.moveId()
                                                                                                                                          .equals(
                                                                                                                                             "noelle_sea_dragons_nest"
                                                                                                                                          )
                                                                                                                                    ? CloverNoelleEffects.windup(
                                                                                                                                       def, p
                                                                                                                                    )
                                                                                                                                    : (
                                                                                                                                       "asta_demon_slayer_dash_slash"
                                                                                                                                             .equals(p.moveId())
                                                                                                                                          ? new CloverDashContacts(
                                                                                                                                             def, rig
                                                                                                                                          )
                                                                                                                                          : (
                                                                                                                                             "magna_flame_rope_binding"
                                                                                                                                                   .equals(
                                                                                                                                                      p.moveId()
                                                                                                                                                   )
                                                                                                                                                ? new CloverMagnaRopeSource(
                                                                                                                                                   def, rig, p
                                                                                                                                                )
                                                                                                                                                : (
                                                                                                                                                   "magna_exploding_buckshot"
                                                                                                                                                         .equals(
                                                                                                                                                            p.moveId()
                                                                                                                                                         )
                                                                                                                                                      ? new CloverBuckshotSource(
                                                                                                                                                         def,
                                                                                                                                                         rig,
                                                                                                                                                         p
                                                                                                                                                      )
                                                                                                                                                      : (
                                                                                                                                                         CloverMagnaProjectileSource.uses(
                                                                                                                                                               p.moveId()
                                                                                                                                                            )
                                                                                                                                                            ? new CloverMagnaProjectileSource(
                                                                                                                                                               def,
                                                                                                                                                               rig,
                                                                                                                                                               p
                                                                                                                                                            )
                                                                                                                                                            : new CloverMoveCoreVfxSource(
                                                                                                                                                               def,
                                                                                                                                                               rig,
                                                                                                                                                               CloverMoveMotion.forMove(
                                                                                                                                                                  def
                                                                                                                                                               ),
                                                                                                                                                               sword
                                                                                                                                                                        != null
                                                                                                                                                                     && sword.kind()
                                                                                                                                                                        .equals(
                                                                                                                                                                           "slam"
                                                                                                                                                                        )
                                                                                                                                                                  ? layer -> layer.start()
                                                                                                                                                                     < sword.arrival()
                                                                                                                                                                  : (
                                                                                                                                                                     p.moveId()
                                                                                                                                                                           .startsWith(
                                                                                                                                                                              "knight_"
                                                                                                                                                                           )
                                                                                                                                                                        ? layer -> knightLayerVisible(
                                                                                                                                                                           p,
                                                                                                                                                                           layer
                                                                                                                                                                        )
                                                                                                                                                                        : (
                                                                                                                                                                           p.moveId()
                                                                                                                                                                                 .startsWith(
                                                                                                                                                                                    "mage_"
                                                                                                                                                                                 )
                                                                                                                                                                              ? layer -> !layer.id()
                                                                                                                                                                                 .equals(
                                                                                                                                                                                    "tell"
                                                                                                                                                                                 )
                                                                                                                                                                              : null
                                                                                                                                                                        )
                                                                                                                                                                  )
                                                                                                                                                            )
                                                                                                                                                      )
                                                                                                                                                )
                                                                                                                                          )
                                                                                                                                    )
                                                                                                                              )
                                                                                                                        )
                                                                                                                  )
                                                                                                            )
                                                                                                      )
                                                                                                )
                                                                                          )
                                                                                    )
                                                                              )
                                                                        )
                                                                  )
                                                            )
                                                      )
                                                )
                                          )
                                    )
                              )
                        )
                  )
            ));
         CloverActiveCasts.start(p.entityId(), p.moveId(), source, p.startTick(), p.origin().x, p.groundY(), p.origin().z, p.yaw());
      }
   }

   public static void releasedEffect(CastStartPayload p) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null
         && level.getEntity(p.entityId()) != null
         && !ClientFightGroups.hasGhost(p.entityId())
         && CloverCastService.hasReleasedEffect(p.moveId())) {
         CloverVfxMove move = CloverMoveVfxRenderer.move(p.moveId());
         CloverMoveDef def = CloverMoveVfxRenderer.def(p.moveId());
         if (move != null && def != null && CloverCastRules.startTickPlayable(p.startTick(), level.getGameTime(), (int)Math.ceil(move.lastTick()))) {
            CloverCastRig rig = CloverCastRig.of(p);
            if (rig != null) {
               CloverMoveMotion motion = CloverMoveMotion.forMove(def);
               CloverMoveCoreVfxSource source = new CloverMoveCoreVfxSource(def, rig, motion);
               CloverActiveCasts.Cast full = new CloverActiveCasts.Cast(
                  p.entityId(), move, source, p.startTick(), p.origin().x, p.groundY(), p.origin().z, p.yaw()
               );
               BanditHazardSource essential = new BanditHazardSource(def, rig, motion);
               CloverActiveCasts.releasedEffect(
                  full, new CloverActiveCasts.Cast(p.entityId(), move, essential, p.startTick(), p.origin().x, p.groundY(), p.origin().z, p.yaw())
               );
            }
         }
      }
   }

   private static boolean knightLayerVisible(CastStartPayload cast, CloverMoveDef.Layer layer) {
      if (ClientFightGroups.hasGhost(cast.entityId())) {
         return false;
      } else {
         LocalPlayer viewer = Minecraft.getInstance().player;
         if (viewer == null
            || viewer.getId() != cast.entityId()
            || !layer.id().startsWith("tell") && (!cast.moveId().equals("knight_flash_step") || !layer.id().startsWith("line_"))) {
            if (cast.moveId().equals("knight_piercing_ray")
               && Double.isFinite(CloverClashEffects.stoppedAt(cast.entityId(), cast.moveId(), cast.startTick(), 0))) {
               String var5 = layer.id();

               return switch (var5) {
                  case "beam", "muzzle", "shock", "splash", "beam_motes", "beam_glints", "beam_streaks", "far_glints" -> false;
                  default -> true;
               };
            } else {
               CloverMoveDef.Params params = layer.params();
               if (!params.json().has("k")) {
                  return true;
               } else {
                  int piece = (int)params.num("k", 0.0);
                  if (cast.moveId().startsWith("knight_judgment_swords_")) {
                     piece = KnightLightMotion.strikeIndex(piece);
                  } else {
                     if (!cast.moveId().equals("knight_arrows_of_judgment") || !params.json().has("w")) {
                        return true;
                     }

                     piece += 7 * (int)params.num("w", 0.0);
                  }

                  return Double.isNaN(CloverClashEffects.stoppedAt(cast.entityId(), cast.moveId(), cast.startTick(), piece));
               }
            }
         } else {
            return false;
         }
      }
   }

   private static boolean hiltLayerVisible(CastStartPayload p, CloverMoveDef.Layer layer, SkillBuild build) {
      if (layer.isSkillCueLayer()) {
         return false;
      } else if (layer.hiltCheck() == null || build != null && build.active(layer.hiltCheck())) {
         if (layer.requiresSwordHit()) {
            String startStr = String.valueOf(p.startTick());

            for (SkillCueState cue : ClientSkills.cues(p.entityId())) {
               if ("hilt_hit".equals(cue.kind()) && startStr.equals(cue.text("castStart", ""))) {
                  return true;
               }
            }

            return false;
         } else {
            return true;
         }
      } else {
         return false;
      }
   }

   @Nullable
   public static Vec3 auditFlowerfieldCenter(int caster, long start, double castAge) {
      CloverActiveCasts.Cast cast = CloverActiveCasts.get(caster, start, "mimosa_flowerbud_shot");
      return cast != null && cast.source() instanceof CloverMimosaSource mimosa ? mimosa.auditFlowerfieldWorldCenter(castAge) : null;
   }

   @Nullable
   public static double[] auditFlowerfieldDrawn(int caster, long start) {
      CloverActiveCasts.Cast cast = CloverActiveCasts.get(caster, start, "mimosa_flowerbud_shot");
      return cast != null && cast.source() instanceof CloverMimosaSource mimosa ? mimosa.auditFlowerfieldDrawn() : null;
   }

   public static void resumeMimosa(CloverMimosaEventPayload e) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && CloverActiveCasts.get(e.casterId(), e.start(), e.move()) == null) {
         Entity caster = mc.level.getEntity(e.casterId());
         CloverMoveDef def = CloverMoveVfxRenderer.def(e.move());
         CloverVfxMove art = CloverMoveVfxRenderer.move(e.move());
         if (caster != null && def != null && art != null) {
            Vec3 origin = caster.position();
            CastStartPayload p = new CastStartPayload(e.casterId(), e.move(), e.start(), origin, caster.getYRot(), 0.0F, e.pos(), origin.y, 0);
            CloverCastRig rig = CloverCastRig.of(p);
            if (rig != null) {
               CloverActiveCasts.resume(
                  new CloverActiveCasts.Cast(e.casterId(), art, new CloverMimosaSource(def, rig, p), e.start(), origin.x, origin.y, origin.z, p.yaw())
               );
            }
         }
      }
   }

   public static void robeMode(ModeStatePayload mode) {
      if (mode.moveId().equals("mimosa_princess_healing_flower_robe")) {
         if (mode.stopped()) {
            CloverActiveCasts.remove(mode.entityId(), mode.startTick());
         } else if (CloverActiveCasts.get(mode.entityId(), mode.startTick(), mode.moveId()) == null) {
            CloverMoveDef def = CloverMoveVfxRenderer.def(mode.moveId());
            CloverVfxMove art = CloverMoveVfxRenderer.move(mode.moveId());
            CastStartPayload p = new CastStartPayload(
               mode.entityId(), mode.moveId(), mode.startTick(), mode.origin(), mode.yaw(), 0.0F, mode.origin(), mode.groundY(), mode.seed()
            );
            CloverCastRig rig = def == null ? null : CloverCastRig.of(p);
            if (art != null && rig != null) {
               CloverActiveCasts.resume(
                  new CloverActiveCasts.Cast(
                     mode.entityId(), art, new CloverMimosaSource(def, rig, p), p.startTick(), p.origin().x, p.groundY(), p.origin().z, p.yaw()
                  )
               );
            }
         }
      }
   }

   private static void registerReloadListener(AddClientReloadListenersEvent event) {
      event.addListener(BlockClover.id("move_vfx"), (ResourceManagerReloadListener)resources -> {
         CloverFlankEchoes.clear();
         CloverAntiMagicWardRenderer.clear();
         CloverSlamLandings.clear();
         CloverMagnaEffects.clear();
         CloverNoelleEffects.clear();
         CloverClashEffects.clear();
         CloverReturnedSpellEffects.clear();
         CloverMoveVfxRenderer.INSTANCE.reload(resources);
      });
   }

   private static void registerGuiLayer(RegisterGuiLayersEvent event) {
      event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, BlockClover.id("move_screen_flash"), CloverScreenFlash::render);
   }

   private static void onAfterLevel(AfterLevel event) {
      CloverMoveVfxRenderer.INSTANCE.onAfterLevel(event);
      CloverFlankEchoes.render(event);
      CloverAntiMagicWardRenderer.render(event);
   }

   private static void onLoggingOut(LoggingOut event) {
      clear();
      CloverMoveVfxRenderer.INSTANCE.releaseSheets();
   }

   private static void onLevelUnload(Unload event) {
      if (event.getLevel().isClientSide()) {
         clear();
      }
   }

   public static void clear() {
      ClientMarsEffects.clear();
      ClientLuckEffects.clear();
      ClientSekkeEffects.clear();
      ClientMimosaEffects.clear();
      CloverScreenFlash.clear();
      CloverActiveCasts.clear();
      CloverSlamLandings.clear();
      CloverMagnaEffects.clear();
      CloverNoelleEffects.clear();
      CloverClashEffects.clear();
      CloverReturnedSpellEffects.clear();
      CloverFlankEchoes.clear();
      CloverAntiMagicWardRenderer.clear();
      CloverMoveVfxRenderer.clearSkillCues();
      CloverMoveVfxRenderer.INSTANCE.free();
   }
}
