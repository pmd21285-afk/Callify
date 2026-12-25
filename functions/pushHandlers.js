/**
 * Modular, testable push notification handlers for Callify Cloud Functions.
 * Uses Firebase Admin SDK (Firestore + FCM HTTP v1 via admin.messaging()).
 */

const DEFAULT_DATABASE_ID =
    process.env.FIRESTORE_DATABASE_ID ||
    "ai-studio-android-callify-ee0d4062-2f1d-471a-8e97-a59778526aac";

const INVALID_TOKEN_CODES = new Set([
    "messaging/invalid-registration-token",
    "messaging/registration-token-not-registered"
]);

const MAX_FCM_BATCH = 500;
const CALL_MAX_AGE_MS = 60 * 1000;

function toMillis(ts) {
    if (!ts) return 0;
    if (typeof ts.toMillis === "function") return ts.toMillis();
    if (typeof ts.seconds === "number") return ts.seconds * 1000;
    if (ts instanceof Date) return ts.getTime();
    return 0;
}

function isValidToken(token) {
    return typeof token === "string" && token.trim().length >= 10 && token.trim().length <= 300;
}

function isUserAllowedForCategory(userData, category) {
    if (!userData) return false;
    if (userData.banned === true || userData.suspended === true) return false;
    if (userData.muteAllNotifications === true) return false;

    if (category === "call") {
        return userData.callNotificationsEnabled !== false;
    }
    if (category === "group_message") {
        return userData.groupNotificationsEnabled !== false;
    }
    if (category === "direct_message") {
        return userData.notificationsEnabled !== false;
    }
    return true;
}

function buildMessagePreview(msgData) {
    const type = msgData.messageType || "text";
    const text = typeof msgData.text === "string" ? msgData.text.trim() : "";
    const mediaLabel = typeof msgData.mediaLabel === "string" ? msgData.mediaLabel.trim() : "";

    switch (type) {
        case "voice":
            return "Voice message";
        case "image":
            return text && text !== mediaLabel ? text : "Photo";
        case "video":
            return text && text !== mediaLabel ? text : "Video";
        case "document":
            return mediaLabel ? `Document: ${mediaLabel}` : "Document";
        case "poll":
            return text ? `Poll: ${text}` : "New Poll";
        case "event":
            return text ? `Event: ${text}` : "New Event";
        default:
            return text || "Sent a message";
    }
}

async function isBlockedByUser(db, receiverUid, actorUid) {
    if (!receiverUid || !actorUid) return false;
    try {
        const blockSnap = await db.collection("users").doc(receiverUid).collection("blocked").doc(actorUid).get();
        return blockSnap.exists === true;
    } catch (_) {
        return false;
    }
}

/**
 * Collects all active device tokens for targetUids from:
 * 1) users/{uid}/devices/{deviceId} (multi-device support)
 * 2) legacy users/{uid}.fcmToken fallback (backward compatibility)
 */
async function collectTargetTokens(db, targetUids, category, actorUid = "") {
    const uniqueUids = Array.from(new Set((targetUids || []).filter((u) => typeof u === "string" && u.trim().length > 0)));
    const seenTokens = new Set();
    const tokenEntries = [];

    for (const uid of uniqueUids) {
        const userRef = db.collection("users").doc(uid);
        const userSnap = await userRef.get();
        if (!userSnap.exists) continue;

        const userData = userSnap.data() || {};
        if (!isUserAllowedForCategory(userData, category)) continue;
        if (actorUid && await isBlockedByUser(db, uid, actorUid)) continue;

        const devicesSnap = await userRef.collection("devices").get();
        if (devicesSnap && Array.isArray(devicesSnap.docs)) {
            for (const deviceDoc of devicesSnap.docs) {
                const dData = deviceDoc.data() || {};
                const token = typeof dData.fcmToken === "string" ? dData.fcmToken.trim() : "";
                if (isValidToken(token) && !seenTokens.has(token)) {
                    seenTokens.add(token);
                    tokenEntries.push({
                        uid,
                        token,
                        docRef: deviceDoc.ref,
                        isLegacy: false
                    });
                }
            }
        }

        const legacyToken = typeof userData.fcmToken === "string" ? userData.fcmToken.trim() : "";
        if (isValidToken(legacyToken) && !seenTokens.has(legacyToken)) {
            seenTokens.add(legacyToken);
            tokenEntries.push({
                uid,
                token: legacyToken,
                docRef: userRef,
                isLegacy: true
            });
        }
    }

    return tokenEntries;
}

