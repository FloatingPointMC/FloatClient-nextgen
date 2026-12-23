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

package io.github.floatingpointmc.client.irc.common;

import io.github.floatingpointmc.client.irc.common.c2s.C2SChatMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SKeepAliveMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SLoginMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SLogoutMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SModMessage;
import io.github.floatingpointmc.client.irc.common.c2s.C2SRegisterMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CAcceptedMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CChatMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CDeniedMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CKeepAliveMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CKickMessage;
import io.github.floatingpointmc.fpt.codec.Codec;
import io.github.floatingpointmc.fpt.protocol.Protocol;

public class IRC {
    public static final Protocol PROTOCOL = Protocol.create("FloatClient", 8)
            .codec(Codec.defaultCodecMap()
                    .put(C2SModMessage.Type.class, Codec.enumCodec(C2SModMessage.Type.class))
                    .put(S2CAcceptedMessage.Type.class, Codec.enumCodec(S2CAcceptedMessage.Type.class))
                    .put(S2CChatMessage.UserRank.class, Codec.enumCodec(S2CChatMessage.UserRank.class))
                    .put(S2CDeniedMessage.Denial.class, S2CDeniedMessage.CODEC)
                    .put(S2CKickMessage.Kick.class, S2CKickMessage.CODEC))
            .registerC2S(C2SLoginMessage.class, C2SChatMessage.class, C2SLogoutMessage.class,
                    C2SKeepAliveMessage.class, C2SModMessage.class, C2SRegisterMessage.class)
            .registerS2C(S2CChatMessage.class, S2CAcceptedMessage.class, S2CDeniedMessage.class,
                    S2CKeepAliveMessage.class, S2CKickMessage.class);
}
