package io.github.thiagojosetj.gym.domain.sharing;

import java.nio.charset.StandardCharsets;

/**
 * Pure Java ISO/IEC 18004 QR Code encoder (Byte mode UTF-8, Error Correction Level M,
 * versions 1..10 up to 213 UTF-8 bytes) with zero external dependencies (ADR-0047).
 *
 * <p>Compatible with Android API 28+ without core library desugaring.
 */
public final class QrCodeMatrix {

    public static final int MAX_BYTE_LENGTH = 213;

    // Version 1..10 tables for ECC Level M:
    // total codewords, ec codewords per block, group 1 (blocks, data/block), group 2 (blocks, data/block)
    private static final int[] TOTAL_CODEWORDS = {
            0, 26, 44, 70, 100, 134, 172, 196, 242, 292, 346
    };
    private static final int[] EC_PER_BLOCK = {
            0, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26
    };
    private static final int[] G1_BLOCKS = {
            0, 1, 1, 1, 2, 2, 4, 4, 2, 3, 4
    };
    private static final int[] G1_DATA = {
            0, 16, 28, 44, 32, 43, 27, 31, 38, 36, 43
    };
    private static final int[] G2_BLOCKS = {
            0, 0, 0, 0, 0, 0, 0, 0, 2, 2, 1
    };
    private static final int[] G2_DATA = {
            0, 0, 0, 0, 0, 0, 0, 0, 39, 37, 44
    };
    private static final int[] REMAINDER_BITS = {
            0, 0, 7, 7, 7, 7, 7, 0, 0, 0, 0
    };
    private static final int[][] ALIGN_POSITIONS = {
            {},
            {},
            {6, 18},
            {6, 22},
            {6, 26},
            {6, 30},
            {6, 34},
            {6, 22, 38},
            {6, 24, 42},
            {6, 26, 46},
            {6, 28, 50}
    };

    private static final int[] GF_EXP = new int[512];
    private static final int[] GF_LOG = new int[256];

    static {
        int x = 1;
        for (int i = 0; i < 255; i++) {
            GF_EXP[i] = x;
            GF_LOG[x] = i;
            x <<= 1;
            if ((x & 0x100) != 0) {
                x ^= 0x11d;
            }
        }
        for (int i = 255; i < 512; i++) {
            GF_EXP[i] = GF_EXP[i - 255];
        }
    }

    private final int version;
    private final int size;
    private final boolean[][] modules;

    private QrCodeMatrix(int version, int size, boolean[][] modules) {
        this.version = version;
        this.size = size;
        this.modules = modules;
    }

    public int version() {
        return version;
    }

    public int size() {
        return size;
    }

    public boolean isDark(int x, int y) {
        return modules[y][x];
    }

    /** Encodes a non-empty UTF-8 string into a standard QR Code matrix (ECC Level M). */
    public static QrCodeMatrix encode(String text) {
        if (text == null || text.isEmpty()) {
            throw new IllegalArgumentException("QR payload must not be empty");
        }
        byte[] payload = text.getBytes(StandardCharsets.UTF_8);
        if (payload.length > MAX_BYTE_LENGTH) {
            throw new IllegalArgumentException(
                    "QR payload exceeds max capacity (" + MAX_BYTE_LENGTH + " bytes): " + payload.length);
        }
        int version = selectVersion(payload.length);
        byte[] allCodewords = buildInterleavedCodewords(version, payload);

        int size = 17 + 4 * version;
        boolean[][] func = new boolean[size][size];
        boolean[][] base = new boolean[size][size];
        drawFunctionPatterns(version, size, func, base);
        placeDataBits(version, size, allCodewords, func, base);

        int bestMask = 0;
        int bestPenalty = Integer.MAX_VALUE;
        boolean[][] bestModules = null;
        for (int mask = 0; mask < 8; mask++) {
            boolean[][] candidate = copy(base);
            applyMask(mask, size, func, candidate);
            drawFormatBits(size, mask, candidate);
            int penalty = penaltyScore(size, candidate);
            if (penalty < bestPenalty) {
                bestPenalty = penalty;
                bestMask = mask;
                bestModules = candidate;
            }
        }
        if (bestModules == null) {
            throw new IllegalStateException("Failed to select QR mask " + bestMask);
        }
        return new QrCodeMatrix(version, size, bestModules);
    }

    private static int selectVersion(int byteCount) {
        for (int v = 1; v <= 10; v++) {
            int dataBytes = G1_BLOCKS[v] * G1_DATA[v] + G2_BLOCKS[v] * G2_DATA[v];
            int countBits = v <= 9 ? 8 : 16;
            int capacityBytes = (dataBytes * 8 - 4 - countBits) / 8;
            if (byteCount <= capacityBytes) {
                return v;
            }
        }
        throw new IllegalArgumentException("Payload does not fit QR v1..v10 ECC-M");
    }

