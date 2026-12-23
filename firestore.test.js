const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_1";
const BOB_UID = "bob_uid_2";
const EVE_UID = "eve_uid_3";
const ALICE_NUM = "482910";
const BOB_NUM = "739204";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("numberRegistry").doc(ALICE_NUM).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauth.collection("calls").where("participantUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    unauth.collection("conversations").where("participantUids", "array-contains", ALICE_UID).get()
  );
});

test("User profile isolation and strict schema validation", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      sixDigitId: ALICE_NUM,
      themeMode: "system",
      dynamicBlur: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read or modify Alice's private profile
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: new Date(Date.now() - 500) })
  );

  // Alice cannot inject ghost field or tamper createdAt
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("6-digit number registry allows public lookup by number but blocks hijacking and scraping", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    alice.collection("numberRegistry").doc(ALICE_NUM).set({
      sixDigitId: ALICE_NUM,
      ownerUid: ALICE_UID,
      displayName: "Alice",
      onlineStatus: "online",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Invalid non-6-digit ID rejected
  await assertFails(
    alice.collection("numberRegistry").doc("12345").set({
      sixDigitId: "12345",
      ownerUid: ALICE_UID,
      displayName: "Alice",
      onlineStatus: "online",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can look up Alice by exact 6-digit doc
  await assertSucceeds(bob.collection("numberRegistry").doc(ALICE_NUM).get());

  // Bob cannot list all registered numbers
  await assertFails(bob.collection("numberRegistry").get());

  // Bob cannot overwrite or delete Alice's claimed number
  await assertFails(
    bob.collection("numberRegistry").doc(ALICE_NUM).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bob.collection("numberRegistry").doc(ALICE_NUM).delete());
});

test("Contacts and callHistory subcollections enforce owner-only access", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("contacts").doc(BOB_NUM).set({
      contactNumber: BOB_NUM,
      contactUid: BOB_UID,
      nickname: "Bob",
      favorite: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("contacts").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("contacts").get());

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("callHistory").doc("hist_1").set({
      peerNumber: BOB_NUM,
      peerUid: BOB_UID,
      peerName: "Bob",
      direction: "outgoing",
      callType: "video",
      durationSeconds: 45,
      createdAt: now,
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("callHistory").get());
});

test("WebRTC call signaling enforces participant membership, callee existence, and terminal state locking", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const eve = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Seed Bob in numberRegistry
  await assertSucceeds(
    bob.collection("numberRegistry").doc(BOB_NUM).set({
      sixDigitId: BOB_NUM,
      ownerUid: BOB_UID,
      displayName: "Bob",
      onlineStatus: "online",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice starts a call to Bob
  await assertSucceeds(
    alice.collection("calls").doc("call_1").set({
      callerUid: ALICE_UID,
      callerNumber: ALICE_NUM,
      callerName: "Alice",
      calleeUid: BOB_UID,
      calleeNumber: BOB_NUM,
      calleeName: "Bob",
      participantUids: [ALICE_UID, BOB_UID],
      callType: "audio",
      status: "ringing",
      sdpOffer: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Spoofing calleeUid that does not match numberRegistry/{calleeNumber}.ownerUid is rejected
  await assertFails(
    alice.collection("calls").doc("call_spoof").set({
      callerUid: ALICE_UID,
      callerNumber: ALICE_NUM,
      callerName: "Alice",
      calleeUid: EVE_UID,
      calleeNumber: BOB_NUM,
      calleeName: "Bob",
      participantUids: [ALICE_UID, EVE_UID],
      callType: "audio",
      status: "ringing",
      sdpOffer: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered participant query succeeds; unfiltered query fails
  await assertSucceeds(
    bob.collection("calls").where("participantUids", "array-contains", BOB_UID).get()
  );
  await assertFails(bob.collection("calls").get());
  await assertFails(eve.collection("calls").doc("call_1").get());

  // Callee answers
  await assertSucceeds(
    bob.collection("calls").doc("call_1").update({
      status: "connected",
      sdpAnswer: "v=0\r\no=- 456 2 IN IP4 127.0.0.1\r\n",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // ICE candidate exchange
  await assertSucceeds(
    alice.collection("calls").doc("call_1").collection("candidates").doc("ice_1").set({
      senderUid: ALICE_UID,
      participantUids: [ALICE_UID, BOB_UID],
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:1 1 UDP 2122252543 192.168.1.2 50000 typ host",
      createdAt: new Date(Date.now() - 800),
    })
  );
  await assertFails(
    eve.collection("calls").doc("call_1").collection("candidates").doc("ice_eve").set({
      senderUid: EVE_UID,
      participantUids: [ALICE_UID, BOB_UID],
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:evil",
      createdAt: new Date(Date.now() - 800),
    })
  );

  // End call and verify terminal state lock
  await assertSucceeds(
    alice.collection("calls").doc("call_1").update({
      status: "ended",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bob.collection("calls").doc("call_1").update({
      status: "connected",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Direct messaging threads and messages enforce participant isolation", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const eve = testEnv.authenticatedContext(EVE_UID).firestore();
  const convId = `${ALICE_UID}_${BOB_UID}`;
  const now = new Date(Date.now() - 2000);

  // Before the first message, participants may check non-existent convId; outsiders cannot.
  await assertSucceeds(alice.collection("conversations").doc(convId).get());
  await assertFails(eve.collection("conversations").doc(convId).get());

  await assertSucceeds(
    alice.collection("conversations").doc(convId).set({
      participantUids: [ALICE_UID, BOB_UID],
      participantAUid: ALICE_UID,
      participantANumber: ALICE_NUM,
      participantAName: "Alice",
      participantBUid: BOB_UID,
      participantBNumber: BOB_NUM,
      participantBName: "Bob",
      lastMessageText: "Halo Bob!",
      lastSenderUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    alice.collection("conversations").doc(convId).collection("messages").doc("msg_1").set({
      senderUid: ALICE_UID,
      senderNumber: ALICE_NUM,
      recipientUid: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      text: "Halo Bob!",
      messageType: "text",
      createdAt: now,
    })
  );

  await assertSucceeds(
    bob.collection("conversations").doc(convId).collection("messages")
      .where("participantUids", "array-contains", BOB_UID)
      .get()
  );

  await assertFails(eve.collection("conversations").doc(convId).get());
  await assertFails(
    eve.collection("conversations").doc(convId).collection("messages")
      .where("participantUids", "array-contains", EVE_UID)
      .get()
  );
});
