# Changelog

All notable changes are documented here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/); versions follow [Semantic Versioning](https://semver.org/).

## [0.1.0]

Requires bitvault 2026.12.1 or later.

### Added

- Share text, links and files from any Android app to your own bitvault server through the system share sheet.
- Paste, file drop and URL shortener creates, with the privacy level, expiry and other options the server offers (`GET /api/v1/config`).
- Secret pastes sealed on the phone in bitvault's BVC format (alg 2): the server never sees the contents or the password.
- The result screen shows the three-word address, the link as a QR code, and buttons to copy either.
- Settings for the server address and, where the server asks for one, the uploader password, which is kept encrypted on the device with a non-exportable Android Keystore key. Plain http is accepted only for local addresses, after enabling it.
- No Google Play Services, no Firebase, no analytics, no crash reporter.
