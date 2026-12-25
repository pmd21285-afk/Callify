const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const SUPER_ADMIN_UID = "phone_super_admin_001";
const SUPER_ADMIN_PHONE = "+8801991718722";
const OLD_ADMIN_UID = "cL6QOGmI2UfrXw1paaIu2hOFLnX2";
const ALICE_UID = "alice_user_001";
const BOB_UID = "bob_user_002";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function nowPast() {
  return new Date(Date.now() - 2000);
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("directory").where("searchable", "==", true).get());
  await assertFails(unauth.collection("chats").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauth.collection("statuses").where("privacy", "==", "everyone").get());
  await assertFails(unauth.collection("platform_settings").doc("global").get());
});

test("User profile isolation and Super Admin moderation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { phone_number: SUPER_ADMIN_PHONE }).firestore();
  const ts = nowPast();

  // Owner creates valid profile (no @DocumentId id field)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Rahman",
      username: "alice_r",
      bio: "Hello Callify",
      language: "en",
      themeMode: "system",
      suspended: false,
      banned: false,
      presence: "online",
      lastSeenAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject profile creation with suspended=true or extra field
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      username: "bob_k",
      banned: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      id: BOB_UID,
      userId: BOB_UID,
      displayName: "Bob",
      username: "bob_k",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user read & list denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());

  // User cannot self-suspend or change role/banned
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      banned: true,
      updatedAt: nowPast(),
    })
  );

  // Super Admin can read, list, and moderate
  await assertSucceeds(superDb.collection("users").get());
  await assertSucceeds(
    superDb.collection("users").doc(ALICE_UID).update({
      suspended: true,
      updatedAt: nowPast(),
    })
  );
});

test("Super Admin exclusively controls admins, platform settings, and audit logs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { phone_number: "+8801700000001" }).firestore();
  const oldUidDb = testEnv.authenticatedContext(OLD_ADMIN_UID).firestore();
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { phone_number: SUPER_ADMIN_PHONE }).firestore();
  const ts = nowPast();

  // Old UID without verified +8801991718722 phone claim cannot act as Super Admin
  await assertFails(oldUidDb.collection("audit_logs").get());
  await assertFails(
    oldUidDb.collection("admins").doc(OLD_ADMIN_UID).set({
      adminUid: OLD_ADMIN_UID,
      grantedBy: OLD_ADMIN_UID,
      roleLabel: "Admin",
      createdAt: ts,
    })
  );

  // Ordinary user spoofing phoneHint in profile doc cannot become Super Admin
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      username: "alice_spoof",
      phoneHint: SUPER_ADMIN_PHONE,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(aliceDb.collection("audit_logs").get());

  // Ordinary user cannot appoint admins
  await assertFails(
    aliceDb.collection("admins").doc(ALICE_UID).set({
      adminUid: ALICE_UID,
      grantedBy: SUPER_ADMIN_UID,
      roleLabel: "Admin",
      createdAt: ts,
    })
  );

  // Super Admin can appoint admin
  await assertSucceeds(
    superDb.collection("admins").doc(ALICE_UID).set({
      adminUid: ALICE_UID,
      grantedBy: SUPER_ADMIN_UID,
      roleLabel: "Moderator",
      createdAt: ts,
    })
  );

  // Ordinary user cannot modify platform settings
  await assertFails(
    aliceDb.collection("platform_settings").doc("global").set({
      announcement: "Hacked",
      maintenanceMode: true,
      allowNewGroups: false,
      allowPublicChannels: false,
      maxUploadMb: 10,
      updatedBy: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Super Admin can update platform settings and signed-in users can read
  await assertSucceeds(
    superDb.collection("platform_settings").doc("global").set({
      announcement: "Welcome to Callify!",
      maintenanceMode: false,
      allowNewGroups: true,
      allowPublicChannels: true,
      maxUploadMb: 25,
      updatedBy: SUPER_ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("platform_settings").doc("global").get());

  // Audit logs: Super Admin can read/create; ordinary user cannot read; nobody can delete
  await assertSucceeds(
    superDb.collection("audit_logs").doc("log_1").set({
      actorUid: SUPER_ADMIN_UID,
      action: "appoint_admin",
      targetId: ALICE_UID,
      summary: "Appointed moderator",
      createdAt: ts,
    })
  );
  await assertSucceeds(superDb.collection("audit_logs").get());
  await assertFails(superDb.collection("audit_logs").doc("log_1").delete());
});

test("Chat, message, and typing access restricted to participants", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext("charlie_003").firestore();
  const ts = nowPast();

  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_1").set({
      chatType: "direct",
      title: "Alice & Bob",
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID],
      createdBy: ALICE_UID,
      lastMessageText: "",
      lastMessageSenderId: ALICE_UID,
      lastMessageAt: ts,
      mutedBy: [],
      archivedBy: [],
      disappearingHours: 0,
      wallpaperKey: "default",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Aligned query succeeds for member, unfiltered fails
  await assertSucceeds(
    bobDb.collection("chats").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(bobDb.collection("chats").get());
  await assertFails(charlieDb.collection("chats").doc("chat_1").get());

  // Message create & aligned list
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_1").collection("messages").doc("msg_1").set({
      chatId: "chat_1",
      senderId: ALICE_UID,
      senderName: "Alice",
      messageType: "text",
      text: "Assalamu Alaikum!",
      memberUids: [ALICE_UID, BOB_UID],
      forwarded: false,
      edited: false,
      deleted: false,
      starredBy: [],
      reactions: [],
      readBy: [ALICE_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_1").collection("messages")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(
    charlieDb.collection("chats").doc("chat_1").collection("messages").doc("msg_1").get()
  );
  await assertFails(
    charlieDb.collection("chats").doc("chat_1").collection("messages").get()
  );
  const charlieSnap = await assertSucceeds(
    charlieDb.collection("chats").doc("chat_1").collection("messages")
      .where("memberUids", "array-contains", "charlie_003").get()
  );
  if (!charlieSnap.empty) {
    throw new Error("Outsider must not receive any messages from another chat");
  }

  // Member reacts to message; outsider cannot
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_1").collection("messages").doc("msg_1").update({
      reactions: [`${BOB_UID}:👍`],
      updatedAt: nowPast(),
    })
  );
  await assertFails(
    charlieDb.collection("chats").doc("chat_1").collection("messages").doc("msg_1").update({
      reactions: ["charlie_003:👍"],
      updatedAt: nowPast(),
    })
  );
});