/**
 * Deletes only invalid/unregistered FCM tokens without touching valid devices.
 */
async function cleanupInvalidTokens(responses, tokenEntries, FieldValue) {
    if (!Array.isArray(responses) || responses.length === 0) return { cleanedCount: 0 };

    let cleanedCount = 0;
    const ops = [];

    responses.forEach((resp, index) => {
        if (!resp || resp.success) return;
        const code = resp.error && resp.error.code;
        if (!INVALID_TOKEN_CODES.has(code)) return;

        const entry = tokenEntries[index];
        if (!entry || !entry.docRef) return;

        cleanedCount += 1;
        if (entry.isLegacy) {
            ops.push(
                entry.docRef.update({
                    fcmToken: FieldValue.delete(),
                    updatedAt: FieldValue.serverTimestamp()
                }).catch(() => {})
            );
        } else {
            ops.push(entry.docRef.delete().catch(() => {}));
        }
    });

    if (ops.length > 0) {
        await Promise.all(ops);
    }
    return { cleanedCount };
}

/**
 * Claims an idempotency lock in Firestore so Cloud Function at-least-once retries
 * do not trigger duplicate push notifications or duplicate ringtones.
 */
async function claimPushIdempotency(lockRef, eventId, FieldValue) {
    try {
        await lockRef.create({
            eventId: String(eventId || "unknown"),
            createdAt: FieldValue.serverTimestamp()
        });
        return true;
    } catch (err) {
        const msg = String((err && err.message) || "");
        if ((err && (err.code === 6 || err.code === "already-exists")) || msg.includes("ALREADY_EXISTS")) {
            return false;
        }
        throw err;
    }
}

async function sendInBatches(messaging, tokenEntries, payloadTemplate, FieldValue) {
    if (tokenEntries.length === 0) {
        return { successCount: 0, failureCount: 0, cleanedCount: 0 };
    }

    let successCount = 0;
    let failureCount = 0;
    let cleanedCount = 0;

    for (let i = 0; i < tokenEntries.length; i += MAX_FCM_BATCH) {
        const chunk = tokenEntries.slice(i, i + MAX_FCM_BATCH);
        const message = {
            ...payloadTemplate,
            tokens: chunk.map((entry) => entry.token)
        };
        const response = await messaging.sendEachForMulticast(message);
        successCount += response.successCount || 0;
        failureCount += response.failureCount || 0;

        if ((response.failureCount || 0) > 0 && Array.isArray(response.responses)) {
            const cleanup = await cleanupInvalidTokens(response.responses, chunk, FieldValue);
            cleanedCount += cleanup.cleanedCount;
        }
    }

    return { successCount, failureCount, cleanedCount };
}

