# BTCN Address V1

## Encoding

- Human-readable prefix: `btcn`.
- Separator: Bech32 separator `1`, so every address begins with `btcn1`.
- Checksum: Bech32m (BIP-350 constant `0x2bc830a3`).
- Witness/version field: version 1.
- Address program: 32 bytes.

## Public-key derivation

The address program is:

`SHA256("BTCN-ML-DSA-65-ADDRESS-V1" || raw_ML-DSA-65_public_key)`

The raw ML-DSA-65 public key must be exactly 1,952 bytes. The resulting 32-byte program is encoded using 8-to-5 bit conversion with padding, followed by a six-symbol Bech32m checksum.

## Validation

Decoders must reject:
- a different human-readable prefix;
- mixed-case strings;
- invalid characters or separator positions;
- a checksum other than Bech32m;
- a witness version other than 1;
- a decoded program that is not exactly 32 bytes.

The encoding is versioned. Any change to the public-key hash domain, key size, program size, or checksum scheme requires a new address version and compatibility tests.

## Status

This is the BTCN address-format implementation target for ML-DSA-65 wallet identities. It does not by itself implement transaction scripts, wallet recovery, or Mainnet network parameters.
