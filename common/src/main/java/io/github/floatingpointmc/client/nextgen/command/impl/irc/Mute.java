package io.github.floatingpointmc.client.nextgen.command.impl.irc;

import io.github.floatingpointmc.client.irc.common.c2s.C2SModMessage;

public final class Mute extends TimedSanction {
    public Mute() {
        super("mute", C2SModMessage.Type.MUTE);
    }
}
