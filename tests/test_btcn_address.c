#include "btcn_address.h"

#include <assert.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>

int main(void)
{
    uint8_t public_key[BTCN_ML_DSA_65_PUBLIC_KEY_SIZE];
    static const uint8_t expected[BTCN_ADDRESS_PROGRAM_SIZE] = {
        0x4a,0x9f,0xf3,0xed,0x77,0x68,0xa2,0xe1,
        0xc0,0x1e,0xe7,0xd9,0xb2,0xb5,0x04,0xe9,
        0xe6,0xe3,0xdf,0x10,0x26,0xa6,0xb8,0x34,
        0xe2,0x3e,0xcb,0xef,0x0d,0x98,0x37,0x87
    };
    uint8_t decoded[BTCN_ADDRESS_PROGRAM_SIZE];
    char address[BTCN_ADDRESS_MAX_LENGTH];
    size_t i;

    for (i = 0u; i < sizeof(public_key); ++i)
        public_key[i] = (uint8_t)((i * 29u + 7u) & 0xffu);

    assert(btcn_address_from_ml_dsa_public_key(
        public_key, sizeof(public_key), address, sizeof(address)));
    assert(strncmp(address, "btcn1", 5u) == 0);
    assert(strlen(address) == 64u);
    assert(btcn_address_decode(address, decoded));
    assert(memcmp(decoded, expected, sizeof(expected)) == 0);

    {
        char altered[BTCN_ADDRESS_MAX_LENGTH];
        (void)strcpy(altered, address);
        altered[strlen(altered) - 1u] =
            altered[strlen(altered) - 1u] == 'q' ? 'p' : 'q';
        assert(!btcn_address_decode(altered, decoded));
    }

    assert(!btcn_address_from_ml_dsa_public_key(
        public_key, sizeof(public_key) - 1u, address, sizeof(address)));
    assert(!btcn_address_decode("wrong1qqqqqq", decoded));
    {
        char maximum_length_input[91];
        (void)memset(maximum_length_input, 'q', 90u);
        maximum_length_input[90] = '\0';
        assert(!btcn_address_decode(maximum_length_input, decoded));
    }

    (void)puts("BTCN Bech32m address tests passed.");
    return 0;
}
