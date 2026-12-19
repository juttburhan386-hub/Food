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
const ADMIN_UID = "admin_789";
const ADMIN_EMAIL = "juttburhan386@gmail.com";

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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("recipes").where("published", "==", true).get());
  await assertFails(unauthDb.collection("categories").where("published", "==", true).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("shopping_items")
      .doc("item_1")
      .set({
        name: "Milk",
        amount: "1",
        unit: "cup",
        recipeTitle: "Pasta",
        purchased: false,
        createdAt: new Date(Date.now() - 1000),
        updatedAt: new Date(Date.now() - 1000),
      })
  );
});

test("User profile isolation: owner CRUD succeeds, cross-user & PII list fail, ghost field fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      preferredLanguage: "en",
      darkMode: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Partial update allowed fields
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "ur",
      darkMode: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read/write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked" }));

  // Non-admin cannot list all users (PII protection)
  await assertFails(aliceDb.collection("users").get());

  // Shadow/Ghost field rejected
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      email: "bob@example.com",
      preferredLanguage: "en",
      darkMode: false,
      isAdmin: true,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("User favorites, shopping_items, and recently_viewed subcollections enforce user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorites").doc("creamy_pasta").set({
      recipeId: "creamy_pasta",
      title: "Creamy Pasta",
      category: "Italian Food",
      imageKey: "pasta",
      createdAt: past,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("favorites").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("favorites").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("shopping_items").doc("item_milk").set({
      name: "Heavy Cream",
      amount: "1",
      unit: "cup",
      recipeTitle: "Creamy Pasta",
      purchased: false,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("shopping_items").doc("item_milk").update({
      purchased: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("shopping_items").doc("item_milk").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("shopping_items").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recently_viewed").doc("creamy_pasta").set({
      recipeId: "creamy_pasta",
      viewedAt: past,
    })
  );
});

test("Recipes and Categories: email spoofing blocked, verified admin CRUD succeeds, filtered list succeeds", async () => {
  const spoofedAdminDb = testEnv.authenticatedContext(BOB_UID, {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  const verifiedAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const regularUserDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();

  const past = new Date(Date.now() - 5000);
  const validRecipe = {
    title: "Creamy Garlic Pasta",
    description: "Silky garlic parmesan fettuccine.",
    category: "Italian Food",
    cuisine: "Italian",
    difficulty: "Easy",
    prepMinutes: 10,
    cookMinutes: 15,
    servings: 4,
    vegetarian: true,
    featured: true,
    popular: true,
    dailySpecial: true,
    imageKey: "pasta",
    calories: 520,
    proteinGrams: 18,
    carbsGrams: 54,
    fatGrams: 26,
    ingredients: [{ name: "Fettuccine", amount: "200", unit: "g" }],
    steps: ["Boil pasta in salted water.", "Toss with cream and parmesan."],
    translations: {
      ur: {
        title: "کریمی گارلک پاستا",
        description: "مزیدار کریمی پاستا۔",
        ingredients: [{ name: "پاستا", amount: "200", unit: "گرام" }],
        steps: ["نمکین پانی میں پاستا ابالیں۔"],
      },
    },
    baseRating: 4.8,
    published: true,
    authorId: ADMIN_UID,
    createdAt: past,
    updatedAt: past,
  };

  // Unverified email spoof must fail
  await assertFails(
    spoofedAdminDb.collection("recipes").doc("creamy_pasta").set({ ...validRecipe, authorId: BOB_UID })
  );

  // Regular user cannot create/edit/delete recipes
  await assertFails(
    regularUserDb.collection("recipes").doc("creamy_pasta").set({ ...validRecipe, authorId: ALICE_UID })
  );

  // Verified admin creates recipe & category
  await assertSucceeds(
    verifiedAdminDb.collection("recipes").doc("creamy_pasta").set(validRecipe)
  );
  await assertSucceeds(
    verifiedAdminDb.collection("categories").doc("cat_italian").set({
      name: "Italian Food",
      iconKey: "italian",
      sortOrder: 1,
      published: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Regular user filtered query succeeds, unfiltered query fails
  await assertSucceeds(
    regularUserDb.collection("recipes").where("published", "==", true).get()
  );
  await assertFails(regularUserDb.collection("recipes").get());
  await assertSucceeds(
    regularUserDb.collection("categories").where("published", "==", true).get()
  );
  await assertFails(regularUserDb.collection("categories").get());
});

test("Reviews: one review per userId, valid rating bounds, filtered list succeeds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("recipes").doc("creamy_pasta").collection("reviews").doc(ALICE_UID).set({
      recipeId: "creamy_pasta",
      userId: ALICE_UID,
      authorName: "Alice",
      rating: 5,
      comment: "Best pasta ever!",
      published: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Alice cannot impersonate Bob's review doc
  await assertFails(
    aliceDb.collection("recipes").doc("creamy_pasta").collection("reviews").doc(BOB_UID).set({
      recipeId: "creamy_pasta",
      userId: ALICE_UID,
      authorName: "Alice",
      rating: 5,
      comment: "Spoof",
      published: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Out-of-bounds rating rejected
  await assertFails(
    bobDb.collection("recipes").doc("creamy_pasta").collection("reviews").doc(BOB_UID).set({
      recipeId: "creamy_pasta",
      userId: BOB_UID,
      authorName: "Bob",
      rating: 6,
      comment: "Invalid",
      published: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Filtered reviews query succeeds; unfiltered fails
  await assertSucceeds(
    bobDb
      .collection("recipes")
      .doc("creamy_pasta")
      .collection("reviews")
      .where("published", "==", true)
      .get()
  );
  await assertFails(
    bobDb.collection("recipes").doc("creamy_pasta").collection("reviews").get()
  );
});
