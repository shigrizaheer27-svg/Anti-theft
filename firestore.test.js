const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_101";
const BOB_UID = "bob_uid_202";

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

test("Unauthenticated user cannot read or write any user, device, or event docs", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("devices").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("security_events").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Intruder",
      premiumActive: false,
      premiumPlan: "free",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner can create and partially update UserSecurityProfile; ghost fields and cross-user access fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Guard",
      emergencyContactName: "Mom",
      emergencyContactPhone: "+15550199",
      recoveryEmail: "alice@example.com",
      lostPhoneMessage: "This phone is lost. Please call Mom.",
      recoveryInstructions: "Meet at nearest police station.",
      premiumActive: false,
      premiumPlan: "free",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      lostPhoneMessage: "Updated recovery message",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field (Shadow Update test)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject cross-user read or write
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      lostPhoneMessage: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can register, update location, and trigger remote ring on TrackedDevice", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  const deviceRef = aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("device_pixel_9");
  await assertSucceeds(
    deviceRef.set({
      userId: ALICE_UID,
      deviceName: "Alice Pixel 9",
      modelName: "Google Pixel 9",
      osVersion: "Android 15",
      batteryPercent: 86,
      charging: false,
      networkOnline: true,
      protectionActive: true,
      remoteRingRequested: false,
      lostModeEnabled: false,
      lostModeMessage: "",
      lastSeenAt: created,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Update with GPS coordinates + remote ring request
  await assertSucceeds(
    deviceRef.update({
      latitude: 37.421998,
      longitude: -122.084,
      accuracyMeters: 8.5,
      locationUpdatedAt: new Date(Date.now() - 2000),
      remoteRingRequested: true,
      remoteRingRequestedAt: new Date(Date.now() - 1000),
      lastSeenAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Owner list subcollection succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("devices").get());

  // Cross-user list, get, update rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("devices").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("devices").doc("device_pixel_9").update({
      remoteRingRequested: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Invalid latitude rejected
  await assertFails(
    deviceRef.update({
      latitude: 190.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // @DocumentId 'id' field in payload rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("device_2").set({
      id: "device_2",
      userId: ALICE_UID,
      deviceName: "Bad Device",
      modelName: "Model",
      osVersion: "15",
      batteryPercent: 50,
      charging: false,
      networkOnline: true,
      protectionActive: false,
      remoteRingRequested: false,
      lostModeEnabled: false,
      lostModeMessage: "",
      lastSeenAt: created,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("SecurityEventDoc is append-only for owner, rejects updates, and isolates across users", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 2000);

  const eventRef = aliceDb.collection("users").doc(ALICE_UID).collection("security_events").doc("evt_1");
  await assertSucceeds(
    eventRef.set({
      userId: ALICE_UID,
      deviceId: "device_pixel_9",
      eventType: "MOTION_ALARM",
      severity: "CRITICAL",
      title: "Motion Alarm Triggered",
      details: "Device moved above sensitivity threshold.",
      latitude: 37.421998,
      longitude: -122.084,
      createdAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("security_events").get());
  await assertFails(eventRef.update({ title: "Tampered" }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("security_events").get());
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("security_events").doc("evt_bad").set({
      userId: ALICE_UID,
      deviceId: "device_pixel_9",
      eventType: "MOTION_ALARM",
      severity: "CRITICAL",
      title: "Future event",
      details: "Clock skew attack",
      createdAt: new Date(Date.now() + 60000),
    })
  );
});