async function handleCallCreated({ db, messaging, FieldValue, event, nowMs = Date.now() }) {
    const snapshot = event && event.data;
    if (!snapshot) return { skipped: "no_snapshot" };

    const callId = event.params && event.params.callId;
    if (!callId) return { skipped: "no_call_id" };

    const callData = snapshot.data() || {};
    if (callData.status !== "ringing") {
        return { skipped: "status_not_ringing" };
    }

    // Re-check live document state on retries so answered/ended calls never ring late
    if (snapshot.ref && typeof snapshot.ref.get === "function") {
        const liveSnap = await snapshot.ref.get();
        if (!liveSnap.exists) return { skipped: "call_deleted" };
        const liveData = liveSnap.data() || {};
        if (liveData.status !== "ringing") {
            return { skipped: `live_status_${liveData.status}` };
        }
        const createdMs = toMillis(liveData.createdAt);
        if (createdMs > 0 && nowMs - createdMs > CALL_MAX_AGE_MS) {
            return { skipped: "call_expired" };
        }
    }

    const eventKey = `created_${callId}`;
    const lockRef = db.collection("calls").doc(callId).collection("pushEvents").doc(eventKey);
    const acquired = await claimPushIdempotency(lockRef, event.id || eventKey, FieldValue);
    if (!acquired) {
        return { skipped: "duplicate_event" };
    }

    const callerId = String(callData.callerId || "");
    const callerName = String(callData.callerName || "Callify User").slice(0, 80);
    const callType = String(callData.callType || "voice");
    const participantUids = Array.isArray(callData.participantUids) ? callData.participantUids : [];
    if (!callerId || !participantUids.includes(callerId)) {
        return { skipped: "unauthorized_caller" };
    }
    const targetUids = participantUids.filter((uid) => typeof uid === "string" && uid && uid !== callerId);

    if (targetUids.length === 0) return { skipped: "no_targets" };

    const tokenEntries = await collectTargetTokens(db, targetUids, "call", callerId);
    if (tokenEntries.length === 0) return { skipped: "no_tokens" };

    const payloadTemplate = {
        data: {
            type: "incoming_call",
            eventId: String(event.id || eventKey),
            callId: String(callId),
            callerId,
            callerName,
            callType,
            targetUids: targetUids.join(","),
            timestamp: String(nowMs)
        },
        android: {
            priority: "high",
            ttl: 30000,
            collapseKey: `call_${callId}`.slice(0, 64)
        }
    };

    const result = await sendInBatches(messaging, tokenEntries, payloadTemplate, FieldValue);
    return { sent: true, ...result };
}

async function handleCallUpdated({ db, messaging, FieldValue, event, nowMs = Date.now() }) {
    const change = event && event.data;
    if (!change || !change.before || !change.after) return { skipped: "no_change" };

    const beforeData = change.before.data() || {};
    const afterData = change.after.data() || {};
    const callId = event.params && event.params.callId;
    if (!callId) return { skipped: "no_call_id" };

    if (beforeData.status !== "ringing") {
        return { skipped: "was_not_ringing" };
    }
    if (!["ended", "rejected", "missed", "active"].includes(afterData.status)) {
        return { skipped: "status_unchanged" };
    }

    const eventKey = `status_${afterData.status}_${callId}`;
    const lockRef = db.collection("calls").doc(callId).collection("pushEvents").doc(eventKey);
    const acquired = await claimPushIdempotency(lockRef, event.id || eventKey, FieldValue);
    if (!acquired) {
        return { skipped: "duplicate_event" };
    }

    const endedBy = String(afterData.endedBy || "");
    const participantUids = Array.isArray(afterData.participantUids) ? afterData.participantUids : [];
    const targetUids = participantUids.filter((uid) => {
        if (!uid) return false;
        if (afterData.status === "active" && uid === afterData.callerId) return false;
        if (endedBy && uid === endedBy) return false;
        return true;
    });

    if (targetUids.length === 0) return { skipped: "no_targets" };

    const tokenEntries = await collectTargetTokens(db, targetUids, "call_cancel");
    if (tokenEntries.length === 0) return { skipped: "no_tokens" };

    const payloadTemplate = {
        data: {
            type: "call_ended",
            eventId: String(event.id || eventKey),
            callId: String(callId),
            status: String(afterData.status),
            endedBy,
            targetUids: targetUids.join(","),
            timestamp: String(nowMs)
        },
        android: {
            priority: "high",
            ttl: 15000,
            collapseKey: `call_${callId}`.slice(0, 64)
        }
    };

    const result = await sendInBatches(messaging, tokenEntries, payloadTemplate, FieldValue);
    return { sent: true, ...result };
}

