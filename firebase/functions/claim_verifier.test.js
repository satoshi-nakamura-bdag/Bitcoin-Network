"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const crypto = require("node:crypto");
const { verifyClaim } = require("./claim_verifier");

const EPOCH_MS = 10 * 60 * 1000;
const now = 1_800_000_000_000;
const epoch = Math.floor(now / EPOCH_MS);

function makeClaim(uid = "firebase-user-1", claimEpoch = epoch, sequence = 1) {
  const pair = crypto.generateKeyPairSync("ec", {
    namedCurve: "prime256v1"
  });
  const publicKeyDer = pair.publicKey.export({ format: "der", type: "spki" });
  const message = Buffer.from(
    "BTCN-PRESENCE-HEARTBEAT-V1\n" + claimEpoch + "\n" + sequence
  );
  const signature = crypto.sign("sha256", message, pair.privateKey);
  return {
    uid,
    version: 1,
    epoch: claimEpoch,
    sequence,
    identity_algorithm: "ECDSA-secp256r1-SHA256",
    public_key_der: publicKeyDer.toString("base64"),
    signature: signature.toString("base64")
  };
}

test("accepts a correctly signed fresh claim", () => {
  const claim = makeClaim();
  const result = verifyClaim(claim.uid, String(epoch), claim, now);
  assert.equal(result.signature_verified, true);
  assert.equal(result.admission_status, "PENDING_NODE_ADMISSION");
  assert.equal(result.reward_status, "NOT_ELIGIBLE");
});

test("rejects a modified signature payload", () => {
  const claim = makeClaim();
  claim.sequence += 1;
  assert.throws(() => verifyClaim(claim.uid, String(epoch), claim, now), /signature/);
});

test("rejects UID/path mismatch", () => {
  const claim = makeClaim();
  assert.throws(() => verifyClaim("another-user", String(epoch), claim, now), /mismatch/);
});

test("rejects stale epochs", () => {
  const stale = epoch - 3;
  const claim = makeClaim("firebase-user-1", stale);
  assert.throws(() => verifyClaim(claim.uid, String(stale), claim, now), /freshness/);
});

test("rejects unsupported algorithms", () => {
  const claim = makeClaim();
  claim.identity_algorithm = "ML-DSA-65";
  assert.throws(() => verifyClaim(claim.uid, String(epoch), claim, now), /Unsupported/);
});
