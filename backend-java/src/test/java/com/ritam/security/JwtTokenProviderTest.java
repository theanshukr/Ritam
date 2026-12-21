package com.ritam.security;

import com.ritam.config.RitamProperties;
import com.ritam.user.entity.Role;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenProviderTest {

    @Test
    void generatesAndValidatesJwtToken() {
        RitamProperties props = new RitamProperties();
        props.getSecurity().setJwtSecret("test-secret-key-with-at-least-32-characters-for-hs256");
        props.getSecurity().setAccessTokenExpirationMinutes(30);

        JwtTokenProvider provider = new JwtTokenProvider(props);
        provider.init();

        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        String token = provider.generateAccessToken(userId, "officer@ritam.org", Role.FIELD_OFFICER, orgId);

        assertThat(provider.getUserId(token)).isEqualTo(userId);
        assertThat(provider.parseAndValidate(token).get("role", String.class)).isEqualTo("FIELD_OFFICER");
        assertThat(provider.parseAndValidate(token).get("org_id", String.class)).isEqualTo(orgId.toString());
    }

    @Test
    void rejectsTamperedToken() {
        RitamProperties props = new RitamProperties();
        props.getSecurity().setJwtSecret("test-secret-key-with-at-least-32-characters-for-hs256");

        JwtTokenProvider provider = new JwtTokenProvider(props);
        provider.init();

        String token = provider.generateAccessToken(UUID.randomUUID(), "a@b.com", Role.DEVELOPER, UUID.randomUUID());
        assertThatThrownBy(() -> provider.parseAndValidate(token + "tampered"))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void failsStartupWhenSecretMissingInProdMode() {
        RitamProperties props = new RitamProperties();
        props.getSecurity().setAllowInsecureDevSecret(false);
        props.getSecurity().setJwtSecret("");

        JwtTokenProvider provider = new JwtTokenProvider(props);
        assertThatThrownBy(provider::init).isInstanceOf(IllegalStateException.class);
    }
}
