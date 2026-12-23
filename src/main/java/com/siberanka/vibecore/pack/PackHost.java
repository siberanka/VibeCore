package com.siberanka.vibecore.pack;

import com.siberanka.vibecore.core.config.CoreSettings;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/**
 * Minimal HTTP host for the one built resource pack, using only the JDK.
 * It answers GET and HEAD for {@code /<sha1>.zip} of the pack currently
 * served and nothing else; the request path is only ever compared with that
 * string and never mapped to a file. Connections are handled by a bounded pool
 * that is larger than the number of downloads sent at once, so players arriving
 * together wait their turn and unfinished requests do not keep the others out.
 * One public address can only occupy part of the download turns at a time.
 * Each client address is throttled, and a watchdog interrupts requests that do not
 * arrive or transfers that do not finish in time, which closes the connection.
 */
public final class PackHost {

    /** The pack being served. */
    private record Served(String sha1, byte[] bytes) {
    }

    /** Request counters since the host started. */
    public record Stats(long requests, long served, long notFound, long methodNotAllowed, long throttled,
                        long busy, long bytes) {
    }

    private final HttpServer server;
    private final ThreadPoolExecutor pool;
    private final ScheduledExecutorService watchdog;
    private final RateLimiter limiter;
    private final long timeoutSeconds;
    /** Downloads being sent; further ones wait for a turn. */
    private final Semaphore downloads;
    private volatile Served current;
    private volatile boolean stopped;

    /** How long a client may take to send its request. */
    private static final long REQUEST_SECONDS = 10;
    private final ThreadLocal<Deadline> deadline = new ThreadLocal<>();
    private final int perAddress;

    private final LongAdder requests = new LongAdder();
    private final LongAdder served = new LongAdder();
    private final LongAdder notFound = new LongAdder();
    private final LongAdder methodNotAllowed = new LongAdder();
    private final LongAdder throttled = new LongAdder();
    private final LongAdder busy = new LongAdder();
    private final LongAdder bytes = new LongAdder();

    private PackHost(HttpServer server, ThreadPoolExecutor pool, ScheduledExecutorService watchdog,
                     RateLimiter limiter, long timeoutSeconds, int maxConcurrent,
                     Predicate<InetAddress> capped) {
        this.capped = capped;
        this.perAddress = perAddress(maxConcurrent);
        this.downloads = new Semaphore(maxConcurrent, true);
        this.server = server;
        this.pool = pool;
        this.watchdog = watchdog;
        this.limiter = limiter;
        this.timeoutSeconds = timeoutSeconds;
    }

    /** Downloads in progress or waiting, by client key; only addresses that have one are listed. */
    private final Map<String, Integer> downloading = new ConcurrentHashMap<>();
    private final Predicate<InetAddress> capped;

    /** Binds and starts the host; fails with the bind error, leaving nothing running. */
    public static PackHost start(CoreSettings.PackHost settings, LongSupplier nanoClock) throws IOException {
        return start(settings, nanoClock, PackHost::publicAddress);
    }

