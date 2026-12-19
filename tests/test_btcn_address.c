#include "btcn_address.h"

#include <assert.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>

int main(void)
{
    uint8_t public_key[BTCN_ML_DSA_65_PUBLIC_KEY_SIZE];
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
    assert(decoded[0] != 0u || decoded[1] != 0u);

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

    (void)puts("BTCN Bech32m address tests passed.");
    return 0;
}
