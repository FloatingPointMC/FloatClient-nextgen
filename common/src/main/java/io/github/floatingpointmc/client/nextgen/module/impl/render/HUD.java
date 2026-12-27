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

import com.mojang.blaze3d.platform.InputConstants;
import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import io.github.floatingpointmc.client.nextgen.event.impl.client.TickEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.AttackEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PlayerTickedEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PostMotionEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.render.Render2DEvent;
import io.github.floatingpointmc.client.nextgen.media.MediaService;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.ModuleRegistry;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.module.impl.render.hud.*;
import io.github.floatingpointmc.client.nextgen.module.impl.render.hud.layout.HudContext;
import io.github.floatingpointmc.client.nextgen.module.impl.render.hud.layout.HudLayoutManager;
import io.github.floatingpointmc.client.nextgen.module.impl.render.hud.layout.LayoutParams;
import io.github.floatingpointmc.client.nextgen.ui.hud.HudEditorScreen;
import io.github.floatingpointmc.client.nextgen.ui.media.MediaControlScreen;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.OperationRenderState;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class HUD extends Module {
    private static HUD instance;
    public static final CheckBox CHAT_BACKGROUND = new CheckBox("chatbackground", true);

    private final HudLayoutManager layoutManager = new HudLayoutManager();
    private final CheckBox noRenderModule;
    private final CheckBox mediaCover;
    private final Slider mediaCoverRadius;

    private final WatermarkComponent watermark;
    private final SessionInfo sessionInfo;
    private final MediaHud mediaHud;
    private final PlayerInfoComponent playerInfo;
    private final TargetInfo targetInfo;
    private final ModuleList moduleList;
    private final ScoreboardComponent scoreboard;
    private final PotionInfoComponent potionInfo;

    private final KeyMapping mediaScreenKey;
    private final KeyMapping mediaPlayPauseKey;
    private final KeyMapping mediaPrevKey;
    private final KeyMapping mediaNextKey;
    private boolean lastMediaEnabled;

    public HUD() {
        super("hud", Category.RENDER);
        instance = this;

        watermark = new WatermarkComponent();
        sessionInfo = new SessionInfo();
        playerInfo = new PlayerInfoComponent();
        targetInfo = new TargetInfo();
        scoreboard = new ScoreboardComponent();
        potionInfo = new PotionInfoComponent();

        // Keep module/media sub-options dependent on the live layout visibility flags.
        noRenderModule = new CheckBox("norendermodule", true, () -> layoutManager.isEnabled("module_list"));
        mediaCover = new CheckBox("mediacover", true, () -> layoutManager.isEnabled("media"));
        mediaCoverRadius = new Slider("mediacoverradius", 0,
                () -> layoutManager.isEnabled("media") && mediaCover.getValue(), 0, (double) MediaHud.COVER_PX / 2, 1);

        moduleList = new ModuleList(noRenderModule);
        mediaHud = new MediaHud(mediaCover, mediaCoverRadius);

        layoutManager.register(watermark, LayoutParams.of(0f, 0f, 6f), true);
        layoutManager.register(sessionInfo, LayoutParams.of(0f, 0f, 6f), false);
        layoutManager.register(mediaHud, LayoutParams.of(0f, 0f, 6f), false);
        layoutManager.register(playerInfo, LayoutParams.of(0f, 1f, 6f), true);
        layoutManager.register(moduleList, LayoutParams.of(1f, 0f, 4f, 6f, 4f, 6f), true);
        layoutManager.register(scoreboard, LayoutParams.of(1f, 0.5f, 6f), true);
        layoutManager.register(potionInfo, LayoutParams.of(1f, 1f, 6f), true);
        layoutManager.register(targetInfo, LayoutParams.of(0.62f, 0.62f, 6f), true);
        layoutManager.loadOrDefault();

        mediaScreenKey = FloatClientNextgen.registerKeyMapping("media_screen", InputConstants.UNKNOWN.getValue());
        mediaPlayPauseKey = FloatClientNextgen.registerKeyMapping("media_play_pause", InputConstants.UNKNOWN.getValue());
        mediaPrevKey = FloatClientNextgen.registerKeyMapping("media_prev", InputConstants.UNKNOWN.getValue());
        mediaNextKey = FloatClientNextgen.registerKeyMapping("media_next", InputConstants.UNKNOWN.getValue());

        addArguments(noRenderModule, mediaCover, mediaCoverRadius, CHAT_BACKGROUND);
        ModuleRegistry.enable(this);
    }

    public static @Nullable HUD getInstance() {
        return instance;
    }

    public HudLayoutManager layoutManager() {
        return layoutManager;
    }

    public static boolean shouldRaiseChat() {
        if (instance == null || !instance.isEnabled() || mc.getWindow() == null) return false;
        return instance.playerInfo.isNearBottomLeft(mc.getWindow().getGuiScaledHeight());
    }

    public static boolean shouldHideVanillaPotions() {
        return instance != null && instance.isEnabled() && instance.potionInfo.isEnabled();
    }

    public static boolean handleChatClick(double mouseX, double mouseY) {
        if (instance == null || !instance.isEnabled() || mc.getWindow() == null) return false;
        if (!instance.mediaHud.isEnabled()) return false;
        HudContext ctx = new HudContext(null, mc,
                mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(),
                false, true, 0);
        return instance.layoutManager.mouseClicked(ctx, mouseX, mouseY, 0);
    }

    public boolean isMediaEnabled() {
        return mediaHud.isEnabled();
    }

    public void toggleMediaEnabled() {
        boolean next = !mediaHud.isEnabled();
        mediaHud.setEnabled(next);
        lastMediaEnabled = next;
        MediaService.setHudActive(isEnabled() && next);
        if (!next && !(mc.gui.screen() instanceof MediaControlScreen)) {
            mediaHud.reset();
        }
        layoutManager.save();
    }

    public boolean isMediaCoverEnabled() {
        return mediaCover.getValue();
    }

    public int mediaCoverRadius() {
        return mediaCoverRadius.getValue().intValue();
    }

    public void toggleMediaCover() {
        mediaCover.setValue(!mediaCover.getValue());
    }

    @Override
    protected void onDisable() {
        layoutManager.save();
        layoutManager.resetComponents();
        lastMediaEnabled = false;
        MediaService.setHudActive(false);
    }

    @EventHandler
    public void onAttack(AttackEvent event) {
        if (targetInfo.isEnabled() && event.target instanceof LivingEntity living) {
            targetInfo.onAttack(living);
        }
    }

    @EventHandler
    public void onTick(TickEvent event) {
        layoutManager.tick(mc);
        boolean mediaNow = mediaHud.isEnabled();
        if (mediaNow != lastMediaEnabled) {
            lastMediaEnabled = mediaNow;
            MediaService.setHudActive(mediaNow);
            if (!mediaNow && !(mc.gui.screen() instanceof MediaControlScreen)) {
                mediaHud.reset();
            }
        }
        if (mediaNow) {
            MediaService.throwIfFailed();
        }
        while (mediaScreenKey.consumeClick()) {
            if (mc.gui.screen() == null) {
                mc.setScreenAndShow(new MediaControlScreen(null, this));
            }
        }
        while (mediaPlayPauseKey.consumeClick()) {
            MediaService.togglePlayPause();
        }
        while (mediaPrevKey.consumeClick()) {
            MediaService.previousTrack();
        }
        while (mediaNextKey.consumeClick()) {
            MediaService.nextTrack();
        }
    }

    @EventHandler
    public void onPlayerTicked(PlayerTickedEvent event) {
        layoutManager.onPlayerTicked();
    }

    @EventHandler
    public void onRender2D(@NotNull Render2DEvent e) {
        if (mc.player == null) return;
        scoreboard.setServerSidebar(e.sidebar);
        e.sidebarHandled = true;
        if (mc.gui.screen() instanceof HudEditorScreen) return;
        GuiGraphicsExtractor g = e.graphics;
        boolean chatFocused = mc.gui.hud.getChat().isChatFocused();
        HudContext ctx = new HudContext(g, mc, g.guiWidth(), g.guiHeight(), false, chatFocused,
                scoreboard.isEnabled() ? 0 : e.sidebarHeight);
        layoutManager.layout(ctx);
        e.topRightBottom = ctx.topRightBottom();
        List<OperationRenderState> masks = new ArrayList<>();
        layoutManager.collectMasks(ctx, masks);
        if (!masks.isEmpty()) {
            BlurUtil.liquidGlass(g, masks.toArray(OperationRenderState[]::new));
        }
        layoutManager.render(ctx);
    }

    @EventHandler
    public void onPostMotion(PostMotionEvent e) {
        playerInfo.onPostMotion(mc);
    }
}
