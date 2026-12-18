package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientLotusEffects;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.client.ui.hud.CombatStatusMarks;
import com.blockclover.client.ui.paint.CloverUiIcons;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverLotusStatus;
import com.blockclover.combat.Combat;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.magic.CloverLotusScore;
import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverLotusEventPayload;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.registry.CloverItems;
import com.blockclover.stats.CloverMana;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.ToDoubleFunction;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class LotusGrimoireScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 1320;
   private Vec3 ground;
   private volatile int opponent;
   private int cartDriver;
   private long allyStart;
   private long start;
   private double mana;
   private Vec3 origin;
   private static final boolean STRAFE = Boolean.getBoolean("blockclover.lotusStrafe")
      || "1".equals(System.getenv("CLOVER_QA_LOTUS_STRAFE"))
      || "true".equalsIgnoreCase(System.getenv("CLOVER_QA_LOTUS_STRAFE"));
   private static final int STRAFE_CASTS = 8;
   private static final double WALK = 0.215;
   private static final double SPRINT = 0.28;
   private static final double MAX_HALF_LANE = 3.0;
   private static final double RANGE_MARGIN = 0.2;
   private static final List<LotusGrimoireScenario.StrafeCase> STRAFE_CASES = strafeCases();
   private volatile boolean strafing;
   private volatile boolean aiming;
   private volatile double strafeSpeed;
   private volatile double strafeHalf;
   private volatile int strafeDir;
   private volatile Mob strafer;
   private volatile int damageHits;
   private volatile List<CloverLotusEventPayload> castEvents = List.of();
   private volatile long castStart = -1L;
   private long keyTick;
   private int aimedTicks;
   private final Map<Long, Vec3[]> track = new ConcurrentHashMap<>();
   private final Map<String, List<LotusGrimoireScenario.StrafeRow>> strafeRows = new LinkedHashMap<>();
   private final Consumer<Post> strafeServerTick = e -> {
      Mob mob = this.strafer;
      if (this.strafing && mob != null && mob.isAlive() && this.ground != null) {
         double x = mob.getX() + this.strafeSpeed * this.strafeDir;
         if (x >= this.ground.x + this.strafeHalf) {
            x = this.ground.x + this.strafeHalf;
            this.strafeDir = -1;
         } else if (x <= this.ground.x - this.strafeHalf) {
            x = this.ground.x - this.strafeHalf;
            this.strafeDir = 1;
         }

         mob.setPos(x, mob.getY(), mob.getZ());
         ServerLevel level = (ServerLevel)mob.level();
         Vec3 aim = level.players().isEmpty() ? null : CloverCastService.aim((ServerPlayer)level.players().get(0), level);
         this.track.put(level.getGameTime(), new Vec3[]{mob.position(), aim});
      }
   };
   private final Consumer<net.neoforged.neoforge.client.event.ClientTickEvent.Post> strafeClientTick = e -> {
      Minecraft mc = Minecraft.getInstance();
      if (this.aiming && mc.player != null && mc.level != null) {
         Entity foe = mc.level.getEntity(this.opponent);
         if (foe != null) {
            ShoulderAimScenario.aimAt(mc, foe.position().add(0.0, 0.05, 0.0), new int[]{0}, true);
            this.aimedTicks++;
         }

         if (this.castStart >= 0L) {
            List<CloverLotusEventPayload> seen = ClientLotusEffects.events(mc.player.getId(), this.castStart);
            if (seen.size() > this.castEvents.size()) {
               this.castEvents = List.copyOf(seen);
            }
         }
      }
   };
   private final Consumer<net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post> strafeDamage = e -> {
      if (this.strafing && e.getEntity().getId() == this.opponent && !e.getEntity().level().isClientSide()) {
         this.damageHits++;
      }
   };
   private static final Gson STRAFE_JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();

   private static List<LotusGrimoireScenario.StrafeCase> strafeCases() {
      ArrayList<LotusGrimoireScenario.StrafeCase> cases = new ArrayList<>();
      LinkedHashMap<String, double[]> lanes = new LinkedHashMap<>();
      lanes.put("lotus_smoke_garden", new double[]{5.0, 7.0});
      lanes.put("lotus_smoke_binding_cross_prison", new double[]{4.5, 5.5});
      lanes.put("lotus_degenerate_kings_smoke_prison", new double[]{6.0, 9.0});
      lanes.forEach((move, distances) -> {
         for (double speed : new double[]{0.215, 0.28}) {
            for (double d : distances) {
               cases.add(LotusGrimoireScenario.StrafeCase.of(move, d, speed));
            }
         }
      });
      return cases;
   }

   @Override
   public long timeoutSeconds() {
      return !STRAFE && !LotusRunHoldQa.GARDEN_RUN && !LotusRunHoldQa.CROSS_HOLD && !LotusDomeRunQa.DOME_RUN ? ClientQaScenario.super.timeoutSeconds() : 1800L;
   }

   @Override
   public String description() {
      return "Lotus's book and pages, live damage, status updates, concealment and smoke vehicle on real terrain";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("enter_world", ClientAudit.AnyScreen.class, 0.2F, 20.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.level != null && mc.gui.screen() == null;
      });
      s.command("load_site", GAME, 0.0F, "execute in minecraft:overworld run tp @a 1320.5 -60 1320.5");
      s.command("daylight", GAME, 0.0F, "time set noon");
      s.action(
         "studio_recordings_decode",
         GAME,
         0.0F,
         (mc, audit) -> {
            List<String> cues = CloverLotusScore.SCORES
               .values()
               .stream()
               .flatMap(score -> score.cues().stream())
               .map(CloverLotusScore.Cue::sound)
               .distinct()
               .toList();
            int decoded = 0;

            for (String cue : cues) {
               try (InputStream in = mc.getResourceManager().open(BlockClover.id("sounds/lotus/" + cue + ".ogg"))) {
                  JOrbisAudioStream stream = new JOrbisAudioStream(in);

                  try {
                     float[] peak = new float[]{0.0F};

                     while (stream.readChunk(sample -> peak[0] = Math.max(peak[0], Math.abs(sample)))) {
                     }

                     if (stream.getFormat().getChannels() == 1 && peak[0] > 0.001F) {
                        decoded++;
                     } else {
                        audit.log("Empty or non-positional Lotus recording " + cue);
                     }
                  } catch (Throwable var12) {
                     try {
                        stream.close();
                     } catch (Throwable var11) {
                        var12.addSuppressed(var11);
                     }

                     throw var12;
                  }

                  stream.close();
               } catch (IOException var14) {
                  audit.log(cue + " decode failed: " + var14);
               }
            }

            HageQa.result(
               audit, "four_lotus_scores_decoded", cues.size() == 34 && decoded == cues.size(), decoded + "/" + cues.size() + " mono studio recordings"
            );
         }
      );
      s.command("resume_ticks", GAME, 0.0F, "tick unfreeze");
      s.command("clear_old_opponents", GAME, 0.0F, "kill @e[tag=clover_qa_lotus]");
      s.action(
         "equip_silver_grimoire",
         GAME,
         0.25F,
         (mc, audit) -> {
            CloverGrimoireItem book = (CloverGrimoireItem)BuiltInRegistries.ITEM.getValue(BlockClover.id("lotus_grimoire"));
            HageQa.result(
               audit,
               "four_ordered_pages",
               book.book().moves().stream().map(m -> m.id()).toList().equals(GrimoirePathRules.order("lotus", CloverLotusKit.PAGES))
                  && CloverLotusKit.PAGES.size() == 4,
               book.book().moves().toString()
            );
            this.ground = HageQa.onServer(mc, p -> {
               p.setGameMode(GameType.SURVIVAL);
               int y = p.level().getChunk(82, 82).getHeight(Types.MOTION_BLOCKING, 1320, 1320) + 1;
               p.teleportTo(p.level(), 1320.5, y, 1320.5, Set.of(), 0.0F, 0.0F, true);
               p.getInventory().setSelectedSlot(0);
               p.getInventory().setItem(0, new ItemStack(book));
               p.setHealth(p.getMaxHealth());
               p.getFoodData().setFoodLevel(20);
               CloverMana.fill(p);
               return p.position();
            });
            mc.player.getInventory().setSelectedSlot(0);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         }
      );
      HageQa.drawBook(s, "lotus_book", "lotus");
      s.waitFor("four_unique_visible_icons", GAME, 0.2F, 12.0F, mc -> iconsReady());
      s.capture("silver_grimoire_and_four_pages", GAME, 0.0F);
      if (LotusDomeRunQa.DOME_RUN) {
         new LotusDomeRunQa(() -> this.ground).run(s);
         s.done(GAME, 0.3F);
      } else if (LotusRunHoldQa.GARDEN_RUN || LotusRunHoldQa.CROSS_HOLD) {
         LotusRunHoldQa qa = new LotusRunHoldQa(() -> this.ground);
         if (LotusRunHoldQa.GARDEN_RUN) {
            qa.garden(s);
         } else {
            qa.cross(s);
         }

         s.done(GAME, 0.3F);
      } else if (STRAFE) {
         this.strafe(s);
         s.done(GAME, 0.3F);
      } else {
         HageQa.fifthPageOff(s, "lotus_bustling_lazy_vehicle");

         for (int i = 0; i < CloverLotusKit.PAGES.size(); i++) {
            this.cast(s, i);
         }

         this.alliedBoarding(s);
         s.action("restore", GAME, 0.0F, (mc, audit) -> {
            if (BattleMode.on()) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }

            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            HageQa.onServer(mc, p -> {
               if (p.level().getEntity(this.opponent) instanceof Mob m) {
                  m.discard();
               }

               if (p.level().getEntity(this.cartDriver) instanceof Mob m) {
                  m.discard();
               }

               p.getInventory().clearContent();
               p.setGameMode(GameType.CREATIVE);
               CloverMana.fill(p);
               return null;
            });
         });
         s.done(GAME, 0.3F);
      }
   }

   private void alliedBoarding(ClientAudit.Script script) {
      script.action("place_allied_driver", GAME, 0.0F, (mc, audit) -> this.cartDriver = HageQa.onServer(mc, p -> {
         Vec3 spot = p.position().add(1.0, 0.0, 0.0);
         CloverPerson person = CloverNpcs.spawnPerson(p.level(), "yuno", spot, 0.0F, true);
         if (person == null) {
            throw new IllegalStateException("Couldn't spawn the allied cart driver");
         } else {
            person.addTag("clover_qa_lotus");
            Combat.claim(person, "yuno_ally", 1, p.getUUID(), false);
            return person.getId();
         }
      }));
      script.waitFor(
         "driver_and_ownership_tracked",
         GAME,
         0.2F,
         8.0F,
         mc -> mc.level.getEntity(this.cartDriver) instanceof Mob driver && CloverLotusCombat.ally(mc.player, driver)
      );
      script.action("npc_cast_cart", GAME, 0.0F, (mc, audit) -> {
         this.origin = mc.player.position();
         this.allyStart = HageQa.onServer(mc, p -> {
            Mob driver = (Mob)p.level().getEntity(this.cartDriver);
            Vec3 destination = driver.position().add(0.0, 0.0, 8.0);
            boolean accepted = CloverCastService.tryCastNpc(driver, "lotus_bustling_lazy_vehicle", () -> destination);
            return accepted ? p.level().getGameTime() : -1L;
         });
         HageQa.result(audit, "allied_npc_cart_accepted", this.allyStart >= 0L, "NPC " + this.cartDriver + ", cast tick " + this.allyStart);
      });
      script.waitFor(
         "nearby_but_unboarded",
         GAME,
         0.0F,
         6.0F,
         mc -> !CloverLotusStatus.of(mc.player).riding()
            && ClientLotusEffects.events(this.cartDriver, this.allyStart).stream().anyMatch(e -> e.event().equals("boarding"))
      );
      script.action("press_board_interaction", GAME, 0.0F, (mc, audit) -> KeyMapping.click(mc.options.keySwapOffhand.getKey()));
      script.waitFor(
         "voluntary_passenger_seat",
         GAME,
         0.0F,
         8.0F,
         mc -> CloverLotusStatus.of(mc.player).riding()
            && ClientLotusEffects.events(this.cartDriver, this.allyStart)
               .stream()
               .anyMatch(e -> e.event().equals("board") && e.targetId() == mc.player.getId() && e.value() > 0)
      );
      script.waitFor(
         "passenger_and_driver_airborne",
         GAME,
         0.0F,
         8.0F,
         mc -> mc.level.getEntity(this.cartDriver) instanceof Mob driver
            && CloverLotusStatus.of(driver).riding()
            && mc.player.getY() > this.origin.y + 1.0
            && driver.distanceToSqr(mc.player) < 3.0
      );
      script.capture("allied_driver_and_voluntary_passenger", GAME, 0.0F);
      script.waitFor(
         "passenger_landed_with_book",
         GAME,
         0.0F,
         12.0F,
         mc -> !CloverLotusStatus.of(mc.player).riding()
            && mc.player.getMainHandItem().getItem() instanceof CloverGrimoireItem
            && mc.player.position().subtract(this.origin).horizontalDistanceSqr() > 49.0
            && Math.abs(mc.player.getY() - this.origin.y) < 0.6
      );
   }

   private static boolean iconsReady() {
      MoveBarPaint.Bar bar = BattleMode.bar();
      if (bar != null && bar.open() >= 6) {
         HashSet<String> distinct = new HashSet<>();
         List<String> pages = GrimoirePathRules.order("lotus", CloverLotusKit.PAGES);

         for (int i = 0; i < pages.size(); i++) {
            String id = pages.get(i);
            String[] art = CloverUiIcons.get("moves", id);
            if (!id.equals(bar.slots().get(i).icon())
               || bar.slots().get(i).tint() == MoveBarPaint.Tint.LOCKED
               || art == null
               || art.length != 16
               || Arrays.stream(art).anyMatch(row -> row.length() != 16)
               || !distinct.add(String.join("", art))) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private void cast(ClientAudit.Script s, int slot) {
      String id = CloverLotusKit.PAGES.get(slot);
      String name = id.substring("lotus_".length());
      s.action(name + "_setup", GAME, 0.15F, (mc, audit) -> {
         mc.options.setCameraType(slot != 0 && slot != 2 ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
         this.mana = HageQa.onServer(mc, p -> {
            if (p.level().getEntity(this.opponent) instanceof Mob m) {
               m.discard();
            }

            if (slot < 3) {
               Husk dummy = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
               dummy.setNoAi(true);
               dummy.setPersistenceRequired();
               dummy.addTag("clover_qa_lotus");
               dummy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(120.0);
               dummy.setHealth(120.0F);
               dummy.snapTo(this.ground.x, this.ground.y, this.ground.z + 4.5, 180.0F, 0.0F);
               p.level().addFreshEntity(dummy);
               this.opponent = dummy.getId();
            }

            CloverMana.fill(p);
            return CloverMana.current(p);
         });
         this.origin = mc.player.position();
      });
      int[] steady = new int[]{0};
      s.waitFor(name + "_aim", GAME, 0.2F, 12.0F, mc -> {
         if (slot < 3 && !(mc.level.getEntity(this.opponent) instanceof Mob)) {
            return false;
         } else {
            Vec3 point = this.ground.add(0.0, 0.12, 4.5);
            if (!mc.options.getCameraType().isFirstPerson()) {
               return ShoulderAimScenario.aimAt(mc, point, steady);
            } else {
               float[] aim = CloverAimMath.rotation(point.subtract(mc.player.getEyePosition()));
               mc.player.setYRot(aim[0]);
               mc.player.setYHeadRot(aim[0]);
               mc.player.setXRot(aim[1]);
               return ++steady[0] >= 8;
            }
         }
      });
      s.action(
         name + "_key",
         GAME,
         0.0F,
         (mc, audit) -> {
            audit.log(
               name
                  + " caster "
                  + mc.player.position()
                  + ", ground "
                  + this.ground
                  + ", server aim "
                  + HageQa.onServer(mc, p -> CloverCastService.aim(p, p.level()))
            );
            HageQa.castPage(mc, id);
         }
      );
      s.waitFor(name + "_accepted", GAME, 0.0F, 9.0F, mc -> {
         CastStartPayload c = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (c != null && id.equals(c.moveId())) {
            this.start = c.startTick();
            return CloverLotusKit.cooldownLeft(mc.player, id, 0.0F) > 0.0F && CloverMana.current(mc.player) < this.mana;
         } else {
            return false;
         }
      });
      s.waitFor(name + "_live_effect", GAME, 0.0F, 14.0F, mc -> {
         long now = mc.level.getGameTime();
         if (CloverMoveVfxRenderer.lastQuads() != 0 && !ClientLotusEffects.events(mc.player.getId(), this.start).isEmpty()) {
            CloverLotusStatus self = CloverLotusStatus.of(mc.player);
            if (slot == 3) {
               return self.cloakUntil() > now && CombatStatusMarks.row(mc.player).width() > 0;
            } else if (slot == 4) {
               return self.riding() && mc.player.getY() > this.origin.y + 1.0;
            } else if (!(mc.level.getEntity(this.opponent) instanceof LivingEntity target)) {
               return false;
            } else {
               CloverLotusStatus var8 = CloverLotusStatus.of(target);
               return target.getHealth() < 120.0F && CombatStatusMarks.row(target).width() > 0 && (slot == 2 ? var8.bindUntil() > now : var8.stacks() > 0);
            }
         } else {
            return false;
         }
      });
      s.action(
         name + "_readback",
         GAME,
         0.0F,
         (mc, audit) -> {
            int submitted = ClientLotusEffects.submittedCues(mc.player.getId(), this.start);
            int channels = ClientLotusEffects.decodedCues(mc.player.getId(), this.start);
            audit.log(
               id
                  + " at "
                  + (mc.level.getGameTime() - this.start)
                  + " ticks, caster "
                  + CloverLotusStatus.of(mc.player)
                  + ", VFX quads "
                  + CloverMoveVfxRenderer.lastQuads()
            );
            HageQa.result(
               audit,
               name + "_studio_cues",
               slot == 4 ? submitted == 0 : submitted > 0,
               submitted + " submitted, " + channels + " decoded on active audio channels"
            );
         }
      );
      s.capture(name, GAME, 0.0F);
      if (slot == 1 || slot == 2 || slot == 4) {
         s.action(name + "_observer_camera", GAME, slot == 2 ? 0.75F : 0.15F, (mc, audit) -> {
            Vec3 subject = slot == 4 ? mc.player.position() : this.ground.add(0.0, 0.0, 4.5);
            double offset = slot == 1 ? 15.0 : 9.0;
            Vec3 position = slot == 2 ? subject.add(4.0, 2.0, 12.0) : subject.add(offset, 2.0, 0.0);
            float[] rotation = CloverAimMath.rotation(subject.add(0.0, 2.3, 0.0).subtract(position.add(0.0, 1.6, 0.0)));
            if (slot == 2) {
               mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }

            ArmorStand camera = new ArmorStand(mc.level, position.x, position.y, position.z);
            camera.snapTo(position.x, position.y, position.z, rotation[0], rotation[1]);
            camera.setYHeadRot(rotation[0]);
            mc.setCameraEntity(camera);
         });
         s.capture(name + "_from_the_side", GAME, 0.15F);
         s.action(name + "_return_camera", GAME, 0.0F, (mc, audit) -> {
            mc.setCameraEntity(mc.player);
            if (slot == 2) {
               mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
         });
      }

      if (slot == 4) {
         s.waitFor(
            "safe_touchdown",
            GAME,
            0.0F,
            14.0F,
            mc -> !CloverLotusStatus.of(mc.player).riding()
               && mc.player.position().subtract(this.origin).horizontalDistanceSqr() > 49.0
               && Math.abs(mc.player.getY() - this.origin.y) < 0.6
         );
      } else {
         s.waitFor(
            name + "_recovery", GAME, 0.0F, 14.0F, mc -> mc.level.getGameTime() - this.start >= (slot == 0 ? 90 : (slot == 1 ? 157 : (slot == 2 ? 71 : 44)))
         );
      }

      if (slot == 0) {
         s.action(
            "garden_full_exposure",
            GAME,
            0.0F,
            (mc, audit) -> {
               LivingEntity victim = (LivingEntity)mc.level.getEntity(this.opponent);
               int stacks = victim == null ? 0 : CloverLotusStatus.of(victim).stacks();
               HageQa.result(
                  audit,
                  "garden_weakened_target",
                  stacks == CloverLotusKit.exposure().max(),
                  stacks + " stacks on defender, " + Math.round(stacks * CloverLotusKit.exposure().weaken() * 100.0) + "% weaker outgoing hits"
               );
            }
         );
      }
   }

   private void strafe(ClientAudit.Script s) {
      s.action(
         "strafe_listeners",
         GAME,
         0.0F,
         (mc, audit) -> {
            NeoForge.EVENT_BUS.addListener(this.strafeServerTick);
            NeoForge.EVENT_BUS.addListener(this.strafeClientTick);
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, this.strafeDamage);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            CloverLotusKit.Page cross = CloverLotusKit.page("lotus_smoke_binding_cross_prison");
            audit.log(
               "lotus strafe mode "
                  + (cross.steerTo() == 0 && cross.pad() == 0.0 ? "LEGACY (pre-D-190 aim)" : "NEW (D-190 aim)")
                  + ", cases "
                  + STRAFE_CASES.stream()
                     .map(
                        cx -> cx.name()
                           + "/"
                           + cx.move().substring("lotus_".length())
                           + " half lane "
                           + Math.round(cx.half() * 100.0) / 100.0
                           + " max flat "
                           + Math.round(Math.hypot(cx.distance(), cx.half()) * 100.0) / 100.0
                           + " of range "
                           + CloverLotusKit.page(cx.move()).range()
                     )
                     .toList()
            );
         }
      );

      for (LotusGrimoireScenario.StrafeCase c : STRAFE_CASES) {
         for (int k = 0; k < 8; k++) {
            this.strafeCast(s, c, k);
         }
      }

      s.action(
         "strafe_report",
         GAME,
         0.0F,
         (mc, audit) -> {
            this.strafing = false;
            this.aiming = false;
            this.castStart = -1L;
            NeoForge.EVENT_BUS.unregister(this.strafeServerTick);
            NeoForge.EVENT_BUS.unregister(this.strafeClientTick);
            NeoForge.EVENT_BUS.unregister(this.strafeDamage);
            JsonObject json = new JsonObject();
            CloverLotusKit.Page cross = CloverLotusKit.page("lotus_smoke_binding_cross_prison");
            json.addProperty("mode", cross.steerTo() == 0 && cross.pad() == 0.0 ? "legacy" : "new");
            int fired = 0;
            audit.log("lotus strafe | case | move | hit/casts | pulses per cast (or captured) | binds | mean flat miss aim/lock/hit | no-cast");

            for (Entry<String, List<LotusGrimoireScenario.StrafeRow>> entry : this.strafeRows.entrySet()) {
               List<LotusGrimoireScenario.StrafeRow> rows = entry.getValue();
               int hits = 0;
               int casts = 0;
               int missing = 0;
               StringBuilder pulses = new StringBuilder();
               JsonArray array = new JsonArray();

               for (LotusGrimoireScenario.StrafeRow r : rows) {
                  if (!r.fired()) {
                     missing++;
                     pulses.append("x ");
                  } else {
                     casts++;
                     fired++;
                     if (r.measure() > 0) {
                        hits++;
                     }

                     pulses.append(r.measure()).append(' ');
                     array.add(STRAFE_JSON.toJsonTree(r));
                  }
               }

               JsonObject o = new JsonObject();
               o.addProperty("hits", hits);
               o.addProperty("casts", casts);
               o.addProperty("notFired", missing);
               o.addProperty("pulses", rows.stream().mapToInt(LotusGrimoireScenario.StrafeRow::measure).sum());
               o.addProperty("binds", rows.stream().filter(rx -> rx.bound() > 0).count());
               o.add("casts_detail", array);
               json.add(entry.getKey(), o);
               audit.log(
                  "lotus strafe | "
                     + entry.getKey().replace("/", " | ")
                     + " | "
                     + hits
                     + "/"
                     + casts
                     + " | "
                     + pulses.toString().trim()
                     + " | "
                     + rows.stream().filter(rx -> rx.bound() > 0).count()
                     + " | "
                     + mean(rows, LotusGrimoireScenario.StrafeRow::aimMiss)
                     + "/"
                     + mean(rows, LotusGrimoireScenario.StrafeRow::lockMiss)
                     + "/"
                     + mean(rows, LotusGrimoireScenario.StrafeRow::hitMiss)
                     + " | "
                     + missing
               );
            }

            try {
               Files.writeString(audit.output().resolve("lotus_strafe.json"), STRAFE_JSON.toJson(json));
            } catch (IOException var16) {
               audit.log("lotus_strafe.json not written: " + var16);
            }

            HageQa.result(audit, "strafe_casts_fired", fired > 0, fired + " casts fired of " + this.strafeRows.values().stream().mapToInt(List::size).sum());
            HageQa.onServer(mc, p -> {
               if (p.level().getEntity(this.opponent) instanceof Mob m) {
                  m.discard();
               }

               p.getInventory().clearContent();
               p.setGameMode(GameType.CREATIVE);
               return null;
            });
            if (BattleMode.on()) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }

            mc.options.setCameraType(CameraType.FIRST_PERSON);
         }
      );
   }

   private static double mean(List<LotusGrimoireScenario.StrafeRow> rows, ToDoubleFunction<LotusGrimoireScenario.StrafeRow> f) {
      OptionalDouble stats = rows.stream().filter(LotusGrimoireScenario.StrafeRow::fired).mapToDouble(f).filter(v -> !Double.isNaN(v)).average();
      return stats.isPresent() ? Math.round(stats.getAsDouble() * 100.0) / 100.0 : Double.NaN;
   }

   private static double flat(Vec3 a, Vec3 b) {
      return a != null && b != null ? Math.round(Math.sqrt(a.subtract(b).horizontalDistanceSqr()) * 100.0) / 100.0 : Double.NaN;
   }

   private Vec3 huskAt(long tick) {
      Vec3[] t = this.track.get(tick - 1L);
      return t == null ? null : t[0];
   }

   private static Vec3 markAt(List<CloverLotusEventPayload> seen, long tick) {
      Vec3 mark = null;

      for (CloverLotusEventPayload e : seen) {
         if ((e.event().equals("tell") || e.event().equals("steer")) && e.tick() <= tick) {
            mark = e.pos();
         }
      }

      return mark;
   }

   private void strafeCast(ClientAudit.Script s, LotusGrimoireScenario.StrafeCase c, int k) {
      String id = c.move();
      String move = id.substring("lotus_".length());
      String key = c.name() + "/" + move;
      String label = "strafe_" + c.name().replace('.', 'p') + "_" + move + "_" + k;
      double offset = -c.half() + 2.0 * c.half() * (k + 0.5) / 8.0;
      s.action(label + "_setup", GAME, 0.0F, (mc, audit) -> {
         this.strafing = false;
         this.aiming = false;
         this.castStart = -1L;
         this.castEvents = List.of();
         this.aimedTicks = 0;
         this.track.clear();
         this.opponent = HageQa.onServer(mc, p -> {
            if (p.level().getEntity(this.opponent) instanceof Mob m) {
               m.discard();
            }

            for (String page : CloverLotusKit.PAGES) {
               p.getCooldowns().removeCooldown(BlockClover.id(page));
            }

            CloverItems.GRIMOIRE_COOLDOWN.ifPresent(group -> p.getCooldowns().removeCooldown(group));
            p.teleportTo(p.level(), this.ground.x, this.ground.y, this.ground.z, Set.of(), 0.0F, 0.0F, true);
            p.setHealth(p.getMaxHealth());
            CloverMana.fill(p);
            Husk dummy = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
            dummy.setNoAi(true);
            dummy.setPersistenceRequired();
            dummy.addTag("clover_qa_lotus");
            dummy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(120.0);
            dummy.setHealth(120.0F);
            dummy.snapTo(this.ground.x + offset, this.ground.y, this.ground.z + c.distance(), 180.0F, 0.0F);
            p.level().addFreshEntity(dummy);
            this.strafer = dummy;
            this.strafeSpeed = c.speed();
            this.strafeHalf = c.half();
            this.strafeDir = k % 2 == 0 ? 1 : -1;
            this.damageHits = 0;
            this.strafing = true;
            return dummy.getId();
         });
         this.aiming = true;
      });
      s.waitFor(label + "_aim", GAME, 0.0F, 10.0F, mc -> this.aimedTicks >= 6 && ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
      s.action(label + "_key", GAME, 0.0F, (mc, audit) -> {
         this.keyTick = mc.level.getGameTime();
         HageQa.castPage(mc, id);
      });
      s.waitFor(label + "_accepted", GAME, 0.0F, 8.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && id.equals(cast.moveId()) && cast.startTick() >= this.keyTick - 2L) {
            this.castStart = cast.startTick();
            return true;
         } else {
            return mc.level.getGameTime() - this.keyTick > 60L;
         }
      });
      int length = id.equals("lotus_smoke_garden") ? 92 : (id.equals("lotus_smoke_binding_cross_prison") ? 50 : 160);
      s.waitFor(label + "_over", GAME, 0.0F, 20.0F, mc -> this.castStart < 0L || mc.level.getGameTime() - this.castStart >= length);
      s.action(
         label + "_read",
         GAME,
         0.0F,
         (mc, audit) -> {
            this.strafing = false;
            this.aiming = false;
            List<CloverLotusEventPayload> seen = this.castEvents;
            int target = this.opponent;
            boolean cross = id.equals("lotus_smoke_binding_cross_prison");
            int measure;
            if (cross) {
               measure = seen.stream().anyMatch(e -> e.event().equals("impact") && e.targetId() == target) ? 1 : 0;
            } else {
               measure = (int)seen.stream().filter(e -> e.event().equals("pulse") && e.targetId() == target).count();
            }

            boolean fired = this.castStart >= 0L;
            CloverLotusKit.Page page = CloverLotusKit.page(id);
            long start = this.castStart;
            long lock = start + page.lock();
            long hit = cross
               ? seen.stream().filter(e -> e.event().equals("impact")).mapToLong(CloverLotusEventPayload::tick).findFirst().orElse(start + page.impact())
               : start + page.active();
            Vec3 mark = markAt(seen, lock);
            Vec3 huskLock = this.huskAt(lock);
            Vec3 huskHit = this.huskAt(hit);
            Vec3[] trackLock = this.track.get(lock);
            Vec3 aim = trackLock == null ? null : trackLock[1];
            Vec3 impact = seen.stream().filter(e -> e.event().equals("impact")).map(CloverLotusEventPayload::pos).findFirst().orElse(markAt(seen, hit));
            int bound = (int)seen.stream().filter(e -> e.event().equals("bind") && e.targetId() == target).count();
            LotusGrimoireScenario.StrafeRow row = new LotusGrimoireScenario.StrafeRow(
               fired,
               measure,
               bound,
               this.damageHits,
               Math.round(offset * 100.0) / 100.0,
               flat(aim, huskLock),
               flat(mark, huskLock),
               flat(impact, huskHit),
               flat(huskLock, huskHit)
            );
            this.strafeRows.computeIfAbsent(key, x -> new ArrayList<>()).add(row);
            Entity foe = mc.level.getEntity(target);
            audit.log(
               label
                  + (fired ? "" : " NOT FIRED")
                  + " result "
                  + measure
                  + ", binds "
                  + bound
                  + ", damage events "
                  + this.damageHits
                  + ", target "
                  + (foe instanceof LivingEntity l ? (l.isAlive() ? "alive " + Math.round(l.getHealth()) + "hp" : "dead") : "gone")
                  + ", flat miss aim@lock "
                  + row.aimMiss()
                  + " mark@lock "
                  + row.lockMiss()
                  + " mark@hit "
                  + row.hitMiss()
                  + " (husk moved "
                  + row.lockLag()
                  + " lock->hit, hit tick "
                  + (hit - start)
                  + "), husk@lock "
                  + this.fmt(huskLock)
                  + " mark@lock "
                  + this.fmt(mark)
                  + " aim@lock "
                  + this.fmt(aim)
                  + " husk@hit "
                  + this.fmt(huskHit)
                  + " mark@hit "
                  + this.fmt(impact)
                  + ", events "
                  + seen.stream()
                     .map(
                        e -> e.event()
                           + (e.targetId() == target ? "*" : "")
                           + "@"
                           + (e.tick() - e.start())
                           + (!e.event().equals("steer") && !e.event().equals("tell") ? "" : this.fmt(e.pos()))
                     )
                     .toList()
            );
            this.castStart = -1L;
         }
      );
   }

   private String fmt(Vec3 v) {
      return v == null ? "-" : "(" + Math.round((v.x - this.ground.x) * 100.0) / 100.0 + "," + Math.round((v.z - this.ground.z) * 100.0) / 100.0 + ")";
   }

   private record StrafeCase(String move, String name, double distance, double speed, double half) {
      static LotusGrimoireScenario.StrafeCase of(String move, double distance, double speed) {
         double range = CloverLotusKit.page(move).range();
         return new LotusGrimoireScenario.StrafeCase(
            move, (speed == 0.215 ? "walk_" : "sprint_") + distance, distance, speed, Math.min(3.0, Math.sqrt(range * range - distance * distance) - 0.2)
         );
      }
   }

   private record StrafeRow(boolean fired, int measure, int bound, int damage, double offset, double aimMiss, double lockMiss, double hitMiss, double lockLag) {
   }
}
