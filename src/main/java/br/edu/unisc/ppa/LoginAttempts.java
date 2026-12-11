package br.edu.unisc.ppa;

import static org.springframework.http.HttpStatus.TOO_MANY_REQUESTS;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
class LoginAttempts {
    private static final int LIMIT = 5;
    private static final int WINDOW = 15 * 60;
    private static final int CAPACITY = 4096;
    private final Clock clock;
    private final Map<Key, Entry> attempts = new HashMap<>();
    private final Semaphore checks = new Semaphore(4);

    private record Key(String address, String email) {}
    private record Entry(int count, long until) {}

    LoginAttempts(Clock clock) {
        this.clock = clock;
    }

    Long attempt(String address, String email, Supplier<Long> check) {
        Key key = new Key(address, email);
        consume(key);
        if (!checks.tryAcquire()) throw rateLimit("Muitas solicitações de login. Tente novamente em instantes.");
        try {
            Long account = check.get();
            if (account != null) clear(key);
            return account;
        } finally {
            checks.release();
        }
    }

    private synchronized void consume(Key key) {
        long now = clock.instant().getEpochSecond();
        Entry entry = attempts.get(key);
        if (entry == null || entry.until() <= now) {
            if (attempts.size() >= CAPACITY) {
                attempts.values().removeIf(e -> e.until() <= now);
                if (attempts.size() >= CAPACITY) throw rateLimit("Muitas solicitações de login. Tente novamente mais tarde.");
            }
            attempts.put(key, new Entry(1, now + WINDOW));
        } else if (entry.count() >= LIMIT) {
            throw rateLimit("Muitas tentativas. Aguarde até 15 minutos e tente novamente.");
        } else {
            attempts.put(key, new Entry(entry.count() + 1, entry.until()));
        }
    }

    private synchronized void clear(Key key) {
        attempts.remove(key);
    }

    private static ResponseStatusException rateLimit(String message) {
        return new ResponseStatusException(TOO_MANY_REQUESTS, message);
    }
}
