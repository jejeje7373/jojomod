package dev.ftb.mods.ftbchunks.api;

import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import java.util.UUID;

public interface ClaimedChunkManager {
    boolean getBypassProtection(UUID uuid);
    ClaimedChunk getChunk(ChunkDimPos pos);
}
