# BTCN-Owned Firebase Project Setup

BTCN uses an independent Firebase project created and controlled by the BTCN project owner. This setup does not connect to, copy from, or reuse the JEVA Firebase project, database, credentials, source code, or backend.

## 1. Create the BTCN Firebase project

1. Create a new project in the Firebase console with a BTCN-specific project ID.
2. Register the Android application using the exact current package ID: `org.bitcoinfaucet.wallet`.
3. Enable Firebase Authentication and the Anonymous sign-in provider.
4. Create a Realtime Database in the selected region.
5. Publish the repository's `database.rules.json` rules to that database.
6. Enable the Blaze plan only if deploying Cloud Functions requires billing for the selected region/features. Review usage limits and budgets first.

Keep ownership and billing under the BTCN project owner's account. Do not use any JEVA project identifiers or credentials.

## 2. Configure Android CI

Add these GitHub Actions repository secrets (Settings -> Secrets and variables -> Actions -> New repository secret):

- `BTCN_FIREBASE_API_KEY`: Firebase client API key from the BTCN Android app configuration.
- `BTCN_FIREBASE_APP_ID`: Firebase Android app ID.
- `BTCN_FIREBASE_PROJECT_ID`: BTCN Firebase project ID.
- `BTCN_FIREBASE_DATABASE_URL`: Realtime Database URL for the BTCN project.

The Android build workflow passes these values to Gradle as project properties. If they are absent, the APK can compile but Firebase transport remains unconfigured and cannot connect. These client configuration values are not Admin credentials, but keep configuration in Actions secrets to avoid committing project-specific settings.

Never add a Firebase Admin service-account JSON, Admin private key, or service account token to the APK, repository, or Android Gradle properties.

For a local build, use an untracked `~/.gradle/gradle.properties` file:

```properties
btcnFirebaseApiKey=YOUR_BTCN_FIREBASE_API_KEY
btcnFirebaseAppId=YOUR_BTCN_FIREBASE_APP_ID
btcnFirebaseProjectId=YOUR_BTCN_FIREBASE_PROJECT_ID
btcnFirebaseDatabaseUrl=YOUR_BTCN_FIREBASE_DATABASE_URL
```

## 3. Deploy the BTCN backend

Install the Firebase CLI, authenticate as an authorized owner of the BTCN Firebase project, and select the new project:

```sh
firebase login
firebase use --add
cd firebase/functions
npm install
npm test
cd ../..
firebase deploy --only database,functions
```

The Functions deployment uses the Firebase-managed Admin service identity. Do not create or embed a service-account key for the Android app.

## 4. Current protocol boundary

The current Android transport and Cloud Function are an initial connectivity/claim-verification scaffold. The present heartbeat implementation uses P-256 ECDSA; it is not the final BTCN ML-DSA-65 identity protocol. The Cloud Function verifies that legacy bootstrap signature and leaves node admission pending. It does not prove a unique physical device, implement complete anti-Sybil admission, run BTCN consensus, or award rewards.

Before Testnet rewards are enabled, migrate the claim format and verifier to the BTCN ML-DSA-65 proof format, add replay/sequence and device-attestation policy, and connect accepted claims to BTCN node admission and deterministic finalized reward accounting. Firebase is transport and project infrastructure, never the BTCN public ledger or source of token issuance.

## 5. Verify the connection

After adding the four GitHub secrets and deploying the backend:

1. Run the Android wallet workflow and inspect the APK artifact.
2. Install it on a test device and authenticate anonymously.
3. Confirm a new record appears under `/btcn/presenceClaims/{uid}/{epoch}` in the BTCN Realtime Database.
4. Confirm the server-owned result appears under `/btcn/presenceVerification/{uid}/{epoch}`.
5. Confirm the result remains `PENDING_NODE_ADMISSION` and `NOT_ELIGIBLE` until BTCN consensus admission is implemented and tested.

Do not treat a successful APK build or a successful Firebase write as proof that P2P, consensus, mining, or rewards are complete.
