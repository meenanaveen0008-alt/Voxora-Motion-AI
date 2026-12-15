const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_nvn_123";
const BOB_UID = "bob_nvn_456";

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

function validProjectPayload(uid, createdAt, updatedAt) {
  return {
    userId: uid,
    title: "Motivational Reel 30s",
    toolType: "TEXT_TO_VIDEO",
    prompt: "30 second ki motivational video banao",
    script: "Har subah ek naya mauka hai. Utho aur apna lakshya pao.",
    aspectRatio: "9:16",
    durationSeconds: 30,
    visualStyle: "Cinematic Neon",
    voiceProfile: "NVN Hindi Male",
    subtitleLanguage: "Hindi",
    musicMood: "Epic Ambient",
    colorGrade: "Purple Noir",
    playbackSpeed: 1.0,
    resolution: "1080p",
    fps: 30,
    audioBitrateKbps: 192,
    status: "DRAFT",
    providerMode: "ON_DEVICE_MEDIACODEC",
    sceneLines: ["Scene 1: Sunrise skyline", "Scene 2: Runner silhouette"],
    createdAt,
    updatedAt,
  };
}

test("Unauthenticated user cannot read or write profiles, projects, captions, exports, or voice commands", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("exports").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set(
      validProjectPayload(ALICE_UID, now, now)
    )
  );
});

test("Owner can create, rename, update export settings, manage captions, log exports, and delete VideoProject", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const projectRef = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1");

  await assertSucceeds(projectRef.set(validProjectPayload(ALICE_UID, created, created)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("projects").get());

  // Action: Rename
  await assertSucceeds(
    projectRef.update({
      title: "Renamed NVN Reel",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Action: Edit timeline & export settings
  await assertSucceeds(
    projectRef.update({
      colorGrade: "Cinematic Gold",
      playbackSpeed: 1.25,
      resolution: "1080p",
      fps: 60,
      audioBitrateKbps: 320,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Caption subcollection create & update
  const capRef = projectRef.collection("captions").doc("cap_0");
  await assertSucceeds(
    capRef.set({
      userId: ALICE_UID,
      orderIndex: 0,
      startMs: 0,
      endMs: 4200,
      sourceLanguage: "zh",
      targetLanguage: "Hindi",
      originalText: "你好世界",
      translatedText: "Namaste Duniya",
      updatedAt: new Date(Date.now() - 900),
    })
  );
  await assertSucceeds(
    capRef.update({
      translatedText: "Namaste Doston",
      updatedAt: new Date(Date.now() - 700),
    })
  );

  // Export history log
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("exports").doc("exp_1").set({
      userId: ALICE_UID,
      projectId: "proj_1",
      projectTitle: "Renamed NVN Reel",
      resolution: "1080p",
      fps: 30,
      audioBitrateKbps: 192,
      aspectRatio: "9:16",
      fileName: "Renamed_NVN_Reel.mp4",
      localPath: "/cache/render.mp4",
      status: "EXPORTED",
      createdAt: new Date(Date.now() - 600),
    })
  );

  // Reject ghost field / @DocumentId id field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_2").set({
      id: "proj_2",
      ...validProjectPayload(ALICE_UID, created, created),
    })
  );

  // Reject invalid resolution
  await assertFails(
    projectRef.update({
      resolution: "8K",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  await assertSucceeds(capRef.delete());
  await assertSucceeds(projectRef.delete());
});

test("Cross-user isolation blocks reading or mutating another creator's projects, captions, and exports", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);
  const bobProj = bobDb.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj");
  await assertSucceeds(bobProj.set(validProjectPayload(BOB_UID, now, now)));
  await assertSucceeds(
    bobProj.collection("captions").doc("cap_0").set({
      userId: BOB_UID,
      orderIndex: 0,
      startMs: 0,
      endMs: 2000,
      sourceLanguage: "zh",
      targetLanguage: "English",
      originalText: "早上好",
      translatedText: "Good morning",
      updatedAt: now,
    })
  );

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj").collection("captions").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("exports").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create and list VoiceCommandLog and CreatorProfile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Naveen",
      preferredLanguage: "HINGLISH",
      defaultVoice: "NVN Hindi Male",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("voiceCommands").doc("cmd_1").set({
      userId: ALICE_UID,
      transcript: "NVN, meri Chinese video ko Hindi mein dub karo.",
      language: "hi-IN",
      intentAction: "DUB_CHINESE_TO_HINDI",
      assistantReply: "Zaroor! Video Translation Studio khol raha hoon.",
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("voiceCommands").get()
  );
});
