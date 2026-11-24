package org.example.demo.util;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

/**
 * JWT 校验的回归测试（对应测评 SEC-01/04）。
 * <p>
 * 这些断言盯的是"什么样的令牌必须被拒绝"，而不是签发-解析的快乐路径：
 * 无 exp、未来 iat、超长 sub、issuer 不符、弱密钥、源码里的历史默认密钥。
 */
class JwtUtilTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";
    private static final String ISSUER = "student-rag";

    private JwtUtil newJwt() {
        JwtUtil jwt = new JwtUtil();
        ReflectionTestUtils.setField(jwt, "secret", SECRET);
        ReflectionTestUtils.setField(jwt, "expiration", 3_600_000L);
        ReflectionTestUtils.setField(jwt, "issuer", ISSUER);
        jwt.checkConfig();
        return jwt;
    }

    private String sign(String issuer, String subject, Long userId, Integer ver,
                        Date issuedAt, Date expiration) {
        var builder = Jwts.builder()
                .issuer(issuer)
                .subject(subject)
                .claim("userId", userId)
                .claim("ver", ver)
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)));
        if (issuedAt != null) {
            builder.issuedAt(issuedAt);
        }
        if (expiration != null) {
            builder.expiration(expiration);
        }
        return builder.compact();
    }

    @Test
    @DisplayName("正常令牌可以解析出 userId 与版本号")
    void validToken() {
        JwtUtil jwt = newJwt();
        String token = jwt.generateToken(7L, "admin", "ADMIN", 3);
        var claims = jwt.parseToken(token);
        assertEquals(7L, jwt.getUserId(claims));
        assertEquals(3, jwt.getTokenVersion(claims));
        assertEquals("admin", jwt.getUsername(claims));
    }

    @Test
    @DisplayName("没有 exp 的令牌必须拒绝（否则永久有效）")
    void missingExpiration() {
        JwtUtil jwt = newJwt();
        String token = sign(ISSUER, "admin", 1L, 0, new Date(), null);
        assertThrows(JwtException.class, () -> jwt.parseToken(token));
    }

    @Test
    @DisplayName("iat 在未来的令牌必须拒绝")
    void futureIssuedAt() {
        JwtUtil jwt = newJwt();
        Date future = new Date(System.currentTimeMillis() + 10 * 60_000);
        String token = sign(ISSUER, "admin", 1L, 0, future, new Date(future.getTime() + 3_600_000));
        assertThrows(JwtException.class, () -> jwt.parseToken(token));
    }

    @Test
    @DisplayName("sub 超长的令牌必须拒绝")
    void longSubject() {
        JwtUtil jwt = newJwt();
        String token = sign(ISSUER, "a".repeat(200), 1L, 0, new Date(),
                new Date(System.currentTimeMillis() + 3_600_000));
        assertThrows(JwtException.class, () -> jwt.parseToken(token));
    }

    @Test
    @DisplayName("issuer 不匹配的令牌必须拒绝")
    void wrongIssuer() {
        JwtUtil jwt = newJwt();
        String token = sign("another-system", "admin", 1L, 0, new Date(),
                new Date(System.currentTimeMillis() + 3_600_000));
        assertThrows(JwtException.class, () -> jwt.parseToken(token));
    }

    @Test
    @DisplayName("缺少 ver 的令牌必须拒绝")
    void missingVersion() {
        JwtUtil jwt = newJwt();
        String token = sign(ISSUER, "admin", 1L, null, new Date(),
                new Date(System.currentTimeMillis() + 3_600_000));
        assertThrows(JwtException.class, () -> jwt.parseToken(token));
    }

    @Test
    @DisplayName("短密钥启动即失败")
    void weakSecret() {
        JwtUtil jwt = new JwtUtil();
        ReflectionTestUtils.setField(jwt, "secret", "short");
        ReflectionTestUtils.setField(jwt, "expiration", 3_600_000L);
        ReflectionTestUtils.setField(jwt, "issuer", ISSUER);
        assertThrows(IllegalStateException.class, jwt::checkConfig);
    }

    @Test
    @DisplayName("源码里公开过的默认密钥必须拒绝启动")
    void leakedDefaultSecret() {
        JwtUtil jwt = new JwtUtil();
        ReflectionTestUtils.setField(jwt, "secret",
                "dev-only-insecure-secret-do-not-use-in-production-0123456789");
        ReflectionTestUtils.setField(jwt, "expiration", 3_600_000L);
        ReflectionTestUtils.setField(jwt, "issuer", ISSUER);
        assertThrows(IllegalStateException.class, jwt::checkConfig);
    }

    @Test
    @DisplayName("有效期超过 24 小时的配置必须拒绝")
    void ttlTooLong() {
        JwtUtil jwt = new JwtUtil();
        ReflectionTestUtils.setField(jwt, "secret", SECRET);
        ReflectionTestUtils.setField(jwt, "expiration", 25 * 3_600_000L);
        ReflectionTestUtils.setField(jwt, "issuer", ISSUER);
        assertThrows(IllegalStateException.class, jwt::checkConfig);
    }
}
