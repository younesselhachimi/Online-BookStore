package com.bookstore.client.api;

import com.bookstore.client.api.GatewayClient.GatewayException;
import com.bookstore.client.model.ClientSession;
import com.bookstore.client.model.ClientSession.LoginResponse;
import com.bookstore.client.model.ClientSession.Snapshot;
import java.io.IOException;
import java.net.ConnectException;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;

/**
 * Supplies access tokens to protected requests and renews them for the login that started each request.
 * An operation renews at most once: either before sending, or after an authentication 401.
 */
public final class SessionTokens {
    private static final Duration EARLY_REFRESH = Duration.ofSeconds(30);

    /** The single Auth operation this class needs (AuthApi::refresh in production). */
    @FunctionalInterface
    public interface TokenRefresh {
        LoginResponse refresh(String refreshToken) throws IOException, InterruptedException;
    }

    /** A protected request that needs an access token. */
    @FunctionalInterface
    public interface TokenCall<T> {
        T run(String accessToken) throws IOException, InterruptedException;
    }

    private final TokenRefresh auth;
    private final ClientSession session;
    private final Clock clock;
    private final Object refreshLock = new Object();

    public SessionTokens(TokenRefresh auth, ClientSession session, Clock clock) {
        this.auth = Objects.requireNonNull(auth);
        this.session = Objects.requireNonNull(session);
        this.clock = Objects.requireNonNull(clock);
    }

    public <T> T call(long generation, TokenCall<T> request) throws IOException, InterruptedException {
        Objects.requireNonNull(request);
        LoginResponse login = requireLogin(generation);
        boolean renewedBeforeRequest = !clock.instant().plus(EARLY_REFRESH).isBefore(login.accessExpiresAt());
        String token = renewedBeforeRequest ? refresh(generation, login.token()) : login.token();

        try {
            return request.run(token);
        } catch (GatewayException rejected) {
            if (rejected.getStatusCode() != 401) throw rejected;
            /*
             * Current Catalog contract:
             * Gateway rejects invalid access tokens with 401 BEFORE forwarding.
             * Catalog admin handlers use 403 for a missing/insufficient role.
             *
             * Therefore, this authentication rejection can be retried safely.
             * Recheck this contract before using the wrapper for other services.
             *
             * Never automatically retry timeouts or connection failures:
             * the protected operation may already have succeeded.
             */
            if (renewedBeforeRequest) {
                throw endSession(generation, "Your renewed session was rejected. Please sign in again.");
            }
        }

        String renewedToken = refresh(generation, token);
        try {
            return request.run(renewedToken);
        } catch (GatewayException rejectedAgain) {
            if (rejectedAgain.getStatusCode() == 401) {
                throw endSession(generation, "Your session was rejected. Please sign in again.");
            }
            throw rejectedAgain;
        }
    }

    /**
     * One refresh at a time: Auth rotates refresh tokens and treats reuse as theft.
     * Waiting requests reuse a renewal only if it belongs to their own login.
     */
    private String refresh(long generation, String staleToken) throws IOException, InterruptedException {
        synchronized (refreshLock) {
            LoginResponse login = requireLogin(generation);
            if (!login.token().equals(staleToken)) return login.token(); // Same login, already renewed.

            LoginResponse fresh;
            try {
                fresh = auth.refresh(login.refreshToken());
            } catch (ConnectException notSent) {
                // Connection to Gateway was not established.
                // Keep the session so the user can try again later.
                throw notSent;
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                // Auth might already have rotated the refresh token.
                throw endSession(generation, "Session renewal was interrupted. Please sign in again.");
            } catch (IOException uncertain) {
                /*
                 * Includes rejected refreshes, lost responses, malformed responses
                 * and connection timeouts.
                 *
                 * Conservative policy: if successful renewal cannot be confirmed,
                 * discard the local session rather than reuse a possibly consumed
                 * refresh token.
                 */
                throw endSession(generation, "Your session could not be renewed. Please sign in again.");
            }

            if (fresh == null || fresh.userId() != login.userId()
                    || fresh.token().equals(login.token())
                    || fresh.refreshToken().equals(login.refreshToken())
                    || !fresh.accessExpiresAt().isAfter(clock.instant())) {
                throw endSession(generation, "Auth returned an invalid renewal. Please sign in again.");
            }
            if (!session.replace(generation, fresh)) {
                throw new SessionExpiredException(generation, "This login is no longer active.");
            }
            return fresh.token();
        }
    }

    private LoginResponse requireLogin(long generation) throws SessionExpiredException {
        Snapshot current = session.snapshot();
        if (current == null || current.generation() != generation) {
            throw new SessionExpiredException(generation, "This login is no longer active.");
        }
        return current.login();
    }

    private SessionExpiredException endSession(long generation, String message) {
        session.clearIf(generation);
        return new SessionExpiredException(generation, message);
    }
}
