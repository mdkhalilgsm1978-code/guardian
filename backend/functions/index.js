/**
 * Guardian Cloud Functions.
 *
 * sendCommand: callable function. Requires Firebase Authentication, verifies
 * the caller owns a currently-valid (paired, not revoked) device pair, and
 * rate-limits to 30 commands per user per hour. Commands are written as
 * Pending; the child device confirms execution by updating the status —
 * nothing is ever marked Completed server-side without that confirmation.
 */
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const admin = require("firebase-admin");

admin.initializeApp();
const db = admin.firestore();

const ALLOWED_TYPES = new Set([
  "MESSAGE",
  "PLAY_ALERT",
  "REQUEST_LOCATION",
  "REQUEST_STATUS",
  "REQUEST_SYNC",
  "REMINDER",
  "CALL",
  "SCREEN_SHARE",
  "SCREEN_SHARE_STOP",
  "REQUEST_TIME",
]);

exports.sendCommand = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Sign-in required.");
  }
  const uid = request.auth.uid;
  const { deviceId, type, payload } = request.data || {};
  if (!deviceId || !ALLOWED_TYPES.has(type)) {
    throw new HttpsError("invalid-argument", "Unknown command type or missing deviceId.");
  }
  if (typeof payload === "string" && payload.length > 2000) {
    throw new HttpsError("invalid-argument", "Payload too large.");
  }

  // Authorization: caller must own a paired, non-revoked device.
  const pairSnap = await db.collection("device_pairs").doc(deviceId).get();
  if (!pairSnap.exists) {
    throw new HttpsError("permission-denied", "Device is not paired.");
  }
  const pair = pairSnap.data();
  if (pair.ownerUid !== uid || pair.paired !== true || pair.revoked === true) {
    throw new HttpsError("permission-denied", "You do not have access to this device.");
  }

  // Rate limit: 30 commands per user per rolling hour.
  const oneHourAgo = Date.now() - 60 * 60 * 1000;
  const recent = await db
    .collection("remote_commands")
    .where("ownerUid", "==", uid)
    .where("createdAtMillis", ">", oneHourAgo)
    .count()
    .get();
  if (recent.data().count >= 30) {
    throw new HttpsError("resource-exhausted", "Command rate limit reached. Try again later.");
  }

  const now = Date.now();
  const doc = await db.collection("remote_commands").add({
    deviceId,
    type,
    payload: payload || "",
    status: "Pending",
    createdAtMillis: now,
    updatedAtMillis: now,
    ownerUid: uid,
  });
  return { commandId: doc.id, status: "Pending" };
});
