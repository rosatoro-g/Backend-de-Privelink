
package privelink.backend.config;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import java.util.Base64;

import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;



@Configuration
public class JwtConfig {

    @Value("${JWT_KEYSTORE_PATH:}")
    private String keystorePath;

    @Value("${JWT_KEYSTORE_BASE64:}")
    private String keystoreBase64;

    @Value("${JWT_KEYSTORE_PASSWORD}")
    private String keystorePassword;

    @Value("${JWT_KEY_ALIAS}")
    private String keyAlias;

    @Bean
    public RSAKey rsaKey() throws Exception {

        KeyStore keyStore =
                KeyStore.getInstance("PKCS12");

        char[] password = keystorePassword.toCharArray();
        byte[] keystoreBytes = null;

        try {
            if (keystorePath.isBlank() && keystoreBase64.isBlank()) {
                throw new IllegalStateException(
                        "Configura JWT_KEYSTORE_PATH o JWT_KEYSTORE_BASE64"
                );
            }
            if (keystorePath.isBlank()) {
                keystoreBytes = Base64.getDecoder().decode(keystoreBase64.trim());
            }
            try (InputStream input = keystoreBytes == null
                    ? Files.newInputStream(Path.of(keystorePath))
                    : new ByteArrayInputStream(keystoreBytes)) {

                keyStore.load(input, password);
            }

            PrivateKey privateKey = (PrivateKey)
                    keyStore.getKey(keyAlias, password);

            Certificate certificate =
                    keyStore.getCertificate(keyAlias);

            if (privateKey == null || certificate == null) {
                throw new IllegalStateException(
                        "No se encontraron las claves JWT"
                );
            }

            RSAPublicKey publicKey = (RSAPublicKey)
                    certificate.getPublicKey();

            return new RSAKey.Builder(publicKey)
                    .privateKey(privateKey)
                    .keyID(keyAlias)
                    .build();

        } finally {
            Arrays.fill(password, '\0');
            if (keystoreBytes != null) {
                Arrays.fill(keystoreBytes, (byte) 0);
            }
        }
    }

    @Bean
    public JwtEncoder jwtEncoder(RSAKey rsaKey) {

        JWKSet jwkSet = new JWKSet(rsaKey);

        return new NimbusJwtEncoder(
                new ImmutableJWKSet<>(jwkSet)
        );
    }
    @Bean
    public JwtDecoder jwtDecoder(RSAKey rsaKey) throws JOSEException {

        RSAPublicKey publicKey = rsaKey.toRSAPublicKey();

        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withPublicKey(publicKey)
                .signatureAlgorithm(SignatureAlgorithm.RS256)
                .build();

        OAuth2TokenValidator<Jwt> issuerValidator =
                JwtValidators.createDefaultWithIssuer(
                        "https://auth.privelink.cl"
                );

        OAuth2TokenValidator<Jwt> audienceValidator = jwt -> {
            if (jwt.getAudience().contains("privelink-api")) {
                return OAuth2TokenValidatorResult.success();
            }

            return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error(
                            "invalid_token",
                            "Audiencia JWT no permitida",
                            null
                    )
            );
        };

        decoder.setJwtValidator(
                new DelegatingOAuth2TokenValidator<>(
                        issuerValidator,
                        audienceValidator
                )
        );

        return decoder;
    }
}
