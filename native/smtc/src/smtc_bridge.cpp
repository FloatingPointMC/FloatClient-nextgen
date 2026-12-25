#define WIN32_LEAN_AND_MEAN
#define NOMINMAX
#include <Windows.h>

#include "float_smtc.h"

#include <algorithm>
#include <cctype>
#include <chrono>
#include <cstddef>
#include <cstring>
#include <cwchar>
#include <mutex>
#include <new>
#include <string>

#include <winrt/base.h>
#include <winrt/Windows.Foundation.h>
#include <winrt/Windows.Foundation.Collections.h>
#include <winrt/Windows.Media.Control.h>
#include <winrt/Windows.Storage.Streams.h>

static_assert(sizeof(SmtcSnapshot) == 952, "SmtcSnapshot size must be 952 bytes");
static_assert(offsetof(SmtcSnapshot, has_session) == 0, "has_session offset mismatch");
static_assert(offsetof(SmtcSnapshot, playback_state) == 4, "playback_state offset mismatch");
static_assert(offsetof(SmtcSnapshot, position_ms) == 8, "position_ms offset mismatch");
static_assert(offsetof(SmtcSnapshot, duration_ms) == 16, "duration_ms offset mismatch");
static_assert(offsetof(SmtcSnapshot, last_updated_ms) == 24, "last_updated_ms offset mismatch");
static_assert(offsetof(SmtcSnapshot, track_fingerprint) == 32, "track_fingerprint offset mismatch");
static_assert(offsetof(SmtcSnapshot, can_play_pause) == 40, "can_play_pause offset mismatch");
static_assert(offsetof(SmtcSnapshot, can_next) == 44, "can_next offset mismatch");
static_assert(offsetof(SmtcSnapshot, can_previous) == 48, "can_previous offset mismatch");
static_assert(offsetof(SmtcSnapshot, has_thumbnail) == 52, "has_thumbnail offset mismatch");
static_assert(offsetof(SmtcSnapshot, app_id) == 56, "app_id offset mismatch");
static_assert(offsetof(SmtcSnapshot, title) == 184, "title offset mismatch");
static_assert(offsetof(SmtcSnapshot, artist) == 440, "artist offset mismatch");
static_assert(offsetof(SmtcSnapshot, album) == 696, "album offset mismatch");

namespace {

using SessionManager = winrt::Windows::Media::Control::GlobalSystemMediaTransportControlsSessionManager;
using MediaSession = winrt::Windows::Media::Control::GlobalSystemMediaTransportControlsSession;
using PlaybackStatus = winrt::Windows::Media::Control::GlobalSystemMediaTransportControlsSessionPlaybackStatus;

std::mutex g_mutex;
SessionManager g_manager{nullptr};
bool g_initialized = false;
bool g_apartment_initialized = false;

constexpr uint64_t kMaxThumbnailBytes = 16ULL * 1024ULL * 1024ULL;

void copy_utf8_str_truncated(char* dst, size_t dst_size, const std::string& utf8) {
    if (!dst || dst_size == 0) {
        return;
    }
    dst[0] = '\0';
    if (utf8.empty()) {
        return;
    }
    const size_t max_bytes = dst_size - 1;
    size_t copy_len = utf8.size();
    if (copy_len > max_bytes) {
        copy_len = max_bytes;
        /* Back up to a valid UTF-8 code point boundary. */
        while (copy_len > 0 && (static_cast<unsigned char>(utf8[copy_len]) & 0xC0) == 0x80) {
            --copy_len;
        }
    }
    std::memcpy(dst, utf8.data(), copy_len);
    dst[copy_len] = '\0';
}

void copy_utf8_truncated(char* dst, size_t dst_size, const winrt::hstring& src) {
    if (!dst || dst_size == 0) {
        return;
    }
    dst[0] = '\0';
    if (src.empty()) {
        return;
    }
    const wchar_t* wptr = src.c_str();
    const int wlen = static_cast<int>(src.size());
    const int needed = WideCharToMultiByte(CP_UTF8, 0, wptr, wlen, nullptr, 0, nullptr, nullptr);
    if (needed <= 0) {
        return;
    }
    std::string utf8(static_cast<size_t>(needed), '\0');
    WideCharToMultiByte(CP_UTF8, 0, wptr, wlen, utf8.data(), needed, nullptr, nullptr);
    copy_utf8_str_truncated(dst, dst_size, utf8);
}

std::string to_lower_ascii(const char* s) {
    std::string out;
    if (!s) return out;
    while (*s != '\0') {
        out.push_back(static_cast<char>(std::tolower(static_cast<unsigned char>(*s++))));
    }
    return out;
}

std::string wide_to_utf8(const std::wstring& src) {
    if (src.empty()) return {};
    const int needed = WideCharToMultiByte(CP_UTF8, 0, src.c_str(), static_cast<int>(src.size()), nullptr, 0, nullptr, nullptr);
    if (needed <= 0) return {};
    std::string utf8(static_cast<size_t>(needed), '\0');
    WideCharToMultiByte(CP_UTF8, 0, src.c_str(), static_cast<int>(src.size()), utf8.data(), needed, nullptr, nullptr);
    return utf8;
}

struct CloudMusicEnumCtx {
    const SmtcSnapshot* snap;
    std::string best_artist;
};

BOOL CALLBACK enum_cloudmusic_windows(HWND hwnd, LPARAM lparam) {
    if (!IsWindowVisible(hwnd)) {
        return TRUE;
    }
    const int title_len = GetWindowTextLengthW(hwnd);
    if (title_len <= 0 || title_len > 512) {
        return TRUE;
    }

    DWORD pid = 0;
    GetWindowThreadProcessId(hwnd, &pid);
    if (pid == 0) {
        return TRUE;
    }

    HANDLE proc = OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, FALSE, pid);
    if (!proc) {
        return TRUE;
    }
    wchar_t img_path[MAX_PATH]{};
    DWORD img_len = MAX_PATH;
    const bool got_path = QueryFullProcessImageNameW(proc, 0, img_path, &img_len) != 0;
    CloseHandle(proc);
    if (!got_path) {
        return TRUE;
    }

