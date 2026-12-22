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

package io.github.floatingpointmc.client.nextgen.module.impl.render;

import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import io.github.floatingpointmc.client.nextgen.event.impl.client.TickEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PlayerTickedEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PostMotionEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.render.Render2DEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.ModuleRegistry;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.impl.render.hud.ModuleList;
import io.github.floatingpointmc.client.nextgen.module.impl.render.hud.SessionInfo;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.util.player.InteractionUtil;
import io.github.floatingpointmc.client.nextgen.util.player.InventoryUtil;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import io.github.floatingpointmc.client.nextgen.util.world.TimerUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

import java.text.DecimalFormat;

public class HUD extends Module {
    private static final Identifier ICON = Identifier.fromNamespaceAndPath("floatclient_nextgen", "icons/icon_256x256.png");
    private static final DecimalFormat FORMAT = new DecimalFormat("0.00");
    public static final CheckBox CHAT_BACKGROUND = new CheckBox("chatbackground", true);
    private final CheckBox showModuleList = new CheckBox("modulelist", true);
    private final CheckBox noRenderModule = new CheckBox("norendermodule", true, showModuleList::getValue);
    private final CheckBox showSessionInfo = new CheckBox("sessioninfo", false);
    private final ModuleList moduleList = new ModuleList();
    private final SessionInfo sessionInfo = new SessionInfo();
    private final boolean[] blockStates = new boolean[20];
    private double moveSpeed;
    private int totalBlockTicks;

    public HUD() {
        super("hud", Category.RENDER);
        addArguments(showModuleList, noRenderModule, showSessionInfo, CHAT_BACKGROUND);
        ModuleRegistry.enable(this);
    }

    @Override
    protected void onDisable() {
        moduleList.reset();
        sessionInfo.reset();
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (showSessionInfo.getValue()) sessionInfo.update(mc);
        else sessionInfo.reset();
    }

    @EventHandler
    public void onPlayerTicked(PlayerTickedEvent event) {
        if (showModuleList.getValue()) moduleList.update(noRenderModule.getValue());
        else moduleList.reset();
    }

    @EventHandler
    public void onRender2D(@NotNull Render2DEvent e) {
        if (mc.player == null) return;
        String client = String.format("%s %s%s", FloatClientNextgen.NAME, FloatClientNextgen.EDITION, FloatClientNextgen.VERSION);
        float clientWidth = FontRegistry.GEIST_BOLD.width(client, 6);
        int height = e.graphics.guiHeight();
        boolean showStats = !mc.gui.hud.getChat().isChatFocused();
        String info = "Block Rate:  " + totalBlockTicks * 5 + "%    Speed:  " + FORMAT.format(moveSpeed) + " bps";
        Vec3 pos = mc.player.getPosition(mc.getDeltaTracker().getRealtimeDeltaTicks());
        String coords = "Position: %d %d %d".formatted((int) pos.x, (int) pos.y, (int) pos.z);
        float right = 22 + Math.max(FontRegistry.GEIST.width(info, 4.5f), FontRegistry.GEIST.width(coords, 4.5f));
        right = Math.max(right, 169.03404f);
        var listMask = showModuleList.getValue() ? moduleList.prepare(e.graphics, e.sidebarHeight) : null;
        if (listMask != null) e.topRightBottom = listMask.bounds().bottom();
        BlurUtil.blurKawase(e.graphics, 1, 2,
                RenderUtil.glassMask(e.graphics, 6, 7, clientWidth + 36, 29, 11, 255),
                showStats ? RenderUtil.glassMask(e.graphics, 6, height - 40, right, height - 6, 11, 255) : null,
                showSessionInfo.getValue() ? sessionInfo.mask(e.graphics) : null,
                listMask);
        RenderUtil.glass(e.graphics, 6, 7, clientWidth + 36, 29, 11, Colors.HUD);
        RenderUtil.drawImage(e.graphics, ICON, 10, 10, 16, 16);
        FontRegistry.GEIST_BOLD.drawString(e.graphics, client, 6, 28, 10, Colors.PRIMARY);
        if (showStats) {
            RenderUtil.glass(e.graphics, 6, height - 40, right, height - 6, 11, Colors.HUD);
            FontRegistry.GEIST.drawString(e.graphics, info, 4.5f, 14, height - 36, Colors.PRIMARY);
            FontRegistry.GEIST.drawString(e.graphics, coords, 4.5f, 14, height - 23, Colors.SECONDARY);
        }

        if (showModuleList.getValue()) moduleList.draw(e.graphics);
        if (showSessionInfo.getValue()) sessionInfo.draw(e.graphics);
    }

    @EventHandler
    public void onPostMotion(PostMotionEvent e) {
        assert mc.player != null;
        moveSpeed = mc.player.getKnownSpeed().with(Direction.Axis.Y, 0).length() * 1000 / TimerUtil.getMsPerTick();
        if (blockStates[mc.player.tickCount % 20]) {
            totalBlockTicks--;
        }
        boolean isUsingItem = blockStates[mc.player.tickCount % 20] = InteractionUtil.isUsingItem() && InventoryUtil.isSword(mc.player.getActiveItem());
        if (isUsingItem) {
            totalBlockTicks++;
        }
    }
}
