package com.blockclover.client.ui.skilltree;

import java.util.Locale;
import java.util.Map;

public final class SkillTreeText {
   public static final String PREFIX = "blockclover.screen.skilltree.";
   private final SkillTreeText.Lang lang;

   public SkillTreeText(SkillTreeText.Lang lang) {
      this.lang = lang;
   }

   public SkillTreeText.Lang lang() {
      return this.lang;
   }

   public String get(String key, Object... args) {
      return this.lang.tr("blockclover.screen.skilltree." + key, args);
   }

   public String raw(String fullKey, Object... args) {
      return this.lang.tr(fullKey, args);
   }

   public boolean has(String fullKey) {
      return this.lang.has(fullKey);
   }

   public static String fill(String template, Object... args) {
      StringBuilder out = new StringBuilder(template.length() + 16);
      int arg = 0;

      for (int i = 0; i < template.length(); i++) {
         char c = template.charAt(i);
         if (c == '%' && i + 1 < template.length()) {
            char next = template.charAt(i + 1);
            if (next == 's') {
               out.append(arg < args.length ? String.valueOf(args[arg++]) : "");
               i++;
               continue;
            }

            if (next == '%') {
               out.append('%');
               i++;
               continue;
            }
         }

         out.append(c);
      }

      return out.toString();
   }

   public static SkillTreeText.Lang mapLang(final Map<String, String> entries) {
      return new SkillTreeText.Lang() {
         @Override
         public String tr(String key, Object... args) {
            String val = entries.get(key);
            if (val == null) {
               throw new IllegalArgumentException("Missing lang key: " + key);
            } else {
               return args.length == 0 ? val.replace("%%", "%") : SkillTreeText.fill(val, args);
            }
         }

         @Override
         public boolean has(String key) {
            return entries.containsKey(key);
         }
      };
   }

   public String title() {
      return this.get("title");
   }

   public String back() {
      return this.get("back");
   }

   public String entry() {
      return this.get("entry");
   }

   public String loading() {
      return this.get("loading");
   }

   public String points() {
      return this.get("points");
   }

   public String point1() {
      return this.get("point1");
   }

   public String cost() {
      return this.get("cost");
   }

   public String costOne() {
      return this.get("cost_one");
   }

   public String level(int lv) {
      return this.get("level", lv);
   }

   public String worn() {
      return this.get("worn");
   }

   public String eraseAll() {
      return this.get("erase_all");
   }

   public String written() {
      return this.get("written");
   }

   public String movement() {
      return this.get("movement");
   }

   public String dodge() {
      return this.get("dodge");
   }

   public String grimoire() {
      return this.get("grimoire");
   }

   public String beforeAfter() {
      return this.get("before_after");
   }

   public String type(String type) {
      return this.get("type." + type);
   }

   public String role(String role) {
      return this.get("role." + (role.equals("newMove") ? "new_move" : role));
   }

   public String roleAlso(String names) {
      return this.get("role.also", names);
   }

   public String roleChooseOne() {
      return this.get("role.choose_one");
   }

   public String keyTarget(String name, String key) {
      return this.get("key_target", name, key);
   }

   public String namedRole(String roleLabel, String names) {
      return this.get("named_role", roleLabel, names);
   }

   public String cardAction(String key) {
      return this.get("card_action." + key);
   }

   public String start(String name) {
      return this.get("start", name);
   }

   public String group(String moveName) {
      return this.get("group", moveName);
   }

   public String count(int owned, int total) {
      return this.get("count", owned, total);
   }

   public String arrow(String before, String after) {
      return this.get("arrow", before, after);
   }

   public String branchYourMove() {
      return this.get("branch.your_move");
   }

   public String branchYourMoveKey(String key) {
      return this.get("branch.your_move_key", key);
   }

   public String branchKeyPrefix(String key) {
      return this.get("branch.key_prefix", key);
   }

   public String branchUpgradeIt(String stem) {
      return this.get("branch.upgrade_it", stem);
   }

   public String branchUnlock(String stem, String move) {
      return this.get("branch.unlock", stem, move);
   }

   public String branchPassivesMove(String move) {
      return this.get("branch.passives_move", move);
   }

