package com.nilechainlabs.apigateway.filter;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Single source of truth for turning a raw request path into the form every gateway allow/deny
 * decision is made against. Without this, {@code AuthenticationFilter} and
 * {@code InternalPathDenyFilter} would each need their own decode/collapse logic, and a gap
 * between the two is exactly how an encoded or dot-segment path smuggles a fragment past one
 * check but not the other.
 *
 * <p>Decodes percent-encoding (including doubly-encoded forms like {@code %252e}), collapses
 * repeated slashes, and resolves {@code .}/{@code ..} segments — so {@code
 * /api/v1/auth/login/../../admin}, {@code /api/v1/auth/login/%2e%2e/%2e%2e/admin} and {@code
 * /api/v1//auth/login} all normalize to a canonical path before any allowlist or denylist
 * comparison runs. Only used to make the decision; the original request path forwarded
 * downstream is untouched.
 */
final class GatewayPathNormalizer {

    private GatewayPathNormalizer() {
    }

    static String normalize(String rawPath) {
        if (rawPath == null || rawPath.isEmpty()) {
            return "/";
        }
        return resolveDotSegments(fullyDecode(rawPath));
    }

    /**
     * Decodes repeatedly (bounded) so a doubly-encoded fragment (e.g. {@code %252e%252e}
     * decoding first to {@code %2e%2e} and only then to {@code ..}) can't survive a single pass.
     * {@code +} is escaped first because {@link URLDecoder} treats it as a space, which is
     * form-encoding behaviour, not path-encoding behaviour.
     */
    private static String fullyDecode(String value) {
        String current = value;
        for (int i = 0; i < 3; i++) {
            String next;
            try {
                next = URLDecoder.decode(current.replace("+", "%2B"), StandardCharsets.UTF_8);
            } catch (IllegalArgumentException e) {
                break;
            }
            if (next.equals(current)) {
                break;
            }
            current = next;
        }
        return current;
    }

    /** Also collapses repeated slashes, since an empty segment between two slashes is dropped. */
    private static String resolveDotSegments(String path) {
        Deque<String> stack = new ArrayDeque<>();
        for (String segment : path.split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".")) {
                continue;
            }
            if (segment.equals("..")) {
                if (!stack.isEmpty()) {
                    stack.removeLast();
                }
                continue;
            }
            stack.addLast(segment);
        }
        if (stack.isEmpty()) {
            return "/";
        }
        return "/" + String.join("/", stack);
    }
}
