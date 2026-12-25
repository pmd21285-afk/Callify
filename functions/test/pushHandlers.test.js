const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");

const {
    DEFAULT_DATABASE_ID,
    buildMessagePreview,
    handleCallCreated,
    handleCallUpdated,
    handleMessageCreated
} = require("../pushHandlers");

function createFakeDb(seed = {}) {
    const store = new Map(Object.entries(seed));

    function makeDocRef(docPath) {
        return {
            path: docPath,
            id: docPath.split("/").pop(),
            collection(subName) {
                return makeCollectionRef(`${docPath}/${subName}`);
            },
            async get() {
                const val = store.get(docPath);
                return {
                    exists: val !== undefined,
                    id: docPath.split("/").pop(),
                    ref: makeDocRef(docPath),
                    data: () => (val === undefined ? undefined : { ...val })
                };
            },
            async create(data) {
                if (store.has(docPath)) {
                    const err = new Error("ALREADY_EXISTS");
                    err.code = 6;
                    throw err;
                }
                store.set(docPath, { ...data });
            },
            async set(data) {
                store.set(docPath, { ...data });
            },
            async update(data) {
                const prev = store.get(docPath) || {};
                const next = { ...prev };
                for (const [k, v] of Object.entries(data)) {
                    if (v && v.__isDelete) {
                        delete next[k];
                    } else {
                        next[k] = v;
                    }
                }
                store.set(docPath, next);
            },
            async delete() {
                store.delete(docPath);
            }
        };
    }

    function makeCollectionRef(colPath) {
        return {
            doc(id) {
                return makeDocRef(`${colPath}/${id}`);
            },
            async get() {
                const prefix = `${colPath}/`;
                const docs = [];
                for (const [k, v] of store.entries()) {
                    if (k.startsWith(prefix)) {
                        const rest = k.slice(prefix.length);
                        if (!rest.includes("/")) {
                            docs.push({
                                exists: true,
                                id: rest,
                                ref: makeDocRef(k),
                                data: () => ({ ...v })
                            });
                        }
                    }
                }
                return { docs };
            }
        };
    }

    return {
        store,
        collection(name) {
            return makeCollectionRef(name);
        }
    };
}

const FakeFieldValue = {
    serverTimestamp: () => new Date(),
    delete: () => ({ __isDelete: true })
};

test("Named Firestore database ID matches firebase.json", () => {
    const firebaseJson = JSON.parse(
        fs.readFileSync(path.join(__dirname, "..", "..", "firebase.json"), "utf8")
    );
    assert.equal(DEFAULT_DATABASE_ID, firebaseJson.firestore[0].database);
});

test("functions/index.js loads cleanly and exports expected triggers", () => {
    const indexExports = require("../index");
    assert.equal(typeof indexExports.sendCallPushNotification, "function");
    assert.equal(typeof indexExports.sendCallStatePushNotification, "function");
    assert.equal(typeof indexExports.sendMessagePushNotification, "function");
});