   public String branchWithMove(String purpose, String move) {
      return this.get("branch.with_move", purpose, move);
   }

   public String branchLocked() {
      return this.get("branch.locked");
   }

   public String branchKeyLocked(String key) {
      return this.get("branch.key_locked", key);
   }

   public String state(String st) {
      return this.get("state." + st);
   }

   public String onNeeds(String items) {
      return this.get("on.needs", items);
   }

   public String onLevel(int lv) {
      return this.get("on.level", lv);
   }

   public String onPlus() {
      return this.get("on.plus");
   }

   public String onStory() {
      return this.get("on.story");
   }

   public String on(String key) {
      return this.get("on." + key);
   }

   public String sayNeeds(String items) {
      return this.get("say.needs", items);
   }

   public String sayAnd() {
      return this.get("say.and");
   }

   public String sayLevel(int lv) {
      return this.get("say.level", lv);
   }

   public String sayPage(String name) {
      return this.get("say.page", name);
   }

   public String sayStory(String name) {
      return this.get("say.story", name);
   }

   public String sayPoint() {
      return this.get("say.point");
   }

   public String sayFirst(String name) {
      return this.get("say.first", name);
   }

   public String sayThen(String name) {
      return this.get("say.then", name);
   }

   public String sayReady() {
      return this.get("say.ready");
   }

   public String sayEither(String names) {
      return this.get("say.either", names);
   }

   public String cardLearn(String name) {
      return this.get("card.learn", name);
   }

   public String cardReplaces(String name) {
      return this.get("card.replaces", name);
   }

   public String cardThisOr(String names) {
      return this.get("card.this_or", names);
   }

   public String cardOr() {
      return this.get("card.or");
   }

   public String needLevel(int lv) {
      return this.get("need.level", lv);
   }

   public String needYouAre(int lv) {
      return this.get("need.you_are", lv);
   }

   public String needStory(String name) {
      return this.get("need.story", name);
   }

   public String needPage(String name) {
      return this.get("need.page", name);
   }

   public String needPrereq(String name) {
      return this.get("need.prereq", name);
   }

   public String needReplaces(String name) {
      return this.get("need.replaces", name);
   }

   public String need(String kind) {
      return this.get("need." + kind);
   }

   public String barHere(String key) {
      return this.get("bar.here", key);
   }

   public String barFull() {
      return this.get("bar.full");
   }

   public String foot(String k) {
      return this.get("foot." + k);
   }

   public String askTitle() {
      return this.get("ask.title");
   }

   public String askCost() {
      return this.get("ask.cost");
   }

   public String askLeft(int n) {
      return this.get("ask.left", n);
   }

   public String askReplaces(String name) {
      return this.get("ask.replaces", name);
   }

   public String askRefundTitle() {
      return this.get("ask.refund_title");
   }

   public String askRefund(int n) {
      return this.get("ask.refund", n);
   }

   public String askAlsoRefunds(int n) {
      return this.get("ask.also_refunds", n);
   }

   public String askResetTitle() {
      return this.get("ask.reset_title");
   }

   public String askReset() {
      return this.get("ask.reset");
   }

   public String askYes() {
      return this.get("ask.yes");
   }

   public String askNo() {
      return this.get("ask.no");
   }

   public String zoom(int z) {
      return this.get("zoom", z);
   }

   public String error(String code) {
      String key = "blockclover.screen.skilltree.error." + code.toLowerCase(Locale.ROOT);
      return this.lang.has(key) ? this.lang.tr(key) : code;
   }

   public String hint(String k) {
      return this.get("hint." + k);
   }

   public String key(String k) {
      return this.get("keys." + k);
   }

   public String unit(String unit, String shown) {
      String k = unit != null && !unit.isEmpty() ? unit : "plain";
      String full = "blockclover.screen.skilltree.unit." + k;
      return this.lang.has(full) ? this.lang.tr(full, shown) : this.get("unit.plain", shown);
   }

   @FunctionalInterface
   public interface Lang {
      String tr(String var1, Object... var2);

      default boolean has(String key) {
         return true;
      }
   }
}
