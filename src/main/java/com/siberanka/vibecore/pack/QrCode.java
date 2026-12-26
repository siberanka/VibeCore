package com.siberanka.vibecore.pack;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * A small QR code encoder (ISO/IEC 18004): byte mode, error correction level M, versions 1 to 10, which holds
 * up to 213 bytes of UTF-8 text. Written for VibeCore, so no third-party library is needed.
 */
public final class QrCode {

    public static final int MAX_BYTES = 213;
    private static final int QUIET = 4;
    // per version 1..10 at level M: error correction codewords per block, then the data length of every block
    private static final int[][] BLOCKS = {
        {10, 16}, {16, 28}, {26, 44}, {18, 32, 32}, {24, 43, 43}, {16, 27, 27, 27, 27}, {18, 31, 31, 31, 31},
        {22, 38, 38, 39, 39}, {22, 36, 36, 36, 37, 37}, {26, 43, 43, 43, 43, 44}};
    private static final int[][] ALIGNMENT = {{}, {6, 18}, {6, 22}, {6, 26}, {6, 30}, {6, 34}, {6, 22, 38},
        {6, 24, 42}, {6, 26, 46}, {6, 28, 50}};
    private static final int[] EXP = new int[512];
    private static final int[] LOG = new int[256];

    static {
        int value = 1;
        for (int power = 0; power < 255; power++) {
            EXP[power] = value;
            LOG[value] = power;
            value <<= 1;
            if (value > 255) {
                value ^= 0x11D;
            }
        }
        for (int power = 255; power < EXP.length; power++) {
            EXP[power] = EXP[power - 255];
        }
    }

    private final int size;
    private final boolean[][] dark;
    private final boolean[][] reserved;

    private QrCode(int size) {
        this.size = size;
        this.dark = new boolean[size][size];
        this.reserved = new boolean[size][size];
    }

    /** True when {@code text} fits in a code. */
    public static boolean fits(String text) {
        int length = text.getBytes(StandardCharsets.UTF_8).length;
        return length > 0 && length <= MAX_BYTES;
    }

