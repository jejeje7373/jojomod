package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.magic.CloverCastRigCore;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverPerson;
import com.blockclover.stats.CloverStats;
import com.google.gson.Gson;
import com.mojang.authlib.GameProfile;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;

public final class RevchiContactCases implements ClientQaScenario {
   private Vec3 origin;
   private Vec3 aim;
   private Vec3 expected;
   private static final Gson JSON = new Gson();
   private final boolean verify;
   private final RevchiEncounterAudioQa audio;
   private ClientAudit.Script audit;
   private ServerPlayer owner;
   private ServerPlayer viewer;
   private Mob boss;
   private String move;
   private String fixture;
   private Vec3 mark;
   private long start;
   private volatile int age;
   private int shots;
   private int originalFov;
   private boolean originalHudHidden;
   private CameraType originalCamera;
   private int accurateTicks;
   private int activeSamples;
   private double greatestError;
   private int lastMask;
   private float initialHealth;
   private final List<Map<String, Integer>> maskChanges = new ArrayList<>();
   private List<Double> crossFrom = List.of();
   private List<Double> crossTo = List.of();
   private final List<Map<String, Object>> hits = new ArrayList<>();
   private final Map<BlockPos, BlockState> restore = new LinkedHashMap<>();

   public RevchiContactCases(boolean verify) {
      this(verify, false);
   }

   public RevchiContactCases(boolean verify, boolean audio) {
      this.verify = verify;
      this.audio = audio ? new RevchiEncounterAudioQa() : null;
   }

   @Override
   public String description() {
      return "The story boss's two spells on live, moving and shielded native targets";
   }

