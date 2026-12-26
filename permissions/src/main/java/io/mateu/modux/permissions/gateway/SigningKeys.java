package io.mateu.modux.permissions.gateway;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.security.interfaces.RSAPrivateKey;
import java.util.*;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * The gateway's signing key, and the public keys services must still accept. To rotate: publish the
 * new key as an additional one, wait until the services have read it, sign with it and keep the old
 * public key published until its last token has expired.
 */
public final class SigningKeys {
    private final RSAKey signing;
    private final JWKSet published;

    public SigningKeys(RSAKey signing, List<RSAKey> alsoPublished) {
        if (!signing.isPrivate() || signing.size() < 2048) throw new IllegalArgumentException("The signing key must be a private RSA key of at least 2048 bits");
        this.signing = named(signing);
        var all = new LinkedHashMap<String, JWK>();
        all.put(this.signing.getKeyID(), this.signing.toPublicJWK());
        alsoPublished.forEach(key -> all.putIfAbsent(named(key).getKeyID(), named(key).toPublicJWK()));
        this.published = new JWKSet(List.copyOf(all.values()));
    }

    /** From PEM texts: a private key, and any public (or private) keys to publish with it. */
    public static SigningKeys ofPem(String signing, List<String> alsoPublished) {
        return new SigningKeys(pem(signing), alsoPublished.stream().map(SigningKeys::pem).toList());
    }

    /** A key that lives as long as the process: for a developer's machine. */
    public static SigningKeys ephemeral() {
        try {
            return new SigningKeys(new com.nimbusds.jose.jwk.gen.RSAKeyGenerator(2048).generate(), List.of());
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static RSAKey pem(String text) {
        try {
            if (text.contains("BEGIN PRIVATE KEY")) {
                var der = Base64.getMimeDecoder().decode(text.replaceAll("-----[A-Z ]+-----", ""));
                var key = (java.security.interfaces.RSAPrivateCrtKey) java.security.KeyFactory.getInstance("RSA")
                    .generatePrivate(new java.security.spec.PKCS8EncodedKeySpec(der));
                var open = (java.security.interfaces.RSAPublicKey) java.security.KeyFactory.getInstance("RSA")
                    .generatePublic(new java.security.spec.RSAPublicKeySpec(key.getModulus(), key.getPublicExponent()));
                return new RSAKey.Builder(open).privateKey((RSAPrivateKey) key).build();
            }
            return JWK.parseFromPEMEncodedObjects(text).toRSAKey();
        } catch (Exception e) {
            // never the text: it may be the private key
            throw new IllegalArgumentException("Not an RSA key in PEM (PKCS#8 private, or public)");
        }
    }

    private static RSAKey named(RSAKey key) {
        try {
            return new RSAKey.Builder(key).keyID(key.computeThumbprint().toString()).keyUse(KeyUse.SIGNATURE)
                .algorithm(com.nimbusds.jose.JWSAlgorithm.RS256).build();
        } catch (JOSEException e) {
            throw new IllegalArgumentException(e);
        }
    }

    JwtEncoder encoder() { return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(signing))); }

    /** The public half: what {@code jwk-set-uri} answers. */
    public Map<String, Object> jwks() { return published.toJSONObject(true); }
}
