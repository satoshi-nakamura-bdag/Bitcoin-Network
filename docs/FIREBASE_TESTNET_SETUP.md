# BTCN Firebase Testnet Transport

Firebase is the bootstrap and authenticated message-delivery layer for the Android participation client. It is not the consensus engine and Firebase records never directly create or award BTCN.

## Android configuration

Create a Firebase project owned by the BTCN project. Register Android package `org.bitcoinfaucet.wallet`, enable Anonymous Authentication, and create a Realtime Database instance.

Pass the Firebase client configuration to the Android Gradle build using local Gradle properties or CI secrets:

```properties
btcnFirebaseApiKey=YOUR_FIREBASE_WEB_API_KEY
btcnFirebaseAppId=YOUR_ANDROID_FIREBASE_APP_ID
btcnFirebaseProjectId=YOUR_FIREBASE_PROJECT_ID
btcnFirebaseDatabaseUrl=https://YOUR_DATABASE.REGION.firebasedatabase.app
```

These values are Firebase client identifiers, not service-account credentials. Never put a Firebase Admin SDK service-account JSON or private key in the Android app or repository.

The current client sends signed participation records to:

```
presenceClaims/{firebaseAuthUid}/{epoch}
```

Each epoch path is create-once under the supplied database rules. The app queues a local copy and reports whether Firebase accepted the write.

## Database rules

Deploy `database.rules.json` to the Realtime Database Rules tab. These rules restrict users to their own authenticated UID and prevent rewriting an existing epoch claim. They are access-control rules, not cryptographic proof verification.

## Cloud Functions claim verification

The repository includes a Firebase Functions v2 trigger in `firebase/functions`. It verifies the current Android P-256 ECDSA heartbeat signature, UID/path binding, sequence shape, and a short epoch freshness window. It writes results only under `presenceVerification/{uid}/{epoch}`; clients have read-only access to their own result.

Deploy with the Firebase CLI from the repository root after selecting the BTCN Firebase project:

```sh
firebase use --add
cd firebase/functions
npm install
npm test
cd ../..
firebase deploy --only database,functions
```

The function uses the Admin SDK service identity provided by Firebase; never ship its credentials in the APK. The function's successful result means only that the device signature was verified. It deliberately leaves node admission pending and cannot award BTCN.

## Required server-side verification before rewards

A trusted Cloud Function or BTCN validator must:
1. Read only newly created claims and validate the Firebase Auth UID/path.
2. Decode the public key and signature, reconstruct the exact domain-separated message, and verify the signature.
3. Enforce device admission, epoch freshness, sequence monotonicity, duplicate-key policy, and Sybil/attestation policy.
4. Submit the verified event to BTCN consensus/P2P and wait for deterministic finality.
5. Write a server-owned verification result in a separate protected path.

Never trust client-provided `verification_status`, balances, reward amounts, device counts, or epoch totals. Firebase Realtime Database is not the BTCN public ledger.

## Current implementation limits

The Android participation service currently uses Android Keystore P-256 ECDSA for its device identity. It is not yet ML-DSA-65 and does not prove one physical device per account. The Firebase client transport and signature-verification Cloud Function are implemented, but a live connection requires the BTCN Firebase project settings above and deployment to a Firebase project. The node-side P2P/consensus admission bridge is still required before any claim can earn BTCN.
