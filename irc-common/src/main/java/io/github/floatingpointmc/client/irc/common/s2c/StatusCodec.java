package io.github.floatingpointmc.client.irc.common.s2c;

import io.github.floatingpointmc.fpt.codec.Codec;
import io.github.floatingpointmc.fpt.codec.VarLong;
import io.github.floatingpointmc.fpt.codec.exceptions.DecodeException;
import io.github.floatingpointmc.fpt.codec.exceptions.EncodeException;

import java.nio.ByteBuffer;
import java.util.Set;

final class StatusCodec<E extends Enum<E>, T extends StatusCodec.Status<E>> extends Codec<T> {
    interface Status<E> {
        E type();
        long duration();
        String reason();
    }

    interface Factory<E, T> {
        T create(E type, long duration, String reason);
    }

    private final Codec<E> types;
    private final Set<E> timed;
    private final Set<E> explained;
    private final Factory<E, T> factory;

    StatusCodec(String identity, Class<E> type, Set<E> timed, Set<E> explained, Factory<E, T> factory) {
        super(identity);
        this.types = Codec.enumCodec(type);
        this.timed = timed;
        this.explained = explained;
        this.factory = factory;
    }

    @Override
    public void encode(ByteBuffer buffer, T value) throws EncodeException {
        E type = value.type();
        types.encode(buffer, type);
        if (timed.contains(type)) VarLong.writeVarLong(buffer, value.duration());
        if (explained.contains(type)) Codec.stringCodec().encode(buffer, value.reason());
    }

    @Override
    public T decode(ByteBuffer buffer) throws DecodeException {
        E type = types.decode(buffer);
        long duration = timed.contains(type) ? VarLong.readVarLong(buffer) : 0;
        String reason = explained.contains(type) ? Codec.stringCodec().decode(buffer) : "";
        return factory.create(type, duration, reason);
    }
}
