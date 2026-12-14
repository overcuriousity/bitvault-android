# Manual checks

Run on a device or emulator before a release; the unit tests cannot cover these. Use a local
bitvault 2026.12.1 or newer (`cargo run`), either over https with a publicly trusted certificate
or with `insecure_http` and "Allow plain http" on (a local address only).

Install: `./gradlew :app:installDebug` (or `adb install app/build/outputs/apk/debug/app-debug.apk`).

## First run and settings

- [ ] Open BitVault from the launcher: the home box shows. Tap the settings icon: Settings shows,
      Back returns to the box. Enter a public https address and tap Check: the instance title and
      version show.
- [ ] Enter `http://192.168.x.y:port` with "Allow plain http" off, tap Check: "Enter an https
      address, or allow plain http for a local address." Turn the switch on, Check: title shows.
- [ ] `http://example.org` with the switch on: the same address sentence (not a local address).
- [ ] An address that does not answer: "The server could not be reached. …"
- [ ] A server older than 2026.12.1: "This server is too old for the app. …"
- [ ] A self-signed https server: "The server's certificate is not trusted by this phone. …"
      Installing that certificate as a user CA does not change this (system store only).
- [ ] With `uploader_password` set on the server and none saved, share something: the sheet
      shows "This server needs an uploader password. Add it in Settings.", Create is disabled,
      and Settings opens in the sheet; after Save the share continues with the same content.
- [ ] With `uploader_password` set on the server: the Uploader password field shows; a wrong one
      gives "The uploader password is missing or wrong. …" on create; the right one works.
- [ ] Type an uploader password with an umlaut (e.g. `Passwört`) and Save: the field shows "The
      uploader password can only use plain ASCII characters.", nothing is saved, and the typed
      password stays in the field.
- [ ] Change the address to another server and Save: the saved uploader password is dropped.
- [ ] Defaults offer only the server's privacy levels and expiry choices; Save stores them.

## Home box and opening pastes

Use bitvault 2026.12.2 or newer (with `lookup`) unless a check says otherwise. Make the pastes
on the web.

- [ ] Fresh install, nothing saved: type text, Submit: Settings opens ("your text waits here");
      after Save the text goes on (here: the share sheet for it). Back from Settings instead
      returns to the box with the text still in it.
- [ ] Submit stays disabled while the box is empty or only spaces.
- [ ] Type the words of an Unlisted text paste as `apple banana cherry`, as `Apple-Banana-Cherry`,
      as 4-letter prefixes (`appl bana cher`), and paste its full link and its short link: each
      opens the contents screen with the same paste.
- [ ] Contents: the words large, "Expires in …" or "Never expires", the text selectable (long
      press selects), Copy puts it on the clipboard, Share offers other apps (not BitVault).
- [ ] A link paste (made with a URL as the content): the link shows; Open link opens the browser.
- [ ] A paste with files: their names, and Open in browser opens the paste's page.
- [ ] A paste with files and a read limit (e.g. 3): Open in browser shows "Opening the page counts
      as another read." next to it. Opening the last read's files (burned): no Open in browser, only
      "This was the last read. The paste is gone now."
- [ ] Copy on a Private or Secret paste's text: the clipboard preview (Android 13+) hides it.
- [ ] After a paste opens, Back shows an empty box.
- [ ] Text that is no paste's address (e.g. `hello world`): the share sheet opens with it as its
      text; after Done or Close the box is empty.
- [ ] Very long text in the box (paste 1 MB): no lookup request reaches the server (server log),
      it goes straight to creating. With a server text limit below its size: "The text can be at
      most … KB." and the text stays in the box. With a limit above it: the share sheet, or "That
      text is too long to pass on here. …" — never a crash.
- [ ] Only text that could be an address is looked up (server log: no `POST /api/v1/lookup` for
      prose, a password like `hunter2!`, four words such as `correct horse battery staple`, or a
      link to another host). A Secret paste whose text is itself three BIP39 words still reaches
      `/lookup` first (accepted: such text is an address).
- [ ] Type text, rotate the phone, switch dark mode: the text stays in the box. Type text, put the
      app in the background, `adb shell am kill org.overcuriousity.bitvault`, return: the box is
      empty.
- [ ] A Private password typed with a line break (paste one in): "That password does not open
      this paste. …", no request reaches the server.
- [ ] Known: Cancel on "Asking the server…" after the read was already sent may lose a
      burn-after-reading paste (the server counted the read; the app dropped the answer).
- [ ] Old server (2026.12.1, no `lookup`): typing a paste's words creates a new paste with those
      words as its text; no "not found" sentence.
- [ ] Private paste made on the web: typing its words shows the password field. A wrong
      password: "That password does not open this paste. …" and the field is empty; the right
      one (also one with an umlaut, e.g. `Passwört`, set on the web) shows the text.
- [ ] Secret paste made on the web (text and one file): the password field shows; "Deriving the
      key…" while it opens; the text and the file name match; Open in browser opens its page.
- [ ] Secret paste with burn after 1 read: the password screen says it was the last read; a
      wrong password, then the right one, opens it without a second request (server log: one
      GET). The contents say "This was the last read. The paste is gone now." Rotating the phone
      on the contents screen keeps them and reads nothing again.
