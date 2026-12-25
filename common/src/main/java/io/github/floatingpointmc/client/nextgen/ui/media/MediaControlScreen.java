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

package io.github.floatingpointmc.client.nextgen.ui.media;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.media.MediaPlaybackState;
import io.github.floatingpointmc.client.nextgen.media.MediaService;
import io.github.floatingpointmc.client.nextgen.media.MediaSnapshot;
import io.github.floatingpointmc.client.nextgen.module.impl.render.HUD;
import io.github.floatingpointmc.client.nextgen.module.impl.render.hud.MediaHud;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.component.impl.AnimatedButton;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.font.WrappedText;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class MediaControlScreen extends Screen {
    private static final int PANEL_WIDTH = 384;
    private static final int PANEL_HEIGHT = 236;
    private static final int PAD = 22;
    private static final int COVER_PX = 76;

    private final @Nullable Screen parent;
    private final HUD hud;
    private final Spring entrance = new Spring(0);
    private final Spring progressSpring = new Spring(0);
    private final List<Control> controls = new ArrayList<>();
    private boolean lastPlayingState;
    private boolean lastHudToggle;
    private boolean lastCoverToggle;
    private String lastPosition = "";

    private record Control(AnimatedButton button, int x, int y) {}

    public MediaControlScreen(@Nullable Screen parent, HUD hud) {
        super(Component.literal(LanguageManager.get("media.title")));
        this.parent = parent;
        this.hud = hud;
    }

    @Override
    protected void init() {
        MediaService.setScreenActive(true);
        rebuildControls(MediaService.snapshot());
    }

    @Override
    public void removed() {
        MediaService.setScreenActive(false);
        if (!hud.isMediaEnabled()) {
            MediaHud.closeSharedCover();
        }
        super.removed();
    }

    private void rebuildControls(MediaSnapshot snap) {
        controls.clear();
        lastPlayingState = snap.isPlaying();
        lastHudToggle = hud.isMediaEnabled();
        lastCoverToggle = hud.isMediaCoverEnabled();
        lastPosition = hud.mediaPositionValue();

        int transportY = 148;
        int prevW = 66;
        int playW = 92;
        int nextW = 66;
        int gap = 8;
        int totalTransport = prevW + gap + playW + gap + nextW;
        int tx = (PANEL_WIDTH - totalTransport) / 2;

        controls.add(new Control(new AnimatedButton("media.prev", prevW, 26, false, MediaService::previousTrack), tx, transportY));
        controls.add(new Control(new AnimatedButton(lastPlayingState ? "media.pause" : "media.play", playW, 26, true,
                MediaService::togglePlayPause), tx + prevW + gap, transportY));
        controls.add(new Control(new AnimatedButton("media.next", nextW, 26, false, MediaService::nextTrack),
                tx + prevW + gap + playW + gap, transportY));

        int footerY = PANEL_HEIGHT - 40;
        int fx = PAD;
        int hudW = 72;
        int covW = 72;
        int posW = 104;
        controls.add(new Control(new AnimatedButton(lastHudToggle ? "media.hud_on" : "media.hud_off", hudW, 24, lastHudToggle, () -> {
            hud.toggleMediaEnabled();
            rebuildControls(MediaService.snapshot());
        }), fx, footerY));
        fx += hudW + 6;
        controls.add(new Control(new AnimatedButton(lastCoverToggle ? "media.cover_on" : "media.cover_off", covW, 24, false, () -> {
            hud.toggleMediaCover();
            rebuildControls(MediaService.snapshot());
        }), fx, footerY));
        fx += covW + 6;
        controls.add(new Control(new AnimatedButton("media.pos." + lastPosition, posW, 24, false, () -> {
            hud.cycleMediaPosition();
            rebuildControls(MediaService.snapshot());
        }), fx, footerY));

        int doneW = 64;
        controls.add(new Control(new AnimatedButton("gui.done", doneW, 24, false, this::onClose), PANEL_WIDTH - PAD - doneW, footerY));
    }

    private float panelScale() {
        return Math.min(1f, Math.min(Math.max(1, width - 20f) / PANEL_WIDTH, Math.max(1, height - 20f) / PANEL_HEIGHT));
    }

    private float panelLeft() {
        return (width - PANEL_WIDTH * panelScale()) / 2f;
    }

    private float panelTop() {
        return (height - PANEL_HEIGHT * panelScale()) / 2f;
    }

    @Override
    public void extractRenderState(@NotNull GuiGraphicsExtractor graphics) {
        graphics.fill(0, 0, width, height, 0x550A0A10);

        MediaSnapshot snap = MediaService.snapshot();
        if (snap.isPlaying() != lastPlayingState
                || hud.isMediaEnabled() != lastHudToggle
                || hud.isMediaCoverEnabled() != lastCoverToggle
                || !hud.mediaPositionValue().equals(lastPosition)) {
            rebuildControls(snap);
        }

        float progress = Math.clamp(entrance.approach(1f), 0f, 1f);
        float scale = panelScale();
        float lift = (1f - progress) * 8f;
        int alpha = Math.round(255 * progress);
        int mouseX = (int) ((graphics.mouseX() - panelLeft()) / scale);
        int mouseY = (int) ((graphics.mouseY() - panelTop() - lift) / scale);

        graphics.pose().pushMatrix();
        graphics.pose().translate(panelLeft(), panelTop() + lift).scale(scale);

        BlurUtil.liquidGlassPanel(graphics, RenderUtil.glassMask(graphics, 0, 0, PANEL_WIDTH, PANEL_HEIGHT, GlassStyle.PANEL, alpha));
        RenderUtil.glass(graphics, 0, 0, PANEL_WIDTH, PANEL_HEIGHT, GlassStyle.PANEL,
                MathUtil.reAlpha(Colors.PANEL, Math.round((Colors.PANEL >>> 24) * progress)));

        // Header
        FontRegistry.GEIST_BOLD.drawString(graphics, LanguageManager.get("media.title"), 8.5f, PAD, 16,
                MathUtil.reAlpha(Colors.MENU_TITLE, alpha), false);

        String badgeText = !MediaService.isSupported()
                ? LanguageManager.get("media.unsupported_short")
                : snap.hasSession()
                    ? (snap.displayAppName().isEmpty() ? LanguageManager.get("media.active_badge") : snap.displayAppName())
                    : LanguageManager.get("media.no_session");
        float bw = FontRegistry.GEIST.width(badgeText, 4.1f) + 18f;
        float bh = 16f;
        float bx = PANEL_WIDTH - PAD - bw;
        float by = 18f;
        RenderUtil.drawRoundedRect(graphics, bx, by, bx + bw, by + bh, bh / 2f,
                MathUtil.reAlpha(Colors.INSET, Math.round(alpha * 0.72f)));
        RenderUtil.drawRoundedOutline(graphics, bx, by, bx + bw, by + bh, bh / 2f, 0.75f,
                MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * progress)));
        boolean playing = snap.playbackState() == MediaPlaybackState.PLAYING;
        int dotColor = playing ? Colors.CLICK_ACTIVE : Colors.CLICK_ICON;
        RenderUtil.drawRoundedRect(graphics, bx + 6f, by + 5.75f, bx + 10.5f, by + 10.25f, 2.25f,
                MathUtil.reAlpha(dotColor, alpha));
        FontRegistry.GEIST.drawString(graphics, badgeText, 4.1f, bx + 13.5f,
                by + (bh - FontRegistry.GEIST.height(badgeText, 4.1f)) / 2f,
                MathUtil.reAlpha(playing ? Colors.PRIMARY : Colors.MENU_CAPTION, alpha), false);

        // Body
        int contentTop = 44;
        if (!MediaService.isSupported()) {
            WrappedText msg = WrappedText.of(FontRegistry.GEIST, LanguageManager.get("media.unsupported"),
                    5.0f, PANEL_WIDTH - PAD * 2f);
            msg.draw(graphics, (PANEL_WIDTH - msg.width()) / 2f, contentTop + 28f,
                    MathUtil.reAlpha(Colors.MENU_CAPTION, alpha));
        } else if (!snap.hasTrack()) {
            MediaHud.drawCoverBox(graphics, null, PAD, contentTop, COVER_PX, false, alpha, progress);
            float tx = PAD + COVER_PX + 14f;
            FontRegistry.GEIST_BOLD.drawString(graphics, LanguageManager.get("media.no_session"), 6.8f, tx, contentTop + 16f,
                    MathUtil.reAlpha(Colors.SECONDARY, alpha), false);
            WrappedText hint = WrappedText.of(FontRegistry.GEIST, LanguageManager.get("media.no_session.desc"),
                    4.7f, PANEL_WIDTH - PAD - tx);
            hint.draw(graphics, tx, contentTop + 34f, MathUtil.reAlpha(Colors.MENU_CAPTION, alpha));
        } else {
            Identifier coverLoc = hud.isMediaCoverEnabled() ? MediaHud.syncSharedCover(snap) : null;
            MediaHud.drawCoverBox(graphics, coverLoc, PAD, contentTop, COVER_PX, playing, alpha, progress);

            float tx = PAD + COVER_PX + 14f;
            float availW = PANEL_WIDTH - PAD - tx;
            String title = snap.title().isEmpty() ? LanguageManager.get("media.unknown_title") : snap.title();
            String artist = snap.artist().isEmpty() ? LanguageManager.get("media.unknown_artist") : snap.artist();
            FontRegistry.GEIST_BOLD.drawString(graphics, MediaHud.fitText(FontRegistry.GEIST_BOLD, title, 7.2f, availW),
                    7.2f, tx, contentTop + 8f, MathUtil.reAlpha(Colors.PRIMARY, alpha), false);
            FontRegistry.GEIST.drawString(graphics, MediaHud.fitText(FontRegistry.GEIST, artist, 5.2f, availW),
                    5.2f, tx, contentTop + 27f, MathUtil.reAlpha(Colors.SECONDARY, alpha), false);
            if (!snap.album().isEmpty()) {
                FontRegistry.GEIST.drawString(graphics, MediaHud.fitText(FontRegistry.GEIST, snap.album(), 4.5f, availW),
                        4.5f, tx, contentTop + 42f, MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);
            }

            String stateKey = switch (snap.playbackState()) {
                case PLAYING -> "media.state.playing";
                case PAUSED -> "media.state.paused";
                case STOPPED -> "media.state.stopped";
                default -> "media.state.idle";
            };
            float pulse = playing ? (float) (0.65 + 0.35 * Math.sin(Util.getMillis() / 360.0)) : 0.7f;
            RenderUtil.drawRoundedRect(graphics, tx, contentTop + 62f, tx + 4.5f, contentTop + 66.5f, 2.25f,
                    MathUtil.reAlpha(dotColor, Math.round(alpha * pulse)));
            FontRegistry.GEIST.drawString(graphics, LanguageManager.get(stateKey), 4.2f, tx + 8f, contentTop + 58.5f,
                    MathUtil.reAlpha(playing ? Colors.CLICK_ACTIVE : Colors.MENU_CAPTION, alpha), false);
        }

        // Progress bar
        float barLeft = PAD;
        float barRight = PANEL_WIDTH - PAD;
        float barTop = 132f;
        float barBottom = barTop + 3f;
        long posMs = snap.interpolatedPositionMs(System.currentTimeMillis());
        long durMs = snap.durationMs();
        RenderUtil.drawRoundedRect(graphics, barLeft, barTop, barRight, barBottom, 1.5f,
                MathUtil.reAlpha(Colors.CONTROL_OFF, Math.round(alpha * 0.6f)));
        if (durMs > 0L) {
            float targetRatio = Math.clamp((float) posMs / (float) durMs, 0f, 1f);
            float ratio = Math.clamp(progressSpring.approach(targetRatio), 0f, 1f);
            if (ratio > 0.004f) {
                float fillRight = barLeft + (barRight - barLeft) * ratio;
                RenderUtil.drawRoundedRect(graphics, barLeft, barTop, Math.max(barLeft + 3f, fillRight), barBottom, 1.5f,
                        MathUtil.reAlpha(playing ? Colors.CLICK_ACTIVE : Colors.SECONDARY, alpha));
            }
        } else if (playing) {
            progressSpring.approach(0f);
            float barW = barRight - barLeft;
            float pillW = barW * 0.24f;
            float phase = (float) (0.5 - 0.5 * Math.cos(Util.getMillis() / 750.0));
            float px = barLeft + (barW - pillW) * phase;
            RenderUtil.drawRoundedRect(graphics, px, barTop, px + pillW, barBottom, 1.5f,
                    MathUtil.reAlpha(Colors.CLICK_ACTIVE, Math.round(alpha * 0.88f)));
        } else {
            progressSpring.approach(0f);
        }

        String posText = snap.hasTrack() ? formatDuration(posMs) : "--:--";
        String durText = durMs > 0L ? formatDuration(durMs) : "--:--";
        FontRegistry.GEIST.drawString(graphics, posText, 4.1f, barLeft, barTop - 10f,
                MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);
        float durW = FontRegistry.GEIST.width(durText, 4.1f);
        FontRegistry.GEIST.drawString(graphics, durText, 4.1f, barRight - durW, barTop - 10f,
                MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);

        // Footer divider
        graphics.fill(PAD, PANEL_HEIGHT - 50, PANEL_WIDTH - PAD, PANEL_HEIGHT - 49,
                MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * progress)));

        for (Control control : controls) {
            control.button.draw(graphics, control.x, control.y, mouseX, mouseY);
        }

        graphics.pose().popMatrix();
    }

    private static String formatDuration(long ms) {
        long totalSec = Math.max(0L, ms / 1000L);
        long hours = totalSec / 3600L;
        long minutes = (totalSec % 3600L) / 60L;
        long seconds = totalSec % 60L;
        if (hours > 0L) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.ROOT, "%d:%02d", minutes, seconds);
    }

    @Override
    public boolean mouseClicked(@NotNull MouseButtonEvent event, boolean doubleClick) {
        if (!event.isLeftMouse()) return false;
        float scale = panelScale();
        double mx = (event.x() - panelLeft()) / scale;
        double my = (event.y() - panelTop()) / scale;
        for (Control control : List.copyOf(controls)) {
            control.button.click(control.x, control.y, mx, my);
        }
        return true;
    }

    @Override
    public boolean keyPressed(@NotNull KeyEvent event) {
        if (event.isEscape()) {
            onClose();
            return true;
        }
        if (event.key() == InputConstants.KEY_SPACE) {
            MediaService.togglePlayPause();
            return true;
        }
        if (event.isLeft()) {
            MediaService.previousTrack();
            return true;
        }
        if (event.isRight()) {
            MediaService.nextTrack();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
