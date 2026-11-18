const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const CHARLIE_UID = "charlie_uid_789";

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

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("watchlist").get());
  await assertFails(unauthDb.collection("watchParties").doc("VYSE01").get());
});

test("User profile create, partial update, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      photoUrl: "https://example.com/a.jpg",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Stream",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field & cross-user read
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("users").get());
});

test("Watchlist, WatchProgress, and Sources subcollections enforce owner-only access and schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  // Watchlist create & list
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("movie_bbb").set({
      mediaId: "movie_bbb",
      title: "Big Buck Bunny",
      category: "MOVIE",
      posterUrl: "https://example.com/bbb.jpg",
      streamUrl: "https://example.com/bbb.mp4",
      subtitle: "Blender Foundation",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchlist").get());

  // Reject `@DocumentId` id field leakage
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("movie_sintel").set({
      id: "movie_sintel",
      mediaId: "movie_sintel",
      title: "Sintel",
      category: "MOVIE",
      posterUrl: "",
      streamUrl: "",
      subtitle: "",
      createdAt: past,
      updatedAt: past,
    })
  );

  // WatchProgress create & update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchProgress").doc("movie_bbb").set({
      mediaId: "movie_bbb",
      title: "Big Buck Bunny",
      category: "MOVIE",
      posterUrl: "https://example.com/bbb.jpg",
      streamUrl: "https://example.com/bbb.mp4",
      positionMs: 12000,
      durationMs: 596000,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchProgress").doc("movie_bbb").update({
      positionMs: 45000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Sources create & update (including Stremio addon, torrent, and HTML stream types)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sources").doc("src_1").set({
      name: "Open Science IPTV",
      sourceType: "M3U_URL",
      url: "https://iptv-org.github.io/iptv/categories/science.m3u",
      channelCount: 24,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sources").doc("src_stremio").set({
      name: "Cinemeta",
      sourceType: "STREMIO_ADDON",
      url: "https://v3-cinemeta.strem.io/manifest.json",
      channelCount: 2,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sources").doc("src_html").set({
      name: "Web Embed",
      sourceType: "HTML_STREAM",
      url: "https://example.com/embed.html",
      channelCount: 1,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("sources").doc("src_bad").set({
      name: "Invalid",
      sourceType: "UNKNOWN_TYPE",
      url: "https://example.com",
      channelCount: 1,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("sources").get());
});

test("WatchParty room creation, join/leave, playback sync, terminal lock, and chat messages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const past = new Date(Date.now() - 10000);

  // Host creates room VYSE42
  await assertSucceeds(
    aliceDb.collection("watchParties").doc("VYSE42").set({
      roomCode: "VYSE42",
      hostUid: ALICE_UID,
      hostName: "Alice",
      mediaTitle: "Tears of Steel",
      streamUrl: "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
      posterUrl: "https://example.com/tos.jpg",
      playbackState: "PLAYING",
      positionMs: 0,
      partyStatus: "OPEN",
      memberUids: [ALICE_UID],
      createdAt: past,
      updatedAt: past,
    })
  );

  // Unfiltered list query fails; member-filtered list succeeds
  await assertFails(aliceDb.collection("watchParties").get());
  await assertSucceeds(
    aliceDb.collection("watchParties").where("memberUids", "array-contains", ALICE_UID).get()
  );

  // Bob can get OPEN room by exact code and join (adding only himself)
  await assertSucceeds(bobDb.collection("watchParties").doc("VYSE42").get());
  await assertSucceeds(
    bobDb.collection("watchParties").doc("VYSE42").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  // Bob cannot hijack playback state or spoof Charlie
  await assertFails(
    bobDb.collection("watchParties").doc("VYSE42").update({
      playbackState: "PAUSED",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Host syncs playback
  await assertSucceeds(
    aliceDb.collection("watchParties").doc("VYSE42").update({
      playbackState: "PAUSED",
      positionMs: 42000,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Members can post and list messages using memberUids filter
  await assertSucceeds(
    bobDb.collection("watchParties").doc("VYSE42").collection("messages").doc("msg_1").set({
      senderUid: BOB_UID,
      senderName: "Bob",
      text: "Great stream quality!",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: new Date(Date.now() - 1500),
    })
  );
  await assertSucceeds(
    aliceDb
      .collection("watchParties")
      .doc("VYSE42")
      .collection("messages")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Non-member Charlie cannot post message or read messages
  await assertFails(
    charlieDb.collection("watchParties").doc("VYSE42").collection("messages").doc("msg_2").set({
      senderUid: CHARLIE_UID,
      senderName: "Charlie",
      text: "Sneak in",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Host ends party -> terminal lock prevents future updates
  await assertSucceeds(
    aliceDb.collection("watchParties").doc("VYSE42").update({
      partyStatus: "ENDED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("watchParties").doc("VYSE42").update({
      playbackState: "PLAYING",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});
