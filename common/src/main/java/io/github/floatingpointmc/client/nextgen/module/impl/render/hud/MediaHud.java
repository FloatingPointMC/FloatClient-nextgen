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

package io.github.floatingpointmc.client.nextgen.module.impl.render.hud;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.media.MediaPlaybackState;
import io.github.floatingpointmc.client.nextgen.media.MediaService;
import io.github.floatingpointmc.client.nextgen.media.MediaSnapshot;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.module.impl.render.hud.layout.*;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.font.Font;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.OperationRenderState;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

public final class MediaHud implements DraggableComponent {
    private static final int CARD_HEIGHT = 54;
    private static final int CARD_WIDTH_WITH_COVER = 198;
    private static final int CARD_WIDTH_NO_COVER = 172;
    public static final int COVER_PX = 36;
    private static final int PAD_X = 9;
    private static final int PAD_Y = 9;
    private static final float MARQUEE_PAUSE_MS = 1500f;
    private static final float MARQUEE_SPEED_PX_S = 5.4f;

    private static final class MarqueeState {
        String key = "";
        long startMs;

        void reset() {
            key = "";
            startMs = 0L;
        }
    }

    private final CheckBox mediaCover;
    private final Slider mediaCoverRadius;
    private final List<Argument<?>> args;
    private @Nullable HudLayout parent;
    private final LayoutParams params = new LayoutParams();
    private boolean enabled;
    private Rect bounds = Rect.EMPTY;

    private final Spring presence = new Spring(0);
    private final Spring progressSpring = new Spring(0);
    private final Spring widthSpring = new Spring(CARD_WIDTH_WITH_COVER);
    private final Spring prevHover = new Spring(0);
    private final Spring playHover = new Spring(0);
    private final Spring nextHover = new Spring(0);
    private final MarqueeState titleMarquee = new MarqueeState();
    private final MarqueeState artistMarquee = new MarqueeState();
    private @Nullable Spring xSpring;
    private @Nullable Spring ySpring;
    private float measuredW = CARD_WIDTH_WITH_COVER;
    private boolean buttonsVisible;
    private float alphaProgress;
    private float cardLeft;
    private float cardTop;
    private float cardRight;
    private float cardBottom;
    private float prevLeft, prevTop, prevRight, prevBottom;
    private float playLeft, playTop, playRight, playBottom;
    private float nextLeft, nextTop, nextRight, nextBottom;
    private MediaSnapshot frameSnapshot = MediaSnapshot.EMPTY;

    private static FaviconTexture sharedCoverTexture;
    private static long uploadedFingerprint = -1L;
    private static int uploadedRadius = -1;

    public MediaHud(CheckBox mediaCover, Slider mediaCoverRadius) {
        this.mediaCover = mediaCover;
        this.mediaCoverRadius = mediaCoverRadius;
        this.args = List.of(mediaCover, mediaCoverRadius);
    }

    @Override
    public String id() {
        return "media";
    }

    @Override
    public String displayName() {
        return LanguageManager.get("media.title");
    }

    @Override
    public List<Argument<?>> arguments() {
        return args;
    }

    @Override
    public @Nullable HudLayout parent() {
        return parent;
    }

    @Override
    public void setParent(@Nullable HudLayout parent) {
        this.parent = parent;
    }

