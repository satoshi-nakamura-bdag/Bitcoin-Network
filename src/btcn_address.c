#include "btcn_address.h"

#include <ctype.h>
#include <string.h>
#include <openssl/evp.h>
#include <openssl/crypto.h>

static const char BECH32_CHARSET[] = "qpzry9x8gf2tvdw0s3jn54khce6mua7l";
static const uint32_t BECH32M_CONST = 0x2bc830a3u;

static uint32_t polymod_step(uint32_t chk, uint8_t value)
{
    static const uint32_t generators[5] = {
        0x3b6a57b2u, 0x26508e6du, 0x1ea119fau,
        0x3d4233ddu, 0x2a1462b3u
    };
    uint32_t top = chk >> 25u;
    size_t i;
    chk = ((chk & 0x1ffffffu) << 5u) ^ value;
    for (i = 0u; i < 5u; ++i)
        if (((top >> i) & 1u) != 0u) chk ^= generators[i];
    return chk;
}

static uint32_t hrp_polymod(uint32_t chk, const char *hrp)
{
    size_t i, length = strlen(hrp);
    for (i = 0u; i < length; ++i)
        chk = polymod_step(chk, (uint8_t)((unsigned char)hrp[i] >> 5u));
    chk = polymod_step(chk, 0u);
    for (i = 0u; i < length; ++i)
        chk = polymod_step(chk, (uint8_t)((unsigned char)hrp[i] & 31u));
    return chk;
}

static bool convert_bits(
    const uint8_t *input, size_t input_size, unsigned int from_bits,
    unsigned int to_bits, bool pad, uint8_t *output, size_t output_capacity,
    size_t *output_size)
{
    uint32_t accumulator = 0u;
    unsigned int bits = 0u;
    size_t i, used = 0u;
    const uint32_t max_value = ((uint32_t)1u << to_bits) - 1u;
    const uint32_t max_accumulator = ((uint32_t)1u << (from_bits + to_bits - 1u)) - 1u;

    if (output_size != NULL) *output_size = 0u;
    if ((input == NULL && input_size != 0u) || output == NULL ||
        output_size == NULL || from_bits == 0u || from_bits > 8u ||
        to_bits == 0u || to_bits > 8u) return false;

    for (i = 0u; i < input_size; ++i) {
        if (((uint32_t)input[i] >> from_bits) != 0u) return false;
        accumulator = ((accumulator << from_bits) | input[i]) & max_accumulator;
        bits += from_bits;
        while (bits >= to_bits) {
            bits -= to_bits;
            if (used >= output_capacity) return false;
            output[used++] = (uint8_t)((accumulator >> bits) & max_value);
        }
    }

    if (pad) {
        if (bits != 0u) {
            if (used >= output_capacity) return false;
            output[used++] = (uint8_t)((accumulator << (to_bits - bits)) & max_value);
        }
    } else if (bits >= from_bits ||
               ((accumulator << (to_bits - bits)) & max_value) != 0u) {
        return false;
    }

    *output_size = used;
    return true;
}

static bool derive_program(
    const uint8_t *public_key, size_t public_key_size,
    uint8_t program[BTCN_ADDRESS_PROGRAM_SIZE])
{
    static const uint8_t domain[] = "BTCN-ML-DSA-65-ADDRESS-V1";
    EVP_MD_CTX *context = NULL;
    unsigned int digest_size = 0u;
    bool ok = false;

    if (public_key == NULL || public_key_size != BTCN_ML_DSA_65_PUBLIC_KEY_SIZE ||
        program == NULL) return false;
    context = EVP_MD_CTX_new();
    if (context != NULL &&
        EVP_DigestInit_ex(context, EVP_sha256(), NULL) == 1 &&
        EVP_DigestUpdate(context, domain, sizeof(domain) - 1u) == 1 &&
        EVP_DigestUpdate(context, public_key, public_key_size) == 1 &&
        EVP_DigestFinal_ex(context, program, &digest_size) == 1 &&
        digest_size == BTCN_ADDRESS_PROGRAM_SIZE) ok = true;
    EVP_MD_CTX_free(context);
    return ok;
}

