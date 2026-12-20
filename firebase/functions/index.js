"use strict";

const admin = require("firebase-admin");
const { onValueCreated } = require("firebase-functions/v2/database");
const { logger } = require("firebase-functions");
const { verifyClaim } = require("./claim_verifier");

admin.initializeApp();

// BTCN owns a dedicated namespace; no JEVA paths are read or modified.
exports.verifyPresenceClaim = onValueCreated(
  {
    ref: "/btcn/presenceClaims/{uid}/{epoch}",
    region: "europe-west1",
    retry: true
  },
  async (event) => {
    const { uid, epoch } = event.params;
    const claim = event.data.val();
    const resultRef = admin.database().ref(
      "btcn/presenceVerification/" + uid + "/" + epoch
    );

    let verified;
    try {
      const eventTime = Date.parse(event.time);
      if (!Number.isFinite(eventTime)) throw new Error("Invalid event timestamp");
      verified = await verifyClaim(uid, epoch, claim, eventTime);
    } catch (error) {
      await resultRef.transaction((current) => current === null ? {
        version: 1,
        admission_status: "REJECTED",
        reward_status: "NOT_ELIGIBLE",
        reason_code: String(error.message || "CLAIM_REJECTED").slice(0, 160),
        verified_at: Date.now()
      } : undefined, undefined, false);
      return;
    }
    {
      const identityRef = admin.database().ref("btcn/identityBindings/" + verified.public_key_fingerprint);
      const binding = await identityRef.transaction((current) => current === null ? { uid } : undefined, undefined, false);
      if (binding.snapshot.val()?.uid !== uid) {
        verified.admission_status = "REJECTED";
        verified.reason_code = "IDENTITY_ALREADY_BOUND";
      }
      const transaction = await resultRef.transaction((current) => {
        if (current !== null) return;
        return verified;
      }, undefined, false);

      if (!transaction.committed) {
        logger.info("BTCN presence claim already processed", { uid, epoch });
        return;
      }
      logger.info("BTCN presence verification recorded", {
        uid,
        epoch,
        sequence: verified.sequence
      });
    }
  }
);
