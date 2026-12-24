#include "float_smtc.h"

#include <cstdio>
#include <cstdint>

int main() {
    int32_t rc = smtc_init();
    std::printf("smtc_init() = %d\n", rc);
    if (rc != SMTC_OK) {
        return 1;
    }

    SmtcSnapshot snap{};
    rc = smtc_poll(&snap);
    std::printf("smtc_poll() = %d, has_session=%d, state=%d, pos=%lld/%lld ms, updated=%lld, fp=0x%016llx\n",
                rc,
                snap.has_session,
                snap.playback_state,
                static_cast<long long>(snap.position_ms),
                static_cast<long long>(snap.duration_ms),
                static_cast<long long>(snap.last_updated_ms),
                static_cast<unsigned long long>(snap.track_fingerprint));
    std::printf("  app_id = %s\n", snap.app_id);
    std::printf("  title  = %s\n", snap.title);
    std::printf("  artist = %s\n", snap.artist);
    std::printf("  album  = %s\n", snap.album);
    std::printf("  controls: pp=%d next=%d prev=%d thumb=%d\n",
                snap.can_play_pause, snap.can_next, snap.can_previous, snap.has_thumbnail);

    if (snap.has_thumbnail) {
        uint8_t* data = nullptr;
        uint32_t size = 0;
        int32_t trc = smtc_read_thumbnail(&data, &size);
        std::printf("smtc_read_thumbnail() = %d, bytes=%u\n", trc, size);
        if (data) {
            smtc_free_bytes(data);
        }
    }

    smtc_shutdown();
    std::printf("smtc_shutdown() done\n");
    return 0;
}
