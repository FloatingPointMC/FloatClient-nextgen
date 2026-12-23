package io.github.floatingpointmc.client.nextgen.module.impl.misc;

import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.StringDecomposer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

public class Team extends Module {
    private static boolean active;

    public Team() {
        super("team", Category.MISC);
    }

    @Override
    protected void onEnable() {
        active = true;
    }

    @Override
    protected void onDisable() {
        active = false;
    }

    public static boolean isOnSameTeam(Entity entity) {
        Player self = mc.player;
        if (!active || self == null || !(entity instanceof Player other) || self == other) return false;
        if (self.getTeam() != null && other.getTeam() != null) return self.isAlliedTo(other);
        TextColor color = nameColor(self);
        if (color == null) return false;
        TextColor otherColor = nameColor(other);
        return otherColor != null && color.getValue() == otherColor.getValue();
    }

    private static @Nullable TextColor nameColor(Player player) {
        TextColor[] color = new TextColor[1];
        StringDecomposer.iterateFormatted(player.getDisplayName(), Style.EMPTY, (_, style, codePoint) -> {
            if (Character.isWhitespace(codePoint)) return true;
            color[0] = style.getColor();
            return false;
        });
        return color[0];
    }
}
