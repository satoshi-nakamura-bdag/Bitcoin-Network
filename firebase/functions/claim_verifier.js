"use strict";

const crypto = require("node:crypto");

const EPOCH_MS = 10 * 60 * 1000;
const DOMAIN = "BTCN-PRESENCE-HEARTBEAT-V1";

function decodeBase64(value, maximumBytes) {
  if (typeof value !== "string" || value.length === 0 || value.length > maximumBytes * 2) {
    throw new Error("Invalid encoded field length");
  }
  const decoded = Buffer.from(value, "base64");
  if (decoded.length === 0 || decoded.length > maximumBytes ||
      decoded.toString("base64").replace(/=+$/, "") !== value.replace(/=+$/, "")) {
    throw new Error("Invalid base64 field");
  }
  return decoded;
}

function verifyClaim(uid, epochPath, claim, nowMs = Date.now()) {
  if (!uid || typeof uid !== "string" || !/^[-A-Za-z0-9_]{1,128}$/.test(uid)) {
    throw new Error("Invalid Firebase identity");
  }
  if (!claim || claim.uid !== uid || claim.version !== 1) {
    throw new Error("Claim identity or version mismatch");
  }
  const epoch = Number(epochPath);
  if (!Number.isSafeInteger(epoch) || epoch < 0 || claim.epoch !== epoch) {
    throw new Error("Invalid epoch");
  }
  if (!Number.isSafeInteger(claim.sequence) || claim.sequence < 1) {
    throw new Error("Invalid sequence");
  }
  if (claim.identity_algorithm !== "ECDSA-secp256r1-SHA256") {
    throw new Error("Unsupported identity algorithm");
  }
  const currentEpoch = Math.floor(nowMs / EPOCH_MS);
  if (epoch < currentEpoch - 1 || epoch > currentEpoch) {
    throw new Error("Claim epoch is outside the accepted freshness window");
  }

  const publicKeyDer = decodeBase64(claim.public_key_der, 4096);
  const signature = decodeBase64(claim.signature, 1024);
  const publicKey = crypto.createPublicKey({
    key: publicKeyDer,
    format: "der",
    type: "spki"
  });
  if (publicKey.asymmetricKeyType !== "ec" ||
      publicKey.asymmetricKeyDetails?.namedCurve !== "prime256v1") {
    throw new Error("Device key is not P-256");
  }

  const message = Buffer.from(
    DOMAIN + "\n" + epoch + "\n" + claim.sequence,
    "utf8"
  );
  const valid = crypto.verify("sha256", message, publicKey, signature);
  if (!valid) throw new Error("Invalid device signature");

  const fingerprint = crypto.createHash("sha256").update(publicKeyDer).digest("hex");
  return {
    version: 1,
    firebase_uid: uid,
    epoch,
    sequence: claim.sequence,
    identity_algorithm: claim.identity_algorithm,
    public_key_fingerprint: fingerprint,
    signature_verified: true,
    admission_status: "PENDING_NODE_ADMISSION",
    reward_status: "NOT_ELIGIBLE",
    verified_at: Date.now()
  };
}

module.exports = { verifyClaim };
