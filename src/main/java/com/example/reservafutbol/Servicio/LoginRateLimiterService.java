package com.example.reservafutbol.Servicio;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Service
public class LoginRateLimiterService {

    private static final Logger log = LoggerFactory.getLogger(LoginRateLimiterService.class);

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long LOCKOUT_DURATION_MS = 10 * 60 * 1000L; // 10 minutos

    private static class AttemptInfo {
        int failedAttempts;
        long lastAttemptTime;

        AttemptInfo(int failedAttempts, long lastAttemptTime) {
            this.failedAttempts = failedAttempts;
            this.lastAttemptTime = lastAttemptTime;
        }
    }

    private final ConcurrentMap<String, AttemptInfo> attemptsMap = new ConcurrentHashMap<>();

    public boolean isBlocked(String clientIp) {
        if (clientIp == null || clientIp.isBlank()) {
            return false;
        }

        AttemptInfo info = attemptsMap.get(clientIp);
        if (info == null) {
            return false;
        }

        long now = System.currentTimeMillis();
        // Si ya pasó el tiempo de bloqueo, limpiar y permitir
        if (now - info.lastAttemptTime > LOCKOUT_DURATION_MS) {
            attemptsMap.remove(clientIp);
            return false;
        }

        return info.failedAttempts >= MAX_FAILED_ATTEMPTS;
    }

    public long getRemainingLockoutSeconds(String clientIp) {
        AttemptInfo info = attemptsMap.get(clientIp);
        if (info == null) return 0;
        long elapsed = System.currentTimeMillis() - info.lastAttemptTime;
        long remainingMs = LOCKOUT_DURATION_MS - elapsed;
        return Math.max(0, remainingMs / 1000);
    }

    public void recordFailedAttempt(String clientIp) {
        if (clientIp == null || clientIp.isBlank()) return;

        long now = System.currentTimeMillis();
        attemptsMap.compute(clientIp, (key, current) -> {
            if (current == null || (now - current.lastAttemptTime > LOCKOUT_DURATION_MS)) {
                return new AttemptInfo(1, now);
            } else {
                current.failedAttempts++;
                current.lastAttemptTime = now;
                return current;
            }
        });

        AttemptInfo updated = attemptsMap.get(clientIp);
        if (updated != null && updated.failedAttempts >= MAX_FAILED_ATTEMPTS) {
            log.warn("🚨 [RateLimiting] IP bloqueada por fuerza bruta: {} (Intentos fallidos: {})", clientIp, updated.failedAttempts);
        }
    }

    public void recordSuccessfulLogin(String clientIp) {
        if (clientIp != null) {
            attemptsMap.remove(clientIp);
        }
    }
}
