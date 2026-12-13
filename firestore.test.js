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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("critiques").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("recipes").get());

  await assertFails(
    unauth.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      lang: "AR",
      aspect: "RATIO_4_3",
      enhance: true,
      hdr: false,
      watermark: false,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Owner can create, read, and partially update UserPreferences; invalid payloads rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      lang: "AR",
      theme: "NIGHT",
      aspect: "RATIO_4_3",
      enhance: true,
      hdr: false,
      watermark: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      lang: "EN",
      theme: "DAY",
      hdr: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Future timestamp must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      lang: "AR",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Changing immutable createdAt must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Invalid enum must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      lang: "FR",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Invalid theme enum must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      theme: "NEON",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can create, list, and delete SavedCritique; ghost fields & cross-user access fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  // Empty subcollection list must succeed without undefined property errors
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("critiques").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("critiques").doc("crit_1").set({
      userId: ALICE_UID,
      photoTitle: "KADR_001.jpg",
      overallScore: 9,
      headline: "Great rule of thirds balance",
      strengths: ["Sharp eyes", "Warm rim light"],
      improvements: ["Step slightly left"],
      suggestedPrinciples: ["Rule of Thirds"],
      studioHint: "Enable clarity and lift shadows slightly.",
      recipeWb: true,
      recipeDefringe: true,
      recipeHarmony: true,
      recipeClarity: true,
      recipeLift: true,
      recipeRolloff: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Shadow/ghost field or @DocumentId 'id' in payload must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("critiques").doc("crit_2").set({
      id: "crit_2",
      userId: ALICE_UID,
      photoTitle: "KADR_002.jpg",
      overallScore: 8,
      headline: "Good contrast",
      strengths: [],
      improvements: [],
      suggestedPrinciples: [],
      studioHint: "",
      recipeWb: true,
      recipeDefringe: true,
      recipeHarmony: true,
      recipeClarity: true,
      recipeLift: true,
      recipeRolloff: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Cross-user read/write/delete must fail
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("critiques").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("critiques").doc("crit_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("critiques").doc("crit_1").delete());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("critiques").doc("crit_1").delete()
  );
});

test("Owner can create, list, update, and delete SavedRecipe; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 4000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_1").set({
      userId: ALICE_UID,
      name: "Sunset Portrait",
      wb: true,
      defringe: false,
      harmony: true,
      clarity: true,
      lift: true,
      rolloff: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipes").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_1").update({
      name: "Golden Portrait",
      clarity: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("recipes").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_1").update({
      name: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_1").delete()
  );
});
