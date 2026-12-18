package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientHeathEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.Combat;
import com.blockclover.combat.DiscontinuousMovement;
import com.blockclover.combat.ai.KitBrain;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.MovePicks;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.CloverHeathEventPayload;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerMana;
import com.blockclover.stats.PlayerStats;
import com.google.gson.Gson;
import java.io.BufferedWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class WolfMovementScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final Map<String, Object> report = new LinkedHashMap<>();
   private final List<WolfMovementScenario.Step> steps = new ArrayList<>();
   private final List<WolfMovementScenario.Local> local = new ArrayList<>();
   private final List<WolfPoseProbe.Sample> bones = new ArrayList<>();
   private final List<WolfMovementScenario.Frame> frames = new ArrayList<>();
   private final List<WolfMovementScenario.Damage> hits = new ArrayList<>();
   private final List<String> inputs = new ArrayList<>();
   private final List<CloverBeast> wolves = new ArrayList<>();
   private final Set<UUID> observed = ConcurrentHashMap.newKeySet();
   private final Set<UUID> removed = new HashSet<>();
   private final Consumer<Post> sample = event -> this.serverTick();
   private final Consumer<Pre> steer = event -> this.drive();
   private final Consumer<net.neoforged.neoforge.client.event.RenderFrameEvent.Post> frame = event -> this.capture();
   private final Consumer<net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post> damage = this::damage;
   private volatile WolfMovementScenario.Site current;
   private volatile long began = -1L;
   private volatile long age;
   private volatile long takeoff;
   private volatile long finish;
   private volatile Vec3 centre;
   private long lastClient;
   private long lastPicture;
   private int sequence;
   private int pending;
   private Path output;
   private ServerPlayer player;
   private QuestSave quest;
   private PlayerStats stats;
   private CloverPlayerGrimoire book;
   private ItemStack hand;
   private ItemStack offhand;
   private ServerLevel home;
   private Vec3 start;
   private GameType mode;
   private float health;
   private float yaw;
   private float pitch;
   private int food;
   private CameraType camera;
   private boolean attacked;
   private long nextCast;
   private final List<Long> casts = new CopyOnWriteArrayList<>();
   private final Map<Long, List<CloverHeathEventPayload>> spellEvents = new LinkedHashMap<>();
   private PlayerMana mana;
   private UnlockMarks unlocks;
   private MovePicks picks;

   @Override
   public String description() {
      return "Actual quest wolves, paired server, client and rendered geometry by identity";
   }

   @Override
   public long timeoutSeconds() {
      return 400L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_and_player_ready", ANY, 0.0F, 80.0F, mc -> mc.player != null && mc.getSingleplayerServer() != null);
      s.action("save_and_listen", ANY, 0.0F, (mc, a) -> {
         if (mc.player.isDeadOrDying()) {
            mc.player.respawn();
         }

         this.output = a.output();
         this.camera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         NeoForge.EVENT_BUS.addListener(Post.class, this.sample);
         NeoForge.EVENT_BUS.addListener(Pre.class, this.steer);
         NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderFrameEvent.Post.class, this.frame);
         NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, this.damage);
         WolfPoseProbe.start(pose -> {
            if (this.current != null && this.began > 0L && this.observed.contains(pose.uuid())) {
               this.bones.add(pose);
            }
         });
         HageQa.onServer(mc, p -> {
            this.player = p;
            this.home = p.level();
            this.start = p.position();
            this.mode = p.gameMode();
            this.health = p.getHealth();
            this.food = p.getFoodData().getFoodLevel();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.mana = CloverMana.of(p);
            this.unlocks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
            this.picks = (MovePicks)p.getData(CloverAttachments.MOVE_PICKS);
            this.quest = (QuestSave)p.getData(CloverQuests.QUEST_SAVE);
            this.stats = CloverStats.stats(p);
            this.book = CloverPlayerGrimoire.of(p);
            this.hand = p.getMainHandItem().copy();
            this.offhand = p.getOffhandItem().copy();
            p.setData(CloverQuests.QUEST_SAVE, QuestSave.EMPTY);
            QuestQa.load(p, null);
            p.setGameMode(GameType.SURVIVAL);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("heath"));
            return null;
         });
      });
      s.command("daylight_at_the_quest_sites", ANY, 0.0F, "execute in blockclover:hage run time set noon");

      for (WolfMovementScenario.Site site : List.of(
         new WolfMovementScenario.Site("two_pelts", "prelude/er_pelts", "rib_edge", "wolf", 8, false),
         new WolfMovementScenario.Site("forest_kin", "journey/forest_kin", "road_forest_ambush", "road_wolf", 9, false),
         new WolfMovementScenario.Site("two_pelts_fang", "prelude/er_pelts", "rib_edge", "wolf", 8, false),
         new WolfMovementScenario.Site("two_pelts_freeze", "prelude/er_pelts", "rib_edge", "wolf", 8, false),
         new WolfMovementScenario.Site("two_pelts_edge", "prelude/er_pelts", "rib_edge", "wolf", 8, true),
         new WolfMovementScenario.Site("forest_kin_edge", "journey/forest_kin", "road_forest_ambush", "road_wolf", 9, true)
      )) {
         String only = System.getenv("CLOVER_WOLF_CASE");
         if (only == null || List.of(only.split(",")).contains(site.name)) {
            s.action(site.name + "_enter", ANY, 0.0F, (mc, a) -> {
               if (mc.gui.screen() != null) {
                  mc.gui.setScreen(null);
               }

               this.local.clear();
               this.bones.clear();
               this.frames.clear();
               this.spellEvents.clear();
               this.lastClient = this.lastPicture = -1L;
               this.attacked = false;
               HageQa.onServer(mc, p -> {
                  this.steps.clear();
                  this.hits.clear();
                  this.inputs.clear();
                  this.wolves.clear();
                  this.observed.clear();
                  this.removed.clear();
                  this.began = -1L;
                  this.age = 0L;
                  this.finish = 0L;
                  this.takeoff = -1L;
                  this.casts.clear();
                  this.nextCast = 0L;
                  QuestQa.reset(p);
                  QuestQa.complete(p, "prelude/m4");
                  QuestQa.complete(p, "prelude/m6");
                  CloverStats.setLevel(p, site.level);
                  p.setHealth(p.getMaxHealth());
                  p.getFoodData().setFoodLevel(16);
                  CloverMana.fill(p);
                  CloverPages.refresh(p);
                  this.inputs.add("entry progression level " + CloverStats.stats(p).level() + "; bound book " + CloverPlayerGrimoire.equipped(p).id());
                  QuestQa.start(p, site.quest);
                  QuestQa.step(p, site.quest);
                  if (!QuestQa.goTo(p, site.place)) {
                     throw new IllegalStateException(site.place);
                  } else {
                     this.centre = p.position();
                     if (CloverStats.stats(p).level() != site.level) {
                        throw new IllegalStateException("Unexpected entry level for " + site.name);
                     } else {
                        this.current = site;
                        return null;
                     }
                  }
               });
            });
            s.waitFor(site.name + "_ordinary_encounter", ANY, 0.0F, 60.0F, mc -> this.finish != 0L);
            s.action(
               site.name + "_paired_evidence",
               ANY,
               0.0F,
               (mc, a) -> {
                  keys(mc, false, false, false, false);
                  HageQa.onServer(
                     mc,
                     p -> {
                        this.current = null;
                        long received = this.hits.stream().filter(h -> h.to.equals(p.getUUID())).count();
                        long joined = this.bones
                           .stream()
                           .filter(b -> this.steps.stream().anyMatch(row -> row.uuid.equals(b.uuid()) && row.tick == b.tick()))
                           .count();
                        HageQa.result(
                           a,
                           site.name + "_joined_server_client_and_render",
                           this.steps.size() > 80 && joined > 20L && !this.local.isEmpty(),
                           "server ticks="
                              + this.steps.size()
                              + ", observed poses on matching server tick="
                              + joined
                              + ", client ticks="
                              + this.local.size()
                              + ", received hits="
                              + received
                        );
                        if (!site.leave && !spell(site)) {
                           HageQa.result(a, site.name + "_melee_contact", received > 0L, "positive damage events=" + received);
                        }

                        double maxStride = 0.0;
                        HashMap<UUID, WolfMovementScenario.Step> last = new HashMap<>();

                        for (WolfMovementScenario.Step row : this.steps) {
                           WolfMovementScenario.Step before = last.put(row.uuid, row);
                           if (before != null && row.tick == before.tick + 1L) {
                              maxStride = Math.max(maxStride, row.at.subtract(before.at).horizontalDistance());
                           }
                        }

                        HageQa.result(a, site.name + "_bounded_horizontal_motion", maxStride <= 1.3, "max horizontal blocks per tick=" + maxStride);
                        if (site.leave) {
                           HageQa.result(
                              a,
                              site.name + "_quest_dismisses_after_disengagement",
                              this.takeoff > 0L && !this.removed.isEmpty(),
                              "owner leave tick " + this.takeoff + ", original wolves dismissed=" + this.removed.size()
                           );
                        }

                        if (site.name.equals("two_pelts_freeze")) {
                           List<CloverHeathEventPayload> thaws = this.spellEvents
                              .values()
                              .stream()
                              .flatMap(Collection::stream)
                              .filter(e -> e.event().equals("thaw"))
                              .toList();
                           long engaged = thaws.stream()
                              .filter(
                                 e -> this.steps
                                    .stream()
                                    .anyMatch(
                                       r -> r.entity == e.targetId()
                                          && r.tick >= e.tick()
                                          && r.tick <= e.tick() + 5L
                                          && r.ground
                                          && r.target != null
                                          && r.at.subtract(r.player).horizontalDistance() > 6.0
                                    )
                              )
                              .count();
                           HageQa.result(
                              a,
                              "heath_ground_freeze_released_during_pursuit",
                              engaged > 0L,
                              thaws.size() + " thaws, " + engaged + " grounded pursuing wolves over six blocks from their owner"
                           );
                        }

                        this.report.put(site.name + "_spells", new LinkedHashMap<>(this.spellEvents));
                        this.report
                           .put(
                              site.name,
                              Map.of(
                                 "quest",
                                 site.quest,
                                 "place",
                                 site.place,
                                 "owner",
                                 p.getUUID(),
                                 "centre",
                                 this.centre,
                                 "server",
                                 List.<WolfMovementScenario.Step>copyOf(this.steps),
                                 "client",
                                 List.<WolfMovementScenario.Local>copyOf(this.local),
                                 "render",
                                 List.<WolfPoseProbe.Sample>copyOf(this.bones),
                                 "frames",
                                 List.<WolfMovementScenario.Frame>copyOf(this.frames),
                                 "damage",
                                 List.<WolfMovementScenario.Damage>copyOf(this.hits),
                                 "inputs",
                                 List.<String>copyOf(this.inputs)
                              )
                           );
                        return null;
                     }
                  );

                  try (BufferedWriter writer = Files.newBufferedWriter(this.output.resolve("wolf-" + site.name + ".json"))) {
                     new Gson().toJson(Map.of("encounter", this.report.get(site.name), "spells", this.report.get(site.name + "_spells")), writer);
                  }
               }
            );
         }
      }

      s.waitFor("all_capture_writes", ANY, 0.0F, 20.0F, mc -> this.pending == 0);
      s.action("write_traces_and_restore", ANY, 0.0F, (mc, a) -> {
         WolfPoseProbe.stop();
         NeoForge.EVENT_BUS.unregister(this.sample);
         NeoForge.EVENT_BUS.unregister(this.steer);
         NeoForge.EVENT_BUS.unregister(this.frame);
         NeoForge.EVENT_BUS.unregister(this.damage);

         try (BufferedWriter writer = Files.newBufferedWriter(this.output.resolve("wolf-movement.json"))) {
            new Gson().toJson(this.report, writer);
         }

         HageQa.onServer(mc, p -> {
            QuestQa.reset(p);
            p.teleportTo(this.home, this.start.x, this.start.y, this.start.z, Set.of(), this.yaw, this.pitch, true);
            p.setData(CloverQuests.QUEST_SAVE, this.quest);
            QuestQa.load(p, null);
            CloverStats.set(p, this.stats);
            p.setData(CloverAttachments.PLAYER_MANA, this.mana);
            p.setData(CloverAttachments.MOVE_PICKS, this.picks);
            p.setData(CloverAttachments.UNLOCK_MARKS, this.unlocks);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.book);
            CloverPages.refresh(p);
            p.setItemInHand(InteractionHand.MAIN_HAND, this.hand);
            p.setItemInHand(InteractionHand.OFF_HAND, this.offhand);
            p.setGameMode(this.mode);
            p.setHealth(this.health);
            p.getFoodData().setFoodLevel(this.food);
            return null;
         });
         mc.options.setCameraType(this.camera);
      });
      s.done(ANY, 0.0F);
   }

   private void serverTick() {
      WolfMovementScenario.Site site = this.current;
      if (site != null && this.player != null && this.finish == 0L) {
         long now = this.player.level().getGameTime();
         if (now % 3L == 0L && (this.wolves.size() < 2 || now % 12L == 0L)) {
            for (CloverBeast w : this.player
               .level()
               .getEntitiesOfClass(
                  CloverBeast.class,
                  this.player.getBoundingBox().inflate(96.0),
                  b -> Combat.claimOf(b).kit().equals(site.kit) && this.player.getUUID().equals(Combat.claimOf(b).owner())
               )) {
               if (this.observed.add(w.getUUID())) {
                  this.wolves.add(w);
               }
            }
         }

         if (!this.wolves.isEmpty()) {
            if (this.began < 0L) {
               this.began = now;
            }

            this.age = now - this.began;

            for (CloverBeast wx : this.wolves) {
               if (wx.isAlive() && !wx.isRemoved()) {
                  if (wx.brain() instanceof McBrain b) {
                     KitBrain.View v = b.kit().view();
                     this.steps
                        .add(
                           new WolfMovementScenario.Step(
                              now,
                              System.nanoTime(),
                              wx.getUUID(),
                              wx.getId(),
                              wx.position(),
                              wx.getDeltaMovement(),
                              wx.getYRot(),
                              wx.onGround(),
                              ((DiscontinuousMovement)wx).blockclover$movementRevision(),
                              v.state().name(),
                              v.option(),
                              String.valueOf(v.phase()),
                              v.phaseTick(),
                              v.target(),
                              wx.action(),
                              this.player.position(),
                              this.player.getHealth(),
                              wx.getAttributeValue(Attributes.MOVEMENT_SPEED),
                              wx.getAttributeBaseValue(Attributes.MOVEMENT_SPEED),
                              wx.getMoveControl().getSpeedModifier(),
                              !wx.getNavigation().isDone(),
                              new Vec3(wx.getMoveControl().getWantedX(), wx.getMoveControl().getWantedY(), wx.getMoveControl().getWantedZ())
                           )
                        );
                  }
               } else if (this.removed.add(wx.getUUID())) {
                  this.inputs.add("tick " + now + " wolf " + wx.getUUID() + " removed=" + wx.getRemovalReason());
               }
            }

            if (spell(site) && this.age >= 2L && now >= this.nextCast && this.casts.size() < 5) {
               Stream<CloverBeast> living = this.wolves.stream().filter(LivingEntity::isAlive);
               Comparator<CloverBeast> byDistance = Comparator.comparingDouble(e -> e.distanceTo(this.player));
               CloverBeast wxx = this.casts.isEmpty() && site.name.equals("two_pelts_fang")
                  ? living.max(byDistance).orElse(null)
                  : living.min(byDistance).orElse(null);
               if (wxx != null && wxx.distanceTo(this.player) < 12.0F) {
                  Vec3 towards = wxx.position().subtract(this.player.position()).horizontal().normalize();
                  boolean freeze = site.name.equals("two_pelts_freeze");
                  Vec3 aim = freeze
                     ? wxx.getBoundingBox().getCenter()
                     : this.player.position().add(towards.scale(Math.clamp(wxx.distanceTo(this.player) - 2.7, 1.65, 6.5))).add(0.0, 0.15, 0.0);
                  this.player.lookAt(Anchor.EYES, aim);
                  CloverGrimoires.Book bk = CloverGrimoires.book("heath");
                  CloverGrimoires.Move fang = bk.page(site.name.equals("two_pelts_freeze") ? "heath_ground_freeze" : "heath_heavenly_ice_fang");
                  boolean accepted = CloverPages.cast(this.player, bk.moves().indexOf(fang));
                  if (accepted) {
                     this.casts.add(now);
                  }

                  this.inputs.add("tick " + now + " " + fang.id() + " at " + wxx.getUUID() + " accepted=" + accepted);
                  this.nextCast = now + (accepted ? (site.name.equals("two_pelts_freeze") ? 162 : 78) : 5);
               }
            }

            if (this.takeoff < 0L && (this.player.getHealth() < 8.0F || site.leave && this.age >= 270L)) {
               this.takeoff = now;
               if (site.leave) {
                  Vec3 dest = this.centre.add(site.kit.equals("wolf") ? -80.0 : 80.0, 0.0, 0.0);
                  int y = this.player.level().getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(dest.x), (int)Math.floor(dest.z));
                  this.player.teleportTo(dest.x, y, dest.z);
                  this.inputs.add("tick " + now + " owner leaves objective radius for reset control");
               }
            }

            if (site.leave
               ? this.takeoff > 0L && now - this.takeoff >= 235L
               : this.age >= 205L && this.hits.stream().anyMatch(h -> h.to.equals(this.player.getUUID())) || this.age >= 350L || this.takeoff > 0L) {
               this.finish = now;
            }
         }
      }
   }

   private static void keys(Minecraft mc, boolean forward, boolean back, boolean left, boolean right) {
      mc.options.keyUp.setDown(forward);
      mc.options.keyDown.setDown(back);
      mc.options.keyLeft.setDown(left);
      mc.options.keyRight.setDown(right);
   }

   private void drive() {
      Minecraft mc = Minecraft.getInstance();
      WolfMovementScenario.Site site = this.current;
      if (mc.level != null && mc.player != null && site != null && this.began >= 0L && this.finish == 0L) {
         long tick = mc.level.getGameTime();
         List<CloverBeast> watched = mc.level
            .getEntitiesOfClass(
               CloverBeast.class, mc.player.getBoundingBox().inflate(100.0), e -> e.getType() == CloverNpcs.WOLF.get() && this.observed.contains(e.getUUID())
            );
         if (tick != this.lastClient) {
            for (CloverBeast w : watched) {
               this.local
                  .add(
                     new WolfMovementScenario.Local(
                        tick,
                        System.nanoTime(),
                        w.getUUID(),
                        w.getId(),
                        w.position(),
                        ((DiscontinuousMovement)w).blockclover$movementRevision(),
                        w.getPositionCodec().getBase(),
                        w.getInterpolation().position()
                     )
                  );
            }

            this.lastClient = tick;
         }

         if (spell(site)) {
            for (long start : List.copyOf(this.casts)) {
               List<CloverHeathEventPayload> events = ClientHeathEffects.events(mc.player.getId(), start);
               if (!events.isEmpty()) {
                  this.spellEvents.put(start, List.copyOf(events));
               }
            }
         }

         if (this.takeoff >= 0L) {
            keys(mc, false, false, false, false);
         } else {
            CloverBeast nearest = watched.stream().min(Comparator.comparingDouble(e -> e.distanceTo(mc.player))).orElse(null);
            if (nearest != null) {
               mc.player.lookAt(Anchor.EYES, nearest.getEyePosition());
               if (!site.leave && !this.attacked && this.age >= 46L && nearest.distanceTo(mc.player) < 2.9 && mc.gameMode != null) {
                  mc.gameMode.attack(mc.player, nearest);
                  mc.player.swing(InteractionHand.MAIN_HAND);
                  this.attacked = true;
               }

               if (spell(site)) {
                  long since = this.casts.isEmpty() ? -100L : tick - this.casts.getLast();
                  keys(
                     mc,
                     since >= 65L && nearest.distanceTo(mc.player) > 2.6,
                     since >= (site.name.equals("two_pelts_freeze") ? 10 : 22) && since < 62L && nearest.distanceTo(mc.player) < 12.0F,
                     false,
                     false
                  );
               } else if (site.leave && this.age > 30L) {
                  Vec3 delta = this.centre.add(site.kit.equals("wolf") ? -46.0 : 46.0, 0.0, 0.0).subtract(mc.player.position());
                  Vec3 forward = mc.player.getLookAngle().horizontal().normalize();
                  double ahead = forward.dot(delta.horizontal().normalize());
                  double side = forward.cross(delta.horizontal().normalize()).y;
                  keys(mc, ahead > 0.35, ahead < -0.35, side > 0.35, side < -0.35);
               } else {
                  keys(
                     mc,
                     this.age >= 54L && this.age < 70L,
                     false,
                     this.age >= 32L && this.age < 54L || this.age >= 100L && this.age < 123L,
                     this.age >= 72L && this.age < 99L
                  );
               }
            }
         }
      }
   }

   private static boolean spell(WolfMovementScenario.Site site) {
      return site.name.equals("two_pelts_fang") || site.name.equals("two_pelts_freeze");
   }

   private void damage(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
      if (this.current != null && !(event.getHealthDamage() <= 0.0F) && event.getSource().getEntity() != null) {
         LivingEntity victim = event.getEntity();
         Entity who = event.getSource().getEntity();
         if (this.wolves.contains(who) || this.wolves.contains(victim)) {
            CloverBeast w = who instanceof CloverBeast bx ? bx : (victim instanceof CloverBeast b ? b : null);
            String option = w != null && w.brain() instanceof McBrain bxx ? bxx.kit().view().option() : "";
            this.hits
               .add(
                  new WolfMovementScenario.Damage(
                     victim.level().getGameTime(), who.getUUID(), victim.getUUID(), event.getHealthDamage(), who.position(), victim.position(), option
                  )
               );
         }
      }
   }

   private void capture() {
      WolfMovementScenario.Site site = this.current;
      Minecraft mc = Minecraft.getInstance();
      if (site != null && this.began >= 0L && this.finish == 0L && mc.level != null && this.takeoff <= 0L && this.age <= 310L) {
         long tick = mc.level.getGameTime();
         if (tick != this.lastPicture && mc.player != null) {
            this.lastPicture = tick;
            if (!site.leave || this.age <= 120L || tick % 3L == 0L) {
               String file = String.format(Locale.ROOT, "wolf_%s_%06d_%04d.png", site.name, tick, ++this.sequence);
               float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
               Camera cam = mc.gameRenderer.mainCamera();
               this.frames.add(new WolfMovementScenario.Frame(file, tick, System.nanoTime(), pt, cam.position(), cam.yRot(), cam.xRot(), cam.getFov()));
               this.pending++;
               Screenshot.grab(this.output.toFile(), file, mc.gameRenderer.mainRenderTarget(), 1, msg -> mc.execute(() -> this.pending--));
            }
         }
      }
   }

   private record Damage(long tick, UUID from, UUID to, float hp, Vec3 attacker, Vec3 victim, String option) {
   }

   private record Frame(String file, long tick, long nanos, float partial, Vec3 camera, float yaw, float pitch, float fov) {
   }

   private record Local(long tick, long nanos, UUID uuid, int entity, Vec3 at, int revision, Vec3 packetBase, Vec3 interpolationTarget) {
   }

   private record Site(String name, String quest, String place, String kit, int level, boolean leave) {
   }

   private record Step(
      long tick,
      long nanos,
      UUID uuid,
      int entity,
      Vec3 at,
      Vec3 velocity,
      float yaw,
      boolean ground,
      int revision,
      String state,
      String option,
      String phase,
      int phaseTick,
      UUID target,
      String action,
      Vec3 player,
      float playerHp,
      double speed,
      double baseSpeed,
      double moveControlSpeed,
      boolean hasPath,
      Vec3 wanted
   ) {
   }
}