test("sendCallPushNotification sends to multiple receiver devices, avoids caller, and prevents duplicate retries", async () => {
    const now = Date.now();
    const db = createFakeDb({
        "users/alice": { userId: "alice", displayName: "Alice" },
        "users/alice/devices/devA": { deviceId: "devA", fcmToken: "token_alice_devA_12345" },
        "users/bob": { userId: "bob", displayName: "Bob", callNotificationsEnabled: true },
        "users/bob/devices/dev1": { deviceId: "dev1", fcmToken: "token_bob_phone_123456" },
        "users/bob/devices/dev2": { deviceId: "dev2", fcmToken: "token_bob_tablet_123456" },
        "calls/call_1": {
            callerId: "alice",
            callerName: "Alice",
            participantUids: ["alice", "bob"],
            callType: "video",
            status: "ringing",
            createdAt: new Date(now - 1000)
        }
    });

    const sentPayloads = [];
    const messaging = {
        async sendEachForMulticast(payload) {
            sentPayloads.push(payload);
            return {
                successCount: payload.tokens.length,
                failureCount: 0,
                responses: payload.tokens.map(() => ({ success: true }))
            };
        }
    };

    const callRef = db.collection("calls").doc("call_1");
    const event = {
        id: "evt_call_1",
        params: { callId: "call_1" },
        data: {
            ref: callRef,
            data: () => db.store.get("calls/call_1")
        }
    };

    const res1 = await handleCallCreated({ db, messaging, FieldValue: FakeFieldValue, event, nowMs: now });
    assert.equal(res1.sent, true);
    assert.equal(res1.successCount, 2);
    assert.equal(sentPayloads.length, 1);
    assert.deepEqual(sentPayloads[0].tokens, ["token_bob_phone_123456", "token_bob_tablet_123456"]);
    assert.equal(sentPayloads[0].data.type, "incoming_call");
    assert.equal(sentPayloads[0].data.callId, "call_1");
    assert.equal(sentPayloads[0].data.callType, "video");
    assert.equal(sentPayloads[0].data.targetUids, "bob");
    assert.equal(sentPayloads[0].android.priority, "high");

    // Simulate Eventarc retry — must be deduplicated cleanly
    const res2 = await handleCallCreated({ db, messaging, FieldValue: FakeFieldValue, event, nowMs: now });
    assert.equal(res2.skipped, "duplicate_event");
    assert.equal(sentPayloads.length, 1);
});

test("sendCallPushNotification cleans up ONLY invalid device token and preserves valid devices", async () => {
    const now = Date.now();
    const db = createFakeDb({
        "users/bob": { userId: "bob", displayName: "Bob" },
        "users/bob/devices/stale_dev": { deviceId: "stale_dev", fcmToken: "stale_token_123456789" },
        "users/bob/devices/valid_dev": { deviceId: "valid_dev", fcmToken: "valid_token_123456789" },
        "calls/call_cleanup": {
            callerId: "alice",
            callerName: "Alice",
            participantUids: ["alice", "bob"],
            callType: "voice",
            status: "ringing",
            createdAt: new Date(now - 500)
        }
    });

    const messaging = {
        async sendEachForMulticast() {
            return {
                successCount: 1,
                failureCount: 1,
                responses: [
                    { success: false, error: { code: "messaging/registration-token-not-registered" } },
                    { success: true }
                ]
            };
        }
    };

    const res = await handleCallCreated({
        db,
        messaging,
        FieldValue: FakeFieldValue,
        event: {
            id: "evt_cleanup",
            params: { callId: "call_cleanup" },
            data: {
                ref: db.collection("calls").doc("call_cleanup"),
                data: () => db.store.get("calls/call_cleanup")
            }
        },
        nowMs: now
    });

    assert.equal(res.cleanedCount, 1);
    assert.equal(db.store.has("users/bob/devices/stale_dev"), false);
    assert.equal(db.store.has("users/bob/devices/valid_dev"), true);
});

test("sendCallStatePushNotification cancels ringing notification when caller ends call", async () => {
    const db = createFakeDb({
        "users/bob": { userId: "bob", displayName: "Bob" },
        "users/bob/devices/dev1": { deviceId: "dev1", fcmToken: "token_bob_phone_123456" }
    });

    const sentPayloads = [];
    const messaging = {
        async sendEachForMulticast(payload) {
            sentPayloads.push(payload);
            return { successCount: 1, failureCount: 0, responses: [{ success: true }] };
        }
    };

    const res = await handleCallUpdated({
        db,
        messaging,
        FieldValue: FakeFieldValue,
        event: {
            id: "evt_end_1",
            params: { callId: "call_99" },
            data: {
                before: { data: () => ({ status: "ringing", callerId: "alice", participantUids: ["alice", "bob"] }) },
                after: { data: () => ({ status: "ended", callerId: "alice", endedBy: "alice", participantUids: ["alice", "bob"] }) }
            }
        }
    });

    assert.equal(res.sent, true);
    assert.equal(sentPayloads[0].data.type, "call_ended");
    assert.equal(sentPayloads[0].data.callId, "call_99");
    assert.equal(sentPayloads[0].data.status, "ended");
});

