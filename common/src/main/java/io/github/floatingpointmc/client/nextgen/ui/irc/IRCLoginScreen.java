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
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.PreeditEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringUtil;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;

public final class IRCLoginScreen extends Screen {
    private static final Identifier BACKGROUND = Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/background.png");
    private final boolean register;
    private final Screen parent;
    private CheckedBox username;
    private PasswordBox password;
    private CheckedBox email;
    private CheckedBox inviteCode;
    private String error;

    public IRCLoginScreen(boolean register, Screen parent) {
        super(Component.literal(register ? "IRC Register" : "IRC Login"));
        this.register = register;
        this.parent = parent;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    protected void init() {
        int left = width / 2 - 100;
        int top = height / 2 - (register ? 70 : 34);
        if (username == null) {
            username = new CheckedBox(font, LanguageManager.get("irc.username"), CredentialRules.MAX_USERNAME_LENGTH);
            username.insertText(System.getenv().getOrDefault("FLOAT_IRC_USERNAME", ""));
            password = new PasswordBox(font);
            if (register) {
                email = new CheckedBox(font, LanguageManager.get("irc.email"), 254);
                inviteCode = new CheckedBox(font, LanguageManager.get("irc.invite"), 128);
            }
        }
        username.setPosition(left, top);
        password.setPosition(left, top + 36);
        addRenderableWidget(username);
        addRenderableWidget(password);
        if (register) {
            email.setPosition(left, top + 72);
            inviteCode.setPosition(left, top + 108);
            addRenderableWidget(email);
            addRenderableWidget(inviteCode);
        }
        int buttons = top + (register ? 144 : 72);
        addRenderableWidget(Button.builder(Component.literal(LanguageManager.get(register ? "irc.register" : "irc.login")), _ -> submit())
                .bounds(left, buttons, 96, 20).build());
        addRenderableWidget(Button.builder(Component.literal(LanguageManager.get("gui.cancel")), _ -> onClose())
                .bounds(left + 104, buttons, 96, 20).build());
    }

    @Override
    protected void setInitialFocus() {
        setInitialFocus(username.getValue().isBlank() ? username : password);
    }

    @Override
    public void extractRenderState(@NotNull GuiGraphicsExtractor graphics) {
        if (Minecraft.getInstance().level == null) {
            RenderUtil.drawImage(graphics, BACKGROUND, 0, 0, width, height);
        }
        super.extractRenderState(graphics);
        graphics.centeredText(font, title, width / 2, username.getY() - 34, 0xFFFFFFFF);
        if (error != null) graphics.centeredText(font, Component.literal(error), width / 2, username.getY() - 23, 0xFFFF7777);
        drawLabel(graphics, username);
        drawLabel(graphics, password);
        if (register) {
            drawLabel(graphics, email);
            drawLabel(graphics, inviteCode);
        }
    }

    private void drawLabel(GuiGraphicsExtractor graphics, EditBox field) {
        graphics.text(font, field.getMessage(), field.getX(), field.getY() - 12, 0xFFFFFFFF);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isConfirmation() && getFocused() instanceof EditBox) {
            submit();
            return true;
        }
        return super.keyPressed(event);
    }

    private void submit() {
        String address = register ? email.getValue().strip() : "";
        String code = register ? inviteCode.getValue().strip() : "";
        if (username.rejected || !CredentialRules.validUsername(username.getValue())) {
            error = LanguageManager.get("irc.error.username").formatted(CredentialRules.MAX_USERNAME_LENGTH);
            setFocused(username);
        } else if (password.rejected || !(register
                ? CredentialRules.validPassword(password.characters, password.getValue().length())
                : CredentialRules.validLoginPassword(password.characters, password.getValue().length()))) {
            error = password.rejected ? LanguageManager.get("irc.error.password_input")
                    : LanguageManager.get("irc.error.password").formatted(
                            CredentialRules.MIN_PASSWORD_LENGTH, CredentialRules.MAX_PASSWORD_LENGTH);
            setFocused(password);
        } else if (register && (email.rejected || !RequestRules.validEmail(address))) {
            error = LanguageManager.get("irc.error.email");
            setFocused(email);
        } else if (register && (inviteCode.rejected || !RequestRules.validInviteCode(code))) {
            error = LanguageManager.get("irc.error.invite");
            setFocused(inviteCode);
        } else {
            try {
                IRCGame.authenticate(register, username.getValue(), password.characters, password.getValue().length(), address, code);
            } finally {
                onClose();
            }
        }
    }

    @Override
    public void removed() {
        Arrays.fill(password.characters, 0);
        password.setValue("");
        username.setValue("");
        if (register) {
            email.setValue("");
            inviteCode.setValue("");
        }
        super.removed();
    }

    private final class CheckedBox extends EditBox {
        private final int limit;
        private boolean rejected;

        CheckedBox(Font font, String label, int limit) {
            super(font, 200, 20, Component.literal(label));
            this.limit = limit;
            setMaxLength(limit);
            setResponder(_ -> {
                rejected = false;
                error = null;
            });
        }

        @Override
        public void insertText(@NotNull String text) {
            int remaining = limit - getValue().length() + getHighlighted().length();
            if (text.length() > remaining || !StringUtil.filterText(text).equals(text)) {
                rejected = true;
                error = LanguageManager.get("irc.error.input");
                return;
            }
            super.insertText(text);
        }
    }

    private final class PasswordBox extends EditBox {
        private final int[] characters = new int[CredentialRules.MAX_PASSWORD_LENGTH];
        private boolean rejected;

        PasswordBox(Font font) {
            super(font, 200, 20, Component.literal(LanguageManager.get("irc.password")));
            setMaxLength(characters.length);
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            return event.isCopy() || event.isCut() || super.keyPressed(event);
        }

        @Override
        public boolean preeditUpdated(PreeditEvent event) {
            return true;
        }

        @Override
        public void insertText(@NotNull String text) {
            int previous = getValue().length();
            int selected = getHighlighted().length();
            if (text.isEmpty() && selected == 0) return;
            int count = text.codePointCount(0, text.length());
            if (count > characters.length - previous + selected || !text.codePoints().allMatch(CredentialRules::validPasswordCodePoint)) {
                rejected = true;
                error = LanguageManager.get("irc.error.password_input");
                return;
            }
            super.insertText("*".repeat(count));
            rejected = false;
            error = null;
            int end = getCursorPosition();
            int start = end - count;
            System.arraycopy(characters, start + selected, characters, end, previous - start - selected);
            var points = text.codePoints().iterator();
            for (int index = start; index < end; index++) characters[index] = points.nextInt();
            Arrays.fill(characters, getValue().length(), characters.length, 0);
        }

        @Override
        public void deleteCharsToPos(int position) {
            if (getHighlighted().isEmpty()) moveCursorTo(position, true);
            insertText("");
        }
    }
}
