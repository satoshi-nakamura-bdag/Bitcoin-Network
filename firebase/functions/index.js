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
    region: "us-central1",
    retry: true
  },
  async (event) => {
    const { uid, epoch } = event.params;
    const claim = event.data.val();
    const resultRef = admin.database().ref(
      "btcn/presenceVerification/" + uid + "/" + epoch
    );

    try {
      const verified = await verifyClaim(uid, epoch, claim);
      const transaction = await resultRef.transaction((current) => {
        if (current !== null) return;
        return verified;
      }, undefined, false);

      if (!transaction.committed) {
        logger.info("BTCN presence claim already processed", { uid, epoch });
        return;
      }
      logger.info("BTCN presence signature verified; node admission remains pending", {
        uid,
        epoch,
        sequence: verified.sequence
      });
    } catch (error) {
      await resultRef.set({
        version: 1,
        admission_status: "REJECTED",
        reward_status: "NOT_ELIGIBLE",
        reason_code: String(error.message || "CLAIM_REJECTED").slice(0, 160),
        verified_at: Date.now()
      });
      logger.warn("BTCN presence claim rejected", {
        uid,
        epoch,
        reason: String(error.message || error)
      });
    }
  }
);
