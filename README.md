# QRIS Soundbox Android Notifier

Android companion app for relaying successful BRImerchant QRIS payment notifications to the existing QRIS Soundbox Cloudflare Worker.

The app listens only to Android notifications posted by package `id.co.bri.merchant`, applies a conservative QRIS + amount + successful-payment filter, then posts normalized speech text to `/api/message` with the configured `DEVICE_TOKEN` and ElevenLabs voice ID. Promotional notifications are rejected locally.

APK builds are run by GitHub Actions. See `docs/SETUP.md` for setup and limitations.
