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

package io.github.floatingpointmc.client.nextgen.media;

import lombok.extern.log4j.Log4j2;
import net.minecraft.client.Minecraft;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

@Log4j2
public final class MediaService {
    public static final int COVER_SIZE = 64;
    private static final long POLL_INTERVAL_MS = 250L;
    private static final long CONTROL_FOLLOWUP_MS = 60L;
    private static final long THUMB_RETRY_MS = 1000L;

    public record CoverArt(long fingerprint, int width, int height, int[] argb) {
        public static final CoverArt EMPTY = new CoverArt(0L, 0, 0, new int[0]);

        public boolean hasImage() {
            return width > 0 && height > 0 && argb.length == width * height;
        }

        public int pixelAt(int x, int y, float radius) {
            int pixel = argb[y * width + x];
            if (radius <= 0) return pixel;
            float dx = radius - Math.min(x, width - 1 - x) - 0.5f;
            float dy = radius - Math.min(y, height - 1 - y) - 0.5f;
            if (dx <= 0 || dy <= 0) return pixel;
            float coverage = Math.clamp(radius + 0.5f - (float) Math.sqrt(dx * dx + dy * dy), 0f, 1f);
            return (pixel & 0x00FFFFFF) | (Math.round((pixel >>> 24) * coverage) << 24);
        }
    }

    private static final Object LOCK = new Object();
    private static final AtomicBoolean SHUTTING_DOWN = new AtomicBoolean(false);
    private static ScheduledExecutorService executor;
    private static ScheduledFuture<?> pollTask;
    private static SmtcNative nativeBridge;
    private static boolean nativeAttempted;
    private static boolean hudActive;
    private static boolean screenActive;

    private static volatile MediaSnapshot snapshot = MediaSnapshot.EMPTY;
    private static volatile CoverArt coverArt = CoverArt.EMPTY;
    private static volatile Throwable fatalError;
    private static long lastCoverFingerprint;
    private static long lastCoverRetryAtMs;
    private static boolean lastCoverMissingWhileExpected;
    private static long lastTimelineFingerprint;
    private static long lastTimelinePositionMs = -1L;
    private static MediaPlaybackState lastTimelineState = MediaPlaybackState.NONE;
    private static long lastTimelineObservedAtMs;
    private static String stopwatchTrackKey = "";
    private static long stopwatchElapsedMs;
    private static long stopwatchLastPollMs;
    private static MediaPlaybackState stopwatchLastState = MediaPlaybackState.NONE;
    private static String lastNetEaseLookupKey = "";
    private static NetEaseMetadataResolver.ResolvedTrack lastNetEaseResult;

    private MediaService() {}

    public static boolean isSupported() {
        return NativeLibraryLoader.isSupportedPlatform();
    }

    private static void recordFatal(Throwable t) {
        if (SHUTTING_DOWN.get()) return;
        log.error("Fatal Windows SMTC interface failure", t);
        if (fatalError == null) {
            fatalError = t;
        }
    }

    public static void throwIfFailed() {
        Throwable error = fatalError;
        if (error == null) return;
        if (error instanceof RuntimeException re) {
            throw re;
        }
        if (error instanceof Error err) {
            throw err;
        }
        throw new IllegalStateException("Windows SMTC interface error", error);
    }

    private static void requireSupported() {
        if (!isSupported()) {
            throw new IllegalStateException("Windows SMTC interface is unsupported on "
                    + System.getProperty("os.name") + " (" + System.getProperty("os.arch") + ")");
        }
    }

    public static MediaSnapshot snapshot() {
        throwIfFailed();
        return snapshot;
    }

    public static CoverArt coverArt() {
        return coverArt;
    }

    public static void setHudActive(boolean active) {
        if (active) {
            requireSupported();
        }
        synchronized (LOCK) {
            if (hudActive == active) return;
            hudActive = active;
            syncPollingLocked();
        }
    }

    public static void setScreenActive(boolean active) {
        if (active) {
            requireSupported();
        }
        synchronized (LOCK) {
            if (screenActive == active) return;
            screenActive = active;
            syncPollingLocked();
        }
    }

    public static void togglePlayPause() {
        sendControl(SmtcNative.SMTC_CMD_PLAY_PAUSE);
    }

    public static void nextTrack() {
        sendControl(SmtcNative.SMTC_CMD_NEXT);
    }

    public static void previousTrack() {
        sendControl(SmtcNative.SMTC_CMD_PREVIOUS);
    }

    private static void sendControl(int command) {
        if (SHUTTING_DOWN.get()) return;
        requireSupported();
        ScheduledExecutorService exec = ensureExecutor();
        if (exec == null) return;
        exec.execute(() -> {
            if (SHUTTING_DOWN.get()) return;
            try {
                SmtcNative bridge = ensureNativeOnWorker();
                bridge.control(command);
                exec.schedule(MediaService::pollOnceSafe, CONTROL_FOLLOWUP_MS, TimeUnit.MILLISECONDS);
            } catch (Throwable t) {
                recordFatal(t);
            }
        });
    }

