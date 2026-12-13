package com.bookstore.client;

import com.bookstore.client.api.GatewayClient.GatewayException;
import com.bookstore.client.api.SessionExpiredException;
import com.bookstore.client.api.SessionTokens;
import com.bookstore.client.model.ClientSession;
import com.bookstore.client.model.ClientSession.LoginResponse;
import org.junit.jupiter.api.Test;

import java.net.ConnectException;
import java.net.http.HttpTimeoutException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SessionTokensTest {
    private static final Instant NOW = Instant.parse("2026-12-13T12:00:00Z");
    private static final String A = "a".repeat(43);
    private static final String B = "b".repeat(43);
    private static final String C = "c".repeat(43);

    private final ClientSession session = new ClientSession();
    private final AtomicInteger refreshes = new AtomicInteger();

    private LoginResponse login(String access, char refresh, long userId, Instant expiration) {
        return new LoginResponse(access, userId, "ADMIN", String.valueOf(refresh).repeat(43),
                expiration.toString(), NOW.plus(Duration.ofDays(7)).toString());
    }

    private long signIn(Instant expiration) {
        session.setSession(login(A, 'r', 200, expiration));
        return session.snapshot().generation();
    }

    private SessionTokens tokens(SessionTokens.TokenRefresh refresh) {
        return new SessionTokens(token -> {
            refreshes.incrementAndGet();
            return refresh.refresh(token);
        }, session, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private SessionTokens renewing() {
        return tokens(token -> login(B, 's', 200, NOW.plusSeconds(1800)));
    }

    @Test
    void validTokenDoesNotRefresh() throws Exception {
        long generation = signIn(NOW.plusSeconds(600));
        assertEquals(A, renewing().call(generation, token -> token));
        assertEquals(0, refreshes.get());
    }

    @Test
    void expiringTokenRenewsBothTokens() throws Exception {
        long generation = signIn(NOW.plusSeconds(10));
        assertEquals(B, renewing().call(generation, token -> token));
        assertEquals("s".repeat(43), session.getRefreshToken());
        assertEquals(generation, session.snapshot().generation());
        assertEquals(1, refreshes.get());
    }

    @Test
    void unauthorizedRefreshesAndRetriesOnce() throws Exception {
        long generation = signIn(NOW.plusSeconds(600));
        List<String> sent = new ArrayList<>();
        String result = renewing().call(generation, token -> {
            sent.add(token);
            if (token.equals(A)) throw new GatewayException(401, "UNAUTHENTICATED", "test");
            return token;
        });
        assertEquals(B, result);
        assertEquals(List.of(A, B), sent);
        assertEquals(1, refreshes.get());
    }

    @Test
    void secondUnauthorizedEndsTheSession() {
        long generation = signIn(NOW.plusSeconds(600));
        AtomicInteger attempts = new AtomicInteger();
        assertThrows(SessionExpiredException.class, () -> renewing().call(generation, token -> {
            attempts.incrementAndGet();
            throw new GatewayException(401, "UNAUTHENTICATED", "test");
        }));
        assertEquals(2, attempts.get());
        assertEquals(1, refreshes.get());
        assertNull(session.snapshot());
    }

    @Test
    void proactiveRefreshDoesNotLeadToAnotherRefresh() {
        long generation = signIn(NOW.minusSeconds(1));
        AtomicInteger attempts = new AtomicInteger();
        assertThrows(SessionExpiredException.class, () -> renewing().call(generation, token -> {
            attempts.incrementAndGet();
            throw new GatewayException(401, "UNAUTHENTICATED", "test");
        }));
        assertEquals(1, attempts.get());
        assertEquals(1, refreshes.get());
    }

    @Test
    void forbiddenIsNotRetried() {
        long generation = signIn(NOW.plusSeconds(600));
        AtomicInteger attempts = new AtomicInteger();
        assertThrows(GatewayException.class, () -> renewing().call(generation, token -> {
            attempts.incrementAndGet();
            throw new GatewayException(403, "FORBIDDEN", "test");
        }));
        assertEquals(1, attempts.get());
        assertEquals(0, refreshes.get());
        assertEquals(A, session.getToken());
    }

    @Test
    void timedOutWriteIsNotRetried() {
        long generation = signIn(NOW.plusSeconds(600));
        AtomicInteger attempts = new AtomicInteger();
        assertThrows(HttpTimeoutException.class, () -> renewing().call(generation, token -> {
            attempts.incrementAndGet();
            throw new HttpTimeoutException("timeout");
        }));
        assertEquals(1, attempts.get());
        assertEquals(0, refreshes.get());
        assertEquals(A, session.getToken());
    }

    @Test
    void lostRefreshResponsePreventsReuse() {
        long generation = signIn(NOW.minusSeconds(1));
        SessionTokens lost = tokens(token -> { throw new HttpTimeoutException("response lost"); });
        assertThrows(SessionExpiredException.class, () -> lost.call(generation, token -> token));
        assertThrows(SessionExpiredException.class, () -> lost.call(generation, token -> token));
        assertEquals(1, refreshes.get());
        assertNull(session.snapshot());
    }

    @Test
    void connectionRefusedKeepsTheSession() {
        long generation = signIn(NOW.minusSeconds(1));
        SessionTokens offline = tokens(token -> { throw new ConnectException("refused"); });
        assertThrows(ConnectException.class, () -> offline.call(generation, token -> token));
        assertEquals(A, session.getToken());
    }

    @Test
    void oldOperationCannotUseAnotherLogin() {
        long oldGeneration = signIn(NOW.plusSeconds(600));
        session.clear();
        session.setSession(login(C, 'q', 300, NOW.plusSeconds(600)));
        AtomicInteger attempts = new AtomicInteger();
        assertThrows(SessionExpiredException.class, () -> renewing().call(oldGeneration, token -> {
            attempts.incrementAndGet();
            return token;
        }));
        assertEquals(0, attempts.get());
        assertEquals(C, session.getToken());
    }

    @Test
    void oldLogoutCannotMatchANewerLogin() {
        long oldGeneration = signIn(NOW.plusSeconds(600));
        session.clearIf(oldGeneration);
        long signedOutGeneration = session.generation();
        assertTrue(session.endedLogin(oldGeneration));
        session.setSession(login(C, 'q', 300, NOW.plusSeconds(600)));
        assertFalse(session.isSignedOutAt(signedOutGeneration));
        assertFalse(session.endedLogin(oldGeneration));
        assertFalse(session.clearIf(oldGeneration));
        assertEquals(C, session.getToken());
    }

    @Test
    void logoutDuringRefreshDiscardsRenewedTokens() throws Exception {
        long generation = signIn(NOW.minusSeconds(1));
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        SessionTokens slow = tokens(token -> {
            entered.countDown();
            if (!release.await(5, TimeUnit.SECONDS)) throw new HttpTimeoutException("test refresh timed out");
            return login(B, 's', 200, NOW.plusSeconds(1800));
        });
        FutureTask<String> request = new FutureTask<>(() -> slow.call(generation, token -> token));
        Thread worker = new Thread(request, "refresh-test");
        try {
            worker.start();
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            session.clear(); // The user clicks Sign out during the refresh.
            release.countDown();
            ExecutionException failure = assertThrows(ExecutionException.class,
                    () -> request.get(5, TimeUnit.SECONDS));
            assertInstanceOf(SessionExpiredException.class, failure.getCause());
            assertNull(session.snapshot());
        } finally {
            release.countDown();
            worker.interrupt();
            worker.join(5000);
        }
    }

    @Test
    void overlappingRequestsShareOneRefresh() throws Exception {
        long generation = signIn(NOW.minusSeconds(1));
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        SessionTokens slow = tokens(token -> {
            entered.countDown();
            if (!release.await(10, TimeUnit.SECONDS)) throw new HttpTimeoutException("test refresh timed out");
            return login(B, 's', 200, NOW.plusSeconds(1800));
        });
        List<FutureTask<String>> requests = new ArrayList<>();
        List<Thread> workers = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            FutureTask<String> request = new FutureTask<>(() -> slow.call(generation, token -> token));
            requests.add(request);
            workers.add(new Thread(request, "refresh-test-" + i));
        }
        try {
            workers.get(0).start();
            assertTrue(entered.await(5, TimeUnit.SECONDS)); // Hold the first refresh open.
            for (Thread worker : workers.subList(1, 4)) worker.start();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            for (Thread worker : workers.subList(1, 4)) { // Wait until the others queue on the refresh lock.
                while (worker.getState() != Thread.State.BLOCKED) {
                    assertTrue(System.nanoTime() < deadline, "Requests did not overlap");
                    Thread.sleep(5);
                }
            }
            release.countDown();
            for (FutureTask<String> request : requests) assertEquals(B, request.get(5, TimeUnit.SECONDS));
            assertEquals(1, refreshes.get());
        } finally {
            release.countDown();
            for (Thread worker : workers) worker.interrupt();
            for (Thread worker : workers) worker.join(5000);
        }
    }
}
