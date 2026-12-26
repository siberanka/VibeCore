package com.siberanka.vibecore.pack;

import com.siberanka.vibecore.core.io.AtomicFiles;
import com.siberanka.vibecore.core.validation.Result;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageInputStream;
import org.w3c.dom.NodeList;

/**
 * A PNG or GIF picture decoded into whole frames. Every size is read from the headers and checked before any
 * pixel is decoded, so a small file that claims a huge picture or thousands of frames is refused without
 * allocating it. No other format is opened.
 *
 * @param frames the pictures, all of one size
 * @param millis how long each frame is shown
 */
public record AnimatedImage(List<BufferedImage> frames, List<Integer> millis) {

    public static final int MAX_BYTES = 1024 * 1024;
    /** Largest side of a source file. */
    public static final int MAX_SOURCE = 512;
    public static final int MAX_FRAMES = 64;
    /** Pixels of all source frames together. */
    public static final int MAX_SOURCE_PIXELS = 4 * 1024 * 1024;
    /** Frames are not shown shorter than two server ticks. */
    public static final int MIN_MILLIS = 100;
    private static final int MAX_MILLIS = 60_000;

    public AnimatedImage {
        frames = List.copyOf(frames);
        millis = List.copyOf(millis);
    }

    public int width() {
        return frames.getFirst().getWidth();
    }

    public int height() {
        return frames.getFirst().getHeight();
    }

