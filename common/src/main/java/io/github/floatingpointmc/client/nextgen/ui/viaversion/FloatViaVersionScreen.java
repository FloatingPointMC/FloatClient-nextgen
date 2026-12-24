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

package io.github.floatingpointmc.client.nextgen.ui.viaversion;

import com.mojang.blaze3d.Blaze3D;
import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.component.impl.AnimatedButton;
import io.github.floatingpointmc.client.nextgen.ui.component.impl.InputField;
import io.github.floatingpointmc.client.nextgen.ui.font.Font;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.font.WrappedText;
import io.github.floatingpointmc.client.nextgen.ui.multiplayer.FloatMultiplayerScreen;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import io.github.floatingpointmc.client.nextgen.viaversion.ViaVersionSupport;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Themed ViaVersion selector (or Modrinth guide when ViaFabricPlus/ViaNeoForgePlus is missing). */
public final class FloatViaVersionScreen extends Screen {
    private static final Identifier BACKGROUND = Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/background.png");
    private static final int MISSING_WIDTH = 460;
    private static final int MISSING_HEIGHT = 276;
    private static final int PICKER_WIDTH = 520;
    private static final int PICKER_HEIGHT = 416;
    private static final int PAD = 24;
    private static final int SEARCH_Y = 58;
    private static final int SEARCH_H = 26;
    private static final int LIST_TOP = 96;
    private static final int LIST_BOTTOM = PICKER_HEIGHT - 64;
    private static final int LIST_HEIGHT = LIST_BOTTOM - LIST_TOP;
    private static final int ROW_H = 36;
    private static final int ROW_GAP = 4;
    private static final int ROW_STRIDE = ROW_H + ROW_GAP;
    private static final int STATUS_OK = 0xFF5AD27D;

    private final Screen parent;
    private final ViaVersionSupport via = FloatClientNextgen.client.getViaVersionAccessor();
    private final boolean installed;
    private final int panelWidth;
    private final int panelHeight;
    private final Spring entrance = new Spring(0);
    private final Spring scrollSpring = new Spring(0);
    private final List<Control> controls = new ArrayList<>();
    private final List<ViaVersionSupport.ProtocolEntry> allVersions = new ArrayList<>();
    private final List<ViaVersionSupport.ProtocolEntry> filtered = new ArrayList<>();

    private InputField searchField;
    private boolean showSnapshots;
    private boolean versionChanged;
    private long copiedAtMs;
    private String activeId = "";
    private String activeName = "";
    private @Nullable String lastClickedId;
    private int scroll;
    private int displayScroll;
    private int maxScroll;

    private record Control(AnimatedButton button, int x, int y) {}

    public FloatViaVersionScreen(Screen parent) {
        super(Component.literal(LanguageManager.get("viaversion.title")));
        this.parent = parent;
        this.installed = via.hasViaVersion();
        this.panelWidth = installed ? PICKER_WIDTH : MISSING_WIDTH;
        this.panelHeight = installed ? PICKER_HEIGHT : MISSING_HEIGHT;
    }

    @Override
    protected void init() {
        if (installed) {
            if (allVersions.isEmpty()) {
                allVersions.addAll(via.availableVersions());
            }
            activeId = via.targetVersionId();
            activeName = via.targetVersionName();
            if (searchField == null) {
                searchField = new InputField("viaversion.search", panelWidth - PAD * 2, SEARCH_H, 64, _ -> true);
                searchField.setResponder(_ -> {
                    applyFilter();
                    rebuildControls();
                });
            }
            applyFilter();
            scrollToActive();
        }
        rebuildControls();
    }

