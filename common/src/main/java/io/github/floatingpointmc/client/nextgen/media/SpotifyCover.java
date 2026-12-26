package io.github.floatingpointmc.client.nextgen.media;

import java.awt.image.BufferedImage;

final class SpotifyCover {
    private SpotifyCover() {}

    // Some Spotify thumbnails contain a centered square above a separate wordmark.
    static BufferedImage crop(BufferedImage image) {
        int width = image.getWidth(), height = image.getHeight();
        int background = image.getRGB(0, height - 1);
        int top = -1, bottom = -1, artworkLeft = width, artworkRight = -1;
        int footerLeft = width, footerRight = -1, footerTop = -1, footerBottom = -1;
        for (int y = 0; y < height; y++) {
            int left = 0, right = width - 1;
            while (left < width && matchesBackground(image.getRGB(left, y), background)) left++;
            if (left == width) {
                if (top >= 0 && bottom < 0) bottom = y;
                continue;
            }
            while (right > left && matchesBackground(image.getRGB(right, y), background)) right--;
            if (bottom < 0) {
                if (top < 0) top = y;
                artworkLeft = Math.min(artworkLeft, left);
                artworkRight = Math.max(artworkRight, right);
            } else {
                if (footerTop < 0) footerTop = y;
                footerBottom = y;
                footerLeft = Math.min(footerLeft, left);
                footerRight = Math.max(footerRight, right);
            }
        }
        if (footerRight < 0) return image;
        int side = bottom - top;
        int footerWidth = footerRight - footerLeft + 1;
        int tolerance = Math.max(2, width / 25);
        if (side < width * 0.6 || side > width || side < height * 0.6
                || Math.abs(artworkRight - artworkLeft + 1 - side) > tolerance
                || Math.abs(artworkLeft + artworkRight + 1 - width) > tolerance
                || Math.abs(footerLeft + footerRight + 1 - width) > tolerance
                || footerWidth < side * 0.15 || footerWidth > side * 0.8
                || footerWidth < 2 * (footerBottom - footerTop + 1)) return image;
        int x = Math.clamp(artworkLeft, 0, width - side);
        return image.getSubimage(x, top, side, side);
    }

    private static boolean matchesBackground(int pixel, int background) {
        if ((pixel >>> 24) < 16 && (background >>> 24) < 16) return true;
        for (int shift = 0; shift <= 24; shift += 8) {
            if (Math.abs(((pixel >>> shift) & 255) - ((background >>> shift) & 255)) > 16) return false;
        }
        return true;
    }
}