- [ ] Unlisted paste with burn after 1 read: the contents show its text and the "gone now"
      line; Back, then typing the words again: a new paste is created (the old one is gone).
- [ ] Too many lookups in a row (lookup budget): "Too many tries in a short time. Wait a minute
      and try again." and Back returns to the box.
- [ ] Airplane mode on Submit: "The server could not be reached. …" and Back.
- [ ] On the contents screen and on the password screen (with a password typed): put the app in
      the background, `adb shell am kill org.overcuriousity.bitvault`, return: the empty box
      shows; nothing was read again (server log), no password restored.
- [ ] System Back on every screen but the box returns to the box; on the box it leaves the app.

## Sharing

From another app (browser, gallery, files), share to "BitVault paste":

| Share | Unlisted | Private | Secret |
|---|---|---|---|
| Text | [ ] | [ ] | [ ] |
| A link | [ ] | [ ] | [ ] |
| One photo | [ ] | [ ] | [ ] |
| Three files | [ ] | [ ] | [ ] |

For each:

- [ ] The sheet sits over the sending app and shows the first three lines, or the file names and
      total size.
- [ ] Private and Secret: Create stays disabled until a password is typed.
- [ ] Secret: "Deriving key (n of m)…" shows (m is 2 plus the number of files), then the upload
      percent; Cancel stops it and returns to the sheet with the password field empty.
- [ ] Secret with a large file: while "Deriving key…" shows, tap the scrim above the sheet, swipe
      the sheet down and press Back: none of these closes it or stops the create.
- [ ] The result shows the words as `apple · banana · cherry`, a QR code that a second phone
      scans to the short link (or the full link without a short host), "Expires in …" or "Never
      expires", the privacy, and for Private and Secret "The reader also needs the password."
- [ ] Copy words, Copy link and Share link work; Share link does not offer BitVault itself.
- [ ] Done closes back to the sending app, without the options sheet flashing first.
- [ ] Secret: open the link in a browser, enter the password; the text and the file names and
      contents match what was shared.

## Auto-apply

- [ ] Fresh install: "Apply defaults without asking" is off, and every share opens the sheet.
- [ ] "Apply defaults without asking" on, default Unlisted: a share goes straight to the result.
- [ ] Same with default Private or Secret: the sheet still opens and asks for the password.
- [ ] Default Secret with auto-apply on, then remove `secret` from the server's privacy levels and
      restart it: a share opens the sheet with "Your default privacy is no longer offered by this
      server. Choose again." and nothing is created until Create is tapped. Same for a removed
      default expiry ("Your default expiry is no longer offered …").
- [ ] Switch off: the sheet always opens.

## Errors and edge cases

- [ ] No address saved yet: sharing opens Settings inside the sheet ("your share waits here");
      after Save the share continues with the same text or files.
- [ ] A file over the server's limit: the sheet stays open with "Files can be at most … MB
      together." A Secret file over `max_secret_file_mb`: "Secret files can be at most … MB."
- [ ] Change the server's config between opening the sheet and Create so an option is refused
      (e.g. remove an expiry choice and restart): the sheet reopens with the server's sentence and
      the new choices; options still offered keep what was chosen in the sheet.
- [ ] Too many creates in a row (rate limit): "Too many pastes in a short time. …"
- [ ] Rotate the phone with the sheet open and a password typed: the sheet stays; the password
      field is empty (not restored).
- [ ] Auto-apply on, Unlisted default: share, wait for the result, put the app in the background,
      `adb shell am kill org.overcuriousity.bitvault`, return to it: the sheet opens, no second
      paste is created (check the server's list). Same while "Creating…" is showing.
- [ ] Type a password, then `adb shell am kill org.overcuriousity.bitvault` with the app in the
      background and return to it: the share is read again, no password is restored.
- [ ] Airplane mode during upload: "The server could not be reached. …", Back returns to the sheet.
- [ ] Light and dark system theme: colours follow bitvault's; text stays readable.
- [ ] Launcher icon: the bitvault mark on its blue square; themed icons (Android 13+) show the
      outline variant.

## Hostile or broken shares

- [ ] A `file://` URI is never opened. From adb:
      `adb shell am start -a android.intent.action.SEND -t '*/*' --eu android.intent.extra.STREAM file:///data/data/org.overcuriousity.bitvault/shared_prefs/secrets.xml -n org.overcuriousity.bitvault/.ShareActivity`
      shows "That share could not be read. Share it again from the app it came from." with only
      Close, and nothing is uploaded (server log). With `--es android.intent.extra.TEXT hi` added,
      only the text is offered, without a file.
- [ ] A slow provider (a file from a cloud app that is not downloaded yet) shows "Asking the
      server…"/Loading rather than freezing; no "app not responding" dialog.
- [ ] A malformed extra (e.g. `--es android.intent.extra.STREAM notauri`, a String where a Uri
      is expected) gives a plain sentence ("could not be read", or "Nothing came with this
      share" where Android drops the mistyped extra itself) with Close, not a crash.

## Release build

- [ ] `./gradlew :app:assembleRelease` with the signing variables set (README), or sign
      `app-release-unsigned.apk` with `apksigner` and a test key; uninstall a debug build first
      (the keys differ), install the minified APK with `adb install` and run it once: Settings,
      Check, Save, and a Secret paste of text and one file opened in the browser with the
      password, whose text, file name and contents match.