    /** The code as a black and white picture, one pixel per module, with the quiet zone around it. */
    public static BufferedImage image(String text) {
        boolean[][] modules = encode(text);
        int size = modules.length + 2 * QUIET;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                boolean set = x >= QUIET && y >= QUIET && x < size - QUIET && y < size - QUIET
                        && modules[y - QUIET][x - QUIET];
                image.setRGB(x, y, set ? 0xFF000000 : 0xFFFFFFFF);
            }
        }
        return image;
    }

    /** The modules of the smallest code that holds the text, {@code [row][column]}, true for dark. */
    static boolean[][] encode(String text) {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        for (int version = 1; version <= BLOCKS.length; version++) {
            int[] blocks = BLOCKS[version - 1];
            int capacity = Arrays.stream(blocks, 1, blocks.length).sum();
            int header = 4 + (version < 10 ? 8 : 16);
            if (header + 8 * data.length <= 8 * capacity) {
                return build(version, codewords(data, version, capacity));
            }
        }
        throw new IllegalArgumentException("the text is longer than " + MAX_BYTES + " bytes");
    }

    private static byte[] codewords(byte[] data, int version, int capacity) {
        byte[] out = new byte[capacity];
        int[] bit = {0};
        append(out, bit, 0b0100, 4);
        append(out, bit, data.length, version < 10 ? 8 : 16);
        for (byte value : data) {
            append(out, bit, value & 0xFF, 8);
        }
        int used = (bit[0] + Math.min(4, 8 * capacity - bit[0]) + 7) / 8;
        for (int index = used, pad = 0; index < capacity; index++, pad++) {
            out[index] = (byte) (pad % 2 == 0 ? 0xEC : 0x11);
        }
        return out;
    }

    private static void append(byte[] out, int[] bit, int value, int length) {
        for (int shift = length - 1; shift >= 0; shift--, bit[0]++) {
            out[bit[0] / 8] |= (byte) ((value >>> shift & 1) << 7 - bit[0] % 8);
        }
    }

    private static boolean[][] build(int version, byte[] data) {
        QrCode code = new QrCode(17 + 4 * version);
        code.functionPatterns(version);
        code.place(interleave(version, data));
        int best = 0;
        int penalty = Integer.MAX_VALUE;
        for (int mask = 0; mask < 8; mask++) {
            code.mask(mask);
            code.format(mask);
            int score = code.penalty();
            if (score < penalty) {
                penalty = score;
                best = mask;
            }
            code.mask(mask);
        }
        code.mask(best);
        code.format(best);
        return code.dark;
    }

    private static byte[] interleave(int version, byte[] data) {
        int[] blocks = BLOCKS[version - 1];
        int count = blocks.length - 1;
        int ecc = blocks[0];
        byte[][] parts = new byte[count][];
        byte[][] checks = new byte[count][];
        for (int block = 0, from = 0; block < count; from += blocks[++block]) {
            parts[block] = Arrays.copyOfRange(data, from, from + blocks[block + 1]);
            checks[block] = remainder(parts[block], ecc);
        }
        byte[] out = new byte[data.length + count * ecc];
        int at = 0;
        for (int column = 0; column < blocks[count]; column++) {
            for (byte[] part : parts) {
                if (column < part.length) {
                    out[at++] = part[column];
                }
            }
        }
        for (int column = 0; column < ecc; column++) {
            for (byte[] check : checks) {
                out[at++] = check[column];
            }
        }
        return out;
    }

    /** The Reed-Solomon error correction codewords of a block. */
    private static byte[] remainder(byte[] data, int length) {
        int[] generator = new int[length + 1];
        generator[0] = 1;
        for (int degree = 0; degree < length; degree++) {
            for (int index = degree + 1; index > 0; index--) {
                generator[index] ^= multiply(generator[index - 1], EXP[degree]);
            }
        }
        byte[] rest = new byte[length];
        for (byte value : data) {
            int factor = (value ^ rest[0]) & 0xFF;
            System.arraycopy(rest, 1, rest, 0, length - 1);
            rest[length - 1] = 0;
            for (int index = 0; index < length; index++) {
                rest[index] ^= (byte) multiply(generator[index + 1], factor);
            }
        }
        return rest;
    }

    private static int multiply(int a, int b) {
        return a == 0 || b == 0 ? 0 : EXP[LOG[a] + LOG[b]];
    }

    private void set(int x, int y, boolean value) {
        dark[y][x] = value;
        reserved[y][x] = true;
    }

    private void functionPatterns(int version) {
        for (int i = 0; i < size; i++) {
            set(6, i, i % 2 == 0);
            set(i, 6, i % 2 == 0);
        }
        for (int[] corner : new int[][] {{3, 3}, {size - 4, 3}, {3, size - 4}}) {
            for (int dy = -4; dy <= 4; dy++) {
                for (int dx = -4; dx <= 4; dx++) {
                    int x = corner[0] + dx;
                    int y = corner[1] + dy;
                    int ring = Math.max(Math.abs(dx), Math.abs(dy));
                    if (x >= 0 && y >= 0 && x < size && y < size) {
                        set(x, y, ring != 2 && ring != 4);
                    }
                }
            }
        }
        int[] centres = ALIGNMENT[version - 1];
        int last = centres.length - 1;
        for (int i = 0; i <= last; i++) {
            for (int j = 0; j <= last; j++) {
                if (i == 0 && j == 0 || i == 0 && j == last || i == last && j == 0) {
                    continue;
                }
                for (int dy = -2; dy <= 2; dy++) {
                    for (int dx = -2; dx <= 2; dx++) {
                        set(centres[i] + dx, centres[j] + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
                    }
                }
            }
        }
        format(0);
        if (version >= 7) {
            int rest = version;
            for (int i = 0; i < 12; i++) {
                rest = rest << 1 ^ (rest >>> 11) * 0x1F25;
            }
            int bits = version << 12 | rest;
            for (int i = 0; i < 18; i++) {
                boolean bit = (bits >>> i & 1) != 0;
                set(size - 11 + i % 3, i / 3, bit);
                set(i / 3, size - 11 + i % 3, bit);
            }
        }
    }

    private void format(int mask) {
        // level M is 00 in the format bits
        int rest = mask;
        for (int i = 0; i < 10; i++) {
            rest = rest << 1 ^ (rest >>> 9) * 0x537;
        }
        int bits = (mask << 10 | rest) ^ 0x5412;
        for (int i = 0; i <= 5; i++) {
            set(8, i, (bits >>> i & 1) != 0);
        }
        set(8, 7, (bits >>> 6 & 1) != 0);
        set(8, 8, (bits >>> 7 & 1) != 0);
        set(7, 8, (bits >>> 8 & 1) != 0);
        for (int i = 9; i < 15; i++) {
            set(14 - i, 8, (bits >>> i & 1) != 0);
        }
        for (int i = 0; i < 8; i++) {
            set(size - 1 - i, 8, (bits >>> i & 1) != 0);
        }
        for (int i = 8; i < 15; i++) {
            set(8, size - 15 + i, (bits >>> i & 1) != 0);
        }
        set(8, size - 8, true);
    }

    private void place(byte[] data) {
        int bit = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) {
                right = 5;
            }
            for (int step = 0; step < size; step++) {
                for (int side = 0; side < 2; side++) {
                    int x = right - side;
                    int y = (right + 1 & 2) == 0 ? size - 1 - step : step;
                    if (!reserved[y][x] && bit < data.length * 8) {
                        dark[y][x] = (data[bit / 8] >>> 7 - bit % 8 & 1) != 0;
                        bit++;
                    }
                }
            }
        }
    }

    private void mask(int mask) {
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                boolean flip = switch (mask) {
                    case 0 -> (x + y) % 2 == 0;
                    case 1 -> y % 2 == 0;
                    case 2 -> x % 3 == 0;
                    case 3 -> (x + y) % 3 == 0;
                    case 4 -> (x / 3 + y / 2) % 2 == 0;
                    case 5 -> x * y % 2 + x * y % 3 == 0;
                    case 6 -> (x * y % 2 + x * y % 3) % 2 == 0;
                    default -> ((x + y) % 2 + x * y % 3) % 2 == 0;
                };
                if (flip && !reserved[y][x]) {
                    dark[y][x] = !dark[y][x];
                }
            }
        }
    }

    /** The penalty rules that pick the most readable mask. */
    private int penalty() {
        int total = 0;
        int blacks = 0;
        for (int line = 0; line < size; line++) {
            StringBuilder row = new StringBuilder();
            StringBuilder column = new StringBuilder();
            for (int i = 0; i < size; i++) {
                row.append(dark[line][i] ? '1' : '0');
                column.append(dark[i][line] ? '1' : '0');
                blacks += dark[line][i] ? 1 : 0;
            }
            total += runs(row) + runs(column);
        }
        for (int y = 0; y < size - 1; y++) {
            for (int x = 0; x < size - 1; x++) {
                boolean value = dark[y][x];
                if (dark[y][x + 1] == value && dark[y + 1][x] == value && dark[y + 1][x + 1] == value) {
                    total += 3;
                }
            }
        }
        return total + Math.abs(blacks * 20 - size * size * 10) / (size * size) * 10;
    }

    private static int runs(CharSequence line) {
        int total = 0;
        for (int start = 0; start < line.length();) {
            int end = start;
            while (end < line.length() && line.charAt(end) == line.charAt(start)) {
                end++;
            }
            if (end - start >= 5) {
                total += end - start - 2;
            }
            start = end;
        }
        String text = line.toString();
        for (String finder : new String[] {"10111010000", "00001011101"}) {
            for (int at = text.indexOf(finder); at >= 0; at = text.indexOf(finder, at + 1)) {
                total += 40;
            }
        }
        return total;
    }
}
