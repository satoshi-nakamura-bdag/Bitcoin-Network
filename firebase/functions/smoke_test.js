"use strict";

const crypto = require("node:crypto");
const admin = require("firebase-admin");

const projectId = process.env.FIREBASE_PROJECT_ID;
const databaseURL = process.env.FIREBASE_DATABASE_URL;
const serviceAccount = JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT_JSON || "null");

if (!projectId || !databaseURL || !serviceAccount) {
  throw new Error("Missing Firebase service account or project configuration");
}

admin.initializeApp({
  credential: admin.credential.cert(serviceAccount),
  databaseURL,
  projectId
});

async function main() {
  const { ml_dsa65 } = await import("@noble/post-quantum/ml-dsa.js");
  const pair = ml_dsa65.keygen();
  const uid = "btcn-smoke-" + crypto.randomBytes(12).toString("hex");
  const epoch = Math.floor(Date.now() / 600000);
  const sequence = 1;
  const message = new TextEncoder().encode(
    "BTCN-PRESENCE-HEARTBEAT-V1\n" + epoch + "\n" + sequence
  );
  const signature = ml_dsa65.sign(message, pair.secretKey);
  const fingerprint = crypto.createHash("sha256")
    .update(pair.publicKey).digest("hex");
  const root = admin.database().ref();
  const claimPath = "btcn/presenceClaims/" + uid + "/" + epoch;
  const resultPath = "btcn/presenceVerification/" + uid + "/" + epoch;
  const bindingPath = "btcn/identityBindings/" + fingerprint;

  try {
    await admin.auth().createUser({ uid });
    await root.child(claimPath).set({
      version: 1,
      uid,
      epoch,
      sequence,
      identity_algorithm: "ML-DSA-65",
      public_key: Buffer.from(pair.publicKey).toString("base64"),
      signature: Buffer.from(signature).toString("base64"),
      submitted_at_server: Date.now(),
      verification_status: "PENDING"
    });

    const deadline = Date.now() + 90000;
    let result = null;
    while (Date.now() < deadline) {
      const snapshot = await root.child(resultPath).get();
      if (snapshot.exists()) {
        result = snapshot.val();
        break;
      }
      await new Promise((resolve) => setTimeout(resolve, 2000));
    }

    if (!result) throw new Error("Timed out waiting for verifyPresenceClaim trigger");
    if (result.signature_verified !== true ||
        result.public_key_fingerprint !== fingerprint ||
        result.admission_status !== "PENDING_NODE_ADMISSION" ||
        result.reward_status !== "NOT_ELIGIBLE") {
      throw new Error("Unexpected BTCN presence verification result: " +
        JSON.stringify(result));
    }

    console.log("BTCN Firebase presence verification smoke test passed.");
    console.log(JSON.stringify({
      projectId,
      uid,
      epoch,
      signature_verified: result.signature_verified,
      admission_status: result.admission_status,
      reward_status: result.reward_status
    }));
  } finally {
    await Promise.allSettled([
      root.child(claimPath).remove(),
      root.child(resultPath).remove(),
      root.child(bindingPath).remove(),
      admin.auth().deleteUser(uid)
    ]);
    await admin.app().delete();
  }
}

main().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
