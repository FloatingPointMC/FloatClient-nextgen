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

package io.github.floatingpointmc.client.nextgen.ui.account;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.Blaze3D;
import io.github.floatingpointmc.client.nextgen.account.Account;
import io.github.floatingpointmc.client.nextgen.account.AccountCredentials;
import io.github.floatingpointmc.client.nextgen.account.MicrosoftLogin;
import io.github.floatingpointmc.client.nextgen.account.UserWrapper;
import io.github.floatingpointmc.client.nextgen.config.ConfigManager;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.impl.AnimatedButton;
import io.github.floatingpointmc.client.nextgen.ui.component.impl.InputField;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.User;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.component.ResolvableProfile;
import org.jetbrains.annotations.NotNull;

import java.awt.Color;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class AccountScreen extends Screen {
    private static final Identifier BACKGROUND = Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/background.png");
    private final List<Control> controls = new ArrayList<>();
    private MicrosoftLogin login;
    private static final int PANEL_WIDTH = 560;
    private static final int PANEL_RADIUS = GlassStyle.PANEL;
    private static final int ROW_TOP = 128, ROW_HEIGHT = 48, ROW_INSET = 7;
    private static final int ROW_LEFT = 24 - ROW_INSET, ROW_RIGHT = PANEL_WIDTH - ROW_LEFT;
    private static final int ROW_ACTIONS = 404;
    private int focusedButton = -1;
    private int fieldTabIndex = -1;

    private final List<Account> savedAccounts = new ArrayList<>();
    private final Map<UUID, ResolvableProfile> profiles = new HashMap<>();
    private View view = View.MANAGER;
    private LoginKind loginKind = LoginKind.MICROSOFT;
    private Account activeAccount;
    private Account pendingAccount;
    private Account lastClickedAccount;
    private static final int USERNAME_X = 24, USERNAME_Y = 164;
    private final InputField usernameField = new InputField("account.placeholder", PANEL_WIDTH - 48, 28, 16,
            text -> text.matches("[A-Za-z0-9_]+"));
    private String message = "";
    private boolean progressDrawn;
    private long profileDeadline;
    private int accountScroll;

    public AccountScreen() {
        super(Component.literal(LanguageManager.get("account.title")));
        usernameField.setResponder(value -> message = "");
        usernameField.setOnRejected(() -> message = LanguageManager.get("account.invalid"));
        loadAccounts();
        User user = UserWrapper.getHoldingUser();
        if (!user.getName().isBlank()) {
            boolean offline = savedAccounts.stream().filter(account -> account.uuid().equals(user.getProfileId()))
                    .findFirst().map(Account::offline).orElseGet(() -> user.getAccessToken().isBlank() || "0".equals(user.getAccessToken()));
            activeAccount = new Account(user.getName(), "", user.getProfileId(), offline);
        }
        layoutButtons();
    }

    private boolean isCurrent(Account account) {
        return activeAccount != null && account.uuid().equals(activeAccount.uuid());
    }

    @Override
    public void extractRenderState(@NotNull GuiGraphicsExtractor graphics) {
        RenderUtil.drawImage(graphics, BACKGROUND, 0, 0, width, height);
        graphics.fill(0, 0, width, height, 0x660A0A10);
        float scale = panelScale();
        graphics.pose().pushMatrix();
        graphics.pose().translate(panelLeft(), panelTop()).scale(scale);
        int panelX = 0, panelY = 0, panelWidth = PANEL_WIDTH;
        BlurUtil.blurKawase(graphics, 2, 2, RenderUtil.glassMask(graphics, 0, 0, PANEL_WIDTH, panelHeight(), PANEL_RADIUS, 255));
        RenderUtil.glass(graphics, 0, 0, PANEL_WIDTH, panelHeight(), PANEL_RADIUS, Colors.PANEL);
        drawText(graphics, LanguageManager.get("account.title"), panelX + 24, panelY + 20, 7, Colors.MENU_TITLE);

        int mouseX = (int) ((graphics.mouseX() - panelLeft()) / scale);
        int mouseY = (int) ((graphics.mouseY() - panelTop()) / scale);
        if (login != null || view == View.LOGGING_IN) {
            drawLoginProgress(graphics);
            progressDrawn = true;
        } else {
            switch (view) {
                case MANAGER -> drawManager(graphics, mouseX, mouseY);
                case LOGIN -> drawLogin(graphics, panelX, panelY, panelWidth);
                case WAITING -> drawText(graphics, message, 24, 110, 7, Colors.PRIMARY);
                case SAVE -> drawSaveConfirmation(graphics, panelX, panelY, panelWidth);
            }
            if (view == View.MANAGER && (!savedAccounts.isEmpty() || !message.isEmpty())) {
                String notice = message.isEmpty() ? LanguageManager.get("account.notice") : message;
                float size = Math.min(5f, 5f * (PANEL_WIDTH - 170) / FontRegistry.GEIST.width(notice, 5));
                drawText(graphics, notice, 146, panelHeight() - 30 - FontRegistry.GEIST.height(notice, size) / 2,
                        size, Colors.MENU_CAPTION);
            }
        }
        for (Control control : controls) {
            control.button.draw(graphics, control.left, control.top, mouseX, mouseY);
        }
        graphics.pose().popMatrix();
    }

    private int panelHeight() {
        if (login != null) return 374;
        return switch (view) {
            case MANAGER -> 190 + ROW_HEIGHT * Math.clamp(savedAccounts.size(), 1, 5);
            case WAITING -> 268;
            case LOGIN, SAVE -> 350;
            case LOGGING_IN -> 374;
        };
    }

    private float panelScale() {
        return Math.min(1f, Math.min(Math.max(1, width - 16f) / PANEL_WIDTH, Math.max(1, height - 16f) / Math.max(350, panelHeight())));
    }

    private float panelLeft() {
        return (width - PANEL_WIDTH * panelScale()) / 2;
    }

    private float panelTop() {
        return (height - panelHeight() * panelScale()) / 2;
    }

    private void drawManager(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawText(graphics, LanguageManager.get("account.current"), 24, 48, 6, Colors.MENU_CAPTION);
        String profile = activeAccount == null ? LanguageManager.get("account.no_active")
                : LanguageManager.get("account.profile").formatted(activeAccount.username(), LoginKind.of(activeAccount).label());
        drawText(graphics, profile, 24, 66, 8, Colors.PRIMARY);
        drawText(graphics, LanguageManager.get("account.saved"), 24, 100, 8, Colors.PRIMARY);
        if (savedAccounts.isEmpty()) {
            drawText(graphics, LanguageManager.get("account.empty"), 24, ROW_TOP + 10, 7, Colors.SECONDARY);
            return;
        }
        int visibleRows = Math.min(savedAccounts.size() - accountScroll, 5);
        for (int index = 0; index < visibleRows; index++) {
            Account account = savedAccounts.get(accountScroll + index);
            int rowY = ROW_TOP + index * ROW_HEIGHT;
            boolean current = isCurrent(account);
            boolean hovered = inside(mouseX, mouseY, ROW_LEFT, rowY, ROW_ACTIONS - ROW_LEFT, 40);
            int fill = current ? Colors.ROW_CURRENT : hovered ? Colors.ROW_HOVER : Colors.INSET;
            RenderUtil.drawRoundedRect(graphics, ROW_LEFT, rowY, ROW_RIGHT, rowY + 40,
                    GlassStyle.CONTROL, fill);
            if (account.offline()) {
                PlayerFaceExtractor.extractRenderState(graphics, DefaultPlayerSkin.get(account.uuid()), 30, rowY + ROW_INSET, 26);
            } else {
                var skin = profiles.computeIfAbsent(account.uuid(), ResolvableProfile::createUnresolved);
                PlayerFaceExtractor.extractRenderState(graphics, skin, 30, rowY + ROW_INSET, 26);
            }
            drawText(graphics, account.username(), 66, rowY + 4, 7, Colors.SECONDARY);
            drawText(graphics, LoginKind.of(account).label(), 66, rowY + 22, 5, Colors.MENU_CAPTION);
            if (current) {
                String label = LanguageManager.get("account.current");
                drawText(graphics, label, ROW_ACTIONS + (68 - FontRegistry.GEIST.width(label, 6)) / 2,
                        rowY + (40 - FontRegistry.GEIST.height(label, 6)) / 2, 6, Colors.SECONDARY);
            }
        }
        if (savedAccounts.size() > 5) {
            drawText(graphics, LanguageManager.get("account.scroll").formatted(accountScroll + 1,
                    accountScroll + visibleRows, savedAccounts.size()), 24, 368, 5, Colors.SECONDARY);
        }
    }

    private void drawLogin(GuiGraphicsExtractor graphics, int x, int y, int panelWidth) {
        drawText(graphics, LanguageManager.get("account.login"), x + 24, y + 54, 10, Colors.PRIMARY);
        if (loginKind == LoginKind.OFFLINE) {
            drawText(graphics, LanguageManager.get("account.hint"), x + 24, y + 142, 6, Colors.MENU_CAPTION);
            usernameField.draw(graphics, x + USERNAME_X, y + USERNAME_Y,
                    (int) ((graphics.mouseX() - panelLeft()) / panelScale()),
                    (int) ((graphics.mouseY() - panelTop()) / panelScale()));
            if (!message.isEmpty()) drawText(graphics, message, x + 24, y + 262, 6, 0xFFFF8A9B);
        } else {
            RenderUtil.drawRoundedRect(graphics, x + 24, y + 144, x + panelWidth - 24, y + 218, GlassStyle.CARD, Colors.INSET);
            drawText(graphics, LanguageManager.get("account.browser"), x + 36, y + 160, 7, Colors.PRIMARY);
            drawText(graphics, LanguageManager.get("account.privacy"), x + 36, y + 182, 6, Colors.MENU_CAPTION);
        }
    }

    private String loginStatusKey() {
        if (login != null) return login.statusKey();
        if (pendingAccount == null) return "account.loading_profile";
        return pendingAccount.needsRefresh() ? "account.refreshing" : "account.please_wait";
    }

    private void drawLoginProgress(GuiGraphicsExtractor graphics) {
        RenderUtil.drawRoundedRect(graphics, 24, 100, PANEL_WIDTH - 24, 328, GlassStyle.CARD, Colors.INSET);
        boolean saved = view == View.LOGGING_IN;
        drawCentered(graphics, saved ? "account.logging_in" : "account.signing_in", 136, 12, 0xFFFFFFFF);
        drawCentered(graphics, loginStatusKey(), 182, 8, Colors.PRIMARY);
        double phase = Util.getMillis() / 220.0;
        Color off = new Color(Colors.CONTROL_OFF, true);
        Color on = new Color(Colors.PRIMARY, true);
        for (int index = 0; index < 4; index++) {
            int left = PANEL_WIDTH / 2 - 29 + index * 16;
            float pulse = (float) (0.5 + 0.5 * Math.sin(phase - index * 0.7));
            int dot = MathUtil.interpolate(off, on, pulse).getRGB();
            RenderUtil.drawRoundedRect(graphics, left, 220, left + 10, 230, 5, dot);
        }
        if (!saved) drawCentered(graphics, "account.locked", 253, 6, Colors.MENU_CAPTION);
    }

    private void drawCentered(GuiGraphicsExtractor graphics, String key, int top, float size, int color) {
        String text = LanguageManager.get(key);
        drawText(graphics, text, (PANEL_WIDTH - FontRegistry.GEIST.width(text, size)) / 2, top, size, color);
    }

    private void drawSaveConfirmation(GuiGraphicsExtractor graphics, int x, int y, int panelWidth) {
        drawText(graphics, LanguageManager.get("account.ready"), x + 24, y + 66, 14, Colors.PRIMARY);
        drawText(graphics, LanguageManager.get("account.prompt"), x + 24, y + 96, 7, Colors.SECONDARY);
        if (pendingAccount != null) {
            RenderUtil.drawRoundedRect(graphics, x + 24, y + 126, x + panelWidth - 24, y + 178, GlassStyle.CARD, Colors.INSET);
            drawText(graphics, pendingAccount.username(), x + 40, y + 132, 9, Colors.PRIMARY);
            drawText(graphics, LoginKind.of(pendingAccount).label(), x + 40, y + 155, 6, Colors.MENU_CAPTION);
        }
    }

    private void drawText(GuiGraphicsExtractor graphics, String text, float x, float y, float size, int color) {
        FontRegistry.GEIST.drawString(graphics, text, size, x, y, color, false);
    }

    private record Control(AnimatedButton button, int left, int top) {
    }

    private void addButton(String key, int left, int top, int width, int height, boolean accent, Runnable action) {
        AnimatedButton button = new AnimatedButton(key, width, height, accent, action);
        controls.add(new Control(button, left, top));
    }

    private void layoutButtons() {
        focusedButton = -1;
        fieldTabIndex = -1;
        controls.clear();
        if (view == View.LOGGING_IN) return;
        if (login != null) {
            addButton("account.cancel", 200, 282, 160, 32, true, this::onClose);
            return;
        }
        switch (view) {
            case MANAGER -> {
                addButton("account.add", 406, 50, 130, 30, true, () -> {
                    usernameField.setValue("");
                    selectKind(LoginKind.MICROSOFT);
                });
                for (int row = 0; row < Math.min(5, savedAccounts.size() - accountScroll); row++) {
                    Account account = savedAccounts.get(accountScroll + row);
                    int top = ROW_TOP + ROW_INSET + row * ROW_HEIGHT;
                    if (!isCurrent(account)) addButton("account.use", ROW_ACTIONS, top, 68, 26, true, () -> loginSaved(account));
                    addButton("account.delete", 478, top, 58, 26, false, () -> {
                        savedAccounts.remove(account);
                        profiles.remove(account.uuid());
                        AccountCredentials.remove(account);
                        accountScroll = Math.clamp(savedAccounts.size() - 5, 0, accountScroll);
                        saveAccounts();
                        layoutButtons();
                    });
                }
            }
            case LOGIN -> {
                boolean offline = loginKind == LoginKind.OFFLINE;
                addButton("account.offline", 24, 86, 126, 30, offline, () -> selectKind(LoginKind.OFFLINE));
                addButton("account.microsoft", 158, 86, 126, 30, !offline, () -> selectKind(LoginKind.MICROSOFT));
                if (offline) {
                    fieldTabIndex = controls.size();
                    addButton("account.continue", 416, 212, 120, 32, true, this::submitOffline);
                } else {
                    addButton("account.open", 24, 238, 512, 34, true, this::authorize);
                }
            }
            case WAITING -> addButton("account.retry", 24, 174, 252, 32, false, this::authorize);
            case SAVE -> {
                addButton("account.save", 24, 204, 512, 34, true, () -> {
                    savedAccounts.removeIf(entry -> entry.offline() == pendingAccount.offline() && (entry.offline()
                            ? entry.username().equalsIgnoreCase(pendingAccount.username()) : entry.uuid().equals(pendingAccount.uuid())));
                    savedAccounts.addFirst(pendingAccount);
                    accountScroll = 0;
                    activate(pendingAccount, true);
                });
                addButton("account.once", 24, 250, 512, 34, false, () -> activate(pendingAccount, false));
            }
        }
        addButton("account.back", 24, panelHeight() - 44, 110, 28, false, this::onClose);
    }

    private void loginSaved(Account account) {
        if (view != View.MANAGER || isCurrent(account)) return;
        show(View.LOGGING_IN);
        pendingAccount = account;
        progressDrawn = false;
    }

    @Override
    public void tick() {
        super.tick();
        // Even a cached or offline account must display the locked view before switching.
        if (view != View.LOGGING_IN || !progressDrawn || login != null) return;
        if (pendingAccount != null) {
            Account account = pendingAccount;
            pendingAccount = null;
            startSavedLogin(account);
            return;
        }
        // Profile enrichment is optional. A slow service must not trap the user here.
        if (activeAccount.offline() || UserWrapper.getProfileFuture().isDone() || Util.getMillis() >= profileDeadline) {
            view = View.MANAGER;
            layoutButtons();
        }
    }

    private void startSavedLogin(Account account) {
        if (!account.needsRefresh()) {
            activate(account, true);
            return;
        }
        if (account.refreshToken() == null || account.refreshToken().isBlank()) {
            show(View.MANAGER);
            message = LanguageManager.get("account.reauthorize");
            return;
        }
        try {
            MicrosoftLogin attempt = MicrosoftLogin.refresh(account);
            login = attempt;
            attempt.result().whenComplete((refreshed, error) -> minecraft.execute(() -> {
                if (login != attempt) return;
                stopLogin();
                if (error != null) {
                    show(View.MANAGER);
                    message = LanguageManager.get("account.refresh_failed");
                    return;
                }
                savedAccounts.set(savedAccounts.indexOf(account), refreshed);
                activate(refreshed, true);
            }));
        } catch (IOException | RuntimeException exception) {
            show(View.MANAGER);
            message = LanguageManager.get("account.refresh_failed");
        }
    }

    private void activate(Account account, boolean save) {
        UserWrapper.set(new User(account.username(), account.uuid(), account.accessToken(), Optional.empty(), Optional.empty()));
        activeAccount = account;
        if (view == View.LOGGING_IN) profileDeadline = Util.getMillis() + 15_000L;
        else show(View.MANAGER);
        if (save) {
            if (!AccountCredentials.store(account)) message = LanguageManager.get("account.memory_only");
            saveAccounts();
        }
    }

    private void show(View next) {
        stopLogin();
        view = next;
        lastClickedAccount = null;
        message = "";
        if (next != View.SAVE) pendingAccount = null;
        usernameField.setFocused(next == View.LOGIN && loginKind == LoginKind.OFFLINE);
        layoutButtons();
    }

    private void selectKind(LoginKind kind) {
        loginKind = kind;
        show(View.LOGIN);
    }

    private void confirm(Account account) {
        pendingAccount = account;
        show(View.SAVE);
    }

    private void submitOffline() {
        String username = usernameField.getValue();
        if (!username.matches("[A-Za-z0-9_]{3,16}")) {
            message = LanguageManager.get("account.invalid");
            usernameField.setFocused(true);
            return;
        }
        UUID uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes(StandardCharsets.UTF_8));
        confirm(new Account(username, "", uuid));
    }

    @Override
    public boolean mouseClicked(@NotNull MouseButtonEvent event, boolean doubleClick) {
        if (view == View.LOGGING_IN || !event.isLeftMouse()) return true;
        double mouseX = (event.x() - panelLeft()) / panelScale();
        double mouseY = (event.y() - panelTop()) / panelScale();
        focusButton(-1);
        Account previous = lastClickedAccount;
        lastClickedAccount = null;
        if (login == null && view == View.MANAGER) {
            for (int row = 0; row < Math.min(5, savedAccounts.size() - accountScroll); row++) {
                if (!inside((int) mouseX, (int) mouseY, ROW_LEFT, ROW_TOP + row * ROW_HEIGHT, ROW_ACTIONS - ROW_LEFT, 40)) continue;
                Account clicked = savedAccounts.get(accountScroll + row);
                if (isCurrent(clicked)) return true;
                if (doubleClick && clicked == previous) loginSaved(clicked);
                else lastClickedAccount = clicked;
                return true;
            }
        }
        if (view == View.LOGIN && loginKind == LoginKind.OFFLINE) {
            usernameField.click(USERNAME_X, USERNAME_Y, mouseX, mouseY, doubleClick);
            if (usernameField.isFocused()) return true;
        }
        for (Control control : List.copyOf(controls)) {
            control.button.click(control.left, control.top, mouseX, mouseY);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(@NotNull MouseButtonEvent event) {
        return view == View.LOGGING_IN || super.mouseReleased(event);
    }

    @Override
    public boolean mouseDragged(@NotNull MouseButtonEvent event, double dx, double dy) {
        if (usernameField.isFocused() && event.isLeftMouse()) {
            usernameField.drag(USERNAME_X, (event.x() - panelLeft()) / panelScale());
            return true;
        }
        return view == View.LOGGING_IN || super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (view == View.LOGGING_IN || login != null) return true;
        if (view != View.MANAGER || savedAccounts.size() <= 5 || !inside((int) ((mouseX - panelLeft()) / panelScale()),
                (int) ((mouseY - panelTop()) / panelScale()), ROW_LEFT, ROW_TOP, ROW_RIGHT - ROW_LEFT, 5 * ROW_HEIGHT)) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        accountScroll = Math.clamp(accountScroll - (int) Math.signum(scrollY), 0, savedAccounts.size() - 5);
        layoutButtons();
        return true;
    }

    @Override
    public boolean isInputCaptured() {
        return view == View.LOGGING_IN || usernameField.isFocused() || super.isInputCaptured();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return view != View.LOGGING_IN && !usernameField.isFocused() && super.shouldCloseOnEsc();
    }

    @Override
    public void onClose() {
        if (view == View.LOGGING_IN) return;
        if (login != null) {
            stopLogin();
            super.onClose();
            return;
        }
        if (view == View.MANAGER) super.onClose();
        else show(view == View.LOGIN ? View.MANAGER : View.LOGIN);
    }

    @Override
    public void removed() {
        usernameField.setFocused(false);
        stopLogin();
        super.removed();
    }

    private void stopLogin() {
        if (login != null) {
            MicrosoftLogin attempt = login;
            login = null;
            attempt.close();
        }
    }

    private void focusButton(int index) {
        if (focusedButton >= 0) controls.get(focusedButton).button.setFocused(false);
        focusedButton = index;
        if (index >= 0) controls.get(index).button.setFocused(true);
    }

    // The offline form inserts its text field between the sign-in methods and Continue.
    private void cycleFocus(boolean reverse) {
        int count = controls.size() + (fieldTabIndex >= 0 ? 1 : 0);
        if (count == 0) return;
        int current = focusedButton;
        if (fieldTabIndex >= 0 && current >= fieldTabIndex) current++;
        if (usernameField.isFocused()) current = fieldTabIndex;
        if (current < 0 && reverse) current = 0;
        int next = Math.floorMod(current + (reverse ? -1 : 1), count);
        usernameField.setFocused(next == fieldTabIndex);
        if (fieldTabIndex >= 0 && next > fieldTabIndex) next--;
        focusButton(usernameField.isFocused() ? -1 : next);
    }

    @Override
    public boolean keyPressed(@NotNull KeyEvent event) {
        if (view == View.LOGGING_IN) return true;
        if (event.isCycleFocus()) {
            cycleFocus(event.hasShiftDown());
            return true;
        }
        if (focusedButton >= 0 && event.isSelection()) {
            if (!event.repeat()) {
                AnimatedButton selected = controls.get(focusedButton).button;
                focusButton(-1);
                selected.activate();
            }
            return true;
        }
        if (login != null) {
            if (event.isEscape()) onClose();
            return true;
        }
        if (usernameField.isFocused()) {
            if (event.isEscape()) usernameField.setFocused(false);
            else if (event.isConfirmation()) submitOffline();
            else return usernameField.keyPressed(event);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(@NotNull KeyEvent event) {
        return view == View.LOGGING_IN || super.keyReleased(event);
    }

    @Override
    public boolean charTyped(@NotNull CharacterEvent event) {
        if (view == View.LOGGING_IN || login != null) return true;
        if (usernameField.isFocused()) return usernameField.charTyped(event);
        return super.charTyped(event);
    }

    private void authorize() {
        show(View.WAITING);
        try {
            MicrosoftLogin attempt = new MicrosoftLogin();
            login = attempt;
            layoutButtons();
            attempt.result().whenComplete((account, error) -> minecraft.execute(() -> {
                if (login != attempt) return;
                if (error == null) {
                    confirm(account);
                } else {
                    stopLogin();
                    layoutButtons();
                    message = LanguageManager.get(error instanceof java.util.concurrent.TimeoutException
                            ? "account.timeout" : "account.failed");
                }
            }));
            Blaze3D.openUri(attempt.link());
        } catch (IOException exception) {
            message = LanguageManager.get("account.unavailable");
        }
    }

    private void loadAccounts() {
        try {
            JsonObject config = ConfigManager.readConfig("accounts");
            JsonArray accounts = config.has("accounts") ? config.getAsJsonArray("accounts") : new JsonArray();
            for (JsonElement element : accounts) {
                JsonObject json = element.getAsJsonObject();
                LoginKind kind = LoginKind.valueOf(json.get("kind").getAsString());
                UUID uuid = UUID.fromString(json.get("uuid").getAsString());
                savedAccounts.add(AccountCredentials.restore(json.get("username").getAsString(), uuid, kind == LoginKind.OFFLINE, json));
            }
        } catch (RuntimeException ignored) {
            savedAccounts.clear();
        }
    }

    private void saveAccounts() {
        JsonArray accounts = new JsonArray();
        for (Account account : savedAccounts) {
            JsonObject json = new JsonObject();
            json.addProperty("username", account.username());
            json.addProperty("uuid", account.uuid().toString());
            json.addProperty("kind", LoginKind.of(account).name());
            AccountCredentials.write(account, json);
            accounts.add(json);
        }
        JsonObject config = new JsonObject();
        config.add("accounts", accounts);
        ConfigManager.writeConfig("accounts", config);
    }

    private static boolean inside(int mouseX, int mouseY, int x, int y, int targetWidth, int targetHeight) {
        return mouseX >= x && mouseX < x + targetWidth && mouseY >= y && mouseY < y + targetHeight;
    }

    private enum View {MANAGER, LOGGING_IN, LOGIN, WAITING, SAVE}

    private enum LoginKind {
        OFFLINE("account.offline"), MICROSOFT("account.microsoft");

        private final String label;

        LoginKind(String label) {
            this.label = label;
        }

        static LoginKind of(Account account) {
            return account.offline() ? OFFLINE : MICROSOFT;
        }

        String label() {
            return LanguageManager.get(label);
        }
    }

}