    private static byte[] buildInterleavedCodewords(int version, byte[] payload) {
        int totalDataBytes = G1_BLOCKS[version] * G1_DATA[version]
                + G2_BLOCKS[version] * G2_DATA[version];
        BitBuffer bits = new BitBuffer(totalDataBytes * 8);
        // Mode 0100 = Byte mode
        bits.appendBits(0b0100, 4);
        int countBits = version <= 9 ? 8 : 16;
        bits.appendBits(payload.length, countBits);
        for (byte b : payload) {
            bits.appendBits(b & 0xFF, 8);
        }
        int capacityBits = totalDataBytes * 8;
        int terminator = Math.min(4, capacityBits - bits.bitLength);
        bits.appendBits(0, terminator);
        if ((bits.bitLength % 8) != 0) {
            bits.appendBits(0, 8 - (bits.bitLength % 8));
        }
        int padIndex = 0;
        while (bits.bitLength < capacityBits) {
            bits.appendBits((padIndex & 1) == 0 ? 0xEC : 0x11, 8);
            padIndex++;
        }

        byte[] dataBytes = bits.toBytes();
        int g1Count = G1_BLOCKS[version];
        int g1Len = G1_DATA[version];
        int g2Count = G2_BLOCKS[version];
        int g2Len = G2_DATA[version];
        int totalBlocks = g1Count + g2Count;
        int ecLen = EC_PER_BLOCK[version];

        byte[][] dataBlocks = new byte[totalBlocks][];
        byte[][] ecBlocks = new byte[totalBlocks][];
        int[] rsGen = rsGeneratorPoly(ecLen);
        int offset = 0;
        for (int i = 0; i < totalBlocks; i++) {
            int len = i < g1Count ? g1Len : g2Len;
            byte[] block = new byte[len];
            System.arraycopy(dataBytes, offset, block, 0, len);
            offset += len;
            dataBlocks[i] = block;
            ecBlocks[i] = rsComputeRemainder(block, rsGen, ecLen);
        }

        byte[] result = new byte[TOTAL_CODEWORDS[version]];
        int out = 0;
        int maxDataLen = Math.max(g1Len, g2Len);
        for (int col = 0; col < maxDataLen; col++) {
            for (int b = 0; b < totalBlocks; b++) {
                if (col < dataBlocks[b].length) {
                    result[out++] = dataBlocks[b][col];
                }
            }
        }
        for (int col = 0; col < ecLen; col++) {
            for (int b = 0; b < totalBlocks; b++) {
                result[out++] = ecBlocks[b][col];
            }
        }
        return result;
    }

    private static void drawFunctionPatterns(int version, int size, boolean[][] func, boolean[][] modules) {
        // Timing patterns
        for (int i = 0; i < size; i++) {
            boolean dark = (i % 2) == 0;
            setFunctionModule(func, modules, 6, i, dark);
            setFunctionModule(func, modules, i, 6, dark);
        }
        // Finder patterns + separators
        drawFinderPattern(size, func, modules, 3, 3);
        drawFinderPattern(size, func, modules, size - 4, 3);
        drawFinderPattern(size, func, modules, 3, size - 4);

        // Alignment patterns
        int[] align = ALIGN_POSITIONS[version];
        for (int i = 0; i < align.length; i++) {
            for (int j = 0; j < align.length; j++) {
                boolean nearFinder = (i == 0 && j == 0)
                        || (i == 0 && j == align.length - 1)
                        || (i == align.length - 1 && j == 0);
                if (!nearFinder) {
                    drawAlignmentPattern(func, modules, align[i], align[j]);
                }
            }
        }

        // Format info placeholders (populated after mask selection)
        drawFormatBitsMaskPlaceholders(size, func);
        // Dark module
        setFunctionModule(func, modules, 8, size - 8, true);

        // Version info (v7..v10)
        if (version >= 7) {
            int rem = version;
            for (int i = 0; i < 12; i++) {
                rem = (rem << 1) ^ (((rem >>> 11) & 1) * 0x1F25);
            }
            int bits = (version << 12) | rem;
            for (int i = 0; i < 18; i++) {
                boolean dark = ((bits >>> i) & 1) != 0;
                int a = size - 11 + (i % 3);
                int b = i / 3;
                setFunctionModule(func, modules, a, b, dark);
                setFunctionModule(func, modules, b, a, dark);
            }
        }
    }

