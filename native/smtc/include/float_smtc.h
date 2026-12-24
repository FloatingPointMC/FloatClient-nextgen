#pragma once

#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

#ifdef _WIN32
#  ifdef FLOAT_SMTC_EXPORTS
#    define FLOAT_SMTC_API __declspec(dllexport)
#  else
#    define FLOAT_SMTC_API __declspec(dllimport)
#  endif
#else
#  define FLOAT_SMTC_API
#endif

typedef enum SmtcStatus {
    SMTC_OK = 0,
    SMTC_ERR_INVALID_ARG = -1,
    SMTC_ERR_NOT_INITIALIZED = -2,
    SMTC_ERR_INIT_FAILED = -3,
    SMTC_ERR_NO_SESSION = -4,
    SMTC_ERR_NO_THUMBNAIL = -5,
    SMTC_ERR_OUT_OF_MEMORY = -6,
    SMTC_ERR_WINRT = -7,
    SMTC_ERR_UNSUPPORTED = -8
} SmtcStatus;

typedef enum SmtcPlaybackState {
    SMTC_PLAYBACK_NONE = 0,
    SMTC_PLAYBACK_PLAYING = 1,
    SMTC_PLAYBACK_PAUSED = 2,
    SMTC_PLAYBACK_STOPPED = 3
} SmtcPlaybackState;

typedef enum SmtcCommand {
    SMTC_CMD_PLAY_PAUSE = 1,
    SMTC_CMD_NEXT = 2,
    SMTC_CMD_PREVIOUS = 3
} SmtcCommand;

/* Fixed 952-byte, 8-byte aligned snapshot matching Java FFM MemoryLayout. */
typedef struct SmtcSnapshot {
    int32_t has_session;          /* offset 0   */
    int32_t playback_state;       /* offset 4   */
    int64_t position_ms;          /* offset 8   */
    int64_t duration_ms;          /* offset 16  */
    int64_t last_updated_ms;      /* offset 24  */
    uint64_t track_fingerprint;   /* offset 32  */
    int32_t can_play_pause;       /* offset 40  */
    int32_t can_next;             /* offset 44  */
    int32_t can_previous;         /* offset 48  */
    int32_t has_thumbnail;        /* offset 52  */
    char app_id[128];             /* offset 56  */
    char title[256];              /* offset 184 */
    char artist[256];             /* offset 440 */
    char album[256];              /* offset 696 */
} SmtcSnapshot;                   /* size  952  */

FLOAT_SMTC_API int32_t smtc_init(void);
FLOAT_SMTC_API void smtc_shutdown(void);
FLOAT_SMTC_API int32_t smtc_poll(SmtcSnapshot* out_snapshot);
FLOAT_SMTC_API int32_t smtc_control(int32_t command);
FLOAT_SMTC_API int32_t smtc_read_thumbnail(uint8_t** out_data, uint32_t* out_size);
FLOAT_SMTC_API void smtc_free_bytes(uint8_t* ptr);

#ifdef __cplusplus
}
#endif