test("Statuses, Communities, Calls, and Reports aligned queries and bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { phone_number: SUPER_ADMIN_PHONE }).firestore();
  const ts = nowPast();
  const exp = new Date(Date.now() + 86400000);

  // Status
  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_1").set({
      ownerId: ALICE_UID,
      ownerName: "Alice",
      statusType: "text",
      content: "Good morning Callify!",
      bgHex: "#128C7E",
      privacy: "everyone",
      viewerUids: [],
      reactedBy: [],
      reactionCount: 0,
      expiresAt: exp,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("statuses").where("privacy", "==", "everyone").get());
  await assertFails(bobDb.collection("statuses").get());

  // Public community & post
  await assertSucceeds(
    aliceDb.collection("communities").doc("comm_1").set({
      kind: "channel",
      name: "Callify Tech",
      description: "Updates and tips",
      visibility: "public",
      ownerId: ALICE_UID,
      adminUids: [ALICE_UID],
      memberUids: [ALICE_UID],
      followerCount: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("communities").where("visibility", "==", "public").get());
  await assertSucceeds(
    bobDb.collection("communities").doc("comm_1").update({
      memberUids: [ALICE_UID, BOB_UID],
      followerCount: 2,
      updatedAt: nowPast(),
    })
  );

  // Call signaling
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      callerId: ALICE_UID,
      callerName: "Alice",
      calleeIds: [BOB_UID],
      participantUids: [ALICE_UID, BOB_UID],
      callType: "video",
      status: "ringing",
      durationSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").where("participantUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").update({
      status: "active",
      updatedAt: nowPast(),
    })
  );

  // Reports
  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_1").set({
      reporterId: ALICE_UID,
      targetUid: BOB_UID,
      targetType: "user",
      reason: "Spam messages",
      details: "Repeated unsolicited links",
      status: "open",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("reports").where("reporterId", "==", ALICE_UID).get());
  await assertFails(bobDb.collection("reports").doc("rep_1").get());
  await assertSucceeds(superDb.collection("reports").get());
  await assertSucceeds(
    superDb.collection("reports").doc("rep_1").update({
      status: "resolved",
      updatedAt: nowPast(),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("statuses").doc("st_future").set({
      ownerId: ALICE_UID,
      ownerName: "Alice",
      statusType: "text",
      content: "Future",
      privacy: "everyone",
      reactionCount: 0,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Verified Google email grants Super Admin; unverified or other emails denied", async () => {
  const googleAdminDb = testEnv.authenticatedContext("google_super_001", {
    email: "pmd21285@gmail.com",
    email_verified: true,
  }).firestore();
  const unverifiedDb = testEnv.authenticatedContext("google_unverified_001", {
    email: "pmd21285@gmail.com",
    email_verified: false,
  }).firestore();
  const otherGoogleDb = testEnv.authenticatedContext("google_other_001", {
    email: "random@example.com",
    email_verified: true,
  }).firestore();

  await assertSucceeds(googleAdminDb.collection("audit_logs").get());
  await assertSucceeds(googleAdminDb.collection("users").get());
  await assertFails(unverifiedDb.collection("audit_logs").get());
  await assertFails(otherGoogleDb.collection("audit_logs").get());
});

test("Directory phone lookup requires explicit phonePublicConsent and rejects oversized phoneDigits", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowPast();

  // Reject publishing phone/phoneDigits without explicit phonePublicConsent: true
  await assertFails(
    aliceDb.collection("directory").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Rahman",
      username: "alice_r",
      bio: "Hey there! I am using Callify.",
      phone: "+8801712345678",
      phoneDigits: "8801712345678",
      presence: "online",
      searchable: true,
      lastSeenAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Explicitly consented directory entry succeeds
  await assertSucceeds(
    aliceDb.collection("directory").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Rahman",
      username: "alice_r",
      bio: "Hey there! I am using Callify.",
      phonePublicConsent: true,
      phone: "+8801712345678",
      phoneDigits: "8801712345678",
      presence: "online",
      searchable: true,
      lastSeenAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Another signed-in user can search directory
  const snap = await assertSucceeds(
    bobDb.collection("directory").where("searchable", "==", true).get()
  );
  if (snap.empty) throw new Error("Expected Alice to be discoverable when searchable");

  // Bob cannot overwrite Alice's directory entry
  await assertFails(
    bobDb.collection("directory").doc(ALICE_UID).update({
      phone: "+8801999999999",
      phoneDigits: "8801999999999",
      updatedAt: nowPast(),
    })
  );

  // Oversized phoneDigits rejected
  await assertFails(
    aliceDb.collection("directory").doc(ALICE_UID).update({
      phoneDigits: "123456789012345678901234567890",
      updatedAt: nowPast(),
    })
  );

  // Revoking consent without clearing phone/phoneDigits fails
  await assertFails(
    aliceDb.collection("directory").doc(ALICE_UID).update({
      phonePublicConsent: false,
      updatedAt: nowPast(),
    })
  );

  // Revoking consent while clearing phone & phoneDigits succeeds
  await assertSucceeds(
    aliceDb.collection("directory").doc(ALICE_UID).update({
      phonePublicConsent: false,
      phone: "",
      phoneDigits: "",
      updatedAt: nowPast(),
    })
  );
});

test("Chat image/video media messages allow HTTPS URL for participants, reject non-HTTPS and outsider reads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext("charlie_003").firestore();
  const ts = nowPast();

  // Valid image message with Firebase Storage HTTPS URL
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_media").collection("messages").doc("img_1").set({
      chatId: "chat_media",
      senderId: ALICE_UID,
      senderName: "Alice",
      messageType: "image",
      text: "Check this photo",
      mediaLabel: "photo_1.jpg",
      mediaUrl: "https://firebasestorage.googleapis.com/v0/b/next-6ffe8.firebasestorage.app/o/chats%2Fchat_media%2Falice%2Fphoto_1.jpg?alt=media",
      storagePath: "chats/chat_media/alice_user_001/photo_1.jpg",
      mediaMime: "image/jpeg",
      mediaSizeBytes: 245000,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid video message with HTTPS URL
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_media").collection("messages").doc("vid_1").set({
      chatId: "chat_media",
      senderId: ALICE_UID,
      senderName: "Alice",
      messageType: "video",
      text: "Shared video",
      mediaLabel: "clip.mp4",
      mediaUrl: "https://firebasestorage.googleapis.com/v0/b/next-6ffe8.firebasestorage.app/o/chats%2Fchat_media%2Falice%2Fclip.mp4?alt=media",
      storagePath: "chats/chat_media/alice_user_001/clip.mp4",
      mediaMime: "video/mp4",
      mediaSizeBytes: 4200000,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Receiver (Bob) can read; outsider (Charlie) is denied
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_media").collection("messages").doc("img_1").get()
  );
  await assertFails(
    charlieDb.collection("chats").doc("chat_media").collection("messages").doc("img_1").get()
  );

  // Reject local content:// or non-HTTPS mediaUrl
  await assertFails(
    aliceDb.collection("chats").doc("chat_media").collection("messages").doc("bad_uri").set({
      chatId: "chat_media",
      senderId: ALICE_UID,
      senderName: "Alice",
      messageType: "image",
      text: "Bad local URI",
      mediaLabel: "photo.jpg",
      mediaUrl: "content://media/external/images/media/123",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("WebRTC call signaling allows caller offer, callee answer, and participant-only ICE candidates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext("charlie_003").firestore();
  const ts = nowPast();

  // Caller creates call
  await assertSucceeds(
    aliceDb.collection("calls").doc("rtc_1").set({
      callerId: ALICE_UID,
      callerName: "Alice",
      calleeIds: [BOB_UID],
      participantUids: [ALICE_UID, BOB_UID],
      callType: "video",
      status: "ringing",
      connectionState: "new",
      durationSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Caller writes SDP offer; callee cannot overwrite offer
  await assertSucceeds(
    aliceDb.collection("calls").doc("rtc_1").update({
      offerSdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      offerType: "offer",
      connectionState: "connecting",
      updatedAt: nowPast(),
    })
  );
  await assertFails(
    bobDb.collection("calls").doc("rtc_1").update({
      offerSdp: "spoofed",
      updatedAt: nowPast(),
    })
  );

  // Callee writes SDP answer & accepts; outsider denied
  await assertSucceeds(
    bobDb.collection("calls").doc("rtc_1").update({
      answerSdp: "v=0\r\no=- 456 2 IN IP4 127.0.0.1\r\n",
      answerType: "answer",
      status: "active",
      connectionState: "connecting",
      updatedAt: nowPast(),
    })
  );
  await assertFails(
    charlieDb.collection("calls").doc("rtc_1").get()
  );
  await assertFails(
    charlieDb.collection("calls").doc("rtc_1").update({
      status: "ended",
      updatedAt: nowPast(),
    })
  );

  // Caller adds callerCandidates; callee reads; callee cannot spoof callerCandidates
  await assertSucceeds(
    aliceDb.collection("calls").doc("rtc_1").collection("callerCandidates").doc("c1").set({
      callId: "rtc_1",
      senderUid: ALICE_UID,
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:1 1 UDP 2122252543 192.0.2.1 54321 typ host",
      participantUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("rtc_1").collection("callerCandidates")
      .where("participantUids", "array-contains", BOB_UID).get()
  );
  await assertFails(
    bobDb.collection("calls").doc("rtc_1").collection("callerCandidates").doc("spoof").set({
      callId: "rtc_1",
      senderUid: BOB_UID,
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:spoof",
      participantUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
    })
  );
  await assertFails(
    charlieDb.collection("calls").doc("rtc_1").collection("callerCandidates").doc("c1").get()
  );
  // Immutable candidates
  await assertFails(
    aliceDb.collection("calls").doc("rtc_1").collection("callerCandidates").doc("c1").update({
      candidate: "changed",
    })
  );

  // Callee adds calleeCandidates; caller reads
  await assertSucceeds(
    bobDb.collection("calls").doc("rtc_1").collection("calleeCandidates").doc("r1").set({
      callId: "rtc_1",
      senderUid: BOB_UID,
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:2 1 UDP 2122252543 192.0.2.2 54322 typ host",
      participantUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("calls").doc("rtc_1").collection("calleeCandidates")
      .where("participantUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    aliceDb.collection("calls").doc("rtc_1").collection("calleeCandidates").doc("spoof").set({
      callId: "rtc_1",
      senderUid: ALICE_UID,
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:spoof",
      participantUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
    })
  );
});

test("Multi-device FCM tokens allow owner read/list/write/update/delete and deny unauthenticated & cross-user access", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowPast();

  // Alice registers two devices (write)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_phone_1").set({
      deviceId: "dev_phone_1",
      fcmToken: "fcm_token_phone_1_abcdefghij",
      platform: "android",
      deviceModel: "Pixel 8",
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_tablet_2").set({
      deviceId: "dev_tablet_2",
      fcmToken: "fcm_token_tablet_2_abcdefghij",
      platform: "android",
      deviceModel: "Galaxy Tab",
      updatedAt: ts,
    })
  );

  // Alice reads & lists & refreshes (update) her own device tokens
  const phoneSnap = await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_phone_1").get()
  );
  if (!phoneSnap.exists) throw new Error("Expected owner to read own device token");
  const listSnap = await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").get()
  );
  if (listSnap.size !== 2) throw new Error(`Expected 2 devices, got ${listSnap.size}`);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_phone_1").update({
      fcmToken: "fcm_token_phone_1_refreshed_xyz",
      updatedAt: nowPast(),
    })
  );

  // Unauthenticated user cannot read, list, write, or delete device tokens
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_phone_1").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("devices").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_unauth").set({
      deviceId: "dev_unauth",
      fcmToken: "fcm_token_unauth_abcdefghij",
      updatedAt: ts,
    })
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_phone_1").delete());

  // Bob cannot read, list, write, update, or delete Alice's device tokens
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_phone_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("devices").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_bob_injected").set({
      deviceId: "dev_bob_injected",
      fcmToken: "fcm_token_bob_injected_abc",
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_phone_1").update({
      fcmToken: "fcm_token_hijacked_abcdefghij",
      updatedAt: nowPast(),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_phone_1").delete()
  );

  // Alice cannot write mismatched deviceId or short invalid token
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_phone_1").set({
      deviceId: "wrong_id",
      fcmToken: "fcm_token_phone_1_abcdefghij",
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_phone_1").set({
      deviceId: "dev_phone_1",
      fcmToken: "short",
      updatedAt: ts,
    })
  );

  // Alice logs out on phone 1: deletes only dev_phone_1 while dev_tablet_2 remains
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_phone_1").delete()
  );
  const tabletSnap = await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_tablet_2").get()
  );
  if (!tabletSnap.exists) throw new Error("Expected second device token to remain intact");
});

