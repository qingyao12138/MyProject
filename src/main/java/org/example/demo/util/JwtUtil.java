package org.example.demo.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Slf4j
@Component
public class JwtUtil {

    /**
     * 与 application.yml 里 jwt.secret 的默认值保持一字不差。
     * 出现它就说明环境变量没注入——这个值在 Git 历史里，等于公开的签名密钥。
     */
    private static final String DEV_DEFAULT_SECRET =
            "dev-only-insecure-secret-do-not-use-in-production-0123456789";

    /** HS256 的密钥下限。少于 32 字节 JJWT 会直接拒绝签名，与其等到第一次登录才炸，不如启动就炸 */
    private static final int MIN_SECRET_BYTES = 32;

    @Value("${jwt.secret}")
    private String secret;

    @Value("${jwt.expiration}")
    private long expiration;

    /** 生产环境置 true：默认密钥不再是"警告一下放行"，而是拒绝启动 */
    @Value("${app.security.strict:false}")
    private boolean strict;

    @PostConstruct
    void checkSecret() {
        int length = secret == null ? 0 : secret.getBytes(StandardCharsets.UTF_8).length;
        if (length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "jwt.secret 只有 " + length + " 字节，HS256 至少需要 " + MIN_SECRET_BYTES
                            + " 字节；请通过环境变量 JWT_SECRET 注入");
        }
        if (DEV_DEFAULT_SECRET.equals(secret)) {
            String message = "JWT_SECRET 未注入，正在使用源码内的默认密钥——"
                    + "任何拿得到这份代码的人都能伪造 admin 令牌。"
                    + "部署时请在 .env 里设置 JWT_SECRET（例如 `openssl rand -hex 32`）";
            if (strict) {
                throw new IllegalStateException(message);
            }
            log.warn(message);
        }
    }

    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String generateToken(Long userId, String username, String role) {
        return Jwts.builder()
                .subject(username)
                .claim("userId", userId)
                .claim("role", role)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expiration))
                .signWith(getSigningKey())
                .compact();
    }

    public Claims parseToken(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public String getUsernameFromToken(String token) {
        return parseToken(token).getSubject();
    }

    public Long getUserIdFromToken(String token) {
        return parseToken(token).get("userId", Long.class);
    }

    public String getRoleFromToken(String token) {
        return parseToken(token).get("role", String.class);
    }

    public boolean isTokenExpired(String token) {
        return parseToken(token).getExpiration().before(new Date());
    }

    public boolean validateToken(String token) {
        try {
            parseToken(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
