package com.shiv.chat_bakend.security;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import javax.crypto.SecretKey;
import java.time.Duration;
import java.util.Date;
import java.util.function.Function;

@Service
public class JwtService {
    @Value("${jwt.secret-key}")
    private String secret;

    @Value("${jwt.expiration-time}")
    private Duration expirationTime;

    public static final String PURPOSE_ACCESS = "ACCESS";
    public static final String PURPOSE_TOTP_ENROLLMENT = "TOTP_ENROLLMENT";

    private SecretKey getSigningKey(){
        byte[] bytes= Decoders.BASE64.decode(secret);
        return Keys.hmacShaKeyFor(bytes);
    }
    public String generateToken(CustomUserDetails userDetails){
        return Jwts.builder()
                .subject(userDetails.getUsername())
                .claim("nickname",userDetails.getNickName())
                .claim("purpose", PURPOSE_ACCESS)
                .claim("tv", userDetails.getTokenVersion())
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis()+expirationTime.toMillis()))
                .signWith(getSigningKey())
                .compact();
    }
    public String generateEnrollmentToken(String userId, int ttlMinutes) {
        long ttlMs = Math.max(1L, ttlMinutes) * 60_000L;
        return Jwts.builder()
                .subject(userId)
                .claim("purpose", PURPOSE_TOTP_ENROLLMENT)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + ttlMs))
                .signWith(getSigningKey())
                .compact();
    }
    private Claims extractAllClaims(String token){
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
    private <T> T extractClaim(String token , Function<Claims,T> resolver){
        Claims claims=extractAllClaims(token);
        return resolver.apply(claims);
    }
    public String extractUserName(String token){
        return extractClaim(token,Claims::getSubject);
    }
    public Date extractExpiration(String token){
        return extractClaim(token,Claims::getExpiration);
    }
    public Date extractIssuedAt(String token){
        return extractClaim(token,Claims::getIssuedAt);
    }
    public boolean isExpired(String token) {
        return extractExpiration(token).before(new Date());
    }
    public String extractNickName(String token){
        return extractClaim(token,claims -> claims.get("nickname",String.class));
    }
    public String extractPurpose(String token) {
        return extractClaim(token, claims -> claims.get("purpose", String.class));
    }
    public long extractTokenVersion(String token) {
        Number version = extractClaim(token, claims -> claims.get("tv", Number.class));
        return version == null ? 0L : version.longValue();
    }
    public String validateEnrollmentTokenAndGetUserId(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Enrollment token is required.");
        }
        Claims claims = extractAllClaims(token);
        String purpose = claims.get("purpose", String.class);
        Date expiration = claims.getExpiration();
        if (!PURPOSE_TOTP_ENROLLMENT.equals(purpose) || expiration == null || expiration.before(new Date())) {
            throw new IllegalArgumentException("Invalid or expired enrollment token.");
        }
        String subject = claims.getSubject();
        if (subject == null || subject.isBlank()) {
            throw new IllegalArgumentException("Invalid enrollment token.");
        }
        return subject;
    }
    public boolean validateToken(String token,CustomUserDetails customUserDetails){
        Claims claims = extractAllClaims(token);
        String username = claims.getSubject();
        Date expiration = claims.getExpiration();
        if (username == null || expiration == null || expiration.before(new Date())) {
            return false;
        }
        String purpose = claims.get("purpose", String.class);
        // Allow legacy tokens issued before `purpose` existed, but strictly reject non-ACCESS tokens (e.g., enrollment tokens)
        if (purpose != null && !PURPOSE_ACCESS.equals(purpose)) {
            return false;
        }
        Number tokenVersionClaim = claims.get("tv", Number.class);
        long tokenVersion = tokenVersionClaim == null ? 0L : tokenVersionClaim.longValue();
        if (tokenVersion != customUserDetails.getTokenVersion()) {
            return false;
        }
        return username.equals(customUserDetails.getUsername());
    }
}
