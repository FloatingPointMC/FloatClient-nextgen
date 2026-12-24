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

package io.github.floatingpointmc.client.nextgen.ui.multiplayer;

import com.mojang.blaze3d.platform.NativeImage;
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
import io.github.floatingpointmc.client.nextgen.ui.viaversion.FloatViaVersionScreen;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import io.github.floatingpointmc.client.nextgen.viaversion.ViaVersionSupport;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.minecraft.util.StringUtil;
import net.minecraft.util.Util;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.UnknownHostException;
import java.util.*;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicInteger;

public final class FloatMultiplayerScreen extends Screen {
    private static final Identifier BACKGROUND = Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/background.png");
    private static final AtomicInteger PINGER_THREAD_ID = new AtomicInteger(1);
    private static final ScheduledThreadPoolExecutor PINGER_POOL = createPingerPool();
    private static final List<Recommended> RECOMMENDED = List.of(
            new Recommended("Hypixel", "mc.hypixel.net"),
            new Recommended("Hypixel Today", "hypixel.today"),
            new Recommended("Rewound", "play.rewound.cc")
    );
    private static final int PANEL_WIDTH = 560;
    private static final int PANEL_HEIGHT = 420;
    private static final int PAD = 24;
    private static final int LIST_TOP = 64;
    private static final int LIST_BOTTOM = PANEL_HEIGHT - 64;
    private static final int LIST_HEIGHT = LIST_BOTTOM - LIST_TOP;
    private static final int SECTION_H = 18;
    private static final int ROW_H = 50;
    private static final int ROW_GAP = 4;
    private static final int PING_GOOD = 0xFF5AD27D;
    private static final int PING_MED = 0xFFE6B450;
    private static final int PING_BAD = 0xFFFF8A9B;

    private final Screen parent;
    private final ServerStatusPinger pinger = new ServerStatusPinger();
    private final Spring entrance = new Spring(0);
    private final Spring scrollSpring = new Spring(0);
    private final List<Control> controls = new ArrayList<>();
    private final List<ListItem> items = new ArrayList<>();
    private final List<Future<?>> pendingPings = new ArrayList<>();
    private final Map<String, IconCache> icons = new HashMap<>();
    private volatile boolean closed;

    private ServerList serverList;
    private final List<ServerEntry> recommendedEntries = new ArrayList<>();
    private final List<ServerEntry> savedEntries = new ArrayList<>();
    private int contentHeight;
    private int scroll;
    private int displayScroll;
    private int maxScroll;

    private View view = View.LIST;
    private @Nullable ServerEntry selected;
    private @Nullable ServerEntry lastClicked;
    private @Nullable ServerEntry editing;
    private InputField nameField;
    private InputField addressField;
    private @Nullable String formError;

    private enum View { LIST, ADD_OR_EDIT, DIRECT_CONNECT, DELETE_CONFIRM }

    private record Recommended(String name, String ip) {}

    private record Control(AnimatedButton button, int x, int y) {}

    private static final class ServerEntry {
        final ServerData data;
        final boolean recommended;
        final int savedIndex;
        final String key;

        ServerEntry(ServerData data, boolean recommended, int savedIndex, String key) {
            this.data = data;
            this.recommended = recommended;
            this.savedIndex = savedIndex;
            this.key = key;
        }
    }

    private static final class ListItem {
        final @Nullable String section;
        final @Nullable ServerEntry entry;
        final int y;
        final int height;

        ListItem(@Nullable String section, @Nullable ServerEntry entry, int y, int height) {
            this.section = section;
            this.entry = entry;
            this.y = y;
            this.height = height;
        }
    }

    private static final class IconCache {
        final FaviconTexture texture;
        byte @Nullable [] lastBytes;
        boolean hasImage;

        IconCache(FaviconTexture texture) {
            this.texture = texture;
        }
    }

    public FloatMultiplayerScreen(Screen parent) {
        super(Component.literal(LanguageManager.get("multiplayer.title")));
        this.parent = parent;
    }

    private static ScheduledThreadPoolExecutor createPingerPool() {
        ScheduledThreadPoolExecutor pool = new ScheduledThreadPoolExecutor(5, runnable -> {
            Thread thread = new Thread(runnable, "Float-Server-Pinger-" + PINGER_THREAD_ID.getAndIncrement());
            thread.setDaemon(true);
            thread.setUncaughtExceptionHandler((_, _) -> {});
            return thread;
        });
        pool.setRemoveOnCancelPolicy(true);
        return pool;
    }

