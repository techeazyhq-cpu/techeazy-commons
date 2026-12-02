/*
 * Copyright 2026 Vasantha Kumar
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * @author Vasantha Kumar <vasantha.kumar@hotmail.com>
 */

package com.techeazyhq.kit.resourceserver;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.BearerTokenAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtReactiveAuthenticationManager;
import reactor.test.StepVerifier;

/** A service that requires a second factor accepts a token only if the sign-in behind it used one ({@code amr} names {@code otp}). */
class AuthenticationMethodValidatorTest {

    private static final String ISSUER = "https://idp.example/realms/staff";
    private static final String AUDIENCE = "acme-orders-svc";
    private static final RSAKey KEY = generate();

    private final ReactiveJwtDecoder decoder;

    AuthenticationMethodValidatorTest() throws Exception {
        decoder = TokenValidation.decoder(KEY.toRSAPublicKey(), ISSUER, AUDIENCE, Set.of("otp"));
    }

    private static RSAKey generate() {
        try {
            return new RSAKeyGenerator(2048).keyID("k1").generate();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String token(Object amr, String audience) throws Exception {
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder().subject("u1").issuer(ISSUER).audience(audience)
                .expirationTime(Date.from(Instant.now().plusSeconds(600)));
        if (amr != null) {
            claims.claim("amr", amr);
        }
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("k1").build(), claims.build());
        jwt.sign(new RSASSASigner(KEY));
        return jwt.serialize();
    }

    /** What Spring Security raises for the token, as a service's entry point sees it. */
    private Throwable refusal(String token) {
        return new JwtReactiveAuthenticationManager(decoder).authenticate(new BearerTokenAuthenticationToken(token))
                .<Throwable>map(accepted -> null).onErrorResume(e -> reactor.core.publisher.Mono.just(e)).block();
    }

    @Test
    void aSignInWithAPasswordAndAOneTimeCodeIsAccepted() throws Exception {
        StepVerifier.create(decoder.decode(token(List.of("pwd", "otp"), AUDIENCE))).expectNextCount(1).verifyComplete();
    }

    @Test
    void aPasswordAloneOrNoAmrIsRefused() throws Exception {
        for (Object amr : new Object[] {List.of("pwd"), "pwd", List.of(), null}) {
            StepVerifier.create(decoder.decode(token(amr, AUDIENCE))).expectError(JwtException.class).verify();
        }
    }

    @Test
    void aSingleMethodGivenAsAStringCounts() throws Exception {
        StepVerifier.create(decoder.decode(token("otp", AUDIENCE))).expectNextCount(1).verifyComplete();
    }

    @Test
    void theRefusalIsRecognisedAsInsufficientAuthenticationThroughSpringSecurity() throws Exception {
        assertTrue(AuthenticationMethodValidator.isInsufficient(refusal(token(List.of("pwd"), AUDIENCE))));
    }

    @Test
    void aTokenThatIsAlsoBadForAnotherReasonIsNotCalledInsufficient() throws Exception {
        // a password-only token for another service: invalid_token, never a prompt to sign in again
        assertFalse(AuthenticationMethodValidator.isInsufficient(refusal(token(List.of("pwd"), "other-svc"))));
        assertFalse(AuthenticationMethodValidator.isInsufficient(refusal("not.a.token")));
        assertFalse(AuthenticationMethodValidator.isInsufficient(new IllegalStateException("unrelated")));
        assertFalse(AuthenticationMethodValidator.isInsufficient(null));
    }

    @Test
    void withoutRequiredMethodsTheTokenIsAcceptedAsBefore() throws Exception {
        ReactiveJwtDecoder plain = TokenValidation.decoder(KEY.toRSAPublicKey(), ISSUER, AUDIENCE);
        StepVerifier.create(plain.decode(token(List.of("pwd"), AUDIENCE))).expectNextCount(1).verifyComplete();
        StepVerifier.create(plain.decode(token(null, AUDIENCE))).expectNextCount(1).verifyComplete();
    }

    @Test
    void aRequirementMustNameAMethod() {
        assertThrows(IllegalArgumentException.class, () -> new AuthenticationMethodValidator(Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new AuthenticationMethodValidator(Set.of(" ")));
        assertThrows(NullPointerException.class, () -> new AuthenticationMethodValidator(null));
    }
}
