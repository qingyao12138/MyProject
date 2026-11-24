package org.example.demo.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

/**
 * JWT 签发与校验。
 * <p>
 * 安全边界（测评报告 SEC-01/04 的整改点）：
 * <ul>
 *   <li><b>密钥必须外部注入</b>：不再有源码内的默认值。缺 JWT_SECRET 直接启动失败，
 *       而不是"回退到一个 Git 里人人可见的字符串"。</li>
 *   <li><b>强制 exp / iat</b>：没有 exp 的令牌永久有效，必须拒绝；iat 不允许明显晚于当前时间。</li>
 *   <li><b>固定 issuer</b>：防止同一密钥被别的系统复用后令牌互认。</li>
 *   <li><b>限制 claim 长度</b>：sub 超长可用于日志/内存消耗。</li>
 *   <li><b>令牌只承载身份，不承载授权结论</b>：role 仅作展示与日志用途，
 *       真正的角色与权限由 {@code JwtAuthenticationFilter} 每次回查数据库。</li>
 * </ul>
 */
@Slf4j
@Component
public class JwtUtil {

    /**
     * 历史版本里的公开默认密钥。它出现在任何环境里都说明配置错了：
     * 这个字符串在 Git 历史里，等于全世界都能签发管理员令牌。
     */
    private static final String LEAKED_DEFAULT_SECRET =
            "dev-only-insecure-secret-do-not-use-in-production-0123456789";

    /** HS256 的密钥下限；少于 32 字节 JJWT 会拒绝签名 */
    private static final int MIN_SECRET_BYTES = 32;

    /** 允许的时钟偏差：iat 最多比当前时间晚 60 秒 */
    private static final long CLOCK_SKEW_MS = 60_000;

    /** 令牌最大有效期：24 小时。配置超过这个值视为错误配置 */
    private static final long MAX_TTL_MS = 24 * 60 * 60 * 1000L;

    /** sub 长度上限 */
    private static final int MAX_SUBJECT_LENGTH = 64;

    @Value("${jwt.secret}")
    private String secret;

    @Value("${jwt.expiration:28800000}")
    private long expiration;

    @Value("${jwt.issuer:student-rag}")
    private String issuer;

    @PostConstruct
    void checkConfig() {
        int length = secret == null ? 0 : secret.getBytes(StandardCharsets.UTF_8).length;
        if (length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "jwt.secret 未注入或长度不足（当前 " + length + " 字节，至少 "
                            + MIN_SECRET_BYTES + " 字节）。请通过环境变量 JWT_SECRET 注入，"
                            + "例如 openssl rand -hex 32 生成后写入 .env");
        }
        if (LEAKED_DEFAULT_SECRET.equals(secret)) {
            throw new IllegalStateException(
                    "检测到源码内公开过的默认 JWT 密钥，拒绝启动。"
                            + "请用 openssl rand -hex 32 重新生成并写入 .env");
        }
        if (expiration <= 0 || expiration > MAX_TTL_MS) {
            throw new IllegalStateException(
                    "jwt.expiration 必须在 1 秒到 24 小时之间，当前 " + expiration + "ms");
        }
        if (issuer == null || issuer.isBlank()) {
            throw new IllegalStateException("jwt.issuer 不能为空");
        }
        log.info("JWT 配置校验通过：issuer={}，有效期 {} 小时", issuer, expiration / 3_600_000);
    }

    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 签发令牌。
     *
     * @param tokenVersion 用户当前的令牌版本，改密/禁用/登出后版本 +1，旧令牌随即失效
     */
    public String generateToken(Long userId, String username, String role, Integer tokenVersion) {
        Date now = new Date();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(issuer)
                .subject(username)
                .claim("userId", userId)
                // role 只用于前端展示与排障日志；鉴权时以数据库当前角色为准
                .claim("role", role)
                .claim("ver", tokenVersion == null ? 0 : tokenVersion)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expiration))
                .signWith(getSigningKey())
                .compact();
    }

    /**
     * 解析并校验令牌。校验失败抛 {@link JwtException}。
     * <p>
     * JJWT 的 parseSignedClaims 会验签名与 exp（存在时）；这里再补上
     * 「exp 必须存在、iat 不能来自未来、sub 不能超长、ver 必须存在」。
     */
    public Claims parseToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(getSigningKey())
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        Date issuedAt = claims.getIssuedAt();
        Date expirationAt = claims.getExpiration();
        if (expirationAt == null) {
            throw new JwtException("令牌缺少 exp");
        }
        if (issuedAt == null) {
            throw new JwtException("令牌缺少 iat");
        }
        if (issuedAt.getTime() > System.currentTimeMillis() + CLOCK_SKEW_MS) {
            throw new JwtException("令牌签发时间在未来");
        }
        if (expirationAt.getTime() - issuedAt.getTime() > MAX_TTL_MS) {
            throw new JwtException("令牌有效期超过上限");
        }
        String subject = claims.getSubject();
        if (subject == null || subject.isBlank() || subject.length() > MAX_SUBJECT_LENGTH) {
            throw new JwtException("令牌 sub 不合法");
        }
        if (claims.get("userId", Long.class) == null) {
            throw new JwtException("令牌缺少 userId");
        }
        if (claims.get("ver", Integer.class) == null) {
            throw new JwtException("令牌缺少版本号");
        }
        return claims;
    }

    public Long getUserId(Claims claims) {
        return claims.get("userId", Long.class);
    }

    public Integer getTokenVersion(Claims claims) {
        return claims.get("ver", Integer.class);
    }

    public String getUsername(Claims claims) {
        return claims.getSubject();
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
