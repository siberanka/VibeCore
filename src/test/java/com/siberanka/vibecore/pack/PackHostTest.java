package com.siberanka.vibecore.pack;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.config.CoreSettings;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Runs the real host on an ephemeral loopback port. */
class PackHostTest {

    private static final String HASH = "0123456789abcdef0123456789abcdef01234567";
    private static final String OTHER = "fedcba9876543210fedcba9876543210fedcba98";
    private static final byte[] CONTENT = new byte[70_000];

    static {
        for (int index = 0; index < CONTENT.length; index++) {
            CONTENT[index] = (byte) (index * 31);
        }
    }

    private PackHost host;

    private PackHost start(int perMinute) throws IOException {
        host = PackHost.start(new CoreSettings.PackHost(true, "127.0.0.1", 0, "http://127.0.0.1", perMinute, 4, 30),
                new AtomicLong()::get);
        host.serve(HASH, CONTENT);
        return host;
    }

    @AfterEach
    void stop() {
        if (host != null) {
            host.stop();
        }
    }

    private record Reply(int status, String headers, byte[] body) {
        String header(String name) {
            for (String line : headers.split("\r\n")) {
                if (line.toLowerCase(Locale.ROOT).startsWith(name.toLowerCase(Locale.ROOT) + ":")) {
                    return line.substring(line.indexOf(':') + 1).trim();
                }
            }
            return null;
        }
    }

