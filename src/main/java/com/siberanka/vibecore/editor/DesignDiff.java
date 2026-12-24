package com.siberanka.vibecore.editor;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** A bounded line diff of one design file, with the lines an owner should look at marked. */
public final class DesignDiff {

    private static final long MAX_CELLS = 4_000_000;

    /** Keys that run commands, gate access, move money or items, or send players elsewhere. */
    private static final Pattern SENSITIVE = Pattern.compile("(?:^|[\\[{,-])\\s*[\"']?(?:run|command|permission|open-command"
            + "|open-condition|connect|link|money-[a-z]+|item-[a-z]+|sell-all|buy|sell|price|quota|stock|limit"
            + "|currency|currencies)[\"']?\\s*:");

    /**
     * @param kind      {@code added}, {@code changed} or {@code removed}
     * @param lines     removed lines start with {@code -}, added ones with {@code +}
     * @param sensitive the changed lines to point out, empty for none
     */
    public record File(String path, String kind, int added, int removed, List<String> lines, List<String> sensitive) {
    }

    private DesignDiff() {
    }

    public static File of(String path, byte[] before, byte[] after) {
        String kind = before == null ? "added" : after == null ? "removed" : "changed";
        if (!path.endsWith(".yml")) {
            return new File(path, kind, 0, 0, List.of(), List.of());
        }
        List<String> old = lines(before);
        List<String> now = lines(after);
        List<String> changed = new ArrayList<>();
        if ((long) (old.size() + 1) * (now.size() + 1) > MAX_CELLS) {
            old.forEach(line -> changed.add("-" + line));
            now.forEach(line -> changed.add("+" + line));
        } else {
            diff(old, now, changed);
        }
        int added = 0;
        int removed = 0;
        List<String> sensitive = new ArrayList<>();
        for (String line : changed) {
            if (line.startsWith("+")) {
                added++;
            } else {
                removed++;
            }
            if (SENSITIVE.matcher(line.substring(1)).find()) {
                sensitive.add(line);
            }
        }
        return new File(path, kind, added, removed, List.copyOf(changed), List.copyOf(sensitive));
    }

    private static List<String> lines(byte[] content) {
        return content == null ? List.of() : new String(content, StandardCharsets.UTF_8).lines().toList();
    }

    private static void diff(List<String> old, List<String> now, List<String> changed) {
        int[][] common = new int[old.size() + 1][now.size() + 1];
        for (int i = old.size() - 1; i >= 0; i--) {
            for (int j = now.size() - 1; j >= 0; j--) {
                common[i][j] = old.get(i).equals(now.get(j)) ? common[i + 1][j + 1] + 1
                        : Math.max(common[i + 1][j], common[i][j + 1]);
            }
        }
        int i = 0;
        int j = 0;
        while (i < old.size() || j < now.size()) {
            if (i < old.size() && j < now.size() && old.get(i).equals(now.get(j))) {
                i++;
                j++;
            } else if (i < old.size() && (j == now.size() || common[i + 1][j] >= common[i][j + 1])) {
                changed.add("-" + old.get(i++));
            } else {
                changed.add("+" + now.get(j++));
            }
        }
    }
}