    @Override
    protected void init() {
        closed = false;
        if (serverList == null) {
            serverList = new ServerList(minecraft);
            serverList.load();
            for (int i = 0; i < RECOMMENDED.size(); i++) {
                Recommended rec = RECOMMENDED.get(i);
                ServerData data = new ServerData(rec.name, rec.ip, ServerData.Type.OTHER);
                recommendedEntries.add(new ServerEntry(data, true, -1, "rec_" + i + "_" + rec.ip));
            }
            nameField = new InputField("multiplayer.name.placeholder", PANEL_WIDTH - PAD * 2, 26, 64, _ -> true);
            addressField = new InputField("multiplayer.address.placeholder", PANEL_WIDTH - PAD * 2, 26, 128, _ -> true);
            nameField.setResponder(_ -> formError = null);
            addressField.setResponder(_ -> formError = null);
            rebuildEntries(true);
            refreshPings();
        } else {
            rebuildControls();
        }
    }

    private void rebuildEntries(boolean keepSelection) {
        String prevKey = keepSelection && selected != null ? selected.key : null;
        savedEntries.clear();
        for (int i = 0; i < serverList.size(); i++) {
            ServerData data = serverList.get(i);
            savedEntries.add(new ServerEntry(data, false, i, "srv_" + i + "_" + data.ip));
        }

        items.clear();
        int y = 0;
        items.add(new ListItem(LanguageManager.get("multiplayer.recommended"), null, y, SECTION_H));
        y += SECTION_H;
        for (ServerEntry entry : recommendedEntries) {
            items.add(new ListItem(null, entry, y, ROW_H));
            y += ROW_H + ROW_GAP;
        }
        y += 6;
        items.add(new ListItem(LanguageManager.get("multiplayer.saved"), null, y, SECTION_H));
        y += SECTION_H;
        for (ServerEntry entry : savedEntries) {
            items.add(new ListItem(null, entry, y, ROW_H));
            y += ROW_H + ROW_GAP;
        }
        contentHeight = Math.max(0, y - ROW_GAP);
        maxScroll = Math.max(0, contentHeight - LIST_HEIGHT);
        scroll = Math.clamp(scroll, 0, maxScroll);

        selected = null;
        if (prevKey != null) {
            for (ListItem item : items) {
                if (item.entry != null && item.entry.key.equals(prevKey)) {
                    selected = item.entry;
                    break;
                }
            }
        }
        if (selected == null && !recommendedEntries.isEmpty()) {
            selected = recommendedEntries.getFirst();
        }
        rebuildControls();
    }

    private void cancelPendingPings() {
        for (Future<?> future : pendingPings) {
            future.cancel(true);
        }
        pendingPings.clear();
        pinger.removeAll();
    }

    public void refreshPings() {
        cancelPendingPings();
        List<ServerEntry> all = new ArrayList<>(recommendedEntries);
        all.addAll(savedEntries);
        for (ServerEntry entry : all) {
            pingEntry(entry);
        }
    }

    private void pingEntry(ServerEntry entry) {
        if (closed) return;
        ServerData data = entry.data;
        data.setState(ServerData.State.PINGING);
        data.ping = -1L;
        data.motd = Component.empty();
        data.players = null;
        Future<?> future = PINGER_POOL.submit(() -> {
            if (closed || Thread.currentThread().isInterrupted()) return;
            try {
                pinger.pingServer(data,
                        () -> minecraft.execute(() -> {
                            if (!closed) updateIcon(entry);
                        }),
                        () -> minecraft.execute(() -> {}),
                        EventLoopGroupHolder.remote(minecraft.options.useNativeTransport()));
            } catch (UnknownHostException exception) {
                minecraft.execute(() -> {
                    if (closed) return;
                    data.setState(ServerData.State.UNREACHABLE);
                    data.ping = -1L;
                    data.motd = Component.translatable("multiplayer.status.cannot_resolve").withColor(-65536);
                });
            } catch (Exception ignored) {
                minecraft.execute(() -> {
                    if (closed) return;
                    data.setState(ServerData.State.UNREACHABLE);
                    data.ping = -1L;
                    data.motd = Component.translatable("multiplayer.status.cannot_connect").withColor(-65536);
                });
            }
        });
        pendingPings.add(future);
    }