    private static void syncPollingLocked() {
        boolean shouldPoll = (hudActive || screenActive) && isSupported() && !SHUTTING_DOWN.get();
        if (shouldPoll) {
            ScheduledExecutorService exec = ensureExecutorLocked();
            if (exec != null && (pollTask == null || pollTask.isCancelled() || pollTask.isDone())) {
                pollTask = exec.scheduleWithFixedDelay(MediaService::pollOnceSafe, 0L, POLL_INTERVAL_MS, TimeUnit.MILLISECONDS);
            }
        } else {
            if (pollTask != null) {
                pollTask.cancel(false);
                pollTask = null;
            }
        }
    }

    private static ScheduledExecutorService ensureExecutor() {
        synchronized (LOCK) {
            return ensureExecutorLocked();
        }
    }

    private static ScheduledExecutorService ensureExecutorLocked() {
        if (SHUTTING_DOWN.get()) return null;
        if (executor == null || executor.isShutdown()) {
            executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "Float-Media-SMTC");
                thread.setDaemon(true);
                return thread;
            });
        }
        return executor;
    }

    private static SmtcNative ensureNativeOnWorker() {
        if (SHUTTING_DOWN.get()) {
            throw new IllegalStateException("MediaService is shutting down");
        }
        requireSupported();
        if (nativeBridge != null) return nativeBridge;
        if (nativeAttempted) {
            throw new IllegalStateException("SMTC media bridge previously failed to initialize", fatalError);
        }
        nativeAttempted = true;
        Minecraft mc = Minecraft.getInstance();
        Path gameDir = mc.gameDirectory.toPath();
        Path dll;
        try {
            dll = NativeLibraryLoader.extract(gameDir);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to extract SMTC native library", ex);
        }
        if (dll == null) {
            throw new IllegalStateException("Bundled SMTC native library /META-INF/float_smtc.dll was not found");
        }
        SmtcNative bridge = SmtcNative.load(dll);
        try {
            bridge.init();
        } catch (Throwable t) {
            bridge.close();
            throw t;
        }
        nativeBridge = bridge;
        log.info("SMTC media bridge initialized ({})", dll.getFileName());
        return bridge;
    }

    private static void pollOnceSafe() {
        if (SHUTTING_DOWN.get()) return;
        try {
            SmtcNative bridge = ensureNativeOnWorker();
            MediaSnapshot next = bridge.poll();
            if (!next.hasSession()) {
                lastTimelineFingerprint = 0L;
                lastTimelinePositionMs = -1L;
                lastTimelineState = MediaPlaybackState.NONE;
                lastTimelineObservedAtMs = 0L;
                stopwatchTrackKey = "";
                stopwatchElapsedMs = 0L;
                stopwatchLastPollMs = 0L;
                stopwatchLastState = MediaPlaybackState.NONE;
                lastNetEaseLookupKey = "";
                lastNetEaseResult = null;
            } else {
                long durationMs = next.durationMs();
                String artist = next.artist();
                String album = next.album();

                if (next.appId().toLowerCase(Locale.ROOT).contains("cloudmusic")
                        && (durationMs <= 0L || !artist.contains("/") || album.isEmpty())) {
                    String lookupKey = next.appId() + "\0" + next.title() + "\0" + artist;
                    if (!lookupKey.equals(lastNetEaseLookupKey)) {
                        lastNetEaseLookupKey = lookupKey;
                        lastNetEaseResult = NetEaseMetadataResolver.lookup(next.title(), artist);
                    }
                    if (lastNetEaseResult != null) {
                        if (durationMs <= 0L && lastNetEaseResult.durationMs() > 0L) {
                            durationMs = lastNetEaseResult.durationMs();
                        }
                        if (lastNetEaseResult.artists().length() > artist.length()) {
                            artist = lastNetEaseResult.artists();
                        }
                        if (album.isEmpty() && !lastNetEaseResult.album().isEmpty()) {
                            album = lastNetEaseResult.album();
                        }
                    } else if (artist.contains("/") && !artist.contains(" / ")) {
                        artist = artist.replace("/", " / ");
                    }
                }

                long positionMs = next.positionMs();
                long lastUpdatedMs = next.lastUpdatedMs();
                if (positionMs > 0L || lastUpdatedMs > 0L) {
                    stopwatchTrackKey = "";
                    if (durationMs > 0L && lastUpdatedMs <= 0L) {
                        if (next.trackFingerprint() != lastTimelineFingerprint
                                || positionMs != lastTimelinePositionMs
                                || next.playbackState() != lastTimelineState) {
                            lastTimelineFingerprint = next.trackFingerprint();
                            lastTimelinePositionMs = positionMs;
                            lastTimelineState = next.playbackState();
                            lastTimelineObservedAtMs = System.currentTimeMillis();
                        }
                        lastUpdatedMs = lastTimelineObservedAtMs;
                    }
                } else {
                    String trackKey = next.appId() + "\0" + next.title();
                    long nowMs = System.currentTimeMillis();
                    if (!trackKey.equals(stopwatchTrackKey) || next.playbackState() == MediaPlaybackState.STOPPED) {
                        stopwatchTrackKey = trackKey;
                        stopwatchElapsedMs = 0L;
                        stopwatchLastPollMs = nowMs;
                    } else {
                        if (stopwatchLastState == MediaPlaybackState.PLAYING && nowMs > stopwatchLastPollMs) {
                            stopwatchElapsedMs += (nowMs - stopwatchLastPollMs);
                            if (durationMs > 0L && stopwatchElapsedMs > durationMs) {
                                stopwatchElapsedMs = durationMs;
                            }
                        }
                        stopwatchLastPollMs = nowMs;
                    }
                    stopwatchLastState = next.playbackState();
                    positionMs = stopwatchElapsedMs;
                    lastUpdatedMs = nowMs;
                }

                if (durationMs != next.durationMs()
                        || positionMs != next.positionMs()
                        || lastUpdatedMs != next.lastUpdatedMs()
                        || !artist.equals(next.artist())
                        || !album.equals(next.album())) {
                    next = new MediaSnapshot(
                            next.available(), next.hasSession(), next.playbackState(),
                            positionMs, durationMs, lastUpdatedMs,
                            next.trackFingerprint(), next.canPlayPause(), next.canNext(),
                            next.canPrevious(), next.hasThumbnail(), next.appId(),
                            next.title(), artist, album
                    );
                }
            }
            snapshot = next;

            if (!next.hasSession()) {
                if (lastCoverFingerprint != 0L || coverArt.hasImage()) {
                    lastCoverFingerprint = 0L;
                    lastCoverMissingWhileExpected = false;
                    coverArt = CoverArt.EMPTY;
                }
                return;
            }

            long fp = next.trackFingerprint();
            long now = System.currentTimeMillis();
            boolean changedTrack = fp != lastCoverFingerprint;
            boolean shouldRetry = lastCoverMissingWhileExpected
                    && next.hasThumbnail()
                    && (now - lastCoverRetryAtMs) >= THUMB_RETRY_MS;

            if (changedTrack || shouldRetry) {
                lastCoverFingerprint = fp;
                if (!next.hasThumbnail()) {
                    lastCoverMissingWhileExpected = false;
                    coverArt = new CoverArt(fp, 0, 0, new int[0]);
                    return;
                }
                byte[] encoded = bridge.readThumbnailBytes();
                CoverArt decoded = decodeToSquareArgb(fp, encoded, next.appId());
                if (decoded != null) {
                    lastCoverMissingWhileExpected = false;
                    coverArt = decoded;
                } else {
                    lastCoverMissingWhileExpected = true;
                    lastCoverRetryAtMs = now;
                    if (changedTrack) {
                        coverArt = new CoverArt(fp, 0, 0, new int[0]);
                    }
                }
            }
        } catch (Throwable t) {
            recordFatal(t);
            synchronized (LOCK) {
                if (pollTask != null) {
                    pollTask.cancel(false);
                    pollTask = null;
                }
            }
        }
    }

    private static CoverArt decodeToSquareArgb(long fingerprint, byte[] encoded, String appId) {
        if (encoded == null || encoded.length == 0) return null;
        try {
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(encoded));
            if (src == null || src.getWidth() <= 0 || src.getHeight() <= 0) return null;
            if (appId.toLowerCase(Locale.ROOT).contains("spotify")) {
                src = SpotifyCover.crop(src);
            }

            int sw = src.getWidth();
            int sh = src.getHeight();
            int side = Math.min(sw, sh);
            int sx = (sw - side) / 2;
            int sy = (sh - side) / 2;

            BufferedImage scaled = new BufferedImage(COVER_SIZE, COVER_SIZE, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2d = scaled.createGraphics();
            try {
                g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                g2d.drawImage(src, 0, 0, COVER_SIZE, COVER_SIZE, sx, sy, sx + side, sy + side, null);
            } finally {
                g2d.dispose();
            }

            int[] pixels = scaled.getRGB(0, 0, COVER_SIZE, COVER_SIZE, null, 0, COVER_SIZE);
            return new CoverArt(fingerprint, COVER_SIZE, COVER_SIZE, pixels);
        } catch (Throwable t) {
            log.debug("Failed to decode media thumbnail: {}", t.toString());
            return null;
        }
    }

    public static void shutdown() {
        if (!SHUTTING_DOWN.compareAndSet(false, true)) return;
        ScheduledExecutorService exec;
        synchronized (LOCK) {
            hudActive = false;
            screenActive = false;
            if (pollTask != null) {
                pollTask.cancel(false);
                pollTask = null;
            }
            exec = executor;
            executor = null;
        }

        snapshot = MediaSnapshot.EMPTY;
        coverArt = CoverArt.EMPTY;

        if (exec != null) {
            exec.execute(() -> {
                SmtcNative bridge = nativeBridge;
                nativeBridge = null;
                if (bridge != null) {
                    bridge.close();
                }
            });
            exec.shutdown();
            try {
                if (!exec.awaitTermination(200L, TimeUnit.MILLISECONDS)) {
                    exec.shutdownNow();
                }
            } catch (InterruptedException _) {
                exec.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }
}