    /** Reads {@code name} below the images folder. */
    public static Result<AnimatedImage> load(Path images, String name, String path) {
        if (!name.matches("(?i)[^\\\\:]{1,128}\\.(png|gif)")) {
            return Result.rejected(path, "missing", "expected a .png or .gif file name below assets/images/");
        }
        try {
            Path file = AtomicFiles.resolveContained(images, name);
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                return Result.rejected(path, "missing", name + " does not exist");
            }
            if (Files.size(file) > MAX_BYTES) {
                return Result.rejected(path, "size", "larger than " + MAX_BYTES + " bytes");
            }
            return read(path, Files.readAllBytes(file));
        } catch (IOException unsafe) {
            return Result.rejected(path, "path", "must be a plain file name below assets/images/");
        }
    }

    public static Result<AnimatedImage> read(String path, byte[] bytes) {
        if (bytes.length > MAX_BYTES) {
            return Result.rejected(path, "size", "larger than " + MAX_BYTES + " bytes");
        }
        boolean png = bytes.length > 24 && bytes[0] == (byte) 0x89
                && new String(bytes, 1, 3, StandardCharsets.US_ASCII).equals("PNG");
        String start = new String(bytes, 0, Math.min(6, bytes.length), StandardCharsets.US_ASCII);
        boolean gif = bytes.length > 13 && (start.equals("GIF87a") || start.equals("GIF89a"));
        if (!png && !gif) {
            return Result.rejected(path, "format", "only PNG and GIF pictures are accepted");
        }
        ImageReader reader = ImageIO.getImageReadersByFormatName(png ? "png" : "gif").next();
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            reader.setInput(input, false, png);
            return png ? still(path, reader) : animation(path, reader, bytes);
        } catch (IOException | RuntimeException malformed) {
            return Result.rejected(path, "format", "the picture is damaged");
        } finally {
            reader.dispose();
        }
    }

    private static Result<AnimatedImage> still(String path, ImageReader reader) throws IOException {
        int width = reader.getWidth(0);
        int height = reader.getHeight(0);
        if (width < 1 || height < 1 || width > MAX_SOURCE || height > MAX_SOURCE) {
            return tooLarge(path, width, height);
        }
        BufferedImage frame = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        BufferedImage read = reader.read(0);
        Graphics2D graphics = frame.createGraphics();
        graphics.drawImage(read, 0, 0, null);
        graphics.dispose();
        return Result.accepted(new AnimatedImage(List.of(frame), List.of(MIN_MILLIS)));
    }

    private static Result<AnimatedImage> tooLarge(String path, int width, int height) {
        return Result.rejected(path, "dimensions", width + "x" + height + " is outside 1x1 to " + MAX_SOURCE
                + "x" + MAX_SOURCE);
    }

    private static Result<AnimatedImage> animation(String path, ImageReader reader, byte[] bytes)
            throws IOException {
        int width = bytes[6] & 0xFF | (bytes[7] & 0xFF) << 8;
        int height = bytes[8] & 0xFF | (bytes[9] & 0xFF) << 8;
        if (width < 1 || height < 1 || width > MAX_SOURCE || height > MAX_SOURCE) {
            return tooLarge(path, width, height);
        }
        List<BufferedImage> frames = new ArrayList<>();
        List<Integer> millis = new ArrayList<>();
        BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int index = 0; ; index++) {
            int frameWidth;
            int frameHeight;
            try {
                frameWidth = reader.getWidth(index);
                frameHeight = reader.getHeight(index);
            } catch (IndexOutOfBoundsException end) {
                break;
            }
            if (index >= MAX_FRAMES || (long) (index + 1) * width * height > MAX_SOURCE_PIXELS) {
                return Result.rejected(path, "frames", "more than " + MAX_FRAMES + " frames or "
                        + MAX_SOURCE_PIXELS + " pixels in all frames");
            }
            IIOMetadata metadata = reader.getImageMetadata(index);
            IIOMetadataNode tree = (IIOMetadataNode) metadata.getAsTree(metadata.getNativeMetadataFormatName());
            IIOMetadataNode position = node(tree, "ImageDescriptor");
            IIOMetadataNode control = node(tree, "GraphicControlExtension");
            int left = number(position, "imageLeftPosition");
            int top = number(position, "imageTopPosition");
            if (frameWidth < 1 || frameHeight < 1 || left + frameWidth > width || top + frameHeight > height) {
                return Result.rejected(path, "dimensions", "a frame lies outside the picture");
            }
            String disposal = control == null ? "none" : control.getAttribute("disposalMethod");
            int delay = control == null ? 0 : number(control, "delayTime") * 10;
            BufferedImage before = disposal.equals("restoreToPrevious") ? copy(canvas) : null;
            Graphics2D graphics = canvas.createGraphics();
            graphics.drawImage(reader.read(index), left, top, null);
            graphics.dispose();
            frames.add(copy(canvas));
            // like browsers, a delay too short to mean anything plays at ten frames a second
            millis.add(Math.min(MAX_MILLIS, Math.max(MIN_MILLIS, delay < 20 ? MIN_MILLIS : delay)));
            if (before != null) {
                canvas = before;
            } else if (disposal.equals("restoreToBackgroundColor")) {
                for (int y = top; y < top + frameHeight; y++) {
                    for (int x = left; x < left + frameWidth; x++) {
                        canvas.setRGB(x, y, 0);
                    }
                }
            }
        }
        return frames.isEmpty() ? Result.rejected(path, "format", "the picture has no frames")
                : Result.accepted(new AnimatedImage(frames, millis));
    }

    private static IIOMetadataNode node(IIOMetadataNode tree, String name) {
        NodeList found = tree.getElementsByTagName(name);
        return found.getLength() == 0 ? null : (IIOMetadataNode) found.item(0);
    }

    private static int number(IIOMetadataNode node, String attribute) {
        return node == null ? 0 : Integer.parseInt(node.getAttribute(attribute));
    }

    private static BufferedImage copy(BufferedImage image) {
        BufferedImage out = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        image.copyData(out.getRaster());
        return out;
    }

    /**
     * The frames shrunk to {@code width} pixels, keeping the shape; area averaging with the colour weighted by
     * opacity, so transparent edges do not darken.
     */
    public AnimatedImage scaled(int width) {
        int height = Math.max(1, Math.round((float) height() * width / width()));
        if (width == width() && height == height()) {
            return this;
        }
        return new AnimatedImage(frames.stream().map(frame -> scale(frame, width, height)).toList(), millis);
    }

    private static BufferedImage scale(BufferedImage from, int width, int height) {
        BufferedImage to = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            int top = y * from.getHeight() / height;
            int bottom = Math.max(top + 1, (y + 1) * from.getHeight() / height);
            for (int x = 0; x < width; x++) {
                int left = x * from.getWidth() / width;
                int right = Math.max(left + 1, (x + 1) * from.getWidth() / width);
                long a = 0;
                long r = 0;
                long g = 0;
                long b = 0;
                for (int sy = top; sy < bottom; sy++) {
                    for (int sx = left; sx < right; sx++) {
                        int color = from.getRGB(sx, sy);
                        int alpha = color >>> 24;
                        a += alpha;
                        r += (long) alpha * (color >> 16 & 0xFF);
                        g += (long) alpha * (color >> 8 & 0xFF);
                        b += (long) alpha * (color & 0xFF);
                    }
                }
                if (a > 0) {
                    int count = (bottom - top) * (right - left);
                    to.setRGB(x, y, (int) (a / count) << 24 | (int) (r / a) << 16 | (int) (g / a) << 8
                            | (int) (b / a));
                }
            }
        }
        return to;
    }
}
