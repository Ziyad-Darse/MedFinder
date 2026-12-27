package com.medfinder.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.medfinder.exception.ApiException;
import com.medfinder.security.AuthContext;
import com.medfinder.security.TokenService;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class TokenServiceTest {

    private static final byte[] SECRET = TestDatabaseSupport.TEST_SECRET;
    private static final byte[] OTHER_SECRET =
            "fedcba9876543210fedcba9876543210".getBytes(StandardCharsets.UTF_8);

    @Test
    void generatesAndVerifiesValidCustomerAndPharmacyTokens() {
        TokenService service = new TokenService(SECRET, 3600);
        String custToken = service.generateToken(42, "customer");
        assertNotNull(custToken);
        AuthContext custCtx = service.verifyToken(custToken);
        assertEquals(42, custCtx.getUserId());
        assertEquals("CUSTOMER", custCtx.getRole());

        String pharmToken = service.generateToken(77, "pharmacy");
        assertNotNull(pharmToken);
        AuthContext pharmCtx = service.verifyToken(pharmToken);
        assertEquals(77, pharmCtx.getUserId());
        assertEquals("PHARMACY", pharmCtx.getRole());
    }

    @Test
    void rejectsShortSecretAndInvalidTtl() {
        assertThrows(IllegalStateException.class,
                () -> new TokenService("short".getBytes(StandardCharsets.UTF_8), 60));
        assertThrows(IllegalArgumentException.class,
                () -> new TokenService(SECRET, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new TokenService(SECRET, -10));
    }

    @Test
    void rejectsInvalidInputsOnGenerate() {
        TokenService service = new TokenService(SECRET, 60);
        assertThrows(IllegalArgumentException.class, () -> service.generateToken(0, "CUSTOMER"));
        assertThrows(IllegalArgumentException.class, () -> service.generateToken(-1, "CUSTOMER"));
        assertThrows(IllegalArgumentException.class, () -> service.generateToken(1, null));
        assertThrows(IllegalArgumentException.class, () -> service.generateToken(1, "   "));
        assertThrows(IllegalArgumentException.class, () -> service.generateToken(1, "BAD:ROLE"));
    }

    @Test
    void rejectsInvalidSignatureAndTamperedTokens() {
        TokenService service = new TokenService(SECRET, 3600);
        String token = service.generateToken(10, "CUSTOMER");
        String[] parts = token.split("\\.");

        String tamperedSig = parts[0] + "." + parts[1].substring(0, parts[1].length() - 2) + "AA";
        ApiException exSig = assertThrows(ApiException.class, () -> service.verifyToken(tamperedSig));
        assertEquals(401, exSig.getStatusCode());

        String forgedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(("99:PHARMACY:" + Instant.now().getEpochSecond() + ":"
                        + (Instant.now().getEpochSecond() + 3600)).getBytes(StandardCharsets.UTF_8));
        String tamperedPayload = forgedPayload + "." + parts[1];
        ApiException exPayload = assertThrows(ApiException.class, () -> service.verifyToken(tamperedPayload));
        assertEquals(401, exPayload.getStatusCode());
    }

    @Test
    void rejectsTokenSignedWithWrongSecret() {
        TokenService issuer = new TokenService(SECRET, 3600);
        TokenService verifier = new TokenService(OTHER_SECRET, 3600);
        String token = issuer.generateToken(5, "PHARMACY");

        ApiException ex = assertThrows(ApiException.class, () -> verifier.verifyToken(token));
        assertEquals(401, ex.getStatusCode());
    }

    @Test
    void rejectsExpiredToken() throws InterruptedException {
        TokenService shortLived = new TokenService(SECRET, 1);
        String token = shortLived.generateToken(7, "CUSTOMER");
        Thread.sleep(1100);

        ApiException ex = assertThrows(ApiException.class, () -> shortLived.verifyToken(token));
        assertEquals(401, ex.getStatusCode());
    }

    @Test
    void rejectsMalformedAndMissingTokens() {
        TokenService service = new TokenService(SECRET, 3600);
        assertEquals(401, assertThrows(ApiException.class, () -> service.verifyToken(null)).getStatusCode());
        assertEquals(401, assertThrows(ApiException.class, () -> service.verifyToken("   ")).getStatusCode());
        assertEquals(401, assertThrows(ApiException.class, () -> service.verifyToken("nodot")).getStatusCode());
        assertEquals(401, assertThrows(ApiException.class, () -> service.verifyToken("a.b.c")).getStatusCode());
        assertEquals(401, assertThrows(ApiException.class, () -> service.verifyToken("@@@.@@@")).getStatusCode());
    }

    @Test
    void rejectsSignedTokenWithInvalidExpirationOrNonNumericClaims() throws Exception {
        TokenService service = new TokenService(SECRET, 3600);
        long now = Instant.now().getEpochSecond();

        // expiresAt == issuedAt
        String equalExpToken = signRawPayload("10:CUSTOMER:" + now + ":" + now, SECRET);
        assertEquals(401, assertThrows(ApiException.class, () -> service.verifyToken(equalExpToken)).getStatusCode());

        // expiresAt < issuedAt
        String beforeExpToken = signRawPayload("10:CUSTOMER:" + now + ":" + (now - 10), SECRET);
        assertEquals(401, assertThrows(ApiException.class, () -> service.verifyToken(beforeExpToken)).getStatusCode());

        // malformed timestamp claims
        String badTimestampToken = signRawPayload("10:CUSTOMER:not_a_ts:" + (now + 60), SECRET);
        assertEquals(401, assertThrows(ApiException.class, () -> service.verifyToken(badTimestampToken)).getStatusCode());

        // non-positive timestamp claims
        String negativeTsToken = signRawPayload("10:CUSTOMER:-5:" + (now + 60), SECRET);
        assertEquals(401, assertThrows(ApiException.class, () -> service.verifyToken(negativeTsToken)).getStatusCode());

        // non-numeric userId
        String badIdToken = signRawPayload("abc:CUSTOMER:" + now + ":" + (now + 60), SECRET);
        assertEquals(401, assertThrows(ApiException.class, () -> service.verifyToken(badIdToken)).getStatusCode());

        // wrong claim count
        String badClaimCount = signRawPayload("10:CUSTOMER:" + now, SECRET);
        assertEquals(401, assertThrows(ApiException.class, () -> service.verifyToken(badClaimCount)).getStatusCode());
    }

    @Test
    void rejectsUnsupportedAndBlankRoles() throws Exception {
        TokenService service = new TokenService(SECRET, 3600);
        long now = Instant.now().getEpochSecond();

        String adminToken = signRawPayload("10:ADMIN:" + now + ":" + (now + 60), SECRET);
        assertEquals(401, assertThrows(ApiException.class, () -> service.verifyToken(adminToken)).getStatusCode());

        String arbitraryRoleToken = signRawPayload("10:SUPERUSER:" + now + ":" + (now + 60), SECRET);
        assertEquals(401, assertThrows(ApiException.class, () -> service.verifyToken(arbitraryRoleToken)).getStatusCode());

        String blankRoleToken = signRawPayload("10:   :" + now + ":" + (now + 60), SECRET);
        assertEquals(401, assertThrows(ApiException.class, () -> service.verifyToken(blankRoleToken)).getStatusCode());
    }

    @Test
    void validatesIssuedAtClockSkewAndRejectsFutureIssuedTokens() throws Exception {
        TokenService service = new TokenService(SECRET, 3600);
        long now = Instant.now().getEpochSecond();

        // Within permitted 30-second clock-skew tolerance (+15s) -> accepted
        String skewOkToken = signRawPayload("10:CUSTOMER:" + (now + 15) + ":" + (now + 3615), SECRET);
        AuthContext ctx = service.verifyToken(skewOkToken);
        assertEquals(10, ctx.getUserId());
        assertEquals("CUSTOMER", ctx.getRole());

        // Beyond permitted 30-second clock-skew tolerance (+60s) -> rejected 401
        String futureToken = signRawPayload("10:CUSTOMER:" + (now + 60) + ":" + (now + 3660), SECRET);
        assertEquals(401, assertThrows(ApiException.class, () -> service.verifyToken(futureToken)).getStatusCode());
    }

    private String signRawPayload(String payload, byte[] secret)
            throws NoSuchAlgorithmException, InvalidKeyException {
        String encodedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret, "HmacSHA256"));
        String encodedSig = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(mac.doFinal(encodedPayload.getBytes(StandardCharsets.US_ASCII)));
        return encodedPayload + "." + encodedSig;
    }
}
