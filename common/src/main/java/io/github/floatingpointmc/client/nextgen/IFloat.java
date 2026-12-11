package io.github.floatingpointmc.client.nextgen;

import net.minecraft.client.KeyMapping;
import org.jetbrains.annotations.NotNull;

public interface IFloat {
    KeyMapping applyKeyMapping(@NotNull KeyMapping keyMapping);
}
