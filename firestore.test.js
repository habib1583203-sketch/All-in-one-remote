const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_1";
const BOB_UID = "bob_uid_2";
const BASE = "apps/all_in_one_remote/users";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

let testEnv;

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

const pastTs = () => new Date(Date.now() - 5000);
const futureTs = () => new Date(Date.now() + 60000);

function validDevicePayload(overrides = {}) {
  const ts = pastTs();
  return {
    homeId: "home_main",
    name: "Living Room TV",
    brand: "Samsung",
    model: "QLED",
    category: "ENTERTAINMENT",
    protocol: "WIFI_MDNS",
    address: "192.168.1.20:8002",
    compatStatus: "LIMITED_SUPPORT",
    supportedCommandsCsv: "POWER,VOL_UP,VOL_DOWN",
    favorite: true,
    sensitive: false,
    revision: 1,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

test("unauthenticated users cannot read or write any path", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.doc(`${BASE}/${ALICE_UID}`).get());
  await assertFails(db.collection(`${BASE}/${ALICE_UID}/devices`).get());
  await assertFails(db.doc(`${BASE}/${ALICE_UID}/devices/dev_1`).set(validDevicePayload()));
  await assertFails(db.collection("global_public").get());
});

test("user profile rejects self-assigned role, user listing, and cross-user reads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTs();

  await assertSucceeds(
    aliceDb.doc(`${BASE}/${ALICE_UID}`).set({
      userId: ALICE_UID,
      displayName: "Alice",
      preferredLanguage: "en",
      themeMode: "DARK",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject ghost admin field
  await assertFails(
    aliceDb.doc(`${BASE}/${ALICE_UID}`).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject user listing & cross-user read/write
  await assertFails(aliceDb.collection(BASE).get());
  await assertFails(bobDb.doc(`${BASE}/${ALICE_UID}`).get());
  await assertFails(bobDb.doc(`${BASE}/${ALICE_UID}`).update({ displayName: "Hijack", updatedAt: new Date(Date.now() - 1000) }));
});

test("owner device CRUD enforces schema bounds, no secret fields, immutable createdAt, and no future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(aliceDb.doc(`${BASE}/${ALICE_UID}/devices/dev_1`).set(validDevicePayload()));
  await assertSucceeds(aliceDb.collection(`${BASE}/${ALICE_UID}/devices`).get());

  // Partial update preserving createdAt
  await assertSucceeds(
    aliceDb.doc(`${BASE}/${ALICE_UID}/devices/dev_1`).update({
      name: "Living TV Renamed",
      revision: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject secret field injection
  await assertFails(
    aliceDb.doc(`${BASE}/${ALICE_UID}/devices/dev_secret`).set(validDevicePayload({ hmacSecretBase64: "secret123" }))
  );

  // Reject @DocumentId 'id' written inside body
  await assertFails(
    aliceDb.doc(`${BASE}/${ALICE_UID}/devices/dev_id`).set(validDevicePayload({ id: "dev_id" }))
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.doc(`${BASE}/${ALICE_UID}/devices/dev_future`).set(validDevicePayload({ updatedAt: futureTs() }))
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.doc(`${BASE}/${ALICE_UID}/devices/dev_1`).update({
      createdAt: new Date(Date.now() - 2000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user isolation on devices
  await assertFails(bobDb.doc(`${BASE}/${ALICE_UID}/devices/dev_1`).get());
  await assertFails(bobDb.collection(`${BASE}/${ALICE_UID}/devices`).get());
  await assertFails(bobDb.doc(`${BASE}/${ALICE_UID}/devices/dev_1`).delete());
});

test("groups, automations, preferences, backupMeta immutability, and append-only syncAudit", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastTs();

  await assertSucceeds(
    aliceDb.doc(`${BASE}/${ALICE_UID}/groups/grp_1`).set({
      name: "Living Room",
      description: "Evening devices",
      memberDeviceIds: ["dev_1"],
      revision: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`${BASE}/${ALICE_UID}/automations/auto_1`).set({
      name: "Movie Time",
      description: "Turn on TV",
      triggerType: "MANUAL",
      triggerDetail: "Tap",
      conditionDetail: "None",
      actionsSpec: "dev_1:POWER",
      executionMode: "SEQUENTIAL",
      delaySeconds: 0,
      enabled: true,
      revision: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`${BASE}/${ALICE_UID}/preferences/app`).set({
      languageCode: "en",
      themeMode: "DARK",
      highContrast: false,
      lowBandwidthMode: false,
      twoStepSensitive: true,
      retentionDays: 30,
      revision: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Only prefId == 'app' allowed on preferences create
  await assertFails(
    aliceDb.doc(`${BASE}/${ALICE_UID}/preferences/other`).set({
      languageCode: "en",
      themeMode: "DARK",
      highContrast: false,
      lowBandwidthMode: false,
      twoStepSensitive: true,
      retentionDays: 30,
      revision: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Immutable backup metadata
  await assertSucceeds(
    aliceDb.doc(`${BASE}/${ALICE_UID}/backupMeta/bak_1`).set({
      schemaVersion: "1.0.0",
      label: "Manual Export",
      deviceCount: 3,
      automationCount: 2,
      groupCount: 1,
      sha256Checksum: "a".repeat(64),
      createdAt: ts,
    })
  );
  await assertFails(aliceDb.doc(`${BASE}/${ALICE_UID}/backupMeta/bak_1`).update({ label: "Tampered" }));

  // Append-only syncAudit
  await assertSucceeds(
    aliceDb.doc(`${BASE}/${ALICE_UID}/syncAudit/evt_1`).set({
      entityType: "DEVICE",
      entityId: "dev_1",
      outcome: "PUSHED",
      detail: "Revision 1 pushed.",
      createdAt: ts,
    })
  );
  await assertFails(aliceDb.doc(`${BASE}/${ALICE_UID}/syncAudit/evt_1`).update({ outcome: "ERROR" }));
});