    private void applyFilter() {
        String query = searchField == null ? "" : searchField.getValue().strip().toLowerCase(Locale.ROOT);
        filtered.clear();
        for (ViaVersionSupport.ProtocolEntry entry : allVersions) {
            if (entry.autoDetect()) {
                if (query.isEmpty() || "auto detect".contains(query) || entry.name().toLowerCase(Locale.ROOT).contains(query)) {
                    filtered.add(entry);
                }
                continue;
            }
            if (entry.snapshot() && !showSnapshots && query.isEmpty()) continue;
            if (query.isEmpty()
                    || entry.name().toLowerCase(Locale.ROOT).contains(query)
                    || String.valueOf(entry.protocol()).contains(query)) {
                filtered.add(entry);
            }
        }
        int contentHeight = Math.max(0, filtered.size() * ROW_STRIDE - ROW_GAP);
        maxScroll = Math.max(0, contentHeight - LIST_HEIGHT);
        scroll = Math.clamp(scroll, 0, maxScroll);
    }

    private void scrollToActive() {
        for (int i = 0; i < filtered.size(); i++) {
            if (filtered.get(i).id().equals(activeId)) {
                int top = i * ROW_STRIDE;
                int bottom = top + ROW_H;
                if (top < scroll) scroll = top;
                else if (bottom > scroll + LIST_HEIGHT) scroll = bottom - LIST_HEIGHT;
                scroll = Math.clamp(scroll, 0, maxScroll);
                return;
            }
        }
    }

    private boolean isAutoActive() {
        for (ViaVersionSupport.ProtocolEntry entry : allVersions) {
            if (entry.autoDetect()) return entry.id().equals(activeId);
        }
        return false;
    }

    private void selectVersion(ViaVersionSupport.ProtocolEntry entry) {
        if (entry.id().equals(activeId)) return;
        via.setTargetVersion(entry.id());
        activeId = via.targetVersionId();
        activeName = via.targetVersionName();
        versionChanged = true;
        rebuildControls();
    }

    private void resetAutoDetect() {
        for (ViaVersionSupport.ProtocolEntry entry : allVersions) {
            if (entry.autoDetect()) {
                selectVersion(entry);
                scrollToActive();
                return;
            }
        }
    }

    private void rebuildControls() {
        controls.clear();
        int footerY = panelHeight - 44;
        controls.add(new Control(new AnimatedButton("gui.back", 92, 28, false, this::onClose), PAD, footerY));

        if (!installed) {
            int openW = 122;
            int copyW = 92;
            int right = panelWidth - PAD;
            right -= openW;
            controls.add(new Control(new AnimatedButton("viaversion.open_modrinth", openW, 28, true,
                    () -> Blaze3D.openUri(URI.create(via.viaModrinthUrl()))), right, footerY));
            right -= 8 + copyW;
            controls.add(new Control(new AnimatedButton("viaversion.copy_link", copyW, 28, false, () -> {
                minecraft.keyboardHandler.setClipboard(via.viaModrinthUrl());
                copiedAtMs = Util.getMillis();
            }), right, footerY));
            return;
        }

        // Header actions
        int hRight = panelWidth - PAD;
        int snapW = 82;
        hRight -= snapW;
        controls.add(new Control(new AnimatedButton("viaversion.snapshots", snapW, 26, showSnapshots, () -> {
            showSnapshots = !showSnapshots;
            applyFilter();
            scrollToActive();
            rebuildControls();
        }), hRight, 20));
        if (via.supportsNativeSettings()) {
            hRight -= 6;
            int setW = 74;
            hRight -= setW;
            controls.add(new Control(new AnimatedButton("viaversion.settings", setW, 26, false,
                    () -> via.openNativeSettings(this)), hRight, 20));
        }

        // Footer actions
        int fRight = panelWidth - PAD;
        int doneW = 84;
        fRight -= doneW;
        controls.add(new Control(new AnimatedButton("viaversion.done", doneW, 28, true, this::onClose), fRight, footerY));
        if (!isAutoActive()) {
            fRight -= 8;
            int autoW = 98;
            fRight -= autoW;
            controls.add(new Control(new AnimatedButton("viaversion.auto", autoW, 28, false, this::resetAutoDetect),
                    fRight, footerY));
        }
    }

