#include "btcF_post_quantum.h"
#include "btcF_crypto.h"

#include <assert.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <openssl/crypto.h>

int main(void)
{
    static const uint8_t message[] = "BTCN ML-DSA-65 self-test";
    static const uint8_t altered[] = "BTCN ML-DSA-65 altered";
    uint8_t private_key[BTCF_PQ_PRIVATE_KEY_DER_MAX];
    uint8_t public_key[BTCF_PQ_PUBLIC_KEY_DER_MAX];
    uint8_t signature[BTCF_PQ_SIGNATURE_MAX];
    size_t private_size = 0u, public_size = 0u, signature_size = 0u;

    if (!btcF_pq_ml_dsa_65_available()) {
        (void)fputs("ML-DSA-65 provider is required but unavailable.\n", stderr);
        return 1;
    }

    assert(btcF_pq_ml_dsa_65_generate(
        private_key, sizeof(private_key), &private_size,
        public_key, sizeof(public_key), &public_size));
    assert(private_size > 0u && public_size > 0u);
    assert(btcF_pq_ml_dsa_65_sign(
        private_key, private_size, message, sizeof(message) - 1u,
        signature, sizeof(signature), &signature_size));
    assert(signature_size > 0u);
    assert(btcF_pq_ml_dsa_65_verify(
        public_key, public_size, message, sizeof(message) - 1u,
        signature, signature_size));
    assert(!btcF_pq_ml_dsa_65_verify(
        public_key, public_size, altered, sizeof(altered) - 1u,
        signature, signature_size));
    (void)puts("ML-DSA-65 keygen/sign/verify tests passed.");

    if (btcF_pq_ml_kem_768_available()) {
        uint8_t kem_private[BTCF_PQ_PRIVATE_KEY_DER_MAX];
        uint8_t kem_public[BTCF_PQ_PUBLIC_KEY_DER_MAX];
        uint8_t ciphertext[BTCF_PQ_KEM_CIPHERTEXT_MAX];
        uint8_t sender_secret[BTCF_PQ_SHARED_SECRET_SIZE];
        uint8_t receiver_secret[BTCF_PQ_SHARED_SECRET_SIZE];
        size_t kem_private_size = 0u, kem_public_size = 0u;
        size_t ciphertext_size = 0u;

        assert(btcF_pq_ml_kem_768_generate(
            kem_private, sizeof(kem_private), &kem_private_size,
            kem_public, sizeof(kem_public), &kem_public_size));
        assert(kem_private_size > 0u && kem_public_size > 0u);
        assert(btcF_pq_ml_kem_768_encapsulate(
            kem_public, kem_public_size, ciphertext, sizeof(ciphertext),
            &ciphertext_size, sender_secret));
        assert(ciphertext_size > 0u);
        assert(btcF_pq_ml_kem_768_decapsulate(
            kem_private, kem_private_size, ciphertext, ciphertext_size,
            receiver_secret));
        assert(memcmp(sender_secret, receiver_secret,
                      BTCF_PQ_SHARED_SECRET_SIZE) == 0);

        {
            uint8_t ed_seed[BTCF_CRYPTO_SEED_SIZE] = {0};
            uint8_t ed_public[BTCF_CRYPTO_PUBLIC_KEY_SIZE];
            uint8_t hybrid[BTCF_PQ_HYBRID_SIGNATURE_MAX];
            size_t hybrid_size = 0u;
            assert(btcF_ed25519_public_key(ed_seed, ed_public));
            assert(btcF_hybrid_signature_sign(
                ed_seed, private_key, private_size,
                message, sizeof(message) - 1u,
                hybrid, sizeof(hybrid), &hybrid_size));
            assert(hybrid_size > BTCF_PQ_HYBRID_HEADER_SIZE);
            assert(btcF_hybrid_signature_verify(
                ed_public, public_key, public_size,
                message, sizeof(message) - 1u, hybrid, hybrid_size));
            assert(!btcF_hybrid_signature_verify(
                ed_public, public_key, public_size,
                altered, sizeof(altered) - 1u, hybrid, hybrid_size));
            hybrid[10] = 0u;
            assert(!btcF_hybrid_signature_verify(
                ed_public, public_key, public_size,
                message, sizeof(message) - 1u, hybrid, hybrid_size));
            OPENSSL_cleanse(hybrid, sizeof(hybrid));
            OPENSSL_cleanse(ed_seed, sizeof(ed_seed));
            (void)puts("Strict hybrid signature tests passed.");
        }

        OPENSSL_cleanse(kem_private, sizeof(kem_private));
        OPENSSL_cleanse(sender_secret, sizeof(sender_secret));
        OPENSSL_cleanse(receiver_secret, sizeof(receiver_secret));
        (void)puts("ML-KEM-768 encapsulation/decapsulation tests passed.");
    } else {
        (void)puts("ML-KEM-768 provider unavailable; capability probe passed.");
    }

    OPENSSL_cleanse(private_key, sizeof(private_key));
    OPENSSL_cleanse(signature, sizeof(signature));
    return 0;
}
