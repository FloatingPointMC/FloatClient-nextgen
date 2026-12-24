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

package io.github.floatingpointmc.client.nextgen.ui.irc;

import io.github.floatingpointmc.client.irc.common.CredentialRules;
import io.github.floatingpointmc.client.irc.common.RequestRules;
import io.github.floatingpointmc.client.nextgen.irc.IRCGame;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.component.impl.AnimatedButton;
import io.github.floatingpointmc.client.nextgen.ui.component.impl.InputField;
import io.github.floatingpointmc.client.nextgen.ui.component.impl.PasswordField;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.font.WrappedText;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringUtil;
import net.minecraft.util.Util;
import org.jetbrains.annotations.NotNull;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class IRCScreen extends Screen {
    private static final Identifier BACKGROUND = Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/background.png");
    private static final int PANEL_WIDTH = 440;
    private static final int PAD = 24;
    private static final int FIELD_WIDTH = PANEL_WIDTH - PAD * 2;
    private static final int FIELD_HEIGHT = 26;
    private static final int STATUS_ONLINE = 0xFF5AD27D;
    private static final int STATUS_BUSY = 0xFFE6B450;
    private static final int ERROR_COLOR = 0xFFFF8A9B;

    private final Screen parent;
    private final Spring entrance = new Spring(0);
    private final List<Control> controls = new ArrayList<>();
    private final List<FocusItem> tabOrder = new ArrayList<>();

    private InputField usernameField;
    private PasswordField passwordField;
    private InputField emailField;
    private InputField inviteField;
    private boolean usernameRejected;
    private boolean emailRejected;
    private boolean inviteRejected;

    private boolean register;
    private boolean wasBusy;
    private boolean wasRegistering;
    private String lastSubmittedUser = "";
    private String error;
    private int focusedIndex = -1;
    private View currentView;

    private int statusTop;
    private int statusHeight;
    private int formTop;
    private int panelHeight = 280;

    private enum View { ONLINE, BUSY, AUTH }

    private record Control(AnimatedButton button, int x, int y) {}

    private record FocusItem(EditBox field, AnimatedButton button) {}

    public IRCScreen(Screen parent) {
        super(Component.literal(LanguageManager.get("irc.ui.title")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (usernameField == null) {
            usernameField = new InputField("irc.ui.username.placeholder", FIELD_WIDTH, FIELD_HEIGHT,
                    CredentialRules.MAX_USERNAME_LENGTH, text -> StringUtil.filterText(text).equals(text));
            usernameField.setResponder(_ -> {
                usernameRejected = false;
                error = null;
            });
            usernameField.setOnRejected(() -> {
                usernameRejected = true;
                error = LanguageManager.get("irc.error.input");
            });
            String envUser = System.getenv().getOrDefault("FLOAT_IRC_USERNAME", "");
            if (!envUser.isEmpty()) usernameField.insertText(envUser);

            passwordField = new PasswordField("irc.ui.password.placeholder", FIELD_WIDTH, FIELD_HEIGHT,
                    CredentialRules.MAX_PASSWORD_LENGTH, CredentialRules::validPasswordCodePoint);
            passwordField.setOnChange(() -> error = null);
            passwordField.setOnRejected(() -> error = LanguageManager.get("irc.error.password_input"));

            emailField = new InputField("irc.ui.email.placeholder", FIELD_WIDTH, FIELD_HEIGHT,
                    254, text -> StringUtil.filterText(text).equals(text));
            emailField.setResponder(_ -> {
                emailRejected = false;
                error = null;
            });
            emailField.setOnRejected(() -> {
                emailRejected = true;
                error = LanguageManager.get("irc.error.input");
            });

            inviteField = new InputField("irc.ui.invite.placeholder", FIELD_WIDTH, FIELD_HEIGHT,
                    128, text -> StringUtil.filterText(text).equals(text));
            inviteField.setResponder(_ -> {
                inviteRejected = false;
                error = null;
            });
            inviteField.setOnRejected(() -> {
                inviteRejected = true;
                error = LanguageManager.get("irc.error.input");
            });
        }
        rebuildLayout(true);
    }

    private View resolveView() {
        if (IRCGame.onlineUsername() != null) return View.ONLINE;
        if (IRCGame.hasSession()) return View.BUSY;
        return View.AUTH;
    }

    private void rebuildLayout(boolean setInitialFocus) {
        currentView = resolveView();
        controls.clear();
        tabOrder.clear();
        focusedIndex = -1;

        String statusText = IRCGame.status();
        WrappedText wrapped = WrappedText.of(FontRegistry.GEIST, statusText, 5f, FIELD_WIDTH - 28f);
        statusTop = 62;
        statusHeight = Math.max(30, (int) Math.ceil(wrapped.height()) + 16);

        if (currentView == View.ONLINE) {
            panelHeight = statusTop + statusHeight + 128;
            int footerY = panelHeight - 44;
            AnimatedButton back = new AnimatedButton("gui.back", 104, 28, false, this::onClose);
            AnimatedButton logout = new AnimatedButton("irc.logout", 116, 28, false, IRCGame::logout);
            controls.add(new Control(back, PAD, footerY));
            controls.add(new Control(logout, PANEL_WIDTH - PAD - 116, footerY));
            tabOrder.add(new FocusItem(null, logout));
            tabOrder.add(new FocusItem(null, back));
            blurAllFields();
        } else if (currentView == View.BUSY) {
            panelHeight = statusTop + statusHeight + 150;
            int footerY = panelHeight - 44;
            AnimatedButton back = new AnimatedButton("gui.back", 104, 28, false, this::onClose);
            controls.add(new Control(back, PAD, footerY));
            tabOrder.add(new FocusItem(null, back));
            blurAllFields();
        } else {
            int toggleY = statusTop + statusHeight + 14;
            formTop = toggleY + 42;
            int fieldsHeight = register ? 198 : 96;
            panelHeight = formTop + fieldsHeight + 66;
            int footerY = panelHeight - 44;

            AnimatedButton loginTab = new AnimatedButton("irc.ui.switch_login", 112, 26, !register, () -> switchMode(false));
            AnimatedButton regTab = new AnimatedButton("irc.ui.switch_register", 112, 26, register, () -> switchMode(true));
            controls.add(new Control(loginTab, PAD, toggleY));
            controls.add(new Control(regTab, PAD + 120, toggleY));

            AnimatedButton back = new AnimatedButton("gui.back", 104, 28, false, this::onClose);
            AnimatedButton submit = new AnimatedButton(register ? "irc.register" : "irc.login", 132, 28, true, this::submit);
            controls.add(new Control(back, PAD, footerY));
            controls.add(new Control(submit, PANEL_WIDTH - PAD - 132, footerY));

            tabOrder.add(new FocusItem(null, loginTab));
            tabOrder.add(new FocusItem(null, regTab));
            tabOrder.add(new FocusItem(usernameField, null));
            tabOrder.add(new FocusItem(passwordField, null));
            if (register) {
                tabOrder.add(new FocusItem(emailField, null));
                tabOrder.add(new FocusItem(inviteField, null));
            }
            tabOrder.add(new FocusItem(null, submit));
            tabOrder.add(new FocusItem(null, back));

            if (setInitialFocus) {
                blurAllFields();
                EditBox initial = usernameField.getValue().isBlank() ? usernameField : passwordField;
                initial.setFocused(true);
            }
        }
    }

    private void switchMode(boolean toRegister) {
        if (this.register == toRegister) return;
        this.register = toRegister;
        this.error = null;
        rebuildLayout(true);
    }

    private void blurAllFields() {
        usernameField.setFocused(false);
        passwordField.setFocused(false);
        emailField.setFocused(false);
        inviteField.setFocused(false);
    }

    private EditBox activeField() {
        if (usernameField.isFocused()) return usernameField;
        if (passwordField.isFocused()) return passwordField;
        if (register && emailField.isFocused()) return emailField;
        if (register && inviteField.isFocused()) return inviteField;
        return null;
    }

    private float panelScale() {
        return Math.min(1f, Math.min(Math.max(1, width - 20f) / PANEL_WIDTH, Math.max(1, height - 20f) / Math.max(260, panelHeight)));
    }

    private float panelLeft() {
        return (width - PANEL_WIDTH * panelScale()) / 2f;
    }

    private float panelTop() {
        return (height - panelHeight * panelScale()) / 2f;
    }

    @Override
    public void tick() {
        super.tick();
        View next = resolveView();
        boolean busyNow = IRCGame.hasSession();
        if (wasBusy && !busyNow && wasRegistering && !lastSubmittedUser.isEmpty()) {
            String expected = LanguageManager.get("irc.registered").formatted(lastSubmittedUser.toLowerCase(Locale.ROOT));
            if (IRCGame.status().equals(expected)) {
                register = false;
                passwordField.wipe();
                emailField.setValue("");
                inviteField.setValue("");
                error = null;
            }
            wasRegistering = false;
        }
        wasBusy = busyNow;
        if (next != currentView) {
            rebuildLayout(next == View.AUTH);
        }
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

        graphics.pose().pushMatrix();
        graphics.pose().translate(panelLeft(), panelTop() + lift).scale(scale);

        BlurUtil.blurKawase(graphics, 2, 2, RenderUtil.glassMask(graphics, 0, 0, PANEL_WIDTH, panelHeight, GlassStyle.PANEL, alpha));
        RenderUtil.glass(graphics, 0, 0, PANEL_WIDTH, panelHeight, GlassStyle.PANEL,
                MathUtil.reAlpha(Colors.PANEL, Math.round((Colors.PANEL >>> 24) * progress)));

        // Header
        FontRegistry.GEIST_BOLD.drawString(graphics, LanguageManager.get("irc.ui.title"), 9f, PAD, 18,
                MathUtil.reAlpha(Colors.MENU_TITLE, alpha), false);
        FontRegistry.GEIST.drawString(graphics, LanguageManager.get("irc.ui.subtitle"), 4.6f, PAD, 40,
                MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);
        drawStatusBadge(graphics, alpha);

        // Status strip
        String statusText = IRCGame.status();
        WrappedText wrapped = WrappedText.of(FontRegistry.GEIST, statusText, 5f, FIELD_WIDTH - 28f);
        int nextStatusH = Math.max(30, (int) Math.ceil(wrapped.height()) + 16);
        if (nextStatusH != statusHeight) {
            rebuildLayout(false);
        }
        RenderUtil.drawRoundedRect(graphics, PAD, statusTop, PANEL_WIDTH - PAD, statusTop + statusHeight,
                GlassStyle.CONTROL, MathUtil.reAlpha(Colors.INSET, Math.round((Colors.INSET >>> 24) * progress)));
        int dotColor = currentView == View.ONLINE ? STATUS_ONLINE : currentView == View.BUSY ? STATUS_BUSY : Colors.CLICK_ICON;
        float dotY = statusTop + statusHeight / 2f;
        RenderUtil.drawRoundedRect(graphics, PAD + 10, dotY - 2.5f, PAD + 15, dotY + 2.5f, 2.5f,
                MathUtil.reAlpha(dotColor, alpha));
        wrapped.draw(graphics, PAD + 22, statusTop + (statusHeight - wrapped.height()) / 2f,
                MathUtil.reAlpha(Colors.SECONDARY, alpha));

        switch (currentView) {
            case ONLINE -> drawOnlineBody(graphics, alpha);
            case BUSY -> drawBusyBody(graphics, alpha);
            case AUTH -> drawAuthBody(graphics, mouseX, mouseY, alpha, progress);
        }

        // Divider above footer
        graphics.fill(PAD, panelHeight - 56, PANEL_WIDTH - PAD, panelHeight - 55,
                MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * progress)));

        for (Control control : controls) {
            control.button.draw(graphics, control.x, control.y, mouseX, mouseY);
        }
        graphics.pose().popMatrix();
    }

    private void drawStatusBadge(GuiGraphicsExtractor graphics, int alpha) {
        String key = currentView == View.ONLINE ? "irc.ui.status.online"
                : currentView == View.BUSY ? "irc.ui.status.busy" : "irc.ui.status.guest";
        String label = LanguageManager.get(key);
        int dotColor = currentView == View.ONLINE ? STATUS_ONLINE : currentView == View.BUSY ? STATUS_BUSY : Colors.CLICK_ICON;
        float textW = FontRegistry.GEIST.width(label, 4.4f);
        float textH = FontRegistry.GEIST.height(label, 4.4f);
        float badgeW = textW + 22f;
        float badgeH = 18f;
        float bx = PANEL_WIDTH - PAD - badgeW;
        float by = 22f;
        RenderUtil.drawRoundedRect(graphics, bx, by, bx + badgeW, by + badgeH, badgeH / 2f,
                MathUtil.reAlpha(Colors.INSET, Math.round(alpha * 0.72f)));
        RenderUtil.drawRoundedOutline(graphics, bx, by, bx + badgeW, by + badgeH, badgeH / 2f, 0.75f,
                MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * (alpha / 255f))));
        RenderUtil.drawRoundedRect(graphics, bx + 7, by + 6.5f, bx + 12, by + 11.5f, 2.5f,
                MathUtil.reAlpha(dotColor, alpha));
        FontRegistry.GEIST.drawString(graphics, label, 4.4f, bx + 16, by + (badgeH - textH) / 2f,
                MathUtil.reAlpha(Colors.SECONDARY, alpha), false);
    }

    private void drawOnlineBody(GuiGraphicsExtractor graphics, int alpha) {
        int cardTop = statusTop + statusHeight + 16;
        int cardBottom = cardTop + 56;
        RenderUtil.drawRoundedRect(graphics, PAD, cardTop, PANEL_WIDTH - PAD, cardBottom,
                GlassStyle.CONTROL, MathUtil.reAlpha(Colors.INSET, Math.round((Colors.INSET >>> 24) * (alpha / 255f))));
        RenderUtil.drawRoundedOutline(graphics, PAD, cardTop, PANEL_WIDTH - PAD, cardBottom,
                GlassStyle.CONTROL, 0.75f, MathUtil.reAlpha(0xFFFFFF, Math.round(alpha * 0.08f)));

        String name = IRCGame.onlineUsername();
        if (name == null) name = "";
        FontRegistry.GEIST.drawString(graphics, LanguageManager.get("irc.username").toUpperCase(Locale.ROOT), 3.8f,
                PAD + 14, cardTop + 11, MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);
        FontRegistry.GEIST_BOLD.drawString(graphics, name, 8f, PAD + 14, cardTop + 23,
                MathUtil.reAlpha(Colors.PRIMARY, alpha), false);

        FontRegistry.GEIST.drawString(graphics, LanguageManager.get("irc.ui.chat_hint"), 4.6f,
                PAD, cardBottom + 10, MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);
    }

    private void drawBusyBody(GuiGraphicsExtractor graphics, int alpha) {
        int cardTop = statusTop + statusHeight + 16;
        int cardBottom = cardTop + 76;
        RenderUtil.drawRoundedRect(graphics, PAD, cardTop, PANEL_WIDTH - PAD, cardBottom,
                GlassStyle.CONTROL, MathUtil.reAlpha(Colors.INSET, Math.round((Colors.INSET >>> 24) * (alpha / 255f))));
        double phase = Util.getMillis() / 220.0;
        Color off = new Color(Colors.CONTROL_OFF, true);
        Color on = new Color(Colors.PRIMARY, true);
        for (int i = 0; i < 4; i++) {
            int left = PANEL_WIDTH / 2 - 29 + i * 16;
            float pulse = (float) (0.5 + 0.5 * Math.sin(phase - i * 0.7));
            int dot = MathUtil.reAlpha(MathUtil.interpolate(off, on, pulse).getRGB(), alpha);
            RenderUtil.drawRoundedRect(graphics, left, cardTop + 26, left + 10, cardTop + 36, 5, dot);
        }
        String hint = LanguageManager.get("irc.ui.working");
        FontRegistry.GEIST.drawString(graphics, hint, 4.8f,
                (PANEL_WIDTH - FontRegistry.GEIST.width(hint, 4.8f)) / 2f, cardTop + 48,
                MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);
    }

    private void drawAuthBody(GuiGraphicsExtractor graphics, int mouseX, int mouseY, int alpha, float progress) {
        int labelColor = MathUtil.reAlpha(Colors.MENU_CAPTION, alpha);
        drawLabeledField(graphics, LanguageManager.get("irc.username"), usernameField, PAD, formTop, mouseX, mouseY, labelColor);
        drawLabeledField(graphics, LanguageManager.get("irc.password"), passwordField, PAD, formTop + 50, mouseX, mouseY, labelColor);
        if (register) {
            drawLabeledField(graphics, LanguageManager.get("irc.email"), emailField, PAD, formTop + 100, mouseX, mouseY, labelColor);
            drawLabeledField(graphics, LanguageManager.get("irc.invite"), inviteField, PAD, formTop + 150, mouseX, mouseY, labelColor);
        }
        if (error != null && !error.isEmpty()) {
            float errY = panelHeight - 74;
            FontRegistry.GEIST.drawString(graphics, error, 4.5f, PAD, errY,
                    MathUtil.reAlpha(ERROR_COLOR, Math.round(255 * progress)), false);
        }
    }

    private static void drawLabeledField(GuiGraphicsExtractor graphics, String label, EditBox field,
                                         int x, int y, int mouseX, int mouseY, int labelColor) {
        FontRegistry.GEIST.drawString(graphics, label, 4.5f, x, y, labelColor, false);
        int fy = y + 14;
        if (field instanceof InputField input) input.draw(graphics, x, fy, mouseX, mouseY);
        else if (field instanceof PasswordField password) password.draw(graphics, x, fy, mouseX, mouseY);
    }

    private void submit() {
        if (currentView != View.AUTH) return;
        String user = usernameField.getValue();
        String address = register ? emailField.getValue().strip() : "";
        String code = register ? inviteField.getValue().strip() : "";
        if (usernameRejected || !CredentialRules.validUsername(user)) {
            error = LanguageManager.get("irc.error.username").formatted(CredentialRules.MAX_USERNAME_LENGTH);
            focusField(usernameField);
            return;
        }
        boolean validPassword = register
                ? CredentialRules.validPassword(passwordField.characters(), passwordField.codePointLength())
                : CredentialRules.validLoginPassword(passwordField.characters(), passwordField.codePointLength());
        if (passwordField.isRejected() || !validPassword) {
            error = passwordField.isRejected()
                    ? LanguageManager.get("irc.error.password_input")
                    : LanguageManager.get("irc.error.password").formatted(
                    CredentialRules.MIN_PASSWORD_LENGTH, CredentialRules.MAX_PASSWORD_LENGTH);
            focusField(passwordField);
            return;
        }
        if (register && (emailRejected || !RequestRules.validEmail(address))) {
            error = LanguageManager.get("irc.error.email");
            focusField(emailField);
            return;
        }
        if (register && (inviteRejected || !RequestRules.validInviteCode(code))) {
            error = LanguageManager.get("irc.error.invite");
            focusField(inviteField);
            return;
        }
        error = null;
        lastSubmittedUser = user;
        wasRegistering = register;
        wasBusy = true;
        IRCGame.authenticate(register, user, passwordField.characters(), passwordField.codePointLength(), address, code);
        rebuildLayout(false);
    }

    private void focusField(EditBox target) {
        setFocusItem(-1);
        blurAllFields();
        target.setFocused(true);
    }

    private void setFocusItem(int index) {
        if (focusedIndex >= 0 && focusedIndex < tabOrder.size()) {
            FocusItem prev = tabOrder.get(focusedIndex);
            if (prev.button != null) prev.button.setFocused(false);
            if (prev.field != null) prev.field.setFocused(false);
        }
        focusedIndex = index;
        if (focusedIndex >= 0 && focusedIndex < tabOrder.size()) {
            FocusItem item = tabOrder.get(focusedIndex);
            if (item.button != null) item.button.setFocused(true);
            if (item.field != null) item.field.setFocused(true);
        }
    }

    private void cycleFocus(boolean reverse) {
        if (tabOrder.isEmpty()) return;
        int current = focusedIndex;
        EditBox active = activeField();
        if (active != null) {
            for (int i = 0; i < tabOrder.size(); i++) {
                if (tabOrder.get(i).field == active) {
                    current = i;
                    break;
                }
            }
        }
        if (current < 0 && reverse) current = 0;
        int next = Math.floorMod(current + (reverse ? -1 : 1), tabOrder.size());
        blurAllFields();
        setFocusItem(next);
    }

    @Override
    public boolean mouseClicked(@NotNull MouseButtonEvent event, boolean doubleClick) {
        if (!event.isLeftMouse()) return false;
        float scale = panelScale();
        double mx = (event.x() - panelLeft()) / scale;
        double my = (event.y() - panelTop()) / scale;
        setFocusItem(-1);

        if (currentView == View.AUTH) {
            usernameField.click(PAD, formTop + 14, mx, my, doubleClick);
            passwordField.click(PAD, formTop + 64, mx, my, doubleClick);
            if (register) {
                emailField.click(PAD, formTop + 114, mx, my, doubleClick);
                inviteField.click(PAD, formTop + 164, mx, my, doubleClick);
            }
            if (activeField() != null) return true;
        }
        for (Control control : List.copyOf(controls)) {
            control.button.click(control.x, control.y, mx, my);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(@NotNull MouseButtonEvent event, double dx, double dy) {
        if (currentView == View.AUTH && event.isLeftMouse()) {
            double mx = (event.x() - panelLeft()) / panelScale();
            EditBox active = activeField();
            if (active instanceof InputField input) {
                input.drag(PAD, mx);
                return true;
            }
            if (active instanceof PasswordField password) {
                password.drag(PAD, mx);
                return true;
            }
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean keyPressed(@NotNull KeyEvent event) {
        if (event.isCycleFocus()) {
            cycleFocus(event.hasShiftDown());
            return true;
        }
        EditBox active = activeField();
        if (active != null) {
            if (event.isEscape()) {
                blurAllFields();
                return true;
            }
            if (event.isConfirmation()) {
                if (active == usernameField && passwordField.codePointLength() == 0) {
                    focusField(passwordField);
                } else {
                    submit();
                }
                return true;
            }
            return active.keyPressed(event);
        }
        if (focusedIndex >= 0 && focusedIndex < tabOrder.size() && event.isSelection()) {
            AnimatedButton btn = tabOrder.get(focusedIndex).button;
            if (btn != null && !event.repeat()) btn.activate();
            return true;
        }
        if (event.isEscape()) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(@NotNull CharacterEvent event) {
        EditBox active = activeField();
        if (active != null) return active.charTyped(event);
        return super.charTyped(event);
    }

    @Override
    public boolean isInputCaptured() {
        return activeField() != null || super.isInputCaptured();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return activeField() == null && super.shouldCloseOnEsc();
    }

    @Override
    public void removed() {
        if (passwordField != null) passwordField.wipe();
        if (usernameField != null) usernameField.setValue("");
        if (emailField != null) emailField.setValue("");
        if (inviteField != null) inviteField.setValue("");
        super.removed();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