    private float panelScale() {
        return Math.min(1f, Math.min(Math.max(1, width - 20f) / panelWidth, Math.max(1, height - 20f) / panelHeight));
    }

    private float panelLeft() {
        return (width - panelWidth * panelScale()) / 2f;
    }

    private float panelTop() {
        return (height - panelHeight * panelScale()) / 2f;
    }

    @Override
    public void extractRenderState(@NotNull GuiGraphicsExtractor graphics) {
        if (minecraft.level == null) {
            RenderUtil.drawImage(graphics, BACKGROUND, 0, 0, width, height);
            graphics.fill(0, 0, width, height, 0x660A0A10);
        } else {
            graphics.fill(0, 0, width, height, 0x550A0A10);
        }

        float progress = Math.clamp(entrance.approach(1f), 0f, 1f);
        float scale = panelScale();
        float lift = (1f - progress) * 8f;
        int alpha = Math.round(255 * progress);
        int mouseX = (int) ((graphics.mouseX() - panelLeft()) / scale);
        int mouseY = (int) ((graphics.mouseY() - panelTop() - lift) / scale);

        displayScroll = installed ? Math.clamp(Math.round(scrollSpring.approach(scroll)), 0, maxScroll) : 0;

        graphics.pose().pushMatrix();
        graphics.pose().translate(panelLeft(), panelTop() + lift).scale(scale);

        BlurUtil.blurKawase(graphics, 2, 2, RenderUtil.glassMask(graphics, 0, 0, panelWidth, panelHeight, GlassStyle.PANEL, alpha));
        RenderUtil.glass(graphics, 0, 0, panelWidth, panelHeight, GlassStyle.PANEL,
                MathUtil.reAlpha(Colors.PANEL, Math.round((Colors.PANEL >>> 24) * progress)));

        if (installed) {
            drawPicker(graphics, mouseX, mouseY, alpha, progress);
        } else {
            drawMissingGuide(graphics, alpha, progress);
        }

        for (Control control : controls) {
            control.button.draw(graphics, control.x, control.y, mouseX, mouseY);
        }
        graphics.pose().popMatrix();
    }

