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

function validBookmarkPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    title: "Kotlin Compose Guide",
    url: "https://www.youtube.com/watch?v=12345678901",
    domain: "youtube.com",
    thumbnailUrl: "https://img.youtube.com/vi/12345678901/hqdefault.jpg",
    type: "VIDEO",
    favorite: false,
    tags: "",
    displayDate: "Dec 16, 2026",
    notes: "",
    manualOrder: 0,
    clientCreatedAt: Date.now(),
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validCollectionPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    name: "YouTube Videos",
    iconName: "folder",
    colorHex: "#7C4DFF",
    clientCreatedAt: Date.now(),
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated user cannot read or write bookmarks or collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("bookmarks").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("bookmarks")
      .doc("bm_1")
      .set(validBookmarkPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("collections")
      .doc("col_1")
      .set(validCollectionPayload(ALICE_UID))
  );
});

test("Owner can create, list, partial update, and delete bookmarks and collections", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bmRef = aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_1");
  const colRef = aliceDb.collection("users").doc(ALICE_UID).collection("collections").doc("col_1");

  await assertSucceeds(bmRef.set(validBookmarkPayload(ALICE_UID)));
  await assertSucceeds(colRef.set(validCollectionPayload(ALICE_UID)));

  // List queries match Kotlin Repository
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("collections").get());

  // Partial update on favorite & collectionName
  await assertSucceeds(
    bmRef.update({
      favorite: true,
      collectionName: "YouTube Videos",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    colRef.update({
      name: "Tech Tutorials",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(bmRef.delete());
  await assertSucceeds(colRef.delete());
});

test("Cross-user access to bookmarks and collections is denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("bookmarks")
      .doc("bm_bob")
      .set(validBookmarkPayload(BOB_UID));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("collections")
      .doc("col_bob")
      .set(validCollectionPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("bookmarks").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("bookmarks").doc("bm_bob").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("bookmarks")
      .doc("bm_bob")
      .update({ favorite: true, updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("collections").doc("col_bob").delete()
  );
});

test("Invalid fields, ghost keys, future timestamps, and immutable field tampering fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bookmarks = aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks");

  // @DocumentId `id` must not be written inside document payload
  await assertFails(
    bookmarks.doc("bm_ghost_id").set(validBookmarkPayload(ALICE_UID, { id: "bm_ghost_id" }))
  );

  // Unknown ghost field rejected
  await assertFails(
    bookmarks.doc("bm_ghost").set(validBookmarkPayload(ALICE_UID, { isAdmin: true }))
  );

  // Invalid enum type rejected
  await assertFails(
    bookmarks.doc("bm_bad_type").set(validBookmarkPayload(ALICE_UID, { type: "AUDIO" }))
  );

  // Future timestamp rejected
  await assertFails(
    bookmarks
      .doc("bm_future")
      .set(validBookmarkPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Create valid doc then attempt immutable createdAt change
  await assertSucceeds(bookmarks.doc("bm_valid").set(validBookmarkPayload(ALICE_UID)));
  await assertFails(
    bookmarks.doc("bm_valid").update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );
});
