"use strict";

const admin = require("firebase-admin");
const { onValueCreated } = require("firebase-functions/v2/database");
const { logger } = require("firebase-functions");
const { verifyClaim } = require("./claim_verifier");

admin.initializeApp();

exports.verifyPresenceClaim = onValueCreated(
  {
    ref: "/presenceClaims/{uid}/{epoch}",
    region: "us-central1",
    retry: true
  },
  async (event) => {
    const { uid, epoch } = event.params;
    const claim = event.data.val();
    const resultRef = admin.database().ref(
      "presenceVerification/" + uid + "/" + epoch
    );

    try {
      const verified = verifyClaim(uid, epoch, claim);
      const transaction = await resultRef.transaction((current) => {
        if (current !== null) return;
        return verified;
      }, undefined, false);

      if (!transaction.committed) {
        logger.info("Presence claim already processed", { uid, epoch });
        return;
      }
      logger.info("Presence signature verified; node admission remains pending", {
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
      logger.warn("Presence claim rejected", {
        uid,
        epoch,
        reason: String(error.message || error)
      });
    }
  }
);