test("Backend security rules block spoofed callers/senders and enforce per-user call deletedBy", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext("charlie_003").firestore();
  const ts = nowPast();

  // Unauthenticated or spoofed callerId cannot create a call doc
  await assertFails(
    unauthDb.collection("calls").doc("call_unauth").set({
      callerId: ALICE_UID,
      callerName: "Alice",
      participantUids: [ALICE_UID, BOB_UID],
      callType: "voice",
      status: "ringing",
      durationSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    charlieDb.collection("calls").doc("call_spoof").set({
      callerId: ALICE_UID,
      callerName: "Alice",
      participantUids: [ALICE_UID, BOB_UID],
      callType: "voice",
      status: "ringing",
      durationSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Spoofed senderId cannot create a chat message
  await assertFails(
    charlieDb.collection("chats").doc("chat_sec").collection("messages").doc("msg_spoof").set({
      chatId: "chat_sec",
      senderId: ALICE_UID,
      senderName: "Alice",
      messageType: "text",
      text: "Spoofed message",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid call creation and per-user deletedBy
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_del_1").set({
      callerId: ALICE_UID,
      callerName: "Alice",
      calleeIds: [BOB_UID],
      participantUids: [ALICE_UID, BOB_UID],
      callType: "voice",
      status: "ended",
      durationSeconds: 42,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("call_del_1").update({
      deletedBy: [BOB_UID],
      updatedAt: nowPast(),
    })
  );
  await assertFails(
    charlieDb.collection("calls").doc("call_del_1").update({
      deletedBy: ["charlie_003"],
      updatedAt: nowPast(),
    })
  );
});

test("Zero-cost P2P media messages and mediaTransfers signaling enforce chat membership, SHA-256, MIME, size limits, and participant isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext("charlie_003").firestore();
  const ts = nowPast();
  const sha256 = "a".repeat(64);

  // Create chat between Alice and Bob
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_p2p").set({
      chatType: "direct",
      title: "Alice & Bob",
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID],
      createdBy: ALICE_UID,
      lastMessageText: "",
      lastMessageSenderId: ALICE_UID,
      lastMessageAt: ts,
      mutedBy: [],
      archivedBy: [],
      disappearingHours: 0,
      wallpaperKey: "default",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice creates P2P media message without HTTPS mediaUrl
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_p2p").collection("messages").doc("p2p_msg_1").set({
      chatId: "chat_p2p",
      senderId: ALICE_UID,
      senderName: "Alice",
      messageType: "image",
      text: "Photo (P2P)",
      mediaLabel: "photo_compressed.jpg",
      mediaMime: "image/jpeg",
      mediaSizeBytes: 185000,
      transferMode: "p2p_webrtc",
      transferStatus: "offering",
      transferId: "tr_1",
      mediaSha256: sha256,
      memberUids: [ALICE_UID, BOB_UID],
      readBy: [ALICE_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can mark transferStatus delivered on message; Charlie cannot
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_p2p").collection("messages").doc("p2p_msg_1").update({
      transferStatus: "delivered",
      updatedAt: nowPast(),
    })
  );
  await assertFails(
    charlieDb.collection("chats").doc("chat_p2p").collection("messages").doc("p2p_msg_1").update({
      transferStatus: "cancelled",
      updatedAt: nowPast(),
    })
  );

  // Alice creates valid mediaTransfers signaling record
  await assertSucceeds(
    aliceDb.collection("mediaTransfers").doc("tr_1").set({
      chatId: "chat_p2p",
      messageId: "p2p_msg_1",
      senderId: ALICE_UID,
      receiverId: BOB_UID,
      memberUids: [ALICE_UID, BOB_UID],
      mediaType: "image",
      fileName: "photo_compressed.jpg",
      mediaMime: "image/jpeg",
      mediaSizeBytes: 185000,
      mediaSha256: sha256,
      status: "offering",
      offerSdp: "v=0\r\no=- 1 2 IN IP4 127.0.0.1\r\n",
      offerType: "offer",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob queries his incoming transfers and writes SDP Answer; cannot spoof offerSdp or sha256
  await assertSucceeds(
    bobDb.collection("mediaTransfers").where("receiverId", "==", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("mediaTransfers").doc("tr_1").update({
      answerSdp: "v=0\r\no=- 2 2 IN IP4 127.0.0.1\r\n",
      answerType: "answer",
      status: "answered",
      updatedAt: nowPast(),
    })
  );
  await assertFails(
    bobDb.collection("mediaTransfers").doc("tr_1").update({
      offerSdp: "tampered",
      updatedAt: nowPast(),
    })
  );

  // Outsider Charlie cannot read, list, create, or inject ICE candidates
  await assertFails(charlieDb.collection("mediaTransfers").doc("tr_1").get());
  await assertFails(charlieDb.collection("mediaTransfers").get());
  await assertFails(
    charlieDb.collection("mediaTransfers").doc("tr_spoof").set({
      chatId: "chat_p2p",
      messageId: "p2p_msg_1",
      senderId: "charlie_003",
      receiverId: BOB_UID,
      memberUids: ["charlie_003", BOB_UID],
      mediaType: "image",
      fileName: "hack.jpg",
      mediaMime: "image/jpeg",
      mediaSizeBytes: 1024,
      mediaSha256: sha256,
      status: "offering",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject oversized image (>15MB) and disallowed MIME type
  await assertFails(
    aliceDb.collection("mediaTransfers").doc("tr_too_big").set({
      chatId: "chat_p2p",
      messageId: "p2p_msg_1",
      senderId: ALICE_UID,
      receiverId: BOB_UID,
      memberUids: [ALICE_UID, BOB_UID],
      mediaType: "image",
      fileName: "huge.jpg",
      mediaMime: "image/jpeg",
      mediaSizeBytes: 20 * 1024 * 1024,
      mediaSha256: sha256,
      status: "offering",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("mediaTransfers").doc("tr_bad_mime").set({
      chatId: "chat_p2p",
      messageId: "p2p_msg_1",
      senderId: ALICE_UID,
      receiverId: BOB_UID,
      memberUids: [ALICE_UID, BOB_UID],
      mediaType: "image",
      fileName: "script.exe",
      mediaMime: "application/x-msdownload",
      mediaSizeBytes: 1024,
      mediaSha256: sha256,
      status: "offering",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid ICE candidate exchange between Alice and Bob; Charlie denied
  await assertSucceeds(
    aliceDb.collection("mediaTransfers").doc("tr_1").collection("callerCandidates").doc("c1").set({
      transferId: "tr_1",
      senderUid: ALICE_UID,
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:1 1 UDP 2122252543 192.0.2.1 54321 typ host",
      participantUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("mediaTransfers").doc("tr_1").collection("calleeCandidates").doc("r1").set({
      transferId: "tr_1",
      senderUid: BOB_UID,
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:2 1 UDP 2122252543 192.0.2.2 54322 typ host",
      participantUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
    })
  );
  await assertFails(
    charlieDb.collection("mediaTransfers").doc("tr_1").collection("callerCandidates").doc("c1").get()
  );
});

test("Message deliveredBy receipts, call_event messages, and caller callType/participant upgrades", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext("charlie_003").firestore();
  const ts = nowPast();

  await assertSucceeds(
    aliceDb.collection("chats").doc("dm_ab").set({
      chatType: "direct",
      title: "Alice & Bob",
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID],
      createdBy: ALICE_UID,
      lastMessageText: "",
      lastMessageSenderId: ALICE_UID,
      lastMessageAt: ts,
      mutedBy: [],
      archivedBy: [],
      disappearingHours: 0,
      wallpaperKey: "default",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice creates a call_event message with deliveredBy: []
  await assertSucceeds(
    aliceDb.collection("chats").doc("dm_ab").collection("messages").doc("call_evt_1").set({
      chatId: "dm_ab",
      senderId: ALICE_UID,
      senderName: "Alice",
      messageType: "call_event",
      text: "Voice call • No answer",
      mediaLabel: "voice",
      mediaDurationSec: 0,
      forwarded: false,
      edited: false,
      deleted: false,
      starredBy: [],
      reactions: [],
      deliveredBy: [],
      readBy: [ALICE_UID],
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob (member) can mark deliveredBy and readBy; Charlie (outsider) cannot
  await assertSucceeds(
    bobDb.collection("chats").doc("dm_ab").collection("messages").doc("call_evt_1").update({
      deliveredBy: [BOB_UID],
      updatedAt: nowPast(),
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc("dm_ab").collection("messages").doc("call_evt_1").update({
      readBy: [ALICE_UID, BOB_UID],
      updatedAt: nowPast(),
    })
  );
  await assertFails(
    charlieDb.collection("chats").doc("dm_ab").collection("messages").doc("call_evt_1").update({
      deliveredBy: ["charlie_003"],
      updatedAt: nowPast(),
    })
  );

  // Caller can upgrade voice call to group_video and add participant; receiver cannot change participantUids
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_up_1").set({
      callerId: ALICE_UID,
      callerName: "Alice",
      calleeIds: [BOB_UID],
      participantUids: [ALICE_UID, BOB_UID],
      callType: "voice",
      status: "ringing",
      durationSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_up_1").update({
      calleeIds: [BOB_UID, "charlie_003"],
      participantUids: [ALICE_UID, BOB_UID, "charlie_003"],
      callType: "group_video",
      updatedAt: nowPast(),
    })
  );
  await assertFails(
    bobDb.collection("calls").doc("call_up_1").update({
      participantUids: [ALICE_UID, BOB_UID],
      updatedAt: nowPast(),
    })
  );
});

test("Private user email isolation, directory email rejection, usernames schema, and read-only app_updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowPast();

  // Alice creates her private profile without email/gmail fields
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Rahman",
      username: "alice_r",
      bio: "Hello Callify",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob cannot get or list Alice's private /users/{uid} document
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());

  // Directory rejects explicit email/gmail field
  await assertFails(
    aliceDb.collection("directory").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Rahman",
      username: "alice_r",
      email: "alice@gmail.com",
      searchable: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Directory rejects email embedded in username, displayName, or bio
  await assertFails(
    aliceDb.collection("directory").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Rahman",
      username: "alice@gmail.com",
      searchable: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("directory").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice alice@gmail.com",
      username: "alice_r",
      searchable: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("directory").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Rahman",
      username: "alice_r",
      bio: "Mail me at alice@gmail.com",
      searchable: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Clean public directory entry succeeds
  await assertSucceeds(
    aliceDb.collection("directory").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Rahman",
      username: "alice_r",
      bio: "Callify member",
      searchable: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Usernames reservation allows only ['uid', 'createdAt'] and blocks email / '@' handles
  await assertSucceeds(
    aliceDb.collection("usernames").doc("alice_r").set({
      uid: ALICE_UID,
      createdAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("usernames").doc("alice_r2").set({
      uid: ALICE_UID,
      username: "alice_r2",
      createdAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("usernames").doc("alice@gmail.com").set({
      uid: ALICE_UID,
      createdAt: ts,
    })
  );
  await assertFails(bobDb.collection("usernames").get());

  // app_updates/latest is readable by signed-in clients, not listable, writable ONLY by verified Super Admin with valid HTTPS + SHA-256
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { phone_number: SUPER_ADMIN_PHONE }).firestore();
  const validSha = "a".repeat(64);
  const validManifest = {
    versionCode: 5,
    versionName: "1.5.3",
    title: "Callify 1.5.3 Update",
    releaseDate: "2026-12-26",
    releaseNotes: ["Smart update alerts"],
    fullApkUrl: "https://releases.callify-app.org/v1.5.3/Callify_v1.5.3.apk",
    fullApkSha256: validSha,
    fullApkSizeBytes: 81000000,
    deltaUpdates: [],
    isMandatory: false,
  };

  // Normal user cannot write
  await assertFails(
    aliceDb.collection("app_updates").doc("latest").set(validManifest)
  );
  // Super Admin cannot publish HTTP URL
  await assertFails(
    superDb.collection("app_updates").doc("latest").set({
      ...validManifest,
      fullApkUrl: "http://releases.callify-app.org/v1.5.3/Callify_v1.5.3.apk",
    })
  );
  // Super Admin cannot publish placeholder URL
  await assertFails(
    superDb.collection("app_updates").doc("latest").set({
      ...validManifest,
      fullApkUrl: "https://example.com/Callify_v1.5.3.apk",
    })
  );
  // Super Admin cannot publish malformed SHA-256
  await assertFails(
    superDb.collection("app_updates").doc("latest").set({
      ...validManifest,
      fullApkSha256: "short_sha",
    })
  );
  // Super Admin CAN publish valid HTTPS + SHA-256 manifest
  await assertSucceeds(
    superDb.collection("app_updates").doc("latest").set(validManifest)
  );
  // Signed-in client can read app_updates/latest but cannot list or delete
  await assertSucceeds(bobDb.collection("app_updates").doc("latest").get());
  await assertFails(bobDb.collection("app_updates").get());
  await assertFails(superDb.collection("app_updates").doc("latest").delete());
});

test("Hardening: non-searchable directory isolation, @username search without phone PII, and phoneDigits query blocking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { phone_number: SUPER_ADMIN_PHONE }).firestore();
  const ts = nowPast();

  // Alice creates a searchable public profile WITHOUT phone consent (default safe state)
  await assertSucceeds(
    aliceDb.collection("directory").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Private",
      username: "alice_priv",
      bio: "Find me by @alice_priv",
      phonePublicConsent: false,
      phone: "",
      phoneDigits: "",
      searchable: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Username lookup works for Bob while phone remains empty
  const byUsername = await assertSucceeds(
    bobDb.collection("directory").where("searchable", "==", true).where("username", "==", "alice_priv").get()
  );
  if (byUsername.size !== 1 || byUsername.docs[0].data().phone !== "") {
    throw new Error("Expected username search to succeed without exposing any phone number");
  }

  // PhoneDigits query for Alice returns empty
  const byDigits = await assertSucceeds(
    bobDb.collection("directory").where("searchable", "==", true).where("phoneDigits", "==", "8801712345678").get()
  );
  if (!byDigits.empty) {
    throw new Error("Unconsented user must not match phoneDigits query");
  }

  // Alice disables searchability: Bob can neither get nor list Alice's hidden directory doc
  await assertSucceeds(
    aliceDb.collection("directory").doc(ALICE_UID).update({
      searchable: false,
      updatedAt: nowPast(),
    })
  );
  await assertFails(bobDb.collection("directory").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("directory").get());
  // Owner & Super Admin can still read
  await assertSucceeds(aliceDb.collection("directory").doc(ALICE_UID).get());
  await assertSucceeds(superDb.collection("directory").doc(ALICE_UID).get());

  // Email-formatted string in phone rejected even with consent=true
  await assertFails(
    aliceDb.collection("directory").doc(ALICE_UID).update({
      phonePublicConsent: true,
      phone: "alice@gmail.com",
      phoneDigits: "",
      updatedAt: nowPast(),
    })
  );
});

test("Hardening: full CRUD & query matrix for admins, users, usernames, app_updates, private statuses, and private communities", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const modUid = "mod_user_004";
  const modDb = testEnv.authenticatedContext(modUid).firestore();
  const superEmailDb = testEnv.authenticatedContext("google_super_case", {
    email: "PMD21285@GMAIL.COM",
    email_verified: true,
  }).firestore();
  const ts = nowPast();

  // Case-insensitive verified Super Admin email works for appointing moderator & publishing updates
  await assertSucceeds(
    superEmailDb.collection("admins").doc(modUid).set({
      adminUid: modUid,
      grantedBy: "google_super_case",
      roleLabel: "Moderator",
      createdAt: ts,
    })
  );
  await assertFails(
    superEmailDb.collection("users").doc(modUid).set({
      userId: modUid,
      displayName: "Moderator",
      username: "mod_u",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Create Alice & Moderator user profiles by owners, and test owner update of phonePublicConsent
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      username: "alice_mat",
      phonePublicConsent: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      phoneHint: "+8801711111111",
      phonePublicConsent: true,
      updatedAt: nowPast(),
    })
  );
  await assertSucceeds(
    modDb.collection("users").doc(modUid).set({
      userId: modUid,
      displayName: "Moderator",
      username: "mod_mat",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Appointed Moderator (NOT Super Admin) privileges check:
  // Can read/list users and moderate ordinary users, CANNOT suspend/ban self or another admin, CANNOT appoint/delete admins, CANNOT publish app_updates
  await assertSucceeds(modDb.collection("users").doc(ALICE_UID).update({ suspended: true, updatedAt: nowPast() }));
  await assertFails(modDb.collection("users").doc(modUid).update({ suspended: true, updatedAt: nowPast() }));
  await assertFails(
    modDb.collection("admins").doc(BOB_UID).set({
      adminUid: BOB_UID,
      grantedBy: modUid,
      roleLabel: "Escalated",
      createdAt: ts,
    })
  );
  await assertFails(modDb.collection("admins").doc(modUid).delete());
  await assertFails(modDb.collection("admins").doc(modUid).update({ roleLabel: "Super" }));
  await assertFails(
    modDb.collection("app_updates").doc("latest").set({
      versionCode: 9,
      versionName: "9.9.9",
      fullApkUrl: "https://releases.callify-app.org/v9/app.apk",
      fullApkSha256: "b".repeat(64),
      fullApkSizeBytes: 50000000,
    })
  );
  // Appointed moderator can read own admin doc, cannot read audit_logs (Super Admin only)
  await assertSucceeds(modDb.collection("admins").doc(modUid).get());
  await assertFails(aliceDb.collection("admins").doc(modUid).get());
  await assertFails(aliceDb.collection("admins").get());
  await assertFails(modDb.collection("audit_logs").get());

  // User delete strictly Super Admin only
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).delete());
  await assertFails(modDb.collection("users").doc(ALICE_UID).delete());
  await assertSucceeds(superEmailDb.collection("users").doc(ALICE_UID).delete());

  // Unauthenticated cannot read app_updates/latest or write usernames
  await assertFails(unauthDb.collection("app_updates").doc("latest").get());
  await assertFails(unauthDb.collection("usernames").doc("alice_u").get());

  // Usernames: Bob cannot update or delete Alice's reservation
  await assertSucceeds(aliceDb.collection("usernames").doc("alice_mat").set({ uid: ALICE_UID, createdAt: ts }));
  await assertFails(aliceDb.collection("usernames").doc("alice_mat").update({ uid: BOB_UID }));
  await assertFails(bobDb.collection("usernames").doc("alice_mat").delete());

  // Private status ('contacts') cannot be reacted/updated by stranger Bob
  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_priv").set({
      ownerId: ALICE_UID,
      ownerName: "Alice",
      statusType: "text",
      content: "Contacts only",
      privacy: "contacts",
      reactionCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("statuses").doc("st_priv").get());
  await assertFails(
    bobDb.collection("statuses").doc("st_priv").update({
      reactedBy: [BOB_UID],
      reactionCount: 1,
      updatedAt: nowPast(),
    })
  );

  // Private community blocks outsider post create and update
  await assertSucceeds(
    aliceDb.collection("communities").doc("comm_priv").set({
      kind: "community",
      name: "Private Guild",
      visibility: "private",
      ownerId: ALICE_UID,
      adminUids: [ALICE_UID],
      memberUids: [ALICE_UID],
      followerCount: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("communities").doc("comm_priv").collection("posts").doc("post_hack").set({
      communityId: "comm_priv",
      authorId: BOB_UID,
      authorName: "Bob",
      content: "Injected post",
      visibility: "public",
      memberUids: [BOB_UID],
      reactionCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("communities").doc("comm_priv").collection("posts").doc("post_real").set({
      communityId: "comm_priv",
      authorId: ALICE_UID,
      authorName: "Alice",
      content: "Member update",
      visibility: "private",
      memberUids: [ALICE_UID],
      reactionCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("communities").doc("comm_priv").collection("posts").doc("post_real").update({
      reactedBy: [BOB_UID],
      reactionCount: 1,
      updatedAt: nowPast(),
    })
  );

  // Full 42-field UserProfile create & update stays well under expression budget
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob Full Profile",
      username: "bob_full",
      bio: "Testing full schema",
      photoUrl: "",
      phoneHint: "",
      phonePublicConsent: false,
      language: "en",
      themeMode: "dark",
      lastSeenPrivacy: "contacts",
      onlineStatusPrivacy: "nobody",
      profilePhotoPrivacy: "everyone",
      aboutPrivacy: "contacts",
      callPrivacy: "everyone",
      readReceiptsEnabled: true,
      twoStepEnabled: false,
      passkeyEnabled: false,
      appLockEnabled: false,
      notificationsEnabled: true,
      groupNotificationsEnabled: true,
      callNotificationsEnabled: true,
      vibrationEnabled: true,
      callVibrationEnabled: true,
      popupNotificationsEnabled: false,
      muteAllNotifications: false,
      callRingtone: "Default",
      enterToSend: false,
      mediaVisibility: true,
      chatTheme: "gold",
      appTheme: "gold",
      fontSize: "normal",
      autoDownloadPhotos: true,
      autoDownloadVideos: false,
      autoDownloadDocs: false,
      dataSaverEnabled: false,
      lowDataCallsEnabled: false,
      mutedStatusOwners: [],
      disappearingDefaultHours: 24,
      suspended: false,
      banned: false,
      presence: "online",
      lastBackupAt: ts,
      lastSeenAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).update({
      displayName: "Bob Updated",
      phoneHint: "+8801722222222",
      phonePublicConsent: true,
      language: "bn",
      updatedAt: nowPast(),
    })
  );

  // platform_settings: non-admin cannot list or delete; super admin cannot delete
  await assertFails(bobDb.collection("platform_settings").get());
  await assertSucceeds(superEmailDb.collection("platform_settings").get());
  await assertFails(superEmailDb.collection("platform_settings").doc("global").delete());

  // chats: outsider cannot update/delete; creator can update/delete
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_matrix").set({
      chatType: "group",
      title: "Matrix Group",
      memberUids: [BOB_UID, modUid],
      adminUids: [BOB_UID],
      createdBy: BOB_UID,
      lastMessageText: "",
      lastMessageSenderId: BOB_UID,
      lastMessageAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  const charlieDb = testEnv.authenticatedContext("charlie_matrix").firestore();
  await assertFails(
    charlieDb.collection("chats").doc("chat_matrix").update({
      title: "Hijacked",
      updatedAt: nowPast(),
    })
  );
  await assertFails(modDb.collection("chats").doc("chat_matrix").delete());
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_matrix").update({
      title: "Matrix Group Updated",
      updatedAt: nowPast(),
    })
  );
  await assertSucceeds(bobDb.collection("chats").doc("chat_matrix").delete());
});




