/**
 * Callify Firebase Cloud Functions (Node.js)
 * Server-side FCM Push Notification Sender using Firebase Admin SDK.
 *
 * NOTE: Deploying Firebase Cloud Functions requires the Firebase Blaze (Pay-as-you-go) plan
 * because Cloud Build / Artifact Registry and outbound Google API triggers are gated on Spark.
 */

const { onDocumentCreated, onDocumentUpdated } = require("firebase-functions/v2/firestore");
const admin = require("firebase-admin");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const {
    DEFAULT_DATABASE_ID,
    handleCallCreated,
    handleCallUpdated,
    handleMessageCreated
} = require("./pushHandlers");

admin.initializeApp();
const db = getFirestore(DEFAULT_DATABASE_ID);
const messaging = admin.messaging();

/**
 * Trigger 1: Incoming Voice / Video / Group Call Push
 */
exports.sendCallPushNotification = onDocumentCreated(
    {
        document: "calls/{callId}",
        database: DEFAULT_DATABASE_ID
    },
    async (event) => {
        const result = await handleCallCreated({ db, messaging, FieldValue, event });
        console.log("sendCallPushNotification:", JSON.stringify(result));
        return result;
    }
);

/**
 * Trigger 2: Stop Ringing / Dismiss Notification when Call Ends, Rejects, Misses, or is Answered
 */
exports.sendCallStatePushNotification = onDocumentUpdated(
    {
        document: "calls/{callId}",
        database: DEFAULT_DATABASE_ID
    },
    async (event) => {
        const result = await handleCallUpdated({ db, messaging, FieldValue, event });
        console.log("sendCallStatePushNotification:", JSON.stringify(result));
        return result;
    }
);

/**
 * Trigger 3: Incoming Direct / Group Message Push
 */
exports.sendMessagePushNotification = onDocumentCreated(
    {
        document: "chats/{chatId}/messages/{messageId}",
        database: DEFAULT_DATABASE_ID
    },
    async (event) => {
        const result = await handleMessageCreated({ db, messaging, FieldValue, event });
        console.log("sendMessagePushNotification:", JSON.stringify(result));
        return result;
    }
);
