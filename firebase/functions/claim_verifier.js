"use strict";

const crypto = require("node:crypto");

const EPOCH_MS = 10 * 60 * 1000;
const DOMAIN = "BTCN-PRESENCE-HEARTBEAT-V1";
const ML_DSA_65_PUBLIC_KEY_BYTES = 1952;
const ML_DSA_65_SIGNATURE_BYTES = 3309;

function decodeBase64(value, expectedBytes) {
  if (typeof value !== "string" || value.length > expectedBytes * 2) {
    throw new Error("Invalid encoded field length");
  }
  const decoded = Buffer.from(value, "base64");
  if (decoded.length !== expectedBytes ||
      decoded.toString("base64") !== value) {
    throw new Error("Invalid ML-DSA-65 field encoding");
  }
  return decoded;
}

async function verifyClaim(uid, epochPath, claim, nowMs = Date.now()) {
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
  if (claim.identity_algorithm !== "ML-DSA-65") {
    throw new Error("Unsupported identity algorithm");
  }
  const currentEpoch = Math.floor(nowMs / EPOCH_MS);
  if (epoch < currentEpoch - 1 || epoch > currentEpoch) {
    throw new Error("Claim epoch is outside the accepted freshness window");
  }

  const publicKey = decodeBase64(claim.public_key, ML_DSA_65_PUBLIC_KEY_BYTES);
  const signature = decodeBase64(claim.signature, ML_DSA_65_SIGNATURE_BYTES);
  const { ml_dsa65 } = await import("@noble/post-quantum/ml-dsa.js");
  const message = Buffer.from(
    DOMAIN + "\n" + epoch + "\n" + claim.sequence,
    "utf8"
  );
  if (!ml_dsa65.verify(signature, message, publicKey)) {
    throw new Error("Invalid ML-DSA-65 device signature");
  }

  const fingerprint = crypto.createHash("sha256").update(publicKey).digest("hex");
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
