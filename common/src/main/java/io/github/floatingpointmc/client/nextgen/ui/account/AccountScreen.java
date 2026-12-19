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
import io.github.floatingpointmc.client.nextgen.ui.component.impl.AnimatedButton;
import io.github.floatingpointmc.client.nextgen.ui.component.impl.InputField;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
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
    private static final int PANEL_HEIGHT = 430;
    private final List<Control> controls = new ArrayList<>();
    private MicrosoftLogin login;
    private static final int PANEL_WIDTH = 560;
    private static final int ROW_HEIGHT = 48;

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
        graphics.fill(0, 0, width, height, 0x660F001B);
        float scale = panelScale();
        graphics.pose().pushMatrix();
        graphics.pose().translate(panelLeft(), panelTop()).scale(scale);
        int panelX = 0, panelY = 0, panelWidth = PANEL_WIDTH;
        graphics.fill(panelX, panelY, panelX + panelWidth, panelY + 430, 0xE60F001B);
        graphics.fill(panelX, panelY, panelX + panelWidth, panelY + 2, Colors.LIGHT_THEME);
        drawText(graphics, LanguageManager.get("account.title"), panelX + 24, panelY + 20, 7, Colors.PINK);

        if (login != null || view == View.LOGGING_IN) {
            drawLoginProgress(graphics);
            progressDrawn = true;
        } else {
            switch (view) {
                case MANAGER -> drawManager(graphics, panelX, panelY, panelWidth);
                case LOGIN -> drawLogin(graphics, panelX, panelY, panelWidth);
                case WAITING -> drawText(graphics, message, 24, 110, 7, Colors.PINK);
                case SAVE -> drawSaveConfirmation(graphics, panelX, panelY, panelWidth);
            }
            if (view == View.MANAGER) {
                String notice = message.isEmpty() ? LanguageManager.get("account.notice") : message;
                drawText(graphics, notice, 146, 395, 5, 0xFFBCA9D8);
            }
        }
        int mouseX = (int) ((graphics.mouseX() - panelLeft()) / scale);
        int mouseY = (int) ((graphics.mouseY() - panelTop()) / scale);
        for (Control control : controls) {
            control.button.draw(graphics, control.left, control.top, mouseX, mouseY);
        }
        graphics.pose().popMatrix();
    }

    private float panelScale() {
        return Math.min(1f, Math.min((width - 16f) / PANEL_WIDTH, (height - 16f) / PANEL_HEIGHT));
    }

    private float panelLeft() {
        return (width - PANEL_WIDTH * panelScale()) / 2;
    }

    private float panelTop() {
        return (height - PANEL_HEIGHT * panelScale()) / 2;
    }

    private void drawManager(GuiGraphicsExtractor graphics, int x, int y, int panelWidth) {
        drawText(graphics, LanguageManager.get("account.current"), x + 24, y + 48, 6, Colors.PINK);
        drawText(graphics, activeAccount == null ? LanguageManager.get("account.no_active") : LanguageManager.get("account.profile").formatted(activeAccount.username(), LoginKind.of(activeAccount).label()), x + 24, y + 66, 8, Colors.EXTREME_LIGHT_THEME);
        drawText(graphics, LanguageManager.get("account.saved"), x + 24, y + 105, 8, Colors.EXTREME_LIGHT_THEME);
        if (savedAccounts.isEmpty()) {
            drawText(graphics, LanguageManager.get("account.empty"), x + 24, y + 138, 7, 0xFFD4C7E8);
            return;
        }
        int visibleRows = Math.min(savedAccounts.size() - accountScroll, 5);
        for (int index = 0; index < visibleRows; index++) {
            Account account = savedAccounts.get(accountScroll + index);
            int rowY = y + 128 + index * ROW_HEIGHT;
            boolean current = isCurrent(account);
            graphics.fill(x + 20, rowY, x + panelWidth - 20, rowY + 40, current ? 0xAA5A3A91 : 0x773A245B);
            if (account.offline()) {
                PlayerFaceExtractor.extractRenderState(graphics, DefaultPlayerSkin.get(account.uuid()), x + 30, rowY + 7, 26);
            } else {
                var profile = profiles.computeIfAbsent(account.uuid(), ResolvableProfile::createUnresolved);
                PlayerFaceExtractor.extractRenderState(graphics, profile, x + 30, rowY + 7, 26);
            }
            drawText(graphics, account.username(), x + 66, rowY + 8, 7, Colors.EXTREME_LIGHT_THEME);
            drawText(graphics, LoginKind.of(account).label(), x + 66, rowY + 23, 5, Colors.PINK);
            if (current) {
                String label = LanguageManager.get("account.current");
                drawText(graphics, label, x + 438 - FontRegistry.GEIST.width(label, 6) / 2, rowY + 13, 6, Colors.PINK);
            }
        }
        if (savedAccounts.size() > 5) {
            drawText(graphics, LanguageManager.get("account.scroll").formatted(accountScroll + 1, accountScroll + visibleRows, savedAccounts.size()), x + 24, y + 368, 5, 0xFFD4C7E8);
        }
    }

    private void drawLogin(GuiGraphicsExtractor graphics, int x, int y, int panelWidth) {
        drawText(graphics, LanguageManager.get("account.login"), x + 24, y + 54, 10, Colors.EXTREME_LIGHT_THEME);
        if (loginKind == LoginKind.OFFLINE) {
            drawText(graphics, LanguageManager.get("account.hint"), x + 24, y + 142, 6, Colors.PINK);
            usernameField.draw(graphics, x + USERNAME_X, y + USERNAME_Y,
                    (int) ((graphics.mouseX() - panelLeft()) / panelScale()),
                    (int) ((graphics.mouseY() - panelTop()) / panelScale()));
            if (!message.isEmpty()) drawText(graphics, message, x + 24, y + 262, 6, 0xFFFF8A9B);
        } else {
            graphics.fill(x + 24, y + 144, x + panelWidth - 24, y + 218, 0x553A245B);
            drawText(graphics, LanguageManager.get("account.browser"), x + 36, y + 162, 7, Colors.EXTREME_LIGHT_THEME);
            drawText(graphics, LanguageManager.get("account.privacy"), x + 36, y + 180, 6, Colors.PINK);
        }
    }

    private String loginStatusKey() {
        if (login != null) return login.statusKey();
        if (pendingAccount == null) return "account.loading_profile";
        return pendingAccount.needsRefresh() ? "account.refreshing" : "account.please_wait";
    }

    private void drawLoginProgress(GuiGraphicsExtractor graphics) {
        RenderUtil.drawRoundedRect(graphics, 24, 100, PANEL_WIDTH - 24, 328, 12, 0xFF39245C);
        boolean saved = view == View.LOGGING_IN;
        drawCentered(graphics, saved ? "account.logging_in" : "account.signing_in", 136, 12, 0xFFFFFFFF);
        drawCentered(graphics, loginStatusKey(), 182, 8, Colors.EXTREME_LIGHT_THEME);
        int step = (int) (Util.getMillis() / 150L % 4);
        for (int index = 0; index < 4; index++) {
            int left = PANEL_WIDTH / 2 - 29 + index * 16;
            graphics.fill(left, 220, left + 10, 230, index == step ? 0xFFFFFFFF : Colors.LIGHT_THEME);
        }
        if (!saved) drawCentered(graphics, "account.locked", 253, 6, Colors.PINK);
    }

    private void drawCentered(GuiGraphicsExtractor graphics, String key, int top, float size, int color) {
        String text = LanguageManager.get(key);
        drawText(graphics, text, (PANEL_WIDTH - FontRegistry.GEIST.width(text, size)) / 2, top, size, color);
    }

    private void drawSaveConfirmation(GuiGraphicsExtractor graphics, int x, int y, int panelWidth) {
        drawText(graphics, LanguageManager.get("account.ready"), x + 24, y + 66, 14, Colors.EXTREME_LIGHT_THEME);
        drawText(graphics, LanguageManager.get("account.prompt"), x + 24, y + 96, 7, Colors.PINK);
        if (pendingAccount != null) {
            graphics.fill(x + 24, y + 126, x + panelWidth - 24, y + 178, 0x773A245B);
            drawText(graphics, pendingAccount.username(), x + 40, y + 139, 9, Colors.EXTREME_LIGHT_THEME);
            drawText(graphics, LoginKind.of(pendingAccount).label(), x + 40, y + 157, 6, Colors.PINK);
        }
    }

    private void drawText(GuiGraphicsExtractor graphics, String text, float x, float y, float size, int color) {
        FontRegistry.GEIST.drawString(graphics, text, size, x, y, color, true);
    }

    private record Control(AnimatedButton button, int left, int top) {
    }

    private void addButton(String key, int left, int top, int width, int height, boolean accent, Runnable action) {
        AnimatedButton button = new AnimatedButton(key, width, height,
                new Color(accent ? 0x5A3A9E : 0x29183F), new Color(accent ? Colors.PINK : Colors.LIGHT_THEME),
                new Color(accent ? 0x7049B8 : 0x3D285C), new Color(Colors.EXTREME_LIGHT_THEME), action);
        controls.add(new Control(button, left, top));
    }

    private void layoutButtons() {
        controls.clear();
        if (view == View.LOGGING_IN) return;
        if (login != null) {
            addButton("account.cancel", 200, 282, 160, 32, true, this::onClose);
            return;
        }
        addButton("account.back", 24, 386, 110, 28, false, this::onClose);
        switch (view) {
            case MANAGER -> {
                addButton("account.add", 406, 40, 130, 30, true, () -> {
                    usernameField.setValue("");
                    selectKind(LoginKind.MICROSOFT);
                });
                for (int row = 0; row < Math.min(5, savedAccounts.size() - accountScroll); row++) {
                    Account account = savedAccounts.get(accountScroll + row);
                    int top = 135 + row * ROW_HEIGHT;
                    if (!isCurrent(account)) addButton("account.use", 404, top, 68, 26, true, () -> loginSaved(account));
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
                if (offline) addButton("account.continue", 416, 212, 120, 32, true, this::submitOffline);
                else addButton("account.open", 24, 238, 512, 34, true, this::authorize);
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
        Account previous = lastClickedAccount;
        lastClickedAccount = null;
        if (login == null && view == View.MANAGER) {
            for (int row = 0; row < Math.min(5, savedAccounts.size() - accountScroll); row++) {
                if (!inside((int) mouseX, (int) mouseY, 20, 128 + row * ROW_HEIGHT, 384, 40)) continue;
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
                (int) ((mouseY - panelTop()) / panelScale()), 20, 128, 520, 240)) {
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

    @Override
    public boolean keyPressed(@NotNull KeyEvent event) {
        if (view == View.LOGGING_IN) return true;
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
