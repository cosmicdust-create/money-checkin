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

test("Unauthenticated user cannot read or write any user collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("categories").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      autoBudgeting: false,
      currentMonth: "2026-12",
      onboardingComplete: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create and partially update UserSettings; cross-user and extra keys fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      autoBudgeting: true,
      monthlyIncome: 6500000,
      currentMonth: "2026-12",
      onboardingComplete: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      monthlyIncome: 7000000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable createdAt cannot be mutated
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot read or write Alice's profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      monthlyIncome: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can batch-create Category, Subcategory, and Transaction; rejects orphan or ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  const userRef = aliceDb.collection("users").doc(ALICE_UID);
  const catRef = userRef.collection("categories").doc("cat_food");
  const subRef = userRef.collection("subcategories").doc("sub_lunch");
  const txRef = userRef.collection("transactions").doc("tx_1");

  const batch = aliceDb.batch();
  batch.set(userRef, {
    userId: ALICE_UID,
    autoBudgeting: true,
    monthlyIncome: 6500000,
    currentMonth: "2026-12",
    onboardingComplete: true,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(catRef, {
    userId: ALICE_UID,
    name: "Ăn uống",
    nameEn: "Food",
    orderIndex: 0,
    limitAmount: 1950000,
    limitAuto: true,
    percentage: 30,
    archived: false,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(subRef, {
    userId: ALICE_UID,
    categoryId: "cat_food",
    name: "Nhà hàng",
    nameEn: "Restaurant",
    orderIndex: 0,
    limitAuto: false,
    archived: false,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(txRef, {
    userId: ALICE_UID,
    amount: 65000,
    name: "Cơm tấm",
    categoryId: "cat_food",
    subcategoryId: "sub_lunch",
    date: "2026-12-16",
    time: "12:15",
    month: "2026-12",
    createdAtEpochMs: Date.now() - 5000,
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(batch.commit());

  // List queries succeed for owner
  await assertSucceeds(userRef.collection("categories").get());
  await assertSucceeds(userRef.collection("subcategories").get());
  await assertSucceeds(userRef.collection("transactions").get());

  // Partial update on transaction succeeds
  await assertSucceeds(
    txRef.update({
      amount: 75000,
      name: "Cơm tấm đặc biệt",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject @DocumentId 'id' inside written payload
  await assertFails(
    userRef.collection("categories").doc("cat_bad").set({
      id: "cat_bad",
      userId: ALICE_UID,
      name: "Bad",
      nameEn: "Bad",
      orderIndex: 1,
      limitAuto: false,
      percentage: 0,
      archived: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject orphan subcategory referencing non-existent category
  await assertFails(
    userRef.collection("subcategories").doc("sub_orphan").set({
      userId: ALICE_UID,
      categoryId: "cat_missing",
      name: "Orphan",
      nameEn: "Orphan",
      orderIndex: 0,
      limitAuto: false,
      archived: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject negative transaction amount
  await assertFails(
    userRef.collection("transactions").doc("tx_neg").set({
      userId: ALICE_UID,
      amount: -500,
      name: "Bad",
      categoryId: "cat_food",
      subcategoryId: "sub_lunch",
      date: "2026-12-16",
      time: "12:15",
      month: "2026-12",
      createdAtEpochMs: Date.now(),
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject future timestamp tampering
  await assertFails(
    userRef.collection("monthlyRecords").doc("2026-11").set({
      userId: ALICE_UID,
      month: "2026-11",
      income: 6200000,
      rolloverChoice: "rollover",
      rolloverAmount: 100000,
      autoBudgeting: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Valid MonthlyRecord succeeds
  await assertSucceeds(
    userRef.collection("monthlyRecords").doc("2026-11").set({
      userId: ALICE_UID,
      month: "2026-11",
      income: 6200000,
      rolloverChoice: "rollover",
      rolloverAmount: 100000,
      autoBudgeting: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot list or delete Alice's transactions
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_1").delete());
});
