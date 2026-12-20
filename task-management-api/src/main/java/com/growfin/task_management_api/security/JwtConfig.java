package com.growfin.task_management_api.security;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.io.IOException;
import java.io.InputStream;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;

// The RSA key pair behind every token: the private key signs at login, the public key checks each request.
// The keys are PEM files outside the repository (see jwt.* in application.properties).
@Configuration
public class JwtConfig {
    @Bean
    public JwtEncoder jwtEncoder(@Value("${jwt.public-key}") Resource publicKey,
                                 @Value("${jwt.private-key}") Resource privateKey) throws IOException {
        RSAKey keyPair = new RSAKey.Builder(readPublicKey(publicKey)).privateKey(readPrivateKey(privateKey)).build();
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(keyPair)));
    }

    @Bean
    public JwtDecoder jwtDecoder(@Value("${jwt.public-key}") Resource publicKey,
                                 @Value("${jwt.issuer}") String issuer) throws IOException {
        // Checked locally, with no network call: the RS256 signature, the expiry time and the issuer.
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(readPublicKey(publicKey)).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));
        return decoder;
    }

    private static RSAPublicKey readPublicKey(Resource pemFile) throws IOException {
        try (InputStream in = pemFile.getInputStream()) {
            return RsaKeyConverters.x509().convert(in);
        }
    }

    private static RSAPrivateKey readPrivateKey(Resource pemFile) throws IOException {
        try (InputStream in = pemFile.getInputStream()) {
            return RsaKeyConverters.pkcs8().convert(in);
        }
    }
}
