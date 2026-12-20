"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { verifyClaim } = require("./claim_verifier");

const EPOCH_MS = 10 * 60 * 1000;
const now = 1_800_000_000_000;
const epoch = Math.floor(now / EPOCH_MS);
const DOMAIN = "BTCN-PRESENCE-HEARTBEAT-V1";

async function makeClaim(uid = "firebase-user-1", claimEpoch = epoch, sequence = 1) {
  const { ml_dsa65 } = await import("@noble/post-quantum/ml-dsa.js");
  const pair = ml_dsa65.keygen();
  const message = new TextEncoder().encode(
    DOMAIN + "\n" + claimEpoch + "\n" + sequence
  );
  const signature = ml_dsa65.sign(message, pair.secretKey);
  return {
    uid,
    version: 1,
    epoch: claimEpoch,
    sequence,
    identity_algorithm: "ML-DSA-65",
    public_key: Buffer.from(pair.publicKey).toString("base64"),
    signature: Buffer.from(signature).toString("base64")
  };
}

test("accepts a correctly signed fresh ML-DSA-65 claim", async () => {
  const claim = await makeClaim();
  const result = await verifyClaim(claim.uid, String(epoch), claim, now);
  assert.equal(result.signature_verified, true);
  assert.equal(result.identity_algorithm, "ML-DSA-65");
  assert.equal(result.admission_status, "PENDING_NODE_ADMISSION");
  assert.equal(result.reward_status, "NOT_ELIGIBLE");
});

test("rejects a modified ML-DSA-65 signature payload", async () => {
  const claim = await makeClaim();
  claim.sequence += 1;
  await assert.rejects(
    verifyClaim(claim.uid, String(epoch), claim, now),
    /signature/
  );
});

test("rejects UID/path mismatch", async () => {
  const claim = await makeClaim();
  await assert.rejects(
    verifyClaim("another-user", String(epoch), claim, now),
    /mismatch/
  );
});

test("rejects stale epochs", async () => {
  const stale = epoch - 3;
  const claim = await makeClaim("firebase-user-1", stale);
  await assert.rejects(
    verifyClaim(claim.uid, String(stale), claim, now),
    /freshness/
  );
});

test("rejects classical ECDSA identity claims", async () => {
  const claim = await makeClaim();
  claim.identity_algorithm = "ECDSA-secp256r1-SHA256";
  await assert.rejects(
    verifyClaim(claim.uid, String(epoch), claim, now),
    /Unsupported/
  );
});

test("rejects malformed ML-DSA-65 public keys", async () => {
  const claim = await makeClaim();
  claim.public_key = Buffer.from([1, 2, 3]).toString("base64");
  await assert.rejects(
    verifyClaim(claim.uid, String(epoch), claim, now),
    /encoding/
  );
});


test("rejects future epochs", async () => {
  const future = epoch + 1;
  const claim = await makeClaim("firebase-user-1", future);
  await assert.rejects(
    verifyClaim(claim.uid, String(future), claim, now),
    /freshness/
  );
});

test("rejects zero and non-integer sequence numbers", async () => {
  const zero = await makeClaim();
  zero.sequence = 0;
  await assert.rejects(
    verifyClaim(zero.uid, String(epoch), zero, now),
    /sequence/
  );
  const fractional = await makeClaim();
  fractional.sequence = 1.5;
  await assert.rejects(
    verifyClaim(fractional.uid, String(epoch), fractional, now),
    /sequence/
  );
});

test("rejects non-canonical base64 public keys", async () => {
  const claim = await makeClaim();
  claim.public_key = claim.public_key.replace(/=$/, "");
  await assert.rejects(
    verifyClaim(claim.uid, String(epoch), claim, now),
    /encoding/
  );
});

test("rejects signatures with the wrong byte length", async () => {
  const claim = await makeClaim();
  claim.signature = Buffer.from([1, 2, 3]).toString("base64");
  await assert.rejects(
    verifyClaim(claim.uid, String(epoch), claim, now),
    /encoding/
  );
});

test("fingerprint is stable for the same ML-DSA-65 public key", async () => {
  const claim = await makeClaim();
  const first = await verifyClaim(claim.uid, String(epoch), claim, now);
  const second = await verifyClaim(claim.uid, String(epoch), claim, now);
  assert.equal(first.public_key_fingerprint, second.public_key_fingerprint);
  assert.match(first.public_key_fingerprint, /^[a-f0-9]{64}$/);
});

test("rejects malformed Firebase UIDs before cryptographic verification", async () => {
  const claim = await makeClaim();
  await assert.rejects(
    verifyClaim("invalid uid with spaces", String(epoch), claim, now),
    /Firebase identity/
  );
});

test("rejects a claim whose epoch differs from its database path", async () => {
  const claim = await makeClaim();
  await assert.rejects(
    verifyClaim(claim.uid, String(epoch + 1), claim, now),
    /Invalid epoch/
  );
});

test("rejects unsupported claim versions", async () => {
  const claim = await makeClaim();
  claim.version = 2;
  await assert.rejects(
    verifyClaim(claim.uid, String(epoch), claim, now),
    /mismatch/
  );
});

test("rejects a public key changed after the signature was created", async () => {
  const claim = await makeClaim();
  const changed = Buffer.from(claim.public_key, "base64");
  changed[0] ^= 1;
  claim.public_key = changed.toString("base64");
  await assert.rejects(
    verifyClaim(claim.uid, String(epoch), claim, now),
    /signature/
  );
});

test("accepts the immediately previous epoch during the grace window", async () => {
  const previous = epoch - 1;
  const claim = await makeClaim("firebase-user-1", previous, 7);
  const result = await verifyClaim(claim.uid, String(previous), claim, now);
  assert.equal(result.signature_verified, true);
  assert.equal(result.epoch, previous);
});

test("rejects claims older than the one-epoch grace window", async () => {
  const tooOld = epoch - 2;
  const claim = await makeClaim("firebase-user-1", tooOld, 8);
  await assert.rejects(
    verifyClaim(claim.uid, String(tooOld), claim, now),
    /freshness/
  );
});