    private void updateIcon(ServerEntry entry) {
        byte[] bytes = entry.data.getIconBytes();
        IconCache cache = icons.computeIfAbsent(entry.key,
                key -> new IconCache(FaviconTexture.forServer(minecraft.getTextureManager(), key)));
        if (Arrays.equals(cache.lastBytes, bytes)) return;
        cache.lastBytes = bytes == null ? null : bytes.clone();
        if (bytes != null && bytes.length > 0) {
            try {
                cache.texture.upload(NativeImage.read(bytes));
                cache.hasImage = true;
            } catch (Exception ignored) {
                cache.texture.clear();
                cache.hasImage = false;
            }
        } else {
            cache.texture.clear();
            cache.hasImage = false;
        }
    }

    private boolean isSaved(String ip) {
        for (int i = 0; i < serverList.size(); i++) {
            if (serverList.get(i).ip.equalsIgnoreCase(ip)) return true;
        }
        return false;
    }

    private void rebuildControls() {
        controls.clear();
        if (view == View.DELETE_CONFIRM) {
            int centerY = PANEL_HEIGHT - 120;
            controls.add(new Control(new AnimatedButton("gui.cancel", 116, 30, false, () -> {
                view = View.LIST;
                rebuildControls();
            }), PANEL_WIDTH / 2 - 122, centerY));
            controls.add(new Control(new AnimatedButton("multiplayer.delete", 120, 30, true, this::confirmDelete),
                    PANEL_WIDTH / 2 + 6, centerY));
            return;
        }
        if (view == View.ADD_OR_EDIT || view == View.DIRECT_CONNECT) {
            int footerY = PANEL_HEIGHT - 44;
            controls.add(new Control(new AnimatedButton("gui.cancel", 104, 28, false, () -> {
                view = View.LIST;
                formError = null;
                nameField.setFocused(false);
                addressField.setFocused(false);
                rebuildControls();
            }), PAD, footerY));
            String submitKey = view == View.DIRECT_CONNECT ? "multiplayer.join" : "multiplayer.save";
            controls.add(new Control(new AnimatedButton(submitKey, 116, 28, true, this::submitForm),
                    PANEL_WIDTH - PAD - 116, footerY));
            return;
        }

        // Header buttons
        int right = PANEL_WIDTH - PAD;
        int addW = 64;
        right -= addW;
        controls.add(new Control(new AnimatedButton("multiplayer.add", addW, 26, true, () -> openForm(View.ADD_OR_EDIT, null)),
                right, 20));
        right -= 6;
        int directW = 66;
        right -= directW;
        controls.add(new Control(new AnimatedButton("multiplayer.direct", directW, 26, false, () -> openForm(View.DIRECT_CONNECT, null)),
                right, 20));
        right -= 6;
        int refW = 68;
        right -= refW;
        controls.add(new Control(new AnimatedButton("multiplayer.refresh", refW, 26, false, this::refreshPings),
                right, 20));
        right -= 6;
        ViaVersionSupport via = FloatClientNextgen.client.getViaVersionAccessor();
        String viaLabel = via.hasViaVersion()
                ? LanguageManager.get("viaversion.button_active").formatted(via.targetVersionName())
                : LanguageManager.get("viaversion.button");
        int viaW = Math.clamp((int) Math.ceil(FontRegistry.GEIST.width(viaLabel, 6f)) + 18, 76, 132);
        right -= viaW;
        controls.add(new Control(new AnimatedButton(viaLabel, viaW, 26, false,
                () -> minecraft.gui.setScreen(new FloatViaVersionScreen(this))), right, 20));

        // Footer buttons
        int footerY = PANEL_HEIGHT - 44;
        controls.add(new Control(new AnimatedButton("gui.back", 92, 28, false, this::onClose), PAD, footerY));

        if (selected != null) {
            int fRight = PANEL_WIDTH - PAD;
            int joinW = 86;
            fRight -= joinW;
            controls.add(new Control(new AnimatedButton("multiplayer.join", joinW, 28, true, () -> join(selected.data)),
                    fRight, footerY));
            fRight -= 8;

            if (selected.recommended) {
                boolean saved = isSaved(selected.data.ip);
                int saveW = 74;
                fRight -= saveW;
                if (!saved) {
                    controls.add(new Control(new AnimatedButton("multiplayer.save", saveW, 28, false, () -> saveRecommended(selected)),
                            fRight, footerY));
                }
            } else {
                int delW = 68;
                fRight -= delW;
                controls.add(new Control(new AnimatedButton("multiplayer.delete", delW, 28, false, () -> {
                    view = View.DELETE_CONFIRM;
                    rebuildControls();
                }), fRight, footerY));
                fRight -= 8;
                int editW = 60;
                fRight -= editW;
                controls.add(new Control(new AnimatedButton("multiplayer.edit", editW, 28, false, () -> openForm(View.ADD_OR_EDIT, selected)),
                        fRight, footerY));
            }
        }
    }

