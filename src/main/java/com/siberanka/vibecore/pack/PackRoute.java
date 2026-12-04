package com.siberanka.vibecore.pack;

/** Decides what the embedded host does with a request; never touches the file system. */
public final class PackRoute {

    /** What to answer. */
    public enum Outcome {
        /** Send the pack with its body. */
        SERVE,
        /** Send the pack headers only. */
        SERVE_HEAD,
        METHOD_NOT_ALLOWED,
        NOT_FOUND
    }

    private PackRoute() {
    }

    /**
     * @param method  HTTP method as received
     * @param rawPath request path exactly as sent, still percent-encoded
     * @param current SHA-1 of the pack being served, or null when none is
     */
    public static Outcome resolve(String method, String rawPath, String current) {
        boolean get = method.equals("GET");
        if (!get && !method.equals("HEAD")) {
            return Outcome.METHOD_NOT_ALLOWED;
        }
        if (current == null || rawPath == null || !rawPath.equals(HostAddress.path(current))) {
            return Outcome.NOT_FOUND;
        }
        return get ? Outcome.SERVE : Outcome.SERVE_HEAD;
    }
}