test("sendMessagePushNotification sends preview, respects mutedBy & user preferences, and prevents duplicates", async () => {
    const db = createFakeDb({
        "chats/chat_1": {
            chatType: "group",
            title: "Callify Team",
            mutedBy: ["charlie"]
        },
        "users/bob": { userId: "bob", displayName: "Bob", groupNotificationsEnabled: true },
        "users/bob/devices/d1": { deviceId: "d1", fcmToken: "token_bob_dev1_abcdef" },
        "users/charlie": { userId: "charlie", displayName: "Charlie", groupNotificationsEnabled: true },
        "users/charlie/devices/d2": { deviceId: "d2", fcmToken: "token_charlie_dev2_abc" },
        "users/dave": { userId: "dave", displayName: "Dave", muteAllNotifications: true },
        "users/dave/devices/d3": { deviceId: "d3", fcmToken: "token_dave_dev3_abcdef" }
    });

    const sentPayloads = [];
    const messaging = {
        async sendEachForMulticast(payload) {
            sentPayloads.push(payload);
            return { successCount: payload.tokens.length, failureCount: 0, responses: [{ success: true }] };
        }
    };

    const event = {
        id: "evt_msg_1",
        params: { chatId: "chat_1", messageId: "msg_1" },
        data: {
            data: () => ({
                senderId: "alice",
                senderName: "Alice",
                messageType: "voice",
                text: "Voice note (0:08)",
                memberUids: ["alice", "bob", "charlie", "dave"],
                deleted: false
            })
        }
    };

    const res1 = await handleMessageCreated({ db, messaging, FieldValue: FakeFieldValue, event });
    assert.equal(res1.sent, true);
    assert.deepEqual(sentPayloads[0].tokens, ["token_bob_dev1_abcdef"]);
    assert.equal(sentPayloads[0].data.type, "chat_message");
    assert.equal(sentPayloads[0].data.chatId, "chat_1");
    assert.equal(sentPayloads[0].data.messageId, "msg_1");
    assert.equal(sentPayloads[0].data.chatTitle, "Callify Team");
    assert.equal(sentPayloads[0].data.text, "Voice message");

    const res2 = await handleMessageCreated({ db, messaging, FieldValue: FakeFieldValue, event });
    assert.equal(res2.skipped, "duplicate_event");
    assert.equal(sentPayloads.length, 1);
});

test("buildMessagePreview formats media types cleanly", () => {
    assert.equal(buildMessagePreview({ messageType: "text", text: "Hello!" }), "Hello!");
    assert.equal(buildMessagePreview({ messageType: "voice", text: "" }), "Voice message");
    assert.equal(buildMessagePreview({ messageType: "image", text: "photo.jpg", mediaLabel: "photo.jpg" }), "Photo");
    assert.equal(buildMessagePreview({ messageType: "document", mediaLabel: "invoice.pdf" }), "Document: invoice.pdf");
});

