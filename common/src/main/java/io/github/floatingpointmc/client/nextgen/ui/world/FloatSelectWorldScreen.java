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

package io.github.floatingpointmc.client.nextgen.ui.world;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.component.impl.AnimatedButton;
import io.github.floatingpointmc.client.nextgen.ui.component.impl.InputField;
import io.github.floatingpointmc.client.nextgen.ui.font.Font;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.font.WrappedText;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.LevelStorageException;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class FloatSelectWorldScreen extends Screen {
    private static final Identifier BACKGROUND = Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/background.png");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final int PANEL_WIDTH = 560;
    private static final int PANEL_HEIGHT = 408;
    private static final int PAD = 24;
    private static final int SEARCH_Y = 58;
    private static final int SEARCH_H = 26;
    private static final int LIST_TOP = 96;
    private static final int LIST_BOTTOM = PANEL_HEIGHT - 64;
    private static final int LIST_HEIGHT = LIST_BOTTOM - LIST_TOP;
    private static final int ROW_H = 48;
    private static final int ROW_GAP = 4;
    private static final int ROW_STRIDE = ROW_H + ROW_GAP;
    private static final int DANGER_COLOR = 0xFFFF8A9B;

    private final Screen parent;
    private final Spring entrance = new Spring(0);
    private final Spring scrollSpring = new Spring(0);
    private final List<Control> controls = new ArrayList<>();
    private final List<LevelSummary> allWorlds = new ArrayList<>();
    private final List<LevelSummary> filtered = new ArrayList<>();
    private final Map<String, IconEntry> icons = new HashMap<>();

    private InputField searchField;
    private View view = View.LIST;
    private boolean loading = true;
    private @Nullable String errorMessage;
    private @Nullable String selectedId;
    private @Nullable String lastClickedId;
    private int scroll;
    private int displayScroll;
    private int maxScroll;

    private enum View { LIST, DELETE_CONFIRM }

    private record Control(AnimatedButton button, int x, int y) {}

    private static final class IconEntry {
        final FaviconTexture texture;
        final boolean hasImage;

        IconEntry(FaviconTexture texture, boolean hasImage) {
            this.texture = texture;
            this.hasImage = hasImage;
        }
    }

    public FloatSelectWorldScreen(Screen parent) {
        super(Component.literal(LanguageManager.get("world.title")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (searchField == null) {
            searchField = new InputField("world.search", PANEL_WIDTH - PAD * 2, SEARCH_H, 64, _ -> true);
            searchField.setResponder(_ -> {
                applyFilter();
                rebuildControls();
            });
        }
        rebuildControls();
        if (allWorlds.isEmpty() && loading) {
            loadWorlds();
        }
    }

    private void loadWorlds() {
        loading = true;
        errorMessage = null;
        LevelStorageSource source = minecraft.getLevelSource();
        try {
            LevelStorageSource.LevelCandidates candidates = source.findLevelCandidates();
            source.loadLevelSummaries(candidates).whenComplete((summaries, failure) -> minecraft.execute(() -> {
                loading = false;
                if (failure != null) {
                    errorMessage = failure.getMessage();
                    allWorlds.clear();
                } else {
                    allWorlds.clear();
                    allWorlds.addAll(summaries);
                    Collections.sort(allWorlds);
                }
                applyFilter();
                if (selectedId == null && !filtered.isEmpty()) {
                    selectedId = filtered.getFirst().getLevelId();
                }
                rebuildControls();
            }));
        } catch (LevelStorageException exception) {
            loading = false;
            errorMessage = exception.getMessage();
            rebuildControls();
        }
    }

    private void applyFilter() {
        String query = searchField == null ? "" : searchField.getValue().strip().toLowerCase(Locale.ROOT);
        filtered.clear();
        for (LevelSummary summary : allWorlds) {
            if (query.isEmpty()
                    || summary.getLevelName().toLowerCase(Locale.ROOT).contains(query)
                    || summary.getLevelId().toLowerCase(Locale.ROOT).contains(query)) {
                filtered.add(summary);
            }
        }
        if (selectedId != null && filtered.stream().noneMatch(s -> s.getLevelId().equals(selectedId))) {
            selectedId = filtered.isEmpty() ? null : filtered.getFirst().getLevelId();
        }
        updateScrollBounds();
    }

    private void updateScrollBounds() {
        int contentHeight = Math.max(0, filtered.size() * ROW_STRIDE - ROW_GAP);
        maxScroll = Math.max(0, contentHeight - LIST_HEIGHT);
        scroll = Math.clamp(scroll, 0, maxScroll);
    }

    private @Nullable LevelSummary selectedSummary() {
        if (selectedId == null) return null;
        for (LevelSummary summary : filtered) {
            if (summary.getLevelId().equals(selectedId)) return summary;
        }
        return null;
    }

    private void rebuildControls() {
        controls.clear();
        if (view == View.DELETE_CONFIRM) {
            int centerY = PANEL_HEIGHT - 120;
            controls.add(new Control(new AnimatedButton("gui.cancel", 116, 30, false, () -> {
                view = View.LIST;
                rebuildControls();
            }), PANEL_WIDTH / 2 - 122, centerY));
            controls.add(new Control(new AnimatedButton("world.delete.confirm", 132, 30, true, this::confirmDelete),
                    PANEL_WIDTH / 2 + 6, centerY));
            return;
        }

        // Header action
        int newW = 98;
        controls.add(new Control(new AnimatedButton("world.new", newW, 26, true, this::createWorld),
                PANEL_WIDTH - PAD - newW, 20));

        // Footer actions
        int footerY = PANEL_HEIGHT - 44;
        controls.add(new Control(new AnimatedButton("gui.back", 96, 28, false, this::onClose), PAD, footerY));

        LevelSummary sel = selectedSummary();
        if (sel != null) {
            int right = PANEL_WIDTH - PAD;
            if (sel.primaryActionActive()) {
                int playW = 96;
                right -= playW;
                controls.add(new Control(new AnimatedButton("world.play", playW, 28, true, () -> playWorld(sel)),
                        right, footerY));
                right -= 8;
            }
            if (sel.canDelete()) {
                int delW = 74;
                right -= delW;
                controls.add(new Control(new AnimatedButton("world.delete", delW, 28, false, () -> {
                    view = View.DELETE_CONFIRM;
                    rebuildControls();
                }), right, footerY));
                right -= 8;
            }
            if (sel.canEdit()) {
                int editW = 68;
                right -= editW;
                controls.add(new Control(new AnimatedButton("world.edit", editW, 28, false, () -> editWorld(sel)),
                        right, footerY));
            }
        }
    }

    private void createWorld() {
        CreateWorldScreen.openFresh(minecraft, () -> minecraft.gui.setScreen(new FloatSelectWorldScreen(parent)));
    }

    private void playWorld(LevelSummary summary) {
        if (!summary.primaryActionActive()) return;
        minecraft.createWorldOpenFlows().openWorld(summary.getLevelId(),
                () -> minecraft.gui.setScreen(new FloatSelectWorldScreen(parent)));
    }

    private void editWorld(LevelSummary summary) {
        if (!summary.canEdit()) return;
        try {
            LevelStorageSource.LevelStorageAccess access = minecraft.getLevelSource().validateAndCreateAccess(summary.getLevelId());
            minecraft.gui.setScreen(EditWorldScreen.create(minecraft, access, _ -> {
                access.safeClose();
                minecraft.gui.setScreen(new FloatSelectWorldScreen(parent));
            }));
        } catch (Exception exception) {
            errorMessage = exception.getMessage();
        }
    }

    private void confirmDelete() {
        LevelSummary summary = selectedSummary();
        view = View.LIST;
        if (summary != null && summary.canDelete()) {
            try (LevelStorageSource.LevelStorageAccess access = minecraft.getLevelSource().validateAndCreateAccess(summary.getLevelId())) {
                access.deleteLevel();
            } catch (Exception exception) {
                errorMessage = exception.getMessage();
            }
            selectedId = null;
            closeIcon(summary.getLevelId());
            loadWorlds();
        }
        rebuildControls();
    }

    private @Nullable IconEntry iconFor(LevelSummary summary) {
        String id = summary.getLevelId();
        IconEntry existing = icons.get(id);
        if (existing != null) return existing;

        FaviconTexture texture = FaviconTexture.forWorld(minecraft.getTextureManager(), id);
        boolean loaded = false;
        Path path = summary.getIcon();
        if (path != null && Files.isRegularFile(path)) {
            try (InputStream stream = Files.newInputStream(path)) {
                texture.upload(NativeImage.read(stream));
                loaded = true;
            } catch (IOException | RuntimeException ignored) {
                texture.clear();
            }
        }
        IconEntry entry = new IconEntry(texture, loaded);
        icons.put(id, entry);
        return entry;
    }

    private void closeIcon(String id) {
        IconEntry entry = icons.remove(id);
        if (entry != null) entry.texture.close();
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
        RenderUtil.drawImage(graphics, BACKGROUND, 0, 0, width, height);
        graphics.fill(0, 0, width, height, 0x660A0A10);

        float progress = Math.clamp(entrance.approach(1f), 0f, 1f);
        float scale = panelScale();
        float lift = (1f - progress) * 8f;
        int alpha = Math.round(255 * progress);
        int mouseX = (int) ((graphics.mouseX() - panelLeft()) / scale);
        int mouseY = (int) ((graphics.mouseY() - panelTop() - lift) / scale);

        displayScroll = Math.clamp(Math.round(scrollSpring.approach(scroll)), 0, maxScroll);

        graphics.pose().pushMatrix();
        graphics.pose().translate(panelLeft(), panelTop() + lift).scale(scale);

        BlurUtil.liquidGlassPanel(graphics, RenderUtil.glassMask(graphics, 0, 0, PANEL_WIDTH, PANEL_HEIGHT, GlassStyle.PANEL, alpha));
        RenderUtil.glass(graphics, 0, 0, PANEL_WIDTH, PANEL_HEIGHT, GlassStyle.PANEL,
                MathUtil.reAlpha(Colors.PANEL, Math.round((Colors.PANEL >>> 24) * progress)));

        if (view == View.DELETE_CONFIRM) {
            drawDeleteConfirm(graphics, alpha);
        } else {
            drawListView(graphics, mouseX, mouseY, alpha, progress);
        }

        for (Control control : controls) {
            control.button.draw(graphics, control.x, control.y, mouseX, mouseY);
        }
        graphics.pose().popMatrix();
    }

    private void drawListView(GuiGraphicsExtractor graphics, int mouseX, int mouseY, int alpha, float progress) {
        // Header
        FontRegistry.GEIST_BOLD.drawString(graphics, LanguageManager.get("world.title"), 9f, PAD, 17,
                MathUtil.reAlpha(Colors.MENU_TITLE, alpha), false);
        String countText = allWorlds.size() == 1
                ? LanguageManager.get("world.count.one")
                : LanguageManager.get("world.count").formatted(allWorlds.size());
        if (!loading) {
            FontRegistry.GEIST.drawString(graphics, countText, 4.4f, PAD, 38,
                    MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);
        }

        // Search input
        searchField.draw(graphics, PAD, SEARCH_Y, mouseX, mouseY);

        // World list area
        if (loading) {
            drawCenteredMessage(graphics, LanguageManager.get("world.loading"), Colors.MENU_CAPTION, alpha);
        } else if (errorMessage != null && filtered.isEmpty()) {
            drawCenteredMessage(graphics, errorMessage, DANGER_COLOR, alpha);
        } else if (filtered.isEmpty()) {
            String key = allWorlds.isEmpty() ? "world.empty" : "world.no_match";
            drawCenteredMessage(graphics, LanguageManager.get(key), Colors.MENU_CAPTION, alpha);
        } else {
            graphics.enableScissor(PAD, LIST_TOP, PANEL_WIDTH - PAD, LIST_BOTTOM);
            try {
                int listRight = PANEL_WIDTH - PAD - (maxScroll > 0 ? 8 : 0);
                for (int i = 0; i < filtered.size(); i++) {
                    int rowY = LIST_TOP + i * ROW_STRIDE - displayScroll;
                    if (rowY + ROW_H < LIST_TOP) continue;
                    if (rowY > LIST_BOTTOM) break;
                    drawWorldRow(graphics, filtered.get(i), PAD, rowY, listRight, mouseX, mouseY, alpha);
                }
            } finally {
                graphics.disableScissor();
            }
            if (maxScroll > 0) {
                float trackH = LIST_HEIGHT;
                float thumbH = Math.max(20f, trackH * trackH / (trackH + maxScroll));
                float thumbTop = LIST_TOP + (trackH - thumbH) * displayScroll / maxScroll;
                RenderUtil.drawRoundedRect(graphics, PANEL_WIDTH - PAD - 3, thumbTop, PANEL_WIDTH - PAD - 1,
                        thumbTop + thumbH, 1f, MathUtil.reAlpha(Colors.SECONDARY, Math.round(alpha * 0.4f)));
            }
        }

        // Footer divider & hint
        graphics.fill(PAD, PANEL_HEIGHT - 56, PANEL_WIDTH - PAD, PANEL_HEIGHT - 55,
                MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * progress)));
        FontRegistry.GEIST.drawString(graphics, LanguageManager.get("world.notice"), 4.2f, PAD + 108,
                PANEL_HEIGHT - 30 - FontRegistry.GEIST.height("Ag", 4.2f) / 2f,
                MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);
    }

    private void drawWorldRow(GuiGraphicsExtractor graphics, LevelSummary summary, int left, int top, int right,
                              int mouseX, int mouseY, int alpha) {
        boolean selected = summary.getLevelId().equals(selectedId);
        boolean hovered = mouseY >= LIST_TOP && mouseY <= LIST_BOTTOM
                && MathUtil.isHovered(left, top, right, top + ROW_H, mouseX, mouseY);
        int fill = selected ? Colors.ROW_CURRENT : hovered ? Colors.ROW_HOVER : Colors.INSET;
        RenderUtil.drawRoundedRect(graphics, left, top, right, top + ROW_H, GlassStyle.CONTROL,
                MathUtil.reAlpha(fill, Math.round((fill >>> 24) * (alpha / 255f))));
        if (selected) {
            RenderUtil.drawRoundedRect(graphics, left + 2, top + 10, left + 4, top + ROW_H - 10, 1f,
                    MathUtil.reAlpha(Colors.CLICK_ACTIVE, alpha));
        }

        // 32x32 icon or placeholder
        int ix = left + 10;
        int iy = top + (ROW_H - 32) / 2;
        IconEntry icon = iconFor(summary);
        if (icon != null && icon.hasImage) {
            RenderUtil.drawImage(graphics, icon.texture.textureLocation(), ix, iy, 32, 32,
                    MathUtil.reAlpha(0xFFFFFF, alpha));
        } else {
            RenderUtil.drawRoundedRect(graphics, ix, iy, ix + 32, iy + 32, GlassStyle.SMALL,
                    MathUtil.reAlpha(Colors.CONTROL, alpha));
            String initial = summary.getLevelName().isEmpty() ? "W"
                    : summary.getLevelName().substring(0, 1).toUpperCase(Locale.ROOT);
            float tw = FontRegistry.GEIST_BOLD.width(initial, 7f);
            float th = FontRegistry.GEIST_BOLD.height(initial, 7f);
            FontRegistry.GEIST_BOLD.drawString(graphics, initial, 7f, ix + (32 - tw) / 2f, iy + (32 - th) / 2f,
                    MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);
        }

        // Name & metadata
        float textX = ix + 42f;
        float maxTextW = right - textX - 12f;
        String name = fitText(FontRegistry.GEIST_BOLD, summary.getLevelName(), 6.0f, maxTextW);
        FontRegistry.GEIST_BOLD.drawString(graphics, name, 6.0f, textX, top + 10,
                MathUtil.reAlpha(selected ? Colors.PRIMARY : Colors.SECONDARY, alpha), false);

        String mode = summary.isHardcore()
                ? LanguageManager.get("world.hardcore")
                : summary.getGameMode().getShortDisplayName().getString();
        String version = summary.getWorldVersionName().getString();
        long played = summary.getLastPlayed();
        String date = played > 0 ? DATE_FORMAT.format(LocalDateTime.ofInstant(Instant.ofEpochMilli(played), ZoneId.systemDefault())) : "";
        String meta = date.isEmpty() ? mode + "  ·  " + version : mode + "  ·  " + version + "  ·  " + date;
        if (summary.isLocked()) meta += "  ·  " + LanguageManager.get("world.locked");
        else if (!summary.isCompatible()) meta += "  ·  " + LanguageManager.get("world.incompatible");
        int metaColor = summary.isHardcore() ? DANGER_COLOR : Colors.MENU_CAPTION;
        FontRegistry.GEIST.drawString(graphics, fitText(FontRegistry.GEIST, meta, 4.4f, maxTextW), 4.4f,
                textX, top + 27, MathUtil.reAlpha(metaColor, alpha), false);
    }

    private void drawDeleteConfirm(GuiGraphicsExtractor graphics, int alpha) {
        LevelSummary sel = selectedSummary();
        String title = LanguageManager.get("world.delete.title");
        String name = sel == null ? "" : sel.getLevelName();
        String prompt = LanguageManager.get("world.delete.prompt").formatted(name);
        WrappedText wrapped = WrappedText.of(FontRegistry.GEIST, prompt, 5.6f, PANEL_WIDTH - PAD * 4f);

        float tw = FontRegistry.GEIST_BOLD.width(title, 9.5f);
        FontRegistry.GEIST_BOLD.drawString(graphics, title, 9.5f, (PANEL_WIDTH - tw) / 2f, 128,
                MathUtil.reAlpha(Colors.MENU_TITLE, alpha), false);
        wrapped.draw(graphics, (PANEL_WIDTH - wrapped.width()) / 2f, 174,
                MathUtil.reAlpha(Colors.SECONDARY, alpha));
    }

    private void drawCenteredMessage(GuiGraphicsExtractor graphics, String text, int color, int alpha) {
        WrappedText wrapped = WrappedText.of(FontRegistry.GEIST, text, 5.2f, PANEL_WIDTH - PAD * 3f);
        wrapped.draw(graphics, (PANEL_WIDTH - wrapped.width()) / 2f,
                LIST_TOP + (LIST_HEIGHT - wrapped.height()) / 2f, MathUtil.reAlpha(color, alpha));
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

    private void ensureSelectedVisible() {
        int idx = -1;
        for (int i = 0; i < filtered.size(); i++) {
            if (filtered.get(i).getLevelId().equals(selectedId)) {
                idx = i;
                break;
            }
        }
        if (idx < 0) return;
        int rowTop = idx * ROW_STRIDE;
        int rowBottom = rowTop + ROW_H;
        if (rowTop < scroll) scroll = rowTop;
        else if (rowBottom > scroll + LIST_HEIGHT) scroll = rowBottom - LIST_HEIGHT;
        scroll = Math.clamp(scroll, 0, maxScroll);
    }

    @Override
    public boolean mouseClicked(@NotNull MouseButtonEvent event, boolean doubleClick) {
        if (!event.isLeftMouse()) return false;
        float scale = panelScale();
        double mx = (event.x() - panelLeft()) / scale;
        double my = (event.y() - panelTop()) / scale;

        if (view == View.LIST) {
            searchField.click(PAD, SEARCH_Y, mx, my, doubleClick);
            if (searchField.isFocused()) return true;

            int listRight = PANEL_WIDTH - PAD - (maxScroll > 0 ? 8 : 0);
            if (mx >= PAD && mx <= listRight && my >= LIST_TOP && my <= LIST_BOTTOM) {
                for (int i = 0; i < filtered.size(); i++) {
                    int rowY = LIST_TOP + i * ROW_STRIDE - displayScroll;
                    if (my >= rowY && my <= rowY + ROW_H) {
                        LevelSummary clicked = filtered.get(i);
                        boolean repeat = doubleClick && clicked.getLevelId().equals(lastClickedId);
                        selectedId = clicked.getLevelId();
                        lastClickedId = selectedId;
                        rebuildControls();
                        if (repeat && clicked.primaryActionActive()) {
                            playWorld(clicked);
                        }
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
        if (view == View.LIST && searchField.isFocused() && event.isLeftMouse()) {
            searchField.drag(PAD, (event.x() - panelLeft()) / panelScale());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (view == View.LIST && maxScroll > 0) {
            scroll = Math.clamp(scroll - (int) Math.round(scrollY * 28), 0, maxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(@NotNull KeyEvent event) {
        if (view == View.DELETE_CONFIRM) {
            if (event.isEscape()) {
                view = View.LIST;
                rebuildControls();
                return true;
            }
            if (event.isConfirmation()) {
                confirmDelete();
                return true;
            }
            return super.keyPressed(event);
        }
        if (searchField.isFocused()) {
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
                LevelSummary sel = selectedSummary();
                if (sel != null) playWorld(sel);
                return true;
            }
            return searchField.keyPressed(event);
        }
        if (event.isUp() || event.isDown()) {
            moveSelection(event.isDown() ? 1 : -1);
            return true;
        }
        if (event.isConfirmation()) {
            LevelSummary sel = selectedSummary();
            if (sel != null) playWorld(sel);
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
        int current = 0;
        for (int i = 0; i < filtered.size(); i++) {
            if (filtered.get(i).getLevelId().equals(selectedId)) {
                current = i;
                break;
            }
        }
        int next = Math.clamp(current + delta, 0, filtered.size() - 1);
        selectedId = filtered.get(next).getLevelId();
        ensureSelectedVisible();
        rebuildControls();
    }

    @Override
    public boolean charTyped(@NotNull CharacterEvent event) {
        if (view == View.LIST && searchField.isFocused()) return searchField.charTyped(event);
        return super.charTyped(event);
    }

    @Override
    public boolean isInputCaptured() {
        return (view == View.LIST && searchField.isFocused()) || super.isInputCaptured();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return view == View.LIST && !searchField.isFocused() && super.shouldCloseOnEsc();
    }

    @Override
    public void removed() {
        for (IconEntry entry : icons.values()) {
            entry.texture.close();
        }
        icons.clear();
        super.removed();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
