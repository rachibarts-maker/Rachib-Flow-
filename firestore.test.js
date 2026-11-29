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

test("Unauthenticated users cannot read or write any user profile, project, scene, or photo", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      ageStatus: "VERIFIED_18_PLUS",
      credits: 50,
      preferredLanguage: "en-US",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("User profile creation, 18+ verification, credit deduction, and under-18 lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Valid create
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Creator",
      ageStatus: "UNVERIFIED",
      credits: 50,
      preferredLanguage: "en-US",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject massive credit inflation (> +50)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      credits: 5000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Valid 18+ verification update & credit deduction
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      birthYear: 1998,
      birthMonth: 5,
      birthDay: 14,
      ageStatus: "VERIFIED_18_PLUS",
      credits: 45,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob cannot read or modify Alice's profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ credits: 0 }));

  // Bob blocked if under 18, cannot unlock himself afterwards
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob Minor",
      birthYear: 2015,
      birthMonth: 1,
      birthDay: 1,
      ageStatus: "UNDER_18_BLOCKED",
      credits: 50,
      preferredLanguage: "en-US",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).update({
      ageStatus: "VERIFIED_18_PLUS",
      birthYear: 1990,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("FlowProject, FlowScene, and FlowPhoto CRUD parity and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Create project (no `id` field in payload, matching @DocumentId)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set({
      userId: ALICE_UID,
      title: "Neon Dhaka Rain",
      prompt: "Cyberpunk rain over Dhaka streets",
      style: "CINEMATIC",
      aspectRatio: "RATIO_16_9",
      voiceTone: "STORYTELLING",
      voiceLanguage: "bn-BD",
      voiceSpeed: 1.0,
      subtitlesEnabled: true,
      ambientMusic: "CINEMATIC_DRONE",
      queueStatus: "DRAFT",
      sceneCount: 1,
      totalDurationSec: 6,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject orphan scene on non-existent project
  await assertFails(
    aliceDb
      .collection("users").doc(ALICE_UID)
      .collection("projects").doc("missing_proj")
      .collection("scenes").doc("scene_1")
      .set({
        userId: ALICE_UID,
        projectId: "missing_proj",
        orderIndex: 0,
        title: "Orphan Scene",
        narration: "Narration text",
        visualPrompt: "Visual prompt",
        subtitleText: "Subtitle",
        cameraMotion: "ZOOM_IN",
        durationSec: 6,
        sceneStatus: "SCRIPTED",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Create valid scene inside existing project
  await assertSucceeds(
    aliceDb
      .collection("users").doc(ALICE_UID)
      .collection("projects").doc("proj_1")
      .collection("scenes").doc("scene_1")
      .set({
        userId: ALICE_UID,
        projectId: "proj_1",
        orderIndex: 0,
        title: "Opening Shot",
        narration: "Raindrops fall across glowing neon signs.",
        visualPrompt: "Cinematic wide angle neon street in rain",
        subtitleText: "Raindrops fall across glowing neon signs.",
        cameraMotion: "ZOOM_IN",
        durationSec: 6,
        sceneStatus: "SCRIPTED",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Partial update on scene with localImagePath
  await assertSucceeds(
    aliceDb
      .collection("users").doc(ALICE_UID)
      .collection("projects").doc("proj_1")
      .collection("scenes").doc("scene_1")
      .update({
        localImagePath: "/data/user/0/com.aistudio.rachibflow/files/scene_1.jpg",
        sceneStatus: "IMAGE_READY",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // List queries succeed for owner, fail for Bob
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").collection("scenes").get()
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").get());

  // Photo creation & rejection of extra `id` field
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("photos").doc("photo_1").set({
      userId: ALICE_UID,
      prompt: "Futuristic studio portrait",
      style: "REALISTIC",
      aspectRatio: "RATIO_1_1",
      photoStatus: "READY",
      localImagePath: "/data/files/photo_1.jpg",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("photos").doc("photo_2").set({
      id: "photo_2",
      userId: ALICE_UID,
      prompt: "Invalid id key",
      style: "REALISTIC",
      aspectRatio: "RATIO_1_1",
      photoStatus: "READY",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Notifications activity log parity
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_1").set({
      userId: ALICE_UID,
      title: "Success!",
      message: "Your video 'Neon Dhaka Rain' has finished generating. Tap to view.",
      status: "SUCCESS",
      projectId: "proj_1",
      createdAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("notifications").get()
  );
});