    const wchar_t* base = std::wcsrchr(img_path, L'\\');
    const wchar_t* exe = base ? (base + 1) : img_path;
    if (_wcsicmp(exe, L"cloudmusic.exe") != 0) {
        return TRUE;
    }

    std::wstring wtitle(static_cast<size_t>(title_len) + 1, L'\0');
    const int copied = GetWindowTextW(hwnd, wtitle.data(), title_len + 1);
    if (copied <= 0) {
        return TRUE;
    }
    wtitle.resize(static_cast<size_t>(copied));

    std::string utf8_title = wide_to_utf8(wtitle);
    const size_t sep = utf8_title.find(" - ");
    if (sep == std::string::npos) {
        return TRUE;
    }

    auto* ctx = reinterpret_cast<CloudMusicEnumCtx*>(lparam);
    const std::string prefix = utf8_title.substr(0, sep);
    const std::string suffix = utf8_title.substr(sep + 3);
    if (suffix.empty()) {
        return TRUE;
    }

    const std::string cur_title = ctx->snap->title;
    const std::string cur_artist = ctx->snap->artist;
    const bool title_matches = !cur_title.empty() &&
        (prefix.rfind(cur_title, 0) == 0 || cur_title.rfind(prefix, 0) == 0);
    const bool artist_matches = cur_artist.empty() || suffix.rfind(cur_artist, 0) == 0;
    if (title_matches && artist_matches && suffix.size() > cur_artist.size()) {
        ctx->best_artist = suffix;
        return FALSE;
    }
    return TRUE;
}

void enrich_cloudmusic_artist(SmtcSnapshot& snap) {
    try {
        if (snap.title[0] == '\0') {
            return;
        }
        if (to_lower_ascii(snap.app_id).find("cloudmusic") == std::string::npos) {
            return;
        }
        CloudMusicEnumCtx ctx{&snap, {}};
        EnumWindows(enum_cloudmusic_windows, reinterpret_cast<LPARAM>(&ctx));
        if (!ctx.best_artist.empty()) {
            copy_utf8_str_truncated(snap.artist, sizeof(snap.artist), ctx.best_artist);
        }
    } catch (...) {
    }
}

uint64_t fnv1a_update(uint64_t hash, const char* str) {
    constexpr uint64_t kPrime = 1099511628211ULL;
    const unsigned char* p = reinterpret_cast<const unsigned char*>(str);
    while (*p != '\0') {
        hash ^= static_cast<uint64_t>(*p++);
        hash *= kPrime;
    }
    hash ^= 0xFFULL;
    hash *= kPrime;
    return hash;
}

uint64_t compute_fingerprint(const SmtcSnapshot& snap) {
    constexpr uint64_t kOffsetBasis = 14695981039346656037ULL;
    uint64_t hash = kOffsetBasis;
    hash = fnv1a_update(hash, snap.title);
    hash = fnv1a_update(hash, snap.artist);
    hash = fnv1a_update(hash, snap.album);
    hash = fnv1a_update(hash, snap.app_id);
    return hash;
}

int64_t timespan_to_ms(const winrt::Windows::Foundation::TimeSpan& ts) {
    const auto ms = std::chrono::duration_cast<std::chrono::milliseconds>(ts).count();
    return ms > 0 ? static_cast<int64_t>(ms) : 0;
}

