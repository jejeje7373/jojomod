package com.blockclover.skill;

import net.minecraft.server.level.ServerPlayer;

@FunctionalInterface
public interface SkillMoveCaster {
   boolean cast(ServerPlayer var1, SkillBuild var2, int var3);
}
