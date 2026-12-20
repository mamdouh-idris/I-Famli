const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const PARENT_UID = "parent_123";
const CHILD_UID = "child_456";
const STRANGER_UID = "stranger_789";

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

function validDevicePayload(parentUid, childUid, code, now) {
  return {
    parentUid,
    childUid,
    memberUids: [parentUid, childUid],
    pairingCode: code,
    childName: "يوسف",
    deviceModel: "Pixel 8",
    avatarColor: "TEAL",
    online: true,
    locked: false,
    lockMessage: "",
    ringing: false,
    batteryLevel: 82,
    charging: false,
    networkType: "WIFI",
    activeAppName: "حارس العائلة",
    liveRequested: false,
    liveActive: false,
    accessibilityEnabled: false,
    dailyLimitMinutes: 120,
    usedMinutesToday: 15,
    bedtimeEnabled: true,
    bedtimeStart: "21:30",
    bedtimeEnd: "07:00",
    lastSeenAt: now,
    createdAt: now,
    updatedAt: now,
  };
}

async function seedPairedDevice(parentUid = PARENT_UID, childUid = CHILD_UID, deviceId = "dev_1") {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("pairing_codes").doc("123456").set({
      code: "123456",
      parentUid,
      childName: "يوسف",
      used: true,
      childUid,
      deviceId,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("devices").doc(deviceId).set(validDevicePayload(parentUid, childUid, "123456", now));
  });
}

