package io.github.floatingpointmc.client.nextgen.mixin.impl;

import io.github.floatingpointmc.client.nextgen.irc.IRCChatInput;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.regex.Pattern;

@Mixin(EditBox.class)
public abstract class EditBoxMixin implements IRCChatInput {
    @Unique private static final int IRC_INPUT_LIMIT = 256;
    @Unique private static final Pattern IRC_COMMAND = Pattern.compile("(?i)^\\p{javaWhitespace}*\\.(irc|ban|mute|kick|unban|unmute)(?:\\s|$)");
    @Shadow private int maxLength;
    @Shadow private int cursorPos;
    @Shadow private int highlightPos;
    @Shadow private String value;
    @Unique private int floatClient$chatLimit;
    @Unique private boolean floatClient$rejected;

    @Override
    public void floatClient$enableIrcInput() {
        floatClient$chatLimit = maxLength;
    }

    @Override
    public boolean floatClient$inputRejected() {
        return floatClient$rejected;
    }

    @Inject(method = "insertText", at = @At("HEAD"), cancellable = true)
    private void onInsert(String input, CallbackInfo callback) {
        if (floatClient$chatLimit == 0) return;
        int start = Math.min(cursorPos, highlightPos);
        int end = Math.max(cursorPos, highlightPos);
        floatClient$checkInput(value.substring(0, start) + input + value.substring(end), callback);
    }

    @Inject(method = "setValue", at = @At("HEAD"), cancellable = true)
    private void onSetValue(String value, CallbackInfo callback) {
        if (floatClient$chatLimit != 0) floatClient$checkInput(value, callback);
    }

    @Unique
    private void floatClient$checkInput(String next, CallbackInfo callback) {
        boolean irc = IRC_COMMAND.matcher(next).find();
        if (irc && (next.length() > IRC_INPUT_LIMIT || !StringUtil.filterText(next).equals(next))) {
            floatClient$rejected = true;
            PlayerUtil.addMessage(Component.literal(LanguageManager.get("irc.error.input")), "IRC");
            callback.cancel();
            return;
        }
        maxLength = irc ? IRC_INPUT_LIMIT : floatClient$chatLimit;
    }

    @Inject(method = "onValueChange", at = @At("HEAD"))
    private void onEdit(String value, CallbackInfo callback) {
        floatClient$rejected = false;
    }
}
