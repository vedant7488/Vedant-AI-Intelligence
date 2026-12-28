# Vedant AI Intelligence — Update Service

This is a separate Cloudflare Worker + R2 service template migrated from the Vishnu source repository. It is **not deployed** and is not yet proven integrated with the Android app.

## Endpoints
- `GET /health` — service health.
- `GET /v1/latest.json` — latest release manifest.
- `GET /v1/apk/{versionCode}` — APK download.
- `POST /admin/publish?version=1.0.0&versionCode=2&packageName=com.vedant.aiintelligence` — protected release upload. Send APK bytes as body, lowercase SHA-256 in `X-APK-SHA256`, and approved signing-certificate SHA-256 in `X-APK-CERT-SHA256`. Authorization is `Bearer <UPDATE_PUBLISH_TOKEN>`.

## Security requirements
The Worker validates package/version metadata, APK size/hash and compares the supplied certificate digest with the configured secret. It does **not** independently inspect the APK signing certificate. A trusted CI publisher must extract the digest from the built APK using Android `apksigner`. Never put the publish token in the Android app or expose it to clients.

Keep `UPDATE_PUBLISH_TOKEN` and `APP_SIGNING_CERT_SHA256` as Cloudflare Worker secrets. Never commit them or share them in chat. The certificate secret must be the approved APK signing-certificate SHA-256 digest, not the keystore-file hash.

## Deployment checklist — NOT YET DONE
1. Create an R2 bucket named `vedant-ai-intelligence-releases`.
2. Deploy from this folder using Wrangler after reviewing configuration.
3. Add strong Worker secrets.
4. Confirm health and empty latest-manifest behavior.
5. Verify the approved APK signing identity and certificate digest.
6. Implement app-side update discovery, download integrity/signature checks and user-confirmed installation.
7. Test upgrade on the owner's phone without uninstalling the existing app or clearing its data.

Do not deploy or publish until signing continuity and app-side verification are established. Normal Android installation remains user-confirmed; this service cannot silently install updates.