test("Users: owner CRUD succeeds, cross-user and unauthenticated denied", async () => {
  const now = new Date(Date.now() - 2000);
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const parentDb = testEnv.authenticatedContext(PARENT_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();

  await assertFails(unauthDb.collection("users").doc(PARENT_UID).get());
  await assertSucceeds(
    parentDb.collection("users").doc(PARENT_UID).set({
      userId: PARENT_UID,
      displayName: "أبو يوسف",
      role: "PARENT",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    parentDb.collection("users").doc(PARENT_UID).update({
      role: "CHILD",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(strangerDb.collection("users").doc(PARENT_UID).get());
  await assertFails(
    parentDb.collection("users").doc(PARENT_UID).update({
      role: "ADMIN",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Future timestamp rejected
  await assertFails(
    parentDb.collection("users").doc(PARENT_UID).update({
      role: "PARENT",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Atomic Pairing: parent creates code, child claims batch to create device, stranger blocked", async () => {
  const now = new Date(Date.now() - 2000);
  const parentDb = testEnv.authenticatedContext(PARENT_UID).firestore();
  const childDb = testEnv.authenticatedContext(CHILD_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();

  await assertSucceeds(
    parentDb.collection("pairing_codes").doc("654321").set({
      code: "654321",
      parentUid: PARENT_UID,
      childName: "مريم",
      used: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Unfiltered listing of pairing codes fails
  await assertFails(strangerDb.collection("pairing_codes").get());
  // Parent can list own pairing codes
  await assertSucceeds(
    parentDb.collection("pairing_codes").where("parentUid", "==", PARENT_UID).get()
  );

  // Child cannot create device without claiming code in same batch
  await assertFails(
    childDb.collection("devices").doc("dev_orphan").set(
      validDevicePayload(PARENT_UID, CHILD_UID, "654321", now)
    )
  );

  // Child atomically claims code + creates device
  const batch = childDb.batch();
  batch.update(childDb.collection("pairing_codes").doc("654321"), {
    used: true,
    childUid: CHILD_UID,
    deviceId: "dev_maryam",
    updatedAt: new Date(Date.now() - 1000),
  });
  batch.set(
    childDb.collection("devices").doc("dev_maryam"),
    validDevicePayload(PARENT_UID, CHILD_UID, "654321", now)
  );
  await assertSucceeds(batch.commit());

  // Cannot claim already used code again
  const batch2 = strangerDb.batch();
  batch2.update(strangerDb.collection("pairing_codes").doc("654321"), {
    used: true,
    childUid: STRANGER_UID,
    deviceId: "dev_evil",
    updatedAt: new Date(Date.now() - 500),
  });
  batch2.set(
    strangerDb.collection("devices").doc("dev_evil"),
    validDevicePayload(PARENT_UID, STRANGER_UID, "654321", now)
  );
  await assertFails(batch2.commit());
});

test("Device isolation, role-scoped updates, and query alignment", async () => {
  await seedPairedDevice();
  const parentDb = testEnv.authenticatedContext(PARENT_UID).firestore();
  const childDb = testEnv.authenticatedContext(CHILD_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const t = new Date(Date.now() - 1000);

  // Aligned queries succeed; unfiltered list fails
  await assertSucceeds(
    parentDb.collection("devices").where("memberUids", "array-contains", PARENT_UID).get()
  );
  await assertSucceeds(
    childDb.collection("devices").where("memberUids", "array-contains", CHILD_UID).get()
  );
  await assertFails(parentDb.collection("devices").get());
  await assertFails(strangerDb.collection("devices").doc("dev_1").get());

  // Parent updates lock & daily limit
  await assertSucceeds(
    parentDb.collection("devices").doc("dev_1").update({
      locked: true,
      lockMessage: "وقت المذاكرة يا بطل",
      dailyLimitMinutes: 90,
      updatedAt: t,
    })
  );
  // Parent cannot spoof child batteryLevel
  await assertFails(
    parentDb.collection("devices").doc("dev_1").update({
      batteryLevel: 12,
      updatedAt: t,
    })
  );

  // Child updates telemetry
  await assertSucceeds(
    childDb.collection("devices").doc("dev_1").update({
      batteryLevel: 77,
      charging: true,
      networkType: "WIFI",
      lastSeenAt: t,
      updatedAt: t,
    })
  );
  // Child cannot unlock device directly
  await assertFails(
    childDb.collection("devices").doc("dev_1").update({
      locked: false,
      updatedAt: t,
    })
  );
});

test("Live frames: child writes latest frame, parent reads, stranger denied", async () => {
  await seedPairedDevice();
  const parentDb = testEnv.authenticatedContext(PARENT_UID).firestore();
  const childDb = testEnv.authenticatedContext(CHILD_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const t = new Date(Date.now() - 1000);

  const framePayload = {
    parentUid: PARENT_UID,
    childUid: CHILD_UID,
    jpegBase64: "AAAAABBBBBCCCCCDDDDDEEEEEFFFFF",
    width: 360,
    height: 780,
    seq: 1,
    updatedAt: t,
  };

  // Parent cannot forge child screen frame
  await assertFails(
    parentDb.collection("devices").doc("dev_1").collection("live_frames").doc("latest").set(framePayload)
  );
  // Child writes valid live frame
  await assertSucceeds(
    childDb.collection("devices").doc("dev_1").collection("live_frames").doc("latest").set(framePayload)
  );
  // Parent reads frame
  await assertSucceeds(
    parentDb.collection("devices").doc("dev_1").collection("live_frames").doc("latest").get()
  );
  // Stranger denied
  await assertFails(
    strangerDb.collection("devices").doc("dev_1").collection("live_frames").doc("latest").get()
  );
});

test("Remote commands: parent creates, child executes once (terminal lock)", async () => {
  await seedPairedDevice();
  const parentDb = testEnv.authenticatedContext(PARENT_UID).firestore();
  const childDb = testEnv.authenticatedContext(CHILD_UID).firestore();
  const t = new Date(Date.now() - 1000);

  const cmdRef = parentDb.collection("devices").doc("dev_1").collection("commands").doc("cmd_1");
  await assertSucceeds(
    cmdRef.set({
      parentUid: PARENT_UID,
      childUid: CHILD_UID,
      memberUids: [PARENT_UID, CHILD_UID],
      type: "TAP",
      normX: 0.5,
      normY: 0.35,
      status: "PENDING",
      createdAt: t,
      updatedAt: t,
    })
  );

  // Aligned list query succeeds
  await assertSucceeds(
    childDb.collection("devices").doc("dev_1").collection("commands")
      .where("memberUids", "array-contains", CHILD_UID).get()
  );

  // Child marks EXECUTED
  await assertSucceeds(
    childDb.collection("devices").doc("dev_1").collection("commands").doc("cmd_1").update({
      status: "EXECUTED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cannot revert EXECUTED back to PENDING
  await assertFails(
    childDb.collection("devices").doc("dev_1").collection("commands").doc("cmd_1").update({
      status: "PENDING",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Apps rules: child reports app usage, parent toggles blocked", async () => {
  await seedPairedDevice();
  const parentDb = testEnv.authenticatedContext(PARENT_UID).firestore();
  const childDb = testEnv.authenticatedContext(CHILD_UID).firestore();
  const t = new Date(Date.now() - 1000);

  const appDoc = childDb.collection("devices").doc("dev_1").collection("apps").doc("youtube");
  await assertSucceeds(
    appDoc.set({
      parentUid: PARENT_UID,
      childUid: CHILD_UID,
      memberUids: [PARENT_UID, CHILD_UID],
      packageName: "com.google.android.youtube",
      appName: "YouTube",
      category: "VIDEO",
      minutesToday: 35,
      blocked: false,
      updatedAt: t,
    })
  );

  // Parent toggles blocked flag
  await assertSucceeds(
    parentDb.collection("devices").doc("dev_1").collection("apps").doc("youtube").update({
      blocked: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Child cannot unblock app
  await assertFails(
    childDb.collection("devices").doc("dev_1").collection("apps").doc("youtube").update({
      blocked: false,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});