int64_t winrt_datetime_to_unix_ms(const winrt::Windows::Foundation::DateTime& dt) {
    constexpr int64_t kTicksPerMs = 10000LL;
    constexpr int64_t kEpochDiffTicks = 116444736000000000LL;
    const int64_t ticks = dt.time_since_epoch().count();
    if (ticks <= kEpochDiffTicks) {
        return 0;
    }
    return (ticks - kEpochDiffTicks) / kTicksPerMs;
}

int32_t map_playback_state(PlaybackStatus status) {
    switch (status) {
        case PlaybackStatus::Playing:
            return SMTC_PLAYBACK_PLAYING;
        case PlaybackStatus::Paused:
            return SMTC_PLAYBACK_PAUSED;
        case PlaybackStatus::Stopped:
            return SMTC_PLAYBACK_STOPPED;
        default:
            return SMTC_PLAYBACK_NONE;
    }
}

MediaSession select_session(const SessionManager& manager) {
    if (!manager) {
        return nullptr;
    }
    MediaSession current{nullptr};
    try {
        current = manager.GetCurrentSession();
    } catch (...) {
        current = nullptr;
    }

    if (current) {
        try {
            auto info = current.GetPlaybackInfo();
            if (info && info.PlaybackStatus() == PlaybackStatus::Playing) {
                return current;
            }
        } catch (...) {
        }
    }

    try {
        auto sessions = manager.GetSessions();
        if (sessions) {
            for (const auto& s : sessions) {
                if (!s) continue;
                try {
                    auto info = s.GetPlaybackInfo();
                    if (info && info.PlaybackStatus() == PlaybackStatus::Playing) {
                        return s;
                    }
                } catch (...) {
                }
            }
            if (!current && sessions.Size() > 0) {
                return sessions.GetAt(0);
            }
        }
    } catch (...) {
    }

    return current;
}

} /* namespace */

extern "C" {

FLOAT_SMTC_API int32_t smtc_init(void) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_initialized && g_manager) {
        return SMTC_OK;
    }

    try {
        if (!g_apartment_initialized) {
            try {
                winrt::init_apartment(winrt::apartment_type::multi_threaded);
                g_apartment_initialized = true;
            } catch (const winrt::hresult_error& e) {
                /* RPC_E_CHANGED_MODE (0x80010106) means thread already has an apartment; fail cleanly. */
                if (e.code() == HRESULT(0x80010106)) {
                    return SMTC_ERR_INIT_FAILED;
                }
                return SMTC_ERR_WINRT;
            }
        }

        g_manager = SessionManager::RequestAsync().get();
        if (!g_manager) {
            return SMTC_ERR_INIT_FAILED;
        }
        g_initialized = true;
        return SMTC_OK;
    } catch (...) {
        g_manager = nullptr;
        g_initialized = false;
        return SMTC_ERR_WINRT;
    }
}

FLOAT_SMTC_API void smtc_shutdown(void) {
    std::lock_guard<std::mutex> lock(g_mutex);
    try {
        g_manager = nullptr;
        g_initialized = false;
        if (g_apartment_initialized) {
            winrt::uninit_apartment();
            g_apartment_initialized = false;
        }
    } catch (...) {
        g_manager = nullptr;
        g_initialized = false;
    }
}

FLOAT_SMTC_API int32_t smtc_poll(SmtcSnapshot* out_snapshot) {
    if (!out_snapshot) {
        return SMTC_ERR_INVALID_ARG;
    }
    std::memset(out_snapshot, 0, sizeof(SmtcSnapshot));

    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_initialized || !g_manager) {
        return SMTC_ERR_NOT_INITIALIZED;
    }

    try {
        MediaSession session = select_session(g_manager);
        if (!session) {
            return SMTC_OK;
        }

        out_snapshot->has_session = 1;

        try {
            copy_utf8_truncated(out_snapshot->app_id, sizeof(out_snapshot->app_id), session.SourceAppUserModelId());
        } catch (...) {
        }

        try {
            auto info = session.GetPlaybackInfo();
            if (info) {
                out_snapshot->playback_state = map_playback_state(info.PlaybackStatus());
                auto controls = info.Controls();
                if (controls) {
                    out_snapshot->can_play_pause =
                        (controls.IsPlayPauseToggleEnabled() || controls.IsPlayEnabled() || controls.IsPauseEnabled()) ? 1 : 0;
                    out_snapshot->can_next = controls.IsNextEnabled() ? 1 : 0;
                    out_snapshot->can_previous = controls.IsPreviousEnabled() ? 1 : 0;
                }
            }
        } catch (...) {
        }

        try {
            auto timeline = session.GetTimelineProperties();
            if (timeline) {
                const int64_t start_ms = timespan_to_ms(timeline.StartTime());
                const int64_t end_ms = timespan_to_ms(timeline.EndTime());
                const int64_t pos_ms = timespan_to_ms(timeline.Position());
                const int64_t duration_ms = end_ms > start_ms ? (end_ms - start_ms) : 0;
                const int64_t rel_pos_ms = pos_ms > start_ms ? (pos_ms - start_ms) : 0;
                out_snapshot->duration_ms = duration_ms;
                out_snapshot->position_ms = (duration_ms > 0 && rel_pos_ms > duration_ms) ? duration_ms : rel_pos_ms;
                out_snapshot->last_updated_ms = winrt_datetime_to_unix_ms(timeline.LastUpdatedTime());
            }
        } catch (...) {
        }

        try {
            auto props = session.TryGetMediaPropertiesAsync().get();
            if (props) {
                copy_utf8_truncated(out_snapshot->title, sizeof(out_snapshot->title), props.Title());
                copy_utf8_truncated(out_snapshot->artist, sizeof(out_snapshot->artist), props.Artist());
                copy_utf8_truncated(out_snapshot->album, sizeof(out_snapshot->album), props.AlbumTitle());
                out_snapshot->has_thumbnail = props.Thumbnail() ? 1 : 0;
            }
        } catch (...) {
        }

        enrich_cloudmusic_artist(*out_snapshot);
        out_snapshot->track_fingerprint = compute_fingerprint(*out_snapshot);
        return SMTC_OK;
    } catch (...) {
        return SMTC_ERR_WINRT;
    }
}

