# Lab: Accessing Device Peripherals — Update and Delete a Person's Photo

## Abbreviations used in this document

| Abbreviation | Full term |
|---|---|
| UI | User Interface |
| APK | Android Package (the installable app file format) |
| DB | Database |
| DAO | Data Access Object |
| JPEG | Joint Photographic Experts Group (an image file format) |
| URI | Uniform Resource Identifier |

**Starting project:** `JetPackNavigatePeopleRoomCrudPhotoStarter.zip` — `JetPackNavigatePeopleRoomCrud` with a camera feature already fully built and working: tap the circular photo placeholder on `PersonDetailsScreen`, grant the camera permission, take a picture, and it's saved and displayed — persisting across navigation and app restarts. **Taking a first photo is entirely solved for you.** Nothing about permissions, `FileProvider`, or `ActivityResultContracts` is this lab's work — that's all explained in the lecture and already working in the code you're starting from. **Today's work is narrower and more specific: what happens to a photo file on disk when it's replaced or when its person is deleted.** Right now, the answer is "nothing," and that's the bug this lab fixes.

**You will need:** a running emulator or physical device (API level 23 or higher) with a working camera (the emulator's default simulated camera is enough), and about ninety minutes.

By the end of this lab, retaking a person's photo will delete the file the old photo was stored in, and deleting a person will delete whatever photo file they had — in both cases, without ever leaving an orphaned JPEG behind on disk.

---

## Table of contents

- [Learning objectives](#learning-objectives)
- [0. Unpack the starter and confirm it builds](#0-unpack-the-starter-and-confirm-it-builds)
- [1. See the bug for yourself, before fixing it](#1-see-the-bug-for-yourself-before-fixing-it)
- [2. Delete the old file when a photo is retaken](#2-delete-the-old-file-when-a-photo-is-retaken)
- [3. Delete the photo file when a person is deleted](#3-delete-the-photo-file-when-a-person-is-deleted)
- [4. Checkpoint: prove both fixes with the real filesystem, not just the UI](#4-checkpoint-prove-both-fixes-with-the-real-filesystem-not-just-the-ui)
- [Wrap-up](#wrap-up)
- [Self-check](#self-check)
- [Exercise](#exercise)

---

## Learning objectives

By the end of this lab, you should be able to:

1. Explain why `newPhotoFile`'s timestamp-based naming means retaking a photo creates a brand-new file rather than overwriting the old one — and why that's exactly what makes the old file silently orphaned if nothing deletes it.
2. Delete a file from this app's own private storage (`java.io.File.delete()`), at the correct point relative to the corresponding Room write, given that the two operations are not atomic and either one could fail independently of the other.
3. Extend an existing delete flow (`onDeletePerson`) to also clean up a resource — a photo file — that the row being deleted was responsible for, without that cleanup leaking into a screen composable that has no business knowing photos exist.
4. State, concretely, what "orphaned file" means in this context, and verify directly on the filesystem (not just by looking at the UI) whether one was left behind.

---

## 0. Unpack the starter and confirm it builds

Unzip `JetPackNavigatePeopleRoomCrudPhotoStarter.zip`. Open it in Android Studio and let Gradle sync. Then:

```bash
./gradlew assembleDebug
```

✅ **Checkpoint:** this succeeds with no changes from you. Install and run it, tap into any person's details, tap the photo circle, grant the camera permission the first time you're asked, and take a photo. It should appear in the circular placeholder immediately and still be there if you force-stop and relaunch the app. If any of that doesn't work, stop here and resolve it first — everything below assumes the photo feature already works exactly as described.

Take a few minutes to look at what's already there, in `app/src/main/java/.../`:

- **`Person.kt`** — `photoPath: String? = null` is already a field on the entity.
- **`PhotoFiles.kt`** — `newPhotoFile(context, personId)` creates a new, empty, timestamped `File` in this app's private `filesDir/photos/`; `uriForPhotoFile(context, file)` turns a `File` into the `content://` `Uri` the camera app needs.
- **`MainActivity.kt`** — `PersonPhoto` owns the whole permission → camera → result flow, and calls `onPhotoTaken(photoPath: String)` once a photo is confirmed. `PeopleNavHost` turns that into `dao.update(person.copy(photoPath = newPhotoPath))`. `onDeletePerson` already exists, and already removes a person's row from `people` — it just doesn't yet do anything about a file that row's `photoPath` was pointing at.

Nothing about the Gradle setup changes in this lab — no new dependencies, no new permissions. Everything you need is either already on the classpath or already in `java.io.File`'s own API.

---

## 1. See the bug for yourself, before fixing it

Don't take the lab's word for it — reproduce both halves of the bug first, directly, so the fix actually means something when you get there.

**Half 1 — retaking a photo.** Take a photo of one person. Then tap the photo circle again and take a second photo of the same person. The new photo replaces the old one on screen, exactly as you'd expect. Now look at what's actually on disk:

```bash
adb shell run-as <applicationId> ls -la files/photos/
```

(`<applicationId>` is `com.example.jetpacknavigatepeopleroomcrudphoto` for this project, unless you changed it.) **You'll see two files for that one person, not one** — the original timestamped JPEG is still sitting there, even though nothing in the UI can ever show it again. That's an orphan: disk space this app is using, for a file no code path will ever read again.

**Half 2 — deleting a person.** Take a photo of a different person, confirm it shows up, then tap that person's delete icon on the list screen. The row disappears from the list, same as always. Check the filesystem again:

```bash
adb shell run-as <applicationId> ls -la files/photos/
```

**That person's photo file is still there too** — nothing about `onDeletePerson` ever looked at `photoPath` before removing the row.

Neither of these crashes anything, and neither is visible from the UI at all — which is exactly why this kind of bug survives in real apps for a long time before anyone notices, usually as "why does this app's storage keep growing for no reason."

---

## 2. Delete the old file when a photo is retaken

**Where this has to happen, and why it's not simply "add one line inside `PersonPhoto`."** `PersonPhoto`'s `takePictureLauncher` callback already knows the brand-new file (`pendingPhotoFile`) the instant a photo is confirmed — but it does **not** know what the *previous* `photoPath` was. That value belongs to `person.photoPath`, which `PersonPhoto` already receives as a parameter. Start there:

```kotlin
val takePictureLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.TakePicture()
) { success ->
    val file = pendingPhotoFile
    if (success && file != null) {
        onPhotoTaken(file.absolutePath)
        // Your deletion of the old file belongs somewhere around here.
    }
    pendingPhotoFile = null
}
```

**Think before writing code: which object actually deletes a file, and what does it return?** `java.io.File` has a `.delete()` method directly — `File(oldPath).delete()` — which returns a `Boolean` (`true` if a file was actually there and removed, `false` if it didn't exist or couldn't be deleted for some other reason, such as a permissions problem). It does **not** throw an exception if the file is already gone.

**A design question worth answering before you write a single line: should the old file's deletion happen in `PersonPhoto`, or in `PeopleNavHost`'s `onPhotoTaken` wiring?** Both are technically possible — `PersonPhoto` has `person.photoPath` available, and `PeopleNavHost`'s `onPhotoTaken` lambda also has `person` in scope, from the same closure `onUpdatePerson` already uses. Decide which one keeps `PersonPhoto` and `PeopleNavHost` doing the jobs they already do elsewhere in this app — one composable owning "everything camera-shaped," the other owning "everything database-shaped" — and put the file deletion on whichever side of that line it actually belongs on. There is a correct answer here, and it follows directly from a pattern this app already uses everywhere else; don't guess, reason it out from the existing code.

**One more thing to decide, not just implement: *when*, relative to the `dao.update(...)` call, should the delete happen?** The new `photoPath` write to Room and the old file's deletion are two separate operations — neither is guaranteed by anything to succeed or fail together. Think through, concretely: what's the worst outcome if you delete the old file *before* confirming the new `photoPath` was actually written to Room successfully? What's the worst outcome if you do it the other way around? There's no single universally-correct ordering for every possible app — but there is a better and a worse choice *here*, given what this app does and doesn't do with errors elsewhere (look at how `onPhotoTaken`'s existing `scope.launch { dao.update(...) }` handles — or doesn't handle — a failed write, for a clue).

✅ **Checkpoint:** retake a photo for a person who already has one. Run `adb shell run-as <applicationId> ls -la files/photos/` again — you should see exactly **one** file for that person, not two, and it should be the new one (check the timestamp in the filename).

---

## 3. Delete the photo file when a person is deleted

This one has a more clear-cut answer than section 2, because there's only one place in this app that ever calls `dao.delete(person)` at all:

```kotlin
onDeletePerson = { person ->
    scope.launch { dao.delete(person) }
}
```

**`person` here is the full `Person` object — including its `photoPath` — at the exact moment delete was requested.** That's everything you need: if `person.photoPath` is non-null, there's a file at that path to remove; if it's `null`, this person never had a photo, and there's nothing to do.

**Think about ordering here too, not just the happy path.** `dao.delete(person)` removes the row from `people`; deleting the file removes the JPEG from disk. Walk through what each of the four combinations of (row deleted / not deleted) × (file deleted / not deleted) actually leaves behind, and decide which of those four states is the least bad to end up in if something goes wrong partway through — then write the code so that's the state a failure actually produces, rather than picking an ordering arbitrarily and hoping nothing fails.

**Keep `PeopleListScreen` exactly as uninvolved in this as it already is.** `PeopleListScreen` calls `onDeletePerson(person)` and has never known anything about `dao`, `scope`, or (now) files — don't let that change. This fix belongs entirely inside `PeopleNavHost`'s existing `onDeletePerson` lambda, alongside the `dao.delete(person)` call already there.

✅ **Checkpoint:** delete a person who has a photo. Confirm they're gone from the list (as always), then check the filesystem — their photo file should be gone too. Delete a person who has **no** photo (`photoPath == null`) and confirm nothing crashes — this is the case most worth testing deliberately, since it's the one a naive `File(person.photoPath!!).delete()` would crash on.

---

## 4. Checkpoint: prove both fixes with the real filesystem, not just the UI

```bash
./gradlew installDebug
```

1. Take a photo of Ada. Retake it twice more. Run `adb shell run-as <applicationId> ls -la files/photos/` — exactly one file should exist for Ada, no matter how many times you retook her photo.
2. Take a photo of Bob. Delete Bob from the list. Confirm his file is gone from `files/photos/` too.
3. Delete Cleo, who has never had a photo taken. Confirm this doesn't crash, and confirm nothing in `files/photos/` changes as a result (there was nothing of hers to remove).
4. Force-stop and relaunch the app. Everyone's remaining data and photos should still be exactly as you left them — these fixes should not have introduced any regression in the ordinary add/update/display behavior from before this lab.

If step 1 still shows more than one file per person, re-check *where* you placed the old file's deletion relative to `pendingPhotoFile`/`onPhotoTaken` in section 2 — it's easy to accidentally delete the *new* file's path instead of the *old* one if the two get mixed up.

---

## Wrap-up

The camera feature itself — permissions, `FileProvider`, launching the system camera app — was this lab's given starting point, not its subject. The actual work here was a much more general problem that has nothing to do with cameras specifically: **this app now owns a resource (a file on disk) whose lifetime is supposed to track a database row's lifetime, and two of the three places that relationship can break (retaking a photo, deleting a person) had no code keeping them in sync.** Both fixes required the same two decisions, asked twice: *who* is responsible for deleting a file this app itself created (a question answered by which composable already owns the relevant data — `PersonPhoto` for `person.photoPath`, `PeopleNavHost` for the `dao.delete` call site), and *when*, relative to the corresponding database write, that deletion should happen (a question with no single universal answer, settled instead by thinking through what each possible failure leaves behind). This same two-question shape will come up again anywhere an app manages a resource — a file, a network subscription, a hardware handle — whose lifetime is supposed to track something else's.

---

## Self-check

1. Why does retaking a photo create a brand-new file instead of overwriting the old one in place? (Look at `newPhotoFile`'s filename if you don't remember.)
2. `File(path).delete()` returns a `Boolean` rather than throwing when the file doesn't exist. Why does that matter for the "delete a person who has no photo" case in section 3?
3. You placed the old-file deletion in either `PersonPhoto` or `PeopleNavHost`. State which one you chose, and the one sentence that justifies it in terms of what each composable is already responsible for elsewhere in this app.
4. The database write and the file deletion, in both sections 2 and 3, are not atomic — one can succeed while the other fails. Name one concrete way that could happen on a real device, and state which of the two operations you chose to do first, and why that ordering leaves the least-bad result if the second one fails.
5. Why should this fix never be placed inside `PeopleListScreen` or `PersonDetailsScreen` themselves?

---

## Exercise

This lab's fixes assume a person has at most one photo file "live" at any moment — the previous one is deleted the instant a new one replaces it. A different, reasonable design would instead **keep every photo ever taken of a person**, as a small history, and let the user pick which one is "current" without losing the others.

Sketch (in comments or a short written note — this does not need to be implemented) what would have to change: what new field or table would need to exist, what would happen to section 2's "delete the old file" logic under this new design, and whether `Person.photoPath` as a single nullable `String` is still the right shape for this, or whether it should become something else entirely.
