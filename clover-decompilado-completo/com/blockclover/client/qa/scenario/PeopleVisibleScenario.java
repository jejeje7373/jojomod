package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.npc.NpcLooks;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.joml.Vector3fc;

public final class PeopleVisibleScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final int ROW = 6;
   private static final int SETTLE = 14;
   private static final double CHANGED = 0.4;
   private static final double CHANGED_OPEN = 0.85;
   private static final List<Vec3> HAGE = List.of(
      new Vec3(82.5, 75.0, 40.5),
      new Vec3(81.5, 73.0, 66.0),
      new Vec3(60.5, 73.0, 33.0),
      new Vec3(104.0, 73.0, 64.0),
      new Vec3(121.0, 73.0, 52.0),
      new Vec3(1.0, 73.0, 6.0),
      new Vec3(26.0, 74.0, -11.0)
   );
   private static final Set<String> MUST_MEET = Set.of("asta", "nash", "recca", "aruru");
   private final Set<String> met = new HashSet<>();
   private final PeopleVisibleScenario.Shots shots = new PeopleVisibleScenario.Shots();
   private ClientAudit.Script script;
   private int savedFov;
   private int failuresBefore;
   private CloverPerson subject;
   private int wait;

   @Override
   public String description() {
      return "Every person look, every outfit and the quests' people in Hage draw a body (shot with and without it)";
   }

   @Override
   public long timeoutSeconds() {
      return 1500L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.script = s;
      s.command("stage", ANY, 0.4F, "execute in minecraft:overworld run tp @a 16.5 -59 16.5 0 0");

      for (String command : List.of(
         "gamemode creative @a",
         "clear @a",
         "time set noon",
         "weather clear",
         "gamerule spawn_mobs false",
         "gamerule advance_time false",
         "kill @e[type=minecraft:slime]",
         "execute as @p at @s positioned over motion_blocking_no_leaves run tp @s ~ ~ ~ 0 8"
      )) {
         s.command("prepare", ANY, 0.8F, command);
      }

      s.action("view", ANY, 2.0F, (mc, x) -> {
         this.savedFov = (Integer)mc.options.fov().get();
         this.failuresBefore = CharacterRenderer.stats().failures();
         mc.options.fov().set(50);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         hideHud(mc, true);
         server(mc, PeopleVisibleScenario::clear);
      });
      List<String> ids = new ArrayList<>(NpcLooks.npcIds());
      AppearanceCatalog.get().portraits().keySet().stream().sorted().filter(id -> !ids.contains(id)).forEach(ids::add);

      for (int from = 0; from < ids.size(); from += 6) {
         List<String> row = ids.subList(from, Math.min(ids.size(), from + 6));
         s.action("spawn_row" + from / 6, ANY, 0.3F, (mc, x) -> server(mc, player -> {
            clear(player);

            for (int ix = 0; ix < row.size(); ix++) {
               CloverNpcs.spawnPerson(player.level(), row.get(ix), new Vec3(16.5 + (row.size() - 1) * 0.75 - ix * 1.5, player.getY(), 22.5), 180.0F, true);
            }

            return null;
         }));
         s.waitFor(
            "drawn_row" + from / 6,
            ANY,
            0.5F,
            25.0F,
            mc -> people(mc, 40.0).size() == row.size() && people(mc, 40.0).stream().allMatch(PeopleVisibleScenario::drawn)
         );
         s.waitFor("row" + from / 6, ANY, 0.0F, 30.0F, mc -> this.shots.tick(mc, "row_" + row.getFirst(), () -> people(mc, 40.0), PeopleVisibleScenario::name));
      }

      s.action("break_look", ANY, 0.3F, (mc, x) -> {
         breakLook(NpcLooks.get("nash").appearance(), true);
         server(mc, player -> {
            clear(player);
            return CloverNpcs.spawnPerson(player.level(), "nash", new Vec3(16.5, player.getY(), 22.5), 180.0F, true);
         });
      });
      s.waitFor("placeholder_drawn", ANY, 3.5F, 10.0F, mc -> people(mc, 40.0).size() == 1 && people(mc, 40.0).stream().allMatch(PeopleVisibleScenario::drawn));
      s.waitFor("placeholder", ANY, 0.0F, 30.0F, mc -> this.shots.tick(mc, "placeholder", () -> people(mc, 40.0), person -> "placeholder"));
      s.action("mend_look", ANY, 0.2F, (mc, x) -> {
         breakLook(NpcLooks.get("nash").appearance(), false);
         server(mc, PeopleVisibleScenario::clear);
         mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
      });

      for (String outfit : AppearanceCatalog.get().field("outfit").optionIds()) {
         s.command("wear_" + outfit, ANY, 0.2F, "clover appearance set outfit " + outfit + " @p");
         s.waitFor("worn_" + outfit, ANY, 0.1F, 20.0F, mc -> {
            CloverAppearance look = ClientAppearances.effective(mc.player.getUUID());
            return outfit.equals(look.choices().get("outfit")) && CharacterRenderer.isReady(look);
         });
         s.waitFor("outfit_" + outfit, ANY, 0.2F, 30.0F, mc -> this.shots.tick(mc, "outfit_" + outfit, () -> List.of(mc.player), e -> outfit));
      }

      s.command("wear_first_person", ANY, 0.2F, "clover appearance set outfit hage_field_russet @p");
      s.action("first_person", ANY, 0.4F, (mc, x) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         hideHud(mc, false);
      });
      s.capture("first_person_arm", ANY, 1.6F);
      s.command("look_back", ANY, 1.8F, "clover appearance reset @p");
      s.action("enter_hage", ANY, 2.0F, (mc, x) -> {
         hideHud(mc, true);
         HageQa.onServer(mc, player -> {
            QuestQa.reset(player);
            return null;
         });
         HageQa.teleport(mc, HAGE.getFirst().x, HAGE.getFirst().y, HAGE.getFirst().z, 0.0F, 0.0F, GameType.SURVIVAL);
      });
      s.command("hage_noon", ANY, 0.5F, "execute in blockclover:hage run time set 6000");
      s.waitFor("story_begins", ANY, 0.0F, 90.0F, mc -> server(mc, player -> QuestService.state(player) != null && QuestService.state(player).started));

      for (int i = 0; i < HAGE.size(); i++) {
         Vec3 at = HAGE.get(i);
         s.action("to_place" + i, ANY, 0.3F, (mc, x) -> {
            this.wait = 0;
            HageQa.teleport(mc, at.x, at.y + 1.0, at.z, 0.0F, 0.0F, GameType.SPECTATOR);
         });
         s.waitFor("settled" + i, ANY, 0.5F, 90.0F, HageQa.settled(at.x, at.z, 3));
         s.waitFor("place" + i, ANY, 3.0F, 200.0F, this::meetEveryone);
      }

      s.check("met_hage_people", ANY, 0.2F, mc -> {
         s.log("met in Hage: " + this.met);
         return this.met.containsAll(MUST_MEET);
      });
      s.check("no_render_failures", ANY, 0.3F, mc -> CharacterRenderer.stats().failures() == this.failuresBefore);
      s.action("restore", ANY, 0.4F, (mc, x) -> {
         mc.options.fov().set(this.savedFov);
         hideHud(mc, false);
         server(mc, player -> {
            player.setGameMode(GameType.CREATIVE);
            return player.teleportTo(player.level().getServer().overworld(), 0.5, -60.0, 0.5, Set.of(), 0.0F, 0.0F, true);
         });
      });
      s.done(ANY, 2.0F);
   }

   private boolean meetEveryone(Minecraft mc) {
      if (mc.gui.screen() != null) {
         mc.gui.setScreen(null);
      }

      if (this.subject == null) {
         this.subject = people(mc, 16.0).stream().filter(p -> !p.isInvisible() && !this.met.contains(p.npcId())).findFirst().orElse(null);
         Vec3 eye = this.subject == null ? null : viewpoint(mc, this.subject);
         if (eye == null) {
            if (this.subject != null) {
               this.script.log("no clear view of " + this.subject.npcId());
               this.met.add(this.subject.npcId() + " (not seen)");
               this.subject = null;
            }

            return ++this.wait > 60;
         } else {
            Vec3 to = middle(this.subject).subtract(eye);
            float yaw = (float)Math.toDegrees(Math.atan2(-to.x, to.z));
            float pitch = (float)(-Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())));
            server(mc, player -> player.teleportTo(player.level(), eye.x, eye.y - player.getEyeHeight(), eye.z, Set.of(), yaw, pitch, true));
            this.wait = 0;
            return false;
         }
      } else {
         CloverPerson person = this.subject;
         if (++this.wait >= 30 && this.shots.tick(mc, "hage_" + person.npcId(), () -> List.of(person), PeopleVisibleScenario::name)) {
            this.met.add(person.npcId());
            this.subject = null;
            this.wait = 0;
            return false;
         } else {
            return false;
         }
      }
   }

   private static Vec3 viewpoint(Minecraft mc, Entity person) {
      for (int turn = 0; turn < 16; turn++) {
         double angle = Math.toRadians(person.getYRot() + (turn % 2 == 0 ? 1 : -1) * (turn + 1) / 2 * 22.5);
         Vec3 eye = middle(person).add(-Math.sin(angle) * 2.5, 0.5, Math.cos(angle) * 2.5);
         HitResult hit = mc.level.clip(new ClipContext(eye, middle(person), Block.VISUAL, Fluid.NONE, person));
         if (hit.getType() == Type.MISS && mc.level.getBlockState(BlockPos.containing(eye)).isAir()) {
            return eye;
         }
      }

      return null;
   }

   private static Vec3 middle(Entity entity) {
      return entity.getBoundingBox().getCenter();
   }

   private static int[] box(Minecraft mc, Entity entity) {
      Camera camera = mc.gameRenderer.mainCamera();
      int w = mc.getWindow().getWidth();
      int h = mc.getWindow().getHeight();
      double focal = h / 2.0 / Math.tan(Math.toRadians(camera.getFov()) / 2.0);
      Vec3 to = middle(entity).subtract(camera.position());
      double depth = dot(to, camera.forwardVector());
      double x = w / 2.0 - dot(to, camera.leftVector()) / depth * focal;
      double y = h / 2.0 - dot(to, camera.upVector()) / depth * focal;
      double half = entity.getBbHeight() * focal / depth;
      return new int[]{(int)(x - half * 0.1), (int)(y - half * 0.3), (int)(x + half * 0.1), (int)(y + half * 0.3)};
   }

   private static double dot(Vec3 a, Vector3fc b) {
      return a.x * b.x() + a.y * b.y() + a.z * b.z();
   }

   private static int difference(int a, int b) {
      return Math.max(Math.abs((a >> 16 & 0xFF) - (b >> 16 & 0xFF)), Math.max(Math.abs((a >> 8 & 0xFF) - (b >> 8 & 0xFF)), Math.abs((a & 0xFF) - (b & 0xFF))));
   }

   private static boolean drawn(CloverPerson person) {
      return CharacterRenderer.drawnTier(person.getId()) >= 0;
   }

   private static String name(Entity person) {
      return ((CloverPerson)person).npcId();
   }

   private static List<CloverPerson> people(Minecraft mc, double radius) {
      return mc.level.getEntitiesOfClass(CloverPerson.class, mc.player.getBoundingBox().inflate(radius));
   }

   private static Object clear(ServerPlayer player) {
      player.level().getEntitiesOfClass(CloverPerson.class, new AABB(-60.0, -80.0, -60.0, 90.0, 320.0, 90.0)).forEach(Entity::discard);
      return null;
   }

   private static void breakLook(CloverAppearance look, boolean broken) throws ReflectiveOperationException {
      Field ready = CharacterRenderer.class.getDeclaredField("READY");
      Field failed = CharacterRenderer.class.getDeclaredField("FAILED");
      ready.setAccessible(true);
      failed.setAccessible(true);
      ((List)ready.get(null)).forEach(layout -> layout.forEach(tier -> tier.remove(look)));
      ((List)failed.get(null)).forEach(layout -> layout.forEach(tier -> {
         if (broken) {
            tier.add(look);
         } else {
            tier.remove(look);
         }
      }));
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static void hideHud(Minecraft mc, boolean hidden) {
      if (mc.gui.hud.isHidden() != hidden) {
         mc.gui.hud.toggle();
      }
   }

   private final class Shots {
      private final Map<String, int[]> boxes;
      private final List<Entity> hidden;
      private final AtomicInteger written;
      private int tick;

      private Shots() {
         Objects.requireNonNull(PeopleVisibleScenario.this);
         super();
         this.boxes = new LinkedHashMap<>();
         this.hidden = new ArrayList<>();
         this.written = new AtomicInteger();
      }

      boolean tick(Minecraft mc, String view, Supplier<List<? extends Entity>> who, Function<Entity, String> name) {
         this.tick++;
         if (this.tick == 14) {
            this.boxes.clear();

            for (Entity entity : who.get()) {
               this.boxes.put(name.apply(entity), PeopleVisibleScenario.box(mc, entity));
               this.hidden.add(entity);
            }

            this.shoot(mc, view + "_with");
         } else if (this.tick > 14 && this.written.get() == 1 && !this.hidden.getFirst().isInvisible()) {
            this.hidden.forEach(entityx -> entityx.setInvisible(true));
            this.tick = 15;
         } else if (this.tick == 29 && this.written.get() == 1) {
            this.shoot(mc, view + "_without");
         } else if (this.written.get() == 2) {
            this.hidden.forEach(entityx -> entityx.setInvisible(false));
            this.hidden.clear();
            this.tick = 0;
            this.written.set(0);
            this.compare(view);
            return true;
         }

         return false;
      }

      private void shoot(Minecraft mc, String name) {
         Screenshot.grab(
            PeopleVisibleScenario.this.script.output().toFile(),
            name + ".png",
            mc.gameRenderer.mainRenderTarget(),
            1,
            message -> this.written.incrementAndGet()
         );
      }

      private void compare(String view) {
         try {
            Path folder = PeopleVisibleScenario.this.script.output().resolve("screenshots");
            BufferedImage with = ImageIO.read(folder.resolve(view + "_with.png").toFile());
            BufferedImage without = ImageIO.read(folder.resolve(view + "_without.png").toFile());
            this.boxes
               .forEach(
                  (name, box) -> {
                     int changed = 0;
                     int all = 0;

                     for (int y = Math.max(0, box[1]); y < Math.min(with.getHeight(), box[3]); y++) {
                        for (int x = Math.max(0, box[0]); x < Math.min(with.getWidth(), box[2]); x++) {
                           all++;
                           changed += PeopleVisibleScenario.difference(with.getRGB(x, y), without.getRGB(x, y)) > 14 ? 1 : 0;
                        }
                     }

                     double share = all == 0 ? 0.0 : (double)changed / all;
                     HageQa.result(
                        PeopleVisibleScenario.this.script,
                        "visible " + view + " " + name,
                        share >= (view.startsWith("hage_") ? 0.4 : 0.85),
                        String.format("%.2f of %d px", share, all)
                     );
                  }
               );
         } catch (Exception var5) {
            PeopleVisibleScenario.this.script.fail(view + " not compared: " + var5);
         }
      }
   }
}
