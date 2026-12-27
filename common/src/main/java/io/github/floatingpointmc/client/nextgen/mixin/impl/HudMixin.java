/*
 * FloatClient-nextgen - A free auxiliary mod for Minecraft Java Edition.
 * Copyright (C) 2026  FloatingPoint-MC
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.github.floatingpointmc.client.nextgen.mixin.impl;

import io.github.floatingpointmc.client.nextgen.event.impl.render.Render2DEvent;
import io.github.floatingpointmc.client.nextgen.module.impl.render.HUD;
import io.github.floatingpointmc.client.nextgen.module.impl.render.hud.Sidebar;
import io.github.vlouboos.standaloneevent.api.StandaloneEventAPI;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Comparator;

@Mixin(Hud.class)
public class HudMixin {
    @Unique private Sidebar floatclient$pendingSidebar;
    @Shadow @Final private static Comparator<PlayerScoreEntry> SCORE_DISPLAY_ORDER;

    @Inject(method = "displayScoreboardSidebar", at = @At("HEAD"), cancellable = true)
    private void floatclient$sidebar(GuiGraphicsExtractor graphics, Objective objective, CallbackInfo ci) {
        floatclient$pendingSidebar = new Sidebar(objective, SCORE_DISPLAY_ORDER);
        ci.cancel();
    }

    @Inject(method = "extractScoreboardSidebar", at = @At("RETURN"))
    private void floatclient$drawHud(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        // Vanilla has resolved the team-specific objective. Measure it once and
        // let both panels share this frame's available height before drawing.
        Sidebar sidebar = floatclient$pendingSidebar;
        floatclient$pendingSidebar = null;
        var event = new Render2DEvent(graphics);
        event.sidebar = sidebar;
        if (sidebar != null) event.sidebarHeight = sidebar.height();
        StandaloneEventAPI.getApi().call(event);
        if (sidebar != null && !event.sidebarHandled) sidebar.draw(graphics, event.topRightBottom);
    }

    @Inject(method = "extractEffects", at = @At("HEAD"), cancellable = true)
    private void floatclient$hideEffects(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (HUD.shouldHideVanillaPotions()) {
            ci.cancel();
        }
    }
}