    private static void drawFinderPattern(int size, boolean[][] func, boolean[][] modules, int cx, int cy) {
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                int x = cx + dx;
                int y = cy + dy;
                if (x >= 0 && x < size && y >= 0 && y < size) {
                    int dist = Math.max(Math.abs(dx), Math.abs(dy));
                    boolean dark = dist != 2 && dist != 4;
                    setFunctionModule(func, modules, x, y, dark);
                }
            }
        }
    }

    private static void drawAlignmentPattern(boolean[][] func, boolean[][] modules, int cx, int cy) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                int dist = Math.max(Math.abs(dx), Math.abs(dy));
                setFunctionModule(func, modules, cx + dx, cy + dy, dist != 1);
            }
        }
    }

    private static void drawFormatBitsMaskPlaceholders(int size, boolean[][] func) {
        for (int i = 0; i <= 5; i++) {
            func[8][i] = true;
            func[i][8] = true;
        }
        func[8][7] = true;
        func[8][8] = true;
        func[7][8] = true;
        for (int i = 0; i < 7; i++) {
            func[size - 1 - i][8] = true;
        }
        for (int i = 0; i < 8; i++) {
            func[8][size - 8 + i] = true;
        }
    }

    private static void drawFormatBits(int size, int mask, boolean[][] modules) {
        // ECC Level M = 0b00
        int data = mask & 0x7;
        int rem = data;
        for (int i = 0; i < 10; i++) {
            rem = (rem << 1) ^ (((rem >>> 9) & 1) * 0x537);
        }
        int bits = ((data << 10) | rem) ^ 0x5412;

        // Copy 1 (top-left)
        for (int i = 0; i <= 5; i++) {
            modules[i][8] = ((bits >>> i) & 1) != 0;
        }
        modules[7][8] = ((bits >>> 6) & 1) != 0;
        modules[8][8] = ((bits >>> 7) & 1) != 0;
        modules[8][7] = ((bits >>> 8) & 1) != 0;
        for (int i = 9; i < 15; i++) {
            modules[8][14 - i] = ((bits >>> i) & 1) != 0;
        }

        // Copy 2 (top-right + bottom-left)
        for (int i = 0; i < 8; i++) {
            modules[8][size - 1 - i] = ((bits >>> i) & 1) != 0;
        }
        for (int i = 8; i < 15; i++) {
            modules[size - 15 + i][8] = ((bits >>> i) & 1) != 0;
        }
    }

    private static void placeDataBits(int version, int size, byte[] codewords,
                                      boolean[][] func, boolean[][] modules) {
        int totalBits = codewords.length * 8 + REMAINDER_BITS[version];
        int bitIndex = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) {
                right = 5;
            }
            for (int vert = 0; vert < size; vert++) {
                boolean upward = (((right + 1) & 2) == 0);
                int y = upward ? (size - 1 - vert) : vert;
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    if (!func[y][x] && bitIndex < totalBits) {
                        boolean dark = false;
                        int bytePos = bitIndex >>> 3;
                        if (bytePos < codewords.length) {
                            dark = ((codewords[bytePos] >>> (7 - (bitIndex & 7))) & 1) != 0;
                        }
                        modules[y][x] = dark;
                        bitIndex++;
                    }
                }
            }
        }
    }

    private static void applyMask(int mask, int size, boolean[][] func, boolean[][] modules) {
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (!func[y][x] && shouldInvert(mask, x, y)) {
                    modules[y][x] = !modules[y][x];
                }
            }
        }
    }

    private static boolean shouldInvert(int mask, int x, int y) {
        switch (mask) {
            case 0:
                return ((x + y) & 1) == 0;
            case 1:
                return (y & 1) == 0;
            case 2:
                return (x % 3) == 0;
            case 3:
                return ((x + y) % 3) == 0;
            case 4:
                return (((y / 2) + (x / 3)) & 1) == 0;
            case 5:
                return ((x * y) % 2) + ((x * y) % 3) == 0;
            case 6:
                return ((((x * y) % 2) + ((x * y) % 3)) & 1) == 0;
            case 7:
                return ((((x + y) % 2) + ((x * y) % 3)) & 1) == 0;
            default:
                throw new IllegalArgumentException("Invalid mask: " + mask);
        }
    }

    private static int penaltyScore(int size, boolean[][] modules) {
        int score = 0;
        // N1: 5+ consecutive same-color modules in row or column
        for (int y = 0; y < size; y++) {
            score += lineRunPenalty(modules[y]);
        }
        boolean[] col = new boolean[size];
        for (int x = 0; x < size; x++) {
            for (int y = 0; y < size; y++) {
                col[y] = modules[y][x];
            }
            score += lineRunPenalty(col);
        }
        // N2: 2x2 blocks
        for (int y = 0; y < size - 1; y++) {
            for (int x = 0; x < size - 1; x++) {
                boolean c = modules[y][x];
                if (modules[y][x + 1] == c && modules[y + 1][x] == c && modules[y + 1][x + 1] == c) {
                    score += 3;
                }
            }
        }
        // N3: finder-like 1:1:3:1:1 patterns
        for (int y = 0; y < size; y++) {
            score += finderLikePenalty(modules[y]);
        }
        for (int x = 0; x < size; x++) {
            for (int y = 0; y < size; y++) {
                col[y] = modules[y][x];
            }
            score += finderLikePenalty(col);
        }
        // N4: dark ratio balance
        int darkCount = 0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (modules[y][x]) {
                    darkCount++;
                }
            }
        }
        int total = size * size;
        int k = Math.abs(darkCount * 20 - total * 10) / total;
        score += k * 10;
        return score;
    }

    private static int lineRunPenalty(boolean[] line) {
        int penalty = 0;
        boolean runColor = line[0];
        int runLen = 1;
        for (int i = 1; i < line.length; i++) {
            if (line[i] == runColor) {
                runLen++;
            } else {
                if (runLen >= 5) {
                    penalty += 3 + (runLen - 5);
                }
                runColor = line[i];
                runLen = 1;
            }
        }
        if (runLen >= 5) {
            penalty += 3 + (runLen - 5);
        }
        return penalty;
    }

    private static int finderLikePenalty(boolean[] line) {
        int penalty = 0;
        for (int i = 0; i <= line.length - 11; i++) {
            if (matchesFinderLeft(line, i) || matchesFinderRight(line, i)) {
                penalty += 40;
            }
        }
        return penalty;
    }

    private static boolean matchesFinderLeft(boolean[] a, int i) {
        // 0,0,0,0,1,0,1,1,1,0,1
        return !a[i] && !a[i + 1] && !a[i + 2] && !a[i + 3]
                && a[i + 4] && !a[i + 5] && a[i + 6] && a[i + 7] && a[i + 8] && !a[i + 9] && a[i + 10];
    }

    private static boolean matchesFinderRight(boolean[] a, int i) {
        // 1,0,1,1,1,0,1,0,0,0,0
        return a[i] && !a[i + 1] && a[i + 2] && a[i + 3] && a[i + 4] && !a[i + 5] && a[i + 6]
                && !a[i + 7] && !a[i + 8] && !a[i + 9] && !a[i + 10];
    }

    private static void setFunctionModule(boolean[][] func, boolean[][] modules, int x, int y, boolean dark) {
        func[y][x] = true;
        modules[y][x] = dark;
    }

    private static boolean[][] copy(boolean[][] src) {
        boolean[][] out = new boolean[src.length][src.length];
        for (int i = 0; i < src.length; i++) {
            System.arraycopy(src[i], 0, out[i], 0, src[i].length);
        }
        return out;
    }

    private static int gfMul(int a, int b) {
        if (a == 0 || b == 0) {
            return 0;
        }
        return GF_EXP[GF_LOG[a] + GF_LOG[b]];
    }

    private static int[] rsGeneratorPoly(int degree) {
        int[] poly = new int[degree];
        poly[degree - 1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < degree; j++) {
                poly[j] = gfMul(poly[j], root);
                if (j + 1 < degree) {
                    poly[j] ^= poly[j + 1];
                }
            }
            root = gfMul(root, 2);
        }
        return poly;
    }

    private static byte[] rsComputeRemainder(byte[] data, int[] generator, int ecLen) {
        int[] rem = new int[ecLen];
        for (byte b : data) {
            int factor = (b & 0xFF) ^ rem[0];
            System.arraycopy(rem, 1, rem, 0, ecLen - 1);
            rem[ecLen - 1] = 0;
            for (int j = 0; j < ecLen; j++) {
                rem[j] ^= gfMul(generator[j], factor);
            }
        }
        byte[] out = new byte[ecLen];
        for (int i = 0; i < ecLen; i++) {
            out[i] = (byte) rem[i];
        }
        return out;
    }

    private static final class BitBuffer {
        private final byte[] bytes;
        private int bitLength;

        BitBuffer(int capacityBits) {
            this.bytes = new byte[(capacityBits + 7) / 8];
        }

        void appendBits(int value, int count) {
            for (int i = count - 1; i >= 0; i--) {
                if (((value >>> i) & 1) != 0) {
                    bytes[bitLength >>> 3] |= (byte) (1 << (7 - (bitIndexInByte())));
                }
                bitLength++;
            }
        }

        private int bitIndexInByte() {
            return bitLength & 7;
        }

        byte[] toBytes() {
            return bytes;
        }
    }
}