    private void openForm(View next, @Nullable ServerEntry target) {
        view = next;
        editing = target;
        formError = null;
        if (next == View.DIRECT_CONNECT) {
            nameField.setValue("");
            addressField.setValue(minecraft.options.lastMpIp == null ? "" : minecraft.options.lastMpIp);
            nameField.setFocused(false);
            addressField.setFocused(true);
        } else if (target != null) {
            nameField.setValue(target.data.name);
            addressField.setValue(target.data.ip);
            nameField.setFocused(true);
            addressField.setFocused(false);
        } else {
            nameField.setValue("");
            addressField.setValue("");
            nameField.setFocused(true);
            addressField.setFocused(false);
        }
        rebuildControls();
    }

    private void submitForm() {
        String address = addressField.getValue().strip();
        if (!ServerAddress.isValidAddress(address)) {
            formError = LanguageManager.get("multiplayer.invalid_address");
            nameField.setFocused(false);
            addressField.setFocused(true);
            return;
        }
        if (view == View.DIRECT_CONNECT) {
            minecraft.options.lastMpIp = address;
            minecraft.options.save();
            join(new ServerData(address, address, ServerData.Type.OTHER));
            return;
        }
        String name = nameField.getValue().strip();
        if (name.isEmpty()) name = address;
        if (editing != null && !editing.recommended && editing.savedIndex >= 0 && editing.savedIndex < serverList.size()) {
            ServerData updated = serverList.get(editing.savedIndex);
            updated.name = name;
            updated.ip = address;
            serverList.save();
        } else {
            ServerData added = new ServerData(name, address, ServerData.Type.OTHER);
            serverList.add(added, false);
            serverList.save();
        }
        editing = null;
        view = View.LIST;
        nameField.setFocused(false);
        addressField.setFocused(false);
        rebuildEntries(true);
        refreshPings();
    }

    private void saveRecommended(ServerEntry entry) {
        if (isSaved(entry.data.ip)) return;
        ServerData copy = new ServerData(entry.data.name, entry.data.ip, ServerData.Type.OTHER);
        serverList.add(copy, false);
        serverList.save();
        rebuildEntries(true);
        refreshPings();
    }

    private void confirmDelete() {
        if (selected != null && !selected.recommended) {
            serverList.remove(selected.data);
            serverList.save();
            selected = null;
            rebuildEntries(false);
            refreshPings();
        }
        view = View.LIST;
        rebuildControls();
    }

    private void join(ServerData data) {
        if (!ServerAddress.isValidAddress(data.ip)) return;
        ConnectScreen.startConnecting(this, minecraft, ServerAddress.parseString(data.ip), data, false, null);
    }

