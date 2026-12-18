package com.blockclover.client.qa.scenario;

import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.relic.MirrorMasqueradeCopyRenderer;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.relic.RelicKeys;
import com.blockclover.combat.Combat;
import com.blockclover.combat.TellPayload;
import com.blockclover.combat.Tells;
import com.blockclover.encounter.SoftWallRules;
import com.blockclover.encounter.SoftWalls;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.registry.CloverSounds;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicSpells;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.Slot;
import com.blockclover.relic.spell.MirrorMasqueradeCopyEntity;
import com.blockclover.relic.spell.MirrorMasqueradeSpell;
import com.blockclover.relic.spell.ScrollServer;
import com.blockclover.relic.spell.SkySpearThunderfallSpell;
import com.blockclover.relic.spell.SkywardGaleSpell;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class RelicThreeScrollsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int HOME_X = 1440;
   private static final int HOME_Z = -1288;
   private static final String ALLY_TEAM = "qa_three_scrolls_ally";
   private static final String[] ALL_SOUNDS = new String[]{
      "scroll_gale_gather",
      "scroll_gale_launch",
      "scroll_gale_glide",
      "scroll_gale_land",
      "sky_spear_call_whoosh",
      "sky_spear_call_zip",
      "sky_spear_gather_wind",
      "sky_spear_gather_rumble",
      "sky_spear_gather_static",
      "sky_spear_lock",
      "sky_spear_leader",
      "sky_spear_clap_crack",
      "sky_spear_clap_body",
      "sky_spear_clap_roll",
      "sky_spear_static_ring",
      "mirror_cast_chime",
      "mirror_flash_whoosh",
      "mirror_portal_ring",
      "mirror_portal_break",
      "mirror_masquerade_hum",
      "mirror_copy_hit_crack",
      "mirror_copy_hit_cascade",
      "mirror_expiry_shatter",
      "mirror_expiry_chime"
   };
   private static volatile boolean wallHooked;
   private static volatile ServerPlayer wallPlayer;
   private static volatile List<SoftWallRules.Wall> activeWalls = List.of();
   private static volatile double trackedPeakY = -1000.0;
   private static volatile double trackedMaxZ = -1.0E9;
   private int floorY;
   private long castStart = Long.MIN_VALUE;
   private final int[] aimStreak = new int[]{0};
   private final List<Entity> spawned = new ArrayList<>();
   private Mob foeCore;
   private Mob foeRing;
   private Mob allyCore;
   private Mob npc;
   private Mob mirrorFoe;
   private Mob mirrorAlly;
   private AbstractArrow mirrorArrow;
   private double galePeakY;
   private double galeMaxZ;
   private float healthBefore;
   private float foeHealthBefore;
   private boolean sawMidFlight;

   @Override
   public String description() {
      return "Skyward Gale, Sky Spear Thunderfall, and Mirror Masquerade: looks, sounds, server rules, ceilings, soft walls, NPC casts, cleanup, and game pictures";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static void run(ServerPlayer p, String command) {
      MinecraftServer srv = p.level().getServer();
      srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack().withSuppressedOutput(), command);
   }

   private long age(Minecraft mc) {
      return mc.level.getGameTime() - this.castStart;
   }

   private void stepTo(ClientAudit.Script s, String tag, int targetAge) {
      s.action(tag + "_step", GAME, 0.0F, (mc, a) -> server(mc, p -> {
         long left = this.castStart + targetAge - p.level().getServer().overworld().getGameTime();
         if (left > 0L) {
            run(p, "tick step " + left);
         }

         return null;
      }));
      s.waitForTicks(tag + "_at", GAME, 0.0F, 60, 10.0F, mc -> this.age(mc) >= targetAge);
   }

   private void equipScroll(ClientAudit.Script s, String tag, String id, int count) {
      s.action(tag + "_equip", GAME, 0.2F, (mc, a) -> server(mc, p -> {
         p.getInventory().clearContent();
         RelicService.set(p, RelicState.EMPTY.grant(id, count).equip(Slot.SCROLL, id));
         return null;
      }));
      s.waitFor(
         tag + "_client_ready",
         GAME,
         0.2F,
         12.0F,
         mc -> id.equals(RelicClientState.equippedScroll()) && RelicClientState.scrollCount(id) == count && mc.player.onGround()
      );
   }

   private void pressScrollAndTrack(ClientAudit.Script s, String tag) {
      s.action(tag + "_ready", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         RelicService.set(p, RelicService.get(p).startCooldown(Slot.SCROLL, p.level().getServer().overworld().getGameTime(), 0));
         return null;
      }));
      s.waitFor(
         tag + "_idle",
         GAME,
         0.1F,
         20.0F,
         mc -> server(
            mc, p -> CloverCastService.casting(p) == null && RelicService.get(p).isReady(Slot.SCROLL, p.level().getServer().overworld().getGameTime())
         )
      );
      s.action(tag + "_press", GAME, 0.1F, (mc, a) -> ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL));
      s.waitForTicks(tag + "_started", GAME, 0.0F, 25, 8.0F, mc -> server(mc, p -> {
         CloverCastService.Running running = CloverCastService.casting(p);
         if (running != null && running.slot() == Slot.SCROLL) {
            this.castStart = running.startTick();
            return true;
         } else {
            return false;
         }
      }));
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ClientAudit.AnyScreen.class, 0.5F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_if_dead", ClientAudit.AnyScreen.class, 0.5F, (mc, a) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.waitFor("alive", GAME, 0.3F, 20.0F, mc -> mc.player.isAlive() && mc.gui.screen() == null);
      int[] n = new int[]{0};

      for (String c : new String[]{
         "tick unfreeze", "time set noon", "weather clear", "gamerule advance_time false", "gamemode adventure @p", "clear @p", "effect clear @p"
      }) {
         s.command("stage_" + n[0]++, GAME, 0.2F, c);
      }

      s.action("arena", GAME, 0.5F, (mc, a) -> server(mc, p -> {
         if (!wallHooked) {
            wallHooked = true;
            NeoForge.EVENT_BUS.addListener(Post.class, e -> {
               ServerPlayer wp = wallPlayer;
               List<SoftWallRules.Wall> ws = activeWalls;
               if (wp != null && !ws.isEmpty() && !wp.isRemoved()) {
                  SoftWalls.apply(wp, ws);
                  trackedPeakY = Math.max(trackedPeakY, wp.getY());
                  trackedMaxZ = Math.max(trackedMaxZ, wp.getZ());
               }
            });
         }

         ServerLevel level = p.level().getServer().overworld();
         this.floorY = level.getChunk(90, -81).getHeight(Types.MOTION_BLOCKING, 1440, -1288) + 1;
         this.clearArena(level);
         this.resetPlayer(p, level, 0.0F, 12.0F);
         Scoreboard sb = level.getScoreboard();
         PlayerTeam team = sb.getPlayerTeam("qa_three_scrolls_ally");
         if (team == null) {
            team = sb.addPlayerTeam("qa_three_scrolls_ally");
         }

         team.setAllowFriendlyFire(false);
         sb.addPlayerToTeam(p.getScoreboardName(), team);
         return null;
      }));
      s.action("shoulder_cam", GAME, 0.2F, (mc, a) -> {
         CloverClientConfig.clearFramingPreview();
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         mc.gui.hud.getChat().clearMessages(true);
      });
      s.check("all_24_sounds_registered", GAME, 0.0F, mc -> {
         ArrayList<String> missing = new ArrayList<>();

         for (String sound : ALL_SOUNDS) {
            if (CloverSounds.move("road/" + sound) == null) {
               missing.add(sound);
            }
         }

         s.log("missing scroll sounds: " + missing);
         return missing.isEmpty();
      });
      s.check("relic_switch_off_blocks_all_three", GAME, 0.0F, mc -> server(mc, p -> {
         RelicSwitch.qaForceOff(true);

         Boolean var5;
         try {
            boolean g = RelicSpells.get("scroll_skyward_gale").canStart(p);
            boolean t = RelicSpells.get("scroll_sky_spear_thunderfall").canStart(p);
            boolean m = CloverCastService.tryCastRelic(p, Slot.SCROLL, "scroll_mirror_masquerade");
            s.log("switch off results: gale=" + g + " spear=" + t + " mirror=" + m);
            var5 = !g && !t && !m;
         } finally {
            RelicSwitch.qaForceOff(false);
         }

         return var5;
      }));
      this.equipScroll(s, "gale", "scroll_skyward_gale", 3);
      s.action("gale_low_roof", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         placeRoof(p.level(), 1440, -1288, this.floorY + 2, 2);
         return null;
      }));
      s.check("gale_low_roof_refused_unspent", GAME, 0.1F, mc -> server(mc, p -> {
         boolean started = CloverCastService.tryCastRelic(p, Slot.SCROLL, "scroll_skyward_gale");
         int left = RelicService.get(p).count("scroll_skyward_gale");
         s.log("gale low roof: started=" + started + " scrollsLeft=" + left + " casting=" + CloverCastService.casting(p));
         return !started && left == 3 && CloverCastService.casting(p) == null;
      }));
      s.action("gale_clear_low_roof", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         clearRoof(p.level(), 1440, -1288, this.floorY + 2, 2);
         return null;
      }));
      s.action("gale_mid_roof", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         placeRoof(p.level(), 1440, -1288, this.floorY + 5, 4);
         this.healthBefore = p.getHealth();
         this.galePeakY = this.floorY;
         return null;
      }));
      this.pressScrollAndTrack(s, "gale_roof");
      s.waitForTicks("gale_roof_flight", GAME, 0.0F, 140, 12.0F, mc -> server(mc, p -> {
         this.galePeakY = Math.max(this.galePeakY, p.getY());
         return this.age(mc) >= 35L && !SkywardGaleSpell.isFlying(p) && p.onGround();
      }));
      s.check("gale_mid_roof_capped_safe", GAME, 0.1F, mc -> server(mc, p -> {
         double rise = this.galePeakY - this.floorY;
         s.log(String.format(Locale.ROOT, "gale mid roof: rise=%.2f (cap < 3.4), hp=%.1f/%.1f", rise, p.getHealth(), this.healthBefore));
         return rise >= 1.5 && rise <= 3.5 && p.getHealth() >= this.healthBefore;
      }));
      s.action("gale_clear_mid_roof", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         clearRoof(p.level(), 1440, -1288, this.floorY + 5, 4);
         this.resetPlayer(p, p.level(), 0.0F, 10.0F);
         return null;
      }));
      s.waitForTicks("gale_roof_cast_done", GAME, 0.0F, 160, 12.0F, mc -> server(mc, p -> CloverCastService.casting(p) == null));
      s.action("gale_soft_wall_setup", GAME, 0.2F, (mc, a) -> server(mc, p -> {
         this.resetPlayer(p, p.level(), 0.0F, 10.0F);
         SoftWallRules.Wall wall = new SoftWallRules.Wall(new Vec3(1440.5, this.floorY, -1282.5), 0.0F, 16.0F, false, false);
         activeWalls = List.of(wall);
         wallPlayer = p;
         SoftWalls.apply(p, activeWalls);
         this.healthBefore = p.getHealth();
         this.galePeakY = this.floorY;
         this.galeMaxZ = p.getZ();
         trackedPeakY = p.getY();
         trackedMaxZ = p.getZ();
         this.sawMidFlight = false;
         return null;
      }));
      s.waitFor("gale_aim_forward", GAME, 0.0F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, new Vec3(1440.5, this.floorY + 1.5, -1275.5), this.aimStreak));
      this.pressScrollAndTrack(s, "gale_open");
      s.command("gale_freeze", GAME, 0.0F, "tick freeze");
      this.stepTo(s, "gale_t25", 25);
      s.capture("skyward_gale_launch", GAME, 0.05F);
      this.stepTo(s, "gale_t32", 32);
      s.action("gale_sample_32", GAME, 0.0F, (mc, a) -> server(mc, p -> {
         this.galePeakY = Math.max(this.galePeakY, p.getY());
         this.galeMaxZ = Math.max(this.galeMaxZ, p.getZ());
         this.sawMidFlight = p.getY() > this.floorY + 8.0;
         s.log(String.format(Locale.ROOT, "gale t32: pos=(%.2f,%.2f,%.2f) qa=%s", p.getX(), p.getY(), p.getZ(), SkywardGaleSpell.qa(p)));
         return null;
      }));
      this.stepTo(s, "gale_t38", 38);
      s.action("gale_sample_38", GAME, 0.0F, (mc, a) -> server(mc, p -> {
         this.galePeakY = Math.max(this.galePeakY, p.getY());
         this.galeMaxZ = Math.max(this.galeMaxZ, p.getZ());
         s.log(String.format(Locale.ROOT, "gale t38: pos=(%.2f,%.2f,%.2f) qa=%s", p.getX(), p.getY(), p.getZ(), SkywardGaleSpell.qa(p)));
         return null;
      }));
      s.capture("skyward_gale_glide", GAME, 0.05F);
      s.command("gale_unfreeze", GAME, 0.0F, "tick unfreeze");
      s.waitForTicks("gale_open_landed", GAME, 0.0F, 160, 12.0F, mc -> server(mc, p -> {
         this.galePeakY = Math.max(this.galePeakY, p.getY());
         this.galeMaxZ = Math.max(this.galeMaxZ, p.getZ());
         return this.age(mc) >= 55L && !SkywardGaleSpell.isFlying(p) && p.onGround();
      }));
      s.check(
         "gale_open_launch_softwall_zero_fall",
         GAME,
         0.1F,
         mc -> server(
            mc,
            p -> {
               double peakY = Math.max(this.galePeakY, trackedPeakY);
               double maxZ = Math.max(this.galeMaxZ, trackedMaxZ);
               double rise = peakY - this.floorY;
               double fwd = maxZ - -1287.5;
               boolean reachedAir = this.sawMidFlight || rise >= 8.5;
               s.log(
                  String.format(
                     Locale.ROOT,
                     "gale open: rise=%.2f fwd=%.2f (wall at 5.0) endZ=%.2f hp=%.1f/%.1f mid=%s qa=%s",
                     rise,
                     fwd,
                     p.getZ() - -1287.5,
                     p.getHealth(),
                     this.healthBefore,
                     reachedAir,
                     SkywardGaleSpell.qa(p)
                  )
               );
               activeWalls = List.of();
               wallPlayer = null;
               SoftWalls.clear(p);
               return reachedAir && rise >= 8.5 && fwd >= 1.5 && maxZ <= -1282.35 && p.getHealth() >= this.healthBefore;
            }
         )
      );
      s.waitForTicks("gale_open_cast_done", GAME, 0.0F, 120, 10.0F, mc -> server(mc, p -> CloverCastService.casting(p) == null));
      s.action("gale_npc_spawn", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         this.npc = this.spawnHusk(p, 1440.5, this.floorY, -1277.5, 180.0F, true, true);
         return null;
      }));
      s.check("gale_npc_cast", GAME, 0.1F, mc -> server(mc, p -> CloverCastService.tryCastNpc(this.npc, "scroll_skyward_gale", p::position)));
      s.waitForTicks("gale_npc_airborne", GAME, 0.0F, 50, 8.0F, mc -> server(mc, p -> this.npc.getY() > this.floorY + 1.5));
      s.action("gale_npc_discard", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         this.npc.discard();
         return null;
      }));
      s.check("gale_npc_cleaned", GAME, 0.1F, mc -> server(mc, p -> !SkywardGaleSpell.isFlying(this.npc)));
      this.equipScroll(s, "spear", "scroll_sky_spear_thunderfall", 2);
      s.action("spear_low_roof_setup", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         this.resetPlayer(p, p.level(), 0.0F, 12.0F);
         placeRoof(p.level(), 1440, -1278, this.floorY + 2, 2);
         this.foeCore = this.spawnHusk(p, 1440.5, this.floorY, -1277.5, 180.0F, true, true);
         return null;
      }));
      s.waitFor("spear_aim_low_roof", GAME, 0.0F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, new Vec3(1440.5, this.floorY + 0.9, -1277.5), this.aimStreak));
      s.check("spear_low_roof_refused_unspent", GAME, 0.1F, mc -> server(mc, p -> {
         boolean started = CloverCastService.tryCastRelic(p, Slot.SCROLL, "scroll_sky_spear_thunderfall");
         int left = RelicService.get(p).count("scroll_sky_spear_thunderfall");
         s.log("spear low roof: started=" + started + " scrollsLeft=" + left);
         return !started && left == 2;
      }));
      s.action("spear_clear_low_roof", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         clearRoof(p.level(), 1440, -1278, this.floorY + 2, 2);
         this.foeCore.setHealth(100.0F);
         this.foeRing = this.spawnHusk(p, 1443.1, this.floorY, -1277.5, 180.0F, true, true);
         this.allyCore = this.spawnHusk(p, 1439.7, this.floorY, -1277.5, 180.0F, true, true);
         ServerLevel level = p.level();
         PlayerTeam team = level.getScoreboard().getPlayerTeam("qa_three_scrolls_ally");
         if (team != null) {
            level.getScoreboard().addPlayerToTeam(this.allyCore.getScoreboardName(), team);
         }

         this.healthBefore = p.getHealth();
         return null;
      }));
      s.waitFor("spear_aim_open", GAME, 0.0F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, new Vec3(1440.5, this.floorY + 0.9, -1277.5), this.aimStreak));
      this.pressScrollAndTrack(s, "spear_open");
      s.command("spear_freeze", GAME, 0.0F, "tick freeze");
      this.stepTo(s, "spear_t24", 24);
      s.check(
         "spear_tell_active",
         GAME,
         0.0F,
         mc -> server(
            mc,
            p -> {
               TellPayload tell = Tells.active(p);
               CloverGrimoires.Move mv = CloverGrimoires.move("scroll_sky_spear_thunderfall");
               s.log(
                  "spear t24: tell="
                     + tell
                     + " qa="
                     + SkySpearThunderfallSpell.qa(p)
                     + " lockTick="
                     + (mv == null ? -1 : mv.lockTick())
                     + " age="
                     + (p.level().getGameTime() - this.castStart)
               );
               return tell != null;
            }
         )
      );
      this.stepTo(s, "spear_t40", 40);
      s.capture("sky_spear_impact", GAME, 0.05F);
      this.stepTo(s, "spear_t43", 43);
      s.capture("sky_spear_shock", GAME, 0.05F);
      s.command("spear_unfreeze", GAME, 0.0F, "tick unfreeze");
      s.check(
         "spear_core_ring_ally_results",
         GAME,
         0.2F,
         mc -> server(
            mc,
            p -> {
               float coreHp = this.foeCore.getHealth();
               float ringHp = this.foeRing.getHealth();
               float allyHp = this.allyCore.getHealth();
               boolean coreSlow = SkySpearThunderfallSpell.isSlowed(this.foeCore);
               boolean ringSlow = SkySpearThunderfallSpell.isSlowed(this.foeRing);
               boolean allySlow = SkySpearThunderfallSpell.isSlowed(this.allyCore);
               s.log(
                  String.format(
                     Locale.ROOT,
                     "spear results: core=%.1f(slow=%s) ring=%.1f(slow=%s) ally=%.1f(slow=%s) caster=%.1f/%.1f",
                     coreHp,
                     coreSlow,
                     ringHp,
                     ringSlow,
                     allyHp,
                     allySlow,
                     p.getHealth(),
                     this.healthBefore
                  )
               );
               return coreHp <= 80.5F
                  && coreHp >= 79.5F
                  && coreSlow
                  && ringHp >= 99.5F
                  && ringSlow
                  && allyHp >= 99.5F
                  && !allySlow
                  && p.getHealth() >= this.healthBefore;
            }
         )
      );
      s.waitForTicks("spear_open_cast_done", GAME, 0.0F, 120, 10.0F, mc -> server(mc, p -> CloverCastService.casting(p) == null));
      s.action("spear_npc_roof_setup", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         this.clearSpawned();
         placeRoof(p.level(), 1440, -1278, this.floorY + 6, 3);
         this.foeCore = this.spawnHusk(p, 1440.5, this.floorY, -1277.5, 180.0F, true, false);
         this.npc = this.spawnHusk(p, 1440.5, this.floorY, -1271.5, 180.0F, true, true);
         this.npc.setTarget(this.foeCore);
         return null;
      }));
      s.check(
         "spear_npc_roof_cast",
         GAME,
         0.1F,
         mc -> server(mc, p -> CloverCastService.tryCastNpc(this.npc, "scroll_sky_spear_thunderfall", this.foeCore::position))
      );
      s.waitForTicks("spear_npc_roof_hit", GAME, 0.0F, 100, 10.0F, mc -> server(mc, p -> this.foeCore.getHealth() <= 80.5F));
      s.action("spear_cleanup", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         clearRoof(p.level(), 1440, -1278, this.floorY + 6, 3);
         this.clearSpawned();
         ScrollServer.forget(p);
         return null;
      }));
      this.equipScroll(s, "mirror", "scroll_mirror_masquerade", 1);
      s.action("mirror_setup", GAME, 0.2F, (mc, a) -> server(mc, p -> {
         MirrorMasqueradeCopyRenderer.lastHadLook = false;
         MirrorMasqueradeCopyRenderer.lastDebug = "none";
         this.resetPlayer(p, p.level(), 0.0F, 14.0F);
         this.mirrorFoe = this.spawnHusk(p, 1440.5, this.floorY, -1274.5, 180.0F, false, true);
         this.mirrorFoe.setTarget(p);
         this.mirrorAlly = this.spawnHusk(p, 1436.0, this.floorY, -1281.5, 180.0F, true, true);
         ServerLevel level = p.level();
         PlayerTeam team = level.getScoreboard().getPlayerTeam("qa_three_scrolls_ally");
         if (team != null) {
            level.getScoreboard().addPlayerToTeam(this.mirrorAlly.getScoreboardName(), team);
         }

         this.healthBefore = p.getHealth();
         this.foeHealthBefore = this.mirrorFoe.getHealth();
         return null;
      }));
      s.waitFor("mirror_aim", GAME, 0.0F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, new Vec3(1440.5, this.floorY + 1.0, -1274.5), this.aimStreak));
      this.pressScrollAndTrack(s, "mirror");
      s.command("mirror_freeze", GAME, 0.0F, "tick freeze");
      this.stepTo(s, "mirror_t20", 20);
      s.check(
         "mirror_untargetable_and_3_plain_copies",
         GAME,
         0.0F,
         mc -> server(
            mc,
            p -> {
               boolean untarg = MirrorMasqueradeSpell.isUntargetable(p);
               boolean mobDropped = this.mirrorFoe.getTarget() != p;
               List<MirrorMasqueradeCopyEntity> copies = MirrorMasqueradeSpell.copiesNear(p.level(), p.position(), 8.0);
               boolean allPlain = copies.size() == 3
                  && copies.stream().allMatch(cx -> !LivingEntity.class.isInstance(cx) && !cx.isPushable() && cx.position().distanceTo(p.position()) <= 4.5);
               s.log("mirror t20: untarg=" + untarg + " mobDropped=" + mobDropped + " copies=" + copies.size() + " plain=" + allPlain);
               return untarg && mobDropped && allPlain;
            }
         )
      );
      s.waitFor("mirror_copies_drew_caster_look", GAME, 0.0F, 5.0F, mc -> MirrorMasqueradeCopyRenderer.lastHadLook);
      s.action("mirror_log_renderer", GAME, 0.0F, (mc, a) -> s.log("mirror renderer: " + MirrorMasqueradeCopyRenderer.lastDebug));
      s.capture("mirror_masquerade_portals", GAME, 0.05F);
      this.stepTo(s, "mirror_t38", 38);
      s.check("mirror_post_flash_equal_target_and_ally_passthrough", GAME, 0.0F, mc -> server(mc, p -> {
         boolean targ = !MirrorMasqueradeSpell.isUntargetable(p);
         UUID pick = MirrorMasqueradeSpell.preferredTargetFor(this.mirrorFoe);
         List<MirrorMasqueradeCopyEntity> copies = MirrorMasqueradeSpell.copiesNear(p.level(), p.position(), 8.0);
         boolean allyNoBreak = copies.size() == 3 && !MirrorMasqueradeSpell.onDirectHit(copies.getFirst(), this.mirrorAlly);
         int afterAlly = MirrorMasqueradeSpell.copiesNear(p.level(), p.position(), 8.0).size();
         s.log("mirror t38: targ=" + targ + " pick=" + pick + " allyNoBreak=" + allyNoBreak + " afterAlly=" + afterAlly);
         return targ && pick != null && allyNoBreak && afterAlly == 3;
      }));
      s.capture("mirror_masquerade_copies", GAME, 0.05F);
      s.check(
         "mirror_foe_melee_shatters_one_no_damage",
         GAME,
         0.0F,
         mc -> server(
            mc,
            p -> {
               List<MirrorMasqueradeCopyEntity> copies = MirrorMasqueradeSpell.copiesNear(p.level(), p.position(), 8.0);
               if (copies.size() != 3) {
                  return false;
               } else {
                  boolean broke = MirrorMasqueradeSpell.onDirectHit(copies.getFirst(), this.mirrorFoe);
                  int left = MirrorMasqueradeSpell.copiesNear(p.level(), p.position(), 8.0).size();
                  s.log(
                     "mirror melee hit: broke="
                        + broke
                        + " left="
                        + left
                        + " casterHp="
                        + p.getHealth()
                        + "/"
                        + this.healthBefore
                        + " foeHp="
                        + this.mirrorFoe.getHealth()
                        + "/"
                        + this.foeHealthBefore
                  );
                  return broke && left == 2 && p.getHealth() >= this.healthBefore && this.mirrorFoe.getHealth() >= this.foeHealthBefore;
               }
            }
         )
      );
      this.stepTo(s, "mirror_t41_shatter", 41);
      s.capture("mirror_masquerade_shatter", GAME, 0.05F);
      s.command("mirror_unfreeze", GAME, 0.0F, "tick unfreeze");
      s.action("mirror_shoot_arrow", GAME, 0.0F, (mc, a) -> server(mc, p -> {
         List<MirrorMasqueradeCopyEntity> copies = MirrorMasqueradeSpell.copiesNear(p.level(), p.position(), 8.0);
         if (copies.isEmpty()) {
            return null;
         } else {
            MirrorMasqueradeCopyEntity target = copies.getFirst();
            this.mirrorArrow = (AbstractArrow)EntityTypes.ARROW.create(p.level(), EntitySpawnReason.COMMAND);
            this.mirrorArrow.setOwner(this.mirrorFoe);
            Vec3 aimAt = target.position().add(0.0, 0.95, 0.0);
            Vec3 from = aimAt.add(0.0, 0.05, 1.8);
            Vec3 dir = aimAt.subtract(from);
            this.mirrorArrow.snapTo(from.x, from.y, from.z, 180.0F, 0.0F);
            this.mirrorArrow.shoot(dir.x, dir.y, dir.z, 2.4F, 0.0F);
            p.level().addFreshEntity(this.mirrorArrow);
            return null;
         }
      }));
      s.waitForTicks(
         "mirror_arrow_shattered", GAME, 0.0F, 30, 8.0F, mc -> server(mc, p -> MirrorMasqueradeSpell.copiesNear(p.level(), p.position(), 8.0).size() == 1)
      );
      s.check("mirror_forget_cleans_remaining_copy", GAME, 0.1F, mc -> server(mc, p -> {
         boolean noDamage = p.getHealth() >= this.healthBefore;
         ScrollServer.forget(p);
         int left = MirrorMasqueradeSpell.copiesNear(p.level(), p.position(), 8.0).size();
         s.log("mirror after forget: left=" + left + " noDamage=" + noDamage);
         return noDamage && left == 0;
      }));
      s.action("mirror_npc_spawn", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         this.clearSpawned();
         this.npc = this.spawnHusk(p, 1440.5, this.floorY, -1279.5, 180.0F, true, true);
         return null;
      }));
      s.check("mirror_npc_cast", GAME, 0.1F, mc -> server(mc, p -> CloverCastService.tryCastNpc(this.npc, "scroll_mirror_masquerade", p::position)));
      s.waitForTicks(
         "mirror_npc_3_copies", GAME, 0.0F, 50, 8.0F, mc -> server(mc, p -> MirrorMasqueradeSpell.copiesNear(p.level(), this.npc.position(), 8.0).size() == 3)
      );
      s.action("mirror_npc_discard", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         this.npc.discard();
         return null;
      }));
      s.waitForTicks(
         "mirror_npc_cleaned",
         GAME,
         0.0F,
         15,
         6.0F,
         mc -> server(mc, p -> MirrorMasqueradeSpell.copiesNear(p.level(), new Vec3(1440.5, this.floorY, -1279.5), 10.0).isEmpty())
      );
      s.action("cleanup", GAME, 0.2F, (mc, a) -> this.cleanup(mc));
      s.done(GAME, 0.2F);
   }

   private void clearArena(ServerLevel level) {
      for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(1392.0, this.floorY - 8, -1336.0, 1488.0, this.floorY + 24, -1240.0))) {
         mob.discard();
      }

      for (int x = 1424; x <= 1456; x++) {
         for (int z = -1294; z <= -1266; z++) {
            level.setBlockAndUpdate(new BlockPos(x, this.floorY - 1, z), Blocks.GRASS_BLOCK.defaultBlockState());

            for (int h = 0; h < 18; h++) {
               level.setBlockAndUpdate(new BlockPos(x, this.floorY + h, z), Blocks.AIR.defaultBlockState());
            }
         }
      }
   }

   private static void placeRoof(ServerLevel level, int cx, int cz, int y, int r) {
      for (int x = cx - r; x <= cx + r; x++) {
         for (int z = cz - r; z <= cz + r; z++) {
            level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.STONE.defaultBlockState());
         }
      }
   }

   private static void clearRoof(ServerLevel level, int cx, int cz, int y, int r) {
      for (int x = cx - r; x <= cx + r; x++) {
         for (int z = cz - r; z <= cz + r; z++) {
            level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
         }
      }
   }

   private void resetPlayer(ServerPlayer p, ServerLevel level, float yaw, float pitch) {
      for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(1392.0, this.floorY - 8, -1336.0, 1488.0, this.floorY + 24, -1240.0))) {
         if (!this.spawned.contains(mob)) {
            mob.discard();
         }
      }

      p.teleportTo(level, 1440.5, this.floorY, -1287.5, Set.of(), yaw, pitch, true);
      p.setDeltaMovement(Vec3.ZERO);
      p.resetFallDistance();
      p.setHealth(p.getMaxHealth());
   }

   private Mob spawnHusk(ServerPlayer p, double x, double y, double z, float yaw, boolean noAi, boolean claimRoad) {
      Husk m = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
      m.setNoAi(noAi);
      m.setPersistenceRequired();
      m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
      m.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
      m.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
      m.setHealth(100.0F);
      m.snapTo(x, y, z, yaw, 0.0F);
      p.level().addFreshEntity(m);
      if (claimRoad) {
         Combat.claim(m, "road_mage_fire", 11, null);
      }

      this.spawned.add(m);
      return m;
   }

   private void clearSpawned() {
      for (Entity e : this.spawned) {
         if (e != null && !e.isRemoved()) {
            e.discard();
         }
      }

      this.spawned.clear();
      if (this.mirrorArrow != null && !this.mirrorArrow.isRemoved()) {
         this.mirrorArrow.discard();
      }

      this.mirrorArrow = null;
   }

   @Override
   public void cleanup(Minecraft mc) {
      RelicSwitch.qaForceOff(false);
      activeWalls = List.of();
      wallPlayer = null;
      if (mc.getSingleplayerServer() != null) {
         mc.getSingleplayerServer().execute(() -> {
            IntegratedServer srv = mc.getSingleplayerServer();
            ServerLevel level = srv.overworld();
            this.clearSpawned();
            ScrollServer.clear();
            PlayerTeam team = level.getScoreboard().getPlayerTeam("qa_three_scrolls_ally");
            if (team != null) {
               level.getScoreboard().removePlayerTeam(team);
            }

            for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
               SoftWalls.clear(p);
            }

            srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack().withSuppressedOutput(), "tick unfreeze");
         });
      }
   }
}