    private void drawMissingGuide(GuiGraphicsExtractor graphics, int alpha, float progress) {
        FontRegistry.GEIST_BOLD.drawString(graphics, LanguageManager.get("viaversion.title"), 9f, PAD, 20,
                MathUtil.reAlpha(Colors.MENU_TITLE, alpha), false);

        // Status badge
        String badge = LanguageManager.get("viaversion.not_installed");
        float bw = FontRegistry.GEIST.width(badge, 4.2f) + 20f;
        float bh = 18f;
        float bx = panelWidth - PAD - bw;
        float by = 22f;
        RenderUtil.drawRoundedRect(graphics, bx, by, bx + bw, by + bh, bh / 2f,
                MathUtil.reAlpha(Colors.INSET, Math.round(alpha * 0.72f)));
        RenderUtil.drawRoundedOutline(graphics, bx, by, bx + bw, by + bh, bh / 2f, 0.75f,
                MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * progress)));
        RenderUtil.drawRoundedRect(graphics, bx + 7, by + 6.5f, bx + 12, by + 11.5f, 2.5f,
                MathUtil.reAlpha(Colors.CLICK_ICON, alpha));
        FontRegistry.GEIST.drawString(graphics, badge, 4.2f, bx + 15f,
                by + (bh - FontRegistry.GEIST.height(badge, 4.2f)) / 2f,
                MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);

        // Info card
        int cardTop = 64;
        int cardBottom = panelHeight - 78;
        RenderUtil.drawRoundedRect(graphics, PAD, cardTop, panelWidth - PAD, cardBottom,
                GlassStyle.CONTROL, MathUtil.reAlpha(Colors.INSET, Math.round((Colors.INSET >>> 24) * progress)));
        String desc = LanguageManager.get("viaversion.missing.desc").formatted(via.viaModName());
        WrappedText wrapped = WrappedText.of(FontRegistry.GEIST, desc, 5.2f, panelWidth - PAD * 2f - 28f);
        wrapped.draw(graphics, PAD + 14, cardTop + 16, MathUtil.reAlpha(Colors.SECONDARY, alpha));

        // URL inset strip
        int urlTop = cardBottom - 40;
        int urlBottom = cardBottom - 14;
        RenderUtil.drawRoundedRect(graphics, PAD + 14, urlTop, panelWidth - PAD - 14, urlBottom,
                GlassStyle.SMALL, MathUtil.reAlpha(Colors.CONTROL, Math.round(alpha * 0.65f)));
        String url = via.viaModrinthUrl();
        FontRegistry.GEIST.drawString(graphics, fitText(FontRegistry.GEIST, url, 4.5f, panelWidth - PAD * 2f - 44f),
                4.5f, PAD + 22, urlTop + (26f - FontRegistry.GEIST.height(url, 4.5f)) / 2f,
                MathUtil.reAlpha(Colors.CLICK_ACTIVE, alpha), false);

        if (copiedAtMs > 0 && Util.getMillis() - copiedAtMs < 2500L) {
            String copied = LanguageManager.get("viaversion.link_copied");
            FontRegistry.GEIST.drawString(graphics, copied, 4.4f, PAD, panelHeight - 70,
                    MathUtil.reAlpha(STATUS_OK, alpha), false);
        }

        graphics.fill(PAD, panelHeight - 56, panelWidth - PAD, panelHeight - 55,
                MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * progress)));
    }

    private void drawPicker(GuiGraphicsExtractor graphics, int mouseX, int mouseY, int alpha, float progress) {
        FontRegistry.GEIST_BOLD.drawString(graphics, LanguageManager.get("viaversion.title"), 9f, PAD, 17,
                MathUtil.reAlpha(Colors.MENU_TITLE, alpha), false);
        String sub = LanguageManager.get("viaversion.subtitle.active").formatted(activeName.isEmpty() ? "-" : activeName);
        FontRegistry.GEIST.drawString(graphics, sub, 4.5f, PAD, 38,
                MathUtil.reAlpha(Colors.CLICK_ACTIVE, alpha), false);

        searchField.draw(graphics, PAD, SEARCH_Y, mouseX, mouseY);

        if (filtered.isEmpty()) {
            String empty = LanguageManager.get("viaversion.no_match");
            WrappedText wrapped = WrappedText.of(FontRegistry.GEIST, empty, 5.2f, panelWidth - PAD * 3f);
            wrapped.draw(graphics, (panelWidth - wrapped.width()) / 2f,
                    LIST_TOP + (LIST_HEIGHT - wrapped.height()) / 2f, MathUtil.reAlpha(Colors.MENU_CAPTION, alpha));
        } else {
            graphics.enableScissor(PAD, LIST_TOP, panelWidth - PAD, LIST_BOTTOM);
            try {
                int listRight = panelWidth - PAD - (maxScroll > 0 ? 8 : 0);
                for (int i = 0; i < filtered.size(); i++) {
                    int rowY = LIST_TOP + i * ROW_STRIDE - displayScroll;
                    if (rowY + ROW_H < LIST_TOP) continue;
                    if (rowY > LIST_BOTTOM) break;
                    drawVersionRow(graphics, filtered.get(i), PAD, rowY, listRight, mouseX, mouseY, alpha);
                }
            } finally {
                graphics.disableScissor();
            }
            if (maxScroll > 0) {
                float trackH = LIST_HEIGHT;
                float thumbH = Math.max(20f, trackH * trackH / (trackH + maxScroll));
                float thumbTop = LIST_TOP + (trackH - thumbH) * displayScroll / maxScroll;
                RenderUtil.drawRoundedRect(graphics, panelWidth - PAD - 3, thumbTop, panelWidth - PAD - 1,
                        thumbTop + thumbH, 1f, MathUtil.reAlpha(Colors.SECONDARY, Math.round(alpha * 0.4f)));
            }
        }

        graphics.fill(PAD, panelHeight - 56, panelWidth - PAD, panelHeight - 55,
                MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * progress)));
    }

    private void drawVersionRow(GuiGraphicsExtractor graphics, ViaVersionSupport.ProtocolEntry entry,
                                int left, int top, int right, int mouseX, int mouseY, int alpha) {
        boolean isActive = entry.id().equals(activeId);
        boolean hovered = mouseY >= LIST_TOP && mouseY <= LIST_BOTTOM
                && MathUtil.isHovered(left, top, right, top + ROW_H, mouseX, mouseY);
        int fill = isActive ? Colors.ROW_CURRENT : hovered ? Colors.ROW_HOVER : Colors.INSET;
        RenderUtil.drawRoundedRect(graphics, left, top, right, top + ROW_H, GlassStyle.CONTROL,
                MathUtil.reAlpha(fill, Math.round((fill >>> 24) * (alpha / 255f))));
        if (isActive) {
            RenderUtil.drawRoundedRect(graphics, left + 2, top + 8, left + 4, top + ROW_H - 8, 1f,
                    MathUtil.reAlpha(Colors.CLICK_ACTIVE, alpha));
        }

        float nameX = left + 12f;
        float nameY = top + (ROW_H - FontRegistry.GEIST_BOLD.height(entry.name(), 5.6f)) / 2f;
        FontRegistry.GEIST_BOLD.drawString(graphics, entry.name(), 5.6f, nameX, nameY,
                MathUtil.reAlpha(isActive ? Colors.PRIMARY : Colors.SECONDARY, alpha), false);

        if (entry.autoDetect() || entry.snapshot()) {
            String badge = LanguageManager.get(entry.autoDetect() ? "viaversion.auto_badge" : "viaversion.snapshot_badge");
            float bw = FontRegistry.GEIST.width(badge, 3.2f) + 10f;
            float bx = nameX + FontRegistry.GEIST_BOLD.width(entry.name(), 5.6f) + 8f;
            float by = top + (ROW_H - 11f) / 2f;
            RenderUtil.drawRoundedRect(graphics, bx, by, bx + bw, by + 11f, 5.5f,
                    MathUtil.reAlpha(entry.autoDetect() ? Colors.MAIN_THEME : Colors.CONTROL, Math.round(alpha * 0.72f)));
            FontRegistry.GEIST.drawString(graphics, badge, 3.2f, bx + 5f,
                    by + (11f - FontRegistry.GEIST.height(badge, 3.2f)) / 2f,
                    MathUtil.reAlpha(entry.autoDetect() ? Colors.PRIMARY : Colors.MENU_CAPTION, alpha), false);
        }

        float rightCursor = right - 12f;
        if (isActive) {
            String activeLabel = LanguageManager.get("viaversion.active_badge");
            float aw = FontRegistry.GEIST_BOLD.width(activeLabel, 4.3f);
            rightCursor -= aw;
            FontRegistry.GEIST_BOLD.drawString(graphics, activeLabel, 4.3f, rightCursor,
                    top + (ROW_H - FontRegistry.GEIST_BOLD.height(activeLabel, 4.3f)) / 2f,
                    MathUtil.reAlpha(Colors.CLICK_ACTIVE, alpha), false);
            rightCursor -= 10f;
        }
        if (!entry.autoDetect() && entry.protocol() >= 0) {
            String proto = LanguageManager.get("viaversion.protocol").formatted(entry.protocol());
            float pw = FontRegistry.GEIST.width(proto, 4.3f);
            FontRegistry.GEIST.drawString(graphics, proto, 4.3f, rightCursor - pw,
                    top + (ROW_H - FontRegistry.GEIST.height(proto, 4.3f)) / 2f,
                    MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);
        }
    }

    private static String fitText(Font font, String text, float size, float maxWidth) {
        if (font.width(text, size) <= maxWidth) return text;
        String ellipsis = "...";
        int end = text.length();
        while (end > 0 && font.width(text.substring(0, end) + ellipsis, size) > maxWidth) {
            end--;
        }
        return text.substring(0, end) + ellipsis;
    }

    @Override
    public boolean mouseClicked(@NotNull MouseButtonEvent event, boolean doubleClick) {
        if (!event.isLeftMouse()) return false;
        float scale = panelScale();
        double mx = (event.x() - panelLeft()) / scale;
        double my = (event.y() - panelTop()) / scale;

        if (installed) {
            searchField.click(PAD, SEARCH_Y, mx, my, doubleClick);
            if (searchField.isFocused()) return true;

            int listRight = panelWidth - PAD - (maxScroll > 0 ? 8 : 0);
            if (mx >= PAD && mx <= listRight && my >= LIST_TOP && my <= LIST_BOTTOM) {
                for (int i = 0; i < filtered.size(); i++) {
                    int rowY = LIST_TOP + i * ROW_STRIDE - displayScroll;
                    if (my >= rowY && my <= rowY + ROW_H) {
                        ViaVersionSupport.ProtocolEntry clicked = filtered.get(i);
                        boolean repeat = doubleClick && clicked.id().equals(lastClickedId);
                        selectVersion(clicked);
                        lastClickedId = clicked.id();
                        if (repeat) onClose();
                        return true;
                    }
                }
            }
        }
        lastClickedId = null;
        for (Control control : List.copyOf(controls)) {
            control.button.click(control.x, control.y, mx, my);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(@NotNull MouseButtonEvent event, double dx, double dy) {
        if (installed && searchField.isFocused() && event.isLeftMouse()) {
            searchField.drag(PAD, (event.x() - panelLeft()) / panelScale());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (installed && maxScroll > 0) {
            scroll = Math.clamp(scroll - (int) Math.round(scrollY * 28), 0, maxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(@NotNull KeyEvent event) {
        if (installed && searchField.isFocused()) {
            if (event.isEscape()) {
                searchField.setFocused(false);
                return true;
            }
            if (event.isUp() || event.isDown()) {
                searchField.setFocused(false);
                moveSelection(event.isDown() ? 1 : -1);
                return true;
            }
            if (event.isConfirmation()) {
                onClose();
                return true;
            }
            return searchField.keyPressed(event);
        }
        if (installed && (event.isUp() || event.isDown())) {
            moveSelection(event.isDown() ? 1 : -1);
            return true;
        }
        if (event.isConfirmation() && installed) {
            onClose();
            return true;
        }
        if (event.isEscape()) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    private void moveSelection(int delta) {
        if (filtered.isEmpty()) return;
        int idx = 0;
        for (int i = 0; i < filtered.size(); i++) {
            if (filtered.get(i).id().equals(activeId)) {
                idx = i;
                break;
            }
        }
        int next = Math.clamp(idx + delta, 0, filtered.size() - 1);
        selectVersion(filtered.get(next));
        scrollToActive();
    }

    @Override
    public boolean charTyped(@NotNull CharacterEvent event) {
        if (installed && searchField.isFocused()) return searchField.charTyped(event);
        return super.charTyped(event);
    }

    @Override
    public boolean isInputCaptured() {
        return (installed && searchField.isFocused()) || super.isInputCaptured();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return !(installed && searchField.isFocused()) && super.shouldCloseOnEsc();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
        if (versionChanged && parent instanceof FloatMultiplayerScreen multiplayer) {
            multiplayer.refreshPings();
        }
    }
}
