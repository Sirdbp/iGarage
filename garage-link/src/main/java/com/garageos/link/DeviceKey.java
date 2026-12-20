package com.garageos.link;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;

/**
 * La llave propia de este celular (EC P-256 en el Android Keystore). La privada nunca sale del celular; la pantalla del
 * carro recuerda la pública después de vincular, así solo los celulares que permitiste pueden transmitir.
 */
final class DeviceKey {
    private DeviceKey() { }

    private static final String ALIAS = "garage-link-device";

    private static KeyStore store() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (!ks.containsAlias(ALIAS)) {
            KeyPairGenerator g = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore");
            g.initialize(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(new ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .build());
            g.generateKeyPair();
        }
        return ks;
    }

    /** Llave pública en X.509 (lo que se manda en AUTH). */
    static byte[] publicKey() throws Exception {
        return store().getCertificate(ALIAS).getPublicKey().getEncoded();
    }

    /** Firma «GARAGE-LINK2» + número al azar + nombre del celular. */
    static byte[] sign(byte[] nonce, String device) throws Exception {
        ByteArrayOutputStream m = new ByteArrayOutputStream();
        m.write(Wire.SIGN_PREFIX.getBytes(StandardCharsets.UTF_8));
        m.write(nonce);
        m.write(device.getBytes(StandardCharsets.UTF_8));
        Signature s = Signature.getInstance("SHA256withECDSA");
        s.initSign((PrivateKey) store().getKey(ALIAS, null));
        s.update(m.toByteArray());
        return s.sign();
    }
}
