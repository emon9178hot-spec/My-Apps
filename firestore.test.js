const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_ward_1";
const BOB_UID = "bob_ward_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validVoterPayload(userId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId,
    serialNo: "০০০১",
    voterNo: "19902692512000123",
    name: "মোঃ করিম উদ্দিন",
    fatherName: "মোঃ রহিম উদ্দিন",
    motherName: "মোছাঃ আমেনা বেগম",
    dateOfBirth: "১২/০৩/১৯৯০",
    occupation: "ব্যবসায়ী",
    address: "গ্রাম: উত্তরপাড়া, ডাকঘর: সদর",
    gender: "MALE",
    wardName: "ওয়ার্ড নং ০৪",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validPdfImportPayload(userId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId,
    fileName: "ward_04_voters.pdf",
    wardName: "ওয়ার্ড নং ০৪",
    totalPages: 12,
    processedPages: 5,
    voterCount: 48,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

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

test("Unauthenticated user cannot read or write voters or pdfImports", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("voters").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("voters")
      .doc("v1")
      .set(validVoterPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("pdfImports").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("pdfImports")
      .doc("imp1")
      .set(validPdfImportPayload(ALICE_UID))
  );
});

test("Authenticated owner can create, list, update, and delete voters", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const votersRef = aliceDb.collection("users").doc(ALICE_UID).collection("voters");

  // Empty subcollection list must succeed
  await assertSucceeds(votersRef.get());

  // Create without pdfImportId (optional field omitted)
  await assertSucceeds(votersRef.doc("voter_1").set(validVoterPayload(ALICE_UID)));

  // Create with valid pdfImportId
  await assertSucceeds(
    votersRef
      .doc("voter_2")
      .set(validVoterPayload(ALICE_UID, { pdfImportId: "imp_01", name: "ফাতেমা খাতুন", gender: "FEMALE" }))
  );

  // List populated collection
  await assertSucceeds(votersRef.get());

  // Partial update preserving createdAt
  await assertSucceeds(
    votersRef.doc("voter_1").update({
      name: "মোঃ করিম উদ্দিন মিয়া",
      address: "বাড়ি ১২, উত্তরপাড়া",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt change
  await assertFails(
    votersRef.doc("voter_1").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject ghost field / @DocumentId `id`
  await assertFails(
    votersRef.doc("voter_3").set(validVoterPayload(ALICE_UID, { id: "voter_3" }))
  );

  // Reject invalid gender enum
  await assertFails(
    votersRef.doc("voter_4").set(validVoterPayload(ALICE_UID, { gender: "male" }))
  );

  // Reject future timestamp
  await assertFails(
    votersRef
      .doc("voter_5")
      .set(validVoterPayload(ALICE_UID, { updatedAt: new Date(Date.now() + 60000) }))
  );

  // Reject empty voter name
  await assertFails(
    votersRef.doc("voter_6").set(validVoterPayload(ALICE_UID, { name: "" }))
  );

  // Delete succeeds
  await assertSucceeds(votersRef.doc("voter_1").delete());
});

test("Cross-user access is strictly denied for voters and pdfImports", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb
      .collection("users")
      .doc(BOB_UID)
      .collection("voters")
      .doc("bob_v1")
      .set(validVoterPayload(BOB_UID));
    await adminDb
      .collection("users")
      .doc(BOB_UID)
      .collection("pdfImports")
      .doc("bob_imp1")
      .set(validPdfImportPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("voters").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("voters").doc("bob_v1").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("voters")
      .doc("bob_v1")
      .update({ name: "Hijacked", updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("voters").doc("bob_v1").delete()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("pdfImports").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("voters")
      .doc("spoof")
      .set(validVoterPayload(BOB_UID))
  );
});

test("Authenticated owner can manage pdfImports with strict bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const importsRef = aliceDb.collection("users").doc(ALICE_UID).collection("pdfImports");

  await assertSucceeds(importsRef.get());
  await assertSucceeds(importsRef.doc("imp_01").set(validPdfImportPayload(ALICE_UID)));
  await assertSucceeds(
    importsRef.doc("imp_01").update({
      voterCount: 52,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    importsRef.doc("imp_bad").set(validPdfImportPayload(ALICE_UID, { voterCount: -1 }))
  );
  await assertFails(
    importsRef.doc("imp_bad2").set(validPdfImportPayload(ALICE_UID, { id: "imp_bad2" }))
  );
  await assertSucceeds(importsRef.doc("imp_01").delete());
});