async function handleMessageCreated({ db, messaging, FieldValue, event, nowMs = Date.now() }) {
    const snapshot = event && event.data;
    if (!snapshot) return { skipped: "no_snapshot" };

    const chatId = event.params && event.params.chatId;
    const messageId = event.params && event.params.messageId;
    if (!chatId || !messageId) return { skipped: "missing_params" };

    const msgData = snapshot.data() || {};
    if (msgData.deleted === true) {
        return { skipped: "message_deleted" };
    }

    const eventKey = `msg_${messageId}`;
    const lockRef = db
        .collection("chats").doc(chatId)
        .collection("messages").doc(messageId)
        .collection("pushEvents").doc(eventKey);
    const acquired = await claimPushIdempotency(lockRef, event.id || eventKey, FieldValue);
    if (!acquired) {
        return { skipped: "duplicate_event" };
    }

    const senderId = String(msgData.senderId || "");
    const senderName = String(msgData.senderName || "New Message").slice(0, 80);
    const memberUids = Array.isArray(msgData.memberUids) ? msgData.memberUids : [];
    if (!senderId || !memberUids.includes(senderId)) {
        return { skipped: "unauthorized_sender" };
    }

    // Fetch parent chat metadata to enforce chat membership, mutedBy, and direct vs group
    const chatSnap = await db.collection("chats").doc(chatId).get();
    const chatData = chatSnap.exists ? (chatSnap.data() || {}) : {};
    const chatMembers = Array.isArray(chatData.memberUids) ? chatData.memberUids : null;
    if (chatSnap.exists && chatMembers && !chatMembers.includes(senderId)) {
        return { skipped: "sender_not_in_chat" };
    }

    const chatType = chatData.chatType === "group" ? "group" : "direct";
    const mutedBy = new Set(Array.isArray(chatData.mutedBy) ? chatData.mutedBy : []);
    const chatTitle = chatType === "group"
        ? String(chatData.title || senderName).slice(0, 100)
        : senderName;

    const effectiveMembers = chatSnap.exists && chatMembers
        ? memberUids.filter((uid) => chatMembers.includes(uid))
        : memberUids;
    const targetUids = effectiveMembers.filter((uid) => typeof uid === "string" && uid && uid !== senderId && !mutedBy.has(uid));
    if (targetUids.length === 0) return { skipped: "no_targets" };

    const category = chatType === "group" ? "group_message" : "direct_message";
    const tokenEntries = await collectTargetTokens(db, targetUids, category, senderId);
    if (tokenEntries.length === 0) return { skipped: "no_tokens" };

    const previewText = buildMessagePreview(msgData).slice(0, 200);
    const payloadTemplate = {
        data: {
            type: "chat_message",
            eventId: String(event.id || eventKey),
            chatId: String(chatId),
            messageId: String(messageId),
            chatType,
            chatTitle,
            senderId,
            senderName,
            messageType: String(msgData.messageType || "text"),
            text: previewText,
            targetUids: targetUids.join(","),
            timestamp: String(nowMs)
        },
        android: {
            priority: "high",
            collapseKey: `chat_${chatId}`.slice(0, 64)
        }
    };

    const result = await sendInBatches(messaging, tokenEntries, payloadTemplate, FieldValue);
    return { sent: true, ...result };
}

module.exports = {
    DEFAULT_DATABASE_ID,
    INVALID_TOKEN_CODES,
    buildMessagePreview,
    isUserAllowedForCategory,
    collectTargetTokens,
    cleanupInvalidTokens,
    claimPushIdempotency,
    handleCallCreated,
    handleCallUpdated,
    handleMessageCreated
};
