const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_trader_123";
const BOB_UID = "bob_trader_456";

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

function validHoldingPayload(uid, timestamp = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    symbol: "NVDA",
    tvSymbol: "NASDAQ:NVDA",
    dataSymbol: "NVDA",
    displayName: "NVIDIA Corporation",
    exchange: "NASDAQ",
    category: "US_STOCK",
    quantity: 12.5,
    averagePrice: 128.4,
    notes: "Long AI semiconductor leader",
    createdAt: timestamp,
    updatedAt: timestamp,
  };
}

function validWatchlistPayload(uid, timestamp = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    symbol: "BBCA",
    tvSymbol: "IDX:BBCA",
    dataSymbol: "BBCA.JK",
    displayName: "Bank Central Asia Tbk (BCA)",
    exchange: "IDX",
    category: "IDX_STOCK",
    createdAt: timestamp,
    updatedAt: timestamp,
  };
}

test("Unauthenticated user cannot read or write holdings or watchlist", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("holdings").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("holdings")
      .doc("hold_1")
      .set(validHoldingPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("watchlist").get()
  );
});

test("Authenticated owner can create, read, list, partially update, and delete holdings", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const holdingRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("holdings")
    .doc("hold_nvda_1");

  // Create without optional notes (mirrors Kotlin filterValues { it != null })
  const createWithoutNotes = validHoldingPayload(ALICE_UID, created);
  delete createWithoutNotes.notes;
  await assertSucceeds(holdingRef.set(createWithoutNotes));

  // Read & list bounded user subcollection
  await assertSucceeds(holdingRef.get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("holdings").limit(200).get()
  );

  // Partial update allowed fields only; createdAt preserved
  await assertSucceeds(
    holdingRef.update({
      quantity: 15.0,
      averagePrice: 130.0,
      notes: "Added on pullback",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Delete
  await assertSucceeds(holdingRef.delete());
});

test("Rejects shadow fields, @DocumentId 'id', immutable mutations, negative numbers, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const holdingsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("holdings");

  // Reject ghost/shadow field
  await assertFails(
    holdingsCol.doc("hold_ghost").set({
      ...validHoldingPayload(ALICE_UID, created),
      isVerified: true,
    })
  );

  // Reject @DocumentId 'id' written into payload
  await assertFails(
    holdingsCol.doc("hold_id").set({
      id: "hold_id",
      ...validHoldingPayload(ALICE_UID, created),
    })
  );

  // Reject invalid quantity <= 0
  await assertFails(
    holdingsCol.doc("hold_neg").set({
      ...validHoldingPayload(ALICE_UID, created),
      quantity: -5,
    })
  );

  // Reject future timestamp
  await assertFails(
    holdingsCol.doc("hold_future").set(
      validHoldingPayload(ALICE_UID, new Date(Date.now() + 60000))
    )
  );

  // Create valid doc then reject mutating createdAt or symbol
  const validRef = holdingsCol.doc("hold_immut");
  await assertSucceeds(validRef.set(validHoldingPayload(ALICE_UID, created)));
  await assertFails(
    validRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    validRef.update({
      symbol: "AAPL",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user isolation blocks Bob from reading, writing, or deleting Alice's holdings and watchlist", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("holdings")
      .doc("alice_h1")
      .set(validHoldingPayload(ALICE_UID));
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("watchlist")
      .doc("alice_w1")
      .set(validWatchlistPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("holdings").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("holdings")
      .doc("alice_h1")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("holdings")
      .doc("alice_h1")
      .update({ quantity: 999, updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("holdings")
      .doc("alice_h1")
      .delete()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("watchlist").get()
  );
});

test("Authenticated owner can create, list, and delete watchlist items", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const watchRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("watchlist")
    .doc("IDX_BBCA");

  await assertSucceeds(watchRef.set(validWatchlistPayload(ALICE_UID)));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").limit(200).get()
  );
  await assertSucceeds(watchRef.delete());
});

function validAppBackupPayload(uid, timestamp = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    holdingsCount: 3,
    watchlistCount: 5,
    mlTotalUpdates: 142,
    mlEvaluatedEpisodes: 48,
    featureWeightsCsv: "0.24,0.18,0.15,0.12,0.10,0.08,0.07,0.06",
    expertWeightsCsv: "0.25,0.25,0.25,0.25",
    languageCode: "ID",
    currencyCode: "IDR",
    strategyMode: "TRADING",
    themeMode: "DARK",
    createdAt: timestamp,
    updatedAt: timestamp,
  };
}

test("Authenticated owner can create, read, update, and delete cloud backup state", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const backupRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("backups")
    .doc("app_state");

  await assertSucceeds(backupRef.set(validAppBackupPayload(ALICE_UID, created)));
  await assertSucceeds(backupRef.get());
  await assertSucceeds(
    backupRef.update({
      holdingsCount: 4,
      watchlistCount: 6,
      mlTotalUpdates: 155,
      mlEvaluatedEpisodes: 52,
      featureWeightsCsv: "0.26,0.19,0.14,0.12,0.09,0.08,0.06,0.06",
      expertWeightsCsv: "0.28,0.24,0.24,0.24",
      languageCode: "ID",
      currencyCode: "USD",
      strategyMode: "INVESTING",
      themeMode: "SYSTEM",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    backupRef.update({
      strategyMode: "INVESTMENT",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(backupRef.delete());
});

test("Backup rules reject unauthenticated access, cross-user access, invalid enums, and future timestamps", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("backups")
      .doc("app_state")
      .set(validAppBackupPayload(ALICE_UID, created));
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("backups").doc("app_state").get()
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("backups").doc("app_state").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("backups").doc("app_state").update({
      holdingsCount: 99,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("backups").doc("bad_enum").set({
      ...validAppBackupPayload(ALICE_UID, created),
      languageCode: "FR",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("backups").doc("future_ts").set(
      validAppBackupPayload(ALICE_UID, new Date(Date.now() + 60000))
    )
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("backups").doc("app_state").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Backup rules support optional AI synthesizer generation & rebalance targets while enforcing bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const backupRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("backups")
    .doc("app_state_ai");

  await assertSucceeds(
    backupRef.set({
      ...validAppBackupPayload(ALICE_UID, created),
      synthGeneration: 24,
      synthAlgoJson: JSON.stringify({ gen: 24, active: { id: "SYNTH_24", gen: 24 } }),
      rebalanceTargetsJson: JSON.stringify({ "NASDAQ:NVDA": 60, "IDX:BBCA": 40 }),
    })
  );

  await assertSucceeds(
    backupRef.update({
      synthGeneration: 25,
      synthAlgoJson: JSON.stringify({ gen: 25, active: { id: "SYNTH_25", gen: 25 } }),
      rebalanceTargetsJson: JSON.stringify({ "NASDAQ:NVDA": 50, "IDX:BBCA": 50 }),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject AI generation regression below Gen-19
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("backups").doc("bad_gen").set({
      ...validAppBackupPayload(ALICE_UID, created),
      synthGeneration: 18,
    })
  );

  // Reject oversized synthAlgoJson (> 16384 bytes)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("backups").doc("huge_synth").set({
      ...validAppBackupPayload(ALICE_UID, created),
      synthAlgoJson: "x".repeat(16385),
    })
  );

  // Reject oversized rebalanceTargetsJson (> 4096 bytes)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("backups").doc("huge_rebal").set({
      ...validAppBackupPayload(ALICE_UID, created),
      rebalanceTargetsJson: "x".repeat(4097),
    })
  );
});

function validPriceAlertPayload(uid, timestamp = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    symbol: "NVDA",
    tvSymbol: "NASDAQ:NVDA",
    dataSymbol: "NVDA",
    displayName: "NVIDIA Corporation",
    category: "US_STOCK",
    alertType: "PRICE_ABOVE",
    threshold: 145.5,
    enabled: true,
    triggeredCount: 0,
    lastTriggeredAtMillis: 0,
    note: "Breakout resistance",
    createdAt: timestamp,
    updatedAt: timestamp,
  };
}

function validChartDrawingPayload(uid, timestamp = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    symbol: "NVDA",
    tvSymbol: "NASDAQ:NVDA",
    timeframe: "6M",
    drawingType: "FIBONACCI",
    startTimeMillis: 1710000000000,
    startPrice: 112.0,
    endTimeMillis: 1715000000000,
    endPrice: 142.5,
    label: "Swing Fib",
    colorHex: "#FF0A84FF",
    createdAt: timestamp,
    updatedAt: timestamp,
  };
}

function validJournalEntryPayload(uid, timestamp = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    symbol: "NVDA",
    tvSymbol: "NASDAQ:NVDA",
    direction: "LONG",
    entryPrice: 128.0,
    quantity: 10.0,
    pnlPercent: 0.0,
    entryReason: "Breakout above EMA20 with volume confirmation",
    psychologyTag: "DISCIPLINED",
    appSignalAtEntry: "STRONG_BUY",
    appScoreAtEntry: 82,
    followedAppSignal: true,
    status: "OPEN",
    createdAt: timestamp,
    updatedAt: timestamp,
  };
}

test("Price alerts: owner CRUD succeeds; unauthenticated, cross-user, and invalid enum/bounds fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const created = new Date(Date.now() - 10000);

  const alertRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("priceAlerts")
    .doc("alert_nvda_1");

  await assertSucceeds(alertRef.set(validPriceAlertPayload(ALICE_UID, created)));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("priceAlerts").limit(80).get()
  );
  await assertSucceeds(
    alertRef.update({
      enabled: false,
      triggeredCount: 1,
      lastTriggeredAtMillis: Date.now() - 500,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Unauthenticated & cross-user rejected
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("priceAlerts").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("priceAlerts").doc("alert_nvda_1").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("priceAlerts").doc("alert_nvda_1").delete()
  );

  // Invalid alertType & negative threshold rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("priceAlerts").doc("bad_type").set({
      ...validPriceAlertPayload(ALICE_UID, created),
      alertType: "UNKNOWN_TYPE",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("priceAlerts").doc("bad_thresh").set({
      ...validPriceAlertPayload(ALICE_UID, created),
      threshold: -10,
    })
  );

  await assertSucceeds(alertRef.delete());
});

test("Chart drawings: owner CRUD succeeds; cross-user, ghost fields, and invalid drawingType fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  const drawingRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("chartDrawings")
    .doc("draw_fib_1");

  await assertSucceeds(drawingRef.set(validChartDrawingPayload(ALICE_UID, created)));
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chartDrawings")
      .where("tvSymbol", "==", "NASDAQ:NVDA")
      .orderBy("updatedAt", "desc")
      .limit(50)
      .get()
  );
  await assertSucceeds(
    drawingRef.update({
      endPrice: 148.0,
      label: "Updated Fib",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user rejected
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("chartDrawings").get()
  );

  // Ghost field & invalid drawingType rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("chartDrawings").doc("bad_ghost").set({
      ...validChartDrawingPayload(ALICE_UID, created),
      isAdmin: true,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("chartDrawings").doc("bad_draw").set({
      ...validChartDrawingPayload(ALICE_UID, created),
      drawingType: "FREEHAND",
    })
  );

  await assertSucceeds(drawingRef.delete());
});

test("Trading journal: owner CRUD, terminal CLOSED lock, psychology enum, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  const entryRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("journalEntries")
    .doc("journal_1");

  await assertSucceeds(entryRef.set(validJournalEntryPayload(ALICE_UID, created)));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("journalEntries").orderBy("updatedAt", "desc").limit(25).get()
  );

  // Close the OPEN trade
  await assertSucceeds(
    entryRef.update({
      exitPrice: 140.8,
      pnlPercent: 10.0,
      exitReason: "Hit TP1 resistance cleanly",
      status: "CLOSED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock: cannot reopen a CLOSED trade back to OPEN
  await assertFails(
    entryRef.update({
      status: "OPEN",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Can still annotate reflection on CLOSED trade
  await assertSucceeds(
    entryRef.update({
      exitReason: "Hit TP1 resistance cleanly; good patience",
      psychologyTag: "CONFIDENT",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Cross-user rejected
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("journalEntries").doc("journal_1").get()
  );

  // Invalid psychologyTag rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("journalEntries").doc("bad_psych").set({
      ...validJournalEntryPayload(ALICE_UID, created),
      psychologyTag: "GREED_INVALID",
    })
  );

  await assertSucceeds(entryRef.delete());
});

function validGoldHoldingPayload(uid, externalId = "gold_DIGITAL_PLUANG_abc123", timestamp = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    externalId,
    productType: "DIGITAL_PLUANG",
    providerId: "PEGADAIAN_DIGITAL",
    label: "Tabungan Emas Digital",
    grams: 10.5,
    avgBuyPricePerGramIdr: 1625000,
    notes: "DCA bulanan",
    createdAt: timestamp,
    updatedAt: timestamp,
  };
}

test("Gold holdings: owner CRUD & backup goldHoldingsCount succeed; unauthenticated, cross-user, bad bounds, and immutable mutations fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const created = new Date(Date.now() - 10000);

  const goldRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("goldHoldings")
    .doc("gold_DIGITAL_PLUANG_abc123");

  // Create without optional notes (null-stripped)
  const payloadNoNotes = validGoldHoldingPayload(ALICE_UID, "gold_DIGITAL_PLUANG_abc123", created);
  delete payloadNoNotes.notes;
  await assertSucceeds(goldRef.set(payloadNoNotes));

  // Read & bounded list
  await assertSucceeds(goldRef.get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("goldHoldings").limit(200).get()
  );

  // Valid partial update including providerId
  await assertSucceeds(
    goldRef.update({
      providerId: "TREASURY",
      label: "Emas Treasury DCA",
      grams: 12.25,
      avgBuyPricePerGramIdr: 1680000,
      notes: "Tambah 1.75 gr",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // AppBackupState accepts optional goldHoldingsCount
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("backups").doc("app_state").set({
      userId: ALICE_UID,
      holdingsCount: 1,
      goldHoldingsCount: 1,
      watchlistCount: 2,
      mlTotalUpdates: 10,
      mlEvaluatedEpisodes: 4,
      featureWeightsCsv: "1.0,1.0",
      expertWeightsCsv: "0.5,0.5",
      languageCode: "ID",
      currencyCode: "IDR",
      strategyMode: "TRADING",
      themeMode: "SYSTEM",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Unauthenticated & cross-user Bob rejected
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("goldHoldings").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("goldHoldings").doc("gold_DIGITAL_PLUANG_abc123").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("goldHoldings").doc("gold_DIGITAL_PLUANG_abc123").delete()
  );

  // Invalid productType, oversize providerId, grams <= 0, below min IDR/gr, shadow field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("goldHoldings").doc("bad_type").set({
      ...validGoldHoldingPayload(ALICE_UID, "bad_type", created),
      productType: "SILVER_BAR",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("goldHoldings").doc("bad_provider").set({
      ...validGoldHoldingPayload(ALICE_UID, "bad_provider", created),
      providerId: "X".repeat(60),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("goldHoldings").doc("bad_grams").set({
      ...validGoldHoldingPayload(ALICE_UID, "bad_grams", created),
      grams: 0,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("goldHoldings").doc("bad_price").set({
      ...validGoldHoldingPayload(ALICE_UID, "bad_price", created),
      avgBuyPricePerGramIdr: 500,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("goldHoldings").doc("bad_shadow").set({
      ...validGoldHoldingPayload(ALICE_UID, "bad_shadow", created),
      extraField: "hack",
    })
  );

  // Immutable productType, externalId, createdAt mutations rejected
  await assertFails(
    goldRef.update({
      productType: "ANTAM_FISIK",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    goldRef.update({
      externalId: "gold_other_999",
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    goldRef.update({
      grams: 13.0,
      createdAt: new Date(Date.now() - 300),
      updatedAt: new Date(Date.now() - 300),
    })
  );

  await assertSucceeds(goldRef.delete());
});

function validPsychologyProfilePayload(uid, timestamp = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    answersJson: JSON.stringify({
      q1_live_pred_momentum: "q1_wait_pullback",
      q2_fomo_spike: "q2_let_it_go",
    }),
    answeredCount: 2,
    createdAt: timestamp,
    updatedAt: timestamp,
  };
}

function validPricePredictionPayload(uid, timestamp = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    symbol: "NVDA",
    tvSymbol: "NASDAQ:NVDA",
    startPrice: 132.5,
    predictedDirection: "BULLISH",
    confidencePct: 75,
    rationale: "Volume breakout above EMA20",
    appSignalAtPrediction: "STRONG_BUY",
    createdAtMillis: Date.now() - 5000,
    createdAt: timestamp,
    updatedAt: timestamp,
  };
}

test("Psychology profiles: owner CRUD succeeds; unauthenticated, cross-user, and invalid bounds/immutable fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const created = new Date(Date.now() - 10000);

  const profileRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("psychologyProfiles")
    .doc("default");

  await assertSucceeds(profileRef.set(validPsychologyProfilePayload(ALICE_UID, created)));
  await assertSucceeds(profileRef.get());

  await assertSucceeds(
    profileRef.update({
      answersJson: JSON.stringify({
        q1_live_pred_momentum: "q1_wait_pullback",
        q2_fomo_spike: "q2_let_it_go",
        q3_stoploss_pain: "q3_honor_sl",
      }),
      answeredCount: 3,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("psychologyProfiles").doc("default").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("psychologyProfiles").doc("default").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("psychologyProfiles").doc("default").delete()
  );

  // Reject out-of-range answeredCount and createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("psychologyProfiles").doc("bad_cnt").set({
      ...validPsychologyProfilePayload(ALICE_UID, created),
      answeredCount: 150,
    })
  );
  await assertFails(
    profileRef.update({
      answeredCount: 4,
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );

  await assertSucceeds(profileRef.delete());
});

test("Price predictions: owner create/grade/delete succeed; cross-user, invalid direction/confidence, and immutable edits fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const created = new Date(Date.now() - 10000);

  const predRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("pricePredictions")
    .doc("pred_nvda_1");

  await assertSucceeds(predRef.set(validPricePredictionPayload(ALICE_UID, created)));
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("pricePredictions")
      .orderBy("createdAtMillis", "desc")
      .limit(25)
      .get()
  );

  // Automatic grading update
  await assertSucceeds(
    predRef.update({
      evaluatedPrice: 138.0,
      actualMovePct: 4.15,
      wasAccurate: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Terminal grading lock: cannot retroactively re-grade an already-evaluated prediction
  await assertFails(
    predRef.update({
      evaluatedPrice: 120.0,
      actualMovePct: -9.43,
      wasAccurate: false,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Unauthenticated & cross-user rejected
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("pricePredictions").limit(25).get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("pricePredictions").doc("pred_nvda_1").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("pricePredictions").doc("pred_nvda_1").delete()
  );

  // Invalid direction & confidencePct rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("pricePredictions").doc("bad_dir").set({
      ...validPricePredictionPayload(ALICE_UID, created),
      predictedDirection: "MOON",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("pricePredictions").doc("bad_conf").set({
      ...validPricePredictionPayload(ALICE_UID, created),
      confidencePct: 99,
    })
  );

  // Immutable startPrice / predictedDirection mutation rejected
  await assertFails(
    predRef.update({
      startPrice: 100.0,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    predRef.update({
      predictedDirection: "BEARISH",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  await assertSucceeds(predRef.delete());
});

test("Bounded list guard rejects unbounded queries and over-limit collection scans", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Unbounded list queries (missing .limit()) must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("holdings").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("journalEntries").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("pricePredictions").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("priceAlerts").get()
  );

  // Over-limit list queries must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("holdings").limit(500).get()
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("journalEntries").limit(200).get()
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("backups").limit(50).get()
  );

  // Bounded list queries within ceiling succeed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("holdings").limit(250).get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("journalEntries").limit(25).get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("backups").limit(20).get()
  );
});

test("Watchlist batch reorder with sortOrder succeeds for owner and rejects invalid sortOrder", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const watchCol = aliceDb.collection("users").doc(ALICE_UID).collection("watchlist");

  // Create two items in a single WriteBatch with sortOrder
  const batchCreate = aliceDb.batch();
  batchCreate.set(watchCol.doc("IDX_BBCA"), {
    ...validWatchlistPayload(ALICE_UID, created),
    sortOrder: 0,
  });
  batchCreate.set(watchCol.doc("NASDAQ_NVDA"), {
    userId: ALICE_UID,
    symbol: "NVDA",
    tvSymbol: "NASDAQ:NVDA",
    dataSymbol: "NVDA",
    displayName: "NVIDIA Corporation",
    exchange: "NASDAQ",
    category: "US_STOCK",
    sortOrder: 1,
    createdAt: created,
    updatedAt: created,
  });
  await assertSucceeds(batchCreate.commit());

  // Reorder both atomically in a single WriteBatch
  const batchReorder = aliceDb.batch();
  batchReorder.update(watchCol.doc("NASDAQ_NVDA"), {
    displayName: "NVIDIA Corporation",
    sortOrder: 0,
    updatedAt: new Date(Date.now() - 500),
  });
  batchReorder.update(watchCol.doc("IDX_BBCA"), {
    displayName: "Bank Central Asia Tbk (BCA)",
    sortOrder: 1,
    updatedAt: new Date(Date.now() - 500),
  });
  await assertSucceeds(batchReorder.commit());

  // Reject negative or out-of-bounds sortOrder
  await assertFails(
    watchCol.doc("IDX_BBCA").update({
      sortOrder: -1,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    watchCol.doc("IDX_BBCA").update({
      sortOrder: 99999,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Composite-index filtered queries, cursor pagination, gold externalId match, and monotonic alert counters", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const t1 = new Date(Date.now() - 10000);
  const t2 = new Date(Date.now() - 5000);

  // Seed two journal entries to verify cursor pagination (limit + startAfter) and status filter
  const journalCol = aliceDb.collection("users").doc(ALICE_UID).collection("journalEntries");
  await assertSucceeds(journalCol.doc("j_page_1").set(validJournalEntryPayload(ALICE_UID, t1)));
  await assertSucceeds(journalCol.doc("j_page_2").set(validJournalEntryPayload(ALICE_UID, t2)));

  const page1 = await assertSucceeds(
    journalCol.where("status", "==", "OPEN").orderBy("updatedAt", "desc").limit(1).get()
  );
  const page2 = await assertSucceeds(
    journalCol
      .where("status", "==", "OPEN")
      .orderBy("updatedAt", "desc")
      .startAfter(page1.docs[0])
      .limit(1)
      .get()
  );
  if (page1.docs.length !== 1 || page2.docs.length !== 1 || page1.docs[0].id === page2.docs[0].id) {
    throw new Error("Expected cursor pagination to return two distinct pages");
  }

  // Cross-user composite query denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("journalEntries")
      .where("status", "==", "OPEN")
      .orderBy("updatedAt", "desc")
      .limit(25)
      .get()
  );

  // Enabled alerts composite query succeeds for owner
  const alertCol = aliceDb.collection("users").doc(ALICE_UID).collection("priceAlerts");
  await assertSucceeds(alertCol.doc("alert_mono").set(validPriceAlertPayload(ALICE_UID, t1)));
  await assertSucceeds(
    alertCol.where("enabled", "==", true).orderBy("updatedAt", "desc").limit(80).get()
  );
  await assertSucceeds(
    alertCol.doc("alert_mono").update({
      triggeredCount: 2,
      lastTriggeredAtMillis: 1700000000000,
      updatedAt: t2,
    })
  );
  // Decrementing triggeredCount or lastTriggeredAtMillis must fail
  await assertFails(
    alertCol.doc("alert_mono").update({
      triggeredCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    alertCol.doc("alert_mono").update({
      lastTriggeredAtMillis: 1600000000000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Gold holding create with mismatched externalId != docId must fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("goldHoldings")
      .doc("gold_doc_a")
      .set(validGoldHoldingPayload(ALICE_UID, "gold_doc_different", t1))
  );

  // Per-asset pricePredictions composite query succeeds for owner
  const predCol = aliceDb.collection("users").doc(ALICE_UID).collection("pricePredictions");
  await assertSucceeds(predCol.doc("pred_idx_1").set(validPricePredictionPayload(ALICE_UID, t1)));
  await assertSucceeds(
    predCol.where("tvSymbol", "==", "NASDAQ:NVDA").orderBy("createdAtMillis", "desc").limit(25).get()
  );
});


