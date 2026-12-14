package io.github.floatingpointmc.client.nextgen;

import io.github.floatingpointmc.client.nextgen.viaversion.ViaVersionSupport;
import net.minecraft.client.KeyMapping;
import org.jetbrains.annotations.NotNull;

public interface IFloat {
    @NotNull KeyMapping applyKeyMapping(@NotNull KeyMapping keyMapping);

    @NotNull ViaVersionSupport getViaVersionAccessor();
}
