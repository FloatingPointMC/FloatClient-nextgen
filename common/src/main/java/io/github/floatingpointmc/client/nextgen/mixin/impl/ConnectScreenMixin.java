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

package io.github.floatingpointmc.client.nextgen.mixin.impl;

import io.github.floatingpointmc.client.nextgen.ui.multiplayer.ConnectionSession;
import io.github.floatingpointmc.client.nextgen.ui.multiplayer.FloatConnectingView;
import io.netty.channel.ChannelFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ConnectScreen.class)
public abstract class ConnectScreenMixin extends Screen {
    @Shadow private volatile Connection connection;
    @Shadow private ChannelFuture channelFuture;
    @Shadow private volatile boolean aborted;
    @Shadow @Final private Screen parent;
    @Shadow private Component status;
    @Shadow private long lastNarration;

    @Unique private FloatConnectingView floatclient$view;

    protected ConnectScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "startConnecting", at = @At("HEAD"))
    private static void floatclient$captureAttempt(Screen parent, Minecraft mc, ServerAddress address,
                                                   ServerData serverData, boolean quickPlay,
                                                   TransferState transferState, CallbackInfo ci) {
        if (!(mc.gui.screen() instanceof ConnectScreen)) {
            ConnectionSession.recordAttempt(parent, address, serverData, quickPlay, transferState);
        }
    }

    @Inject(method = "init", at = @At("HEAD"), cancellable = true)
    private void floatclient$initView(CallbackInfo ci) {
        floatclient$view = new FloatConnectingView(this::floatclient$abortAndClose);
        ci.cancel();
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void floatclient$renderView(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        long now = Util.getMillis();
        if (now - lastNarration > 2000L) {
            lastNarration = now;
            minecraft.getNarrator().saySystemNow(Component.translatable("narrator.joining"));
        }
        if (floatclient$view == null) {
            floatclient$view = new FloatConnectingView(this::floatclient$abortAndClose);
        }
        floatclient$view.render(graphics, minecraft, width, height, status);
        ci.cancel();
    }

    @Unique
    private void floatclient$abortAndClose() {
        ConnectionSession.setAutoReconnectEnabled(false);
        synchronized (this) {
            aborted = true;
            if (channelFuture != null) {
                channelFuture.cancel(true);
                channelFuture = null;
            }
            if (connection != null) {
                connection.disconnect(ConnectScreen.ABORT_CONNECTION);
            }
        }
        minecraft.gui.setScreen(ConnectionSession.resolveReturnScreen(parent));
    }

    @Override
    public boolean mouseClicked(@NotNull MouseButtonEvent event, boolean doubleClick) {
        if (event.isLeftMouse() && floatclient$view != null) {
            return floatclient$view.mouseClicked(event.x(), event.y(), width, height);
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(@NotNull KeyEvent event) {
        if (event.isEscape()) {
            floatclient$abortAndClose();
            return true;
        }
        return super.keyPressed(event);
    }
}