test("Backend security: blocks unauthorized callers/senders, blocked users, and non-ringing/deleted events", async () => {
    const now = Date.now();
    const db = createFakeDb({
        "users/alice": { userId: "alice", displayName: "Alice" },
        "users/bob": { userId: "bob", displayName: "Bob", callNotificationsEnabled: true, notificationsEnabled: true },
        "users/bob/devices/dev1": { deviceId: "dev1", fcmToken: "token_bob_phone_123456" },
        "users/bob/blocked/mallory": { blockedUid: "mallory", displayName: "Mallory" },
        "chats/chat_sec": { chatType: "direct", title: "Alice & Bob", memberUids: ["alice", "bob"], mutedBy: [] },
        "calls/call_spoof": {
            callerId: "mallory",
            callerName: "Mallory",
            participantUids: ["alice", "bob"],
            callType: "voice",
            status: "ringing",
            createdAt: new Date(now - 500)
        },
        "calls/call_blocked": {
            callerId: "mallory",
            callerName: "Mallory",
            participantUids: ["mallory", "bob"],
            callType: "voice",
            status: "ringing",
            createdAt: new Date(now - 500)
        },
        "calls/call_ended_late": {
            callerId: "alice",
            callerName: "Alice",
            participantUids: ["alice", "bob"],
            callType: "voice",
            status: "ended",
            createdAt: new Date(now - 500)
        }
    });

    let pushCount = 0;
    const messaging = {
        async sendEachForMulticast(payload) {
            pushCount += 1;
            return { successCount: payload.tokens.length, failureCount: 0, responses: [{ success: true }] };
        }
    };

    // 1. Caller not in participantUids -> blocked
    const spoofRes = await handleCallCreated({
        db, messaging, FieldValue: FakeFieldValue, nowMs: now,
        event: {
            id: "evt_spoof",
            params: { callId: "call_spoof" },
            data: { ref: db.collection("calls").doc("call_spoof"), data: () => db.store.get("calls/call_spoof") }
        }
    });
    assert.equal(spoofRes.skipped, "unauthorized_caller");

    // 2. Blocked caller -> skipped (no tokens sent)
    const blockedRes = await handleCallCreated({
        db, messaging, FieldValue: FakeFieldValue, nowMs: now,
        event: {
            id: "evt_blocked",
            params: { callId: "call_blocked" },
            data: { ref: db.collection("calls").doc("call_blocked"), data: () => db.store.get("calls/call_blocked") }
        }
    });
    assert.equal(blockedRes.skipped, "no_tokens");

    // 3. Call already ended -> skipped
    const endedRes = await handleCallCreated({
        db, messaging, FieldValue: FakeFieldValue, nowMs: now,
        event: {
            id: "evt_ended",
            params: { callId: "call_ended_late" },
            data: { ref: db.collection("calls").doc("call_ended_late"), data: () => db.store.get("calls/call_ended_late") }
        }
    });
    assert.equal(endedRes.skipped, "status_not_ringing");

    // 4. Sender not a member of parent chat -> blocked
    const msgOutsider = await handleMessageCreated({
        db, messaging, FieldValue: FakeFieldValue, nowMs: now,
        event: {
            id: "evt_msg_outsider",
            params: { chatId: "chat_sec", messageId: "msg_o1" },
            data: {
                data: () => ({
                    senderId: "mallory",
                    senderName: "Mallory",
                    text: "Injected",
                    memberUids: ["mallory", "bob"],
                    deleted: false
                })
            }
        }
    });
    assert.equal(msgOutsider.skipped, "sender_not_in_chat");

    // 5. Soft-deleted message -> skipped
    const msgDeleted = await handleMessageCreated({
        db, messaging, FieldValue: FakeFieldValue, nowMs: now,
        event: {
            id: "evt_msg_deleted",
            params: { chatId: "chat_sec", messageId: "msg_del" },
            data: {
                data: () => ({
                    senderId: "alice",
                    senderName: "Alice",
                    text: "Secret",
                    memberUids: ["alice", "bob"],
                    deleted: true
                })
            }
        }
    });
    assert.equal(msgDeleted.skipped, "message_deleted");
    assert.equal(pushCount, 0);
});

test("Backend security: transient FCM errors do NOT delete valid device tokens", async () => {
    const now = Date.now();
    const db = createFakeDb({
        "users/bob": { userId: "bob", displayName: "Bob" },
        "users/bob/devices/dev_ok": { deviceId: "dev_ok", fcmToken: "token_bob_valid_1234567" },
        "calls/call_transient": {
            callerId: "alice",
            callerName: "Alice",
            participantUids: ["alice", "bob"],
            callType: "voice",
            status: "ringing",
            createdAt: new Date(now - 200)
        }
    });

    const messaging = {
        async sendEachForMulticast() {
            return {
                successCount: 0,
                failureCount: 1,
                responses: [{ success: false, error: { code: "messaging/internal-error" } }]
            };
        }
    };

    const res = await handleCallCreated({
        db, messaging, FieldValue: FakeFieldValue, nowMs: now,
        event: {
            id: "evt_transient",
            params: { callId: "call_transient" },
            data: { ref: db.collection("calls").doc("call_transient"), data: () => db.store.get("calls/call_transient") }
        }
    });
    assert.equal(res.cleanedCount, 0);
    assert.equal(db.store.has("users/bob/devices/dev_ok"), true);
});

