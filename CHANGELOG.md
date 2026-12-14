# Changelog

All notable changes are documented here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/); versions follow [Semantic Versioning](https://semver.org/).

## [0.2.0]

Opening pastes requires bitvault 2026.12.2 or later; creating works from 2026.12.1.

### Added

- The launcher opens a home screen with one text box. Typed text that is the address of a paste opens it: words with spaces or hyphens, any case, 4-letter prefixes, words run together, or a link to your instance. Text, links, file names, Private and Secret pastes (decrypted on the phone) are shown.
- Anything else you type becomes a paste through the usual options.

### Privacy

- Only text that could be an address is ever looked up, so content you are about to encrypt is not sent first.
- Read passwords are never stored.

### Fixed

- Typed words are split on any Unicode whitespace, as the server does.

## [0.1.0]

Requires bitvault 2026.12.1 or later.

### Added

- Share text, links and files from any Android app to your own bitvault server through the system share sheet.
- Paste, file drop and URL shortener creates, with the privacy level, expiry and other options the server offers (`GET /api/v1/config`).
- Secret pastes sealed on the phone in bitvault's BVC format (alg 2): the server never sees the contents or the password.
- The result screen shows the three-word address, the link as a QR code, and buttons to copy either.
- Settings for the server address and, where the server asks for one, the uploader password, which is kept encrypted on the device with a non-exportable Android Keystore key. Plain http is accepted only for local addresses, after enabling it.
- No Google Play Services, no Firebase, no analytics, no crash reporter.
