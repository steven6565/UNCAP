# UNCAP Troubleshooting

## Android: `Gemini Connected: NO`
UNCAP never fakes AI connectivity. Verify that `google-services.json` is configured for your Firebase project with Firebase AI Logic enabled, App Check configured (if enforced), and active network access. See [FIREBASE_SETUP.md](FIREBASE_SETUP.md).

## Android: Tabs after OS process death
While the app process stays alive, `PersistentTabManager` keeps every `WebView` intact without reloading on tab switch or screen changes. If Android terminates the app process under extreme memory pressure, tabs must reload their last URL upon restoration — this is an OS-level constraint.

## Windows: SmartScreen warning
v1.2.0 Windows binaries are unsigned (no commercial code-signing certificate). Verify SHA-256 against `SHA256SUMS.txt` before running.

## Windows: Update check fails
If the GitHub repository is private, unauthenticated requests from the desktop app cannot read `/releases`. Check releases while signed in to GitHub in your browser.
