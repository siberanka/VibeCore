package com.siberanka.vibecore.core.io;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Writes snapshots of one file from any thread so that an older snapshot can
 * never replace a newer one, whatever order the writes run in. Take a stamp
 * when the snapshot is made and pass it to the write.
 */
public final class LatestWriter {

    private final Path target;
    private long issued;
    private long written;
    private final Object stamps = new Object();

    public LatestWriter(Path target) {
        this.target = target;
    }

    public long stamp() {
        synchronized (stamps) {
            return ++issued;
        }
    }

    /** Whether a stamped snapshot has not reached the file yet. */
    public synchronized boolean behind() {
        synchronized (stamps) {
            return written < issued;
        }
    }

    public synchronized void write(long stamp, String content) throws IOException {
        if (stamp > written) {
            AtomicFiles.writeString(target, content);
            written = stamp;
        }
    }
}
