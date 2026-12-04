const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("notes").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_1").set({
      userId: ALICE_UID,
      title: "Hack",
      content: "",
      category: "GENERAL",
      pinned: false,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("vault").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("devices").get());
});

test("Cross-user isolation: Alice cannot read, create, update, or delete Bob's records", async () => {
  const past = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).collection("notes").doc("bob_note").set({
      userId: BOB_UID,
      title: "Bob Note",
      content: "Secret",
      category: "GENERAL",
      pinned: false,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("users").doc(BOB_UID).collection("tasks").doc("bob_task").set({
      userId: BOB_UID,
      title: "Bob Task",
      priority: "HIGH",
      completed: false,
      createdAt: past,
      updatedAt: past,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("notes").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("notes").doc("bob_note").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("notes").doc("bob_note").update({
      pinned: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("notes").doc("bob_note").delete());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("tasks").doc("bob_task").update({
      completed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Notes: valid Kotlin create, list, partial update, pin toggle, delete & negative guards", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Empty list query succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("notes").get());

  // Valid create (no @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_1").set({
      userId: ALICE_UID,
      title: "ملاحظة سحابية",
      content: "مزامنة فورية على أندرويد",
      category: "SYSTEM",
      pinned: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial pin toggle
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_1").update({
      pinned: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Full edit update preserving createdAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_1").update({
      title: "ملاحظة محدثة",
      content: "تم التحديث بنجاح",
      category: "WORK",
      pinned: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_1").update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Reject ghost field / @DocumentId `id` field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_2").set({
      id: "note_2",
      userId: ALICE_UID,
      title: "Bad ID Field",
      content: "",
      category: "GENERAL",
      pinned: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_future").set({
      userId: ALICE_UID,
      title: "Future",
      content: "",
      category: "GENERAL",
      pinned: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject invalid category
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_cat").set({
      userId: ALICE_UID,
      title: "Invalid Cat",
      content: "",
      category: "ADMIN",
      pinned: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_1").delete());
});

test("Tasks: valid Kotlin create (with and without optional notes), toggle, edit, and bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Without optional notes key (Kotlin .filterValues { it != null })
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").set({
      userId: ALICE_UID,
      title: "مراجعة المزامنة",
      priority: "HIGH",
      completed: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // With optional notes key
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_2").set({
      userId: ALICE_UID,
      title: "نسخ احتياطي",
      notes: "تفعيل المزامنة التلقائية",
      priority: "MEDIUM",
      completed: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Toggle completed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").update({
      completed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject explicit null optional notes
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_null").set({
      userId: ALICE_UID,
      title: "Null Notes",
      notes: null,
      priority: "LOW",
      completed: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").delete());
});

test("Vault & Devices: valid Kotlin payloads, updates, and numeric bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vault").doc("v_1").set({
      userId: ALICE_UID,
      label: "رابط العمل",
      value: "https://developer.android.com",
      kind: "LINK",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vault").doc("v_1").update({
      label: "رابط محدث",
      value: "https://firebase.google.com",
      kind: "LINK",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Devices telemetry create & update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_pixel_01").set({
      userId: ALICE_UID,
      deviceName: "Google Pixel 9",
      androidVersion: "Android 15 (API 35)",
      batteryPercent: 87,
      freeStorageMb: 42000,
      freeRamMb: 4096,
      networkType: "Wi-Fi",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_pixel_01").update({
      deviceName: "Google Pixel 9",
      androidVersion: "Android 15 (API 35)",
      batteryPercent: 84,
      freeStorageMb: 41950,
      freeRamMb: 3900,
      networkType: "Wi-Fi",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject out-of-range battery percent
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_bad").set({
      userId: ALICE_UID,
      deviceName: "Bad Device",
      androidVersion: "Android 15",
      batteryPercent: 150,
      freeStorageMb: 1000,
      freeRamMb: 1000,
      networkType: "Wi-Fi",
      createdAt: created,
      updatedAt: created,
    })
  );
});
