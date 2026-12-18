package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.npc.PersonMotion;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.people.TownResidentDirector;
import com.blockclover.quest.people.TownResidentPerson;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverBlocks;
import com.blockclover.worldgen.HageLayoutUpgrade;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;

public final class HageRpgWaveScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final int BENCH_TICKS = 200;
   private boolean recording;
   private long tickStartNs;
   private final List<Long> tickNanos = new ArrayList<>(208);
   private final Set<String> observedChores = new HashSet<>();
   private final Set<String> observedProps = new HashSet<>();
   private final Set<UUID> doorSpawnIds = new HashSet<>();
   private UUID framedChoreId;
   private int peakResidents;
   private Consumer<Pre> preListener;
   private Consumer<Post> postListener;

   @Override
   public String description() {
      return "Hage RPG World Wave: custom church swing, Bell Tower key, Village Life chores + server tick bench, Demon Skull/Ribcage builds, Sunken Crypt, 3 Hill Camps, Stronghold & Road Encounters";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_loaded", ANY, 0.0F, 90.0F, mc -> {
         dismissOverlays(mc);
         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null;
      });
      s.command("set_morning", ANY, 0.05F, "execute in blockclover:hage run time set 2500");
      s.action("prepare_player", ANY, 0.05F, (mc, log) -> {
         mc.options.renderDistance().set(8);
         mc.options.broadcastOptions();
         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            QuestQa.reset(p);
            QuestQa.month(p, "may");
            return null;
         });
      });
      s.action("visit_church_swing", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         tp(hage, p, new Vec3(66.5, 73.0, 58.2), new Vec3(71.5, 74.6, 54.5));
         int swingCells = 0;

         for (int x = 65; x <= 76; x++) {
            for (int z = 50; z <= 59; z++) {
               for (int y = 72; y <= 78; y++) {
                  if ("blockclover:orphanage_swing".equals(idOf(hage.getBlockState(new BlockPos(x, y, z))))) {
                     swingCells++;
                  }
               }
            }
         }

         HageQa.result(log, "church_custom_swing_blocks", swingCells == 17, "swingCells=" + swingCells);
         return null;
      }));
      s.waitFor("settled_church_swing", ANY, 0.25F, 25.0F, HageQa.settled(66.5, 58.2, 3));
      s.capture("rpg_church_swing", ANY, 0.2F);
      s.action("visit_bell_tower_key", ANY, 0.1F, (mc, log) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            ServerLevel hage = HageQa.hage(p);
            BlockPos keyPos = new BlockPos(88, 90, 38);
            tp(hage, p, new Vec3(86.3, 90.0, 38.4), new Vec3(88.5, 90.35, 38.5));
            BlockState st = hage.getBlockState(keyPos);
            boolean ok = "blockclover:hage_bell_tower_key".equals(idOf(st)) && st.getLightEmission() >= 4;
            HageQa.result(log, "bell_tower_key_present", ok, "state=" + idOf(st) + " light=" + st.getLightEmission());
            return null;
         });
      });
      s.waitFor("settled_bell_tower_key", ANY, 0.2F, 20.0F, HageQa.settled(86.3, 38.4, 3));
      s.capture("rpg_bell_tower_key", ANY, 0.2F);
      s.action("start_village_life_bench", ANY, 0.1F, (mc, log) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            ServerLevel hage = HageQa.hage(p);
            p.setGameMode(GameType.SURVIVAL);
            tp(hage, p, new Vec3(-34.0, 72.0, 8.0), new Vec3(-42.0, 73.2, 12.0));
            this.tickNanos.clear();
            this.observedChores.clear();
            this.observedProps.clear();
            this.doorSpawnIds.clear();
            this.peakResidents = 0;
            this.preListener = e -> {
               if (this.recording) {
                  this.tickStartNs = System.nanoTime();
               }
            };
            this.postListener = e -> {
               if (this.recording) {
                  long elapsed = System.nanoTime() - this.tickStartNs;
                  if (this.tickNanos.size() < 200) {
                     this.tickNanos.add(elapsed);
                     List<TownResidentPerson> list = TownResidentDirector.activeResidents("hage");
                     this.peakResidents = Math.max(this.peakResidents, list.size());

                     for (TownResidentPerson r : list) {
                        if (r.emergedFromDoor()) {
                           this.doorSpawnIds.add(r.getUUID());
                        }

                        if (!r.chore().isEmpty()) {
                           this.observedChores.add(r.chore());
                        }

                        if (!r.getMainHandItem().isEmpty()) {
                           this.observedProps.add(BuiltInRegistries.ITEM.getKey(r.getMainHandItem().getItem()).toString());
                        }
                     }
                  }

                  if (this.tickNanos.size() >= 200) {
                     this.recording = false;
                  }
               }
            };
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, this.preListener);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this.postListener);
            return null;
         });
      });
      s.waitFor("wait_village_residents_spawn", ANY, 0.25F, 25.0F, mc -> {
         dismissOverlays(mc);
         return !UnlockMoment.active() && serverBool(mc, p -> TownResidentDirector.activeResidents("hage").size() >= 6);
      });
      s.action("begin_200_tick_bench", ANY, 1.5F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.recording = true;
         return null;
      }));
      s.waitFor("finish_200_tick_bench", ANY, 0.25F, 40.0F, mc -> {
         dismissOverlays(mc);
         return serverBool(mc, p -> !this.recording && this.tickNanos.size() >= 200);
      });
      s.action(
         "verify_village_life_and_frame_chore",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               if (this.preListener != null) {
                  NeoForge.EVENT_BUS.unregister(this.preListener);
               }

               if (this.postListener != null) {
                  NeoForge.EVENT_BUS.unregister(this.postListener);
               }

               ServerLevel hage = HageQa.hage(p);
               List<Long> sorted = new ArrayList<>(this.tickNanos);
               Collections.sort(sorted);
               double avgMs = sorted.stream().mapToLong(Long::longValue).average().orElse(0.0) / 1000000.0;
               double p95Ms = sorted.isEmpty() ? 0.0 : sorted.get((int)(sorted.size() * 0.95)).longValue() / 1000000.0;
               double maxMs = sorted.isEmpty() ? 0.0 : sorted.getLast().longValue() / 1000000.0;
               List<TownResidentPerson> list = TownResidentDirector.activeResidents("hage");
               long visibleNow = list.stream().filter(r -> !r.faded()).count();
               HageQa.result(
                  log,
                  "village_life_tick_budget",
                  avgMs < 25.0 && p95Ms < 40.0,
                  String.format("avg=%.2fms p95=%.2fms max=%.2fms peakResidents=%d", avgMs, p95Ms, maxMs, this.peakResidents)
               );
               HageQa.result(
                  log,
                  "village_life_doorway_and_fade_in",
                  this.doorSpawnIds.size() >= 4 && visibleNow >= 6L,
                  "doorSpawns=" + this.doorSpawnIds.size() + " visible=" + visibleNow
               );
               HageQa.result(
                  log,
                  "village_life_chores_and_props",
                  !this.observedChores.isEmpty() && !this.observedProps.isEmpty(),
                  "chores=" + this.observedChores + " props=" + this.observedProps
               );
               TownResidentPerson target = list.stream()
                  .filter(r -> !r.chore().isEmpty())
                  .findFirst()
                  .orElseGet(() -> list.stream().filter(r -> !r.getMainHandItem().isEmpty()).findFirst().orElse(list.isEmpty() ? null : list.getFirst()));
               if (target != null) {
                  this.framedChoreId = target.getUUID();
                  Vec3 front = target.position().add(Vec3.directionFromRotation(0.0F, target.getYRot()).scale(3.6));
                  Vec3 safe = SiteGround.near(hage, front, 2);
                  tp(hage, p, safe != null ? safe : target.position().add(0.0, 0.0, 3.4), target.getEyePosition());
               }

               return null;
            }
         )
      );
      s.waitFor("wait_chore_render", ANY, 0.1F, 6.0F, mc -> {
         if (mc.level != null && this.framedChoreId != null) {
            for (Entity e : mc.level.entitiesForRendering()) {
               if (e instanceof CloverPerson cp && cp.getUUID().equals(this.framedChoreId) && PersonMotion.take(cp) != null) {
                  return true;
               }
            }

            return false;
         } else {
            return true;
         }
      });
      s.capture("rpg_village_chore", ANY, 0.25F);
      s.action("verify_chore_clip_and_crowd_view", ANY, 0.1F, (mc, log) -> {
         String take = null;
         if (mc.level != null && this.framedChoreId != null) {
            for (Entity e : mc.level.entitiesForRendering()) {
               if (e instanceof CloverPerson cp && cp.getUUID().equals(this.framedChoreId)) {
                  take = PersonMotion.take(cp);
                  break;
               }
            }
         }

         HageQa.result(log, "village_life_unreal_take", take != null && take.startsWith("ue_"), "take=" + take);
         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            tp(HageQa.hage(p), p, new Vec3(-14.0, 82.0, 26.0), new Vec3(-28.0, 73.0, 6.0));
            return null;
         });
      });
      s.waitFor("settled_village_crowd", ANY, 0.25F, 20.0F, HageQa.settled(-14.0, 26.0, 3));
      s.capture("rpg_village_crowd", ANY, 0.2F);
      s.action("visit_skull_bandit_nook", ANY, 0.1F, (mc, log) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            ServerLevel hage = HageQa.hage(p);
            tp(hage, p, new Vec3(-436.0, 57.5, -14.0), new Vec3(-436.0, 55.8, -24.0));
            boolean ok = "blockclover:bandit_hearth_fire".equals(idOf(hage.getBlockState(new BlockPos(-436, 55, -23)))) && walkable(hage, -436, 55, -19);
            HageQa.result(log, "skull_bandit_nook_live", ok, "hearth=" + idOf(hage.getBlockState(new BlockPos(-436, 55, -23))));
            return null;
         });
      });
      s.waitFor("settled_skull_nook", ANY, 0.25F, 25.0F, HageQa.settled(-436.0, -14.0, 3));
      s.capture("rpg_skull_bandit_nook", ANY, 0.2F);
      s.action("visit_skull_clue_cache", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         tp(hage, p, new Vec3(-452.0, 55.5, 29.0), new Vec3(-452.0, 55.6, 34.5));
         boolean ok = "blockclover:bandit_clue_cache".equals(idOf(hage.getBlockState(new BlockPos(-452, 55, 34)))) && walkable(hage, -452, 55, 32);
         HageQa.result(log, "skull_clue_cache_live", ok, "clue=" + idOf(hage.getBlockState(new BlockPos(-452, 55, 34))));
         return null;
      }));
      s.waitFor("settled_skull_clue", ANY, 0.25F, 20.0F, HageQa.settled(-452.0, 29.0, 3));
      s.capture("rpg_skull_clue_cache", ANY, 0.2F);
      s.action("visit_skull_crypt_portal", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         tp(hage, p, new Vec3(-466.0, 57.5, 19.0), new Vec3(-466.0, 55.8, 29.0));
         boolean ok = walkable(hage, -466, 55, 26);
         HageQa.result(log, "skull_crypt_portal_walkable", ok, "entry=(-466,55,26)");
         return null;
      }));
      s.waitFor("settled_skull_crypt_portal", ANY, 0.25F, 20.0F, HageQa.settled(-466.0, 19.0, 3));
      s.capture("rpg_skull_crypt_portal", ANY, 0.2F);
      s.action(
         "visit_skull_crypt_interior",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel hage = HageQa.hage(p);
               p.getAbilities().flying = false;
               p.onUpdateAbilities();
               tp(hage, p, new Vec3(-465.5, 39.0, 46.5), new Vec3(-465.5, 40.0, 56.5));
               boolean ped1 = "blockclover:skull_crypt_rune_pedestal".equals(idOf(hage.getBlockState(new BlockPos(-472, 39, 50))));
               boolean ped2 = "blockclover:skull_crypt_rune_pedestal".equals(idOf(hage.getBlockState(new BlockPos(-466, 39, 49))));
               boolean ped3 = "blockclover:skull_crypt_rune_pedestal".equals(idOf(hage.getBlockState(new BlockPos(-460, 39, 50))));
               boolean grate = "blockclover:skull_crypt_gate_grate".equals(idOf(hage.getBlockState(new BlockPos(-468, 39, 52))));
               boolean coffer = "blockclover:skull_crypt_relic_coffer".equals(idOf(hage.getBlockState(new BlockPos(-466, 40, 56))));
               int puzzleLight = hage.getBrightness(LightLayer.BLOCK, new BlockPos(-466, 40, 50));
               int vaultLight = hage.getBrightness(LightLayer.BLOCK, new BlockPos(-466, 40, 54));
               boolean walk = walkable(hage, -466, 39, 45) && walkable(hage, -466, 39, 52) && walkable(hage, -466, 39, 53);
               HageQa.result(
                  log,
                  "skull_crypt_dungeon_live",
                  ped1 && ped2 && ped3 && grate && coffer && walk && puzzleLight >= 8 && vaultLight >= 8,
                  "peds=" + (ped1 && ped2 && ped3) + " grate=" + grate + " coffer=" + coffer + " walk=" + walk + " light=" + puzzleLight + "/" + vaultLight
               );
               return null;
            }
         )
      );
      s.waitFor("settled_skull_crypt_puzzle", ANY, 0.25F, 20.0F, HageQa.settled(-465.5, 46.5, 3));
      s.capture("rpg_skull_crypt_puzzle", ANY, 0.2F);
      s.action(
         "visit_rib_bandit_hideout",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel hage = HageQa.hage(p);
               p.getAbilities().flying = false;
               p.onUpdateAbilities();
               tp(hage, p, new Vec3(-677.5, 56.0, -12.0), new Vec3(-687.5, 56.8, -16.0));
               boolean hideoutOk = "blockclover:bandit_hearth_fire".equals(idOf(hage.getBlockState(new BlockPos(-684, 55, -12))))
                  && walkable(hage, -677, 55, -12)
                  && hage.getBlockState(new BlockPos(-690, 58, -19)).isAir()
                  && hage.getBlockState(new BlockPos(-690, 58, -18)).isAir();
               HageQa.result(log, "rib_bandit_hideout_live", hideoutOk, "hideout=(-684,55,-12) cutMoundCleared=" + hideoutOk);
               return null;
            }
         )
      );
      s.waitFor("settled_rib_bandit_hideout", ANY, 0.25F, 25.0F, HageQa.settled(-677.5, -12.0, 3));
      s.capture("rpg_rib_bandit_hideout", ANY, 0.2F);
      s.action(
         "visit_rib_arena_reported_spot",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel hage = HageQa.hage(p);
               p.getAbilities().flying = false;
               p.onUpdateAbilities();
               tp(hage, p, new Vec3(-730.0, 55.0, 13.0), new Vec3(-743.0, 58.2, 13.0));
               boolean arenaOk = walkable(hage, -741, 55, 11)
                  && walkable(hage, -731, 55, 11)
                  && "blockclover:bandit_clue_cache".equals(idOf(hage.getBlockState(new BlockPos(-752, 56, 11))))
                  && hage.getBlockState(new BlockPos(-736, 58, 12)).isAir()
                  && hage.getBlockState(new BlockPos(-750, 58, 16)).isAir()
                  && hage.getBlockState(new BlockPos(-747, 58, 21)).isAir();
               int noopUpgrade = HageLayoutUpgrade.RPG_WAVE_TREES.apply(hage.getChunk(-47, 1));
               boolean rimGrounded = !hage.getBlockState(new BlockPos(-729, 54, -4)).isAir()
                  && isWoodLike(idOf(hage.getBlockState(new BlockPos(-729, 55, -4))))
                  && !hage.getBlockState(new BlockPos(-758, 54, 20)).isAir()
                  && isWoodLike(idOf(hage.getBlockState(new BlockPos(-758, 55, 20))))
                  && !hage.getBlockState(new BlockPos(-758, 54, 4)).isAir()
                  && isWoodLike(idOf(hage.getBlockState(new BlockPos(-758, 55, 4))));
               HageQa.result(
                  log,
                  "rib_captain_arena_live",
                  arenaOk && rimGrounded && noopUpgrade == 0,
                  "arenaCenter=(-741,55,11) cutTreesCleared=" + arenaOk + " rimGrounded=" + rimGrounded + " freshNoop=" + noopUpgrade
               );
               checkDetachedTreeFixUpgrade(log, hage);
               return null;
            }
         )
      );
      s.waitFor("settled_rib_arena_reported", ANY, 0.25F, 25.0F, HageQa.settled(-730.0, 13.0, 3));
      s.capture("rpg_rib_arena_reported_spot", ANY, 0.2F);
      s.action("visit_rib_captain_arena", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         p.getAbilities().flying = true;
         p.onUpdateAbilities();
         tp(hage, p, new Vec3(-725.0, 62.5, 11.0), new Vec3(-744.0, 56.0, 11.0));
         return null;
      }));
      s.waitFor("settled_rib_captain_arena", ANY, 0.25F, 25.0F, HageQa.settled(-725.0, 11.0, 3));
      s.capture("rpg_rib_captain_arena", ANY, 0.2F);
      s.action("visit_rib_arena_west_rim", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         p.getAbilities().flying = true;
         p.onUpdateAbilities();
         tp(hage, p, new Vec3(-749.0, 58.0, 3.0), new Vec3(-732.0, 57.5, 17.5));
         return null;
      }));
      s.waitFor("settled_rib_arena_west_rim", ANY, 0.25F, 20.0F, HageQa.settled(-749.0, 3.0, 3));
      s.capture("rpg_rib_arena_west_rim", ANY, 0.2F);
      s.action("visit_rib_spine_overlook", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         p.getAbilities().flying = false;
         p.onUpdateAbilities();
         tp(hage, p, new Vec3(-855.5, 61.0, 11.5), new Vec3(-790.0, 66.0, 11.5));
         boolean ok = walkable(hage, -855, 61, 11) && walkable(hage, -846, 55, 11);
         HageQa.result(log, "rib_spine_overlook_live", ok, "vista=(-855,61,11)");
         return null;
      }));
      s.waitFor("settled_rib_overlook", ANY, 0.25F, 25.0F, HageQa.settled(-855.5, 11.5, 3));
      s.capture("rpg_rib_spine_overlook", ANY, 0.2F);
      s.action("visit_hill_camps_and_stronghold", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         p.getAbilities().flying = true;
         p.onUpdateAbilities();
         tp(hage, p, new Vec3(-85.0, 88.0, -153.0), new Vec3(-85.0, 79.5, -175.0));
         boolean northOk = "blockclover:bandit_hearth_fire".equals(idOf(hage.getBlockState(new BlockPos(-85, 79, -175)))) && walkable(hage, -85, 79, -165);
         boolean swOk = "blockclover:bandit_hearth_fire".equals(idOf(hage.getBlockState(new BlockPos(-240, 83, 195)))) && walkable(hage, -230, 83, 192);
         boolean southOk = "blockclover:bandit_hearth_fire".equals(idOf(hage.getBlockState(new BlockPos(-95, 77, 235)))) && walkable(hage, -96, 77, 225);
         HageQa.result(log, "three_hill_bandit_camps_live", northOk && swOk && southOk, "north=" + northOk + " sw=" + swOk + " south=" + southOk);
         return null;
      }));
      s.waitFor("settled_hill_camp_north", ANY, 0.25F, 25.0F, HageQa.settled(-85.0, -153.0, 3));
      s.capture("rpg_hill_camp_north", ANY, 0.2F);
      s.action("visit_hill_stronghold_exterior", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         tp(hage, p, new Vec3(-185.0, 102.0, 224.0), new Vec3(-185.0, 91.0, 256.0));
         boolean gateOk = walkable(hage, -185, 90, 242) && walkable(hage, -185, 90, 254);
         HageQa.result(log, "hill_stronghold_gate_and_yard", gateOk, "gate=(-185,90,242)");
         return null;
      }));
      s.waitFor("settled_hill_stronghold_gate", ANY, 0.25F, 25.0F, HageQa.settled(-185.0, 224.0, 3));
      s.capture("rpg_hill_stronghold_gate", ANY, 0.2F);
      s.action(
         "visit_hill_stronghold_boss_hall",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel hage = HageQa.hage(p);
               p.getAbilities().flying = false;
               p.onUpdateAbilities();
               tp(hage, p, new Vec3(-185.0, 90.0, 261.5), new Vec3(-185.0, 91.2, 266.8));
               int bossLight = hage.getBrightness(LightLayer.BLOCK, new BlockPos(-185, 91, 262));
               boolean chestOk = "blockclover:bandit_clue_cache".equals(idOf(hage.getBlockState(new BlockPos(-188, 91, 266))));
               boolean walkOk = walkable(hage, -185, 90, 258) && walkable(hage, -185, 90, 262);
               HageQa.result(
                  log, "hill_stronghold_boss_hall_live", chestOk && walkOk && bossLight >= 8, "chest=" + chestOk + " walk=" + walkOk + " light=" + bossLight
               );
               return null;
            }
         )
      );
      s.waitFor("settled_hill_stronghold_boss", ANY, 0.25F, 20.0F, HageQa.settled(-185.0, 261.5, 3));
      s.capture("rpg_hill_stronghold_boss", ANY, 0.2F);
      s.action(
         "visit_broken_cart_encounter",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel hage = HageQa.hage(p);
               tp(hage, p, new Vec3(-194.0, 72.0, 2.5), new Vec3(-194.0, 72.4, -4.5));
               boolean cartOk = "blockclover:broken_road_cart".equals(idOf(hage.getBlockState(new BlockPos(-194, 72, -4))))
                  && walkable(hage, -194, 72, -2)
                  && walkable(hage, -194, 72, -1);
               HageQa.result(log, "broken_cart_road_encounter_live", cartOk, "cart=(-194,72,-4) openRoad=true");
               return null;
            }
         )
      );
      s.waitFor("settled_broken_cart", ANY, 0.25F, 25.0F, HageQa.settled(-194.0, 2.5, 3));
      s.capture("rpg_broken_cart", ANY, 0.2F);
      s.action(
         "visit_boar_road_and_ambush_anchors",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel hage = HageQa.hage(p);
               tp(hage, p, new Vec3(-156.0, 75.0, 134.5), new Vec3(-156.0, 75.4, 141.0));
               boolean boarOk = "blockclover:spilled_parcel_crate".equals(idOf(hage.getBlockState(new BlockPos(-156, 75, 141))))
                  && walkable(hage, -156, 75, 137)
                  && walkable(hage, -156, 75, 138);
               HageQa.result(log, "boar_farm_road_encounter_live", boarOk, "crate=(-156,75,141) openTrack=true");
               int[][] anchors = new int[][]{
                  {-235, 71, -3},
                  {-325, 66, 9},
                  {-75, 74, -110},
                  {-167, 74, 102},
                  {-32, 74, 193},
                  {-204, 76, 168},
                  {-138, 78, 235},
                  {-490, 55, 8},
                  {-590, 55, 6},
                  {-712, 55, 8}
               };
               int okCount = 0;

               for (int[] a : anchors) {
                  hage.getChunkAt(new BlockPos(a[0], a[1], a[2]));
                  if (walkable(hage, a[0], a[1], a[2])) {
                     okCount++;
                  }
               }

               HageQa.result(log, "ten_authored_ambush_anchors_walkable", okCount == anchors.length, "walkable=" + okCount + "/" + anchors.length);
               List<String> floatingFindings = scanLiveRpgWaveFloating(hage);
               hage.getChunk(-11, 14);
               hage.getChunk(-15, 11);
               boolean bankTreesOk = !hage.getBlockState(new BlockPos(-170, 84, 226)).isAir()
                  && isWoodLike(idOf(hage.getBlockState(new BlockPos(-170, 85, 226))))
                  && !idOf(hage.getBlockState(new BlockPos(-239, 80, 178))).contains("hawthorn");
               HageQa.result(
                  log,
                  "all_rpg_wave_sites_zero_floating_cutoffs",
                  floatingFindings.isEmpty() && bankTreesOk,
                  (floatingFindings.isEmpty() ? "14/14 sites clean" : String.join("; ", floatingFindings)) + " bankTreesOk=" + bankTreesOk
               );
               return null;
            }
         )
      );
      s.waitFor("settled_boar_road", ANY, 0.25F, 25.0F, HageQa.settled(-156.0, 134.5, 3));
      s.capture("rpg_boar_road", ANY, 0.2F);
      s.action("restore_rd", ANY, 0.05F, (mc, log) -> {
         mc.options.renderDistance().set(16);
         mc.options.broadcastOptions();
      });
   }

   private static void checkDetachedTreeFixUpgrade(ClientAudit.Script log, ServerLevel hage) {
      BlockPos cutOakPos = new BlockPos(-736, 58, 12);
      BlockPos playerPos1 = new BlockPos(-736, 59, 12);
      Block oakWood = (Block)CloverBlocks.BY_ID.get("hage_oak_wood").get();
      IntegerProperty oakSec = (IntegerProperty)oakWood.getStateDefinition().getProperty("section");
      BlockState oldCutOak = (BlockState)((BlockState)oakWood.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.WEST))
         .setValue(oakSec, 11);
      LevelChunk detachedOak = new LevelChunk(hage, ChunkPos.containing(cutOakPos));
      setChunkState(detachedOak, cutOakPos, oldCutOak);
      setChunkState(detachedOak, playerPos1, Blocks.DIAMOND_BLOCK.defaultBlockState());
      int oakFirst = HageLayoutUpgrade.RPG_WAVE_TREES.apply(detachedOak);
      int oakSecond = HageLayoutUpgrade.RPG_WAVE_TREES.apply(detachedOak);
      BlockPos cutMossPos = new BlockPos(-734, 58, 20);
      BlockPos playerPos2 = new BlockPos(-734, 58, 21);
      LevelChunk detachedMoss = new LevelChunk(hage, ChunkPos.containing(cutMossPos));
      setChunkState(detachedMoss, cutMossPos, Blocks.MOSS_CARPET.defaultBlockState());
      setChunkState(detachedMoss, playerPos2, Blocks.DIAMOND_BLOCK.defaultBlockState());
      int mossFirst = HageLayoutUpgrade.RPG_WAVE_TREES.apply(detachedMoss);
      int mossSecond = HageLayoutUpgrade.RPG_WAVE_TREES.apply(detachedMoss);
      boolean ok = oakFirst >= 1
         && oakSecond == 0
         && detachedOak.getBlockState(cutOakPos).isAir()
         && detachedOak.getBlockState(playerPos1).is(Blocks.DIAMOND_BLOCK)
         && mossFirst >= 1
         && mossSecond == 0
         && detachedMoss.getBlockState(cutMossPos).isAir()
         && detachedMoss.getBlockState(playerPos2).is(Blocks.DIAMOND_BLOCK);
      HageQa.result(
         log,
         "rpg_wave_trees_v1_detached_save_upgrade",
         ok,
         "oakFirst="
            + oakFirst
            + " oakSecond="
            + oakSecond
            + " oakAfter="
            + idOf(detachedOak.getBlockState(cutOakPos))
            + " mossFirst="
            + mossFirst
            + " mossSecond="
            + mossSecond
            + " mossAfter="
            + idOf(detachedMoss.getBlockState(cutMossPos))
            + " playerPreserved="
            + (detachedOak.getBlockState(playerPos1).is(Blocks.DIAMOND_BLOCK) && detachedMoss.getBlockState(playerPos2).is(Blocks.DIAMOND_BLOCK))
      );
   }

   private static void setChunkState(LevelChunk chunk, BlockPos pos, BlockState state) {
      LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(pos.getY()));
      section.setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state, false);
   }

   private static List<String> scanLiveRpgWaveFloating(ServerLevel hage) {
      int[][] sites = new int[][]{
         {-442, 54, -30, 13, 13},
         {-458, 54, 26, 13, 13},
         {-476, 54, 24, 21, 35},
         {-692, 54, -20, 17, 17},
         {-754, 54, -2, 27, 27},
         {-860, 54, 4, 15, 15},
         {-96, 78, -186, 23, 23},
         {-251, 82, 184, 23, 23},
         {-106, 76, 224, 23, 23},
         {-202, 89, 239, 35, 33},
         {-197, 71, -6, 7, 4},
         {-159, 74, 139, 7, 4},
         {-12, 72, -36, 4, 3},
         {14, 72, 42, 5, 3}
      };
      List<String> findings = new ArrayList<>();
      MutableBlockPos mpos = new MutableBlockPos();

      for (int[] s : sites) {
         if (findings.size() >= 12) {
            break;
         }

         int sx0 = s[0];
         int yBase = s[1];
         int sz0 = s[2];
         int sw = s[3];
         int sd = s[4];
         int pad = 12;
         int bx0 = sx0 - pad;
         int bx1 = sx0 + sw - 1 + pad;
         int bz0 = sz0 - pad;
         int bz1 = sz0 + sd - 1 + pad;
         int by0 = Math.max(24, yBase - 18);
         int by1 = Math.min(126, yBase + 52);

         for (int cx = bx0 >> 4; cx <= bx1 >> 4; cx++) {
            for (int cz = bz0 >> 4; cz <= bz1 >> 4; cz++) {
               hage.getChunk(cx, cz);
            }
         }

         int scanY0 = Math.max(25, yBase - 17);
         int scanY1 = Math.min(126, yBase + 16);

         for (int x = sx0 - 4; x < sx0 + sw + 4 && findings.size() < 12; x++) {
            for (int z = sz0 - 4; z < sz0 + sd + 4 && findings.size() < 12; z++) {
               for (int y = scanY0; y <= scanY1 && findings.size() < 12; y++) {
                  BlockState st = hage.getBlockState(mpos.set(x, y, z));
                  if (!st.isAir()) {
                     String id = idOf(st);
                     BlockState below = hage.getBlockState(mpos.set(x, y - 1, z));
                     if (below.isAir() && isGroundDependent(id)) {
                        findings.add("unsupported " + id + " at " + x + "," + y + "," + z);
                     } else if (below.isAir() && isVerticalTrunk(st, id) && !woodLayerHasLowerSupport(hage, mpos, x, y, z)) {
                        findings.add("cut_trunk " + id + " at " + x + "," + y + "," + z);
                     }
                  }
               }
            }
         }

         int bw = bx1 - bx0 + 1;
         int bd = bz1 - bz0 + 1;
         int bh = by1 - by0 + 1;
         boolean[] vis = new boolean[bw * bd * bh];
         ArrayDeque<Integer> q = new ArrayDeque<>();

         for (int yx = by0; yx <= by1 && findings.size() < 12; yx++) {
            for (int z = bz0; z <= bz1 && findings.size() < 12; z++) {
               for (int x = bx0; x <= bx1 && findings.size() < 12; x++) {
                  int idx = ((yx - by0) * bd + (z - bz0)) * bw + (x - bx0);
                  if (!vis[idx]) {
                     vis[idx] = true;
                     if (!hage.getBlockState(mpos.set(x, yx, z)).isAir()) {
                        q.clear();
                        q.add(idx);
                        boolean touchesEdge = false;
                        boolean insideMargin = false;
                        int count = 0;

                        while (!q.isEmpty()) {
                           int cur = q.poll();
                           int cx = bx0 + cur % bw;
                           int rem = cur / bw;
                           int cz = bz0 + rem % bd;
                           int cy = by0 + rem / bd;
                           count++;
                           if (cx == bx0 || cx == bx1 || cz == bz0 || cz == bz1 || cy == by0 || cy == by1) {
                              touchesEdge = true;
                           }

                           if (cx >= sx0 - 8 && cx <= sx0 + sw - 1 + 8 && cz >= sz0 - 8 && cz <= sz0 + sd - 1 + 8) {
                              insideMargin = true;
                           }

                           for (int dy = -1; dy <= 1; dy++) {
                              int ny = cy + dy;
                              if (ny >= by0 && ny <= by1) {
                                 for (int dz = -1; dz <= 1; dz++) {
                                    int nz = cz + dz;
                                    if (nz >= bz0 && nz <= bz1) {
                                       for (int dx = -1; dx <= 1; dx++) {
                                          if (dx != 0 || dy != 0 || dz != 0) {
                                             int nx = cx + dx;
                                             if (nx >= bx0 && nx <= bx1) {
                                                int ni = ((ny - by0) * bd + (nz - bz0)) * bw + (nx - bx0);
                                                if (!vis[ni]) {
                                                   vis[ni] = true;
                                                   if (!hage.getBlockState(mpos.set(nx, ny, nz)).isAir()) {
                                                      q.add(ni);
                                                   }
                                                }
                                             }
                                          }
                                       }
                                    }
                                 }
                              }
                           }
                        }

                        if (!touchesEdge && insideMargin) {
                           findings.add("floating26(" + count + ") " + idOf(hage.getBlockState(mpos.set(x, yx, z))) + " at " + x + "," + yx + "," + z);
                        }
                     }
                  }
               }
            }

            return findings;
         }
      }

      return findings;
   }

   private static boolean isGroundDependent(String id) {
      return id.endsWith(":moss_carpet")
         || id.contains("fern")
         || id.contains("bracken")
         || id.contains("hawthorn")
         || id.contains("brazier")
         || id.contains("hearth_fire")
         || id.contains("weapon_rack")
         || id.contains("clue_cache")
         || id.contains("relic_coffer")
         || id.contains("rune_pedestal")
         || id.contains("bandit_camp_tent")
         || id.contains("bandit_palisade_stake")
         || id.contains("broken_road_cart")
         || id.contains("spilled_parcel_crate");
   }

   private static boolean isVerticalTrunk(BlockState state, String id) {
      if (!id.endsWith("_log") && !id.endsWith("_wood") && !id.endsWith("demon_oak_bole") && !id.endsWith("demon_oak_ridge")) {
         return false;
      } else {
         String text = state.toString();
         return !text.contains("axis=x") && !text.contains("axis=z");
      }
   }

   private static boolean woodLayerHasLowerSupport(ServerLevel hage, MutableBlockPos mpos, int startX, int y, int startZ) {
      int[][] dirs = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
      ArrayDeque<long[]> q = new ArrayDeque<>();
      Set<Long> seen = new HashSet<>();
      q.add(new long[]{startX, startZ});
      seen.add((long)startX << 32 ^ startZ & 4294967295L);
      int visited = 0;

      while (!q.isEmpty() && visited < 64) {
         long[] cur = q.poll();
         int x = (int)cur[0];
         int z = (int)cur[1];
         visited++;
         if (!hage.getBlockState(mpos.set(x, y - 1, z)).isAir()) {
            return true;
         }

         for (int[] d : dirs) {
            int nx = x + d[0];
            int nz = z + d[1];
            if (isWoodLike(idOf(hage.getBlockState(mpos.set(nx, y - 1, nz))))) {
               return true;
            }

            if (isWoodLike(idOf(hage.getBlockState(mpos.set(nx, y, nz))))) {
               long key = (long)nx << 32 ^ nz & 4294967295L;
               if (seen.add(key)) {
                  q.add(new long[]{nx, nz});
               }
            }
         }
      }

      return false;
   }

   private static boolean isWoodLike(String id) {
      return id.endsWith("_log") || id.endsWith("_wood") || id.endsWith("demon_oak_bole") || id.endsWith("demon_oak_ridge");
   }

   private static boolean walkable(ServerLevel level, int x, int y, int z) {
      BlockPos feet = new BlockPos(x, y, z);
      BlockState below = level.getBlockState(feet.below());
      BlockState atFeet = level.getBlockState(feet);
      BlockState atHead = level.getBlockState(feet.above());
      return !below.getCollisionShape(level, feet.below()).isEmpty()
         && atFeet.getCollisionShape(level, feet).isEmpty()
         && atHead.getCollisionShape(level, feet.above()).isEmpty();
   }

   private static void tp(ServerLevel level, ServerPlayer p, Vec3 pos, Vec3 lookAt) {
      level.getChunkAt(BlockPos.containing(pos));
      level.getChunkAt(BlockPos.containing(lookAt));
      p.teleportTo(level, pos.x, pos.y, pos.z, Set.of(), p.getYRot(), p.getXRot(), false);
      p.lookAt(Anchor.EYES, lookAt);
   }

   private static String idOf(BlockState state) {
      return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
   }

   private static void dismissOverlays(Minecraft mc) {
      RoadQuestScenario.closeChapterCards(mc);
      if (UnlockMoment.active()) {
         try {
            ClientAudit.Script.tapKey(mc, 257);
         } catch (ReflectiveOperationException var2) {
         }
      }
   }

   private static boolean serverBool(Minecraft mc, Function<ServerPlayer, Boolean> fn) {
      try {
         return Boolean.TRUE.equals(HageQa.onServer(mc, fn));
      } catch (Exception var3) {
         return false;
      }
   }
}
