const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function validPromptPayload(uid, ts = pastDate()) {
  return {
    userId: uid,
    title: "资深架构师代码审查",
    content: "请以资深架构师身份审查以下 {{语言}} 代码：\n{{代码}}",
    description: "全面评估代码性能、安全与可维护性",
    category: "CODING",
    roleType: "SYSTEM",
    tags: ["代码审查", "架构"],
    pinned: false,
    usageCount: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validSessionPayload(uid, ts = pastDate()) {
  return {
    userId: uid,
    title: "架构优化讨论",
    modelId: "gemini-4-hydrogen",
    thinkingLevel: "LOW",
    systemPrompt: "你是一位严谨的技术顾问",
    systemPromptTitle: "技术顾问",
    temperature: 0.7,
    topP: 0.95,
    maxOutputTokens: 4096,
    outputMode: "MARKDOWN",
    messageCount: 0,
    pinned: false,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validMessagePayload(uid, sessionId, role = "USER", ts = pastDate()) {
  return {
    userId: uid,
    sessionId,
    role,
    text: "请帮我分析协程取消的注意事项。",
    modelId: "gemini-4-hydrogen",
    thinkingLevel: "LOW",
    hasAttachment: false,
    ttftMs: 420,
    totalMs: 1850,
    outputMode: "MARKDOWN",
    createdAt: ts,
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

// --- PROMPTS COLLECTION SECURITY & PARITY TESTS ---

test("Unauthenticated user: denied all prompt, session, and message access", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("prompts").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("prompts")
      .doc("prompt_1")
      .set(validPromptPayload(ALICE_UID))
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("sessions").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_1")
      .collection("messages")
      .get()
  );
});

test("PromptTemplate: owner CRUD, partial updates, usage increment, and anti-spoofing bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  const promptRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("prompts")
    .doc("prompt_1");

  // 1. Valid Kotlin-mirrored create succeeds (no @DocumentId `id` field)
  await assertSucceeds(promptRef.set(validPromptPayload(ALICE_UID, created)));

  // 2. Owner list & get succeed
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("prompts").get());
  await assertSucceeds(promptRef.get());

  // 3. Cross-user read/update/delete denied
  const bobPromptRef = bobDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("prompts")
    .doc("prompt_1");
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("prompts").get());
  await assertFails(bobPromptRef.get());
  await assertFails(bobPromptRef.update({ title: "Hijacked", updatedAt: pastDate(1000) }));
  await assertFails(bobPromptRef.delete());

  // 4. Valid partial edit succeeds
  await assertSucceeds(
    promptRef.update({
      title: "高级架构审查",
      pinned: true,
      updatedAt: pastDate(2000),
    })
  );

  // 5. Valid usageCount increment by +1 succeeds; jumping by +5 fails
  await assertSucceeds(
    promptRef.update({
      usageCount: 1,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    promptRef.update({
      usageCount: 6,
      updatedAt: pastDate(500),
    })
  );

  // 6. Immutable createdAt mutation fails
  await assertFails(
    promptRef.update({
      createdAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );

  // 7. Shadow ghost field & @DocumentId `id` field fail on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("prompts")
      .doc("prompt_ghost")
      .set({ ...validPromptPayload(ALICE_UID, created), id: "prompt_ghost" })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("prompts")
      .doc("prompt_future")
      .set(validPromptPayload(ALICE_UID, new Date(Date.now() + 60000)))
  );

  // 8. Owner delete succeeds
  await assertSucceeds(promptRef.delete());
});

// --- SESSIONS & MESSAGES SECURITY & PARITY TESTS ---

test("ChatSession & ChatMessage: parent gate, model/thinking validation, and immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  const sessionRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("sessions")
    .doc("sess_1");

  // 1. Creating message before parent session exists MUST fail (Parent Gate)
  await assertFails(
    sessionRef
      .collection("messages")
      .doc("msg_orphan")
      .set(validMessagePayload(ALICE_UID, "sess_1", "USER", created))
  );

  // 2. Invalid ThinkingLevel (MINIMAL on gemini-4-hydrogen) MUST fail
  await assertFails(
    sessionRef.set({
      ...validSessionPayload(ALICE_UID, created),
      modelId: "gemini-4-hydrogen",
      thinkingLevel: "MINIMAL",
    })
  );

  // 3. Valid session create succeeds
  await assertSucceeds(sessionRef.set(validSessionPayload(ALICE_UID, created)));

  // 4. Valid parameter update (switching to gemini-3.5-flash-lite with MINIMAL) succeeds
  await assertSucceeds(
    sessionRef.update({
      modelId: "gemini-3.5-flash-lite",
      thinkingLevel: "MINIMAL",
      temperature: 0.4,
      updatedAt: pastDate(3000),
    })
  );

  // 5. Creating valid message once parent session exists succeeds
  const msgRef = sessionRef.collection("messages").doc("msg_1");
  await assertSucceeds(msgRef.set(validMessagePayload(ALICE_UID, "sess_1", "USER", created)));

  // 6. Querying messages ordered by createdAt (mirrors StudioRepository.observeMessages) succeeds
  await assertSucceeds(sessionRef.collection("messages").orderBy("createdAt", "asc").get());

  // 7. Updating an immutable message MUST fail
  await assertFails(msgRef.update({ text: "Tampered message" }));

  // 8. Updating session messageCount & title succeeds
  await assertSucceeds(
    sessionRef.update({
      title: "协程取消分析",
      messageCount: 1,
      updatedAt: pastDate(1000),
    })
  );

  // 9. Cross-user access to Alice's session & messages denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("sessions").doc("sess_1").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_1")
      .collection("messages")
      .get()
  );

  // 10. Owner deletes message and session cleanly
  await assertSucceeds(msgRef.delete());
  await assertSucceeds(sessionRef.delete());
});
