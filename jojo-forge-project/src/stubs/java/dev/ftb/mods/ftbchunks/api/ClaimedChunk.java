package dev.ftb.mods.ftbchunks.api;

import net.minecraft.server.level.ServerPlayer;

public interface ClaimedChunk {
    TeamData getTeamData();
    interface TeamData {
        boolean canPlayerUse(ServerPlayer player, Object property);
    }
}