    private void swapSaved(int delta) {
        if (selected == null || selected.recommended) return;
        int idx = selected.savedIndex;
        int target = idx + delta;
        if (target < 0 || target >= serverList.size()) return;
        serverList.swap(idx, target);
        serverList.save();
        String targetIp = serverList.get(target).ip;
        rebuildEntries(false);
        for (ServerEntry entry : savedEntries) {
            if (entry.savedIndex == target && entry.data.ip.equals(targetIp)) {
                selected = entry;
                break;
            }
        }
        ensureSelectedVisible();
        rebuildControls();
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
    public void tick() {
        super.tick();
        pinger.tick();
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

        BlurUtil.blurKawase(graphics, 2, 2, RenderUtil.glassMask(graphics, 0, 0, PANEL_WIDTH, PANEL_HEIGHT, GlassStyle.PANEL, alpha));
        RenderUtil.glass(graphics, 0, 0, PANEL_WIDTH, PANEL_HEIGHT, GlassStyle.PANEL,
                MathUtil.reAlpha(Colors.PANEL, Math.round((Colors.PANEL >>> 24) * progress)));

        switch (view) {
            case LIST -> drawListView(graphics, mouseX, mouseY, alpha, progress);
            case ADD_OR_EDIT, DIRECT_CONNECT -> drawFormView(graphics, mouseX, mouseY, alpha, progress);
            case DELETE_CONFIRM -> drawDeleteConfirm(graphics, alpha);
        }

        for (Control control : controls) {
            control.button.draw(graphics, control.x, control.y, mouseX, mouseY);
        }
        graphics.pose().popMatrix();
    }

    private void drawListView(GuiGraphicsExtractor graphics, int mouseX, int mouseY, int alpha, float progress) {
        FontRegistry.GEIST_BOLD.drawString(graphics, LanguageManager.get("multiplayer.title"), 9f, PAD, 21,
                MathUtil.reAlpha(Colors.MENU_TITLE, alpha), false);

        graphics.enableScissor(PAD, LIST_TOP, PANEL_WIDTH - PAD, LIST_BOTTOM);
        try {
            int listRight = PANEL_WIDTH - PAD - (maxScroll > 0 ? 8 : 0);
            for (ListItem item : items) {
                int drawY = LIST_TOP + item.y - displayScroll;
                if (drawY + item.height < LIST_TOP) continue;
                if (drawY > LIST_BOTTOM) break;
                if (item.section != null) {
                    FontRegistry.GEIST_BOLD.drawString(graphics, item.section, 3.6f, PAD + 2, drawY + 4,
                            MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);
                } else if (item.entry != null) {
                    drawServerRow(graphics, item.entry, PAD, drawY, listRight, mouseX, mouseY, alpha);
                }
            }
            if (savedEntries.isEmpty()) {
                int emptyY = LIST_TOP + contentHeight + 12 - displayScroll;
                if (emptyY < LIST_BOTTOM) {
                    FontRegistry.GEIST.drawString(graphics, LanguageManager.get("multiplayer.empty"), 4.6f, PAD + 4, emptyY,
                            MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);
                }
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

        graphics.fill(PAD, PANEL_HEIGHT - 56, PANEL_WIDTH - PAD, PANEL_HEIGHT - 55,
                MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * progress)));
        FontRegistry.GEIST.drawString(graphics, LanguageManager.get("multiplayer.notice"), 4.1f, PAD + 102,
                PANEL_HEIGHT - 30 - FontRegistry.GEIST.height("Ag", 4.1f) / 2f,
                MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);
    }

    private void drawServerRow(GuiGraphicsExtractor graphics, ServerEntry entry, int left, int top, int right,
                               int mouseX, int mouseY, int alpha) {
        ServerData data = entry.data;
        boolean isSelected = selected == entry;
        boolean hovered = mouseY >= LIST_TOP && mouseY <= LIST_BOTTOM
                && MathUtil.isHovered(left, top, right, top + ROW_H, mouseX, mouseY);
        int fill = isSelected ? Colors.ROW_CURRENT : hovered ? Colors.ROW_HOVER : Colors.INSET;
        RenderUtil.drawRoundedRect(graphics, left, top, right, top + ROW_H, GlassStyle.CONTROL,
                MathUtil.reAlpha(fill, Math.round((fill >>> 24) * (alpha / 255f))));
        if (isSelected) {
            RenderUtil.drawRoundedRect(graphics, left + 2, top + 10, left + 4, top + ROW_H - 10, 1f,
                    MathUtil.reAlpha(Colors.CLICK_ACTIVE, alpha));
        }

        // Favicon 32x32
        int ix = left + 10;
        int iy = top + (ROW_H - 32) / 2;
        IconCache cache = icons.get(entry.key);
        if (cache != null && cache.hasImage) {
            RenderUtil.drawImage(graphics, cache.texture.textureLocation(), ix, iy, 32, 32,
                    MathUtil.reAlpha(0xFFFFFF, alpha));
        } else {
            RenderUtil.drawRoundedRect(graphics, ix, iy, ix + 32, iy + 32, GlassStyle.SMALL,
                    MathUtil.reAlpha(Colors.CONTROL, alpha));
            String initial = data.name.isEmpty() ? "S" : data.name.substring(0, 1).toUpperCase(Locale.ROOT);
            float tw = FontRegistry.GEIST_BOLD.width(initial, 7f);
            float th = FontRegistry.GEIST_BOLD.height(initial, 7f);
            FontRegistry.GEIST_BOLD.drawString(graphics, initial, 7f, ix + (32 - tw) / 2f, iy + (32 - th) / 2f,
                    MathUtil.reAlpha(entry.recommended ? Colors.CLICK_ACTIVE : Colors.MENU_CAPTION, alpha), false);
        }

        // Right status column (ping + player count)
        String pingText;
        int pingColor;
        switch (data.state()) {
            case PINGING -> {
                int dots = 1 + (int) (Util.getMillis() / 320L % 3);
                pingText = ".".repeat(dots);
                pingColor = Colors.MENU_CAPTION;
            }
            case UNREACHABLE -> {
                pingText = LanguageManager.get("multiplayer.offline");
                pingColor = PING_BAD;
            }
            case INCOMPATIBLE -> {
                pingText = LanguageManager.get("multiplayer.incompatible");
                pingColor = PING_MED;
            }
            case SUCCESSFUL -> {
                pingText = data.ping >= 0 ? data.ping + " ms" : "OK";
                pingColor = data.ping < 100 ? PING_GOOD : data.ping < 200 ? PING_MED : PING_BAD;
            }
            default -> {
                pingText = "";
                pingColor = Colors.MENU_CAPTION;
            }
        }
        float pingW = FontRegistry.GEIST.width(pingText, 4.3f);
        FontRegistry.GEIST.drawString(graphics, pingText, 4.3f, right - 12 - pingW, top + 12,
                MathUtil.reAlpha(pingColor, alpha), false);

        String playersText = data.players != null ? data.players.online() + " / " + data.players.max() : "";
        if (!playersText.isEmpty()) {
            float pw = FontRegistry.GEIST.width(playersText, 4.2f);
            FontRegistry.GEIST.drawString(graphics, playersText, 4.2f, right - 12 - pw, top + 28,
                    MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);
        }
        float statusReserve = Math.max(pingW, FontRegistry.GEIST.width(playersText, 4.2f)) + 24f;

        // Name + optional badge + MOTD
        float textX = ix + 42f;
        float maxTextW = Math.max(80f, right - textX - statusReserve);
        float badgeW = 0f;
        if (entry.recommended) {
            String badge = LanguageManager.get(isSaved(data.ip) ? "multiplayer.saved_badge" : "multiplayer.featured");
            badgeW = FontRegistry.GEIST.width(badge, 3.2f) + 10f;
            String name = fitText(FontRegistry.GEIST_BOLD, data.name, 5.9f, maxTextW - badgeW - 6f);
            FontRegistry.GEIST_BOLD.drawString(graphics, name, 5.9f, textX, top + 11,
                    MathUtil.reAlpha(isSelected ? Colors.PRIMARY : Colors.SECONDARY, alpha), false);
            float bx = textX + FontRegistry.GEIST_BOLD.width(name, 5.9f) + 6f;
            float by = top + 12f;
            RenderUtil.drawRoundedRect(graphics, bx, by, bx + badgeW, by + 11f, 5.5f,
                    MathUtil.reAlpha(isSaved(data.ip) ? Colors.CONTROL : Colors.MAIN_THEME, Math.round(alpha * 0.72f)));
            FontRegistry.GEIST.drawString(graphics, badge, 3.2f, bx + 5f,
                    by + (11f - FontRegistry.GEIST.height(badge, 3.2f)) / 2f,
                    MathUtil.reAlpha(Colors.PRIMARY, alpha), false);
        } else {
            String name = fitText(FontRegistry.GEIST_BOLD, data.name, 5.9f, maxTextW);
            FontRegistry.GEIST_BOLD.drawString(graphics, name, 5.9f, textX, top + 11,
                    MathUtil.reAlpha(isSelected ? Colors.PRIMARY : Colors.SECONDARY, alpha), false);
        }

        String rawMotd = data.motd == null ? "" : StringUtil.stripColor(data.motd.getString()).replaceAll("\\s+", " ").strip();
        String sub = rawMotd.isEmpty() ? data.ip : rawMotd;
        FontRegistry.GEIST.drawString(graphics, fitText(FontRegistry.GEIST, sub, 4.4f, maxTextW), 4.4f,
                textX, top + 28, MathUtil.reAlpha(rawMotd.isEmpty() ? Colors.MENU_CAPTION : Colors.SECONDARY, alpha), false);
    }

    private void drawFormView(GuiGraphicsExtractor graphics, int mouseX, int mouseY, int alpha, float progress) {
        String titleKey = view == View.DIRECT_CONNECT ? "multiplayer.direct.title"
                : editing != null ? "multiplayer.edit.title" : "multiplayer.add.title";
        FontRegistry.GEIST_BOLD.drawString(graphics, LanguageManager.get(titleKey), 9f, PAD, 22,
                MathUtil.reAlpha(Colors.MENU_TITLE, alpha), false);

        int labelColor = MathUtil.reAlpha(Colors.MENU_CAPTION, alpha);
        if (view == View.DIRECT_CONNECT) {
            FontRegistry.GEIST.drawString(graphics, LanguageManager.get("multiplayer.address"), 4.5f, PAD, 112, labelColor, false);
            addressField.draw(graphics, PAD, 128, mouseX, mouseY);
            if (formError != null) {
                FontRegistry.GEIST.drawString(graphics, formError, 4.6f, PAD, 166, MathUtil.reAlpha(PING_BAD, alpha), false);
            }
        } else {
            FontRegistry.GEIST.drawString(graphics, LanguageManager.get("multiplayer.name"), 4.5f, PAD, 92, labelColor, false);
            nameField.draw(graphics, PAD, 108, mouseX, mouseY);
            FontRegistry.GEIST.drawString(graphics, LanguageManager.get("multiplayer.address"), 4.5f, PAD, 152, labelColor, false);
            addressField.draw(graphics, PAD, 168, mouseX, mouseY);
            if (formError != null) {
                FontRegistry.GEIST.drawString(graphics, formError, 4.6f, PAD, 206, MathUtil.reAlpha(PING_BAD, alpha), false);
            }
        }

        graphics.fill(PAD, PANEL_HEIGHT - 56, PANEL_WIDTH - PAD, PANEL_HEIGHT - 55,
                MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * progress)));
    }

    private void drawDeleteConfirm(GuiGraphicsExtractor graphics, int alpha) {
        String title = LanguageManager.get("multiplayer.delete.title");
        String name = selected == null ? "" : selected.data.name;
        String prompt = LanguageManager.get("multiplayer.delete.prompt").formatted(name);
        WrappedText wrapped = WrappedText.of(FontRegistry.GEIST, prompt, 5.6f, PANEL_WIDTH - PAD * 4f);
        float tw = FontRegistry.GEIST_BOLD.width(title, 9.5f);
        FontRegistry.GEIST_BOLD.drawString(graphics, title, 9.5f, (PANEL_WIDTH - tw) / 2f, 128,
                MathUtil.reAlpha(Colors.MENU_TITLE, alpha), false);
        wrapped.draw(graphics, (PANEL_WIDTH - wrapped.width()) / 2f, 174,
                MathUtil.reAlpha(Colors.SECONDARY, alpha));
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
        for (ListItem item : items) {
            if (item.entry == selected) {
                if (item.y < scroll) scroll = item.y;
                else if (item.y + item.height > scroll + LIST_HEIGHT) scroll = item.y + item.height - LIST_HEIGHT;
                scroll = Math.clamp(scroll, 0, maxScroll);
                return;
            }
        }
    }

    @Override
    public boolean mouseClicked(@NotNull MouseButtonEvent event, boolean doubleClick) {
        if (!event.isLeftMouse()) return false;
        float scale = panelScale();
        double mx = (event.x() - panelLeft()) / scale;
        double my = (event.y() - panelTop()) / scale;

        if (view == View.DIRECT_CONNECT) {
            addressField.click(PAD, 128, mx, my, doubleClick);
            if (addressField.isFocused()) return true;
        } else if (view == View.ADD_OR_EDIT) {
            nameField.click(PAD, 108, mx, my, doubleClick);
            addressField.click(PAD, 168, mx, my, doubleClick);
            if (nameField.isFocused() || addressField.isFocused()) return true;
        } else if (view == View.LIST) {
            int listRight = PANEL_WIDTH - PAD - (maxScroll > 0 ? 8 : 0);
            if (mx >= PAD && mx <= listRight && my >= LIST_TOP && my <= LIST_BOTTOM) {
                for (ListItem item : items) {
                    if (item.entry == null) continue;
                    int drawY = LIST_TOP + item.y - displayScroll;
                    if (my >= drawY && my <= drawY + item.height) {
                        boolean repeat = doubleClick && item.entry == lastClicked;
                        selected = item.entry;
                        lastClicked = selected;
                        rebuildControls();
                        if (repeat) join(item.entry.data);
                        return true;
                    }
                }
            }
        }
        lastClicked = null;
        for (Control control : List.copyOf(controls)) {
            control.button.click(control.x, control.y, mx, my);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(@NotNull MouseButtonEvent event, double dx, double dy) {
        if (event.isLeftMouse()) {
            double mx = (event.x() - panelLeft()) / panelScale();
            if (view == View.ADD_OR_EDIT && nameField.isFocused()) {
                nameField.drag(PAD, mx);
                return true;
            }
            if ((view == View.ADD_OR_EDIT || view == View.DIRECT_CONNECT) && addressField.isFocused()) {
                addressField.drag(PAD, mx);
                return true;
            }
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
        if (view == View.ADD_OR_EDIT || view == View.DIRECT_CONNECT) {
            if (event.isEscape()) {
                view = View.LIST;
                formError = null;
                nameField.setFocused(false);
                addressField.setFocused(false);
                rebuildControls();
                return true;
            }
            if (event.isCycleFocus() && view == View.ADD_OR_EDIT) {
                boolean focusAddr = nameField.isFocused();
                nameField.setFocused(!focusAddr);
                addressField.setFocused(focusAddr);
                return true;
            }
            if (event.isConfirmation()) {
                if (view == View.ADD_OR_EDIT && nameField.isFocused() && addressField.getValue().isBlank()) {
                    nameField.setFocused(false);
                    addressField.setFocused(true);
                } else {
                    submitForm();
                }
                return true;
            }
            if (nameField.isFocused()) return nameField.keyPressed(event);
            if (addressField.isFocused()) return addressField.keyPressed(event);
            return super.keyPressed(event);
        }
        if (event.isUp() || event.isDown()) {
            int delta = event.isDown() ? 1 : -1;
            if (event.hasShiftDown()) {
                swapSaved(delta);
            } else {
                moveSelection(delta);
            }
            return true;
        }
        if (event.isConfirmation()) {
            if (selected != null) join(selected.data);
            return true;
        }
        if (event.isEscape()) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    private void moveSelection(int delta) {
        List<ServerEntry> all = new ArrayList<>(recommendedEntries);
        all.addAll(savedEntries);
        if (all.isEmpty()) return;
        int current = selected == null ? 0 : Math.max(0, all.indexOf(selected));
        selected = all.get(Math.clamp(current + delta, 0, all.size() - 1));
        ensureSelectedVisible();
        rebuildControls();
    }

    @Override
    public boolean charTyped(@NotNull CharacterEvent event) {
        if (view == View.ADD_OR_EDIT && nameField.isFocused()) return nameField.charTyped(event);
        if ((view == View.ADD_OR_EDIT || view == View.DIRECT_CONNECT) && addressField.isFocused()) {
            return addressField.charTyped(event);
        }
        return super.charTyped(event);
    }

    @Override
    public boolean isInputCaptured() {
        boolean fieldFocused = (view == View.ADD_OR_EDIT && nameField.isFocused())
                || ((view == View.ADD_OR_EDIT || view == View.DIRECT_CONNECT) && addressField.isFocused());
        return fieldFocused || super.isInputCaptured();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return view == View.LIST && super.shouldCloseOnEsc();
    }

    @Override
    public void removed() {
        closed = true;
        cancelPendingPings();
        for (IconCache cache : icons.values()) {
            cache.texture.close();
        }
        icons.clear();
        super.removed();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
