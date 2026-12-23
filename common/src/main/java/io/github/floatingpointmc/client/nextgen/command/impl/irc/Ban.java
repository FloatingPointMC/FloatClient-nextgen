package io.github.floatingpointmc.client.nextgen.command.impl.irc;

import io.github.floatingpointmc.client.irc.common.c2s.C2SModMessage;

public final class Ban extends TimedSanction {
    public Ban() {
        super("ban", C2SModMessage.Type.BAN);
    }
}