bool btcn_address_from_ml_dsa_public_key(
    const uint8_t *public_key, size_t public_key_size,
    char *output, size_t output_capacity)
{
    uint8_t program[BTCN_ADDRESS_PROGRAM_SIZE];
    uint8_t converted[64], data[1u + 64u], checksum[6];
    uint32_t chk;
    size_t converted_size = 0u, data_size, i, position = 0u;
    bool ok = false;

    if (output != NULL && output_capacity != 0u) output[0] = '\0';
    if (output == NULL || output_capacity < BTCN_ADDRESS_MAX_LENGTH ||
        !derive_program(public_key, public_key_size, program)) return false;
    if (!convert_bits(program, sizeof(program), 8u, 5u, true,
                      converted, sizeof(converted), &converted_size)) goto done;

    data[0] = 1u;
    memcpy(data + 1u, converted, converted_size);
    data_size = 1u + converted_size;
    chk = hrp_polymod(1u, BTCN_ADDRESS_HRP);
    for (i = 0u; i < data_size; ++i) chk = polymod_step(chk, data[i]);
    for (i = 0u; i < 6u; ++i) chk = polymod_step(chk, 0u);
    chk ^= BECH32M_CONST;
    for (i = 0u; i < 6u; ++i)
        checksum[i] = (uint8_t)((chk >> (5u * (5u - (unsigned int)i))) & 31u);

    for (i = 0u; i < strlen(BTCN_ADDRESS_HRP); ++i)
        output[position++] = BTCN_ADDRESS_HRP[i];
    output[position++] = '1';
    for (i = 0u; i < data_size; ++i)
        output[position++] = BECH32_CHARSET[data[i]];
    for (i = 0u; i < 6u; ++i)
        output[position++] = BECH32_CHARSET[checksum[i]];
    output[position] = '\0';
    ok = position < output_capacity;

done:
    OPENSSL_cleanse(program, sizeof(program));
    OPENSSL_cleanse(converted, sizeof(converted));
    OPENSSL_cleanse(data, sizeof(data));
    OPENSSL_cleanse(checksum, sizeof(checksum));
    if (!ok && output_capacity != 0u) output[0] = '\0';
    return ok;
}

bool btcn_address_decode(
    const char *address, uint8_t program[BTCN_ADDRESS_PROGRAM_SIZE])
{
    uint8_t values[90], decoded[64];
    char normalized[91];
    size_t length, separator = SIZE_MAX, value_count = 0u, decoded_size = 0u;
    size_t i, lower = 0u, upper = 0u;
    uint32_t chk;
    bool ok = false;

    if (program != NULL) memset(program, 0, BTCN_ADDRESS_PROGRAM_SIZE);
    if (address == NULL || program == NULL) return false;
    length = strlen(address);
    if (length < 8u || length > 90u) return false;

    for (i = 0u; i < length; ++i) {
        unsigned char c = (unsigned char)address[i];
        if (c < 33u || c > 126u) return false;
        if (islower(c)) ++lower;
        if (isupper(c)) ++upper;
    }
    if (lower != 0u && upper != 0u) return false;
    for (i = 0u; i < length; ++i)
        normalized[i] = (char)tolower((unsigned char)address[i]);
    normalized[length] = '\0';

    for (i = 0u; i < length; ++i)
        if (normalized[i] == '1') separator = i;
    if (separator != 4u || memcmp(normalized, BTCN_ADDRESS_HRP, 4u) != 0 ||
        length - separator < 7u) return false;

    for (i = separator + 1u; i < length; ++i) {
        const char *found = strchr(BECH32_CHARSET, normalized[i]);
        if (found == NULL) return false;
        values[value_count++] = (uint8_t)(found - BECH32_CHARSET);
    }

    chk = hrp_polymod(1u, BTCN_ADDRESS_HRP);
    for (i = 0u; i < value_count; ++i) chk = polymod_step(chk, values[i]);
    if (chk != BECH32M_CONST || value_count < 7u || values[0] != 1u)
        return false;

    if (!convert_bits(values + 1u, value_count - 7u, 5u, 8u, false,
                      decoded, sizeof(decoded), &decoded_size) ||
        decoded_size != BTCN_ADDRESS_PROGRAM_SIZE) return false;
    memcpy(program, decoded, BTCN_ADDRESS_PROGRAM_SIZE);
    ok = true;

    OPENSSL_cleanse(values, sizeof(values));
    OPENSSL_cleanse(decoded, sizeof(decoded));
    OPENSSL_cleanse(normalized, sizeof(normalized));
    return ok;
}