FLOAT_SMTC_API int32_t smtc_control(int32_t command) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_initialized || !g_manager) {
        return SMTC_ERR_NOT_INITIALIZED;
    }

    try {
        MediaSession session = select_session(g_manager);
        if (!session) {
            return SMTC_ERR_NO_SESSION;
        }

        bool ok = false;
        switch (command) {
            case SMTC_CMD_PLAY_PAUSE: {
                ok = session.TryTogglePlayPauseAsync().get();
                if (!ok) {
                    auto info = session.GetPlaybackInfo();
                    if (info && info.PlaybackStatus() == PlaybackStatus::Playing) {
                        ok = session.TryPauseAsync().get();
                    } else {
                        ok = session.TryPlayAsync().get();
                    }
                }
                break;
            }
            case SMTC_CMD_NEXT:
                ok = session.TrySkipNextAsync().get();
                break;
            case SMTC_CMD_PREVIOUS:
                ok = session.TrySkipPreviousAsync().get();
                break;
            default:
                return SMTC_ERR_INVALID_ARG;
        }
        return ok ? SMTC_OK : SMTC_ERR_UNSUPPORTED;
    } catch (...) {
        return SMTC_ERR_WINRT;
    }
}

FLOAT_SMTC_API int32_t smtc_read_thumbnail(uint8_t** out_data, uint32_t* out_size) {
    if (!out_data || !out_size) {
        return SMTC_ERR_INVALID_ARG;
    }
    *out_data = nullptr;
    *out_size = 0;

    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_initialized || !g_manager) {
        return SMTC_ERR_NOT_INITIALIZED;
    }

    try {
        MediaSession session = select_session(g_manager);
        if (!session) {
            return SMTC_ERR_NO_SESSION;
        }

        auto props = session.TryGetMediaPropertiesAsync().get();
        if (!props || !props.Thumbnail()) {
            return SMTC_ERR_NO_THUMBNAIL;
        }

        auto stream = props.Thumbnail().OpenReadAsync().get();
        if (!stream) {
            return SMTC_ERR_NO_THUMBNAIL;
        }

        const uint64_t size = stream.Size();
        if (size == 0 || size > kMaxThumbnailBytes) {
            stream.Close();
            return SMTC_ERR_NO_THUMBNAIL;
        }

        const uint32_t len = static_cast<uint32_t>(size);
        uint8_t* buffer = new (std::nothrow) uint8_t[len];
        if (!buffer) {
            stream.Close();
            return SMTC_ERR_OUT_OF_MEMORY;
        }

        try {
            winrt::Windows::Storage::Streams::DataReader reader(stream.GetInputStreamAt(0));
            const uint32_t loaded = reader.LoadAsync(len).get();
            if (loaded == 0) {
                reader.Close();
                stream.Close();
                delete[] buffer;
                return SMTC_ERR_NO_THUMBNAIL;
            }
            const uint32_t to_read = loaded < len ? loaded : len;
            reader.ReadBytes(winrt::array_view<uint8_t>(buffer, buffer + to_read));
            reader.Close();
            stream.Close();
            *out_data = buffer;
            *out_size = to_read;
            return SMTC_OK;
        } catch (...) {
            stream.Close();
            delete[] buffer;
            return SMTC_ERR_WINRT;
        }
    } catch (...) {
        return SMTC_ERR_WINRT;
    }
}

FLOAT_SMTC_API void smtc_free_bytes(uint8_t* ptr) {
    delete[] ptr;
}

} /* extern "C" */