   @Override
   public long timeoutSeconds() {
      return 380L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.audit = s;
      Class<?> any = ClientAudit.AnyScreen.class;
      s.waitFor("wake_living_qa_observer", any, 0.0F, 60.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else if (mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else {
            RoadQuestScenario.closeChapterCards(mc);
            return mc.getSingleplayerServer() != null && mc.gui.screen() == null;
         }
      });
      if (this.audio != null) {
         this.audio.story(s);
      }

      s.action("prepare_native_contacts", any, 0.0F, (mc, a) -> {
         NeoForge.EVENT_BUS.addListener(this::damage);
         NeoForge.EVENT_BUS.addListener(this::before);
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, this::crossingMove);
         this.originalFov = (Integer)mc.options.fov().get();
         this.originalCamera = mc.options.getCameraType();
         this.originalHudHidden = mc.gui.hud.isHidden();
         if (!this.originalHudHidden) {
            mc.gui.hud.toggle();
         }

         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            ServerLevel world = p.level().getServer().overworld();
            MinecraftServer server = p.level().getServer();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "difficulty normal");
            if (p.level() != world) {
               p.teleportTo(world, 620.5, -60.0, 629.5, Set.of(), 180.0F, 0.0F, true);
            }

            p.setGameMode(GameType.SPECTATOR);
            return null;
         });
      });
      s.waitFor("observer_loaded_in_qa_flat", any, 0.0F, 40.0F, mc -> mc.level != null && mc.level.dimension().equals(Level.OVERWORLD) && mc.player.isAlive());
      s.action("choose_loaded_empty_stage", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.viewer = p;
         this.origin = new Vec3(Math.floor(p.getX()) + 4.5, -60.0, Math.floor(p.getZ()) + 3.5);
         this.aim = this.origin.add(0.0, 0.0, 9.0);
         if (this.audio != null) {
            p.teleportTo(p.level(), this.origin.x + 3.0, this.origin.y + 2.0, this.origin.z + 4.0, Set.of(), 135.0F, 0.0F, true);
         }

         return null;
      }));

      for (String spell : CloverRevchiKit.PAGES) {
         for (String kind : this.audio == null
            ? List.of("endpoint", "midspan", "between_ticks", "long_crossing", "teleport_miss", "dodge", "near_miss", "wall", "spent")
            : List.of("endpoint", "between_ticks", "dodge", "interrupt", "late_interrupt")) {
            if (!kind.equals("late_interrupt") || spell.equals("revchi_pitless_viper")) {
               String label = spell + "_" + kind;
               s.action(label + "_stage", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
                  this.begin(p, spell, kind);
                  return null;
               }));
               s.waitFor(
                  label + "_tracked",
                  any,
                  0.0F,
                  12.0F,
                  mc -> mc.level != null && mc.level.getEntity(this.boss.getId()) instanceof CloverPerson && mc.level.getEntity(this.owner.getId()) != null
               );
               s.action(label + "_cast", any, 0.0F, (mc, a) -> {
                  if (this.verify && kind.equals("endpoint")) {
                     this.frame(mc);
                  }

                  HageQa.onServer(mc, p -> {
                     this.start = p.level().getGameTime();
                     if (this.audio != null) {
                        this.audio.begin();
                     }

                     this.placeVictim();
                     if (!CloverCastService.tryCastNpc(this.boss, this.move, () -> this.aim)) {
                        throw new IllegalStateException("Refused " + this.move);
                     } else {
                        return null;
                     }
                  });
               });
               s.waitFor(label + "_observed", any, 0.0F, 12.0F, mc -> {
                  RoadQuestScenario.closeChapterCards(mc);
                  if (this.verify && kind.equals("endpoint") && mc.level != null && mc.player != null) {
                     int t = this.age;
                     int phase = t >= 16 && t < 20 ? 1 : (t >= 25 && t < 29 ? 2 : (t >= 49 && t < 54 ? 4 : 0));
                     if (phase != 0 && (this.shots & phase) == 0 && CloverActiveCasts.get(this.boss.getId(), this.start, spell) != null) {
                        this.shots |= phase;
                        String name = spell + (phase == 1 ? "_tell" : (phase == 2 ? "_active" : "_spent"));
                        Screenshot.grab(s.output().toFile(), name + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {});
                     }
                  }

                  return this.age >= (this.audio == null ? 66 : 94);
               });
               s.action(label + "_read", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
                  this.finish();
                  return null;
               }));
            }
         }
      }

      s.action("release_qa_camera", any, 0.0F, (mc, a) -> {
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.originalCamera);
         mc.options.fov().set(this.originalFov);
         if (mc.gui.hud.isHidden() != this.originalHudHidden) {
            mc.gui.hud.toggle();
         }

         if (this.audio != null) {
            this.audio.close(mc);
         }
      });
      s.done(any, 0.2F);
   }

   private void frame(Minecraft mc) {
      Vec3 eye = this.origin.add(9.5, 2.7, 5.7);
      Vec3 target = this.origin.add(0.0, 1.1, 4.5);
      Vec3 dir = target.subtract(eye);
      float yaw = (float)Math.toDegrees(Math.atan2(-dir.x, dir.z));
      float pitch = (float)(-Math.toDegrees(Math.atan2(dir.y, dir.horizontalDistance())));
      ArmorStand camera = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
      camera.snapTo(eye.x, eye.y - camera.getEyeHeight(), eye.z, yaw, pitch);
      camera.setYHeadRot(yaw);
      camera.yRotO = yaw;
      camera.xRotO = pitch;
      camera.yHeadRotO = yaw;
      mc.options.setCameraType(CameraType.FIRST_PERSON);
      mc.options.fov().set(45);
      mc.setCameraEntity(camera);
   }

   private void begin(ServerPlayer p, String spell, String kind) {
      this.owner = new FakePlayer(p.level(), new GameProfile(UUID.randomUUID(), "ChainTraveler"));
      this.owner.setInvulnerable(false);
      this.owner.setGameMode(GameType.SURVIVAL);
      this.owner.connection.markClientLoaded();
      CloverStats.setRace(this.owner, "human", "commoner");
      CloverStats.setLevel(this.owner, 4);
      this.owner.setHealth(this.owner.getMaxHealth());
      this.initialHealth = this.owner.getHealth();
      this.lastMask = Integer.MIN_VALUE;
      this.maskChanges.clear();
      this.move = spell;
      this.fixture = kind;
      this.hits.clear();
      this.shots = 0;
      this.age = 0;
      this.accurateTicks = 0;
      this.activeSamples = 0;
      this.greatestError = 0.0;
      this.crossFrom = List.of();
      this.crossTo = List.of();
      this.owner.invulnerableTime = 0;
      this.start = -1L;
      this.boss = FighterKits.spawn(p.level(), "chain_bandit", this.origin, 0.0F);
      if (this.boss != null && FighterKits.attach(this.boss, "chain_bandit", 5, this.owner.getUUID())) {
         ((CloverFighter)this.boss).setBrain(null);
         this.boss.setNoAi(true);
         if (kind.equals("wall")) {
            for (int side = -4; side <= 4; side++) {
               for (int up = 0; up < 6; up++) {
                  this.put(BlockPos.containing(this.origin.add(side, up, 4.0)));
               }
            }
         }

         this.tp(this.aim);
         this.viewer.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(this.owner)));
         p.level().addNewPlayer(this.owner);
         if (!this.owner.getUUID().equals(Combat.claimOf(this.boss).owner())
            || !Combat.canHarm(this.boss, this.owner)
            || this.owner.isInvulnerable()
            || this.owner.isInvulnerableTo(p.level(), p.damageSources().generic())) {
            throw new IllegalStateException("Story owner cannot receive native damage");
         }
      } else {
         throw new IllegalStateException("Revchi body");
      }
   }

   private void placeVictim() {
      boolean crossing = isCrossing(this.fixture);
      this.mark = !this.fixture.equals("midspan") && !crossing ? this.aim : this.layerCenter(this.move, this.start, crossing);
      String var2 = this.fixture;

      this.tp(switch (var2) {
         case "near_miss" -> this.aim.add(3.3, 0.0, 0.0);
         case "spent" -> this.aim.add(8.0, 0.0, 0.0);
         case "between_ticks", "long_crossing", "teleport_miss" -> this.mark.add(-crossWidth(this.fixture) / 2.0, 0.0, 0.0);
         default -> this.mark;
      });
   }

   private void put(BlockPos at) {
      this.restore.putIfAbsent(at, this.owner.level().getBlockState(at));
      this.owner.level().setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
   }

   private void tp(Vec3 at) {
      this.expected = at;
      this.owner.snapTo(at.x, at.y, at.z, 180.0F, -1.0F);
      this.owner.xo = at.x;
      this.owner.yo = at.y;
      this.owner.zo = at.z;
      this.owner.setDeltaMovement(Vec3.ZERO);
   }

   private void before(Pre ev) {
      if (this.boss != null && this.start >= 0L) {
         this.age = (int)(this.owner.level().getGameTime() - this.start);
         if (this.fixture.equals("interrupt") && this.age == 16 || this.fixture.equals("late_interrupt") && this.age == 39) {
            CloverRevchiCombat.interrupt(this.boss, this.start);
         }

         if (this.boss instanceof CloverPerson npc) {
            int mask = npc.revchiSpentMask(this.start);
            if (mask != this.lastMask) {
               this.maskChanges.add(Map.of("age", this.age, "mask", mask, "boundEntity", npc.revchiBoundEntityId()));
            }

            this.lastMask = mask;
         }

         this.owner.xo = this.owner.getX();
         this.owner.yo = this.owner.getY();
         this.owner.zo = this.owner.getZ();
         if (this.fixture.equals("dodge") && this.age == CloverRevchiKit.page(this.move).commit() - 2) {
            this.tp(this.aim.add(6.0, 0.0, 0.0));
         }

         if (this.fixture.equals("spent") && this.age == 49) {
            this.tp(this.aim);
         }

         if (this.age >= CloverRevchiKit.page(this.move).commit() && this.age <= 49 && this.hits.isEmpty()) {
            double delta = this.owner.position().distanceTo(this.expected);
            this.greatestError = Math.max(delta, this.greatestError);
            this.activeSamples++;
            if (delta < 0.08) {
               this.accurateTicks++;
            }
         }
      }
   }

   private void crossingMove(Post event) {
      if (this.boss != null && isCrossing(this.fixture) && this.owner.level().getGameTime() - this.start == crossing(this.move)) {
         this.crossFrom = List.of(this.owner.getX(), this.owner.getY(), this.owner.getZ());
         double width = crossWidth(this.fixture);
         this.expected = this.expected.add(width, 0.0, 0.0);
         if (this.fixture.equals("teleport_miss")) {
            this.owner.snapTo(this.expected.x, this.expected.y, this.expected.z, 180.0F, 0.0F);
         } else {
            this.owner.move(MoverType.SELF, new Vec3(width, 0.0, 0.0));
         }

         this.crossTo = List.of(this.owner.getX(), this.owner.getY(), this.owner.getZ());
      }
   }

   private static int crossing(String spell) {
      return spell.equals("revchi_iron_chain_binding") ? 27 : 30;
   }

   private static boolean isCrossing(String kind) {
      return Set.of("between_ticks", "long_crossing", "teleport_miss").contains(kind);
   }

   private static double crossWidth(String kind) {
      return kind.equals("between_ticks") ? 5.4 : 18.0;
   }

   private void damage(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e) {
      if (this.boss != null && e.getEntity() == this.owner && e.getSource().getEntity() == this.boss && !(e.getInflictedDamage() <= 0.0F)) {
         this.hits
            .add(
               Map.of(
                  "age",
                  this.owner.level().getGameTime() - this.start,
                  "damage",
                  e.getHealthDamage(),
                  "inflicted",
                  e.getInflictedDamage(),
                  "move",
                  String.valueOf(Combat.resolvingMove()),
                  "type",
                  e.getSource().type().msgId()
               )
            );
      }
   }

   private void finish() {
      int early = CloverRevchiKit.page(this.move).commit();
      int finalAge = this.move.equals("revchi_iron_chain_binding") ? 33 : 44;
      long direct = this.hits.stream().filter(h -> this.move.equals(h.get("move")) && ((Number)h.get("age")).intValue() <= finalAge).count();
      boolean positive = Set.of("endpoint", "midspan", "between_ticks", "long_crossing").contains(this.fixture);
      boolean timely = this.hits.stream().noneMatch(h -> ((Number)h.get("age")).intValue() < early);
      boolean crossed = !isCrossing(this.fixture)
         || this.crossFrom.size() == 3
            && this.crossTo.size() == 3
            && Math.abs(this.crossTo.getFirst() - this.crossFrom.getFirst() - crossWidth(this.fixture)) < 0.01
            && (!positive || this.hits.stream().anyMatch(h -> this.move.equals(h.get("move")) && ((Number)h.get("age")).intValue() == crossing(this.move)));
      Map<String, Object> report = new LinkedHashMap<>();
      report.put("move", this.move);
      report.put("case", this.fixture);
      report.put("activeHits", direct);
      report.put("hits", List.copyOf(this.hits));
      report.put("markedFeet", List.of(this.mark.x, this.mark.y, this.mark.z));
      report.put("lastFeet", List.of(this.owner.getX(), this.owner.getY(), this.owner.getZ()));
      report.put("firstActive", early);
      report.put("lastActive", finalAge);
      report.put("positionSamples", this.activeSamples);
      report.put("samplesInPosition", this.accurateTicks);
      report.put("greatestPositionError", this.greatestError);
      report.put("startHp", this.initialHealth);
      report.put("endHp", this.owner.getHealth());
      report.put("initialTargetId", this.owner.getId());
      report.put("spentMask", List.copyOf(this.maskChanges));
      report.put("loaded", this.owner.connection.hasClientLoaded());
      report.put("bossFeet", List.of(this.boss.getX(), this.boss.getY(), this.boss.getZ()));
      if (!this.crossFrom.isEmpty()) {
         report.put("crossFrom", this.crossFrom);
         report.put("crossTo", this.crossTo);
      }

      this.audit.log("REVCHI_CONTACT " + JSON.toJson(report));
      if (this.audio != null) {
         this.audio.finish(this.audit, this.move, this.fixture, this.start, this.hits);
      }

      if (this.verify && this.fixture.equals("endpoint")) {
         HageQa.result(this.audit, this.move + "_client_phases", this.shots == 7, "captured tell, active and spent from the tracked cast, mask=" + this.shots);
      }

      HageQa.result(
         this.audit,
         this.move + "_" + this.fixture + "_position",
         this.accurateTicks == this.activeSamples && this.activeSamples > 0,
         "samples=" + this.activeSamples + " maximum error=" + this.greatestError
      );
      if (this.verify || this.fixture.equals("endpoint") || this.fixture.equals("dodge") || this.fixture.equals("spent")) {
         HageQa.result(
            this.audit,
            this.move + "_" + this.fixture,
            timely && crossed && (positive ? direct > 0L : this.hits.isEmpty()) && direct <= (this.move.equals("revchi_iron_chain_binding") ? 1 : 5),
            "active=" + direct + " actual=" + this.hits
         );
      }

      CloverRevchiCombat.forget(this.boss);
      this.boss.discard();
      this.boss = null;
      CloverRevchiCombat.forget(this.owner);
      this.owner.level().removePlayerImmediately(this.owner, RemovalReason.UNLOADED_WITH_PLAYER);
      this.viewer.connection.send(new ClientboundPlayerInfoRemovePacket(List.of(this.owner.getUUID())));
      this.restore.forEach((at, state) -> this.owner.level().setBlockAndUpdate(at, state));
      this.restore.clear();
   }

   private Vec3 layerCenter(String spell, long startTick, boolean subTick) {
      try {
         CloverMoveDef def = CloverMoveDef.load(spell);
         final CloverCastRigCore rig = CloverCastRigCore.forMove(spell);
         CloverMoveSpace space = new CloverMoveSpace(this.origin.x, this.origin.y, this.origin.z, 0.0);
         final CloverCastRigCore.Target target = CloverCastRigCore.target(rig.aimPoint(), new double[]{0.0, 0.0, -9.0});
         final CloverCastRigCore.Situation sit = new CloverCastRigCore.Situation(
            target.distance(), target.height(), 0.0, null, 0.0, startTick, 1, target.x(), null
         );
         var env = new CloverMoveCore.Env() {
            {
               Objects.requireNonNull(RevchiContactCases.this);
            }

            @Override
            public CloverMoveCore.Frame frame(String name, double when) {
               if (!name.startsWith("target_")) {
                  return rig.frame(name, when, sit);
               } else {
                  double y = target.height() + (name.equals("target_chest") ? 1.2 : 0.0);
                  return new CloverMoveCore.Frame(
                     new double[]{target.x(), y, -target.distance()}, new double[]{1.0, 0.0, 0.0}, new double[]{0.0, 1.0, 0.0}, new double[]{0.0, 0.0, -1.0}
                  );
               }
            }

            @Override
            public double[][] bookRim(double when) {
               return new double[0][];
            }

            @Override
            public long castSeed() {
               return 0L;
            }
         };
         double when = crossing(spell) - (subTick ? 0.5 : 0.0);
         Vec3 best = null;
         double score = Double.MAX_VALUE;

         for (CloverMoveDef.Layer layer : def.layers()) {
            if (layer.id().startsWith("lash_0_") || layer.id().startsWith("seg_0_")) {
               double[] pos = CloverMoveCore.positionAt(def, layer, when, env, CloverMoveMotion.forMove(def));
               if (pos != null) {
                  double dist = Math.abs(-pos[2] - 4.9);
                  if (dist < score) {
                     double[] w = space.toWorld(pos);
                     best = new Vec3(w[0], Math.max(this.origin.y, w[1] - 0.9), w[2]);
                     score = dist;
                  }
               }
            }
         }

         if (best == null) {
            throw new IllegalStateException("No visible midspan layer at " + when + " in " + spell);
         } else {
            return best;
         }
      } catch (IOException var22) {
         throw new IllegalStateException(var22);
      }
   }
}