    /** As above, with the choice of which addresses the per-address download cap applies to. */
    static PackHost start(CoreSettings.PackHost settings, LongSupplier nanoClock, Predicate<InetAddress> capped)
            throws IOException {
        int connections = connections(settings.maxConcurrent());
        ThreadPoolExecutor pool = new ThreadPoolExecutor(connections, connections,
                30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(connections),
                daemons("VibeCore-PackHost-"), new ThreadPoolExecutor.AbortPolicy());
        pool.allowCoreThreadTimeOut(true);
        ScheduledThreadPoolExecutor watchdog = new ScheduledThreadPoolExecutor(1, daemons("VibeCore-PackHost-Watchdog-"));
        watchdog.setRemoveOnCancelPolicy(true);
        HttpServer server;
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getByName(settings.bind()), settings.port()), 64);
        } catch (IOException | RuntimeException failure) {
            pool.shutdownNow();
            watchdog.shutdownNow();
            throw failure;
        }
        PackHost host = new PackHost(server, pool, watchdog, new RateLimiter(settings.requestsPerMinute(), nanoClock),
                settings.timeoutSeconds(), settings.maxConcurrent(), capped);
        Executor bounded = task -> {
            try {
                pool.execute(() -> host.timed(task));
            } catch (RejectedExecutionException full) {
                host.busy.increment();
                // the server closes the connection of a task it could not hand over
                throw full;
            }
        };
        server.setExecutor(bounded);
        server.createContext("/", host::handle);
        server.start();
        return host;
    }

    /**
     * How many connections are handled at once, and how many more may wait. A thread that reads an unfinished
     * request or waits for a download turn costs little, so there are more of them than downloads.
     */
    static int connections(int maxConcurrent) {
        return Math.max(64, 8 * maxConcurrent);
    }

    /** How many downloads one public address may have at once, waiting ones included. */
    static int perAddress(int maxConcurrent) {
        return Math.max(2, maxConcurrent / 2);
    }

    /** Loopback and private addresses are usually a reverse proxy or the local network, shared by many. */
    static boolean publicAddress(InetAddress address) {
        byte[] bytes = address.getAddress();
        boolean uniqueLocal = bytes.length == 16 && (bytes[0] & 0xFE) == 0xFC;
        return !(address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress()
                || uniqueLocal);
    }

    /** Runs one connection's work with a deadline, from the first byte of the request to the last of the answer. */
    private void timed(Runnable task) {
        Deadline limit = new Deadline(Thread.currentThread());
        deadline.set(limit);
        try {
            limit.expireIn(Math.min(REQUEST_SECONDS, timeoutSeconds));
            task.run();
        } finally {
            limit.finish();
            deadline.remove();
        }
    }

    /**
     * Interrupts one worker thread when its time is up. A blocking read or write of a socket channel
     * ends with the connection closed when its thread is interrupted.
     */
    private final class Deadline {

        private final Thread worker;
        private ScheduledFuture<?> alarm;
        private int generation;

        private Deadline(Thread worker) {
            this.worker = worker;
        }

        synchronized void expireIn(long seconds) {
            cancel();
            int armed = generation;
            alarm = watchdog.schedule(() -> expire(armed), seconds, TimeUnit.SECONDS);
        }

        private synchronized void expire(int armed) {
            if (armed == generation) {
                worker.interrupt();
            }
        }

        private void cancel() {
            generation++;
            if (alarm != null) {
                alarm.cancel(false);
            }
        }

        synchronized void finish() {
            cancel();
            // an interrupt that came too late must not reach the next task of this thread
            Thread.interrupted();
        }
    }

    /**
     * The key requests are counted under. One IPv6 subscriber usually holds a whole /64, so such
     * addresses are counted together and cannot fill the limiter's table on their own.
     */
    static String clientKey(InetAddress address) {
        byte[] bytes = address.getAddress();
        return bytes.length == 16 ? HexFormat.of().formatHex(bytes, 0, 8) + "/64" : address.getHostAddress();
    }

    private static ThreadFactory daemons(String prefix) {
        AtomicInteger counter = new AtomicInteger();
        return task -> {
            Thread thread = new Thread(task, prefix + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
    }

    /** Switches to a new pack in one step; the previous hash answers 404 from then on. */
    public void serve(String sha1, byte[] content) {
        if (!HostAddress.isSha1(sha1)) {
            throw new IllegalArgumentException("sha1 must be 40 lower-case hex digits");
        }
        current = new Served(sha1, content.clone());
    }

    public Optional<String> servedHash() {
        Served snapshot = current;
        return snapshot == null ? Optional.empty() : Optional.of(snapshot.sha1());
    }

    public InetSocketAddress address() {
        return server.getAddress();
    }

    public Stats stats() {
        return new Stats(requests.sum(), served.sum(), notFound.sum(), methodNotAllowed.sum(), throttled.sum(),
                busy.sum(), bytes.sum());
    }

    /** Stops listening and releases the port. Safe to call more than once. */
    public void stop() {
        if (stopped) {
            return;
        }
        stopped = true;
        server.stop(0);
        pool.shutdownNow();
        watchdog.shutdownNow();
        current = null;
    }

    private void handle(HttpExchange exchange) throws IOException {
        requests.increment();
        try {
            // the request has arrived; the answer gets the configured transfer time
            Deadline limit = deadline.get();
            if (limit != null) {
                limit.expireIn(timeoutSeconds);
            }
            String client = clientKey(exchange.getRemoteAddress().getAddress());
            if (!limiter.tryAcquire(client)) {
                throttled.increment();
                exchange.getResponseHeaders().set("Retry-After", "60");
                reply(exchange, 429);
                return;
            }
            Served snapshot = current;
            PackRoute.Outcome outcome = PackRoute.resolve(exchange.getRequestMethod(),
                    exchange.getRequestURI().getRawPath(), snapshot == null ? null : snapshot.sha1());
            switch (outcome) {
                case METHOD_NOT_ALLOWED -> {
                    methodNotAllowed.increment();
                    exchange.getResponseHeaders().set("Allow", "GET, HEAD");
                    reply(exchange, 405);
                }
                case NOT_FOUND -> {
                    notFound.increment();
                    reply(exchange, 404);
                }
                case SERVE_HEAD -> {
                    packHeaders(exchange, snapshot);
                    exchange.sendResponseHeaders(200, -1);
                    served.increment();
                }
                case SERVE -> {
                    InetAddress remote = exchange.getRemoteAddress().getAddress();
                    boolean counted = capped.test(remote);
                    if (counted && downloading.merge(client, 1, Integer::sum) > perAddress) {
                        finished(client);
                        throttled.increment();
                        exchange.getResponseHeaders().set("Retry-After", "10");
                        reply(exchange, 429);
                        return;
                    }
                    try {
                        downloads.acquire();
                        try {
                            // waiting for the turn does not count against the transfer time
                            if (limit != null) {
                                limit.expireIn(timeoutSeconds);
                            }
                            packHeaders(exchange, snapshot);
                            exchange.sendResponseHeaders(200, snapshot.bytes().length);
                            try (OutputStream out = exchange.getResponseBody()) {
                                out.write(snapshot.bytes());
                            }
                        } finally {
                            downloads.release();
                        }
                    } finally {
                        if (counted) {
                            finished(client);
                        }
                    }
                    served.increment();
                    bytes.add(snapshot.bytes().length);
                }
            }
        } catch (IOException | InterruptedException | RuntimeException failure) {
            // client went away, timed out or sent garbage: nothing to answer
        } finally {
            exchange.close();
        }
    }

    private void finished(String client) {
        downloading.computeIfPresent(client, (key, count) -> count > 1 ? count - 1 : null);
    }

    private static void packHeaders(HttpExchange exchange, Served pack) {
        var headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "application/zip");
        headers.set("Content-Length", Integer.toString(pack.bytes().length));
        headers.set("Cache-Control", "public, max-age=31536000, immutable");
        headers.set("X-Content-Type-Options", "nosniff");
    }

    private static void reply(HttpExchange exchange, int status) throws IOException {
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, -1);
    }
}
