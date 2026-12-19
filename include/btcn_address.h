#ifndef BTCN_ADDRESS_H
#define BTCN_ADDRESS_H

#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

#define BTCN_ADDRESS_HRP "btcn"
#define BTCN_ADDRESS_PROGRAM_SIZE 32u
#define BTCN_ML_DSA_65_PUBLIC_KEY_SIZE 1952u
#define BTCN_ADDRESS_MAX_LENGTH 80u

/* Version-1 Bech32m address derived from a raw ML-DSA-65 public key. */
bool btcn_address_from_ml_dsa_public_key(
    const uint8_t *public_key,
    size_t public_key_size,
    char *output,
    size_t output_capacity);

/* Decode a canonical BTCN v1 Bech32m address into its 32-byte program. */
bool btcn_address_decode(
    const char *address,
    uint8_t program[BTCN_ADDRESS_PROGRAM_SIZE]);

#ifdef __cplusplus
}
#endif

#endif
