# Bitcoin Network (BTCN)

Bitcoin Network (BTCN) is an independent Layer-1 electronic-cash project with a maximum supply of 21,000,000 BTCN and eight decimal places. It is a separate network and is not the original Bitcoin network or an official continuation of it.

## Current architecture

- **Native asset:** BTCN, capped at 21,000,000 units.
- **Wallet cryptography:** ML-DSA-65 (FIPS 204) is the required post-quantum signature algorithm for BTCN identity and wallet authorization.
- **Address format:** user-facing addresses use the `btcn1` network prefix. Address encoding and transaction authorization must be versioned and tested before any Mainnet use.
- **Device participation:** the Android application creates a device-specific ML-DSA-65 identity and signs time-bounded participation claims.
- **Backend:** BTCN uses its own Firebase project. Firebase Authentication, Realtime Database, and Cloud Functions provide application authentication and claim transport/verification. The BTCN backend does not use the JEVA Firebase project, database, credentials, or source code.
- **Ledger:** BTCN native code owns monetary accounting, transaction validation, block rules, and finality. Firebase is not the public ledger and cannot issue BTCN.
- **Android:** the target is one BTCN application combining wallet and participation functions.

## Security boundaries

- ML-DSA-65 signatures are mandatory for the new BTCN participation identity flow. Classical ECDSA claims are rejected by the Firebase verifier.
- Android device private-key material is encrypted with AES-256-GCM using a key held by Android Keystore.
- A valid signed claim proves control of a cryptographic key; it does not by itself prove a unique physical device or prevent all Sybil behavior.
- Firebase claim verification does not automatically grant ledger admission or rewards. Those effects require deterministic BTCN protocol rules and validated ledger state.
- Do not use development builds to store funds. Mainnet parameters, address encoding, transaction signing, reward issuance, and security review must be completed before launch.

## Build and test

Requirements: CMake 3.20+, a C11 compiler, and OpenSSL 3.5.5 or newer with the standardized ML-DSA-65 provider.

Native build:

```sh
cmake -S . -B build
cmake --build build --parallel
ctest --test-dir build --output-on-failure
```

The unified GitHub Actions workflow builds the native code with GCC and Clang, runs the Firebase claim-verifier tests, runs native regression tests, and builds the Android arm64 APK. The APK can compile without Firebase project settings, but it cannot connect to Firebase until the four BTCN Firebase Actions secrets are configured.

## Firebase project configuration

See [BTCN Firebase project setup](docs/BTCN_FIREBASE_PROJECT_SETUP.md). The project owner must create and control a separate BTCN Firebase project and configure:

- `BTCN_FIREBASE_API_KEY`
- `BTCN_FIREBASE_APP_ID`
- `BTCN_FIREBASE_PROJECT_ID`
- `BTCN_FIREBASE_DATABASE_URL`

The Realtime Database claim namespace is `/btcn/`. Cloud Functions verify signed claims and write results under `/btcn/presenceVerification/`.

## Repository status

This repository is under active development. The current work integrates ML-DSA-65 device identity into the Android participation service and the independent Firebase verifier. The wallet's final `btcn1` address derivation, ML-DSA-65 transaction authorization, reward accounting, and full ledger admission path remain implementation and test gates. No Mainnet readiness or live Firebase connectivity is claimed by a successful compile alone.

## License

See [LICENSE](LICENSE) for the repository's license terms.
