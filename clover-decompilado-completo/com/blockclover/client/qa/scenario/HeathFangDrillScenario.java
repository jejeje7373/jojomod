package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientHeathEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverHeathGeometry;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.MovePicks;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverHeathEventPayload;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.DrillRules;
import com.blockclover.quest.site.Drills;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerMana;
import com.blockclover.stats.PlayerStats;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class HeathFangDrillScenario implements ClientQaScenario {
   private static final String FANG = "heath_heavenly_ice_fang";
   private static final int IMPACT = CloverHeathKit.page("heath_heavenly_ice_fang").beat("impact");
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private final List<Map<String, Object>> results = new ArrayList<>();
   private final Map<Long, HeathFangDrillScenario.Frame> frames = new LinkedHashMap<>();
   private final Consumer<Post> sampler = event -> this.sample();
   private final Consumer<net.neoforged.neoforge.client.event.ClientTickEvent.Post> closeMonthCard = event -> {
      if (Minecraft.getInstance().gui.screen() instanceof QuestMonthScreen month) {
         month.onClose();
      }
   };
   private ServerPlayer player;
   private HeathFangDrillScenario.Saved saved;
   private CameraType camera;
   private boolean battle;
   private DrillProp face;
   private HeathFangDrillScenario.Lesson lesson;
   private long started = -1L;
   private Vec3 stand;
   private int before;
   private int after;
   private String hudBefore;
   private CloverHeathEventPayload spell;
   private volatile boolean cooldownSeen;

   @Override
   public String description() {
      return "Heavenly Ice Fang on Hage's swinging and stationary painted faces, owner HUD and impact geometry";
   }

   @Override
   public long timeoutSeconds() {
      return 270L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("live_player", ClientAudit.AnyScreen.class, 0.0F, 50.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else {
            if (mc.gui.screen() instanceof DeathScreen) {
               mc.player.respawn();
            }

            if (mc.gui.screen() instanceof QuestMonthScreen month) {
               month.onClose();
            }

            return mc.player.isAlive() && mc.gui.screen() == null;
         }
      });
      s.action(
         "equip_bound_heath_in_hage",
         GAME,
         0.0F,
         (mc, log) -> {
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class, this.closeMonthCard);
            this.camera = mc.options.getCameraType();
            this.battle = BattleMode.on();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            HageQa.onServer(
               mc,
               p -> {
                  this.player = p;
                  this.saved = new HeathFangDrillScenario.Saved(
                     p.level(),
                     p.position(),
                     p.getYRot(),
                     p.getXRot(),
                     p.gameMode.getGameModeForPlayer(),
                     p.getMainHandItem().copy(),
                     p.getOffhandItem().copy(),
                     CloverPlayerGrimoire.of(p),
                     (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS),
                     (MovePicks)p.getData(CloverAttachments.MOVE_PICKS),
                     CloverStats.stats(p),
                     (PlayerMana)p.getData(CloverAttachments.PLAYER_MANA),
                     (QuestSave)p.getData(CloverQuests.QUEST_SAVE),
                     p.getHealth()
                  );
                  p.setGameMode(GameType.SURVIVAL);
                  p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                  p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                  p.setData(CloverAttachments.BOUND_GRIMOIRES, CloverPlayerGrimoire.NONE);
                  CloverPlayerGrimoire.bind(p, CloverGrimoires.book("heath"));
                  CloverStats.setLevel(p, 30);
                  CloverPages.qaOpenAll(p);
                  CloverMana.fill(p);
                  Vec3 at = SiteGround.anchor("yard", "swing_stand");
                  return p.teleportTo(HageQa.hage(p), at.x, at.y, at.z, Set.of(), -90.0F, 0.0F, true);
               }
            );
            NeoForge.EVENT_BUS.addListener(Post.class, this.sampler);
         }
      );
      s.command("day_in_yard", GAME, 0.0F, "time set noon");
      s.command("clear_in_yard", GAME, 0.0F, "weather clear");
      HageQa.drawBook(s, "heath", "heath");
      this.stage(s, HeathFangDrillScenario.Lesson.MOVING);
      this.cast(s, "outward_crossing", HeathFangDrillScenario.Lesson.MOVING, 2, HeathFangDrillScenario.Aim.HIT, 1, true);
      this.cast(s, "opposite_crossing_same_disc", HeathFangDrillScenario.Lesson.MOVING, 34, HeathFangDrillScenario.Aim.HIT, 0, false);
      this.cast(s, "disc_leaves_spike", HeathFangDrillScenario.Lesson.MOVING, 15, HeathFangDrillScenario.Aim.SWING_ESCAPE, 0, false);
      this.cast(s, "outside_swinging_face", HeathFangDrillScenario.Lesson.MOVING, 2, HeathFangDrillScenario.Aim.GROUND_MISS, 0, false);
      this.stage(s, HeathFangDrillScenario.Lesson.REPEAT);
      this.cast(s, "repeatable_first", HeathFangDrillScenario.Lesson.REPEAT, 2, HeathFangDrillScenario.Aim.HIT, 1, false);
      this.cast(s, "repeatable_second", HeathFangDrillScenario.Lesson.REPEAT, 34, HeathFangDrillScenario.Aim.HIT, 1, false);
      this.stage(s, HeathFangDrillScenario.Lesson.FIXED);
      this.cast(s, "fixed_painted_board", HeathFangDrillScenario.Lesson.FIXED, 0, HeathFangDrillScenario.Aim.HIT, 1, true);
      s.action(
         "restore_player",
         GAME,
         0.0F,
         (mc, log) -> {
            NeoForge.EVENT_BUS.unregister(this.sampler);
            NeoForge.EVENT_BUS.unregister(this.closeMonthCard);
            mc.options.setCameraType(this.camera);
            if (BattleMode.on() != this.battle) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }

            HageQa.onServer(
               mc,
               p -> {
                  p.setData(CloverAttachments.BOUND_GRIMOIRES, this.saved.book);
                  p.setData(CloverAttachments.UNLOCK_MARKS, this.saved.unlocks);
                  p.setData(CloverAttachments.MOVE_PICKS, this.saved.picks);
                  CloverStats.set(p, this.saved.stats);
                  p.setData(CloverAttachments.PLAYER_MANA, this.saved.mana);
                  p.setItemInHand(InteractionHand.MAIN_HAND, this.saved.hand);
                  p.setItemInHand(InteractionHand.OFF_HAND, this.saved.offhand);
                  p.setData(CloverQuests.QUEST_SAVE, this.saved.quest);
                  QuestQa.load(p, null);
                  CloverPages.refresh(p);
                  p.setGameMode(this.saved.mode);
                  p.setHealth(this.saved.health);
                  return p.teleportTo(
                     this.saved.level, this.saved.position.x, this.saved.position.y, this.saved.position.z, Set.of(), this.saved.yaw, this.saved.pitch, true
                  );
               }
            );
         }
      );
      s.done(GAME, 0.15F);
   }

   private void stage(ClientAudit.Script s, HeathFangDrillScenario.Lesson next) {
      String name = next.drill;
      s.action(name + "_real_drill", GAME, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.face = null;
         this.lesson = next;
         QuestQa.load(p, "{}");
         if (next == HeathFangDrillScenario.Lesson.MOVING) {
            QuestQa.month(p, "may");
         }

         QuestQa.start(p, next.quest);

         for (int i = 0; i < next.steps; i++) {
            QuestQa.step(p, next.quest);
         }

         if (!Drills.wanted(p).contains(next.drill)) {
            throw new IllegalStateException("Could not stage " + next.drill);
         } else {
            return null;
         }
      }));
      s.action(name + "_track", GAME, 0.25F, (mc, log) -> QuestClientModel.track(next.quest));
      s.waitFor(name + "_faces_loaded", GAME, 0.0F, 30.0F, mc -> localFace(mc, next) != null);
      s.action(name + "_firing_mark", GAME, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.face = Drills.props(p, kind(next)).stream().filter(prop -> prop.spot() == spot(next)).findFirst().orElseThrow();
         this.stand = new Vec3(this.face.getX() - 8.0, SiteGround.anchor("yard", "cast_stand").y, this.face.getZ());
         return p.teleportTo(p.level(), this.stand.x, this.stand.y, this.stand.z, Set.of(), -90.0F, 0.0F, true);
      }));
      s.waitFor(
         name + "_owner_counter",
         GAME,
         0.15F,
         10.0F,
         mc -> mc.player.position().distanceTo(this.stand) < 0.5 && QuestUiQa.trackerShown() && QuestUiQa.trackerCounterLines().contains(next.counter(0))
      );
   }

   private void cast(
      ClientAudit.Script s, String id, HeathFangDrillScenario.Lesson objective, int phase, HeathFangDrillScenario.Aim shot, int delta, boolean capture
   ) {
      boolean recordEruption = id.equals("outward_crossing");
      long[] lastFrame = new long[]{-4L};
      long[] inputWindow = new long[]{-1L};
      List<Long> keyPresses = new ArrayList<>();
      s.waitFor(id + "_page_ready", GAME, 0.0F, 15.0F, mc -> CloverHeathKit.cooldownLeft(mc.player, "heath_heavenly_ice_fang", 0.0F) <= 0.0F);
      s.action(id + "_before", GAME, 0.1F, (mc, log) -> {
         this.hudBefore = String.join(" | ", QuestUiQa.trackerCounterLines());
         this.started = -1L;
         this.spell = null;
         inputWindow[0] = HageQa.onServer(mc, p -> {
            this.before = this.count();
            this.frames.clear();
            this.cooldownSeen = false;
            CloverMana.fill(p);
            return p.level().getGameTime();
         });
      });
      int[] steady = new int[]{0};
      int[] samples = new int[]{0};
      Predicate<Minecraft> linedUp = mc -> {
         DrillProp target = localFace(mc, objective);
         if (target == null) {
            return false;
         } else {
            Vec3 point = new Vec3(target.getBoundingBox().minX, target.getBoundingBox().getCenter().y, target.getBoundingBox().getCenter().z);
            if (shot == HeathFangDrillScenario.Aim.GROUND_MISS) {
               Iterable<Entity> next = mc.level.entitiesForRendering();
               int sign = -1;

               for (Entity entity : next) {
                  if (entity instanceof DrillProp prop && prop.kind() == DrillProp.Kind.SWING && prop.spot() == 1) {
                     sign = prop.getZ() > target.getZ() ? -1 : 1;
                     break;
                  }
               }

               point = new Vec3(target.getX(), this.stand.y, target.getZ() + sign * 1.5);
            }

            ShoulderAimScenario.aimAt(mc, point, steady);
            if (++samples[0] < 16) {
               return false;
            } else {
               return objective != HeathFangDrillScenario.Lesson.FIXED && Math.floorMod(mc.level.getGameTime() - phase, 64) > 2
                  ? false
                  : BattleMode.bookDrawn(mc.player);
            }
         }
      };
      s.waitFor(id + "_normal_page_key", GAME, 0.0F, 12.0F, mc -> {
         if (!linedUp.test(mc)) {
            return false;
         } else {
            keyPresses.add(mc.level.getGameTime());
            HageQa.castPage(mc, "heath_heavenly_ice_fang");
            return true;
         }
      });
      s.waitFor(
         id + "_server_cast",
         GAME,
         0.0F,
         20.0F,
         mc -> {
            long now = mc.level.getGameTime();
            int caster = mc.player.getId();
            CastStartPayload cast = ClientCasts.active(caster, now);
            if (cast != null && "heath_heavenly_ice_fang".equals(cast.moveId()) && cast.startTick() >= inputWindow[0]) {
               this.spell = castEvent(caster, cast.startTick());
            }

            if (this.spell == null && this.cooldownSeen) {
               for (long tick = inputWindow[0]; tick <= now + 1L && this.spell == null; tick++) {
                  this.spell = castEvent(caster, tick);
               }
            }

            if (this.spell != null) {
               this.started = this.spell.start();
               return true;
            } else {
               if (!this.cooldownSeen
                  && !keyPresses.isEmpty()
                  && keyPresses.size() < 3
                  && now - keyPresses.getLast() >= 20L
                  && CloverHeathKit.cooldownLeft(mc.player, "heath_heavenly_ice_fang", 0.0F) == 0.0F
                  && linedUp.test(mc)) {
                  keyPresses.add(now);
                  HageQa.castPage(mc, "heath_heavenly_ice_fang");
               }

               return false;
            }
         }
      );
      s.waitFor(id + "_eruption", GAME, 0.0F, 8.0F, mc -> {
         if (this.spell == null) {
            return true;
         } else {
            if (recordEruption) {
               this.recordFrame(s, mc, lastFrame);
            }

            return mc.level.getGameTime() >= this.started + IMPACT + 1L;
         }
      });
      if (capture) {
         s.capture(id + "_eruption_and_owner_hud", GAME, 0.0F);
      }

      if (recordEruption) {
         s.waitFor(id + "_falling_ice", GAME, 0.0F, 5.0F, mc -> {
            if (this.spell == null) {
               return true;
            } else {
               this.recordFrame(s, mc, lastFrame);
               return mc.level.getGameTime() >= this.started + IMPACT + 14L;
            }
         });
      }

      s.action(id + "_read_server", GAME, 0.3F, (mc, log) -> this.after = HageQa.onServer(mc, p -> this.count()));
      s.waitFor(id + "_sync_hud", GAME, 0.1F, 5.0F, mc -> QuestUiQa.trackerShown() && QuestUiQa.trackerCounterLines().contains(objective.counter(this.after)));
      s.action(id + "_receipt", GAME, 0.05F, (mc, log) -> {
         String hud = String.join(" | ", QuestUiQa.trackerCounterLines());
         Map<String, Object> data = HageQa.onServer(mc, p -> this.report(id, objective, shot, delta, hud));
         data.put("boundKeyPressTicks", List.copyOf(keyPresses));
         this.results.add(data);
         Files.writeString(log.output().resolve("fang-drill.json"), new GsonBuilder().setPrettyPrinting().create().toJson(this.results));
         HageQa.result(log, id, Boolean.TRUE.equals(data.get("pass")), data.toString());
      });
   }

   private static CloverHeathEventPayload castEvent(int caster, long tick) {
      return ClientHeathEffects.events(caster, tick)
         .stream()
         .filter(e -> "heath_heavenly_ice_fang".equals(e.move()) && e.event().equals("cast"))
         .findFirst()
         .orElse(null);
   }

   private void recordFrame(ClientAudit.Script script, Minecraft mc, long[] last) {
      long age = mc.level.getGameTime() - this.started;
      if (age >= 0L && age <= IMPACT + 16 && age - last[0] >= 4L) {
         last[0] = age;
         String filename = String.format(Locale.ROOT, "fang-motion-t%02d.png", age);
         Screenshot.grab(script.output().toFile(), filename, mc.gameRenderer.mainRenderTarget(), 1, message -> script.log("Fang framebuffer " + filename));
      }
   }

   private void sample() {
      if (this.face != null && !this.face.isRemoved()) {
         long now = this.player.level().getGameTime();
         long age = this.face.sinceHit();
         if (CloverHeathKit.cooldownLeft(this.player, "heath_heavenly_ice_fang", 0.0F) > 0.0F) {
            this.cooldownSeen = true;
         }

         this.frames.put(now, new HeathFangDrillScenario.Frame(now, this.face.getBoundingBox(), age < 0L ? -1L : now - age, this.count()));
      }
   }

   private int count() {
      return DrillRules.total(QuestService.state(this.player).drillHits.getOrDefault(this.lesson.drill, Map.of()));
   }

   private Map<String, Object> report(String id, HeathFangDrillScenario.Lesson objective, HeathFangDrillScenario.Aim shot, int delta, String hud) {
      long impact = this.started + IMPACT;
      HeathFangDrillScenario.Frame launch = this.frames.get(this.started);
      HeathFangDrillScenario.Frame impactFrame = this.frames.get(impact);
      HeathFangDrillScenario.Frame pre = this.frames.get(impact - 1L);
      HeathFangDrillScenario.Frame post = this.frames.get(impact + 1L);
      LinkedHashMap<String, Object> result = new LinkedHashMap<>();
      result.put("case", id);
      result.put("objective", objective.drill);
      result.put("entity", this.face.getId());
      result.put("spot", this.face.spot());
      result.put("cast", this.started);
      result.put("impact", impact);
      result.put("hudBefore", this.hudBefore);
      result.put("hudAfter", hud);
      result.put("countBefore", this.before);
      result.put("countAfter", this.after);
      if (this.spell == null) {
         result.put("error", "This page input produced no new server-confirmed Fang cast");
         result.put("pass", false);
         return result;
      } else if (launch != null && impactFrame != null && pre != null && post != null) {
         double ground = CloverCastService.ground(this.player.level(), this.spell.pos().add(0.0, 0.01, 0.0));
         Vec3 aim = CloverHeathGeometry.local(this.spell.origin(), this.spell.yaw(), this.spell.pos());
         Vec3 localAim = new Vec3(aim.x, this.spell.pos().y - ground, aim.z);
         AABB box = impactFrame.box;
         HeathFangDrillScenario.Paint atCast = this.samplePaint(launch.box, objective, localAim, ground, false);
         HeathFangDrillScenario.Paint atImpact = this.samplePaint(box, objective, localAim, ground, shot != HeathFangDrillScenario.Aim.HIT);
         double netTravel = launch.box.getCenter().distanceTo(box.getCenter());
         boolean startedOnFace = launch.box.inflate(0.1).contains(this.spell.pos()) && atCast.inside > 0;
         long receipt = this.frames
            .values()
            .stream()
            .filter(f -> f.hitTick >= this.started)
            .mapToLong(HeathFangDrillScenario.Frame::hitTick)
            .distinct()
            .findFirst()
            .orElse(-1L);
         boolean creditEarly = this.frames.values().stream().anyMatch(f -> f.tick < impact && f.count != this.before);
         double travel = 0.0;

         for (long t = this.started + 1L; t <= impact; t++) {
            if (this.frames.containsKey(t - 1L) && this.frames.containsKey(t)) {
               travel += this.frames.get(t - 1L).box.getCenter().distanceTo(this.frames.get(t).box.getCenter());
            }
         }

         double distance = this.spell.pos().subtract(box.getCenter()).horizontalDistance();
         result.put("origin", xyz(this.spell.origin()));
         result.put("aim", xyz(this.spell.pos()));
         result.put("yaw", this.spell.yaw());
         result.put("ground", ground);
         result.put("faceAtCast", xyz(launch.box.getCenter()));
         result.put("faceAtImpact", xyz(box.getCenter()));
         result.put("faceDeltaLastTick", xyz(box.getCenter().subtract(pre.box.getCenter())));
         result.put("faceTravel", travel);
         result.put("aimToFaceHorizontal", distance);
         result.put("paintedSamplesInsideAtCast", atCast.inside);
         result.put("aimOnInitialFace", startedOnFace);
         result.put("faceNetTravel", netTravel);
         result.put("paintedSamplesInside", atImpact.inside);
         result.put("paintedSamplesTested", atImpact.tested);
         if (Double.isFinite(atImpact.clearance)) {
            result.put("sampledPaintedFaceClearance", atImpact.clearance);
         }

         result.put("contactTick", receipt);
         result.put("creditedEarly", creditEarly);
         result.put("countAtImpact", impactFrame.count);
         result.put("countOneTickLater", post.count);

         boolean correctContact = switch (shot) {
            case HIT -> atImpact.inside > 0 && receipt == impact;
            case GROUND_MISS -> atImpact.inside == 0 && receipt < 0L && atImpact.clearance > 0.0 && atImpact.clearance <= 0.65;
            case SWING_ESCAPE -> startedOnFace && netTravel > 0.8 && atImpact.inside == 0 && receipt < 0L;
         };
         result.put(
            "pass",
            (objective == HeathFangDrillScenario.Lesson.FIXED || travel > 0.5)
               && correctContact
               && !creditEarly
               && this.after - this.before == delta
               && this.hudBefore.contains(objective.counter(this.before))
               && hud.contains(objective.counter(this.after))
         );
         return result;
      } else {
         result.put("error", "Missing authoritative contact frames");
         result.put("pass", false);
         return result;
      }
   }

   private HeathFangDrillScenario.Paint samplePaint(AABB box, HeathFangDrillScenario.Lesson objective, Vec3 localAim, double ground, boolean measureGap) {
      int covered = 0;
      int tested = 0;
      double clearance = Double.POSITIVE_INFINITY;

      for (int y = -8; y <= 8; y++) {
         for (int z = -8; z <= 8; z++) {
            if (objective == HeathFangDrillScenario.Lesson.FIXED || y * y + z * z <= 64) {
               Vec3 point = new Vec3(box.minX, box.getCenter().y + y / 16.0, box.getCenter().z + z / 16.0);
               Vec3 local = CloverHeathGeometry.local(this.spell.origin(), this.spell.yaw(), point);
               tested++;
               Vec3 localPoint = new Vec3(local.x, point.y - ground, local.z);
               if (CloverHeathGeometry.fang(localAim, localPoint, 0.0, 0.0)) {
                  covered++;
                  clearance = 0.0;
               } else if (measureGap && CloverHeathGeometry.fang(localAim, localPoint, 0.0, 0.65)) {
                  double low = 0.0;
                  double high = 0.65;

                  for (int search = 0; search < 12; search++) {
                     double middle = (low + high) / 2.0;
                     if (CloverHeathGeometry.fang(localAim, localPoint, 0.0, middle)) {
                        high = middle;
                     } else {
                        low = middle;
                     }
                  }

                  clearance = Math.min(clearance, high);
               }
            }
         }
      }

      return new HeathFangDrillScenario.Paint(covered, tested, clearance);
   }

   private static List<Double> xyz(Vec3 v) {
      return List.of(v.x, v.y, v.z);
   }

   private static DrillProp.Kind kind(HeathFangDrillScenario.Lesson lesson) {
      return lesson == HeathFangDrillScenario.Lesson.FIXED ? DrillProp.Kind.TARGET : DrillProp.Kind.SWING;
   }

   private static int spot(HeathFangDrillScenario.Lesson lesson) {
      return lesson == HeathFangDrillScenario.Lesson.FIXED ? 2 : 0;
   }

   private static DrillProp localFace(Minecraft mc, HeathFangDrillScenario.Lesson lesson) {
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e instanceof DrillProp prop && prop.kind() == kind(lesson) && prop.spot() == spot(lesson)) {
            return prop;
         }
      }

      return null;
   }

   private static enum Aim {
      HIT,
      GROUND_MISS,
      SWING_ESCAPE;
   }

   private record Frame(long tick, AABB box, long hitTick, int count) {
   }

   private static enum Lesson {
      MOVING("prelude/may_mark", "moving_target", "Distinct swinging targets hit ", 1, 3),
      FIXED("prelude/m4", "cast_targets", "Distinct targets hit ", 3, 5),
      REPEAT("prelude/m4", "mana_rest", "Target hits ", 4, 8);

      final String quest;
      final String drill;
      final String line;
      final int steps;
      final int maximum;

      private Lesson(String quest, String drill, String line, int steps, int maximum) {
         this.quest = quest;
         this.drill = drill;
         this.line = line;
         this.steps = steps;
         this.maximum = maximum;
      }

      String counter(int n) {
         return this.line + n + "/" + this.maximum;
      }
   }

   private record Paint(int inside, int tested, double clearance) {
   }

   private record Saved(
      ServerLevel level,
      Vec3 position,
      float yaw,
      float pitch,
      GameType mode,
      ItemStack hand,
      ItemStack offhand,
      CloverPlayerGrimoire book,
      UnlockMarks unlocks,
      MovePicks picks,
      PlayerStats stats,
      PlayerMana mana,
      QuestSave quest,
      float health
   ) {
   }
}
