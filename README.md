[Magyar változat](README.hu.md)

<img src="docs/images/launcher-icon.png" alt="BullShitDetector icon: a magnifying glass, a green check and a poop emoji" width="104">

# BullShitDetector

[![Download Android APK](https://img.shields.io/badge/Download%20Android%20APK-207A49?style=for-the-badge&logo=android&logoColor=white)](https://github.com/MacWulf/BullShitDetector/releases/download/v0.1.0-preview.1/BullShitDetector-0.1.0-preview.1.apk)

[Release notes and SHA-256](https://github.com/MacWulf/BullShitDetector/releases/tag/v0.1.0-preview.1)

**Check the claims behind a product, not just the label.** BullShitDetector is an experimental Android app that extracts checkable claims from a product and shows what supports each one. Try it with a product name, a product-page link, or a photo of the packaging.

| Scan | Claim-by-claim report |
| --- | --- |
| <img src="docs/images/scan.png" alt="BullShitDetector Scan screen" width="275"> | <img src="docs/images/report.png" alt="BullShitDetector claim report" width="275"> |

### How it works

1. **Find a product.** Enter its name or link, or take or choose a photo. When identification is ambiguous, review the candidates. If a photo cannot be matched to a product, the app can analyze the image on its own.
2. **Follow the checks.** Once extracted, claims appear on Scan while verification is in progress. The most recent run stays on Scan; saved reports are available in History.
3. **Read the reason, not just the badge.** ✅ means the claim is supported as presented. 💩 means it is unsupported, misleading, or contradicted; lack of support alone does not mean the underlying fact is false. A check can be incomplete because of a technical issue. Open a claim to see the explanation and any sources returned.

English and Hungarian are available for the interface. Check the report and its sources before acting: the app can miss claims, misread packaging, or interpret evidence incorrectly. It is not a safety certification or a substitute for professional advice.

### Install the Android preview

- **Requirements:** Android 10 (API 29) or newer. Live checks need internet access and an eligible OpenAI account in a supported sign-in flow. The preview does not include credentials or activate account access.
- **APK:** Download the signed **Plan Preview** APK from the [GitHub pre-release](https://github.com/MacWulf/BullShitDetector/releases/tag/v0.1.0-preview.1). Open it on Android or install with `adb install -r <path-to-apk>`. Android may ask you to allow installation from the app that opened the file. Only install a build from a trusted source; the preview uses development signing, not a Play Store production key. Updates require compatible signing.
- **Variants are not interchangeable.** `planPreview` is the experimental OpenAI Plan Flow build. `debug` is a synthetic demo with fixture data and no live fact-checking. The default `release` build has live OpenAI disabled unless the builder configures an approved client. An installable preview does not establish that fresh sign-in, access revocation, every Android device, or public distribution has been verified.

### Privacy

Reports and scan history are stored on the device and can be deleted from History. There is no project-operated backend for live analysis: the live preview sends the input needed for a check, such as a product name, URL or photo, to OpenAI. Delete a report to remove it from this device; this does not remove data already sent to a provider. Avoid including people, documents or other sensitive material in photos.

### Build from source

Use JDK 17, Gradle 8.9 and Android SDK Platform 35. From the repository root:

```sh
gradle :app:assemblePlanPreview   # Personal-use preview
gradle :app:assembleDebug         # Synthetic demo
gradle :core:test                # Core unit tests
```

Look for the generated APK under `app/build/outputs/apk/`. For a useful bug report, include the app variant, Android version, steps, and expected versus actual behavior. Do not include access tokens, personal photos or private account details.

### License

The project's original code and assets are available at no charge for **personal, noncommercial use**, subject to [the license](LICENSE). Third-party software and services retain their own terms. This is a source-available project, not an open-source license.