    @Override
    public LayoutParams layoutParams() {
        return params;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) reset();
    }

    @Override
    public boolean isVisibleNow(HudContext ctx) {
        if (!enabled) return false;
        if (ctx.editMode()) return true;
        return !(ctx.chatFocused() && isNearBottomLeft(ctx.screenHeight()));
    }

    private boolean isNearBottomLeft(int guiHeight) {
        return !bounds.isEmpty() && bounds.x() < 240f && bounds.bottom() > guiHeight - 96f;
    }

    @Override
    public Rect bounds() {
        return bounds;
    }

    @Override
    public void reset() {
        presence.approach(0f);
        alphaProgress = 0f;
        buttonsVisible = false;
        xSpring = null;
        ySpring = null;
        titleMarquee.reset();
        artistMarquee.reset();
        frameSnapshot = MediaSnapshot.EMPTY;
        bounds = Rect.EMPTY;
        closeSharedCover();
    }

    @Override
    public void measure(HudContext ctx, float maxWidth, float maxHeight) {
        frameSnapshot = MediaService.snapshot();
        boolean visible = isVisibleNow(ctx);
        alphaProgress = Math.clamp(presence.approach(visible ? 1f : 0f), 0f, 1f);
        float targetW = mediaCover.getValue() ? CARD_WIDTH_WITH_COVER : CARD_WIDTH_NO_COVER;
        measuredW = widthSpring.approach(targetW);
    }

    @Override
    public float measuredWidth() {
        return measuredW;
    }

    @Override
    public float measuredHeight() {
        return CARD_HEIGHT;
    }

    @Override
    public void layout(HudContext ctx, float x, float y, float width, float height) {
        bounds = new Rect(x, y, measuredW, CARD_HEIGHT);
        if (ctx.editMode() || xSpring == null || ySpring == null) {
            xSpring = new Spring(x);
            ySpring = new Spring(y);
            cardLeft = x;
            cardTop = y;
        } else {
            cardLeft = xSpring.approach(x);
            cardTop = ySpring.approach(y);
        }
        float slide = (1f - alphaProgress) * 4f;
        cardTop -= slide;
        cardRight = cardLeft + measuredW;
        cardBottom = cardTop + CARD_HEIGHT;
    }

    @Override
    public void collectMasks(HudContext ctx, List<OperationRenderState> masks) {
        int alpha = Math.round(255 * alphaProgress);
        if (!enabled || alpha <= 1 || bounds.isEmpty()) {
            buttonsVisible = false;
            return;
        }
        var mask = RenderUtil.glassMask(ctx.graphics(), cardLeft, cardTop, cardRight, cardBottom, GlassStyle.CARD, alpha);
        if (mask != null) masks.add(mask);
    }

    @Override
    public void render(HudContext ctx) {
        if (!enabled) return;
        draw(ctx.graphics(), mediaCover.getValue(), mediaCoverRadius.getValue().intValue());
    }

    @Override
    public boolean mouseClicked(HudContext ctx, double mouseX, double mouseY, int button) {
        return button == 0 && enabled && mouseClicked(mouseX, mouseY);
    }

    private static @Nullable Identifier syncSharedCover(@Nullable MediaSnapshot snap, int coverRadius) {
        if (snap == null || !snap.hasSession()) {
            return null;
        }
        MediaService.CoverArt art = MediaService.coverArt();
        if (!art.hasImage() || art.fingerprint() != snap.trackFingerprint()) {
            return null;
        }
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isSameThread()) {
            return null;
        }
        if (sharedCoverTexture == null || sharedCoverTexture.isClosed()) {
            sharedCoverTexture = FaviconTexture.forServer(mc.getTextureManager(), "floatclient_media_cover");
            uploadedFingerprint = -1L;
        }
        if (uploadedFingerprint != art.fingerprint() || uploadedRadius != coverRadius) {
            NativeImage image = new NativeImage(NativeImage.Format.RGBA, art.width(), art.height(), false);
            try {
                int w = art.width();
                int h = art.height();
                float radius = coverRadius * (float) w / COVER_PX;
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        image.setPixel(x, y, art.pixelAt(x, y, radius));
                    }
                }
                sharedCoverTexture.upload(image);
                uploadedFingerprint = art.fingerprint();
                uploadedRadius = coverRadius;
            } catch (Throwable _) {
                image.close();
                return null;
            }
        }
        return sharedCoverTexture.textureLocation();
    }

    public static void closeSharedCover() {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && !mc.isSameThread()) {
            mc.execute(MediaHud::closeSharedCover);
            return;
        }
        if (sharedCoverTexture != null) {
            if (!sharedCoverTexture.isClosed()) {
                sharedCoverTexture.close();
            }
            sharedCoverTexture = null;
        }
        uploadedFingerprint = -1L;
    }

    public void draw(GuiGraphicsExtractor g, boolean showCover, int coverRadius) {
        int alpha = Math.round(255 * alphaProgress);
        if (alpha <= 1) {
            buttonsVisible = false;
            return;
        }

        int liquidTint = MathUtil.reAlpha(Colors.HUD, Math.round((Colors.HUD >>> 24) * alphaProgress));
        RenderUtil.glass(g, cardLeft, cardTop, cardRight, cardBottom, GlassStyle.CARD, liquidTint);

        boolean activeTrack = frameSnapshot.hasTrack() && frameSnapshot.playbackState() != MediaPlaybackState.STOPPED;
        boolean playing = activeTrack && frameSnapshot.playbackState() == MediaPlaybackState.PLAYING;
        boolean chatOpen = Minecraft.getInstance().gui.screen() instanceof ChatScreen;

        float textX = cardLeft + PAD_X;
        if (showCover) {
            float artX = cardLeft + PAD_X;
            float artY = cardTop + PAD_Y;
            drawCoverBox(g, activeTrack ? frameSnapshot : null,
                    artX, artY, COVER_PX, playing, alpha, alphaProgress, true, coverRadius);
            textX = artX + COVER_PX + 8f;
        }

        float contentRight = cardRight - PAD_X;
        float textRight = contentRight - 10f;
        float availW = Math.max(24f, textRight - textX);

        float btnW = 24f;
        float btnH = 12.5f;
        float btnGap = 6f;
        float btnTop = cardBottom - 18f;
        float btnBottom = btnTop + btnH;
        float availColW = Math.max(0f, contentRight - textX);
        float rowStartX = textX + Math.max(0f, (availColW - (btnW * 3f + btnGap * 2f)) / 2f);

        prevLeft = rowStartX;
        prevTop = btnTop;
        prevRight = prevLeft + btnW;
        prevBottom = btnBottom;

        playLeft = prevRight + btnGap;
        playTop = btnTop;
        playRight = playLeft + btnW;
        playBottom = btnBottom;

        nextLeft = playRight + btnGap;
        nextTop = btnTop;
        nextRight = nextLeft + btnW;
        nextBottom = btnBottom;
        buttonsVisible = true;

        if (!activeTrack) {
            titleMarquee.reset();
            artistMarquee.reset();
            progressSpring.approach(0f);
            String label = LanguageManager.get("media.not_playing");
            FontRegistry.GEIST_BOLD.drawString(g, fitText(FontRegistry.GEIST_BOLD, label, 5.0f, availW),
                    5.0f, textX, cardTop + 12f, MathUtil.reAlpha(Colors.SECONDARY, alpha), true);
            RenderUtil.drawRoundedRect(g, contentRight - 4f, cardTop + 13.5f,
                    contentRight, cardTop + 17.5f, 2f,
                    MathUtil.reAlpha(Colors.SECONDARY, Math.round(alpha * 0.4f)));
        } else {
            String title = frameSnapshot.title().isEmpty()
                    ? LanguageManager.get("media.unknown_title")
                    : frameSnapshot.title();
            String artist = frameSnapshot.artist().isEmpty()
                    ? frameSnapshot.displayAppName()
                    : frameSnapshot.artist();

            int primary = MathUtil.reAlpha(Colors.PRIMARY, alpha);
            int secondary = MathUtil.reAlpha(Colors.SECONDARY, alpha);

            String trackPrefix = frameSnapshot.appId() + "\0" + title;
            drawMarqueeText(g, FontRegistry.GEIST_BOLD, title, 5.0f, textX, cardTop + 7.5f, availW,
                    cardTop + 5f, cardTop + 17.5f, primary, trackPrefix, titleMarquee);

            long posMs = frameSnapshot.interpolatedPositionMs(System.currentTimeMillis());
            long durMs = frameSnapshot.durationMs();
            String timeText = durMs > 0L
                    ? formatTime(posMs) + " / " + formatTime(durMs)
                    : formatTime(posMs) + " / --:--";
            float timeW = FontRegistry.GEIST.width(timeText, 3.7f);
            float timeX = contentRight - timeW;
            FontRegistry.GEIST.drawString(g, timeText, 3.7f, timeX, cardTop + 19f,
                    MathUtil.reAlpha(Colors.SECONDARY, Math.round(alpha * 0.88f)), true);

            if (!artist.isEmpty()) {
                float artistMaxRight = Math.min(playRight, timeX - 5f);
                float artistMaxW = Math.max(12f, artistMaxRight - textX);
                drawMarqueeText(g, FontRegistry.GEIST, artist, 3.9f, textX, cardTop + 18.5f, artistMaxW,
                        cardTop + 16.5f, cardTop + 29.5f, secondary, trackPrefix + "\0" + artist, artistMarquee);
            } else {
                artistMarquee.reset();
            }

            float dotPulse = playing ? (float) (0.65 + 0.35 * Math.sin(Util.getMillis() / 360.0)) : 0.5f;
            int dotColor = playing ? 0xFFB79EFF : Colors.SECONDARY;
            RenderUtil.drawRoundedRect(g, contentRight - 4f, cardTop + 10f, contentRight, cardTop + 14f,
                    2f, MathUtil.reAlpha(dotColor, Math.round(alpha * dotPulse)));

            float barLeft = textX;
            float barRight = contentRight;
            float barTop = cardTop + 30.5f;
            float barBottom = barTop + 2f;
            RenderUtil.drawRoundedRect(g, barLeft, barTop, barRight, barBottom, 1f,
                    MathUtil.reAlpha(0x38FFFFFF, Math.round(0x38 * alphaProgress)));

            if (durMs > 0L) {
                float targetRatio = Math.clamp((float) posMs / (float) durMs, 0f, 1f);
                float ratio = Math.clamp(progressSpring.approach(targetRatio), 0f, 1f);
                if (ratio > 0.005f) {
                    float fillRight = barLeft + (barRight - barLeft) * ratio;
                    int fillColor = playing ? 0xF0B79EFF : 0xD8FFFFFF;
                    RenderUtil.drawRoundedRect(g, barLeft, barTop, Math.max(barLeft + 2f, fillRight), barBottom, 1f,
                            MathUtil.reAlpha(fillColor, Math.round((fillColor >>> 24) * alphaProgress)));
                }
            } else {
                progressSpring.approach(0f);
            }
        }

        float restScale = activeTrack ? 1f : 0.72f;
        drawControlButton(g, prevHover, prevLeft, prevTop, prevRight, prevBottom,
                chatOpen, false, playing, 0, alpha, alphaProgress * restScale);
        drawControlButton(g, playHover, playLeft, playTop, playRight, playBottom,
                chatOpen, true, playing, 1, alpha, alphaProgress * restScale);
        drawControlButton(g, nextHover, nextLeft, nextTop, nextRight, nextBottom,
                chatOpen, false, playing, 2, alpha, alphaProgress * restScale);
    }

    private static void drawMarqueeText(GuiGraphicsExtractor g, Font font, String text, float size,
                                        float x, float y, float maxWidth, float clipTop, float clipBottom,
                                        int color, String key, MarqueeState state) {
        float fullW = font.width(text, size);
        if (fullW <= maxWidth) {
            state.reset();
            font.drawString(g, text, size, x, y, color, true);
            return;
        }
        long nowMs = Util.getMillis();
        if (!key.equals(state.key)) {
            state.key = key;
            state.startMs = nowMs;
        }
        float overflow = fullW - maxWidth + 2f;
        float travelMs = Math.max(400f, (overflow / MARQUEE_SPEED_PX_S) * 1000f);
        float cycleMs = (MARQUEE_PAUSE_MS + travelMs) * 2f;
        float elapsed = (nowMs - state.startMs) % cycleMs;
        float ratio;
        if (elapsed < MARQUEE_PAUSE_MS) {
            ratio = 0f;
        } else if (elapsed < MARQUEE_PAUSE_MS + travelMs) {
            float t = (elapsed - MARQUEE_PAUSE_MS) / travelMs;
            ratio = t * t * (3f - 2f * t);
        } else if (elapsed < MARQUEE_PAUSE_MS * 2f + travelMs) {
            ratio = 1f;
        } else {
            float t = (elapsed - (MARQUEE_PAUSE_MS * 2f + travelMs)) / travelMs;
            ratio = 1f - t * t * (3f - 2f * t);
        }
        float offsetX = -overflow * ratio;
        g.enableScissor((int) Math.floor(x), (int) Math.floor(clipTop),
                (int) Math.ceil(x + maxWidth), (int) Math.ceil(clipBottom));
        try {
            font.drawString(g, text, size, x + offsetX, y, color, true);
        } finally {
            g.disableScissor();
        }
    }

    public static String formatTime(long ms) {
        long totalSec = Math.max(0L, ms / 1000L);
        long hours = totalSec / 3600L;
        long minutes = (totalSec % 3600L) / 60L;
        long seconds = totalSec % 60L;
        if (hours > 0L) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.ROOT, "%d:%02d", minutes, seconds);
    }

    public boolean mouseClicked(double mouseX, double mouseY) {
        if (!buttonsVisible || alphaProgress <= 0.1f) {
            return false;
        }
        if (MathUtil.isHovered(prevLeft, prevTop, prevRight, prevBottom, mouseX, mouseY)) {
            MediaService.previousTrack();
            return true;
        }
        if (MathUtil.isHovered(playLeft, playTop, playRight, playBottom, mouseX, mouseY)) {
            MediaService.togglePlayPause();
            return true;
        }
        if (MathUtil.isHovered(nextLeft, nextTop, nextRight, nextBottom, mouseX, mouseY)) {
            MediaService.nextTrack();
            return true;
        }
        return false;
    }

    private static void drawControlButton(GuiGraphicsExtractor g, Spring hoverSpring,
                                          float l, float t, float r, float b,
                                          boolean chatOpen, boolean primary, boolean playing, int kind,
                                          int alpha, float alphaProgress) {
        boolean hovered = chatOpen && MathUtil.isHovered(l, t, r, b, g.mouseX(), g.mouseY());
        float emphasis = Math.clamp(hoverSpring.approach(hovered ? 1f : 0f), 0f, 1f);

        int baseBg = primary ? 0x2EFFFFFF : 0x22FFFFFF;
        int hoverBg = primary ? 0x66B79EFF : 0x4CFFFFFF;
        int baseRgb = baseBg & 0x00FFFFFF;
        int hoverRgb = hoverBg & 0x00FFFFFF;
        int baseA = Math.round((baseBg >>> 24) * alphaProgress);
        int hoverA = Math.round((hoverBg >>> 24) * alphaProgress);
        int bgA = Math.round(baseA + (hoverA - baseA) * emphasis);
        int bgR = Math.round(((baseRgb >>> 16) & 0xFF) + (((hoverRgb >>> 16) & 0xFF) - ((baseRgb >>> 16) & 0xFF)) * emphasis);
        int bgG = Math.round(((baseRgb >>> 8) & 0xFF) + (((hoverRgb >>> 8) & 0xFF) - ((baseRgb >>> 8) & 0xFF)) * emphasis);
        int bgB = Math.round((baseRgb & 0xFF) + ((hoverRgb & 0xFF) - (baseRgb & 0xFF)) * emphasis);
        int bgColor = (bgA << 24) | (bgR << 16) | (bgG << 8) | bgB;

        RenderUtil.drawRoundedRect(g, l, t, r, b, 4f, bgColor);
        if (emphasis > 0.05f) {
            RenderUtil.drawRoundedOutline(g, l, t, r, b, 4f, 0.75f,
                    MathUtil.reAlpha(0x55FFFFFF, Math.round(0x55 * alphaProgress * emphasis)));
        }

        int iconColor = MathUtil.reAlpha(emphasis > 0.35f ? Colors.PRIMARY : Colors.SECONDARY,
                Math.round(alpha * Math.min(1f, alphaProgress / Math.max(0.01f, Math.min(1f, alpha / 255f)))));
        float cx = (l + r) * 0.5f;
        float cy = (t + b) * 0.5f;
        if (kind == 0) {
            RenderUtil.drawRoundedRect(g, cx - 2.9f, cy - 2.6f, cx - 1.7f, cy + 2.6f, 0.6f, iconColor);
            RenderUtil.drawChevron(g, cx + 1.0f, cy, 0f, iconColor);
        } else if (kind == 1) {
            if (playing) {
                RenderUtil.drawRoundedRect(g, cx - 2.7f, cy - 2.8f, cx - 1.1f, cy + 2.8f, 0.6f, iconColor);
                RenderUtil.drawRoundedRect(g, cx + 1.1f, cy - 2.8f, cx + 2.7f, cy + 2.8f, 0.6f, iconColor);
            } else {
                RenderUtil.drawRoundedRect(g, cx - 2.5f, cy - 2.4f, cx - 1.3f, cy + 2.4f, 0.6f, iconColor);
                RenderUtil.drawChevron(g, cx + 0.5f, cy, 180f, iconColor);
            }
        } else {
            RenderUtil.drawChevron(g, cx - 1.0f, cy, 180f, iconColor);
            RenderUtil.drawRoundedRect(g, cx + 1.7f, cy - 2.6f, cx + 2.9f, cy + 2.6f, 0.6f, iconColor);
        }
    }

    public static void drawCoverBox(GuiGraphicsExtractor g, @Nullable MediaSnapshot snapshot,
                                    float x, float y, int size, boolean playing, int alpha, float alphaProgress,
                                    boolean liquidGlass, int coverRadius) {
        Identifier coverLoc = syncSharedCover(snapshot, coverRadius);
        if (coverLoc != null) {
            float radius = coverRadius * (float) size / COVER_PX;
            int tint = MathUtil.reAlpha(0xFFFFFFFF, alpha);
            RenderUtil.drawImage(g, coverLoc, Math.round(x), Math.round(y), size, size, tint);
            int outlineColor = liquidGlass ? 0x44FFFFFF : 0x26FFFFFF;
            RenderUtil.drawRoundedOutline(g, x, y, x + size, y + size, radius, 0.75f,
                    MathUtil.reAlpha(outlineColor, Math.round((outlineColor >>> 24) * alphaProgress)));
            return;
        }
        float radius = liquidGlass ? GlassStyle.nested(GlassStyle.CARD, PAD_X) : GlassStyle.SMALL;
        int insetColor = liquidGlass ? 0x3410121C : Colors.INSET;
        int outlineColor = liquidGlass ? 0x40FFFFFF : Colors.DIVIDER;
        RenderUtil.drawRoundedRect(g, x, y, x + size, y + size, radius,
                MathUtil.reAlpha(insetColor, Math.round((insetColor >>> 24) * alphaProgress)));
        RenderUtil.drawRoundedOutline(g, x, y, x + size, y + size, radius, 0.75f,
                MathUtil.reAlpha(outlineColor, Math.round((outlineColor >>> 24) * alphaProgress)));

        float barW = Math.max(2f, size * 0.09f);
        float gap = Math.max(2f, size * 0.07f);
        float totalW = barW * 3 + gap * 2;
        float startX = x + (size - totalW) / 2f;
        float centerY = y + size / 2f;
        double t = Util.getMillis() / 220.0;
        int color = MathUtil.reAlpha(playing ? Colors.CLICK_ACTIVE : (liquidGlass ? Colors.SECONDARY : Colors.CLICK_ICON), alpha);
        for (int i = 0; i < 3; i++) {
            float wave = playing ? (float) (0.35 + 0.65 * (0.5 + 0.5 * Math.sin(t + i * 1.4))) : (i == 1 ? 0.55f : 0.34f);
            float h = Math.max(barW, size * 0.44f * wave);
            float bx = startX + i * (barW + gap);
            RenderUtil.drawRoundedRect(g, bx, centerY - h / 2f, bx + barW, centerY + h / 2f, barW / 2f, color);
        }
    }

    public static String fitText(Font font, String text, float size, float maxWidth) {
        if (text == null || text.isEmpty() || maxWidth <= 0f) return "";
        if (font.width(text, size) <= maxWidth) return text;
        String ellipsis = "...";
        float ellW = font.width(ellipsis, size);
        if (ellW >= maxWidth) return ellipsis;
        int end = text.length();
        while (end > 0 && font.width(text.substring(0, end), size) + ellW > maxWidth) {
            end--;
        }
        return text.substring(0, end).stripTrailing() + ellipsis;
    }
}
