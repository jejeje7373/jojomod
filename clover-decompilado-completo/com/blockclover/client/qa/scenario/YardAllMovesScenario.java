package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.aim.SpellClip;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.CloverSekkeCombat;
import com.blockclover.combat.Combat;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.magic.MovePicks;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverLuckEventPayload;
import com.blockclover.network.CloverMarsEventPayload;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.Drills;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerMana;
import com.blockclover.stats.PlayerStats;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class YardAllMovesScenario implements ClientQaScenario {
   private static final String QUEST = "prelude/m4";
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Map<DrillProp.Kind, String> DRILLS = Map.of(
      DrillProp.Kind.DUMMY, "dummies", DrillProp.Kind.TARGET, "cast_targets", DrillProp.Kind.SWING, "moving_target"
   );
   private static final double[] DISTANCES = new double[]{6.5, 3.0};
   private final String book;
   private final String kind;
   private final int onlySpot;
   private final double[] distances;
   private static final double GUIDE = -1.0;
   private static final Map<DrillProp.Kind, Integer> SPOTS = Map.of(DrillProp.Kind.DUMMY, 4, DrillProp.Kind.TARGET, 5, DrillProp.Kind.SWING, 1);
   private UUID playerId;
   private QuestSave originalStory;
   private CloverPlayerGrimoire books;
   private UnlockMarks marks;
   private MovePicks picks;
   private PlayerStats stats;
   private PlayerMana mana;
   private ItemStack hand;
   private ItemStack offhand;
   private CameraType camera;
   private boolean battle;
   private GameType mode;
   private ServerLevel homeLevel;
   private Vec3 home;
   private float yaw;
   private float pitch;
   private float health;
   private String equippedBook;
   private volatile YardAllMovesScenario.Obs active;
   private final Map<DrillProp.Kind, String> fixtures = new EnumMap<>(DrillProp.Kind.class);
   private final List<Map<String, Object>> results = new ArrayList<>();

   @Override
   public String description() {
      return "Every grimoire page cast at each yard practice prop kind (dummy, board, swinging plate)";
   }

   public YardAllMovesScenario() {
      this("");
   }

   public YardAllMovesScenario(String selector) {
      String[] parts = selector.split("__", 4);
      this.book = parts[0].equals("all") ? "" : parts[0];
      this.kind = parts.length > 1 ? parts[1] : "";
      this.onlySpot = parts.length > 3 ? Integer.parseInt(parts[3]) : -1;
      this.distances = parts.length < 3 ? DISTANCES : new double[]{parts[2].equals("guide") ? -1.0 : Double.parseDouble(parts[2])};
   }

   @Override
   public long timeoutSeconds() {
      return this.book.isEmpty() ? 7200L : 2400L;
   }

   private static int credit(ServerPlayer p, String drill) {
      return QuestService.state(p).drillHits.getOrDefault(drill, Map.of()).values().stream().mapToInt(Integer::intValue).sum();
   }

   private static int step(ServerPlayer p) {
      QuestState.Progress quest = QuestService.state(p).quests.get("prelude/m4");
      return quest == null ? -1 : quest.step;
   }

   private static boolean busy(ServerPlayer p) {
      return CloverHeathCombat.busy(p)
         || CloverLotusCombat.busy(p)
         || CloverLuckCombat.busy(p)
         || CloverMarsCombat.busy(p)
         || CloverRevchiCombat.busy(p)
         || CloverSekkeCombat.busy(p);
   }

   private static DrillProp serverProp(ServerPlayer p, DrillProp.Kind kind, int spot) {
      return Drills.props(p, kind).stream().filter(prop -> prop.spot() == spot).findFirst().orElse(null);
   }

   private static DrillProp clientProp(Minecraft mc, DrillProp.Kind kind) {
      return clientProp(mc, kind, 0);
   }

   private static DrillProp clientProp(Minecraft mc, DrillProp.Kind kind, int spot) {
      for (Entity entity : mc.level.entitiesForRendering()) {
         if (entity instanceof DrillProp prop && prop.kind() == kind && prop.spot() == spot) {
            return prop;
         }
      }

      return null;
   }

   private static void aim(Minecraft mc, YardAllMovesScenario.Row row, int lead) {
      DrillProp prop = clientProp(mc, row.kind(), row.spot());
      if (prop != null) {
         if ("heath_heavenly_ice_fang".equals(row.move().id())) {
            lead = 0;
         }

         Vec3 point = row.kind() == DrillProp.Kind.DUMMY ? prop.getBoundingBox().getCenter() : prop.hittableFace(mc.level.getGameTime() + lead);
         ShoulderAimScenario.aimAt(mc, point, new int[1]);
      }
   }

   private static Vec3 stand(ServerPlayer p, DrillProp prop, double distance) {
      if (distance == -1.0) {
         Vec3 guide = Drills.guide(p, DRILLS.get(prop.kind()));
         if (guide == null) {
            throw new IllegalStateException("No guide stand for " + DRILLS.get(prop.kind()));
         } else {
            return guide;
         }
      } else if (prop.kind() != DrillProp.Kind.DUMMY) {
         Vec3 face = prop.hittableFace(p.level().getGameTime());
         return new Vec3(face.x - distance, SiteGround.anchor("yard", "cast_stand").y, face.z);
      } else {
         Vec3 centre = prop.getBoundingBox().getCenter();
         Vec3 first = null;

         for (double d = distance; d >= 2.499999; d -= 0.5) {
            for (int i = 0; i < 16; i++) {
               float turn = (i % 2 == 0 ? 1 : -1) * 22.5F * ((i + 1) / 2);
               Vec3 at = prop.position().add(Vec3.directionFromRotation(0.0F, prop.getYRot() + turn).scale(d));
               if (first == null) {
                  first = at;
               }

               if (clear(p, prop, at, centre)) {
                  return at;
               }
            }
         }

         return first;
      }
   }

   private static boolean clear(ServerPlayer p, DrillProp prop, Vec3 at, Vec3 centre) {
      ServerLevel level = p.level();
      BlockPos feet = BlockPos.containing(at);
      if (level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
         && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
         && !level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty()) {
         Vec3 eye = at.add(0.0, p.getEyeHeight(), 0.0);
         AABB own = prop.getBoundingBox().inflate(0.1);
         BlockHitResult sight = level.clip(new ClipContext(eye, centre, Block.COLLIDER, Fluid.NONE, p));
         if (sight.getType() != Type.MISS && !own.contains(sight.getLocation())) {
            return false;
         } else {
            BlockHitResult chest = SpellClip.clip(level, at.add(0.0, 1.0, 0.0), centre, p);
            return chest.getType() != Type.MISS && !own.contains(chest.getLocation())
               ? false
               : level.getEntitiesOfClass(DrillProp.class, new AABB(eye, centre).inflate(1.0), other -> other != prop)
                  .stream()
                  .noneMatch(other -> other.getBoundingBox().inflate(0.3).clip(eye, centre).isPresent());
         }
      } else {
         return false;
      }
   }

   private void sample(Post event) {
      YardAllMovesScenario.Obs obs = this.active;
      if (obs != null) {
         ServerPlayer p = event.getServer().getPlayerList().getPlayer(this.playerId);
         if (p != null) {
            long now = p.level().getGameTime();
            obs.lowMana = Math.min(obs.lowMana, CloverMana.current(p));
            CloverCastService.Running cast = CloverCastService.casting(p);
            if (obs.serverCast == null && cast != null && cast.startTick() >= obs.input) {
               obs.serverCast = cast.moveId();
            }

            obs.kitBusy = obs.kitBusy | busy(p);
            long age = obs.prop.sinceHit();
            if (obs.firstHit < 0L && age >= 0L && now - age >= obs.input) {
               obs.firstHit = now - age;
            }
         }
      }
   }

   @Override
   public void build(ClientAudit.Script s) {
      List<YardAllMovesScenario.Row> rows = new ArrayList<>();

      for (DrillProp.Kind kind : List.of(DrillProp.Kind.DUMMY, DrillProp.Kind.TARGET, DrillProp.Kind.SWING)) {
         if (this.kind.isEmpty() || this.kind.equalsIgnoreCase(kind.name())) {
            for (CloverGrimoires.Book book : CloverGrimoires.books()) {
               if (this.book.isEmpty() || this.book.equals(book.id())) {
                  for (int spot = 0; spot < SPOTS.get(kind); spot++) {
                     if (this.onlySpot < 0 || spot == this.onlySpot) {
                        for (CloverGrimoires.Move move : book.moves()) {
                           rows.add(new YardAllMovesScenario.Row(book, move, kind, spot));
                        }
                     }
                  }
               }
            }
         }
      }

      if (rows.isEmpty()) {
         throw new IllegalArgumentException("No yard_all_moves rows for book '" + this.book + "' kind '" + this.kind + "'");
      } else {
         s.waitFor("living_player", ANY, 0.0F, 40.0F, mc -> {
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
         s.action("enter_training_yard", GAME, 0.0F, (mc, log) -> {
            this.camera = mc.options.getCameraType();
            this.battle = BattleMode.on();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            HageQa.onServer(mc, p -> {
               this.playerId = p.getUUID();
               this.homeLevel = p.level();
               this.home = p.position();
               this.yaw = p.getYRot();
               this.pitch = p.getXRot();
               this.mode = p.gameMode.getGameModeForPlayer();
               this.health = p.getHealth();
               this.hand = p.getMainHandItem().copy();
               this.offhand = p.getOffhandItem().copy();
               this.stats = CloverStats.stats(p);
               this.mana = (PlayerMana)p.getData(CloverAttachments.PLAYER_MANA);
               this.books = CloverPlayerGrimoire.of(p);
               this.picks = (MovePicks)p.getData(CloverAttachments.MOVE_PICKS);
               this.marks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
               this.originalStory = (QuestSave)p.getData(CloverQuests.QUEST_SAVE);
               p.setGameMode(GameType.SURVIVAL);
               p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
               p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
               p.setData(CloverAttachments.BOUND_GRIMOIRES, CloverPlayerGrimoire.NONE);
               CloverStats.setLevel(p, 30);

               for (DrillProp.Kind kindx : List.of(DrillProp.Kind.DUMMY, DrillProp.Kind.TARGET, DrillProp.Kind.SWING)) {
                  QuestQa.load(p, "{}");
                  QuestQa.month(p, "march");
                  QuestQa.start(p, "prelude/m4");

                  for (int i = 0; i < 8 && !Drills.wanted(p).contains(DRILLS.get(kindx)); i++) {
                     QuestQa.step(p, "prelude/m4");
                  }

                  if (!Drills.wanted(p).contains(DRILLS.get(kindx))) {
                     throw new IllegalStateException("Could not stage drill " + DRILLS.get(kindx));
                  }

                  this.fixtures.put(kindx, ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString());
               }

               Vec3 at = SiteGround.anchor("yard", "cast_stand");
               p.teleportTo(HageQa.hage(p), at.x, at.y, at.z, Set.of(), -90.0F, 0.0F, true);
               return null;
            });
            NeoForge.EVENT_BUS.addListener(Post.class, this::sample);
         });
         s.waitFor("yard_props_loaded", ANY, 0.0F, 55.0F, mc -> {
            if (mc.gui.screen() instanceof QuestMonthScreen month) {
               month.onClose();
            }

            return clientProp(mc, DrillProp.Kind.DUMMY) != null && mc.gui.screen() == null;
         });
         DrillProp.Kind[] staged = new DrillProp.Kind[]{null};

         for (YardAllMovesScenario.Row row : rows) {
            if (row.kind() != staged[0]) {
               staged[0] = row.kind();
               DrillProp.Kind kindx = row.kind();
               s.waitFor("props_" + kindx.name().toLowerCase(), ANY, 0.0F, 30.0F, mc -> {
                  if (mc.gui.screen() instanceof QuestMonthScreen month) {
                     month.onClose();
                  }

                  return clientProp(mc, kind) != null && mc.gui.screen() == null;
               });
            }

            this.check(s, row);
         }

         s.action("restore_player", ANY, 0.0F, (mc, log) -> {
            this.active = null;
            mc.options.setCameraType(this.camera);
            if (BattleMode.on() != this.battle) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }

            HageQa.onServer(mc, p -> {
               Combat.forgetKits(p);
               p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
               p.setData(CloverAttachments.MOVE_PICKS, this.picks);
               p.setData(CloverAttachments.UNLOCK_MARKS, this.marks);
               CloverStats.set(p, this.stats);
               p.setData(CloverAttachments.PLAYER_MANA, this.mana);
               p.setItemInHand(InteractionHand.MAIN_HAND, this.hand);
               p.setItemInHand(InteractionHand.OFF_HAND, this.offhand);
               p.setData(CloverQuests.QUEST_SAVE, this.originalStory);
               QuestQa.load(p, null);
               CloverPages.refresh(p);
               p.setGameMode(this.mode);
               p.setHealth(this.health);
               return p.teleportTo(this.homeLevel, this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
            });
         });
         s.done(ANY, 0.1F);
      }
   }

   private void check(ClientAudit.Script s, YardAllMovesScenario.Row row) {
      YardAllMovesScenario.RowState state = new YardAllMovesScenario.RowState();

      for (double distance : this.distances) {
         this.attempt(s, row, distance, state, "");
      }

      if (this.distances.length == 1) {
         this.attempt(s, row, this.distances[0], state, "_again");
      }

      s.action(
         row.id() + "_score",
         ANY,
         0.0F,
         (mc, log) -> {
            Map<String, Object> best = state.attempts
               .stream()
               .filter(a -> Boolean.TRUE.equals(a.get("hit")))
               .findFirst()
               .orElse(state.attempts.isEmpty() ? Map.of() : state.attempts.getLast());
            boolean started = Boolean.TRUE.equals(best.get("castStarted"));
            boolean credited = Boolean.TRUE.equals(best.get("credited"));
            boolean passed = started && state.hit && credited;
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("book", row.book().id());
            data.put("move", row.move().id());
            data.put("kind", row.kind().name());
            data.put("spot", row.spot());
            data.put("status", passed ? "passed" : "failed");
            data.put("cast_started", started);
            data.put("hit", state.hit);
            data.put("credited", credited);
            data.put("distance", best.get("distance"));
            if (!passed) {
               data.put(
                  "reason",
                  best.containsKey("error")
                     ? "input error: " + best.get("error")
                     : (!started ? "refused (no cast, no mana spent)" : (!state.hit ? "cast but no contact" : "contact but no credit"))
               );
            }

            data.put("attempts", state.attempts);
            this.results.add(data);
            this.write(log);
            HageQa.result(
               log,
               row.id(),
               passed,
               data.get("book") + " " + data.get("move") + " " + data.get("kind") + " " + row.spot() + (passed ? "" : " " + data.get("reason"))
            );
         }
      );
   }

   private void attempt(ClientAudit.Script s, YardAllMovesScenario.Row row, double distance, YardAllMovesScenario.RowState state, String suffix) {
      String id = row.id() + "_d" + (int)Math.round(distance * 10.0) + suffix;
      CloverGrimoires.Move move = row.move();
      boolean asta = row.book().id().equals("asta");
      String[] error = new String[]{null};
      Vec3[] spot = new Vec3[]{null};
      Map<String, Long> clientStarts = new LinkedHashMap<>();
      int[] warm = new int[]{0};
      int[] ticks = new int[]{0};
      s.waitFor(
         id + "_recovered",
         ANY,
         0.0F,
         30.0F,
         mc -> {
            if (state.hit) {
               return true;
            } else {
               if (mc.gui.screen() instanceof QuestMonthScreen month) {
                  month.onClose();
               }

               try {
                  return mc.gui.screen() == null
                     && HageQa.onServer(
                        mc, p -> CloverCastService.casting(p) == null && !busy(p) && CloverCastService.readyAt(p.getUUID()) <= p.level().getGameTime()
                     );
               } catch (Exception var4) {
                  throw new IllegalStateException(var4);
               }
            }
         }
      );
      s.action(id + "_reset", GAME, 0.0F, (mc, log) -> {
         if (!state.hit) {
            spot[0] = HageQa.onServer(mc, p -> {
               QuestQa.load(p, this.fixtures.get(row.kind()));
               Combat.forgetKits(p);
               if (!row.book().id().equals(this.equippedBook)) {
                  this.equippedBook = row.book().id();
                  p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                  if (this.equippedBook.equals("hage_three_leaf")) {
                     p.setData(CloverAttachments.BOUND_GRIMOIRES, CloverPlayerGrimoire.NONE);
                     p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(row.book()));
                  } else {
                     CloverPlayerGrimoire.bind(p, row.book());
                  }

                  CloverPages.qaOpenAll(p);
               }

               DrillProp prop = serverProp(p, row.kind(), row.spot());
               if (prop == null) {
                  return null;
               } else {
                  Vec3 at = stand(p, prop, distance);
                  Vec3 to = prop.position().subtract(at);
                  p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), (float)Math.toDegrees(Math.atan2(-to.x, to.z)), 0.0F, true);
                  p.setDeltaMovement(Vec3.ZERO);
                  p.setHealth(p.getMaxHealth());
                  CloverMana.fill(p);

                  for (CloverGrimoires.Move page : row.book().moves()) {
                     p.getCooldowns().removeCooldown(BlockClover.id(page.id()));
                  }

                  CloverItems.GRIMOIRE_COOLDOWN.ifPresent(group -> p.getCooldowns().removeCooldown(group));
                  return at;
               }
            });
            if (spot[0] == null) {
               error[0] = "missing " + row.kind() + " prop " + row.spot();
            }
         }
      });
      int[] waited = new int[]{0};
      s.waitFor(id + "_ready", ANY, 0.0F, 12.0F, mc -> {
         if (!state.hit && error[0] == null) {
            if (mc.gui.screen() instanceof QuestMonthScreen month) {
               month.onClose();
            }

            boolean nudge = ++waited[0] % 10 == 0;
            if (UnlockMoment.active()) {
               if (nudge) {
                  try {
                     ClientAudit.Script.tapKey(mc, 257);
                  } catch (ReflectiveOperationException var9x) {
                     throw new IllegalStateException(var9x);
                  }
               }

               return false;
            } else if (mc.gui.screen() != null) {
               return false;
            } else if (!BattleMode.on()) {
               if (nudge) {
                  KeyMapping.click(BattleMode.KEY.getKey());
               }

               return false;
            } else {
               CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(mc.player);
               if (book == null || !book.id().equals(row.book().id())) {
                  return false;
               } else if (asta && !CloverUnrealSword.held(mc.player)) {
                  if (waited[0] % 20 == 1) {
                     KeyMapping.click(BattleMode.slotKey(0).getKey());
                  }

                  return false;
               } else {
                  return clientProp(mc, row.kind(), row.spot()) != null && mc.player.position().distanceTo(spot[0]) < 0.7;
               }
            }
         } else {
            return true;
         }
      });
      s.waitFor(id + "_aim", GAME, 0.0F, 10.0F, mc -> {
         if (state.hit) {
            return true;
         } else {
            aim(mc, row, move.impactTick());
            return ++warm[0] >= 12;
         }
      });
      s.action(id + "_input", GAME, 0.0F, (mc, log) -> {
         if (!state.hit && error[0] == null) {
            HageQa.onServer(mc, p -> {
               DrillProp prop = serverProp(p, row.kind(), row.spot());
               this.active = prop == null ? null : new YardAllMovesScenario.Obs(p, prop, DRILLS.get(row.kind()));
               return null;
            });
            if (this.active == null) {
               error[0] = "missing " + row.kind() + " prop " + row.spot() + " at input";
            } else {
               try {
                  HageQa.castPage(mc, move.id());
               } catch (RuntimeException var8x) {
                  error[0] = var8x.toString();
               }
            }
         }
      });
      s.waitFor(id + "_watch", GAME, 0.0F, row.window() / 10.0F + 30.0F, mc -> {
         if (state.hit) {
            return true;
         } else {
            int t = (int)(ticks[0]++);
            aim(mc, row, Math.max(0, move.impactTick() - t));
            YardAllMovesScenario.Obs obs = this.active;
            CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            if (obs != null && cast != null && cast.startTick() >= obs.input) {
               clientStarts.putIfAbsent(cast.moveId(), cast.startTick());
            }

            CloverLuckEventPayload luck = ClientLuckEffects.latest(mc.player.getId(), move.id());
            if (obs != null && luck != null && luck.start() >= obs.input) {
               clientStarts.putIfAbsent(move.id(), luck.start());
            }

            CloverMarsEventPayload mars = ClientMarsEffects.latest(mc.player.getId(), move.id());
            if (obs != null && mars != null && mars.start() >= obs.input) {
               clientStarts.putIfAbsent(move.id(), mars.start());
            }

            return error[0] != null || t >= row.window();
         }
      });
      s.action(id + "_collect", ANY, 0.0F, (mc, log) -> {
         if (!state.hit) {
            Map<String, Object> data = HageQa.onServer(mc, p -> {
               YardAllMovesScenario.Obs obs = this.active;
               this.active = null;
               Map<String, Object> out = new LinkedHashMap<>();
               out.put("distance", distance);
               if (obs == null) {
                  out.put("error", "no observation");
                  return out;
               } else {
                  boolean manaSpent = obs.lowMana < obs.mana - 2.0;
                  out.put("castStarted", obs.serverCast != null || !clientStarts.isEmpty() || obs.kitBusy || manaSpent);
                  out.put("hit", obs.firstHit >= 0L);
                  out.put("credited", credit(p, DRILLS.get(row.kind())) > obs.credit || step(p) != obs.step);
                  out.put("serverCast", obs.serverCast);
                  out.put("clientCasts", clientStarts);
                  out.put("kitBusy", obs.kitBusy);
                  out.put("manaSpent", obs.mana - obs.lowMana);
                  out.put("inputTick", obs.input);
                  List<Integer> struck = new ArrayList<>();

                  for (DrillProp other : Drills.props(p, obs.prop.kind())) {
                     long since = other.sinceHit();
                     if (since >= 0L && p.level().getGameTime() - since >= obs.input) {
                        struck.add(other.spot());
                     }
                  }

                  out.put("struckSpots", struck);
                  Vec3 aimPoint = CloverAimServer.aimPoint(p);
                  out.put("aimPoint", aimPoint == null ? null : List.of(aimPoint.x, aimPoint.y, aimPoint.z));
                  Vec3 goal = CloverCastService.aim(p, p.level(), row.move().id());
                  out.put("shotGoal", List.of(goal.x, goal.y, goal.z));
                  Vec3 centre = obs.prop.getBoundingBox().getCenter();
                  out.put("propCentre", List.of(centre.x, centre.y, centre.z));
                  out.put("hitAfterTicks", obs.firstHit < 0L ? null : obs.firstHit - obs.input);
                  if (spot[0] != null) {
                     out.put("standAt", List.of(spot[0].x, spot[0].y, spot[0].z));
                  }

                  return out;
               }
            });
            if (error[0] != null) {
               data.put("error", error[0]);
            }

            state.attempts.add(data);
            state.hit = state.hit | Boolean.TRUE.equals(data.get("hit"));
         }
      });
   }

   private void write(ClientAudit.Script log) throws IOException {
      Files.writeString(log.output().resolve("yard-all-moves.json"), new GsonBuilder().serializeNulls().setPrettyPrinting().create().toJson(this.results));
      StringBuilder md = new StringBuilder(
         "# Yard all moves\n\n| book | move | kind | cast | hit | credit | distance | result |\n|---|---|---|---|---|---|---|---|\n"
      );

      for (Map<String, Object> r : this.results) {
         md.append("| ")
            .append(r.get("book"))
            .append(" | ")
            .append(r.get("move"))
            .append(" | ")
            .append(r.get("kind"))
            .append(" ")
            .append(r.get("spot"))
            .append(" | ")
            .append(r.get("cast_started"))
            .append(" | ")
            .append(r.get("hit"))
            .append(" | ")
            .append(r.get("credited"))
            .append(" | ")
            .append(r.get("distance"))
            .append(" | ")
            .append("passed".equals(r.get("status")) ? "pass" : "FAIL: " + r.get("reason"))
            .append(" |\n");
      }

      Files.writeString(log.output().resolve("yard-all-moves.md"), md.toString());
   }

   private static final class Obs {
      final long input;
      final DrillProp prop;
      final double mana;
      final int credit;
      final int step;
      double lowMana;
      long firstHit = -1L;
      String serverCast;
      boolean kitBusy;

      Obs(ServerPlayer p, DrillProp prop, String drill) {
         this.input = p.level().getGameTime();
         this.prop = prop;
         this.mana = this.lowMana = CloverMana.current(p);
         this.credit = YardAllMovesScenario.credit(p, drill);
         this.step = YardAllMovesScenario.step(p);
      }
   }

   private record Row(CloverGrimoires.Book book, CloverGrimoires.Move move, DrillProp.Kind kind, int spot) {
      String id() {
         return this.kind.name().toLowerCase() + this.spot + "_" + this.move.id();
      }

      int window() {
         return Math.max(this.move.endTick(), this.move.lastTick()) + 20;
      }
   }

   private static final class RowState {
      final List<Map<String, Object>> attempts = new ArrayList<>();
      boolean hit;
   }
}
