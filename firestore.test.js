const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_money_123";
const BOB_UID = "bob_money_456";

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

test("Unauthenticated users cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("accounts").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("accounts")
      .doc("kotak_savings")
      .set({
        userId: ALICE_UID,
        bankName: "Kotak Bank",
        accountName: "Kotak Savings",
        accountKind: "SAVINGS",
        balanceInr: 24000,
        creditLimitInr: 0,
        alertChannel: "Gmail Sync",
        sortOrder: 0,
        createdAt: now,
        updatedAt: now,
      })
  );
});

test("Authenticated owner: valid settings create & partial update succeed; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const profileRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("settings")
    .doc("profile");

  await assertSucceeds(
    profileRef.set({
      userId: ALICE_UID,
      monthlyIncomeInr: 65000,
      monthlySavingsGoalInr: 18000,
      categories: ["Skin Care", "Gym", "Food & Dining", "Groceries"],
      gmailConnected: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    profileRef.update({
      gmailConnected: true,
      lastGmailSyncAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    profileRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject cross-user read/write
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("profile")
      .get()
  );
});

test("Authenticated owner: BankAccount create, balance update, and list query succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const accRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("accounts")
    .doc("kotak_credit_card");

  await assertSucceeds(
    accRef.set({
      userId: ALICE_UID,
      bankName: "Kotak Bank",
      accountName: "Kotak Credit Card",
      accountKind: "CREDIT_CARD",
      balanceInr: 4200,
      creditLimitInr: 75000,
      alertChannel: "Gmail Sync",
      sortOrder: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    accRef.update({
      balanceInr: 5900,
      creditLimitInr: 75000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt overwrite
  await assertFails(
    accRef.update({
      balanceInr: 6000,
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // List query matching Kotlin repository
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("accounts")
      .orderBy("sortOrder")
      .get()
  );
});

test("Authenticated owner: BankTransaction create, categorization update, and validation bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const txRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("transactions")
    .doc("gmail_18f9a12b34c");

  await assertSucceeds(
    txRef.set({
      userId: ALICE_UID,
      accountId: "kotak_savings",
      bankName: "Kotak Bank",
      accountName: "Kotak Savings",
      amountInr: 1700,
      direction: "DEBIT",
      merchant: "UPI/Nykaa/429100",
      category: "Uncategorized",
      userNote: "",
      needsClarification: true,
      clarificationPrompt: "Ye ₹1,700 ka kharcha kaha gya?",
      source: "GMAIL",
      sourceMessageId: "18f9a12b34c",
      emailSnippet: "Rs. 1,700.00 debited from Kotak Savings A/c",
      occurredAtMillis: Date.now() - 3600000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Categorization update matching Kotlin repository
  await assertSucceeds(
    txRef.update({
      category: "Skin Care",
      userNote: "Sunscreen and cleanser",
      needsClarification: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject @DocumentId 'id' field in payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("manual_extra_id")
      .set({
        id: "manual_extra_id",
        userId: ALICE_UID,
        accountId: "slice_bank",
        bankName: "Slice",
        accountName: "Slice Bank",
        amountInr: 500,
        direction: "DEBIT",
        merchant: "Gym",
        category: "Gym",
        userNote: "",
        needsClarification: false,
        clarificationPrompt: "",
        source: "MANUAL",
        occurredAtMillis: Date.now(),
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("manual_future_ts")
      .set({
        userId: ALICE_UID,
        accountId: "pnb_savings",
        bankName: "Punjab National Bank",
        accountName: "PNB Savings",
        amountInr: 100,
        direction: "DEBIT",
        merchant: "Chai",
        category: "Food & Dining",
        userNote: "",
        needsClarification: false,
        clarificationPrompt: "",
        source: "MANUAL",
        occurredAtMillis: Date.now(),
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );

  // Cross-user list denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
});

test("Authenticated owner: CoachMessage create succeeds and update is immutable", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 2000);
  const msgRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("coach_messages")
    .doc("msg_001");

  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      role: "COACH",
      text: "Good to go! Tumhara total liquid balance ₹48,200 hai.",
      verdict: "GOOD_TO_GO",
      createdAt: created,
    })
  );

  await assertFails(
    msgRef.update({
      text: "Tampered",
    })
  );
});
