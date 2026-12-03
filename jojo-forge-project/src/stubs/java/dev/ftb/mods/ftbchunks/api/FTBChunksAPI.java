package dev.ftb.mods.ftbchunks.api;

import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

public class FTBChunksAPI {
    public static API api() { return null; }
    public interface API {
        boolean isManagerLoaded();
        ClaimedChunkManager getManager();
    }
}