    /** Sends the request line exactly as given, so no client library can normalise the path. */
    private Reply request(String method, String target) throws IOException {
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), host.address().getPort())) {
            socket.setSoTimeout(10_000);
            socket.getOutputStream().write((method + " " + target + " HTTP/1.1\r\nHost: test\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            socket.getOutputStream().flush();
            InputStream in = socket.getInputStream();
            ByteArrayOutputStream head = new ByteArrayOutputStream();
            String end = new String(new char[] {13, 10, 13, 10});
            while (!head.toString(StandardCharsets.ISO_8859_1).endsWith(end)) {
                int next = in.read();
                if (next < 0) {
                    throw new IOException("closed before the end of the headers");
                }
                head.write(next);
            }
            String headers = head.toString(StandardCharsets.ISO_8859_1);
            int status = Integer.parseInt(headers.substring(9, 12));
            Reply reply = new Reply(status, headers, new byte[0]);
            String length = reply.header("Content-Length");
            byte[] body = method.equals("HEAD") || length == null ? new byte[0] : in.readNBytes(Integer.parseInt(length));
            return new Reply(status, headers, body);
        }
    }

    @Test
    void servesTheCurrentPackWithCorrectHeaders() throws IOException {
        start(100);
        Reply reply = request("GET", "/" + HASH + ".zip");
        assertEquals(200, reply.status());
        assertArrayEquals(CONTENT, reply.body());
        assertEquals("application/zip", reply.header("Content-Type"));
        assertEquals(Integer.toString(CONTENT.length), reply.header("Content-Length"));
    }

    @Test
    void headAnswersWithHeadersOnly() throws IOException {
        start(100);
        Reply reply = request("HEAD", "/" + HASH + ".zip");
        assertEquals(200, reply.status());
        assertEquals(0, reply.body().length);
        assertEquals(Integer.toString(CONTENT.length), reply.header("Content-Length"));
        assertEquals("application/zip", reply.header("Content-Type"));
    }

    @Test
    void everythingElseIsNotFoundOrNotAllowed() throws IOException {
        start(100);
        for (String target : new String[] {"/" + OTHER + ".zip", "/", "/config.yml", "/../config.yml", "/%2e%2e/x",
                "/" + HASH + ".zip/..", "/" + HASH + ".zip/", "/plugins/VibeCore/config.yml", "/..%2f..%2fconfig.yml"}) {
            assertEquals(404, request("GET", target).status(), target);
        }
        Reply post = request("POST", "/" + HASH + ".zip");
        assertEquals(405, post.status());
        assertEquals("GET, HEAD", post.header("Allow"));
        assertEquals(405, request("DELETE", "/").status());
    }

    @Test
    void rebuildSwitchesTheHashAtOnce() throws IOException {
        start(100);
        host.serve(OTHER, new byte[] {1, 2, 3});
        assertEquals(404, request("GET", "/" + HASH + ".zip").status());
        Reply fresh = request("GET", "/" + OTHER + ".zip");
        assertEquals(200, fresh.status());
        assertArrayEquals(new byte[] {1, 2, 3}, fresh.body());
        assertEquals(OTHER, host.servedHash().orElseThrow());
    }

    @Test
    void throttlesAfterTheLimit() throws IOException {
        start(3);
        for (int index = 0; index < 3; index++) {
            assertEquals(404, request("GET", "/nothing").status());
        }
        Reply refused = request("GET", "/" + HASH + ".zip");
        assertEquals(429, refused.status());
        assertEquals("60", refused.header("Retry-After"));
        assertEquals(1, host.stats().throttled());
        assertEquals(4, host.stats().requests());
    }

    @Test
    void stopReleasesThePort() throws IOException {
        start(100);
        int port = host.address().getPort();
        host.stop();
        host.stop();
        try (ServerSocket again = new ServerSocket(port, 1, InetAddress.getLoopbackAddress())) {
            assertTrue(again.isBound());
        }
    }

    @Test
    void aBusyPortFailsCleanly() throws IOException {
        try (ServerSocket taken = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            var settings = new CoreSettings.PackHost(true, "127.0.0.1", taken.getLocalPort(), "http://127.0.0.1", 10, 2, 30);
            assertThrows(IOException.class, () -> PackHost.start(settings, System::nanoTime));
        }
    }

    @Test
    void halfSentRequestsDoNotHoldTheHostForLong() throws Exception {
        host = PackHost.start(new CoreSettings.PackHost(true, "127.0.0.1", 0, "http://127.0.0.1", 100, 2, 2),
                new AtomicLong()::get);
        host.serve(HASH, CONTENT);
        java.util.List<Socket> stalled = new java.util.ArrayList<>();
        try {
            for (int index = 0; index < 3; index++) {
                Socket socket = new Socket(InetAddress.getLoopbackAddress(), host.address().getPort());
                stalled.add(socket);
                // an unfinished request line; a few bytes are enough to occupy a request thread
                socket.getOutputStream().write('G');
                socket.getOutputStream().flush();
            }
            Thread.sleep(500);
            try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), host.address().getPort())) {
                socket.setSoTimeout(15_000);
                socket.getOutputStream().write(("HEAD /" + HASH + ".zip HTTP/1.1\r\nHost: x\r\n\r\n")
                        .getBytes(StandardCharsets.US_ASCII));
                byte[] answer = socket.getInputStream().readNBytes(12);
                assertEquals("HTTP/1.1 200", new String(answer, StandardCharsets.US_ASCII));
            }
        } finally {
            for (Socket socket : stalled) {
                socket.close();
            }
        }
    }

    @Test
    void playersArrivingTogetherAllGetThePackAndStalledOnesDoNotKeepThemOut() throws Exception {
        host = PackHost.start(new CoreSettings.PackHost(true, "127.0.0.1", 0, "http://127.0.0.1", 1000, 2, 30),
                new AtomicLong()::get);
        byte[] pack = new byte[2 * 1024 * 1024];
        host.serve(HASH, pack);
        java.util.List<Socket> stalled = new java.util.ArrayList<>();
        try (var players = java.util.concurrent.Executors.newFixedThreadPool(40)) {
            for (int index = 0; index < 20; index++) {
                Socket socket = new Socket(InetAddress.getLoopbackAddress(), host.address().getPort());
                stalled.add(socket);
                socket.getOutputStream().write('G');
            }
            java.util.concurrent.Callable<Integer> download = () -> {
                try (var stream = java.net.URI.create("http://127.0.0.1:" + host.address().getPort() + "/" + HASH
                        + ".zip").toURL().openStream()) {
                    return stream.readAllBytes().length;
                }
            };
            for (var result : players.invokeAll(java.util.Collections.nCopies(40, download), 8,
                    java.util.concurrent.TimeUnit.SECONDS)) {
                assertEquals(pack.length, result.get());
            }
        } finally {
            for (Socket socket : stalled) {
                socket.close();
            }
        }
    }

    @Test
    void connectionsBeyondTheQueueAreClosed() throws Exception {
        host = PackHost.start(new CoreSettings.PackHost(true, "127.0.0.1", 0, "http://127.0.0.1", 100, 1, 30),
                new AtomicLong()::get);
        java.util.List<Socket> sockets = new java.util.ArrayList<>();
        try {
            // as many as are handled, as many as may wait, and one more
            for (int index = 0; index <= 2 * PackHost.connections(1); index++) {
                Socket socket = new Socket(InetAddress.getLoopbackAddress(), host.address().getPort());
                sockets.add(socket);
                socket.getOutputStream().write('G');
                Thread.sleep(20);
            }
            Socket last = sockets.getLast();
            last.setSoTimeout(5_000);
            int read;
            try {
                read = last.getInputStream().read();
            } catch (java.net.SocketException reset) {
                read = -1;
            }
            assertEquals(-1, read);
            assertEquals(1, host.stats().busy());
        } finally {
            for (Socket socket : sockets) {
                socket.close();
            }
        }
    }

    @Test
    void aDownloadThatIsNotReadFreesItsThread() throws Exception {
        host = PackHost.start(new CoreSettings.PackHost(true, "127.0.0.1", 0, "http://127.0.0.1", 100, 1, 2),
                new AtomicLong()::get);
        host.serve(HASH, new byte[64 * 1024 * 1024]);
        try (Socket stalled = new Socket()) {
            stalled.setReceiveBufferSize(4096);
            stalled.connect(new java.net.InetSocketAddress(InetAddress.getLoopbackAddress(), host.address().getPort()));
            stalled.getOutputStream().write(("GET /" + HASH + ".zip HTTP/1.1\r\nHost: x\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
            Thread.sleep(500);
            try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), host.address().getPort())) {
                socket.setSoTimeout(15_000);
                socket.getOutputStream().write(("HEAD /" + HASH + ".zip HTTP/1.1\r\nHost: x\r\n\r\n")
                        .getBytes(StandardCharsets.US_ASCII));
                assertEquals("HTTP/1.1 200",
                        new String(socket.getInputStream().readNBytes(12), StandardCharsets.US_ASCII));
            }
        }
    }

    @Test
    void oneAddressCannotTakeEveryDownloadTurn() throws Exception {
        var settings = new CoreSettings.PackHost(true, "127.0.0.1", 0, "http://127.0.0.1", 100, 4, 3);
        // loopback is exempt in the real host; the test counts it like a public address
        host = PackHost.start(settings, new AtomicLong()::get, address -> true);
        host.serve(HASH, new byte[64 * 1024 * 1024]);
        java.util.List<Socket> slow = new java.util.ArrayList<>();
        try {
            for (int index = 0; index < PackHost.perAddress(4); index++) {
                Socket socket = new Socket();
                socket.setReceiveBufferSize(4096);
                socket.connect(new java.net.InetSocketAddress(InetAddress.getLoopbackAddress(),
                        host.address().getPort()));
                slow.add(socket);
                socket.getOutputStream().write(("GET /" + HASH + ".zip HTTP/1.1\r\nHost: x\r\n\r\n")
                        .getBytes(StandardCharsets.US_ASCII));
            }
            Thread.sleep(500);
            try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), host.address().getPort())) {
                socket.setSoTimeout(10_000);
                socket.getOutputStream().write(("GET /" + HASH + ".zip HTTP/1.1\r\nHost: x\r\n\r\n")
                        .getBytes(StandardCharsets.US_ASCII));
                assertEquals("HTTP/1.1 429",
                        new String(socket.getInputStream().readNBytes(12), StandardCharsets.US_ASCII));
            }
        } finally {
            for (Socket socket : slow) {
                socket.close();
            }
        }
        assertEquals(1, host.stats().throttled());
    }

    @Test
    void proxiesAndLocalNetworksAreNotCappedPerAddress() throws Exception {
        for (String shared : new String[] {"127.0.0.1", "::1", "10.0.0.2", "192.168.1.9", "fd00::1", "fe80::1"}) {
            assertFalse(PackHost.publicAddress(InetAddress.getByName(shared)), shared);
        }
        assertTrue(PackHost.publicAddress(InetAddress.getByName("192.0.2.7")));
        assertTrue(PackHost.publicAddress(InetAddress.getByName("2001:db8::1")));
    }

    @Test
    void addressesOfOneIpv6NetworkShareOneLimit() throws Exception {
        assertEquals(PackHost.clientKey(InetAddress.getByName("2001:db8:1:2::1")),
                PackHost.clientKey(InetAddress.getByName("2001:db8:1:2:ffff::9")));
        assertNotEquals(PackHost.clientKey(InetAddress.getByName("2001:db8:1:2::1")),
                PackHost.clientKey(InetAddress.getByName("2001:db8:1:3::1")));
        assertEquals("192.0.2.7", PackHost.clientKey(InetAddress.getByName("192.0.2.7")));
    }
}
